package com.example.ai

import com.example.data.local.CalendarActionPayload
import com.example.data.local.EmailActionPayload
import com.example.data.local.OutputMode
import com.example.data.local.TaskMeta
import com.example.data.local.TaskPriority

data class StructuredRambleResult(
    val title: String,
    val transcript: String,
    val formattedBody: String,
    val bullets: List<String>,
    val tasks: List<String>,
    val taskMeta: Map<Int, TaskMeta> = emptyMap(),
    val tags: List<String>,
    val calendarEvent: CalendarActionPayload?,
    val emailDraft: EmailActionPayload?,
    val socialPost: String?,
    val modelUsed: String
)

enum class FollowUpAction(val label: String, val instruction: String) {
    SHORTER(
        label = "Shorter",
        instruction = "Tighten this into half the length while keeping every concrete fact, deadline, name, and task."
    ),
    WARMER(
        label = "Warmer",
        instruction = "Rewrite the formatted output and any email draft in a warmer, friendly, human tone while preserving all facts and tasks."
    ),
    DIRECT(
        label = "More Direct",
        instruction = "Rewrite the formatted output to be punchy, executive, and direct with zero fluff."
    ),
    MORE_TASKS(
        label = "Break Into Tasks",
        instruction = "Break every implied commitment or idea into crisp, concrete, verb-first checklist tasks."
    )
}

/**
 * Always-free deterministic on-device transcript cleaner, keyword auto-tagger,
 * heuristic action extractor, and zero-credit local follow-up refiner.
 */
object LocalTranscriptCleaner {

    private val FILLER_REGEX = Regex(
        """(?i)\b(um+|uh+|er+|ah+|hmm+|you know|like,\s*|i mean,\s*|basically,\s*|literally,\s*|sort of|kind of)\b"""
    )
    private val MULTI_SPACE_REGEX = Regex("""\s{2,}""")
    private val EMAIL_REGEX = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    private val TIME_REGEX = Regex("""(?i)\b(\d{1,2}(:\d{2})?\s?(am|pm)|noon|midnight)\b""")
    private val DATE_HINT_REGEX = Regex(
        """(?i)\b(today|tonight|tomorrow|this week|next week|monday|tuesday|wednesday|thursday|friday|saturday|sunday)\b"""
    )
    private val ACTION_VERB_REGEX = Regex(
        """(?i)\b(need to|have to|must|remember to|don't forget|schedule|book|call|email|send|buy|finish|prepare|follow up|check|review|text|message|meet|submit)\b"""
    )

    private val TAG_RULES: List<Pair<String, Regex>> = listOf(
        "Work" to Regex("""(?i)\b(client|deck|launch|pricing|sprint|roadmap|meeting|team|boss|project|deadline|invoice|proposal|q1|q2|q3|q4|office)\b"""),
        "Errands" to Regex("""(?i)\b(buy|grocer|store|pickup|pick up|coffee|pharmacy|laundry|mail|package|post office|errand|milk|beans)\b"""),
        "Ideas" to Regex("""(?i)\b(idea|concept|app|feature|article|podcast|tweet|post|startup|build|design|brainstorm)\b"""),
        "Health" to Regex("""(?i)\b(gym|run|walk|doctor|dentist|workout|sleep|meds|water|stretch|health)\b"""),
        "Finance" to Regex("""(?i)\b(budget|tax|rent|bill|bank|pay|payment|expense|receipt|cost|price|pricing)\b"""),
        "Personal" to Regex("""(?i)\b(mom|dad|family|weekend|dinner|trip|vacation|friend|birthday|home|apartment)\b""")
    )

