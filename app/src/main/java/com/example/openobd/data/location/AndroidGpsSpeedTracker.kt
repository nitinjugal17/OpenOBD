package com.example.openobd.data.location

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat
import com.example.openobd.domain.drag.GpsSpeedFix
import com.example.openobd.domain.toll.TollGeoUtils
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

data class GpsTrackerStatus(
    val hasPermission: Boolean = false,
    val isTracking: Boolean = false,
    val isProviderEnabled: Boolean = false,
    val isGpsProviderEnabled: Boolean = false,
    val isNetworkProviderEnabled: Boolean = false,
    val providerSource: String = "NONE",
    val isMockLocation: Boolean = false,
    val lastBearingDeg: Float? = null,
    val latestFix: GpsSpeedFix? = null,
    val sampleRateHz: Double = 0.0,
    val message: String = "Location permission optional — OBD speed active.",
)

/**
 * Hardware GPS speed, bearing, altitude & distance tracker using Android's standard LocationManager.
 * Automatically falls back to network location indoors/tunnels while always preferring hardware GPS,
 * and exposes full signal quality metadata (accuracy, bearing, provider, mock flag, rate).
 */
class AndroidGpsSpeedTracker(context: Context) {

    private val appContext = context.applicationContext
    private val locationManager = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager

    private val _status = MutableStateFlow(GpsTrackerStatus(hasPermission = hasLocationPermission()))
    val status: StateFlow<GpsTrackerStatus> = _status.asStateFlow()

    private var lastFixTsMs: Long? = null
    private var lastHwLat: Double? = null
    private var lastHwLon: Double? = null
    private var lastGpsProviderFixMs: Long = 0L
    private var smoothedHz: Double = 0.0

    private val listener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            emitLocation(location, isHardwareGps = true)
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

        override fun onProviderEnabled(provider: String) {
            refreshProviderFlags()
            _status.value = _status.value.copy(
                isProviderEnabled = true,
                isGpsProviderEnabled = true,
                message = "Acquiring GPS satellites…",
            )
        }

