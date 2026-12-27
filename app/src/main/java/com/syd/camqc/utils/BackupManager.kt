package com.syd.camqc.utils

import android.content.Context
import android.net.Uri
import android.os.Environment
import com.syd.camqc.data.local.AppDatabase
import java.io.*
import java.text.SimpleDateFormat
import java.util.*
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object BackupManager {

    private const val DB_NAME = "camqc_database.db"

    fun createBackupZip(context: Context): File {
        try {
            val db = AppDatabase.getInstance(context).openHelper.writableDatabase
            db.query("PRAGMA wal_checkpoint(FULL)").close()
        } catch (_: Exception) {}

        val outDir = File(
            context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir,
            "CamQC/Backups"
        )
        if (!outDir.exists()) outDir.mkdirs()

        val timeTag = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val zipFile = File(outDir, "CamQC_Backup_${timeTag}.zip")

        val dbFile = context.getDatabasePath(DB_NAME)
        val picBase = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir
        val photosDir = File(picBase, "CamQC")

        ZipOutputStream(BufferedOutputStream(FileOutputStream(zipFile))).use { zos ->
            if (dbFile.exists()) {
                addFileToZip(zos, dbFile, "db/$DB_NAME")
            }
            if (photosDir.exists()) {
                addDirectoryToZip(zos, photosDir, "photos")
            }
        }
        // Simpan salinan ke folder publik Documents/CamQC/Backups/ agar aman & mudah disalin
        PublicStorageHelper.saveDocumentToPublicDocuments(
            context = context,
            sourceFile = zipFile,
            mimeType = "application/zip",
            subFolder = "Backups"
        )
        return zipFile
    }

    fun restoreBackupZip(context: Context, zipUri: Uri): Int {
        val dbFile = context.getDatabasePath(DB_NAME)
        val dbWal = File(dbFile.parentFile, "$DB_NAME-wal")
        val dbShm = File(dbFile.parentFile, "$DB_NAME-shm")

        val picBase = context.getExternalFilesDir(Environment.DIRECTORY_PICTURES) ?: context.filesDir
        val photosDir = File(picBase, "CamQC")
        if (!photosDir.exists()) photosDir.mkdirs()
        val canonicalPhotosRoot = photosDir.canonicalPath + File.separator

        var restoredCount = 0
        context.contentResolver.openInputStream(zipUri)?.use { input ->
            ZipInputStream(BufferedInputStream(input)).use { zis ->
                var entry: ZipEntry? = zis.nextEntry
                while (entry != null) {
                    val name = entry.name
                    if (!entry.isDirectory && !name.contains("..") && !name.startsWith("/")) {
                        when {
                            name == "db/$DB_NAME" -> {
                                dbFile.parentFile?.mkdirs()
                                if (dbWal.exists()) dbWal.delete()
                                if (dbShm.exists()) dbShm.delete()
                                FileOutputStream(dbFile).use { fos -> zis.copyTo(fos) }
                                restoredCount++
                            }
                            name.startsWith("photos/") -> {
                                val rel = name.removePrefix("photos/")
                                val target = File(photosDir, rel)
                                // Security: Strict Zip Slip path traversal check
                                if (!target.canonicalPath.startsWith(canonicalPhotosRoot)) {
                                    throw SecurityException("Entri ZIP tidak valid terdeteksi: $name")
                                }
                                target.parentFile?.mkdirs()
                                FileOutputStream(target).use { fos -> zis.copyTo(fos) }
                                restoredCount++
                            }
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } ?: throw IllegalStateException("Gagal membaca file ZIP")

        return restoredCount
    }

    private fun addDirectoryToZip(zos: ZipOutputStream, dir: File, basePath: String) {
        val files = dir.listFiles() ?: return
        for (file in files) {
            val entryName = "$basePath/${file.name}"
            if (file.isDirectory) {
                addDirectoryToZip(zos, file, entryName)
            } else {
                addFileToZip(zos, file, entryName)
            }
        }
    }

    private fun addFileToZip(zos: ZipOutputStream, file: File, entryName: String) {
        FileInputStream(file).use { fis ->
            zos.putNextEntry(ZipEntry(entryName))
            fis.copyTo(zos)
            zos.closeEntry()
        }
    }
}
