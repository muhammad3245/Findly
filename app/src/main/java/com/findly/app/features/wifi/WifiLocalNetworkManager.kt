package com.findly.app.features.wifi

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import com.findly.app.security.FindlyCrypto
import com.findly.app.security.FindlyPacket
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
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.PrintWriter
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket

/**
 * Discovers paired Findly devices on the same Wi-Fi LAN using Android NsdManager (_findly._tcp.)
 * and exchanges authenticated HMAC-SHA256 FindlyPackets over TCP.
 */
class WifiLocalNetworkManager(
    private val context: Context,
    private val crypto: FindlyCrypto,
    private val scope: CoroutineScope
) {
    private val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
    private val json = Json { ignoreUnknownKeys = true }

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

    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null
    private var discoveredHost: Pair<InetAddress, Int>? = null
    private var targetDeviceId: String? = null

    private var telemetryProvider: (() -> DeviceTelemetryPayload)? = null
    private var onRemoteTelemetry: ((DeviceTelemetryPayload) -> Unit)? = null
    private var onPlaySoundRequested: ((String) -> Unit)? = null

    fun setCallbacks(
        telemetryProvider: () -> DeviceTelemetryPayload,
        onRemoteTelemetry: (DeviceTelemetryPayload) -> Unit,
        onPlaySoundRequested: (String) -> Unit
    ) {
        this.telemetryProvider = telemetryProvider
        this.onRemoteTelemetry = onRemoteTelemetry
        this.onPlaySoundRequested = onPlaySoundRequested
    }

    fun startServerAndRegisterNsd() {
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
        stopDiscovery()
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
                    connectionStatus = "Discovering on local Wi-Fi (NSD)"
                )
            }

            override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                if (serviceInfo.serviceType != SERVICE_TYPE) return
                val expectedPrefix = "Findly-${targetDeviceId?.take(8) ?: ""}"
                if (targetDeviceId != null && !serviceInfo.serviceName.startsWith(expectedPrefix)) return
                nsdManager?.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(si: NsdServiceInfo, errorCode: Int) {}
                    override fun onServiceResolved(si: NsdServiceInfo) {
                        val host = si.host ?: return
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
                })
            }

            override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                discoveredHost = null
            }

            override fun onDiscoveryStopped(serviceType: String) {}
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                _result.value = _result.value.copy(
                    detectionStatus = DetectionStatus.ERROR,
                    errorMessage = "NSD discovery failed ($errorCode)"
                )
            }

            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {}
        }
        discoveryListener = listener
        runCatching {
            nsdManager?.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        }
    }

    fun stopDiscovery() {
        discoveryListener?.let { listener ->
            runCatching { nsdManager?.stopServiceDiscovery(listener) }
        }
        discoveryListener = null
    }

    fun pingRemote(targetId: String) {
        sendPacketToDiscovered(targetId, "PING", "{}")
    }

    fun sendPlaySound(targetId: String): Boolean {
        return sendPacketToDiscovered(targetId, "PLAY_SOUND", "{}")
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
                    val packet = crypto.createSignedPacket(type, targetId, payloadJson, secret)
                    writer.println(crypto.serializePacket(packet))
                    val replyRaw = reader.readLine() ?: return@use
                    val reply = crypto.deserializePacket(replyRaw) ?: return@use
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
                val packet = crypto.deserializePacket(line) ?: return
                val secret = crypto.getSharedSecret(packet.senderId) ?: return
                if (!crypto.verifyPacket(packet, secret)) return

                when (packet.type) {
                    "PING" -> {
                        val telemetry = telemetryProvider?.invoke()
                        val payload = telemetry?.let { json.encodeToString(it) } ?: "{}"
                        val reply = crypto.createSignedPacket("STATUS", packet.senderId, payload, secret)
                        writer.println(crypto.serializePacket(reply))
                    }
                    "PLAY_SOUND" -> {
                        onPlaySoundRequested?.invoke(packet.senderId)
                        val ack = crypto.createSignedPacket("ACK", packet.senderId, "{\"sound\":true}", secret)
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
