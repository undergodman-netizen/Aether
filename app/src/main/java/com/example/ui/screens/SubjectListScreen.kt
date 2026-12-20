package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.Constants
import com.example.viewmodel.VideoViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubjectListScreen(
    viewModel: VideoViewModel,
    onSubjectClick: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val videos by viewModel.videosWithStats.collectAsStateWithLifecycle()
    val pdfs by viewModel.allPdfs.collectAsStateWithLifecycle()
    val weakSubjects by viewModel.weakSubjects.collectAsStateWithLifecycle()

    var filterQuery by rememberSaveable { mutableStateOf("") }

    val summaries = remember(videos, pdfs, weakSubjects, filterQuery) {
        val customSubjects = (videos.map { it.video.subject } + pdfs.map { it.subject })
            .filter { it.isNotBlank() && it !in Constants.neetPgSubjects }
            .distinct()
            .sorted()
        val allNames = (customSubjects + Constants.neetPgSubjects).distinct()

        allNames
            .filter { filterQuery.isBlank() || it.contains(filterQuery.trim(), ignoreCase = true) }
            .map { subject ->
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
            .sortedWith(
                compareByDescending<SubjectSummary> { it.isWeak }
                    .thenByDescending { it.totalCount > 0 }
                    .thenByDescending { it.totalCount }
            )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Subjects") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("subjects_back_button")) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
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
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "subjects_filter") {
                OutlinedTextField(
                    value = filterQuery,
                    onValueChange = { filterQuery = it },
                    placeholder = { Text("Filter subjects") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = if (filterQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { filterQuery = "" }) {
                                Icon(Icons.Outlined.Close, contentDescription = "Clear filter")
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
                        .padding(bottom = 4.dp)
                        .testTag("subjects_filter_input")
                )
            }

            items(summaries, key = { it.name }) { summary ->
                SubjectProgressRow(
                    summary = summary,
                    onClick = { onSubjectClick(summary.name) },
                    onToggleWeak = { viewModel.toggleWeakSubject(summary.name) }
                )
            }
        }
    }
}
