package com.findly.app.features.bluetooth

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import com.findly.app.data.DiscoveryProfile
import com.findly.app.security.FindlyCrypto
import com.findly.app.services.CapabilityStatus
import com.findly.app.services.DetectionStatus
import com.findly.app.services.DiscoveryTechnology
import com.findly.app.services.RssiSample
import com.findly.app.services.TechnologyResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.UUID

class BleDiscoveryManager(
    private val context: Context,
    private val crypto: FindlyCrypto
) {
    private val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter? = btManager?.adapter
    private val scanner: BluetoothLeScanner? get() = adapter?.bluetoothLeScanner
    private val advertiser: BluetoothLeAdvertiser? get() = adapter?.bluetoothLeAdvertiser

    private val signalFilter = SignalFilter()
    private val _result = MutableStateFlow(initialResult())
    val result: StateFlow<TechnologyResult> = _result.asStateFlow()

    private val _rssiHistory = MutableStateFlow<List<RssiSample>>(emptyList())
    val rssiHistory: StateFlow<List<RssiSample>> = _rssiHistory.asStateFlow()

    private var targetDeviceId: String? = null
    private var targetTag: ByteArray? = null
    private var isScanning = false
    private var isAdvertising = false
    private var gattServer: BluetoothGattServer? = null
    private var activeGatt: BluetoothGatt? = null
    private var onSoundRequested: ((String) -> Unit)? = null

    fun setSoundRequestHandler(handler: (String) -> Unit) {
        onSoundRequested = handler
    }

    private fun initialResult(): TechnologyResult {
        val supported = context.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
        val hasPerm = hasScanPermission()
        return TechnologyResult(
            technology = DiscoveryTechnology.BLE,
            detectionStatus = DetectionStatus.UNAVAILABLE,
            hardwareAvailability = when {
                !supported || adapter == null -> CapabilityStatus.UNSUPPORTED
                !adapter.isEnabled -> CapabilityStatus.TEMPORARILY_UNAVAILABLE
                else -> CapabilityStatus.SUPPORTED
            },
            permissionAvailability = hasPerm,
            connectionStatus = if (adapter?.isEnabled == true) "Ready" else "Bluetooth off"
        )
    }

    @SuppressLint("MissingPermission")
    fun startScanning(targetId: String?, profile: DiscoveryProfile) {
        targetDeviceId = targetId
        targetTag = targetId?.let { crypto.computeBleDiscoveryTag(it) }
        if (!hasScanPermission() || adapter == null || !adapter.isEnabled) {
            _result.value = initialResult().copy(
                detectionStatus = DetectionStatus.UNAVAILABLE,
                errorMessage = if (!hasScanPermission()) "Bluetooth scan permission required" else "Bluetooth is disabled"
            )
            return
        }
        stopScanning()
        signalFilter.reset()
        _rssiHistory.value = emptyList()

        val scanMode = when (profile) {
            DiscoveryProfile.BATTERY_SAVER -> ScanSettings.SCAN_MODE_LOW_POWER
            DiscoveryProfile.BALANCED -> ScanSettings.SCAN_MODE_BALANCED
            DiscoveryProfile.ACTIVE_SEARCH -> ScanSettings.SCAN_MODE_LOW_LATENCY
        }
        val settings = ScanSettings.Builder()
            .setScanMode(scanMode)
            .build()

        val filters = listOf(
            ScanFilter.Builder()
                .setServiceUuid(ParcelUuid(FINDLY_SERVICE_UUID))
                .build()
        )

        runCatching {
            scanner?.startScan(filters, settings, scanCallback)
            isScanning = true
            _result.value = _result.value.copy(
                detectionStatus = DetectionStatus.SEARCHING,
                hardwareAvailability = CapabilityStatus.SUPPORTED,
                permissionAvailability = true,
                connectionStatus = "Scanning (${profile.label})",
                errorMessage = null
            )
        }.onFailure { err ->
            _result.value = _result.value.copy(
                detectionStatus = DetectionStatus.ERROR,
                errorMessage = err.message
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScanning() {
        if (isScanning && hasScanPermission()) {
            runCatching { scanner?.stopScan(scanCallback) }
        }
        isScanning = false
        runCatching { activeGatt?.close() }
        activeGatt = null
    }

    @SuppressLint("MissingPermission")
    fun startAdvertisingAndGattServer() {
        if (!hasAdvertisePermission() || adapter == null || !adapter.isEnabled) return
        stopAdvertisingAndGattServer()

        val localId = crypto.getOrCreateLocalDeviceId()
        val tag = crypto.computeBleDiscoveryTag(localId)

        runCatching {
            gattServer = btManager?.openGattServer(context, gattServerCallback)
            val service = BluetoothGattService(FINDLY_SERVICE_UUID, BluetoothGattService.SERVICE_TYPE_PRIMARY)
            val controlChar = BluetoothGattCharacteristic(
                FINDLY_CONTROL_CHAR_UUID,
                BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_READ,
                BluetoothGattCharacteristic.PERMISSION_WRITE or BluetoothGattCharacteristic.PERMISSION_READ
            )
            service.addCharacteristic(controlChar)
            gattServer?.addService(service)
        }

        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_BALANCED)
            .setConnectable(true)
            .setTimeout(0)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM)
            .build()

        val data = AdvertiseData.Builder()
            .setIncludeDeviceName(false)
            .addServiceUuid(ParcelUuid(FINDLY_SERVICE_UUID))
            .addServiceData(ParcelUuid(FINDLY_SERVICE_UUID), tag)
            .build()

        runCatching {
            advertiser?.startAdvertising(settings, data, advertiseCallback)
            isAdvertising = true
        }
    }

    @SuppressLint("MissingPermission")
    fun stopAdvertisingAndGattServer() {
        if (isAdvertising && hasAdvertisePermission()) {
            runCatching { advertiser?.stopAdvertising(advertiseCallback) }
        }
        isAdvertising = false
        runCatching { gattServer?.close() }
        gattServer = null
    }

    fun currentTrend() = signalFilter.computeTrend()

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val serviceData = result.scanRecord?.getServiceData(ParcelUuid(FINDLY_SERVICE_UUID))
            val expectedTag = targetTag
            if (expectedTag != null && serviceData != null && !serviceData.contentEquals(expectedTag)) {
                return // Not our paired device
            }
            val sample = signalFilter.addSample(result.rssi, System.currentTimeMillis())
            _rssiHistory.value = signalFilter.getHistory()
            val estDist = signalFilter.estimateDistanceMeters(sample.filteredDbm)

            _result.value = TechnologyResult(
                technology = DiscoveryTechnology.BLE,
                detectionStatus = DetectionStatus.DETECTED,
                timestampMs = sample.timestampMs,
                signalStrengthDbm = sample.rawDbm,
                filteredSignalDbm = sample.filteredDbm,
                distanceMeters = estDist,
                confidence = 0.72f,
                accuracyMeters = (estDist * 0.45f).coerceAtLeast(1.0f),
                hardwareAvailability = CapabilityStatus.SUPPORTED,
                permissionAvailability = true,
                connectionStatus = "RSSI ${sample.rawDbm} dBm (filtered ${sample.filteredDbm.toInt()} dBm)",
                isCached = false
            )

            if (activeGatt == null && hasConnectPermission()) {
                activeGatt = result.device.connectGatt(context, false, gattClientCallback, BluetoothDevice.TRANSPORT_LE)
            }
        }

        override fun onScanFailed(errorCode: Int) {
            _result.value = _result.value.copy(
                detectionStatus = DetectionStatus.ERROR,
                errorMessage = "BLE scan failed (code $errorCode)"
            )
        }
    }

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartSuccess(settingsInEffect: AdvertiseSettings?) {}
        override fun onStartFailure(errorCode: Int) {
            isAdvertising = false
        }
    }

    private val gattClientCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                _result.value = _result.value.copy(
                    detectionStatus = DetectionStatus.CONNECTED,
                    connectionStatus = "GATT Connected",
                    confidence = 0.82f
                )
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                if (activeGatt == gatt) activeGatt = null
            }
        }
    }

    private val gattServerCallback = object : BluetoothGattServerCallback() {
        @SuppressLint("MissingPermission")
        override fun onCharacteristicWriteRequest(
            device: BluetoothDevice,
            requestId: Int,
            characteristic: BluetoothGattCharacteristic,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray?
        ) {
            if (characteristic.uuid == FINDLY_CONTROL_CHAR_UUID && value != null) {
                val cmd = value.toString(Charsets.UTF_8)
                if (cmd.startsWith("SOUND:")) {
                    onSoundRequested?.invoke(cmd.removePrefix("SOUND:"))
                }
            }
            if (responseNeeded && hasConnectPermission()) {
                gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, 0, null)
            }
        }
    }

    private fun hasScanPermission(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED
    } else {
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }

    private fun hasAdvertisePermission(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.BLUETOOTH_ADVERTISE) == PackageManager.PERMISSION_GRANTED
    } else true

    private fun hasConnectPermission(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        ContextCompat.checkSelfPermission(context, android.Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    } else true

    companion object {
        val FINDLY_SERVICE_UUID: UUID = UUID.fromString("0000F1D0-0000-1000-8000-00805F9B34FB")
        val FINDLY_CONTROL_CHAR_UUID: UUID = UUID.fromString("0000F1D1-0000-1000-8000-00805F9B34FB")
    }
}
