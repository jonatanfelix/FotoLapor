package com.fotolapor.poc.report

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import androidx.room.withTransaction
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.ReportDatabase
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal object ReportDeletionGate {
    val mutex = Mutex()

    suspend fun requireExportable(context: Context, databaseName: String, reportId: String) {
        val database = ReportDatabase.open(context.applicationContext, databaseName)
        try {
            val report = database.reportDao().byId(reportId)
                ?: throw IllegalStateException("Laporan tidak tersedia untuk ekspor.")
            check(report.deleteState == ACTIVE_DELETE_STATE) {
                "Laporan sedang dihapus dan tidak dapat diekspor."
            }
            check(database.photoDao().photosPendingDeletion(reportId).isEmpty()) {
                "Penghapusan foto belum selesai; ekspor belum dapat dimulai."
            }
        } finally {
            database.close()
        }
    }

    private const val ACTIVE_DELETE_STATE = "ACTIVE"
}

internal class ReportDeletionCoordinator(
    context: Context,
    private val database: ReportDatabase,
    private val databaseName: String,
    private val activeReportStore: PreferenceActiveReportStore,
    private val workManager: WorkManager = WorkManager.getInstance(context.applicationContext),
) {
    private val appContext = context.applicationContext
    suspend fun requestReportDeletion(reportId: String) = withContext(Dispatchers.IO) {
        ReportDeletionGate.mutex.withLock {
            validateReportId(reportId)
            database.withTransaction {
                val report = database.reportDao().byId(reportId)
                    ?: throw IllegalStateException("Laporan tidak ditemukan.")
                when (report.deleteState) {
                    "ACTIVE" -> check(
                        database.reportDao().transitionDeleteState(
                            reportId,
                            "ACTIVE",
                            "DELETE_PENDING",
                            System.currentTimeMillis(),
                        ) == 1,
                    ) { "Laporan berubah sebelum penghapusan dimulai." }
                    "DELETE_PENDING" -> Unit
                    else -> throw IllegalStateException("Status laporan tidak mendukung penghapusan.")
                }
            }
            activeReportStore.clearForDeletion(reportId)
            cancelRelatedWork(reportId)
            enqueue(reportId, null)
        }
    }

    suspend fun requestPhotoDeletion(reportId: String, photoId: String) = withContext(Dispatchers.IO) {
        ReportDeletionGate.mutex.withLock {
            validateReportId(reportId)
            require(photoId.isNotBlank() && photoId.length <= 80) { "ID foto tidak valid." }
            database.withTransaction {
                val report = database.reportDao().byId(reportId)
                    ?: throw IllegalStateException("Laporan tidak ditemukan.")
                check(report.deleteState == "ACTIVE") { "Laporan sedang dihapus." }
                val photo = database.photoDao().photoForReport(reportId, photoId)
                if (photo != null) {
                    check(database.photoDao().markDeletePending(reportId, photoId) == 1) {
                        "Foto berubah sebelum penghapusan dimulai."
                    }
                    check(
                        database.reportDao().recordPhotoMutation(
                            reportId,
                            System.currentTimeMillis(),
                            null,
                        ) == 1,
                    ) { "Laporan berubah sebelum foto ditandai untuk dihapus." }
                } else {
                    val alreadyPending = database.photoDao().photosPendingDeletion(reportId)
                        .any { it.id == photoId }
                    check(alreadyPending) { "Foto tidak ditemukan." }
                }
            }
            cancelRelatedWork(reportId)
            enqueue(reportId, photoId)
        }
    }

    suspend fun retryPending(reportId: String, photoId: String? = null) = withContext(Dispatchers.IO) {
        ReportDeletionGate.mutex.withLock {
            validateReportId(reportId)
            val report = database.reportDao().byId(reportId)
                ?: return@withLock
            if (report.deleteState == "DELETE_PENDING") {
                activeReportStore.clearForDeletion(reportId)
                cancelRelatedWork(reportId)
                enqueue(reportId, null)
                return@withLock
            }
            val pending = database.photoDao().photosPendingDeletion(reportId)
                .any { photoId == null || it.id == photoId }
            check(report.deleteState == "ACTIVE" && pending) {
                "Tidak ada penghapusan tertunda untuk dicoba ulang."
            }
            cancelRelatedWork(reportId)
            if (photoId == null) {
                database.photoDao().photosPendingDeletion(reportId).forEach { enqueue(reportId, it.id) }
            } else {
                enqueue(reportId, photoId)
            }
        }
    }

    suspend fun recoverPending() = withContext(Dispatchers.IO) {
        val reportsPending = database.reportDao().reportsPendingDeletion().map { it.id }.toSet()
        val photosPending = database.photoDao().allPhotosPendingDeletion()
            .filterNot { it.reportId in reportsPending }
            .groupBy(PhotoEntity::reportId)
        (reportsPending + photosPending.keys).forEach { reportId ->
            ReportDeletionGate.mutex.withLock {
                if (reportId in reportsPending) activeReportStore.clearForDeletion(reportId)
                cancelRelatedWork(reportId)
                if (reportId in reportsPending) {
                    enqueue(reportId, null)
                } else {
                    photosPending[reportId].orEmpty().forEach { enqueue(reportId, it.id) }
                }
            }
        }
    }

    private suspend fun cancelRelatedWork(reportId: String) {
        workManager.cancelUniqueWork(ProductPdfExportCoordinator.uniqueWorkName(reportId)).result.get()
    }

    private suspend fun enqueue(reportId: String, photoId: String?) {
        val request = OneTimeWorkRequestBuilder<ReportDeletionWorker>()
            .setInputData(
                workDataOf(
                    ReportDeletionWorker.KEY_REPORT_ID to reportId,
                    ReportDeletionWorker.KEY_PHOTO_ID to photoId,
                    ReportDeletionWorker.KEY_DATABASE_NAME to databaseName,
                ),
            )
            .addTag(ReportDeletionWorker.tag(reportId))
            .build()
        workManager.enqueueUniqueWork(
            ReportDeletionWorker.uniqueWorkName(reportId),
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request,
        ).result.get()
    }

    private fun validateReportId(reportId: String) {
        require(reportId.matches(Regex("[A-Za-z0-9_-]{1,80}"))) { "ID laporan tidak valid." }
    }
}

