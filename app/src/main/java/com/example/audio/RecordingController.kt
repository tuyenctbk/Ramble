package com.example.audio

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicInteger

enum class RecordingPhase {
    IDLE,
    RECORDING,
    PAUSED
}

data class RecordingUiState(
    val phase: RecordingPhase = RecordingPhase.IDLE,
    val elapsedMs: Long = 0L,
    val amplitudes: List<Float> = List(32) { 0.08f },
    val bookmarksMs: List<Long> = emptyList(),
    val errorMessage: String? = null
)

data class CompletedRecording(
    val filePath: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val bookmarksMs: List<Long> = emptyList()
)

object RecordingController {
    private val _state = MutableStateFlow(RecordingUiState())
    val state: StateFlow<RecordingUiState> = _state.asStateFlow()

    private val _completedChannel = Channel<CompletedRecording>(capacity = Channel.BUFFERED)
    val completedRecordings: Flow<CompletedRecording> = _completedChannel.receiveAsFlow()

    private val activeCollectors = AtomicInteger(0)

    fun registerCollector() {
        activeCollectors.incrementAndGet()
    }

    fun unregisterCollector() {
        activeCollectors.updateAndGet { (it - 1).coerceAtLeast(0) }
    }

    fun hasActiveCollector(): Boolean = activeCollectors.get() > 0

    internal fun updateState(transform: (RecordingUiState) -> RecordingUiState) {
        _state.update(transform)
    }

    internal fun emitCompleted(recording: CompletedRecording): Boolean {
        return _completedChannel.trySend(recording).isSuccess
    }

    fun clearError() {
        _state.update { it.copy(errorMessage = null) }
    }
}
