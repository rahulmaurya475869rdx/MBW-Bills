package com.mbwbill.app.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.MotionEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraControl
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@Composable
fun ScannerScreen(
    onBack: () -> Unit,
    onScanned: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted -> hasPermission = isGranted }

    LaunchedEffect(Unit) {
        if (!hasPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    if (!hasPermission) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Camera permission required")
        }
        return
    }

    val cameraProviderFuture = remember { ProcessCameraProvider.getInstance(context) }
    val cameraExecutor = remember { Executors.newSingleThreadExecutor() }
    var isScanning by remember { mutableStateOf(true) }
    var imageAnalysisRef by remember { mutableStateOf<ImageAnalysis?>(null) }

    var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }
    var cameraControlRef by remember { mutableStateOf<CameraControl?>(null) }

    var zoomRatio by remember { mutableFloatStateOf(1.0f) }
    var maxZoom by remember { mutableFloatStateOf(1f) }

    // State for detected barcode UI
    var detectedBarcode by remember { mutableStateOf<Barcode?>(null) }
    
    // For Beep & Vibrate
    val toneGen = remember { ToneGenerator(AudioManager.STREAM_MUSIC, 100) }
    val vibrator = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vibratorManager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            vibratorManager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
    }

    val barcodeScanner = remember {
        BarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                Barcode.FORMAT_CODE_128,
                Barcode.FORMAT_CODE_39,
                Barcode.FORMAT_EAN_13,
                Barcode.FORMAT_QR_CODE
            )
            .build().let { BarcodeScanning.getClient(it) }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "scanLine")
    val scanLineY by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "scanLineY"
    )

    Box(modifier = Modifier.fillMaxSize()) {
        AndroidView(
            factory = { ctx ->
                val previewView = PreviewView(ctx).apply {
                    scaleType = PreviewView.ScaleType.FILL_CENTER
                    implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                }
                previewViewRef = previewView

                cameraProviderFuture.addListener({
                    val cameraProvider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }
                    
                    val imageAnalysis = ImageAnalysis.Builder()
                        .setTargetResolution(android.util.Size(1280, 720))
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                    imageAnalysisRef = imageAnalysis

                    imageAnalysis.setAnalyzer(cameraExecutor) { imageProxy ->
                        val mediaImage = imageProxy.image
                        if (mediaImage != null && isScanning) {
                            val image = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
                            
                            barcodeScanner.process(image)
                                .addOnSuccessListener { barcodes ->
                                    if (isScanning) {
                                        val valid = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() && it.rawValue!!.trim().length > 3 }
                                        if (valid != null) {
                                            isScanning = false
                                            detectedBarcode = valid
                                            
                                            // Beep & Vibrate
                                            toneGen.startTone(ToneGenerator.TONE_CDMA_PIP, 150)
                                            if (vibrator.hasVibrator()) {
                                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                                                    vibrator.vibrate(VibrationEffect.createOneShot(500, VibrationEffect.DEFAULT_AMPLITUDE))
                                                } else {
                                                    @Suppress("DEPRECATION")
                                                    vibrator.vibrate(500)
                                                }
                                            }
                                        }
                                    }
                                }
                                .addOnCompleteListener { imageProxy.close() }
                        } else {
                            imageProxy.close()
                        }
                    }

                    try {
                        cameraProvider.unbindAll()
                        val camera = cameraProvider.bindToLifecycle(
                            lifecycleOwner,
                            CameraSelector.DEFAULT_BACK_CAMERA,
                            preview,
                            imageAnalysis
                        )
                        cameraControlRef = camera.cameraControl
                        maxZoom = camera.cameraInfo.zoomState.value?.maxZoomRatio ?: 1f

                        // Tap to focus
                        previewView.setOnTouchListener { _, event ->
                            if (event.action == MotionEvent.ACTION_UP) {
                                val point = previewView.meteringPointFactory.createPoint(event.x, event.y)
                                val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE)
                                    .setAutoCancelDuration(3, TimeUnit.SECONDS).build()
                                cameraControlRef?.startFocusAndMetering(action)
                            }
                            true
                        }
                    } catch (exc: Exception) {}
                }, ContextCompat.getMainExecutor(context))
                previewView
            },
            modifier = Modifier.fillMaxSize()
        )

        // 👇 GOOGLE LENS STYLE UI 👇
        Canvas(modifier = Modifier.fillMaxSize()) {
            val boxWidth = size.width * 0.75f
            val boxHeight = size.width * 0.75f
            val left = (size.width - boxWidth) / 2
            val top = (size.height - boxHeight) / 2

            val darkColor = Color.Black.copy(alpha = 0.5f)

            // Dark Overlay
            drawRect(darkColor, size = Size(size.width, top))
            drawRect(darkColor, topLeft = Offset(0f, top + boxHeight), size = Size(size.width, size.height - top - boxHeight))
            drawRect(darkColor, topLeft = Offset(0f, top), size = Size(left, boxHeight))
            drawRect(darkColor, topLeft = Offset(left + boxWidth, top), size = Size(size.width - left - boxWidth, boxHeight))

            if (detectedBarcode == null) {
                // Draw Corner Brackets (Google Lens Style)
                val cornerLen = 40.dp.toPx()
                val strokeW = 4.dp.toPx()
                val color = Color.White

                // Top-Left
                drawLine(color, Offset(left, top), Offset(left + cornerLen, top), strokeW)
                drawLine(color, Offset(left, top), Offset(left, top + cornerLen), strokeW)
                // Top-Right
                drawLine(color, Offset(left + boxWidth, top), Offset(left + boxWidth - cornerLen, top), strokeW)
                drawLine(color, Offset(left + boxWidth, top), Offset(left + boxWidth, top + cornerLen), strokeW)
                // Bottom-Left
                drawLine(color, Offset(left, top + boxHeight), Offset(left + cornerLen, top + boxHeight), strokeW)
                drawLine(color, Offset(left, top + boxHeight), Offset(left, top + boxHeight - cornerLen), strokeW)
                // Bottom-Right
                drawLine(color, Offset(left + boxWidth, top + boxHeight), Offset(left + boxWidth - cornerLen, top + boxHeight), strokeW)
                drawLine(color, Offset(left + boxWidth, top + boxHeight), Offset(left + boxWidth, top + boxHeight - cornerLen), strokeW)

                // Moving Scan Line
                val lineY = top + (boxHeight * scanLineY)
                drawLine(
                    Color.White.copy(alpha = 0.5f), 
                    start = Offset(left, lineY), 
                    end = Offset(left + boxWidth, lineY), 
                    strokeWidth = 2.dp.toPx()
                )
            } else {
                // Draw Green Box around detected Barcode/QR
                detectedBarcode?.boundingBox?.let { rect ->
                    val imageWidth = 1280f // From setTargetResolution
                    val imageHeight = 720f
                    
                    val scaleX = size.width / imageWidth
                    val scaleY = size.height / imageHeight

                    val rLeft = rect.left * scaleX
                    val rTop = rect.top * scaleY
                    val rRight = rect.right * scaleX
                    val rBottom = rect.bottom * scaleY

                    drawRoundRect(
                        color = Color(0xFF4CAF50), // Green
                        topLeft = Offset(rLeft, rTop),
                        size = Size(rRight - rLeft, rBottom - rTop),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(16.dp.toPx()),
                        style = Stroke(width = 4.dp.toPx())
                    )
                }
            }
        }

        // Top Bar (Close Button)
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(16.dp)
                .background(Color.Black.copy(alpha = 0.5f), shape = CircleShape)
        ) {
            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
        }

        // Bottom UI for Detected Barcode
        if (detectedBarcode != null) {
            Card(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(24.dp)
                    .fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        text = detectedBarcode!!.formatName(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = detectedBarcode!!.rawValue ?: "",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(16.dp))
                    
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = {
                            detectedBarcode = null
                            isScanning = true
                        }) {
                            Text("Rescan")
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                imageAnalysisRef?.clearAnalyzer()
                                onScanned(detectedBarcode!!.rawValue ?: "")
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50))
                        ) {
                            Text("Use This", color = Color.White)
                        }
                    }
                }
            }
        } else {
            // Zoom Slider (Only show when not detected)
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 40.dp, start = 24.dp, end = 24.dp)
                    .background(Color.Black.copy(alpha = 0.5f), shape = RoundedCornerShape(16.dp))
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("Zoom: ${String.format("%.1f", zoomRatio)}x", color = Color.White, fontSize = 12.sp)
                Slider(
                    value = zoomRatio,
                    onValueChange = {
                        zoomRatio = it
                        cameraControlRef?.setZoomRatio(it)
                    },
                    valueRange = 1f..maxZoom,
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = Color.White
                    )
                )
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            imageAnalysisRef?.clearAnalyzer()
            cameraExecutor.shutdown()
            barcodeScanner.close()
            toneGen.release() // Release beep sound generator
        }
    }
}

private fun Barcode.formatName(): String = when (format) {
    Barcode.FORMAT_CODE_128 -> "CODE_128"
    Barcode.FORMAT_CODE_39 -> "CODE_39"
    Barcode.FORMAT_EAN_13 -> "EAN_13"
    Barcode.FORMAT_QR_CODE -> "QR_CODE"
    else -> "OTHER (${format})"
}
