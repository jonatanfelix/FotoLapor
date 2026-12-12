package com.fotolapor.poc.report

import com.fotolapor.poc.report.data.ReportDatabase
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.system.ErrnoException
import android.system.Os
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.security.MessageDigest
import java.util.UUID

internal enum class ProductPdfDestinationStatus {
    AWAITING_DESTINATION,
    COPYING,
    DESTINATION_PERMISSION_REQUIRED,
    SUCCEEDED,
}

internal enum class ProductPdfDestinationCopyMode {
    NONE,
    IMMEDIATE,
    DEFERRED,
}

internal data class ProductPdfDestinationRecord(
    val reportId: String,
    val jobId: String,
    val pdfSha256: String,
    val pdfByteCount: Long,
    val pageCount: Int,
    val status: ProductPdfDestinationStatus,
    val copyMode: ProductPdfDestinationCopyMode = ProductPdfDestinationCopyMode.NONE,
    val destinationUri: String? = null,
    val returnedGrantFlags: Int = 0,
    val persistedModeFlags: Int = 0,
    val persistedGrantReleased: Boolean = true,
    val errorCode: String? = null,
)

/** App-private, durable verified PDF plus atomic per-job destination state. */
internal class ProductPdfDestinationStore(private val rootDirectory: File) {
    fun stageVerifiedPdf(
        reportId: String,
        jobId: String,
        source: File,
        pageCount: Int,
        expectedByteCount: Long,
    ): ProductPdfDestinationRecord {
        validateIds(reportId, jobId)
        require(pageCount > 0 && expectedByteCount > 0L) { "Verified PDF metadata is invalid." }
        val existing = load(reportId, jobId)
        if (existing != null) {
            verifyPrivatePdf(existing)
            require(existing.pdfByteCount == expectedByteCount && existing.pageCount == pageCount) {
                "The retained PDF does not match this completed export."
            }
            return existing
        }
        if (!source.isFile || source.length() != expectedByteCount) {
            throw IOException("The completed private PDF is unavailable or has changed.")
        }

        val destination = privatePdfFile(reportId, jobId)
        val parent = destination.parentFile ?: throw IOException("Private PDF path has no parent directory.")
        if (!parent.isDirectory && !parent.mkdirs()) throw IOException("Private PDF storage is unavailable.")
        val temporary = File.createTempFile("pdf-", ".tmp", parent)
        val digest = MessageDigest.getInstance("SHA-256")
        var copied = 0L
        try {
            FileInputStream(source).use { input ->
                FileOutputStream(temporary).use { output ->
                    val header = ByteArray(PDF_HEADER.size)
                    var headerCount = 0
                    while (headerCount < header.size) {
                        val count = input.read(header, headerCount, header.size - headerCount)
                        if (count < 0) break
                        headerCount += count
                    }
                    if (headerCount != header.size || !header.contentEquals(PDF_HEADER)) {
                        throw IOException("The completed export is not a PDF.")
                    }
                    digest.update(header)
                    output.write(header)
                    copied += header.size
                    val buffer = ByteArray(COPY_BUFFER_BYTES)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        digest.update(buffer, 0, count)
                        copied += count
                    }
                    output.fd.sync()
                }
            }
            val hash = digest.digest().toHex()
            if (copied != expectedByteCount || source.length() != expectedByteCount) {
                throw IOException("The completed PDF size changed while it was being retained.")
            }
            try {
                Os.rename(temporary.absolutePath, destination.absolutePath)
            } catch (failure: ErrnoException) {
                throw IOException("The private PDF could not be committed atomically.", failure)
            }
            val record = ProductPdfDestinationRecord(
                reportId = reportId,
                jobId = jobId,
                pdfSha256 = hash,
                pdfByteCount = copied,
                pageCount = pageCount,
                status = ProductPdfDestinationStatus.AWAITING_DESTINATION,
            )
            save(record)
            verifyPrivatePdf(record)
            return record
        } finally {
            temporary.delete()
        }
    }

    fun load(reportId: String, jobId: String): ProductPdfDestinationRecord? {
        validateIds(reportId, jobId)
        val file = recordFile(reportId, jobId)
        if (!file.isFile) return null
        val envelope = try {
            JSONObject(file.readText(Charsets.UTF_8))
        } catch (failure: Exception) {
            throw IOException("Saved PDF destination state is corrupt.", failure)
        }
        val payload = envelope.optString("payload", "")
        if (envelope.optInt("schema", -1) != SCHEMA_VERSION ||
            envelope.optString("sha256") != sha256(payload.toByteArray(Charsets.UTF_8))
        ) {
            throw IOException("Saved PDF destination state checksum or schema is invalid.")
        }
        val json = try {
            JSONObject(payload)
        } catch (failure: Exception) {
            throw IOException("Saved PDF destination state cannot be read.", failure)
        }
        val record = try {
            ProductPdfDestinationRecord(
                reportId = json.getString("reportId"),
                jobId = json.getString("jobId"),
                pdfSha256 = json.getString("pdfSha256"),
                pdfByteCount = json.getLong("pdfByteCount"),
                pageCount = json.getInt("pageCount"),
                status = ProductPdfDestinationStatus.valueOf(json.getString("status")),
                copyMode = ProductPdfDestinationCopyMode.valueOf(json.getString("copyMode")),
                destinationUri = json.optString("destinationUri").takeIf { it.isNotBlank() },
                returnedGrantFlags = json.optInt("returnedGrantFlags", 0),
                persistedModeFlags = json.optInt("persistedModeFlags", 0),
                persistedGrantReleased = json.optBoolean("persistedGrantReleased", true),
                errorCode = json.optString("errorCode").takeIf { it.isNotBlank() },
            )
        } catch (failure: Exception) {
            throw IOException("Saved PDF destination state has invalid fields.", failure)
        }
        validateRecord(record)
        if (record.reportId != reportId || record.jobId != jobId) {
            throw IOException("Saved PDF destination state belongs to a different export.")
        }
        return record
    }
    fun jobIdsForReport(reportId: String): List<String> {
        require(reportId.matches(SAFE_REPORT_ID)) { "Report ID is invalid for private PDF storage." }
        val directory = File(rootDirectory, "records")
        if (!directory.exists()) return emptyList()
        if (!directory.isDirectory) throw IOException("PDF destination records are not a directory.")
        val files = directory.listFiles() ?: throw IOException("PDF destination records cannot be enumerated.")
        val prefix = "$reportId-"
        val tempPrefix = "${reportId.take(24)}-"
        if (files.any { it.name.startsWith(tempPrefix) && it.extension == "tmp" }) {
            throw IOException("An incomplete PDF destination record cannot be assigned safely.")
        }
        return files.mapNotNull { file ->
            if (!file.name.startsWith(prefix) || !file.name.endsWith(".json")) return@mapNotNull null
            if (!file.isFile) throw IOException("PDF destination record is not a regular file.")
            val jobId = file.name.removePrefix(prefix).removeSuffix(".json")
            val uuid = runCatching { UUID.fromString(jobId) }.getOrNull()
            if (uuid?.toString() != jobId) {
                throw IOException("PDF destination record ownership cannot be verified.")
            }
            jobId
        }
    }

    fun deleteArtifactsForReport(reportId: String) {
        jobIdsForReport(reportId).forEach { jobId ->
            val file = recordFile(reportId, jobId)
            val root = rootDirectory.canonicalFile
            val parent = file.parentFile?.canonicalFile
                ?: throw IOException("PDF destination record has no parent.")
            val canonical = file.canonicalFile
            if (canonical.parentFile != parent || !canonical.path.startsWith(root.path + File.separator)) {
                throw IOException("PDF destination record points outside app-private storage.")
            }
            if (file.exists() && !file.isFile) throw IOException("PDF destination record is not a regular file.")
            if (file.exists() && !file.delete() && file.exists()) {
                throw IOException("PDF destination record could not be deleted.")
            }
        }
        check(jobIdsForReport(reportId).isEmpty()) { "PDF destination records remain after cleanup." }
    }


    fun verifyPrivatePdf(record: ProductPdfDestinationRecord): File {
        validateRecord(record)
        val file = privatePdfFile(record.reportId, record.jobId).canonicalFile
        val root = rootDirectory.canonicalFile
        if (!file.path.startsWith(root.path + File.separator) || !file.isFile ||
            file.length() != record.pdfByteCount || sha256(file) != record.pdfSha256
        ) {
            throw IOException("The verified private PDF is missing or no longer matches its saved digest.")
        }
        return file
    }

    fun beginDestinationSelection(record: ProductPdfDestinationRecord): ProductPdfDestinationRecord {
        validateRecord(record)
        require(record.status != ProductPdfDestinationStatus.COPYING) { "A destination copy is already running." }
        require(record.persistedGrantReleased) { "A previous SAF grant is still awaiting release." }
        val next = record.copy(
            status = ProductPdfDestinationStatus.AWAITING_DESTINATION,
            copyMode = ProductPdfDestinationCopyMode.NONE,
            destinationUri = null,
            returnedGrantFlags = 0,
            persistedModeFlags = 0,
            persistedGrantReleased = true,
            errorCode = null,
        )
        save(next)
        verifyPrivatePdf(next)
        return next
    }

    fun markCopying(
        record: ProductPdfDestinationRecord,
        uri: Uri,
        returnedGrantFlags: Int,
        persistedModeFlags: Int,
        mode: ProductPdfDestinationCopyMode,
    ): ProductPdfDestinationRecord {
        validateRecord(record)
        require(record.status == ProductPdfDestinationStatus.AWAITING_DESTINATION) {
            "A PDF destination was not awaiting selection."
        }
        require(uri.scheme == ContentResolver.SCHEME_CONTENT) { "PDF destinations must use a content URI." }
        require(persistedModeFlags and (returnedGrantFlags and URI_MODE_FLAGS) == persistedModeFlags) {
            "Persisted URI modes were not returned by the provider."
        }
        require(persistedModeFlags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION == persistedModeFlags) {
            "Only a returned write grant can be persisted for PDF output."
        }
        require(mode != ProductPdfDestinationCopyMode.NONE)
        val next = record.copy(
            status = ProductPdfDestinationStatus.COPYING,
            copyMode = mode,
            destinationUri = uri.toString(),
            returnedGrantFlags = returnedGrantFlags and URI_GRANT_FLAGS,
            persistedModeFlags = persistedModeFlags,
            persistedGrantReleased = persistedModeFlags == 0,
            errorCode = null,
        )
        save(next)
        verifyPrivatePdf(next)
        return next
    }

    fun markSucceeded(record: ProductPdfDestinationRecord): ProductPdfDestinationRecord =
        markTerminal(record, ProductPdfDestinationStatus.SUCCEEDED, null)

    fun markPermissionRequiredFromAwaiting(
        record: ProductPdfDestinationRecord,
        errorCode: String,
    ): ProductPdfDestinationRecord {
        validateRecord(record)
        require(record.status == ProductPdfDestinationStatus.AWAITING_DESTINATION)
        val next = record.copy(
            status = ProductPdfDestinationStatus.DESTINATION_PERMISSION_REQUIRED,
            errorCode = errorCode,
        )
        save(next)
        verifyPrivatePdf(next)
        return next
    }

    fun markPermissionRequired(
        record: ProductPdfDestinationRecord,
        errorCode: String,
    ): ProductPdfDestinationRecord = markTerminal(
        record,
        ProductPdfDestinationStatus.DESTINATION_PERMISSION_REQUIRED,
        errorCode,
    )

    fun markGrantReleased(record: ProductPdfDestinationRecord): ProductPdfDestinationRecord {
        validateRecord(record)
        val next = record.copy(destinationUri = null, persistedGrantReleased = true)
        save(next)
        return next
    }

    private fun markTerminal(
        record: ProductPdfDestinationRecord,
        status: ProductPdfDestinationStatus,
        errorCode: String?,
    ): ProductPdfDestinationRecord {
        validateRecord(record)
        require(record.status == ProductPdfDestinationStatus.COPYING) { "No destination copy is active." }
        val keepUriForGrantRelease = record.persistedModeFlags != 0 && !record.persistedGrantReleased
        val next = record.copy(
            status = status,
            destinationUri = if (keepUriForGrantRelease) record.destinationUri else null,
            persistedGrantReleased = !keepUriForGrantRelease,
            errorCode = errorCode,
        )
        save(next)
        return next
    }

    private fun save(record: ProductPdfDestinationRecord) {
        validateRecord(record)
        val payload = JSONObject()
            .put("reportId", record.reportId)
            .put("jobId", record.jobId)
            .put("pdfSha256", record.pdfSha256)
            .put("pdfByteCount", record.pdfByteCount)
            .put("pageCount", record.pageCount)
            .put("status", record.status.name)
            .put("copyMode", record.copyMode.name)
            .put("destinationUri", record.destinationUri)
            .put("returnedGrantFlags", record.returnedGrantFlags)
            .put("persistedModeFlags", record.persistedModeFlags)
            .put("persistedGrantReleased", record.persistedGrantReleased)
            .put("errorCode", record.errorCode)
            .toString()
        val envelope = JSONObject()
            .put("schema", SCHEMA_VERSION)
            .put("sha256", sha256(payload.toByteArray(Charsets.UTF_8)))
            .put("payload", payload)
            .toString()
        atomicWrite(recordFile(record.reportId, record.jobId), envelope)
    }

    private fun validateRecord(record: ProductPdfDestinationRecord) {
        validateIds(record.reportId, record.jobId)
        require(record.pdfSha256.matches(SHA256_HEX)) { "Private PDF digest is invalid." }
        require(record.pdfByteCount > 0L && record.pageCount > 0) { "Private PDF metadata is invalid." }
        val modeMask = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        require(record.returnedGrantFlags and URI_GRANT_FLAGS == record.returnedGrantFlags) {
            "Returned SAF grant flags contain unsupported bits."
        }
        require(record.persistedModeFlags and modeMask == record.persistedModeFlags) {
            "Persisted SAF modes contain unsupported flags."
        }
        require(record.persistedModeFlags and (record.returnedGrantFlags and modeMask) == record.persistedModeFlags) {
            "Persisted SAF modes exceed provider-returned modes."
        }
        require(record.persistedModeFlags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION == record.persistedModeFlags) {
            "Only write permission may be retained for PDF output."
        }
        if (record.status == ProductPdfDestinationStatus.COPYING) {
            require(record.destinationUri != null && record.copyMode != ProductPdfDestinationCopyMode.NONE)
        }
        if (record.persistedModeFlags != 0 && !record.persistedGrantReleased) {
            require(record.destinationUri != null) { "A retained URI grant needs its URI until release." }
        }
        if (record.destinationUri != null) {
            require(Uri.parse(record.destinationUri).scheme == ContentResolver.SCHEME_CONTENT) {
                "Saved destination is not a content URI."
            }
        }
    }

    private fun privatePdfFile(reportId: String, jobId: String): File =
        File(File(rootDirectory, "pdfs/$reportId"), "$jobId.pdf")

    private fun recordFile(reportId: String, jobId: String): File =
        File(File(rootDirectory, "records"), "$reportId-$jobId.json")

    private fun atomicWrite(destination: File, text: String) {
        val parent = destination.parentFile ?: throw IOException("Destination state has no parent directory.")
        if (!parent.isDirectory && !parent.mkdirs()) throw IOException("Destination state storage is unavailable.")
        val temporary = File.createTempFile("${destination.name.take(24)}-", ".tmp", parent)
        try {
            FileOutputStream(temporary).use { output ->
                output.write(text.toByteArray(Charsets.UTF_8))
                output.fd.sync()
            }
            try {
                Os.rename(temporary.absolutePath, destination.absolutePath)
            } catch (failure: ErrnoException) {
                throw IOException("PDF destination state could not be committed atomically.", failure)
            }
        } finally {
            temporary.delete()
        }
    }

    private fun validateIds(reportId: String, jobId: String) {
        require(reportId.matches(SAFE_REPORT_ID)) { "Report ID is invalid for private PDF storage." }
        require(runCatching { UUID.fromString(jobId) }.isSuccess) { "Export job ID is invalid." }
    }

    private fun sha256(file: File): String = FileInputStream(file).use { input ->
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(COPY_BUFFER_BYTES)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            digest.update(buffer, 0, count)
        }
        digest.digest().toHex()
    }

    companion object {
        private const val SCHEMA_VERSION = 1
        private const val COPY_BUFFER_BYTES = 64 * 1024
        private val PDF_HEADER = "%PDF-".toByteArray(Charsets.US_ASCII)
        private val SAFE_REPORT_ID = Regex("[A-Za-z0-9_-]{1,80}")
        private val SHA256_HEX = Regex("[0-9a-f]{64}")
    }
}

