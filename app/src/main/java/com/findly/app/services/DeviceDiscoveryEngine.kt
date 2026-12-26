package com.findly.app.services

import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import com.findly.app.R
import com.findly.app.data.ConnectionState
import com.findly.app.data.ConnectionTimelineEntity
import com.findly.app.data.DiscoveryEventEntity
import com.findly.app.data.DiscoveryProfile
import com.findly.app.data.FindlyDao
import com.findly.app.data.FindlyPreferences
import com.findly.app.data.LocationRecordEntity
import com.findly.app.data.PairedDeviceEntity
import com.findly.app.features.bluetooth.BleDiscoveryManager
import com.findly.app.features.bluetooth.BluetoothClassicManager
import com.findly.app.features.compatibility.HardwareCompatibilityInspector
import com.findly.app.features.discovery.AcousticFinderManager
import com.findly.app.features.discovery.BreadcrumbTrailTracker
import com.findly.app.features.discovery.NearbyDiscoveryManager
import com.findly.app.features.discovery.SensorGuidanceManager
import com.findly.app.features.location.LocationSyncManager
import com.findly.app.features.uwb.UwbDiscoveryManager
import com.findly.app.features.wifi.RoomCalibrationManager
import com.findly.app.features.wifi.WifiAdvancedManagers
import com.findly.app.features.wifi.WifiLocalNetworkManager
import com.findly.app.security.FindlyCrypto
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Centralized multi-technology discovery engine.
 * Coordinates BLE, Bluetooth Classic, Wi-Fi Local (NSD/TCP), Wi-Fi Direct, Wi-Fi Aware,
 * Wi-Fi RTT, UWB, Nearby Connections, GPS/GNSS, Cellular, and Orientation Sensors.
 */
