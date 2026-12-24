package com.example.audio

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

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

    private val _completedRecordings = MutableSharedFlow<CompletedRecording>(extraBufferCapacity = 4)
    val completedRecordings: SharedFlow<CompletedRecording> = _completedRecordings.asSharedFlow()

    internal fun updateState(transform: (RecordingUiState) -> RecordingUiState) {
        _state.value = transform(_state.value)
    }

    internal fun emitCompleted(recording: CompletedRecording) {
        _completedRecordings.tryEmit(recording)
    }

    fun clearError() {
        _state.value = _state.value.copy(errorMessage = null)
    }
}
