package com.findly.app.features.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.findly.app.FindlyViewModel
import com.findly.app.data.DiscoveryProfile
import com.findly.app.designsystem.AppearanceMode
import com.findly.app.designsystem.CircleIconButton
import com.findly.app.designsystem.CleanCard
import com.findly.app.designsystem.FindlyPageHeader
import com.findly.app.designsystem.FindlyThemeId
import com.findly.app.designsystem.HelpBadge
import com.findly.app.designsystem.LocalFindlyPalette
import com.findly.app.designsystem.OverlineLabel
import com.findly.app.designsystem.PillTone
import com.findly.app.designsystem.SecondaryButton
import com.findly.app.designsystem.StatusPill
import kotlinx.coroutines.launch

@Composable
fun NotificationSettingsScreen(
    vm: FindlyViewModel,
    onBack: () -> Unit
) {
    val palette = LocalFindlyPalette.current
    val settings by vm.settings.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        FindlyPageHeader(
            overline = "Alerts",
            title = "Notifications",
            actions = {
                CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
            }
        )

        CleanCard {
            OverlineLabel("Device Availability Alerts")
            NotifToggle("Paired device becomes reachable", settings.notifyDeviceReachable) {
                vm.setNotificationPref("reachable", it)
            }
            NotifToggle("Device reconnects after offline", settings.notifyDeviceReconnected) {
                vm.setNotificationPref("reconnected", it)
            }
            NotifToggle("Location sharing stopped", settings.notifySharingStopped) {
                vm.setNotificationPref("sharing_stopped", it)
            }
            NotifToggle("Paired device battery low (<15%)", settings.notifyLowBattery) {
                vm.setNotificationPref("low_battery", it)
            }
            NotifToggle("Left-behind / unexpected disconnect", settings.notifyLeftBehind) {
                vm.setNotificationPref("left_behind", it)
            }
            NotifToggle("Pairing revoked", settings.notifyPairingRevoked) {
                vm.setNotificationPref("revoked", it)
            }
        }

        CleanCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OverlineLabel("'Under Cushions' Alert Mode")
                HelpBadge(
                    title = "Under Cushions Alert Mode",
                    explanation = "When a paired Finder rings this phone, Findly can blink the camera flashlight, pulse a rhythmic vibration, and start the ringtone gently before escalating."
                )
            }
            NotifToggle("Camera flashlight strobe", settings.flashlightAlertEnabled) {
                vm.setAlertOption("flashlight", it)
            }
            NotifToggle("SOS Morse code flash (... --- ...)", settings.sosFlashPattern) {
                vm.setAlertOption("sos_flash", it)
            }
            NotifToggle("Rhythmic haptic vibration", settings.hapticAlertEnabled) {
                vm.setAlertOption("haptic", it)
            }
            NotifToggle("Escalating chime volume", settings.escalatingChimeEnabled) {
                vm.setAlertOption("escalating", it)
            }
            val ctx = androidx.compose.ui.platform.LocalContext.current
            val nm = ctx.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            val dndAccessGranted = nm.isNotificationPolicyAccessGranted
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Lower Do Not Disturb when ringing",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textPrimary
                    )
                    HelpBadge(
                        title = "Opt-In DND Override",
                        explanation = "Optional: When enabled AND Android's 'Do Not Disturb access' is granted by this phone's owner, Findly temporarily lowers DND while ringing and restores it as soon as you tap Stop."
                    )
                }
                Switch(
                    checked = settings.allowDndOverrideOnRing,
                    onCheckedChange = { wantEnable ->
                        vm.setAlertOption("dnd_override", wantEnable)
                        if (wantEnable && !dndAccessGranted) {
                            ctx.startActivity(
                                android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                                    .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    }
                )
            }
            if (settings.allowDndOverrideOnRing && !dndAccessGranted) {
                SecondaryButton(
                    text = "Grant Android DND Access",
                    onClick = {
                        ctx.startActivity(
                            android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
            val testScope = androidx.compose.runtime.rememberCoroutineScope()
            SecondaryButton(
                text = "Test Alert on This Phone (3s)",
                onClick = {
                    val ok = vm.engine.acousticFinder.startSoundIfAllowed(
                        requesterName = "Self Test",
                        enableFlashlight = settings.flashlightAlertEnabled,
                        enableHaptic = settings.hapticAlertEnabled,
                        escalating = settings.escalatingChimeEnabled,
                        allowDndOverride = settings.allowDndOverrideOnRing,
                        sosMorse = settings.sosFlashPattern
                    )
                    if (!ok) {
                        vm.showBanner("Muted by Do Not Disturb / Silent mode")
                    } else {
                        testScope.launch {
                            kotlinx.coroutines.delay(3000L)
                            vm.engine.acousticFinder.stopSound()
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun NotifToggle(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val palette = LocalFindlyPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
fun AppSettingsScreen(
    vm: FindlyViewModel,
    onBack: () -> Unit,
    onOpenCompatibility: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenBatteryProfiles: () -> Unit,
    onOpenTimeline: () -> Unit
) {
    val palette = LocalFindlyPalette.current
    val settings by vm.settings.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        FindlyPageHeader(
            overline = "Configuration",
            title = "Settings",
            actions = {
                CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
            }
        )

        CleanCard {
            OverlineLabel("Appearance & Theme")
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppearanceMode.entries.forEach { mode ->
                    SecondaryButton(
                        text = mode.displayName,
                        onClick = { vm.setAppearance(mode) },
                        tint = if (settings.appearanceMode == mode) palette.accent else palette.textSecondary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            OverlineLabel("Color Palette")
            FindlyThemeId.entries.chunked(2).forEach { pair ->
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { t ->
                        SecondaryButton(
                            text = t.displayName,
                            onClick = { vm.setTheme(t) },
                            tint = if (settings.themeId == t) palette.accent else palette.textSecondary,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            OverlineLabel("Typography Scale (${String.format("%.2fx", settings.fontScale)})")
            Slider(
                value = settings.fontScale,
                onValueChange = { vm.setFontScale(it) },
                valueRange = 0.85f..1.25f
            )
        }

        CleanCard {
            OverlineLabel("Location Sync Interval")
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(5, 15, 30, 60).forEach { mins ->
                    SecondaryButton(
                        text = "${mins}m",
                        onClick = { vm.setLocationInterval(mins) },
                        tint = if (settings.locationIntervalMinutes == mins) palette.accent else palette.textSecondary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            Text(
                text = "Note: Android WorkManager enforces a 15-minute minimum for periodic background jobs; 5m applies during active foreground sharing.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted
            )
        }

        CleanCard {
            OverlineLabel("System & Diagnostics")
            SecondaryButton("Battery & Discovery Profiles (${settings.discoveryProfile.label})", onOpenBatteryProfiles, Modifier.fillMaxWidth())
            SecondaryButton("Hardware Compatibility Report", onOpenCompatibility, Modifier.fillMaxWidth())
            SecondaryButton("Permissions & OS Limits", onOpenPermissions, Modifier.fillMaxWidth())
            SecondaryButton("Connection Timeline", onOpenTimeline, Modifier.fillMaxWidth())
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun BatteryProfilesScreen(
    vm: FindlyViewModel,
    onBack: () -> Unit
) {
    val palette = LocalFindlyPalette.current
    val settings by vm.settings.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        FindlyPageHeader(
            overline = "Power & Radios",
            title = "Discovery Profiles",
            actions = {
                CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
            }
        )

        DiscoveryProfile.entries.forEach { profile ->
            val selected = settings.discoveryProfile == profile
            CleanCard(
                subtle = selected,
                onClick = { vm.setProfile(profile) }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(profile.label, style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                    if (selected) StatusPill("Active", tone = PillTone.ACCENT)
                }
                Text(profile.subtitle, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
                Text(profile.bleIntervalDescription, style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
