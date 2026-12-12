package com.example.safevision.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.example.safevision.data.SosEvent
import com.example.safevision.data.SosReasons
import com.example.safevision.data.GroundCameraState
import com.example.safevision.data.GroundValidation
import com.example.safevision.data.GroundValidationRules
import com.example.safevision.data.TelemetryRepository
import com.example.safevision.data.TelemetrySnapshot
import com.example.safevision.location.PhoneCoordinate
import com.example.safevision.location.PhoneLocationTracker
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import android.util.Log

data class DashboardUiState(
    val telemetry: TelemetrySnapshot = TelemetrySnapshot(),
    val sosEvent: SosEvent? = null,
    val coordinate: PhoneCoordinate? = null,
    val hasLocationPermission: Boolean = false,
    val locationUnavailable: Boolean = false,
    val groundCamera: GroundCameraState = GroundCameraState(),
    val groundValidation: GroundValidation = GroundValidationRules.evaluate(
        telemetry.groundStatus,
        telemetry.groundCalibrated,
        groundCamera
    ),
    val userEmail: String = "yakin@ornek.com"
)

data class SignInUiState(
    val isLoading: Boolean = false,
    val isAuthenticated: Boolean = false,
    val errorMessage: String? = null
)

internal object AuthUidVerifier {
    fun matches(expectedUid: String?, currentUid: String?): Boolean =
        !expectedUid.isNullOrBlank() && expectedUid == currentUid
}

class AppViewModel(
    private val repository: TelemetryRepository,
    private val locationTracker: PhoneLocationTracker
) : ViewModel() {
    private val firebaseAuth = FirebaseAuth.getInstance()
    private val hasLocationPermission = MutableStateFlow(false)
    private val userEmail = MutableStateFlow("yakin@ornek.com")
    private val groundCamera = MutableStateFlow(GroundCameraState())
    private val _signInState = MutableStateFlow(SignInUiState())
    val signInState: StateFlow<SignInUiState> = _signInState.asStateFlow()
    private val locationAccessState = combine(
        hasLocationPermission,
        locationTracker.locationUnavailable
    ) { hasPermission, unavailable ->
        hasPermission to unavailable
    }

    private val baseDashboardState = combine(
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
    }

    val dashboardState: StateFlow<DashboardUiState> = combine(
        baseDashboardState,
        groundCamera
    ) { state, camera ->
        state.copy(
            groundCamera = camera,
            groundValidation = GroundValidationRules.evaluate(
                state.telemetry.groundStatus,
                state.telemetry.groundCalibrated,
                camera
            )
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = DashboardUiState()
    )

    init {
        viewModelScope.launch {
            repository.telemetry
                .combine(groundCamera) { telemetry, camera ->
                    val confirmed = GroundValidationRules.evaluate(
                        telemetry.groundStatus,
                        telemetry.groundCalibrated,
                        camera
                    ).isConfirmed
                    if (!confirmed) {
                        null
                    } else if (telemetry.groundStatus == "possible_rise") {
                        SosReasons.GROUND_RISE
                    } else {
                        SosReasons.GROUND_PIT
                    }
                }
                .distinctUntilChanged()
                .filterNotNull()
                .collect(::triggerSos)
        }
    }

    fun signIn(email: String, password: String) {
        val normalizedEmail = email.trim()
        if (!android.util.Patterns.EMAIL_ADDRESS.matcher(normalizedEmail).matches() ||
            password.isBlank()
        ) {
            _signInState.value = SignInUiState(errorMessage = "E-posta ve şifreyi kontrol edin.")
            return
        }

        _signInState.value = SignInUiState(isLoading = true)
        firebaseAuth.signInWithEmailAndPassword(normalizedEmail, password)
            .addOnCompleteListener { task ->
                if (!task.isSuccessful) {
                    val error = task.exception
                    Log.e(TAG, "Firebase sign-in failed: ${error?.javaClass?.simpleName}", error)
                    _signInState.value = SignInUiState(
                        errorMessage = signInErrorMessage(error)
                    )
                    return@addOnCompleteListener
                }

                val expectedUid = task.result?.user?.uid
                val currentUid = firebaseAuth.currentUser?.uid
                if (!AuthUidVerifier.matches(expectedUid, currentUid)) {
                    Log.e(
                        TAG,
                        "Firebase sign-in UID verification failed; " +
                            "authResultMatchesCurrentUser=false"
                    )
                    firebaseAuth.signOut()
                    repository.refreshAuthentication()
                    _signInState.value = SignInUiState(
                        errorMessage = "Oturum doğrulanamadı. Tekrar giriş yapın."
                    )
                    return@addOnCompleteListener
                }

                Log.i(TAG, "Firebase sign-in UID verified against currentUser.uid")
                userEmail.value = normalizedEmail
                repository.refreshAuthentication()
                _signInState.value = SignInUiState(isAuthenticated = true)
            }
    }

    fun signOut() {
        firebaseAuth.signOut()
        repository.refreshAuthentication()
        userEmail.value = "yakin@ornek.com"
        _signInState.value = SignInUiState()
    }

    private fun signInErrorMessage(error: Exception?): String = when (error) {
        is FirebaseAuthInvalidCredentialsException -> "E-posta veya şifre hatalı."
        is FirebaseAuthInvalidUserException ->
            if (error.errorCode == "ERROR_USER_DISABLED") {
                "Bu hesap devre dışı bırakılmış."
            } else {
                "Bu e-posta için etkin bir hesap bulunamadı."
            }
        is FirebaseNetworkException -> "Bağlantı kurulamadı. İnternetinizi kontrol edin."
        is FirebaseAuthException ->
            if (error.errorCode == "ERROR_TOO_MANY_REQUESTS") {
                "Çok fazla giriş denemesi yapıldı. Bir süre sonra tekrar deneyin."
            } else {
                "Firebase girişi başarısız oldu (${error.errorCode}). Tekrar deneyin."
            }
        else -> "Giriş yapılamadı. Firebase bağlantısını kontrol edip tekrar deneyin."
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

    fun setGroundCameraState(state: GroundCameraState) {
        groundCamera.value = state
    }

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

    private companion object {
        const val TAG = "AppViewModel"
    }
}
