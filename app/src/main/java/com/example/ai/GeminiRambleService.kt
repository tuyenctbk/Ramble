package com.example.ai

import android.util.Base64
import android.util.Log
import com.example.audio.RecordingForegroundService
import com.example.data.local.CalendarActionPayload
import com.example.data.local.CustomOutputMode
import com.example.data.local.EmailActionPayload
import com.example.data.local.OutputMode
import com.example.data.local.QuotaState
import com.example.data.local.RambleNoteEntity
import com.example.data.local.TaskMeta
import com.example.data.local.TaskPriority
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val TAG = "GeminiRambleService"
private const val MAX_INLINE_AUDIO_BYTES = 18 * 1024 * 1024

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

sealed interface AiPolishOutcome {
    data class Success(
        val result: StructuredRambleResult,
        val usedByok: Boolean,
        val usedFallbackLite: Boolean = false
    ) : AiPolishOutcome
    data class TransientFailure(val message: String) : AiPolishOutcome
    data class PermanentFailure(val message: String) : AiPolishOutcome
}

data class DailyDigestResult(
    val scopeLabel: String,
    val headline: String,
    val summary: String,
    val topPriorities: List<String>,
    val themes: List<String>,
    val noteCount: Int,
    val engineLabel: String
)

data class AskNotesAnswer(
    val question: String,
    val answer: String,
    val citedNoteIds: List<Long>,
    val engineLabel: String
)

sealed interface SynthesisOutcome<out T> {
    data class Success<T>(val data: T, val usedByok: Boolean) : SynthesisOutcome<T>
    data class Error(val message: String) : SynthesisOutcome<Nothing>
}

class GeminiRambleService {