    fun cleanAndFormat(rawInput: String, mode: OutputMode): StructuredRambleResult {
        val trimmedInput = rawInput.trim()
        if (trimmedInput.isBlank()) {
            return StructuredRambleResult(
                title = "Voice Memo",
                transcript = "",
                formattedBody = "Audio saved safely on device. Tap 'Polish with AI' when credits or connection are ready, or play back your recording anytime.",
                bullets = emptyList(),
                tasks = emptyList(),
                tags = listOf("Audio"),
                calendarEvent = null,
                emailDraft = null,
                socialPost = null,
                modelUsed = "Local Cleaner (Free)"
            )
        }

        val cleaned = trimmedInput
            .replace(FILLER_REGEX, " ")
            .replace(Regex("""\s+([,.;!?])"""), "$1")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()

        val sentences = splitIntoSentences(cleaned)
        val capitalizedSentences = sentences.map { sentence ->
            val clean = sentence.trim().trimStart(',', ';', '-', ' ')
            if (clean.isEmpty()) "" else clean.replaceFirstChar { it.uppercase() }
        }.filter { it.isNotBlank() }

        val finalTranscript = capitalizedSentences.joinToString(" ") { s ->
            if (s.endsWith(".") || s.endsWith("!") || s.endsWith("?")) s else "$s."
        }

        val bullets = capitalizedSentences.take(6).map { it.trimEnd('.') }
        val extractedTasks = capitalizedSentences.filter { ACTION_VERB_REGEX.containsMatchIn(it) }
            .ifEmpty { capitalizedSentences.take(3) }
            .take(5)
            .map { it.trimEnd('.') }

        val tags = inferLocalTags(cleaned, mode)

        val dateMatch = DATE_HINT_REGEX.find(cleaned)?.value.orEmpty()
        val timeMatch = TIME_REGEX.find(cleaned)?.value.orEmpty()
        val calendarPayload = if (dateMatch.isNotBlank() || timeMatch.isNotBlank()) {
            CalendarActionPayload(
                title = buildTitle(capitalizedSentences.firstOrNull().orEmpty()),
                dateHint = dateMatch.ifBlank { "tomorrow" },
                timeHint = timeMatch.ifBlank { "10:00 AM" },
                durationMinutes = 30,
                notes = finalTranscript
            )
        } else {
            null
        }

        val emailMatch = EMAIL_REGEX.find(cleaned)?.value.orEmpty()
        val mentionsEmail = Regex("""(?i)\b(email|mail|reply|write to|send to)\b""").containsMatchIn(cleaned)
        val emailPayload = if (mode == OutputMode.EMAIL || emailMatch.isNotBlank() || mentionsEmail) {
            EmailActionPayload(
                recipient = emailMatch,
                subject = buildTitle(capitalizedSentences.firstOrNull().orEmpty()),
                body = "Hi,\n\n$finalTranscript\n\nBest,"
            )
        } else {
            null
        }

        val postText = finalTranscript.take(275).let {
            if (finalTranscript.length > 275) "${it.trimEnd()}…" else it
        }

        val formattedBody = when (mode) {
            OutputMode.BULLETS -> bullets.joinToString("\n") { "• $it" }
            OutputMode.TASKS -> extractedTasks.joinToString("\n") { "☐ $it" }
            OutputMode.EMAIL -> buildString {
                if (emailPayload != null && emailPayload.recipient.isNotBlank()) {
                    appendLine("To: ${emailPayload.recipient}")
                }
                appendLine("Subject: ${emailPayload?.subject ?: buildTitle(finalTranscript)}")
                appendLine()
                append(emailPayload?.body ?: finalTranscript)
            }
            OutputMode.POST -> postText
            OutputMode.PROSE -> finalTranscript
        }

        val inferredTaskMeta = inferLocalTaskMeta(extractedTasks)

        return StructuredRambleResult(
            title = buildTitle(capitalizedSentences.firstOrNull().orEmpty()),
            transcript = finalTranscript,
            formattedBody = formattedBody,
            bullets = bullets,
            tasks = extractedTasks,
            taskMeta = inferredTaskMeta,
            tags = tags,
            calendarEvent = calendarPayload,
            emailDraft = emailPayload,
            socialPost = if (mode == OutputMode.POST) postText else null,
            modelUsed = "Local Cleanup (Free)"
        )
    }

