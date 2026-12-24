package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.DailyDigestResult
import com.example.audio.ReadAloudUiState
import com.example.data.WeeklyInsightsData
import com.example.data.local.RambleNoteEntity
import com.example.ui.InsightsUiState
import kotlin.math.roundToInt

enum class InsightsTab(val label: String) {
    DIGEST("Daily Digest"),
    ASK("Ask My Notes"),
    WEEKLY("Weekly Stats")
}

private val STARTER_QUESTIONS = listOf(
    "What are my top open commitments?",
    "Summarize my ideas this week",
    "Who did I promise to follow up with?",
    "Any deadlines or meetings coming up?"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InsightsSheet(
    insightsState: InsightsUiState,
    weeklyInsights: WeeklyInsightsData,
    readAloudState: ReadAloudUiState,
    notes: List<RambleNoteEntity>,
    onDismiss: () -> Unit,
    onRefreshDigest: () -> Unit,
    onToggleReadAloudDigest: (DailyDigestResult) -> Unit,
    onAskQuestion: (String) -> Unit,
    onVoiceAskQuestion: () -> Unit = {},
    onToggleReadAloudAnswer: (Int, String) -> Unit = { _, _ -> },
    onOpenCitedNote: (Long) -> Unit,
    onFilterByTag: (String) -> Unit,
    initialTab: InsightsTab = InsightsTab.DIGEST
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background
    ) {
        InsightsSheetContent(
            insightsState = insightsState,
            weeklyInsights = weeklyInsights,
            readAloudState = readAloudState,
            notes = notes,
            onDismiss = onDismiss,
            onRefreshDigest = onRefreshDigest,
            onToggleReadAloudDigest = onToggleReadAloudDigest,
            onAskQuestion = onAskQuestion,
            onVoiceAskQuestion = onVoiceAskQuestion,
            onToggleReadAloudAnswer = onToggleReadAloudAnswer,
            onOpenCitedNote = onOpenCitedNote,
            onFilterByTag = onFilterByTag,
            initialTab = initialTab
        )
    }
}

