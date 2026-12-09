package com.example.safevision.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.safevision.data.TelemetryRepository
import com.example.safevision.data.TelemetrySnapshot
import com.example.safevision.location.PhoneCoordinate
import com.example.safevision.location.PhoneLocationTracker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class DashboardUiState(
    val telemetry: TelemetrySnapshot = TelemetrySnapshot(),
    val coordinate: PhoneCoordinate? = null,
    val hasLocationPermission: Boolean = false,
    val userEmail: String = "yakin@ornek.com"
)

class AppViewModel(
    private val repository: TelemetryRepository,
    private val locationTracker: PhoneLocationTracker
) : ViewModel() {
    private val hasLocationPermission = MutableStateFlow(false)
    private val userEmail = MutableStateFlow("yakin@ornek.com")

    val dashboardState: StateFlow<DashboardUiState> = combine(
        repository.telemetry,
        locationTracker.coordinate,
        hasLocationPermission,
        userEmail
    ) { telemetry, coordinate, hasPermission, email ->
        DashboardUiState(telemetry, coordinate, hasPermission, email)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DashboardUiState()
    )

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

    fun toggleTestScenario() = repository.toggleTestScenario()

    fun advanceSos() = repository.advanceSos()

    fun setLocationPermissionGranted(granted: Boolean) {
        hasLocationPermission.value = granted
        if (granted) locationTracker.start() else locationTracker.stop()
    }

    override fun onCleared() {
        locationTracker.stop()
        super.onCleared()
    }

    class Factory(
        private val repository: TelemetryRepository,
        private val locationTracker: PhoneLocationTracker
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(AppViewModel::class.java)) {
                return requireNotNull(modelClass.cast(AppViewModel(repository, locationTracker)))
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
