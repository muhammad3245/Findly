package com.findly.app.features.wifi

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
import androidx.compose.material.icons.rounded.AddLocationAlt
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.findly.app.FindlyViewModel
import com.findly.app.designsystem.CircleIconButton
import com.findly.app.designsystem.CleanCard
import com.findly.app.designsystem.FindlyMonoFontFamily
import com.findly.app.designsystem.FindlyPageHeader
import com.findly.app.designsystem.HelpBadge
import com.findly.app.designsystem.LocalFindlyPalette
import com.findly.app.designsystem.OverlineLabel
import com.findly.app.designsystem.PillTone
import com.findly.app.designsystem.PrimaryButton
import com.findly.app.designsystem.SecondaryButton
import com.findly.app.designsystem.StatusPill
import com.findly.app.features.dashboard.formatTimestamp
import kotlinx.coroutines.launch

@Composable
fun RoomCalibrationScreen(
    vm: FindlyViewModel,
    onBack: () -> Unit
) {
    val palette = LocalFindlyPalette.current
    val rooms by vm.roomFingerprints.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var roomName by remember { mutableStateOf("") }
    var estimatedRoom by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        FindlyPageHeader(
            overline = "Home Map",
            title = "Room Calibration",
            actions = {
                HelpBadge(
                    title = "How Room Calibration Works",
                    explanation = "Stand in each room of your home and tap 'Calibrate This Room'. Findly saves your current Wi-Fi router BSSID and signal strength (and Wi-Fi RTT if supported) so it can estimate which room a phone is in."
                )
                CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
            }
        )

        CleanCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OverlineLabel("Calibrate Current Room")
                HelpBadge(
                    title = "Quick Room Presets",
                    explanation = "Tap a preset chip or type any custom room name while standing inside that room."
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("Living Room", "Bedroom", "Kitchen", "Office").forEach { preset ->
                    SecondaryButton(
                        text = preset,
                        onClick = { roomName = preset },
                        tint = if (roomName == preset) palette.accent else palette.textSecondary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            OutlinedTextField(
                value = roomName,
                onValueChange = { roomName = it },
                label = { Text("Room Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            PrimaryButton(
                text = "Calibrate This Room",
                icon = Icons.Rounded.AddLocationAlt,
                enabled = roomName.isNotBlank(),
                onClick = {
                    scope.launch {
                        val res = vm.calibrateRoom(roomName)
                        if (res.isSuccess) {
                            vm.showBanner("Saved ${res.getOrThrow().roomName}")
                            roomName = ""
                        } else {
                            vm.showBanner(res.exceptionOrNull()?.message ?: "Calibration failed")
                        }
                    }
                }
            )
        }

        CleanCard(subtle = true) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    OverlineLabel("Current Room Estimate")
                    Text(
                        text = estimatedRoom ?: "Tap 'Check Room' to match live Wi-Fi",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary
                    )
                }
                SecondaryButton(
                    text = "Check Room",
                    onClick = {
                        scope.launch {
                            val match = vm.estimateCurrentRoom()
                            estimatedRoom = if (match != null) {
                                "${match.first.roomName} (Δ ${match.second} dBm)"
                            } else {
                                "No matching calibrated room"
                            }
                        }
                    }
                )
            }
        }

        OverlineLabel("Saved Rooms (${rooms.size})")
        if (rooms.isEmpty()) {
            CleanCard {
                Text("No rooms calibrated yet.", color = palette.textSecondary)
            }
        } else {
            rooms.forEach { r ->
                CleanCard(padding = 14.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(r.roomName, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                            Text(
                                text = "${r.wifiSsid} • ${r.avgRssiDbm} dBm • ${formatTimestamp(r.calibratedAtMs)}",
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FindlyMonoFontFamily),
                                color = palette.textSecondary
                            )
                        }
                        StatusPill("${r.avgRssiDbm} dBm", tone = PillTone.ACCENT)
                        IconButton(onClick = { vm.deleteRoom(r.id) }) {
                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = palette.negative)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
