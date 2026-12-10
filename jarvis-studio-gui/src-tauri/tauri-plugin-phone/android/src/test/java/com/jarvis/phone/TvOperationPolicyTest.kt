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

    @Test fun textRejectsShellSyntaxAndBoundsLength() {
        assertNotNull(valid("type_text", text = "hello world"))
        assertNull(valid("type_text", text = "hello; reboot"))
        assertNull(valid("type_text", text = "hello\nreboot"))
        assertNull(valid("type_text", text = "x".repeat(121)))
    }

    @Test fun mediaLinksRequireKnownServiceAndValidIds() {
        assertNotNull(valid("launch_media_link", service = "youtube", contentId = "abcdefghijk"))
        assertNull(valid("launch_media_link", service = "youtube", contentId = "abc;reboot"))
        assertNotNull(valid("launch_media_link", service = "netflix", contentId = "12345678"))
        assertNull(valid("launch_media_link", service = "unknown", contentId = "12345678"))
    }

    @Test fun unknownOperationsAreRejected() {
        assertNull(valid("shell", text = "echo ok"))
        assertNull(valid("arbitrary_command", text = "id"))
    }

    private fun command(operation: String, value: Int = 0) =
        TvOperationPolicy.validate(TvOperationPolicy.Request(operation, value = value))!!.command

    private fun valid(
        operation: String,
        value: Int = 0,
        text: String = "",
        packageName: String = "",
        service: String = "",
        contentId: String = "",
    ) = TvOperationPolicy.validate(
        TvOperationPolicy.Request(operation, value, text, packageName, service, contentId),
    )
}
