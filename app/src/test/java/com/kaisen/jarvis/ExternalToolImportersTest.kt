package com.kaisen.jarvis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalToolImportersTest {
    @Test fun importsClaudeToolSchema() {
        val tools = ExternalToolImporters.fromClaudeTools(
            """[{"name":"lookup","description":"Find a record","input_schema":{"type":"object","properties":{"id":{"type":"string"}}}}]"""
        )
        assertEquals("lookup", tools.single().name)
        assertEquals("claude", tools.single().origin)
        assertTrue(ExternalToolNormalizer.validate(tools.single()))
    }

    @Test fun importsOpenAiFunctionSchema() {
        val tools = ExternalToolImporters.fromOpenAiTools(
            """[{"type":"function","function":{"name":"lookup","description":"Find a record","parameters":{"type":"object"}}}]"""
        )
        assertEquals("chatgpt", tools.single().origin)
        assertEquals("lookup", tools.single().name)
        assertEquals("function", ExternalToolImporters.toOpenAiFunction(tools.single()).optString("type"))
    }

    @Test fun importsMcpToolList() {
        val tools = ExternalToolImporters.fromMcpTools(
            """{"tools":[{"name":"search","description":"Search records","inputSchema":{"type":"object"}}]}"""
        )
        assertEquals("mcp", tools.single().origin)
        assertEquals("search", tools.single().name)
        assertEquals("search", ExternalToolImporters.toClaudeTool(tools.single()).optString("name"))
    }

    @Test fun rejectsInvalidVendorDefinitions() {
        assertTrue(runCatching {
            ExternalToolImporters.fromOpenAiTools("""[{"type":"not-a-function"}]""")
        }.isFailure)
        assertTrue(runCatching {
            ExternalToolImporters.fromClaudeTools("""[{"name":"bad name","description":"x","input_schema":{}}]""")
        }.isFailure)
    }
}
