package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ai.GuidedWalkPrompt
import com.example.audio.RecordingForegroundService
import com.example.audio.RecordingPhase
import com.example.audio.RecordingUiState
import com.example.data.local.CustomOutputMode
import com.example.data.local.OutputMode

@Composable
fun RecordDock(
    selectedMode: OutputMode,
    selectedCustomModeId: String?,
    customModes: List<CustomOutputMode>,
    activeModeLabel: String,
    recordingState: RecordingUiState,
    isOutOfCredits: Boolean,
    speakerLabelsEnabled: Boolean,
    appendTargetNoteTitle: String? = null,
    activeGuidedPrompt: GuidedWalkPrompt? = null,
    onOpenGuidedPrompts: () -> Unit = {},
    onClearGuidedPrompt: () -> Unit = {},
    onSelectMode: (OutputMode) -> Unit,
    onSelectCustomMode: (String) -> Unit,
    onOpenCreateCustomMode: () -> Unit,
    onToggleSpeakerLabels: (Boolean) -> Unit,
    onOpenWalkMode: () -> Unit,
    onStartRecord: () -> Unit,
    onPauseRecord: () -> Unit,
    onResumeRecord: () -> Unit,
    onDropBookmark: () -> Unit,
    onStopRecord: () -> Unit,
    onCancelRecord: () -> Unit,
    onStartFreeDictation: () -> Unit,
    onOpenTypedRamble: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        shadowElevation = 10.dp,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(top = 12.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Built-in + Pinned Custom Mode Pills + "+ Custom" shortcut
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutputMode.entries.forEach { mode ->
                    val selected = selectedCustomModeId == null && mode == selectedMode
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectMode(mode) },
                        label = {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.onSurface,
                            selectedLabelColor = MaterialTheme.colorScheme.surface,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = MaterialTheme.colorScheme.outlineVariant,
                            selectedBorderColor = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier.testTag("mode_pill_${mode.key}")
                    )
                }

                customModes.forEach { custom ->
                    val selected = selectedCustomModeId == custom.id
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectCustomMode(custom.id) },
                        label = {
                            Text(
                                text = custom.name,
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.secondary,
                            selectedLabelColor = MaterialTheme.colorScheme.onSecondary,
                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f),
                            selectedBorderColor = MaterialTheme.colorScheme.secondary
                        ),
                        modifier = Modifier.testTag("custom_mode_pill_${custom.id}")
                    )
                }

                AssistChip(
                    onClick = onOpenCreateCustomMode,
                    label = { Text(stringResource(R.string.record_custom)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("add_custom_mode_pill")
                )

                FilterChip(
                    selected = speakerLabelsEnabled,
                    onClick = { onToggleSpeakerLabels(!speakerLabelsEnabled) },
                    label = {
                        Text(
                            text = stringResource(
                                if (speakerLabelsEnabled) R.string.walk_speakers_on
                                else R.string.walk_speakers
                            ),
                            style = MaterialTheme.typography.labelLarge
                        )
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Groups,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.secondary,
                        selectedLabelColor = MaterialTheme.colorScheme.onSecondary,
                        selectedLeadingIconColor = MaterialTheme.colorScheme.onSecondary
                    ),
                    modifier = Modifier.testTag("toggle_speaker_labels_chip")
                )

                AssistChip(
                    onClick = onOpenWalkMode,
                    label = { Text(stringResource(R.string.record_walk_mode)) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.DirectionsWalk,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("open_walk_mode_chip")
                )

                AssistChip(
                    onClick = onOpenGuidedPrompts,
                    label = { Text(if (activeGuidedPrompt != null) activeGuidedPrompt.title else "Prompts") },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Lightbulb,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("open_guided_prompts_chip")
                )
            }

            if (activeGuidedPrompt != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag("record_dock_guided_prompt_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Lightbulb,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Guided: ${activeGuidedPrompt.title}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val firstCue = activeGuidedPrompt.cues.firstOrNull().orEmpty()
                            if (firstCue.isNotBlank()) {
                                Text(
                                    text = firstCue,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.82f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(
                            onClick = onClearGuidedPrompt,
                            modifier = Modifier.testTag("dismiss_dock_prompt_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = "Clear guided walk prompt",
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            AnimatedContent(
                targetState = recordingState.phase == RecordingPhase.IDLE,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(150)) },
                label = "record_dock_transition"
            ) { isIdle ->
                if (isIdle) {
                    IdleRecordControls(
                        isOutOfCredits = isOutOfCredits,
                        activeModeLabel = activeModeLabel,
                        speakerLabelsEnabled = speakerLabelsEnabled,
                        onStartRecord = onStartRecord,
                        onStartFreeDictation = onStartFreeDictation,
                        onOpenTypedRamble = onOpenTypedRamble
                    )
                } else {
                    ActiveRecordingDeck(
                        recordingState = recordingState,
                        appendTargetNoteTitle = appendTargetNoteTitle,
                        onOpenWalkMode = onOpenWalkMode,
                        onPauseRecord = onPauseRecord,
                        onResumeRecord = onResumeRecord,
                        onDropBookmark = onDropBookmark,
                        onStopRecord = onStopRecord,
                        onCancelRecord = onCancelRecord
                    )
                }
            }
        }
    }
}

@Composable
private fun IdleRecordControls(
    isOutOfCredits: Boolean,
    activeModeLabel: String,
    speakerLabelsEnabled: Boolean,
    onStartRecord: () -> Unit,
    onStartFreeDictation: () -> Unit,
    onOpenTypedRamble: () -> Unit
) {
    val startCd = stringResource(R.string.cd_start_recording)
    val typeCd = stringResource(R.string.cd_type_ramble)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            // Left: Free Local Dictation via Android SpeechRecognizer (0 AI credits!)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                FilledTonalIconButton(
                    onClick = onStartFreeDictation,
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("free_dictation_button"),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = if (isOutOfCredits) {
                            MaterialTheme.colorScheme.secondaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        contentColor = if (isOutOfCredits) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    )
                ) {
                    Icon(
                        imageVector = Icons.Filled.RecordVoiceOver,
                        contentDescription = "Free voice typing",
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.record_dictate),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isOutOfCredits) {
                        MaterialTheme.colorScheme.secondary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            // Center: Iconic Giant Vermilion Record Button (NEVER disabled!)
            val haloTransition = rememberInfiniteTransition(label = "record_halo")
            val haloScale by haloTransition.animateFloat(
                initialValue = 0.96f,
                targetValue = 1.12f,
                animationSpec = infiniteRepeatable(
                    animation = tween(durationMillis = 1500),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "record_halo_scale"
            )
            Box(contentAlignment = Alignment.Center) {
                Box(
                    modifier = Modifier
                        .size(86.dp)
                        .graphicsLayer {
                            scaleX = haloScale
                            scaleY = haloScale
                        }
                        .background(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.26f),
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.0f)
                                )
                            ),
                            shape = CircleShape
                        )
                )
                Surface(
                    onClick = onStartRecord,
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    shadowElevation = 6.dp,
                    border = BorderStroke(3.dp, MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .size(72.dp)
                        .semantics { contentDescription = startCd }
                        .testTag("record_button")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.Mic,
                            contentDescription = null,
                            modifier = Modifier.size(32.dp)
                        )
                    }
                }
            }

            // Right: Type / Paste Ramble
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                FilledTonalIconButton(
                    onClick = onOpenTypedRamble,
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("type_ramble_button"),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Icon(
                        imageVector = Icons.Filled.EditNote,
                        contentDescription = typeCd,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.record_type),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = when {
                isOutOfCredits -> "Free offline mode • Tap mic to record"
                speakerLabelsEnabled -> "Meeting mode on → labels speakers automatically"
                else -> "Tap mic to record → $activeModeLabel"
            },
            style = MaterialTheme.typography.bodySmall,
            color = if (speakerLabelsEnabled && !isOutOfCredits) {
                MaterialTheme.colorScheme.secondary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
    }
}

