package com.example

import com.example.actions.AndroidActionLauncher
import com.example.data.local.OutputMode
import com.example.data.local.RambleNoteEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AndroidActionLauncherTest {

    @Test
    fun buildMarkdownExport_includesTitleTagsBodyChecklistAndTranscript() {
        val note = RambleNoteEntity(
            title = "Launch Sync",
            modeKey = OutputMode.TASKS.key,
            formattedBody = "Reviewed timeline and owners.",
            rawTranscript = "Let's finalize the launch timeline.",
            tagsJson = RambleNoteEntity.encodeStringList(listOf("Work", "Product Launch")),
            tasksJson = RambleNoteEntity.encodeIndexedStringList(listOf("Send deck", "Book room")),
            checkedTasksJson = RambleNoteEntity.encodeIntSet(setOf(0))
        )

        val md = AndroidActionLauncher.buildMarkdownExport(note)
        assertTrue(md.contains("# Launch Sync"))
        assertTrue(md.contains("#Work #ProductLaunch"))
        assertTrue(md.contains("Reviewed timeline and owners."))
        assertTrue(md.contains("- [x] Send deck"))
        assertTrue(md.contains("- [ ] Book room"))
        assertTrue(md.contains("> Transcript: Let's finalize the launch timeline."))
    }

    @Test
    fun buildFullVaultMarkdown_joinsMultipleNotes() {
        val n1 = RambleNoteEntity(title = "First", formattedBody = "Body 1")
        val n2 = RambleNoteEntity(title = "Second", formattedBody = "Body 2")

        val vault = AndroidActionLauncher.buildFullVaultMarkdown(listOf(n1, n2))
        assertTrue(vault.contains("# Ramble Voice Notes Vault"))
        assertTrue(vault.contains("Exported 2 notes"))
        assertTrue(vault.contains("# First"))
        assertTrue(vault.contains("# Second"))
    }

    @Test
    fun buildExternalAiPrompt_containsTranscriptAndMode() {
        val note = RambleNoteEntity(
            title = "Alex Reply",
            modeKey = OutputMode.EMAIL.key,
            rawTranscript = "Reply to Alex about Tuesday",
            formattedBody = "Fallback body"
        )
        val prompt = AndroidActionLauncher.buildExternalAiPrompt(note)
        assertTrue(prompt.contains("email"))
        assertTrue(prompt.contains("Reply to Alex about Tuesday"))
    }

    @Test
    fun resolveStartTimeMillis_parsesIsoTomorrowWeekdayAndFallback() {
        val baseCal = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, 24, 14, 30, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val base = baseCal.timeInMillis

        val iso = Calendar.getInstance().apply {
            timeInMillis = AndroidActionLauncher.resolveStartTimeMillis("2027-01-15", "9:45 AM", base)
        }
        assertEquals(2027, iso.get(Calendar.YEAR))
        assertEquals(Calendar.JANUARY, iso.get(Calendar.MONTH))
        assertEquals(15, iso.get(Calendar.DAY_OF_MONTH))
        assertEquals(9, iso.get(Calendar.HOUR_OF_DAY))
        assertEquals(45, iso.get(Calendar.MINUTE))

        val tomorrow = Calendar.getInstance().apply {
            timeInMillis = AndroidActionLauncher.resolveStartTimeMillis("tomorrow", "10:00 AM", base)
        }
        assertEquals(25, tomorrow.get(Calendar.DAY_OF_MONTH))
        assertEquals(10, tomorrow.get(Calendar.HOUR_OF_DAY))

        val monday = Calendar.getInstance().apply {
            timeInMillis = AndroidActionLauncher.resolveStartTimeMillis("monday", "noon", base)
        }
        assertEquals(Calendar.MONDAY, monday.get(Calendar.DAY_OF_WEEK))
        assertEquals(12, monday.get(Calendar.HOUR_OF_DAY))
        assertTrue(monday.timeInMillis > base)

        val fallback = Calendar.getInstance().apply {
            timeInMillis = AndroidActionLauncher.resolveStartTimeMillis("invalid", "not a time", base)
        }
        assertEquals(15, fallback.get(Calendar.HOUR_OF_DAY))
        assertEquals(0, fallback.get(Calendar.MINUTE))
    }
}
