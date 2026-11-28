package com.kaisen.jarvis

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.nio.charset.StandardCharsets
import java.util.UUID

data class McpServerConfig(
    val id: String,
    val name: String,
    val endpoint: String
)

data class McpRemoteTool(
    val serverId: String,
    val name: String,
    val description: String,
    val inputSchemaJson: String
)

data class McpCallResult(
    val success: Boolean,
    val output: String,
    val errorCode: String? = null
)

data class McpSessionInfo(
    val sessionId: String?,
    val protocolVersion: String
)

/**
 * MCP Streamable HTTP client. Supports JSON and SSE responses over HTTPS.
 * It deliberately does not support stdio/local process servers on Android.
 */
class McpHttpClient(
    private val vault: PluginCredentialVault,
    private val connectTimeoutMs: Int = 10_000,
    private val readTimeoutMs: Int = 30_000
) {
    suspend fun discover(server: McpServerConfig): List<McpRemoteTool> = withContext(Dispatchers.IO) {
        val initId = UUID.randomUUID().toString()
        val init = rpc(server, "initialize", JSONObject()
            .put("protocolVersion", "2025-03-26")
            .put("capabilities", JSONObject())
            .put("clientInfo", JSONObject().put("name", "JARVIS Android").put("version", "1.0.0")), initId, null)
        val result = init.first.optJSONObject("result") ?: error("MCP initialize response did not contain a result.")
        val negotiated = result.optString("protocolVersion", "2025-03-26")
        val session = McpSessionInfo(init.second, negotiated)
        rpc(server, "notifications/initialized", JSONObject(), null, session)
        val toolsResponse = rpc(server, "tools/list", JSONObject(), UUID.randomUUID().toString(), session).first
        val tools = toolsResponse.optJSONObject("result")?.optJSONArray("tools")
            ?: error("MCP tools/list response did not contain a tools array.")
        require(tools.length() <= 200) { "MCP server returned too many tools." }
        (0 until tools.length()).map { index ->
            val item = tools.getJSONObject(index)
            val name = item.optString("name").trim()
            val description = item.optString("description", "MCP tool").take(1_000)
            val schema = item.optJSONObject("inputSchema")?.toString() ?: "{\"type\":\"object\"}"
            val normalized = NormalizedExternalTool("mcp", name, description, schema)
            require(ExternalToolNormalizer.validate(normalized)) { "MCP server returned an invalid tool definition." }
            McpRemoteTool(server.id, name, description, schema)
        }
    }

    suspend fun call(
        server: McpServerConfig,
        toolName: String,
        argumentsJson: String,
        approved: Boolean
    ): McpCallResult = withContext(Dispatchers.IO) {
        if (!approved) return@withContext McpCallResult(false, "This MCP call requires approval.", "approval_required")
        if (argumentsJson.length > 32_000) return@withContext McpCallResult(false, "Tool arguments exceed 32 KB.", "arguments_too_large")
        val arguments = runCatching { JSONObject(argumentsJson) }.getOrElse {
            return@withContext McpCallResult(false, "Tool arguments must be a JSON object.", "invalid_arguments")
        }
        if (!toolName.matches(Regex("[A-Za-z][A-Za-z0-9_.-]{0,63}"))) {
            return@withContext McpCallResult(false, "Invalid MCP tool name.", "invalid_tool")
        }
        try {
            val init = rpc(server, "initialize", JSONObject()
                .put("protocolVersion", "2025-03-26")
                .put("capabilities", JSONObject())
                .put("clientInfo", JSONObject().put("name", "JARVIS Android").put("version", "1.0.0")),
                UUID.randomUUID().toString(), null)
            val initResult = init.first.optJSONObject("result") ?: error("MCP initialize failed.")
            val session = McpSessionInfo(init.second, initResult.optString("protocolVersion", "2025-03-26"))
            rpc(server, "notifications/initialized", JSONObject(), null, session)
            val response = rpc(server, "tools/call", JSONObject()
                .put("name", toolName)
                .put("arguments", arguments), UUID.randomUUID().toString(), session).first
            if (response.has("error")) {
                val error = response.optJSONObject("error")
                McpCallResult(false, error?.optString("message")?.take(500) ?: "MCP tool returned an error.", "mcp_tool_error")
            } else {
                val content = response.optJSONObject("result")?.optJSONArray("content") ?: JSONArray()
                val output = buildString {
                    for (i in 0 until content.length()) {
                        val item = content.optJSONObject(i) ?: continue
                        if (item.optString("type") == "text") {
                            if (isNotEmpty()) append("\n")
                            append(item.optString("text"))
                        } else if (item.optString("type") == "image") {
                            if (isNotEmpty()) append("\n")
                            append("[Image result omitted]")
                        }
                        if (length > 64_000) throw IllegalStateException("MCP tool output exceeds 64 KB.")
                    }
                }
                if (response.optJSONObject("result")?.optBoolean("isError", false) == true) {
                    McpCallResult(false, output.take(4_000), "mcp_tool_error")
                } else {
                    McpCallResult(true, output.take(64_000))
                }
            }
        } catch (error: Exception) {
            McpCallResult(false, error.message?.take(400) ?: "MCP request failed.", "mcp_request_failed")
        }
    }

    private fun rpc(
        server: McpServerConfig,
        method: String,
        params: JSONObject,
        requestId: String?,
        session: McpSessionInfo?
    ): Pair<JSONObject, String?> {
        val endpoint = validateEndpoint(server.endpoint)
        val body = JSONObject().put("jsonrpc", "2.0").put("method", method)
        if (requestId != null) body.put("id", requestId)
        if (params.length() > 0) body.put("params", params)
        val connection = (URI(endpoint).toURL().openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            doOutput = true
            instanceFollowRedirects = false
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json, text/event-stream")
            setRequestProperty("MCP-Protocol-Version", session?.protocolVersion ?: "2025-03-26")
            session?.sessionId?.let { setRequestProperty("Mcp-Session-Id", it) }
            vault.read(server.id)?.takeIf { it.isNotBlank() }?.let { setRequestProperty("Authorization", "Bearer $it") }
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(StandardCharsets.UTF_8)) }
            val status = connection.responseCode
            if (status !in 200..299) error("MCP endpoint returned HTTP $status.")
            val responseSession = connection.getHeaderField("Mcp-Session-Id") ?: session?.sessionId
            val stream = connection.inputStream
            val raw = stream.bufferedReader().use { reader ->
                val out = StringBuilder()
                val buffer = CharArray(4096)
                while (true) {
                    val count = reader.read(buffer)
                    if (count < 0) break
                    if (out.length + count > 96_000) error("MCP response exceeds 96 KB.")
                    out.append(buffer, 0, count)
                }
                out.toString()
            }
            if (requestId == null) return JSONObject() to responseSession
            val json = if (raw.trimStart().startsWith("{")) JSONObject(raw) else {
                val data = raw.lineSequence().filter { it.startsWith("data:") }
                    .map { it.removePrefix("data:").trim() }
                    .lastOrNull { it.isNotBlank() } ?: error("MCP SSE response contained no JSON data.")
                JSONObject(data)
            }
            if (json.has("error")) {
                val message = json.optJSONObject("error")?.optString("message") ?: "MCP JSON-RPC error."
                error(message.take(400))
            }
            return json to responseSession
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        fun validateEndpoint(raw: String): String {
            val uri = URI(raw.trim())
            require(uri.scheme.equals("https", true)) { "MCP endpoint must use HTTPS." }
            val host = uri.host?.lowercase() ?: error("Enter a valid MCP server URL.")
            require(uri.userInfo == null && uri.query == null && uri.fragment == null) {
                "MCP URL cannot contain credentials, query parameters or fragments."
            }
            require(uri.port == -1 || uri.port == 443) { "Only standard HTTPS port is supported." }
            require(host != "localhost" && !host.endsWith(".localhost") && !host.endsWith(".local")) {
                "Local MCP servers are not supported on Android."
            }
            require(!host.matches(Regex("[0-9.]+")) && !host.contains(":")) {
                "MCP server must use a public hostname, not an IP address."
            }
            return raw.trim()
        }
    }
}

class McpServerStore(context: Context) {
    private val prefs = context.getSharedPreferences("jarvis_mcp_servers", Context.MODE_PRIVATE)

    fun list(): List<McpServerConfig> = runCatching {
        val array = org.json.JSONArray(prefs.getString("servers", "[]") ?: "[]")
        (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            McpServerConfig(item.getString("id"), item.getString("name"), item.getString("endpoint"))
        }
    }.getOrDefault(emptyList())

    fun save(server: McpServerConfig) {
        val next = list().filterNot { it.id == server.id } + server
        val array = JSONArray()
        next.forEach { array.put(JSONObject().put("id", it.id).put("name", it.name).put("endpoint", it.endpoint)) }
        prefs.edit().putString("servers", array.toString()).apply()
    }

    fun remove(id: String) {
        val next = list().filterNot { it.id == id }
        val array = JSONArray()
        next.forEach { array.put(JSONObject().put("id", it.id).put("name", it.name).put("endpoint", it.endpoint)) }
        prefs.edit().putString("servers", array.toString()).apply()
    }
}
