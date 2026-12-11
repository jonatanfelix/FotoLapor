package com.fotolapor.poc.report

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.PhotoPlacementJson
import com.fotolapor.poc.report.data.PhotoRepository
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportDraft
import com.fotolapor.poc.report.data.ReportRepository
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ProductPdfExportRecoveryInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val token = androidx.test.platform.app.InstrumentationRegistry.getArguments()
        .getString("story19RecoveryToken") ?: UUID.randomUUID().toString().replace("-", "")
    private val reportId = "story19_$token"
    private val databaseName = "story19_$token.db"
    private val activeKey = "story19_active_$token"
    private val workManager by lazy { WorkManager.getInstance(context) }
    private var preserveForProcessRestart = false
    private lateinit var database: ReportDatabase
    private lateinit var reportRepository: ReportRepository
    private lateinit var photoRepository: PhotoRepository
    private lateinit var jobStore: ProductPdfExportJobStore
    private lateinit var coordinator: ProductPdfExportCoordinator

    @Before fun setUp() {
        database = ReportDatabase.open(context, databaseName)
        reportRepository = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, activeKey))
        photoRepository = PhotoRepository(database, context.filesDir)
        jobStore = ProductPdfExportJobStore(File(context.filesDir, "product-pdf-jobs"))
        coordinator = ProductPdfExportCoordinator(
            context = context,
            store = jobStore,
            workManager = workManager,
            databaseName = databaseName,
        )
    }

    @After fun tearDown() {
        if (!preserveForProcessRestart) {
            runCatching {
                workManager.cancelUniqueWork(ProductPdfExportCoordinator.uniqueWorkName(reportId)).result.get()
            }
            database.close()
            context.deleteDatabase(databaseName)
            File(context.filesDir, "reports/$reportId").deleteRecursively()
            File(context.cacheDir, "fotolapor-exports/$reportId").deleteRecursively()
            jobStore.loadPointer(reportId)?.let { pointer ->
                File(context.filesDir, "product-pdf-jobs/snapshots/${pointer.jobId}.json").delete()
                File(context.filesDir, "product-pdf-jobs/latest/$reportId.json").delete()
            }
        } else {
            database.close()
        }
    }

    @Test fun deniedNotificationPermissionStillLeavesDurableWorkStateAndVerifiedPdf() = runBlocking {
        assumeNotificationPermissionSupported(granted = false)
        val seed = seedReport(photoCount = 1, reportNotes = "Catatan worker tersimpan")
        val originalHash = sha256(seed.originalFile)
        val pointer = coordinator.startNew(
            report = seed.report,
            compilation = seed.compilation,
            orderedPhotoSources = seed.photos,
            acceptedWarningIds = seed.compilation.warnings.map { it.id },
        )

        val finished = awaitFinished(pointer)
        assertEquals(WorkInfo.State.SUCCEEDED, finished.state)
        val persistedSnapshot = jobStore.loadSnapshot(pointer.jobId, pointer.snapshotSha256)
        assertEquals(seed.report, persistedSnapshot.report)
        assertEquals("Catatan worker tersimpan", persistedSnapshot.report.notes)
        assertEquals("Catatan worker tersimpan", persistedSnapshot.compile().snapshot.scalarValues["CATATAN"])
        assertEquals(seed.photos, persistedSnapshot.orderedPhotoSources)
        assertEquals(pointer, ProductPdfExportJobStore(File(context.filesDir, "product-pdf-jobs")).loadPointer(reportId))
        assertEquals(originalHash, sha256(seed.originalFile))
        assertValidPdf(finished, pointer)

        val reopenedStatus = withTimeout(10_000) {
            workManager.getWorkInfosByTagFlow(ProductPdfExportCoordinator.attemptTag(pointer.attemptId))
                .first { infos -> infos.any { it.id == finished.id && it.state.isFinished } }
        }
        assertEquals(WorkInfo.State.SUCCEEDED, reopenedStatus.single { it.id == finished.id }.state)
    }

    @Test fun foregroundExportUsesDataSyncServiceTypeAtRuntime() = runBlocking {
        assumeNotificationPermissionSupported(granted = true)
        assertEquals(36, Build.VERSION.SDK_INT)
        val seed = seedReport(photoCount = 50)
        val originalHash = sha256(seed.originalFile)
        val pointer = coordinator.startNew(
            report = seed.report,
            compilation = seed.compilation,
            orderedPhotoSources = seed.photos,
            acceptedWarningIds = seed.compilation.warnings.map { it.id },
        )

        assertEquals(WorkInfo.State.RUNNING, awaitProgress(pointer).state)
        var foregroundServiceEvidence = ""
        var attempts = 0
        while (attempts++ < 240) {
            val serviceDump = InstrumentationRegistry.getInstrumentation().uiAutomation
                .executeShellCommand("dumpsys activity services com.fotolapor.poc")
                .use { descriptor ->
                    ParcelFileDescriptor.AutoCloseInputStream(descriptor).bufferedReader().use { it.readText() }
                }
            foregroundServiceEvidence = serviceDump.lineSequence()
                .filter {
                    it.contains("SystemForegroundService") ||
                        it.contains("foregroundServiceType", ignoreCase = true) ||
                        it.contains("isForeground", ignoreCase = true)
                }
                .joinToString("\n")
            if (foregroundServiceEvidence.contains("SystemForegroundService") &&
                foregroundServiceEvidence.contains("isForeground=true")
            ) {
                break
            }
            val infos = workManager.getWorkInfosByTag(
                ProductPdfExportCoordinator.attemptTag(pointer.attemptId)
            ).get()
            if (infos.any { it.state.isFinished }) break
            delay(250)
        }
        assertTrue(
            "WorkManager service must be foreground during export; observed:\n$foregroundServiceEvidence",
            foregroundServiceEvidence.contains("SystemForegroundService") &&
                foregroundServiceEvidence.contains("isForeground=true"),
        )
        assertTrue(
            "Runtime service dump must show dataSync type (0x1); observed:\n$foregroundServiceEvidence",
            Regex("""(?i)(?:foregroundServiceType|types)\s*=\s*0x0*1\b""")
                .containsMatchIn(foregroundServiceEvidence),
        )
        val runtimeServiceEvidence = foregroundServiceEvidence

        val finished = awaitFinished(pointer)
        assertEquals(WorkInfo.State.SUCCEEDED, finished.state)
        assertEquals(originalHash, sha256(seed.originalFile))
        assertValidPdf(finished, pointer)
        val evidenceDirectory = requireNotNull(context.getExternalFilesDir("story-1-9"))
        assertTrue(evidenceDirectory.isDirectory || evidenceDirectory.mkdirs())
        File(evidenceDirectory, "foreground-service-runtime-type.txt").writeText(
            "api=${Build.VERSION.SDK_INT}; runtime=${finished.state}; sourceSha256Unchanged=true\n" +
                runtimeServiceEvidence,
        )

    }

    @Test fun seedLongExportAndPreserveSnapshotForProcessRestart() = runBlocking {
        val seed = seedReport(photoCount = 300)
        val pointer = coordinator.startNew(
            report = seed.report,
            compilation = seed.compilation,
            orderedPhotoSources = seed.photos,
            acceptedWarningIds = seed.compilation.warnings.map { it.id },
        )
        val running = awaitProgress(pointer)
        assertEquals(WorkInfo.State.RUNNING, running.state)
        assertEquals(pointer, jobStore.loadPointer(reportId))
        assertEquals(seed.photos, jobStore.loadSnapshot(pointer.jobId, pointer.snapshotSha256).orderedPhotoSources)
        val outputDirectory = File(context.cacheDir, "fotolapor-exports/$reportId")
        assertTrue(
            "The active renderer must have a private temporary PDF before the process is stopped",
            outputDirectory.listFiles().orEmpty().any {
                it.isFile && it.name.startsWith("fotolapor-") && it.name.endsWith(".pdf.tmp")
            },
        )
        assertTrue(outputDirectory.listFiles().orEmpty().none { it.extension == "pdf" })
        val evidenceDirectory = requireNotNull(context.getExternalFilesDir("story-1-9"))
        assertTrue(evidenceDirectory.isDirectory || evidenceDirectory.mkdirs())
        File(evidenceDirectory, "process-restart-seed-$token.txt").writeText(
            "state=${running.state}; completed=${running.progress.getInt(ProductPdfExportWorker.KEY_COMPLETED_PAGES, 0)}; " +
                "total=${running.progress.getInt(ProductPdfExportWorker.KEY_TOTAL_PAGES, 0)}; " +
                "snapshot=${pointer.snapshotSha256}; tempPdfPresent=true; finalPdfPresent=false",
        )
        preserveForProcessRestart = true
    }

    @Test fun reopenedJobHasNoPartialSuccessAndCanRetrySameSnapshot() = runBlocking {
        val pointer = requireNotNull(jobStore.loadPointer(reportId))
        val snapshot = jobStore.loadSnapshot(pointer.jobId, pointer.snapshotSha256)
        val photoRows = photoRepository.photosForReport(reportId)
        assertEquals(300, photoRows.size)
        val original = File(context.filesDir, photoRows.first().sourceRelativePath)
        val originalHash = sha256(original)
        assertEquals(photoRows.first().sourceSha256, originalHash)
        val observed = withTimeout(30_000) {
            workManager.getWorkInfosByTagFlow(ProductPdfExportCoordinator.attemptTag(pointer.attemptId))
                .first { infos -> infos.any { it.state.isFinished || it.state == WorkInfo.State.RUNNING } }
                .first { it.state.isFinished || it.state == WorkInfo.State.RUNNING }
        }
        val terminal = if (observed.state.isFinished) observed else awaitFinished(pointer)
        var retryPointer: ProductPdfExportJobPointer? = null
        val result = when (terminal.state) {
            WorkInfo.State.SUCCEEDED -> terminal
            WorkInfo.State.CANCELLED -> {
                val retry = coordinator.retry(pointer)
                retryPointer = retry
                assertEquals(pointer.jobId, retry.jobId)
                assertEquals(pointer.snapshotSha256, retry.snapshotSha256)
                awaitFinished(retry)
            }
            WorkInfo.State.FAILED -> {
                assertEquals(
                    ProductPdfExportWorker.ERROR_INTERRUPTED,
                    terminal.outputData.getString(ProductPdfExportWorker.KEY_ERROR_CODE),
                )
                val retry = coordinator.retry(pointer)
                retryPointer = retry
                assertEquals(pointer.jobId, retry.jobId)
                assertEquals(pointer.snapshotSha256, retry.snapshotSha256)
                awaitFinished(retry)
            }
            else -> throw AssertionError("Recovered export did not reach a terminal or running state.")
        }
        assertEquals(WorkInfo.State.SUCCEEDED, result.state)
        val latestPointer = requireNotNull(jobStore.loadPointer(reportId))
        assertEquals(pointer.jobId, latestPointer.jobId)
        assertEquals(pointer.snapshotSha256, latestPointer.snapshotSha256)
        assertEquals(snapshot, jobStore.loadSnapshot(latestPointer.jobId, latestPointer.snapshotSha256))
        assertEquals(photoRows, snapshot.orderedPhotoSources)
        assertEquals(originalHash, sha256(original))
        assertValidPdf(result, latestPointer)
        val evidenceDirectory = requireNotNull(context.getExternalFilesDir("story-1-9"))
        assertTrue(evidenceDirectory.isDirectory || evidenceDirectory.mkdirs())
        File(evidenceDirectory, "process-restart-recovery-$token.txt").writeText(
            "stateAfterReopen=${observed.state}; terminalBeforeRetry=${terminal.state}; " +
                "errorBeforeRetry=${terminal.outputData.getString(ProductPdfExportWorker.KEY_ERROR_CODE)}; " +
                "explicitRetry=${retryPointer != null}; finalState=${result.state}; " +
                "sameJob=${latestPointer.jobId == pointer.jobId}; " +
                "sameSnapshot=${latestPointer.snapshotSha256 == pointer.snapshotSha256}; " +
                "pageCount=${result.outputData.getInt(ProductPdfExportWorker.KEY_PAGE_COUNT, -1)}; " +
                "byteCount=${result.outputData.getLong(ProductPdfExportWorker.KEY_BYTE_COUNT, -1L)}; " +
                "sourceSha256Unchanged=${sha256(original) == originalHash}",
        )
    }

    @Test fun foregroundNotificationCancellationIsTerminalAndRetryReusesSnapshot() = runBlocking {
        assumeNotificationPermissionSupported(granted = true)
        assertEquals(
            android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            productPdfForegroundServiceType(Build.VERSION.SDK_INT),
        )
        assertEquals(0, productPdfForegroundServiceType(Build.VERSION_CODES.P))
        val seed = seedReport(photoCount = 300)
        val originalHash = sha256(seed.originalFile)
        val firstPointer = coordinator.startNew(
            report = seed.report,
            compilation = seed.compilation,
            orderedPhotoSources = seed.photos,
            acceptedWarningIds = seed.compilation.warnings.map { it.id },
        )

        val notification = awaitProgressNotification()
        val cancelAction = notification.actions.firstOrNull { it.title?.toString() == "Batalkan" }
        assertNotNull("Foreground progress notification must expose a cancel action", cancelAction)
        assertTrue(notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString().contains("Halaman"))
        val running = awaitProgress(firstPointer)
        assertTrue(running.progress.getInt(ProductPdfExportWorker.KEY_TOTAL_PAGES, 0) > 0)
        cancelAction!!.actionIntent.send()

        val cancelled = awaitFinished(firstPointer)
        assertEquals(WorkInfo.State.CANCELLED, cancelled.state)
        assertFalse(cancelled.outputData.keyValueMap.containsKey(ProductPdfExportWorker.KEY_OUTPUT_PATH))
        assertEquals(originalHash, sha256(seed.originalFile))
        assertEquals(
            seed.photos,
            jobStore.loadSnapshot(firstPointer.jobId, firstPointer.snapshotSha256).orderedPhotoSources,
        )
        assertTrue(
            "Cancellation must not leave a PDF represented as complete",
            File(context.cacheDir, "fotolapor-exports/$reportId").listFiles().orEmpty().none { it.extension == "pdf" },
        )

        val retryPointer = coordinator.retry(firstPointer)
        assertEquals(firstPointer.jobId, retryPointer.jobId)
        assertEquals(firstPointer.snapshotSha256, retryPointer.snapshotSha256)
        assertTrue(firstPointer.attemptId != retryPointer.attemptId)
        val retried = awaitFinished(retryPointer)
        assertEquals(WorkInfo.State.SUCCEEDED, retried.state)
        assertEquals(
            seed.photos,
            jobStore.loadSnapshot(firstPointer.jobId, firstPointer.snapshotSha256).orderedPhotoSources,
        )
        assertEquals(originalHash, sha256(seed.originalFile))
        assertValidPdf(retried, retryPointer)
    }

    private suspend fun seedReport(photoCount: Int, reportNotes: String = ""): SeededReport {
        val createdReport = reportRepository.createDraft(
            projectId = reportRepository.createProject("Fixture project").id,
            template = BuiltInTemplates.all.first(),
            title = "Story 1.9 worker test",
            jobDate = "2026-11-06",
            staffName = "Test worker",
            locationText = "Emulator",
            reportId = reportId,
        )
        val report = if (reportNotes.isEmpty()) createdReport else reportRepository.updateDetails(
            reportId = createdReport.id,
            expectedRevision = createdReport.revision,
            title = createdReport.title,
            jobDate = createdReport.jobDate,
            staffName = createdReport.staffName,
            locationText = createdReport.locationText,
            notes = reportNotes,
        )
        val originalFile = File(context.filesDir, "reports/$reportId/photos/shared/original.jpg")
        checkNotNull(originalFile.parentFile).mkdirs()
        val sourceBitmap = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888)
        sourceBitmap.eraseColor(Color.rgb(32, 105, 180))
        try {
            FileOutputStream(originalFile).use { output ->
                check(sourceBitmap.compress(Bitmap.CompressFormat.JPEG, 88, output))
                output.fd.sync()
            }
        } finally {
            sourceBitmap.recycle()
        }
        val sourceHash = sha256(originalFile)
        val relativePath = "reports/$reportId/photos/shared/original.jpg"
        val photos = (0 until photoCount).map { index ->
            PhotoEntity(
                id = "photo-$index",
                reportId = reportId,
                sourceRelativePath = relativePath,
                sourceKind = "PICKER_IMPORT",
                sourceSha256 = sourceHash,
                mimeType = "image/jpeg",
                byteSize = originalFile.length(),
                pixelWidth = 640,
                pixelHeight = 480,
                captureTimeUtcEpochMs = 1_700_000_000_000L + index,
                importedAtEpochMs = 1_700_000_100_000L + index,
                orientationDegrees = 0,
                sortOrder = index,
                processingStatus = "SOURCE_SAVED",
                categoryId = "ALL",
                caption = "Foto $index",
            )
        }
        photos.forEach { database.photoDao().insert(it) }
        val ordered = photoRepository.photosForReport(reportId)
        val watermark = photoRepository.loadPhotoWatermarkSettings(reportId)
        val compilation = ReportPreviewCompiler.compile(
            report = report,
            orderedPhotos = ordered,
            photoWatermarkConfig = watermark.config,
            photoPlacements = ordered.associate { it.id to PhotoPlacementJson.decode(it.layoutPlacementJson) },
        )
        assertFalse("Product report fixture must compile before export", compilation.isBlocking)
        return SeededReport(report, compilation, ordered, originalFile)
    }

    private suspend fun awaitProgress(pointer: ProductPdfExportJobPointer): WorkInfo = withTimeout(60_000) {
        workManager.getWorkInfosByTagFlow(ProductPdfExportCoordinator.attemptTag(pointer.attemptId))
            .first { infos -> infos.any { it.state == WorkInfo.State.RUNNING &&
                it.progress.getInt(ProductPdfExportWorker.KEY_TOTAL_PAGES, 0) > 0
            } }
            .first { it.state == WorkInfo.State.RUNNING }
    }

    private suspend fun awaitFinished(pointer: ProductPdfExportJobPointer): WorkInfo = withTimeout(180_000) {
        workManager.getWorkInfosByTagFlow(ProductPdfExportCoordinator.attemptTag(pointer.attemptId))
            .first { infos -> infos.any { it.state.isFinished } }
            .first { it.state.isFinished }
    }

    private suspend fun awaitProgressNotification(): Notification = withTimeout(30_000) {
        while (true) {
            val notification = (context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .activeNotifications.asSequence().map { it.notification }
                .firstOrNull { item ->
                    item.extras.getCharSequence(Notification.EXTRA_TITLE) == "Membuat PDF FotoLapor" &&
                        item.extras.getCharSequence(Notification.EXTRA_TEXT).toString().contains("Halaman")
                }
            if (notification != null) return@withTimeout notification
            delay(25)
        }
        error("Unreachable")
    }

    private fun assertValidPdf(workInfo: WorkInfo, pointer: ProductPdfExportJobPointer) {
        assertEquals(pointer.snapshotSha256, workInfo.outputData.getString(ProductPdfExportWorker.KEY_SNAPSHOT_SHA256))
        val path = requireNotNull(workInfo.outputData.getString(ProductPdfExportWorker.KEY_OUTPUT_PATH))
        val output = File(path).canonicalFile
        val expectedParent = File(context.cacheDir, "fotolapor-exports/$reportId").canonicalFile
        assertEquals(expectedParent, output.parentFile)
        assertTrue("Only a completed private PDF may be reported", output.isFile && output.length() > 0L)
        val descriptor = ParcelFileDescriptor.open(output, ParcelFileDescriptor.MODE_READ_ONLY)
        PdfRenderer(descriptor).use { renderer ->
            assertEquals(workInfo.outputData.getInt(ProductPdfExportWorker.KEY_PAGE_COUNT, -1), renderer.pageCount)
            assertTrue(renderer.pageCount > 0)
            for (index in 0 until renderer.pageCount) renderer.openPage(index).close()
        }
    }

    private fun sha256(file: File): String = MessageDigest.getInstance("SHA-256")
        .digest(file.readBytes()).joinToString("") { "%02x".format(it) }

    private fun assumeNotificationPermissionSupported(granted: Boolean) {
        org.junit.Assume.assumeTrue("Story 1.9 target is API 36", Build.VERSION.SDK_INT >= 33)
        val currentlyGranted =
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        assertEquals("Notification permission must be configured by the emulator test launcher", granted, currentlyGranted)
    }

    private data class SeededReport(
        val report: ReportDraft,
        val compilation: ReportPreviewCompilation,
        val photos: List<PhotoEntity>,
        val originalFile: File,
    )
}
