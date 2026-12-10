package com.fotolapor.poc.pdf

import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.system.Os
import com.fotolapor.poc.watermark.PhotoWatermarkConfig
import com.fotolapor.poc.watermark.PhotoWatermarkMetadata
import com.fotolapor.poc.watermark.photoWatermarkStyle
import com.fotolapor.poc.watermark.toJsonOverride
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID

internal enum class Gate2ExportJobStatus { QUEUED, RENDERING, FAILED, SUCCEEDED }
internal enum class Gate2DestinationCopyStatus { NOT_REQUESTED, COPYING, FAILED, COPIED }

internal data class Gate2ExportPhotoSnapshot(
    val id: String,
    val category: String,
    val order: Int,
    val widthPixels: Int,
    val heightPixels: Int,
    val caption: String,
    val sourceRelativePath: String,
    val sourceSha256: String,
    val captureTimeEpochMillis: Long,
    val watermarkMetadata: PhotoWatermarkMetadata
)

/** Gate 2 recovery fixture only; product persistence remains Room as specified by ADR-003. */
internal data class Gate2ExportSnapshot(
    val reportId: String,
    val reportRevision: Long,
    val templateSha256: String,
    val scalarValues: Map<String, String>,
    val reportWatermarkConfig: PhotoWatermarkConfig,
    val photos: List<Gate2ExportPhotoSnapshot>,
    val schemaVersion: Int = SNAPSHOT_SCHEMA_VERSION
) {
    companion object { const val SNAPSHOT_SCHEMA_VERSION = 1 }
}

internal data class Gate2ExportJob(
    val id: String,
    val reportId: String,
    val reportRevision: Long,
    val snapshotSha256: String,
    val status: Gate2ExportJobStatus,
    val attemptCount: Int,
    val completedUnits: Int,
    val totalUnits: Int,
    val errorCode: String?,
    val pageCount: Int?,
    val outputBytes: Long?,
    val destinationCopyStatus: Gate2DestinationCopyStatus,
    val destinationCopyErrorCode: String?,
    val updatedAtEpochMillis: Long
)

/**
 * Small app-private Gate 2 POC journal. The JSON journal is deliberately not the product database;
 * it exists to prove crash recovery and is replaced by Room-backed product persistence in Gate 3.
 */
internal class Gate2ExportJobStore(private val root: File) {
    private val canonicalRoot = root.canonicalFile
    private val exportsDirectory = File(canonicalRoot, "exports")

    fun createJob(jobId: String, snapshot: Gate2ExportSnapshot, templateSource: File): Gate2ExportJob {
        validateJobId(jobId)
        validateSnapshot(snapshot)
        if (!templateSource.isFile || sha256(templateSource) != snapshot.templateSha256) {
            throw IOException("Template snapshot does not match its recorded hash")
        }
        snapshot.photos.forEach { photo ->
            val source = resolveRelativePath(photo.sourceRelativePath)
            if (!source.isFile || sha256(source) != photo.sourceSha256) {
                throw IOException("Photo snapshot does not match its recorded hash")
            }
        }
        ensureDirectory(exportsDirectory)
        val directory = jobDirectory(jobId)
        if (directory.exists()) throw IOException("Export job already exists")
        ensureDirectory(directory)
        try {
            val templateCopy = File(directory, TEMPLATE_FILE)
            copyAtomically(templateSource, templateCopy)
            writeSnapshot(jobId, snapshot)
            val createdAt = System.currentTimeMillis()
            val job = Gate2ExportJob(
                id = jobId,
                reportId = snapshot.reportId,
                reportRevision = snapshot.reportRevision,
                snapshotSha256 = sha256(snapshotFile(jobId)),
                status = Gate2ExportJobStatus.QUEUED,
                attemptCount = 0,
                completedUnits = 0,
                totalUnits = 0,
                errorCode = null,
                pageCount = null,
                outputBytes = null,
                destinationCopyStatus = Gate2DestinationCopyStatus.NOT_REQUESTED,
                destinationCopyErrorCode = null,
                updatedAtEpochMillis = createdAt
            )
            writeJob(job)
            return job
        } catch (failure: Exception) {
            directory.deleteRecursively()
            throw failure
        }
    }

    fun loadJob(jobId: String): Gate2ExportJob {
        val source = File(jobDirectory(jobId), JOB_FILE)
        if (!source.isFile) throw IOException("Export job was not found")
        return parseJob(source.readText(Charsets.UTF_8))
    }

