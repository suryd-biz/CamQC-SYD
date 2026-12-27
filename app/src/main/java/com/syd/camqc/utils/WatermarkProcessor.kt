package com.syd.camqc.utils

import android.content.Context
import android.graphics.*
import android.os.Environment
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*

data class WatermarkData(
    val projectName: String,
    val workType: String,
    val itemName: String,
    val asLocation: String,
    val status: String,
    val latitude: Double?,
    val longitude: Double?,
    val timestamp: Long = System.currentTimeMillis()
)

object WatermarkProcessor {

    private const val MAX_OUTPUT_DIMENSION = 1600

    fun processAndSave(
        context: Context,
        rawPhotoFile: File,
        projectId: Long,
        groupId: Long,
        data: WatermarkData
    ): File {
        require(rawPhotoFile.exists() && rawPhotoFile.length() > 0L) {
            "File foto mentah tidak ditemukan atau kosong"
        }

        val orientation = try {
            ExifInterface(rawPhotoFile.absolutePath).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }

        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(rawPhotoFile.absolutePath, boundsOpts)
        val rawW = boundsOpts.outWidth
        val rawH = boundsOpts.outHeight
        if (rawW <= 0 || rawH <= 0) {
            throw IllegalStateException("Dimensi foto tidak valid")
        }

        var inSampleSize = 1
        while ((rawW / inSampleSize) > MAX_OUTPUT_DIMENSION * 2 ||
            (rawH / inSampleSize) > MAX_OUTPUT_DIMENSION * 2
        ) {
            inSampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decodedBitmap = BitmapFactory.decodeFile(rawPhotoFile.absolutePath, decodeOpts)
            ?: throw IllegalStateException("Gagal mendekode file foto")

        val rotatedBitmap = rotateBitmap(decodedBitmap, orientation)
        if (rotatedBitmap !== decodedBitmap) decodedBitmap.recycle()

        val scaledBitmap = scaleBitmapMax(rotatedBitmap, MAX_OUTPUT_DIMENSION)
        if (scaledBitmap !== rotatedBitmap) rotatedBitmap.recycle()

        val mutableBitmap = if (scaledBitmap.isMutable) {
            scaledBitmap
        } else {
            val copy = scaledBitmap.copy(Bitmap.Config.ARGB_8888, true)
            scaledBitmap.recycle()
            copy
        }

        drawQcWatermark(context, mutableBitmap, data)
        if (PrefsManager.getShowWatermarkLogo(context)) {
            drawLogoWatermark(context, mutableBitmap)
        }

        val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir
        val targetDir = File(baseDir, "CamQC/P${projectId}/G${groupId}")
        if (!targetDir.exists()) targetDir.mkdirs()

        val timeTag = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date(data.timestamp))
        val uniqueSuffix = UUID.randomUUID().toString().take(4)
        val tmpFile = File(targetDir, "QC_${timeTag}_${uniqueSuffix}.tmp")
        val finalFile = File(targetDir, "QC_${timeTag}_${uniqueSuffix}.jpg")

        FileOutputStream(tmpFile).use { fos ->
            val ok = mutableBitmap.compress(Bitmap.CompressFormat.JPEG, 86, fos)
            fos.flush()
            if (!ok) throw IllegalStateException("Gagal mengompresi foto JPEG")
        }
        mutableBitmap.recycle()

        if (!tmpFile.renameTo(finalFile)) {
            tmpFile.copyTo(finalFile, overwrite = true)
            tmpFile.delete()
        }

        if (!finalFile.exists() || finalFile.length() == 0L) {
            throw IllegalStateException("Verifikasi file hasil gagal")
        }

        PublicStorageHelper.savePhotoToPublicPictures(
            context = context,
            sourceFile = finalFile,
            projectName = data.projectName,
            itemName = data.itemName
        )

        rawPhotoFile.delete()
        return finalFile
    }

    /**
     * Menempelkan logo pada foto sesuai pengaturan:
     * - Sumber: Sesuai Kop Surat (Owner/MK/Kontraktor) atau Logo Manual
     * - Posisi: Kiri Atas, Kanan Atas, Kiri Bawah, atau Kanan Bawah
     * - Margin: Dapat diatur (1% - 12% dari sisi pendek foto)
     */
    private fun drawLogoWatermark(context: Context, bitmap: Bitmap) {
        val source = PrefsManager.getWatermarkLogoSource(context)
        val paths = when (source) {
            WatermarkLogoSource.MANUAL -> listOfNotNull(PrefsManager.getLogoManualPath(context))
            WatermarkLogoSource.KOP_SURAT -> listOfNotNull(
                PrefsManager.getLogoOwnerPath(context),
                PrefsManager.getLogoConsultantPath(context),
                PrefsManager.getLogoContractorPath(context)
            )
        }.filter { File(it).let { f -> f.exists() && f.length() > 0L } }

        if (paths.isEmpty()) return

        val loadedLogos = paths.mapNotNull { path -> BitmapFactory.decodeFile(path) }
        if (loadedLogos.isEmpty()) return

        val canvas = Canvas(bitmap)
        val width = bitmap.width.toFloat()
        val height = bitmap.height.toFloat()
        val shortSide = minOf(width, height)

        val marginPct = PrefsManager.getWatermarkLogoMarginPct(context) / 100f
        val margin = shortSide * marginPct
        val pos = PrefsManager.getWatermarkLogoPosition(context)

        val targetLogoH = (shortSide * 0.068f).coerceIn(36f, 88f)
        val gap = targetLogoH * 0.24f
        val padH = targetLogoH * 0.26f
        val padV = targetLogoH * 0.16f

        val maxSingleLogoW = if (loadedLogos.size == 1) width * 0.35f else width * 0.22f
        val scaledWidths = loadedLogos.map { bmp ->
            val ratio = bmp.width.toFloat() / bmp.height.toFloat().coerceAtLeast(1f)
            (targetLogoH * ratio).coerceAtMost(maxSingleLogoW)
        }

        val totalLogosW = scaledWidths.sum() + gap * (loadedLogos.size - 1)
        val boxW = (totalLogosW + padH * 2).coerceAtMost(width - margin * 2)
        val boxH = targetLogoH + padV * 2

        val left = when (pos) {
            WatermarkPosition.TOP_LEFT, WatermarkPosition.BOTTOM_LEFT -> margin
            WatermarkPosition.TOP_RIGHT, WatermarkPosition.BOTTOM_RIGHT -> (width - margin - boxW).coerceAtLeast(margin)
        }
        val top = when (pos) {
            WatermarkPosition.TOP_LEFT, WatermarkPosition.TOP_RIGHT -> margin
            WatermarkPosition.BOTTOM_LEFT, WatermarkPosition.BOTTOM_RIGHT -> (height - margin - boxH).coerceAtLeast(margin)
        }
        val right = left + boxW
        val bottom = top + boxH

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(235, 255, 255, 255)
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(RectF(left, top, right, bottom), 10f, 10f, bgPaint)

        var curX = left + padH
        val imgPaint = Paint(Paint.FILTER_BITMAP_FLAG)
        loadedLogos.forEachIndexed { idx, bmp ->
            val w = scaledWidths[idx]
            val dst = RectF(curX, top + padV, curX + w, top + padV + targetLogoH)
            canvas.drawBitmap(bmp, null, dst, imgPaint)
            bmp.recycle()
            curX += w + gap
        }
    }

