package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.actions.QuoteCardRenderer
import com.example.actions.QuoteCardStyle
import com.example.data.local.RambleNoteEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuoteCardSheet(
    note: RambleNoteEntity,
    onDismiss: () -> Unit,
    onShareImage: suspend (Bitmap, String) -> Unit,
    onSavePng: (Bitmap, RambleNoteEntity) -> Unit
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        QuoteCardSheetContent(
            note = note,
            onDismiss = onDismiss,
            onShareImage = onShareImage,
            onSavePng = onSavePng
        )
    }
}

@Composable
fun QuoteCardSheetContent(
    note: RambleNoteEntity,
    onDismiss: () -> Unit,
    onShareImage: suspend (Bitmap, String) -> Unit,
    onSavePng: (Bitmap, RambleNoteEntity) -> Unit,
    initialStyle: QuoteCardStyle = QuoteCardStyle.WARM_PAPER,
    modifier: Modifier = Modifier
) {
    val coroutineScope = rememberCoroutineScope()
    val tags = remember(note.tagsJson) { note.parseTags() }
    val hasSocialPost = !note.socialPost.isNullOrBlank()

    var selectedStyle by remember(note.id) { mutableStateOf(initialStyle) }
    var quoteText by remember(note.id) {
        mutableStateOf(QuoteCardRenderer.pickDefaultQuoteText(note))
    }
    var isExporting by remember { mutableStateOf(false) }

    val previewBitmap by produceState<Bitmap?>(
        initialValue = null,
        key1 = note.id,
        key2 = selectedStyle,
        key3 = quoteText
    ) {
        if (value != null) {
            delay(160L)
        }
        value = withContext(Dispatchers.Default) {
            QuoteCardRenderer.renderQuoteCardBitmap(
                title = note.title,
                quoteText = quoteText,
                tags = tags,
                createdAtMillis = note.createdAt,
                style = selectedStyle,
                widthPx = 540,
                heightPx = 675
            )
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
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
                        imageVector = Icons.Filled.FormatQuote,
                        contentDescription = "Quote Card Studio",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Visual Quote Card",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Turn any insight into a crisp 4:5 shareable image",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("close_quote_card_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Close quote card studio",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Live Card Preview
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                shadowElevation = 4.dp,
                modifier = Modifier
                    .widthIn(max = 280.dp)
                    .fillMaxWidth()
                    .aspectRatio(4f / 5f)
            ) {
                val bmp = previewBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Quote card preview for ${note.title}",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                    )
                } else {
                    Box(contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                    }
                }
            }
        }

        // Style Switcher
        Text(
            text = "Card theme",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            QuoteCardStyle.entries.forEach { style ->
                FilterChip(
                    selected = selectedStyle == style,
                    onClick = { selectedStyle = style },
                    modifier = Modifier.testTag("quote_style_${style.key}"),
                    label = { Text(style.label) }
                )
            }
        }

        // Quick snippet presets
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (hasSocialPost) {
                AssistChip(
                    onClick = { quoteText = note.socialPost.orEmpty().trim().take(300) },
                    modifier = Modifier.testTag("quote_snippet_social"),
                    label = { Text("Social Post") }
                )
            }
            AssistChip(
                onClick = { quoteText = QuoteCardRenderer.pickTopTakeawaySnippet(note) },
                modifier = Modifier.testTag("quote_snippet_takeaway"),
                label = { Text("Top Takeaway") }
            )
            AssistChip(
                onClick = { quoteText = QuoteCardRenderer.pickSummarySnippet(note) },
                modifier = Modifier.testTag("quote_snippet_summary"),
                label = { Text("Summary") }
            )
        }

        OutlinedTextField(
            value = quoteText,
            onValueChange = { if (it.length <= 320) quoteText = it },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("quote_card_text_input"),
            label = { Text("Quote text") },
            supportingText = { Text("${quoteText.length} / 320 characters") },
            minLines = 3,
            maxLines = 5,
            shape = RoundedCornerShape(14.dp)
        )

        // Share & Save Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                onClick = {
                    if (isExporting) return@OutlinedButton
                    isExporting = true
                    coroutineScope.launch {
                        try {
                            val hiRes = withContext(Dispatchers.Default) {
                                QuoteCardRenderer.renderQuoteCardBitmap(
                                    title = note.title,
                                    quoteText = quoteText,
                                    tags = tags,
                                    createdAtMillis = note.createdAt,
                                    style = selectedStyle,
                                    widthPx = 1080,
                                    heightPx = 1350
                                )
                            }
                            onSavePng(hiRes, note)
                        } finally {
                            isExporting = false
                        }
                    }
                },
                enabled = !isExporting && quoteText.isNotBlank(),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("save_quote_png_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Download,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Save PNG")
            }

            Button(
                onClick = {
                    if (isExporting) return@Button
                    isExporting = true
                    coroutineScope.launch {
                        try {
                            val hiRes = withContext(Dispatchers.Default) {
                                QuoteCardRenderer.renderQuoteCardBitmap(
                                    title = note.title,
                                    quoteText = quoteText,
                                    tags = tags,
                                    createdAtMillis = note.createdAt,
                                    style = selectedStyle,
                                    widthPx = 1080,
                                    heightPx = 1350
                                )
                            }
                            onShareImage(hiRes, note.title)
                        } finally {
                            isExporting = false
                        }
                    }
                },
                enabled = !isExporting && quoteText.isNotBlank(),
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("share_quote_card_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.Share,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Share Card")
            }
        }
    }
}
