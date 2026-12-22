package com.example

import com.example.util.TimeFormatters
import org.junit.Assert.assertEquals
import org.junit.Test

class TimeFormattersTest {

    @Test
    fun `formatDuration formats mm_ss and h_mm_ss cleanly`() {
        assertEquals("00:00", TimeFormatters.formatDuration(0L))
        assertEquals("00:00", TimeFormatters.formatDuration(-5_000L))
        assertEquals("01:05", TimeFormatters.formatDuration(65_000L))
        assertEquals("1:01:01", TimeFormatters.formatDuration(3_661_000L))
    }

    @Test
    fun `formatRemaining rounds nicely and clamps minimum to 1m`() {
        assertEquals("1m", TimeFormatters.formatRemaining(10_000L))
        assertEquals("5m", TimeFormatters.formatRemaining(300_000L))
        assertEquals("1h", TimeFormatters.formatRemaining(3_600_000L))
        assertEquals("1h 15m", TimeFormatters.formatRemaining(4_500_000L))
    }

    @Test
    fun `formatPlaybackSpeed avoids rounding glitches`() {
        assertEquals("0.75×", TimeFormatters.formatPlaybackSpeed(0.75f))
        assertEquals("1.0×", TimeFormatters.formatPlaybackSpeed(1.0f))
        assertEquals("1.25×", TimeFormatters.formatPlaybackSpeed(1.25f))
        assertEquals("1.5×", TimeFormatters.formatPlaybackSpeed(1.5f))
        assertEquals("1.75×", TimeFormatters.formatPlaybackSpeed(1.75f))
        assertEquals("2.0×", TimeFormatters.formatPlaybackSpeed(2.0f))
        assertEquals("2.5×", TimeFormatters.formatPlaybackSpeed(2.5f))
    }
}
