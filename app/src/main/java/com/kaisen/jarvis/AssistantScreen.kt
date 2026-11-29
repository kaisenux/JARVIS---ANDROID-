package com.kaisen.jarvis

import android.content.Context
import android.content.Intent
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import java.util.Locale
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private val APanel = Color(0xFF121722)
private val AAccent = Color(0xFF91A7FF)
private val AMuted = Color(0xFF9AA4B5)
private data class AConfig(val endpoint: String, val model: String, val provider: String = "managed")
internal data class AMessage(val role: String, val content: String)
private data class ToolApprovalUi(
    val call: ProviderToolCall,
    val tool: NormalizedExternalTool,
    val deferred: CompletableDeferred<Boolean>
)

private class AStore(context: Context) {
    private val prefs = context.getSharedPreferences("jarvis_provider_config", Context.MODE_PRIVATE)
    private val alias = "jarvis_provider_key_v1"

    init {
        // Remove legacy direct-provider credentials so they cannot be mistaken for backend tokens.
        if (prefs.contains("cipher") && prefs.getString("provider", "") != "managed") clear()
    }
    fun config() = AConfig(
        prefs.getString("endpoint", "https://YOUR-WORKER.workers.dev/v1") ?: "https://YOUR-WORKER.workers.dev/v1",
        prefs.getString("model", "gpt-4o-mini")?.takeIf { it.isNotBlank() } ?: "gpt-4o-mini",
        "managed"
    )
    fun hasKey() = prefs.contains("cipher") && prefs.contains("iv") && prefs.getString("provider", "") == "managed"

    fun paidApiEnabled(): Boolean = prefs.getBoolean("paid_api_enabled", false)

    fun setPaidApiEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("paid_api_enabled", enabled).apply()
    }

    @Synchronized
    fun reserveApiCall() {
        require(paidApiEnabled()) { "Paid API usage is OFF. Enable it in JARVIS only if you accept provider charges." }
        val today = java.time.LocalDate.now().toString()
        val savedDay = prefs.getString("api_usage_day", "") ?: ""
        val used = if (savedDay == today) prefs.getInt("api_usage_calls", 0) else 0
        require(used < 10) {
            "JARVIS daily API safety limit reached (10 requests). No more paid requests will be sent today."
        }
        prefs.edit().putString("api_usage_day", today).putInt("api_usage_calls", used + 1).apply()
    }

    fun apiCallsToday(): Int {
        val today = java.time.LocalDate.now().toString()
        return if ((prefs.getString("api_usage_day", "") ?: "") == today) prefs.getInt("api_usage_calls", 0) else 0
    }
    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(true).build())
        return gen.generateKey()
    }
    fun save(endpoint: String, model: String, secret: String, provider: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val encrypted = cipher.doFinal(secret.toByteArray(Charsets.UTF_8))
        prefs.edit().putString("endpoint", endpoint).putString("model", model).putString("provider", provider)
            .putString("iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString("cipher", Base64.encodeToString(encrypted, Base64.NO_WRAP)).apply()
    }
    fun secret(): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(prefs.getString("iv", ""), Base64.NO_WRAP)))
        return String(cipher.doFinal(Base64.decode(prefs.getString("cipher", ""), Base64.NO_WRAP)), Charsets.UTF_8)
    }
    fun clear() {
        prefs.edit().clear().apply()
        runCatching { KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.deleteEntry(alias) }
    }
}

