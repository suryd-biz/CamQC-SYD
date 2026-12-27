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

/**
 * Generator Excel (.xlsx) native tanpa library eksternal (ringan & 100% aman R8/ProGuard).
 * Menghasilkan workbook berformat rapi dengan header berwarna, border, teks wrap,
 * dan thumbnail foto inspeksi yang tertanam langsung di kolom Dokumentasi.
 */
object ExcelReportGenerator {

    fun generate(
        context: Context,
        project: ProjectEntity,
        group: InspectionGroupEntity,
        photos: List<PhotoRecordEntity>,
        config: ReportConfig
    ): File {
        val outDir = File(
            context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir,
            "CamQC"
        )
        if (!outDir.exists()) outDir.mkdirs()

        val safeItem = group.itemName.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(28)
        val timeTag = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val outFile = File(outDir, "QC_${safeItem}_${timeTag}.xlsx")

        val dateStr = SimpleDateFormat("dd/MM/yyyy", Locale("id", "ID")).format(Date())
        val timeFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("id", "ID"))

        val embeddedImages = mutableListOf<Pair<Int, ByteArray>>()
        val dataStartRow1Based = 7

        photos.forEachIndexed { idx, photo ->
            val bytes = loadThumbnailJpeg(photo.filePath, 420)
            if (bytes != null) {
                embeddedImages.add(Pair((dataStartRow1Based - 1) + idx, bytes))
            }
        }

        val hasImages = embeddedImages.isNotEmpty()

        ZipOutputStream(FileOutputStream(outFile)).use { zos ->
            putEntry(zos, "[Content_Types].xml", buildContentTypes(hasImages))
            putEntry(zos, "_rels/.rels", buildRootRels())
            putEntry(zos, "xl/workbook.xml", buildWorkbook())
            putEntry(zos, "xl/_rels/workbook.xml.rels", buildWorkbookRels())
            putEntry(zos, "xl/styles.xml", buildStyles())
            putEntry(
                zos,
                "xl/worksheets/sheet1.xml",
                buildSheetXml(project, group, photos, config, dateStr, timeFmt, hasImages)
            )

            if (hasImages) {
                putEntry(zos, "xl/worksheets/_rels/sheet1.xml.rels", buildSheetRels())
                putEntry(zos, "xl/drawings/drawing1.xml", buildDrawingXml(embeddedImages))
                putEntry(zos, "xl/drawings/_rels/drawing1.xml.rels", buildDrawingRels(embeddedImages.size))
                embeddedImages.forEachIndexed { idx, (_, bytes) ->
                    zos.putNextEntry(ZipEntry("xl/media/image${idx + 1}.jpg"))
                    zos.write(bytes)
                    zos.closeEntry()
                }
            }
        }

