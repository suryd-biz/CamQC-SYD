package com.syd.camqc.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Environment
import com.syd.camqc.data.local.InspectionGroupEntity
import com.syd.camqc.data.local.PhotoRecordEntity
import com.syd.camqc.data.local.ProjectEntity
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.*
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class ExcelExportFormat(val label: String) {
    CHECKLIST("Format Ceklis (Sama dgn PDF)"),
    DEFECT_LIST("Format Defect List (Before-After)")
}

private data class ExcelEmbeddedImage(
    val startCol0: Int,
    val colSpanWidthUnits: Double,
    val startRow0: Int,
    val rowHeightPt: Double,
    val jpegBytes: ByteArray,
    val imgWidth: Int,
    val imgHeight: Int,
    val paddingPt: Double = 6.0
)

/**
 * Generator Excel (.xlsx) native tanpa library eksternal (ringan, aman R8/ProGuard, XML-escaped).
 * Mendukung 2 format:
 * 1. Format Ceklis: Identik dengan PDF (Kop 3 Logo: Owner, Konsultan MK, Kontraktor + Grid Foto 2 Kolom)
 * 2. Format Defect List: Tabel inspeksi lengkap dengan kolom Foto Before & Foto After berdampingan
 */
object ExcelReportGenerator {

    private const val EMU_PER_PT = 12700.0
    private const val EMU_PER_COL_UNIT = 7.5 * 9525.0 // ~7.5 px per Excel char width unit

    fun generate(
        context: Context,
        project: ProjectEntity,
        group: InspectionGroupEntity,
        photos: List<PhotoRecordEntity>,
        config: ReportConfig,
        format: ExcelExportFormat
    ): File {
        val validPhotos = photos.filter { File(it.filePath).let { f -> f.exists() && f.length() > 0L } }
        require(validPhotos.isNotEmpty()) { "Tidak ada file foto valid untuk di-export." }

        return when (format) {
            ExcelExportFormat.CHECKLIST -> generateChecklist(context, project, group, validPhotos, config)
            ExcelExportFormat.DEFECT_LIST -> generateDefectList(context, project, group, validPhotos, config)
        }
    }

