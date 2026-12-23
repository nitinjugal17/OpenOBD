package com.example.openobd.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat
import com.example.openobd.domain.drag.GpsSpeedFix
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class GpsTrackerStatus(
    val hasPermission: Boolean = false,
    val isTracking: Boolean = false,
    val isProviderEnabled: Boolean = false,
    val latestFix: GpsSpeedFix? = null,
    val message: String = "Location permission optional — OBD speed active.",
)

/**
 * Hardware GPS speed, altitude & distance tracker using Android's standard LocationManager.
 * Avoids unnecessary Play Services dependencies while cleanly falling back to OBD speed if denied.
 */
class AndroidGpsSpeedTracker(context: Context) {

    private val appContext = context.applicationContext
    private val locationManager = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    private val _status = MutableStateFlow(GpsTrackerStatus(hasPermission = hasLocationPermission()))
    val status: StateFlow<GpsTrackerStatus> = _status.asStateFlow()

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            val speedKmh = if (location.hasSpeed()) (location.speed * 3.6).coerceAtLeast(0.0) else 0.0
            val fix = GpsSpeedFix(
                speedKmh = speedKmh,
                accuracyM = if (location.hasAccuracy()) location.accuracy else 99f,
                altitudeM = if (location.hasAltitude()) location.altitude else null,
                latitude = location.latitude,
                longitude = location.longitude,
                timestampMs = System.currentTimeMillis(),
            )
            _status.value = _status.value.copy(
                hasPermission = true,
                isTracking = true,
                isProviderEnabled = true,
                latestFix = fix,
                message = "GPS lock ±${fix.accuracyM.toInt()}m",
            )
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

        override fun onProviderEnabled(provider: String) {
            _status.value = _status.value.copy(
                isProviderEnabled = true,
                message = "Acquiring GPS satellites…",
            )
        }

        override fun onProviderDisabled(provider: String) {
            _status.value = _status.value.copy(
                isProviderEnabled = false,
                message = "GPS disabled — using OBD speed fallback.",
            )
        }
    }

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION)
        return fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED
    }

    @SuppressLint("MissingPermission")
    fun startTracking() {
        val permitted = hasLocationPermission()
        if (!permitted) {
            _status.value = _status.value.copy(
                hasPermission = false,
                isTracking = false,
                message = "Grant GPS permission for satellite speed & slope.",
            )
            return
        }
        val lm = locationManager
        if (lm == null) {
            _status.value = _status.value.copy(
                hasPermission = true,
                isTracking = false,
                isProviderEnabled = false,
                message = "No GPS hardware — using OBD speed.",
            )
            return
        }
        val gpsEnabled = runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)
        if (!gpsEnabled) {
            _status.value = _status.value.copy(
                hasPermission = true,
                isTracking = false,
                isProviderEnabled = false,
                message = "Enable device GPS — using OBD speed fallback.",
            )
            return
        }
        runCatching {
            lm.removeUpdates(listener)
            lm.requestLocationUpdates(
                LocationManager.GPS_PROVIDER,
                200L,
                0f,
                listener,
                Looper.getMainLooper(),
            )
            _status.value = _status.value.copy(
                hasPermission = true,
                isTracking = true,
                isProviderEnabled = true,
                message = "Acquiring GPS satellites…",
            )
        }.onFailure { err ->
            _status.value = _status.value.copy(
                hasPermission = true,
                isTracking = false,
                message = err.localizedMessage ?: "Unable to start GPS.",
            )
        }
    }

    fun stopTracking() {
        runCatching { locationManager?.removeUpdates(listener) }
        _status.value = _status.value.copy(
            isTracking = false,
            message = if (hasLocationPermission()) "GPS paused" else "Location permission optional — OBD speed active.",
        )
    }
}
