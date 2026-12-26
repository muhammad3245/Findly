package com.findly.app.features.uwb

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.uwb.RangingParameters
import androidx.core.uwb.RangingResult
import androidx.core.uwb.UwbAddress
import androidx.core.uwb.UwbComplexChannel
import androidx.core.uwb.UwbDevice
import androidx.core.uwb.UwbManager
import com.findly.app.services.CapabilityStatus
import com.findly.app.services.DetectionStatus
import com.findly.app.services.DiscoveryTechnology
import com.findly.app.services.TechnologyResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Ultra-Wideband (UWB) discovery manager using AndroidX Core UWB.
 * Supports automatic UWB parameter exchange over BLE/Wi-Fi when both phones have UWB hardware.
 * Never simulates UWB ranging on devices without UWB hardware.
 */
class UwbDiscoveryManager(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val _result = MutableStateFlow(initialResult())
    val result: StateFlow<TechnologyResult> = _result.asStateFlow()

    private var sessionJob: Job? = null
    var localAddressHex: String? = null
        private set
    var localChannel: Int? = null
        private set
    var localPreamble: Int? = null
        private set

    private fun initialResult(): TechnologyResult {
        val hasHardware = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            context.packageManager.hasSystemFeature("android.hardware.uwb")
        val hasPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.UWB_RANGING) == PackageManager.PERMISSION_GRANTED
        } else false

        return TechnologyResult(
            technology = DiscoveryTechnology.UWB,
            detectionStatus = DetectionStatus.UNAVAILABLE,
            hardwareAvailability = when {
                !hasHardware -> CapabilityStatus.UNSUPPORTED
                !hasPerm -> CapabilityStatus.PERMISSION_REQUIRED
                else -> CapabilityStatus.SUPPORTED
            },
            permissionAvailability = hasPerm,
            connectionStatus = if (hasHardware) "UWB ready (requires UWB-capable peer)" else "UWB hardware not present"
        )
    }

    fun startRangingIfSupported() {
        val base = initialResult()
        if (base.hardwareAvailability != CapabilityStatus.SUPPORTED) {
            _result.value = base
            return
        }
        sessionJob?.cancel()
        sessionJob = scope.launch(Dispatchers.IO) {
            runCatching {
                val manager = UwbManager.createInstance(context)
                val controllerScope = manager.controllerSessionScope()
                localAddressHex = controllerScope.localAddress.address.joinToString("") { "%02x".format(it) }
                localChannel = controllerScope.uwbComplexChannel.channel
                localPreamble = controllerScope.uwbComplexChannel.preambleIndex
                _result.value = base.copy(
                    detectionStatus = DetectionStatus.SEARCHING,
                    connectionStatus = "UWB ready (ch $localChannel • addr ${localAddressHex?.take(6)})"
                )
            }.onFailure { err ->
                _result.value = base.copy(
                    detectionStatus = DetectionStatus.UNAVAILABLE,
                    hardwareAvailability = CapabilityStatus.TEMPORARILY_UNAVAILABLE,
                    connectionStatus = "UWB unavailable on this device",
                    errorMessage = err.message
                )
            }
        }
    }

    /**
     * Starts an active UWB ranging session once peer UWB address & channel are received
     * over the authenticated local Wi-Fi or Nearby channel.
     */
    fun startRangingWithPeer(peerAddressHex: String, channel: Int, preambleIndex: Int) {
        val base = initialResult()
        if (base.hardwareAvailability != CapabilityStatus.SUPPORTED) return
        sessionJob?.cancel()
        sessionJob = scope.launch(Dispatchers.IO) {
            runCatching {
                val manager = UwbManager.createInstance(context)
                val controleeScope = manager.controleeSessionScope()
                val addrBytes = peerAddressHex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
                val params = RangingParameters(
                    uwbConfigType = RangingParameters.CONFIG_UNICAST_DS_TWR,
                    sessionId = 1042,
                    subSessionId = 0,
                    sessionKeyInfo = null,
                    subSessionKeyInfo = null,
                    complexChannel = UwbComplexChannel(channel, preambleIndex),
                    peerDevices = listOf(UwbDevice(UwbAddress(addrBytes))),
                    updateRateType = RangingParameters.RANGING_UPDATE_RATE_AUTOMATIC
                )
                controleeScope.prepareSession(params).collect { res ->
                    when (res) {
                        is RangingResult.RangingResultPosition -> {
                            _result.value = base.copy(
                                detectionStatus = DetectionStatus.DETECTED,
                                timestampMs = System.currentTimeMillis(),
                                distanceMeters = res.position.distance?.value,
                                azimuthDegrees = res.position.azimuth?.value,
                                elevationDegrees = res.position.elevation?.value,
                                confidence = 0.96f,
                                accuracyMeters = 0.15f,
                                connectionStatus = "UWB Precision Ranging Active"
                            )
                        }
                        is RangingResult.RangingResultPeerDisconnected -> {
                            _result.value = base.copy(
                                detectionStatus = DetectionStatus.SEARCHING,
                                connectionStatus = "UWB peer disconnected"
                            )
                        }
                    }
                }
            }
        }
    }

    fun stopRanging() {
        sessionJob?.cancel()
        sessionJob = null
        _result.value = initialResult()
    }
}
