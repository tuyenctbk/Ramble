package com.example.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.local.PolishStatus
import com.example.data.local.QuotaPreferences
import com.example.data.local.RambleDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

class AudioRetentionWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return try {
            val prefs = QuotaPreferences(applicationContext).currentState()
            if (prefs.audioRetentionDays > 0) {
                purgeExpiredAudioNow(applicationContext, prefs.audioRetentionDays)
            }
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        }
    }

    companion object {
        private const val WORK_NAME = "ramble_audio_retention_work"

        fun syncSchedule(context: Context, retentionDays: Int) {
            val wm = WorkManager.getInstance(context.applicationContext)
            if (retentionDays <= 0) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<AudioRetentionWorker>(
                repeatInterval = 24,
                repeatIntervalTimeUnit = TimeUnit.HOURS
            ).build()

            wm.enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        suspend fun purgeExpiredAudioNow(context: Context, retentionDays: Int): Int =
            withContext(Dispatchers.IO) {
                if (retentionDays <= 0) return@withContext 0
                val cutoffMs = System.currentTimeMillis() - TimeUnit.DAYS.toMillis(retentionDays.toLong())
                val dao = RambleDatabase.getInstance(context).rambleNoteDao()
                val notesWithAudio = dao.getNotesWithAudioOnce()
                var removedCount = 0
                notesWithAudio.forEach { note ->
                    val path = note.audioFilePath ?: return@forEach
                    val status = note.status
                    // Never delete audio that hasn't been transcribed or is queued/processing
                    if (status == PolishStatus.PROCESSING || status == PolishStatus.QUEUED_RETRY) return@forEach
                    if (note.rawTranscript.isBlank()) return@forEach
                    val file = File(path)
                    val ageTimestamp = if (file.exists()) file.lastModified() else note.updatedAt
                    if (ageTimestamp < cutoffMs) {
                        val deleted = !file.exists() || runCatching { file.delete() }.getOrDefault(false)
                        if (deleted) {
                            dao.clearAudioForNote(note.id, System.currentTimeMillis())
                            removedCount++
                        }
                    }
                }
                removedCount
            }
    }
}
