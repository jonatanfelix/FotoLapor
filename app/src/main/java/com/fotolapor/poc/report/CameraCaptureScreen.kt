package com.fotolapor.poc.report

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.location.LocationManager
import android.view.Surface
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.AspectRatio
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.foundation.horizontalScroll
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import com.fotolapor.poc.report.data.PhotoRepository
import com.fotolapor.poc.report.data.ReportDraft
import java.io.File
import com.fotolapor.poc.report.data.PhotoLocation
import com.fotolapor.poc.report.data.PhotoLocationSource
import com.fotolapor.poc.report.data.ReportPhotoWatermarkSettings
import com.fotolapor.poc.watermark.PhotoWatermarkMetadata
import com.fotolapor.poc.docx.TemplatePhotoCategory
import com.fotolapor.poc.watermark.PhotoWatermarkCorner
import com.fotolapor.poc.watermark.PhotoWatermarkStyle
import com.fotolapor.poc.watermark.ReportWatermarkSnapshot
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executor
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.delay

// Camera controls intentionally retain a dark, opaque contrast pair over any scene.
private val CameraInk = Color(0xFF10211F)
private val CameraTile = Color(0xFF263E39)
private val CameraMint = Color(0xFFB8F3D1)

private val cameraMainExecutor: Executor = Executor { command ->
    Handler(Looper.getMainLooper()).post(command)
}

