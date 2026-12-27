package com.syd.camqc.ui.settings

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.syd.camqc.BuildConfig
import com.syd.camqc.ui.theme.*
import com.syd.camqc.utils.BackupManager
import com.syd.camqc.utils.PrefsManager
import com.syd.camqc.utils.WatermarkLogoSource
import com.syd.camqc.utils.WatermarkPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showProject by remember { mutableStateOf(PrefsManager.getShowProject(context)) }
    var showGps by remember { mutableStateOf(PrefsManager.getShowGps(context)) }
    var showWmLogo by remember { mutableStateOf(PrefsManager.getShowWatermarkLogo(context)) }
    var wmLogoSource by remember { mutableStateOf(PrefsManager.getWatermarkLogoSource(context)) }
    var logoManual by remember { mutableStateOf(PrefsManager.getLogoManualPath(context)) }
    var wmLogoPos by remember { mutableStateOf(PrefsManager.getWatermarkLogoPosition(context)) }
    var wmLogoMargin by remember { mutableFloatStateOf(PrefsManager.getWatermarkLogoMarginPct(context)) }
    var wmPos by remember { mutableStateOf(PrefsManager.getWatermarkPosition(context)) }

    var logoOwner by remember { mutableStateOf(PrefsManager.getLogoOwnerPath(context)) }
    var logoConsultant by remember { mutableStateOf(PrefsManager.getLogoConsultantPath(context)) }
    var logoContractor by remember { mutableStateOf(PrefsManager.getLogoContractorPath(context)) }
    var logoRefreshKey by remember { mutableIntStateOf(0) }
    var isBusy by remember { mutableStateOf(false) }

    val pickOwnerLogo = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) { saveSanitizedLogo(context, uri, "logo_owner.png") }
                if (saved != null) {
                    PrefsManager.setLogoOwnerPath(context, saved)
                    logoOwner = saved
                    logoRefreshKey++
                    Toast.makeText(context, "Logo Owner disimpan", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Gagal membaca gambar logo", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val pickConsultantLogo = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) { saveSanitizedLogo(context, uri, "logo_consultant.png") }
                if (saved != null) {
                    PrefsManager.setLogoConsultantPath(context, saved)
                    logoConsultant = saved
                    logoRefreshKey++
                    Toast.makeText(context, "Logo Konsultan MK disimpan", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Gagal membaca gambar logo", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val pickManualLogo = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) { saveSanitizedLogo(context, uri, "logo_manual.png") }
                if (saved != null) {
                    PrefsManager.setLogoManualPath(context, saved)
                    logoManual = saved
                    logoRefreshKey++
                    Toast.makeText(context, "Logo manual foto disimpan", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Gagal membaca gambar logo", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val pickContractorLogo = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) { saveSanitizedLogo(context, uri, "logo_contractor.png") }
                if (saved != null) {
                    PrefsManager.setLogoContractorPath(context, saved)
                    logoContractor = saved
                    logoRefreshKey++
                    Toast.makeText(context, "Logo Kontraktor disimpan", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(context, "Gagal membaca gambar logo", Toast.LENGTH_SHORT).show()
                }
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

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                "Pengaturan",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                "CamQC v${BuildConfig.VERSION_NAME}",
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
            // 1. 3 Logo Kop Surat (Owner | Konsultan MK | Kontraktor)
            Surface(
                shape = AppleShapes.Card,
                color = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.onSurface,
                border = AppleHairlineBorder()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text(
                        "Logo Kop Surat (PDF & Excel)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        "Posisi otomatis: Kiri (Owner), Tengah (Konsultan MK), Kanan (Kontraktor Pelaksana).",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LogoSlot(
                            title = "Owner\n(Kiri)",
                            path = logoOwner,
                            refreshKey = logoRefreshKey,
                            onPick = { pickOwnerLogo.launch("image/*") },
                            onClear = {
                                PrefsManager.setLogoOwnerPath(context, null)
                                logoOwner = null
                            },
                            modifier = Modifier.weight(1f)
                        )
                        LogoSlot(
                            title = "Konsultan MK\n(Tengah)",
                            path = logoConsultant,
                            refreshKey = logoRefreshKey,
                            onPick = { pickConsultantLogo.launch("image/*") },
                            onClear = {
                                PrefsManager.setLogoConsultantPath(context, null)
                                logoConsultant = null
                            },
                            modifier = Modifier.weight(1f)
                        )
                        LogoSlot(
                            title = "Kontraktor\n(Kanan)",
                            path = logoContractor,
                            refreshKey = logoRefreshKey,
                            onPick = { pickContractorLogo.launch("image/*") },
                            onClear = {
                                PrefsManager.setLogoContractorPath(context, null)
                                logoContractor = null
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // 2. Pengaturan Watermark Foto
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
                        "Watermark Foto Lapangan",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Tampilkan Nama Proyek", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                        Switch(
                            checked = showProject,
                            onCheckedChange = {
                                showProject = it
                                PrefsManager.setShowProject(context, it)
                            }
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Tampilkan Koordinat GPS", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                        Switch(
                            checked = showGps,
                            onCheckedChange = {
                                showGps = it
                                PrefsManager.setShowGps(context, it)
                            }
                        )
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Text("Posisi Stempel:", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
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
                                label = { Text(pos.label, style = MaterialTheme.typography.labelMedium) },
                                shape = AppleShapes.Pill,
                                colors = appleFilterChipColors()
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
                            Text("Tampilkan Logo di Foto", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
                            Text("Tempel logo transparan tanpa background di atas foto", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = showWmLogo,
                            onCheckedChange = {
                                showWmLogo = it
                                PrefsManager.setShowWatermarkLogo(context, it)
                            }
                        )
                    }

                    if (showWmLogo) {
                        Text("Sumber Logo Foto:", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            WatermarkLogoSource.entries.forEach { src ->
                                FilterChip(
                                    selected = wmLogoSource == src,
                                    onClick = {
                                        wmLogoSource = src
                                        PrefsManager.setWatermarkLogoSource(context, src)
                                    },
                                    label = { Text(src.label, style = MaterialTheme.typography.labelMedium) },
                                    shape = AppleShapes.Pill,
                                    colors = appleFilterChipColors()
                                )
                            }
                        }

                        if (wmLogoSource == WatermarkLogoSource.MANUAL) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                LogoSlot(
                                    title = "Logo Manual",
                                    path = logoManual,
                                    refreshKey = logoRefreshKey,
                                    onPick = { pickManualLogo.launch("image/*") },
                                    onClear = {
                                        PrefsManager.setLogoManualPath(context, null)
                                        logoManual = null
                                    },
                                    modifier = Modifier.width(120.dp)
                                )
                                Text(
                                    "Pilih 1 file gambar logo (PNG transparan disarankan) khusus untuk foto lapangan.",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Text("Posisi Logo pada Foto:", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            WatermarkPosition.entries.forEach { pos ->
                                FilterChip(
                                    selected = wmLogoPos == pos,
                                    onClick = {
                                        wmLogoPos = pos
                                        PrefsManager.setWatermarkLogoPosition(context, pos)
                                    },
                                    label = { Text(pos.label, style = MaterialTheme.typography.labelMedium) },
                                    shape = AppleShapes.Pill,
                                    colors = appleFilterChipColors()
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Margin Logo", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurface)
                            Text("${wmLogoMargin.toInt()}%", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        }
                        Slider(
                            value = wmLogoMargin,
                            onValueChange = { wmLogoMargin = it },
                            onValueChangeFinished = { PrefsManager.setWatermarkLogoMarginPct(context, wmLogoMargin) },
                            valueRange = 1f..10f,
                            steps = 8
                        )
                    }
                }
            }

            // 3. Backup & Restore ZIP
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
                        "Backup & Restore Offline (ZIP)",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        "Cadangkan seluruh database proyek dan foto dokumentasi ke satu file ZIP untuk arsip laptop atau pindah perangkat.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
                            shape = AppleShapes.Pill,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Backup ZIP")
                        }

                        OutlinedButton(
                            onClick = { restorePicker.launch(arrayOf("application/zip", "application/octet-stream")) },
                            enabled = !isBusy,
                            shape = AppleShapes.Pill,
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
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
    refreshKey: Int,
    onPick: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.Center
        )
        Box(
            modifier = Modifier
                .size(74.dp)
                .clip(AppleShapes.Small)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center
        ) {
            if (!path.isNullOrBlank() && File(path).exists()) {
                key(refreshKey, path) {
                    AsyncImage(
                        model = File(path),
                        contentDescription = title,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize().padding(6.dp)
                    )
                }
            } else {
                Icon(Icons.Default.Image, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = onPick,
                shape = AppleShapes.Pill,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                modifier = Modifier.height(30.dp)
            ) {
                Text("Pilih", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }
            if (!path.isNullOrBlank()) {
                IconButton(onClick = onClear, modifier = Modifier.size(28.dp)) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = "Hapus",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

/**
 * Security & Memory Safety: Decode & re-encode logo sebagai PNG bersih maks 600px
 * di direktori privat aplikasi agar aman dari file rusak/OOM.
 */
private fun saveSanitizedLogo(context: Context, uri: Uri, filename: String): String? {
    return try {
        val rawBytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sample = 1
        while (bounds.outWidth / sample > 1200 || bounds.outHeight / sample > 1200) {
            sample *= 2
        }
        val bmp = BitmapFactory.decodeByteArray(
            rawBytes, 0, rawBytes.size,
            BitmapFactory.Options().apply { inSampleSize = sample }
        ) ?: return null

        val maxSide = 600
        val ratio = minOf(maxSide.toFloat() / bmp.width, maxSide.toFloat() / bmp.height, 1f)
        val scaled = if (ratio < 1f) {
            Bitmap.createScaledBitmap(bmp, (bmp.width * ratio).toInt().coerceAtLeast(1), (bmp.height * ratio).toInt().coerceAtLeast(1), true)
        } else {
            bmp
        }

        val outFile = File(context.filesDir, filename)
        FileOutputStream(outFile).use { fos ->
            scaled.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        if (scaled !== bmp) scaled.recycle()
        bmp.recycle()
        outFile.absolutePath
    } catch (_: Exception) {
        null
    }
}
