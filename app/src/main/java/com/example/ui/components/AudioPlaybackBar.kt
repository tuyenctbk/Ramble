package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.audio.PlaybackUiState
import com.example.audio.RecordingForegroundService

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioPlaybackBar(
    noteId: Long,
    durationMs: Long,
    sizeBytes: Long,
    playbackState: PlaybackUiState,
    onTogglePlay: () -> Unit,
    onSeek: (Float) -> Unit,
    onCycleSpeed: () -> Unit,
    bookmarkMarkersMs: List<Long> = emptyList(),
    modifier: Modifier = Modifier
) {
    val isThisActive = playbackState.activeNoteId == noteId
    val isThisPlaying = isThisActive && playbackState.isPlaying
    val effectiveDuration = if (isThisActive && playbackState.durationMs > 0L) {
        playbackState.durationMs
    } else {
        durationMs.coerceAtLeast(1L)
    }
    val liveFraction = if (isThisActive) {
        (playbackState.positionMs.toFloat() / effectiveDuration.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    var isScrubbing by remember(noteId) { mutableStateOf(false) }
    var scrubFraction by remember(noteId) { mutableFloatStateOf(0f) }
    val displayFraction = if (isScrubbing) scrubFraction else liveFraction
    val sliderState = rememberSliderState(value = displayFraction)
    LaunchedEffect(displayFraction) {
        if (!sliderState.isDragging) {
            sliderState.value = displayFraction
        }
    }
    val displayPosMs = if (isScrubbing) {
        (effectiveDuration * scrubFraction).toLong()
    } else if (isThisActive) {
        playbackState.positionMs
    } else {
        0L
    }

    val speedLabel = when {
        playbackState.playbackSpeed >= 1.9f -> "2x"
        playbackState.playbackSpeed >= 1.4f -> "1.5x"
        else -> "1x"
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.7f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 4.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onTogglePlay,
                modifier = Modifier.testTag("play_audio_$noteId")
            ) {
                Icon(
                    imageVector = if (isThisPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = if (isThisPlaying) "Pause recording" else "Play recording",
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 4.dp)
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Slider(
                        state = sliderState,
                        onValueChange = { next ->
                            isScrubbing = true
                            scrubFraction = next
                            sliderState.value = next
                        },
                        onValueChangeFinished = {
                            if (isThisActive) {
                                onSeek(scrubFraction)
                            } else {
                                onTogglePlay()
                                onSeek(scrubFraction)
                            }
                            isScrubbing = false
                        },
                        colors = SliderDefaults.colors(
                            thumbColor = MaterialTheme.colorScheme.primary,
                            activeTrackColor = MaterialTheme.colorScheme.primary,
                            inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(30.dp)
                            .testTag("scrubber_audio_$noteId")
                    )
                    if (bookmarkMarkersMs.isNotEmpty() && effectiveDuration > 0L) {
                        val markerColor = MaterialTheme.colorScheme.secondary
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .padding(horizontal = 10.dp)
                                .align(Alignment.BottomCenter)
                        ) {
                            bookmarkMarkersMs.forEach { markMs ->
                                val fraction = (markMs.toFloat() / effectiveDuration.toFloat()).coerceIn(0f, 1f)
                                val x = size.width * fraction
                                drawCircle(
                                    color = markerColor,
                                    radius = 3.dp.toPx(),
                                    center = androidx.compose.ui.geometry.Offset(x, size.height / 2f)
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isThisActive || isScrubbing) {
                            "${RecordingForegroundService.formatDuration(displayPosMs)} / ${RecordingForegroundService.formatDuration(effectiveDuration)}"
                        } else {
                            "Audio • ${RecordingForegroundService.formatDuration(durationMs)}"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (sizeBytes > 0L) {
                        Text(
                            text = "${(sizeBytes / 1024L).coerceAtLeast(1L)} KB",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.width(4.dp))

            Surface(
                onClick = onCycleSpeed,
                shape = RoundedCornerShape(10.dp),
                color = if (playbackState.playbackSpeed > 1.05f) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surface
                },
                border = BorderStroke(
                    1.dp,
                    if (playbackState.playbackSpeed > 1.05f) {
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                    } else {
                        MaterialTheme.colorScheme.outlineVariant
                    }
                ),
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .semantics { contentDescription = "Playback speed $speedLabel, tap to cycle" }
                    .testTag("speed_audio_$noteId")
            ) {
                Text(
                    text = speedLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (playbackState.playbackSpeed > 1.05f) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                )
            }
        }
    }
}
