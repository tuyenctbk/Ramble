package com.example.ai

import com.example.data.local.OutputMode

data class GuidedWalkPrompt(
    val id: String,
    val title: String,
    val subtitle: String,
    val recommendedMode: OutputMode,
    val estimatedMinutes: Int,
    val cues: List<String>,
    val aiDirective: String
)

object GuidedWalkPrompts {
    val ALL: List<GuidedWalkPrompt> = listOf(
        GuidedWalkPrompt(
            id = "morning_plan",
            title = "Morning Plan",
            subtitle = "Set your top 3 priorities and clear mental clutter before work",
            recommendedMode = OutputMode.TASKS,
            estimatedMinutes = 3,
            cues = listOf(
                "What are the 1–3 outcomes that would make today a win?",
                "What meetings, deadlines, or errands are on your radar?",
                "What is one distraction or blocker you want to avoid today?"
            ),
            aiDirective = "Structure this as a crisp Morning Action Plan highlighting Top 3 Priorities, Schedule/Deadlines, and Focus Guardrails. Extract concrete high-priority tasks with 'Today' due hints where appropriate."
        ),
        GuidedWalkPrompt(
            id = "evening_reflection",
            title = "Evening Reflection",
            subtitle = "Unwind, capture wins, lessons learned, and tomorrow's first step",
            recommendedMode = OutputMode.PROSE,
            estimatedMinutes = 4,
            cues = listOf(
                "What went well today or gave you energy?",
                "What felt draining, frustrating, or unfinished?",
                "What is the single most important thing to carry into tomorrow?"
            ),
            aiDirective = "Structure this as a warm, articulate Evening Reflection with sections for Highlights & Wins, Lessons & Friction, and Tomorrow's Starting Point. Extract any carry-over commitments into tasks."
        ),
        GuidedWalkPrompt(
            id = "one_on_one_prep",
            title = "1:1 Meeting Prep",
            subtitle = "Organize updates, blockers, feedback, and questions while walking",
            recommendedMode = OutputMode.BULLETS,
            estimatedMinutes = 3,
            cues = listOf(
                "Who are you meeting with and what is the main goal?",
                "What progress or wins do you want to share?",
                "What blockers, decisions, or feedback do you need from them?"
            ),
            aiDirective = "Structure this as an executive 1:1 Meeting Agenda with clear bullet sections: Key Updates, Decisions Needed, Blockers/Feedback, and Questions to Ask."
        ),
        GuidedWalkPrompt(
            id = "pitch_story",
            title = "Idea & Pitch Builder",
            subtitle = "Turn a rough product or content idea into a sharp pitch",
            recommendedMode = OutputMode.POST,
            estimatedMinutes = 3,
            cues = listOf(
                "What problem or insight sparked this idea?",
                "Who is it for and why does it matter right now?",
                "What is the punchiest one-line takeaway or call to action?"
            ),
            aiDirective = "Distill the speaker's idea into a crisp, compelling hook, core insight, and takeaway. Populate `socialPost` with a punchy, share-ready summary under 280 characters."
        ),
        GuidedWalkPrompt(
            id = "decision_check",
            title = "Decision Clarity",
            subtitle = "Talk through options, trade-offs, and your gut instinct",
            recommendedMode = OutputMode.BULLETS,
            estimatedMinutes = 4,
            cues = listOf(
                "What exact decision are you trying to make?",
                "What are the realistic options and biggest trade-offs?",
                "If you had to decide in 5 minutes, what would you choose and why?"
            ),
            aiDirective = "Structure this as a crisp Decision Memo: The Decision, Options & Trade-offs, Risks to Watch, and Recommended Next Step."
        ),
        GuidedWalkPrompt(
            id = "weekly_reset",
            title = "Weekly Reset",
            subtitle = "Review the past 7 days and lock in next week's focus",
            recommendedMode = OutputMode.BULLETS,
            estimatedMinutes = 5,
            cues = listOf(
                "What were your biggest wins or milestones this week?",
                "Which loose ends or open loops are still nagging at you?",
                "What are your top themes and commitments for next week?"
            ),
            aiDirective = "Structure this as a Weekly Review with sections: Wins This Week, Loose Ends to Close, and Next Week's Focus. Extract all mentioned loose ends as concrete tasks."
        )
    )

    fun byId(id: String?): GuidedWalkPrompt? =
        if (id.isNullOrBlank()) null else ALL.firstOrNull { it.id == id }
}
