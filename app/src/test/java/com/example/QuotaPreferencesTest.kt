package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppThemeMode
import com.example.data.local.CustomOutputMode
import com.example.data.local.NotebookColor
import com.example.data.local.OutputMode
import com.example.data.local.QuotaPreferences
import com.example.data.local.QuotaState
import com.example.data.local.RambleNotebook
import com.example.data.local.TextSizeScale
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class QuotaPreferencesTest {

    @Test
    fun quotaState_mathAndFlags() {
        val fresh = QuotaState(isLoaded = true, monthlyFreeLimit = 15, monthlyUsed = 0)
        assertEquals(15, fresh.effectiveFreeRemaining)
        assertEquals(15, fresh.totalRemainingCredits)
        assertFalse(fresh.isApproachingLimit)
        assertFalse(fresh.isOutOfCredits)

        val approaching = fresh.copy(monthlyUsed = 12)
        assertEquals(80, approaching.usagePercent)
        assertTrue(approaching.isApproachingLimit)
        assertTrue(approaching.canClaimGraceCredits)

        val simulated = fresh.copy(simulateFreeTierExceeded = true)
        assertEquals(0, simulated.totalRemainingCredits)
        assertTrue(simulated.isOutOfCredits)
        assertFalse(simulated.canUseBuiltInCloudAi)

        val byok = simulated.copy(byokEnabled = true, hasByokKey = true)
        assertTrue(byok.byokActive)
        assertTrue(byok.canUseBuiltInCloudAi)
        assertFalse(byok.isOutOfCredits)
    }

    @Test
    fun quotaPreferences_fullLifecycleAndBackupRestore() = runBlocking {
        val prefs = QuotaPreferences(ApplicationProvider.getApplicationContext())

        val initial = prefs.currentState()
        assertTrue(initial.isLoaded)
        assertFalse(initial.hasSeenOnboarding)
        assertEquals(QuotaState.DEFAULT_MONTHLY_FREE_LIMIT, initial.effectiveFreeRemaining)

        prefs.recordBuiltInAiUsage()
        assertEquals(QuotaState.DEFAULT_MONTHLY_FREE_LIMIT - 1, prefs.currentState().effectiveFreeRemaining)

        prefs.setEcoLiteMode(true)
        assertTrue(prefs.currentState().ecoLiteMode)

        assertTrue(prefs.claimGraceCredits(3))
        assertFalse(prefs.claimGraceCredits(3))
        assertEquals(3, prefs.currentState().bonusGraceCredits)

        prefs.claimReferralBonus(10)
        prefs.claimReferralBonus(10)
        assertEquals(10, prefs.currentState().bonusPackCredits)

        val created = prefs.createNotebook("Travel", OutputMode.PROSE, color = NotebookColor.COBALT)
        prefs.selectNotebook(created.id)
        assertEquals(created.id, prefs.currentState().activeNotebookId)
        prefs.deleteNotebook(created.id)
        assertNull(prefs.currentState().activeNotebookId)

        prefs.setTaskReminder(42L, 0, 1_000_000L)
        prefs.setTaskReminder(42L, 1, 2_000_000L)
        prefs.setTaskReminder(42L, 3, 3_000_000L)
        val reindexed = prefs.reIndexTaskRemindersAfterDeletion(42L, 1)
        assertEquals(listOf(1), reindexed.first)
        assertEquals(listOf(2 to 3_000_000L), reindexed.second)
        val afterDelete = prefs.currentState().taskReminders
        assertEquals(1_000_000L, afterDelete[QuotaPreferences.taskReminderKey(42L, 0)])
        assertEquals(3_000_000L, afterDelete[QuotaPreferences.taskReminderKey(42L, 2)])

        val cleared = prefs.clearTaskRemindersAfterIndices(42L, setOf(0))
        assertEquals(listOf(0), cleared.first)
        assertEquals(listOf(1 to 3_000_000L), cleared.second)

        prefs.setThemeMode(AppThemeMode.DARK)
        prefs.setTextSizeScale(TextSizeScale.LARGE)
        prefs.setHasSeenOnboarding(true)
        val updated = prefs.currentState()
        assertEquals(AppThemeMode.DARK, updated.themeMode)
        assertEquals(TextSizeScale.LARGE, updated.textSizeScale)
        assertTrue(updated.hasSeenOnboarding)

        val backupResult = prefs.restoreBackupPreferences(
            restoredCustomModes = listOf(CustomOutputMode("m1", "Standup", "Format as standup")),
            restoredNotebooks = listOf(
                RambleNotebook(id = "nb_work_dup", name = "Work", colorKey = NotebookColor.COBALT.key),
                RambleNotebook(id = "nb_health", name = "Health", colorKey = NotebookColor.FOREST.key)
            ),
            outputLanguage = "Spanish",
            customGlossary = "Ramble, Figma",
            themeMode = AppThemeMode.LIGHT,
            audioRetentionDays = 30,
            dailyReminderEnabled = true,
            dailyReminderHour = 9,
            dailyReminderMinute = 15
        )
        assertEquals(1, backupResult.addedModes)
        assertEquals("nb_work", backupResult.notebookIdRemap["nb_work_dup"])
        val restored = prefs.currentState()
        assertEquals("Spanish", restored.outputLanguage)
        assertEquals(AppThemeMode.LIGHT, restored.themeMode)
        assertEquals(30, restored.audioRetentionDays)
        assertTrue(restored.dailyReminderEnabled)
        assertEquals(9, restored.dailyReminderHour)
        assertEquals(15, restored.dailyReminderMinute)
        assertTrue(restored.notebooks.any { it.name == "Health" })
        assertTrue(restored.customModes.any { it.name == "Standup" })
    }
}
