package com.example.actions

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.example.data.local.RambleNoteEntity
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class QuoteCardStyle(val key: String, val label: String) {
    WARM_PAPER("warm_paper", "Warm Paper"),
    OBSIDIAN_INK("obsidian_ink", "Obsidian Ink"),
    SAGE_BOTANICAL("sage_botanical", "Sage Botanical"),
    SUNSET_TERRACOTTA("sunset_terracotta", "Terracotta");

    companion object {
        fun fromKey(key: String?): QuoteCardStyle =
            entries.firstOrNull { it.key == key } ?: WARM_PAPER
    }
}

private data class QuoteCardPalette(
    val bgTop: Int,
    val bgBottom: Int,
    val cardBg: Int,
    val cardBorder: Int,
    val accent: Int,
    val titleColor: Int,
    val quoteColor: Int,
    val mutedColor: Int,
    val pillBg: Int,
    val pillText: Int,
    val quoteMarkColor: Int
)

private fun paletteFor(style: QuoteCardStyle): QuoteCardPalette = when (style) {
    QuoteCardStyle.WARM_PAPER -> QuoteCardPalette(
        bgTop = Color.parseColor("#FBF8F3"),
        bgBottom = Color.parseColor("#EFE5D6"),
        cardBg = Color.parseColor("#FFFDF9"),
        cardBorder = Color.parseColor("#E3D5C1"),
        accent = Color.parseColor("#C8553D"),
        titleColor = Color.parseColor("#2A221C"),
        quoteColor = Color.parseColor("#1E1814"),
        mutedColor = Color.parseColor("#75685C"),
        pillBg = Color.parseColor("#F5E7DD"),
        pillText = Color.parseColor("#9B3B27"),
        quoteMarkColor = Color.parseColor("#E8C4B8")
    )
    QuoteCardStyle.OBSIDIAN_INK -> QuoteCardPalette(
        bgTop = Color.parseColor("#141519"),
        bgBottom = Color.parseColor("#22252F"),
        cardBg = Color.parseColor("#1B1D24"),
        cardBorder = Color.parseColor("#323645"),
        accent = Color.parseColor("#F08A5D"),
        titleColor = Color.parseColor("#F4EFEA"),
        quoteColor = Color.parseColor("#FFFFFF"),
        mutedColor = Color.parseColor("#9EA3B5"),
        pillBg = Color.parseColor("#2A2D3A"),
        pillText = Color.parseColor("#F4B393"),
        quoteMarkColor = Color.parseColor("#38323A")
    )
    QuoteCardStyle.SAGE_BOTANICAL -> QuoteCardPalette(
        bgTop = Color.parseColor("#EEF4EE"),
        bgBottom = Color.parseColor("#D8E6DA"),
        cardBg = Color.parseColor("#F9FCF9"),
        cardBorder = Color.parseColor("#C2D6C5"),
        accent = Color.parseColor("#2F6D4F"),
        titleColor = Color.parseColor("#182E23"),
        quoteColor = Color.parseColor("#11241B"),
        mutedColor = Color.parseColor("#546E60"),
        pillBg = Color.parseColor("#DFF0E3"),
        pillText = Color.parseColor("#21523A"),
        quoteMarkColor = Color.parseColor("#C4DFC9")
    )
    QuoteCardStyle.SUNSET_TERRACOTTA -> QuoteCardPalette(
        bgTop = Color.parseColor("#C8553D"),
        bgBottom = Color.parseColor("#8A2E23"),
        cardBg = Color.parseColor("#231413"),
        cardBorder = Color.parseColor("#5C2D27"),
        accent = Color.parseColor("#F4B393"),
        titleColor = Color.parseColor("#FDEEE7"),
        quoteColor = Color.parseColor("#FFFFFF"),
        mutedColor = Color.parseColor("#D9B5A8"),
        pillBg = Color.parseColor("#47211D"),
        pillText = Color.parseColor("#FCD3C1"),
        quoteMarkColor = Color.parseColor("#4D2722")
    )
}

object QuoteCardRenderer {

    fun pickDefaultQuoteText(note: RambleNoteEntity): String {
        val social = note.socialPost?.trim().orEmpty()
        if (social.isNotBlank()) return social.take(300)

        val bullets = note.parseBullets()
        if (bullets.isNotEmpty()) {
            return bullets.take(2).joinToString(" ").trim().take(300)
        }

        val body = note.formattedBody.ifBlank { note.rawTranscript }
            .replace(Regex("\\s+"), " ")
            .trim()
        return if (body.length > 280) "${body.take(277).trimEnd()}…" else body.ifBlank { note.title }
    }

