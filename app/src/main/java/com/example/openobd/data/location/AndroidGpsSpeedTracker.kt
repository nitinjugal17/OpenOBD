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
    val sampleRateHz: Double = 0.0,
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

    private var lastFixTsMs: Long? = null
    private var smoothedHz: Double = 0.0

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            val nowMs = System.currentTimeMillis()
            val prev = lastFixTsMs
            lastFixTsMs = nowMs
            if (prev != null && nowMs > prev) {
                val instHz = (1000.0 / (nowMs - prev)).coerceIn(0.1, 25.0)
                smoothedHz = if (smoothedHz <= 0.0) instHz else smoothedHz * 0.65 + instHz * 0.35
            }
            val speedKmh = if (location.hasSpeed()) (location.speed * 3.6).coerceAtLeast(0.0) else 0.0
            val fix = GpsSpeedFix(
                speedKmh = speedKmh,
                accuracyM = if (location.hasAccuracy()) location.accuracy else 99f,
                altitudeM = if (location.hasAltitude()) location.altitude else null,
                latitude = location.latitude,
                longitude = location.longitude,
                timestampMs = nowMs,
            )
            val hzSuffix = if (smoothedHz >= 0.5) " · ${String.format(java.util.Locale.US, "%.1f Hz", smoothedHz)}" else ""
            _status.value = _status.value.copy(
                hasPermission = true,
                isTracking = true,
                isProviderEnabled = true,
                latestFix = fix,
                sampleRateHz = smoothedHz,
                message = "GPS lock ±${fix.accuracyM.toInt()}m$hzSuffix",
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
                100L, // Up to 10 Hz high-frequency GNSS receivers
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
        lastFixTsMs = null
        smoothedHz = 0.0
        _status.value = _status.value.copy(
            isTracking = false,
            sampleRateHz = 0.0,
            message = if (hasLocationPermission()) "GPS paused" else "Location permission optional — OBD speed active.",
        )
    }
}
