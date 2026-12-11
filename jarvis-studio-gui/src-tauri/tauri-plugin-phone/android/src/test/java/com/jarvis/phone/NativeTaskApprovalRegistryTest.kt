package com.jarvis.phone

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeTaskApprovalRegistryTest {
    @Test
    fun approvalIsBoundToExactTaskAndGoalAndCanBeConsumedOnlyOnce() {
        val registry = NativeTaskApprovalRegistry()
        val token = registry.issue("task-1", "Send this exact message", nowMs = 1_000L)

        assertNotNull(token)
        assertFalse(registry.consume(token!!, "task-2", "Send this exact message", nowMs = 1_001L))
        // A mismatched attempt consumes the token; it cannot be replayed with corrected values.
        assertFalse(registry.consume(token, "task-1", "Send this exact message", nowMs = 1_002L))
    }

    @Test
    fun matchingApprovalSucceedsOnce() {
        val registry = NativeTaskApprovalRegistry()
        val token = registry.issue("task-1", "Send this exact message", nowMs = 1_000L)!!

        assertTrue(registry.consume(token, "task-1", "Send this exact message", nowMs = 1_001L))
        assertFalse(registry.consume(token, "task-1", "Send this exact message", nowMs = 1_002L))
    }

    @Test
    fun approvalIsBoundToRiskLevelAndOnlyR2CanBeIssued() {
        val registry = NativeTaskApprovalRegistry()
        val token = registry.issue("task-1", "Send this exact message", risk = "R2", nowMs = 1_000L)!!

        assertFalse(registry.consume(token, "task-1", "Send this exact message", risk = "R1", nowMs = 1_001L))
        assertFalse(registry.issue("task-2", "Open Settings", risk = "R1", nowMs = 1_002L) != null)
    }

    @Test
    fun approvalExpiresAtItsDeadline() {
        val registry = NativeTaskApprovalRegistry(ttlMs = 500L)
        val token = registry.issue("task-1", "Send this exact message", nowMs = 1_000L)!!

        assertFalse(registry.consume(token, "task-1", "Send this exact message", nowMs = 1_500L))
    }

    @Test
    fun changedGoalAndWhitespaceNormalizationAreHandledSafely() {
        val registry = NativeTaskApprovalRegistry()
        val token = registry.issue(" task-1 ", "  Send message A  ", nowMs = 1_000L)!!

        assertFalse(registry.consume(token, "task-1", "Send message B", nowMs = 1_001L))

        val second = registry.issue(" task-1 ", "  Send message A  ", nowMs = 2_000L)!!
        assertTrue(registry.consume(second, "task-1", "Send message A", nowMs = 2_001L))
    }

    @Test
    fun newRequestForSameTaskInvalidatesEarlierApproval() {
        val registry = NativeTaskApprovalRegistry()
        val first = registry.issue("task-1", "Goal A", nowMs = 1_000L)!!
        val second = registry.issue("task-1", "Goal B", nowMs = 1_001L)!!

        assertNotEquals(first, second)
        assertFalse(registry.consume(first, "task-1", "Goal A", nowMs = 1_002L))
        assertTrue(registry.consume(second, "task-1", "Goal B", nowMs = 1_002L))
    }

    @Test
    fun expiryOverflowFailsClosed() {
        val registry = NativeTaskApprovalRegistry(ttlMs = 60_000L)

        assertNull(registry.issue("task-1", "Send message", nowMs = Long.MAX_VALUE - 10L))
    }

    @Test
    fun invalidatingTaskRevokesOnlyItsPendingApprovals() {
        val registry = NativeTaskApprovalRegistry()
        val revoked = registry.issue("task-1", "Send message A", nowMs = 1_000L)!!
        val retained = registry.issue("task-2", "Send message B", nowMs = 1_001L)!!

        registry.invalidateTask(" task-1 ")

        assertFalse(registry.consume(revoked, "task-1", "Send message A", nowMs = 1_002L))
        assertTrue(registry.consume(retained, "task-2", "Send message B", nowMs = 1_002L))
    }

    @Test
    fun approvalIsBoundToExactTaskJournalRevision() {
        val registry = NativeTaskApprovalRegistry()
        val token = registry.issue(
            "task-1", "Send this exact message", eventSeq = 7L, nowMs = 1_000L,
        )!!

        // A lifecycle transition (including suspend followed by resume) advances eventSeq.
        assertFalse(registry.consume(
            token, "task-1", "Send this exact message", eventSeq = 9L, nowMs = 1_001L,
        ))
    }

    @Test
    fun negativeJournalRevisionCannotBeApproved() {
        val registry = NativeTaskApprovalRegistry()

        assertNull(registry.issue(
            "task-1", "Send this exact message", eventSeq = -1L, nowMs = 1_000L,
        ))
    }

    @Test
    fun invalidRequestsAndUnknownTokensAreRejected() {
        val registry = NativeTaskApprovalRegistry()

        assertFalse(registry.issue("", "Goal", nowMs = 1_000L) != null)
        assertFalse(registry.issue("task-1", " ", nowMs = 1_000L) != null)
        assertFalse(registry.consume("unknown", "task-1", "Goal", nowMs = 1_001L))
    }
}
