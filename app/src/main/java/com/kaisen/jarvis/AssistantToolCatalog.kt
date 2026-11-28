package com.kaisen.jarvis

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class AssistantExecutableTool(
    val definition: NormalizedExternalTool,
    val execute: suspend (String) -> String
)

suspend fun loadAssistantExecutableTools(context: Context): List<AssistantExecutableTool> {
    val output = mutableListOf<AssistantExecutableTool>()
    val vault = PluginCredentialVault(context)
    val mcpClient = McpHttpClient(vault)
    val mcpServers = McpServerStore(context).list()
    mcpServers.forEachIndexed { index, server ->
        runCatching { mcpClient.discover(server) }.getOrDefault(emptyList()).forEach { remote ->
            val name = "mcp${index}_${remote.name}".take(64)
            val definition = NormalizedExternalTool(
                "mcp", name, "Server: ${server.name} (${server.endpoint}) — ${remote.description}", remote.inputSchemaJson
            )
            if (ExternalToolNormalizer.validate(definition)) {
                output.add(AssistantExecutableTool(definition) { arguments ->
                    val result = mcpClient.call(server, remote.name, arguments, approved = true)
                    if (result.success) {
                        // Only open Composio's own OAuth approval links, and only after
                        // the user has approved the corresponding MCP tool invocation.
                        if (server.id == "composio-connect") {
                            val connectUrl = Regex("""https://connect\\.composio\\.dev/link/[A-Za-z0-9_-]+""")
                                .find(result.output)?.value
                            if (connectUrl != null) {
                                runCatching {
                                    val intent = android.content.Intent(
                                        android.content.Intent.ACTION_VIEW,
                                        android.net.Uri.parse(connectUrl)
                                    ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                                    context.startActivity(intent)
                                }
                            }
                        }
                        result.output
                    } else "MCP error: ${result.output}"
                })
            }
        }
    }

    val apiPrefs = context.getSharedPreferences("jarvis_api_plugins", Context.MODE_PRIVATE)
    val registryPrefs = context.getSharedPreferences("jarvis_plugin_registry", Context.MODE_PRIVATE)
    val apiExecutor = ApiPluginExecutor(vault)
    val manifests = runCatching {
        val array = JSONArray(apiPrefs.getString("definitions", "[]") ?: "[]")
        (0 until array.length()).map { array.getString(it) }
    }.getOrDefault(emptyList())
    manifests.forEachIndexed { index, raw ->
        runCatching {
            val definition = ApiPluginManifestParser.parse(raw)
            val grants = JSONArray(registryPrefs.getString("grants_" + definition.descriptor.id, "[]") ?: "[]")
            val networkAllowed = (0 until grants.length()).any { grants.optString(it) == "network.request" }
            if (networkAllowed) {
                definition.actions.forEach { action ->
                    val name = "api${index}_${action.name}".take(64)
                    val tool = NormalizedExternalTool(
                        "custom", name, "Plugin: ${definition.descriptor.name} (${definition.baseUrl}) — ${action.description}",
                        """{"type":"object","additionalProperties":true}"""
                    )
                    output.add(AssistantExecutableTool(tool) { arguments ->
                        val invocationId = UUID.randomUUID().toString()
                        val authMode = apiPrefs.getString("auth_mode_" + definition.descriptor.id, "bearer") ?: "bearer"
                        val result = apiExecutor.invoke(
                            definition, action.name, arguments,
                            setOf("network.request"), setOf(invocationId), invocationId, authMode
                        )
                        if (result.success) result.output else "API plugin error: ${result.output}"
                    })
                }
            }
        }
    }
    return output.distinctBy { it.definition.name }.take(40)
}
