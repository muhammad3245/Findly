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
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.findly.app.FindlyViewModel
import com.findly.app.designsystem.CircleIconButton
import com.findly.app.designsystem.CleanCard
import com.findly.app.designsystem.FindlyMonoFontFamily
import com.findly.app.designsystem.FindlyPageHeader
import com.findly.app.designsystem.LocalFindlyPalette
import com.findly.app.designsystem.PillTone
import com.findly.app.designsystem.StatusPill
import com.findly.app.features.dashboard.formatTimestamp

@Composable
fun DiscoveryHistoryScreen(
    vm: FindlyViewModel,
    onBack: () -> Unit
) {
    val palette = LocalFindlyPalette.current
    val events by vm.discoveryHistory.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        FindlyPageHeader(
            overline = "Recorded Detections",
            title = "Discovery History",
            actions = {
                CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
            }
        )

        if (events.isEmpty()) {
            CleanCard {
                Text("No discovery events recorded yet.", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                Text("Run Find Nearby on a paired device to log real detections.", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
            }
        } else {
            events.forEach { ev ->
                CleanCard(padding = 14.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(ev.technology, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                        StatusPill(ev.status, tone = PillTone.ACCENT)
                    }
                    if (ev.notes.isNotBlank()) {
                        Text(ev.notes, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                    Text(
                        text = buildString {
                            append(formatTimestamp(ev.timestampMs))
                            ev.signalStrengthDbm?.let { append(" • $it dBm") }
                            ev.distanceMeters?.let { append(" • ~${String.format("%.1f", it)}m") }
                        },
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FindlyMonoFontFamily),
                        color = palette.textMuted
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun ConnectionTimelineScreen(
    vm: FindlyViewModel,
    onBack: () -> Unit
) {
    val palette = LocalFindlyPalette.current
    val timeline by vm.timelineEvents.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        FindlyPageHeader(
            overline = "Chronological Log",
            title = "Connection Timeline",
            actions = {
                CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
            }
        )

        if (timeline.isEmpty()) {
            CleanCard {
                Text("No timeline events yet.", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                Text("Pairing, sync, sound alerts, and sharing pauses are recorded here.", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
            }
        } else {
            timeline.forEach { item ->
                CleanCard(padding = 14.dp) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(item.eventType, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                        StatusPill(
                            text = if (item.isRecorded) "Recorded" else "Inferred",
                            tone = if (item.isRecorded) PillTone.POSITIVE else PillTone.WARNING
                        )
                    }
                    Text(item.detail, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    Text(
                        text = formatTimestamp(item.timestampMs),
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FindlyMonoFontFamily),
                        color = palette.textMuted
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
