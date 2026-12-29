package com.boat.dashcamcompanion.drive

import com.boat.dashcamcompanion.detect.CaptureSource
import com.boat.dashcamcompanion.detect.PotholeEvent
import com.boat.dashcamcompanion.detect.PotholeJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * A8: a pothole is used for advance warnings only after it is seen on 2 different drives, or the
 * vision check confirmed it as road damage. A single, unchecked sighting does not warn in
 * advance (immediate, same-drive alerts are unaffected - see PotholeAlerts/VoiceAlerts).
 */
class AdvanceWarningThresholdTest {

    private fun event(
        id: String = "s-1",
        drivesSeen: Int = 1,
        assessment: String? = null,
        lat: Double? = 12.97,
        lon: Double? = 77.59
    ) = PotholeEvent(
        id = 1, reportId = id, firstSeenMs = 1_000L, lastSeenMs = 1_000L,
        lat = lat, lon = lon, accuracyM = 5f, bearingDeg = 90f, speedMps = 10f,
        locationSource = "phone GPS", fixAgeMs = 0L, seenCount = 1, drivesSeen = drivesSeen,
        maxConfidence = 0.8f, sizeClass = "medium", imageQuality = "good", assessment = assessment,
        snapshotFile = null, captureSource = CaptureSource.LIVE_DASHCAM, videoOffsetMs = null,
        driveId = null, model = "test"
    )

    private fun saved(e: PotholeEvent) = PotholeJson.Saved(e, File("session"))

    @Test
    fun singleUncheckedSightingIsNotEligible() {
        assertFalse(KnownPotholes.eligibleForAdvanceWarning(event(drivesSeen = 1, assessment = null)))
    }

    @Test
    fun seenOnASecondDriveIsEligible() {
        assertTrue(KnownPotholes.eligibleForAdvanceWarning(event(drivesSeen = 2, assessment = null)))
    }

    @Test
    fun visionConfirmedDamageIsEligibleEvenAfterOneSighting() {
        assertTrue(KnownPotholes.eligibleForAdvanceWarning(event(drivesSeen = 1, assessment = "damaged")))
    }

    @Test
    fun visionRejectedNeverEligibleEvenAfterASecondDrive() {
        assertFalse(KnownPotholes.eligibleForAdvanceWarning(
            event(drivesSeen = 2, assessment = "undamaged (not road damage)")
        ))
    }

    @Test
    fun fromSavedCarriesTheEligibilityFlag() {
        val known = KnownPotholes.fromSaved(listOf(
            saved(event(id = "once", drivesSeen = 1)),
            saved(event(id = "twice", drivesSeen = 2)),
            saved(event(id = "confirmed", drivesSeen = 1, assessment = "damaged")),
            saved(event(id = "rejected-twice", drivesSeen = 2, assessment = "undamaged (not road damage)"))
        ))
        val eligible = known.filter { it.eligibleForAdvanceWarning }.map { it.reportId }.toSet()
        assertEquals(setOf("twice", "confirmed"), eligible)
    }

    @Test
    fun onLoggedDoesNotWarnOnAFirstUncheckedSighting() {
        AdvanceWarnings.onLogged(event(id = "a8-first", drivesSeen = 1, assessment = null))
        assertFalse(AdvanceWarnings.isKnown("a8-first"))
    }

    @Test
    fun onLoggedWarnsOnceVisionConfirmedEvenOnFirstSighting() {
        AdvanceWarnings.onLogged(event(id = "a8-confirmed", drivesSeen = 1, assessment = "damaged"))
        assertTrue(AdvanceWarnings.isKnown("a8-confirmed"))
    }

    @Test
    fun onLoggedWarnsWhenAlreadySeenOnASecondDrive() {
        AdvanceWarnings.onLogged(event(id = "a8-second-drive", drivesSeen = 2, assessment = null))
        assertTrue(AdvanceWarnings.isKnown("a8-second-drive"))
    }
}
