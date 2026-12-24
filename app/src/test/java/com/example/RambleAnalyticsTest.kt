package com.example

import com.example.data.RambleAnalytics
import com.example.data.local.OutputMode
import com.example.data.local.RambleNoteEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RambleAnalyticsTest {

    private fun note(
        id: Long,
        createdAt: Long,
        title: String = "Note $id",
        body: String = "One two three",
        mode: OutputMode = OutputMode.BULLETS,
        tags: List<String> = emptyList(),
        tasks: List<String> = emptyList(),
        checked: Set<Int> = emptySet(),
        durationMs: Long = 0L,
        bookmarks: List<Long> = emptyList(),
        isArchived: Boolean = false,
        isTrashed: Boolean = false
    ) = RambleNoteEntity(
        id = id,
        createdAt = createdAt,
        updatedAt = createdAt,
        title = title,
        modeKey = mode.key,
        formattedBody = body,
        tagsJson = RambleNoteEntity.encodeStringList(tags),
        tasksJson = RambleNoteEntity.encodeIndexedStringList(tasks),
        checkedTasksJson = RambleNoteEntity.encodeIntSet(checked),
        durationMs = durationMs,
        bookmarksJson = RambleNoteEntity.encodeLongList(bookmarks),
        isArchived = isArchived,
        deletedAt = if (isTrashed) createdAt else null
    )

    @Test
    fun computeWeeklyInsights_emptyList_returnsZeroedStatsAndSevenBuckets() {
        val data = RambleAnalytics.computeWeeklyInsights(emptyList())
        assertEquals(0, data.currentStreakDays)
        assertEquals(0, data.longestStreakDays)
        assertEquals(0, data.totalActiveNotes)
        assertEquals(0f, data.taskCompletionRate, 0.0001f)
        assertEquals(7, data.dailyActivity.size)
        assertTrue(data.dailyActivity.last().isToday)
    }

    @Test
    fun computeWeeklyInsights_excludesArchivedAndTrashedAndAggregatesMetrics() {
        val now = System.currentTimeMillis()
        val dayMs = 86_400_000L
        val notes = listOf(
            note(
                id = 1,
                createdAt = now,
                body = "four words right here",
                mode = OutputMode.TASKS,
                tags = listOf("Launch", "Product"),
                tasks = listOf("Task A", "Task B"),
                checked = setOf(0),
                durationMs = 60_000L,
                bookmarks = listOf(10_000L, 20_000L)
            ),
            note(
                id = 2,
                createdAt = now - dayMs,
                body = "two words",
                mode = OutputMode.TASKS,
                tags = listOf("launch"),
                tasks = listOf("Task C"),
                checked = setOf(0),
                durationMs = 30_000L
            ),
            note(id = 3, createdAt = now, isArchived = true, tags = listOf("Hidden")),
            note(id = 4, createdAt = now, isTrashed = true, tags = listOf("Deleted"))
        )

        val data = RambleAnalytics.computeWeeklyInsights(notes)
        assertEquals(2, data.totalActiveNotes)
        assertEquals(2, data.notesThisWeek)
        assertEquals(2, data.currentStreakDays)
        assertEquals(2, data.longestStreakDays)
        assertEquals(90_000L, data.speakingDurationThisWeekMs)
        assertEquals(6, data.totalWordsThisWeek)
        assertEquals(2, data.bookmarksThisWeek)
        assertEquals(2, data.completedTasksCount)
        assertEquals(3, data.totalTasksCount)
        assertEquals(2f / 3f, data.taskCompletionRate, 0.001f)
        assertEquals("Launch", data.topTopics.first().tag)
        assertEquals(2, data.topTopics.first().count)
        assertEquals(OutputMode.TASKS.label, data.topModes.first().label)
    }

    @Test
    fun findRelatedNotes_ranksSharedTagsAndExcludesSelfAndTrash() {
        val now = System.currentTimeMillis()
        val target = note(1, now, title = "Launch Roadmap", body = "design review pricing", tags = listOf("Launch"))
        val strong = note(2, now - 1000, title = "Launch Legal Check", body = "pricing contract", tags = listOf("Launch"))
        val weak = note(3, now - 2000, title = "Design Ideas", body = "unrelated topic", tags = listOf("Design"))
        val trashed = note(4, now, title = "Launch Trash", body = "pricing", tags = listOf("Launch"), isTrashed = true)

        val related = RambleAnalytics.findRelatedNotes(target, listOf(target, weak, trashed, strong))
        assertEquals(listOf(2L, 3L), related.map { it.note.id })
        assertTrue(related.first().reason.contains("#Launch"))
        assertTrue(related[1].reason.contains("design"))
    }
}