    /**
     * FORMAT 1: LAPORAN CEKLIS (Identik dengan PDF & Referensi Resmi: 3 Logo + Grid 2 Kolom)
     */
    private fun generateChecklist(
        context: Context,
        project: ProjectEntity,
        group: InspectionGroupEntity,
        photos: List<PhotoRecordEntity>,
        config: ReportConfig
    ): File {
        val effectiveDate = config.reportDate.ifBlank {
            SimpleDateFormat("EEEE / dd MMMM yyyy", Locale("id", "ID")).format(Date())
        }

        // 6 kolom simetris (lebar masing-masing 16.0):
        // 3 logo = A:B (32), C:D (32), E:F (32)
        // 2 kolom grid foto = A:C (48), D:F (48)
        val colWidth = 16.0
        val images = mutableListOf<ExcelEmbeddedImage>()
        val merges = mutableListOf<String>()
        val rowsSb = StringBuilder()

        // Row 1: Role labels for 3 logos
        rowsSb.append("""    <row r="1" ht="15" customHeight="1">
      ${inlineCell("A1", "Owner :", 7)}${inlineCell("B1", "", 7)}
      ${inlineCell("C1", "Konsultan MK :", 7)}${inlineCell("D1", "", 7)}
      ${inlineCell("E1", "Kontraktor Pelaksana :", 7)}${inlineCell("F1", "", 7)}
    </row>
""")
        merges.addAll(listOf("A1:B1", "C1:D1", "E1:F1"))

        // Row 2: Logo graphics row (height 54pt)
        rowsSb.append("""    <row r="2" ht="54" customHeight="1">
      ${inlineCell("A2", "", 8)}${inlineCell("B2", "", 8)}
      ${inlineCell("C2", "", 8)}${inlineCell("D2", "", 8)}
      ${inlineCell("E2", "", 8)}${inlineCell("F2", "", 8)}
    </row>
""")
        merges.addAll(listOf("A2:B2", "C2:D2", "E2:F2"))

        // Embed 3 Logos in Row 2 (rowIndex0 = 1)
        loadImageForExcel(config.logoOwnerPath, 380)?.let { (bytes, w, h) ->
            images.add(ExcelEmbeddedImage(0, colWidth * 2, 1, 54.0, bytes, w, h, 4.0))
        }
        loadImageForExcel(config.logoConsultantPath, 380)?.let { (bytes, w, h) ->
            images.add(ExcelEmbeddedImage(2, colWidth * 2, 1, 54.0, bytes, w, h, 4.0))
        }
        loadImageForExcel(config.logoContractorPath, 380)?.let { (bytes, w, h) ->
            images.add(ExcelEmbeddedImage(4, colWidth * 2, 1, 54.0, bytes, w, h, 4.0))
        }

        // Metadata Rows
        var curRow = 3
        rowsSb.append("""    <row r="$curRow" ht="18" customHeight="1">
      ${inlineCell("A$curRow", "Proyek", 2)}${inlineCell("B$curRow", ": ${config.projectName.ifBlank { project.name }}", 3)}${inlineCell("C$curRow", "", 3)}
      ${inlineCell("D$curRow", "Lokasi", 2)}${inlineCell("E$curRow", ": ${config.projectLocation.ifBlank { project.location }}", 3)}${inlineCell("F$curRow", "", 3)}
    </row>
""")
        merges.addAll(listOf("B$curRow:C$curRow", "E$curRow:F$curRow"))
        curRow++

        rowsSb.append("""    <row r="$curRow" ht="18" customHeight="1">
      ${inlineCell("A$curRow", "Hari / Tanggal", 2)}${inlineCell("B$curRow", ": $effectiveDate", 3)}${inlineCell("C$curRow", "", 3)}
      ${inlineCell("D$curRow", "Kegiatan", 2)}${inlineCell("E$curRow", ": ${config.activityName.ifBlank { group.itemName }}", 3)}${inlineCell("F$curRow", "", 3)}
    </row>
""")
        merges.addAll(listOf("B$curRow:C$curRow", "E$curRow:F$curRow"))
        curRow++

        if (config.docNumber.isNotBlank()) {
            rowsSb.append("""    <row r="$curRow" ht="18" customHeight="1">
      ${inlineCell("A$curRow", "No. Dokumen", 2)}${inlineCell("B$curRow", ": ${config.docNumber}", 3)}${inlineCell("C$curRow", "", 3)}
      ${inlineCell("D$curRow", "Jenis Pekerjaan", 2)}${inlineCell("E$curRow", ": ${group.division}", 3)}${inlineCell("F$curRow", "", 3)}
    </row>
""")
            merges.addAll(listOf("B$curRow:C$curRow", "E$curRow:F$curRow"))
            curRow++
        }

        // Title Banner Row (Clean white with bold uppercase text, matching official PDF)
        rowsSb.append("""    <row r="$curRow" ht="26" customHeight="1">
      ${inlineCell("A$curRow", config.title.uppercase(Locale.getDefault()), 1)}${inlineCell("B$curRow", "", 1)}${inlineCell("C$curRow", "", 1)}${inlineCell("D$curRow", "", 1)}${inlineCell("E$curRow", "", 1)}${inlineCell("F$curRow", "", 1)}
    </row>
""")
        merges.add("A$curRow:F$curRow")
        curRow++

        // Photo Grid: 2 photos per row (Left A:C, Right D:F)
        val pairs = photos.chunked(2)
        pairs.forEachIndexed { pairIdx, chunk ->
            val leftPhoto = chunk.getOrNull(0)
            val rightPhoto = chunk.getOrNull(1)
            val numLeft = pairIdx * 2 + 1
            val numRight = pairIdx * 2 + 2

            // Header row: Dokumentasi N | Dokumentasi N+1
            rowsSb.append("""    <row r="$curRow" ht="20" customHeight="1">
      ${inlineCell("A$curRow", if (leftPhoto != null) "Dokumentasi $numLeft" else "", 9)}${inlineCell("B$curRow", "", 9)}${inlineCell("C$curRow", "", 9)}
      ${inlineCell("D$curRow", if (rightPhoto != null) "Dokumentasi $numRight" else "", 9)}${inlineCell("E$curRow", "", 9)}${inlineCell("F$curRow", "", 9)}
    </row>
""")
            merges.addAll(listOf("A$curRow:C$curRow", "D$curRow:F$curRow"))
            curRow++

            // Photo row (height 175pt)
            val photoRowHeight = 175.0
            rowsSb.append("""    <row r="$curRow" ht="$photoRowHeight" customHeight="1">
      ${inlineCell("A$curRow", "", 5)}${inlineCell("B$curRow", "", 5)}${inlineCell("C$curRow", "", 5)}
      ${inlineCell("D$curRow", "", 5)}${inlineCell("E$curRow", "", 5)}${inlineCell("F$curRow", "", 5)}
    </row>
""")
            merges.addAll(listOf("A$curRow:C$curRow", "D$curRow:F$curRow"))

            val photoRow0 = curRow - 1
            leftPhoto?.let { p ->
                loadImageForExcel(p.filePath, 620)?.let { (bytes, w, h) ->
                    images.add(ExcelEmbeddedImage(0, colWidth * 3, photoRow0, photoRowHeight, bytes, w, h, 8.0))
                }
            }
            rightPhoto?.let { p ->
                loadImageForExcel(p.filePath, 620)?.let { (bytes, w, h) ->
                    images.add(ExcelEmbeddedImage(3, colWidth * 3, photoRow0, photoRowHeight, bytes, w, h, 8.0))
                }
            }
            curRow++

            // Optional Caption row: ONLY rendered if at least one photo in the pair has a note!
            val leftNote = leftPhoto?.note?.trim().orEmpty()
            val rightNote = rightPhoto?.note?.trim().orEmpty()
            if (leftNote.isNotEmpty() || rightNote.isNotEmpty()) {
                rowsSb.append("""    <row r="$curRow" ht="24" customHeight="1">
      ${inlineCell("A$curRow", leftNote, 5)}${inlineCell("B$curRow", "", 5)}${inlineCell("C$curRow", "", 5)}
      ${inlineCell("D$curRow", rightNote, 5)}${inlineCell("E$curRow", "", 5)}${inlineCell("F$curRow", "", 5)}
    </row>
""")
                merges.addAll(listOf("A$curRow:C$curRow", "D$curRow:F$curRow"))
                curRow++
            }
        }

        // Optional Signature Block
        if (config.includeSignature) {
            curRow++ // 1 blank spacer row
            rowsSb.append("""    <row r="$curRow" ht="18" customHeight="1">
      ${inlineCell("A$curRow", "Diperiksa Oleh, Quality Control (Kontraktor)", 9)}${inlineCell("B$curRow", "", 9)}${inlineCell("C$curRow", "", 9)}
      ${inlineCell("D$curRow", "Disetujui Oleh, Konsultan Pengawas / MK", 9)}${inlineCell("E$curRow", "", 9)}${inlineCell("F$curRow", "", 9)}
    </row>
""")
            merges.addAll(listOf("A$curRow:C$curRow", "D$curRow:F$curRow"))
            curRow++

            // Blank space for signature
            rowsSb.append("""    <row r="$curRow" ht="46" customHeight="1">
      ${inlineCell("A$curRow", "", 8)}${inlineCell("B$curRow", "", 8)}${inlineCell("C$curRow", "", 8)}
      ${inlineCell("D$curRow", "", 8)}${inlineCell("E$curRow", "", 8)}${inlineCell("F$curRow", "", 8)}
    </row>
""")
            merges.addAll(listOf("A$curRow:C$curRow", "D$curRow:F$curRow"))
            curRow++

            rowsSb.append("""    <row r="$curRow" ht="20" customHeight="1">
      ${inlineCell("A$curRow", "${config.qcName.ifBlank { "-" }} ($effectiveDate)", 9)}${inlineCell("B$curRow", "", 9)}${inlineCell("C$curRow", "", 9)}
      ${inlineCell("D$curRow", "${config.mkName.ifBlank { "-" }} ($effectiveDate)", 9)}${inlineCell("E$curRow", "", 9)}${inlineCell("F$curRow", "", 9)}
    </row>
""")
            merges.addAll(listOf("A$curRow:C$curRow", "D$curRow:F$curRow"))
        }

        val colsXml = """    <col min="1" max="6" width="$colWidth" customWidth="1"/>"""
        return writeWorkbookZip(
            context = context,
            filePrefix = "QC_Ceklis_${group.itemName}",
            sheetName = "Dokumentasi Ceklis",
            colsXml = colsXml,
            rowsXml = rowsSb.toString(),
            merges = merges,
            images = images,
            isLandscape = false,
            includeFooterWatermark = config.includeFooterWatermark,
            customFooterText = config.customFooterText
        )
    }

