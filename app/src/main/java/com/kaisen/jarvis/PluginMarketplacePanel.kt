package com.kaisen.jarvis

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

private data class PluginCatalogEntry(
    val id: String, val name: String, val category: String, val description: String,
    val publisher: String, val baseUrl: String,
    val actions: List<Triple<String, String, String>>, val setup: String
) {
    fun manifest(): String {
        val actionArray = JSONArray()
        actions.forEach { (actionName, description, path) ->
            actionArray.put(JSONObject().put("name", actionName).put("description", description)
                .put("method", "GET").put("path", path))
        }
        return JSONObject().put("id", id).put("name", name).put("version", "1.0.0")
            .put("apiVersion", 1).put("baseUrl", baseUrl)
            .put("permissions", JSONArray().put("network.request"))
            .put("actions", actionArray).toString()
    }
}

private val pluginCatalog = listOf(
    PluginCatalogEntry(
        "catalog.jsonplaceholder", "JSONPlaceholder", "Development",
        "Demo REST API for trying read-only JSON tools and testing API connections.",
        "JSONPlaceholder • public demo API", "https://jsonplaceholder.typicode.com",
        listOf(
            Triple("listPosts", "Retrieve demo posts.", "/posts"),
            Triple("listUsers", "Retrieve demo users.", "/users"),
            Triple("listComments", "Retrieve demo comments.", "/comments")
        ),
        "No API key required. This is a public demo service; returned data is sample data."
    ),
    PluginCatalogEntry(
        "catalog.dummyjson", "DummyJSON", "Development",
        "Sample products and user records for testing API workflows.",
        "DummyJSON • public demo API", "https://dummyjson.com",
        listOf(
            Triple("listProducts", "Retrieve sample products.", "/products"),
            Triple("listUsers", "Retrieve sample users.", "/users"),
            Triple("listTodos", "Retrieve sample todo items.", "/todos")
        ),
        "No API key required. This is a public demo service; data is intended for testing."
    ),
    PluginCatalogEntry(
        "catalog.openmeteo", "Open-Meteo", "Weather",
        "Read current weather and forecasts using latitude and longitude query parameters.",
        "Open-Meteo • weather API", "https://api.open-meteo.com/v1",
        listOf(Triple("getForecast",
            "Get a forecast. Supply latitude, longitude and current=temperature_2m,relative_humidity_2m,wind_speed_10m in JSON arguments.",
            "/forecast")),
        "No API key is required for non-commercial use. Supply latitude and longitude when running the forecast action. Review the provider's terms before use."
    )
)

