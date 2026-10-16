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
}
