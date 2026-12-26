package com.findly.app.data

import android.content.Context
import android.os.Build
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.findly.app.designsystem.AppearanceMode
import com.findly.app.designsystem.FindlyThemeId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "findly_preferences")

enum class DeviceRole(val label: String, val description: String) {
    FINDER("Finder", "Locate and inspect paired devices"),
    DEVICE("Device", "Share availability and respond to finding"),
    BOTH("Finder & Device", "Locate other phones and be discoverable")
}

enum class DiscoveryProfile(
    val label: String,
    val subtitle: String,
    val bleIntervalDescription: String
) {
    BATTERY_SAVER("Battery Saver", "Minimal radio activity, cached data prioritized", "Low power scan • 60s burst"),
    BALANCED("Balanced", "Efficient BLE + local Wi-Fi discovery", "Balanced scan • Adaptive"),
    ACTIVE_SEARCH("Active Search", "Real-time RSSI, UWB, Wi-Fi RTT & Nearby", "Low-latency continuous")
}

data class FindlyUserSettings(
    val onboardingCompleted: Boolean = false,
    val accountSetupCompleted: Boolean = false,
    val ownerName: String = "My Account",
    val localDeviceName: String = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
    val deviceRole: DeviceRole = DeviceRole.BOTH,
    val discoveryProfile: DiscoveryProfile = DiscoveryProfile.BALANCED,
    val locationIntervalMinutes: Int = 15,
    val isDeviceSharingEnabled: Boolean = false,
    val selectedDeviceId: String? = null,
    val themeId: FindlyThemeId = FindlyThemeId.FIND_MY_BLUE,
    val appearanceMode: AppearanceMode = AppearanceMode.SYSTEM,
    val fontScale: Float = 1.0f,
    val notifyDeviceReachable: Boolean = true,
    val notifyDeviceReconnected: Boolean = true,
    val notifySharingStopped: Boolean = true,
    val notifyLowBattery: Boolean = true,
    val notifyPairingRevoked: Boolean = true,
    val notifyLeftBehind: Boolean = true,
    val flashlightAlertEnabled: Boolean = true,
    val hapticAlertEnabled: Boolean = true,
    val escalatingChimeEnabled: Boolean = true,
    val allowDndOverrideOnRing: Boolean = false,
    val sosFlashPattern: Boolean = false,
    val cloudRelayEnabled: Boolean = false,
    val cloudRelayUrl: String = ""
)

class FindlyPreferences(private val context: Context) {

    val settingsFlow: Flow<FindlyUserSettings> = context.dataStore.data.map { prefs ->
        FindlyUserSettings(
            onboardingCompleted = prefs[KEY_ONBOARDING] ?: false,
            accountSetupCompleted = prefs[KEY_ACCOUNT_SETUP] ?: false,
            ownerName = prefs[KEY_OWNER_NAME] ?: "My Account",
            localDeviceName = prefs[KEY_DEVICE_NAME] ?: "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            deviceRole = prefs[KEY_ROLE]?.let { runCatching { DeviceRole.valueOf(it) }.getOrNull() } ?: DeviceRole.BOTH,
            discoveryProfile = prefs[KEY_PROFILE]?.let { runCatching { DiscoveryProfile.valueOf(it) }.getOrNull() } ?: DiscoveryProfile.BALANCED,
            locationIntervalMinutes = prefs[KEY_LOC_INTERVAL] ?: 15,
            isDeviceSharingEnabled = prefs[KEY_SHARING_ENABLED] ?: false,
            selectedDeviceId = prefs[KEY_SELECTED_DEVICE],
            themeId = prefs[KEY_THEME]?.let { runCatching { FindlyThemeId.valueOf(it) }.getOrNull() } ?: FindlyThemeId.FIND_MY_BLUE,
            appearanceMode = prefs[KEY_APPEARANCE]?.let { runCatching { AppearanceMode.valueOf(it) }.getOrNull() } ?: AppearanceMode.SYSTEM,
            fontScale = prefs[KEY_FONT_SCALE] ?: 1.0f,
            notifyDeviceReachable = prefs[KEY_N_REACHABLE] ?: true,
            notifyDeviceReconnected = prefs[KEY_N_RECONNECTED] ?: true,
            notifySharingStopped = prefs[KEY_N_SHARING_STOPPED] ?: true,
            notifyLowBattery = prefs[KEY_N_LOW_BATTERY] ?: true,
            notifyPairingRevoked = prefs[KEY_N_REVOKED] ?: true,
            notifyLeftBehind = prefs[KEY_N_LEFT_BEHIND] ?: true,
            flashlightAlertEnabled = prefs[KEY_FLASHLIGHT_ALERT] ?: true,
            hapticAlertEnabled = prefs[KEY_HAPTIC_ALERT] ?: true,
            escalatingChimeEnabled = prefs[KEY_ESCALATING_CHIME] ?: true,
            allowDndOverrideOnRing = prefs[KEY_ALLOW_DND_OVERRIDE] ?: false,
            sosFlashPattern = prefs[KEY_SOS_FLASH] ?: false,
            cloudRelayEnabled = prefs[KEY_CLOUD_RELAY_ENABLED] ?: false,
            cloudRelayUrl = prefs[KEY_CLOUD_RELAY_URL] ?: ""
        )
    }

