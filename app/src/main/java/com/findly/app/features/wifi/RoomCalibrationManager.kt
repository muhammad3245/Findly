package com.findly.app.features.wifi

import android.annotation.SuppressLint
import android.content.Context
import android.net.wifi.WifiManager
import com.findly.app.data.FindlyDao
import com.findly.app.data.RoomFingerprintEntity
import kotlin.math.abs

class RoomCalibrationManager(
    private val context: Context,
    private val dao: FindlyDao
) {
    private val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    suspend fun calibrateRoom(roomName: String, rttDistanceMm: Int? = null): Result<RoomFingerprintEntity> = runCatching {
        val info = wifiManager?.connectionInfo ?: error("Wi-Fi is unavailable")
        val bssid = info.bssid ?: "unknown"
        val ssid = info.ssid?.removeSurrounding("\"") ?: "Wi-Fi"
        val rssi = info.rssi
        require(rssi > -120) { "Connect to your home Wi-Fi before calibrating a room." }
        val entity = RoomFingerprintEntity(
            roomName = roomName.trim(),
            wifiBssid = bssid,
            wifiSsid = ssid,
            avgRssiDbm = rssi,
            rttDistanceMm = rttDistanceMm,
            calibratedAtMs = System.currentTimeMillis()
        )
        dao.insertRoomFingerprint(entity)
        entity
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    suspend fun estimateCurrentRoom(): Pair<RoomFingerprintEntity, Int>? {
        val info = wifiManager?.connectionInfo ?: return null
        val bssid = info.bssid ?: return null
        val rssi = info.rssi
        if (rssi <= -120) return null

        val rooms = dao.getRoomFingerprintsOnce()
        if (rooms.isEmpty()) return null
        val sameBssid = rooms.filter { it.wifiBssid == bssid }
        val candidates = sameBssid.ifEmpty { rooms }
        val best = candidates.minByOrNull { abs(it.avgRssiDbm - rssi) } ?: return null
        return best to abs(best.avgRssiDbm - rssi)
    }
}