@Composable
private fun ActiveRecordingDeck(
    recordingState: RecordingUiState,
    appendTargetNoteTitle: String? = null,
    onOpenWalkMode: () -> Unit,
    onPauseRecord: () -> Unit,
    onResumeRecord: () -> Unit,
    onDropBookmark: () -> Unit,
    onStopRecord: () -> Unit,
    onCancelRecord: () -> Unit
) {
    val haptics = LocalHapticFeedback.current
    val isPaused = recordingState.phase == RecordingPhase.PAUSED
    val pulseTransition = rememberInfiniteTransition(label = "rec_dot_pulse")
    val pulseScale by pulseTransition.animateFloat(
        initialValue = 0.85f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(650),
            repeatMode = RepeatMode.Reverse
        ),
        label = "rec_dot_scale"
    )

    val barColor = if (isPaused) {
        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.primary
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (!appendTargetNoteTitle.isNullOrBlank()) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.7f),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
            ) {
                Text(
                    text = "Appending voice follow-up to: $appendTargetNoteTitle",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .scale(if (isPaused) 1f else pulseScale)
                        .background(
                            color = if (isPaused) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                            shape = CircleShape
                        )
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isPaused) "PAUSED" else "RECORDING · SCREEN-OFF SAFE",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isPaused) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = RecordingForegroundService.formatDuration(recordingState.elapsedMs),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontFamily = MaterialTheme.typography.labelMedium.fontFamily
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
                IconButton(
                    onClick = onOpenWalkMode,
                    modifier = Modifier.testTag("expand_walk_mode_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.OpenInFull,
                        contentDescription = "Expand Focus Walk Mode",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(38.dp)
        ) {
            val amps = recordingState.amplitudes
            val count = amps.size.coerceAtLeast(1)
            val gap = 4.dp.toPx()
            val barWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(2f)
            val centerY = size.height / 2f

            amps.forEachIndexed { index, amp ->
                val barHeight = (size.height * amp.coerceIn(0.1f, 1.0f)).coerceAtLeast(4.dp.toPx())
                val x = index * (barWidth + gap)
                drawRoundRect(
                    color = barColor,
                    topLeft = Offset(x, centerY - barHeight / 2f),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                )
            }
        }

        if (recordingState.bookmarksMs.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                recordingState.bookmarksMs.forEach { markMs ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Bookmark,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(13.dp)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = RecordingForegroundService.formatDuration(markMs),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedIconButton(
                onClick = onCancelRecord,
                modifier = Modifier
                    .size(50.dp)
                    .testTag("cancel_recording_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.cd_cancel_recording)
                )
            }

            FilledTonalIconButton(
                onClick = if (isPaused) onResumeRecord else onPauseRecord,
                modifier = Modifier
                    .size(50.dp)
                    .testTag("pause_resume_button")
            ) {
                Icon(
                    imageVector = if (isPaused) Icons.Filled.PlayArrow else Icons.Filled.Pause,
                    contentDescription = stringResource(
                        if (isPaused) R.string.cd_resume_recording else R.string.cd_pause_recording
                    )
                )
            }

            FilledTonalIconButton(
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onDropBookmark()
                },
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.secondary
                ),
                modifier = Modifier
                    .size(50.dp)
                    .testTag("bookmark_moment_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.BookmarkAdd,
                    contentDescription = "Flag key moment bookmark"
                )
            }

            Button(
                onClick = onStopRecord,
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("stop_recording_button"),
                shape = RoundedCornerShape(25.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(
                    imageVector = Icons.Filled.Stop,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (!appendTargetNoteTitle.isNullOrBlank()) "Append" else "Stop & Polish",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}
