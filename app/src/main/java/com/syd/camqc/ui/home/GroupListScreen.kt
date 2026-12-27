package com.syd.camqc.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.syd.camqc.data.local.InspectionGroupEntity
import com.syd.camqc.data.local.ProjectEntity
import com.syd.camqc.data.local.QcDao
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupListScreen(
    dao: QcDao,
    projectId: Long,
    isDarkMode: Boolean,
    onBack: () -> Unit,
    onOpenGallery: (Long) -> Unit,
    onOpenCamera: (Long) -> Unit
) {
    val scope = rememberCoroutineScope()
    var project by remember { mutableStateOf<ProjectEntity?>(null) }
    LaunchedEffect(projectId) {
        project = dao.getProjectById(projectId)
    }

    val allGroups by dao.getGroupsByProject(projectId).collectAsState(initial = emptyList())
    val divisions = listOf("Semua", "Struktur", "Arsitektur", "MEP", "K3")
    var selectedDiv by remember { mutableStateOf("Semua") }
    var showAddDialog by remember { mutableStateOf(false) }

    val filteredGroups = if (selectedDiv == "Semua") {
        allGroups
    } else {
        allGroups.filter { it.division == selectedDiv }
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
                        Text(project?.name ?: "Folder Inspeksi", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(
                            project?.location ?: "",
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
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showAddDialog = true },
                icon = { Icon(Icons.Default.CreateNewFolder, contentDescription = null) },
                text = { Text("Item Pekerjaan") },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(bgGradient)
                .padding(padding)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                divisions.forEach { div ->
                    FilterChip(
                        selected = selectedDiv == div,
                        onClick = { selectedDiv = div },
                        label = { Text(div) }
                    )
                }
            }

            if (filteredGroups.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "Belum ada item pekerjaan.\nKlik '+ Item Pekerjaan' untuk mulai.",
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filteredGroups, key = { it.id }) { group ->
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenGallery(group.id) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    AssistChip(
                                        onClick = {},
                                        label = { Text(group.division, fontSize = 11.sp) },
                                        modifier = Modifier.height(26.dp)
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = group.itemName,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 16.sp
                                    )
                                }
                                FilledTonalIconButton(onClick = { onOpenCamera(group.id) }) {
                                    Icon(Icons.Default.CameraAlt, contentDescription = "Ambil Foto")
                                }
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(72.dp)) }
                }
            }
        }
    }

    if (showAddDialog) {
        var itemName by remember { mutableStateOf("") }
        var chosenDiv by remember { mutableStateOf("Struktur") }
        val divOptions = listOf("Struktur", "Arsitektur", "MEP", "K3")

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Tambah Item Pekerjaan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Pilih Divisi:", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        divOptions.forEach { d ->
                            FilterChip(
                                selected = chosenDiv == d,
                                onClick = { chosenDiv = d },
                                label = { Text(d, fontSize = 12.sp) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = itemName,
                        onValueChange = { itemName = it },
                        label = { Text("Nama Item Pekerjaan") },
                        placeholder = { Text("Misal: Pembesian Kolom K1 Lt.1") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (itemName.isNotBlank()) {
                            scope.launch {
                                dao.insertGroup(
                                    InspectionGroupEntity(
                                        projectId = projectId,
                                        division = chosenDiv,
                                        itemName = itemName.trim()
                                    )
                                )
                            }
                            showAddDialog = false
                        }
                    }
                ) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Batal") }
            }
        )
    }
}
