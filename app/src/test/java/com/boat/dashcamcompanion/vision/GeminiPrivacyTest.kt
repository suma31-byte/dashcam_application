package com.boat.dashcamcompanion.vision

import android.content.SharedPreferences
import com.boat.dashcamcompanion.detect.PotholeJson
import com.boat.dashcamcompanion.detect.PotholeEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.lang.reflect.Proxy
import java.nio.file.Files

/** Gemini is opt-in (one-time consent) and only ever sees the cropped road strip. */
class GeminiPrivacyTest {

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
    fun consentIsNotGivenByDefault() {
        assertFalse(VisionVerifier.hasConsent(prefs()))
    }

    @Test
    fun consentStaysOnceGranted() {
        assertTrue(VisionVerifier.hasConsent(prefs("gemini_consent_given" to true)))
    }

    @Test
    fun geminiOnlyEverGetsTheCroppedStripNeverTheFullFrame() {
        val folder = Files.createTempDirectory("gemini-privacy-test").toFile()
        try {
            File(folder, "strip.jpg").writeBytes(byteArrayOf(1))
            File(folder, "frame.jpg").writeBytes(byteArrayOf(2))
            val event = PotholeEvent(
                id = 1, reportId = "r1", firstSeenMs = 0L, lastSeenMs = 0L,
                lat = null, lon = null, accuracyM = null, bearingDeg = null, speedMps = null,
                locationSource = "none (bench test)", fixAgeMs = null, seenCount = 1, maxConfidence = 0.9f,
                sizeClass = "medium", imageQuality = "good",
                snapshotFile = "strip.jpg", frameFile = "frame.jpg",
                captureSource = "test", videoOffsetMs = null, driveId = null, model = "test"
            )
            val saved = PotholeJson.Saved(event, folder)
            assertEquals(File(folder, "strip.jpg"), VisionVerifier.geminiPhoto(saved))
        } finally {
            folder.deleteRecursively()
        }
    }

    @Test
    fun noPhotoAtAllGivesNull() {
        val folder = Files.createTempDirectory("gemini-privacy-test-empty").toFile()
        try {
            val event = PotholeEvent(
                id = 1, reportId = "r2", firstSeenMs = 0L, lastSeenMs = 0L,
                lat = null, lon = null, accuracyM = null, bearingDeg = null, speedMps = null,
                locationSource = "none (bench test)", fixAgeMs = null, seenCount = 1, maxConfidence = 0.9f,
                sizeClass = "medium", imageQuality = "good",
                snapshotFile = null, frameFile = null,
                captureSource = "test", videoOffsetMs = null, driveId = null, model = "test"
            )
            assertNull(VisionVerifier.geminiPhoto(PotholeJson.Saved(event, folder)))
        } finally {
            folder.deleteRecursively()
        }
    }
}
