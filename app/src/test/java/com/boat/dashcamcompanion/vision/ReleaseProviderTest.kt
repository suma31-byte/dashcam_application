package com.boat.dashcamcompanion.vision

import org.junit.Assert.assertEquals
import org.junit.Test

/** In release builds, Gemini is the only vision provider and no internal server address ships. */
class ReleaseProviderTest {

    @Test
    fun releaseBuildsAlwaysUseGeminiEvenIfOllamaWasSavedOnDebug() {
        assertEquals("gemini", VisionVerifier.providerFor("ollama", debug = false))
        assertEquals("gemini", VisionVerifier.providerFor("gemini", debug = false))
    }

    @Test
    fun debugBuildsKeepTheSavedProvider() {
        assertEquals("ollama", VisionVerifier.providerFor("ollama", debug = true))
        assertEquals("gemini", VisionVerifier.providerFor("gemini", debug = true))
    }

    @Test
    fun releaseBuildsShipNoDefaultServerAddress() {
        assertEquals("", VisionVerifier.defaultServer(debug = false))
    }

    @Test
    fun debugBuildsDefaultToTheOfficeServer() {
        assertEquals("http://192.168.20.186:11434", VisionVerifier.defaultServer(debug = true))
    }
}
