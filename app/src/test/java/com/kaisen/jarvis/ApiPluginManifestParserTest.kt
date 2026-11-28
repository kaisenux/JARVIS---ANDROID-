package com.kaisen.jarvis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFailsWith
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiPluginManifestParserTest {
    private fun manifest(
        baseUrl: String = "https://api.example.com/v1",
        actionPath: String = "/notes"
    ) = """
        {
          "id":"example.notes",
          "name":"Example Notes",
          "version":"1.0.0",
          "apiVersion":1,
          "baseUrl":"$baseUrl",
          "permissions":["network.request"],
          "actions":[
            {"name":"listNotes","description":"List notes","method":"GET","path":"$actionPath"},
            {"name":"createNote","description":"Create a note","method":"POST","path":"/notes"}
          ]
        }
    """.trimIndent()

    @Test fun parsesValidHttpsConnector() {
        val parsed = ApiPluginManifestParser.parse(manifest())
        assertEquals("example.notes", parsed.descriptor.id)
        assertEquals(2, parsed.actions.size)
        assertEquals("GET", parsed.actions.first().method)
    }

    @Test fun rejectsHttpAndLocalEndpoints() {
        assertFailsWith<IllegalArgumentException> { ApiPluginManifestParser.parse(manifest("http://api.example.com")) }
        assertFailsWith<IllegalArgumentException> { ApiPluginManifestParser.parse(manifest("https://localhost")) }
        assertFailsWith<IllegalArgumentException> { ApiPluginManifestParser.parse(manifest("https://192.168.1.5")) }
    }

    @Test fun rejectsPathTraversalAndUnsupportedMethods() {
        assertFailsWith<IllegalArgumentException> { ApiPluginManifestParser.parse(manifest(actionPath = "/../admin")) }
        val invalidMethod = manifest().replace("\"GET\"", "\"DELETE\"")
        assertFailsWith<IllegalArgumentException> { ApiPluginManifestParser.parse(invalidMethod) }
    }

    @Test fun rejectsUnknownPermissionsAndDuplicateActions() {
        val unknown = manifest().replace("\"network.request\"", "\"terminal.execute\"")
        assertFailsWith<IllegalArgumentException> { ApiPluginManifestParser.parse(unknown) }
        val duplicate = manifest().replace("\"createNote\"", "\"listNotes\"")
        assertFailsWith<IllegalArgumentException> { ApiPluginManifestParser.parse(duplicate) }
    }

    @Test fun normalizesBaseUrlWithoutTrailingSlash() {
        val parsed = ApiPluginManifestParser.parse(manifest(baseUrl = "https://api.example.com/v1/"))
        assertTrue(parsed.baseUrl.endsWith("/v1"))
    }
}
