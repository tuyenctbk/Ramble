package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.StarRate
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.engagement.SuggestionType

@Composable
fun EngagementSuggestionDialog(
    type: SuggestionType,
    versionLabel: String = "",
    onAccept: () -> Unit,
    onLater: () -> Unit,
    onDontAskAgain: () -> Unit
) {
    val icon = when (type) {
        SuggestionType.UPDATE -> Icons.Filled.SystemUpdate
        SuggestionType.RATE -> Icons.Filled.StarRate
        SuggestionType.SHARE -> Icons.Filled.Share
    }
    val titleRes = when (type) {
        SuggestionType.UPDATE -> R.string.suggest_update_title
        SuggestionType.RATE -> R.string.suggest_rate_title
        SuggestionType.SHARE -> R.string.suggest_share_title
    }
    val bodyText = when (type) {
        SuggestionType.UPDATE -> if (versionLabel.isNotBlank()) {
            stringResource(R.string.suggest_update_body_ver, versionLabel)
        } else {
            stringResource(R.string.suggest_update_body)
        }
        SuggestionType.RATE -> stringResource(R.string.suggest_rate_body)
        SuggestionType.SHARE -> stringResource(R.string.suggest_share_body)
    }
    val primaryLabelRes = when (type) {
        SuggestionType.UPDATE -> R.string.suggest_update_cta
        SuggestionType.RATE -> R.string.suggest_rate_cta
        SuggestionType.SHARE -> R.string.suggest_share_cta
    }

    AlertDialog(
        onDismissRequest = onLater,
        icon = {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.size(52.dp)
            ) {
                androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp)
                    )
                }
            }
        },
        title = {
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = bodyText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center
                ) {
                    TextButton(
                        onClick = onDontAskAgain,
                        modifier = Modifier.testTag("suggestion_dont_ask_button")
                    ) {
                        Text(
                            text = stringResource(R.string.suggest_dont_ask),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onAccept,
                modifier = Modifier.testTag("suggestion_accept_button")
            ) {
                Text(stringResource(primaryLabelRes))
            }
        },
        dismissButton = {
            TextButton(
                onClick = onLater,
                modifier = Modifier.testTag("suggestion_later_button")
            ) {
                Text(stringResource(R.string.suggest_later))
            }
        },
        modifier = Modifier.testTag("engagement_suggestion_dialog")
    )
}
