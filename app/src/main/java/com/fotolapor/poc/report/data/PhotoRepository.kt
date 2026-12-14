package com.fotolapor.poc.report.data

import com.fotolapor.poc.report.BuiltInTemplates
import android.content.Context
import com.fotolapor.poc.report.ReportDeletionGate
import kotlinx.coroutines.sync.withLock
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
import androidx.room.Transaction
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
import com.fotolapor.poc.watermark.StampDesign
import com.fotolapor.poc.watermark.toJsonOverride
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val CAPTURE_TEMP_STALE_AFTER_MS = 60L * 60 * 1000
private const val MAX_DEVICE_LOCATION_AGE_MS = 15L * 60 * 1000
private const val MAX_WATERMARK_DERIVATIVE_EDGE = 1600
private const val MAX_PDF_EXPORT_EDGE = 2400
private const val MAX_PREVIEW_IMAGE_EDGE = 1600
private const val THUMBNAIL_EDGE = 360
private const val EVIDENCE_REVOKED = "GPS_REVOKED"
// Display-only: local scope does not allow coordinates; the signed source remains intact.
private const val EVIDENCE_HIDDEN = "GPS_HIDDEN"
private const val EVIDENCE_BROKEN = "BROKEN"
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
 * except by deletion cascade or explicit GPS withdrawal. Revocation retires
 * the proof, not the original photo. Legacy photos have no row (unsealed).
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

/** Minimal read-only projection: no prior report captions, links, or brand/customer details. */
data class CapturedPhotoSide(val id: String, val categoryId: String?, val originId: String, val templateId: String)
data class CapturedWorkStages(val id: String, val autoLaporJson: String)

@Dao
interface PhotoDao {
    // Original rows and uses have independent lifetime (unlinked assets may survive).
    @Query(
        "SELECT COALESCE(MAX(n), -1) + 1 FROM (" +
            "SELECT MAX(sortOrder) n FROM photos WHERE reportId = :reportId UNION ALL " +
            "SELECT MAX(sortOrder) n FROM report_photos WHERE reportId = :reportId)",
    )
    suspend fun nextSortOrder(reportId: String): Int

    @Query("SELECT COUNT(*) FROM report_photos WHERE reportId = :reportId AND deleteState = 'ACTIVE'")
    suspend fun countForReport(reportId: String): Int

    @Query("SELECT * FROM $REPORT_PHOTO_ROWS WHERE reportId = :reportId AND deleteState = 'ACTIVE'")
    suspend fun photosForReport(reportId: String): List<PhotoEntity>

    @Query("SELECT * FROM $REPORT_PHOTO_ROWS WHERE reportId = :reportId")
    suspend fun allPhotosForReport(reportId: String): List<PhotoEntity>

