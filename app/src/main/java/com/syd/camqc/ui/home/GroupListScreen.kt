package com.syd.camqc.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.syd.camqc.data.local.InspectionGroupEntity
import com.syd.camqc.data.local.ProjectEntity
import com.syd.camqc.data.local.QcDao
import com.syd.camqc.ui.theme.*
import kotlinx.coroutines.launch

val WORK_TYPES = listOf("Struktur", "Arsitektur", "MEP", "K3", "Defect List")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GroupListScreen(
    dao: QcDao,
    projectId: Long,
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
    val filterOptions = listOf("Semua") + WORK_TYPES
    var selectedType by remember { mutableStateOf("Semua") }
    var showAddDialog by remember { mutableStateOf(false) }
    var groupToDelete by remember { mutableStateOf<InspectionGroupEntity?>(null) }
    var groupToEdit by remember { mutableStateOf<InspectionGroupEntity?>(null) }

    val filteredGroups = if (selectedType == "Semua") {
        allGroups
    } else {
        allGroups.filter { it.division == selectedType }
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
                                text = project?.name ?: "Daftar Pekerjaan",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            if (!project?.location.isNullOrBlank()) {
                                Text(
                                    text = project?.location.orEmpty(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1
                                )
                            }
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
        },
        floatingActionButton = {
            Button(
                onClick = { showAddDialog = true },
                shape = AppleShapes.Pill,
                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Item Pekerjaan", style = MaterialTheme.typography.labelLarge)
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // Jenis Pekerjaan Filter Strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                filterOptions.forEach { workType ->
                    FilterChip(
                        selected = selectedType == workType,
                        onClick = { selectedType = workType },
                        label = { Text(workType, style = MaterialTheme.typography.labelLarge) },
                        shape = AppleShapes.Pill,
                        colors = appleFilterChipColors()
                    )
                }
            }

            if (filteredGroups.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 36.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Belum ada item pekerjaan.\nTekan 'Item Pekerjaan' untuk mulai mendokumentasikan.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filteredGroups, key = { it.id }) { group ->
                        val count by dao.getPhotoCountByGroup(group.id).collectAsState(initial = 0)
                        Surface(
                            shape = AppleShapes.Card,
                            color = MaterialTheme.colorScheme.surface,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            border = AppleHairlineBorder(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpenGallery(group.id) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Surface(
                                            shape = AppleShapes.Pill,
                                            color = MaterialTheme.colorScheme.primaryContainer
                                        ) {
                                            Text(
                                                text = group.division,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                                            )
                                        }
                                        Text(
                                            text = "$count foto",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = group.itemName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                IconButton(onClick = { groupToEdit = group }) {
                                    Icon(
                                        Icons.Default.Edit,
                                        contentDescription = "Edit Item",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(onClick = { groupToDelete = group }) {
                                    Icon(
                                        Icons.Default.DeleteOutline,
                                        contentDescription = "Hapus",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                FilledTonalIconButton(
                                    onClick = { onOpenCamera(group.id) },
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    )
                                ) {
                                    Icon(Icons.Default.CameraAlt, contentDescription = "Ambil Foto")
                                }
                            }
                        }
                    }
                    item { Spacer(modifier = Modifier.height(80.dp)) }
                }
            }
        }
    }

    if (showAddDialog) {
        var itemName by remember { mutableStateOf("") }
        var chosenType by remember {
            mutableStateOf(if (selectedType != "Semua") selectedType else WORK_TYPES.first())
        }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            shape = AppleShapes.Card,
            title = { Text("Tambah Item Pekerjaan", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Jenis Pekerjaan:",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WORK_TYPES.forEach { wt ->
                            FilterChip(
                                selected = chosenType == wt,
                                onClick = { chosenType = wt },
                                label = { Text(wt, style = MaterialTheme.typography.labelMedium) },
                                shape = AppleShapes.Pill,
                                colors = appleFilterChipColors()
                            )
                        }
                    }
                    OutlinedTextField(
                        value = itemName,
                        onValueChange = { itemName = it },
                        label = { Text("Nama Kegiatan / Item") },
                        placeholder = { Text("Misal: Ceklis Pondasi Pagar") },
                        singleLine = true,
                        colors = appleOutlinedFieldColors(),
                        shape = AppleShapes.Medium,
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
                                        division = chosenType,
                                        itemName = itemName.trim()
                                    )
                                )
                            }
                            showAddDialog = false
                        }
                    },
                    shape = AppleShapes.Pill
                ) { Text("Simpan") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) {
                    Text("Batal", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }

    groupToDelete?.let { grp ->
        AlertDialog(
            onDismissRequest = { groupToDelete = null },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            shape = AppleShapes.Card,
            title = { Text("Hapus Item Pekerjaan?", style = MaterialTheme.typography.titleLarge) },
            text = {
                Text(
                    "Semua catatan foto pada '${grp.itemName}' akan dihapus.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        scope.launch { dao.deleteGroup(grp) }
                        groupToDelete = null
                    },
                    shape = AppleShapes.Pill,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(onClick = { groupToDelete = null }) {
                    Text("Batal", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }

    groupToEdit?.let { grp ->
        var editItemName by remember(grp.id) { mutableStateOf(grp.itemName) }
        var editWorkType by remember(grp.id) { mutableStateOf(grp.division) }
        AlertDialog(
            onDismissRequest = { groupToEdit = null },
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            textContentColor = MaterialTheme.colorScheme.onSurface,
            shape = AppleShapes.Card,
            title = { Text("Edit Item Pekerjaan", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        "Jenis Pekerjaan:",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        WORK_TYPES.forEach { wt ->
                            FilterChip(
                                selected = editWorkType == wt,
                                onClick = { editWorkType = wt },
                                label = { Text(wt, style = MaterialTheme.typography.labelMedium) },
                                shape = AppleShapes.Pill,
                                colors = appleFilterChipColors()
                            )
                        }
                    }
                    OutlinedTextField(
                        value = editItemName,
                        onValueChange = { editItemName = it },
                        label = { Text("Nama Kegiatan / Item") },
                        singleLine = true,
                        colors = appleOutlinedFieldColors(),
                        shape = AppleShapes.Medium,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (editItemName.isNotBlank()) {
                            scope.launch {
                                dao.updateGroup(grp.copy(division = editWorkType, itemName = editItemName.trim()))
                            }
                            groupToEdit = null
                        }
                    },
                    shape = AppleShapes.Pill
                ) { Text("Simpan", fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { groupToEdit = null }) {
                    Text("Batal", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }
}
