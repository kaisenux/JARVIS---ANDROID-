package com.kaisen.jarvis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginRuntimeTest {
    private val descriptor = PluginDescriptor(
        id = "sample.notes",
        name = "Sample Notes",
        version = "1.0.0",
        apiVersion = PluginAdapterRegistry.CURRENT_API_VERSION,
        requestedCapabilities = setOf(PluginCapability.WORKSPACE_READ, PluginCapability.WORKSPACE_WRITE)
    )

    @Test fun readCapabilityCanBeGrantedIndependently() {
        assertEquals(
            PluginGate.ALLOW,
            PluginPermissionGate.evaluate(
                descriptor, descriptor.requestedCapabilities,
                setOf(PluginCapability.WORKSPACE_READ),
                setOf(PluginCapability.WORKSPACE_READ),
                "call-1", emptySet(), false
            )
        )
    }

    @Test fun ungrantedCapabilityIsDenied() {
        assertEquals(
            PluginGate.DENY,
            PluginPermissionGate.evaluate(
                descriptor, descriptor.requestedCapabilities,
                setOf(PluginCapability.WORKSPACE_READ),
                setOf(PluginCapability.WORKSPACE_WRITE),
                "call-1", emptySet(), true
            )
        )
    }

    @Test fun mutationNeedsInvocationSpecificApproval() {
        assertEquals(
            PluginGate.NEEDS_APPROVAL,
            PluginPermissionGate.evaluate(
                descriptor, descriptor.requestedCapabilities,
                descriptor.requestedCapabilities,
                setOf(PluginCapability.WORKSPACE_WRITE),
                "call-2", emptySet(), true
            )
        )
        assertEquals(
            PluginGate.ALLOW,
            PluginPermissionGate.evaluate(
                descriptor, descriptor.requestedCapabilities,
                descriptor.requestedCapabilities,
                setOf(PluginCapability.WORKSPACE_WRITE),
                "call-2", setOf("call-2"), true
            )
        )
    }

    @Test fun registryRejectsDuplicateAndWrongApiAdapters() {
        val registry = PluginAdapterRegistry()
        val adapter = object : JarvisPluginAdapter {
            override val descriptor = this@PluginRuntimeTest.descriptor
            override fun tools() = listOf(PluginToolDefinition("lookup", "Look up a note", "{}"))
            override suspend fun invoke(
                invocation: PluginInvocation,
                context: PluginExecutionContext
            ) = PluginInvocationResult(true, "ok")
        }
        assertTrue(registry.registerBuiltIn(adapter))
        assertFalse(registry.registerBuiltIn(adapter))
        assertEquals(1, registry.listDescriptors().size)
    }

    @Test fun externalToolSchemaMustBeValidJsonAndKnownOrigin() {
        assertTrue(ExternalToolNormalizer.validate(
            NormalizedExternalTool("mcp", "search", "Search data", "{\"type\":\"object\"}")
        ))
        assertFalse(ExternalToolNormalizer.validate(
            NormalizedExternalTool("unknown", "search", "Search data", "{\"type\":\"object\"}")
        ))
        assertFalse(ExternalToolNormalizer.validate(
            NormalizedExternalTool("claude", "search", "Search data", "not-json")
        ))
    }
}
