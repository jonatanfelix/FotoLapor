package com.fotolapor.poc.report.data

import com.fotolapor.poc.report.BuiltInTemplates
import android.content.Context
import com.fotolapor.poc.pdf.PdfExportEngine
import com.fotolapor.poc.report.PdfImageQuality
import com.fotolapor.poc.report.ReportPreviewCompiler
import com.fotolapor.poc.watermark.ReportManifestSeal
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import com.fotolapor.poc.docx.PhotoFlowCategories
import com.fotolapor.poc.docx.TemplatePhotoCategory
import com.fotolapor.poc.template.TemplateDocumentStore
import android.graphics.Bitmap
import android.os.Looper
import android.graphics.BitmapFactory
import androidx.exifinterface.media.ExifInterface
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.withTransaction
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.security.MessageDigest
import java.util.UUID
import android.content.ContentResolver
import android.graphics.Matrix
import android.net.Uri
import android.location.LocationManager
import java.io.FileOutputStream
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import android.graphics.Canvas
import com.fotolapor.poc.layout.LayoutRect
import com.fotolapor.poc.watermark.PhotoWatermarkMetadata
import com.fotolapor.poc.watermark.PhotoWatermarkRenderer
import com.fotolapor.poc.watermark.PhotoWatermarkStyle
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigJson
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import com.fotolapor.poc.watermark.ReportWatermarkSnapshot
import com.fotolapor.poc.watermark.PhotoEvidenceSeal
import com.fotolapor.poc.watermark.PhotoSeal
import kotlinx.coroutines.runBlocking
import com.fotolapor.poc.watermark.PhotoSealKey
import java.util.Date
import java.util.concurrent.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

private const val CAPTURE_TEMP_STALE_AFTER_MS = 60L * 60 * 1000
private const val MAX_DEVICE_LOCATION_AGE_MS = 15L * 60 * 1000
private const val MAX_WATERMARK_DERIVATIVE_EDGE = 1600
private const val MAX_PDF_EXPORT_EDGE = 2400
private const val MAX_PREVIEW_IMAGE_EDGE = 1600
private const val THUMBNAIL_EDGE = 360
private const val DERIVATIVE_JPEG_QUALITY = 88

private val SAFE_REPORT_ID = Regex("[A-Za-z0-9_-]{1,80}")

internal enum class PhotoImportIssue {
    SOURCE_UNAVAILABLE,
    INVALID_IMAGE,
    STORAGE_UNAVAILABLE,
    REPORT_UNAVAILABLE,
    READ_FAILED,
}

internal class PhotoImportException(
    val issue: PhotoImportIssue,
    cause: Throwable? = null,
) : IOException(issue.name, cause)

internal data class PhotoCommitResult(val photo: PhotoEntity, val isDuplicate: Boolean)

