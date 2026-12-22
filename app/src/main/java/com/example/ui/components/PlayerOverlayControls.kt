package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.PictureInPictureAlt
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.Splitscreen
import androidx.compose.material.icons.automirrored.outlined.StickyNote2
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.VideoNoteEntity
import com.example.data.VideoShotEntity
import com.example.ui.theme.CinemaBorder
import com.example.ui.theme.CinemaScrim
import com.example.ui.theme.CinemaSurface
import com.example.ui.theme.CinemaTextPrimary
import com.example.ui.theme.CinemaTextSecondary
import com.example.ui.theme.CinemaTrackInactive
import com.example.ui.theme.MonoTabularSmall
import com.example.ui.theme.ThemeConfig
import com.example.util.TimeFormatters
import java.io.File
import kotlin.math.roundToInt

private sealed interface SelectedMarker {
    val timestampMs: Long
    data class Shot(val entity: VideoShotEntity) : SelectedMarker {
        override val timestampMs: Long get() = entity.timestamp
    }
    data class Note(val entity: VideoNoteEntity) : SelectedMarker {
        override val timestampMs: Long get() = entity.timestamp
    }
}

private val SpeedPresets = listOf(0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f, 2.5f)

@Composable
fun PlayerOverlayControls(
    visible: Boolean,
    isLocked: Boolean,
    title: String,
    subject: String,
    isPlaying: Boolean,
    currentPosition: Long,
    duration: Long,
    playbackSpeed: Float,
    isSplitPdfActive: Boolean,
    isCapturingShot: Boolean,
    supportsPip: Boolean,
    shots: List<VideoShotEntity>,
    notes: List<VideoNoteEntity>,
    onBack: () -> Unit,
    onToggleLock: () -> Unit,
    onEnterPip: () -> Unit,
    onToggleSplitPdf: () -> Unit,
    onOpenAiTutor: () -> Unit,
    onPlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSeekBy: (Long) -> Unit,
    onSpeedChange: (Float) -> Unit,
    onCaptureShot: () -> Unit,
    onOpenShotsGallery: () -> Unit,
    onOpenNotes: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showSpeedPanel by remember { mutableStateOf(false) }
    var selectedMarker by remember { mutableStateOf<SelectedMarker?>(null) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPosition by remember { mutableFloatStateOf(0f) }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(),
        exit = fadeOut(),
        modifier = modifier.fillMaxSize()
    ) {
        if (isLocked) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(16.dp)
            ) {
                Surface(
                    onClick = onToggleLock,
                    shape = RoundedCornerShape(12.dp),
                    color = CinemaSurface,
                    border = BorderStroke(1.dp, CinemaBorder),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .testTag("player_unlock_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.LockOpen,
                            contentDescription = "Unlock screen",
                            tint = CinemaTextPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Unlock",
                            style = MaterialTheme.typography.labelLarge,
                            color = CinemaTextPrimary
                        )
                    }
                }
            }
            return@AnimatedVisibility
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to CinemaScrim,
                        0.28f to Color.Transparent,
                        0.68f to Color.Transparent,
                        1f to CinemaScrim
                    )
                )
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("player_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back",
                        tint = CinemaTextPrimary
                    )
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 4.dp)
                ) {
                    Text(
                        text = title.ifBlank { "Lecture" },
                        style = MaterialTheme.typography.titleSmall,
                        color = CinemaTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (subject.isNotBlank()) {
                        Text(
                            text = subject,
                            style = MaterialTheme.typography.labelSmall,
                            color = CinemaTextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                IconButton(
                    onClick = onToggleLock,
                    modifier = Modifier.testTag("player_lock_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = "Lock screen",
                        tint = CinemaTextPrimary
                    )
                }

                if (supportsPip) {
                    IconButton(
                        onClick = onEnterPip,
                        modifier = Modifier.testTag("player_pip_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PictureInPictureAlt,
                            contentDescription = "Picture in picture",
                            tint = CinemaTextPrimary
                        )
                    }
                }

                IconButton(
                    onClick = onToggleSplitPdf,
                    modifier = Modifier.testTag("player_split_pdf_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Splitscreen,
                        contentDescription = if (isSplitPdfActive) "Close split PDF" else "Open split PDF",
                        tint = if (isSplitPdfActive) MaterialTheme.colorScheme.primary else CinemaTextPrimary
                    )
                }

                IconButton(
                    onClick = onOpenAiTutor,
                    modifier = Modifier.testTag("player_ai_tutor_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = "Ask AI Tutor",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Center transport
            Row(
                modifier = Modifier.align(Alignment.Center),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(28.dp)
            ) {
                IconButton(
                    onClick = { onSeekBy(-10_000L) },
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(CinemaScrim)
                        .testTag("player_rewind_10")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Replay10,
                        contentDescription = "Rewind 10 seconds",
                        tint = CinemaTextPrimary,
                        modifier = Modifier.size(28.dp)
                    )
                }

                Surface(
                    onClick = onPlayPause,
                    shape = CircleShape,
                    color = CinemaSurface,
                    border = BorderStroke(1.dp, CinemaBorder),
                    modifier = Modifier
                        .size(62.dp)
                        .testTag("player_play_pause")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            tint = CinemaTextPrimary,
                            modifier = Modifier.size(34.dp)
                        )
                    }
                }

                IconButton(
                    onClick = { onSeekBy(10_000L) },
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(CinemaScrim)
                        .testTag("player_forward_10")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Forward10,
                        contentDescription = "Forward 10 seconds",
                        tint = CinemaTextPrimary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }

            // Bottom timeline + dedicated marker ribbon + Study Action Rail
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                // Floating Marker Preview Card
                selectedMarker?.let { marker ->
                    MarkerPreviewCard(
                        marker = marker,
                        onJump = {
                            onSeekTo(marker.timestampMs)
                            selectedMarker = null
                        },
                        onDismiss = { selectedMarker = null },
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }

                // Speed presets panel
                if (showSpeedPanel) {
                    SpeedSelectorPanel(
                        currentSpeed = playbackSpeed,
                        onSelectSpeed = onSpeedChange,
                        onClose = { showSpeedPanel = false },
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }

                // Dedicated tappable marker ribbon ABOVE the slider (never blocked by Slider touch target!)
                if (duration > 0L && (shots.isNotEmpty() || notes.isNotEmpty())) {
                    TimelineMarkerRibbon(
                        durationMs = duration,
                        shots = shots,
                        notes = notes,
                        onMarkerClick = { marker ->
                            selectedMarker = if (selectedMarker == marker) null else marker
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp)
                    )
                }

                // Scrubber + tabular timestamps
                val effectivePos = if (isScrubbing) scrubPosition.toLong() else currentPosition
                val safeDuration = duration.coerceAtLeast(1L)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = formatDuration(effectivePos),
                        style = MonoTabularSmall,
                        color = CinemaTextPrimary
                    )
                    Slider(
                        value = effectivePos.coerceIn(0L, safeDuration).toFloat(),
                        onValueChange = { value ->
                            isScrubbing = true
                            scrubPosition = value
                        },
                        onValueChangeFinished = {
                            isScrubbing = false
                            onSeekTo(scrubPosition.toLong())
                        },
                        valueRange = 0f..safeDuration.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = CinemaTrackInactive
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp)
                            .testTag("player_seek_slider")
                    )
                    Text(
                        text = formatDuration(duration),
                        style = MonoTabularSmall,
                        color = CinemaTextSecondary
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                // Visible Study Action Rail (no buried menu items or hidden long-presses)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val speedText = TimeFormatters.formatPlaybackSpeed(playbackSpeed)
                    StudyActionPill(
                        icon = Icons.Outlined.Speed,
                        label = speedText,
                        active = showSpeedPanel || playbackSpeed != 1.0f,
                        onClick = { showSpeedPanel = !showSpeedPanel },
                        tag = "player_speed_pill"
                    )
                    StudyActionPill(
                        icon = Icons.Outlined.PhotoCamera,
                        label = if (isCapturingShot) "Saving..." else "Shot",
                        active = false,
                        enabled = !isCapturingShot,
                        onClick = onCaptureShot,
                        tag = "player_capture_shot_pill"
                    )
                    StudyActionPill(
                        icon = Icons.Outlined.PhotoLibrary,
                        label = if (shots.isEmpty()) "Shots" else "Shots (${shots.size})",
                        active = shots.isNotEmpty(),
                        onClick = onOpenShotsGallery,
                        tag = "player_open_shots_pill"
                    )
                    StudyActionPill(
                        icon = Icons.AutoMirrored.Outlined.StickyNote2,
                        label = if (notes.isEmpty()) "Notes" else "Notes (${notes.size})",
                        active = notes.isNotEmpty(),
                        onClick = onOpenNotes,
                        tag = "player_open_notes_pill"
                    )
                }
            }
        }
    }
}