internal class ReportDeletionWorker(
    appContext: Context,
    parameters: WorkerParameters,
) : CoroutineWorker(appContext, parameters) {
    override suspend fun doWork(): Result {
        val reportId = inputData.getString(KEY_REPORT_ID) ?: return failure(ERROR_INVALID_REQUEST)
        val databaseName = inputData.getString(KEY_DATABASE_NAME) ?: return failure(ERROR_INVALID_REQUEST)
        if (!reportId.matches(Regex("[A-Za-z0-9_-]{1,80}")) ||
            !databaseName.matches(Regex("[A-Za-z0-9_.-]{1,120}")) || databaseName.contains("..")
        ) return failure(ERROR_INVALID_REQUEST)

        val database = try {
            ReportDatabase.open(applicationContext, databaseName)
        } catch (_: Exception) {
            return failure(ERROR_DATABASE)
        }
        try {
            val report = try {
                database.reportDao().byId(reportId)
            } catch (_: Exception) {
                return failure(ERROR_DATABASE)
            } ?: return Result.success()
            val photoId = inputData.getString(KEY_PHOTO_ID)
            val cleaner = ReportDeletionFileCleaner(applicationContext)
            val workManager = WorkManager.getInstance(applicationContext)
            val destinationStore = ProductPdfDestinationStore(
                File(applicationContext.filesDir, "product-pdf-destinations"),
            )

            return try {
                if (report.deleteState == DELETE_PENDING) {
                    if (relatedWorkRunning(workManager, destinationStore, reportId)) return Result.retry()
                    cleaner.deleteReport(reportId, database.photoDao().photosForReport(reportId))
                    database.withTransaction {
                        val latest = database.reportDao().byId(reportId) ?: return@withTransaction
                        if (latest.deleteState != DELETE_PENDING) return@withTransaction
                        database.photoDao().deleteAllForReport(reportId)
                        check(database.reportDao().deletePendingReport(reportId) == 1) {
                            "Laporan berubah sebelum penghapusan selesai."
                        }
                    }
                    check(database.reportDao().byId(reportId) == null) {
                        "Tombstone laporan belum terhapus setelah verifikasi file."
                    }
                    Result.success()
                } else if (report.deleteState == ACTIVE && photoId != null) {
                    val photo = database.photoDao().photosPendingDeletion(reportId)
                        .firstOrNull { it.id == photoId } ?: return Result.success()
                    if (relatedWorkRunning(workManager, destinationStore, reportId)) return Result.retry()
                    cleaner.deletePhoto(reportId, photo)
                    database.withTransaction {
                        val latest = database.reportDao().byId(reportId) ?: return@withTransaction
                        if (latest.deleteState != ACTIVE) return@withTransaction
                        val pending = database.photoDao().photosPendingDeletion(reportId)
                            .firstOrNull { it.id == photoId } ?: return@withTransaction
                        check(database.photoDao().deletePendingPhoto(reportId, photoId) == 1) {
                            "Foto berubah sebelum penghapusan selesai."
                        }
                        check(
                            database.reportDao().recordPhotoMutation(
                                reportId,
                                System.currentTimeMillis(),
                                null,
                            ) == 1,
                        ) { "Laporan berubah sebelum penghapusan foto selesai." }
                    }
                    Result.success()
                } else {
                    Result.success()
                }
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failure(ERROR_FILE_CLEANUP)
            }
        } finally {
            database.close()
        }
    }

    private suspend fun relatedWorkRunning(
        workManager: WorkManager,
        destinationStore: ProductPdfDestinationStore,
        reportId: String,
    ): Boolean {
        val exports = workManager.getWorkInfosForUniqueWork(
            ProductPdfExportCoordinator.uniqueWorkName(reportId),
        ).get()
        if (exports.any { !it.state.isFinished }) return true
        return destinationStore.jobIdsForReport(reportId).any { jobId ->
            workManager.getWorkInfosForUniqueWork(
                ProductPdfDestinationCoordinator.uniqueWorkName(reportId, jobId),
            ).get().any { !it.state.isFinished }
        }
    }

    private fun failure(code: String): Result = Result.failure(workDataOf(KEY_ERROR_CODE to code))

    companion object {
        const val KEY_REPORT_ID = "report_id"
        const val KEY_PHOTO_ID = "photo_id"
        const val KEY_DATABASE_NAME = "database_name"
        const val KEY_ERROR_CODE = "error_code"
        const val ERROR_INVALID_REQUEST = "INVALID_DELETION_REQUEST"
        const val ERROR_DATABASE = "DELETION_DATABASE_FAILURE"
        const val ERROR_FILE_CLEANUP = "DELETION_FILE_CLEANUP_FAILURE"
        private const val DELETE_PENDING = "DELETE_PENDING"
        private const val ACTIVE = "ACTIVE"

        fun uniqueWorkName(reportId: String) = "report-deletion-$reportId"
        fun tag(reportId: String) = "report-deletion-tag-$reportId"
    }
}

