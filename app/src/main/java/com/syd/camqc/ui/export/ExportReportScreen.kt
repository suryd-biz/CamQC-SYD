package com.syd.camqc.ui.export

import android.content.Context
import android.content.Intent
import android.os.Environment
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.syd.camqc.data.local.InspectionGroupEntity
import com.syd.camqc.data.local.PhotoRecordEntity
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

private enum class PhotoSortOrder(val label: String) {
    NEWEST("Terbaru"),
    OLDEST("Terlama")
}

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

    val defaultDate = remember {
        SimpleDateFormat("EEEE / dd MMMM yyyy", Locale("id", "ID")).format(Date())
    }

    var editProjectName by remember(project) { mutableStateOf(project?.name.orEmpty()) }
    var editLocation by remember(project) { mutableStateOf(project?.location.orEmpty()) }
    var editActivity by remember(group) { mutableStateOf(group?.itemName.orEmpty()) }
    var reportTitle by remember(group) {
        val item = group?.itemName.orEmpty().uppercase(Locale.getDefault())
        mutableStateOf(if (item.isNotBlank()) "DOKUMENTASI $item" else "DOKUMENTASI CEKLIS PEKERJAAN")
    }
    var reportDate by remember { mutableStateOf(defaultDate) }
    var docNumber by remember { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }

    var includeSignature by remember { mutableStateOf(PrefsManager.getIncludeSignature(context)) }
    var includeFooterWatermark by remember { mutableStateOf(PrefsManager.getIncludeFooterWatermark(context)) }
    var customFooterText by remember { mutableStateOf(PrefsManager.getCustomFooterText(context)) }
    var qcName by remember { mutableStateOf(PrefsManager.getQcName(context)) }
    var mkName by remember { mutableStateOf(PrefsManager.getMkName(context)) }

    var selectedPdfLayout by remember { mutableStateOf(PdfLayoutMode.GRID_2X3) }
    var selectedPhotoOrientation by remember { mutableStateOf(PhotoOrientationMode.LANDSCAPE) }
    val perPhotoOrientation = remember { mutableStateMapOf<Long, PhotoOrientationMode>() }
    var selectedCompression by remember { mutableStateOf(PdfCompressionMode.SEIMBANG) }

    var selectedExcelFormat by remember(group) {
        mutableStateOf(
            if (group?.division.equals("Defect List", ignoreCase = true)) {
                ExcelExportFormat.DEFECT_LIST
            } else {
                ExcelExportFormat.CHECKLIST
            }
        )
    }

    // Manual photo selection
    val selectedIds = remember { mutableStateListOf<Long>() }
    var showPhotoPickerModal by remember { mutableStateOf(false) }
    var previewPhoto by remember { mutableStateOf<PhotoRecordEntity?>(null) }

    val selectedPhotos = remember(selectedIds.toList(), allPhotos) {
        val map = allPhotos.associateBy { it.id }
        selectedIds.mapNotNull { map[it] }
    }

    var isExporting by remember { mutableStateOf(false) }

    // Paginated Export History (5 items per page)
    var exportedFiles by remember { mutableStateOf<List<File>>(emptyList()) }
    var historyPage by remember { mutableIntStateOf(0) }
    val historyPageSize = 5

    fun refreshExportedFiles() {
        val dir = File(context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: context.filesDir, "CamQC")
        exportedFiles = if (dir.exists()) {
            dir.listFiles()
                ?.filter { it.isFile && (it.name.endsWith(".pdf", true) || it.name.endsWith(".xlsx", true)) }
                ?.sortedByDescending { it.lastModified() }
                ?: emptyList()
        } else emptyList()
        val maxPage = ((exportedFiles.size - 1).coerceAtLeast(0)) / historyPageSize
        if (historyPage > maxPage) historyPage = maxPage
    }
    LaunchedEffect(Unit) { refreshExportedFiles() }

    fun buildConfig(): ReportConfig {
        PrefsManager.setIncludeSignature(context, includeSignature)
        PrefsManager.setIncludeFooterWatermark(context, includeFooterWatermark)
        PrefsManager.setCustomFooterText(context, customFooterText.trim())
        PrefsManager.setQcName(context, qcName.trim())
        PrefsManager.setMkName(context, mkName.trim())
        return ReportConfig(
            projectName = editProjectName.trim(),
            projectLocation = editLocation.trim(),
            activityName = editActivity.trim(),
            title = reportTitle.trim().ifBlank { "DOKUMENTASI PEKERJAAN" },
            docNumber = docNumber.trim(),
            reportDate = reportDate.trim().ifBlank { defaultDate },
            qcName = qcName.trim(),
            mkName = mkName.trim(),
            layoutMode = selectedPdfLayout,
            photoOrientation = selectedPhotoOrientation,
            photoOrientations = perPhotoOrientation.toMap(),
            compressionMode = selectedCompression,
            logoOwnerPath = PrefsManager.getLogoOwnerPath(context),
            logoConsultantPath = PrefsManager.getLogoConsultantPath(context),
            logoContractorPath = PrefsManager.getLogoContractorPath(context),
            includeSignature = includeSignature,
            includeFooterWatermark = includeFooterWatermark,
            customFooterText = customFooterText.trim()
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                "Export Laporan",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "${selectedPhotos.size} dari ${allPhotos.size} foto dipilih",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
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
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Card 1: Identitas Kop Laporan
            Surface(
                shape = AppleShapes.Card,
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = AppleHairlineBorder()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Identitas Kop Laporan",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    OutlinedTextField(
                        value = reportTitle,
                        onValueChange = { reportTitle = it },
                        label = { Text("Judul Dokumentasi") },
                        singleLine = true,
                        colors = appleOutlinedFieldColors(),
                        shape = AppleShapes.Medium,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editProjectName,
                        onValueChange = { editProjectName = it },
                        label = { Text("Proyek") },
                        singleLine = true,
                        colors = appleOutlinedFieldColors(),
                        shape = AppleShapes.Medium,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editLocation,
                        onValueChange = { editLocation = it },
                        label = { Text("Lokasi") },
                        singleLine = true,
                        colors = appleOutlinedFieldColors(),
                        shape = AppleShapes.Medium,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editActivity,
                        onValueChange = { editActivity = it },
                        label = { Text("Kegiatan") },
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
                            label = { Text("Hari / Tanggal") },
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

            // Card 2: Pilih Foto + Atur Posisi Satu-Satu (L/P)
            Surface(
                shape = AppleShapes.Card,
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = AppleHairlineBorder()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Pilih Foto (${selectedPhotos.size}/${allPhotos.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "Ketuk badge L/P pada foto untuk ubah posisi satu-satu",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (selectedIds.isNotEmpty()) {
                            TextButton(onClick = {
                                selectedIds.clear()
                                perPhotoOrientation.clear()
                            }) {
                                Text("Reset", color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { showPhotoPickerModal = true },
                            enabled = allPhotos.isNotEmpty(),
                            shape = AppleShapes.Pill,
                            modifier = Modifier.weight(1f),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Pilih Foto (Grid)", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        }

                        OutlinedButton(
                            onClick = {
                                selectedIds.clear()
                                selectedIds.addAll(allPhotos.reversed().map { it.id })
                            },
                            enabled = allPhotos.isNotEmpty(),
                            shape = AppleShapes.Pill,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                        ) {
                            Text("Semua", color = MaterialTheme.colorScheme.onSurface, maxLines = 1)
                        }
                    }

                    if (selectedPhotos.isNotEmpty()) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            selectedPhotos.forEachIndexed { idx, photo ->
                                val curOrient = perPhotoOrientation[photo.id] ?: selectedPhotoOrientation
                                Box(
                                    modifier = Modifier
                                        .size(width = 116.dp, height = 88.dp)
                                        .clip(AppleShapes.Small)
                                        .border(1.5.dp, MaterialTheme.colorScheme.primary, AppleShapes.Small)
                                ) {
                                    AsyncImage(
                                        model = File(photo.filePath),
                                        contentDescription = null,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .clickable { previewPhoto = photo }
                                    )
                                    // Nomor urut
                                    Surface(
                                        shape = AppleShapes.Pill,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.align(Alignment.TopStart).padding(4.dp)
                                    ) {
                                        Text(
                                            text = "${idx + 1}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                        )
                                    }
                                    // Tombol hapus dari pilihan
                                    Surface(
                                        shape = AppleShapes.Pill,
                                        color = Color.Black.copy(alpha = 0.65f),
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .clickable {
                                                selectedIds.remove(photo.id)
                                                perPhotoOrientation.remove(photo.id)
                                            }
                                    ) {
                                        Icon(
                                            Icons.Default.Close,
                                            contentDescription = "Hapus",
                                            tint = Color.White,
                                            modifier = Modifier.padding(3.dp).size(14.dp)
                                        )
                                    }
                                    // Tombol Toggle Posisi Satu-Satu (Landscape / Portrait)
                                    Surface(
                                        shape = AppleShapes.Pill,
                                        color = Color.Black.copy(alpha = 0.72f),
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .padding(4.dp)
                                            .clickable {
                                                val next = if (curOrient == PhotoOrientationMode.LANDSCAPE) {
                                                    PhotoOrientationMode.PORTRAIT
                                                } else {
                                                    PhotoOrientationMode.LANDSCAPE
                                                }
                                                perPhotoOrientation[photo.id] = next
                                            }
                                    ) {
                                        Text(
                                            text = if (curOrient == PhotoOrientationMode.LANDSCAPE) "Landscape" else "Portrait",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Card 3: Layout PDF, Posisi Semua Foto, Kompresi PDF, & Format Excel
            Surface(
                shape = AppleShapes.Card,
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = AppleHairlineBorder()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Layout PDF A4", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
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

                    Text("Posisi Semua Foto (PDF)", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PhotoOrientationMode.entries.forEach { orient ->
                            FilterChip(
                                selected = selectedPhotoOrientation == orient,
                                onClick = {
                                    selectedPhotoOrientation = orient
                                    // Terapkan ke semua foto (reset override individu)
                                    perPhotoOrientation.clear()
                                },
                                label = { Text(orient.label, style = MaterialTheme.typography.labelMedium) },
                                shape = AppleShapes.Pill,
                                colors = appleFilterChipColors()
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text("Kompresi Ukuran PDF", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                    Text(
                        "Perkecil ukuran file tanpa membuat foto pecah",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PdfCompressionMode.entries.forEach { comp ->
                            FilterChip(
                                selected = selectedCompression == comp,
                                onClick = { selectedCompression = comp },
                                label = { Text(comp.label, style = MaterialTheme.typography.labelMedium) },
                                shape = AppleShapes.Pill,
                                colors = appleFilterChipColors()
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text("Format Excel (.xlsx)", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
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

            // Card 4: Opsi Tambahan
            Surface(
                shape = AppleShapes.Card,
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = AppleHairlineBorder()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Opsi Tambahan", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Kolom Tanda Tangan", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text("Diperiksa Oleh & Disetujui Oleh", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = includeSignature, onCheckedChange = { includeSignature = it })
                    }

                    if (includeSignature) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Footer Custom", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text("Tampilkan teks khusus di bagian bawah halaman", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = includeFooterWatermark, onCheckedChange = { includeFooterWatermark = it })
                    }

                    if (includeFooterWatermark) {
                        OutlinedTextField(
                            value = customFooterText,
                            onValueChange = { customFooterText = it },
                            label = { Text("Teks Footer") },
                            placeholder = { Text("Misal: Dokumen QC - PT Nindya Karya") },
                            singleLine = true,
                            colors = appleOutlinedFieldColors(),
                            shape = AppleShapes.Medium,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            // Tombol Export PDF & Excel
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        if (pendingQueue > 0) {
                            Toast.makeText(context, "Tunggu proses penyimpanan foto selesai...", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val p = project ?: return@Button
                        val g = group ?: return@Button
                        if (selectedPhotos.isEmpty()) {
                            Toast.makeText(context, "Pilih minimal 1 foto terlebih dahulu", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        isExporting = true
                        scope.launch {
                            try {
                                val file = withContext(Dispatchers.IO) {
                                    PdfReportGenerator.generate(context, p, g, selectedPhotos, buildConfig())
                                }
                                historyPage = 0
                                refreshExportedFiles()
                                Toast.makeText(context, "PDF siap (${file.length() / 1024} KB)", Toast.LENGTH_SHORT).show()
                            } catch (e: Exception) {
                                Toast.makeText(context, "Gagal export PDF: ${e.message}", Toast.LENGTH_LONG).show()
                            } finally {
                                isExporting = false
                            }
                        }
                    },
                    enabled = !isExporting && selectedPhotos.isNotEmpty() && pendingQueue == 0,
                    shape = AppleShapes.Pill,
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Export PDF", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                }

                OutlinedButton(
                    onClick = {
                        if (pendingQueue > 0) {
                            Toast.makeText(context, "Tunggu proses penyimpanan foto selesai...", Toast.LENGTH_SHORT).show()
                            return@OutlinedButton
                        }
                        val p = project ?: return@OutlinedButton
                        val g = group ?: return@OutlinedButton
                        if (selectedPhotos.isEmpty()) {
                            Toast.makeText(context, "Pilih minimal 1 foto terlebih dahulu", Toast.LENGTH_SHORT).show()
                            return@OutlinedButton
                        }
                        isExporting = true
                        scope.launch {
                            try {
                                val file = withContext(Dispatchers.IO) {
                                    ExcelReportGenerator.generate(context, p, g, selectedPhotos, buildConfig(), selectedExcelFormat)
                                }
                                historyPage = 0
                                refreshExportedFiles()
                                Toast.makeText(context, "Excel siap (${file.length() / 1024} KB)", Toast.LENGTH_SHORT).show()
                            } catch (e: Exception) {
                                Toast.makeText(context, "Gagal export Excel: ${e.message}", Toast.LENGTH_LONG).show()
                            } finally {
                                isExporting = false
                            }
                        }
                    },
                    enabled = !isExporting && selectedPhotos.isNotEmpty() && pendingQueue == 0,
                    shape = AppleShapes.Pill,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                    modifier = Modifier.weight(1f).height(48.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary)
                ) {
                    Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Export Excel", style = MaterialTheme.typography.labelLarge, maxLines = 1)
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
                    Text("Menyusun & mengompresi laporan...", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground)
                }
            }

            // Card 5: Riwayat Laporan dengan Pagination (5 item / halaman)
            Surface(
                shape = AppleShapes.Card,
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = AppleHairlineBorder()
            ) {
                val totalPages = maxOf(1, (exportedFiles.size + historyPageSize - 1) / historyPageSize)
                val safePage = historyPage.coerceIn(0, totalPages - 1)
                val pageItems = exportedFiles.drop(safePage * historyPageSize).take(historyPageSize)

                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "Riwayat Laporan (${exportedFiles.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (exportedFiles.isEmpty()) {
                        Text(
                            "Belum ada laporan yang di-export.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val fmtDate = remember { SimpleDateFormat("dd/MM/yy HH:mm", Locale("id", "ID")) }
                        pageItems.forEachIndexed { idx, file ->
                            val isPdf = file.name.endsWith(".pdf", true)
                            val mime = if (isPdf) "application/pdf" else "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                            if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (isPdf) Icons.Default.PictureAsPdf else Icons.Default.TableChart,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = file.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sizeKb = file.length() / 1024
                                    val sizeText = if (sizeKb >= 1024) String.format(Locale.US, "%.2f MB", sizeKb / 1024f) else "$sizeKb KB"
                                    Text(
                                        text = "$sizeText • ${fmtDate.format(Date(file.lastModified()))}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1
                                    )
                                }
                                IconButton(onClick = { openFile(context, file, mime) }, modifier = Modifier.size(36.dp)) {
                                    Icon(Icons.Default.OpenInNew, contentDescription = "Buka", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(19.dp))
                                }
                                IconButton(onClick = { shareFile(context, file, mime) }, modifier = Modifier.size(36.dp)) {
                                    Icon(Icons.Default.Share, contentDescription = "Bagikan", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(19.dp))
                                }
                                IconButton(onClick = {
                                    file.delete()
                                    refreshExportedFiles()
                                }, modifier = Modifier.size(36.dp)) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Hapus", tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(19.dp))
                                }
                            }
                        }

                        if (totalPages > 1) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { if (safePage > 0) historyPage = safePage - 1 },
                                    enabled = safePage > 0,
                                    shape = AppleShapes.Pill,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)
                                ) {
                                    Text("Sebelumnya", style = MaterialTheme.typography.labelMedium)
                                }
                                Text(
                                    text = "Hal ${safePage + 1} / $totalPages",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                OutlinedButton(
                                    onClick = { if (safePage < totalPages - 1) historyPage = safePage + 1 },
                                    enabled = safePage < totalPages - 1,
                                    shape = AppleShapes.Pill,
                                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp)
                                ) {
                                    Text("Berikutnya", style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    if (showPhotoPickerModal) {
        PhotoPickerFullScreenOverlay(
            allPhotos = allPhotos,
            selectedIds = selectedIds,
            onPreviewPhoto = { photo -> previewPhoto = photo },
            onDismiss = { showPhotoPickerModal = false }
        )
    }

    previewPhoto?.let { photo ->
        PhotoPreviewOverlay(
            photo = photo,
            onDismiss = { previewPhoto = null }
        )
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhotoPickerFullScreenOverlay(
    allPhotos: List<PhotoRecordEntity>,
    selectedIds: MutableList<Long>,
    onPreviewPhoto: (PhotoRecordEntity) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)

    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("Semua") }
    var sortOrder by remember { mutableStateOf(PhotoSortOrder.NEWEST) }
    val statusOptions = listOf("Semua", "Progress", "Before", "After", "Approved")

    val filteredPhotos = remember(allPhotos, searchQuery, statusFilter, sortOrder) {
        val base = allPhotos.filter { photo ->
            val matchStatus = statusFilter == "Semua" || photo.status.equals(statusFilter, ignoreCase = true)
            val q = searchQuery.trim().lowercase(Locale.ROOT)
            val matchQuery = q.isEmpty() ||
                photo.asLocation.lowercase(Locale.ROOT).contains(q) ||
                photo.note.lowercase(Locale.ROOT).contains(q)
            matchStatus && matchQuery
        }
        when (sortOrder) {
            PhotoSortOrder.NEWEST -> base.sortedByDescending { it.timestamp }
            PhotoSortOrder.OLDEST -> base.sortedBy { it.timestamp }
        }
    }

    // Dirender langsung di dalam Window Activity (bukan Dialog) agar insets navigation bar 100% responsif & tidak pernah terpotong!
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Text(
                            "Pilih Foto (${selectedIds.size})",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Tutup", tint = MaterialTheme.colorScheme.onSurface)
                        }
                    },
                    actions = {
                        TextButton(onClick = {
                            if (selectedIds.size == filteredPhotos.size && filteredPhotos.isNotEmpty()) {
                                selectedIds.clear()
                            } else {
                                filteredPhotos.forEach { p ->
                                    if (!selectedIds.contains(p.id)) selectedIds.add(p.id)
                                }
                            }
                        }) {
                            Text("Pilih Filter", color = MaterialTheme.colorScheme.primary, maxLines = 1)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            }
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.navigationBarsPadding()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${selectedIds.size} foto dipilih",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = onDismiss,
                            shape = AppleShapes.Pill,
                            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp)
                        ) {
                            Text("Selesai", style = MaterialTheme.typography.labelLarge, maxLines = 1)
                        }
                    }
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Cari Lokasi atau Catatan...", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                colors = appleOutlinedFieldColors(),
                shape = AppleShapes.Pill,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PhotoSortOrder.entries.forEach { order ->
                    FilterChip(
                        selected = sortOrder == order,
                        onClick = { sortOrder = order },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Sort,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                        },
                        label = { Text(order.label, style = MaterialTheme.typography.labelMedium) },
                        shape = AppleShapes.Pill,
                        colors = appleFilterChipColors()
                    )
                }
                VerticalDivider(modifier = Modifier.height(20.dp), color = MaterialTheme.colorScheme.outline)
                statusOptions.forEach { st ->
                    FilterChip(
                        selected = statusFilter == st,
                        onClick = { statusFilter = st },
                        label = { Text(st, style = MaterialTheme.typography.labelMedium) },
                        shape = AppleShapes.Pill,
                        colors = appleFilterChipColors()
                    )
                }
            }

            LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f).fillMaxWidth()
            ) {
                items(filteredPhotos, key = { it.id }) { photo ->
                    val orderIdx = selectedIds.indexOf(photo.id)
                    val isSelected = orderIdx >= 0
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(4f / 3f)
                            .clip(AppleShapes.Small)
                            .border(
                                width = if (isSelected) 3.dp else 1.dp,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                shape = AppleShapes.Small
                            )
                            .clickable {
                                if (isSelected) selectedIds.remove(photo.id) else selectedIds.add(photo.id)
                            }
                    ) {
                        AsyncImage(
                            model = File(photo.filePath),
                            contentDescription = photo.asLocation,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        // Tombol Preview (Zoom) di pojok kiri atas
                        Surface(
                            shape = AppleShapes.Pill,
                            color = Color.Black.copy(alpha = 0.6f),
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(4.dp)
                                .clickable { onPreviewPhoto(photo) }
                        ) {
                            Icon(
                                imageVector = Icons.Default.ZoomIn,
                                contentDescription = "Preview Foto",
                                tint = Color.White,
                                modifier = Modifier.padding(4.dp).size(14.dp)
                            )
                        }
                        if (isSelected) {
                            Surface(
                                shape = AppleShapes.Pill,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp)
                            ) {
                                Text(
                                    text = "${orderIdx + 1}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (photo.asLocation.isNotBlank()) {
                            Surface(
                                color = Color.Black.copy(alpha = 0.6f),
                                modifier = Modifier.align(Alignment.BottomStart).fillMaxWidth()
                            ) {
                                Text(
                                    text = photo.asLocation,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PhotoPreviewOverlay(
    photo: PhotoRecordEntity,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    val fmt = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale("id", "ID")) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = Color.Black
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, contentDescription = "Tutup", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = photo.asLocation.ifBlank { "Preview Foto" },
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${photo.status} • ${fmt.format(Date(photo.timestamp))}",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFCCCCCC)
                    )
                }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(12.dp),
                contentAlignment = Alignment.Center
            ) {
                AsyncImage(
                    model = File(photo.filePath),
                    contentDescription = photo.asLocation,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }

            if (photo.note.isNotBlank()) {
                Surface(
                    color = Color(0xFF1C1C1E),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = photo.note,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    )
                }
            }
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