        return outFile
    }

    private fun loadThumbnailJpeg(filePath: String, maxSide: Int): ByteArray? {
        val file = File(filePath)
        if (!file.exists()) return null
        val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(filePath, opts)
        var sample = 1
        while (opts.outWidth / sample > maxSide * 2 || opts.outHeight / sample > maxSide * 2) {
            sample *= 2
        }
        val bmp = BitmapFactory.decodeFile(filePath, BitmapFactory.Options().apply { inSampleSize = sample })
            ?: return null
        val ratio = minOf(maxSide.toFloat() / bmp.width, maxSide.toFloat() / bmp.height, 1f)
        val scaled = if (ratio < 1f) {
            Bitmap.createScaledBitmap(bmp, (bmp.width * ratio).toInt(), (bmp.height * ratio).toInt(), true)
        } else {
            bmp
        }
        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 78, baos)
        if (scaled !== bmp) scaled.recycle()
        bmp.recycle()
        return baos.toByteArray()
    }

    private fun putEntry(zos: ZipOutputStream, name: String, content: String) {
        zos.putNextEntry(ZipEntry(name))
        zos.write(content.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
    }

    private fun esc(text: String): String {
        return text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }

    private fun inlineCell(ref: String, value: String, styleId: Int): String {
        return "<c r=\"$ref\" t=\"inlineStr\" s=\"$styleId\"><is><t>${esc(value)}</t></is></c>"
    }

    private fun numCell(ref: String, value: Int, styleId: Int): String {
        return "<c r=\"$ref\" s=\"$styleId\"><v>$value</v></c>"
    }

    private fun buildContentTypes(hasImages: Boolean): String {
        val imgExtra = if (hasImages) {
            """
            <Default Extension="jpg" ContentType="image/jpeg"/>
            <Override PartName="/xl/drawings/drawing1.xml" ContentType="application/vnd.openxmlformats-officedocument.drawing+xml"/>
            """.trimIndent()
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

    private fun buildWorkbook(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="Laporan QC" sheetId="1" r:id="rId1"/>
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

    private fun buildStyles(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="4">
    <font><sz val="10"/><color rgb="FF0F172A"/><name val="Calibri"/></font>
    <font><b/><sz val="13"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
    <font><b/><sz val="10"/><color rgb="FF0F172A"/><name val="Calibri"/></font>
    <font><b/><sz val="10"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
  </fonts>
  <fills count="4">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF1E6F78"/><bgColor indexed="64"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFF0FAFA"/><bgColor indexed="64"/></patternFill></fill>
  </fills>
  <borders count="2">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border>
      <left style="thin"><color rgb="FFCBD5E1"/></left>
      <right style="thin"><color rgb="FFCBD5E1"/></right>
      <top style="thin"><color rgb="FFCBD5E1"/></top>
      <bottom style="thin"><color rgb="FFCBD5E1"/></bottom>
      <diagonal/>
    </border>
  </borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="7">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>
    <xf numFmtId="0" fontId="2" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf>
    <xf numFmtId="0" fontId="0" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf>
    <xf numFmtId="0" fontId="3" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center" wrapText="1"/></xf>
  </cellXfs>
</styleSheet>"""

    private fun buildSheetXml(
        project: ProjectEntity,
        group: InspectionGroupEntity,
        photos: List<PhotoRecordEntity>,
        config: ReportConfig,
        dateStr: String,
        timeFmt: SimpleDateFormat,
        hasImages: Boolean
    ): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <cols>
    <col min="1" max="1" width="6" customWidth="1"/>
    <col min="2" max="2" width="18" customWidth="1"/>
    <col min="3" max="3" width="16" customWidth="1"/>
    <col min="4" max="4" width="13" customWidth="1"/>
    <col min="5" max="5" width="34" customWidth="1"/>
    <col min="6" max="6" width="22" customWidth="1"/>
    <col min="7" max="7" width="32" customWidth="1"/>
  </cols>
  <sheetData>
""")

        sb.append("""    <row r="1" ht="28" customHeight="1">${inlineCell("A1", config.title.uppercase(Locale.getDefault()), 1)}</row>
""")
        sb.append("""    <row r="2" ht="20" customHeight="1">
      ${inlineCell("A2", "Proyek", 2)}${inlineCell("B2", project.name, 3)}${inlineCell("C2", "", 3)}${inlineCell("D2", "", 3)}
      ${inlineCell("E2", "Lokasi / Site", 2)}${inlineCell("F2", project.location, 3)}${inlineCell("G2", "", 3)}
    </row>
""")
        sb.append("""    <row r="3" ht="20" customHeight="1">
      ${inlineCell("A3", "Item Pekerjaan", 2)}${inlineCell("B3", group.itemName, 3)}${inlineCell("C3", "", 3)}${inlineCell("D3", "", 3)}
      ${inlineCell("E3", "Divisi", 2)}${inlineCell("F3", group.division, 3)}${inlineCell("G3", "", 3)}
    </row>
""")
        sb.append("""    <row r="4" ht="20" customHeight="1">
      ${inlineCell("A4", "No. Dokumen", 2)}${inlineCell("B4", config.docNumber.ifBlank { "-" }, 3)}${inlineCell("C4", "", 3)}${inlineCell("D4", "", 3)}
      ${inlineCell("E4", "Tanggal Export", 2)}${inlineCell("F4", dateStr, 3)}${inlineCell("G4", "", 3)}
    </row>
""")
        sb.append("""    <row r="5" ht="10" customHeight="1"/>
""")
        sb.append("""    <row r="6" ht="24" customHeight="1">
      ${inlineCell("A6", "No", 4)}
      ${inlineCell("B6", "Tanggal & Jam", 4)}
      ${inlineCell("C6", "As / Lokasi", 4)}
      ${inlineCell("D6", "Status", 4)}
      ${inlineCell("E6", "Catatan Inspeksi", 4)}
      ${inlineCell("F6", "Koordinat GPS", 4)}
      ${inlineCell("G6", "Dokumentasi Foto", 4)}
    </row>
""")

        photos.forEachIndexed { idx, photo ->
            val r = 7 + idx
            val gps = if (photo.latitude != null && photo.longitude != null) {
                String.format(Locale.US, "%.5f, %.5f", photo.latitude, photo.longitude)
            } else {
                "GPS Offline"
            }
            sb.append("""    <row r="$r" ht="120" customHeight="1">
      ${numCell("A$r", idx + 1, 5)}
      ${inlineCell("B$r", timeFmt.format(Date(photo.timestamp)), 5)}
      ${inlineCell("C$r", photo.asLocation.ifBlank { "-" }, 5)}
      ${inlineCell("D$r", photo.status, 5)}
      ${inlineCell("E$r", photo.note.ifBlank { "-" }, 6)}
      ${inlineCell("F$r", gps, 5)}
      ${inlineCell("G$r", "", 5)}
    </row>
""")
        }

        val signRow = 7 + photos.size + 2
        sb.append("""    <row r="$signRow" ht="20" customHeight="1">
      ${inlineCell("B$signRow", "Diperiksa Oleh (QC Kontraktor):", 2)}
      ${inlineCell("E$signRow", "Disetujui Oleh (Konsultan / MK):", 2)}
    </row>
""")
        val nameRow = signRow + 3
        sb.append("""    <row r="$nameRow" ht="20" customHeight="1">
      ${inlineCell("B$nameRow", config.qcName.ifBlank { "-" }, 2)}
      ${inlineCell("E$nameRow", config.mkName.ifBlank { "-" }, 2)}
    </row>
""")

        sb.append("""  </sheetData>
  <mergeCells count="7">
    <mergeCell ref="A1:G1"/>
    <mergeCell ref="B2:D2"/>
    <mergeCell ref="F2:G2"/>
    <mergeCell ref="B3:D3"/>
    <mergeCell ref="F3:G3"/>
    <mergeCell ref="B4:D4"/>
    <mergeCell ref="F4:G4"/>
  </mergeCells>
  <pageMargins left="0.5" right="0.5" top="0.5" bottom="0.5" header="0.3" footer="0.3"/>
""")
        if (hasImages) {
            sb.append("""  <drawing r:id="rId1"/>
""")
        }
        sb.append("</worksheet>")
        return sb.toString()
    }

    private fun buildDrawingXml(images: List<Pair<Int, ByteArray>>): String {
        val sb = StringBuilder()
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<xdr:wsDr xmlns:xdr="http://schemas.openxmlformats.org/drawingml/2006/spreadsheetDrawing"
          xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
          xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
""")
        images.forEachIndexed { idx, (row0, _) ->
            val picId = idx + 1
            sb.append("""  <xdr:twoCellAnchor editAs="oneCell">
    <xdr:from>
      <xdr:col>6</xdr:col>
      <xdr:colOff>57150</xdr:colOff>
      <xdr:row>$row0</xdr:row>
      <xdr:rowOff>57150</xdr:rowOff>
    </xdr:from>
    <xdr:to>
      <xdr:col>7</xdr:col>
      <xdr:colOff>-57150</xdr:colOff>
      <xdr:row>${row0 + 1}</xdr:row>
      <xdr:rowOff>-57150</xdr:rowOff>
    </xdr:to>
    <xdr:pic>
      <xdr:nvPicPr>
        <xdr:cNvPr id="$picId" name="FotoQC_$picId"/>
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
  </xdr:twoCellAnchor>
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
