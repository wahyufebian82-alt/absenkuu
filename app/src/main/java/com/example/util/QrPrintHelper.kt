package com.example.util

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import com.example.data.model.Student
import kotlin.math.ceil

object QrPrintHelper {

    /**
     * Pure word-wrapping helper (never truncates with ellipsis) so full student names
     * remain intact across lines and can be unit-tested on the JVM.
     */
    fun wrapNameLines(fullName: String, maxCharsPerLine: Int): List<String> {
        val clean = fullName.trim().replace(Regex("\\s+"), " ")
        if (clean.isEmpty()) return listOf("-")
        val limit = maxCharsPerLine.coerceAtLeast(6)
        val words = clean.split(" ")
        val lines = mutableListOf<String>()
        var current = StringBuilder()

        for (word in words) {
            if (word.length > limit) {
                if (current.isNotEmpty()) {
                    lines.add(current.toString())
                    current = StringBuilder()
                }
                var idx = 0
                while (idx < word.length) {
                    val end = minOf(idx + limit, word.length)
                    lines.add(word.substring(idx, end))
                    idx = end
                }
            } else if (current.isEmpty()) {
                current.append(word)
            } else if (current.length + 1 + word.length <= limit) {
                current.append(' ').append(word)
            } else {
                lines.add(current.toString())
                current = StringBuilder(word)
            }
        }
        if (current.isNotEmpty()) {
            lines.add(current.toString())
        }
        return lines
    }

    fun printStudentQrCards(
        context: Context,
        schoolName: String,
        students: List<Student>,
        jobTitle: String = "Kartu QR AbsenKu"
    ) {
        if (students.isEmpty()) return
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
        val attributes = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setResolution(PrintAttributes.Resolution("pdf", "pdf", 300, 300))
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()

        printManager.print(
            jobTitle,
            StudentQrPrintAdapter(context.applicationContext, schoolName, students),
            attributes
        )
    }

    private class StudentQrPrintAdapter(
        private val context: Context,
        private val schoolName: String,
        private val students: List<Student>
    ) : PrintDocumentAdapter() {

        private var pdfDocument: PrintedPdfDocument? = null
        private var printAttributes: PrintAttributes? = null
        private val cardsPerPage = 8 // 2 columns x 4 rows on A4
        private val totalPages: Int = ceil(students.size / cardsPerPage.toDouble()).toInt().coerceAtLeast(1)

        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback,
            extras: Bundle?
        ) {
            pdfDocument = PrintedPdfDocument(context, newAttributes)
            printAttributes = newAttributes

            if (cancellationSignal?.isCanceled == true) {
                callback.onLayoutCancelled()
                return
            }

            val info = PrintDocumentInfo.Builder("kartu_qr_siswa_absenku.pdf")
                .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                .setPageCount(totalPages)
                .build()
            callback.onLayoutFinished(info, true)
        }

        override fun onWrite(
            pages: Array<out PageRange>,
            destination: ParcelFileDescriptor,
            cancellationSignal: CancellationSignal?,
            callback: WriteResultCallback
        ) {
            val doc = pdfDocument ?: run {
                callback.onWriteFailed("Dokumen PDF tidak tersedia")
                return
            }

            try {
                for (pageIndex in 0 until totalPages) {
                    if (cancellationSignal?.isCanceled == true) {
                        callback.onWriteCancelled()
                        doc.close()
                        pdfDocument = null
                        return
                    }
                    val page = doc.startPage(pageIndex)
                    drawPage(page.canvas, pageIndex)
                    doc.finishPage(page)
                }

                java.io.FileOutputStream(destination.fileDescriptor).use { out ->
                    doc.writeTo(out)
                }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                callback.onWriteFailed(e.localizedMessage ?: "Gagal mencetak PDF QR siswa")
            } finally {
                doc.close()
                pdfDocument = null
            }
        }

