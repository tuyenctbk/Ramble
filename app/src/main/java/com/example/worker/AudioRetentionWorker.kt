package com.example.worker

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.local.QuotaPreferences
import com.example.data.local.RambleDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

class AudioRetentionWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val prefs = QuotaPreferences(applicationContext).currentState()
        if (prefs.audioRetentionDays > 0) {
            purgeExpiredAudioNow(applicationContext, prefs.audioRetentionDays)
        }
        return Result.success()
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
                val allNotes = dao.observeAllNotes().first()
                var removedCount = 0
                allNotes.forEach { note ->
                    val path = note.audioFilePath
                    if (!path.isNullOrBlank() && note.createdAt < cutoffMs) {
                        runCatching { File(path).delete() }
                        dao.update(
                            note.copy(
                                audioFilePath = null,
                                audioSizeBytes = 0L,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                        removedCount++
                    }
                }
                removedCount
            }
    }
}
