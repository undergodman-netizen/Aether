package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Contrast
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.PdfEntity
import com.example.model.AnnotationCommand
import com.example.model.AnnotationConfig
import com.example.model.PdfReadingFilter
import com.example.ui.components.AnnotationToolbar
import com.example.ui.components.PdfViewer
import com.example.ui.components.rememberPdfViewportController
import com.example.ui.theme.MonoTabularSmall
import com.example.viewmodel.VideoViewModel
import kotlinx.coroutines.flow.MutableSharedFlow

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfViewerScreen(
    pdfUri: String,
    viewModel: VideoViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val viewportController = rememberPdfViewportController()
    val pdfState by produceState(
        initialValue = false to (null as PdfEntity?),
        key1 = pdfUri
    ) {
        viewModel.observePdfByUri(pdfUri).collect { entity ->
            value = true to entity
        }
    }
    val isPdfMetadataLoaded = pdfState.first
    val pdfEntity = pdfState.second
    val annotatedPages by remember(pdfUri) { viewModel.observeAnnotatedPdfPages(pdfUri) }
        .collectAsStateWithLifecycle(initialValue = emptyList())

    var annotationConfig by remember { mutableStateOf(AnnotationConfig(isEnabled = true)) }
    var showToolbar by remember { mutableStateOf(true) }
    var readingFilter by remember { mutableStateOf(PdfReadingFilter.ORIGINAL) }
    val annotationCommands = remember { MutableSharedFlow<AnnotationCommand>(extraBufferCapacity = 8) }

    var currentPage by remember { mutableIntStateOf(0) }
    var totalPages by remember { mutableIntStateOf(0) }
    var showGoToPageDialog by remember { mutableStateOf(false) }
    var pageInput by remember { mutableStateOf("") }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = pdfEntity?.title ?: "PDF Notes",
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (pdfEntity?.subject?.isNotBlank() == true) {
                            Text(
                                text = pdfEntity!!.subject,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("pdf_viewer_back")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    if (totalPages > 0) {
                        TextButton(
                            onClick = {
                                pageInput = "${currentPage + 1}"
                                showGoToPageDialog = true
                            },
                            modifier = Modifier.testTag("pdf_goto_page_button")
                        ) {
                            Text(
                                text = "${currentPage + 1} / $totalPages",
                                style = MonoTabularSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            val values = PdfReadingFilter.entries
                            readingFilter = values[(readingFilter.ordinal + 1) % values.size]
                        },
                        modifier = Modifier.testTag("pdf_reading_filter_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Contrast,
                            contentDescription = "Reading mode: ${readingFilter.label}",
                            tint = if (readingFilter != PdfReadingFilter.ORIGINAL) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }

                    IconButton(
                        onClick = { showToolbar = !showToolbar },
                        modifier = Modifier.testTag("pdf_draw_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Draw,
                            contentDescription = if (showToolbar) "Hide ink dock" else "Show ink dock",
                            tint = if (showToolbar) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            PdfViewer(
                uriString = pdfUri,
                annotationConfig = annotationConfig,
                annotationCommands = annotationCommands,
                readingFilter = readingFilter,
                controller = viewportController,
                initialPageIndex = pdfEntity?.lastPageIndex ?: 0,
                initialScrollOffsetFraction = pdfEntity?.lastScrollOffsetFraction ?: 0f,
                isMetadataLoaded = isPdfMetadataLoaded,
                onPageChanged = { pageIdx, total, offsetFrac ->
                    currentPage = pageIdx
                    totalPages = total
                    viewModel.updatePdfReadingProgress(pdfUri, pageIdx, offsetFrac)
                },
                modifier = Modifier.fillMaxSize()
            )

            if (showToolbar) {
                AnnotationToolbar(
                    config = annotationConfig,
                    onConfigChange = { annotationConfig = it },
                    onCommand = { annotationCommands.tryEmit(it) },
                    showFingerDrawToggle = true,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(12.dp)
                )
            }
        }
    }

    if (showGoToPageDialog && totalPages > 0) {
        val parsed = pageInput.trim().toIntOrNull()
        val isValid = parsed != null && parsed in 1..totalPages

        AlertDialog(
            onDismissRequest = { showGoToPageDialog = false },
            title = { Text("Jump to page") },
            text = {
                Column {
                    OutlinedTextField(
                        value = pageInput,
                        onValueChange = { pageInput = it.filter(Char::isDigit) },
                        label = { Text("Page (1–$totalPages)") },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (annotatedPages.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Annotated pages",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            annotatedPages.forEach { pageIdx ->
                                FilterChip(
                                    selected = pageIdx == currentPage,
                                    onClick = {
                                        showGoToPageDialog = false
                                        viewportController.jumpToPage(pageIdx, 0f)
                                    },
                                    label = {
                                        Text(
                                            text = "P.${pageIdx + 1}",
                                            style = MonoTabularSmall
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = isValid,
                    onClick = {
                        val target = (parsed!! - 1).coerceIn(0, totalPages - 1)
                        showGoToPageDialog = false
                        viewportController.jumpToPage(target, 0f)
                    }
                ) {
                    Text("Go")
                }
            },
            dismissButton = {
                TextButton(onClick = { showGoToPageDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
