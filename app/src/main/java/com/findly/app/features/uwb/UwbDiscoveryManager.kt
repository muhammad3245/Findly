package com.findly.app.features.uwb

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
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
 * Never simulates UWB ranging on devices without UWB hardware.
 */
class UwbDiscoveryManager(
    private val context: Context,
    private val scope: CoroutineScope
) {
    private val _result = MutableStateFlow(initialResult())
    val result: StateFlow<TechnologyResult> = _result.asStateFlow()

    private var sessionJob: Job? = null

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
                _result.value = base.copy(
                    detectionStatus = DetectionStatus.SEARCHING,
                    connectionStatus = "UWB session ready (ch ${controllerScope.uwbComplexChannel.channel})"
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

    fun stopRanging() {
        sessionJob?.cancel()
        sessionJob = null
        _result.value = initialResult()
    }
}