    fun pickTopTakeawaySnippet(note: RambleNoteEntity): String {
        val bullets = note.parseBullets()
        if (bullets.isNotEmpty()) return bullets.first().trim().take(280)
        val tasks = note.parseTasks()
        if (tasks.isNotEmpty()) return tasks.first().trim().take(280)
        return pickDefaultQuoteText(note)
    }

    fun pickSummarySnippet(note: RambleNoteEntity): String {
        val body = note.formattedBody.ifBlank { note.rawTranscript }
            .replace(Regex("\\s+"), " ")
            .trim()
        return if (body.length > 280) "${body.take(277).trimEnd()}…" else body.ifBlank { note.title }
    }

    fun renderQuoteCardBitmap(
        title: String,
        quoteText: String,
        tags: List<String>,
        createdAtMillis: Long,
        style: QuoteCardStyle,
        widthPx: Int = 1080,
        heightPx: Int = 1350
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val palette = paletteFor(style)
        val scale = widthPx / 1080f

        // 1. Background gradient
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f,
                0f,
                widthPx.toFloat(),
                heightPx.toFloat(),
                palette.bgTop,
                palette.bgBottom,
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRect(0f, 0f, widthPx.toFloat(), heightPx.toFloat(), bgPaint)

        // Subtle decorative circles
        val decorPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.accent
            alpha = 24
        }
        canvas.drawCircle(widthPx * 0.90f, heightPx * 0.12f, 220f * scale, decorPaint)
        canvas.drawCircle(widthPx * 0.10f, heightPx * 0.90f, 260f * scale, decorPaint)

        // 2. Editorial Inner Frame
        val outerMargin = 68f * scale
        val frameRect = RectF(
            outerMargin,
            outerMargin,
            widthPx - outerMargin,
            heightPx - outerMargin
        )
        val cornerRadius = 48f * scale

