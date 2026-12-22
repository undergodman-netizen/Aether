package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.TouchApp
import androidx.compose.material.icons.rounded.AutoFixNormal
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.LineWeight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.model.AnnotationCommand
import com.example.model.AnnotationConfig
import com.example.model.AnnotationTool

private val InkSwatches = listOf(
    Color(0xFFEF4444), // Clinical Red
    Color(0xFF14B8A6), // Teal
    Color(0xFFFACC15), // Classic Yellow Highlighter
    Color(0xFF3B82F6), // Cobalt Blue
    Color(0xFFF8FAFC), // Crisp White (for dark slides / Night mode)
    Color(0xFF0F172A)  // Ink Black
)

@Composable
fun AnnotationToolbar(
    config: AnnotationConfig,
    onConfigChange: (AnnotationConfig) -> Unit,
    onCommand: (AnnotationCommand) -> Unit,
    showFingerDrawToggle: Boolean = false,
    modifier: Modifier = Modifier
) {
    var showWidthSlider by remember { mutableStateOf(false) }
    var showClearConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (showWidthSlider) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                tonalElevation = 2.dp,
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = "${config.strokeWidth.toInt()} px",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.width(44.dp)
                    )
                    Slider(
                        value = config.strokeWidth,
                        onValueChange = { onConfigChange(config.copy(strokeWidth = it)) },
                        valueRange = 2f..28f,
                        modifier = Modifier.width(156.dp)
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            tonalElevation = 4.dp,
            shadowElevation = 6.dp
        ) {
            Row(
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                ToolButton(
                    icon = Icons.Rounded.Edit,
                    contentDescription = "Pen tool",
                    selected = config.tool == AnnotationTool.PEN,
                    onClick = {
                        onConfigChange(
                            config.copy(
                                isEnabled = true,
                                tool = AnnotationTool.PEN,
                                strokeWidth = if (config.tool == AnnotationTool.HIGHLIGHTER) 4f else config.strokeWidth
                            )
                        )
                    },
                    tag = "tool_pen"
                )
                ToolButton(
                    icon = Icons.Rounded.Brush,
                    contentDescription = "Highlighter tool",
                    selected = config.tool == AnnotationTool.HIGHLIGHTER,
                    onClick = {
                        onConfigChange(
                            config.copy(
                                isEnabled = true,
                                tool = AnnotationTool.HIGHLIGHTER,
                                strokeWidth = maxOf(config.strokeWidth, 16f)
                            )
                        )
                    },
                    tag = "tool_highlighter"
                )
                ToolButton(
                    icon = Icons.Rounded.AutoFixNormal,
                    contentDescription = "Stroke eraser",
                    selected = config.tool == AnnotationTool.ERASER,
                    onClick = {
                        onConfigChange(config.copy(isEnabled = true, tool = AnnotationTool.ERASER))
                    },
                    tag = "tool_eraser"
                )

                if (showFingerDrawToggle) {
                    ToolbarDivider()
                    ToolButton(
                        icon = Icons.Outlined.TouchApp,
                        contentDescription = if (config.fingerDrawEnabled) {
                            "Finger draws (tap for stylus-only draw)"
                        } else {
                            "Stylus draws, finger scrolls (tap to draw with finger)"
                        },
                        selected = config.fingerDrawEnabled,
                        onClick = {
                            onConfigChange(config.copy(fingerDrawEnabled = !config.fingerDrawEnabled))
                        },
                        tag = "tool_finger_draw_toggle"
                    )
                }

                ToolbarDivider()

                InkSwatches.forEachIndexed { idx, swatch ->
                    val isSelected = config.color == swatch && config.tool != AnnotationTool.ERASER
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(32.dp)
                            .clip(CircleShape)
                            .clickable {
                                onConfigChange(
                                    config.copy(
                                        isEnabled = true,
                                        color = swatch,
                                        tool = if (config.tool == AnnotationTool.ERASER) AnnotationTool.PEN else config.tool
                                    )
                                )
                            }
                            .testTag("ink_swatch_$idx"),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(if (isSelected) 22.dp else 18.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .border(
                                    width = if (isSelected) 2.5.dp else 1.dp,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outline
                                    },
                                    shape = CircleShape
                                )
                        )
                    }
                }

                ToolbarDivider()

                ToolButton(
                    icon = Icons.Rounded.LineWeight,
                    contentDescription = "Stroke width",
                    selected = showWidthSlider,
                    onClick = { showWidthSlider = !showWidthSlider },
                    tag = "tool_stroke_width"
                )

                IconButton(
                    onClick = { onCommand(AnnotationCommand.Undo) },
                    modifier = Modifier.testTag("tool_undo")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Undo,
                        contentDescription = "Undo stroke",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                IconButton(
                    onClick = { onCommand(AnnotationCommand.Redo) },
                    modifier = Modifier.testTag("tool_redo")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Redo,
                        contentDescription = "Redo stroke",
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }

                IconButton(
                    onClick = { showClearConfirm = true },
                    modifier = Modifier.testTag("tool_clear")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteOutline,
                        contentDescription = "Clear page ink",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Clear ink on this page?") },
            text = { Text("All drawings on the current page will be removed.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        onCommand(AnnotationCommand.Clear)
                    }
                ) {
                    Text("Clear", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun ToolButton(
    icon: ImageVector,
    contentDescription: String,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    val containerColor = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        Color.Transparent
    }
    val tint = if (selected) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    IconButton(
        onClick = onClick,
        modifier = Modifier
            .clip(CircleShape)
            .background(containerColor)
            .testTag(tag)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun ToolbarDivider() {
    Spacer(modifier = Modifier.width(4.dp))
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(22.dp)
            .background(MaterialTheme.colorScheme.outlineVariant)
    )
    Spacer(modifier = Modifier.width(4.dp))
}
