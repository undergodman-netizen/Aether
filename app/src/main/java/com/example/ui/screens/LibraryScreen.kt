package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.Constants
import com.example.ui.components.ListVideoCard
import com.example.ui.components.PdfRowCard
import com.example.ui.components.formatDuration
import com.example.ui.components.rememberVideoImageLoader
import com.example.ui.theme.MonoTabularSmall
import com.example.ui.theme.ThemeConfig
import com.example.viewmodel.VideoViewModel

data class SubjectSummary(
    val name: String,
    val videoCount: Int,
    val completedVideoCount: Int,
    val pdfCount: Int,
    val isWeak: Boolean
) {
    val totalCount: Int get() = videoCount + pdfCount
    val completionFraction: Float
        get() = if (videoCount > 0) completedVideoCount.toFloat() / videoCount.toFloat() else 0f
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    viewModel: VideoViewModel,
    onSubjectClick: (String) -> Unit,
    onSubjectsListClick: () -> Unit,
    onHistoryClick: () -> Unit,
    onBookmarksClick: () -> Unit,
    onVideoClick: (uri: String, startPosition: Long) -> Unit,
    onPdfClick: (uri: String) -> Unit,
    modifier: Modifier = Modifier
) {
    val imageLoader = rememberVideoImageLoader()
    val videos by viewModel.videosWithStats.collectAsStateWithLifecycle()
    val pdfs by viewModel.allPdfs.collectAsStateWithLifecycle()
    val shots by viewModel.allShots.collectAsStateWithLifecycle()
    val notes by viewModel.allNotes.collectAsStateWithLifecycle()
    val history by viewModel.watchedHistory.collectAsStateWithLifecycle()
    val weakSubjects by viewModel.weakSubjects.collectAsStateWithLifecycle()

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showEmptySubjects by rememberSaveable { mutableStateOf(false) }

    val videoTitleByUri = remember(videos) {
        videos.associate { it.video.uri to it.video.title }
    }

    val subjectSummaries = remember(videos, pdfs, weakSubjects) {
        val custom = (videos.map { it.video.subject } + pdfs.map { it.subject })
            .filter { it.isNotBlank() && it !in Constants.neetPgSubjects }
            .distinct()
            .sorted()
        val allNames = (custom + Constants.neetPgSubjects).distinct()
        allNames.map { subject ->
            val subVideos = videos.filter { it.video.subject == subject }
            val subPdfs = pdfs.filter { it.subject == subject }
            SubjectSummary(
                name = subject,
                videoCount = subVideos.size,
                completedVideoCount = subVideos.count { it.isFinished },
                pdfCount = subPdfs.size,
                isWeak = subject in weakSubjects
            )
        }
    }

    val populatedSubjects = remember(subjectSummaries) {
        subjectSummaries
            .filter { it.totalCount > 0 }
            .sortedWith(compareByDescending<SubjectSummary> { it.isWeak }.thenByDescending { it.totalCount })
    }
    val emptySubjects = remember(subjectSummaries) {
        subjectSummaries.filter { it.totalCount == 0 }
    }

    val trimmedQuery = searchQuery.trim()
    val isSearching = trimmedQuery.isNotEmpty()

    val matchingVideos = remember(videos, trimmedQuery) {
        if (!isSearching) emptyList()
        else videos.filter {
            it.video.title.contains(trimmedQuery, ignoreCase = true) ||
                it.video.subject.contains(trimmedQuery, ignoreCase = true)
        }
    }
    val matchingPdfs = remember(pdfs, trimmedQuery) {
        if (!isSearching) emptyList()
        else pdfs.filter {
            it.title.contains(trimmedQuery, ignoreCase = true) ||
                it.subject.contains(trimmedQuery, ignoreCase = true)
        }
    }
    val matchingNotes = remember(notes, trimmedQuery) {
        if (!isSearching) emptyList()
        else notes.filter { it.noteText.contains(trimmedQuery, ignoreCase = true) }
    }
    val matchingSubjects = remember(subjectSummaries, trimmedQuery) {
        if (!isSearching) emptyList()
        else subjectSummaries.filter { it.name.contains(trimmedQuery, ignoreCase = true) }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Library",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Unified instant search bar (videos, PDFs, subjects, notes)
            item(key = "library_search_bar") {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search lectures, PDFs, notes, subjects") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    },
                    trailingIcon = if (isSearching) {
                        {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Clear search"
                                )
                            }
                        }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("library_search_input")
                )
            }

            if (isSearching) {
                val noResults = matchingVideos.isEmpty() &&
                    matchingPdfs.isEmpty() &&
                    matchingNotes.isEmpty() &&
                    matchingSubjects.isEmpty()

                if (noResults) {
                    item(key = "search_empty") {
                        Text(
                            text = "No results for \"$trimmedQuery\"",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 24.dp)
                        )
                    }
                } else {
                    if (matchingNotes.isNotEmpty()) {
                        item(key = "search_notes_header") {
                            LibrarySectionLabel("Notes (${matchingNotes.size})")
                        }
                        items(matchingNotes, key = { "note_${it.id}" }) { note ->
                            Surface(
                                onClick = { onVideoClick(note.videoUri, note.timestamp) },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.StickyNote2,
                                        contentDescription = null,
                                        tint = ThemeConfig.accentAmber,
                                        modifier = Modifier
                                            .padding(top = 2.dp)
                                            .size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = formatDuration(note.timestamp),
                                                style = MonoTabularSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                            Text(
                                                text = videoTitleByUri[note.videoUri] ?: "Lecture",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = note.noteText,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 3,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (matchingVideos.isNotEmpty()) {
                        item(key = "search_videos_header") {
                            LibrarySectionLabel("Videos (${matchingVideos.size})")
                        }
                        items(matchingVideos, key = { "svid_${it.video.id}" }) { item ->
                            ListVideoCard(
                                item = item,
                                imageLoader = imageLoader,
                                onClick = { onVideoClick(item.video.uri, item.video.lastPlayedPosition) },
                                onOptionsClick = { onSubjectClick(item.video.subject) }
                            )
                        }
                    }

                    if (matchingPdfs.isNotEmpty()) {
                        item(key = "search_pdfs_header") {
                            LibrarySectionLabel("PDFs (${matchingPdfs.size})")
                        }
                        items(matchingPdfs, key = { "spdf_${it.id}" }) { pdf ->
                            PdfRowCard(
                                pdf = pdf,
                                onClick = { onPdfClick(pdf.uri) },
                                onOptionsClick = { onSubjectClick(pdf.subject) }
                            )
                        }
                    }

                    if (matchingSubjects.isNotEmpty()) {
                        item(key = "search_subjects_header") {
                            LibrarySectionLabel("Subjects (${matchingSubjects.size})")
                        }
                        items(matchingSubjects, key = { "ssub_${it.name}" }) { summary ->
                            SubjectProgressRow(
                                summary = summary,
                                onClick = { onSubjectClick(summary.name) },
                                onToggleWeak = { viewModel.toggleWeakSubject(summary.name) }
                            )
                        }
                    }
                }
            } else {
                // Quick-access tiles
                item(key = "quick_access_tiles") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        QuickLibraryTile(
                            icon = Icons.Outlined.PhotoLibrary,
                            label = "Shots",
                            count = shots.size,
                            onClick = onBookmarksClick,
                            tag = "library_tile_shots",
                            modifier = Modifier.weight(1f)
                        )
                        QuickLibraryTile(
                            icon = Icons.Outlined.History,
                            label = "History",
                            count = history.size,
                            onClick = onHistoryClick,
                            tag = "library_tile_history",
                            modifier = Modifier.weight(1f)
                        )
                        QuickLibraryTile(
                            icon = Icons.Outlined.Folder,
                            label = "Subjects",
                            count = populatedSubjects.size,
                            onClick = onSubjectsListClick,
                            tag = "library_tile_subjects",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Active Subjects
                item(key = "active_subjects_header") {
                    Spacer(modifier = Modifier.height(4.dp))
                    LibrarySectionLabel(
                        if (populatedSubjects.isEmpty()) "Subjects" else "Active subjects"
                    )
                }

                if (populatedSubjects.isEmpty()) {
                    item(key = "no_populated_subjects") {
                        Text(
                            text = "No subjects have files yet. Import videos or PDFs from the Study tab.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                } else {
                    items(populatedSubjects, key = { "pop_${it.name}" }) { summary ->
                        SubjectProgressRow(
                            summary = summary,
                            onClick = { onSubjectClick(summary.name) },
                            onToggleWeak = { viewModel.toggleWeakSubject(summary.name) }
                        )
                    }
                }

                // Collapsible empty subjects
                if (emptySubjects.isNotEmpty()) {
                    item(key = "toggle_empty_subjects") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showEmptySubjects = !showEmptySubjects }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "All NEET PG subjects (${emptySubjects.size} empty)",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Icon(
                                imageVector = if (showEmptySubjects) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = if (showEmptySubjects) "Collapse subjects" else "Expand subjects",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (showEmptySubjects) {
                        items(emptySubjects, key = { "empty_${it.name}" }) { summary ->
                            SubjectProgressRow(
                                summary = summary,
                                onClick = { onSubjectClick(summary.name) },
                                onToggleWeak = { viewModel.toggleWeakSubject(summary.name) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LibrarySectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(top = 6.dp, bottom = 2.dp)
    )
}

@Composable
private fun QuickLibraryTile(
    icon: ImageVector,
    label: String,
    count: Int,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier.testTag(tag)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "$count",
                    style = MonoTabularSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun SubjectProgressRow(
    summary: SubjectSummary,
    onClick: () -> Unit,
    onToggleWeak: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .fillMaxWidth()
            .testTag("subject_row_${summary.name}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = summary.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(3.dp))
                val subtitle = if (summary.totalCount == 0) {
                    "Empty"
                } else {
                    buildList {
                        if (summary.videoCount > 0) {
                            add("${summary.videoCount} video${if (summary.videoCount == 1) "" else "s"}")
                        }
                        if (summary.pdfCount > 0) {
                            add("${summary.pdfCount} PDF${if (summary.pdfCount == 1) "" else "s"}")
                        }
                        if (summary.completedVideoCount > 0) {
                            add("${summary.completedVideoCount}/${summary.videoCount} done")
                        }
                    }.joinToString(" · ")
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (summary.videoCount > 0) {
                    Spacer(modifier = Modifier.height(8.dp))
                    LinearProgressIndicator(
                        progress = { summary.completionFraction },
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .height(3.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                        drawStopIndicator = {}
                    )
                }
            }

            IconButton(
                onClick = onToggleWeak,
                modifier = Modifier.testTag("toggle_weak_${summary.name}")
            ) {
                Icon(
                    imageVector = if (summary.isWeak) Icons.Rounded.Flag else Icons.Outlined.Flag,
                    contentDescription = if (summary.isWeak) "Unmark weak subject" else "Mark as weak subject",
                    tint = if (summary.isWeak) ThemeConfig.accentAmber else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                )
            }
        }
    }
}
