package com.kaisen.jarvis

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.projection.MediaProjectionManager
import android.provider.Settings
import android.text.TextUtils
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import java.io.File
import java.util.UUID

private val CBG = Color(0xFF050A13)
private val CCARD = Color(0xFF0D1726)
private val CTEXT = Color(0xFFEAF7FF)
private val CMUTED = Color(0xFF8CA8BD)
private val CBLUE = Color(0xFF27C8FF)

@Composable
fun ScreenControlScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = remember(context) {
        context.getSharedPreferences(ScreenCaptureService.PREFS_NAME, Context.MODE_PRIVATE)
    }
    var accessibilityEnabled by remember { mutableStateOf(accessibilityIsEnabled(context)) }
    var actionToApprove by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf("Screen sharing is off.") }
    var captureRequestId by remember { mutableStateOf<String?>(null) }
    var path by remember { mutableStateOf(prefs.getString(ScreenCaptureService.KEY_LAST_CAPTURE, null)) }
    var capturedAt by remember {
        mutableLongStateOf(prefs.getLong(ScreenCaptureService.KEY_LAST_CAPTURE_TIME, 0L))
    }
    var bitmap by remember(path) {
        mutableStateOf(path?.let { runCatching { BitmapFactory.decodeFile(it) }.getOrNull() })
    }

    val screenConsent = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK && result.data != null) {
            val requestId = UUID.randomUUID().toString()
            val prepared = prefs.edit()
                .putString(ScreenCaptureService.KEY_REQUEST_ID, requestId)
                .putString(ScreenCaptureService.KEY_STATUS, ScreenCaptureService.STATUS_CAPTURING)
                .remove(ScreenCaptureService.KEY_ERROR)
                .commit()
            if (!prepared) {
                message = "Could not prepare screen capture. Please try again."
            } else {
                val intent = Intent(context, ScreenCaptureService::class.java).apply {
                    action = ScreenCaptureService.ACTION_CAPTURE
                    putExtra(ScreenCaptureService.EXTRA_CODE, result.resultCode)
                    putExtra(ScreenCaptureService.EXTRA_DATA, result.data)
                    putExtra(ScreenCaptureService.EXTRA_REQUEST_ID, requestId)
                }
                runCatching { ContextCompat.startForegroundService(context, intent) }
                    .onSuccess {
                        captureRequestId = requestId
                        message = "Approved. Capturing one screen image…"
                    }
                    .onFailure { error ->
                        val detail = error.message?.take(160) ?: "Please try again."
                        prefs.edit().putString(ScreenCaptureService.KEY_STATUS, ScreenCaptureService.STATUS_FAILED)
                            .putString(ScreenCaptureService.KEY_ERROR, "Could not start screen capture: $detail")
                            .apply()
                        message = "Could not start screen capture: $detail"
                    }
            }
        } else {
            message = "Screen capture cancelled."
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            accessibilityEnabled = accessibilityIsEnabled(context)
            val requestId = captureRequestId
            if (requestId != null && prefs.getString(ScreenCaptureService.KEY_REQUEST_ID, null) == requestId) {
                when (prefs.getString(ScreenCaptureService.KEY_STATUS, null)) {
                    ScreenCaptureService.STATUS_COMPLETE -> {
                        path = prefs.getString(ScreenCaptureService.KEY_LAST_CAPTURE, null)
                        capturedAt = prefs.getLong(ScreenCaptureService.KEY_LAST_CAPTURE_TIME, 0L)
                        bitmap = path?.let { runCatching { BitmapFactory.decodeFile(it) }.getOrNull() }
                        message = "Screenshot saved privately on this phone."
                        captureRequestId = null
                    }
                    ScreenCaptureService.STATUS_FAILED -> {
                        message = prefs.getString(ScreenCaptureService.KEY_ERROR, null)
                            ?: "Screen capture failed. Please try again."
                        captureRequestId = null
                    }
                }
            }
            delay(500)
        }
    }

    Column(
        modifier.fillMaxSize().background(CBG).verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text("JARVIS CONTROL", color = CTEXT, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Text("Screen awareness and basic navigation with Android permissions", color = CMUTED, fontSize = 12.sp)

        Card(colors = CardDefaults.cardColors(containerColor = CCARD), shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("SCREEN AWARENESS", color = CTEXT, fontWeight = FontWeight.Bold)
                Text("Android asks for permission each time. JARVIS captures one screenshot, stores it in app-private storage, and does not upload or continuously record it.", color = CMUTED, fontSize = 11.sp)
                Button(onClick = {
                    val manager = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                    screenConsent.launch(manager.createScreenCaptureIntent())
                }, modifier = Modifier.fillMaxWidth()) { Text("Share screen once") }
                Text(message, color = CBLUE, fontSize = 11.sp)
                bitmap?.let { shot ->
                    Image(shot.asImageBitmap(), contentDescription = "Last locally captured screen", modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp))
                    OutlinedButton(onClick = {
                        path?.let { File(it).delete() }
                        prefs.edit().remove(ScreenCaptureService.KEY_LAST_CAPTURE)
                            .remove(ScreenCaptureService.KEY_LAST_CAPTURE_TIME).apply()
                        path = null
                        bitmap = null
                        capturedAt = 0L
                        message = "Screenshot deleted from this app."
                    }, modifier = Modifier.fillMaxWidth()) { Text("Delete screenshot") }
                }
            }
        }

        Card(colors = CardDefaults.cardColors(containerColor = CCARD), shape = RoundedCornerShape(18.dp)) {
            Column(Modifier.fillMaxWidth().padding(15.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text("BASIC APP NAVIGATION", color = CTEXT, fontWeight = FontWeight.Bold)
                Text(if (accessibilityEnabled) "Accessibility permission enabled" else "Accessibility permission not enabled",
                    color = if (accessibilityEnabled) Color(0xFF8AF2CE) else CMUTED, fontSize = 11.sp)
                Text("Enable JARVIS in Android Accessibility settings. It cannot read screen content, inspect passwords, tap buttons or swipe. Each navigation action requires confirmation.", color = CMUTED, fontSize = 11.sp)
                OutlinedButton(onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Open Accessibility Settings")
                }
                val actions = listOf(
                    "Back" to JarvisAccessibilityService.BACK,
                    "Home" to JarvisAccessibilityService.HOME,
                    "Notifications" to JarvisAccessibilityService.NOTIFICATIONS,
                    "Quick Settings" to JarvisAccessibilityService.QUICK_SETTINGS
                )
                actions.forEach { pair ->
                    OutlinedButton(onClick = { actionToApprove = pair.second }, enabled = accessibilityEnabled, modifier = Modifier.fillMaxWidth()) {
                        Text(pair.first)
                    }
                }
            }
        }
        Text("These are limited Android navigation controls, not unrestricted control of other apps.", color = CMUTED, fontSize = 10.sp)
    }

    actionToApprove?.let { action ->
        val label = when (action) {
            JarvisAccessibilityService.BACK -> "Back"
            JarvisAccessibilityService.HOME -> "Home"
            JarvisAccessibilityService.NOTIFICATIONS -> "Notifications"
            else -> "Quick Settings"
        }
        AlertDialog(
            onDismissRequest = { actionToApprove = null },
            title = { Text("Approve action?") },
            text = { Text("Allow JARVIS to perform the Android " + label + " action now?") },
            confirmButton = {
                TextButton(onClick = {
                    message = if (JarvisAccessibilityService.approved(action)) "Performed: " + label else "Action unavailable. Check Accessibility settings."
                    actionToApprove = null
                }) { Text("Approve once") }
            },
            dismissButton = { TextButton(onClick = { actionToApprove = null }) { Text("Cancel") } }
        )
    }
}

private fun accessibilityIsEnabled(context: Context): Boolean {
    val expected = context.packageName + "/" + JarvisAccessibilityService::class.java.name
    val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
    val splitter = TextUtils.SimpleStringSplitter(':')
    splitter.setString(enabled)
    while (splitter.hasNext()) {
        if (splitter.next().equals(expected, ignoreCase = true)) return true
    }
    return false
}
