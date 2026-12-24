package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.Locale
import java.util.UUID

private val Context.ramblePrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "ramble_quota_prefs"
)

data class BackupPreferencesRestoreResult(
    val addedModes: Int,
    val notebookIdRemap: Map<String, String> = emptyMap()
)

data class CustomOutputMode(
    val id: String = UUID.randomUUID().toString().take(8),
    val name: String,
    val instruction: String
) {
    val modeKey: String get() = RambleNoteEntity.encodeCustomModeKey(id, name)
}

enum class NotebookColor(val key: String, val label: String) {
    TERRACOTTA("terracotta", "Vermilion"),
    FOREST("forest", "Forest"),
    COBALT("cobalt", "Cobalt"),
    AMBER("amber", "Amber"),
    PLUM("plum", "Plum");

    companion object {
        fun fromKey(key: String?): NotebookColor =
            entries.firstOrNull { it.key == key } ?: TERRACOTTA
    }
}

data class RambleNotebook(
    val id: String = UUID.randomUUID().toString().take(8),
    val name: String,
    val defaultModeKey: String = OutputMode.BULLETS.key,
    val defaultCustomModeId: String? = null,
    val colorKey: String = NotebookColor.TERRACOTTA.key
) {
    val defaultMode: OutputMode get() = OutputMode.fromKey(defaultModeKey)
    val color: NotebookColor get() = NotebookColor.fromKey(colorKey)

    companion object {
        val DEFAULT_STARTERS: List<RambleNotebook> = listOf(
            RambleNotebook(
                id = "nb_work",
                name = "Work",
                defaultModeKey = OutputMode.TASKS.key,
                colorKey = NotebookColor.COBALT.key
            ),
            RambleNotebook(
                id = "nb_personal",
                name = "Personal",
                defaultModeKey = OutputMode.PROSE.key,
                colorKey = NotebookColor.FOREST.key
            ),
            RambleNotebook(
                id = "nb_ideas",
                name = "Ideas",
                defaultModeKey = OutputMode.BULLETS.key,
                colorKey = NotebookColor.TERRACOTTA.key
            )
        )
    }
}

enum class AppThemeMode(val key: String, val label: String) {
    SYSTEM("system", "System"),
    LIGHT("light", "Paper Light"),
    DARK("dark", "Obsidian Dark");

