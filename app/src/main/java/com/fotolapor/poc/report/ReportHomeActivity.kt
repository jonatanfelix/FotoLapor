package com.fotolapor.poc.report

import android.os.Bundle
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.LifecycleOwner
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.core.view.WindowCompat
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Slider
import androidx.compose.material3.Checkbox
import androidx.compose.material3.RadioButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.PreferenceLastProjectStore
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportDao
import com.fotolapor.poc.report.data.ReportDraft
import com.fotolapor.poc.report.data.ProjectEntity
import com.fotolapor.poc.report.data.ReportRepository
import com.fotolapor.poc.report.data.loadPinnedReportFields
import com.fotolapor.poc.report.data.AppSettingsStore
import com.fotolapor.poc.report.data.PhotoRepository
import com.fotolapor.poc.template.TemplateDocumentStore
import com.fotolapor.poc.docx.TemplatePhotoCategory
import com.fotolapor.poc.docx.DocxImportDiagnosticStore
import com.fotolapor.poc.template.StoredTemplate
import com.fotolapor.poc.docx.ReportFieldType
import com.fotolapor.poc.docx.TemplateFieldDefinition
import com.fotolapor.poc.report.data.ReportFieldValueCodec
import com.fotolapor.poc.report.data.hasPerItemResponses
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.PhotoOrdering
import com.fotolapor.poc.report.data.PhotoImportIssue
import com.fotolapor.poc.report.data.PhotoFitMode
import com.fotolapor.poc.report.data.PhotoPlacementV1
import com.fotolapor.poc.report.data.PhotoPlacementJson
import com.fotolapor.poc.report.data.PhotoCropResolver
import com.fotolapor.poc.layout.LayoutRect
import com.fotolapor.poc.watermark.PhotoWatermarkMetadata
import com.fotolapor.poc.watermark.PhotoWatermarkCorner
import com.fotolapor.poc.watermark.PhotoWatermarkRenderer
import com.fotolapor.poc.watermark.PhotoWatermarkStyle
import com.fotolapor.poc.watermark.ReportWatermarkSnapshot
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
private data class LoadedAppSettings(
    val defaultStaffName: String,
    val onboardingCompleted: Boolean,
    val pdfImageQuality: PdfImageQuality,
    val defaultPhotoWatermarkPreferences: DefaultPhotoWatermarkPreferences,
)

open class ReportHomeActivity : ComponentActivity() {
    private lateinit var homeViewModel: ReportHomeViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val factory = object : ViewModelProvider.Factory {
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass == ReportHomeViewModel::class.java)
                val databaseName = reportDatabaseName()
                val database = ReportDatabase.open(this@ReportHomeActivity, databaseName)
                val activeStore = PreferenceActiveReportStore(
                    this@ReportHomeActivity,
                    activeReportPreferenceKey(),
                )
                val repository = ReportRepository(reportDao(database), activeStore)
                val photoRepository = photoRepository(database)
                val templateStore = TemplateDocumentStore(templateStoreDirectory())
                val deletionCoordinator = ReportDeletionCoordinator(
                    this@ReportHomeActivity,
                    database,
                    databaseName,
                    activeStore,
                )
                return ReportHomeViewModel(
                    repository,
                    database,
                    photoRepository,
                    deletionCoordinator,
                    databaseName,
                    templateStore,
                    DocxImportDiagnosticStore(templateStoreDirectory()),
                    templateDraftFile = TemplateDraftFile(templateStoreDirectory()),
                ) as T
            }
        }
        homeViewModel = ViewModelProvider(this, factory)[ReportHomeViewModel::class.java]
        val destinationPickerLauncher = registerForActivityResult(
            ActivityResultContracts.StartActivityForResult(),
        ) { result ->
            homeViewModel.receiveProductPdfDestinationPickerResult(
                result.resultCode,
                result.data?.data,
                result.data?.flags ?: 0,
            )
        }
        setContent {
            var storedThemeMode by remember { mutableStateOf<AppThemeMode?>(null) }
            LaunchedEffect(Unit) {
                try {
                    storedThemeMode = withContext(Dispatchers.IO) {
                        AppSettingsStore(this@ReportHomeActivity).appThemeMode()
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    storedThemeMode = AppThemeMode.SYSTEM
                }
            }
            val appThemeMode = storedThemeMode ?: AppThemeMode.SYSTEM
            val darkTheme = when (appThemeMode) {
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView)
                    .isAppearanceLightStatusBars = !darkTheme
            }
            MaterialTheme(colorScheme = if (darkTheme) darkColorScheme() else lightColorScheme()) {
                TemplateWorkspaceTheme {
                    Surface(
                        modifier = Modifier.fillMaxSize().testTag("app-theme-surface"),
                        color = MaterialTheme.colorScheme.background,
                    ) {
                        val openPdfDestination: (String, String, Intent) -> Unit = { reportId, jobId, intent ->
                            homeViewModel.prepareProductPdfDestinationPicker(reportId, jobId)
                            try {
                                destinationPickerLauncher.launch(intent)
                            } catch (failure: Exception) {
                                homeViewModel.clearProductPdfDestinationPicker(reportId, jobId)
                                throw failure
                            }
                        }
                        val workspace: @Composable (String?, ReportTool?, (() -> Unit)?, ReportSettingsLinks?) -> Unit =
                            { reportId, tool, onExit, links ->
                            ReportHome(
                                viewModel = homeViewModel,
                                lifecycleOwner = this@ReportHomeActivity,
                                templateStoreDirectory = this@ReportHomeActivity.templateStoreDirectory(),
                                lastProjectPreferenceKey = this@ReportHomeActivity.lastProjectPreferenceKey(),
                                onboardingAllowed = !betaExperienceEnabled() && onboardingAllowed(),
                                appThemeMode = appThemeMode,
                                onThemeModeChanged = { storedThemeMode = it },
                                onLaunchProductPdfDestination = openPdfDestination,
                                initialReportId = reportId,
                                initialReportTool = tool,
                                onExitToReports = onExit,
                                settingsLinks = links,
                            )
                        }
                        if (betaExperienceEnabled()) {
                            FotoLaporBetaHome(
                                viewModel = homeViewModel,
                                lifecycleOwner = this@ReportHomeActivity,
                                templateStoreDirectory = templateStoreDirectory(),
                                onLaunchPdfDestination = openPdfDestination,
                                reportWorkspace = { reportId, tool, onExit, links ->
                                    workspace(reportId, tool, onExit, links)
                                },
                            )
                        } else {
                            workspace(null, null, null, null)
                        }
                    }
                }
            }
        }
    }

    protected open fun reportDatabaseName(): String = "reports.db"
    protected open fun onboardingAllowed(): Boolean = true
    protected open fun betaExperienceEnabled(): Boolean = true
    protected open fun activeReportPreferenceKey(): String = "active_report_id"
    protected open fun lastProjectPreferenceKey(): String = "last_project_id"
    open fun templateStoreDirectory(): File = File(filesDir, "templates")
    protected open fun reportDao(database: ReportDatabase): ReportDao = database.reportDao()
    internal open fun photoRepository(database: ReportDatabase): PhotoRepository =
        PhotoRepository(
            database,
            filesDir,
            hasFineLocationPermission = {
                checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
                    PackageManager.PERMISSION_GRANTED
            },
            templateStore = TemplateDocumentStore(templateStoreDirectory()),
        )
}

private data class LoadedReportTemplateFields(
    val reportId: String,
    val fields: List<TemplateFieldDefinition>,
    val values: Map<String, String>,
)