    /**
     * FORMAT 2: LAPORAN DEFECT LIST (Tabular + Before - After + 3 Logo Kop)
     */
    private fun generateDefectList(
        context: Context,
        project: ProjectEntity,
        group: InspectionGroupEntity,
        photos: List<PhotoRecordEntity>,
        config: ReportConfig
    ): File {
        val effectiveDate = config.reportDate.ifBlank {
            SimpleDateFormat("EEEE / dd MMMM yyyy", Locale("id", "ID")).format(Date())
        }
        val timeFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("id", "ID"))

        // 8 columns (A..H)
        val colWidths = listOf(6.0, 16.0, 18.0, 28.0, 28.0, 28.0, 12.0, 20.0)
        val images = mutableListOf<ExcelEmbeddedImage>()
        val merges = mutableListOf<String>()
        val rowsSb = StringBuilder()

        // Row 1: 3 Logo Labels -> A:C (Owner), D:E (Konsultan MK), F:H (Kontraktor)
        rowsSb.append("""    <row r="1" ht="15" customHeight="1">
      ${inlineCell("A1", "Owner :", 7)}${inlineCell("B1", "", 7)}${inlineCell("C1", "", 7)}
      ${inlineCell("D1", "Konsultan MK :", 7)}${inlineCell("E1", "", 7)}
      ${inlineCell("F1", "Kontraktor Pelaksana :", 7)}${inlineCell("G1", "", 7)}${inlineCell("H1", "", 7)}
    </row>
""")
        merges.addAll(listOf("A1:C1", "D1:E1", "F1:H1"))

