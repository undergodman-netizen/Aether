package com.example.media

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class PlayerManager(context: Context) {

    val exoPlayer: ExoPlayer = ExoPlayer.Builder(context.applicationContext).build()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _playbackState = MutableStateFlow(Player.STATE_IDLE)
    val playbackState: StateFlow<Int> = _playbackState.asStateFlow()

    private val _duration = MutableStateFlow(0L)
    val duration: StateFlow<Long> = _duration.asStateFlow()

    private val _currentPosition = MutableStateFlow(0L)
    val currentPosition: StateFlow<Long> = _currentPosition.asStateFlow()

    private val _bufferedPosition = MutableStateFlow(0L)
    val bufferedPosition: StateFlow<Long> = _bufferedPosition.asStateFlow()

    private val _playbackError = MutableStateFlow<String?>(null)
    val playbackError: StateFlow<String?> = _playbackError.asStateFlow()

    private var lastPreparedUri: String? = null
    private var lastStartPosition: Long = 0L

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _isPlaying.value = isPlaying
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            _playbackState.value = playbackState
            if (playbackState == Player.STATE_READY) {
                _playbackError.value = null
                val dur = exoPlayer.duration
                if (dur != C.TIME_UNSET && dur > 0L) {
                    _duration.value = dur
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            _isPlaying.value = false
            _playbackError.value = when (error.errorCode) {
                PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
                PlaybackException.ERROR_CODE_IO_NO_PERMISSION,
                PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ->
                    "This video file could not be read. It may have been moved or permission expired."
                PlaybackException.ERROR_CODE_DECODING_FAILED,
                PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ->
                    "Unable to decode this video format on this device."
                else ->
                    error.localizedMessage ?: "Playback failed. Tap Retry or relink the video file."
            }
        }
    }

    init {
        exoPlayer.addListener(listener)
    }

    fun prepareMedia(uriString: String, startPositionMs: Long = 0L, speed: Float = 1f) {
        _playbackError.value = null
        lastPreparedUri = uriString
        lastStartPosition = startPositionMs.coerceAtLeast(0L)

        runCatching {
            val mediaItem = MediaItem.fromUri(Uri.parse(uriString))
            exoPlayer.setMediaItem(mediaItem, lastStartPosition)
            exoPlayer.playbackParameters = PlaybackParameters(speed.coerceIn(0.25f, 3.0f))
            exoPlayer.prepare()
            exoPlayer.playWhenReady = true
        }.onFailure { err ->
            _playbackError.value = err.localizedMessage ?: "Could not open this video file."
        }
    }

    fun retry() {
        val uri = lastPreparedUri ?: return
        val resumePos = exoPlayer.currentPosition.takeIf { it > 0L } ?: lastStartPosition
        val speed = exoPlayer.playbackParameters.speed
        prepareMedia(uri, resumePos, speed)
    }

    fun clearError() {
        _playbackError.value = null
    }

    fun play() {
        exoPlayer.play()
    }

    fun pause() {
        exoPlayer.pause()
    }

    fun togglePlayPause() {
        if (exoPlayer.isPlaying) {
            exoPlayer.pause()
        } else {
            if (exoPlayer.playbackState == Player.STATE_ENDED) {
                exoPlayer.seekTo(0L)
            }
            exoPlayer.play()
        }
    }

    fun seekTo(positionMs: Long) {
        val dur = exoPlayer.duration
        val target = if (dur != C.TIME_UNSET && dur > 0L) {
            positionMs.coerceIn(0L, dur)
        } else {
            positionMs.coerceAtLeast(0L)
        }
        exoPlayer.seekTo(target)
        _currentPosition.value = target
    }

    fun seekBy(deltaMs: Long) {
        seekTo(exoPlayer.currentPosition + deltaMs)
    }

    fun setPlaybackSpeed(speed: Float) {
        exoPlayer.playbackParameters = PlaybackParameters(speed.coerceIn(0.25f, 3.0f))
    }

    fun pollPosition() {
        val pos = exoPlayer.currentPosition.coerceAtLeast(0L)
        _currentPosition.value = pos
        _bufferedPosition.value = exoPlayer.bufferedPosition.coerceAtLeast(0L)
        val dur = exoPlayer.duration
        if (dur != C.TIME_UNSET && dur > 0L) {
            _duration.value = dur
        }
    }

    fun currentPositionSnapshot(): Long = exoPlayer.currentPosition.coerceAtLeast(0L)

    fun durationSnapshot(): Long {
        val dur = exoPlayer.duration
        return if (dur != C.TIME_UNSET && dur > 0L) dur else _duration.value
    }

    fun release() {
        exoPlayer.removeListener(listener)
        exoPlayer.release()
    }
}
