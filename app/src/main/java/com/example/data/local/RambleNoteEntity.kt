package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import org.json.JSONArray
import org.json.JSONObject

enum class OutputMode(val key: String, val label: String) {
    BULLETS("bullets", "Bullets"),
    TASKS("tasks", "Tasks"),
    EMAIL("email", "Email"),
    POST("post", "Post"),
    PROSE("prose", "Prose");

    companion object {
        fun fromKey(key: String): OutputMode =
            entries.firstOrNull { it.key == key } ?: BULLETS
    }
}

enum class PolishStatus(val key: String) {
    PROCESSING("processing"),
    POLISHED_CLOUD("polished_cloud"),
    POLISHED_BYOK("polished_byok"),
    RAW_LOCAL("raw_local"),
    QUOTA_EXCEEDED_LOCAL("quota_exceeded_local"),
    QUEUED_RETRY("queued_retry");

    companion object {
        fun fromKey(key: String): PolishStatus =
            entries.firstOrNull { it.key == key } ?: RAW_LOCAL
    }
}

data class CalendarActionPayload(
    val title: String,
    val dateHint: String,
    val timeHint: String,
    val durationMinutes: Int,
    val notes: String
)

data class EmailActionPayload(
    val recipient: String,
    val subject: String,
    val body: String
)

enum class TaskPriority(val key: String, val label: String, val sortRank: Int) {
    HIGH("high", "High", 0),
    MEDIUM("medium", "Normal", 1),
    LOW("low", "Low", 2);

    companion object {
        fun fromKey(key: String?): TaskPriority =
            entries.firstOrNull { it.key.equals(key?.trim(), ignoreCase = true) } ?: MEDIUM
    }
}

data class TaskMeta(
    val priority: TaskPriority = TaskPriority.MEDIUM,
    val dueHint: String = ""
)

