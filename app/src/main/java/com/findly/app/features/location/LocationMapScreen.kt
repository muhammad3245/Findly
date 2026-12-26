package com.findly.app.features.location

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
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
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker

@Composable
fun LocationMapScreen(
    vm: FindlyViewModel,
    onBack: () -> Unit
) {
    val palette = LocalFindlyPalette.current
    val device by vm.selectedDevice.collectAsStateWithLifecycle()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        FindlyPageHeader(
            overline = device?.displayName ?: "Location Sync",
            title = "Last Known Location",
            actions = {
                CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
            }
        )

        val lat = device?.lastKnownLat
        val lng = device?.lastKnownLng

        CleanCard(padding = 10.dp) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .clip(RoundedCornerShape(12.dp))
            ) {
                if (lat != null && lng != null) {
                    AndroidView(
                        factory = { ctx ->
                            MapView(ctx).apply {
                                setTileSource(TileSourceFactory.MAPNIK)
                                setMultiTouchControls(true)
                                controller.setZoom(17.0)
                                val point = GeoPoint(lat, lng)
                                controller.setCenter(point)
                                val marker = Marker(this).apply {
                                    position = point
                                    title = device?.displayName ?: "Paired Device"
                                    snippet = "Last-known ±${device?.lastKnownAccuracyMeters?.toInt() ?: 0}m"
                                }
                                overlays.add(marker)
                            }
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(palette.bgSubtle)
                            .padding(24.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusPill("No Location Synchronized", tone = PillTone.WARNING)
                            Text(
                                text = "Findly never fabricates location coordinates. Once the paired Device shares a location update over Wi-Fi, Nearby, or scheduled sync, it will appear on this map.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = palette.textSecondary
                            )
                        }
                    }
                }
            }
        }

        CleanCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                OverlineLabel("Synchronization Metadata")
                StatusPill(
                    text = if (lat != null) "Last-Known (Cached)" else "Unavailable",
                    tone = if (lat != null) PillTone.ACCENT else PillTone.NEUTRAL
                )
            }
            if (lat != null && lng != null) {
                Text(
                    text = "Coordinates: ${String.format("%.6f, %.6f", lat, lng)}",
                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FindlyMonoFontFamily),
                    color = palette.textPrimary
                )
                Text(
                    text = "Accuracy: ±${device?.lastKnownAccuracyMeters?.toInt() ?: 0} meters",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            }
            Text(
                text = "Last Sync: ${formatTimestamp(device?.lastSyncMs)} • Battery: ${device?.lastBatteryPercent?.let { "$it%" } ?: "--%"}",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
            Text(
                text = "Indoor Notice: GPS/GNSS accuracy degrades indoors. Use Find Nearby (BLE, Wi-Fi RTT, UWB) inside your home.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textMuted
            )
        }
        Spacer(Modifier.height(16.dp))
    }
}
