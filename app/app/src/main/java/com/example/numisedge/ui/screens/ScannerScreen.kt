package com.example.numisedge.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraControl
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.example.numisedge.cv.OpenCvBridge
import java.util.concurrent.Executors
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.style.TextAlign

enum class ScanPhase {
    OBVERSE,
    REVERSE,
    CONFIRMING,
    AUDITING
}

@Composable
fun ScannerScreen(
    onCoinDetected: (Bitmap, Bitmap, Float) -> Unit,
    onStatusUpdate: ((String) -> Unit) -> Unit = {},
    modifier: Modifier = Modifier
) {
    // inputYear and inputMintMark removed — LLM auto-identifies from image
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var scanPhase by remember { mutableStateOf(ScanPhase.OBVERSE) }
    var obverseBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var reverseBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var latestFrame by remember { mutableStateOf<Bitmap?>(null) }
    var latestScore by remember { mutableStateOf(0f) }

    var zoomRatio by remember { mutableStateOf(1.0f) }

    var cameraControlState by remember { mutableStateOf<CameraControl?>(null) }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        )
    }

    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { granted ->
            hasCameraPermission = granted
        }
    )

    LaunchedEffect(key1 = true) {
        if (!hasCameraPermission) {
            launcher.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(zoomRatio, cameraControlState) {
        cameraControlState?.setZoomRatio(zoomRatio)
    }

    if (!hasCameraPermission) {
        Box(
            modifier = modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = "Camera permission is required to scan coins.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(bottom = 16.dp)
                )
                Button(onClick = { launcher.launch(Manifest.permission.CAMERA) }) {
                    Text("Grant Permission")
                }
            }
        }
        return
    }

    val previewView = remember { PreviewView(context) }
    var processingFrame by remember { mutableStateOf(false) }
    var verificationStatus by remember {
        mutableStateOf("Align front (Obverse) side of the coin")
    }

    // Allow Navigation.kt to push live status updates into this screen's state
    LaunchedEffect(Unit) {
        onStatusUpdate { msg -> verificationStatus = msg }
    }

    LaunchedEffect(previewView, scanPhase) {
        // If we are in auditing or confirming, do not bind/process camera frames
        if (scanPhase == ScanPhase.AUDITING || scanPhase == ScanPhase.CONFIRMING) return@LaunchedEffect

        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val cameraExecutor = Executors.newSingleThreadExecutor()

        cameraProviderFuture.addListener({
            val cameraProvider = cameraProviderFuture.get()

            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }

            val imageAnalysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()

            imageAnalysis.setAnalyzer(cameraExecutor) { imageProxy ->
                if (!processingFrame) {
                    processingFrame = true
                    
                    val bitmap = imageProxy.toBitmap()
                    if (bitmap != null) {
                        val result = OpenCvBridge.processCoinFrame(bitmap)
                        latestFrame = result.processedBitmap ?: bitmap
                        latestScore = result.anomalyScore

                        if (result.isCleanCircle) {
                            verificationStatus = if (scanPhase == ScanPhase.OBVERSE) {
                                "Front side aligned! Tap shutter to capture."
                            } else {
                                "Back side aligned! Tap shutter to audit."
                            }
                        } else {
                            verificationStatus = if (scanPhase == ScanPhase.OBVERSE) {
                                "Align the Obverse (Front) side within guide"
                            } else {
                                "Align the Reverse (Back) side within guide"
                            }
                        }
                    }
                    processingFrame = false
                }
                imageProxy.close()
            }

            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

            try {
                cameraProvider.unbindAll()
                val camera = cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    cameraSelector,
                    preview,
                    imageAnalysis
                )

                cameraControlState = camera.cameraControl

                val factory = previewView.meteringPointFactory
                val point = factory.createPoint(previewView.width / 2f, previewView.height / 2f)
                val action = FocusMeteringAction.Builder(point).build()
                camera.cameraControl.startFocusAndMetering(action)

            } catch (e: Exception) {
                e.printStackTrace()
            }
        }, ContextCompat.getMainExecutor(context))
    }

    if (scanPhase == ScanPhase.AUDITING) {
        // Full-screen Gemma Auditing loading UI
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color(0xFF0F172A)),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.padding(24.dp)
            ) {
                Text(
                    text = "GEMMA EDGE AUDIT IN PROGRESS",
                    color = Color(0xFF00E5FF),
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    letterSpacing = 1.sp
                )
                
                Spacer(modifier = Modifier.height(32.dp))

                // Display captured cropped coin obverse & reverse side thumbnails
                Row(
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    obverseBitmap?.let {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(100.dp)
                                    .clip(CircleShape)
                                    .background(Color.DarkGray)
                            ) {
                                androidx.compose.foundation.Image(
                                    bitmap = it.asImageBitmap(),
                                    contentDescription = "Obverse Side",
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Obverse (Front)", color = Color.LightGray, fontSize = 12.sp)
                        }
                    }

                    reverseBitmap?.let {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(100.dp)
                                    .clip(CircleShape)
                                    .background(Color.DarkGray)
                            ) {
                                androidx.compose.foundation.Image(
                                    bitmap = it.asImageBitmap(),
                                    contentDescription = "Reverse Side",
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Reverse (Back)", color = Color.LightGray, fontSize = 12.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(48.dp))

                CircularProgressIndicator(
                    color = Color(0xFF00E5FF),
                    strokeWidth = 4.dp,
                    modifier = Modifier.size(56.dp)
                )

                Spacer(modifier = Modifier.height(24.dp))

                // Shows live step updates: "Step 1 of 2 — Identifying coin..." etc.
                Text(
                    text = verificationStatus.ifBlank { "Running AI pipeline..." },
                    color = Color.White,
                    fontSize = 14.sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Gemma Edge · On-device · Private",
                    color = Color(0xFF94A3B8),
                    fontSize = 11.sp,
                    letterSpacing = 0.5.sp
                )
            }
        }
    } else if (scanPhase == ScanPhase.CONFIRMING) {
        // Clean confirmation screen — no user input, LLM will auto-identify the coin
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(Color(0xFF0F172A).copy(alpha = 0.97f)),
            contentAlignment = Alignment.Center
        ) {
            Card(
                modifier = Modifier
                    .fillMaxWidth(0.9f)
                    .border(1.dp, Color(0xFF00E5FF).copy(alpha = 0.3f), RoundedCornerShape(24.dp)),
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF1E293B))
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "COIN CAPTURED",
                        color = Color(0xFF00E5FF),
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 18.sp,
                        letterSpacing = 2.sp
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Gemma Edge AI will automatically identify the coin type, year, and mintmark from the images.",
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp,
                        textAlign = TextAlign.Center
                    )

                    Spacer(modifier = Modifier.height(24.dp))

                    // Captured thumbnails row — enhanced previews
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        obverseBitmap?.let {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    modifier = Modifier
                                        .size(100.dp)
                                        .clip(CircleShape)
                                        .border(2.dp, Color(0xFF00E5FF).copy(alpha = 0.5f), CircleShape)
                                ) {
                                    androidx.compose.foundation.Image(
                                        bitmap = it.asImageBitmap(),
                                        contentDescription = "Obverse",
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "OBVERSE",
                                    color = Color(0xFF00E5FF),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp
                                )
                            }
                        }
                        reverseBitmap?.let {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Box(
                                    modifier = Modifier
                                        .size(100.dp)
                                        .clip(CircleShape)
                                        .border(2.dp, Color(0xFFFFAB40).copy(alpha = 0.5f), CircleShape)
                                ) {
                                    androidx.compose.foundation.Image(
                                        bitmap = it.asImageBitmap(),
                                        contentDescription = "Reverse",
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "REVERSE",
                                    color = Color(0xFFFFAB40),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // AI badge
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF00E5FF).copy(alpha = 0.08f))
                            .border(1.dp, Color(0xFF00E5FF).copy(alpha = 0.2f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("✦", color = Color(0xFF00E5FF), fontSize = 10.sp)
                        Text(
                            text = "AI will analyze & enhance images as needed",
                            color = Color(0xFF94A3B8),
                            fontSize = 11.sp
                        )
                    }

                    Spacer(modifier = Modifier.height(28.dp))

                    // Action buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Button(
                            onClick = {
                                scanPhase = ScanPhase.OBVERSE
                                obverseBitmap = null
                                reverseBitmap = null
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color.White.copy(alpha = 0.08f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(52.dp)
                                .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(12.dp))
                        ) {
                            Text("Retake", color = Color.White, fontWeight = FontWeight.Bold)
                        }

                        Button(
                            onClick = {
                                scanPhase = ScanPhase.AUDITING
                                onCoinDetected(
                                    obverseBitmap!!,
                                    reverseBitmap!!,
                                    latestScore
                                )
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF00E5FF)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1.5f)
                                .height(52.dp)
                        ) {
                            Text("Start Audit  ›", color = Color(0xFF0F172A), fontWeight = FontWeight.Black, fontSize = 15.sp)
                        }
                    }
                }
            }
        }
    } else {
        Box(
            modifier = modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val controller = cameraControlState
                        if (controller != null) {
                            val factory = previewView.meteringPointFactory
                            val point = factory.createPoint(offset.x, offset.y)
                            val action = FocusMeteringAction.Builder(point)
                                .addPoint(point, FocusMeteringAction.FLAG_AF)
                                .setAutoCancelDuration(3, java.util.concurrent.TimeUnit.SECONDS)
                                .build()
                            controller.startFocusAndMetering(action)
                        }
                    }
                }
        ) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )

            // Top overlay to show captured Obverse thumbnail
            if (scanPhase == ScanPhase.REVERSE) {
                obverseBitmap?.let {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(24.dp)
                            .size(80.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.6f))
                            .padding(4.dp)
                            .clip(CircleShape)
                    ) {
                        androidx.compose.foundation.Image(
                            bitmap = it.asImageBitmap(),
                            contentDescription = "Captured Front Side",
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }

            // Overlay: Circular Framing Guide
            Canvas(modifier = Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = size.width.coerceAtMost(size.height) / 3.2f

                drawCircle(
                    color = Color.Black.copy(alpha = 0.5f),
                    radius = radius * 1.5f,
                    center = center,
                    style = Stroke(width = radius)
                )

                drawCircle(
                    color = Color(0xFF00E5FF),
                    radius = radius,
                    center = center,
                    style = Stroke(width = 3.dp.toPx())
                )

                val notchLength = 15.dp.toPx()
                val strokeW = 2.dp.toPx()
                drawLine(
                    color = Color(0xFF00E5FF),
                    start = Offset(center.x - radius, center.y),
                    end = Offset(center.x - radius + notchLength, center.y),
                    strokeWidth = strokeW
                )
                drawLine(
                    color = Color(0xFF00E5FF),
                    start = Offset(center.x + radius, center.y),
                    end = Offset(center.x + radius - notchLength, center.y),
                    strokeWidth = strokeW
                )
                drawLine(
                    color = Color(0xFF00E5FF),
                    start = Offset(center.x, center.y - radius),
                    end = Offset(center.x, center.y - radius + notchLength),
                    strokeWidth = strokeW
                )
                drawLine(
                    color = Color(0xFF00E5FF),
                    start = Offset(center.x, center.y + radius),
                    end = Offset(center.x, center.y + radius - notchLength),
                    strokeWidth = strokeW
                )
            }

            // Floating intuitive guideline label positioned just above the scanning circle
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(y = (-135).dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.7f))
                    .border(1.dp, Color(0xFF00E5FF).copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                    .padding(horizontal = 14.dp, vertical = 7.dp)
            ) {
                Text(
                    text = if (scanPhase == ScanPhase.OBVERSE) "ALIGN COIN FRONT (HEADS)" else "ALIGN COIN BACK (TAILS)",
                    color = Color(0xFF00E5FF),
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    letterSpacing = 1.sp
                )
            }

            // Zoom Selector Floating Row
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 190.dp) // Float above the diagnostics banner
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black.copy(alpha = 0.6f))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                listOf(1.0f, 2.0f, 4.0f).forEach { ratio ->
                    val isSelected = zoomRatio == ratio
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (isSelected) Color(0xFF00E676) else Color.Transparent)
                            .clickable { zoomRatio = ratio }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${ratio.toInt()}x",
                            color = if (isSelected) Color(0xFF0F172A) else Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            // Live Scanning Diagnostics Banner
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.8f))
                    .padding(24.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = if (scanPhase == ScanPhase.OBVERSE) "PHASE 1: OBVERSE (HEADS / FRONT)" else "PHASE 2: REVERSE (TAILS / BACK)",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF00E5FF)
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = verificationStatus,
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White
                    )

                    Spacer(modifier = Modifier.height(16.dp))

                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.2f))
                            .clickable {
                                val capturedFrame = latestFrame
                                if (capturedFrame != null) {
                                    // Store raw frame — Gemma decides whether to enhance via analyzeImageQuality/enhanceAndAnalyze tools
                                    if (scanPhase == ScanPhase.OBVERSE) {
                                        obverseBitmap = capturedFrame
                                        scanPhase = ScanPhase.REVERSE
                                        verificationStatus = "Obverse saved! Now align the back (Reverse) side."
                                     } else {
                                         val obverse = obverseBitmap
                                         if (obverse != null) {
                                             reverseBitmap = capturedFrame
                                             scanPhase = ScanPhase.CONFIRMING
                                         }
                                     }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Canvas(modifier = Modifier.size(56.dp)) {
                            drawCircle(color = Color(0xFF00E5FF))
                        }
                    }
                }
            }
        }
    }
}



