package com.example.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.RestoreFromTrash
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.Tag
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.FollowUpAction
import com.example.audio.PlaybackUiState
import com.example.audio.ReadAloudUiState
import com.example.audio.RecordingForegroundService
import com.example.data.RelatedNoteSuggestion
import com.example.data.local.CalendarActionPayload
import com.example.data.local.EmailActionPayload
import com.example.data.local.RambleNoteEntity
import com.example.data.local.RambleNotebook
import com.example.data.local.TaskPriority
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private val SUGGESTED_TAGS = listOf("Work", "Personal", "Ideas", "Errands", "Health", "Finance", "Meeting")
private val QUICK_DUE_HINTS = listOf("Today", "Tomorrow", "This week")
private val SPEAKER_LABEL_REGEX = Regex("(?m)^[A-Za-z][A-Za-z0-9 ]{1,20}:\\s")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoteDetailSheet(
    note: RambleNoteEntity,
    notebooks: List<RambleNotebook>,
    relatedNotes: List<RelatedNoteSuggestion>,
    playbackState: PlaybackUiState,
    readAloudState: ReadAloudUiState,
    onDismiss: () -> Unit,
    onSaveEdits: (String, String) -> Unit,
    onUpdateTags: (List<String>) -> Unit,
    onAssignNotebook: (String?) -> Unit,
    onOpenQuoteCard: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleArchive: () -> Unit,
    onDelete: () -> Unit,
    onRestoreFromTrash: () -> Unit,
    onDeleteForever: () -> Unit,
    onToggleReadAloud: () -> Unit,
    onExportPdf: () -> Unit,
    onTogglePlayAudio: () -> Unit,
    onSeekAudio: (Float) -> Unit,
    onSeekToBookmark: (Long) -> Unit,
    onCyclePlaybackSpeed: () -> Unit,
    onRemoveAudioOnly: () -> Unit,
    onAppendVoiceFollowUp: () -> Unit,
    onAttachPhoto: () -> Unit,
    onRemovePhoto: () -> Unit,
    onReanalyzeWithPhoto: () -> Unit,
    onApplyFollowUp: (String) -> Unit,
    onToggleTaskChecked: (Int) -> Unit,
    onAddTaskToNote: (String, TaskPriority, String) -> Unit,
    onDeleteTask: (Int) -> Unit,
    onScheduleTaskToCalendar: (String, String) -> Unit,
    onOpenRelatedNote: (Long) -> Unit,
    onAddToCalendar: (CalendarActionPayload) -> Unit,
    onDraftEmail: (EmailActionPayload) -> Unit,
    onExternalAiEscapeHatch: () -> Unit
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
        NoteDetailContent(
            note = note,
            notebooks = notebooks,
            relatedNotes = relatedNotes,
            playbackState = playbackState,
            readAloudState = readAloudState,
            isEmbeddedPane = false,
            onDismiss = onDismiss,
            onSaveEdits = onSaveEdits,
            onUpdateTags = onUpdateTags,
            onAssignNotebook = onAssignNotebook,
            onOpenQuoteCard = onOpenQuoteCard,
            onTogglePin = onTogglePin,
            onToggleArchive = onToggleArchive,
            onDelete = onDelete,
            onRestoreFromTrash = onRestoreFromTrash,
            onDeleteForever = onDeleteForever,
            onToggleReadAloud = onToggleReadAloud,
            onExportPdf = onExportPdf,
            onTogglePlayAudio = onTogglePlayAudio,
            onSeekAudio = onSeekAudio,
            onSeekToBookmark = onSeekToBookmark,
            onCyclePlaybackSpeed = onCyclePlaybackSpeed,
            onRemoveAudioOnly = onRemoveAudioOnly,
            onAppendVoiceFollowUp = onAppendVoiceFollowUp,
            onAttachPhoto = onAttachPhoto,
            onRemovePhoto = onRemovePhoto,
            onReanalyzeWithPhoto = onReanalyzeWithPhoto,
            onApplyFollowUp = onApplyFollowUp,
            onToggleTaskChecked = onToggleTaskChecked,
            onAddTaskToNote = onAddTaskToNote,
            onDeleteTask = onDeleteTask,
            onScheduleTaskToCalendar = onScheduleTaskToCalendar,
            onOpenRelatedNote = onOpenRelatedNote,
            onAddToCalendar = onAddToCalendar,
            onDraftEmail = onDraftEmail,
            onExternalAiEscapeHatch = onExternalAiEscapeHatch
        )
    }
}