@Composable
private fun TimelineMarkerRibbon(
    durationMs: Long,
    shots: List<VideoShotEntity>,
    notes: List<VideoNoteEntity>,
    onMarkerClick: (SelectedMarker) -> Unit,
    modifier: Modifier = Modifier
) {
    val shotColor = MaterialTheme.colorScheme.primary
    val noteColor = ThemeConfig.accentAmber
    val density = LocalDensity.current
    val hitSize = 36.dp
    val hitSizePx = with(density) { hitSize.toPx() }

    BoxWithConstraints(
        modifier = modifier.height(hitSize),
        contentAlignment = Alignment.CenterStart
    ) {
        val widthPx = constraints.maxWidth.toFloat().coerceAtLeast(hitSizePx)
        val usableWidth = (widthPx - hitSizePx).coerceAtLeast(0f)
        val markers: List<SelectedMarker> = remember(shots, notes) {
            shots.map { SelectedMarker.Shot(it) } + notes.map { SelectedMarker.Note(it) }
        }

        markers.forEach { marker ->
            val fraction = (marker.timestampMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
            val xPx = (fraction * usableWidth).roundToInt()
            val dotColor = when (marker) {
                is SelectedMarker.Shot -> shotColor
                is SelectedMarker.Note -> noteColor
            }

            Box(
                modifier = Modifier
                    .offset { IntOffset(xPx, 0) }
                    .size(hitSize)
                    .clip(CircleShape)
                    .clickable { onMarkerClick(marker) },
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(dotColor)
                )
            }
        }
    }
}

