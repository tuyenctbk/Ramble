package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.webkit.MimeTypeMap
import com.example.actions.NotePdfExporter
import com.example.ai.AiPolishOutcome
import com.example.ai.AskNotesAnswer
import com.example.ai.DailyDigestResult
import com.example.ai.GeminiRambleService
import com.example.ai.GuidedWalkPrompt
import com.example.ai.LocalTranscriptCleaner
import com.example.ai.RamblePolishWorker
import com.example.ai.SmartAutoFiler
import com.example.ai.SynthesisOutcome
import com.example.data.local.AppThemeMode
import com.example.data.local.CustomOutputMode
import com.example.data.local.NotebookColor
import com.example.data.local.OutputMode
import com.example.data.local.PolishStatus
import com.example.data.local.QuotaPreferences
import com.example.data.local.QuotaState
import com.example.data.local.RambleDatabase
import com.example.data.local.RambleNoteEntity
import com.example.data.local.RambleNotebook
import com.example.data.local.TaskMeta
import com.example.data.local.TaskPriority
import com.example.data.local.TextSizeScale
import com.example.widget.RambleTasksWidgetProvider
import com.example.worker.AudioRetentionWorker
import com.example.worker.DailyReminderWorker
import com.example.worker.TaskReminderWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar

sealed interface SaveAndPolishFeedback {
    data class Polished(
        val title: String,
        val usedByok: Boolean,
        val autoFiledNotebookName: String? = null
    ) : SaveAndPolishFeedback
    data class SavedQuotaFallback(
        val noteId: Long,
        val autoFiledNotebookName: String? = null
    ) : SaveAndPolishFeedback
    data class QueuedForRetry(val noteId: Long, val reason: String) : SaveAndPolishFeedback
    data class LocalFallbackWithError(val noteId: Long, val errorMessage: String) : SaveAndPolishFeedback
}

data class AudioStorageSummary(
    val audioFileCount: Int = 0,
    val totalAudioBytes: Long = 0L,
    val notesCount: Int = 0
)