    @Query(
        "SELECT * FROM $REPORT_PHOTO_ROWS WHERE reportId = :reportId AND deleteState = 'DELETE_PENDING'",
    )
    suspend fun photosPendingDeletion(reportId: String): List<PhotoEntity>
    @Query("SELECT * FROM $REPORT_PHOTO_ROWS WHERE deleteState = 'DELETE_PENDING' ORDER BY reportId ASC, sortOrder ASC")
    suspend fun allPhotosPendingDeletion(): List<PhotoEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM $REPORT_PHOTO_ROWS WHERE reportId = :reportId AND sourceSha256 = :sourceSha256 AND deleteState = 'ACTIVE')")
    suspend fun hasSourceHash(reportId: String, sourceSha256: String): Boolean

    @Query(
        "UPDATE report_photos SET categoryId = :categoryId, caption = :caption " +
            "WHERE reportId = :reportId AND id = :photoId AND deleteState = 'ACTIVE'",
    )
    suspend fun updateMetadata(reportId: String, photoId: String, categoryId: String?, caption: String?): Int
    @Query(
        "UPDATE report_photos SET pairId = :pairId " +
            "WHERE reportId = :reportId AND id = :photoId AND deleteState = 'ACTIVE'",
    )
    suspend fun updatePairId(reportId: String, photoId: String, pairId: String?): Int

    @Query(
        "UPDATE report_photos SET pairId = NULL " +
            "WHERE reportId = :reportId AND pairId = :pairId AND deleteState = 'ACTIVE'",
    )
    suspend fun clearPairGroup(reportId: String, pairId: String): Int

    @Query("SELECT * FROM $REPORT_PHOTO_ROWS WHERE reportId = :reportId AND id = :photoId AND deleteState = 'ACTIVE' LIMIT 1")
    suspend fun photoForReport(reportId: String, photoId: String): PhotoEntity?

    @Query(
        "UPDATE report_photos SET deleteState = 'DELETE_PENDING' " +
            "WHERE reportId = :reportId AND id = :photoId AND deleteState = 'ACTIVE'",
    )
    suspend fun markDeletePending(reportId: String, photoId: String): Int

    @Query("DELETE FROM report_photos WHERE reportId = :reportId AND id = :photoId AND deleteState = 'DELETE_PENDING'")
    suspend fun deletePendingPhoto(reportId: String, photoId: String): Int

    @Query("DELETE FROM report_photos WHERE reportId = :reportId")
    suspend fun deleteAllForReport(reportId: String): Int

    @Query(
        "UPDATE report_photos SET layoutPlacementJson = :placementJson " +
            "WHERE reportId = :reportId AND id = :photoId AND deleteState = 'ACTIVE'",
    )
    suspend fun updatePlacement(reportId: String, photoId: String, placementJson: String): Int

    @Query(
        "UPDATE photos SET latitude = NULL, longitude = NULL, locationAccuracyMeters = NULL, " +
            "locationCapturedAtEpochMs = NULL, locationSource = NULL " +
            "WHERE reportId = :reportId AND locationSource = :source AND deleteState IN ('ACTIVE','TRASH') " +
            "AND NOT EXISTS (SELECT 1 FROM photo_evidence e WHERE e.photoId = photos.id AND e.reportId != :reportId)",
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
            "WHERE reportId = :reportId AND deleteState = 'ACTIVE' AND NOT EXISTS (" +
            "SELECT 1 FROM photo_evidence e WHERE e.photoId = photos.id AND e.state = 'SEALED' " +
            "AND e.derivativeRelativePath = photos.derivativeRelativePath)",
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
            "AND readExifGps = :readExifGps AND watermarkGps = :watermarkGps) " +
            "AND NOT EXISTS (SELECT 1 FROM photo_evidence e WHERE e.photoId = :photoId " +
            "AND e.state = 'SEALED' AND e.derivativeRelativePath != :relativePath)",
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

    @Query("UPDATE report_photos SET sortOrder = -sortOrder - 1 WHERE reportId = :reportId AND deleteState = 'ACTIVE'")
    suspend fun stageManualOrder(reportId: String): Int

    @Query("UPDATE report_photos SET sortOrder = :sortOrder WHERE reportId = :reportId AND id = :photoId AND deleteState = 'ACTIVE'")
    suspend fun updateSortOrder(reportId: String, photoId: String, sortOrder: Int): Int
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertAsset(photo: PhotoEntity): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertUse(use: ReportPhotoUse)

    @Transaction
    suspend fun insert(photo: PhotoEntity): Long {
        val rowId = insertAsset(photo)
        insertUse(
            ReportPhotoUse(
                photo.reportId, photo.id, photo.sortOrder, photo.caption, photo.categoryId,
                photo.pairId, photo.layoutPlacementJson, photo.deleteState,
            ),
        )
        return rowId
    }

    @Query("SELECT * FROM photos WHERE id = :photoId AND deleteState = 'ACTIVE' LIMIT 1")
    suspend fun assetById(photoId: String): PhotoEntity?

    @Query(
        "SELECT p.* FROM photos p JOIN reports r ON r.id = p.reportId " +
            "WHERE r.deleteState = 'ACTIVE' AND p.deleteState = 'ACTIVE' " +
            "ORDER BY p.importedAtEpochMs DESC, p.id ASC",
    )
    suspend fun galleryAssets(): List<PhotoEntity>

    // The signed source's original photos row stores the shutter side. A later membership
    // edit changes report_photos, never this row. Inspection uses these keys for unrelated
    // roles (Dokumentasi/Tindakan), so do not reinterpret them as comparison sides.
    @Query(
        "SELECT p.id, p.categoryId, r.id AS originId, r.templateId FROM photos p " +
            "JOIN reports r ON r.id = p.reportId " +
            "JOIN photo_evidence e ON e.photoId = p.id AND e.reportId = p.reportId " +
            "WHERE p.id IN (:ids) AND p.sourceKind = 'CAMERA' AND p.deleteState = 'ACTIVE' " +
            "AND r.deleteState = 'ACTIVE' AND r.templateId IN ('$PAIR_FORMAT', '$WORK_FORMAT') " +
            "AND p.categoryId IN ('BEFORE', 'AFTER')",
    )
    suspend fun originalCameraSides(ids: List<String>): List<CapturedPhotoSide>

    // Fetch the saved configuration at most once per Work report, not its logo per photo.
    @Query("SELECT id, autoLaporJson FROM reports WHERE id IN (:ids) AND deleteState = 'ACTIVE' AND templateId = '$WORK_FORMAT'")
    suspend fun capturedWorkStages(ids: List<String>): List<CapturedWorkStages>

    // A deleted report's assets may live under Quick. Only historical capture
    // context identifies Foto Cepat; the Gallery projection cannot do this.
    @Query(
        "SELECT e.photoId FROM photo_evidence e JOIN photos p ON p.id = e.photoId " +
            "WHERE e.reportId = :quickId AND p.sourceKind = 'CAMERA' AND p.deleteState = 'ACTIVE'",
    )
    suspend fun quickCameraOrigins(quickId: String): List<String>

    @Query("SELECT * FROM photos WHERE reportId = :reportId")
    suspend fun storedAssets(reportId: String): List<PhotoEntity>

    // Includes previously unlinked photos, but never assets merely parked in Quick
    // storage after their original report was deleted.
    @Query(
        "SELECT e.* FROM photo_evidence e JOIN photos p ON p.id = e.photoId " +
            "WHERE e.reportId = :reportId AND p.reportId = :reportId AND p.deleteState IN ('ACTIVE','TRASH') " +
            "AND e.state != 'GPS_REVOKED'",
    )
    suspend fun sourceProofs(reportId: String): List<PhotoEvidenceEntity>

    @Query(
        "UPDATE photos SET reportId = :privateScope, sortOrder = :orderIndex, " +
            // Preserve v11 deletion tombstones, even if cleanup was interrupted.
            "categoryId = NULL, caption = NULL, pairId = NULL, " +
            "layoutPlacementJson = :placement, " +
            "derivativeRelativePath = CASE WHEN derivativeRelativePath LIKE 'photo-derivatives/%' " +
            "THEN NULL ELSE derivativeRelativePath END " +
            "WHERE reportId = :previousScope AND id = :id",
    )
    suspend fun retainAsset(
        previousScope: String, id: String, privateScope: String, orderIndex: Int, placement: String,
    ): Int

    @Query(
        "UPDATE reports SET revision = revision + 1, updatedAtEpochMs = :now " +
            "WHERE id != :except AND id IN (SELECT reportId FROM report_photos WHERE id = :photoId)",
    )
    suspend fun invalidateOtherReports(photoId: String, except: String, now: Long): Int

    @Query("SELECT * FROM $REPORT_PHOTO_ROWS WHERE reportId = :reportId AND deleteState = 'ACTIVE' ORDER BY sortOrder DESC LIMIT 1")
    suspend fun latestForReport(reportId: String): PhotoEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEvidence(evidence: PhotoEvidenceEntity): Long

    @Query("SELECT * FROM photo_evidence WHERE photoId = :photoId LIMIT 1")
    suspend fun evidenceForPhoto(photoId: String): PhotoEvidenceEntity?

    @Query(
        "SELECT e.* FROM photo_evidence e JOIN report_photos u ON u.id = e.photoId " +
            "WHERE u.reportId = :reportId AND u.deleteState = 'ACTIVE'",
    )
    suspend fun evidenceForReport(reportId: String): List<PhotoEvidenceEntity>

    @Query(
        "SELECT e.* FROM photo_evidence e JOIN photos p ON p.id = e.photoId JOIN reports r ON r.id = p.reportId " +
            "WHERE e.state = 'PENDING' AND p.deleteState = 'ACTIVE' AND r.deleteState = 'ACTIVE' " +
            "ORDER BY e.createdAtEpochMs ASC LIMIT :limit",
    )
    suspend fun pendingEvidence(limit: Int): List<PhotoEvidenceEntity>

    @Query(
        "UPDATE photo_evidence SET state = 'SEALED', derivativeRelativePath = :derivativeRelativePath, " +
            "derivativeSha256 = :derivativeSha256, derivativeBytes = :derivativeBytes, " +
            "signerFingerprint = :signerFingerprint, publicKeyBase64 = :publicKeyBase64, " +
            "signatureBase64 = :signatureBase64, errorMessage = NULL, updatedAtEpochMs = :updatedAtEpochMs " +
            "WHERE photoId = :photoId AND state IN ('PENDING','FAILED')",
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
            "WHERE photoId = :photoId AND state IN ('PENDING','FAILED')",
    )
    suspend fun updateEvidenceState(photoId: String, state: String, errorMessage: String?, updatedAtEpochMs: Long): Int

    @Query(
        "UPDATE photo_evidence SET state = 'GPS_REVOKED', derivativeRelativePath = NULL, " +
            "locationLatitude = NULL, locationLongitude = NULL, locationAccuracyMeters = NULL, " +
            "locationSource = NULL, watermarkLinesJson = :safeLines, updatedAtEpochMs = :now " +
            "WHERE photoId = :photoId AND state != 'GPS_REVOKED'",
    )
    suspend fun retireLocationEvidence(photoId: String, safeLines: String, now: Long): Int
}
internal class PhotoRepository(
    private val database: ReportDatabase,
    private val filesDir: File,
    private val photoDao: PhotoDao = database.photoDao(),
    private val hasFineLocationPermission: () -> Boolean = { false },
    private val templateStore: TemplateDocumentStore? = null,
) {
    private val sealJob = SupervisorJob()
    private val sealScope = CoroutineScope(sealJob + Dispatchers.IO)

    /**
     * Stop accepting captures and drain already submitted seals without blocking
     * the main thread. A slow seal is cancelled at the deadline; Room stays open
     * through its non-cancellable file cleanup. Its still-PENDING row is retried
     * on the next camera launch. Never close the SQLite pool underneath a signer.
     */
    internal fun finishSealing(onFinished: () -> Unit = {}): Job {
        sealJob.complete()
        if (sealJob.isCompleted) {
            onFinished()
            return sealJob
        }
        val deadline = CoroutineScope(Dispatchers.Default).launch {
            delay(15_000L)
            sealJob.cancel()
        }
        sealJob.invokeOnCompletion {
            deadline.cancel()
            onFinished()
        }
        return sealJob
    }

    private companion object {
        // Bounded locks shared by camera, preview and worker repository instances.
        // A retry waits for cleanup instead of publishing PENDING and silently exiting.
        val sealLocks = Array(64) { Mutex() }
        val gpsLine = Regex("""[+-]?\d{1,3}\.\d{5}, [+-]?\d{1,3}\.\d{5}""")
    }

    /** Keep the camera's private settings separate from any selected user report. */
    suspend fun quickPhotoDraft(): ReportDraft = database.quickContext().toDraft().copy(projectId = null)

    suspend fun latestPhoto(reportId: String): PhotoEntity? = photoDao.latestForReport(reportId)

    /** One lazy-loadable source per capture/import, never a caption copied from some report. */
    suspend fun galleryPhotos(): List<PhotoEntity> = withContext(Dispatchers.IO) {
        photoDao.galleryAssets().map { asset ->
            asset.copy(
                reportId = QUICK_PHOTO_ID,
                categoryId = null,
                caption = null,
                pairId = null,
                layoutPlacementJson = DEFAULT_PHOTO_PLACEMENT_JSON,
            )
        }
    }

    /** Do not trust a caller-supplied file, report or caption for a gallery item. */
    private suspend fun currentPhoto(photo: PhotoEntity): PhotoEntity? =
        if (photo.reportId == QUICK_PHOTO_ID) photoDao.assetById(photo.id)
        else photoDao.photoForReport(photo.reportId, photo.id)

    suspend fun originalCameraSides(ids: List<String>): Map<String, String> = withContext(Dispatchers.IO) {
        val candidates = ids.distinct().chunked(500).flatMap { photoDao.originalCameraSides(it) }
        val work = candidates.filter { it.templateId == WORK_FORMAT }.map { it.originId }.distinct()
            .chunked(500).flatMap { photoDao.capturedWorkStages(it) }
            .associate { saved ->
                val snapshot = runCatching { AutoLaporSnapshot.decode(saved.autoLaporJson) }.getOrNull()
                saved.id to snapshot?.takeIf { it.templateId == WORK_FORMAT }?.stages
            }
        candidates.mapNotNull { photo ->
            comparisonCaptureSide(photo.templateId, photo.categoryId, work[photo.originId])?.let { photo.id to it }
        }.toMap()
    }

    suspend fun quickCaptureIds(): Set<String> = withContext(Dispatchers.IO) {
        photoDao.quickCameraOrigins(QUICK_PHOTO_ID).toSet()
    }

    suspend fun createReportFromSelection(title: String, photos: List<GallerySelection>): String =
        database.createGalleryDraft(title, photos.toList())

    suspend fun attachGalleryPhotos(
        reportId: String,
        photos: List<GallerySelection>,
    ): List<PhotoEntity> {
        val selected = photos.toList()
        return database.withTransaction {
            // A stale gallery picker must never bypass the active-session/stage check
            // or the explicit revision action. Only legacy reports use this route.
            val report = requireNotNull(database.reportDao().byId(reportId)) { "Laporan tidak tersedia." }
            require(report.autoLaporJson.isEmpty() && !report.templateId.startsWith("builtin.auto.")) {
                "Pilih laporan aktif dan tahapnya sebelum menambahkan foto."
            }
            database.attachSelections(reportId, selected)
        }
    }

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
        if (reportId == QUICK_PHOTO_ID) database.quickContext()
        else {
            // The legacy picker has no confirmed stage. AutoLapor imports into Quick first,
            // then explicitly attaches to the chosen live session and stage.
            val target = database.reportDao().byId(reportId)
            if (target == null || target.deleteState != "ACTIVE" ||
                target.autoLaporJson.isNotEmpty() || target.templateId.startsWith("builtin.auto.")) {
                throw PhotoImportException(PhotoImportIssue.REPORT_UNAVAILABLE)
            }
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
        if (reportId == QUICK_PHOTO_ID) database.quickContext()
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
                    if (report.autoLaporJson.isNotEmpty() || report.templateId.startsWith("builtin.auto.")) {
                        // Recheck inside the same transaction as insert, even after a late picker result.
                        val active = database.autoLaporDao().activeSession()?.reportId == reportId
                        if (sourceKind == "PICKER_IMPORT" && (!active || categoryId == null)) {
                            throw MissingPhotoReportException()
                        }
                        check(active) {
                            "Sesi foto telah berubah. Buka kembali pekerjaan."
                        }
                        require(categoryId in requireNotNull(AutoLaporSnapshot.decode(report.autoLaporJson)).stages.keys) {
                            "Tahap foto tidak tersedia."
                        }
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
                    val savedConfig = frozenWatermarkConfig
                        ?: ReportPhotoWatermarkConfigJson.decode(report.photoWatermarkConfigJson)
                    // A picker file is not a shutter event. There is no capture-time profile
                    // here, so never infer it from a current report or the Quick placeholder.
                    val captureSettings = if (sourceKind == "PICKER_IMPORT" && savedConfig.style.design != StampDesign.LEGACY) {
                        val quick = reportId == QUICK_PHOTO_ID
                        val style = savedConfig.style
                        savedConfig.copy(
                            includeJob = !quick && savedConfig.includeJob,
                            includeLocation = !quick && savedConfig.includeLocation,
                            includeStaff = !quick && !report.templateId.startsWith("builtin.auto.") && savedConfig.includeStaff,
                            style = style.copy(
                                useProfileLogo = false,
                                logoPngBase64 = style.logoPngBase64.takeIf { savedConfig.enabled && !style.useProfileLogo },
                            ),
                        )
                    } else savedConfig
                    // Only a new shutter event can bind a code. The original hash is already
                    // covered by the signed manifest. Neither retries nor historical display
                    // derive a new visual stamp from the current report settings.
                    val frozenConfig = captureSettings.copy(
                        style = if (sourceKind == "CAMERA" && captureSettings.enabled) {
                            captureSettings.style.withSourceStamp(sourceHash)
                        } else captureSettings.style.copy(evidenceCode = null),
                    )
                    // Consent can be withdrawn between the shutter and durable source commit.
                    val frozenLines = frozenWatermarkLines?.let { lines ->
                        if (location == null || !report.watermarkGps) lines.filterNot(gpsLine::matches)
                        else lines
                    } ?: watermarkLines(report, photo, frozenConfig)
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
                            watermarkConfigJson = if (frozenWatermarkConfig != null || frozenConfig != savedConfig) {
                                ReportPhotoWatermarkConfigJson.encode(frozenConfig)
                            } else report.photoWatermarkConfigJson,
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

    // Each capture has its own snapshot. Location consent, unlike cosmetic settings,
    // overrides it; an explicitly retired proof cannot be revived by a later opt-in.
    private fun mustRedact(report: ReportEntity, evidence: PhotoEvidenceEntity): Boolean {
        if (evidence.state == EVIDENCE_REVOKED) return true
        // Deleting the origin report parks its asset in Quick storage. That storage
        // change is neither a withdrawal nor permission to publish old coordinates.
        if (report.id == QUICK_PHOTO_ID && evidence.reportId != QUICK_PHOTO_ID &&
            (evidence.locationSource != null || decodeWatermarkLines(evidence.watermarkLinesJson).any(gpsLine::matches))
        ) return true
        val sourceAllowed = when (evidence.locationSource) {
            PhotoLocationSource.DEVICE.name -> report.allowDeviceGps
            PhotoLocationSource.EXIF.name -> report.readExifGps
            else -> false
        }
        if (!sourceAllowed && evidence.locationSource != null) return true
        return (!sourceAllowed || !report.watermarkGps) &&
            decodeWatermarkLines(evidence.watermarkLinesJson).any(gpsLine::matches)
    }

    private fun displayLines(report: ReportEntity, evidence: PhotoEvidenceEntity): List<String> {
        val lines = decodeWatermarkLines(evidence.watermarkLinesJson)
        return if (mustRedact(report, evidence)) lines.filterNot(gpsLine::matches) else lines
    }

    private fun checkedDerivative(evidence: PhotoEvidenceEntity): File {
        val path = "photo-evidence-derivatives/" + evidence.photoId + ".jpg"
        val file = resolvePrivatePath(path)
        if (evidence.state != "SEALED" || evidence.derivativeRelativePath != path ||
            !file.isFile || file.length() != evidence.derivativeBytes || sha256(file) != evidence.derivativeSha256
        ) throw IOException("Salinan tersegel hilang atau berubah. Foto asli tidak ditimpa.")
        return file
    }

    // Viewer status is a fresh verification, not a claim derived from a historical Room flag.
    internal suspend fun evidenceForPhoto(
        photoId: String,
        viewingReportId: String? = null,
    ): PhotoEvidenceEntity? =
        withContext(Dispatchers.IO) {
            val evidence = photoDao.evidenceForPhoto(photoId) ?: return@withContext null
            val context = if (viewingReportId == null || viewingReportId == QUICK_PHOTO_ID) {
                photoDao.assetById(photoId)
            } else photoDao.photoForReport(viewingReportId, photoId)
            val report = database.reportDao().byId(context?.reportId ?: return@withContext null)
                ?: return@withContext null
            if (mustRedact(report, evidence)) return@withContext evidence.copy(
                state = if (evidence.state == EVIDENCE_REVOKED) EVIDENCE_REVOKED else EVIDENCE_HIDDEN,
                derivativeRelativePath = null,
                watermarkLinesJson = encodeWatermarkLines(displayLines(report, evidence)),
                locationLatitude = null, locationLongitude = null,
                locationAccuracyMeters = null, locationSource = null,
            )
            if (evidence.state != "SEALED") return@withContext evidence
            val status = try {
                verifyEvidence(photoId)?.status
            } catch (_: IOException) {
                null
            }
            if (status == PhotoEvidenceSeal.Status.INTACT_TRUSTED ||
                status == PhotoEvidenceSeal.Status.INTACT_UNKNOWN_SIGNER
            ) evidence else evidence.copy(state = EVIDENCE_BROKEN)
        }

    internal suspend fun evidenceStatesForReport(reportId: String): Map<String, String> =
        withContext(Dispatchers.IO) {
            val report = database.reportDao().byId(reportId) ?: return@withContext emptyMap()
            photoDao.evidenceForReport(reportId).associate { evidence ->
                val state = when {
                    evidence.state == EVIDENCE_REVOKED -> EVIDENCE_REVOKED
                    mustRedact(report, evidence) -> EVIDENCE_HIDDEN
                    evidence.state != "SEALED" -> evidence.state
                    else -> try {
                        checkedDerivative(evidence)
                        "SEALED"
                    } catch (_: IOException) {
                        EVIDENCE_BROKEN
                    }
                }
                evidence.photoId to state
            }
        }

    private fun reportSettingsFingerprint(report: ReportEntity): String =
        report.photoWatermarkConfigJson + "|" + report.allowDeviceGps + "|" +
            report.readExifGps + "|" + report.watermarkGps

    suspend fun frozenWatermarkLinesForReport(reportId: String): Map<String, List<String>> =
        withContext(Dispatchers.IO) {
            val report = database.reportDao().byId(reportId) ?: return@withContext emptyMap()
            photoDao.evidenceForReport(reportId).associate { it.photoId to displayLines(report, it) }
        }

    // Every evidence-bearing raster is stamped by the loader, including the pending
    // and GPS-redacted previews. This prevents double-stamping if a pending row
    // becomes sealed between layout compilation and bitmap decoding.
    suspend fun preStampedPhotoIdsForReport(reportId: String): Set<String> =
        withContext(Dispatchers.IO) {
            // An annotated copy already carries its fixed marks and an explicit
            // ANOTASI strip. A later report must never stamp it a second time.
            val stamped = photoDao.evidenceForReport(reportId).mapTo(mutableSetOf()) { it.photoId }
            photoDao.photosForReport(reportId).filter { it.sourceKind == "ANNOTATION" }
                .mapTo(stamped) { it.id }
        }

    suspend fun sealPendingEvidence(limit: Int = 20) = withContext(Dispatchers.IO) {
        photoDao.pendingEvidence(limit).forEach { sealEvidence(it.photoId) }
    }

    suspend fun retryEvidenceSeal(photoId: String) = sealEvidence(photoId, retry = true)

    suspend fun sealEvidence(photoId: String) = sealEvidence(photoId, retry = false)

    private suspend fun sealEvidence(photoId: String, retry: Boolean) {
        val lock = sealLocks[photoId.hashCode() and (sealLocks.size - 1)]
        lock.withLock {
            if (photoDao.assetById(photoId) == null) return
            val state = photoDao.evidenceForPhoto(photoId)?.state
            if (state == "FAILED" && retry) {
                photoDao.updateEvidenceState(photoId, "PENDING", null, System.currentTimeMillis())
            } else if (state != "PENDING") {
                return
            }
            sealEvidenceInternal(photoId)
        }
    }

    private suspend fun sealEvidenceInternal(photoId: String) = withContext(Dispatchers.IO) {
        val evidence = photoDao.evidenceForPhoto(photoId) ?: return@withContext
        if (evidence.state != "PENDING" && evidence.state != "FAILED") return@withContext
        var uncommitted: File? = null
        try {
            val photo = photoDao.assetById(photoId)
                ?: throw IOException("Foto tidak ditemukan untuk disegel.")
            val report = database.reportDao().byId(photo.reportId)
                ?.takeIf { it.deleteState == "ACTIVE" }
                ?: throw IOException("Laporan tidak tersedia untuk menyegel foto.")
            check(!mustRedact(report, evidence)) { "Izin lokasi untuk bukti ini telah dicabut." }
            // Verify the exact source bytes before decoding anything (R16).
            val source = resolvePrivatePath(photo.sourceRelativePath)
            if (!source.isFile || source.length() != evidence.sourceBytes ||
                sha256(source) != evidence.sourceSha256
            ) {
                throw IOException("File asli berubah sejak foto disimpan; segel dibatalkan.")
            }
            val config = ReportPhotoWatermarkConfigJson.decode(evidence.watermarkConfigJson)
            val lines = decodeWatermarkLines(evidence.watermarkLinesJson)
            config.style.evidenceCode?.let { code ->
                check(photo.sourceSha256 == evidence.sourceSha256 &&
                    config.style.withSourceStamp(evidence.sourceSha256).evidenceCode == code) {
                    "Kode bukti tidak sesuai dengan file asli."
                }
            }
            val relativePath = "photo-evidence-derivatives/$photoId.jpg"
            val destination = resolvePrivatePath(relativePath)
            if (!writeWatermarkDerivative(photo, lines, destination, config.style)) {
                throw IOException("Turunan watermark gagal dibuat.")
            }
            uncommitted = destination
            val derivativeSha256 = sha256(destination)
            val derivativeBytes = destination.length()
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
            // Publish only after fsync, hash and signing. Linking and sealing are a single
            // guarded Room commit: a failed update cannot leave a dangling SEALED row.
            database.withTransaction {
                val fresh = database.reportDao().byId(photo.reportId)
                    ?.takeIf { it.deleteState == "ACTIVE" }
                    ?: throw IOException("Laporan sudah tidak tersedia.")
                val row = photoDao.evidenceForPhoto(photoId)
                check(row != null && row.evidenceId == evidence.evidenceId &&
                    row.state in setOf("PENDING", "FAILED") && !mustRedact(fresh, row)
                ) { "Bukti berubah atau izin lokasi telah dicabut." }
                check(destination.isFile && destination.length() == derivativeBytes &&
                    derivativeBytes > 0L && sha256(destination) == derivativeSha256
                ) { "Turunan bukti belum tersimpan dengan benar." }
                check(photoDao.saveDerivativeIfSettingsMatch(
                    photo.reportId, photoId, relativePath, fresh.photoWatermarkConfigJson,
                    fresh.allowDeviceGps, fresh.readExifGps, fresh.watermarkGps,
                ) == 1) { "Foto tidak dapat ditautkan ke segel." }
                check(photoDao.markEvidenceSealed(
                    photoId = photoId,
                    derivativeRelativePath = relativePath,
                    derivativeSha256 = derivativeSha256,
                    derivativeBytes = derivativeBytes,
                    signerFingerprint = fingerprint,
                    publicKeyBase64 = android.util.Base64.encodeToString(signer.public.encoded, android.util.Base64.NO_WRAP),
                    signatureBase64 = android.util.Base64.encodeToString(signature, android.util.Base64.NO_WRAP),
                    updatedAtEpochMs = System.currentTimeMillis(),
                ) == 1) { "Segel tidak dapat disimpan." }
            }
            uncommitted = null
            photo.derivativeRelativePath?.takeIf { it.startsWith("photo-derivatives/") }?.let(::deleteDerivative)
            deleteDerivative(derivativeRelativePath(photo.reportId, photo, lines, config.style))
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            runCatching {
                photoDao.updateEvidenceState(
                    photoId, "FAILED", failure.message?.take(300), System.currentTimeMillis(),
                )
            }
        } finally {
            // Cancellation may arrive at the commit boundary. Never delete a committed asset.
            uncommitted?.let { candidate ->
                withContext(NonCancellable) {
                    if (photoDao.evidenceForPhoto(photoId)?.state != "SEALED") candidate.delete()
                }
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
        val photo = photoDao.assetById(photoId) ?: return@withContext malformed
        val source = resolvePrivatePath(photo.sourceRelativePath)
        if (!source.isFile || source.length() != evidence.sourceBytes) {
            return@withContext PhotoEvidenceSeal.Verification(PhotoEvidenceSeal.Status.SOURCE_MISMATCH)
        }
        val derivative = resolvePrivatePath(derivativePath)
        if (derivativePath != "photo-evidence-derivatives/$photoId.jpg" ||
            !derivative.isFile || derivative.length() != derivativeBytes
        ) {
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
            val use = requireNotNull(photoDao.photoForReport(reportId, photoId)) { "Foto tidak ditemukan di laporan." }
            if (categoryId != use.categoryId) use.pairId?.let { pairId ->
                val count = photoDao.photosForReport(reportId).count { it.pairId == pairId }
                check(count > 0 && photoDao.clearPairGroup(reportId, pairId) == count) { "Pasangan foto berubah." }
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
            val report = if (reportId == QUICK_PHOTO_ID) database.quickContext()
                else database.reportDao().byId(reportId) ?: throw IllegalArgumentException("Laporan tidak ditemukan.")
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
        val existing = if (reportId == QUICK_PHOTO_ID) database.quickContext()
            else database.reportDao().byId(reportId) ?: throw IllegalArgumentException("Laporan tidak ditemukan.")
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

        val obsoleteCaches = mutableSetOf<String>()
        val retiredFiles = mutableSetOf<String>()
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
            val saved = checkNotNull(database.reportDao().byId(reportId))
            // A default-off consumer, a cosmetic edit, or parking a deleted report’s
            // asset in Quick is not a withdrawal at capture origin. Explicit opt-out
            // there retires the proof and stales every report using this asset.
            val withdrew = (current.allowDeviceGps && !allowDeviceGps) ||
                (current.readExifGps && !readExifGps) || (current.watermarkGps && !watermarkGps)
            if (withdrew) photoDao.sourceProofs(reportId).forEach { row ->
                if (!mustRedact(current, row) && mustRedact(saved, row)) {
                    val safeLines = encodeWatermarkLines(displayLines(saved, row))
                    check(photoDao.retireLocationEvidence(row.photoId, safeLines, System.currentTimeMillis()) == 1)
                    photoDao.invalidateOtherReports(row.photoId, reportId, System.currentTimeMillis())
                    retiredFiles += "photo-evidence-derivatives/" + row.photoId + ".jpg"
                }
            }
            photoDao.storedAssets(reportId).mapNotNullTo(obsoleteCaches) {
                it.derivativeRelativePath?.takeIf { path -> path.startsWith("photo-derivatives/") }
            }
            photoDao.invalidateDerivatives(reportId)
            true
        }
        // Withdrawal is already durable before deletion; process death or a failed
        // unlink must never permit serving the prior GPS-bearing bytes again.
        if (changed) withContext(NonCancellable) {
            retiredFiles.forEach { path ->
                val file = resolvePrivatePath(path)
                if (file.isFile && !file.delete() && file.exists()) {
                    throw IOException("Turunan berkoordinat tidak dapat dihapus.")
                }
            }
            obsoleteCaches.forEach(::deleteDerivative)
        }
        if (changed && readExifGps) backfillExifGps(reportId)
        changed
    }

    private suspend fun backfillExifGps(reportId: String) {
        for (photo in photoDao.storedAssets(reportId)) {
            currentCoroutineContext().ensureActive()
            if (photo.locationSource != null) continue
            if (photoDao.evidenceForPhoto(photo.id)?.reportId?.let { it != reportId } == true) continue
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
        // Signed derivatives are never ordinary thumbnail caches.
        if (relativePath.startsWith("photo-evidence-derivatives/")) return
        if (!relativePath.startsWith("photo-derivatives/")) {
            throw IOException("Path turunan foto tidak valid.")
        }
        val derivative = resolvePrivatePath(relativePath)
        if (derivative.exists() && !derivative.delete()) {
            throw IOException("Cache watermark foto tidak dapat dihapus.")
        }
    }


    suspend fun currentProductPdf(
        context: Context,
        reportId: String,
        expectedAttemptId: String,
    ): CurrentProductPdf = withContext(Dispatchers.IO) {
        readCurrentProductPdf(context, database, templateStore, this@PhotoRepository, reportId, expectedAttemptId)
    }

    data class EvidencePackageResult(
        val file: File,
        val pdfSha256: String,
        val signerFingerprint: String,
    )

    suspend fun evidencePackageBlocker(reportId: String): String? {
        val states = evidenceStatesForReport(reportId)
        return states.values.firstNotNullOfOrNull(::evidencePackageProblem)
    }

    private fun evidencePackageProblem(state: String?): String? = when (state) {
        EVIDENCE_HIDDEN -> "Koordinat disembunyikan di laporan ini. Paket bukti tidak tersedia."
        "GPS_REVOKED" -> "Izin GPS dicabut. Simpan PDF tanpa koordinat. Paket bukti tidak tersedia untuk foto ini."
        "BROKEN" -> "Salinan tersegel hilang atau berubah. Periksa foto asli sebelum membuat paket bukti."
        "PENDING", "FAILED" -> "Bukti foto belum selesai disegel. Selesaikan penyegelan sebelum membuat paket bukti."
        else -> null
    }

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
        expectedAttemptId: String,
    ): EvidencePackageResult = withContext(Dispatchers.IO) {
        val reportEntity = database.reportDao().byId(reportId)
            ?.takeIf { it.deleteState == "ACTIVE" }
            ?: throw IOException("Laporan tidak tersedia untuk paket bukti.")
        val report = reportEntity.toDraft()
        val photos = photosForReport(reportId)
        val states = evidenceStatesForReport(reportId)
        val evidences = photoDao.evidenceForReport(reportId).associateBy { it.photoId }
        for (photo in photos) {
            val evidence = evidences[photo.id]
            evidencePackageProblem(states[photo.id])?.let { throw IOException(it) }
            if (evidence != null && evidence.state != "SEALED") {
                throw IOException(
                    "Bukti foto ${photo.id.take(8)} belum selesai disegel (${evidence.state}). " +
                        "Segel foto itu dulu sebelum membuat paket bukti.",
                )
            }
            if (evidence == null) {
                val source = resolvePrivatePath(photo.sourceRelativePath)
                if (!source.isFile || source.length() != photo.byteSize || sha256(source) != photo.sourceSha256) {
                    throw IOException("Foto lama hilang atau berubah. Paket bukti dibatalkan.")
                }
            } else {
                if (states[photo.id] != "SEALED" || evidence.sourceSha256 != photo.sourceSha256 ||
                    evidence.sourceBytes != photo.byteSize
                ) {
                    throw IOException("Bukti foto tidak tersedia atau izin lokasi sudah berubah. Periksa foto terlebih dahulu.")
                }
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
        // This is a detached signature for the user's exact PDF, not a
        // second export. Never silently switch to a new job while SAF is open.
        val current = currentProductPdf(context, reportId, expectedAttemptId)
        val rows = PdfEvidenceRows.build(photos, evidences)
        if (current.snapshot.report != report ||
            current.evidenceDigest != PdfEvidenceRows.digest(rows, current.pointer.snapshotSha256)
        ) throw IOException("Laporan berubah. Buat ulang PDF sebelum menyimpan paket bukti.")
        val pdfSha256 = current.sha256
        val pdfBytes = current.pdf.byteCount
        val signer = PhotoSealKey.signingKey()
        val fingerprint = PhotoSeal.fingerprint(signer.public)
        val fields = ReportManifestSeal.Fields(
            reportId = report.id,
            reportRevision = report.revision,
            templateId = report.templateId,
            templateRevision = report.templateContentRevision,
            templateDefinitionSha256 = report.templateDefinitionSha256,
            pdfSha256 = pdfSha256,
            pdfBytes = pdfBytes,
            evidenceEntries = PdfEvidenceRows.entries(rows, current.pointer.snapshotSha256),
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
            put("evidenceSchema", PdfEvidenceRows.SCHEMA)
            put("snapshotSha256", current.pointer.snapshotSha256)
            put("evidence", rows)
        }
        require(destination.canonicalFile != current.pdf.file.canonicalFile)
        destination.parentFile?.let { if (!it.exists()) it.mkdirs() }
        val staged = File.createTempFile("evidence-zip-", ".tmp", destination.parentFile ?: filesDir)
        try {
            ZipOutputStream(FileOutputStream(staged)).use { zip ->
                zip.putNextEntry(ZipEntry("report.pdf"))
                current.pdf.file.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
                zip.putNextEntry(ZipEntry("manifest.json"))
                zip.write(manifest.toString().toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            // Verify the bytes actually written, not just the earlier source
            // read. Reject mutations, cancellation, retirement and stale picks
            // before atomically replacing any previous successful package.
            val verification = staged.inputStream().use { verifyEvidencePackage(it, setOf(fingerprint)) }
            if (verification.status != ReportManifestSeal.Status.INTACT_TRUSTED) {
                throw IOException("Isi paket bukti tidak cocok dengan PDF yang dibuat.")
            }
            ReportDeletionGate.mutex.withLock {
                val checked = currentProductPdf(context, reportId, expectedAttemptId)
                if (checked.pointer != current.pointer || checked.sha256 != pdfSha256) {
                    throw IOException("PDF telah berubah. Simpan kembali paket bukti.")
                }
                currentCoroutineContext().ensureActive()
                try {
                    android.system.Os.rename(staged.absolutePath, destination.absolutePath)
                } catch (failure: android.system.ErrnoException) {
                    throw IOException("Paket bukti tidak dapat disimpan.", failure)
                }
            }
            EvidencePackageResult(destination, pdfSha256, fingerprint)
        } finally {
            staged.delete()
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
        var pdfBytes = 0L
        var manifest: org.json.JSONObject? = null
        try {
            ZipInputStream(input).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    when (entry.name) {
                        "report.pdf" -> {
                            if (pdfSha256 != null) return@withContext malformed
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
                            pdfBytes = total
                            pdfSha256 = digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
                        }
                        "manifest.json" -> {
                            if (manifest != null) return@withContext malformed
                            val bytes = java.io.ByteArrayOutputStream()
                            val buffer = ByteArray(8192)
                            while (true) {
                                val read = zip.read(buffer)
                                if (read < 0) break
                                if (bytes.size() + read > 1024 * 1024) return@withContext malformed
                                bytes.write(buffer, 0, read)
                            }
                            manifest = org.json.JSONObject(bytes.toString("UTF-8"))
                        }
                        else -> return@withContext malformed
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
        if (pdfBytes <= 0L || fields.pdfBytes != pdfBytes) {
            return@withContext ReportManifestSeal.Verification(ReportManifestSeal.Status.PDF_MISMATCH)
        }
        try {
            if (parsed.getInt("formatVersion") != ReportManifestSeal.FORMAT_VERSION) return@withContext malformed
            val snapshot = if (parsed.has("evidenceSchema")) {
                if (parsed.getInt("evidenceSchema") != PdfEvidenceRows.SCHEMA) return@withContext malformed
                parsed.getString("snapshotSha256")
            } else {
                if (parsed.has("snapshotSha256")) return@withContext malformed
                null // Legacy: only the six original evidence columns were signed.
            }
            if (PdfEvidenceRows.entries(parsed.getJSONArray("evidence"), snapshot) != fields.evidenceEntries) {
                return@withContext ReportManifestSeal.Verification(ReportManifestSeal.Status.INVALID_SIGNATURE)
            }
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
            val current = checkNotNull(currentPhoto(photo))
            val report = checkNotNull(database.reportDao().byId(current.reportId))
            check(report.deleteState == "ACTIVE")
            val source = resolvePrivatePath(current.sourceRelativePath)
            check(source.isFile && source.length() == current.byteSize && sha256(source) == current.sourceSha256)
            val evidence = photoDao.evidenceForPhoto(current.id)
            if (evidence != null && mustRedact(report, evidence)) {
                throw IOException(
                    if (evidence.state == EVIDENCE_REVOKED) "Izin GPS dicabut. Salinan segel lama tidak dapat dibagikan."
                    else "Koordinat disembunyikan. Salinan tersegel dengan GPS tidak dapat dibagikan.",
                )
            }
            if (current.sourceKind == "ANNOTATION") {
                check(evidence == null && current.mimeType == "image/jpeg")
                source.copyTo(scratch, overwrite = true)
                check(sha256(scratch) == current.sourceSha256)
            } else if (evidence?.state == "SEALED") {
                val status = verifyEvidence(current.id)?.status
                check(status == PhotoEvidenceSeal.Status.INTACT_UNKNOWN_SIGNER ||
                    status == PhotoEvidenceSeal.Status.INTACT_TRUSTED
                ) { "Integritas foto tersegel tidak dapat dikonfirmasi." }
                checkedDerivative(evidence).copyTo(scratch, overwrite = true)
                check(sha256(scratch) == evidence.derivativeSha256)
            } else {
                val config = ReportPhotoWatermarkConfigJson.decode(
                    evidence?.watermarkConfigJson ?: report.photoWatermarkConfigJson,
                )
                val lines = evidence?.let { displayLines(report, it) } ?: watermarkLines(report, current, config)
                check(writeWatermarkDerivative(current, lines, scratch, config.style))
            }
            check(isDisplayCurrent(report, evidence)) { "Izin foto berubah. Coba lagi." }
            write(scratch)
        }

    private suspend fun isDisplayCurrent(report: ReportEntity, evidence: PhotoEvidenceEntity?): Boolean {
        val latest = database.reportDao().byId(report.id) ?: return false
        if (latest.deleteState != "ACTIVE") return false
        if (evidence == null) return reportSettingsFingerprint(latest) == reportSettingsFingerprint(report)
        val now = photoDao.evidenceForPhoto(evidence.photoId) ?: return false
        return now.evidenceId == evidence.evidenceId && mustRedact(latest, now) == mustRedact(report, evidence)
    }

    private suspend fun guardedBitmap(
        bitmap: Bitmap?,
        report: ReportEntity,
        evidence: PhotoEvidenceEntity?,
    ): Bitmap? {
        if (bitmap == null) return null
        var delivered = false
        try {
            delivered = isDisplayCurrent(report, evidence)
            return if (delivered) bitmap else null
        } finally {
            if (!delivered) bitmap.recycle()
        }
    }

    suspend fun thumbnail(photo: PhotoEntity): Bitmap? = withContext(Dispatchers.IO) {
        val current = currentPhoto(photo) ?: return@withContext null
        val report = database.reportDao().byId(current.reportId) ?: return@withContext null
        if (report.deleteState != "ACTIVE") return@withContext null
        val evidence = photoDao.evidenceForPhoto(current.id)
        if (current.sourceKind == "ANNOTATION") {
            val source = resolvePrivatePath(current.sourceRelativePath)
            if (evidence != null || !source.isFile || source.length() != current.byteSize ||
                sha256(source) != current.sourceSha256
            ) return@withContext null
            return@withContext decodeSampledFile(source, 0, THUMBNAIL_EDGE)
        }
        if (evidence?.state == "SEALED" && !mustRedact(report, evidence)) {
            val file = try {
                checkedDerivative(evidence)
            } catch (_: IOException) {
                return@withContext null // An absent signed derivative is not a legacy photo.
            }
            val sealedPath = checkNotNull(evidence.derivativeRelativePath)
            if (current.derivativeRelativePath != sealedPath) {
                // Repair old releases that cleared only the link on a cosmetic edit.
                database.withTransaction {
                    if (photoDao.evidenceForPhoto(current.id)?.state == "SEALED") {
                        photoDao.saveDerivativeIfSettingsMatch(
                            report.id, current.id, sealedPath, report.photoWatermarkConfigJson,
                            report.allowDeviceGps, report.readExifGps, report.watermarkGps,
                        )
                    }
                }
            }
            return@withContext guardedBitmap(decodeSampledFile(file, 0, THUMBNAIL_EDGE), report, evidence)
        }
        val config = ReportPhotoWatermarkConfigJson.decode(
            evidence?.watermarkConfigJson ?: report.photoWatermarkConfigJson,
        )
        if (evidence == null) require(report.photoWatermarkConfigVersion == config.version) {
            "Versi konfigurasi watermark laporan tidak cocok."
        }
        val lines = evidence?.let { displayLines(report, it) } ?: watermarkLines(report, current, config)
        val path = derivativeRelativePath(report.id, current, lines, config.style)
        val file = resolvePrivatePath(path)
        val cached = if (file.isFile) decodeSampledFile(file, 0, THUMBNAIL_EDGE) else null
        val bitmap = cached ?: run {
            if (!writeWatermarkDerivative(current, lines, file, config.style)) return@withContext null
            decodeSampledFile(file, 0, THUMBNAIL_EDGE) ?: return@withContext null
        }
        val linked = photoDao.saveDerivativeIfSettingsMatch(
            report.id, current.id, path, report.photoWatermarkConfigJson,
            report.allowDeviceGps, report.readExifGps, report.watermarkGps,
        )
        if (linked == 1) {
            current.derivativeRelativePath?.takeIf { it != path && it.startsWith("photo-derivatives/") }
                ?.let(::deleteDerivative)
        } else {
            // A seal won the race or consent changed; never resurrect the stale link.
            file.delete()
        }
        guardedBitmap(bitmap, report, evidence)
    }

    private suspend fun decodeEvidenceBitmap(
        report: ReportEntity,
        photo: PhotoEntity,
        evidence: PhotoEvidenceEntity,
        maxEdge: Int,
    ): Bitmap? {
        val bitmap = if (evidence.state == "SEALED" && !mustRedact(report, evidence)) {
            decodeSampledFile(checkedDerivative(evidence), 0, maxEdge)
        } else {
            // PENDING/FAILED rows and explicitly retired GPS proofs are not sealed.
            // Their visible preview is derived in memory with the frozen style; it
            // never replaces the proof, and layout never overlays a second stamp.
            val config = ReportPhotoWatermarkConfigJson.decode(evidence.watermarkConfigJson)
            val source = decodeSampledFile(
                resolvePrivatePath(photo.sourceRelativePath), photo.orientationDegrees, maxEdge,
            ) ?: return null
            val mutable = try {
                source.copy(Bitmap.Config.ARGB_8888, true)
            } finally {
                source.recycle()
            } ?: return null
            try {
                PhotoWatermarkRenderer.draw(
                    Canvas(mutable), LayoutRect(0f, 0f, mutable.width.toFloat(), mutable.height.toFloat()),
                    displayLines(report, evidence), config.style,
                )
                mutable
            } catch (failure: Throwable) {
                mutable.recycle()
                throw failure
            }
        }
        return guardedBitmap(bitmap, report, evidence)
    }

    /** Uses the same checked evidence as the viewer. Caller owns and recycles the bitmap. */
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
        val edge = maxEdgePixels.coerceIn(THUMBNAIL_EDGE, MAX_PDF_EXPORT_EDGE)
        return runBlocking {
            // A gallery selection can be an old, report-first asset on the very first
            // launch after v11. Resolve its true storage context before the quick
            // camera has ever been opened. Never synthesize a proof for a picker row.
            val current = if (photo.reportId == QUICK_PHOTO_ID) {
                currentPhoto(photo)?.takeIf {
                    it.sourceRelativePath == photo.sourceRelativePath &&
                        it.sourceSha256 == photo.sourceSha256 && it.byteSize == photo.byteSize
                } ?: throw IOException("Foto tidak tersedia di galeri.")
            } else photo
            val evidence = photoDao.evidenceForPhoto(current.id)
            if (evidence == null) {
                // Legacy sources alone get their stamp from the layout.
                decodeSampledFile(source, photo.orientationDegrees, edge)
            } else {
                val report = database.reportDao().byId(current.reportId)?.takeIf { it.deleteState == "ACTIVE" }
                    ?: throw IOException("Laporan tidak tersedia.")
                decodeEvidenceBitmap(report, current, evidence, edge)
            }
        } ?: throw IOException("Salinan foto tidak dapat dibaca. Coba muat ulang laporan.")
    }

    /**
     * Annotation is a different, visibly marked asset. Use a checked, bounded raster,
     * never the picker URI. Strip EXIF and location lines even if consent is currently
     * on: a flat, long-lived edited copy cannot follow a future GPS withdrawal.
     * Do not accept a broken, hidden, retired or unfinished proof as new evidence.
     */
    internal suspend fun annotationFrame(photo: PhotoEntity): Bitmap = withContext(Dispatchers.IO) {
        val current = checkNotNull(currentPhoto(photo))
        val report = checkNotNull(database.reportDao().byId(current.reportId))
        check(report.deleteState == "ACTIVE" && current.sourceSha256 == photo.sourceSha256)
        val source = resolvePrivatePath(current.sourceRelativePath)
        check(source.isFile && source.length() == current.byteSize && sha256(source) == current.sourceSha256)
        val proof = photoDao.evidenceForPhoto(current.id)
        if (proof == null) {
            // Legacy / already annotated source. The decoder drops source EXIF.
            return@withContext checkNotNull(decodeSampledFile(source, current.orientationDegrees, MAX_PREVIEW_IMAGE_EDGE))
        }
        require(proof.state == "SEALED" && !mustRedact(report, proof)) {
            "Foto belum tersegel atau izin lokasi berubah. Salinan anotasi belum dapat dibuat."
        }
        val verification = verifyEvidence(current.id)?.status
        check(verification == PhotoEvidenceSeal.Status.INTACT_TRUSTED ||
            verification == PhotoEvidenceSeal.Status.INTACT_UNKNOWN_SIGNER)
        val lines = decodeWatermarkLines(proof.watermarkLinesJson)
        if (proof.locationSource == null && lines.none(gpsLine::matches)) {
            return@withContext checkNotNull(decodeEvidenceBitmap(report, current, proof, MAX_PREVIEW_IMAGE_EDGE))
        }
        val bitmap = checkNotNull(decodeSampledFile(source, current.orientationDegrees, MAX_PREVIEW_IMAGE_EDGE))
        val clean = try { checkNotNull(bitmap.copy(Bitmap.Config.ARGB_8888, true)) } finally { bitmap.recycle() }
        try {
            val style = ReportPhotoWatermarkConfigJson.decode(proof.watermarkConfigJson).style
            PhotoWatermarkRenderer.draw(
                Canvas(clean), LayoutRect(0f, 0f, clean.width.toFloat(), clean.height.toFloat()),
                lines.filterNot(gpsLine::matches), style,
            )
            check(isDisplayCurrent(report, proof))
            clean
        } catch (failure: Throwable) {
            clean.recycle()
            throw failure
        }
    }

    /** The same historical raster is used by preview and export, even after a style change. */
    suspend fun previewBitmap(photo: PhotoEntity, maxEdgePixels: Int): Bitmap? = withContext(Dispatchers.IO) {
        val current = currentPhoto(photo) ?: return@withContext null
        val report = database.reportDao().byId(current.reportId) ?: return@withContext null
        if (report.deleteState != "ACTIVE") return@withContext null
        val edge = maxEdgePixels.coerceIn(THUMBNAIL_EDGE, MAX_PREVIEW_IMAGE_EDGE)
        val evidence = photoDao.evidenceForPhoto(current.id)
        if (evidence == null) {
            val source = resolvePrivatePath(current.sourceRelativePath)
            if (current.sourceKind == "ANNOTATION" && (!source.isFile || source.length() != current.byteSize ||
                    sha256(source) != current.sourceSha256)
            ) return@withContext null
            decodeSampledFile(source, current.orientationDegrees, edge)
        } else {
            try {
                decodeEvidenceBitmap(report, current, evidence, edge)
            } catch (_: IOException) {
                null
            }
        }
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
        val modernImport = photo.sourceKind == "PICKER_IMPORT" && config.style.design != StampDesign.LEGACY
        val origin = when {
            !modernImport -> ""
            photo.captureTimeUtcEpochMs != null -> "EXIF · "
            else -> "Impor · "
        }
        val date = origin + if (modernImport) {
            SimpleDateFormat(config.style.datePattern.pattern, Locale.forLanguageTag("id-ID")).format(Date(timestamp))
        } else SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date(timestamp))
        val time = (if (config.includeDate) "" else origin) + if (modernImport && config.style.clock12) {
            SimpleDateFormat("hh:mm a", Locale.US).format(Date(timestamp))
        } else SimpleDateFormat("HH:mm", Locale.ROOT).format(Date(timestamp))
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
            // Legacy cache keys stay valid; v2 includes typography, geometry and immutable logo.
            if (style.design != StampDesign.LEGACY || style.catalogLayout || style.evidenceCode != null) {
                append(style.toJsonOverride().toString()).append(0.toChar())
            }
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
