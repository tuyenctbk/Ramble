package com.example.engagement

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class AppEventType(val key: String) {
    APP_SESSION_START("app_session_start"),
    NOTE_SAVED("note_saved"),
    TASK_COMPLETED("task_completed"),
    NOTE_SHARED("note_shared"),
    NOTE_EXPORTED("note_exported"),
    INSIGHTS_OPENED("insights_opened"),
    WALK_MODE_USED("walk_mode_used"),
    PROMPT_SHOWN_UPDATE("prompt_shown_update"),
    PROMPT_SHOWN_RATE("prompt_shown_rate"),
    PROMPT_SHOWN_SHARE("prompt_shown_share"),
    PROMPT_ACCEPTED_UPDATE("prompt_accepted_update"),
    PROMPT_ACCEPTED_RATE("prompt_accepted_rate"),
    PROMPT_ACCEPTED_SHARE("prompt_accepted_share"),
    PROMPT_SNOOZED_UPDATE("prompt_snoozed_update"),
    PROMPT_SNOOZED_RATE("prompt_snoozed_rate"),
    PROMPT_SNOOZED_SHARE("prompt_snoozed_share"),
    PROMPT_OPTED_OUT_UPDATE("prompt_opted_out_update"),
    PROMPT_OPTED_OUT_RATE("prompt_opted_out_rate"),
    PROMPT_OPTED_OUT_SHARE("prompt_opted_out_share")
}

data class LoggedAppEvent(
    val type: String,
    val timestampMs: Long,
    val metadata: String = ""
)

data class EngagementSnapshot(
    val firstLaunchAtMs: Long = 0L,
    val sessionCount: Int = 0,
    val activeDaysCount: Int = 0,
    val notesCreatedCount: Int = 0,
    val tasksCompletedCount: Int = 0,
    val sharesCount: Int = 0,
    val exportsCount: Int = 0,
    val lastAnyPromptShownAtMs: Long = 0L,
    val rateShownCount: Int = 0,
    val rateLastShownAtMs: Long = 0L,
    val rateCompleted: Boolean = false,
    val rateOptedOut: Boolean = false,
    val shareShownCount: Int = 0,
    val shareLastShownAtMs: Long = 0L,
    val shareCompleted: Boolean = false,
    val shareOptedOut: Boolean = false,
    val latestKnownVersionCode: Int = 0,
    val latestKnownVersionName: String = "",
    val updateShownVersionCode: Int = 0,
    val updateShownCountForVersion: Int = 0,
    val updateLastShownAtMs: Long = 0L,
    val updateOptedOutVersionCode: Int = 0,
    val recentEventsCount: Int = 0
)

/**
 * Local-only, privacy-safe app event logger and engagement counter store.
 * Never transmits telemetry to third-party analytics or ad SDKs.
 */
