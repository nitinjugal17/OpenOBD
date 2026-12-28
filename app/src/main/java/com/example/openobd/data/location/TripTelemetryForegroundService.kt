package com.example.openobd.data.location

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.openobd.data.sensor.AndroidMotionImuTracker
import com.example.openobd.data.sensor.ImuMotionSample
import com.example.openobd.domain.toll.AutoTollMatcher
import com.example.openobd.domain.toll.BumpSensitivity
import com.example.openobd.domain.toll.DetectedTollCrossing
import com.example.openobd.domain.toll.GpsFixFilter
import com.example.openobd.domain.toll.LiveGyroSnapshot
import com.example.openobd.domain.toll.MotionEventDetector
import com.example.openobd.domain.toll.RecordedGpsPoint
import com.example.openobd.domain.toll.RecordedMotionEvent
import com.example.openobd.domain.toll.RecorderMetaState
import com.example.openobd.domain.toll.RoadEventSeverity
import com.example.openobd.domain.toll.RoadEventType
import com.example.openobd.domain.toll.RoadRouteAnalysis
import com.example.openobd.domain.toll.TollGeoUtils
import com.example.openobd.domain.toll.TollToTollLeg
import com.example.openobd.domain.toll.TripExportFormat
import com.example.openobd.domain.toll.TripRecorderState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.ExperimentalCoroutinesApi
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Always-on Trip, GPS, Gyro/Bump/Rash & Automatic Toll-to-Toll controller shared cleanly between
 * [TripTelemetryForegroundService] and `MainDiagnosticViewModel`.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TripTelemetryRecorderController private constructor(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val store = TripTelemetryStore(appContext)
    private val gpsTracker = AndroidGpsSpeedTracker(appContext)
    private val detector = MotionEventDetector()
    private val imuTracker = AndroidMotionImuTracker(appContext) { sample -> onImuSample(sample) }

    // Single monitor guarding all mutable recorder state so GPS, IMU, timer, Service, and UI threads stay coherent.
    private val stateLock = Any()
    private var meta: RecorderMetaState = RecorderMetaState()
    private var userTouchedEnabled = false
    private var userTouchedSensitivity = false
    private val lockedTollIds = mutableSetOf<String>()
    private var cachedOverpassTolls: List<AutoTollMatcher.TollGateCandidate> = emptyList()
    private var cachedRouteTolls: List<AutoTollMatcher.TollGateCandidate> = emptyList()
    private val catalogTolls: List<AutoTollMatcher.TollGateCandidate> = AutoTollMatcher.catalogCandidates()

    private var lastAcceptedLat: Double? = null
    private var lastAcceptedLon: Double? = null
    private var lastAcceptedTsMs: Long? = null
    private var lastRoadScanLat: Double? = null
    private var lastRoadScanLon: Double? = null
    private var lastRoadScanMs: Long = 0L
    private var lastTollScanLat: Double? = null
    private var lastTollScanLon: Double? = null
    private var lastTollScanMs: Long = 0L
    private var lastUiGyroMs: Long = 0L
    private var lastMetaPersistMs: Long = 0L
    private var lastNotifUpdateMs: Long = 0L

    @Volatile private var cachedStorageBytes: Long = 0L
    @Volatile private var currentRoadName: String = ""
    @Volatile private var currentHighwayClass: String = ""
    @Volatile private var currentSpeedLimitKmh: Double? = null
    @Volatile private var currentCountryCode: String? = null
    @Volatile private var forceOfflineMode: Boolean = false
    @Volatile private var safetyBufferSec: Int = 60

    private val recentEvents = ArrayDeque<RecordedMotionEvent>()
    private val mapEvents = ArrayDeque<RecordedMotionEvent>()
    private val completedLegs = ArrayDeque<TollToTollLeg>()

    private var gpsCollectJob: Job? = null
    private var tickJob: Job? = null
    @Volatile private var notifCallback: ((TripRecorderState) -> Unit)? = null

    private val _state = MutableStateFlow(TripRecorderState())
    val state: StateFlow<TripRecorderState> = _state.asStateFlow()

    init {
        ioScope.launch {
            val loadedMeta = store.loadMeta()
            val loadedEv = store.loadRecentMotionEvents(60)
            val loadedLegs = store.loadTollLegs().takeLast(10).reversed()
            val bytes = store.storageBytes()
            val shouldResume: Boolean
            val activeSens: BumpSensitivity
            synchronized(stateLock) {
                val mergedMeta = loadedMeta.copy(
                    isEnabled = if (userTouchedEnabled) meta.isEnabled else loadedMeta.isEnabled,
                    sessionStartedAtMs = if (userTouchedEnabled && meta.sessionStartedAtMs > 0L) meta.sessionStartedAtMs else loadedMeta.sessionStartedAtMs,
                    bumpSensitivity = if (userTouchedSensitivity) meta.bumpSensitivity else loadedMeta.bumpSensitivity,
                )
                meta = mergedMeta
                activeSens = mergedMeta.bumpSensitivity
                cachedStorageBytes = bytes
                recentEvents.clear()
                loadedEv.take(12).forEach { recentEvents.addLast(it) }
                mapEvents.clear()
                loadedEv.filter { it.lat != null && it.lon != null }.take(60).forEach { mapEvents.addLast(it) }
                completedLegs.clear()
                loadedLegs.forEach { completedLegs.addLast(it) }
                shouldResume = mergedMeta.isEnabled && !userTouchedEnabled && gpsTracker.hasLocationPermission()
            }
            detector.setSensitivity(activeSens)
            publishState(notice = null)
            // Resume automatically if user left Always-On Recorder enabled across restart
            if (shouldResume) {
                startInternal(viaService = true)
            }
        }
    }

    fun attachNotificationCallback(cb: ((TripRecorderState) -> Unit)?) {
        notifCallback = cb
    }

    fun updateSettingsContext(forceOffline: Boolean, bufferSec: Int) {
        forceOfflineMode = forceOffline
        safetyBufferSec = bufferSec.coerceIn(0, 600)
    }

    fun updateRoadContext(
        roadName: String,
        highwayClass: String,
        speedLimitKmh: Double?,
        countryCode: String?,
        routeAnalysis: RoadRouteAnalysis?,
    ) {
        if (roadName.isNotBlank()) currentRoadName = roadName
        if (highwayClass.isNotBlank()) currentHighwayClass = highwayClass
        if (speedLimitKmh != null && speedLimitKmh > 0.0) currentSpeedLimitKmh = speedLimitKmh
        if (!countryCode.isNullOrBlank()) currentCountryCode = countryCode
        val routeTolls = AutoTollMatcher.routeTollCandidates(routeAnalysis)
        synchronized(stateLock) {
            cachedRouteTolls = routeTolls
        }
        refreshUpcomingTollsUi()
    }

    fun setEnabled(enabled: Boolean, notifyService: Boolean = true) {
        if (enabled) {
            if (!gpsTracker.hasLocationPermission()) {
                publishState(notice = "Grant Location permission first to enable Always-On GPS & Toll Recorder.")
                return
            }
            val now = System.currentTimeMillis()
            val snapshot = synchronized(stateLock) {
                userTouchedEnabled = true
                meta = meta.copy(
                    isEnabled = true,
                    sessionStartedAtMs = if (meta.sessionStartedAtMs > 0L) meta.sessionStartedAtMs else now,
                )
                meta
            }
            persistMetaAsync(snapshot)
            startInternal(viaService = notifyService)
        } else {
            val snapshot = synchronized(stateLock) {
                userTouchedEnabled = true
                meta = meta.copy(isEnabled = false)
                meta
            }
            persistMetaAsync(snapshot)
            stopInternal()
            if (notifyService) {
                stopForegroundService()
            }
            publishState(notice = "Always-On Trip Recorder paused — captured data stays ready to download.")
        }
    }

    internal fun onServiceStarted() {
        _state.update { it.copy(isServiceRunning = true) }
        val shouldStart = synchronized(stateLock) { meta.isEnabled }
        if (shouldStart) {
            startCollectors()
        }
    }

    internal fun onServiceStopped() {
        _state.update { it.copy(isServiceRunning = false) }
        val shouldStop = synchronized(stateLock) { !meta.isEnabled }
        if (shouldStop) {
            stopCollectors()
        }
    }

    private fun persistMetaAsync(snapshot: RecorderMetaState) {
        ioScope.launch {
            store.saveMeta(snapshot)
            cachedStorageBytes = store.storageBytes()
        }
    }

    private fun startInternal(viaService: Boolean) {
        startCollectors()
        if (viaService) {
            val intent = Intent(appContext, TripTelemetryForegroundService::class.java).apply {
                action = TripTelemetryForegroundService.ACTION_START
            }
            runCatching {
                ContextCompat.startForegroundService(appContext, intent)
            }.onFailure { err ->
                // Graceful fallback: still keep in-process recording alive while app stays active
                _state.update {
                    it.copy(
                        isEnabled = true,
                        isServiceRunning = false,
                        statusNotice = "Recording in active app session (background service unavailable: ${err.localizedMessage ?: "restricted"}).",
                    )
                }
            }
        }
        publishState(notice = "Always-On GPS + Gyro Recorder active (capturing bumps, rash events & toll crossings).")
    }

    private fun stopInternal() {
        stopCollectors()
    }

    private fun stopForegroundService() {
        runCatching {
            val intent = Intent(appContext, TripTelemetryForegroundService::class.java)
            appContext.stopService(intent)
        }
    }

    private fun startCollectors() {
        gpsTracker.refreshProviderFlags()
        gpsTracker.startTracking()
        imuTracker.start()

        synchronized(stateLock) {
            if (gpsCollectJob?.isActive != true) {
                gpsCollectJob = scope.launch {
                    gpsTracker.status.collect { gps ->
                        val fix = gps.latestFix ?: return@collect
                        val lat = fix.latitude ?: return@collect
                        val lon = fix.longitude ?: return@collect
                        onGpsFix(lat, lon, fix.speedKmh, gps.lastBearingDeg, fix.altitudeM, fix.accuracyM, gps.providerSource, gps.isMockLocation, fix.timestampMs)
                    }
                }
            }
            if (tickJob?.isActive != true) {
                tickJob = scope.launch {
                    while (synchronized(stateLock) { meta.isEnabled }) {
                        delay(1_000L)
                        refreshUpcomingTollsUi()
                        val now = System.currentTimeMillis()
                        val shouldNotify: Boolean
                        val metaToPersist: RecorderMetaState?
                        synchronized(stateLock) {
                            shouldNotify = now - lastNotifUpdateMs >= 4_000L
                            if (shouldNotify) lastNotifUpdateMs = now
                            metaToPersist = if (now - lastMetaPersistMs >= 8_000L) {
                                lastMetaPersistMs = now
                                meta
                            } else null
                        }
                        if (shouldNotify) {
                            notifCallback?.invoke(_state.value)
                        }
                        if (metaToPersist != null) {
                            persistMetaAsync(metaToPersist)
                        }
                    }
                }
            }
        }
    }

    private fun stopCollectors() {
        val gpsJob: Job?
        val tJob: Job?
        val snapshot: RecorderMetaState
        synchronized(stateLock) {
            gpsJob = gpsCollectJob
            gpsCollectJob = null
            tJob = tickJob
            tickJob = null
            snapshot = meta
        }
        gpsJob?.cancel()
        tJob?.cancel()
        imuTracker.stop()
        gpsTracker.stopTracking()
        persistMetaAsync(snapshot)
    }

    private fun onGpsFix(
        lat: Double,
        lon: Double,
        speedKmh: Double,
        bearingDeg: Float?,
        altitudeM: Double?,
        accuracyM: Float,
        provider: String,
        isMock: Boolean,
        tsMs: Long,
    ) {
        val prevLat: Double?
        val prevLon: Double?
        val prevTs: Long?
        synchronized(stateLock) {
            prevLat = lastAcceptedLat
            prevLon = lastAcceptedLon
            prevTs = lastAcceptedTsMs
        }
        val filter = GpsFixFilter.evaluate(prevLat, prevLon, prevTs, lat, lon, tsMs, accuracyM)
        if (!filter.accepted) {
            val rejected = synchronized(stateLock) {
                meta = meta.copy(gpsRejectedJumpCount = meta.gpsRejectedJumpCount + 1)
                meta.gpsRejectedJumpCount
            }
            _state.update {
                it.copy(
                    gpsRejectedJumpCount = rejected,
                    gpsQualityLabel = filter.rejectReason ?: "FILTERED",
                )
            }
            return
        }

        val deltaKm = filter.deltaKm
        val metaSnap: RecorderMetaState
        val candidatesSnapshot: List<AutoTollMatcher.TollGateCandidate>
        val lockedSnapshot: Set<String>
        synchronized(stateLock) {
            lastAcceptedLat = lat
            lastAcceptedLon = lon
            lastAcceptedTsMs = tsMs
            val nextDist = meta.gpsTotalDistanceKm + deltaKm
            val nextLegDist = if (meta.lastTollCrossing != null) meta.activeLegDistKm + deltaKm else meta.activeLegDistKm
            val nextLegMax = if (meta.lastTollCrossing != null) maxOf(meta.activeLegMaxSpeedKmh, speedKmh) else meta.activeLegMaxSpeedKmh
            meta = meta.copy(
                gpsPointsCount = meta.gpsPointsCount + 1,
                gpsTotalDistanceKm = nextDist,
                activeLegDistKm = nextLegDist,
                activeLegMaxSpeedKmh = nextLegMax,
            )
            metaSnap = meta
            candidatesSnapshot = cachedRouteTolls + cachedOverpassTolls + catalogTolls
            lockedSnapshot = lockedTollIds.toSet()
        }

        val qualityLabel = when {
            isMock -> "MOCK ±${accuracyM.toInt()}m"
            accuracyM <= 10f -> "EXCELLENT ±${accuracyM.toInt()}m"
            accuracyM <= 25f -> "GOOD ±${accuracyM.toInt()}m"
            else -> "WEAK ±${accuracyM.toInt()}m"
        }

        val point = RecordedGpsPoint(
            timestampMs = tsMs,
            lat = lat,
            lon = lon,
            speedKmh = speedKmh,
            bearingDeg = bearingDeg,
            altitudeM = altitudeM,
            accuracyM = accuracyM,
            provider = provider,
            isMock = isMock,
            roadName = currentRoadName,
            speedLimitKmh = currentSpeedLimitKmh,
            tollLegId = metaSnap.activeLegId,
        )
        ioScope.launch {
            store.appendGps(point)
            cachedStorageBytes = store.storageBytes()
        }

        // Auto-detect road & forward toll gates even with NO destination set!
        maybeScanRoadAndForwardTolls(lat, lon, bearingDeg, tsMs, force = false)

        // Automatic Toll Gate Crossing Detection (with hysteresis!)
        val mutableLocked = lockedSnapshot.toMutableSet()
        val crossed = AutoTollMatcher.detectCrossing(
            lat = lat,
            lon = lon,
            bearingDeg = bearingDeg,
            nowMs = tsMs,
            currentRoadName = currentRoadName,
            candidates = candidatesSnapshot,
            lockedTollIds = mutableLocked,
            lastCrossingAtMs = metaSnap.lastTollCrossing?.crossedAtMs ?: 0L,
        )
        synchronized(stateLock) {
            lockedTollIds.clear()
            lockedTollIds.addAll(mutableLocked)
        }
        if (crossed != null) {
            handleTollCrossing(crossed)
        }

        _state.update {
            it.copy(
                gpsPointsCount = metaSnap.gpsPointsCount,
                gpsTotalDistanceKm = metaSnap.gpsTotalDistanceKm,
                gpsQualityLabel = qualityLabel,
                autoDetectedRoadName = currentRoadName,
                autoDetectedHighwayClass = currentHighwayClass,
                storageBytes = cachedStorageBytes,
            )
        }
    }

    private fun onImuSample(sample: ImuMotionSample) {
        val fix = gpsTracker.status.value.latestFix
        val speedKmh = fix?.speedKmh ?: 0.0
        val (latSnap, lonSnap, legIdSnap) = synchronized(stateLock) {
            Triple(lastAcceptedLat, lastAcceptedLon, meta.activeLegId)
        }
        val events = detector.evaluate(
            timestampMs = sample.timestampMs,
            latG = sample.lateralG,
            longG = sample.longitudinalG,
            vertG = sample.verticalG,
            gyroXDegS = sample.gyroXDegS,
            gyroYDegS = sample.gyroYDegS,
            gyroZDegS = sample.gyroZDegS,
            hasGyro = sample.hasGyro,
            speedKmh = speedKmh,
            lat = latSnap ?: fix?.latitude,
            lon = lonSnap ?: fix?.longitude,
            roadName = currentRoadName,
            speedLimitKmh = currentSpeedLimitKmh,
            tollLegId = legIdSnap,
        )

        val nowMs = sample.timestampMs
        val shouldEmitUi: Boolean
        val metaSnap: RecorderMetaState
        val recentSnap: List<RecordedMotionEvent>
        val mapSnap: List<RecordedMotionEvent>
        synchronized(stateLock) {
            if (events.isNotEmpty()) {
                var m = meta
                for (ev in events) {
                    recentEvents.addFirst(ev)
                    while (recentEvents.size > 12) recentEvents.removeLast()
                    if (ev.lat != null && ev.lon != null) {
                        mapEvents.addFirst(ev)
                        while (mapEvents.size > 60) mapEvents.removeLast()
                    }
                    if (!ev.type.isRash) {
                        m = m.copy(
                            totalBumpCount = m.totalBumpCount + 1,
                            activeLegBumpCount = m.activeLegBumpCount + 1,
                            activeLegMildBumps = m.activeLegMildBumps + if (ev.severity == RoadEventSeverity.MILD) 1 else 0,
                            activeLegModBumps = m.activeLegModBumps + if (ev.severity == RoadEventSeverity.MODERATE) 1 else 0,
                            activeLegSevereBumps = m.activeLegSevereBumps + if (ev.severity == RoadEventSeverity.SEVERE) 1 else 0,
                        )
                    } else {
                        val pen = ev.severity.penaltyPoints
                        m = m.copy(
                            totalRashCount = m.totalRashCount + 1,
                            totalPenaltyPoints = m.totalPenaltyPoints + pen,
                            activeLegRashCount = m.activeLegRashCount + 1,
                            activeLegPenalty = m.activeLegPenalty + pen,
                            activeLegBrakeCount = m.activeLegBrakeCount + if (ev.type == RoadEventType.HARSH_BRAKE) 1 else 0,
                            activeLegAccelCount = m.activeLegAccelCount + if (ev.type == RoadEventType.HARSH_ACCEL) 1 else 0,
                            activeLegCornerCount = m.activeLegCornerCount + if (ev.type == RoadEventType.HARSH_CORNER) 1 else 0,
                            activeLegSwerveCount = m.activeLegSwerveCount + if (ev.type == RoadEventType.SWERVE) 1 else 0,
                            activeLegOverspeedCount = m.activeLegOverspeedCount + if (ev.type == RoadEventType.OVERSPEED) 1 else 0,
                        )
                    }
                }
                meta = m
            }
            shouldEmitUi = events.isNotEmpty() || (nowMs - lastUiGyroMs) >= 220L
            if (shouldEmitUi) {
                lastUiGyroMs = nowMs
            }
            metaSnap = meta
            recentSnap = if (shouldEmitUi) recentEvents.toList() else emptyList()
            mapSnap = if (shouldEmitUi) mapEvents.toList() else emptyList()
        }

        if (events.isNotEmpty()) {
            ioScope.launch {
                for (ev in events) {
                    store.appendMotionEvent(ev)
                }
                store.saveMeta(metaSnap)
                cachedStorageBytes = store.storageBytes()
            }
        }

        if (shouldEmitUi) {
            _state.update {
                it.copy(
                    liveGyro = LiveGyroSnapshot(
                        hasGyro = sample.hasGyro,
                        hasAccel = imuTracker.hasAccel,
                        usesLinearAccel = sample.usesLinearAccel,
                        accelXG = sample.lateralG,
                        accelYG = sample.longitudinalG,
                        accelZG = sample.verticalG,
                        gyroXDegS = sample.gyroXDegS,
                        gyroYDegS = sample.gyroYDegS,
                        gyroZDegS = sample.gyroZDegS,
                        peakG = detector.peakObservedG(),
                        sampleRateHz = sample.sampleRateHz,
                    ),
                    activeLegBumpCount = metaSnap.activeLegBumpCount,
                    activeLegRashCount = metaSnap.activeLegRashCount,
                    totalBumpCount = metaSnap.totalBumpCount,
                    totalRashCount = metaSnap.totalRashCount,
                    smoothnessScore = AutoTollMatcher.smoothnessFromPenalty(metaSnap.totalPenaltyPoints),
                    recentEvents = recentSnap,
                    mapMotionEvents = mapSnap,
                    storageBytes = cachedStorageBytes,
                )
            }
        }
    }

    private fun handleTollCrossing(crossing: DetectedTollCrossing) {
        val estLimit = currentSpeedLimitKmh ?: 80.0
        val prev: DetectedTollCrossing?
        val closedLeg: TollToTollLeg?
        val updatedMeta: RecorderMetaState
        synchronized(stateLock) {
            prev = meta.lastTollCrossing
            closedLeg = if (prev != null && (crossing.crossedAtMs - prev.crossedAtMs) >= 30_000L) {
                val elapsedSec = ((crossing.crossedAtMs - prev.crossedAtMs) / 1000L).coerceAtLeast(1L)
                val legDist = meta.activeLegDistKm.coerceAtLeast(
                    TollGeoUtils.haversineKm(prev.lat, prev.lon, crossing.lat, crossing.lon),
                )
                val avgKmh = (legDist / (elapsedSec / 3600.0)).coerceIn(0.0, 350.0)
                TollToTollLeg(
                    id = meta.activeLegId.ifBlank { "leg-${prev.crossedAtMs}" },
                    fromTollName = prev.tollName,
                    fromTollAtMs = prev.crossedAtMs,
                    fromLat = prev.lat,
                    fromLon = prev.lon,
                    toTollName = crossing.tollName,
                    toTollAtMs = crossing.crossedAtMs,
                    toLat = crossing.lat,
                    toLon = crossing.lon,
                    roadName = crossing.roadName.ifBlank { prev.roadName },
                    distanceKm = legDist,
                    elapsedSec = elapsedSec,
                    avgSpeedKmh = avgKmh,
                    maxSpeedKmh = meta.activeLegMaxSpeedKmh,
                    bumpCount = meta.activeLegBumpCount,
                    mildBumps = meta.activeLegMildBumps,
                    modBumps = meta.activeLegModBumps,
                    severeBumps = meta.activeLegSevereBumps,
                    rashCount = meta.activeLegRashCount,
                    harshBrakeCount = meta.activeLegBrakeCount,
                    harshAccelCount = meta.activeLegAccelCount,
                    harshCornerCount = meta.activeLegCornerCount,
                    swerveCount = meta.activeLegSwerveCount,
                    overspeedCount = meta.activeLegOverspeedCount,
                    smoothnessScore = AutoTollMatcher.smoothnessFromPenalty(meta.activeLegPenalty),
                    estimatedSpeedLimitKmh = estLimit,
                    wasWithinLimit = avgKmh <= estLimit + 1.5,
                ).also { leg ->
                    completedLegs.addFirst(leg)
                    while (completedLegs.size > 10) completedLegs.removeLast()
                }
            } else null

            updatedMeta = meta.copy(
                lastTollCrossing = crossing,
                activeLegId = "leg-${crossing.crossedAtMs}",
                activeLegDistKm = 0.0,
                activeLegMaxSpeedKmh = 0.0,
                activeLegBumpCount = 0,
                activeLegMildBumps = 0,
                activeLegModBumps = 0,
                activeLegSevereBumps = 0,
                activeLegRashCount = 0,
                activeLegBrakeCount = 0,
                activeLegAccelCount = 0,
                activeLegCornerCount = 0,
                activeLegSwerveCount = 0,
                activeLegOverspeedCount = 0,
                activeLegPenalty = 0,
            )
            meta = updatedMeta
        }

        ioScope.launch {
            if (closedLeg != null) store.appendTollLeg(closedLeg)
            store.appendTollCrossing(crossing)
            store.saveMeta(updatedMeta)
            cachedStorageBytes = store.storageBytes()
        }
        publishState(
            notice = "Toll Gate recorded: ${crossing.tollName}" +
                (prev?.let { " · Closed leg from ${it.tollName}" } ?: " · Tracking next toll-to-toll leg!"),
        )
    }

    fun markManualTollPassed(fallbackLat: Double?, fallbackLon: Double?) {
        val (lat, lon, candidatesSnapshot) = synchronized(stateLock) {
            Triple(lastAcceptedLat ?: fallbackLat, lastAcceptedLon ?: fallbackLon, cachedRouteTolls + cachedOverpassTolls + catalogTolls)
        }
        if (lat == null || lon == null || !TollGeoUtils.isValidCoord(lat, lon)) {
            publishState(notice = "Waiting for valid GPS coordinates to mark a toll crossing.")
            return
        }
        val nearest = candidatesSnapshot
            .filter { TollGeoUtils.haversineKm(lat, lon, it.lat, it.lon) <= 2.5 }
            .minByOrNull { TollGeoUtils.haversineKm(lat, lon, it.lat, it.lon) }
        val tollName = nearest?.name
            ?: if (currentRoadName.isNotBlank()) "$currentRoadName Toll Plaza" else "Toll Plaza (${String.format(Locale.US, "%.3f, %.3f", lat, lon)})"
        val crossing = DetectedTollCrossing(
            id = "tx-manual-${System.currentTimeMillis()}",
            tollName = tollName,
            roadName = currentRoadName,
            lat = lat,
            lon = lon,
            crossedAtMs = System.currentTimeMillis(),
            bearingDeg = gpsTracker.status.value.lastBearingDeg,
            isManual = true,
            source = "MANUAL",
        )
        handleTollCrossing(crossing)
        if (nearest != null) {
            synchronized(stateLock) { lockedTollIds.add(nearest.id) }
        }
    }

    fun setBumpSensitivity(sensitivity: BumpSensitivity) {
        detector.setSensitivity(sensitivity)
        val snapshot = synchronized(stateLock) {
            userTouchedSensitivity = true
            meta = meta.copy(bumpSensitivity = sensitivity)
            meta
        }
        persistMetaAsync(snapshot)
        publishState(notice = "Bump sensitivity set to ${sensitivity.label} (${sensitivity.thresholdG}g).")
    }

    fun refreshUpcomingTollsNow(fallbackLat: Double? = null, fallbackLon: Double? = null, fallbackBearing: Float? = null) {
        val (lat, lon) = synchronized(stateLock) {
            (lastAcceptedLat ?: fallbackLat) to (lastAcceptedLon ?: fallbackLon)
        }
        if (lat == null || lon == null) return
        val bearing = gpsTracker.status.value.lastBearingDeg ?: fallbackBearing
        maybeScanRoadAndForwardTolls(lat, lon, bearing, System.currentTimeMillis(), force = true)
    }

    fun exportData(format: TripExportFormat, shareViaSheet: Boolean) {
        val (metaSnap, smoothness) = synchronized(stateLock) {
            meta to AutoTollMatcher.smoothnessFromPenalty(meta.totalPenaltyPoints)
        }
        val peakG = detector.peakObservedG()
        ioScope.launch {
            val exported = runCatching {
                store.exportToFile(
                    format = format,
                    meta = metaSnap,
                    peakObservedG = peakG,
                    smoothnessScore = smoothness,
                    writeToDownloads = !shareViaSheet,
                )
            }.getOrNull()
            if (exported == null) {
                _state.update { it.copy(lastExportNotice = "Export failed — check device storage.") }
                return@launch
            }
            if (shareViaSheet) {
                store.launchShareSheet(exported)
                _state.update { it.copy(lastExportNotice = "Sharing ${exported.fileName} (${exported.content.length / 1024} KB).") }
            } else {
                _state.update {
                    it.copy(
                        lastExportNotice = "Saved to ${exported.savedDisplayLocation} (${(exported.content.length / 1024.0).roundToInt().coerceAtLeast(1)} KB).",
                    )
                }
            }
        }
    }

    fun clearAllRecordedData() {
        val resetMeta = synchronized(stateLock) {
            recentEvents.clear()
            mapEvents.clear()
            completedLegs.clear()
            lockedTollIds.clear()
            detector.reset()
            meta = RecorderMetaState(
                isEnabled = meta.isEnabled,
                sessionStartedAtMs = if (meta.isEnabled) System.currentTimeMillis() else 0L,
                bumpSensitivity = meta.bumpSensitivity,
            )
            cachedStorageBytes = 0L
            meta
        }
        ioScope.launch {
            store.clearAll()
            store.saveMeta(resetMeta)
            cachedStorageBytes = store.storageBytes()
            _state.update { it.copy(storageBytes = cachedStorageBytes) }
        }
        publishState(notice = "Recorded GPS, gyro/bump & toll-leg logs cleared.")
    }

    fun dismissNotices() {
        _state.update { it.copy(statusNotice = null, lastExportNotice = null) }
    }

    fun loadAllMotionEvents(): List<RecordedMotionEvent> = store.loadMotionEvents()

    private fun maybeScanRoadAndForwardTolls(
        lat: Double,
        lon: Double,
        bearingDeg: Float?,
        nowMs: Long,
        force: Boolean,
    ) {
        val shouldScanRoad: Boolean
        val shouldScanTolls: Boolean
        synchronized(stateLock) {
            val movedRoadKm = if (lastRoadScanLat != null && lastRoadScanLon != null) {
                TollGeoUtils.haversineKm(lastRoadScanLat ?: lat, lastRoadScanLon ?: lon, lat, lon)
            } else Double.MAX_VALUE
            shouldScanRoad = !forceOfflineMode && (force || movedRoadKm >= 0.6 || nowMs - lastRoadScanMs >= 60_000L)
            if (shouldScanRoad) {
                lastRoadScanLat = lat
                lastRoadScanLon = lon
                lastRoadScanMs = nowMs
            }

            val movedTollKm = if (lastTollScanLat != null && lastTollScanLon != null) {
                TollGeoUtils.haversineKm(lastTollScanLat ?: lat, lastTollScanLon ?: lon, lat, lon)
            } else Double.MAX_VALUE
            shouldScanTolls = !forceOfflineMode && (force || movedTollKm >= 3.0 || nowMs - lastTollScanMs >= 45_000L)
            if (shouldScanTolls) {
                lastTollScanLat = lat
                lastTollScanLon = lon
                lastTollScanMs = nowMs
            }
        }
        if (shouldScanRoad) {
            scope.launch {
                val info = runCatching {
                    OnlineRoadIntelligenceClient.reverseGeocode(appContext, lat, lon, forceOffline = false)
                }.getOrNull()
                if (info != null) {
                    info.roadName?.takeIf { it.isNotBlank() }?.let { currentRoadName = it }
                    info.highwayType?.takeIf { it.isNotBlank() }?.let { currentHighwayClass = it }
                    info.countryCode?.takeIf { it.isNotBlank() }?.let { currentCountryCode = it }
                }
            }
        }

        if (shouldScanTolls) {
            scope.launch {
                val tolls = runCatching {
                    OnlineRoadIntelligenceClient.fetchForwardTollBooths(
                        lat = lat,
                        lon = lon,
                        bearingDeg = bearingDeg,
                        forceOffline = false,
                    )
                }.getOrDefault(emptyList())
                if (tolls.isNotEmpty()) {
                    synchronized(stateLock) { cachedOverpassTolls = tolls }
                    refreshUpcomingTollsUi()
                }
            }
        }
    }

    private fun refreshUpcomingTollsUi() {
        val fix = gpsTracker.status.value.latestFix
        val speed = fix?.speedKmh ?: 0.0
        val bearing = gpsTracker.status.value.lastBearingDeg
        val (lat, lon, metaSnap, candidatesSnap, legsSnap) = synchronized(stateLock) {
            arrayOf(
                lastAcceptedLat ?: fix?.latitude,
                lastAcceptedLon ?: fix?.longitude,
                meta,
                cachedRouteTolls + cachedOverpassTolls + catalogTolls,
                completedLegs.toList(),
            )
        }.let { arr ->
            @Suppress("UNCHECKED_CAST")
            Tuple5(
                arr[0] as Double?,
                arr[1] as Double?,
                arr[2] as RecorderMetaState,
                arr[3] as List<AutoTollMatcher.TollGateCandidate>,
                arr[4] as List<TollToTollLeg>,
            )
        }
        val upcoming = if (lat != null && lon != null) {
            AutoTollMatcher.rankUpcomingTolls(
                lat = lat,
                lon = lon,
                bearingDeg = bearing,
                speedKmh = speed,
                currentRoadName = currentRoadName,
                candidates = candidatesSnap,
                lastCrossedTollId = metaSnap.lastTollCrossing?.id,
            )
        } else emptyList()
        val nextToll = upcoming.firstOrNull()
        val legTiming = AutoTollMatcher.computeActiveLegTiming(
            lastCrossing = metaSnap.lastTollCrossing,
            upcomingToll = nextToll,
            drivenLegDistKm = metaSnap.activeLegDistKm,
            speedLimitKmh = currentSpeedLimitKmh ?: 80.0,
            safetyBufferSec = safetyBufferSec,
            nowMs = System.currentTimeMillis(),
        )
        _state.update {
            it.copy(
                upcomingToll = nextToll,
                nearbyTollCandidates = upcoming,
                lastTollCrossing = metaSnap.lastTollCrossing,
                activeTollLegElapsedSec = legTiming.elapsedSec,
                activeTollLegDistKm = metaSnap.activeLegDistKm,
                activeTollLegAvgKmh = legTiming.avgSpeedKmh,
                activeTollLegMinLegalSec = legTiming.minLegalSec,
                activeTollLegWaitSec = legTiming.waitSec,
                activeTollLegVerdict = legTiming.verdict,
                activeLegBumpCount = metaSnap.activeLegBumpCount,
                activeLegRashCount = metaSnap.activeLegRashCount,
                completedTollLegs = legsSnap,
                autoDetectedRoadName = currentRoadName,
                autoDetectedHighwayClass = currentHighwayClass,
            )
        }
    }

    private fun publishState(notice: String?) {
        val (metaSnap, recentSnap, mapSnap, legsSnap) = synchronized(stateLock) {
            Tuple4(meta, recentEvents.toList(), mapEvents.toList(), completedLegs.toList())
        }
        _state.update {
            it.copy(
                isEnabled = metaSnap.isEnabled,
                sessionStartedAtMs = metaSnap.sessionStartedAtMs,
                bumpSensitivity = metaSnap.bumpSensitivity,
                gpsPointsCount = metaSnap.gpsPointsCount,
                gpsRejectedJumpCount = metaSnap.gpsRejectedJumpCount,
                gpsTotalDistanceKm = metaSnap.gpsTotalDistanceKm,
                lastTollCrossing = metaSnap.lastTollCrossing,
                activeLegBumpCount = metaSnap.activeLegBumpCount,
                activeLegRashCount = metaSnap.activeLegRashCount,
                totalBumpCount = metaSnap.totalBumpCount,
                totalRashCount = metaSnap.totalRashCount,
                smoothnessScore = AutoTollMatcher.smoothnessFromPenalty(metaSnap.totalPenaltyPoints),
                recentEvents = recentSnap,
                mapMotionEvents = mapSnap,
                completedTollLegs = legsSnap,
                storageBytes = cachedStorageBytes,
                statusNotice = notice ?: it.statusNotice,
            )
        }
        refreshUpcomingTollsUi()
    }

    private data class Tuple4<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
    private data class Tuple5<A, B, C, D, E>(val a: A, val b: B, val c: C, val d: D, val e: E)

    companion object {
        @Volatile private var instance: TripTelemetryRecorderController? = null

        fun getInstance(context: Context): TripTelemetryRecorderController =
            instance ?: synchronized(this) {
                instance ?: TripTelemetryRecorderController(context.applicationContext).also { instance = it }
            }
    }
}

