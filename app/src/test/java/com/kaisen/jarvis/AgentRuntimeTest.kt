package com.kaisen.jarvis

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentRuntimeTest {
    @Test fun acceptsSmallWorkspacePlan() {
        val plan = AgentPlan(
            goal = "Update the app title",
            calls = listOf(
                AgentToolCall("read1", AgentTool.READ_FILE, "src/Main.kt"),
                AgentToolCall("write1", AgentTool.WRITE_FILE, "src/Main.kt", "package sample")
            )
        )
        assertTrue(AgentPlanValidator.validate(plan).valid)
    }

    @Test fun rejectsTooManyActions() {
        val calls = (1..9).map { AgentToolCall("read$it", AgentTool.READ_FILE, "file$it.txt") }
        assertFalse(AgentPlanValidator.validate(AgentPlan("Inspect files", calls)).valid)
    }

    @Test fun rejectsDuplicateActionIds() {
        val calls = listOf(
            AgentToolCall("same", AgentTool.READ_FILE, "a.txt"),
            AgentToolCall("same", AgentTool.READ_FILE, "b.txt")
        )
        assertFalse(AgentPlanValidator.validate(AgentPlan("Inspect files", calls)).valid)
    }

    @Test fun rejectsTraversalAndAbsolutePaths() {
        assertFalse(AgentPlanValidator.validate(AgentPlan(
            "Read file", listOf(AgentToolCall("read", AgentTool.READ_FILE, "../secrets.txt"))
        )).valid)
        assertFalse(AgentPlanValidator.validate(AgentPlan(
            "Read file", listOf(AgentToolCall("read", AgentTool.READ_FILE, "/secrets.txt"))
        )).valid)
    }

    @Test fun writeMustIncludeBoundedContent() {
        assertFalse(AgentPlanValidator.validate(AgentPlan(
            "Write file", listOf(AgentToolCall("write", AgentTool.WRITE_FILE, "a.txt"))
        )).valid)
        assertFalse(AgentPlanValidator.validate(AgentPlan(
            "Write file", listOf(AgentToolCall("write", AgentTool.WRITE_FILE, "a.txt", "x".repeat(64_001)))
        )).valid)
    }

    @Test fun readAndDeleteCannotCarryContent() {
        assertFalse(AgentPlanValidator.validate(AgentPlan(
            "Read file", listOf(AgentToolCall("read", AgentTool.READ_FILE, "a.txt", "unexpected"))
        )).valid)
    }
}
