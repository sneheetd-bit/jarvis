package com.jarvis.phone

import java.net.URLEncoder

/**
 * Builds the official WhatsApp click-to-chat URL without executing any chat action.
 * Opening the URL may prefill a draft; only the user can send or start a call.
 */
internal object WhatsAppLinkPolicy {
    private val internationalDigits = Regex("^[0-9]{8,15}$")

    fun chatUrl(digits: String, text: String? = null): String? {
        if (!internationalDigits.matches(digits)) return null
        if (text != null && (text.isBlank() || text.length > MAX_MESSAGE_CHARS)) return null

        val base = "https://api.whatsapp.com/send?phone=$digits"
        if (text == null) return base

        val encoded = runCatching {
            URLEncoder.encode(text, "UTF-8").replace("+", "%20")
        }.getOrNull() ?: return null
        return "$base&text=$encoded"
    }

    const val MAX_MESSAGE_CHARS = 2_000
}
