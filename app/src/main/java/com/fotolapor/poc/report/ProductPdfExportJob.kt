package com.fotolapor.poc.report

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.system.ErrnoException
import android.os.SystemClock
import android.system.Os
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import com.fotolapor.poc.report.data.AutoLaporSnapshot
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.PdfEvidenceRows
import com.fotolapor.poc.report.data.productPdfSha256
import com.fotolapor.poc.report.data.PhotoPlacementJson
import com.fotolapor.poc.report.data.PhotoRepository
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportDraft
import com.fotolapor.poc.report.data.ReportRepository
import com.fotolapor.poc.template.StoredTemplateRevision
import com.fotolapor.poc.template.TemplateDocumentStore
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigJson
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.Collections
import java.util.UUID

private val SAFE_EXPORT_JOB_ID = Regex("[0-9a-fA-F-]{36}")
private val SAFE_TEMPLATE_STORE_DIRECTORY_NAME = Regex("[A-Za-z0-9_.-]{1,100}")
private val SAFE_EXPORT_DATABASE_NAME = Regex("[A-Za-z0-9_.-]{1,100}")

internal fun productPdfForegroundServiceType(sdkInt: Int): Int =
    if (sdkInt >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0

internal data class ProductPdfExportRequestSnapshot(
    val report: ReportDraft,
    val orderedPhotoSources: List<PhotoEntity>,
    val acceptedWarningIds: List<String>,
    val maxImageEdgePixels: Int,
    val canonicalDefinition: String,
    val reportFieldValues: Map<String, String>,
    val schemaVersion: Int,
) {
    fun validateReference() {
        require(supportsSchemaVersion(schemaVersion)) { "Unsupported product export snapshot version." }
        require(PdfImageQuality.fromMaxImageEdgePixels(maxImageEdgePixels) != null) {
            "Product export snapshot image resolution is unsupported."
        }
        val builtIn = BuiltInTemplates.resolve(
            report.templateId,
            report.templateContentRevision,
            report.templateDefinitionSha256,
        )
        val auto = AutoLaporSnapshot.decode(report.autoLaporJson)
        if (builtIn in BuiltInTemplates.auto || auto != null) {
            require(schemaVersion >= 7 && builtIn in BuiltInTemplates.auto &&
                auto != null && auto.templateId == report.templateId &&
                auto.quality.maxImageEdgePixels == maxImageEdgePixels
            ) { "The saved AutoLapor profile and print settings do not match this document." }
        }
        if (report.templateId.startsWith("builtin.")) {
            require(builtIn != null && builtIn.schemaVersion == report.templateSchemaVersion &&
                builtIn.canonicalDefinition == canonicalDefinition
            ) {
                "Pinned built-in template definition no longer matches the saved export snapshot."
            }
        } else {
            val canonicalId = runCatching { UUID.fromString(report.templateId).toString() == report.templateId }
                .getOrDefault(false)
            require(canonicalId && report.templateContentRevision > 0 &&
                report.templateSchemaVersion > 0 &&
                report.templateDefinitionSha256.matches(Regex("[0-9a-f]{64}")) &&
                canonicalDefinition == report.templateDefinitionSha256
            ) { "Pinned custom template reference is invalid." }
        }
    }

    fun compile(customTemplate: StoredTemplateRevision? = null, evidenceStates: Map<String, String> = emptyMap(), frozenWatermarkLines: Map<String, List<String>> = emptyMap(), preStampedPhotoIds: Set<String> = emptySet()): ReportPreviewCompilation {
        validateReference()
        val builtIn = BuiltInTemplates.resolve(
            report.templateId,
            report.templateContentRevision,
            report.templateDefinitionSha256,
        )
        if (builtIn == null && customTemplate == null) {
            throw IllegalStateException("Pinned custom template revision is unavailable.")
        }
        val watermark = ReportPhotoWatermarkConfigJson.decode(report.photoWatermarkConfigJson)
        val placements = orderedPhotoSources.associate { photo ->
            photo.id to PhotoPlacementJson.decode(photo.layoutPlacementJson)
        }
        val compilation = ReportPreviewCompiler.compile(
            report = report,
            orderedPhotos = orderedPhotoSources,
            photoWatermarkConfig = watermark,
            photoPlacements = placements,
            customTemplate = customTemplate,
            reportFieldValues = reportFieldValues,
            evidenceStates = evidenceStates,
            frozenWatermarkLines = frozenWatermarkLines,
            preStampedPhotoIds = preStampedPhotoIds,
        )
        require(!compilation.isBlocking) {
            compilation.blockingError?.comparisonMessage ?: "Saved report snapshot cannot be laid out."
        }
        require(compilation.snapshot.canonicalDefinition == canonicalDefinition) {
            "Compiled template differs from the saved export snapshot."
        }
        require(compilation.warnings.all { it.id in acceptedWarningIds }) {
            "Saved export snapshot contains an unaccepted preview warning."
        }
        ProductPdfExportSnapshot.create(compilation, orderedPhotoSources)
        return compilation
    }

    companion object {
        const val LEGACY_SCHEMA_VERSION = 1
        // v7 freezes the printable session profile, stage order, layout and quality.
        const val CURRENT_SCHEMA_VERSION = 7

        fun supportsSchemaVersion(version: Int): Boolean =
            version in LEGACY_SCHEMA_VERSION..CURRENT_SCHEMA_VERSION

        fun capture(
            report: ReportDraft,
            compilation: ReportPreviewCompilation,
            orderedPhotoSources: List<PhotoEntity>,
            acceptedWarningIds: List<String>,
            maxImageEdgePixels: Int = PdfImageQuality.STANDARD.maxImageEdgePixels,
        ): ProductPdfExportRequestSnapshot {
            require(!compilation.isBlocking) {
                compilation.blockingError?.comparisonMessage ?: "A blocking preview cannot be queued for export."
            }
            require(compilation.snapshot.reportId == report.id &&
                compilation.snapshot.reportRevision == report.revision &&
                compilation.snapshot.templateId == report.templateId &&
                compilation.snapshot.templateSchemaVersion == report.templateSchemaVersion &&
                compilation.snapshot.templateContentRevision == report.templateContentRevision &&
                compilation.snapshot.templateDefinitionSha256 == report.templateDefinitionSha256 &&
                compilation.snapshot.autoLaporJson == report.autoLaporJson
            ) { "Report changed before its export snapshot was saved." }
            require(compilation.snapshot.photoIds == orderedPhotoSources.map(PhotoEntity::id)) {
                "Photo inputs do not match the report preview order."
            }
            require(compilation.snapshot.canonicalDefinition.isNotBlank()) {
                "Pinned template definition is missing from the report preview."
            }
            val accepted = acceptedWarningIds.distinct()
            require(compilation.warnings.all { it.id in accepted }) {
                "Resolve or accept every preview warning before exporting."
            }
            ProductPdfExportSnapshot.create(compilation, orderedPhotoSources)
            return ProductPdfExportRequestSnapshot(
                report = report.copy(),
                orderedPhotoSources = Collections.unmodifiableList(
                    ArrayList(orderedPhotoSources.map(PhotoEntity::copy)),
                ),
                acceptedWarningIds = Collections.unmodifiableList(ArrayList(accepted)),
                maxImageEdgePixels = compilation.snapshot.autoQuality?.maxImageEdgePixels ?: maxImageEdgePixels,
                canonicalDefinition = compilation.snapshot.canonicalDefinition,
                reportFieldValues = Collections.unmodifiableMap(
                    LinkedHashMap(compilation.snapshot.reportFieldValues),
                ),
                schemaVersion = CURRENT_SCHEMA_VERSION,
            ).also { it.validateReference() }
        }
    }
}

internal data class ProductPdfExportJobPointer(
    val reportId: String,
    val jobId: String,
    val snapshotSha256: String,
    val attemptId: String,
    val databaseName: String,
)

/** App-private, checksum-protected immutable snapshots plus one atomic latest-job pointer per report. */
internal class ProductPdfExportJobStore(private val rootDirectory: File) {
    fun saveSnapshot(jobId: String, snapshot: ProductPdfExportRequestSnapshot): String {
        validateUuid(jobId, "job")
        require(snapshot.schemaVersion == ProductPdfExportRequestSnapshot.CURRENT_SCHEMA_VERSION) {
            "New export snapshots must use the current schema."
        }
        snapshot.validateReference()
        val payload = ProductPdfExportRequestSnapshotCodec.encode(snapshot)
        val digest = sha256(payload)
        val destination = snapshotFile(jobId)
        if (destination.exists()) {
            val existing = loadSnapshot(jobId, digest)
            require(existing == snapshot) { "An export job cannot replace its immutable snapshot." }
            return digest
        }
        atomicWrite(
            destination,
            JSONObject().put("schema", snapshot.schemaVersion)
                .put("sha256", digest).put("payload", payload).toString(),
        )
        return digest
    }

    fun loadSnapshot(jobId: String, expectedSha256: String): ProductPdfExportRequestSnapshot {
        validateUuid(jobId, "job")
        require(expectedSha256.matches(Regex("[0-9a-f]{64}"))) { "Export snapshot digest is invalid." }
        val file = snapshotFile(jobId)
        if (!file.isFile) throw IllegalStateException("Saved export snapshot is missing.")
        val envelope = try {
            JSONObject(file.readText(Charsets.UTF_8))
        } catch (failure: Exception) {
            throw IllegalStateException("Saved export snapshot is corrupt.", failure)
        }
        val payload = envelope.optString("payload", "")
        val envelopeSchema = envelope.optInt("schema", -1)
        val actualSha = sha256(payload)
        if (!ProductPdfExportRequestSnapshot.supportsSchemaVersion(envelopeSchema) ||
            envelope.optString("sha256") != expectedSha256 || actualSha != expectedSha256
        ) {
            throw IllegalStateException("Saved export snapshot checksum or schema does not match.")
        }
        return try {
            ProductPdfExportRequestSnapshotCodec.decode(payload).also {
                require(it.schemaVersion == envelopeSchema) {
                    "Saved export snapshot envelope and payload schemas do not match."
                }
                it.validateReference()
            }
        } catch (failure: Exception) {
            if (failure is IllegalStateException) throw failure
            throw IllegalStateException("Saved export snapshot cannot be restored.", failure)
        }
    }

    fun savePointer(pointer: ProductPdfExportJobPointer) {
        validatePointer(pointer)
        atomicWrite(pointerFile(pointer.reportId), pointer.toJson().toString())
    }

    fun loadPointer(reportId: String): ProductPdfExportJobPointer? {
        validateReportId(reportId)
        val file = pointerFile(reportId)
        if (!file.isFile) return null
        return try {
            pointerFromJson(JSONObject(file.readText(Charsets.UTF_8))).also {
                require(it.reportId == reportId)
                validatePointer(it)
            }
        } catch (failure: Exception) {
            throw IllegalStateException("Saved export job status is corrupt.", failure)
        }
    }

    fun retryPointer(current: ProductPdfExportJobPointer, newAttemptId: String): ProductPdfExportJobPointer {
        validatePointer(current)
        validateUuid(newAttemptId, "attempt")
        require(loadPointer(current.reportId) == current) { "Export job changed before retry." }
        loadSnapshot(current.jobId, current.snapshotSha256)
        return current.copy(attemptId = newAttemptId).also(::savePointer)
    }
    fun snapshotJobIdsForReport(reportId: String): List<String> {
        validateReportId(reportId)
        val directory = File(rootDirectory, "snapshots")
        if (!directory.exists()) return emptyList()
        if (!directory.isDirectory) throw IOException("Export snapshot storage is not a directory.")
        val files = directory.listFiles() ?: throw IOException("Export snapshots cannot be enumerated.")
        if (files.any { it.isFile && it.extension == "tmp" }) {
            throw IOException("An incomplete export snapshot cannot be assigned safely to a report.")
        }
        return files.mapNotNull { file ->
            if (!file.isFile || file.extension != "json") return@mapNotNull null
            val jobId = file.nameWithoutExtension
            validateUuid(jobId, "job")
            val envelope = try {
                JSONObject(file.readText(Charsets.UTF_8))
            } catch (failure: Exception) {
                throw IOException("Export snapshot ownership cannot be verified.", failure)
            }
            val payload = envelope.optString("payload", "")
            val envelopeSchema = envelope.optInt("schema", -1)
            if (!ProductPdfExportRequestSnapshot.supportsSchemaVersion(envelopeSchema) ||
                envelope.optString("sha256") != sha256(payload)
            ) throw IOException("Export snapshot ownership checksum is invalid.")
            val payloadRoot = try {
                JSONObject(payload)
            } catch (failure: Exception) {
                throw IOException("Export snapshot ownership cannot be verified.", failure)
            }
            if (payloadRoot.optInt("schemaVersion", -1) != envelopeSchema) {
                throw IOException("Export snapshot envelope and payload schemas do not match.")
            }
            val snapshotReportId = try {
                payloadRoot.getJSONObject("report").getString("id")
            } catch (failure: Exception) {
                throw IOException("Export snapshot report ownership is invalid.", failure)
            }
            jobId.takeIf { snapshotReportId == reportId }
        }
    }

    fun deleteArtifactsForReport(reportId: String) {
        validateReportId(reportId)
        snapshotJobIdsForReport(reportId).forEach { jobId ->
            deleteOwnedArtifact(snapshotFile(jobId))
        }
        deleteOwnedArtifact(pointerFile(reportId))
        check(snapshotJobIdsForReport(reportId).isEmpty()) {
            "Report export snapshots remain after cleanup."
        }
        check(!pointerFile(reportId).exists()) { "Report export pointer remains after cleanup." }
    }

    private fun deleteOwnedArtifact(file: File) {
        val root = rootDirectory.canonicalFile
        val parent = file.parentFile?.canonicalFile ?: throw IOException("Export artifact has no parent.")
        val canonical = file.canonicalFile
        if (canonical.parentFile != parent || !canonical.path.startsWith(root.path + File.separator)) {
            throw IOException("Export artifact points outside app-private storage.")
        }
        if (file.exists() && !file.isFile) throw IOException("Export artifact is not a regular file.")
        if (file.exists() && !file.delete() && file.exists()) {
            throw IOException("Export artifact could not be deleted.")
        }
    }


    private fun snapshotFile(jobId: String): File = File(File(rootDirectory, "snapshots"), "$jobId.json")
    private fun pointerFile(reportId: String): File = File(File(rootDirectory, "latest"), "$reportId.json")

    private fun atomicWrite(destination: File, content: String) {
        val parent = destination.parentFile ?: throw IOException("Export job path has no parent directory.")
        if (!parent.isDirectory && !parent.mkdirs()) throw IOException("Export job directory is unavailable.")
        val temporary = File.createTempFile("${destination.name.take(24)}-", ".tmp", parent)
        try {
            FileOutputStream(temporary).use { output ->
                output.write(content.toByteArray(Charsets.UTF_8))
                output.fd.sync()
            }
            try {
                Os.rename(temporary.absolutePath, destination.absolutePath)
            } catch (failure: ErrnoException) {
                throw IOException("Export job state could not be committed atomically.", failure)
            }
        } finally {
            temporary.delete()
        }
    }

    private fun validatePointer(pointer: ProductPdfExportJobPointer) {
        validateReportId(pointer.reportId)
        validateUuid(pointer.jobId, "job")
        validateUuid(pointer.attemptId, "attempt")
        require(pointer.snapshotSha256.matches(Regex("[0-9a-f]{64}"))) { "Export snapshot digest is invalid." }
        require(
            SAFE_EXPORT_DATABASE_NAME.matches(pointer.databaseName) &&
                !pointer.databaseName.startsWith('.') && !pointer.databaseName.contains(".."),
        ) { "Report database name is invalid." }
    }

    private fun validateReportId(reportId: String) {
        require(reportId.matches(Regex("[A-Za-z0-9_-]{1,80}"))) { "Report ID is invalid for export storage." }
    }

    private fun validateUuid(id: String, label: String) {
        require(SAFE_EXPORT_JOB_ID.matches(id) && runCatching { UUID.fromString(id) }.isSuccess) {
            "Export $label ID is invalid."
        }
    }

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
}

internal class ProductPdfExportCoordinator(
    private val context: Context,
    private val store: ProductPdfExportJobStore = ProductPdfExportJobStore(
        File(context.applicationContext.filesDir, "product-pdf-jobs"),
    ),
    private val workManager: WorkManager = WorkManager.getInstance(context.applicationContext),
    private val databaseName: String,
    private val templateStoreDirectoryName: String = "templates",
) {
    init {
        require(
            SAFE_TEMPLATE_STORE_DIRECTORY_NAME.matches(templateStoreDirectoryName) &&
                templateStoreDirectoryName != "." && templateStoreDirectoryName != "..",
        ) { "Invalid template store directory name." }
    }

    suspend fun startNew(
        report: ReportDraft,
        compilation: ReportPreviewCompilation,
        orderedPhotoSources: List<PhotoEntity>,
        acceptedWarningIds: List<String>,
        maxImageEdgePixels: Int = PdfImageQuality.STANDARD.maxImageEdgePixels,
    ): ProductPdfExportJobPointer = ReportDeletionGate.mutex.withLock {
        withContext(Dispatchers.IO) {
            ReportDeletionGate.requireExportable(context, databaseName, report.id)
            val uniqueName = uniqueWorkName(report.id)
            val currentWork = workManager.getWorkInfosForUniqueWork(uniqueName).get()
            if (currentWork.any { !it.state.isFinished }) {
                store.loadPointer(report.id)?.let { return@withContext it }
                throw IllegalStateException("An export is already running for this report.")
            }
            val snapshot = ProductPdfExportRequestSnapshot.capture(
                report,
                compilation,
                orderedPhotoSources,
                acceptedWarningIds,
                maxImageEdgePixels = maxImageEdgePixels,
            )
            val jobId = UUID.randomUUID().toString()
            val snapshotSha = store.saveSnapshot(jobId, snapshot)
            val pointer = ProductPdfExportJobPointer(
                reportId = report.id,
                jobId = jobId,
                snapshotSha256 = snapshotSha,
                attemptId = UUID.randomUUID().toString(),
                databaseName = databaseName,
            )
            store.savePointer(pointer)
            enqueue(pointer, ExistingWorkPolicy.KEEP)
            pointer
        }
    }

    suspend fun retry(pointer: ProductPdfExportJobPointer): ProductPdfExportJobPointer =
        ReportDeletionGate.mutex.withLock {
            withContext(Dispatchers.IO) {
                ReportDeletionGate.requireExportable(context, databaseName, pointer.reportId)
                val current = store.loadPointer(pointer.reportId)
                    ?: throw IllegalStateException("Saved export job is unavailable.")
                require(current == pointer) { "Export job changed before retry." }
                val currentWork = workManager.getWorkInfosForUniqueWork(uniqueWorkName(pointer.reportId)).get()
                check(currentWork.none { !it.state.isFinished }) { "An export is still running." }
                val snapshot = store.loadSnapshot(pointer.jobId, pointer.snapshotSha256)
                require(snapshot.report.id == pointer.reportId) { "Saved export snapshot belongs to another report." }
                val next = store.retryPointer(pointer, UUID.randomUUID().toString())
                enqueue(next, ExistingWorkPolicy.REPLACE)
                next
            }
        }

    suspend fun cancel(pointer: ProductPdfExportJobPointer) = withContext(Dispatchers.IO) {
        require(store.loadPointer(pointer.reportId) == pointer) { "Export job changed before cancellation." }
        workManager.cancelUniqueWork(uniqueWorkName(pointer.reportId)).result.get()
    }

    private fun enqueue(pointer: ProductPdfExportJobPointer, policy: ExistingWorkPolicy) {
        val request = OneTimeWorkRequestBuilder<ProductPdfExportWorker>()
            .setInputData(
                workDataOf(
                    ProductPdfExportWorker.KEY_REPORT_ID to pointer.reportId,
                    ProductPdfExportWorker.KEY_JOB_ID to pointer.jobId,
                    ProductPdfExportWorker.KEY_SNAPSHOT_SHA256 to pointer.snapshotSha256,
                    ProductPdfExportWorker.KEY_ATTEMPT_ID to pointer.attemptId,
                    ProductPdfExportWorker.KEY_DATABASE_NAME to pointer.databaseName,
                    ProductPdfExportWorker.KEY_TEMPLATE_STORE_DIRECTORY_NAME to templateStoreDirectoryName,
                ),
            )
            .addTag(attemptTag(pointer.attemptId))
            .build()
        workManager.enqueueUniqueWork(uniqueWorkName(pointer.reportId), policy, request).result.get()
    }

    companion object {
        fun uniqueWorkName(reportId: String) = "product-pdf-report-$reportId"
        fun attemptTag(attemptId: String) = "product-pdf-attempt-$attemptId"
    }
}

internal class ProductPdfExportWorker(
    appContext: Context,
    parameters: androidx.work.WorkerParameters,
) : CoroutineWorker(appContext, parameters) {
    private var lastForegroundUpdateElapsedMs = Long.MIN_VALUE

    override suspend fun doWork(): Result {
        val reportId = inputData.getString(KEY_REPORT_ID) ?: return failed(ERROR_INVALID_JOB)
        val jobId = inputData.getString(KEY_JOB_ID) ?: return failed(ERROR_INVALID_JOB)
        val snapshotSha = inputData.getString(KEY_SNAPSHOT_SHA256) ?: return failed(ERROR_INVALID_JOB)
        val attemptId = inputData.getString(KEY_ATTEMPT_ID) ?: return failed(ERROR_INVALID_JOB)
        val templateStoreDirectoryName =
            inputData.getString(KEY_TEMPLATE_STORE_DIRECTORY_NAME) ?: "templates"
        if (!SAFE_TEMPLATE_STORE_DIRECTORY_NAME.matches(templateStoreDirectoryName) ||
            templateStoreDirectoryName == "." || templateStoreDirectoryName == ".."
        ) {
            return failed(ERROR_INVALID_JOB)
        }
        val databaseName = inputData.getString(KEY_DATABASE_NAME) ?: return failed(ERROR_INVALID_JOB)
        val store = ProductPdfExportJobStore(File(applicationContext.filesDir, "product-pdf-jobs"))
        val pointer = try {
            store.loadPointer(reportId)
        } catch (_: Exception) {
            null
        } ?: return failed(ERROR_INVALID_JOB)
        if (pointer.jobId != jobId || pointer.snapshotSha256 != snapshotSha ||
            pointer.attemptId != attemptId || pointer.databaseName != databaseName
        ) {
            return failed(ERROR_INVALID_JOB)
        }
        if (runAttemptCount > 0) return failed(ERROR_INTERRUPTED)

        return try {
            publishProgress(0, 0)
            val snapshot = store.loadSnapshot(jobId, snapshotSha)
            require(snapshot.report.id == reportId) { "Export report ID does not match its snapshot." }
            val customTemplate = if (snapshot.report.templateId.startsWith("builtin.")) {
                null
            } else {
                TemplateDocumentStore(
                    File(applicationContext.filesDir, templateStoreDirectoryName),
                ).loadPinnedRevision(
                    snapshot.report.templateId,
                    snapshot.report.templateContentRevision,
                    snapshot.report.templateSchemaVersion,
                    snapshot.report.templateDefinitionSha256,
                )
            }
            val database = ReportDatabase.open(applicationContext, databaseName)
            try {
                val photoRepository = PhotoRepository(database, applicationContext.filesDir)
                suspend fun evidenceDigest(): String {
                    val rows = database.photoDao().evidenceForReport(reportId).associateBy { it.photoId }
                    return PdfEvidenceRows.digest(PdfEvidenceRows.build(snapshot.orderedPhotoSources, rows), snapshotSha)
                }
                val proofHash = evidenceDigest()
                val visibleStates = photoRepository.evidenceStatesForReport(reportId)
                val compilation = snapshot.compile(
                    customTemplate,
                    visibleStates,
                    photoRepository.frozenWatermarkLinesForReport(reportId),
                    photoRepository.preStampedPhotoIdsForReport(reportId),
                )
                val currentReport = database.reportDao().byId(reportId)
                check(currentReport?.deleteState == "ACTIVE") {
                    "Report is pending deletion; the export was cancelled."
                }
                if (currentReport.revision != snapshot.report.revision ||
                    currentReport.autoLaporJson != snapshot.report.autoLaporJson
                ) return failed(ERROR_INVALID_JOB)
                check(database.photoDao().photosPendingDeletion(reportId).isEmpty()) {
                    "A photo is pending deletion; the export cannot use a stale snapshot."
                }
                val reportRepository = ReportRepository(
                    database.reportDao(),
                    PreferenceActiveReportStore(applicationContext),
                )
                val workerContext = currentCoroutineContext()
                val result = ProductPdfExporter(
                    applicationContext,
                    reportRepository,
                    photoRepository,
                ).exportFrozen(
                    compilation,
                    snapshot.orderedPhotoSources,
                    onPageProgress = { completedPages, totalPages ->
                        workerContext.ensureActive()
                        runBlocking {
                            publishProgress(completedPages, totalPages)
                        }
                    },
                    maxImageEdgePixels = snapshot.maxImageEdgePixels,
                )
                // Seal the generated bytes at completion. A cache path and file
                // size alone cannot distinguish two different, equal-size PDFs.
                val pdfHash = result.file.productPdfSha256()
                workerContext.ensureActive()
                if (store.loadPointer(reportId) != pointer || evidenceDigest() != proofHash ||
                    photoRepository.evidenceStatesForReport(reportId) != visibleStates ||
                    database.reportDao().byId(reportId) != currentReport ||
                    database.photoDao().photosPendingDeletion(reportId).isNotEmpty()
                ) {
                    result.file.delete()
                    return failed(ERROR_INVALID_JOB)
                }
                publishProgress(result.pageCount, result.pageCount)
                Result.success(
                    Data.Builder()
                        .putString(KEY_REPORT_ID, reportId)
                        .putString(KEY_JOB_ID, jobId)
                        .putString(KEY_OUTPUT_SHA256, pdfHash)
                        .putString(KEY_EVIDENCE_SHA256, proofHash)
                        .putString(KEY_VISIBLE_STATES_SHA256, PdfEvidenceRows.visibleDigest(visibleStates))
                        .putString(KEY_OUTPUT_PATH, result.file.absolutePath)
                        .putInt(KEY_PAGE_COUNT, result.pageCount)
                        .putLong(KEY_BYTE_COUNT, result.byteCount)
                        .putString(KEY_SNAPSHOT_SHA256, snapshotSha)
                        .build(),
                )
            } finally {
                database.close()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            failed(
                when (failure) {
                    is IOException -> ERROR_IO
                    else -> ERROR_EXPORT
                },
            )
        }
    }

    private fun failed(errorCode: String): Result = Result.failure(
        Data.Builder().putString(KEY_ERROR_CODE, errorCode).build(),
    )

    private suspend fun publishProgress(completedPages: Int, totalPages: Int) {
        val completed = completedPages.coerceAtLeast(0)
        val total = totalPages.coerceAtLeast(0)
        setProgress(
            Data.Builder()
                .putString(KEY_PROGRESS_STAGE, if (total == 0) "PREPARING" else "RENDERING")
                .putInt(KEY_COMPLETED_PAGES, completed)
                .putInt(KEY_TOTAL_PAGES, total)
                .build(),
        )

        val now = SystemClock.elapsedRealtime()
        val isTerminal = total > 0 && completed >= total
        if (lastForegroundUpdateElapsedMs == Long.MIN_VALUE ||
            now - lastForegroundUpdateElapsedMs >= FOREGROUND_NOTIFICATION_UPDATE_INTERVAL_MS ||
            isTerminal
        ) {
            setForeground(foregroundInfo(completed, total))
            lastForegroundUpdateElapsedMs = now
        }
    }


    private fun foregroundInfo(completedPages: Int, totalPages: Int): ForegroundInfo {
        val manager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(NOTIFICATION_CHANNEL, "Ekspor PDF", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Status ekspor laporan FotoLapor"
                },
            )
        }
        val cancelIntent = WorkManager.getInstance(applicationContext).createCancelPendingIntent(id)
        val progress = if (totalPages > 0) {
            "Halaman ${completedPages.coerceAtMost(totalPages)} dari $totalPages"
        } else {
            "Menyiapkan ekspor offline"
        }
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(applicationContext, NOTIFICATION_CHANNEL)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(applicationContext)
        }
        val notification = builder
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Membuat PDF FotoLapor")
            .setContentText(progress)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setShowWhen(false)
            .setProgress(totalPages.coerceAtLeast(0), completedPages.coerceAtLeast(0), totalPages <= 0)
            .addAction(
                Notification.Action.Builder(
                    android.R.drawable.ic_menu_close_clear_cancel,
                    "Batalkan",
                    cancelIntent,
                ).build(),
            )
            .build()
        return ForegroundInfo(
            id.hashCode() and Int.MAX_VALUE,
            notification,
            productPdfForegroundServiceType(Build.VERSION.SDK_INT),
        )
    }

    internal companion object {
        const val KEY_REPORT_ID = "report_id"
        const val KEY_JOB_ID = "job_id"
        const val KEY_SNAPSHOT_SHA256 = "snapshot_sha256"
        const val KEY_ATTEMPT_ID = "attempt_id"
        const val KEY_DATABASE_NAME = "database_name"
        const val KEY_TEMPLATE_STORE_DIRECTORY_NAME = "template_store_directory_name"
        const val KEY_OUTPUT_PATH = "output_path"
        const val KEY_OUTPUT_SHA256 = "output_sha256"
        const val KEY_EVIDENCE_SHA256 = "evidence_sha256"
        const val KEY_VISIBLE_STATES_SHA256 = "visible_states_sha256"
        const val KEY_PAGE_COUNT = "page_count"
        const val KEY_BYTE_COUNT = "byte_count"
        const val KEY_ERROR_CODE = "error_code"
        const val KEY_PROGRESS_STAGE = "progress_stage"
        const val KEY_COMPLETED_PAGES = "completed_pages"
        const val KEY_TOTAL_PAGES = "total_pages"
        const val NOTIFICATION_CHANNEL = "fotolapor-pdf-export"
        const val FOREGROUND_NOTIFICATION_UPDATE_INTERVAL_MS = 750L
        const val ERROR_INVALID_JOB = "INVALID_JOB"
        const val ERROR_INTERRUPTED = "INTERRUPTED_EXPLICIT_RETRY_REQUIRED"
        const val ERROR_IO = "IO_OR_SOURCE_FAILURE"
        const val ERROR_EXPORT = "EXPORT_FAILURE"
    }
}

