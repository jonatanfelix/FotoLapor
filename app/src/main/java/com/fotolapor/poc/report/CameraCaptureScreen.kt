package com.fotolapor.poc.report

import android.Manifest
import android.content.res.Configuration
import android.util.Rational
import androidx.camera.core.UseCaseGroup
import androidx.camera.core.ViewPort
import androidx.camera.core.TorchState
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.IconButton
import androidx.compose.ui.platform.LocalConfiguration
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.location.LocationManager
import android.view.Surface
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.runtime.key
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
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
import com.fotolapor.poc.report.data.QUICK_PHOTO_ID
import com.fotolapor.poc.layout.LayoutRect
import com.fotolapor.poc.report.data.PhotoLocation
import com.fotolapor.poc.report.data.ReportPhotoWatermarkSettings
import com.fotolapor.poc.watermark.PhotoWatermarkRenderer
import com.fotolapor.poc.docx.TemplatePhotoCategory
import com.fotolapor.poc.watermark.PhotoWatermarkCorner
import com.fotolapor.poc.watermark.PhotoWatermarkStyle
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

/** Quick capture never falls back to the active report (including when setup fails). */
@Composable
internal fun QuickPhotoCameraScreen(
    photoRepository: PhotoRepository,
    lifecycleOwner: LifecycleOwner,
    onBack: () -> Unit,
    onOpenGallery: () -> Unit,
    modifier: Modifier = Modifier,
    onPhotoSaved: (String) -> Unit = {},
    onBusyChanged: (Boolean) -> Unit = {},
    sessionBar: (@Composable (Boolean, (Boolean) -> Unit) -> Unit)? = null,
    sessionReport: ReportDraft? = null,
    sessionStageId: String? = null,
    stampContext: CameraStampContext = CameraStampContext(),
    designerOnly: Boolean = false,
) {
    require(!designerOnly || sessionReport == null)
    var attempt by remember { mutableStateOf(0) }
    var draft by remember(photoRepository, sessionReport?.id) { mutableStateOf<ReportDraft?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(photoRepository, attempt, sessionReport?.id) {
        failed = false
        if (sessionReport != null) return@LaunchedEffect
        try {
            draft = withContext(Dispatchers.IO) {
                photoRepository.quickPhotoDraft().also { check(it.id == QUICK_PHOTO_ID) }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            failed = true
        }
    }
    // The caller supplies a concrete work snapshot or explicitly requests Foto Cepat.
    // Never fall back to an active report or to another report during a switch.
    val origin = sessionReport ?: draft
    if (origin == null) {
        Box(modifier.fillMaxSize().background(CameraInk), contentAlignment = Alignment.Center) {
            if (failed) {
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("Foto biasa belum siap. Periksa ruang penyimpanan.", color = Color.White)
                    Button(onClick = { attempt++ }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Coba lagi")
                    }
                    TextButton(onClick = if (designerOnly) onBack else onOpenGallery, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(if (designerOnly) "Kembali ke pengaturan" else "Buka Foto", color = CameraMint)
                    }
                }
            } else {
                CircularProgressIndicator(color = CameraMint)
            }
        }
        return
    }
    key(origin.id) {
        CameraViewport(
            report = origin,
            projectName = if (sessionReport == null) null else "Laporan",
            photoRepository = photoRepository,
            lifecycleOwner = lifecycleOwner,
            onBack = onBack,
            modifier = modifier,
            onOpenPhoto = { onOpenGallery() },
            onOpenGallery = onOpenGallery,
            onPhotoSaved = onPhotoSaved,
            onBusyChanged = onBusyChanged,
            sessionBar = sessionBar,
            sessionReport = sessionReport,
            sessionStageId = sessionStageId,
            stampContext = stampContext,
            designerOnly = designerOnly,
        )
    }
}

@Composable
internal fun CameraCaptureScreen(
    report: ReportDraft,
    projectName: String?,
    photoRepository: PhotoRepository,
    lifecycleOwner: LifecycleOwner,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenPhoto: (String) -> Unit = {},
) {
    key(report.id) {
        CameraViewport(report, projectName, photoRepository, lifecycleOwner, onBack, modifier, onOpenPhoto)
    }
}

@Composable
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
private fun CameraViewport(
    report: ReportDraft,
    projectName: String?,
    photoRepository: PhotoRepository,
    lifecycleOwner: LifecycleOwner,
    onBack: () -> Unit,
    modifier: Modifier,
    onOpenPhoto: (String) -> Unit,
    onOpenGallery: (() -> Unit)? = null,
    onPhotoSaved: (String) -> Unit = {},
    onBusyChanged: (Boolean) -> Unit = {},
    sessionBar: (@Composable (Boolean, (Boolean) -> Unit) -> Unit)? = null,
    sessionReport: ReportDraft? = null,
    sessionStageId: String? = null,
    stampContext: CameraStampContext = CameraStampContext(),
    designerOnly: Boolean = false,
) {
    val quick = onOpenGallery != null
    val session = sessionReport != null
    check((quick && !session) == (report.id == QUICK_PHOTO_ID))
    val metadata = report.takeUnless { quick }
    val title = if (quick && !session) "Foto biasa" else report.title
    val backLabel = if (quick) "Ganti tujuan foto" else "Kembali ke laporan"
    val context = LocalContext.current
    val locationManager = remember(context) { context.getSystemService(LocationManager::class.java) }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    var cameraPermissionGranted by remember {
        mutableStateOf(context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    fun hasLocationPermission() =
        context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
    var loadAttempt by remember { mutableStateOf(0) }
    var loadFailed by remember { mutableStateOf(false) }
    var previewAttempt by remember { mutableStateOf(0) }
    var permissionDenied by rememberSaveable { mutableStateOf(false) }
    var permissionRequestStarted by rememberSaveable { mutableStateOf(false) }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var previewView by remember { mutableStateOf<PreviewView?>(null) }
    var previewStreaming by remember { mutableStateOf(false) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var captureInProgress by remember { mutableStateOf(false) }
    var shotNumber by remember { mutableStateOf(0) }
    var interruptedShot by rememberSaveable(report.id) { mutableStateOf(false) }
    var flashEnabled by remember { mutableStateOf(false) }
    var canSwitchLens by remember { mutableStateOf(false) }
    var front by rememberSaveable { mutableStateOf(false) }
    var wide by rememberSaveable { mutableStateOf(false) }
    var quality by rememberSaveable { mutableStateOf(false) }
    var grid by rememberSaveable { mutableStateOf(false) }
    var showTools by remember { mutableStateOf(false) }
    val configuration = LocalConfiguration.current
    val landscape = quick && configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val rail = if (landscape) minOf(340.dp, configuration.screenWidthDp.dp * .48f) else 0.dp
    var photoCount by remember { mutableStateOf(0) }
    var statusMessage by remember {
        mutableStateOf(
            if (interruptedShot) "Pengambilan terputus. Cek foto terakhir sebelum memotret ulang." else null,
        )
    }
    var controlsHeightPx by remember { mutableStateOf(0) }
    var headerHeightPx by remember { mutableStateOf(0) }
    var latestPhotoPreview by remember { mutableStateOf<ImageBitmap?>(null) }
    var watermarkSettings by remember { mutableStateOf<ReportPhotoWatermarkSettings?>(null) }
    var currentLocation by remember { mutableStateOf<PhotoLocation?>(null) }
    var previewTimestamp by remember { mutableStateOf(System.currentTimeMillis()) }
    var latestPhotoId by remember(report.id) { mutableStateOf<String?>(null) }
    var photoCategories by remember(report.id) { mutableStateOf<List<TemplatePhotoCategory>>(emptyList()) }
    var activeCategoryId by remember(report.id) { mutableStateOf<String?>(null) }
    var showWatermarkSheet by rememberSaveable(report.id) { mutableStateOf(false) }
    var wmEnabled by remember { mutableStateOf(true) }
    var wmEvidence by rememberSaveable(report.id) { mutableStateOf(true) }
    var wmText by remember { mutableStateOf("") }
    var wmOpacity by remember { mutableStateOf(PhotoWatermarkStyle.DEFAULT.opacityPercent) }
    var wmDate by remember(report.id) { mutableStateOf(true) }
    var wmTime by remember(report.id) { mutableStateOf(false) }
    var wmGps by rememberSaveable(report.id) { mutableStateOf(false) }
    var wmAllowDeviceGps by rememberSaveable(report.id) { mutableStateOf(false) }
    var wmCorner by remember(report.id) { mutableStateOf(PhotoWatermarkCorner.BOTTOM_LEFT) }
    var wmSaving by remember(report.id) { mutableStateOf(false) }
    var wmError by remember(report.id) { mutableStateOf<String?>(null) }

    var stageInFlight by remember(report.id) { mutableStateOf(false) }
    val busy = captureInProgress || wmSaving || stageInFlight
    // Both paths (the shutter-side control and the tools sheet) share one gate.
    // Read mutable values here too: a second tap can arrive before recomposition.
    fun rebind(nextFront: Boolean, nextWide: Boolean, nextQuality: Boolean) {
        if (captureInProgress || wmSaving || stageInFlight || !previewStreaming || imageCapture == null) return
        if (nextFront != front && !canSwitchLens) return
        front = nextFront
        wide = nextWide
        quality = nextQuality
        imageCapture = null
        camera = null
        previewView = null
        previewStreaming = false
        flashEnabled = false
        previewAttempt++
    }
    val notifyBusy by rememberUpdatedState(onBusyChanged)
    val notifySaved by rememberUpdatedState(onPhotoSaved)
    fun markCapture(inFlight: Boolean) {
        // Even an immediate setup failure must release the parent's navigation lock when
        // Compose coalesces the true/false state changes into a single frame.
        captureInProgress = inFlight
        notifyBusy(inFlight || wmSaving || stageInFlight)
    }
    LaunchedEffect(busy) {
        if (!captureInProgress) interruptedShot = false
        notifyBusy(busy)
    }
    DisposableEffect(Unit) { onDispose { notifyBusy(false) } }
    // Never navigate away in the middle of writing the original and recording its identity.
    BackHandler(enabled = quick && busy) {}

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
            // Denying a new permission must not revoke historical GPS evidence as a side effect.
            wmAllowDeviceGps = watermarkSettings?.allowDeviceGps == true
            wmGps = watermarkSettings?.watermarkGps == true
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
        if (!designerOnly && !cameraPermissionGranted && !permissionRequestStarted) {
            permissionRequestStarted = true
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    LaunchedEffect(report.id, loadAttempt) {
        loadFailed = false
        try {
            if (!designerOnly) photoCount = withContext(Dispatchers.IO) { photoRepository.countForReport(report.id) }
            if (!quick) photoCategories = photoRepository.photoCategoryOptionsForReport(report.id)
            val stored = photoRepository.loadPhotoWatermarkSettings(report.id)
            watermarkSettings = if (quick && !session) {
                // Only explicit Foto Cepat entry uses the default preset. Never replace
                // a running work session's appearance or resurrect a permission grant.
                val chosen = try {
                    withContext(Dispatchers.IO) { WatermarkPresetStore(context).list().firstOrNull { it.isDefault } }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    statusMessage = "Preset belum terbaca. Pengaturan kamera terakhir dipakai."
                    null
                }
                if (chosen == null) stored else stored.copy(config = chosen.config.copy(
                    // Reopening Foto biasa must never undo the user's opt-out merely
                    // because the selected default design used to show a code.
                    style = chosen.config.style.copy(
                        showEvidenceStamp = stored.config.style.showEvidenceStamp &&
                            chosen.config.style.showEvidenceStamp,
                        evidenceCode = null,
                    ),
                ))
            } else stored
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            loadFailed = true
            return@LaunchedEffect
        }
        // A thumbnail is optional and must never replace a newer capture.
        if (!designerOnly && quick && photoCount > 0) {
            try {
                val latest = photoRepository.latestPhoto(report.id)
                val thumbnail = latest?.let { photoRepository.thumbnail(it)?.asImageBitmap() }
                if (latestPhotoId == null && latest != null) {
                    latestPhotoId = latest.id
                    latestPhotoPreview = thumbnail
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Keep the gallery button usable when an existing thumbnail cannot be decoded.
            }
        }
    }
    if (!designerOnly) LaunchedEffect(photoRepository) {
        try {
            photoRepository.sealPendingEvidence()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Existing pending proofs are recoverable; do not block new captures.
        }
    }

    LaunchedEffect(report.id) {
        while (true) {
            previewTimestamp = System.currentTimeMillis()
            delay(1_000)
        }
    }

    LaunchedEffect(report.id, cameraPermissionGranted, previewStreaming, watermarkSettings) {
        currentLocation = null
        val settings = watermarkSettings ?: return@LaunchedEffect
        if (cameraPermissionGranted && previewStreaming && settings.config.enabled &&
            settings.watermarkGps && settings.allowDeviceGps && locationManager != null
        ) {
            while (hasLocationPermission()) {
                currentLocation = try {
                    photoRepository.latestAllowedDeviceLocation(report.id, locationManager)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null // GPS is optional; a fix must never be invented or required to capture.
                }
                delay(30_000)
            }
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                cameraPermissionGranted =
                    context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                if (cameraPermissionGranted) permissionDenied = false
                else {
                    camera = null
                    imageCapture = null
                    previewStreaming = false
                }
                if (!hasLocationPermission()) currentLocation = null
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val previewStamp = remember(metadata, watermarkSettings, currentLocation, previewTimestamp, stampContext) {
        watermarkSettings?.let {
            cameraStampAt(previewTimestamp, it, currentLocation, hasLocationPermission(), metadata, stampContext)
        }
    }
    val watermarkLines = previewStamp?.lines.orEmpty()

    fun openDesigner() {
        val settings = watermarkSettings
        if (settings != null) {
            wmEnabled = settings.config.enabled
            wmEvidence = settings.config.style.showEvidenceStamp
            wmOpacity = settings.config.style.opacityPercent
            wmText = if (settings.config.includeNote) settings.config.customNote else ""
            wmDate = settings.config.includeDate
            wmTime = settings.config.includeTime
            wmGps = settings.watermarkGps
            wmAllowDeviceGps = settings.allowDeviceGps
            wmCorner = settings.config.style.corner
        }
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        wmError = null
        showWatermarkSheet = true
    }

    // Settings opens the same quick-photo controls and persistence path. Never
    // mount a camera preview or ask for camera access just to edit a watermark.
    if (designerOnly) {
        LaunchedEffect(watermarkSettings) {
            if (watermarkSettings != null && !showWatermarkSheet) openDesigner()
        }
        Box(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center) {
            if (loadFailed) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp)) {
                    Text("Watermark foto biasa belum terbaca.", color = MaterialTheme.colorScheme.error)
                    Button(onClick = { loadAttempt++ }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Coba lagi")
                    }
                    OutlinedButton(onClick = onBack, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Kembali ke pengaturan")
                    }
                }
            } else if (watermarkSettings == null) CircularProgressIndicator()
        }
    } else Box(
        modifier = modifier.fillMaxSize().background(Color.Black).testTag("camera-screen"),
    ) {
        if (cameraPermissionGranted) {
            val topBar = with(LocalDensity.current) { headerHeightPx.toDp() }
            val bottomBar = with(LocalDensity.current) { controlsHeightPx.toDp() }
            val visibleArea = if (landscape) Modifier.fillMaxSize().padding(end = rail)
                else Modifier.fillMaxSize().padding(top = topBar, bottom = bottomBar)
            val ratio = if (wide) 16f / 9f else 4f / 3f
            val frame = if (quick) visibleArea.wrapContentSize(Alignment.Center)
                .aspectRatio(if (landscape) ratio else 1f / ratio) else Modifier.fillMaxSize()
            key(previewAttempt) {
                CameraPreview(
                    modifier = frame,
                    lifecycleOwner = lifecycleOwner,
                    isStreaming = previewStreaming,
                    requestFront = front, wide = wide, quality = quality,
                    matchFrame = quick, landscape = landscape,
                    onCameraBound = { boundCamera, capture, view, hasBoth, isFront ->
                        canSwitchLens = hasBoth
                        front = isFront
                        camera = boundCamera
                        imageCapture = capture
                        previewView = view
                        flashEnabled = false
                    },
                    onStreamingChanged = { previewStreaming = it },
                    onError = { cameraError = it },
                )
            }

            val live = camera
            val view = previewView
            val captureDevice = imageCapture
            if (quick && live != null && view != null && captureDevice != null && previewStreaming) {
                CameraMeteringOverlay(live, view, grid, !busy && !showTools && !showWatermarkSheet, frame)
                if (showTools) {
                    CameraToolsSheet(
                        live, view, captureDevice, front, canSwitchLens, grid, wide, quality,
                        onGrid = { grid = it },
                        onFlashOff = { flashEnabled = false },
                        onConfigure = ::rebind,
                        onDismiss = { showTools = false },
                    )
                }
            }
            CameraTopBar(
                projectName = projectName,
                reportTitle = title,
                quick = quick,
                backLabel = backLabel,
                backEnabled = !quick || !busy,
                onBack = { if (!quick || !captureInProgress && !wmSaving) onBack() },
                modifier = (if (landscape) Modifier.align(Alignment.TopEnd).width(rail)
                    else Modifier.align(Alignment.TopCenter).fillMaxWidth())
                    .onSizeChanged { headerHeightPx = it.height },
            ) {
                if (quick) {
                    IconButton(
                        onClick = { showTools = true },
                        enabled = live != null && captureDevice != null && previewStreaming && !busy,
                        modifier = Modifier.size(48.dp).testTag("camera-tools"),
                    ) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Alat kamera", tint = Color.White)
                    }
                }
                val compact = LocalDensity.current.fontScale > 1.25f ||
                    (quick && (landscape || configuration.screenWidthDp < 380))
                TextButton(
                    onClick = ::openDesigner,
                    enabled = watermarkSettings != null && !busy,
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
            if (cameraError != null || loadFailed) {
                Column(
                    modifier = visibleArea.verticalScroll(rememberScrollState()).padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        cameraError ?: "Pengaturan foto belum bisa dibaca. Foto tidak diambil.",
                        color = Color.White,
                        modifier = Modifier.background(CameraInk, RoundedCornerShape(12.dp)).padding(12.dp),
                    )
                    Button(
                        onClick = {
                            if (loadFailed) loadAttempt++
                            if (cameraError != null) {
                                cameraError = null
                                previewStreaming = false
                                imageCapture = null
                                camera = null
                                front = false
                                wide = false
                                quality = false
                                previewAttempt++
                            }
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("camera-retry"),
                    ) { Text("Coba lagi") }
                }
            } else if (quick && previewStamp != null && previewStamp.config.enabled &&
                (watermarkLines.isNotEmpty() || !previewStamp.config.style.logoPngBase64.isNullOrEmpty() ||
                    previewStamp.config.style.showEvidenceStamp)
            ) {
                CameraStampCanvas(
                    lines = watermarkLines,
                    style = previewStamp.config.style.forEvidencePreview(previewStamp.config.enabled),
                    modifier = frame.testTag("camera-watermark-overlay"),
                )
            } else if (!quick) {
                val watermarkAlignment = when (watermarkStyle.corner) {
                    PhotoWatermarkCorner.TOP_LEFT -> Alignment.TopStart
                    PhotoWatermarkCorner.TOP_RIGHT -> Alignment.TopEnd
                    PhotoWatermarkCorner.BOTTOM_LEFT -> Alignment.BottomStart
                    PhotoWatermarkCorner.BOTTOM_RIGHT -> Alignment.BottomEnd
                }
                CameraWatermarkOverlay(
                    lines = previewStamp?.config?.let { config ->
                        val code = config.style.forEvidencePreview(config.enabled).evidenceCode
                        if (code == null) watermarkLines else watermarkLines + "FotoLapor · Bukti $code"
                    } ?: watermarkLines,
                    loading = watermarkSettings == null,
                    style = watermarkStyle,
                    modifier = Modifier.align(watermarkAlignment).padding(
                        start = 16.dp, end = 16.dp,
                        top = if (watermarkStyle.corner.isTop)
                            with(LocalDensity.current) { headerHeightPx.toDp() } + 12.dp else 0.dp,
                        bottom = if (watermarkStyle.corner.isTop) 0.dp
                            else with(LocalDensity.current) { controlsHeightPx.toDp() } + 12.dp,
                    ).testTag("camera-watermark-overlay"),
                )
            }

            Column(
                modifier = (if (landscape) Modifier.align(Alignment.BottomEnd).width(rail)
                    .padding(top = topBar).verticalScroll(rememberScrollState())
                    else Modifier.align(Alignment.BottomCenter).fillMaxWidth())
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
                if (quick) sessionBar?.invoke(busy || showWatermarkSheet || showTools) { stageInFlight = it }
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
                                .clickable(enabled = !quick || !busy) {
                                    val latest = latestPhotoId
                                    when {
                                        onOpenGallery != null -> onOpenGallery()
                                        latest != null -> onOpenPhoto(latest)
                                        else -> onBack()
                                    }
                                }
                                .semantics {
                                    contentDescription = if (quick) "Buka galeri Foto" else "Lihat $photoCount foto laporan"
                                    role = Role.Button
                                }
                                .testTag("camera-review-photos"),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (latestPhotoPreview != null) {
                                Image(
                                    bitmap = requireNotNull(latestPhotoPreview),
                                    contentDescription = if (quick) "Foto terakhir" else "Foto terbaru laporan $title",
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
                            if (quick) "Galeri" else if (latestPhotoId == null) "Kembali" else "Lihat foto",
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
                            val settings = watermarkSettings ?: return@Button
                            if (captureInProgress || wmSaving || stageInFlight || !previewStreaming || loadFailed) return@Button
                            markCapture(true)
                            interruptedShot = true
                            val wideAtShutter = wide
                            val shot = ++shotNumber
                            statusMessage = "Mengambil foto."
                            val destinationReportId = report.id
                            val destinationCategoryId = when {
                                session -> sessionStageId
                                quick -> null
                                else -> activeCategoryId
                            }
                            val captureTime = System.currentTimeMillis()
                            val stamp = cameraStampAt(
                                captureTime, settings, currentLocation, hasLocationPermission(), metadata, stampContext,
                            )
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
                                    markCapture(false)
                                    statusMessage = "Foto belum tersimpan. Ruang privat tidak dapat disiapkan; coba lagi."
                                    return@captureSetup
                                }
                                var cameraOwnsFile = false
                                try {
                                    currentCoroutineContext().ensureActive()
                                    capture.targetRotation = previewView?.display?.rotation ?: Surface.ROTATION_0
                                    if (quick) {
                                        val x = if (wideAtShutter) 16 else 4
                                        val y = if (wideAtShutter) 9 else 3
                                        capture.setCropAspectRatio(if (landscape) Rational(x, y) else Rational(y, x))
                                    }
                                    // PreviewView mirrors its front-camera surface only. Do not
                                    // reflect the saved JPEG or the separately-rendered watermark.
                                    val output = ImageCapture.OutputFileOptions.Builder(temporaryFile)
                                        .setMetadata(ImageCapture.Metadata().apply { isReversedHorizontal = false })
                                        .build()
                                    capture.takePicture(
                                        output,
                                        cameraMainExecutor,
                                        object : ImageCapture.OnImageSavedCallback {
                                            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                                val commitJob = scope.launch captureCommit@{
                                                    try {
                                                        val commit = try {
                                                            withContext(Dispatchers.IO) {
                                                                // The exact JPEG that CameraX produced is sealed, never a
                                                                // second encoder's approximation of the chosen frame.
                                                                photoRepository.commitCapturedFile(
                                                                    destinationReportId,
                                                                    temporaryFile,
                                                                    captureTime,
                                                                    deviceLocation = stamp.location,
                                                                    categoryId = destinationCategoryId,
                                                                    frozenWatermarkConfig = stamp.config,
                                                                    frozenWatermarkLines = stamp.lines,
                                                                )
                                                            }
                                                        } catch (cancelled: CancellationException) {
                                                            throw cancelled
                                                        } catch (_: Exception) {
                                                            withContext(NonCancellable + Dispatchers.IO) {
                                                                photoRepository.deleteCaptureTempFile(temporaryFile)
                                                            }
                                                            statusMessage = if (quick) {
                                                                "Foto belum tersimpan. Periksa ruang penyimpanan lalu coba lagi."
                                                            } else {
                                                                "Foto belum tersimpan. Laporan tetap aman; ambil ulang foto."
                                                            }
                                                            return@captureCommit
                                                        }
                                                        val photo = commit.photo
                                                        latestPhotoId = photo.id
                                                        latestPhotoPreview = null
                                                        // Release the shutter on durable commit. Thumbnail and display
                                                        // order are optional work and cannot finish a later capture.
                                                        interruptedShot = false
                                                        markCapture(false)
                                                        photoCount++
                                                        val notice = if (quick) cameraFrameNotice(
                                                            photo.pixelWidth, photo.pixelHeight, wideAtShutter,
                                                        ) else null
                                                        statusMessage = notice ?: when {
                                                            session -> "Foto masuk ke draf."
                                                            quick -> "Foto tersimpan di galeri."
                                                            else -> "Foto tersimpan."
                                                        }
                                                        notifySaved(photo.id)
                                                        try {
                                                            if (!quick) {
                                                                val ordered = photoRepository.photosForReport(destinationReportId)
                                                                if (shot != shotNumber) return@captureCommit
                                                                val order = ordered.indexOfFirst { it.id == photo.id } + 1
                                                                check(order > 0)
                                                                photoCount = ordered.size
                                                                statusMessage = if (commit.isDuplicate) {
                                                                    "Foto $order tersimpan; foto identik tetap disimpan."
                                                                } else {
                                                                    "Foto $order tersimpan dalam laporan ini."
                                                                }
                                                            }
                                                            val thumbnail = photoRepository.thumbnail(photo)
                                                            if (shot == shotNumber) {
                                                                latestPhotoPreview = thumbnail?.asImageBitmap()
                                                            }
                                                        } catch (cancelled: CancellationException) {
                                                            throw cancelled
                                                        } catch (_: Exception) {
                                                            if (shot == shotNumber) {
                                                                statusMessage = notice ?: "Foto tersimpan; pratinjau tidak diperbarui."
                                                            }
                                                        }
                                                    } finally {
                                                        if (shot == shotNumber) {
                                                            markCapture(false)
                                                            interruptedShot = false
                                                        }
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
                                                    markCapture(false)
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
                                    markCapture(false)
                                } finally {
                                    if (!cameraOwnsFile) {
                                        withContext(NonCancellable + Dispatchers.IO) {
                                            photoRepository.deleteCaptureTempFile(temporaryFile)
                                        }
                                    }
                                }
                            }
                        },
                        enabled = previewStreaming && imageCapture != null && !busy &&
                            watermarkSettings != null && !loadFailed && cameraError == null,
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
                        if (quick) {
                            CameraLensButton(front, camera != null, canSwitchLens,
                                enabled = previewStreaming && !busy && !showTools && !showWatermarkSheet,
                                onSwitch = { rebind(!front, wide, quality) },
                            )
                        } else {
                            CameraPhotoCount(photoCount)
                            CameraFlash(camera, imageCapture, flashEnabled, !busy && previewStreaming) { flashEnabled = it }
                        }
                    }
                }
                if (quick) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CameraPhotoCount(photoCount)
                        if (previewStreaming) Text(
                            (if (front) "Depan" else "Belakang") + if (wide) " · 16:9" else " · 4:3",
                            color = CameraMint, style = MaterialTheme.typography.labelSmall,
                            textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
                                .testTag("camera-preview-streaming")
                                .semantics { liveRegion = LiveRegionMode.Polite },
                        )
                        CameraFlash(camera, imageCapture, flashEnabled, !busy && previewStreaming) { flashEnabled = it }
                    }
                } else if (previewStreaming) {
                    Text(
                        "Kamera siap", color = CameraMint, style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(bottom = 8.dp).testTag("camera-preview-streaming")
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier.align(Alignment.Center).fillMaxWidth()
                    .verticalScroll(rememberScrollState()).padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (quick) sessionBar?.invoke(busy) { stageInFlight = it }
                Text(if (session) "Laporan: $title" else title, color = Color.White, modifier = Modifier.testTag(
                    if (quick) "quick-photo-destination" else "camera-report-title",
                ))
                Text(
                    if (quick) {
                        if (permissionDenied) "Izin kamera ditolak. Kamu masih bisa memilih foto dari galeri."
                        else "Izinkan kamera untuk mengambil foto. Lokasi tidak wajib."
                    } else if (permissionDenied) {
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
                if (quick) TextButton(onClick = onBack, enabled = !busy,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("camera-back")) {
                    Text(backLabel, color = CameraMint)
                }
                TextButton(onClick = onOpenGallery ?: onBack, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(if (quick) "Buka Foto" else backLabel, color = Color.White)
                }
            }
        }
    }
    fun saveAppearance(next: ReportPhotoWatermarkSettings, removingGps: Boolean) {
        if (wmSaving) return
        wmSaving = true
        wmError = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    photoRepository.updatePhotoWatermarkSettings(
                        reportId = report.id,
                        config = next.config,
                        allowDeviceGps = next.allowDeviceGps,
                        readExifGps = next.readExifGps,
                        watermarkGps = next.watermarkGps,
                    )
                }
                watermarkSettings = photoRepository.loadPhotoWatermarkSettings(report.id)
                if (removingGps) {
                    currentLocation = null
                    latestPhotoPreview = null
                }
                showWatermarkSheet = false
                if (designerOnly) onBack()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                // A durable consent withdrawal can succeed before old derivative cleanup
                // fails. Do not keep capturing under stale privacy or appearance settings.
                try {
                    watermarkSettings = photoRepository.loadPhotoWatermarkSettings(report.id)
                    if (removingGps) {
                        currentLocation = null
                        latestPhotoPreview = null
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    watermarkSettings = null
                    loadFailed = true
                }
                wmError = if (failure is SecurityException) {
                    "Izin lokasi akurat belum diberikan. Foto tetap dapat diambil tanpa GPS."
                } else {
                    failure.message ?: "Pengaturan watermark tidak dapat disimpan."
                }
            } finally {
                wmSaving = false
            }
        }
    }

    if (showWatermarkSheet && quick) {
        val initial = watermarkSettings
        if (initial != null) {
            // One transient, local preview frame; never stored in the catalog or shared.
            var frame by remember(previewView) { mutableStateOf<android.graphics.Bitmap?>(null) }
            LaunchedEffect(previewView, previewStreaming) {
                if (previewStreaming && frame == null) frame = runCatching { previewView?.bitmap }.getOrNull()
            }
            ProfessionalWatermarkSheet(
                initial = initial, context = stampContext, currentLocation = currentLocation,
                timestamp = previewTimestamp, hasLocation = hasLocationPermission(),
                gps = wmGps, allowGps = wmAllowDeviceGps, onGps = ::changeSheetDeviceGps,
                previewPhoto = frame, saving = wmSaving, error = wmError,
                onDismiss = { if (designerOnly) onBack() else showWatermarkSheet = false },
                onSave = { next ->
                    saveAppearance(next, (initial.allowDeviceGps && !next.allowDeviceGps) ||
                        (initial.watermarkGps && !next.watermarkGps))
                },
            )
        }
    } else if (showWatermarkSheet) {
        val sheetSettings = watermarkSettings
        val draftConfig = sheetSettings?.config?.let { original ->
            original.copy(
                enabled = wmEnabled,
                includeDate = wmDate,
                includeTime = wmTime,
                includeNote = wmText.isNotBlank(),
                // Do not erase a disabled report note just because the camera changed the corner.
                customNote = if (!original.includeNote && wmText.isBlank()) original.customNote else wmText.trim(),
                style = original.style.copy(
                    corner = wmCorner, opacityPercent = wmOpacity,
                    showEvidenceStamp = wmEvidence, evidenceCode = null,
                ),
            )
        }
        val previewSettings = if (draftConfig == null || sheetSettings == null) null else sheetSettings.copy(
            config = draftConfig,
            watermarkGps = wmGps,
            allowDeviceGps = wmAllowDeviceGps,
        )
        val sample = remember(previewSettings, metadata, currentLocation, previewTimestamp, stampContext) {
            previewSettings?.let {
                cameraStampAt(previewTimestamp, it, currentLocation, hasLocationPermission(), metadata, stampContext)
            }
        }
        val removingGps = sheetSettings != null &&
            ((sheetSettings.allowDeviceGps && !wmAllowDeviceGps) || (sheetSettings.watermarkGps && !wmGps))
        ModalBottomSheet(
            onDismissRequest = { if (!wmSaving) showWatermarkSheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CameraSettingSwitch(
                    label = "Watermark foto",
                    checked = wmEnabled,
                    enabled = !wmSaving,
                    tag = "camera-watermark-enabled",
                ) { wmEnabled = it }
                CameraSettingSwitch("Cap bukti foto", wmEvidence, wmEnabled && !wmSaving,
                    "camera-watermark-evidence") { wmEvidence = it }
                Text("Tambahkan kode untuk memeriksa perubahan terhadap file asli.",
                    style = MaterialTheme.typography.bodySmall)
                Box(
                    modifier = Modifier.fillMaxWidth().height(120.dp)
                        .background(Brush.linearGradient(listOf(CameraTile, CameraInk)), RoundedCornerShape(16.dp))
                        .testTag("camera-watermark-sample"),
                ) {
                    if (sample == null || !sample.config.enabled ||
                        (sample.lines.isEmpty() && !sample.config.style.showEvidenceStamp &&
                            sample.config.style.logoPngBase64.isNullOrEmpty())
                    ) {
                        Text("Tanpa watermark", color = Color.White, modifier = Modifier.align(Alignment.Center))
                    } else {
                        CameraStampCanvas(sample.lines, sample.config.style.forEvidencePreview(sample.config.enabled),
                            Modifier.fillMaxSize())
                    }
                }
                Text("Posisi", style = MaterialTheme.typography.titleSmall)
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
                                enabled = wmEnabled && !wmSaving,
                                label = { Text(label) },
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                    .testTag("camera-watermark-corner-${corner.name.lowercase()}"),
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = wmText,
                    onValueChange = { wmText = it.take(240) },
                    enabled = wmEnabled && !wmSaving,
                    label = { Text("Teks sendiri") },
                    placeholder = { Text("Misalnya: Blok A") },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("camera-watermark-note"),
                )
                CameraSettingSwitch("Tanggal", wmDate, wmEnabled && !wmSaving, "camera-watermark-date") {
                    wmDate = it
                }
                CameraSettingSwitch("Waktu", wmTime, wmEnabled && !wmSaving, "camera-watermark-time") {
                    wmTime = it
                }
                CameraSettingSwitch(
                    "GPS perangkat", wmGps && wmAllowDeviceGps, wmEnabled && !wmSaving,
                    "camera-watermark-gps", ::changeSheetDeviceGps,
                )
                if (wmEnabled && wmGps && wmAllowDeviceGps && sample?.location == null) {
                    Text(
                        "Koordinat belum tersedia. Foto tetap bisa diambil tanpa GPS.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text("Opasitas $wmOpacity%", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = wmOpacity.toFloat(),
                    onValueChange = { wmOpacity = it.toInt() },
                    valueRange = PhotoWatermarkStyle.MIN_OPACITY.toFloat()..PhotoWatermarkStyle.MAX_OPACITY.toFloat(),
                    enabled = wmEnabled && !wmSaving,
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Opasitas watermark" }
                        .testTag("camera-watermark-opacity"),
                )
                if (removingGps) {
                    Text(
                        if (quick) {
                            "Mematikan GPS juga menghapus data GPS perangkat dari Foto Cepat lama. " +
                                "Salinan bukti berkoordinat tidak bisa dipakai lagi."
                        } else {
                            "Mematikan GPS juga menghapus data GPS perangkat lama di laporan ini. " +
                                "Salinan bukti berkoordinat tidak bisa dipakai lagi."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                } else {
                    Text(
                        "Berlaku untuk foto berikutnya. Foto lama tidak berubah.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                wmError?.let { message ->
                    Text(message, color = MaterialTheme.colorScheme.error)
                }
                Button(
                    onClick = {
                        if (wmSaving) return@Button
                        val next = previewSettings ?: return@Button
                        saveAppearance(next, removingGps)
                    },
                    enabled = !wmSaving && sheetSettings != null,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                        .testTag("camera-watermark-save"),
                ) {
                    Text(
                        when {
                            wmSaving -> "Menyimpan…"
                            removingGps -> "Simpan dan hapus GPS lama"
                            else -> "Simpan watermark"
                        },
                    )
                }
                TextButton(
                    onClick = { showWatermarkSheet = false },
                    enabled = !wmSaving,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Batal") }
            }
        }
    }
}


@Composable
internal fun CameraSettingSwitch(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    tag: String,
    onChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, modifier = Modifier.weight(1f))
        Switch(checked = checked, enabled = enabled, onCheckedChange = null)
    }
}

/** Real photo renderer, including wrapping, opacity and alignment. In a short sample strip
 * draw the selected edge of the full image so three-line stamps aren't falsely truncated. */
@Composable
private fun CameraStampCanvas(lines: List<String>, style: PhotoWatermarkStyle, modifier: Modifier) {
    Canvas(
        modifier.clipToBounds().semantics {
            contentDescription = "Watermark: " + lines.joinToString(", ")
        },
    ) {
        val height = if (style.design == com.fotolapor.poc.watermark.StampDesign.LEGACY)
            maxOf(size.height, size.width * .75f) else size.height
        val top = if (style.corner.isTop) 0f else size.height - height
        PhotoWatermarkRenderer.draw(
            drawContext.canvas.nativeCanvas,
            LayoutRect(0f, top, size.width, top + height),
            lines,
            style,
        )
    }
}

@Composable
private fun CameraPhotoCount(count: Int) {
    Text("Foto: $count", color = Color.White, style = MaterialTheme.typography.labelMedium,
        textAlign = TextAlign.Center, modifier = Modifier.background(CameraTile, CircleShape)
            .padding(horizontal = 10.dp, vertical = 5.dp).testTag("camera-photo-count"))
}

@Composable
private fun CameraFlash(
    camera: Camera?, capture: ImageCapture?, on: Boolean, enabled: Boolean, set: (Boolean) -> Unit,
) {
    if (camera == null || capture == null || !camera.cameraInfo.hasFlashUnit()) return
    TextButton(
        enabled = enabled, modifier = Modifier.heightIn(min = 48.dp).widthIn(max = 96.dp).testTag("camera-flash"),
        onClick = {
            if (camera.cameraInfo.torchState.value == TorchState.ON) camera.cameraControl.enableTorch(false)
            val next = !on
            set(next)
            capture.flashMode = if (next) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
        },
    ) {
        Text(if (on) "Flash aktif" else "Flash", color = if (on) CameraMint else Color.White,
            style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
    }
}

@Composable
private fun CameraTopBar(
    projectName: String?,
    reportTitle: String,
    quick: Boolean,
    backLabel: String,
    backEnabled: Boolean,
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
                .clickable(enabled = backEnabled, onClick = onBack)
                .semantics {
                    contentDescription = backLabel
                    role = Role.Button
                }
                .testTag("camera-back"),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, tint = Color.White)
        }
        Column(modifier = Modifier.weight(1f)
            .then(if (quick) Modifier.heightIn(min = 48.dp).clickable(
                enabled = backEnabled, onClickLabel = backLabel, onClick = onBack,
            ) else Modifier)
            .padding(start = 6.dp, end = 10.dp), verticalArrangement = Arrangement.Center) {
            Text(
                if (quick) (projectName ?: "Simpan ke Foto") + " · Ganti" else projectName ?: "Proyek tidak tersedia",
                color = CameraMint,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag(if (quick) "quick-photo-target" else "camera-project-title"),
            )
            Text(
                reportTitle,
                color = Color.White,
                style = MaterialTheme.typography.titleSmall,
                maxLines = if (quick) 2 else 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag(if (quick) "quick-photo-destination" else "camera-report-title"),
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
    requestFront: Boolean,
    wide: Boolean,
    quality: Boolean,
    matchFrame: Boolean,
    landscape: Boolean,
    onCameraBound: (Camera, ImageCapture, PreviewView, Boolean, Boolean) -> Unit,
    onStreamingChanged: (Boolean) -> Unit,
    onError: (String) -> Unit,
) {
    val context = LocalContext.current
    val previewView = remember(context) {
        PreviewView(context).apply {
            // PreviewView's front-camera mirror must stay on the AndroidView. Grid, stamp,
            // status and shutter are sibling composables in readable, unreflected coordinates.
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
        var ownedPreview: Preview? = null
        var ownedCapture: ImageCapture? = null
        var streamObserver: Observer<PreviewView.StreamState>? = null
        var disposed = false
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        cameraProviderFuture.addListener({
            if (disposed) return@addListener
            try {
                val cameraProvider = cameraProviderFuture.get()
                val back = cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
                val front = cameraProvider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
                check(back || front)
                val isFront = front && (requestFront || !back)
                val selector = if (isFront) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                val ratio = if (wide) AspectRatio.RATIO_16_9 else AspectRatio.RATIO_4_3
                val rotation = previewView.display?.rotation ?: Surface.ROTATION_0
                val preview = Preview.Builder().setTargetAspectRatio(ratio).setTargetRotation(rotation).build().apply {
                    setSurfaceProvider(previewView.surfaceProvider)
                }
                val capture = ImageCapture.Builder()
                    .setTargetAspectRatio(ratio)
                    .setCaptureMode(if (quality) ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
                        else ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                    .setJpegQuality(if (quality) 98 else 92)
                    .setTargetRotation(rotation)
                    .build()
                // On Nougat a sensor ViewPort can win over the explicitly requested
                // ImageCapture crop and still deliver 4:3 for a 16:9 viewfinder. Ask
                // CameraX to crop in the rotated output coordinates directly instead.
                val boundCamera = if (matchFrame && android.os.Build.VERSION.SDK_INT >= 26) {
                    val x = if (wide) 16 else 4
                    val y = if (wide) 9 else 3
                    val aspect = if (landscape) Rational(x, y) else Rational(y, x)
                    val group = UseCaseGroup.Builder()
                        .setViewPort(ViewPort.Builder(aspect, rotation).setScaleType(ViewPort.FILL_CENTER).build())
                        .addUseCase(preview).addUseCase(capture).build()
                    cameraProvider.bindToLifecycle(lifecycleOwner, selector, group)
                } else {
                    if (matchFrame) {
                        val x = if (wide) 16 else 4
                        val y = if (wide) 9 else 3
                        capture.setCropAspectRatio(if (landscape) Rational(x, y) else Rational(y, x))
                    }
                    cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview, capture)
                }
                provider = cameraProvider
                ownedPreview = preview
                ownedCapture = capture
                currentOnCameraBound(boundCamera, capture, previewView, back && front, isFront)
                val observer = Observer<PreviewView.StreamState> { state: PreviewView.StreamState ->
                    currentOnStreamingChanged(state == PreviewView.StreamState.STREAMING)
                }
                streamObserver = observer
                previewView.previewStreamState.observe(lifecycleOwner, observer)
            } catch (_: Exception) {
                currentOnError("Kamera tidak dapat dibuka. Periksa izin lalu coba lagi.")
            }
        }, cameraMainExecutor)

        onDispose {
            disposed = true
            streamObserver?.let(previewView.previewStreamState::removeObserver)
            val owned = listOfNotNull(ownedPreview, ownedCapture)
            if (owned.isNotEmpty()) provider?.unbind(*owned.toTypedArray())
        }
    }
}