class DeviceDiscoveryEngine(
    private val context: Context,
    private val dao: FindlyDao,
    private val preferences: FindlyPreferences,
    val crypto: FindlyCrypto
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val compatibilityInspector = HardwareCompatibilityInspector(context)
    val bleManager = BleDiscoveryManager(context, crypto)
    val btClassicManager = BluetoothClassicManager(context)
    val wifiLocalManager = WifiLocalNetworkManager(context, crypto, scope)
    val wifiAdvanced = WifiAdvancedManagers(context)
    val uwbManager = UwbDiscoveryManager(context, scope)
    val nearbyManager = NearbyDiscoveryManager(context, crypto)
    val locationSyncManager = LocationSyncManager(context)
    val sensorGuidance = SensorGuidanceManager(context)
    val acousticFinder = AcousticFinderManager(context)
    val roomCalibration = RoomCalibrationManager(context, dao)
    val breadcrumbTracker = BreadcrumbTrailTracker(
        context = context,
        azimuthProvider = { sensorGuidance.azimuthDegrees.value },
        rssiProvider = { bleManager.result.value.filteredSignalDbm }
    )

    private val _targetDevice = MutableStateFlow<PairedDeviceEntity?>(null)
    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _homeSearchMode = MutableStateFlow(false)
    val homeSearchMode: StateFlow<Boolean> = _homeSearchMode.asStateFlow()

    private val _lastSummary = MutableStateFlow<SearchSessionSummary?>(null)
    val lastSummary: StateFlow<SearchSessionSummary?> = _lastSummary.asStateFlow()

    private val _unpairedRemoteIds = MutableStateFlow<Set<String>>(emptySet())
    val unpairedRemoteIds: StateFlow<Set<String>> = _unpairedRemoteIds.asStateFlow()

    private val _lastPingLatencyMs = MutableStateFlow<Long?>(null)
    val lastPingLatencyMs: StateFlow<Long?> = _lastPingLatencyMs.asStateFlow()

    private var sessionStartMs: Long = 0L
    private var initialDistanceMeters: Float? = null
    private var lastLoggedTech: DiscoveryTechnology? = null
    private var heartbeatJob: Job? = null

    val assessment: StateFlow<UnifiedDiscoveryAssessment> = combine(
        bleManager.result,
        btClassicManager.result,
        wifiLocalManager.result,
        wifiAdvanced.directResult,
        wifiAdvanced.awareResult,
        wifiAdvanced.rttResult,
        uwbManager.result,
        nearbyManager.result,
        locationSyncManager.gpsResult,
        locationSyncManager.cellularResult,
        _targetDevice
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        val results = listOf(
            arr[0] as TechnologyResult,
            arr[1] as TechnologyResult,
            arr[2] as TechnologyResult,
            arr[3] as TechnologyResult,
            arr[4] as TechnologyResult,
            arr[5] as TechnologyResult,
            arr[6] as TechnologyResult,
            arr[7] as TechnologyResult,
            arr[8] as TechnologyResult,
            arr[9] as TechnologyResult
        ).associateBy { it.technology }
        val device = arr[10] as PairedDeviceEntity?
        buildAssessment(device, results)
    }.stateIn(
        scope = scope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = UnifiedDiscoveryAssessment(
            targetDeviceId = null,
            primaryTechnology = null,
            feedbackBanner = "Ready to search",
            proximityLabel = "Idle",
            signalTrend = SignalTrend.INSUFFICIENT_DATA,
            estimatedDistanceMeters = null,
            directionAzimuthDegrees = null,
            isDirectionalSupported = false,
            isDeviceReachable = false,
            results = emptyMap(),
            recommendation = null
        )
    )

    init {
        locationSyncManager.startMonitoringConnectivity()
        wireSharingCallbacks()
        startPassiveEcosystem()
    }

    /**
     * Automatically starts local Wi-Fi NSD/TCP listener, BLE advertising (if permitted),
     * and Nearby advertising so paired phones can find each other as soon as the app is open.
     */
    fun startPassiveEcosystem() {
        scope.launch {
            val s = preferences.settingsFlow.first()
            if (s.deviceRole != com.findly.app.data.DeviceRole.FINDER) {
                wifiLocalManager.startServerAndRegisterNsd()
                bleManager.startAdvertisingAndGattServer()
                nearbyManager.startAdvertising()
            }
        }
    }

    /**
     * Lightweight auto-ping loop while the app is open so paired devices
     * automatically transition from OFFLINE -> ONLINE when reachable on the same Wi-Fi.
     */
    fun startAutoHeartbeat(targetDeviceId: String?) {
        heartbeatJob?.cancel()
        if (targetDeviceId == null) {
            wifiLocalManager.startDiscovery(null)
            return
        }
        wifiLocalManager.startDiscovery(targetDeviceId)
        heartbeatJob = scope.launch {
            while (isActive) {
                wifiLocalManager.startServerAndRegisterNsd()
                wifiLocalManager.pingRemote(targetDeviceId)
                // Mark offline if no sync for > 25s
                val dev = dao.getDeviceOnce(targetDeviceId)
                if (dev != null && dev.lastConnectionState == ConnectionState.ONLINE) {
                    val last = dev.lastSyncMs ?: 0L
                    if (System.currentTimeMillis() - last > 25_000L) {
                        dao.updateDevice(dev.copy(lastConnectionState = ConnectionState.OFFLINE))
                    }
                }
                delay(6_000L)
            }
        }
    }

    fun stopAutoHeartbeat() {
        heartbeatJob?.cancel()
        heartbeatJob = null
    }

    private fun wireSharingCallbacks() {
        val telemetryProvider: () -> DeviceTelemetryPayload = {
            val snap = locationSyncManager.readConnectivitySnapshot()
            DeviceTelemetryPayload(
                deviceId = crypto.getOrCreateLocalDeviceId(),
                deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
                modelName = Build.MODEL,
                batteryPercent = locationSyncManager.readBatteryPercent(),
                bluetoothAvailable = bleManager.result.value.hardwareAvailability == CapabilityStatus.SUPPORTED,
                wifiAvailable = snap.wifiConnected,
                internetAvailable = snap.internetAvailable
            )
        }
        val onRemoteTelemetry: (DeviceTelemetryPayload) -> Unit = { payload ->
            _unpairedRemoteIds.value = _unpairedRemoteIds.value - payload.deviceId
            scope.launch(Dispatchers.IO) {
                val existing = dao.getDeviceOnce(payload.deviceId) ?: return@launch
                val updated = existing.copy(
                    lastSeenMs = payload.timestampMs,
                    lastSyncMs = System.currentTimeMillis(),
                    lastBatteryPercent = payload.batteryPercent.takeIf { it >= 0 } ?: existing.lastBatteryPercent,
                    lastBluetoothAvailable = payload.bluetoothAvailable,
                    lastWifiAvailable = payload.wifiAvailable,
                    lastInternetAvailable = payload.internetAvailable,
                    lastKnownLat = payload.latitude ?: existing.lastKnownLat,
                    lastKnownLng = payload.longitude ?: existing.lastKnownLng,
                    lastKnownAccuracyMeters = payload.accuracyMeters ?: existing.lastKnownAccuracyMeters,
                    lastConnectionState = ConnectionState.ONLINE
                )
                dao.updateDevice(updated)
                dao.insertTimelineEvent(
                    ConnectionTimelineEntity(
                        deviceId = payload.deviceId,
                        eventType = "SYNCED",
                        isRecorded = true,
                        detail = "Authenticated telemetry sync (Battery ${payload.batteryPercent}%)",
                        timestampMs = System.currentTimeMillis()
                    )
                )
                if (payload.latitude != null && payload.longitude != null) {
                    dao.insertLocationRecord(
                        LocationRecordEntity(
                            deviceId = payload.deviceId,
                            latitude = payload.latitude,
                            longitude = payload.longitude,
                            accuracyMeters = payload.accuracyMeters ?: 25f,
                            batteryPercent = payload.batteryPercent.takeIf { it >= 0 },
                            source = "Authenticated Peer Sync",
                            timestampMs = payload.timestampMs
                        )
                    )
                }
            }
        }
        val onCommand: (String, String) -> Unit = { senderId, cmd ->
            scope.launch(Dispatchers.Main) {
                val device = dao.getDeviceOnce(senderId)
                val s = preferences.settingsFlow.first()
                if (device != null && !device.isSharingPaused && device.allowSoundRequests) {
                    when (cmd) {
                        "FLASH_ONLY" -> acousticFinder.triggerFlashOnly(device.displayName)
                        "VIBRATE_ONLY" -> acousticFinder.triggerVibrateOnly(device.displayName)
                        else -> acousticFinder.startSoundIfAllowed(
                            requesterName = device.displayName,
                            enableFlashlight = s.flashlightAlertEnabled,
                            enableHaptic = s.hapticAlertEnabled,
                            escalating = s.escalatingChimeEnabled,
                            allowDndOverride = s.allowDndOverrideOnRing,
                            sosMorse = s.sosFlashPattern
                        )
                    }
                }
            }
        }

        val onIncomingPair: (String, String, String, String) -> Unit = { senderId, senderName, senderModel, token ->
            scope.launch(Dispatchers.IO) {
                val secret = crypto.deriveSharedSecretHex(senderId, token)
                crypto.storeSharedSecret(senderId, secret)
                val entity = PairedDeviceEntity(
                    deviceId = senderId,
                    displayName = senderName,
                    modelName = senderModel,
                    pairedAtMs = System.currentTimeMillis(),
                    lastSeenMs = System.currentTimeMillis(),
                    lastSyncMs = System.currentTimeMillis(),
                    lastConnectionState = ConnectionState.ONLINE
                )
                dao.upsertDevice(entity)
                dao.insertTimelineEvent(
                    ConnectionTimelineEntity(
                        deviceId = senderId,
                        eventType = "PAIRED",
                        isRecorded = true,
                        detail = "Mutual 2-way pairing accepted from $senderName",
                        timestampMs = System.currentTimeMillis()
                    )
                )
                preferences.setSelectedDeviceId(senderId)
            }
        }

        wifiLocalManager.setCallbacks(
            localNameProvider = { "${Build.MANUFACTURER} ${Build.MODEL}".trim() },
            telemetryProvider = telemetryProvider,
            onRemoteTelemetry = onRemoteTelemetry,
            onPlaySoundRequested = onCommand,
            onIncomingPairAccepted = onIncomingPair,
            onRemoteUnpaired = { id -> _unpairedRemoteIds.value = _unpairedRemoteIds.value + id },
            onLatencyMeasured = { ms -> _lastPingLatencyMs.value = ms }
        )
        nearbyManager.setCallbacks(telemetryProvider, onRemoteTelemetry) { id -> onCommand(id, "PLAY_SOUND") }
        bleManager.setSoundRequestHandler { id -> onCommand(id, "PLAY_SOUND") }
    }

    fun setHomeSearchMode(enabled: Boolean) {
        _homeSearchMode.value = enabled
    }

    fun startDeviceSharingMode() {
        bleManager.startAdvertisingAndGattServer()
        wifiLocalManager.startServerAndRegisterNsd()
        nearbyManager.startAdvertising()
    }

    fun stopDeviceSharingMode() {
        bleManager.stopAdvertisingAndGattServer()
        wifiLocalManager.stopServerAndUnregisterNsd()
        nearbyManager.stopAdvertising()
    }

    fun startNearbySearch(device: PairedDeviceEntity, profile: DiscoveryProfile) {
        _targetDevice.value = device
        _isSearching.value = true
        sessionStartMs = System.currentTimeMillis()
        initialDistanceMeters = null
        lastLoggedTech = null

        val effectiveProfile = if (_homeSearchMode.value) DiscoveryProfile.ACTIVE_SEARCH else profile

        bleManager.startScanning(device.deviceId, effectiveProfile)
        btClassicManager.refresh(device.displayName)
        wifiLocalManager.startDiscovery(device.deviceId)
        nearbyManager.startDiscovery(device.deviceId)
        uwbManager.startRangingIfSupported()
        wifiAdvanced.startDiscovery(device.displayName)
        sensorGuidance.start()
        breadcrumbTracker.start()
        FindlyForegroundService.updateFindingNotification(context, "Scanning for ${device.displayName}...")

        scope.launch(Dispatchers.IO) {
            locationSyncManager.fetchBestLocation()
            dao.insertTimelineEvent(
                ConnectionTimelineEntity(
                    deviceId = device.deviceId,
                    eventType = "DISCOVERY_STARTED",
                    isRecorded = true,
                    detail = "Started ${if (_homeSearchMode.value) "Home Search" else effectiveProfile.label} session",
                    timestampMs = System.currentTimeMillis()
                )
            )
        }
    }

    fun stopNearbySearch() {
        if (!_isSearching.value) return
        _isSearching.value = false
        val currentAssessment = assessment.value
        val now = System.currentTimeMillis()
        val used = currentAssessment.results.values
            .filter { it.detectionStatus == DetectionStatus.DETECTED || it.detectionStatus == DetectionStatus.CONNECTED }
            .map { it.technology }
        val finalDist = currentAssessment.estimatedDistanceMeters
        val improved = (initialDistanceMeters != null && finalDist != null && finalDist < initialDistanceMeters!!) ||
            currentAssessment.signalTrend == SignalTrend.GETTING_CLOSER

        _lastSummary.value = SearchSessionSummary(
            startedAtMs = sessionStartMs,
            endedAtMs = now,
            durationSeconds = ((now - sessionStartMs) / 1000L).coerceAtLeast(1L),
            technologiesUsed = used,
            lastSuccessfulDetectionMs = currentAssessment.results.values
                .filter { it.detectionStatus == DetectionStatus.DETECTED || it.detectionStatus == DetectionStatus.CONNECTED }
                .maxOfOrNull { it.timestampMs },
            finalTrend = currentAssessment.signalTrend,
            proximityImproved = improved,
            deviceReached = currentAssessment.isDeviceReachable
        )

        bleManager.stopScanning()
        wifiLocalManager.stopDiscovery()
        nearbyManager.stopDiscovery()
        uwbManager.stopRanging()
        wifiAdvanced.stopDiscovery()
        sensorGuidance.stop()
        breadcrumbTracker.stop()
        FindlyForegroundService.stopFindingNotification(context)
    }

    fun confirmDeviceFound(deviceId: String) {
        acousticFinder.stopSound()
        stopNearbySearch()
        scope.launch(Dispatchers.IO) {
            dao.insertTimelineEvent(
                ConnectionTimelineEntity(
                    deviceId = deviceId,
                    eventType = "FOUND_CONFIRMED",
                    isRecorded = true,
                    detail = "User confirmed device recovery",
                    timestampMs = System.currentTimeMillis()
                )
            )
        }
    }

    fun checkLowBatteryAlert(device: PairedDeviceEntity, notifyEnabled: Boolean) {
        val pct = device.lastBatteryPercent ?: return
        if (notifyEnabled && pct in 1..15) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val notif = NotificationCompat.Builder(context, FindlyNotificationChannels.CHANNEL_ALERTS)
                .setSmallIcon(R.drawable.ic_tile_radar)
                .setContentTitle("${device.displayName} Battery Low ($pct%)")
                .setContentText("Find your phone soon before its battery runs out.")
                .setAutoCancel(true)
                .build()
            nm.notify(device.deviceId.hashCode(), notif)
        }
    }

    fun requestPlaySound(deviceId: String): Boolean {
        val sentWifi = wifiLocalManager.sendPlaySound(deviceId)
        val sentNearby = nearbyManager.sendPlaySound(deviceId)
        if (sentWifi || sentNearby) {
            scope.launch(Dispatchers.IO) {
                dao.insertTimelineEvent(
                    ConnectionTimelineEntity(
                        deviceId = deviceId,
                        eventType = "SOUND_REQUESTED",
                        isRecorded = true,
                        detail = "Sent authenticated Play Sound request",
                        timestampMs = System.currentTimeMillis()
                    )
                )
            }
        }
        return sentWifi || sentNearby
    }

    private fun buildAssessment(
        device: PairedDeviceEntity?,
        results: Map<DiscoveryTechnology, TechnologyResult>
    ): UnifiedDiscoveryAssessment {
        val activeHits = results.values
            .filter { it.detectionStatus == DetectionStatus.DETECTED || it.detectionStatus == DetectionStatus.CONNECTED }
            .sortedBy { it.technology.priority }

        val primary = activeHits.firstOrNull()
        val bleRes = results[DiscoveryTechnology.BLE]
        val wifiRes = results[DiscoveryTechnology.WIFI_LOCAL]
        val uwbRes = results[DiscoveryTechnology.UWB]
        val trend = bleManager.currentTrend()

        val estDist = primary?.distanceMeters ?: bleRes?.distanceMeters
        if (initialDistanceMeters == null && estDist != null) {
            initialDistanceMeters = estDist
        }

        if (primary != null && device != null && primary.technology != lastLoggedTech) {
            lastLoggedTech = primary.technology
            scope.launch(Dispatchers.IO) {
                dao.insertDiscoveryEvent(
                    DiscoveryEventEntity(
                        deviceId = device.deviceId,
                        technology = primary.technology.displayName,
                        status = primary.detectionStatus.label,
                        signalStrengthDbm = primary.signalStrengthDbm,
                        distanceMeters = primary.distanceMeters,
                        confidence = primary.confidence,
                        timestampMs = primary.timestampMs,
                        notes = primary.connectionStatus
                    )
                )
            }
        }

        val reachable = activeHits.any {
            it.technology != DiscoveryTechnology.GPS_GNSS && it.technology != DiscoveryTechnology.CELLULAR
        }

        val banner = when {
            uwbRes?.detectionStatus == DetectionStatus.DETECTED -> "Precision UWB ranging active"
            bleRes?.detectionStatus == DetectionStatus.DETECTED || bleRes?.detectionStatus == DetectionStatus.CONNECTED ->
                trend.label
            wifiRes?.detectionStatus == DetectionStatus.DETECTED || wifiRes?.detectionStatus == DetectionStatus.CONNECTED ->
                "Device reachable on local Wi-Fi"
            reachable -> "Device detected via ${primary?.technology?.displayName}"
            _isSearching.value -> "Scanning across available radios..."
            else -> "Device unavailable nearby"
        }

        val proxLabel = when {
            estDist != null && estDist < 1.8f -> "Device is nearby"
            reachable -> "Device detected"
            _isSearching.value -> "Searching"
            else -> "Device unavailable"
        }

        val rec = computeRecommendation(device, results)

        return UnifiedDiscoveryAssessment(
            targetDeviceId = device?.deviceId,
            primaryTechnology = primary?.technology,
            feedbackBanner = banner,
            proximityLabel = proxLabel,
            signalTrend = trend,
            estimatedDistanceMeters = estDist,
            directionAzimuthDegrees = uwbRes?.azimuthDegrees,
            isDirectionalSupported = uwbRes?.azimuthDegrees != null,
            isDeviceReachable = reachable,
            results = results,
            recommendation = rec
        )
    }

    private fun computeRecommendation(
        device: PairedDeviceEntity?,
        results: Map<DiscoveryTechnology, TechnologyResult>
    ): SmartRecommendation? {
        val ble = results[DiscoveryTechnology.BLE]
        val wifi = results[DiscoveryTechnology.WIFI_LOCAL]
        val uwb = results[DiscoveryTechnology.UWB]

        return when {
            ble?.permissionAvailability == false -> SmartRecommendation(
                title = "Grant Bluetooth permissions",
                reason = "BLE discovery is unavailable until Bluetooth permissions are granted.",
                actionLabel = "Review Permissions",
                actionKey = "permissions"
            )
            uwb?.detectionStatus == DetectionStatus.DETECTED -> SmartRecommendation(
                title = "Use Precision UWB",
                reason = "UWB hardware is actively ranging this device.",
                actionLabel = "Open Find Nearby",
                actionKey = "find_nearby"
            )
            ble?.detectionStatus == DetectionStatus.DETECTED -> SmartRecommendation(
                title = "Bluetooth signal detected",
                reason = "Start proximity search to follow RSSI signal strength.",
                actionLabel = "Find Nearby",
                actionKey = "find_nearby"
            )
            wifi?.detectionStatus == DetectionStatus.DETECTED || wifi?.detectionStatus == DetectionStatus.CONNECTED -> SmartRecommendation(
                title = "Reachable on local Wi-Fi",
                reason = "Device is on the same Wi-Fi network. Try playing a sound.",
                actionLabel = "Play Sound",
                actionKey = "play_sound"
            )
            device?.lastKnownLat != null -> SmartRecommendation(
                title = "Device not detected nearby",
                reason = "Inspect the last-known synchronized location on the map.",
                actionLabel = "View Location",
                actionKey = "last_location"
            )
            else -> null
        }
    }
}
