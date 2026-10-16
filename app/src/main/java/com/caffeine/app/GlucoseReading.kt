package com.caffeine.app

enum class TrendArrow(val symbol: String, val label: String) {
    DOUBLE_UP("↑↑", "Rising quickly"),
    SINGLE_UP("↑", "Rising"),
    FORTY_FIVE_UP("↗", "Rising slowly"),
    FLAT("→", "Steady"),
    FORTY_FIVE_DOWN("↘", "Falling slowly"),
    SINGLE_DOWN("↓", "Falling"),
    DOUBLE_DOWN("↓↓", "Falling quickly"),
    UNKNOWN("—", "Trend unavailable")
}

data class GlucoseReading(
    val mgDl: Int,
    val displayValue: String,
    val trend: TrendArrow,
    val timestampMillis: Long
) {
    fun isStale(nowMillis: Long = System.currentTimeMillis()): Boolean =
        (nowMillis - timestampMillis) > STALE_THRESHOLD_MS

    companion object {
        const val STALE_THRESHOLD_MS = 10 * 60_000L
        const val LOW_MGDL = 39
        const val HIGH_MGDL = 401
        const val URGENT_LOW_THRESHOLD = 70
        const val HIGH_THRESHOLD = 180
    }
}

data class ViewNodeText(
    val idName: String?,
    val text: String?,
    val contentDescription: String?,
    val drawableResName: String? = null
)