@Composable
fun PluginMarketplacePanel() {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("jarvis_api_plugins", 0) }
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("All") }
    var installed by remember { mutableStateOf(loadCatalogInstallIds(prefs)) }
    var selected by remember { mutableStateOf<PluginCatalogEntry?>(null) }
    var status by remember { mutableStateOf("") }
    val categories = listOf("All") + pluginCatalog.map { it.category }.distinct()
    val results = pluginCatalog.filter { item ->
        (category == "All" || item.category == category) &&
            (query.isBlank() || listOf(item.name, item.description, item.category, item.publisher)
                .any { it.contains(query.trim(), ignoreCase = true) })
    }

    Column(Modifier.fillMaxWidth().background(Color(0xFF121722), androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).padding(15.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Plugin Marketplace", color = Color.White, style = MaterialTheme.typography.titleMedium)
        Text("Search a curated catalog of declarative HTTPS connectors. Installing adds an API manifest; it does not run downloaded code.",
            color = Color(0xFF9AA4B5), fontSize = 11.sp)
        OutlinedTextField(query, { query = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Search plugins") })
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            categories.forEach { item ->
                FilterChip(selected = category == item, onClick = { category = item }, label = { Text(item, fontSize = 10.sp) })
            }
        }
        Text("${results.size} results", color = Color(0xFF9AA4B5), fontSize = 10.sp)
        if (results.isEmpty()) Text("No matching plugins. Try another search.", color = Color(0xFF9AA4B5), fontSize = 12.sp)
        results.forEach { item ->
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1A2230)),
                shape = androidx.compose.foundation.shape.RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(item.name, color = Color.White, fontWeight = FontWeight.SemiBold)
                            Text("${item.category} • ${item.publisher}", color = Color(0xFF9AA4B5), fontSize = 10.sp)
                        }
                        if (item.id in installed) Text("INSTALLED", color = Color(0xFF78D6B0), fontSize = 9.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(item.description, color = Color(0xFFB5BECC), fontSize = 11.sp)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { selected = item }) { Text("Details") }
                        if (item.id !in installed) {
                            Button(onClick = {
                                runCatching {
                                    val manifest = item.manifest()
                                    ApiPluginManifestParser.parse(manifest)
                                    val old = JSONArray(prefs.getString("definitions", "[]") ?: "[]")
                                    val next = JSONArray()
                                    for (i in 0 until old.length()) {
                                        val raw = old.getString(i)
                                        if (ApiPluginManifestParser.parse(raw).descriptor.id != item.id) next.put(raw)
                                    }
                                    next.put(manifest)
                                    prefs.edit().putString("manifest_" + item.id, manifest)
                                        .putString("definitions", next.toString()).apply()
                                    installed = loadCatalogInstallIds(prefs)
                                    status = "${item.name} installed. Review its network permission before using it."
                                }.onFailure { status = it.message ?: "Installation failed." }
                            }) { Text("Install") }
                        } else {
                            OutlinedButton(onClick = {
                                runCatching {
                                    val old = JSONArray(prefs.getString("definitions", "[]") ?: "[]")
                                    val next = JSONArray()
                                    for (i in 0 until old.length()) {
                                        val raw = old.getString(i)
                                        if (ApiPluginManifestParser.parse(raw).descriptor.id != item.id) next.put(raw)
                                    }
                                    prefs.edit().remove("manifest_" + item.id).remove("auth_mode_" + item.id)
                                        .putString("definitions", next.toString()).apply()
                                    installed = loadCatalogInstallIds(prefs)
                                    status = "${item.name} removed from this device."
                                }.onFailure { status = it.message ?: "Removal failed." }
                            }) { Text("Uninstall") }
                        }
                    }
                }
            }
        }
        if (status.isNotBlank()) Text(status, color = Color(0xFF91A7FF), fontSize = 11.sp)
        Text("Each connector uses HTTPS. Network permission and every request still require approval. Catalog entries provide GET actions only.",
            color = Color(0xFF9AA4B5), fontSize = 10.sp)
    }

    selected?.let { item ->
        AlertDialog(onDismissRequest = { selected = null }, title = { Text(item.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text(item.description)
                    Text("Publisher/source: ${item.publisher}", fontSize = 12.sp)
                    Text("Endpoint: ${item.baseUrl}", fontSize = 11.sp)
                    Text("Actions: ${item.actions.joinToString { it.first }}", fontSize = 11.sp)
                    Text(item.setup, fontSize = 12.sp)
                    Text("Installing adds this connector to API Plugin Runtime. Listing is not an endorsement or security certification.", fontSize = 11.sp)
                }
            },
            confirmButton = { TextButton(onClick = { selected = null }) { Text("Close") } })
    }
}

private fun loadCatalogInstallIds(prefs: android.content.SharedPreferences): Set<String> =
    runCatching {
        val array = JSONArray(prefs.getString("definitions", "[]") ?: "[]")
        (0 until array.length()).mapNotNull { i ->
            runCatching { ApiPluginManifestParser.parse(array.getString(i)).descriptor.id }.getOrNull()
        }.filter { id -> pluginCatalog.any { it.id == id } }.toSet()
    }.getOrDefault(emptySet())
