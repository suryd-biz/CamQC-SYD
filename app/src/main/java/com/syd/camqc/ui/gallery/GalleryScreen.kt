package com.syd.camqc.ui.gallery

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import coil.compose.AsyncImage
import com.syd.camqc.data.local.InspectionGroupEntity
import com.syd.camqc.data.local.PhotoRecordEntity
import com.syd.camqc.data.local.QcDao
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GalleryScreen(
    dao: QcDao,
    groupId: Long,
    isDarkMode: Boolean,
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
    var selectedPhoto by remember { mutableStateOf<PhotoRecordEntity?>(null) }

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
                        Text(group?.itemName ?: "Galeri Inspeksi", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        Text(
                            "${group?.division ?: ""} • ${photos.size} foto",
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
                actions = {
                    FilledTonalButton(
                        onClick = {
                            if (photos.isEmpty()) {
                                Toast.makeText(context, "Belum ada foto untuk di-export", Toast.LENGTH_SHORT).show()
                            } else {
                                onOpenExport(groupId)
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.padding(end = 8.dp)
                    ) {
                        Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Export", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { onOpenCamera(groupId) },
                icon = { Icon(Icons.Default.CameraAlt, contentDescription = null) },
                text = { Text("Ambil Foto") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(bgGradient)
                .padding(padding)
        ) {
            if (photos.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "Belum ada foto di item ini.\nKlik 'Ambil Foto' untuk memotret dengan Watermark QC.",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(2),
                    contentPadding = PaddingValues(12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(photos, key = { it.id }) { photo ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedPhoto = photo }
                        ) {
                            Column {
                                AsyncImage(
                                    model = File(photo.filePath),
                                    contentDescription = photo.asLocation,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(4f / 3f)
                                        .clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp))
                                )
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "${photo.asLocation} • ${photo.status}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        maxLines = 1
                                    )
                                    if (photo.note.isNotBlank()) {
                                        Text(
                                            text = photo.note,
                                            fontSize = 11.sp,
                                            maxLines = 2,
                                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f)
                                        )
                                    }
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

        AlertDialog(
            onDismissRequest = { selectedPhoto = null },
            title = { Text("Detail Foto QC") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AsyncImage(
                        model = File(photo.filePath),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 220.dp)
                            .clip(RoundedCornerShape(10.dp))
                    )
                    OutlinedTextField(
                        value = asText,
                        onValueChange = { asText = it },
                        label = { Text("As / Lokasi") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        label = { Text("Catatan Inspeksi (Caption PDF/Excel)") },
                        placeholder = { Text("Misal: 12D16 sesuai DED, lolos") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        dao.updatePhoto(photo.copy(asLocation = asText.trim(), note = noteText.trim()))
                    }
                    selectedPhoto = null
                }) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            File(photo.filePath).delete()
                            dao.deletePhoto(photo)
                        }
                        selectedPhoto = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) { Text("Hapus") }
            }
        )
    }
}
