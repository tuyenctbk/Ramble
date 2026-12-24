package com.example.ai

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.MainActivity
import com.example.R
import com.example.data.local.PolishStatus
import com.example.data.local.QuotaPreferences
import com.example.data.local.RambleDatabase
import com.example.data.local.RambleNoteEntity
import java.util.concurrent.TimeUnit

class RamblePolishWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val noteId = inputData.getLong(KEY_NOTE_ID, -1L)
        if (noteId <= 0L) return Result.failure()

        val dao = RambleDatabase.getInstance(applicationContext).rambleNoteDao()
        val prefs = QuotaPreferences(applicationContext)
        val note = dao.getNoteById(noteId) ?: return Result.success()

        val quota = prefs.currentState()
        if (quota.isOutOfCredits) {
            dao.update(
                note.copy(
                    statusKey = PolishStatus.QUOTA_EXCEEDED_LOCAL.key,
                    statusDetail = "Out of monthly AI credits — saved safely on device.",
                    updatedAt = System.currentTimeMillis()
                )
            )
            return Result.success()
        }

        val byokKey = if (quota.byokActive) prefs.readDecryptedByokKey() else null
        val gemini = GeminiRambleService()

        return when (
            val outcome = gemini.polishRamble(
                audioFilePath = note.audioFilePath,
                rawTranscript = note.rawTranscript,
                mode = note.mode,
                byokApiKey = byokKey
            )
        ) {
            is AiPolishOutcome.Success -> {
                val res = outcome.result
                if (!outcome.usedByok) {
                    prefs.recordBuiltInAiUsage()
                }
                val updated = note.copy(
                    title = res.title,
                    statusKey = if (outcome.usedByok) PolishStatus.POLISHED_BYOK.key else PolishStatus.POLISHED_CLOUD.key,
                    statusDetail = "",
                    rawTranscript = res.transcript,
                    formattedBody = res.formattedBody,
                    bulletsJson = RambleNoteEntity.encodeStringList(res.bullets),
                    tasksJson = RambleNoteEntity.encodeStringList(res.tasks),
                    tagsJson = RambleNoteEntity.encodeStringList(res.tags),
                    calendarJson = RambleNoteEntity.encodeCalendarAction(res.calendarEvent),
                    emailJson = RambleNoteEntity.encodeEmailAction(res.emailDraft),
                    socialPost = res.socialPost,
                    modelUsed = res.modelUsed,
                    updatedAt = System.currentTimeMillis()
                )
                dao.update(updated)
                postPolishReadyNotification(updated.title)
                Result.success()
            }

            is AiPolishOutcome.TransientFailure -> {
                Log.w(TAG, "Worker hit transient failure for note $noteId: ${outcome.message}")
                dao.update(
                    note.copy(
                        statusKey = PolishStatus.QUEUED_RETRY.key,
                        statusDetail = outcome.message,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                Result.retry()
            }

            is AiPolishOutcome.PermanentFailure -> {
                Log.e(TAG, "Worker permanent failure for note $noteId: ${outcome.message}")
                dao.update(
                    note.copy(
                        statusKey = PolishStatus.RAW_LOCAL.key,
                        statusDetail = outcome.message,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                Result.failure()
            }
        }
    }

    private fun postPolishReadyNotification(noteTitle: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                POLISH_CHANNEL_ID,
                applicationContext.getString(R.string.notif_channel_polish_name),
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = applicationContext.getString(R.string.notif_channel_polish_desc)
            }
            manager.createNotificationChannel(channel)
        }

        val openPending = PendingIntent.getActivity(
            applicationContext,
            noteTitle.hashCode(),
            Intent(applicationContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(applicationContext, POLISH_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_widget_mic)
            .setContentTitle(applicationContext.getString(R.string.notif_polished_title))
            .setContentText(noteTitle)
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .build()

        manager.notify(4200 + (noteTitle.hashCode() and 0xFF), notification)
    }

    companion object {
        private const val TAG = "RamblePolishWorker"
        private const val POLISH_CHANNEL_ID = "ramble_polish_ready_channel"
        const val KEY_NOTE_ID = "note_id"

        fun enqueue(context: Context, noteId: Long) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<RamblePolishWorker>()
                .setInputData(workDataOf(KEY_NOTE_ID to noteId))
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 15, TimeUnit.SECONDS)
                .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                "polish_note_$noteId",
                ExistingWorkPolicy.REPLACE,
                request
            )
        }
    }
}
