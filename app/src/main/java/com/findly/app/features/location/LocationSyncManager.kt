package com.findly.app.features.location

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Location
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.BatteryManager
import androidx.core.content.ContextCompat
import com.findly.app.services.CapabilityStatus
import com.findly.app.services.DetectionStatus
import com.findly.app.services.DiscoveryTechnology
import com.findly.app.services.TechnologyResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await

data class ConnectivitySnapshot(
    val wifiConnected: Boolean = false,
    val cellularConnected: Boolean = false,
    val internetAvailable: Boolean = false,
    val transportLabel: String = "Offline"
)

class LocationSyncManager(private val context: Context) {

    private val fusedClient = LocationServices.getFusedLocationProviderClient(context)
    private val connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val _connectivity = MutableStateFlow(readConnectivitySnapshot())
    val connectivity: StateFlow<ConnectivitySnapshot> = _connectivity.asStateFlow()

    private val _gpsResult = MutableStateFlow(
        TechnologyResult(
            technology = DiscoveryTechnology.GPS_GNSS,
            detectionStatus = DetectionStatus.UNAVAILABLE,
            hardwareAvailability = CapabilityStatus.SUPPORTED,
            permissionAvailability = hasLocationPermission(),
            connectionStatus = "Idle"
        )
    )
    val gpsResult: StateFlow<TechnologyResult> = _gpsResult.asStateFlow()

    private val _cellularResult = MutableStateFlow(
        TechnologyResult(
            technology = DiscoveryTechnology.CELLULAR,
            detectionStatus = DetectionStatus.UNAVAILABLE,
            hardwareAvailability = CapabilityStatus.SUPPORTED,
            permissionAvailability = true,
            connectionStatus = "Checking connectivity"
        )
    )
    val cellularResult: StateFlow<TechnologyResult> = _cellularResult.asStateFlow()

    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    fun startMonitoringConnectivity() {
        updateConnectivityStates()
        if (networkCallback != null) return
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) = updateConnectivityStates()
            override fun onLost(network: Network) = updateConnectivityStates()
            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = updateConnectivityStates()
        }
        networkCallback = cb
        val req = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        runCatching { connectivityManager.registerNetworkCallback(req, cb) }
    }

    fun stopMonitoringConnectivity() {
        networkCallback?.let { runCatching { connectivityManager.unregisterNetworkCallback(it) } }
        networkCallback = null
    }

    private fun updateConnectivityStates() {
        val snap = readConnectivitySnapshot()
        _connectivity.value = snap
        _cellularResult.value = TechnologyResult(
            technology = DiscoveryTechnology.CELLULAR,
            detectionStatus = if (snap.internetAvailable) DetectionStatus.CONNECTED else DetectionStatus.UNAVAILABLE,
            timestampMs = System.currentTimeMillis(),
            confidence = if (snap.internetAvailable) 0.5f else 0f,
            hardwareAvailability = CapabilityStatus.SUPPORTED,
            permissionAvailability = true,
            connectionStatus = snap.transportLabel
        )
    }

    fun readConnectivitySnapshot(): ConnectivitySnapshot {
        val active = connectivityManager.activeNetwork
        val caps = active?.let { connectivityManager.getNetworkCapabilities(it) }
        val wifi = caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        val cell = caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true
        val internet = caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true &&
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        val label = when {
            wifi && internet -> "Wi-Fi + Internet"
            cell && internet -> "Cellular + Internet"
            wifi -> "Local Wi-Fi (no internet)"
            cell -> "Cellular (limited)"
            else -> "Offline"
        }
        return ConnectivitySnapshot(wifi, cell, internet, label)
    }

    fun readBatteryPercent(): Int {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        return if (level >= 0 && scale > 0) (level * 100) / scale else -1
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchBestLocation(): Location? {
        if (!hasLocationPermission()) {
            _gpsResult.value = _gpsResult.value.copy(
                detectionStatus = DetectionStatus.UNAVAILABLE,
                permissionAvailability = false,
                connectionStatus = "Location permission required"
            )
            return null
        }
        val current = runCatching {
            val cts = CancellationTokenSource()
            fusedClient.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, cts.token).await()
        }.getOrNull() ?: runCatching { fusedClient.lastLocation.await() }.getOrNull()

        if (current != null) {
            _gpsResult.value = TechnologyResult(
                technology = DiscoveryTechnology.GPS_GNSS,
                detectionStatus = DetectionStatus.DETECTED,
                timestampMs = current.time,
                accuracyMeters = current.accuracy,
                confidence = 0.6f,
                hardwareAvailability = CapabilityStatus.SUPPORTED,
                permissionAvailability = true,
                connectionStatus = "Location ±${current.accuracy.toInt()}m (indoor GPS may vary)",
                isCached = false
            )
        }
        return current
    }

    fun hasLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }
}
