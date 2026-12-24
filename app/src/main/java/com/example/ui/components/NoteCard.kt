package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Transform
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.FollowUpAction
import com.example.audio.PlaybackUiState
import com.example.audio.RecordingForegroundService
import com.example.data.local.CalendarActionPayload
import com.example.data.local.CustomOutputMode
import com.example.data.local.EmailActionPayload
import com.example.data.local.OutputMode
import com.example.data.local.PolishStatus
import com.example.data.local.RambleNoteEntity
import com.example.data.local.RambleNotebook
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NoteCard(
    note: RambleNoteEntity,
    customModes: List<CustomOutputMode>,
    playbackState: PlaybackUiState,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    isActiveDetail: Boolean = false,
    onToggleSelect: () -> Unit = {},
    onOpenDetail: () -> Unit,
    onTogglePlayAudio: () -> Unit,
    onSeekAudio: (Float) -> Unit,
    onCyclePlaybackSpeed: () -> Unit,
    onToggleTaskChecked: (Int) -> Unit,
    onAddToCalendar: (CalendarActionPayload) -> Unit,
    onDraftEmail: (EmailActionPayload) -> Unit,
    onCopyFormatted: () -> Unit,
    onShareMarkdown: () -> Unit,
    onReformat: (OutputMode) -> Unit,
    onReformatCustom: (CustomOutputMode) -> Unit,
    onFollowUpAction: (FollowUpAction) -> Unit,
    onRetryAiPolish: () -> Unit,
    onExternalAiEscapeHatch: () -> Unit,
    onOpenUnlockOptions: () -> Unit,
    onTagClick: (String) -> Unit,
    notebook: RambleNotebook? = null,
    onOpenQuoteCard: () -> Unit = {},
    onSeekToBookmark: (Long) -> Unit = {},
    onRestoreFromTrash: () -> Unit = {},
    onDeleteForever: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var expandedDrawer by remember(note.id) { mutableStateOf<CardDrawer>(CardDrawer.NONE) }

    val tasks = remember(note.tasksJson) { note.parseTasks() }
    val tags = remember(note.tagsJson) { note.parseTags() }
    val bookmarks = remember(note.bookmarksJson) { note.parseBookmarksMs() }
    val checkedIndices = remember(note.checkedTasksJson) { note.parseCheckedIndices() }
    val calendarPayload = remember(note.calendarJson) { note.parseCalendarAction() }
    val emailPayload = remember(note.emailJson) { note.parseEmailAction() }

    val isDegraded = note.status == PolishStatus.QUOTA_EXCEEDED_LOCAL ||
        note.status == PolishStatus.QUEUED_RETRY ||
        note.status == PolishStatus.RAW_LOCAL

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .combinedClickable(
                onClick = {
                    if (isSelectionMode) onToggleSelect() else onOpenDetail()
                },
                onLongClick = { onToggleSelect() }
            )
            .testTag("note_card_${note.id}"),
        shape = MaterialTheme.shapes.medium,
        color = if (isSelected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        tonalElevation = if (isSelected || note.isPinned || isActiveDetail) 2.dp else 1.dp,
        border = BorderStroke(
            width = if (isSelected || isActiveDetail) 2.dp else 1.dp,
            color = when {
                isSelected -> MaterialTheme.colorScheme.primary
                isActiveDetail -> MaterialTheme.colorScheme.secondary
                note.isPinned -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.55f)
                isDegraded -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f)
                else -> MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            // Row 1: Selection Check / Pinned + Mode Pill + Notebook + Timestamp
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (isSelectionMode) {
                        Icon(
                            imageVector = if (isSelected) Icons.Filled.CheckCircle else Icons.Filled.RadioButtonUnchecked,
                            contentDescription = if (isSelected) "Selected for merge" else "Tap to select for merge",
                            tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    if (note.isPinned) {
                        Icon(
                            imageVector = Icons.Filled.PushPin,
                            contentDescription = "Pinned note",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = note.modeDisplayLabel.uppercase(Locale.US),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    if (notebook != null) {
                        val accent = notebookAccentColor(notebook.color)
                        Surface(
                            color = accent.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.weight(1f, fill = false)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(accent)
                                )
                                Text(
                                    text = notebook.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                    text = formatTimestamp(note.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Editorial Title
            Text(
                text = note.title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            // Status, Attachments & AI Auto-Tags Row (wraps cleanly on narrow screens)
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                StatusBadge(status = note.status)

                if (!note.photoFilePath.isNullOrBlank()) {
                    Icon(
                        imageVector = Icons.Filled.Image,
                        contentDescription = "Photo context attached",
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(16.dp)
                    )
                }

                if (bookmarks.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Bookmark,
                                contentDescription = "${bookmarks.size} flagged highlights",
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(12.dp)
                            )
                            Text(
                                text = bookmarks.size.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }

                tags.forEach { tag ->
                    Surface(
                        onClick = { onTagClick(tag) },
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
                    ) {
                        Text(
                            text = "#$tag",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Optional Local Audio Playback Strip with Scrubber & 1x/1.5x/2x Speed Toggle
            if (!note.audioFilePath.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                AudioPlaybackBar(
                    noteId = note.id,
                    durationMs = note.durationMs,
                    sizeBytes = note.audioSizeBytes,
                    playbackState = playbackState,
                    onTogglePlay = onTogglePlayAudio,
                    onSeek = onSeekAudio,
                    onCycleSpeed = onCyclePlaybackSpeed,
                    bookmarkMarkersMs = bookmarks
                )
                if (bookmarks.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        bookmarks.forEachIndexed { idx, markMs ->
                            Surface(
                                onClick = { onSeekToBookmark(markMs) },
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                                modifier = Modifier.testTag("flag_jump_chip_${note.id}_$idx")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.Bookmark,
                                        contentDescription = "Jump to flagged moment ${com.example.audio.RecordingForegroundService.formatDuration(markMs)}",
                                        tint = MaterialTheme.colorScheme.secondary,
                                        modifier = Modifier.size(13.dp)
                                    )
                                    Text(
                                        text = com.example.audio.RecordingForegroundService.formatDuration(markMs),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Main Content: Interactive Tasks or Formatted Body
            if (note.mode == OutputMode.TASKS && tasks.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    tasks.take(5).forEachIndexed { idx, task ->
                        val isDone = idx in checkedIndices
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onToggleTaskChecked(idx) }
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isDone) Icons.Filled.CheckBox else Icons.Filled.CheckBoxOutlineBlank,
                                contentDescription = if (isDone) "Mark task incomplete" else "Mark task complete",
                                tint = if (isDone) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = task,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isDone) {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                textDecoration = if (isDone) TextDecoration.LineThrough else TextDecoration.None
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = note.formattedBody.ifBlank { note.rawTranscript },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.9f),
                    maxLines = 6,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Graceful Quota / Offline / Error Notice Banner inside Card
            if (isDegraded && note.statusDetail.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = note.statusDetail,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AssistChip(
                                onClick = onExternalAiEscapeHatch,
                                label = { Text(stringResource(R.string.action_copy_prompt)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("escape_hatch_chip_${note.id}")
                            )
                            AssistChip(
                                onClick = onRetryAiPolish,
                                label = { Text(stringResource(R.string.action_retry_ai)) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                },
                                modifier = Modifier.testTag("retry_ai_chip_${note.id}")
                            )
                            if (note.status == PolishStatus.QUOTA_EXCEEDED_LOCAL) {
                                AssistChip(
                                    onClick = onOpenUnlockOptions,
                                    label = { Text(stringResource(R.string.action_upgrade)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Outlined.Key,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    },
                                    modifier = Modifier.testTag("unlock_options_chip_${note.id}")
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
            Spacer(modifier = Modifier.height(8.dp))

            if (note.isTrashed) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onRestoreFromTrash,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("restore_note_button_${note.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.RestoreFromTrash,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Restore")
                    }
                    OutlinedButton(
                        onClick = onDeleteForever,
                        colors = ButtonDefaults.outlinedButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("delete_forever_button_${note.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteForever,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Delete Forever")
                    }
                }
            } else {
                // One-Tap Native Android Action Chips Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (calendarPayload != null) {
                        AssistChip(
                            onClick = { onAddToCalendar(calendarPayload) },
                            label = { Text(stringResource(R.string.action_calendar)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.CalendarMonth,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                labelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                leadingIconContentColor = MaterialTheme.colorScheme.secondary
                            ),
                            border = null,
                            modifier = Modifier.testTag("action_calendar_${note.id}")
                        )
                    }

                    if (emailPayload != null) {
                        AssistChip(
                            onClick = { onDraftEmail(emailPayload) },
                            label = { Text(stringResource(R.string.action_email)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Email,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                labelColor = MaterialTheme.colorScheme.onSecondaryContainer,
                                leadingIconContentColor = MaterialTheme.colorScheme.secondary
                            ),
                            border = null,
                            modifier = Modifier.testTag("action_email_${note.id}")
                        )
                    }

                    AssistChip(
                        onClick = {
                            expandedDrawer = if (expandedDrawer == CardDrawer.FOLLOW_UP) CardDrawer.NONE else CardDrawer.FOLLOW_UP
                        },
                        label = { Text(stringResource(R.string.action_refine)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Tune,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier.testTag("action_refine_${note.id}")
                    )

                    AssistChip(
                        onClick = {
                            expandedDrawer = if (expandedDrawer == CardDrawer.REFORMAT) CardDrawer.NONE else CardDrawer.REFORMAT
                        },
                        label = { Text(stringResource(R.string.action_reformat)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Outlined.Transform,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier.testTag("action_reformat_${note.id}")
                    )

                    AssistChip(
                        onClick = onCopyFormatted,
                        label = { Text(stringResource(R.string.action_copy)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier.testTag("action_copy_${note.id}")
                    )

                    AssistChip(
                        onClick = onShareMarkdown,
                        label = { Text(stringResource(R.string.action_share_md)) },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Share,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier.testTag("action_share_${note.id}")
                    )

                    AssistChip(
                        onClick = onOpenQuoteCard,
                        label = { Text("Quote Card") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Filled.FormatQuote,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier.testTag("action_quote_card_${note.id}")
                    )
                }
            }

            // Expandable Smart Follow-Up Actions drawer
            AnimatedVisibility(
                visible = expandedDrawer == CardDrawer.FOLLOW_UP,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    Text(
                        text = "Quick tweaks:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FollowUpAction.entries.forEach { action ->
                            AssistChip(
                                onClick = {
                                    expandedDrawer = CardDrawer.NONE
                                    onFollowUpAction(action)
                                },
                                label = { Text(action.label) },
                                modifier = Modifier.testTag("followup_${action.name.lowercase()}_${note.id}")
                            )
                        }
                    }
                }
            }

            // Expandable 1-tap Re-format mode bar without re-recording
            AnimatedVisibility(
                visible = expandedDrawer == CardDrawer.REFORMAT,
                enter = expandVertically(),
                exit = shrinkVertically()
            ) {
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    Text(
                        text = "Switch format:",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutputMode.entries.forEach { mode ->
                            FilterChip(
                                selected = !note.isCustomMode && mode == note.mode,
                                onClick = {
                                    expandedDrawer = CardDrawer.NONE
                                    onReformat(mode)
                                },
                                label = { Text(mode.label) }
                            )
                        }
                        customModes.forEach { custom ->
                            FilterChip(
                                selected = note.customModeId == custom.id,
                                onClick = {
                                    expandedDrawer = CardDrawer.NONE
                                    onReformatCustom(custom)
                                },
                                label = { Text(custom.name) }
                            )
                        }
                    }
                }
            }
        }
    }
}

private enum class CardDrawer {
    NONE,
    FOLLOW_UP,
    REFORMAT
}

@Composable
private fun StatusBadge(status: PolishStatus) {
    when (status) {
        PolishStatus.PROCESSING -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .background(
                        MaterialTheme.colorScheme.primaryContainer,
                        RoundedCornerShape(8.dp)
                    )
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(11.dp),
                    strokeWidth = 1.8.dp,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Polishing…",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }

        PolishStatus.POLISHED_CLOUD,
        PolishStatus.POLISHED_BYOK -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .background(
                        MaterialTheme.colorScheme.secondaryContainer,
                        RoundedCornerShape(8.dp)
                    )
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.AutoAwesome,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = if (status == PolishStatus.POLISHED_BYOK) "Own Key AI" else "AI Polished",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }

        PolishStatus.QUEUED_RETRY -> {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .background(
                        MaterialTheme.colorScheme.tertiaryContainer,
                        RoundedCornerShape(8.dp)
                    )
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Schedule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = "Waiting for Internet",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
        }

        PolishStatus.QUOTA_EXCEEDED_LOCAL,
        PolishStatus.RAW_LOCAL -> {
            Box(
                modifier = Modifier
                    .background(
                        MaterialTheme.colorScheme.tertiaryContainer,
                        RoundedCornerShape(8.dp)
                    )
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = if (status == PolishStatus.QUOTA_EXCEEDED_LOCAL) {
                        "Saved Offline"
                    } else {
                        "Saved (Basic)"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
            }
        }
    }
}

private fun formatTimestamp(millis: Long): String {
    val formatter = SimpleDateFormat("MMM d · h:mm a", Locale.getDefault())
    return formatter.format(Date(millis))
}
