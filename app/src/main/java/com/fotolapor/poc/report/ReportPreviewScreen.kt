package com.fotolapor.poc.report
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.app.Activity
import android.content.Intent
import android.view.View
import android.view.ViewTreeObserver

import android.graphics.Bitmap
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fotolapor.poc.TemplatePagePreviewRenderer
import com.fotolapor.poc.TemplateImageRenderer
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.PhotoPlacementJson
import com.fotolapor.poc.report.data.PhotoRepository
import com.fotolapor.poc.report.data.ReportRepository
import com.fotolapor.poc.report.data.loadPinnedReportFields
import com.fotolapor.poc.report.data.ReportDraft
import com.fotolapor.poc.pdf.PdfExportResult
import com.fotolapor.poc.template.TemplateDocumentStore
import com.fotolapor.poc.template.TemplateStoreException
import java.io.IOException
import java.io.File
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

private sealed interface PreviewLoadState {
    data object Loading : PreviewLoadState
    data class Ready(
        val report: ReportDraft,
        val compilation: ReportPreviewCompilation,
        val orderedPhotos: List<PhotoEntity>,
    ) : PreviewLoadState
    data class Blocking(val message: String) : PreviewLoadState
}

private data class PendingProductPdfExport(
    val report: ReportDraft,
    val compilation: ReportPreviewCompilation,
    val orderedPhotos: List<PhotoEntity>,
    val acceptedWarningIds: List<String>,
    val maxImageEdgePixels: Int,
)

private data class LoadedPreviewPage(
    val pageIndex: Int,
    val bitmaps: Map<String, Bitmap>,
)

internal enum class PreviewPrimaryActionKind {
    CREATE_PDF,
    RELOAD_PREVIEW,
    OPEN_WARNINGS,
    CREATE_AND_SHARE_PDF,
    SHARE_PDF,
    NONE,
}

internal data class PreviewPrimaryState(
    val label: String,
    val enabled: Boolean,
    val kind: PreviewPrimaryActionKind,
)

