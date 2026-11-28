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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import org.json.JSONArray
import java.util.UUID

@Composable
fun ApiPluginManagerPanel() {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("jarvis_api_plugins", 0) }
    val registryPrefs = remember(context) { context.getSharedPreferences("jarvis_plugin_registry", 0) }
    val vault = remember(context) { PluginCredentialVault(context) }
    val executor = remember(context) { ApiPluginExecutor(vault) }
    val scope = rememberCoroutineScope()
    var definitions by remember {
        mutableStateOf(runCatching {
            val array = JSONArray(prefs.getString("definitions", "[]") ?: "[]")
            (0 until array.length()).map { array.getString(it) }.map { ApiPluginManifestParser.parse(it) }
        }.getOrDefault(emptyList()))
    }
    var importStatus by remember { mutableStateOf("Import a JARVIS HTTPS API manifest to add a connector.") }
    var pending by remember { mutableStateOf<Pair<ApiPluginDefinition, ApiPluginAction>?>(null) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    var args by remember { mutableStateOf("{}") }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Could not read the selected manifest.")
                val definition = ApiPluginManifestParser.parse(raw)
                val next = definitions.filterNot { it.descriptor.id == definition.descriptor.id } + definition
                val array = JSONArray()
                next.forEach { item ->
                    val manifest = if (item.descriptor.id == definition.descriptor.id) raw
                    else prefs.getString("manifest_" + item.descriptor.id, null) ?: error("Saved manifest is missing.")
                    array.put(manifest)
                }
                prefs.edit().putString("manifest_" + definition.descriptor.id, raw)
                    .putString("definitions", array.toString()).apply()
                definitions = next
                importStatus = "Imported " + definition.descriptor.name + ". Review its endpoint and permissions before use."
            }.onFailure { importStatus = it.message ?: "Manifest import failed." }
        }
    }

    Column(
        Modifier.fillMaxWidth().background(Color(0xFF121722), RoundedCornerShape(16.dp)).padding(15.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("API Plugin Runtime", color = Color.White, style = MaterialTheme.typography.titleMedium)
        Text(
            "Imports declarative HTTPS connectors. No downloaded code is executed. Every network call requires network permission and separate approval.",
            color = Color(0xFF9AA4B5), fontSize = 11.sp
        )
        Button(onClick = { importLauncher.launch(arrayOf("application/json", "text/json", "text/plain")) }, modifier = Modifier.fillMaxWidth()) {
            Text("Import API plugin manifest")
        }
        Text(importStatus, color = Color(0xFF91A7FF), fontSize = 11.sp)
        if (definitions.isEmpty()) Text("No API connectors installed.", color = Color(0xFF9AA4B5), fontSize = 12.sp)
        definitions.forEach { definition ->
            var secret by remember(definition.descriptor.id) { mutableStateOf("") }
            var authMode by remember(definition.descriptor.id) {
                mutableStateOf(prefs.getString("auth_mode_" + definition.descriptor.id, "bearer") ?: "bearer")
            }
            var enabled by remember(definition.descriptor.id) {
                mutableStateOf(runCatching {
                    val a = JSONArray(registryPrefs.getString("grants_" + definition.descriptor.id, "[]") ?: "[]")
                    (0 until a.length()).any { a.optString(it) == "network.request" }
                }.getOrDefault(false))
            }
            HorizontalDivider(color = Color(0xFF303A4A))
            Text(definition.descriptor.name, color = Color.White, style = MaterialTheme.typography.titleSmall)
            Text(definition.baseUrl, color = Color(0xFF9AA4B5), fontSize = 10.sp)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Allow network requests", color = Color.White, fontSize = 12.sp)
                Switch(checked = enabled, onCheckedChange = { value ->
                    enabled = value
                    val grants = JSONArray()
                    if (value) grants.put("network.request")
                    registryPrefs.edit().putString("grants_" + definition.descriptor.id, grants.toString()).apply()
                })
            }
            OutlinedTextField(
                value = secret, onValueChange = { secret = it }, modifier = Modifier.fillMaxWidth(),
                label = { Text("API key / token") }, visualTransformation = PasswordVisualTransformation(), singleLine = true
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("bearer", "x-api-key", "none").forEach { mode ->
                    FilterChip(selected = authMode == mode, onClick = {
                        authMode = mode
                        prefs.edit().putString("auth_mode_" + definition.descriptor.id, mode).apply()
                    }, label = { Text(mode) })
                }
            }
            OutlinedButton(onClick = {
                runCatching { vault.save(definition.descriptor.id, secret) }
                    .onSuccess { secret = ""; result = "Credential saved encrypted with Android Keystore." }
                    .onFailure { result = it.message ?: "Could not save credential." }
            }, modifier = Modifier.fillMaxWidth()) { Text("Save credential securely") }
            OutlinedTextField(
                value = args, onValueChange = { args = it }, modifier = Modifier.fillMaxWidth(),
                label = { Text("Tool arguments (JSON object)") }, minLines = 2
            )
            definition.actions.forEach { action ->
                OutlinedButton(onClick = { pending = definition to action }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text(action.name + " • " + action.method)
                }
                Text(action.description, color = Color(0xFF9AA4B5), fontSize = 10.sp)
            }
            TextButton(onClick = {
                vault.delete(definition.descriptor.id)
                val next = definitions.filterNot { it.descriptor.id == definition.descriptor.id }
                val array = JSONArray()
                next.forEach { array.put(prefs.getString("manifest_" + it.descriptor.id, null)) }
                prefs.edit().remove("manifest_" + definition.descriptor.id).remove("auth_mode_" + definition.descriptor.id)
                    .putString("definitions", array.toString()).apply()
                registryPrefs.edit().remove("grants_" + definition.descriptor.id).apply()
                definitions = next
                result = "Plugin and saved credential removed."
            }) { Text("Remove plugin") }
        }
        result?.let { Text(it, color = Color(0xFF78D6B0), fontSize = 11.sp) }
    }

    pending?.let { pair ->
        val definition = pair.first
        val action = pair.second
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Approve network request?") },
            text = {
                Text("JARVIS will send your JSON arguments to " + definition.baseUrl + action.path +
                    " using " + action.method + ". Only approve if you trust this service; it may receive your data.")
            },
            confirmButton = {
                TextButton(onClick = {
                    val invocationId = UUID.randomUUID().toString()
                    val selectedAuthMode = prefs.getString("auth_mode_" + definition.descriptor.id, "bearer") ?: "bearer"
                    val hasGrant = runCatching {
                        val a = JSONArray(registryPrefs.getString("grants_" + definition.descriptor.id, "[]") ?: "[]")
                        (0 until a.length()).any { a.optString(it) == "network.request" }
                    }.getOrDefault(false)
                    pending = null
                    busy = true
                    scope.launch {
                        val response = executor.invoke(
                            definition, action.name, args,
                            if (hasGrant) setOf("network.request") else emptySet(),
                            setOf(invocationId), invocationId, selectedAuthMode
                        )
                        result = if (response.success) response.output.take(4_000)
                        else "Request failed (" + response.errorCode + "): " + response.output
                        busy = false
                    }
                }) { Text("Approve and run") }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Cancel") } }
        )
    }
}
