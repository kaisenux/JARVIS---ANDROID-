package com.kaisen.jarvis

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProviderToolAdaptersTest {
    @Test fun validatesProviderEndpoints() {
        assertEquals(
            "https://api.openai.com/v1",
            OpenAiToolAdapter.validateBaseUrl("https://api.openai.com/v1/chat/completions")
        )
        assertEquals(
            "https://api.anthropic.com/v1/messages",
            ClaudeToolAdapter.validateEndpoint("https://api.anthropic.com/v1/messages")
        )
        assertFalse(runCatching { OpenAiToolAdapter.validateBaseUrl("http://api.example.com/v1") }.isSuccess)
        assertFalse(runCatching { ClaudeToolAdapter.validateEndpoint("https://proxy.example.com/v1/messages") }.isSuccess)
        assertFalse(runCatching { McpHttpClient.validateEndpoint("http://localhost:3000/mcp") }.isSuccess)
    }

    @Test fun orchestratorRequiresApprovalAndPassesToolResultBack() = runBlocking {
        val tool = NormalizedExternalTool("mcp", "lookup", "Look up a record", """{"type":"object"}""")
        var rounds = 0
        val adapter = object : ProviderToolAdapter {
            override suspend fun complete(
                model: String,
                apiKey: String,
                messages: List<ProviderToolMessage>,
                tools: List<NormalizedExternalTool>
            ): ProviderToolTurn {
                rounds++
                return if (rounds == 1) {
                    ProviderToolTurn("", listOf(ProviderToolCall("call-1", "lookup", "{}")), org.json.JSONObject())
                } else {
                    assertTrue(messages.any { it.role == "tool" || (it.role == "user" && it.content.contains("tool_result")) })
                    ProviderToolTurn("Finished with tool result.", emptyList(), org.json.JSONObject())
                }
            }

            override fun appendToolResults(
                history: MutableList<ProviderToolMessage>,
                turn: ProviderToolTurn,
                results: List<Pair<ProviderToolCall, String>>
            ) {
                history.add(ProviderToolMessage("tool", results.single().second))
            }
        }
        var executed = false
        val output = ProviderToolOrchestrator.run(
            adapter, "model", "secret", listOf(ProviderToolMessage("user", "Find a record")),
            listOf(tool),
            approve = { _, _ -> true },
            execute = { _, _ -> executed = true; "record-42" }
        )
        assertEquals("Finished with tool result.", output)
        assertTrue(executed)
        assertEquals(2, rounds)
    }

    @Test fun deniedToolIsNotExecuted() = runBlocking {
        val tool = NormalizedExternalTool("claude", "deleteRecord", "Delete record", """{"type":"object"}""")
        val adapter = object : ProviderToolAdapter {
            override suspend fun complete(model: String, apiKey: String, messages: List<ProviderToolMessage>, tools: List<NormalizedExternalTool>) =
                if (messages.size == 1) ProviderToolTurn("", listOf(ProviderToolCall("x", "deleteRecord", "{}")), org.json.JSONObject())
                else ProviderToolTurn("Cancelled safely.", emptyList(), org.json.JSONObject())

            override fun appendToolResults(history: MutableList<ProviderToolMessage>, turn: ProviderToolTurn, results: List<Pair<ProviderToolCall, String>>) {
                history.add(ProviderToolMessage("tool", results.single().second))
            }
        }
        var executed = false
        val output = ProviderToolOrchestrator.run(
            adapter, "model", "secret", listOf(ProviderToolMessage("user", "Delete it")),
            listOf(tool), approve = { _, _ -> false },
            execute = { _, _ -> executed = true; "deleted" }
        )
        assertEquals("Cancelled safely.", output)
        assertFalse(executed)
    }
}
