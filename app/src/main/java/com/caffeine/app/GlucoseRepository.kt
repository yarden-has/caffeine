package com.caffeine.app

import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object GlucoseRepository {

    private const val KEY_MGDL = "last_mgdl"
    private const val KEY_DISPLAY = "last_display"
    private const val KEY_TREND = "last_trend"
    private const val KEY_TIMESTAMP = "last_timestamp"

    private val _currentReading = MutableStateFlow<GlucoseReading?>(null)
    val currentReading: StateFlow<GlucoseReading?> = _currentReading.asStateFlow()

    private const val MIN_SAME_VALUE_UPDATE_MS = 4 * 60_000L

    fun updateReading(reading: GlucoseReading, prefs: SharedPreferences? = null) {
        val prev = _currentReading.value
        val elapsedMs = if (prev != null) reading.timestampMillis - prev.timestampMillis else Long.MAX_VALUE
        val isRapidSameValueRepost = prev != null && prev.mgDl == reading.mgDl && elapsedMs in 0 until MIN_SAME_VALUE_UPDATE_MS

        val resolvedTrend = when {
            reading.trend != TrendArrow.UNKNOWN -> reading.trend
            prev != null && prev.mgDl == reading.mgDl && elapsedMs < 5 * 60_000L ->
                prev.trend
            prev != null ->
                DexcomNotificationParser.calculateTrendFromDelta(
                    currentMgDl = reading.mgDl,
                    currentTimestampMillis = reading.timestampMillis,
                    previous = prev
                ).takeIf { it != TrendArrow.UNKNOWN } ?: prev.trend.takeIf { prev.mgDl == reading.mgDl } ?: TrendArrow.UNKNOWN
            else -> TrendArrow.UNKNOWN
        }

        val resolvedTimestamp = if (isRapidSameValueRepost && prev != null) {
            prev.timestampMillis
        } else {
            reading.timestampMillis
        }

        val updated = reading.copy(trend = resolvedTrend, timestampMillis = resolvedTimestamp)
        _currentReading.value = updated

        prefs?.edit()?.apply {
            putInt(KEY_MGDL, updated.mgDl)
            putString(KEY_DISPLAY, updated.displayValue)
            putString(KEY_TREND, updated.trend.name)
            putLong(KEY_TIMESTAMP, updated.timestampMillis)
            apply()
        }
    }

    fun loadPersistedReading(prefs: SharedPreferences) {
        if (_currentReading.value != null) return
        val mgDl = prefs.getInt(KEY_MGDL, -1)
        val timestamp = prefs.getLong(KEY_TIMESTAMP, -1L)
        if (mgDl <= 0 || timestamp <= 0L) return

        val display = prefs.getString(KEY_DISPLAY, mgDl.toString()) ?: mgDl.toString()
        val trendName = prefs.getString(KEY_TREND, TrendArrow.UNKNOWN.name) ?: TrendArrow.UNKNOWN.name
        val trend = runCatching { TrendArrow.valueOf(trendName) }.getOrDefault(TrendArrow.UNKNOWN)

        _currentReading.value = GlucoseReading(
            mgDl = mgDl,
            displayValue = display,
            trend = trend,
            timestampMillis = timestamp
        )
    }

    fun clearForTest() {
        _currentReading.value = null
    }
}
