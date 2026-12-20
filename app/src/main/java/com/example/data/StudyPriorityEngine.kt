package com.example.data

enum class StudySortMode(val label: String) {
    PRIORITY("Priority"),
    RECENT("Recent"),
    TITLE("A–Z")
}

object StudyPriorityEngine {

    private const val DAY_MS = 86_400_000L

    fun computeVideoScore(
        item: VideoWithStudyStats,
        isWeakSubject: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): Int {
        val lastActivity = maxOf(item.video.lastWatchedAt, item.video.timestampAdded)
        val daysSince = ((nowMs - lastActivity).coerceAtLeast(0L) / DAY_MS).toInt()

        var score = 0
        if (item.video.isPinned) score += 100
        if (item.isInProgress) score += 60
        score += (30 - daysSince * 3).coerceIn(0, 30)
        if (item.shotsCount > 0 || item.notesCount > 0) score += 20
        if (isWeakSubject) score += 25
        if (item.isFinished) score -= 80
        return score
    }

    fun computePdfScore(
        pdf: PdfEntity,
        isWeakSubject: Boolean,
        nowMs: Long = System.currentTimeMillis()
    ): Int {
        val lastActivity = maxOf(pdf.lastOpenedAt, pdf.timestampAdded)
        val daysSince = ((nowMs - lastActivity).coerceAtLeast(0L) / DAY_MS).toInt()

        var score = 0
        if (pdf.isPinned) score += 100
        if (pdf.lastPageIndex > 0) score += 45
        score += (30 - daysSince * 3).coerceIn(0, 30)
        if (isWeakSubject) score += 25
        return score
    }

    /**
     * Picks the single Resume Hero video: most recently watched unfinished lecture,
     * falling back to highest-priority unfinished item if any has playback progress.
     */
    fun pickResumeVideo(
        videos: List<VideoWithStudyStats>
    ): VideoWithStudyStats? {
        return videos
            .filter { it.isInProgress }
            .sortedWith(
                compareByDescending<VideoWithStudyStats> { it.video.lastWatchedAt }
                    .thenByDescending { it.video.timestampAdded }
            )
            .firstOrNull()
    }

    /**
     * Minimal, functional Up Next ordering: unfinished & most recently active first,
     * never duplicating the active Resume item.
     */
    fun buildUpNextQueue(
        videos: List<VideoWithStudyStats>,
        excludeVideoId: Int?,
        weakSubjects: Set<String>,
        limit: Int = 8
    ): List<VideoWithStudyStats> {
        val nowMs = System.currentTimeMillis()
        return videos
            .asSequence()
            .filter { it.video.id != excludeVideoId && !it.isFinished }
            .sortedWith(
                compareByDescending<VideoWithStudyStats> { it.isInProgress }
                    .thenByDescending { maxOf(it.video.lastWatchedAt, it.video.timestampAdded) }
                    .thenByDescending { computeVideoScore(it, it.video.subject in weakSubjects, nowMs) }
                    .thenComparator { a, b -> naturalCompare(a.video.title, b.video.title) }
            )
            .take(limit)
            .toList()
    }

    fun sortVideos(
        videos: List<VideoWithStudyStats>,
        mode: StudySortMode,
        weakSubjects: Set<String>
    ): List<VideoWithStudyStats> {
        val nowMs = System.currentTimeMillis()
        return when (mode) {
            StudySortMode.PRIORITY -> videos.sortedWith(
                compareByDescending<VideoWithStudyStats> {
                    computeVideoScore(it, it.video.subject in weakSubjects, nowMs)
                }
                    .thenByDescending { maxOf(it.video.lastWatchedAt, it.video.timestampAdded) }
                    .thenComparator { a, b -> naturalCompare(a.video.title, b.video.title) }
            )
            StudySortMode.RECENT -> videos.sortedWith(
                compareByDescending<VideoWithStudyStats> {
                    maxOf(it.video.lastWatchedAt, it.video.timestampAdded)
                }
                    .thenComparator { a, b -> naturalCompare(a.video.title, b.video.title) }
            )
            StudySortMode.TITLE -> videos.sortedWith { a, b -> naturalCompare(a.video.title, b.video.title) }
        }
    }

    fun sortPdfs(
        pdfs: List<PdfEntity>,
        mode: StudySortMode,
        weakSubjects: Set<String>
    ): List<PdfEntity> {
        val nowMs = System.currentTimeMillis()
        return when (mode) {
            StudySortMode.PRIORITY -> pdfs.sortedWith(
                compareByDescending<PdfEntity> {
                    computePdfScore(it, it.subject in weakSubjects, nowMs)
                }
                    .thenByDescending { maxOf(it.lastOpenedAt, it.timestampAdded) }
                    .thenComparator { a, b -> naturalCompare(a.title, b.title) }
            )
            StudySortMode.RECENT -> pdfs.sortedWith(
                compareByDescending<PdfEntity> {
                    maxOf(it.lastOpenedAt, it.timestampAdded)
                }
                    .thenComparator { a, b -> naturalCompare(a.title, b.title) }
            )
            StudySortMode.TITLE -> pdfs.sortedWith { a, b -> naturalCompare(a.title, b.title) }
        }
    }

    /**
     * Natural alphanumeric comparator so "Lecture 2" sorts before "Lecture 10".
     */
    fun naturalCompare(a: String, b: String): Int {
        var ia = 0
        var ib = 0
        val lenA = a.length
        val lenB = b.length
        while (ia < lenA && ib < lenB) {
            val ca = a[ia]
            val cb = b[ib]
            if (ca.isDigit() && cb.isDigit()) {
                var numA = 0L
                while (ia < lenA && a[ia].isDigit()) {
                    numA = (numA * 10 + (a[ia] - '0')).coerceAtMost(Long.MAX_VALUE / 10)
                    ia++
                }
                var numB = 0L
                while (ib < lenB && b[ib].isDigit()) {
                    numB = (numB * 10 + (b[ib] - '0')).coerceAtMost(Long.MAX_VALUE / 10)
                    ib++
                }
                if (numA != numB) return numA.compareTo(numB)
            } else {
                val diff = ca.lowercaseChar().compareTo(cb.lowercaseChar())
                if (diff != 0) return diff
                ia++
                ib++
            }
        }
        return (lenA - ia).compareTo(lenB - ib)
    }
}