    fun loadSnapshot(jobId: String): Gate2ExportSnapshot {
        val job = loadJob(jobId)
        val source = snapshotFile(jobId)
        if (!source.isFile || sha256(source) != job.snapshotSha256) {
            throw IOException("Export snapshot is missing or has changed")
        }
        val snapshot = parseSnapshot(source.readText(Charsets.UTF_8))
        validateSnapshot(snapshot)
        if (sha256(templateFile(jobId)) != snapshot.templateSha256) {
            throw IOException("Pinned template snapshot is missing or has changed")
        }
        snapshot.photos.forEach { photo ->
            val sourceFile = resolveRelativePath(photo.sourceRelativePath)
            if (!sourceFile.isFile || sha256(sourceFile) != photo.sourceSha256) {
                throw IOException("Pinned photo source is missing or has changed")
            }
        }
        return snapshot
    }

    fun templateFile(jobId: String): File = File(jobDirectory(jobId), TEMPLATE_FILE)

    fun outputPartFile(jobId: String): File = File(jobDirectory(jobId), OUTPUT_PART_FILE)

    fun outputFile(jobId: String): File = File(jobDirectory(jobId), OUTPUT_FILE)

    fun beginRendering(jobId: String, totalPages: Int): Gate2ExportJob {
        require(totalPages > 0) { "An export needs at least one page" }
        val current = loadJob(jobId)
        if (current.status != Gate2ExportJobStatus.QUEUED) {
            throw IOException("Only a queued export can start its first render")
        }
        loadSnapshot(jobId)
        return startRendering(current, totalPages)
    }

    fun updateProgress(jobId: String, completedPages: Int): Gate2ExportJob {
        val current = loadJob(jobId)
        if (current.status != Gate2ExportJobStatus.RENDERING ||
            completedPages < current.completedUnits || completedPages > current.totalUnits) {
            throw IOException("Export progress is invalid for the current job state")
        }
        return current.copy(
            completedUnits = completedPages,
            updatedAtEpochMillis = System.currentTimeMillis()
        ).also(::writeJob)
    }

    /** Reconciles a process-death state without exposing an unverified file as successful output. */
    fun recoverInterrupted(jobId: String): Gate2ExportJob {
        val current = loadJob(jobId)
        if (current.status != Gate2ExportJobStatus.RENDERING) return current
        val directory = jobDirectory(jobId)
        directory.listFiles()?.filter {
            it.isFile && it.name.startsWith(RENDER_TEMP_PREFIX) && it.name.endsWith(RENDER_TEMP_SUFFIX)
        }?.forEach { if (!it.delete()) throw IOException("Interrupted PDF temporary file could not be removed") }

        val final = outputFile(jobId)
        val partial = outputPartFile(jobId)
        val candidate = when {
            isVerifiedPdf(final, current.totalUnits) -> final
            isVerifiedPdf(partial, current.totalUnits) -> partial
            else -> null
        }
        if (candidate != null) {
            if (candidate != final && !candidate.renameTo(final)) {
                throw IOException("Verified private PDF could not be finalized during recovery")
            }
            partial.takeIf { it != final }?.delete()
            return current.copy(
                status = Gate2ExportJobStatus.SUCCEEDED,
                completedUnits = current.totalUnits,
                errorCode = null,
                pageCount = current.totalUnits,
                outputBytes = final.length(),
                updatedAtEpochMillis = System.currentTimeMillis()
            ).also(::writeJob)
        }

        final.delete()
        partial.delete()
        return current.copy(
            status = Gate2ExportJobStatus.FAILED,
            errorCode = PROCESS_INTERRUPTED,
            pageCount = null,
            outputBytes = null,
            updatedAtEpochMillis = System.currentTimeMillis()
        ).also(::writeJob)
    }

    fun recoverInterruptedJobs(): List<Gate2ExportJob> {
        if (!exportsDirectory.exists()) return emptyList()
        val directories = exportsDirectory.listFiles()?.filter { it.isDirectory }.orEmpty()
        return directories.mapNotNull { directory ->
            if (!File(directory, JOB_FILE).isFile) null else recoverInterrupted(directory.name)
        }
    }

    fun retry(jobId: String): Gate2ExportJob {
        val current = loadJob(jobId)
        if (current.status != Gate2ExportJobStatus.FAILED) {
            throw IOException("Only a failed export can be retried")
        }
        loadSnapshot(jobId)
        return startRendering(current, current.totalUnits)
    }

