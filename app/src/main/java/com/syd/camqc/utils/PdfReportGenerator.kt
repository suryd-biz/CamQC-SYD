package com.syd.camqc.utils

import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.os.Environment
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import com.syd.camqc.data.local.InspectionGroupEntity
import com.syd.camqc.data.local.PhotoRecordEntity
import com.syd.camqc.data.local.ProjectEntity
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

enum class PdfLayoutMode(val label: String) {
    GRID_2X2("Grid 2x2 (4 Foto/Hal)"),
    GRID_2X3("Grid 2x3 (6 Foto/Hal)"),
    BEFORE_AFTER("Before - After (2 Kolom)")
}

data class ReportConfig(
    val title: String = "DOKUMENTASI INSPEKSI PEKERJAAN (QC)",
    val docNumber: String = "",
    val qcName: String = "Quality Control",
    val mkName: String = "Konsultan Pengawas / MK",
    val layoutMode: PdfLayoutMode = PdfLayoutMode.GRID_2X2,
    val logoLeftPath: String? = null,
    val logoRightPath: String? = null
)

object PdfReportGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_H = 34f
    private const val MARGIN_TOP = 36f
    private const val MARGIN_BOTTOM = 36f

    fun generate(
        context: Context,
        project: ProjectEntity,
        group: InspectionGroupEntity,
        photos: List<PhotoRecordEntity>,
        config: ReportConfig
    ): File {
        val document = PdfDocument()
        val dateStr = SimpleDateFormat("dd MMMM yyyy", Locale("id", "ID")).format(Date())
        val contentWidth = PAGE_WIDTH - (MARGIN_H * 2)

        val chunks: List<List<Any>> = when (config.layoutMode) {
            PdfLayoutMode.GRID_2X2 -> photos.chunked(4)
            PdfLayoutMode.GRID_2X3 -> photos.chunked(6)
            PdfLayoutMode.BEFORE_AFTER -> pairBeforeAfter(photos).chunked(3)
        }

        val totalPages = maxOf(1, chunks.size)

        chunks.ifEmpty { listOf(emptyList()) }.forEachIndexed { pageIndex, pageItems ->
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageIndex + 1).create()
            val page = document.startPage(pageInfo)
            val canvas = page.canvas

            var cursorY = MARGIN_TOP
            cursorY = if (pageIndex == 0) {
                drawFullHeader(canvas, project, group, config, dateStr, cursorY, contentWidth)
            } else {
                drawContinuationHeader(canvas, project, group, config, cursorY, contentWidth)
            }
            cursorY += 10f

            val isLastPage = (pageIndex == totalPages - 1)
            val footerReserve = if (isLastPage) 105f else 28f
            val availableHeight = (PAGE_HEIGHT - MARGIN_BOTTOM - footerReserve) - cursorY

            when (config.layoutMode) {
                PdfLayoutMode.GRID_2X2 -> {
                    @Suppress("UNCHECKED_CAST")
                    drawGrid(canvas, pageItems as List<PhotoRecordEntity>, pageIndex * 4, 2, 2, cursorY, contentWidth, availableHeight)
                }
                PdfLayoutMode.GRID_2X3 -> {
                    @Suppress("UNCHECKED_CAST")
                    drawGrid(canvas, pageItems as List<PhotoRecordEntity>, pageIndex * 6, 2, 3, cursorY, contentWidth, availableHeight)
                }
                PdfLayoutMode.BEFORE_AFTER -> {
                    @Suppress("UNCHECKED_CAST")
                    drawBeforeAfterRows(canvas, pageItems as List<Pair<PhotoRecordEntity?, PhotoRecordEntity?>>, pageIndex * 3, cursorY, contentWidth, availableHeight)
                }
            }

            if (isLastPage) {
                drawSignatureBlock(canvas, config, dateStr, PAGE_HEIGHT - MARGIN_BOTTOM - 98f, contentWidth)
            }

            drawFooter(canvas, pageIndex + 1, totalPages, contentWidth)
            document.finishPage(page)
        }

        val outDir = File(
            context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir,
            "CamQC"
        )
        if (!outDir.exists()) outDir.mkdirs()

        val safeItem = group.itemName.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(28)
        val timeTag = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val outFile = File(outDir, "QC_${safeItem}_${timeTag}.pdf")

        FileOutputStream(outFile).use { fos -> document.writeTo(fos) }
        document.close()
        return outFile
    }

    private fun pairBeforeAfter(photos: List<PhotoRecordEntity>): List<Pair<PhotoRecordEntity?, PhotoRecordEntity?>> {
        val befores = photos.filter { it.status.equals("Before", ignoreCase = true) }
        val afters = photos.filter { it.status.equals("After", ignoreCase = true) }
        if (befores.isNotEmpty() || afters.isNotEmpty()) {
            val maxLen = maxOf(befores.size, afters.size)
            return (0 until maxLen).map { idx -> Pair(befores.getOrNull(idx), afters.getOrNull(idx)) }
        }
        return photos.chunked(2).map { chunk -> Pair(chunk.getOrNull(0), chunk.getOrNull(1)) }
    }

    private fun drawFullHeader(
        canvas: Canvas,
        project: ProjectEntity,
        group: InspectionGroupEntity,
        config: ReportConfig,
        dateStr: String,
        startY: Float,
        contentWidth: Float
    ): Float {
        val borderPaint = Paint().apply {
            color = Color.parseColor("#1E6F78")
            style = Paint.Style.STROKE
            strokeWidth = 1.2f
        }
        val headerBgPaint = Paint().apply {
            color = Color.parseColor("#1E6F78")
            style = Paint.Style.FILL
        }
        val logoBgPaint = Paint().apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }
        val subBgPaint = Paint().apply {
            color = Color.parseColor("#F0FAFA")
            style = Paint.Style.FILL
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val projectPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E3FDFD")
            textSize = 9f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 8.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 8.5f
        }

        val bannerHeight = 46f
        canvas.drawRect(MARGIN_H, startY, MARGIN_H + contentWidth, startY + bannerHeight, headerBgPaint)

        // Logo Kiri (jika ada)
        if (!config.logoLeftPath.isNullOrBlank() && File(config.logoLeftPath).exists()) {
            val leftRect = RectF(MARGIN_H + 4f, startY + 4f, MARGIN_H + 42f, startY + bannerHeight - 4f)
            canvas.drawRoundRect(leftRect, 4f, 4f, logoBgPaint)
            drawPhotoInRect(canvas, config.logoLeftPath, RectF(leftRect.left + 2f, leftRect.top + 2f, leftRect.right - 2f, leftRect.bottom - 2f))
        }

        // Logo Kanan (jika ada)
        if (!config.logoRightPath.isNullOrBlank() && File(config.logoRightPath).exists()) {
            val rightRect = RectF(MARGIN_H + contentWidth - 42f, startY + 4f, MARGIN_H + contentWidth - 4f, startY + bannerHeight - 4f)
            canvas.drawRoundRect(rightRect, 4f, 4f, logoBgPaint)
            drawPhotoInRect(canvas, config.logoRightPath, RectF(rightRect.left + 2f, rightRect.top + 2f, rightRect.right - 2f, rightRect.bottom - 2f))
        }

        canvas.drawText(
            config.title.uppercase(Locale.getDefault()),
            MARGIN_H + contentWidth / 2f,
            startY + 20f,
            titlePaint
        )
        canvas.drawText(
            "${project.name.uppercase(Locale.getDefault())}  —  ${project.location}",
            MARGIN_H + contentWidth / 2f,
            startY + 35f,
            projectPaint
        )

        val metaTop = startY + bannerHeight
        val rowH = 18f
        val metaHeight = rowH * 2
        val midX = MARGIN_H + contentWidth * 0.56f

        canvas.drawRect(MARGIN_H, metaTop, MARGIN_H + contentWidth, metaTop + metaHeight, subBgPaint)
        canvas.drawRect(MARGIN_H, metaTop, MARGIN_H + contentWidth, metaTop + metaHeight, borderPaint)
        canvas.drawLine(MARGIN_H, metaTop + rowH, MARGIN_H + contentWidth, metaTop + rowH, borderPaint)
        canvas.drawLine(midX, metaTop, midX, metaTop + metaHeight, borderPaint)

        canvas.drawText("No. Dokumen :", MARGIN_H + 6f, metaTop + 12f, labelPaint)
        canvas.drawText(config.docNumber.ifBlank { "-" }, MARGIN_H + 72f, metaTop + 12f, valuePaint)
        canvas.drawText("Divisi :", midX + 6f, metaTop + 12f, labelPaint)
        canvas.drawText(group.division, midX + 45f, metaTop + 12f, valuePaint)

        canvas.drawText("Item Pekerjaan :", MARGIN_H + 6f, metaTop + rowH + 12f, labelPaint)
        canvas.drawText(group.itemName.take(36), MARGIN_H + 78f, metaTop + rowH + 12f, valuePaint)
        canvas.drawText("Tanggal :", midX + 6f, metaTop + rowH + 12f, labelPaint)
        canvas.drawText(dateStr, midX + 48f, metaTop + rowH + 12f, valuePaint)

        return metaTop + metaHeight
    }

    private fun drawContinuationHeader(
        canvas: Canvas,
        project: ProjectEntity,
        group: InspectionGroupEntity,
        config: ReportConfig,
        startY: Float,
        contentWidth: Float
    ): Float {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E6F78")
            textSize = 9f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#71C9CE")
            strokeWidth = 1f
        }
        canvas.drawText(
            "${project.name} • [${group.division}] ${group.itemName} (${config.docNumber})",
            MARGIN_H,
            startY + 10f,
            paint
        )
        canvas.drawLine(MARGIN_H, startY + 15f, MARGIN_H + contentWidth, startY + 15f, linePaint)
        return startY + 18f
    }

    private fun drawGrid(
        canvas: Canvas,
        items: List<PhotoRecordEntity>,
        startIndex: Int,
        cols: Int,
        rows: Int,
        startY: Float,
        contentWidth: Float,
        availableHeight: Float
    ) {
        val gap = 10f
        val cellWidth = (contentWidth - gap * (cols - 1)) / cols
        val cellHeight = (availableHeight - gap * (rows - 1)) / rows
        val captionHeight = if (rows == 2) 48f else 38f
        val photoMaxH = (cellHeight - captionHeight - 8f).coerceAtLeast(60f)

        val borderPaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val captionTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = if (rows == 2) 8.5f else 7.8f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val captionBodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            textSize = if (rows == 2) 8f else 7.2f
        }

        items.forEachIndexed { idx, photo ->
            val r = idx / cols
            val c = idx % cols
            val left = MARGIN_H + c * (cellWidth + gap)
            val top = startY + r * (cellHeight + gap)

            canvas.drawRect(left, top, left + cellWidth, top + cellHeight, borderPaint)

            val photoRect = RectF(left + 4f, top + 4f, left + cellWidth - 4f, top + 4f + photoMaxH)
            drawPhotoInRect(canvas, photo.filePath, photoRect)

            val capTop = top + photoMaxH + 8f
            val num = startIndex + idx + 1
            val headerLine = "$num. ${photo.asLocation.ifBlank { "-" }} [${photo.status}]"
            canvas.drawText(headerLine.take(40), left + 6f, capTop + 9f, captionTitlePaint)

            val noteText = photo.note.ifBlank { "Dokumentasi inspeksi lapangan." }
            drawMultilineText(canvas, noteText, captionBodyPaint, left + 6f, capTop + 13f, (cellWidth - 12f).toInt(), if (rows == 2) 3 else 2)
        }
    }

    private fun drawBeforeAfterRows(
        canvas: Canvas,
        pairs: List<Pair<PhotoRecordEntity?, PhotoRecordEntity?>>,
        startIndex: Int,
        startY: Float,
        contentWidth: Float,
        availableHeight: Float
    ) {
        val headerH = 20f
        val colW = (contentWidth - 8f) / 2f
        val headerBg = Paint().apply { color = Color.parseColor("#E3FDFD"); style = Paint.Style.FILL }
        val borderPaint = Paint().apply { color = Color.parseColor("#94A3B8"); style = Paint.Style.STROKE; strokeWidth = 0.8f }
        val headText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 8.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val capTitle = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 8f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val capBody = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            textSize = 7.5f
        }

        canvas.drawRect(MARGIN_H, startY, MARGIN_H + colW, startY + headerH, headerBg)
        canvas.drawRect(MARGIN_H, startY, MARGIN_H + colW, startY + headerH, borderPaint)
        canvas.drawText("SEBELUM PERBAIKAN (BEFORE)", MARGIN_H + colW / 2f, startY + 13f, headText)

        val rightX = MARGIN_H + colW + 8f
        canvas.drawRect(rightX, startY, rightX + colW, startY + headerH, headerBg)
        canvas.drawRect(rightX, startY, rightX + colW, startY + headerH, borderPaint)
        canvas.drawText("SESUDAH PERBAIKAN (AFTER)", rightX + colW / 2f, startY + 13f, headText)

        val rowGap = 8f
        val rowH = ((availableHeight - headerH - rowGap * 3) / 3f).coerceAtLeast(120f)
        val photoH = rowH - 42f

        pairs.forEachIndexed { idx, (before, after) ->
            val top = startY + headerH + 6f + idx * (rowH + rowGap)
            val num = startIndex + idx + 1

            listOf(Pair(MARGIN_H, before), Pair(rightX, after)).forEach { (x, photo) ->
                canvas.drawRect(x, top, x + colW, top + rowH, borderPaint)
                if (photo != null) {
                    drawPhotoInRect(canvas, photo.filePath, RectF(x + 4f, top + 4f, x + colW - 4f, top + 4f + photoH))
                    canvas.drawText("$num. ${photo.asLocation.ifBlank { "-" }} (${photo.status})", x + 6f, top + photoH + 15f, capTitle)
                    drawMultilineText(canvas, photo.note.ifBlank { "-" }, capBody, x + 6f, top + photoH + 19f, (colW - 12f).toInt(), 2)
                } else {
                    canvas.drawText("Belum ada foto", x + colW / 2f, top + rowH / 2f, headText)
                }
            }
        }
    }

    private fun drawPhotoInRect(canvas: Canvas, filePath: String, targetRect: RectF) {
        val file = File(filePath)
        if (!file.exists()) return
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(filePath, opts)
        var sample = 1
        while (opts.outWidth / sample > 900 || opts.outHeight / sample > 900) {
            sample *= 2
        }
        val bmp = BitmapFactory.decodeFile(filePath, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return
        val bmpRatio = bmp.width.toFloat() / bmp.height.toFloat()
        val boxRatio = targetRect.width() / targetRect.height()

        val dstRect = if (bmpRatio > boxRatio) {
            val scaledH = targetRect.width() / bmpRatio
            val top = targetRect.top + (targetRect.height() - scaledH) / 2f
            RectF(targetRect.left, top, targetRect.right, top + scaledH)
        } else {
            val scaledW = targetRect.height() * bmpRatio
            val left = targetRect.left + (targetRect.width() - scaledW) / 2f
            RectF(left, targetRect.top, left + scaledW, targetRect.bottom)
        }
        canvas.drawBitmap(bmp, null, dstRect, Paint(Paint.FILTER_BITMAP_FLAG))
        bmp.recycle()
    }

    private fun drawMultilineText(
        canvas: Canvas,
        text: String,
        paint: TextPaint,
        x: Float,
        y: Float,
        maxWidth: Int,
        maxLines: Int
    ) {
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidth.coerceAtLeast(20))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setMaxLines(maxLines)
            .build()
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun drawSignatureBlock(
        canvas: Canvas,
        config: ReportConfig,
        dateStr: String,
        topY: Float,
        contentWidth: Float
    ) {
        val colW = contentWidth / 2f
        val borderPaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            textSize = 8.5f
            textAlign = Paint.Align.CENTER
        }
        val boldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 9f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        val boxH = 82f
        canvas.drawRect(MARGIN_H, topY, MARGIN_H + contentWidth, topY + boxH, borderPaint)
        canvas.drawLine(MARGIN_H + colW, topY, MARGIN_H + colW, topY + boxH, borderPaint)

        val leftCx = MARGIN_H + colW / 2f
        val rightCx = MARGIN_H + colW + colW / 2f

        canvas.drawText("Diperiksa Oleh,", leftCx, topY + 14f, labelPaint)
        canvas.drawText("Quality Control (Kontraktor)", leftCx, topY + 25f, boldPaint)
        canvas.drawText(config.qcName.ifBlank { "____________________" }, leftCx, topY + 66f, boldPaint)
        canvas.drawText("Tanggal: $dateStr", leftCx, topY + 76f, labelPaint)

        canvas.drawText("Disetujui Oleh,", rightCx, topY + 14f, labelPaint)
        canvas.drawText("Konsultan Pengawas / MK", rightCx, topY + 25f, boldPaint)
        canvas.drawText(config.mkName.ifBlank { "____________________" }, rightCx, topY + 66f, boldPaint)
        canvas.drawText("Tanggal: $dateStr", rightCx, topY + 76f, labelPaint)
    }

    private fun drawFooter(canvas: Canvas, pageNum: Int, totalPages: Int, contentWidth: Float) {
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 7.5f
        }
        val rightPaint = TextPaint(footerPaint).apply { textAlign = Paint.Align.RIGHT }
        val y = PAGE_HEIGHT - 18f
        canvas.drawText("Dicetak otomatis via CamQC (Offline-First)", MARGIN_H, y, footerPaint)
        canvas.drawText("Halaman $pageNum dari $totalPages", MARGIN_H + contentWidth, y, rightPaint)
    }
}
