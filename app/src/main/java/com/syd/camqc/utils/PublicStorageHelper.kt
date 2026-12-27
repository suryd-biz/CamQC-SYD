package com.syd.camqc.utils

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

/**
 * Menyimpan salinan foto & dokumen laporan (PDF/Excel/ZIP) ke folder publik:
 * - Foto     : Penyimpanan Internal / Pictures / CamQC / <Proyek> / <Kegiatan> /
 * - Laporan  : Penyimpanan Internal / Documents / CamQC /
 * - Backup   : Penyimpanan Internal / Documents / CamQC / Backups /
 *
 * Menggunakan MediaStore pada Android 10–15 (API 29+) sehingga 100% bisa dibuka & disalin
 * lewat File Manager / kabel USB ke laptop TANPA izin penyimpanan khusus.
 */
object PublicStorageHelper {

    private fun sanitizeFolderName(raw: String, fallback: String): String {
        val cleaned = raw
            .replace(Regex("[^a-zA-Z0-9 _-]"), "_")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(40)
        return cleaned.ifBlank { fallback }
    }

    fun savePhotoToPublicPictures(
        context: Context,
        sourceFile: File,
        projectName: String,
        itemName: String
    ) {
        if (!sourceFile.exists() || sourceFile.length() == 0L) return
        val safeProject = sanitizeFolderName(projectName, "Proyek")
        val safeItem = sanitizeFolderName(itemName, "Dokumentasi")
        val relativePath = "${Environment.DIRECTORY_PICTURES}/CamQC/$safeProject/$safeItem"

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, sourceFile.name)
                    put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(sourceFile).use { input -> input.copyTo(out) }
                    }
                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } catch (e: Exception) {
                    resolver.delete(uri, null, null)
                }
            } else {
                @Suppress("DEPRECATION")
                val pubRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES)
                val targetDir = File(pubRoot, "CamQC/$safeProject/$safeItem")
                if (!targetDir.exists()) targetDir.mkdirs()
                val dest = File(targetDir, sourceFile.name)
                FileInputStream(sourceFile).use { input ->
                    FileOutputStream(dest).use { out -> input.copyTo(out) }
                }
            }
        }
    }

    fun saveDocumentToPublicDocuments(
        context: Context,
        sourceFile: File,
        mimeType: String,
        subFolder: String = ""
    ) {
        if (!sourceFile.exists() || sourceFile.length() == 0L) return
        val cleanSub = if (subFolder.isNotBlank()) "/${sanitizeFolderName(subFolder, "Lainnya")}" else ""
        val relativePath = "${Environment.DIRECTORY_DOCUMENTS}/CamQC$cleanSub"

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val values = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, sourceFile.name)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                    put(MediaStore.MediaColumns.IS_PENDING, 1)
                }
                val collection = MediaStore.Files.getContentUri("external")
                val uri = resolver.insert(collection, values) ?: return
                try {
                    resolver.openOutputStream(uri)?.use { out ->
                        FileInputStream(sourceFile).use { input -> input.copyTo(out) }
                    }
                    values.clear()
                    values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                } catch (e: Exception) {
                    resolver.delete(uri, null, null)
                }
            } else {
                @Suppress("DEPRECATION")
                val pubRoot = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
                val targetDir = File(pubRoot, "CamQC$cleanSub")
                if (!targetDir.exists()) targetDir.mkdirs()
                val dest = File(targetDir, sourceFile.name)
                FileInputStream(sourceFile).use { input ->
                    FileOutputStream(dest).use { out -> input.copyTo(out) }
                }
            }
        }
    }
}
