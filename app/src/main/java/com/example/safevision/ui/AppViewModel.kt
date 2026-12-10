package com.example.safevision.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.safevision.data.SosEvent
import com.example.safevision.data.SosReasons
import com.example.safevision.data.SosTriggerRules
import com.example.safevision.data.TelemetryRepository
import com.example.safevision.data.TelemetrySnapshot
import com.example.safevision.location.PhoneCoordinate
import com.example.safevision.location.PhoneLocationTracker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant

data class DashboardUiState(
    val telemetry: TelemetrySnapshot = TelemetrySnapshot(),
    val sosEvent: SosEvent? = null,
    val coordinate: PhoneCoordinate? = null,
    val hasLocationPermission: Boolean = false,
    val locationUnavailable: Boolean = false,
    val userEmail: String = "yakin@ornek.com"
)

class AppViewModel(
    private val repository: TelemetryRepository,
    private val locationTracker: PhoneLocationTracker
) : ViewModel() {
    private val hasLocationPermission = MutableStateFlow(false)
    private val userEmail = MutableStateFlow("yakin@ornek.com")
    private val locationAccessState = combine(
        hasLocationPermission,
        locationTracker.locationUnavailable
    ) { hasPermission, unavailable ->
        hasPermission to unavailable
    }

    val dashboardState: StateFlow<DashboardUiState> = combine(
        repository.telemetry,
        repository.latestSosEvent,
        locationTracker.coordinate,
        locationAccessState,
        userEmail
    ) { telemetry, sosEvent, coordinate, locationAccess, email ->
        DashboardUiState(
            telemetry = telemetry,
            sosEvent = sosEvent,
            coordinate = coordinate,
            hasLocationPermission = locationAccess.first,
            locationUnavailable = locationAccess.second,
            userEmail = email
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DashboardUiState()
    )

    init {
        viewModelScope.launch {
            repository.telemetry
                .map { SosTriggerRules.isGroundPitAlert(it.groundStatus) }
                .distinctUntilChanged()
                .filter { it }
                .collect { triggerSos(SosReasons.GROUND_PIT) }
        }
    }

    fun signIn(email: String, password: String): Boolean {
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches() || password.isBlank()) {
            return false
        }
        userEmail.value = email.trim()
        return true
    }

    fun register(name: String, email: String, password: String, confirmation: String): Boolean {
        if (name.isBlank() ||
            !android.util.Patterns.EMAIL_ADDRESS.matcher(email).matches() ||
            password.length < 6 ||
            password != confirmation
        ) {
            return false
        }
        userEmail.value = email.trim()
        return true
    }

    fun toggleTestScenario() {
        val activating = repository.telemetry.value.sosStatus?.isActive != true
        repository.toggleTestScenario()
        if (activating) captureSosEvent(SosReasons.EMERGENCY)
    }

    fun triggerSos(reason: String) {
        if (repository.telemetry.value.sosStatus?.isActive != true) {
            repository.beginSos()
        }
        captureSosEvent(reason)
    }

    private fun captureSosEvent(reason: String) {
        val triggeredAt = Instant.now().toString()
        val event = SosEvent(reason = reason, triggeredAt = triggeredAt)
        repository.recordSosEvent(event)
        viewModelScope.launch {
            val coordinate = locationTracker.getCurrentCoordinate()
            if (coordinate != null) {
                repository.recordSosEvent(
                    event.copy(
                        lat = coordinate.latitude,
                        lng = coordinate.longitude,
                        accuracyM = coordinate.accuracyMeters,
                        updatedAt = Instant.now().toString()
                    )
                )
            }
        }
    }

    fun advanceSos() = repository.advanceSos()

    fun setLocationPermissionGranted(granted: Boolean) {
        hasLocationPermission.value = granted
        if (granted) locationTracker.start() else locationTracker.stop()
    }

    override fun onCleared() {
        locationTracker.stop()
        (repository as? AutoCloseable)?.close()
        super.onCleared()
    }

    class Factory(
        private val repositoryFactory: () -> TelemetryRepository,
        private val locationTracker: PhoneLocationTracker
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(AppViewModel::class.java)) {
                return requireNotNull(
                    modelClass.cast(AppViewModel(repositoryFactory(), locationTracker))
                )
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
