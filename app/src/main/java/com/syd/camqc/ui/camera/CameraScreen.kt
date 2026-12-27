package com.syd.camqc.ui.camera

import android.Manifest
import android.content.pm.PackageManager
import android.view.OrientationEventListener
import android.view.Surface
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.syd.camqc.data.local.InspectionGroupEntity
import com.syd.camqc.data.local.ProjectEntity
import com.syd.camqc.data.local.QcDao
import com.syd.camqc.ui.theme.AppleColors
import com.syd.camqc.ui.theme.AppleShapes
import com.syd.camqc.utils.*
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

@Composable
fun CameraScreen(
    dao: QcDao,
    groupId: Long,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val appContext = context.applicationContext
    val lifecycleOwner = LocalLifecycleOwner.current
    val focusManager = LocalFocusManager.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()

    val isKeyboardVisible = WindowInsets.ime.getBottom(density) > 0

    var group by remember { mutableStateOf<InspectionGroupEntity?>(null) }
    var project by remember { mutableStateOf<ProjectEntity?>(null) }
    var cachedLocation by remember { mutableStateOf<Pair<Double, Double>?>(null) }

    val pendingQueue by PhotoCaptureQueue.pendingCount.collectAsState()
    val queueError by PhotoCaptureQueue.lastError.collectAsState()

    LaunchedEffect(queueError) {
        if (!queueError.isNullOrBlank()) {
            Toast.makeText(context, queueError, Toast.LENGTH_LONG).show()
            PhotoCaptureQueue.clearError()
        }
    }

    LaunchedEffect(groupId) {
        val g = dao.getGroupById(groupId)
        group = g
        if (g != null) {
            project = dao.getProjectById(g.projectId)
        }
        cachedLocation = LocationHelper.getLastKnownLocation(appContext)
    }

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        hasCameraPermission = perms[Manifest.permission.CAMERA] == true
        scope.launch {
            cachedLocation = LocationHelper.getLastKnownLocation(appContext)
        }
    }

    LaunchedEffect(Unit) {
        permissionLauncher.launch(
            arrayOf(
                Manifest.permission.CAMERA,
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    var asLocation by remember { mutableStateOf("") }
    var selectedStatus by remember { mutableStateOf("Progress") }
    val statusList = listOf("Progress", "Before", "After", "Approved")
    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_AUTO) }
    var isShutterBusy by remember { mutableStateOf(false) }
    var sessionShotCount by remember { mutableIntStateOf(0) }

    val resolutionSelector = remember {
        ResolutionSelector.Builder()
            .setAspectRatioStrategy(AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .build()
    }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setResolutionSelector(resolutionSelector)
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }

    LaunchedEffect(flashMode) {
        imageCapture.flashMode = flashMode
    }

    var isPhysicalLandscape by remember { mutableStateOf(false) }
    DisposableEffect(context, imageCapture) {
        val orientationListener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation == ORIENTATION_UNKNOWN) return
                val targetRot = when (orientation) {
                    in 45..134 -> Surface.ROTATION_270
                    in 135..224 -> Surface.ROTATION_180
                    in 225..314 -> Surface.ROTATION_90
                    else -> Surface.ROTATION_0
                }
                imageCapture.targetRotation = targetRot
                isPhysicalLandscape = (targetRot == Surface.ROTATION_90 || targetRot == Surface.ROTATION_270)
            }
        }
        orientationListener.enable()
        onDispose { orientationListener.disable() }
    }

    if (!hasCameraPermission) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(AppleColors.PureBlack),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                Text(
                    "Izin kamera diperlukan untuk mengambil dokumentasi QC.",
                    color = AppleColors.BodyOnDark,
                    style = MaterialTheme.typography.bodyLarge
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = {
                        permissionLauncher.launch(
                            arrayOf(Manifest.permission.CAMERA, Manifest.permission.ACCESS_FINE_LOCATION)
                        )
                    },
                    shape = AppleShapes.Pill,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AppleColors.SkyLinkBlue,
                        contentColor = AppleColors.BodyOnDark
                    )
                ) {
                    Text("Berikan Izin")
                }
            }
        }
        return
    }

    // Box berlapis: Kamera di layer belakang, Panel Lokasi + Tombol Foto di depan dengan imePadding()
    // sehingga saat keyboard muncul, kotak ketik Lokasi otomatis naik tepat di atas keyboard dan selalu terlihat!
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AppleColors.PureBlack)
    ) {
        // Layer 1: Top Bar + Viewfinder 4:3
        Column(modifier = Modifier.fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali", tint = AppleColors.BodyOnDark)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = group?.itemName ?: "Kamera QC",
                        color = AppleColors.BodyOnDark,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1
                    )
                    val queueBadge = if (pendingQueue > 0) " • Menyimpan $pendingQueue..." else ""
                    Text(
                        text = "${if (isPhysicalLandscape) "Landscape" else "Portrait"} • $sessionShotCount foto$queueBadge",
                        color = AppleColors.SkyLinkBlue,
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1
                    )
                }
                IconButton(onClick = {
                    flashMode = when (flashMode) {
                        ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
                        ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_OFF
                        else -> ImageCapture.FLASH_MODE_AUTO
                    }
                }) {
                    val icon = when (flashMode) {
                        ImageCapture.FLASH_MODE_ON -> Icons.Default.FlashOn
                        ImageCapture.FLASH_MODE_OFF -> Icons.Default.FlashOff
                        else -> Icons.Default.FlashAuto
                    }
                    Icon(icon, contentDescription = "Flash", tint = AppleColors.BodyOnDark)
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(3f / 4f)
                    .background(AppleColors.DarkTile1)
            ) {
                AndroidView(
                    factory = { ctx ->
                        val previewView = PreviewView(ctx).apply {
                            scaleType = PreviewView.ScaleType.FIT_CENTER
                        }
                        val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                        cameraProviderFuture.addListener({
                            val cameraProvider = cameraProviderFuture.get()
                            val preview = Preview.Builder()
                                .setResolutionSelector(resolutionSelector)
                                .build()
                                .also { it.surfaceProvider = previewView.surfaceProvider }
                            try {
                                cameraProvider.unbindAll()
                                cameraProvider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    imageCapture
                                )
                            } catch (e: Exception) {
                                Toast.makeText(ctx, "Kamera error: ${e.message}", Toast.LENGTH_SHORT).show()
                            }
                        }, ContextCompat.getMainExecutor(ctx))
                        previewView
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }

        // Layer 2: Panel Kontrol Bawah yang otomatis naik mengikuti tinggi keyboard (imePadding)
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .background(AppleColors.DarkTile1)
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = asLocation,
                    onValueChange = { asLocation = it },
                    label = { Text("Lokasi (Opsional)", fontSize = 12.sp) },
                    placeholder = { Text("Misal: Gedung A Lt. 1", fontSize = 13.sp) },
                    singleLine = true,
                    shape = AppleShapes.Medium,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = AppleColors.BodyOnDark,
                        unfocusedTextColor = AppleColors.BodyOnDark,
                        focusedBorderColor = AppleColors.SkyLinkBlue,
                        unfocusedBorderColor = AppleColors.HairlineDark,
                        focusedLabelColor = AppleColors.SkyLinkBlue,
                        unfocusedLabelColor = AppleColors.BodyMutedDark,
                        focusedPlaceholderColor = AppleColors.BodyMutedDark,
                        unfocusedPlaceholderColor = AppleColors.BodyMutedDark,
                        cursorColor = AppleColors.SkyLinkBlue
                    ),
                    modifier = Modifier.weight(1f)
                )
                if (isKeyboardVisible) {
                    Button(
                        onClick = { focusManager.clearFocus() },
                        shape = AppleShapes.Pill,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AppleColors.SkyLinkBlue,
                            contentColor = AppleColors.BodyOnDark
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Text("Selesai", fontWeight = FontWeight.SemiBold)
                    }
                } else {
                    Button(
                        onClick = {
                            asLocation = incrementLabelNumber(asLocation.ifBlank { "Lokasi 0" })
                        },
                        shape = AppleShapes.Pill,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AppleColors.DarkTile3,
                            contentColor = AppleColors.BodyOnDark
                        ),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Text("+1", fontWeight = FontWeight.SemiBold)
                    }
                }
            }

            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                statusList.forEach { st ->
                    FilterChip(
                        selected = selectedStatus == st,
                        onClick = { selectedStatus = st },
                        label = { Text(st, fontSize = 12.sp) },
                        shape = AppleShapes.Pill,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = AppleColors.DarkTile2,
                            labelColor = AppleColors.BodyMutedDark,
                            selectedContainerColor = AppleColors.SkyLinkBlue,
                            selectedLabelColor = AppleColors.BodyOnDark
                        )
                    )
                }
            }

            // Sembunyikan tombol Shutter saat keyboard terbuka agar layar ketik luas & tidak terpotong
            if (!isKeyboardVisible) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Button(
                        onClick = {
                            val g = group ?: return@Button
                            val p = project ?: return@Button
                            if (isShutterBusy) return@Button
                            isShutterBusy = true

                            val pendingDir = File(appContext.filesDir, "pending_queue")
                            if (!pendingDir.exists()) pendingDir.mkdirs()
                            val rawFile = File(pendingDir, "RAW_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}.jpg")
                            val outputOptions = ImageCapture.OutputFileOptions.Builder(rawFile).build()

                            val snapAs = asLocation.trim()
                            val snapStatus = selectedStatus
                            val snapTime = System.currentTimeMillis()
                            val snapLoc = cachedLocation

                            imageCapture.takePicture(
                                outputOptions,
                                ContextCompat.getMainExecutor(context),
                                object : ImageCapture.OnImageSavedCallback {
                                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                        isShutterBusy = false
                                        sessionShotCount++

                                        PhotoCaptureQueue.enqueue(
                                            PendingCaptureJob(
                                                appContext = appContext,
                                                rawPhotoFile = rawFile,
                                                projectId = p.id,
                                                groupId = g.id,
                                                watermarkData = WatermarkData(
                                                    projectName = p.name,
                                                    workType = g.division,
                                                    itemName = g.itemName,
                                                    asLocation = snapAs,
                                                    status = snapStatus,
                                                    latitude = snapLoc?.first,
                                                    longitude = snapLoc?.second,
                                                    timestamp = snapTime
                                                )
                                            )
                                        )

                                        scope.launch {
                                            val fresh = LocationHelper.getLastKnownLocation(appContext)
                                            if (fresh != null) cachedLocation = fresh
                                        }
                                    }

                                    override fun onError(exception: ImageCaptureException) {
                                        isShutterBusy = false
                                        rawFile.delete()
                                        Toast.makeText(context, "Gagal memotret: ${exception.message}", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                        },
                        enabled = !isShutterBusy,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AppleColors.BodyOnDark,
                            contentColor = AppleColors.PureBlack
                        ),
                        modifier = Modifier.size(68.dp),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        if (isShutterBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.5.dp, color = AppleColors.PureBlack)
                        } else {
                            Icon(
                                imageVector = Icons.Default.CameraAlt,
                                contentDescription = "Potret",
                                tint = AppleColors.PureBlack,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun incrementLabelNumber(label: String): String {
    val regex = Regex("(\\d+)$")
    val match = regex.find(label)
    return if (match != null) {
        val num = match.value.toIntOrNull() ?: 0
        label.substring(0, match.range.first) + (num + 1)
    } else {
        "$label 1".trim()
    }
}
