package com.findly.app.features.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.findly.app.FindlyViewModel
import com.findly.app.designsystem.CircleIconButton
import com.findly.app.designsystem.CleanCard
import com.findly.app.designsystem.FindlyPageHeader
import com.findly.app.designsystem.LocalFindlyPalette
import com.findly.app.designsystem.OverlineLabel
import com.findly.app.designsystem.PillTone
import com.findly.app.designsystem.PrimaryButton
import com.findly.app.designsystem.SecondaryButton
import com.findly.app.designsystem.StatusPill

@Composable
fun PrivacyDashboardScreen(
    vm: FindlyViewModel,
    onBack: () -> Unit
) {
    val palette = LocalFindlyPalette.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val devices by vm.pairedDevices.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        FindlyPageHeader(
            overline = "Transparency & Control",
            title = "Privacy Dashboard",
            actions = {
                CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
            }
        )

        CleanCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    OverlineLabel("Local Device Sharing")
                    Text(
                        text = if (settings.isDeviceSharingEnabled) "Actively Sharing" else "Sharing Off",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary
                    )
                    Text(
                        text = "When enabled, a persistent foreground notification is always shown.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                }
                Switch(
                    checked = settings.isDeviceSharingEnabled,
                    onCheckedChange = { vm.toggleDeviceSharing(it) }
                )
            }
        }

        OverlineLabel("Who Can Access This Device (${devices.size})")
        if (devices.isEmpty()) {
            CleanCard {
                Text("No paired devices have access to this phone.", color = palette.textSecondary)
            }
        } else {
            devices.forEach { dev ->
                CleanCard(padding = 14.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(dev.displayName, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                            Text(
                                text = "Location: ${dev.allowLocationSharing} • BLE: ${dev.allowBleDiscovery} • Sound: ${dev.allowSoundRequests}",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                        StatusPill(
                            text = if (dev.isSharingPaused) "Paused" else "Active",
                            tone = if (dev.isSharingPaused) PillTone.WARNING else PillTone.POSITIVE
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SecondaryButton(
                            text = if (dev.isSharingPaused) "Resume" else "Pause",
                            onClick = { vm.updateDevicePermissions(dev.copy(isSharingPaused = !dev.isSharingPaused)) },
                            modifier = Modifier.weight(1f)
                        )
                        SecondaryButton(
                            text = "Revoke Access",
                            tint = palette.negative,
                            onClick = { vm.revokeAndRemoveDevice(dev.deviceId) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun PermissionsScreen(
    vm: FindlyViewModel,
    onBack: () -> Unit
) {
    val palette = LocalFindlyPalette.current
    val inspector = vm.engine.compatibilityInspector

    val runtimePermissions = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(Manifest.permission.BLUETOOTH_SCAN)
            add(Manifest.permission.BLUETOOTH_ADVERTISE)
            add(Manifest.permission.BLUETOOTH_CONNECT)
            add(Manifest.permission.UWB_RANGING)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.NEARBY_WIFI_DEVICES)
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
        add(Manifest.permission.ACCESS_FINE_LOCATION)
        add(Manifest.permission.CAMERA)
    }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        vm.refreshCapabilities()
        vm.showBanner("Permissions updated")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        FindlyPageHeader(
            overline = "Android OS Integration",
            title = "Permissions",
            actions = {
                CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
            }
        )

        val context = androidx.compose.ui.platform.LocalContext.current
        val nm = context.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        val dndGranted = nm.isNotificationPolicyAccessGranted

        CleanCard {
            OverlineLabel("Runtime Permission Status")
            PermissionStatusRow("Bluetooth Scan & Connect", inspector.hasBtPermissions())
            PermissionStatusRow("Fine Location (GPS / Wi-Fi RTT)", inspector.hasFineLocation())
            PermissionStatusRow("Nearby Wi-Fi Devices", inspector.hasNearbyWifiOrLocationPerm())
            PermissionStatusRow("Do Not Disturb Access (Opt-In)", dndGranted)
            Spacer(Modifier.height(4.dp))
            PrimaryButton(
                text = "Request All Discovery Permissions",
                icon = Icons.Rounded.Shield,
                onClick = { launcher.launch(runtimePermissions.toTypedArray()) }
            )
            if (!dndGranted) {
                SecondaryButton(
                    text = "Grant Do Not Disturb Access",
                    onClick = {
                        context.startActivity(
                            android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                        )
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        CleanCard(subtle = true) {
            OverlineLabel("Background Limits Notice")
            Text(
                text = "Android restricts continuous background Bluetooth scanning and Wi-Fi scans when the screen is off. Findly uses WorkManager for periodic location sync and an explicit foreground service notification when Device Sharing is turned on.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun PermissionStatusRow(name: String, granted: Boolean) {
    val palette = LocalFindlyPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(name, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
        StatusPill(
            text = if (granted) "Granted" else "Required",
            tone = if (granted) PillTone.POSITIVE else PillTone.WARNING
        )
    }
}
