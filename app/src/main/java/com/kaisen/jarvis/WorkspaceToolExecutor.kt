package com.kaisen.jarvis

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile

data class ToolExecutionResult(
    val success: Boolean,
    val message: String,
    val content: String? = null
)

/**
 * Executes only named files inside the user-selected tree.
 * It deliberately provides no shell, arbitrary path, or network execution.
 */
class WorkspaceToolExecutor(
    private val context: Context,
    private val treeUri: Uri,
    private val grantedPermissions: Set<String>
) {
    fun readFile(plan: PlannedOperation): ToolExecutionResult {
        if (plan.operation != AgentOperation.READ_PROJECT || !isSafeName(plan.target)) {
            return ToolExecutionResult(false, "Invalid read plan")
        }
        val decision = AgentPolicy.evaluate(plan, grantedPermissions, emptySet())
        if (decision != PolicyDecision.ALLOW) return ToolExecutionResult(false, decision.name)
        return runCatching {
            val root = DocumentFile.fromTreeUri(context, treeUri) ?: error("Workspace unavailable")
            val file = root.findFile(plan.target) ?: error("File not found")
            require(file.isFile) { "Target is not a file" }
            ToolExecutionResult(true, "Read ${plan.target}", WorkspaceStorage.read(context, file.uri))
        }.getOrElse { ToolExecutionResult(false, it.message ?: "Read failed") }
    }

    fun writeFile(plan: PlannedOperation, content: String, approvedOperationIds: Set<String>): ToolExecutionResult {
        if (plan.operation != AgentOperation.WRITE_FILE || !isSafeName(plan.target)) {
            return ToolExecutionResult(false, "Invalid write plan")
        }
        val decision = AgentPolicy.evaluate(plan, grantedPermissions, approvedOperationIds)
        if (decision != PolicyDecision.ALLOW) return ToolExecutionResult(false, decision.name)
        return runCatching {
            WorkspaceStorage.write(context, treeUri, plan.target, content)
            ToolExecutionResult(true, "Saved ${plan.target}")
        }.getOrElse { ToolExecutionResult(false, it.message ?: "Write failed") }
    }

    fun deleteFile(plan: PlannedOperation, approvedOperationIds: Set<String>): ToolExecutionResult {
        if (plan.operation != AgentOperation.DELETE_FILE || !isSafeName(plan.target)) {
            return ToolExecutionResult(false, "Invalid delete plan")
        }
        val decision = AgentPolicy.evaluate(plan, grantedPermissions, approvedOperationIds)
        if (decision != PolicyDecision.ALLOW) return ToolExecutionResult(false, decision.name)
        return runCatching {
            val root = DocumentFile.fromTreeUri(context, treeUri) ?: error("Workspace unavailable")
            val file = root.findFile(plan.target) ?: error("File not found")
            require(file.isFile) { "Target is not a file" }
            check(file.delete()) { "File could not be deleted" }
            ToolExecutionResult(true, "Deleted ${plan.target}")
        }.getOrElse { ToolExecutionResult(false, it.message ?: "Delete failed") }
    }

    private fun isSafeName(name: String): Boolean =
        name.isNotBlank() && name.length <= 120 && name != "." && name != ".." &&
            !name.contains('/') && !name.contains('\\')
}
