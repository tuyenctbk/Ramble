package com.example.ui.components

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.CustomOutputMode
import com.example.data.local.OutputMode

@Composable
fun TypedRambleDialog(
    initialMode: OutputMode,
    initialCustomModeId: String?,
    customModes: List<CustomOutputMode>,
    onDismiss: () -> Unit,
    onImportAudioFile: () -> Unit,
    onSubmit: (String, OutputMode, CustomOutputMode?) -> Unit
) {
    var text by remember { mutableStateOf("") }
    var chosenMode by remember { mutableStateOf(initialMode) }
    var chosenCustomModeId by remember { mutableStateOf(initialCustomModeId) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.typed_dialog_title),
                style = MaterialTheme.typography.headlineMedium
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .imePadding()
            ) {
                Text(
                    text = stringResource(R.string.typed_dialog_body),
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
                    OutputMode.entries.forEach { mode ->
                        FilterChip(
                            selected = chosenCustomModeId == null && mode == chosenMode,
                            onClick = {
                                chosenMode = mode
                                chosenCustomModeId = null
                            },
                            label = { Text(mode.label) }
                        )
                    }
                    customModes.forEach { custom ->
                        FilterChip(
                            selected = chosenCustomModeId == custom.id,
                            onClick = { chosenCustomModeId = custom.id },
                            label = { Text(custom.name) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = {
                        Text(stringResource(R.string.typed_dialog_hint))
                    },
                    minLines = 4,
                    maxLines = 7,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("typed_ramble_input")
                )

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onImportAudioFile()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("import_audio_file_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.AudioFile,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.typed_dialog_import))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val activeCustom = customModes.firstOrNull { it.id == chosenCustomModeId }
                    onSubmit(text, chosenMode, activeCustom)
                },
                enabled = text.isNotBlank(),
                modifier = Modifier.testTag("submit_typed_ramble_button")
            ) {
                Text(stringResource(R.string.typed_dialog_submit))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_cancel))
            }
        }
    )
}
