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
    val division: String,
    val itemName: String,
    val asLocation: String,
    val status: String,
    val latitude: Double?,
    val longitude: Double?,
    val timestamp: Long = System.currentTimeMillis()
)

object WatermarkProcessor {

    fun processAndSave(
        context: Context,
        tempPhotoFile: File,
        projectId: Long,
        groupId: Long,
        data: WatermarkData
    ): File {
        val rawBitmap = BitmapFactory.decodeFile(tempPhotoFile.absolutePath)
            ?: throw IllegalStateException("Gagal membaca file foto sementara")

        val rotatedBitmap = rotateBitmapIfRequired(rawBitmap, tempPhotoFile.absolutePath)
        if (rotatedBitmap !== rawBitmap) {
            rawBitmap.recycle()
        }

        // Resize agar ukuran file tetap ringan & tajam (max sisi terpanjang 1600px)
        val scaledBitmap = scaleBitmapMax(rotatedBitmap, 1600)
        if (scaledBitmap !== rotatedBitmap) {
            rotatedBitmap.recycle()
        }

        val mutableBitmap = scaledBitmap.copy(Bitmap.Config.ARGB_8888, true)
        scaledBitmap.recycle()

        drawQcWatermark(mutableBitmap, data)

        // Simpan ke direktori privat aplikasi per proyek & grup
        val baseDir = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir
        val targetDir = File(baseDir, "CamQC/P${projectId}/G${groupId}")
        if (!targetDir.exists()) targetDir.mkdirs()

        val timeTag = SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.US).format(Date(data.timestamp))
        val outFile = File(targetDir, "QC_${timeTag}.jpg")

        FileOutputStream(outFile).use { fos ->
            mutableBitmap.compress(Bitmap.CompressFormat.JPEG, 85, fos)
        }
        mutableBitmap.recycle()
        tempPhotoFile.delete()

        return outFile
    }

    private fun drawQcWatermark(bitmap: Bitmap, data: WatermarkData) {
        val canvas = Canvas(bitmap)
        val width = bitmap.width.toFloat()
        val height = bitmap.height.toFloat()

        val dateStr = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("id", "ID")).format(Date(data.timestamp))
        val gpsStr = if (data.latitude != null && data.longitude != null) {
            String.format(Locale.US, "%.5f, %.5f", data.latitude, data.longitude)
        } else {
            "GPS Offline"
        }

        val lines = listOf(
            data.projectName.uppercase(Locale.getDefault()),
            "[${data.division}] ${data.itemName}",
            "Lokasi/As: ${data.asLocation.ifBlank { "-" }}  |  Status: ${data.status}",
            "$dateStr  |  $gpsStr"
        )

        val baseTextSize = (width * 0.026f).coerceIn(20f, 44f)
        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = baseTextSize * 1.08f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(2f, 1f, 1f, Color.BLACK)
        }
        val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E3FDFD")
            textSize = baseTextSize
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            setShadowLayer(2f, 1f, 1f, Color.BLACK)
        }

        val lineSpacing = baseTextSize * 1.38f
        val paddingH = baseTextSize * 0.9f
        val paddingV = baseTextSize * 0.7f
        val margin = width * 0.025f

        var maxLineWidth = 0f
        lines.forEachIndexed { idx, line ->
            val p = if (idx == 0) titlePaint else bodyPaint
            maxLineWidth = maxOf(maxLineWidth, p.measureText(line))
        }

        val boxWidth = (maxLineWidth + paddingH * 2).coerceAtMost(width - margin * 2)
        val boxHeight = (lines.size * lineSpacing) + paddingV * 1.6f

        val left = margin
        val bottom = height - margin
        val top = bottom - boxHeight
        val right = left + boxWidth

        // Background semi-transparan dengan aksen garis teal di kiri
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(175, 15, 23, 42)
            style = Paint.Style.FILL
        }
        val rect = RectF(left, top, right, bottom)
        canvas.drawRoundRect(rect, 14f, 14f, bgPaint)

        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#71C9CE")
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(RectF(left, top, left + 10f, bottom), 6f, 6f, accentPaint)

        var y = top + paddingV + baseTextSize
        lines.forEachIndexed { idx, line ->
            val p = if (idx == 0) titlePaint else bodyPaint
            canvas.drawText(line, left + paddingH + 6f, y, p)
            y += lineSpacing
        }
    }

    private fun rotateBitmapIfRequired(bitmap: Bitmap, filePath: String): Bitmap {
        val exif = ExifInterface(filePath)
        val orientation = exif.getAttributeInt(
            ExifInterface.TAG_ORIENTATION,
            ExifInterface.ORIENTATION_NORMAL
        )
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
