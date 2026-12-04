package com.fotolapor.poc.report.data

import com.fotolapor.poc.report.BuiltInTemplates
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
import java.util.Date
import java.util.concurrent.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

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

    @Query("UPDATE photos SET sortOrder = -sortOrder - 1 WHERE reportId = :reportId AND deleteState = 'ACTIVE'")
    suspend fun stageManualOrder(reportId: String): Int

    @Query("UPDATE photos SET sortOrder = :sortOrder WHERE reportId = :reportId AND id = :photoId AND deleteState = 'ACTIVE'")
    suspend fun updateSortOrder(reportId: String, photoId: String, sortOrder: Int): Int
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(photo: PhotoEntity): Long

    @Query("SELECT * FROM photos WHERE reportId = :reportId AND deleteState = 'ACTIVE' ORDER BY sortOrder DESC LIMIT 1")
    suspend fun latestForReport(reportId: String): PhotoEntity?
}
internal class PhotoRepository(
    private val database: ReportDatabase,
    private val filesDir: File,
    private val photoDao: PhotoDao = database.photoDao(),
    private val hasFineLocationPermission: () -> Boolean = { false },
    private val templateStore: TemplateDocumentStore? = null,
) {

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
                    )
                    photoDao.insert(photo)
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
        return requireNotNull(committedResult)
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

        photoDao.photosForReport(reportId)
            .mapNotNull(PhotoEntity::derivativeRelativePath)
            .forEach(::deleteDerivative)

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
        if (!relativePath.startsWith("photo-derivatives/")) {
            throw IOException("Path turunan foto tidak valid.")
        }
        val derivative = resolvePrivatePath(relativePath)
        if (derivative.exists() && !derivative.delete()) {
            throw IOException("Cache watermark foto tidak dapat dihapus.")
        }
    }


    /** Builds a fresh sharing copy without copying EXIF metadata from the original. */
    suspend fun sealSharingPhoto(photo: PhotoEntity, scratch: File, write: (File) -> Unit) =
        withContext(Dispatchers.IO) {
            val current = checkNotNull(photoDao.photoForReport(photo.reportId, photo.id))
            val report = checkNotNull(database.reportDao().byId(current.reportId))
            check(report.deleteState == "ACTIVE")
            val config = ReportPhotoWatermarkConfigJson.decode(report.photoWatermarkConfigJson)
            check(config.version == report.photoWatermarkConfigVersion)
            val source = resolvePrivatePath(current.sourceRelativePath)
            check(source.isFile && source.length() == current.byteSize && sha256(source) == current.sourceSha256)
            check(writeWatermarkDerivative(current, watermarkLines(report, current, config), scratch, config.style))
            write(scratch)
        }

    suspend fun thumbnail(photo: PhotoEntity): Bitmap? = withContext(Dispatchers.IO) {
        val current = photoDao.photoForReport(photo.reportId, photo.id) ?: return@withContext null
        val report = database.reportDao().byId(photo.reportId) ?: return@withContext null
        if (report.deleteState != "ACTIVE") return@withContext null
        val config = ReportPhotoWatermarkConfigJson.decode(report.photoWatermarkConfigJson)
        require(report.photoWatermarkConfigVersion == config.version) {
            "Versi konfigurasi watermark laporan tidak cocok."
        }
        val lines = watermarkLines(report, current, config)
        val relativePath = derivativeRelativePath(report.id, current, lines, config.style)
        val derivative = resolvePrivatePath(relativePath)
        if (derivative.isFile) {
            decodeSampledFile(derivative, 0, THUMBNAIL_EDGE)?.let { cached ->
                if (current.derivativeRelativePath == relativePath) return@withContext cached
                check(photoDao.saveDerivative(report.id, current.id, relativePath) == 1) {
                    "Turunan watermark foto tidak dapat disimpan."
                }
                current.derivativeRelativePath?.takeIf { it != relativePath }?.let(::deleteDerivative)
                return@withContext cached
            }
            if (!derivative.delete()) throw IOException("Cache watermark foto rusak dan tidak dapat dihapus.")
        }
        if (!writeWatermarkDerivative(current, lines, derivative, config.style)) return@withContext null
        check(photoDao.saveDerivative(report.id, current.id, relativePath) == 1) {
            "Turunan watermark foto tidak dapat disimpan."
        }
        current.derivativeRelativePath?.takeIf { it != relativePath }?.let(::deleteDerivative)
        decodeSampledFile(derivative, 0, THUMBNAIL_EDGE)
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
