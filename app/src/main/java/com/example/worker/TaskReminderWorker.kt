package com.example.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.MainActivity
import com.example.R
import com.example.data.local.QuotaPreferences
import com.example.data.local.RambleDatabase
import java.util.Calendar
import java.util.concurrent.TimeUnit

data class TaskReminderPreset(
    val id: String,
    val label: String,
    val computeTriggerAtMillis: () -> Long
)

class TaskReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val noteId = inputData.getLong(KEY_NOTE_ID, -1L)
        val taskIndex = inputData.getInt(KEY_TASK_INDEX, -1)
        val prefs = QuotaPreferences(applicationContext)

        if (noteId <= 0L || taskIndex < 0) return Result.success()

        val note = RambleDatabase.getInstance(applicationContext).rambleNoteDao().getNoteById(noteId)
        val tasks = note?.parseTasks().orEmpty()
        val checked = note?.parseCheckedIndices().orEmpty()
        if (note == null || note.isTrashed || note.isArchived || taskIndex !in tasks.indices || taskIndex in checked) {
            prefs.clearExpiredOrNoteTaskReminders(noteId, taskIndex)
            return Result.success()
        }

        val freshTaskText = tasks[taskIndex].ifBlank {
            inputData.getString(KEY_TASK_TEXT).orEmpty().ifBlank { "Task reminder" }
        }
        val isLocked = prefs.currentState().biometricLockEnabled

        postNotification(applicationContext, noteId, taskIndex, freshTaskText, note.title, isLocked)
        prefs.clearExpiredOrNoteTaskReminders(noteId, taskIndex)
        return Result.success()
    }

    companion object {
        const val CHANNEL_ID = "ramble_task_reminders"
        private const val TASK_NOTIFICATION_ID = 5000
        private const val KEY_NOTE_ID = "note_id"
        private const val KEY_TASK_INDEX = "task_index"
        private const val KEY_TASK_TEXT = "task_text"
        private const val KEY_NOTE_TITLE = "note_title"

        fun uniqueWorkName(noteId: Long, taskIndex: Int): String =
            "ramble_task_reminder_${noteId}_$taskIndex"

        fun presets(): List<TaskReminderPreset> {
            val isPastFivePm = Calendar.getInstance().get(Calendar.HOUR_OF_DAY) >= 17
            return listOf(
                TaskReminderPreset(
                    id = "in_30m",
                    label = "In 30 min",
                    computeTriggerAtMillis = {
                        System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(30)
                    }
                ),
                TaskReminderPreset(
                    id = "in_1h",
                    label = "In 1 hour",
                    computeTriggerAtMillis = {
                        System.currentTimeMillis() + TimeUnit.HOURS.toMillis(1)
                    }
                ),
                TaskReminderPreset(
                    id = "today_5pm",
                    label = if (isPastFivePm) "Tomorrow 5:00 PM" else "Today 5:00 PM",
                    computeTriggerAtMillis = {
                        val now = Calendar.getInstance()
                        Calendar.getInstance().apply {
                            set(Calendar.HOUR_OF_DAY, 17)
                            set(Calendar.MINUTE, 0)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                            if (!after(now)) add(Calendar.DAY_OF_YEAR, 1)
                        }.timeInMillis
                    }
                ),
                TaskReminderPreset(
                    id = "tomorrow_9am",
                    label = "Tomorrow 9:00 AM",
                    computeTriggerAtMillis = {
                        Calendar.getInstance().apply {
                            add(Calendar.DAY_OF_YEAR, 1)
                            set(Calendar.HOUR_OF_DAY, 9)
                            set(Calendar.MINUTE, 0)
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }.timeInMillis
                    }
                )
            )
        }

        fun schedule(
            context: Context,
            noteId: Long,
            taskIndex: Int,
            taskText: String,
            noteTitle: String,
            triggerAtMillis: Long
        ) {
            val delayMs = (triggerAtMillis - System.currentTimeMillis()).coerceAtLeast(15_000L)
            val data = workDataOf(
                KEY_NOTE_ID to noteId,
                KEY_TASK_INDEX to taskIndex,
                KEY_TASK_TEXT to taskText,
                KEY_NOTE_TITLE to noteTitle
            )
            val request = OneTimeWorkRequestBuilder<TaskReminderWorker>()
                .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                .setInputData(data)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                uniqueWorkName(noteId, taskIndex),
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        fun cancel(context: Context, noteId: Long, taskIndex: Int) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(
                uniqueWorkName(noteId, taskIndex)
            )
        }

        private fun postNotification(
            context: Context,
            noteId: Long,
            taskIndex: Int,
            taskText: String,
            noteTitle: String,
            isLocked: Boolean
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return
            }
            if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                return
            }

            ensureChannel(context)

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                action = MainActivity.ACTION_OPEN_TASKS
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val requestCode = 50000 + (((noteId * 31L) + taskIndex).toInt() and 0x7FFF)
            val pendingIntent = PendingIntent.getActivity(
                context,
                requestCode,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val displayText = if (isLocked) "Unlock Ramble to view your task reminder." else taskText
            val body = if (!isLocked && noteTitle.isNotBlank()) {
                "$taskText\nFrom: $noteTitle"
            } else {
                displayText
            }

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_widget_mic)
                .setContentTitle("Task Reminder")
                .setContentText(displayText)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setVisibility(
                    if (isLocked) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_PUBLIC
                )
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            try {
                NotificationManagerCompat.from(context).notify(
                    "task_reminder_${noteId}_$taskIndex",
                    TASK_NOTIFICATION_ID,
                    notification
                )
            } catch (_: SecurityException) {
            }
        }

        private fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(NotificationManager::class.java)
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Task Reminders",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "One-time reminders you set on individual tasks."
                }
                manager.createNotificationChannel(channel)
            }
        }
    }
}
