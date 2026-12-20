package com.example.navigation

import android.util.Base64
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

@Serializable
data object LibraryRoute

@Serializable
data object SubjectsRoute

@Serializable
data class SubjectDetailRoute(val subjectName: String)

@Serializable
data object HistoryRoute

@Serializable
data object BookmarksRoute

@Serializable
data class PdfViewerRoute(val encodedUri: String)

@Serializable
data class PlayerRoute(
    val encodedUri: String,
    val startPosition: Long = -1L
)

@Serializable
data class VideoShotsRoute(val encodedUri: String)

@Serializable
data object SettingsRoute

object NavUriCodec {
    fun encode(uri: String): String =
        Base64.encodeToString(uri.toByteArray(Charsets.UTF_8), Base64.URL_SAFE or Base64.NO_WRAP)

    fun decode(encoded: String): String? = runCatching {
        String(Base64.decode(encoded, Base64.URL_SAFE or Base64.NO_WRAP), Charsets.UTF_8)
    }.getOrNull()?.takeIf { it.isNotBlank() }
}
