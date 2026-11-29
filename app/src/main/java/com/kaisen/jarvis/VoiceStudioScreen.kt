package com.kaisen.jarvis

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

private val VoicePanel = Color(0xFF121722)
private val VoiceAccent = Color(0xFF91A7FF)
private val VoiceMuted = Color(0xFF9AA4B5)

class VoicePreferenceStore(context: Context) {
    private val prefs = context.getSharedPreferences("jarvis_voice_preferences", Context.MODE_PRIVATE)
    fun selectedVoiceName(): String? = prefs.getString("selected_voice_name", null)
    fun setSelectedVoiceName(name: String?) {
        prefs.edit().putString("selected_voice_name", name).apply()
    }
    fun sampleUri(): String? = prefs.getString("custom_voice_sample_uri", null)
    fun setSampleUri(uri: String?) {
        prefs.edit().putString("custom_voice_sample_uri", uri).apply()
    }
}

@Composable
fun VoiceStudioCard() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val store = remember(context) { VoicePreferenceStore(context) }
    var ready by remember { mutableStateOf(false) }
    var voices by remember { mutableStateOf<List<Voice>>(emptyList()) }
    var selected by remember { mutableStateOf(store.selectedVoiceName()) }
    var sampleUri by remember { mutableStateOf(store.sampleUri()) }
    var showPicker by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    val tts = remember(context) {
        TextToSpeech(context) { result ->
            ready = result == TextToSpeech.SUCCESS
        }
    }
    DisposableEffect(tts) {
        onDispose {
            tts.stop()
            tts.shutdown()
        }
    }
    LaunchedEffect(ready) {
        if (ready) {
            voices = tts.voices.orEmpty().sortedBy { "${it.locale.displayName} ${it.name}" }
            selected?.let { name -> voices.firstOrNull { it.name == name }?.let { tts.voice = it } }
        }
    }
    val samplePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                sampleUri = uri.toString()
                store.setSampleUri(sampleUri)
                status = "Audio sample selected on this device. It has not been uploaded or used to clone a voice."
            }.onFailure {
                status = "Could not keep access to that audio file."
            }
        }
    }

    Card(colors = CardDefaults.cardColors(containerColor = VoicePanel), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.padding(15.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Voice Studio", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text("Offline voice engines supported through Android", color = VoiceMuted, fontSize = 11.sp)
                }
                Icon(Icons.Default.RecordVoiceOver, null, tint = VoiceAccent)
            }
            val current = voices.firstOrNull { it.name == selected }
            Text(current?.let { "${it.locale.displayName} • ${it.name}" } ?: "System default voice",
                color = Color.White, fontSize = 12.sp)
            Text(
                "Kokoro integration is planned but is not bundled in this build yet. This screen currently previews voices provided by Android. The guide below is a developer reference, not an installable speech engine.",
                color = VoiceMuted, fontSize = 11.sp, lineHeight = 16.sp
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        runCatching {
                            val ttsIntent = Intent("com.android.settings.TTS_SETTINGS")
                            if (ttsIntent.resolveActivity(context.packageManager) != null) {
                                context.startActivity(ttsIntent)
                            } else {
                                context.startActivity(Intent(Settings.ACTION_SETTINGS))
                            }
                        }.onFailure { status = "Could not open Android speech settings." }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.Settings, null)
                    Spacer(Modifier.width(5.dp))
                    Text("Speech settings")
                }
                OutlinedButton(
                    onClick = {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://k2-fsa.github.io/sherpa/onnx/tts/all/Chinese-English/kokoro-multi-lang-v1_0.html")))
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Default.OpenInNew, null)
                    Spacer(Modifier.width(5.dp))
                    Text("Kokoro guide")
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { showPicker = true }, enabled = ready, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.Tune, null)
                    Spacer(Modifier.width(5.dp))
                    Text("Choose voice")
                }
                Button(onClick = {
                    if (ready) {
                        selected?.let { name -> voices.firstOrNull { it.name == name }?.let { tts.voice = it } }
                        tts.speak("Hello. This is your selected JARVIS voice.", TextToSpeech.QUEUE_FLUSH, null, "jarvis_voice_preview")
                    }
                }, enabled = ready, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Default.PlayArrow, null)
                    Spacer(Modifier.width(5.dp))
                    Text("Preview")
                }
            }
            Divider(color = VoiceMuted.copy(alpha = .25f))
            Text("Use your own voice sample", color = Color.White, fontWeight = FontWeight.Medium, fontSize = 13.sp)
            Text("Select an audio file to keep a local reference. This build does not upload it or clone it. A compatible voice provider and secure consent flow are required before custom voice generation can be enabled.",
                color = VoiceMuted, fontSize = 11.sp, lineHeight = 16.sp)
            OutlinedButton(onClick = { samplePicker.launch(arrayOf("audio/*")) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.AudioFile, null)
                Spacer(Modifier.width(7.dp))
                Text(if (sampleUri == null) "Choose audio sample" else "Replace audio sample")
            }
            if (sampleUri != null) {
                Text("A local sample is selected.", color = VoiceMuted, fontSize = 10.sp)
                TextButton(onClick = {
                    sampleUri = null
                    store.setSampleUri(null)
                    status = "Local sample reference cleared."
                }) { Text("Remove sample") }
            }
            if (status.isNotBlank()) Text(status, color = VoiceMuted, fontSize = 10.sp)
            Text("Only voices installed on this Android device can be used right now. Voice-cloning services may have additional age, consent and usage requirements.",
                color = VoiceMuted, fontSize = 10.sp, lineHeight = 15.sp)
        }
    }

    if (showPicker) {
        AlertDialog(
            onDismissRequest = { showPicker = false },
            title = { Text("Available voices") },
            text = {
                if (voices.isEmpty()) {
                    Text("No installed voices were found. Install a text-to-speech voice in Android settings.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        TextButton(onClick = {
                            selected = null
                            store.setSelectedVoiceName(null)
                            showPicker = false
                        }, modifier = Modifier.fillMaxWidth()) {
                            Text("System default", modifier = Modifier.weight(1f))
                            if (selected == null) Icon(Icons.Default.Check, null)
                        }
                        voices.take(80).forEach { voice ->
                            TextButton(onClick = {
                                selected = voice.name
                                store.setSelectedVoiceName(voice.name)
                                showPicker = false
                            }, modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.weight(1f)) {
                                    Text(voice.locale.displayName, color = Color.White)
                                    Text(voice.name, color = VoiceMuted, fontSize = 9.sp)
                                }
                                if (selected == voice.name) Icon(Icons.Default.Check, null)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showPicker = false }) { Text("Close") } },
            containerColor = VoicePanel
        )
    }
}