class AppEventLogger(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()
    private var cachedRecentEventsCount: Int = runCatching { readEventArray().length() }.getOrDefault(0)

    private val _snapshot = MutableStateFlow(readSnapshot())
    val snapshot: StateFlow<EngagementSnapshot> = _snapshot.asStateFlow()

    val sessionStartedAtMs: Long = System.currentTimeMillis()
    @Volatile
    private var promptShownThisSession: Boolean = false

    fun hasShownPromptThisSession(): Boolean = promptShownThisSession

    fun markSessionStart(nowMs: Long = System.currentTimeMillis()) = synchronized(lock) {
        val firstLaunch = prefs.getLong(KEY_FIRST_LAUNCH_MS, 0L).let { if (it <= 0L) nowMs else it }
        val newSessionCount = prefs.getInt(KEY_SESSION_COUNT, 0) + 1
        val dayKey = formatDayKey(nowMs)
        val activeDays = prefs.getStringSet(KEY_ACTIVE_DAYS, emptySet())?.toMutableSet() ?: mutableSetOf()
        activeDays.add(dayKey)

        prefs.edit()
            .putLong(KEY_FIRST_LAUNCH_MS, firstLaunch)
            .putInt(KEY_SESSION_COUNT, newSessionCount)
            .putStringSet(KEY_ACTIVE_DAYS, activeDays)
            .apply()

        logEventLocked(AppEventType.APP_SESSION_START, "session=$newSessionCount", nowMs)
    }

    fun logEvent(
        type: AppEventType,
        metadata: String = "",
        nowMs: Long = System.currentTimeMillis()
    ) = synchronized(lock) {
        logEventLocked(type, metadata, nowMs)
    }

    private fun logEventLocked(
        type: AppEventType,
        metadata: String,
        nowMs: Long
    ) {
        val editor = prefs.edit()
        when (type) {
            AppEventType.NOTE_SAVED ->
                editor.putInt(KEY_NOTES_CREATED, prefs.getInt(KEY_NOTES_CREATED, 0) + 1)
            AppEventType.TASK_COMPLETED ->
                editor.putInt(KEY_TASKS_COMPLETED, prefs.getInt(KEY_TASKS_COMPLETED, 0) + 1)
            AppEventType.NOTE_SHARED ->
                editor.putInt(KEY_SHARES_COUNT, prefs.getInt(KEY_SHARES_COUNT, 0) + 1)
            AppEventType.NOTE_EXPORTED ->
                editor.putInt(KEY_EXPORTS_COUNT, prefs.getInt(KEY_EXPORTS_COUNT, 0) + 1)
            AppEventType.PROMPT_SHOWN_RATE -> {
                promptShownThisSession = true
                editor.putLong(KEY_LAST_ANY_PROMPT_MS, nowMs)
                editor.putInt(KEY_RATE_SHOWN_COUNT, prefs.getInt(KEY_RATE_SHOWN_COUNT, 0) + 1)
                editor.putLong(KEY_RATE_LAST_SHOWN_MS, nowMs)
            }
            AppEventType.PROMPT_ACCEPTED_RATE ->
                editor.putBoolean(KEY_RATE_COMPLETED, true)
            AppEventType.PROMPT_OPTED_OUT_RATE ->
                editor.putBoolean(KEY_RATE_OPTED_OUT, true)
            AppEventType.PROMPT_SHOWN_SHARE -> {
                promptShownThisSession = true
                editor.putLong(KEY_LAST_ANY_PROMPT_MS, nowMs)
                editor.putInt(KEY_SHARE_SHOWN_COUNT, prefs.getInt(KEY_SHARE_SHOWN_COUNT, 0) + 1)
                editor.putLong(KEY_SHARE_LAST_SHOWN_MS, nowMs)
            }
            AppEventType.PROMPT_ACCEPTED_SHARE ->
                editor.putBoolean(KEY_SHARE_COMPLETED, true)
            AppEventType.PROMPT_OPTED_OUT_SHARE ->
                editor.putBoolean(KEY_SHARE_OPTED_OUT, true)
            AppEventType.PROMPT_SHOWN_UPDATE -> {
                promptShownThisSession = true
                val targetVersion = prefs.getInt(KEY_LATEST_VERSION_CODE, 0)
                val prevVersion = prefs.getInt(KEY_UPDATE_SHOWN_VERSION, 0)
                val count = if (prevVersion == targetVersion) {
                    prefs.getInt(KEY_UPDATE_SHOWN_COUNT, 0) + 1
                } else {
                    1
                }
                editor.putLong(KEY_LAST_ANY_PROMPT_MS, nowMs)
                editor.putInt(KEY_UPDATE_SHOWN_VERSION, targetVersion)
                editor.putInt(KEY_UPDATE_SHOWN_COUNT, count)
                editor.putLong(KEY_UPDATE_LAST_SHOWN_MS, nowMs)
            }
            AppEventType.PROMPT_ACCEPTED_UPDATE -> {
                val targetVersion = prefs.getInt(KEY_LATEST_VERSION_CODE, 0)
                editor.putInt(KEY_UPDATE_OPTED_OUT_VERSION, targetVersion)
            }
            AppEventType.PROMPT_OPTED_OUT_UPDATE -> {
                val targetVersion = prefs.getInt(KEY_LATEST_VERSION_CODE, 0)
                editor.putInt(KEY_UPDATE_OPTED_OUT_VERSION, targetVersion)
            }
            else -> Unit
        }

        // Maintain bounded ring buffer of latest 100 local events for auditability
        val events = readEventArray()
        val entry = JSONObject().apply {
            put("type", type.key)
            put("ts", nowMs)
            if (metadata.isNotBlank()) put("meta", metadata.take(80))
        }
        events.put(entry)
        val trimmed = JSONArray()
        val start = (events.length() - MAX_EVENTS_BUFFER).coerceAtLeast(0)
        for (i in start until events.length()) {
            trimmed.put(events.get(i))
        }
        cachedRecentEventsCount = trimmed.length()
        editor.putString(KEY_EVENTS_LOG, trimmed.toString())
        editor.apply()

        _snapshot.value = readSnapshot()
    }

    /**
     * Records a newer available release version when fetched from Play/Remote Config.
     * No update prompt is ever triggered unless latestKnownVersionCode > BuildConfig.VERSION_CODE.
     */
    fun registerAvailableUpdate(versionCode: Int, versionName: String) = synchronized(lock) {
        if (versionCode <= 0) return@synchronized
        prefs.edit()
            .putInt(KEY_LATEST_VERSION_CODE, versionCode)
            .putString(KEY_LATEST_VERSION_NAME, versionName)
            .apply()
        _snapshot.value = readSnapshot()
    }

    fun readRecentEvents(): List<LoggedAppEvent> = synchronized(lock) {
        val arr = readEventArray()
        buildList {
            for (i in arr.length() - 1 downTo 0) {
                val obj = arr.optJSONObject(i) ?: continue
                add(
                    LoggedAppEvent(
                        type = obj.optString("type"),
                        timestampMs = obj.optLong("ts"),
                        metadata = obj.optString("meta")
                    )
                )
            }
        }
    }

    private fun readEventArray(): JSONArray {
        val raw = prefs.getString(KEY_EVENTS_LOG, null) ?: return JSONArray()
        return runCatching { JSONArray(raw) }.getOrElse { JSONArray() }
    }

    private fun readSnapshot(): EngagementSnapshot {
        val activeDays = prefs.getStringSet(KEY_ACTIVE_DAYS, emptySet()).orEmpty()
        return EngagementSnapshot(
            firstLaunchAtMs = prefs.getLong(KEY_FIRST_LAUNCH_MS, 0L),
            sessionCount = prefs.getInt(KEY_SESSION_COUNT, 0),
            activeDaysCount = activeDays.size,
            notesCreatedCount = prefs.getInt(KEY_NOTES_CREATED, 0),
            tasksCompletedCount = prefs.getInt(KEY_TASKS_COMPLETED, 0),
            sharesCount = prefs.getInt(KEY_SHARES_COUNT, 0),
            exportsCount = prefs.getInt(KEY_EXPORTS_COUNT, 0),
            lastAnyPromptShownAtMs = prefs.getLong(KEY_LAST_ANY_PROMPT_MS, 0L),
            rateShownCount = prefs.getInt(KEY_RATE_SHOWN_COUNT, 0),
            rateLastShownAtMs = prefs.getLong(KEY_RATE_LAST_SHOWN_MS, 0L),
            rateCompleted = prefs.getBoolean(KEY_RATE_COMPLETED, false),
            rateOptedOut = prefs.getBoolean(KEY_RATE_OPTED_OUT, false),
            shareShownCount = prefs.getInt(KEY_SHARE_SHOWN_COUNT, 0),
            shareLastShownAtMs = prefs.getLong(KEY_SHARE_LAST_SHOWN_MS, 0L),
            shareCompleted = prefs.getBoolean(KEY_SHARE_COMPLETED, false),
            shareOptedOut = prefs.getBoolean(KEY_SHARE_OPTED_OUT, false),
            latestKnownVersionCode = prefs.getInt(KEY_LATEST_VERSION_CODE, 0),
            latestKnownVersionName = prefs.getString(KEY_LATEST_VERSION_NAME, "").orEmpty(),
            updateShownVersionCode = prefs.getInt(KEY_UPDATE_SHOWN_VERSION, 0),
            updateShownCountForVersion = prefs.getInt(KEY_UPDATE_SHOWN_COUNT, 0),
            updateLastShownAtMs = prefs.getLong(KEY_UPDATE_LAST_SHOWN_MS, 0L),
            updateOptedOutVersionCode = prefs.getInt(KEY_UPDATE_OPTED_OUT_VERSION, 0),
            recentEventsCount = cachedRecentEventsCount
        )
    }

    private fun formatDayKey(timestampMs: Long): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(timestampMs))
    }

    companion object {
        private const val PREFS_NAME = "ramble_engagement_prefs"
        private const val MAX_EVENTS_BUFFER = 100

        private const val KEY_FIRST_LAUNCH_MS = "first_launch_ms"
        private const val KEY_SESSION_COUNT = "session_count"
        private const val KEY_ACTIVE_DAYS = "active_days"
        private const val KEY_NOTES_CREATED = "notes_created"
        private const val KEY_TASKS_COMPLETED = "tasks_completed"
        private const val KEY_SHARES_COUNT = "shares_count"
        private const val KEY_EXPORTS_COUNT = "exports_count"
        private const val KEY_LAST_ANY_PROMPT_MS = "last_any_prompt_ms"

        private const val KEY_RATE_SHOWN_COUNT = "rate_shown_count"
        private const val KEY_RATE_LAST_SHOWN_MS = "rate_last_shown_ms"
        private const val KEY_RATE_COMPLETED = "rate_completed"
        private const val KEY_RATE_OPTED_OUT = "rate_opted_out"

        private const val KEY_SHARE_SHOWN_COUNT = "share_shown_count"
        private const val KEY_SHARE_LAST_SHOWN_MS = "share_last_shown_ms"
        private const val KEY_SHARE_COMPLETED = "share_completed"
        private const val KEY_SHARE_OPTED_OUT = "share_opted_out"

        private const val KEY_LATEST_VERSION_CODE = "latest_version_code"
        private const val KEY_LATEST_VERSION_NAME = "latest_version_name"
        private const val KEY_UPDATE_SHOWN_VERSION = "update_shown_version"
        private const val KEY_UPDATE_SHOWN_COUNT = "update_shown_count"
        private const val KEY_UPDATE_LAST_SHOWN_MS = "update_last_shown_ms"
        private const val KEY_UPDATE_OPTED_OUT_VERSION = "update_opted_out_version"

        private const val KEY_EVENTS_LOG = "events_log_json"
    }
}
