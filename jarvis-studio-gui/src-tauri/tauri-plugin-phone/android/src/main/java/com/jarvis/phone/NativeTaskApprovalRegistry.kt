package com.jarvis.phone

import java.security.SecureRandom

/**
 * In-memory, one-shot approvals for native task execution.
 *
 * Approval is bound to the exact task id and trimmed goal. It expires quickly,
 * is consumed on the first attempt (including a mismatched attempt), and is never
 * persisted. The caller must obtain approval from a native Android UI before
 * issuing a token; a WebView-provided Boolean is not an approval.
 */
internal class NativeTaskApprovalRegistry(
    private val ttlMs: Long = DEFAULT_TTL_MS,
    private val random: SecureRandom = SecureRandom(),
) {
    private data class Approval(
        val taskId: String,
        val goal: String,
        val expiresAtMs: Long,
    )

    private val approvals = linkedMapOf<String, Approval>()

    init {
        require(ttlMs in 1L..MAX_TTL_MS) { "Approval lifetime must be between 1 ms and 2 minutes." }
    }

    @Synchronized
    fun issue(taskId: String, goal: String, nowMs: Long = System.currentTimeMillis()): String? {
        val normalizedTaskId = taskId.trim()
        val normalizedGoal = goal.trim()
        if (normalizedTaskId.isEmpty() || normalizedGoal.isEmpty()) return null

        purgeExpired(nowMs)
        // A new request invalidates any older approval for the same task.
        approvals.entries.removeAll { it.value.taskId == normalizedTaskId }
        if (approvals.size >= MAX_PENDING) return null

        val tokenBytes = ByteArray(TOKEN_BYTES).also(random::nextBytes)
        val token = tokenBytes.joinToString("") { "%02x".format(it) }
        approvals[token] = Approval(
            taskId = normalizedTaskId,
            goal = normalizedGoal,
            expiresAtMs = nowMs + ttlMs,
        )
        return token
    }

    @Synchronized
    fun consume(token: String, taskId: String, goal: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (token.isBlank()) return false
        // Remove before validation so every token can be attempted only once.
        val approval = approvals.remove(token) ?: return false
        if (nowMs >= approval.expiresAtMs) return false
        return approval.taskId == taskId.trim() && approval.goal == goal.trim()
    }

    @Synchronized
    fun invalidateTask(taskId: String) {
        approvals.entries.removeAll { it.value.taskId == taskId.trim() }
    }

    @Synchronized
    private fun purgeExpired(nowMs: Long) {
        approvals.entries.removeAll { nowMs >= it.value.expiresAtMs }
    }

    companion object {
        const val DEFAULT_TTL_MS = 60_000L
        const val MAX_TTL_MS = 120_000L
        private const val TOKEN_BYTES = 32
        private const val MAX_PENDING = 32
    }
}
