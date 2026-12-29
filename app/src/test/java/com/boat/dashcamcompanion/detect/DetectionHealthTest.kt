package com.boat.dashcamcompanion.detect

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Live View's "Pothole detection not working" banner: healthy unless frames stall or inference keeps failing. */
class DetectionHealthTest {

    @Test
    fun healthyWhenFramesAreArrivingAndNoErrors() {
        assertTrue(isDetectionHealthy(elapsedSinceLastFrameMs = 0L, errorStreak = 0))
        assertTrue(isDetectionHealthy(elapsedSinceLastFrameMs = DETECTION_STALL_MS - 1, errorStreak = DETECTION_ERROR_STREAK_LIMIT - 1))
    }

    @Test
    fun unhealthyWhenNoFrameForTheStallWindow() {
        assertFalse(isDetectionHealthy(elapsedSinceLastFrameMs = DETECTION_STALL_MS, errorStreak = 0))
        assertFalse(isDetectionHealthy(elapsedSinceLastFrameMs = DETECTION_STALL_MS + 1_000L, errorStreak = 0))
    }

    @Test
    fun unhealthyAfterRepeatedInferenceErrors() {
        assertFalse(isDetectionHealthy(elapsedSinceLastFrameMs = 0L, errorStreak = DETECTION_ERROR_STREAK_LIMIT))
        assertFalse(isDetectionHealthy(elapsedSinceLastFrameMs = 0L, errorStreak = DETECTION_ERROR_STREAK_LIMIT + 5))
    }
}
