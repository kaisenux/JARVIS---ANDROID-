package com.kaisen.jarvis

import org.json.JSONArray
import org.json.JSONObject

/**
 * Converts supported vendor tool-definition shapes into JARVIS's neutral
 * description format. This imports schemas only; it does not authenticate to
 * those vendors or execute their tools.
 */
object ExternalToolImporters {
    fun fromClaudeTools(raw: String): List<NormalizedExternalTool> {
        val array = JSONArray(raw)
        return (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            NormalizedExternalTool(
                origin = "claude",
                name = item.optString("name"),
                description = item.optString("description"),
                inputSchemaJson = item.optJSONObject("input_schema")?.toString() ?: "{}"
            ).also { require(ExternalToolNormalizer.validate(it)) { "Invalid Claude tool definition at index $index." } }
        }
    }

    fun fromOpenAiTools(raw: String): List<NormalizedExternalTool> {
        val array = JSONArray(raw)
        return (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            require(item.optString("type") == "function") { "Only OpenAI function tools are supported." }
            val function = item.optJSONObject("function") ?: error("Missing function definition.")
            NormalizedExternalTool(
                origin = "chatgpt",
                name = function.optString("name"),
                description = function.optString("description"),
                inputSchemaJson = function.optJSONObject("parameters")?.toString() ?: "{}"
            ).also { require(ExternalToolNormalizer.validate(it)) { "Invalid OpenAI function definition at index $index." } }
        }
    }

    fun fromMcpTools(raw: String): List<NormalizedExternalTool> {
        val root = JSONObject(raw)
        val array = root.optJSONArray("tools") ?: error("MCP response must contain a tools array.")
        return (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            NormalizedExternalTool(
                origin = "mcp",
                name = item.optString("name"),
                description = item.optString("description"),
                inputSchemaJson = item.optJSONObject("inputSchema")?.toString() ?: "{}"
            ).also { require(ExternalToolNormalizer.validate(it)) { "Invalid MCP tool definition at index $index." } }
        }
    }

    fun toOpenAiFunction(tool: NormalizedExternalTool): JSONObject {
        require(ExternalToolNormalizer.validate(tool))
        return JSONObject()
            .put("type", "function")
            .put("function", JSONObject()
                .put("name", tool.name)
                .put("description", tool.description)
                .put("parameters", JSONObject(tool.inputSchemaJson)))
    }

    fun toClaudeTool(tool: NormalizedExternalTool): JSONObject {
        require(ExternalToolNormalizer.validate(tool))
        return JSONObject()
            .put("name", tool.name)
            .put("description", tool.description)
            .put("input_schema", JSONObject(tool.inputSchemaJson))
    }
}
