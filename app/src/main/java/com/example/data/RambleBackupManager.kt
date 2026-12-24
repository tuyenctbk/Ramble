package com.example.data

import android.content.Context
import android.net.Uri
import com.example.data.local.AppThemeMode
import com.example.data.local.CustomOutputMode
import com.example.data.local.NotebookColor
import com.example.data.local.OutputMode
import com.example.data.local.PolishStatus
import com.example.data.local.QuotaState
import com.example.data.local.RambleNoteEntity
import com.example.data.local.RambleNotebook
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class ParsedRambleBackup(
    val schemaVersion: Int,
    val exportedAt: Long,
    val notes: List<RambleNoteEntity>,
    val customModes: List<CustomOutputMode>,
    val notebooks: List<RambleNotebook>,
    val outputLanguage: String?,
    val customGlossary: String?,
    val themeMode: AppThemeMode?,
    val audioRetentionDays: Int?,
    val dailyReminderEnabled: Boolean?,
    val dailyReminderHour: Int?,
    val dailyReminderMinute: Int?
)

data class BackupRestoreSummary(
    val notesImported: Int,
    val notesSkipped: Int,
    val customModesAdded: Int
)

/**
 * Full portable JSON backup export & one-tap restore using Android Storage Access Framework
 * (zero storage permissions required).
 */
object RambleBackupManager {

    private const val SCHEMA_VERSION = 1

    fun serializeBackup(
        notes: List<RambleNoteEntity>,
        quotaState: QuotaState
    ): String {
        val root = JSONObject().apply {
            put("app", "Ramble")
            put("schemaVersion", SCHEMA_VERSION)
            put("exportedAt", System.currentTimeMillis())

            put(
                "preferences",
                JSONObject().apply {
                    put("outputLanguage", quotaState.outputLanguage)
                    put("customGlossary", quotaState.customGlossary)
                    put("themeMode", quotaState.themeMode.key)
                    put("audioRetentionDays", quotaState.audioRetentionDays)
                    put("dailyReminderEnabled", quotaState.dailyReminderEnabled)
                    put("dailyReminderHour", quotaState.dailyReminderHour)
                    put("dailyReminderMinute", quotaState.dailyReminderMinute)
                }
            )

            val modesArr = JSONArray()
            quotaState.customModes.forEach { mode ->
                modesArr.put(
                    JSONObject()
                        .put("id", mode.id)
                        .put("name", mode.name)
                        .put("instruction", mode.instruction)
                )
            }
            put("customModes", modesArr)

            val notebooksArr = JSONArray()
            quotaState.notebooks.forEach { nb ->
                notebooksArr.put(
                    JSONObject()
                        .put("id", nb.id)
                        .put("name", nb.name)
                        .put("defaultModeKey", nb.defaultModeKey)
                        .put("defaultCustomModeId", nb.defaultCustomModeId ?: "")
                        .put("colorKey", nb.colorKey)
                )
            }
            put("notebooks", notebooksArr)

            val notesArr = JSONArray()
            notes.forEach { n ->
                notesArr.put(
                    JSONObject().apply {
                        put("createdAt", n.createdAt)
                        put("updatedAt", n.updatedAt)
                        put("title", n.title)
                        put("modeKey", n.modeKey)
                        put("statusKey", n.statusKey)
                        put("statusDetail", n.statusDetail)
                        put("durationMs", n.durationMs)
                        put("rawTranscript", n.rawTranscript)
                        put("formattedBody", n.formattedBody)
                        put("bulletsJson", n.bulletsJson)
                        put("tasksJson", n.tasksJson)
                        put("checkedTasksJson", n.checkedTasksJson)
                        put("taskMetaJson", n.taskMetaJson)
                        if (n.calendarJson != null) put("calendarJson", n.calendarJson)
                        if (n.emailJson != null) put("emailJson", n.emailJson)
                        if (n.socialPost != null) put("socialPost", n.socialPost)
                        if (n.modelUsed != null) put("modelUsed", n.modelUsed)
                        put("tagsJson", n.tagsJson)
                        put("bookmarksJson", n.bookmarksJson)
                        put("isPinned", n.isPinned)
                        put("isArchived", n.isArchived)
                        if (n.notebookId != null) put("notebookId", n.notebookId)
                    }
                )
            }
            put("notes", notesArr)
        }
        return root.toString(2)
    }