@Composable
private fun MarkerPreviewCard(
    marker: SelectedMarker,
    onJump: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = CinemaSurface,
        border = BorderStroke(1.dp, CinemaBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when (marker) {
                is SelectedMarker.Shot -> {
                    AsyncImage(
                        model = File(marker.entity.imagePath),
                        contentDescription = "Captured frame preview",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(width = 72.dp, height = 42.dp)
                            .clip(RoundedCornerShape(6.dp))
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Shot · ${formatDuration(marker.timestampMs)}",
                            style = MonoTabularSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Captured video frame",
                            style = MaterialTheme.typography.bodySmall,
                            color = CinemaTextSecondary,
                            maxLines = 1
                        )
                    }
                }
                is SelectedMarker.Note -> {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${if (marker.entity.isAiGenerated) "AI Note" else "Note"} · ${formatDuration(marker.timestampMs)}",
                            style = MonoTabularSmall,
                            color = ThemeConfig.accentAmber
                        )
                        Text(
                            text = marker.entity.noteText,
                            style = MaterialTheme.typography.bodySmall,
                            color = CinemaTextPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            TextButton(onClick = onJump) {
                Text("Jump", color = MaterialTheme.colorScheme.primary)
            }
            IconButton(onClick = onDismiss) {
                Icon(
                    imageVector = Icons.Outlined.Close,
                    contentDescription = "Dismiss preview",
                    tint = CinemaTextSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun SpeedSelectorPanel(
    currentSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = CinemaSurface,
        border = BorderStroke(1.dp, CinemaBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Playback speed · ${TimeFormatters.formatPlaybackSpeed(currentSpeed)}",
                    style = MonoTabularSmall,
                    color = CinemaTextPrimary
                )
                IconButton(
                    onClick = onClose,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Close speed selector",
                        tint = CinemaTextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SpeedPresets.forEach { preset ->
                    val selected = kotlin.math.abs(currentSpeed - preset) < 0.03f
                    Surface(
                        onClick = { onSelectSpeed(preset) },
                        shape = RoundedCornerShape(8.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            Color.Transparent
                        },
                        border = BorderStroke(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else CinemaBorder
                        )
                    ) {
                        Text(
                            text = TimeFormatters.formatPlaybackSpeed(preset),
                            style = MonoTabularSmall,
                            color = if (selected) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                CinemaTextPrimary
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
            Slider(
                value = currentSpeed.coerceIn(0.5f, 3.0f),
                onValueChange = { raw ->
                    val stepped = (raw * 20f).roundToInt() / 20f
                    onSelectSpeed(stepped)
                },
                valueRange = 0.5f..3.0f,
                colors = SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = CinemaTrackInactive
                )
            )
        }
    }
}

@Composable
private fun StudyActionPill(
    icon: ImageVector,
    label: String,
    active: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(10.dp),
        color = if (active) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.18f)
        } else {
            CinemaSurface
        },
        border = BorderStroke(
            1.dp,
            if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f) else CinemaBorder
        ),
        modifier = Modifier
            .height(40.dp)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (active) MaterialTheme.colorScheme.primary else CinemaTextPrimary,
                modifier = Modifier.size(16.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = CinemaTextPrimary
            )
        }
    }
}
