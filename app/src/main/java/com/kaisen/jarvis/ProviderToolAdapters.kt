package com.kaisen.jarvis

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.nio.charset.StandardCharsets

data class ProviderToolCall(
    val id: String,
    val name: String,
    val argumentsJson: String
)

data class ProviderToolTurn(
    val text: String,
    val toolCalls: List<ProviderToolCall>,
    val rawAssistantMessage: JSONObject
)

data class ProviderToolMessage(
    val role: String,
    val content: String
)

interface ProviderToolAdapter {
    suspend fun complete(
        model: String,
        apiKey: String,
        messages: List<ProviderToolMessage>,
        tools: List<NormalizedExternalTool>
    ): ProviderToolTurn

    fun appendToolResults(
        history: MutableList<ProviderToolMessage>,
        turn: ProviderToolTurn,
        results: List<Pair<ProviderToolCall, String>>
    )
}

/** OpenAI Chat Completions tool-calling adapter, including compatible endpoints. */
class OpenAiToolAdapter(
    private val baseUrl: String = "https://api.openai.com/v1",
    private val connectTimeoutMs: Int = 15_000,
    private val readTimeoutMs: Int = 60_000,
    private val beforeRequest: () -> Unit = {}
) : ProviderToolAdapter {
    override suspend fun complete(
        model: String,
        apiKey: String,
        messages: List<ProviderToolMessage>,
        tools: List<NormalizedExternalTool>
    ): ProviderToolTurn = withContext(Dispatchers.IO) {
        require(model.isNotBlank() && apiKey.isNotBlank()) { "Provider model and API key are required." }
        val endpoint = validateBaseUrl(baseUrl) + "/chat/completions"
        val messagesJson = JSONArray()
        messages.takeLast(8).forEach { message ->
            when (message.role) {
                "assistant_tool_calls" -> {
                    val stored = JSONObject(message.content)
                    val assistant = JSONObject().put("role", "assistant")
                        .put("content", stored.opt("content") ?: JSONObject.NULL)
                        .put("tool_calls", stored.getJSONArray("tool_calls"))
                    messagesJson.put(assistant)
                }
                "tool" -> {
                    val stored = JSONObject(message.content)
                    messagesJson.put(JSONObject().put("role", "tool")
                        .put("tool_call_id", stored.getString("tool_call_id"))
                        .put("name", stored.optString("name"))
                        .put("content", stored.optString("content")))
                }
                else -> messagesJson.put(JSONObject().put("role", message.role).put("content", message.content))
            }
        }
        val body = JSONObject().put("model", model).put("messages", messagesJson).put("stream", false)
            .put("max_completion_tokens", 256)
        if (tools.isNotEmpty()) {
            val toolArray = JSONArray()
            tools.forEach { toolArray.put(ExternalToolImporters.toOpenAiFunction(it)) }
            body.put("tools", toolArray).put("tool_choice", "auto")
        }
        beforeRequest()
        val raw = post(endpoint, apiKey, body, "Bearer")
        val message = raw.getJSONArray("choices").getJSONObject(0).getJSONObject("message")
        val callsJson = message.optJSONArray("tool_calls") ?: JSONArray()
        val calls = (0 until callsJson.length()).map { index ->
            val call = callsJson.getJSONObject(index)
            val function = call.getJSONObject("function")
            val args = function.optString("arguments", "{}")
            require(args.length <= 32_000 && runCatching { JSONObject(args) }.isSuccess) {
                "Provider returned invalid tool arguments."
            }
            ProviderToolCall(call.optString("id"), function.optString("name"), args)
        }
        val content = message.opt("content")
        ProviderToolTurn(if (content == null || content == JSONObject.NULL) "" else content.toString(), calls, message)
    }

    override fun appendToolResults(
        history: MutableList<ProviderToolMessage>,
        turn: ProviderToolTurn,
        results: List<Pair<ProviderToolCall, String>>
    ) {
        // Tool call metadata is serialized into a compact marker message for the
        // neutral conversation model; the adapter reconstructs native messages below.
        history.add(ProviderToolMessage("assistant_tool_calls", turn.rawAssistantMessage.toString()))
        results.forEach { (call, output) ->
            history.add(ProviderToolMessage("tool", JSONObject().put("tool_call_id", call.id).put("name", call.name).put("content", output.take(2_000)).toString()))
        }
    }

    companion object {
        fun validateBaseUrl(raw: String): String {
            val uri = URI(raw.trim())
            require(uri.scheme.equals("https", true)) { "Provider endpoint must use HTTPS." }
            val host = uri.host?.lowercase() ?: error("Invalid provider hostname.")
            require(uri.userInfo == null && uri.query == null && uri.fragment == null) { "Remove URL credentials, query and fragment." }
            require(uri.port == -1 || uri.port == 443) { "Only standard HTTPS port is supported." }
            require(host != "localhost" && !host.endsWith(".localhost") && !host.endsWith(".local") &&
                !host.matches(Regex("[0-9.]+")) && !host.contains(":")) { "Local or IP provider endpoints are not supported." }
            return raw.trim().trimEnd('/').removeSuffix("/chat/completions")
        }

        internal fun post(endpoint: String, apiKey: String, body: JSONObject, authScheme: String): JSONObject {
            val connection = (URI(endpoint).toURL().openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 15_000
                readTimeout = 60_000
                doOutput = true
                instanceFollowRedirects = false
                setRequestProperty("Authorization", "$authScheme $apiKey")
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "application/json")
            }
            try {
                connection.outputStream.use { it.write(body.toString().toByteArray(StandardCharsets.UTF_8)) }
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val raw = stream?.bufferedReader()?.use { it.readText().take(1_000_000) }.orEmpty()
                if (status !in 200..299) {
                    val message = runCatching { JSONObject(raw).optJSONObject("error")?.optString("message") }.getOrNull()
                    error(message?.takeIf { it.isNotBlank() }?.take(300) ?: "Provider returned HTTP $status.")
                }
                return JSONObject(raw)
            } finally {
                connection.disconnect()
            }
        }
    }
}

