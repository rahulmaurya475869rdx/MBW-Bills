package com.mbwbill.app.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Rect
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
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
import kotlin.math.abs
import kotlin.math.max

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScannerScreen(
    onBack: () -> Unit,
    onScanned: (String) -> Unit,
    isContinuousMode: Boolean = false,
    isExternalPaused: Boolean = false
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
    var imageAnalysisRef by remember { mutableStateOf<ImageAnalysis?>(null) }
    var cameraControlRef by remember { mutableStateOf<CameraControl?>(null) }

    var zoomRatio by remember { mutableFloatStateOf(1.0f) }
    var maxZoom by remember { mutableFloatStateOf(1f) }

    var isScanning by remember { mutableStateOf(true) }
    var detectedBarcode by remember { mutableStateOf<Barcode?>(null) }
    var mappedRect by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    var croppedImageBitmap by remember { mutableStateOf<ImageBitmap?>(null) }

    val currentIsScanning by rememberUpdatedState(isScanning)
    val currentIsExternalPaused by rememberUpdatedState(isExternalPaused)

    // 👇 Sirf Beep ke liye ToneGenerator (Vibration Removed)
    val toneGen = remember { ToneGenerator(AudioManager.STREAM_MUSIC, 100) }

    val barcodeScanner = remember {
        BarcodeScannerOptions.Builder()
            .setBarcodeFormats(
                Barcode.FORMAT_CODE_128,
                Barcode.FORMAT_CODE_39,
                Barcode.FORMAT_EAN_13,
                Barcode.FORMAT_EAN_8,
                Barcode.FORMAT_UPC_A,
                Barcode.FORMAT_UPC_E,
                Barcode.FORMAT_QR_CODE,
                Barcode.FORMAT_DATA_MATRIX,
                Barcode.FORMAT_ITF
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

                cameraProviderFuture.addListener({
                    val cameraProvider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.setSurfaceProvider(previewView.surfaceProvider)
                    }
                    
                    // 👇 HIGH RESOLUTION (1080p) for sharp 1D barcodes
                    val imageAnalysis = ImageAnalysis.Builder()
                        .setTargetResolution(android.util.Size(1920, 1080)) 
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .build()
                    imageAnalysisRef = imageAnalysis

                    imageAnalysis.setAnalyzer(cameraExecutor) { imageProxy ->
                        val mediaImage = imageProxy.image
                        if (mediaImage != null && currentIsScanning && !currentIsExternalPaused) {
                            val image = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
                            
                            barcodeScanner.process(image)
                                .addOnSuccessListener { barcodes ->
                                    if (currentIsScanning && !currentIsExternalPaused) {
                                        // 👇 Filter: Only accept if barcode is in center (ROI) and length > 5
                                        val valid = barcodes.firstOrNull { barcode ->
                                            val raw = barcode.rawValue?.trim() ?: ""
                                            val box = barcode.boundingBox
                                            if (raw.length > 5 && box != null) {
                                                // Check if barcode is near center of the image
                                                val imageCenterX = imageProxy.width / 2
                                                val imageCenterY = imageProxy.height / 2
                                                val boxCenterX = box.centerX()
                                                val boxCenterY = box.centerY()
                                                
                                                val isInCenter = abs(boxCenterX - imageCenterX) < (imageProxy.width * 0.3) &&
                                                                 abs(boxCenterY - imageCenterY) < (imageProxy.height * 0.3)
                                                isInCenter
                                            } else false
                                        }
                                        
                                        if (valid != null) {
                                            isScanning = false
                                            detectedBarcode = valid
                                            
                                            val box = valid.boundingBox
                                            if (box != null && previewView.width > 0) {
                                                mappedRect = mapBoundingBoxToView(
                                                    box = box,
                                                    imageWidth = imageProxy.width,
                                                    imageHeight = imageProxy.height,
                                                    rotationDegrees = imageProxy.imageInfo.rotationDegrees,
                                                    viewWidth = previewView.width.toFloat(),
                                                    viewHeight = previewView.height.toFloat()
                                                )
                                            }
                                            
                                            if (box != null) {
                                                try {
                                                    val fullBitmap = imageProxy.toBitmap()
                                                    val matrix = Matrix().apply { postRotate(imageProxy.imageInfo.rotationDegrees.toFloat()) }
                                                    val rotatedBitmap = Bitmap.createBitmap(fullBitmap, 0, 0, fullBitmap.width, fullBitmap.height, matrix, true)
                                                    
                                                    val l = box.left.coerceIn(0, rotatedBitmap.width - 1)
                                                    val t = box.top.coerceIn(0, rotatedBitmap.height - 1)
                                                    val r = box.right.coerceIn(1, rotatedBitmap.width)
                                                    val b = box.bottom.coerceIn(1, rotatedBitmap.height)
                                                    
                                                    if (r > l && b > t) {
                                                        val cropped = Bitmap.createBitmap(rotatedBitmap, l, t, r - l, b - t)
                                                        croppedImageBitmap = cropped.asImageBitmap()
                                                    }
                                                } catch (e: Exception) {
                                                    e.printStackTrace()
                                                }
                                            }

                                            // 👇 Beep Sound (Professional PIP sound)
                                            toneGen.startTone(ToneGenerator.TONE_SUP_PIP, 100)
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

                        // 👇 AUTO FOCUS ON CENTER BOX
                        previewView.post {
                            val point = previewView.meteringPointFactory.createPoint(
                                previewView.width / 2f,
                                previewView.height / 2f
                            )
                            val action = FocusMeteringAction.Builder(
                                point,
                                FocusMeteringAction.FLAG_AF or FocusMeteringAction.FLAG_AE
                            ).setAutoCancelDuration(3, TimeUnit.SECONDS).build()
                            camera.cameraControl.startFocusAndMetering(action)
                        }

                        // Manual Tap to Focus anywhere (optional)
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

        Canvas(modifier = Modifier.fillMaxSize()) {
            val boxWidth = size.width * 0.75f
            val boxHeight = size.width * 0.75f
            val left = (size.width - boxWidth) / 2
            val top = (size.height - boxHeight) / 2

            val darkColor = Color.Black.copy(alpha = 0.5f)

            if (isScanning) {
                drawRect(darkColor, size = Size(size.width, top))
                drawRect(darkColor, topLeft = Offset(0f, top + boxHeight), size = Size(size.width, size.height - top - boxHeight))
                drawRect(darkColor, topLeft = Offset(0f, top), size = Size(left, boxHeight))
                drawRect(darkColor, topLeft = Offset(left + boxWidth, top), size = Size(size.width - left - boxWidth, boxHeight))

                val cornerLen = 40.dp.toPx()
                val strokeW = 4.dp.toPx()
                val color = Color.White

                drawLine(color, Offset(left, top), Offset(left + cornerLen, top), strokeW)
                drawLine(color, Offset(left, top), Offset(left, top + cornerLen), strokeW)
                drawLine(color, Offset(left + boxWidth, top), Offset(left + boxWidth - cornerLen, top), strokeW)
                drawLine(color, Offset(left + boxWidth, top), Offset(left + boxWidth, top + cornerLen), strokeW)
                drawLine(color, Offset(left, top + boxHeight), Offset(left + cornerLen, top + boxHeight), strokeW)
                drawLine(color, Offset(left, top + boxHeight), Offset(left, top + boxHeight - cornerLen), strokeW)
                drawLine(color, Offset(left + boxWidth, top + boxHeight), Offset(left + boxWidth - cornerLen, top + boxHeight), strokeW)
                drawLine(color, Offset(left + boxWidth, top + boxHeight), Offset(left + boxWidth, top + boxHeight - cornerLen), strokeW)

                val lineY = top + (boxHeight * scanLineY)
                drawLine(Color.White.copy(alpha = 0.5f), start = Offset(left, lineY), end = Offset(left + boxWidth, lineY), strokeWidth = 2.dp.toPx())
            } else {
                mappedRect?.let { rect ->
                    croppedImageBitmap?.let { img ->
                        drawImage(
                            image = img,
                            dstOffset = IntOffset(rect.left.toInt(), rect.top.toInt()),
                            dstSize = IntSize(rect.width.toInt(), rect.height.toInt())
                        )
                    }
                    drawRoundRect(
                        color = Color(0xFF4CAF50),
                        topLeft = Offset(rect.left, rect.top),
                        size = Size(rect.width, rect.height),
                        cornerRadius = CornerRadius(12.dp.toPx()),
                        style = Stroke(width = 4.dp.toPx())
                    )
                }
            }
        }

        IconButton(
            onClick = onBack,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(16.dp)
                .background(Color.Black.copy(alpha = 0.5f), shape = CircleShape)
        ) {
            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
        }

        if (!isScanning && detectedBarcode != null) {
            Card(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(24.dp)
                    .fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = detectedBarcode!!.formatName(),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = detectedBarcode!!.rawValue ?: "",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.height(20.dp))
                    
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        if (isContinuousMode) {
                            TextButton(onClick = { onBack() }) {
                                Text("Finish")
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Button(
                                onClick = {
                                    onScanned(detectedBarcode!!.rawValue ?: "")
                                    detectedBarcode = null
                                    mappedRect = null
                                    croppedImageBitmap = null
                                    isScanning = true
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50))
                            ) {
                                Text("Save & Add Next", color = Color.White)
                            }
                        } else {
                            TextButton(
                                onClick = {
                                    detectedBarcode = null
                                    mappedRect = null
                                    croppedImageBitmap = null
                                    isScanning = true
                                }
                            ) {
                                Text("Rescan")
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Button(
                                onClick = {
                                    imageAnalysisRef?.clearAnalyzer()
                                    onScanned(detectedBarcode!!.rawValue ?: "")
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF4CAF50))
                            ) {
                                Text("OK, Use This", color = Color.White)
                            }
                        }
                    }
                }
            }
        }

        if (isScanning) {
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
            toneGen.release()
        }
    }
}

private fun mapBoundingBoxToView(
    box: Rect,
    imageWidth: Int,
    imageHeight: Int,
    rotationDegrees: Int,
    viewWidth: Float,
    viewHeight: Float
): androidx.compose.ui.geometry.Rect? {
    if (viewWidth <= 0f || viewHeight <= 0f) return null

    val isRotated = rotationDegrees == 90 || rotationDegrees == 270
    val rotatedWidth = if (isRotated) imageHeight.toFloat() else imageWidth.toFloat()
    val rotatedHeight = if (isRotated) imageWidth.toFloat() else imageHeight.toFloat()

    val scale = max(viewWidth / rotatedWidth, viewHeight / rotatedHeight)
    val offsetX = (rotatedWidth * scale - viewWidth) / 2f
    val offsetY = (rotatedHeight * scale - viewHeight) / 2f

    val left = box.left * scale - offsetX
    val top = box.top * scale - offsetY
    val right = box.right * scale - offsetX
    val bottom = box.bottom * scale - offsetY

    return androidx.compose.ui.geometry.Rect(left, top, right, bottom)
}

private fun Barcode.formatName(): String = when (format) {
    Barcode.FORMAT_CODE_128 -> "CODE_128"
    Barcode.FORMAT_CODE_39 -> "CODE_39"
    Barcode.FORMAT_EAN_13 -> "EAN_13"
    Barcode.FORMAT_EAN_8 -> "EAN_8"
    Barcode.FORMAT_UPC_A -> "UPC_A"
    Barcode.FORMAT_UPC_E -> "UPC_E"
    Barcode.FORMAT_QR_CODE -> "QR_CODE"
    Barcode.FORMAT_DATA_MATRIX -> "DATA_MATRIX"
    Barcode.FORMAT_ITF -> "ITF"
    else -> "OTHER (${format})"
}
