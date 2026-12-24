package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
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

class AudioPlayerManager(
    context: Context,
    private val scope: CoroutineScope
) {
    private val audioManager = context.applicationContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private var focusRequest: AudioFocusRequest? = null
    private var mediaPlayer: MediaPlayer? = null
    private var progressJob: Job? = null
    private var preferredSpeed: Float = 1.0f

    private val audioAttributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private val focusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                pauseActiveIfPlaying()
            }
        }
    }

    private val _playbackState = MutableStateFlow(PlaybackUiState())
    val playbackState: StateFlow<PlaybackUiState> = _playbackState.asStateFlow()

    private fun pauseActiveIfPlaying() {
        val current = _playbackState.value
        val player = mediaPlayer ?: return
        if (current.isPlaying) {
            try {
                player.pause()
            } catch (_: Exception) {
            }
            progressJob?.cancel()
            progressJob = null
            abandonAudioFocus()
            _playbackState.value = current.copy(isPlaying = false)
        }
    }

    fun togglePlay(noteId: Long, filePath: String) {
        val current = _playbackState.value
        if (current.activeNoteId == noteId && mediaPlayer != null) {
            if (current.isPlaying) {
                pauseActiveIfPlaying()
            } else {
                requestAudioFocus()
                applySpeedToPlayer(mediaPlayer, preferredSpeed)
                try {
                    mediaPlayer?.start()
                    _playbackState.value = current.copy(isPlaying = true, playbackSpeed = preferredSpeed)
                    startProgressUpdates()
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to resume audio playback", e)
                    stop()
                }
            }
            return
        }

        stop()
        val file = File(filePath)
        if (!file.exists()) {
            Log.w(TAG, "Audio file missing: $filePath")
            return
        }

        var player: MediaPlayer? = null
        try {
            requestAudioFocus()
            player = MediaPlayer().apply {
                setAudioAttributes(audioAttributes)
                setDataSource(filePath)
                prepare()
                setOnCompletionListener { stop() }
                setOnErrorListener { _, what, extra ->
                    Log.w(TAG, "MediaPlayer error what=$what extra=$extra")
                    stop()
                    true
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
            try {
                player?.release()
            } catch (_: Exception) {
            }
            stop()
        }
    }

    fun seekTo(noteId: Long, fraction: Float) {
        val current = _playbackState.value
        val player = mediaPlayer ?: return
        if (current.activeNoteId != noteId) return
        val targetMs = (current.durationMs * fraction.coerceIn(0f, 1f)).toInt()
        try {
            player.seekTo(targetMs)
            _playbackState.value = current.copy(positionMs = targetMs.toLong())
        } catch (e: Exception) {
            Log.w(TAG, "Audio seek failed", e)
        }
    }

    fun seekToPositionAndPlay(noteId: Long, filePath: String, targetMs: Long) {
        val current = _playbackState.value
        if (current.activeNoteId == noteId && mediaPlayer != null) {
            val clamped = targetMs.coerceIn(0L, current.durationMs.coerceAtLeast(1L)).toInt()
            try {
                requestAudioFocus()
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
            } catch (e: Exception) {
                Log.w(TAG, "Audio seek-and-resume failed", e)
            }
            return
        }

        stop()
        val file = File(filePath)
        if (!file.exists()) {
            Log.w(TAG, "Audio file missing: $filePath")
            return
        }

        var player: MediaPlayer? = null
        try {
            requestAudioFocus()
            player = MediaPlayer().apply {
                setAudioAttributes(audioAttributes)
                setDataSource(filePath)
                prepare()
                setOnCompletionListener { stop() }
                setOnErrorListener { _, what, extra ->
                    Log.w(TAG, "MediaPlayer error what=$what extra=$extra")
                    stop()
                    true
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
            try {
                player?.release()
            } catch (_: Exception) {
            }
            stop()
        }
    }

    fun cycleSpeed(): Float {
        val candidateSpeed = when {
            preferredSpeed < 1.25f -> 1.5f
            preferredSpeed < 1.75f -> 2.0f
            else -> 1.0f
        }
        val player = mediaPlayer
        if (player != null) {
            val wasPlaying = _playbackState.value.isPlaying
            val applied = applySpeedToPlayer(player, candidateSpeed)
            if (!wasPlaying) {
                // On some Android versions setting playbackParams starts playback; keep paused if user paused
                try {
                    if (player.isPlaying) player.pause()
                } catch (_: Exception) {
                }
            }
            if (!applied) {
                return preferredSpeed
            }
        }
        preferredSpeed = candidateSpeed
        _playbackState.value = _playbackState.value.copy(playbackSpeed = preferredSpeed)
        return preferredSpeed
    }

    private fun applySpeedToPlayer(player: MediaPlayer?, speed: Float): Boolean {
        if (player == null) return false
        return try {
            val params = player.playbackParams
            params.speed = speed
            player.playbackParams = params
            true
        } catch (e: Exception) {
            Log.w(TAG, "Playback speed $speed not supported on device", e)
            false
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
        abandonAudioFocus()
        _playbackState.value = PlaybackUiState(playbackSpeed = preferredSpeed)
    }

    private fun requestAudioFocus() {
        val manager = audioManager ?: return
        abandonAudioFocus()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(audioAttributes)
                .setOnAudioFocusChangeListener(focusListener)
                .build()
            focusRequest = req
            manager.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            manager.requestAudioFocus(
                focusListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK
            )
        }
    }

    private fun abandonAudioFocus() {
        val manager = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { manager.abandonAudioFocusRequest(it) }
            focusRequest = null
        } else {
            @Suppress("DEPRECATION")
            manager.abandonAudioFocus(focusListener)
        }
    }

    private fun startProgressUpdates() {
        progressJob?.cancel()
        progressJob = scope.launch(Dispatchers.Main.immediate) {
            while (isActive) {
                try {
                    val player = mediaPlayer
                    if (player != null && player.isPlaying) {
                        _playbackState.value = _playbackState.value.copy(
                            positionMs = player.currentPosition.toLong(),
                            durationMs = player.duration.toLong().coerceAtLeast(1L),
                            playbackSpeed = preferredSpeed
                        )
                    } else if (player == null) {
                        break
                    }
                } catch (_: Exception) {
                    break
                }
                delay(120L)
            }
        }
    }

    companion object {
        private const val TAG = "AudioPlayerManager"
    }
}
