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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.syd.camqc.data.local.InspectionGroupEntity
import com.syd.camqc.data.local.ProjectEntity
import com.syd.camqc.data.local.QcDao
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
    isDarkMode: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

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

    val defaultDocNo = remember(group) {
        val divCode = (group?.division ?: "QC").take(3).uppercase(Locale.US)
        val ym = SimpleDateFormat("yyyy/MM", Locale.US).format(Date())
        "QC/DOC/$divCode/$ym/001"
    }

    var reportTitle by remember { mutableStateOf("DOKUMENTASI INSPEKSI PEKERJAAN (QC)") }
    var docNumber by remember(defaultDocNo) { mutableStateOf(defaultDocNo) }
    var qcName by remember { mutableStateOf(PrefsManager.getQcName(context)) }
    var mkName by remember { mutableStateOf(PrefsManager.getMkName(context)) }
    var selectedLayout by remember { mutableStateOf(PdfLayoutMode.GRID_2X2) }

    val selectedIds = remember { mutableStateListOf<Long>() }
    LaunchedEffect(allPhotos) {
        if (selectedIds.isEmpty() && allPhotos.isNotEmpty()) {
            selectedIds.addAll(allPhotos.map { it.id })
        }
    }

    var isExporting by remember { mutableStateOf(false) }
    var lastExportedFile by remember { mutableStateOf<Pair<File, String>?>(null) }

    val bgGradient = if (isDarkMode) {
        Brush.verticalGradient(listOf(Color(0xFF0F172A), Color(0xFF162B36)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFFE3FDFD), Color(0xFFCBF1F5)))
    }

    fun buildConfig(): ReportConfig {
        PrefsManager.setQcName(context, qcName.trim())
        PrefsManager.setMkName(context, mkName.trim())
        return ReportConfig(
            title = reportTitle.trim().ifBlank { "DOKUMENTASI INSPEKSI PEKERJAAN (QC)" },
            docNumber = docNumber.trim(),
            qcName = qcName.trim(),
            mkName = mkName.trim(),
            layoutMode = selectedLayout,
            logoLeftPath = PrefsManager.getLogoLeftPath(context),
            logoRightPath = PrefsManager.getLogoRightPath(context)
        )
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Export Laporan QC", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(
                            "${selectedIds.size} dari ${allPhotos.size} foto dipilih",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(bgGradient)
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Identitas Dokumen", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.primary)
                    OutlinedTextField(
                        value = reportTitle,
                        onValueChange = { reportTitle = it },
                        label = { Text("Judul Laporan") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = docNumber,
                        onValueChange = { docNumber = it },
                        label = { Text("Nomor Dokumen") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = qcName,
                            onValueChange = { qcName = it },
                            label = { Text("Nama QC") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = mkName,
                            onValueChange = { mkName = it },
                            label = { Text("Nama MK / Pengawas") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Layout PDF A4", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.primary)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PdfLayoutMode.entries.forEach { mode ->
                            FilterChip(
                                selected = selectedLayout == mode,
                                onClick = { selectedLayout = mode },
                                label = { Text(mode.label, fontSize = 12.sp) }
                            )
                        }
                    }
                }
            }

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))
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
                        Text("Pilih Foto (${selectedIds.size})", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.primary)
                        TextButton(onClick = {
                            if (selectedIds.size == allPhotos.size) {
                                selectedIds.clear()
                            } else {
                                selectedIds.clear()
                                selectedIds.addAll(allPhotos.map { it.id })
                            }
                        }) {
                            Text(if (selectedIds.size == allPhotos.size) "Batal Semua" else "Pilih Semua")
                        }
                    }

                    if (allPhotos.isEmpty()) {
                        Text("Belum ada foto untuk di-export.", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                    } else {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            allPhotos.forEach { photo ->
                                val isChecked = selectedIds.contains(photo.id)
                                Box(
                                    modifier = Modifier
                                        .size(width = 104.dp, height = 84.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(
                                            width = if (isChecked) 3.dp else 1.dp,
                                            color = if (isChecked) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.4f),
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .clickable {
                                            if (isChecked) selectedIds.remove(photo.id) else selectedIds.add(photo.id)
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
                                                .background(Color.White, RoundedCornerShape(10.dp))
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = {
                        val p = project ?: return@Button
                        val g = group ?: return@Button
                        val chosen = allPhotos.filter { selectedIds.contains(it.id) }.reversed()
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
                                Toast.makeText(context, "PDF berhasil dibuat: ${file.name}", Toast.LENGTH_SHORT).show()
                            } catch (e: Exception) {
                                Toast.makeText(context, "Gagal export PDF: ${e.message}", Toast.LENGTH_LONG).show()
                            } finally {
                                isExporting = false
                            }
                        }
                    },
                    enabled = !isExporting && selectedIds.isNotEmpty(),
                    modifier = Modifier.weight(1f).height(52.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Export PDF", fontWeight = FontWeight.Bold)
                }

                FilledTonalButton(
                    onClick = {
                        val p = project ?: return@FilledTonalButton
                        val g = group ?: return@FilledTonalButton
                        val chosen = allPhotos.filter { selectedIds.contains(it.id) }.reversed()
                        if (chosen.isEmpty()) {
                            Toast.makeText(context, "Pilih minimal 1 foto", Toast.LENGTH_SHORT).show()
                            return@FilledTonalButton
                        }
                        isExporting = true
                        scope.launch {
                            try {
                                val file = withContext(Dispatchers.IO) {
                                    ExcelReportGenerator.generate(context, p, g, chosen, buildConfig())
                                }
                                lastExportedFile = Pair(file, "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
                                Toast.makeText(context, "Excel (.xlsx) berhasil dibuat: ${file.name}", Toast.LENGTH_SHORT).show()
                            } catch (e: Exception) {
                                Toast.makeText(context, "Gagal export Excel: ${e.message}", Toast.LENGTH_LONG).show()
                            } finally {
                                isExporting = false
                            }
                        }
                    },
                    enabled = !isExporting && selectedIds.isNotEmpty(),
                    modifier = Modifier.weight(1f).height(52.dp),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Default.TableChart, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Export Excel", fontWeight = FontWeight.Bold)
                }
            }

            if (isExporting) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Sedang menyusun laporan...", fontSize = 13.sp)
                }
            }

            lastExportedFile?.let { (file, mime) ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("Laporan Siap!", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                        Text("${file.name} (${file.length() / 1024} KB)", fontSize = 12.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { openFile(context, file, mime) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Buka")
                            }
                            OutlinedButton(
                                onClick = { shareFile(context, file, mime) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Bagikan")
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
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
