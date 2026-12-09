package com.example.safevision.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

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

    private var isTracking = false
    private val callback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            result.lastLocation?.let(::publish)
        }
    }

    @SuppressLint("MissingPermission")
    fun start() {
        if (isTracking || !hasLocationPermission()) return

        isTracking = true
        client.lastLocation
            .addOnSuccessListener { location -> location?.let(::publish) }
            .addOnFailureListener { error ->
                Log.e(TAG, "Unable to read the phone's last known location", error)
            }

        val request = LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, UPDATE_INTERVAL_MS)
            .setMinUpdateDistanceMeters(5f)
            .build()
        client.requestLocationUpdates(request, callback, Looper.getMainLooper())
            .addOnFailureListener { error ->
                isTracking = false
                Log.e(TAG, "Unable to start phone location updates", error)
            }
    }

    fun stop() {
        if (!isTracking) return
        isTracking = false
        client.removeLocationUpdates(callback)
            .addOnFailureListener { error ->
                Log.e(TAG, "Unable to stop phone location updates", error)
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

    private fun publish(location: Location) {
        _coordinate.value = PhoneCoordinate(
            latitude = location.latitude,
            longitude = location.longitude,
            accuracyMeters = location.accuracy
        )
    }

    private companion object {
        const val TAG = "PhoneLocationTracker"
        const val UPDATE_INTERVAL_MS = 5_000L
    }
}
