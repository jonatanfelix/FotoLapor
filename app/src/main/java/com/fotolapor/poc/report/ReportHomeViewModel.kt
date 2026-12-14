package com.fotolapor.poc.report

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.fotolapor.poc.report.data.AutoLaporRepository
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportRepository
import com.fotolapor.poc.report.data.PhotoRepository
import com.fotolapor.poc.docx.TemplateDocument
import com.fotolapor.poc.docx.TemplateImage
import com.fotolapor.poc.docx.DocxImporter
import com.fotolapor.poc.docx.ImportErrorCode
import com.fotolapor.poc.docx.ImportException
import com.fotolapor.poc.docx.UnsupportedWordFeature
import com.fotolapor.poc.docx.DocxImportDiagnosticCode
import com.fotolapor.poc.docx.DocxImportDiagnosticStore
import com.fotolapor.poc.docx.docxImportErrorMessage
import com.fotolapor.poc.docx.detectedDocxPlaceholders
import com.fotolapor.poc.docx.DocxPhotoFlowDraft
import com.fotolapor.poc.docx.PhotoFlowCategories
import com.fotolapor.poc.docx.defaultPhotoFlowMappingDrafts
import com.fotolapor.poc.docx.normalizePhotoFlowMappings
import com.fotolapor.poc.docx.photoFlowMappingIssue
import com.fotolapor.poc.docx.safeDocxDisplayName
import com.fotolapor.poc.template.CustomTemplateBlock
import com.fotolapor.poc.template.CustomTemplatePageOrientation
import com.fotolapor.poc.report.data.ReportTemplateSnapshot
import com.fotolapor.poc.template.StoredTemplate
import com.fotolapor.poc.template.StoredTemplateRevision
import com.fotolapor.poc.template.TemplateDocumentStore
import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import com.fotolapor.poc.report.data.PhotoImportException
import com.fotolapor.poc.report.data.PhotoImportIssue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

internal sealed interface ReportSaveResult {
    data object Saved : ReportSaveResult
    data class ValidationFailed(val message: String) : ReportSaveResult
    data object SavedButSessionUnknown : ReportSaveResult
    data object OutcomeUnknown : ReportSaveResult
}

internal data class PhotoImportProgress(
    val reportId: String,
    val total: Int,
    val completed: Int,
    val imported: Int,
    val failures: Map<PhotoImportIssue, Int>,
    val inProgress: Boolean,
    val duplicateCount: Int = 0,
) {
    val failedCount: Int get() = failures.values.sum()
}
internal data class PendingProductPdfDestinationPicker(
    val reportId: String,
    val jobId: String,
)

internal data class ProductPdfDestinationPickerResult(
    val sequence: Long,
    val request: PendingProductPdfDestinationPicker?,
    val resultCode: Int,
    val uri: Uri?,
    val flags: Int,
)

internal data class CustomTemplateEditorDraft(
    val name: String,
    val blocks: List<CustomTemplateBlock>,
    val orientation: CustomTemplatePageOrientation,
    val logo: TemplateImage?,
    val templateId: String? = null,
    val expectedContentRevision: Int? = null,
    val originalDocument: TemplateDocument? = null,
    val photosPerPage: Int? = null,
    val documentPalette: com.fotolapor.poc.layout.DocumentPalette = com.fotolapor.poc.layout.DocumentPalette.DEFAULT,
)

internal sealed interface DocxTemplateImportState {
    data object Idle : DocxTemplateImportState
    data class Importing(val documentName: String) : DocxTemplateImportState
    data class Ready(
        val documentName: String,
        val document: TemplateDocument,
        val detectedPlaceholders: List<String>,
        val photoFlowDrafts: List<DocxPhotoFlowDraft> = defaultPhotoFlowMappingDrafts(document),
    ) : DocxTemplateImportState
    data class Rejected(
        val documentName: String,
        val message: String,
        val unknownTokens: List<String> = emptyList(),
        val unsupportedFeature: UnsupportedWordFeature? = null,
    ) : DocxTemplateImportState
}