/** Streams a retained PDF to a provider; success is returned only after flush and close both succeed. */
internal object ProductPdfDestinationCopier {
    fun copy(
        source: File,
        expectedByteCount: Long,
        expectedSha256: String,
        openOutput: () -> OutputStream?,
        checkActive: () -> Unit = {},
    ): Long {
        if (!source.isFile || source.length() != expectedByteCount || expectedByteCount <= 0L) {
            throw IOException("Verified private PDF is unavailable or has changed.")
        }
        val digest = MessageDigest.getInstance("SHA-256")
        var copied = 0L
        source.inputStream().buffered().use { input ->
            val output = openOutput() ?: throw IOException("The selected provider did not open a writable PDF.")
            output.use { destination ->
                val buffer = ByteArray(COPY_BUFFER_BYTES)
                while (true) {
                    checkActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    destination.write(buffer, 0, count)
                    digest.update(buffer, 0, count)
                    copied += count
                }
                destination.flush()
            }
        }
        checkActive()
        if (copied != expectedByteCount || digest.digest().toHex() != expectedSha256) {
            throw IOException("Copied PDF did not match the verified private output.")
        }
        return copied
    }

    private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

}

/**
 * A persisted URI can outlive the report revision that authorized it. Check
 * after verifying the retained file, before opening the provider and between
 * writes (including after a slow provider open). A GPS withdrawal increments
 * the report revision. No Room transaction spans provider IO.
 */
