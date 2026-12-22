package com.jarvis.phone

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CommActionPolicyTest {
    @Test
    fun whatsappAlwaysRequiresVisibleUserMediatedDraft() {
        assertFalse(CommActionPolicy.usesNotificationReply("whatsapp"))
        assertFalse(CommActionPolicy.usesNotificationReply("WhatsApp"))
        assertFalse(CommActionPolicy.usesNotificationReply("WHATSAPP"))
    }

    @Test
    fun otherMessagingAppsMayUseTheirReplyableNotification() {
        assertTrue(CommActionPolicy.usesNotificationReply("telegram"))
        assertTrue(CommActionPolicy.usesNotificationReply("signal"))
    }
}
