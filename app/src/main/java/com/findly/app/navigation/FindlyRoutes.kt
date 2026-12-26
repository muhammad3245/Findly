package com.findly.app.navigation

object FindlyRoutes {
    const val ONBOARDING = "onboarding"
    const val ACCOUNT_SETUP = "account_setup"
    const val DASHBOARD = "dashboard"
    const val DEVICES = "devices"
    const val DEVICE_DETAILS = "device_details/{deviceId}"
    const val PAIRING = "pairing"
    const val FIND_NEARBY = "find_nearby"
    const val BLUETOOTH_DETECTOR = "bluetooth_detector"
    const val MULTI_TECH_PANEL = "multi_tech_panel"
    const val LOCATION_MAP = "location_map"
    const val DISCOVERY_HISTORY = "discovery_history"
    const val CONNECTION_TIMELINE = "connection_timeline"
    const val HARDWARE_COMPATIBILITY = "hardware_compatibility"
    const val PRIVACY_DASHBOARD = "privacy_dashboard"
    const val PERMISSIONS = "permissions"
    const val NOTIFICATION_SETTINGS = "notification_settings"
    const val APP_SETTINGS = "app_settings"
    const val BATTERY_PROFILES = "battery_profiles"
    const val ROOM_CALIBRATION = "room_calibration"
    const val CLOUD_RELAY = "cloud_relay"

    fun deviceDetails(deviceId: String) = "device_details/$deviceId"
}
