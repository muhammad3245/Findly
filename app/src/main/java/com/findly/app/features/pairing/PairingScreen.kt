package com.findly.app.features.pairing

import android.Manifest
import android.content.pm.PackageManager
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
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
import com.findly.app.designsystem.SecondaryButton
import com.findly.app.designsystem.StatusPill
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors

@Composable
fun PairingScreen(
    vm: FindlyViewModel,
    onBack: () -> Unit,
    onPairedSuccess: () -> Unit
) {
    val palette = LocalFindlyPalette.current
    val context = LocalContext.current
    val session by vm.activePairingSession.collectAsStateWithLifecycle()

    var mode by remember { mutableStateOf("SHOW_QR") } // SHOW_QR or SCAN_QR
    var scannedUri by remember { mutableStateOf("") }
    var customName by remember { mutableStateOf("") }
    var allowLocation by remember { mutableStateOf(true) }
    var allowBle by remember { mutableStateOf(true) }
    var allowWifi by remember { mutableStateOf(true) }
    var allowSound by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val camLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPerm = granted
    }

    LaunchedEffect(Unit) {
        if (session == null) vm.generatePairingSession()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
            .verticalScroll(rememberScrollState())
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        FindlyPageHeader(
            overline = "Secure Pairing",
            title = "Pair a Device",
            actions = {
                CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
            }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SecondaryButton(
                text = "Show My QR",
                icon = Icons.Rounded.QrCode2,
                onClick = { mode = "SHOW_QR" },
                tint = if (mode == "SHOW_QR") palette.accent else palette.textPrimary,
                modifier = Modifier.weight(1f)
            )
            SecondaryButton(
                text = "Scan Device QR",
                icon = Icons.Rounded.QrCodeScanner,
                onClick = {
                    mode = "SCAN_QR"
                    if (!hasCameraPerm) camLauncher.launch(Manifest.permission.CAMERA)
                },
                tint = if (mode == "SCAN_QR") palette.accent else palette.textPrimary,
                modifier = Modifier.weight(1f)
            )
        }

        if (mode == "SHOW_QR") {
            val active = session
            CleanCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OverlineLabel("Cryptographic Pairing Token")
                    StatusPill("15m TTL", tone = PillTone.ACCENT)
                }

                if (active != null) {
                    val uri = remember(active) { vm.encodePairingUri(active) }
                    val bmp = remember(uri) { QrCodeHelper.generateQrBitmap(uri, 512) }

                    if (bmp != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Findly Pairing QR Code",
                                modifier = Modifier
                                    .size(220.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(androidx.compose.ui.graphics.Color.White)
                                    .padding(10.dp)
                            )
                        }
                    }

                    Text(
                        text = "Session Code: ${active.shortCode}",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontFamily = FindlyMonoFontFamily,
                            fontWeight = FontWeight.Bold
                        ),
                        color = palette.textPrimary
                    )
                    Text(
                        text = "Scan this QR from the other phone's Findly app. Tokens are generated with SecureRandom and expire automatically.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        SecondaryButton(
                            text = "Regenerate Token",
                            icon = Icons.Rounded.Refresh,
                            onClick = { vm.generatePairingSession() },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        } else {
            if (hasCameraPerm && scannedUri.isBlank()) {
                CleanCard(padding = 12.dp) {
                    OverlineLabel("Point Camera at Findly QR")
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp)
                            .clip(RoundedCornerShape(12.dp))
                    ) {
                        QrCameraPreview(onQrScanned = { raw ->
                            if (raw.startsWith("findly://pair")) {
                                scannedUri = raw
                                errorMsg = null
                            }
                        })
                    }
                }
            } else if (!hasCameraPerm) {
                CleanCard {
                    Text(
                        text = "Camera permission is needed to scan QR codes, or paste the pairing URI below.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = palette.textSecondary
                    )
                    SecondaryButton(
                        text = "Grant Camera Permission",
                        onClick = { camLauncher.launch(Manifest.permission.CAMERA) }
                    )
                }
            }

            CleanCard {
                OverlineLabel("Confirm Pairing Request")
                OutlinedTextField(
                    value = scannedUri,
                    onValueChange = { scannedUri = it },
                    label = { Text("Pairing URI (findly://pair?...)") },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3
                )
                OutlinedTextField(
                    value = customName,
                    onValueChange = { customName = it },
                    label = { Text("Device Nickname (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                PermissionToggleRow("Share Last-Known Location", allowLocation) { allowLocation = it }
                PermissionToggleRow("Allow BLE Proximity Discovery", allowBle) { allowBle = it }
                PermissionToggleRow("Allow Local Wi-Fi Discovery", allowWifi) { allowWifi = it }
                PermissionToggleRow("Allow Play Sound Requests", allowSound) { allowSound = it }

                if (errorMsg != null) {
                    Text(
                        text = errorMsg!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.negative
                    )
                }

                PrimaryButton(
                    text = "Confirm & Pair Device",
                    enabled = scannedUri.isNotBlank(),
                    onClick = {
                        vm.confirmPairingFromUri(
                            rawUri = scannedUri,
                            customName = customName,
                            allowLocation = allowLocation,
                            allowBle = allowBle,
                            allowWifi = allowWifi,
                            allowSound = allowSound
                        ) { res ->
                            if (res.isSuccess) {
                                vm.showBanner("Paired ${res.getOrThrow().displayName}")
                                onPairedSuccess()
                            } else {
                                errorMsg = res.exceptionOrNull()?.message ?: "Invalid pairing payload"
                            }
                        }
                    }
                )
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun PermissionToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val palette = LocalFindlyPalette.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = palette.textPrimary)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun QrCameraPreview(onQrScanned: (String) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val executor = remember { Executors.newSingleThreadExecutor() }
    val scanner = remember { BarcodeScanning.getClient() }

    AndroidView(
        factory = { ctx ->
            PreviewView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
            }
        },
        update = { previewView ->
            val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
            cameraProviderFuture.addListener({
                val provider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(executor) { imageProxy ->
                    val mediaImage = imageProxy.image
                    if (mediaImage != null) {
                        val image = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
                        scanner.process(image)
                            .addOnSuccessListener { barcodes ->
                                barcodes.firstOrNull()?.rawValue?.let(onQrScanned)
                            }
                            .addOnCompleteListener { imageProxy.close() }
                    } else {
                        imageProxy.close()
                    }
                }
                runCatching {
                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                }
            }, ContextCompat.getMainExecutor(context))
        },
        modifier = Modifier.fillMaxSize()
    )
}
