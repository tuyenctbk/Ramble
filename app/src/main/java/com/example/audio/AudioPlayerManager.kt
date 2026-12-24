package com.example.audio

import android.media.MediaPlayer
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

data class PlaybackUiState(
    val activeNoteId: Long? = null,
    val isPlaying: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val playbackSpeed: Float = 1.0f
)

class AudioPlayerManager(private val scope: CoroutineScope) {
    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null
    private var preferredSpeed: Float = 1.0f

    private val _playbackState = MutableStateFlow(PlaybackUiState())
    val playbackState: StateFlow<PlaybackUiState> = _playbackState.asStateFlow()

    fun togglePlay(noteId: Long, filePath: String) {
        val current = _playbackState.value
        if (current.activeNoteId == noteId && mediaPlayer != null) {
            if (current.isPlaying) {
                mediaPlayer?.pause()
                _playbackState.value = current.copy(isPlaying = false)
            } else {
                applySpeedToPlayer(mediaPlayer, preferredSpeed)
                mediaPlayer?.start()
                _playbackState.value = current.copy(isPlaying = true, playbackSpeed = preferredSpeed)
                startProgressUpdates()
            }
            return
        }

        stop()
        val file = File(filePath)
        if (!file.exists()) {
            Log.w(TAG, "Audio file missing: $filePath")
            return
        }

        try {
            val player = MediaPlayer().apply {
                setDataSource(filePath)
                prepare()
                setOnCompletionListener {
                    stop()
                }
                applySpeedToPlayer(this, preferredSpeed)
                start()
            }
            mediaPlayer = player
            _playbackState.value = PlaybackUiState(
                activeNoteId = noteId,
                isPlaying = true,
                positionMs = 0L,
                durationMs = player.duration.toLong().coerceAtLeast(1L),
                playbackSpeed = preferredSpeed
            )
            startProgressUpdates()
        } catch (e: Exception) {
            Log.e(TAG, "Audio playback failed", e)
            stop()
        }
    }

    fun seekTo(noteId: Long, fraction: Float) {
        val current = _playbackState.value
        val player = mediaPlayer ?: return
        if (current.activeNoteId != noteId) return
        val targetMs = (current.durationMs * fraction.coerceIn(0f, 1f)).toInt()
        runCatching {
            player.seekTo(targetMs)
            _playbackState.value = current.copy(positionMs = targetMs.toLong())
        }
    }

    fun seekToPositionAndPlay(noteId: Long, filePath: String, targetMs: Long) {
        val current = _playbackState.value
        if (current.activeNoteId == noteId && mediaPlayer != null) {
            val clamped = targetMs.coerceIn(0L, current.durationMs.coerceAtLeast(1L)).toInt()
            runCatching {
                mediaPlayer?.seekTo(clamped)
                applySpeedToPlayer(mediaPlayer, preferredSpeed)
                if (mediaPlayer?.isPlaying == false) {
                    mediaPlayer?.start()
                }
                _playbackState.value = current.copy(
                    isPlaying = true,
                    positionMs = clamped.toLong(),
                    playbackSpeed = preferredSpeed
                )
                startProgressUpdates()
            }
            return
        }

        stop()
        val file = File(filePath)
        if (!file.exists()) {
            Log.w(TAG, "Audio file missing: $filePath")
            return
        }

        try {
            val player = MediaPlayer().apply {
                setDataSource(filePath)
                prepare()
                setOnCompletionListener {
                    stop()
                }
                val dur = duration.toLong().coerceAtLeast(1L)
                val clamped = targetMs.coerceIn(0L, dur).toInt()
                seekTo(clamped)
                applySpeedToPlayer(this, preferredSpeed)
                start()
            }
            mediaPlayer = player
            val dur = player.duration.toLong().coerceAtLeast(1L)
            val clamped = targetMs.coerceIn(0L, dur)
            _playbackState.value = PlaybackUiState(
                activeNoteId = noteId,
                isPlaying = true,
                positionMs = clamped,
                durationMs = dur,
                playbackSpeed = preferredSpeed
            )
            startProgressUpdates()
        } catch (e: Exception) {
            Log.e(TAG, "Audio seek-and-play failed", e)
            stop()
        }
    }

    fun cycleSpeed(): Float {
        preferredSpeed = when {
            preferredSpeed < 1.25f -> 1.5f
            preferredSpeed < 1.75f -> 2.0f
            else -> 1.0f
        }
        val player = mediaPlayer
        if (player != null) {
            val wasPlaying = _playbackState.value.isPlaying
            applySpeedToPlayer(player, preferredSpeed)
            if (!wasPlaying) {
                // On some Android versions setting playbackParams starts playback; keep paused if user paused
                runCatching { if (player.isPlaying) player.pause() }
            }
        }
        _playbackState.value = _playbackState.value.copy(playbackSpeed = preferredSpeed)
        return preferredSpeed
    }

    private fun applySpeedToPlayer(player: MediaPlayer?, speed: Float) {
        if (player == null) return
        runCatching {
            val params = player.playbackParams
            params.speed = speed
            player.playbackParams = params
        }.onFailure { e ->
            Log.w(TAG, "Playback speed $speed not supported on device", e)
        }
    }

    fun stop() {
        progressJob?.cancel()
        progressJob = null
        try {
            mediaPlayer?.stop()
        } catch (_: Exception) {
        }
        try {
            mediaPlayer?.release()
        } catch (_: Exception) {
        }
        mediaPlayer = null
        _playbackState.value = PlaybackUiState(playbackSpeed = preferredSpeed)
    }

    private fun startProgressUpdates() {
        progressJob?.cancel()
        progressJob = scope.launch(Dispatchers.Main.immediate) {
            while (isActive) {
                val player = mediaPlayer
                if (player != null && player.isPlaying) {
                    _playbackState.value = _playbackState.value.copy(
                        positionMs = player.currentPosition.toLong(),
                        durationMs = player.duration.toLong().coerceAtLeast(1L),
                        playbackSpeed = preferredSpeed
                    )
                }
                delay(120L)
            }
        }
    }

    companion object {
        private const val TAG = "AudioPlayerManager"
    }
}
