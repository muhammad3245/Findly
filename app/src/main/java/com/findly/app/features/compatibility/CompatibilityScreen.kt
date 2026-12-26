package com.findly.app.features.compatibility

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
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.findly.app.designsystem.StatusPill
import com.findly.app.services.CapabilityStatus

@Composable
fun HardwareCompatibilityScreen(
    vm: FindlyViewModel,
    onBack: () -> Unit
) {
    val palette = LocalFindlyPalette.current
    val items by vm.capabilities.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) { vm.refreshCapabilities() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        FindlyPageHeader(
            overline = "Device Audit",
            title = "Compatibility",
            actions = {
                CircleIconButton(Icons.Rounded.Refresh, "Refresh", { vm.refreshCapabilities() })
                CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
            }
        )

        val supportedCount = items.count { it.status == CapabilityStatus.SUPPORTED }
        CleanCard(subtle = true) {
            OverlineLabel("Hardware Summary")
            Text(
                text = "$supportedCount of ${items.size} technologies ready on this phone",
                style = MaterialTheme.typography.titleMedium,
                color = palette.textPrimary
            )
            Text(
                text = "Findly automatically selects the highest-accuracy supported radio and falls back gracefully when UWB or Wi-Fi RTT hardware is absent.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
        }

        items.forEach { item ->
            val tone = when (item.status) {
                CapabilityStatus.SUPPORTED -> PillTone.POSITIVE
                CapabilityStatus.PERMISSION_REQUIRED, CapabilityStatus.TEMPORARILY_UNAVAILABLE -> PillTone.WARNING
                CapabilityStatus.UNSUPPORTED, CapabilityStatus.HARDWARE_UNAVAILABLE -> PillTone.NEUTRAL
            }
            CleanCard(padding = 14.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    StatusPill(item.status.label, tone = tone)
                }
                Text(
                    text = item.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
