package com.caffeine.app

import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class GlucoseRepositoryTest {

    @Before
    fun setUp() {
        GlucoseRepository.clearForTest()
    }

    @Test
    fun `preserves previous trend when new reading has same value and UNKNOWN trend`() {
        val first = GlucoseReading(120, "120", TrendArrow.FORTY_FIVE_UP, 1_000_000L)
        GlucoseRepository.updateReading(first)

        val second = GlucoseReading(120, "120", TrendArrow.UNKNOWN, 1_060_000L)
        GlucoseRepository.updateReading(second)

        assertEquals(120, GlucoseRepository.currentReading.value?.mgDl)
        assertEquals(TrendArrow.FORTY_FIVE_UP, GlucoseRepository.currentReading.value?.trend)
    }

    @Test
    fun `computes delta trend when new reading has UNKNOWN trend and elapsed time is 5 min`() {
        val first = GlucoseReading(100, "100", TrendArrow.FLAT, 1_000_000L)
        GlucoseRepository.updateReading(first)

        val second = GlucoseReading(108, "108", TrendArrow.UNKNOWN, 1_000_000L + 5 * 60_000L)
        GlucoseRepository.updateReading(second)

        // +8 mg/dL over 5 min = +1.6 mg/dL/min -> FORTY_FIVE_UP
        assertEquals(TrendArrow.FORTY_FIVE_UP, GlucoseRepository.currentReading.value?.trend)
    }

    @Test
    fun `does not advance timestamp on rapid 30s re-post with identical glucose value`() {
        val first = GlucoseReading(120, "120", TrendArrow.FLAT, 1_000_000L)
        GlucoseRepository.updateReading(first)

        // 30s later, G7 re-posts notification with identical 120 mg/dL
        val rapidRepost = GlucoseReading(120, "120", TrendArrow.FLAT, 1_030_000L)
        GlucoseRepository.updateReading(rapidRepost)

        // Timestamp must remain 1_000_000L until ~5 min sensor interval elapses
        assertEquals(1_000_000L, GlucoseRepository.currentReading.value?.timestampMillis)

        // At 5 minutes (300_000ms), a genuine new sensor reading of 120 mg/dL DOES advance timestamp
        val fiveMinUpdate = GlucoseReading(120, "120", TrendArrow.FLAT, 1_300_000L)
        GlucoseRepository.updateReading(fiveMinUpdate)
        assertEquals(1_300_000L, GlucoseRepository.currentReading.value?.timestampMillis)
    }
}
