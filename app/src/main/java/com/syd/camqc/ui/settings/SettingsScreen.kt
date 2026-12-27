package com.syd.camqc.ui.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import com.syd.camqc.BuildConfig
import com.syd.camqc.utils.BackupManager
import com.syd.camqc.utils.PrefsManager
import com.syd.camqc.utils.WatermarkPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    isDarkMode: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showProject by remember { mutableStateOf(PrefsManager.getShowProject(context)) }
    var showGps by remember { mutableStateOf(PrefsManager.getShowGps(context)) }
    var wmPos by remember { mutableStateOf(PrefsManager.getWatermarkPosition(context)) }
    var logoLeft by remember { mutableStateOf(PrefsManager.getLogoLeftPath(context)) }
    var logoRight by remember { mutableStateOf(PrefsManager.getLogoRightPath(context)) }
    var isBusy by remember { mutableStateOf(false) }

    val pickLeftLogo = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val saved = copyUriToInternal(context, uri, "logo_left.png")
            if (saved != null) {
                PrefsManager.setLogoLeftPath(context, saved)
                logoLeft = saved
                Toast.makeText(context, "Logo Kiri disimpan", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val pickRightLogo = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            val saved = copyUriToInternal(context, uri, "logo_right.png")
            if (saved != null) {
                PrefsManager.setLogoRightPath(context, saved)
                logoRight = saved
                Toast.makeText(context, "Logo Kanan disimpan", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val restorePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            isBusy = true
            scope.launch {
                try {
                    val count = withContext(Dispatchers.IO) {
                        BackupManager.restoreBackupZip(context, uri)
                    }
                    Toast.makeText(
                        context,
                        "Restore selesai ($count file). Tutup dan buka ulang aplikasi untuk memuat data.",
                        Toast.LENGTH_LONG
                    ).show()
                } catch (e: Exception) {
                    Toast.makeText(context, "Gagal restore: ${e.message}", Toast.LENGTH_LONG).show()
                } finally {
                    isBusy = false
                }
            }
        }
    }

    val bgGradient = if (isDarkMode) {
        Brush.verticalGradient(listOf(Color(0xFF0F172A), Color(0xFF162B36)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFFE3FDFD), Color(0xFFCBF1F5)))
    }

    Scaffold(
        containerColor = Color.Transparent,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Pengaturan CamQC", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(
                            "v${BuildConfig.VERSION_NAME} • Kop, Watermark & Backup",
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
            // 1. Logo Kop PDF
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("Logo Kop Surat PDF", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.primary)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        LogoSlot(
                            title = "Logo Kiri (Owner)",
                            path = logoLeft,
                            onPick = { pickLeftLogo.launch("image/*") },
                            onClear = {
                                PrefsManager.setLogoLeftPath(context, null)
                                logoLeft = null
                            },
                            modifier = Modifier.weight(1f)
                        )
                        LogoSlot(
                            title = "Logo Kanan (Kontraktor)",
                            path = logoRight,
                            onPick = { pickRightLogo.launch("image/*") },
                            onClear = {
                                PrefsManager.setLogoRightPath(context, null)
                                logoRight = null
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 2. Pengaturan Watermark
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Kustomisasi Watermark Foto", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.primary)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Tampilkan Nama Proyek", fontSize = 14.sp)
                        Switch(
                            checked = showProject,
                            onCheckedChange = {
                                showProject = it
                                PrefsManager.setShowProject(context, it)
                            }
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Tampilkan Koordinat GPS", fontSize = 14.sp)
                        Switch(
                            checked = showGps,
                            onCheckedChange = {
                                showGps = it
                                PrefsManager.setShowGps(context, it)
                            }
                        )
                    }

                    Text("Posisi Stempel:", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WatermarkPosition.entries.forEach { pos ->
                            FilterChip(
                                selected = wmPos == pos,
                                onClick = {
                                    wmPos = pos
                                    PrefsManager.setWatermarkPosition(context, pos)
                                },
                                label = { Text(pos.label, fontSize = 12.sp) }
                            )
                        }
                    }
                }
            }

            // 3. Backup & Restore ZIP
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Backup & Restore Data (ZIP)", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = MaterialTheme.colorScheme.primary)
                    Text(
                        "Simpan seluruh database proyek dan foto inspeksi ke 1 file ZIP agar aman saat ganti HP atau arsip ke laptop.",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.72f)
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                isBusy = true
                                scope.launch {
                                    try {
                                        val zip = withContext(Dispatchers.IO) {
                                            BackupManager.createBackupZip(context)
                                        }
                                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.provider", zip)
                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                            type = "application/zip"
                                            putExtra(Intent.EXTRA_STREAM, uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        context.startActivity(Intent.createChooser(intent, "Simpan / Bagikan Backup CamQC"))
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "Gagal backup: ${e.message}", Toast.LENGTH_LONG).show()
                                    } finally {
                                        isBusy = false
                                    }
                                }
                            },
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Backup ZIP")
                        }

                        OutlinedButton(
                            onClick = { restorePicker.launch(arrayOf("application/zip", "application/octet-stream")) },
                            enabled = !isBusy,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Restore ZIP")
                        }
                    }

                    if (isBusy) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
private fun LogoSlot(
    title: String,
    path: String?,
    onPick: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Box(
            modifier = Modifier
                .size(84.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            if (!path.isNullOrBlank() && File(path).exists()) {
                AsyncImage(
                    model = File(path),
                    contentDescription = title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().padding(6.dp)
                )
            } else {
                Icon(Icons.Default.Image, contentDescription = null, tint = Color.Gray)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            FilledTonalButton(
                onClick = onPick,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                modifier = Modifier.height(32.dp)
            ) { Text("Pilih", fontSize = 11.sp) }
            if (!path.isNullOrBlank()) {
                IconButton(onClick = onClear, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.Close, contentDescription = "Hapus", modifier = Modifier.size(16.dp))
                }
            }
        }
    }
}

private fun copyUriToInternal(context: Context, uri: Uri, filename: String): String? {
    return try {
        val outFile = File(context.filesDir, filename)
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(outFile).use { output -> input.copyTo(output) }
        }
        outFile.absolutePath
    } catch (_: Exception) {
        null
    }
}
