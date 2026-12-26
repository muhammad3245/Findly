package com.findly.app.features.location

import android.os.Build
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
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import com.findly.app.designsystem.FindlyPageHeader
import com.findly.app.designsystem.HelpBadge
import com.findly.app.designsystem.LocalFindlyPalette
import com.findly.app.designsystem.OverlineLabel
import com.findly.app.designsystem.PillTone
import com.findly.app.designsystem.PrimaryButton
import com.findly.app.designsystem.SecondaryButton
import com.findly.app.designsystem.StatusPill
import com.findly.app.services.DeviceTelemetryPayload
import kotlinx.coroutines.launch

@Composable
fun CloudRelayScreen(
    vm: FindlyViewModel,
    onBack: () -> Unit
) {
    val palette = LocalFindlyPalette.current
    val settings by vm.settings.collectAsStateWithLifecycle()
    val selected by vm.selectedDevice.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    var enabled by remember(settings.cloudRelayEnabled) { mutableStateOf(settings.cloudRelayEnabled) }
    var url by remember(settings.cloudRelayUrl) { mutableStateOf(settings.cloudRelayUrl) }
    var statusText by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        FindlyPageHeader(
            overline = "Away From Home",
            title = "E2EE Cloud Relay",
            actions = {
                HelpBadge(
                    title = "What is E2EE Cloud Relay?",
                    explanation = "When your phones are on different networks (like cellular vs home Wi-Fi), an optional HTTPS relay lets them sync encrypted location and battery updates. Payloads are encrypted with AES-256-GCM using your pairing secret so the server cannot read them."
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
                Column(modifier = Modifier.weight(1f)) {
                    OverlineLabel("Encrypted Remote Sync")
                    Text(
                        text = if (enabled) "Relay Enabled" else "Local-Only Mode",
                        style = MaterialTheme.typography.titleMedium,
                        color = palette.textPrimary
                    )
                }
                Switch(
                    checked = enabled,
                    onCheckedChange = {
                        enabled = it
                        vm.saveCloudRelay(it, url)
                    }
                )
            }

            OutlinedTextField(
                value = url,
                onValueChange = { url = it },
                label = { Text("HTTPS Relay Endpoint URL") },
                placeholder = { Text("https://your-relay.example.com/findly") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SecondaryButton(
                    text = "Save Endpoint",
                    onClick = {
                        vm.saveCloudRelay(enabled, url)
                        vm.showBanner("Relay settings saved")
                    },
                    modifier = Modifier.weight(1f)
                )
                PrimaryButton(
                    text = "Test E2EE Push",
                    icon = Icons.Rounded.CloudUpload,
                    enabled = enabled && url.isNotBlank() && selected != null,
                    onClick = {
                        val dev = selected ?: return@PrimaryButton
                        scope.launch {
                            val res = vm.cloudRelay.pushEncryptedTelemetry(
                                relayUrl = url,
                                targetDeviceId = dev.deviceId,
                                payload = DeviceTelemetryPayload(
                                    deviceId = vm.crypto.getOrCreateLocalDeviceId(),
                                    deviceName = settings.localDeviceName,
                                    modelName = Build.MODEL,
                                    batteryPercent = vm.engine.locationSyncManager.readBatteryPercent(),
                                    bluetoothAvailable = true,
                                    wifiAvailable = true,
                                    internetAvailable = true
                                )
                            )
                            statusText = res.getOrElse { it.message ?: "Relay failed" }
                        }
                    },
                    modifier = Modifier.weight(1.2f)
                )
            }

            statusText?.let { msg ->
                StatusPill(
                    text = msg,
                    tone = if (msg.contains("HTTP 2")) PillTone.POSITIVE else PillTone.WARNING
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
