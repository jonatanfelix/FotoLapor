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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.ui.unit.sp
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.foundation.layout.size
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
import com.fotolapor.poc.report.data.PhotoPlacementJson
import com.fotolapor.poc.report.data.PhotoPlacementV1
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
                        ReportHome(
                            viewModel = homeViewModel,
                            lifecycleOwner = this@ReportHomeActivity,
                            templateStoreDirectory = this@ReportHomeActivity.templateStoreDirectory(),
                            lastProjectPreferenceKey = this@ReportHomeActivity.lastProjectPreferenceKey(),
                            onboardingAllowed = this@ReportHomeActivity.onboardingAllowed(),
                            appThemeMode = appThemeMode,
                            onThemeModeChanged = { storedThemeMode = it },
                            onLaunchProductPdfDestination = { reportId, jobId, intent ->
                                homeViewModel.prepareProductPdfDestinationPicker(reportId, jobId)
                                try {
                                    destinationPickerLauncher.launch(intent)
                                } catch (failure: Exception) {
                                    homeViewModel.clearProductPdfDestinationPicker(reportId, jobId)
                                    throw failure
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    protected open fun reportDatabaseName(): String = "reports.db"
    protected open fun onboardingAllowed(): Boolean = true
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
) {
    val repository = viewModel.repository
    var reports by remember { mutableStateOf<List<ReportDraft>>(emptyList()) }
    var activeId by remember { mutableStateOf<String?>(null) }
    var projects by remember { mutableStateOf<List<ProjectEntity>>(emptyList()) }
    var archivedProjects by remember { mutableStateOf<List<ProjectEntity>>(emptyList()) }
    var projectToArchive by remember { mutableStateOf<ProjectEntity?>(null) }
    var projectArchiveBusy by remember { mutableStateOf(false) }
    var selectedProjectId by rememberSaveable { mutableStateOf<String?>(null) }
    var projectDetailOpen by rememberSaveable { mutableStateOf(false) }
    var selectedHomeTab by rememberSaveable { mutableStateOf("HOME") }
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
    var templatePicker by rememberSaveable { mutableStateOf(false) }
    /** True when the picker was opened from the camera flow, so it can explain why it appeared. */
    var templatePickerFromCamera by rememberSaveable { mutableStateOf(false) }
    /** Explains that a photo needs a report before opening the picker. */
    var cameraNeedsReport by rememberSaveable { mutableStateOf(false) }
    var detailReportId by rememberSaveable { mutableStateOf<String?>(null) }
    var watermarkSettingsReportId by rememberSaveable { mutableStateOf<String?>(null) }
    var photoViewerPhotoId by rememberSaveable { mutableStateOf<String?>(null) }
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
    var saveNotice by remember { mutableStateOf<String?>(null) }
    var loadError by remember { mutableStateOf<String?>(null) }
    var dashboardActionMessage by remember { mutableStateOf<String?>(null) }
    var appSettingsOpen by rememberSaveable { mutableStateOf(false) }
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
                val fields = if (BuiltInTemplates.all.any { it.id == report.templateId }) {
                    BuiltInTemplates.all.first { it.id == report.templateId }.let { template ->
                        ReportPreviewCompiler.builtInTemplateDocument(
                            template = template,
                            scalarValues = emptyMap(),
                        ).formFields
                    }
                } else {
                    TemplateDocumentStore(templateStoreDirectory).loadPinnedRevision(
                        report.templateId,
                        report.templateContentRevision,
                        report.templateSchemaVersion,
                        report.templateDefinitionSha256,
                    ).document.formFields
                }
                val values = repository.reportFieldValues(report.id, fields)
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
            val lastProjectId = withContext(Dispatchers.IO) { lastProjectStore.get() }
            selectedProjectId = projects.firstOrNull { it.id == lastProjectId }?.id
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

    fun reload() { refresh++ }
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
                withContext(Dispatchers.IO) {
                    lastProjectStore.set(project.id.takeUnless { project.isArchived })
                }
                projectLoadError = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                projectLoadError = "Proyek dipilih, tetapi tidak dapat disimpan untuk dibuka kembali."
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
                    "Foto belum dapat dihapus. File sumber eksternal dan PDF pilihan tetap aman."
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
                selectedHomeTab = "REPORTS"
                selectedTemplateId = null
                selectedCustomTemplate = null
                detailReportId = null
                pendingReportId = null
                actionError = null
                saveNotice = null
                reload()
            }
            is ReportSaveResult.ValidationFailed -> actionError = result.message
            ReportSaveResult.SavedButSessionUnknown -> {
                selectedHomeTab = "REPORTS"
                selectedTemplateId = null
                selectedCustomTemplate = null
                detailReportId = null
                pendingReportId = null
                actionError = null
                saveNotice = "Laporan tersimpan, tetapi sesi aktif belum dapat dipastikan. Daftar laporan tetap tersedia."
                reload()
            }
            ReportSaveResult.OutcomeUnknown -> {
                actionError = "Status penyimpanan belum dapat dipastikan. Muat ulang daftar sebelum mencoba lagi."
            }
            null -> Unit
        }
        if (saveResult != null) viewModel.consumeSaveResult()
    }

    fun selectActive(reportId: String, failureMessage: String) {
        selectionError = null
        scope.launch {
            try {
                repository.selectActiveReport(reportId)
                activeId = reportId
                activeSessionError = null
                saveNotice = null
                selectionError = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                selectionError = reportId to failureMessage
            }
        }
    }
    fun openDashboardCamera() {
        if (loading) return
        if (loadError != null) {
            dashboardActionMessage = "Daftar laporan belum dapat dibaca. Muat ulang sebelum mengambil foto."
            return
        }
        if (activeSessionError != null) {
            dashboardActionMessage = "Sesi aktif belum dapat dibaca. Muat ulang sebelum mengambil foto."
            return
        }
        val activeReport = reports.firstOrNull {
            it.id == activeId && it.deleteState == "ACTIVE"
        }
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
        enabled = saving || selectedTemplateId != null || templatePicker ||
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
                    actionError = null
                    if (selectedHomeTab == "TEMPLATES") selectedHomeTab = "HOME"
                }
                detailReportId != null -> {
                    detailReportId = null
                    actionError = null
                }
                projectDetailOpen -> projectDetailOpen = false
                else -> {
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
    val viewerPhoto = photoViewerPhotoId?.let { id -> detailPhotos.firstOrNull { it.id == id } }
    if (viewerPhoto != null) {
        PhotoViewerScreen(
            photo = viewerPhoto,
            photoRepository = viewModel.photoRepository,
            categoryOptions = photoCategoryOptions,
            onCategoryChange = { categoryId ->
                savePhotoMetadata(viewerPhoto.reportId, viewerPhoto.id, categoryId, viewerPhoto.caption)
            },
            onCaptionSave = { caption ->
                savePhotoMetadata(viewerPhoto.reportId, viewerPhoto.id, viewerPhoto.categoryId, caption)
            },
            pairCandidates = detailPhotos.filter { candidate ->
                candidate.pairId == null && candidate.id != viewerPhoto.id &&
                    ((viewerPhoto.categoryId == "BEFORE" && candidate.categoryId == "AFTER") ||
                        (viewerPhoto.categoryId == "AFTER" && candidate.categoryId == "BEFORE"))
            },
            onPairPhoto = { counterpartId ->
                val beforeId = if (viewerPhoto.categoryId == "BEFORE") viewerPhoto.id else counterpartId
                val afterId = if (viewerPhoto.categoryId == "AFTER") viewerPhoto.id else counterpartId
                pairPhotos(viewerPhoto.reportId, beforeId, afterId)
            },
            onUnpairPhoto = { unpairPhoto(viewerPhoto.reportId, viewerPhoto.id) },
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
        val activeReport = if (loadError == null && activeSessionError == null) {
            reports.firstOrNull { it.id == activeId && it.deleteState == "ACTIVE" }
        } else {
            null
        }
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                AppSettingsScreen(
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
                        selectedHomeTab = "HOME"
                    },
                )
            }
            FotoLaporBottomNavigation(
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
                "Langkah 2 dari 2 · Pilih bentuk laporan. Laporan baru dibuat dari template ini, lalu kamera dipakai untuk laporan tersebut."
            } else {
                null
            },
            viewModel = viewModel,
            mainNavigation = {
                FotoLaporBottomNavigation(
                    selectedDestination = "TEMPLATES",
                    onSelect = { destination ->
                        if (destination != "TEMPLATES") {
                            templatePicker = false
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
                        appSettingsOpen = false
                        selectedHomeTab = "HOME"
                        openDashboardCamera()
                    },
                )
            },
            onBuiltInSelected = { template ->
                selectedCustomTemplate = null
                selectedTemplateId = template.id
                templatePicker = false
                templatePickerFromCamera = false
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
                templatePickerFromCamera = false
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
                if (selectedHomeTab == "TEMPLATES") selectedHomeTab = "HOME"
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
        val activeCandidate = reports.firstOrNull { it.id == activeId && it.deleteState == "ACTIVE" }
        AlertDialog(
            onDismissRequest = { cameraNeedsReport = false },
            title = { Text("Foto harus masuk ke satu laporan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Kamera tidak menyimpan foto lepas. Pilih laporan yang akan menerima foto ini, " +
                            "atau buat laporan baru dulu.",
                    )
                    if (activeCandidate != null) {
                        Text(
                            "Laporan aktif: ${activeCandidate.title}",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    } else if (reports.isNotEmpty()) {
                        Text(
                            "Belum ada laporan aktif. Laporan yang sudah ada bisa dipilih di tab Proyek atau Beranda.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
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
                ) { Text(if (reports.isEmpty()) "Buat laporan baru" else "Laporan baru") }
            },
            dismissButton = {
                if (reports.isNotEmpty()) {
                    TextButton(
                        onClick = {
                            cameraNeedsReport = false
                            selectedHomeTab = "REPORTS"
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
                                    selectedProjectId = project.id
                                    projectDetailOpen = false
                                    projectName = ""
                                    projectDialogOpen = false
                                    projectLoadError = null
                                    try {
                                        withContext(Dispatchers.IO) { lastProjectStore.set(project.id) }
                                    } catch (cancelled: CancellationException) {
                                        throw cancelled
                                    } catch (_: Exception) {
                                        projectLoadError = "Proyek tersimpan, tetapi tidak dapat dibuka kembali otomatis."
                                    }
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
                    Text(
                        selectedProject?.let { "Proyek aktif: ${it.name}" }
                            ?: "Pilih proyek di beranda sebelum menyimpan laporan.",
                        modifier = Modifier.testTag("report-project"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            Text("Isi informasi pekerjaan. Draf disimpan di perangkat ini.", style = MaterialTheme.typography.bodyMedium)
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
                    val projectId = selectedProjectId
                    val reportId = pendingReportId ?: UUID.randomUUID().toString()
                    if (projectId == null) {
                        actionError = "Pilih proyek di beranda sebelum menyimpan laporan."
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
            saveNotice?.let { message -> Text(message) }
            Spacer(Modifier.height(160.dp))
        }
        return
    }
    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize().imePadding()) {
        LazyColumn(
            modifier = Modifier.weight(1f)
                .windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(if (cameraReportId == null) 24.dp else 0.dp)
                .testTag("report-home-list"),
            verticalArrangement = Arrangement.spacedBy(if (cameraReportId == null) 12.dp else 0.dp),
        ) {
        if (cameraReportId == null) {
            if (selectedHomeTab == "HOME" && !projectDetailOpen && detailReportId == null) {
            item {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                        Text(
                            "FOTOLAPOR  /  LAPORAN LAPANGAN",
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Text("FotoLapor", style = MaterialTheme.typography.headlineMedium)
                        Text(
                            "Dokumentasi kerja, tersusun menjadi laporan siap dibagikan.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                        )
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
                item {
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
                if (selectedHomeTab == "HOME" || selectedHomeTab == "PROJECTS") {
                    if (selectedHomeTab == "PROJECTS") {
                        item { Text("Proyek", modifier = Modifier.testTag("project-list-title"), style = MaterialTheme.typography.titleLarge) }
                    }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(
                            Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            if (projects.isEmpty()) {
                                Text(
                                    "Belum ada proyek. Tekan + untuk membuat proyek pertama.",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            Text(
                                selectedProject?.let { "Proyek aktif: ${it.name}" } ?: "Belum ada proyek dipilih",
                                modifier = Modifier.testTag("active-project"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                        Button(
                            onClick = {
                                projectName = ""
                                projectError = null
                                projectDialogOpen = true
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                                .semantics { contentDescription = "Buat proyek baru" }
                                .testTag("project-create"),
                            shape = RoundedCornerShape(12.dp),
                        ) { Text("+ Proyek") }
                    }
                }
                projectLoadError?.let { message ->
                    item {
                        Text(message, color = MaterialTheme.colorScheme.error)
                        OutlinedButton(onClick = ::reload) { Text("Muat ulang proyek") }
                    }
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
                            ) { Text("⋮") }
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
                if (selectedHomeTab == "HOME" || selectedHomeTab == "REPORTS") {
                    item {
                        Text(
                            if (selectedHomeTab == "REPORTS") "Semua laporan" else "Laporan terbaru",
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                if (selectedHomeTab == "HOME") {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                        ),
                        shape = RoundedCornerShape(20.dp),
                    ) {
                        Column(
                            Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                "LAPORAN BARU",
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelSmall,
                            )
                            Text("Mulai laporan lapangan", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Pilih template, isi detail pekerjaan, lalu lanjutkan dengan kamera.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            if (reports.none { selectedProjectId == null || it.projectId == selectedProjectId }) {
                                Text(
                                    "Belum ada laporan",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                            Button(
                                onClick = {
                                    templatePicker = true
                                    actionError = null
                                    dashboardActionMessage = null
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    .testTag("dashboard-create-report"),
                                shape = RoundedCornerShape(12.dp),
                            ) { Text("Buat laporan") }
                        }
                    }
                }
                }
                if (selectedHomeTab == "HOME") {
                item {
                    val activeReportTitle = reports.firstOrNull {
                        it.id == activeId && it.deleteState == "ACTIVE"
                    }?.title
                    if (activeReportTitle != null) {
                        // R26: with a valid active report, continuing with the camera is
                        // the one dominant action on Home.
                        Button(
                            onClick = ::openDashboardCamera,
                            enabled = !loading,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                                .testTag("dashboard-capture"),
                            shape = RoundedCornerShape(12.dp),
                        ) {
                            Text("Ambil foto · $activeReportTitle", maxLines = 1)
                        }
                    } else {
                        OutlinedButton(
                            onClick = ::openDashboardCamera,
                            enabled = !loading,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .testTag("dashboard-capture"),
                        ) {
                            Text("Ambil foto · pilih laporan dulu", maxLines = 1)
                        }
                    }
                }
                item {
                    OutlinedButton(
                        onClick = { selectedHomeTab = "REPORTS" },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .testTag("dashboard-all-reports"),
                    ) { Text("Lihat semua laporan") }
                }
                item {
                    OutlinedButton(
                        onClick = {
                            templatePicker = true
                            actionError = null
                            dashboardActionMessage = null
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .testTag("dashboard-template-library"),
                    ) { Text("Template") }
                }
                item {
                    OutlinedButton(
                        onClick = {
                            appSettingsOpen = true
                            selectedHomeTab = "SETTINGS"
                            settingsSaveStatus = null
                            settingsSaveError = null
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .testTag("dashboard-settings"),
                    ) { Text("Pengaturan") }
                }
                item {
                    Text(
                        "Data disimpan di perangkat ini dan fitur inti tersedia offline.",
                        modifier = Modifier.testTag("dashboard-storage-status"),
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
                }
                }
            } else {
                item { Text("Laporan", style = MaterialTheme.typography.titleLarge) }
            }
        }
        saveNotice?.let { message ->
            item {
                Text(
                    message,
                    color = MaterialTheme.colorScheme.error,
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

        val visibleReports = if (selectedHomeTab == "REPORTS") {
            reports
        } else {
            selectedProjectId?.let { projectId -> reports.filter { it.projectId == projectId } } ?: reports
        }
        when {
            cameraReportId != null -> {
                val cameraReport = reports.firstOrNull { it.id == cameraReportId }
                if (cameraReport == null) {
                    item { Text("Laporan kamera tidak tersedia.") }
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
                item {
                    TextButton(
                        onClick = {
                            reportProject?.let { parentProject ->
                                selectProject(parentProject, openDetails = true)
                                detailReportId = null
                            }
                        },
                        enabled = reportProject != null,
                        modifier = Modifier.testTag("report-project-breadcrumb"),
                    ) {
                        Text(reportProject?.let { "Proyek: ${it.name}" } ?: "Proyek tidak tersedia")
                    }
                }
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                        ),
                        shape = RoundedCornerShape(24.dp),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                "LAPORAN LAPANGAN",
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelMedium,
                            )
                            Text(report.title, style = MaterialTheme.typography.titleLarge)
                            Text(
                                "${report.jobDate} · ${report.status}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                "Urutan foto: ${if (report.photoOrderMode == "MANUAL") "Manual" else "Otomatis"}",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
                if (detailPhotos.isNotEmpty()) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                "Foto · ${detailPhotos.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                detailPhotos.forEachIndexed { index, photo ->
                                    PhotoStripThumb(
                                        photo = photo,
                                        index = index,
                                        photoRepository = viewModel.photoRepository,
                                        modifier = Modifier
                                            .size(72.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { photoViewerPhotoId = photo.id }
                                            .testTag("photo-strip-${photo.id}"),
                                    )
                                }
                            }
                        }
                    }
                }
                item {
                    OutlinedButton(
                        onClick = { previewReportId = report.id },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .testTag("open-report-preview"),
                    ) { Text("Preview laporan") }
                }
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        shape = RoundedCornerShape(20.dp),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                "TEMPLATE & PETUGAS",
                                color = MaterialTheme.colorScheme.primary,
                                style = MaterialTheme.typography.labelMedium,
                            )
                            Text("Template: ${report.templateName}")
                            Text("Petugas: ${report.staffName}")
                            report.locationText?.let { locationText -> Text("Lokasi: $locationText") }
                        }
                    }
                }
                item {
                    ReportDetailsEditor(
                        report = report,
                        saving = reportDetailsSaving,
                        error = reportDetailsError?.takeIf { it.first == report.id }?.second,
                        onEdit = { reportDetailsError = null },
                        onCancel = { reportDetailsError = null },
                        onSave = { title, jobDate, staffName, locationText, notes ->
                            saveReportDetails(report, title, jobDate, staffName, locationText, notes)
                        },
                    )
                }
                reportTemplateFieldsError?.let { message -> item { Text(message, color = MaterialTheme.colorScheme.error) } }
                reportTemplateFields?.takeIf { it.reportId == report.id && it.fields.isNotEmpty() }?.let { fields ->
                    item {
                        ReportDynamicFieldsEditor(
                            report = report,
                            fields = fields.fields,
                            savedValues = fields.values,
                            saving = reportFieldValuesSaving,
                            error = reportFieldValuesError,
                            onSave = { values -> saveReportFieldValues(report, fields.fields, values) },
                        )
                    }
                }
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                        ),
                        shape = RoundedCornerShape(18.dp),
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("Setelan laporan", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Laporan tersimpan di perangkat ini.",
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            OutlinedButton(
                                onClick = { watermarkSettingsReportId = report.id },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    .semantics { contentDescription = "Pengaturan watermark laporan" },
                            ) { Text("Pengaturan watermark foto") }
                            OutlinedButton(
                                onClick = {
                                    reportDeletionConfirmationId = report.id
                                    deletionActionError = null
                                },
                                enabled = !deletionOperationInProgress,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                    .testTag("delete-report"),
                            ) { Text("Hapus laporan") }
                        }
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
                if (activeId == report.id) {
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Laporan aktif")
                            Button(
                                onClick = { cameraReportId = report.id },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                                    .testTag("open-camera"),
                            ) { Text("Buka kamera") }
                        }
                    }
                } else {
                    item {
                        ActiveSelectionFeedback(
                            message = selectionError?.takeIf { it.first == report.id }?.second,
                            reportId = report.id,
                        ) {
                            Button(
                                onClick = {
                                    selectActive(
                                        report.id,
                                        "Laporan tidak dapat dijadikan sesi aktif. Kembali ke daftar lalu coba lagi.",
                                    )
                                },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                                    .testTag("select-active-${report.id}"),
                            ) { Text("Pilih sebagai laporan aktif") }
                        }
                    }
                }
                item {
                    OutlinedButton(
                        onClick = {
                            photoPickerReportId = report.id
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                            )
                        },
                        enabled = importProgress?.inProgress != true,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .testTag("import-photos"),
                    ) { Text("Impor foto") }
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
                itemsIndexed(items = detailPhotos, key = { _, photo -> photo.id }) { index, photo ->
                    ReportPhotoRow(
                        photo = photo,
                        displayOrder = index,
                        photoCount = detailPhotos.size,
                        categoryOptions = photoCategoryOptions,
                        photoRepository = viewModel.photoRepository,
                        mutationsEnabled = !photoMutationInProgress && !deletionOperationInProgress,
                        onCategoryChange = { categoryId ->
                            savePhotoMetadata(report.id, photo.id, categoryId, photo.caption)
                        },
                        onCaptionSave = { caption ->
                            savePhotoMetadata(report.id, photo.id, photo.categoryId, caption)
                        },
                        pairCandidates = detailPhotos.filter { candidate ->
                            candidate.pairId == null && candidate.id != photo.id &&
                                ((photo.categoryId == "BEFORE" && candidate.categoryId == "AFTER") ||
                                    (photo.categoryId == "AFTER" && candidate.categoryId == "BEFORE"))
                        },
                        onPairPhoto = { counterpartId ->
                            val beforeId = if (photo.categoryId == "BEFORE") photo.id else counterpartId
                            val afterId = if (photo.categoryId == "AFTER") photo.id else counterpartId
                            pairPhotos(report.id, beforeId, afterId)
                        },
                        onUnpairPhoto = { unpairPhoto(report.id, photo.id) },
                        onMoveUp = { movePhoto(report.id, index, index - 1) },
                        onMoveDown = { movePhoto(report.id, index, index + 1) },
                        onPlacementChange = { placement ->
                            savePhotoPlacement(report.id, photo.id, placement)
                        },
                        onWatermarkSettings = { watermarkSettingsReportId = report.id },
                        onDelete = {
                            photoDeletionConfirmationReportId = report.id
                            photoDeletionConfirmationId = photo.id
                            deletionActionError = null
                        },
                    )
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
                item {
                    OutlinedButton(
                        onClick = { detailReportId = null; actionError = null },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    ) { Text("Kembali ke laporan") }
                }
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
                            Text("Buat laporan dari template bawaan. Draft tersimpan di perangkat ini.")
                            Button(
                                onClick = { templatePicker = true; actionError = null },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                                shape = RoundedCornerShape(16.dp),
                            ) { Text("Pilih template bawaan") }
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
                                    photoCount = dayReports.sumOf { projectPhotoCounts[it.id] ?: 0 },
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

                            Card(
                                onClick = { detailReportId = report.id },
                                modifier = Modifier.fillMaxWidth().testTag("report-row-${report.id}"),
                            ) {
                                Column(
                                    Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(report.title, style = MaterialTheme.typography.titleMedium)
                                    Text(report.templateName)
                                    projectPhotoCounts[report.id]?.let { count -> Text("$count foto") }
                                    Text("${report.jobDate} · ${report.status}")
                                    Text(
                                        when {
                                            report.deleteState == "DELETE_PENDING" -> "Penghapusan tertunda"
                                            activeId == report.id -> "Laporan aktif"
                                            else -> "Draft"
                                        },
                                    )
                                    if (report.deleteState == "DELETE_PENDING") {
                                        ReportDeletionStatus(
                                            reportId = report.id,
                                            retryEnabled = !deletionOperationInProgress,
                                            onRetry = { retryDeletion(report.id) },
                                            onCompleted = ::reload,
                                        )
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
        }
        if (actionError != null) {
            Text(
                requireNotNull(actionError),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("report-action-error"),
            )
        }
        if (showBottomNavigation) {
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
                    "FotoLapor akan menghapus foto asli yang disimpan FotoLapor, gambar turunan FotoLapor, " +
                        "snapshot ekspor FotoLapor, dan PDF privat FotoLapor. File sumber di luar aplikasi " +
                        "dan PDF yang sudah disalin ke lokasi pilihan Anda tidak akan dihapus.",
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
            title = { Text("Hapus foto") },
            text = {
                Text(
                    "FotoLapor akan menghapus foto asli yang disimpan FotoLapor, gambar turunan FotoLapor, " +
                        "snapshot ekspor FotoLapor, dan PDF privat FotoLapor untuk laporan ini. File sumber " +
                        "di luar aplikasi dan PDF yang sudah disalin ke lokasi pilihan Anda tidak akan dihapus.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { deletePhoto(confirmedPhotoReportId, confirmedPhotoId) },
                    enabled = !deletionOperationInProgress,
                    modifier = Modifier.testTag("confirm-delete-photo-$confirmedPhotoId"),
                ) { Text("Hapus") }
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
        style = PhotoWatermarkStyle(opacityPercent, corner),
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
private fun ReportPhotoRow(
    photo: PhotoEntity,
    displayOrder: Int,
    photoCount: Int,
    categoryOptions: List<TemplatePhotoCategory>,
    photoRepository: PhotoRepository,
    mutationsEnabled: Boolean,
    onCategoryChange: (String?) -> Unit,
    onCaptionSave: (String?) -> Unit,
    pairCandidates: List<PhotoEntity>,
    onPairPhoto: (String) -> Unit,
    onUnpairPhoto: () -> Unit,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onPlacementChange: (PhotoPlacementV1) -> Unit,
    onWatermarkSettings: () -> Unit,
    onDelete: () -> Unit,
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val preview by produceState<ImageBitmap?>(initialValue = null, photo.id) {
        value = try {
            photoRepository.thumbnail(photo)?.asImageBitmap()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }
    val placement = remember(photo.id, photo.layoutPlacementJson) {
        runCatching { PhotoPlacementJson.decode(photo.layoutPlacementJson) }.getOrNull()
    }
    var placementEditorExpanded by rememberSaveable(photo.id) { mutableStateOf(false) }
    var captionDraft by rememberSaveable(photo.id, photo.caption) {
        mutableStateOf(photo.caption.orEmpty())
    }
    var pairMenuExpanded by rememberSaveable(photo.id) { mutableStateOf(false) }
    val pairableRole = photo.categoryId == "BEFORE" || photo.categoryId == "AFTER"
    Column(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 88.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (preview != null && placement != null) {
                PlacementBitmapPreview(
                    image = requireNotNull(preview),
                    photo = photo,
                    placement = placement,
                    description = "Preview foto ${displayOrder + 1}",
                    modifier = Modifier.size(80.dp)
                        .testTag("photo-preview-${photo.id}"),
                )
            } else {
                Text(
                    if (placement == null) {
                        "Posisi foto ${displayOrder + 1} tidak valid."
                    } else {
                        "Preview foto ${displayOrder + 1} tidak tersedia"
                    },
                    modifier = Modifier.size(80.dp).testTag("photo-preview-${photo.id}")
                        .semantics {
                            contentDescription = if (placement == null) {
                                "Posisi foto ${displayOrder + 1} tidak valid"
                            } else {
                                "Preview foto ${displayOrder + 1} tidak tersedia"
                            }
                        },
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Foto ${displayOrder + 1}", style = MaterialTheme.typography.titleSmall)
                Text(
                    formatCaptureTime(photo.captureTimeUtcEpochMs ?: photo.importedAtEpochMs),
                    modifier = Modifier.testTag("photo-capture-time-${photo.id}"),
                )
            }
        }
        OutlinedButton(
            onClick = onWatermarkSettings,
            enabled = mutationsEnabled,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .semantics { contentDescription = "Pengaturan watermark Foto ${displayOrder + 1}" },
        ) { Text("Pengaturan watermark foto") }
        OutlinedButton(
            onClick = onDelete,
            enabled = mutationsEnabled,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .testTag("delete-photo-${photo.id}"),
        ) { Text("Hapus foto") }
        if (placement == null) {
            Text(
                "Posisi foto tidak valid. Foto tidak dapat diedit.",
                color = MaterialTheme.colorScheme.error,
            )
        } else {
            TextButton(
                onClick = { placementEditorExpanded = !placementEditorExpanded },
                enabled = mutationsEnabled,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .testTag("photo-placement-toggle-${photo.id}")
                    .semantics {
                        contentDescription = if (placementEditorExpanded) {
                            "Tutup pengaturan tampilan Foto ${displayOrder + 1}"
                        } else {
                            "Atur tampilan Foto ${displayOrder + 1}"
                        }
                    },
            ) {
                Text(if (placementEditorExpanded) "Tutup pengaturan tampilan" else "Atur tampilan foto")
            }
            if (placementEditorExpanded) {
                if (preview != null) {
                    PlacementBitmapPreview(
                        image = requireNotNull(preview),
                        photo = photo,
                        placement = placement,
                        description = "Preview crop Foto ${displayOrder + 1}",
                        modifier = Modifier.size(160.dp)
                            .testTag("photo-placement-preview-${photo.id}"),
                    )
                } else {
                    Text(
                        "Preview foto tidak tersedia.",
                        modifier = Modifier.testTag("photo-placement-preview-${photo.id}"),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedButton(
                        onClick = { onPlacementChange(placement.withFitMode(PhotoFitMode.CONTAIN)) },
                        enabled = mutationsEnabled && placement.fitMode != PhotoFitMode.CONTAIN,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            .testTag("photo-placement-mode-contain-${photo.id}")
                            .semantics { contentDescription = "Gunakan CONTAIN untuk Foto ${displayOrder + 1}" },
                    ) { Text("CONTAIN") }
                    OutlinedButton(
                        onClick = { onPlacementChange(placement.withFitMode(PhotoFitMode.COVER)) },
                        enabled = mutationsEnabled && placement.fitMode != PhotoFitMode.COVER,
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            .testTag("photo-placement-mode-cover-${photo.id}")
                            .semantics { contentDescription = "Gunakan COVER untuk Foto ${displayOrder + 1}" },
                    ) { Text("COVER") }
                }
                if (placement.fitMode == PhotoFitMode.COVER) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onPlacementChange(placement.moveFocalPoint(deltaX = -500)) },
                            enabled = mutationsEnabled && placement.focalX > 0,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                .semantics {
                                    contentDescription = "Geser fokus Foto ${displayOrder + 1} ke kiri"
                                },
                        ) { Text("Kiri") }
                        OutlinedButton(
                            onClick = { onPlacementChange(placement.moveFocalPoint(deltaX = 500)) },
                            enabled = mutationsEnabled && placement.focalX < 10_000,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                .semantics {
                                    contentDescription = "Geser fokus Foto ${displayOrder + 1} ke kanan"
                                },
                        ) { Text("Kanan") }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onPlacementChange(placement.moveFocalPoint(deltaY = -500)) },
                            enabled = mutationsEnabled && placement.focalY > 0,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                .semantics {
                                    contentDescription = "Geser fokus Foto ${displayOrder + 1} ke atas"
                                },
                        ) { Text("Atas") }
                        OutlinedButton(
                            onClick = { onPlacementChange(placement.moveFocalPoint(deltaY = 500)) },
                            enabled = mutationsEnabled && placement.focalY < 10_000,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                .semantics {
                                    contentDescription = "Geser fokus Foto ${displayOrder + 1} ke bawah"
                                },
                        ) { Text("Bawah") }
                    }
                    Text(
                        "Fokus ${placement.focalX}, ${placement.focalY} · Zoom ${placement.zoomPermille}‰",
                        modifier = Modifier.testTag("photo-placement-values-${photo.id}"),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        OutlinedButton(
                            onClick = { onPlacementChange(placement.adjustZoom(-250)) },
                            enabled = mutationsEnabled && placement.zoomPermille > 1_000,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                .semantics {
                                    contentDescription = "Kurangi zoom Foto ${displayOrder + 1}"
                                },
                        ) { Text("Kurangi zoom") }
                        OutlinedButton(
                            onClick = { onPlacementChange(placement.adjustZoom(250)) },
                            enabled = mutationsEnabled && placement.zoomPermille < 4_000,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                .semantics {
                                    contentDescription = "Tambah zoom Foto ${displayOrder + 1}"
                                },
                        ) { Text("Tambah zoom") }
                    }
                    OutlinedButton(
                        onClick = { onPlacementChange(PhotoPlacementV1.DEFAULT) },
                        enabled = mutationsEnabled && placement != PhotoPlacementV1.DEFAULT,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .semantics {
                                contentDescription = "Atur ulang posisi Foto ${displayOrder + 1}"
                            },
                    ) { Text("Atur ulang posisi") }
                } else {
                    Text("CONTAIN menampilkan seluruh foto tanpa pemotongan.")
                }
            }
        }

        Text(
            "Kategori: ${photo.categoryId?.let { id -> photoCategoryName(id, categoryOptions) } ?: "Belum dipilih"}",
            modifier = Modifier.testTag("photo-category-label-${photo.id}"),
        )
        var categoryMenuExpanded by rememberSaveable(photo.id) { mutableStateOf(false) }
        TextButton(
            onClick = { categoryMenuExpanded = true },
            enabled = mutationsEnabled && categoryOptions.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .testTag("photo-category-${photo.id}")
                .semantics { contentDescription = "Pilih kategori Foto ${displayOrder + 1}" },
        ) { Text("Ubah kategori") }
        DropdownMenu(
            expanded = categoryMenuExpanded,
            onDismissRequest = { categoryMenuExpanded = false },
        ) {
            DropdownMenuItem(
                text = { Text("Belum dipilih") },
                onClick = {
                    categoryMenuExpanded = false
                    onCategoryChange(null)
                },
                modifier = Modifier.testTag("category-option-none"),
            )
            categoryOptions.forEach { category ->
                DropdownMenuItem(
                    text = { Text(category.label) },
                    onClick = {
                        categoryMenuExpanded = false
                        onCategoryChange(category.categoryId)
                    },
                    modifier = Modifier.testTag("category-option-${category.categoryId}"),
                )
            }
        }
        if (pairableRole) {
            val isPaired = photo.pairId != null
            Text(
                if (isPaired) "Pasangan: ${if (photo.categoryId == "BEFORE") "Sebelum" else "Sesudah"} · terhubung"
                else "Belum dipasangkan",
                modifier = Modifier.testTag("pair-status-${photo.id}"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
            )
            if (isPaired) {
                OutlinedButton(
                    onClick = onUnpairPhoto,
                    enabled = mutationsEnabled,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .testTag("unpair-photo-${photo.id}")
                        .semantics { contentDescription = "Lepaskan pasangan Foto ${displayOrder + 1}" },
                ) { Text("Lepaskan Pasangan") }
            } else {
                OutlinedButton(
                    onClick = { pairMenuExpanded = true },
                    enabled = mutationsEnabled && pairCandidates.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .testTag("pair-photo-${photo.id}")
                        .semantics { contentDescription = "Pasangkan Foto ${displayOrder + 1}" },
                ) { Text("Pasangkan Foto") }
                DropdownMenu(
                    expanded = pairMenuExpanded,
                    onDismissRequest = { pairMenuExpanded = false },
                ) {
                    pairCandidates.forEachIndexed { candidateIndex, candidate ->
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
                            modifier = Modifier.testTag("pair-candidate-${candidate.id}"),
                        )
                    }
                }
            }
        }
        OutlinedTextField(
            value = captionDraft,
            onValueChange = { captionDraft = it },
            label = { Text("Catatan foto") },
            modifier = Modifier.fillMaxWidth().testTag("photo-caption-${photo.id}"),
            enabled = mutationsEnabled,
            maxLines = 3,
        )
        TextButton(
            onClick = {
                onCaptionSave(captionDraft)
                keyboardController?.hide()
                focusManager.clearFocus()
            },
            enabled = mutationsEnabled && captionDraft != photo.caption.orEmpty(),
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .testTag("save-photo-caption-${photo.id}"),
        ) { Text("Simpan catatan") }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextButton(
                onClick = onMoveUp,
                enabled = mutationsEnabled && displayOrder > 0,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    .testTag("move-photo-up-${photo.id}")
                    .semantics { contentDescription = "Pindahkan Foto ${displayOrder + 1} ke atas" },
            ) { Text("Naik") }
            TextButton(
                onClick = onMoveDown,
                enabled = mutationsEnabled && displayOrder < photoCount - 1,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                    .testTag("move-photo-down-${photo.id}")
                    .semantics { contentDescription = "Pindahkan Foto ${displayOrder + 1} ke bawah" },
            ) { Text("Turun") }
        }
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
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(title, onTitle, label = { Text("Judul") }, modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !saving)
        OutlinedTextField(date, onDate, label = { Text("Tanggal") }, modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !saving)
        OutlinedTextField(
            staff,
            onStaff,
            label = { Text("Nama petugas") },
            modifier = Modifier.fillMaxWidth().testTag("new-report-staff"),
            singleLine = true,
            enabled = !saving,
        )
        OutlinedTextField(location, onLocation, label = { Text("Lokasi (opsional)") }, modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !saving)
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
}

@Composable
private fun ReportDetailsEditor(
    report: ReportDraft,
    saving: Boolean,
    error: String?,
    onEdit: () -> Unit,
    onCancel: () -> Unit,
    onSave: (String, String, String, String, String) -> Unit,
) {
    var editing by rememberSaveable(report.id, report.revision) { mutableStateOf(false) }
    var title by rememberSaveable(report.id, report.revision) { mutableStateOf(report.title) }
    var jobDate by rememberSaveable(report.id, report.revision) { mutableStateOf(report.jobDate) }
    var staffName by rememberSaveable(report.id, report.revision) { mutableStateOf(report.staffName) }
    var locationText by rememberSaveable(report.id, report.revision) {
        mutableStateOf(report.locationText.orEmpty())
    }
    var notes by rememberSaveable(report.id, report.revision) { mutableStateOf(report.notes) }

    if (!editing) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = {
                    onEdit()
                    editing = true
                },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("edit-report-details"),
            ) {
                Text("Edit data laporan")
            }
            if (report.notes.isNotBlank()) {
                Text("Catatan: ${report.notes}")
            }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = title,
                onValueChange = { title = it },
                label = { Text("Judul laporan") },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth().testTag("report-edit-title"),
                singleLine = true,
            )
            OutlinedTextField(
                value = jobDate,
                onValueChange = { jobDate = it },
                label = { Text("Tanggal") },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth().testTag("report-edit-date"),
                singleLine = true,
            )
            OutlinedTextField(
                value = staffName,
                onValueChange = { staffName = it },
                label = { Text("Nama petugas") },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth().testTag("report-edit-staff"),
                singleLine = true,
            )
            OutlinedTextField(
                value = locationText,
                onValueChange = { locationText = it },
                label = { Text("Lokasi (opsional)") },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth().testTag("report-edit-location"),
                singleLine = true,
            )
            OutlinedTextField(
                value = notes,
                onValueChange = { notes = it },
                label = { Text("Catatan laporan") },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth().testTag("report-edit-notes"),
                minLines = 3,
                maxLines = 6,
            )
            error?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.fillMaxWidth().testTag("report-details-error").semantics {
                        liveRegion = LiveRegionMode.Polite
                    },
                )
            }
            Button(
                onClick = { onSave(title, jobDate, staffName, locationText, notes) },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("report-details-save"),
            ) {
                Text(if (saving) "Menyimpan…" else "Simpan perubahan")
            }
            OutlinedButton(
                onClick = {
                    editing = false
                    onCancel()
                },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("report-details-cancel"),
            ) {
                Text("Batal")
            }
        }
    }
}
@Composable
private fun ReportDynamicFieldsEditor(
    report: ReportDraft,
    fields: List<TemplateFieldDefinition>,
    savedValues: Map<String, String>,
    saving: Boolean,
    error: String?,
    onSave: (Map<String, String>) -> Unit,
) {
    var editing by rememberSaveable(report.id, report.revision) { mutableStateOf(false) }
    var values by remember(report.id, report.revision, savedValues) {
        mutableStateOf(savedValues.toMap())
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Informasi tambahan", style = MaterialTheme.typography.titleMedium)
        if (editing) {
            fields.forEach { field ->
                val value = values[field.fieldId].orEmpty()
                val label = if (field.required) "${field.label} *" else field.label
                when (field.type) {
                    ReportFieldType.SHORT_TEXT,
                    ReportFieldType.LONG_TEXT,
                    ReportFieldType.NUMBER,
                    ReportFieldType.DATE,
                    -> OutlinedTextField(
                        value = value,
                        onValueChange = { values = values + (field.fieldId to it) },
                        label = { Text(label) },
                        singleLine = field.type != ReportFieldType.LONG_TEXT,
                        minLines = if (field.type == ReportFieldType.LONG_TEXT) 3 else 1,
                        enabled = !saving,
                        modifier = Modifier.fillMaxWidth().testTag("report-field-${field.fieldId}"),
                    )
                    ReportFieldType.SINGLE_CHOICE -> Column {
                        Text(label, style = MaterialTheme.typography.labelLarge)
                        field.options.forEach { option ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                RadioButton(
                                    selected = value == option.id,
                                    onClick = { values = values + (field.fieldId to option.id) },
                                    enabled = !saving,
                                    modifier = Modifier.testTag(
                                        "report-field-${field.fieldId}-option-${option.id}",
                                    ),
                                )
                                Text(option.label)
                            }
                        }
                    }
                    ReportFieldType.CHECKLIST, ReportFieldType.MULTIPLE_CHOICE -> if (field.hasPerItemResponses) {
                        ChecklistResponseEditor(
                            field, label, value, !saving, "report-field-option-${field.fieldId}",
                        ) { values = values + (field.fieldId to it) }
                    } else Column {
                        Text(label, style = MaterialTheme.typography.labelLarge)
                        val selected = value.split(',').filter(String::isNotBlank).toSet()
                        field.options.forEach { option ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = option.id in selected,
                                    onCheckedChange = { checked ->
                                        val next = if (checked) selected + option.id else selected - option.id
                                        values = values + (field.fieldId to next.sorted().joinToString(","))
                                    },
                                    enabled = !saving,
                                    modifier = Modifier.testTag(
                                        "report-field-option-${field.fieldId}-${option.id}",
                                    ),
                                )
                                Text(option.label)
                            }
                        }
                    }
                    ReportFieldType.REPEATABLE_ROW -> RepeatableRowsFieldEditor(
                        field = field,
                        value = value,
                        enabled = !saving,
                        tagPrefix = "report-field-${field.fieldId}",
                        onValueChange = { values = values + (field.fieldId to it) },
                    )
                    ReportFieldType.BOOLEAN -> Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(label, modifier = Modifier.weight(1f))
                        Switch(
                            checked = value == "true",
                            onCheckedChange = { checked ->
                                values = values + (field.fieldId to checked.toString())
                            },
                            enabled = !saving,
                            modifier = Modifier
                                .testTag("report-field-${field.fieldId}")
                                .semantics { contentDescription = label },
                        )
                    }
                }
            }
            error?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("report-field-error").semantics {
                        liveRegion = LiveRegionMode.Polite
                    },
                )
            }
            Button(
                onClick = { onSave(values) },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("report-field-save"),
            ) { Text(if (saving) "Menyimpan…" else "Simpan informasi") }
            OutlinedButton(
                onClick = {
                    values = savedValues.toMap()
                    editing = false
                },
                enabled = !saving,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
            ) { Text("Batal") }
        } else {
            fields.forEach { field ->
                val value = values[field.fieldId].orEmpty()
                Text("${field.label}: ${if (value.isBlank()) "Belum diisi" else ReportFieldValueCodec.displayValue(field, value)}")
            }
            OutlinedButton(
                onClick = { editing = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("edit-report-fields"),
            ) { Text("Isi informasi tambahan") }
        }
    }
}

@Composable
private fun FotoLaporBottomNavigation(
    selectedDestination: String,
    onSelect: (String) -> Unit,
    onCamera: () -> Unit,
) {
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
                label = { Text("Beranda", style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier.testTag("bottom-nav-home"),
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
                icon = { Text("▦", fontSize = 20.sp) },
                label = { Text("Proyek", style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier.testTag("bottom-nav-projects"),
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
                            Text("📷", fontSize = 19.sp)
                        }
                    }
                },
                label = {
                    Text(
                        "Kamera",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                },
                modifier = Modifier
                    .semantics { contentDescription = "Ambil foto untuk laporan aktif" }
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
                icon = { Text("▧", fontSize = 20.sp) },
                label = { Text("Template", style = MaterialTheme.typography.labelSmall) },
                modifier = Modifier.testTag("bottom-nav-templates"),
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
                label = {
                    Text(
                        "Pengaturan",
                        maxLines = 1,
                        softWrap = false,
                        style = MaterialTheme.typography.labelSmall,
                    )
                },
                modifier = Modifier.testTag("bottom-nav-settings"),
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
    categoryOptions: List<TemplatePhotoCategory>,
    onCategoryChange: (String?) -> Unit,
    onCaptionSave: (String?) -> Unit,
    pairCandidates: List<PhotoEntity>,
    onPairPhoto: (String) -> Unit,
    onUnpairPhoto: () -> Unit,
    onClose: () -> Unit,
    onDelete: () -> Unit,
) {
    var captionDraft by rememberSaveable(photo.id, photo.caption) {
        mutableStateOf(photo.caption.orEmpty())
    }
    var pairMenuExpanded by rememberSaveable(photo.id) { mutableStateOf(false) }
    val pairableRole = photo.categoryId == "BEFORE" || photo.categoryId == "AFTER"
    Surface(modifier = Modifier.fillMaxSize().testTag("photo-viewer"), color = Color(0xFF0B0B0B)) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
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
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 16.dp),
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
                                modifier = Modifier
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
                            pairCandidates.forEachIndexed { candidateIndex, candidate ->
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
            Row(Modifier.fillMaxWidth().padding(12.dp)) {
                TextButton(onClick = onDelete, modifier = Modifier.testTag("photo-viewer-delete")) {
                    Text("Hapus foto", color = Color(0xFFFFB4AB))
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
    val preview by produceState<ImageBitmap?>(initialValue = null, photo.id) {
        value = try {
            photoRepository.thumbnail(photo)?.asImageBitmap()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
    }
    Box(modifier.background(Color(0xFFEEF1F4)), contentAlignment = Alignment.Center) {
        val bitmap = preview
        if (bitmap != null) {
            Image(
                bitmap = bitmap,
                contentDescription = "Foto ${index + 1}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text("FOTO ${index + 1}", style = MaterialTheme.typography.labelSmall, color = Color(0xFF667085))
        }
    }
}

@Composable
private fun PhotoFullPreview(
    photo: PhotoEntity,
    photoRepository: PhotoRepository,
    modifier: Modifier = Modifier,
) {
    val preview by produceState<ImageBitmap?>(initialValue = null, photo.id) {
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
    data class Day(val date: String, val reportCount: Int, val photoCount: Int) : ReportRow
    data class Item(val report: ReportDraft) : ReportRow
}

@Composable
private fun ReportDayHeader(date: String, reportCount: Int, photoCount: Int) {
    Row(
        modifier = Modifier.fillMaxWidth().testTag("report-day-$date"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(dayLabel(date), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        Text(
            "$reportCount laporan \u00b7 $photoCount foto",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

