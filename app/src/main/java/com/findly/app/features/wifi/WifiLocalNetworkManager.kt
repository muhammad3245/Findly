package com.findly.app.features.wifi

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import com.findly.app.security.FindlyCrypto
import com.findly.app.services.CapabilityStatus
import com.findly.app.services.DetectionStatus
import com.findly.app.services.DeviceTelemetryPayload
import com.findly.app.services.DiscoveryTechnology
import com.findly.app.services.TechnologyResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket

@Serializable
data class PairHandshakeRequest(
    val kind: String = "PAIR_REQ",
    val senderId: String,
    val senderName: String,
    val senderModel: String,
    val codeOrToken: String
)

@Serializable
data class PairHandshakeResponse(
    val accepted: Boolean,
    val deviceId: String = "",
    val deviceName: String = "",
    val modelName: String = "",
    val token: String = "",
    val error: String = ""
)

data class DiscoveredWifiPeer(
    val serviceName: String,
    val deviceIdPrefix: String,
    val host: InetAddress,
    val port: Int
)

/**
 * Discovers Findly devices on the same Wi-Fi LAN using Android NsdManager (_findly._tcp.)
 * and exchanges both 2-way pairing handshakes and authenticated HMAC-SHA256 FindlyPackets over TCP.
 */
