package com.findly.app.features.discovery

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.findly.app.security.FindlyCrypto
import com.findly.app.services.CapabilityStatus
import com.findly.app.services.DetectionStatus
import com.findly.app.services.DeviceTelemetryPayload
import com.findly.app.services.DiscoveryTechnology
import com.findly.app.services.TechnologyResult
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.nearby.Nearby
import com.google.android.gms.nearby.connection.AdvertisingOptions
import com.google.android.gms.nearby.connection.ConnectionInfo
import com.google.android.gms.nearby.connection.ConnectionLifecycleCallback
import com.google.android.gms.nearby.connection.ConnectionResolution
import com.google.android.gms.nearby.connection.ConnectionsClient
import com.google.android.gms.nearby.connection.DiscoveredEndpointInfo
import com.google.android.gms.nearby.connection.DiscoveryOptions
import com.google.android.gms.nearby.connection.EndpointDiscoveryCallback
import com.google.android.gms.nearby.connection.Payload
import com.google.android.gms.nearby.connection.PayloadCallback
import com.google.android.gms.nearby.connection.PayloadTransferUpdate
import com.google.android.gms.nearby.connection.Strategy
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class NearbyDiscoveryManager(
    private val context: Context,
    private val crypto: FindlyCrypto
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val gmsAvailable: Boolean
        get() = GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS

    private val client: ConnectionsClient?
        get() = if (gmsAvailable) Nearby.getConnectionsClient(context) else null

    private val _result = MutableStateFlow(
        TechnologyResult(
            technology = DiscoveryTechnology.NEARBY_CONNECTIONS,
            detectionStatus = DetectionStatus.UNAVAILABLE,
            hardwareAvailability = if (gmsAvailable) CapabilityStatus.SUPPORTED else CapabilityStatus.UNSUPPORTED,
            permissionAvailability = hasPermissions(),
            connectionStatus = if (gmsAvailable) "Idle" else "Play Services unavailable"
        )
    )
    val result: StateFlow<TechnologyResult> = _result.asStateFlow()

    private var targetDeviceId: String? = null
    private var connectedEndpointId: String? = null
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

    fun startAdvertising() {
        val c = client ?: return
        if (!hasPermissions()) return
        val localName = "Findly-${crypto.getOrCreateLocalDeviceId().take(8)}"
        val options = AdvertisingOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build()
        c.startAdvertising(localName, SERVICE_ID, lifecycleCallback, options)
    }

    fun stopAdvertising() {
        client?.stopAdvertising()
    }

    fun startDiscovery(targetId: String?) {
        targetDeviceId = targetId
        val c = client
        if (c == null) {
            _result.value = _result.value.copy(
                detectionStatus = DetectionStatus.UNAVAILABLE,
                hardwareAvailability = CapabilityStatus.UNSUPPORTED,
                connectionStatus = "Google Play Services unavailable"
            )
            return
        }
        if (!hasPermissions()) {
            _result.value = _result.value.copy(
                detectionStatus = DetectionStatus.UNAVAILABLE,
                hardwareAvailability = CapabilityStatus.PERMISSION_REQUIRED,
                permissionAvailability = false,
                connectionStatus = "Permissions required"
            )
            return
        }
        val options = DiscoveryOptions.Builder().setStrategy(Strategy.P2P_CLUSTER).build()
        c.startDiscovery(SERVICE_ID, endpointCallback, options)
            .addOnSuccessListener {
                _result.value = _result.value.copy(
                    detectionStatus = DetectionStatus.SEARCHING,
                    hardwareAvailability = CapabilityStatus.SUPPORTED,
                    permissionAvailability = true,
                    connectionStatus = "Searching via Nearby Connections"
                )
            }
            .addOnFailureListener { err ->
                _result.value = _result.value.copy(
                    detectionStatus = DetectionStatus.ERROR,
                    errorMessage = err.message
                )
            }
    }

    fun stopDiscovery() {
        client?.stopDiscovery()
        connectedEndpointId?.let { client?.disconnectFromEndpoint(it) }
        connectedEndpointId = null
    }

    fun sendPlaySound(targetId: String): Boolean {
        val ep = connectedEndpointId ?: return false
        val secret = crypto.getSharedSecret(targetId) ?: return false
        val packet = crypto.createSignedPacket("PLAY_SOUND", targetId, "{}", secret)
        val bytes = crypto.serializePacket(packet).toByteArray(Charsets.UTF_8)
        client?.sendPayload(ep, Payload.fromBytes(bytes))
        return true
    }

    private fun requestStatus(ep: String, targetId: String) {
        val secret = crypto.getSharedSecret(targetId) ?: return
        val packet = crypto.createSignedPacket("PING", targetId, "{}", secret)
        client?.sendPayload(ep, Payload.fromBytes(crypto.serializePacket(packet).toByteArray(Charsets.UTF_8)))
    }

    private val endpointCallback = object : EndpointDiscoveryCallback() {
        override fun onEndpointFound(endpointId: String, info: DiscoveredEndpointInfo) {
            val expectedPrefix = "Findly-${targetDeviceId?.take(8) ?: ""}"
            if (targetDeviceId != null && !info.endpointName.startsWith(expectedPrefix)) return
            _result.value = _result.value.copy(
                detectionStatus = DetectionStatus.DETECTED,
                timestampMs = System.currentTimeMillis(),
                confidence = 0.75f,
                connectionStatus = "Discovered ${info.endpointName}"
            )
            client?.requestConnection("Findly-${crypto.getOrCreateLocalDeviceId().take(8)}", endpointId, lifecycleCallback)
        }

        override fun onEndpointLost(endpointId: String) {
            if (connectedEndpointId == endpointId) connectedEndpointId = null
        }
    }

    private val lifecycleCallback = object : ConnectionLifecycleCallback() {
        override fun onConnectionInitiated(endpointId: String, info: ConnectionInfo) {
            client?.acceptConnection(endpointId, payloadCallback)
        }

        override fun onConnectionResult(endpointId: String, resolution: ConnectionResolution) {
            if (resolution.status.isSuccess) {
                connectedEndpointId = endpointId
                _result.value = _result.value.copy(
                    detectionStatus = DetectionStatus.CONNECTED,
                    timestampMs = System.currentTimeMillis(),
                    confidence = 0.86f,
                    connectionStatus = "Nearby peer connected"
                )
                targetDeviceId?.let { requestStatus(endpointId, it) }
            }
        }

        override fun onDisconnected(endpointId: String) {
            if (connectedEndpointId == endpointId) connectedEndpointId = null
        }
    }

    private val payloadCallback = object : PayloadCallback() {
        override fun onPayloadReceived(endpointId: String, payload: Payload) {
            val bytes = payload.asBytes() ?: return
            val packet = crypto.deserializePacket(bytes.toString(Charsets.UTF_8)) ?: return
            val secret = crypto.getSharedSecret(packet.senderId) ?: return
            if (!crypto.verifyPacket(packet, secret)) return

            when (packet.type) {
                "PING" -> {
                    val telemetry = telemetryProvider?.invoke()
                    val jsonStr = telemetry?.let { json.encodeToString(it) } ?: "{}"
                    val reply = crypto.createSignedPacket("STATUS", packet.senderId, jsonStr, secret)
                    client?.sendPayload(endpointId, Payload.fromBytes(crypto.serializePacket(reply).toByteArray(Charsets.UTF_8)))
                }
                "STATUS" -> {
                    runCatching { json.decodeFromString<DeviceTelemetryPayload>(packet.payloadJson) }
                        .getOrNull()
                        ?.let { onRemoteTelemetry?.invoke(it) }
                }
                "PLAY_SOUND" -> onPlaySoundRequested?.invoke(packet.senderId)
            }
        }

        override fun onPayloadTransferUpdate(endpointId: String, update: PayloadTransferUpdate) {}
    }

    private fun hasPermissions(): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val bt = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, android.Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else true
        return fine && bt
    }

    companion object {
        const val SERVICE_ID = "com.findly.app.NEARBY"
    }
}
