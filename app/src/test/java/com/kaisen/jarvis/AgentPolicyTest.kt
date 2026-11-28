package com.kaisen.jarvis

import org.junit.Assert.assertEquals
import org.junit.Test

class AgentPolicyTest {
    @Test fun readIsAllowedWithPermission() {
        val op = PlannedOperation("read-1", AgentOperation.READ_PROJECT, "workspace")
        assertEquals(PolicyDecision.ALLOW, AgentPolicy.evaluate(op, setOf("project.read"), emptySet()))
    }

    @Test fun writeRequiresExplicitApproval() {
        val op = PlannedOperation("write-1", AgentOperation.WRITE_FILE, "src/Main.kt")
        assertEquals(PolicyDecision.REQUIRE_USER_APPROVAL, AgentPolicy.evaluate(op, setOf("project.write"), emptySet()))
        assertEquals(PolicyDecision.ALLOW, AgentPolicy.evaluate(op, setOf("project.write"), setOf("write-1")))
    }

    @Test fun missingPermissionIsDeniedEvenWhenApproved() {
        val op = PlannedOperation("command-1", AgentOperation.RUN_COMMAND, "./gradlew test")
        assertEquals(PolicyDecision.DENY, AgentPolicy.evaluate(op, emptySet(), setOf("command-1")))
    }

    @Test fun invalidPlanIsDenied() {
        val op = PlannedOperation("", AgentOperation.READ_PROJECT, "")
        assertEquals(PolicyDecision.DENY, AgentPolicy.evaluate(op, setOf("project.read"), emptySet()))
    }
}