/**
 * Android foreground service (`foregroundServiceType="location"`) keeping GPS + IMU/gyro +
 * bump/rash + automatic toll-gate recording alive reliably whenever Always-On Recorder is enabled.
 */
class TripTelemetryForegroundService : Service() {
    private lateinit var controller: TripTelemetryRecorderController

    override fun onCreate() {
        super.onCreate()
        controller = TripTelemetryRecorderController.getInstance(this)
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            controller.setEnabled(false, notifyService = false)
            controller.onServiceStopped()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val notif = buildNotification(controller.state.value)
        val started = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIF_ID, notif, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
            } else {
                startForeground(NOTIF_ID, notif)
            }
            true
        }.getOrDefault(false)

        if (!started) {
            controller.onServiceStopped()
            stopSelf()
            return START_NOT_STICKY
        }

        controller.attachNotificationCallback { st ->
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            nm?.notify(NOTIF_ID, buildNotification(st))
        }
        controller.onServiceStarted()
        // Use START_NOT_STICKY so Android 12–15+ never throws ForegroundServiceStartNotAllowedException
        // on background sticky restart without ACCESS_BACKGROUND_LOCATION.
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        controller.attachNotificationCallback(null)
        controller.onServiceStopped()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "OpenOBD Trip & Road Recorder",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Persistent GPS, gyro, bump, rash driving & toll crossing recorder"
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(st: TripRecorderState): Notification {
        val stopIntent = Intent(this, TripTelemetryForegroundService::class.java).apply { action = ACTION_STOP }
        val stopPending = PendingIntent.getService(
            this,
            101,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
        val openPending = launchIntent?.let {
            PendingIntent.getActivity(this, 102, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        }
        val title = buildString {
            append("Trip Recorder ON")
            if (st.autoDetectedRoadName.isNotBlank()) append(" · ${st.autoDetectedRoadName}")
        }
        val body = buildString {
            append("${st.gpsPointsCount} GPS · ${st.totalBumpCount} bumps · ${st.totalRashCount} rash · Score ${st.smoothnessScore}")
            st.upcomingToll?.let { append(" · Next: ${it.name} (${String.format(Locale.US, "%.1f", it.distanceKm)} km)") }
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(title)
            .setContentText(body)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPending)
            .addAction(android.R.drawable.ic_media_pause, "Stop", stopPending)
            .build()
    }

    companion object {
        const val ACTION_START = "com.example.openobd.action.START_TRIP_RECORDER"
        const val ACTION_STOP = "com.example.openobd.action.STOP_TRIP_RECORDER"
        private const val CHANNEL_ID = "openobd_trip_recorder"
        private const val NOTIF_ID = 4108
    }
}
