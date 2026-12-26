package com.findly.app.services

import kotlinx.serialization.Serializable

enum class DiscoveryTechnology(val displayName: String, val priority: Int) {
    UWB("Ultra-Wideband (UWB)", 1),
    WIFI_RTT("Wi-Fi RTT (802.11mc)", 2),
    BLE("Bluetooth LE", 3),
    NEARBY_CONNECTIONS("Nearby Connections", 4),
    WIFI_LOCAL("Wi-Fi Local (NSD/TCP)", 5),
    WIFI_DIRECT("Wi-Fi Direct", 6),
    WIFI_AWARE("Wi-Fi Aware", 7),
    BLUETOOTH_CLASSIC("Bluetooth Classic", 8),
    GPS_GNSS("GPS / GNSS", 9),
    CELLULAR("Cellular / Internet", 10)
}

enum class CapabilityStatus(val label: String) {
    SUPPORTED("Supported"),
    UNSUPPORTED("Unsupported"),
    PERMISSION_REQUIRED("Permission required"),
    HARDWARE_UNAVAILABLE("Hardware unavailable"),
    TEMPORARILY_UNAVAILABLE("Temporarily unavailable")
}

enum class DetectionStatus(val label: String) {
    DETECTED("Detected"),
    CONNECTED("Connected"),
    SEARCHING("Searching"),
    UNAVAILABLE("Unavailable"),
    CACHED("Cached / Last-known"),
    ERROR("Error")
}

enum class SignalTrend(val label: String) {
    GETTING_CLOSER("You're getting closer"),
    MOVING_FARTHER("You're moving farther away"),
    STABLE("Signal is stable"),
    INSUFFICIENT_DATA("Collecting signal samples...")
}

data class TechnologyResult(
    val technology: DiscoveryTechnology,
    val detectionStatus: DetectionStatus,
    val timestampMs: Long = System.currentTimeMillis(),
    val signalStrengthDbm: Int? = null,
    val filteredSignalDbm: Float? = null,
    val distanceMeters: Float? = null,
    val azimuthDegrees: Float? = null,
    val elevationDegrees: Float? = null,
    val confidence: Float = 0f,
    val accuracyMeters: Float? = null,
    val hardwareAvailability: CapabilityStatus = CapabilityStatus.UNSUPPORTED,
    val permissionAvailability: Boolean = false,
    val connectionStatus: String = "Idle",
    val errorMessage: String? = null,
    val isCached: Boolean = false
)

data class RssiSample(
    val timestampMs: Long,
    val rawDbm: Int,
    val filteredDbm: Float
)

data class HardwareCapabilityItem(
    val name: String,
    val status: CapabilityStatus,
    val detail: String,
    val requiredPermissions: List<String> = emptyList()
)

data class SmartRecommendation(
    val title: String,
    val reason: String,
    val actionLabel: String,
    val actionKey: String // "find_nearby", "local_wifi", "uwb", "last_location", "permissions", "play_sound"
)

data class UnifiedDiscoveryAssessment(
    val targetDeviceId: String?,
    val primaryTechnology: DiscoveryTechnology?,
    val feedbackBanner: String,
    val proximityLabel: String,
    val signalTrend: SignalTrend,
    val estimatedDistanceMeters: Float?,
    val directionAzimuthDegrees: Float?,
    val isDirectionalSupported: Boolean,
    val isDeviceReachable: Boolean,
    val results: Map<DiscoveryTechnology, TechnologyResult>,
    val recommendation: SmartRecommendation?
)

data class SearchSessionSummary(
    val startedAtMs: Long,
    val endedAtMs: Long,
    val durationSeconds: Long,
    val technologiesUsed: List<DiscoveryTechnology>,
    val lastSuccessfulDetectionMs: Long?,
    val finalTrend: SignalTrend,
    val proximityImproved: Boolean,
    val deviceReached: Boolean
)

@Serializable
data class DeviceTelemetryPayload(
    val deviceId: String,
    val deviceName: String,
    val modelName: String,
    val batteryPercent: Int,
    val bluetoothAvailable: Boolean,
    val wifiAvailable: Boolean,
    val internetAvailable: Boolean,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val accuracyMeters: Float? = null,
    val timestampMs: Long = System.currentTimeMillis()
)