        // Row 2: 3 Logo Graphics
        rowsSb.append("""    <row r="2" ht="54" customHeight="1">
      ${inlineCell("A2", "", 8)}${inlineCell("B2", "", 8)}${inlineCell("C2", "", 8)}
      ${inlineCell("D2", "", 8)}${inlineCell("E2", "", 8)}
      ${inlineCell("F2", "", 8)}${inlineCell("G2", "", 8)}${inlineCell("H2", "", 8)}
    </row>
""")
        merges.addAll(listOf("A2:C2", "D2:E2", "F2:H2"))

        loadImageForExcel(config.logoOwnerPath, 380)?.let { (bytes, w, h) ->
            images.add(ExcelEmbeddedImage(0, colWidths[0] + colWidths[1] + colWidths[2], 1, 54.0, bytes, w, h, 4.0))
        }
        loadImageForExcel(config.logoConsultantPath, 380)?.let { (bytes, w, h) ->
            images.add(ExcelEmbeddedImage(3, colWidths[3] + colWidths[4], 1, 54.0, bytes, w, h, 4.0))
        }
        loadImageForExcel(config.logoContractorPath, 380)?.let { (bytes, w, h) ->
            images.add(ExcelEmbeddedImage(5, colWidths[5] + colWidths[6] + colWidths[7], 1, 54.0, bytes, w, h, 4.0))
        }

        // Metadata
        var curRow = 3
        rowsSb.append("""    <row r="$curRow" ht="18" customHeight="1">
      ${inlineCell("A$curRow", "Proyek", 2)}${inlineCell("B$curRow", "", 2)}${inlineCell("C$curRow", ": ${config.projectName.ifBlank { project.name }}", 3)}${inlineCell("D$curRow", "", 3)}
      ${inlineCell("E$curRow", "Lokasi", 2)}${inlineCell("F$curRow", ": ${config.projectLocation.ifBlank { project.location }}", 3)}${inlineCell("G$curRow", "", 3)}${inlineCell("H$curRow", "", 3)}
    </row>
""")
        merges.addAll(listOf("A$curRow:B$curRow", "C$curRow:D$curRow", "F$curRow:H$curRow"))
        curRow++

        rowsSb.append("""    <row r="$curRow" ht="18" customHeight="1">
      ${inlineCell("A$curRow", "Hari / Tanggal", 2)}${inlineCell("B$curRow", "", 2)}${inlineCell("C$curRow", ": $effectiveDate", 3)}${inlineCell("D$curRow", "", 3)}
      ${inlineCell("E$curRow", "Kegiatan", 2)}${inlineCell("F$curRow", ": ${config.activityName.ifBlank { group.itemName }} (${group.division})", 3)}${inlineCell("G$curRow", "", 3)}${inlineCell("H$curRow", "", 3)}
    </row>
""")
        merges.addAll(listOf("A$curRow:B$curRow", "C$curRow:D$curRow", "F$curRow:H$curRow"))
        curRow++

        if (config.docNumber.isNotBlank()) {
            rowsSb.append("""    <row r="$curRow" ht="18" customHeight="1">
      ${inlineCell("A$curRow", "No. Dokumen", 2)}${inlineCell("B$curRow", "", 2)}${inlineCell("C$curRow", ": ${config.docNumber}", 3)}${inlineCell("D$curRow", "", 3)}
      ${inlineCell("E$curRow", "Jenis Pekerjaan", 2)}${inlineCell("F$curRow", ": ${group.division}", 3)}${inlineCell("G$curRow", "", 3)}${inlineCell("H$curRow", "", 3)}
    </row>
""")
            merges.addAll(listOf("A$curRow:B$curRow", "C$curRow:D$curRow", "F$curRow:H$curRow"))
            curRow++
        }

