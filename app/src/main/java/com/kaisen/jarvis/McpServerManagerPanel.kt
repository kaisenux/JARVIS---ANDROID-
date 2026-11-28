package com.kaisen.jarvis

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
import java.util.UUID

@Composable
fun McpServerManagerPanel() {
    val context = LocalContext.current
    val store = remember(context) { McpServerStore(context) }
    val vault = remember(context) { PluginCredentialVault(context) }
    val client = remember(context) { McpHttpClient(vault) }
    val scope = rememberCoroutineScope()
    var servers by remember { mutableStateOf(store.list()) }
    var serverName by remember { mutableStateOf("") }
    var endpoint by remember { mutableStateOf("") }
    var token by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Connect to a remote MCP Streamable HTTP server over HTTPS.") }
    var busyId by remember { mutableStateOf<String?>(null) }
    var toolsByServer by remember { mutableStateOf<Map<String, List<McpRemoteTool>>>(emptyMap()) }
    var pending by remember { mutableStateOf<Pair<McpServerConfig, McpRemoteTool>?>(null) }
    var args by remember { mutableStateOf("{}") }
    var callResult by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier.fillMaxWidth().background(Color(0xFF121722), RoundedCornerShape(16.dp)).padding(15.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        Text("MCP Server Connections", color = Color.White, style = MaterialTheme.typography.titleMedium)
        Text(
            "Supports remote MCP Streamable HTTP over HTTPS. Local stdio servers and arbitrary downloaded code are not supported.",
            color = Color(0xFF9AA4B5), fontSize = 11.sp
        )
        Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1B2636))) {
            Column(Modifier.fillMaxWidth().padding(11.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("Composio Connect", color = Color.White, fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold)
                Text(
                    "Connect 1,500+ supported apps through Composio's hosted MCP service. No Composio API key is required in JARVIS. When an app is needed, Composio opens its own OAuth approval flow.",
                    color = Color(0xFFB7C4D8), fontSize = 11.sp
                )
                Button(
                    onClick = {
                        val server = McpServerConfig(
                            id = "composio-connect",
                            name = "Composio Connect",
                            endpoint = "https://connect.composio.dev/mcp"
                        )
                        store.save(server)
                        servers = store.list()
                        status = "Composio Connect added. Select Connect / refresh tools, then ask JARVIS to discover or connect an app."
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (servers.any { it.id == "composio-connect" }) "Refresh Composio connection" else "Add Composio — no API key") }
            }
        }
        OutlinedTextField(serverName, { serverName = it }, Modifier.fillMaxWidth(), label = { Text("Server name") }, singleLine = true)
        OutlinedTextField(endpoint, { endpoint = it }, Modifier.fillMaxWidth(), label = { Text("HTTPS MCP endpoint") }, singleLine = true)
        OutlinedTextField(token, { token = it }, Modifier.fillMaxWidth(), label = { Text("Bearer token (optional)") },
            visualTransformation = PasswordVisualTransformation(), singleLine = true)
        Button(
            onClick = {
                runCatching {
                    val safe = McpHttpClient.validateEndpoint(endpoint)
                    require(serverName.isNotBlank() && serverName.length <= 80) { "Enter a server name (max 80 characters)." }
                    val server = McpServerConfig(UUID.randomUUID().toString(), serverName.trim(), safe)
                    if (token.isNotBlank()) vault.save(server.id, token)
                    store.save(server)
                    servers = store.list()
                    serverName = ""; endpoint = ""; token = ""
                    status = "Server saved. Select Connect to discover its tools."
                }.onFailure { status = it.message ?: "Could not add MCP server." }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Add MCP server") }
        Text(status, color = Color(0xFF91A7FF), fontSize = 11.sp)

        servers.forEach { server ->
            HorizontalDivider(color = Color(0xFF303A4A))
            Text(server.name, color = Color.White, style = MaterialTheme.typography.titleSmall)
            Text(server.endpoint, color = Color(0xFF9AA4B5), fontSize = 10.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        busyId = server.id
                        scope.launch {
                            runCatching { client.discover(server) }
                                .onSuccess {
                                    toolsByServer = toolsByServer + (server.id to it)
                                    status = "Discovered ${it.size} tools from ${server.name}."
                                }
                                .onFailure { status = it.message ?: "MCP discovery failed." }
                            busyId = null
                        }
                    },
                    enabled = busyId == null,
                    modifier = Modifier.weight(1f)
                ) { Text(if (busyId == server.id) "Connecting…" else "Connect / refresh tools") }
                TextButton(onClick = {
                    store.remove(server.id)
                    vault.delete(server.id)
                    toolsByServer = toolsByServer - server.id
                    servers = store.list()
                    status = "MCP server and saved token removed."
                }) { Text("Remove") }
            }
            val tools = toolsByServer[server.id].orEmpty()
            tools.forEach { tool ->
                Column(Modifier.fillMaxWidth().background(Color(0xFF1A2230), RoundedCornerShape(10.dp)).padding(10.dp)) {
                    Text(tool.name, color = Color.White, fontSize = 12.sp)
                    Text(tool.description, color = Color(0xFF9AA4B5), fontSize = 10.sp)
                    OutlinedButton(
                        onClick = { pending = server to tool },
                        enabled = busyId == null,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Run tool (approval required)") }
                }
            }
        }
        if (toolsByServer.isEmpty() && servers.isEmpty()) {
            Text("No MCP servers added.", color = Color(0xFF9AA4B5), fontSize = 12.sp)
        }
        callResult?.let { Text(it, color = Color(0xFF78D6B0), fontSize = 11.sp) }
    }

    pending?.let { pair ->
        val server = pair.first
        val tool = pair.second
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Approve MCP tool call?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Server: ${server.name}\nTool: ${tool.name}\nEndpoint: ${server.endpoint}")
                    Text("Arguments must be a JSON object. This server will receive the arguments and may perform external actions.")
                    OutlinedTextField(args, { args = it }, Modifier.fillMaxWidth(), label = { Text("Tool arguments") }, minLines = 3)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    pending = null
                    busyId = server.id
                    scope.launch {
                        val validArguments = ExternalToolNormalizer.validateArguments(
                            NormalizedExternalTool("mcp", tool.name, tool.description, tool.inputSchemaJson), args
                        )
                        val response = if (validArguments) client.call(server, tool.name, args, approved = true)
                        else McpCallResult(false, "Arguments do not match this tool's input schema.", "invalid_arguments")
                        callResult = if (response.success) response.output.take(4_000)
                        else "MCP error (${response.errorCode}): ${response.output}"
                        busyId = null
                    }
                }) { Text("Approve and run") }
            },
            dismissButton = { TextButton(onClick = { pending = null }) { Text("Cancel") } }
        )
    }
}