internal fun copyPinnedProductPdf(
    context: Context,
    record: ProductPdfDestinationRecord,
    source: File,
    databaseName: String?,
    approvedAttemptId: String?,
    openOutput: () -> OutputStream?,
    checkActive: () -> Unit = {},
) {
    if (databaseName == null && approvedAttemptId == null) {
        // Standalone provider fixtures have no report or export job.
        ProductPdfDestinationCopier.copy(source, record.pdfByteCount, record.pdfSha256, openOutput, checkActive)
        return
    }
    val jobs = ProductPdfExportJobStore(File(context.filesDir, "product-pdf-jobs"))
    val pointer = jobs.loadPointer(record.reportId)
    if (pointer == null || pointer.reportId != record.reportId || pointer.jobId != record.jobId ||
        pointer.databaseName != databaseName || pointer.attemptId != approvedAttemptId
    ) throw StalePdfCopy()
    val report = jobs.loadSnapshot(pointer.jobId, pointer.snapshotSha256).report
    if (report.id != record.reportId || report.deleteState != "ACTIVE") throw StalePdfCopy()
    val database = ReportDatabase.open(context, pointer.databaseName)
    try {
        val reports = database.reportDao()
        fun ensureCurrent() {
            checkActive()
            if (!reports.canCopyPdfRevision(report.id, report.revision)) throw StalePdfCopy()
        }
        ensureCurrent()
        ProductPdfDestinationCopier.copy(
            source, record.pdfByteCount, record.pdfSha256,
            openOutput = {
                if (jobs.loadPointer(report.id) != pointer) throw StalePdfCopy()
                ensureCurrent()
                openOutput()
            },
            checkActive = ::ensureCurrent,
        )
    } finally {
        database.close()
    }
}

