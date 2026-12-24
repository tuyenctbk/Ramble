package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CalendarActionPayload
import com.example.data.local.EmailActionPayload
import com.example.data.local.QuotaPreferences
import com.example.data.local.TaskPriority
import com.example.ui.AggregatedTaskItem
import com.example.ui.ReadyCalendarItem
import com.example.ui.ReadyEmailItem
import com.example.ui.TaskInboxFilter
import com.example.worker.TaskReminderWorker
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val DUE_DATE_PRESETS = listOf("Today", "Tomorrow", "Friday", "Next Week")

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ActionInboxView(
    tasks: List<AggregatedTaskItem>,
    openTaskCount: Int,
    highPriorityOpenCount: Int,
    completedTaskCount: Int,
    selectedFilter: TaskInboxFilter,
    readyCalendars: List<ReadyCalendarItem>,
    readyEmails: List<ReadyEmailItem>,
    taskReminders: Map<String, Long> = emptyMap(),
    onSelectFilter: (TaskInboxFilter) -> Unit,
    onToggleTask: (noteId: Long, taskIndex: Int) -> Unit,
    onAddTask: (text: String, priority: TaskPriority, dueHint: String) -> Unit,
    onEditTask: (noteId: Long, taskIndex: Int, newText: String, priority: TaskPriority, dueHint: String) -> Unit,
    onSetTaskReminder: (AggregatedTaskItem, Long?) -> Unit = { _, _ -> },
    onDeleteTask: (noteId: Long, taskIndex: Int) -> Unit,
    onClearCompleted: () -> Unit,
    onOpenSourceNote: (Long) -> Unit,
    onScheduleTaskToCalendar: (AggregatedTaskItem) -> Unit,
    onLaunchCalendar: (CalendarActionPayload) -> Unit,
    onLaunchEmail: (EmailActionPayload) -> Unit,
    onShareOpenTasks: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptics = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()
    var reminderTargetTask by remember { mutableStateOf<AggregatedTaskItem?>(null) }
    var quickTaskInput by remember { mutableStateOf("") }
    var quickPriority by remember { mutableStateOf(TaskPriority.MEDIUM) }
    var quickDueHint by remember { mutableStateOf("") }

    var editingTask by remember { mutableStateOf<AggregatedTaskItem?>(null) }
    var editDraftText by remember { mutableStateOf("") }
    var editDraftPriority by remember { mutableStateOf(TaskPriority.MEDIUM) }
    var editDraftDueHint by remember { mutableStateOf("") }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Quick Add Manual Task Bar with inline Priority + Due Date quick chips
        item(key = "quick_add_task_bar") {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val submitQuickTask = {
                        if (quickTaskInput.isNotBlank()) {
                            onAddTask(quickTaskInput, quickPriority, quickDueHint)
                            quickTaskInput = ""
                            quickPriority = TaskPriority.MEDIUM
                            quickDueHint = ""
                        }
                    }
                    OutlinedTextField(
                        value = quickTaskInput,
                        onValueChange = { quickTaskInput = it },
                        placeholder = { Text("Add a quick action item…") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submitQuickTask() }),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("quick_add_task_input")
                    )
                    FilledTonalIconButton(
                        onClick = submitQuickTask,
                        enabled = quickTaskInput.isNotBlank(),
                        modifier = Modifier.testTag("quick_add_task_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "Add task"
                        )
                    }
                }

                AnimatedVisibility(visible = quickTaskInput.isNotBlank()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TaskPriority.entries.forEach { priority ->
                            FilterChip(
                                selected = quickPriority == priority,
                                onClick = { quickPriority = priority },
                                label = { Text(priority.label) },
                                modifier = Modifier.testTag("quick_add_priority_${priority.key}")
                            )
                        }
                        DUE_DATE_PRESETS.forEach { preset ->
                            val selected = quickDueHint.equals(preset, ignoreCase = true)
                            FilterChip(
                                selected = selected,
                                onClick = { quickDueHint = if (selected) "" else preset },
                                label = { Text(preset) },
                                modifier = Modifier.testTag("quick_add_due_${preset.lowercase().replace(" ", "_")}")
                            )
                        }
                    }
                }
            }
        }

        // Ready-to-Execute Calendar & Email Actions Carousel
        if (readyCalendars.isNotEmpty() || readyEmails.isNotEmpty()) {
            item(key = "ready_intents_section") {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "SUGGESTED ACTIONS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        readyCalendars.forEach { cal ->
                            Surface(
                                onClick = { onLaunchCalendar(cal.payload) },
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f)),
                                modifier = Modifier
                                    .widthIn(min = 180.dp, max = 260.dp)
                                    .testTag("inbox_calendar_${cal.noteId}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CalendarMonth,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = cal.payload.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${cal.payload.dateHint} ${cal.payload.timeHint}".trim().ifBlank { "Add to Calendar" },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        readyEmails.forEach { email ->
                            Surface(
                                onClick = { onLaunchEmail(email.payload) },
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)),
                                modifier = Modifier
                                    .widthIn(min = 180.dp, max = 260.dp)
                                    .testTag("inbox_email_${email.noteId}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Email,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = email.payload.subject.ifBlank { email.noteTitle },
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = email.payload.recipient.ifBlank { "Open Draft Email" },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Inbox Filter Bar + Clear Completed + Share Open Tasks
        item(key = "inbox_filter_header") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TaskInboxFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = filter == selectedFilter,
                        onClick = { onSelectFilter(filter) },
                        label = {
                            val text = when {
                                filter == TaskInboxFilter.OPEN && openTaskCount > 0 -> "${filter.label} ($openTaskCount)"
                                filter == TaskInboxFilter.HIGH_PRIORITY && highPriorityOpenCount > 0 -> "${filter.label} ($highPriorityOpenCount)"
                                filter == TaskInboxFilter.DONE && completedTaskCount > 0 -> "${filter.label} ($completedTaskCount)"
                                else -> filter.label
                            }
                            Text(text)
                        },
                        modifier = Modifier.testTag("inbox_filter_${filter.name.lowercase()}")
                    )
                }

                if (completedTaskCount > 0) {
                    AssistChip(
                        onClick = onClearCompleted,
                        label = { Text("Clear Done") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.CleaningServices,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier.testTag("clear_completed_tasks_button")
                    )
                }

                if (openTaskCount > 0) {
                    AssistChip(
                        onClick = onShareOpenTasks,
                        label = { Text("Export") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier.testTag("export_open_tasks_button")
                    )
                }
            }
        }

        if (tasks.isEmpty()) {
            item(key = "inbox_empty") {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircleOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = when (selectedFilter) {
                                TaskInboxFilter.OPEN -> "Inbox zero — all actions cleared."
                                TaskInboxFilter.HIGH_PRIORITY -> "No high-priority tasks right now."
                                TaskInboxFilter.DONE -> "No completed tasks yet."
                                TaskInboxFilter.ALL -> "No extracted tasks yet."
                            },
                            style = MaterialTheme.typography.titleMedium,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Every commitment you mention while walking automatically lands here with priority & due date hints, or add one above.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        } else {
            items(
                items = tasks,
                key = { "${it.noteId}_${it.taskIndex}_${it.text.hashCode()}" }
            ) { item ->
                val isHighPriority = item.priority == TaskPriority.HIGH && !item.isChecked
                val dismissState = rememberSwipeToDismissBoxState()
                SwipeToDismissBox(
                    state = dismissState,
                    onDismiss = { target ->
                        when (target) {
                            SwipeToDismissBoxValue.StartToEnd -> {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onToggleTask(item.noteId, item.taskIndex)
                                coroutineScope.launch { dismissState.reset() }
                            }
                            SwipeToDismissBoxValue.EndToStart -> {
                                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                onDeleteTask(item.noteId, item.taskIndex)
                            }
                            SwipeToDismissBoxValue.Settled -> Unit
                        }
                    },
                    modifier = Modifier.animateItem(),
                    backgroundContent = {
                        val isCompleteSwipe = dismissState.dismissDirection == SwipeToDismissBoxValue.StartToEnd
                        val isDeleteSwipe = dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart
                        val bgColor = when {
                            isCompleteSwipe -> MaterialTheme.colorScheme.secondaryContainer
                            isDeleteSwipe -> MaterialTheme.colorScheme.errorContainer
                            else -> Color.Transparent
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(16.dp))
                                .background(bgColor)
                                .padding(horizontal = 20.dp),
                            contentAlignment = when {
                                isCompleteSwipe -> Alignment.CenterStart
                                isDeleteSwipe -> Alignment.CenterEnd
                                else -> Alignment.Center
                            }
                        ) {
                            if (isCompleteSwipe) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                    Text(
                                        text = if (item.isChecked) "Reopen" else "Complete",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            } else if (isDeleteSwipe) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Delete",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    Icon(
                                        imageVector = Icons.Filled.DeleteOutline,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    },
                    content = {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(
                                width = if (isHighPriority) 1.5.dp else 1.dp,
                                color = if (isHighPriority) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                                } else {
                                    MaterialTheme.colorScheme.outlineVariant
                                }
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("inbox_task_${item.noteId}_${item.taskIndex}")
                        ) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { onToggleTask(item.noteId, item.taskIndex) }
                                .padding(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = if (item.isChecked) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                                contentDescription = if (item.isChecked) "Mark incomplete" else "Mark complete",
                                tint = if (item.isChecked) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(top = 2.dp)
                                    .size(22.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.text,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = if (item.isChecked) {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    textDecoration = if (item.isChecked) TextDecoration.LineThrough else TextDecoration.None
                                )

                                // Priority, Due Date & Active Reminder badges
                                val reminderKey = QuotaPreferences.taskReminderKey(item.noteId, item.taskIndex)
                                val activeReminderMs = taskReminders[reminderKey]?.takeIf { it > System.currentTimeMillis() }
                                if (item.priority != TaskPriority.MEDIUM || item.dueHint.isNotBlank() || activeReminderMs != null) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        if (item.priority != TaskPriority.MEDIUM) {
                                            val chipBg = if (item.priority == TaskPriority.HIGH) {
                                                MaterialTheme.colorScheme.primaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.surfaceVariant
                                            }
                                            val chipFg = if (item.priority == TaskPriority.HIGH) {
                                                MaterialTheme.colorScheme.onPrimaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = chipBg
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Flag,
                                                        contentDescription = null,
                                                        tint = chipFg,
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                    Text(
                                                        text = item.priority.label,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = chipFg
                                                    )
                                                }
                                            }
                                        }

                                        if (item.dueHint.isNotBlank()) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.75f)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.Schedule,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                    Text(
                                                        text = item.dueHint,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                                    )
                                                }
                                            }
                                        }

                                        if (activeReminderMs != null) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.85f)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Filled.NotificationsActive,
                                                        contentDescription = null,
                                                        tint = MaterialTheme.colorScheme.tertiary,
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                    Text(
                                                        text = formatReminderLabel(activeReminderMs),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = item.noteTitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    item.tags.firstOrNull()?.let { firstTag ->
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant
                                        ) {
                                            Text(
                                                text = "#$firstTag",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Compact 48.dp-target action row: Remind / Calendar / Edit / Delete / Open Source Note
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!item.isChecked) {
                                val rKey = QuotaPreferences.taskReminderKey(item.noteId, item.taskIndex)
                                val hasBell = taskReminders[rKey]?.let { it > System.currentTimeMillis() } == true
                                IconButton(
                                    onClick = { reminderTargetTask = item },
                                    modifier = Modifier.testTag("inbox_remind_task_${item.noteId}_${item.taskIndex}")
                                ) {
                                    Icon(
                                        imageVector = if (hasBell) Icons.Filled.NotificationsActive else Icons.Outlined.NotificationsNone,
                                        contentDescription = if (hasBell) "Edit task reminder" else "Set task reminder",
                                        tint = if (hasBell) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onScheduleTaskToCalendar(item) },
                                modifier = Modifier.testTag("inbox_calendar_task_${item.noteId}_${item.taskIndex}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.CalendarMonth,
                                    contentDescription = "Add task to calendar",
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    editingTask = item
                                    editDraftText = item.text
                                    editDraftPriority = item.priority
                                    editDraftDueHint = item.dueHint
                                },
                                modifier = Modifier.testTag("inbox_edit_task_${item.noteId}_${item.taskIndex}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Edit,
                                    contentDescription = "Edit task",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { onDeleteTask(item.noteId, item.taskIndex) },
                                modifier = Modifier.testTag("inbox_delete_task_${item.noteId}_${item.taskIndex}")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.DeleteOutline,
                                    contentDescription = "Delete task",
                                    tint = MaterialTheme.colorScheme.error.copy(alpha = 0.85f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = { onOpenSourceNote(item.noteId) },
                                modifier = Modifier.testTag("inbox_open_note_${item.noteId}_${item.taskIndex}")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = "Open source voice note",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    }
                    }
                )
            }
        }
    }

    val targetEdit = editingTask
    if (targetEdit != null) {
        AlertDialog(
            onDismissRequest = { editingTask = null },
            title = { Text("Edit Task") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState())
                        .imePadding(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = editDraftText,
                        onValueChange = { editDraftText = it },
                        label = { Text("Action item") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_task_dialog_input")
                    )

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = "Priority",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            TaskPriority.entries.forEach { priority ->
                                FilterChip(
                                    selected = editDraftPriority == priority,
                                    onClick = { editDraftPriority = priority },
                                    label = { Text(priority.label) },
                                    modifier = Modifier.testTag("edit_task_priority_${priority.key}")
                                )
                            }
                        }
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Due Date",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            DUE_DATE_PRESETS.forEach { preset ->
                                val selected = editDraftDueHint.equals(preset, ignoreCase = true)
                                FilterChip(
                                    selected = selected,
                                    onClick = { editDraftDueHint = if (selected) "" else preset },
                                    label = { Text(preset) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = editDraftDueHint,
                            onValueChange = { editDraftDueHint = it },
                            label = { Text("Custom due date (optional)") },
                            placeholder = { Text("e.g., Tomorrow 3 PM, Dec 28") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("edit_task_due_input")
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onEditTask(
                            targetEdit.noteId,
                            targetEdit.taskIndex,
                            editDraftText,
                            editDraftPriority,
                            editDraftDueHint
                        )
                        editingTask = null
                    },
                    enabled = editDraftText.isNotBlank(),
                    modifier = Modifier.testTag("save_edited_task_button")
                ) {
                    Text("Save")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingTask = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    val targetRemind = reminderTargetTask
    if (targetRemind != null) {
        val currentReminderMs = taskReminders[QuotaPreferences.taskReminderKey(targetRemind.noteId, targetRemind.taskIndex)]
            ?.takeIf { it > System.currentTimeMillis() }
        AlertDialog(
            onDismissRequest = { reminderTargetTask = null },
            icon = {
                Icon(
                    imageVector = Icons.Filled.NotificationsActive,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("Remind Me") },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = targetRemind.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (currentReminderMs != null) {
                        Text(
                            text = "Currently set for ${formatReminderLabel(currentReminderMs)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.tertiary
                        )
                    }
                    TaskReminderWorker.presets().forEach { preset ->
                        Surface(
                            onClick = {
                                onSetTaskReminder(targetRemind, preset.computeTriggerAtMillis())
                                reminderTargetTask = null
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("reminder_preset_${preset.id}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Icon(
                                    imageVector = Icons.Filled.Schedule,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                if (currentReminderMs != null) {
                    TextButton(
                        onClick = {
                            onSetTaskReminder(targetRemind, null)
                            reminderTargetTask = null
                        },
                        modifier = Modifier.testTag("clear_task_reminder_button")
                    ) {
                        Text("Clear Reminder")
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { reminderTargetTask = null }) {
                    Text("Close")
                }
            }
        )
    }
}

private fun formatReminderLabel(millis: Long): String {
    val formatter = SimpleDateFormat("EEE h:mm a", Locale.getDefault())
    return formatter.format(Date(millis))
}
