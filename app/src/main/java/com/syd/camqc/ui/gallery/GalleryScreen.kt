package com.syd.camqc.ui.gallery

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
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
import coil.compose.AsyncImage
import com.syd.camqc.data.local.InspectionGroupEntity
import com.syd.camqc.data.local.PhotoRecordEntity
import com.syd.camqc.data.local.QcDao
import com.syd.camqc.ui.theme.*
import com.syd.camqc.utils.PhotoCaptureQueue
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryScreen(
    dao: QcDao,
    groupId: Long,
    onBack: () -> Unit,
    onOpenCamera: (Long) -> Unit,
    onOpenExport: (Long) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var group by remember { mutableStateOf<InspectionGroupEntity?>(null) }
    LaunchedEffect(groupId) {
        group = dao.getGroupById(groupId)
    }

    val photos by dao.getPhotosByGroup(groupId).collectAsState(initial = emptyList())
    val pendingQueue by PhotoCaptureQueue.pendingCount.collectAsState()
    var selectedPhoto by remember { mutableStateOf<PhotoRecordEntity?>(null) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            Column {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = group?.itemName ?: "Galeri Dokumentasi",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            Text(
                                text = "${group?.division ?: ""} • ${photos.size} foto",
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
                    actions = {
                        Button(
                            onClick = {
                                when {
                                    pendingQueue > 0 -> Toast.makeText(
                                        context,
                                        "Tunggu $pendingQueue foto selesai diproses agar tidak ada yang terlewat.",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    photos.isEmpty() -> Toast.makeText(
                                        context,
                                        "Belum ada foto untuk di-export",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    else -> onOpenExport(groupId)
                                }
                            },
                            shape = AppleShapes.Pill,
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                            modifier = Modifier.padding(end = 10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            )
                        ) {
                            Text("Export", style = MaterialTheme.typography.labelLarge)
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
                HorizontalDivider(thickness = 1.dp, color = MaterialTheme.colorScheme.outline)
            }
        },
        floatingActionButton = {
            Button(
                onClick = { onOpenCamera(groupId) },
                shape = AppleShapes.Pill,
                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Ambil Foto", style = MaterialTheme.typography.labelLarge)
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (pendingQueue > 0) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            "Menyelesaikan watermark $pendingQueue foto...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            if (photos.isEmpty() && pendingQueue == 0) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Belum ada foto di kegiatan ini.\nTekan 'Ambil Foto' untuk memotret dengan Watermark QC.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(photos, key = { it.id }) { photo ->
                        Surface(
                            shape = AppleShapes.Card,
                            color = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            border = AppleHairlineBorder(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedPhoto = photo }
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                AsyncImage(
                                    model = File(photo.filePath),
                                    contentDescription = photo.asLocation,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(4f / 3f)
                                        .clip(AppleShapes.Small)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = if (photo.asLocation.isNotBlank()) "${photo.asLocation} • ${photo.status}" else photo.status,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1
                                )
                                if (photo.note.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = photo.note,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    selectedPhoto?.let { photo ->
        var noteText by remember(photo.id) { mutableStateOf(photo.note) }
        var asText by remember(photo.id) { mutableStateOf(photo.asLocation) }
        var statusText by remember(photo.id) { mutableStateOf(photo.status) }
        val statuses = listOf("Progress", "Before", "After", "Approved")

        AlertDialog(
            onDismissRequest = { selectedPhoto = null },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            shape = AppleShapes.Card,
            title = { Text("Detail Foto", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AsyncImage(
                        model = File(photo.filePath),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 200.dp)
                            .clip(AppleShapes.Small)
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        statuses.forEach { st ->
                            FilterChip(
                                selected = statusText == st,
                                onClick = { statusText = st },
                                label = { Text(st, style = MaterialTheme.typography.labelMedium) },
                                shape = AppleShapes.Pill,
                                colors = appleFilterChipColors()
                            )
                        }
                    }
                    OutlinedTextField(
                        value = asText,
                        onValueChange = { asText = it },
                        label = { Text("Lokasi / As (Opsional)") },
                        singleLine = true,
                        colors = appleOutlinedFieldColors(),
                        shape = AppleShapes.Medium,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        label = { Text("Caption / Catatan (Opsional)") },
                        placeholder = { Text("Kosongkan jika tidak perlu caption") },
                        colors = appleOutlinedFieldColors(),
                        shape = AppleShapes.Medium,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch {
                            dao.updatePhoto(
                                photo.copy(
                                    asLocation = asText.trim(),
                                    status = statusText,
                                    note = noteText.trim()
                                )
                            )
                        }
                        selectedPhoto = null
                    },
                    shape = AppleShapes.Pill
                ) { Text("Simpan", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            File(photo.filePath).delete()
                            dao.deletePhoto(photo)
                        }
                        selectedPhoto = null
                    }
                ) { Text("Hapus", color = MaterialTheme.colorScheme.error) }
            }
        )
    }
}
