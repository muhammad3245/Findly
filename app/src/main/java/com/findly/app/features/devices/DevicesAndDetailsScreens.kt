package com.findly.app.features.devices

import androidx.compose.foundation.background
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
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.findly.app.FindlyViewModel
import com.findly.app.data.ConnectionState
import com.findly.app.data.DeviceRole
import com.findly.app.designsystem.CircleIconButton
import com.findly.app.designsystem.CleanCard
import com.findly.app.designsystem.FindlyPageHeader
import com.findly.app.designsystem.LocalFindlyPalette
import com.findly.app.designsystem.OverlineLabel
import com.findly.app.designsystem.PillTone
import com.findly.app.designsystem.PrimaryButton
import com.findly.app.designsystem.SecondaryButton
import com.findly.app.designsystem.StatusPill
import com.findly.app.features.dashboard.formatTimestamp

@Composable
fun DeviceSelectionScreen(
    vm: FindlyViewModel,
    onOpenPairing: () -> Unit,
    onOpenDeviceDetails: (String) -> Unit
) {
    val palette = LocalFindlyPalette.current
    val devices by vm.pairedDevices.collectAsStateWithLifecycle()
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
            overline = "Paired Ecosystem",
            title = "Devices",
            actions = {
                CircleIconButton(Icons.Rounded.Add, "Pair Device", onOpenPairing)
            }
        )

        CleanCard {
            OverlineLabel("This Phone's Role")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DeviceRole.entries.forEach { role ->
                    val selected = settings.deviceRole == role
                    SecondaryButton(
                        text = role.label,
                        onClick = { vm.setRole(role) },
                        tint = if (selected) palette.accent else palette.textSecondary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        if (devices.isEmpty()) {
            CleanCard {
                Text("No paired devices yet.", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                Text(
                    "Tap + to generate or scan a Findly pairing QR code.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
                PrimaryButton("Pair New Device", icon = Icons.Rounded.Add, onClick = onOpenPairing)
            }
        } else {
            devices.forEach { dev ->
                val isSelected = dev.deviceId == settings.selectedDeviceId
                CleanCard(onClick = {
                    vm.selectDevice(dev.deviceId)
                    onOpenDeviceDetails(dev.deviceId)
                }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(dev.displayName, style = MaterialTheme.typography.titleLarge, color = palette.textPrimary)
                                if (isSelected) StatusPill("Active", tone = PillTone.ACCENT)
                            }
                            Text(dev.modelName, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                            Text(
                                "Last seen: ${formatTimestamp(dev.lastSeenMs)} • Battery: ${dev.lastBatteryPercent?.let { "$it%" } ?: "--%"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textMuted
                            )
                        }
                        StatusPill(
                            text = dev.lastConnectionState.name,
                            tone = if (dev.lastConnectionState == ConnectionState.ONLINE) PillTone.POSITIVE else PillTone.NEUTRAL
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun DeviceDetailsScreen(
    deviceId: String,
    vm: FindlyViewModel,
    onBack: () -> Unit,
    onFindNearby: () -> Unit,
    onViewLocation: () -> Unit,
    onOpenHistory: () -> Unit
) {
    val palette = LocalFindlyPalette.current
    val devices by vm.pairedDevices.collectAsStateWithLifecycle()
    val device = devices.firstOrNull { it.deviceId == deviceId }
    var showRemoveDialog by remember { mutableStateOf(false) }

    if (device == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(palette.bg)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            FindlyPageHeader("Device", "Not Found", actions = {
                CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
            })
            CleanCard {
                Text("This device has been removed or revoked.", color = palette.textSecondary)
            }
        }
        return
    }

    if (showRemoveDialog) {
        AlertDialog(
            onDismissRequest = { showRemoveDialog = false },
            title = { Text("Revoke & Remove ${device.displayName}?") },
            text = { Text("This deletes the shared cryptographic secret and all local discovery/location records for this device.") },
            confirmButton = {
                TextButton(onClick = {
                    showRemoveDialog = false
                    vm.revokeAndRemoveDevice(device.deviceId)
                    onBack()
                }) { Text("Revoke & Remove", color = palette.negative) }
            },
            dismissButton = {
                TextButton(onClick = { showRemoveDialog = false }) { Text("Cancel") }
            }
        )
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
            overline = device.modelName,
            title = device.displayName,
            actions = {
                CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
            }
        )

        // Hero Device Illustration Card
        CleanCard {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(88.dp)
                        .clip(CircleShape)
                        .background(palette.accentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhoneAndroid,
                        contentDescription = null,
                        tint = palette.accent,
                        modifier = Modifier.size(44.dp)
                    )
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(
                    text = if (device.isSharingPaused) "Sharing Paused" else device.lastConnectionState.name,
                    tone = if (device.lastConnectionState == ConnectionState.ONLINE) PillTone.POSITIVE else PillTone.NEUTRAL
                )
                Text(
                    text = "Battery: ${device.lastBatteryPercent?.let { "$it%" } ?: "--%"}",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.textPrimary
                )
            }
            Text(
                text = "Last seen: ${formatTimestamp(device.lastSeenMs)} • Last sync: ${formatTimestamp(device.lastSyncMs)}",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
            Text(
                text = "Bluetooth: ${device.lastBluetoothAvailable ?: "Unknown"} • Wi-Fi: ${device.lastWifiAvailable ?: "Unknown"}",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
        }

        // Three Primary Actions
        PrimaryButton(
            text = "Find Nearby",
            icon = Icons.Rounded.Radar,
            onClick = {
                vm.selectDevice(device.deviceId)
                onFindNearby()
            }
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SecondaryButton(
                text = "Play Sound",
                icon = Icons.Rounded.VolumeUp,
                onClick = { vm.triggerPlaySound(device) },
                modifier = Modifier.weight(1f)
            )
            SecondaryButton(
                text = "View Location",
                icon = Icons.Rounded.LocationOn,
                onClick = {
                    vm.selectDevice(device.deviceId)
                    onViewLocation()
                },
                modifier = Modifier.weight(1f)
            )
        }

        // Sharing Permissions
        CleanCard {
            OverlineLabel("Sharing & Access Controls")
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Pause Sharing", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                Switch(
                    checked = device.isSharingPaused,
                    onCheckedChange = { vm.updateDevicePermissions(device.copy(isSharingPaused = it)) }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Allow Location Sharing", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                Switch(
                    checked = device.allowLocationSharing,
                    onCheckedChange = { vm.updateDevicePermissions(device.copy(allowLocationSharing = it)) }
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Allow Sound Requests", style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                Switch(
                    checked = device.allowSoundRequests,
                    onCheckedChange = { vm.updateDevicePermissions(device.copy(allowSoundRequests = it)) }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SecondaryButton(
                text = "Discovery History",
                onClick = onOpenHistory,
                modifier = Modifier.weight(1f)
            )
            SecondaryButton(
                text = "Remove Device",
                icon = Icons.Rounded.DeleteOutline,
                tint = palette.negative,
                onClick = { showRemoveDialog = true },
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(16.dp))
    }
}