    private val rambleResponseSchema: Schema = Schema.obj(
        properties = mapOf(
            "title" to Schema.string(description = "Short, crisp 3-6 word editorial title summarizing the note"),
            "transcript" to Schema.string(description = "Clean verbatim transcript with filler words removed and proper punctuation"),
            "formattedBody" to Schema.string(description = "Main polished output tailored strictly to the requested output mode"),
            "bullets" to Schema.array(
                items = Schema.string(),
                description = "3 to 6 concise, high-signal bullet takeaways"
            ),
            "tasks" to Schema.array(
                items = Schema.string(),
                description = "Concrete actionable next steps extracted from the ramble; empty array if none"
            ),
            "taskDetails" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "text" to Schema.string(description = "Exact task text matching the tasks array"),
                        "priority" to Schema.enumeration(
                            values = listOf("high", "medium", "low"),
                            description = "Urgency: high if urgent/asap/deadline, low if optional/someday, else medium"
                        ),
                        "dueHint" to Schema.string(description = "Short due date hint like Today, Tomorrow, Friday, or empty string if none")
                    ),
                    optionalProperties = listOf("dueHint")
                ),
                description = "Optional priority and due date metadata aligned with extracted tasks"
            ),
            "tags" to Schema.array(
                items = Schema.string(),
                description = "1 to 3 concise one-word category tags such as Work, Personal, Ideas, Errands, Health, Finance"
            ),
            "calendarEvent" to Schema.obj(
                properties = mapOf(
                    "title" to Schema.string(description = "Calendar event title"),
                    "dateHint" to Schema.string(description = "Relative or explicit date like 'tomorrow', 'Friday', or '2026-12-24'"),
                    "timeHint" to Schema.string(description = "Time like '10:00 AM' or '3:30 PM'"),
                    "durationMinutes" to Schema.integer(description = "Estimated duration in minutes"),
                    "notes" to Schema.string(description = "Short agenda or context")
                ),
                optionalProperties = listOf("dateHint", "timeHint", "durationMinutes", "notes"),
                description = "Detected meeting, reminder, or deadline to add to calendar; omit if none"
            ),
            "emailDraft" to Schema.obj(
                properties = mapOf(
                    "recipient" to Schema.string(description = "Recipient email address or name if mentioned, else empty string"),
                    "subject" to Schema.string(description = "Clear concise email subject line"),
                    "body" to Schema.string(description = "Polished ready-to-send email body")
                ),
                optionalProperties = listOf("recipient"),
                description = "Ready-to-send email draft when email mode is selected or user mentions emailing someone; omit if not applicable"
            ),
            "socialPost" to Schema.string(
                description = "Crisp social post / tweet under 280 characters when Post mode is selected or note is an insight"
            )
        ),
        optionalProperties = listOf("taskDetails", "calendarEvent", "emailDraft", "socialPost")
    )

    private val digestSchema: Schema = Schema.obj(
        properties = mapOf(
            "headline" to Schema.string(description = "Crisp editorial 4-8 word headline capturing the essence of these notes"),
            "summary" to Schema.string(description = "Cohesive 2-4 sentence executive synthesis of what the user thought through"),
            "topPriorities" to Schema.array(
                items = Schema.string(),
                description = "Top 3 to 5 highest-impact action priorities across these notes"
            ),
            "themes" to Schema.array(
                items = Schema.string(),
                description = "2 to 4 recurring themes or focus areas"
            )
        )
    )

    private val askNotesSchema: Schema = Schema.obj(
        properties = mapOf(
            "answer" to Schema.string(description = "Direct, accurate answer grounded strictly in the provided notes"),
            "citedNoteIds" to Schema.array(
                items = Schema.integer(),
                description = "Exact numeric IDs of the notes referenced to answer the question"
            )
        )
    )

    private val systemPromptContent: Content = content {
        text(
            """
            You are Ramble, an executive voice-to-action editor for Android.
            Turn messy spoken walking thoughts (audio or transcript) into clean, immediately actionable outputs.
            - Remove filler words ("um", "uh", "like", "you know"), false starts, and repetitions while preserving exact meaning, names, numbers, and intent.
            - Never invent facts, people, or deadlines that were not spoken.
            - Always assign 1-3 concise category tags (e.g., Work, Personal, Ideas, Errands, Health, Finance).
            - Always extract concrete tasks and any calendar event or email draft implied by the speaker so the user can trigger one-tap Android Intents.
            - Return strictly valid JSON matching the schema.
            """.trimIndent()
        )
    }

    private fun buildGenerationConfig(schema: Schema, level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = schema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private data class CachedPolishEntry(
        val outcome: AiPolishOutcome.Success,
        val expiresAtMs: Long
    )

    private val dedupCacheLock = Any()
    private val dedupCache = object : LinkedHashMap<String, CachedPolishEntry>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, CachedPolishEntry>?): Boolean =
            size > 24
    }

    private fun buildDedupKey(
        audioFilePath: String?,
        photoFilePath: String?,
        rawTranscript: String,
        mode: OutputMode,
        instructionText: String,
        preferEconomyLite: Boolean,
        useByok: Boolean
    ): String {
        val audioSig = audioFilePath?.let { p -> "${p}:${File(p).length()}" }.orEmpty()
        val photoSig = photoFilePath?.let { p -> "${p}:${File(p).length()}" }.orEmpty()
        return "${mode.key}|$useByok|$preferEconomyLite|$audioSig|$photoSig|${rawTranscript.hashCode()}|${instructionText.hashCode()}"
    }

    private fun getCachedOutcome(key: String): AiPolishOutcome.Success? = synchronized(dedupCacheLock) {
        val now = System.currentTimeMillis()
        val entry = dedupCache[key] ?: return null
        if (entry.expiresAtMs <= now) {
            dedupCache.remove(key)
            return null
        }
        entry.outcome
    }

    private fun putCachedOutcome(key: String, outcome: AiPolishOutcome.Success) = synchronized(dedupCacheLock) {
        dedupCache[key] = CachedPolishEntry(
            outcome = outcome,
            expiresAtMs = System.currentTimeMillis() + AiModelConfig.DEDUP_CACHE_TTL_MS
        )
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = AiModelConfig.PRIMARY_REASONING_MODEL,
            generationConfig = buildGenerationConfig(rambleResponseSchema, ThinkingLevel.LOW),
            systemInstruction = systemPromptContent
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = AiModelConfig.ECONOMY_LITE_MODEL,
            generationConfig = buildGenerationConfig(rambleResponseSchema, ThinkingLevel.MINIMAL),
            systemInstruction = systemPromptContent
        )
    }

    private val primaryDigestModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = AiModelConfig.PRIMARY_REASONING_MODEL,
            generationConfig = buildGenerationConfig(digestSchema, ThinkingLevel.LOW)
        )
    }

    private val fallbackDigestModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = AiModelConfig.ECONOMY_LITE_MODEL,
            generationConfig = buildGenerationConfig(digestSchema, ThinkingLevel.MINIMAL)
        )
    }

    private val primaryAskModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = AiModelConfig.PRIMARY_REASONING_MODEL,
            generationConfig = buildGenerationConfig(askNotesSchema, ThinkingLevel.LOW)
        )
    }

    private val fallbackAskModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = AiModelConfig.ECONOMY_LITE_MODEL,
            generationConfig = buildGenerationConfig(askNotesSchema, ThinkingLevel.MINIMAL)
        )
    }

    private val byokHttpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    suspend fun polishRamble(
        audioFilePath: String?,
        rawTranscript: String,
        mode: OutputMode,
        customMode: CustomOutputMode? = null,
        photoFilePath: String? = null,
        bookmarksMs: List<Long> = emptyList(),
        speakerLabelsEnabled: Boolean = false,
        guidedPromptDirective: String? = null,
        outputLanguage: String = QuotaState.DEFAULT_OUTPUT_LANGUAGE,
        customGlossary: String = "",
        byokApiKey: String? = null,
        preferEconomyLite: Boolean = false
    ): AiPolishOutcome {
        val instruction = buildModeInstruction(
            mode = mode,
            customMode = customMode,
            rawTranscript = rawTranscript,
            hasAudio = !audioFilePath.isNullOrBlank(),
            hasPhoto = !photoFilePath.isNullOrBlank(),
            bookmarksMs = bookmarksMs,
            speakerLabelsEnabled = speakerLabelsEnabled,
            guidedPromptDirective = guidedPromptDirective,
            outputLanguage = outputLanguage,
            customGlossary = customGlossary
        )
        return executeAiTransform(
            audioFilePath = audioFilePath,
            photoFilePath = photoFilePath,
            rawTranscript = rawTranscript,
            mode = mode,
            instructionText = instruction,
            byokApiKey = byokApiKey,
            preferEconomyLite = preferEconomyLite
        )
    }

    suspend fun refineRamble(
        audioFilePath: String?,
        rawTranscript: String,
        currentBody: String,
        mode: OutputMode,
        modeDisplayLabel: String,
        followUpInstruction: String,
        photoFilePath: String? = null,
        outputLanguage: String = QuotaState.DEFAULT_OUTPUT_LANGUAGE,
        customGlossary: String = "",
        byokApiKey: String? = null,
        preferEconomyLite: Boolean = false
    ): AiPolishOutcome {
        val personalization = buildPersonalizationDirectives(outputLanguage, customGlossary)
        val prompt = buildString {
            appendLine("Apply this follow-up refinement to the existing voice note:")
            appendLine("Refinement request: $followUpInstruction")
            appendLine("Keep target output mode: $modeDisplayLabel")
            if (!photoFilePath.isNullOrBlank()) {
                appendLine("An attached photo is included for visual context (e.g., whiteboard, receipt, notes, or object) — incorporate relevant facts/text from the image.")
            }
            appendLine("Preserve accurate facts, names, dates, and tags, and update formattedBody, tasks, taskDetails (priority & dueHint), bullets, calendarEvent, and emailDraft to reflect the refinement.")
            if (personalization.isNotBlank()) {
                appendLine(personalization)
            }
            if (rawTranscript.isNotBlank()) {
                appendLine("\nOriginal transcript:\n$rawTranscript")
            }
            if (currentBody.isNotBlank()) {
                appendLine("\nCurrent formatted version:\n$currentBody")
            }
        }
        return executeAiTransform(
            audioFilePath = if (rawTranscript.isBlank()) audioFilePath else null,
            photoFilePath = photoFilePath,
            rawTranscript = rawTranscript.ifBlank { currentBody },
            mode = mode,
            instructionText = prompt,
            byokApiKey = byokApiKey,
            preferEconomyLite = preferEconomyLite
        )
    }

    suspend fun appendVoiceFollowUp(
        existingNote: RambleNoteEntity,
        followUpAudioPath: String,
        customMode: CustomOutputMode? = null,
        bookmarksMs: List<Long> = emptyList(),
        speakerLabelsEnabled: Boolean = false,
        outputLanguage: String = QuotaState.DEFAULT_OUTPUT_LANGUAGE,
        customGlossary: String = "",
        byokApiKey: String? = null,
        preferEconomyLite: Boolean = false
    ): AiPolishOutcome {
        val personalization = buildPersonalizationDirectives(outputLanguage, customGlossary)
        val targetLabel = customMode?.name ?: existingNote.modeDisplayLabel
        val existingTasks = existingNote.parseTasks()
        val prompt = buildString {
            appendLine("APPEND VOICE FOLLOW-UP TO EXISTING NOTE")
            appendLine("The user recorded a new voice follow-up audio (attached) to add to an existing note.")
            appendLine("Target Output Mode: $targetLabel")
            if (customMode != null) {
                appendLine("Custom mode template: ${customMode.instruction}")
            }
            appendLine("1. Transcribe the new follow-up voice recording accurately.")
            appendLine("2. Combine the earlier transcript with the new follow-up in `transcript` (separated by a clean paragraph break).")
            appendLine("3. Produce an updated, unified `title`, `formattedBody`, `bullets`, `tasks`, `taskDetails` (with priority & dueHint), `tags`, and any `calendarEvent` or `emailDraft` that merges the old context + new follow-up without dropping prior facts.")
            if (speakerLabelsEnabled) {
                appendLine("MEETING SPEAKER LABELS ENABLED: Identify distinct speakers in the audio and prefix every speaker turn on its own line in `transcript` as `Speaker 1:`, `Speaker 2:` (or their spoken names like `Alex:`, `Sam:`). Attribute action item owners in `tasks` and `formattedBody` when clear.")
            }
            if (bookmarksMs.isNotEmpty()) {
                val marks = bookmarksMs.joinToString(", ") { RecordingForegroundService.formatDuration(it) }
                appendLine("FLAGGED MOMENTS: The speaker tapped Highlight Bookmark at these timestamps in the follow-up audio ($marks). Pay special attention to what is said right around those moments and prioritize them in `bullets` and `formattedBody`.")
            }
            if (!existingNote.photoFilePath.isNullOrBlank()) {
                appendLine("Also incorporate visual details from the attached reference photo.")
            }
            if (personalization.isNotBlank()) {
                appendLine(personalization)
            }
            appendLine()
            appendLine("EXISTING NOTE:")
            appendLine("Title: ${existingNote.title}")
            if (existingNote.rawTranscript.isNotBlank()) {
                appendLine("Earlier Transcript:\n${existingNote.rawTranscript}")
            }
            if (existingNote.formattedBody.isNotBlank()) {
                appendLine("Current Summary:\n${existingNote.formattedBody}")
            }
            if (existingTasks.isNotEmpty()) {
                appendLine("Existing Tasks:\n${existingTasks.joinToString("\n") { "- $it" }}")
            }
        }
        return executeAiTransform(
            audioFilePath = followUpAudioPath,
            photoFilePath = existingNote.photoFilePath,
            rawTranscript = existingNote.rawTranscript.ifBlank { existingNote.formattedBody },
            mode = existingNote.mode,
            instructionText = prompt,
            byokApiKey = byokApiKey,
            preferEconomyLite = preferEconomyLite
        )
    }

    suspend fun mergeNotes(
        notes: List<RambleNoteEntity>,
        targetMode: OutputMode,
        customMode: CustomOutputMode? = null,
        outputLanguage: String = QuotaState.DEFAULT_OUTPUT_LANGUAGE,
        customGlossary: String = "",
        byokApiKey: String? = null,
        preferEconomyLite: Boolean = false
    ): AiPolishOutcome {
        if (notes.isEmpty()) {
            return AiPolishOutcome.PermanentFailure("Select at least 2 notes to merge.")
        }
        val targetLabel = customMode?.name ?: targetMode.label
        val modeGuidance = if (customMode != null) {
            "Follow this user-defined custom template strictly for `formattedBody`: ${customMode.instruction}"
        } else {
            when (targetMode) {
                OutputMode.BULLETS -> "Synthesize all notes into one cohesive, de-duplicated executive brief in `formattedBody` (using '• ' per line)."
                OutputMode.TASKS -> "Combine and de-duplicate every commitment across these notes into one prioritized action plan in `formattedBody` (using '☐ ' per line)."
                OutputMode.EMAIL -> "Synthesize these notes into a single polished, ready-to-send email in `formattedBody` AND populate `emailDraft`."
                OutputMode.POST -> "Distill the shared insight across these notes into one crisp social post under 280 characters AND populate `socialPost`."
                OutputMode.PROSE -> "Weave these notes into one clear, structured memo or narrative document in `formattedBody`."
            }
        }
        val personalization = buildPersonalizationDirectives(outputLanguage, customGlossary)
        val contextBlock = buildNotesContextBlock(notes.take(12))
        val combinedTranscript = notes.joinToString("\n\n") { n ->
            "${n.title}: ${n.rawTranscript.ifBlank { n.formattedBody }}"
        }

        val prompt = buildString {
            appendLine("MERGE & SYNTHESIZE MULTIPLE VOICE NOTES (${notes.size} notes)")
            appendLine("Target Output Mode: $targetLabel")
            appendLine(modeGuidance)
            appendLine("Merge related points cleanly without repeating duplicates. Extract unified `bullets`, de-duplicated `tasks`, 1-3 `tags`, and any implied `calendarEvent` or `emailDraft`.")
            appendLine("In `transcript`, provide a concise unified source recap of all merged notes.")
            if (personalization.isNotBlank()) {
                appendLine(personalization)
            }
            appendLine()
            appendLine("NOTES TO MERGE:")
            append(contextBlock)
        }

        return executeAiTransform(
            audioFilePath = null,
            photoFilePath = null,
            rawTranscript = combinedTranscript,
            mode = targetMode,
            instructionText = prompt,
            byokApiKey = byokApiKey,
            preferEconomyLite = preferEconomyLite
        )
    }

    suspend fun generateDailyDigest(
        notes: List<RambleNoteEntity>,
        scopeLabel: String,
        outputLanguage: String = QuotaState.DEFAULT_OUTPUT_LANGUAGE,
        customGlossary: String = "",
        byokApiKey: String? = null,
        preferEconomyLite: Boolean = false
    ): SynthesisOutcome<DailyDigestResult> {
        if (notes.isEmpty()) {
            return SynthesisOutcome.Error("No notes available to synthesize yet.")
        }

        val contextBlock = buildNotesContextBlock(notes.take(25))
        val personalization = buildPersonalizationDirectives(outputLanguage, customGlossary)
        val prompt = buildString {
            appendLine("Synthesize these personal voice notes ($scopeLabel) into an executive Daily Digest.")
            appendLine("Only include facts, themes, and action items actually present in the notes below.")
            if (personalization.isNotBlank()) {
                appendLine(personalization)
            }
            appendLine()
            appendLine("NOTES:")
            append(contextBlock)
        }

        if (!byokApiKey.isNullOrBlank()) {
            return runByokJson(
                prompt = prompt + "\nRespond ONLY with raw JSON keys: headline (string), summary (string), topPriorities (string[]), themes (string[]).",
                apiKey = byokApiKey
            ) { jsonString ->
                parseDigestJson(jsonString, scopeLabel, notes.size, "BYOK (${AiModelConfig.ECONOMY_LITE_MODEL})")
            }
        }

        return try {
            val (jsonString, usedModel) = runWithFallback(
                primary = primaryDigestModel,
                fallback = fallbackDigestModel,
                preferEconomyLite = preferEconomyLite
            ) { model, label ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) buffer.append(delta)
                }
                buffer.toString() to label
            }
            if (jsonString.isBlank()) {
                SynthesisOutcome.Error("Model returned an empty digest.")
            } else {
                SynthesisOutcome.Success(
                    data = parseDigestJson(jsonString, scopeLabel, notes.size, usedModel),
                    usedByok = false
                )
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Daily digest timed out", e)
            SynthesisOutcome.Error("Digest generation timed out. Please try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Daily digest failed", e)
            SynthesisOutcome.Error(e.localizedMessage ?: "Failed to generate digest.")
        }
    }

    suspend fun askMyNotes(
        question: String,
        notes: List<RambleNoteEntity>,
        outputLanguage: String = QuotaState.DEFAULT_OUTPUT_LANGUAGE,
        customGlossary: String = "",
        byokApiKey: String? = null,
        preferEconomyLite: Boolean = false
    ): SynthesisOutcome<AskNotesAnswer> {
        if (notes.isEmpty()) {
            return SynthesisOutcome.Error("Record or type a few voice notes first before asking questions.")
        }

        val contextBlock = buildNotesContextBlock(notes.take(35))
        val personalization = buildPersonalizationDirectives(outputLanguage, customGlossary)
        val prompt = buildString {
            appendLine("You are answering a user's question grounded strictly in their saved personal voice notes below.")
            appendLine("Cite the exact numeric ID of every note you used in `citedNoteIds`.")
            appendLine("If the notes do not contain the answer, clearly say so without making anything up.")
            if (personalization.isNotBlank()) {
                appendLine(personalization)
            }
            appendLine()
            appendLine("USER QUESTION:")
            appendLine(question)
            appendLine()
            appendLine("SAVED VOICE NOTES:")
            append(contextBlock)
        }

        if (!byokApiKey.isNullOrBlank()) {
            return runByokJson(
                prompt = prompt + "\nRespond ONLY with raw JSON keys: answer (string), citedNoteIds (integer[]).",
                apiKey = byokApiKey
            ) { jsonString ->
                parseAskNotesJson(jsonString, question, notes, "BYOK (${AiModelConfig.ECONOMY_LITE_MODEL})")
            }
        }

        return try {
            val (jsonString, usedModel) = runWithFallback(
                primary = primaryAskModel,
                fallback = fallbackAskModel,
                preferEconomyLite = preferEconomyLite
            ) { model, label ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) buffer.append(delta)
                }
                buffer.toString() to label
            }
            if (jsonString.isBlank()) {
                SynthesisOutcome.Error("Model returned an empty answer.")
            } else {
                SynthesisOutcome.Success(
                    data = parseAskNotesJson(jsonString, question, notes, usedModel),
                    usedByok = false
                )
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Ask My Notes timed out", e)
            SynthesisOutcome.Error("Question timed out. Please try again.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Ask My Notes failed", e)
            SynthesisOutcome.Error(e.localizedMessage ?: "Failed to search notes with AI.")
        }
    }

    private suspend fun executeAiTransform(
        audioFilePath: String?,
        photoFilePath: String?,
        rawTranscript: String,
        mode: OutputMode,
        instructionText: String,
        byokApiKey: String?,
        preferEconomyLite: Boolean = false
    ): AiPolishOutcome {
        val useByok = !byokApiKey.isNullOrBlank()
        val dedupKey = buildDedupKey(
            audioFilePath = audioFilePath,
            photoFilePath = photoFilePath,
            rawTranscript = rawTranscript,
            mode = mode,
            instructionText = instructionText,
            preferEconomyLite = preferEconomyLite,
            useByok = useByok
        )
        getCachedOutcome(dedupKey)?.let { cached ->
            Log.d(TAG, "Serving deduplicated AI result from 45s cache")
            return cached
        }
        val outcome = if (useByok) {
            polishWithByok(audioFilePath, photoFilePath, rawTranscript, mode, instructionText, byokApiKey)
        } else {
            polishWithFirebaseAi(audioFilePath, photoFilePath, rawTranscript, mode, instructionText, preferEconomyLite)
        }
        if (outcome is AiPolishOutcome.Success) {
            putCachedOutcome(dedupKey, outcome)
        }
        return outcome
    }

    private suspend fun polishWithFirebaseAi(
        audioFilePath: String?,
        photoFilePath: String?,
        rawTranscript: String,
        mode: OutputMode,
        instructionText: String,
        preferEconomyLite: Boolean = false
    ): AiPolishOutcome {
        val audioBytes = readMediaBytesIfValid(audioFilePath)
        val photoBytes = readMediaBytesIfValid(photoFilePath)
        if (audioBytes == null && photoBytes == null && rawTranscript.isBlank()) {
            return AiPolishOutcome.PermanentFailure("No audio, photo, or transcript available to process.")
        }

        val audioMimeType = inferAudioMimeType(audioFilePath)
        val photoMimeType = inferImageMimeType(photoFilePath)
        val promptContent = content {
            if (audioBytes != null) {
                inlineData(audioBytes, audioMimeType)
            }
            if (photoBytes != null) {
                inlineData(photoBytes, photoMimeType)
            }
            text(instructionText)
        }

        return try {
            val (jsonString, usedModel) = runWithFallback(
                primary = primaryModel,
                fallback = fallbackModel,
                preferEconomyLite = preferEconomyLite
            ) { model, modelLabel ->
                val buffer = StringBuilder()
                model.generateContentStream(promptContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                    }
                }
                buffer.toString() to modelLabel
            }

            if (jsonString.isBlank()) {
                return AiPolishOutcome.TransientFailure("Model returned an empty response.")
            }

            val parsed = parseStructuredJson(jsonString, usedModel, rawTranscript, mode)
            val cascaded = !preferEconomyLite && usedModel == AiModelConfig.ECONOMY_LITE_MODEL
            AiPolishOutcome.Success(result = parsed, usedByok = false, usedFallbackLite = cascaded)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Firebase AI polish timed out after fallback", e)
            AiPolishOutcome.TransientFailure("AI request timed out. Saved locally and queued for retry.")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Firebase AI polish failed", e)
            if (isTransientAiFailure(e) || isNetworkException(e)) {
                AiPolishOutcome.TransientFailure(
                    e.localizedMessage ?: "Cloud AI temporarily busy or offline."
                )
            } else {
                AiPolishOutcome.PermanentFailure(
                    e.localizedMessage ?: "AI processing failed."
                )
            }
        }
    }

    private suspend fun polishWithByok(
        audioFilePath: String?,
        photoFilePath: String?,
        rawTranscript: String,
        mode: OutputMode,
        instructionText: String,
        apiKey: String
    ): AiPolishOutcome = withContext(Dispatchers.IO) {
        val audioBytes = readMediaBytesIfValid(audioFilePath)
        val photoBytes = readMediaBytesIfValid(photoFilePath)
        if (audioBytes == null && photoBytes == null && rawTranscript.isBlank()) {
            return@withContext AiPolishOutcome.PermanentFailure("No audio, photo, or transcript available to process.")
        }

        try {
            val audioMimeType = inferAudioMimeType(audioFilePath)
            val photoMimeType = inferImageMimeType(photoFilePath)
            val partsArray = JSONArray()
            if (audioBytes != null) {
                partsArray.put(
                    JSONObject().put(
                        "inlineData",
                        JSONObject()
                            .put("mimeType", audioMimeType)
                            .put("data", Base64.encodeToString(audioBytes, Base64.NO_WRAP))
                    )
                )
            }
            if (photoBytes != null) {
                partsArray.put(
                    JSONObject().put(
                        "inlineData",
                        JSONObject()
                            .put("mimeType", photoMimeType)
                            .put("data", Base64.encodeToString(photoBytes, Base64.NO_WRAP))
                    )
                )
            }
            val jsonPrompt = instructionText +
                "\nRespond ONLY with raw valid JSON having keys: title, transcript, formattedBody, bullets (string[]), tasks (string[]), optional taskDetails ([{text, priority: high|medium|low, dueHint}]), tags (string[]), optional calendarEvent ({title, dateHint, timeHint, durationMinutes, notes}), optional emailDraft ({recipient, subject, body}), optional socialPost (string)."
            partsArray.put(JSONObject().put("text", jsonPrompt))

            val bodyJson = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject()
                            .put("role", "user")
                            .put("parts", partsArray)
                    )
                )
                put(
                    "generationConfig",
                    JSONObject()
                        .put("responseMimeType", "application/json")
                        .put("maxOutputTokens", 4096)
                )
            }

            val url = "https://generativelanguage.googleapis.com/v1beta/models/${AiModelConfig.ECONOMY_LITE_MODEL}:generateContent"
            val request = Request.Builder()
                .url(url)
                .header("x-goog-api-key", apiKey)
                .post(bodyJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            byokHttpClient.newCall(request).execute().use { response ->
                val rawBody = response.body.string()
                if (!response.isSuccessful) {
                    val code = response.code
                    return@withContext if (code == 429 || code == 503 || code == 504) {
                        AiPolishOutcome.TransientFailure("BYOK key hit rate limit (HTTP $code). Queued for retry.")
                    } else {
                        AiPolishOutcome.PermanentFailure("BYOK request rejected (HTTP $code). Check your API key in Settings.")
                    }
                }
                val root = JSONObject(rawBody)
                val textOut = root.optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?.optJSONObject(0)
                    ?.optString("text", "")
                    .orEmpty()

                if (textOut.isBlank()) {
                    return@withContext AiPolishOutcome.TransientFailure("BYOK returned an empty response.")
                }

                val parsed = parseStructuredJson(textOut, "BYOK (${AiModelConfig.ECONOMY_LITE_MODEL})", rawTranscript, mode)
                AiPolishOutcome.Success(result = parsed, usedByok = true)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "BYOK request failed", e)
            if (isNetworkException(e)) {
                AiPolishOutcome.TransientFailure("Offline or network error while using BYOK key.")
            } else {
                AiPolishOutcome.PermanentFailure(e.localizedMessage ?: "BYOK processing error.")
            }
        }
    }

    private suspend fun <T> runByokJson(
        prompt: String,
        apiKey: String,
        parser: (String) -> T
    ): SynthesisOutcome<T> = withContext(Dispatchers.IO) {
        try {
            val bodyJson = JSONObject().apply {
                put(
                    "contents",
                    JSONArray().put(
                        JSONObject()
                            .put("role", "user")
                            .put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                    )
                )
                put(
                    "generationConfig",
                    JSONObject()
                        .put("responseMimeType", "application/json")
                        .put("maxOutputTokens", 4096)
                )
            }
            val url = "https://generativelanguage.googleapis.com/v1beta/models/${AiModelConfig.ECONOMY_LITE_MODEL}:generateContent"
            val request = Request.Builder()
                .url(url)
                .header("x-goog-api-key", apiKey)
                .post(bodyJson.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            byokHttpClient.newCall(request).execute().use { response ->
                val rawBody = response.body.string()
                if (!response.isSuccessful) {
                    return@withContext SynthesisOutcome.Error("BYOK request failed (HTTP ${response.code}).")
                }
                val textOut = JSONObject(rawBody).optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?.optJSONObject(0)
                    ?.optString("text", "")
                    .orEmpty()
                if (textOut.isBlank()) {
                    SynthesisOutcome.Error("BYOK returned an empty response.")
                } else {
                    SynthesisOutcome.Success(parser(textOut), usedByok = true)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "BYOK synthesis failed", e)
            SynthesisOutcome.Error(e.localizedMessage ?: "BYOK request failed.")
        }
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        preferEconomyLite: Boolean = false,
        block: suspend (GenerativeModel, String) -> T
    ): T {
        if (preferEconomyLite) {
            return withTimeout(AiModelConfig.ECONOMY_TIMEOUT_MS) {
                block(fallback, AiModelConfig.ECONOMY_LITE_MODEL)
            }
        }
        try {
            return withTimeout(AiModelConfig.PRIMARY_TIMEOUT_MS) {
                block(primary, AiModelConfig.PRIMARY_REASONING_MODEL)
            }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${AiModelConfig.PRIMARY_TIMEOUT_MS}ms; failing over to ${AiModelConfig.ECONOMY_LITE_MODEL}", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient error; failing over to ${AiModelConfig.ECONOMY_LITE_MODEL}", e)
        }
        return withTimeout(AiModelConfig.ECONOMY_TIMEOUT_MS) {
            block(fallback, AiModelConfig.ECONOMY_LITE_MODEL)
        }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private fun isNetworkException(e: Exception): Boolean {
        val name = e.javaClass.simpleName.lowercase()
        val msg = e.message.orEmpty().lowercase()
        return "unknownhost" in name ||
            "connect" in name ||
            "sockettimeout" in name ||
            "ioexception" in name ||
            "unable to resolve host" in msg ||
            "network" in msg
    }

    private fun readMediaBytesIfValid(path: String?): ByteArray? {
        if (path.isNullOrBlank()) return null
        val file = File(path)
        if (!file.exists() || file.length() <= 0L || file.length() > MAX_INLINE_AUDIO_BYTES) {
            return null
        }
        return try {
            file.readBytes()
        } catch (e: Exception) {
            Log.e(TAG, "Failed to read media file", e)
            null
        }
    }

    private fun inferImageMimeType(path: String?): String {
        val ext = path?.substringAfterLast('.', "")?.lowercase().orEmpty()
        return when (ext) {
            "png" -> "image/png"
            "webp" -> "image/webp"
            else -> "image/jpeg"
        }
    }

    private fun inferAudioMimeType(path: String?): String {
        val ext = path?.substringAfterLast('.', "")?.lowercase().orEmpty()
        return when (ext) {
            "mp3" -> "audio/mpeg"
            "wav" -> "audio/wav"
            "ogg", "oga", "opus" -> "audio/ogg"
            "aac" -> "audio/aac"
            "flac" -> "audio/flac"
            "webm" -> "audio/webm"
            "3gp", "3gpp" -> "audio/3gpp"
            else -> "audio/mp4"
        }
    }

    private fun buildPersonalizationDirectives(
        outputLanguage: String,
        customGlossary: String
    ): String {
        val parts = mutableListOf<String>()
        if (outputLanguage.isNotBlank() && outputLanguage != QuotaState.DEFAULT_OUTPUT_LANGUAGE) {
            parts.add("OUTPUT LANGUAGE REQUIREMENT: Write all generated titles, summaries, formattedBody, bullets, tasks, email drafts, and answers in $outputLanguage (translate naturally from the spoken language while preserving exact intent and names).")
        }
        val terms = customGlossary
            .split(",", "\n", ";")
            .map { it.trim() }
            .filter { it.isNotBlank() }
        if (terms.isNotEmpty()) {
            parts.add("PERSONAL GLOSSARY / EXACT SPELLINGS: Preserve these exact spellings and capitalizations whenever spoken or referenced: ${terms.joinToString(", ")}.")
        }
        return parts.joinToString("\n")
    }

    private fun buildModeInstruction(
        mode: OutputMode,
        customMode: CustomOutputMode?,
        rawTranscript: String,
        hasAudio: Boolean,
        hasPhoto: Boolean,
        bookmarksMs: List<Long>,
        speakerLabelsEnabled: Boolean,
        guidedPromptDirective: String?,
        outputLanguage: String,
        customGlossary: String
    ): String {
        val targetLabel = customMode?.name ?: mode.label
        val modeGuidance = if (customMode != null) {
            "Follow this user-defined custom output template strictly for `formattedBody`: ${customMode.instruction}"
        } else {
            when (mode) {
                OutputMode.BULLETS -> "Format `formattedBody` as a crisp, scannable bulleted executive summary (using '• ' per line)."
                OutputMode.TASKS -> "Format `formattedBody` as a prioritized action checklist (using '☐ ' per line) with crisp verb-first tasks."
                OutputMode.EMAIL -> "Format `formattedBody` as a polished, ready-to-send email with a concise Subject line and warm professional tone, AND populate `emailDraft`."
                OutputMode.POST -> "Format `formattedBody` as a sharp, engaging social post / tweet under 280 characters with zero hashtag spam, AND populate `socialPost`."
                OutputMode.PROSE -> "Format `formattedBody` as clean, articulate, well-structured journal or memo prose."
            }
        }
        val personalization = buildPersonalizationDirectives(outputLanguage, customGlossary)

        return buildString {
            appendLine("Target Output Mode: $targetLabel")
            appendLine(modeGuidance)
            if (!guidedPromptDirective.isNullOrBlank()) {
                appendLine("GUIDED WALK TEMPLATE: $guidedPromptDirective")
            }
            appendLine("Also extract `bullets`, `tasks`, `taskDetails` (priority high/medium/low & dueHint when implied), 1-3 concise `tags`, and if the speaker mentions scheduling/deadlines/meetings populate `calendarEvent`, or if they mention writing/replying to someone populate `emailDraft`.")
            if (speakerLabelsEnabled) {
                appendLine("MEETING SPEAKER LABELS ENABLED: Detect distinct voices or speakers in the conversation. Format `transcript` with a new line per speaker turn labeled `Speaker 1:`, `Speaker 2:` (or real names if introduced, e.g., `Maya:`, `David:`). In `formattedBody` and `tasks`, clearly attribute decisions and action owners by speaker (e.g., `[Maya] Finalize pricing sheet`), and include `Meeting` in `tags` when 2+ speakers are present.")
            }
            if (bookmarksMs.isNotEmpty()) {
                val marks = bookmarksMs.joinToString(", ") { RecordingForegroundService.formatDuration(it) }
                appendLine("FLAGGED HIGHLIGHTS: While recording, the speaker explicitly flagged key moments at these timestamps: $marks. Pay special attention to what is spoken around those moments and highlight them prominently in `bullets` and `formattedBody`.")
            }
            if (hasPhoto) {
                appendLine("PHOTO CONTEXT ATTACHED: Analyze the attached image (e.g., whiteboard, receipt, slide, or sketch) and combine its text/details seamlessly with the voice note into the summary, bullets, and tasks.")
            }
            if (personalization.isNotBlank()) {
                appendLine(personalization)
            }
            if (hasAudio && rawTranscript.isBlank()) {
                appendLine("Transcribe the attached voice recording accurately and transform it.")
            } else if (hasAudio && rawTranscript.isNotBlank()) {
                appendLine("Use the attached audio and this draft transcript context:")
                appendLine(rawTranscript)
            } else if (rawTranscript.isNotBlank()) {
                appendLine("Transform this messy voice ramble:")
                appendLine(rawTranscript)
            } else if (hasPhoto) {
                appendLine("Extract key insights, notes, and actionable tasks from the attached image.")
            }
        }
    }

    private fun buildNotesContextBlock(notes: List<RambleNoteEntity>): String {
        val fmt = SimpleDateFormat("MMM d, h:mm a", Locale.US)
        return notes.joinToString("\n---\n") { note ->
            val tags = note.parseTags().joinToString(", ")
            val tasks = note.parseTasks().joinToString("; ")
            buildString {
                appendLine("[ID=${note.id}] (${fmt.format(Date(note.createdAt))}) Title: ${note.title}")
                if (tags.isNotBlank()) appendLine("Tags: $tags")
                appendLine("Summary: ${note.formattedBody.take(450)}")
                if (tasks.isNotBlank()) appendLine("Tasks: $tasks")
                if (note.rawTranscript.isNotBlank()) appendLine("Transcript: ${note.rawTranscript.take(450)}")
            }.trim()
        }
    }

    private fun extractJsonObject(raw: String): JSONObject {
        val trimmed = raw.trim()
            .removePrefix("```json")
            .removePrefix("```JSON")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        val jsonPayload = if (start >= 0 && end > start) trimmed.substring(start, end + 1) else trimmed
        return JSONObject(jsonPayload)
    }

    private fun parseDigestJson(
        jsonString: String,
        scopeLabel: String,
        noteCount: Int,
        engineLabel: String
    ): DailyDigestResult {
        val obj = extractJsonObject(jsonString)
        return DailyDigestResult(
            scopeLabel = scopeLabel,
            headline = obj.optString("headline", "").trim().ifBlank { "Your Walking Digest" },
            summary = obj.optString("summary", "").trim(),
            topPriorities = jsonArrayToList(obj.optJSONArray("topPriorities")),
            themes = jsonArrayToList(obj.optJSONArray("themes")),
            noteCount = noteCount,
            engineLabel = engineLabel
        )
    }

    private fun parseAskNotesJson(
        jsonString: String,
        question: String,
        notes: List<RambleNoteEntity>,
        engineLabel: String
    ): AskNotesAnswer {
        val obj = extractJsonObject(jsonString)
        val validIds = notes.map { it.id }.toSet()
        val arr = obj.optJSONArray("citedNoteIds")
        val cited = buildList {
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val id = arr.optLong(i, -1L)
                    if (id in validIds && id !in this) add(id)
                }
            }
        }
        return AskNotesAnswer(
            question = question,
            answer = obj.optString("answer", "").trim().ifBlank { "No matching details found in your saved notes." },
            citedNoteIds = cited,
            engineLabel = engineLabel
        )
    }

    private fun parseStructuredJson(
        jsonString: String,
        modelUsed: String,
        fallbackTranscript: String,
        mode: OutputMode
    ): StructuredRambleResult {
        val obj = extractJsonObject(jsonString)
        val title = obj.optString("title", "").trim().ifBlank { "Voice Note" }
        val transcript = obj.optString("transcript", "").trim().ifBlank { fallbackTranscript }
        val formattedBody = obj.optString("formattedBody", "").trim().ifBlank { transcript }

        val bullets = jsonArrayToList(obj.optJSONArray("bullets"))
        val tasks = jsonArrayToList(obj.optJSONArray("tasks"))
        val taskMeta = parseTaskDetails(obj.optJSONArray("taskDetails"), tasks)
            .ifEmpty { LocalTranscriptCleaner.inferLocalTaskMeta(tasks) }
        val rawTags = jsonArrayToList(obj.optJSONArray("tags"))
            .map { tag -> tag.replace("#", "").trim().replaceFirstChar { it.uppercase() } }
            .filter { it.isNotBlank() }
            .take(3)
        val tags = rawTags.ifEmpty { LocalTranscriptCleaner.inferLocalTags(transcript, mode) }

        val calObj = obj.optJSONObject("calendarEvent")
        val calendarEvent = calObj?.let { c ->
            val calTitle = c.optString("title", "").trim()
            if (calTitle.isBlank()) null else CalendarActionPayload(
                title = calTitle,
                dateHint = c.optString("dateHint", ""),
                timeHint = c.optString("timeHint", ""),
                durationMinutes = c.optInt("durationMinutes", 30).coerceIn(10, 480),
                notes = c.optString("notes", "")
            )
        }

        val emailObj = obj.optJSONObject("emailDraft")
        val emailDraft = emailObj?.let { em ->
            val subj = em.optString("subject", "").trim()
            val body = em.optString("body", "").trim()
            if (subj.isBlank() && body.isBlank()) null else EmailActionPayload(
                recipient = em.optString("recipient", "").trim(),
                subject = subj,
                body = body
            )
        }

        val socialPost = obj.optString("socialPost", "").trim().takeIf { it.isNotBlank() }

        return StructuredRambleResult(
            title = title,
            transcript = transcript,
            formattedBody = formattedBody,
            bullets = bullets,
            tasks = tasks,
            taskMeta = taskMeta,
            tags = tags,
            calendarEvent = calendarEvent,
            emailDraft = emailDraft,
            socialPost = socialPost,
            modelUsed = modelUsed
        )
    }

    private fun parseTaskDetails(arr: JSONArray?, tasks: List<String>): Map<Int, TaskMeta> {
        if (arr == null || tasks.isEmpty()) return emptyMap()
        return buildMap {
            for (i in 0 until arr.length()) {
                val item = arr.optJSONObject(i) ?: continue
                val text = item.optString("text", "").trim()
                val priority = TaskPriority.fromKey(item.optString("priority", "medium"))
                val dueHint = item.optString("dueHint", "").trim()
                if (priority == TaskPriority.MEDIUM && dueHint.isBlank()) continue
                val targetIndex = tasks.indexOfFirst { it.equals(text, ignoreCase = true) }
                    .takeIf { it >= 0 }
                    ?: if (i in tasks.indices) i else continue
                put(targetIndex, TaskMeta(priority = priority, dueHint = dueHint))
            }
        }
    }

    private fun jsonArrayToList(arr: JSONArray?): List<String> {
        if (arr == null) return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val item = arr.optString(i, "").trim()
                if (item.isNotBlank()) add(item)
            }
        }
    }
}
