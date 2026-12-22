package com.jarvis.phone

/**
 * App-specific communication handoff policy.
 *
 * WhatsApp must always open a visible, prefilled draft so the user can review
 * the recipient and message before tapping Send. Its notification RemoteInput
 * action is not an acceptable substitute for that review.
 */
internal object CommActionPolicy {
    fun usesNotificationReply(app: String): Boolean =
        !app.equals("whatsapp", ignoreCase = true)
}
