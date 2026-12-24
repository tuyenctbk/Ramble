package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.exifinterface.media.ExifInterface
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
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Calendar
import java.util.Locale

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
        RambleTasksWidgetProvider.refreshAll(context)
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

    suspend fun setBiometricLockEnabled(enabled: Boolean) {
        quotaPreferences.setBiometricLockEnabled(enabled)
        RambleTasksWidgetProvider.refreshAll(context)
    }

    suspend fun setAudioRetentionDays(days: Int): Int {
        quotaPreferences.setAudioRetentionDays(days)
        AudioRetentionWorker.syncSchedule(context, days)
        return if (days > 0) AudioRetentionWorker.purgeExpiredAudioNow(context, days) else 0
    }
    suspend fun setSpeakerLabelsEnabled(enabled: Boolean) = quotaPreferences.setSpeakerLabelsEnabled(enabled)

    suspend fun setSimulateFreeTierExceeded(enabled: Boolean) = quotaPreferences.setSimulateFreeTierExceeded(enabled)
    suspend fun claimReferralBonus() = quotaPreferences.claimReferralBonus(10)
    suspend fun saveByokKey(rawKey: String): Boolean = quotaPreferences.saveByokKey(rawKey)
    suspend fun setByokEnabled(enabled: Boolean) = quotaPreferences.setByokEnabled(enabled)
    suspend fun clearByokKey() = quotaPreferences.clearByokKey()

    private fun deleteFileSafely(path: String?): Boolean {
        if (path.isNullOrBlank()) return true
        return try {
            val file = File(path)
            !file.exists() || file.delete()
        } catch (_: Exception) {
            false
        }
    }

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
                            if (read < 0) break
                            if (read == 0) continue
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
                deleteFileSafely(destFile.absolutePath)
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
        RambleTasksWidgetProvider.refreshAll(context)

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
                tasksJson = RambleNoteEntity.encodeIndexedStringList(localCleaned.tasks),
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
            if (existing.rawTranscript.isBlank()) {
                dao.update(
                    existing.copy(
                        modeKey = targetModeKey,
                        statusKey = PolishStatus.QUOTA_EXCEEDED_LOCAL.key,
                        statusDetail = "Monthly free AI credits used — audio saved safely on device.",
                        updatedAt = System.currentTimeMillis()
                    )
                )
            } else {
                val localFallback = LocalTranscriptCleaner.cleanAndFormat(existing.rawTranscript, targetMode)
                dao.update(
                    existing.copy(
                        modeKey = targetModeKey,
                        statusKey = PolishStatus.QUOTA_EXCEEDED_LOCAL.key,
                        statusDetail = "Monthly free AI credits used — re-formatted locally for free.",
                        title = localFallback.title,
                        formattedBody = localFallback.formattedBody,
                        bulletsJson = RambleNoteEntity.encodeStringList(localFallback.bullets),
                        tasksJson = RambleNoteEntity.encodeIndexedStringList(localFallback.tasks),
                        checkedTasksJson = "[]",
                        taskMetaJson = RambleNoteEntity.encodeTaskMetaMap(localFallback.taskMeta),
                        tagsJson = RambleNoteEntity.encodeStringList(localFallback.tags),
                        calendarJson = RambleNoteEntity.encodeCalendarAction(localFallback.calendarEvent),
                        emailJson = RambleNoteEntity.encodeEmailAction(localFallback.emailDraft),
                        socialPost = localFallback.socialPost,
                        modelUsed = localFallback.modelUsed,
                        updatedAt = System.currentTimeMillis()
                    )
                )
            }
            RambleTasksWidgetProvider.refreshAll(context)
            return SaveAndPolishFeedback.SavedQuotaFallback(noteId)
        }

        val byokKey = if (quota.byokActive) quotaPreferences.readDecryptedByokKey() else null
        if (quota.byokActive && byokKey.isNullOrBlank()) {
            return handleOutcome(
                existing = existing,
                targetMode = targetMode,
                targetModeKey = targetModeKey,
                outcome = AiPolishOutcome.PermanentFailure(
                    "Your saved API key could not be decrypted. Re-enter it in Settings."
                )
            )
        }

        dao.update(
            existing.copy(
                modeKey = targetModeKey,
                statusKey = PolishStatus.PROCESSING.key,
                statusDetail = "Polishing with Gemini…",
                updatedAt = System.currentTimeMillis()
            )
        )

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
                val rotationDegrees = try {
                    resolver.openInputStream(sourceUri)?.use { exifStream ->
                        when (
                            ExifInterface(exifStream).getAttributeInt(
                                ExifInterface.TAG_ORIENTATION,
                                ExifInterface.ORIENTATION_NORMAL
                            )
                        ) {
                            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                            else -> 0f
                        }
                    } ?: 0f
                } catch (_: Exception) {
                    0f
                }
                val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val rawBitmap = resolver.openInputStream(sourceUri)?.use { input ->
                    BitmapFactory.decodeStream(input, null, decodeOpts)
                } ?: throw IllegalStateException("Could not decode selected photo.")

                var finalBitmap: Bitmap = rawBitmap
                try {
                    if (rotationDegrees != 0f) {
                        val matrix = Matrix().apply { postRotate(rotationDegrees) }
                        val rotated = Bitmap.createBitmap(
                            rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true
                        )
                        if (rotated !== rawBitmap) {
                            rawBitmap.recycle()
                            finalBitmap = rotated
                        }
                    }
                    val dir = File(context.filesDir, "ramble_images").apply { mkdirs() }
                    val outFile = File(dir, "photo_${noteId}_${System.currentTimeMillis()}.jpg")
                    FileOutputStream(outFile).use { fos ->
                        finalBitmap.compress(Bitmap.CompressFormat.JPEG, 86, fos)
                    }
                    outFile.absolutePath
                } finally {
                    if (!finalBitmap.isRecycled) finalBitmap.recycle()
                    if (!rawBitmap.isRecycled) rawBitmap.recycle()
                }
            }
        }.getOrElse { err ->
            return Result.failure(err)
        }

        // Remove older photo if replacing
        existing.photoFilePath?.let { oldPath ->
            if (oldPath != savedPath) deleteFileSafely(oldPath)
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
        deleteFileSafely(existing.photoFilePath)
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
        val previousAudioPath = existing.audioFilePath

        // Keep durationMs matching the newly attached playable follow-up clip (never delete old audio before AI succeeds).
        val updatedWithAudio = existing.copy(
            audioFilePath = followUpAudioPath,
            durationMs = durationMs,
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
            RambleTasksWidgetProvider.refreshAll(context)
            return SaveAndPolishFeedback.SavedQuotaFallback(noteId)
        }

        val byokKey = if (quota.byokActive) quotaPreferences.readDecryptedByokKey() else null
        if (quota.byokActive && byokKey.isNullOrBlank()) {
            return handleOutcome(
                existing = updatedWithAudio,
                targetMode = existing.mode,
                targetModeKey = existing.modeKey,
                outcome = AiPolishOutcome.PermanentFailure(
                    "Your saved API key could not be decrypted. Re-enter it in Settings."
                )
            )
        }

        dao.update(
            updatedWithAudio.copy(
                statusKey = PolishStatus.PROCESSING.key,
                statusDetail = "Merging voice follow-up with Gemini…"
            )
        )

        val feedback = handleOutcome(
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
        if (feedback is SaveAndPolishFeedback.Polished && !previousAudioPath.isNullOrBlank() && previousAudioPath != followUpAudioPath) {
            deleteFileSafely(previousAudioPath)
        }
        return feedback
    }

    suspend fun exportFullBackupToUri(uri: Uri): Pair<Boolean, Int> = withContext(Dispatchers.IO) {
        val allNotes = dao.getAllNotesOnce().filter { !it.isTrashed }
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

        val prefResult = quotaPreferences.restoreBackupPreferences(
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

        if (parsed.dailyReminderEnabled != null || parsed.dailyReminderHour != null || parsed.dailyReminderMinute != null) {
            val updatedQuota = quotaPreferences.currentState()
            if (updatedQuota.dailyReminderEnabled) {
                DailyReminderWorker.schedule(context, updatedQuota.dailyReminderHour, updatedQuota.dailyReminderMinute)
            } else {
                DailyReminderWorker.cancel(context)
            }
        }

        val existingNotes = dao.getAllNotesOnce()
        val existingSignatures = existingNotes
            .map { "${it.createdAt}|${it.title.trim().lowercase(Locale.ROOT)}" }
            .toMutableSet()

        var imported = 0
        var skipped = 0
        parsed.notes.forEach { candidate ->
            val sig = "${candidate.createdAt}|${candidate.title.trim().lowercase(Locale.ROOT)}"
            if (sig in existingSignatures) {
                skipped++
            } else {
                val mappedNotebookId = candidate.notebookId?.let { nbId ->
                    prefResult.notebookIdRemap[nbId] ?: nbId
                }
                dao.insert(candidate.copy(id = 0L, notebookId = mappedNotebookId))
                existingSignatures.add(sig)
                imported++
            }
        }

        if (imported > 0) {
            RambleTasksWidgetProvider.refreshAll(context)
        }

        Result.success(
            BackupRestoreSummary(
                notesImported = imported,
                notesSkipped = skipped,
                customModesAdded = prefResult.addedModes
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
                    tasksJson = RambleNoteEntity.encodeIndexedStringList(localRefined.tasks),
                    checkedTasksJson = "[]",
                    tagsJson = RambleNoteEntity.encodeStringList(localRefined.tags),
                    modelUsed = localRefined.modelUsed,
                    updatedAt = System.currentTimeMillis()
                )
            )
            RambleTasksWidgetProvider.refreshAll(context)
            return SaveAndPolishFeedback.SavedQuotaFallback(noteId)
        }

        val byokKey = if (quota.byokActive) quotaPreferences.readDecryptedByokKey() else null
        if (quota.byokActive && byokKey.isNullOrBlank()) {
            return handleOutcome(
                existing = existing,
                targetMode = existing.mode,
                targetModeKey = existing.modeKey,
                outcome = AiPolishOutcome.PermanentFailure(
                    "Your saved API key could not be decrypted. Re-enter it in Settings."
                )
            )
        }

        dao.update(
            existing.copy(
                statusKey = PolishStatus.PROCESSING.key,
                statusDetail = "Applying follow-up refinement…",
                updatedAt = System.currentTimeMillis()
            )
        )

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
        if (quota.byokActive && byokKey.isNullOrBlank()) {
            return SynthesisOutcome.Error("Your saved API key could not be decrypted. Re-enter it in Settings.")
        }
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
        if (quota.byokActive && byokKey.isNullOrBlank()) {
            return SynthesisOutcome.Error("Your saved API key could not be decrypted. Re-enter it in Settings.")
        }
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
        val all = dao.getAllNotesOnce()
        var fileCount = 0
        var totalBytes = 0L
        var nonTrashedNotes = 0
        all.forEach { note ->
            if (!note.isTrashed) {
                nonTrashedNotes++
                val path = note.audioFilePath
                if (!path.isNullOrBlank()) {
                    val file = File(path)
                    if (file.exists()) {
                        fileCount++
                        totalBytes += file.length()
                    }
                }
            }
        }
        AudioStorageSummary(
            audioFileCount = fileCount,
            totalAudioBytes = totalBytes,
            notesCount = nonTrashedNotes
        )
    }

    suspend fun purgeAllRawAudioKeepingText(): Int = withContext(Dispatchers.IO) {
        val notesWithAudio = dao.getNotesWithAudioOnce()
        var deletedCount = 0
        notesWithAudio.forEach { note ->
            val path = note.audioFilePath ?: return@forEach
            val status = note.status
            if (status == PolishStatus.PROCESSING || status == PolishStatus.QUEUED_RETRY) return@forEach
            if (note.rawTranscript.isBlank()) return@forEach
            if (deleteFileSafely(path)) {
                dao.clearAudioForNote(note.id, System.currentTimeMillis())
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
        val all = dao.getAllNotesOnce()
        val selected = noteIds.mapNotNull { id -> all.firstOrNull { it.id == id && !it.isTrashed } }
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
                tasksJson = RambleNoteEntity.encodeIndexedStringList(combinedTasks),
                tagsJson = RambleNoteEntity.encodeStringList(combinedTags),
                modelUsed = "Local Merge (Free)",
                notebookId = quota.activeNotebookId
            )
        )
        RambleTasksWidgetProvider.refreshAll(context)

        if (quota.isOutOfCredits) {
            return SaveAndPolishFeedback.SavedQuotaFallback(insertedId)
        }

        val inserted = dao.getNoteById(insertedId)
            ?: return SaveAndPolishFeedback.LocalFallbackWithError(insertedId, "Merged note unavailable.")
        val byokKey = if (quota.byokActive) quotaPreferences.readDecryptedByokKey() else null
        if (quota.byokActive && byokKey.isNullOrBlank()) {
            return handleOutcome(
                existing = inserted,
                targetMode = targetMode,
                targetModeKey = targetModeKey,
                outcome = AiPolishOutcome.PermanentFailure(
                    "Your saved API key could not be decrypted. Re-enter it in Settings."
                )
            )
        }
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
                byokApiKey = byokKey,
                preferEconomyLite = quota.ecoLiteMode || quota.isApproachingLimit
            )
        )
    }

    suspend fun removeAudioOnlyForNote(noteId: Long) = withContext(Dispatchers.IO) {
        val note = dao.getNoteById(noteId) ?: return@withContext
        if (deleteFileSafely(note.audioFilePath)) {
            dao.clearAudioForNote(note.id, System.currentTimeMillis())
        }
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
        val terms = question.lowercase(Locale.ROOT)
            .split(Regex("""[^\p{L}\p{N}]+"""))
            .filter { it.length >= 3 }
            .distinct()

        val scored = notes.map { note ->
            val haystack = "${note.title} ${note.formattedBody} ${note.rawTranscript} ${note.parseTags().joinToString(" ")}".lowercase(Locale.ROOT)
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
                val latest = dao.getNoteById(existing.id) ?: return SaveAndPolishFeedback.Polished(
                    title = res.title,
                    usedByok = outcome.usedByok
                )
                if (latest.isTrashed) {
                    return SaveAndPolishFeedback.Polished(title = res.title, usedByok = outcome.usedByok)
                }
                val quota = quotaPreferences.currentState()
                val autoFiled = if (latest.notebookId == null && quota.autoFilingEnabled) {
                    SmartAutoFiler.suggestNotebook(
                        title = res.title,
                        body = res.formattedBody,
                        transcript = res.transcript,
                        tags = res.tags,
                        tasks = res.tasks,
                        notebooks = quota.notebooks
                    )
                } else null
                val oldCheckedTexts = latest.parseTasks()
                    .filterIndexed { idx, _ -> idx in latest.parseCheckedIndices() }
                    .map { it.trim().lowercase(Locale.ROOT) }
                    .toSet()
                val reconciledChecked = res.tasks.mapIndexedNotNull { idx, text ->
                    if (text.trim().lowercase(Locale.ROOT) in oldCheckedTexts) idx else null
                }.toSet()
                dao.update(
                    latest.copy(
                        title = res.title,
                        modeKey = targetModeKey,
                        statusKey = if (outcome.usedByok) PolishStatus.POLISHED_BYOK.key else PolishStatus.POLISHED_CLOUD.key,
                        statusDetail = "",
                        audioFilePath = existing.audioFilePath ?: latest.audioFilePath,
                        durationMs = if (existing.durationMs > 0L) existing.durationMs else latest.durationMs,
                        audioSizeBytes = if (existing.audioSizeBytes > 0L) existing.audioSizeBytes else latest.audioSizeBytes,
                        bookmarksJson = if (existing.bookmarksJson != "[]") existing.bookmarksJson else latest.bookmarksJson,
                        rawTranscript = res.transcript,
                        formattedBody = res.formattedBody,
                        bulletsJson = RambleNoteEntity.encodeStringList(res.bullets),
                        tasksJson = RambleNoteEntity.encodeIndexedStringList(res.tasks),
                        checkedTasksJson = RambleNoteEntity.encodeIntSet(reconciledChecked),
                        taskMetaJson = RambleNoteEntity.encodeTaskMetaMap(res.taskMeta),
                        tagsJson = if (latest.parseTags().isEmpty() || latest.status == PolishStatus.PROCESSING) {
                            RambleNoteEntity.encodeStringList(res.tags)
                        } else {
                            latest.tagsJson
                        },
                        calendarJson = RambleNoteEntity.encodeCalendarAction(res.calendarEvent),
                        emailJson = RambleNoteEntity.encodeEmailAction(res.emailDraft),
                        socialPost = res.socialPost,
                        modelUsed = res.modelUsed,
                        notebookId = latest.notebookId ?: autoFiled?.id,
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
                val latest = dao.getNoteById(existing.id) ?: return SaveAndPolishFeedback.QueuedForRetry(existing.id, outcome.message)
                val localFallback = LocalTranscriptCleaner.cleanAndFormat(latest.rawTranscript, targetMode)
                dao.update(
                    latest.copy(
                        modeKey = targetModeKey,
                        statusKey = PolishStatus.QUEUED_RETRY.key,
                        statusDetail = outcome.message,
                        formattedBody = if (latest.formattedBody.isBlank()) localFallback.formattedBody else latest.formattedBody,
                        tagsJson = if (latest.parseTags().isEmpty()) {
                            RambleNoteEntity.encodeStringList(localFallback.tags)
                        } else {
                            latest.tagsJson
                        },
                        updatedAt = System.currentTimeMillis()
                    )
                )
                RamblePolishWorker.enqueue(context, existing.id)
                RambleTasksWidgetProvider.refreshAll(context)
                SaveAndPolishFeedback.QueuedForRetry(existing.id, outcome.message)
            }

            is AiPolishOutcome.PermanentFailure -> {
                val latest = dao.getNoteById(existing.id) ?: return SaveAndPolishFeedback.LocalFallbackWithError(existing.id, outcome.message)
                val localFallback = LocalTranscriptCleaner.cleanAndFormat(latest.rawTranscript, targetMode)
                dao.update(
                    latest.copy(
                        modeKey = targetModeKey,
                        statusKey = PolishStatus.RAW_LOCAL.key,
                        statusDetail = outcome.message,
                        formattedBody = if (latest.formattedBody.isBlank()) localFallback.formattedBody else latest.formattedBody,
                        tagsJson = if (latest.parseTags().isEmpty()) {
                            RambleNoteEntity.encodeStringList(localFallback.tags)
                        } else {
                            latest.tagsJson
                        },
                        updatedAt = System.currentTimeMillis()
                    )
                )
                RambleTasksWidgetProvider.refreshAll(context)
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
        val activeNotebookId = quotaPreferences.currentState().activeNotebookId
        val activeNotes = dao.getActiveNotesOnce()
        val quickNote = activeNotes.firstOrNull {
            it.title == QUICK_TASKS_NOTE_TITLE && it.notebookId == activeNotebookId
        }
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
                    tasksJson = RambleNoteEntity.encodeIndexedStringList(tasks),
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
                    tasksJson = RambleNoteEntity.encodeIndexedStringList(listOf(clean)),
                    taskMetaJson = RambleNoteEntity.encodeTaskMetaMap(metaMap),
                    tagsJson = RambleNoteEntity.encodeStringList(listOf("Tasks")),
                    modelUsed = "Manual Action",
                    notebookId = activeNotebookId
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
                tasksJson = RambleNoteEntity.encodeIndexedStringList(tasks),
                taskMetaJson = RambleNoteEntity.encodeTaskMetaMap(metaMap),
                updatedAt = System.currentTimeMillis()
            )
        )
        RambleTasksWidgetProvider.refreshAll(context)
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
                tasksJson = RambleNoteEntity.encodeIndexedStringList(tasks),
                taskMetaJson = RambleNoteEntity.encodeTaskMetaMap(metaMap),
                updatedAt = System.currentTimeMillis()
            )
        )
        RambleTasksWidgetProvider.refreshAll(context)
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
        val (cancelled, shifted, oldToCancel) = quotaPreferences.reIndexTaskRemindersAfterDeletion(noteId, taskIndex)
        (cancelled + oldToCancel).forEach { idx -> TaskReminderWorker.cancel(context, noteId, idx) }
        shifted.forEach { (newIdx, triggerAt) ->
            val text = tasks.getOrNull(newIdx) ?: return@forEach
            if (triggerAt > System.currentTimeMillis()) {
                TaskReminderWorker.schedule(context, noteId, newIdx, text, note.title, triggerAt)
            }
        }
        dao.update(
            note.copy(
                tasksJson = RambleNoteEntity.encodeIndexedStringList(tasks),
                checkedTasksJson = RambleNoteEntity.encodeIntSet(reindexedChecked),
                taskMetaJson = RambleNoteEntity.encodeTaskMetaMap(reindexedMeta),
                updatedAt = System.currentTimeMillis()
            )
        )
        RambleTasksWidgetProvider.refreshAll(context)
    }

    suspend fun clearCompletedTasks(): Int {
        val activeNotes = dao.getActiveNotesOnce()
        var removedTotal = 0
        activeNotes.forEach { note ->
            val checked = note.parseCheckedIndices()
            if (checked.isNotEmpty()) {
                val tasks = note.parseTasks()
                val oldMeta = note.parseTaskMetaMap()
                val remaining = mutableListOf<String>()
                val newMeta = mutableMapOf<Int, TaskMeta>()
                val removedIndices = mutableSetOf<Int>()
                tasks.forEachIndexed { oldIdx, text ->
                    if (oldIdx !in checked) {
                        val newIdx = remaining.size
                        remaining.add(text)
                        oldMeta[oldIdx]?.let { newMeta[newIdx] = it }
                    } else {
                        removedIndices.add(oldIdx)
                    }
                }
                val removedHere = tasks.size - remaining.size
                if (removedHere > 0) {
                    removedTotal += removedHere
                    val (cancelled, shifted, oldToCancel) =
                        quotaPreferences.clearTaskRemindersAfterIndices(note.id, removedIndices)
                    (cancelled + oldToCancel).forEach { idx -> TaskReminderWorker.cancel(context, note.id, idx) }
                    shifted.forEach { (newIdx, triggerAt) ->
                        val text = remaining.getOrNull(newIdx) ?: return@forEach
                        if (triggerAt > System.currentTimeMillis()) {
                            TaskReminderWorker.schedule(context, note.id, newIdx, text, note.title, triggerAt)
                        }
                    }
                    dao.update(
                        note.copy(
                            tasksJson = RambleNoteEntity.encodeIndexedStringList(remaining),
                            checkedTasksJson = "[]",
                            taskMetaJson = RambleNoteEntity.encodeTaskMetaMap(newMeta),
                            updatedAt = System.currentTimeMillis()
                        )
                    )
                }
            }
        }
        if (removedTotal > 0) {
            RambleTasksWidgetProvider.refreshAll(context)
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
        RambleTasksWidgetProvider.refreshAll(context)
    }

    suspend fun updateNoteTags(noteId: Long, tags: List<String>) {
        val note = dao.getNoteById(noteId) ?: return
        val normalized = tags
            .map { raw -> raw.replace("#", "").trim() }
            .filter { it.isNotBlank() }
            .map { it.replaceFirstChar { ch -> ch.uppercase() } }
            .distinctBy { it.lowercase(Locale.ROOT) }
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
        val oldKey = oldTag.replace("#", "").trim().lowercase(Locale.ROOT)
        val cleanedNew = newTag.replace("#", "").trim()
            .replaceFirstChar { ch -> ch.uppercase() }
        if (oldKey.isBlank() || cleanedNew.isBlank()) return 0
        val all = dao.getAllNotesOnce().filter { !it.isTrashed }
        val now = System.currentTimeMillis()
        var updated = 0
        all.forEach { note ->
            val currentTags = note.parseTags()
            if (currentTags.any { it.equals(oldKey, ignoreCase = true) }) {
                val replaced = currentTags
                    .map { if (it.equals(oldKey, ignoreCase = true)) cleanedNew else it }
                    .distinctBy { it.lowercase(Locale.ROOT) }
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
        val targetKey = tag.replace("#", "").trim().lowercase(Locale.ROOT)
        if (targetKey.isBlank()) return 0
        val all = dao.getAllNotesOnce().filter { !it.isTrashed }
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
        val trimmedTitle = newTitle.trim()
        val trimmedTranscript = newTranscript.trim()
        if (trimmedTranscript == note.rawTranscript.trim()) {
            // Title-only edit: preserve polished body, bullets, tasks, calendar, email & socialPost
            dao.update(
                note.copy(
                    title = trimmedTitle.ifBlank { note.title },
                    updatedAt = System.currentTimeMillis()
                )
            )
            RambleTasksWidgetProvider.refreshAll(context)
            return
        }
        val cleaned = LocalTranscriptCleaner.cleanAndFormat(trimmedTranscript, note.mode)
        dao.update(
            note.copy(
                title = trimmedTitle.ifBlank { cleaned.title },
                rawTranscript = trimmedTranscript,
                formattedBody = cleaned.formattedBody,
                bulletsJson = RambleNoteEntity.encodeStringList(cleaned.bullets),
                tasksJson = RambleNoteEntity.encodeIndexedStringList(cleaned.tasks),
                checkedTasksJson = "[]",
                taskMetaJson = RambleNoteEntity.encodeTaskMetaMap(cleaned.taskMeta),
                tagsJson = if (note.parseTags().isEmpty()) {
                    RambleNoteEntity.encodeStringList(cleaned.tags)
                } else {
                    note.tagsJson
                },
                updatedAt = System.currentTimeMillis()
            )
        )
        RambleTasksWidgetProvider.refreshAll(context)
    }

    private suspend fun cancelAllRemindersForNote(note: RambleNoteEntity) {
        val count = note.parseTasks().size
        for (i in 0 until count) {
            TaskReminderWorker.cancel(context, note.id, i)
        }
        quotaPreferences.clearExpiredOrNoteTaskReminders(note.id, null)
    }

    suspend fun softDeleteNote(noteId: Long) {
        dao.getNoteById(noteId)?.let { cancelAllRemindersForNote(it) }
        dao.setDeletedAt(noteId, System.currentTimeMillis())
        RambleTasksWidgetProvider.refreshAll(context)
    }

    suspend fun restoreFromTrash(noteId: Long) {
        dao.setDeletedAt(noteId, null)
        RambleTasksWidgetProvider.refreshAll(context)
    }

    suspend fun permanentlyDeleteNote(note: RambleNoteEntity) = withContext(Dispatchers.IO) {
        cancelAllRemindersForNote(note)
        deleteFileSafely(note.audioFilePath)
        deleteFileSafely(note.photoFilePath)
        dao.deleteById(note.id)
        RambleTasksWidgetProvider.refreshAll(context)
    }

    suspend fun emptyTrash(): Int = withContext(Dispatchers.IO) {
        val trashed = dao.getTrashedNotesOnce()
        trashed.forEach { note ->
            cancelAllRemindersForNote(note)
            deleteFileSafely(note.audioFilePath)
            deleteFileSafely(note.photoFilePath)
            dao.deleteById(note.id)
        }
        if (trashed.isNotEmpty()) {
            RambleTasksWidgetProvider.refreshAll(context)
        }
        trashed.size
    }

    suspend fun purgeExpiredTrash(retentionDays: Int = 30): Int = withContext(Dispatchers.IO) {
        val cutoff = System.currentTimeMillis() - retentionDays * 24L * 60L * 60L * 1000L
        val expired = dao.getTrashedNotesOnce().filter { (it.deletedAt ?: Long.MAX_VALUE) < cutoff }
        expired.forEach { note ->
            cancelAllRemindersForNote(note)
            deleteFileSafely(note.audioFilePath)
            deleteFileSafely(note.photoFilePath)
            dao.deleteById(note.id)
        }
        if (expired.isNotEmpty()) {
            RambleTasksWidgetProvider.refreshAll(context)
        }
        expired.size
    }
}
