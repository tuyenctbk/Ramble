package com.example.actions

import android.app.StatusBarManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.provider.CalendarContract
import android.util.Patterns
import com.example.R
import com.example.data.local.CalendarActionPayload
import com.example.data.local.EmailActionPayload
import com.example.data.local.RambleNoteEntity
import com.example.tile.RambleQuickSettingsTileService
import java.util.Calendar
import java.util.Locale

object AndroidActionLauncher {

    private val ISO_DATE_REGEX = Regex("""\b(\d{4})-(\d{2})-(\d{2})\b""")

    fun copyToClipboard(context: Context, label: String, text: String) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    fun buildMarkdownExport(note: RambleNoteEntity): String = buildString {
        appendLine("# ${note.title}")
        val tags = note.parseTags()
        if (tags.isNotEmpty()) {
            appendLine(tags.joinToString(" ") { "#${it.replace(" ", "")}" })
        }
        appendLine()
        appendLine(note.formattedBody)
        val tasks = note.parseTasks()
        val checked = note.parseCheckedIndices()
        if (tasks.isNotEmpty()) {
            appendLine()
            appendLine("## Action Items")
            tasks.forEachIndexed { idx, task ->
                val mark = if (idx in checked) "x" else " "
                appendLine("- [$mark] $task")
            }
        }
        if (note.rawTranscript.isNotBlank()) {
            appendLine()
            appendLine("> Transcript: ${note.rawTranscript}")
        }
    }.trim()