private class StalePdfCopy : IOException("Laporan berubah. Buat ulang PDF sebelum menyimpan.")

internal class ProductPdfDestinationCoordinator(
    private val context: Context,
    private val store: ProductPdfDestinationStore = ProductPdfDestinationStore(
        File(context.applicationContext.filesDir, "product-pdf-destinations"),
    ),
    private val workManager: WorkManager = WorkManager.getInstance(context.applicationContext),
    private val databaseName: String? = null,
) {
    suspend fun stageVerifiedPdf(
        reportId: String,
        jobId: String,
        source: File,
        pageCount: Int,
        byteCount: Long,
    ): ProductPdfDestinationRecord = ReportDeletionGate.mutex.withLock {
        withContext(Dispatchers.IO) {
            databaseName?.let { ReportDeletionGate.requireExportable(context, it, reportId) }
            store.stageVerifiedPdf(reportId, jobId, source, pageCount, byteCount)
        }
    }

    suspend fun beginDestinationSelection(
        record: ProductPdfDestinationRecord,
    ): ProductPdfDestinationRecord = ReportDeletionGate.mutex.withLock {
        withContext(Dispatchers.IO) {
            databaseName?.let {
                ReportDeletionGate.requireExportable(context, it, record.reportId)
            }
            val current = store.load(record.reportId, record.jobId)
                ?: throw IOException("Verified private PDF is no longer available for retry.")
            val released = releaseTerminalGrantIfNeeded(current)
            store.beginDestinationSelection(released)
        }
    }

    suspend fun acceptDestination(
        record: ProductPdfDestinationRecord,
        uri: Uri?,
        resultFlags: Int,
    ): ProductPdfDestinationRecord = ReportDeletionGate.mutex.withLock {
        withContext(Dispatchers.IO) {
            databaseName?.let {
                ReportDeletionGate.requireExportable(context, it, record.reportId)
            }
            val current = store.load(record.reportId, record.jobId)
                ?: throw IOException("Verified private PDF is no longer available for retry.")
            if (uri == null || uri.scheme != ContentResolver.SCHEME_CONTENT) {
                return@withContext store.markPermissionRequiredFromAwaiting(
                    current,
                    "DESTINATION_PERMISSION_REQUIRED",
                )
            }
            val approval = databaseName?.let { owner ->
                ProductPdfExportJobStore(File(context.filesDir, "product-pdf-jobs"))
                    .loadPointer(current.reportId)
                    ?.takeIf { it.databaseName == owner && it.jobId == current.jobId }
                    ?: throw StalePdfCopy()
            }
            val returnedGrantFlags = resultFlags and URI_GRANT_FLAGS
            val returnedModes = resultFlags and URI_MODE_FLAGS
            var persistedWrite = 0
            var persistableTakeSucceeded = false
            val persistableReturned = resultFlags and Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION != 0
            if (persistableReturned && returnedModes and Intent.FLAG_GRANT_WRITE_URI_PERMISSION != 0) {
                val requestedModes = returnedModes and Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                try {
                    context.contentResolver.takePersistableUriPermission(uri, requestedModes)
                    val held = context.contentResolver.persistedUriPermissions.firstOrNull { it.uri == uri }
                    if (held?.isWritePermission == true) {
                        persistedWrite = requestedModes
                        persistableTakeSucceeded = true
                    }
                } catch (_: Exception) {
                    val held = runCatching {
                        context.contentResolver.persistedUriPermissions.firstOrNull { it.uri == uri }
                    }.getOrNull()
                    if (held?.isWritePermission == true) persistedWrite = requestedModes
                }
            }

            val mode = if (persistableTakeSucceeded && persistedWrite != 0) {
                ProductPdfDestinationCopyMode.DEFERRED
            } else {
                ProductPdfDestinationCopyMode.IMMEDIATE
            }
            val copying = store.markCopying(current, uri, returnedGrantFlags, persistedWrite, mode)
            if (mode == ProductPdfDestinationCopyMode.IMMEDIATE) {
                return@withContext copyImmediately(copying, approval)
            }

            try {
                val request = OneTimeWorkRequestBuilder<ProductPdfDestinationCopyWorker>()
                    .setInputData(
                        workDataOf(
                            ProductPdfDestinationCopyWorker.KEY_REPORT_ID to record.reportId,
                            ProductPdfDestinationCopyWorker.KEY_JOB_ID to record.jobId,
                            ProductPdfDestinationCopyWorker.KEY_DATABASE_NAME to approval?.databaseName,
                            ProductPdfDestinationCopyWorker.KEY_ATTEMPT_ID to approval?.attemptId,
                        ),
                    )
                    .addTag(copyTag(record.jobId))
                    .addTag(reportCopyTag(record.reportId))
                    .build()
                workManager.enqueueUniqueWork(
                    uniqueWorkName(record.reportId, record.jobId),
                    ExistingWorkPolicy.REPLACE,
                    request,
                ).result.get()
                store.load(record.reportId, record.jobId) ?: copying
            } catch (_: Exception) {
                copyImmediately(copying, approval)
            }
        }
    }


    suspend fun loadAndRecover(reportId: String, jobId: String): ProductPdfDestinationRecord? =
        withContext(Dispatchers.IO) {
            val record = store.load(reportId, jobId) ?: return@withContext null
            if (record.status == ProductPdfDestinationStatus.COPYING) {
                val infos = workManager.getWorkInfosForUniqueWork(uniqueWorkName(reportId, jobId)).get()
                if (infos.any { !it.state.isFinished }) return@withContext record
                val failed = store.markPermissionRequired(record, "COPY_INTERRUPTED")
                return@withContext releaseTerminalGrantIfNeeded(failed)
            }
            releaseTerminalGrantIfNeeded(record)
        }

    fun verifiedPrivatePdf(record: ProductPdfDestinationRecord): File = store.verifyPrivatePdf(record)

    private suspend fun copyImmediately(
        record: ProductPdfDestinationRecord,
        approval: ProductPdfExportJobPointer?,
    ): ProductPdfDestinationRecord {
        val uri = Uri.parse(requireNotNull(record.destinationUri))
        val coroutineContext = currentCoroutineContext()
        var opened = false
        try {
            copyPinnedProductPdf(
                context, record, store.verifyPrivatePdf(record), approval?.databaseName, approval?.attemptId,
                openOutput = { context.contentResolver.openOutputStream(uri, "w")?.also { opened = true } },
                checkActive = { coroutineContext.ensureActive() },
            )
            return releaseTerminalGrantIfNeeded(store.markSucceeded(record))
        } catch (cancelled: CancellationException) {
            withContext(NonCancellable + Dispatchers.IO) {
                if (opened) deletePartialDestination(uri)
                releaseTerminalGrantIfNeeded(store.markPermissionRequired(record, "COPY_INTERRUPTED"))
            }
            throw cancelled
        } catch (failure: Exception) {
            if (opened) deletePartialDestination(uri)
            return releaseTerminalGrantIfNeeded(
                store.markPermissionRequired(record, errorCode(failure)),
            )
        }
    }

    private fun releaseTerminalGrantIfNeeded(
        record: ProductPdfDestinationRecord,
    ): ProductPdfDestinationRecord {
        if (record.status == ProductPdfDestinationStatus.COPYING || record.persistedGrantReleased) return record
        val uri = record.destinationUri?.let(Uri::parse)
        val flags = record.persistedModeFlags
        if (uri == null || flags == 0) return store.markGrantReleased(record)
        runCatching { context.contentResolver.releasePersistableUriPermission(uri, flags) }
        val stillHeld = context.contentResolver.persistedUriPermissions.any { permission ->
            permission.uri == uri && permission.isWritePermission
        }
        return if (stillHeld) record else store.markGrantReleased(record)
    }

    private fun deletePartialDestination(uri: Uri) {
        runCatching { context.contentResolver.delete(uri, null, null) }
    }

    private fun errorCode(failure: Exception): String = when (failure) {
        is StalePdfCopy -> "REPORT_NOT_EXPORTABLE"
        is SecurityException -> "DESTINATION_PERMISSION_REQUIRED"
        else -> "DESTINATION_WRITE_FAILED"
    }

    companion object {

        fun uniqueWorkName(reportId: String, jobId: String) = "product-pdf-destination-$reportId-$jobId"
        fun copyTag(jobId: String) = "product-pdf-destination-copy-$jobId"
        fun reportCopyTag(reportId: String) = "product-pdf-destination-report-$reportId"
    }
}