    /** Marks success only after the renderer's candidate is reopenable and has the planned page count. */
    fun markVerifiedSuccess(jobId: String, result: PdfExportResult): Gate2ExportJob {
        val current = loadJob(jobId)
        val candidate = result.file.canonicalFile
        if (current.status != Gate2ExportJobStatus.RENDERING ||
            candidate != outputPartFile(jobId).canonicalFile ||
            result.pageCount != current.totalUnits ||
            result.byteCount <= 0L || result.byteCount != candidate.length() ||
            !isVerifiedPdf(candidate, current.totalUnits)) {
            throw IOException("PDF result did not pass export-job validation")
        }
        val final = outputFile(jobId)
        if (!candidate.renameTo(final)) throw IOException("Verified PDF could not be finalized")
        return current.copy(
            status = Gate2ExportJobStatus.SUCCEEDED,
            completedUnits = current.totalUnits,
            errorCode = null,
            pageCount = result.pageCount,
            outputBytes = final.length(),
            updatedAtEpochMillis = System.currentTimeMillis()
        ).also(::writeJob)
    }

    fun beginDestinationCopy(jobId: String): Gate2ExportJob {
        val current = loadJob(jobId)
        if (current.status != Gate2ExportJobStatus.SUCCEEDED ||
            (current.destinationCopyStatus != Gate2DestinationCopyStatus.NOT_REQUESTED &&
                current.destinationCopyStatus != Gate2DestinationCopyStatus.FAILED)) {
            throw IOException("Only a complete private PDF can start a destination copy")
        }
        val privatePdf = outputFile(jobId)
        if (current.pageCount == null || current.outputBytes == null ||
            privatePdf.length() != current.outputBytes ||
            !isVerifiedPdf(privatePdf, current.pageCount)) {
            throw IOException("Private PDF is not complete and verified")
        }
        return current.copy(
            destinationCopyStatus = Gate2DestinationCopyStatus.COPYING,
            destinationCopyErrorCode = null,
            updatedAtEpochMillis = System.currentTimeMillis()
        ).also(::writeJob)
    }

    fun markDestinationCopyFailed(jobId: String, errorCode: String = DESTINATION_WRITE_FAILED): Gate2ExportJob {
        val current = loadJob(jobId)
        if (current.status != Gate2ExportJobStatus.SUCCEEDED ||
            current.destinationCopyStatus != Gate2DestinationCopyStatus.COPYING) {
            throw IOException("Only an active destination copy can fail")
        }
        val safeCode = if (SAFE_ERROR_CODE.matches(errorCode)) errorCode else DESTINATION_WRITE_FAILED
        return current.copy(
            destinationCopyStatus = Gate2DestinationCopyStatus.FAILED,
            destinationCopyErrorCode = safeCode,
            updatedAtEpochMillis = System.currentTimeMillis()
        ).also(::writeJob)
    }

    fun markDestinationCopySucceeded(jobId: String): Gate2ExportJob {
        val current = loadJob(jobId)
        val privatePdf = outputFile(jobId)
        if (current.status != Gate2ExportJobStatus.SUCCEEDED ||
            current.destinationCopyStatus != Gate2DestinationCopyStatus.COPYING ||
            current.pageCount == null || current.outputBytes == null ||
            privatePdf.length() != current.outputBytes ||
            !isVerifiedPdf(privatePdf, current.pageCount)) {
            throw IOException("Destination copy cannot succeed without a verified private PDF")
        }
        return current.copy(
            destinationCopyStatus = Gate2DestinationCopyStatus.COPIED,
            destinationCopyErrorCode = null,
            updatedAtEpochMillis = System.currentTimeMillis()
        ).also(::writeJob)
    }

    fun markFailed(jobId: String, errorCode: String): Gate2ExportJob {
        val current = loadJob(jobId)
        if (current.status != Gate2ExportJobStatus.RENDERING) {
            throw IOException("Only a rendering export can fail")
        }
        val safeCode = if (SAFE_ERROR_CODE.matches(errorCode)) errorCode else EXPORT_FAILED
        outputPartFile(jobId).delete()
        return current.copy(
            status = Gate2ExportJobStatus.FAILED,
            errorCode = safeCode,
            pageCount = null,
            outputBytes = null,
            updatedAtEpochMillis = System.currentTimeMillis()
        ).also(::writeJob)
    }

    fun latestJob(): Gate2ExportJob? = exportsDirectory.listFiles()?.asSequence()
        ?.filter { it.isDirectory && File(it, JOB_FILE).isFile }
        ?.map { loadJob(it.name) }
        ?.maxByOrNull { it.updatedAtEpochMillis }

