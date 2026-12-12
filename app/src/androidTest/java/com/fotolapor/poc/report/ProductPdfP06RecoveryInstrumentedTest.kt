package com.fotolapor.poc.report

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.printToLog
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.ui.test.performScrollToNode
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest

@RunWith(AndroidJUnit4::class)
class ProductPdfP06RecoveryInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val arguments by lazy { InstrumentationRegistry.getArguments() }
    private val phase by lazy { arguments.getString("p06Phase") }
    private val token by lazy {
        requireNotNull(arguments.getString("p06Token"))
            .also { require(it.matches(Regex("[0-9a-f]{32}"))) }
    }
    private val databaseName by lazy { "reports_test_$token.db" }
    private val activeKey by lazy { "active_report_test_$token" }
    private val reportTitle by lazy { "PDF-P06 recovery $token" }
    private var reportIdForCleanup: String? = null
    private var prepared = false
    private var verified = false
    private lateinit var database: ReportDatabase
    private lateinit var repository: ReportRepository

    private val composeRule = createAndroidComposeRule<ReportHomeTestActivity>()
    private val fixtureRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                assumeTrue("Host must select prepare, verify, or cleanup phase", phase in setOf("prepare", "verify", "cleanup"))
                ReportHomeTestActivity.testDatabaseName = databaseName
                ReportHomeTestActivity.testActiveKey = activeKey
                try {
                    base.evaluate()
                } finally {
                    if ((phase == "prepare" && !prepared) || (phase == "verify" && verified) || phase == "cleanup") {
                        cleanupFixture()
                    }
                    ReportHomeTestActivity.testDatabaseName = null
                    ReportHomeTestActivity.testActiveKey = null
                }
            }
        }
    }
    @get:Rule val rule: TestRule = RuleChain.outerRule(fixtureRule).around(composeRule)

    @Before fun setUp() {
        assertEquals("PDF-P06 targets API36", 36, Build.VERSION.SDK_INT)
        database = ReportDatabase.open(context, databaseName)
        repository = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, activeKey))
    }

    @After fun tearDown() {
        database.close()
    }

    @Test fun deniedNotificationExportRecoversInProductScreenAfterProcessDeath() {
        assertNotificationDenied()
        when (phase) {
            "prepare" -> prepareInterruptedExport()
            "verify" -> verifyAndRetryAfterProcessDeath()
            else -> error("Unsupported P06 phase: $phase")
        }
    }

    @Test fun cleanupAbandonedFixture() {
        assumeTrue("Host must select cleanup phase", phase == "cleanup")
        val reportId = requireNotNull(readCheckpoint()["reportId"])
        reportIdForCleanup = reportId
        assertTrue(reportId.isNotBlank())
    }

    private fun prepareInterruptedExport() {
        val evidence = evidenceDirectory()
        assertTrue(evidence.isDirectory || evidence.mkdirs())
        assertFalse("Run token must not reuse prior evidence", checkpointFile().exists())

        createDraftThroughProductUi()
        val reportId = requireNotNull(runBlocking { repository.activeReportId() })
        reportIdForCleanup = reportId
        val report = requireNotNull(runBlocking { repository.report(reportId) })
        val photos = seedRealisticPhotos(reportId, PHOTO_COUNT)
        val source = File(context.filesDir, photos.first().sourceRelativePath)
        val sourceHash = sha256(source)

        composeRule.onNodeWithText(reportTitle).performClick()
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("report-preview-screen").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("open-report-preview").performScrollTo().performClick()
        awaitPreviewPage()
        acceptVisibleWarnings()
        saveScreenshot("notification-denied-before-process-death.png")

        composeRule.onNodeWithTag("product-pdf-export").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitUntil(90_000L) {
            try {
                composeRule.onNodeWithTag("product-pdf-progress").assertExists()
                true
            } catch (_: AssertionError) {
                false
            }
        }
        val jobStore = ProductPdfExportJobStore(File(context.filesDir, "product-pdf-jobs"))
        composeRule.waitUntil(30_000L) { runCatching { jobStore.loadPointer(reportId) != null }.getOrDefault(false) }
        val pointer = requireNotNull(jobStore.loadPointer(reportId))
        val running = runBlocking { awaitProgress(pointer) }
        assertEquals(WorkInfo.State.RUNNING, running.state)
        val snapshot = jobStore.loadSnapshot(pointer.jobId, pointer.snapshotSha256)
        assertEquals(report.id, snapshot.report.id)
        assertEquals(photos.map { it.id }, snapshot.orderedPhotoSources.map { it.id })
        assertEquals(PHOTO_COUNT, snapshot.orderedPhotoSources.size)

        val outputDirectory = File(context.cacheDir, "fotolapor-exports/$reportId")
        composeRule.waitUntil(30_000L) { interruptedTemps(outputDirectory).isNotEmpty() }
        val temp = requireNotNull(interruptedTemps(outputDirectory).firstOrNull())
        assertTrue(temp.isFile)
        assertFalse("An unfinished export must not publish a final PDF", finalPdfs(outputDirectory).isNotEmpty())
        saveScreenshot("notification-denied-export-progress.png")

        val appPidWhileExporting = shellOutput("pidof com.fotolapor.poc")
        assertTrue("The product app process must be alive before process-death injection", appPidWhileExporting.isNotBlank())
        checkpointFile().writeText(
            listOf(
                "reportId=$reportId",
                "reportTitle=$reportTitle",
                "jobId=${pointer.jobId}",
                "attemptId=${pointer.attemptId}",
                "snapshotSha256=${pointer.snapshotSha256}",
                "photoCount=${photos.size}",
                "sourceSha256=$sourceHash",
                "tempName=${temp.name}",
                "notificationPermission=DENIED",
                "workState=${running.state}",
                "appPidWhileExporting=$appPidWhileExporting",
            ).joinToString("\n") + "\n",
        )

        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_HOME)
        val stillRunning = runBlocking {
            WorkManager.getInstance(context).getWorkInfosByTag(
                ProductPdfExportCoordinator.attemptTag(pointer.attemptId),
            ).get().single()
        }
        assertEquals("Work must continue when the UI is backgrounded without notification permission", WorkInfo.State.RUNNING, stillRunning.state)
        checkpointFile().appendText("backgroundedByHome=true\nworkStateAfterHome=${stillRunning.state}\n")
        prepared = true
    }

    private fun verifyAndRetryAfterProcessDeath() {
        val checkpoint = readCheckpoint()
        val reportId = requireNotNull(checkpoint["reportId"])
        reportIdForCleanup = reportId
        assertEquals("DENIED", checkpoint["notificationPermission"])
        assertEquals(PHOTO_COUNT.toString(), checkpoint["photoCount"])
        awaitVisible(reportTitle)
        assertEquals(reportId, runBlocking { repository.activeReportId() })
        val report = requireNotNull(runBlocking { repository.report(reportId) })
        assertEquals(reportTitle, report.title)

        composeRule.onNodeWithText(reportTitle).performClick()
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("report-preview-screen").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("open-report-preview").performScrollTo().performClick()
        awaitPreviewPage()
        acceptVisibleWarnings()

        val jobStore = ProductPdfExportJobStore(File(context.filesDir, "product-pdf-jobs"))
        val pointer = requireNotNull(jobStore.loadPointer(reportId))
        assertEquals(checkpoint["jobId"], pointer.jobId)
        assertEquals(checkpoint["attemptId"], pointer.attemptId)
        assertEquals(checkpoint["snapshotSha256"], pointer.snapshotSha256)
        val snapshot = jobStore.loadSnapshot(pointer.jobId, pointer.snapshotSha256)
        val photos = runBlocking { database.photoDao().photosForReport(reportId) }
        assertEquals(PHOTO_COUNT, photos.size)
        assertEquals(photos.map { it.id }, snapshot.orderedPhotoSources.map { it.id })
        assertEquals(checkpoint["sourceSha256"], sha256(File(context.filesDir, photos.first().sourceRelativePath)))

        val interrupted = runBlocking { awaitFinished(pointer) }
        assertEquals(WorkInfo.State.FAILED, interrupted.state)
        assertEquals(
            ProductPdfExportWorker.ERROR_INTERRUPTED,
            interrupted.outputData.getString(ProductPdfExportWorker.KEY_ERROR_CODE),
        )
        assertFalse(interrupted.outputData.keyValueMap.containsKey(ProductPdfExportWorker.KEY_OUTPUT_PATH))
        val outputDirectory = File(context.cacheDir, "fotolapor-exports/$reportId")
        assertFalse("Process-death output must not appear as a completed PDF", finalPdfs(outputDirectory).isNotEmpty())
        assertTrue("The interrupted render temp should remain identifiable until explicit retry", interruptedTemps(outputDirectory).any { it.name == checkpoint["tempName"] })

        composeRule.onNodeWithTag("product-pdf-error").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("product-pdf-retry").performScrollTo().assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("product-pdf-ready").fetchSemanticsNodes().isEmpty())
        saveScreenshot("product-screen-recovered-interrupted.png")

        composeRule.onNodeWithTag("product-pdf-retry").performScrollTo().performClick()
        composeRule.waitUntil(180_000L) {
            try {
                composeRule.onNodeWithTag("product-pdf-ready").assertExists()
                true
            } catch (_: AssertionError) {
                false
            }
        }
        composeRule.onNodeWithTag("product-pdf-ready").performScrollTo().assertIsDisplayed()
        saveScreenshot("product-screen-retry-ready.png")

        val retryPointer = requireNotNull(jobStore.loadPointer(reportId))
        assertEquals(pointer.jobId, retryPointer.jobId)
        assertEquals(pointer.snapshotSha256, retryPointer.snapshotSha256)
        assertTrue(pointer.attemptId != retryPointer.attemptId)
        val retried = runBlocking { awaitFinished(retryPointer) }
        assertEquals(WorkInfo.State.SUCCEEDED, retried.state)
        assertEquals(pointer.snapshotSha256, retried.outputData.getString(ProductPdfExportWorker.KEY_SNAPSHOT_SHA256))
        val source = File(context.filesDir, photos.first().sourceRelativePath)
        assertEquals(checkpoint["sourceSha256"], sha256(source))
        val pdf = File(requireNotNull(retried.outputData.getString(ProductPdfExportWorker.KEY_OUTPUT_PATH)))
        assertTrue(pdf.isFile && pdf.length() > 0L)
        val pageCount = ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                assertEquals(retried.outputData.getInt(ProductPdfExportWorker.KEY_PAGE_COUNT, -1), renderer.pageCount)
                assertTrue(renderer.pageCount > 0)
                for (index in 0 until renderer.pageCount) renderer.openPage(index).close()
                renderer.pageCount
            }
        }
        val evidence = evidenceDirectory()
        File(evidence, "recovery-result.txt").writeText(
            listOf(
                "recoveredState=${interrupted.state}",
                "recoveryError=${interrupted.outputData.getString(ProductPdfExportWorker.KEY_ERROR_CODE)}",
                "retryJobId=${retryPointer.jobId}",
                "sameJob=${retryPointer.jobId == pointer.jobId}",
                "sameSnapshot=${retryPointer.snapshotSha256 == pointer.snapshotSha256}",
                "retryAttemptChanged=${retryPointer.attemptId != pointer.attemptId}",
                "finalState=${retried.state}",
                "pageCount=$pageCount",
                "byteCount=${pdf.length()}",
                "pdfSha256=${sha256(pdf)}",
                "sourceSha256Unchanged=${sha256(source) == checkpoint["sourceSha256"]}",
            ).joinToString("\n") + "\n",
        )
        verified = true
    }

    private fun createDraftThroughProductUi() {
        composeRule.onNodeWithTag("bottom-nav-projects").performClick()
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasText("+ Proyek"))
        composeRule.onNodeWithTag("project-create").performClick()
        composeRule.onNodeWithTag("project-name").performTextReplacement("Proyek P06")
        composeRule.onNodeWithTag("project-save").performClick()
        awaitVisible("Proyek aktif: Proyek P06")
        composeRule.onNodeWithTag("bottom-nav-home").performClick()
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasText("Lihat semua laporan"))
        composeRule.onNodeWithTag("dashboard-all-reports").performClick()
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithText("Pilih template bawaan").performScrollTo().performClick()
        composeRule.onNodeWithText("Kunjungan Sales").performScrollTo().performClick()
        composeRule.confirmTemplatePreviewIfOpen()
        composeRule.onNodeWithText("Judul").performTextReplacement(reportTitle)
        composeRule.onNodeWithText("Tanggal").performTextReplacement("2026-11-06")
        composeRule.onNodeWithText("Nama petugas").performTextReplacement("Gate 2 QA")
        composeRule.onNodeWithText("Simpan laporan").performScrollTo().performClick()
        // Draft save completed; list shows the new report.
        awaitVisible(reportTitle)
    }

    private fun seedRealisticPhotos(reportId: String, count: Int): List<PhotoEntity> {
        val relativePath = "reports/$reportId/photos/gate2-p06/hvac-repair.jpg"
        val source = File(context.filesDir, relativePath)
        assertTrue(source.parentFile?.mkdirs() == true || source.parentFile?.isDirectory == true)
        InstrumentationRegistry.getInstrumentation().context.assets.open("realistic/hvac-repair.jpg").use { input ->
            FileOutputStream(source).use(input::copyTo)
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(source.absolutePath, bounds)
        assertTrue(bounds.outWidth > 0 && bounds.outHeight > 0)
        val hash = sha256(source)
        val now = System.currentTimeMillis()
        val rows = (0 until count).map { index ->
            PhotoEntity(
                id = "p06-$token-$index",
                reportId = reportId,
                sourceRelativePath = relativePath,
                sourceKind = "PICKER_IMPORT",
                sourceSha256 = hash,
                mimeType = "image/jpeg",
                byteSize = source.length(),
                pixelWidth = bounds.outWidth,
                pixelHeight = bounds.outHeight,
                captureTimeUtcEpochMs = now + index,
                importedAtEpochMs = now + 1_000L + index,
                orientationDegrees = if (index % 2 == 0) 90 else 0,
                sortOrder = index,
                processingStatus = "SOURCE_SAVED",
                categoryId = "ALL",
                caption = "PDF-P06 fixture $index",
            )
        }
        runBlocking { rows.forEach { database.photoDao().insert(it) } }
        return rows
    }

    private suspend fun awaitProgress(pointer: ProductPdfExportJobPointer): WorkInfo = withTimeout(60_000L) {
        WorkManager.getInstance(context)
            .getWorkInfosByTagFlow(ProductPdfExportCoordinator.attemptTag(pointer.attemptId))
            .first { infos -> infos.any {
                it.state == WorkInfo.State.RUNNING && it.progress.getInt(ProductPdfExportWorker.KEY_TOTAL_PAGES, 0) > 0
            } }
            .first { it.state == WorkInfo.State.RUNNING }
    }

    private suspend fun awaitFinished(pointer: ProductPdfExportJobPointer): WorkInfo = withTimeout(180_000L) {
        WorkManager.getInstance(context)
            .getWorkInfosByTagFlow(ProductPdfExportCoordinator.attemptTag(pointer.attemptId))
            .first { infos -> infos.any { it.state.isFinished } }
            .first { it.state.isFinished }
    }

    private fun awaitVisible(text: String) {
        composeRule.waitUntil(30_000L) {
            try {
                try {
                    composeRule.onNodeWithTag("report-home-list")
                        .performScrollToNode(hasText(text))
                } catch (_: AssertionError) {
                }
                composeRule.onNodeWithText(text).assertIsDisplayed()
                true
            } catch (_: AssertionError) {
                false
            }
        }
    }

    private fun awaitPreviewPage() {
        composeRule.waitUntil(90_000L) {
            composeRule.onAllNodesWithTag("preview-page").fetchSemanticsNodes().isNotEmpty()
        }
        val page = composeRule.onNodeWithTag("preview-page")
        val screen = composeRule.onNodeWithTag("report-preview-screen")
        var displayed = false
        repeat(16) {
            if (!displayed) {
                displayed = try {
                    page.assertIsDisplayed()
                    true
                } catch (_: AssertionError) {
                    screen.performTouchInput { swipeUp() }
                    false
                }
            }
        }
        assertTrue("A real preview page must be visible before export/recovery", displayed)
    }

    private fun acceptVisibleWarnings() {
        if (composeRule.onAllNodesWithText("Lihat").fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()) {
            runCatching { composeRule.onNodeWithText("Lihat").performScrollTo().performClick() }
            composeRule.waitForIdle()
        }
        listOf("no-photos", "missing-location", "missing-report-note", "unmapped-photos").forEach { warning ->
            val tag = "preview-warning-accept-$warning"
            if (composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()) {
                composeRule.onNodeWithTag(tag).performScrollTo().performClick()
            }
        }
    }

    private fun assertNotificationDenied() {
        assertEquals(36, Build.VERSION.SDK_INT)
        assertEquals(
            PackageManager.PERMISSION_DENIED,
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS),
        )
    }

    private fun shellOutput(command: String): String {
        val descriptor = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(command)
        return ParcelFileDescriptor.AutoCloseInputStream(descriptor).bufferedReader().use { it.readText() }.trim()
    }


    private fun interruptedTemps(directory: File): List<File> =
        directory.listFiles().orEmpty().filter { it.isFile && it.name.startsWith("fotolapor-") && it.name.endsWith(".pdf.tmp") }

    private fun finalPdfs(directory: File): List<File> =
        directory.listFiles().orEmpty().filter { it.isFile && it.extension == "pdf" }

    private fun evidenceDirectory(): File = requireNotNull(context.getExternalFilesDir("gate-2-p06/$token"))

    private fun checkpointFile(): File = File(evidenceDirectory(), "prepare-state.txt")

    private fun readCheckpoint(): Map<String, String> = checkpointFile().readLines().associate { line ->
        val separator = line.indexOf('=')
        require(separator > 0)
        line.substring(0, separator) to line.substring(separator + 1)
    }

    private fun saveScreenshot(name: String) {
        val directory = evidenceDirectory()
        assertTrue(directory.isDirectory || directory.mkdirs())
        val screenshot = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        try {
            FileOutputStream(File(directory, name)).use { output ->
                assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, output))
            }
        } finally {
            screenshot.recycle()
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    private fun cleanupFixture() {
        val reportId = reportIdForCleanup ?: runCatching { readCheckpoint()["reportId"] }.getOrNull()
        if (reportId != null) {
            runCatching {
                WorkManager.getInstance(context)
                    .cancelUniqueWork(ProductPdfExportCoordinator.uniqueWorkName(reportId)).result.get()
            }
            runCatching { ProductPdfExportJobStore(File(context.filesDir, "product-pdf-jobs")).deleteArtifactsForReport(reportId) }
            File(context.filesDir, "reports/$reportId").deleteRecursively()
            File(context.cacheDir, "fotolapor-exports/$reportId").deleteRecursively()
        }
        runCatching { runBlocking { PreferenceActiveReportStore(context, activeKey).set(null) } }
        context.deleteDatabase(databaseName)
    }

    private companion object {
        const val PHOTO_COUNT = 300
    }
}
