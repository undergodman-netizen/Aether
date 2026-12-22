package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.data.PdfEntity
import com.example.data.StudyPriorityEngine
import com.example.data.StudySortMode
import com.example.data.VideoEntity
import com.example.ui.components.GridVideoCard
import com.example.ui.components.ListVideoCard
import com.example.ui.components.PdfOptionsBottomSheet
import com.example.ui.components.PdfRowCard
import com.example.ui.components.ResumePdfHeroCard
import com.example.ui.components.ResumeVideoHeroCard
import com.example.ui.components.ReviseCompactCard
import com.example.ui.components.SubjectSelectionBottomSheet
import com.example.ui.components.UpNextCompactCard
import com.example.ui.components.VideoOptionsBottomSheet
import com.example.ui.components.rememberVideoImageLoader
import com.example.viewmodel.LibraryUiEvent
import com.example.viewmodel.VideoViewModel

private enum class HomeFilter(val label: String) {
    ALL("All"),
    PINNED("Pinned"),
    VIDEOS("Videos"),
    PDFS("PDFs"),
    WEAK("Weak"),
    DONE("Done")
}

private enum class PendingImportType { VIDEO, PDF }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: VideoViewModel,
    onVideoClick: (uri: String, startPosition: Long) -> Unit,
    onPdfClick: (uri: String) -> Unit,
    onOpenShots: (videoUri: String) -> Unit,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val imageLoader = rememberVideoImageLoader()
    val snackbarHostState = remember { SnackbarHostState() }

    val videos by viewModel.videosWithStats.collectAsStateWithLifecycle()
    val pdfs by viewModel.allPdfs.collectAsStateWithLifecycle()
    val weakSubjects by viewModel.weakSubjects.collectAsStateWithLifecycle()

    var selectedFilter by rememberSaveable { mutableStateOf(HomeFilter.ALL) }
    var sortMode by rememberSaveable { mutableStateOf(StudySortMode.PRIORITY) }
    var isGridView by rememberSaveable { mutableStateOf(false) }

    var showImportMenu by remember { mutableStateOf(false) }
    var pendingImportType by remember { mutableStateOf<PendingImportType?>(null) }
    var pendingImportUris by remember { mutableStateOf<List<Uri>>(emptyList()) }

    var activeVideoOptions by remember { mutableStateOf<VideoEntity?>(null) }
    var activePdfOptions by remember { mutableStateOf<PdfEntity?>(null) }
    var reassignVideo by remember { mutableStateOf<VideoEntity?>(null) }
    var reassignPdf by remember { mutableStateOf<PdfEntity?>(null) }

    val customSubjects = remember(videos, pdfs) {
        (videos.map { it.video.subject } + pdfs.map { it.subject }).distinct()
    }

    val videoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            pendingImportType = PendingImportType.VIDEO
            pendingImportUris = uris
        }
    }

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            pendingImportType = PendingImportType.PDF
            pendingImportUris = uris
        }
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(viewModel, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.uiEvents.collect { event ->
                when (event) {
                    is LibraryUiEvent.Message -> {
                        snackbarHostState.showSnackbar(event.text, duration = SnackbarDuration.Short)
                    }
                    is LibraryUiEvent.VideoDeleted -> {
                        val result = snackbarHostState.showSnackbar(
                            message = "Removed \"${event.video.title}\"",
                            actionLabel = "Undo",
                            duration = SnackbarDuration.Short
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            viewModel.restoreVideo(event.video)
                        } else {
                            viewModel.commitDeleteVideo(event.video.id)
                        }
                    }
                    is LibraryUiEvent.PdfDeleted -> {
                        val result = snackbarHostState.showSnackbar(
                            message = "Removed \"${event.pdf.title}\"",
                            actionLabel = "Undo",
                            duration = SnackbarDuration.Short
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            viewModel.restorePdf(event.pdf)
                        } else {
                            viewModel.commitDeletePdf(event.pdf.id)
                        }
                    }
                    is LibraryUiEvent.ShotDeleted -> {
                        val result = snackbarHostState.showSnackbar(
                            message = "Shot deleted",
                            actionLabel = "Undo",
                            duration = SnackbarDuration.Short
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            viewModel.restoreShot(event.shot)
                        } else {
                            viewModel.commitDeleteShot(event.shot.id)
                        }
                    }
                }
            }
        }
    }

    val resumeVideo = remember(videos) { StudyPriorityEngine.pickResumeVideo(videos) }
    val resumePdf = remember(pdfs, resumeVideo) {
        if (resumeVideo != null) null
        else pdfs.filter { it.lastOpenedAt > 0L }.maxByOrNull { it.lastOpenedAt }
    }
    val upNextVideos = remember(videos, resumeVideo, weakSubjects) {
        StudyPriorityEngine.buildUpNextQueue(
            videos = videos,
            excludeVideoId = resumeVideo?.video?.id,
            weakSubjects = weakSubjects,
            limit = 8
        )
    }
    val reviseVideos = remember(videos) {
        videos
            .filter { it.shotsCount > 0 || it.notesCount > 0 }
            .sortedByDescending { maxOf(it.video.lastWatchedAt, it.video.timestampAdded) }
            .take(8)
    }

    val sortedVideos = remember(videos, sortMode, weakSubjects, selectedFilter) {
        val base = StudyPriorityEngine.sortVideos(videos, sortMode, weakSubjects)
        when (selectedFilter) {
            HomeFilter.ALL, HomeFilter.VIDEOS -> base
            HomeFilter.PINNED -> base.filter { it.video.isPinned }
            HomeFilter.WEAK -> base.filter { it.video.subject in weakSubjects }
            HomeFilter.DONE -> base.filter { it.isFinished }
            HomeFilter.PDFS -> emptyList()
        }
    }

    val sortedPdfs = remember(pdfs, sortMode, weakSubjects, selectedFilter) {
        val base = StudyPriorityEngine.sortPdfs(pdfs, sortMode, weakSubjects)
        when (selectedFilter) {
            HomeFilter.ALL, HomeFilter.PDFS -> base
            HomeFilter.PINNED -> base.filter { it.isPinned }
            HomeFilter.WEAK -> base.filter { it.subject in weakSubjects }
            HomeFilter.VIDEOS, HomeFilter.DONE -> emptyList()
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Aether",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                actions = {
                    IconButton(
                        onClick = onOpenSearch,
                        modifier = Modifier.testTag("home_search_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = "Search library",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Box {
                        Surface(
                            onClick = { showImportMenu = true },
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .padding(end = 12.dp)
                                .testTag("home_import_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Add,
                                    contentDescription = "Import files",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "Import",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = showImportMenu,
                            onDismissRequest = { showImportMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Import videos") },
                                leadingIcon = {
                                    Icon(Icons.Outlined.VideoLibrary, contentDescription = null)
                                },
                                onClick = {
                                    showImportMenu = false
                                    videoPickerLauncher.launch(arrayOf("video/*"))
                                },
                                modifier = Modifier.testTag("import_videos_option")
                            )
                            DropdownMenuItem(
                                text = { Text("Import PDFs") },
                                leadingIcon = {
                                    Icon(Icons.Outlined.Description, contentDescription = null)
                                },
                                onClick = {
                                    showImportMenu = false
                                    pdfPickerLauncher.launch(arrayOf("application/pdf"))
                                },
                                modifier = Modifier.testTag("import_pdfs_option")
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        if (videos.isEmpty() && pdfs.isEmpty()) {
            EmptyStudyState(
                onImportVideos = { videoPickerLauncher.launch(arrayOf("video/*")) },
                onImportPdfs = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            )
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(bottom = 28.dp)
            ) {
                // 1. Continue section
                if (resumeVideo != null) {
                    item(key = "header_continue") {
                        SectionHeading(title = "Continue")
                    }
                    item(key = "resume_video_${resumeVideo.video.id}") {
                        ResumeVideoHeroCard(
                            item = resumeVideo,
                            imageLoader = imageLoader,
                            onClick = {
                                onVideoClick(resumeVideo.video.uri, resumeVideo.video.lastPlayedPosition)
                            },
                            onOptionsClick = { activeVideoOptions = resumeVideo.video },
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                    }
                } else if (resumePdf != null) {
                    item(key = "header_continue_pdf") {
                        SectionHeading(title = "Continue reading")
                    }
                    item(key = "resume_pdf_${resumePdf.id}") {
                        ResumePdfHeroCard(
                            pdf = resumePdf,
                            onClick = { onPdfClick(resumePdf.uri) },
                            onOptionsClick = { activePdfOptions = resumePdf },
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                    }
                }

                // 2. Minimal Up Next strip (recent & unfinished order)
                if (upNextVideos.isNotEmpty()) {
                    item(key = "header_up_next") {
                        SectionHeading(title = "Up next")
                    }
                    item(key = "up_next_row") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(upNextVideos, key = { it.video.id }) { item ->
                                UpNextCompactCard(
                                    item = item,
                                    imageLoader = imageLoader,
                                    onClick = {
                                        onVideoClick(item.video.uri, item.video.lastPlayedPosition)
                                    }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                    }
                }

                // 3. Revise strip (only lectures with saved shots or notes)
                if (reviseVideos.isNotEmpty()) {
                    item(key = "header_revise") {
                        SectionHeading(title = "Revise")
                    }
                    item(key = "revise_row") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(reviseVideos, key = { "rev_${it.video.id}" }) { item ->
                                ReviseCompactCard(
                                    item = item,
                                    onClick = {
                                        if (item.shotsCount > 0) {
                                            onOpenShots(item.video.uri)
                                        } else {
                                            onVideoClick(item.video.uri, item.video.lastPlayedPosition)
                                        }
                                    }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(20.dp))
                    }
                }

                // 4. All files controls (filters + sort + layout toggle)
                item(key = "all_files_controls") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "All files",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                onClick = {
                                    val modes = StudySortMode.entries
                                    sortMode = modes[(sortMode.ordinal + 1) % modes.size]
                                },
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.testTag("home_sort_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Sort,
                                        contentDescription = "Change sort order",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = sortMode.label,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            IconButton(
                                onClick = { isGridView = !isGridView },
                                modifier = Modifier.testTag("home_layout_toggle")
                            ) {
                                Icon(
                                    imageVector = if (isGridView) Icons.AutoMirrored.Rounded.ViewList else Icons.Outlined.GridView,
                                    contentDescription = if (isGridView) "Switch to list view" else "Switch to grid view",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        HomeFilter.entries.forEach { filter ->
                            val selected = selectedFilter == filter
                            FilterChip(
                                selected = selected,
                                onClick = { selectedFilter = filter },
                                label = { Text(filter.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                ),
                                modifier = Modifier.testTag("home_filter_${filter.name.lowercase()}")
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                }

                if (sortedVideos.isEmpty() && sortedPdfs.isEmpty()) {
                    item(key = "filtered_empty") {
                        Text(
                            text = "No files match this filter.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp)
                        )
                    }
                } else {
                    if (isGridView && sortedVideos.isNotEmpty()) {
                        val rows = sortedVideos.chunked(2)
                        items(rows, key = { row -> "grid_${row.first().video.id}" }) { rowItems ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                rowItems.forEach { item ->
                                    GridVideoCard(
                                        item = item,
                                        imageLoader = imageLoader,
                                        onClick = {
                                            onVideoClick(item.video.uri, item.video.lastPlayedPosition)
                                        },
                                        onOptionsClick = { activeVideoOptions = item.video },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (rowItems.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    } else {
                        items(sortedVideos, key = { "vid_${it.video.id}" }) { item ->
                            ListVideoCard(
                                item = item,
                                imageLoader = imageLoader,
                                onClick = {
                                    onVideoClick(item.video.uri, item.video.lastPlayedPosition)
                                },
                                onOptionsClick = { activeVideoOptions = item.video },
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp)
                            )
                        }
                    }

                    if (sortedPdfs.isNotEmpty()) {
                        if (sortedVideos.isNotEmpty()) {
                            item(key = "pdfs_divider_heading") {
                                Spacer(modifier = Modifier.height(10.dp))
                                SectionHeading(title = "PDF notes")
                            }
                        }
                        items(sortedPdfs, key = { "pdf_${it.id}" }) { pdf ->
                            PdfRowCard(
                                pdf = pdf,
                                onClick = { onPdfClick(pdf.uri) },
                                onOptionsClick = { activePdfOptions = pdf },
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // Subject assignment sheet after batch import
    if (pendingImportType != null && pendingImportUris.isNotEmpty()) {
        val count = pendingImportUris.size
        val kind = if (pendingImportType == PendingImportType.VIDEO) "video" else "PDF"
        SubjectSelectionBottomSheet(
            title = "Assign $count $kind${if (count == 1) "" else "s"} to subject",
            existingCustomSubjects = customSubjects,
            onSubjectSelected = { subject ->
                if (pendingImportType == PendingImportType.VIDEO) {
                    viewModel.importVideos(context, pendingImportUris, subject)
                } else {
                    viewModel.importPdfs(context, pendingImportUris, subject)
                }
                pendingImportType = null
                pendingImportUris = emptyList()
            },
            onDismiss = {
                pendingImportType = null
                pendingImportUris = emptyList()
            }
        )
    }

    activeVideoOptions?.let { video ->
        VideoOptionsBottomSheet(
            video = video,
            onDismiss = { activeVideoOptions = null },
            onTogglePin = { viewModel.togglePinVideo(video) },
            onToggleCompleted = { viewModel.toggleCompleteVideo(video) },
            onRename = { newTitle -> viewModel.updateVideo(video.copy(title = newTitle)) },
            onChangeSubjectClick = { reassignVideo = video },
            onViewShots = { onOpenShots(video.uri) },
            onDelete = { viewModel.requestDeleteVideo(video) }
        )
    }

    activePdfOptions?.let { pdf ->
        PdfOptionsBottomSheet(
            pdf = pdf,
            onDismiss = { activePdfOptions = null },
            onTogglePin = { viewModel.togglePinPdf(pdf) },
            onRename = { newTitle -> viewModel.updatePdf(pdf.copy(title = newTitle)) },
            onChangeSubjectClick = { reassignPdf = pdf },
            onDelete = { viewModel.requestDeletePdf(pdf) }
        )
    }

    reassignVideo?.let { video ->
        SubjectSelectionBottomSheet(
            title = "Move lecture to subject",
            selectedSubject = video.subject,
            existingCustomSubjects = customSubjects,
            onSubjectSelected = { subject ->
                viewModel.updateVideo(video.copy(subject = subject))
                reassignVideo = null
            },
            onDismiss = { reassignVideo = null }
        )
    }

    reassignPdf?.let { pdf ->
        SubjectSelectionBottomSheet(
            title = "Move PDF to subject",
            selectedSubject = pdf.subject,
            existingCustomSubjects = customSubjects,
            onSubjectSelected = { subject ->
                viewModel.updatePdf(pdf.copy(subject = subject))
                reassignPdf = null
            },
            onDismiss = { reassignPdf = null }
        )
    }
}

@Composable
private fun SectionHeading(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
    )
}

@Composable
private fun EmptyStudyState(
    onImportVideos: () -> Unit,
    onImportPdfs: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.size(64.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Icons.Outlined.VideoLibrary,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(30.dp)
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Your study queue is empty",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Import offline lecture videos or PDF notes to start tracking progress, frame shots, and annotations.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center
        )
        Spacer(modifier = Modifier.height(22.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Button(
                onClick = onImportVideos,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("empty_import_videos_button")
            ) {
                Text("Import videos")
            }
            OutlinedButton(
                onClick = onImportPdfs,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.testTag("empty_import_pdfs_button")
            ) {
                Text("Import PDFs")
            }
        }
    }
}