    companion object {
        fun fromKey(key: String?): AppThemeMode =
            entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

enum class TextSizeScale(val key: String, val label: String, val scale: Float) {
    SMALL("small", "Compact", 0.92f),
    STANDARD("standard", "Default", 1.0f),
    LARGE("large", "Large", 1.14f),
    EXTRA_LARGE("xl", "Extra Large", 1.28f);

    companion object {
        fun fromKey(key: String?): TextSizeScale =
            entries.firstOrNull { it.key == key } ?: STANDARD
    }
}

enum class AudioRetentionPolicy(val days: Int, val label: String) {
    KEEP_FOREVER(0, "Keep Forever"),
    DAYS_7(7, "After 7 Days"),
    DAYS_30(30, "After 30 Days");

    companion object {
        fun fromDays(days: Int): AudioRetentionPolicy =
            entries.firstOrNull { it.days == days } ?: KEEP_FOREVER
    }
}

data class ReminderTimePreset(
    val hour: Int,
    val minute: Int,
    val label: String
)

data class QuotaState(
    val isLoaded: Boolean = false,
    val monthlyFreeLimit: Int = DEFAULT_MONTHLY_FREE_LIMIT,
    val monthlyUsed: Int = 0,
    val bonusPackCredits: Int = 0,
    val referralClaimed: Boolean = false,
    val simulateFreeTierExceeded: Boolean = false,
    val byokEnabled: Boolean = false,
    val hasByokKey: Boolean = false,
    val selectedMode: OutputMode = OutputMode.BULLETS,
    val selectedCustomModeId: String? = null,
    val customModes: List<CustomOutputMode> = emptyList(),
    val notebooks: List<RambleNotebook> = RambleNotebook.DEFAULT_STARTERS,
    val activeNotebookId: String? = null,
    val outputLanguage: String = DEFAULT_OUTPUT_LANGUAGE,
    val customGlossary: String = "",
    val dailyReminderEnabled: Boolean = false,
    val dailyReminderHour: Int = 20,
    val dailyReminderMinute: Int = 0,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val biometricLockEnabled: Boolean = false,
    val audioRetentionDays: Int = 0,
    val speakerLabelsEnabled: Boolean = false,
    val hasSeenOnboarding: Boolean = true,
    val textSizeScale: TextSizeScale = TextSizeScale.STANDARD,
    val autoFilingEnabled: Boolean = true,
    val ecoLiteMode: Boolean = false,
    val graceClaimed: Boolean = false,
    val bonusGraceCredits: Int = 0,
    val fallbackCascadeCount: Int = 0,
    val taskReminders: Map<String, Long> = emptyMap(),
    val monthKey: String = currentMonthKey()
) {
    val activeNotebook: RambleNotebook?
        get() = activeNotebookId?.let { id -> notebooks.firstOrNull { it.id == id } }

    val audioRetentionPolicy: AudioRetentionPolicy
        get() = AudioRetentionPolicy.fromDays(audioRetentionDays)
    val activeCustomMode: CustomOutputMode?
        get() = selectedCustomModeId?.let { id -> customModes.firstOrNull { it.id == id } }

    val activeModeDisplayLabel: String
        get() = activeCustomMode?.name ?: selectedMode.label

    val hasCustomOutputLanguage: Boolean
        get() = outputLanguage.isNotBlank() && outputLanguage != DEFAULT_OUTPUT_LANGUAGE

    val glossaryTerms: List<String>
        get() = customGlossary
            .split(",", "\n", ";")
            .map { it.trim() }
            .filter { it.isNotBlank() }

    val dailyReminderTimeLabel: String
        get() = REMINDER_TIME_PRESETS.firstOrNull {
            it.hour == dailyReminderHour && it.minute == dailyReminderMinute
        }?.label ?: run {
            val h12 = when {
                dailyReminderHour == 0 -> 12
                dailyReminderHour > 12 -> dailyReminderHour - 12
                else -> dailyReminderHour
            }
            val amPm = if (dailyReminderHour < 12) "AM" else "PM"
            String.format(Locale.US, "%d:%02d %s", h12, dailyReminderMinute, amPm)
        }

    val effectiveFreeRemaining: Int
        get() = if (simulateFreeTierExceeded) 0 else (monthlyFreeLimit - monthlyUsed).coerceAtLeast(0)

    val totalRemainingCredits: Int
        get() = if (simulateFreeTierExceeded && !byokActive) {
            0
        } else {
            effectiveFreeRemaining + bonusGraceCredits + bonusPackCredits
        }

    val usagePercent: Int
        get() = if (simulateFreeTierExceeded) 100
        else ((monthlyUsed.toFloat() / monthlyFreeLimit.toFloat()) * 100f).toInt().coerceIn(0, 100)

    val isApproachingLimit: Boolean
        get() = !byokActive && !isOutOfCredits && effectiveFreeRemaining > 0 && usagePercent >= 80

    val canClaimGraceCredits: Boolean
        get() = !byokActive && !graceClaimed && (isOutOfCredits || isApproachingLimit)

    val resetCountdownLabel: String
        get() {
            val now = Calendar.getInstance()
            val nextMonth = Calendar.getInstance().apply {
                add(Calendar.MONTH, 1)
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val diffMs = (nextMonth.timeInMillis - now.timeInMillis).coerceAtLeast(60_000L)
            val totalHours = diffMs / (1000L * 60L * 60L)
            val days = totalHours / 24L
            val hours = totalHours % 24L
            return when {
                days >= 1L -> "Resets in ${days}d ${hours}h"
                hours >= 1L -> "Resets in ${hours}h"
                else -> "Resets soon"
            }
        }

    val canUseBuiltInCloudAi: Boolean
        get() = byokActive || totalRemainingCredits > 0

    val byokActive: Boolean
        get() = byokEnabled && hasByokKey

    val isOutOfCredits: Boolean
        get() = !byokActive && totalRemainingCredits <= 0

    companion object {
        const val DEFAULT_MONTHLY_FREE_LIMIT = 15
        const val DEFAULT_OUTPUT_LANGUAGE = "Auto (Match Speech)"

        val OUTPUT_LANGUAGE_OPTIONS = listOf(
            DEFAULT_OUTPUT_LANGUAGE,
            "English",
            "Vietnamese",
            "Spanish",
            "French",
            "German",
            "Japanese",
            "Korean",
            "Chinese",
            "Portuguese",
            "Hindi"
        )

        val REMINDER_TIME_PRESETS = listOf(
            ReminderTimePreset(8, 0, "8:00 AM"),
            ReminderTimePreset(12, 30, "12:30 PM"),
            ReminderTimePreset(18, 0, "6:00 PM"),
            ReminderTimePreset(20, 0, "8:00 PM"),
            ReminderTimePreset(21, 30, "9:30 PM")
        )

        fun currentMonthKey(): String {
            val cal = Calendar.getInstance()
            return "${cal.get(Calendar.YEAR)}-${cal.get(Calendar.MONTH) + 1}"
        }
    }
}

class QuotaPreferences(private val context: Context) {
    private object Keys {
        val MONTH_KEY = stringPreferencesKey("month_key")
        val MONTHLY_USED = intPreferencesKey("monthly_used")
        val BONUS_PACK_CREDITS = intPreferencesKey("bonus_pack_credits")
        val REFERRAL_CLAIMED = booleanPreferencesKey("referral_claimed")
        val SIMULATE_EXCEEDED = booleanPreferencesKey("simulate_exceeded")
        val BYOK_ENABLED = booleanPreferencesKey("byok_enabled")
        val BYOK_KEY_ENCRYPTED = stringPreferencesKey("byok_key_encrypted")
        val SELECTED_MODE = stringPreferencesKey("selected_mode")
        val SELECTED_CUSTOM_MODE_ID = stringPreferencesKey("selected_custom_mode_id")
        val CUSTOM_MODES_JSON = stringPreferencesKey("custom_modes_json")
        val OUTPUT_LANGUAGE = stringPreferencesKey("output_language")
        val CUSTOM_GLOSSARY = stringPreferencesKey("custom_glossary")
        val DAILY_REMINDER_ENABLED = booleanPreferencesKey("daily_reminder_enabled")
        val DAILY_REMINDER_HOUR = intPreferencesKey("daily_reminder_hour")
        val DAILY_REMINDER_MINUTE = intPreferencesKey("daily_reminder_minute")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val BIOMETRIC_LOCK_ENABLED = booleanPreferencesKey("biometric_lock_enabled")
        val AUDIO_RETENTION_DAYS = intPreferencesKey("audio_retention_days")
        val SPEAKER_LABELS_ENABLED = booleanPreferencesKey("speaker_labels_enabled")
        val NOTEBOOKS_JSON = stringPreferencesKey("notebooks_json")
        val ACTIVE_NOTEBOOK_ID = stringPreferencesKey("active_notebook_id")
        val HAS_SEEN_ONBOARDING = booleanPreferencesKey("has_seen_onboarding")
        val TEXT_SIZE_SCALE = stringPreferencesKey("text_size_scale")
        val AUTO_FILING_ENABLED = booleanPreferencesKey("auto_filing_enabled")
        val ECO_LITE_MODE = booleanPreferencesKey("eco_lite_mode")
        val GRACE_CLAIMED = booleanPreferencesKey("grace_claimed")
        val BONUS_GRACE_CREDITS = intPreferencesKey("bonus_grace_credits")
        val FALLBACK_CASCADE_COUNT = intPreferencesKey("fallback_cascade_count")
        val TASK_REMINDERS_JSON = stringPreferencesKey("task_reminders_json")
    }

    val quotaState: Flow<QuotaState> = context.ramblePrefsDataStore.data.map { prefs ->
        val nowMonth = QuotaState.currentMonthKey()
        val storedMonth = prefs[Keys.MONTH_KEY] ?: nowMonth
        val isNewMonth = storedMonth != nowMonth
        val used = if (isNewMonth) 0 else (prefs[Keys.MONTHLY_USED] ?: 0)
        val graceClaimed = if (isNewMonth) false else (prefs[Keys.GRACE_CLAIMED] ?: false)
        val bonusGrace = if (isNewMonth) 0 else (prefs[Keys.BONUS_GRACE_CREDITS] ?: 0)
        val encryptedKey = prefs[Keys.BYOK_KEY_ENCRYPTED].orEmpty()
        val customModes = decodeCustomModes(prefs[Keys.CUSTOM_MODES_JSON].orEmpty())
        val selectedCustomId = prefs[Keys.SELECTED_CUSTOM_MODE_ID]?.takeIf { id ->
            customModes.any { it.id == id }
        }
        val notebooksRaw = prefs[Keys.NOTEBOOKS_JSON]
        val notebooks = if (notebooksRaw == null) {
            RambleNotebook.DEFAULT_STARTERS
        } else {
            decodeNotebooks(notebooksRaw)
        }
        val activeNotebookId = prefs[Keys.ACTIVE_NOTEBOOK_ID]?.takeIf { id ->
            notebooks.any { it.id == id }
        }

        QuotaState(
            isLoaded = true,
            monthlyUsed = used,
            bonusPackCredits = prefs[Keys.BONUS_PACK_CREDITS] ?: 0,
            referralClaimed = prefs[Keys.REFERRAL_CLAIMED] ?: false,
            simulateFreeTierExceeded = prefs[Keys.SIMULATE_EXCEEDED] ?: false,
            byokEnabled = prefs[Keys.BYOK_ENABLED] ?: false,
            hasByokKey = encryptedKey.isNotBlank(),
            selectedMode = OutputMode.fromKey(prefs[Keys.SELECTED_MODE] ?: OutputMode.BULLETS.key),
            selectedCustomModeId = selectedCustomId,
            customModes = customModes,
            notebooks = notebooks,
            activeNotebookId = activeNotebookId,
            outputLanguage = prefs[Keys.OUTPUT_LANGUAGE]?.takeIf { it.isNotBlank() }
                ?: QuotaState.DEFAULT_OUTPUT_LANGUAGE,
            customGlossary = prefs[Keys.CUSTOM_GLOSSARY].orEmpty(),
            dailyReminderEnabled = prefs[Keys.DAILY_REMINDER_ENABLED] ?: false,
            dailyReminderHour = prefs[Keys.DAILY_REMINDER_HOUR] ?: 20,
            dailyReminderMinute = prefs[Keys.DAILY_REMINDER_MINUTE] ?: 0,
            themeMode = AppThemeMode.fromKey(prefs[Keys.THEME_MODE]),
            biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK_ENABLED] ?: false,
            audioRetentionDays = prefs[Keys.AUDIO_RETENTION_DAYS] ?: 0,
            speakerLabelsEnabled = prefs[Keys.SPEAKER_LABELS_ENABLED] ?: false,
            hasSeenOnboarding = prefs[Keys.HAS_SEEN_ONBOARDING] ?: false,
            textSizeScale = TextSizeScale.fromKey(prefs[Keys.TEXT_SIZE_SCALE]),
            autoFilingEnabled = prefs[Keys.AUTO_FILING_ENABLED] ?: true,
            ecoLiteMode = prefs[Keys.ECO_LITE_MODE] ?: false,
            graceClaimed = graceClaimed,
            bonusGraceCredits = bonusGrace,
            fallbackCascadeCount = prefs[Keys.FALLBACK_CASCADE_COUNT] ?: 0,
            taskReminders = decodeTaskReminders(prefs[Keys.TASK_REMINDERS_JSON].orEmpty()),
            monthKey = nowMonth
        )
    }

    suspend fun currentState(): QuotaState = quotaState.first()

    suspend fun recordBuiltInAiUsage() {
        val nowMonth = QuotaState.currentMonthKey()
        context.ramblePrefsDataStore.edit { prefs ->
            val storedMonth = prefs[Keys.MONTH_KEY] ?: nowMonth
            val isNewMonth = storedMonth != nowMonth
            val currentUsed = if (isNewMonth) 0 else (prefs[Keys.MONTHLY_USED] ?: 0)
            val currentGrace = if (isNewMonth) 0 else (prefs[Keys.BONUS_GRACE_CREDITS] ?: 0)
            if (isNewMonth) {
                prefs[Keys.MONTHLY_USED] = 0
                prefs[Keys.GRACE_CLAIMED] = false
                prefs[Keys.BONUS_GRACE_CREDITS] = 0
            }
            prefs[Keys.MONTH_KEY] = nowMonth
            val simulated = prefs[Keys.SIMULATE_EXCEEDED] ?: false
            if (simulated) {
                // Never burn real grace or bonus credits while previewing Free Limit mode.
                return@edit
            }
            val freeLeft = (QuotaState.DEFAULT_MONTHLY_FREE_LIMIT - currentUsed).coerceAtLeast(0)
            if (freeLeft > 0) {
                prefs[Keys.MONTHLY_USED] = currentUsed + 1
            } else if (currentGrace > 0) {
                prefs[Keys.BONUS_GRACE_CREDITS] = currentGrace - 1
            } else {
                val pack = prefs[Keys.BONUS_PACK_CREDITS] ?: 0
                if (pack > 0) {
                    prefs[Keys.BONUS_PACK_CREDITS] = pack - 1
                }
            }
        }
    }

    suspend fun setEcoLiteMode(enabled: Boolean) {
        context.ramblePrefsDataStore.edit { prefs ->
            prefs[Keys.ECO_LITE_MODE] = enabled
        }
    }

    suspend fun claimGraceCredits(amount: Int = 3): Boolean {
        val nowMonth = QuotaState.currentMonthKey()
        var granted = false
        context.ramblePrefsDataStore.edit { prefs ->
            val storedMonth = prefs[Keys.MONTH_KEY] ?: nowMonth
            val isNewMonth = storedMonth != nowMonth
            if (isNewMonth) {
                prefs[Keys.MONTHLY_USED] = 0
                prefs[Keys.GRACE_CLAIMED] = false
                prefs[Keys.BONUS_GRACE_CREDITS] = 0
                prefs[Keys.MONTH_KEY] = nowMonth
            }
            val alreadyClaimed = if (isNewMonth) false else (prefs[Keys.GRACE_CLAIMED] ?: false)
            if (!alreadyClaimed) {
                prefs[Keys.MONTH_KEY] = nowMonth
                prefs[Keys.GRACE_CLAIMED] = true
                val existingGrace = if (isNewMonth) 0 else (prefs[Keys.BONUS_GRACE_CREDITS] ?: 0)
                prefs[Keys.BONUS_GRACE_CREDITS] = existingGrace + amount
                granted = true
            }
        }
        return granted
    }

    suspend fun recordFallbackCascade() {
        context.ramblePrefsDataStore.edit { prefs ->
            prefs[Keys.FALLBACK_CASCADE_COUNT] = (prefs[Keys.FALLBACK_CASCADE_COUNT] ?: 0) + 1
        }
    }

    suspend fun setSelectedMode(mode: OutputMode) {
        context.ramblePrefsDataStore.edit { prefs ->
            prefs[Keys.SELECTED_MODE] = mode.key
            prefs.remove(Keys.SELECTED_CUSTOM_MODE_ID)
        }
    }

    suspend fun setSelectedCustomMode(customModeId: String) {
        context.ramblePrefsDataStore.edit { prefs ->
            prefs[Keys.SELECTED_CUSTOM_MODE_ID] = customModeId
        }
    }

    suspend fun addCustomMode(name: String, instruction: String): CustomOutputMode {
        val created = CustomOutputMode(
            name = name.trim(),
            instruction = instruction.trim()
        )
        context.ramblePrefsDataStore.edit { prefs ->
            val current = decodeCustomModes(prefs[Keys.CUSTOM_MODES_JSON].orEmpty()).toMutableList()
            current.add(created)
            prefs[Keys.CUSTOM_MODES_JSON] = encodeCustomModes(current)
            prefs[Keys.SELECTED_CUSTOM_MODE_ID] = created.id
        }
        return created
    }

    suspend fun deleteCustomMode(customModeId: String) {
        context.ramblePrefsDataStore.edit { prefs ->
            val updated = decodeCustomModes(prefs[Keys.CUSTOM_MODES_JSON].orEmpty())
                .filterNot { it.id == customModeId }
            prefs[Keys.CUSTOM_MODES_JSON] = encodeCustomModes(updated)
            if (prefs[Keys.SELECTED_CUSTOM_MODE_ID] == customModeId) {
                prefs.remove(Keys.SELECTED_CUSTOM_MODE_ID)
            }
            val currentNotebooks = prefs[Keys.NOTEBOOKS_JSON]?.let { decodeNotebooks(it) }
                ?: RambleNotebook.DEFAULT_STARTERS
            if (currentNotebooks.any { it.defaultCustomModeId == customModeId }) {
                val cleanedNotebooks = currentNotebooks.map { nb ->
                    if (nb.defaultCustomModeId == customModeId) nb.copy(defaultCustomModeId = null) else nb
                }
                prefs[Keys.NOTEBOOKS_JSON] = encodeNotebooks(cleanedNotebooks)
            }
        }
    }

    suspend fun selectNotebook(notebookId: String?): RambleNotebook? {
        var selected: RambleNotebook? = null
        context.ramblePrefsDataStore.edit { prefs ->
            val currentList = prefs[Keys.NOTEBOOKS_JSON]?.let { decodeNotebooks(it) }
                ?: RambleNotebook.DEFAULT_STARTERS
            if (notebookId == null) {
                prefs.remove(Keys.ACTIVE_NOTEBOOK_ID)
            } else {
                val match = currentList.firstOrNull { it.id == notebookId }
                if (match != null) {
                    selected = match
                    prefs[Keys.ACTIVE_NOTEBOOK_ID] = match.id
                    prefs[Keys.SELECTED_MODE] = match.defaultMode.key
                    val customModes = decodeCustomModes(prefs[Keys.CUSTOM_MODES_JSON].orEmpty())
                    val validCustomId = match.defaultCustomModeId?.takeIf { cid ->
                        customModes.any { it.id == cid }
                    }
                    if (validCustomId != null) {
                        prefs[Keys.SELECTED_CUSTOM_MODE_ID] = validCustomId
                    } else {
                        prefs.remove(Keys.SELECTED_CUSTOM_MODE_ID)
                    }
                } else {
                    prefs.remove(Keys.ACTIVE_NOTEBOOK_ID)
                }
            }
        }
        return selected
    }

    suspend fun createNotebook(
        name: String,
        defaultMode: OutputMode,
        defaultCustomModeId: String? = null,
        color: NotebookColor = NotebookColor.TERRACOTTA
    ): RambleNotebook {
        val created = RambleNotebook(
            name = name.trim(),
            defaultModeKey = defaultMode.key,
            defaultCustomModeId = defaultCustomModeId,
            colorKey = color.key
        )
        context.ramblePrefsDataStore.edit { prefs ->
            val current = (prefs[Keys.NOTEBOOKS_JSON]?.let { decodeNotebooks(it) }
                ?: RambleNotebook.DEFAULT_STARTERS).toMutableList()
            current.add(created)
            prefs[Keys.NOTEBOOKS_JSON] = encodeNotebooks(current)
            prefs[Keys.ACTIVE_NOTEBOOK_ID] = created.id
            prefs[Keys.SELECTED_MODE] = defaultMode.key
            if (defaultCustomModeId != null) {
                prefs[Keys.SELECTED_CUSTOM_MODE_ID] = defaultCustomModeId
            } else {
                prefs.remove(Keys.SELECTED_CUSTOM_MODE_ID)
            }
        }
        return created
    }

    suspend fun deleteNotebook(notebookId: String) {
        context.ramblePrefsDataStore.edit { prefs ->
            val current = prefs[Keys.NOTEBOOKS_JSON]?.let { decodeNotebooks(it) }
                ?: RambleNotebook.DEFAULT_STARTERS
            val updated = current.filterNot { it.id == notebookId }
            prefs[Keys.NOTEBOOKS_JSON] = encodeNotebooks(updated)
            if (prefs[Keys.ACTIVE_NOTEBOOK_ID] == notebookId) {
                prefs.remove(Keys.ACTIVE_NOTEBOOK_ID)
            }
        }
    }

    suspend fun setOutputLanguage(language: String) {
        val clean = language.trim().ifBlank { QuotaState.DEFAULT_OUTPUT_LANGUAGE }
        context.ramblePrefsDataStore.edit { prefs ->
            prefs[Keys.OUTPUT_LANGUAGE] = clean
        }
    }

    suspend fun setCustomGlossary(glossary: String) {
        context.ramblePrefsDataStore.edit { prefs ->
            prefs[Keys.CUSTOM_GLOSSARY] = glossary.trim()
        }
    }

    suspend fun setDailyReminder(enabled: Boolean, hour: Int? = null, minute: Int? = null) {
        context.ramblePrefsDataStore.edit { prefs ->
            prefs[Keys.DAILY_REMINDER_ENABLED] = enabled
            if (hour != null) prefs[Keys.DAILY_REMINDER_HOUR] = hour.coerceIn(0, 23)
            if (minute != null) prefs[Keys.DAILY_REMINDER_MINUTE] = minute.coerceIn(0, 59)
        }
    }

    suspend fun setThemeMode(mode: AppThemeMode) {
        context.ramblePrefsDataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.key
        }
    }

    suspend fun setBiometricLockEnabled(enabled: Boolean) {
        context.ramblePrefsDataStore.edit { prefs ->
            prefs[Keys.BIOMETRIC_LOCK_ENABLED] = enabled
        }
    }

    suspend fun setAudioRetentionDays(days: Int) {
        context.ramblePrefsDataStore.edit { prefs ->
            prefs[Keys.AUDIO_RETENTION_DAYS] = days.coerceAtLeast(0)
        }
    }

    suspend fun setSpeakerLabelsEnabled(enabled: Boolean) {
        context.ramblePrefsDataStore.edit { prefs ->
            prefs[Keys.SPEAKER_LABELS_ENABLED] = enabled
        }
    }

    suspend fun setHasSeenOnboarding(seen: Boolean) {
        context.ramblePrefsDataStore.edit { prefs ->
            prefs[Keys.HAS_SEEN_ONBOARDING] = seen
        }
    }

    suspend fun setTextSizeScale(scale: TextSizeScale) {
        context.ramblePrefsDataStore.edit { prefs ->
            prefs[Keys.TEXT_SIZE_SCALE] = scale.key
        }
    }

    suspend fun setAutoFilingEnabled(enabled: Boolean) {
        context.ramblePrefsDataStore.edit { prefs ->
            prefs[Keys.AUTO_FILING_ENABLED] = enabled
        }
    }

    suspend fun setTaskReminder(noteId: Long, taskIndex: Int, triggerAtMillis: Long?) {
        val key = taskReminderKey(noteId, taskIndex)
        context.ramblePrefsDataStore.edit { prefs ->
            val current = decodeTaskReminders(prefs[Keys.TASK_REMINDERS_JSON].orEmpty()).toMutableMap()
            if (triggerAtMillis == null || triggerAtMillis <= 0L) {
                current.remove(key)
            } else {
                current[key] = triggerAtMillis
            }
            prefs[Keys.TASK_REMINDERS_JSON] = encodeTaskReminders(current)
        }
    }

    suspend fun clearExpiredOrNoteTaskReminders(noteId: Long, taskIndex: Int? = null) {
        val now = System.currentTimeMillis()
        context.ramblePrefsDataStore.edit { prefs ->
            val current = decodeTaskReminders(prefs[Keys.TASK_REMINDERS_JSON].orEmpty())
            val filtered = current.filter { (key, triggerAt) ->
                val matchesTarget = if (taskIndex != null) {
                    key == taskReminderKey(noteId, taskIndex)
                } else {
                    key.startsWith("${noteId}:")
                }
                !matchesTarget && triggerAt > now - 60_000L
            }
            prefs[Keys.TASK_REMINDERS_JSON] = encodeTaskReminders(filtered)
        }
    }

    suspend fun reIndexTaskRemindersAfterDeletion(
        noteId: Long,
        deletedIndex: Int
    ): Triple<List<Int>, List<Pair<Int, Long>>, List<Int>> {
        val cancelledIndices = mutableListOf<Int>()
        val shifted = mutableListOf<Pair<Int, Long>>()
        val oldIndicesToCancel = mutableListOf<Int>()
        val prefix = "${noteId}:"
        context.ramblePrefsDataStore.edit { prefs ->
            val current = decodeTaskReminders(prefs[Keys.TASK_REMINDERS_JSON].orEmpty())
            val updated = mutableMapOf<String, Long>()
            current.forEach { (key, triggerAt) ->
                if (!key.startsWith(prefix)) {
                    updated[key] = triggerAt
                } else {
                    val idx = key.removePrefix(prefix).toIntOrNull() ?: return@forEach
                    when {
                        idx < deletedIndex -> updated[key] = triggerAt
                        idx == deletedIndex -> cancelledIndices.add(idx)
                        else -> {
                            val newIdx = idx - 1
                            oldIndicesToCancel.add(idx)
                            shifted.add(newIdx to triggerAt)
                            updated[taskReminderKey(noteId, newIdx)] = triggerAt
                        }
                    }
                }
            }
            prefs[Keys.TASK_REMINDERS_JSON] = encodeTaskReminders(updated)
        }
        return Triple(cancelledIndices, shifted, oldIndicesToCancel)
    }

    suspend fun clearTaskRemindersAfterIndices(
        noteId: Long,
        removedIndices: Set<Int>
    ): Triple<List<Int>, List<Pair<Int, Long>>, List<Int>> {
        val cancelledIndices = mutableListOf<Int>()
        val shifted = mutableListOf<Pair<Int, Long>>()
        val oldIndicesToCancel = mutableListOf<Int>()
        val prefix = "${noteId}:"
        context.ramblePrefsDataStore.edit { prefs ->
            val current = decodeTaskReminders(prefs[Keys.TASK_REMINDERS_JSON].orEmpty())
            val updated = mutableMapOf<String, Long>()
            current.forEach { (key, triggerAt) ->
                if (!key.startsWith(prefix)) {
                    updated[key] = triggerAt
                } else {
                    val idx = key.removePrefix(prefix).toIntOrNull() ?: return@forEach
                    if (idx in removedIndices) {
                        cancelledIndices.add(idx)
                    } else {
                        val shiftBy = removedIndices.count { it < idx }
                        if (shiftBy == 0) {
                            updated[key] = triggerAt
                        } else {
                            val newIdx = idx - shiftBy
                            oldIndicesToCancel.add(idx)
                            shifted.add(newIdx to triggerAt)
                            updated[taskReminderKey(noteId, newIdx)] = triggerAt
                        }
                    }
                }
            }
            prefs[Keys.TASK_REMINDERS_JSON] = encodeTaskReminders(updated)
        }
        return Triple(cancelledIndices, shifted, oldIndicesToCancel)
    }

    suspend fun setSimulateFreeTierExceeded(enabled: Boolean) {
        context.ramblePrefsDataStore.edit { prefs ->
            prefs[Keys.SIMULATE_EXCEEDED] = enabled
        }
    }

    suspend fun claimReferralBonus(credits: Int = 10) {
        context.ramblePrefsDataStore.edit { prefs ->
            if (prefs[Keys.REFERRAL_CLAIMED] != true) {
                prefs[Keys.REFERRAL_CLAIMED] = true
                val existing = prefs[Keys.BONUS_PACK_CREDITS] ?: 0
                prefs[Keys.BONUS_PACK_CREDITS] = existing + credits
            }
        }
    }

    suspend fun saveByokKey(rawApiKey: String): Boolean {
        val trimmed = rawApiKey.trim()
        val encrypted = if (trimmed.isNotEmpty()) SecureKeyStore.encrypt(trimmed) else ""
        if (trimmed.isNotEmpty() && encrypted.isBlank()) {
            return false
        }
        context.ramblePrefsDataStore.edit { prefs ->
            prefs[Keys.BYOK_KEY_ENCRYPTED] = encrypted
            prefs[Keys.BYOK_ENABLED] = encrypted.isNotBlank()
        }
        return true
    }

    suspend fun setByokEnabled(enabled: Boolean) {
        context.ramblePrefsDataStore.edit { prefs ->
            prefs[Keys.BYOK_ENABLED] = enabled
        }
    }

    suspend fun clearByokKey() {
        context.ramblePrefsDataStore.edit { prefs ->
            prefs.remove(Keys.BYOK_KEY_ENCRYPTED)
            prefs[Keys.BYOK_ENABLED] = false
        }
    }

    suspend fun restoreBackupPreferences(
        restoredCustomModes: List<CustomOutputMode>,
        restoredNotebooks: List<RambleNotebook> = emptyList(),
        outputLanguage: String?,
        customGlossary: String?,
        themeMode: AppThemeMode?,
        audioRetentionDays: Int?,
        dailyReminderEnabled: Boolean?,
        dailyReminderHour: Int?,
        dailyReminderMinute: Int?
    ): BackupPreferencesRestoreResult {
        var addedModes = 0
        val notebookIdRemap = mutableMapOf<String, String>()
        context.ramblePrefsDataStore.edit { prefs ->
            if (restoredCustomModes.isNotEmpty()) {
                val existing = decodeCustomModes(prefs[Keys.CUSTOM_MODES_JSON].orEmpty()).toMutableList()
                val existingIds = existing.map { it.id }.toMutableSet()
                val existingNames = existing.map { it.name.lowercase(Locale.ROOT) }.toMutableSet()
                restoredCustomModes.forEach { candidate ->
                    val nameKey = candidate.name.lowercase(Locale.ROOT)
                    if (candidate.id !in existingIds && nameKey !in existingNames) {
                        existing.add(candidate)
                        existingIds.add(candidate.id)
                        existingNames.add(nameKey)
                        addedModes++
                    }
                }
                prefs[Keys.CUSTOM_MODES_JSON] = encodeCustomModes(existing)
            }
            if (restoredNotebooks.isNotEmpty()) {
                val existingNb = (prefs[Keys.NOTEBOOKS_JSON]?.let { decodeNotebooks(it) }
                    ?: RambleNotebook.DEFAULT_STARTERS).toMutableList()
                val existingIds = existingNb.map { it.id }.toMutableSet()
                val existingByName = existingNb.associateBy { it.name.lowercase(Locale.ROOT) }.toMutableMap()
                restoredNotebooks.forEach { nb ->
                    val nameKey = nb.name.lowercase(Locale.ROOT)
                    val byName = existingByName[nameKey]
                    when {
                        nb.id in existingIds -> Unit
                        byName != null -> notebookIdRemap[nb.id] = byName.id
                        else -> {
                            existingNb.add(nb)
                            existingIds.add(nb.id)
                            existingByName[nameKey] = nb
                        }
                    }
                }
                prefs[Keys.NOTEBOOKS_JSON] = encodeNotebooks(existingNb)
            }
            if (!outputLanguage.isNullOrBlank()) {
                prefs[Keys.OUTPUT_LANGUAGE] = outputLanguage.trim()
            }
            if (customGlossary != null && customGlossary.isNotBlank()) {
                prefs[Keys.CUSTOM_GLOSSARY] = customGlossary.trim()
            }
            if (themeMode != null) {
                prefs[Keys.THEME_MODE] = themeMode.key
            }
            if (audioRetentionDays != null) {
                prefs[Keys.AUDIO_RETENTION_DAYS] = audioRetentionDays.coerceAtLeast(0)
            }
            if (dailyReminderEnabled != null) {
                prefs[Keys.DAILY_REMINDER_ENABLED] = dailyReminderEnabled
            }
            if (dailyReminderHour != null) {
                prefs[Keys.DAILY_REMINDER_HOUR] = dailyReminderHour.coerceIn(0, 23)
            }
            if (dailyReminderMinute != null) {
                prefs[Keys.DAILY_REMINDER_MINUTE] = dailyReminderMinute.coerceIn(0, 59)
            }
        }
        return BackupPreferencesRestoreResult(
            addedModes = addedModes,
            notebookIdRemap = notebookIdRemap
        )
    }

    suspend fun readDecryptedByokKey(): String {
        val prefs = context.ramblePrefsDataStore.data.first()
        val encrypted = prefs[Keys.BYOK_KEY_ENCRYPTED].orEmpty()
        return if (encrypted.isNotBlank()) SecureKeyStore.decrypt(encrypted) else ""
    }

    private fun encodeCustomModes(modes: List<CustomOutputMode>): String {
        val arr = JSONArray()
        modes.forEach { m ->
            arr.put(
                JSONObject()
                    .put("id", m.id)
                    .put("name", m.name)
                    .put("instruction", m.instruction)
            )
        }
        return arr.toString()
    }

    private fun decodeCustomModes(raw: String): List<CustomOutputMode> {
        if (raw.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "").trim()
                    val name = obj.optString("name", "").trim()
                    val instruction = obj.optString("instruction", "").trim()
                    if (id.isNotBlank() && name.isNotBlank() && instruction.isNotBlank()) {
                        add(CustomOutputMode(id, name, instruction))
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodeNotebooks(notebooks: List<RambleNotebook>): String {
        val arr = JSONArray()
        notebooks.forEach { nb ->
            arr.put(
                JSONObject()
                    .put("id", nb.id)
                    .put("name", nb.name)
                    .put("defaultModeKey", nb.defaultModeKey)
                    .put("defaultCustomModeId", nb.defaultCustomModeId ?: "")
                    .put("colorKey", nb.colorKey)
            )
        }
        return arr.toString()
    }

    private fun decodeNotebooks(raw: String): List<RambleNotebook> {
        if (raw.isBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "").trim()
                    val name = obj.optString("name", "").trim()
                    val defaultModeKey = obj.optString("defaultModeKey", OutputMode.BULLETS.key).trim()
                    val customId = obj.optString("defaultCustomModeId", "").trim().takeIf { it.isNotBlank() }
                    val colorKey = obj.optString("colorKey", NotebookColor.TERRACOTTA.key).trim()
                    if (id.isNotBlank() && name.isNotBlank()) {
                        add(
                            RambleNotebook(
                                id = id,
                                name = name,
                                defaultModeKey = defaultModeKey,
                                defaultCustomModeId = customId,
                                colorKey = colorKey
                            )
                        )
                    }
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun encodeTaskReminders(map: Map<String, Long>): String {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        return obj.toString()
    }

    private fun decodeTaskReminders(raw: String): Map<String, Long> {
        if (raw.isBlank()) return emptyMap()
        return try {
            val obj = JSONObject(raw)
            buildMap {
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val value = obj.optLong(key, 0L)
                    if (value > 0L) put(key, value)
                }
            }
        } catch (_: Exception) {
            emptyMap()
        }
    }

    companion object {
        fun taskReminderKey(noteId: Long, taskIndex: Int): String = "$noteId:$taskIndex"
    }
}