private object ProductPdfExportRequestSnapshotCodec {
    fun encode(snapshot: ProductPdfExportRequestSnapshot): String {
        require(snapshot.schemaVersion == ProductPdfExportRequestSnapshot.CURRENT_SCHEMA_VERSION) {
            "Only the current export snapshot schema can be written."
        }
        return JSONObject()
            .put("schemaVersion", snapshot.schemaVersion)
            .put("report", snapshot.report.toJson())
            .put("orderedPhotoSources", JSONArray().apply {
                snapshot.orderedPhotoSources.forEach { put(it.toJson()) }
            })
            .put("acceptedWarningIds", JSONArray().apply { snapshot.acceptedWarningIds.forEach(::put) })
            .put("canonicalDefinition", snapshot.canonicalDefinition)
            .put("maxImageEdgePixels", snapshot.maxImageEdgePixels)
            .put("reportFieldValues", JSONObject().apply {
                snapshot.reportFieldValues.toSortedMap().forEach { (fieldId, value) -> put(fieldId, value) }
            })
            .toString()
    }

    fun decode(encoded: String): ProductPdfExportRequestSnapshot {
        try {
            val root = JSONObject(encoded)
            val schemaVersion = root.optInt("schemaVersion", -1)
            require(
                (if (schemaVersion >= 5) root.length() == 7 else if (schemaVersion >= 3) root.length() == 6 else root.length() == 5) &&
                    ProductPdfExportRequestSnapshot.supportsSchemaVersion(schemaVersion),
            ) {
                "Export snapshot shape or schema is invalid."
            }
            val report = reportFromJson(root.getJSONObject("report"), schemaVersion)
            val photosJson = root.getJSONArray("orderedPhotoSources")
            val photos = ArrayList<PhotoEntity>(photosJson.length())
            repeat(photosJson.length()) { photos += photoFromJson(photosJson.getJSONObject(it), schemaVersion) }
            val warningJson = root.getJSONArray("acceptedWarningIds")
            val warnings = ArrayList<String>(warningJson.length())
            repeat(warningJson.length()) { warnings += warningJson.getString(it) }
            return ProductPdfExportRequestSnapshot(
                report = report,
                orderedPhotoSources = Collections.unmodifiableList(photos),
                acceptedWarningIds = Collections.unmodifiableList(warnings),
                canonicalDefinition = root.getString("canonicalDefinition"),
                reportFieldValues = if (schemaVersion >= 5) {
                    val values = root.getJSONObject("reportFieldValues")
                    val decoded = linkedMapOf<String, String>()
                    val keys = values.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        decoded[key] = values.getString(key)
                    }
                    Collections.unmodifiableMap(decoded)
                } else {
                    emptyMap()
                },
                maxImageEdgePixels = if (schemaVersion >= 3) {
                    root.getInt("maxImageEdgePixels")
                } else {
                    PdfImageQuality.STANDARD.maxImageEdgePixels
                },
                schemaVersion = schemaVersion,
            )
        } catch (failure: JSONException) {
            throw IllegalStateException("Export snapshot JSON is invalid.", failure)
        }
    }
}

