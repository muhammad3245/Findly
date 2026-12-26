package com.findly.app.features.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.pm.PackageManager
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
 * Inspects bonded/paired Classic Bluetooth state without launching heavy inquiry scans
 * that would degrade concurrent BLE scanning.
 */
class BluetoothClassicManager(private val context: Context) {

    private val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? = btManager?.adapter

    private val _result = MutableStateFlow(
        TechnologyResult(
            technology = DiscoveryTechnology.BLUETOOTH_CLASSIC,
            detectionStatus = DetectionStatus.UNAVAILABLE,
            hardwareAvailability = CapabilityStatus.UNSUPPORTED,
            permissionAvailability = false,
            connectionStatus = "Not checked"
        )
    )
    val result: StateFlow<TechnologyResult> = _result.asStateFlow()

    @SuppressLint("MissingPermission")
    fun refresh(targetNameHint: String?) {
        val bt = adapter
        val supported = context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH)
        val hasPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else true

        if (!supported || bt == null) {
            _result.value = TechnologyResult(
                technology = DiscoveryTechnology.BLUETOOTH_CLASSIC,
                detectionStatus = DetectionStatus.UNAVAILABLE,
                hardwareAvailability = CapabilityStatus.UNSUPPORTED,
                permissionAvailability = hasPerm,
                connectionStatus = "Unsupported"
            )
            return
        }

        if (!hasPerm || !bt.isEnabled) {
            _result.value = TechnologyResult(
                technology = DiscoveryTechnology.BLUETOOTH_CLASSIC,
                detectionStatus = DetectionStatus.UNAVAILABLE,
                hardwareAvailability = if (!bt.isEnabled) CapabilityStatus.TEMPORARILY_UNAVAILABLE else CapabilityStatus.SUPPORTED,
                permissionAvailability = hasPerm,
                connectionStatus = if (!hasPerm) "Permission required" else "Bluetooth off"
            )
            return
        }

        val bonded = runCatching { bt.bondedDevices.orEmpty() }.getOrDefault(emptySet())
        val matched = targetNameHint?.let { hint ->
            bonded.firstOrNull { it.name?.contains(hint, ignoreCase = true) == true }
        }
        val a2dpConnected = runCatching {
            bt.getProfileConnectionState(BluetoothProfile.A2DP) == BluetoothAdapter.STATE_CONNECTED
        }.getOrDefault(false)

        _result.value = TechnologyResult(
            technology = DiscoveryTechnology.BLUETOOTH_CLASSIC,
            detectionStatus = if (matched != null && a2dpConnected) DetectionStatus.CONNECTED else DetectionStatus.UNAVAILABLE,
            hardwareAvailability = CapabilityStatus.SUPPORTED,
            permissionAvailability = true,
            connectionStatus = when {
                matched != null -> "Bonded (${matched.name})"
                bonded.isNotEmpty() -> "Not currently connected (${bonded.size} bonded)"
                else -> "No bonded devices"
            },
            confidence = if (matched != null) 0.4f else 0f
        )
    }
}
