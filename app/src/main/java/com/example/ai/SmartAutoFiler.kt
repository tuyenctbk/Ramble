package com.example.ai

import com.example.data.local.RambleNotebook
import java.util.Locale

/**
 * Lightweight, instant on-device notebook matcher for Smart Auto-Filing.
 * Scores each user notebook using its name plus everyday topic keywords.
 * Consumes zero AI credits and runs offline.
 */
object SmartAutoFiler {

    private val KEYWORD_GROUPS: Map<String, List<String>> = mapOf(
        "work" to listOf(
            "meeting", "client", "project", "deadline", "sprint", "standup", "boss",
            "manager", "team", "email", "deck", "slide", "proposal", "report",
            "quarterly", "launch", "pricing", "roadmap", "invoice", "contract",
            "office", "colleague", "review", "deliverable", "release", "jira"
        ),
        "personal" to listOf(
            "family", "home", "groceries", "grocery", "buy", "shopping", "dinner",
            "lunch", "cook", "mom", "dad", "kids", "wife", "husband", "weekend",
            "birthday", "gift", "laundry", "clean", "dentist", "doctor", "pet",
            "coffee", "beans", "errand", "call home", "movie", "friend"
        ),
        "ideas" to listOf(
            "idea", "brainstorm", "concept", "startup", "product", "feature",
            "pitch", "post", "article", "blog", "podcast", "video", "youtube",
            "design", "experiment", "prototype", "insight", "what if", "imagine",
            "story", "book", "sketch", "name", "tagline"
        ),
        "health" to listOf(
            "workout", "gym", "run", "running", "walk", "steps", "sleep",
            "water", "protein", "meal", "calories", "stretch", "yoga", "meditate",
            "medicine", "vitamin", "therapy", "doctor", "dentist", "appointment"
        ),
        "finance" to listOf(
            "budget", "tax", "taxes", "bank", "rent", "mortgage", "salary",
            "expense", "receipt", "invest", "investment", "savings", "bill",
            "payment", "subscription", "credit", "refund", "insurance"
        ),
        "travel" to listOf(
            "flight", "hotel", "trip", "vacation", "airport", "passport",
            "pack", "packing", "luggage", "itinerary", "train", "rental",
            "reservation", "airbnb", "visa", "beach", "roadtrip"
        ),
        "journal" to listOf(
            "grateful", "gratitude", "feeling", "felt", "reflection", "reflect",
            "today was", "mood", "stress", "happy", "anxious", "proud", "mindset",
            "lesson", "learned", "goal", "morning", "evening"
        )
    )

    fun suggestNotebook(
        title: String,
        body: String,
        transcript: String,
        tags: List<String>,
        tasks: List<String>,
        notebooks: List<RambleNotebook>
    ): RambleNotebook? {
        if (notebooks.isEmpty()) return null

        val combined = buildString {
            append(title).append(' ')
            append(tags.joinToString(" ")).append(' ')
            append(tasks.joinToString(" ")).append(' ')
            append(body.take(800)).append(' ')
            append(transcript.take(1000))
        }.lowercase(Locale.US)

        if (combined.isBlank()) return null

        val tokens = combined.split(Regex("[^a-z0-9]+"))
            .filter { it.length >= 2 }
            .toSet()

        var bestNotebook: RambleNotebook? = null
        var bestScore = 0

        for (notebook in notebooks) {
            val nbNameLower = notebook.name.trim().lowercase(Locale.US)
            if (nbNameLower.isBlank()) continue

            var score = 0

            // Strong match if user directly mentions the notebook name
            if (combined.contains(nbNameLower)) {
                score += 6
            }
            nbNameLower.split(Regex("[^a-z0-9]+"))
                .filter { it.length >= 3 }
                .forEach { part ->
                    if (part in tokens) score += 4
                    if (tags.any { it.lowercase(Locale.US).contains(part) }) score += 3
                }

            // Semantic everyday keyword group matching
            KEYWORD_GROUPS.forEach { (groupKey, keywords) ->
                val notebookMatchesGroup = nbNameLower.contains(groupKey) ||
                    (groupKey == "work" && (nbNameLower.contains("job") || nbNameLower.contains("office") || nbNameLower.contains("client"))) ||
                    (groupKey == "personal" && (nbNameLower.contains("life") || nbNameLower.contains("home") || nbNameLower.contains("family"))) ||
                    (groupKey == "ideas" && (nbNameLower.contains("brain") || nbNameLower.contains("creative") || nbNameLower.contains("notes"))) ||
                    (groupKey == "health" && (nbNameLower.contains("fit") || nbNameLower.contains("wellness"))) ||
                    (groupKey == "finance" && (nbNameLower.contains("money") || nbNameLower.contains("budget")))

                if (notebookMatchesGroup) {
                    keywords.forEach { kw ->
                        if (kw.contains(' ')) {
                            if (combined.contains(kw)) score += 2
                        } else if (kw in tokens) {
                            score += 2
                        }
                    }
                }
            }

            if (score > bestScore) {
                bestScore = score
                bestNotebook = notebook
            }
        }

        // Require a meaningful confidence threshold so we don't guess randomly
        return bestNotebook?.takeIf { bestScore >= 2 }
    }
}