        val frameBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.cardBg
            this.style = Paint.Style.FILL
        }
        canvas.drawRoundRect(frameRect, cornerRadius, cornerRadius, frameBgPaint)

        val frameBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.cardBorder
            this.style = Paint.Style.STROKE
            strokeWidth = 3f * scale
        }
        canvas.drawRoundRect(frameRect, cornerRadius, cornerRadius, frameBorderPaint)

        val innerPadding = 84f * scale
        val contentLeft = frameRect.left + innerPadding
        val contentWidth = (frameRect.width() - innerPadding * 2f).toInt().coerceAtLeast(100)

        // 3. Top Header Row (Accent Bar + Date)
        val accentBarRect = RectF(
            contentLeft,
            frameRect.top + 74f * scale,
            contentLeft + 76f * scale,
            frameRect.top + 84f * scale
        )
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.accent
        }
        canvas.drawRoundRect(accentBarRect, 6f * scale, 6f * scale, accentPaint)

        val dateFormatter = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
        val dateText = dateFormatter.format(Date(createdAtMillis)).uppercase(Locale.getDefault())
        val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.mutedColor
            textSize = 26f * scale
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.12f
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(
            dateText,
            frameRect.right - innerPadding,
            frameRect.top + 88f * scale,
            datePaint
        )

        // 4. Oversized decorative opening quote mark
        val quoteMarkPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.quoteMarkColor
            textSize = 220f * scale
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }
        canvas.drawText("“", contentLeft - 14f * scale, frameRect.top + 286f * scale, quoteMarkPaint)

        // 5. Quote body text (auto-shrunk so it never collides with footer)
        val cleanQuote = quoteText.trim().ifBlank { title.trim().ifBlank { "Captured with Ramble" } }
        var quoteSize = when {
            cleanQuote.length <= 95 -> 60f
            cleanQuote.length <= 170 -> 50f
            cleanQuote.length <= 240 -> 42f
            else -> 36f
        }
        val quoteTopY = frameRect.top + 290f * scale
        val footerAreaTop = frameRect.bottom - 310f * scale
        val maxQuoteHeight = (footerAreaTop - quoteTopY - 28f * scale).coerceAtLeast(120f * scale)
        val quotePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.quoteColor
            textSize = quoteSize * scale
            typeface = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        }
        var quoteLayout = StaticLayout.Builder
            .obtain(cleanQuote, 0, cleanQuote.length, quotePaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(14f * scale, 1.15f)
            .setMaxLines(9)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()
        while (quoteLayout.height > maxQuoteHeight && quoteSize > 26f) {
            quoteSize -= 3f
            quotePaint.textSize = quoteSize * scale
            quoteLayout = StaticLayout.Builder
                .obtain(cleanQuote, 0, cleanQuote.length, quotePaint, contentWidth)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(10f * scale, 1.12f)
                .setMaxLines(10)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build()
        }

        canvas.save()
        canvas.translate(contentLeft, quoteTopY)
        quoteLayout.draw(canvas)
        canvas.restore()

        // 6. Divider + Note Title + Tags near bottom

        val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.cardBorder
            strokeWidth = 2.5f * scale
        }
        canvas.drawLine(
            contentLeft,
            footerAreaTop,
            frameRect.right - innerPadding,
            footerAreaTop,
            dividerPaint
        )

        val cleanTitle = title.trim().ifBlank { "Voice Note" }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.titleColor
            textSize = 34f * scale
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val titleLayout = StaticLayout.Builder
            .obtain(cleanTitle, 0, cleanTitle.length, titlePaint, contentWidth)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(2)
            .setEllipsize(TextUtils.TruncateAt.END)
            .build()

        canvas.save()
        canvas.translate(contentLeft, footerAreaTop + 28f * scale)
        titleLayout.draw(canvas)
        canvas.restore()

        // Tags row
        val visibleTags = tags.take(3)
        if (visibleTags.isNotEmpty()) {
            var tagX = contentLeft
            val tagY = footerAreaTop + 126f * scale
            val tagTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.pillText
                textSize = 24f * scale
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val pillBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = palette.pillBg
            }
            val pillPadH = 22f * scale
            val pillHeight = 46f * scale

            for (rawTag in visibleTags) {
                val label = "#${rawTag.trim().removePrefix("#")}"
                val textWidth = tagTextPaint.measureText(label)
                val pillWidth = textWidth + pillPadH * 2f
                if (tagX + pillWidth > frameRect.right - innerPadding) break

                val pillRect = RectF(tagX, tagY, tagX + pillWidth, tagY + pillHeight)
                canvas.drawRoundRect(pillRect, pillHeight / 2f, pillHeight / 2f, pillBgPaint)
                canvas.drawText(
                    label,
                    tagX + pillPadH,
                    tagY + pillHeight * 0.68f,
                    tagTextPaint
                )
                tagX += pillWidth + 14f * scale
            }
        }

        // 7. Editorial Footer Brand Stamp
        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.mutedColor
            textSize = 22f * scale
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.16f
        }
        canvas.drawText(
            "RAMBLE  ·  VOICE TO ACTION",
            contentLeft,
            frameRect.bottom - 52f * scale,
            brandPaint
        )

        val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.accent
        }
        canvas.drawCircle(
            frameRect.right - innerPadding - 10f * scale,
            frameRect.bottom - 60f * scale,
            10f * scale,
            dotPaint
        )

        return bitmap
    }

    suspend fun shareQuoteCardImage(context: Context, bitmap: Bitmap, title: String): Boolean {
        val uri = withContext(Dispatchers.IO) {
            runCatching {
                val cacheFolder = File(context.cacheDir, "quote_cards").apply { mkdirs() }
                // Prune older temp quote cards so cache stays tidy
                cacheFolder.listFiles()?.sortedByDescending { it.lastModified() }?.drop(5)?.forEach {
                    try { it.delete() } catch (_: Exception) { }
                }
                val outFile = File(cacheFolder, "ramble_quote_${System.currentTimeMillis()}.png")
                FileOutputStream(outFile).use { stream ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                }
                FileProvider.getUriForFile(
                    context,
                    "${context.packageName}.fileprovider",
                    outFile
                )
            }.getOrNull()
        } ?: return false

        return withContext(Dispatchers.Main.immediate) {
            runCatching {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, title.ifBlank { "Ramble Quote Card" })
                    clipData = ClipData.newRawUri("Ramble Quote Card", uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                val chooser = Intent.createChooser(shareIntent, "Share Quote Card").apply {
                    if (context !is android.app.Activity) {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                }
                context.startActivity(chooser)
                true
            }.getOrDefault(false)
        }
    }

    fun writeQuoteCardPngToUri(context: Context, uri: Uri, bitmap: Bitmap): Boolean {
        return try {
            context.contentResolver.openOutputStream(uri, "wt")?.use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
            } ?: false
        } catch (_: Exception) {
            false
        }
    }

    fun suggestQuotePngFilename(note: RambleNoteEntity): String {
        val slug = note.title
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(36)
            .ifBlank { "ramble-quote" }
        return "$slug-quote-card.png"
    }
}
