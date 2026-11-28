package com.kaisen.jarvis

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.UUID

private data class RemotePluginItem(
    val id: String, val name: String, val category: String,
    val description: String, val publisher: String, val manifestUrl: String
)

@Composable
fun WebPluginDirectoryPanel() {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("jarvis_api_plugins", 0) }
    val scope = rememberCoroutineScope()
    var indexUrl by remember { mutableStateOf("https://raw.githubusercontent.com/kaisenux/jarvis-plugin-index/main/index.json") }
    var items by remember { mutableStateOf(emptyList<RemotePluginItem>()) }
    var search by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("Load an HTTPS plugin index. You can host your own index for custom plugins.") }
    var selected by remember { mutableStateOf<RemotePluginItem?>(null) }
    val visible = items.filter { listOf(it.name, it.category, it.description, it.publisher).any { v -> v.contains(search, true) } }

    Column(Modifier.fillMaxWidth().background(Color(0xFF121722), RoundedCornerShape(16.dp)).padding(15.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Text("Web Plugin Directory", color = Color.White, style = MaterialTheme.typography.titleMedium)
        Text("Connect a web-hosted JSON index to discover plugins. Each listed manifest is downloaded as data, validated, and installed as a declarative HTTPS connector only.", color = Color(0xFF9AA4B5), fontSize = 11.sp)
        OutlinedTextField(indexUrl, { indexUrl = it }, modifier = Modifier.fillMaxWidth(), label = { Text("HTTPS catalog index URL") }, singleLine = true)
        Button(onClick = {
            loading = true
            status = "Loading directory…"
            scope.launch {
                val result = runCatching {
                    withContext(Dispatchers.IO) {
                        val uri = URI(indexUrl.trim())
                        require(uri.scheme.equals("https", true) && uri.host != null && uri.userInfo == null) { "Only valid HTTPS index URLs are allowed." }
                        val conn = (URL(indexUrl.trim()).openConnection() as HttpURLConnection).apply {
                            connectTimeout = 10000; readTimeout = 15000; instanceFollowRedirects = false
                            setRequestProperty("Accept", "application/json")
                        }
                        try {
                            require(conn.responseCode in 200..299) { "Catalog returned HTTP ${conn.responseCode}." }
                            val raw = conn.inputStream.bufferedReader().use { it.readText().take(512_000) }
                            val root = JSONObject(raw)
                            val array = root.optJSONArray("plugins") ?: error("Index must contain a plugins array.")
                            require(array.length() <= 200) { "Catalog is limited to 200 entries." }
                            (0 until array.length()).map { i ->
                                val o = array.getJSONObject(i)
                                val manifest = o.optString("manifestUrl")
                                val mUri = URI(manifest)
                                require(mUri.scheme.equals("https", true) && mUri.host != null && mUri.userInfo == null) { "Every manifest URL must use HTTPS." }
                                RemotePluginItem(o.optString("id"), o.optString("name"), o.optString("category", "Other"),
                                    o.optString("description"), o.optString("publisher", "Unknown publisher"), manifest)
                            }.also { list -> require(list.all { it.id.isNotBlank() && it.name.isNotBlank() && it.description.length <= 1000 }) { "Catalog contains invalid plugin metadata." } }
                        } finally { conn.disconnect() }
                    }
                }
                result.onSuccess { items = it; status = "Loaded ${it.size} plugins. Review each publisher and manifest before installing." }
                    .onFailure { status = it.message ?: "Could not load plugin directory." }
                loading = false
            }
        }, enabled = !loading, modifier = Modifier.fillMaxWidth()) { Text(if (loading) "Loading…" else "Search web directory") }
        OutlinedTextField(search, { search = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Filter loaded plugins") }, singleLine = true)
        Text(status, color = Color(0xFF91A7FF), fontSize = 11.sp)
        visible.forEach { item ->
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1A2230))) {
                Column(Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(item.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                    Text("${item.category} • ${item.publisher}", color = Color(0xFF9AA4B5), fontSize = 10.sp)
                    Text(item.description, color = Color(0xFFB5BECC), fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        TextButton(onClick = { selected = item }) { Text("Details") }
                        Button(onClick = {
                            loading = true
                            scope.launch {
                                val result = runCatching {
                                    withContext(Dispatchers.IO) {
                                        val conn = (URL(item.manifestUrl).openConnection() as HttpURLConnection).apply {
                                            connectTimeout = 10000; readTimeout = 15000; instanceFollowRedirects = false
                                            setRequestProperty("Accept", "application/json")
                                        }
                                        try {
                                            require(conn.responseCode in 200..299) { "Manifest returned HTTP ${conn.responseCode}." }
                                            conn.inputStream.bufferedReader().use { it.readText().take(128_000) }
                                        } finally { conn.disconnect() }
                                    }
                                }.mapCatching { raw ->
                                    val parsed = ApiPluginManifestParser.parse(raw)
                                    require(parsed.descriptor.id == item.id) { "Manifest ID does not match the catalog entry." }
                                    val old = JSONArray(prefs.getString("definitions", "[]") ?: "[]")
                                    val next = JSONArray()
                                    for (i in 0 until old.length()) {
                                        val saved = old.getString(i)
                                        if (ApiPluginManifestParser.parse(saved).descriptor.id != parsed.descriptor.id) next.put(saved)
                                    }
                                    next.put(raw)
                                    prefs.edit().putString("manifest_" + parsed.descriptor.id, raw).putString("definitions", next.toString()).apply()
                                    parsed.descriptor.name
                                }
                                status = result.fold({ "Installed $it. Grant network permission and approve requests in API Plugin Runtime." }, { it.message ?: "Install failed." })
                                loading = false
                            }
                        }, enabled = !loading) { Text("Install") }
                    }
                }
            }
        }
        Text("Index format: a JSON object with a plugins array. Each entry needs id, name, description and manifestUrl; category and publisher are optional. Custom manifests must pass JARVIS validation. No downloaded executable code is run.", color = Color(0xFF9AA4B5), fontSize = 10.sp)
    }
    selected?.let { item ->
        AlertDialog(onDismissRequest = { selected = null }, title = { Text(item.name) },
            text = { Text("${item.description}\n\nPublisher: ${item.publisher}\nCategory: ${item.category}\nManifest: ${item.manifestUrl}") },
            confirmButton = { TextButton(onClick = { selected = null }) { Text("Close") } })
    }
}

