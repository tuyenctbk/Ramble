package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import android.speech.RecognizerIntent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckBoxOutlineBlank
import androidx.compose.material.icons.filled.Checklist
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.IncomingAppEvent
import com.example.R
import com.example.actions.AndroidActionLauncher
import com.example.actions.NotePdfExporter
import com.example.actions.QuoteCardRenderer
import com.example.ai.GuidedWalkPrompts
import com.example.data.RambleAnalytics
import com.example.data.local.CalendarActionPayload
import com.example.data.local.OutputMode
import com.example.data.local.QuotaState
import com.example.data.local.RambleNoteEntity
import com.example.data.local.RambleNotebook
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import com.example.data.local.TaskPriority
import com.example.engagement.SuggestionType
import com.example.security.BiometricLockHelper
import com.example.ui.components.ActionInboxView
import com.example.ui.components.BiometricLockOverlay
import com.example.ui.components.CustomModeDialog
import com.example.ui.components.EngagementSuggestionDialog
import com.example.ui.components.GuidedPromptsSheet
import com.example.ui.components.InsightsSheet
import com.example.ui.components.ManageTagsDialog
import com.example.ui.components.MergeSelectionDock
import com.example.ui.components.NoteCard
import com.example.ui.components.NoteDetailContent
import com.example.ui.components.NoteDetailSheet
import com.example.ui.components.NotebooksDialog
import com.example.ui.components.PlansAndLimitsSheet
import com.example.ui.components.QuoteCardSheet
import com.example.ui.components.RecordDock
import com.example.ui.components.TypedRambleDialog
import com.example.ui.components.WalkModeOverlay
import com.example.ui.components.WelcomeOnboardingOverlay
import com.example.ui.components.notebookAccentColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RambleApp(
    viewModel: RambleViewModel,
    quickRecordTrigger: Int,
    onQuickRecordConsumed: () -> Unit,
    incomingEvent: IncomingAppEvent? = null,
    onIncomingEventConsumed: () -> Unit = {}
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var isBiometricUnlocked by rememberSaveable { mutableStateOf(false) }
    var biometricStatusMessage by remember { mutableStateOf<String?>(null) }
    var showManageTagsDialog by remember { mutableStateOf(false) }
    var showBulkMoveDialog by remember { mutableStateOf(false) }
    val isAppLocked = state.quotaState.biometricLockEnabled && !isBiometricUnlocked

    fun triggerBiometricUnlock() {
        biometricStatusMessage = null
        BiometricLockHelper.authenticate(
            context = context,
            onSuccess = {
                isBiometricUnlocked = true
                biometricStatusMessage = null
            },
            onError = { err ->
                biometricStatusMessage = err
            }
        )
    }

    fun handleToggleBiometricLock(enabled: Boolean) {
        if (!enabled) {
            viewModel.setBiometricLockEnabled(false)
            isBiometricUnlocked = true
            return
        }
        BiometricLockHelper.authenticate(
            context = context,
            title = "Enable Biometric App Lock",
            subtitle = "Confirm your identity to lock Ramble with biometrics or device PIN",
            onSuccess = {
                isBiometricUnlocked = true
                viewModel.setBiometricLockEnabled(true)
            },
            onError = { err ->
                viewModel.postMessage(err)
            }
        )
    }

    DisposableEffect(lifecycleOwner, state.quotaState.biometricLockEnabled) {
        val observer = LifecycleEventObserver { _, event ->
            val changingConfigs = (context as? Activity)?.isChangingConfigurations == true
            if (event == Lifecycle.Event.ON_STOP && state.quotaState.biometricLockEnabled && !changingConfigs) {
                isBiometricUnlocked = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(state.quotaState.biometricLockEnabled, isBiometricUnlocked) {
        if (state.quotaState.biometricLockEnabled && !isBiometricUnlocked) {
            triggerBiometricUnlock()
        }
    }

    if (state.isSelectionMode) {
        BackHandler {
            viewModel.clearSelection()
        }
    }

    val coroutineScope = rememberCoroutineScope()
    var pendingPhotoTargetNoteId by remember { mutableStateOf<Long?>(null) }
    var pendingAppendTargetNoteId by remember { mutableStateOf<Long?>(null) }
    var pendingPdfNoteId by remember { mutableStateOf<Long?>(null) }
    var pendingQuotePngBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var showEmptyTrashDialog by remember { mutableStateOf(false) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { _ -> }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val appendTarget = pendingAppendTargetNoteId
        pendingAppendTargetNoteId = null
        if (granted) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            viewModel.startRecording(appendToNoteId = appendTarget)
        } else {
            viewModel.postMessage(context.getString(R.string.mic_permission_denied_hint))
        }
    }

    val speechDictationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spoken.isNullOrBlank()) {
                viewModel.submitFreeLocalDictation(spoken)
            }
        }
    }

    val askVoiceLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spokenQuestion = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
            if (!spokenQuestion.isNullOrBlank()) {
                viewModel.askMyNotes(spokenQuestion, autoReadAloud = true)
            }
        }
    }

    val vaultExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown")
    ) { uri ->
        if (uri != null) {
            viewModel.exportVaultToUri(uri)
        }
    }

    val jsonBackupExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.exportFullBackupToUri(uri)
        }
    }

    val jsonBackupRestoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.restoreFullBackupFromUri(uri)
        }
    }

    val pdfExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val noteId = pendingPdfNoteId
        pendingPdfNoteId = null
        if (uri != null && noteId != null) {
            viewModel.exportNotePdfToUri(uri, noteId)
        }
    }

    val quotePngExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        val bmp = pendingQuotePngBitmap
        pendingQuotePngBitmap = null
        if (uri != null && bmp != null) {
            coroutineScope.launch {
                val saved = withContext(Dispatchers.IO) {
                    QuoteCardRenderer.writeQuoteCardPngToUri(context, uri, bmp)
                }
                viewModel.postMessage(
                    if (saved) "Quote card PNG saved!" else "Could not save quote card image."
                )
            }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        val targetId = pendingPhotoTargetNoteId
        pendingPhotoTargetNoteId = null
        if (uri != null && targetId != null) {
            viewModel.attachPhotoToNote(targetId, uri)
        }
    }

    val importAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importAudioUri(uri)
        }
    }

    val reminderEnablePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.setDailyReminder(enabled = true)
        } else {
            viewModel.postMessage("Notification permission denied — enable it in Android Settings for daily reminders.")
        }
    }

    val reminderTestPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.sendTestReminderNow()
        } else {
            viewModel.postMessage("Notification permission denied — cannot display test reminder.")
        }
    }

    fun launchAudioImportPicker() {
        runCatching {
            importAudioLauncher.launch(arrayOf("audio/*"))
        }.onFailure {
            viewModel.postMessage("No file picker available to import audio.")
        }
    }

    fun handleToggleDailyReminder(enabled: Boolean) {
        if (!enabled) {
            viewModel.setDailyReminder(enabled = false)
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            reminderEnablePermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.setDailyReminder(enabled = true)
        }
    }

    fun handleSendTestReminder() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            reminderTestPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.sendTestReminderNow()
        }
    }

    fun launchFreeDictation() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(
                RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM
            )
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
            putExtra(
                RecognizerIntent.EXTRA_PROMPT,
                "Speak your ramble — Free Local Dictation (0 AI credits)"
            )
        }
        runCatching {
            speechDictationLauncher.launch(intent)
        }.onFailure {
            viewModel.postMessage("No on-device speech recognizer found. Use Type or Record instead.")
        }
    }

    fun launchPhotoPickerForNote(noteId: Long) {
        pendingPhotoTargetNoteId = noteId
        runCatching {
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }.onFailure {
            pendingPhotoTargetNoteId = null
            viewModel.postMessage("Photo Picker unavailable on this device.")
        }
    }

    fun launchPdfExportForNote(note: RambleNoteEntity) {
        pendingPdfNoteId = note.id
        runCatching {
            pdfExportLauncher.launch(NotePdfExporter.suggestPdfFilename(note))
        }.onFailure {
            pendingPdfNoteId = null
            viewModel.postMessage("No file picker available to save PDF.")
        }
    }

    fun launchQuoteCardPngSave(bitmap: Bitmap, note: RambleNoteEntity) {
        pendingQuotePngBitmap = bitmap
        runCatching {
            quotePngExportLauncher.launch(QuoteCardRenderer.suggestQuotePngFilename(note))
        }.onFailure {
            pendingQuotePngBitmap = null
            viewModel.postMessage("No file picker available to save PNG.")
        }
    }

    fun requestMicAndStartRecording(appendToNoteId: Long? = null) {
        val hasMic = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (hasMic) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            viewModel.startRecording(appendToNoteId = appendToNoteId)
        } else {
            pendingAppendTargetNoteId = appendToNoteId
            viewModel.setMicRationaleVisible(true)
        }
    }

    LaunchedEffect(quickRecordTrigger, isAppLocked) {
        if (quickRecordTrigger > 0 && !isAppLocked) {
            onQuickRecordConsumed()
            requestMicAndStartRecording()
        }
    }

    LaunchedEffect(incomingEvent, isAppLocked) {
        val event = incomingEvent ?: return@LaunchedEffect
        if (isAppLocked) return@LaunchedEffect
        onIncomingEventConsumed()
        when (event) {
            is IncomingAppEvent.SharedAudio -> viewModel.importAudioUri(event.uri)
            is IncomingAppEvent.SharedText -> viewModel.submitSharedText(event.text, event.subject)
            is IncomingAppEvent.OpenTasksInbox -> viewModel.selectTab(AppTab.TASKS)
            is IncomingAppEvent.OpenDailyDigest -> viewModel.setInsightsSheetVisible(true)
            is IncomingAppEvent.OpenMorningPlan -> {
                GuidedWalkPrompts.byId("morning_plan")?.let { prompt ->
                    viewModel.selectGuidedPrompt(prompt, openWalkMode = true)
                }
            }
            is IncomingAppEvent.OpenTypeNote -> viewModel.setTypedRambleDialogVisible(true)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.snackbarEvents.collect { event ->
            val result = snackbarHostState.showSnackbar(
                message = event.message,
                actionLabel = event.actionLabel,
                duration = if (event.actionLabel != null) SnackbarDuration.Long else SnackbarDuration.Short
            )
            if (result == SnackbarResult.ActionPerformed) {
                when {
                    event.undoArchiveNoteId != null -> {
                        viewModel.undoArchive(event.undoArchiveNoteId, event.undoArchivePreviousState)
                    }
                    event.undoTrashNoteId != null -> {
                        viewModel.restoreNoteFromTrash(event.undoTrashNoteId)
                    }
                }
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpandedTablet = maxWidth >= 840.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(horizontal = 12.dp)
                )
            },
            topBar = {
                RambleTopHeader(
                    selectedTab = state.selectedTab,
                    openTaskCount = state.openTaskCount,
                    quotaState = state.quotaState,
                    isSearchActive = state.isSearchActive,
                    searchQuery = state.searchQuery,
                    searchFilters = state.searchFilters,
                    filteredResultCount = if (state.selectedTab == AppTab.TASKS) state.filteredTasks.size else state.filteredNotes.size,
                    onSelectTab = { viewModel.selectTab(it) },
                    onSearchToggle = { viewModel.toggleSearch(it) },
                    onSearchQueryChange = { viewModel.updateSearchQuery(it) },
                    onSelectDateRange = { viewModel.setSearchDateRange(it) },
                    onSelectModeFilter = { viewModel.setSearchModeFilter(it) },
                    onToggleHasAudio = { viewModel.toggleSearchHasAudio() },
                    onToggleHasOpenTasks = { viewModel.toggleSearchHasOpenTasks() },
                    onToggleHasPhoto = { viewModel.toggleSearchHasPhoto() },
                    onClearSearchFilters = { viewModel.clearSearchFilters() },
                    onOpenInsights = { viewModel.setInsightsSheetVisible(true) },
                    onOpenPlans = { viewModel.setPlansSheetVisible(true) }
                )
            },
            bottomBar = {
                Box(
                    modifier = Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    AnimatedContent(
                        targetState = state.isSelectionMode && state.selectedTab == AppTab.FEED,
                        transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                        label = "bottom_dock_switch"
                    ) { showMergeDock ->
                        if (showMergeDock) {
                            MergeSelectionDock(
                                selectedCount = state.selectedNoteIds.size,
                                customModes = state.quotaState.customModes,
                                onMergeMode = { mode -> viewModel.mergeSelectedNotes(mode) },
                                onMergeCustomMode = { custom -> viewModel.mergeSelectedNotes(OutputMode.BULLETS, custom) },
                                onBulkMoveToWorkspace = { showBulkMoveDialog = true },
                                onClearSelection = { viewModel.clearSelection() },
                                modifier = Modifier.widthIn(max = 720.dp)
                            )
                        } else {
                            RecordDock(
                                selectedMode = state.quotaState.selectedMode,
                                selectedCustomModeId = state.quotaState.selectedCustomModeId,
                                customModes = state.quotaState.customModes,
                                activeModeLabel = state.quotaState.activeModeDisplayLabel,
                                recordingState = state.recordingState,
                                isOutOfCredits = state.quotaState.isOutOfCredits,
                                speakerLabelsEnabled = state.quotaState.speakerLabelsEnabled,
                                appendTargetNoteTitle = state.appendTargetNoteTitle,
                                activeGuidedPrompt = state.activeGuidedPrompt,
                                onOpenGuidedPrompts = { viewModel.setGuidedPromptsSheetVisible(true) },
                                onClearGuidedPrompt = { viewModel.clearGuidedPrompt() },
                                onSelectMode = { viewModel.selectOutputMode(it) },
                                onSelectCustomMode = { viewModel.selectCustomMode(it) },
                                onOpenCreateCustomMode = { viewModel.setCustomModeDialogVisible(true) },
                                onToggleSpeakerLabels = { viewModel.setSpeakerLabelsEnabled(it) },
                                onOpenWalkMode = { viewModel.setWalkModeVisible(true) },
                                onStartRecord = { requestMicAndStartRecording() },
                                onPauseRecord = { viewModel.pauseRecording() },
                                onResumeRecord = { viewModel.resumeRecording() },
                                onDropBookmark = { viewModel.dropRecordingBookmark() },
                                onStopRecord = { viewModel.stopRecording() },
                                onCancelRecord = { viewModel.cancelRecording() },
                                onStartFreeDictation = { launchFreeDictation() },
                                onOpenTypedRamble = { viewModel.setTypedRambleDialogVisible(true) },
                                modifier = Modifier.widthIn(max = 720.dp)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            val primaryPaneContent: @Composable (Modifier) -> Unit = { paneModifier ->
                Column(modifier = paneModifier) {
                    AnimatedVisibility(visible = state.quotaState.isApproachingLimit) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.quota_approaching_title, state.quotaState.usagePercent),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer
                                    )
                                    val ecoNote = if (state.quotaState.ecoLiteMode) " · ${stringResource(R.string.quota_eco_lite)}" else ""
                                    Text(
                                        text = "${stringResource(R.string.quota_credits_left, state.quotaState.totalRemainingCredits)} · ${state.quotaState.resetCountdownLabel}$ecoNote",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                                    )
                                }
                                if (!state.quotaState.ecoLiteMode) {
                                    TextButton(
                                        onClick = { viewModel.setEcoLiteMode(true) },
                                        modifier = Modifier.testTag("nudge_eco_lite_button")
                                    ) {
                                        Text(stringResource(R.string.quota_eco_lite))
                                    }
                                } else if (state.quotaState.canClaimGraceCredits) {
                                    TextButton(
                                        onClick = { viewModel.claimGraceCredits() },
                                        modifier = Modifier.testTag("nudge_claim_grace_button")
                                    ) {
                                        Text(stringResource(R.string.quota_grace_bonus))
                                    }
                                } else {
                                    TextButton(
                                        onClick = { viewModel.setPlansSheetVisible(true) },
                                        modifier = Modifier.testTag("nudge_options_button")
                                    ) {
                                        Text(stringResource(R.string.quota_usage))
                                    }
                                }
                            }
                        }
                    }

                    AnimatedVisibility(visible = state.quotaState.isOutOfCredits) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.quota_limit_title),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                    Text(
                                        text = "${state.quotaState.resetCountdownLabel}. ${stringResource(R.string.msg_saved_locally_quota)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                                    )
                                }
                                if (state.quotaState.canClaimGraceCredits) {
                                    TextButton(
                                        onClick = { viewModel.claimGraceCredits() },
                                        modifier = Modifier.testTag("banner_claim_grace_button")
                                    ) {
                                        Text(stringResource(R.string.quota_grace_bonus))
                                    }
                                }
                                TextButton(
                                    onClick = { viewModel.setPlansSheetVisible(true) },
                                    modifier = Modifier.testTag("banner_unlock_button")
                                ) {
                                    Text(stringResource(R.string.action_options))
                                }
                            }
                        }
                    }

                    AnimatedContent(
                        targetState = state.selectedTab,
                        transitionSpec = {
                            val dir = if (targetState == AppTab.TASKS) 1 else -1
                            (fadeIn(tween(180)) + slideInHorizontally(tween(200)) { it / 16 * dir })
                                .togetherWith(fadeOut(tween(140)) + slideOutHorizontally(tween(180)) { -it / 16 * dir })
                        },
                        label = "tab_content_transition",
                        modifier = Modifier.weight(1f)
                    ) { activeTab ->
                        Column(modifier = Modifier.fillMaxSize()) {
                        when (activeTab) {
                            AppTab.TASKS -> {
                            WorkspaceSwitcherStrip(
                                notebooks = state.quotaState.notebooks,
                                activeNotebookId = state.quotaState.activeNotebookId,
                                notebookCounts = state.notebookCounts,
                                onSelectNotebook = { viewModel.selectNotebook(it) },
                                onManageNotebooks = { viewModel.setNotebooksDialogVisible(true) }
                            )
                            ActionInboxView(
                                tasks = state.filteredTasks,
                                openTaskCount = state.openTaskCount,
                                highPriorityOpenCount = state.highPriorityOpenCount,
                                completedTaskCount = state.completedTaskCount,
                                selectedFilter = state.taskInboxFilter,
                                readyCalendars = state.readyCalendarItems,
                                readyEmails = state.readyEmailItems,
                                onSelectFilter = { viewModel.selectTaskInboxFilter(it) },
                                onToggleTask = { noteId, idx -> viewModel.toggleTaskChecked(noteId, idx) },
                                onAddTask = { text, priority, dueHint ->
                                    viewModel.addManualTask(text, priority, dueHint)
                                },
                                onEditTask = { noteId, idx, text, priority, dueHint ->
                                    viewModel.editTask(noteId, idx, text, priority, dueHint)
                                },
                                taskReminders = state.quotaState.taskReminders,
                                onSetTaskReminder = { task, triggerAtMs ->
                                    if (triggerAtMs != null &&
                                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                        ContextCompat.checkSelfPermission(
                                            context,
                                            Manifest.permission.POST_NOTIFICATIONS
                                        ) != PackageManager.PERMISSION_GRANTED
                                    ) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                    viewModel.setTaskReminder(
                                        noteId = task.noteId,
                                        taskIndex = task.taskIndex,
                                        taskText = task.text,
                                        noteTitle = task.noteTitle,
                                        triggerAtMillis = triggerAtMs
                                    )
                                },
                                onDeleteTask = { noteId, idx -> viewModel.deleteTask(noteId, idx) },
                                onClearCompleted = { viewModel.clearCompletedTasks() },
                                onOpenSourceNote = { viewModel.openNoteDetail(it) },
                                onScheduleTaskToCalendar = { task ->
                                    val payload = CalendarActionPayload(
                                        title = task.text,
                                        dateHint = task.dueHint.ifBlank { "today" },
                                        timeHint = "",
                                        durationMinutes = 30,
                                        notes = "From Ramble note: ${task.noteTitle}"
                                    )
                                    val ok = AndroidActionLauncher.launchCalendarInsert(context, payload)
                                    if (!ok) viewModel.postMessage(context.getString(R.string.msg_no_calendar_app))
                                },
                                onLaunchCalendar = { payload ->
                                    val ok = AndroidActionLauncher.launchCalendarInsert(context, payload)
                                    if (!ok) viewModel.postMessage(context.getString(R.string.msg_no_calendar_app))
                                },
                                onLaunchEmail = { payload ->
                                    val ok = AndroidActionLauncher.launchEmailDraft(context, payload)
                                    if (!ok) viewModel.postMessage(context.getString(R.string.msg_no_email_app))
                                },
                                onShareOpenTasks = {
                                    val openPairs = state.allTasks
                                        .filter { !it.isChecked }
                                        .map { item ->
                                            val suffix = buildList {
                                                if (item.priority.key == "high") add("HIGH")
                                                if (item.dueHint.isNotBlank()) add(item.dueHint)
                                            }.joinToString(" · ")
                                            val label = if (suffix.isNotBlank()) "${item.text} [$suffix]" else item.text
                                            label to item.noteTitle
                                        }
                                    AndroidActionLauncher.shareOpenTasksMarkdown(context, openPairs)
                                    viewModel.recordNoteSharedOrExported()
                                }
                            )
                        }

                        AppTab.FEED -> {
                            // Notebooks / Workspaces Switcher Strip
                            WorkspaceSwitcherStrip(
                                notebooks = state.quotaState.notebooks,
                                activeNotebookId = state.quotaState.activeNotebookId,
                                notebookCounts = state.notebookCounts,
                                onSelectNotebook = { viewModel.selectNotebook(it) },
                                onManageNotebooks = { viewModel.setNotebooksDialogVisible(true) }
                            )

                            // AI Auto-Tags + Pinned + Archived + Trash + Select/Merge Filter Strip
                            if (state.notes.isNotEmpty()) {
                                FeedFilterChipBar(
                                    selectedFilter = state.feedFilter,
                                    availableTags = state.availableTags,
                                    pinnedCount = state.pinnedCount,
                                    archivedCount = state.archivedCount,
                                    trashedCount = state.trashedCount,
                                    canSelectToMerge = state.feedFilter != FeedFilter.Trash && state.filteredNotes.size >= 2,
                                    isSelectionMode = state.isSelectionMode,
                                    onToggleSelectionMode = {
                                        if (state.isSelectionMode) {
                                            viewModel.clearSelection()
                                        } else {
                                            state.filteredNotes.firstOrNull { !it.isTrashed }?.let { first ->
                                                viewModel.toggleNoteSelection(first.id)
                                            }
                                        }
                                    },
                                    onSelectFilter = { viewModel.selectFeedFilter(it) },
                                    onManageTags = { showManageTagsDialog = true }
                                )
                            }

                            if (state.notes.isEmpty()) {
                                EmptyWalkState(
                                    onOpenTypedRamble = { viewModel.setTypedRambleDialogVisible(true) },
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 24.dp)
                                )
                            } else if (state.filteredNotes.isEmpty()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(32.dp),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = when {
                                            state.searchQuery.isNotBlank() ->
                                                "No voice notes match \"${state.searchQuery}\""
                                            !state.searchFilters.isEmpty ->
                                                "No voice notes match the active smart search filters."
                                            state.quotaState.activeNotebook != null ->
                                                "No voice notes in ${state.quotaState.activeNotebook!!.name} yet. Record or assign notes here."
                                            else ->
                                                "No voice notes in this filter yet."
                                        },
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                    val hasResettableFilter = state.searchQuery.isNotBlank() ||
                                        !state.searchFilters.isEmpty ||
                                        state.quotaState.activeNotebookId != null ||
                                        state.feedFilter != FeedFilter.All
                                    if (hasResettableFilter) {
                                        Spacer(modifier = Modifier.height(12.dp))
                                        OutlinedButton(
                                            onClick = {
                                                viewModel.updateSearchQuery("")
                                                viewModel.clearSearchFilters()
                                                viewModel.selectFeedFilter(FeedFilter.All)
                                                if (state.quotaState.activeNotebookId != null) {
                                                    viewModel.selectNotebook(null)
                                                }
                                            },
                                            modifier = Modifier.testTag("reset_empty_filters_button")
                                        ) {
                                            Text("Show All Notes")
                                        }
                                    }
                                }
                            } else {
                                val activeTabletNoteId = if (isExpandedTablet) {
                                    (state.selectedDetailNote ?: state.filteredNotes.firstOrNull())?.id
                                } else {
                                    null
                                }
                                val notebooksById = remember(state.quotaState.notebooks) {
                                    state.quotaState.notebooks.associateBy { it.id }
                                }
                                val activeCount = remember(state.notes) {
                                    state.notes.count { !it.isArchived && !it.isTrashed }
                                }

                                val top3FocusTasks = remember(state.allTasks) {
                                    state.allTasks
                                        .filter { !it.isChecked }
                                        .sortedWith(
                                            compareBy<AggregatedTaskItem> {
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
                                        .take(3)
                                }

                                LazyColumn(
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(
                                        start = 16.dp,
                                        end = 16.dp,
                                        top = 6.dp,
                                        bottom = 24.dp
                                    ),
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    if (top3FocusTasks.isNotEmpty() &&
                                        state.feedFilter == FeedFilter.All &&
                                        !state.isSearchActive &&
                                        !state.isSelectionMode
                                    ) {
                                        item(key = "daily_focus_top3") {
                                            DailyFocusTop3Card(
                                                focusTasks = top3FocusTasks,
                                                totalOpenCount = state.openTaskCount,
                                                onToggleTask = { noteId, idx ->
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    viewModel.toggleTaskChecked(noteId, idx)
                                                },
                                                onOpenNote = { noteId -> viewModel.openNoteDetail(noteId) },
                                                onSeeAllTasks = { viewModel.selectTab(AppTab.TASKS) }
                                            )
                                        }
                                    }

                                    if (activeCount >= 2 &&
                                        state.feedFilter == FeedFilter.All &&
                                        !state.isSearchActive &&
                                        !state.isSelectionMode
                                    ) {
                                        item(key = "daily_digest_highlight") {
                                            DailyDigestHighlightCard(
                                                noteCount = activeCount,
                                                headline = state.insightsState.digestResult?.headline,
                                                onOpenInsights = { viewModel.setInsightsSheetVisible(true) }
                                            )
                                        }
                                    }

                                    if (state.feedFilter == FeedFilter.Trash && state.trashedCount > 0) {
                                        item(key = "trash_header_banner") {
                                            Surface(
                                                shape = MaterialTheme.shapes.medium,
                                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f),
                                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.3f)),
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .testTag("trash_header_banner")
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.SpaceBetween
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = "Recently Deleted (${state.trashedCount})",
                                                            style = MaterialTheme.typography.titleSmall,
                                                            color = MaterialTheme.colorScheme.onSurface
                                                        )
                                                        Text(
                                                            text = "Notes stay recoverable for 30 days before auto-deletion.",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    TextButton(
                                                        onClick = { showEmptyTrashDialog = true },
                                                        colors = ButtonDefaults.textButtonColors(
                                                            contentColor = MaterialTheme.colorScheme.error
                                                        ),
                                                        modifier = Modifier.testTag("empty_trash_button")
                                                    ) {
                                                        Text("Empty Trash")
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    items(
                                        items = state.filteredNotes,
                                        key = { it.id }
                                    ) { note ->
                                        val swipeEnabled = !state.isSelectionMode && !note.isTrashed
                                        val dismissState = rememberSwipeToDismissBoxState()

                                        SwipeToDismissBox(
                                            state = dismissState,
                                            enableDismissFromStartToEnd = swipeEnabled,
                                            enableDismissFromEndToStart = swipeEnabled,
                                            onDismiss = { target ->
                                                if (!swipeEnabled) return@SwipeToDismissBox
                                                when (target) {
                                                    SwipeToDismissBoxValue.StartToEnd -> {
                                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        viewModel.togglePinNote(note)
                                                        coroutineScope.launch { dismissState.reset() }
                                                    }
                                                    SwipeToDismissBoxValue.EndToStart -> {
                                                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        viewModel.toggleArchiveNote(note)
                                                    }
                                                    SwipeToDismissBoxValue.Settled -> Unit
                                                }
                                            },
                                            modifier = Modifier.animateItem(),
                                            backgroundContent = {
                                                SwipeActionBackground(
                                                    direction = dismissState.dismissDirection,
                                                    isPinned = note.isPinned,
                                                    isArchived = note.isArchived
                                                )
                                            },
                                            content = {
                                                NoteCard(
                                                    note = note,
                                                    customModes = state.quotaState.customModes,
                                                    playbackState = state.playbackState,
                                                    isSelectionMode = state.isSelectionMode && !note.isTrashed,
                                                    isSelected = note.id in state.selectedNoteIds,
                                                    isActiveDetail = activeTabletNoteId == note.id,
                                                    onToggleSelect = {
                                                        if (!note.isTrashed) viewModel.toggleNoteSelection(note.id)
                                                    },
                                                    onOpenDetail = { viewModel.openNoteDetail(note.id) },
                                                    onTogglePlayAudio = { viewModel.toggleAudioPlayback(note) },
                                                    onSeekAudio = { fraction -> viewModel.seekAudio(note.id, fraction) },
                                                    onCyclePlaybackSpeed = { viewModel.cyclePlaybackSpeed() },
                                                    onToggleTaskChecked = { idx -> viewModel.toggleTaskChecked(note.id, idx) },
                                                    onAddToCalendar = { payload ->
                                                        val launched = AndroidActionLauncher.launchCalendarInsert(context, payload)
                                                        if (!launched) {
                                                            viewModel.postMessage(context.getString(R.string.msg_no_calendar_app))
                                                        }
                                                    },
                                                    onDraftEmail = { payload ->
                                                        val launched = AndroidActionLauncher.launchEmailDraft(context, payload)
                                                        if (!launched) {
                                                            viewModel.postMessage(context.getString(R.string.msg_no_email_app))
                                                        }
                                                    },
                                                    onCopyFormatted = {
                                                        AndroidActionLauncher.copyToClipboard(
                                                            context,
                                                            note.title,
                                                            note.formattedBody.ifBlank { note.rawTranscript }
                                                        )
                                                        viewModel.postMessage(context.getString(R.string.msg_copied))
                                                    },
                                                    onShareMarkdown = {
                                                        AndroidActionLauncher.shareMarkdown(context, note)
                                                        viewModel.recordNoteSharedOrExported()
                                                    },
                                                    onReformat = { newMode ->
                                                        viewModel.reformatOrRetryNote(note.id, newMode)
                                                    },
                                                    onReformatCustom = { customMode ->
                                                        viewModel.reformatOrRetryNote(note.id, OutputMode.BULLETS, customMode)
                                                    },
                                                    onFollowUpAction = { action ->
                                                        viewModel.refineNoteWithFollowUp(note.id, action.instruction)
                                                    },
                                                    onRetryAiPolish = {
                                                        val matchedCustom = note.customModeId?.let { cid ->
                                                            state.quotaState.customModes.firstOrNull { it.id == cid }
                                                        }
                                                        viewModel.reformatOrRetryNote(note.id, note.mode, matchedCustom)
                                                    },
                                                    onExternalAiEscapeHatch = {
                                                        AndroidActionLauncher.shareExternalAiEscapeHatch(context, note)
                                                        viewModel.postMessage(context.getString(R.string.msg_prompt_copied))
                                                    },
                                                    onOpenUnlockOptions = {
                                                        viewModel.setPlansSheetVisible(true)
                                                    },
                                                    onTagClick = { tag ->
                                                        viewModel.selectFeedFilter(FeedFilter.Tag(tag))
                                                    },
                                                    notebook = note.notebookId?.let { nbId ->
                                                        notebooksById[nbId]
                                                    },
                                                    onOpenQuoteCard = {
                                                        viewModel.openQuoteCard(note.id)
                                                    },
                                                    onSeekToBookmark = { markMs ->
                                                        viewModel.seekAudioToBookmark(note, markMs)
                                                    },
                                                    onRestoreFromTrash = {
                                                        viewModel.restoreNoteFromTrash(note.id)
                                                    },
                                                    onDeleteForever = {
                                                        viewModel.permanentlyDeleteNote(note)
                                                    }
                                                )
                                            }
                                        )
                                    }
                                }
                            }
                        }
                        }
                    }
                    }
                }
            }

            if (isExpandedTablet) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    primaryPaneContent(
                        Modifier
                            .weight(0.50f)
                            .fillMaxHeight()
                    )
                    VerticalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    val paneNote = state.selectedDetailNote ?: state.filteredNotes.firstOrNull()
                    if (paneNote != null) {
                        val paneRelatedNotes = remember(paneNote.id, state.notes) {
                            RambleAnalytics.findRelatedNotes(paneNote, state.notes)
                        }
                        NoteDetailContent(
                            note = paneNote,
                            notebooks = state.quotaState.notebooks,
                            relatedNotes = paneRelatedNotes,
                            playbackState = state.playbackState,
                            readAloudState = state.readAloudState,
                            isEmbeddedPane = true,
                            onDismiss = { viewModel.closeNoteDetail() },
                            onSaveEdits = { title, transcript ->
                                viewModel.saveEditedNote(paneNote.id, title, transcript)
                            },
                            onUpdateTags = { newTags ->
                                viewModel.updateNoteTags(paneNote.id, newTags)
                            },
                            onAssignNotebook = { nbId ->
                                viewModel.assignNoteToNotebook(paneNote.id, nbId)
                            },
                            onOpenQuoteCard = {
                                viewModel.openQuoteCard(paneNote.id)
                            },
                            onTogglePin = { viewModel.togglePinNote(paneNote) },
                            onToggleArchive = { viewModel.toggleArchiveNote(paneNote) },
                            onDelete = { viewModel.moveNoteToTrash(paneNote) },
                            onRestoreFromTrash = { viewModel.restoreNoteFromTrash(paneNote.id) },
                            onDeleteForever = { viewModel.permanentlyDeleteNote(paneNote) },
                            onToggleReadAloud = { viewModel.toggleReadAloudNote(paneNote) },
                            onExportPdf = { launchPdfExportForNote(paneNote) },
                            onTogglePlayAudio = { viewModel.toggleAudioPlayback(paneNote) },
                            onSeekAudio = { fraction -> viewModel.seekAudio(paneNote.id, fraction) },
                            onSeekToBookmark = { markMs -> viewModel.seekAudioToBookmark(paneNote, markMs) },
                            onCyclePlaybackSpeed = { viewModel.cyclePlaybackSpeed() },
                            onRemoveAudioOnly = { viewModel.removeAudioOnlyForNote(paneNote.id) },
                            onAppendVoiceFollowUp = {
                                requestMicAndStartRecording(appendToNoteId = paneNote.id)
                            },
                            onAttachPhoto = { launchPhotoPickerForNote(paneNote.id) },
                            onRemovePhoto = { viewModel.removePhotoFromNote(paneNote.id) },
                            onReanalyzeWithPhoto = {
                                val matchedCustom = paneNote.customModeId?.let { cid ->
                                    state.quotaState.customModes.firstOrNull { it.id == cid }
                                }
                                viewModel.reformatOrRetryNote(paneNote.id, paneNote.mode, matchedCustom)
                            },
                            onApplyFollowUp = { instruction ->
                                viewModel.refineNoteWithFollowUp(paneNote.id, instruction)
                            },
                            onToggleTaskChecked = { idx -> viewModel.toggleTaskChecked(paneNote.id, idx) },
                            onAddTaskToNote = { text, priority, dueHint ->
                                viewModel.addTaskToNote(paneNote.id, text, priority, dueHint)
                            },
                            onDeleteTask = { idx -> viewModel.deleteTask(paneNote.id, idx) },
                            onScheduleTaskToCalendar = { taskText, dueHint ->
                                val payload = CalendarActionPayload(
                                    title = taskText,
                                    dateHint = dueHint.ifBlank { "today" },
                                    timeHint = "",
                                    durationMinutes = 30,
                                    notes = "From Ramble note: ${paneNote.title}"
                                )
                                val ok = AndroidActionLauncher.launchCalendarInsert(context, payload)
                                if (!ok) viewModel.postMessage(context.getString(R.string.msg_no_calendar_app))
                            },
                            onOpenRelatedNote = { relatedId -> viewModel.openNoteDetail(relatedId) },
                            onAddToCalendar = { payload ->
                                val ok = AndroidActionLauncher.launchCalendarInsert(context, payload)
                                if (!ok) viewModel.postMessage(context.getString(R.string.msg_no_calendar_app))
                            },
                            onDraftEmail = { payload ->
                                val ok = AndroidActionLauncher.launchEmailDraft(context, payload)
                                if (!ok) viewModel.postMessage(context.getString(R.string.msg_no_email_app))
                            },
                            onExternalAiEscapeHatch = {
                                AndroidActionLauncher.shareExternalAiEscapeHatch(context, paneNote)
                                viewModel.postMessage(context.getString(R.string.msg_prompt_copied))
                            },
                            modifier = Modifier
                                .weight(0.50f)
                                .fillMaxHeight()
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .weight(0.50f)
                                .fillMaxHeight()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Outlined.Description,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(40.dp)
                                )
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = "Select a voice note to inspect, scrub audio, or run AI follow-ups side by side.",
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentAlignment = Alignment.TopCenter
                ) {
                    primaryPaneContent(
                        Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp)
                    )
                }
            }
        }

        val detailNote = state.selectedDetailNote
        if (!isAppLocked && !isExpandedTablet && detailNote != null) {
            val detailRelatedNotes = remember(detailNote.id, state.notes) {
                RambleAnalytics.findRelatedNotes(detailNote, state.notes)
            }
            NoteDetailSheet(
                note = detailNote,
                notebooks = state.quotaState.notebooks,
                relatedNotes = detailRelatedNotes,
                playbackState = state.playbackState,
                readAloudState = state.readAloudState,
                onDismiss = { viewModel.closeNoteDetail() },
                onSaveEdits = { title, transcript ->
                    viewModel.saveEditedNote(detailNote.id, title, transcript)
                },
                onUpdateTags = { newTags ->
                    viewModel.updateNoteTags(detailNote.id, newTags)
                },
                onAssignNotebook = { nbId ->
                    viewModel.assignNoteToNotebook(detailNote.id, nbId)
                },
                onOpenQuoteCard = {
                    viewModel.openQuoteCard(detailNote.id)
                },
                onTogglePin = { viewModel.togglePinNote(detailNote) },
                onToggleArchive = { viewModel.toggleArchiveNote(detailNote) },
                onDelete = { viewModel.moveNoteToTrash(detailNote) },
                onRestoreFromTrash = { viewModel.restoreNoteFromTrash(detailNote.id) },
                onDeleteForever = { viewModel.permanentlyDeleteNote(detailNote) },
                onToggleReadAloud = { viewModel.toggleReadAloudNote(detailNote) },
                onExportPdf = { launchPdfExportForNote(detailNote) },
                onTogglePlayAudio = { viewModel.toggleAudioPlayback(detailNote) },
                onSeekAudio = { fraction -> viewModel.seekAudio(detailNote.id, fraction) },
                onSeekToBookmark = { markMs -> viewModel.seekAudioToBookmark(detailNote, markMs) },
                onCyclePlaybackSpeed = { viewModel.cyclePlaybackSpeed() },
                onRemoveAudioOnly = { viewModel.removeAudioOnlyForNote(detailNote.id) },
                onAppendVoiceFollowUp = {
                    viewModel.closeNoteDetail()
                    requestMicAndStartRecording(appendToNoteId = detailNote.id)
                },
                onAttachPhoto = { launchPhotoPickerForNote(detailNote.id) },
                onRemovePhoto = { viewModel.removePhotoFromNote(detailNote.id) },
                onReanalyzeWithPhoto = {
                    val matchedCustom = detailNote.customModeId?.let { cid ->
                        state.quotaState.customModes.firstOrNull { it.id == cid }
                    }
                    viewModel.reformatOrRetryNote(detailNote.id, detailNote.mode, matchedCustom)
                },
                onApplyFollowUp = { instruction ->
                    viewModel.refineNoteWithFollowUp(detailNote.id, instruction)
                },
                onToggleTaskChecked = { idx -> viewModel.toggleTaskChecked(detailNote.id, idx) },
                onAddTaskToNote = { text, priority, dueHint ->
                    viewModel.addTaskToNote(detailNote.id, text, priority, dueHint)
                },
                onDeleteTask = { idx -> viewModel.deleteTask(detailNote.id, idx) },
                onScheduleTaskToCalendar = { taskText, dueHint ->
                    val payload = CalendarActionPayload(
                        title = taskText,
                        dateHint = dueHint.ifBlank { "today" },
                        timeHint = "",
                        durationMinutes = 30,
                        notes = "From Ramble note: ${detailNote.title}"
                    )
                    val ok = AndroidActionLauncher.launchCalendarInsert(context, payload)
                    if (!ok) viewModel.postMessage(context.getString(R.string.msg_no_calendar_app))
                },
                onOpenRelatedNote = { relatedId -> viewModel.openNoteDetail(relatedId) },
                onAddToCalendar = { payload ->
                    val ok = AndroidActionLauncher.launchCalendarInsert(context, payload)
                    if (!ok) viewModel.postMessage(context.getString(R.string.msg_no_calendar_app))
                },
                onDraftEmail = { payload ->
                    val ok = AndroidActionLauncher.launchEmailDraft(context, payload)
                    if (!ok) viewModel.postMessage(context.getString(R.string.msg_no_email_app))
                },
                onExternalAiEscapeHatch = {
                    AndroidActionLauncher.shareExternalAiEscapeHatch(context, detailNote)
                    viewModel.postMessage(context.getString(R.string.msg_prompt_copied))
                }
            )
        }

        if (!isAppLocked && state.showWalkMode) {
            WalkModeOverlay(
                recordingState = state.recordingState,
                activeModeLabel = state.quotaState.activeModeDisplayLabel,
                speakerLabelsEnabled = state.quotaState.speakerLabelsEnabled,
                appendTargetNoteTitle = state.appendTargetNoteTitle,
                activeGuidedPrompt = state.activeGuidedPrompt,
                onOpenGuidedPrompts = { viewModel.setGuidedPromptsSheetVisible(true) },
                onClearGuidedPrompt = { viewModel.clearGuidedPrompt() },
                onToggleSpeakerLabels = { viewModel.setSpeakerLabelsEnabled(it) },
                onStartRecord = { requestMicAndStartRecording() },
                onPauseRecord = { viewModel.pauseRecording() },
                onResumeRecord = { viewModel.resumeRecording() },
                onDropBookmark = { viewModel.dropRecordingBookmark() },
                onStopRecord = { viewModel.stopRecording() },
                onCancelRecord = { viewModel.cancelRecording() },
                onExitWalkMode = { viewModel.setWalkModeVisible(false) }
            )
        }

        if (isAppLocked) {
            BiometricLockOverlay(
                statusMessage = biometricStatusMessage,
                onUnlockClick = { triggerBiometricUnlock() }
            )
        }
    }

    if (!isAppLocked && state.showMicPermissionRationale) {
        AlertDialog(
            onDismissRequest = { viewModel.setMicRationaleVisible(false) },
            icon = {
                Icon(
                    imageVector = Icons.Filled.Mic,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text(stringResource(R.string.mic_permission_title)) },
            text = { Text(stringResource(R.string.mic_permission_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.setMicRationaleVisible(false)
                        micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                    },
                    modifier = Modifier.testTag("grant_mic_button")
                ) {
                    Text(stringResource(R.string.mic_permission_grant))
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.setMicRationaleVisible(false) }) {
                    Text("Not now")
                }
            }
        )
    }

    if (!isAppLocked && state.showTypedRambleDialog) {
        TypedRambleDialog(
            initialMode = state.quotaState.selectedMode,
            initialCustomModeId = state.quotaState.selectedCustomModeId,
            customModes = state.quotaState.customModes,
            onDismiss = { viewModel.setTypedRambleDialogVisible(false) },
            onImportAudioFile = { launchAudioImportPicker() },
            onSubmit = { text, mode, customMode ->
                viewModel.submitTypedRamble(text, mode, customMode)
            }
        )
    }

    if (!isAppLocked && state.showCustomModeDialog) {
        CustomModeDialog(
            existingCustomModes = state.quotaState.customModes,
            onDismiss = { viewModel.setCustomModeDialogVisible(false) },
            onCreateMode = { name, instruction ->
                viewModel.createCustomMode(name, instruction)
            },
            onDeleteMode = { modeId ->
                viewModel.deleteCustomMode(modeId)
            }
        )
    }

    if (!isAppLocked && state.showInsightsSheet) {
        InsightsSheet(
            insightsState = state.insightsState,
            weeklyInsights = state.weeklyInsights,
            readAloudState = state.readAloudState,
            notes = state.notes.filter { !it.isTrashed },
            onDismiss = {
                viewModel.stopReadAloud()
                viewModel.setInsightsSheetVisible(false)
            },
            onRefreshDigest = { viewModel.generateDailyDigest() },
            onToggleReadAloudDigest = { digest -> viewModel.toggleReadAloudDigest(digest) },
            onAskQuestion = { question -> viewModel.askMyNotes(question) },
            onVoiceAskQuestion = {
                val voiceIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault())
                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Ask a question about your notes…")
                }
                runCatching { askVoiceLauncher.launch(voiceIntent) }
                    .onFailure { viewModel.postMessage("Voice recognition isn't available on this phone.") }
            },
            onToggleReadAloudAnswer = { idx, answer -> viewModel.toggleReadAloudAnswer(idx, answer) },
            onOpenCitedNote = { noteId -> viewModel.openNoteDetail(noteId) },
            onFilterByTag = { tag ->
                viewModel.selectFeedFilter(FeedFilter.Tag(tag))
                viewModel.selectTab(AppTab.FEED)
            }
        )
    }

    if (!isAppLocked && showEmptyTrashDialog) {
        AlertDialog(
            onDismissRequest = { showEmptyTrashDialog = false },
            icon = {
                Icon(
                    imageVector = Icons.Filled.DeleteForever,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error
                )
            },
            title = { Text("Empty Recently Deleted?") },
            text = {
                Text("This permanently deletes all ${state.trashedCount} trashed ${if (state.trashedCount == 1) "note" else "notes"} and their audio/photo files. This cannot be undone.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEmptyTrashDialog = false
                        viewModel.emptyTrash()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.testTag("confirm_empty_trash_button")
                ) {
                    Text("Delete Forever")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEmptyTrashDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (!isAppLocked && state.showPlansSheet) {
        val activeValueReceipt = remember(state.notes) {
            val active = state.notes.filter { !it.isTrashed }
            val taskCount = active.sumOf { it.parseTasks().size }
            val totalMinutes = (active.sumOf { it.durationMs } / 60_000L).toInt()
            Triple(active.size, taskCount, totalMinutes)
        }
        PlansAndLimitsSheet(
            quotaState = state.quotaState,
            storageSummary = state.storageSummary,
            onDismiss = { viewModel.setPlansSheetVisible(false) },
            onAddQuickSettingsTile = {
                AndroidActionLauncher.requestAddQuickSettingsTile(context) { feedback ->
                    viewModel.postMessage(feedback)
                }
            },
            onImportAudioFile = { launchAudioImportPicker() },
            onSelectThemeMode = { viewModel.setThemeMode(it) },
            onSelectTextSizeScale = { viewModel.setTextSizeScale(it) },
            onToggleAutoFiling = { viewModel.setAutoFilingEnabled(it) },
            onReplayWelcomeTour = { viewModel.replayWelcomeTour() },
            onToggleBiometricLock = { handleToggleBiometricLock(it) },
            onSelectAudioRetentionDays = { viewModel.setAudioRetentionDays(it) },
            onSelectOutputLanguage = { viewModel.setOutputLanguage(it) },
            onSaveCustomGlossary = { viewModel.saveCustomGlossary(it) },
            onToggleDailyReminder = { handleToggleDailyReminder(it) },
            onSelectReminderTime = { hour, minute ->
                viewModel.setDailyReminder(
                    enabled = state.quotaState.dailyReminderEnabled,
                    hour = hour,
                    minute = minute
                )
            },
            onSendTestReminder = { handleSendTestReminder() },
            onExportMarkdownVault = {
                val dateStamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                runCatching {
                    vaultExportLauncher.launch("ramble-vault-$dateStamp.md")
                }.onFailure {
                    viewModel.postMessage("No file picker available to export notes.")
                }
            },
            onExportJsonBackup = {
                val dateStamp = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
                runCatching {
                    jsonBackupExportLauncher.launch("ramble-backup-$dateStamp.json")
                }.onFailure {
                    viewModel.postMessage("No file picker available to save backup.")
                }
            },
            onRestoreJsonBackup = {
                runCatching {
                    jsonBackupRestoreLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                }.onFailure {
                    viewModel.postMessage("No file picker available to restore backup.")
                }
            },
            onPurgeAllRawAudio = { viewModel.purgeAllRawAudioKeepingText() },
            onToggleSimulateExceeded = { viewModel.setSimulateFreeTierExceeded(it) },
            onShareReferralForCredits = {
                AndroidActionLauncher.shareReferralInvite(context)
                viewModel.claimReferralCredits()
            },
            onSaveByokKey = { viewModel.saveByokKey(it) },
            onToggleByokEnabled = { viewModel.setByokEnabled(it) },
            onClearByokKey = { viewModel.clearByokKey() },
            onToggleEcoLiteMode = { viewModel.setEcoLiteMode(it) },
            onClaimGraceCredits = { viewModel.claimGraceCredits() },
            valueReceiptNotesCount = activeValueReceipt.first,
            valueReceiptTasksCount = activeValueReceipt.second,
            valueReceiptMinutes = activeValueReceipt.third
        )
    }

    if (!isAppLocked && state.showNotebooksDialog) {
        NotebooksDialog(
            notebooks = state.quotaState.notebooks,
            activeNotebookId = state.quotaState.activeNotebookId,
            notebookCounts = state.notebookCounts,
            totalActiveNotes = state.notes.count { !it.isArchived && !it.isTrashed },
            customModes = state.quotaState.customModes,
            onDismiss = { viewModel.setNotebooksDialogVisible(false) },
            onSelectNotebook = { viewModel.selectNotebook(it) },
            onCreateNotebook = { name, defaultMode, customModeId, color ->
                viewModel.createNotebook(name, defaultMode, customModeId, color)
            },
            onDeleteNotebook = { viewModel.deleteNotebook(it) }
        )
    }

    if (!isAppLocked && state.showGuidedPromptsSheet) {
        GuidedPromptsSheet(
            activePrompt = state.activeGuidedPrompt,
            onDismiss = { viewModel.setGuidedPromptsSheetVisible(false) },
            onSelectPrompt = { prompt -> viewModel.selectGuidedPrompt(prompt, openWalkMode = true) },
            onClearPrompt = { viewModel.clearGuidedPrompt() }
        )
    }

    val quoteNote = state.quoteCardNote
    if (!isAppLocked && quoteNote != null) {
        QuoteCardSheet(
            note = quoteNote,
            onDismiss = { viewModel.closeQuoteCard() },
            onShareImage = { bitmap, title ->
                val shared = QuoteCardRenderer.shareQuoteCardImage(context, bitmap, title)
                if (shared) {
                    viewModel.recordNoteSharedOrExported(isExport = false)
                } else {
                    viewModel.postMessage("Could not launch image share sheet.")
                }
            },
            onSavePng = { bitmap, note ->
                launchQuoteCardPngSave(bitmap, note)
            }
        )
    }

    if (!isAppLocked && showManageTagsDialog) {
        val tagCounts = remember(state.notes) {
            state.notes
                .filter { !it.isTrashed }
                .flatMap { it.parseTags() }
                .groupingBy { it }
                .eachCount()
                .entries
                .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key.lowercase() })
                .map { it.key to it.value }
        }
        ManageTagsDialog(
            tagCounts = tagCounts,
            onDismiss = { showManageTagsDialog = false },
            onRenameTag = { oldTag, newTag -> viewModel.renameTagGlobally(oldTag, newTag) },
            onDeleteTag = { tag -> viewModel.deleteTagGlobally(tag) }
        )
    }

    if (!isAppLocked && showBulkMoveDialog) {
        BulkMoveNotebookDialog(
            selectedCount = state.selectedNoteIds.size,
            notebooks = state.quotaState.notebooks,
            onDismiss = { showBulkMoveDialog = false },
            onSelectNotebook = { nbId ->
                showBulkMoveDialog = false
                viewModel.bulkMoveSelectedToNotebook(nbId)
            }
        )
    }

    if (!isAppLocked && state.showWelcomeOnboarding) {
        WelcomeOnboardingOverlay(
            currentTextSize = state.quotaState.textSizeScale,
            autoFilingEnabled = state.quotaState.autoFilingEnabled,
            onSelectTextSize = { viewModel.setTextSizeScale(it) },
            onToggleAutoFiling = { viewModel.setAutoFilingEnabled(it) },
            onFinish = { viewModel.completeOnboarding() }
        )
    }

    val pendingSuggestion = state.activeSuggestion
    if (!isAppLocked && pendingSuggestion != null && !state.showWelcomeOnboarding) {
        EngagementSuggestionDialog(
            type = pendingSuggestion,
            versionLabel = state.availableUpdateVersionName,
            onAccept = {
                viewModel.onSuggestionAccepted(pendingSuggestion)
                when (pendingSuggestion) {
                    SuggestionType.UPDATE, SuggestionType.RATE ->
                        AndroidActionLauncher.launchPlayStoreListing(context)
                    SuggestionType.SHARE ->
                        AndroidActionLauncher.shareReferralInvite(context)
                }
            },
            onLater = { viewModel.onSuggestionSnoozed(pendingSuggestion) },
            onDontAskAgain = { viewModel.onSuggestionOptedOut(pendingSuggestion) }
        )
    }
}

@Composable
private fun DailyFocusTop3Card(
    focusTasks: List<AggregatedTaskItem>,
    totalOpenCount: Int,
    onToggleTask: (noteId: Long, taskIndex: Int) -> Unit,
    onOpenNote: (Long) -> Unit,
    onSeeAllTasks: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("daily_focus_top3_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 10.dp, top = 12.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Flag,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "TODAY'S FOCUS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                TextButton(
                    onClick = onSeeAllTasks,
                    modifier = Modifier.testTag("focus_see_all_tasks_button")
                ) {
                    Text("See all ($totalOpenCount)")
                }
            }

            focusTasks.forEach { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onOpenNote(item.noteId) }
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { onToggleTask(item.noteId, item.taskIndex) },
                        modifier = Modifier.testTag("focus_task_check_${item.noteId}_${item.taskIndex}")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.CheckBoxOutlineBlank,
                            contentDescription = "Complete task ${item.text}",
                            tint = if (item.priority == TaskPriority.HIGH) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.secondary
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 8.dp)
                    ) {
                        Text(
                            text = item.text,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val meta = buildList {
                            if (item.priority == TaskPriority.HIGH) add("High")
                            if (item.dueHint.isNotBlank()) add(item.dueHint)
                            add(item.noteTitle)
                        }.joinToString(" · ")
                        Text(
                            text = meta,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BulkMoveNotebookDialog(
    selectedCount: Int,
    notebooks: List<RambleNotebook>,
    onDismiss: () -> Unit,
    onSelectNotebook: (String?) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Filled.FolderOpen,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = {
            Text("Move $selectedCount ${if (selectedCount == 1) "note" else "notes"}")
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    onClick = { onSelectNotebook(null) },
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("bulk_move_target_none")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.FolderOpen,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "No Workspace (Unassigned)",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                notebooks.forEach { nb ->
                    val accent = notebookAccentColor(nb.color)
                    Surface(
                        onClick = { onSelectNotebook(nb.id) },
                        shape = RoundedCornerShape(12.dp),
                        color = accent.copy(alpha = 0.1f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bulk_move_target_${nb.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(accent)
                            )
                            Text(
                                text = nb.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun WorkspaceSwitcherStrip(
    notebooks: List<RambleNotebook>,
    activeNotebookId: String?,
    notebookCounts: Map<String, Int>,
    onSelectNotebook: (String?) -> Unit,
    onManageNotebooks: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FilterChip(
            selected = activeNotebookId == null,
            onClick = { onSelectNotebook(null) },
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.FolderOpen,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp)
                )
            },
            label = { Text("All Workspaces") },
            modifier = Modifier.testTag("workspace_chip_all")
        )

        notebooks.forEach { nb ->
            val accent = notebookAccentColor(nb.color)
            val count = notebookCounts[nb.id] ?: 0
            val labelText = if (count > 0) "${nb.name} ($count)" else nb.name
            FilterChip(
                selected = activeNotebookId == nb.id,
                onClick = {
                    if (activeNotebookId == nb.id) onSelectNotebook(null) else onSelectNotebook(nb.id)
                },
                leadingIcon = {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(accent)
                    )
                },
                label = { Text(labelText) },
                modifier = Modifier.testTag("workspace_chip_${nb.id}")
            )
        }

        AssistChip(
            onClick = onManageNotebooks,
            leadingIcon = {
                Icon(
                    imageVector = Icons.Filled.Add,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp)
                )
            },
            label = { Text("Workspace") },
            modifier = Modifier.testTag("manage_notebooks_chip")
        )
    }
}

@Composable
private fun DailyDigestHighlightCard(
    noteCount: Int,
    headline: String?,
    onOpenInsights: () -> Unit
) {
    Surface(
        onClick = onOpenInsights,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("feed_daily_digest_card")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.daily_digest_eyebrow),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = headline ?: stringResource(R.string.daily_digest_subtitle, noteCount),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = "Open Daily Digest and Ask My Notes",
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun FeedFilterChipBar(
    selectedFilter: FeedFilter,
    availableTags: List<String>,
    pinnedCount: Int,
    archivedCount: Int,
    trashedCount: Int,
    canSelectToMerge: Boolean,
    isSelectionMode: Boolean,
    onToggleSelectionMode: () -> Unit,
    onSelectFilter: (FeedFilter) -> Unit,
    onManageTags: () -> Unit = {}
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (canSelectToMerge || isSelectionMode) {
            FilterChip(
                selected = isSelectionMode,
                onClick = onToggleSelectionMode,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.MergeType,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                },
                label = { Text(if (isSelectionMode) "Done" else "Merge") },
                modifier = Modifier.testTag("toggle_merge_selection_chip")
            )
        }

        FilterChip(
            selected = selectedFilter == FeedFilter.All,
            onClick = { onSelectFilter(FeedFilter.All) },
            label = { Text("All") },
            modifier = Modifier.testTag("filter_chip_all")
        )

        if (pinnedCount > 0 || selectedFilter == FeedFilter.Pinned) {
            FilterChip(
                selected = selectedFilter == FeedFilter.Pinned,
                onClick = { onSelectFilter(FeedFilter.Pinned) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.PushPin,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                },
                label = { Text("Pinned ($pinnedCount)") },
                modifier = Modifier.testTag("filter_chip_pinned")
            )
        }

        availableTags.forEach { tag ->
            FilterChip(
                selected = selectedFilter == FeedFilter.Tag(tag),
                onClick = {
                    if (selectedFilter == FeedFilter.Tag(tag)) {
                        onSelectFilter(FeedFilter.All)
                    } else {
                        onSelectFilter(FeedFilter.Tag(tag))
                    }
                },
                label = { Text("#$tag") },
                modifier = Modifier.testTag("filter_chip_tag_${tag.lowercase()}")
            )
        }

        if (availableTags.isNotEmpty()) {
            AssistChip(
                onClick = onManageTags,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Label,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                },
                label = { Text("Tags") },
                modifier = Modifier.testTag("manage_tags_chip")
            )
        }

        if (archivedCount > 0 || selectedFilter == FeedFilter.Archived) {
            FilterChip(
                selected = selectedFilter == FeedFilter.Archived,
                onClick = { onSelectFilter(FeedFilter.Archived) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Archive,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                },
                label = { Text("Archived ($archivedCount)") },
                modifier = Modifier.testTag("filter_chip_archived")
            )
        }

        if (trashedCount > 0 || selectedFilter == FeedFilter.Trash) {
            FilterChip(
                selected = selectedFilter == FeedFilter.Trash,
                onClick = { onSelectFilter(FeedFilter.Trash) },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                },
                label = { Text("Trash ($trashedCount)") },
                modifier = Modifier.testTag("filter_chip_trash")
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SwipeActionBackground(
    direction: SwipeToDismissBoxValue,
    isPinned: Boolean,
    isArchived: Boolean
) {
    val isPinSwipe = direction == SwipeToDismissBoxValue.StartToEnd
    val isArchiveSwipe = direction == SwipeToDismissBoxValue.EndToStart

    val bgColor = when {
        isPinSwipe -> MaterialTheme.colorScheme.secondaryContainer
        isArchiveSwipe -> MaterialTheme.colorScheme.tertiaryContainer
        else -> Color.Transparent
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .clip(MaterialTheme.shapes.medium)
            .background(bgColor)
            .padding(horizontal = 20.dp),
        contentAlignment = if (isPinSwipe) Alignment.CenterStart else Alignment.CenterEnd
    ) {
        if (isPinSwipe) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.PushPin,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (isPinned) "Unpin" else "Pin to Top",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        } else if (isArchiveSwipe) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (isArchived) "Restore" else "Archive",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onTertiaryContainer
                )
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    imageVector = if (isArchived) Icons.Filled.Unarchive else Icons.Filled.Archive,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary
                )
            }
        }
    }
}

