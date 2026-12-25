package com.cardscan.app.ui.components

import android.content.Context
import android.net.Uri
import android.util.Size
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.cardscan.app.ui.theme.CardScanThemeTokens
import com.cardscan.app.ui.theme.MonoSmallStyle
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors

@Composable
fun CameraScannerViewport(
    isScanning: Boolean,
    continuousMode: Boolean,
    torchEnabled: Boolean,
    zoomLevel: Float,
    onToggleScanning: () -> Unit,
    onToggleTorch: () -> Unit,
    onCycleZoom: () -> Unit,
    onPickPhoto: () -> Unit,
    onBarcodeDetected: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = CardScanThemeTokens.semantic
    val latestContinuous by rememberUpdatedState(continuousMode)
    val latestOnToggleScanning by rememberUpdatedState(onToggleScanning)
    val latestOnBarcodeDetected by rememberUpdatedState(onBarcodeDetected)

    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var lastScannedValue by remember { mutableStateOf("") }
    var lastScannedTime by remember { mutableLongStateOf(0L) }

    LaunchedEffect(boundCamera, torchEnabled) {
        boundCamera?.cameraControl?.enableTorch(torchEnabled)
    }

    LaunchedEffect(boundCamera, zoomLevel) {
        val maxZoom = boundCamera?.cameraInfo?.zoomState?.value?.maxZoomRatio ?: 3f
        boundCamera?.cameraControl?.setZoomRatio(zoomLevel.coerceIn(1f, maxZoom))
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(256.dp),
        shape = RoundedCornerShape(12.dp),
        color = semantic.scannerViewport,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            if (isScanning) {
                LiveCameraPreview(
                    onCameraBound = { boundCamera = it },
                    onBarcodeRaw = { rawValue ->
                        val now = System.currentTimeMillis()
                        val cooldownMs = 2000L
                        if (rawValue != lastScannedValue || now - lastScannedTime > cooldownMs) {
                            lastScannedValue = rawValue
                            lastScannedTime = now
                            latestOnBarcodeDetected(rawValue)
                            if (!latestContinuous) {
                                latestOnToggleScanning()
                            }
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                DisposableEffect(Unit) {
                    boundCamera = null
                    onDispose { }
                }
            }

            // Center Reticle Frame
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 28.dp, start = 36.dp, end = 36.dp)
                    .fillMaxWidth()
                    .height(142.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(
                        width = 1.5.dp,
                        color = if (isScanning) MaterialTheme.colorScheme.primaryContainer else Color(0xFFB8432E).copy(alpha = 0.8f),
                        shape = RoundedCornerShape(10.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                if (!isScanning) {
                    Text(
                        text = "Align barcode or QR inside frame",
                        style = MonoSmallStyle,
                        color = Color.White.copy(alpha = 0.85f),
                    )
                } else {
                    val infiniteTransition = rememberInfiniteTransition(label = "scanLine")
                    val offsetFraction by infiniteTransition.animateFloat(
                        initialValue = 0.1f,
                        targetValue = 0.9f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(durationMillis = 1600, easing = LinearEasing),
                            repeatMode = RepeatMode.Reverse,
                        ),
                        label = "scanLineOffset",
                    )
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .offset(y = (130 * offsetFraction).dp)
                            .fillMaxWidth(0.9f)
                            .height(2.dp)
                            .background(Color(0xFFE05D44)),
                    )
                }
            }

            // Bottom Control Row inside Viewport
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = onToggleScanning,
                    modifier = Modifier
                        .weight(1f)
                        .height(42.dp),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (isScanning) Color(0xFF3A3A38) else MaterialTheme.colorScheme.primary,
                        contentColor = Color.White,
                    ),
                ) {
                    Icon(
                        imageVector = if (isScanning) Icons.Default.Stop else Icons.Default.CameraAlt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = if (isScanning) "  Stop Camera" else "  Start Camera",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }

                if (isScanning) {
                    Surface(
                        onClick = onCycleZoom,
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF333331),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                        modifier = Modifier.height(42.dp),
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 10.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "${zoomLevel.toInt()}x",
                                style = MonoSmallStyle,
                                color = Color.White,
                            )
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (torchEnabled) MaterialTheme.colorScheme.primary else Color(0xFF333331),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                ) {
                    IconButton(
                        onClick = onToggleTorch,
                        modifier = Modifier.size(42.dp),
                    ) {
                        Icon(
                            imageVector = if (torchEnabled) Icons.Default.FlashOn else Icons.Default.FlashOff,
                            contentDescription = "Toggle flashlight",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color(0xFF333331),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                ) {
                    IconButton(
                        onClick = onPickPhoto,
                        modifier = Modifier.size(42.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.PhotoLibrary,
                            contentDescription = "Scan from photo",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}

@androidx.annotation.OptIn(ExperimentalGetImage::class)
@Composable
private fun LiveCameraPreview(
    onCameraBound: (Camera) -> Unit,
    onBarcodeRaw: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOnBarcodeRaw by rememberUpdatedState(onBarcodeRaw)
    val latestOnCameraBound by rememberUpdatedState(onCameraBound)

    val executor = remember { Executors.newSingleThreadExecutor() }
    val scanner = remember {
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
            .build()
        BarcodeScanning.getClient(options)
    }
    var activeProvider by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { activeProvider?.unbindAll() }
            scanner.close()
            executor.shutdown()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            val previewView = PreviewView(ctx).apply {
                scaleType = PreviewView.ScaleType.FILL_CENTER
            }
            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
            cameraProviderFuture.addListener(
                {
                    val cameraProvider = cameraProviderFuture.get()
                    activeProvider = cameraProvider

                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    val resolutionSelector = ResolutionSelector.Builder()
                        .setResolutionStrategy(
                            ResolutionStrategy(
                                Size(1280, 720),
                                ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                            )
                        )
                        .build()

                    val analysis = ImageAnalysis.Builder()
                        .setResolutionSelector(resolutionSelector)
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()

                    analysis.setAnalyzer(executor) { imageProxy ->
                        val mediaImage = imageProxy.image
                        if (mediaImage == null) {
                            imageProxy.close()
                            return@setAnalyzer
                        }
                        val inputImage = InputImage.fromMediaImage(
                            mediaImage,
                            imageProxy.imageInfo.rotationDegrees,
                        )
                        scanner.process(inputImage)
                            .addOnSuccessListener { barcodes ->
                                val code = barcodes.firstNotNullOfOrNull { it.rawValue?.takeIf(String::isNotBlank) }
                                if (code != null) {
                                    latestOnBarcodeRaw(code)
                                }
                            }
                            .addOnCompleteListener {
                                imageProxy.close()
                            }
                    }

                    runCatching {
                        cameraProvider.unbindAll()
                        val camera = cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            analysis,
                        )
                        latestOnCameraBound(camera)
                    }
                },
                ContextCompat.getMainExecutor(ctx),
            )
            previewView
        },
    )
}

/**
 * Decodes a barcode or QR code from a user-selected gallery photo using ML Kit offline.
 */
fun scanBarcodeFromImageUri(
    context: Context,
    uri: Uri,
    onResult: (String?) -> Unit,
) {
    runCatching {
        val image = InputImage.fromFilePath(context, uri)
        val options = BarcodeScannerOptions.Builder()
            .setBarcodeFormats(Barcode.FORMAT_ALL_FORMATS)
            .build()
        val scanner = BarcodeScanning.getClient(options)
        scanner.process(image)
            .addOnSuccessListener { barcodes ->
                val code = barcodes.firstNotNullOfOrNull { it.rawValue?.takeIf(String::isNotBlank) }
                onResult(code)
            }
            .addOnFailureListener {
                onResult(null)
            }
            .addOnCompleteListener {
                scanner.close()
            }
    }.onFailure {
        onResult(null)
    }
}
