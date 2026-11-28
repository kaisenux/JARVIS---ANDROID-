package com.kaisen.jarvis

/**
 * Normalized plugin contract. Imported manifests and external tool schemas are
 * descriptions only; they never become executable code automatically.
 */
enum class PluginCapability {
    WORKSPACE_READ,
    WORKSPACE_WRITE,
    WORKSPACE_DELETE,
    DESIGN_READ,
    DESIGN_WRITE,
    NETWORK
}

data class PluginDescriptor(
    val id: String,
    val name: String,
    val version: String,
    val apiVersion: Int,
    val requestedCapabilities: Set<PluginCapability>,
    val sourceFormat: String = "jarvis"
)

data class PluginToolDefinition(
    val name: String,
    val description: String,
    val inputSchemaJson: String
)

data class PluginInvocation(
    val pluginId: String,
    val toolName: String,
    val argumentsJson: String,
    val invocationId: String
)

data class PluginInvocationResult(
    val success: Boolean,
    val output: String,
    val errorCode: String? = null
)

data class PluginExecutionContext(
    val descriptor: PluginDescriptor,
    val grantedCapabilities: Set<PluginCapability>,
    val approvedInvocationIds: Set<String>
)

/**
 * Only adapters compiled into JARVIS and explicitly registered by the host may
 * run in this initial runtime. Imported third-party code is never loaded.
 */
interface JarvisPluginAdapter {
    val descriptor: PluginDescriptor
    fun tools(): List<PluginToolDefinition>
    suspend fun invoke(
        invocation: PluginInvocation,
        context: PluginExecutionContext
    ): PluginInvocationResult
}

enum class PluginGate {
    ALLOW,
    NEEDS_APPROVAL,
    DENY
}

object PluginPermissionGate {
    fun evaluate(
        descriptor: PluginDescriptor,
        required: Set<PluginCapability>,
        granted: Set<PluginCapability>,
        invocationId: String,
        approvedInvocationIds: Set<String>,
        mutating: Boolean
    ): PluginGate {
        if (descriptor.id.isBlank() || invocationId.isBlank()) return PluginGate.DENY
        if (required.isEmpty() || !descriptor.requestedCapabilities.containsAll(required)) return PluginGate.DENY
        if (!granted.containsAll(required)) return PluginGate.DENY
        if (mutating && invocationId !in approvedInvocationIds) return PluginGate.NEEDS_APPROVAL
        return PluginGate.ALLOW
    }
}

class PluginAdapterRegistry {
    private val adapters = linkedMapOf<String, JarvisPluginAdapter>()

    fun registerBuiltIn(adapter: JarvisPluginAdapter): Boolean {
        val id = adapter.descriptor.id
        if (!id.matches(Regex("[a-zA-Z0-9][a-zA-Z0-9._-]{1,79}"))) return false
        if (adapter.descriptor.apiVersion != CURRENT_API_VERSION) return false
        if (adapter.tools().any { !isValidTool(it) }) return false
        if (adapters.containsKey(id)) return false
        adapters[id] = adapter
        return true
    }

    fun find(pluginId: String): JarvisPluginAdapter? = adapters[pluginId]

    fun listDescriptors(): List<PluginDescriptor> = adapters.values.map { it.descriptor }

    companion object {
        const val CURRENT_API_VERSION = 1
        private fun isValidTool(tool: PluginToolDefinition): Boolean =
            tool.name.matches(Regex("[a-zA-Z][a-zA-Z0-9_.-]{0,63}")) &&
                tool.description.isNotBlank() && tool.description.length <= 1_000 &&
                tool.inputSchemaJson.length <= 16_000
    }
}

/**
 * A format-neutral representation for external tools. Claude, MCP and
 * ChatGPT-derived definitions must be converted to this model by reviewed
 * importers. Conversion does not grant permissions or make a tool runnable.
 */
data class NormalizedExternalTool(
    val origin: String,
    val name: String,
    val description: String,
    val inputSchemaJson: String
)

object ExternalToolNormalizer {
    private val acceptedOrigins = setOf("mcp", "claude", "chatgpt", "custom")

    fun validate(tool: NormalizedExternalTool): Boolean {
        if (tool.origin.lowercase() !in acceptedOrigins) return false
        if (!tool.name.matches(Regex("[a-zA-Z][a-zA-Z0-9_.-]{0,63}"))) return false
        if (tool.description.isBlank() || tool.description.length > 1_000) return false
        if (tool.inputSchemaJson.isBlank() || tool.inputSchemaJson.length > 16_000) return false
        return runCatching {
            val schema = org.json.JSONObject(tool.inputSchemaJson)
            schema.optString("type", "object") == "object"
        }.getOrDefault(false)
    }

    fun validateArguments(tool: NormalizedExternalTool, argumentsJson: String): Boolean = runCatching {
        if (!validate(tool) || argumentsJson.length > 32_000) return false
        val schema = org.json.JSONObject(tool.inputSchemaJson)
        val args = org.json.JSONObject(argumentsJson)
        val properties = schema.optJSONObject("properties") ?: org.json.JSONObject()
        val required = schema.optJSONArray("required") ?: org.json.JSONArray()
        for (i in 0 until required.length()) {
            if (!args.has(required.optString(i))) return false
        }
        if (schema.optBoolean("additionalProperties").not() && schema.has("additionalProperties")) {
            val keys = args.keys()
            while (keys.hasNext()) if (!properties.has(keys.next())) return false
        }
        val keys = args.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val property = properties.optJSONObject(key) ?: continue
            val type = property.optString("type")
            val value = args.opt(key)
            val valid = when (type) {
                "string" -> value is String
                "number" -> value is Number
                "integer" -> value is Number && value.toString().toDoubleOrNull()?.let { it % 1.0 == 0.0 } == true
                "boolean" -> value is Boolean
                "object" -> value is org.json.JSONObject
                "array" -> value is org.json.JSONArray
                "null" -> value == org.json.JSONObject.NULL
                else -> true
            }
            if (!valid) return false
        }
        true
    }.getOrDefault(false)
}
