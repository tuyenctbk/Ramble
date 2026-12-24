package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FolderCopy
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ai.AiModelConfig
import com.example.data.AudioStorageSummary
import com.example.data.local.AppThemeMode
import com.example.data.local.AudioRetentionPolicy
import com.example.data.local.QuotaState
import com.example.data.local.TextSizeScale
import com.example.security.BiometricLockHelper

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlansAndLimitsSheet(
    quotaState: QuotaState,
    storageSummary: AudioStorageSummary,
    onDismiss: () -> Unit,
    onAddQuickSettingsTile: () -> Unit,
    onImportAudioFile: () -> Unit,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onSelectTextSizeScale: (TextSizeScale) -> Unit = {},
    onToggleAutoFiling: (Boolean) -> Unit = {},
    onReplayWelcomeTour: () -> Unit = {},
    onToggleBiometricLock: (Boolean) -> Unit,
    onSelectAudioRetentionDays: (Int) -> Unit,
    onSelectOutputLanguage: (String) -> Unit,
    onSaveCustomGlossary: (String) -> Unit,
    onToggleDailyReminder: (Boolean) -> Unit,
    onSelectReminderTime: (Int, Int) -> Unit,
    onSendTestReminder: () -> Unit,
    onExportMarkdownVault: () -> Unit,
    onExportJsonBackup: () -> Unit,
    onRestoreJsonBackup: () -> Unit,
    onPurgeAllRawAudio: () -> Unit,
    onToggleSimulateExceeded: (Boolean) -> Unit,
    onShareReferralForCredits: () -> Unit,
    onSaveByokKey: (String) -> Unit,
    onToggleByokEnabled: (Boolean) -> Unit,
    onClearByokKey: () -> Unit,
    onToggleEcoLiteMode: (Boolean) -> Unit = {},
    onClaimGraceCredits: () -> Unit = {},
    valueReceiptNotesCount: Int = 0,
    valueReceiptTasksCount: Int = 0,
    valueReceiptMinutes: Int = 0
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background
    ) {
        PlansAndLimitsSheetContent(
            quotaState = quotaState,
            storageSummary = storageSummary,
            onDismiss = onDismiss,
            onAddQuickSettingsTile = onAddQuickSettingsTile,
            onImportAudioFile = onImportAudioFile,
            onSelectThemeMode = onSelectThemeMode,
            onSelectTextSizeScale = onSelectTextSizeScale,
            onToggleAutoFiling = onToggleAutoFiling,
            onReplayWelcomeTour = onReplayWelcomeTour,
            onToggleBiometricLock = onToggleBiometricLock,
            onSelectAudioRetentionDays = onSelectAudioRetentionDays,
            onSelectOutputLanguage = onSelectOutputLanguage,
            onSaveCustomGlossary = onSaveCustomGlossary,
            onToggleDailyReminder = onToggleDailyReminder,
            onSelectReminderTime = onSelectReminderTime,
            onSendTestReminder = onSendTestReminder,
            onExportMarkdownVault = onExportMarkdownVault,
            onExportJsonBackup = onExportJsonBackup,
            onRestoreJsonBackup = onRestoreJsonBackup,
            onPurgeAllRawAudio = onPurgeAllRawAudio,
            onToggleSimulateExceeded = onToggleSimulateExceeded,
            onShareReferralForCredits = onShareReferralForCredits,
            onSaveByokKey = onSaveByokKey,
            onToggleByokEnabled = onToggleByokEnabled,
            onClearByokKey = onClearByokKey,
            onToggleEcoLiteMode = onToggleEcoLiteMode,
            onClaimGraceCredits = onClaimGraceCredits,
            valueReceiptNotesCount = valueReceiptNotesCount,
            valueReceiptTasksCount = valueReceiptTasksCount,
            valueReceiptMinutes = valueReceiptMinutes
        )
    }
}