internal class ReportDeletionFileCleaner(private val context: Context) {
    private val filesRoot = context.applicationContext.filesDir.canonicalFile
    private val cacheRoot = context.applicationContext.cacheDir.canonicalFile
    private val exportJobs = ProductPdfExportJobStore(File(filesRoot, "product-pdf-jobs"))
    private val destinations = ProductPdfDestinationStore(
        File(filesRoot, "product-pdf-destinations"),
    )

    fun deleteReport(reportId: String, photos: List<PhotoEntity> = emptyList()) {
        validateReportId(reportId)
        deleteOwnedTree(filesRoot, "photos/$reportId")
        deleteOwnedTree(filesRoot, "photo-derivatives/$reportId")
        photos.forEach { photo ->
            photo.derivativeRelativePath
                ?.takeIf { it.startsWith("photo-evidence-derivatives/") }
                ?.let { deleteEvidenceDerivative(photo.id, it) }
        }
        deleteExportArtifacts(reportId)
        verifyReportFilesAbsent(reportId, photos)
    }

    fun deletePhoto(reportId: String, photo: PhotoEntity) {
        validateReportId(reportId)
        require(photo.reportId == reportId && photo.id.isNotBlank()) { "Foto tidak cocok dengan laporan." }
        deletePhotoFile(reportId, photo.sourceRelativePath, "photos")
        photo.derivativeRelativePath?.let { relativePath ->
            if (relativePath.startsWith("photo-evidence-derivatives/")) {
                deleteEvidenceDerivative(photo.id, relativePath)
            } else {
                deletePhotoFile(reportId, relativePath, "photo-derivatives")
            }
        }
        deleteExportArtifacts(reportId)
        verifyPhotoAbsent(reportId, photo)
    }

    fun verifyPhotoAbsent(reportId: String, photo: PhotoEntity) {
        validateReportId(reportId)
        require(photo.reportId == reportId) { "Foto tidak cocok dengan laporan." }
        require(!File(filesRoot, photo.sourceRelativePath).exists()) {
            "Salinan foto asli FotoLapor masih tersedia setelah pembersihan."
        }
        photo.derivativeRelativePath?.let { relativePath ->
            require(!File(filesRoot, relativePath).exists()) {
                "Gambar turunan FotoLapor masih tersedia setelah pembersihan."
            }
        }
        verifyExportArtifactsAbsent(reportId)
    }

    private fun deleteExportArtifacts(reportId: String) {
        exportJobs.deleteArtifactsForReport(reportId)
        destinations.deleteArtifactsForReport(reportId)
        deleteOwnedTree(filesRoot, "product-pdf-destinations/pdfs/$reportId")
        deleteOwnedTree(cacheRoot, "fotolapor-exports/$reportId")
        verifyExportArtifactsAbsent(reportId)
    }

    private fun verifyExportArtifactsAbsent(reportId: String) {
        check(!File(cacheRoot, "fotolapor-exports/$reportId").exists())
        check(!File(filesRoot, "product-pdf-destinations/pdfs/$reportId").exists())
        check(destinations.jobIdsForReport(reportId).isEmpty())
        check(!File(filesRoot, "product-pdf-jobs/latest/$reportId.json").exists())
        check(exportJobs.snapshotJobIdsForReport(reportId).isEmpty())
    }

