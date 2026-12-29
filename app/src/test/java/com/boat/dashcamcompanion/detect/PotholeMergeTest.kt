package com.boat.dashcamcompanion.detect

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Without GPS (bench test, or a live drive with a lost fix) the only way to tell a repeat
 * sighting of one pothole from a second, different one is time: PotholeEventLog.onConfirmed
 * merges into the most recent matching event instead of logging a new one.
 */
class PotholeMergeTest {

    private fun event(lastSeenMs: Long) = PotholeEvent(
        id = 1, reportId = "s-1", firstSeenMs = lastSeenMs, lastSeenMs = lastSeenMs,
        lat = null, lon = null, accuracyM = null, bearingDeg = null, speedMps = null,
        locationSource = "none (bench test)", fixAgeMs = null, seenCount = 1, maxConfidence = 0.8f,
        sizeClass = "medium", imageQuality = "good",
        snapshotFile = null, captureSource = "test", videoOffsetMs = null, driveId = null, model = "test"
    )

    @Test
    fun seenAgainWithinFourSecondsWithoutGpsIsTheSamePothole() {
        assertTrue(PotholeEventLog.isSamePothole(event(lastSeenMs = 0L), location = null, nowMs = 3_000L))
        assertTrue(PotholeEventLog.isSamePothole(event(lastSeenMs = 0L), location = null, nowMs = 4_000L))
    }

    @Test
    fun seenMoreThanFourSecondsLaterWithoutGpsIsADifferentPothole() {
        assertFalse(PotholeEventLog.isSamePothole(event(lastSeenMs = 0L), location = null, nowMs = 4_001L))
        assertFalse(PotholeEventLog.isSamePothole(event(lastSeenMs = 0L), location = null, nowMs = 9_000L))
    }
}
