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
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.MainActivity
import com.example.R
import com.example.data.local.QuotaPreferences
import com.example.data.local.RambleDatabase
import java.util.Calendar
import java.util.concurrent.TimeUnit

class DailyReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val quota = QuotaPreferences(applicationContext).currentState()
        if (!quota.dailyReminderEnabled) return Result.success()
        postReminderNotification(applicationContext, forceWhenEmpty = false)
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "ramble_daily_reminder_work"
        const val CHANNEL_ID = "ramble_daily_reminder"
        private const val NOTIFICATION_ID = 4108

        fun schedule(context: Context, hour: Int, minute: Int) {
            val now = Calendar.getInstance()
            val next = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
                set(Calendar.MINUTE, minute.coerceIn(0, 59))
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
                if (!after(now)) {
                    add(Calendar.DAY_OF_YEAR, 1)
                }
            }
            val initialDelayMs = (next.timeInMillis - now.timeInMillis).coerceAtLeast(60_000L)

            val request = PeriodicWorkRequestBuilder<DailyReminderWorker>(
                repeatInterval = 24,
                repeatIntervalTimeUnit = TimeUnit.HOURS
            )
                .setInitialDelay(initialDelayMs, TimeUnit.MILLISECONDS)
                .build()

            WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE,
                request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(WORK_NAME)
        }

        suspend fun postReminderNotification(
            context: Context,
            forceWhenEmpty: Boolean
        ): Boolean {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                return false
            }
            if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) {
                return false
            }

            ensureChannel(context)
            val isLocked = runCatching {
                QuotaPreferences(context).currentState().biometricLockEnabled
            }.getOrDefault(false)

            val notes = RambleDatabase.getInstance(context)
                .rambleNoteDao()
                .getActiveNotesOnce()

            val openTasks = notes.flatMap { note ->
                val checked = note.parseCheckedIndices()
                note.parseTasks().filterIndexed { idx, _ -> idx !in checked }
            }

            val startOfToday = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            val todaysNoteCount = notes.count { it.createdAt >= startOfToday }

            if (!forceWhenEmpty && openTasks.isEmpty() && todaysNoteCount == 0) {
                return false
            }

            val title = when {
                openTasks.isNotEmpty() && todaysNoteCount > 0 ->
                    "${openTasks.size} open ${if (openTasks.size == 1) "task" else "tasks"} · $todaysNoteCount ${if (todaysNoteCount == 1) "ramble" else "rambles"} today"
                openTasks.isNotEmpty() ->
                    "${openTasks.size} open ${if (openTasks.size == 1) "task" else "tasks"} waiting in Action Inbox"
                todaysNoteCount > 0 ->
                    "Daily Digest ready for your $todaysNoteCount ${if (todaysNoteCount == 1) "ramble" else "rambles"}"
                else ->
                    "Ramble Daily Check-In"
            }

            val body = when {
                isLocked ->
                    "Unlock Ramble to review your open tasks and Daily Digest."
                openTasks.isNotEmpty() -> {
                    val preview = openTasks.take(2).joinToString(" • ")
                    "Next up: $preview. Tap to review your Tasks & Daily Digest."
                }
                todaysNoteCount > 0 ->
                    "Tap to synthesize today's walking thoughts into priorities and next steps."
                else ->
                    "Everything is clear! Tap to record a quick walking thought or view your Daily Digest."
            }

            val launchIntent = Intent(context, MainActivity::class.java).apply {
                action = if (openTasks.isNotEmpty()) {
                    MainActivity.ACTION_OPEN_TASKS
                } else {
                    MainActivity.ACTION_OPEN_DIGEST
                }
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }

            val pendingIntent = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_widget_mic)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .setVisibility(
                    if (isLocked) NotificationCompat.VISIBILITY_PRIVATE else NotificationCompat.VISIBILITY_PUBLIC
                )
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)
                .build()

            return runCatching {
                NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
                true
            }.getOrDefault(false)
        }

        private fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(NotificationManager::class.java)
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    "Daily Digest & Open Tasks",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Scheduled daily summary of open tasks and your Ramble Daily Digest."
                }
                manager.createNotificationChannel(channel)
            }
        }
    }
}