@Composable
@OptIn(ExperimentalFoundationApi::class)
internal fun ReportHome(
    viewModel: ReportHomeViewModel,
    lifecycleOwner: LifecycleOwner,
    templateStoreDirectory: File,
    onboardingAllowed: Boolean,
    onLaunchProductPdfDestination: (reportId: String, jobId: String, intent: Intent) -> Unit,
    appThemeMode: AppThemeMode,
    lastProjectPreferenceKey: String,
    onThemeModeChanged: (AppThemeMode) -> Unit,
    initialReportId: String? = null,
    initialReportTool: ReportTool? = null,
    onExitToReports: (() -> Unit)? = null,
    settingsLinks: ReportSettingsLinks? = null,
) {
    val repository = viewModel.repository
    var reports by remember { mutableStateOf<List<ReportDraft>>(emptyList()) }
    fun sessionLabel(report: ReportDraft): String? = settingsLinks?.sessionStatus?.invoke(report.id)
        ?: if (report.isSessionSnapshot()) "Laporan" else null
    var activeId by remember { mutableStateOf<String?>(null) }
    var projects by remember { mutableStateOf<List<ProjectEntity>>(emptyList()) }
    var archivedProjects by remember { mutableStateOf<List<ProjectEntity>>(emptyList()) }
    var projectToArchive by remember { mutableStateOf<ProjectEntity?>(null) }
    var projectArchiveBusy by remember { mutableStateOf(false) }
    var selectedProjectId by rememberSaveable { mutableStateOf<String?>(null) }
    var projectDetailOpen by rememberSaveable { mutableStateOf(false) }
    var selectedHomeTab by rememberSaveable { mutableStateOf(initialReportTool?.name ?: "HOME") }
    var projectPhotoCounts by remember { mutableStateOf<Map<String, Int>>(emptyMap()) }
    var projectLoadError by remember { mutableStateOf<String?>(null) }
    var projectDialogOpen by rememberSaveable { mutableStateOf(false) }
    var projectName by rememberSaveable { mutableStateOf("") }
    var projectSaving by remember { mutableStateOf(false) }
    var projectError by remember { mutableStateOf<String?>(null) }
    val selectedProject = (projects + archivedProjects).firstOrNull { it.id == selectedProjectId }
    var selectedTemplateId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedCustomTemplate by remember { mutableStateOf<StoredTemplate?>(null) }
    var selectedCustomTemplateLoading by remember { mutableStateOf(false) }
    var selectedCustomTemplateError by rememberSaveable { mutableStateOf<String?>(null) }
    val selected = remember(selectedTemplateId) {
        BuiltInTemplates.all.firstOrNull { it.id == selectedTemplateId }
    }
    var templatePicker by rememberSaveable { mutableStateOf(initialReportTool == ReportTool.TEMPLATES) }
    // A restored route from before the catalog consolidation must not reopen the
    // old Canvas, template import or authoring flow. Historical reports are read
    // by their pinned template revision, independently of this creation picker.
    if (onExitToReports != null && (initialReportTool == ReportTool.TEMPLATES ||
            selectedHomeTab == "TEMPLATES" || templatePicker || selectedTemplateId != null)) {
        LaunchedEffect(Unit) { onExitToReports() }
        return
    }
    /** True when the picker was opened from the camera flow, so it can explain why it appeared. */
    var templatePickerFromCamera by rememberSaveable { mutableStateOf(false) }
    /** Explains that a photo needs a report before opening the picker. */
    var cameraNeedsReport by rememberSaveable { mutableStateOf(false) }
    var detailReportId by rememberSaveable { mutableStateOf(initialReportId) }
    var watermarkSettingsReportId by rememberSaveable { mutableStateOf<String?>(null) }
    var photoViewerPhotoId by rememberSaveable { mutableStateOf<String?>(null) }
    var detailFormOpen by rememberSaveable { mutableStateOf(false) }
    var previewReportId by rememberSaveable { mutableStateOf<String?>(null) }
    val detail = remember(reports, detailReportId) { reports.firstOrNull { it.id == detailReportId } }
    var reportTemplateFields by remember(detailReportId) {
        mutableStateOf<LoadedReportTemplateFields?>(null)
    }
    var reportTemplateFieldsError by rememberSaveable(detailReportId) { mutableStateOf<String?>(null) }
    var reportFieldValuesSaving by remember { mutableStateOf(false) }
    var reportFieldValuesError by rememberSaveable(detailReportId) { mutableStateOf<String?>(null) }
    var cameraReportId by rememberSaveable { mutableStateOf<String?>(null) }
    var actionError by rememberSaveable { mutableStateOf<String?>(null) }
    // A previous report's success must never follow the user into another report or camera.
    var saveNotice by remember(detailReportId, cameraReportId) { mutableStateOf<String?>(null) }
    var sessionWarning by remember { mutableStateOf<String?>(null) }
    var selectingReport by remember { mutableStateOf(false) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var dashboardActionMessage by remember { mutableStateOf<String?>(null) }
    var appSettingsOpen by rememberSaveable { mutableStateOf(initialReportTool == ReportTool.SETTINGS) }
    var defaultStaffName by remember { mutableStateOf("") }
    var pdfImageQuality by remember { mutableStateOf(PdfImageQuality.STANDARD) }
    var defaultPhotoWatermarkPreferences by remember {
        mutableStateOf(DefaultPhotoWatermarkPreferences())
    }
    var settingsSaving by remember { mutableStateOf(false) }
    var settingsSaveStatus by remember { mutableStateOf<String?>(null) }
    var settingsSaveError by remember { mutableStateOf<String?>(null) }
    var onboardingCompleted by remember { mutableStateOf(!onboardingAllowed) }
    var onboardingStatusLoaded by remember { mutableStateOf(!onboardingAllowed) }
    var onboardingSaving by remember { mutableStateOf(false) }
    var onboardingError by rememberSaveable { mutableStateOf<String?>(null) }
    var activeSessionError by remember { mutableStateOf<String?>(null) }
    var selectionError by remember { mutableStateOf<Pair<String, String>?>(null) }
    var title by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf("") }
    var staff by rememberSaveable { mutableStateOf("") }
    var location by rememberSaveable { mutableStateOf("") }
    var pendingReportId by rememberSaveable { mutableStateOf<String?>(null) }
    val saving = viewModel.saving
    val saveResult = viewModel.saveResult
    var loading by remember { mutableStateOf(true) }
    var refresh by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    val destinations = remember(reports, projects, selectedProjectId, activeId) {
        CaptureDestinations(reports, projects, selectedProjectId, activeId)
    }
    val dashboardReport = destinations.active?.takeIf { sessionLabel(it) == null }.takeUnless {
        loading || loadError != null || activeSessionError != null || sessionWarning != null ||
            projectArchiveBusy || selectingReport
    }

    LaunchedEffect(selectedTemplateId) {
        if (selectedTemplateId != null) {
            if (date.isBlank()) date = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())
            if (staff.isBlank()) staff = defaultStaffName
        }
    }
    val appContext = LocalContext.current.applicationContext
    val appSettingsStore = remember(appContext) { AppSettingsStore(appContext) }
    val lastProjectStore = remember(appContext, lastProjectPreferenceKey) {
        PreferenceLastProjectStore(appContext, lastProjectPreferenceKey)
    }
    LaunchedEffect(appSettingsStore, onboardingAllowed) {
        try {
            val loadedSettings = withContext(Dispatchers.IO) {
                LoadedAppSettings(
                    defaultStaffName = appSettingsStore.defaultStaffName(),
                    onboardingCompleted = appSettingsStore.onboardingCompleted(),
                    pdfImageQuality = appSettingsStore.pdfImageQuality(),
                    defaultPhotoWatermarkPreferences =
                        appSettingsStore.defaultPhotoWatermarkPreferences(),
                )
            }
            defaultStaffName = loadedSettings.defaultStaffName
            onboardingCompleted = !onboardingAllowed || loadedSettings.onboardingCompleted
            pdfImageQuality = loadedSettings.pdfImageQuality
            defaultPhotoWatermarkPreferences = loadedSettings.defaultPhotoWatermarkPreferences
            onboardingStatusLoaded = true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            settingsSaveError = "Setelan lokal belum dapat dibaca. Perubahan laporan tetap aman."
            onboardingCompleted = !onboardingAllowed
            onboardingStatusLoaded = true
        }
    }
    LaunchedEffect(onboardingAllowed, onboardingStatusLoaded, loading, loadError, reports.size, onboardingCompleted) {
        if (onboardingAllowed && onboardingStatusLoaded && !loading && loadError == null &&
            reports.isNotEmpty() && !onboardingCompleted
        ) {
            try {
                withContext(Dispatchers.IO) { appSettingsStore.setOnboardingCompleted(true) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // Existing reports remain accessible even if the one-time flag cannot be persisted.
            }
            onboardingCompleted = true
        }
    }
    val contentResolver = appContext.contentResolver
    var photoPickerReportId by rememberSaveable { mutableStateOf<String?>(null) }
    var detailPhotos by remember(detailReportId) { mutableStateOf<List<PhotoEntity>>(emptyList()) }
    var photoListError by remember(detailReportId) { mutableStateOf(false) }
    var photoCategoryOptions by remember(detailReportId) { mutableStateOf<List<TemplatePhotoCategory>>(emptyList()) }
    var photoCategoryError by remember(detailReportId) { mutableStateOf<String?>(null) }
    var photoReload by remember { mutableStateOf(0) }
    var photoActionError by rememberSaveable(detailReportId) { mutableStateOf<String?>(null) }
    var photoMutationInProgress by remember { mutableStateOf(false) }
    var pendingDeletionPhotos by remember(detailReportId) { mutableStateOf<List<PhotoEntity>>(emptyList()) }
    var reportDeletionConfirmationId by rememberSaveable { mutableStateOf<String?>(null) }
    var photoDeletionConfirmationReportId by rememberSaveable { mutableStateOf<String?>(null) }
    var photoDeletionConfirmationId by rememberSaveable { mutableStateOf<String?>(null) }
    var deletionActionError by rememberSaveable { mutableStateOf<String?>(null) }
    var deletionOperationInProgress by remember { mutableStateOf(false) }
    var reportDetailsSaving by remember { mutableStateOf(false) }
    var reportDetailsError by remember { mutableStateOf<Pair<String, String>?>(null) }
    val importProgress = viewModel.photoImportProgress
    val photoPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(),
    ) { selectedUris ->
        val reportId = photoPickerReportId
        photoPickerReportId = null
        if (reportId != null && selectedUris.isNotEmpty()) {
            viewModel.importPhotos(reportId, selectedUris, contentResolver)
        }
    }

    LaunchedEffect(selectedTemplateId, selected) {
        val templateId = selectedTemplateId
        if (templateId == null || selected != null) {
            selectedCustomTemplate = null
            selectedCustomTemplateLoading = false
            selectedCustomTemplateError = null
            return@LaunchedEffect
        }
        if (selectedCustomTemplate?.id == templateId) {
            selectedCustomTemplateLoading = false
            selectedCustomTemplateError = null
            return@LaunchedEffect
        }

        selectedCustomTemplate = null
        selectedCustomTemplateLoading = true
        selectedCustomTemplateError = null
        try {
            selectedCustomTemplate = viewModel.customTemplate(templateId)
            if (selectedCustomTemplate == null) {
                selectedCustomTemplateError = "Template kustom tidak lagi tersedia. Pilih template lain."
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            selectedCustomTemplateError = "Template kustom belum dapat dibaca. Kembali ke pilihan template."
        } finally {
            if (selectedTemplateId == templateId) selectedCustomTemplateLoading = false
        }
    }
    LaunchedEffect(detail?.id, detail?.revision) {
        val report = detail
        reportTemplateFields = null
        reportTemplateFieldsError = null
        reportFieldValuesError = null
        if (report == null) return@LaunchedEffect
        try {
            val loaded = withContext(Dispatchers.IO) {
                val (fields, values) = repository.loadPinnedReportFields(
                    report,
                    TemplateDocumentStore(templateStoreDirectory),
                )
                LoadedReportTemplateFields(report.id, fields, values)
            }
            if (detail?.id == report.id && detail?.revision == report.revision) {
                reportTemplateFields = loaded
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (detail?.id == report.id) {
                reportTemplateFieldsError = "Field template belum dapat dibaca. Data laporan tersimpan tetap aman."
            }
        }
    }

    val destinationPickerResult = viewModel.productPdfDestinationPickerResult
    LaunchedEffect(destinationPickerResult?.sequence) {
        val reportId = destinationPickerResult?.request?.reportId ?: return@LaunchedEffect
        previewReportId = reportId
    }

    LaunchedEffect(importProgress?.reportId, importProgress?.completed, importProgress?.inProgress) {
        val progress = importProgress
        if (progress != null && !progress.inProgress && progress.completed == progress.total) {
            photoReload++
        }
    }

    LaunchedEffect(detailReportId, refresh, cameraReportId, photoReload) {
        val reportId = detailReportId ?: return@LaunchedEffect
        try {
            detailPhotos = withContext(Dispatchers.IO) {
                viewModel.photoRepository.photosForReport(reportId)
            }
            pendingDeletionPhotos = withContext(Dispatchers.IO) {
                viewModel.photoRepository.photosPendingDeletion(reportId)
            }
            photoListError = false
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            photoListError = true
        }
    }

    LaunchedEffect(detailReportId, refresh) {
        val reportId = detailReportId ?: return@LaunchedEffect
        photoCategoryOptions = emptyList()
        photoCategoryError = null
        try {
            photoCategoryOptions = withContext(Dispatchers.IO) {
                viewModel.photoRepository.photoCategoryOptionsForReport(reportId)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            photoCategoryError = "Kategori template laporan belum dapat dimuat. Periksa revisi template."
        }
    }

    LaunchedEffect(refresh) {
        loading = true
        loadError = null
        activeSessionError = null
        projectLoadError = null
        try {
            projects = withContext(Dispatchers.IO) { repository.allProjects() }
            archivedProjects = withContext(Dispatchers.IO) { repository.archivedProjects() }
            // Restore only when there is no UI selection. A slow DataStore read must not undo a
            // newer project choice on a report/photo refresh or configuration change.
            if (selectedProjectId == null) {
                val lastProjectId = lastProjectStore.get()
                if (selectedProjectId == null) {
                    selectedProjectId = projects.firstOrNull { it.id == lastProjectId }?.id
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            projects = emptyList()
            archivedProjects = emptyList()
            projectLoadError = "Daftar proyek belum dapat dibaca. Muat ulang untuk mencoba lagi."
        }
        try {
            reports = repository.allReports()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            loadError = "Daftar laporan belum dapat dibaca. Muat ulang untuk mencoba lagi."
        }
        if (loadError == null) {
            try {
                activeId = repository.activeReportId()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                activeId = null
                activeSessionError = "Sesi aktif belum dapat dibaca. Daftar laporan tetap tersedia."
            }
        }
        loading = false
    }

    // A restored detail, photo picker or camera route may predate the project
    // guard. Do not mount its legacy editors, even for a previously active job.
    val sessionRoute = listOfNotNull(detailReportId, cameraReportId, watermarkSettingsReportId,
        photoPickerReportId, photoDeletionConfirmationReportId, reportDeletionConfirmationId)
        .firstOrNull { id -> settingsLinks?.sessionStatus?.invoke(id) != null ||
            reports.any { it.id == id && it.isSessionSnapshot() } }
    if (sessionRoute != null) {
        LaunchedEffect(sessionRoute) {
            if (settingsLinks != null) settingsLinks.openSession(sessionRoute)
            else {
                detailReportId = null
                cameraReportId = null
                watermarkSettingsReportId = null
                photoPickerReportId = null
                photoDeletionConfirmationReportId = null
                reportDeletionConfirmationId = null
                detailFormOpen = false
                photoViewerPhotoId = null
            }
        }
        return
    }

    LaunchedEffect(projectDetailOpen, selectedProjectId, reports, refresh) {
        if (!projectDetailOpen || selectedProjectId == null) {
            projectPhotoCounts = emptyMap()
            return@LaunchedEffect
        }
        val scopedReports = reports.filter { it.projectId == selectedProjectId }
        try {
            projectPhotoCounts = withContext(Dispatchers.IO) {
                scopedReports.associate { report -> report.id to viewModel.photoRepository.countForReport(report.id) }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            projectPhotoCounts = emptyMap()
        }
    }

    fun reload() {
        loading = true
        refresh++
    }
    fun closeCamera() {
        cameraReportId = null
        photoReload++
        reload()
    }
    fun changeProjectArchive(projectId: String, archived: Boolean) {
        if (projectArchiveBusy) return
        projectArchiveBusy = true
        scope.launch {
            try {
                repository.setProjectArchived(projectId, archived)
                if (archived) {
                    val lastProjectId = withContext(Dispatchers.IO) { lastProjectStore.get() }
                    if (lastProjectId == projectId) withContext(Dispatchers.IO) { lastProjectStore.set(null) }
                }
                projects = repository.allProjects()
                archivedProjects = repository.archivedProjects()
                projectToArchive = null
                projectLoadError = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                projectLoadError = "Status proyek belum dapat diubah. Coba lagi."
            } finally {
                projectArchiveBusy = false
            }
        }
    }

    fun selectProject(project: ProjectEntity, openDetails: Boolean) {
        selectedProjectId = project.id
        projectDetailOpen = openDetails
        scope.launch {
            try {
                // DataStore queues edits itself; don't reorder rapid selections on IO dispatch.
                lastProjectStore.set(project.id.takeUnless { project.isArchived })
                if (selectedProjectId == project.id) projectLoadError = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (selectedProjectId == project.id) {
                    projectLoadError = "Proyek dipilih, tetapi tidak dapat disimpan untuk dibuka kembali."
                }
            }
        }
    }
    fun openProject(project: ProjectEntity) = selectProject(project, openDetails = true)
    fun savePhotoMetadata(reportId: String, photoId: String, categoryId: String?, caption: String?) {
        android.util.Log.d("FotoLaporPhotoMetadata", "ui-request")
        if (photoMutationInProgress) {
            android.util.Log.d("FotoLaporPhotoMetadata", "ui-skipped-in-progress")
            return
        }
        android.util.Log.d("FotoLaporPhotoMetadata", "ui-started")
        photoMutationInProgress = true
        photoActionError = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    viewModel.photoRepository.updatePhotoMetadata(reportId, photoId, categoryId, caption)
                }
                android.util.Log.d("FotoLaporPhotoMetadata", "ui-repository-returned")
                photoReload++
                reload()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                android.util.Log.d("FotoLaporPhotoMetadata", "ui-failure-${error.javaClass.simpleName}")
                photoActionError = "Perubahan foto belum tersimpan. Coba lagi."
            } finally {
                android.util.Log.d("FotoLaporPhotoMetadata", "ui-finally")
                photoMutationInProgress = false
            }
        }
    }

    fun pairPhotos(reportId: String, beforePhotoId: String, afterPhotoId: String) {
        if (photoMutationInProgress) return
        photoMutationInProgress = true
        photoActionError = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    viewModel.photoRepository.pairPhotos(reportId, beforePhotoId, afterPhotoId)
                }
                photoReload++
                reload()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                photoActionError = "Pasangan foto belum tersimpan. Coba lagi."
            } finally {
                photoMutationInProgress = false
            }
        }
    }

    fun unpairPhoto(reportId: String, photoId: String) {
        if (photoMutationInProgress) return
        photoMutationInProgress = true
        photoActionError = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    viewModel.photoRepository.unpairPhotos(reportId, photoId)
                }
                photoReload++
                reload()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                photoActionError = "Pasangan foto belum dapat dilepas. Coba lagi."
            } finally {
                photoMutationInProgress = false
            }
        }
    }

    fun saveReportDetails(
        report: ReportDraft,
        title: String,
        jobDate: String,
        staffName: String,
        locationText: String,
        notes: String,
    ) {
        if (reportDetailsSaving) return
        reportDetailsSaving = true
        reportDetailsError = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    viewModel.repository.updateDetails(
                        reportId = report.id,
                        expectedRevision = report.revision,
                        title = title,
                        jobDate = jobDate,
                        staffName = staffName,
                        locationText = locationText,
                        notes = notes,
                    )
                }
                saveNotice = "Perubahan laporan disimpan."
                reload()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (validation: IllegalArgumentException) {
                reportDetailsError = report.id to (validation.message ?: "Periksa data laporan.")
            } catch (conflict: IllegalStateException) {
                reportDetailsError = report.id to (conflict.message ?: "Perubahan laporan belum tersimpan.")
            } catch (_: Exception) {
                reportDetailsError = report.id to "Perubahan laporan belum tersimpan. Coba lagi."
            } finally {
                reportDetailsSaving = false
            }
        }
    }
    /**
     * Saves the basic details and the template fields as one atomic
     * transaction (see ReportRepository.saveReportEverything). The form
     * only closes after this succeeds; a failure leaves data untouched
     * and the user can retry with the same loaded revision state.
     */
    fun saveReportEverything(
        report: ReportDraft,
        title: String,
        jobDate: String,
        staffName: String,
        locationText: String,
        notes: String,
        fields: List<TemplateFieldDefinition>,
        values: Map<String, String>,
    ) {
        if (reportDetailsSaving || reportFieldValuesSaving) return
        reportDetailsSaving = true
        reportFieldValuesSaving = true
        reportDetailsError = null
        reportFieldValuesError = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    repository.saveReportEverything(
                        reportId = report.id,
                        expectedRevision = report.revision,
                        title = title,
                        jobDate = jobDate,
                        staffName = staffName,
                        locationText = locationText,
                        notes = notes,
                        fields = fields,
                        values = values,
                    )
                }
                saveNotice = "Detail laporan tersimpan."
                reload()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (validation: IllegalArgumentException) {
                reportDetailsError = report.id to (validation.message ?: "Periksa data laporan.")
            } catch (conflict: IllegalStateException) {
                reportDetailsError = report.id to (conflict.message ?: "Perubahan laporan belum tersimpan.")
            } catch (_: Exception) {
                reportDetailsError = report.id to "Perubahan laporan belum tersimpan. Coba lagi."
            } finally {
                reportDetailsSaving = false
                reportFieldValuesSaving = false
            }
        }
    }
    fun saveReportFieldValues(
        report: ReportDraft,
        fields: List<TemplateFieldDefinition>,
        values: Map<String, String>,
    ) {
        if (reportFieldValuesSaving) return
        reportFieldValuesSaving = true
        reportFieldValuesError = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    repository.saveReportFieldValues(
                        reportId = report.id,
                        expectedRevision = report.revision,
                        fields = fields,
                        values = values,
                    )
                }
                saveNotice = "Informasi tambahan tersimpan."
                reload()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: IllegalArgumentException) {
                reportFieldValuesError = failure.message ?: "Periksa informasi tambahan."
            } catch (failure: IllegalStateException) {
                reportFieldValuesError = failure.message ?: "Laporan berubah. Muat ulang lalu coba lagi."
            } catch (_: Exception) {
                reportFieldValuesError = "Informasi tambahan belum tersimpan. Coba lagi."
            } finally {
                reportFieldValuesSaving = false
            }
        }
    }
    fun savePhotoPlacement(reportId: String, photoId: String, placement: PhotoPlacementV1) {
        if (photoMutationInProgress) return
        photoMutationInProgress = true
        photoActionError = null
        scope.launch {
            try {
                val changed = withContext(Dispatchers.IO) {
                    viewModel.photoRepository.updatePhotoPlacement(reportId, photoId, placement)
                }
                if (changed) {
                    photoReload++
                    reload()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                photoActionError = "Posisi foto belum tersimpan. Coba lagi."
            } finally {
                photoMutationInProgress = false
            }
        }
    }

    fun movePhoto(reportId: String, fromIndex: Int, toIndex: Int) {
        if (photoMutationInProgress) return
        val orderedIds = try {
            PhotoOrdering.move(detailPhotos.map { it.id }, fromIndex, toIndex)
        } catch (_: IllegalArgumentException) {
            return
        }
        photoMutationInProgress = true
        photoActionError = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    viewModel.photoRepository.reorderPhotos(reportId, orderedIds)
                }
                photoReload++
                reload()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                photoActionError = "Urutan foto belum tersimpan. Coba lagi."
            } finally {
                photoMutationInProgress = false
            }
        }
    }
    fun deleteReport(reportId: String) {
        if (deletionOperationInProgress) return
        deletionOperationInProgress = true
        deletionActionError = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    viewModel.deletionCoordinator.requestReportDeletion(reportId)
                }
                activeId = withContext(Dispatchers.IO) { repository.activeReportId() }
                detailReportId = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                deletionActionError = "Penghapusan belum dapat dijadwalkan. File sumber dan laporan lain tetap aman."
                val pending = withContext(Dispatchers.IO) {
                    repository.report(reportId)?.deleteState == "DELETE_PENDING"
                }
                if (pending) {
                    activeId = withContext(Dispatchers.IO) { repository.activeReportId() }
                    detailReportId = null
                }
            } finally {
                reportDeletionConfirmationId = null
                deletionOperationInProgress = false
                photoReload++
                reload()
            }
        }
    }

    fun deletePhoto(reportId: String, photoId: String) {
        if (deletionOperationInProgress || photoMutationInProgress) return
        deletionOperationInProgress = true
        deletionActionError = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    viewModel.deletionCoordinator.requestPhotoDeletion(reportId, photoId)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                deletionActionError =
                    "Foto belum dapat dikeluarkan. Foto asli dan PDF yang sudah disimpan tetap aman."
            } finally {
                photoDeletionConfirmationId = null
                photoDeletionConfirmationReportId = null
                deletionOperationInProgress = false
                photoReload++
                reload()
            }
        }
    }

    fun retryDeletion(reportId: String, photoId: String? = null) {
        if (deletionOperationInProgress) return
        deletionOperationInProgress = true
        deletionActionError = null
        scope.launch {
            try {
                viewModel.deletionCoordinator.retryPending(reportId, photoId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                deletionActionError =
                    "Penghapusan masih tertunda. Periksa penyimpanan lalu coba lagi; sumber eksternal tetap aman."
            } finally {
                deletionOperationInProgress = false
                photoReload++
                reload()
            }
        }
    }

    LaunchedEffect(saveResult) {
        when (val result = saveResult) {
            ReportSaveResult.Saved -> {
                val cameraDestination = pendingReportId?.takeIf { templatePickerFromCamera }
                selectedHomeTab = "REPORTS"
                selectedTemplateId = null
                selectedCustomTemplate = null
                detailReportId = null
                pendingReportId = null
                templatePickerFromCamera = false
                actionError = null
                saveNotice = null
                sessionWarning = null
                reload()
                if (cameraDestination != null) cameraReportId = cameraDestination
            }
            is ReportSaveResult.ValidationFailed -> actionError = result.message
            ReportSaveResult.SavedButSessionUnknown -> {
                // A saved draft is not proof that the active destination was persisted.
                selectedHomeTab = "REPORTS"
                selectedTemplateId = null
                selectedCustomTemplate = null
                detailReportId = null
                pendingReportId = null
                templatePickerFromCamera = false
                actionError = null
                sessionWarning = "Laporan tersimpan, tetapi sesi aktif belum dapat dipastikan. Pilih laporan sebelum mengambil foto."
                reload()
            }
            ReportSaveResult.OutcomeUnknown -> {
                actionError = "Status penyimpanan belum dapat dipastikan. Muat ulang daftar sebelum mencoba lagi."
            }
            null -> Unit
        }
        if (saveResult != null) viewModel.consumeSaveResult()
    }

    fun selectActive(reportId: String, failureMessage: String, onSuccess: (() -> Unit)? = null) {
        if (selectingReport || projectArchiveBusy) return
        val target = reports.firstOrNull { it.id == reportId && it.deleteState == "ACTIVE" }
        if (target == null || sessionLabel(target) != null) return
        val owner = projects.firstOrNull { it.id == target.projectId && !it.isArchived }
        if (owner == null) {
            selectionError = reportId to "Proyek tidak tersedia. Pilih proyek aktif terlebih dahulu."
            return
        }
        val projectAtTap = selectedProjectId
        val detailAtTap = detailReportId
        selectingReport = true
        selectionError = null
        scope.launch {
            try {
                repository.selectActiveReport(reportId)
                activeId = reportId
                activeSessionError = null
                saveNotice = null
                selectionError = null
                sessionWarning = null
                // An explicit selection from "Semua laporan" may cross projects. A late
                // callback, on the other hand, cannot pull the user back into a different job.
                if (selectedProjectId == projectAtTap && detailReportId == detailAtTap &&
                    !projectArchiveBusy && !detailFormOpen && previewReportId == null &&
                    watermarkSettingsReportId == null && photoViewerPhotoId == null &&
                    cameraReportId == null && projects.any { it.id == owner.id && !it.isArchived }
                ) {
                    if (owner.id != selectedProjectId) selectProject(owner, openDetails = false)
                    onSuccess?.invoke()
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                selectionError = reportId to failureMessage
            } finally {
                selectingReport = false
            }
        }
    }
    fun openDashboardCamera() {
        if (loading || projectArchiveBusy || selectingReport || cameraReportId != null) return
        if (loadError != null) {
            dashboardActionMessage = "Daftar laporan belum dapat dibaca. Muat ulang sebelum mengambil foto."
            return
        }
        if (activeSessionError != null) {
            dashboardActionMessage = "Sesi aktif belum dapat dibaca. Muat ulang sebelum mengambil foto."
            return
        }
        val activeReport = destinations.forTap(selectedProjectId, activeId).takeIf { dashboardReport != null }
        if (activeReport != null) {
            dashboardActionMessage = null
            cameraReportId = activeReport.id
        } else {
            // A photo always belongs to one report. Say so and let the operator choose, instead of
            // silently switching to the template gallery (which looked like a random jump).
            dashboardActionMessage = null
            cameraNeedsReport = true
        }
    }
    fun saveDefaultStaffName(value: String) {
        if (settingsSaving) return
        settingsSaving = true
        settingsSaveStatus = null
        settingsSaveError = null
        scope.launch {
            try {
                val normalized = value.trim()
                withContext(Dispatchers.IO) { appSettingsStore.saveDefaultStaffName(normalized) }
                defaultStaffName = normalized
                settingsSaveStatus = "Nama petugas default disimpan."
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                settingsSaveError = "Nama petugas default belum tersimpan. Coba lagi."
            } finally {
                settingsSaving = false
            }
        }
    }
    fun savePdfImageQuality(value: PdfImageQuality) {
        if (settingsSaving || value == pdfImageQuality) return
        settingsSaving = true
        settingsSaveStatus = null
        settingsSaveError = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) { appSettingsStore.savePdfImageQuality(value) }
                pdfImageQuality = value
                settingsLinks?.qualityChanged?.invoke(value)
                settingsSaveStatus = "Kualitas PDF default disimpan."
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                settingsSaveError = "Kualitas PDF default belum tersimpan. Coba lagi."
            } finally {
                settingsSaving = false
            }
        }
    }
    fun saveAppThemeMode(value: AppThemeMode) {
        if (settingsSaving || value == appThemeMode) return
        settingsSaving = true
        settingsSaveStatus = null
        settingsSaveError = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) { appSettingsStore.saveAppThemeMode(value) }
                onThemeModeChanged(value)
                settingsSaveStatus = "Tema tampilan disimpan."
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                settingsSaveError = "Tema tampilan belum tersimpan. Coba lagi."
            } finally {
                settingsSaving = false
            }
        }
    }
    fun saveDefaultPhotoWatermarkPreferences(value: DefaultPhotoWatermarkPreferences) {
        if (settingsSaving || value == defaultPhotoWatermarkPreferences) return
        settingsSaving = true
        settingsSaveStatus = null
        settingsSaveError = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    appSettingsStore.saveDefaultPhotoWatermarkPreferences(value)
                }
                defaultPhotoWatermarkPreferences = value
                settingsSaveStatus = "Default watermark laporan baru disimpan."
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                settingsSaveError = "Default watermark laporan baru belum tersimpan. Coba lagi."
            } finally {
                settingsSaving = false
            }
        }
    }
    fun completeOnboarding(staffName: String?) {
        if (onboardingSaving) return
        onboardingSaving = true
        onboardingError = null
        scope.launch {
            try {
                withContext(Dispatchers.IO) { appSettingsStore.completeOnboarding(staffName) }
                staffName?.trim()?.takeIf(String::isNotEmpty)?.let { defaultStaffName = it }
                onboardingCompleted = true
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                onboardingError = "Pengaturan awal belum tersimpan. Coba lagi."
            } finally {
                onboardingSaving = false
            }
        }
    }

    BackHandler(
        enabled = saving || selectedTemplateId != null || templatePicker || appSettingsOpen ||
            watermarkSettingsReportId != null || cameraReportId != null || previewReportId != null ||
            detailReportId != null || projectDetailOpen || selectedHomeTab != "HOME",
    ) {
        if (!saving) {
            when {
                previewReportId != null -> {
                    previewReportId = null
                    photoReload++
                    reload()
                }
                watermarkSettingsReportId != null -> watermarkSettingsReportId = null
                cameraReportId != null -> closeCamera()
                selectedTemplateId != null -> {
                    selectedTemplateId = null
                    selectedCustomTemplate = null
                    pendingReportId = null
                    templatePicker = true
                    actionError = null
                }
                templatePicker -> {
                    templatePicker = false
                    templatePickerFromCamera = false
                    actionError = null
                    if (initialReportTool == ReportTool.TEMPLATES) onExitToReports?.invoke()
                    else if (selectedHomeTab == "TEMPLATES") selectedHomeTab = "HOME"
                }
                appSettingsOpen -> {
                    appSettingsOpen = false
                    if (initialReportTool == ReportTool.SETTINGS) onExitToReports?.invoke()
                    else selectedHomeTab = "HOME"
                }
                detailReportId != null -> {
                    detailReportId = null
                    actionError = null
                    if (initialReportId != null && !projectDetailOpen) onExitToReports?.invoke()
                }
                projectDetailOpen -> projectDetailOpen = false
                else -> {
                    onExitToReports?.invoke()
                    selectedHomeTab = "HOME"
                    detailReportId = null
                    actionError = null
                }
            }
        }
    }
    if (onboardingAllowed && !onboardingStatusLoaded) {
        Column(
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(24.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text("Menyiapkan FotoLapor…", modifier = Modifier.testTag("onboarding-loading"))
        }
        return
    }
    if (onboardingAllowed && onboardingStatusLoaded && !onboardingCompleted && loading) {
        Column(
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(24.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text("Menyiapkan FotoLapor…", modifier = Modifier.testTag("onboarding-loading"))
        }
        return
    }
    if (onboardingAllowed && onboardingStatusLoaded && !onboardingCompleted &&
        !loading && loadError == null && reports.isEmpty()
    ) {
        OnboardingScreen(
            defaultStaffName = defaultStaffName,
            saving = onboardingSaving,
            error = onboardingError,
            onContinue = { completeOnboarding(it) },
            onSkip = { completeOnboarding(null) },
        )
        return
    }
    // Keep the offset beneath the viewer, form and preview, but never carry it to a different list.
    val listRoute = when {
        cameraReportId != null -> "camera:$cameraReportId"
        detailReportId != null -> "report:$detailReportId"
        projectDetailOpen -> "project:$selectedProjectId"
        selectedHomeTab == "HOME" -> "home:$selectedProjectId"
        else -> selectedHomeTab
    }
    val reportListState = key(listRoute) { rememberLazyListState() }
    if (detailFormOpen) {
        val formReport = detail
        if (formReport != null) {
            val formFields = reportTemplateFields?.takeIf { it.reportId == formReport.id }?.fields.orEmpty()
            val formSaved = reportTemplateFields?.takeIf { it.reportId == formReport.id }?.values.orEmpty()
            com.fotolapor.poc.report.ui.ReportDetailScreen(
                report = formReport,
                fields = formFields,
                savedValues = formSaved,
                fieldsError = reportFieldValuesError ?: reportTemplateFieldsError,
                fieldsLoading = detailReportId != null && reportTemplateFields == null &&
                    reportTemplateFieldsError == null,
                savingBasic = reportDetailsSaving,
                basicError = reportDetailsError?.takeIf { it.first == formReport.id }?.second,
                savingFields = reportFieldValuesSaving,
                onBack = { detailFormOpen = false },
                onSave = { title, jobDate, staffName, locationText, notes, values ->
                    saveReportEverything(
                        report = formReport,
                        title = title,
                        jobDate = jobDate,
                        staffName = staffName,
                        locationText = locationText,
                        notes = notes,
                        fields = formFields,
                        values = values,
                    )
                },
            )
            return
        }
    }
    val viewerPhoto = photoViewerPhotoId?.let { id -> detailPhotos.firstOrNull { it.id == id } }
    if (viewerPhoto != null) {
        val viewerIndex = detailPhotos.indexOfFirst { it.id == viewerPhoto.id }.coerceAtLeast(0)
        PhotoViewerScreen(
            photo = viewerPhoto,
            photoRepository = viewModel.photoRepository,
            index = viewerIndex,
            photoCount = detailPhotos.size,
            categoryOptions = photoCategoryOptions,
            onCategoryChange = { categoryId ->
                savePhotoMetadata(viewerPhoto.reportId, viewerPhoto.id, categoryId, viewerPhoto.caption)
            },
            onCaptionSave = { caption ->
                savePhotoMetadata(viewerPhoto.reportId, viewerPhoto.id, viewerPhoto.categoryId, caption)
            },
            pairCandidates = matchingPhotoChoices(detailPhotos, viewerPhoto),
            onPairPhoto = { counterpartId ->
                val beforeId = if (viewerPhoto.categoryId == "BEFORE") viewerPhoto.id else counterpartId
                val afterId = if (viewerPhoto.categoryId == "AFTER") viewerPhoto.id else counterpartId
                pairPhotos(viewerPhoto.reportId, beforeId, afterId)
            },
            onUnpairPhoto = { unpairPhoto(viewerPhoto.reportId, viewerPhoto.id) },
            onMoveUp = { movePhoto(viewerPhoto.reportId, viewerIndex, viewerIndex - 1) },
            onMoveDown = { movePhoto(viewerPhoto.reportId, viewerIndex, viewerIndex + 1) },
            onPlacementChange = { placement ->
                savePhotoPlacement(viewerPhoto.reportId, viewerPhoto.id, placement)
            },
            onWatermarkSettings = {
                photoViewerPhotoId = null
                watermarkSettingsReportId = viewerPhoto.reportId
            },
            onClose = { photoViewerPhotoId = null },
            onDelete = {
                photoDeletionConfirmationReportId = viewerPhoto.reportId
                photoDeletionConfirmationId = viewerPhoto.id
                deletionActionError = null
                photoViewerPhotoId = null
            },
        )
        return
    }
    if (previewReportId != null) {
        ReportPreviewScreen(
            reportId = requireNotNull(previewReportId),
            defaultPdfImageQuality = pdfImageQuality,
            reportRepository = repository,
            photoRepository = viewModel.photoRepository,
            databaseName = viewModel.databaseName,
            templateStoreDirectory = templateStoreDirectory,
            destinationPickerResult = viewModel.productPdfDestinationPickerResult,
            onDestinationPickerResultConsumed = viewModel::consumeProductPdfDestinationPickerResult,
            onLaunchProductPdfDestination = onLaunchProductPdfDestination,
            onBack = {
                previewReportId = null
                photoReload++
                reload()
            },
        )
        return
    }
    val watermarkReport = reports.firstOrNull { it.id == watermarkSettingsReportId && it.deleteState == "ACTIVE" }
    if (watermarkReport != null) {
        PhotoWatermarkSettingsScreen(
            reportId = watermarkReport.id,
            reportTitle = watermarkReport.title,
            photoRepository = viewModel.photoRepository,
            onCancel = { watermarkSettingsReportId = null },
            onSaved = {
                watermarkSettingsReportId = null
                photoReload++
                reload()
            },
        )
        return
    }
    if (appSettingsOpen) {
        val activeReport = dashboardReport
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                AppSettingsScreen(
                    links = settingsLinks,
                    defaultStaffName = defaultStaffName,
                    defaultPdfImageQuality = pdfImageQuality,
                    themeMode = appThemeMode,
                    defaultWatermarkPreferences = defaultPhotoWatermarkPreferences,
                    activeReportTitle = activeReport?.title,
                    saving = settingsSaving,
                    saveStatus = settingsSaveStatus,
                    saveError = settingsSaveError,
                    onDefaultStaffEdited = {
                        settingsSaveStatus = null
                        settingsSaveError = null
                    },
                    onSaveDefaultStaffName = ::saveDefaultStaffName,
                    onSavePdfImageQuality = ::savePdfImageQuality,
                    onSaveAppThemeMode = ::saveAppThemeMode,
                    onSaveDefaultPhotoWatermarkPreferences = ::saveDefaultPhotoWatermarkPreferences,
                    onOpenActiveWatermarkSettings = {
                        activeReport?.let {
                            appSettingsOpen = false
                            watermarkSettingsReportId = it.id
                        }
                    },
                    onBack = {
                        appSettingsOpen = false
                        if (onExitToReports != null) onExitToReports()
                        else selectedHomeTab = "HOME"
                    },
                )
            }
            if (onExitToReports == null) FotoLaporBottomNavigation(
                selectedDestination = "SETTINGS",
                onSelect = { destination ->
                    if (destination != "SETTINGS") {
                        appSettingsOpen = false
                        projectDetailOpen = false
                        selectedHomeTab = destination
                        if (destination == "TEMPLATES") {
                            templatePicker = true
                            actionError = null
                            dashboardActionMessage = null
                        }
                    }
                },
                onCamera = {
                    appSettingsOpen = false
                    selectedHomeTab = "HOME"
                    openDashboardCamera()
                },
            )
        }
        return
    }
    if (templatePicker) {
        TemplateSelectionFlowScreen(
            contextNote = if (templatePickerFromCamera) {
                "Pilih bentuk laporan. Setelah laporan dibuat, kamera langsung dibuka untuk laporan tersebut."
            } else {
                null
            },
            viewModel = viewModel,
            mainNavigation = if (onExitToReports != null) null else ({
                FotoLaporBottomNavigation(
                    selectedDestination = "TEMPLATES",
                    onSelect = { destination ->
                        if (destination != "TEMPLATES") {
                            templatePicker = false
                            templatePickerFromCamera = false
                            actionError = null
                            dashboardActionMessage = null
                            if (destination == "SETTINGS") {
                                appSettingsOpen = true
                            } else {
                                appSettingsOpen = false
                                projectDetailOpen = false
                                selectedHomeTab = destination
                            }
                        }
                    },
                    onCamera = {
                        templatePicker = false
                        templatePickerFromCamera = false
                        appSettingsOpen = false
                        selectedHomeTab = "HOME"
                        openDashboardCamera()
                    },
                )
            }),
            onBuiltInSelected = { template ->
                selectedCustomTemplate = null
                selectedTemplateId = template.id
                templatePicker = false
                pendingReportId = UUID.randomUUID().toString()
                title = ""
                date = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())
                staff = defaultStaffName
                location = ""
                actionError = null
            },
            onCustomSelected = { template ->
                selectedCustomTemplate = template
                selectedTemplateId = template.id
                templatePicker = false
                pendingReportId = UUID.randomUUID().toString()
                title = ""
                date = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())
                staff = defaultStaffName
                location = ""
                actionError = null
            },
            onBack = {
                templatePicker = false
                templatePickerFromCamera = false
                actionError = null
                if (initialReportTool == ReportTool.TEMPLATES) onExitToReports?.invoke()
                else if (selectedHomeTab == "TEMPLATES") selectedHomeTab = "HOME"
            },
        )
        return
    }
    projectToArchive?.let { project ->
        AlertDialog(
            onDismissRequest = { if (!projectArchiveBusy) projectToArchive = null },
            title = { Text("Arsipkan proyek?") },
            text = { Text("Laporan dan foto di ${project.name} tetap tersimpan dan dapat dibuka kembali.") },
            confirmButton = {
                TextButton(
                    enabled = !projectArchiveBusy,
                    modifier = Modifier.testTag("project-archive-confirm"),
                    onClick = { changeProjectArchive(project.id, true) },
                ) { Text("Arsipkan") }
            },
            dismissButton = {
                TextButton(enabled = !projectArchiveBusy, onClick = { projectToArchive = null }) {
                    Text("Batal")
                }
            },
        )
    }
    if (cameraNeedsReport) {
        val canChoose = destinations.candidates.isNotEmpty()
        AlertDialog(
            onDismissRequest = { cameraNeedsReport = false },
            title = { Text("Foto harus masuk ke satu laporan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Kamera tidak menyimpan foto lepas. Pilih laporan yang akan menerima foto ini, " +
                            "atau buat laporan baru dulu.",
                    )
                    Text(
                        when {
                            destinations.projectName != null && canChoose ->
                                "Pilih laporan dari proyek ${destinations.projectName}."
                            destinations.projectName != null ->
                                "Belum ada laporan aktif di proyek ${destinations.projectName}."
                            selectedProjectId != null ->
                                "Proyek ini tidak aktif. Pilih proyek lain atau pulihkan proyek terlebih dahulu."
                            canChoose -> "Belum ada laporan aktif. Pilih laporan yang sudah ada."
                            else -> "Buat laporan untuk mulai mengambil foto."
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        cameraNeedsReport = false
                        templatePickerFromCamera = true
                        templatePicker = true
                        actionError = null
                        dashboardActionMessage = null
                    },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("camera-needs-report-create"),
                ) { Text(if (canChoose) "Laporan baru" else "Buat laporan baru") }
            },
            dismissButton = {
                if (canChoose) {
                    TextButton(
                        onClick = {
                            cameraNeedsReport = false
                            // "Semua laporan" is intentionally global. A scoped camera choice is not.
                            projectDetailOpen = selectedProjectId != null
                            selectedHomeTab = if (projectDetailOpen) "HOME" else "REPORTS"
                        },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("camera-needs-report-choose"),
                    ) { Text("Pilih laporan") }
                } else {
                    TextButton(
                        onClick = { cameraNeedsReport = false },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) { Text("Batal") }
                }
            },
        )
    }
    if (projectDialogOpen) {
        AlertDialog(
            onDismissRequest = { if (!projectSaving) projectDialogOpen = false },
            title = { Text("Buat proyek") },
            text = {
                Column {
                    OutlinedTextField(
                        value = projectName,
                        onValueChange = { projectName = it; projectError = null },
                        label = { Text("Nama proyek") },
                        singleLine = true,
                        enabled = !projectSaving,
                        modifier = Modifier.testTag("project-name"),
                    )
                    projectError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = !projectSaving,
                    modifier = Modifier.testTag("project-save"),
                    onClick = {
                        if (!projectSaving) {
                            projectSaving = true
                            projectError = null
                            scope.launch {
                                try {
                                    val project = repository.createProject(projectName)
                                    projects = repository.allProjects()
                                    archivedProjects = repository.archivedProjects()
                                    selectProject(project, openDetails = false)
                                    projectName = ""
                                    projectDialogOpen = false
                                    actionError = null
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (failure: IllegalArgumentException) {
                                    projectError = failure.message ?: "Periksa nama proyek."
                                } catch (_: Exception) {
                                    projectError = "Proyek belum dapat disimpan atau dimuat. Coba muat ulang daftar."
                                } finally {
                                    projectSaving = false
                                }
                            }
                        }
                    },
                ) { Text("Simpan proyek") }
            },
            dismissButton = {
                TextButton(enabled = !projectSaving, onClick = { projectDialogOpen = false }) {
                    Text("Batal")
                }
            },
        )
    }


    val showBottomNavigation = cameraReportId == null && selectedTemplateId == null &&
        detailReportId == null && watermarkSettingsReportId == null && previewReportId == null &&
        !templatePicker && !appSettingsOpen
    if (selectedTemplateId != null) {
        val customTemplate = selectedCustomTemplate?.takeIf { it.id == selectedTemplateId }
        val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
        val focus = androidx.compose.ui.platform.LocalFocusManager.current
        // No local BackHandler here: an always-enabled handler that only hides
        // the keyboard would shadow the top-level handler and trap system
        // BACK in the form. Navigation back is handled at the top level.
        Column(
            modifier = Modifier.fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState())
                .padding(16.dp)
                .testTag("report-home-list"),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                shape = RoundedCornerShape(24.dp),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        "TEMPLATE PILIHAN",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Text(
                        customTemplate?.name ?: selected?.name.orEmpty(),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    if (customTemplate != null) {
                        Text(
                            "Template kustom · schema ${customTemplate.schemaVersion} · revisi ${customTemplate.contentRevision}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    var projectMenuOpen by remember { mutableStateOf(false) }
                    Text(
                        selectedProject?.let { "Proyek aktif: ${it.name}" }
                            ?: "Belum ada proyek dipilih",
                        modifier = Modifier.testTag("report-project"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Box(Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { projectMenuOpen = true },
                            enabled = !saving && projects.any { !it.isArchived },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .testTag("create-project-picker"),
                        ) {
                            Text(if (selectedProject == null) "Pilih proyek" else "Ganti proyek")
                        }
                        DropdownMenu(
                            expanded = projectMenuOpen,
                            onDismissRequest = { projectMenuOpen = false },
                        ) {
                            projects.filter { !it.isArchived }.forEach { project ->
                                DropdownMenuItem(
                                    text = { Text(project.name) },
                                    onClick = {
                                        selectProject(project, openDetails = projectDetailOpen)
                                        projectMenuOpen = false
                                        actionError = null
                                    },
                                    modifier = Modifier.testTag("create-project-option-${project.id}"),
                                )
                            }
                        }
                    }
                    if (!loading && projects.none { !it.isArchived }) {
                        Text(
                            "Belum ada proyek aktif. Buat proyek tanpa meninggalkan draf ini.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("create-project-empty"),
                        )
                        OutlinedButton(
                            onClick = {
                                projectName = ""
                                projectError = null
                                projectDialogOpen = true
                            },
                            enabled = !saving && !projectSaving,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .testTag("create-project-inline"),
                        ) { Text("Buat proyek") }
                    }
                }
            }
            Text("Isi informasi pekerjaan. Draf disimpan di perangkat ini.",
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            metadataForm(
                title = title,
                onTitle = { title = it; actionError = null },
                date = date,
                onDate = { date = it; actionError = null },
                staff = staff,
                onStaff = { staff = it; actionError = null },
                location = location,
                onLocation = { location = it; actionError = null },
                error = actionError,
                saving = saving,
                onSave = {
                    val projectId = projects.firstOrNull { it.id == selectedProjectId && !it.isArchived }?.id
                    val reportId = pendingReportId ?: UUID.randomUUID().toString()
                    if (projectId == null) {
                        actionError = "Pilih atau buat proyek sebelum menyimpan laporan."
                    } else if (customTemplate != null) {
                        viewModel.saveCustomDraft(
                            projectId = projectId,
                            templateId = customTemplate.id,
                            title = title,
                            jobDate = date,
                            staffName = staff,
                            locationText = location.takeIf { it.isNotBlank() },
                            reportId = reportId,
                            defaultWatermarkPreferences = defaultPhotoWatermarkPreferences,
                        )
                    } else {
                        selected?.let { template ->
                            viewModel.saveDraft(
                                projectId = projectId,
                                template = template,
                                title = title,
                                jobDate = date,
                                staffName = staff,
                                locationText = location.takeIf { it.isNotBlank() },
                                reportId = reportId,
                                defaultWatermarkPreferences = defaultPhotoWatermarkPreferences,
                            )
                        }
                    }
                },
            )
            OutlinedButton(
                onClick = {
                    selectedTemplateId = null
                    selectedCustomTemplate = null
                    templatePicker = true
                    actionError = null
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text("Ganti template") }
            Spacer(Modifier.height(160.dp))
        }
        return
    }
    val compactDashboard = useCompactFieldLayout()
    val isDashboard = onExitToReports == null && selectedHomeTab == "HOME" && !projectDetailOpen &&
        detailReportId == null && cameraReportId == null && watermarkSettingsReportId == null
    val projectList = selectedHomeTab == "PROJECTS" && !projectDetailOpen &&
        detailReportId == null && cameraReportId == null && watermarkSettingsReportId == null
    val activeTitle = dashboardReport?.let { report ->
        if (selectedProjectId == null) "${destinations.activeProjectName} · ${report.title}" else report.title
    }
    val openTemplates: () -> Unit = {
        templatePicker = true
        actionError = null
        dashboardActionMessage = null
    }
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().imePadding()) {
        LazyColumn(
            state = reportListState,
            modifier = Modifier.weight(1f)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(
                    horizontal = if (cameraReportId == null) 16.dp else 0.dp,
                    vertical = if (cameraReportId == null) 12.dp else 0.dp,
                )
                .testTag("report-home-list"),
            verticalArrangement = Arrangement.spacedBy(if (cameraReportId == null) 12.dp else 0.dp),
        ) {
        if (cameraReportId == null) {
            if (onExitToReports != null && detailReportId == null && !projectDetailOpen) {
                item {
                    TextButton(onClick = onExitToReports,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("workspace-back-to-reports")) {
                        Text("Kembali ke Laporan")
                    }
                }
            }
            if (isDashboard) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (!compactDashboard) {
                            Surface(shape = RoundedCornerShape(11.dp), color = MaterialTheme.colorScheme.primary) {
                                Box(Modifier.size(38.dp), contentAlignment = Alignment.Center) {
                                    FieldCameraIcon()
                                }
                            }
                        }
                        Column(Modifier.weight(1f)) {
                            Text("FotoLapor", style = MaterialTheme.typography.headlineMedium)
                            Text(
                                if (compactDashboard) "Data offline" else "Tersimpan offline di perangkat ini",
                                modifier = Modifier.testTag("dashboard-storage-status"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        androidx.compose.material3.IconButton(
                            onClick = {
                                appSettingsOpen = true
                                selectedHomeTab = "SETTINGS"
                                settingsSaveStatus = null
                                settingsSaveError = null
                            },
                            modifier = Modifier.testTag("dashboard-settings"),
                        ) {
                            Icon(Icons.Filled.Settings, contentDescription = "Pengaturan",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            if (projectDetailOpen && selectedProject != null && detailReportId == null &&
                watermarkSettingsReportId == null && selectedTemplateId == null
            ) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(24.dp),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                "PROYEK",
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelMedium,
                            )
                            Text("Detail proyek", style = MaterialTheme.typography.titleLarge)
                            Text(
                                selectedProject.name,
                                modifier = Modifier.testTag("project-detail-title"),
                                style = MaterialTheme.typography.headlineSmall,
                            )
                            Text(
                                if (selectedProject.isArchived) {
                                    "Terarsip · ${reports.count { it.projectId == selectedProject.id }} laporan"
                                } else {
                                    "${reports.count { it.projectId == selectedProject.id }} laporan"
                                },
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    }
                }
                if (onExitToReports == null) item {
                    Button(
                        enabled = !selectedProject.isArchived,
                        onClick = {
                            templatePicker = true
                            actionError = null
                            dashboardActionMessage = null
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                            .testTag("project-detail-create-report"),
                    ) {
                        Text(if (selectedProject.isArchived) "Pulihkan proyek untuk membuat laporan"
                        else "Buat laporan")
                    }
                }
                item {
                    OutlinedButton(
                        onClick = { projectDetailOpen = false },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("project-detail-back"),
                    ) { Text("Kembali ke proyek") }
                }
            } else if (detailReportId == null && watermarkSettingsReportId == null && selectedTemplateId == null) {
                if (projectList) {
                    item {
                        Text("Proyek", modifier = Modifier.testTag("project-list-title"),
                            style = MaterialTheme.typography.headlineMedium)
                    }
                }
                if (isDashboard || projectList) {
                    val projectSummary: @Composable () -> Unit = {
                        Text(
                            selectedProject?.let { "Proyek aktif: ${it.name}" } ?: "Belum ada proyek dipilih",
                            modifier = Modifier.testTag("active-project"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = if (compactDashboard) Int.MAX_VALUE else 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (isDashboard && activeTitle != null) {
                            Text(
                                "Laporan: $activeTitle",
                                modifier = Modifier.testTag("dashboard-active-report"),
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = if (compactDashboard) Int.MAX_VALUE else 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                    val createProjectLink: @Composable () -> Unit = {
                        TextButton(
                            onClick = {
                                projectName = ""
                                projectError = null
                                projectDialogOpen = true
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                                .semantics { contentDescription = "Buat proyek baru" }
                                .testTag("project-create"),
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null)
                            Text("Proyek")
                        }
                    }
                    if (compactDashboard) {
                        // Let long names scroll instead of pinning a tall block over the actions.
                        item {
                            Column(Modifier.fillMaxWidth()) {
                                projectSummary()
                                createProjectLink()
                            }
                        }
                    } else {
                        stickyHeader {
                            Row(
                                modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Column(Modifier.weight(1f)) { projectSummary() }
                                createProjectLink()
                            }
                        }
                    }
                    projectLoadError?.let { message ->
                        item {
                            Text(message, color = MaterialTheme.colorScheme.error)
                            OutlinedButton(onClick = ::reload) { Text("Muat ulang proyek") }
                        }
                    }
                }
                if (isDashboard) {
                    item {
                        DashboardActions(
                            activeTitle = activeTitle,
                            cameraEnabled = !loading && !projectArchiveBusy && !selectingReport,
                            onCapture = ::openDashboardCamera,
                            onCreate = openTemplates,
                        )
                    }
                    dashboardActionMessage?.let { message ->
                        item {
                            Text(
                                message,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.testTag("dashboard-action-message")
                                    .semantics { liveRegion = LiveRegionMode.Polite },
                            )
                        }
                    }
                    item {
                        val allReports: @Composable (Modifier) -> Unit = { modifier ->
                            TextButton(
                                onClick = { selectedHomeTab = "REPORTS" },
                                modifier = modifier.heightIn(min = 48.dp).testTag("dashboard-all-reports"),
                            ) { Text("Lihat semua laporan") }
                        }
                        if (compactDashboard) {
                            Column(Modifier.fillMaxWidth()) {
                                Text("Laporan terbaru", style = MaterialTheme.typography.titleLarge)
                                allReports(Modifier)
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text("Laporan terbaru", modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.titleLarge)
                                allReports(Modifier.weight(1f, fill = false))
                            }
                        }
                    }
                } else if (selectedHomeTab == "REPORTS") {
                    item { Text("Semua laporan", style = MaterialTheme.typography.headlineMedium) }
                }
            } else if (detailReportId == null) {
                item { Text("Laporan", style = MaterialTheme.typography.titleLarge) }
            }
        }
        (sessionWarning ?: saveNotice)?.takeIf { cameraReportId == null }?.let { message ->
            item {
                Text(
                    message,
                    color = if (sessionWarning != null) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("report-save-notice").semantics {
                        liveRegion = LiveRegionMode.Polite
                    },
                )
            }
        }
        activeSessionError?.let { message ->
            item {
                Text(
                    message,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("active-session-error").semantics {
                        liveRegion = LiveRegionMode.Polite
                    },
                )
            }
            item {
                OutlinedButton(
                    onClick = ::reload,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text("Muat ulang sesi aktif") }
            }
        }
        viewModel.deletionRecoveryError?.let { message ->
            item {
                Text(
                    message,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
        deletionActionError?.let { message ->
            item {
                Text(
                    message,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }

        val visibleReports = if (selectedHomeTab == "REPORTS" && !projectDetailOpen) {
            reports
        } else {
            selectedProjectId?.let { projectId -> reports.filter { it.projectId == projectId } } ?: reports
        }
        when {
            cameraReportId != null -> {
                // Keep the original ID pinned; a refresh must never substitute another report.
                val cameraReport = destinations.active?.takeIf {
                    it.id == cameraReportId && it.id == activeId &&
                        (selectedProjectId == null || it.projectId == selectedProjectId) &&
                        loadError == null && activeSessionError == null && sessionWarning == null
                }
                if (cameraReport == null && loading) {
                    item { Text("Menyiapkan laporan kamera.") }
                } else if (cameraReport == null) {
                    item {
                        Text("Laporan kamera tidak tersedia. Pilih laporan aktif terlebih dahulu.")
                        OutlinedButton(onClick = ::closeCamera) { Text("Kembali ke laporan") }
                    }
                } else {
                    item {
                        Box(Modifier.fillParentMaxSize()) {
                            CameraCaptureScreen(
                                report = cameraReport,
                                projectName = (projects + archivedProjects)
                                    .firstOrNull { it.id == cameraReport.projectId }?.name,
                                photoRepository = viewModel.photoRepository,
                                lifecycleOwner = lifecycleOwner,
                                onBack = ::closeCamera,
                                onOpenPhoto = { photoId ->
                                    detailReportId = cameraReport.id
                                    // Refresh detailPhotos: capture added a photo after the
                                    // detail list was loaded, and the viewer resolves the
                                    // photo from detailPhotos (stale-empty here otherwise).
                                    photoReload++
                                    photoViewerPhotoId = photoId
                                },
                            )
                        }
                    }
                }
            }

            detailReportId != null && detail != null -> {
                val report = requireNotNull(detail)
                val reportProject = report.projectId?.let { projectId ->
                    (projects + archivedProjects).firstOrNull { it.id == projectId }
                }
                val projectName = reportProject?.name
                val isActive = activeId == report.id
                val captureAvailable = reportProject?.isArchived == false && report.deleteState == "ACTIVE"
                val loadedFields = reportTemplateFields?.takeIf { it.reportId == report.id }
                val fieldDefs = loadedFields?.fields.orEmpty()
                val fieldValues = loadedFields?.values.orEmpty()
                val fieldsUnavailable = reportTemplateFieldsError != null || reportFieldValuesError != null
                val missingRequired = fieldDefs.count { it.required && fieldValues[it.fieldId].isNullOrBlank() }
                val missingBasic = listOf(report.title, report.jobDate, report.staffName)
                    .count { it.isBlank() }
                val missingCount = missingRequired + missingBasic
                val statusLabel = when (report.status.uppercase()) {
                    "DRAFT" -> "Draf"
                    "SAVED", "ACTIVE" -> "Tersimpan"
                    else -> report.status.lowercase().replaceFirstChar { it.uppercase() }
                }

                item {
                    com.fotolapor.poc.report.ui.WorkspaceHeader(
                        title = report.title,
                        context = listOfNotNull(projectName, dayLabel(report.jobDate)).joinToString(" · "),
                        onOpenProject = reportProject?.let { project ->
                            {
                                detailReportId = null
                                selectedHomeTab = "PROJECTS"
                                actionError = null
                                openProject(project)
                            }
                        },
                        statusText = statusLabel,
                        statusTone = when {
                            fieldsUnavailable -> com.fotolapor.poc.report.ui.StatusTone.Attention
                            statusLabel == "Draf" || loadedFields == null || missingCount > 0 ->
                                com.fotolapor.poc.report.ui.StatusTone.Draft
                            else -> com.fotolapor.poc.report.ui.StatusTone.Ready
                        },
                        onBack = {
                            detailFormOpen = false
                            detailReportId = null
                            actionError = null
                            if (initialReportId != null && !projectDetailOpen) onExitToReports?.invoke()
                        },
                    ) { dismiss ->
                        com.fotolapor.poc.report.ui.MenuAction("Detail laporan") {
                            dismiss()
                            detailFormOpen = true
                        }
                        com.fotolapor.poc.report.ui.MenuAction("Pengaturan watermark foto") {
                            dismiss()
                            watermarkSettingsReportId = report.id
                        }
                        com.fotolapor.poc.report.ui.MenuAction("Impor foto dari galeri") {
                            dismiss()
                            photoPickerReportId = report.id
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        }
                        if (!isActive && captureAvailable) {
                            com.fotolapor.poc.report.ui.MenuAction("Jadikan laporan aktif") {
                                dismiss()
                                selectActive(
                                    report.id,
                                    "Laporan tidak dapat dijadikan sesi aktif. Kembali ke daftar lalu coba lagi.",
                                )
                            }
                        }
                        com.fotolapor.poc.report.ui.MenuAction(
                            "Hapus laporan",
                            destructive = true,
                            enabled = !deletionOperationInProgress,
                        ) {
                            dismiss()
                            reportDeletionConfirmationId = report.id
                            deletionActionError = null
                        }
                    }
                }

                val captureError = if (!captureAvailable) {
                    "Kamera memerlukan proyek dan laporan aktif."
                } else {
                    selectionError?.takeIf { it.first == report.id }?.second
                }
                captureError?.let { message ->
                    item {
                        Text(
                            message,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("active-selection-error-${report.id}")
                                .semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                }
                item {
                    com.fotolapor.poc.report.ui.WorkspaceActions(
                        captureEnabled = captureAvailable && !selectingReport && !projectArchiveBusy,
                        onCapture = {
                            // This button lives in this report's workspace, so the
                            // destination is explicit: activate, then open the camera.
                            if (isActive && activeId == report.id && sessionWarning == null) {
                                if (reportProject != null && reportProject.id != selectedProjectId) {
                                    selectProject(reportProject, openDetails = false)
                                }
                                cameraReportId = report.id
                            } else {
                                selectActive(
                                    report.id,
                                    "Laporan tidak dapat dijadikan sesi aktif. Kembali ke daftar lalu coba lagi.",
                                ) { cameraReportId = report.id }
                            }
                        },
                        onPreview = { previewReportId = report.id },
                    )
                }

                item {
                    com.fotolapor.poc.report.ui.DetailEntryRow(
                        title = "Detail laporan",
                        summary = when {
                            fieldsUnavailable -> "Periksa isian laporan"
                            loadedFields == null -> "Memuat informasi…"
                            missingCount > 0 -> "$missingCount informasi belum diisi"
                            else -> "Informasi lengkap · ${report.staffName}"
                        },
                        needsAttention = fieldsUnavailable || missingCount > 0,
                        onClick = { detailFormOpen = true },
                        modifier = Modifier.testTag("edit-report-details"),
                    )
                }

                if (detailPhotos.isEmpty()) {
                    item {
                        com.fotolapor.poc.report.ui.EmptyPhotosState(
                            onImport = {
                                photoPickerReportId = report.id
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                )
                            },
                        )
                    }
                } else {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                "Foto · ${detailPhotos.size}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            TextButton(
                                onClick = {
                                    photoPickerReportId = report.id
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                },
                                enabled = importProgress?.inProgress != true,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("import-photos"),
                            ) { Text("Impor") }
                        }
                    }
                    itemsIndexed(
                        items = detailPhotos.chunked(2),
                        key = { _, row -> row.joinToString("-") { it.id } },
                    ) { rowIndex, rowPhotos ->
                        com.fotolapor.poc.report.ui.WorkspacePhotoRow(
                            photos = rowPhotos,
                            startIndex = rowIndex * 2,
                            total = detailPhotos.size,
                            onOpen = { photoViewerPhotoId = it.id },
                        ) { photo, index ->
                            PhotoStripThumb(
                                photo = photo,
                                index = index,
                                photoRepository = viewModel.photoRepository,
                                modifier = Modifier.fillMaxSize(),
                            )
                        }
                    }
                    item {
                        Text(
                            "Ketuk foto untuk mengatur kategori, catatan atau urutan.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                importProgress?.takeIf { it.reportId == report.id }?.let { progress ->
                    item {
                        Text(
                            progress.toUserMessage(),
                            modifier = Modifier.testTag("photo-import-status").semantics {
                                liveRegion = LiveRegionMode.Polite
                            },
                            color = if (progress.failedCount > 0) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                        )
                    }
                }
                if (photoListError) {
                    item {
                        Text("Foto laporan belum dapat dibaca.", color = MaterialTheme.colorScheme.error)
                        OutlinedButton(
                            onClick = { photoReload++ },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        ) { Text("Coba muat ulang foto") }
                    }
                }
                photoCategoryError?.let { message ->
                    item {
                        Text(
                            message,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.testTag("photo-category-load-error"),
                        )
                    }
                }
                photoActionError?.let { message ->
                    item {
                        Text(
                            message,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                        )
                    }
                }
                if (pendingDeletionPhotos.isNotEmpty()) {
                    item {
                        ReportDeletionStatus(
                            reportId = report.id,
                            retryEnabled = !deletionOperationInProgress,
                            onRetry = { retryDeletion(report.id) },
                            onCompleted = { photoReload++; reload() },
                        )
                    }
                    items(items = pendingDeletionPhotos, key = { photo -> "deleting-${photo.id}" }) { photo ->
                        Text(
                            "Foto ${photo.sortOrder + 1} menunggu penghapusan.",
                            modifier = Modifier.testTag("photo-delete-pending-${photo.id}"),
                        )
                    }
                }
                deletionActionError?.let { message -> item { Text(message, color = MaterialTheme.colorScheme.error) } }
                item { Spacer(Modifier.height(96.dp)) }
            }

            loading -> item { Text("Memuat laporan…") }
            loadError != null -> {
                item { Text(requireNotNull(loadError), color = MaterialTheme.colorScheme.error) }
                item {
                    Button(
                        onClick = ::reload,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                    ) { Text("Muat ulang daftar") }
                }
            }
            projectList -> {
                if (projects.isEmpty()) {
                    item { Text("Belum ada proyek. Tekan + untuk membuat proyek pertama.") }
                }
            }
            isDashboard && visibleReports.isEmpty() -> {
                item {
                    Surface(color = MaterialTheme.colorScheme.surface, shape = MaterialTheme.shapes.medium) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text("Belum ada laporan", style = MaterialTheme.typography.titleMedium)
                            Text("Mulai dari template, lalu tambahkan foto pekerjaan.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                            TextButton(onClick = openTemplates, modifier = Modifier.heightIn(min = 48.dp)
                                .testTag("dashboard-template-library")) { Text("Pilih template bawaan") }
                        }
                    }
                }
            }
            visibleReports.isEmpty() -> {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(18.dp),
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("Belum ada laporan", style = MaterialTheme.typography.titleMedium)
                            if (onExitToReports != null) {
                                Text("Mulai laporan baru dari tab Laporan.")
                                OutlinedButton(
                                    onClick = onExitToReports,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                ) { Text("Kembali ke Laporan") }
                            } else {
                                Text("Buat laporan dari template bawaan. Draf tersimpan di perangkat ini.")
                                Button(
                                    onClick = { templatePicker = true; actionError = null },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                                    shape = RoundedCornerShape(16.dp),
                                ) { Text("Pilih template bawaan") }
                            }
                        }
                    }
                }
            }
            else -> {
                val reportRows = buildList<ReportRow> {
                    visibleReports.groupBy { it.jobDate }
                        .toSortedMap(compareByDescending { it })
                        .forEach { (day, dayReports) ->
                            add(
                                ReportRow.Day(
                                    date = day,
                                    reportCount = dayReports.size,
                                    // Home and cross-project lists may have no count data. Never
                                    // present an unknown or partial total as a measured zero.
                                    photoCount = dayReports.mapNotNull { projectPhotoCounts[it.id] }
                                        .takeIf { it.size == dayReports.size }?.sum(),
                                ),
                            )
                            dayReports.forEach { add(ReportRow.Item(it)) }
                        }
                }
                items(reportRows, key = { row ->
                    when (row) {
                        is ReportRow.Day -> "day-${row.date}"
                        is ReportRow.Item -> row.report.id
                    }
                }) { row ->
                    when (row) {
                        is ReportRow.Day -> ReportDayHeader(
                            date = row.date,
                            reportCount = row.reportCount,
                            photoCount = row.photoCount,
                        )
                        is ReportRow.Item -> {
                            val report = row.report
                            val status = sessionLabel(report)
                            Card(
                                onClick = {
                                    if (status != null) settingsLinks?.openSession?.invoke(report.id)
                                    else detailReportId = report.id
                                },
                                enabled = status == null || settingsLinks != null,
                                modifier = Modifier.fillMaxWidth().testTag("report-row-${report.id}"),
                            ) {
                                Column(
                                    Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        report.title,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            listOfNotNull(
                                                if (selectedHomeTab == "REPORTS" || selectedProjectId == null) {
                                                    (projects + archivedProjects).firstOrNull { it.id == report.projectId }?.name
                                                } else null,
                                                dayLabel(report.jobDate),
                                                projectPhotoCounts[report.id]?.let { "$it foto" },
                                            ).joinToString(" · "),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        when {
                                            report.deleteState == "DELETE_PENDING" -> com.fotolapor.poc.report.ui.StatusPill(
                                                "Menunggu hapus",
                                                com.fotolapor.poc.report.ui.StatusTone.Attention,
                                            )
                                            status != null -> com.fotolapor.poc.report.ui.StatusPill(
                                                status,
                                                com.fotolapor.poc.report.ui.StatusTone.Ready,
                                            )
                                            activeId == report.id -> com.fotolapor.poc.report.ui.StatusPill(
                                                "Aktif",
                                                com.fotolapor.poc.report.ui.StatusTone.Ready,
                                            )
                                            else -> com.fotolapor.poc.report.ui.StatusPill(
                                                "Draf",
                                                com.fotolapor.poc.report.ui.StatusTone.Draft,
                                            )
                                        }
                                    }
                                    if (report.deleteState == "DELETE_PENDING") {
                                        ReportDeletionStatus(
                                            reportId = report.id,
                                            retryEnabled = !deletionOperationInProgress,
                                            onRetry = { retryDeletion(report.id) },
                                            onCompleted = ::reload,
                                        )
                                    } else if (status != null) {
                                        Text("Buka laporan", style = MaterialTheme.typography.labelLarge)
                                    } else if (activeId != report.id) {
                                        ActiveSelectionFeedback(
                                            message = selectionError?.takeIf { it.first == report.id }?.second,
                                            reportId = report.id,
                                        ) {
                                            TextButton(
                                                onClick = {
                                                    selectActive(
                                                        report.id,
                                                        "Laporan tidak dapat dijadikan sesi aktif. Coba lagi.",
                                                    )
                                                },
                                                modifier = Modifier.heightIn(min = 48.dp)
                                                    .testTag("select-active-${report.id}"),
                                            ) { Text("Pilih sebagai laporan aktif") }
                                        }
                                    } else {
                                        TextButton(
                                            onClick = { detailReportId = report.id },
                                            modifier = Modifier.heightIn(min = 48.dp),
                                        ) { Text("Lanjutkan laporan aktif") }
                                    }
                                }
                            }
                
                        }
                    }
                }

            }
        }
        if (isDashboard && (visibleReports.isNotEmpty() || loadError != null || loading)) {
            item {
                TextButton(onClick = openTemplates, modifier = Modifier.heightIn(min = 48.dp)
                    .testTag("dashboard-template-library")) { Text("Template") }
            }
        }
        if (isDashboard || projectList) {
            if (isDashboard && projects.isNotEmpty()) {
                item { Text("Proyek", style = MaterialTheme.typography.titleLarge) }
            }
            items(projects, key = { "project-${it.id}" }) { project ->
                Card(
                    modifier = Modifier.fillMaxWidth()
                        .clickable { openProject(project) }
                        .testTag("project-open-${project.id}"),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(Icons.Filled.List, contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(project.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${reports.count { it.projectId == project.id }} laporan",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        TextButton(
                            onClick = { projectToArchive = project },
                            enabled = !projectArchiveBusy,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("project-archive-${project.id}"),
                        ) {
                            Icon(Icons.Filled.MoreVert, contentDescription = "Arsipkan ${project.name}")
                        }
                    }
                }
            }
            if (archivedProjects.isNotEmpty()) {
                item { Text("Proyek terarsip", style = MaterialTheme.typography.titleMedium) }
                items(archivedProjects, key = { "archived-project-${it.id}" }) { project ->
                    Card(
                        modifier = Modifier.fillMaxWidth()
                            .clickable { openProject(project) }
                            .testTag("project-open-archived-${project.id}"),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(18.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                "${project.name} · terarsip",
                                style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(
                                enabled = !projectArchiveBusy,
                                onClick = { changeProjectArchive(project.id, false) },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("project-restore-${project.id}"),
                            ) { Text("Pulihkan") }
                        }
                    }
                }
            }
        }
        }
        if (actionError != null) {
            Text(
                requireNotNull(actionError),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("report-action-error"),
            )
        }
        if (showBottomNavigation && onExitToReports == null) {
            FotoLaporBottomNavigation(
                selectedDestination = if (selectedHomeTab == "REPORTS") "HOME" else selectedHomeTab,
                onSelect = { destination ->
                    projectDetailOpen = false
                    selectedHomeTab = destination
                    when (destination) {
                        "TEMPLATES" -> {
                            templatePicker = true
                            actionError = null
                            dashboardActionMessage = null
                        }
                        "SETTINGS" -> {
                            appSettingsOpen = true
                            settingsSaveStatus = null
                            settingsSaveError = null
                        }
                    }
                },
                onCamera = {
                    selectedHomeTab = "HOME"
                    projectDetailOpen = false
                    openDashboardCamera()
                },
            )
        }
    }
    }
    reportDeletionConfirmationId?.let { reportId ->
        AlertDialog(
            onDismissRequest = {
                if (!deletionOperationInProgress) reportDeletionConfirmationId = null
            },
            title = { Text("Hapus laporan") },
            text = {
                Text(
                    "Laporan dan salinan PDF internalnya dihapus. Foto asli dan segelnya tetap ada di galeri. " +
                        "File di luar FotoLapor dan PDF yang sudah disimpan tidak berubah.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { deleteReport(reportId) },
                    enabled = !deletionOperationInProgress,
                    modifier = Modifier.testTag("confirm-delete-report"),
                ) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(
                    onClick = { reportDeletionConfirmationId = null },
                    enabled = !deletionOperationInProgress,
                ) { Text("Batal") }
            },
        )
    }
    val confirmedPhotoReportId = photoDeletionConfirmationReportId
    val confirmedPhotoId = photoDeletionConfirmationId
    if (confirmedPhotoReportId != null && confirmedPhotoId != null) {
        AlertDialog(
            onDismissRequest = {
                if (!deletionOperationInProgress) {
                    photoDeletionConfirmationReportId = null
                    photoDeletionConfirmationId = null
                }
            },
            title = { Text("Keluarkan foto dari laporan") },
            text = {
                Text(
                    "Foto hanya dikeluarkan dari laporan ini. Foto asli dan segelnya tetap ada di galeri. " +
                        "PDF yang sudah disimpan di luar FotoLapor tidak berubah.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { deletePhoto(confirmedPhotoReportId, confirmedPhotoId) },
                    enabled = !deletionOperationInProgress,
                    modifier = Modifier.testTag("confirm-delete-photo-$confirmedPhotoId"),
                ) { Text("Keluarkan") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        photoDeletionConfirmationReportId = null
                        photoDeletionConfirmationId = null
                    },
                    enabled = !deletionOperationInProgress,
                ) { Text("Batal") }
            },
        )
    }

}

@Composable
private fun ReportDeletionStatus(
    reportId: String,
    retryEnabled: Boolean,
    onRetry: () -> Unit,
    onCompleted: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    val workInfos by produceState<List<WorkInfo>>(emptyList(), reportId) {
        WorkManager.getInstance(context)
            .getWorkInfosByTagFlow(ReportDeletionWorker.tag(reportId))
            .collect { value = it }
    }
    val latest = workInfos.lastOrNull()
    LaunchedEffect(latest?.id, latest?.state) {
        if (latest?.state == WorkInfo.State.SUCCEEDED) onCompleted()
    }
    val failed = latest?.state == WorkInfo.State.FAILED
    Text(
        if (failed) {
            "Penghapusan gagal. Periksa penyimpanan lalu coba lagi. File sumber eksternal dan PDF pilihan tetap utuh."
        } else {
            "Penghapusan tertunda. FotoLapor hanya membersihkan file miliknya."
        },
        color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
    )
    if (failed || latest == null || latest.state == WorkInfo.State.CANCELLED) {
        TextButton(
            onClick = onRetry,
            enabled = retryEnabled,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .testTag("retry-deletion-$reportId"),
        ) { Text("Coba lagi") }
    }
}

private fun PhotoImportProgress.toUserMessage(): String {
    if (inProgress) return "Mengimpor foto ${completed + 1} dari $total…"
    val duplicateText = if (duplicateCount > 0) {
        " $duplicateCount foto identik; salinan tetap disimpan."
    } else {
        ""
    }
    if (failedCount == 0) return "$imported foto berhasil diimpor.$duplicateText"
    val reasons = failures.keys.joinToString(" ") { it.toUserMessage() }
        .ifBlank { "Periksa file yang dipilih lalu coba lagi." }
    val importedText = if (imported > 0) "$imported foto berhasil diimpor." else "Tidak ada foto berhasil diimpor."
    return "$importedText$duplicateText $failedCount foto tidak diimpor. $reasons"
}

private fun PhotoImportIssue.toUserMessage(): String = when (this) {
    PhotoImportIssue.SOURCE_UNAVAILABLE -> "File tidak tersedia offline. Pilih salinan lokal lalu coba lagi."
    PhotoImportIssue.INVALID_IMAGE -> "File bukan gambar yang dapat dibaca. Pilih foto lain lalu coba lagi."
    PhotoImportIssue.STORAGE_UNAVAILABLE -> "Penyimpanan tidak cukup. Kosongkan ruang lalu coba lagi."
    PhotoImportIssue.REPORT_UNAVAILABLE -> "Laporan tidak tersedia. Kembali ke daftar lalu pilih lagi."
    PhotoImportIssue.READ_FAILED -> "File tidak dapat dibaca. Pilih ulang file lalu coba lagi."
}

@Composable
private fun PhotoWatermarkSettingsScreen(
    reportId: String,
    reportTitle: String,
    photoRepository: PhotoRepository,
    onCancel: () -> Unit,
    onSaved: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var loaded by remember(reportId) { mutableStateOf(false) }
    var loadError by remember(reportId) { mutableStateOf<String?>(null) }
    var saveError by rememberSaveable(reportId) { mutableStateOf<String?>(null) }
    var saving by remember(reportId) { mutableStateOf(false) }
    var enabled by rememberSaveable(reportId) { mutableStateOf(true) }
    var includeDate by rememberSaveable(reportId) { mutableStateOf(true) }
    var includeTime by rememberSaveable(reportId) { mutableStateOf(false) }
    var includeLocation by rememberSaveable(reportId) { mutableStateOf(false) }
    var includeStaff by rememberSaveable(reportId) { mutableStateOf(false) }
    var includeJob by rememberSaveable(reportId) { mutableStateOf(false) }
    var includeNote by rememberSaveable(reportId) { mutableStateOf(false) }
    var customNote by rememberSaveable(reportId) { mutableStateOf("") }
    var opacityPercent by rememberSaveable(reportId) { mutableStateOf(PhotoWatermarkStyle.DEFAULT.opacityPercent) }
    var corner by rememberSaveable(reportId) { mutableStateOf(PhotoWatermarkStyle.DEFAULT.corner) }
    var cornerMenuExpanded by remember { mutableStateOf(false) }
    var loadedStyle by remember(reportId) { mutableStateOf(PhotoWatermarkStyle.DEFAULT) }
    var allowDeviceGps by rememberSaveable(reportId) { mutableStateOf(false) }
    var readExifGps by rememberSaveable(reportId) { mutableStateOf(false) }
    var watermarkGps by rememberSaveable(reportId) { mutableStateOf(false) }

    LaunchedEffect(reportId) {
        try {
            val settings = withContext(Dispatchers.IO) {
                photoRepository.loadPhotoWatermarkSettings(reportId)
            }
            enabled = settings.config.enabled
            includeDate = settings.config.includeDate
            includeTime = settings.config.includeTime
            includeLocation = settings.config.includeLocation
            includeStaff = settings.config.includeStaff
            includeJob = settings.config.includeJob
            includeNote = settings.config.includeNote
            customNote = settings.config.customNote
            loadedStyle = settings.config.style
            opacityPercent = settings.config.style.opacityPercent
            corner = settings.config.style.corner
            allowDeviceGps = settings.allowDeviceGps
            readExifGps = settings.readExifGps
            watermarkGps = settings.watermarkGps
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            loadError = failure.message ?: "Pengaturan watermark belum dapat dibaca."
        } finally {
            loaded = true
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { permissions ->
        if (permissions[Manifest.permission.ACCESS_FINE_LOCATION] == true) {
            allowDeviceGps = true
            saveError = null
        } else {
            allowDeviceGps = false
            saveError = "Izin lokasi akurat tidak diberikan. Foto tetap dapat diambil tanpa GPS."
        }
    }

    fun changeDeviceGps(enabled: Boolean) {
        saveError = null
        if (!enabled) {
            allowDeviceGps = false
        } else if (
            context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            allowDeviceGps = true
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        }
    }

    val draftConfig = ReportPhotoWatermarkConfigV1(
        enabled = enabled,
        includeDate = includeDate,
        includeTime = includeTime,
        includeLocation = includeLocation,
        includeStaff = includeStaff,
        includeJob = includeJob,
        includeNote = includeNote,
        customNote = customNote.trim(),
        style = loadedStyle.copy(opacityPercent = opacityPercent, corner = corner),
    )
    val sampleLines = remember(draftConfig, watermarkGps, allowDeviceGps, readExifGps, reportTitle) {
        ReportWatermarkSnapshot.create(draftConfig.rendererConfig(watermarkGps)).linesFor(
            PhotoWatermarkMetadata(
                date = "2026-11-18",
                time = "09:41",
                location = "Lokasi contoh",
                gps = "Koordinat contoh".takeIf { allowDeviceGps || readExifGps },
                staff = "Petugas contoh",
                job = reportTitle,
                note = draftConfig.customNote,
            )
        )
    }
    Column(
        modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()
            .verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Pengaturan watermark foto", style = MaterialTheme.typography.titleLarge)
        Text("Laporan: $reportTitle")
        Text("Berlaku untuk semua foto di laporan ini. Foto asli tidak berubah.",
            style = MaterialTheme.typography.bodyMedium)
        OutlinedButton(onClick = onCancel, enabled = !saving,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Kembali ke laporan") }
        when {
            !loaded -> Text("Memuat pengaturan…")
            loadError != null -> Text(
                requireNotNull(loadError),
                color = MaterialTheme.colorScheme.error,
            )
            else -> {
                Text("Pratinjau watermark", style = MaterialTheme.typography.titleMedium)
                Canvas(
                    Modifier.fillMaxWidth().height(156.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(12.dp))
                        .semantics {
                            contentDescription = if (sampleLines.isEmpty()) "Contoh tanpa watermark"
                            else "Contoh watermark: ${sampleLines.joinToString(" · ")}"
                        }
                ) {
                    PhotoWatermarkRenderer.draw(
                        drawContext.canvas.nativeCanvas,
                        LayoutRect(0f, 0f, size.width, size.height),
                        sampleLines,
                        draftConfig.style,
                    )
                }
                WatermarkSettingSwitch("Watermark metadata foto", enabled, !saving) { enabled = it }
                Text("Tampilan", style = MaterialTheme.typography.titleMedium)
                Text("Teks tebal tanpa latar. Rendahkan opasitas agar detail foto lebih terlihat.")
                Box {
                    OutlinedButton(
                        onClick = { cornerMenuExpanded = true },
                        enabled = enabled && !saving,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("Posisi: ${corner.watermarkLabel()}") }
                    DropdownMenu(
                        expanded = cornerMenuExpanded,
                        onDismissRequest = { cornerMenuExpanded = false },
                    ) {
                        PhotoWatermarkCorner.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.watermarkLabel()) },
                                onClick = {
                                    corner = option
                                    cornerMenuExpanded = false
                                },
                            )
                        }
                    }
                }
                Text("Opasitas teks · $opacityPercent%")
                Slider(
                    value = opacityPercent.toFloat(),
                    onValueChange = { opacityPercent = it.toInt() },
                    valueRange = PhotoWatermarkStyle.MIN_OPACITY.toFloat()..PhotoWatermarkStyle.MAX_OPACITY.toFloat(),
                    enabled = enabled && !saving,
                    modifier = Modifier.semantics { contentDescription = "Opasitas teks watermark" },
                )
                Text("Informasi pada foto", style = MaterialTheme.typography.titleMedium)
                WatermarkSettingSwitch("Tanggal", includeDate, !saving) { includeDate = it }
                WatermarkSettingSwitch("Waktu", includeTime, !saving) { includeTime = it }
                WatermarkSettingSwitch("Lokasi laporan", includeLocation, !saving) { includeLocation = it }
                WatermarkSettingSwitch("Nama petugas", includeStaff, !saving) { includeStaff = it }
                WatermarkSettingSwitch("Nama pekerjaan", includeJob, !saving) { includeJob = it }
                WatermarkSettingSwitch("Catatan khusus", includeNote, !saving) { includeNote = it }
                if (includeNote) {
                    OutlinedTextField(
                        value = customNote,
                        onValueChange = { customNote = it.take(240) },
                        label = { Text("Catatan watermark") },
                        enabled = !saving,
                        modifier = Modifier.fillMaxWidth().testTag("photo-watermark-custom-note"),
                        minLines = 1,
                        maxLines = 3,
                    )
                }
                Text("Privasi lokasi", style = MaterialTheme.typography.titleMedium)
                WatermarkSettingSwitch(
                    label = "Izinkan GPS perangkat",
                    checked = allowDeviceGps,
                    enabled = !saving,
                    onCheckedChange = ::changeDeviceGps,
                )
                WatermarkSettingSwitch("Baca GPS dari foto (EXIF)", readExifGps, !saving) {
                    readExifGps = it
                }
                WatermarkSettingSwitch(
                    "Tampilkan koordinat GPS pada watermark",
                    watermarkGps,
                    !saving,
                ) { watermarkGps = it }
                Text("Izin sumber dan tampilan koordinat adalah pilihan terpisah.")
                saveError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Button(
                    onClick = {
                        if (!loaded || saving) return@Button
                        saveError = null
                        saving = true
                        val config = draftConfig
                        scope.launch {
                            try {
                                photoRepository.updatePhotoWatermarkSettings(
                                    reportId = reportId,
                                    config = config,
                                    allowDeviceGps = allowDeviceGps,
                                    readExifGps = readExifGps,
                                    watermarkGps = watermarkGps,
                                )
                                onSaved()
                            } catch (cancelled: CancellationException) {
                                throw cancelled
                            } catch (failure: Exception) {
                                saveError = when (failure) {
                                    is SecurityException ->
                                        "Izin lokasi akurat belum diberikan. Foto tetap dapat diambil tanpa GPS."
                                    else -> failure.message ?: "Pengaturan watermark tidak dapat disimpan."
                                }
                            } finally {
                                saving = false
                            }
                        }
                    },
                    enabled = loaded && loadError == null && !saving,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                ) { Text(if (saving) "Menyimpan…" else "Simpan pengaturan watermark") }
            }
        }
    }
}

private fun PhotoWatermarkCorner.watermarkLabel(): String = when (this) {
    PhotoWatermarkCorner.BOTTOM_LEFT -> "Kiri bawah"
    PhotoWatermarkCorner.BOTTOM_RIGHT -> "Kanan bawah"
    PhotoWatermarkCorner.TOP_LEFT -> "Kiri atas"
    PhotoWatermarkCorner.TOP_RIGHT -> "Kanan atas"
}

@Composable
private fun WatermarkSettingSwitch(
    label: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f).padding(end = 8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
private fun PlacementBitmapPreview(
    image: ImageBitmap,
    photo: PhotoEntity,
    placement: PhotoPlacementV1,
    description: String,
    modifier: Modifier,
) {
    Canvas(modifier = modifier.semantics { contentDescription = description }) {
        val canvasWidth = size.width.roundToInt()
        val canvasHeight = size.height.roundToInt()
        if (canvasWidth <= 0 || canvasHeight <= 0 || image.width <= 0 || image.height <= 0) {
            return@Canvas
        }
        val geometry = try {
            PhotoCropResolver.resolve(
                sourceWidth = photo.pixelWidth,
                sourceHeight = photo.pixelHeight,
                orientationDegrees = photo.orientationDegrees,
                frameWidth = size.width.toDouble(),
                frameHeight = size.height.toDouble(),
                placement = placement,
            )
        } catch (_: IllegalArgumentException) {
            return@Canvas
        }
        val crop = geometry.sourceRect
        val sourceLeft = (crop.left * image.width).roundToInt().coerceIn(0, image.width - 1)
        val sourceTop = (crop.top * image.height).roundToInt().coerceIn(0, image.height - 1)
        val sourceRight = (crop.right * image.width).roundToInt().coerceIn(sourceLeft + 1, image.width)
        val sourceBottom = (crop.bottom * image.height).roundToInt().coerceIn(sourceTop + 1, image.height)
        val destination = geometry.destinationRect
        val destinationLeft = (destination.left * size.width).roundToInt().coerceIn(0, canvasWidth - 1)
        val destinationTop = (destination.top * size.height).roundToInt().coerceIn(0, canvasHeight - 1)
        val destinationRight = (destination.right * size.width).roundToInt()
            .coerceIn(destinationLeft + 1, canvasWidth)
        val destinationBottom = (destination.bottom * size.height).roundToInt()
            .coerceIn(destinationTop + 1, canvasHeight)
        drawImage(
            image = image,
            srcOffset = IntOffset(sourceLeft, sourceTop),
            srcSize = IntSize(sourceRight - sourceLeft, sourceBottom - sourceTop),
            dstOffset = IntOffset(destinationLeft, destinationTop),
            dstSize = IntSize(destinationRight - destinationLeft, destinationBottom - destinationTop),
            filterQuality = FilterQuality.Medium,
        )
    }
}

private fun photoCategoryName(
    categoryId: String,
    options: List<TemplatePhotoCategory>,
): String = options.firstOrNull { it.categoryId == categoryId }?.label ?: "Kategori tidak dikenal"

private fun formatCaptureTime(epochMs: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.ROOT).format(Date(epochMs))

@Composable
private fun ActiveSelectionFeedback(
    message: String?,
    reportId: String,
    content: @Composable () -> Unit,
) {
    val feedbackRequester = remember(reportId) { BringIntoViewRequester() }
    LaunchedEffect(message) {
        if (message != null) feedbackRequester.bringIntoView()
    }
    Column(
        modifier = Modifier.fillMaxWidth().bringIntoViewRequester(feedbackRequester),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        message?.let { text ->
            Text(
                text,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth()
                    .testTag("active-selection-error-$reportId")
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        content()
    }
}



@Composable
private fun metadataForm(
    title: String,
    onTitle: (String) -> Unit,
    date: String,
    onDate: (String) -> Unit,
    staff: String,
    onStaff: (String) -> Unit,
    location: String,
    onLocation: (String) -> Unit,
    error: String?,
    saving: Boolean,
    onSave: () -> Unit,
) {
    val actionFeedbackRequester = remember { BringIntoViewRequester() }
    LaunchedEffect(error) {
        if (error != null) actionFeedbackRequester.bringIntoView()
    }
    var showDatePicker by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            title, onTitle,
            label = { Text("Judul") },
            placeholder = { Text("Contoh: Servis AC kantor cabang") },
            modifier = Modifier.fillMaxWidth().testTag("new-report-title"),
            singleLine = true, enabled = !saving,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                date, onDate,
                label = { Text("Tanggal") },
                placeholder = { Text("2026-12-11") },
                modifier = Modifier.weight(1f).testTag("new-report-date"),
                singleLine = true, enabled = !saving,
            )
            TextButton(
                onClick = { showDatePicker = true },
                enabled = !saving,
                modifier = Modifier.testTag("new-report-date-pick"),
            ) { Text("Pilih") }
        }
        OutlinedTextField(
            staff,
            onStaff,
            label = { Text("Nama petugas") },
            placeholder = { Text("Contoh: Budi Santoso") },
            modifier = Modifier.fillMaxWidth().testTag("new-report-staff"),
            singleLine = true,
            enabled = !saving,
        )
        OutlinedTextField(
            location, onLocation,
            label = { Text("Lokasi (opsional)") },
            placeholder = { Text("Contoh: Gudang A, Palembang") },
            modifier = Modifier.fillMaxWidth().testTag("new-report-location"),
            singleLine = true, enabled = !saving,
        )
        Column(
            modifier = Modifier.fillMaxWidth().bringIntoViewRequester(actionFeedbackRequester),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            error?.let { message ->
                Text(
                    message,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("report-action-error")
                        .semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
            Button(onClick = onSave, enabled = !saving, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(if (saving) "Menyimpan…" else "Simpan laporan")
            }
        }
    }
    if (showDatePicker) {
        val dateState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        dateState.selectedDateMillis?.let { millis ->
                            onDate(
                                java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT)
                                    .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }
                                    .format(java.util.Date(millis)),
                            )
                        }
                        showDatePicker = false
                    },
                    modifier = Modifier.testTag("new-report-date-confirm"),
                ) { Text("Pilih tanggal") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Batal") }
            },
        ) {
            DatePicker(state = dateState, showModeToggle = false)
        }
    }
}

@Composable
private fun useCompactFieldLayout(): Boolean {
    val width = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    return width < 360 || scale > 1.15f || width < 360 * scale
}

private fun fieldNavLabel(compact: Boolean, text: String): (@Composable () -> Unit)? {
    if (compact) return null
    return { Text(text, style = MaterialTheme.typography.labelSmall) }
}

@Composable
private fun FotoLaporBottomNavigation(
    selectedDestination: String,
    onSelect: (String) -> Unit,
    onCamera: () -> Unit,
) {
    val compact = useCompactFieldLayout()
    fun destinationModifier(name: String): Modifier = Modifier
        .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
        .semantics { if (compact) contentDescription = name }
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
        NavigationBar(
            modifier = Modifier.testTag("bottom-navigation"),
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp,
        ) {
            NavigationBarItem(
                selected = selectedDestination == "HOME",
                onClick = { onSelect("HOME") },
                icon = { Icon(Icons.Filled.Home, contentDescription = null) },
                label = fieldNavLabel(compact, "Beranda"),
                modifier = destinationModifier("Beranda").testTag("bottom-nav-home"),
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
            NavigationBarItem(
                selected = selectedDestination == "PROJECTS",
                onClick = { onSelect("PROJECTS") },
                icon = { Icon(Icons.Filled.List, contentDescription = null) },
                label = fieldNavLabel(compact, "Proyek"),
                modifier = destinationModifier("Proyek").testTag("bottom-nav-projects"),
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
            NavigationBarItem(
                selected = false,
                onClick = onCamera,
                icon = {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
                        Box(
                            Modifier.size(46.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            FieldCameraIcon()
                        }
                    }
                },
                label = fieldNavLabel(compact, "Kamera"),
                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .semantics {
                        contentDescription = if (compact) "Kamera, ambil foto untuk laporan aktif"
                            else "Ambil foto untuk laporan aktif"
                    }
                    .testTag("bottom-nav-camera"),
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    unselectedIconColor = MaterialTheme.colorScheme.primary,
                    unselectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                ),
            )
            NavigationBarItem(
                selected = selectedDestination == "TEMPLATES",
                onClick = { onSelect("TEMPLATES") },
                icon = { FieldTemplateIcon() },
                label = fieldNavLabel(compact, "Template"),
                modifier = destinationModifier("Template").testTag("bottom-nav-templates"),
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
            NavigationBarItem(
                selected = selectedDestination == "SETTINGS",
                onClick = { onSelect("SETTINGS") },
                icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                label = fieldNavLabel(compact, "Pengaturan"),
                modifier = destinationModifier("Pengaturan").testTag("bottom-nav-settings"),
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = MaterialTheme.colorScheme.primary,
                    selectedTextColor = MaterialTheme.colorScheme.primary,
                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}

@Composable
private fun PhotoViewerScreen(
    photo: PhotoEntity,
    photoRepository: PhotoRepository,
    index: Int,
    photoCount: Int,
    categoryOptions: List<TemplatePhotoCategory>,
    onCategoryChange: (String?) -> Unit,
    onCaptionSave: (String?) -> Unit,
    pairCandidates: List<IndexedValue<PhotoEntity>>,
    onPairPhoto: (String) -> Unit,
    onUnpairPhoto: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onPlacementChange: (PhotoPlacementV1) -> Unit,
    onWatermarkSettings: () -> Unit,
    onClose: () -> Unit,
    onDelete: () -> Unit,
) {
    var captionDraft by rememberSaveable(photo.id, photo.caption) {
        mutableStateOf(photo.caption.orEmpty())
    }
    var pairMenuExpanded by rememberSaveable(photo.id) { mutableStateOf(false) }
    var placementOpen by rememberSaveable(photo.id) { mutableStateOf(false) }
    val pairableRole = photo.categoryId == "BEFORE" || photo.categoryId == "AFTER"
    Surface(modifier = Modifier.fillMaxSize().testTag("photo-viewer"), color = Color(0xFF0B0B0B)) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                TextButton(
                    onClick = onClose,
                    modifier = Modifier.testTag("photo-viewer-close"),
                ) { Text("Tutup", color = Color.White) }
                Text(
                    photo.caption?.takeIf { it.isNotBlank() } ?: "Foto",
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    when (photo.categoryId) {
                        "BEFORE" -> "Sebelum"
                        "PROCESS" -> "Proses"
                        "AFTER" -> "Sesudah"
                        else -> "Umum"
                    },
                    color = Color(0xFFB8C0CC),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                PhotoFullPreview(
                    photo = photo,
                    photoRepository = photoRepository,
                    modifier = Modifier.fillMaxSize().testTag("photo-viewer-image"),
                )
            }
            Column(
                modifier = Modifier.fillMaxWidth()
                    .verticalScroll(androidx.compose.foundation.rememberScrollState())
                    .padding(start = 12.dp, end = 16.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (categoryOptions.isNotEmpty()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        categoryOptions.forEach { option ->
                            val selected = photo.categoryId == option.categoryId
                            TextButton(
                                onClick = { onCategoryChange(option.categoryId) },
                                modifier = Modifier.heightIn(min = 48.dp)
                                    .background(
                                        if (selected) Color(0xFF0F7B5A) else Color(0xFF1C1C1C),
                                        RoundedCornerShape(14.dp),
                                    )
                                    .testTag("photo-viewer-category-${option.categoryId.lowercase()}"),
                            ) {
                                Text(
                                    option.label,
                                    color = Color.White,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        "Foto ${index + 1} dari $photoCount",
                        color = Color(0xFFB8C0CC),
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = onMoveUp,
                        enabled = index > 0,
                        modifier = Modifier.testTag("photo-viewer-up"),
                    ) { Text("Naik") }
                    TextButton(
                        onClick = onMoveDown,
                        enabled = index < photoCount - 1,
                        modifier = Modifier.testTag("photo-viewer-down"),
                    ) { Text("Turun") }
                    TextButton(
                        onClick = { placementOpen = true },
                        modifier = Modifier.testTag("photo-viewer-placement"),
                    ) { Text("Tampilan") }
                }
                EvidenceStatusLine(photo = photo, repository = photoRepository)
                if (pairableRole) {
                    val isPaired = photo.pairId != null
                    Text(
                        if (isPaired) "Pasangan terhubung" else "Belum dipasangkan",
                        color = Color(0xFFB8C0CC),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("photo-viewer-pair-status"),
                    )
                    if (isPaired) {
                        OutlinedButton(
                            onClick = onUnpairPhoto,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .testTag("photo-viewer-unpair"),
                        ) { Text("Lepaskan Pasangan", color = Color.White) }
                    } else {
                        OutlinedButton(
                            onClick = { pairMenuExpanded = true },
                            enabled = pairCandidates.isNotEmpty(),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .testTag("photo-viewer-pair"),
                        ) { Text("Pasangkan Foto", color = Color.White) }
                        DropdownMenu(
                            expanded = pairMenuExpanded,
                            onDismissRequest = { pairMenuExpanded = false },
                        ) {
                            pairCandidates.forEach { (candidateIndex, candidate) ->
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            "Foto ${candidateIndex + 1} · " +
                                                (candidate.caption?.takeIf(String::isNotBlank) ?: "tanpa catatan"),
                                        )
                                    },
                                    onClick = {
                                        pairMenuExpanded = false
                                        onPairPhoto(candidate.id)
                                    },
                                    modifier = Modifier.testTag("photo-viewer-pair-candidate-${candidate.id}"),
                                )
                            }
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = captionDraft,
                        onValueChange = { captionDraft = it },
                        placeholder = { Text("Catatan foto", color = Color(0xFF98A2B3)) },
                        modifier = Modifier.weight(1f).testTag("photo-viewer-caption"),
                    )
                    TextButton(
                        onClick = { onCaptionSave(captionDraft.trim().takeIf { it.isNotEmpty() }) },
                        modifier = Modifier.testTag("photo-viewer-caption-save"),
                    ) { Text("Simpan") }
                }
            }
            if (placementOpen) {
                val placement = runCatching { PhotoPlacementJson.decode(photo.layoutPlacementJson) }
                    .getOrDefault(com.fotolapor.poc.report.data.PhotoPlacementV1())
                com.fotolapor.poc.report.ui.AppSheet(onDismiss = { placementOpen = false }) {
                    Text("Tampilan foto", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Atur bagaimana foto mengisi halaman laporan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onPlacementChange(placement.withFitMode(PhotoFitMode.CONTAIN)) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) { Text("Penuh") }
                        OutlinedButton(
                            onClick = { onPlacementChange(placement.withFitMode(PhotoFitMode.COVER)) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) { Text("Isi bingkai") }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onPlacementChange(placement.adjustZoom(-250)) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) { Text("Perkecil") }
                        OutlinedButton(
                            onClick = { onPlacementChange(placement.adjustZoom(250)) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) { Text("Perbesar") }
                    }
                    Text("Geser fokus", style = MaterialTheme.typography.labelLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onPlacementChange(placement.moveFocalPoint(deltaX = -500)) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) { Text("Kiri") }
                        OutlinedButton(
                            onClick = { onPlacementChange(placement.moveFocalPoint(deltaY = -500)) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) { Text("Atas") }
                        OutlinedButton(
                            onClick = { onPlacementChange(placement.moveFocalPoint(deltaY = 500)) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) { Text("Bawah") }
                        OutlinedButton(
                            onClick = { onPlacementChange(placement.moveFocalPoint(deltaX = 500)) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        ) { Text("Kanan") }
                    }
                    TextButton(onClick = onWatermarkSettings, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("Pengaturan watermark foto")
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(12.dp)) {
                TextButton(onClick = onDelete, modifier = Modifier.testTag("photo-viewer-delete")) {
                    Text("Keluarkan dari laporan", color = Color(0xFFFFB4AB))
                }
                ExportPhotoSealButton(photo, photoRepository)
            }
        }
    }
}

@Composable
private fun PhotoStripThumb(
    photo: PhotoEntity,
    index: Int,
    photoRepository: PhotoRepository,
    modifier: Modifier = Modifier,
) {
    val preview by produceState<ImageBitmap?>(initialValue = null, photo) {
        value = null // Do not display the previous GPS-bearing image while reloading.
        value = try {
            photoRepository.thumbnail(photo)?.asImageBitmap()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceContainerLow), contentAlignment = Alignment.Center) {
        val bitmap = preview
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = "Foto ${index + 1}",
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text("FOTO ${index + 1}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun PhotoFullPreview(
    photo: PhotoEntity,
    photoRepository: PhotoRepository,
    modifier: Modifier = Modifier,
) {
    val preview by produceState<ImageBitmap?>(initialValue = null, photo) {
        value = null // Do not display the previous GPS-bearing image while reloading.
        value = try {
            photoRepository.thumbnail(photo)?.asImageBitmap()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }
    val bitmap = preview
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = "Preview foto",
            contentScale = ContentScale.Fit,
            modifier = modifier,
        )
    } else {
        Text("Preview foto tidak tersedia", color = Color.White, modifier = modifier)
    }
}

private fun dayLabel(isoDate: String): String {
    // java.time requires API 26+; minSdk is 24, so parse/format with SimpleDateFormat.
    val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
    val parsed = runCatching { parser.parse(isoDate) }.getOrNull() ?: return isoDate
    val formatter = SimpleDateFormat("d MMM yyyy", Locale("id", "ID"))
    val label = formatter.format(parsed)
    val isoFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val parsedIso = isoFormat.format(parsed)
    val todayIso = isoFormat.format(Date())
    val yesterdayIso = isoFormat.format(
        java.util.Calendar.getInstance().apply { add(java.util.Calendar.DAY_OF_YEAR, -1) }.time,
    )
    return when (parsedIso) {
        todayIso -> "Hari ini · $label"
        yesterdayIso -> "Kemarin · $label"
        else -> label
    }
}

private sealed interface ReportRow {
    data class Day(val date: String, val reportCount: Int, val photoCount: Int?) : ReportRow
    data class Item(val report: ReportDraft) : ReportRow
}

@Composable
private fun ReportDayHeader(date: String, reportCount: Int, photoCount: Int?) {
    Row(
        modifier = Modifier.fillMaxWidth().testTag("report-day-$date"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(dayLabel(date), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        Text(
            if (photoCount == null) "$reportCount laporan" else "$reportCount laporan \u00b7 $photoCount foto",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