    private fun drawQcWatermark(context: Context, bitmap: Bitmap, data: WatermarkData) {
        val canvas = Canvas(bitmap)
        val width = bitmap.width.toFloat()
        val height = bitmap.height.toFloat()
        val shortSide = minOf(width, height)

        val showProject = PrefsManager.getShowProject(context)
        val showGps = PrefsManager.getShowGps(context)
        val position = PrefsManager.getWatermarkPosition(context)

        val dateStr = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale("id", "ID")).format(Date(data.timestamp))
        val gpsStr = if (data.latitude != null && data.longitude != null) {
            String.format(Locale.US, "%.5f, %.5f", data.latitude, data.longitude)
        } else {
            "GPS Offline"
        }

        val lines = mutableListOf<String>()
        if (showProject && data.projectName.isNotBlank()) {
            lines.add(data.projectName.uppercase(Locale.getDefault()))
        }
        lines.add("[${data.workType}] ${data.itemName}")
        val locPart = if (data.asLocation.isNotBlank()) "Lokasi/As: ${data.asLocation}  |  " else ""
        lines.add("${locPart}Status: ${data.status}")
        lines.add(if (showGps) "$dateStr  |  $gpsStr" else dateStr)

        val baseTextSize = (shortSide * 0.028f).coerceIn(20f, 40f)
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = baseTextSize * 1.06f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setShadowLayer(2f, 1f, 1f, Color.BLACK)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#F5F5F7")
            textSize = baseTextSize
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            setShadowLayer(2f, 1f, 1f, Color.BLACK)
        }

        val lineSpacing = baseTextSize * 1.38f
        val paddingH = baseTextSize * 0.9f
        val paddingV = baseTextSize * 0.7f
        val margin = shortSide * 0.025f

        var maxLineWidth = 0f
        lines.forEachIndexed { idx, line ->
            val p = if (idx == 0 && showProject) titlePaint else bodyPaint
            maxLineWidth = maxOf(maxLineWidth, p.measureText(line))
        }

        val boxWidth = (maxLineWidth + paddingH * 2).coerceAtMost(width - margin * 2)
        val boxHeight = (lines.size * lineSpacing) + paddingV * 1.6f

        val left = when (position) {
            WatermarkPosition.BOTTOM_LEFT, WatermarkPosition.TOP_LEFT -> margin
            WatermarkPosition.BOTTOM_RIGHT, WatermarkPosition.TOP_RIGHT -> width - margin - boxWidth
        }
        val top = when (position) {
            WatermarkPosition.TOP_LEFT, WatermarkPosition.TOP_RIGHT -> margin
            WatermarkPosition.BOTTOM_LEFT, WatermarkPosition.BOTTOM_RIGHT -> height - margin - boxHeight
        }
        val right = left + boxWidth
        val bottom = top + boxHeight

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(180, 29, 29, 31)
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(RectF(left, top, right, bottom), 14f, 14f, bgPaint)

        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#2997FF")
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(RectF(left, top, left + 8f, bottom), 6f, 6f, accentPaint)

        var y = top + paddingV + baseTextSize
        lines.forEachIndexed { idx, line ->
            val p = if (idx == 0 && showProject) titlePaint else bodyPaint
            canvas.drawText(line, left + paddingH + 6f, y, p)
            y += lineSpacing
        }
    }

    private fun rotateBitmap(bitmap: Bitmap, orientation: Int): Bitmap {
        val degrees = when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (degrees == 0f) return bitmap
        val matrix = Matrix().apply { postRotate(degrees) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleBitmapMax(bitmap: Bitmap, maxSide: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val maxDim = maxOf(w, h)
        if (maxDim <= maxSide) return bitmap
        val ratio = maxSide.toFloat() / maxDim.toFloat()
        return Bitmap.createScaledBitmap(bitmap, (w * ratio).toInt(), (h * ratio).toInt(), true)
    }
}