internal class ProductPdfDestinationCopyWorker(
    appContext: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(appContext, parameters) {
    override suspend fun doWork(): Result {
        val reportId = inputData.getString(KEY_REPORT_ID) ?: return Result.failure()
        val jobId = inputData.getString(KEY_JOB_ID) ?: return Result.failure()
        val store = ProductPdfDestinationStore(File(applicationContext.filesDir, "product-pdf-destinations"))
        val record = try {
            store.load(reportId, jobId)
        } catch (_: Exception) {
            null
        } ?: return Result.failure()
        if (record.status != ProductPdfDestinationStatus.COPYING ||
            record.copyMode != ProductPdfDestinationCopyMode.DEFERRED
        ) return Result.failure()
        val databaseName = inputData.getString(KEY_DATABASE_NAME)
        val uri = Uri.parse(requireNotNull(record.destinationUri))
        val activeContext = currentCoroutineContext()
        var opened = false
        return try {
            copyPinnedProductPdf(
                applicationContext, record, store.verifyPrivatePdf(record), databaseName,
                inputData.getString(KEY_ATTEMPT_ID),
                openOutput = { applicationContext.contentResolver.openOutputStream(uri, "w")?.also { opened = true } },
                checkActive = { activeContext.ensureActive() },
            )
            val completed = store.markSucceeded(record)
            releaseTerminalGrant(completed, store)
            Result.success()
        } catch (cancelled: CancellationException) {
            withContext(NonCancellable + Dispatchers.IO) {
                if (opened) runCatching { applicationContext.contentResolver.delete(uri, null, null) }
                releaseTerminalGrant(store.markPermissionRequired(record, "COPY_INTERRUPTED"), store)
            }
            throw cancelled
        } catch (failure: Exception) {
            if (opened) runCatching { applicationContext.contentResolver.delete(uri, null, null) }
            releaseTerminalGrant(store.markPermissionRequired(record, errorCode(failure)), store)
            Result.failure(workDataOf(KEY_ERROR_CODE to errorCode(failure)))
        }
    }

    private fun releaseTerminalGrant(
        record: ProductPdfDestinationRecord,
        store: ProductPdfDestinationStore,
    ) {
        val uri = record.destinationUri?.let(Uri::parse)
        val flags = record.persistedModeFlags
        if (uri == null || flags == 0 || record.persistedGrantReleased) {
            store.markGrantReleased(record)
            return
        }
        runCatching { applicationContext.contentResolver.releasePersistableUriPermission(uri, flags) }
        val stillHeld = applicationContext.contentResolver.persistedUriPermissions.any { permission ->
            permission.uri == uri && permission.isWritePermission
        }
        if (!stillHeld) store.markGrantReleased(record)
    }

    private fun errorCode(failure: Exception): String = when (failure) {
        is StalePdfCopy -> "REPORT_NOT_EXPORTABLE"
        is SecurityException -> "DESTINATION_PERMISSION_REQUIRED"
        else -> "DESTINATION_WRITE_FAILED"
    }

    internal companion object {
        const val KEY_REPORT_ID = "report_id"
        const val KEY_JOB_ID = "job_id"
        const val KEY_ERROR_CODE = "error_code"
        const val KEY_DATABASE_NAME = "database_name"
        const val KEY_ATTEMPT_ID = "attempt_id"
    }
}

private const val URI_MODE_FLAGS =
    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
private const val URI_GRANT_FLAGS =
    URI_MODE_FLAGS or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
private fun sha256(value: ByteArray): String = MessageDigest.getInstance("SHA-256")
    .digest(value).toHex()
private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
    .digest(value.toByteArray(Charsets.UTF_8)).toHex()

private fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }

private const val COPY_BUFFER_BYTES = 64 * 1024
