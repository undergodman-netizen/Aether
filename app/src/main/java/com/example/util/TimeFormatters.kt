package com.example.util

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

object TimeFormatters {

    fun formatDuration(ms: Long): String {
        val totalSec = (ms / 1000L).coerceAtLeast(0L)
        val hours = totalSec / 3600
        val minutes = (totalSec % 3600) / 60
        val seconds = totalSec % 60
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatRemaining(remainingMs: Long): String {
        val totalMin = ((remainingMs + 30_000L) / 60_000L).coerceAtLeast(1L)
        val hours = totalMin / 60
        val mins = totalMin % 60
        return when {
            hours > 0 && mins > 0 -> "${hours}h ${mins}m"
            hours > 0 -> "${hours}h"
            else -> "${mins}m"
        }
    }

    /**
     * Formats playback speed consistently without rounding artifacts (e.g. 1.0×, 1.25×, 1.5×, 2.0×).
     */
    fun formatPlaybackSpeed(speed: Float): String {
        val roundedHundredths = (speed * 100f).roundToInt() / 100f
        val tenths = roundedHundredths * 10f
        return when {
            abs(roundedHundredths - roundedHundredths.roundToInt()) < 0.001f ->
                String.format(Locale.US, "%.1f×", roundedHundredths)
            abs(tenths - tenths.roundToInt()) < 0.01f ->
                String.format(Locale.US, "%.1f×", roundedHundredths)
            else ->
                String.format(Locale.US, "%.2f×", roundedHundredths)
        }
    }
}