@Entity(
    tableName = "photos",
    foreignKeys = [
        ForeignKey(
            entity = ReportEntity::class,
            parentColumns = ["id"],
            childColumns = ["reportId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["reportId", "sortOrder"], unique = true),
        Index(value = ["reportId", "captureTimeUtcEpochMs"]),
        Index(value = ["sourceSha256"]),
    ],
)
data class PhotoEntity(
    @PrimaryKey val id: String,
    val reportId: String,
    val sourceRelativePath: String,
    val sourceKind: String,
    val sourceSha256: String,
    val mimeType: String,
    val byteSize: Long,
    val pixelWidth: Int,
    val pixelHeight: Int,
    val captureTimeUtcEpochMs: Long?,
    val importedAtEpochMs: Long,
    val orientationDegrees: Int,
    val sortOrder: Int,
    val processingStatus: String,
    val categoryId: String? = null,
    val caption: String? = null,
    val pairId: String? = null,
    @ColumnInfo(defaultValue = "'{\"version\":1,\"fitMode\":\"CONTAIN\",\"focalX\":5000,\"focalY\":5000,\"zoomPermille\":1000}'")
    val layoutPlacementJson: String = DEFAULT_PHOTO_PLACEMENT_JSON,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationAccuracyMeters: Double? = null,
    val locationCapturedAtEpochMs: Long? = null,
    val locationSource: String? = null,
    val derivativeRelativePath: String? = null,
    @ColumnInfo(defaultValue = "'ACTIVE'")
    val deleteState: String = "ACTIVE",
)

internal data class ReportPhotoWatermarkSettings(
    val config: ReportPhotoWatermarkConfigV1,
    val allowDeviceGps: Boolean,
    val readExifGps: Boolean,
    val watermarkGps: Boolean,
)

/**
 * Immutable capture-evidence record (OpenSpec C03). One row per committed photo;
 * PENDING/FAILED rows are recoverable work items, SEALED rows are never mutated
 * except by deletion cascade. Legacy photos simply have no row (unsealed).
 */
@Entity(
    tableName = "photo_evidence",
    foreignKeys = [
        ForeignKey(
            entity = PhotoEntity::class,
            parentColumns = ["id"],
            childColumns = ["photoId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("reportId"), Index("state")],
)
data class PhotoEvidenceEntity(
    @PrimaryKey val photoId: String,
    val evidenceId: String,
    val reportId: String,
    val formatVersion: Int,
    val origin: String,
    val state: String,
    val captureTimeUtcEpochMs: Long?,
    val timestampSource: String,
    val timezoneOffsetMinutes: Int,
    val importedAtEpochMs: Long,
    val orientationDegrees: Int,
    val sourceSha256: String,
    val sourceBytes: Long,
    val sourceMime: String,
    val derivativeRelativePath: String?,
    val derivativeSha256: String?,
    val derivativeBytes: Long?,
    val watermarkConfigJson: String,
    val watermarkLinesJson: String,
    val locationLatitude: Double?,
    val locationLongitude: Double?,
    val locationAccuracyMeters: Double?,
    val locationSource: String?,
    val signerFingerprint: String?,
    val publicKeyBase64: String?,
    val signatureBase64: String?,
    val errorMessage: String?,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
)

@Dao
interface PhotoDao {
    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM photos WHERE reportId = :reportId")
    suspend fun nextSortOrder(reportId: String): Int

    @Query("SELECT COUNT(*) FROM photos WHERE reportId = :reportId AND deleteState = 'ACTIVE'")
    suspend fun countForReport(reportId: String): Int

    @Query("SELECT * FROM photos WHERE reportId = :reportId AND deleteState = 'ACTIVE'")
    suspend fun photosForReport(reportId: String): List<PhotoEntity>

    @Query("SELECT * FROM photos WHERE reportId = :reportId")
    suspend fun allPhotosForReport(reportId: String): List<PhotoEntity>

    @Query(
        "SELECT * FROM photos WHERE reportId = :reportId AND deleteState = 'DELETE_PENDING'",
    )
    suspend fun photosPendingDeletion(reportId: String): List<PhotoEntity>
    @Query("SELECT * FROM photos WHERE deleteState = 'DELETE_PENDING' ORDER BY reportId ASC, sortOrder ASC")
    suspend fun allPhotosPendingDeletion(): List<PhotoEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM photos WHERE reportId = :reportId AND sourceSha256 = :sourceSha256 AND deleteState = 'ACTIVE')")
    suspend fun hasSourceHash(reportId: String, sourceSha256: String): Boolean

    @Query(
        "UPDATE photos SET categoryId = :categoryId, caption = :caption " +
            "WHERE reportId = :reportId AND id = :photoId AND deleteState = 'ACTIVE'",
    )
    suspend fun updateMetadata(reportId: String, photoId: String, categoryId: String?, caption: String?): Int
    @Query(
        "UPDATE photos SET pairId = :pairId " +
            "WHERE reportId = :reportId AND id = :photoId AND deleteState = 'ACTIVE'",
    )
    suspend fun updatePairId(reportId: String, photoId: String, pairId: String?): Int

    @Query(
        "UPDATE photos SET pairId = NULL " +
            "WHERE reportId = :reportId AND pairId = :pairId AND deleteState = 'ACTIVE'",
    )
    suspend fun clearPairGroup(reportId: String, pairId: String): Int

    @Query("SELECT * FROM photos WHERE reportId = :reportId AND id = :photoId AND deleteState = 'ACTIVE' LIMIT 1")
    suspend fun photoForReport(reportId: String, photoId: String): PhotoEntity?

    @Query(
        "UPDATE photos SET deleteState = 'DELETE_PENDING' " +
            "WHERE reportId = :reportId AND id = :photoId AND deleteState = 'ACTIVE'",
    )
    suspend fun markDeletePending(reportId: String, photoId: String): Int

    @Query("DELETE FROM photos WHERE reportId = :reportId AND id = :photoId AND deleteState = 'DELETE_PENDING'")
    suspend fun deletePendingPhoto(reportId: String, photoId: String): Int

    @Query("DELETE FROM photos WHERE reportId = :reportId")
    suspend fun deleteAllForReport(reportId: String): Int

    @Query(
        "UPDATE photos SET layoutPlacementJson = :placementJson " +
            "WHERE reportId = :reportId AND id = :photoId AND deleteState = 'ACTIVE'",
    )
    suspend fun updatePlacement(reportId: String, photoId: String, placementJson: String): Int

    @Query(
        "UPDATE photos SET latitude = NULL, longitude = NULL, locationAccuracyMeters = NULL, " +
            "locationCapturedAtEpochMs = NULL, locationSource = NULL " +
            "WHERE reportId = :reportId AND locationSource = :source AND deleteState = 'ACTIVE'",
    )
    suspend fun clearLocationForSource(reportId: String, source: String): Int

    @Query(
        "UPDATE photos SET latitude = :latitude, longitude = :longitude, " +
            "locationAccuracyMeters = NULL, locationCapturedAtEpochMs = NULL, locationSource = 'EXIF' " +
            "WHERE reportId = :reportId AND id = :photoId AND locationSource IS NULL " +
            "AND EXISTS(SELECT 1 FROM reports WHERE id = :reportId AND deleteState = 'ACTIVE' AND readExifGps = 1)",
    )
    suspend fun updateExifLocation(reportId: String, photoId: String, latitude: Double, longitude: Double): Int

    @Query(
        "UPDATE photos SET derivativeRelativePath = NULL, processingStatus = 'SOURCE_SAVED' " +
            "WHERE reportId = :reportId AND deleteState = 'ACTIVE'",
    )
    suspend fun invalidateDerivatives(reportId: String): Int

    @Query(
        "UPDATE photos SET derivativeRelativePath = :relativePath, processingStatus = 'DERIVATIVE_READY' " +
            "WHERE reportId = :reportId AND id = :photoId AND deleteState = 'ACTIVE'",
    )
    suspend fun saveDerivative(reportId: String, photoId: String, relativePath: String): Int

    @Query(
        "UPDATE photos SET derivativeRelativePath = :relativePath, processingStatus = 'DERIVATIVE_READY' " +
            "WHERE reportId = :reportId AND id = :photoId AND deleteState = 'ACTIVE' AND EXISTS (" +
            "SELECT 1 FROM reports WHERE id = :reportId AND deleteState = 'ACTIVE' " +
            "AND photoWatermarkConfigJson = :configJson AND allowDeviceGps = :allowDeviceGps " +
            "AND readExifGps = :readExifGps AND watermarkGps = :watermarkGps)",
    )
    suspend fun saveDerivativeIfSettingsMatch(
        reportId: String,
        photoId: String,
        relativePath: String,
        configJson: String,
        allowDeviceGps: Boolean,
        readExifGps: Boolean,
        watermarkGps: Boolean,
    ): Int

    @Query("UPDATE photos SET sortOrder = -sortOrder - 1 WHERE reportId = :reportId AND deleteState = 'ACTIVE'")
    suspend fun stageManualOrder(reportId: String): Int

    @Query("UPDATE photos SET sortOrder = :sortOrder WHERE reportId = :reportId AND id = :photoId AND deleteState = 'ACTIVE'")
    suspend fun updateSortOrder(reportId: String, photoId: String, sortOrder: Int): Int
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(photo: PhotoEntity): Long

    @Query("SELECT * FROM photos WHERE reportId = :reportId AND deleteState = 'ACTIVE' ORDER BY sortOrder DESC LIMIT 1")
    suspend fun latestForReport(reportId: String): PhotoEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEvidence(evidence: PhotoEvidenceEntity): Long

    @Query("SELECT * FROM photo_evidence WHERE photoId = :photoId LIMIT 1")
    suspend fun evidenceForPhoto(photoId: String): PhotoEvidenceEntity?

    @Query("SELECT * FROM photo_evidence WHERE reportId = :reportId")
    suspend fun evidenceForReport(reportId: String): List<PhotoEvidenceEntity>

    @Query(
        "SELECT * FROM photo_evidence WHERE state = 'PENDING' ORDER BY createdAtEpochMs ASC LIMIT :limit",
    )
    suspend fun pendingEvidence(limit: Int): List<PhotoEvidenceEntity>

    @Query(
        "UPDATE photo_evidence SET state = 'SEALED', derivativeRelativePath = :derivativeRelativePath, " +
            "derivativeSha256 = :derivativeSha256, derivativeBytes = :derivativeBytes, " +
            "signerFingerprint = :signerFingerprint, publicKeyBase64 = :publicKeyBase64, " +
            "signatureBase64 = :signatureBase64, errorMessage = NULL, updatedAtEpochMs = :updatedAtEpochMs " +
            "WHERE photoId = :photoId AND state != 'SEALED'",
    )
    suspend fun markEvidenceSealed(
        photoId: String,
        derivativeRelativePath: String,
        derivativeSha256: String,
        derivativeBytes: Long,
        signerFingerprint: String,
        publicKeyBase64: String,
        signatureBase64: String,
        updatedAtEpochMs: Long,
    ): Int

    @Query(
        "UPDATE photo_evidence SET state = :state, errorMessage = :errorMessage, updatedAtEpochMs = :updatedAtEpochMs " +
            "WHERE photoId = :photoId AND state != 'SEALED'",
    )
    suspend fun updateEvidenceState(photoId: String, state: String, errorMessage: String?, updatedAtEpochMs: Long): Int
}
internal class PhotoRepository(
    private val database: ReportDatabase,
    private val filesDir: File,
    private val photoDao: PhotoDao = database.photoDao(),
    private val hasFineLocationPermission: () -> Boolean = { false },
    private val templateStore: TemplateDocumentStore? = null,
) {
    private val sealScope = kotlinx.coroutines.CoroutineScope(
        kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.IO,
    )
    // Single-flight guard: concurrent seal attempts for the same photo (auto-launch,
    // pending sweep, manual retry, worker) must never race on the same derivative
    // file or DB row. The latecomer returns immediately; the owner finishes the job.
    private val sealsInFlight = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

suspend fun photoCategoryOptionsForReport(reportId: String): List<TemplatePhotoCategory> = withContext(Dispatchers.IO) {
        require(SAFE_REPORT_ID.matches(reportId)) { "ID laporan tidak valid." }
        val report = database.reportDao().byId(reportId)
            ?: throw IllegalArgumentException("Laporan tidak ditemukan.")
        require(report.deleteState == "ACTIVE") { "Laporan tidak dapat diubah." }
        resolvePhotoCategoryOptions(report)
    }

    suspend fun photoCategoryIdsForReport(reportId: String): List<String> =
        photoCategoryOptionsForReport(reportId).map(TemplatePhotoCategory::categoryId)

    private fun resolvePhotoCategoryIds(report: ReportEntity): List<String> =
        resolvePhotoCategoryOptions(report).map(TemplatePhotoCategory::categoryId)

    private fun resolvePhotoCategoryOptions(report: ReportEntity): List<TemplatePhotoCategory> {
        val builtInTemplate = BuiltInTemplates.resolve(
            report.templateId,
            report.templateContentRevision,
            report.templateDefinitionSha256,
        )
        if (builtInTemplate != null) {
            return PhotoFlowCategories.options(emptyList())
                .filter { it.categoryId in builtInTemplate.photoCategoryIds }
        }
        if (report.templateId.startsWith("builtin.")) {
            throw IllegalArgumentException("Versi template laporan tidak tersedia.")
        }

        val revision = templateStore?.loadPinnedRevision(
            report.templateId,
            report.templateContentRevision,
            report.templateSchemaVersion,
            report.templateDefinitionSha256,
        ) ?: throw IllegalArgumentException("Versi template laporan tidak tersedia.")
        if (revision.metadata.name != report.templateName) {
            throw IllegalArgumentException("Versi template laporan tidak tersedia.")
        }
        val customCategories = revision.document.photoCategories
        require(PhotoFlowCategories.isValidCustom(customCategories)) {
            "Kategori foto tidak tersedia pada template laporan."
        }
        val mappedCategories = revision.document.photoFlowMappings.map { it.categoryId }.distinct()
        val categoryOptions = PhotoFlowCategories.options(customCategories)
        val optionsById = categoryOptions.associateBy(TemplatePhotoCategory::categoryId)
        require(mappedCategories.all(optionsById::containsKey)) {
            "Kategori tidak tersedia pada template laporan."
        }
        return if (mappedCategories.isEmpty() || "ALL" in mappedCategories) {
            categoryOptions
        } else {
            val selectedIds = (mappedCategories + customCategories.map(TemplatePhotoCategory::categoryId)).distinct()
            selectedIds.map { id ->
                optionsById[id] ?: throw IllegalArgumentException("Kategori tidak tersedia pada template laporan.")
            }
        }
    }
    private val captureDirectory: File
        get() = File(filesDir, "camera-capture-pending")

    private val importPendingDirectory: File
        get() = File(filesDir, "picker-import-pending")

    fun createCaptureTempFile(): File {
        if (!captureDirectory.isDirectory && !captureDirectory.mkdirs()) {
            throw IOException("Folder foto sementara tidak dapat dibuat.")
        }
        deleteStaleCaptureTemps(System.currentTimeMillis())
        return File.createTempFile("capture-", ".jpg", captureDirectory)
    }

    fun deleteCaptureTempFile(file: File): Boolean = try {
        val canonicalFile = file.canonicalFile
        if (canonicalFile.parentFile != captureDirectory.canonicalFile ||
            !canonicalFile.name.startsWith("capture-") ||
            !canonicalFile.name.endsWith(".jpg")
        ) {
            false
        } else {
            !canonicalFile.exists() || canonicalFile.delete()
        }
    } catch (_: IOException) {
        false
    } catch (_: SecurityException) {
        false
    }

    private fun deleteStaleCaptureTemps(nowEpochMs: Long) {
        val staleBefore = nowEpochMs - CAPTURE_TEMP_STALE_AFTER_MS
        captureDirectory.listFiles()
            ?.filter { it.isFile && it.name.startsWith("capture-") && it.extension == "jpg" }
            ?.filter { it.lastModified() < staleBefore }
            ?.forEach { it.delete() }
    }

    suspend fun importPickedPhoto(
        reportId: String,
        uri: Uri,
        contentResolver: ContentResolver,
    ): PhotoCommitResult = withContext(Dispatchers.IO) {
        if (!SAFE_REPORT_ID.matches(reportId)) {
            throw PhotoImportException(PhotoImportIssue.REPORT_UNAVAILABLE)
        }
        if (!importPendingDirectory.isDirectory && !importPendingDirectory.mkdirs()) {
            throw PhotoImportException(PhotoImportIssue.STORAGE_UNAVAILABLE)
        }
        val staged = try {
            File.createTempFile("picker-import-", ".part", importPendingDirectory)
        } catch (failure: IOException) {
            throw PhotoImportException(PhotoImportIssue.STORAGE_UNAVAILABLE, failure)
        }
        try {
            copyPickedBytes(contentResolver, uri, staged)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(staged.absolutePath, bounds)
            val mimeType = bounds.outMimeType?.lowercase(Locale.ROOT)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0 ||
                mimeType == null || !mimeType.startsWith("image/")
            ) {
                throw PhotoImportException(PhotoImportIssue.INVALID_IMAGE)
            }
            val exif = try {
                ExifInterface(staged.absolutePath)
            } catch (_: IOException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
            val orientationDegrees = exif?.rotationDegrees ?: 0
            if (orientationDegrees !in setOf(0, 90, 180, 270)) {
                throw PhotoImportException(PhotoImportIssue.INVALID_IMAGE)
            }
            val readExifGps = database.reportDao().byId(reportId)?.readExifGps == true
            val exifLocation = if (readExifGps) readExifGps(exif) else null
            commitStagedSource(
                reportId = reportId,
                stagedFile = staged,
                allowedDirectory = importPendingDirectory,
                sourceKind = "PICKER_IMPORT",
                mimeType = mimeType,
                pixelWidth = bounds.outWidth,
                pixelHeight = bounds.outHeight,
                captureTimeUtcEpochMs = exif?.let(::readExifCaptureTime),
                orientationDegrees = orientationDegrees,
                candidateLocation = exifLocation,
            )
        } catch (failure: PhotoImportException) {
            throw failure
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: MissingPhotoReportException) {
            throw PhotoImportException(PhotoImportIssue.REPORT_UNAVAILABLE, failure)
        } catch (failure: IOException) {
            throw PhotoImportException(PhotoImportIssue.STORAGE_UNAVAILABLE, failure)
        } finally {
            staged.delete()
        }
    }

    private fun readExifGps(exif: ExifInterface?): PhotoLocation? {
        val coordinates = try {
            exif?.latLong
        } catch (_: Exception) {
            null
        } ?: return null
        if (coordinates.size < 2) return null
        val latitude = coordinates[0]
        val longitude = coordinates[1]
        if (!latitude.isFinite() || latitude !in -90.0..90.0 ||
            !longitude.isFinite() || longitude !in -180.0..180.0
        ) {
            return null
        }
        return PhotoLocation(latitude, longitude, PhotoLocationSource.EXIF)
    }

    private suspend fun copyPickedBytes(
        contentResolver: ContentResolver,
        uri: Uri,
        staged: File,
    ) {
        val input = try {
            contentResolver.openInputStream(uri)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            throw PhotoImportException(PhotoImportIssue.SOURCE_UNAVAILABLE)
        } ?: throw PhotoImportException(PhotoImportIssue.SOURCE_UNAVAILABLE)

        input.use { source ->
            FileOutputStream(staged).use { output ->
                val buffer = ByteArray(64 * 1024)
                var copied = 0L
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = try {
                        source.read(buffer)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        throw PhotoImportException(PhotoImportIssue.SOURCE_UNAVAILABLE)
                    }
                    if (count < 0) break
                    try {
                        output.write(buffer, 0, count)
                    } catch (failure: IOException) {
                        throw PhotoImportException(PhotoImportIssue.STORAGE_UNAVAILABLE, failure)
                    }
                    copied += count
                }
                if (copied == 0L) throw PhotoImportException(PhotoImportIssue.INVALID_IMAGE)
                try {
                    output.fd.sync()
                } catch (failure: IOException) {
                    throw PhotoImportException(PhotoImportIssue.STORAGE_UNAVAILABLE, failure)
                }
            }
        }
    }

    suspend fun commitCapturedFile(
        reportId: String,
        temporaryFile: File,
        captureTimeUtcEpochMs: Long,
        deviceLocation: PhotoLocation? = null,
        categoryId: String? = null,
        frozenWatermarkConfig: ReportPhotoWatermarkConfigV1? = null,
        frozenWatermarkLines: List<String>? = null,
    ): PhotoCommitResult = withContext(Dispatchers.IO) {
        val original = temporaryFile.canonicalFile
        if (original.parentFile != captureDirectory.canonicalFile || !original.isFile || original.length() < 3) {
            throw IOException("Foto sementara tidak tersedia atau tidak valid.")
        }
        FileInputStream(original).use { input ->
            val signature = ByteArray(3)
            if (input.read(signature) != signature.size ||
                signature[0] != 0xff.toByte() || signature[1] != 0xd8.toByte() || signature[2] != 0xff.toByte()
            ) {
                throw IOException("Foto kamera bukan JPEG yang valid.")
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(original.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) throw IOException("Dimensi foto tidak dapat dibaca.")
        val orientationDegrees = try {
            ExifInterface(original.absolutePath).rotationDegrees
        } catch (_: Exception) {
            0
        }
        if (orientationDegrees !in setOf(0, 90, 180, 270)) {
            throw IOException("Orientasi foto tidak valid.")
        }
        commitStagedSource(
            reportId = reportId,
            stagedFile = original,
            allowedDirectory = captureDirectory,
            sourceKind = "CAMERA",
            mimeType = "image/jpeg",
            pixelWidth = bounds.outWidth,
            pixelHeight = bounds.outHeight,
            captureTimeUtcEpochMs = captureTimeUtcEpochMs,
            orientationDegrees = orientationDegrees,
            candidateLocation = deviceLocation,
            categoryId = categoryId,
            frozenWatermarkConfig = frozenWatermarkConfig,
            frozenWatermarkLines = frozenWatermarkLines,
        )
    }

    private suspend fun commitStagedSource(
        reportId: String,
        stagedFile: File,
        allowedDirectory: File,
        sourceKind: String,
        mimeType: String,
        pixelWidth: Int,
        pixelHeight: Int,
        captureTimeUtcEpochMs: Long?,
        orientationDegrees: Int,
        candidateLocation: PhotoLocation?,
        categoryId: String? = null,
        frozenWatermarkConfig: ReportPhotoWatermarkConfigV1? = null,
        frozenWatermarkLines: List<String>? = null,
    ): PhotoCommitResult {
        if (!SAFE_REPORT_ID.matches(reportId)) throw IOException("ID laporan tidak valid.")
        val allowed = allowedDirectory.canonicalFile
        val original = stagedFile.canonicalFile
        if (original.parentFile != allowed || !original.isFile || original.length() < 3) {
            throw IOException("Foto sementara tidak tersedia atau tidak valid.")
        }
        val photoId = UUID.randomUUID().toString()
        val extension = extensionForMimeType(mimeType)
        val relativePath = "photos/$reportId/$photoId.$extension"
        val destination = File(filesDir, relativePath).canonicalFile
        val privateRoot = filesDir.canonicalFile
        if (!destination.path.startsWith(privateRoot.path + File.separator)) {
            throw IOException("Path foto berada di luar penyimpanan privat.")
        }
        if (!destination.parentFile!!.isDirectory && !destination.parentFile!!.mkdirs()) {
            throw IOException("Folder laporan tidak dapat dibuat.")
        }
        val sourceHash = sha256(original)
        val byteSize = original.length()
        currentCoroutineContext().ensureActive()
        if (!original.renameTo(destination)) throw IOException("Foto asli tidak dapat disimpan.")

        var committed = false
        var committedResult: PhotoCommitResult? = null
        try {
            withContext(NonCancellable) {
                database.withTransaction {
                    val report = database.reportDao().byId(reportId)
                    if (report == null || report.deleteState != "ACTIVE") {
                        throw MissingPhotoReportException()
                    }
                    val allowedCategoryIds = resolvePhotoCategoryIds(report)
                    require(
                        categoryId == null || categoryId == "ALL" || categoryId in allowedCategoryIds,
                    ) { "Kategori tidak tersedia pada template laporan." }
                    val duplicate = photoDao.hasSourceHash(reportId, sourceHash)
                    val location = when (candidateLocation?.source) {
                        PhotoLocationSource.DEVICE -> candidateLocation.takeIf {
                            report.allowDeviceGps && hasFineLocationPermission()
                        }
                        PhotoLocationSource.EXIF -> candidateLocation.takeIf { report.readExifGps }
                        null -> null
                    }
                    val photo = PhotoEntity(
                        id = photoId,
                        reportId = reportId,
                        sourceRelativePath = relativePath,
                        sourceKind = sourceKind,
                        sourceSha256 = sourceHash,
                        mimeType = mimeType,
                        byteSize = byteSize,
                        pixelWidth = pixelWidth,
                        pixelHeight = pixelHeight,
                        captureTimeUtcEpochMs = captureTimeUtcEpochMs,
                        importedAtEpochMs = System.currentTimeMillis(),
                        orientationDegrees = orientationDegrees,
                        sortOrder = photoDao.nextSortOrder(reportId),
                        processingStatus = "SOURCE_SAVED",
                        latitude = location?.latitude,
                        longitude = location?.longitude,
                        locationAccuracyMeters = location?.accuracyMeters,
                        locationCapturedAtEpochMs = location?.capturedAtEpochMs,
                        locationSource = location?.source?.name,
                        categoryId = categoryId?.takeIf { it != "ALL" },
                    )
                    photoDao.insert(photo)
                    // C03: freeze the watermark snapshot and persist a PENDING evidence
                    // record in the same transaction as the photo row. The derivative
                    // and signature are produced right after commit (see sealEvidence).
                    val frozenConfig = frozenWatermarkConfig
                        ?: ReportPhotoWatermarkConfigJson.decode(report.photoWatermarkConfigJson)
                    val frozenLines = frozenWatermarkLines ?: watermarkLines(report, photo, frozenConfig)
                    photoDao.insertEvidence(
                        PhotoEvidenceEntity(
                            photoId = photo.id,
                            evidenceId = java.util.UUID.randomUUID().toString(),
                            reportId = reportId,
                            formatVersion = PhotoEvidenceSeal.FORMAT_VERSION,
                            origin = if (sourceKind == "CAMERA") "CAMERA" else "IMPORT",
                            state = "PENDING",
                            captureTimeUtcEpochMs = captureTimeUtcEpochMs,
                            timestampSource = when {
                                sourceKind == "CAMERA" -> "DEVICE"
                                captureTimeUtcEpochMs != null -> "EXIF"
                                else -> "IMPORT"
                            },
                            timezoneOffsetMinutes = java.util.TimeZone.getDefault()
                                .getOffset(photo.importedAtEpochMs) / 60_000,
                            importedAtEpochMs = photo.importedAtEpochMs,
                            orientationDegrees = photo.orientationDegrees,
                            sourceSha256 = sourceHash,
                            sourceBytes = byteSize,
                            sourceMime = mimeType,
                            derivativeRelativePath = null,
                            derivativeSha256 = null,
                            derivativeBytes = null,
                            watermarkConfigJson = frozenWatermarkConfig?.let {
                                ReportPhotoWatermarkConfigJson.encode(it)
                            } ?: report.photoWatermarkConfigJson,
                            watermarkLinesJson = encodeWatermarkLines(frozenLines),
                            locationLatitude = location?.latitude,
                            locationLongitude = location?.longitude,
                            locationAccuracyMeters = location?.accuracyMeters,
                            locationSource = location?.source?.name,
                            signerFingerprint = null,
                            publicKeyBase64 = null,
                            signatureBase64 = null,
                            errorMessage = null,
                            createdAtEpochMs = photo.importedAtEpochMs,
                            updatedAtEpochMs = photo.importedAtEpochMs,
                        ),
                    )
                    check(database.reportDao().recordPhotoMutation(reportId, photo.importedAtEpochMs, null) == 1) {
                        "Laporan tidak tersedia untuk menyimpan foto."
                    }
                    PhotoCommitResult(photo, duplicate).also { committedResult = it }
                }
                committed = true
            }
        } catch (failure: Throwable) {
            if (!committed && !destination.renameTo(original)) destination.delete()
            throw failure
        }
        val result = requireNotNull(committedResult)
        sealScope.launch { sealEvidence(result.photo.id) }
        return result
    }

    // ---- Capture evidence (OpenSpec C03): pending -> sealed/failed, retryable. ----

    internal suspend fun evidenceForPhoto(photoId: String): PhotoEvidenceEntity? =
        withContext(Dispatchers.IO) { photoDao.evidenceForPhoto(photoId) }

    internal suspend fun evidenceStatesForReport(reportId: String): Map<String, String> =
        withContext(Dispatchers.IO) {
            photoDao.evidenceForReport(reportId).associate { it.photoId to it.state }
        }

    /**
     * A sealed derivative may be served only while the frozen watermark
     * context still matches the report's current settings. After a settings
     * change (e.g. GPS revocation) the sealed bytes are stale for display
     * and export, so callers fall back to source + current lines.
     */
    private fun evidenceMatchesCurrentSettings(
        report: ReportEntity,
        photo: PhotoEntity,
        evidence: PhotoEvidenceEntity,
    ): Boolean = runCatching {
        val currentConfig = ReportPhotoWatermarkConfigJson.decode(report.photoWatermarkConfigJson)
        val frozenConfig = ReportPhotoWatermarkConfigJson.decode(evidence.watermarkConfigJson)
        frozenConfig == currentConfig &&
            decodeWatermarkLines(evidence.watermarkLinesJson) ==
            watermarkLines(report, photo, currentConfig)
    }.getOrDefault(false)

    private fun reportSettingsFingerprint(report: ReportEntity): String =
        report.photoWatermarkConfigJson + "|" + report.allowDeviceGps + "|" +
            report.readExifGps + "|" + report.watermarkGps

    suspend fun frozenWatermarkLinesForReport(reportId: String): Map<String, List<String>> =
        withContext(Dispatchers.IO) {
            val report = database.reportDao().byId(reportId) ?: return@withContext emptyMap()
            val photosById = photoDao.photosForReport(reportId).associateBy { it.id }
            val currentConfig = ReportPhotoWatermarkConfigJson.decode(report.photoWatermarkConfigJson)
            photoDao.evidenceForReport(reportId)
                .filter { it.watermarkLinesJson.isNotEmpty() }
                .associate { evidence ->
                    val photo = photosById[evidence.photoId]
                    val lines = if (photo != null && evidenceMatchesCurrentSettings(report, photo, evidence)) {
                        decodeWatermarkLines(evidence.watermarkLinesJson)
                    } else if (photo != null) {
                        watermarkLines(report, photo, currentConfig)
                    } else {
                        decodeWatermarkLines(evidence.watermarkLinesJson)
                    }
                    evidence.photoId to lines
                }
        }

    suspend fun preStampedPhotoIdsForReport(reportId: String): Set<String> =
        withContext(Dispatchers.IO) {
            val report = database.reportDao().byId(reportId) ?: return@withContext emptySet()
            val photosById = photoDao.photosForReport(reportId).associateBy { it.id }
            photoDao.evidenceForReport(reportId)
                .filter { it.state == "SEALED" }
                .filter { evidence ->
                    photosById[evidence.photoId]?.let { photo ->
                        evidenceMatchesCurrentSettings(report, photo, evidence)
                    } == true
                }
                .map { it.photoId }
                .toSet()
        }

    suspend fun sealPendingEvidence(limit: Int = 20) = withContext(Dispatchers.IO) {
        photoDao.pendingEvidence(limit).forEach { sealEvidence(it.photoId) }
    }

    suspend fun retryEvidenceSeal(photoId: String) = withContext(Dispatchers.IO) {
        val evidence = photoDao.evidenceForPhoto(photoId) ?: return@withContext
        if (evidence.state == "SEALED") return@withContext
        photoDao.updateEvidenceState(photoId, "PENDING", null, System.currentTimeMillis())
        sealEvidence(photoId)
    }

    suspend fun sealEvidence(photoId: String) {
        if (!sealsInFlight.add(photoId)) return
        try {
            sealEvidenceInternal(photoId)
        } finally {
            sealsInFlight.remove(photoId)
        }
    }

    private suspend fun sealEvidenceInternal(photoId: String) = withContext(Dispatchers.IO) {
        val evidence = photoDao.evidenceForPhoto(photoId) ?: return@withContext
        if (evidence.state == "SEALED") return@withContext
        try {
            val photo = photoDao.photoForReport(evidence.reportId, photoId)
                ?: throw IOException("Foto tidak ditemukan untuk disegel.")
            val report = database.reportDao().byId(evidence.reportId)
                ?.takeIf { it.deleteState == "ACTIVE" }
                ?: throw IOException("Laporan tidak tersedia untuk menyegel foto.")
            // Verify the exact source bytes before decoding anything (R16).
            val source = resolvePrivatePath(photo.sourceRelativePath)
            if (!source.isFile || source.length() != evidence.sourceBytes ||
                sha256(source) != evidence.sourceSha256
            ) {
                throw IOException("File asli berubah sejak foto disimpan; segel dibatalkan.")
            }
            val config = ReportPhotoWatermarkConfigJson.decode(evidence.watermarkConfigJson)
            val lines = decodeWatermarkLines(evidence.watermarkLinesJson)
            val relativePath = "photo-evidence-derivatives/$photoId.jpg"
            val destination = resolvePrivatePath(relativePath)
            if (!writeWatermarkDerivative(photo, lines, destination, config.style)) {
                throw IOException("Turunan watermark gagal dibuat.")
            }
            val derivativeSha256 = sha256(destination)
            val derivativeBytes = destination.length()
            val freshReport = database.reportDao().byId(photo.reportId)
            if (freshReport == null ||
                !evidenceMatchesCurrentSettings(freshReport, photo, evidence)
            ) {
                // Settings changed while sealing; the just-written derivative
                // reflects revoked/stale context. Drop it and stay pending so
                // no resurrected derivative is linked after invalidation.
                destination.delete()
                return@withContext
            }
            val signer = PhotoSealKey.signingKey()
            val fingerprint = PhotoSeal.fingerprint(signer.public)
            val fields = evidenceFields(evidence, derivativeSha256, derivativeBytes, fingerprint)
            val canonical = PhotoEvidenceSeal.canonicalBytes(fields)
            val signature = PhotoEvidenceSeal.sign(signer.private, canonical)
            val selfCheck = PhotoEvidenceSeal.verify(
                fields, signature, signer.public.encoded,
                evidence.sourceSha256, derivativeSha256, setOf(fingerprint),
            )
            check(selfCheck.status == PhotoEvidenceSeal.Status.INTACT_TRUSTED) {
                "Verifikasi segel mandiri gagal."
            }
            val updated = photoDao.markEvidenceSealed(
                photoId = photoId,
                derivativeRelativePath = relativePath,
                derivativeSha256 = derivativeSha256,
                derivativeBytes = derivativeBytes,
                signerFingerprint = fingerprint,
                publicKeyBase64 = android.util.Base64.encodeToString(signer.public.encoded, android.util.Base64.NO_WRAP),
                signatureBase64 = android.util.Base64.encodeToString(signature, android.util.Base64.NO_WRAP),
                updatedAtEpochMs = System.currentTimeMillis(),
            )
            if (updated != 1) {
                // Another worker may have sealed first (single-flight makes this a
                // deletion race): never delete a derivative another job owns. Only
                // clean up when the evidence row itself is gone (photo deleted).
                if (photoDao.evidenceForPhoto(photoId) == null) {
                    destination.delete()
                    throw IOException("Segel tidak dapat disimpan; foto mungkin telah dihapus.")
                }
            }
            if (updated == 1) {
                // Link atomically only if report settings still match the
                // freshly verified context; a concurrent revocation wins and
                // the seal stays pending instead of resurrecting a derivative.
                val linked = photoDao.saveDerivativeIfSettingsMatch(
                    photo.reportId,
                    photoId,
                    relativePath,
                    freshReport.photoWatermarkConfigJson,
                    freshReport.allowDeviceGps,
                    freshReport.readExifGps,
                    freshReport.watermarkGps,
                )
                if (linked != 1) {
                    destination.delete()
                    photoDao.updateEvidenceState(
                        photoId, "PENDING", null, System.currentTimeMillis(),
                    )
                    return@withContext
                }
                // Drop any plain thumbnail derivative superseded by the sealed
                // one (snapshot path and the deterministic plain path).
                photo.derivativeRelativePath
                    ?.takeIf { it != relativePath && it.startsWith("photo-derivatives/") }
                    ?.let(::deleteDerivative)
                val plainPath = derivativeRelativePath(photo.reportId, photo, lines, config.style)
                if (plainPath != relativePath) deleteDerivative(plainPath)
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            runCatching {
                photoDao.updateEvidenceState(
                    photoId, "FAILED", failure.message?.take(300), System.currentTimeMillis(),
                )
            }
        }
    }

    /**
     * Recomputes both asset hashes and re-verifies the signature. Returns null when
     * the photo has no evidence record at all (legacy/unsealed).
     */
    suspend fun verifyEvidence(
        photoId: String,
        trustedFingerprints: Set<String> = emptySet(),
    ): PhotoEvidenceSeal.Verification? = withContext(Dispatchers.IO) {
        val evidence = photoDao.evidenceForPhoto(photoId) ?: return@withContext null
        val malformed = PhotoEvidenceSeal.Verification(PhotoEvidenceSeal.Status.MALFORMED)
        val signatureB64 = evidence.signatureBase64 ?: return@withContext malformed
        val publicKeyB64 = evidence.publicKeyBase64 ?: return@withContext malformed
        val derivativeSha = evidence.derivativeSha256 ?: return@withContext malformed
        val derivativeBytes = evidence.derivativeBytes ?: return@withContext malformed
        val fingerprint = evidence.signerFingerprint ?: return@withContext malformed
        val derivativePath = evidence.derivativeRelativePath ?: return@withContext malformed
        if (evidence.state != "SEALED") return@withContext malformed
        val photo = photoDao.photoForReport(evidence.reportId, photoId) ?: return@withContext malformed
        val source = resolvePrivatePath(photo.sourceRelativePath)
        if (!source.isFile) {
            return@withContext PhotoEvidenceSeal.Verification(PhotoEvidenceSeal.Status.SOURCE_MISMATCH)
        }
        val derivative = resolvePrivatePath(derivativePath)
        if (!derivative.isFile) {
            return@withContext PhotoEvidenceSeal.Verification(PhotoEvidenceSeal.Status.DERIVATIVE_MISMATCH)
        }
        val signature = try {
            android.util.Base64.decode(signatureB64, android.util.Base64.NO_WRAP)
        } catch (_: IllegalArgumentException) {
            return@withContext malformed
        }
        val publicKey = try {
            android.util.Base64.decode(publicKeyB64, android.util.Base64.NO_WRAP)
        } catch (_: IllegalArgumentException) {
            return@withContext malformed
        }
        PhotoEvidenceSeal.verify(
            evidenceFields(evidence, derivativeSha, derivativeBytes, fingerprint),
            signature, publicKey, sha256(source), sha256(derivative), trustedFingerprints,
        )
    }

    private fun evidenceFields(
        evidence: PhotoEvidenceEntity,
        derivativeSha256: String,
        derivativeBytes: Long,
        signerFingerprint: String,
    ) = PhotoEvidenceSeal.Fields(
        evidenceId = evidence.evidenceId,
        photoId = evidence.photoId,
        reportId = evidence.reportId,
        origin = evidence.origin,
        captureTimeUtcEpochMs = evidence.captureTimeUtcEpochMs,
        timestampSource = evidence.timestampSource,
        timezoneOffsetMinutes = evidence.timezoneOffsetMinutes,
        importedAtEpochMs = evidence.importedAtEpochMs,
        orientationDegrees = evidence.orientationDegrees,
        sourceSha256 = evidence.sourceSha256,
        sourceBytes = evidence.sourceBytes,
        sourceMime = evidence.sourceMime,
        derivativeSha256 = derivativeSha256,
        derivativeBytes = derivativeBytes,
        watermarkConfigSha256 = sha256(evidence.watermarkConfigJson.toByteArray(Charsets.UTF_8)),
        locationLatitude = evidence.locationLatitude,
        locationLongitude = evidence.locationLongitude,
        locationAccuracyMeters = evidence.locationAccuracyMeters,
        locationSource = evidence.locationSource,
        signerFingerprint = signerFingerprint,
    )

    private fun encodeWatermarkLines(lines: List<String>): String = buildString {
        append('[')
        lines.forEachIndexed { index, line ->
            if (index > 0) append(',')
            append('"')
            for (c in line) {
                when (c) {
                    '"' -> append("\\\"")
                    '\\' -> append("\\\\")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> append(c)
                }
            }
            append('"')
        }
        append(']')
    }

    private fun decodeWatermarkLines(json: String): List<String> {
        val result = mutableListOf<String>()
        var i = 0
        while (i < json.length) {
            if (json[i] == '"') {
                val sb = StringBuilder()
                i++
                while (i < json.length && json[i] != '"') {
                    if (json[i] == '\\' && i + 1 < json.length) {
                        i++
                        sb.append(
                            when (json[i]) {
                                'n' -> '\n'
                                'r' -> '\r'
                                't' -> '\t'
                                else -> json[i]
                            },
                        )
                    } else {
                        sb.append(json[i])
                    }
                    i++
                }
                result += sb.toString()
            }
            i++
        }
        return result
    }

    private fun readExifCaptureTime(exif: ExifInterface): Long? {
        val value = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL) ?: return null
        val offset = exif.getAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL)
        val timeZone = if (offset != null && offset.matches(Regex("[+-]\\d{2}:\\d{2}"))) {
            TimeZone.getTimeZone("GMT$offset")
        } else {
            TimeZone.getDefault()
        }
        val parser = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.ROOT).apply {
            isLenient = false
            this.timeZone = timeZone
        }
        val position = ParsePosition(0)
        val parsed = parser.parse(value, position) ?: return null
        return parsed.time.takeIf { position.index == value.length }
    }

    private fun extensionForMimeType(mimeType: String): String = when (mimeType) {
        "image/jpeg" -> "jpg"
        "image/png" -> "png"
        "image/webp" -> "webp"
        "image/heic", "image/heif" -> "heic"
        "image/avif" -> "avif"
        else -> "img"
    }

    private class MissingPhotoReportException : IOException("Laporan aktif tidak tersedia.")

    suspend fun photosForReport(reportId: String): List<PhotoEntity> = withContext(Dispatchers.IO) {
        val report = database.reportDao().byId(reportId)
            ?: return@withContext emptyList()
        if (report.deleteState != "ACTIVE") return@withContext emptyList()
        PhotoOrdering.ordered(
            photoDao.photosForReport(reportId),
            PhotoOrderMode.fromStored(report.photoOrderMode),
        )
    }
    suspend fun photosPendingDeletion(reportId: String): List<PhotoEntity> = withContext(Dispatchers.IO) {
        val report = database.reportDao().byId(reportId)
            ?: return@withContext emptyList()
        if (report.deleteState != "ACTIVE") return@withContext emptyList()
        photoDao.photosPendingDeletion(reportId).sortedBy(PhotoEntity::sortOrder)
    }

    suspend fun reorderPhotos(reportId: String, orderedPhotoIds: List<String>) = withContext(Dispatchers.IO) {
        require(SAFE_REPORT_ID.matches(reportId)) { "ID laporan tidak valid." }
        database.withTransaction {
            val report = database.reportDao().byId(reportId)
                ?: throw IllegalArgumentException("Laporan tidak ditemukan.")
            require(report.deleteState == "ACTIVE") { "Laporan tidak dapat diubah." }
            val existingIds = photoDao.photosForReport(reportId).mapTo(HashSet()) { it.id }
            val requestedIds = orderedPhotoIds.toHashSet()
            require(orderedPhotoIds.size == requestedIds.size && requestedIds == existingIds) {
                "Urutan harus memuat setiap foto laporan tepat satu kali."
            }
            val staged = photoDao.stageManualOrder(reportId)
            check(staged == existingIds.size) { "Urutan foto tidak dapat disiapkan." }
            orderedPhotoIds.forEachIndexed { index, photoId ->
                check(photoDao.updateSortOrder(reportId, photoId, index) == 1) {
                    "Urutan foto berubah selama penyimpanan."
                }
            }
            check(
                database.reportDao().recordPhotoMutation(
                    reportId,
                    System.currentTimeMillis(),
                    PhotoOrderMode.MANUAL.name,
                ) == 1,
            ) { "Laporan tidak tersedia untuk menyimpan urutan." }
        }
    }

    suspend fun updatePhotoMetadata(
        reportId: String,
        photoId: String,
        categoryId: String?,
        caption: String?,
    ) = withContext(Dispatchers.IO) {
        android.util.Log.d("FotoLaporPhotoMetadata", "repo-start")
        require(SAFE_REPORT_ID.matches(reportId)) { "ID laporan tidak valid." }
        val selectedReport = database.reportDao().byId(reportId)
            ?: throw IllegalArgumentException("Laporan tidak ditemukan.")
        require(selectedReport.deleteState == "ACTIVE") { "Laporan tidak dapat diubah." }
        android.util.Log.d("FotoLaporPhotoMetadata", "repo-report-loaded")
        val allowedCategoryIds = resolvePhotoCategoryIds(selectedReport)
        android.util.Log.d("FotoLaporPhotoMetadata", "repo-categories-resolved")
        database.withTransaction {
            android.util.Log.d("FotoLaporPhotoMetadata", "repo-transaction-start")
            val report = database.reportDao().byId(reportId)
                ?: throw IllegalArgumentException("Laporan tidak ditemukan.")
            require(report.deleteState == "ACTIVE") { "Laporan tidak dapat diubah." }
            require(
                report.templateId == selectedReport.templateId &&
                    report.templateName == selectedReport.templateName &&
                    report.templateSchemaVersion == selectedReport.templateSchemaVersion &&
                    report.templateContentRevision == selectedReport.templateContentRevision &&
                    report.templateDefinitionSha256 == selectedReport.templateDefinitionSha256,
            ) { "Versi template laporan berubah." }
            require(categoryId == null || categoryId in allowedCategoryIds) {
                "Kategori tidak tersedia pada template laporan."
            }
            val normalizedCaption = caption?.trim()?.takeIf(String::isNotEmpty)
            require(photoDao.updateMetadata(reportId, photoId, categoryId, normalizedCaption) == 1) {
                "Foto tidak ditemukan di laporan."
            }
            android.util.Log.d("FotoLaporPhotoMetadata", "repo-row-updated")
            check(database.reportDao().recordPhotoMutation(reportId, System.currentTimeMillis(), null) == 1) {
                "Laporan tidak tersedia untuk menyimpan catatan foto."
            }
            android.util.Log.d("FotoLaporPhotoMetadata", "repo-mutation-recorded")
        }
        android.util.Log.d("FotoLaporPhotoMetadata", "repo-complete")
    }
    suspend fun pairPhotos(
        reportId: String,
        beforePhotoId: String,
        afterPhotoId: String,
    ): String = withContext(Dispatchers.IO) {
        require(SAFE_REPORT_ID.matches(reportId)) { "ID laporan tidak valid." }
        require(SAFE_REPORT_ID.matches(beforePhotoId) && SAFE_REPORT_ID.matches(afterPhotoId)) {
            "ID foto tidak valid."
        }
        require(beforePhotoId != afterPhotoId) { "Pilih dua foto berbeda." }
        val pairId = java.util.UUID.randomUUID().toString()
        database.withTransaction {
            val report = database.reportDao().byId(reportId)
                ?: throw IllegalArgumentException("Laporan tidak ditemukan.")
            require(report.deleteState == "ACTIVE") { "Laporan tidak dapat diubah." }
            val before = photoDao.photoForReport(reportId, beforePhotoId)
                ?: throw IllegalArgumentException("Foto sebelum tidak ditemukan.")
            val after = photoDao.photoForReport(reportId, afterPhotoId)
                ?: throw IllegalArgumentException("Foto sesudah tidak ditemukan.")
            require(before.categoryId == "BEFORE" && after.categoryId == "AFTER") {
                "Pasangan memerlukan satu foto SEBELUM dan satu foto SESUDAH."
            }
            require(before.pairId == null && after.pairId == null) {
                "Lepaskan pasangan lama sebelum memasangkan ulang."
            }
            require(photoDao.updatePairId(reportId, beforePhotoId, pairId) == 1 &&
                photoDao.updatePairId(reportId, afterPhotoId, pairId) == 1
            ) { "Foto tidak ditemukan di laporan." }
            check(database.reportDao().recordPhotoMutation(reportId, System.currentTimeMillis(), null) == 1) {
                "Laporan tidak tersedia untuk menyimpan pasangan foto."
            }
        }
        pairId
    }

    suspend fun unpairPhotos(reportId: String, photoId: String) = withContext(Dispatchers.IO) {
        require(SAFE_REPORT_ID.matches(reportId)) { "ID laporan tidak valid." }
        require(SAFE_REPORT_ID.matches(photoId)) { "ID foto tidak valid." }
        database.withTransaction {
            val report = database.reportDao().byId(reportId)
                ?: throw IllegalArgumentException("Laporan tidak ditemukan.")
            require(report.deleteState == "ACTIVE") { "Laporan tidak dapat diubah." }
            val photo = photoDao.photoForReport(reportId, photoId)
                ?: throw IllegalArgumentException("Foto tidak ditemukan.")
            val pairId = photo.pairId ?: return@withTransaction
            require(photoDao.clearPairGroup(reportId, pairId) >= 1) { "Pasangan tidak ditemukan." }
            check(database.reportDao().recordPhotoMutation(reportId, System.currentTimeMillis(), null) == 1) {
                "Laporan tidak tersedia untuk menyimpan pasangan foto."
            }
        }
    }

    suspend fun updatePhotoPlacement(
        reportId: String,
        photoId: String,
        placement: PhotoPlacementV1,
    ): Boolean = withContext(Dispatchers.IO) {
        require(SAFE_REPORT_ID.matches(reportId)) { "ID laporan tidak valid." }
        require(SAFE_REPORT_ID.matches(photoId)) { "ID foto tidak valid." }
        val placementJson = PhotoPlacementJson.encode(placement)
        database.withTransaction {
            val report = database.reportDao().byId(reportId)
                ?: throw IllegalArgumentException("Laporan tidak ditemukan.")
            require(report.deleteState == "ACTIVE") { "Laporan tidak dapat diubah." }
            val photo = photoDao.photoForReport(reportId, photoId)
                ?: throw IllegalArgumentException("Foto tidak ditemukan di laporan.")
            val current = PhotoPlacementJson.decode(photo.layoutPlacementJson)
            if (current == placement) {
                false
            } else {
                check(photoDao.updatePlacement(reportId, photoId, placementJson) == 1) {
                    "Posisi foto berubah selama penyimpanan."
                }
                check(
                    database.reportDao().recordPhotoMutation(
                        reportId,
                        System.currentTimeMillis(),
                        null,
                    ) == 1,
                ) { "Laporan tidak tersedia untuk menyimpan posisi foto." }
                true
            }
        }
    }

    suspend fun loadPhotoWatermarkSettings(reportId: String): ReportPhotoWatermarkSettings =
        withContext(Dispatchers.IO) {
            require(SAFE_REPORT_ID.matches(reportId)) { "ID laporan tidak valid." }
            val report = database.reportDao().byId(reportId)
                ?: throw IllegalArgumentException("Laporan tidak ditemukan.")
            require(report.deleteState == "ACTIVE") { "Laporan tidak dapat diubah." }
            val config = ReportPhotoWatermarkConfigJson.decode(report.photoWatermarkConfigJson)
            require(report.photoWatermarkConfigVersion == config.version) {
                "Versi konfigurasi watermark laporan tidak cocok."
            }
            ReportPhotoWatermarkSettings(
                config = config,
                allowDeviceGps = report.allowDeviceGps,
                readExifGps = report.readExifGps,
                watermarkGps = report.watermarkGps,
            )
        }
    suspend fun latestAllowedDeviceLocation(
        reportId: String,
        locationManager: LocationManager,
    ): PhotoLocation? = withContext(Dispatchers.IO) {
        require(SAFE_REPORT_ID.matches(reportId)) { "ID laporan tidak valid." }
        val report = database.reportDao().byId(reportId) ?: return@withContext null
        if (report.deleteState != "ACTIVE" || !report.allowDeviceGps || !hasFineLocationPermission()) {
            return@withContext null
        }
        val location = try {
            locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        } ?: return@withContext null
        val now = System.currentTimeMillis()
        val ageMs = now - location.time
        if (location.time <= 0L || ageMs !in 0L..MAX_DEVICE_LOCATION_AGE_MS ||
            !location.latitude.isFinite() || location.latitude !in -90.0..90.0 ||
            !location.longitude.isFinite() || location.longitude !in -180.0..180.0
        ) {
            return@withContext null
        }
        PhotoLocation(
            latitude = location.latitude,
            longitude = location.longitude,
            source = PhotoLocationSource.DEVICE,
            accuracyMeters = location.accuracy
                .takeIf { location.hasAccuracy() && it.isFinite() && it >= 0f }
                ?.toDouble(),
            capturedAtEpochMs = location.time,
        )
    }

    suspend fun updatePhotoWatermarkSettings(
        reportId: String,
        config: ReportPhotoWatermarkConfigV1,
        allowDeviceGps: Boolean,
        readExifGps: Boolean,
        watermarkGps: Boolean,
    ): Boolean = withContext(Dispatchers.IO) {
        require(SAFE_REPORT_ID.matches(reportId)) { "ID laporan tidak valid." }

        val configJson = ReportPhotoWatermarkConfigJson.encode(config)
        val existing = database.reportDao().byId(reportId)
            ?: throw IllegalArgumentException("Laporan tidak ditemukan.")
        require(existing.deleteState == "ACTIVE") { "Laporan tidak dapat diubah." }
        if (allowDeviceGps && !existing.allowDeviceGps && !hasFineLocationPermission()) {
            throw SecurityException("Izin lokasi akurat belum diberikan.")
        }
        val existingConfig = ReportPhotoWatermarkConfigJson.decode(existing.photoWatermarkConfigJson)
        require(existing.photoWatermarkConfigVersion == existingConfig.version) {
            "Versi konfigurasi watermark laporan tidak cocok."
        }
        if (existingConfig == config &&
            existing.allowDeviceGps == allowDeviceGps &&
            existing.readExifGps == readExifGps &&
            existing.watermarkGps == watermarkGps
        ) {
            return@withContext false
        }

        val gpsConsentChanged = existing.allowDeviceGps != allowDeviceGps ||
            existing.readExifGps != readExifGps || existing.watermarkGps != watermarkGps
        photoDao.photosForReport(reportId)
            .mapNotNull(PhotoEntity::derivativeRelativePath)
            .forEach { path ->
                if (gpsConsentChanged && path.startsWith("photo-evidence-derivatives/")) {
                    val evidenceFile = resolvePrivatePath(path)
                    if (evidenceFile.exists() && !evidenceFile.delete()) {
                        throw IOException("Turunan segel bukti tidak dapat dihapus.")
                    }
                } else {
                    deleteDerivative(path)
                }
            }

        val changed = database.withTransaction {
            val current = database.reportDao().byId(reportId)
                ?: throw IllegalArgumentException("Laporan tidak ditemukan.")
            require(current.deleteState == "ACTIVE") { "Laporan tidak dapat diubah." }
            val currentConfig = ReportPhotoWatermarkConfigJson.decode(current.photoWatermarkConfigJson)
            if (currentConfig == config &&
                current.allowDeviceGps == allowDeviceGps &&
                current.readExifGps == readExifGps &&
                current.watermarkGps == watermarkGps
            ) {
                return@withTransaction false
            }
            if (allowDeviceGps && !current.allowDeviceGps && !hasFineLocationPermission()) {
                throw SecurityException("Izin lokasi akurat belum diberikan.")
            }
            check(
                database.reportDao().updatePhotoWatermarkSettings(
                    id = reportId,
                    configVersion = config.version,
                    configJson = configJson,
                    allowDeviceGps = allowDeviceGps,
                    readExifGps = readExifGps,
                    watermarkGps = watermarkGps,
                    updatedAtEpochMs = System.currentTimeMillis(),
                ) == 1,
            ) { "Pengaturan watermark laporan tidak dapat disimpan." }
            if (current.allowDeviceGps && !allowDeviceGps) {
                photoDao.clearLocationForSource(reportId, PhotoLocationSource.DEVICE.name)
            }
            if (current.readExifGps && !readExifGps) {
                photoDao.clearLocationForSource(reportId, PhotoLocationSource.EXIF.name)
            }
            photoDao.invalidateDerivatives(reportId)
            true
        }
        if (changed && readExifGps) backfillExifGps(reportId)
        changed
    }

    private suspend fun backfillExifGps(reportId: String) {
        for (photo in photoDao.photosForReport(reportId)) {
            currentCoroutineContext().ensureActive()
            if (photo.locationSource != null) continue
            val location = readExifGps(resolvePrivatePath(photo.sourceRelativePath)) ?: continue
            photoDao.updateExifLocation(reportId, photo.id, location.latitude, location.longitude)
        }
    }

    private fun readExifGps(source: File): PhotoLocation? {
        val exif = try {
            ExifInterface(source.absolutePath)
        } catch (_: Exception) {
            return null
        }
        return readExifGps(exif)
    }

    private fun deleteDerivative(relativePath: String) {
        // Settings invalidation may delete sealed derivatives (revocation);
        // cache-cleanup callers guard by prefix before invoking this.
        if (relativePath.startsWith("photo-evidence-derivatives/")) return
        if (!relativePath.startsWith("photo-derivatives/")) {
            throw IOException("Path turunan foto tidak valid.")
        }
        val derivative = resolvePrivatePath(relativePath)
        if (derivative.exists() && !derivative.delete()) {
            throw IOException("Cache watermark foto tidak dapat dihapus.")
        }
    }


    /** Builds a fresh sharing copy without copying EXIF metadata from the original. */
    data class EvidencePackageResult(
        val file: File,
        val pdfSha256: String,
        val signerFingerprint: String,
    )

    /**
     * Builds the detached evidence package (OpenSpec C07 R33/R34): the exact
     * exported PDF plus a signed manifest binding report/template revisions and
     * the ordered per-photo evidence status. Refuses (throws) when any required
     * photo is still pending/failed or fails integrity verification, instead of
     * silently omitting it. Legacy photos are listed as LEGACY, never as sealed.
     */
    suspend fun exportEvidencePackage(
        context: Context,
        reportId: String,
        destination: File,
    ): EvidencePackageResult = withContext(Dispatchers.IO) {
        val reportEntity = database.reportDao().byId(reportId)
            ?.takeIf { it.deleteState == "ACTIVE" }
            ?: throw IOException("Laporan tidak tersedia untuk paket bukti.")
        val report = reportEntity.toDraft()
        val photos = photosForReport(reportId)
        val evidences = photoDao.evidenceForReport(reportId).associateBy { it.photoId }
        for (photo in photos) {
            val evidence = evidences[photo.id]
            if (evidence != null && evidence.state != "SEALED") {
                throw IOException(
                    "Bukti foto ${photo.id.take(8)} belum selesai disegel (${evidence.state}). " +
                        "Segel foto itu dulu sebelum membuat paket bukti.",
                )
            }
            if (evidence != null) {
                val verification = verifyEvidence(photo.id, emptySet())
                if (verification == null ||
                    verification.status !in setOf(
                        PhotoEvidenceSeal.Status.INTACT_TRUSTED,
                        PhotoEvidenceSeal.Status.INTACT_UNKNOWN_SIGNER,
                    )
                ) {
                    throw IOException(
                        "Bukti foto ${photo.id.take(8)} tidak utuh (${verification?.status}). Ekspor paket bukti dibatalkan.",
                    )
                }
            }
        }
        val watermarkSettings = loadPhotoWatermarkSettings(reportId)
        val placements = photos.associate { photo ->
            photo.id to try {
                PhotoPlacementJson.decode(photo.layoutPlacementJson)
            } catch (failure: Exception) {
                throw IOException("Posisi foto tidak valid untuk paket bukti.", failure)
            }
        }
        val customTemplate = if (BuiltInTemplates.all.any { it.id == report.templateId }) {
            null
        } else {
            templateStore?.loadPinnedRevision(
                report.templateId,
                report.templateContentRevision,
                report.templateSchemaVersion,
                report.templateDefinitionSha256,
            ) ?: throw IOException("Revisi template laporan tidak tersedia untuk paket bukti.")
        }
        val reportFieldValues = if (customTemplate == null) {
            emptyMap()
        } else {
            val definitions = customTemplate.document.formFields.associateBy { it.fieldId }
            database.reportDao().fieldValues(reportId).associate { row ->
                val definition = definitions[row.fieldId]
                    ?: throw IOException("Nilai field tidak cocok dengan revisi template laporan.")
                row.fieldId to ReportFieldValueCodec.decode(definition, row.valueType to row.valueJson)
            }
        }
        val compilation = ReportPreviewCompiler.compile(
            report = report,
            orderedPhotos = photos,
            photoWatermarkConfig = watermarkSettings.config,
            photoPlacements = placements,
            customTemplate = customTemplate,
            reportFieldValues = reportFieldValues,
            evidenceStates = evidences.mapValues { it.value.state },
            frozenWatermarkLines = evidences.entries
                .filter { it.value.watermarkLinesJson.isNotEmpty() }
                .associate { it.key to decodeWatermarkLines(it.value.watermarkLinesJson) },
            preStampedPhotoIds = evidences.entries
                .filter { it.value.state == "SEALED" }
                .map { it.key }
                .toSet(),
        )
        if (compilation.isBlocking) {
            throw IOException(
                compilation.blockingError?.comparisonMessage
                    ?: "Laporan tidak dapat disusun untuk paket bukti.",
            )
        }
        val plan = compilation.plan ?: throw IOException("Paket bukti tidak memiliki rencana layout.")
        val photosById = photos.associateBy { it.id }
        val scratchPdf = File.createTempFile("evidence-report-", ".pdf", filesDir)
        try {
            PdfExportEngine.export(context, plan, scratchPdf) { layoutPhoto ->
                exportBitmapForPdf(
                    photosById.getValue(layoutPhoto.id),
                    PdfImageQuality.STANDARD.maxImageEdgePixels,
                )
            }
            val pdfSha256 = sha256(scratchPdf)
            val pdfBytes = scratchPdf.length()
            val signer = PhotoSealKey.signingKey()
            val fingerprint = PhotoSeal.fingerprint(signer.public)
            val orderedIds = compilation.snapshot.photoIds
            val entries = orderedIds.map { photoId ->
                val evidence = evidences[photoId]
                listOf(
                    photoId,
                    evidence?.origin ?: "LEGACY",
                    evidence?.state ?: "LEGACY",
                    evidence?.sourceSha256 ?: photosById.getValue(photoId).sourceSha256,
                    evidence?.derivativeSha256.orEmpty(),
                    evidence?.signerFingerprint.orEmpty(),
                ).joinToString("|")
            }
            val fields = ReportManifestSeal.Fields(
                reportId = report.id,
                reportRevision = report.revision,
                templateId = compilation.snapshot.templateId,
                templateRevision = compilation.snapshot.templateContentRevision,
                templateDefinitionSha256 = compilation.snapshot.templateDefinitionSha256,
                pdfSha256 = pdfSha256,
                pdfBytes = pdfBytes,
                evidenceEntries = entries.joinToString("\n"),
                signerFingerprint = fingerprint,
            )
            val signature = ReportManifestSeal.sign(signer.private, fields)
            val manifest = org.json.JSONObject().apply {
                put("formatVersion", ReportManifestSeal.FORMAT_VERSION)
                put("reportId", fields.reportId)
                put("reportRevision", fields.reportRevision)
                put("templateId", fields.templateId)
                put("templateRevision", fields.templateRevision)
                put("templateDefinitionSha256", fields.templateDefinitionSha256)
                put("pdfSha256", fields.pdfSha256)
                put("pdfBytes", fields.pdfBytes)
                put("evidenceEntries", fields.evidenceEntries)
                put("signerFingerprint", fingerprint)
                put("publicKeyBase64", android.util.Base64.encodeToString(signer.public.encoded, android.util.Base64.NO_WRAP))
                put("signatureBase64", android.util.Base64.encodeToString(signature, android.util.Base64.NO_WRAP))
                put("evidence", org.json.JSONArray().apply {
                    orderedIds.forEach { photoId ->
                        val evidence = evidences[photoId]
                        put(org.json.JSONObject().apply {
                            put("photoId", photoId)
                            put("origin", evidence?.origin ?: "LEGACY")
                            put("state", evidence?.state ?: "LEGACY")
                            put("sourceSha256", evidence?.sourceSha256 ?: photosById.getValue(photoId).sourceSha256)
                            put("derivativeSha256", evidence?.derivativeSha256 ?: "")
                            put("signerFingerprint", evidence?.signerFingerprint ?: "")
                            put("signatureBase64", evidence?.signatureBase64 ?: "")
                            put("publicKeyBase64", evidence?.publicKeyBase64 ?: "")
                        })
                    }
                })
            }
            destination.parentFile?.let { if (!it.exists()) it.mkdirs() }
            val staged = File.createTempFile("evidence-zip-", ".tmp", destination.parentFile ?: filesDir)
            try {
                ZipOutputStream(FileOutputStream(staged)).use { zip ->
                    zip.putNextEntry(ZipEntry("report.pdf"))
                    scratchPdf.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                    zip.putNextEntry(ZipEntry("manifest.json"))
                    zip.write(manifest.toString().toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                }
                if (destination.exists() && !destination.delete()) {
                    throw IOException("File paket bukti tujuan tidak dapat diganti.")
                }
                if (!staged.renameTo(destination)) {
                    throw IOException("Paket bukti tidak dapat disimpan.")
                }
            } finally {
                staged.delete()
            }
            EvidencePackageResult(destination, pdfSha256, fingerprint)
        } finally {
            scratchPdf.delete()
        }
    }

    /**
     * Verifies a detached evidence package produced by [exportEvidencePackage]:
     * the exact PDF digest, the manifest signature, and the signer's trust status.
     * Derivative/original bytes are not inside the package, so per-photo asset
     * hashes are reported from the manifest but cannot be re-checked here.
     */
    suspend fun verifyEvidencePackage(
        input: java.io.InputStream,
        trustedFingerprints: Set<String> = emptySet(),
    ): ReportManifestSeal.Verification = withContext(Dispatchers.IO) {
        val malformed = ReportManifestSeal.Verification(ReportManifestSeal.Status.MALFORMED)
        var pdfSha256: String? = null
        var manifest: org.json.JSONObject? = null
        try {
            ZipInputStream(input).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    when (entry.name) {
                        "report.pdf" -> {
                            val digest = MessageDigest.getInstance("SHA-256")
                            val buffer = ByteArray(8192)
                            var total = 0L
                            while (true) {
                                val read = zip.read(buffer)
                                if (read == -1) break
                                total += read
                                if (total > 1024L * 1024 * 1024) return@withContext malformed
                                digest.update(buffer, 0, read)
                            }
                            pdfSha256 = digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
                        }
                        "manifest.json" -> {
                            val bytes = zip.readBytes()
                            if (bytes.size > 1024 * 1024) return@withContext malformed
                            manifest = org.json.JSONObject(String(bytes, Charsets.UTF_8))
                        }
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        } catch (_: Exception) {
            return@withContext malformed
        }
        val parsed = manifest ?: return@withContext malformed
        val sha = pdfSha256 ?: return@withContext malformed
        val fields = try {
            ReportManifestSeal.Fields(
                reportId = parsed.getString("reportId"),
                reportRevision = parsed.getInt("reportRevision"),
                templateId = parsed.getString("templateId"),
                templateRevision = parsed.getInt("templateRevision"),
                templateDefinitionSha256 = parsed.getString("templateDefinitionSha256"),
                pdfSha256 = parsed.getString("pdfSha256"),
                pdfBytes = parsed.getLong("pdfBytes"),
                evidenceEntries = parsed.getString("evidenceEntries"),
                signerFingerprint = parsed.getString("signerFingerprint"),
            )
        } catch (_: Exception) {
            return@withContext malformed
        }
        val signature = try {
            android.util.Base64.decode(parsed.getString("signatureBase64"), android.util.Base64.NO_WRAP)
        } catch (_: Exception) {
            return@withContext malformed
        }
        val publicKey = try {
            android.util.Base64.decode(parsed.getString("publicKeyBase64"), android.util.Base64.NO_WRAP)
        } catch (_: Exception) {
            return@withContext malformed
        }
        ReportManifestSeal.verify(fields, signature, publicKey, sha, trustedFingerprints)
    }

    suspend fun sealSharingPhoto(photo: PhotoEntity, scratch: File, write: (File) -> Unit) =
        withContext(Dispatchers.IO) {
            val current = checkNotNull(photoDao.photoForReport(photo.reportId, photo.id))
            val report = checkNotNull(database.reportDao().byId(current.reportId))
            check(report.deleteState == "ACTIVE")
            val source = resolvePrivatePath(current.sourceRelativePath)
            check(source.isFile && source.length() == current.byteSize && sha256(source) == current.sourceSha256)
            val evidence = photoDao.evidenceForPhoto(current.id)
            val sealedDerivative = evidence?.takeIf { it.state == "SEALED" }?.derivativeRelativePath
                ?.let { resolvePrivatePath(it) }
                ?.takeIf {
                    it.isFile && it.length() == evidence.derivativeBytes &&
                        sha256(it) == evidence.derivativeSha256
                }
            if (sealedDerivative != null) {
                // Share the exact sealed derivative bytes (R14); never re-stamp a sealed photo.
                sealedDerivative.copyTo(scratch, overwrite = true)
            } else {
                val frozen = evidence?.let {
                    ReportPhotoWatermarkConfigJson.decode(it.watermarkConfigJson) to
                        decodeWatermarkLines(it.watermarkLinesJson)
                }
                val (config, lines) = frozen ?: run {
                    val currentConfig = ReportPhotoWatermarkConfigJson.decode(report.photoWatermarkConfigJson)
                    check(currentConfig.version == report.photoWatermarkConfigVersion)
                    currentConfig to watermarkLines(report, current, currentConfig)
                }
                check(writeWatermarkDerivative(current, lines, scratch, config.style))
            }
            write(scratch)
        }

    suspend fun thumbnail(photo: PhotoEntity): Bitmap? = withContext(Dispatchers.IO) {
        val current = photoDao.photoForReport(photo.reportId, photo.id) ?: return@withContext null
        val report = database.reportDao().byId(photo.reportId) ?: return@withContext null
        val settingsFingerprint = reportSettingsFingerprint(report)
        if (report.deleteState != "ACTIVE") return@withContext null
        val evidence = photoDao.evidenceForPhoto(current.id)
        if (evidence?.state == "SEALED" && evidence.derivativeRelativePath != null &&
            evidence.derivativeSha256 != null &&
            evidenceMatchesCurrentSettings(report, current, evidence)
        ) {
            val sealedFile = resolvePrivatePath(evidence.derivativeRelativePath)
            if (sealedFile.isFile && sealedFile.length() == evidence.derivativeBytes &&
                sha256(sealedFile) == evidence.derivativeSha256
            ) {
                val freshReport = database.reportDao().byId(report.id)
                if (freshReport != null &&
                    reportSettingsFingerprint(freshReport) == settingsFingerprint &&
                    current.derivativeRelativePath != evidence.derivativeRelativePath
                ) {
                    val linked = photoDao.saveDerivativeIfSettingsMatch(
                        report.id,
                        current.id,
                        evidence.derivativeRelativePath,
                        report.photoWatermarkConfigJson,
                        report.allowDeviceGps,
                        report.readExifGps,
                        report.watermarkGps,
                    )
                    if (linked == 1) {
                        current.derivativeRelativePath
                            ?.takeIf { it.startsWith("photo-derivatives/") }
                            ?.let(::deleteDerivative)
                    }
                }
                return@withContext decodeSampledFile(sealedFile, 0, THUMBNAIL_EDGE)
            }
        }
        val evidenceMatches = evidence != null &&
            evidenceMatchesCurrentSettings(report, current, evidence)
        val config = if (evidenceMatches) {
            ReportPhotoWatermarkConfigJson.decode(checkNotNull(evidence).watermarkConfigJson)
        } else {
            ReportPhotoWatermarkConfigJson.decode(report.photoWatermarkConfigJson)
        }
        if (evidence == null) {
            require(report.photoWatermarkConfigVersion == config.version) {
                "Versi konfigurasi watermark laporan tidak cocok."
            }
        }
        val lines = if (evidenceMatches) {
            decodeWatermarkLines(checkNotNull(evidence).watermarkLinesJson)
        } else {
            watermarkLines(report, current, config)
        }
        val relativePath = derivativeRelativePath(report.id, current, lines, config.style)
        val derivative = resolvePrivatePath(relativePath)
        if (derivative.isFile) {
            decodeSampledFile(derivative, 0, THUMBNAIL_EDGE)?.let { cached ->
                if (current.derivativeRelativePath == relativePath) return@withContext cached
                val freshReport = database.reportDao().byId(report.id)
                if (freshReport == null ||
                    reportSettingsFingerprint(freshReport) != settingsFingerprint
                ) {
                    derivative.delete()
                    return@withContext cached
                }
                val linked = photoDao.saveDerivativeIfSettingsMatch(
                    report.id,
                    current.id,
                    relativePath,
                    report.photoWatermarkConfigJson,
                    report.allowDeviceGps,
                    report.readExifGps,
                    report.watermarkGps,
                )
                if (linked != 1) {
                    derivative.delete()
                    return@withContext cached
                }
                current.derivativeRelativePath
                    ?.takeIf { it != relativePath && it.startsWith("photo-derivatives/") }
                    ?.let(::deleteDerivative)
                return@withContext cached
            }
            if (!derivative.delete()) throw IOException("Cache watermark foto rusak dan tidak dapat dihapus.")
        }
        if (!writeWatermarkDerivative(current, lines, derivative, config.style)) return@withContext null
        val decoded = decodeSampledFile(derivative, 0, THUMBNAIL_EDGE)
        val freshReport = database.reportDao().byId(report.id)
        if (freshReport == null ||
            reportSettingsFingerprint(freshReport) != settingsFingerprint
        ) {
            // Settings changed during generation; serve the bitmap for this
            // call only and drop the file instead of resurrecting a stale link.
            derivative.delete()
            return@withContext decoded
        }
        val linked = photoDao.saveDerivativeIfSettingsMatch(
            report.id,
            current.id,
            relativePath,
            report.photoWatermarkConfigJson,
            report.allowDeviceGps,
            report.readExifGps,
            report.watermarkGps,
        )
        if (linked != 1) {
            derivative.delete()
            return@withContext decoded
        }
        current.derivativeRelativePath
            ?.takeIf { it != relativePath && it.startsWith("photo-derivatives/") }
            ?.let(::deleteDerivative)
        decoded
    }

    /** Decodes one verified, sampled original for PDF rendering; caller owns and recycles the bitmap. */
    fun exportBitmapForPdf(photo: PhotoEntity, maxEdgePixels: Int): Bitmap {
        check(Looper.myLooper() != Looper.getMainLooper()) {
            "PDF source decoding must run off the main thread."
        }
        if (!SAFE_REPORT_ID.matches(photo.reportId) ||
            photo.orientationDegrees !in setOf(0, 90, 180, 270) ||
            !Regex("[0-9a-f]{64}").matches(photo.sourceSha256)
        ) {
            throw IOException("Sumber foto tidak valid untuk ekspor.")
        }
        val source = resolvePrivatePath(photo.sourceRelativePath)
        if (!source.isFile || source.length() != photo.byteSize ||
            sha256(source) != photo.sourceSha256
        ) {
            throw IOException("File asli foto tidak cocok dengan data laporan.")
        }
        val report = runBlocking { database.reportDao().byId(photo.reportId) }
        val evidence = runBlocking { photoDao.evidenceForPhoto(photo.id) }
        if (report != null && evidence?.state == "SEALED" && evidence.derivativeRelativePath != null &&
            evidence.derivativeSha256 != null &&
            evidenceMatchesCurrentSettings(report, photo, evidence)
        ) {
            val derivative = resolvePrivatePath(evidence.derivativeRelativePath)
            if (derivative.isFile && derivative.length() == evidence.derivativeBytes &&
                sha256(derivative) == evidence.derivativeSha256
            ) {
                return decodeSampledFile(
                    derivative,
                    0,
                    maxEdgePixels.coerceIn(THUMBNAIL_EDGE, MAX_PDF_EXPORT_EDGE),
                ) ?: throw IOException("Turunan tersegel tidak dapat dibaca.")
            }
        }
        return decodeSampledFile(
            source,
            photo.orientationDegrees,
            maxEdgePixels.coerceIn(THUMBNAIL_EDGE, MAX_PDF_EXPORT_EDGE),
        ) ?: throw IOException("File asli foto tidak dapat dibaca.")
    }
    /** Decodes one sampled, EXIF-oriented source raster sized for the visible page and zoom. */
    suspend fun previewBitmap(photo: PhotoEntity, maxEdgePixels: Int): Bitmap? = withContext(Dispatchers.IO) {
        val current = photoDao.photoForReport(photo.reportId, photo.id) ?: return@withContext null
        val report = database.reportDao().byId(photo.reportId) ?: return@withContext null
        if (report.deleteState != "ACTIVE") return@withContext null
        val evidence = photoDao.evidenceForPhoto(current.id)
        if (evidence?.state == "SEALED" && evidence.derivativeRelativePath != null &&
            evidence.derivativeSha256 != null &&
            evidenceMatchesCurrentSettings(report, current, evidence)
        ) {
            val sealedFile = resolvePrivatePath(evidence.derivativeRelativePath)
            if (sealedFile.isFile && sealedFile.length() == evidence.derivativeBytes &&
                sha256(sealedFile) == evidence.derivativeSha256
            ) {
                return@withContext decodeSampledFile(
                    sealedFile,
                    0,
                    maxEdgePixels.coerceIn(THUMBNAIL_EDGE, MAX_PREVIEW_IMAGE_EDGE),
                )
            }
        }
        decodeSampledFile(
            resolvePrivatePath(current.sourceRelativePath),
            current.orientationDegrees,
            maxEdgePixels.coerceIn(THUMBNAIL_EDGE, MAX_PREVIEW_IMAGE_EDGE),
        )
    }

    private fun watermarkLines(
        report: ReportEntity,
        photo: PhotoEntity,
        config: ReportPhotoWatermarkConfigV1,
    ): List<String> {
        val gpsSourceAllowed = when (photo.locationSource) {
            PhotoLocationSource.DEVICE.name -> report.allowDeviceGps
            PhotoLocationSource.EXIF.name -> report.readExifGps
            else -> false
        }
        val gps = if (report.watermarkGps && gpsSourceAllowed &&
            photo.latitude != null && photo.longitude != null
        ) {
            String.format(Locale.ROOT, "%.5f, %.5f", photo.latitude, photo.longitude)
        } else {
            null
        }
        val timestamp = photo.captureTimeUtcEpochMs ?: photo.importedAtEpochMs
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date(timestamp))
        val time = SimpleDateFormat("HH:mm", Locale.ROOT).format(Date(timestamp))
        val snapshot = ReportWatermarkSnapshot.create(config.rendererConfig(report.watermarkGps))
        return snapshot.linesFor(
            PhotoWatermarkMetadata(
                date = date,
                time = time,
                location = report.locationText,
                gps = gps,
                staff = report.staffName,
                job = report.title,
                note = config.customNote,
            ),
        )
    }

    private fun derivativeRelativePath(
        reportId: String,
        photo: PhotoEntity,
        lines: List<String>,
        style: PhotoWatermarkStyle,
    ): String {
        val fingerprint = buildString {
            // Derivatives made with the previous renderer must not outlive its visual style.
            append("stamp-3").append(0.toChar())
            append(style.corner.name).append(0.toChar())
            append(style.opacityPercent).append(0.toChar())
            append(photo.sourceSha256).append(0.toChar())
            append(photo.orientationDegrees).append(0.toChar())
            lines.forEach { append(it).append(0.toChar()) }
        }.toByteArray(Charsets.UTF_8)
        val digest = sha256(fingerprint).take(32)
        return "photo-derivatives/$reportId/${photo.id}-$digest.jpg"
    }

    private fun writeWatermarkDerivative(
        photo: PhotoEntity,
        lines: List<String>,
        destination: File,
        style: PhotoWatermarkStyle,
    ): Boolean {
        val source = resolvePrivatePath(photo.sourceRelativePath)
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(source.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return false
        var sampleSize = 1
        while (maxOf(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > MAX_WATERMARK_DERIVATIVE_EDGE) {
            sampleSize *= 2
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inMutable = true
        }
        val decoded = BitmapFactory.decodeFile(source.absolutePath, options) ?: return false
        val oriented = if (photo.orientationDegrees == 0) {
            decoded
        } else {
            if (photo.orientationDegrees !in setOf(90, 180, 270)) {
                decoded.recycle()
                return false
            }
            val matrix = Matrix().apply { postRotate(photo.orientationDegrees.toFloat()) }
            try {
                Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                    .also { if (it !== decoded) decoded.recycle() }
            } catch (_: Exception) {
                decoded.recycle()
                return false
            }
        }
        try {
            PhotoWatermarkRenderer.draw(
                Canvas(oriented),
                LayoutRect(0f, 0f, oriented.width.toFloat(), oriented.height.toFloat()),
                lines,
                style,
            )
            val parent = destination.parentFile ?: return false
            if (!parent.isDirectory && !parent.mkdirs()) return false
            val staged = try {
                File.createTempFile("watermark-", ".part", parent)
            } catch (_: IOException) {
                return false
            }
            try {
                FileOutputStream(staged).use { output ->
                    if (!oriented.compress(Bitmap.CompressFormat.JPEG, DERIVATIVE_JPEG_QUALITY, output)) {
                        return false
                    }
                    output.fd.sync()
                }
                if (destination.exists() && !destination.delete()) return false
                if (!staged.renameTo(destination)) return false
                return true
            } finally {
                staged.delete()
            }
        } finally {
            oriented.recycle()
        }
    }

    private fun decodeSampledFile(
        source: File,
        orientationDegrees: Int,
        maxEdgePixels: Int,
    ): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(source.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sampleSize = 1
        while (maxOf(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > maxEdgePixels) {
            sampleSize *= 2
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val bitmap = BitmapFactory.decodeFile(source.absolutePath, options) ?: return null
        if (orientationDegrees == 0) return bitmap
        val matrix = Matrix().apply { postRotate(orientationDegrees.toFloat()) }
        return try {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
                .also { rotated -> if (rotated !== bitmap) bitmap.recycle() }
        } catch (_: Exception) {
            bitmap.recycle()
            null
        }
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }

    suspend fun countForReport(reportId: String): Int = photoDao.countForReport(reportId)



    private fun resolvePrivatePath(relativePath: String): File {
        if (File(relativePath).isAbsolute || relativePath.split('/').any { it == ".." }) {
            throw IOException("Path foto tidak valid.")
        }
        val root = filesDir.canonicalFile
        val resolved = File(root, relativePath).canonicalFile
        if (!resolved.path.startsWith(root.path + File.separator)) throw IOException("Path foto tidak privat.")
        return resolved
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(8 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

}
