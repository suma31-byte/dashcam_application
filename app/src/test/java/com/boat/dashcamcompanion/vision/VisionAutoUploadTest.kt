package com.boat.dashcamcompanion.vision

import android.content.SharedPreferences
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Proxy

/** Photos may go to Google automatically only after the user switches it on. */
class VisionAutoUploadTest {

    /** Read-only settings holding [values]. */
    private fun prefs(vararg values: Pair<String, Any>): SharedPreferences {
        val map = values.toMap()
        return Proxy.newProxyInstance(javaClass.classLoader, arrayOf(SharedPreferences::class.java)) { _, method, args ->
            when (method.name) {
                "getBoolean", "getString" -> map[args[0]] ?: args[1]
                else -> throw UnsupportedOperationException(method.name)
            }
        } as SharedPreferences
    }

    @Test
    fun nothingIsUploadedByDefault() {
        assertFalse(VisionVerifier.autoCheckEnabled(prefs()))
    }

    @Test
    fun enteringAKeyDoesNotSwitchUploadOn() {
        assertFalse(VisionVerifier.autoCheckEnabled(prefs("gemini_key" to "k", "provider" to "gemini")))
    }

    @Test
    fun oldAutomaticSettingDoesNotCount() {
        // earlier versions stored auto=true when a key was saved, without the user choosing it
        assertFalse(VisionVerifier.autoCheckEnabled(prefs("gemini_key" to "k", "auto" to true)))
    }

    @Test
    fun uploadsOnlyWhenSwitchedOnAndAKeyIsSet() {
        assertTrue(VisionVerifier.autoCheckEnabled(prefs("gemini_key" to "k", "gemini_auto_upload" to true)))
        assertFalse(VisionVerifier.autoCheckEnabled(prefs("gemini_auto_upload" to true)))
    }

    @Test
    fun ollamaOnOwnServerIsUnchanged() {
        assertTrue(VisionVerifier.autoCheckEnabled(prefs("provider" to "ollama")))
        assertFalse(VisionVerifier.autoCheckEnabled(prefs("provider" to "ollama", "auto" to false)))
    }
}
