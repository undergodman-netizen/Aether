package com.example.model

import androidx.compose.ui.graphics.Color

enum class AnnotationTool {
    PEN,
    HIGHLIGHTER,
    ERASER
}

enum class PdfReadingFilter(val label: String) {
    ORIGINAL("Original"),
    SEPIA("Sepia"),
    NIGHT("Night")
}

data class AnnotationConfig(
    val isEnabled: Boolean = false,
    val fingerDrawEnabled: Boolean = false,
    val tool: AnnotationTool = AnnotationTool.PEN,
    val color: Color = Color(0xFFEF4444),
    val strokeWidth: Float = 4f
)

sealed interface AnnotationCommand {
    data object Undo : AnnotationCommand
    data object Redo : AnnotationCommand
    data object Clear : AnnotationCommand
}
