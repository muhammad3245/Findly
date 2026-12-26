package com.findly.app.features.discovery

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
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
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
import com.findly.app.designsystem.SecondaryButton
import com.findly.app.designsystem.StatusPill
import com.findly.app.features.dashboard.formatTimestamp
import com.findly.app.services.CapabilityStatus
import com.findly.app.services.DetectionStatus
import com.findly.app.services.DiagnosticsExportHelper
import com.findly.app.services.DiscoveryTechnology

@Composable
fun MultiTechPanelScreen(
    vm: FindlyViewModel,
    onBack: () -> Unit
) {
    val palette = LocalFindlyPalette.current
    val context = LocalContext.current
    val assessment by vm.engine.assessment.collectAsStateWithLifecycle()
    val capabilities by vm.capabilities.collectAsStateWithLifecycle()
    val history by vm.discoveryHistory.collectAsStateWithLifecycle()
    val timeline by vm.timelineEvents.collectAsStateWithLifecycle()
    var exportedPreview by remember { mutableStateOf<Pair<String, String>?>(null) }

    if (exportedPreview != null) {
        val (title, content) = exportedPreview!!
        AlertDialog(
            onDismissRequest = { exportedPreview = null },
            title = { Text(title) },
            text = {
                Text(
                    text = content.take(900),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FindlyMonoFontFamily)
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    DiagnosticsExportHelper.shareText(context, title, content)
                    exportedPreview = null
                }) { Text("Share") }
            },
            dismissButton = {
                TextButton(onClick = { exportedPreview = null }) { Text("Close") }
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        FindlyPageHeader(
            overline = "DeviceDiscoveryEngine",
            title = "Multi-Tech Panel",
            actions = {
                HelpBadge(
                    title = "Multi-Technology Discovery",
                    explanation = "Findly does not rely on just Bluetooth. It checks 10 different radios and services—from Ultra-Wideband and Wi-Fi RTT down to local Wi-Fi and GPS—and automatically picks the most accurate one available. Tap (?) on any card below to learn what it does."
                )
                CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
            }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SecondaryButton(
                text = "Export JSON",
                icon = Icons.Rounded.Share,
                onClick = {
                    exportedPreview = "Findly Diagnostics (JSON)" to
                        DiagnosticsExportHelper.buildJson(capabilities, history, timeline)
                },
                modifier = Modifier.weight(1f)
            )
            SecondaryButton(
                text = "Export CSV",
                icon = Icons.Rounded.Share,
                onClick = {
                    exportedPreview = "Findly Events (CSV)" to
                        DiagnosticsExportHelper.buildCsv(history)
                },
                modifier = Modifier.weight(1f)
            )
        }

        CleanCard(subtle = true) {
            OverlineLabel("Unified Assessment")
            Text(
                text = assessment.feedbackBanner,
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary
            )
            Text(
                text = "Primary Source: ${assessment.primaryTechnology?.displayName ?: "None active"}",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
        }

        DiscoveryTechnology.entries.sortedBy { it.priority }.forEach { tech ->
            val res = assessment.results[tech]
            CleanCard(padding = 14.dp) {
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
                            text = tech.displayName,
                            style = MaterialTheme.typography.titleMedium,
                            color = palette.textPrimary
                        )
                        HelpBadge(
                            title = tech.displayName,
                            explanation = techHelpText(tech)
                        )
                    }
                    StatusPill(
                        text = res?.detectionStatus?.label ?: "Unavailable",
                        tone = when (res?.detectionStatus) {
                            DetectionStatus.CONNECTED, DetectionStatus.DETECTED -> PillTone.POSITIVE
                            DetectionStatus.SEARCHING -> PillTone.ACCENT
                            DetectionStatus.ERROR -> PillTone.NEGATIVE
                            else -> PillTone.NEUTRAL
                        }
                    )
                }
                if (res != null) {
                    Text(
                        text = res.connectionStatus,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "HW: ${res.hardwareAvailability.label} • Perm: ${if (res.permissionAvailability) "OK" else "Missing"}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FindlyMonoFontFamily),
                            color = if (res.hardwareAvailability == CapabilityStatus.SUPPORTED) palette.textMuted else palette.warning
                        )
                    }
                    if (res.signalStrengthDbm != null || res.distanceMeters != null) {
                        Text(
                            text = buildString {
                                res.signalStrengthDbm?.let { append("RSSI: $it dBm  ") }
                                res.distanceMeters?.let { append("Dist: ~${String.format("%.2f", it)}m  ") }
                                res.accuracyMeters?.let { append("Acc: ±${String.format("%.1f", it)}m") }
                            },
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FindlyMonoFontFamily),
                            color = palette.accent
                        )
                    }
                    if (res.errorMessage != null) {
                        Text(
                            text = "Error: ${res.errorMessage}",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.negative
                        )
                    }
                    Text(
                        text = "Updated: ${formatTimestamp(res.timestampMs)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textMuted
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

private fun techHelpText(tech: DiscoveryTechnology): String = when (tech) {
    DiscoveryTechnology.UWB -> "Ultra-Wideband measures distance and direction within centimeters, like Apple AirTag Precision Finding. Both phones must have UWB hardware."
    DiscoveryTechnology.WIFI_RTT -> "Wi-Fi Round Trip Time measures indoor distance using compatible 802.11mc routers."
    DiscoveryTechnology.BLE -> "Bluetooth Low Energy detects nearby devices up to ~30m indoors and estimates whether you're getting closer or farther away."
    DiscoveryTechnology.NEARBY_CONNECTIONS -> "Google Nearby Connections combines BLE and Wi-Fi Direct to exchange telemetry and sound requests."
    DiscoveryTechnology.WIFI_LOCAL -> "Discovers your paired phone on the same home Wi-Fi router using mDNS/NSD and sends encrypted commands."
    DiscoveryTechnology.WIFI_DIRECT -> "Connects two phones directly over Wi-Fi without needing a router."
    DiscoveryTechnology.WIFI_AWARE -> "Neighbor Awareness Networking allows supported phones to discover each other over Wi-Fi without a router."
    DiscoveryTechnology.BLUETOOTH_CLASSIC -> "Checks whether the paired phone is already bonded or connected via Classic Bluetooth audio/profiles."
    DiscoveryTechnology.GPS_GNSS -> "Satellite and fused location for outdoor tracking and last-known map coordinates. Accuracy drops indoors."
    DiscoveryTechnology.CELLULAR -> "Monitors mobile data and internet reachability for remote synchronization."
}
