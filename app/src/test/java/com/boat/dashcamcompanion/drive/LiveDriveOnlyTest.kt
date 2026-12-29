package com.boat.dashcamcompanion.drive

import com.boat.dashcamcompanion.detect.CaptureSource
import com.boat.dashcamcompanion.detect.PotholeEvent
import com.boat.dashcamcompanion.detect.PotholeJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Only potholes from live drives may be known potholes or give advance warnings. */
class LiveDriveOnlyTest {

    // drivesSeen = 2 by default: these tests check the capture-source rule, not the A8
    // seen-twice-or-vision-confirmed rule (see AdvanceWarningThresholdTest).
    private fun event(
        id: String, source: String, lat: Double? = 12.97, lon: Double? = 77.59,
        assessment: String? = null, drivesSeen: Int = 2
    ) = PotholeEvent(
            id = 1, reportId = id, firstSeenMs = 1_000L, lastSeenMs = 1_000L,
            lat = lat, lon = lon, accuracyM = 5f, bearingDeg = 90f, speedMps = 10f,
            locationSource = "phone GPS", fixAgeMs = 0L, seenCount = 1, maxConfidence = 0.8f,
            sizeClass = "medium", imageQuality = "good", assessment = assessment, drivesSeen = drivesSeen,
            snapshotFile = null, captureSource = source, videoOffsetMs = null, driveId = null, model = "test"
        )

    private fun saved(e: PotholeEvent) = PotholeJson.Saved(e, File("session"))

    @Test
    fun savedTestPotholesAreNotKnownPotholes() {
        val known = KnownPotholes.fromSaved(listOf(
            saved(event("video", CaptureSource.IMPORTED_VIDEO)),
            saved(event("videotest", CaptureSource.VIDEO_TEST)),
            saved(event("live", CaptureSource.LIVE_DASHCAM)),
            saved(event("pc", CaptureSource.PC_STREAM)),
            saved(event("old", "unknown"))
        ))
        assertEquals(listOf("live"), known.map { it.reportId })
    }

    @Test
    fun livePotholesKeepTheirPositionAndRejection() {
        val known = KnownPotholes.fromSaved(listOf(
            saved(event("nogps", CaptureSource.LIVE_DASHCAM, lat = null, lon = null)),
            saved(event("rejected", CaptureSource.LIVE_DASHCAM, assessment = "undamaged (not road damage)"))
        ))
        assertEquals(listOf("rejected"), known.map { it.reportId })
        assertTrue(known.single().rejected)
        assertEquals(12.97, known.single().lat, 0.0)
    }

    @Test
    fun newTestPotholesDoNotGiveAdvanceWarnings() {
        AdvanceWarnings.onLogged(event("w-video", CaptureSource.IMPORTED_VIDEO))
        AdvanceWarnings.onLogged(event("w-videotest", CaptureSource.VIDEO_TEST))
        AdvanceWarnings.onLogged(event("w-pc", CaptureSource.PC_STREAM))
        AdvanceWarnings.onLogged(event("w-live", CaptureSource.LIVE_DASHCAM))
        assertFalse(AdvanceWarnings.isKnown("w-video"))
        assertFalse(AdvanceWarnings.isKnown("w-videotest"))
        assertFalse(AdvanceWarnings.isKnown("w-pc"))
        assertTrue(AdvanceWarnings.isKnown("w-live"))
    }

    @Test
    fun typedInAddressIsLiveOnlyForTheDashcam() {
        val camera = listOf("192.168.1.254", "192.168.169.1")
        fun source(url: String) = CaptureSource.forManualUrl(url, camera)
        assertEquals(CaptureSource.LIVE_DASHCAM, source("rtsp://192.168.1.254/xxx.mov"))
        assertEquals(CaptureSource.LIVE_DASHCAM, source(" rtsp://192.168.169.1:554/live "))
        assertEquals(CaptureSource.PC_STREAM, source("rtsp://192.168.1.25:8554/dashcam"))
        assertEquals(CaptureSource.PC_STREAM, source("rtsp://10.0.0.5:8554/192.168.1.254"))
        assertEquals(CaptureSource.PC_STREAM, source("not a url"))
    }

    /** These texts are in records already saved on phones; changing one would silently drop them. */
    @Test
    fun savedSourceTextsStayTheSame() {
        assertEquals("Drive Mode (live dashcam)", CaptureSource.LIVE_DASHCAM)
        assertEquals("Imported video", CaptureSource.IMPORTED_VIDEO)
    }
}