@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
internal fun CameraCaptureScreen(
    report: ReportDraft,
    projectName: String?,
    photoRepository: PhotoRepository,
    lifecycleOwner: LifecycleOwner,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenPhoto: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val locationManager = remember(context) { context.getSystemService(LocationManager::class.java) }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    var cameraPermissionGranted by remember {
        mutableStateOf(context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    var permissionDenied by rememberSaveable { mutableStateOf(false) }
    var permissionRequestStarted by rememberSaveable { mutableStateOf(false) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var previewStreaming by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var captureInProgress by remember { mutableStateOf(false) }
    var flashEnabled by remember { mutableStateOf(false) }
    var photoCount by remember { mutableStateOf(0) }
    var statusMessage by remember { mutableStateOf<String?>(null) }
    var controlsHeightPx by remember { mutableStateOf(0) }
    var headerHeightPx by remember { mutableStateOf(0) }
    var latestPhotoPreview by remember { mutableStateOf<ImageBitmap?>(null) }
    var watermarkSettings by remember { mutableStateOf<ReportPhotoWatermarkSettings?>(null) }
    var currentLocation by remember { mutableStateOf<PhotoLocation?>(null) }
    var previewTimestamp by remember { mutableStateOf(System.currentTimeMillis()) }
    var latestPhotoId by remember(report.id) { mutableStateOf<String?>(null) }
    var photoCategories by remember(report.id) { mutableStateOf<List<TemplatePhotoCategory>>(emptyList()) }
    var activeCategoryId by remember(report.id) { mutableStateOf<String?>(null) }
    var showWatermarkSheet by remember(report.id) { mutableStateOf(false) }
    var wmDate by remember(report.id) { mutableStateOf(true) }
    var wmTime by remember(report.id) { mutableStateOf(false) }
    var wmGps by remember(report.id) { mutableStateOf(false) }
    var wmAllowDeviceGps by remember(report.id) { mutableStateOf(false) }
    var wmCorner by remember(report.id) { mutableStateOf(PhotoWatermarkCorner.BOTTOM_LEFT) }
    var wmSaving by remember(report.id) { mutableStateOf(false) }
    var wmError by remember(report.id) { mutableStateOf<String?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        cameraPermissionGranted = granted
        permissionDenied = !granted
        if (granted) cameraError = null
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { permissions ->
        if (permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            wmAllowDeviceGps = true
            wmGps = true
            wmError = null
        } else {
            wmAllowDeviceGps = false
            wmGps = false
            wmError = "Izin lokasi akurat tidak diberikan. Foto tetap dapat diambil tanpa GPS."
        }
    }
    fun changeSheetDeviceGps(enabled: Boolean) {
        wmError = null
        if (!enabled) {
            wmAllowDeviceGps = false
            wmGps = false
        } else if (
            context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            wmAllowDeviceGps = true
            wmGps = true
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        }
    }
    LaunchedEffect(report.id) {
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        photoCount = withContext(Dispatchers.IO) { photoRepository.countForReport(report.id) }
        watermarkSettings = withContext(Dispatchers.IO) {
            photoRepository.loadPhotoWatermarkSettings(report.id)
        }
        photoCategories = withContext(Dispatchers.IO) {
            runCatching { photoRepository.photoCategoryOptionsForReport(report.id) }.getOrDefault(emptyList())
        }
        runCatching { photoRepository.sealPendingEvidence() }
        if (!cameraPermissionGranted && !permissionRequestStarted) {
            permissionRequestStarted = true
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(report.id) {
        while (true) {
            previewTimestamp = System.currentTimeMillis()
            delay(1_000)
        }
    }

    LaunchedEffect(report.id, cameraPermissionGranted, watermarkSettings?.allowDeviceGps, report.watermarkGps) {
        val settings = watermarkSettings
        currentLocation = if (
            cameraPermissionGranted && report.watermarkGps && settings?.allowDeviceGps == true
        ) {
            locationManager?.let {
                withContext(Dispatchers.IO) { photoRepository.latestAllowedDeviceLocation(report.id, it) }
            }
        } else {
            null
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME &&
                context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
            ) {
                cameraPermissionGranted = true
                permissionDenied = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val watermarkLines = remember(report, watermarkSettings, currentLocation, previewTimestamp) {
        val config = watermarkSettings?.config ?: return@remember emptyList()
        val gps = currentLocation
            ?.takeIf {
                report.watermarkGps && watermarkSettings?.allowDeviceGps == true &&
                    it.source == PhotoLocationSource.DEVICE
            }
            ?.let { String.format(Locale.ROOT, "%.5f, %.5f", it.latitude, it.longitude) }
        ReportWatermarkSnapshot.create(config.rendererConfig(report.watermarkGps)).linesFor(
            PhotoWatermarkMetadata(
                date = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date(previewTimestamp)),
                time = SimpleDateFormat("HH:mm", Locale.ROOT).format(Date(previewTimestamp)),
                location = report.locationText,
                gps = gps,
                staff = report.staffName,
                job = report.title,
                note = config.customNote,
            ),
        )
    }

    Box(
        modifier = modifier.fillMaxSize().background(Color.Black).testTag("camera-screen"),
    ) {
        if (cameraPermissionGranted) {
            CameraPreview(
                modifier = Modifier.fillMaxSize(),
                lifecycleOwner = lifecycleOwner,
                isStreaming = previewStreaming,
                onCameraBound = { boundCamera, capture, view ->
                    camera = boundCamera
                    imageCapture = capture
                    previewView = view
                },
                onStreamingChanged = { previewStreaming = it },
                onError = { cameraError = it },
            )

            CameraTopBar(
                projectName = projectName,
                reportTitle = report.title,
                onBack = onBack,
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth()
                    .onSizeChanged { headerHeightPx = it.height },
            ) {
                val compact = LocalDensity.current.fontScale > 1.25f
                TextButton(
                    onClick = {
                        val settings = watermarkSettings
                        if (settings != null) {
                            wmDate = settings.config.includeDate
                            wmTime = settings.config.includeTime
                            wmGps = settings.watermarkGps
                            wmAllowDeviceGps = settings.allowDeviceGps
                            wmCorner = settings.config.style.corner
                        }
                        wmError = null
                        showWatermarkSheet = true
                    },
                    enabled = watermarkSettings != null,
                    contentPadding = PaddingValues(horizontal = if (compact) 0.dp else 10.dp),
                    colors = ButtonDefaults.textButtonColors(
                        containerColor = CameraTile,
                        contentColor = Color.White,
                        disabledContainerColor = CameraTile,
                        disabledContentColor = Color.White.copy(alpha = 0.72f),
                    ),
                    modifier = Modifier.heightIn(min = 48.dp).widthIn(min = 48.dp)
                        .testTag("camera-watermark-open"),
                ) {
                    Icon(Icons.Filled.Settings, contentDescription = if (compact) "Watermark" else null,
                        modifier = Modifier.size(20.dp))
                    if (!compact) Text(
                        "Watermark", modifier = Modifier.padding(start = 6.dp),
                        style = MaterialTheme.typography.labelMedium, maxLines = 1,
                    )
                }
            }
            val watermarkStyle = watermarkSettings?.config?.style ?: PhotoWatermarkStyle.DEFAULT
            val watermarkAlignment = when (watermarkStyle.corner) {
                PhotoWatermarkCorner.TOP_LEFT -> Alignment.TopStart
                PhotoWatermarkCorner.TOP_RIGHT -> Alignment.TopEnd
                PhotoWatermarkCorner.BOTTOM_LEFT -> Alignment.BottomStart
                PhotoWatermarkCorner.BOTTOM_RIGHT -> Alignment.BottomEnd
            }
            CameraWatermarkOverlay(
                lines = watermarkLines,
                loading = watermarkSettings == null,
                style = watermarkStyle,
                modifier = Modifier.align(watermarkAlignment).padding(
                    start = 16.dp, end = 16.dp,
                    top = if (watermarkStyle.corner.isTop)
                        with(LocalDensity.current) { headerHeightPx.toDp() } + 12.dp else 0.dp,
                    bottom = if (watermarkStyle.corner.isTop) 0.dp
                        else with(LocalDensity.current) { controlsHeightPx.toDp() } + 12.dp,
                )
                    .testTag("camera-watermark-overlay"),
            )
            if (!previewStreaming && cameraError == null) {
                CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center),
                    color = Color.White,
                )
            }
            cameraError?.let { message ->
                Text(
                    message,
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                )
            }

            Column(
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(CameraInk.copy(alpha = .88f), CameraInk)))
                    .onSizeChanged { controlsHeightPx = it.height }
                    .testTag("camera-control-bar"),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                statusMessage?.let { message ->
                    Text(
                        message,
                        color = if (message.contains("belum") || message.contains("gagal")) {
                            Color(0xFFFFB4AB)
                        } else {
                            Color.White
                        },
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                if (photoCategories.any { it.categoryId != "ALL" }) {
                    val stageColors = FilterChipDefaults.filterChipColors(
                        containerColor = CameraTile,
                        labelColor = Color.White,
                        selectedContainerColor = CameraMint,
                        selectedLabelColor = CameraInk,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .testTag("camera-category-row"),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = activeCategoryId == null,
                            onClick = { activeCategoryId = null },
                            colors = stageColors,
                            shape = CircleShape,
                            label = { Text("Umum", maxLines = 1) },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("camera-category-all"),
                        )
                        photoCategories.filter { it.categoryId != "ALL" }.forEach { category ->
                            FilterChip(
                                selected = activeCategoryId == category.categoryId,
                                onClick = { activeCategoryId = category.categoryId },
                                colors = stageColors,
                                shape = CircleShape,
                                label = { Text(category.label, maxLines = 1) },
                                modifier = Modifier.heightIn(min = 48.dp)
                                    .testTag("camera-category-${category.categoryId.lowercase()}"),
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Equal wings keep the shutter centered, independent of count and font scale.
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier.size(56.dp).clip(RoundedCornerShape(14.dp))
                                .background(CameraTile).border(1.dp, Color.White.copy(alpha = .6f), RoundedCornerShape(14.dp))
                                .clickable {
                                    val latest = latestPhotoId
                                    if (latest != null) onOpenPhoto(latest) else onBack()
                                }
                                .semantics {
                                    contentDescription = "Lihat $photoCount foto laporan"
                                    role = Role.Button
                                }
                                .testTag("camera-review-photos"),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (latestPhotoPreview != null) {
                                Image(
                                    bitmap = requireNotNull(latestPhotoPreview),
                                    contentDescription = "Foto terbaru laporan ${report.title}",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            } else {
                                Text(
                                    "Foto",
                                    color = Color.White,
                                    textAlign = TextAlign.Center,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                )
                            }
                        }
                        Text(
                            if (latestPhotoId == null) "Kembali" else "Lihat foto",
                            modifier = Modifier.padding(top = 4.dp),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    Button(
                        onClick = {
                            val capture = imageCapture ?: return@Button
                            if (captureInProgress) return@Button
                            captureInProgress = true
                            statusMessage = "Mengambil foto…"
                            val destinationReportId = report.id
                            val destinationCategoryId = activeCategoryId
                            val frozenConfigAtShutter = watermarkSettings?.config
                            val frozenLinesAtShutter = watermarkLines
                            val frozenLocationAtShutter = currentLocation
                            val captureTime = System.currentTimeMillis()
                            scope.launch captureSetup@{
                                val setupJob = requireNotNull(currentCoroutineContext()[Job])
                                val temporaryFile = try {
                                    withContext(NonCancellable + Dispatchers.IO) {
                                        val file = photoRepository.createCaptureTempFile()
                                        setupJob.invokeOnCompletion { failure ->
                                            if (failure != null) photoRepository.deleteCaptureTempFile(file)
                                        }
                                        file
                                    }
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    captureInProgress = false
                                    statusMessage = "Foto belum tersimpan. Ruang privat tidak dapat disiapkan; coba lagi."
                                    return@captureSetup
                                }
                                var cameraOwnsFile = false
                                try {
                                    currentCoroutineContext().ensureActive()
                                    capture.targetRotation = previewView?.display?.rotation ?: Surface.ROTATION_0
                                    val output = ImageCapture.OutputFileOptions.Builder(temporaryFile).build()
                                    capture.takePicture(
                                        output,
                                        cameraMainExecutor,
                                        object : ImageCapture.OnImageSavedCallback {
                                            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                                val commitJob = scope.launch captureCommit@{
                                                    try {
                                                        val commit = try {
                                                            withContext(Dispatchers.IO) {
                                                                val deviceLocation = frozenLocationAtShutter
                                                                photoRepository.commitCapturedFile(
                                                                    destinationReportId,
                                                                    temporaryFile,
                                                                    captureTime,
                                                                    deviceLocation = deviceLocation,
                                                                    categoryId = destinationCategoryId,
                                                                    frozenWatermarkConfig = frozenConfigAtShutter,
                                                                    frozenWatermarkLines = frozenLinesAtShutter,
                                                                )
                                                            }
                                                        } catch (cancelled: CancellationException) {
                                                            throw cancelled
                                                        } catch (_: Exception) {
                                                            withContext(NonCancellable + Dispatchers.IO) {
                                                                photoRepository.deleteCaptureTempFile(temporaryFile)
                                                            }
                                                            statusMessage =
                                                                "Foto belum tersimpan. Laporan tetap aman; ambil ulang foto."
                                                            return@captureCommit
                                                        }
                                                        val photo = commit.photo
                                                        latestPhotoId = photo.id
                                                        // R10: the source is committed; free the shutter now and let
                                                        // ordering/thumbnail work finish without blocking capture.
                                                        captureInProgress = false
                                                        photoCount = maxOf(photoCount, photo.sortOrder + 1)
                                                        var displayOrder: Int? = null
                                                        try {
                                                            val orderedPhotos = withContext(Dispatchers.IO) {
                                                                photoRepository.photosForReport(destinationReportId)
                                                            }
                                                            val displayIndex = orderedPhotos.indexOfFirst { it.id == photo.id }
                                                            check(displayIndex >= 0) { "Committed photo missing from ordered report." }
                                                            displayOrder = displayIndex + 1
                                                            statusMessage = if (commit.isDuplicate) {
                                                                "Foto $displayOrder tersimpan; foto identik tetap disimpan."
                                                            } else {
                                                                "Foto $displayOrder tersimpan dalam laporan ini."
                                                            }
                                                            photoCount = withContext(Dispatchers.IO) {
                                                                photoRepository.countForReport(destinationReportId)
                                                            }
                                                            val thumbnail = withContext(Dispatchers.IO) {
                                                                photoRepository.thumbnail(photo)
                                                            }
                                                            latestPhotoPreview = thumbnail?.asImageBitmap()
                                                        } catch (cancelled: CancellationException) {
                                                            throw cancelled
                                                        } catch (_: Exception) {
                                                            val savedPhotoLabel =
                                                                displayOrder?.let { "Foto $it" } ?: "Foto tersimpan"
                                                            statusMessage = if (commit.isDuplicate) {
                                                                "$savedPhotoLabel tersimpan; foto identik tetap disimpan, pratinjau tidak diperbarui."
                                                            } else {
                                                                "$savedPhotoLabel tersimpan; pratinjau tidak diperbarui."
                                                            }
                                                        }
                                                    } finally {
                                                        captureInProgress = false
                                                    }
                                                }
                                                commitJob.invokeOnCompletion { failure ->
                                                    if (failure != null) photoRepository.deleteCaptureTempFile(temporaryFile)
                                                }
                                            }

                                            override fun onError(exception: ImageCaptureException) {
                                                val cleanupJob = scope.launch captureError@{
                                                    withContext(NonCancellable + Dispatchers.IO) {
                                                        photoRepository.deleteCaptureTempFile(temporaryFile)
                                                    }
                                                    statusMessage = "Kamera gagal mengambil foto. Coba lagi."
                                                    captureInProgress = false
                                                }
                                                cleanupJob.invokeOnCompletion { failure ->
                                                    if (failure != null) photoRepository.deleteCaptureTempFile(temporaryFile)
                                                }
                                            }
                                        },
                                    )
                                    cameraOwnsFile = true
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: RuntimeException) {
                                    statusMessage = "Kamera belum siap. Tunggu pratinjau lalu coba lagi."
                                    captureInProgress = false
                                } finally {
                                    if (!cameraOwnsFile) {
                                        withContext(NonCancellable + Dispatchers.IO) {
                                            photoRepository.deleteCaptureTempFile(temporaryFile)
                                        }
                                    }
                                }
                            }
                        },
                        enabled = previewStreaming && imageCapture != null && !captureInProgress,
                        shape = CircleShape,
                        contentPadding = PaddingValues(0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color.White,
                            contentColor = Color.Black,
                            disabledContainerColor = Color.White.copy(alpha = 0.5f),
                        ),
                        modifier = Modifier.size(78.dp).semantics {
                            contentDescription = if (captureInProgress) "Menyimpan foto" else "Ambil foto"
                        }.testTag("camera-capture"),
                    ) {
                        Box(
                            modifier = Modifier.size(68.dp).border(4.dp, CameraInk, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (captureInProgress) CircularProgressIndicator(
                                color = CameraInk, modifier = Modifier.size(32.dp), strokeWidth = 3.dp,
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            "Foto: $photoCount",
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.background(CameraTile, CircleShape)
                                .padding(horizontal = 10.dp, vertical = 5.dp).testTag("camera-photo-count"),
                        )
                        if (camera?.cameraInfo?.hasFlashUnit() == true) {
                            TextButton(
                                onClick = {
                                    flashEnabled = !flashEnabled
                                    imageCapture?.flashMode =
                                        if (flashEnabled) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
                                },
                                modifier = Modifier.heightIn(min = 48.dp),
                            ) {
                                Text(if (flashEnabled) "Flash aktif" else "Flash", color = if (flashEnabled) CameraMint else Color.White)
                            }
                        }
                    }
                }
                if (previewStreaming) {
                    Text(
                        "Kamera siap",
                        color = CameraMint,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(bottom = 8.dp)
                            .testTag("camera-preview-streaming")
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier.align(Alignment.Center).fillMaxWidth().padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(report.title, color = Color.White, modifier = Modifier.testTag("camera-report-title"))
                Text(
                    if (permissionDenied) {
                        "Izin kamera ditolak. Laporan tetap tersimpan; aktifkan izin untuk mengambil foto."
                    } else {
                        "Izin kamera diperlukan untuk mengambil foto. Laporan tetap tersimpan."
                    },
                    color = if (permissionDenied) Color(0xFFFFB4AB) else Color.White,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
                Button(
                    onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text("Coba lagi") }
                OutlinedButton(
                    onClick = {
                        val settingsIntent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", context.packageName, null),
                        )
                        context.startActivity(settingsIntent)
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text("Buka setelan izin") }
                TextButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("Kembali ke laporan", color = Color.White)
                }
            }
        }
    }
    if (showWatermarkSheet) {
        val sheetSettings = watermarkSettings
        val draftConfig = sheetSettings?.config?.copy(
            includeDate = wmDate,
            includeTime = wmTime,
            style = sheetSettings.config.style.copy(corner = wmCorner),
        )
        val sampleLines = remember(draftConfig, wmGps, wmAllowDeviceGps, previewTimestamp) {
            if (draftConfig == null) emptyList() else ReportWatermarkSnapshot.create(
                draftConfig.rendererConfig(wmGps),
            ).linesFor(
                PhotoWatermarkMetadata(
                    date = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date(previewTimestamp)),
                    time = SimpleDateFormat("HH:mm", Locale.ROOT).format(Date(previewTimestamp)),
                    location = report.locationText,
                    gps = "Koordinat contoh".takeIf { wmGps && wmAllowDeviceGps },
                    staff = report.staffName,
                    job = report.title,
                    note = draftConfig.customNote,
                ),
            )
        }
        ModalBottomSheet(
            onDismissRequest = { showWatermarkSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Watermark foto", style = MaterialTheme.typography.titleLarge)
                Text(
                    "Perubahan berlaku untuk foto berikutnya. Foto yang sudah tersimpan tidak berubah.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Box(
                    modifier = Modifier.fillMaxWidth().height(120.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                        .testTag("camera-watermark-sample"),
                ) {
                    Text(
                        sampleLines.joinToString("\n").ifBlank { "Tanpa watermark" },
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.align(
                            when (wmCorner) {
                                PhotoWatermarkCorner.TOP_LEFT -> Alignment.TopStart
                                PhotoWatermarkCorner.TOP_RIGHT -> Alignment.TopEnd
                                PhotoWatermarkCorner.BOTTOM_LEFT -> Alignment.BottomStart
                                PhotoWatermarkCorner.BOTTOM_RIGHT -> Alignment.BottomEnd
                            },
                        ).padding(12.dp),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Tanggal", modifier = Modifier.weight(1f))
                    Switch(checked = wmDate, onCheckedChange = { wmDate = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Waktu", modifier = Modifier.weight(1f))
                    Switch(checked = wmTime, onCheckedChange = { wmTime = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("GPS perangkat", modifier = Modifier.weight(1f))
                    Switch(checked = wmGps, onCheckedChange = ::changeSheetDeviceGps)
                }
                if (wmGps && !wmAllowDeviceGps) {
                    Text(
                        "Lokasi tidak tersedia. Foto berikutnya tetap diambil tanpa koordinat GPS.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text("Posisi watermark", style = MaterialTheme.typography.titleSmall)
                // Two per row: at 360dp a single row squeezes the fourth label out of view.
                listOf(
                    PhotoWatermarkCorner.TOP_LEFT to "Kiri atas",
                    PhotoWatermarkCorner.TOP_RIGHT to "Kanan atas",
                    PhotoWatermarkCorner.BOTTOM_LEFT to "Kiri bawah",
                    PhotoWatermarkCorner.BOTTOM_RIGHT to "Kanan bawah",
                ).chunked(2).forEach { pair ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pair.forEach { (corner, label) ->
                            FilterChip(
                                selected = wmCorner == corner,
                                onClick = { wmCorner = corner },
                                label = { Text(label, maxLines = 1) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    .testTag("camera-watermark-corner-${corner.name.lowercase()}"),
                            )
                        }
                    }
                }
                wmError?.let { message ->
                    Text(message, color = MaterialTheme.colorScheme.error)
                }
                Button(
                    onClick = {
                        val settings = sheetSettings ?: return@Button
                        val config = draftConfig ?: return@Button
                        wmSaving = true
                        wmError = null
                        scope.launch {
                            try {
                                withContext(Dispatchers.IO) {
                                    photoRepository.updatePhotoWatermarkSettings(
                                        reportId = report.id,
                                        config = config,
                                        allowDeviceGps = wmAllowDeviceGps,
                                        readExifGps = settings.readExifGps,
                                        watermarkGps = wmGps,
                                    )
                                }
                                watermarkSettings = withContext(Dispatchers.IO) {
                                    photoRepository.loadPhotoWatermarkSettings(report.id)
                                }
                                showWatermarkSheet = false
                            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                                throw cancelled
                            } catch (failure: Exception) {
                                wmError = if (failure is SecurityException) {
                                    "Izin lokasi akurat belum diberikan. Foto tetap dapat diambil tanpa GPS."
                                } else {
                                    failure.message ?: "Pengaturan watermark tidak dapat disimpan."
                                }
                            } finally {
                                wmSaving = false
                            }
                        }
                    },
                    enabled = !wmSaving && sheetSettings != null,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                        .testTag("camera-watermark-save"),
                ) { Text(if (wmSaving) "Menyimpan…" else "Simpan watermark") }
                TextButton(
                    onClick = { showWatermarkSheet = false },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Batal") }
            }
        }
    }
}


@Composable
private fun CameraTopBar(
    projectName: String?,
    reportTitle: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    watermarkAction: @Composable () -> Unit,
) {
    Row(
        modifier = modifier.background(Brush.verticalGradient(listOf(CameraInk, CameraInk.copy(alpha = .86f))))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(48.dp).clip(CircleShape)
                .clickable(onClick = onBack)
                .semantics {
                    contentDescription = "Kembali ke laporan"
                    role = Role.Button
                }
                .testTag("camera-back"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Color.White)
        }
        Column(modifier = Modifier.weight(1f).padding(start = 6.dp, end = 10.dp)) {
            Text(
                projectName ?: "Proyek tidak tersedia",
                color = CameraMint,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("camera-project-title"),
            )
            Text(
                reportTitle,
                color = Color.White,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("camera-report-title"),
            )
        }
        watermarkAction()
    }
}

@Composable
private fun CameraWatermarkOverlay(
    lines: List<String>,
    loading: Boolean,
    style: PhotoWatermarkStyle,
    modifier: Modifier = Modifier,
) {
    if (!loading && lines.isEmpty()) return
    val opacity = style.opacityPercent / 100f
    val textStyle = MaterialTheme.typography.labelMedium.copy(
        fontWeight = FontWeight.Bold,
        shadow = Shadow(color = Color.Black.copy(alpha = opacity * .43f), blurRadius = 2f),
    )
    Column(
        modifier = modifier.widthIn(max = 240.dp),
        horizontalAlignment = if (style.corner.isRight) Alignment.End else Alignment.Start,
    ) {
        if (loading) {
            Text("Memuat watermark…", color = Color.White.copy(alpha = opacity), style = textStyle)
        } else {
            lines.forEachIndexed { index, line ->
                Text(
                    line,
                    color = Color.White.copy(alpha = opacity),
                    style = textStyle,
                    textAlign = if (style.corner.isRight) TextAlign.End else TextAlign.Start,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("camera-watermark-line-$index"),
                )
            }
        }
    }
}

@Composable
private fun CameraPreview(
    modifier: Modifier,
    lifecycleOwner: LifecycleOwner,
    isStreaming: Boolean,
    onCameraBound: (Camera, ImageCapture, PreviewView) -> Unit,
    onStreamingChanged: (Boolean) -> Unit,
    onError: (String) -> Unit,
) {
    val context = LocalContext.current
    val previewView = remember(context) {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    val currentOnCameraBound by rememberUpdatedState(onCameraBound)
    val currentOnStreamingChanged by rememberUpdatedState(onStreamingChanged)
    val currentOnError by rememberUpdatedState(onError)

    Box(modifier.clipToBounds().testTag("camera-preview")) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        if (!isStreaming) {
            CircularProgressIndicator(Modifier.align(Alignment.Center))
        }
    }

    DisposableEffect(lifecycleOwner, previewView) {
        var provider: ProcessCameraProvider? = null
        var streamObserver: Observer<PreviewView.StreamState>? = null
        var disposed = false
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            if (disposed) return@addListener
            try {
                val cameraProvider = cameraProviderFuture.get()
                val preview = Preview.Builder().setTargetAspectRatio(AspectRatio.RATIO_4_3).build().apply {
                    setSurfaceProvider(previewView.surfaceProvider)
                }
                val capture = ImageCapture.Builder()
                    .setTargetAspectRatio(AspectRatio.RATIO_4_3)
                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .setTargetRotation(previewView.display?.rotation ?: Surface.ROTATION_0)
                    .build()
                val boundCamera = cameraProvider.bindToLifecycle(
                    lifecycleOwner,
                    CameraSelector.DEFAULT_BACK_CAMERA,
                    preview,
                    capture,
                )
                provider = cameraProvider
                currentOnCameraBound(boundCamera, capture, previewView)
                val observer = Observer<PreviewView.StreamState> { state: PreviewView.StreamState ->
                    currentOnStreamingChanged(state == PreviewView.StreamState.STREAMING)
                }
                streamObserver = observer
                previewView.previewStreamState.observe(lifecycleOwner, observer)
            } catch (_: Exception) {
                currentOnError("Kamera belakang tidak dapat dibuka. Periksa izin lalu coba lagi.")
            }
        }, cameraMainExecutor)

        onDispose {
            disposed = true
            streamObserver?.let(previewView.previewStreamState::removeObserver)
            provider?.unbindAll()
        }
    }
}
