package com.jarvis.phone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TvOperationPolicyTest {
    @Test fun fixedReadOperationsAreAvailable() {
        assertEquals("dumpsys media_session", command("read_media_sessions"))
        assertEquals("ip -o link", command("read_network_interfaces"))
    }

    @Test fun numericOperationsAreBounded() {
        assertEquals("media volume --stream 3 --set 75", command("set_volume", value = 75))
        assertNull(valid("set_volume", value = 101))
        assertNotNull(valid("send_key", value = 24))
        assertNull(valid("send_key", value = 999))
    }

    @Test fun packageNamesCannotInjectCommands() {
        assertNotNull(valid("launch_app", packageName = "com.example.player"))
        assertNull(valid("launch_app", packageName = "com.example;reboot"))
        assertNull(valid("read_app_process", packageName = "com.example\$(id)"))
    }

    @Test fun typedControllerFallbackOperationsAreClosedAndFixed() {
        assertEquals(
            "monkey -p com.example.player -c android.intent.category.LEANBACK_LAUNCHER 1",
            command("launch_app_leanback", packageName = "com.example.player"),
        )
        assertEquals(
            "monkey -p com.example.player -c android.intent.category.LAUNCHER 1",
            command("launch_app_launcher", packageName = "com.example.player"),
        )
        assertEquals("cmd media_session dispatch play-pause", command("dispatch_play_pause"))
        assertEquals("media dispatch play-pause", command("dispatch_legacy_play_pause"))
        assertEquals("cmd media_session dispatch next", command("dispatch_next"))
        assertEquals("media dispatch next", command("dispatch_legacy_next"))
        assertEquals("cmd media_session dispatch previous", command("dispatch_previous"))
        assertEquals("media dispatch previous", command("dispatch_legacy_previous"))
        assertEquals("cmd media_session dispatch mute", command("dispatch_mute"))
        assertEquals("cmd audio set-volume-mute 3 toggle", command("audio_mute_toggle"))
        assertNull(valid("launch_app_launcher", packageName = "com.example;reboot"))
        assertEquals("cmd media_session dispatch play-pause", command("dispatch_play_pause", text = "reboot"))
    }

    @Test fun youtubeSearchIsEncodedAndBounded() {
        assertEquals(
            "am start -a android.intent.action.VIEW -d 'https://www.youtube.com/results?search_query=red+velvet+cake' com.google.android.youtube.tv",
            command("search_youtube", text = "red velvet cake", service = "youtube"),
        )
        assertNull(valid("search_youtube", text = "x".repeat(201), service = "youtube"))
        assertEquals(
            "am start -a android.intent.action.VIEW -d 'https://www.youtube.com/results?search_query=hello%3B+reboot' com.google.android.youtube.tv",
            command("search_youtube", text = "hello; reboot", service = "youtube"),
        )
        assertNull(valid("search_youtube", text = "hello", service = "netflix"))
    }

    @Test fun textRejectsShellSyntaxAndBoundsLength() {
        assertNotNull(valid("type_text", text = "hello world"))
        assertNotNull(valid("type_text", text = "don't \"stop\""))
        assertNull(valid("type_text", text = "hello; reboot"))
        assertNull(valid("type_text", text = "hello\nreboot"))
        assertNull(valid("type_text", text = "x".repeat(121)))
    }

    @Test fun shellQuotingEscapesEmbeddedSingleQuotes() {
        assertEquals("'don'\\''t'", TvOperationPolicy.quoteShell("don't"))
        assertEquals("input text 'don'\\''t%sstay'", command("type_text", text = "don't stay"))
    }

    @Test fun mediaLinksRequireKnownServiceAndValidIds() {
        assertNotNull(valid("launch_media_link", service = "youtube", contentId = "abcdefghijk"))
        assertNull(valid("launch_media_link", service = "youtube", contentId = "abc;reboot"))
        assertNotNull(valid("launch_media_link", service = "netflix", contentId = "12345678", contentKind = "watch"))
        assertNull(valid("launch_media_link", service = "unknown", contentId = "12345678"))
    }

    @Test fun mediaLinksPreservePlaybackSemanticsAndRejectInvalidArguments() {
        val youtube = TvOperationPolicy.validate(
            TvOperationPolicy.Request("launch_media_link", value = 90, service = "youtube", contentId = "abcdefghijk"),
        )
        assertEquals(
            "am start -a android.intent.action.VIEW -d 'https://www.youtube.com/watch?v=abcdefghijk&t=90s' com.google.android.youtube.tv",
            youtube?.command,
        )
        assertNull(TvOperationPolicy.validate(
            TvOperationPolicy.Request("launch_media_link", value = 86401, service = "youtube", contentId = "abcdefghijk"),
        ))

        val netflix = TvOperationPolicy.validate(
            TvOperationPolicy.Request("launch_media_link", service = "netflix", contentId = "12345678", contentKind = "watch"),
        )
        assertEquals(
            "am start -a android.intent.action.VIEW -d 'https://www.netflix.com/watch/12345678' -f 0x30000000 -e source 30 -n com.netflix.ninja/.MainActivity",
            netflix?.command,
        )
        assertNull(TvOperationPolicy.validate(
            TvOperationPolicy.Request("launch_media_link", service = "netflix", contentId = "12345678"),
        ))
        assertNull(TvOperationPolicy.validate(
            TvOperationPolicy.Request("launch_media_link", service = "netflix", contentId = "12345678", contentKind = "unknown"),
        ))
    }

    @Test fun unknownOperationsAreRejected() {
        assertNull(valid("shell", text = "echo ok"))
        assertNull(valid("arbitrary_command", text = "id"))
    }

    private fun command(
        operation: String,
        value: Int = 0,
        text: String = "",
        packageName: String = "",
        service: String = "",
        contentId: String = "",
        contentKind: String = "",
    ) = TvOperationPolicy.validate(
        TvOperationPolicy.Request(operation, value, text, packageName, service, contentId, contentKind),
    )!!.command

    private fun valid(
        operation: String,
        value: Int = 0,
        text: String = "",
        packageName: String = "",
        service: String = "",
        contentId: String = "",
        contentKind: String = "",
    ) = TvOperationPolicy.validate(
        TvOperationPolicy.Request(operation, value, text, packageName, service, contentId, contentKind),
    )
}