    private fun startRendering(current: Gate2ExportJob, totalPages: Int): Gate2ExportJob {
        if (totalPages <= 0) throw IOException("The saved export has no pages")
        val directory = jobDirectory(current.id)
        directory.listFiles()?.filter {
            it.isFile && (it.name.startsWith(RENDER_TEMP_PREFIX) && it.name.endsWith(RENDER_TEMP_SUFFIX) ||
                it.name == OUTPUT_PART_FILE || it.name == OUTPUT_FILE)
        }?.forEach { if (!it.delete()) throw IOException("A previous partial output could not be removed") }
        val rendering = current.copy(
            status = Gate2ExportJobStatus.RENDERING,
            attemptCount = current.attemptCount + 1,
            completedUnits = 0,
            totalUnits = totalPages,
            errorCode = null,
            pageCount = null,
            outputBytes = null,
            updatedAtEpochMillis = System.currentTimeMillis()
        )
        writeJob(rendering)
        return rendering
    }

    private fun writeSnapshot(jobId: String, snapshot: Gate2ExportSnapshot) {
        atomicWrite(snapshotFile(jobId), snapshot.toJson().toString().toByteArray(Charsets.UTF_8))
    }

    private fun writeJob(job: Gate2ExportJob) {
        atomicWrite(File(jobDirectory(job.id), JOB_FILE), job.toJson().toString().toByteArray(Charsets.UTF_8))
    }

    private fun atomicWrite(destination: File, bytes: ByteArray) {
        val temporary = File(destination.parentFile, "${destination.name}.${UUID.randomUUID()}.tmp")
        try {
            FileOutputStream(temporary).use { output ->
                output.write(bytes)
                output.fd.sync()
            }
            Os.rename(temporary.absolutePath, destination.absolutePath)
        } catch (failure: Exception) {
            temporary.delete()
            throw IOException("Export state could not be committed", failure)
        }
    }

    private fun copyAtomically(source: File, destination: File) {
        val temporary = File(destination.parentFile, "${destination.name}.${UUID.randomUUID()}.tmp")
        try {
            FileInputStream(source).use { input ->
                FileOutputStream(temporary).use { output ->
                    input.copyTo(output)
                    output.fd.sync()
                }
            }
            Os.rename(temporary.absolutePath, destination.absolutePath)
        } catch (failure: Exception) {
            temporary.delete()
            throw IOException("Template snapshot could not be committed", failure)
        }
    }