    fun inferLocalTaskMeta(tasks: List<String>): Map<Int, TaskMeta> {
        val highRegex = Regex("""(?i)\b(urgent|asap|immediately|critical|important|priority|must|deadline)\b""")
        val lowRegex = Regex("""(?i)\b(eventually|someday|maybe|when free|low priority|nice to have)\b""")
        return buildMap {
            tasks.forEachIndexed { idx, task ->
                val priority = when {
                    highRegex.containsMatchIn(task) -> TaskPriority.HIGH
                    lowRegex.containsMatchIn(task) -> TaskPriority.LOW
                    else -> TaskPriority.MEDIUM
                }
                val dueMatch = DATE_HINT_REGEX.find(task)?.value?.replaceFirstChar { it.uppercase() }.orEmpty()
                if (priority != TaskPriority.MEDIUM || dueMatch.isNotBlank()) {
                    put(idx, TaskMeta(priority = priority, dueHint = dueMatch))
                }
            }
        }
    }

    fun applyLocalFollowUp(
        rawTranscript: String,
        currentBody: String,
        mode: OutputMode,
        instruction: String
    ): StructuredRambleResult {
        val base = cleanAndFormat(rawTranscript.ifBlank { currentBody }, mode)
        val lower = instruction.lowercase()
        val isShorter = "short" in lower || "tight" in lower || "brief" in lower
        val isWarmer = "warm" in lower || "friendly" in lower
        val isDirect = "direct" in lower || "punchy" in lower || "executive" in lower
        val isMoreTasks = !isShorter && !isWarmer && !isDirect &&
            ("checklist" in lower || "break" in lower || "task" in lower || "action" in lower)
        val refinedBody = when {
            isShorter -> {
                val shortBullets = base.bullets.take(3).map { it.take(100) }
                if (shortBullets.isNotEmpty()) shortBullets.joinToString("\n") { "• $it" } else base.formattedBody.take(180)
            }
            isWarmer -> {
                "Hope you're doing well!\n\n${base.formattedBody}\n\nThanks so much!"
            }
            isDirect -> {
                val directLines = base.bullets.ifEmpty { splitIntoSentences(base.transcript) }
                    .map { line ->
                        line.replace(
                            Regex("""(?i)^(just wanted to|i think|maybe|probably|hope you're doing well|please feel free to|if you have time|let's try to)\s+"""),
                            ""
                        ).trim().trimEnd('.').replaceFirstChar { it.uppercase() }
                    }
                    .filter { it.isNotBlank() }
                directLines.joinToString("\n") { "• $it" }.ifBlank { base.formattedBody }
            }
            isMoreTasks -> {
                val expanded = splitIntoSentences(base.transcript).take(6)
                expanded.joinToString("\n") { "☐ ${it.trimEnd('.')}" }
            }
            else -> base.formattedBody
        }
        val refinedTasks = if (isMoreTasks) {
            splitIntoSentences(base.transcript).take(6).map { it.trimEnd('.') }
        } else {
            base.tasks
        }
        return base.copy(
            formattedBody = refinedBody,
            tasks = refinedTasks,
            modelUsed = "Local Refiner (Free)"
        )
    }

    fun inferLocalTags(text: String, mode: OutputMode): List<String> {
        val matched = TAG_RULES.filter { (_, regex) -> regex.containsMatchIn(text) }
            .map { it.first }
            .take(3)
        if (matched.isNotEmpty()) return matched
        return when (mode) {
            OutputMode.EMAIL -> listOf("Outreach")
            OutputMode.POST -> listOf("Ideas")
            OutputMode.TASKS -> listOf("Actions")
            else -> listOf("Notes")
        }
    }

    private fun splitIntoSentences(text: String): List<String> {
        val byPunctuation = text.split(Regex("""(?<=[.!?])\s+|\n+"""))
            .map { it.trim() }
            .filter { it.isNotBlank() }
        if (byPunctuation.size > 1) return byPunctuation
        return text.split(Regex("""(?i)\s+(?:and then|also|oh and|plus|then)\s+"""))
            .map { it.trim() }
            .filter { it.isNotBlank() }
    }

    private fun buildTitle(firstSentence: String): String {
        val words = firstSentence
            .replace(Regex("""[^A-Za-z0-9\s]"""), "")
            .trim()
            .split(Regex("""\s+"""))
            .filter { it.isNotBlank() }
        if (words.isEmpty()) return "Walking Ramble"
        return words.take(5).joinToString(" ").replaceFirstChar { it.uppercase() }
    }
}