    fun shareOpenTasksMarkdown(context: Context, groupedTasks: List<Pair<String, String>>): Boolean {
        val markdown = buildString {
            appendLine("# Ramble Action Inbox")
            appendLine()
            groupedTasks.forEach { (taskText, noteTitle) ->
                appendLine("- [ ] $taskText _($noteTitle)_")
            }
        }.trim()
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Ramble Action Inbox")
            putExtra(Intent.EXTRA_TEXT, markdown)
        }
        return startChooserSafely(context, intent, "Share Open Tasks")
    }

    fun buildFullVaultMarkdown(notes: List<RambleNoteEntity>): String = buildString {
        appendLine("# Ramble Voice Notes Vault")
        appendLine("Exported ${notes.size} notes")
        appendLine()
        notes.forEach { note ->
            appendLine("---")
            appendLine()
            appendLine(buildMarkdownExport(note))
            appendLine()
        }
    }.trim()

    fun writeVaultToUri(context: Context, uri: Uri, notes: List<RambleNoteEntity>): Boolean {
        return runCatching {
            val content = buildFullVaultMarkdown(notes)
            context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
                out.flush()
            } != null
        }.getOrDefault(false)
    }

    fun requestAddQuickSettingsTile(context: Context, onResult: (String) -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val statusBarManager = context.getSystemService(StatusBarManager::class.java)
            if (statusBarManager != null) {
                val component = ComponentName(context, RambleQuickSettingsTileService::class.java)
                val icon = Icon.createWithResource(context, R.drawable.ic_widget_mic)
                val requested = runCatching {
                    statusBarManager.requestAddTileService(
                        component,
                        context.getString(R.string.qs_tile_label),
                        icon,
                        context.mainExecutor
                    ) { resultCode ->
                        val message = when (resultCode) {
                            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ->
                                "Quick Ramble tile added to your Quick Settings shade!"
                            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED ->
                                "Quick Ramble tile is already in your Quick Settings shade."
                            else ->
                                "Swipe down twice from the top of your screen and tap Edit to pin Quick Ramble."
                        }
                        onResult(message)
                    }
                    true
                }.getOrDefault(false)
                if (requested) return
            }
        }
        onResult("Swipe down twice from the top bar, tap Edit, and drag \"Quick Ramble\" into your Quick Settings tiles.")
    }

    fun buildExternalAiPrompt(note: RambleNoteEntity): String {
        val source = note.rawTranscript.ifBlank { note.formattedBody }
        return """
            Clean up this messy voice ramble into ${note.modeDisplayLabel.lowercase(Locale.US)}, clear bullet points, concrete action items, and any calendar event or email draft mentioned:

            "$source"
        """.trimIndent()
    }

    fun shareMarkdown(context: Context, note: RambleNoteEntity): Boolean {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, note.title)
            putExtra(Intent.EXTRA_TEXT, buildMarkdownExport(note))
        }
        return startChooserSafely(context, intent, "Share Markdown")
    }

    fun shareExternalAiEscapeHatch(context: Context, note: RambleNoteEntity): Boolean {
        val prompt = buildExternalAiPrompt(note)
        copyToClipboard(context, "Ramble AI Prompt", prompt)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, prompt)
        }
        return startChooserSafely(context, intent, "Send Prompt to Gemini, ChatGPT, or Notes")
    }

    fun shareReferralInvite(context: Context): Boolean {
        val pkg = context.packageName
        val shareText = "I'm using Ramble to turn voice notes into clean bullets, tasks, and email drafts in one tap: https://play.google.com/store/apps/details?id=$pkg"
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, shareText)
        }
        return startChooserSafely(context, intent, context.getString(R.string.suggest_share_cta))
    }

    fun launchPlayStoreListing(context: Context): Boolean {
        val pkg = context.packageName
        val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val openedMarket = runCatching {
            context.startActivity(marketIntent)
            true
        }.getOrDefault(false)
        if (openedMarket) return true

        val webIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://play.google.com/store/apps/details?id=$pkg")
        ).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(webIntent)
            true
        }.getOrDefault(false)
    }

    fun launchCalendarInsert(context: Context, payload: CalendarActionPayload): Boolean {
        val startMillis = resolveStartTimeMillis(payload.dateHint, payload.timeHint)
        val endMillis = startMillis + payload.durationMinutes.coerceIn(15, 240) * 60_000L

        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, payload.title)
            putExtra(CalendarContract.Events.DESCRIPTION, payload.notes)
            putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMillis)
            putExtra(CalendarContract.EXTRA_EVENT_END_TIME, endMillis)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun launchEmailDraft(context: Context, payload: EmailActionPayload): Boolean {
        val recipient = payload.recipient.trim()
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:")
            if (recipient.isNotBlank() && Patterns.EMAIL_ADDRESS.matcher(recipient).matches()) {
                putExtra(Intent.EXTRA_EMAIL, arrayOf(recipient))
            }
            putExtra(Intent.EXTRA_SUBJECT, payload.subject)
            putExtra(Intent.EXTRA_TEXT, payload.body)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    internal fun resolveStartTimeMillis(
        dateHint: String,
        timeHint: String,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }
        val lowerDate = dateHint.lowercase(Locale.US).trim()
        val lowerTime = timeHint.lowercase(Locale.US).trim()
        val isoMatch = ISO_DATE_REGEX.find(lowerDate)
        var explicitDate = false
        var explicitToday = false

        when {
            isoMatch != null -> {
                val year = isoMatch.groupValues[1].toIntOrNull()
                val month = isoMatch.groupValues[2].toIntOrNull()
                val day = isoMatch.groupValues[3].toIntOrNull()
                if (year != null && month != null && day != null) {
                    cal.set(Calendar.YEAR, year)
                    cal.set(Calendar.MONTH, (month - 1).coerceIn(0, 11))
                    cal.set(Calendar.DAY_OF_MONTH, day.coerceIn(1, 31))
                    explicitDate = true
                }
            }
            "tomorrow" in lowerDate -> {
                cal.add(Calendar.DAY_OF_YEAR, 1)
                explicitDate = true
            }
            "next week" in lowerDate -> {
                cal.add(Calendar.DAY_OF_YEAR, 7)
                explicitDate = true
            }
            "today" in lowerDate || "tonight" in lowerDate -> {
                explicitToday = true
            }
            "monday" in lowerDate -> { advanceToDayOfWeek(cal, Calendar.MONDAY); explicitDate = true }
            "tuesday" in lowerDate -> { advanceToDayOfWeek(cal, Calendar.TUESDAY); explicitDate = true }
            "wednesday" in lowerDate -> { advanceToDayOfWeek(cal, Calendar.WEDNESDAY); explicitDate = true }
            "thursday" in lowerDate -> { advanceToDayOfWeek(cal, Calendar.THURSDAY); explicitDate = true }
            "friday" in lowerDate -> { advanceToDayOfWeek(cal, Calendar.FRIDAY); explicitDate = true }
            "saturday" in lowerDate -> { advanceToDayOfWeek(cal, Calendar.SATURDAY); explicitDate = true }
            "sunday" in lowerDate -> { advanceToDayOfWeek(cal, Calendar.SUNDAY); explicitDate = true }
            else -> {
                cal.add(Calendar.HOUR_OF_DAY, 1)
                cal.set(Calendar.MINUTE, 0)
            }
        }

        val timeRegex = Regex("""(?i)(\d{1,2})(?::(\d{2}))?\s*(am|pm)?""")
        val match = timeRegex.find(lowerTime)
        when {
            "midnight" in lowerTime -> {
                cal.add(Calendar.DAY_OF_YEAR, 1)
                cal.set(Calendar.HOUR_OF_DAY, 0)
                cal.set(Calendar.MINUTE, 0)
            }
            "noon" in lowerTime -> {
                cal.set(Calendar.HOUR_OF_DAY, 12)
                cal.set(Calendar.MINUTE, 0)
            }
            match != null -> {
                var hour = match.groupValues[1].toIntOrNull() ?: 9
                val minute = match.groupValues[2].toIntOrNull() ?: 0
                val amPm = match.groupValues[3].lowercase(Locale.US)
                if (amPm == "pm" && hour in 1..11) hour += 12
                if (amPm == "am" && hour == 12) hour = 0
                cal.set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
                cal.set(Calendar.MINUTE, minute.coerceIn(0, 59))
            }
            explicitDate -> {
                cal.set(Calendar.HOUR_OF_DAY, 9)
                cal.set(Calendar.MINUTE, 0)
            }
            explicitToday -> {
                if ("tonight" in lowerDate) {
                    cal.set(Calendar.HOUR_OF_DAY, 19)
                    cal.set(Calendar.MINUTE, 0)
                } else {
                    cal.add(Calendar.HOUR_OF_DAY, 1)
                    cal.set(Calendar.MINUTE, 0)
                }
            }
        }
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    private fun startChooserSafely(context: Context, intent: Intent, title: String): Boolean {
        val chooser = Intent.createChooser(intent, title).apply {
            if (context !is android.app.Activity) {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
        return runCatching {
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    private fun advanceToDayOfWeek(cal: Calendar, targetDay: Int) {
        var safety = 0
        do {
            cal.add(Calendar.DAY_OF_YEAR, 1)
            safety++
        } while (cal.get(Calendar.DAY_OF_WEEK) != targetDay && safety < 8)
    }
}