        // Title Banner
        rowsSb.append("""    <row r="$curRow" ht="26" customHeight="1">
      ${inlineCell("A$curRow", config.title.uppercase(Locale.getDefault()), 1)}${inlineCell("B$curRow", "", 1)}${inlineCell("C$curRow", "", 1)}${inlineCell("D$curRow", "", 1)}${inlineCell("E$curRow", "", 1)}${inlineCell("F$curRow", "", 1)}${inlineCell("G$curRow", "", 1)}${inlineCell("H$curRow", "", 1)}
    </row>
""")
        merges.add("A$curRow:H$curRow")
        curRow++

        // Table Header
        rowsSb.append("""    <row r="$curRow" ht="24" customHeight="1">
      ${inlineCell("A$curRow", "No", 4)}
      ${inlineCell("B$curRow", "Tanggal", 4)}
      ${inlineCell("C$curRow", "Lokasi", 4)}
      ${inlineCell("D$curRow", "Uraian Temuan / Catatan", 4)}
      ${inlineCell("E$curRow", "Foto Sebelum (Before)", 4)}
      ${inlineCell("F$curRow", "Foto Sesudah (After)", 4)}
      ${inlineCell("G$curRow", "Status", 4)}
      ${inlineCell("H$curRow", "Koordinat GPS", 4)}
    </row>
""")
        curRow++

        // Smart Before-After pairing (ZERO photos skipped!)
        val pairedRows = PdfReportGenerator.pairPhotosForDefectList(photos)
        val dataRowH = 126.0

        pairedRows.forEachIndexed { idx, (before, after) ->
            val primary = before ?: after!!
            val locText = primary.asLocation.ifBlank { after?.asLocation.orEmpty() }
            val dateVal = timeFmt.format(Date(primary.timestamp))
            val noteJoined = listOfNotNull(
                before?.note?.trim()?.takeIf { it.isNotEmpty() },
                after?.note?.trim()?.takeIf { it.isNotEmpty() && it != before?.note?.trim() }
            ).joinToString(" | ")

            val statusText = when {
                before != null && after != null -> "CLOSED"
                after != null -> after.status.uppercase(Locale.ROOT)
                before != null && before.status.equals("Before", ignoreCase = true) -> "OPEN"
                else -> primary.status.uppercase(Locale.ROOT)
            }

            val gpsPhoto = before ?: after
            val gpsText = if (gpsPhoto?.latitude != null && gpsPhoto.longitude != null) {
                String.format(Locale.US, "%.5f, %.5f", gpsPhoto.latitude, gpsPhoto.longitude)
            } else {
                ""
            }

            rowsSb.append("""    <row r="$curRow" ht="$dataRowH" customHeight="1">
      ${numCell("A$curRow", idx + 1, 5)}
      ${inlineCell("B$curRow", dateVal, 5)}
      ${inlineCell("C$curRow", locText, 5)}
      ${inlineCell("D$curRow", noteJoined, 6)}
      ${inlineCell("E$curRow", "", 5)}
      ${inlineCell("F$curRow", "", 5)}
      ${inlineCell("G$curRow", statusText, 5)}
      ${inlineCell("H$curRow", gpsText, 5)}
    </row>
""")
            val row0 = curRow - 1
            before?.let { p ->
                loadImageForExcel(p.filePath, 440)?.let { (bytes, w, h) ->
                    images.add(ExcelEmbeddedImage(4, colWidths[4], row0, dataRowH, bytes, w, h, 5.0))
                }
            }
            after?.let { p ->
                loadImageForExcel(p.filePath, 440)?.let { (bytes, w, h) ->
                    images.add(ExcelEmbeddedImage(5, colWidths[5], row0, dataRowH, bytes, w, h, 5.0))
                }
            }
            curRow++
        }

