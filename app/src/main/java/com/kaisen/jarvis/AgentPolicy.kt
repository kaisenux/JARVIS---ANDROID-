package com.kaisen.jarvis

/**
 * Pure policy layer for future agent tools. This does not execute operations.
 * Callers must still enforce authorization at the actual execution boundary.
 */
enum class AgentOperation {
    READ_PROJECT,
    WRITE_FILE,
    DELETE_FILE,
    RUN_COMMAND,
    NETWORK_REQUEST,
    PUBLISH
}

data class PlannedOperation(
    val id: String,
    val operation: AgentOperation,
    val target: String
)

enum class PolicyDecision {
    ALLOW,
    REQUIRE_USER_APPROVAL,
    DENY
}

object AgentPolicy {
    private val requiredPermission = mapOf(
        AgentOperation.READ_PROJECT to "project.read",
        AgentOperation.WRITE_FILE to "project.write",
        AgentOperation.DELETE_FILE to "project.delete",
        AgentOperation.RUN_COMMAND to "terminal.execute",
        AgentOperation.NETWORK_REQUEST to "network.request",
        AgentOperation.PUBLISH to "content.publish"
    )

    private val approvalRequired = setOf(
        AgentOperation.WRITE_FILE,
        AgentOperation.DELETE_FILE,
        AgentOperation.RUN_COMMAND,
        AgentOperation.NETWORK_REQUEST,
        AgentOperation.PUBLISH
    )

    fun evaluate(
        planned: PlannedOperation,
        grantedPermissions: Set<String>,
        approvedOperationIds: Set<String>
    ): PolicyDecision {
        if (planned.id.isBlank() || planned.target.isBlank()) return PolicyDecision.DENY
        val permission = requiredPermission[planned.operation] ?: return PolicyDecision.DENY
        if (permission !in grantedPermissions) return PolicyDecision.DENY
        if (planned.operation in approvalRequired && planned.id !in approvedOperationIds) {
            return PolicyDecision.REQUIRE_USER_APPROVAL
        }
        return PolicyDecision.ALLOW
    }
}