internal class ReportHomeViewModel(
    val repository: ReportRepository,
    private val database: ReportDatabase,
    val photoRepository: PhotoRepository,
    val deletionCoordinator: ReportDeletionCoordinator,
    val databaseName: String = "reports.db",
    private val templateStore: TemplateDocumentStore? = null,
    private val docxImportDiagnosticStore: DocxImportDiagnosticStore? = null,
    private val templateDraftFile: TemplateDraftFile? = null,
) : ViewModel() {
    internal val autoLapor = AutoLaporRepository(database)
    internal val backupDatabase get() = database

    private val saveScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val docxSaveMutex = Mutex()
    private var docxImportJob: Job? = null
    private var docxImportGeneration = 0L

    var docxTemplateImportState by mutableStateOf<DocxTemplateImportState>(DocxTemplateImportState.Idle)
        private set
    var savingImportedDocxTemplate by mutableStateOf(false)
        private set

    var customTemplateEditorDraft: CustomTemplateEditorDraft? by mutableStateOf(null)
        private set
    private val templateDraftMutex = Mutex()
    private var templateDraftWrite: Job? = null
    var templateDraftStorageError by mutableStateOf<String?>(null)
        private set

    fun updateCustomTemplateEditorDraft(draft: CustomTemplateEditorDraft) {
        customTemplateEditorDraft = draft
        queueTemplateDraftWrite(draft)
    }

    fun clearCustomTemplateEditorDraft() {
        customTemplateEditorDraft = null
        queueTemplateDraftWrite(null)
    }

    suspend fun restoreTemplateDraft(): CustomTemplateEditorDraft? =
        customTemplateEditorDraft ?: templateDraftMutex.withLock {
            withContext(Dispatchers.IO) { templateDraftFile?.read() }
        }

    suspend fun flushTemplateDraft() {
        templateDraftWrite?.join()
        if (templateDraftStorageError != null) {
            val draft = customTemplateEditorDraft
            templateDraftMutex.withLock {
                withContext(Dispatchers.IO) { templateDraftFile?.write(draft) }
            }
            templateDraftStorageError = null
        }
    }

    private fun queueTemplateDraftWrite(draft: CustomTemplateEditorDraft?) {
        val file = templateDraftFile ?: return
        templateDraftWrite?.cancel()
        templateDraftWrite = saveScope.launch {
            try {
                templateDraftMutex.withLock { withContext(Dispatchers.IO) { file.write(draft) } }
                templateDraftStorageError = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                templateDraftStorageError = "Draf belum tersimpan di perangkat."
            }
        }
    }

    var deletionRecoveryError by mutableStateOf<String?>(null)
        private set

    init {
        saveScope.launch {
            try {
                withContext(Dispatchers.IO) { deletionCoordinator.recoverPending() }
                deletionRecoveryError = null
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                deletionRecoveryError =
                    "Penghapusan tertunda belum dapat dilanjutkan. File sumber dan laporan lain tetap aman."
            }
        }
    }

    var saving by mutableStateOf(false)
        private set

    var saveResult by mutableStateOf<ReportSaveResult?>(null)
        private set

    var photoImportProgress by mutableStateOf<PhotoImportProgress?>(null)

    var pendingProductPdfDestinationPicker by mutableStateOf<PendingProductPdfDestinationPicker?>(null)
        private set

    var productPdfDestinationPickerResult by mutableStateOf<ProductPdfDestinationPickerResult?>(null)
        private set

    private var destinationPickerResultSequence = 0L
        private set

    fun importPhotos(reportId: String, uris: List<Uri>, contentResolver: ContentResolver) {
        if (uris.isEmpty() || photoImportProgress?.inProgress == true) return
        saveScope.launch {
            val failures = mutableMapOf<PhotoImportIssue, Int>()
            var imported = 0
            var duplicateCount = 0
            photoImportProgress = PhotoImportProgress(
                reportId = reportId,
                total = uris.size,
                completed = 0,
                imported = 0,
                failures = emptyMap(),
                inProgress = true,
            )
            uris.forEachIndexed { index, uri ->
                try {
                    val result = withContext(Dispatchers.IO) {
                        // A pending picker result can arrive after Activity recreation,
                        // before the project list/session state has reloaded.
                        val target = requireNotNull(repository.report(reportId))
                        check(!target.isSessionSnapshot() && database.autoLaporDao().session(reportId) == null)
                        photoRepository.importPickedPhoto(reportId, uri, contentResolver)
                    }
                    imported++
                    if (result.isDuplicate) duplicateCount++
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: PhotoImportException) {
                    failures[failure.issue] = (failures[failure.issue] ?: 0) + 1
                } catch (_: Exception) {
                    failures[PhotoImportIssue.READ_FAILED] =
                        (failures[PhotoImportIssue.READ_FAILED] ?: 0) + 1
                }
                photoImportProgress = PhotoImportProgress(
                    reportId = reportId,
                    total = uris.size,
                    completed = index + 1,
                    imported = imported,
                    failures = failures.toMap(),
                    duplicateCount = duplicateCount,
                    inProgress = index + 1 < uris.size,
                )
            }
        }
    }


    suspend fun customTemplates(): List<StoredTemplate> =
        withContext(Dispatchers.IO) { requireTemplateStore().list() }

    suspend fun customTemplate(id: String): StoredTemplate? =
        withContext(Dispatchers.IO) { requireTemplateStore().list().firstOrNull { it.id == id } }

    suspend fun saveCustomTemplate(name: String, document: TemplateDocument): StoredTemplate =
        withContext(Dispatchers.IO) {
            requireTemplateStore().save(name, document, sourceKind = "IN_APP")
        }

    suspend fun loadCustomTemplateRevision(template: StoredTemplate): StoredTemplateRevision =
        withContext(Dispatchers.IO) {
            requireTemplateStore().loadPinnedRevision(
                template.id,
                template.contentRevision,
                template.schemaVersion,
                template.contentSha256,
            )
        }

    suspend fun saveCustomTemplateRevision(
        id: String,
        expectedContentRevision: Int,
        name: String,
        document: TemplateDocument,
    ): StoredTemplate =
        withContext(Dispatchers.IO) {
            requireTemplateStore().saveRevision(id, expectedContentRevision, name, document)
        }

    suspend fun renameCustomTemplate(template: StoredTemplate, newName: String): StoredTemplate =
        withContext(Dispatchers.IO) {
            val store = requireTemplateStore()
            val revision = store.loadPinnedRevision(
                template.id,
                template.contentRevision,
                template.schemaVersion,
                template.contentSha256,
            )
            store.saveRevision(
                template.id,
                expectedContentRevision = template.contentRevision,
                name = newName,
                template = revision.document,
            )
        }

    fun importDocxTemplate(uri: Uri, contentResolver: ContentResolver) {
        if (docxImportJob?.isActive == true || savingImportedDocxTemplate) return
        val generation = ++docxImportGeneration
        docxTemplateImportState = DocxTemplateImportState.Importing("Memeriksa dokumen…")
        docxImportJob = saveScope.launch {
            try {
                val documentName = withContext(Dispatchers.IO) {
                    queryDocxDisplayName(uri, contentResolver)
                }
                if (generation != docxImportGeneration) return@launch
                docxTemplateImportState = DocxTemplateImportState.Importing(documentName)
                val importContext = currentCoroutineContext()
                val document = withContext(Dispatchers.IO) {
                    val input = contentResolver.openInputStream(uri) ?: throw IOException()
                    input.use { DocxImporter().import(it) { importContext.ensureActive() } }
                }
                if (generation == docxImportGeneration) {
                    docxTemplateImportState = DocxTemplateImportState.Ready(
                        documentName = documentName,
                        document = document,
                        detectedPlaceholders = detectedDocxPlaceholders(document),
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: ImportException) {
                recordDocxImportFailure(failure)
                if (generation == docxImportGeneration) {
                    docxTemplateImportState = DocxTemplateImportState.Rejected(
                        documentName = (docxTemplateImportState as? DocxTemplateImportState.Importing)
                            ?.documentName ?: "Dokumen DOCX",
                        message = docxImportErrorMessage(failure),
                        unknownTokens = failure.unknownTokens,
                        unsupportedFeature = failure.unsupportedFeature,
                    )
                }
            } catch (_: Exception) {
                recordDocxSourceReadFailure()
                if (generation == docxImportGeneration) {
                    docxTemplateImportState = DocxTemplateImportState.Rejected(
                        documentName = (docxTemplateImportState as? DocxTemplateImportState.Importing)
                            ?.documentName ?: "Dokumen DOCX",
                        message = "DOCX tidak dapat dibaca. Pilih file lokal yang dapat dibuka, lalu coba lagi.",
                    )
                }
            }
        }
    }

    fun clearDocxTemplateImport() {
        docxImportGeneration++
        docxImportJob?.cancel()
        docxImportJob = null
        docxTemplateImportState = DocxTemplateImportState.Idle
    }
    fun updateDocxPhotoFlowCategory(index: Int, categoryId: String?) {
        val ready = docxTemplateImportState as? DocxTemplateImportState.Ready ?: return
        if (index !in ready.photoFlowDrafts.indices ||
            categoryId != null && categoryId !in PhotoFlowCategories.supportedIds) return
        val drafts = ready.photoFlowDrafts.toMutableList()
        drafts[index] = drafts[index].copy(categoryId = categoryId)
        docxTemplateImportState = ready.copy(photoFlowDrafts = drafts)
    }

    fun updateDocxPhotoFlowRepeat(index: Int, allowRepeat: Boolean) {
        val ready = docxTemplateImportState as? DocxTemplateImportState.Ready ?: return
        if (index !in ready.photoFlowDrafts.indices) return
        val drafts = ready.photoFlowDrafts.toMutableList()
        drafts[index] = drafts[index].copy(allowRepeat = allowRepeat)
        docxTemplateImportState = ready.copy(photoFlowDrafts = drafts)
    }

    suspend fun saveImportedDocxTemplate(name: String): StoredTemplate = docxSaveMutex.withLock {
        val candidate = withContext(Dispatchers.Main.immediate) {
            val ready = docxTemplateImportState as? DocxTemplateImportState.Ready
                ?: throw IllegalStateException("Tidak ada kandidat template DOCX yang siap disimpan.")
            photoFlowMappingIssue(ready.document, ready.photoFlowDrafts)?.let {
                throw IllegalArgumentException(it)
            }
            savingImportedDocxTemplate = true
            ready
        }
        try {
            val saved = withContext(Dispatchers.IO) {
                val normalized = normalizePhotoFlowMappings(candidate.document, candidate.photoFlowDrafts)
                DocxTemplateCandidatePreviewBuilder.create(normalized)
                requireTemplateStore().save(name, normalized, sourceKind = "DOCX")
            }
            withContext(Dispatchers.Main.immediate) {
                if (docxTemplateImportState === candidate) {
                    docxTemplateImportState = DocxTemplateImportState.Idle
                }
            }
            saved
        } finally {
            withContext(Dispatchers.Main.immediate) {
                savingImportedDocxTemplate = false
            }
        }
    }

    private fun queryDocxDisplayName(uri: Uri, contentResolver: ContentResolver): String {
        val name = runCatching {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
                }
        }.getOrNull()
        return safeDocxDisplayName(name)
    }

    private fun recordDocxImportFailure(failure: ImportException) {
        val code = when (failure.code) {
            ImportErrorCode.NOT_DOCX -> DocxImportDiagnosticCode.NOT_DOCX
            ImportErrorCode.PACKAGE_CORRUPT -> DocxImportDiagnosticCode.PACKAGE_CORRUPT
            ImportErrorCode.PACKAGE_LIMIT_EXCEEDED -> DocxImportDiagnosticCode.PACKAGE_LIMIT_EXCEEDED
            ImportErrorCode.UNSAFE_RELATIONSHIP -> DocxImportDiagnosticCode.UNSAFE_RELATIONSHIP
            ImportErrorCode.XML_NOT_SUPPORTED -> DocxImportDiagnosticCode.XML_NOT_SUPPORTED
            ImportErrorCode.UNKNOWN_PLACEHOLDER -> DocxImportDiagnosticCode.UNKNOWN_PLACEHOLDER
            ImportErrorCode.UNSUPPORTED_ELEMENT -> DocxImportDiagnosticCode.UNSUPPORTED_ELEMENT
        }
        runCatching { docxImportDiagnosticStore?.record(code, failure.unsupportedFeature) }
    }

    private fun recordDocxSourceReadFailure() {
        runCatching { docxImportDiagnosticStore?.record(DocxImportDiagnosticCode.SOURCE_READ_FAILED) }
    }

    suspend fun softDeleteCustomTemplate(id: String): Boolean =
        withContext(Dispatchers.IO) { requireTemplateStore().softDelete(id) }

    fun saveDraft(
        projectId: String,
        template: BuiltInTemplate,
        title: String,
        jobDate: String,
        staffName: String,
        locationText: String?,
        reportId: String,
        defaultWatermarkPreferences: DefaultPhotoWatermarkPreferences = DefaultPhotoWatermarkPreferences(),
    ) {
        saveDraft(reportId) {
            repository.createDraft(
                projectId,
                template,
                title,
                jobDate,
                staffName,
                locationText,
                reportId,
                photoWatermarkDefaultsOverride =
                    defaultWatermarkPreferences.applyTo(template.photoWatermarkDefaults),
            )
        }
    }

    fun saveCustomDraft(
        projectId: String,
        templateId: String,
        title: String,
        jobDate: String,
        staffName: String,
        locationText: String?,
        reportId: String,
        defaultWatermarkPreferences: DefaultPhotoWatermarkPreferences = DefaultPhotoWatermarkPreferences(),
    ) {
        saveDraft(reportId) {
            val snapshot = withContext(Dispatchers.IO) {
                val store = requireTemplateStore()
                val stored = store.list().firstOrNull { it.id == templateId }
                    ?: throw IllegalArgumentException("Template kustom tidak lagi tersedia.")
                val document = store.load(stored.id)
                ReportTemplateSnapshot(
                    id = stored.id,
                    name = stored.name,
                    schemaVersion = stored.schemaVersion,
                    contentRevision = stored.contentRevision,
                    definitionSha256 = stored.contentSha256,
                    photoWatermarkDefaults = document.photoWatermarkDefaults,
                )
            }
            repository.createDraft(
                projectId,
                snapshot.copy(
                    photoWatermarkDefaults = defaultWatermarkPreferences.applyTo(
                        snapshot.photoWatermarkDefaults,
                    ),
                ),
                title,
                jobDate,
                staffName,
                locationText,
                reportId,
            )
        }
    }

    private fun saveDraft(reportId: String, create: suspend () -> Unit) {
        if (saving) return
        saving = true
        saveResult = null
        saveScope.launch {
            try {
                create()
                saveResult = ReportSaveResult.Saved
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: IllegalArgumentException) {
                saveResult = ReportSaveResult.ValidationFailed(
                    failure.message ?: "Periksa judul, tanggal, dan nama petugas.",
                )
            } catch (_: Exception) {
                val persisted = try {
                    repository.report(reportId) != null
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    false
                }
                saveResult = if (persisted) {
                    ReportSaveResult.SavedButSessionUnknown
                } else {
                    ReportSaveResult.OutcomeUnknown
                }
            } finally {
                saving = false
            }
        }
    }

    private fun requireTemplateStore(): TemplateDocumentStore =
        checkNotNull(templateStore) { "Template kustom belum dapat disimpan pada layar ini." }

    fun consumeSaveResult() {
        saveResult = null
    }

    fun prepareProductPdfDestinationPicker(reportId: String, jobId: String) {
        require(reportId.isNotBlank() && jobId.isNotBlank())
        check(pendingProductPdfDestinationPicker == null) {
            "A PDF destination picker is already active."
        }
        productPdfDestinationPickerResult = null
        pendingProductPdfDestinationPicker = PendingProductPdfDestinationPicker(reportId, jobId)
    }

    fun clearProductPdfDestinationPicker(reportId: String, jobId: String) {
        if (pendingProductPdfDestinationPicker == PendingProductPdfDestinationPicker(reportId, jobId)) {
            pendingProductPdfDestinationPicker = null
        }
    }

    fun receiveProductPdfDestinationPickerResult(resultCode: Int, uri: Uri?, flags: Int) {
        productPdfDestinationPickerResult = ProductPdfDestinationPickerResult(
            sequence = ++destinationPickerResultSequence,
            request = pendingProductPdfDestinationPicker,
            resultCode = resultCode,
            uri = uri,
            flags = flags,
        )
        pendingProductPdfDestinationPicker = null
    }

    fun consumeProductPdfDestinationPickerResult(sequence: Long) {
        if (productPdfDestinationPickerResult?.sequence == sequence) {
            productPdfDestinationPickerResult = null
        }
    }

    override fun onCleared() {
        // An import finishing its atomic commit can still submit a seal during
        // cancellation. Let both owners quiesce before closing their shared Room.
        checkNotNull(saveScope.coroutineContext[Job]).invokeOnCompletion {
            photoRepository.finishSealing { database.close() }
        }
        saveScope.cancel()
    }
}
