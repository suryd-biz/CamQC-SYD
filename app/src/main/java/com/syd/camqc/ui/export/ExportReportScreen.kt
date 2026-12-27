package com.syd.camqc.ui.export

import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.syd.camqc.data.local.InspectionGroupEntity
import com.syd.camqc.data.local.ProjectEntity
import com.syd.camqc.data.local.QcDao
import com.syd.camqc.ui.theme.*
import com.syd.camqc.utils.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportReportScreen(
    dao: QcDao,
    groupId: Long,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pendingQueue by PhotoCaptureQueue.pendingCount.collectAsState()

    var group by remember { mutableStateOf<InspectionGroupEntity?>(null) }
    var project by remember { mutableStateOf<ProjectEntity?>(null) }
    val allPhotos by dao.getPhotosByGroup(groupId).collectAsState(initial = emptyList())

    LaunchedEffect(groupId) {
        val g = dao.getGroupById(groupId)
        group = g
        if (g != null) {
            project = dao.getProjectById(g.projectId)
        }
    }

    val defaultTitle = remember(group) {
        val item = group?.itemName.orEmpty().uppercase(Locale.getDefault())
        if (item.isNotBlank()) "DOKUMENTASI $item" else "DOKUMENTASI CEKLIS PEKERJAAN"
    }
    val defaultDate = remember {
        SimpleDateFormat("EEEE / dd MMMM yyyy", Locale("id", "ID")).format(Date())
    }

    var reportTitle by remember(defaultTitle) { mutableStateOf(defaultTitle) }
    var reportDate by remember { mutableStateOf(defaultDate) }
    var docNumber by remember { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }

    var includeSignature by remember { mutableStateOf(PrefsManager.getIncludeSignature(context)) }
    var includeFooterWatermark by remember { mutableStateOf(PrefsManager.getIncludeFooterWatermark(context)) }
    var qcName by remember { mutableStateOf(PrefsManager.getQcName(context)) }
    var mkName by remember { mutableStateOf(PrefsManager.getMkName(context)) }

    var selectedPdfLayout by remember { mutableStateOf(PdfLayoutMode.GRID_2X3) }
    var selectedExcelFormat by remember(group) {
        mutableStateOf(
            if (group?.division.equals("Defect List", ignoreCase = true)) {
                ExcelExportFormat.DEFECT_LIST
            } else {
                ExcelExportFormat.CHECKLIST
            }
        )
    }

    // Track deselected IDs instead of selected IDs so new photos are ALWAYS included by default!
    val deselectedIds = remember { mutableStateListOf<Long>() }
    val selectedPhotos = allPhotos.filter { !deselectedIds.contains(it.id) }

    var isExporting by remember { mutableStateOf(false) }
    var lastExportedFile by remember { mutableStateOf<Pair<File, String>?>(null) }

    fun buildConfig(): ReportConfig {
        PrefsManager.setIncludeSignature(context, includeSignature)
        PrefsManager.setIncludeFooterWatermark(context, includeFooterWatermark)
        PrefsManager.setQcName(context, qcName.trim())
        PrefsManager.setMkName(context, mkName.trim())
        return ReportConfig(
            title = reportTitle.trim().ifBlank { "DOKUMENTASI PEKERJAAN" },
            docNumber = docNumber.trim(),
            reportDate = reportDate.trim().ifBlank { defaultDate },
            qcName = qcName.trim(),
            mkName = mkName.trim(),
            layoutMode = selectedPdfLayout,
            logoOwnerPath = PrefsManager.getLogoOwnerPath(context),
            logoConsultantPath = PrefsManager.getLogoConsultantPath(context),
            logoContractorPath = PrefsManager.getLogoContractorPath(context),
            includeSignature = includeSignature,
            includeFooterWatermark = includeFooterWatermark
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                "Export Laporan",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "${selectedPhotos.size} dari ${allPhotos.size} foto dipilih",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Kembali",
                                tint = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Card 1: Identitas & Tanggal Laporan (Bisa Diedit!)
            Surface(
                shape = AppleShapes.Card,
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = AppleHairlineBorder()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "Identitas Laporan",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    OutlinedTextField(
                        value = reportTitle,
                        onValueChange = { reportTitle = it },
                        label = { Text("Judul Laporan") },
                        singleLine = true,
                        colors = appleOutlinedFieldColors(),
                        shape = AppleShapes.Medium,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = reportDate,
                            onValueChange = { reportDate = it },
                            label = { Text("Hari / Tanggal Laporan") },
                            singleLine = true,
                            colors = appleOutlinedFieldColors(),
                            shape = AppleShapes.Medium,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalIconButton(
                            onClick = { showDatePicker = true },
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.primary
                            )
                        ) {
                            Icon(Icons.Default.DateRange, contentDescription = "Pilih Tanggal")
                        }
                    }
                    OutlinedTextField(
                        value = docNumber,
                        onValueChange = { docNumber = it },
                        label = { Text("Nomor Dokumen (Opsional)") },
                        placeholder = { Text("Kosongkan jika tidak perlu") },
                        singleLine = true,
                        colors = appleOutlinedFieldColors(),
                        shape = AppleShapes.Medium,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Card 2: Opsi Pengesahan & Watermark Footer (Opsional!)
            Surface(
                shape = AppleShapes.Card,
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = AppleHairlineBorder()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "Opsi Tampilan Dokumen",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Kolom Tanda Tangan", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text("Diperiksa Oleh & Disetujui Oleh", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = includeSignature, onCheckedChange = { includeSignature = it })
                    }

                    if (includeSignature) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = qcName,
                                onValueChange = { qcName = it },
                                label = { Text("Nama QC") },
                                singleLine = true,
                                colors = appleOutlinedFieldColors(),
                                shape = AppleShapes.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = mkName,
                                onValueChange = { mkName = it },
                                label = { Text("Nama MK") },
                                singleLine = true,
                                colors = appleOutlinedFieldColors(),
                                shape = AppleShapes.Medium,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Footer 'Dicetak otomatis...'", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text("Aktifkan hanya jika diperlukan", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = includeFooterWatermark, onCheckedChange = { includeFooterWatermark = it })
                    }
                }
            }

            // Card 3: Pilihan Layout PDF & Format Excel
            Surface(
                shape = AppleShapes.Card,
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = AppleHairlineBorder()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        "Layout PDF A4",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PdfLayoutMode.entries.forEach { mode ->
                            FilterChip(
                                selected = selectedPdfLayout == mode,
                                onClick = { selectedPdfLayout = mode },
                                label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) },
                                shape = AppleShapes.Pill,
                                colors = appleFilterChipColors()
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text(
                        "Format Excel (.xlsx)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ExcelExportFormat.entries.forEach { fmt ->
                            FilterChip(
                                selected = selectedExcelFormat == fmt,
                                onClick = { selectedExcelFormat = fmt },
                                label = { Text(fmt.label, style = MaterialTheme.typography.labelMedium) },
                                shape = AppleShapes.Pill,
                                colors = appleFilterChipColors()
                            )
                        }
                    }
                }
            }

            // Card 4: Pilih Foto
            Surface(
                shape = AppleShapes.Card,
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = AppleHairlineBorder()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "Pilih Foto (${selectedPhotos.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        TextButton(onClick = {
                            if (deselectedIds.isEmpty()) {
                                deselectedIds.addAll(allPhotos.map { it.id })
                            } else {
                                deselectedIds.clear()
                            }
                        }) {
                            Text(
                                if (deselectedIds.isEmpty()) "Batal Semua" else "Pilih Semua",
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    if (allPhotos.isEmpty()) {
                        Text(
                            "Belum ada foto untuk di-export.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            allPhotos.forEach { photo ->
                                val isChecked = !deselectedIds.contains(photo.id)
                                Box(
                                    modifier = Modifier
                                        .size(width = 104.dp, height = 82.dp)
                                        .clip(AppleShapes.Small)
                                        .border(
                                            width = if (isChecked) 2.5.dp else 1.dp,
                                            color = if (isChecked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                            shape = AppleShapes.Small
                                        )
                                        .clickable {
                                            if (isChecked) deselectedIds.add(photo.id) else deselectedIds.remove(photo.id)
                                        }
                                ) {
                                    AsyncImage(
                                        model = File(photo.filePath),
                                        contentDescription = photo.asLocation,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    if (isChecked) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(4.dp)
                                                .size(20.dp)
                                                .background(Color.White, AppleShapes.Pill)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Action Buttons (Apple Pill Grammar)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Button(
                    onClick = {
                        if (pendingQueue > 0) {
                            Toast.makeText(context, "Tunggu proses penyimpanan foto selesai...", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val p = project ?: return@Button
                        val g = group ?: return@Button
                        val chosen = selectedPhotos.reversed()
                        if (chosen.isEmpty()) {
                            Toast.makeText(context, "Pilih minimal 1 foto", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        isExporting = true
                        scope.launch {
                            try {
                                val file = withContext(Dispatchers.IO) {
                                    PdfReportGenerator.generate(context, p, g, chosen, buildConfig())
                                }
                                lastExportedFile = Pair(file, "application/pdf")
                                Toast.makeText(context, "PDF siap: ${file.name}", Toast.LENGTH_SHORT).show()
                            } catch (e: Exception) {
                                Toast.makeText(context, "Gagal export PDF: ${e.message}", Toast.LENGTH_LONG).show()
                            } finally {
                                isExporting = false
                            }
                        }
                    },
                    enabled = !isExporting && selectedPhotos.isNotEmpty() && pendingQueue == 0,
                    shape = AppleShapes.Pill,
                    modifier = Modifier.weight(1f).height(50.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Export PDF", style = MaterialTheme.typography.labelLarge)
                }

                OutlinedButton(
                    onClick = {
                        if (pendingQueue > 0) {
                            Toast.makeText(context, "Tunggu proses penyimpanan foto selesai...", Toast.LENGTH_SHORT).show()
                            return@OutlinedButton
                        }
                        val p = project ?: return@OutlinedButton
                        val g = group ?: return@OutlinedButton
                        val chosen = selectedPhotos.reversed()
                        if (chosen.isEmpty()) {
                            Toast.makeText(context, "Pilih minimal 1 foto", Toast.LENGTH_SHORT).show()
                            return@OutlinedButton
                        }
                        isExporting = true
                        scope.launch {
                            try {
                                val file = withContext(Dispatchers.IO) {
                                    ExcelReportGenerator.generate(context, p, g, chosen, buildConfig(), selectedExcelFormat)
                                }
                                lastExportedFile = Pair(file, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                                Toast.makeText(context, "Excel (.xlsx) siap: ${file.name}", Toast.LENGTH_SHORT).show()
                            } catch (e: Exception) {
                                Toast.makeText(context, "Gagal export Excel: ${e.message}", Toast.LENGTH_LONG).show()
                            } finally {
                                isExporting = false
                            }
                        }
                    },
                    enabled = !isExporting && selectedPhotos.isNotEmpty() && pendingQueue == 0,
                    shape = AppleShapes.Pill,
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier.weight(1f).height(50.dp),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Export Excel", style = MaterialTheme.typography.labelLarge)
                }
            }

            if (isExporting) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Menyusun laporan...", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground)
                }
            }

            lastExportedFile?.let { (file, mime) ->
                Surface(
                    shape = AppleShapes.Card,
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    border = AppleHairlineBorder()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            "Laporan Siap",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            "${file.name} (${file.length() / 1024} KB)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { openFile(context, file, mime) },
                                shape = AppleShapes.Pill,
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Buka")
                            }
                            OutlinedButton(
                                onClick = { shareFile(context, file, mime) },
                                shape = AppleShapes.Pill,
                                border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Bagikan")
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(28.dp))
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = System.currentTimeMillis())
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        reportDate = SimpleDateFormat("EEEE / dd MMMM yyyy", Locale("id", "ID")).format(Date(millis))
                    }
                    showDatePicker = false
                }) { Text("Pilih") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Batal") }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

private fun openFile(context: Context, file: File, mimeType: String) {
    try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, mimeType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Buka Laporan"))
    } catch (e: Exception) {
        Toast.makeText(context, "Tidak ada aplikasi pembuka file ini", Toast.LENGTH_SHORT).show()
    }
}

private fun shareFile(context: Context, file: File, mimeType: String) {
    try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Bagikan Laporan QC"))
    } catch (e: Exception) {
        Toast.makeText(context, "Gagal membagikan file: ${e.message}", Toast.LENGTH_SHORT).show()
    }
}
