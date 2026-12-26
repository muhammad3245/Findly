package com.findly.app.features.onboarding

import android.os.Build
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
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.findly.app.data.DeviceRole
import com.findly.app.designsystem.AnimatedProgressBar
import com.findly.app.designsystem.CleanCard
import com.findly.app.designsystem.LocalFindlyPalette
import com.findly.app.designsystem.OverlineLabel
import com.findly.app.designsystem.PillTone
import com.findly.app.designsystem.PrimaryButton
import com.findly.app.designsystem.SecondaryButton
import com.findly.app.designsystem.StatusPill

private data class OnboardingStep(
    val overline: String,
    val title: String,
    val body: String,
    val icon: ImageVector,
    val highlight: String
)

@Composable
fun OnboardingScreen(onFinish: () -> Unit) {
    val palette = LocalFindlyPalette.current
    var stepIndex by remember { mutableIntStateOf(0) }

    val steps = remember {
        listOf(
            OnboardingStep(
                overline = "Welcome to Findly",
                title = "Find your misplaced Android phone indoors",
                body = "Findly combines Bluetooth LE, local Wi-Fi, UWB, Wi-Fi RTT, Nearby Connections, and GPS into one intelligent discovery engine.",
                icon = Icons.Rounded.Radar,
                highlight = "Multi-Technology Precision"
            ),
            OnboardingStep(
                overline = "Two-Way Ecosystem",
                title = "Works as Finder, Device, or Both",
                body = "Install Findly on both phones. Pair them with a cryptographically secure, expiring QR token—never permanent or predictable codes.",
                icon = Icons.Rounded.BluetoothSearching,
                highlight = "BLE + Local Wi-Fi + Nearby"
            ),
            OnboardingStep(
                overline = "Honest & Transparent",
                title = "Privacy-first by design",
                body = "Both owners always see active sharing sessions, can pause sharing at any time, or revoke pairing with one tap. Zero hidden tracking.",
                icon = Icons.Rounded.Lock,
                highlight = "No Undisclosed Tracking"
            )
        )
    }

    val current = steps[stepIndex]

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .padding(24.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Spacer(Modifier.height(12.dp))
            AnimatedProgressBar(progress = (stepIndex + 1f) / steps.size)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                OverlineLabel("Step ${stepIndex + 1} of ${steps.size}")
                StatusPill(current.highlight, tone = PillTone.ACCENT)
            }
        }

        CleanCard(padding = 24.dp) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(palette.accentSoft),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = current.icon,
                    contentDescription = null,
                    tint = palette.accent,
                    modifier = Modifier.size(32.dp)
                )
            }
            Spacer(Modifier.height(8.dp))
            OverlineLabel(current.overline)
            Text(
                text = current.title,
                style = MaterialTheme.typography.headlineLarge,
                color = palette.textPrimary
            )
            Text(
                text = current.body,
                style = MaterialTheme.typography.bodyLarge,
                color = palette.textSecondary
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (stepIndex > 0) {
                SecondaryButton(
                    text = "Back",
                    onClick = { stepIndex-- },
                    modifier = Modifier.weight(1f)
                )
            }
            PrimaryButton(
                text = if (stepIndex == steps.lastIndex) "Continue to Setup" else "Continue",
                onClick = {
                    if (stepIndex < steps.lastIndex) stepIndex++ else onFinish()
                },
                modifier = Modifier.weight(1.5f)
            )
        }
    }
}

@Composable
fun AccountSetupScreen(
    initialOwnerName: String,
    initialDeviceName: String,
    initialRole: DeviceRole,
    onSave: (String, String, DeviceRole) -> Unit
) {
    val palette = LocalFindlyPalette.current
    var ownerName by remember { mutableStateOf(initialOwnerName) }
    var deviceName by remember { mutableStateOf(initialDeviceName.ifBlank { "${Build.MANUFACTURER} ${Build.MODEL}".trim() }) }
    var selectedRole by remember { mutableStateOf(initialRole) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Spacer(Modifier.height(8.dp))
        OverlineLabel("Identity & Role")
        Text(
            text = "Set up this device",
            style = MaterialTheme.typography.headlineLarge,
            color = palette.textPrimary
        )
        Text(
            text = "Findly creates a local cryptographic identity stored in Android Keystore-backed encrypted preferences.",
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary
        )

        CleanCard {
            OverlineLabel("Owner & Device Name")
            OutlinedTextField(
                value = ownerName,
                onValueChange = { ownerName = it },
                label = { Text("Your Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = deviceName,
                onValueChange = { deviceName = it },
                label = { Text("Device Display Name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        CleanCard {
            OverlineLabel("Primary Role")
            DeviceRole.entries.forEach { role ->
                val isSelected = selectedRole == role
                CleanCard(
                    subtle = isSelected,
                    padding = 14.dp,
                    onClick = { selectedRole = role }
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = role.label,
                                style = MaterialTheme.typography.titleMedium,
                                color = palette.textPrimary
                            )
                            Text(
                                text = role.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textSecondary
                            )
                        }
                        if (isSelected) {
                            StatusPill("Selected", tone = PillTone.ACCENT)
                        }
                    }
                }
            }
        }

        PrimaryButton(
            text = "Complete Setup",
            onClick = { onSave(ownerName, deviceName, selectedRole) }
        )
        Spacer(Modifier.height(16.dp))
    }
}
