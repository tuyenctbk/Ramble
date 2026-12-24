package com.example.actions

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.exifinterface.media.ExifInterface
import com.example.audio.RecordingForegroundService
import com.example.data.local.RambleNoteEntity
import com.example.data.local.TaskPriority
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object NotePdfExporter {

    private const val PAGE_WIDTH = 595 // A4 points (72 dpi)
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_X = 48f
    private const val MARGIN_TOP = 52f
    private const val MARGIN_BOTTOM = 52f
    private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN_X * 2).toInt()

    private val inkPrimary = Color.parseColor("#18191B")
    private val inkSecondary = Color.parseColor("#545A63")
    private val inkMuted = Color.parseColor("#7A818B")
    private val accentCoral = Color.parseColor("#C84B31")
    private val dividerColor = Color.parseColor("#E3DFD7")
    private val surfaceTint = Color.parseColor("#F7F4EE")
    private val priorityHigh = Color.parseColor("#B42318")

    fun suggestPdfFilename(note: RambleNoteEntity): String {
        val clean = note.title
            .lowercase(Locale.US)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(48)
            .ifBlank { "ramble-note-${note.id}" }
        return "$clean.pdf"
    }

    fun writeNotePdfToUri(context: Context, uri: Uri, note: RambleNoteEntity): Boolean {
        val document = PdfDocument()
        val writer = PaginatedPdfWriter(document)
        try {
            writer.renderNote(note)
            context.contentResolver.openOutputStream(uri, "wt")?.use { out ->
                document.writeTo(out)
                out.flush()
            } ?: return false
            return true
        } catch (_: Exception) {
            return false
        } finally {
            try {
                writer.closeOpenPageSafely()
            } catch (_: Exception) {
            }
            document.close()
        }
    }

    private class PaginatedPdfWriter(private val document: PdfDocument) {
        private var pageNumber = 0
        private var currentPage: PdfDocument.Page? = null
        private var canvas: Canvas = Canvas()
        private var cursorY = MARGIN_TOP

        private val brandPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentCoral
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.14f
        }

        private val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkPrimary
            textSize = 22f
            typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
        }

        private val metaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkSecondary
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        private val sectionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentCoral
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.08f
        }

        private val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkPrimary
            textSize = 11.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        private val transcriptPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkSecondary
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.ITALIC)
        }

        private val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = inkMuted
            textSize = 9f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        private val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = dividerColor
            strokeWidth = 1f
        }

        private val accentBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentCoral
        }

        private val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = surfaceTint
        }

        fun renderNote(note: RambleNoteEntity) {
            startNewPage()

            // Editorial brand masthead
            canvas.drawRect(MARGIN_X, cursorY, MARGIN_X + 26f, cursorY + 3f, accentBarPaint)
            cursorY += 14f
            canvas.drawText("RAMBLE VOICE NOTE", MARGIN_X, cursorY, brandPaint)
            cursorY += 16f

            // Title
            drawWrappedText(note.title.ifBlank { "Untitled Ramble" }, titlePaint, lineSpacingMultiplier = 1.15f)
            cursorY += 8f

            // Metadata bar
            val dateFmt = SimpleDateFormat("EEEE, MMM d, yyyy • h:mm a", Locale.getDefault())
            val metaParts = buildList {
                add(dateFmt.format(Date(note.createdAt)))
                add("Mode: ${note.modeDisplayLabel}")
                if (note.durationMs > 0L) {
                    add("Audio: ${RecordingForegroundService.formatDuration(note.durationMs)}")
                }
            }
            drawWrappedText(metaParts.joinToString("   |   "), metaPaint, lineSpacingMultiplier = 1.25f)

            val tags = note.parseTags()
            if (tags.isNotEmpty()) {
                cursorY += 4f
                drawWrappedText(tags.joinToString("  ") { "#$it" }, metaPaint)
            }

            val bookmarks = note.parseBookmarksMs()
            if (bookmarks.isNotEmpty()) {
                cursorY += 4f
                val marks = bookmarks.joinToString("  •  ") {
                    "★ ${RecordingForegroundService.formatDuration(it)}"
                }
                drawWrappedText("Flagged moments: $marks", metaPaint)
            }

            cursorY += 10f
            drawDivider()
            cursorY += 14f

            // Main polished body
            if (note.formattedBody.isNotBlank()) {
                drawSectionHeading("SUMMARY")
                drawWrappedText(note.formattedBody.trim(), bodyPaint, lineSpacingMultiplier = 1.38f)
                cursorY += 14f
            }

            // Key takeaways
            val bullets = note.parseBullets()
            if (bullets.isNotEmpty()) {
                drawSectionHeading("KEY TAKEAWAYS")
                bullets.forEach { bullet ->
                    drawWrappedText("•  $bullet", bodyPaint, indentX = 6f, lineSpacingMultiplier = 1.32f)
                    cursorY += 4f
                }
                cursorY += 10f
            }

            // Action items with completion, priority, and due date
            val tasks = note.parseTasks()
            if (tasks.isNotEmpty()) {
                val checked = note.parseCheckedIndices()
                val taskMeta = note.parseTaskMetaMap()
                val validCheckedCount = checked.count { it in tasks.indices }
                drawSectionHeading("ACTION ITEMS ($validCheckedCount/${tasks.size} DONE)")
                tasks.forEachIndexed { index, task ->
                    val mark = if (index in checked) "[✓]" else "[  ]"
                    val meta = taskMeta[index]
                    val suffixParts = buildList {
                        if (meta != null && meta.priority != TaskPriority.MEDIUM) {
                            add("${meta.priority.label.uppercase(Locale.US)} PRIORITY")
                        }
                        if (meta != null && meta.dueHint.isNotBlank()) {
                            add("Due: ${meta.dueHint}")
                        }
                    }
                    val suffix = if (suffixParts.isNotEmpty()) "  (${suffixParts.joinToString(" • ")})" else ""
                    val paint = if (meta?.priority == TaskPriority.HIGH && index !in checked) {
                        TextPaint(bodyPaint).apply { color = priorityHigh }
                    } else {
                        bodyPaint
                    }
                    drawWrappedText("$mark  $task$suffix", paint, indentX = 4f, lineSpacingMultiplier = 1.32f)
                    cursorY += 5f
                }
                cursorY += 10f
            }

            // Ready actions (Calendar / Email / Social)
            val cal = note.parseCalendarAction()
            val email = note.parseEmailAction()
            val socialPost = note.socialPost?.trim().takeIf { !it.isNullOrBlank() }
            if (cal != null || email != null || socialPost != null) {
                drawSectionHeading("READY ACTIONS")
                if (cal != null) {
                    val timing = listOf(cal.dateHint, cal.timeHint).filter { it.isNotBlank() }.joinToString(" at ")
                    val line = buildString {
                        append("Calendar: ${cal.title}")
                        if (timing.isNotBlank()) append(" ($timing, ${cal.durationMinutes} min)")
                        if (cal.notes.isNotBlank()) append("\n${cal.notes}")
                    }
                    drawWrappedText(line, bodyPaint, indentX = 4f, lineSpacingMultiplier = 1.3f)
                    cursorY += 6f
                }
                if (email != null) {
                    val line = buildString {
                        append("Email Draft: ${email.subject.ifBlank { "(No Subject)" }}")
                        if (email.recipient.isNotBlank()) append(" -> ${email.recipient}")
                        if (email.body.isNotBlank()) append("\n${email.body}")
                    }
                    drawWrappedText(line, bodyPaint, indentX = 4f, lineSpacingMultiplier = 1.3f)
                    cursorY += 6f
                }
                if (socialPost != null) {
                    drawWrappedText("Social Post:\n$socialPost", bodyPaint, indentX = 4f, lineSpacingMultiplier = 1.3f)
                    cursorY += 6f
                }
                cursorY += 8f
            }

            // Attached photo context (if present on disk)
            val photoPath = note.photoFilePath
            if (!photoPath.isNullOrBlank()) {
                val photoFile = File(photoPath)
                if (photoFile.exists()) {
                    drawPhotoSection(photoFile)
                }
            }

            // Raw transcript appendix
            if (note.rawTranscript.isNotBlank()) {
                drawDivider()
                cursorY += 12f
                drawSectionHeading("ORIGINAL TRANSCRIPT")
                drawWrappedText(note.rawTranscript.trim(), transcriptPaint, lineSpacingMultiplier = 1.32f)
            }

            finishCurrentPage()
        }

        fun closeOpenPageSafely() {
            val page = currentPage ?: return
            currentPage = null
            document.finishPage(page)
        }

        private fun decodeSampledRotatedBitmap(photoFile: File): Bitmap? {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(photoFile.absolutePath, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
            var sampleSize = 1
            while (maxDim / sampleSize > 1200) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val decoded = BitmapFactory.decodeFile(photoFile.absolutePath, decodeOpts) ?: return null
            val rotationDegrees = try {
                when (
                    ExifInterface(photoFile.absolutePath).getAttributeInt(
                        ExifInterface.TAG_ORIENTATION,
                        ExifInterface.ORIENTATION_NORMAL
                    )
                ) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } catch (_: Exception) {
                0f
            }
            if (rotationDegrees == 0f) return decoded
            val matrix = Matrix().apply { postRotate(rotationDegrees) }
            return try {
                val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                if (rotated !== decoded) decoded.recycle()
                rotated
            } catch (_: Exception) {
                decoded
            }
        }

        private fun drawPhotoSection(photoFile: File) {
            val bitmap = decodeSampledRotatedBitmap(photoFile) ?: return
            try {
                if (bitmap.width <= 0 || bitmap.height <= 0) return
                val maxW = CONTENT_WIDTH.toFloat() - 8f
                val maxH = 260f
                val scale = minOf(maxW / bitmap.width.toFloat(), maxH / bitmap.height.toFloat(), 1f)
                val drawW = bitmap.width * scale
                val drawH = bitmap.height * scale

                ensureSpace(drawH + 56f)
                drawSectionHeading("ATTACHED PHOTO")
                val bgRect = RectF(MARGIN_X, cursorY, MARGIN_X + drawW + 8f, cursorY + drawH + 8f)
                canvas.drawRoundRect(bgRect, 6f, 6f, cardBgPaint)
                val src = Rect(0, 0, bitmap.width, bitmap.height)
                val dst = RectF(MARGIN_X + 4f, cursorY + 4f, MARGIN_X + 4f + drawW, cursorY + 4f + drawH)
                canvas.drawBitmap(bitmap, src, dst, null)
                cursorY += drawH + 18f
            } finally {
                bitmap.recycle()
            }
        }

        private fun drawSectionHeading(title: String) {
            ensureSpace(26f)
            canvas.drawText(title, MARGIN_X, cursorY + 10f, sectionPaint)
            cursorY += 18f
        }

        private fun drawDivider() {
            ensureSpace(8f)
            canvas.drawLine(MARGIN_X, cursorY, PAGE_WIDTH - MARGIN_X, cursorY, dividerPaint)
        }

        private fun drawWrappedText(
            text: String,
            paint: TextPaint,
            indentX: Float = 0f,
            lineSpacingMultiplier: Float = 1.28f
        ) {
            val width = (CONTENT_WIDTH - indentX.toInt()).coerceAtLeast(100)
            val paragraphs = text.split("\n")
            paragraphs.forEachIndexed { idx, para ->
                if (para.isBlank()) {
                    cursorY += 8f
                } else {
                    val layout = StaticLayout.Builder.obtain(para, 0, para.length, paint, width)
                        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                        .setLineSpacing(0f, lineSpacingMultiplier)
                        .setIncludePad(false)
                        .build()

                    if (cursorY + layout.height <= PAGE_HEIGHT - MARGIN_BOTTOM) {
                        canvas.save()
                        canvas.translate(MARGIN_X + indentX, cursorY)
                        layout.draw(canvas)
                        canvas.restore()
                        cursorY += layout.height
                    } else {
                        // Draw line by line across page breaks cleanly
                        for (lineIndex in 0 until layout.lineCount) {
                            val lineStart = layout.getLineStart(lineIndex)
                            val lineEnd = layout.getLineEnd(lineIndex)
                            val lineText = para.substring(lineStart, lineEnd)
                            val lineHeight = (layout.getLineBottom(lineIndex) - layout.getLineTop(lineIndex))
                                .toFloat()
                                .coerceAtLeast(paint.textSize * 1.25f)
                            ensureSpace(lineHeight + 2f)
                            canvas.drawText(
                                lineText,
                                MARGIN_X + indentX,
                                cursorY - paint.fontMetrics.ascent,
                                paint
                            )
                            cursorY += lineHeight
                        }
                    }
                    if (idx < paragraphs.lastIndex) {
                        cursorY += 5f
                    }
                }
            }
        }

        private fun ensureSpace(neededHeight: Float) {
            if (cursorY + neededHeight > PAGE_HEIGHT - MARGIN_BOTTOM) {
                finishCurrentPage()
                startNewPage()
            }
        }

        private fun startNewPage() {
            pageNumber += 1
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create()
            val page = document.startPage(pageInfo)
            currentPage = page
            canvas = page.canvas
            cursorY = MARGIN_TOP
        }

        private fun finishCurrentPage() {
            val page = currentPage ?: return
            val footerY = PAGE_HEIGHT - 26f
            canvas.drawLine(MARGIN_X, footerY - 12f, PAGE_WIDTH - MARGIN_X, footerY - 12f, dividerPaint)
            canvas.drawText("Exported from Ramble", MARGIN_X, footerY, footerPaint)
            val pageLabel = "Page $pageNumber"
            val labelWidth = footerPaint.measureText(pageLabel)
            canvas.drawText(pageLabel, PAGE_WIDTH - MARGIN_X - labelWidth, footerY, footerPaint)
            document.finishPage(page)
            currentPage = null
        }
    }
}
