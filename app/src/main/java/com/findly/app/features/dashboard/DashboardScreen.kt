package com.findly.app.features.dashboard

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NetworkPing
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.findly.app.FindlyViewModel
import com.findly.app.data.ConnectionState
import com.findly.app.data.PairedDeviceEntity
import com.findly.app.designsystem.CircleIconButton
import com.findly.app.designsystem.CleanCard
import com.findly.app.designsystem.FindlyPageHeader
import com.findly.app.designsystem.HelpBadge
import com.findly.app.designsystem.LocalFindlyPalette
import com.findly.app.designsystem.OverlineLabel
import com.findly.app.designsystem.PillTone
import com.findly.app.designsystem.PrimaryButton
import com.findly.app.designsystem.SecondaryButton
import com.findly.app.designsystem.StatusPill
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    vm: FindlyViewModel,
    onOpenFindNearby: () -> Unit,
    onOpenLocationMap: () -> Unit,
    onOpenPairing: () -> Unit,
    onOpenDeviceDetails: (String) -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenRoomCalibration: () -> Unit = {},
    onOpenCloudRelay: () -> Unit = {}
) {
    val palette = LocalFindlyPalette.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val devices by vm.pairedDevices.collectAsStateWithLifecycle()
    val selected by vm.selectedDevice.collectAsStateWithLifecycle()
    val assessment by vm.engine.assessment.collectAsStateWithLifecycle()
    val connectivity by vm.engine.locationSyncManager.connectivity.collectAsStateWithLifecycle()
    val isRinging by vm.engine.acousticFinder.isRinging.collectAsStateWithLifecycle()
    val requester by vm.engine.acousticFinder.activeRequester.collectAsStateWithLifecycle()
    val unpairedIds by vm.engine.unpairedRemoteIds.collectAsStateWithLifecycle()
    val lastLatency by vm.engine.lastPingLatencyMs.collectAsStateWithLifecycle()
    val inspector = vm.engine.compatibilityInspector
    val needsPermissions = !inspector.hasBtPermissions() || !inspector.hasFineLocation()

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        vm.refreshCapabilities()
        vm.engine.startPassiveEcosystem()
        vm.showBanner("Permissions updated — radios active")
    }
    val allPermissions = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            add(Manifest.permission.BLUETOOTH_SCAN)
            add(Manifest.permission.BLUETOOTH_ADVERTISE)
            add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            add(Manifest.permission.NEARBY_WIFI_DEVICES)
            add(Manifest.permission.POST_NOTIFICATIONS)
        }
        add(Manifest.permission.ACCESS_FINE_LOCATION)
        add(Manifest.permission.CAMERA)
    }.toTypedArray()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        FindlyPageHeader(
            overline = "Findly Ecosystem • ${settings.deviceRole.label}",
            title = "Findly",
            actions = {
                HelpBadge(
                    title = "How Findly Works (2-Phone Setup)",
                    explanation = "1. Put Findly on both phones.\n2. Set your phone as 'Finder' and your brother's phone as 'Device' (or 'Finder & Device').\n3. On your brother's phone, tap + -> 'My Code' and keep it open on the same Wi-Fi.\n4. On your phone, tap + -> 'Connect to Phone' and enter his 6-character code. Both phones pair automatically!\n5. Keep both on the same Wi-Fi or Bluetooth range and status will switch from OFFLINE to ONLINE automatically."
                )
                CircleIconButton(Icons.Rounded.Notifications, "Notifications", onOpenNotifications)
                CircleIconButton(Icons.Rounded.Settings, "Settings", onOpenSettings)
                CircleIconButton(Icons.Rounded.Add, "Pair Device", onOpenPairing)
            }
        )

        if (needsPermissions) {
            CleanCard(subtle = true) {
                OverlineLabel("Action Needed")
                Text(
                    text = "Allow Bluetooth, Wi-Fi & Location",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
                Text(
                    text = "Android requires these permissions before Findly can discover or connect to your brother's phone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
                PrimaryButton(
                    text = "Allow Finding Permissions",
                    onClick = { permLauncher.launch(allPermissions) }
                )
            }
        }

        // Active acoustic alert banner on Device
        if (isRinging) {
            CleanCard(subtle = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        StatusPill("Sound Alert Active", tone = PillTone.WARNING)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${requester ?: "Paired Finder"} is ringing this device.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textPrimary
                        )
                    }
                    SecondaryButton(
                        text = "Stop Sound",
                        tint = palette.negative,
                        onClick = { vm.engine.acousticFinder.stopSound() }
                    )
                }
            }
        }

        // Device Sharing (Advertiser) quick toggle card — only shown when this phone is Device or Both
        if (settings.deviceRole != com.findly.app.data.DeviceRole.FINDER) {
            CleanCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OverlineLabel("This Device (${settings.localDeviceName})")
                            HelpBadge(
                                title = "Device Sharing Mode",
                                explanation = "Turn this ON on the phone you want to be able to find later. It broadcasts a secure Bluetooth LE beacon and local Wi-Fi service with a visible notification—never hidden."
                            )
                        }
                        Text(
                            text = if (settings.isDeviceSharingEnabled) "Sharing Availability Active" else "Sharing Paused",
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary
                        )
                        Text(
                            text = "Network: ${connectivity.transportLabel} • Interval: ${settings.locationIntervalMinutes}m",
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
        }

        // Primary Paired Device Card
        val currentDevice = selected
        if (currentDevice != null) {
            if (currentDevice.deviceId in unpairedIds) {
                CleanCard(subtle = true) {
                    OverlineLabel("2-Way Pairing Incomplete")
                    Text(
                        text = "${currentDevice.displayName} is on your Wi-Fi, but hasn't paired back with this phone yet!",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.warning
                    )
                    Text(
                        text = "Tap below to remove this old 1-way entry, then tap + -> 'Connect to Phone' and enter ${currentDevice.displayName}'s 6-character code.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    SecondaryButton(
                        text = "Remove & Re-Pair Now",
                        onClick = {
                            vm.revokeAndRemoveDevice(currentDevice.deviceId)
                            onOpenPairing()
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            PairedDeviceOverviewCard(
                device = currentDevice,
                latencyMs = lastLatency,
                onFindNearby = onOpenFindNearby,
                onPlaySound = { vm.triggerPlaySound(currentDevice) },
                onFlashOnly = { vm.triggerFlashOnly(currentDevice) },
                onVibrateOnly = { vm.triggerVibrateOnly(currentDevice) },
                onPingNow = { vm.pingNow(currentDevice) },
                onLastLocation = onOpenLocationMap,
                onOpenDetails = { onOpenDeviceDetails(currentDevice.deviceId) }
            )
        } else {
            CleanCard {
                OverlineLabel("No Paired Devices")
                Text(
                    text = "Pair your other Android phone",
                    style = MaterialTheme.typography.titleLarge,
                    color = palette.textPrimary
                )
                Text(
                    text = "Install Findly on both phones and scan the cryptographic QR code to enable multi-technology finding.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary
                )
                PrimaryButton(
                    text = "Pair New Device",
                    icon = Icons.Rounded.Add,
                    onClick = onOpenPairing
                )
            }
        }

        // Smart Recommendation
        assessment.recommendation?.let { rec ->
            CleanCard(subtle = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        OverlineLabel("Smart Recommendation")
                        Text(rec.title, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                        Text(rec.reason, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                    SecondaryButton(
                        text = rec.actionLabel,
                        onClick = {
                            when (rec.actionKey) {
                                "find_nearby" -> onOpenFindNearby()
                                "last_location" -> onOpenLocationMap()
                                "permissions" -> onOpenPermissions()
                                "play_sound" -> vm.triggerPlaySound()
                                else -> onOpenDiagnostics()
                            }
                        }
                    )
                }
            }
        }

        // Other Paired Devices
        if (devices.size > 1) {
            OverlineLabel("All Paired Devices (${devices.size})")
            devices.forEach { dev ->
                CleanCard(
                    padding = 14.dp,
                    onClick = {
                        vm.selectDevice(dev.deviceId)
                        onOpenDeviceDetails(dev.deviceId)
                    }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(dev.displayName, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                            Text(dev.modelName, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                        }
                        StatusPill(
                            text = dev.lastConnectionState.name,
                            tone = if (dev.lastConnectionState == ConnectionState.ONLINE) PillTone.POSITIVE else PillTone.NEUTRAL
                        )
                        Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = palette.textMuted)
                    }
                }
            }
        }

        // Quick Tools Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SecondaryButton(
                text = "Diagnostics",
                icon = Icons.Rounded.Radar,
                onClick = onOpenDiagnostics,
                modifier = Modifier.weight(1f)
            )
            SecondaryButton(
                text = "Privacy",
                icon = Icons.Rounded.Shield,
                onClick = onOpenPrivacy,
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SecondaryButton(
                text = "Room Map",
                onClick = onOpenRoomCalibration,
                modifier = Modifier.weight(1f)
            )
            SecondaryButton(
                text = "Cloud Relay",
                onClick = onOpenCloudRelay,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun PairedDeviceOverviewCard(
    device: PairedDeviceEntity,
    latencyMs: Long?,
    onFindNearby: () -> Unit,
    onPlaySound: () -> Unit,
    onFlashOnly: () -> Unit,
    onVibrateOnly: () -> Unit,
    onPingNow: () -> Unit,
    onLastLocation: () -> Unit,
    onOpenDetails: () -> Unit
) {
    val palette = LocalFindlyPalette.current
    val statusTone = when {
        device.isSharingPaused -> PillTone.WARNING
        device.lastConnectionState == ConnectionState.ONLINE -> PillTone.POSITIVE
        device.lastConnectionState == ConnectionState.CACHED -> PillTone.ACCENT
        else -> PillTone.NEUTRAL
    }
    val statusText = if (device.isSharingPaused) "SHARING PAUSED" else device.lastConnectionState.name

    CleanCard(onClick = onOpenDetails) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(palette.accentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.PhoneAndroid, contentDescription = null, tint = palette.accent)
                }
                Column {
                    Text(device.displayName, style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                    Text(device.modelName, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                }
            }
            StatusPill(statusText, tone = statusTone)
        }

        // Telemetry row (tappable chips with (?) explanations)
        var chipHelp by androidx.compose.runtime.remember { mutableStateOf<Pair<String, String>?>(null) }
        if (chipHelp != null) {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { chipHelp = null },
                title = { Text(chipHelp!!.first) },
                text = { Text(chipHelp!!.second) },
                confirmButton = {
                    androidx.compose.material3.TextButton(onClick = { chipHelp = null }) { Text("Got it") }
                }
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MiniTelemetryChip(
                icon = Icons.Rounded.BatteryChargingFull,
                label = device.lastBatteryPercent?.let { "$it%" } ?: "--%",
                onClick = {
                    chipHelp = "Remote Battery" to "Shows the last battery percentage reported by ${device.displayName}. Shows '--%' until the two phones sync over Wi-Fi or Nearby."
                },
                modifier = Modifier.weight(1f)
            )
            MiniTelemetryChip(
                icon = Icons.Rounded.Bluetooth,
                label = when (device.lastBluetoothAvailable) {
                    true -> "BT On"
                    false -> "BT Off"
                    null -> "BT ?"
                },
                onClick = {
                    chipHelp = "Remote Bluetooth" to "Shows whether Bluetooth is turned on on ${device.displayName} so BLE proximity radar can detect it."
                },
                modifier = Modifier.weight(1f)
            )
            MiniTelemetryChip(
                icon = Icons.Rounded.Wifi,
                label = when (device.lastWifiAvailable) {
                    true -> "Wi-Fi"
                    false -> "No Wi-Fi"
                    null -> "Wi-Fi ?"
                },
                onClick = {
                    chipHelp = "Remote Wi-Fi" to "Shows whether ${device.displayName} is connected to Wi-Fi. When both phones are on the same Wi-Fi, Findly connects automatically."
                },
                modifier = Modifier.weight(1f)
            )
            MiniTelemetryChip(
                icon = Icons.Rounded.Public,
                label = when (device.lastInternetAvailable) {
                    true -> "Online"
                    false -> "Offline"
                    null -> "Net ?"
                },
                onClick = {
                    chipHelp = "Remote Internet" to "Shows whether ${device.displayName} had internet access at its last sync."
                },
                modifier = Modifier.weight(1f)
            )
        }

        Text(
            text = "Last detected: ${formatTimestamp(device.lastSeenMs)} • Last sync: ${formatTimestamp(device.lastSyncMs)}" +
                (latencyMs?.let { " • Ping: ${it}ms" } ?: ""),
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary
        )
        Text(
            text = if (device.lastKnownLat != null && device.lastKnownLng != null) {
                "Last-known: ${String.format("%.4f, %.4f", device.lastKnownLat, device.lastKnownLng)} (±${device.lastKnownAccuracyMeters?.toInt() ?: 0}m)"
            } else {
                "Last-known location: Not yet synchronized"
            },
            style = MaterialTheme.typography.bodySmall,
            color = palette.textMuted
        )

        Spacer(Modifier.height(4.dp))
        PrimaryButton(
            text = "Find Nearby",
            icon = Icons.Rounded.Radar,
            onClick = onFindNearby
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SecondaryButton(
                text = "Ring",
                icon = Icons.Rounded.VolumeUp,
                onClick = onPlaySound,
                modifier = Modifier.weight(1f)
            )
            SecondaryButton(
                text = "Flash",
                icon = Icons.Rounded.FlashlightOn,
                onClick = onFlashOnly,
                modifier = Modifier.weight(1f)
            )
            SecondaryButton(
                text = "Buzz",
                icon = Icons.Rounded.Vibration,
                onClick = onVibrateOnly,
                modifier = Modifier.weight(1f)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SecondaryButton(
                text = "Ping Now",
                icon = Icons.Rounded.NetworkPing,
                onClick = onPingNow,
                modifier = Modifier.weight(1f)
            )
            SecondaryButton(
                text = "Location Map",
                icon = Icons.Rounded.LocationOn,
                onClick = onLastLocation,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun MiniTelemetryChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = LocalFindlyPalette.current
    Row(
        modifier = modifier
            .clip(CircleShape)
            .background(palette.bgSubtle)
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(13.dp))
        Spacer(Modifier.size(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = palette.textPrimary,
            maxLines = 1,
            softWrap = false
        )
    }
}

fun formatTimestamp(ms: Long?): String {
    if (ms == null) return "Never"
    val fmt = SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault())
    return fmt.format(Date(ms))
}
