package com.example.safevision.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

data class PhoneCoordinate(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float
)

class PhoneLocationTracker(context: Context) {
    private val appContext = context.applicationContext
    private val client = LocationServices.getFusedLocationProviderClient(appContext)
    private val _coordinate = MutableStateFlow<PhoneCoordinate?>(null)
    val coordinate: StateFlow<PhoneCoordinate?> = _coordinate.asStateFlow()
    private val _locationUnavailable = MutableStateFlow(false)
    val locationUnavailable: StateFlow<Boolean> = _locationUnavailable.asStateFlow()

    private var isTracking = false
    private var refreshCancellationSource: CancellationTokenSource? = null
    private val callback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.lastLocation?.let(::publish)
        }
    }

    @SuppressLint("MissingPermission")
    fun start() {
        if (!hasLocationPermission()) {
            stopLocationUpdates()
            return
        }
        if (!isLocationEnabled()) {
            stopLocationUpdates()
            markUnavailable()
            Log.w(TAG, "Phone location services are disabled")
            return
        }
        requestFreshLocation()
        if (isTracking) return

        isTracking = true
        try {
            val request =
                LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, UPDATE_INTERVAL_MS)
                    .setMinUpdateDistanceMeters(5f)
                    .build()
            client.requestLocationUpdates(request, callback, Looper.getMainLooper())
                .addOnFailureListener { error ->
                    isTracking = false
                    markUnavailable()
                    Log.e(TAG, "Unable to start phone location updates", error)
                }
        } catch (error: SecurityException) {
            isTracking = false
            markUnavailable()
            Log.e(TAG, "Location permission was revoked while starting updates", error)
        } catch (error: IllegalStateException) {
            isTracking = false
            markUnavailable()
            Log.e(TAG, "Phone location services are unavailable", error)
        }
    }

    fun stop() {
        stopLocationUpdates()
        _coordinate.value = null
        _locationUnavailable.value = false
    }

    private fun stopLocationUpdates() {
        refreshCancellationSource?.cancel()
        refreshCancellationSource = null
        if (isTracking) {
            isTracking = false
            try {
                client.removeLocationUpdates(callback)
                    .addOnFailureListener { error ->
                        Log.e(TAG, "Unable to stop phone location updates", error)
                    }
            } catch (error: SecurityException) {
                Log.e(TAG, "Location permission was revoked while stopping updates", error)
            } catch (error: IllegalStateException) {
                Log.e(TAG, "Unable to stop phone location updates", error)
            }
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun getCurrentCoordinate(): PhoneCoordinate? =
        suspendCancellableCoroutine { continuation ->
            if (!hasLocationPermission()) {
                markUnavailable()
                Log.w(TAG, "Cannot get SOS location without location permission")
                continuation.resume(null)
                return@suspendCancellableCoroutine
            }
            if (!isLocationEnabled()) {
                markUnavailable()
                Log.w(TAG, "Cannot get SOS location because location services are disabled")
                continuation.resume(null)
                return@suspendCancellableCoroutine
            }

            val cancellationSource = CancellationTokenSource()
            continuation.invokeOnCancellation { cancellationSource.cancel() }
            try {
                client.getCurrentLocation(
                    Priority.PRIORITY_HIGH_ACCURACY,
                    cancellationSource.token
                ).addOnSuccessListener { location ->
                    if (continuation.isActive) {
                        val coordinate = location?.toCoordinate()
                        if (coordinate == null) {
                            markUnavailable()
                            Log.w(TAG, "No fresh SOS location is available")
                        } else {
                            _coordinate.value = coordinate
                            _locationUnavailable.value = false
                        }
                        continuation.resume(coordinate)
                    }
                }.addOnFailureListener { error ->
                    Log.e(TAG, "Unable to get the current phone location", error)
                    markUnavailable()
                    if (continuation.isActive) continuation.resume(null)
                }
            } catch (error: SecurityException) {
                Log.e(TAG, "Location permission was revoked during the SOS request", error)
                markUnavailable()
                if (continuation.isActive) continuation.resume(null)
            } catch (error: IllegalStateException) {
                Log.e(TAG, "Current phone location is unavailable", error)
                markUnavailable()
                if (continuation.isActive) continuation.resume(null)
            }
        }

    @SuppressLint("MissingPermission")
    private fun requestFreshLocation() {
        refreshCancellationSource?.cancel()
        val cancellationSource = CancellationTokenSource()
        refreshCancellationSource = cancellationSource
        try {
            client.getCurrentLocation(
                Priority.PRIORITY_HIGH_ACCURACY,
                cancellationSource.token
            ).addOnSuccessListener { location ->
                if (refreshCancellationSource !== cancellationSource) return@addOnSuccessListener
                refreshCancellationSource = null
                if (!hasLocationPermission() || !isLocationEnabled()) {
                    markUnavailable()
                    return@addOnSuccessListener
                }
                val coordinate = location?.toCoordinate()
                if (coordinate == null) {
                    markUnavailable()
                    Log.w(TAG, "No fresh phone location is available")
                } else {
                    _coordinate.value = coordinate
                    _locationUnavailable.value = false
                }
            }.addOnFailureListener { error ->
                if (refreshCancellationSource !== cancellationSource) return@addOnFailureListener
                refreshCancellationSource = null
                markUnavailable()
                Log.e(TAG, "Unable to refresh the phone location", error)
            }
        } catch (error: SecurityException) {
            refreshCancellationSource = null
            markUnavailable()
            Log.e(TAG, "Location permission was revoked while refreshing location", error)
        } catch (error: IllegalStateException) {
            refreshCancellationSource = null
            markUnavailable()
            Log.e(TAG, "Phone location services are unavailable", error)
        }
    }

    private fun hasLocationPermission(): Boolean {
        val fineGranted = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ContextCompat.checkSelfPermission(
            appContext,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fineGranted || coarseGranted
    }

    private fun isLocationEnabled(): Boolean = try {
        appContext.getSystemService(LocationManager::class.java)?.isLocationEnabled == true
    } catch (error: SecurityException) {
        Log.e(TAG, "Unable to check whether phone location services are enabled", error)
        false
    }

    private fun publish(location: Location) {
        val coordinate = location.toCoordinate()
        _coordinate.value = coordinate
        _locationUnavailable.value = coordinate == null
    }

    private fun markUnavailable() {
        _coordinate.value = null
        _locationUnavailable.value = true
    }

    private fun Location.toCoordinate(): PhoneCoordinate? {
        if (!latitude.isFinite() || latitude !in -90.0..90.0 ||
            !longitude.isFinite() || longitude !in -180.0..180.0 ||
            !accuracy.isFinite() || accuracy < 0f
        ) {
            return null
        }
        return PhoneCoordinate(latitude, longitude, accuracy)
    }

    private companion object {
        const val TAG = "PhoneLocationTracker"
        const val UPDATE_INTERVAL_MS = 5_000L
    }
}
