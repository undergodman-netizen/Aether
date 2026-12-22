package com.example

import com.example.data.StudyPriorityEngine
import com.example.data.StudySortMode
import com.example.data.VideoEntity
import com.example.data.VideoWithStudyStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyPriorityEngineTest {

    private val now = 1_700_000_000_000L

    private fun makeVideo(
        id: Int,
        title: String,
        subject: String = "Pathology",
        duration: Long = 1_000_000L,
        position: Long = 0L,
        lastWatchedAt: Long = 0L,
        addedAt: Long = now,
        pinned: Boolean = false,
        completed: Boolean = false,
        shotsCount: Int = 0,
        notesCount: Int = 0
    ): VideoWithStudyStats = VideoWithStudyStats(
        video = VideoEntity(
            id = id,
            uri = "content://media/video/$id",
            title = title,
            subject = subject,
            timestampAdded = addedAt,
            duration = duration,
            lastPlayedPosition = position,
            lastWatchedAt = lastWatchedAt,
            isPinned = pinned,
            isCompleted = completed
        ),
        shotsCount = shotsCount,
        notesCount = notesCount
    )

    @Test
    fun `naturalCompare orders numeric suffixes numerically`() {
        assertTrue(StudyPriorityEngine.naturalCompare("Lecture 2", "Lecture 10") < 0)
        assertTrue(StudyPriorityEngine.naturalCompare("Lecture 10", "Lecture 2") > 0)
        assertEquals(0, StudyPriorityEngine.naturalCompare("anatomy", "Anatomy"))
    }

    @Test
    fun `computeVideoScore boosts pinned weak and in-progress items and penalizes finished`() {
        val base = makeVideo(id = 1, title = "Base", addedAt = now)
        val pinned = makeVideo(id = 2, title = "Pinned", pinned = true, addedAt = now)
        val weak = makeVideo(id = 3, title = "Weak", subject = "Biochemistry", addedAt = now)
        val finished = makeVideo(id = 4, title = "Done", completed = true, addedAt = now)

        val baseScore = StudyPriorityEngine.computeVideoScore(base, isWeakSubject = false, nowMs = now)
        val pinnedScore = StudyPriorityEngine.computeVideoScore(pinned, isWeakSubject = false, nowMs = now)
        val weakScore = StudyPriorityEngine.computeVideoScore(weak, isWeakSubject = true, nowMs = now)
        val finishedScore = StudyPriorityEngine.computeVideoScore(finished, isWeakSubject = false, nowMs = now)

        assertTrue(pinnedScore > baseScore)
        assertTrue(weakScore > baseScore)
        assertTrue(finishedScore < baseScore)
    }

    @Test
    fun `pickResumeVideo selects most recently watched in-progress lecture`() {
        val older = makeVideo(id = 1, title = "Older", position = 200_000L, lastWatchedAt = now - 10_000L)
        val newer = makeVideo(id = 2, title = "Newer", position = 200_000L, lastWatchedAt = now - 1_000L)
        val done = makeVideo(id = 3, title = "Done", position = 950_000L, lastWatchedAt = now, completed = true)

        assertEquals(2, StudyPriorityEngine.pickResumeVideo(listOf(older, newer, done))?.video?.id)
        assertNull(StudyPriorityEngine.pickResumeVideo(listOf(done)))
    }

    @Test
    fun `buildUpNextQueue excludes active hero and finished videos`() {
        val hero = makeVideo(id = 1, title = "Hero", position = 200_000L, lastWatchedAt = now)
        val next = makeVideo(id = 2, title = "Next", position = 100_000L, lastWatchedAt = now - 1_000L)
        val finished = makeVideo(id = 3, title = "Finished", position = 950_000L, completed = true)

        val queue = StudyPriorityEngine.buildUpNextQueue(
            videos = listOf(hero, next, finished),
            excludeVideoId = hero.video.id,
            weakSubjects = emptySet()
        )
        assertEquals(listOf(2), queue.map { it.video.id })
    }

    @Test
    fun `sortVideos TITLE uses natural ordering`() {
        val v10 = makeVideo(id = 10, title = "Lecture 10")
        val v2 = makeVideo(id = 2, title = "Lecture 2")
        val v1 = makeVideo(id = 1, title = "Lecture 1")

        val sorted = StudyPriorityEngine.sortVideos(listOf(v10, v2, v1), StudySortMode.TITLE, emptySet())
        assertEquals(listOf("Lecture 1", "Lecture 2", "Lecture 10"), sorted.map { it.video.title })
    }
}
