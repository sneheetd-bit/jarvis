package com.jarvis.phone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WhatsAppLinkPolicyTest {
    @Test
    fun buildsChatLinkForInternationalNumber() {
        assertEquals(
            "https://api.whatsapp.com/send?phone=919876543210",
            WhatsAppLinkPolicy.chatUrl("919876543210"),
        )
    }

    @Test
    fun encodesMessageWithoutChangingItsMeaning() {
        assertEquals(
            "https://api.whatsapp.com/send?phone=919876543210&text=Hello%2C%20A%2BB%20%26%20C",
            WhatsAppLinkPolicy.chatUrl("919876543210", "Hello, A+B & C"),
        )
    }

    @Test
    fun encodesMarathiAndEmojiAsUtf8() {
        assertEquals(
            "https://api.whatsapp.com/send?phone=919876543210&text=%E0%A4%A8%E0%A4%AE%E0%A4%B8%E0%A5%8D%E0%A4%A4%E0%A5%87%20%F0%9F%91%8B",
            WhatsAppLinkPolicy.chatUrl("919876543210", "नमस्ते 👋"),
        )
    }

    @Test
    fun rejectsInvalidRecipientNumbers() {
        assertNull(WhatsAppLinkPolicy.chatUrl(""))
        assertNull(WhatsAppLinkPolicy.chatUrl("+919876543210"))
        assertNull(WhatsAppLinkPolicy.chatUrl("919876543210;rm"))
        assertNull(WhatsAppLinkPolicy.chatUrl("1234567"))
        assertNull(WhatsAppLinkPolicy.chatUrl("1234567890123456"))
    }

    @Test
    fun rejectsBlankOrOversizedDrafts() {
        assertNull(WhatsAppLinkPolicy.chatUrl("919876543210", "   "))
        assertNull(WhatsAppLinkPolicy.chatUrl("919876543210", "x".repeat(2_001)))
    }

    @Test
    fun acceptsMaximumDraftLength() {
        assertEquals(
            "https://api.whatsapp.com/send?phone=919876543210&text=" + "x".repeat(2_000),
            WhatsAppLinkPolicy.chatUrl("919876543210", "x".repeat(2_000)),
        )
    }
}
