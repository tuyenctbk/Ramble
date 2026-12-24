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
import androidx.core.app.NotificationManagerCompat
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
import com.example.widget.RambleTasksWidgetProvider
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
        if (note.isTrashed || note.status != PolishStatus.QUEUED_RETRY) {
            return Result.success()
        }

        val quota = prefs.currentState()
        if (quota.isOutOfCredits) {
            dao.update(
                note.copy(
                    statusKey = PolishStatus.QUOTA_EXCEEDED_LOCAL.key,
                    statusDetail = "Out of monthly AI credits — saved safely on device.",
                    updatedAt = System.currentTimeMillis()
                )
            )
            RambleTasksWidgetProvider.refreshAll(applicationContext)
            return Result.success()
        }

        val byokKey = if (quota.byokActive) prefs.readDecryptedByokKey() else null
        if (quota.byokActive && byokKey.isNullOrBlank()) {
            dao.update(
                note.copy(
                    statusKey = PolishStatus.RAW_LOCAL.key,
                    statusDetail = "Saved API key could not be decrypted. Please re-enter it in Settings.",
                    updatedAt = System.currentTimeMillis()
                )
            )
            return Result.failure()
        }

        val resolvedCustomMode = note.customModeId?.let { cid ->
            quota.customModes.firstOrNull { it.id == cid }
        }
        val gemini = GeminiRambleService()

        return when (
            val outcome = gemini.polishRamble(
                audioFilePath = note.audioFilePath,
                rawTranscript = note.rawTranscript,
                mode = note.mode,
                customMode = resolvedCustomMode,
                photoFilePath = note.photoFilePath,
                bookmarksMs = note.parseBookmarksMs(),
                speakerLabelsEnabled = quota.speakerLabelsEnabled,
                outputLanguage = quota.outputLanguage,
                customGlossary = quota.customGlossary,
                byokApiKey = byokKey,
                preferEconomyLite = quota.ecoLiteMode || quota.isApproachingLimit
            )
        ) {
            is AiPolishOutcome.Success -> {
                val res = outcome.result
                if (!outcome.usedByok) {
                    prefs.recordBuiltInAiUsage()
                    if (outcome.usedFallbackLite) {
                        prefs.recordFallbackCascade()
                    }
                }
                val latest = dao.getNoteById(noteId) ?: return Result.success()
                if (latest.isTrashed) return Result.success()
                val latestQuota = prefs.currentState()
                val autoFiled = if (latest.notebookId == null && latestQuota.autoFilingEnabled) {
                    SmartAutoFiler.suggestNotebook(
                        title = res.title,
                        body = res.formattedBody,
                        transcript = res.transcript,
                        tags = res.tags,
                        tasks = res.tasks,
                        notebooks = latestQuota.notebooks
                    )
                } else null
                val oldCheckedTexts = latest.parseTasks()
                    .filterIndexed { idx, _ -> idx in latest.parseCheckedIndices() }
                    .map { it.trim().lowercase() }
                    .toSet()
                val reconciledChecked = res.tasks.mapIndexedNotNull { idx, text ->
                    if (text.trim().lowercase() in oldCheckedTexts) idx else null
                }.toSet()
                val updated = latest.copy(
                    title = res.title,
                    statusKey = if (outcome.usedByok) PolishStatus.POLISHED_BYOK.key else PolishStatus.POLISHED_CLOUD.key,
                    statusDetail = "",
                    rawTranscript = res.transcript,
                    formattedBody = res.formattedBody,
                    bulletsJson = RambleNoteEntity.encodeStringList(res.bullets),
                    tasksJson = RambleNoteEntity.encodeIndexedStringList(res.tasks),
                    checkedTasksJson = RambleNoteEntity.encodeIntSet(reconciledChecked),
                    taskMetaJson = RambleNoteEntity.encodeTaskMetaMap(res.taskMeta),
                    tagsJson = RambleNoteEntity.encodeStringList(res.tags),
                    calendarJson = RambleNoteEntity.encodeCalendarAction(res.calendarEvent),
                    emailJson = RambleNoteEntity.encodeEmailAction(res.emailDraft),
                    socialPost = res.socialPost,
                    modelUsed = res.modelUsed,
                    notebookId = latest.notebookId ?: autoFiled?.id,
                    updatedAt = System.currentTimeMillis()
                )
                dao.update(updated)
                RambleTasksWidgetProvider.refreshAll(applicationContext)
                postPolishReadyNotification(updated.id, updated.title, latestQuota.biometricLockEnabled)
                Result.success()
            }

            is AiPolishOutcome.TransientFailure -> {
                Log.w(TAG, "Worker hit transient failure for note $noteId: ${outcome.message}")
                val latest = dao.getNoteById(noteId) ?: return Result.success()
                if (!latest.isTrashed) {
                    dao.update(
                        latest.copy(
                            statusKey = PolishStatus.QUEUED_RETRY.key,
                            statusDetail = outcome.message,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
                Result.retry()
            }

            is AiPolishOutcome.PermanentFailure -> {
                Log.e(TAG, "Worker permanent failure for note $noteId: ${outcome.message}")
                val latest = dao.getNoteById(noteId) ?: return Result.success()
                if (!latest.isTrashed) {
                    dao.update(
                        latest.copy(
                            statusKey = PolishStatus.RAW_LOCAL.key,
                            statusDetail = outcome.message,
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
                Result.failure()
            }
        }
    }

    private fun postPolishReadyNotification(noteId: Long, noteTitle: String, isLocked: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                applicationContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        if (!NotificationManagerCompat.from(applicationContext).areNotificationsEnabled()) return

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
            noteId.toInt() and 0x7FFF,
            Intent(applicationContext, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val contentText = if (isLocked) "Unlock Ramble to view your polished note" else noteTitle
        val notification = NotificationCompat.Builder(applicationContext, POLISH_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_widget_mic)
            .setContentTitle(applicationContext.getString(R.string.notif_polished_title))
            .setContentText(contentText)
            .setVisibility(
                if (isLocked) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_PUBLIC
            )
            .setAutoCancel(true)
            .setContentIntent(openPending)
            .build()

        manager.notify(4200 + (noteId.toInt() and 0xFF), notification)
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