class WifiLocalNetworkManager(
    private val context: Context,
    private val crypto: FindlyCrypto,
    private val scope: CoroutineScope
) {
    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _result = MutableStateFlow(
        TechnologyResult(
            technology = DiscoveryTechnology.WIFI_LOCAL,
            detectionStatus = DetectionStatus.UNAVAILABLE,
            hardwareAvailability = CapabilityStatus.SUPPORTED,
            permissionAvailability = true,
            connectionStatus = "Idle"
        )
    )
    val result: StateFlow<TechnologyResult> = _result.asStateFlow()

    private val _discoveredPeers = MutableStateFlow<List<DiscoveredWifiPeer>>(emptyList())
    val discoveredPeers: StateFlow<List<DiscoveredWifiPeer>> = _discoveredPeers.asStateFlow()

    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var discoveredHost: Pair<InetAddress, Int>? = null
    private var targetDeviceId: String? = null
    private val resolveQueue = ArrayDeque<NsdServiceInfo>()
    private var isResolvingNsd = false

    private var localNameProvider: (() -> String)? = null
    private var telemetryProvider: (() -> DeviceTelemetryPayload)? = null
    private var onRemoteTelemetry: ((DeviceTelemetryPayload) -> Unit)? = null
    private var onPlaySoundRequested: ((String) -> Unit)? = null
    private var onIncomingPairAccepted: ((senderId: String, senderName: String, senderModel: String, token: String) -> Unit)? = null
    private var onRemoteUnpaired: ((String) -> Unit)? = null
    private var onLatencyMeasured: ((Long) -> Unit)? = null

    fun setCallbacks(
        localNameProvider: () -> String,
        telemetryProvider: () -> DeviceTelemetryPayload,
        onRemoteTelemetry: (DeviceTelemetryPayload) -> Unit,
        onPlaySoundRequested: (String, String) -> Unit,
        onIncomingPairAccepted: (senderId: String, senderName: String, senderModel: String, token: String) -> Unit,
        onRemoteUnpaired: (String) -> Unit = {},
        onLatencyMeasured: (Long) -> Unit = {}
    ) {
        this.localNameProvider = localNameProvider
        this.telemetryProvider = telemetryProvider
        this.onRemoteTelemetry = onRemoteTelemetry
        this.onPlaySoundRequested = { id -> onPlaySoundRequested(id, "SOUND") }
        this.onIncomingPairAccepted = onIncomingPairAccepted
        this.onRemoteUnpaired = onRemoteUnpaired
        this.onLatencyMeasured = onLatencyMeasured
        this.onCommandRequested = onPlaySoundRequested
    }

    private var onCommandRequested: ((String, String) -> Unit)? = null

    fun startServerAndRegisterNsd() {
        if (serverSocket != null && serverSocket?.isClosed == false) return
        stopServerAndUnregisterNsd()
        val wifiOn = wifiManager?.isWifiEnabled == true
        if (!wifiOn || nsdManager == null) return

        serverJob = scope.launch(Dispatchers.IO) {
            runCatching {
                val ss = ServerSocket(0)
                serverSocket = ss
                val port = ss.localPort
                registerNsd(port)
                while (isActive && !ss.isClosed) {
                    val client = ss.accept()
                    launch { handleIncomingSocket(client) }
                }
            }
        }
    }

    fun stopServerAndUnregisterNsd() {
        serverJob?.cancel()
        runCatching { serverSocket?.close() }
        serverSocket = null
        registrationListener?.let { listener ->
            runCatching { nsdManager?.unregisterService(listener) }
        }
        registrationListener = null
    }

    fun startDiscovery(targetId: String?) {
        targetDeviceId = targetId
        // If we already resolved this target earlier, update discoveredHost immediately
        if (targetId != null) {
            val existing = _discoveredPeers.value.firstOrNull { it.deviceIdPrefix == targetId.take(8) }
            if (existing != null) {
                discoveredHost = existing.host to existing.port
                _result.value = _result.value.copy(
                    detectionStatus = DetectionStatus.DETECTED,
                    connectionStatus = "Reachable at ${existing.host.hostAddress}:${existing.port}"
                )
            }
        }
        // Avoid Android NsdManager FAILURE_ALREADY_ACTIVE race by keeping active listener
        if (discoveryListener != null) return

        if (wifiManager?.isWifiEnabled != true || nsdManager == null) {
            _result.value = TechnologyResult(
                technology = DiscoveryTechnology.WIFI_LOCAL,
                detectionStatus = DetectionStatus.UNAVAILABLE,
                hardwareAvailability = CapabilityStatus.TEMPORARILY_UNAVAILABLE,
                permissionAvailability = true,
                connectionStatus = "Wi-Fi disabled"
            )
            return
        }

        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) {
                _result.value = _result.value.copy(
                    detectionStatus = DetectionStatus.SEARCHING,
                    hardwareAvailability = CapabilityStatus.SUPPORTED,
                    permissionAvailability = true,
                    connectionStatus = "Scanning same Wi-Fi (NSD)"
                )
            }

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (serviceInfo.serviceType != SERVICE_TYPE) return
                if (!serviceInfo.serviceName.startsWith("Findly-")) return
                val localPrefix = "Findly-${crypto.getOrCreateLocalDeviceId().take(8)}"
                if (serviceInfo.serviceName == localPrefix) return
                enqueueResolve(serviceInfo)
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                _discoveredPeers.value = _discoveredPeers.value.filterNot { it.serviceName == serviceInfo.serviceName }
                if (targetDeviceId != null && serviceInfo.serviceName == "Findly-${targetDeviceId?.take(8)}") {
                    discoveredHost = null
                }
            }

            override fun onDiscoveryStopped(serviceType: String) {
                discoveryListener = null
            }

            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                discoveryListener = null
                _result.value = _result.value.copy(
                    detectionStatus = DetectionStatus.ERROR,
                    errorMessage = "NSD discovery failed ($errorCode)"
                )
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                discoveryListener = null
            }
        }
        discoveryListener = listener
        runCatching {
            nsdManager?.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        }
    }

    @Synchronized
    private fun enqueueResolve(serviceInfo: NsdServiceInfo) {
        if (resolveQueue.none { it.serviceName == serviceInfo.serviceName }) {
            resolveQueue.addLast(serviceInfo)
        }
        processNextResolve()
    }

    @Synchronized
    private fun processNextResolve() {
        if (isResolvingNsd || resolveQueue.isEmpty()) return
        val next = resolveQueue.removeFirst()
        isResolvingNsd = true
        nsdManager?.resolveService(next, object : NsdManager.ResolveListener {
            override fun onResolveFailed(si: NsdServiceInfo, errorCode: Int) {
                synchronized(this@WifiLocalNetworkManager) { isResolvingNsd = false }
                processNextResolve()
            }

            override fun onServiceResolved(si: NsdServiceInfo) {
                val host = si.host
                if (host != null) {
                    val prefix = si.serviceName.removePrefix("Findly-")
                    val peer = DiscoveredWifiPeer(si.serviceName, prefix, host, si.port)
                    _discoveredPeers.value = _discoveredPeers.value.filterNot { it.serviceName == si.serviceName } + peer

                    val expectedPrefix = targetDeviceId?.take(8)
                    if (expectedPrefix != null && prefix == expectedPrefix) {
                        discoveredHost = host to si.port
                        _result.value = TechnologyResult(
                            technology = DiscoveryTechnology.WIFI_LOCAL,
                            detectionStatus = DetectionStatus.DETECTED,
                            timestampMs = System.currentTimeMillis(),
                            confidence = 0.78f,
                            hardwareAvailability = CapabilityStatus.SUPPORTED,
                            permissionAvailability = true,
                            connectionStatus = "Reachable at ${host.hostAddress}:${si.port}"
                        )
                        targetDeviceId?.let { pingRemote(it) }
                    }
                }
                synchronized(this@WifiLocalNetworkManager) { isResolvingNsd = false }
                processNextResolve()
            }
        })
    }

    fun stopDiscovery() {
        discoveryListener?.let { listener ->
            runCatching { nsdManager?.stopServiceDiscovery(listener) }
        }
        discoveryListener = null
    }

    /**
     * Attempts 2-way pairing over local Wi-Fi against either a specific peer or all discovered peers
     * on the same Wi-Fi network using the 6-character code or full token.
     */
    suspend fun sendPairingHandshake(
        codeOrToken: String,
        targetPrefix: String? = null
    ): Result<PairHandshakeResponse> = withContext(Dispatchers.IO) {
        if (_discoveredPeers.value.isEmpty()) {
            withContext(Dispatchers.Main) { startDiscovery(null) }
            repeat(10) {
                if (_discoveredPeers.value.isNotEmpty()) return@repeat
                kotlinx.coroutines.delay(350L)
            }
        }
        val candidates = if (targetPrefix != null) {
            _discoveredPeers.value.filter { it.deviceIdPrefix == targetPrefix }
        } else {
            _discoveredPeers.value
        }
        if (candidates.isEmpty()) {
            return@withContext Result.failure(
                IllegalStateException("No other Findly phone found on this Wi-Fi yet. Make sure both phones are on the same Wi-Fi and have Findly open.")
            )
        }
        val req = PairHandshakeRequest(
            senderId = crypto.getOrCreateLocalDeviceId(),
            senderName = localNameProvider?.invoke() ?: "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            senderModel = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            codeOrToken = codeOrToken.trim()
        )
        val reqJson = json.encodeToString(req)

        for (peer in candidates) {
            val res = runCatching {
                Socket(peer.host, peer.port).use { socket ->
                    socket.soTimeout = 4500
                    val writer = PrintWriter(socket.getOutputStream(), true)
                    val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                    writer.println(reqJson)
                    val line = reader.readLine() ?: error("Empty reply")
                    json.decodeFromString<PairHandshakeResponse>(line)
                }
            }.getOrNull()
            if (res != null && res.accepted) {
                return@withContext Result.success(res)
            }
        }
        Result.failure(IllegalStateException("Code did not match any nearby phone on this Wi-Fi. Check the 6-character code and try again."))
    }

    fun pingRemote(targetId: String) {
        // Also try matching from discoveredPeers if discoveredHost wasn't cached yet
        if (discoveredHost == null) {
            val match = _discoveredPeers.value.firstOrNull { it.deviceIdPrefix == targetId.take(8) }
            if (match != null) discoveredHost = match.host to match.port
        }
        sendPacketToDiscovered(targetId, "PING", "{}")
    }

    fun sendPlaySound(targetId: String): Boolean {
        if (discoveredHost == null) {
            val match = _discoveredPeers.value.firstOrNull { it.deviceIdPrefix == targetId.take(8) }
            if (match != null) discoveredHost = match.host to match.port
        }
        return sendPacketToDiscovered(targetId, "PLAY_SOUND", "{}")
    }

    fun sendFlashOnly(targetId: String): Boolean {
        if (discoveredHost == null) {
            val match = _discoveredPeers.value.firstOrNull { it.deviceIdPrefix == targetId.take(8) }
            if (match != null) discoveredHost = match.host to match.port
        }
        return sendPacketToDiscovered(targetId, "FLASH_ONLY", "{}")
    }

    fun sendVibrateOnly(targetId: String): Boolean {
        if (discoveredHost == null) {
            val match = _discoveredPeers.value.firstOrNull { it.deviceIdPrefix == targetId.take(8) }
            if (match != null) discoveredHost = match.host to match.port
        }
        return sendPacketToDiscovered(targetId, "VIBRATE_ONLY", "{}")
    }

    private fun sendPacketToDiscovered(targetId: String, type: String, payloadJson: String): Boolean {
        val (host, port) = discoveredHost ?: return false
        val secret = crypto.getSharedSecret(targetId) ?: return false
        scope.launch(Dispatchers.IO) {
            runCatching {
                Socket(host, port).use { socket ->
                    socket.soTimeout = 4000
                    val writer = PrintWriter(socket.getOutputStream(), true)
                    val reader = BufferedReader(InputStreamReader(socket.getInputStream()))
                    val tStart = System.currentTimeMillis()
                    val packet = crypto.createSignedPacket(type, targetId, payloadJson, secret)
                    writer.println(crypto.serializePacket(packet))
                    val replyRaw = reader.readLine() ?: return@use
                    val rttMs = (System.currentTimeMillis() - tStart).coerceAtLeast(1L)
                    onLatencyMeasured?.invoke(rttMs)
                    val reply = crypto.deserializePacket(replyRaw) ?: return@use
                    if (reply.type == "UNPAIRED") {
                        onRemoteUnpaired?.invoke(targetId)
                        _result.value = _result.value.copy(
                            detectionStatus = DetectionStatus.DETECTED,
                            timestampMs = System.currentTimeMillis(),
                            connectionStatus = "Reachable on Wi-Fi, but remote phone needs pairing"
                        )
                        return@use
                    }
                    if (crypto.verifyPacket(reply, secret)) {
                        if (reply.type == "STATUS") {
                            val telemetry = runCatching {
                                json.decodeFromString<DeviceTelemetryPayload>(reply.payloadJson)
                            }.getOrNull()
                            if (telemetry != null) {
                                onRemoteTelemetry?.invoke(telemetry)
                                _result.value = _result.value.copy(
                                    detectionStatus = DetectionStatus.CONNECTED,
                                    timestampMs = System.currentTimeMillis(),
                                    confidence = 0.88f,
                                    connectionStatus = "Authenticated LAN link (${host.hostAddress})"
                                )
                            }
                        }
                    }
                }
            }
        }
        return true
    }

    private fun handleIncomingSocket(socket: Socket) {
        runCatching {
            socket.use { s ->
                s.soTimeout = 4000
                val reader = BufferedReader(InputStreamReader(s.getInputStream()))
                val writer = PrintWriter(s.getOutputStream(), true)
                val line = reader.readLine() ?: return

                // 1. Check if it's a 2-way pairing handshake request
                if (line.contains("\"PAIR_REQ\"")) {
                    val req = runCatching { json.decodeFromString<PairHandshakeRequest>(line) }.getOrNull() ?: return
                    val validToken = crypto.getValidActivePairingToken(req.codeOrToken)
                    if (validToken == null) {
                        writer.println(json.encodeToString(PairHandshakeResponse(accepted = false, error = "Invalid or expired code")))
                        return
                    }
                    onIncomingPairAccepted?.invoke(req.senderId, req.senderName, req.senderModel, validToken)
                    val resp = PairHandshakeResponse(
                        accepted = true,
                        deviceId = crypto.getOrCreateLocalDeviceId(),
                        deviceName = localNameProvider?.invoke() ?: "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
                        modelName = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
                        token = validToken
                    )
                    writer.println(json.encodeToString(resp))
                    return
                }

                // 2. Otherwise handle signed FindlyPacket
                val packet = crypto.deserializePacket(line) ?: return
                val secret = crypto.getSharedSecret(packet.senderId)
                if (secret == null) {
                    val unpaired = com.findly.app.security.FindlyPacket(
                        type = "UNPAIRED",
                        senderId = crypto.getOrCreateLocalDeviceId(),
                        targetId = packet.senderId,
                        timestampMs = System.currentTimeMillis(),
                        nonce = "",
                        payloadJson = "{}",
                        signatureHex = ""
                    )
                    writer.println(crypto.serializePacket(unpaired))
                    return
                }
                if (!crypto.verifyPacket(packet, secret)) return

                when (packet.type) {
                    "PING" -> {
                        val telemetry = telemetryProvider?.invoke()
                        val payload = telemetry?.let { json.encodeToString(it) } ?: "{}"
                        val reply = crypto.createSignedPacket("STATUS", packet.senderId, payload, secret)
                        writer.println(crypto.serializePacket(reply))
                    }
                    "PLAY_SOUND", "FLASH_ONLY", "VIBRATE_ONLY" -> {
                        onCommandRequested?.invoke(packet.senderId, packet.type)
                        val ack = crypto.createSignedPacket("ACK", packet.senderId, "{\"ok\":true}", secret)
                        writer.println(crypto.serializePacket(ack))
                    }
                }
            }
        }
    }

    private fun registerNsd(port: Int) {
        val localId = crypto.getOrCreateLocalDeviceId().take(8)
        val info = NsdServiceInfo().apply {
            serviceName = "Findly-$localId"
            serviceType = SERVICE_TYPE
            setPort(port)
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(nsdServiceInfo: NsdServiceInfo) {}
            override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
            override fun onServiceUnregistered(arg0: NsdServiceInfo) {}
            override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {}
        }
        registrationListener = listener
        runCatching {
            nsdManager?.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
        }
    }

    companion object {
        const val SERVICE_TYPE = "_findly._tcp."
    }
}
