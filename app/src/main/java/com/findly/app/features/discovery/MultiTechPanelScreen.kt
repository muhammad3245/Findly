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
import androidx.compose.material3.MaterialTheme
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
import com.findly.app.designsystem.FindlyMonoFontFamily
import com.findly.app.designsystem.FindlyPageHeader
import com.findly.app.designsystem.LocalFindlyPalette
import com.findly.app.designsystem.OverlineLabel
import com.findly.app.designsystem.PillTone
import com.findly.app.designsystem.StatusPill
import com.findly.app.features.dashboard.formatTimestamp
import com.findly.app.services.CapabilityStatus
import com.findly.app.services.DetectionStatus
import com.findly.app.services.DiscoveryTechnology

@Composable
fun MultiTechPanelScreen(
    vm: FindlyViewModel,
    onBack: () -> Unit
) {
    val palette = LocalFindlyPalette.current
    val assessment by vm.engine.assessment.collectAsStateWithLifecycle()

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
                CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
            }
        )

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
                    Text(
                        text = tech.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary
                    )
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
