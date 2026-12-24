package com.example

import com.example.data.local.CalendarActionPayload
import com.example.data.local.EmailActionPayload
import com.example.data.local.OutputMode
import com.example.data.local.PolishStatus
import com.example.data.local.RambleNoteEntity
import com.example.data.local.TaskMeta
import com.example.data.local.TaskPriority
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RambleNoteEntityTest {

    @Test
    fun roundTripJsonEncodingAndDecoding() {
        val cal = CalendarActionPayload("Sync", "Tomorrow", "10:00 AM", 45, "Agenda")
        val email = EmailActionPayload("alex@example.com", "Follow up", "Hello Alex")
        val meta = mapOf(
            0 to TaskMeta(TaskPriority.HIGH, "Today"),
            2 to TaskMeta(TaskPriority.LOW, "Next week")
        )

        val entity = RambleNoteEntity(
            title = "Round Trip",
            bulletsJson = RambleNoteEntity.encodeStringList(listOf("First", "Second")),
            tasksJson = RambleNoteEntity.encodeIndexedStringList(listOf("A", "B", "C")),
            checkedTasksJson = RambleNoteEntity.encodeIntSet(setOf(0, 2)),
            bookmarksJson = RambleNoteEntity.encodeLongList(listOf(1_000L, 5_500L)),
            tagsJson = RambleNoteEntity.encodeStringList(listOf("Work", "Launch")),
            taskMetaJson = RambleNoteEntity.encodeTaskMetaMap(meta),
            calendarJson = RambleNoteEntity.encodeCalendarAction(cal),
            emailJson = RambleNoteEntity.encodeEmailAction(email)
        )

        assertEquals(listOf("First", "Second"), entity.parseBullets())
        assertEquals(listOf("A", "B", "C"), entity.parseTasks())
        assertEquals(setOf(0, 2), entity.parseCheckedIndices())
        assertEquals(listOf(1_000L, 5_500L), entity.parseBookmarksMs())
        assertEquals(listOf("Work", "Launch"), entity.parseTags())
        assertEquals(meta, entity.parseTaskMetaMap())
        assertEquals(cal, entity.parseCalendarAction())
        assertEquals(email, entity.parseEmailAction())
    }

    @Test
    fun malformedJson_returnsEmptyOrNullSafely() {
        val entity = RambleNoteEntity(
            title = "Malformed",
            bulletsJson = "{bad",
            tasksJson = "not-json",
            checkedTasksJson = "[x]",
            bookmarksJson = "oops",
            tagsJson = "123",
            taskMetaJson = "{corrupt",
            calendarJson = "{broken",
            emailJson = "{broken"
        )

        assertTrue(entity.parseBullets().isEmpty())
        assertTrue(entity.parseTasks().isEmpty())
        assertTrue(entity.parseCheckedIndices().isEmpty())
        assertTrue(entity.parseBookmarksMs().isEmpty())
        assertTrue(entity.parseTags().isEmpty())
        assertTrue(entity.parseTaskMetaMap().isEmpty())
        assertNull(entity.parseCalendarAction())
        assertNull(entity.parseEmailAction())
    }

    @Test
    fun customModeAndEnumFallbacks_workAsExpected() {
        val customKey = RambleNoteEntity.encodeCustomModeKey("abc123", "Standup")
        val customNote = RambleNoteEntity(title = "Custom", modeKey = customKey)
        val builtInNote = RambleNoteEntity(title = "BuiltIn", modeKey = OutputMode.EMAIL.key)

        assertTrue(customNote.isCustomMode)
        assertEquals("abc123", customNote.customModeId)
        assertEquals("Standup", customNote.modeDisplayLabel)
        assertFalse(builtInNote.isCustomMode)
        assertEquals(OutputMode.EMAIL.label, builtInNote.modeDisplayLabel)

        assertEquals(OutputMode.BULLETS, OutputMode.fromKey("unknown_mode"))
        assertEquals(PolishStatus.RAW_LOCAL, PolishStatus.fromKey("unknown_status"))
        assertEquals(TaskPriority.MEDIUM, TaskPriority.fromKey("unknown_priority"))
    }
}
