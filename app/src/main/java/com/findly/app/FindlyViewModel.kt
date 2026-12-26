package com.findly.app

import android.app.Application
import android.widget.Toast
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.findly.app.data.ConnectionState
import com.findly.app.data.ConnectionTimelineEntity
import com.findly.app.data.DeviceRole
import com.findly.app.data.DiscoveryEventEntity
import com.findly.app.data.DiscoveryProfile
import com.findly.app.data.FindlyUserSettings
import com.findly.app.data.LocationRecordEntity
import com.findly.app.data.PairedDeviceEntity
import com.findly.app.data.RoomFingerprintEntity
import com.findly.app.designsystem.AppearanceMode
import com.findly.app.designsystem.FindlyThemeId
import com.findly.app.features.location.CloudRelayManager
import com.findly.app.security.PairingPayload
import com.findly.app.services.FindlyForegroundService
import com.findly.app.services.HardwareCapabilityItem
import com.findly.app.services.LocationSyncWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class FindlyViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as FindlyApplication
    private val dao = app.database.dao()
    val prefs = app.preferences
    val crypto = app.crypto
    val engine = app.discoveryEngine
    val cloudRelay = CloudRelayManager(crypto)

    val settings: StateFlow<FindlyUserSettings> = prefs.settingsFlow.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        FindlyUserSettings()
    )

    val pairedDevices: StateFlow<List<PairedDeviceEntity>> = dao.observePairedDevices().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val selectedDevice: StateFlow<PairedDeviceEntity?> = combine(
        pairedDevices,
        settings
    ) { list, s ->
        list.firstOrNull { it.deviceId == s.selectedDeviceId } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val discoveryHistory: StateFlow<List<DiscoveryEventEntity>> = dao.observeAllDiscoveryEvents().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val timelineEvents: StateFlow<List<ConnectionTimelineEntity>> = dao.observeAllTimeline().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    val roomFingerprints: StateFlow<List<RoomFingerprintEntity>> = dao.observeRoomFingerprints().stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList()
    )

    private val _capabilities = MutableStateFlow<List<HardwareCapabilityItem>>(emptyList())
    val capabilities: StateFlow<List<HardwareCapabilityItem>> = _capabilities.asStateFlow()
    val discoveredWifiPeers = engine.wifiLocalManager.discoveredPeers

    private val _activePairingSession = MutableStateFlow<PairingPayload?>(null)
    val activePairingSession: StateFlow<PairingPayload?> = _activePairingSession.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    init {
        refreshCapabilities()
        viewModelScope.launch {
            selectedDevice.collect { dev ->
                engine.startAutoHeartbeat(dev?.deviceId)
            }
        }
    }

    fun startPairingDiscovery() {
        engine.startPassiveEcosystem()
        engine.wifiLocalManager.startDiscovery(null)
    }

    fun pairOverWifiWithCode(
        codeOrToken: String,
        targetPrefix: String?,
        customName: String,
        allowLocation: Boolean,
        allowBle: Boolean,
        allowWifi: Boolean,
        allowSound: Boolean,
        onResult: (Result<PairedDeviceEntity>) -> Unit
    ) {
        viewModelScope.launch {
            val res = engine.wifiLocalManager.sendPairingHandshake(codeOrToken, targetPrefix)
            if (res.isFailure) {
                onResult(Result.failure(res.exceptionOrNull()!!))
                return@launch
            }
            val resp = res.getOrThrow()
            val secret = crypto.deriveSharedSecretHex(resp.deviceId, resp.token)
            crypto.storeSharedSecret(resp.deviceId, secret)
            val entity = PairedDeviceEntity(
                deviceId = resp.deviceId,
                displayName = customName.ifBlank { resp.deviceName },
                modelName = resp.modelName,
                pairedAtMs = System.currentTimeMillis(),
                lastSeenMs = System.currentTimeMillis(),
                lastSyncMs = System.currentTimeMillis(),
                allowLocationSharing = allowLocation,
                allowBleDiscovery = allowBle,
                allowWifiDiscovery = allowWifi,
                allowSoundRequests = allowSound,
                lastConnectionState = ConnectionState.ONLINE
            )
            dao.upsertDevice(entity)
            dao.insertTimelineEvent(
                ConnectionTimelineEntity(
                    deviceId = entity.deviceId,
                    eventType = "PAIRED",
                    isRecorded = true,
                    detail = "Mutual 2-way Wi-Fi pairing completed",
                    timestampMs = System.currentTimeMillis()
                )
            )
            prefs.setSelectedDeviceId(entity.deviceId)
            onResult(Result.success(entity))
        }
    }

    fun refreshCapabilities() {
        _capabilities.value = engine.compatibilityInspector.inspectAll()
    }

    fun completeOnboarding() = viewModelScope.launch {
        prefs.setOnboardingCompleted(true)
    }

    fun saveAccountSetup(ownerName: String, deviceName: String, role: DeviceRole) = viewModelScope.launch {
        prefs.setAccountSetup(ownerName.ifBlank { "My Account" }, deviceName.ifBlank { "My Android" }, role)
    }

    fun selectDevice(deviceId: String) = viewModelScope.launch {
        prefs.setSelectedDeviceId(deviceId)
    }

    fun generatePairingSession() {
        val name = settings.value.localDeviceName
        _activePairingSession.value = crypto.createPairingSession(name)
    }

    fun encodePairingUri(payload: PairingPayload): String = crypto.encodePairingUri(payload)

    fun confirmPairingFromUri(
        rawUri: String,
        customName: String,
        allowLocation: Boolean,
        allowBle: Boolean,
        allowWifi: Boolean,
        allowSound: Boolean,
        onResult: (Result<PairedDeviceEntity>) -> Unit
    ) {
        val parsed = crypto.parsePairingUri(rawUri)
        if (parsed.isFailure) {
            onResult(Result.failure(parsed.exceptionOrNull()!!))
            return
        }
        val payload = parsed.getOrThrow()
        viewModelScope.launch(Dispatchers.IO) {
            val secret = crypto.deriveSharedSecretHex(payload.deviceId, payload.token)
            crypto.storeSharedSecret(payload.deviceId, secret)
            val handshakeRes = engine.wifiLocalManager.sendPairingHandshake(payload.token, payload.deviceId.take(8))
            val mutualOk = handshakeRes.isSuccess
            val entity = PairedDeviceEntity(
                deviceId = payload.deviceId,
                displayName = customName.ifBlank { payload.deviceName },
                modelName = payload.modelName,
                pairedAtMs = System.currentTimeMillis(),
                lastSeenMs = if (mutualOk) System.currentTimeMillis() else null,
                lastSyncMs = if (mutualOk) System.currentTimeMillis() else null,
                isSharingPaused = false,
                allowLocationSharing = allowLocation,
                allowBleDiscovery = allowBle,
                allowWifiDiscovery = allowWifi,
                allowSoundRequests = allowSound,
                lastConnectionState = if (mutualOk) ConnectionState.ONLINE else ConnectionState.OFFLINE
            )
            dao.upsertDevice(entity)
            dao.insertTimelineEvent(
                ConnectionTimelineEntity(
                    deviceId = entity.deviceId,
                    eventType = "PAIRED",
                    isRecorded = true,
                    detail = "Cryptographically paired via ${if (payload.shortCode.isNotEmpty()) "QR/Token" else "URI"}",
                    timestampMs = System.currentTimeMillis()
                )
            )
            prefs.setSelectedDeviceId(entity.deviceId)
            launch(Dispatchers.Main) {
                onResult(Result.success(entity))
            }
        }
    }

    fun toggleDeviceSharing(enabled: Boolean) = viewModelScope.launch {
        prefs.setSharingEnabled(enabled)
        if (enabled) {
            FindlyForegroundService.startSharing(app)
            LocationSyncWorker.schedule(app, settings.value.locationIntervalMinutes)
            showBanner("Device sharing active")
        } else {
            FindlyForegroundService.stopSharing(app)
            LocationSyncWorker.cancel(app)
            showBanner("Device sharing paused")
        }
    }

    fun updateDevicePermissions(device: PairedDeviceEntity) = viewModelScope.launch(Dispatchers.IO) {
        dao.updateDevice(device)
        dao.insertTimelineEvent(
            ConnectionTimelineEntity(
                deviceId = device.deviceId,
                eventType = if (device.isSharingPaused) "SHARING_PAUSED" else "PERMISSIONS_UPDATED",
                isRecorded = true,
                detail = if (device.isSharingPaused) "Sharing paused by owner" else "Sharing permissions updated",
                timestampMs = System.currentTimeMillis()
            )
        )
    }

    fun revokeAndRemoveDevice(deviceId: String) = viewModelScope.launch(Dispatchers.IO) {
        crypto.revokeSharedSecret(deviceId)
        dao.clearDiscoveryForDevice(deviceId)
        dao.clearLocationsForDevice(deviceId)
        dao.clearTimelineForDevice(deviceId)
        dao.deleteDevice(deviceId)
        showBanner("Device pairing revoked & removed")
    }

    fun startFindNearby(device: PairedDeviceEntity? = selectedDevice.value) {
        if (device == null) {
            showBanner("Pair a device first to start Find Nearby")
            return
        }
        engine.startNearbySearch(device, settings.value.discoveryProfile)
    }

    fun stopFindNearby() {
        engine.stopNearbySearch()
    }

    fun triggerPlaySound(device: PairedDeviceEntity? = selectedDevice.value) {
        if (device == null) return
        val sent = engine.requestPlaySound(device.deviceId)
        showBanner(
            if (sent) "Sound request sent to ${device.displayName}"
            else "Device not currently reachable over Wi-Fi or Nearby"
        )
    }

    fun triggerFlashOnly(device: PairedDeviceEntity? = selectedDevice.value) {
        if (device == null) return
        val sent = engine.wifiLocalManager.sendFlashOnly(device.deviceId)
        showBanner(if (sent) "Flashlight pulse sent to ${device.displayName}" else "Connect to same Wi-Fi first")
    }

    fun triggerVibrateOnly(device: PairedDeviceEntity? = selectedDevice.value) {
        if (device == null) return
        val sent = engine.wifiLocalManager.sendVibrateOnly(device.deviceId)
        showBanner(if (sent) "Silent buzz sent to ${device.displayName}" else "Connect to same Wi-Fi first")
    }

    fun pingNow(device: PairedDeviceEntity? = selectedDevice.value) {
        if (device == null) return
        engine.wifiLocalManager.pingRemote(device.deviceId)
        showBanner("Pinging ${device.displayName} over Wi-Fi...")
    }

    fun setHomeSearchMode(enabled: Boolean) {
        engine.setHomeSearchMode(enabled)
    }

    fun setRole(role: DeviceRole) = viewModelScope.launch { prefs.setDeviceRole(role) }
    fun setProfile(profile: DiscoveryProfile) = viewModelScope.launch { prefs.setDiscoveryProfile(profile) }
    fun setLocationInterval(minutes: Int) = viewModelScope.launch {
        prefs.setLocationInterval(minutes)
        if (settings.value.isDeviceSharingEnabled) {
            LocationSyncWorker.schedule(app, minutes)
        }
    }
    fun setTheme(themeId: FindlyThemeId) = viewModelScope.launch { prefs.setTheme(themeId) }
    fun setAppearance(mode: AppearanceMode) = viewModelScope.launch { prefs.setAppearanceMode(mode) }
    fun setFontScale(scale: Float) = viewModelScope.launch { prefs.setFontScale(scale) }
    fun setNotificationPref(key: String, enabled: Boolean) = viewModelScope.launch { prefs.setNotificationPref(key, enabled) }
    fun setAlertOption(key: String, enabled: Boolean) = viewModelScope.launch { prefs.setAlertOption(key, enabled) }
    fun saveCloudRelay(enabled: Boolean, url: String) = viewModelScope.launch { prefs.setCloudRelay(enabled, url) }

    suspend fun calibrateRoom(name: String) = engine.roomCalibration.calibrateRoom(name)
    suspend fun estimateCurrentRoom() = engine.roomCalibration.estimateCurrentRoom()
    fun deleteRoom(id: Long) = viewModelScope.launch(Dispatchers.IO) { dao.deleteRoomFingerprint(id) }
    fun confirmFound(deviceId: String) = engine.confirmDeviceFound(deviceId)

    fun observeLocationRecords(deviceId: String) = dao.observeLocationRecords(deviceId)

    fun showBanner(msg: String) {
        _statusBanner.value = msg
    }

    fun clearBanner() {
        _statusBanner.value = null
    }
}
