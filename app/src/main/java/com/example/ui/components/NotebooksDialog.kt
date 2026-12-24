package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.CustomOutputMode
import com.example.data.local.NotebookColor
import com.example.data.local.OutputMode
import com.example.data.local.RambleNotebook

@Composable
fun notebookAccentColor(color: NotebookColor): Color {
    val scheme = MaterialTheme.colorScheme
    val isDark = scheme.background.luminance() < 0.5f
    return when (color) {
        NotebookColor.TERRACOTTA -> scheme.primary
        NotebookColor.FOREST -> scheme.secondary
        NotebookColor.COBALT -> if (isDark) Color(0xFF7EB4F5) else Color(0xFF235CA8)
        NotebookColor.AMBER -> if (isDark) Color(0xFFF3B76B) else Color(0xFF9E570B)
        NotebookColor.PLUM -> if (isDark) Color(0xFFCFA0E8) else Color(0xFF6B3A8A)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NotebooksDialog(
    notebooks: List<RambleNotebook>,
    activeNotebookId: String?,
    notebookCounts: Map<String, Int>,
    totalActiveNotes: Int,
    customModes: List<CustomOutputMode>,
    onDismiss: () -> Unit,
    onSelectNotebook: (String?) -> Unit,
    onCreateNotebook: (String, OutputMode, String?, NotebookColor) -> Unit,
    onDeleteNotebook: (String) -> Unit
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )
    var newName by remember { mutableStateOf("") }
    var selectedColor by remember { mutableStateOf(NotebookColor.TERRACOTTA) }
    var selectedDefaultMode by remember { mutableStateOf(OutputMode.BULLETS) }
    var selectedCustomModeId by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Filled.FolderOpen,
                            contentDescription = "Workspaces",
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Notebooks & Workspaces",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Switch context and auto-pick your preferred Output Mode",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_notebooks_sheet_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Close workspaces",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // All Workspaces row
            WorkspaceRowCard(
                title = "All Workspaces",
                subtitle = "View every active note across your library",
                count = totalActiveNotes,
                dotColor = MaterialTheme.colorScheme.outline,
                isSelected = activeNotebookId == null,
                canDelete = false,
                testTag = "notebook_row_all",
                onClick = {
                    onSelectNotebook(null)
                    onDismiss()
                },
                onDelete = null
            )

            // Notebook rows
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                notebooks.forEach { notebook ->
                    val customModeName = notebook.defaultCustomModeId?.let { id ->
                        customModes.firstOrNull { it.id == id }?.name
                    }
                    val modeLabel = customModeName ?: notebook.defaultMode.label
                    WorkspaceRowCard(
                        title = notebook.name,
                        subtitle = "Default mode: $modeLabel",
                        count = notebookCounts[notebook.id] ?: 0,
                        dotColor = notebookAccentColor(notebook.color),
                        isSelected = activeNotebookId == notebook.id,
                        canDelete = notebooks.size > 1,
                        testTag = "notebook_row_${notebook.id}",
                        onClick = {
                            onSelectNotebook(notebook.id)
                            onDismiss()
                        },
                        onDelete = { onDeleteNotebook(notebook.id) }
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            // Create New Workspace section
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Create New Workspace",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )

                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("new_notebook_name_input"),
                        label = { Text("Workspace name") },
                        placeholder = { Text("e.g. Client Calls, Book Notes, Fitness") },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp)
                    )

                    Text(
                        text = "Accent color",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NotebookColor.entries.forEach { color ->
                            val isSelected = selectedColor == color
                            val accent = notebookAccentColor(color)
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedColor = color },
                                modifier = Modifier.testTag("notebook_color_${color.key}"),
                                label = { Text(color.label) },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(accent)
                                    )
                                }
                            )
                        }
                    }

                    Text(
                        text = "Default output mode",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutputMode.entries.forEach { mode ->
                            FilterChip(
                                selected = selectedCustomModeId == null && selectedDefaultMode == mode,
                                onClick = {
                                    selectedDefaultMode = mode
                                    selectedCustomModeId = null
                                },
                                modifier = Modifier.testTag("notebook_mode_${mode.key}"),
                                label = { Text(mode.label) }
                            )
                        }
                        customModes.forEach { custom ->
                            FilterChip(
                                selected = selectedCustomModeId == custom.id,
                                onClick = { selectedCustomModeId = custom.id },
                                modifier = Modifier.testTag("notebook_custom_mode_${custom.id}"),
                                label = { Text(custom.name) }
                            )
                        }
                    }

                    Button(
                        onClick = {
                            val trimmed = newName.trim()
                            if (trimmed.isNotBlank()) {
                                onCreateNotebook(
                                    trimmed,
                                    selectedDefaultMode,
                                    selectedCustomModeId,
                                    selectedColor
                                )
                                newName = ""
                            }
                        },
                        enabled = newName.trim().isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("create_notebook_button"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Create Workspace")
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkspaceRowCard(
    title: String,
    subtitle: String,
    count: Int,
    dotColor: Color,
    isSelected: Boolean,
    canDelete: Boolean,
    testTag: String,
    onClick: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val containerColor = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }
    val borderColor = if (isSelected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(14.dp)
                    .clip(CircleShape)
                    .background(dotColor)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Layers,
                        contentDescription = null,
                        modifier = Modifier.size(12.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "$count",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (isSelected) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = "Active workspace",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
            }
            if (canDelete && onDelete != null) {
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.testTag("${testTag}_delete")
                ) {
                    Icon(
                        imageVector = Icons.Filled.DeleteOutline,
                        contentDescription = "Delete $title workspace",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
