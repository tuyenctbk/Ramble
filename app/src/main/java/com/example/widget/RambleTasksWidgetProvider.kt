package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.local.QuotaPreferences
import com.example.data.local.RambleDatabase
import com.example.data.local.TaskPriority
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * Home screen widget showing the user's top 3 open tasks with a 1-tap quick record button.
 */
class RambleTasksWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        widgetScope.launch {
            try {
                withTimeout(8_000L) {
                    updateWidgetsNow(context.applicationContext, appWidgetManager, appWidgetIds)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        private val exceptionHandler = CoroutineExceptionHandler { _, _ -> }
        private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.IO + exceptionHandler)
        @Volatile
        private var pendingRefreshJob: Job? = null

        fun refreshAll(context: Context) {
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val component = ComponentName(appContext, RambleTasksWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return

            pendingRefreshJob?.cancel()
            pendingRefreshJob = widgetScope.launch {
                withTimeout(8_000L) {
                    updateWidgetsNow(appContext, manager, ids)
                }
            }
        }

        private suspend fun updateWidgetsNow(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val isLocked = runCatching {
                QuotaPreferences(context).currentState().biometricLockEnabled
            }.getOrDefault(false)

            val openTasks = if (isLocked) {
                emptyList()
            } else {
                runCatching {
                    val notes = RambleDatabase.getInstance(context)
                        .rambleNoteDao()
                        .getActiveNotesOnce()

                    notes.flatMap { note ->
                        val checked = note.parseCheckedIndices()
                        val metaMap = note.parseTaskMetaMap()
                        note.parseTasks().mapIndexedNotNull { idx, text ->
                            if (idx in checked) null
                            else {
                                val priority = metaMap[idx]?.priority ?: TaskPriority.MEDIUM
                                val dueHint = metaMap[idx]?.dueHint.orEmpty()
                                WidgetTaskRow(text, priority, dueHint, note.createdAt)
                            }
                        }
                    }.sortedWith(
                        compareBy<WidgetTaskRow> {
                            when (it.priority) {
                                TaskPriority.HIGH -> 0
                                TaskPriority.MEDIUM -> 1
                                TaskPriority.LOW -> 2
                            }
                        }.thenBy {
                            when {
                                it.dueHint.contains("today", ignoreCase = true) -> 0
                                it.dueHint.contains("tomorrow", ignoreCase = true) -> 1
                                it.dueHint.isNotBlank() -> 2
                                else -> 3
                            }
                        }.thenByDescending { it.noteCreatedAt }
                    )
                }.getOrDefault(emptyList())
            }

            val openTasksIntent = Intent(context, MainActivity::class.java).apply {
                action = MainActivity.ACTION_OPEN_TASKS
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val openTasksPendingIntent = PendingIntent.getActivity(
                context,
                9101,
                openTasksIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val recordIntent = Intent(context, MainActivity::class.java).apply {
                action = MainActivity.ACTION_QUICK_RECORD
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val recordPendingIntent = PendingIntent.getActivity(
                context,
                9102,
                recordIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val countText = when {
                isLocked -> context.getString(R.string.widget_tasks_locked_short)
                openTasks.isEmpty() -> context.getString(R.string.widget_tasks_empty_short)
                openTasks.size == 1 -> "1 open"
                else -> "${openTasks.size} open"
            }

            val lineIds = listOf(
                R.id.widget_task_1,
                R.id.widget_task_2,
                R.id.widget_task_3
            )

            for (appWidgetId in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_tasks_today).apply {
                    setTextViewText(R.id.widget_tasks_count, countText)
                    setOnClickPendingIntent(R.id.widget_tasks_header, openTasksPendingIntent)
                    setOnClickPendingIntent(R.id.widget_tasks_list, openTasksPendingIntent)
                    setOnClickPendingIntent(R.id.widget_tasks_record_button, recordPendingIntent)

                    if (isLocked) {
                        setTextViewText(R.id.widget_tasks_empty, context.getString(R.string.widget_tasks_locked))
                        setViewVisibility(R.id.widget_tasks_empty, View.VISIBLE)
                        lineIds.forEach { id -> setViewVisibility(id, View.GONE) }
                    } else if (openTasks.isEmpty()) {
                        setTextViewText(R.id.widget_tasks_empty, context.getString(R.string.widget_tasks_empty))
                        setViewVisibility(R.id.widget_tasks_empty, View.VISIBLE)
                        lineIds.forEach { id -> setViewVisibility(id, View.GONE) }
                    } else {
                        setViewVisibility(R.id.widget_tasks_empty, View.GONE)
                        lineIds.forEachIndexed { idx, id ->
                            val row = openTasks.getOrNull(idx)
                            if (row != null) {
                                val prefix = if (row.priority == TaskPriority.HIGH) "● " else "○ "
                                val due = if (row.dueHint.isNotBlank()) " (${row.dueHint})" else ""
                                setTextViewText(id, "$prefix${row.text}$due")
                                setViewVisibility(id, View.VISIBLE)
                            } else {
                                setViewVisibility(id, View.GONE)
                            }
                        }
                    }
                }
                appWidgetManager.updateAppWidget(appWidgetId, views)
            }
        }

        private data class WidgetTaskRow(
            val text: String,
            val priority: TaskPriority,
            val dueHint: String,
            val noteCreatedAt: Long = 0L
        )
    }
}
