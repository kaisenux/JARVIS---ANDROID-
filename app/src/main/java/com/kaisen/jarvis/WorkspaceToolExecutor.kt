package com.kaisen.jarvis

import android.content.Context
import android.net.Uri

data class ToolExecutionResult(
    val success: Boolean,
    val message: String,
    val content: String? = null
)

class WorkspaceToolExecutor(
    private val context: Context,
    private val treeUri: Uri,
    private val grantedPermissions: Set<String>
) {
    fun readFile(plan: PlannedOperation): ToolExecutionResult {
        if (plan.operation != AgentOperation.READ_PROJECT ||
            !WorkspacePath.isSafeRelativePath(plan.target)) {
            return ToolExecutionResult(false, "Invalid read plan")
        }
        val decision = AgentPolicy.evaluate(plan, grantedPermissions, emptySet())
        if (decision != PolicyDecision.ALLOW) return ToolExecutionResult(false, decision.name)
        return runCatching {
            val file = WorkspaceStorage.findFile(context, treeUri, plan.target) ?: error("File not found")
            require(file.isFile) { "Target is not a file" }
            ToolExecutionResult(true, "Read " + plan.target, WorkspaceStorage.read(context, file.uri))
        }.getOrElse { ToolExecutionResult(false, it.message ?: "Read failed") }
    }

    fun writeFile(plan: PlannedOperation, content: String, approvedOperationIds: Set<String>): ToolExecutionResult {
        if (plan.operation != AgentOperation.WRITE_FILE ||
            !WorkspacePath.isSafeRelativePath(plan.target)) {
            return ToolExecutionResult(false, "Invalid write plan")
        }
        val decision = AgentPolicy.evaluate(plan, grantedPermissions, approvedOperationIds)
        if (decision != PolicyDecision.ALLOW) return ToolExecutionResult(false, decision.name)
        return runCatching {
            WorkspaceStorage.write(context, treeUri, plan.target, content)
            ToolExecutionResult(true, "Saved " + plan.target)
        }.getOrElse { ToolExecutionResult(false, it.message ?: "Write failed") }
    }

    fun deleteFile(plan: PlannedOperation, approvedOperationIds: Set<String>): ToolExecutionResult {
        if (plan.operation != AgentOperation.DELETE_FILE ||
            !WorkspacePath.isSafeRelativePath(plan.target)) {
            return ToolExecutionResult(false, "Invalid delete plan")
        }
        val decision = AgentPolicy.evaluate(plan, grantedPermissions, approvedOperationIds)
        if (decision != PolicyDecision.ALLOW) return ToolExecutionResult(false, decision.name)
        return runCatching {
            val file = WorkspaceStorage.findFile(context, treeUri, plan.target) ?: error("File not found")
            require(file.isFile) { "Target is not a file" }
            check(file.delete()) { "File could not be deleted" }
            ToolExecutionResult(true, "Deleted " + plan.target)
        }.getOrElse { ToolExecutionResult(false, it.message ?: "Delete failed") }
    }
}
