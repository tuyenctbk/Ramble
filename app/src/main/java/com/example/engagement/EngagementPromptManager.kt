package com.example.engagement

import com.example.BuildConfig

enum class SuggestionType {
    UPDATE,
    RATE,
    SHARE
}

enum class TriggerMoment {
    APP_START,
    NOTE_SAVED,
    TASK_COMPLETED,
    NOTE_SHARED,
    INSIGHTS_VIEWED
}

/**
 * Conservative, anti-nagging timing engine for Update, Rate, and Share suggestions.
 *
 * Guarantees:
 * - NEVER shows on cold start (TriggerMoment.APP_START is unconditionally blocked).
 * - NEVER interrupts active recording, Walk Mode, onboarding, search, or open sheets.
 * - At most 1 auto-suggestion per session.
 * - Minimum 14-day global cooldown between ANY two suggestions.
 * - Long per-type snoozes, low lifetime caps (max 2 each), and permanent opt-out.
 */
object EngagementPromptManager {

    private const val DAY_MS = 86_400_000L
    const val MIN_SESSION_AGE_MS = 45_000L
    const val MIN_INSTALL_AGE_MS = 24 * 60 * 60 * 1000L
    const val MIN_SESSIONS = 3

    // Conservative cooldowns designed to minimize suggestion frequency
    const val GLOBAL_COOLDOWN_MS = 14L * DAY_MS
    const val UPDATE_COOLDOWN_MS = 21L * DAY_MS
    const val RATE_COOLDOWN_MS = 45L * DAY_MS
    const val SHARE_COOLDOWN_MS = 60L * DAY_MS

    const val MAX_UPDATE_PROMPTS_PER_VERSION = 2
    const val MAX_RATE_PROMPTS_LIFETIME = 2
    const val MAX_SHARE_PROMPTS_LIFETIME = 2

    fun evaluateEligibleSuggestion(
        moment: TriggerMoment,
        snapshot: EngagementSnapshot,
        sessionStartedAtMs: Long,
        promptAlreadyShownThisSession: Boolean,
        isUiBlocked: Boolean,
        currentVersionCode: Int = BuildConfig.VERSION_CODE,
        nowMs: Long = System.currentTimeMillis()
    ): SuggestionType? {
        // 1. Hard anti-annoyance guardrails
        if (moment == TriggerMoment.APP_START) return null
        if (isUiBlocked || promptAlreadyShownThisSession) return null
        if (snapshot.sessionCount < MIN_SESSIONS) return null
        if (snapshot.firstLaunchAtMs <= 0L || (nowMs - snapshot.firstLaunchAtMs) < MIN_INSTALL_AGE_MS) return null
        if ((nowMs - sessionStartedAtMs) < MIN_SESSION_AGE_MS) return null

        // Global cooldown: never show any two suggestions within 14 days
        if (snapshot.lastAnyPromptShownAtMs > 0L &&
            (nowMs - snapshot.lastAnyPromptShownAtMs) < GLOBAL_COOLDOWN_MS
        ) {
            return null
        }

        // 2. Priority order at a positive delight moment
        if (isUpdateEligible(snapshot, currentVersionCode, nowMs)) {
            return SuggestionType.UPDATE
        }
        if (isRateEligible(moment, snapshot, nowMs)) {
            return SuggestionType.RATE
        }
        if (isShareEligible(moment, snapshot, nowMs)) {
            return SuggestionType.SHARE
        }
        return null
    }

    private fun isUpdateEligible(
        s: EngagementSnapshot,
        currentVersionCode: Int,
        nowMs: Long
    ): Boolean {
        val target = s.latestKnownVersionCode
        if (target <= currentVersionCode) return false
        if (s.updateOptedOutVersionCode >= target) return false
        val sameVersion = s.updateShownVersionCode == target
        if (sameVersion && s.updateShownCountForVersion >= MAX_UPDATE_PROMPTS_PER_VERSION) return false
        if (sameVersion && s.updateLastShownAtMs > 0L &&
            (nowMs - s.updateLastShownAtMs) < UPDATE_COOLDOWN_MS
        ) {
            return false
        }
        return true
    }

    private fun isRateEligible(
        moment: TriggerMoment,
        s: EngagementSnapshot,
        nowMs: Long
    ): Boolean {
        if (moment != TriggerMoment.NOTE_SAVED && moment != TriggerMoment.TASK_COMPLETED) return false
        if (s.rateCompleted || s.rateOptedOut) return false
        if (s.rateShownCount >= MAX_RATE_PROMPTS_LIFETIME) return false
        if (s.rateLastShownAtMs > 0L && (nowMs - s.rateLastShownAtMs) < RATE_COOLDOWN_MS) return false

        // High-value happiness threshold before ever asking for a rating
        return s.notesCreatedCount >= 5 &&
            s.tasksCompletedCount >= 3 &&
            s.activeDaysCount >= 3
    }

    private fun isShareEligible(
        moment: TriggerMoment,
        s: EngagementSnapshot,
        nowMs: Long
    ): Boolean {
        if (moment != TriggerMoment.NOTE_SAVED &&
            moment != TriggerMoment.NOTE_SHARED &&
            moment != TriggerMoment.INSIGHTS_VIEWED
        ) {
            return false
        }
        if (s.shareCompleted || s.shareOptedOut) return false
        if (s.shareShownCount >= MAX_SHARE_PROMPTS_LIFETIME) return false
        if (s.shareLastShownAtMs > 0L && (nowMs - s.shareLastShownAtMs) < SHARE_COOLDOWN_MS) return false

        val hasSharedOrConsistent = s.sharesCount >= 1 || s.activeDaysCount >= 5
        return s.notesCreatedCount >= 8 && hasSharedOrConsistent
    }
}
