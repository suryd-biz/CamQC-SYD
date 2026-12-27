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

enum class PhotoOrientationMode(val label: String) {
    LANDSCAPE("Landscape (Default)"),
    PORTRAIT("Portrait")
}

enum class PdfCompressionMode(val label: String, val maxPhotoPx: Int) {
    TINGGI("Tinggi (Cetak)", 760),
    SEIMBANG("Seimbang (Rekomendasi)", 560),
    RINGAN("Ringan / WA (Kecil)", 420)
}

data class ReportConfig(
    val projectName: String = "",
    val projectLocation: String = "",
    val activityName: String = "",
    val title: String = "DOKUMENTASI CEKLIS PEKERJAAN",
    val docNumber: String = "",
    val reportDate: String = "",
    val qcName: String = "Quality Control",
    val mkName: String = "Konsultan Pengawas / MK",
    val layoutMode: PdfLayoutMode = PdfLayoutMode.GRID_2X3,
    val photoOrientation: PhotoOrientationMode = PhotoOrientationMode.LANDSCAPE,
    val photoOrientations: Map<Long, PhotoOrientationMode> = emptyMap(),
    val compressionMode: PdfCompressionMode = PdfCompressionMode.SEIMBANG,
    val logoOwnerPath: String? = null,
    val logoConsultantPath: String? = null,
    val logoContractorPath: String? = null,
    val includeSignature: Boolean = false,
    val includeFooterWatermark: Boolean = false,
    val customFooterText: String = "Dicetak otomatis via CamQC"
)

object PdfReportGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_H = 26f
    private const val MARGIN_TOP = 24f
    private const val MARGIN_BOTTOM = 24f

    fun generate(
        context: Context,
        project: ProjectEntity,
        group: InspectionGroupEntity,
        photos: List<PhotoRecordEntity>,
        config: ReportConfig
    ): File {
        val validPhotos = photos.filter { File(it.filePath).let { f -> f.exists() && f.length() > 0L } }
        require(validPhotos.isNotEmpty()) { "Tidak ada file foto valid untuk di-export." }

        val effProjectName = config.projectName.ifBlank { project.name }
        val effLocation = config.projectLocation.ifBlank { project.location }
        val effActivity = config.activityName.ifBlank { group.itemName }
        val effectiveDate = config.reportDate.ifBlank {
            SimpleDateFormat("EEEE / dd MMMM yyyy", Locale("id", "ID")).format(Date())
        }

        val document = PdfDocument()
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

            // Kop Header Lengkap + Judul Berbingkai Penuh di setiap halaman (menyatu tanpa celah dengan grid foto)
            val cursorY = drawOfficialKopHeader(
                canvas = canvas,
                projectName = effProjectName,
                location = effLocation,
                activityName = effActivity,
                workType = group.division,
                config = config,
                dateStr = effectiveDate,
                startY = MARGIN_TOP,
                contentWidth = contentWidth
            )

            val isLastPage = (pageIndex == totalPages - 1)
            val signatureReserve = if (isLastPage && config.includeSignature) 84f else 0f
            val footerReserve = 16f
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
                        availableHeight = availableHeight,
                        config = config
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
                        availableHeight = availableHeight,
                        config = config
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
                        availableHeight = availableHeight,
                        config = config
                    )
                }
            }

            if (isLastPage && config.includeSignature) {
                drawSignatureBlock(
                    canvas = canvas,
                    config = config,
                    dateStr = effectiveDate,
                    topY = PAGE_HEIGHT - MARGIN_BOTTOM - footerReserve - 80f,
                    contentWidth = contentWidth
                )
            }

            drawFooter(canvas, pageIndex + 1, totalPages, contentWidth, config.includeFooterWatermark, config.customFooterText)
            document.finishPage(page)
        }

        val outDir = File(
            context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir,
            "CamQC"
        )
        if (!outDir.exists()) outDir.mkdirs()

        val safeItem = effActivity.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(28)
        val timeTag = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val outFile = File(outDir, "QC_${safeItem}_${timeTag}.pdf")

        FileOutputStream(outFile).use { fos -> document.writeTo(fos) }
        document.close()

        PublicStorageHelper.saveDocumentToPublicDocuments(
            context = context,
            sourceFile = outFile,
            mimeType = "application/pdf"
        )
        return outFile
    }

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
        for (a in remainingAfters) {
            result.add(Pair(null, a))
        }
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
        projectName: String,
        location: String,
        activityName: String,
        workType: String,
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
        val titleBgPaint = Paint().apply {
            color = Color.parseColor("#F8FAFC")
            style = Paint.Style.FILL
        }
        val rolePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#334155")
            textSize = 6.8f
        }
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D1D1F")
            textSize = 8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val valuePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D1D1F")
            textSize = 8f
        }
        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D1D1F")
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }

        // 1. 3-Column Logo Bar: Owner | Konsultan MK | Kontraktor Pelaksana
        val logoBarH = 52f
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
                drawLogoCompressed(canvas, logoPath, rect, maxPx = 280)
            }
        }

        // 2. Metadata Rows
        val metaTop = startY + logoBarH
        val rowH = 14.5f
        val hasDocNo = config.docNumber.isNotBlank()
        val metaRows = if (hasDocNo) 3 else 2
        val metaH = rowH * metaRows
        val midX = MARGIN_H + contentWidth * 0.50f

        canvas.drawRect(MARGIN_H, metaTop, MARGIN_H + contentWidth, metaTop + metaH, borderPaint)
        canvas.drawLine(midX, metaTop, midX, metaTop + metaH, borderPaint)

        canvas.drawText("Proyek", MARGIN_H + 5f, metaTop + 10.5f, labelPaint)
        canvas.drawText(": ${projectName.take(40)}", MARGIN_H + 66f, metaTop + 10.5f, valuePaint)
        canvas.drawText("Lokasi", midX + 5f, metaTop + 10.5f, labelPaint)
        canvas.drawText(": ${location.take(36)}", midX + 66f, metaTop + 10.5f, valuePaint)

        canvas.drawText("Hari / Tanggal", MARGIN_H + 5f, metaTop + rowH + 10.5f, labelPaint)
        canvas.drawText(": ${dateStr.take(38)}", MARGIN_H + 66f, metaTop + rowH + 10.5f, valuePaint)
        canvas.drawText("Kegiatan", midX + 5f, metaTop + rowH + 10.5f, labelPaint)
        canvas.drawText(": ${activityName.take(36)}", midX + 66f, metaTop + rowH + 10.5f, valuePaint)

        if (hasDocNo) {
            canvas.drawText("No. Dokumen", MARGIN_H + 5f, metaTop + rowH * 2f + 10.5f, labelPaint)
            canvas.drawText(": ${config.docNumber.take(38)}", MARGIN_H + 66f, metaTop + rowH * 2f + 10.5f, valuePaint)
            canvas.drawText("Jenis Pekerjaan", midX + 5f, metaTop + rowH * 2f + 10.5f, labelPaint)
            canvas.drawText(": $workType", midX + 66f, metaTop + rowH * 2f + 10.5f, valuePaint)
        }

        // 3. Document Title Banner — FULL RECTANGLE BORDER (kiri, kanan, atas, bawah menyatu rapi!)
        val titleTop = metaTop + metaH
        val titleH = 22f
        canvas.drawRect(MARGIN_H, titleTop, MARGIN_H + contentWidth, titleTop + titleH, titleBgPaint)
        canvas.drawRect(MARGIN_H, titleTop, MARGIN_H + contentWidth, titleTop + titleH, borderPaint)
        canvas.drawText(
            config.title.uppercase(Locale.getDefault()),
            MARGIN_H + contentWidth / 2f,
            titleTop + 15f,
            titlePaint
        )

        return titleTop + titleH
    }

    private fun drawOfficialGrid(
        canvas: Canvas,
        items: List<PhotoRecordEntity>,
        startIndex: Int,
        cols: Int,
        rows: Int,
        startY: Float,
        contentWidth: Float,
        availableHeight: Float,
        config: ReportConfig
    ) {
        val cellWidth = contentWidth / cols
        val cellHeight = availableHeight / rows

        val borderPaint = Paint().apply {
            color = Color.parseColor("#64748B")
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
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
            textSize = if (rows == 2) 8.3f else 7.6f
        }

        items.forEachIndexed { idx, photo ->
            val r = idx / cols
            val c = idx % cols
            val left = MARGIN_H + c * cellWidth
            val top = startY + r * cellHeight

            canvas.drawRect(left, top, left + cellWidth, top + cellHeight, borderPaint)

            val docNum = startIndex + idx + 1
            canvas.drawText("Dokumentasi $docNum", left + cellWidth / 2f, top + 12f, docHeaderPaint)

            val captionText = photo.note.trim()
            val hasCaption = captionText.isNotEmpty()
            val captionBoxH = if (hasCaption) (if (rows == 2) 22f else 18f) else 0f
            val bottomPad = if (hasCaption) captionBoxH + 6f else 6f

            val rawPhotoArea = RectF(
                left + 6f,
                top + 16f,
                left + cellWidth - 6f,
                top + cellHeight - bottomPad
            )
            val orient = config.photoOrientations[photo.id] ?: config.photoOrientation
            val framedRect = computeOrientedRect(rawPhotoArea, orient)
            drawPhotoCompressedCenterCrop(
                canvas = canvas,
                filePath = photo.filePath,
                targetRect = framedRect,
                maxOutputPx = config.compressionMode.maxPhotoPx
            )

            if (hasCaption) {
                val capLeft = left + 4f
                val capRight = left + cellWidth - 4f
                val capBottom = top + cellHeight - 3f
                val capTop = capBottom - captionBoxH
                canvas.drawRect(capLeft, capTop, capRight, capBottom, innerBorderPaint)

                val layout = StaticLayout.Builder
                    .obtain(captionText, 0, captionText.length, captionPaint, (capRight - capLeft - 6f).toInt().coerceAtLeast(20))
                    .setAlignment(Layout.Alignment.ALIGN_CENTER)
                    .setMaxLines(2)
                    .build()
                val textY = capTop + ((captionBoxH - layout.height) / 2f).coerceAtLeast(1f)
                canvas.save()
                canvas.translate(capLeft + 3f, textY)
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
        availableHeight: Float,
        config: ReportConfig
    ) {
        val headerH = 19f
        val colW = contentWidth / 2f
        val headerBg = Paint().apply { color = Color.parseColor("#F5F5F7"); style = Paint.Style.FILL }
        val borderPaint = Paint().apply { color = Color.parseColor("#64748B"); style = Paint.Style.STROKE; strokeWidth = 0.8f }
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
            textSize = 7.4f
        }

        canvas.drawRect(MARGIN_H, startY, MARGIN_H + colW, startY + headerH, headerBg)
        canvas.drawRect(MARGIN_H, startY, MARGIN_H + colW, startY + headerH, borderPaint)
        canvas.drawText("SEBELUM PERBAIKAN (BEFORE)", MARGIN_H + colW / 2f, startY + 13f, headText)

        val rightX = MARGIN_H + colW
        canvas.drawRect(rightX, startY, rightX + colW, startY + headerH, headerBg)
        canvas.drawRect(rightX, startY, rightX + colW, startY + headerH, borderPaint)
        canvas.drawText("SESUDAH PERBAIKAN (AFTER)", rightX + colW / 2f, startY + 13f, headText)

        val rowH = ((availableHeight - headerH) / 3f).coerceAtLeast(105f)

        pairs.forEachIndexed { idx, (before, after) ->
            val top = startY + headerH + idx * rowH
            val num = startIndex + idx + 1

            listOf(Pair(MARGIN_H, before), Pair(rightX, after)).forEach { (x, photo) ->
                canvas.drawRect(x, top, x + colW, top + rowH, borderPaint)
                if (photo != null) {
                    val hasNote = photo.note.isNotBlank()
                    val textReserve = if (hasNote) 30f else 15f
                    val rawRect = RectF(x + 5f, top + 5f, x + colW - 5f, top + rowH - textReserve)
                    val orient = config.photoOrientations[photo.id] ?: config.photoOrientation
                    val framedRect = computeOrientedRect(rawRect, orient)
                    drawPhotoCompressedCenterCrop(
                        canvas = canvas,
                        filePath = photo.filePath,
                        targetRect = framedRect,
                        maxOutputPx = config.compressionMode.maxPhotoPx
                    )

                    val locLine = buildString {
                        append("$num. ")
                        if (photo.asLocation.isNotBlank()) append("${photo.asLocation} ")
                        append("[${photo.status}]")
                    }
                    canvas.drawText(locLine.take(44), x + 5f, top + rowH - textReserve + 10f, capTitle)

                    if (hasNote) {
                        val layout = StaticLayout.Builder
                            .obtain(photo.note.trim(), 0, photo.note.trim().length, capBody, (colW - 10f).toInt().coerceAtLeast(20))
                            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                            .setMaxLines(2)
                            .build()
                        canvas.save()
                        canvas.translate(x + 5f, top + rowH - textReserve + 13f)
                        layout.draw(canvas)
                        canvas.restore()
                    }
                } else {
                    canvas.drawText("-", x + colW / 2f, top + rowH / 2f, headText)
                }
            }
        }
    }

    private fun computeOrientedRect(area: RectF, mode: PhotoOrientationMode): RectF {
        val targetRatio = when (mode) {
            PhotoOrientationMode.LANDSCAPE -> 4f / 3f
            PhotoOrientationMode.PORTRAIT -> 3f / 4f
        }
        val areaW = area.width()
        val areaH = area.height()
        val areaRatio = areaW / areaH.coerceAtLeast(1f)

        return if (areaRatio > targetRatio) {
            val w = areaH * targetRatio
            val left = area.left + (areaW - w) / 2f
            RectF(left, area.top, left + w, area.bottom)
        } else {
            val h = areaW / targetRatio
            val top = area.top + (areaH - h) / 2f
            RectF(area.left, top, area.right, top + h)
        }
    }

    /**
     * SMART PDF COMPRESSION:
     * 1. Pre-crop & scale ke dimensi tepat sesuai tingkat kompresi (420px / 560px / 760px).
     * 2. Render ke Bitmap RGB_565 opaque (tanpa alpha channel!) agar engine Skia PDF Android
     *    tidak jatuh ke mode lossless-Flate yang membengkakkan ukuran file menjadi 9 MB+.
     * Hasil: Ukuran PDF turun drastis hingga 75-85% (~0.8 - 1.8 MB) namun tetap tajam saat di-zoom/cetak!
     */
    private fun drawPhotoCompressedCenterCrop(
        canvas: Canvas,
        filePath: String,
        targetRect: RectF,
        maxOutputPx: Int
    ) {
        val file = File(filePath)
        if (!file.exists() || file.length() == 0L) return

        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(filePath, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return

        var sample = 1
        while (opts.outWidth / sample > maxOutputPx * 2 || opts.outHeight / sample > maxOutputPx * 2) {
            sample *= 2
        }
        val decoded = BitmapFactory.decodeFile(
            filePath,
            BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.RGB_565
            }
        ) ?: return

        val dstRatio = targetRect.width() / targetRect.height().coerceAtLeast(1f)
        val outW: Int
        val outH: Int
        if (dstRatio >= 1f) {
            outW = maxOutputPx
            outH = (maxOutputPx / dstRatio).toInt().coerceAtLeast(1)
        } else {
            outH = maxOutputPx
            outW = (maxOutputPx * dstRatio).toInt().coerceAtLeast(1)
        }

        val bmpW = decoded.width.toFloat()
        val bmpH = decoded.height.toFloat()
        val bmpRatio = bmpW / bmpH

        val srcRect = if (bmpRatio > dstRatio) {
            val cropW = (bmpH * dstRatio).toInt()
            val left = ((decoded.width - cropW) / 2).coerceAtLeast(0)
            Rect(left, 0, (left + cropW).coerceAtMost(decoded.width), decoded.height)
        } else {
            val cropH = (bmpW / dstRatio).toInt()
            val top = ((decoded.height - cropH) / 2).coerceAtLeast(0)
            Rect(0, top, decoded.width, (top + cropH).coerceAtMost(decoded.height))
        }

        // Buat bitmap RGB_565 tepat ukuran cetak (100% opaque, hemat memori & ukuran PDF)
        val compactBmp = Bitmap.createBitmap(outW, outH, Bitmap.Config.RGB_565)
        compactBmp.setHasAlpha(false)
        val tempCanvas = Canvas(compactBmp)
        tempCanvas.drawColor(Color.WHITE)
        tempCanvas.drawBitmap(decoded, srcRect, Rect(0, 0, outW, outH), Paint(Paint.FILTER_BITMAP_FLAG))
        decoded.recycle()

        canvas.drawBitmap(compactBmp, null, targetRect, Paint(Paint.FILTER_BITMAP_FLAG))
        compactBmp.recycle()
    }

    private fun drawLogoCompressed(canvas: Canvas, filePath: String, targetRect: RectF, maxPx: Int) {
        val file = File(filePath)
        if (!file.exists() || file.length() == 0L) return

        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(filePath, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return

        var sample = 1
        while (opts.outWidth / sample > maxPx * 2 || opts.outHeight / sample > maxPx * 2) {
            sample *= 2
        }
        val bmp = BitmapFactory.decodeFile(filePath, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return

        val ratio = minOf(maxPx.toFloat() / bmp.width, maxPx.toFloat() / bmp.height, 1f)
        val w = (bmp.width * ratio).toInt().coerceAtLeast(1)
        val h = (bmp.height * ratio).toInt().coerceAtLeast(1)

        // Flatten logo PNG ke background putih RGB_565 agar kop ringan di PDF
        val flat = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565)
        flat.setHasAlpha(false)
        val c = Canvas(flat)
        c.drawColor(Color.WHITE)
        c.drawBitmap(bmp, null, Rect(0, 0, w, h), Paint(Paint.FILTER_BITMAP_FLAG))
        bmp.recycle()

        val bmpRatio = w.toFloat() / h.toFloat()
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
        canvas.drawBitmap(flat, null, dstRect, Paint(Paint.FILTER_BITMAP_FLAG))
        flat.recycle()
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
            color = Color.parseColor("#64748B")
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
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

        val boxH = 76f
        canvas.drawRect(MARGIN_H, topY, MARGIN_H + contentWidth, topY + boxH, borderPaint)
        canvas.drawLine(MARGIN_H + colW, topY, MARGIN_H + colW, topY + boxH, borderPaint)

        val leftCx = MARGIN_H + colW / 2f
        val rightCx = MARGIN_H + colW + colW / 2f

        canvas.drawText("Diperiksa Oleh,", leftCx, topY + 12f, labelPaint)
        canvas.drawText("Quality Control (Kontraktor)", leftCx, topY + 23f, boldPaint)
        canvas.drawText(config.qcName.ifBlank { "____________________" }, leftCx, topY + 60f, boldPaint)
        canvas.drawText(dateStr, leftCx, topY + 70f, labelPaint)

        canvas.drawText("Disetujui Oleh,", rightCx, topY + 12f, labelPaint)
        canvas.drawText("Konsultan Pengawas / MK", rightCx, topY + 23f, boldPaint)
        canvas.drawText(config.mkName.ifBlank { "____________________" }, rightCx, topY + 60f, boldPaint)
        canvas.drawText(dateStr, rightCx, topY + 70f, labelPaint)
    }

    private fun drawFooter(
        canvas: Canvas,
        pageNum: Int,
        totalPages: Int,
        contentWidth: Float,
        includeWatermark: Boolean,
        customFooterText: String
    ) {
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#6E6E73")
            textSize = 7.2f
        }
        val rightPaint = TextPaint(footerPaint).apply { textAlign = Paint.Align.RIGHT }
        val y = PAGE_HEIGHT - 12f
        if (includeWatermark && customFooterText.isNotBlank()) {
            canvas.drawText(customFooterText.take(80), MARGIN_H, y, footerPaint)
        }
        canvas.drawText("Halaman $pageNum dari $totalPages", MARGIN_H + contentWidth, y, rightPaint)
    }
}
