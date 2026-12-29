package com.boat.dashcamcompanion.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogRedactTest {

    private val secret = "S3cretPw99"

    private fun assertHidden(out: String) {
        assertFalse("secret still in: $out", out.contains(secret))
        assertTrue("no mask in: $out", out.contains("***"))
    }

    @Test
    fun wifiInfoAnswerIsHiddenCompletely() {
        // some firmware puts "name:password" in a plain <String>
        val body = "<Function><Cmd>3029</Cmd><Status>0</Status><String>boAt_F1:$secret</String></Function>"
        assertEquals("***", LogRedact.reply("/?custom=1&cmd=3029", body))
    }

    @Test
    fun newWifiPasswordIsHiddenInRequestAndAnswer() {
        val path = "/?custom=1&cmd=3004&str=$secret"
        assertEquals("/?custom=1&cmd=3004&str=***", LogRedact.path(path))
        assertEquals("***", LogRedact.reply(path, "<String>$secret</String>"))
    }

    @Test
    fun appApiParamListAnswerMasksThePassword() {
        // /app/getparamvalue?param=all, as read out by the debug probe screen
        val body = "{\"result\":0,\"params\":[{\"name\":\"wifi_pwd\",\"value\":\"$secret\"},{\"name\":\"wifi_ssid\",\"value\":\"boAt_F1\"}]}"
        assertHidden(LogRedact.reply("/app/getparamvalue?param=all", body))
    }

    @Test
    fun otherCommandsAreLoggedUnchanged() {
        val path = "/?custom=1&cmd=3005&str=2026-12-24"
        val body = "<Function><Cmd>3005</Cmd><Status>0</Status></Function>"
        assertEquals(path, LogRedact.path(path))
        assertEquals(body, LogRedact.reply(path, body))
    }

    @Test
    fun passwordTagsAreMaskedInAnyXml() {
        assertEquals("<SSID>boAt</SSID><PASSPHRASE>***</PASSPHRASE>",
            LogRedact.text("<SSID>boAt</SSID><PASSPHRASE>$secret</PASSPHRASE>"))
        assertHidden(LogRedact.text("<Password>$secret"))          // cut off, no closing tag
    }

    @Test
    fun jsonSecretsAreMasked() {
        assertEquals("{\"accessToken\":\"***\",\"userId\":\"42\"}",
            LogRedact.text("{\"accessToken\":\"$secret\",\"userId\":\"42\"}"))
        assertHidden(LogRedact.text("{\"refresh_token\": \"$secret"))
        assertHidden(LogRedact.text("{\"wifi_pwd\":\"a\\\"$secret\"}"))
        assertHidden(LogRedact.text("{\"name\":\"wifi_pwd\",\"value\":\"$secret\"}"))
        assertEquals("{\"otp\":\"***\"}", LogRedact.text("{\"otp\":123456}"))
    }

    @Test
    fun tokensAndApiKeysAreMaskedWithoutAFieldName() {
        assertEquals("Authorization: Bearer ***", LogRedact.text("Authorization: Bearer $secret"))
        assertEquals("Value *** of type String", LogRedact.text("Value eyJhbGciOi.eyJzdWIi.c2ln_x-1 of type String"))
        assertEquals("bad key ***", LogRedact.text("bad key AIza" + "SyA1234567890abcdef"))
        assertEquals("bad key ***", LogRedact.text("bad key sk-" + "proj-abcd****wxyz"))
        assertEquals("https://x.test/v1?key=***&a=1", LogRedact.text("https://x.test/v1?key=$secret&a=1"))
    }

    @Test
    fun ordinaryTextAndEmptyInputAreKept() {
        assertEquals("Unable to resolve host", LogRedact.text("Unable to resolve host"))
        assertEquals("", LogRedact.text(null))
        assertEquals("", LogRedact.reply("/?custom=1&cmd=3014", null))
    }
}
