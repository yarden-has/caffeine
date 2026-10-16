package com.caffeine.app

import kotlin.math.abs

object DexcomNotificationParser {

    private val DEXCOM_PACKAGES = setOf(
        "com.dexcom.g7",
        "com.dexcom.g6",
        "com.dexcom.g6.region1.mmol",
        "com.dexcom.g6.region2.mgdl",
        "com.dexcom.g6.region3.mgdl",
        "com.dexcom.g6.region4.mmol",
        "com.dexcom.g6.region5.mmol",
        "com.dexcom.g6.region6.mgdl",
        "com.dexcom.g6.region7.mmol",
        "com.dexcom.g6.region8.mmol",
        "com.dexcom.g6.region9.mgdl",
        "com.dexcom.g6.region10.mgdl",
        "com.dexcom.g6.region11.mmol",
        "com.dexcom.dexcomone",
        "com.dexcom.d1plus",
        "com.dexcom.stelo"
    )

    private val MGDL_WITH_UNIT_REGEX = Regex("""(?<!\d[:.])\b([4-9]\d|[1-3]\d{2}|400)\s*(?:mg/dl|mg/dL)\b""", RegexOption.IGNORE_CASE)
    private val STANDALONE_MGDL_REGEX = Regex("""^\s*([4-9]\d|[1-3]\d{2}|400)\s*$""")

    fun isDexcomPackage(packageName: String): Boolean =
        packageName in DEXCOM_PACKAGES || packageName.startsWith("com.dexcom.")

    fun parseNodes(
        nodes: List<ViewNodeText>,
        timestampMillis: Long,
        previousReading: GlucoseReading? = null
    ): GlucoseReading? {
        if (nodes.isEmpty()) return null

        var extractedMgDl: Int? = null
        var displayValue: String? = null
        var extractedTrend = TrendArrow.UNKNOWN

        // Pass 1: Look for explicit glucose_value view ID or string with mg/dL unit
        for (node in nodes) {
            val isGlucoseView = node.idName?.contains("glucose_value", ignoreCase = true) == true
            val rawText = node.text?.replace('\u00A0', ' ')?.replace("\u2060", "")?.trim()

            if (extractedMgDl == null && rawText != null) {
                val parsed = extractGlucoseFromText(rawText, allowStandalone = isGlucoseView)
                if (parsed != null) {
                    extractedMgDl = parsed.first
                    displayValue = parsed.second
                }
            }

            if (extractedTrend == TrendArrow.UNKNOWN) {
                val isHardcodedDexcomArrowDesc = node.idName?.startsWith("arrow_icon", ignoreCase = true) == true
                val descToParse = if (isHardcodedDexcomArrowDesc) null else node.contentDescription
                extractedTrend = parseTrend(node.drawableResName).takeIf { it != TrendArrow.UNKNOWN }
                    ?: parseTrend(descToParse).takeIf { it != TrendArrow.UNKNOWN }
                    ?: parseTrend(node.text)
            }
        }

        // Pass 2: If no explicit ID or unit matched, check standalone numbers on nodes whose ID is null (custom RemoteViews without explicit IDs)
        if (extractedMgDl == null) {
            for (node in nodes) {
                if (node.idName != null && !node.idName.contains("glucose_value", ignoreCase = true)) continue
                val rawText = node.text?.replace('\u00A0', ' ')?.replace("\u2060", "")?.trim() ?: continue
                val parsed = extractGlucoseFromText(rawText, allowStandalone = true)
                if (parsed != null) {
                    extractedMgDl = parsed.first
                    displayValue = parsed.second
                    break
                }
            }
        }

        val mgDl = extractedMgDl ?: return null
        val finalDisplay = displayValue ?: mgDl.toString()
        val finalTrend = if (extractedTrend != TrendArrow.UNKNOWN) {
            extractedTrend
        } else {
            calculateTrendFromDelta(mgDl, timestampMillis, previousReading)
        }

        return GlucoseReading(
            mgDl = mgDl,
            displayValue = finalDisplay,
            trend = finalTrend,
            timestampMillis = timestampMillis
        )
    }