    private fun isVerifiedPdf(file: File, expectedPages: Int): Boolean {
        if (!file.isFile || file.length() <= 0L || expectedPages <= 0) return false
        return try {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer -> renderer.pageCount == expectedPages }
            }
        } catch (_: Exception) {
            false
        }
    }

    private fun validateSnapshot(snapshot: Gate2ExportSnapshot) {
        if (snapshot.schemaVersion != Gate2ExportSnapshot.SNAPSHOT_SCHEMA_VERSION ||
            !SAFE_ID.matches(snapshot.reportId) || snapshot.reportRevision < 0L ||
            !SHA256.matches(snapshot.templateSha256) || snapshot.photos.isEmpty()) {
            throw IOException("Export snapshot metadata is invalid")
        }
        if (snapshot.photos.map { it.id }.toSet().size != snapshot.photos.size ||
            snapshot.photos.map { it.id }.any { !SAFE_ID.matches(it) } ||
            snapshot.photos.map { it.order } != snapshot.photos.indices.toList()) {
            throw IOException("Export photo order or identifiers are invalid")
        }
        snapshot.photos.forEach { photo ->
            if (photo.category.isBlank() || photo.widthPixels <= 0 || photo.heightPixels <= 0 ||
                !SHA256.matches(photo.sourceSha256)) {
                throw IOException("Export photo metadata is invalid")
            }
            resolveRelativePath(photo.sourceRelativePath)
        }
        if (snapshot.scalarValues.keys.any { it.isBlank() }) {
            throw IOException("Export scalar metadata is invalid")
        }
    }

    private fun jobDirectory(jobId: String): File {
        validateJobId(jobId)
        val directory = File(exportsDirectory, jobId).canonicalFile
        if (directory.parentFile != exportsDirectory.canonicalFile) throw IOException("Invalid export job path")
        return directory
    }

    private fun snapshotFile(jobId: String) = File(jobDirectory(jobId), SNAPSHOT_FILE)

    private fun resolveRelativePath(relativePath: String): File {
        if (relativePath.isBlank() || File(relativePath).isAbsolute ||
            relativePath.startsWith("/") || relativePath.startsWith("\\") ||
            relativePath.split('/', '\\').any { it == ".." || it.isBlank() }) {
            throw IOException("Export source path is invalid")
        }
        val resolved = File(canonicalRoot, relativePath).canonicalFile
        if (!resolved.path.startsWith(canonicalRoot.path + File.separator)) {
            throw IOException("Export source path escapes app-private storage")
        }
        return resolved
    }

    private fun ensureDirectory(directory: File) {
        if (!directory.exists() && !directory.mkdirs()) throw IOException("Export directory could not be created")
        if (!directory.isDirectory) throw IOException("Export path is not a directory")
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun parseJob(text: String): Gate2ExportJob {
        val json = JSONObject(text)
        return Gate2ExportJob(
            id = json.getString("id"),
            reportId = json.getString("reportId"),
            reportRevision = json.getLong("reportRevision"),
            snapshotSha256 = json.getString("snapshotSha256"),
            status = Gate2ExportJobStatus.valueOf(json.getString("status")),
            attemptCount = json.getInt("attemptCount"),
            completedUnits = json.getInt("completedUnits"),
            totalUnits = json.getInt("totalUnits"),
            errorCode = json.nullableString("errorCode"),
            pageCount = json.nullableInt("pageCount"),
            outputBytes = json.nullableLong("outputBytes"),
            destinationCopyStatus = json.optString(
                "destinationCopyStatus", Gate2DestinationCopyStatus.NOT_REQUESTED.name
            ).let(Gate2DestinationCopyStatus::valueOf),
            destinationCopyErrorCode = json.nullableString("destinationCopyErrorCode"),
            updatedAtEpochMillis = json.getLong("updatedAtEpochMillis")
        ).also { job ->
            validateJobId(job.id)
            if (job.reportRevision < 0L || !SHA256.matches(job.snapshotSha256) ||
                job.attemptCount < 0 || job.completedUnits < 0 || job.totalUnits < job.completedUnits) {
                throw IOException("Export job state is invalid")
            }
        }
    }

    private fun parseSnapshot(text: String): Gate2ExportSnapshot {
        val json = JSONObject(text)
        val values = json.getJSONObject("scalarValues")
        val scalarValues = values.keys().asSequence().associateWith { key -> values.getString(key) }
        val photosJson = json.getJSONArray("photos")
        val photos = (0 until photosJson.length()).map { index ->
            val photo = photosJson.getJSONObject(index)
            val metadata = photo.getJSONObject("watermarkMetadata")
            Gate2ExportPhotoSnapshot(
                id = photo.getString("id"),
                order = photo.getInt("order"),
                category = photo.getString("category"),
                widthPixels = photo.getInt("widthPixels"),
                heightPixels = photo.getInt("heightPixels"),
                caption = photo.getString("caption"),
                sourceRelativePath = photo.getString("sourceRelativePath"),
                sourceSha256 = photo.getString("sourceSha256"),
                captureTimeEpochMillis = photo.getLong("captureTimeEpochMillis"),
                watermarkMetadata = PhotoWatermarkMetadata(
                    date = metadata.nullableString("date"),
                    time = metadata.nullableString("time"),
                    location = metadata.nullableString("location"),
                    gps = metadata.nullableString("gps"),
                    staff = metadata.nullableString("staff"),
                    job = metadata.nullableString("job"),
                    note = metadata.nullableString("note")
                )
            )
        }
        val config = json.getJSONObject("reportWatermarkConfig")
        return Gate2ExportSnapshot(
            reportId = json.getString("reportId"),
            reportRevision = json.getLong("reportRevision"),
            templateSha256 = json.getString("templateSha256"),
            scalarValues = scalarValues,
            reportWatermarkConfig = PhotoWatermarkConfig(
                enabled = config.getBoolean("enabled"),
                includeDate = config.getBoolean("includeDate"),
                includeTime = config.getBoolean("includeTime"),
                includeLocation = config.getBoolean("includeLocation"),
                includeGps = config.getBoolean("includeGps"),
                includeStaff = config.getBoolean("includeStaff"),
                includeJob = config.getBoolean("includeJob"),
                includeNote = config.getBoolean("includeNote"),
                style = config.photoWatermarkStyle(),
            ),
            photos = photos,
            schemaVersion = json.getInt("schemaVersion")
        )
    }

    private fun Gate2ExportSnapshot.toJson(): JSONObject = JSONObject()
        .put("schemaVersion", schemaVersion)
        .put("reportId", reportId)
        .put("reportRevision", reportRevision)
        .put("templateSha256", templateSha256)
        .put("scalarValues", JSONObject().also { values ->
            scalarValues.toSortedMap().forEach { (key, value) -> values.put(key, value) }
        })
        .put("reportWatermarkConfig", reportWatermarkConfig.toJson())
        .put("photos", JSONArray().also { array -> photos.forEach { array.put(it.toJson()) } })

    private fun Gate2ExportPhotoSnapshot.toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("order", order)
        .put("category", category)
        .put("widthPixels", widthPixels)
        .put("heightPixels", heightPixels)
        .put("caption", caption)
        .put("sourceRelativePath", sourceRelativePath)
        .put("sourceSha256", sourceSha256)
        .put("captureTimeEpochMillis", captureTimeEpochMillis)
        .put("watermarkMetadata", JSONObject()
            .putNullable("date", watermarkMetadata.date)
            .putNullable("time", watermarkMetadata.time)
            .putNullable("location", watermarkMetadata.location)
            .putNullable("gps", watermarkMetadata.gps)
            .putNullable("staff", watermarkMetadata.staff)
            .putNullable("job", watermarkMetadata.job)
            .putNullable("note", watermarkMetadata.note))

    private fun PhotoWatermarkConfig.toJson(): JSONObject = JSONObject()
        .put("enabled", enabled)
        .put("includeDate", includeDate)
        .put("includeTime", includeTime)
        .put("includeLocation", includeLocation)
        .put("includeGps", includeGps)
        .put("includeStaff", includeStaff)
        .put("includeJob", includeJob)
        .put("includeNote", includeNote)
        .put("style", style.toJsonOverride())

    private fun Gate2ExportJob.toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("reportId", reportId)
        .put("reportRevision", reportRevision)
        .put("snapshotSha256", snapshotSha256)
        .put("status", status.name)
        .put("attemptCount", attemptCount)
        .put("completedUnits", completedUnits)
        .put("totalUnits", totalUnits)
        .putNullable("errorCode", errorCode)
        .putNullable("pageCount", pageCount)
        .putNullable("outputBytes", outputBytes)
        .put("destinationCopyStatus", destinationCopyStatus.name)
        .putNullable("destinationCopyErrorCode", destinationCopyErrorCode)
        .put("updatedAtEpochMillis", updatedAtEpochMillis)

    private fun JSONObject.putNullable(key: String, value: String?): JSONObject =
        put(key, value ?: JSONObject.NULL)

    private fun JSONObject.putNullable(key: String, value: Int?): JSONObject =
        put(key, value ?: JSONObject.NULL)

    private fun JSONObject.putNullable(key: String, value: Long?): JSONObject =
        put(key, value ?: JSONObject.NULL)

    private fun JSONObject.nullableString(key: String): String? =
        if (isNull(key)) null else getString(key)

    private fun JSONObject.nullableInt(key: String): Int? =
        if (isNull(key)) null else getInt(key)

    private fun JSONObject.nullableLong(key: String): Long? =
        if (isNull(key)) null else getLong(key)

    private fun validateJobId(jobId: String) {
        if (!UUID_PATTERN.matches(jobId)) throw IOException("Export job identifier is invalid")
    }

    private companion object {
        const val JOB_FILE = "job.json"
        const val SNAPSHOT_FILE = "snapshot.json"
        const val TEMPLATE_FILE = "template.docx"
        const val OUTPUT_PART_FILE = "output.part.pdf"
        const val OUTPUT_FILE = "output.pdf"
        const val RENDER_TEMP_PREFIX = "fotolapor-"
        const val RENDER_TEMP_SUFFIX = ".pdf.tmp"
        const val PROCESS_INTERRUPTED = "PROCESS_INTERRUPTED"
        const val EXPORT_FAILED = "EXPORT_FAILED"
        const val DESTINATION_WRITE_FAILED = "DESTINATION_WRITE_FAILED"
        val UUID_PATTERN = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")
        val SAFE_ID = Regex("[A-Za-z0-9_-]{1,80}")
        val SHA256 = Regex("[0-9a-f]{64}")
        val SAFE_ERROR_CODE = Regex("[A-Z0-9_]{1,64}")
    }
}