@Composable
fun NoteDetailContent(
    note: RambleNoteEntity,
    notebooks: List<RambleNotebook>,
    relatedNotes: List<RelatedNoteSuggestion>,
    playbackState: PlaybackUiState,
    readAloudState: ReadAloudUiState,
    isEmbeddedPane: Boolean,
    onDismiss: () -> Unit,
    onSaveEdits: (String, String) -> Unit,
    onUpdateTags: (List<String>) -> Unit,
    onAssignNotebook: (String?) -> Unit,
    onOpenQuoteCard: () -> Unit,
    onTogglePin: () -> Unit,
    onToggleArchive: () -> Unit,
    onDelete: () -> Unit,
    onRestoreFromTrash: () -> Unit,
    onDeleteForever: () -> Unit,
    onToggleReadAloud: () -> Unit,
    onExportPdf: () -> Unit,
    onTogglePlayAudio: () -> Unit,
    onSeekAudio: (Float) -> Unit,
    onSeekToBookmark: (Long) -> Unit,
    onCyclePlaybackSpeed: () -> Unit,
    onRemoveAudioOnly: () -> Unit,
    onAppendVoiceFollowUp: () -> Unit,
    onAttachPhoto: () -> Unit,
    onRemovePhoto: () -> Unit,
    onReanalyzeWithPhoto: () -> Unit,
    onApplyFollowUp: (String) -> Unit,
    onToggleTaskChecked: (Int) -> Unit,
    onAddTaskToNote: (String, TaskPriority, String) -> Unit,
    onDeleteTask: (Int) -> Unit,
    onScheduleTaskToCalendar: (String, String) -> Unit,
    onOpenRelatedNote: (Long) -> Unit,
    onAddToCalendar: (CalendarActionPayload) -> Unit,
    onDraftEmail: (EmailActionPayload) -> Unit,
    onExternalAiEscapeHatch: () -> Unit,
    modifier: Modifier = Modifier
) {
    var editedTitle by remember(note.id, note.title) { mutableStateOf(note.title) }
    var editedTranscript by remember(note.id, note.rawTranscript) { mutableStateOf(note.rawTranscript) }
    var customFollowUp by remember(note.id) { mutableStateOf("") }
    var newTagInput by remember(note.id) { mutableStateOf("") }
    var newTaskInput by remember(note.id) { mutableStateOf("") }
    var newTaskPriority by remember(note.id) { mutableStateOf(TaskPriority.MEDIUM) }
    var newTaskDueHint by remember(note.id) { mutableStateOf("") }

    val calendarPayload = remember(note.calendarJson) { note.parseCalendarAction() }
    val emailPayload = remember(note.emailJson) { note.parseEmailAction() }
    val bullets = remember(note.bulletsJson) { note.parseBullets() }
    val tasks = remember(note.tasksJson) { note.parseTasks() }
    val checkedIndices = remember(note.checkedTasksJson) { note.parseCheckedIndices() }
    val taskMetaMap = remember(note.taskMetaJson) { note.parseTaskMetaMap() }
    val tags = remember(note.tagsJson) { note.parseTags() }
    val bookmarks = remember(note.bookmarksJson) { note.parseBookmarksMs() }
    val hasSpeakerLabels = remember(note.rawTranscript) {
        SPEAKER_LABEL_REGEX.containsMatchIn(note.rawTranscript)
    }
    val isSpeakingThisNote = readAloudState.isSpeaking && readAloudState.activeKey == "note:${note.id}"

    val photoBitmap by produceState<ImageBitmap?>(initialValue = null, key1 = note.photoFilePath) {
        val path = note.photoFilePath
        value = if (path.isNullOrBlank()) {
            null
        } else {
            withContext(Dispatchers.IO) {
                runCatching {
                    val file = File(path)
                    if (!file.exists()) return@runCatching null
                    val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                    BitmapFactory.decodeFile(file.absolutePath, opts)?.asImageBitmap()
                }.getOrNull()
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = if (isEmbeddedPane) 16.dp else 0.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (note.isTrashed) "Recently Deleted" else "Voice Note Details",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!note.isTrashed) {
                        IconButton(
                            onClick = onTogglePin,
                            modifier = Modifier.testTag("detail_pin_button")
                        ) {
                            Icon(
                                imageVector = if (note.isPinned) Icons.Filled.PushPin else Icons.Outlined.PushPin,
                                contentDescription = if (note.isPinned) "Unpin note" else "Pin note",
                                tint = if (note.isPinned) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = {
                                onToggleArchive()
                                onDismiss()
                            },
                            modifier = Modifier.testTag("detail_archive_button")
                        ) {
                            Icon(
                                imageVector = if (note.isArchived) Icons.Filled.Unarchive else Icons.Filled.Archive,
                                contentDescription = if (note.isArchived) "Restore from archive" else "Archive note",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onDelete,
                            modifier = Modifier.testTag("delete_note_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteOutline,
                                contentDescription = "Move voice note to Recently Deleted",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                    if (!isEmbeddedPane) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("close_note_detail_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Close note details",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Trash Recovery Banner
            if (note.isTrashed) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("detail_trash_banner")
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "This note is in Recently Deleted and will auto-remove after 30 days.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    onRestoreFromTrash()
                                    if (!isEmbeddedPane) onDismiss()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("detail_restore_trash_button")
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
                                    .testTag("detail_delete_forever_button")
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
                    }
                }
            }

            if (!note.modelUsed.isNullOrBlank() || hasSpeakerLabels) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!note.modelUsed.isNullOrBlank()) {
                        Text(
                            text = "Formatted as ${note.modeDisplayLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }
                    if (hasSpeakerLabels) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Groups,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(13.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Speaker Labels",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                }
            }

            // Read Aloud & Styled PDF Export Quick Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                FilledTonalButton(
                    onClick = onToggleReadAloud,
                    colors = if (isSpeakingThisNote) {
                        ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    } else {
                        ButtonDefaults.filledTonalButtonColors()
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("read_aloud_note_button")
                ) {
                    Icon(
                        imageVector = if (isSpeakingThisNote) Icons.Filled.StopCircle else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isSpeakingThisNote) "Stop Reading" else "Read Aloud")
                }

                OutlinedButton(
                    onClick = onExportPdf,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("export_note_pdf_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.PictureAsPdf,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Export PDF")
                }
            }

            OutlinedButton(
                onClick = onOpenQuoteCard,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("open_quote_card_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.FormatQuote,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Share Visual Quote Card")
            }

            // Voice Follow-Up & Photo Context Actions
            if (!note.isTrashed) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = onAppendVoiceFollowUp,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("append_voice_followup_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Mic,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add Voice")
                    }

                    OutlinedButton(
                        onClick = onAttachPhoto,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("attach_photo_context_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AddAPhoto,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (note.photoFilePath != null) "Change Photo" else "Attach Photo")
                    }
                }
            }

            // Attached Photo Context Preview Card
            val attachedPhoto = photoBitmap
            if (attachedPhoto != null) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("attached_photo_card")
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Image(
                                bitmap = attachedPhoto,
                                contentDescription = "Attached note reference photo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(170.dp)
                                    .clip(RoundedCornerShape(12.dp))
                            )
                            if (!note.isTrashed) {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(8.dp)
                                ) {
                                    IconButton(
                                        onClick = onRemovePhoto,
                                        modifier = Modifier.testTag("remove_photo_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Close,
                                            contentDescription = "Remove attached photo",
                                            tint = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Visual context attached",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (!note.isTrashed) {
                                TextButton(
                                    onClick = onReanalyzeWithPhoto,
                                    modifier = Modifier.testTag("reanalyze_photo_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Analyze Photo + Note")
                                }
                            }
                        }
                    }
                }
            }

            if (!note.audioFilePath.isNullOrBlank()) {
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
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Flagged Moments (tap to jump)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            bookmarks.forEachIndexed { idx, markMs ->
                                AssistChip(
                                    onClick = { onSeekToBookmark(markMs) },
                                    label = { Text(RecordingForegroundService.formatDuration(markMs)) },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.Bookmark,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    },
                                    modifier = Modifier.testTag("bookmark_chip_$idx")
                                )
                            }
                        }
                    }
                }
                if (!note.isTrashed) {
                    val kb = (note.audioSizeBytes / 1024L).coerceAtLeast(1L)
                    OutlinedButton(
                        onClick = onRemoveAudioOnly,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delete_audio_only_button")
                    ) {
                        Text("Remove Recording ($kb KB) — Keep Text & Tasks")
                    }
                }
            } else if (bookmarks.isNotEmpty()) {
                Text(
                    text = "Flagged moments: ${bookmarks.joinToString(" · ") { RecordingForegroundService.formatDuration(it) }}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Workspace / Notebook Assignment Row
            if (notebooks.isNotEmpty() && !note.isTrashed) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("detail_notebook_row")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.FolderOpen,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Workspace",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = note.notebookId == null,
                                onClick = { onAssignNotebook(null) },
                                label = { Text("None") },
                                modifier = Modifier.testTag("detail_notebook_chip_none")
                            )
                            notebooks.forEach { nb ->
                                val accent = notebookAccentColor(nb.color)
                                FilterChip(
                                    selected = note.notebookId == nb.id,
                                    onClick = { onAssignNotebook(nb.id) },
                                    label = { Text(nb.name) },
                                    leadingIcon = {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(accent)
                                        )
                                    },
                                    modifier = Modifier.testTag("detail_notebook_chip_${nb.id}")
                                )
                            }
                        }
                    }
                }
            }

            // Manual Tag Editor Card
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tag_editor_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Tag,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Tags",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }

                    if (tags.isNotEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            tags.forEach { tag ->
                                InputChip(
                                    selected = true,
                                    enabled = !note.isTrashed,
                                    onClick = {
                                        if (!note.isTrashed) {
                                            onUpdateTags(tags.filterNot { it.equals(tag, ignoreCase = true) })
                                        }
                                    },
                                    label = { Text("#$tag") },
                                    trailingIcon = if (!note.isTrashed) {
                                        {
                                            Icon(
                                                imageVector = Icons.Filled.Close,
                                                contentDescription = "Remove tag $tag",
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    } else {
                                        null
                                    },
                                    modifier = Modifier.testTag("remove_tag_chip_${tag.lowercase()}")
                                )
                            }
                        }
                    } else {
                        Text(
                            text = if (note.isTrashed) {
                                "No tags on this note."
                            } else {
                                "No tags yet — add a custom tag or pick a suggestion below."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (!note.isTrashed) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = newTagInput,
                                onValueChange = { newTagInput = it },
                                placeholder = { Text("Add custom tag…") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("add_tag_input")
                            )
                            IconButton(
                                onClick = {
                                    val cleaned = newTagInput.replace("#", "").trim()
                                    if (cleaned.isNotBlank()) {
                                        onUpdateTags(tags + cleaned)
                                        newTagInput = ""
                                    }
                                },
                                enabled = newTagInput.replace("#", "").isNotBlank(),
                                modifier = Modifier.testTag("add_tag_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = "Add tag",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        val remainingSuggestions = SUGGESTED_TAGS.filter { suggestion ->
                            tags.none { it.equals(suggestion, ignoreCase = true) }
                        }
                        if (remainingSuggestions.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                remainingSuggestions.forEach { suggestion ->
                                    AssistChip(
                                        onClick = { onUpdateTags(tags + suggestion) },
                                        label = { Text("+ #$suggestion") },
                                        modifier = Modifier.testTag("suggest_tag_${suggestion.lowercase()}")
                                    )
                                }
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = editedTitle,
                onValueChange = { if (!note.isTrashed) editedTitle = it },
                readOnly = note.isTrashed,
                label = { Text("Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )

            // Formatted output box
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Polished Output (${note.modeDisplayLabel})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    SelectionContainer {
                        Text(
                            text = note.formattedBody,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }
            }

            // Interactive Task Checklist & Inline Task Composer
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("detail_tasks_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val doneCount = checkedIndices.count { it in tasks.indices }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Checklist,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Action Checklist",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        if (tasks.isNotEmpty()) {
                            Text(
                                text = "$doneCount / ${tasks.size} done",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (doneCount == tasks.size) {
                                    MaterialTheme.colorScheme.secondary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }

                    if (tasks.isEmpty()) {
                        Text(
                            text = "No action items on this note yet — add one below to track it in your Tasks inbox.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        tasks.forEachIndexed { idx, taskText ->
                            val isChecked = idx in checkedIndices
                            val meta = taskMetaMap[idx]
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("detail_task_row_$idx"),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = isChecked,
                                    enabled = !note.isTrashed,
                                    onCheckedChange = {
                                        if (!note.isTrashed) onToggleTaskChecked(idx)
                                    },
                                    modifier = Modifier.testTag("detail_task_checkbox_$idx")
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = taskText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        textDecoration = if (isChecked) TextDecoration.LineThrough else TextDecoration.None,
                                        color = if (isChecked) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                    val priority = meta?.priority ?: TaskPriority.MEDIUM
                                    val dueHint = meta?.dueHint.orEmpty()
                                    val hasPriorityBadge = priority != TaskPriority.MEDIUM
                                    val hasDueBadge = dueHint.isNotBlank()
                                    if (hasPriorityBadge || hasDueBadge) {
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            if (hasPriorityBadge) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = if (priority == TaskPriority.HIGH) {
                                                        MaterialTheme.colorScheme.errorContainer
                                                    } else {
                                                        MaterialTheme.colorScheme.surfaceVariant
                                                    }
                                                ) {
                                                    Text(
                                                        text = priority.label.uppercase(),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (priority == TaskPriority.HIGH) {
                                                            MaterialTheme.colorScheme.onErrorContainer
                                                        } else {
                                                            MaterialTheme.colorScheme.onSurfaceVariant
                                                        },
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                            if (hasDueBadge) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = MaterialTheme.colorScheme.secondaryContainer
                                                ) {
                                                    Text(
                                                        text = dueHint,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                                if (!note.isTrashed) {
                                    IconButton(
                                        onClick = { onScheduleTaskToCalendar(taskText, meta?.dueHint.orEmpty()) },
                                        modifier = Modifier.testTag("detail_task_calendar_$idx")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.CalendarMonth,
                                            contentDescription = "Add task to calendar",
                                            tint = MaterialTheme.colorScheme.secondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onDeleteTask(idx) },
                                        modifier = Modifier.testTag("detail_task_delete_$idx")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.DeleteOutline,
                                            contentDescription = "Delete task",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (!note.isTrashed) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = newTaskInput,
                                onValueChange = { newTaskInput = it },
                                placeholder = { Text("Add task to this note…") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("detail_add_task_input")
                            )
                            IconButton(
                                onClick = {
                                    val trimmed = newTaskInput.trim()
                                    if (trimmed.isNotBlank()) {
                                        onAddTaskToNote(trimmed, newTaskPriority, newTaskDueHint)
                                        newTaskInput = ""
                                        newTaskPriority = TaskPriority.MEDIUM
                                        newTaskDueHint = ""
                                    }
                                },
                                enabled = newTaskInput.isNotBlank(),
                                modifier = Modifier.testTag("detail_add_task_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Add,
                                    contentDescription = "Add task to note",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            TaskPriority.entries.forEach { prio ->
                                FilterChip(
                                    selected = newTaskPriority == prio,
                                    onClick = { newTaskPriority = prio },
                                    label = { Text(prio.label) },
                                    modifier = Modifier.testTag("detail_task_prio_${prio.key}")
                                )
                            }
                            QUICK_DUE_HINTS.forEach { hint ->
                                FilterChip(
                                    selected = newTaskDueHint == hint,
                                    onClick = {
                                        newTaskDueHint = if (newTaskDueHint == hint) "" else hint
                                    },
                                    label = { Text(hint) },
                                    modifier = Modifier.testTag("detail_task_due_${hint.lowercase().replace(" ", "_")}")
                                )
                            }
                        }
                    }
                }
            }

            // Smart Follow-Up Actions Card
            if (!note.isTrashed) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Smart Follow-Up Actions",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FollowUpAction.entries.forEach { action ->
                                AssistChip(
                                    onClick = { onApplyFollowUp(action.instruction) },
                                    label = { Text(action.label) },
                                    modifier = Modifier.testTag("detail_followup_${action.name.lowercase()}")
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = customFollowUp,
                                onValueChange = { customFollowUp = it },
                                placeholder = { Text("Ask AI: e.g., translate to Spanish, turn into agenda…") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("custom_followup_input")
                            )
                            IconButton(
                                onClick = {
                                    if (customFollowUp.isNotBlank()) {
                                        onApplyFollowUp(customFollowUp.trim())
                                        customFollowUp = ""
                                    }
                                },
                                enabled = customFollowUp.isNotBlank(),
                                modifier = Modifier.testTag("submit_custom_followup_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Send,
                                    contentDescription = "Apply follow-up refinement",
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            if (bullets.isNotEmpty()) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Key Takeaways",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        bullets.forEach { bullet ->
                            Text(
                                text = "• $bullet",
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            if (calendarPayload != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Detected Event: ${calendarPayload.title}",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "${calendarPayload.dateHint} ${calendarPayload.timeHint} · ${calendarPayload.durationMinutes} min",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        Button(onClick = { onAddToCalendar(calendarPayload) }) {
                            Icon(
                                imageVector = Icons.Filled.CalendarMonth,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Calendar")
                        }
                    }
                }
            }

            if (emailPayload != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Email Draft: ${emailPayload.subject}",
                                style = MaterialTheme.typography.titleSmall
                            )
                            if (emailPayload.recipient.isNotBlank()) {
                                Text(
                                    text = "To: ${emailPayload.recipient}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        Button(onClick = { onDraftEmail(emailPayload) }) {
                            Icon(
                                imageVector = Icons.Filled.Email,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Draft")
                        }
                    }
                }
            }

            if (relatedNotes.isNotEmpty()) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("detail_related_notes_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Filled.Hub,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(17.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Related Notes",
                                style = MaterialTheme.typography.titleSmall
                            )
                        }
                        relatedNotes.forEach { suggestion ->
                            Surface(
                                onClick = { onOpenRelatedNote(suggestion.note.id) },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("related_note_item_${suggestion.note.id}")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = suggestion.note.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = suggestion.reason,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                                        contentDescription = "Open related note ${suggestion.note.title}",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            OutlinedTextField(
                value = editedTranscript,
                onValueChange = { if (!note.isTrashed) editedTranscript = it },
                readOnly = note.isTrashed,
                label = { Text(if (note.isTrashed) "Raw Transcript (Read-only)" else "Raw Transcript (Editable)") },
                minLines = 3,
                maxLines = 8,
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onExternalAiEscapeHatch,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("External AI")
                }

                if (!note.isTrashed) {
                    Button(
                        onClick = {
                            onSaveEdits(editedTitle, editedTranscript)
                            if (!isEmbeddedPane) onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("save_note_edits_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Save,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Save Changes")
                    }
                }
            }
    }
}