    private fun verifyReportFilesAbsent(reportId: String, photos: List<PhotoEntity> = emptyList()) {
        check(!File(filesRoot, "photos/$reportId").exists())
        check(!File(filesRoot, "photo-derivatives/$reportId").exists())
        photos.forEach { photo ->
            photo.derivativeRelativePath
                ?.takeIf { it.startsWith("photo-evidence-derivatives/") }
                ?.let { relativePath ->
                    check(!File(filesRoot, relativePath).exists()) {
                        "Turunan segel bukti masih tersedia setelah laporan dihapus."
                    }
                }
        }
        verifyExportArtifactsAbsent(reportId)
    }

    private fun deletePhotoFile(reportId: String, relativePath: String, expectedDirectory: String) {
        val segments = relativePath.split('/')
        if (segments.size != 3 || segments[0] != expectedDirectory || segments[1] != reportId ||
            segments[2].isBlank() || segments[2] == "." || segments[2] == ".."
        ) throw IOException("Path foto tidak berada di direktori privat FotoLapor yang diizinkan.")
        val parent = File(filesRoot, "$expectedDirectory/$reportId").canonicalFile
        ensureInside(filesRoot, parent)
        val file = File(parent, segments[2])
        deleteDirectFile(parent, file)
    }

    private fun deleteEvidenceDerivative(photoId: String, relativePath: String) {
        val segments = relativePath.split('/')
        if (segments.size != 2 || segments[0] != "photo-evidence-derivatives" ||
            segments[1] != "$photoId.jpg"
        ) throw IOException("Path turunan segel tidak berada di direktori privat FotoLapor yang diizinkan.")
        val parent = File(filesRoot, "photo-evidence-derivatives").canonicalFile
        ensureInside(filesRoot, parent)
        deleteDirectFile(parent, File(parent, segments[1]))
    }

    private fun deleteOwnedTree(root: File, relativePath: String) {
        val canonicalRoot = root.canonicalFile
        val target = File(canonicalRoot, relativePath)
        val canonicalTarget = target.canonicalFile
        ensureInside(canonicalRoot, canonicalTarget)
        if (canonicalTarget.path != target.absoluteFile.path) {
            throw IOException("Folder FotoLapor mengandung path redirect yang tidak aman.")
        }
        if (!canonicalTarget.exists()) return
        deleteTreeContents(canonicalRoot, canonicalTarget)
        if (!canonicalTarget.delete() && canonicalTarget.exists()) {
            throw IOException("Folder privat FotoLapor tidak dapat dihapus.")
        }
        if (canonicalTarget.exists()) throw IOException("Folder privat FotoLapor masih tersedia.")
    }

    private fun deleteTreeContents(root: File, directory: File) {
        val children = directory.listFiles() ?: throw IOException("Isi folder privat FotoLapor tidak dapat dibaca.")
        children.forEach { child ->
            val canonicalChild = child.canonicalFile
            ensureInside(root, canonicalChild)
            if (child.isDirectory) {
                if (canonicalChild.parentFile != directory.canonicalFile) {
                    throw IOException("Folder privat FotoLapor mengarah ke folder lain.")
                }
                deleteTreeContents(root, child)
            } else if (!child.isFile) {
                throw IOException("Jenis file privat FotoLapor tidak didukung untuk dihapus.")
            }
            if (!child.delete() && child.exists()) throw IOException("File privat FotoLapor tidak dapat dihapus.")
        }
    }

    private fun deleteDirectFile(parent: File, file: File) {
        val canonicalParent = parent.canonicalFile
        val canonicalFile = file.canonicalFile
        ensureInside(filesRoot, canonicalFile)
        if (canonicalFile.parentFile != canonicalParent) {
            throw IOException("File privat FotoLapor mengarah ke lokasi yang tidak diizinkan.")
        }
        if (file.exists() && !file.delete() && file.exists()) {
            throw IOException("File privat FotoLapor tidak dapat dihapus.")
        }
        if (file.exists()) throw IOException("File privat FotoLapor masih tersedia.")
    }

    private fun ensureInside(root: File, file: File) {
        val canonicalRoot = root.canonicalFile
        val canonicalFile = file.canonicalFile
        if (!canonicalFile.path.startsWith(canonicalRoot.path + File.separator)) {
            throw IOException("File privat FotoLapor berada di luar direktori yang diizinkan.")
        }
    }

    private fun validateReportId(reportId: String) {
        require(reportId.matches(Regex("[A-Za-z0-9_-]{1,80}"))) { "ID laporan tidak valid." }
    }
}
