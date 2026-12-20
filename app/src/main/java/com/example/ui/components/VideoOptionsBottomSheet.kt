package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DriveFileRenameOutline
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.PdfEntity
import com.example.data.VideoEntity

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoOptionsBottomSheet(
    video: VideoEntity,
    onDismiss: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleCompleted: () -> Unit,
    onRename: (String) -> Unit,
    onChangeSubjectClick: () -> Unit,
    onViewShots: () -> Unit,
    onDelete: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var isRenaming by remember(video.id) { mutableStateOf(false) }
    var draftTitle by remember(video.id) { mutableStateOf(video.title) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 12.dp)
        ) {
            if (isRenaming) {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                    Text(
                        text = "Rename lecture",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = draftTitle,
                        onValueChange = { draftTitle = it },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("rename_video_input")
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { isRenaming = false }) {
                            Text("Cancel")
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                val cleaned = draftTitle.trim()
                                if (cleaned.isNotEmpty()) {
                                    onRename(cleaned)
                                    onDismiss()
                                }
                            },
                            enabled = draftTitle.trim().isNotEmpty(),
                            modifier = Modifier.testTag("confirm_rename_video")
                        ) {
                            Text("Save")
                        }
                    }
                }
            } else {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                    Text(
                        text = video.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = video.subject,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                SheetActionRow(
                    icon = Icons.Outlined.PushPin,
                    label = if (video.isPinned) "Unpin from top" else "Pin to top",
                    onClick = {
                        onTogglePin()
                        onDismiss()
                    },
                    tag = "option_pin_video"
                )
                SheetActionRow(
                    icon = Icons.Outlined.CheckCircle,
                    label = if (video.isCompleted) "Mark unfinished" else "Mark completed",
                    onClick = {
                        onToggleCompleted()
                        onDismiss()
                    },
                    tag = "option_complete_video"
                )
                SheetActionRow(
                    icon = Icons.Outlined.PhotoLibrary,
                    label = "View saved shots",
                    onClick = {
                        onDismiss()
                        onViewShots()
                    },
                    tag = "option_view_shots"
                )
                SheetActionRow(
                    icon = Icons.Outlined.DriveFileRenameOutline,
                    label = "Rename",
                    onClick = { isRenaming = true },
                    tag = "option_rename_video"
                )
                SheetActionRow(
                    icon = Icons.Outlined.Folder,
                    label = "Move to subject",
                    onClick = {
                        onDismiss()
                        onChangeSubjectClick()
                    },
                    tag = "option_change_subject"
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SheetActionRow(
                    icon = Icons.Outlined.DeleteOutline,
                    label = "Remove from library",
                    tint = MaterialTheme.colorScheme.error,
                    onClick = {
                        onDismiss()
                        onDelete()
                    },
                    tag = "option_delete_video"
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfOptionsBottomSheet(
    pdf: PdfEntity,
    onDismiss: () -> Unit,
    onTogglePin: () -> Unit,
    onRename: (String) -> Unit,
    onChangeSubjectClick: () -> Unit,
    onDelete: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var isRenaming by remember(pdf.id) { mutableStateOf(false) }
    var draftTitle by remember(pdf.id) { mutableStateOf(pdf.title) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 12.dp)
        ) {
            if (isRenaming) {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                    Text(
                        text = "Rename PDF",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedTextField(
                        value = draftTitle,
                        onValueChange = { draftTitle = it },
                        singleLine = true,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("rename_pdf_input")
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { isRenaming = false }) {
                            Text("Cancel")
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                val cleaned = draftTitle.trim()
                                if (cleaned.isNotEmpty()) {
                                    onRename(cleaned)
                                    onDismiss()
                                }
                            },
                            enabled = draftTitle.trim().isNotEmpty(),
                            modifier = Modifier.testTag("confirm_rename_pdf")
                        ) {
                            Text("Save")
                        }
                    }
                }
            } else {
                Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                    Text(
                        text = pdf.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = pdf.subject,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                SheetActionRow(
                    icon = Icons.Outlined.PushPin,
                    label = if (pdf.isPinned) "Unpin from top" else "Pin to top",
                    onClick = {
                        onTogglePin()
                        onDismiss()
                    },
                    tag = "option_pin_pdf"
                )
                SheetActionRow(
                    icon = Icons.Outlined.DriveFileRenameOutline,
                    label = "Rename",
                    onClick = { isRenaming = true },
                    tag = "option_rename_pdf"
                )
                SheetActionRow(
                    icon = Icons.Outlined.Folder,
                    label = "Move to subject",
                    onClick = {
                        onDismiss()
                        onChangeSubjectClick()
                    },
                    tag = "option_change_pdf_subject"
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                SheetActionRow(
                    icon = Icons.Outlined.DeleteOutline,
                    label = "Remove from library",
                    tint = MaterialTheme.colorScheme.error,
                    onClick = {
                        onDismiss()
                        onDelete()
                    },
                    tag = "option_delete_pdf"
                )
            }
        }
    }
}

@Composable
private fun SheetActionRow(
    icon: ImageVector,
    label: String,
    tint: Color = MaterialTheme.colorScheme.onSurface,
    onClick: () -> Unit,
    tag: String
) {
    ListItem(
        headlineContent = {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = tint
            )
        },
        leadingContent = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint
            )
        },
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag(tag)
    )
}
