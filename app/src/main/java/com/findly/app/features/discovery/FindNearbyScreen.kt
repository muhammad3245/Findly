package com.findly.app.features.discovery

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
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
import com.findly.app.services.DetectionStatus
import com.findly.app.services.DiscoveryTechnology
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun FindNearbyScreen(
    vm: FindlyViewModel,
    onBack: () -> Unit,
    onOpenBleDetector: () -> Unit,
    onOpenMultiTech: () -> Unit
) {
    val palette = LocalFindlyPalette.current
    val selectedDevice by vm.selectedDevice.collectAsStateWithLifecycle()
    val isSearching by vm.engine.isSearching.collectAsStateWithLifecycle()
    val homeMode by vm.engine.homeSearchMode.collectAsStateWithLifecycle()
    val assessment by vm.engine.assessment.collectAsStateWithLifecycle()
    val azimuth by vm.engine.sensorGuidance.azimuthDegrees.collectAsStateWithLifecycle()
    val lastSummary by vm.engine.lastSummary.collectAsStateWithLifecycle()
    val breadcrumb by vm.engine.breadcrumbTracker.summary.collectAsStateWithLifecycle()

    var showTechPanel by remember { mutableStateOf(false) }
    var showSummaryDialog by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            // Keep clean state if user navigates away while not actively scanning
        }
    }

    if (showSummaryDialog && lastSummary != null) {
        val sum = lastSummary!!
        AlertDialog(
            onDismissRequest = { showSummaryDialog = false },
            title = { Text("Search Session Summary") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Duration: ${sum.durationSeconds}s")
                    Text("Technologies detected: ${if (sum.technologiesUsed.isEmpty()) "None" else sum.technologiesUsed.joinToString { it.displayName }}")
                    Text("Final trend: ${sum.finalTrend.label}")
                    Text("Proximity improved: ${if (sum.proximityImproved) "Yes" else "No"}")
                    Text("Device reached: ${if (sum.deviceReached) "Yes" else "No"}")
                }
            },
            confirmButton = {
                TextButton(onClick = { showSummaryDialog = false }) { Text("Done") }
            }
        )
    }

    val infiniteTransition = rememberInfiniteTransition(label = "radar")
    val pulse by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = if (assessment.isDeviceReachable) 1200 else 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse"
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        FindlyPageHeader(
            overline = selectedDevice?.displayName ?: "No Device Selected",
            title = "Find Nearby",
            actions = {
                HelpBadge(
                    title = "Precision Radar",
                    explanation = "The radar ring expands as your signal gets stronger. On UWB-capable phones, an arrow points toward the other device. On BLE-only phones, walk slowly and watch the trend ('You're getting closer')."
                )
                CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
            }
        )

        // Precision Radar Card
        CleanCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(
                    text = assessment.proximityLabel,
                    tone = when {
                        assessment.isDeviceReachable -> PillTone.POSITIVE
                        isSearching -> PillTone.ACCENT
                        else -> PillTone.NEUTRAL
                    }
                )
                Text(
                    text = assessment.primaryTechnology?.displayName ?: "Multi-Tech Ready",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.textSecondary
                )
            }

            // Animated Circular Radar driven by real measurements
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(230.dp),
                contentAlignment = Alignment.Center
            ) {
                val accentColor = if (assessment.isDeviceReachable) palette.positive else palette.accent
                val ringColor = palette.border
                val distMeters = assessment.estimatedDistanceMeters
                val proximityNorm = distMeters?.let { (1f - (it / 20f)).coerceIn(0.15f, 0.95f) } ?: 0.2f

                Canvas(modifier = Modifier.size(210.dp)) {
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val maxR = size.minDimension / 2f
                    // Static concentric guide rings
                    listOf(0.33f, 0.66f, 1.0f).forEach { frac ->
                        drawCircle(
                            color = ringColor,
                            radius = maxR * frac,
                            center = center,
                            style = Stroke(width = 2f)
                        )
                    }
                    // Active radar pulse when searching
                    if (isSearching) {
                        drawCircle(
                            color = accentColor.copy(alpha = (1f - pulse) * 0.45f),
                            radius = maxR * pulse,
                            center = center,
                            style = Stroke(width = 5f)
                        )
                    }
                    // Proximity fill ring proportional to real signal / distance
                    drawCircle(
                        color = accentColor.copy(alpha = 0.16f),
                        radius = maxR * proximityNorm,
                        center = center
                    )
                    // Directional indicator ONLY when UWB provides actual directional azimuth
                    val targetAzimuth = assessment.directionAzimuthDegrees
                    if (assessment.isDirectionalSupported && targetAzimuth != null) {
                        val relRad = Math.toRadians((targetAzimuth - azimuth - 90f).toDouble())
                        val end = Offset(
                            center.x + (maxR * 0.85f * cos(relRad)).toFloat(),
                            center.y + (maxR * 0.85f * sin(relRad)).toFloat()
                        )
                        drawLine(
                            color = accentColor,
                            start = center,
                            end = end,
                            strokeWidth = 8f,
                            cap = StrokeCap.Round
                        )
                    }
                    // Central beacon
                    drawCircle(
                        color = accentColor,
                        radius = 16f,
                        center = center
                    )
                }

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Spacer(Modifier.height(145.dp))
                    Text(
                        text = distMeters?.let { "~${String.format("%.1f", it)} m" } ?: if (isSearching) "Scanning..." else "Idle",
                        style = MaterialTheme.typography.titleLarge.copy(fontFamily = FindlyMonoFontFamily),
                        color = palette.textPrimary
                    )
                }
            }

            Text(
                text = assessment.feedbackBanner,
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary
            )
            val filteredDbm = assessment.results[DiscoveryTechnology.BLE]?.filteredSignalDbm
            val heatLabel = when {
                filteredDbm == null -> if (isSearching) "Listening for Bluetooth signal..." else "Tap Start Search to begin"
                filteredDbm >= -55f -> "HOT — Right next to you! (${filteredDbm.toInt()} dBm)"
                filteredDbm >= -68f -> "WARM — In the same room (${filteredDbm.toInt()} dBm)"
                filteredDbm >= -80f -> "COOL — Nearby, keep walking (${filteredDbm.toInt()} dBm)"
                else -> "COLD — Weak signal (${filteredDbm.toInt()} dBm)"
            }
            val heatTone = when {
                filteredDbm == null -> PillTone.NEUTRAL
                filteredDbm >= -55f -> PillTone.POSITIVE
                filteredDbm >= -68f -> PillTone.ACCENT
                filteredDbm >= -80f -> PillTone.WARNING
                else -> PillTone.NEUTRAL
            }
            StatusPill(text = heatLabel, tone = heatTone)
            Text(
                text = "Trend: ${assessment.signalTrend.label}" +
                    if (!assessment.isDirectionalSupported) " • Walk slowly for 3s to update trend" else "",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrimaryButton(
                    text = if (isSearching) "Stop Search" else "Start Search",
                    icon = if (isSearching) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    containerColor = if (isSearching) palette.negative else palette.accent,
                    onClick = {
                        if (isSearching) {
                            vm.stopFindNearby()
                            showSummaryDialog = true
                        } else {
                            vm.startFindNearby()
                        }
                    },
                    modifier = Modifier.weight(1.3f)
                )
                SecondaryButton(
                    text = "Ring",
                    icon = Icons.Rounded.VolumeUp,
                    onClick = { vm.triggerPlaySound() },
                    modifier = Modifier.weight(0.9f)
                )
            }
            if (isSearching && selectedDevice != null) {
                SecondaryButton(
                    text = "I Found It — Stop Alert",
                    tint = palette.positive,
                    onClick = {
                        vm.confirmFound(selectedDevice!!.deviceId)
                        vm.showBanner("Device recovery confirmed")
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Live RSSI Breadcrumb Trail Card
        CleanCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OverlineLabel("RSSI Breadcrumb Trail")
                HelpBadge(
                    title = "What is the Breadcrumb Trail?",
                    explanation = "As you walk around, Findly tracks your steps and Bluetooth signal strength to remember the 'Warmest Spot' where the signal was strongest."
                )
            }
            if (breadcrumb.points.isEmpty()) {
                Text(
                    text = "Start searching and walk a few steps to record your signal trail.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            } else {
                val warmest = breadcrumb.warmestPoint
                Text(
                    text = if (warmest != null) {
                        "Warmest spot: ${warmest.rssiDbm.toInt()} dBm (${breadcrumb.stepsSinceWarmest} steps ago)"
                    } else "Recording samples...",
                    style = MaterialTheme.typography.titleMedium,
                    color = palette.accent
                )
                val pathColor = palette.accent
                val warmColor = palette.positive
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(100.dp)
                ) {
                    val pts = breadcrumb.points
                    val minX = pts.minOf { it.xMeters }
                    val maxX = pts.maxOf { it.xMeters }
                    val minY = pts.minOf { it.yMeters }
                    val maxY = pts.maxOf { it.yMeters }
                    val spanX = (maxX - minX).coerceAtLeast(1f)
                    val spanY = (maxY - minY).coerceAtLeast(1f)
                    fun toOffset(p: BreadcrumbPoint): Offset {
                        val nx = (p.xMeters - minX) / spanX
                        val ny = (p.yMeters - minY) / spanY
                        return Offset(24f + nx * (size.width - 48f), 16f + (1f - ny) * (size.height - 32f))
                    }
                    for (i in 1 until pts.size) {
                        drawLine(
                            color = pathColor,
                            start = toOffset(pts[i - 1]),
                            end = toOffset(pts[i]),
                            strokeWidth = 4f,
                            cap = StrokeCap.Round
                        )
                    }
                    warmest?.let { w ->
                        drawCircle(color = warmColor, radius = 10f, center = toOffset(w))
                    }
                }
            }
        }

        // Home Search Mode Card
        CleanCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Home, contentDescription = null, tint = palette.accent)
                    Column {
                        Text("Home Search Mode", style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                        Text(
                            "Prioritizes BLE, UWB, Wi-Fi RTT, local Wi-Fi, and acoustic finding.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                }
                Switch(checked = homeMode, onCheckedChange = { vm.setHomeSearchMode(it) })
            }
        }

        // Expandable Technology Indicators
        CleanCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OverlineLabel("Technology Status")
                SecondaryButton(
                    text = if (showTechPanel) "Hide" else "Expand",
                    icon = if (showTechPanel) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    onClick = { showTechPanel = !showTechPanel }
                )
            }
            AnimatedVisibility(visible = showTechPanel) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        DiscoveryTechnology.BLE,
                        DiscoveryTechnology.WIFI_LOCAL,
                        DiscoveryTechnology.UWB,
                        DiscoveryTechnology.WIFI_RTT,
                        DiscoveryTechnology.NEARBY_CONNECTIONS,
                        DiscoveryTechnology.GPS_GNSS,
                        DiscoveryTechnology.CELLULAR
                    ).forEach { tech ->
                        val res = assessment.results[tech]
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(tech.displayName, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
                            StatusPill(
                                text = res?.detectionStatus?.label ?: "Unavailable",
                                tone = when (res?.detectionStatus) {
                                    DetectionStatus.CONNECTED, DetectionStatus.DETECTED -> PillTone.POSITIVE
                                    DetectionStatus.SEARCHING -> PillTone.ACCENT
                                    else -> PillTone.NEUTRAL
                                }
                            )
                        }
                    }
                }
            }
        }

        // Diagnostics Links
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SecondaryButton(
                text = "BLE Detector",
                icon = Icons.Rounded.Bluetooth,
                onClick = onOpenBleDetector,
                modifier = Modifier.weight(1f)
            )
            SecondaryButton(
                text = "All Technologies",
                onClick = onOpenMultiTech,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(16.dp))
    }
}
