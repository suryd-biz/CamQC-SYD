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
    GRID_2X3("Grid 2x3 (6 Foto/Hal)"),
    GRID_2X2("Grid 2x2 (4 Foto/Hal)"),
    BEFORE_AFTER("Before - After (2 Kolom)")
}

data class ReportConfig(
    val title: String = "DOKUMENTASI CEKLIS PEKERJAAN",
    val docNumber: String = "",
    val reportDate: String = "",
    val qcName: String = "Quality Control",
    val mkName: String = "Konsultan Pengawas / MK",
    val layoutMode: PdfLayoutMode = PdfLayoutMode.GRID_2X3,
    val logoOwnerPath: String? = null,
    val logoConsultantPath: String? = null,
    val logoContractorPath: String? = null,
    val includeSignature: Boolean = false,
    val includeFooterWatermark: Boolean = false
)

object PdfReportGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_H = 28f
    private const val MARGIN_TOP = 26f
    private const val MARGIN_BOTTOM = 26f

    fun generate(
        context: Context,
        project: ProjectEntity,
        group: InspectionGroupEntity,
        photos: List<PhotoRecordEntity>,
        config: ReportConfig
    ): File {
        val validPhotos = photos.filter { File(it.filePath).let { f -> f.exists() && f.length() > 0L } }
        require(validPhotos.isNotEmpty()) { "Tidak ada file foto valid untuk di-export." }

        val document = PdfDocument()
        val effectiveDate = config.reportDate.ifBlank {
            SimpleDateFormat("EEEE / dd MMMM yyyy", Locale("id", "ID")).format(Date())
        }
        val contentWidth = PAGE_WIDTH - (MARGIN_H * 2)

        val chunks: List<List<Any>> = when (config.layoutMode) {
            PdfLayoutMode.GRID_2X2 -> validPhotos.chunked(4)
            PdfLayoutMode.GRID_2X3 -> validPhotos.chunked(6)
            PdfLayoutMode.BEFORE_AFTER -> pairPhotosForDefectList(validPhotos).chunked(3)
        }

        val totalPages = maxOf(1, chunks.size)

        chunks.forEachIndexed { pageIndex, pageItems ->
            val pageInfo = PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageIndex + 1).create()
            val page = document.startPage(pageInfo)
            val canvas = page.canvas

            var cursorY = MARGIN_TOP
            cursorY = if (pageIndex == 0) {
                drawOfficialKopHeader(canvas, project, group, config, effectiveDate, cursorY, contentWidth)
            } else {
                drawContinuationHeader(canvas, project, group, effectiveDate, cursorY, contentWidth)
            }

            cursorY += 6f

            val isLastPage = (pageIndex == totalPages - 1)
            val signatureReserve = if (isLastPage && config.includeSignature) 92f else 0f
            val footerReserve = 18f
            val availableHeight = (PAGE_HEIGHT - MARGIN_BOTTOM - footerReserve - signatureReserve) - cursorY

            when (config.layoutMode) {
                PdfLayoutMode.GRID_2X3 -> {
                    @Suppress("UNCHECKED_CAST")
                    drawOfficialGrid(
                        canvas = canvas,
                        items = pageItems as List<PhotoRecordEntity>,
                        startIndex = pageIndex * 6,
                        cols = 2,
                        rows = 3,
                        startY = cursorY,
                        contentWidth = contentWidth,
                        availableHeight = availableHeight
                    )
                }
                PdfLayoutMode.GRID_2X2 -> {
                    @Suppress("UNCHECKED_CAST")
                    drawOfficialGrid(
                        canvas = canvas,
                        items = pageItems as List<PhotoRecordEntity>,
                        startIndex = pageIndex * 4,
                        cols = 2,
                        rows = 2,
                        startY = cursorY,
                        contentWidth = contentWidth,
                        availableHeight = availableHeight
                    )
                }
                PdfLayoutMode.BEFORE_AFTER -> {
                    @Suppress("UNCHECKED_CAST")
                    drawBeforeAfterRows(
                        canvas = canvas,
                        pairs = pageItems as List<Pair<PhotoRecordEntity?, PhotoRecordEntity?>>,
                        startIndex = pageIndex * 3,
                        startY = cursorY,
                        contentWidth = contentWidth,
                        availableHeight = availableHeight
                    )
                }
            }

            if (isLastPage && config.includeSignature) {
                drawSignatureBlock(
                    canvas = canvas,
                    config = config,
                    dateStr = effectiveDate,
                    topY = PAGE_HEIGHT - MARGIN_BOTTOM - footerReserve - 84f,
                    contentWidth = contentWidth
                )
            }

            drawFooter(canvas, pageIndex + 1, totalPages, contentWidth, config.includeFooterWatermark)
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

    /**
     * Memasangkan foto Before & After dengan cerdas berdasarkan Lokasi/As,
     * dan tetap menyertakan semua foto lainnya agar TIDAK ADA 1 foto pun yang terlewat.
     */
    fun pairPhotosForDefectList(photos: List<PhotoRecordEntity>): List<Pair<PhotoRecordEntity?, PhotoRecordEntity?>> {
        val result = mutableListOf<Pair<PhotoRecordEntity?, PhotoRecordEntity?>>()
        val remainingAfters = photos.filter { it.status.equals("After", ignoreCase = true) }.toMutableList()
        val befores = photos.filter { it.status.equals("Before", ignoreCase = true) }
        val others = photos.filter {
            !it.status.equals("Before", ignoreCase = true) && !it.status.equals("After", ignoreCase = true)
        }

        for (b in befores) {
            val locKey = b.asLocation.trim().lowercase(Locale.ROOT)
            val matchIdx = if (locKey.isNotEmpty()) {
                remainingAfters.indexOfFirst { it.asLocation.trim().lowercase(Locale.ROOT) == locKey }
            } else -1
            val pairedAfter = when {
                matchIdx >= 0 -> remainingAfters.removeAt(matchIdx)
                remainingAfters.isNotEmpty() -> remainingAfters.removeAt(0)
                else -> null
            }
            result.add(Pair(b, pairedAfter))
        }
        // Sisa foto After tanpa pasangan Before
        for (a in remainingAfters) {
            result.add(Pair(null, a))
        }
        // Foto berstatus Progress / Approved tetap ikut (tidak ada yang terlewat)
        for (o in others) {
            if (o.status.equals("Approved", ignoreCase = true)) {
                result.add(Pair(null, o))
            } else {
                result.add(Pair(o, null))
            }
        }
        return result
    }

    private fun drawOfficialKopHeader(
        canvas: Canvas,
        project: ProjectEntity,
        group: InspectionGroupEntity,
        config: ReportConfig,
        dateStr: String,
        startY: Float,
        contentWidth: Float
    ): Float {
        val borderPaint = Paint().apply {
            color = Color.parseColor("#64748B")
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        val strongLinePaint = Paint().apply {
            color = Color.parseColor("#1D1D1F")
            style = Paint.Style.STROKE
            strokeWidth = 1.0f
        }
        val rolePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            textSize = 6.8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D1D1F")
            textSize = 8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D1D1F")
            textSize = 8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D1D1F")
            textSize = 11f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        // 1. 3-Column Logo Bar: Owner | Konsultan MK | Kontraktor Pelaksana
        val logoBarH = 54f
        val col3W = contentWidth / 3f
        canvas.drawRect(MARGIN_H, startY, MARGIN_H + contentWidth, startY + logoBarH, borderPaint)
        canvas.drawLine(MARGIN_H + col3W, startY, MARGIN_H + col3W, startY + logoBarH, borderPaint)
        canvas.drawLine(MARGIN_H + col3W * 2f, startY, MARGIN_H + col3W * 2f, startY + logoBarH, borderPaint)

        val slots = listOf(
            Triple(0, "Owner :", config.logoOwnerPath),
            Triple(1, "Konsultan MK :", config.logoConsultantPath),
            Triple(2, "Kontraktor Pelaksana :", config.logoContractorPath)
        )
        slots.forEach { (idx, label, logoPath) ->
            val xLeft = MARGIN_H + idx * col3W
            canvas.drawText(label, xLeft + 5f, startY + 9f, rolePaint)
            if (!logoPath.isNullOrBlank() && File(logoPath).exists()) {
                val rect = RectF(xLeft + 8f, startY + 12f, xLeft + col3W - 8f, startY + logoBarH - 4f)
                drawBitmapFitCenter(canvas, logoPath, rect, maxDecode = 600)
            }
        }

        // 2. Metadata Rows (Proyek / Lokasi, Hari/Tanggal / Kegiatan, optional No. Dokumen / Jenis Pekerjaan)
        val metaTop = startY + logoBarH
        val rowH = 15f
        val hasDocNo = config.docNumber.isNotBlank()
        val metaRows = if (hasDocNo) 3 else 2
        val metaH = rowH * metaRows
        val midX = MARGIN_H + contentWidth * 0.50f

        canvas.drawRect(MARGIN_H, metaTop, MARGIN_H + contentWidth, metaTop + metaH, borderPaint)
        canvas.drawLine(midX, metaTop, midX, metaTop + metaH, borderPaint)

        // Row 1
        canvas.drawText("Proyek", MARGIN_H + 5f, metaTop + 11f, labelPaint)
        canvas.drawText(": ${project.name.take(40)}", MARGIN_H + 68f, metaTop + 11f, valuePaint)
        canvas.drawText("Lokasi", midX + 5f, metaTop + 11f, labelPaint)
        canvas.drawText(": ${project.location.take(36)}", midX + 68f, metaTop + 11f, valuePaint)

        // Row 2
        canvas.drawText("Hari / Tanggal", MARGIN_H + 5f, metaTop + rowH + 11f, labelPaint)
        canvas.drawText(": ${dateStr.take(38)}", MARGIN_H + 68f, metaTop + rowH + 11f, valuePaint)
        canvas.drawText("Kegiatan", midX + 5f, metaTop + rowH + 11f, labelPaint)
        canvas.drawText(": ${group.itemName.take(36)}", midX + 68f, metaTop + rowH + 11f, valuePaint)

        // Row 3 (Optional No. Dokumen & Jenis Pekerjaan)
        if (hasDocNo) {
            canvas.drawText("No. Dokumen", MARGIN_H + 5f, metaTop + rowH * 2f + 11f, labelPaint)
            canvas.drawText(": ${config.docNumber.take(38)}", MARGIN_H + 68f, metaTop + rowH * 2f + 11f, valuePaint)
            canvas.drawText("Jenis Pekerjaan", midX + 5f, metaTop + rowH * 2f + 11f, labelPaint)
            canvas.drawText(": ${group.division}", midX + 68f, metaTop + rowH * 2f + 11f, valuePaint)
        }

        // 3. Document Title Banner (Clean white with crisp top & bottom hairline)
        val titleTop = metaTop + metaH
        val titleH = 22f
        canvas.drawLine(MARGIN_H, titleTop, MARGIN_H + contentWidth, titleTop, strongLinePaint)
        canvas.drawText(
            config.title.uppercase(Locale.getDefault()),
            MARGIN_H + contentWidth / 2f,
            titleTop + 15f,
            titlePaint
        )
        canvas.drawLine(MARGIN_H, titleTop + titleH, MARGIN_H + contentWidth, titleTop + titleH, strongLinePaint)

        return titleTop + titleH
    }

    private fun drawContinuationHeader(
        canvas: Canvas,
        project: ProjectEntity,
        group: InspectionGroupEntity,
        dateStr: String,
        startY: Float,
        contentWidth: Float
    ): Float {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D1D1F")
            textSize = 8.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val linePaint = Paint().apply {
            color = Color.parseColor("#94A3B8")
            strokeWidth = 0.8f
        }
        canvas.drawText(
            "${project.name} • ${group.itemName} ($dateStr)",
            MARGIN_H,
            startY + 10f,
            paint
        )
        canvas.drawLine(MARGIN_H, startY + 14f, MARGIN_H + contentWidth, startY + 14f, linePaint)
        return startY + 16f
    }

    private fun drawOfficialGrid(
        canvas: Canvas,
        items: List<PhotoRecordEntity>,
        startIndex: Int,
        cols: Int,
        rows: Int,
        startY: Float,
        contentWidth: Float,
        availableHeight: Float
    ) {
        val cellWidth = contentWidth / cols
        val cellHeight = availableHeight / rows

        val borderPaint = Paint().apply {
            color = Color.parseColor("#94A3B8")
            style = Paint.Style.STROKE
            strokeWidth = 0.7f
        }
        val innerBorderPaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 0.6f
        }
        val docHeaderPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D1D1F")
            textSize = if (rows == 2) 9.5f else 8.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val captionPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D1D1F")
            textSize = if (rows == 2) 8.5f else 7.8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        items.forEachIndexed { idx, photo ->
            val r = idx / cols
            val c = idx % cols
            val left = MARGIN_H + c * cellWidth
            val top = startY + r * cellHeight

            // Outer cell border
            canvas.drawRect(left, top, left + cellWidth, top + cellHeight, borderPaint)

            // Top centered title: Dokumentasi 1, Dokumentasi 2, ...
            val docNum = startIndex + idx + 1
            canvas.drawText("Dokumentasi $docNum", left + cellWidth / 2f, top + 13f, docHeaderPaint)

            // Caption is STRICTLY OPTIONAL (no forced "Dokumentasi Inspeksi Lapangan"!)
            val captionText = photo.note.trim()
            val hasCaption = captionText.isNotEmpty()
            val captionBoxH = if (hasCaption) (if (rows == 2) 28f else 22f) else 0f
            val bottomPad = if (hasCaption) captionBoxH + 10f else 8f

            val photoRect = RectF(
                left + 10f,
                top + 18f,
                left + cellWidth - 10f,
                top + cellHeight - bottomPad
            )
            drawBitmapFitCenter(canvas, photo.filePath, photoRect, maxDecode = 950)

            if (hasCaption) {
                val capLeft = left + 10f
                val capRight = left + cellWidth - 10f
                val capBottom = top + cellHeight - 5f
                val capTop = capBottom - captionBoxH
                canvas.drawRect(capLeft, capTop, capRight, capBottom, innerBorderPaint)

                val layout = StaticLayout.Builder
                    .obtain(captionText, 0, captionText.length, captionPaint, (capRight - capLeft - 8f).toInt().coerceAtLeast(20))
                    .setAlignment(Layout.Alignment.ALIGN_CENTER)
                    .setMaxLines(2)
                    .build()
                val textY = capTop + ((captionBoxH - layout.height) / 2f).coerceAtLeast(2f)
                canvas.save()
                canvas.translate(capLeft + 4f, textY)
                layout.draw(canvas)
                canvas.restore()
            }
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
        val colW = contentWidth / 2f
        val headerBg = Paint().apply { color = Color.parseColor("#F5F5F7"); style = Paint.Style.FILL }
        val borderPaint = Paint().apply { color = Color.parseColor("#94A3B8"); style = Paint.Style.STROKE; strokeWidth = 0.7f }
        val headText = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D1D1F")
            textSize = 8.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val capTitle = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D1D1F")
            textSize = 8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val capBody = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            textSize = 7.5f
        }

        canvas.drawRect(MARGIN_H, startY, MARGIN_H + colW, startY + headerH, headerBg)
        canvas.drawRect(MARGIN_H, startY, MARGIN_H + colW, startY + headerH, borderPaint)
        canvas.drawText("SEBELUM PERBAIKAN (BEFORE)", MARGIN_H + colW / 2f, startY + 13f, headText)

        val rightX = MARGIN_H + colW
        canvas.drawRect(rightX, startY, rightX + colW, startY + headerH, headerBg)
        canvas.drawRect(rightX, startY, rightX + colW, startY + headerH, borderPaint)
        canvas.drawText("SESUDAH PERBAIKAN (AFTER)", rightX + colW / 2f, startY + 13f, headText)

        val rowH = ((availableHeight - headerH) / 3f).coerceAtLeast(110f)

        pairs.forEachIndexed { idx, (before, after) ->
            val top = startY + headerH + idx * rowH
            val num = startIndex + idx + 1

            listOf(Pair(MARGIN_H, before), Pair(rightX, after)).forEach { (x, photo) ->
                canvas.drawRect(x, top, x + colW, top + rowH, borderPaint)
                if (photo != null) {
                    val hasNote = photo.note.isNotBlank()
                    val textReserve = if (hasNote) 36f else 18f
                    val photoRect = RectF(x + 6f, top + 6f, x + colW - 6f, top + rowH - textReserve)
                    drawBitmapFitCenter(canvas, photo.filePath, photoRect, maxDecode = 900)

                    val locLine = buildString {
                        append("$num. ")
                        if (photo.asLocation.isNotBlank()) append("${photo.asLocation} ")
                        append("[${photo.status}]")
                    }
                    canvas.drawText(locLine.take(44), x + 8f, top + rowH - textReserve + 12f, capTitle)

                    if (hasNote) {
                        val layout = StaticLayout.Builder
                            .obtain(photo.note.trim(), 0, photo.note.trim().length, capBody, (colW - 16f).toInt().coerceAtLeast(20))
                            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                            .setMaxLines(2)
                            .build()
                        canvas.save()
                        canvas.translate(x + 8f, top + rowH - textReserve + 16f)
                        layout.draw(canvas)
                        canvas.restore()
                    }
                } else {
                    canvas.drawText("-", x + colW / 2f, top + rowH / 2f, headText)
                }
            }
        }
    }

    private fun drawBitmapFitCenter(canvas: Canvas, filePath: String, targetRect: RectF, maxDecode: Int) {
        val file = File(filePath)
        if (!file.exists() || file.length() == 0L) return

        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(filePath, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return

        var sample = 1
        while (opts.outWidth / sample > maxDecode || opts.outHeight / sample > maxDecode) {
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

    private fun drawSignatureBlock(
        canvas: Canvas,
        config: ReportConfig,
        dateStr: String,
        topY: Float,
        contentWidth: Float
    ) {
        val colW = contentWidth / 2f
        val borderPaint = Paint().apply {
            color = Color.parseColor("#94A3B8")
            style = Paint.Style.STROKE
            strokeWidth = 0.7f
        }
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            textSize = 8f
            textAlign = Paint.Align.CENTER
        }
        val boldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D1D1F")
            textSize = 8.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        val boxH = 78f
        canvas.drawRect(MARGIN_H, topY, MARGIN_H + contentWidth, topY + boxH, borderPaint)
        canvas.drawLine(MARGIN_H + colW, topY, MARGIN_H + colW, topY + boxH, borderPaint)

        val leftCx = MARGIN_H + colW / 2f
        val rightCx = MARGIN_H + colW + colW / 2f

        canvas.drawText("Diperiksa Oleh,", leftCx, topY + 13f, labelPaint)
        canvas.drawText("Quality Control (Kontraktor)", leftCx, topY + 24f, boldPaint)
        canvas.drawText(config.qcName.ifBlank { "____________________" }, leftCx, topY + 62f, boldPaint)
        canvas.drawText(dateStr, leftCx, topY + 72f, labelPaint)

        canvas.drawText("Disetujui Oleh,", rightCx, topY + 13f, labelPaint)
        canvas.drawText("Konsultan Pengawas / MK", rightCx, topY + 24f, boldPaint)
        canvas.drawText(config.mkName.ifBlank { "____________________" }, rightCx, topY + 62f, boldPaint)
        canvas.drawText(dateStr, rightCx, topY + 72f, labelPaint)
    }

    private fun drawFooter(
        canvas: Canvas,
        pageNum: Int,
        totalPages: Int,
        contentWidth: Float,
        includeWatermark: Boolean
    ) {
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6E6E73")
            textSize = 7.2f
        }
        val rightPaint = TextPaint(footerPaint).apply { textAlign = Paint.Align.RIGHT }
        val y = PAGE_HEIGHT - 14f
        if (includeWatermark) {
            canvas.drawText("Dicetak otomatis via CamQC", MARGIN_H, y, footerPaint)
        }
        canvas.drawText("Halaman $pageNum dari $totalPages", MARGIN_H + contentWidth, y, rightPaint)
    }
}