        override fun onProviderDisabled(provider: String) {
            val netOn = runCatching {
                locationManager?.isProviderEnabled(LocationManager.NETWORK_PROVIDER) == true
            }.getOrDefault(false)
            _status.value = _status.value.copy(
                isGpsProviderEnabled = false,
                isNetworkProviderEnabled = netOn,
                isProviderEnabled = netOn,
                message = if (netOn) {
                    "GPS off — using network fallback."
                } else {
                    "GPS disabled — using OBD speed fallback."
                },
            )
        }
    }

    private val networkFallbackListener = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            val nowMs = System.currentTimeMillis()
            // Always prefer hardware GPS whenever it delivered a fix within the last 10s
            if (lastGpsProviderFixMs > 0L && (nowMs - lastGpsProviderFixMs) < 10_000L) return
            emitLocation(location, isHardwareGps = false)
        }

        @Deprecated("Deprecated in Java")
        override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) = Unit

        override fun onProviderEnabled(provider: String) = refreshProviderFlags()
        override fun onProviderDisabled(provider: String) = refreshProviderFlags()
    }

    fun hasLocationPermission(): Boolean {
        val fine = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_COARSE_LOCATION)
        return fine == PackageManager.PERMISSION_GRANTED || coarse == PackageManager.PERMISSION_GRANTED
    }

    fun hasFineLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    fun refreshProviderFlags() {
        val lm = locationManager
        val gpsOn = runCatching { lm?.isProviderEnabled(LocationManager.GPS_PROVIDER) == true }.getOrDefault(false)
        val netOn = runCatching { lm?.isProviderEnabled(LocationManager.NETWORK_PROVIDER) == true }.getOrDefault(false)
        _status.value = _status.value.copy(
            hasPermission = hasLocationPermission(),
            isGpsProviderEnabled = gpsOn,
            isNetworkProviderEnabled = netOn,
            isProviderEnabled = gpsOn || netOn,
        )
    }

    private fun isMock(location: Location): Boolean {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                location.isMock
            } else {
                @Suppress("DEPRECATION")
                location.isFromMockProvider
            }
        }.getOrDefault(false)
    }

    private fun emitLocation(location: Location, isHardwareGps: Boolean) {
        val nowMs = System.currentTimeMillis()
        var derivedSpeedKmh = if (location.hasSpeed()) (location.speed * 3.6).coerceAtLeast(0.0) else 0.0
        var derivedBearing: Float? = if (location.hasBearing()) location.bearing else null

        if (isHardwareGps) {
            val prevTs = lastFixTsMs
            val prevLat = lastHwLat
            val prevLon = lastHwLon
            if (prevTs != null && nowMs > prevTs) {
                val dtMs = nowMs - prevTs
                val instHz = (1000.0 / dtMs).coerceIn(0.1, 25.0)
                smoothedHz = if (smoothedHz <= 0.0) instHz else smoothedHz * 0.65 + instHz * 0.35
                // Fallback speed/bearing from coordinate delta when receiver omits Doppler speed
                if (prevLat != null && prevLon != null && dtMs in 500L..10_000L) {
                    val distKm = TollGeoUtils.haversineKm(prevLat, prevLon, location.latitude, location.longitude)
                    val distM = distKm * 1000.0
                    if (!location.hasSpeed() && distM in 5.0..400.0) {
                        derivedSpeedKmh = (distKm / (dtMs / 3_600_000.0)).coerceIn(0.0, 280.0)
                    }
                    if (derivedBearing == null && distM >= 8.0) {
                        derivedBearing = TollGeoUtils.bearingDeg(prevLat, prevLon, location.latitude, location.longitude).toFloat()
                    }
                }
            }
            lastFixTsMs = nowMs
            lastHwLat = location.latitude
            lastHwLon = location.longitude
            lastGpsProviderFixMs = nowMs
        }

        val accuracyM = if (location.hasAccuracy()) location.accuracy else 99f
        val fix = GpsSpeedFix(
            speedKmh = derivedSpeedKmh,
            accuracyM = accuracyM,
            altitudeM = if (location.hasAltitude()) location.altitude else null,
            latitude = location.latitude,
            longitude = location.longitude,
            timestampMs = nowMs,
        )
        val mockDetected = isMock(location)
        val hzSuffix = if (isHardwareGps && smoothedHz >= 0.5) " · ${String.format(Locale.US, "%.1f Hz", smoothedHz)}" else ""
        val sourceTag = if (isHardwareGps) "GPS lock" else "Network lock"
        val mockTag = if (mockDetected) " (mock)" else ""
        _status.value = _status.value.copy(
            hasPermission = true,
            isTracking = true,
            isProviderEnabled = true,
            providerSource = if (isHardwareGps) "GPS" else "NETWORK",
            isMockLocation = mockDetected,
            lastBearingDeg = derivedBearing ?: _status.value.lastBearingDeg,
            latestFix = fix,
            sampleRateHz = if (isHardwareGps) smoothedHz else _status.value.sampleRateHz,
            message = "$sourceTag$mockTag ±${accuracyM.toInt()}m$hzSuffix",
        )
    }

    @SuppressLint("MissingPermission")
    fun startTracking() {
        val permitted = hasLocationPermission()
        if (!permitted) {
            _status.value = _status.value.copy(
                hasPermission = false,
                isTracking = false,
                providerSource = "NONE",
                message = "Grant GPS permission for satellite speed & corridor tracking.",
            )
            return
        }
        val lm = locationManager
        if (lm == null) {
            _status.value = _status.value.copy(
                hasPermission = true,
                isTracking = false,
                isProviderEnabled = false,
                isGpsProviderEnabled = false,
                isNetworkProviderEnabled = false,
                providerSource = "NONE",
                message = "No GPS hardware — using OBD speed.",
            )
            return
        }
        val gpsEnabled = runCatching { lm.isProviderEnabled(LocationManager.GPS_PROVIDER) }.getOrDefault(false)
        val netEnabled = runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)
        if (!gpsEnabled && !netEnabled) {
            _status.value = _status.value.copy(
                hasPermission = true,
                isTracking = false,
                isProviderEnabled = false,
                isGpsProviderEnabled = false,
                isNetworkProviderEnabled = false,
                providerSource = "NONE",
                message = "Enable device Location/GPS — using OBD speed fallback.",
            )
            return
        }
        val canUseFine = hasFineLocationPermission()
        // Seed quickly from a recent last-known fix (< 5 min old)
        val cached = runCatching {
            val g = if (gpsEnabled && canUseFine) runCatching { lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull() else null
            val n = if (netEnabled) runCatching { lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }.getOrNull() else null
            listOfNotNull(g, n).maxByOrNull { it.time }
        }.getOrNull()
        if (cached != null && (System.currentTimeMillis() - cached.time) in 0L..300_000L) {
            emitLocation(cached, isHardwareGps = cached.provider == LocationManager.GPS_PROVIDER)
        }
        runCatching { lm.removeUpdates(listener) }
        runCatching { lm.removeUpdates(networkFallbackListener) }

        var gpsStarted = false
        var netStarted = false
        var lastError: Throwable? = null

        if (gpsEnabled && canUseFine) {
            runCatching {
                lm.requestLocationUpdates(
                    LocationManager.GPS_PROVIDER,
                    250L, // Up to 4 Hz clean GNSS polling with low battery overhead
                    0f,
                    listener,
                    Looper.getMainLooper(),
                )
                gpsStarted = true
            }.onFailure { lastError = it }
        }
        if (netEnabled) {
            runCatching {
                lm.requestLocationUpdates(
                    LocationManager.NETWORK_PROVIDER,
                    2_000L,
                    5f,
                    networkFallbackListener,
                    Looper.getMainLooper(),
                )
                netStarted = true
            }.onFailure { lastError = it }
        }

        if (gpsStarted || netStarted) {
            _status.value = _status.value.copy(
                hasPermission = true,
                isTracking = true,
                isProviderEnabled = true,
                isGpsProviderEnabled = gpsEnabled,
                isNetworkProviderEnabled = netEnabled,
                message = when {
                    gpsStarted -> "Acquiring GPS satellites…"
                    gpsEnabled && !canUseFine -> "Using approximate network location (grant Precise location for GPS)…"
                    else -> "Using network location (enable GPS for best accuracy)…"
                },
            )
        } else {
            _status.value = _status.value.copy(
                hasPermission = true,
                isTracking = false,
                message = lastError?.localizedMessage
                    ?: if (gpsEnabled && !canUseFine) "Grant Precise location permission or enable network location."
                    else "Unable to start GPS.",
            )
        }
    }

    fun stopTracking() {
        runCatching { locationManager?.removeUpdates(listener) }
        runCatching { locationManager?.removeUpdates(networkFallbackListener) }
        lastFixTsMs = null
        lastHwLat = null
        lastHwLon = null
        lastGpsProviderFixMs = 0L
        smoothedHz = 0.0
        _status.value = _status.value.copy(
            isTracking = false,
            providerSource = "NONE",
            sampleRateHz = 0.0,
            message = if (hasLocationPermission()) "GPS paused" else "Location permission optional — OBD speed active.",
        )
    }
}