    private fun extractGlucoseFromText(rawText: String, allowStandalone: Boolean): Pair<Int, String>? {
        val cleaned = rawText
            .replace(Regex("[\u2190-\u21FF\u2700-\u27BF\u2900-\u297F\u2B00-\u2BFF]"), "")
            .trim()

        if (cleaned.equals("LOW", ignoreCase = true)) {
            return GlucoseReading.LOW_MGDL to "LOW"
        }
        if (cleaned.equals("HIGH", ignoreCase = true)) {
            return GlucoseReading.HIGH_MGDL to "HIGH"
        }

        MGDL_WITH_UNIT_REGEX.find(cleaned)?.let { match ->
            val value = match.groupValues[1].toIntOrNull()
            if (value != null && value in 40..400) {
                return value to value.toString()
            }
        }

        if (allowStandalone) {
            val strippedUnits = cleaned
                .replace(Regex("""\bmg/dl\b""", RegexOption.IGNORE_CASE), "")
                .trim()
            STANDALONE_MGDL_REGEX.matchEntire(strippedUnits)?.let { match ->
                val value = match.groupValues[1].toIntOrNull()
                if (value != null && value in 40..400) {
                    return value to value.toString()
                }
            }
        }

        return null
    }

    fun parseTrend(raw: String?): TrendArrow {
        if (raw.isNullOrBlank()) return TrendArrow.UNKNOWN
        val s = raw.trim()

        return when {
            s.contains("↑↑") || s.contains("⇈") ||
                s.contains("rising quickly", ignoreCase = true) ||
                s.contains("rising_rapidly", ignoreCase = true) ||
                s.contains("doubleUp", ignoreCase = true) ->
                TrendArrow.DOUBLE_UP
            s.contains("↓↓") || s.contains("⇊") ||
                s.contains("falling quickly", ignoreCase = true) ||
                s.contains("falling_rapidly", ignoreCase = true) ||
                s.contains("doubleDown", ignoreCase = true) ->
                TrendArrow.DOUBLE_DOWN
            s.contains("↗") ||
                s.contains("rising slowly", ignoreCase = true) ||
                s.contains("rising_slowly", ignoreCase = true) ||
                s.contains("fortyFiveUp", ignoreCase = true) ||
                s.contains("slightly rising", ignoreCase = true) ->
                TrendArrow.FORTY_FIVE_UP
            s.contains("↘") ||
                s.contains("falling slowly", ignoreCase = true) ||
                s.contains("falling_slowly", ignoreCase = true) ||
                s.contains("fortyFiveDown", ignoreCase = true) ||
                s.contains("slightly falling", ignoreCase = true) ->
                TrendArrow.FORTY_FIVE_DOWN
            s.contains("↑") || s.contains("⇧") ||
                s.equals("rising", ignoreCase = true) ||
                s.endsWith("_rising", ignoreCase = true) ||
                s.contains("singleUp", ignoreCase = true) ->
                TrendArrow.SINGLE_UP
            s.contains("↓") || s.contains("⇩") ||
                s.equals("falling", ignoreCase = true) ||
                s.endsWith("_falling", ignoreCase = true) ||
                s.contains("singleDown", ignoreCase = true) ->
                TrendArrow.SINGLE_DOWN
            s.contains("→") || s.contains("⇨") ||
                s.contains("steady", ignoreCase = true) ||
                s.equals("flat", ignoreCase = true) ||
                s.endsWith("_flat", ignoreCase = true) ->
                TrendArrow.FLAT
            else -> TrendArrow.UNKNOWN
        }
    }

    fun calculateTrendFromDelta(
        currentMgDl: Int,
        currentTimestampMillis: Long,
        previous: GlucoseReading?
    ): TrendArrow {
        if (previous == null) return TrendArrow.UNKNOWN
        val elapsedMinutes = (currentTimestampMillis - previous.timestampMillis) / 60_000.0
        if (elapsedMinutes <= 0.5 || elapsedMinutes > 15.0) return TrendArrow.UNKNOWN

        val ratePerMinute = (currentMgDl - previous.mgDl) / elapsedMinutes
        if (abs(ratePerMinute) > 40.0) return TrendArrow.UNKNOWN

        return when {
            ratePerMinute > 3.0 -> TrendArrow.DOUBLE_UP
            ratePerMinute >= 2.0 -> TrendArrow.SINGLE_UP
            ratePerMinute >= 1.0 -> TrendArrow.FORTY_FIVE_UP
            ratePerMinute > -1.0 -> TrendArrow.FLAT
            ratePerMinute > -2.0 -> TrendArrow.FORTY_FIVE_DOWN
            ratePerMinute > -3.0 -> TrendArrow.SINGLE_DOWN
            else -> TrendArrow.DOUBLE_DOWN
        }
    }
}
