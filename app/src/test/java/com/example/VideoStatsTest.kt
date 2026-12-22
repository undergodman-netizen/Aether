package com.example

import com.example.data.VIDEO_COMPLETION_THRESHOLD
import com.example.data.VideoEntity
import com.example.data.VideoWithStudyStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoStatsTest {

    @Test
    fun `completion boundary at 92 percent is consistent between isInProgress and isFinished`() {
        val duration = 100_000L
        val justBelow = VideoWithStudyStats(
            video = VideoEntity(
                uri = "content://v/1",
                title = "Below",
                duration = duration,
                lastPlayedPosition = 91_999L
            )
        )
        val exact = VideoWithStudyStats(
            video = VideoEntity(
                uri = "content://v/2",
                title = "Exact",
                duration = duration,
                lastPlayedPosition = (duration * VIDEO_COMPLETION_THRESHOLD).toLong()
            )
        )

        assertTrue(justBelow.isInProgress)
        assertFalse(justBelow.isFinished)
        assertFalse(exact.isInProgress)
        assertTrue(exact.isFinished)
    }

    @Test
    fun `unknown duration video stays in progress once started until completed`() {
        val active = VideoWithStudyStats(
            video = VideoEntity(
                uri = "content://v/3",
                title = "UnknownDur",
                duration = 0L,
                lastPlayedPosition = 12_000L
            )
        )
        val done = active.copy(video = active.video.copy(isCompleted = true))

        assertTrue(active.isInProgress)
        assertFalse(active.isFinished)
        assertEquals(0L, active.remainingMs)

        assertFalse(done.isInProgress)
        assertTrue(done.isFinished)
    }
}
