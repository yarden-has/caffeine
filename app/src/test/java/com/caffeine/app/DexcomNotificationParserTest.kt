package com.caffeine.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DexcomNotificationParserTest {

    @Test
    fun `parses standard G7 glucose_value_text node and content description trend`() {
        val nodes = listOf(
            ViewNodeText(idName = "glucose_value_text", text = "114", contentDescription = null),
            ViewNodeText(idName = "glucose_units_text", text = "mg/dL", contentDescription = null),
            ViewNodeText(idName = "trend_arrow_image", text = null, contentDescription = "Steady")
        )
        val reading = DexcomNotificationParser.parseNodes(nodes, timestampMillis = 1_000_000L)
        assertEquals(114, reading?.mgDl)
        assertEquals("114", reading?.displayValue)
        assertEquals(TrendArrow.FLAT, reading?.trend)
    }

    @Test
    fun `parses combined text with non-breaking space and unicode arrow`() {
        val nodes = listOf(
            ViewNodeText(idName = null, text = "142\u00A0mg/dL ↗", contentDescription = null)
        )
        val reading = DexcomNotificationParser.parseNodes(nodes, timestampMillis = 1_000_000L)
        assertEquals(142, reading?.mgDl)
        assertEquals(TrendArrow.FORTY_FIVE_UP, reading?.trend)
    }

    @Test
    fun `ignores foreground service status banner without glucose value`() {
        val nodes = listOf(
            ViewNodeText(idName = "title", text = "Dexcom app is running", contentDescription = null),
            ViewNodeText(idName = "text", text = "Touch for more information or to stop the app.", contentDescription = null)
        )
        assertNull(DexcomNotificationParser.parseNodes(nodes, timestampMillis = 1_000_000L))
    }

    @Test
    fun `ignores out-of-range numbers and timestamps when no glucose value exists`() {
        val nodes = listOf(
            ViewNodeText(idName = null, text = "15:58", contentDescription = null),
            ViewNodeText(idName = null, text = "5 min", contentDescription = null),
            ViewNodeText(idName = null, text = "2.5 U", contentDescription = null)
        )
        assertNull(DexcomNotificationParser.parseNodes(nodes, timestampMillis = 1_000_000L))
    }

    @Test
    fun `parses LOW and HIGH boundary strings`() {
        val lowNodes = listOf(ViewNodeText(idName = "glucose_value_text", text = "LOW", contentDescription = "Falling quickly"))
        val low = DexcomNotificationParser.parseNodes(lowNodes, timestampMillis = 1_000_000L)
        assertEquals(39, low?.mgDl)
        assertEquals("LOW", low?.displayValue)
        assertEquals(TrendArrow.DOUBLE_DOWN, low?.trend)

        val highNodes = listOf(ViewNodeText(idName = "glucose_value_text", text = "HIGH", contentDescription = "↑↑"))
        val high = DexcomNotificationParser.parseNodes(highNodes, timestampMillis = 1_000_000L)
        assertEquals(401, high?.mgDl)
        assertEquals("HIGH", high?.displayValue)
        assertEquals(TrendArrow.DOUBLE_UP, high?.trend)
    }

    @Test
    fun `calculates trend arrow from delta when notification has no trend symbol`() {
        val prev = GlucoseReading(mgDl = 100, displayValue = "100", trend = TrendArrow.FLAT, timestampMillis = 1_000_000L)
        val currentNodes = listOf(ViewNodeText(idName = "glucose_value_text", text = "112", contentDescription = null))
        // +12 mg/dL over 5 minutes = +2.4 mg/dL/min -> SINGLE_UP
        val reading = DexcomNotificationParser.parseNodes(
            nodes = currentNodes,
            timestampMillis = 1_000_000L + 5 * 60_000L,
            previousReading = prev
        )
        assertEquals(TrendArrow.SINGLE_UP, reading?.trend)

        // Gap > 15 minutes -> UNKNOWN
        val staleGapReading = DexcomNotificationParser.parseNodes(
            nodes = currentNodes,
            timestampMillis = 1_000_000L + 20 * 60_000L,
            previousReading = prev
        )
        assertEquals(TrendArrow.UNKNOWN, staleGapReading?.trend)
    }

    @Test
    fun `marks reading stale after 10 minutes`() {
        val reading = GlucoseReading(mgDl = 110, displayValue = "110", trend = TrendArrow.FLAT, timestampMillis = 1_000_000L)
        assertTrue(reading.isStale(1_000_000L + 11 * 60_000L))
    }

    @Test
    fun `does not parse LOW or HIGH when only arrow symbols are stripped from non-glucose text`() {
        val nodes = listOf(
            ViewNodeText(idName = "trend_label", text = "Falling slowly ↘", contentDescription = null)
        )
        assertNull(DexcomNotificationParser.parseNodes(nodes, timestampMillis = 1_000_000L))
    }

    @Test
    fun `ignores standalone numbers in non-glucose nodes when glucose_value_text is absent`() {
        val nodes = listOf(
            ViewNodeText(idName = "alert_text", text = "Next alarm in 45 min", contentDescription = null),
            ViewNodeText(idName = "iob_text", text = "42", contentDescription = null)
        )
        assertNull(DexcomNotificationParser.parseNodes(nodes, timestampMillis = 1_000_000L))
    }

    @Test
    fun `uses drawableResName over hardcoded down-arrow contentDescription on Dexcom G7 arrow_icon`() {
        // Real Dexcom G7 notification payload from device:
        // arrow_icon has hardcoded XML contentDescription " ↓ " even when setImageResource sets ic_trend_arrow_flat
        val nodes = listOf(
            ViewNodeText(idName = "glucose_value_text", text = "247", contentDescription = null),
            ViewNodeText(
                idName = "arrow_icon",
                text = null,
                contentDescription = " ↓ ",
                drawableResName = "ic_trend_arrow_flat"
            ),
            ViewNodeText(idName = "glucose_unit_of_measure_text", text = "mg/\u2060dL", contentDescription = null)
        )
        val reading = DexcomNotificationParser.parseNodes(nodes, timestampMillis = 1_000_000L)
        assertEquals(247, reading?.mgDl)
        assertEquals(TrendArrow.FLAT, reading?.trend)

        // And when arrow_icon has no drawableResName extracted, its hardcoded " ↓ " must be ignored in favor of delta
        val prev = GlucoseReading(mgDl = 247, displayValue = "247", trend = TrendArrow.FLAT, timestampMillis = 1_000_000L)
        val nodesWithoutDrawableName = listOf(
            ViewNodeText(idName = "glucose_value_text", text = "247", contentDescription = null),
            ViewNodeText(idName = "arrow_icon", text = null, contentDescription = " ↓ ")
        )
        val fallbackReading = DexcomNotificationParser.parseNodes(
            nodes = nodesWithoutDrawableName,
            timestampMillis = 1_000_000L + 5 * 60_000L,
            previousReading = prev
        )
        assertEquals(TrendArrow.FLAT, fallbackReading?.trend)
    }
}
