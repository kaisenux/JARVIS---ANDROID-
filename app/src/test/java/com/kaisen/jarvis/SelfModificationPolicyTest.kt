package com.kaisen.jarvis

import org.junit.Assert.assertEquals
import org.junit.Test

class SelfModificationPolicyTest {
    private val approved = setOf("change-1")

    @Test fun selfEditingRequiresDeveloperModeAndAuthenticatedOwner() {
        val request = SelfEditRequest("inspect-1", SelfEditAction.INSPECT_SOURCE, "app/src/MainActivity.kt")
        assertEquals(SelfEditDecision.DENY,
            SelfModificationPolicy.evaluate(request, false, true, emptySet()))
        assertEquals(SelfEditDecision.DENY,
            SelfModificationPolicy.evaluate(request, true, false, emptySet()))
        assertEquals(SelfEditDecision.ALLOW,
            SelfModificationPolicy.evaluate(request, true, true, emptySet()))
    }

    @Test fun proposingChangesDoesNotApplyThem() {
        val request = SelfEditRequest("proposal-1", SelfEditAction.PROPOSE_CHANGE, "app/src/MainActivity.kt")
        assertEquals(SelfEditDecision.ALLOW,
            SelfModificationPolicy.evaluate(request, true, true, emptySet()))
    }

    @Test fun applyingChangesRequiresMatchingApproval() {
        val request = SelfEditRequest("change-1", SelfEditAction.APPLY_CHANGE, "app/src/MainActivity.kt")
        assertEquals(SelfEditDecision.REQUIRE_EXPLICIT_APPROVAL,
            SelfModificationPolicy.evaluate(request, true, true, emptySet()))
        assertEquals(SelfEditDecision.ALLOW,
            SelfModificationPolicy.evaluate(request, true, true, approved))
    }

    @Test fun securityBoundaryChangesAlsoRequireApproval() {
        val request = SelfEditRequest("security-1", SelfEditAction.CHANGE_SECURITY_BOUNDARY, "app/src/AgentPolicy.kt")
        assertEquals(SelfEditDecision.REQUIRE_EXPLICIT_APPROVAL,
            SelfModificationPolicy.evaluate(request, true, true, emptySet()))
    }

    @Test fun traversalAndUnsupportedFilesAreDenied() {
        val traversal = SelfEditRequest("bad-1", SelfEditAction.INSPECT_SOURCE, "../secrets.txt")
        val unsupported = SelfEditRequest("bad-2", SelfEditAction.INSPECT_SOURCE, "app/run.sh")
        assertEquals(SelfEditDecision.DENY,
            SelfModificationPolicy.evaluate(traversal, true, true, emptySet()))
        assertEquals(SelfEditDecision.DENY,
            SelfModificationPolicy.evaluate(unsupported, true, true, emptySet()))
    }
}
