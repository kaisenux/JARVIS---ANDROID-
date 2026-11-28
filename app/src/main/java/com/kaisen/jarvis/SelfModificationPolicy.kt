package com.kaisen.jarvis

/**
 * Authorization gate for JARVIS self-modification workflows.
 *
 * The booleans must come from a trusted authentication/authorization layer.
 * This class is a policy check, not an authentication mechanism.
 */
enum class SelfEditAction {
    INSPECT_SOURCE,
    PROPOSE_CHANGE,
    APPLY_CHANGE,
    BUILD_UPDATE,
    CHANGE_SECURITY_BOUNDARY
}

data class SelfEditRequest(
    val id: String,
    val action: SelfEditAction,
    val relativePath: String
)

enum class SelfEditDecision {
    ALLOW,
    REQUIRE_EXPLICIT_APPROVAL,
    DENY
}

object SelfModificationPolicy {
    private val allowedExtensions = setOf(
        "kt", "kts", "java", "xml", "json", "toml", "md", "properties", "pro"
    )

    fun evaluate(
        request: SelfEditRequest,
        developerModeEnabled: Boolean,
        ownerAuthenticated: Boolean,
        approvedRequestIds: Set<String>
    ): SelfEditDecision {
        if (request.id.isBlank() || !isSafeRelativePath(request.relativePath)) {
            return SelfEditDecision.DENY
        }
        if (!developerModeEnabled || !ownerAuthenticated) return SelfEditDecision.DENY

        val path = request.relativePath.replace('\\\\', '/')
        val extension = path.substringAfterLast('.', "").lowercase()
        if (extension !in allowedExtensions) return SelfEditDecision.DENY

        return when (request.action) {
            SelfEditAction.INSPECT_SOURCE -> SelfEditDecision.ALLOW
            SelfEditAction.PROPOSE_CHANGE -> SelfEditDecision.ALLOW
            SelfEditAction.APPLY_CHANGE,
            SelfEditAction.BUILD_UPDATE,
            SelfEditAction.CHANGE_SECURITY_BOUNDARY ->
                if (request.id in approvedRequestIds) SelfEditDecision.ALLOW
                else SelfEditDecision.REQUIRE_EXPLICIT_APPROVAL
        }
    }

    private fun isSafeRelativePath(value: String): Boolean {
        if (value.isBlank() || value.length > 240) return false
        if (value.startsWith('/') || value.startsWith('\\\\')) return false
        if (value.contains(':') || value.contains('\\\\')) return false
        val segments = value.split('/')
        return segments.all { it.isNotBlank() && it != "." && it != ".." }
    }
}
