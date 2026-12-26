package com.findly.app.features.compatibility

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.net.wifi.WifiManager
import android.nfc.NfcAdapter
import android.os.Build
import androidx.core.content.ContextCompat
import com.findly.app.services.CapabilityStatus
import com.findly.app.services.HardwareCapabilityItem
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability

class HardwareCompatibilityInspector(private val context: Context) {

    fun inspectAll(): List<HardwareCapabilityItem> {
        val pm = context.packageManager
        val btManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val btAdapter: BluetoothAdapter? = btManager?.adapter
        val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager

        val items = mutableListOf<HardwareCapabilityItem>()

        // 1. Bluetooth LE
        val hasBleFeature = pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
        val blePerm = hasBtPermissions()
        val bleStatus = when {
            !hasBleFeature || btAdapter == null -> CapabilityStatus.UNSUPPORTED
            !blePerm -> CapabilityStatus.PERMISSION_REQUIRED
            !btAdapter.isEnabled -> CapabilityStatus.TEMPORARILY_UNAVAILABLE
            else -> CapabilityStatus.SUPPORTED
        }
        val canAdvertise = runCatching { btAdapter?.isMultipleAdvertisementSupported == true }.getOrDefault(false)
        items += HardwareCapabilityItem(
            name = "Bluetooth Low Energy (BLE)",
            status = bleStatus,
            detail = if (hasBleFeature) {
                "Scanning supported. Peripheral advertising: ${if (canAdvertise) "Supported" else "Unavailable/Limited"}."
            } else "BLE hardware feature not present.",
            requiredPermissions = btPermissionsList()
        )

        // 2. Bluetooth Classic
        val hasBtClassic = pm.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH)
        items += HardwareCapabilityItem(
            name = "Bluetooth Classic",
            status = when {
                !hasBtClassic || btAdapter == null -> CapabilityStatus.UNSUPPORTED
                !blePerm -> CapabilityStatus.PERMISSION_REQUIRED
                !btAdapter.isEnabled -> CapabilityStatus.TEMPORARILY_UNAVAILABLE
                else -> CapabilityStatus.SUPPORTED
            },
            detail = "Used for bonded device monitoring without interfering with BLE scans.",
            requiredPermissions = btPermissionsList()
        )

        // 3. Wi-Fi Local (NSD/TCP)
        val hasWifi = pm.hasSystemFeature(PackageManager.FEATURE_WIFI)
        items += HardwareCapabilityItem(
            name = "Wi-Fi Local Network (NSD / TCP)",
            status = when {
                !hasWifi || wifiManager == null -> CapabilityStatus.UNSUPPORTED
                !wifiManager.isWifiEnabled -> CapabilityStatus.TEMPORARILY_UNAVAILABLE
                else -> CapabilityStatus.SUPPORTED
            },
            detail = "Discovers paired Findly devices on the same home Wi-Fi via mDNS/NSD."
        )

        // 4. Wi-Fi Direct
        val hasWifiDirect = pm.hasSystemFeature(PackageManager.FEATURE_WIFI_DIRECT)
        val nearbyWifiPerm = hasNearbyWifiOrLocationPerm()
        items += HardwareCapabilityItem(
            name = "Wi-Fi Direct (P2P)",
            status = when {
                !hasWifiDirect -> CapabilityStatus.UNSUPPORTED
                !nearbyWifiPerm -> CapabilityStatus.PERMISSION_REQUIRED
                else -> CapabilityStatus.SUPPORTED
            },
            detail = if (hasWifiDirect) "Peer-to-peer Wi-Fi Direct supported." else "Wi-Fi Direct not supported.",
            requiredPermissions = nearbyWifiPermissionsList()
        )

        // 5. Wi-Fi Aware
        val hasWifiAware = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            pm.hasSystemFeature(PackageManager.FEATURE_WIFI_AWARE)
        items += HardwareCapabilityItem(
            name = "Wi-Fi Aware (NAN)",
            status = when {
                !hasWifiAware -> CapabilityStatus.UNSUPPORTED
                !nearbyWifiPerm -> CapabilityStatus.PERMISSION_REQUIRED
                else -> CapabilityStatus.SUPPORTED
            },
            detail = if (hasWifiAware) "Neighbor Awareness Networking supported." else "Hardware/OS does not support Wi-Fi Aware.",
            requiredPermissions = nearbyWifiPermissionsList()
        )

        // 6. Wi-Fi RTT
        val hasWifiRtt = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            pm.hasSystemFeature(PackageManager.FEATURE_WIFI_RTT)
        items += HardwareCapabilityItem(
            name = "Wi-Fi RTT (802.11mc)",
            status = when {
                !hasWifiRtt -> CapabilityStatus.UNSUPPORTED
                !hasFineLocation() || !nearbyWifiPerm -> CapabilityStatus.PERMISSION_REQUIRED
                else -> CapabilityStatus.SUPPORTED
            },
            detail = if (hasWifiRtt) "Supported by phone; requires 802.11mc-capable router for ranging." else "Phone hardware does not support Wi-Fi RTT.",
            requiredPermissions = listOf(Manifest.permission.ACCESS_FINE_LOCATION) + nearbyWifiPermissionsList()
        )