@Composable
fun InsightsSheetContent(
    insightsState: InsightsUiState,
    weeklyInsights: WeeklyInsightsData,
    readAloudState: ReadAloudUiState,
    notes: List<RambleNoteEntity>,
    onDismiss: () -> Unit,
    onRefreshDigest: () -> Unit,
    onToggleReadAloudDigest: (DailyDigestResult) -> Unit,
    onAskQuestion: (String) -> Unit,
    onVoiceAskQuestion: () -> Unit = {},
    onToggleReadAloudAnswer: (Int, String) -> Unit = { _, _ -> },
    onOpenCitedNote: (Long) -> Unit,
    onFilterByTag: (String) -> Unit,
    initialTab: InsightsTab = InsightsTab.DIGEST,
    modifier: Modifier = Modifier
) {
    var selectedTab by remember { mutableStateOf(initialTab) }
    var questionInput by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Insights & Ask",
                    style = MaterialTheme.typography.headlineMedium
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("close_insights_sheet_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Close insights",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                InsightsTab.entries.forEach { tab ->
                    val isSelected = tab == selectedTab
                    Surface(
                        onClick = { selectedTab = tab },
                        shape = RoundedCornerShape(11.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.surface else Color.Transparent,
                        shadowElevation = if (isSelected) 2.dp else 0.dp,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("insights_tab_${tab.name.lowercase()}")
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

            when (selectedTab) {
                InsightsTab.DIGEST -> {
                    if (insightsState.isDigestLoading) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(20.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(14.dp))
                                Text(
                                    text = "Synthesizing your walking rambles…",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                    } else if (insightsState.digestError != null) {
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Text(
                                    text = insightsState.digestError,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Button(onClick = onRefreshDigest) {
                                    Text("Try Again")
                                }
                            }
                        }
                    } else {
                        val digest = insightsState.digestResult
                        if (digest == null) {
                            Button(
                                onClick = onRefreshDigest,
                                enabled = notes.isNotEmpty(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("generate_digest_button")
                            ) {
                                Text("Generate Daily Digest")
                            }
                        } else {
                            Surface(
                                shape = MaterialTheme.shapes.medium,
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp)) {
                                    val isSpeakingDigest = readAloudState.isSpeaking && readAloudState.activeKey == "digest"
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "${digest.scopeLabel} · ${digest.engineLabel}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            IconButton(
                                                onClick = { onToggleReadAloudDigest(digest) },
                                                modifier = Modifier.testTag("read_aloud_digest_button")
                                            ) {
                                                Icon(
                                                    imageVector = if (isSpeakingDigest) Icons.Filled.StopCircle else Icons.AutoMirrored.Filled.VolumeUp,
                                                    contentDescription = if (isSpeakingDigest) "Stop reading digest" else "Read daily digest aloud",
                                                    tint = if (isSpeakingDigest) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = onRefreshDigest,
                                                modifier = Modifier.testTag("refresh_digest_button")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Filled.Refresh,
                                                    contentDescription = "Refresh daily digest",
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                    }

                                    Text(
                                        text = digest.headline,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = digest.summary,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f)
                                    )

                                    if (digest.themes.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(12.dp))
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            digest.themes.forEach { theme ->
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = MaterialTheme.colorScheme.secondaryContainer
                                                ) {
                                                    Text(
                                                        text = "#$theme",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    if (digest.topPriorities.isNotEmpty()) {
                                        Spacer(modifier = Modifier.height(14.dp))
                                        Text(
                                            text = "TOP PRIORITIES",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        Spacer(modifier = Modifier.height(6.dp))
                                        digest.topPriorities.forEachIndexed { idx, priority ->
                                            Text(
                                                text = "${idx + 1}. $priority",
                                                style = MaterialTheme.typography.bodyMedium,
                                                modifier = Modifier.padding(vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                InsightsTab.ASK -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        STARTER_QUESTIONS.forEach { starter ->
                            AssistChip(
                                onClick = { onAskQuestion(starter) },
                                label = { Text(starter) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = questionInput,
                            onValueChange = { questionInput = it },
                            placeholder = { Text("Ask anything or tap the mic…") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("ask_notes_input")
                        )
                        IconButton(
                            onClick = onVoiceAskQuestion,
                            enabled = !insightsState.isAskLoading,
                            modifier = Modifier.testTag("ask_notes_voice_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Mic,
                                contentDescription = "Ask by voice",
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }
                        IconButton(
                            onClick = {
                                if (questionInput.isNotBlank()) {
                                    onAskQuestion(questionInput)
                                    questionInput = ""
                                }
                            },
                            enabled = questionInput.isNotBlank() && !insightsState.isAskLoading,
                            modifier = Modifier.testTag("ask_notes_submit_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Send,
                                contentDescription = "Ask my notes",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    if (insightsState.isAskLoading) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(vertical = 6.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Searching across your voice notes…",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }

                    if (insightsState.askError != null) {
                        Text(
                            text = insightsState.askError,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }

                    insightsState.askHistory.forEachIndexed { idx, entry ->
                        val answerKey = "ask:$idx:${entry.question.hashCode()}"
                        val isSpeakingThis = readAloudState.isSpeaking && readAloudState.activeKey == answerKey
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(
                                        text = entry.question,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = { onToggleReadAloudAnswer(idx, entry.answer) },
                                        modifier = Modifier.testTag("ask_read_aloud_$idx")
                                    ) {
                                        Icon(
                                            imageVector = if (isSpeakingThis) Icons.Filled.StopCircle else Icons.AutoMirrored.Filled.VolumeUp,
                                            contentDescription = if (isSpeakingThis) "Stop reading answer" else "Read answer aloud",
                                            tint = if (isSpeakingThis) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = entry.answer,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                if (entry.citedNoteIds.isNotEmpty()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        entry.citedNoteIds.forEach { noteId ->
                                            val cited = notes.firstOrNull { it.id == noteId }
                                            if (cited != null) {
                                                AssistChip(
                                                    onClick = {
                                                        onOpenCitedNote(cited.id)
                                                        onDismiss()
                                                    },
                                                    label = { Text(cited.title) },
                                                    leadingIcon = {
                                                        Icon(
                                                            imageVector = Icons.Outlined.Description,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(15.dp)
                                                        )
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = entry.engineLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                InsightsTab.WEEKLY -> {
                    WeeklyStatsTabContent(
                        weeklyInsights = weeklyInsights,
                        onTagClick = { tag ->
                            onFilterByTag(tag)
                            onDismiss()
                        }
                    )
                }
            }
        }
}

@Composable
private fun WeeklyStatsTabContent(
    weeklyInsights: WeeklyInsightsData,
    onTagClick: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Speaking Streak Hero Card
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("weekly_streak_card")
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.LocalFireDepartment,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "${weeklyInsights.currentStreakDays}-day speaking streak",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = if (weeklyInsights.currentStreakDays > 0) {
                                "Keep walking & talking daily to grow your streak."
                            } else {
                                "Record or dictate one ramble today to start a streak."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "BEST",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${weeklyInsights.longestStreakDays}d",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // 2x2 Weekly KPI Grid
        val speakingLabel = formatSpeakingDuration(weeklyInsights.speakingDurationThisWeekMs)
        val completionPct = (weeklyInsights.taskCompletionRate * 100f).roundToInt()

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            WeeklyKpiCard(
                label = "Notes (7d)",
                value = weeklyInsights.notesThisWeek.toString(),
                subtitle = "${weeklyInsights.totalActiveNotes} active total",
                modifier = Modifier.weight(1f)
            )
            WeeklyKpiCard(
                label = "Speaking / Words",
                value = if (weeklyInsights.speakingDurationThisWeekMs > 0L) speakingLabel else "${weeklyInsights.totalWordsThisWeek}w",
                subtitle = if (weeklyInsights.speakingDurationThisWeekMs > 0L) {
                    "${weeklyInsights.totalWordsThisWeek} words captured"
                } else {
                    "typed & dictated"
                },
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            WeeklyKpiCard(
                label = "Tasks Done",
                value = "$completionPct%",
                subtitle = "${weeklyInsights.completedTasksCount} of ${weeklyInsights.totalTasksCount} tasks",
                modifier = Modifier.weight(1f)
            )
            WeeklyKpiCard(
                label = "Flagged Moments",
                value = weeklyInsights.bookmarksThisWeek.toString(),
                subtitle = "starred this week",
                modifier = Modifier.weight(1f)
            )
        }

        // 7-Day Activity Bar Chart
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("weekly_activity_chart")
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.BarChart,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Last 7 Days Activity",
                        style = MaterialTheme.typography.titleSmall
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))

                val maxCount = (weeklyInsights.dailyActivity.maxOfOrNull { it.noteCount } ?: 1).coerceAtLeast(1)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    weeklyInsights.dailyActivity.forEach { day ->
                        val ratio = if (day.noteCount == 0) 0.08f else (day.noteCount.toFloat() / maxCount.toFloat()).coerceIn(0.18f, 1f)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = if (day.noteCount > 0) day.noteCount.toString() else "·",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (day.isToday) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Box(
                                modifier = Modifier
                                    .height(74.dp)
                                    .fillMaxWidth(),
                                contentAlignment = Alignment.BottomCenter
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(22.dp)
                                        .height((70f * ratio).dp)
                                        .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp, bottomStart = 4.dp, bottomEnd = 4.dp))
                                        .background(
                                            when {
                                                day.noteCount == 0 -> MaterialTheme.colorScheme.surfaceVariant
                                                day.isToday -> MaterialTheme.colorScheme.primary
                                                else -> MaterialTheme.colorScheme.secondary
                                            }
                                        )
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = day.dayLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (day.isToday) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }
        }

        // Top Topic Trends (Tap any tag to filter Feed)
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("weekly_topic_trends_card")
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Tag,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Topic Trends (tap to filter)",
                        style = MaterialTheme.typography.titleSmall
                    )
                }

                if (weeklyInsights.topTopics.isEmpty()) {
                    Text(
                        text = "Record or tag a few notes to uncover your top themes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    weeklyInsights.topTopics.forEach { topic ->
                        Surface(
                            onClick = { onTagClick(topic.tag) },
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("topic_trend_${topic.tag.lowercase()}")
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "#${topic.tag}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${topic.count} ${if (topic.count == 1) "note" else "notes"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { topic.shareFraction },
                                    color = MaterialTheme.colorScheme.secondary,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                )
                            }
                        }
                    }
                }
            }
        }

        // Top Output Modes Strip
        if (weeklyInsights.topModes.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "MOST USED MODES",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    weeklyInsights.topModes.forEach { modeItem ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f)
                        ) {
                            Text(
                                text = "${modeItem.label} · ${modeItem.count}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WeeklyKpiCard(
    label: String,
    value: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun formatSpeakingDuration(durationMs: Long): String {
    val totalSec = (durationMs / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return when {
        mins >= 60L -> "${mins / 60L}h ${mins % 60L}m"
        mins > 0L -> "${mins}m ${secs}s"
        else -> "${secs}s"
    }
}