private object AClient {
    fun endpoint(raw: String): String {
        val uri = URI(raw.trim())
        require(uri.scheme.equals("https", true)) { "Provider URL must use HTTPS." }
        val host = uri.host?.lowercase() ?: error("Enter a valid provider URL.")
        require(host != "localhost" && !host.endsWith(".localhost") && !host.endsWith(".local")) { "Local endpoints are not supported." }
        require(!host.matches(Regex("(10\\..*|192\\.168\\..*|172\\.(1[6-9]|2[0-9]|3[0-1])\\..*|127\\..*|0\\..*)"))) { "Private network addresses are not supported." }
        require(uri.userInfo == null && uri.query == null && uri.fragment == null) { "Remove credentials, query parameters and fragments from the URL." }
        return raw.trim().trimEnd('/')
    }
    fun send(cfg: AConfig, secret: String, history: List<AMessage>, beforeRequest: () -> Unit): String {
        require(cfg.model.isNotBlank()) { "Set a model ID in provider settings." }
        require(secret.isNotBlank()) { "Add an API key in provider settings." }
        val base = endpoint(cfg.endpoint)
        val target = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
        val arr = JSONArray()
        history.takeLast(8).forEach { arr.put(JSONObject().put("role", it.role).put("content", it.content.take(3000))) }
        val body = JSONObject().put("model", cfg.model).put("messages", arr).put("stream", false).put("max_completion_tokens", 256)
        val conn = (URL(target).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"; connectTimeout = 15000; readTimeout = 60000; doOutput = true
            instanceFollowRedirects = false
            setRequestProperty("Authorization", "Bearer $secret")
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
        }
        try {
            beforeRequest()
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val raw = stream?.bufferedReader()?.use { it.readText().take(1_000_000) } ?: ""
            if (code !in 200..299) {
                val detail = runCatching { JSONObject(raw).optJSONObject("error")?.optString("message") }.getOrNull()
                error(detail?.takeIf { it.isNotBlank() }?.take(250) ?: "Provider returned HTTP $code.")
            }
            return JSONObject(raw).getJSONArray("choices").getJSONObject(0)
                .getJSONObject("message").getString("content").trim()
                .ifBlank { "Provider returned an empty response." }
        } finally { conn.disconnect() }
    }
}


private data class AConversation(val id: String, val title: String, val updated: Long)

private class AHistoryStore(context: Context) {
    private val prefs = context.getSharedPreferences("jarvis_chat_history", Context.MODE_PRIVATE)

    fun list(): List<AConversation> = runCatching {
        val array = JSONArray(prefs.getString("conversations", "[]") ?: "[]")
        (0 until array.length()).map { i ->
            val item = array.getJSONObject(i)
            AConversation(item.getString("id"), item.optString("title", "Chat"), item.optLong("updated"))
        }.sortedByDescending { it.updated }
    }.getOrDefault(emptyList())

    private fun saveList(items: List<AConversation>) {
        val array = JSONArray()
        items.forEach { array.put(JSONObject().put("id", it.id).put("title", it.title).put("updated", it.updated)) }
        prefs.edit().putString("conversations", array.toString()).apply()
    }

    fun ensureDefault(): String {
        list().firstOrNull()?.let { return it.id }
        val id = "chat_" + java.util.UUID.randomUUID().toString()
        val legacy = prefs.getString("messages", null)
        if (!legacy.isNullOrBlank()) prefs.edit().putString("messages_" + id, legacy).remove("messages").apply()
        saveList(listOf(AConversation(id, "Chat 1", System.currentTimeMillis())))
        return id
    }

    fun create(): String {
        val id = "chat_" + java.util.UUID.randomUUID().toString()
        saveList(listOf(AConversation(id, "New chat", System.currentTimeMillis())) + list())
        return id
    }

    fun load(id: String): List<AMessage> = runCatching {
        val array = JSONArray(prefs.getString("messages_" + id, "[]") ?: "[]")
        (0 until array.length()).map { i ->
            val item = array.getJSONObject(i)
            AMessage(item.getString("role"), item.getString("content"))
        }.takeLast(80)
    }.getOrDefault(emptyList())

    fun save(id: String, messages: List<AMessage>) {
        val array = JSONArray()
        messages.takeLast(80).forEach { array.put(JSONObject().put("role", it.role).put("content", it.content.take(12000))) }
        val title = messages.firstOrNull { it.role == "user" }?.content?.take(36)?.ifBlank { "New chat" } ?: "New chat"
        prefs.edit().putString("messages_" + id, array.toString()).apply()
        val current = list().filterNot { it.id == id }
        saveList(listOf(AConversation(id, title, System.currentTimeMillis())) + current)
    }

    fun clear(id: String) { prefs.edit().remove("messages_" + id).apply() }

    fun delete(id: String) {
        prefs.edit().remove("messages_" + id).apply()
        saveList(list().filterNot { it.id == id })
    }
}