private data class JarvisSkill(val id: String, val name: String, val description: String, val body: String, val enabled: Boolean)

@Composable
fun SkillCenterPanel() {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("jarvis_skills", 0) }
    var skills by remember { mutableStateOf(loadJarvisSkills(prefs)) }
    var status by remember { mutableStateOf("Import a Markdown skill file or create one on this device.") }
    var selected by remember { mutableStateOf<JarvisSkill?>(null) }
    var newName by remember { mutableStateOf("") }
    var newBody by remember { mutableStateOf("") }
    fun persist(next: List<JarvisSkill>) {
        val array = JSONArray()
        next.forEach { s -> array.put(JSONObject().put("id", s.id).put("name", s.name)
            .put("description", s.description).put("body", s.body).put("enabled", s.enabled)) }
        prefs.edit().putString("skills", array.toString()).apply()
        skills = next
    }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) runCatching {
            val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: error("Cannot read skill file.")
            require(raw.length in 1..64_000) { "Skill must be between 1 byte and 64 KB." }
            val title = raw.lineSequence().firstOrNull { it.startsWith("# ") }?.removePrefix("# ")?.trim()
                ?: error("Add a first-line Markdown heading, for example # Research Assistant.")
            val desc = raw.lineSequence().firstOrNull { it.startsWith("Description:") }?.substringAfter(":")?.trim().orEmpty()
            val skill = JarvisSkill(UUID.randomUUID().toString(), title.take(80), desc.take(300), raw, false)
            persist(listOf(skill) + skills)
            status = "Imported ${skill.name}. Enable it to include its instructions in future assistant requests."
        }.onFailure { status = it.message ?: "Skill import failed." }
    }
    Column(Modifier.fillMaxWidth().background(Color(0xFF121722), RoundedCornerShape(16.dp)).padding(15.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Text("Skills", color = Color.White, style = MaterialTheme.typography.titleMedium)
        Text("Skills are reusable Markdown instruction packs. They are stored locally, and only enabled skill text is added to assistant requests. Skill files are instructions, not executable code.", color = Color(0xFF9AA4B5), fontSize = 11.sp)
        Button(onClick = { importer.launch(arrayOf("text/markdown", "text/plain", "text/*")) }, modifier = Modifier.fillMaxWidth()) { Text("Import custom skill (.md / .txt)") }
        OutlinedTextField(newName, { newName = it }, modifier = Modifier.fillMaxWidth(), label = { Text("New skill name") }, singleLine = true)
        OutlinedTextField(newBody, { newBody = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Skill instructions (Markdown)") }, minLines = 3)
        Button(onClick = {
            val body = "# ${newName.trim()}\n\n$newBody"
            if (newName.isNotBlank() && newBody.isNotBlank() && body.length <= 64_000) {
                val skill = JarvisSkill(UUID.randomUUID().toString(), newName.trim().take(80), "", body, true)
                persist(listOf(skill) + skills); newName = ""; newBody = ""; status = "Skill created and enabled."
            } else status = "Enter a name and instructions (maximum 64 KB)."
        }, modifier = Modifier.fillMaxWidth()) { Text("Create skill") }
        Text(status, color = Color(0xFF91A7FF), fontSize = 11.sp)
        Text("Installed skills (${skills.size})", color = Color.White, fontWeight = FontWeight.SemiBold)
        skills.forEach { skill ->
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1A2230))) {
                Column(Modifier.padding(11.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(skill.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text(if (skill.enabled) "ENABLED" else "DISABLED", color = if (skill.enabled) Color(0xFF78D6B0) else Color(0xFF9AA4B5), fontSize = 9.sp)
                        }
                        Switch(checked = skill.enabled, onCheckedChange = { value ->
                            persist(skills.map { if (it.id == skill.id) it.copy(enabled = value) else it })
                        })
                    }
                    if (skill.description.isNotBlank()) Text(skill.description, color = Color(0xFF9AA4B5), fontSize = 10.sp)
                    Row {
                        TextButton(onClick = { selected = skill }) { Text("Preview") }
                        TextButton(onClick = { persist(skills.filterNot { it.id == skill.id }); status = "Skill removed." }) { Text("Remove") }
                    }
                }
            }
        }
    }
    selected?.let { skill ->
        AlertDialog(onDismissRequest = { selected = null }, title = { Text(skill.name) },
            text = { Text(skill.body.take(5000)) },
            confirmButton = { TextButton(onClick = { selected = null }) { Text("Close") } })
    }
}

private fun loadJarvisSkills(prefs: android.content.SharedPreferences): List<JarvisSkill> = runCatching {
    val array = JSONArray(prefs.getString("skills", "[]") ?: "[]")
    (0 until array.length()).map { i ->
        val o = array.getJSONObject(i)
        JarvisSkill(o.getString("id"), o.getString("name"), o.optString("description"), o.getString("body"), o.optBoolean("enabled"))
    }
}.getOrDefault(emptyList())

fun activeJarvisSkillInstructions(context: android.content.Context): String {
    val skills = loadJarvisSkills(context.getSharedPreferences("jarvis_skills", 0)).filter { it.enabled }
    return skills.joinToString("\n\n") { it.body }.take(24_000)
}