        // Optional Signature Block
        if (config.includeSignature) {
            curRow++
            rowsSb.append("""    <row r="$curRow" ht="18" customHeight="1">
      ${inlineCell("B$curRow", "Diperiksa Oleh, Quality Control (Kontraktor)", 9)}${inlineCell("C$curRow", "", 9)}${inlineCell("D$curRow", "", 9)}
      ${inlineCell("F$curRow", "Disetujui Oleh, Konsultan Pengawas / MK", 9)}${inlineCell("G$curRow", "", 9)}${inlineCell("H$curRow", "", 9)}
    </row>
""")
            merges.addAll(listOf("B$curRow:D$curRow", "F$curRow:H$curRow"))
            curRow++

            rowsSb.append("""    <row r="$curRow" ht="46" customHeight="1">
      ${inlineCell("B$curRow", "", 8)}${inlineCell("C$curRow", "", 8)}${inlineCell("D$curRow", "", 8)}
      ${inlineCell("F$curRow", "", 8)}${inlineCell("G$curRow", "", 8)}${inlineCell("H$curRow", "", 8)}
    </row>
""")
            merges.addAll(listOf("B$curRow:D$curRow", "F$curRow:H$curRow"))
            curRow++

            rowsSb.append("""    <row r="$curRow" ht="20" customHeight="1">
      ${inlineCell("B$curRow", "${config.qcName.ifBlank { "-" }} ($effectiveDate)", 9)}${inlineCell("C$curRow", "", 9)}${inlineCell("D$curRow", "", 9)}
      ${inlineCell("F$curRow", "${config.mkName.ifBlank { "-" }} ($effectiveDate)", 9)}${inlineCell("G$curRow", "", 9)}${inlineCell("H$curRow", "", 9)}
    </row>
""")
            merges.addAll(listOf("B$curRow:D$curRow", "F$curRow:H$curRow"))
        }

        val colsXml = colWidths.mapIndexed { i, w ->
            """    <col min="${i + 1}" max="${i + 1}" width="$w" customWidth="1"/>"""
        }.joinToString("\n")

