package com.kaisen.jarvis

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

private val VisionBg = Color(0xFF050A13)
private val VisionPanel = Color(0xFF0D1726)
private val VisionBlue = Color(0xFF27C8FF)
private val VisionText = Color(0xFFEAF7FF)
private val VisionMuted = Color(0xFF8CA8BD)

@Composable
fun VisionScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var cameraGranted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permissionRequest = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { cameraGranted = it }
    var labels by remember { mutableStateOf(emptyList<String>()) }
    var cameraError by remember { mutableStateOf("") }
    var searchText by remember { mutableStateOf("") }
    val labeler = remember { ImageLabeling.getClient(ImageLabelerOptions.DEFAULT_OPTIONS) }
    val analyzerExecutor = remember { Executors.newSingleThreadExecutor() }
    val lastAnalyzed = remember { AtomicLong(0L) }
    var provider by remember { mutableStateOf<ProcessCameraProvider?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            provider?.unbindAll()
            labeler.close()
            analyzerExecutor.shutdown()
        }
    }

    LazyColumn(
        modifier.fillMaxSize().background(VisionBg).padding(horizontal = 16.dp),
        contentPadding = PaddingValues(top = 18.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text("JARVIS VISION", color = VisionText, fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
            Text("Live camera • On-device object labels • Web search", color = VisionMuted, fontSize = 12.sp)
        }
        item {
            Surface(color = VisionPanel, shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.CameraAlt, null, tint = VisionBlue)
                        Spacer(Modifier.width(8.dp))
                        Text("LIVE CAMERA", color = VisionText, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                        Spacer(Modifier.weight(1f))
                        Text(if (cameraGranted) "ACTIVE WHEN OPEN" else "PERMISSION NEEDED", color = VisionMuted, fontSize = 9.sp)
                    }
                    if (!cameraGranted) {
                        Text("Camera starts only after you grant permission and open this screen. Video is processed on this device.", color = VisionMuted, fontSize = 11.sp)
                        Button(onClick = { permissionRequest.launch(Manifest.permission.CAMERA) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Allow camera")
                        }
                    } else {
                        AndroidView(
                            modifier = Modifier.fillMaxWidth().height(250.dp),
                            factory = { ctx ->
                                PreviewView(ctx).also { view ->
                                    view.scaleType = PreviewView.ScaleType.FILL_CENTER
                                    val future = ProcessCameraProvider.getInstance(ctx)
                                    future.addListener({
                                        runCatching {
                                            val cameraProvider = future.get()
                                            provider = cameraProvider
                                            val preview = Preview.Builder().build().also { it.setSurfaceProvider(view.surfaceProvider) }
                                            val analysis = ImageAnalysis.Builder()
                                                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                                .build()
                                            analysis.setAnalyzer(analyzerExecutor) { imageProxy ->
                                                val now = System.currentTimeMillis()
                                                val mediaImage = imageProxy.image
                                                if (mediaImage == null || now - lastAnalyzed.get() < 900L) {
                                                    imageProxy.close()
                                                } else {
                                                    lastAnalyzed.set(now)
                                                    val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
                                                    labeler.process(inputImage)
                                                        .addOnSuccessListener { result ->
                                                            labels = result.sortedByDescending { it.confidence }.take(4)
                                                                .map { "${it.text} • ${(it.confidence * 100).toInt()}%" }
                                                        }
                                                        .addOnFailureListener { cameraError = "Visual analysis is temporarily unavailable." }
                                                        .addOnCompleteListener { imageProxy.close() }
                                                }
                                            }
                                            cameraProvider.unbindAll()
                                            cameraProvider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                                        }.onFailure { cameraError = it.message ?: "Camera could not start." }
                                    }, ContextCompat.getMainExecutor(ctx))
                                }
                            }
                        )
                        if (cameraError.isNotBlank()) Text(cameraError, color = Color(0xFFFF9A9A), fontSize = 11.sp)
                        Text("LIVE OBJECT LABELS", color = VisionMuted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                        if (labels.isEmpty()) {
                            Text("Point the camera at an object. Labels will appear here.", color = VisionMuted, fontSize = 11.sp)
                        } else {
                            labels.forEach { label ->
                                Text("•  $label", color = VisionText, fontSize = 12.sp)
                            }
                        }
                        Text("Recognition runs on-device. No camera frames are uploaded. Labels can be inaccurate; this does not identify people.", color = VisionMuted, fontSize = 10.sp)
                    }
                }
            }
        }
        item {
            Surface(color = VisionPanel, shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Language, null, tint = VisionBlue)
                        Spacer(Modifier.width(8.dp))
                        Text("WEB SEARCH", color = VisionText, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    OutlinedTextField(
                        value = searchText,
                        onValueChange = { searchText = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Search the web") },
                        singleLine = true
                    )
                    Button(
                        onClick = {
                            val query = Uri.encode(searchText.trim())
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$query")))
                        },
                        enabled = searchText.isNotBlank(),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Search in browser") }
                    Text("Search opens your chosen browser. Review results before taking action.", color = VisionMuted, fontSize = 10.sp)
                }
            }
        }
        item {
            Surface(color = VisionPanel, shape = RoundedCornerShape(18.dp)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Settings, null, tint = VisionBlue)
                        Spacer(Modifier.width(8.dp))
                        Text("PHONE SHORTCUT", color = VisionText, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = { context.startActivity(Intent(Settings.ACTION_SETTINGS)) },
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Open Android Settings") }
                    Text("JARVIS only opens system screens after you tap a shortcut. It does not silently control other apps.", color = VisionMuted, fontSize = 10.sp)
                }
            }
        }
    }
}