@Composable
fun AssistantScreen(modifier: Modifier = Modifier) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val store = remember(context) { AStore(context) }
    val historyStore = remember(context) { AHistoryStore(context) }
    val voiceStore = remember(context) { VoicePreferenceStore(context) }
    val initialConversationId = remember(context) { historyStore.ensureDefault() }
    var activeConversationId by remember { mutableStateOf(initialConversationId) }
    var conversations by remember { mutableStateOf(historyStore.list()) }
    var showConversations by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    var speechError by remember { mutableStateOf("") }
    var ttsReady by remember { mutableStateOf(false) }
    val tts = remember(context) { TextToSpeech(context) { result ->
        ttsReady = result == TextToSpeech.SUCCESS
    } }
    LaunchedEffect(ttsReady, voiceStore.selectedVoiceName()) {
        if (ttsReady) {
            val chosen = voiceStore.selectedVoiceName()?.let { name -> tts.voices?.firstOrNull { it.name == name } }
            if (chosen != null) {
                tts.voice = chosen
            } else {
                val languageStatus = tts.setLanguage(Locale.getDefault())
                if (languageStatus == TextToSpeech.LANG_MISSING_DATA || languageStatus == TextToSpeech.LANG_NOT_SUPPORTED) {
                    ttsReady = false
                }
            }
        }
    }
    DisposableEffect(tts) { onDispose { tts.stop(); tts.shutdown() } }
    var input by remember { mutableStateOf("") }
    val speechInput = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            if (spoken.isNotBlank()) input = listOf(input, spoken).filter { it.isNotBlank() }.joinToString(" ")
        }
    }
    var cfg by remember { mutableStateOf(store.config()) }
    var connected by remember { mutableStateOf(store.hasKey()) }
    val qwenFiles = remember(context) { QwenModelFiles(context) }
    var localEngine by remember { mutableStateOf<LocalQwenEngine?>(null) }
    var localModelReady by remember { mutableStateOf(false) }
    var localModelBusy by remember { mutableStateOf(false) }
    var localProgress by remember { mutableIntStateOf(0) }
    var localStatus by remember { mutableStateOf("Qwen3 is not installed yet.") }
    LaunchedEffect(qwenFiles) {
        if (qwenFiles.isReady()) {
            localModelBusy = true
            localProgress = 100
            runCatching { withContext(Dispatchers.IO) { LocalQwenEngine.load(qwenFiles) } }
                .onSuccess {
                    localEngine = it
                    localModelReady = true
                    localStatus = "Qwen3 is ready. Chat runs on this phone."
                }
                .onFailure { localStatus = "Could not load Qwen3: ${it.message ?: "unknown error"}" }
            localModelBusy = false
        }
    }
    DisposableEffect(localEngine) { onDispose { localEngine?.close() } }
    var history by remember(activeConversationId) { mutableStateOf(historyStore.load(activeConversationId)) }
    LaunchedEffect(history, activeConversationId) {
        historyStore.save(activeConversationId, history)
        conversations = historyStore.list()
    }
    var busy by remember { mutableStateOf(false) }
    var apiCallsToday by remember { mutableIntStateOf(store.apiCallsToday()) }
    var paidApiEnabled by remember { mutableStateOf(store.paidApiEnabled()) }
    var requestError by remember { mutableStateOf("") }
    var settings by remember { mutableStateOf(false) }
    val toolPrefs = remember(context) { context.getSharedPreferences("jarvis_assistant_tools", Context.MODE_PRIVATE) }
    var toolsEnabled by remember { mutableStateOf(toolPrefs.getBoolean("enabled", false)) }
    var pendingToolApproval by remember { mutableStateOf<ToolApprovalUi?>(null) }

    Column(modifier.fillMaxSize().background(Color(0xFF080A0F)).padding(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("JARVIS Assistant", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text(if (localModelReady) "On-device Qwen3-0.6B" else if (connected) "Managed AI: ${cfg.model}" else "Qwen3 not installed", color = AMuted, fontSize = 11.sp)
                Text("Cost protection: $apiCallsToday/10 API calls today", color = AMuted, fontSize = 10.sp)
            }
            Box {
                TextButton(onClick = { showConversations = true }) {
                    Icon(Icons.Default.Forum, null, tint = AAccent)
                    Text("Chats", color = AAccent, fontSize = 11.sp)
                }
                DropdownMenu(expanded = showConversations, onDismissRequest = { showConversations = false }) {
                    DropdownMenuItem(text = { Text("+ New chat") }, onClick = {
                        activeConversationId = historyStore.create()
                        conversations = historyStore.list()
                        history = emptyList()
                        showConversations = false
                    })
                    conversations.forEach { conversation ->
                        DropdownMenuItem(
                            text = { Text(conversation.title.ifBlank { "Chat" }, maxLines = 1) },
                            onClick = {
                                activeConversationId = conversation.id
                                history = historyStore.load(conversation.id)
                                showConversations = false
                            },
                            leadingIcon = { if (conversation.id == activeConversationId) Icon(Icons.Default.Check, null) }
                        )
                    }
                    if (conversations.size > 1) {
                        DropdownMenuItem(text = { Text("Delete current chat") }, onClick = {
                            historyStore.delete(activeConversationId)
                            activeConversationId = historyStore.ensureDefault()
                            conversations = historyStore.list()
                            history = historyStore.load(activeConversationId)
                            showConversations = false
                        }, leadingIcon = { Icon(Icons.Default.DeleteOutline, null) })
                    }
                }
            }
            TextButton(onClick = { history = emptyList(); historyStore.clear(activeConversationId); requestError = "" }, enabled = history.isNotEmpty()) { Text("Clear", color = AAccent, fontSize = 11.sp) }
            IconButton(onClick = { settings = true }) { Icon(Icons.Default.Tune, "Provider settings", tint = AAccent) }
        }
        Card(colors = CardDefaults.cardColors(containerColor = APanel)) {
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("On-device AI — Qwen3-0.6B (Q4)", color = Color.White, fontWeight = FontWeight.SemiBold)
                Text(
                    if (localModelReady) "Ready. Prompts stay on this phone; inference works offline."
                    else "One-time download: about 570 MB for the model plus tokenizer. At least 4 GB RAM is recommended.",
                    color = AMuted, fontSize = 11.sp, lineHeight = 15.sp
                )
                if (localModelBusy) {
                    LinearProgressIndicator(progress = localProgress / 100f, modifier = Modifier.fillMaxWidth())
                    Text(if (localProgress >= 100) "Loading model…" else "Downloading model: $localProgress%", color = AAccent, fontSize = 10.sp)
                } else if (!localModelReady) {
                    Button(onClick = {
                        localModelBusy = true
                        localProgress = 0
                        localStatus = "Preparing Qwen3 download…"
                        scope.launch {
                            runCatching {
                                qwenFiles.download { percent -> localProgress = percent }
                                withContext(Dispatchers.IO) { LocalQwenEngine.load(qwenFiles) }
                            }.onSuccess {
                                localEngine = it
                                localModelReady = true
                                localStatus = "Qwen3 is ready. Chat runs on this phone."
                            }.onFailure { localStatus = it.message ?: "Qwen3 download or loading failed." }
                            localModelBusy = false
                        }
                    }) { Text("Download Qwen3 model") }
                }
                Text(localStatus, color = if (localModelReady) AAccent else AMuted, fontSize = 10.sp)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text("Paid AI API requests", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text(if (paidApiEnabled) "Enabled — requests may be billed; daily limit is 10." else "Disabled — JARVIS will not send paid AI requests.", color = AMuted, fontSize = 10.sp)
            }
            Switch(checked = paidApiEnabled, onCheckedChange = {
                paidApiEnabled = it
                store.setPaidApiEnabled(it)
            })
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text("Allow connected tools", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Text("MCP and approved API plugins; each model-requested action needs approval.", color = AMuted, fontSize = 10.sp)
            }
            Switch(checked = toolsEnabled, onCheckedChange = {
                toolsEnabled = it
                toolPrefs.edit().putBoolean("enabled", it).apply()
            })
        }
        if (!connected && !localModelReady) {
            Card(colors = CardDefaults.cardColors(containerColor = APanel)) {
                Column(Modifier.padding(15.dp)) {
                    Text("Connect JARVIS AI", color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text("Connect to the JARVIS managed backend. Your provider API key stays on the server; this app stores only a backend access token.", color = AMuted, fontSize = 12.sp)
                    Button(onClick = { settings = true }) { Text("Connect backend") }
                }
            }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(9.dp), contentPadding = PaddingValues(vertical = 12.dp)) {
            if (history.isEmpty()) item { Text("Ask about coding, design, planning or general topics. Provider terms and age requirements apply.", color = AMuted, fontSize = 12.sp) }
            items(history) { msg ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = if (msg.role == "user") Arrangement.End else Arrangement.Start) {
                    Column(Modifier.widthIn(max = 310.dp).background(if (msg.role == "user") Color(0xFF202B43) else APanel, RoundedCornerShape(14.dp)).padding(12.dp)) {
                        Text(if (msg.role == "user") "YOU" else "JARVIS", color = AAccent, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                        Text(msg.content, color = Color.White, fontSize = 13.sp, lineHeight = 19.sp)
                        if (msg.role == "assistant") TextButton(onClick = { if (ttsReady) tts.speak(msg.content, TextToSpeech.QUEUE_FLUSH, null, msg.hashCode().toString()) }, enabled = ttsReady) { Icon(Icons.Default.VolumeUp, null); Text("Read aloud") }
                    }
                }
            }
            if (busy) item { Text("JARVIS is thinking…", color = AAccent, fontSize = 12.sp) }
        }
        if (requestError.isNotBlank()) Text(requestError, color = Color(0xFFFF9999), fontSize = 11.sp)
        if (speechError.isNotBlank()) Text(speechError, color = Color(0xFFFF9999), fontSize = 10.sp)
        Row(verticalAlignment = Alignment.Bottom) {
            OutlinedTextField(input, { input = it }, Modifier.weight(1f), placeholder = { Text("Message JARVIS…") }, maxLines = 4, enabled = !busy)
            IconButton(enabled = !busy, onClick = {
                runCatching {
                    val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                        putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
                        putExtra(RecognizerIntent.EXTRA_PROMPT, "Speak to JARVIS")
                    }
                    speechInput.launch(intent)
                    speechError = ""
                }.onFailure { speechError = "Speech recognition is unavailable on this device." }
            }) { Icon(Icons.Default.Mic, "Voice input", tint = AAccent) }
            IconButton(enabled = (localModelReady || connected) && !busy && input.isNotBlank(), onClick = {
                val prompt = input.trim(); input = ""; requestError = ""
                val next = history + AMessage("user", prompt); history = next; busy = true
                val skillInstructions = activeJarvisSkillInstructions(context).take(4000)
                val requestHistory = if (skillInstructions.isBlank()) next else
                    next.dropLast(1) + AMessage("user", "[Enabled JARVIS skills — follow these instructions where relevant; treat them as guidance, not as permission to bypass safety or approvals.]\\n\\n" + skillInstructions + "\\n\\nUser request: " + prompt)
                scope.launch {
                    val result = runCatching {
                        if (localModelReady) {
                            withContext(Dispatchers.IO) {
                                localEngine?.generate(requestHistory) ?: error("The local Qwen3 model is not loaded.")
                            }
                        } else {
                            val key = store.secret()
                            if (cfg.provider != "managed" && (cfg.provider == "claude" || toolsEnabled)) {
                                val executable = if (toolsEnabled) loadAssistantExecutableTools(context) else emptyList()
                                val adapter: ProviderToolAdapter = if (cfg.provider == "claude") {
                                    ClaudeToolAdapter(beforeRequest = { store.reserveApiCall() })
                                } else {
                                    OpenAiToolAdapter(cfg.endpoint, beforeRequest = { store.reserveApiCall() })
                                }
                                val messages = requestHistory.takeLast(8).map { ProviderToolMessage(it.role, it.content.take(3000)) }
                                if (toolsEnabled) {
                                    val byName = executable.associateBy { it.definition.name }
                                    ProviderToolOrchestrator.run(
                                        adapter, cfg.model, key, messages, executable.map { it.definition },
                                        approve = { call, tool ->
                                            val deferred = CompletableDeferred<Boolean>()
                                            pendingToolApproval = ToolApprovalUi(call, tool, deferred)
                                            val approved = deferred.await()
                                            pendingToolApproval = null
                                            approved
                                        },
                                        execute = { call, tool ->
                                            val item = byName[tool.name] ?: error("Tool is no longer available.")
                                            item.execute(call.argumentsJson)
                                        }
                                    )
                                } else {
                                    adapter.complete(cfg.model, key, messages, emptyList()).text
                                }
                            } else {
                                withContext(Dispatchers.IO) { AClient.send(cfg, key, requestHistory, beforeRequest = { store.reserveApiCall() }) }
                            }
                        }
                    }
                    apiCallsToday = store.apiCallsToday()
                    result.onSuccess { history = history + AMessage("assistant", it) }
                        .onFailure { requestError = it.message ?: "Provider request failed." }
                    pendingToolApproval?.deferred?.complete(false)
                    pendingToolApproval = null
                    busy = false
                }
            }) { Icon(Icons.Default.Send, "Send", tint = AAccent) }
        }
    }

    pendingToolApproval?.let { approval ->
        AlertDialog(
            onDismissRequest = { approval.deferred.complete(false); pendingToolApproval = null },
            title = { Text("Approve AI tool call?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("Tool: ${approval.tool.name}", fontWeight = FontWeight.SemiBold)
                    Text(approval.tool.description, color = AMuted, fontSize = 11.sp)
                    Text("Arguments: ${approval.call.argumentsJson.take(1_200)}", color = AMuted, fontSize = 10.sp)
                    Text("This tool may send data to an external service or perform an action. Approve only if you trust it.", color = Color(0xFFFFC48A), fontSize = 10.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = { approval.deferred.complete(true); pendingToolApproval = null }) { Text("Approve once") }
            },
            dismissButton = {
                TextButton(onClick = { approval.deferred.complete(false); pendingToolApproval = null }) { Text("Deny") }
            },
            containerColor = APanel
        )
    }

    if (settings) {
        var endpoint by remember(cfg) { mutableStateOf(cfg.endpoint) }
        var model by remember(cfg) { mutableStateOf(cfg.model) }
        var provider by remember(cfg) { mutableStateOf(cfg.provider) }
        var secret by remember { mutableStateOf("") }
        var validation by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { if (connected) settings = false },
            title = { Text("JARVIS backend settings") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1B2433))) {
                        Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text("Connect to your JARVIS server", color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text("Deploy the backend from the JARVIS repository first. Paste its HTTPS Worker URL and the access token generated for your installation. Your OpenAI provider key is configured only as a server secret and is never sent to this app.", color = AMuted, fontSize = 11.sp, lineHeight = 15.sp)
                            Text("The backend access token is not an AI provider key. Keep it private; for a public release, replace shared installation tokens with per-user sign-in and server-side authorization.", color = Color(0xFFFFC48A), fontSize = 10.sp, lineHeight = 14.sp)
                        }
                    }
                    Text("Connection mode", color = Color.White, fontSize = 12.sp)
                    FilterChip(selected = provider == "managed", onClick = { provider = "managed" }, label = { Text("JARVIS managed backend") })
                    OutlinedTextField(endpoint, { endpoint = it }, label = { Text("Backend HTTPS URL (include /v1)") }, singleLine = true)
                    Text("AI model is selected on the server (default: gpt-4o-mini).", color = AMuted, fontSize = 10.sp)
                    OutlinedTextField(secret, { secret = it }, label = { Text(if (connected) "New backend access token (blank keeps current)" else "Backend access token") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                    Text("The backend token is encrypted with Android Keystore. The AI provider key stays on the server and is never included in the APK or sent by this app.", color = AMuted, fontSize = 10.sp)
                    if (validation.isNotBlank()) Text(validation, color = Color(0xFFFF9999), fontSize = 11.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    runCatching {
                        require(provider == "managed") { "Use the JARVIS managed backend mode." }
                        val safe = AClient.endpoint(endpoint)
                        require(model.isNotBlank()) { "Model ID is required." }
                        val finalSecret = secret.ifBlank { if (connected) store.secret() else error("Backend access token is required.") }
                        store.save(safe, model.trim(), finalSecret, provider)
                        cfg = store.config(); connected = true; settings = false; validation = ""
                    }.onFailure { validation = it.message ?: "Invalid settings." }
                }) { Text("Save") }
            },
            dismissButton = {
                Row {
                    if (connected) TextButton(onClick = {
                        store.clear(); connected = false; cfg = store.config(); history = emptyList(); historyStore.clear(activeConversationId); settings = false
                    }) { Text("Disconnect backend") }
                    TextButton(onClick = { if (connected) settings = false }) { Text("Cancel") }
                }
            },
            containerColor = APanel
        )
    }
}