        private fun drawPage(canvas: Canvas, pageIndex: Int) {
            val pageW = canvas.width.toFloat()
            val pageH = canvas.height.toFloat()
            val outerMargin = 22f
            val colGap = 14f
            val rowGap = 14f
            val headerSpace = 22f

            val cardW = (pageW - outerMargin * 2 - colGap) / 2f
            val cardH = (pageH - outerMargin * 2 - headerSpace - rowGap * 3) / 4f

            val pageHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#334155")
                textSize = 9f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            canvas.drawText(
                "$schoolName  •  Kartu Pelajar & Absensi QR (Hal ${pageIndex + 1}/$totalPages)",
                outerMargin,
                outerMargin + 9f,
                pageHeaderPaint
            )

            val startIdx = pageIndex * cardsPerPage
            val endIdx = minOf(startIdx + cardsPerPage, students.size)

            val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.FILL
            }
            val subtlePanelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#F8FCFA")
                style = Paint.Style.FILL
            }
            val cutBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#94A3B8")
                style = Paint.Style.STROKE
                strokeWidth = 0.9f
                pathEffect = DashPathEffect(floatArrayOf(5f, 4f), 0f)
            }
            val cardBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#B6E2D3")
                style = Paint.Style.STROKE
                strokeWidth = 1.2f
            }
            val bannerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#005F4F")
                style = Paint.Style.FILL
            }
            val accentBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#10B981")
                style = Paint.Style.FILL
            }
            val tagPillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#A7F3D0")
                style = Paint.Style.FILL
            }
            val tagTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#00372D")
                textSize = 6.2f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val bannerTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 8.4f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val qrFrameBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.FILL
            }
            val qrFrameBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#A7F3D0")
                style = Paint.Style.STROKE
                strokeWidth = 1.1f
            }
            val classPillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#E6F4F1")
                style = Paint.Style.FILL
            }
            val classTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#004D40")
                textSize = 7.4f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#0F172A")
                textSize = 10.0f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val dividerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#E2E8F0")
                strokeWidth = 0.8f
            }
            val detailLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#64748B")
                textSize = 7.5f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val detailValPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#1E293B")
                textSize = 8.0f
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            }
            val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#006D5B")
                textSize = 7.2f
                typeface = Typeface.MONOSPACE
            }

            for (i in startIdx until endIdx) {
                val localIdx = i - startIdx
                val col = localIdx % 2
                val row = localIdx / 2

                val left = outerMargin + col * (cardW + colGap)
                val top = outerMargin + headerSpace + row * (cardH + rowGap)
                val rect = RectF(left, top, left + cardW, top + cardH)

                // Outer dashed cut guide
                val cutRect = RectF(left - 2.5f, top - 2.5f, left + cardW + 2.5f, top + cardH + 2.5f)
                canvas.drawRoundRect(cutRect, 12f, 12f, cutBorderPaint)

                // Card base
                canvas.drawRoundRect(rect, 11f, 11f, cardBgPaint)

                val stripH = 26f
                val clipPath = Path().apply {
                    addRoundRect(rect, 11f, 11f, Path.Direction.CW)
                }
                canvas.save()
                canvas.clipPath(clipPath)
                canvas.drawRect(left, top + stripH, left + cardW, top + cardH, subtlePanelPaint)
                canvas.drawRect(left, top, left + cardW, top + stripH, bannerPaint)
                canvas.drawRect(left, top + stripH - 2.2f, left + cardW, top + stripH, accentBarPaint)
                canvas.restore()

                canvas.drawRoundRect(rect, 11f, 11f, cardBorderPaint)

                val student = students[i]

                // Header pill "KARTU ABSENSI" on right + full school name fitted on left
                val badgeText = "KARTU ABSENSI"
                val badgePadX = 6f
                val badgeW = tagTextPaint.measureText(badgeText) + badgePadX * 2
                val badgeRect = RectF(
                    left + cardW - badgeW - 9f,
                    top + 6.5f,
                    left + cardW - 9f,
                    top + 18.5f
                )
                canvas.drawRoundRect(badgeRect, 5f, 5f, tagPillPaint)
                canvas.drawText(badgeText, badgeRect.left + badgePadX, badgeRect.bottom - 3.6f, tagTextPaint)

                val maxSchoolW = (badgeRect.left - 6f) - (left + 10f)
                val fittedSchoolSize = fitSingleLineFontSize(schoolName, bannerTextPaint, maxSchoolW, 8.6f, 6.2f)
                bannerTextPaint.textSize = fittedSchoolSize
                canvas.drawText(
                    schoolName,
                    left + 10f,
                    top + 16.5f,
                    bannerTextPaint
                )

                // Framed QR Code on left side of card
                val qrPayload = student.qrCode.ifBlank { "ABSENKU:${student.nis}" }
                val qrBoxSize = minOf(cardH - stripH - 18f, cardW * 0.39f)
                val qrBoxTop = top + stripH + (cardH - stripH - qrBoxSize) / 2f
                val qrBoxLeft = left + 9f
                val qrFrameRect = RectF(qrBoxLeft, qrBoxTop, qrBoxLeft + qrBoxSize, qrBoxTop + qrBoxSize)
                canvas.drawRoundRect(qrFrameRect, 8f, 8f, qrFrameBgPaint)
                canvas.drawRoundRect(qrFrameRect, 8f, 8f, qrFrameBorderPaint)

                val qrPad = 5f
                val qrBitmap = QrCodeUtils.generateQrBitmap(qrPayload, 360)
                if (qrBitmap != null) {
                    val dstRect = Rect(
                        (qrBoxLeft + qrPad).toInt(),
                        (qrBoxTop + qrPad).toInt(),
                        (qrBoxLeft + qrBoxSize - qrPad).toInt(),
                        (qrBoxTop + qrBoxSize - qrPad).toInt()
                    )
                    canvas.drawBitmap(qrBitmap, null, dstRect, null)
                }

                // Right column: Class badge -> Wrapped FULL Name (never truncated!) -> Divider -> NIS & RFID -> QR ID
                val textX = qrBoxLeft + qrBoxSize + 10f
                val maxTextWidth = (left + cardW - 9f) - textX
                var cursorY = top + stripH + 9f

                // Class pill badge
                val classText = student.className.ifBlank { "Siswa" }
                val clsW = minOf(maxTextWidth, classTextPaint.measureText(classText) + 12f)
                val clsRect = RectF(textX, cursorY, textX + clsW, cursorY + 13f)
                canvas.drawRoundRect(clsRect, 6.5f, 6.5f, classPillPaint)
                canvas.drawText(classText, textX + 6f, cursorY + 9.4f, classTextPaint)
                cursorY += 18f

                // Full Name wrapped cleanly without any ellipsis
                val (chosenSize, nameLines) = layoutFullName(student.fullName, namePaint, maxTextWidth)
                namePaint.textSize = chosenSize
                val lineHeight = chosenSize * 1.18f
                cursorY += chosenSize * 0.65f
                nameLines.forEach { line ->
                    canvas.drawText(line, textX, cursorY, namePaint)
                    cursorY += lineHeight
                }

                // Divider line
                val divY = cursorY - lineHeight * 0.25f + 2f
                canvas.drawLine(textX, divY, left + cardW - 9f, divY, dividerPaint)
                cursorY = divY + 10.5f

                // NIS & RFID
                canvas.drawText("NIS", textX, cursorY, detailLabelPaint)
                canvas.drawText(": ${student.nis}", textX + 26f, cursorY, detailValPaint)
                cursorY += 10.5f

                if (student.rfidUid.isNotBlank()) {
                    canvas.drawText("RFID", textX, cursorY, detailLabelPaint)
                    canvas.drawText(": ${student.rfidUid}", textX + 26f, cursorY, monoPaint)
                }

                // Footer QR code string (fitted, never truncated with ellipsis)
                val qrLabelSize = fitSingleLineFontSize(qrPayload, monoPaint, maxTextWidth, 7.2f, 5.4f)
                monoPaint.textSize = qrLabelSize
                canvas.drawText(qrPayload, textX, top + cardH - 8f, monoPaint)
                monoPaint.textSize = 7.2f
            }
        }

        private fun fitSingleLineFontSize(
            text: String,
            paint: Paint,
            maxWidth: Float,
            preferredSize: Float,
            minSize: Float
        ): Float {
            var sz = preferredSize
            while (sz > minSize) {
                paint.textSize = sz
                if (paint.measureText(text) <= maxWidth) return sz
                sz -= 0.4f
            }
            paint.textSize = minSize
            return minSize
        }

        private fun layoutFullName(
            fullName: String,
            paint: Paint,
            maxWidth: Float
        ): Pair<Float, List<String>> {
            val candidates = floatArrayOf(10.0f, 9.0f, 8.2f, 7.4f, 6.8f)
            for (sz in candidates) {
                paint.textSize = sz
                val wrapped = wrapByPaintWidth(fullName, paint, maxWidth)
                if (wrapped.size <= 3 || sz == candidates.last()) {
                    return sz to wrapped
                }
            }
            paint.textSize = 6.8f
            return 6.8f to wrapByPaintWidth(fullName, paint, maxWidth)
        }

        private fun wrapByPaintWidth(text: String, paint: Paint, maxWidth: Float): List<String> {
            val clean = text.trim().replace(Regex("\\s+"), " ")
            if (clean.isEmpty()) return listOf("-")
            val words = clean.split(" ")
            val lines = mutableListOf<String>()
            var current = ""

            for (word in words) {
                if (paint.measureText(word) > maxWidth) {
                    if (current.isNotEmpty()) {
                        lines.add(current)
                        current = ""
                    }
                    var chunk = ""
                    for (ch in word) {
                        val candidate = chunk + ch
                        if (chunk.isNotEmpty() && paint.measureText(candidate) > maxWidth) {
                            lines.add(chunk)
                            chunk = ch.toString()
                        } else {
                            chunk = candidate
                        }
                    }
                    if (chunk.isNotEmpty()) current = chunk
                } else if (current.isEmpty()) {
                    current = word
                } else {
                    val combined = "$current $word"
                    if (paint.measureText(combined) <= maxWidth) {
                        current = combined
                    } else {
                        lines.add(current)
                        current = word
                    }
                }
            }
            if (current.isNotEmpty()) lines.add(current)
            return lines
        }
    }
}