private fun ReportDraft.toJson() = JSONObject()
    .put("id", id)
    .put("templateId", templateId)
    .put("templateSchemaVersion", templateSchemaVersion)
    .put("templateContentRevision", templateContentRevision)
    .put("templateDefinitionSha256", templateDefinitionSha256)
    .put("templateName", templateName)
    .put("title", title)
    .put("jobDate", jobDate)
    .put("staffName", staffName)
    .putNullable("locationText", locationText)
    .put("status", status)
    .put("createdAtEpochMs", createdAtEpochMs)
    .put("updatedAtEpochMs", updatedAtEpochMs)
    .put("revision", revision)
    .put("deleteState", deleteState)
    .put("photoOrderMode", photoOrderMode)
    .put("photoWatermarkConfigVersion", photoWatermarkConfigVersion)
    .put("photoWatermarkConfigJson", photoWatermarkConfigJson)
    .put("allowDeviceGps", allowDeviceGps)
    .put("readExifGps", readExifGps)
    .put("watermarkGps", watermarkGps)
    .put("locationPolicyVersion", locationPolicyVersion)
    .put("notes", notes)
    .putNullable("projectId", projectId)
    .put("autoLaporJson", autoLaporJson)

private fun reportFromJson(json: JSONObject, schemaVersion: Int): ReportDraft {
    val includesNotes = schemaVersion >= 2
    require(json.length() == when {
        schemaVersion >= 7 -> 25
        schemaVersion >= 4 -> 24
        includesNotes -> 23
        else -> 22
    }) {
        "Saved report snapshot has an unsupported shape."
    }
    return ReportDraft(
        id = json.getString("id"),
        templateId = json.getString("templateId"),
        templateSchemaVersion = json.getInt("templateSchemaVersion"),
        templateContentRevision = json.getInt("templateContentRevision"),
        templateDefinitionSha256 = json.getString("templateDefinitionSha256"),
        templateName = json.getString("templateName"),
        title = json.getString("title"),
        jobDate = json.getString("jobDate"),
        staffName = json.getString("staffName"),
        locationText = json.nullableString("locationText"),
        status = json.getString("status"),
        createdAtEpochMs = json.getLong("createdAtEpochMs"),
        updatedAtEpochMs = json.getLong("updatedAtEpochMs"),
        revision = json.getInt("revision"),
        deleteState = json.getString("deleteState"),
        photoOrderMode = json.getString("photoOrderMode"),
        photoWatermarkConfigVersion = json.getInt("photoWatermarkConfigVersion"),
        photoWatermarkConfigJson = json.getString("photoWatermarkConfigJson"),
        allowDeviceGps = json.getBoolean("allowDeviceGps"),
        readExifGps = json.getBoolean("readExifGps"),
        watermarkGps = json.getBoolean("watermarkGps"),
        locationPolicyVersion = json.getInt("locationPolicyVersion"),
        notes = if (includesNotes) json.getString("notes") else "",
        projectId = if (schemaVersion >= 4) json.nullableString("projectId") else null,
        autoLaporJson = if (schemaVersion >= 7) json.getString("autoLaporJson") else "",
    )
}