@Entity(tableName = "ramble_notes")
data class RambleNoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val title: String,
    val modeKey: String = OutputMode.BULLETS.key,
    val statusKey: String = PolishStatus.RAW_LOCAL.key,
    val statusDetail: String = "",
    val audioFilePath: String? = null,
    val durationMs: Long = 0L,
    val audioSizeBytes: Long = 0L,
    val rawTranscript: String = "",
    val formattedBody: String = "",
    val bulletsJson: String = "[]",
    val tasksJson: String = "[]",
    val checkedTasksJson: String = "[]",
    val calendarJson: String? = null,
    val emailJson: String? = null,
    val socialPost: String? = null,
    val modelUsed: String? = null,
    val tagsJson: String = "[]",
    val isPinned: Boolean = false,
    val isArchived: Boolean = false,
    val photoFilePath: String? = null,
    val taskMetaJson: String = "{}",
    val bookmarksJson: String = "[]",
    val deletedAt: Long? = null,
    val notebookId: String? = null
) {
    val mode: OutputMode get() = OutputMode.fromKey(modeKey)
    val isCustomMode: Boolean get() = modeKey.startsWith(CUSTOM_MODE_PREFIX)
    val customModeId: String?
        get() = if (isCustomMode) modeKey.removePrefix(CUSTOM_MODE_PREFIX).substringBefore("|") else null
    val modeDisplayLabel: String
        get() = if (isCustomMode) {
            modeKey.removePrefix(CUSTOM_MODE_PREFIX).substringAfter("|", "Custom")
        } else {
            mode.label
        }
    val status: PolishStatus get() = PolishStatus.fromKey(statusKey)
    val isTrashed: Boolean get() = deletedAt != null

    fun parseBullets(): List<String> = parseStringList(bulletsJson)
    fun parseTasks(): List<String> = parseStringList(tasksJson)
    fun parseTags(): List<String> = parseStringList(tagsJson)

    fun parseBookmarksMs(): List<Long> {
        if (bookmarksJson.isBlank() || bookmarksJson == "[]") return emptyList()
        return try {
            val arr = JSONArray(bookmarksJson)
            buildList {
                for (i in 0 until arr.length()) {
                    val value = arr.optLong(i, -1L)
                    if (value >= 0L) add(value)
                }
            }.distinct().sorted()
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun parseTaskMetaMap(): Map<Int, TaskMeta> {
        if (taskMetaJson.isBlank() || taskMetaJson == "{}") return emptyMap()
        return try {
            val root = JSONObject(taskMetaJson)
            buildMap {
                val keys = root.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val idx = key.toIntOrNull() ?: continue
                    val obj = root.optJSONObject(key) ?: continue
                    val priority = TaskPriority.fromKey(obj.optString("priority", "medium"))
                    val dueHint = obj.optString("dueHint", "").trim()
                    put(idx, TaskMeta(priority = priority, dueHint = dueHint))
                }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    fun parseCheckedIndices(): Set<Int> {
        return try {
            val arr = JSONArray(checkedTasksJson)
            buildSet {
                for (i in 0 until arr.length()) {
                    val idx = arr.optInt(i, -1)
                    if (idx >= 0) add(idx)
                }
            }
        } catch (_: Exception) {
            emptySet()
        }
    }

    fun parseCalendarAction(): CalendarActionPayload? {
        val raw = calendarJson ?: return null
        return try {
            val obj = JSONObject(raw)
            val title = obj.optString("title", "").trim()
            if (title.isBlank()) return null
            CalendarActionPayload(
                title = title,
                dateHint = obj.optString("dateHint", ""),
                timeHint = obj.optString("timeHint", ""),
                durationMinutes = obj.optInt("durationMinutes", 30).coerceIn(10, 480),
                notes = obj.optString("notes", "")
            )
        } catch (_: Exception) {
            null
        }
    }

    fun parseEmailAction(): EmailActionPayload? {
        val raw = emailJson ?: return null
        return try {
            val obj = JSONObject(raw)
            val subject = obj.optString("subject", "").trim()
            val body = obj.optString("body", "").trim()
            if (subject.isBlank() && body.isBlank()) return null
            EmailActionPayload(
                recipient = obj.optString("recipient", "").trim(),
                subject = subject,
                body = body
            )
        } catch (_: Exception) {
            null
        }
    }

    companion object {
        const val CUSTOM_MODE_PREFIX = "custom:"

        fun encodeCustomModeKey(id: String, name: String): String =
            "$CUSTOM_MODE_PREFIX$id|${name.trim()}"

        fun encodeStringList(items: List<String>): String {
            val arr = JSONArray()
            items.map { it.trim() }
                .filter { it.isNotBlank() }
                .distinctBy { it.lowercase() }
                .forEach { arr.put(it) }
            return arr.toString()
        }

        fun encodeIndexedStringList(items: List<String>): String {
            val arr = JSONArray()
            items.map { it.trim() }
                .filter { it.isNotBlank() }
                .forEach { arr.put(it) }
            return arr.toString()
        }

        fun encodeIntSet(indices: Set<Int>): String {
            val arr = JSONArray()
            indices.sorted().forEach { arr.put(it) }
            return arr.toString()
        }

        fun encodeLongList(items: List<Long>): String {
            val arr = JSONArray()
            items.filter { it >= 0L }.distinct().sorted().forEach { arr.put(it) }
            return arr.toString()
        }

        fun encodeTaskMetaMap(metaMap: Map<Int, TaskMeta>): String {
            val root = JSONObject()
            metaMap.toSortedMap().forEach { (idx, meta) ->
                if (meta.priority != TaskPriority.MEDIUM || meta.dueHint.isNotBlank()) {
                    root.put(
                        idx.toString(),
                        JSONObject()
                            .put("priority", meta.priority.key)
                            .put("dueHint", meta.dueHint.trim())
                    )
                }
            }
            return root.toString()
        }

        fun encodeCalendarAction(payload: CalendarActionPayload?): String? {
            if (payload == null || payload.title.isBlank()) return null
            return JSONObject().apply {
                put("title", payload.title)
                put("dateHint", payload.dateHint)
                put("timeHint", payload.timeHint)
                put("durationMinutes", payload.durationMinutes)
                put("notes", payload.notes)
            }.toString()
        }

        fun encodeEmailAction(payload: EmailActionPayload?): String? {
            if (payload == null || (payload.subject.isBlank() && payload.body.isBlank())) return null
            return JSONObject().apply {
                put("recipient", payload.recipient)
                put("subject", payload.subject)
                put("body", payload.body)
            }.toString()
        }

        private fun parseStringList(json: String): List<String> {
            return try {
                val arr = JSONArray(json)
                buildList {
                    for (i in 0 until arr.length()) {
                        val s = arr.optString(i, "").trim()
                        if (s.isNotEmpty()) add(s)
                    }
                }
            } catch (_: Exception) {
                emptyList()
            }
        }
    }
}