@Composable
fun PlansAndLimitsSheetContent(
    quotaState: QuotaState,
    storageSummary: AudioStorageSummary,
    onDismiss: () -> Unit,
    onAddQuickSettingsTile: () -> Unit,
    onImportAudioFile: () -> Unit,
    onSelectThemeMode: (AppThemeMode) -> Unit,
    onSelectTextSizeScale: (TextSizeScale) -> Unit = {},
    onToggleAutoFiling: (Boolean) -> Unit = {},
    onReplayWelcomeTour: () -> Unit = {},
    onToggleBiometricLock: (Boolean) -> Unit,
    onSelectAudioRetentionDays: (Int) -> Unit,
    onSelectOutputLanguage: (String) -> Unit,
    onSaveCustomGlossary: (String) -> Unit,
    onToggleDailyReminder: (Boolean) -> Unit,
    onSelectReminderTime: (Int, Int) -> Unit,
    onSendTestReminder: () -> Unit,
    onExportMarkdownVault: () -> Unit,
    onExportJsonBackup: () -> Unit,
    onRestoreJsonBackup: () -> Unit,
    onPurgeAllRawAudio: () -> Unit,
    onToggleSimulateExceeded: (Boolean) -> Unit,
    onShareReferralForCredits: () -> Unit,
    onSaveByokKey: (String) -> Unit,
    onToggleByokEnabled: (Boolean) -> Unit,
    onClearByokKey: () -> Unit,
    onToggleEcoLiteMode: (Boolean) -> Unit = {},
    onClaimGraceCredits: () -> Unit = {},
    valueReceiptNotesCount: Int = 0,
    valueReceiptTasksCount: Int = 0,
    valueReceiptMinutes: Int = 0,
    initialExpandAdvanced: Boolean = false,
    modifier: Modifier = Modifier
) {
    val apiKeyState = rememberTextFieldState()
    var glossaryInput by remember(quotaState.customGlossary) { mutableStateOf(quotaState.customGlossary) }
    var showPurgeConfirm by remember { mutableStateOf(false) }
    var showAdvancedOptions by remember { mutableStateOf(initialExpandAdvanced) }
    val biometricSupported = BiometricLockHelper.isSupportedOnApiLevel

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Settings & Usage",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("close_plans_sheet_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Close settings",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

            // Monthly Quota Meter + Personal Value Receipt + Eco Lite / Grace Recovery
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                val activeTier = AiModelConfig.resolveTier(
                    canUseCloudAi = quotaState.canUseBuiltInCloudAi,
                    ecoLiteMode = quotaState.ecoLiteMode,
                    isApproachingLimit = quotaState.isApproachingLimit
                )
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (quotaState.byokActive) "Own AI Key Active" else "Monthly Free AI Notes",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = if (quotaState.byokActive) {
                                    "Unlimited via your key"
                                } else {
                                    "${quotaState.resetCountdownLabel} · ${activeTier.label}"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (quotaState.byokActive) {
                                "Active"
                            } else {
                                "${quotaState.totalRemainingCredits} left"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (quotaState.isOutOfCredits) {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                MaterialTheme.colorScheme.secondary
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    val totalBudget = (quotaState.monthlyFreeLimit + quotaState.bonusGraceCredits + quotaState.bonusPackCredits)
                        .coerceAtLeast(1)
                    val progress = (quotaState.totalRemainingCredits.toFloat() / totalBudget.toFloat())
                        .coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { if (quotaState.byokActive) 1f else progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp)),
                        color = when {
                            quotaState.byokActive -> MaterialTheme.colorScheme.secondary
                            quotaState.isOutOfCredits -> MaterialTheme.colorScheme.tertiary
                            quotaState.isApproachingLimit -> MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                            else -> MaterialTheme.colorScheme.primary
                        },
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )

                    if (quotaState.bonusGraceCredits > 0 && !quotaState.byokActive) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "+${quotaState.bonusGraceCredits} grace AI notes active this month",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }

                    if (quotaState.bonusPackCredits > 0) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "+${quotaState.bonusPackCredits} bonus AI notes saved (never expire)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }

                    if (valueReceiptNotesCount > 0 || valueReceiptTasksCount > 0 || valueReceiptMinutes > 0) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.AutoAwesome,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Your Ramble Value",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = "$valueReceiptNotesCount notes · $valueReceiptTasksCount tasks · $valueReceiptMinutes min",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    if (!quotaState.byokActive) {
                        HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Bolt,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.secondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "Eco Lite AI Mode",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        text = "Faster, lighter AI to stretch your allowance 3× further.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Switch(
                                checked = quotaState.ecoLiteMode,
                                onCheckedChange = onToggleEcoLiteMode,
                                modifier = Modifier.testTag("eco_lite_switch")
                            )
                        }
                    }

                    if (quotaState.canClaimGraceCredits) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(
                            onClick = onClaimGraceCredits,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("claim_grace_credits_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CardGiftcard,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Claim +3 Free Grace AI Notes")
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Shield,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Recording, voice typing, and playback are always free.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Quick Settings Tile Setup
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.Bolt,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Quick Settings Capture Tile",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Record in 1 tap from your pull-down shade.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = onAddQuickSettingsTile,
                        modifier = Modifier.testTag("add_qs_tile_button")
                    ) {
                        Text("Add Tile")
                    }
                }
            }

            // Appearance Theme Picker
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Palette,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Appearance",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            AppThemeMode.entries.forEach { mode ->
                                val selected = quotaState.themeMode == mode
                                val shortLabel = when (mode) {
                                    AppThemeMode.SYSTEM -> "System"
                                    AppThemeMode.LIGHT -> "Light"
                                    AppThemeMode.DARK -> "Dark"
                                }
                                Surface(
                                    onClick = { onSelectThemeMode(mode) },
                                    shape = RoundedCornerShape(11.dp),
                                    color = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
                                    shadowElevation = if (selected) 2.dp else 0.dp,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("theme_mode_${mode.key}")
                                ) {
                                    Box(
                                        contentAlignment = Alignment.Center,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 9.dp)
                                    ) {
                                        Text(
                                            text = shortLabel,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.TextFields,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Reading Size",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        TextSizeScale.entries.forEach { size ->
                            FilterChip(
                                selected = quotaState.textSizeScale == size,
                                onClick = { onSelectTextSizeScale(size) },
                                label = { Text(size.label) },
                                modifier = Modifier.testTag("text_size_${size.key}")
                            )
                        }
                    }
                }
            }

            // Smart Auto-Filing & Welcome Guide
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FolderCopy,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Smart Auto-Filing",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = "Sort new notes into Work, Personal, or Ideas automatically.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = quotaState.autoFilingEnabled,
                            onCheckedChange = onToggleAutoFiling,
                            modifier = Modifier.testTag("auto_filing_switch")
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onReplayWelcomeTour()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("replay_welcome_tour_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Replay Welcome Tour")
                    }
                }
            }

            // Privacy Lock & Auto-Delete Audio Retention
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "App Lock (Fingerprint / PIN)",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = if (biometricSupported) {
                                        "Ask for fingerprint, face, or PIN when opening Ramble"
                                    } else {
                                        "Requires Android 10 (API 29) or higher"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = quotaState.biometricLockEnabled,
                            onCheckedChange = onToggleBiometricLock,
                            enabled = biometricSupported || quotaState.biometricLockEnabled,
                            modifier = Modifier.testTag("biometric_lock_switch")
                        )
                    }

                    HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))

                    Text(
                        text = "Auto-Clean Old Recordings",
                        style = MaterialTheme.typography.titleSmall
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Remove older audio files automatically while keeping all your text and tasks.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AudioRetentionPolicy.entries.forEach { policy ->
                            FilterChip(
                                selected = quotaState.audioRetentionPolicy == policy,
                                onClick = { onSelectAudioRetentionDays(policy.days) },
                                label = { Text(policy.label) },
                                modifier = Modifier.testTag("retention_days_${policy.days}")
                            )
                        }
                    }
                }
            }

            // Everyday Language Picker
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Filled.Translate,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Note Language",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Speak in any language and choose the language for your finished notes.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        QuotaState.OUTPUT_LANGUAGE_OPTIONS.forEach { lang ->
                            FilterChip(
                                selected = quotaState.outputLanguage == lang,
                                onClick = { onSelectOutputLanguage(lang) },
                                label = { Text(lang) },
                                modifier = Modifier.testTag("lang_chip_${lang.lowercase().replace(" ", "_")}")
                            )
                        }
                    }
                }
            }

            // Daily Reminder Notification for Open Tasks & Digest
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.NotificationsActive,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "Daily Reminder",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = if (quotaState.dailyReminderEnabled) {
                                        "Scheduled daily at ${quotaState.dailyReminderTimeLabel}"
                                    } else {
                                        "A quick daily reminder for open tasks and your summary."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = quotaState.dailyReminderEnabled,
                            onCheckedChange = onToggleDailyReminder,
                            modifier = Modifier.testTag("daily_reminder_switch")
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        QuotaState.REMINDER_TIME_PRESETS.forEach { preset ->
                            val isSelected = quotaState.dailyReminderHour == preset.hour &&
                                quotaState.dailyReminderMinute == preset.minute
                            FilterChip(
                                selected = isSelected,
                                onClick = { onSelectReminderTime(preset.hour, preset.minute) },
                                label = { Text(preset.label) },
                                modifier = Modifier.testTag("reminder_time_${preset.hour}_${preset.minute}")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onSendTestReminder,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("test_reminder_button")
                    ) {
                        Text("Send Test Reminder Now")
                    }
                }
            }

            // Markdown Vault Export, Import Audio & Storage Manager
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Backups & Storage",
                            style = MaterialTheme.typography.titleMedium
                        )
                        val formattedSize = if (storageSummary.totalAudioBytes >= 1024L * 1024L) {
                            "%.1f MB".format(storageSummary.totalAudioBytes / (1024f * 1024f))
                        } else {
                            "${storageSummary.totalAudioBytes / 1024L} KB"
                        }
                        Text(
                            text = "${storageSummary.audioFileCount} clips · $formattedSize",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Keep all ${storageSummary.notesCount} notes, tasks, and workspaces safe across phones. You can also export your notes or clear old audio to save space.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = onExportJsonBackup,
                            enabled = storageSummary.notesCount > 0,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_json_backup_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CloudDownload,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Save Backup")
                        }
                        OutlinedButton(
                            onClick = onRestoreJsonBackup,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("restore_json_backup_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Restore,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Restore")
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onExportMarkdownVault,
                            enabled = storageSummary.notesCount > 0,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_markdown_vault_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.FileDownload,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Export Notes")
                        }
                        OutlinedButton(
                            onClick = { showPurgeConfirm = true },
                            enabled = storageSummary.audioFileCount > 0,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("purge_audio_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.CleaningServices,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Clean Audio")
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            onDismiss()
                            onImportAudioFile()
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_import_audio_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.AudioFile,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Import a Voice Memo")
                    }
                }
            }

            // Referral Credit Boost
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.CardGiftcard,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Share Ramble (+10 AI Notes)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = if (quotaState.referralClaimed) {
                                "Bonus claimed! Thank you for sharing."
                            } else {
                                "Invite a friend to earn 10 bonus AI notes that never expire."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    if (quotaState.referralClaimed) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "Referral claimed",
                            tint = MaterialTheme.colorScheme.secondary
                        )
                    } else {
                        Button(
                            onClick = onShareReferralForCredits,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary
                            ),
                            modifier = Modifier.testTag("claim_referral_button")
                        ) {
                            Text("Share")
                        }
                    }
                }
            }

            // Collapsible Advanced Options (Power-user tools kept tidy for everyday users)
            Surface(
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showAdvancedOptions = !showAdvancedOptions }
                        .padding(16.dp)
                        .testTag("toggle_advanced_options"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Tune,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "Advanced Options",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = "Own AI key, custom vocabulary, plans & preview mode",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        imageVector = if (showAdvancedOptions) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                        contentDescription = if (showAdvancedOptions) "Collapse advanced options" else "Expand advanced options",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            AnimatedVisibility(visible = showAdvancedOptions) {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    // Custom Names & Vocabulary
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "Custom Names & Vocabulary",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Add exact spellings for names, places, or brand words so notes get them right.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            OutlinedTextField(
                                value = glossaryInput,
                                onValueChange = { glossaryInput = it },
                                label = { Text("Custom words (comma-separated)") },
                                placeholder = { Text("e.g., Tuyen, Soloprono, Acme Corp") },
                                minLines = 2,
                                maxLines = 3,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("glossary_input")
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (quotaState.glossaryTerms.isEmpty()) {
                                        "No custom words saved yet"
                                    } else {
                                        "${quotaState.glossaryTerms.size} words saved"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Button(
                                    onClick = { onSaveCustomGlossary(glossaryInput) },
                                    enabled = glossaryInput.trim() != quotaState.customGlossary.trim(),
                                    modifier = Modifier.testTag("save_glossary_button")
                                ) {
                                    Text("Save Words")
                                }
                            }
                        }
                    }

                    // Own AI Key (BYOK) Section
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Filled.Key,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Use Your Own AI Key",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                }
                                if (quotaState.hasByokKey) {
                                    Switch(
                                        checked = quotaState.byokEnabled,
                                        onCheckedChange = onToggleByokEnabled,
                                        modifier = Modifier.testTag("byok_toggle")
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Optional for power users. Paste your own API key to bypass monthly limits. Stored securely on your phone.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Spacer(modifier = Modifier.height(10.dp))

                            if (quotaState.hasByokKey) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Key saved securely on phone",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                    TextButton(
                                        onClick = onClearByokKey,
                                        modifier = Modifier.testTag("clear_byok_button")
                                    ) {
                                        Text("Remove Key")
                                    }
                                }
                            } else {
                                OutlinedSecureTextField(
                                    state = apiKeyState,
                                    label = { Text("API Key") },
                                    placeholder = { Text("AIza…") },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("byok_key_input")
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                OutlinedButton(
                                    onClick = {
                                        val keyText = apiKeyState.text.toString()
                                        if (keyText.isNotBlank()) {
                                            onSaveByokKey(keyText)
                                            apiKeyState.clearText()
                                        }
                                    },
                                    enabled = apiKeyState.text.isNotBlank(),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("save_byok_button")
                                ) {
                                    Text("Save & Enable Key")
                                }
                            }
                        }
                    }

                    // Tier Overview
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.AutoAwesome,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Upgrade Options",
                                    style = MaterialTheme.typography.titleMedium
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            TierSummaryRow("Pro Monthly", "$4.99 / mo", "Unlimited AI notes + instant re-formats")
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 8.dp),
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                            TierSummaryRow("Pro Annual", "$39 / yr", "Save 35% with faster processing")
                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 8.dp),
                                color = MaterialTheme.colorScheme.outlineVariant
                            )
                            TierSummaryRow("Minute Pack", "$2.99 once", "120 AI minutes • Never expires")
                        }
                    }

                    // Limit Simulator Toggle
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.45f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Preview \"Free Limit\" Mode",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Text(
                                    text = "See how recording and offline saving work when monthly AI notes run out.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Switch(
                                checked = quotaState.simulateFreeTierExceeded,
                                onCheckedChange = onToggleSimulateExceeded,
                                modifier = Modifier.testTag("simulate_quota_toggle")
                            )
                        }
                    }
                }
            }
        }

    if (showPurgeConfirm) {
        AlertDialog(
            onDismissRequest = { showPurgeConfirm = false },
            title = { Text("Clean up old recordings?") },
            text = {
                Text("This permanently deletes ${storageSummary.audioFileCount} saved recordings to free up space. All your titles, transcripts, summaries, and tasks stay safe.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPurgeConfirm = false
                        onPurgeAllRawAudio()
                    },
                    modifier = Modifier.testTag("confirm_purge_audio_button")
                ) {
                    Text("Clean Audio")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPurgeConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun TierSummaryRow(name: String, price: String, detail: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = name, style = MaterialTheme.typography.titleSmall)
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = price,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary
        )
    }
}
