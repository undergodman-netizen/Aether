package com.example.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class StrokeData(
    val colorValue: ULong,
    val width: Float,
    val isEraser: Boolean = false,
    val isHighlighter: Boolean = false,
    val points: List<PointData>
)

@Serializable
data class PointData(
    val x: Float,
    val y: Float
)

val StrokeJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}
