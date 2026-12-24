package com.example.audio

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.RambleRepository
import com.example.data.local.QuotaPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import kotlin.math.ln

class RecordingForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tickerJob: Job? = null

    private var mediaRecorder: MediaRecorder? = null
    private var currentFile: File? = null
    private var accumulatedMs: Long = 0L
    private var segmentStartMs: Long = 0L
    private var isPaused: Boolean = false
    private val bookmarksMs = mutableListOf<Long>()

    private var audioManager: AudioManager? = null
    private var focusRequest: AudioFocusRequest? = null

    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                if (mediaRecorder != null && !isPaused) {
                    Log.i(TAG, "Audio focus lost; pausing recording cleanly")
                    pauseRecording()
                }
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> startRecording()
            ACTION_PAUSE -> pauseRecording()
            ACTION_RESUME -> resumeRecording()
            ACTION_BOOKMARK -> dropBookmark()
            ACTION_STOP -> stopAndSaveRecording()
            ACTION_CANCEL -> cancelAndDiscardRecording()
        }
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        Log.w(TAG, "Foreground service timeout reached for type=$fgsType; saving recording cleanly")
        stopAndSaveRecording()
    }

    private fun promoteToForeground() {
        val notification = buildNotification(isPaused = false, elapsedMs = 0L)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startRecording() {
        if (mediaRecorder != null) return

        // Promote immediately so Android 12+ never crashes with ForegroundServiceDidNotStartInTimeException
        try {
            promoteToForeground()
        } catch (e: Exception) {
            Log.e(TAG, "Could not start foreground service", e)
            RecordingController.updateState {
                RecordingUiState(
                    phase = RecordingPhase.IDLE,
                    errorMessage = "Could not start background recording. Grant Microphone permission and try again."
                )
            }
            stopSelf()
            return
        }

        val hasMicPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasMicPermission) {
            RecordingController.updateState {
                RecordingUiState(
                    phase = RecordingPhase.IDLE,
                    errorMessage = "Microphone permission is required to record voice notes."
                )
            }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }

        val recordingsDir = File(filesDir, "recordings").apply { mkdirs() }
        val outFile = File(recordingsDir, "ramble_${System.currentTimeMillis()}.m4a")
        currentFile = outFile
        accumulatedMs = 0L
        isPaused = false
        bookmarksMs.clear()

        try {
            requestAudioFocus()
            val recorder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(this)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }

            recorder.apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setAudioChannels(1)
                setAudioSamplingRate(24_000)
                setAudioEncodingBitRate(32_000)
                setOutputFile(outFile.absolutePath)
                prepare()
                start()
            }

            mediaRecorder = recorder
            segmentStartMs = System.currentTimeMillis()

            RecordingController.updateState {
                RecordingUiState(
                    phase = RecordingPhase.RECORDING,
                    elapsedMs = 0L,
                    amplitudes = List(32) { 0.1f },
                    bookmarksMs = emptyList(),
                    errorMessage = null
                )
            }

            startTicker()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to start MediaRecorder", e)
            cleanupRecorder()
            abandonAudioFocus()
            currentFile = null
            outFile.delete()
            RecordingController.updateState {
                RecordingUiState(
                    phase = RecordingPhase.IDLE,
                    errorMessage = "Microphone unavailable on this device. Try typing or pasting a ramble instead."
                )
            }
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun pauseRecording() {
        val recorder = mediaRecorder ?: return
        if (isPaused) return
        try {
            recorder.pause()
            accumulatedMs += (System.currentTimeMillis() - segmentStartMs).coerceAtLeast(0L)
            isPaused = true
            RecordingController.updateState {
                it.copy(phase = RecordingPhase.PAUSED, elapsedMs = accumulatedMs)
            }
            updateNotification(isPaused = true, elapsedMs = accumulatedMs)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to pause MediaRecorder", e)
        }
    }

    private fun resumeRecording() {
        val recorder = mediaRecorder ?: return
        if (!isPaused) return
        try {
            abandonAudioFocus()
            requestAudioFocus()
            recorder.resume()
            segmentStartMs = System.currentTimeMillis()
            isPaused = false
            RecordingController.updateState {
                it.copy(phase = RecordingPhase.RECORDING)
            }
            updateNotification(isPaused = false, elapsedMs = accumulatedMs)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to resume MediaRecorder", e)
        }
    }

    private fun dropBookmark() {
        if (mediaRecorder == null) return
        val currentElapsed = if (isPaused) {
            accumulatedMs
        } else {
            accumulatedMs + (System.currentTimeMillis() - segmentStartMs).coerceAtLeast(0L)
        }
        val lastBookmark = bookmarksMs.lastOrNull()
        if (lastBookmark == null || currentElapsed - lastBookmark >= 1_500L) {
            bookmarksMs.add(currentElapsed)
            val snapshot = bookmarksMs.toList()
            RecordingController.updateState { it.copy(bookmarksMs = snapshot) }
            updateNotification(isPaused = isPaused, elapsedMs = currentElapsed)
        }
    }

    private fun stopAndSaveRecording() {
        val file = currentFile
        currentFile = null
        val totalMs = if (isPaused) {
            accumulatedMs
        } else {
            accumulatedMs + (System.currentTimeMillis() - segmentStartMs).coerceAtLeast(0L)
        }
        val capturedBookmarks = bookmarksMs.toList()
        bookmarksMs.clear()
        tickerJob?.cancel()
        cleanupRecorder()
        abandonAudioFocus()

        RecordingController.updateState { RecordingUiState(phase = RecordingPhase.IDLE) }

        if (file != null && file.exists() && file.length() > 0L) {
            val completed = CompletedRecording(
                filePath = file.absolutePath,
                durationMs = totalMs.coerceAtLeast(500L),
                sizeBytes = file.length(),
                bookmarksMs = capturedBookmarks
            )
            if (RecordingController.hasActiveCollector()) {
                RecordingController.emitCompleted(completed)
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return
            }
            // No active UI collector (pocket / notification stop after process recreation): persist directly.
            val appCtx = applicationContext
            serviceScope.launch(Dispatchers.IO) {
                try {
                    val prefs = QuotaPreferences(appCtx)
                    val quota = prefs.currentState()
                    RambleRepository(appCtx).captureAndPolishAudio(
                        audioFilePath = completed.filePath,
                        durationMs = completed.durationMs,
                        sizeBytes = completed.sizeBytes,
                        mode = quota.selectedMode,
                        customMode = quota.activeCustomMode,
                        bookmarksMs = completed.bookmarksMs
                    )
                } catch (e: Exception) {
                    Log.e(TAG, "Failed to persist background recording; queueing for UI pickup", e)
                    RecordingController.emitCompleted(completed)
                } finally {
                    launch(Dispatchers.Main.immediate) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                }
            }
            return
        } else {
            file?.delete()
        }

        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun cancelAndDiscardRecording() {
        tickerJob?.cancel()
        cleanupRecorder()
        abandonAudioFocus()
        val file = currentFile
        currentFile = null
        file?.delete()
        bookmarksMs.clear()
        RecordingController.updateState { RecordingUiState(phase = RecordingPhase.IDLE) }
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startTicker() {
        tickerJob?.cancel()
        var lastNotifSec = -1L
        tickerJob = serviceScope.launch {
            while (isActive) {
                delay(80L)
                if (!isPaused && mediaRecorder != null) {
                    val elapsed = accumulatedMs + (System.currentTimeMillis() - segmentStartMs).coerceAtLeast(0L)
                    val amp = readNormalizedAmplitude()
                    RecordingController.updateState { current ->
                        val nextAmps = (current.amplitudes.drop(1) + amp)
                        current.copy(
                            phase = RecordingPhase.RECORDING,
                            elapsedMs = elapsed,
                            amplitudes = nextAmps
                        )
                    }
                    val sec = elapsed / 1000L
                    if (sec != lastNotifSec) {
                        lastNotifSec = sec
                        updateNotification(isPaused = false, elapsedMs = elapsed)
                    }
                }
            }
        }
    }

    private fun readNormalizedAmplitude(): Float {
        return try {
            val raw = mediaRecorder?.maxAmplitude ?: 0
            if (raw <= 0) {
                0.08f
            } else {
                // Smooth logarithmic scaling for speech levels
                val normalized = (ln(raw.toDouble() + 1.0) / ln(32768.0)).toFloat()
                normalized.coerceIn(0.08f, 1.0f)
            }
        } catch (_: Exception) {
            0.08f
        }
    }

    private fun cleanupRecorder() {
        try {
            mediaRecorder?.stop()
        } catch (_: Exception) {
            // Safe ignore if stopped immediately after start
        }
        try {
            mediaRecorder?.reset()
            mediaRecorder?.release()
        } catch (_: Exception) {
        }
        mediaRecorder = null
    }

    private fun requestAudioFocus() {
        val manager = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build()
                )
                .setOnAudioFocusChangeListener(audioFocusListener)
                .build()
            focusRequest = req
            manager.requestAudioFocus(req)
        } else {
            @Suppress("DEPRECATION")
            manager.requestAudioFocus(
                audioFocusListener,
                AudioManager.STREAM_MUSIC,
                AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE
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
            manager.abandonAudioFocus(audioFocusListener)
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_recording_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_channel_recording_desc)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun updateNotification(isPaused: Boolean, elapsedMs: Long) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(NOTIFICATION_ID, buildNotification(isPaused, elapsedMs))
    }

    private fun buildNotification(isPaused: Boolean, elapsedMs: Long): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleAction = if (isPaused) ACTION_RESUME else ACTION_PAUSE
        val toggleLabel = getString(
            if (isPaused) R.string.notif_action_resume else R.string.notif_action_pause
        )
        val togglePending = PendingIntent.getService(
            this,
            1,
            Intent(this, RecordingForegroundService::class.java).setAction(toggleAction),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopPending = PendingIntent.getService(
            this,
            2,
            Intent(this, RecordingForegroundService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val bookmarkPending = PendingIntent.getService(
            this,
            3,
            Intent(this, RecordingForegroundService::class.java).setAction(ACTION_BOOKMARK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = getString(
            if (isPaused) R.string.notif_paused_title else R.string.notif_recording_title
        )
        val formattedTime = formatDuration(elapsedMs)
        val flagSuffix = if (bookmarksMs.isNotEmpty()) " • ${bookmarksMs.size} flagged" else ""

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_widget_mic)
            .setContentTitle(title)
            .setContentText("Pocket-safe AAC audio • $formattedTime$flagSuffix")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openPending)
            .addAction(0, toggleLabel, togglePending)
            .addAction(0, "Flag", bookmarkPending)
            .addAction(0, getString(R.string.notif_action_stop), stopPending)
            .build()
    }

    override fun onDestroy() {
        tickerJob?.cancel()
        cleanupRecorder()
        abandonAudioFocus()
        RecordingController.updateState { current ->
            if (current.phase != RecordingPhase.IDLE) RecordingUiState(phase = RecordingPhase.IDLE)
            else current
        }
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "RecordingFGS"
        private const val CHANNEL_ID = "ramble_recording_channel"
        private const val NOTIFICATION_ID = 4101

        const val ACTION_START = "com.soloprono.rambleaction.action.START"
        const val ACTION_PAUSE = "com.soloprono.rambleaction.action.PAUSE"
        const val ACTION_RESUME = "com.soloprono.rambleaction.action.RESUME"
        const val ACTION_BOOKMARK = "com.soloprono.rambleaction.action.BOOKMARK"
        const val ACTION_STOP = "com.soloprono.rambleaction.action.STOP"
        const val ACTION_CANCEL = "com.soloprono.rambleaction.action.CANCEL"

        fun sendCommand(context: Context, action: String) {
            val intent = Intent(context, RecordingForegroundService::class.java).setAction(action)
            val result = runCatching {
                if (action == ACTION_START && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
            result.onFailure { err ->
                Log.e(TAG, "Failed to dispatch recording command $action", err)
                if (action == ACTION_START) {
                    RecordingController.updateState {
                        RecordingUiState(
                            phase = RecordingPhase.IDLE,
                            errorMessage = "Could not start recording right now. Open Ramble and try again."
                        )
                    }
                }
            }
        }

        fun formatDuration(ms: Long): String {
            val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
            val mins = totalSeconds / 60L
            val secs = totalSeconds % 60L
            return String.format(Locale.US, "%02d:%02d", mins, secs)
        }
    }
}
