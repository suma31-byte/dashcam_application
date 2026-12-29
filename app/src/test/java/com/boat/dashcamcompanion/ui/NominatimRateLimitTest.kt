package com.boat.dashcamcompanion.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/** Nominatim's usage policy: at most one request per second, and a cache keyed by location. */
class NominatimRateLimitTest {

    @Test
    fun waitsOutTheRestOfTheSecondSinceTheLastCall() {
        assertEquals(700L, Nominatim.waitMs(nowMs = 1_000L, lastCallMs = 700L))
        assertEquals(1_000L, Nominatim.waitMs(nowMs = 0L, lastCallMs = 0L))
    }

    @Test
    fun noWaitOnceASecondHasPassed() {
        assertEquals(0L, Nominatim.waitMs(nowMs = 2_000L, lastCallMs = 700L))
        assertEquals(0L, Nominatim.waitMs(nowMs = 5_000L, lastCallMs = 0L))
    }

    @Test
    fun nearbyPointsShareTheSameCacheKey() {
        assertEquals(Nominatim.cacheKey(12.971600, 77.594600), Nominatim.cacheKey(12.971603, 77.594598))
    }

    @Test
    fun differentPlacesGetDifferentCacheKeys() {
        assertNotEquals(Nominatim.cacheKey(12.9716, 77.5946), Nominatim.cacheKey(12.9800, 77.6000))
    }
}
