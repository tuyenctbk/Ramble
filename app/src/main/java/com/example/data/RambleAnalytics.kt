package com.example.data

import com.example.data.local.RambleNoteEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class DailyActivityPoint(
    val dayLabel: String,
    val isToday: Boolean,
    val noteCount: Int,
    val durationMs: Long
)

data class TopicTrendItem(
    val tag: String,
    val count: Int,
    val shareFraction: Float
)

data class ModeTrendItem(
    val label: String,
    val count: Int
)

data class WeeklyInsightsData(
    val currentStreakDays: Int = 0,
    val longestStreakDays: Int = 0,
    val notesThisWeek: Int = 0,
    val totalActiveNotes: Int = 0,
    val speakingDurationThisWeekMs: Long = 0L,
    val totalWordsThisWeek: Int = 0,
    val completedTasksCount: Int = 0,
    val totalTasksCount: Int = 0,
    val bookmarksThisWeek: Int = 0,
    val dailyActivity: List<DailyActivityPoint> = emptyList(),
    val topTopics: List<TopicTrendItem> = emptyList(),
    val topModes: List<ModeTrendItem> = emptyList()
) {
    val taskCompletionRate: Float
        get() = if (totalTasksCount <= 0) 0f else (completedTasksCount.toFloat() / totalTasksCount.toFloat()).coerceIn(0f, 1f)
}

data class RelatedNoteSuggestion(
    val note: RambleNoteEntity,
    val reason: String
)

object RambleAnalytics {

    private val STOP_WORDS = setOf(
        "the", "and", "for", "with", "that", "this", "from", "have", "will", "your",
        "about", "into", "just", "like", "what", "when", "then", "them", "they",
        "been", "were", "make", "need", "some", "more", "very", "also", "note",
        "voice", "ramble", "walking", "today", "tomorrow", "week"
    )

    fun computeWeeklyInsights(allNotes: List<RambleNoteEntity>): WeeklyInsightsData {
        val validNotes = allNotes.filter { !it.isTrashed && !it.isArchived }
        if (validNotes.isEmpty()) {
            return WeeklyInsightsData(dailyActivity = buildEmptyWeekDays())
        }

        val todayDayNum = dayKey(System.currentTimeMillis())
        val activeDayNumbers = validNotes
            .map { dayKey(it.createdAt) }
            .filter { it <= todayDayNum }
            .distinct()
            .sorted()

        // Current streak (consecutive days ending today or yesterday)
        val daySet = activeDayNumbers.toSet()
        var currentStreak = 0
        var probe = if (todayDayNum in daySet) todayDayNum else todayDayNum - 1
        while (probe in daySet) {
            currentStreak++
            probe--
        }

        // Longest streak across all recorded history
        var longestStreak = 0
        var run = 0
        var prevDay: Long? = null
        activeDayNumbers.forEach { d ->
            val previous = prevDay
            run = if (previous != null && d == previous + 1L) run + 1 else 1
            if (run > longestStreak) longestStreak = run
            prevDay = d
        }

        // Last 7 days breakdown (6 days ago -> today)
        val dayLabelFmt = SimpleDateFormat("EEE", Locale.getDefault())
        val weekStartDay = todayDayNum - 6L
        val notesThisWeekList = validNotes.filter { dayKey(it.createdAt) in weekStartDay..todayDayNum }

        val byDay = notesThisWeekList.groupBy { dayKey(it.createdAt) }
        val dailyActivity = (0..6).map { offset ->
            val cal = startOfTodayCalendar().apply { add(Calendar.DAY_OF_YEAR, -(6 - offset)) }
            val key = dayKey(cal.timeInMillis)
            val dayNotes = byDay[key].orEmpty()
            DailyActivityPoint(
                dayLabel = dayLabelFmt.format(Date(cal.timeInMillis)),
                isToday = offset == 6,
                noteCount = dayNotes.size,
                durationMs = dayNotes.sumOf { it.durationMs }
            )
        }

        val speakingMs = notesThisWeekList.sumOf { it.durationMs }
        val totalWords = notesThisWeekList.sumOf { note ->
            val src = note.rawTranscript.ifBlank { note.formattedBody }
            src.split(Regex("\\s+")).count { it.isNotBlank() }
        }
        val bookmarksThisWeek = notesThisWeekList.sumOf { it.parseBookmarksMs().size }

        var completedTasks = 0
        var totalTasks = 0
        validNotes.forEach { note ->
            val tasks = note.parseTasks()
            val checked = note.parseCheckedIndices()
            totalTasks += tasks.size
            completedTasks += checked.count { it in tasks.indices }
        }

        val tagBuckets = mutableMapOf<String, MutableList<String>>()
        validNotes.flatMap { it.parseTags() }.forEach { rawTag ->
            val clean = rawTag.trim()
            if (clean.isNotEmpty()) {
                tagBuckets.getOrPut(clean.lowercase(Locale.ROOT)) { mutableListOf() }.add(clean)
            }
        }
        val tagCounts = tagBuckets.values
            .map { variants ->
                val display = variants.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: variants.first()
                display to variants.size
            }
            .sortedByDescending { it.second }
            .take(5)
        val maxTagCount = tagCounts.firstOrNull()?.second?.coerceAtLeast(1) ?: 1
        val topTopics = tagCounts.map { (tag, count) ->
            TopicTrendItem(
                tag = tag,
                count = count,
                shareFraction = (count.toFloat() / maxTagCount.toFloat()).coerceIn(0.12f, 1f)
            )
        }

        val topModes = validNotes
            .groupingBy { it.modeDisplayLabel }
            .eachCount()
            .entries
            .sortedByDescending { it.value }
            .take(4)
            .map { ModeTrendItem(label = it.key, count = it.value) }

        return WeeklyInsightsData(
            currentStreakDays = currentStreak,
            longestStreakDays = longestStreak,
            notesThisWeek = notesThisWeekList.size,
            totalActiveNotes = validNotes.size,
            speakingDurationThisWeekMs = speakingMs,
            totalWordsThisWeek = totalWords,
            completedTasksCount = completedTasks,
            totalTasksCount = totalTasks,
            bookmarksThisWeek = bookmarksThisWeek,
            dailyActivity = dailyActivity,
            topTopics = topTopics,
            topModes = topModes
        )
    }

