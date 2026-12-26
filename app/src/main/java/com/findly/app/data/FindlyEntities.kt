package com.findly.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class ConnectionState {
    ONLINE,
    OFFLINE,
    UNAVAILABLE,
    CACHED
}

@Entity(tableName = "paired_devices")
data class PairedDeviceEntity(
    @PrimaryKey val deviceId: String,
    val displayName: String,
    val modelName: String,
    val pairedAtMs: Long,
    val isSharingPaused: Boolean = false,
    val allowLocationSharing: Boolean = true,
    val allowBleDiscovery: Boolean = true,
    val allowWifiDiscovery: Boolean = true,
    val allowSoundRequests: Boolean = true,
    val lastSeenMs: Long? = null,
    val lastSyncMs: Long? = null,
    val lastKnownLat: Double? = null,
    val lastKnownLng: Double? = null,
    val lastKnownAccuracyMeters: Float? = null,
    val lastBatteryPercent: Int? = null,
    val lastBluetoothAvailable: Boolean? = null,
    val lastWifiAvailable: Boolean? = null,
    val lastInternetAvailable: Boolean? = null,
    val lastConnectionState: ConnectionState = ConnectionState.OFFLINE
)

@Entity(tableName = "discovery_events")
data class DiscoveryEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deviceId: String,
    val technology: String,
    val status: String,
    val signalStrengthDbm: Int?,
    val distanceMeters: Float?,
    val confidence: Float,
    val timestampMs: Long,
    val notes: String = ""
)

@Entity(tableName = "location_records")
data class LocationRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deviceId: String,
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val batteryPercent: Int?,
    val source: String,
    val timestampMs: Long
)

@Entity(tableName = "connection_timeline")
data class ConnectionTimelineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deviceId: String,
    val eventType: String,
    val isRecorded: Boolean,
    val detail: String,
    val timestampMs: Long
)

@Entity(tableName = "room_fingerprints")
data class RoomFingerprintEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val roomName: String,
    val wifiBssid: String,
    val wifiSsid: String,
    val avgRssiDbm: Int,
    val rttDistanceMm: Int? = null,
    val calibratedAtMs: Long = System.currentTimeMillis()
)
