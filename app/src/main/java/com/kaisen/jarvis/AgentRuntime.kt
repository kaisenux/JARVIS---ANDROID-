package com.kaisen.jarvis

/**
 * First bounded tool-runtime layer for the coding agent.
 *
 * Plans are data, never executable code. The runtime deliberately supports only
 * workspace file operations; shell, arbitrary network access and publishing are
 * not part of this runtime.
 */
enum class AgentTool {
    READ_FILE,
    WRITE_FILE,
    DELETE_FILE
}

data class AgentToolCall(
    val id: String,
    val tool: AgentTool,
    val target: String,
    val content: String? = null
)

data class AgentPlan(
    val goal: String,
    val calls: List<AgentToolCall>
)

data class AgentPlanValidation(
    val valid: Boolean,
    val error: String? = null
)

object AgentPlanValidator {
    const val MAX_CALLS = 8
    const val MAX_GOAL_CHARS = 1_000
    const val MAX_FILE_CONTENT_CHARS = 64_000
    private val idPattern = Regex("[A-Za-z0-9_-]{1,64}")

    fun validate(plan: AgentPlan): AgentPlanValidation {
        if (plan.goal.isBlank() || plan.goal.length > MAX_GOAL_CHARS) {
            return AgentPlanValidation(false, "The task description is empty or too long.")
        }
        if (plan.calls.isEmpty()) return AgentPlanValidation(false, "The plan contains no file actions.")
        if (plan.calls.size > MAX_CALLS) return AgentPlanValidation(false, "The plan exceeds the $MAX_CALLS-action limit.")

        val ids = mutableSetOf<String>()
        for (call in plan.calls) {
            if (!idPattern.matches(call.id) || !ids.add(call.id)) {
                return AgentPlanValidation(false, "Action IDs must be unique and use letters, numbers, _ or -.")
            }
            if (!WorkspacePath.isSafeRelativePath(call.target)) {
                return AgentPlanValidation(false, "An action contains an unsafe workspace path.")
            }
            when (call.tool) {
                AgentTool.READ_FILE, AgentTool.DELETE_FILE -> {
                    if (call.content != null) {
                        return AgentPlanValidation(false, "Read and delete actions cannot include file content.")
                    }
                }
                AgentTool.WRITE_FILE -> {
                    if (call.content == null) {
                        return AgentPlanValidation(false, "A write action must include file content.")
                    }
                    if (call.content.length > MAX_FILE_CONTENT_CHARS) {
                        return AgentPlanValidation(false, "A file change exceeds the 64,000-character limit.")
                    }
                }
            }
        }
        return AgentPlanValidation(true)
    }
}

/**
 * Executes one validated action at a time. Mutating actions remain blocked until
 * the caller supplies approval for that exact action ID. The caller must present
 * the target and proposed content to the user before granting that approval.
 */
class AgentRunSession(
    val plan: AgentPlan,
    private val executor: WorkspaceToolExecutor
) {
    private var currentIndex = 0
    private var stopped = false

    val isFinished: Boolean
        get() = stopped || currentIndex >= plan.calls.size

    val currentCall: AgentToolCall?
        get() = if (isFinished) null else plan.calls[currentIndex]

    fun executeCurrent(approvedOperationIds: Set<String> = emptySet()): ToolExecutionResult {
        if (stopped) return ToolExecutionResult(false, "This agent run has been stopped.")
        val validation = AgentPlanValidator.validate(plan)
        if (!validation.valid) {
            stopped = true
            return ToolExecutionResult(false, validation.error ?: "Invalid agent plan.")
        }
        val call = currentCall ?: return ToolExecutionResult(false, "There are no remaining actions.")
        val operation = when (call.tool) {
            AgentTool.READ_FILE -> AgentOperation.READ_PROJECT
            AgentTool.WRITE_FILE -> AgentOperation.WRITE_FILE
            AgentTool.DELETE_FILE -> AgentOperation.DELETE_FILE
        }
        val planned = PlannedOperation(call.id, operation, call.target)
        val result = when (call.tool) {
            AgentTool.READ_FILE -> executor.readFile(planned)
            AgentTool.WRITE_FILE -> executor.writeFile(planned, call.content.orEmpty(), approvedOperationIds)
            AgentTool.DELETE_FILE -> executor.deleteFile(planned, approvedOperationIds)
        }
        // An approval request does not advance the run; the same action is retried
        // after the user explicitly approves it. Failed/denied actions stop the run.
        when {
            result.success -> currentIndex += 1
            result.message == PolicyDecision.REQUIRE_USER_APPROVAL.name -> Unit
            else -> stopped = true
        }
        return result
    }

    fun stop() {
        stopped = true
    }
}