@Composable
private fun RambleTopHeader(
    selectedTab: AppTab,
    openTaskCount: Int,
    quotaState: QuotaState,
    isSearchActive: Boolean,
    searchQuery: String,
    searchFilters: SearchFilters,
    filteredResultCount: Int,
    onSelectTab: (AppTab) -> Unit,
    onSearchToggle: (Boolean) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onSelectDateRange: (DateRangeFilter) -> Unit,
    onSelectModeFilter: (String?) -> Unit,
    onToggleHasAudio: () -> Unit,
    onToggleHasOpenTasks: () -> Unit,
    onToggleHasPhoto: () -> Unit,
    onClearSearchFilters: () -> Unit,
    onOpenInsights: () -> Unit,
    onOpenPlans: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .displayCutoutPadding()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (quotaState.hasCustomOutputLanguage) {
                            stringResource(R.string.header_subtitle_lang, quotaState.outputLanguage)
                        } else {
                            stringResource(R.string.header_subtitle_default)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (quotaState.hasCustomOutputLanguage) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    onClick = onOpenPlans,
                    shape = RoundedCornerShape(24.dp),
                    color = when {
                        quotaState.byokActive -> MaterialTheme.colorScheme.secondaryContainer
                        quotaState.isOutOfCredits -> MaterialTheme.colorScheme.tertiaryContainer
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    border = BorderStroke(
                        1.dp,
                        when {
                            quotaState.byokActive -> MaterialTheme.colorScheme.secondary.copy(alpha = 0.4f)
                            quotaState.isOutOfCredits -> MaterialTheme.colorScheme.tertiary.copy(alpha = 0.5f)
                            else -> MaterialTheme.colorScheme.outlineVariant
                        }
                    ),
                    modifier = Modifier.testTag("header_quota_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (quotaState.byokActive) {
                            Icon(
                                imageVector = Icons.Filled.Key,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = stringResource(R.string.quota_byok_active),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                maxLines = 1
                            )
                        } else if (quotaState.isOutOfCredits) {
                            Text(
                                text = stringResource(R.string.quota_free_mode),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onTertiaryContainer,
                                maxLines = 1
                            )
                        } else {
                            Text(
                                text = stringResource(R.string.quota_credits_left, quotaState.totalRemainingCredits),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(2.dp))

                IconButton(
                    onClick = onOpenInsights,
                    modifier = Modifier.testTag("insights_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AutoAwesome,
                        contentDescription = stringResource(R.string.cd_open_insights),
                        tint = MaterialTheme.colorScheme.secondary
                    )
                }

                IconButton(
                    onClick = { onSearchToggle(!isSearchActive) },
                    modifier = Modifier.testTag("search_toggle_button")
                ) {
                    Icon(
                        imageVector = if (isSearchActive) Icons.Filled.Close else Icons.Filled.Search,
                        contentDescription = stringResource(
                            if (isSearchActive) R.string.cd_clear_search else R.string.cd_search_notes
                        )
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Tactile Editorial Feed | Tasks Inbox Segmented Pill Bar (keeps bottom dedicated to RecordDock)
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 720.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                HeaderTabPill(
                    label = stringResource(R.string.tab_feed),
                    badgeCount = null,
                    selected = selectedTab == AppTab.FEED,
                    onClick = { onSelectTab(AppTab.FEED) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tab_feed_button")
                )
                HeaderTabPill(
                    label = stringResource(R.string.tab_tasks),
                    badgeCount = openTaskCount.takeIf { it > 0 },
                    selected = selectedTab == AppTab.TASKS,
                    onClick = { onSelectTab(AppTab.TASKS) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tab_tasks_button")
                )
            }
        }

        AnimatedVisibility(visible = isSearchActive || (selectedTab == AppTab.FEED && !searchFilters.isEmpty)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(top = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (isSearchActive) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text(stringResource(R.string.search_placeholder)) },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("search_notes_input")
                    )
                }

                // Smart Search Filter Strip (note-only filters hidden on Tasks tab)
                if (selectedTab == AppTab.FEED) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!searchFilters.isEmpty) {
                            AssistChip(
                                onClick = onClearSearchFilters,
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.Close,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp)
                                    )
                                },
                                label = { Text("Clear (${searchFilters.activeCount})") },
                                modifier = Modifier.testTag("search_filter_clear")
                            )
                        }

                        listOf(
                            DateRangeFilter.TODAY,
                            DateRangeFilter.LAST_7_DAYS,
                            DateRangeFilter.LAST_30_DAYS
                        ).forEach { range ->
                            FilterChip(
                                selected = searchFilters.dateRange == range,
                                onClick = { onSelectDateRange(range) },
                                label = { Text(range.label) },
                                modifier = Modifier.testTag("search_filter_date_${range.name.lowercase()}")
                            )
                        }

                        FilterChip(
                            selected = searchFilters.hasAudioOnly,
                            onClick = onToggleHasAudio,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.GraphicEq,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            label = { Text("Has Audio") },
                            modifier = Modifier.testTag("search_filter_audio")
                        )

                        FilterChip(
                            selected = searchFilters.hasOpenTasksOnly,
                            onClick = onToggleHasOpenTasks,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Checklist,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            label = { Text("Open Tasks") },
                            modifier = Modifier.testTag("search_filter_tasks")
                        )

                        FilterChip(
                            selected = searchFilters.hasPhotoOnly,
                            onClick = onToggleHasPhoto,
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.Image,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                            },
                            label = { Text("Has Photo") },
                            modifier = Modifier.testTag("search_filter_photo")
                        )

                        OutputMode.entries.forEach { mode ->
                            FilterChip(
                                selected = searchFilters.modeKey == mode.key,
                                onClick = { onSelectModeFilter(mode.key) },
                                label = { Text(mode.label) },
                                modifier = Modifier.testTag("search_filter_mode_${mode.key}")
                            )
                        }
                    }
                }

                if (searchQuery.isNotBlank() || (selectedTab == AppTab.FEED && !searchFilters.isEmpty)) {
                    val unitLabel = if (selectedTab == AppTab.TASKS) {
                        if (filteredResultCount == 1) "task" else "tasks"
                    } else {
                        if (filteredResultCount == 1) "note" else "notes"
                    }
                    Text(
                        text = "$filteredResultCount matching $unitLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .padding(start = 4.dp)
                            .testTag("search_result_count_label")
                    )
                }
            }
        }
    }
}

@Composable
private fun HeaderTabPill(
    label: String,
    badgeCount: Int?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surface.copy(alpha = 0f),
        shadowElevation = if (selected) 2.dp else 0.dp,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (badgeCount != null) {
                Spacer(modifier = Modifier.width(6.dp))
                Surface(
                    shape = CircleShape,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                ) {
                    Text(
                        text = badgeCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSecondary,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyWalkState(
    onOpenTypedRamble: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shadowElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(186.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_walk_1798043355706),
                contentDescription = "Sunlit walking path with soundwaves transforming into crisp action cards",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(24.dp))
            )
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            text = stringResource(R.string.empty_title),
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            text = stringResource(R.string.empty_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedButton(
            onClick = onOpenTypedRamble,
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier.testTag("empty_type_ramble_button")
        ) {
            Icon(
                imageVector = Icons.Filled.EditNote,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.empty_try_sample))
        }
    }
}
