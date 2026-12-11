package com.fotolapor.poc.report

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.workDataOf
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.PhotoRepository
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportRepository
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import java.io.File
import java.security.MessageDigest
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class ReportDeletionInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val token = UUID.randomUUID().toString().replace("-", "")
    private val databaseName = "reports_test_$token.db"
    private val activeKey = "active_report_test_$token"
    private lateinit var database: ReportDatabase
    private lateinit var repository: ReportRepository

    private val composeRule = createAndroidComposeRule<ReportHomeTestActivity>()
    private val isolatedDatabaseRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                ReportHomeTestActivity.testDatabaseName = databaseName
                ReportHomeTestActivity.testActiveKey = activeKey
                try {
                    base.evaluate()
                } finally {
                    runBlocking { PreferenceActiveReportStore(context, activeKey).set(null) }
                    context.deleteDatabase(databaseName)
                    ReportHomeTestActivity.testDatabaseName = null
                    ReportHomeTestActivity.testActiveKey = null
                }
            }
        }
    }

    @get:Rule val rule: TestRule = RuleChain.outerRule(isolatedDatabaseRule).around(composeRule)

    @Before fun setUp() {
        database = ReportDatabase.open(context, databaseName)
        repository = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, activeKey))
    }

    @After fun tearDown() {
        database.close()
    }

    @Test fun reportDetailOffersExplicitDeleteActionBeforeAnyDataIsRemoved() {
        createReport("Story 1.11 hapus")
        composeRule.onNodeWithText("Story 1.11 hapus").performClick()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasText("Laporan tersimpan di perangkat ini."))
        composeRule.onNodeWithText("Laporan tersimpan di perangkat ini.").assertIsDisplayed()

        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("delete-report"))
        composeRule.onNodeWithTag("delete-report").performScrollTo().assertIsDisplayed().performClick()
        awaitVisible("Hapus laporan")
        awaitVisible("FotoLapor akan menghapus foto asli yang disimpan FotoLapor")
        awaitVisible("gambar turunan FotoLapor")
        awaitVisible("snapshot ekspor FotoLapor")
        awaitVisible("PDF privat FotoLapor")
        awaitVisible("File sumber di luar aplikasi")
        awaitVisible("PDF yang sudah disalin ke lokasi pilihan Anda")
        composeRule.onNodeWithText("Batal").assertIsDisplayed()
        composeRule.onNodeWithText("Batal").performClick()

        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasText("Story 1.11 hapus"))
        composeRule.onNodeWithText("Story 1.11 hapus").assertIsDisplayed()
        runBlocking { assertNotNull(repository.report(requireNotNull(repository.activeReportId()))) }
    }

    @Test fun photoRowOffersExplicitDeleteActionWithoutTouchingItsSource() {
        createReport("Story 1.11 foto")
        val reportId = requireNotNull(runBlocking { repository.activeReportId() })
        val photoId = UUID.randomUUID().toString()
        runBlocking {
            database.photoDao().insert(
                PhotoEntity(
                    id = photoId,
                    reportId = reportId,
                    sourceRelativePath = "photos/$reportId/$photoId.jpg",
                    sourceKind = "CAMERA",
                    sourceSha256 = "a".repeat(64),
                    mimeType = "image/jpeg",
                    byteSize = 1L,
                    pixelWidth = 1,
                    pixelHeight = 1,
                    captureTimeUtcEpochMs = null,
                    importedAtEpochMs = System.currentTimeMillis(),
                    orientationDegrees = 0,
                    sortOrder = 0,
                    processingStatus = "SOURCE_SAVED",
                ),
            )
        }

        composeRule.onNodeWithText("Story 1.11 foto").performClick()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasText("Foto 1"))
        awaitVisible("Foto 1")
        composeRule.onNodeWithTag("delete-photo-$photoId").assertIsDisplayed()
        composeRule.onNodeWithTag("delete-photo-$photoId").performScrollTo().performClick()
        awaitVisible("Hapus foto")
        awaitVisible("FotoLapor akan menghapus foto asli yang disimpan FotoLapor")
        awaitVisible("gambar turunan FotoLapor")
        awaitVisible("snapshot ekspor FotoLapor")
        awaitVisible("PDF privat FotoLapor untuk laporan ini")
        awaitVisible("File sumber di luar aplikasi")
        awaitVisible("PDF yang sudah disalin ke lokasi pilihan Anda")
        composeRule.onNodeWithText("Batal").assertIsDisplayed().performClick()
        assertNotNull(runBlocking { database.photoDao().photoForReport(reportId, photoId) })
    }

    @Test fun pendingReportRejectsPinnedCaptureAtCommitAndPreservesStagedSource() {
        createReport("Story 1.11 capture pinned")
        val reportId = requireNotNull(runBlocking { repository.activeReportId() })
        val photoRepository = PhotoRepository(database, context.filesDir)
        val staged = photoRepository.createCaptureTempFile()
        val bitmap = Bitmap.createBitmap(16, 12, Bitmap.Config.ARGB_8888)
        try {
            assertTrue(staged.outputStream().use {
                bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it)
            })
            assertEquals(
                1,
                runBlocking {
                    database.reportDao().transitionDeleteState(
                        reportId,
                        "ACTIVE",
                        "DELETE_PENDING",
                        System.currentTimeMillis(),
                    )
                },
            )

            val rejected = try {
                runBlocking { photoRepository.commitCapturedFile(reportId, staged, System.currentTimeMillis()) }
                false
            } catch (_: java.io.IOException) {
                true
            }
            assertTrue("Pinned capture must be revalidated against the tombstone", rejected)
            assertTrue("Rejected capture source must remain recoverable", staged.isFile)
            assertEquals(0, runBlocking { database.photoDao().countForReport(reportId) })
        } finally {
            bitmap.recycle()
            staged.delete()
        }
    }
    @Test fun confirmedReportDeletionRemovesPrivateCopiesButPreservesPickerSourceAndSafPdf() {
        createReport("Story 1.11 cleanup")
        val reportId = requireNotNull(runBlocking { repository.activeReportId() })
        val activeStore = PreferenceActiveReportStore(context, activeKey)
        val sourceUri = Uri.parse("content://com.fotolapor.poc.test.report-deletion-saf/$token-source.jpg")
        val safPdfUri = Uri.parse("content://com.fotolapor.poc.test.report-deletion-saf/$token-output.pdf")
        val pdfSource = File(context.cacheDir, "story111-$token.pdf")
        val bitmap = Bitmap.createBitmap(16, 12, Bitmap.Config.ARGB_8888)
        val pdfBytes = "%PDF-1.4\nfixture\n%%EOF\n".toByteArray()
        val fixtureFiles = mutableListOf<File>()
        val fixtureDirectories = mutableListOf<File>()
        try {
            requireNotNull(context.contentResolver.openOutputStream(sourceUri)).use {
                assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it))
            }
            val externalSourceBytes = requireNotNull(
                context.contentResolver.openInputStream(sourceUri),
            ).use { it.readBytes() }
            val imported = runBlocking {
                PhotoRepository(database, context.filesDir)
                    .importPickedPhoto(reportId, sourceUri, context.contentResolver)
                    .photo
            }
            val importedSource = File(context.filesDir, imported.sourceRelativePath)
            fixtureFiles += importedSource
            importedSource.parentFile?.let(fixtureDirectories::add)
            val derivativePath = "photo-derivatives/$reportId/${imported.id}-test.jpg"
            val derivativeFile = File(context.filesDir, derivativePath).apply {
                check(parentFile?.isDirectory == true || parentFile?.mkdirs() == true)
                writeBytes(byteArrayOf(4, 5, 6))
            }
            fixtureFiles += derivativeFile
            derivativeFile.parentFile?.let(fixtureDirectories::add)
            assertEquals(
                1,
                runBlocking { database.photoDao().saveDerivative(reportId, imported.id, derivativePath) },
            )

            val unrelated = runBlocking {
                repository.createDraft(
                    repository.createProject("Fixture project").id,
                    BuiltInTemplates.all.first(),
                    "Story 1.11 tidak dihapus",
                    "2026-10-26",
                    "QA",
                    null,
                )
            }
            val unrelatedPath = "photos/${unrelated.id}/keep.jpg"
            val unrelatedSource = File(context.filesDir, unrelatedPath).apply {
                check(parentFile?.isDirectory == true || parentFile?.mkdirs() == true)
                writeBytes(byteArrayOf(7, 8, 9))
            }
            fixtureFiles += unrelatedSource
            unrelatedSource.parentFile?.let(fixtureDirectories::add)
            val unrelatedPhotoId = UUID.randomUUID().toString()
            runBlocking {
                database.photoDao().insert(photoEntity(unrelated.id, unrelatedPhotoId, unrelatedPath, 0))
                activeStore.set(reportId)
            }

            val jobId = UUID.randomUUID().toString()
            val exportRoot = File(context.filesDir, "product-pdf-jobs")
            val snapshotPayload = JSONObject()
                .put("schemaVersion", ProductPdfExportRequestSnapshot.CURRENT_SCHEMA_VERSION)
                .put("report", JSONObject().put("id", reportId))
                .toString()
            val snapshot = File(exportRoot, "snapshots/$jobId.json").apply {
                check(parentFile?.isDirectory == true || parentFile?.mkdirs() == true)
                writeText(
                    JSONObject()
                        .put("schema", ProductPdfExportRequestSnapshot.CURRENT_SCHEMA_VERSION)
                        .put("sha256", sha256(snapshotPayload))
                        .put("payload", snapshotPayload)
                        .toString(),
                )
            }
            fixtureFiles += snapshot
            val exportPointer = File(exportRoot, "latest/$reportId.json").apply {
                check(parentFile?.isDirectory == true || parentFile?.mkdirs() == true)
                writeText("{}")
            }
            fixtureFiles += exportPointer
            val privateCachePdf = File(context.cacheDir, "fotolapor-exports/$reportId/output.pdf").apply {
                check(parentFile?.isDirectory == true || parentFile?.mkdirs() == true)
                writeBytes(pdfBytes)
            }
            fixtureFiles += privateCachePdf
            privateCachePdf.parentFile?.let(fixtureDirectories::add)
            pdfSource.writeBytes(pdfBytes)
            val destinationStore = ProductPdfDestinationStore(
                File(context.filesDir, "product-pdf-destinations"),
            )
            val privatePdf = File(
                context.filesDir,
                "product-pdf-destinations/pdfs/$reportId/$jobId.pdf",
            )
            val destinationRecord = File(
                context.filesDir,
                "product-pdf-destinations/records/$reportId-$jobId.json",
            )
            fixtureFiles += privatePdf
            fixtureFiles += destinationRecord
            privatePdf.parentFile?.let(fixtureDirectories::add)
            val awaitingDestination = destinationStore.stageVerifiedPdf(
                reportId,
                jobId,
                pdfSource,
                pageCount = 1,
                expectedByteCount = pdfBytes.size.toLong(),
            )
            val copied = runBlocking {
                ProductPdfDestinationCoordinator(
                    context,
                    destinationStore,
                    WorkManager.getInstance(context),
                ).acceptDestination(awaitingDestination, safPdfUri, resultFlags = 0)
            }
            assertEquals(ProductPdfDestinationStatus.SUCCEEDED, copied.status)
            assertArrayEquals(
                pdfBytes,
                requireNotNull(context.contentResolver.openInputStream(safPdfUri)).use { it.readBytes() },
            )

            val workManager = WorkManager.getInstance(context)
            val exportWorkName = ProductPdfExportCoordinator.uniqueWorkName(reportId)
            val pendingExport = OneTimeWorkRequestBuilder<ProductPdfExportWorker>()
                .setInputData(workDataOf(ProductPdfExportWorker.KEY_REPORT_ID to reportId))
                .setInitialDelay(5, TimeUnit.MINUTES)
                .build()
            workManager.enqueueUniqueWork(
                exportWorkName,
                ExistingWorkPolicy.REPLACE,
                pendingExport,
            ).result.get()
            assertEquals(
                WorkInfo.State.ENQUEUED,
                workManager.getWorkInfosForUniqueWork(exportWorkName).get().single().state,
            )

            val deletion = ReportDeletionCoordinator(
                context,
                database,
                databaseName,
                activeStore,
                workManager,
            )
            runBlocking { deletion.requestReportDeletion(reportId) }
            assertTrue(
                workManager.getWorkInfosForUniqueWork(exportWorkName).get()
                    .any { it.state == WorkInfo.State.CANCELLED },
            )
            assertEquals(PreferenceActiveReportStore.NO_ACTIVE_REPORT_ID, runBlocking { activeStore.get() })
            assertEquals(WorkInfo.State.SUCCEEDED, awaitDeletionState(reportId, WorkInfo.State.SUCCEEDED).state)

            assertNull(runBlocking { repository.report(reportId) })
            assertNotNull(runBlocking { repository.report(unrelated.id) })
            assertNotNull(runBlocking { database.photoDao().photoForReport(unrelated.id, unrelatedPhotoId) })
            assertTrue(unrelatedSource.isFile)
            assertFalse(File(context.filesDir, imported.sourceRelativePath).exists())
            assertFalse(File(context.filesDir, derivativePath).exists())
            assertFalse(snapshot.exists())
            assertFalse(exportPointer.exists())
            assertFalse(privateCachePdf.exists())
            assertFalse(File(context.filesDir, "product-pdf-destinations/pdfs/$reportId/$jobId.pdf").exists())
            assertFalse(
                File(
                    context.filesDir,
                    "product-pdf-destinations/records/$reportId-$jobId.json",
                ).exists(),
            )
            assertArrayEquals(
                externalSourceBytes,
                requireNotNull(context.contentResolver.openInputStream(sourceUri)).use { it.readBytes() },
            )
            assertArrayEquals(
                pdfBytes,
                requireNotNull(context.contentResolver.openInputStream(safPdfUri)).use { it.readBytes() },
            )
        } finally {
            fixtureFiles.forEach { it.delete() }
            fixtureDirectories.distinctBy(File::getAbsolutePath).forEach { it.delete() }
            bitmap.recycle()
            pdfSource.delete()
            runCatching { context.contentResolver.delete(sourceUri, null, null) }
            runCatching { context.contentResolver.delete(safPdfUri, null, null) }
        }
    }


    @Test fun confirmedPhotoDeletionPreservesImportedSourceOutsideTheReport() {
        val title = "Screen E sumber impor tetap aman"
        val report = runBlocking {
            repository.createDraft(repository.createProject("Fixture project").id, BuiltInTemplates.all.first(), title, "2026-10-26", "QA", null)
        }
        val reportId = report.id
        val sourceUri = Uri.parse("content://com.fotolapor.poc.test.report-deletion-saf/$token-photo.jpg")
        val bitmap = Bitmap.createBitmap(24, 16, Bitmap.Config.ARGB_8888)
        var importedCopy: File? = null
        try {
            bitmap.eraseColor(0xff336699.toInt())
            requireNotNull(context.contentResolver.openOutputStream(sourceUri)).use { output ->
                assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output))
            }
            val externalSourceBytes = requireNotNull(
                context.contentResolver.openInputStream(sourceUri),
            ).use { it.readBytes() }
            val imported = runBlocking {
                PhotoRepository(database, context.filesDir)
                    .importPickedPhoto(reportId, sourceUri, context.contentResolver)
                    .photo
            }
            val privateCopy = File(context.filesDir, imported.sourceRelativePath)
            importedCopy = privateCopy
            assertTrue("Imported report copy must exist before deletion", privateCopy.isFile)
            assertArrayEquals(externalSourceBytes, privateCopy.readBytes())
            composeRule.activityRule.scenario.recreate()
            // Title sits below the fold in the lazy home list; scroll it into
            // composition instead of waiting for a node that is not yet composed.
            composeRule.waitUntil(10_000L) {
                runCatching {
                    composeRule.onNodeWithTag("report-home-list")
                        .performScrollToNode(hasText(title))
                    composeRule.onNodeWithText(title).assertIsDisplayed()
                }.isSuccess
            }

            composeRule.onNodeWithText(title).performClick()
            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasText("Laporan tersimpan di perangkat ini."))
            composeRule.onNodeWithText("Laporan tersimpan di perangkat ini.").assertIsDisplayed()
            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasText("Foto 1"))
            awaitVisible("Foto 1")
            composeRule.onNodeWithTag("delete-photo-${imported.id}")
                .performScrollTo().performClick()
            awaitVisible("Hapus foto")
            composeRule.onNodeWithTag("confirm-delete-photo-${imported.id}")
                .performClick()

            assertEquals(
                WorkInfo.State.SUCCEEDED,
                awaitDeletionState(reportId, WorkInfo.State.SUCCEEDED).state,
            )
            assertNull(runBlocking { database.photoDao().photoForReport(reportId, imported.id) })
            assertNotNull(runBlocking { repository.report(reportId) })
            assertTrue("Only the FotoLapor-owned copy must be deleted", !privateCopy.isFile)
            assertArrayEquals(
                "The picker source outside FotoLapor must remain byte-identical",
                externalSourceBytes,
                requireNotNull(context.contentResolver.openInputStream(sourceUri)).use { it.readBytes() },
            )
        } finally {
            importedCopy?.delete()
            bitmap.recycle()
            runCatching { context.contentResolver.delete(sourceUri, null, null) }
        }
    }
    @Test fun confirmedPhotoDeletionRemovesOnlyThatPhotoAndPrivateExports() {
        val title = "Story 1.11 hapus foto"
        createReport(title)
        val reportId = requireNotNull(runBlocking { repository.activeReportId() })
        val photoId = UUID.randomUUID().toString()
        val siblingId = UUID.randomUUID().toString()
        val photoPath = "photos/$reportId/$photoId.jpg"
        val siblingPath = "photos/$reportId/$siblingId.jpg"
        val photoFile = File(context.filesDir, photoPath).apply {
            check(parentFile?.isDirectory == true || parentFile?.mkdirs() == true)
            writeBytes(byteArrayOf(1, 2, 3))
        }
        val siblingFile = File(context.filesDir, siblingPath).apply { writeBytes(byteArrayOf(4, 5, 6)) }
        val photo = photoEntity(reportId, photoId, photoPath, 0)
        val sibling = photoEntity(reportId, siblingId, siblingPath, 1)
        runBlocking {
            database.photoDao().insert(photo)
            database.photoDao().insert(sibling)
        }

        val derivativePath = "photo-derivatives/$reportId/$photoId-test.jpg"
        val siblingDerivativePath = "photo-derivatives/$reportId/$siblingId-test.jpg"
        val derivative = File(context.filesDir, derivativePath).apply {
            check(parentFile?.isDirectory == true || parentFile?.mkdirs() == true)
            writeBytes(byteArrayOf(7, 8, 9))
        }
        val siblingDerivative = File(context.filesDir, siblingDerivativePath).apply {
            writeBytes(byteArrayOf(10, 11, 12))
        }
        assertEquals(1, runBlocking { database.photoDao().saveDerivative(reportId, photoId, derivativePath) })
        assertEquals(
            1,
            runBlocking { database.photoDao().saveDerivative(reportId, siblingId, siblingDerivativePath) },
        )

        val jobId = UUID.randomUUID().toString()
        val exportRoot = File(context.filesDir, "product-pdf-jobs")
        val snapshotPayload = JSONObject()
            .put("schemaVersion", ProductPdfExportRequestSnapshot.CURRENT_SCHEMA_VERSION)
            .put("report", JSONObject().put("id", reportId))
            .toString()
        val snapshot = File(exportRoot, "snapshots/$jobId.json").apply {
            check(parentFile?.isDirectory == true || parentFile?.mkdirs() == true)
            writeText(
                JSONObject()
                    .put("schema", ProductPdfExportRequestSnapshot.CURRENT_SCHEMA_VERSION)
                    .put("sha256", sha256(snapshotPayload))
                    .put("payload", snapshotPayload)
                    .toString(),
            )
        }
        val pointer = File(exportRoot, "latest/$reportId.json").apply {
            check(parentFile?.isDirectory == true || parentFile?.mkdirs() == true)
            writeText("{}")
        }
        val pdfBytes = "%PDF-1.4\nphoto delete fixture\n%%EOF\n".toByteArray()
        val stagedPdf = File(context.cacheDir, "story111-photo-$token.pdf").apply {
            writeBytes(pdfBytes)
        }
        val destinationStore = ProductPdfDestinationStore(
            File(context.filesDir, "product-pdf-destinations"),
        )
        val destination = destinationStore.stageVerifiedPdf(
            reportId,
            jobId,
            stagedPdf,
            pageCount = 1,
            expectedByteCount = pdfBytes.size.toLong(),
        )
        val privatePdf = File(
            context.filesDir,
            "product-pdf-destinations/pdfs/$reportId/$jobId.pdf",
        )
        val privateRecord = File(
            context.filesDir,
            "product-pdf-destinations/records/$reportId-$jobId.json",
        )
        val privateCachePdf = File(context.cacheDir, "fotolapor-exports/$reportId/output.pdf").apply {
            check(parentFile?.isDirectory == true || parentFile?.mkdirs() == true)
            writeBytes(pdfBytes)
        }

        try {
            composeRule.onNodeWithText(title).performClick()
            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasText("Foto 2"))
            awaitVisible("Foto 2")
            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasText("Foto 1"))
            awaitVisible("Foto 1")
            val deletePhoto = composeRule.onNodeWithTag("delete-photo-$photoId")
            deletePhoto.performScrollTo()
            deletePhoto.assertIsDisplayed()
            deletePhoto.performClick()
            composeRule.waitUntil(10_000L) {
                composeRule.onAllNodesWithTag("confirm-delete-photo-$photoId")
                    .fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("confirm-delete-photo-$photoId").assertIsDisplayed()
            awaitVisible("PDF privat FotoLapor")
            composeRule.onNodeWithTag("confirm-delete-photo-$photoId").performClick()

            assertEquals(
                WorkInfo.State.SUCCEEDED,
                awaitDeletionState(reportId, WorkInfo.State.SUCCEEDED).state,
            )
            assertNull(runBlocking { database.photoDao().photoForReport(reportId, photoId) })
            assertNotNull(runBlocking { database.photoDao().photoForReport(reportId, siblingId) })
            assertNotNull(runBlocking { repository.report(reportId) })
            assertEquals(reportId, runBlocking { PreferenceActiveReportStore(context, activeKey).get() })
            assertFalse(photoFile.exists())
            assertFalse(derivative.exists())
            assertTrue(siblingFile.isFile)
            assertTrue(siblingDerivative.isFile)
            assertFalse(snapshot.exists())
            assertFalse(pointer.exists())
            assertFalse(privatePdf.exists())
            assertFalse(privateRecord.exists())
            assertFalse(privateCachePdf.exists())
        } finally {
            listOf(
                photoFile,
                siblingFile,
                derivative,
                siblingDerivative,
                snapshot,
                pointer,
                stagedPdf,
                privatePdf,
                privateRecord,
                privateCachePdf,
            ).forEach { it.delete() }
            listOf(
                photoFile.parentFile,
                derivative.parentFile,
                privatePdf.parentFile,
                privateCachePdf.parentFile,
            ).filterNotNull().distinctBy { it.absolutePath }.forEach { it.delete() }
        }
    }

    @Test fun failedReportCleanupShowsRetryAndStartupRecoveryRemovesOnlyPendingReport() {
        createReport("Story 1.11 recovery")
        val reportId = requireNotNull(runBlocking { repository.activeReportId() })
        val activeStore = PreferenceActiveReportStore(context, activeKey)
        val unrelated = runBlocking {
            repository.createDraft(
                repository.createProject("Fixture project").id,
                BuiltInTemplates.all.first(),
                "Story 1.11 recovery sibling",
                "2026-10-26",
                "QA",
                null,
            )
        }
        runBlocking { activeStore.set(reportId) }
        val blocker = File(context.filesDir, "photos/$reportId")
        check(blocker.parentFile?.isDirectory == true || blocker.parentFile?.mkdirs() == true)
        blocker.writeText("test-only cleanup obstruction")
        try {
            composeRule.onNodeWithText("Story 1.11 recovery").performClick()
            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasTestTag("delete-report"))
            composeRule.onNodeWithTag("delete-report").performScrollTo().performClick()
            composeRule.onNodeWithTag("confirm-delete-report").performClick()

            assertEquals(WorkInfo.State.FAILED, awaitDeletionState(reportId, WorkInfo.State.FAILED).state)
            awaitVisible("Penghapusan gagal. Periksa penyimpanan")
            composeRule.onNodeWithTag("retry-deletion-$reportId").performScrollTo().assertIsDisplayed()
            assertEquals("DELETE_PENDING", runBlocking { repository.report(reportId)?.deleteState })
            assertNotNull(runBlocking { repository.report(unrelated.id) })

            assertTrue(blocker.delete())
            val restartedCoordinator = ReportDeletionCoordinator(
                context,
                database,
                databaseName,
                activeStore,
                WorkManager.getInstance(context),
            )
            runBlocking { restartedCoordinator.recoverPending() }
            assertEquals(WorkInfo.State.SUCCEEDED, awaitDeletionState(reportId, WorkInfo.State.SUCCEEDED).state)

            assertNull(runBlocking { repository.report(reportId) })
            assertNotNull(runBlocking { repository.report(unrelated.id) })
            assertEquals(PreferenceActiveReportStore.NO_ACTIVE_REPORT_ID, runBlocking { activeStore.get() })
        } finally {
            blocker.delete()
        }
    }

    private fun createReport(title: String) {
        // Mirror ReportHomeInstrumentedTest.createDraft: saving a report now
        // requires a selected project, the template entry sits below the fold
        // in the lazy home list, and saving does not activate the report.
        composeRule.waitUntil(10_000L) {
            runCatching { composeRule.onNodeWithTag("report-home-list").assertIsDisplayed() }.isSuccess
        }
        val existingProjects = runBlocking { repository.allProjects() }
        val projectId = existingProjects.firstOrNull()?.id
            ?: runBlocking { repository.createProject("Proyek uji").id }
        composeRule.activityRule.scenario.recreate()
        composeRule.waitUntil(10_000L) {
            runCatching { composeRule.onNodeWithTag("report-home-list").assertIsDisplayed() }.isSuccess
        }
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("project-open-$projectId"))
        composeRule.onNodeWithTag("project-open-$projectId").performClick()
        composeRule.onNodeWithTag("project-detail-back").performClick()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasText("Pilih template bawaan"))
        composeRule.onNodeWithText("Pilih template bawaan").assertIsDisplayed().performClick()
        composeRule.openTemplatePreview("select-builtin-template-builtin.sales")
        composeRule.confirmTemplatePreviewIfOpen()
        val reportList = composeRule.onNodeWithTag("report-home-list")
        reportList.performScrollToNode(hasText("Judul"))
        composeRule.onNodeWithText("Judul").performTextReplacement(title)
        reportList.performScrollToNode(hasText("Tanggal"))
        composeRule.onNodeWithText("Tanggal").performTextReplacement("2026-10-26")
        reportList.performScrollToNode(hasTestTag("new-report-staff"))
        composeRule.onNodeWithTag("new-report-staff").performTextReplacement("QA")
        composeRule.onNodeWithText("Simpan laporan").performScrollTo().performClick()
        awaitVisible(title)
        composeRule.waitUntil(20_000L) {
            runBlocking { repository.allReports().any { it.title == title } }
        }
        val createdId = runBlocking { repository.allReports().single { it.title == title }.id }
        if (runBlocking { repository.activeReportId() } != createdId) {
            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasTestTag("select-active-$createdId"))
            composeRule.onNodeWithTag("select-active-$createdId").performClick()
            composeRule.waitUntil(10_000L) {
                runBlocking { repository.activeReportId() == createdId }
            }
        }
    }
    private fun awaitVisible(text: String) {
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }
    private fun photoEntity(reportId: String, photoId: String, relativePath: String, sortOrder: Int) =
        PhotoEntity(
            id = photoId,
            reportId = reportId,
            sourceRelativePath = relativePath,
            sourceKind = "PICKER_IMPORT",
            sourceSha256 = "a".repeat(64),
            mimeType = "image/jpeg",
            byteSize = 1L,
            pixelWidth = 1,
            pixelHeight = 1,
            captureTimeUtcEpochMs = null,
            importedAtEpochMs = System.currentTimeMillis(),
            orientationDegrees = 0,
            sortOrder = sortOrder,
            processingStatus = "SOURCE_SAVED",
        )

    private fun sha256(value: String): String =
        MessageDigest.getInstance("SHA-256").digest(value.toByteArray())
            .joinToString("") { "%02x".format(it) }

    private fun awaitDeletionState(reportId: String, state: WorkInfo.State): WorkInfo = runBlocking {
        withTimeout(60_000L) {
            WorkManager.getInstance(context)
                .getWorkInfosByTagFlow(ReportDeletionWorker.tag(reportId))
                .first { infos -> infos.any { it.state == state } }
                .first { it.state == state }
        }
    }
}