/** Save remains a separate action. Sharing never requires a public copy. */
internal fun resolvePreviewPrimaryAction(
    pointerLoaded: Boolean,
    pageReady: Boolean,
    pageLoadFailed: Boolean,
    pendingWarningCount: Int,
    verifiedPdfPresent: Boolean,
    exportActive: Boolean,
    exportStale: Boolean,
    destinationStatus: ProductPdfDestinationStatus?,
    destinationInProgress: Boolean,
    shareOnDemand: Boolean = false,
    sharing: Boolean = false,
): PreviewPrimaryState = when {
    sharing -> PreviewPrimaryState("Menyiapkan PDF…", false, PreviewPrimaryActionKind.NONE)
    destinationInProgress || destinationStatus == ProductPdfDestinationStatus.COPYING ->
        PreviewPrimaryState("Menyimpan…", false, PreviewPrimaryActionKind.NONE)
    exportStale -> PreviewPrimaryState("Muat ulang preview", true, PreviewPrimaryActionKind.RELOAD_PREVIEW)
    exportActive -> PreviewPrimaryState("Membuat PDF…", false, PreviewPrimaryActionKind.NONE)
    !pointerLoaded -> PreviewPrimaryState("Memuat…", false, PreviewPrimaryActionKind.NONE)
    pageLoadFailed -> PreviewPrimaryState("Buat PDF", false, PreviewPrimaryActionKind.NONE)
    verifiedPdfPresent -> PreviewPrimaryState("Bagikan PDF", true, PreviewPrimaryActionKind.SHARE_PDF)
    pendingWarningCount > 0 ->
        PreviewPrimaryState("Periksa peringatan", true, PreviewPrimaryActionKind.OPEN_WARNINGS)
    !pageReady -> PreviewPrimaryState("Memuat…", false, PreviewPrimaryActionKind.NONE)
    shareOnDemand -> PreviewPrimaryState("Bagikan PDF", true, PreviewPrimaryActionKind.CREATE_AND_SHARE_PDF)
    else -> PreviewPrimaryState("Buat PDF", true, PreviewPrimaryActionKind.CREATE_PDF)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReportPreviewScreen(
    reportId: String,
    defaultPdfImageQuality: PdfImageQuality,
    reportRepository: ReportRepository,
    photoRepository: PhotoRepository,
    databaseName: String,
    templateStoreDirectory: File,
    destinationPickerResult: ProductPdfDestinationPickerResult?,
    onDestinationPickerResultConsumed: (sequence: Long) -> Unit,
    onLaunchProductPdfDestination: (reportId: String, jobId: String, intent: Intent) -> Unit,
    shareOnDemand: Boolean = false,
    onBack: () -> Unit,
) {
    var refreshToken by rememberSaveable(reportId) { mutableIntStateOf(0) }
    var pageIndex by rememberSaveable(reportId) { mutableIntStateOf(0) }
    var zoom by rememberSaveable(reportId) { mutableStateOf(1f) }
    var fullScreenPreview by rememberSaveable(reportId) { mutableStateOf(false) }
    var state by remember(reportId) { mutableStateOf<PreviewLoadState>(PreviewLoadState.Loading) }
    var loadedPage by remember { mutableStateOf<LoadedPreviewPage?>(null) }
    var pageLoadError by remember { mutableStateOf<String?>(null) }
    var pageImageRetry by remember { mutableIntStateOf(0) }
    var templatePreviewImages by remember(reportId) { mutableStateOf<Map<String, Bitmap>>(emptyMap()) }
    var templatePreviewImageError by remember(reportId) { mutableStateOf<String?>(null) }
    var pointerRefresh by rememberSaveable(reportId) { mutableIntStateOf(0) }
    var latestPointer by remember(reportId) { mutableStateOf<ProductPdfExportJobPointer?>(null) }
    var pointerLoaded by remember(reportId) { mutableStateOf(false) }
    var pointerLoadError by remember(reportId) { mutableStateOf<String?>(null) }
    var workInfo by remember(reportId) { mutableStateOf<WorkInfo?>(null) }
    var verifiedPdf by remember(reportId) { mutableStateOf<PdfExportResult?>(null) }
    var outputVerificationError by remember(reportId) { mutableStateOf<String?>(null) }
    var exportActionError by remember(reportId) { mutableStateOf<String?>(null) }
    var exportActionIsStale by remember(reportId) { mutableStateOf(false) }
    var destinationRecord by remember(reportId) { mutableStateOf<ProductPdfDestinationRecord?>(null) }
    var destinationActionError by remember(reportId) { mutableStateOf<String?>(null) }
    var destinationActionInProgress by remember(reportId) { mutableStateOf(false) }
    // Never restore a request to open another app after navigation, process death or rotation.
    var sharing by remember(reportId) { mutableStateOf(false) }
    var shareError by remember(reportId, refreshToken) { mutableStateOf<String?>(null) }
    val previewView = LocalView.current
    val exportScope = rememberCoroutineScope()
    val evidenceContext = LocalContext.current.applicationContext
    var evidencePackageMessage by remember(reportId) { mutableStateOf<String?>(null) }
    var evidenceAttemptId by rememberSaveable(reportId) { mutableStateOf<String?>(null) }
    val evidencePackageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri ->
        val requestedAttempt = evidenceAttemptId
        evidenceAttemptId = null
        if (uri != null && requestedAttempt != null) {
            exportScope.launch {
                evidencePackageMessage = "Menyiapkan paket bukti."
                evidencePackageMessage = try {
                    withContext(Dispatchers.IO) {
                        val tempZip = File.createTempFile("evidence-", ".zip", evidenceContext.cacheDir)
                        try {
                            val proof = photoRepository.exportEvidencePackage(
                                evidenceContext, reportId, tempZip, requestedAttempt,
                            )
                            currentCoroutineContext().ensureActive()
                            checkNotNull(evidenceContext.contentResolver.openOutputStream(uri, "wt")).use { output ->
                                val written = tempZip.inputStream().use { it.copyTo(output) }
                                check(written == tempZip.length())
                            }
                            "Paket bukti tersimpan. Sidik jari penanda tangan: " + proof.signerFingerprint
                        } finally {
                            tempZip.delete()
                        }
                    }
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    "Paket bukti gagal dibuat: ${failure.message ?: "coba lagi"}"
                }
            }
        }
    }
    fun requestEvidencePackage() {
        val pointer = latestPointer ?: return
        if (verifiedPdf == null || workInfo?.state != WorkInfo.State.SUCCEEDED || evidenceAttemptId != null) return
        evidenceAttemptId = pointer.attemptId
        evidencePackageMessage = null
        exportScope.launch {
            try {
                val problem = photoRepository.evidencePackageBlocker(reportId)
                if (problem != null) {
                    evidencePackageMessage = problem
                    evidenceAttemptId = null
                } else {
                    // Do not ask SAF to create an empty file for a known blocked proof.
                    photoRepository.currentProductPdf(evidenceContext, reportId, pointer.attemptId)
                    evidencePackageLauncher.launch("FotoLapor-${reportId.take(8)}-bukti.zip")
                }
            } catch (cancelled: CancellationException) {
                evidenceAttemptId = null
                throw cancelled
            } catch (_: Exception) {
                evidenceAttemptId = null
                evidencePackageMessage = "PDF atau lokasi tidak tersedia. Periksa laporan lalu coba lagi."
            }
        }
    }
    val uiContext = LocalContext.current
    val appContext = uiContext.applicationContext
    val jobStore = remember(appContext) {
        ProductPdfExportJobStore(File(appContext.filesDir, "product-pdf-jobs"))
    }
    val templateStore = remember(templateStoreDirectory) {
        TemplateDocumentStore(templateStoreDirectory)
    }
    val exportCoordinator = remember(appContext, databaseName, jobStore, templateStoreDirectory) {
        ProductPdfExportCoordinator(
            context = appContext,
            store = jobStore,
            databaseName = databaseName,
            templateStoreDirectoryName = templateStoreDirectory.name,
        )
    }
    val workManager = remember(appContext) { WorkManager.getInstance(appContext) }
    val productPdfExporter = remember(appContext, reportRepository, photoRepository) {
        ProductPdfExporter(appContext, reportRepository, photoRepository)
    }
    val destinationCoordinator = remember(appContext) {
        ProductPdfDestinationCoordinator(context = appContext, databaseName = databaseName)
    }
    LaunchedEffect(destinationPickerResult?.sequence, reportId) {
        val result = destinationPickerResult ?: return@LaunchedEffect
        destinationActionInProgress = true
        destinationActionError = null
        try {
            val request = result.request
            if (request == null || request.reportId != reportId) {
                destinationActionError =
                    "Hasil pemilihan lokasi tidak dapat dipulihkan. PDF privat tetap tersimpan; pilih lokasi baru."
                return@LaunchedEffect
            }
            val awaiting = destinationCoordinator.loadAndRecover(request.reportId, request.jobId)
            if (awaiting == null || awaiting.reportId != request.reportId ||
                awaiting.jobId != request.jobId ||
                awaiting.status != ProductPdfDestinationStatus.AWAITING_DESTINATION
            ) {
                destinationRecord = awaiting
                destinationActionError =
                    "Status pemilihan lokasi tidak dapat dipulihkan. PDF privat tetap tersimpan; pilih lokasi baru."
            } else {
                destinationRecord = awaiting
                when (result.resultCode) {
                    Activity.RESULT_CANCELED -> Unit
                    Activity.RESULT_OK -> {
                        // The user may have returned to a changed report or job.
                        val pointer = withContext(Dispatchers.IO) { jobStore.loadPointer(reportId) }
                        check(pointer != null && pointer.jobId == awaiting.jobId)
                        val active = photoRepository.currentProductPdf(appContext, reportId, pointer.attemptId)
                        check(active.sha256 == awaiting.pdfSha256)
                        val saved = destinationCoordinator.acceptDestination(
                            record = awaiting,
                            uri = result.uri,
                            resultFlags = result.flags,
                        )
                        destinationRecord = saved
                        destinationActionError =
                            if (saved.status == ProductPdfDestinationStatus.DESTINATION_PERMISSION_REQUIRED) {
                                "Akses tujuan tidak tersedia. Pilih lokasi baru; PDF privat tetap tersimpan."
                            } else {
                                null
                            }
                    }
                    else -> destinationActionError =
                        "Hasil pemilihan lokasi tidak dikenali. PDF privat tetap tersimpan; pilih lokasi baru."
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            destinationActionError =
                "PDF privat tetap tersimpan. Status tujuan tidak dapat dipulihkan; pilih lokasi baru untuk mencoba lagi."
        } finally {
            onDestinationPickerResultConsumed(result.sequence)
            destinationActionInProgress = false
        }
    }
    LaunchedEffect(reportId, pointerRefresh) {
        pointerLoaded = false
        pointerLoadError = null
        latestPointer = null
        workInfo = null
        verifiedPdf = null
        outputVerificationError = null
        try {
            latestPointer = withContext(Dispatchers.IO) { jobStore.loadPointer(reportId) }
        } catch (_: Exception) {
            pointerLoadError = "Status ekspor tersimpan tidak dapat dibaca. Data laporan tetap aman."
        } finally {
            pointerLoaded = true
        }
    }
    LaunchedEffect(reportId, latestPointer?.jobId) {
        destinationRecord = null
        destinationActionError = null
        val jobId = latestPointer?.jobId ?: return@LaunchedEffect
        try {
            destinationRecord = destinationCoordinator.loadAndRecover(reportId, jobId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            destinationActionError = "Status penyimpanan PDF tidak dapat dibaca. PDF sumber tetap aman."
        }
    }

    LaunchedEffect(latestPointer?.attemptId) {
        val pointer = latestPointer
        workInfo = null
        verifiedPdf = null
        outputVerificationError = null
        if (pointer != null) {
            val tag = ProductPdfExportCoordinator.attemptTag(pointer.attemptId)
            try {
                workManager.getWorkInfosByTagFlow(tag)
                    .takeWhile { infos ->
                        val info = infos.firstOrNull()
                        workInfo = info
                        info == null || !info.state.isFinished
                    }
                    .collect { }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                pointerLoadError = "Status pekerjaan ekspor tidak dapat dibaca. Muat ulang status."
            }
        }
    }
    LaunchedEffect(destinationRecord?.jobId, destinationRecord?.status) {
        val record = destinationRecord ?: return@LaunchedEffect
        if (record.status != ProductPdfDestinationStatus.COPYING) return@LaunchedEffect
        try {
            workManager.getWorkInfosByTagFlow(
                ProductPdfDestinationCoordinator.copyTag(record.jobId),
            ).takeWhile { infos ->
                val info = infos.firstOrNull()
                info == null || !info.state.isFinished
            }.collect { }
            destinationRecord = destinationCoordinator.loadAndRecover(record.reportId, record.jobId)
            if (destinationRecord?.status == ProductPdfDestinationStatus.DESTINATION_PERMISSION_REQUIRED) {
                destinationActionError =
                    "Penyimpanan gagal atau akses tujuan hilang. Pilih lokasi baru; PDF privat tetap tersimpan."
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            destinationActionError = "Status penyimpanan PDF belum dapat dipastikan. Periksa dan coba lagi."
        }
    }

    LaunchedEffect(workInfo?.id, workInfo?.state, latestPointer?.attemptId, refreshToken) {
        val info = workInfo
        val pointer = latestPointer
        verifiedPdf = null
        outputVerificationError = null
        if (info?.state != WorkInfo.State.SUCCEEDED || pointer == null) return@LaunchedEffect
        try {
            verifiedPdf = photoRepository.currentProductPdf(appContext, reportId, pointer.attemptId).pdf
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            outputVerificationError = "PDF tidak tersedia atau laporan berubah. Buat ulang dari pratinjau saat ini."
        }
    }

    suspend fun queueExport(request: PendingProductPdfExport): ProductPdfExportJobPointer {
        productPdfExporter.validateCurrentRevision(request.compilation, request.orderedPhotos)
        val pointer = exportCoordinator.startNew(
            report = request.report,
            compilation = request.compilation,
            orderedPhotoSources = request.orderedPhotos,
            acceptedWarningIds = request.acceptedWarningIds,
            maxImageEdgePixels = request.maxImageEdgePixels,
        )
        verifiedPdf = null
        latestPointer = pointer
        pointerLoaded = true
        return pointer
    }

    fun submitProductPdfExport(request: PendingProductPdfExport) {
        if (sharing || destinationActionInProgress) return
        shareError = null
        exportActionError = null
        exportActionIsStale = false
        exportScope.launch {
            try {
                queueExport(request)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: StaleProductPreviewException) {
                exportActionError = "Data laporan berubah sejak preview dimuat. Muat ulang sebelum mengekspor."
                exportActionIsStale = true
            } catch (_: IOException) {
                exportActionError = "Snapshot ekspor belum tersimpan. Periksa ruang penyimpanan lalu coba lagi."
            } catch (failure: Exception) {
                exportActionError = "Ekspor belum dapat dijadwalkan. Data laporan dan foto asli tetap tersimpan."
            }
        }
    }

    // One explicit tap owns exactly one attempt. A failed/cancelled job never falls back
    // to an older successful PDF, and a later WorkManager observer cannot open a chooser.
    fun shareProductPdf(fresh: PendingProductPdfExport? = null, sourceWindow: View = previewView) {
        if (sharing || destinationActionInProgress) return
        val preview = (state as? PreviewLoadState.Ready) ?: return
        val attempt = latestPointer
        // Compose Dialog uses a different window: the activity deliberately loses focus.
        // Bind the gesture to its actual view. Neither a closed dialog nor a resumed
        // activity can inherit a share requested by a different foreground window.
        val fromDialog = sourceWindow !== previewView
        if (fullScreenPreview != fromDialog || !sourceWindow.isAttachedToWindow ||
            !sourceWindow.hasWindowFocus()
        ) return
        sharing = true
        shareError = null
        exportActionError = null
        exportScope.launch {
            val tree = sourceWindow.viewTreeObserver
            var lostFocus = false
            val watchFocus = ViewTreeObserver.OnWindowFocusChangeListener { focused ->
                if (!focused) lostFocus = true
            }
            tree.addOnWindowFocusChangeListener(watchFocus)
            try {
                val pointer = if (fresh != null) {
                    val queued = queueExport(fresh)
                    val finished = withTimeoutOrNull(180_000L) {
                        workManager.getWorkInfosByTagFlow(
                            ProductPdfExportCoordinator.attemptTag(queued.attemptId),
                        ).first { infos -> infos.singleOrNull()?.state?.isFinished == true }.single()
                    }
                    if (finished?.state != WorkInfo.State.SUCCEEDED) {
                        shareError = "PDF terbaru belum siap. Tidak ada yang dibagikan. Coba lagi."
                        return@launch
                    }
                    queued
                } else {
                    checkNotNull(attempt)
                }
                val chooser = verifiedProductPdfChooser(
                    appContext, photoRepository, destinationCoordinator, preview.report, pointer,
                )
                currentCoroutineContext().ensureActive()
                if (latestPointer != pointer || state !== preview || fullScreenPreview != fromDialog ||
                    lostFocus || !sourceWindow.isAttachedToWindow || !sourceWindow.hasWindowFocus()
                ) {
                    shareError = "Pratinjau berubah atau ditutup. Ketuk Bagikan PDF lagi."
                    return@launch
                }
                uiContext.startActivity(chooser)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: android.content.ActivityNotFoundException) {
                shareError = "Menu berbagi tidak tersedia. Simpan PDF atau coba lagi."
            } catch (_: Exception) {
                verifiedPdf = null
                exportActionIsStale = true
                shareError = "PDF terbaru belum bisa diverifikasi. Muat ulang pratinjau lalu coba lagi."
            } finally {
                if (tree.isAlive) tree.removeOnWindowFocusChangeListener(watchFocus)
                sharing = false
            }
        }
    }

    fun retryProductPdfExport(pointer: ProductPdfExportJobPointer) {
        exportActionError = null
        exportActionIsStale = false
        exportScope.launch {
            try {
                latestPointer = exportCoordinator.retry(pointer)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                exportActionError = "Snapshot tersimpan tidak dapat diulang. Periksa penyimpanan lalu muat ulang status."
            }
        }
    }

    fun cancelProductPdfExport(pointer: ProductPdfExportJobPointer) {
        exportActionError = null
        exportScope.launch {
            try {
                exportCoordinator.cancel(pointer)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                exportActionError = "Ekspor belum dapat dibatalkan. Status tetap dipantau."
            }
        }
    }
    fun requestPdfDestination() {
        val pdf = verifiedPdf ?: return
        val pointer = latestPointer ?: return
        if (destinationActionInProgress) return
        destinationActionInProgress = true
        destinationActionError = null
        exportScope.launch {
            try {
                val active = photoRepository.currentProductPdf(appContext, reportId, pointer.attemptId)
                val staged = destinationCoordinator.stageVerifiedPdf(
                    reportId = reportId,
                    jobId = pointer.jobId,
                    source = active.pdf.file,
                    pageCount = pdf.pageCount,
                    byteCount = pdf.byteCount,
                )
                check(staged.pdfSha256 == active.sha256)
                val awaiting = destinationCoordinator.beginDestinationSelection(staged)
                destinationRecord = awaiting
                onLaunchProductPdfDestination(
                    reportId,
                    awaiting.jobId,
                    Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "application/pdf"
                        val report = active.snapshot.report
                        putExtra(Intent.EXTRA_TITLE, reportPdfDisplayName(report.title, report.jobDate))
                    },
                )
            } catch (cancelled: CancellationException) {
                destinationActionInProgress = false
                throw cancelled
            } catch (failure: Exception) {
                android.util.Log.e(
                    "FotoLaporPdfDestination",
                    "Could not prepare or launch the PDF destination picker.",
                    failure,
                )
                destinationActionInProgress = false
                destinationActionError =
                    "PDF terverifikasi belum dapat disiapkan untuk penyimpanan. Foto asli tetap aman."
            }
        }
    }

    LaunchedEffect(reportId, refreshToken) {
        exportActionIsStale = false
        exportActionError = null
        state = PreviewLoadState.Loading
        pageIndex = 0
        loadedPage = null
        pageLoadError = null
        try {
            state = withContext(Dispatchers.IO) {
                val startingReport = reportRepository.report(reportId)
                    ?: return@withContext PreviewLoadState.Blocking("Laporan tidak tersedia. Kembali ke daftar dan pilih laporan lain.")
                val orderedPhotos = photoRepository.photosForReport(reportId)
                val watermarkSettings = photoRepository.loadPhotoWatermarkSettings(reportId)
                val evidenceStates = photoRepository.evidenceStatesForReport(reportId)
                val frozenLines = photoRepository.frozenWatermarkLinesForReport(reportId)
                val preStamped = photoRepository.preStampedPhotoIdsForReport(reportId)
                val placements = try {
                    orderedPhotos.associate { photo ->
                        photo.id to PhotoPlacementJson.decode(photo.layoutPlacementJson)
                    }
                } catch (_: Exception) {
                    return@withContext PreviewLoadState.Blocking("Posisi foto tidak valid. Perbaiki data foto dari detail laporan lalu muat ulang.")
                }
                val latestReport = reportRepository.report(reportId)
                    ?: return@withContext PreviewLoadState.Blocking("Laporan tidak tersedia lagi. Kembali ke daftar laporan.")
                if (startingReport.revision != latestReport.revision) {
                    return@withContext PreviewLoadState.Blocking("Data laporan berubah saat preview dimuat. Muat ulang preview untuk mengambil revisi terbaru.")
                }
                val pinnedFields = try {
                    reportRepository.loadPinnedReportFields(latestReport, templateStore)
                } catch (failure: TemplateStoreException) {
                    return@withContext PreviewLoadState.Blocking(
                        failure.message ?: "Versi template laporan tidak tersedia.",
                    )
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    return@withContext PreviewLoadState.Blocking(
                        "Informasi tambahan laporan tidak cocok dengan revisi template yang dipakai.",
                    )
                }
                val compilation = withContext(Dispatchers.Default) {
                    ReportPreviewCompiler.compile(
                        report = latestReport,
                        orderedPhotos = orderedPhotos,
                        photoWatermarkConfig = watermarkSettings.config,
                        photoPlacements = placements,
                        customTemplate = pinnedFields.customTemplate,
                        reportFieldValues = pinnedFields.values,
                        evidenceStates = evidenceStates,
                        frozenWatermarkLines = frozenLines,
                        preStampedPhotoIds = preStamped,
                    )
                }
                if (compilation.isBlocking) {
                    PreviewLoadState.Blocking(compilation.blockingError.toUserMessage())
                } else {
                    PreviewLoadState.Ready(latestReport, compilation, orderedPhotos)
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            state = PreviewLoadState.Blocking("Data preview belum dapat dibaca. Periksa penyimpanan lokal lalu coba muat ulang.")
        }
    }

    val ready = state as? PreviewLoadState.Ready
    val compilation = ready?.compilation
    val plan = compilation?.plan
    val pages = plan?.pages.orEmpty()
    val currentPage = pages.getOrNull(pageIndex.coerceIn(0, (pages.size - 1).coerceAtLeast(0)))
    val currentPhotoIds = currentPage?.elements
        ?.filterIsInstance<LayoutElement.Photo>()
        ?.map { it.photo.id }
        .orEmpty()
    val currentTemplateImageParts = currentPage?.elements
        ?.filterIsInstance<LayoutElement.Image>()
        ?.map { it.partName }
        .orEmpty()
    // Decode for the measured viewport, not the device width (split screen, insets).
    var viewportWidthPx by remember(reportId) { mutableIntStateOf(0) }
    val previewMaxEdgePixels = (viewportWidthPx * zoom).roundToInt()

    LaunchedEffect(plan, refreshToken, pageImageRetry) {
        templatePreviewImages = emptyMap()
        templatePreviewImageError = null
        val currentPlan = plan ?: return@LaunchedEffect
        val decodedImagesHolder = AtomicReference<Map<String, Bitmap>?>(null)
        try {
            val decodedImages = withContext(Dispatchers.IO) {
                TemplateImageRenderer.decodePreviewImages(currentPlan).also(decodedImagesHolder::set)
            }
            currentCoroutineContext().ensureActive()
            templatePreviewImages = decodedImages
            decodedImagesHolder.compareAndSet(decodedImages, null)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            templatePreviewImageError =
                "Gambar template belum dapat dibaca. File template tetap tersimpan; coba muat ulang halaman."
        } finally {
            decodedImagesHolder.getAndSet(null)?.values?.forEach { bitmap ->
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }
    }

    DisposableEffect(templatePreviewImages) {
        val images = templatePreviewImages.values
        onDispose {
            images.forEach { bitmap ->
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }
    }
    LaunchedEffect(
        compilation?.snapshot?.reportId,
        compilation?.snapshot?.reportRevision,
        refreshToken,
        pageIndex,
        pageImageRetry,
        previewMaxEdgePixels,
    ) {
        val current = currentPage
        val loadedReport = ready
        loadedPage = null
        pageLoadError = null
        if (current == null || loadedReport == null || previewMaxEdgePixels <= 0) return@LaunchedEffect

        val photosById = loadedReport.orderedPhotos.associateBy { it.id }
        val decoded = linkedMapOf<String, Bitmap>()
        var transferred = false
        try {
            withContext(Dispatchers.IO) {
                currentPhotoIds.forEach { photoId ->
                    val photo = photosById[photoId]
                        ?: throw IllegalStateException("Foto preview tidak cocok dengan laporan.")
                    val bitmap = photoRepository.previewBitmap(photo, previewMaxEdgePixels)
                        ?: throw IllegalStateException("Sumber foto tidak tersedia.")
                    decoded[photoId] = bitmap
                }
            }
            loadedPage = LoadedPreviewPage(pageIndex, decoded.toMap())
            transferred = true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            pageLoadError = "Foto halaman ini belum dapat dibaca. File asli tetap dipertahankan; coba muat ulang halaman."
        } finally {
            if (!transferred) decoded.values.forEach { bitmap ->
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }
    }

    DisposableEffect(loadedPage) {
        val bitmaps = loadedPage?.bitmaps.orEmpty().values
        onDispose {
            bitmaps.forEach { bitmap ->
                if (!bitmap.isRecycled) bitmap.recycle()
            }
        }
    }

    val acceptedWarnings = remember(
        compilation?.snapshot?.reportId,
        compilation?.snapshot?.reportRevision,
    ) { mutableStateListOf<String>() }

    var primaryLabel by remember(reportId) { mutableStateOf("Buat PDF") }
    var primaryEnabled by remember(reportId) { mutableStateOf(false) }
    var primaryKind by remember(reportId) { mutableStateOf(PreviewPrimaryActionKind.NONE) }
    var primaryTarget by remember(reportId) { mutableStateOf<((View) -> Unit)?>(null) }
    var warningsOpen by remember(
        compilation?.snapshot?.reportId,
        compilation?.snapshot?.reportRevision,
    ) { mutableStateOf(false) }
    var headerMenuOpen by remember(reportId) { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 8.dp).testTag("report-preview-screen"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                androidx.compose.material3.IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(48.dp).testTag("preview-back"),
                ) {
                    androidx.compose.material3.Icon(
                        androidx.compose.material.icons.Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Kembali",
                    )
                }
                Text(
                    ready?.report?.title?.takeIf { it.isNotBlank() }?.let { "Preview · $it" }
                        ?: "Preview laporan",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                if (currentPage != null) {
                    IconButton(
                        onClick = { fullScreenPreview = true },
                        modifier = Modifier.size(48.dp).testTag("preview-fullscreen"),
                    ) { Icon(Icons.Filled.Search, "Preview layar penuh") }
                }
                Box {
                    androidx.compose.material3.IconButton(
                        onClick = { headerMenuOpen = true },
                        modifier = Modifier.size(48.dp).testTag("preview-more"),
                    ) {
                        androidx.compose.material3.Icon(
                            androidx.compose.material.icons.Icons.Filled.MoreVert,
                            contentDescription = "Tindakan lain",
                        )
                    }
                    androidx.compose.material3.DropdownMenu(
                        expanded = headerMenuOpen,
                        onDismissRequest = { headerMenuOpen = false },
                    ) {
                        val ready = state as? PreviewLoadState.Ready
                        if (ready != null) {
                            androidx.compose.material3.DropdownMenuItem(
                                text = {
                                    Text(
                                        "Template: ${ready.report.templateName} · revisi ${ready.compilation.snapshot.reportRevision}",
                                    )
                                },
                                onClick = { headerMenuOpen = false },
                            )
                        }
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("Muat ulang preview") },
                            onClick = { headerMenuOpen = false; refreshToken++; pageIndex = 0 },
                            modifier = Modifier.testTag("preview-refresh"),
                        )
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("Lihat halaman penuh") },
                            onClick = { headerMenuOpen = false; fullScreenPreview = true },
                            modifier = Modifier.testTag("preview-open-fullscreen"),
                        )
                        androidx.compose.material3.DropdownMenuItem(
                            text = {
                                Text(if (verifiedPdf != null) "Simpan paket bukti (ZIP)" else "Buat PDF dulu untuk paket bukti")
                            },
                            enabled = verifiedPdf != null && evidenceAttemptId == null,
                            onClick = {
                                headerMenuOpen = false
                                requestEvidencePackage()
                            },
                        )
                    }
                }
            }

            Box(
                Modifier.weight(1f).fillMaxWidth()
                    .onSizeChanged { viewportWidthPx = it.width },
            ) {
                Column(
                    modifier = Modifier.fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
            when (val current = state) {
                PreviewLoadState.Loading -> Text(
                    "Memuat susunan laporan dari penyimpanan lokal…",
                    modifier = Modifier.semantics { contentDescription = "Memuat pratinjau laporan" },
                )
                is PreviewLoadState.Blocking -> {
                    Text(current.message, color = MaterialTheme.colorScheme.error)
                    OutlinedButton(
                        onClick = { refreshToken++ },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("preview-retry"),
                    ) { Text("Coba muat ulang preview") }
                }
                is PreviewLoadState.Ready -> {
                    val compiled = current.compilation
                    val activePage = currentPage
                    val totalPages = pages.size
                    val boundedPageIndex = pageIndex.coerceIn(0, (totalPages - 1).coerceAtLeast(0))
                    val pageDescription = activePage?.accessibilityDescription(
                        pageNumber = boundedPageIndex + 1,
                        pageCount = totalPages,
                    ).orEmpty()
                    val templateImagesReady = currentTemplateImageParts.all { it in templatePreviewImages }
                    val pageLoadMessage = pageLoadError ?: templatePreviewImageError
                    val pageReady = loadedPage?.pageIndex == boundedPageIndex &&
                        currentPhotoIds.all { it in loadedPage?.bitmaps.orEmpty() } &&
                        templateImagesReady
                    val exportWarningsAccepted = compiled.warnings.all { it.id in acceptedWarnings }
                    val exportActive = workInfo?.state?.let { !it.isFinished } == true
                    val canExportPdf = pageReady && pageLoadMessage == null && exportWarningsAccepted &&
                        pointerLoaded && !exportActive && !sharing && !destinationActionInProgress

                    var reviewRequested by remember(compiled) { mutableStateOf(false) }
                    if (compiled.warnings.isNotEmpty()) {
                        val pendingWarnings = compiled.warnings.filter { it.id !in acceptedWarnings }
                        val firstPendingId = pendingWarnings.firstOrNull()?.id
                        val warningCard = remember { BringIntoViewRequester() }
                        val warningAction = remember { BringIntoViewRequester() }
                        val warningFocus = remember { FocusRequester() }
                        // Run after expansion, including repeated taps while already expanded.
                        // On a short screen the whole warning may not fit; its action must.
                        if (reviewRequested && warningsOpen && firstPendingId != null) {
                            LaunchedEffect(firstPendingId) {
                                try {
                                    withFrameNanos { } // Newly expanded content must be placed first.
                                    warningCard.bringIntoView()
                                    warningFocus.requestFocus()
                                    warningAction.bringIntoView()
                                } finally {
                                    reviewRequested = false
                                }
                            }
                        }
                        Column(
                            modifier = Modifier.fillMaxWidth()
                                .background(
                                    MaterialTheme.colorScheme.surface,
                                    RoundedCornerShape(12.dp),
                                )
                                .padding(horizontal = 12.dp, vertical = if (warningsOpen) 12.dp else 4.dp)
                                .testTag("preview-warning-summary"),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    if (pendingWarnings.isEmpty()) {
                                        "Semua peringatan sudah ditinjau"
                                    } else {
                                        "${pendingWarnings.size} hal perlu diperiksa"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    onClick = { warningsOpen = !warningsOpen },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                        .testTag("preview-warning-toggle"),
                                ) { Text(if (warningsOpen) "Tutup" else "Lihat") }
                            }
                            if (warningsOpen) {
                                if (pendingWarnings.isNotEmpty()) {
                                    androidx.compose.material3.TextButton(
                                        onClick = { acceptedWarnings.addAll(compiled.warnings.map { it.id }) },
                                        modifier = Modifier.heightIn(min = 48.dp)
                                            .testTag("preview-warning-accept-all"),
                                    ) { Text("Terima semua peringatan") }
                                }
                                compiled.warnings.forEach { warning ->
                                    val accepted = warning.id in acceptedWarnings
                                    val reviewTarget = warning.id == firstPendingId
                                    Column(
                                        modifier = Modifier.fillMaxWidth()
                                            .then(
                                                if (reviewTarget) Modifier.bringIntoViewRequester(warningCard)
                                                else Modifier,
                                            )
                                            .testTag("preview-warning-${warning.id}"),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Text(
                                            warning.message,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        if (accepted) {
                                            Text(
                                                "Sudah diterima untuk revisi ini.",
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.testTag(
                                                    "preview-warning-status-${warning.id}",
                                                ),
                                            )
                                        } else {
                                            TextButton(
                                                onClick = { acceptedWarnings.add(warning.id) },
                                                modifier = Modifier
                                                    .then(
                                                        if (reviewTarget) Modifier
                                                            .bringIntoViewRequester(warningAction)
                                                            .focusRequester(warningFocus)
                                                            .focusProperties { canFocus = true }
                                                        else Modifier,
                                                    )
                                                    .semantics { stateDescription = warning.message }
                                                    .testTag("preview-warning-accept-${warning.id}"),
                                            ) { Text("Terima peringatan") }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    fun currentExport() = PendingProductPdfExport(
                        report = current.report,
                        compilation = compiled,
                        orderedPhotos = current.orderedPhotos,
                        acceptedWarningIds = acceptedWarnings.toList(),
                        maxImageEdgePixels = (compiled.snapshot.autoQuality ?: defaultPdfImageQuality).maxImageEdgePixels,
                    )
                    fun startProductPdfExport() {
                        if (canExportPdf) submitProductPdfExport(currentExport())
                    }
                    val primaryState = resolvePreviewPrimaryAction(
                        pointerLoaded = pointerLoaded,
                        pageReady = pageReady,
                        pageLoadFailed = pageLoadMessage != null,
                        pendingWarningCount = compiled.warnings.count { it.id !in acceptedWarnings },
                        verifiedPdfPresent = verifiedPdf != null,
                        exportActive = exportActive,
                        exportStale = exportActionIsStale,
                        destinationStatus = destinationRecord?.status,
                        destinationInProgress = destinationActionInProgress,
                        shareOnDemand = shareOnDemand,
                        sharing = sharing,
                    )
                    val currentPrimaryAction by androidx.compose.runtime.rememberUpdatedState { sourceWindow: View ->
                        when (primaryState.kind) {
                            PreviewPrimaryActionKind.CREATE_PDF -> startProductPdfExport()
                            PreviewPrimaryActionKind.RELOAD_PREVIEW -> {
                                refreshToken++
                                pageIndex = 0
                            }
                            PreviewPrimaryActionKind.OPEN_WARNINGS -> {
                                warningsOpen = true
                                reviewRequested = true
                            }
                            PreviewPrimaryActionKind.CREATE_AND_SHARE_PDF -> shareProductPdf(currentExport(), sourceWindow)
                            PreviewPrimaryActionKind.SHARE_PDF -> shareProductPdf(sourceWindow = sourceWindow)
                            PreviewPrimaryActionKind.NONE -> Unit
                        }
                    }
                    androidx.compose.runtime.SideEffect {
                        if (primaryLabel != primaryState.label) primaryLabel = primaryState.label
                        if (primaryEnabled != primaryState.enabled) primaryEnabled = primaryState.enabled
                        if (primaryKind != primaryState.kind) primaryKind = primaryState.kind
                        primaryTarget = currentPrimaryAction
                    }

                    when {
                        pageLoadMessage != null -> {
                            Text(requireNotNull(pageLoadMessage), color = MaterialTheme.colorScheme.error)
                            OutlinedButton(
                                onClick = { pageImageRetry++ },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("preview-photo-retry"),
                            ) { Text("Muat ulang halaman") }
                        }
                        !pageReady -> Column(
                            modifier = Modifier.fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(2.dp))
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(2.dp))
                                .padding(horizontal = 16.dp, vertical = 48.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CircularProgressIndicator()
                            Text(
                                "Memuat foto dan gambar template halaman…",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.testTag("preview-page-loading"),
                            )
                        }
                        activePage != null -> {
                            BoxWithConstraints(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center,
                            ) {
                                // A scroll viewport constrains the visible width, not the page.
                                // The canvas keeps its document ratio at every zoom level.
                                val pageWidth = maxWidth * zoom
                                val pan = rememberScrollState()
                                val canPan = zoom > 1f
                                LaunchedEffect(boundedPageIndex, canPan) { pan.scrollTo(0) }
                                Box(
                                    Modifier.testTag("preview-page-pan")
                                        .previewPaper()
                                        .then(if (canPan) Modifier.horizontalScroll(pan) else Modifier),
                                ) {
                                    Canvas(
                                        modifier = Modifier.width(pageWidth)
                                            .aspectRatio(activePage.widthPoints / activePage.heightPoints)
                                            .testTag("preview-page")
                                            .semantics {
                                                contentDescription = pageDescription
                                                role = Role.Image
                                            },
                                    ) {
                                        val scale = minOf(
                                            size.width / activePage.widthPoints,
                                            size.height / activePage.heightPoints,
                                        )
                                        drawIntoCanvas { canvas ->
                                            TemplatePagePreviewRenderer.draw(
                                                canvas = canvas.nativeCanvas,
                                                page = activePage,
                                                scaleX = scale,
                                                scaleY = scale,
                                                previewImages = templatePreviewImages,
                                                photoBitmaps = loadedPage?.bitmaps.orEmpty(),
                                                pageIndex = boundedPageIndex,
                                                pageCount = totalPages.coerceAtLeast(1),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        else -> Text("Halaman preview tidak tersedia.", color = MaterialTheme.colorScheme.error)
                    }
                    // Wrap complete control groups, not individual buttons, at large font scales.
                    FlowRow(
                        modifier = Modifier.fillMaxWidth()
                            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(12.dp)),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { pageIndex = (boundedPageIndex - 1).coerceAtLeast(0) },
                                enabled = boundedPageIndex > 0,
                                modifier = Modifier.size(48.dp).testTag("preview-page-previous"),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Halaman sebelumnya", Modifier.size(20.dp))
                            }
                            Text(
                                "${boundedPageIndex + 1} / $totalPages",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.testTag("preview-page-indicator")
                                    .semantics { liveRegion = LiveRegionMode.Polite },
                            )
                            IconButton(
                                onClick = { pageIndex = (boundedPageIndex + 1).coerceAtMost(totalPages - 1) },
                                enabled = boundedPageIndex < totalPages - 1,
                                modifier = Modifier.size(48.dp).testTag("preview-page-next"),
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, "Halaman berikutnya", Modifier.size(20.dp))
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { zoom = (zoom - 0.25f).coerceAtLeast(0.75f) },
                                enabled = zoom > 0.75f,
                                modifier = Modifier.size(48.dp).testTag("preview-zoom-out")
                                    .semantics { contentDescription = "Perkecil halaman" },
                            ) { Text("−", style = MaterialTheme.typography.titleMedium) }
                            Text(
                                "${(zoom * 100).toInt()}%",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.testTag("preview-zoom-value")
                                    .semantics { liveRegion = LiveRegionMode.Polite },
                            )
                            IconButton(
                                onClick = { zoom = (zoom + 0.25f).coerceAtMost(2f) },
                                enabled = zoom < 2f,
                                modifier = Modifier.size(48.dp).testTag("preview-zoom-in")
                                    .semantics { contentDescription = "Perbesar halaman" },
                            ) { Text("+", style = MaterialTheme.typography.titleMedium) }
                        }
                    }

                    ProductPdfExportControls(
                        pointerLoaded = pointerLoaded,
                        pointerLoadError = pointerLoadError,
                        pointer = latestPointer,
                        workInfo = workInfo,
                        verifiedPdf = verifiedPdf,
                        outputVerificationError = outputVerificationError,
                        actionError = exportActionError,
                        actionErrorIsStale = exportActionIsStale,
                        canStart = canExportPdf,
                        onStart = ::startProductPdfExport,
                        onRetry = { latestPointer?.let(::retryProductPdfExport) },
                        onCancel = { latestPointer?.let(::cancelProductPdfExport) },
                        onReloadStatus = { pointerRefresh++ },
                        onReloadPreview = { refreshToken++; pageIndex = 0 },
                        onEvidencePackage = ::requestEvidencePackage,
                    )
                    evidencePackageMessage?.let { message ->
                        Text(
                            message,
                            modifier = Modifier.testTag("preview-evidence-message")
                                .semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                    ProductPdfDestinationControls(
                        pdfReady = workInfo?.state == WorkInfo.State.SUCCEEDED && verifiedPdf != null,
                        record = destinationRecord,
                        actionError = destinationActionError,
                        actionInProgress = destinationActionInProgress || sharing,
                        onSave = ::requestPdfDestination,
                        onShare = { shareProductPdf() },
                    )
                }
            }
        }
                }
            if (primaryTarget != null && state is PreviewLoadState.Ready) {
                shareError?.let { message ->
                    Text(
                        message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("product-pdf-share-error")
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }
                Button(
                    onClick = { primaryTarget?.invoke(previewView) },
                    enabled = primaryEnabled,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                        .heightIn(min = 54.dp)
                        .testTag("preview-primary-action")
                        .semantics { liveRegion = LiveRegionMode.Polite },
                ) {
                    Text(primaryLabel, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                }
            }
        }
    }
    if (fullScreenPreview) {
        val fullPageIndex = pageIndex.coerceIn(0, (pages.lastIndex).coerceAtLeast(0))
        val fullPage = pages.getOrNull(fullPageIndex)
        val fullPagePhotos = fullPage?.elements
            ?.filterIsInstance<LayoutElement.Photo>()
            ?.map { it.photo.id }
            .orEmpty()
        val fullPageImages = fullPage?.elements
            ?.filterIsInstance<LayoutElement.Image>()
            ?.map { it.partName }
            .orEmpty()
        val pageBitmaps = loadedPage?.takeIf { it.pageIndex == fullPageIndex }?.bitmaps.orEmpty()
        val pageReady = fullPage != null &&
            fullPagePhotos.all { it in pageBitmaps } &&
            fullPageImages.all { it in templatePreviewImages }
        val failure = pageLoadError ?: templatePreviewImageError
        Dialog(
            onDismissRequest = { fullScreenPreview = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            val dialogView = LocalView.current
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Column(
                    Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { fullScreenPreview = false },
                            modifier = Modifier.size(48.dp).testTag("preview-fullscreen-close"),
                        ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali") }
                        Column(Modifier.weight(1f)) {
                            Text("Preview · Laporan", style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.semantics { heading() }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                ready?.report?.title.orEmpty(), style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    if (pageReady && fullPage != null && failure == null) {
                        DocumentPageViewport(
                            page = fullPage, images = templatePreviewImages, photos = pageBitmaps,
                            index = fullPageIndex, count = pages.size, onPage = { pageIndex = it },
                            description = fullPage.accessibilityDescription(
                                pageNumber = fullPageIndex + 1, pageCount = pages.size,
                            ),
                            tag = "preview-fullscreen", modifier = Modifier.fillMaxWidth().weight(1f),
                        )
                    } else Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        when {
                            failure != null -> Column(Modifier.verticalScroll(rememberScrollState())) {
                                Text(failure, color = MaterialTheme.colorScheme.error)
                                OutlinedButton(onClick = { pageImageRetry++ }) { Text("Muat ulang halaman") }
                            }
                            fullPage == null && state !is PreviewLoadState.Loading -> Text("Halaman tidak tersedia.")
                            else -> CircularProgressIndicator()
                        }
                    }
                    shareError?.let { Text(it, color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("preview-fullscreen-error")) }
                    if (primaryTarget != null && ready != null && pageReady && failure == null) {
                        // Delegate to the very same warning, revision, and verified-file checks as the main screen.
                        Button(
                            onClick = {
                                if (primaryKind == PreviewPrimaryActionKind.OPEN_WARNINGS ||
                                    primaryKind == PreviewPrimaryActionKind.RELOAD_PREVIEW
                                ) fullScreenPreview = false
                                primaryTarget?.invoke(dialogView)
                            },
                            enabled = primaryEnabled,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                                .testTag("preview-fullscreen-action"),
                        ) { Text(primaryLabel, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) }
                    }
                }
            }
        }
    }
}

// Keep the white PDF stock separate from the desk, including at 75% zoom.
@Composable
private fun Modifier.previewPaper(): Modifier {
    val edge = RoundedCornerShape(2.dp)
    return shadow(3.dp, edge, clip = false)
        .background(Color.White, edge)
        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, edge)
}

@Composable
private fun ProductPdfExportControls(
    pointerLoaded: Boolean,
    pointerLoadError: String?,
    pointer: ProductPdfExportJobPointer?,
    workInfo: WorkInfo?,
    verifiedPdf: PdfExportResult?,
    outputVerificationError: String?,
    actionError: String?,
    actionErrorIsStale: Boolean,
    canStart: Boolean,
    onStart: () -> Unit,
    onRetry: () -> Unit,
    onCancel: () -> Unit,
    onReloadStatus: () -> Unit,
    onReloadPreview: () -> Unit,
    onEvidencePackage: () -> Unit = {},
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (actionError != null) {
            Text(
                actionError,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("product-pdf-action-error"),
            )
            if (actionErrorIsStale) {
                OutlinedButton(
                    onClick = onReloadPreview,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .testTag("product-pdf-refresh"),
                ) { Text("Muat ulang preview") }
            }
        }

        when {
            !pointerLoaded -> Text(
                "Memeriksa status ekspor tersimpan…",
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            pointerLoadError != null -> {
                Text(
                    pointerLoadError,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("product-pdf-error"),
                )
                OutlinedButton(
                    onClick = onReloadStatus,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .testTag("product-pdf-refresh-status"),
                ) { Text("Muat ulang status") }
            }
            pointer == null -> TextButton(
                onClick = onStart,
                enabled = canStart && !actionErrorIsStale,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .testTag("product-pdf-export"),
            ) { Text("Ekspor PDF") }
            workInfo == null -> {
                Text(
                    "Status ekspor belum diterima. Snapshot laporan tetap tersimpan.",
                    modifier = Modifier.testTag("product-pdf-exporting")
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
                OutlinedButton(
                    onClick = onRetry,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .testTag("product-pdf-retry"),
                ) { Text("Lanjutkan dari snapshot tersimpan") }
            }
            workInfo.state == WorkInfo.State.ENQUEUED ||
                workInfo.state == WorkInfo.State.BLOCKED ||
                workInfo.state == WorkInfo.State.RUNNING -> {
                val completed = workInfo.progress.getInt(ProductPdfExportWorker.KEY_COMPLETED_PAGES, 0)
                val total = workInfo.progress.getInt(ProductPdfExportWorker.KEY_TOTAL_PAGES, 0)
                if (total > 0) {
                    val fraction = (completed.toFloat() / total).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth()
                            .testTag("product-pdf-progress")
                            .semantics {
                                contentDescription = "Progres ekspor PDF: halaman $completed dari $total"
                            },
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().testTag("product-pdf-progress")
                            .semantics {
                                contentDescription = "Ekspor PDF sedang menyiapkan halaman"
                            },
                    )
                }
                val status = if (total > 0) {
                    "Membuat PDF secara offline — halaman $completed dari $total."
                } else {
                    "Menyiapkan PDF secara offline…"
                }
                Text(
                    status,
                    modifier = Modifier.testTag("product-pdf-exporting")
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .testTag("product-pdf-cancel"),
                ) { Text("Batalkan ekspor") }
            }
            workInfo.state == WorkInfo.State.SUCCEEDED && verifiedPdf != null -> {
                Text(
                    "PDF dibuat · ${verifiedPdf.pageCount} halaman.",
                    modifier = Modifier.testTag("product-pdf-ready")
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
                Text(
                    "Salinan privat ada di FotoLapor.",
                    modifier = Modifier.testTag("product-pdf-location"),
                )
                OutlinedButton(
                    onClick = onStart,
                    enabled = canStart,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .testTag("product-pdf-export-again"),
                ) { Text("Buat ulang PDF") }
                OutlinedButton(
                    onClick = onEvidencePackage,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .testTag("preview-evidence-package"),
                ) { Text("Paket bukti") }
            }
            workInfo.state == WorkInfo.State.SUCCEEDED -> {
                Text(
                    outputVerificationError ?: "Memeriksa file PDF yang selesai…",
                    color = if (outputVerificationError == null) MaterialTheme.colorScheme.onSurface
                    else MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag(
                        if (outputVerificationError == null) "product-pdf-verifying" else "product-pdf-error",
                    ),
                )
                if (outputVerificationError != null) {
                    OutlinedButton(
                        onClick = onStart,
                        enabled = canStart,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .testTag("product-pdf-export-again"),
                    ) { Text("Buat PDF dari preview saat ini") }
                }
            }
            workInfo.state == WorkInfo.State.CANCELLED -> {
                Text(
                    "Ekspor dibatalkan. Foto asli tetap tersimpan.",
                    modifier = Modifier.testTag("product-pdf-cancelled")
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
                OutlinedButton(
                    onClick = onRetry,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .testTag("product-pdf-retry"),
                ) { Text("Ulangi dari snapshot tersimpan") }
            }
            else -> {
                val errorCode = workInfo.outputData.getString(ProductPdfExportWorker.KEY_ERROR_CODE)
                val message = when (errorCode) {
                    ProductPdfExportWorker.ERROR_INTERRUPTED ->
                        "Ekspor terhenti sebelum selesai. Snapshot laporan tersimpan; ulangi untuk membuat PDF lengkap."
                    ProductPdfExportWorker.ERROR_IO ->
                        "PDF belum berhasil dibuat. Periksa ruang penyimpanan dan sumber foto; foto asli tidak dihapus."
                    ProductPdfExportWorker.ERROR_INVALID_JOB ->
                        "Status ekspor tidak cocok dengan snapshot tersimpan. Buat ekspor baru dari preview saat ini."
                    else -> "PDF belum berhasil dibuat. Data tersimpan; ulangi ekspor atau periksa penyimpanan."
                }
                Text(
                    message,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("product-pdf-error"),
                )
                if (errorCode == ProductPdfExportWorker.ERROR_INVALID_JOB) {
                    OutlinedButton(
                        onClick = onStart,
                        enabled = canStart,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .testTag("product-pdf-export-again"),
                    ) { Text("Buat PDF dari preview saat ini") }
                } else {
                    OutlinedButton(
                        onClick = onRetry,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .testTag("product-pdf-retry"),
                    ) { Text("Ulangi dari snapshot tersimpan") }
                }
            }
        }
    }
}

@Composable
private fun ProductPdfDestinationControls(
    pdfReady: Boolean,
    record: ProductPdfDestinationRecord?,
    actionError: String?,
    actionInProgress: Boolean,
    onSave: () -> Unit,
    onShare: () -> Unit,
) {
    if (!pdfReady) return
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (actionError != null) {
            Text(
                actionError,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("product-pdf-destination-error"),
            )
        }
        when (record?.status) {
            ProductPdfDestinationStatus.COPYING -> {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth().testTag("product-pdf-destination-progress"),
                )
                Text(
                    "Menyimpan PDF terverifikasi…",
                    modifier = Modifier.testTag("product-pdf-destination-copying")
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            ProductPdfDestinationStatus.AWAITING_DESTINATION -> Text(
                "PDF tersimpan di FotoLapor. Pilih lokasi jika perlu salinan lain.",
                modifier = Modifier.testTag("product-pdf-destination-awaiting")
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
            ProductPdfDestinationStatus.DESTINATION_PERMISSION_REQUIRED -> Text(
                "Akses tujuan gagal. Pilih lokasi baru. PDF tetap ada di FotoLapor.",
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("product-pdf-destination-permission-required")
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
            ProductPdfDestinationStatus.SUCCEEDED -> Text(
                "Salinan PDF tersimpan di lokasi pilihan.",
                modifier = Modifier.testTag("product-pdf-destination-succeeded")
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
            null -> Text(
                "Pilih lokasi untuk menyimpan salinan PDF.",
                modifier = Modifier.testTag("product-pdf-destination-ready"),
            )
        }
        if (record?.status != ProductPdfDestinationStatus.COPYING) {
            TextButton(
                onClick = onSave,
                enabled = !actionInProgress,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .testTag("product-pdf-save"),
            ) {
                Text(
                    when (record?.status) {
                        ProductPdfDestinationStatus.SUCCEEDED -> "Simpan salinan lain"
                        ProductPdfDestinationStatus.AWAITING_DESTINATION,
                        ProductPdfDestinationStatus.DESTINATION_PERMISSION_REQUIRED -> "Pilih lokasi penyimpanan"
                        else -> "Simpan PDF"
                    },
                )
            }
        }
        if (record?.status == ProductPdfDestinationStatus.SUCCEEDED) {
            TextButton(
                onClick = onShare,
                enabled = !actionInProgress,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .testTag("product-pdf-share"),
            ) { Text("Bagikan PDF") }
        }
    }
}

private fun ReportPreviewBlockingError?.toUserMessage(): String = when (this) {
    ReportPreviewBlockingError.REPORT_UNAVAILABLE -> "Laporan tidak lengkap atau sudah tidak tersedia. Kembali ke daftar laporan."
    ReportPreviewBlockingError.TEMPLATE_REVISION_UNAVAILABLE -> "Versi template yang dipakai laporan ini tidak tersedia; preview dihentikan agar tata letak tidak berubah diam-diam."
    ReportPreviewBlockingError.PHOTO_DATA_INVALID -> "Data foto atau posisi foto tidak valid. Perbaiki data dari detail laporan lalu muat ulang."
    ReportPreviewBlockingError.WATERMARK_CONFIG_INVALID -> "Versi konfigurasi watermark laporan tidak valid. Muat ulang atau periksa pengaturan watermark."
    ReportPreviewBlockingError.TEMPLATE_CONTENT_UNSUPPORTED -> "Isi template laporan belum didukung oleh preview ini."
    ReportPreviewBlockingError.PHOTO_PAIR_REQUIRED,
    ReportPreviewBlockingError.PHOTO_PAIR_AMBIGUOUS,
    -> requireNotNull(comparisonMessage)
    ReportPreviewBlockingError.LAYOUT_INVALID -> "Tata letak laporan tidak dapat disusun tanpa menimpa konten."
    null -> "Preview belum dapat disusun."
}

private fun com.fotolapor.poc.layout.LayoutPage.accessibilityDescription(
    pageNumber: Int,
    pageCount: Int,
): String = buildString {
    append("Halaman $pageNumber dari $pageCount. ")
    elements.forEach { element ->
        when (element) {
            is LayoutElement.Text -> append("${element.text}. ")
            is LayoutElement.Photo -> {
                // Only the layout's visible text may announce captions. Never reveal
                // an internal ID or re-introduce hidden metadata via TalkBack.
                append("Foto. ")
                element.watermarkLines.forEach { line -> append("$line. ") }
            }
            else -> Unit
        }
    }
    append("Generated with FotoLapor.")
}

@Composable
private fun PreviewMetaChip(text: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium)
    }
}
