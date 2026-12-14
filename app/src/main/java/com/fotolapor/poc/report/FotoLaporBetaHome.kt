package com.fotolapor.poc.report

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.LifecycleOwner
import com.fotolapor.poc.report.data.AppSettingsStore
import com.fotolapor.poc.report.data.GallerySelection
import com.fotolapor.poc.report.data.ReportDraft
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.PhotoRepository
import com.fotolapor.poc.report.data.QUICK_PHOTO_ID
import com.fotolapor.poc.report.data.forCamera
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One camera-first shell with a shared report list and direct report tools. */
@Composable
internal fun FotoLaporBetaHome(
    viewModel: ReportHomeViewModel,
    lifecycleOwner: LifecycleOwner,
    templateStoreDirectory: File,
    onLaunchPdfDestination: (String, String, Intent) -> Unit,
    reportWorkspace: @Composable (String?, ReportTool?, () -> Unit, ReportSettingsLinks) -> Unit,
) {
    val ctx = LocalContext.current
    val photos = viewModel.photoRepository
    val autoRepository = viewModel.autoLapor
    val autoState by autoRepository.state.collectAsState(initial = null)
    var profileOpen by rememberSaveable { mutableStateOf(false) }
    var settingsDesigner by rememberSaveable { mutableStateOf(false) }
    var creatingReport by rememberSaveable { mutableStateOf(false) }
    var reviewId by rememberSaveable { mutableStateOf<String?>(null) }
    var tab by rememberSaveable { mutableStateOf(BetaTab.CAMERA) }
    // Distinguish no choice, explicit private gallery, and a *specific* draft. Never follow
    // an arbitrary active slot after rotation, a tab round trip, backup or another writer.
    var cameraTarget by rememberSaveable { mutableStateOf<String?>(null) }
    var reportTool by rememberSaveable { mutableStateOf<ReportTool?>(null) }
    var workspaceReport by rememberSaveable { mutableStateOf<String?>(null) }
    var previewId by rememberSaveable { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var selectionSession by rememberSaveable { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var cameraBusy by remember { mutableStateOf(false) }
    var gallery by remember { mutableStateOf<List<PhotoEntity>>(emptyList()) }
    var galleryReportTargets by remember { mutableStateOf<List<ReportDraft>>(emptyList()) }
    var reports by remember { mutableStateOf<List<ReportDraft>>(emptyList()) }
    var galleryLoading by remember { mutableStateOf(true) }
    var reportsLoading by remember { mutableStateOf(true) }
    var galleryReadError by remember { mutableStateOf<String?>(null) }
    var reportReadError by remember { mutableStateOf<String?>(null) }
    var galleryActionMessage by rememberSaveable { mutableStateOf<String?>(null) }
    var failedImportUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var pdfQuality by remember { mutableStateOf(PdfImageQuality.STANDARD) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        try {
            pdfQuality = withContext(Dispatchers.IO) {
                AppSettingsStore(ctx.applicationContext).pdfImageQuality()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Keep the same bounded standard quality used by the legacy workspace.
        }
    }
    LaunchedEffect(tab, refresh, previewId, (reportTool != null || workspaceReport != null)) {
        if (previewId != null || (reportTool != null || workspaceReport != null)) return@LaunchedEffect
        when (tab) {
            BetaTab.PHOTOS -> {
                galleryLoading = true
                galleryReadError = null
                try {
                    gallery = withContext(Dispatchers.IO) { photos.galleryPhotos() }
                    galleryReportTargets = withContext(Dispatchers.IO) { viewModel.repository.allReports() }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    galleryReadError = "Daftar foto belum bisa dibuka. Coba lagi."
                } finally {
                    galleryLoading = false
                }
            }
            BetaTab.REPORTS -> {
                reportsLoading = true
                reportReadError = null
                try {
                    reports = withContext(Dispatchers.IO) { viewModel.repository.allReports() }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    reportReadError = "Daftar laporan belum bisa dibuka. Coba lagi."
                } finally {
                    reportsLoading = false
                }
            }
            BetaTab.CAMERA -> Unit
        }
    }

    fun importSelection(incoming: List<Uri>) {
        if (incoming.isEmpty() || busy) return
        val selected = incoming.distinct()
        failedImportUris = emptyList()
        if (selected.size > 50) {
            galleryActionMessage = "0 ditambahkan, 0 gagal, ${selected.size} belum diproses. Pilih ulang maksimal 50 foto."
            return
        }
        busy = true
        galleryActionMessage = "0 ditambahkan, 0 gagal, ${selected.size} tersisa."
        scope.launch {
            var accepted = 0
            val failed = mutableListOf<Uri>()
            try {
                photos.quickPhotoDraft()
                selected.forEachIndexed { index, uri ->
                    try {
                        photos.importPickedPhoto(QUICK_PHOTO_ID, uri, ctx.contentResolver)
                        accepted++
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        failed += uri
                    }
                    galleryActionMessage =
                        "$accepted ditambahkan, ${failed.size} gagal, ${selected.size - index - 1} tersisa."
                }
                // Do not retain user URIs beyond this activity or retry a file already imported.
                failedImportUris = failed.toList()
                if (failed.isNotEmpty()) galleryActionMessage = galleryActionMessage.orEmpty() +
                    " Ulangi yang gagal atau pilih ulang dari perangkat."
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failedImportUris = selected.toList()
                galleryActionMessage = "Impor belum dimulai. 0 ditambahkan, 0 gagal, ${selected.size} tersisa."
            } finally {
                refresh++
                busy = false
            }
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(50)) {
        importSelection(it)
    }

    val auto = autoState
    fun sessionStatus(id: String): String? = when (id) {
        auto?.active?.report?.id -> "Aktif"
        in auto?.pausedReportIds.orEmpty() -> "Dijeda"
        in auto?.finishedReportIds.orEmpty() -> "Selesai"
        else -> null
    }
    fun isSession(report: ReportDraft) = report.isSessionSnapshot() || sessionStatus(report.id) != null
    // Keep the settings destination so closing an editor returns to its caller.
    if (profileOpen) {
        BackHandler { profileOpen = false; refresh++ }
        if (auto != null && auto.failure == null) {
            AutoLaporProfile(repository = autoRepository, state = auto,
                onBack = { profileOpen = false; refresh++ },
            )
        } else {
            AutoLaporLoading(failure = auto?.failure, onRetry = { autoRepository.retry() })
        }
        return
    }
    if (settingsDesigner) {
        val closeDesigner = { settingsDesigner = false }
        BackHandler(onBack = closeDesigner)
        if (auto != null && auto.failure == null) {
            QuickPhotoCameraScreen(
                photoRepository = photos, lifecycleOwner = lifecycleOwner,
                onBack = closeDesigner, onOpenGallery = closeDesigner,
                stampContext = auto.profile.forCamera(), designerOnly = true,
            )
        } else {
            AutoLaporLoading(failure = auto?.failure, onRetry = { autoRepository.retry() })
        }
        return
    }
    if (reportTool != null || workspaceReport != null) {
        val closeWorkspace = {
            reportTool = null
            workspaceReport = null
            tab = BetaTab.REPORTS
            refresh++
            Unit
        }
        BackHandler(onBack = closeWorkspace)
        reportWorkspace(workspaceReport, reportTool, closeWorkspace, ReportSettingsLinks(
            openProfile = { profileOpen = true },
            openWatermark = { settingsDesigner = true },
            qualityChanged = { pdfQuality = it },
            sessionStatus = ::sessionStatus,
            openSession = { id -> closeWorkspace(); reviewId = id },
            backup = {
                AutoLaporBackupActions(database = viewModel.backupDatabase, onRestored = {
                    cameraTarget = null
                    autoRepository.retry()
                    closeWorkspace()
                })
            },
        ))
        return
    }
    previewId?.let { reportId ->
        val closePreview = {
            previewId = null
            if (reviewId == null) tab = BetaTab.REPORTS
            refresh++
            Unit
        }
        BackHandler(onBack = closePreview)
        ReportPreviewScreen(
            reportId = reportId,
            defaultPdfImageQuality = pdfQuality,
            reportRepository = viewModel.repository,
            photoRepository = photos,
            databaseName = viewModel.databaseName,
            templateStoreDirectory = templateStoreDirectory,
            destinationPickerResult = viewModel.productPdfDestinationPickerResult,
            onDestinationPickerResultConsumed = viewModel::consumeProductPdfDestinationPickerResult,
            onLaunchProductPdfDestination = onLaunchPdfDestination,
            shareOnDemand = true,
            onBack = closePreview,
        )
        return
    }

    reviewId?.let { reportId ->
        val backToReports = { reviewId = null; tab = BetaTab.REPORTS; refresh++; Unit }
        BackHandler(onBack = backToReports)
        if (auto != null && auto.failure == null) {
            AutoLaporReview(
                repository = autoRepository, state = auto, reportId = reportId,
                photoRepository = photos, onBack = backToReports,
                onCamera = { cameraTarget = reportId; reviewId = null; tab = BetaTab.CAMERA; refresh++ },
                onPreview = { previewId = it },
            )
        } else {
            AutoLaporLoading(failure = auto?.failure, onRetry = { autoRepository.retry() })
        }
        return
    }
    if (creatingReport) {
        val actions = rememberAutoActions()
        if (auto != null && auto.failure == null) {
            AutoStartSheet(
                repository = autoRepository, state = auto, actions = actions,
                close = { creatingReport = false },
                onCreated = { id ->
                    creatingReport = false
                    cameraTarget = id
                    tab = BetaTab.CAMERA
                    refresh++
                },
            )
        } else {
            BackHandler { creatingReport = false }
            AutoLaporLoading(failure = auto?.failure, onRetry = { autoRepository.retry() })
            return
        }
    }
    BackHandler(enabled = tab != BetaTab.CAMERA || busy) {
        if (!busy) tab = BetaTab.CAMERA
    }
    BackHandler(enabled = tab == BetaTab.CAMERA && cameraTarget != null) {
        if (!busy && !cameraBusy) cameraTarget = null
    }
    BetaShell(tab = tab, onSelect = { if (!busy && !cameraBusy) tab = it }, navigationEnabled = !busy && !cameraBusy) {
        when (tab) {
            BetaTab.CAMERA -> {
                if (auto == null || auto.failure != null) {
                    AutoLaporLoading(failure = auto?.failure, onRetry = { autoRepository.retry() })
                } else {
                    val selected = cameraTarget
                    val session = auto.active?.takeIf { it.report.id == selected && !it.completed }
                    when {
                        selected == null -> CameraDestination(
                            autoRepository, auto, onBusyChanged = { cameraBusy = it },
                        ) { id -> cameraTarget = id }
                        selected != QUICK_PHOTO_ID && session == null -> {
                            // Room's invalidation can arrive after a successful start/resume. Do not
                            // mount the previous camera or route a photo elsewhere while waiting.
                            LaunchedEffect(selected, auto.active?.report?.id) {
                                val latest = autoRepository.state.first()
                                if (cameraTarget == selected && latest.failure == null &&
                                    latest.active?.report?.id != selected
                                ) cameraTarget = null
                                else autoRepository.retry()
                            }
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }
                        else -> QuickPhotoCameraScreen(
                            photoRepository = photos,
                            lifecycleOwner = lifecycleOwner,
                            onBack = { if (!cameraBusy) cameraTarget = null },
                            onOpenGallery = { if (!cameraBusy) tab = BetaTab.PHOTOS },
                            onPhotoSaved = { refresh++ },
                            onBusyChanged = { cameraBusy = it },
                            sessionReport = session?.report,
                            sessionStageId = session?.stageId,
                            stampContext = if (session == null) auto.profile.forCamera() else auto.cameraStampContext(),
                            sessionBar = { capturing, stageChanged ->
                                if (session != null) AutoLaporBar(
                                    repository = autoRepository, state = auto, busy = capturing || cameraBusy || busy,
                                    onReview = { if (!cameraBusy) reviewId = it },
                                    onStageChanging = stageChanged,
                                )
                            },
                        )
                    }
                }
            }
            BetaTab.PHOTOS -> BetaPhotoGallery(
                photos = gallery,
                photoRepository = photos,
                onImport = {
                    if (!busy) {
                        try {
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        } catch (_: Exception) {
                            galleryActionMessage = "Pemilih foto tidak tersedia."
                        }
                    }
                },
                onCamera = { tab = BetaTab.CAMERA },
                onShare = { photo ->
                    if (!busy) {
                        busy = true
                        galleryActionMessage = null
                        scope.launch {
                            try {
                                shareBetaPhotos(ctx, photos, listOf(photo))
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                galleryActionMessage = "Foto belum bisa dibagikan. Periksa foto dan coba lagi."
                            } finally {
                                busy = false
                            }
                        }
                    }
                },
                onShareMany = { selected ->
                    if (!busy) {
                        busy = true
                        galleryActionMessage = null
                        scope.launch {
                            try {
                                shareBetaPhotos(ctx, photos, selected)
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                galleryActionMessage = "Foto pilihan belum bisa dibagikan. Tidak ada yang dikirim."
                            } finally {
                                busy = false
                            }
                        }
                    }
                },
                database = viewModel.backupDatabase,
                activeStages = auto?.active?.stages.orEmpty(),
                activeStageLabel = auto?.active?.let { "${it.report.title} · ${it.stageLabel}" },
                onAddToSession = auto?.active?.let { session ->
                    { selected: List<GallerySelection> ->
                        if (!busy) {
                            busy = true
                            galleryActionMessage = null
                            scope.launch {
                                try {
                                    autoRepository.attach(session.report.id, session.stageId, selected)
                                    selectionSession++
                                    refresh++
                                    galleryActionMessage = "Foto dimasukkan ke sesi aktif."
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    galleryActionMessage = "Foto belum dimasukkan. Pilihan tetap aman."
                                } finally {
                                    busy = false
                                }
                            }
                        }
                    }
                },
                // During a cold start or failed session read, an automatic report must
                // not slip into the legacy picker and bypass stage/revision checks.
                reports = galleryReportTargets.filterNot(::isSession),
                onAttachToReport = { id, selected ->
                    if (!busy) {
                        busy = true
                        galleryActionMessage = null
                        scope.launch {
                            try {
                                photos.attachGalleryPhotos(id, selected)
                                selectionSession++
                                refresh++
                                galleryActionMessage = "Foto dimasukkan ke laporan."
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (_: Exception) {
                                galleryActionMessage = "Foto belum dimasukkan. Pilihan tetap aman."
                            } finally {
                                busy = false
                            }
                        }
                    }
                },
                reportRepository = autoRepository,
                reportState = auto,
                onCreateProfessionalReport = { request ->
                    check(!busy && !request.selections.isNullOrEmpty()) { "Pilih kembali foto untuk laporan." }
                    busy = true
                    galleryActionMessage = null
                    try {
                        val id = autoRepository.createReport(request)
                        selectionSession++
                        reviewId = id
                        previewId = id
                    } finally {
                        busy = false
                    }
                },
                busy = busy,
                message = galleryActionMessage ?: galleryReadError,
                session = selectionSession,
                loading = galleryLoading,
                onRetry = { refresh++ },
                onRetryImport = if (failedImportUris.isEmpty()) null else ({ importSelection(failedImportUris) }),
            )
            BetaTab.REPORTS -> BetaReports(
                reports = reports,
                onOpenReport = { id ->
                    if (sessionStatus(id) != null || reports.any { it.id == id && it.isSessionSnapshot() }) reviewId = id
                    else workspaceReport = id
                },
                onChoosePhotos = { tab = BetaTab.PHOTOS },
                onOpenProjects = { reportTool = ReportTool.PROJECTS },
                onNewReport = { creatingReport = true },
                onOpenSettings = { reportTool = ReportTool.SETTINGS },
                onOpenProfile = { profileOpen = true },
                activeReportId = auto?.active?.report?.id,
                pausedReportIds = auto?.pausedReportIds.orEmpty(),
                completedReportIds = auto?.finishedReportIds.orEmpty(),
                loading = reportsLoading,
                message = reportReadError ?: auto?.failure,
                onRetry = { autoRepository.retry(); refresh++ },
                busy = busy,
                onLoadingSessions = auto == null,
            )
        }
    }
}

@Composable
private fun AutoLaporLoading(failure: String?, onRetry: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
        if (failure == null) CircularProgressIndicator()
        else BetaNotice(failure, onRetry)
    }
}

private suspend fun shareBetaPhotos(
    context: Context, repository: PhotoRepository, photos: List<PhotoEntity>,
) {
    check(photos.size in 1..50 && photos.distinctBy { it.id }.size == photos.size)
    // Build every checked derivative before granting readers access. No partial chooser.
    val uris = ArrayList<Uri>(photos.size)
    for (photo in photos) uris += makeBetaSharePhoto(context, repository, photo)
    val first = uris.first()
    val payload = ClipData.newRawUri("FotoLapor", first)
    for (uri in uris.drop(1)) payload.addItem(ClipData.Item(uri))
    val intent = Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).apply {
        type = "image/jpeg"
        if (uris.size == 1) putExtra(Intent.EXTRA_STREAM, first)
        else putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        clipData = payload
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, if (uris.size == 1) "Bagikan foto" else "Bagikan foto pilihan"))
}

/** Only immutable/verified or redacted derivatives, never originals or arbitrary files. */
private suspend fun makeBetaSharePhoto(
    context: Context,
    repository: PhotoRepository,
    photo: PhotoEntity,
): Uri = withContext(Dispatchers.IO) {
    val dir = File(context.cacheDir, "verified-photo-share")
    check(dir.isDirectory || dir.mkdirs())
    val cutoff = System.currentTimeMillis() - TimeUnit.HOURS.toMillis(24)
    dir.listFiles()?.filter { it.isFile && it.name.startsWith("FotoLapor-") && it.lastModified() < cutoff }
        ?.forEach { it.delete() }
    val scratch = File.createTempFile("photo-stage-", ".jpg", context.cacheDir)
    var created: File? = null
    try {
        repository.sealSharingPhoto(photo, scratch) { verified ->
            val file = File.createTempFile("FotoLapor-", ".jpg", dir)
            created = file
            verified.copyTo(file, overwrite = true)
            check(file.length() > 0 && file.length() == verified.length())
        }
        FileProvider.getUriForFile(
            context, context.packageName + ".product-pdf-share", checkNotNull(created),
        )
    } catch (failure: Exception) {
        created?.delete()
        throw failure
    } finally {
        scratch.delete()
    }
}