    fun writeBackupToUri(
        context: Context,
        uri: Uri,
        notes: List<RambleNoteEntity>,
        quotaState: QuotaState
    ): Boolean {
        return runCatching {
            val payload = serializeBackup(notes, quotaState)
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(payload.toByteArray(Charsets.UTF_8))
                out.flush()
            } != null
        }.getOrDefault(false)
    }

    fun readBackupFromUri(context: Context, uri: Uri): Result<ParsedRambleBackup> {
        return runCatching {
            val rawJson = context.contentResolver.openInputStream(uri)?.use { input ->
                val bytes = input.readBytes()
                if (bytes.size > 15 * 1024 * 1024) {
                    throw IllegalArgumentException("Backup file exceeds 15 MB limit.")
                }
                bytes.toString(Charsets.UTF_8)
            } ?: throw IllegalStateException("Could not open backup file.")

            parseBackup(rawJson)
        }
    }

    fun parseBackup(rawJson: String): ParsedRambleBackup {
        val root = JSONObject(rawJson)
        val schemaVersion = root.optInt("schemaVersion", 0)
        if (schemaVersion <= 0 || !root.has("notes")) {
            throw IllegalArgumentException("This file is not a valid Ramble JSON backup.")
        }

        val prefsObj = root.optJSONObject("preferences")
        val customModes = buildList {
            val arr = root.optJSONArray("customModes")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("name", "").trim()
                    val instruction = obj.optString("instruction", "").trim()
                    val id = obj.optString("id", "").trim().ifBlank { UUID.randomUUID().toString().take(8) }
                    if (name.isNotBlank() && instruction.isNotBlank()) {
                        add(CustomOutputMode(id = id, name = name, instruction = instruction))
                    }
                }
            }
        }

        val notebooks = buildList {
            val arr = root.optJSONArray("notebooks")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val name = obj.optString("name", "").trim()
                    val id = obj.optString("id", "").trim().ifBlank { UUID.randomUUID().toString().take(8) }
                    val defaultModeKey = obj.optString("defaultModeKey", OutputMode.BULLETS.key).trim()
                    val customId = obj.optString("defaultCustomModeId", "").trim().takeIf { it.isNotBlank() }
                    val colorKey = obj.optString("colorKey", NotebookColor.TERRACOTTA.key).trim()
                    if (name.isNotBlank()) {
                        add(RambleNotebook(id, name, defaultModeKey, customId, colorKey))
                    }
                }
            }
        }

        val notesArr = root.optJSONArray("notes") ?: JSONArray()
        val notes = buildList {
            for (i in 0 until notesArr.length()) {
                val obj = notesArr.optJSONObject(i) ?: continue
                val title = obj.optString("title", "").trim().ifBlank { "Restored Voice Note" }
                val createdAt = obj.optLong("createdAt", System.currentTimeMillis())
                val updatedAt = obj.optLong("updatedAt", createdAt)
                val statusKey = obj.optString("statusKey", PolishStatus.RAW_LOCAL.key)
                    .takeIf { it != PolishStatus.PROCESSING.key }
                    ?: PolishStatus.RAW_LOCAL.key

                add(
                    RambleNoteEntity(
                        id = 0L,
                        createdAt = createdAt,
                        updatedAt = updatedAt,
                        title = title,
                        modeKey = obj.optString("modeKey", OutputMode.BULLETS.key),
                        statusKey = statusKey,
                        statusDetail = obj.optString("statusDetail", ""),
                        audioFilePath = null,
                        durationMs = obj.optLong("durationMs", 0L),
                        audioSizeBytes = 0L,
                        rawTranscript = obj.optString("rawTranscript", ""),
                        formattedBody = obj.optString("formattedBody", ""),
                        bulletsJson = obj.optString("bulletsJson", "[]"),
                        tasksJson = obj.optString("tasksJson", "[]"),
                        checkedTasksJson = obj.optString("checkedTasksJson", "[]"),
                        taskMetaJson = obj.optString("taskMetaJson", "{}"),
                        calendarJson = obj.optString("calendarJson", "").takeIf { it.isNotBlank() },
                        emailJson = obj.optString("emailJson", "").takeIf { it.isNotBlank() },
                        socialPost = obj.optString("socialPost", "").takeIf { it.isNotBlank() },
                        modelUsed = obj.optString("modelUsed", "").takeIf { it.isNotBlank() } ?: "Restored Backup",
                        tagsJson = obj.optString("tagsJson", "[]"),
                        bookmarksJson = obj.optString("bookmarksJson", "[]"),
                        isPinned = obj.optBoolean("isPinned", false),
                        isArchived = obj.optBoolean("isArchived", false),
                        photoFilePath = null,
                        notebookId = obj.optString("notebookId", "").takeIf { it.isNotBlank() }
                    )
                )
            }
        }

        return ParsedRambleBackup(
            schemaVersion = schemaVersion,
            exportedAt = root.optLong("exportedAt", 0L),
            notes = notes,
            customModes = customModes,
            notebooks = notebooks,
            outputLanguage = prefsObj?.optString("outputLanguage", "")?.takeIf { it.isNotBlank() },
            customGlossary = prefsObj?.optString("customGlossary", ""),
            themeMode = prefsObj?.optString("themeMode", "")?.takeIf { it.isNotBlank() }?.let { AppThemeMode.fromKey(it) },
            audioRetentionDays = if (prefsObj?.has("audioRetentionDays") == true) prefsObj.optInt("audioRetentionDays", 0) else null,
            dailyReminderEnabled = if (prefsObj?.has("dailyReminderEnabled") == true) prefsObj.optBoolean("dailyReminderEnabled", false) else null,
            dailyReminderHour = if (prefsObj?.has("dailyReminderHour") == true) prefsObj.optInt("dailyReminderHour", 20) else null,
            dailyReminderMinute = if (prefsObj?.has("dailyReminderMinute") == true) prefsObj.optInt("dailyReminderMinute", 0) else null
        )
    }
}
