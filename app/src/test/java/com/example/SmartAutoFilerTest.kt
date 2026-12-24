package com.example

import com.example.ai.SmartAutoFiler
import com.example.data.local.NotebookColor
import com.example.data.local.RambleNotebook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SmartAutoFilerTest {

    private val work = RambleNotebook(id = "nb_work", name = "Work", colorKey = NotebookColor.COBALT.key)
    private val personal = RambleNotebook(id = "nb_personal", name = "Personal", colorKey = NotebookColor.FOREST.key)
    private val ideas = RambleNotebook(id = "nb_ideas", name = "Ideas", colorKey = NotebookColor.TERRACOTTA.key)
    private val notebooks = listOf(work, personal, ideas)

    @Test
    fun suggestNotebook_directNameBeatsKeywordMatch() {
        val suggested = SmartAutoFiler.suggestNotebook(
            title = "Ideas review",
            body = "Quick brainstorm about ideas",
            transcript = "Let's review the ideas backlog",
            tags = listOf("ideas"),
            tasks = emptyList(),
            notebooks = notebooks
        )
        assertEquals(ideas.id, suggested?.id)
    }

    @Test
    fun suggestNotebook_routesSemanticKeywords() {
        val workMatch = SmartAutoFiler.suggestNotebook(
            title = "Q1 sync",
            body = "Client deadline and sprint review deck",
            transcript = "",
            tags = emptyList(),
            tasks = listOf("Send invoice to client"),
            notebooks = notebooks
        )
        val personalMatch = SmartAutoFiler.suggestNotebook(
            title = "Weekend errands",
            body = "Buy groceries and coffee beans before dinner with mom",
            transcript = "",
            tags = emptyList(),
            tasks = emptyList(),
            notebooks = notebooks
        )
        assertEquals(work.id, workMatch?.id)
        assertEquals(personal.id, personalMatch?.id)
    }

    @Test
    fun suggestNotebook_returnsNullForEmptyBlankOrUnmatched() {
        assertNull(SmartAutoFiler.suggestNotebook("Work", "meeting", "", emptyList(), emptyList(), emptyList()))
        assertNull(SmartAutoFiler.suggestNotebook("  ", "", "", emptyList(), emptyList(), notebooks))
        assertNull(SmartAutoFiler.suggestNotebook("XYZ", "qwert asdf zxcv", "", emptyList(), emptyList(), notebooks))
    }
}