private fun PhotoEntity.toJson() = JSONObject()
    .put("id", id)
    .put("reportId", reportId)
    .put("sourceRelativePath", sourceRelativePath)
    .put("sourceKind", sourceKind)
    .put("sourceSha256", sourceSha256)
    .put("mimeType", mimeType)
    .put("byteSize", byteSize)
    .put("pixelWidth", pixelWidth)
    .put("pixelHeight", pixelHeight)
    .putNullable("captureTimeUtcEpochMs", captureTimeUtcEpochMs)
    .put("importedAtEpochMs", importedAtEpochMs)
    .put("orientationDegrees", orientationDegrees)
    .put("sortOrder", sortOrder)
    .put("processingStatus", processingStatus)
    .putNullable("categoryId", categoryId)
    .putNullable("caption", caption)
    .apply { pairId?.let { put("pairId", it) } }
    .put("layoutPlacementJson", layoutPlacementJson)
    .putNullable("latitude", latitude)
    .putNullable("longitude", longitude)
    .putNullable("locationAccuracyMeters", locationAccuracyMeters)
    .putNullable("locationCapturedAtEpochMs", locationCapturedAtEpochMs)
    .putNullable("locationSource", locationSource)
    .putNullable("derivativeRelativePath", derivativeRelativePath)

