package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Flag
import androidx.compose.material.icons.outlined.VideoLibrary
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.example.data.PdfEntity
import com.example.data.StudyPriorityEngine
import com.example.data.StudySortMode
import com.example.data.VideoEntity
import com.example.ui.components.ListVideoCard
import com.example.ui.components.PdfOptionsBottomSheet
import com.example.ui.components.PdfRowCard
import com.example.ui.components.SubjectSelectionBottomSheet
import com.example.ui.components.VideoOptionsBottomSheet
import com.example.ui.components.rememberVideoImageLoader
import com.example.ui.theme.ThemeConfig
import com.example.viewmodel.LibraryUiEvent
import com.example.viewmodel.VideoViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubjectDetailScreen(
    subjectName: String,
    viewModel: VideoViewModel,
    onVideoClick: (uri: String, startPosition: Long) -> Unit,
    onPdfClick: (uri: String) -> Unit,
    onOpenShots: (videoUri: String) -> Unit,
    onBack: () -> Unit,
    showBackButton: Boolean = true,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val imageLoader = rememberVideoImageLoader()
    val snackbarHostState = remember { SnackbarHostState() }

    val videosFlow = remember(subjectName) { viewModel.getVideosForSubject(subjectName) }
    val pdfsFlow = remember(subjectName) { viewModel.getPdfsForSubject(subjectName) }

    val subjectVideos by videosFlow.collectAsStateWithLifecycle()
    val subjectPdfs by pdfsFlow.collectAsStateWithLifecycle()
    val allVideos by viewModel.allVideos.collectAsStateWithLifecycle()
    val allPdfs by viewModel.allPdfs.collectAsStateWithLifecycle()
    val weakSubjects by viewModel.weakSubjects.collectAsStateWithLifecycle()

    val isWeak = subjectName in weakSubjects
    var sortMode by rememberSaveable { mutableStateOf(StudySortMode.PRIORITY) }
    var showImportMenu by remember { mutableStateOf(false) }

    var activeVideoOptions by remember { mutableStateOf<VideoEntity?>(null) }
    var activePdfOptions by remember { mutableStateOf<PdfEntity?>(null) }
    var reassignVideo by remember { mutableStateOf<VideoEntity?>(null) }
    var reassignPdf by remember { mutableStateOf<PdfEntity?>(null) }

    val customSubjects = remember(allVideos, allPdfs) {
        (allVideos.map { it.subject } + allPdfs.map { it.subject }).distinct()
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importVideos(context, uris, subjectName)
        }
    }

    val pdfPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importPdfs(context, uris, subjectName)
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
                        val res = snackbarHostState.showSnackbar(
                            message = "Removed \"${event.video.title}\"",
                            actionLabel = "Undo",
                            duration = SnackbarDuration.Short
                        )
                        if (res == SnackbarResult.ActionPerformed) viewModel.restoreVideo(event.video)
                        else viewModel.commitDeleteVideo(event.video.id)
                    }
                    is LibraryUiEvent.PdfDeleted -> {
                        val res = snackbarHostState.showSnackbar(
                            message = "Removed \"${event.pdf.title}\"",
                            actionLabel = "Undo",
                            duration = SnackbarDuration.Short
                        )
                        if (res == SnackbarResult.ActionPerformed) viewModel.restorePdf(event.pdf)
                        else viewModel.commitDeletePdf(event.pdf.id)
                    }
                    is LibraryUiEvent.ShotDeleted -> {
                        val res = snackbarHostState.showSnackbar(
                            message = "Shot deleted",
                            actionLabel = "Undo",
                            duration = SnackbarDuration.Short
                        )
                        if (res == SnackbarResult.ActionPerformed) viewModel.restoreShot(event.shot)
                        else viewModel.commitDeleteShot(event.shot.id)
                    }
                }
            }
        }
    }

    val sortedVideos = remember(subjectVideos, sortMode, weakSubjects) {
        StudyPriorityEngine.sortVideos(subjectVideos, sortMode, weakSubjects)
    }
    val sortedPdfs = remember(subjectPdfs, sortMode, weakSubjects) {
        StudyPriorityEngine.sortPdfs(subjectPdfs, sortMode, weakSubjects)
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = subjectName,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val countLine = "${subjectVideos.size} videos · ${subjectPdfs.size} PDFs"
                        Text(
                            text = countLine,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    if (showBackButton) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("subject_detail_back")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.toggleWeakSubject(subjectName) },
                        modifier = Modifier.testTag("subject_detail_weak_toggle")
                    ) {
                        Icon(
                            imageVector = if (isWeak) Icons.Rounded.Flag else Icons.Outlined.Flag,
                            contentDescription = if (isWeak) "Unmark weak subject" else "Mark as weak subject",
                            tint = if (isWeak) ThemeConfig.accentAmber else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Box {
                        IconButton(
                            onClick = { showImportMenu = true },
                            modifier = Modifier.testTag("subject_detail_import")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Add,
                                contentDescription = "Add files to $subjectName",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        DropdownMenu(
                            expanded = showImportMenu,
                            onDismissRequest = { showImportMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Import videos") },
                                leadingIcon = { Icon(Icons.Outlined.VideoLibrary, contentDescription = null) },
                                onClick = {
                                    showImportMenu = false
                                    videoPicker.launch(arrayOf("video/*"))
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Import PDFs") },
                                leadingIcon = { Icon(Icons.Outlined.Description, contentDescription = null) },
                                onClick = {
                                    showImportMenu = false
                                    pdfPicker.launch(arrayOf("application/pdf"))
                                }
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { innerPadding ->
        if (sortedVideos.isEmpty() && sortedPdfs.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 32.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "No files in $subjectName",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Add lecture videos or PDF notes directly to this subject.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { videoPicker.launch(arrayOf("video/*")) },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Import videos")
                    }
                    OutlinedButton(
                        onClick = { pdfPicker.launch(arrayOf("application/pdf")) },
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Import PDFs")
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item(key = "sort_bar") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isWeak) "Marked as weak subject" else "Study order",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isWeak) ThemeConfig.accentAmber else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            onClick = {
                                val modes = StudySortMode.entries
                                sortMode = modes[(sortMode.ordinal + 1) % modes.size]
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.testTag("subject_sort_button")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Sort,
                                    contentDescription = "Change sort",
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = sortMode.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }

                if (sortedVideos.isNotEmpty()) {
                    item(key = "videos_label") {
                        Text(
                            text = "Lectures",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                    items(sortedVideos, key = { "v_${it.video.id}" }) { item ->
                        ListVideoCard(
                            item = item,
                            imageLoader = imageLoader,
                            onClick = { onVideoClick(item.video.uri, item.video.lastPlayedPosition) },
                            onOptionsClick = { activeVideoOptions = item.video }
                        )
                    }
                }

                if (sortedPdfs.isNotEmpty()) {
                    item(key = "pdfs_label") {
                        Text(
                            text = "PDF notes",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                    items(sortedPdfs, key = { "p_${it.id}" }) { pdf ->
                        PdfRowCard(
                            pdf = pdf,
                            onClick = { onPdfClick(pdf.uri) },
                            onOptionsClick = { activePdfOptions = pdf }
                        )
                    }
                }
            }
        }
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
