package com.findly.app.features.wifi

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.aware.WifiAwareManager
import android.net.wifi.p2p.WifiP2pManager
import android.net.wifi.rtt.RangingRequest
import android.net.wifi.rtt.RangingResult
import android.net.wifi.rtt.RangingResultCallback
import android.net.wifi.rtt.WifiRttManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.findly.app.services.CapabilityStatus
import com.findly.app.services.DetectionStatus
import com.findly.app.services.DiscoveryTechnology
import com.findly.app.services.TechnologyResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Coordinates Wi-Fi Direct, Wi-Fi Aware (NAN), and Wi-Fi RTT (802.11mc) with strict
 * hardware, OS, and permission verification. Never fabricates results on unsupported devices.
 */
class WifiAdvancedManagers(private val context: Context) {

    private val pm = context.packageManager

    private val _directResult = MutableStateFlow(
        TechnologyResult(
            technology = DiscoveryTechnology.WIFI_DIRECT,
            detectionStatus = DetectionStatus.UNAVAILABLE,
            hardwareAvailability = if (pm.hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT)) CapabilityStatus.SUPPORTED else CapabilityStatus.UNSUPPORTED
        )
    )
    val directResult: StateFlow<TechnologyResult> = _directResult.asStateFlow()

    private val _awareResult = MutableStateFlow(
        TechnologyResult(
            technology = DiscoveryTechnology.WIFI_AWARE,
            detectionStatus = DetectionStatus.UNAVAILABLE,
            hardwareAvailability = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && pm.hasSystemFeature(PackageManager.FEATURE_WIFI_AWARE)) CapabilityStatus.SUPPORTED else CapabilityStatus.UNSUPPORTED
        )
    )
    val awareResult: StateFlow<TechnologyResult> = _awareResult.asStateFlow()

    private val _rttResult = MutableStateFlow(
        TechnologyResult(
            technology = DiscoveryTechnology.WIFI_RTT,
            detectionStatus = DetectionStatus.UNAVAILABLE,
            hardwareAvailability = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && pm.hasSystemFeature(PackageManager.FEATURE_WIFI_RTT)) CapabilityStatus.SUPPORTED else CapabilityStatus.UNSUPPORTED
        )
    )
    val rttResult: StateFlow<TechnologyResult> = _rttResult.asStateFlow()

    private var p2pChannel: WifiP2pManager.Channel? = null

    @SuppressLint("MissingPermission")
    fun startDiscovery(targetNameHint: String?) {
        val hasPerm = hasNearbyWifiPerm()

        // Wi-Fi Direct
        val p2pManager = context.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
        if (!pm.hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT) || p2pManager == null) {
            _directResult.value = TechnologyResult(
                technology = DiscoveryTechnology.WIFI_DIRECT,
                detectionStatus = DetectionStatus.UNAVAILABLE,
                hardwareAvailability = CapabilityStatus.UNSUPPORTED,
                connectionStatus = "Unsupported"
            )
        } else if (!hasPerm) {
            _directResult.value = TechnologyResult(
                technology = DiscoveryTechnology.WIFI_DIRECT,
                detectionStatus = DetectionStatus.UNAVAILABLE,
                hardwareAvailability = CapabilityStatus.PERMISSION_REQUIRED,
                permissionAvailability = false,
                connectionStatus = "Permission required"
            )
        } else {
            p2pChannel = p2pManager.initialize(context, context.mainLooper, null)
            p2pChannel?.let { channel ->
                p2pManager.discoverPeers(channel, object : WifiP2pManager.ActionListener {
                    override fun onSuccess() {
                        _directResult.value = _directResult.value.copy(
                            detectionStatus = DetectionStatus.SEARCHING,
                            hardwareAvailability = CapabilityStatus.SUPPORTED,
                            permissionAvailability = true,
                            connectionStatus = "Discovering P2P peers"
                        )
                        p2pManager.requestPeers(channel) { peers ->
                            val matched = targetNameHint?.let { hint ->
                                peers.deviceList.firstOrNull { it.deviceName?.contains(hint, ignoreCase = true) == true }
                            }
                            if (matched != null) {
                                _directResult.value = _directResult.value.copy(
                                    detectionStatus = DetectionStatus.DETECTED,
                                    timestampMs = System.currentTimeMillis(),
                                    confidence = 0.65f,
                                    connectionStatus = "Peer found: ${matched.deviceName}"
                                )
                            }
                        }
                    }

                    override fun onFailure(reason: Int) {
                        _directResult.value = _directResult.value.copy(
                            detectionStatus = DetectionStatus.UNAVAILABLE,
                            connectionStatus = "P2P unavailable (code $reason)"
                        )
                    }
                })
            }
        }

        // Wi-Fi Aware
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && pm.hasSystemFeature(PackageManager.FEATURE_WIFI_AWARE)) {
            val awareManager = context.getSystemService(Context.WIFI_AWARE_SERVICE) as? WifiAwareManager
            _awareResult.value = TechnologyResult(
                technology = DiscoveryTechnology.WIFI_AWARE,
                detectionStatus = if (awareManager?.isAvailable == true && hasPerm) DetectionStatus.SEARCHING else DetectionStatus.UNAVAILABLE,
                hardwareAvailability = if (awareManager?.isAvailable == true) CapabilityStatus.SUPPORTED else CapabilityStatus.TEMPORARILY_UNAVAILABLE,
                permissionAvailability = hasPerm,
                connectionStatus = if (awareManager?.isAvailable == true) "Aware available" else "Aware hardware idle"
            )
        } else {
            _awareResult.value = TechnologyResult(
                technology = DiscoveryTechnology.WIFI_AWARE,
                detectionStatus = DetectionStatus.UNAVAILABLE,
                hardwareAvailability = CapabilityStatus.UNSUPPORTED,
                connectionStatus = "Unsupported"
            )
        }

        // Wi-Fi RTT (802.11mc)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && pm.hasSystemFeature(PackageManager.FEATURE_WIFI_RTT)) {
            val rttManager = context.getSystemService(Context.WIFI_RTT_RANGING_SERVICE) as? WifiRttManager
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? android.net.wifi.WifiManager
            val hasFine = ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            if (rttManager == null || !rttManager.isAvailable || !hasPerm || !hasFine) {
                _rttResult.value = TechnologyResult(
                    technology = DiscoveryTechnology.WIFI_RTT,
                    detectionStatus = DetectionStatus.UNAVAILABLE,
                    hardwareAvailability = if (rttManager?.isAvailable == true) CapabilityStatus.SUPPORTED else CapabilityStatus.TEMPORARILY_UNAVAILABLE,
                    permissionAvailability = hasPerm && hasFine,
                    connectionStatus = if (!hasPerm || !hasFine) "Location/Wi-Fi permission required" else "RTT unavailable"
                )
            } else {
                val rttAps = wifiManager?.scanResults.orEmpty().filter { it.is80211mcResponder }
                if (rttAps.isEmpty()) {
                    _rttResult.value = TechnologyResult(
                        technology = DiscoveryTechnology.WIFI_RTT,
                        detectionStatus = DetectionStatus.UNAVAILABLE,
                        hardwareAvailability = CapabilityStatus.SUPPORTED,
                        permissionAvailability = true,
                        connectionStatus = "No 802.11mc RTT access points nearby"
                    )
                } else {
                    val req = RangingRequest.Builder().addAccessPoints(rttAps.take(4)).build()
                    rttManager.startRanging(req, context.mainExecutor, object : RangingResultCallback() {
                        override fun onRangingFailure(code: Int) {
                            _rttResult.value = _rttResult.value.copy(
                                detectionStatus = DetectionStatus.ERROR,
                                errorMessage = "RTT ranging failed ($code)"
                            )
                        }

                        override fun onRangingResults(results: List<RangingResult>) {
                            val ok = results.firstOrNull { it.status == RangingResult.STATUS_SUCCESS }
                            if (ok != null) {
                                val distM = ok.distanceMm / 1000f
                                val accM = ok.distanceStdDevMm / 1000f
                                _rttResult.value = TechnologyResult(
                                    technology = DiscoveryTechnology.WIFI_RTT,
                                    detectionStatus = DetectionStatus.DETECTED,
                                    timestampMs = System.currentTimeMillis(),
                                    distanceMeters = distM,
                                    accuracyMeters = accM,
                                    confidence = 0.85f,
                                    hardwareAvailability = CapabilityStatus.SUPPORTED,
                                    permissionAvailability = true,
                                    connectionStatus = "802.11mc AP ranging (${String.format("%.2f", distM)}m ±${String.format("%.2f", accM)}m)"
                                )
                            }
                        }
                    })
                }
            }
        } else {
            _rttResult.value = TechnologyResult(
                technology = DiscoveryTechnology.WIFI_RTT,
                detectionStatus = DetectionStatus.UNAVAILABLE,
                hardwareAvailability = CapabilityStatus.UNSUPPORTED,
                connectionStatus = "Unsupported"
            )
        }
    }

    fun stopDiscovery() {
        val p2pManager = context.getSystemService(Context.WIFI_P2P_SERVICE) as? WifiP2pManager
        p2pChannel?.let { runCatching { p2pManager?.stopPeerDiscovery(it, null) } }
    }

    private fun hasNearbyWifiPerm(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.NEARBY_WIFI_DEVICES) == PackageManager.PERMISSION_GRANTED
    } else {
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }
}