class RambleRepository(
    private val context: Context,
    private val database: RambleDatabase = RambleDatabase.getInstance(context),
    private val quotaPreferences: QuotaPreferences = QuotaPreferences(context),
    private val geminiService: GeminiRambleService = GeminiRambleService()
) {
    private val dao = database.rambleNoteDao()

    val notes: Flow<List<RambleNoteEntity>> = dao.observeAllNotes()
    val quotaState: Flow<QuotaState> = quotaPreferences.quotaState

    suspend fun setSelectedMode(mode: OutputMode) = quotaPreferences.setSelectedMode(mode)
    suspend fun setSelectedCustomMode(customModeId: String) = quotaPreferences.setSelectedCustomMode(customModeId)
    suspend fun addCustomMode(name: String, instruction: String) = quotaPreferences.addCustomMode(name, instruction)
    suspend fun deleteCustomMode(customModeId: String) = quotaPreferences.deleteCustomMode(customModeId)
    suspend fun selectNotebook(notebookId: String?): RambleNotebook? = quotaPreferences.selectNotebook(notebookId)
    suspend fun createNotebook(
        name: String,
        defaultMode: OutputMode,
        defaultCustomModeId: String? = null,
        color: NotebookColor = NotebookColor.TERRACOTTA
    ): RambleNotebook = quotaPreferences.createNotebook(name, defaultMode, defaultCustomModeId, color)

    suspend fun deleteNotebook(notebookId: String) {
        quotaPreferences.deleteNotebook(notebookId)
        dao.clearNotebookId(notebookId)
    }

    suspend fun assignNoteToNotebook(noteId: Long, notebookId: String?) {
        dao.setNotebook(noteId, notebookId)
    }

    suspend fun setOutputLanguage(language: String) = quotaPreferences.setOutputLanguage(language)
    suspend fun setCustomGlossary(glossary: String) = quotaPreferences.setCustomGlossary(glossary)
    suspend fun setDailyReminder(enabled: Boolean, hour: Int? = null, minute: Int? = null) {
        quotaPreferences.setDailyReminder(enabled, hour, minute)
        val updated = quotaPreferences.currentState()
        if (updated.dailyReminderEnabled) {
            DailyReminderWorker.schedule(context, updated.dailyReminderHour, updated.dailyReminderMinute)
        } else {
            DailyReminderWorker.cancel(context)
        }
    }
    suspend fun sendTestReminderNow(): Boolean =
        DailyReminderWorker.postReminderNotification(context, forceWhenEmpty = true)

    suspend fun setThemeMode(mode: AppThemeMode) = quotaPreferences.setThemeMode(mode)
    suspend fun setTextSizeScale(scale: TextSizeScale) = quotaPreferences.setTextSizeScale(scale)
    suspend fun setAutoFilingEnabled(enabled: Boolean) = quotaPreferences.setAutoFilingEnabled(enabled)
    suspend fun setHasSeenOnboarding(seen: Boolean) = quotaPreferences.setHasSeenOnboarding(seen)
    suspend fun setEcoLiteMode(enabled: Boolean) = quotaPreferences.setEcoLiteMode(enabled)
    suspend fun claimGraceCredits(amount: Int = 3): Boolean = quotaPreferences.claimGraceCredits(amount)

    suspend fun setTaskReminder(
        noteId: Long,
        taskIndex: Int,
        taskText: String,
        noteTitle: String,
        triggerAtMillis: Long?
    ) {
        quotaPreferences.setTaskReminder(noteId, taskIndex, triggerAtMillis)
        if (triggerAtMillis == null || triggerAtMillis <= 0L) {
            TaskReminderWorker.cancel(context, noteId, taskIndex)
        } else {
            TaskReminderWorker.schedule(context, noteId, taskIndex, taskText, noteTitle, triggerAtMillis)
        }
    }

    suspend fun createStarterSampleNote(): Long {
        val sampleTasks = listOf(
            "Tap the bell icon to try a 1-hour reminder",
            "Try the Read Aloud button inside this note",
            "Tap the red mic button for your first real walk note"
        )
        val sampleMeta = mapOf(
            0 to TaskMeta(priority = TaskPriority.HIGH, dueHint = "Today"),
            1 to TaskMeta(priority = TaskPriority.MEDIUM, dueHint = "Today")
        )
        val insertedId = dao.insert(
            RambleNoteEntity(
                title = "Welcome to Ramble — Sample Note",
                modeKey = OutputMode.BULLETS.key,
                statusKey = PolishStatus.RAW_LOCAL.key,
                statusDetail = "Sample starter note (0 AI credits used)",
                rawTranscript = "Hey, quick welcome test! Today I want to try setting a reminder on a task, listen to this note read aloud, and then record my first real voice note while walking.",
                formattedBody = "• Tap the red mic button anytime to think out loud—even offline.\n• Ramble turns rough speech into clean notes, checklists, calendar events, and email drafts.\n• Long-press the Ramble app icon on your home screen for 1-tap shortcuts, or add the Today's Tasks widget.",
                bulletsJson = RambleNoteEntity.encodeStringList(
                    listOf(
                        "Tap the red mic button anytime to think out loud—even offline.",
                        "Ramble turns rough speech into clean notes, checklists, calendar events, and email drafts.",
                        "Long-press the Ramble app icon for 1-tap shortcuts or add the Today's Tasks widget."
                    )
                ),
                tasksJson = RambleNoteEntity.encodeStringList(sampleTasks),
                taskMetaJson = RambleNoteEntity.encodeTaskMetaMap(sampleMeta),
                tagsJson = RambleNoteEntity.encodeStringList(listOf("Welcome", "Tips")),
                modelUsed = "Starter Sample",
                notebookId = "nb_ideas"
            )
        )
        RambleTasksWidgetProvider.refreshAll(context)
        return insertedId
    }

    suspend fun setBiometricLockEnabled(enabled: Boolean) = quotaPreferences.setBiometricLockEnabled(enabled)
    suspend fun setAudioRetentionDays(days: Int): Int {
        quotaPreferences.setAudioRetentionDays(days)
        AudioRetentionWorker.syncSchedule(context, days)
        return if (days > 0) AudioRetentionWorker.purgeExpiredAudioNow(context, days) else 0
    }
    suspend fun setSpeakerLabelsEnabled(enabled: Boolean) = quotaPreferences.setSpeakerLabelsEnabled(enabled)

    suspend fun setSimulateFreeTierExceeded(enabled: Boolean) = quotaPreferences.setSimulateFreeTierExceeded(enabled)
    suspend fun claimReferralBonus() = quotaPreferences.claimReferralBonus(10)
    suspend fun saveByokKey(rawKey: String) = quotaPreferences.saveByokKey(rawKey)
    suspend fun setByokEnabled(enabled: Boolean) = quotaPreferences.setByokEnabled(enabled)
    suspend fun clearByokKey() = quotaPreferences.clearByokKey()

    suspend fun importAudioFromUri(
        uri: Uri,
        mode: OutputMode,
        customMode: CustomOutputMode? = null
    ): SaveAndPolishFeedback {
        val copied = withContext(Dispatchers.IO) {
            val resolver = context.contentResolver
            val mimeType = resolver.getType(uri).orEmpty()
            val extension = MimeTypeMap.getSingleton()
                .getExtensionFromMimeType(mimeType)
                ?.takeIf { it.isNotBlank() }
                ?: uri.lastPathSegment?.substringAfterLast('.', "")
                    ?.takeIf { it.length in 2..5 && it.all { ch -> ch.isLetterOrDigit() } }
                ?: "m4a"

            val dir = File(context.filesDir, "rambles").apply { mkdirs() }
            val destFile = File(dir, "imported_${System.currentTimeMillis()}.$extension")

            val maxBytes = 18L * 1024L * 1024L
            var totalBytes = 0L
            val ok = runCatching {
                resolver.openInputStream(uri)?.use { input ->
                    destFile.outputStream().use { output ->
                        val buffer = ByteArray(8 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            totalBytes += read
                            if (totalBytes > maxBytes) {
                                throw IllegalStateException("Audio file is larger than 18 MB limit.")
                            }
                            output.write(buffer, 0, read)
                        }
                    }
                } ?: throw IllegalStateException("Could not read shared audio file.")
            }

            if (ok.isFailure || totalBytes <= 0L) {
                runCatching { destFile.delete() }
                return@withContext Result.failure<Triple<String, Long, Long>>(
                    ok.exceptionOrNull() ?: IllegalStateException("Audio file was empty.")
                )
            }

            val durationMs = runCatching {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(destFile.absolutePath)
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                        ?.toLongOrNull()
                        ?: 0L
                } finally {
                    retriever.release()
                }
            }.getOrDefault(0L)

            Result.success(Triple(destFile.absolutePath, durationMs, totalBytes))
        }

        val (path, durationMs, sizeBytes) = copied.getOrElse { err ->
            return SaveAndPolishFeedback.LocalFallbackWithError(
                noteId = -1L,
                errorMessage = err.localizedMessage ?: "Unable to import shared audio."
            )
        }

        return captureAndPolishAudio(
            audioFilePath = path,
            durationMs = durationMs,
            sizeBytes = sizeBytes,
            mode = mode,
            customMode = customMode
        )
    }

    suspend fun captureAndPolishAudio(
        audioFilePath: String,
        durationMs: Long,
        sizeBytes: Long,
        mode: OutputMode,
        customMode: CustomOutputMode? = null,
        bookmarksMs: List<Long> = emptyList(),
        guidedPrompt: GuidedWalkPrompt? = null
    ): SaveAndPolishFeedback {
        val localInitial = LocalTranscriptCleaner.cleanAndFormat("", mode)
        val quota = quotaPreferences.currentState()
        val initialStatus = if (quota.isOutOfCredits) {
            PolishStatus.QUOTA_EXCEEDED_LOCAL
        } else {
            PolishStatus.PROCESSING
        }
        val modeKey = customMode?.modeKey ?: mode.key

        val insertedId = dao.insert(
            RambleNoteEntity(
                title = guidedPrompt?.title ?: "Walking Voice Note",
                modeKey = modeKey,
                statusKey = initialStatus.key,
                statusDetail = if (quota.isOutOfCredits) {
                    "Monthly free AI credits used — audio saved safely on device."
                } else {
                    if (guidedPrompt != null) "Structuring ${guidedPrompt.title} with Gemini…" else "Polishing audio with Gemini…"
                },
                audioFilePath = audioFilePath,
                durationMs = durationMs,
                audioSizeBytes = sizeBytes,
                formattedBody = localInitial.formattedBody,
                tagsJson = RambleNoteEntity.encodeStringList(localInitial.tags),
                bookmarksJson = RambleNoteEntity.encodeLongList(bookmarksMs),
                modelUsed = localInitial.modelUsed,
                notebookId = quota.activeNotebookId
            )
        )

        if (quota.isOutOfCredits) {
            return SaveAndPolishFeedback.SavedQuotaFallback(insertedId)
        }

        return polishExistingNote(insertedId, mode, customMode, guidedPrompt?.aiDirective)
    }

    suspend fun captureAndPolishTextRamble(
        rawRamble: String,
        mode: OutputMode,
        customMode: CustomOutputMode? = null,
        forceFreeLocalOnly: Boolean = false,
        guidedPrompt: GuidedWalkPrompt? = null
    ): SaveAndPolishFeedback {
        val localCleaned = LocalTranscriptCleaner.cleanAndFormat(rawRamble, mode)
        val quota = quotaPreferences.currentState()
        val useLocalOnly = forceFreeLocalOnly || quota.isOutOfCredits
        val initialStatus = when {
            forceFreeLocalOnly -> PolishStatus.RAW_LOCAL
            quota.isOutOfCredits -> PolishStatus.QUOTA_EXCEEDED_LOCAL
            else -> PolishStatus.PROCESSING
        }
        val modeKey = customMode?.modeKey ?: mode.key

        val suggestedNotebook = if (quota.activeNotebookId == null && quota.autoFilingEnabled) {
            SmartAutoFiler.suggestNotebook(
                title = localCleaned.title,
                body = localCleaned.formattedBody,
                transcript = rawRamble,
                tags = localCleaned.tags,
                tasks = localCleaned.tasks,
                notebooks = quota.notebooks
            )
        } else null

        val insertedId = dao.insert(
            RambleNoteEntity(
                title = localCleaned.title,
                modeKey = modeKey,
                statusKey = initialStatus.key,
                statusDetail = when {
                    forceFreeLocalOnly -> "Captured via free voice typing."
                    quota.isOutOfCredits -> "Saved offline with free cleanup."
                    else -> "Polishing note…"
                },
                rawTranscript = rawRamble.trim(),
                formattedBody = localCleaned.formattedBody,
                bulletsJson = RambleNoteEntity.encodeStringList(localCleaned.bullets),
                tasksJson = RambleNoteEntity.encodeStringList(localCleaned.tasks),
                taskMetaJson = RambleNoteEntity.encodeTaskMetaMap(localCleaned.taskMeta),
                tagsJson = RambleNoteEntity.encodeStringList(localCleaned.tags),
                calendarJson = RambleNoteEntity.encodeCalendarAction(localCleaned.calendarEvent),
                emailJson = RambleNoteEntity.encodeEmailAction(localCleaned.emailDraft),
                socialPost = localCleaned.socialPost,
                modelUsed = if (forceFreeLocalOnly) "Voice Typing (Free)" else localCleaned.modelUsed,
                notebookId = quota.activeNotebookId ?: suggestedNotebook?.id
            )
        )
        RambleTasksWidgetProvider.refreshAll(context)

        if (useLocalOnly) {
            return SaveAndPolishFeedback.SavedQuotaFallback(
                noteId = insertedId,
                autoFiledNotebookName = suggestedNotebook?.name
            )
        }

        return polishExistingNote(insertedId, mode, customMode, guidedPrompt?.aiDirective)
    }

    suspend fun polishExistingNote(
        noteId: Long,
        targetMode: OutputMode,
        customMode: CustomOutputMode? = null,
        guidedPromptDirective: String? = null
    ): SaveAndPolishFeedback {
        val existing = dao.getNoteById(noteId)
            ?: return SaveAndPolishFeedback.LocalFallbackWithError(noteId, "Note not found.")

        val quota = quotaPreferences.currentState()
        val resolvedCustomMode = customMode ?: existing.customModeId?.let { id ->
            quota.customModes.firstOrNull { it.id == id }
        }
        val targetModeKey = resolvedCustomMode?.modeKey ?: targetMode.key

        if (quota.isOutOfCredits) {
            val localFallback = LocalTranscriptCleaner.cleanAndFormat(existing.rawTranscript, targetMode)
            dao.update(
                existing.copy(
                    modeKey = targetModeKey,
                    statusKey = PolishStatus.QUOTA_EXCEEDED_LOCAL.key,
                    statusDetail = "Monthly free AI credits used — re-formatted locally for free.",
                    title = if (existing.rawTranscript.isNotBlank()) localFallback.title else existing.title,
                    formattedBody = localFallback.formattedBody,
                    bulletsJson = RambleNoteEntity.encodeStringList(localFallback.bullets),
                    tasksJson = RambleNoteEntity.encodeStringList(localFallback.tasks),
                    taskMetaJson = RambleNoteEntity.encodeTaskMetaMap(localFallback.taskMeta),
                    tagsJson = RambleNoteEntity.encodeStringList(localFallback.tags),
                    calendarJson = RambleNoteEntity.encodeCalendarAction(localFallback.calendarEvent),
                    emailJson = RambleNoteEntity.encodeEmailAction(localFallback.emailDraft),
                    socialPost = localFallback.socialPost,
                    modelUsed = localFallback.modelUsed,
                    updatedAt = System.currentTimeMillis()
                )
            )
            return SaveAndPolishFeedback.SavedQuotaFallback(noteId)
        }

        dao.update(
            existing.copy(
                modeKey = targetModeKey,
                statusKey = PolishStatus.PROCESSING.key,
                statusDetail = "Polishing with Gemini…",
                updatedAt = System.currentTimeMillis()
            )
        )

        val byokKey = if (quota.byokActive) quotaPreferences.readDecryptedByokKey() else null

        return handleOutcome(
            existing = existing,
            targetMode = targetMode,
            targetModeKey = targetModeKey,
            outcome = geminiService.polishRamble(
                audioFilePath = existing.audioFilePath,
                rawTranscript = existing.rawTranscript,
                mode = targetMode,
                customMode = resolvedCustomMode,
                photoFilePath = existing.photoFilePath,
                bookmarksMs = existing.parseBookmarksMs(),
                speakerLabelsEnabled = quota.speakerLabelsEnabled,
                guidedPromptDirective = guidedPromptDirective,
                outputLanguage = quota.outputLanguage,
                customGlossary = quota.customGlossary,
                byokApiKey = byokKey,
                preferEconomyLite = quota.ecoLiteMode || quota.isApproachingLimit
            )
        )
    }

    suspend fun attachPhotoToNote(
        noteId: Long,
        sourceUri: Uri,
        autoAnalyzeWithAi: Boolean = true
    ): Result<SaveAndPolishFeedback?> {
        val existing = dao.getNoteById(noteId)
            ?: return Result.failure(IllegalStateException("Note not found."))

        val savedPath = withContext(Dispatchers.IO) {
            runCatching {
                val resolver = context.contentResolver
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                resolver.openInputStream(sourceUri)?.use { input ->
                    BitmapFactory.decodeStream(input, null, boundsOpts)
                }
                val maxDim = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
                var sampleSize = 1
                while (maxDim / sampleSize > 1600) {
                    sampleSize *= 2
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val bitmap = resolver.openInputStream(sourceUri)?.use { input ->
                    BitmapFactory.decodeStream(input, null, decodeOpts)
                } ?: throw IllegalStateException("Could not decode selected photo.")

                val dir = File(context.filesDir, "ramble_images").apply { mkdirs() }
                val outFile = File(dir, "photo_${noteId}_${System.currentTimeMillis()}.jpg")
                FileOutputStream(outFile).use { fos ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 86, fos)
                }
                bitmap.recycle()
                outFile.absolutePath
            }
        }.getOrElse { err ->
            return Result.failure(err)
        }

        // Remove older photo if replacing
        existing.photoFilePath?.let { oldPath ->
            if (oldPath != savedPath) runCatching { File(oldPath).delete() }
        }

        dao.update(
            existing.copy(
                photoFilePath = savedPath,
                updatedAt = System.currentTimeMillis()
            )
        )

        if (!autoAnalyzeWithAi) {
            return Result.success(null)
        }

        val quota = quotaPreferences.currentState()
        if (quota.isOutOfCredits) {
            return Result.success(SaveAndPolishFeedback.SavedQuotaFallback(noteId))
        }
        val matchedCustom = existing.customModeId?.let { cid ->
            quota.customModes.firstOrNull { it.id == cid }
        }
        return Result.success(polishExistingNote(noteId, existing.mode, matchedCustom))
    }

    suspend fun removePhotoFromNote(noteId: Long) = withContext(Dispatchers.IO) {
        val existing = dao.getNoteById(noteId) ?: return@withContext
        existing.photoFilePath?.let { path ->
            runCatching { File(path).delete() }
        }
        dao.update(
            existing.copy(
                photoFilePath = null,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun appendVoiceFollowUpToNote(
        noteId: Long,
        followUpAudioPath: String,
        durationMs: Long,
        sizeBytes: Long,
        bookmarksMs: List<Long> = emptyList()
    ): SaveAndPolishFeedback {
        val existing = dao.getNoteById(noteId)
            ?: return captureAndPolishAudio(
                audioFilePath = followUpAudioPath,
                durationMs = durationMs,
                sizeBytes = sizeBytes,
                mode = quotaPreferences.currentState().selectedMode,
                customMode = quotaPreferences.currentState().activeCustomMode,
                bookmarksMs = bookmarksMs
            )

        val quota = quotaPreferences.currentState()
        val matchedCustom = existing.customModeId?.let { cid ->
            quota.customModes.firstOrNull { it.id == cid }
        }

        // Replace audio pointer with latest follow-up clip if previous audio is missing,
        // or keep existing audio clean if user wants playback of the newly appended recording.
        existing.audioFilePath?.let { oldPath ->
            if (oldPath != followUpAudioPath) {
                runCatching { File(oldPath).delete() }
            }
        }

        val updatedWithAudio = existing.copy(
            audioFilePath = followUpAudioPath,
            durationMs = existing.durationMs + durationMs,
            audioSizeBytes = sizeBytes,
            bookmarksJson = RambleNoteEntity.encodeLongList(bookmarksMs),
            updatedAt = System.currentTimeMillis()
        )

        if (quota.isOutOfCredits) {
            val appendedTranscript = buildString {
                if (existing.rawTranscript.isNotBlank()) {
                    appendLine(existing.rawTranscript)
                    appendLine()
                }
                append("[Voice follow-up recorded (${durationMs / 1000}s) — saved locally on device]")
            }.trim()
            dao.update(
                updatedWithAudio.copy(
                    statusKey = PolishStatus.QUOTA_EXCEEDED_LOCAL.key,
                    statusDetail = "Voice follow-up saved locally (monthly AI credits used).",
                    rawTranscript = appendedTranscript
                )
            )
            return SaveAndPolishFeedback.SavedQuotaFallback(noteId)
        }

        dao.update(
            updatedWithAudio.copy(
                statusKey = PolishStatus.PROCESSING.key,
                statusDetail = "Merging voice follow-up with Gemini…"
            )
        )

        val byokKey = if (quota.byokActive) quotaPreferences.readDecryptedByokKey() else null
        return handleOutcome(
            existing = updatedWithAudio,
            targetMode = existing.mode,
            targetModeKey = existing.modeKey,
            outcome = geminiService.appendVoiceFollowUp(
                existingNote = updatedWithAudio,
                followUpAudioPath = followUpAudioPath,
                customMode = matchedCustom,
                bookmarksMs = bookmarksMs,
                speakerLabelsEnabled = quota.speakerLabelsEnabled,
                outputLanguage = quota.outputLanguage,
                customGlossary = quota.customGlossary,
                byokApiKey = byokKey,
                preferEconomyLite = quota.ecoLiteMode || quota.isApproachingLimit
            )
        )
    }

    suspend fun exportFullBackupToUri(uri: Uri): Pair<Boolean, Int> = withContext(Dispatchers.IO) {
        val allNotes = dao.observeAllNotes().first().filter { !it.isTrashed }
        val quota = quotaPreferences.currentState()
        val ok = RambleBackupManager.writeBackupToUri(context, uri, allNotes, quota)
        ok to allNotes.size
    }

    suspend fun exportNotePdfToUri(uri: Uri, note: RambleNoteEntity): Boolean = withContext(Dispatchers.IO) {
        NotePdfExporter.writeNotePdfToUri(context, uri, note)
    }

    suspend fun restoreFullBackupFromUri(uri: Uri): Result<BackupRestoreSummary> = withContext(Dispatchers.IO) {
        val parsed = RambleBackupManager.readBackupFromUri(context, uri)
            .getOrElse { return@withContext Result.failure(it) }

        val addedModes = quotaPreferences.restoreBackupPreferences(
            restoredCustomModes = parsed.customModes,
            restoredNotebooks = parsed.notebooks,
            outputLanguage = parsed.outputLanguage,
            customGlossary = parsed.customGlossary,
            themeMode = parsed.themeMode,
            audioRetentionDays = parsed.audioRetentionDays,
            dailyReminderEnabled = parsed.dailyReminderEnabled,
            dailyReminderHour = parsed.dailyReminderHour,
            dailyReminderMinute = parsed.dailyReminderMinute
        )

        parsed.audioRetentionDays?.let { days ->
            AudioRetentionWorker.syncSchedule(context, days)
        }

        val existingNotes = dao.observeAllNotes().first()
        val existingSignatures = existingNotes
            .map { "${it.createdAt}|${it.title.trim().lowercase()}" }
            .toMutableSet()

        var imported = 0
        var skipped = 0
        parsed.notes.forEach { candidate ->
            val sig = "${candidate.createdAt}|${candidate.title.trim().lowercase()}"
            if (sig in existingSignatures) {
                skipped++
            } else {
                dao.insert(candidate.copy(id = 0L))
                existingSignatures.add(sig)
                imported++
            }
        }

        Result.success(
            BackupRestoreSummary(
                notesImported = imported,
                notesSkipped = skipped,
                customModesAdded = addedModes
            )
        )
    }

    suspend fun applyFollowUpRefinement(
        noteId: Long,
        instruction: String
    ): SaveAndPolishFeedback {
        val existing = dao.getNoteById(noteId)
            ?: return SaveAndPolishFeedback.LocalFallbackWithError(noteId, "Note not found.")

        val quota = quotaPreferences.currentState()
        if (quota.isOutOfCredits) {
            val localRefined = LocalTranscriptCleaner.applyLocalFollowUp(
                rawTranscript = existing.rawTranscript,
                currentBody = existing.formattedBody,
                mode = existing.mode,
                instruction = instruction
            )
            dao.update(
                existing.copy(
                    statusKey = PolishStatus.QUOTA_EXCEEDED_LOCAL.key,
                    statusDetail = "Refined locally for free (monthly AI credits used).",
                    formattedBody = localRefined.formattedBody,
                    bulletsJson = RambleNoteEntity.encodeStringList(localRefined.bullets),
                    tasksJson = RambleNoteEntity.encodeStringList(localRefined.tasks),
                    tagsJson = RambleNoteEntity.encodeStringList(localRefined.tags),
                    modelUsed = localRefined.modelUsed,
                    updatedAt = System.currentTimeMillis()
                )
            )
            return SaveAndPolishFeedback.SavedQuotaFallback(noteId)
        }

        dao.update(
            existing.copy(
                statusKey = PolishStatus.PROCESSING.key,
                statusDetail = "Applying follow-up refinement…",
                updatedAt = System.currentTimeMillis()
            )
        )

        val byokKey = if (quota.byokActive) quotaPreferences.readDecryptedByokKey() else null
        return handleOutcome(
            existing = existing,
            targetMode = existing.mode,
            targetModeKey = existing.modeKey,
            outcome = geminiService.refineRamble(
                audioFilePath = existing.audioFilePath,
                rawTranscript = existing.rawTranscript,
                currentBody = existing.formattedBody,
                mode = existing.mode,
                modeDisplayLabel = existing.modeDisplayLabel,
                followUpInstruction = instruction,
                photoFilePath = existing.photoFilePath,
                outputLanguage = quota.outputLanguage,
                customGlossary = quota.customGlossary,
                byokApiKey = byokKey,
                preferEconomyLite = quota.ecoLiteMode || quota.isApproachingLimit
            )
        )
    }

    suspend fun generateDailyDigest(allNotes: List<RambleNoteEntity>): SynthesisOutcome<DailyDigestResult> {
        val active = allNotes.filter { !it.isArchived && !it.isTrashed }
        if (active.isEmpty()) {
            return SynthesisOutcome.Error("Record or type a voice note first to generate a Daily Digest.")
        }

        val startOfToday = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val todaysNotes = active.filter { it.createdAt >= startOfToday }
        val (targetNotes, scopeLabel) = if (todaysNotes.isNotEmpty()) {
            todaysNotes to "Today (${todaysNotes.size} ${if (todaysNotes.size == 1) "note" else "notes"})"
        } else {
            val recent = active.take(15)
            recent to "Recent (${recent.size} notes)"
        }

        val quota = quotaPreferences.currentState()
        if (quota.isOutOfCredits) {
            return SynthesisOutcome.Success(
                data = buildLocalDigestFallback(targetNotes, scopeLabel),
                usedByok = false
            )
        }

        val byokKey = if (quota.byokActive) quotaPreferences.readDecryptedByokKey() else null
        val outcome = geminiService.generateDailyDigest(
            notes = targetNotes,
            scopeLabel = scopeLabel,
            outputLanguage = quota.outputLanguage,
            customGlossary = quota.customGlossary,
            byokApiKey = byokKey,
            preferEconomyLite = quota.ecoLiteMode || quota.isApproachingLimit
        )
        if (outcome is SynthesisOutcome.Success && !outcome.usedByok) {
            quotaPreferences.recordBuiltInAiUsage()
        }
        return outcome
    }

    suspend fun askMyNotes(
        question: String,
        allNotes: List<RambleNoteEntity>
    ): SynthesisOutcome<AskNotesAnswer> {
        val active = allNotes.filter { !it.isArchived && !it.isTrashed }
        if (active.isEmpty()) {
            return SynthesisOutcome.Error("No saved notes yet to search.")
        }

        val quota = quotaPreferences.currentState()
        if (quota.isOutOfCredits) {
            return SynthesisOutcome.Success(
                data = buildLocalAskFallback(question, active),
                usedByok = false
            )
        }

        val byokKey = if (quota.byokActive) quotaPreferences.readDecryptedByokKey() else null
        val outcome = geminiService.askMyNotes(
            question = question,
            notes = active,
            outputLanguage = quota.outputLanguage,
            customGlossary = quota.customGlossary,
            byokApiKey = byokKey,
            preferEconomyLite = quota.ecoLiteMode || quota.isApproachingLimit
        )
        if (outcome is SynthesisOutcome.Success && !outcome.usedByok) {
            quotaPreferences.recordBuiltInAiUsage()
        }
        return outcome
    }

    suspend fun computeStorageSummary(): AudioStorageSummary = withContext(Dispatchers.IO) {
        val all = dao.observeAllNotes().first()
        var fileCount = 0
        var totalBytes = 0L
        all.forEach { note ->
            val path = note.audioFilePath
            if (!path.isNullOrBlank()) {
                val file = File(path)
                if (file.exists()) {
                    fileCount++
                    totalBytes += file.length()
                }
            }
        }
        AudioStorageSummary(
            audioFileCount = fileCount,
            totalAudioBytes = totalBytes,
            notesCount = all.size
        )
    }

    suspend fun purgeAllRawAudioKeepingText(): Int = withContext(Dispatchers.IO) {
        val all = dao.observeAllNotes().first()
        var deletedCount = 0
        all.forEach { note ->
            val path = note.audioFilePath
            if (!path.isNullOrBlank()) {
                runCatching { File(path).delete() }
                dao.update(
                    note.copy(
                        audioFilePath = null,
                        audioSizeBytes = 0L,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                deletedCount++
            }
        }
        deletedCount
    }

    suspend fun mergeNotesIntoNewNote(
        noteIds: List<Long>,
        targetMode: OutputMode,
        customMode: CustomOutputMode? = null
    ): SaveAndPolishFeedback {
        val all = dao.observeAllNotes().first()
        val selected = noteIds.mapNotNull { id -> all.firstOrNull { it.id == id } }
        if (selected.size < 2) {
            return SaveAndPolishFeedback.LocalFallbackWithError(-1L, "Select at least 2 notes to merge.")
        }

        val quota = quotaPreferences.currentState()
        val targetModeKey = customMode?.modeKey ?: targetMode.key
        val combinedRaw = selected.joinToString("\n\n") { note ->
            "[${note.title}]\n${note.rawTranscript.ifBlank { note.formattedBody }}"
        }
        val combinedBullets = selected.flatMap { it.parseBullets() }.distinct().take(10)
        val combinedTasks = selected.flatMap { note ->
            val checked = note.parseCheckedIndices()
            note.parseTasks().filterIndexed { idx, _ -> idx !in checked }
        }.distinct().take(12)
        val combinedTags = (listOf("Merged") + selected.flatMap { it.parseTags() }).distinct().take(3)
        val localBody = buildString {
            appendLine("Merged from ${selected.size} notes: ${selected.joinToString(", ") { it.title }}")
            appendLine()
            if (combinedBullets.isNotEmpty()) {
                combinedBullets.forEach { appendLine("• $it") }
            } else {
                selected.forEach { n ->
                    appendLine("• ${n.title}: ${n.formattedBody.lines().firstOrNull().orEmpty()}")
                }
            }
        }.trim()

        val initialStatus = if (quota.isOutOfCredits) {
            PolishStatus.QUOTA_EXCEEDED_LOCAL
        } else {
            PolishStatus.PROCESSING
        }

        val insertedId = dao.insert(
            RambleNoteEntity(
                title = "Merged Brief (${selected.size} Notes)",
                modeKey = targetModeKey,
                statusKey = initialStatus.key,
                statusDetail = if (quota.isOutOfCredits) {
                    "Merged locally for free (monthly AI credits used)."
                } else {
                    "Synthesizing ${selected.size} notes with Gemini…"
                },
                rawTranscript = combinedRaw,
                formattedBody = localBody,
                bulletsJson = RambleNoteEntity.encodeStringList(combinedBullets),
                tasksJson = RambleNoteEntity.encodeStringList(combinedTasks),
                tagsJson = RambleNoteEntity.encodeStringList(combinedTags),
                modelUsed = "Local Merge (Free)",
                notebookId = quota.activeNotebookId
            )
        )

        if (quota.isOutOfCredits) {
            return SaveAndPolishFeedback.SavedQuotaFallback(insertedId)
        }

        val inserted = dao.getNoteById(insertedId)
            ?: return SaveAndPolishFeedback.LocalFallbackWithError(insertedId, "Merged note unavailable.")
        val byokKey = if (quota.byokActive) quotaPreferences.readDecryptedByokKey() else null
        return handleOutcome(
            existing = inserted,
            targetMode = targetMode,
            targetModeKey = targetModeKey,
            outcome = geminiService.mergeNotes(
                notes = selected,
                targetMode = targetMode,
                customMode = customMode,
                outputLanguage = quota.outputLanguage,
                customGlossary = quota.customGlossary,
                byokApiKey = byokKey
            )
        )
    }

    suspend fun removeAudioOnlyForNote(noteId: Long) = withContext(Dispatchers.IO) {
        val note = dao.getNoteById(noteId) ?: return@withContext
        note.audioFilePath?.let { path ->
            runCatching { File(path).delete() }
        }
        dao.update(
            note.copy(
                audioFilePath = null,
                audioSizeBytes = 0L,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    private fun buildLocalDigestFallback(
        notes: List<RambleNoteEntity>,
        scopeLabel: String
    ): DailyDigestResult {
        val openTasks = notes.flatMap { note ->
            val checked = note.parseCheckedIndices()
            note.parseTasks().filterIndexed { idx, _ -> idx !in checked }
        }.take(5)
        val themes = notes.flatMap { it.parseTags() }
            .groupingBy { it }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .map { it.key }
            .take(4)

        val summary = buildString {
            append("You captured ${notes.size} voice ${if (notes.size == 1) "note" else "notes"} covering ")
            append(notes.take(3).joinToString(", ") { "\"${it.title}\"" })
            if (notes.size > 3) append(", and ${notes.size - 3} more")
            append(". (Generated locally for free because monthly AI credits are at 0.)")
        }

        return DailyDigestResult(
            scopeLabel = scopeLabel,
            headline = "Local Summary · ${notes.size} Rambles",
            summary = summary,
            topPriorities = openTasks,
            themes = themes.ifEmpty { listOf("Notes") },
            noteCount = notes.size,
            engineLabel = "Local Digest (Free)"
        )
    }

    private fun buildLocalAskFallback(
        question: String,
        notes: List<RambleNoteEntity>
    ): AskNotesAnswer {
        val terms = question.lowercase()
            .split(Regex("""[^a-z0-9]+"""))
            .filter { it.length >= 3 }
            .distinct()

        val scored = notes.map { note ->
            val haystack = "${note.title} ${note.formattedBody} ${note.rawTranscript} ${note.parseTags().joinToString(" ")}".lowercase()
            val hits = terms.count { it in haystack }
            note to hits
        }.filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(4)

        val answer = if (scored.isEmpty()) {
            "No local keyword matches found for \"$question\". Unlock Cloud AI or BYOK for semantic recall across notes."
        } else {
            buildString {
                appendLine("Local keyword matches (0 AI credits used):")
                scored.forEach { (note, _) ->
                    appendLine("• ${note.title}: ${note.formattedBody.lines().firstOrNull().orEmpty().take(120)}")
                }
            }.trim()
        }

        return AskNotesAnswer(
            question = question,
            answer = answer,
            citedNoteIds = scored.map { it.first.id },
            engineLabel = "Local Search (Free)"
        )
    }

    private suspend fun handleOutcome(
        existing: RambleNoteEntity,
        targetMode: OutputMode,
        targetModeKey: String,
        outcome: AiPolishOutcome
    ): SaveAndPolishFeedback {
        return when (outcome) {
            is AiPolishOutcome.Success -> {
                val res = outcome.result
                if (!outcome.usedByok) {
                    quotaPreferences.recordBuiltInAiUsage()
                    if (outcome.usedFallbackLite) {
                        quotaPreferences.recordFallbackCascade()
                    }
                }
                val quota = quotaPreferences.currentState()
                val autoFiled = if (existing.notebookId == null && quota.autoFilingEnabled) {
                    SmartAutoFiler.suggestNotebook(
                        title = res.title,
                        body = res.formattedBody,
                        transcript = res.transcript,
                        tags = res.tags,
                        tasks = res.tasks,
                        notebooks = quota.notebooks
                    )
                } else null
                dao.update(
                    existing.copy(
                        title = res.title,
                        modeKey = targetModeKey,
                        statusKey = if (outcome.usedByok) PolishStatus.POLISHED_BYOK.key else PolishStatus.POLISHED_CLOUD.key,
                        statusDetail = "",
                        rawTranscript = res.transcript,
                        formattedBody = res.formattedBody,
                        bulletsJson = RambleNoteEntity.encodeStringList(res.bullets),
                        tasksJson = RambleNoteEntity.encodeStringList(res.tasks),
                        taskMetaJson = RambleNoteEntity.encodeTaskMetaMap(res.taskMeta),
                        tagsJson = RambleNoteEntity.encodeStringList(res.tags),
                        calendarJson = RambleNoteEntity.encodeCalendarAction(res.calendarEvent),
                        emailJson = RambleNoteEntity.encodeEmailAction(res.emailDraft),
                        socialPost = res.socialPost,
                        modelUsed = res.modelUsed,
                        notebookId = existing.notebookId ?: autoFiled?.id,
                        updatedAt = System.currentTimeMillis()
                    )
                )
                RambleTasksWidgetProvider.refreshAll(context)
                SaveAndPolishFeedback.Polished(
                    title = res.title,
                    usedByok = outcome.usedByok,
                    autoFiledNotebookName = autoFiled?.name
                )
            }

            is AiPolishOutcome.TransientFailure -> {
                val localFallback = LocalTranscriptCleaner.cleanAndFormat(existing.rawTranscript, targetMode)
                dao.update(
                    existing.copy(
                        modeKey = targetModeKey,
                        statusKey = PolishStatus.QUEUED_RETRY.key,
                        statusDetail = outcome.message,
                        formattedBody = if (existing.formattedBody.isBlank()) localFallback.formattedBody else existing.formattedBody,
                        tagsJson = if (existing.parseTags().isEmpty()) {
                            RambleNoteEntity.encodeStringList(localFallback.tags)
                        } else {
                            existing.tagsJson
                        },
                        updatedAt = System.currentTimeMillis()
                    )
                )
                RamblePolishWorker.enqueue(context, existing.id)
                SaveAndPolishFeedback.QueuedForRetry(existing.id, outcome.message)
            }

            is AiPolishOutcome.PermanentFailure -> {
                val localFallback = LocalTranscriptCleaner.cleanAndFormat(existing.rawTranscript, targetMode)
                dao.update(
                    existing.copy(
                        modeKey = targetModeKey,
                        statusKey = PolishStatus.RAW_LOCAL.key,
                        statusDetail = outcome.message,
                        formattedBody = if (existing.formattedBody.isBlank()) localFallback.formattedBody else existing.formattedBody,
                        tagsJson = if (existing.parseTags().isEmpty()) {
                            RambleNoteEntity.encodeStringList(localFallback.tags)
                        } else {
                            existing.tagsJson
                        },
                        updatedAt = System.currentTimeMillis()
                    )
                )
                SaveAndPolishFeedback.LocalFallbackWithError(existing.id, outcome.message)
            }
        }
    }

    suspend fun toggleTaskChecked(noteId: Long, taskIndex: Int) {
        val note = dao.getNoteById(noteId) ?: return
        val current = note.parseCheckedIndices().toMutableSet()
        if (!current.add(taskIndex)) {
            current.remove(taskIndex)
        } else {
            TaskReminderWorker.cancel(context, noteId, taskIndex)
            quotaPreferences.clearExpiredOrNoteTaskReminders(noteId, taskIndex)
        }
        dao.update(
            note.copy(
                checkedTasksJson = RambleNoteEntity.encodeIntSet(current),
                updatedAt = System.currentTimeMillis()
            )
        )
        RambleTasksWidgetProvider.refreshAll(context)
    }

    suspend fun addManualTask(
        taskText: String,
        priority: TaskPriority = TaskPriority.MEDIUM,
        dueHint: String = ""
    ) {
        val clean = taskText.trim()
        if (clean.isBlank()) return
        val cleanDue = dueHint.trim()
        val all = dao.observeAllNotes().first()
        val quickNote = all.firstOrNull { !it.isArchived && !it.isTrashed && it.title == QUICK_TASKS_NOTE_TITLE }
        if (quickNote != null) {
            val tasks = quickNote.parseTasks() + clean
            val metaMap = quickNote.parseTaskMetaMap().toMutableMap()
            val newIndex = tasks.lastIndex
            if (priority != TaskPriority.MEDIUM || cleanDue.isNotBlank()) {
                metaMap[newIndex] = TaskMeta(priority = priority, dueHint = cleanDue)
            }
            val body = tasks.joinToString("\n") { "☐ $it" }
            dao.update(
                quickNote.copy(
                    tasksJson = RambleNoteEntity.encodeStringList(tasks),
                    taskMetaJson = RambleNoteEntity.encodeTaskMetaMap(metaMap),
                    formattedBody = body,
                    updatedAt = System.currentTimeMillis()
                )
            )
        } else {
            val metaMap = if (priority != TaskPriority.MEDIUM || cleanDue.isNotBlank()) {
                mapOf(0 to TaskMeta(priority = priority, dueHint = cleanDue))
            } else {
                emptyMap()
            }
            dao.insert(
                RambleNoteEntity(
                    title = QUICK_TASKS_NOTE_TITLE,
                    modeKey = OutputMode.TASKS.key,
                    statusKey = PolishStatus.RAW_LOCAL.key,
                    statusDetail = "Manual Action Inbox list",
                    rawTranscript = clean,
                    formattedBody = "☐ $clean",
                    tasksJson = RambleNoteEntity.encodeStringList(listOf(clean)),
                    taskMetaJson = RambleNoteEntity.encodeTaskMetaMap(metaMap),
                    tagsJson = RambleNoteEntity.encodeStringList(listOf("Tasks")),
                    modelUsed = "Manual Action"
                )
            )
        }
        RambleTasksWidgetProvider.refreshAll(context)
    }

    suspend fun addTaskToNote(
        noteId: Long,
        taskText: String,
        priority: TaskPriority = TaskPriority.MEDIUM,
        dueHint: String = ""
    ) {
        val clean = taskText.trim()
        if (clean.isBlank()) return
        val note = dao.getNoteById(noteId) ?: return
        val tasks = note.parseTasks() + clean
        val metaMap = note.parseTaskMetaMap().toMutableMap()
        val cleanDue = dueHint.trim()
        val newIdx = tasks.lastIndex
        if (priority != TaskPriority.MEDIUM || cleanDue.isNotBlank()) {
            metaMap[newIdx] = TaskMeta(priority = priority, dueHint = cleanDue)
        }
        dao.update(
            note.copy(
                tasksJson = RambleNoteEntity.encodeStringList(tasks),
                taskMetaJson = RambleNoteEntity.encodeTaskMetaMap(metaMap),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun editTask(
        noteId: Long,
        taskIndex: Int,
        newText: String,
        priority: TaskPriority = TaskPriority.MEDIUM,
        dueHint: String = ""
    ) {
        val clean = newText.trim()
        if (clean.isBlank()) return
        val note = dao.getNoteById(noteId) ?: return
        val tasks = note.parseTasks().toMutableList()
        if (taskIndex !in tasks.indices) return
        tasks[taskIndex] = clean
        val metaMap = note.parseTaskMetaMap().toMutableMap()
        val cleanDue = dueHint.trim()
        if (priority == TaskPriority.MEDIUM && cleanDue.isBlank()) {
            metaMap.remove(taskIndex)
        } else {
            metaMap[taskIndex] = TaskMeta(priority = priority, dueHint = cleanDue)
        }
        dao.update(
            note.copy(
                tasksJson = RambleNoteEntity.encodeStringList(tasks),
                taskMetaJson = RambleNoteEntity.encodeTaskMetaMap(metaMap),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteTask(noteId: Long, taskIndex: Int) {
        val note = dao.getNoteById(noteId) ?: return
        val tasks = note.parseTasks().toMutableList()
        if (taskIndex !in tasks.indices) return
        tasks.removeAt(taskIndex)
        val reindexedChecked = note.parseCheckedIndices()
            .filter { it != taskIndex }
            .map { if (it > taskIndex) it - 1 else it }
            .toSet()
        val reindexedMeta = buildMap {
            note.parseTaskMetaMap().forEach { (idx, meta) ->
                if (idx < taskIndex) put(idx, meta)
                else if (idx > taskIndex) put(idx - 1, meta)
            }
        }
        TaskReminderWorker.cancel(context, noteId, taskIndex)
        quotaPreferences.clearExpiredOrNoteTaskReminders(noteId, taskIndex)
        dao.update(
            note.copy(
                tasksJson = RambleNoteEntity.encodeStringList(tasks),
                checkedTasksJson = RambleNoteEntity.encodeIntSet(reindexedChecked),
                taskMetaJson = RambleNoteEntity.encodeTaskMetaMap(reindexedMeta),
                updatedAt = System.currentTimeMillis()
            )
        )
        RambleTasksWidgetProvider.refreshAll(context)
    }

    suspend fun clearCompletedTasks(): Int {
        val activeNotes = dao.observeAllNotes().first().filter { !it.isArchived && !it.isTrashed }
        var removedTotal = 0
        activeNotes.forEach { note ->
            val checked = note.parseCheckedIndices()
            if (checked.isNotEmpty()) {
                val tasks = note.parseTasks()
                val oldMeta = note.parseTaskMetaMap()
                val remaining = mutableListOf<String>()
                val newMeta = mutableMapOf<Int, TaskMeta>()
                tasks.forEachIndexed { oldIdx, text ->
                    if (oldIdx !in checked) {
                        val newIdx = remaining.size
                        remaining.add(text)
                        oldMeta[oldIdx]?.let { newMeta[newIdx] = it }
                    }
                }
                val removedHere = tasks.size - remaining.size
                if (removedHere > 0) {
                    removedTotal += removedHere
                    dao.update(
                        note.copy(
                            tasksJson = RambleNoteEntity.encodeStringList(remaining),
                            checkedTasksJson = "[]",
                            taskMetaJson = RambleNoteEntity.encodeTaskMetaMap(newMeta),
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
            }
        }
        return removedTotal
    }

    companion object {
        private const val QUICK_TASKS_NOTE_TITLE = "Quick Action List"
    }

    suspend fun setPinned(noteId: Long, pinned: Boolean) {
        dao.setPinned(noteId, pinned)
    }

    suspend fun setArchived(noteId: Long, archived: Boolean) {
        dao.setArchived(noteId, archived)
    }

    suspend fun updateNoteTags(noteId: Long, tags: List<String>) {
        val note = dao.getNoteById(noteId) ?: return
        val normalized = tags
            .map { raw -> raw.replace("#", "").trim() }
            .filter { it.isNotBlank() }
            .map { it.replaceFirstChar { ch -> ch.uppercase() } }
            .distinctBy { it.lowercase() }
            .take(8)
        dao.update(
            note.copy(
                tagsJson = RambleNoteEntity.encodeStringList(normalized),
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun bulkAssignNotesToNotebook(noteIds: Set<Long>, notebookId: String?): Int {
        if (noteIds.isEmpty()) return 0
        val now = System.currentTimeMillis()
        var moved = 0
        noteIds.forEach { id ->
            val note = dao.getNoteById(id) ?: return@forEach
            if (!note.isTrashed && note.notebookId != notebookId) {
                dao.update(note.copy(notebookId = notebookId, updatedAt = now))
                moved++
            }
        }
        return moved
    }

    suspend fun renameTagGlobally(oldTag: String, newTag: String): Int {
        val oldKey = oldTag.replace("#", "").trim().lowercase()
        val cleanedNew = newTag.replace("#", "").trim()
            .replaceFirstChar { ch -> ch.uppercase() }
        if (oldKey.isBlank() || cleanedNew.isBlank()) return 0
        val all = dao.observeAllNotes().first().filter { !it.isTrashed }
        val now = System.currentTimeMillis()
        var updated = 0
        all.forEach { note ->
            val currentTags = note.parseTags()
            if (currentTags.any { it.equals(oldKey, ignoreCase = true) }) {
                val replaced = currentTags
                    .map { if (it.equals(oldKey, ignoreCase = true)) cleanedNew else it }
                    .distinctBy { it.lowercase() }
                dao.update(
                    note.copy(
                        tagsJson = RambleNoteEntity.encodeStringList(replaced),
                        updatedAt = now
                    )
                )
                updated++
            }
        }
        return updated
    }

    suspend fun deleteTagGlobally(tag: String): Int {
        val targetKey = tag.replace("#", "").trim().lowercase()
        if (targetKey.isBlank()) return 0
        val all = dao.observeAllNotes().first().filter { !it.isTrashed }
        val now = System.currentTimeMillis()
        var updated = 0
        all.forEach { note ->
            val currentTags = note.parseTags()
            val filtered = currentTags.filterNot { it.equals(targetKey, ignoreCase = true) }
            if (filtered.size != currentTags.size) {
                dao.update(
                    note.copy(
                        tagsJson = RambleNoteEntity.encodeStringList(filtered),
                        updatedAt = now
                    )
                )
                updated++
            }
        }
        return updated
    }

    suspend fun updateNoteTranscriptAndBody(noteId: Long, newTitle: String, newTranscript: String) {
        val note = dao.getNoteById(noteId) ?: return
        val cleaned = LocalTranscriptCleaner.cleanAndFormat(newTranscript, note.mode)
        dao.update(
            note.copy(
                title = newTitle.trim().ifBlank { cleaned.title },
                rawTranscript = newTranscript.trim(),
                formattedBody = cleaned.formattedBody,
                bulletsJson = RambleNoteEntity.encodeStringList(cleaned.bullets),
                tasksJson = RambleNoteEntity.encodeStringList(cleaned.tasks),
                taskMetaJson = RambleNoteEntity.encodeTaskMetaMap(cleaned.taskMeta),
                tagsJson = if (note.parseTags().isEmpty()) {
                    RambleNoteEntity.encodeStringList(cleaned.tags)
                } else {
                    note.tagsJson
                },
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun softDeleteNote(noteId: Long) {
        dao.setDeletedAt(noteId, System.currentTimeMillis())
    }

    suspend fun restoreFromTrash(noteId: Long) {
        dao.setDeletedAt(noteId, null)
    }

    suspend fun permanentlyDeleteNote(note: RambleNoteEntity) = withContext(Dispatchers.IO) {
        note.audioFilePath?.let { path ->
            runCatching { File(path).delete() }
        }
        note.photoFilePath?.let { path ->
            runCatching { File(path).delete() }
        }
        dao.deleteById(note.id)
    }

    suspend fun emptyTrash(): Int = withContext(Dispatchers.IO) {
        val trashed = dao.observeAllNotes().first().filter { it.isTrashed }
        trashed.forEach { note ->
            note.audioFilePath?.let { path -> runCatching { File(path).delete() } }
            note.photoFilePath?.let { path -> runCatching { File(path).delete() } }
            dao.deleteById(note.id)
        }
        trashed.size
    }

    suspend fun purgeExpiredTrash(retentionDays: Int = 30): Int = withContext(Dispatchers.IO) {
        val cutoff = System.currentTimeMillis() - retentionDays * 24L * 60L * 60L * 1000L
        val expired = dao.observeAllNotes().first().filter { (it.deletedAt ?: Long.MAX_VALUE) < cutoff }
        expired.forEach { note ->
            note.audioFilePath?.let { path -> runCatching { File(path).delete() } }
            note.photoFilePath?.let { path -> runCatching { File(path).delete() } }
            dao.deleteById(note.id)
        }
        expired.size
    }
}