    suspend fun setOnboardingCompleted(done: Boolean) = context.dataStore.edit { it[KEY_ONBOARDING] = done }
    suspend fun setAccountSetup(ownerName: String, deviceName: String, role: DeviceRole) = context.dataStore.edit {
        it[KEY_OWNER_NAME] = ownerName
        it[KEY_DEVICE_NAME] = deviceName
        it[KEY_ROLE] = role.name
        it[KEY_ACCOUNT_SETUP] = true
    }

    suspend fun setDeviceRole(role: DeviceRole) = context.dataStore.edit { it[KEY_ROLE] = role.name }
    suspend fun setDiscoveryProfile(profile: DiscoveryProfile) = context.dataStore.edit { it[KEY_PROFILE] = profile.name }
    suspend fun setLocationInterval(minutes: Int) = context.dataStore.edit { it[KEY_LOC_INTERVAL] = minutes }
    suspend fun setSharingEnabled(enabled: Boolean) = context.dataStore.edit { it[KEY_SHARING_ENABLED] = enabled }
    suspend fun setSelectedDeviceId(id: String?) = context.dataStore.edit {
        if (id == null) it.remove(KEY_SELECTED_DEVICE) else it[KEY_SELECTED_DEVICE] = id
    }
    suspend fun setTheme(themeId: FindlyThemeId) = context.dataStore.edit { it[KEY_THEME] = themeId.name }
    suspend fun setAppearanceMode(mode: AppearanceMode) = context.dataStore.edit { it[KEY_APPEARANCE] = mode.name }
    suspend fun setFontScale(scale: Float) = context.dataStore.edit { it[KEY_FONT_SCALE] = scale.coerceIn(0.85f, 1.25f) }
    suspend fun setNotificationPref(key: String, enabled: Boolean) = context.dataStore.edit {
        when (key) {
            "reachable" -> it[KEY_N_REACHABLE] = enabled
            "reconnected" -> it[KEY_N_RECONNECTED] = enabled
            "sharing_stopped" -> it[KEY_N_SHARING_STOPPED] = enabled
            "low_battery" -> it[KEY_N_LOW_BATTERY] = enabled
            "revoked" -> it[KEY_N_REVOKED] = enabled
            "left_behind" -> it[KEY_N_LEFT_BEHIND] = enabled
        }
    }

    suspend fun setAlertOption(key: String, enabled: Boolean) = context.dataStore.edit {
        when (key) {
            "flashlight" -> it[KEY_FLASHLIGHT_ALERT] = enabled
            "haptic" -> it[KEY_HAPTIC_ALERT] = enabled
            "escalating" -> it[KEY_ESCALATING_CHIME] = enabled
            "dnd_override" -> it[KEY_ALLOW_DND_OVERRIDE] = enabled
            "sos_flash" -> it[KEY_SOS_FLASH] = enabled
        }
    }

    suspend fun setCloudRelay(enabled: Boolean, url: String) = context.dataStore.edit {
        it[KEY_CLOUD_RELAY_ENABLED] = enabled
        it[KEY_CLOUD_RELAY_URL] = url.trim()
    }

    companion object {
        private val KEY_ONBOARDING = booleanPreferencesKey("onboarding_completed")
        private val KEY_ACCOUNT_SETUP = booleanPreferencesKey("account_setup_completed")
        private val KEY_OWNER_NAME = stringPreferencesKey("owner_name")
        private val KEY_DEVICE_NAME = stringPreferencesKey("local_device_name")
        private val KEY_ROLE = stringPreferencesKey("device_role")
        private val KEY_PROFILE = stringPreferencesKey("discovery_profile")
        private val KEY_LOC_INTERVAL = intPreferencesKey("location_interval_min")
        private val KEY_SHARING_ENABLED = booleanPreferencesKey("device_sharing_enabled")
        private val KEY_SELECTED_DEVICE = stringPreferencesKey("selected_device_id")
        private val KEY_THEME = stringPreferencesKey("theme_id")
        private val KEY_APPEARANCE = stringPreferencesKey("appearance_mode")
        private val KEY_FONT_SCALE = floatPreferencesKey("font_scale")
        private val KEY_N_REACHABLE = booleanPreferencesKey("n_reachable")
        private val KEY_N_RECONNECTED = booleanPreferencesKey("n_reconnected")
        private val KEY_N_SHARING_STOPPED = booleanPreferencesKey("n_sharing_stopped")
        private val KEY_N_LOW_BATTERY = booleanPreferencesKey("n_low_battery")
        private val KEY_N_REVOKED = booleanPreferencesKey("n_revoked")
        private val KEY_N_LEFT_BEHIND = booleanPreferencesKey("n_left_behind")
        private val KEY_FLASHLIGHT_ALERT = booleanPreferencesKey("flashlight_alert")
        private val KEY_HAPTIC_ALERT = booleanPreferencesKey("haptic_alert")
        private val KEY_ESCALATING_CHIME = booleanPreferencesKey("escalating_chime")
        private val KEY_ALLOW_DND_OVERRIDE = booleanPreferencesKey("allow_dnd_override")
        private val KEY_SOS_FLASH = booleanPreferencesKey("sos_flash")
        private val KEY_CLOUD_RELAY_ENABLED = booleanPreferencesKey("cloud_relay_enabled")
        private val KEY_CLOUD_RELAY_URL = stringPreferencesKey("cloud_relay_url")
    }
}
