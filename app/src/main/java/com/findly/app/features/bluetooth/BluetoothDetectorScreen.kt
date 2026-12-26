package com.findly.app.features.bluetooth

import androidx.compose.foundation.Canvas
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.findly.app.designsystem.PrimaryButton
import com.findly.app.designsystem.StatusPill
import com.findly.app.services.DetectionStatus

@Composable
fun BluetoothDetectorScreen(
    vm: FindlyViewModel,
    onBack: () -> Unit
) {
    val palette = LocalFindlyPalette.current
    val bleResult by vm.engine.bleManager.result.collectAsStateWithLifecycle()
    val rssiHistory by vm.engine.bleManager.rssiHistory.collectAsStateWithLifecycle()
    val isSearching by vm.engine.isSearching.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()

    val latest = rssiHistory.lastOrNull()
    val trend = vm.engine.bleManager.currentTrend()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        FindlyPageHeader(
            overline = "BLE Signal Analysis",
            title = "Bluetooth Detector",
            actions = {
                CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
            }
        )

        CleanCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                OverlineLabel("Live Signal Metrics")
                StatusPill(
                    text = bleResult.detectionStatus.label,
                    tone = if (bleResult.detectionStatus == DetectionStatus.CONNECTED || bleResult.detectionStatus == DetectionStatus.DETECTED) PillTone.POSITIVE else PillTone.NEUTRAL
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    OverlineLabel("Raw RSSI")
                    Text(
                        text = latest?.let { "${it.rawDbm} dBm" } ?: "-- dBm",
                        style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FindlyMonoFontFamily),
                        color = palette.textPrimary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    OverlineLabel("Filtered (EMA)")
                    Text(
                        text = latest?.let { "${it.filteredDbm.toInt()} dBm" } ?: "-- dBm",
                        style = MaterialTheme.typography.headlineMedium.copy(fontFamily = FindlyMonoFontFamily),
                        color = palette.accent
                    )
                }
            }
            Text(
                text = "Trend: ${trend.label} • Profile: ${settings.discoveryProfile.bleIntervalDescription}",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
            Text(
                text = "GATT / Link: ${bleResult.connectionStatus}",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted
            )
        }

        CleanCard {
            OverlineLabel("Raw vs Filtered RSSI History (${rssiHistory.size} samples)")
            val rawColor = palette.textMuted
            val filteredColor = palette.accent
            val gridColor = palette.border

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(170.dp)
            ) {
                // Horizontal reference lines (-40, -65, -90 dBm)
                listOf(0.15f, 0.5f, 0.85f).forEach { yFrac ->
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, size.height * yFrac),
                        end = Offset(size.width, size.height * yFrac),
                        strokeWidth = 1.5f
                    )
                }
                if (rssiHistory.size >= 2) {
                    val rawPath = Path()
                    val filtPath = Path()
                    val stepX = size.width / (rssiHistory.size - 1).coerceAtLeast(1)
                    fun mapY(dbm: Float): Float {
                        val norm = ((dbm - (-100f)) / 70f).coerceIn(0f, 1f)
                        return size.height * (1f - norm)
                    }
                    rssiHistory.forEachIndexed { idx, sample ->
                        val x = idx * stepX
                        val yRaw = mapY(sample.rawDbm.toFloat())
                        val yFilt = mapY(sample.filteredDbm)
                        if (idx == 0) {
                            rawPath.moveTo(x, yRaw)
                            filtPath.moveTo(x, yFilt)
                        } else {
                            rawPath.lineTo(x, yRaw)
                            filtPath.lineTo(x, yFilt)
                        }
                    }
                    drawPath(rawPath, color = rawColor, style = Stroke(width = 3f, cap = StrokeCap.Round))
                    drawPath(filtPath, color = filteredColor, style = Stroke(width = 6f, cap = StrokeCap.Round))
                }
            }
            Text(
                text = "Note: Single RSSI readings fluctuate indoors. Findly applies a 7-sample median filter + EMA before estimating proximity.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
        }

        PrimaryButton(
            text = if (isSearching) "Stop BLE Scan" else "Start BLE Scan",
            onClick = { if (isSearching) vm.stopFindNearby() else vm.startFindNearby() }
        )
        Spacer(Modifier.height(16.dp))
    }
}