/** Native Anthropic Messages API adapter with tool_use/tool_result block handling. */
class ClaudeToolAdapter(
    private val endpoint: String = "https://api.anthropic.com/v1/messages",
    private val beforeRequest: () -> Unit = {}
) : ProviderToolAdapter {
    override suspend fun complete(
        model: String,
        apiKey: String,
        messages: List<ProviderToolMessage>,
        tools: List<NormalizedExternalTool>
    ): ProviderToolTurn = withContext(Dispatchers.IO) {
        require(model.isNotBlank() && apiKey.isNotBlank()) { "Claude model and API key are required." }
        val url = validateEndpoint(endpoint)
        val messagesJson = JSONArray()
        messages.filter { it.role == "user" || it.role == "assistant" }.takeLast(8).forEach { message ->
            val content = if (message.content.trimStart().startsWith("[")) {
                runCatching { JSONArray(message.content) }.getOrElse { message.content }
            } else message.content
            messagesJson.put(JSONObject().put("role", message.role).put("content", content))
        }
        val body = JSONObject().put("model", model).put("max_tokens", 256).put("messages", messagesJson)
        if (tools.isNotEmpty()) {
            val array = JSONArray()
            tools.forEach { array.put(ExternalToolImporters.toClaudeTool(it)) }
            body.put("tools", array)
        }
        beforeRequest()
        val connection = (URI(url).toURL().openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = 15_000
            readTimeout = 60_000
            doOutput = true
            instanceFollowRedirects = false
            setRequestProperty("x-api-key", apiKey)
            setRequestProperty("anthropic-version", "2023-06-01")
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
        }
        try {
            connection.outputStream.use { it.write(body.toString().toByteArray(StandardCharsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val raw = stream?.bufferedReader()?.use { it.readText().take(1_000_000) }.orEmpty()
            if (status !in 200..299) {
                val message = runCatching { JSONObject(raw).optJSONObject("error")?.optString("message") }.getOrNull()
                error(message?.takeIf { it.isNotBlank() }?.take(300) ?: "Claude returned HTTP $status.")
            }
            val response = JSONObject(raw)
            val blocks = response.optJSONArray("content") ?: JSONArray()
            val calls = mutableListOf<ProviderToolCall>()
            val text = StringBuilder()
            for (index in 0 until blocks.length()) {
                val block = blocks.getJSONObject(index)
                when (block.optString("type")) {
                    "text" -> if (block.optString("text").isNotBlank()) text.append(block.optString("text"))
                    "tool_use" -> {
                        val input = block.optJSONObject("input") ?: JSONObject()
                        calls.add(ProviderToolCall(block.optString("id"), block.optString("name"), input.toString()))
                    }
                }
            }
            ProviderToolTurn(text.toString(), calls, response)
        } finally {
            connection.disconnect()
        }
    }

    override fun appendToolResults(
        history: MutableList<ProviderToolMessage>,
        turn: ProviderToolTurn,
        results: List<Pair<ProviderToolCall, String>>
    ) {
        val assistantBlocks = JSONArray()
        if (turn.text.isNotBlank()) assistantBlocks.put(JSONObject().put("type", "text").put("text", turn.text))
        turn.toolCalls.forEach { call ->
            assistantBlocks.put(JSONObject().put("type", "tool_use").put("id", call.id)
                .put("name", call.name).put("input", JSONObject(call.argumentsJson)))
        }
        history.add(ProviderToolMessage("assistant", assistantBlocks.toString()))
        val resultBlocks = JSONArray()
        results.forEach { (call, output) ->
            resultBlocks.put(JSONObject().put("type", "tool_result").put("tool_use_id", call.id).put("content", output.take(2_000)))
        }
        history.add(ProviderToolMessage("user", resultBlocks.toString()))
    }

    companion object {
        fun validateEndpoint(raw: String): String {
            val uri = URI(raw.trim())
            require(uri.scheme.equals("https", true)) { "Claude endpoint must use HTTPS." }
            val host = uri.host?.lowercase() ?: error("Invalid Claude hostname.")
            require(host == "api.anthropic.com") { "Claude API calls must use api.anthropic.com." }
            require(uri.userInfo == null && uri.query == null && uri.fragment == null) { "Invalid Claude endpoint URL." }
            return raw.trim()
        }
    }
}

/**
 * Bounded multi-turn tool loop. The caller supplies UI-backed approval and a
 * trusted executor. The model never executes tools directly.
 */
object ProviderToolOrchestrator {
    const val MAX_ROUNDS = 5
    const val MAX_TOOLS_PER_ROUND = 6

    suspend fun run(
        adapter: ProviderToolAdapter,
        model: String,
        apiKey: String,
        initialMessages: List<ProviderToolMessage>,
        tools: List<NormalizedExternalTool>,
        approve: suspend (ProviderToolCall, NormalizedExternalTool) -> Boolean,
        execute: suspend (ProviderToolCall, NormalizedExternalTool) -> String
    ): String {
        require(tools.all { ExternalToolNormalizer.validate(it) }) { "An enabled tool has an invalid definition." }
        require(tools.map { it.name }.toSet().size == tools.size) { "Enabled tool names must be unique." }
        val history = initialMessages.toMutableList()
        repeat(MAX_ROUNDS) {
            val turn = adapter.complete(model, apiKey, history, tools)
            if (turn.toolCalls.isEmpty()) return turn.text
            require(turn.toolCalls.size <= MAX_TOOLS_PER_ROUND) { "Provider requested too many tool calls." }
            val results = mutableListOf<Pair<ProviderToolCall, String>>()
            for (call in turn.toolCalls) {
                if (call.id.isBlank() || call.id.length > 128 ||
                    !call.name.matches(Regex("[A-Za-z][A-Za-z0-9_.-]{0,63}"))) {
                    results.add(call to "Provider returned an invalid tool-call identifier or name.")
                    continue
                }
                val tool = tools.firstOrNull { it.name == call.name }
                if (tool == null) {
                    results.add(call to "Tool not found or not enabled.")
                    continue
                }
                val output = if (!ExternalToolNormalizer.validateArguments(tool, call.argumentsJson)) {
                    "Tool arguments did not match the declared input schema."
                } else if (approve(call, tool)) {
                    runCatching { execute(call, tool) }.getOrElse { "Tool failed: ${it.message?.take(250) ?: "unknown error"}" }
                } else {
                    "User denied this tool call."
                }
                results.add(call to output)
            }
            adapter.appendToolResults(history, turn, results)
        }
        error("Tool loop reached its five-round limit.")
    }
}
