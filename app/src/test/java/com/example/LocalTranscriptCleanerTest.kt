package com.example

import com.example.ai.FollowUpAction
import com.example.ai.LocalTranscriptCleaner
import com.example.data.local.OutputMode
import com.example.data.local.TaskPriority
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalTranscriptCleanerTest {

    @Test
    fun cleanAndFormat_blankInput_returnsSafeFallback() {
        val result = LocalTranscriptCleaner.cleanAndFormat("   ", OutputMode.BULLETS)
        assertEquals("Voice Memo", result.title)
        assertEquals("", result.transcript)
        assertTrue(result.bullets.isEmpty())
        assertTrue(result.tasks.isEmpty())
        assertEquals(listOf("Audio"), result.tags)
        assertNull(result.calendarEvent)
        assertNull(result.emailDraft)
    }

    @Test
    fun cleanAndFormat_stripsFillersAndNormalizesBullets() {
        val raw = "um we need to review the q1 launch deck tomorrow at 10am. uh also send an email to alex@example.com."
        val result = LocalTranscriptCleaner.cleanAndFormat(raw, OutputMode.BULLETS)

        assertTrue(result.formattedBody.contains("• "))
        assertTrue(!result.transcript.contains("um ", ignoreCase = true))
        assertTrue(!result.transcript.contains("uh ", ignoreCase = true))
        assertTrue(result.tasks.isNotEmpty())
        assertTrue(result.tags.contains("Work"))
        assertNotNull(result.calendarEvent)
        assertEquals("tomorrow", result.calendarEvent?.dateHint?.lowercase())
        assertNotNull(result.emailDraft)
        assertEquals("alex@example.com", result.emailDraft?.recipient)
    }

    @Test
    fun cleanAndFormat_modesFormatDistinctly() {
        val raw = "Remember to finish the launch report today. Call mom tonight."
        val tasks = LocalTranscriptCleaner.cleanAndFormat(raw, OutputMode.TASKS)
        val email = LocalTranscriptCleaner.cleanAndFormat(raw, OutputMode.EMAIL)
        val post = LocalTranscriptCleaner.cleanAndFormat(raw, OutputMode.POST)
        val prose = LocalTranscriptCleaner.cleanAndFormat(raw, OutputMode.PROSE)

        assertTrue(tasks.formattedBody.contains("☐ "))
        assertTrue(email.formattedBody.contains("Subject:"))
        assertNotNull(post.socialPost)
        assertEquals(prose.transcript, prose.formattedBody)
    }

    @Test
    fun inferLocalTaskMeta_detectsPriorityAndDueHint() {
        val tasks = listOf(
            "Urgent: submit invoice today",
            "Maybe reorganize bookshelf someday",
            "Review notes with team"
        )
        val meta = LocalTranscriptCleaner.inferLocalTaskMeta(tasks)

        assertEquals(TaskPriority.HIGH, meta[0]?.priority)
        assertEquals("Today", meta[0]?.dueHint)
        assertEquals(TaskPriority.LOW, meta[1]?.priority)
        assertNull(meta[2])
    }

    @Test
    fun inferLocalTags_fallsBackByMode() {
        assertEquals(listOf("Outreach"), LocalTranscriptCleaner.inferLocalTags("Hello there", OutputMode.EMAIL))
        assertEquals(listOf("Ideas"), LocalTranscriptCleaner.inferLocalTags("Hello there", OutputMode.POST))
        assertEquals(listOf("Actions"), LocalTranscriptCleaner.inferLocalTags("Hello there", OutputMode.TASKS))
        assertEquals(listOf("Notes"), LocalTranscriptCleaner.inferLocalTags("Hello there", OutputMode.PROSE))
    }

    @Test
    fun applyLocalFollowUp_supportsAllActions() {
        val raw = "Just wanted to share the roadmap update. Let's try to ship onboarding improvements. Need to update tests."
        val shorter = LocalTranscriptCleaner.applyLocalFollowUp(raw, "", OutputMode.BULLETS, FollowUpAction.SHORTER.instruction)
        val warmer = LocalTranscriptCleaner.applyLocalFollowUp(raw, "", OutputMode.PROSE, FollowUpAction.WARMER.instruction)
        val direct = LocalTranscriptCleaner.applyLocalFollowUp(raw, "", OutputMode.BULLETS, FollowUpAction.DIRECT.instruction)
        val moreTasks = LocalTranscriptCleaner.applyLocalFollowUp(raw, "", OutputMode.TASKS, FollowUpAction.MORE_TASKS.instruction)

        assertTrue(shorter.formattedBody.lines().size <= 3)
        assertTrue(warmer.formattedBody.startsWith("Hope you're doing well!"))
        assertTrue(!direct.formattedBody.contains("Just wanted to", ignoreCase = true))
        assertTrue(moreTasks.formattedBody.contains("☐ "))
        assertEquals("Local Refiner (Free)", moreTasks.modelUsed)
    }
}