    fun findRelatedNotes(
        target: RambleNoteEntity,
        allNotes: List<RambleNoteEntity>,
        limit: Int = 3
    ): List<RelatedNoteSuggestion> {
        val targetTags = target.parseTags().map { it.lowercase(Locale.ROOT) }.toSet()
        val targetKeywords = extractKeywords("${target.title} ${target.formattedBody}")

        return allNotes
            .asSequence()
            .filter { it.id != target.id && !it.isTrashed }
            .mapNotNull { candidate ->
                val candTags = candidate.parseTags()
                val sharedTags = candTags.filter { it.lowercase(Locale.ROOT) in targetTags }
                val candKeywords = extractKeywords("${candidate.title} ${candidate.formattedBody}")
                val sharedKeywords = targetKeywords.intersect(candKeywords)
                val sameModeBonus = if (candidate.modeKey == target.modeKey) 1 else 0
                val score = sharedTags.size * 5 + sharedKeywords.size * 2 + sameModeBonus
                if (score <= 1) return@mapNotNull null

                val reason = when {
                    sharedTags.isNotEmpty() -> sharedTags.take(2).joinToString(" · ") { "#$it" }
                    sharedKeywords.isNotEmpty() -> "Related: ${sharedKeywords.take(2).joinToString(", ")}"
                    else -> "Same mode (${candidate.modeDisplayLabel})"
                }
                Triple(candidate, reason, score)
            }
            .sortedWith(
                compareByDescending<Triple<RambleNoteEntity, String, Int>> { it.third }
                    .thenByDescending { it.first.createdAt }
            )
            .take(limit)
            .map { RelatedNoteSuggestion(note = it.first, reason = it.second) }
            .toList()
    }

    private fun extractKeywords(text: String): Set<String> {
        return text.lowercase(Locale.ROOT)
            .split(Regex("""[^\p{L}\p{N}]+"""))
            .filter { it.length >= 4 && it !in STOP_WORDS }
            .toSet()
    }

    private fun startOfTodayCalendar(): Calendar = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }

    private fun dayKey(millis: Long): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        return Math.floorDiv(millis + cal.timeZone.getOffset(millis), 86_400_000L)
    }

    private fun buildEmptyWeekDays(): List<DailyActivityPoint> {
        val dayLabelFmt = SimpleDateFormat("EEE", Locale.getDefault())
        return (0..6).map { offset ->
            val cal = startOfTodayCalendar().apply { add(Calendar.DAY_OF_YEAR, -(6 - offset)) }
            DailyActivityPoint(
                dayLabel = dayLabelFmt.format(Date(cal.timeInMillis)),
                isToday = offset == 6,
                noteCount = 0,
                durationMs = 0L
            )
        }
    }
}