        // 7. Ultra-Wideband (UWB)
        val hasUwbFeature = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            pm.hasSystemFeature("android.hardware.uwb")
        val hasUwbPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.UWB_RANGING) == PackageManager.PERMISSION_GRANTED
        } else false
        items += HardwareCapabilityItem(
            name = "Ultra-Wideband (UWB)",
            status = when {
                !hasUwbFeature -> CapabilityStatus.UNSUPPORTED
                !hasUwbPerm -> CapabilityStatus.PERMISSION_REQUIRED
                else -> CapabilityStatus.SUPPORTED
            },
            detail = if (hasUwbFeature) "UWB ranging hardware detected." else "Device lacks UWB radio hardware.",
            requiredPermissions = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) listOf(Manifest.permission.UWB_RANGING) else emptyList()
        )

        // 8. Google Nearby Connections
        val gmsAvailable = GoogleApiAvailability.getInstance()
            .isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
        items += HardwareCapabilityItem(
            name = "Google Nearby Connections",
            status = when {
                !gmsAvailable -> CapabilityStatus.UNSUPPORTED
                !blePerm || !hasFineLocation() -> CapabilityStatus.PERMISSION_REQUIRED
                else -> CapabilityStatus.SUPPORTED
            },
            detail = if (gmsAvailable) "Play Services Nearby P2P_CLUSTER available." else "Google Play Services unavailable.",
            requiredPermissions = btPermissionsList() + listOf(Manifest.permission.ACCESS_FINE_LOCATION)
        )

        // 9. GNSS / GPS
        val hasGps = pm.hasSystemFeature(PackageManager.FEATURE_LOCATION_GPS)
        items += HardwareCapabilityItem(
            name = "GNSS / GPS & Fused Location",
            status = when {
                !hasGps -> CapabilityStatus.HARDWARE_UNAVAILABLE
                !hasFineLocation() -> CapabilityStatus.PERMISSION_REQUIRED
                else -> CapabilityStatus.SUPPORTED
            },
            detail = "Used for last-known location sync; indoor accuracy is limited.",
            requiredPermissions = listOf(Manifest.permission.ACCESS_FINE_LOCATION)
        )

        // 10. Companion Device Manager
        val hasCdm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            pm.hasSystemFeature(PackageManager.FEATURE_COMPANION_DEVICE_SETUP)
        items += HardwareCapabilityItem(
            name = "Companion Device Manager",
            status = if (hasCdm) CapabilityStatus.SUPPORTED else CapabilityStatus.UNSUPPORTED,
            detail = "Improves background reliability for paired devices."
        )

        // 11. NFC
        val nfcAdapter = NfcAdapter.getDefaultAdapter(context)
        items += HardwareCapabilityItem(
            name = "NFC (Tap-to-Pair)",
            status = when {
                nfcAdapter == null -> CapabilityStatus.UNSUPPORTED
                !nfcAdapter.isEnabled -> CapabilityStatus.TEMPORARILY_UNAVAILABLE
                else -> CapabilityStatus.SUPPORTED
            },
            detail = if (nfcAdapter != null) "Optional close-range pairing helper." else "No NFC hardware."
        )

        // 12. Motion & Orientation Sensors
        val hasRotation = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) != null
        val hasMag = sensorManager?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD) != null
        items += HardwareCapabilityItem(
            name = "Orientation & Compass Sensors",
            status = if (hasRotation || hasMag) CapabilityStatus.SUPPORTED else CapabilityStatus.HARDWARE_UNAVAILABLE,
            detail = "Stabilizes Finder orientation UI (does not independently locate another phone)."
        )

        return items
    }

    fun hasBtPermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    fun hasFineLocation(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun hasNearbyWifiOrLocationPerm(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.NEARBY_WIFI_DEVICES) == PackageManager.PERMISSION_GRANTED
        } else {
            hasFineLocation()
        }
    }

    private fun btPermissionsList(): List<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            listOf(
                Manifest.permission.BLUETOOTH_SCAN,
                Manifest.permission.BLUETOOTH_ADVERTISE,
                Manifest.permission.BLUETOOTH_CONNECT
            )
        } else {
            listOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }

    private fun nearbyWifiPermissionsList(): List<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            listOf(Manifest.permission.NEARBY_WIFI_DEVICES)
        } else {
            listOf(Manifest.permission.ACCESS_FINE_LOCATION)
        }
    }
}
