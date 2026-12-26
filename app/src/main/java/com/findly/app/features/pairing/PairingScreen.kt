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
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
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
    val wifiPeers by vm.discoveredWifiPeers.collectAsStateWithLifecycle()

    var mode by remember { mutableStateOf("SHOW_CODE") } // SHOW_CODE or CONNECT
    var showCamera by remember { mutableStateOf(false) }
    var codeOrUri by remember { mutableStateOf("") }
    var selectedPrefix by remember { mutableStateOf<String?>(null) }
    var customName by remember { mutableStateOf("") }
    var allowLocation by remember { mutableStateOf(true) }
    var allowBle by remember { mutableStateOf(true) }
    var allowWifi by remember { mutableStateOf(true) }
    var allowSound by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var isPairing by remember { mutableStateOf(false) }

    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val camLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasCameraPerm = granted
        if (granted) showCamera = true
    }

    LaunchedEffect(Unit) {
        if (session == null) vm.generatePairingSession()
        vm.startPairingDiscovery()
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
            overline = "2-Way Mutual Pairing",
            title = "Pair a Phone",
            actions = {
                HelpBadge(
                    title = "How to Pair 2 Phones",
                    explanation = "1. Connect both phones to the same Wi-Fi.\n2. On Phone A, stay on 'My Code' so the 6-character code is visible.\n3. On Phone B, tap 'Connect to Phone', type that 6-character code (or scan the QR), and tap 'Pair Both Phones'. Both phones will save each other automatically!"
                )
                CircleIconButton(Icons.AutoMirrored.Rounded.ArrowBack, "Back", onBack)
            }
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            SecondaryButton(
                text = "My Code",
                icon = Icons.Rounded.QrCode2,
                onClick = { mode = "SHOW_CODE" },
                tint = if (mode == "SHOW_CODE") palette.accent else palette.textPrimary,
                modifier = Modifier.weight(1f)
            )
            SecondaryButton(
                text = "Connect to Phone",
                icon = Icons.Rounded.Link,
                onClick = {
                    mode = "CONNECT"
                    vm.startPairingDiscovery()
                },
                tint = if (mode == "CONNECT") palette.accent else palette.textPrimary,
                modifier = Modifier.weight(1f)
            )
        }

        if (mode == "SHOW_CODE") {
            val active = session
            CleanCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OverlineLabel("Your 6-Character Pairing Code")
                    StatusPill("15m TTL", tone = PillTone.ACCENT)
                }

                if (active != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.bgSubtle)
                            .padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = active.shortCode.chunked(1).joinToString(" "),
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontFamily = FindlyMonoFontFamily,
                                fontSize = 30.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = palette.accent,
                            textAlign = TextAlign.Center
                        )
                    }

                    Text(
                        text = "Keep this screen open on one phone, and enter this code on the other phone under 'Connect to Phone'. Both phones will pair automatically over Wi-Fi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )

                    val uri = remember(active) { vm.encodePairingUri(active) }
                    val bmp = remember(uri) { QrCodeHelper.generateQrBitmap(uri, 512) }

                    if (bmp != null) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Findly Pairing QR Code",
                                modifier = Modifier
                                    .size(180.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(androidx.compose.ui.graphics.Color.White)
                                    .padding(8.dp)
                            )
                        }
                    }

                    SecondaryButton(
                        text = "New Code",
                        icon = Icons.Rounded.Refresh,
                        onClick = { vm.generatePairingSession() },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        } else {
            // Live Wi-Fi Peers Card
            CleanCard(subtle = true) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Wifi, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                        OverlineLabel("Phones Found on Same Wi-Fi (${wifiPeers.size})")
                    }
                    SecondaryButton(
                        text = "Scan",
                        icon = Icons.Rounded.Refresh,
                        onClick = { vm.startPairingDiscovery() }
                    )
                }
                if (wifiPeers.isEmpty()) {
                    Text(
                        text = "Searching your Wi-Fi... Make sure Findly is open on your brother's phone on the same Wi-Fi.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                } else {
                    wifiPeers.forEach { peer ->
                        val isSel = selectedPrefix == peer.deviceIdPrefix
                        CleanCard(
                            padding = 12.dp,
                            onClick = { selectedPrefix = if (isSel) null else peer.deviceIdPrefix }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(peer.serviceName, style = MaterialTheme.typography.titleMedium, color = palette.textPrimary)
                                    Text("${peer.host.hostAddress}:${peer.port}", style = MaterialTheme.typography.bodySmall, color = palette.textMuted)
                                }
                                StatusPill(if (isSel) "Selected" else "Found", tone = if (isSel) PillTone.ACCENT else PillTone.POSITIVE)
                            }
                        }
                    }
                }
            }

            if (showCamera && hasCameraPerm) {
                CleanCard(padding = 12.dp) {
                    OverlineLabel("Point Camera at Findly QR")
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .clip(RoundedCornerShape(12.dp))
                    ) {
                        QrCameraPreview(onQrScanned = { raw ->
                            if (raw.startsWith("findly://pair")) {
                                codeOrUri = raw
                                showCamera = false
                                errorMsg = null
                            }
                        })
                    }
                }
            }

            CleanCard {
                OverlineLabel("Enter 6-Character Code or Scan QR")
                OutlinedTextField(
                    value = codeOrUri,
                    onValueChange = { codeOrUri = it; errorMsg = null },
                    label = { Text("6-Character Code (e.g. A7K9P2)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                SecondaryButton(
                    text = if (showCamera) "Hide Camera" else "Scan QR Code Instead",
                    icon = Icons.Rounded.QrCodeScanner,
                    onClick = {
                        if (!hasCameraPerm) camLauncher.launch(Manifest.permission.CAMERA)
                        else showCamera = !showCamera
                    },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = customName,
                    onValueChange = { customName = it },
                    label = { Text("Nickname (e.g. Brother's Phone)") },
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
                    text = if (isPairing) "Connecting..." else "Pair Both Phones",
                    enabled = codeOrUri.isNotBlank() && !isPairing,
                    onClick = {
                        isPairing = true
                        errorMsg = null
                        val trimmed = codeOrUri.trim()
                        if (trimmed.startsWith("findly://pair")) {
                            vm.confirmPairingFromUri(
                                rawUri = trimmed,
                                customName = customName,
                                allowLocation = allowLocation,
                                allowBle = allowBle,
                                allowWifi = allowWifi,
                                allowSound = allowSound
                            ) { res ->
                                isPairing = false
                                if (res.isSuccess) {
                                    vm.showBanner("Paired ${res.getOrThrow().displayName}")
                                    onPairedSuccess()
                                } else {
                                    errorMsg = res.exceptionOrNull()?.message ?: "Invalid pairing QR"
                                }
                            }
                        } else {
                            vm.pairOverWifiWithCode(
                                codeOrToken = trimmed,
                                targetPrefix = selectedPrefix,
                                customName = customName,
                                allowLocation = allowLocation,
                                allowBle = allowBle,
                                allowWifi = allowWifi,
                                allowSound = allowSound
                            ) { res ->
                                isPairing = false
                                if (res.isSuccess) {
                                    vm.showBanner("Both phones paired: ${res.getOrThrow().displayName}")
                                    onPairedSuccess()
                                } else {
                                    errorMsg = res.exceptionOrNull()?.message ?: "Pairing failed"
                                }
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

@androidx.annotation.OptIn(androidx.camera.core.ExperimentalGetImage::class)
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