private fun photoFromJson(json: JSONObject, schemaVersion: Int): PhotoEntity {
    // Versions 1..5 have no pair key; never infer an old pair by position.
    val hasPair = schemaVersion >= 6 && json.has("pairId")
    require(json.length() == (if (hasPair) 24 else 23)) { "Saved photo snapshot has an unsupported shape." }
    return PhotoEntity(
        id = json.getString("id"),
        reportId = json.getString("reportId"),
        sourceRelativePath = json.getString("sourceRelativePath"),
        sourceKind = json.getString("sourceKind"),
        sourceSha256 = json.getString("sourceSha256"),
        mimeType = json.getString("mimeType"),
        byteSize = json.getLong("byteSize"),
        pixelWidth = json.getInt("pixelWidth"),
        pixelHeight = json.getInt("pixelHeight"),
        captureTimeUtcEpochMs = json.nullableLong("captureTimeUtcEpochMs"),
        importedAtEpochMs = json.getLong("importedAtEpochMs"),
        orientationDegrees = json.getInt("orientationDegrees"),
        sortOrder = json.getInt("sortOrder"),
        processingStatus = json.getString("processingStatus"),
        categoryId = json.nullableString("categoryId"),
        caption = json.nullableString("caption"),
        pairId = if (hasPair) json.getString("pairId") else null,
        layoutPlacementJson = json.getString("layoutPlacementJson"),
        latitude = json.nullableDouble("latitude"),
        longitude = json.nullableDouble("longitude"),
        locationAccuracyMeters = json.nullableDouble("locationAccuracyMeters"),
        locationCapturedAtEpochMs = json.nullableLong("locationCapturedAtEpochMs"),
        locationSource = json.nullableString("locationSource"),
        derivativeRelativePath = json.nullableString("derivativeRelativePath"),
    )
}

private fun ProductPdfExportJobPointer.toJson() = JSONObject()
    .put("reportId", reportId)
    .put("jobId", jobId)
    .put("snapshotSha256", snapshotSha256)
    .put("attemptId", attemptId)
    .put("databaseName", databaseName)

private fun pointerFromJson(json: JSONObject) = ProductPdfExportJobPointer(
    reportId = json.getString("reportId"),
    jobId = json.getString("jobId"),
    snapshotSha256 = json.getString("snapshotSha256"),
    attemptId = json.getString("attemptId"),
    databaseName = json.getString("databaseName"),
).also { require(json.length() == 5) { "Saved export job pointer has an unsupported shape." } }

private fun JSONObject.putNullable(key: String, value: Any?): JSONObject = put(key, value ?: JSONObject.NULL)
private fun JSONObject.nullableString(key: String): String? = if (isNull(key)) null else getString(key)
private fun JSONObject.nullableLong(key: String): Long? = if (isNull(key)) null else getLong(key)
private fun JSONObject.nullableDouble(key: String): Double? = if (isNull(key)) null else getDouble(key)

private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
    .digest(value.toByteArray(Charsets.UTF_8))
    .joinToString("") { "%02x".format(it) }
