package com.example.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.actions.AndroidActionLauncher
import com.example.ai.AskNotesAnswer
import com.example.ai.DailyDigestResult
import com.example.ai.GuidedWalkPrompt
import com.example.ai.SynthesisOutcome
import com.example.audio.AudioPlayerManager
import com.example.audio.PlaybackUiState
import com.example.audio.ReadAloudManager
import com.example.audio.ReadAloudUiState
import com.example.audio.RecordingController
import com.example.audio.RecordingForegroundService
import com.example.audio.RecordingUiState
import com.example.data.AudioStorageSummary
import com.example.data.RambleAnalytics
import com.example.data.RambleRepository
import com.example.data.SaveAndPolishFeedback
import com.example.data.WeeklyInsightsData
import com.example.data.local.AppThemeMode
import com.example.data.local.CalendarActionPayload
import com.example.data.local.CustomOutputMode
import com.example.data.local.EmailActionPayload
import com.example.data.local.NotebookColor
import com.example.data.local.OutputMode
import com.example.data.local.QuotaState
import com.example.data.local.RambleNoteEntity
import com.example.data.local.TaskPriority
import com.example.data.local.TextSizeScale
import com.example.engagement.AppEventLogger
import com.example.engagement.AppEventType
import com.example.engagement.EngagementPromptManager
import com.example.engagement.SuggestionType
import com.example.engagement.TriggerMoment
import com.example.security.BiometricLockHelper
import com.example.worker.TaskReminderWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppTab {
    FEED,
    TASKS
}

sealed interface FeedFilter {
    data object All : FeedFilter
    data object Pinned : FeedFilter
    data object Archived : FeedFilter
    data object Trash : FeedFilter
    data class Tag(val name: String) : FeedFilter
}

enum class TaskInboxFilter(val label: String) {
    OPEN("Open"),
    HIGH_PRIORITY("High Priority"),
    DONE("Completed"),
    ALL("All")
}

enum class DateRangeFilter(val label: String) {
    ANY("Any time"),
    TODAY("Today"),
    LAST_7_DAYS("Last 7d"),
    LAST_30_DAYS("Last 30d")
}

data class SearchFilters(
    val dateRange: DateRangeFilter = DateRangeFilter.ANY,
    val modeKey: String? = null,
    val hasAudioOnly: Boolean = false,
    val hasOpenTasksOnly: Boolean = false,
    val hasPhotoOnly: Boolean = false
) {
    val activeCount: Int
        get() = listOf(
            dateRange != DateRangeFilter.ANY,
            !modeKey.isNullOrBlank(),
            hasAudioOnly,
            hasOpenTasksOnly,
            hasPhotoOnly
        ).count { it }

    val isEmpty: Boolean get() = activeCount == 0
}

data class AggregatedTaskItem(
    val noteId: Long,
    val noteTitle: String,
    val taskIndex: Int,
    val text: String,
    val isChecked: Boolean,
    val priority: TaskPriority = TaskPriority.MEDIUM,
    val dueHint: String = "",
    val tags: List<String>,
    val noteCreatedAt: Long
)

data class ReadyCalendarItem(
    val noteId: Long,
    val noteTitle: String,
    val payload: CalendarActionPayload
)

data class ReadyEmailItem(
    val noteId: Long,
    val noteTitle: String,
    val payload: EmailActionPayload
)

data class InsightsUiState(
    val isDigestLoading: Boolean = false,
    val digestResult: DailyDigestResult? = null,
    val digestError: String? = null,
    val isAskLoading: Boolean = false,
    val askHistory: List<AskNotesAnswer> = emptyList(),
    val askError: String? = null
)

data class SnackbarEvent(
    val message: String,
    val actionLabel: String? = null,
    val undoArchiveNoteId: Long? = null,
    val undoArchivePreviousState: Boolean = false,
    val undoTrashNoteId: Long? = null
)

data class RambleScreenState(
    val selectedTab: AppTab = AppTab.FEED,
    val feedFilter: FeedFilter = FeedFilter.All,
    val taskInboxFilter: TaskInboxFilter = TaskInboxFilter.OPEN,
    val notes: List<RambleNoteEntity> = emptyList(),
    val filteredNotes: List<RambleNoteEntity> = emptyList(),
    val availableTags: List<String> = emptyList(),
    val notebookCounts: Map<String, Int> = emptyMap(),
    val pinnedCount: Int = 0,
    val archivedCount: Int = 0,
    val trashedCount: Int = 0,
    val allTasks: List<AggregatedTaskItem> = emptyList(),
    val filteredTasks: List<AggregatedTaskItem> = emptyList(),
    val openTaskCount: Int = 0,
    val highPriorityOpenCount: Int = 0,
    val completedTaskCount: Int = 0,
    val selectedNoteIds: Set<Long> = emptySet(),
    val appendTargetNoteId: Long? = null,
    val appendTargetNoteTitle: String? = null,
    val activeGuidedPrompt: GuidedWalkPrompt? = null,
    val readyCalendarItems: List<ReadyCalendarItem> = emptyList(),
    val readyEmailItems: List<ReadyEmailItem> = emptyList(),
    val searchQuery: String = "",
    val isSearchActive: Boolean = false,
    val searchFilters: SearchFilters = SearchFilters(),
    val quotaState: QuotaState = QuotaState(),
    val recordingState: RecordingUiState = RecordingUiState(),
    val playbackState: PlaybackUiState = PlaybackUiState(),
    val readAloudState: ReadAloudUiState = ReadAloudUiState(),
    val insightsState: InsightsUiState = InsightsUiState(),
    val weeklyInsights: WeeklyInsightsData = WeeklyInsightsData(),
    val storageSummary: AudioStorageSummary = AudioStorageSummary(),
    val selectedDetailNoteId: Long? = null,
    val quoteCardNoteId: Long? = null,
    val showPlansSheet: Boolean = false,
    val showInsightsSheet: Boolean = false,
    val showCustomModeDialog: Boolean = false,
    val showTypedRambleDialog: Boolean = false,
    val showMicPermissionRationale: Boolean = false,
    val showWalkMode: Boolean = false,
    val showNotebooksDialog: Boolean = false,
    val showGuidedPromptsSheet: Boolean = false,
    val showWelcomeOnboarding: Boolean = false,
    val activeSuggestion: SuggestionType? = null,
    val availableUpdateVersionName: String = ""
) {
    val isSelectionMode: Boolean
        get() = selectedNoteIds.isNotEmpty()

    val selectedDetailNote: RambleNoteEntity?
        get() = selectedDetailNoteId?.let { id -> notes.firstOrNull { it.id == id } }

    val quoteCardNote: RambleNoteEntity?
        get() = quoteCardNoteId?.let { id -> notes.firstOrNull { it.id == id } }
}

class RambleViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = RambleRepository(application.applicationContext)
    private val audioPlayer = AudioPlayerManager(application.applicationContext, viewModelScope)
    private val readAloudManager = ReadAloudManager(application.applicationContext)
    private val eventLogger = AppEventLogger(application.applicationContext)
    private val _activeSuggestion = MutableStateFlow<SuggestionType?>(null)

    private val _selectedTab = MutableStateFlow(AppTab.FEED)
    private val _feedFilter = MutableStateFlow<FeedFilter>(FeedFilter.All)
    private val _taskInboxFilter = MutableStateFlow(TaskInboxFilter.OPEN)
    private val _searchQuery = MutableStateFlow("")
    private val _isSearchActive = MutableStateFlow(false)
    private val _searchFilters = MutableStateFlow(SearchFilters())
    private val _selectedDetailNoteId = MutableStateFlow<Long?>(null)
    private val _quoteCardNoteId = MutableStateFlow<Long?>(null)
    private val _showPlansSheet = MutableStateFlow(false)
    private val _showInsightsSheet = MutableStateFlow(false)
    private val _showCustomModeDialog = MutableStateFlow(false)
    private val _showTypedRambleDialog = MutableStateFlow(false)
    private val _showMicRationale = MutableStateFlow(false)
    private val _showWalkMode = MutableStateFlow(false)
    private val _showNotebooksDialog = MutableStateFlow(false)
    private val _showGuidedPromptsSheet = MutableStateFlow(false)
    private val _activeGuidedPrompt = MutableStateFlow<GuidedWalkPrompt?>(null)
    private val _replayWelcomeTour = MutableStateFlow(false)
    private val _insightsState = MutableStateFlow(InsightsUiState())
    private val _storageSummary = MutableStateFlow(AudioStorageSummary())
    private val _selectedNoteIds = MutableStateFlow<Set<Long>>(emptySet())
    private val _appendTargetNoteId = MutableStateFlow<Long?>(null)

    private val _snackbarEvents = MutableSharedFlow<SnackbarEvent>(extraBufferCapacity = 8)
    val snackbarEvents: SharedFlow<SnackbarEvent> = _snackbarEvents.asSharedFlow()

    private val navAndFilterFlow = combine(
        _selectedTab,
        _feedFilter,
        _taskInboxFilter,
        combine(_searchQuery, _isSearchActive, _searchFilters) { q, active, filters -> Triple(q, active, filters) },
        _activeGuidedPrompt
    ) { tab, feedFilter, taskFilter, searchTriple, guided ->
        NavFilterState(tab, feedFilter, taskFilter, searchTriple.first, searchTriple.second, searchTriple.third, guided)
    }

    private val modalFlagsFlow = combine(
        combine(_selectedDetailNoteId, _quoteCardNoteId) { detail, quote -> detail to quote },
        _showPlansSheet,
        _showInsightsSheet,
        combine(_showCustomModeDialog, _showNotebooksDialog, _showGuidedPromptsSheet, _replayWelcomeTour) { cm, nb, gp, wt ->
            listOf(cm, nb, gp, wt)
        },
        combine(_showTypedRambleDialog, _showMicRationale, _showWalkMode) { t, m, w -> Triple(t, m, w) }
    ) { idPair, showPlans, showInsights, extraDialogs, triple ->
        DialogFlags(
            detailNoteId = idPair.first,
            quoteCardNoteId = idPair.second,
            showPlansSheet = showPlans,
            showInsightsSheet = showInsights,
            showCustomModeDialog = extraDialogs[0],
            showNotebooksDialog = extraDialogs[1],
            showGuidedPromptsSheet = extraDialogs[2],
            showTypedRambleDialog = triple.first,
            showMicRationale = triple.second,
            showWalkMode = triple.third,
            showWelcomeOnboarding = extraDialogs[3]
        )
    }

    private data class DerivedLibraryState(
        val notes: List<RambleNoteEntity> = emptyList(),
        val filteredNotes: List<RambleNoteEntity> = emptyList(),
        val availableTags: List<String> = emptyList(),
        val notebookCounts: Map<String, Int> = emptyMap(),
        val pinnedCount: Int = 0,
        val archivedCount: Int = 0,
        val trashedCount: Int = 0,
        val allTasks: List<AggregatedTaskItem> = emptyList(),
        val filteredTasks: List<AggregatedTaskItem> = emptyList(),
        val openTaskCount: Int = 0,
        val highPriorityOpenCount: Int = 0,
        val completedTaskCount: Int = 0,
        val readyCalendarItems: List<ReadyCalendarItem> = emptyList(),
        val readyEmailItems: List<ReadyEmailItem> = emptyList(),
        val weeklyInsights: WeeklyInsightsData = WeeklyInsightsData(),
        val effectiveFilter: FeedFilter = FeedFilter.All
    )

    private val derivedLibraryFlow = combine(
        repository.notes,
        repository.quotaState,
        navAndFilterFlow
    ) { notes, quota, nav ->
        val trashedNotes = notes.filter { it.isTrashed }.sortedByDescending { it.deletedAt ?: it.updatedAt }
        val allActiveNotes = notes.filter { !it.isArchived && !it.isTrashed }
        val notebookCounts = allActiveNotes
            .mapNotNull { it.notebookId }
            .groupingBy { it }
            .eachCount()

        val activeNotebookId = quota.activeNotebookId
        val activeNotes = if (activeNotebookId != null) {
            allActiveNotes.filter { it.notebookId == activeNotebookId }
        } else {
            allActiveNotes
        }
        val archivedNotes = notes.filter { it.isArchived && !it.isTrashed }
        val pinnedCount = activeNotes.count { it.isPinned }

        // Parse each active note's tags once instead of repeatedly per filter/search pass
        val activeNoteTags = activeNotes.associate { it.id to it.parseTags() }
        val topTags = activeNoteTags.values
            .flatten()
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { it.key }
            .take(10)

        val effectiveFilter = when (val f = nav.feedFilter) {
            is FeedFilter.Tag -> {
                val existsInActive = activeNoteTags.values.any { tags ->
                    tags.any { it.equals(f.name, ignoreCase = true) }
                }
                if (existsInActive) f else FeedFilter.All
            }
            is FeedFilter.Archived -> if (archivedNotes.isNotEmpty()) f else FeedFilter.All
            is FeedFilter.Trash -> if (trashedNotes.isNotEmpty()) f else FeedFilter.All
            else -> f
        }

        val availableTags = if (
            effectiveFilter is FeedFilter.Tag &&
            topTags.none { it.equals(effectiveFilter.name, ignoreCase = true) }
        ) {
            topTags + effectiveFilter.name
        } else {
            topTags
        }

        val feedPool = when (effectiveFilter) {
            FeedFilter.All -> activeNotes
            FeedFilter.Pinned -> activeNotes.filter { it.isPinned }
            FeedFilter.Archived -> archivedNotes
            FeedFilter.Trash -> trashedNotes
            is FeedFilter.Tag -> activeNotes.filter { note ->
                val noteTags = activeNoteTags[note.id] ?: note.parseTags()
                noteTags.any { it.equals(effectiveFilter.name, ignoreCase = true) }
            }
        }

        val trimmed = nav.searchQuery.trim().lowercase()
        val filters = nav.searchFilters
        val nowMs = System.currentTimeMillis()
        val dateCutoffMs: Long? = when (filters.dateRange) {
            DateRangeFilter.ANY -> null
            DateRangeFilter.TODAY -> {
                java.util.Calendar.getInstance().apply {
                    set(java.util.Calendar.HOUR_OF_DAY, 0)
                    set(java.util.Calendar.MINUTE, 0)
                    set(java.util.Calendar.SECOND, 0)
                    set(java.util.Calendar.MILLISECOND, 0)
                }.timeInMillis
            }
            DateRangeFilter.LAST_7_DAYS -> nowMs - 7L * 24L * 60L * 60L * 1000L
            DateRangeFilter.LAST_30_DAYS -> nowMs - 30L * 24L * 60L * 60L * 1000L
        }

        val filteredFeed = feedPool.filter { note ->
            val noteTags = activeNoteTags[note.id] ?: note.parseTags()
            val matchesQuery = trimmed.isEmpty() ||
                note.title.lowercase().contains(trimmed) ||
                note.formattedBody.lowercase().contains(trimmed) ||
                note.rawTranscript.lowercase().contains(trimmed) ||
                note.modeDisplayLabel.lowercase().contains(trimmed) ||
                noteTags.any { it.lowercase().contains(trimmed) }

            val matchesDate = dateCutoffMs == null || note.createdAt >= dateCutoffMs
            val matchesMode = filters.modeKey.isNullOrBlank() ||
                (filters.modeKey == "custom" && note.isCustomMode) ||
                (!note.isCustomMode && note.mode.key == filters.modeKey)
            val matchesAudio = !filters.hasAudioOnly || !note.audioFilePath.isNullOrBlank()
            val matchesPhoto = !filters.hasPhotoOnly || !note.photoFilePath.isNullOrBlank()
            val matchesOpenTasks = !filters.hasOpenTasksOnly || run {
                val tasks = note.parseTasks()
                val checked = note.parseCheckedIndices()
                tasks.indices.any { it !in checked }
            }

            matchesQuery && matchesDate && matchesMode && matchesAudio && matchesPhoto && matchesOpenTasks
        }

        val allTasks = buildList {
            activeNotes.forEach { note ->
                val tasks = note.parseTasks()
                val checked = note.parseCheckedIndices()
                val metaMap = note.parseTaskMetaMap()
                val tags = activeNoteTags[note.id] ?: emptyList()
                tasks.forEachIndexed { idx, text ->
                    val meta = metaMap[idx]
                    add(
                        AggregatedTaskItem(
                            noteId = note.id,
                            noteTitle = note.title,
                            taskIndex = idx,
                            text = text,
                            isChecked = idx in checked,
                            priority = meta?.priority ?: TaskPriority.MEDIUM,
                            dueHint = meta?.dueHint.orEmpty(),
                            tags = tags,
                            noteCreatedAt = note.createdAt
                        )
                    )
                }
            }
        }.sortedWith(
            compareBy<AggregatedTaskItem> { it.isChecked }
                .thenBy { it.priority.sortRank }
                .thenBy { it.dueHint.isBlank() }
                .thenByDescending { it.noteCreatedAt }
        )

        val filteredTasks = allTasks.filter { item ->
            val statusMatches = when (nav.taskFilter) {
                TaskInboxFilter.OPEN -> !item.isChecked
                TaskInboxFilter.HIGH_PRIORITY -> !item.isChecked && item.priority == TaskPriority.HIGH
                TaskInboxFilter.DONE -> item.isChecked
                TaskInboxFilter.ALL -> true
            }
            val searchMatches = trimmed.isEmpty() ||
                item.text.lowercase().contains(trimmed) ||
                item.noteTitle.lowercase().contains(trimmed) ||
                item.dueHint.lowercase().contains(trimmed) ||
                item.tags.any { it.lowercase().contains(trimmed) }
            statusMatches && searchMatches
        }

        val readyCalendar = activeNotes.mapNotNull { note ->
            note.parseCalendarAction()?.let { ReadyCalendarItem(note.id, note.title, it) }
        }
        val readyEmails = activeNotes.mapNotNull { note ->
            note.parseEmailAction()?.let { ReadyEmailItem(note.id, note.title, it) }
        }

        DerivedLibraryState(
            notes = notes,
            filteredNotes = filteredFeed,
            availableTags = availableTags,
            notebookCounts = notebookCounts,
            pinnedCount = pinnedCount,
            archivedCount = archivedNotes.size,
            trashedCount = trashedNotes.size,
            allTasks = allTasks,
            filteredTasks = filteredTasks,
            openTaskCount = allTasks.count { !it.isChecked },
            highPriorityOpenCount = allTasks.count { !it.isChecked && it.priority == TaskPriority.HIGH },
            completedTaskCount = allTasks.count { it.isChecked },
            readyCalendarItems = readyCalendar,
            readyEmailItems = readyEmails,
            weeklyInsights = RambleAnalytics.computeWeeklyInsights(notes),
            effectiveFilter = effectiveFilter
        )
    }

    private val extraUiFlow = combine(
        navAndFilterFlow,
        modalFlagsFlow,
        _insightsState,
        _storageSummary,
        combine(
            _selectedNoteIds,
            _appendTargetNoteId,
            readAloudManager.state,
            _activeSuggestion,
            eventLogger.snapshot
        ) { sel, appendId, tts, suggestion, engSnapshot ->
            ExtraTail(sel, appendId, tts, suggestion, engSnapshot.latestKnownVersionName)
        }
    ) { nav, dialogs, insights, storage, tail ->
        ExtraUiBundle(
            nav = nav,
            dialogs = dialogs,
            insights = insights,
            storage = storage,
            selectedNoteIds = tail.selectedNoteIds,
            appendTargetNoteId = tail.appendTargetNoteId,
            readAloud = tail.readAloud,
            activeSuggestion = tail.activeSuggestion,
            availableUpdateVersionName = tail.availableUpdateVersionName
        )
    }

    // High-frequency live streams (recording waveform, playback progress) no longer trigger JSON parsing or stats recomputation
    val uiState: StateFlow<RambleScreenState> = combine(
        derivedLibraryFlow,
        repository.quotaState,
        RecordingController.state,
        audioPlayer.playbackState,
        extraUiFlow
    ) { library, quota, recording, playback, extra ->
        val nav = extra.nav
        val dialogs = extra.dialogs
        val notes = library.notes
        val appendTargetTitle = extra.appendTargetNoteId?.let { id ->
            notes.firstOrNull { it.id == id }?.title
        }

        RambleScreenState(
            selectedTab = nav.tab,
            feedFilter = library.effectiveFilter,
            taskInboxFilter = nav.taskFilter,
            notes = notes,
            filteredNotes = library.filteredNotes,
            availableTags = library.availableTags,
            notebookCounts = library.notebookCounts,
            pinnedCount = library.pinnedCount,
            archivedCount = library.archivedCount,
            trashedCount = library.trashedCount,
            allTasks = library.allTasks,
            filteredTasks = library.filteredTasks,
            openTaskCount = library.openTaskCount,
            highPriorityOpenCount = library.highPriorityOpenCount,
            completedTaskCount = library.completedTaskCount,
            selectedNoteIds = extra.selectedNoteIds.filter { id -> notes.any { it.id == id && !it.isTrashed } }.toSet(),
            appendTargetNoteId = extra.appendTargetNoteId,
            appendTargetNoteTitle = appendTargetTitle,
            activeGuidedPrompt = nav.activeGuidedPrompt,
            readyCalendarItems = library.readyCalendarItems,
            readyEmailItems = library.readyEmailItems,
            searchQuery = nav.searchQuery,
            isSearchActive = nav.searchActive,
            searchFilters = nav.searchFilters,
            quotaState = quota,
            recordingState = recording,
            playbackState = playback,
            readAloudState = extra.readAloud,
            insightsState = extra.insights,
            weeklyInsights = library.weeklyInsights,
            storageSummary = extra.storage,
            selectedDetailNoteId = dialogs.detailNoteId,
            quoteCardNoteId = dialogs.quoteCardNoteId,
            showPlansSheet = dialogs.showPlansSheet,
            showInsightsSheet = dialogs.showInsightsSheet,
            showCustomModeDialog = dialogs.showCustomModeDialog,
            showTypedRambleDialog = dialogs.showTypedRambleDialog,
            showMicPermissionRationale = dialogs.showMicRationale,
            showWalkMode = dialogs.showWalkMode,
            showNotebooksDialog = dialogs.showNotebooksDialog,
            showGuidedPromptsSheet = dialogs.showGuidedPromptsSheet,
            showWelcomeOnboarding = dialogs.showWelcomeOnboarding || (quota.isLoaded && !quota.hasSeenOnboarding),
            activeSuggestion = extra.activeSuggestion,
            availableUpdateVersionName = extra.availableUpdateVersionName
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = RambleScreenState()
    )

    init {
        eventLogger.markSessionStart()
        viewModelScope.launch {
            repository.purgeExpiredTrash(retentionDays = 30)
        }

        viewModelScope.launch {
            RecordingController.registerCollector()
            try {
                RecordingController.completedRecordings.collect { completed ->
                    val appendTargetId = _appendTargetNoteId.value
                    _appendTargetNoteId.value = null
                    val guided = _activeGuidedPrompt.value
                    _activeGuidedPrompt.value = null
                    val feedback = if (appendTargetId != null) {
                        repository.appendVoiceFollowUpToNote(
                            noteId = appendTargetId,
                            followUpAudioPath = completed.filePath,
                            durationMs = completed.durationMs,
                            sizeBytes = completed.sizeBytes,
                            bookmarksMs = completed.bookmarksMs
                        )
                    } else {
                        val quota = uiState.value.quotaState
                        repository.captureAndPolishAudio(
                            audioFilePath = completed.filePath,
                            durationMs = completed.durationMs,
                            sizeBytes = completed.sizeBytes,
                            mode = quota.selectedMode,
                            customMode = quota.activeCustomMode,
                            bookmarksMs = completed.bookmarksMs,
                            guidedPrompt = guided
                        )
                    }
                    refreshStorageSummary()
                    emitFeedbackSnackbar(feedback)
                    logDelightEvent(AppEventType.NOTE_SAVED, TriggerMoment.NOTE_SAVED, "audio")
                }
            } finally {
                RecordingController.unregisterCollector()
            }
        }

        viewModelScope.launch {
            RecordingController.state.collect { rec ->
                val err = rec.errorMessage
                if (!err.isNullOrBlank()) {
                    postMessage(err)
                    RecordingController.clearError()
                }
            }
        }
    }

    fun selectTab(tab: AppTab) {
        if (_selectedTab.value != tab) {
            _selectedNoteIds.value = emptySet()
        }
        _selectedTab.value = tab
    }

    fun selectFeedFilter(filter: FeedFilter) {
        _feedFilter.value = filter
    }

    fun selectTaskInboxFilter(filter: TaskInboxFilter) {
        _taskInboxFilter.value = filter
    }

    fun selectOutputMode(mode: OutputMode) {
        viewModelScope.launch {
            repository.setSelectedMode(mode)
        }
    }

    fun selectCustomMode(customModeId: String) {
        viewModelScope.launch {
            repository.setSelectedCustomMode(customModeId)
        }
    }

    fun createCustomMode(name: String, instruction: String) {
        if (name.isBlank() || instruction.isBlank()) return
        _showCustomModeDialog.value = false
        viewModelScope.launch {
            val created = repository.addCustomMode(name, instruction)
            postMessage("Pinned custom mode \"${created.name}\"")
        }
    }

    fun deleteCustomMode(customModeId: String) {
        viewModelScope.launch {
            repository.deleteCustomMode(customModeId)
            postMessage("Custom mode removed")
        }
    }

    fun startRecording(appendToNoteId: Long? = null) {
        _appendTargetNoteId.value = appendToNoteId
        audioPlayer.stop()
        readAloudManager.stop()
        RecordingForegroundService.sendCommand(
            getApplication(),
            RecordingForegroundService.ACTION_START
        )
    }

    fun pauseRecording() {
        RecordingForegroundService.sendCommand(
            getApplication(),
            RecordingForegroundService.ACTION_PAUSE
        )
    }

    fun resumeRecording() {
        RecordingForegroundService.sendCommand(
            getApplication(),
            RecordingForegroundService.ACTION_RESUME
        )
    }

    fun dropRecordingBookmark() {
        RecordingForegroundService.sendCommand(
            getApplication(),
            RecordingForegroundService.ACTION_BOOKMARK
        )
    }

    fun stopRecording() {
        _showWalkMode.value = false
        RecordingForegroundService.sendCommand(
            getApplication(),
            RecordingForegroundService.ACTION_STOP
        )
    }

    fun cancelRecording() {
        _appendTargetNoteId.value = null
        _activeGuidedPrompt.value = null
        _showWalkMode.value = false
        RecordingForegroundService.sendCommand(
            getApplication(),
            RecordingForegroundService.ACTION_CANCEL
        )
    }

    fun setWalkModeVisible(visible: Boolean) {
        _showWalkMode.value = visible
        if (visible) {
            eventLogger.logEvent(AppEventType.WALK_MODE_USED)
        }
    }

    fun selectNotebook(notebookId: String?) {
        viewModelScope.launch {
            val selected = repository.selectNotebook(notebookId)
            if (selected != null) {
                val modeLabel = selected.defaultCustomModeId?.let { cid ->
                    uiState.value.quotaState.customModes.firstOrNull { it.id == cid }?.name
                } ?: selected.defaultMode.label
                postMessage("Workspace: ${selected.name} (default: $modeLabel)")
            } else {
                postMessage("Showing All Workspaces")
            }
        }
    }

    fun createNotebook(
        name: String,
        defaultMode: OutputMode,
        defaultCustomModeId: String? = null,
        color: NotebookColor = NotebookColor.TERRACOTTA
    ) {
        if (name.isBlank()) return
        viewModelScope.launch {
            val created = repository.createNotebook(name, defaultMode, defaultCustomModeId, color)
            postMessage("Created workspace \"${created.name}\"")
        }
    }

    fun deleteNotebook(notebookId: String) {
        viewModelScope.launch {
            repository.deleteNotebook(notebookId)
            postMessage("Workspace removed (notes kept in All Workspaces)")
        }
    }

    fun assignNoteToNotebook(noteId: Long, notebookId: String?) {
        viewModelScope.launch {
            repository.assignNoteToNotebook(noteId, notebookId)
            val nbName = notebookId?.let { id ->
                uiState.value.quotaState.notebooks.firstOrNull { it.id == id }?.name
            }
            postMessage(if (nbName != null) "Moved note to $nbName" else "Removed note from workspace")
        }
    }

    fun setNotebooksDialogVisible(visible: Boolean) {
        _showNotebooksDialog.value = visible
    }

    fun setGuidedPromptsSheetVisible(visible: Boolean) {
        _showGuidedPromptsSheet.value = visible
    }

    fun selectGuidedPrompt(prompt: GuidedWalkPrompt, openWalkMode: Boolean = true) {
        _activeGuidedPrompt.value = prompt
        _showGuidedPromptsSheet.value = false
        if (openWalkMode) {
            _showWalkMode.value = true
        }
        viewModelScope.launch {
            repository.setSelectedMode(prompt.recommendedMode)
        }
        postMessage("Guided Walk ready: ${prompt.title} → ${prompt.recommendedMode.label}")
    }

    fun clearGuidedPrompt() {
        _activeGuidedPrompt.value = null
    }

    fun openQuoteCard(noteId: Long) {
        _quoteCardNoteId.value = noteId
    }

    fun closeQuoteCard() {
        _quoteCardNoteId.value = null
    }

    fun setSpeakerLabelsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setSpeakerLabelsEnabled(enabled)
            postMessage(
                if (enabled) "Meeting Speaker Labels ON — multi-speaker turns & owners will be labeled"
                else "Meeting Speaker Labels OFF"
            )
        }
    }

    fun submitTypedRamble(rawText: String, mode: OutputMode, customMode: CustomOutputMode? = null) {
        if (rawText.isBlank()) return
        _showTypedRambleDialog.value = false
        val guided = _activeGuidedPrompt.value
        _activeGuidedPrompt.value = null
        viewModelScope.launch {
            val feedback = repository.captureAndPolishTextRamble(
                rawRamble = rawText,
                mode = mode,
                customMode = customMode,
                guidedPrompt = guided
            )
            emitFeedbackSnackbar(feedback)
            logDelightEvent(AppEventType.NOTE_SAVED, TriggerMoment.NOTE_SAVED, "typed")
        }
    }

    fun submitFreeLocalDictation(spokenText: String) {
        if (spokenText.isBlank()) return
        val quota = uiState.value.quotaState
        viewModelScope.launch {
            // Free Local Dictation always cleans locally for 0 credits! Users can tap 'Polish with AI' anytime.
            val feedback = repository.captureAndPolishTextRamble(
                rawRamble = spokenText,
                mode = quota.selectedMode,
                customMode = quota.activeCustomMode,
                forceFreeLocalOnly = true
            )
            if (feedback is SaveAndPolishFeedback.SavedQuotaFallback) {
                postMessage("Saved via free voice typing")
            } else {
                emitFeedbackSnackbar(feedback)
            }
        }
    }

    fun submitSharedText(sharedText: String, subject: String? = null) {
        val combined = buildString {
            if (!subject.isNullOrBlank()) {
                appendLine(subject.trim())
            }
            append(sharedText.trim())
        }.trim()
        if (combined.isBlank()) return
        val quota = uiState.value.quotaState
        _selectedTab.value = AppTab.FEED
        postMessage("Imported shared text — turning into action…")
        viewModelScope.launch {
            val feedback = repository.captureAndPolishTextRamble(
                rawRamble = combined,
                mode = quota.selectedMode,
                customMode = quota.activeCustomMode
            )
            emitFeedbackSnackbar(feedback)
        }
    }

    fun importAudioUri(uri: Uri) {
        val quota = uiState.value.quotaState
        _selectedTab.value = AppTab.FEED
        postMessage("Importing shared audio into Ramble…")
        viewModelScope.launch {
            val feedback = repository.importAudioFromUri(
                uri = uri,
                mode = quota.selectedMode,
                customMode = quota.activeCustomMode
            )
            refreshStorageSummary()
            emitFeedbackSnackbar(feedback)
        }
    }

    fun reformatOrRetryNote(noteId: Long, targetMode: OutputMode, customMode: CustomOutputMode? = null) {
        viewModelScope.launch {
            val feedback = repository.polishExistingNote(noteId, targetMode, customMode)
            emitFeedbackSnackbar(feedback)
        }
    }

    fun refineNoteWithFollowUp(noteId: Long, instruction: String) {
        if (instruction.isBlank()) return
        viewModelScope.launch {
            val feedback = repository.applyFollowUpRefinement(noteId, instruction)
            emitFeedbackSnackbar(feedback)
        }
    }

    fun generateDailyDigest() {
        val currentNotes = uiState.value.notes
        viewModelScope.launch {
            _insightsState.value = _insightsState.value.copy(
                isDigestLoading = true,
                digestError = null
            )
            when (val outcome = repository.generateDailyDigest(currentNotes)) {
                is SynthesisOutcome.Success -> {
                    _insightsState.value = _insightsState.value.copy(
                        isDigestLoading = false,
                        digestResult = outcome.data,
                        digestError = null
                    )
                }
                is SynthesisOutcome.Error -> {
                    _insightsState.value = _insightsState.value.copy(
                        isDigestLoading = false,
                        digestError = outcome.message
                    )
                }
            }
        }
    }

    fun askMyNotes(question: String, autoReadAloud: Boolean = false) {
        val trimmed = question.trim()
        if (trimmed.isBlank()) return
        val currentNotes = uiState.value.notes
        viewModelScope.launch {
            _insightsState.value = _insightsState.value.copy(
                isAskLoading = true,
                askError = null
            )
            when (val outcome = repository.askMyNotes(trimmed, currentNotes)) {
                is SynthesisOutcome.Success -> {
                    _insightsState.value = _insightsState.value.copy(
                        isAskLoading = false,
                        askHistory = listOf(outcome.data) + _insightsState.value.askHistory,
                        askError = null
                    )
                    if (autoReadAloud) {
                        val key = "ask:0:${outcome.data.question.hashCode()}"
                        audioPlayer.stop()
                        readAloudManager.toggleSpeak(key, outcome.data.answer)
                    }
                }
                is SynthesisOutcome.Error -> {
                    _insightsState.value = _insightsState.value.copy(
                        isAskLoading = false,
                        askError = outcome.message
                    )
                }
            }
        }
    }

    fun toggleReadAloudAnswer(index: Int, answer: String) {
        val entry = _insightsState.value.askHistory.getOrNull(index) ?: return
        val key = "ask:$index:${entry.question.hashCode()}"
        val wasSpeakingThis = uiState.value.readAloudState.isSpeaking &&
            uiState.value.readAloudState.activeKey == key
        if (!wasSpeakingThis) {
            audioPlayer.stop()
        }
        readAloudManager.toggleSpeak(key, answer)
    }

    fun refreshStorageSummary() {
        viewModelScope.launch {
            _storageSummary.value = repository.computeStorageSummary()
        }
    }

    fun purgeAllRawAudioKeepingText() {
        audioPlayer.stop()
        viewModelScope.launch {
            val count = repository.purgeAllRawAudioKeepingText()
            refreshStorageSummary()
            postMessage(
                if (count > 0) "Cleaned $count raw audio files while keeping all transcripts and tasks."
                else "No raw audio files on disk to clean."
            )
        }
    }

    fun removeAudioOnlyForNote(noteId: Long) {
        if (uiState.value.playbackState.activeNoteId == noteId) {
            audioPlayer.stop()
        }
        viewModelScope.launch {
            repository.removeAudioOnlyForNote(noteId)
            refreshStorageSummary()
            postMessage("Removed raw audio file — transcript & tasks preserved")
        }
    }

    fun exportVaultToUri(uri: Uri) {
        val notes = uiState.value.notes.filter { !it.isTrashed }
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                AndroidActionLauncher.writeVaultToUri(getApplication(), uri, notes)
            }
            if (ok) {
                eventLogger.logEvent(AppEventType.NOTE_EXPORTED, "format=md")
            }
            postMessage(
                if (ok) "Exported ${notes.size} notes!"
                else "Could not save the exported notes file."
            )
        }
    }

    fun exportNotePdfToUri(uri: Uri, noteId: Long) {
        val note = uiState.value.notes.firstOrNull { it.id == noteId } ?: return
        viewModelScope.launch {
            val ok = repository.exportNotePdfToUri(uri, note)
            if (ok) {
                eventLogger.logEvent(AppEventType.NOTE_EXPORTED, "format=pdf")
            }
            postMessage(
                if (ok) "Exported \"${note.title}\" as styled PDF!"
                else "Could not export PDF document."
            )
        }
    }

    fun exportFullBackupToUri(uri: Uri) {
        viewModelScope.launch {
            val (ok, count) = repository.exportFullBackupToUri(uri)
            if (ok) {
                eventLogger.logEvent(AppEventType.NOTE_EXPORTED, "format=json")
            }
            postMessage(
                if (ok) "Backed up $count notes, tasks & settings to JSON!"
                else "Could not save JSON backup file."
            )
        }
    }

    fun restoreFullBackupFromUri(uri: Uri) {
        viewModelScope.launch {
            val result = repository.restoreFullBackupFromUri(uri)
            refreshStorageSummary()
            result.onSuccess { summary ->
                val parts = buildList {
                    add("${summary.notesImported} notes restored")
                    if (summary.customModesAdded > 0) add("${summary.customModesAdded} custom modes added")
                    if (summary.notesSkipped > 0) add("${summary.notesSkipped} duplicates skipped")
                }
                postMessage(parts.joinToString(" · "))
            }.onFailure { err ->
                postMessage(err.localizedMessage ?: "Could not restore backup file.")
            }
        }
    }

    fun attachPhotoToNote(noteId: Long, uri: Uri) {
        postMessage("Adding photo to your note…")
        viewModelScope.launch {
            val result = repository.attachPhotoToNote(noteId, uri, autoAnalyzeWithAi = true)
            result.onSuccess { feedback ->
                if (feedback != null) {
                    emitFeedbackSnackbar(feedback)
                } else {
                    postMessage("Photo context attached to note")
                }
            }.onFailure { err ->
                postMessage(err.localizedMessage ?: "Could not attach photo.")
            }
        }
    }

    fun removePhotoFromNote(noteId: Long) {
        viewModelScope.launch {
            repository.removePhotoFromNote(noteId)
            postMessage("Removed attached photo")
        }
    }

    fun toggleTaskChecked(noteId: Long, taskIndex: Int) {
        val wasOpen = uiState.value.allTasks.any {
            it.noteId == noteId && it.taskIndex == taskIndex && !it.isChecked
        }
        viewModelScope.launch {
            repository.toggleTaskChecked(noteId, taskIndex)
            if (wasOpen) {
                logDelightEvent(AppEventType.TASK_COMPLETED, TriggerMoment.TASK_COMPLETED, "note=$noteId")
            }
        }
    }

    fun addManualTask(
        taskText: String,
        priority: TaskPriority = TaskPriority.MEDIUM,
        dueHint: String = ""
    ) {
        if (taskText.isBlank()) return
        viewModelScope.launch {
            repository.addManualTask(taskText, priority, dueHint)
            postMessage("Task added to Action Inbox")
        }
    }

    fun addTaskToNote(
        noteId: Long,
        taskText: String,
        priority: TaskPriority = TaskPriority.MEDIUM,
        dueHint: String = ""
    ) {
        if (taskText.isBlank()) return
        viewModelScope.launch {
            repository.addTaskToNote(noteId, taskText, priority, dueHint)
            postMessage("Task added to note")
        }
    }

    fun editTask(
        noteId: Long,
        taskIndex: Int,
        newText: String,
        priority: TaskPriority = TaskPriority.MEDIUM,
        dueHint: String = ""
    ) {
        if (newText.isBlank()) return
        viewModelScope.launch {
            repository.editTask(noteId, taskIndex, newText, priority, dueHint)
            postMessage("Task updated")
        }
    }

    fun deleteTask(noteId: Long, taskIndex: Int) {
        viewModelScope.launch {
            repository.deleteTask(noteId, taskIndex)
            postMessage("Task removed")
        }
    }

    fun clearCompletedTasks() {
        viewModelScope.launch {
            val count = repository.clearCompletedTasks()
            postMessage(
                if (count > 0) "Cleared $count completed ${if (count == 1) "task" else "tasks"}"
                else "No completed tasks to clear"
            )
        }
    }

    fun toggleNoteSelection(noteId: Long) {
        val current = _selectedNoteIds.value.toMutableSet()
        if (!current.add(noteId)) {
            current.remove(noteId)
        }
        _selectedNoteIds.value = current
    }

    fun clearSelection() {
        _selectedNoteIds.value = emptySet()
    }

    fun mergeSelectedNotes(targetMode: OutputMode, customMode: CustomOutputMode? = null) {
        val ids = _selectedNoteIds.value.toList()
        if (ids.size < 2) {
            postMessage("Select at least 2 notes to merge")
            return
        }
        _selectedNoteIds.value = emptySet()
        postMessage("Merging ${ids.size} notes into ${customMode?.name ?: targetMode.label}…")
        viewModelScope.launch {
            val feedback = repository.mergeNotesIntoNewNote(ids, targetMode, customMode)
            emitFeedbackSnackbar(feedback)
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch {
            repository.setThemeMode(mode)
        }
    }

    fun setBiometricLockEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setBiometricLockEnabled(enabled)
            postMessage(
                if (enabled) "Biometric App Lock enabled"
                else "Biometric App Lock turned off"
            )
        }
    }

    fun setAudioRetentionDays(days: Int) {
        viewModelScope.launch {
            val cleaned = repository.setAudioRetentionDays(days)
            refreshStorageSummary()
            val msg = when {
                days <= 0 -> "Raw audio auto-delete turned off (keep forever)"
                cleaned > 0 -> "Auto-delete set to $days days · cleaned $cleaned expired audio files now"
                else -> "Raw audio older than $days days will auto-delete (transcripts kept)"
            }
            postMessage(msg)
        }
    }

    fun togglePinNote(note: RambleNoteEntity) {
        val nextPinned = !note.isPinned
        viewModelScope.launch {
            repository.setPinned(note.id, nextPinned)
            postMessage(if (nextPinned) "Pinned to top" else "Unpinned note")
        }
    }

    fun toggleArchiveNote(note: RambleNoteEntity) {
        val previous = note.isArchived
        val nextArchived = !previous
        viewModelScope.launch {
            repository.setArchived(note.id, nextArchived)
            _snackbarEvents.tryEmit(
                SnackbarEvent(
                    message = if (nextArchived) "Archived \"${note.title}\"" else "Restored \"${note.title}\"",
                    actionLabel = "Undo",
                    undoArchiveNoteId = note.id,
                    undoArchivePreviousState = previous
                )
            )
        }
    }

    fun undoArchive(noteId: Long, restoreArchivedState: Boolean) {
        viewModelScope.launch {
            repository.setArchived(noteId, restoreArchivedState)
        }
    }

    fun toggleAudioPlayback(note: RambleNoteEntity) {
        val path = note.audioFilePath ?: return
        readAloudManager.stop()
        audioPlayer.togglePlay(note.id, path)
    }

    fun seekAudio(noteId: Long, fraction: Float) {
        audioPlayer.seekTo(noteId, fraction)
    }

    fun seekAudioToBookmark(note: RambleNoteEntity, targetMs: Long) {
        val path = note.audioFilePath ?: return
        readAloudManager.stop()
        audioPlayer.seekToPositionAndPlay(note.id, path, targetMs)
    }

    fun toggleReadAloudNote(note: RambleNoteEntity) {
        val key = "note:${note.id}"
        val text = buildString {
            append(note.title)
            append(". ")
            if (note.formattedBody.isNotBlank()) {
                append(note.formattedBody)
            } else if (note.rawTranscript.isNotBlank()) {
                append(note.rawTranscript)
            }
            val openTasks = note.parseTasks().filterIndexed { idx, _ -> idx !in note.parseCheckedIndices() }
            if (openTasks.isNotEmpty()) {
                append(". Action items: ")
                append(openTasks.joinToString(". "))
            }
        }
        val wasSpeakingThis = uiState.value.readAloudState.isSpeaking &&
            uiState.value.readAloudState.activeKey == key
        if (!wasSpeakingThis) {
            audioPlayer.stop()
        }
        val started = readAloudManager.toggleSpeak(key, text)
        if (!started && !wasSpeakingThis) {
            postMessage("Nothing to read aloud in this note yet.")
        }
    }

    fun toggleReadAloudDigest(digest: DailyDigestResult) {
        val key = "digest"
        val text = buildString {
            append(digest.headline)
            append(". ")
            append(digest.summary)
            if (digest.topPriorities.isNotEmpty()) {
                append(". Top priorities: ")
                append(digest.topPriorities.joinToString(". "))
            }
        }
        val wasSpeakingThis = uiState.value.readAloudState.isSpeaking &&
            uiState.value.readAloudState.activeKey == key
        if (!wasSpeakingThis) {
            audioPlayer.stop()
        }
        readAloudManager.toggleSpeak(key, text)
    }

    fun stopReadAloud() {
        readAloudManager.stop()
    }

    fun cyclePlaybackSpeed() {
        val next = audioPlayer.cycleSpeed()
        val label = when {
            next >= 1.9f -> "2x"
            next >= 1.4f -> "1.5x"
            else -> "1x"
        }
        postMessage("Audio playback speed: $label")
    }

    fun setOutputLanguage(language: String) {
        viewModelScope.launch {
            repository.setOutputLanguage(language)
            postMessage(
                if (language == QuotaState.DEFAULT_OUTPUT_LANGUAGE) {
                    "Output language set to match speech"
                } else {
                    "AI outputs will be written in $language"
                }
            )
        }
    }

    fun saveCustomGlossary(glossary: String) {
        viewModelScope.launch {
            repository.setCustomGlossary(glossary)
            val count = glossary.split(",", "\n", ";").map { it.trim() }.count { it.isNotBlank() }
            postMessage(
                if (count > 0) "Saved $count glossary ${if (count == 1) "term" else "terms"} for accurate AI spelling"
                else "Custom glossary cleared"
            )
        }
    }

    fun setDailyReminder(enabled: Boolean, hour: Int? = null, minute: Int? = null) {
        val current = uiState.value.quotaState
        val resolvedHour = (hour ?: current.dailyReminderHour).coerceIn(0, 23)
        val resolvedMinute = (minute ?: current.dailyReminderMinute).coerceIn(0, 59)
        val resolvedLabel = QuotaState.REMINDER_TIME_PRESETS
            .firstOrNull { it.hour == resolvedHour && it.minute == resolvedMinute }
            ?.label
            ?: run {
                val h12 = when {
                    resolvedHour == 0 -> 12
                    resolvedHour > 12 -> resolvedHour - 12
                    else -> resolvedHour
                }
                val amPm = if (resolvedHour < 12) "AM" else "PM"
                String.format(java.util.Locale.US, "%d:%02d %s", h12, resolvedMinute, amPm)
            }
        viewModelScope.launch {
            repository.setDailyReminder(enabled, hour, minute)
            val message = when {
                enabled -> "Daily reminder set for $resolvedLabel"
                hour != null || minute != null -> "Reminder time saved ($resolvedLabel) — turn on to activate"
                else -> "Daily reminder turned off"
            }
            postMessage(message)
        }
    }

    fun sendTestReminderNow() {
        viewModelScope.launch {
            val sent = repository.sendTestReminderNow()
            postMessage(
                if (sent) "Test reminder sent!"
                else "Turn on notifications in your phone settings to get reminders."
            )
        }
    }

    fun saveEditedNote(noteId: Long, newTitle: String, newTranscript: String) {
        viewModelScope.launch {
            repository.updateNoteTranscriptAndBody(noteId, newTitle, newTranscript)
            postMessage("Note updated locally")
        }
    }

    fun updateNoteTags(noteId: Long, tags: List<String>) {
        viewModelScope.launch {
            repository.updateNoteTags(noteId, tags)
        }
    }

    fun bulkMoveSelectedToNotebook(notebookId: String?) {
        val targetIds = _selectedNoteIds.value.toSet()
        if (targetIds.isEmpty()) return
        _selectedNoteIds.value = emptySet()
        viewModelScope.launch {
            val moved = repository.bulkAssignNotesToNotebook(targetIds, notebookId)
            val nbName = notebookId?.let { id ->
                uiState.value.quotaState.notebooks.firstOrNull { it.id == id }?.name
            }
            val label = if (moved == 1) "1 note" else "$moved notes"
            postMessage(
                if (nbName != null) "Moved $label to $nbName"
                else "Removed $label from workspace"
            )
        }
    }

    fun renameTagGlobally(oldTag: String, newTag: String) {
        val cleanedNew = newTag.replace("#", "").trim()
            .replaceFirstChar { ch -> ch.uppercase() }
        if (cleanedNew.isBlank() || oldTag.equals(cleanedNew, ignoreCase = false)) return
        viewModelScope.launch {
            val count = repository.renameTagGlobally(oldTag, cleanedNew)
            val activeFilter = _feedFilter.value
            if (activeFilter is FeedFilter.Tag && activeFilter.name.equals(oldTag, ignoreCase = true)) {
                _feedFilter.value = FeedFilter.Tag(cleanedNew)
            }
            val noteWord = if (count == 1) "note" else "notes"
            postMessage("Renamed #$oldTag to #$cleanedNew in $count $noteWord")
        }
    }

    fun deleteTagGlobally(tag: String) {
        viewModelScope.launch {
            val count = repository.deleteTagGlobally(tag)
            val activeFilter = _feedFilter.value
            if (activeFilter is FeedFilter.Tag && activeFilter.name.equals(tag, ignoreCase = true)) {
                _feedFilter.value = FeedFilter.All
            }
            val noteWord = if (count == 1) "note" else "notes"
            postMessage("Removed #$tag from $count $noteWord")
        }
    }

    fun moveNoteToTrash(note: RambleNoteEntity) {
        if (uiState.value.playbackState.activeNoteId == note.id) {
            audioPlayer.stop()
        }
        if (uiState.value.readAloudState.activeKey == "note:${note.id}") {
            readAloudManager.stop()
        }
        if (_selectedDetailNoteId.value == note.id) {
            _selectedDetailNoteId.value = null
        }
        viewModelScope.launch {
            repository.softDeleteNote(note.id)
            _snackbarEvents.tryEmit(
                SnackbarEvent(
                    message = "Moved \"${note.title}\" to Recently Deleted",
                    actionLabel = "Undo",
                    undoTrashNoteId = note.id
                )
            )
        }
    }

    fun restoreNoteFromTrash(noteId: Long) {
        viewModelScope.launch {
            repository.restoreFromTrash(noteId)
            postMessage("Restored note from Recently Deleted")
        }
    }

    fun permanentlyDeleteNote(note: RambleNoteEntity) {
        if (uiState.value.playbackState.activeNoteId == note.id) {
            audioPlayer.stop()
        }
        if (uiState.value.readAloudState.activeKey == "note:${note.id}") {
            readAloudManager.stop()
        }
        if (_selectedDetailNoteId.value == note.id) {
            _selectedDetailNoteId.value = null
        }
        viewModelScope.launch {
            repository.permanentlyDeleteNote(note)
            refreshStorageSummary()
            postMessage("Note permanently deleted")
        }
    }

    fun emptyTrash() {
        audioPlayer.stop()
        readAloudManager.stop()
        viewModelScope.launch {
            val count = repository.emptyTrash()
            refreshStorageSummary()
            postMessage(
                if (count > 0) "Permanently emptied $count ${if (count == 1) "note" else "notes"} from Trash"
                else "Trash is already empty"
            )
        }
    }

    fun toggleSearch(active: Boolean) {
        _isSearchActive.value = active
        if (!active) {
            _searchQuery.value = ""
            _searchFilters.value = SearchFilters()
        }
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun setSearchDateRange(range: DateRangeFilter) {
        val current = _searchFilters.value
        _searchFilters.value = current.copy(
            dateRange = if (current.dateRange == range) DateRangeFilter.ANY else range
        )
    }

    fun setSearchModeFilter(modeKey: String?) {
        val current = _searchFilters.value
        _searchFilters.value = current.copy(
            modeKey = if (current.modeKey == modeKey) null else modeKey
        )
    }

    fun toggleSearchHasAudio() {
        val current = _searchFilters.value
        _searchFilters.value = current.copy(hasAudioOnly = !current.hasAudioOnly)
    }

    fun toggleSearchHasOpenTasks() {
        val current = _searchFilters.value
        _searchFilters.value = current.copy(hasOpenTasksOnly = !current.hasOpenTasksOnly)
    }

    fun toggleSearchHasPhoto() {
        val current = _searchFilters.value
        _searchFilters.value = current.copy(hasPhotoOnly = !current.hasPhotoOnly)
    }

    fun clearSearchFilters() {
        _searchFilters.value = SearchFilters()
    }

    fun openNoteDetail(noteId: Long) {
        _selectedDetailNoteId.value = noteId
    }

    fun closeNoteDetail() {
        _selectedDetailNoteId.value = null
    }

    fun setPlansSheetVisible(visible: Boolean) {
        if (visible) refreshStorageSummary()
        _showPlansSheet.value = visible
    }

    fun setInsightsSheetVisible(visible: Boolean) {
        _showInsightsSheet.value = visible
        if (visible) {
            eventLogger.logEvent(AppEventType.INSIGHTS_OPENED)
        } else {
            maybeShowSuggestion(TriggerMoment.INSIGHTS_VIEWED)
        }
        if (visible && _insightsState.value.digestResult == null && !_insightsState.value.isDigestLoading && uiState.value.notes.isNotEmpty()) {
            generateDailyDigest()
        }
    }

    fun recordNoteSharedOrExported(isExport: Boolean = false) {
        val event = if (isExport) AppEventType.NOTE_EXPORTED else AppEventType.NOTE_SHARED
        logDelightEvent(event, TriggerMoment.NOTE_SHARED)
    }

    fun registerAvailableAppUpdate(versionCode: Int, versionName: String) {
        eventLogger.registerAvailableUpdate(versionCode, versionName)
    }

    fun onSuggestionAccepted(type: SuggestionType) {
        val event = when (type) {
            SuggestionType.UPDATE -> AppEventType.PROMPT_ACCEPTED_UPDATE
            SuggestionType.RATE -> AppEventType.PROMPT_ACCEPTED_RATE
            SuggestionType.SHARE -> AppEventType.PROMPT_ACCEPTED_SHARE
        }
        eventLogger.logEvent(event)
        _activeSuggestion.value = null
    }

    fun onSuggestionSnoozed(type: SuggestionType) {
        val event = when (type) {
            SuggestionType.UPDATE -> AppEventType.PROMPT_SNOOZED_UPDATE
            SuggestionType.RATE -> AppEventType.PROMPT_SNOOZED_RATE
            SuggestionType.SHARE -> AppEventType.PROMPT_SNOOZED_SHARE
        }
        eventLogger.logEvent(event)
        _activeSuggestion.value = null
    }

    fun onSuggestionOptedOut(type: SuggestionType) {
        val event = when (type) {
            SuggestionType.UPDATE -> AppEventType.PROMPT_OPTED_OUT_UPDATE
            SuggestionType.RATE -> AppEventType.PROMPT_OPTED_OUT_RATE
            SuggestionType.SHARE -> AppEventType.PROMPT_OPTED_OUT_SHARE
        }
        eventLogger.logEvent(event)
        _activeSuggestion.value = null
    }

    private fun logDelightEvent(eventType: AppEventType, moment: TriggerMoment, metadata: String = "") {
        eventLogger.logEvent(eventType, metadata)
        maybeShowSuggestion(moment)
    }

    private fun maybeShowSuggestion(moment: TriggerMoment) {
        if (_activeSuggestion.value != null) return
        val s = uiState.value
        val isUiBlocked = s.showWelcomeOnboarding ||
            s.showWalkMode ||
            s.showPlansSheet ||
            s.showInsightsSheet ||
            s.showCustomModeDialog ||
            s.showTypedRambleDialog ||
            s.showMicPermissionRationale ||
            s.showNotebooksDialog ||
            s.showGuidedPromptsSheet ||
            s.selectedDetailNoteId != null ||
            s.quoteCardNoteId != null ||
            s.isSearchActive ||
            s.recordingState.phase != com.example.audio.RecordingPhase.IDLE

        val candidate = EngagementPromptManager.evaluateEligibleSuggestion(
            moment = moment,
            snapshot = eventLogger.snapshot.value,
            sessionStartedAtMs = eventLogger.sessionStartedAtMs,
            promptAlreadyShownThisSession = eventLogger.hasShownPromptThisSession(),
            isUiBlocked = isUiBlocked
        ) ?: return

        val shownEvent = when (candidate) {
            SuggestionType.UPDATE -> AppEventType.PROMPT_SHOWN_UPDATE
            SuggestionType.RATE -> AppEventType.PROMPT_SHOWN_RATE
            SuggestionType.SHARE -> AppEventType.PROMPT_SHOWN_SHARE
        }
        eventLogger.logEvent(shownEvent, "moment=${moment.name}")
        _activeSuggestion.value = candidate
    }

    fun setCustomModeDialogVisible(visible: Boolean) {
        _showCustomModeDialog.value = visible
    }

    fun setTypedRambleDialogVisible(visible: Boolean) {
        _showTypedRambleDialog.value = visible
    }

    fun setMicRationaleVisible(visible: Boolean) {
        _showMicRationale.value = visible
    }

    fun setSimulateFreeTierExceeded(enabled: Boolean) {
        viewModelScope.launch {
            repository.setSimulateFreeTierExceeded(enabled)
            postMessage(
                if (enabled) "Previewing Free Tier Exceeded fallback mode"
                else "Restored active monthly AI quota"
            )
        }
    }

    fun claimReferralCredits() {
        viewModelScope.launch {
            repository.claimReferralBonus()
            postMessage("+10 bonus AI notes added to your balance!")
        }
    }

    fun saveByokKey(rawKey: String) {
        viewModelScope.launch {
            val saved = repository.saveByokKey(rawKey)
            postMessage(
                if (saved) "Your own AI key is saved securely and turned on"
                else "Could not encrypt and save API key securely on this device."
            )
        }
    }

    fun setByokEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setByokEnabled(enabled)
        }
    }

    fun clearByokKey() {
        viewModelScope.launch {
            repository.clearByokKey()
            postMessage("AI key removed")
        }
    }

    fun setEcoLiteMode(enabled: Boolean) {
        viewModelScope.launch {
            repository.setEcoLiteMode(enabled)
            postMessage(
                if (enabled) "Eco Lite AI turned on — stretches your allowance further"
                else "Standard AI turned back on"
            )
        }
    }

    fun claimGraceCredits() {
        viewModelScope.launch {
            val granted = repository.claimGraceCredits(amount = 3)
            postMessage(
                if (granted) "+3 free grace AI notes unlocked for this month!"
                else "Grace credits were already claimed this month."
            )
        }
    }

    fun setTextSizeScale(scale: TextSizeScale) {
        viewModelScope.launch {
            repository.setTextSizeScale(scale)
        }
    }

    fun setAutoFilingEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.setAutoFilingEnabled(enabled)
            postMessage(
                if (enabled) "Smart Auto-Filing turned on"
                else "Smart Auto-Filing turned off"
            )
        }
    }

    fun replayWelcomeTour() {
        _replayWelcomeTour.value = true
    }

    fun completeOnboarding() {
        _replayWelcomeTour.value = false
        viewModelScope.launch {
            repository.setHasSeenOnboarding(true)
        }
    }

    fun setTaskReminder(
        noteId: Long,
        taskIndex: Int,
        taskText: String,
        noteTitle: String,
        triggerAtMillis: Long?
    ) {
        viewModelScope.launch {
            repository.setTaskReminder(noteId, taskIndex, taskText, noteTitle, triggerAtMillis)
            if (triggerAtMillis == null) {
                postMessage("Task reminder cleared")
            } else {
                val fmt = java.text.SimpleDateFormat("EEE h:mm a", java.util.Locale.getDefault())
                postMessage("Reminder set for ${fmt.format(java.util.Date(triggerAtMillis))}")
            }
        }
    }

    fun postMessage(message: String) {
        _snackbarEvents.tryEmit(SnackbarEvent(message = message))
    }

    private fun emitFeedbackSnackbar(feedback: SaveAndPolishFeedback) {
        when (feedback) {
            is SaveAndPolishFeedback.Polished -> {
                val via = if (feedback.usedByok) " (own key)" else ""
                val filed = feedback.autoFiledNotebookName?.let { " · Filed in $it" }.orEmpty()
                postMessage("Ready$via: ${feedback.title}$filed")
            }
            is SaveAndPolishFeedback.SavedQuotaFallback -> {
                val filed = feedback.autoFiledNotebookName?.let { " · Filed in $it" }.orEmpty()
                postMessage("Saved safely on your phone!$filed")
            }
            is SaveAndPolishFeedback.QueuedForRetry -> {
                postMessage("Saved on your phone. It will polish automatically when you're online.")
            }
            is SaveAndPolishFeedback.LocalFallbackWithError -> {
                postMessage("Saved safely on your phone. Note: ${feedback.errorMessage}")
            }
        }
    }

    override fun onCleared() {
        BiometricLockHelper.cancelPending()
        audioPlayer.stop()
        readAloudManager.shutdown()
        super.onCleared()
    }

    private data class NavFilterState(
        val tab: AppTab,
        val feedFilter: FeedFilter,
        val taskFilter: TaskInboxFilter,
        val searchQuery: String,
        val searchActive: Boolean,
        val searchFilters: SearchFilters,
        val activeGuidedPrompt: GuidedWalkPrompt?
    )

    private data class DialogFlags(
        val detailNoteId: Long?,
        val quoteCardNoteId: Long?,
        val showPlansSheet: Boolean,
        val showInsightsSheet: Boolean,
        val showCustomModeDialog: Boolean,
        val showNotebooksDialog: Boolean,
        val showGuidedPromptsSheet: Boolean,
        val showTypedRambleDialog: Boolean,
        val showMicRationale: Boolean,
        val showWalkMode: Boolean,
        val showWelcomeOnboarding: Boolean = false
    )

    private data class ExtraTail(
        val selectedNoteIds: Set<Long>,
        val appendTargetNoteId: Long?,
        val readAloud: ReadAloudUiState,
        val activeSuggestion: SuggestionType?,
        val availableUpdateVersionName: String
    )

    private data class ExtraUiBundle(
        val nav: NavFilterState,
        val dialogs: DialogFlags,
        val insights: InsightsUiState,
        val storage: AudioStorageSummary,
        val selectedNoteIds: Set<Long>,
        val appendTargetNoteId: Long?,
        val readAloud: ReadAloudUiState,
        val activeSuggestion: SuggestionType?,
        val availableUpdateVersionName: String
    )
}