        return writeWorkbookZip(
            context = context,
            filePrefix = "QC_DefectList_${group.itemName}",
            sheetName = "Defect List QC",
            colsXml = colsXml,
            rowsXml = rowsSb.toString(),
            merges = merges,
            images = images,
            isLandscape = true,
            includeFooterWatermark = config.includeFooterWatermark,
            customFooterText = config.customFooterText
        )
    }

    private fun writeWorkbookZip(
        context: Context,
        filePrefix: String,
        sheetName: String,
        colsXml: String,
        rowsXml: String,
        merges: List<String>,
        images: List<ExcelEmbeddedImage>,
        isLandscape: Boolean,
        includeFooterWatermark: Boolean,
        customFooterText: String
    ): File {
        val outDir = File(
            context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir,
            "CamQC"
        )
        if (!outDir.exists()) outDir.mkdirs()

        val safeName = filePrefix.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(34)
        val timeTag = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val outFile = File(outDir, "${safeName}_${timeTag}.xlsx")
        val hasImages = images.isNotEmpty()

        ZipOutputStream(FileOutputStream(outFile)).use { zos ->
            putEntry(zos, "[Content_Types].xml", buildContentTypes(hasImages))
            putEntry(zos, "_rels/.rels", buildRootRels())
            putEntry(zos, "xl/workbook.xml", buildWorkbook(sheetName))
            putEntry(zos, "xl/_rels/workbook.xml.rels", buildWorkbookRels())
            putEntry(zos, "xl/styles.xml", buildStyles())
            putEntry(
                zos,
                "xl/worksheets/sheet1.xml",
                buildSheetXml(colsXml, rowsXml, merges, hasImages, isLandscape, includeFooterWatermark, customFooterText)
            )

            if (hasImages) {
                putEntry(zos, "xl/worksheets/_rels/sheet1.xml.rels", buildSheetRels())
                putEntry(zos, "xl/drawings/drawing1.xml", buildDrawingXml(images))
                putEntry(zos, "xl/drawings/_rels/drawing1.xml.rels", buildDrawingRels(images.size))
                images.forEachIndexed { idx, img ->
                    zos.putNextEntry(ZipEntry("xl/media/image${idx + 1}.jpg"))
                    zos.write(img.jpegBytes)
                    zos.closeEntry()
                }
            }
        }
        // Simpan salinan ke folder publik Documents/CamQC/ agar mudah dibuka & disalin lewat File Manager
        PublicStorageHelper.saveDocumentToPublicDocuments(
            context = context,
            sourceFile = outFile,
            mimeType = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        )
        return outFile
    }

    private fun loadImageForExcel(filePath: String?, maxSide: Int): Triple<ByteArray, Int, Int>? {
        if (filePath.isNullOrBlank()) return null
        val file = File(filePath)
        if (!file.exists() || file.length() == 0L) return null

        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(filePath, opts)
        if (opts.outWidth <= 0 || opts.outHeight <= 0) return null

        var sample = 1
        while (opts.outWidth / sample > maxSide * 2 || opts.outHeight / sample > maxSide * 2) {
            sample *= 2
        }
        val bmp = BitmapFactory.decodeFile(filePath, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return null

        val ratio = minOf(maxSide.toFloat() / bmp.width, maxSide.toFloat() / bmp.height, 1f)
        val scaled = if (ratio < 1f) {
            Bitmap.createScaledBitmap(bmp, (bmp.width * ratio).toInt().coerceAtLeast(1), (bmp.height * ratio).toInt().coerceAtLeast(1), true)
        } else {
            bmp
        }

        // Flatten alpha transparency onto white background so PNG logos render cleanly as JPEG
        val flat = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(flat)
        c.drawColor(android.graphics.Color.WHITE)
        c.drawBitmap(scaled, 0f, 0f, null)

        val baos = ByteArrayOutputStream()
        flat.compress(Bitmap.CompressFormat.JPEG, 82, baos)
        val finalW = flat.width
        val finalH = flat.height
        flat.recycle()
        if (scaled !== bmp) scaled.recycle()
        bmp.recycle()
        return Triple(baos.toByteArray(), finalW, finalH)
    }

    private fun putEntry(zos: ZipOutputStream, name: String, content: String) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(content.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
    }

    private fun esc(text: String): String {
        val cleaned = text.replace(Regex("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F]"), "")
        return cleaned
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }

    private fun inlineCell(ref: String, value: String, styleId: Int): String =
        "<c r=\"$ref\" t=\"inlineStr\" s=\"$styleId\"><is><t>${esc(value)}</t></is></c>"

    private fun numCell(ref: String, value: Int, styleId: Int): String =
        "<c r=\"$ref\" s=\"$styleId\"><v>$value</v></c>"

    private fun buildContentTypes(hasImages: Boolean): String {
        val imgExtra = if (hasImages) {
            """  <Default Extension="jpg" ContentType="image/jpeg"/>
  <Override PartName="/xl/drawings/drawing1.xml" ContentType="application/vnd.openxmlformats-officedocument.drawing+xml"/>"""
        } else ""
        return """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
$imgExtra
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>"""
    }

    private fun buildRootRels(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

    private fun buildWorkbook(sheetName: String): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="${esc(sheetName)}" sheetId="1" r:id="rId1"/>
  </sheets>
</workbook>"""

    private fun buildWorkbookRels(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

    private fun buildSheetRels(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/drawing" Target="../drawings/drawing1.xml"/>
</Relationships>"""

    /**
     * Style IDs:
     * 0: Default
     * 1: Title Banner (Bold Dark 12pt, White Fill, Center, Border)
     * 2: Meta Label (Bold Dark 9.5pt, Soft Fill #F5F5F7, Border)
     * 3: Meta Value (Normal Dark 9.5pt, White Fill, Border)
     * 4: Table Header (Bold White 10pt, Ink Fill #1D1D1F, Center, Border)
     * 5: Data Center (Normal 9.5pt, Center, Wrap, Border)
     * 6: Data Left (Normal 9.5pt, Left, Wrap, Border)
     * 7: Logo Role Label (Small 8pt, Left, Top-Left-Right Border)
     * 8: Logo / Signature Blank Box (Thin Border)
     * 9: Bold Centered Box Header (Bold 9.5pt, Center, Border)
     */
    private fun buildStyles(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="5">
    <font><sz val="9.5"/><color rgb="FF1D1D1F"/><name val="Calibri"/></font>
    <font><b/><sz val="12"/><color rgb="FF1D1D1F"/><name val="Calibri"/></font>
    <font><b/><sz val="9.5"/><color rgb="FF1D1D1F"/><name val="Calibri"/></font>
    <font><b/><sz val="10"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
    <font><sz val="8"/><color rgb="FF334155"/><name val="Calibri"/></font>
  </fonts>
  <fills count="4">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF1D1D1F"/><bgColor indexed="64"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFF5F5F7"/><bgColor indexed="64"/></patternFill></fill>
  </fills>
  <borders count="3">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border>
      <left style="thin"><color rgb="FF94A3B8"/></left>
      <right style="thin"><color rgb="FF94A3B8"/></right>
      <top style="thin"><color rgb="FF94A3B8"/></top>
      <bottom style="thin"><color rgb="FF94A3B8"/></bottom>
      <diagonal/>
    </border>
    <border>
      <left style="thin"><color rgb="FF94A3B8"/></left>
      <right style="thin"><color rgb="FF94A3B8"/></right>
      <top style="thin"><color rgb="FF94A3B8"/></top>
      <bottom/>
      <diagonal/>
    </border>
  </borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="10">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="0" borderId="1" xfId="0" applyFont="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="0" fontId="2" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="3" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="4" fillId="0" borderId="2" xfId="0" applyFont="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="0" fontId="2" fillId="0" borderId="1" xfId="0" applyFont="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
  </cellXfs>
</styleSheet>"""

    private fun buildSheetXml(
        colsXml: String,
        rowsXml: String,
        merges: List<String>,
        hasImages: Boolean,
        isLandscape: Boolean,
        includeFooterWatermark: Boolean,
        customFooterText: String
    ): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheetPr><pageSetUpPr fitToPage="1"/></sheetPr>
  <cols>
$colsXml
  </cols>
  <sheetData>
$rowsXml  </sheetData>
""")
        if (merges.isNotEmpty()) {
            sb.append("""  <mergeCells count="${merges.size}">
""")
            merges.forEach { ref ->
                sb.append("""    <mergeCell ref="$ref"/>
""")
            }
            sb.append("""  </mergeCells>
""")
        }
        val orient = if (isLandscape) "landscape" else "portrait"
        sb.append("""  <pageMargins left="0.35" right="0.35" top="0.4" bottom="0.4" header="0.2" footer="0.2"/>
  <pageSetup paperSize="9" orientation="$orient" fitToWidth="1" fitToHeight="0"/>
""")
        val safeFooter = esc(customFooterText.trim().take(80))
        val footerText = if (includeFooterWatermark && safeFooter.isNotEmpty()) {
            "&amp;L$safeFooter&amp;RHalaman &amp;P dari &amp;N"
        } else {
            "&amp;RHalaman &amp;P dari &amp;N"
        }
        sb.append("""  <headerFooter><oddFooter>$footerText</oddFooter></headerFooter>
""")
        if (hasImages) {
            sb.append("""  <drawing r:id="rId1"/>
""")
        }
        sb.append("</worksheet>")
        return sb.toString()
    }

    /**
     * Menggunakan oneCellAnchor + perhitungan rasio aspek akurat sehingga logo dan foto
     * tampil proporsional terpusat tanpa gepeng/tertarik di Excel, WPS, maupun Google Sheets.
     */
    private fun buildDrawingXml(images: List<ExcelEmbeddedImage>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<xdr:wsDr xmlns:xdr="http://schemas.openxmlformats.org/drawingml/2006/spreadsheetDrawing"
          xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
          xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
""")
        images.forEachIndexed { idx, img ->
            val picId = idx + 1
            val padEmu = img.paddingPt * EMU_PER_PT
            val availW = (img.colSpanWidthUnits * EMU_PER_COL_UNIT - padEmu * 2).coerceAtLeast(100000.0)
            val availH = (img.rowHeightPt * EMU_PER_PT - padEmu * 2).coerceAtLeast(100000.0)

            val scale = minOf(availW / img.imgWidth.toDouble(), availH / img.imgHeight.toDouble())
            val cx = (img.imgWidth * scale).toLong().coerceAtLeast(50000L)
            val cy = (img.imgHeight * scale).toLong().coerceAtLeast(50000L)

            val offX = (padEmu + (availW - cx) / 2.0).toLong().coerceAtLeast(0L)
            val offY = (padEmu + (availH - cy) / 2.0).toLong().coerceAtLeast(0L)

            sb.append("""  <xdr:oneCellAnchor>
    <xdr:from>
      <xdr:col>${img.startCol0}</xdr:col>
      <xdr:colOff>$offX</xdr:colOff>
      <xdr:row>${img.startRow0}</xdr:row>
      <xdr:rowOff>$offY</xdr:rowOff>
    </xdr:from>
    <xdr:ext cx="$cx" cy="$cy"/>
    <xdr:pic>
      <xdr:nvPicPr>
        <xdr:cNvPr id="$picId" name="Image_$picId"/>
        <xdr:cNvPicPr><a:picLocks noChangeAspect="1"/></xdr:cNvPicPr>
      </xdr:nvPicPr>
      <xdr:blipFill>
        <a:blip r:embed="rId$picId"/>
        <a:stretch><a:fillRect/></a:stretch>
      </xdr:blipFill>
      <xdr:spPr>
        <a:prstGeom prst="rect"><a:avLst/></a:prstGeom>
      </xdr:spPr>
    </xdr:pic>
    <xdr:clientData/>
  </xdr:oneCellAnchor>
""")
        }
        sb.append("</xdr:wsDr>")
        return sb.toString()
    }

    private fun buildDrawingRels(count: Int): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
""")
        for (i in 1..count) {
            sb.append("""  <Relationship Id="rId$i" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="../media/image$i.jpg"/>
""")
        }
        sb.append("</Relationships>")
        return sb.toString()
    }
}
