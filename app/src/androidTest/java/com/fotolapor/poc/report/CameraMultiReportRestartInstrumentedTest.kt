package com.fotolapor.poc.report

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToLog
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.report.data.PhotoRepository
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportDraft
import com.fotolapor.poc.report.data.ReportRepository
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement

@RunWith(AndroidJUnit4::class)
class CameraMultiReportRestartInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val arguments by lazy { InstrumentationRegistry.getArguments() }
    private val phase by lazy { arguments.getString("cameraSequencePhase") }
    private val token by lazy {
        requireNotNull(arguments.getString("cameraSequenceToken"))
            .also { require(it.matches(Regex("[0-9a-f]{32}"))) }
    }
    private val databaseName by lazy { "reports_test_$token.db" }
    private val activeKey by lazy { "active_report_test_$token" }
    private val templateDirectoryName by lazy { "templates_test_$token" }
    private val reportATitle by lazy { "QA V2-07-08 Camera A $token" }
    private val reportBTitle by lazy { "QA V2-07-08 Camera B $token" }
    private val composeRule = createAndroidComposeRule<ReportHomeTestActivity>()
    private lateinit var database: ReportDatabase
    private lateinit var repository: ReportRepository
    private lateinit var photoRepository: PhotoRepository
    private var verifiedAfterRestart = false
    private val cleanupReportIds = linkedSetOf<String>()
    private val cleanupSourcePaths = linkedSetOf<String>()
    private val cleanupDerivativePaths = linkedSetOf<String>()

    private val isolatedDatabaseRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                assumeTrue("Host must select capture, verify, or cleanup phase", phase in setOf("capture", "verify", "cleanup"))
                ReportHomeTestActivity.testDatabaseName = databaseName
                ReportHomeTestActivity.testActiveKey = activeKey
                ReportHomeTestActivity.testOnboardingMode = false
                ReportHomeTestActivity.testTemplateStoreDirectoryName = templateDirectoryName
                try {
                    base.evaluate()
                } finally {
                    if ((phase == "verify" && verifiedAfterRestart) || phase == "cleanup") {
                        cleanupFixture()
                    }
                    ReportHomeTestActivity.testDatabaseName = null
                    ReportHomeTestActivity.testActiveKey = null
                    ReportHomeTestActivity.testTemplateStoreDirectoryName = null
                    ReportHomeTestActivity.testOnboardingMode = false
                }
            }
        }
    }

    @get:Rule val rule: TestRule = RuleChain.outerRule(isolatedDatabaseRule).around(composeRule)

    @Before fun setUp() {
        database = ReportDatabase.open(context, databaseName)
        repository = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, activeKey))
        photoRepository = PhotoRepository(database, context.filesDir)
    }
 
    @After fun tearDown() {
        // Runtime permission revocation kills the instrumented app process on Android.
        // The host runner restores the emulator's original permission after instrumentation exits.
        database.close()
    }


    @Test fun rapidCameraCapturesStayWithTheirReportAcrossSwitchAndProcessRestart() {
        when (phase) {
            "capture" -> captureAndSwitchReports()
            "verify" -> {
                verifyAfterProcessRestart()
                verifiedAfterRestart = true
            }
            "cleanup" -> collectExistingFixtureForCleanup()
        }
    }

    private fun captureAndSwitchReports() {
        assertTrue("The isolated capture-phase database must start empty.", runBlocking { repository.allReports() }.isEmpty())
        assertEquals(null, runBlocking { repository.activeReportId() })
        ensureCameraPermission()
        createTestProject()

        createFirstReport(reportATitle)
        composeRule.onNodeWithTag("bottom-nav-home").performClick()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("dashboard-create-report"))
        composeRule.onNodeWithTag("dashboard-create-report").performClick()
        composeRule.previewAndUseTemplate("select-builtin-template-builtin.ac")
        fillMetadata(reportBTitle)
        composeRule.onNodeWithText("Simpan laporan").performScrollTo().performClick()
        awaitPersistedReport(reportBTitle)

        val reports = runBlocking { repository.allReports() }
        assertEquals(2, reports.size)
        val reportA = reports.single { it.title == reportATitle }
        val reportB = reports.single { it.title == reportBTitle }
        assertEquals("Both reports must belong to the same project.", reportA.projectId, reportB.projectId)
        cleanupReportIds += listOf(reportA.id, reportB.id)

        selectActiveReport(reportA.id)
        openCameraForActiveReport(reportA)
        capturePhoto(reportA.id, 1)
        capturePhoto(reportA.id, 2)
        saveEvidenceScreenshot("report-a-camera-two-captures.png")
        returnCameraToReportDetail(reportATitle)
        assertReportPhotosInDatabase(reportA.id, expectedCount = 2)
        assertPhotoPreviews(2)
        saveEvidenceScreenshot("report-a-detail-two-photos.png")
        returnToDashboard(reportA.id, reportATitle)

        selectActiveReport(reportB.id)
        openCameraForActiveReport(reportB)
        capturePhoto(reportB.id, 1)
        saveEvidenceScreenshot("report-b-camera-one-capture.png")
        returnCameraToReportDetail(reportBTitle)
        assertReportPhotosInDatabase(reportB.id, expectedCount = 1)
        assertPhotoPreviews(1)
        saveEvidenceScreenshot("report-b-detail-one-photo.png")
        assertReportPhotosInDatabase(reportA.id, expectedCount = 2)
        returnToDashboard(reportB.id, reportBTitle)
        selectActiveReport(reportA.id)
        openReportDetails(reportA.id, reportATitle)
        assertPhotoPreviews(2)
        saveEvidenceScreenshot("report-a-after-switch-back.png")
        returnToDashboard(reportA.id, reportATitle)
        assertEquals(reportA.id, runBlocking { repository.activeReportId() })
        writeSnapshot("before-restart.tsv", reportA.id, reportB.id)
        collectCleanupFor(listOf(reportA.id, reportB.id))
    }

    private fun verifyAfterProcessRestart() {
        val before = readSnapshot("before-restart.tsv")
        assertEquals(before.reportAId, before.activeReportId)
        val reports = runBlocking { repository.allReports() }
        assertEquals(2, reports.size)
        val reportA = requireNotNull(runBlocking { repository.report(before.reportAId) })
        val reportB = requireNotNull(runBlocking { repository.report(before.reportBId) })
        assertEquals(reportATitle, reportA.title)
        assertEquals(reportBTitle, reportB.title)
        assertEquals(before.reportAId, runBlocking { repository.activeReportId() })
        assertSnapshotMatchesDatabase(before, "A", reportA.id, expectedCount = 2)
        assertSnapshotMatchesDatabase(before, "B", reportB.id, expectedCount = 1)
        cleanupReportIds += listOf(reportA.id, reportB.id)
        collectCleanupFor(listOf(reportA.id, reportB.id))

        val list = composeRule.onNodeWithTag("report-home-list")
        list.performScrollToNode(hasTestTag("report-row-${reportA.id}"))
        composeRule.onNodeWithTag("report-row-${reportA.id}").assertIsDisplayed()
        list.performScrollToNode(hasTestTag("report-row-${reportB.id}"))
        composeRule.onNodeWithTag("report-row-${reportB.id}").assertIsDisplayed()
        saveEvidenceScreenshot("dashboard-after-process-restart.png")
        openReportDetails(reportA.id, reportATitle)
        assertPhotoPreviews(2)
        saveEvidenceScreenshot("report-a-reopened-after-process-restart.png")
        returnToDashboard(reportA.id, reportATitle)
        openReportDetails(reportB.id, reportBTitle)
        assertPhotoPreviews(1)
        composeRule.onAllNodesWithContentDescription("Preview foto 2").assertCountEquals(0)
        saveEvidenceScreenshot("report-b-reopened-after-process-restart.png")
        writeSnapshot("after-restart.tsv", reportA.id, reportB.id)
    }

    private fun createTestProject() {
        val projectName = "QA Camera $token"
        val list = composeRule.onNodeWithTag("report-home-list")
                composeRule.onNodeWithTag("project-create").performClick()
        composeRule.onNodeWithTag("project-name").performTextReplacement(projectName)
        composeRule.onNodeWithTag("project-save").performClick()
        composeRule.waitUntil(10_000L) {
            runCatching {
                composeRule.onNodeWithTag("active-project").assertTextEquals("Proyek aktif: $projectName")
            }.isSuccess
        }
    }

    private fun createFirstReport(title: String) {
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasTestTag("dashboard-create-report"))
        composeRule.onNodeWithTag("dashboard-create-report").performClick()
        composeRule.previewAndUseTemplate("select-builtin-template-builtin.sales")
        fillMetadata(title)
        composeRule.onNodeWithText("Simpan laporan").performScrollTo().performClick()
        awaitPersistedReport(title)
    }

    private fun awaitPersistedReport(title: String) {
        composeRule.waitUntil(15_000L) {
            val report = runBlocking { repository.allReports().singleOrNull { it.title == title } }
            report != null && runBlocking { repository.activeReportId() } == report.id
        }
        awaitVisible("Semua laporan")
    }
    private fun fillMetadata(title: String) {
        composeRule.waitUntil(10_000L) {
            runCatching { composeRule.onNodeWithTag("new-report-staff").assertExists() }.isSuccess
        }
        val list = composeRule.onNodeWithTag("report-home-list")
        list.performScrollToNode(hasText("Judul"))
        composeRule.onNodeWithText("Judul").performTextReplacement(title)
        list.performScrollToNode(hasText("Tanggal"))
        composeRule.onNodeWithText("Tanggal").performTextReplacement("2026-10-28")
        list.performScrollToNode(hasTestTag("new-report-staff"))
        composeRule.onNodeWithTag("new-report-staff").performTextReplacement("QA Fixture")
    }

    private fun selectActiveReport(reportId: String) {
        if (runBlocking { repository.activeReportId() } != reportId) {
            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasTestTag("select-active-$reportId"))
            composeRule.onNodeWithTag("select-active-$reportId").performScrollTo().performClick()
            composeRule.waitUntil(10_000L) { runBlocking { repository.activeReportId() } == reportId }
        }
        assertEquals(reportId, runBlocking { repository.activeReportId() })
    }

    private fun openCameraForActiveReport(report: ReportDraft) {
        composeRule.onNodeWithTag("bottom-nav-home").performClick()
        val list = composeRule.onNodeWithTag("report-home-list")
        list.performScrollToNode(hasTestTag("report-row-${report.id}"))
        list.performScrollToNode(hasText("Lanjutkan laporan aktif"))
        composeRule.onNodeWithText("Lanjutkan laporan aktif").performClick()
        try {
            awaitReportDetail(report.title)
        } catch (failure: Throwable) {
            composeRule.onRoot(useUnmergedTree = true).printToLog("CameraRestartReportDetailBeforeCamera")
            saveEvidenceScreenshot("report-detail-not-visible-before-camera.png")
            throw failure
        }
        saveEvidenceScreenshot("report-before-camera-${report.id}.png")
        list.performScrollToNode(hasTestTag("open-camera"))
        composeRule.onNodeWithTag("open-camera").assertIsDisplayed().performClick()
        composeRule.waitUntil(20_000L) {
            runCatching { composeRule.onNodeWithTag("camera-preview-streaming").assertExists() }.isSuccess
        }
        composeRule.onNodeWithTag("camera-report-title").assertTextEquals(report.title)
        assertEquals(report.id, runBlocking { repository.activeReportId() })
    }

    private fun capturePhoto(reportId: String, expectedCount: Int) {
        val capture = composeRule.onNodeWithTag("camera-capture")
        composeRule.waitUntil(20_000L) { runCatching { capture.assertIsDisplayed().assertIsEnabled() }.isSuccess }
        capture.performScrollTo().performClick()
        composeRule.waitUntil(60_000L) {
            runCatching {
                composeRule.onNodeWithTag("camera-photo-count").assertTextEquals("Foto: $expectedCount")
                capture.assertIsEnabled()
            }.isSuccess
        }
        awaitVisible("Foto $expectedCount tersimpan dalam laporan ini.")
        assertReportPhotosInDatabase(reportId, expectedCount)
    }

    private fun returnCameraToReportDetail(title: String) {
        composeRule.onNodeWithTag("camera-back").performClick()
        awaitReportDetail(title)
    }

    private fun awaitReportDetail(title: String) {
        val list = composeRule.onNodeWithTag("report-home-list")
        val marker = "Laporan tersimpan di perangkat ini."
        list.performScrollToNode(hasText(marker))
        composeRule.onNodeWithText(marker).assertIsDisplayed()
        list.performScrollToNode(hasText(title))
        composeRule.onNodeWithText(title).assertIsDisplayed()
    }


    private fun returnToDashboard(reportId: String, title: String) {
        val list = composeRule.onNodeWithTag("report-home-list")
        list.performScrollToNode(hasText("Kembali ke laporan"))
        composeRule.onNodeWithText("Kembali ke laporan").assertIsDisplayed().performClick()
        try {
            list.performScrollToNode(hasTestTag("report-row-$reportId"))
        } catch (failure: AssertionError) {
            saveEvidenceScreenshot("report-row-missing-after-back-$reportId.png")
            throw AssertionError("Report $title did not return to its report list.", failure)
        }
        composeRule.onNodeWithTag("report-row-$reportId").assertIsDisplayed()
        composeRule.onNodeWithTag("bottom-nav-home").performClick()
        try {
            list.performScrollToNode(hasTestTag("dashboard-create-report"))
        } catch (failure: AssertionError) {
            saveEvidenceScreenshot("dashboard-create-missing-after-back-$reportId.png")
            throw AssertionError("Dashboard create action missing after returning from $title.", failure)
        }
        composeRule.onNodeWithTag("dashboard-create-report").assertIsDisplayed()
        list.performScrollToNode(hasTestTag("report-row-$reportId"))
        saveEvidenceScreenshot("dashboard-after-back-$reportId.png")
    }

    private fun openReportDetails(reportId: String, title: String) {
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasTestTag("report-row-$reportId"))
        composeRule.onNodeWithTag("report-row-$reportId").performClick()
        awaitReportDetail(title)
    }

    private fun assertPhotoPreviews(expectedCount: Int) {
        val list = composeRule.onNodeWithTag("report-home-list")
        for (index in 1..expectedCount) {
            list.performScrollToNode(hasContentDescription("Preview foto $index"))
            composeRule.onNodeWithContentDescription("Preview foto $index").assertIsDisplayed()
        }
    }

    private fun assertReportPhotosInDatabase(reportId: String, expectedCount: Int) {
        val rows = runBlocking { photoRepository.photosForReport(reportId) }
        assertEquals(expectedCount, rows.size)
        assertTrue(rows.all { it.reportId == reportId && it.sourceKind == "CAMERA" })
        rows.forEach { photo ->
            val source = File(context.filesDir, photo.sourceRelativePath)
            assertTrue("Captured original must exist: ${photo.sourceRelativePath}", source.isFile)
            assertEquals(photo.byteSize, source.length())
            assertEquals(photo.sourceSha256, sha256(source))
            assertEquals("DERIVATIVE_READY", photo.processingStatus)
            assertTrue(photo.derivativeRelativePath?.let { File(context.filesDir, it).isFile } == true)
        }
    }

    private fun writeSnapshot(name: String, reportAId: String, reportBId: String) {
        val output = File(evidenceDirectory(), name)
        val lines = buildList {
            add("REPORT\tA\t$reportAId")
            add("REPORT\tB\t$reportBId")
            add("ACTIVE\t${runBlocking { repository.activeReportId() }}")
            listOf("A" to reportAId, "B" to reportBId).forEach { (slot, reportId) ->
                runBlocking { photoRepository.photosForReport(reportId) }.forEach { photo ->
                    add(
                        listOf(
                            "PHOTO", slot, photo.id, photo.reportId, photo.sourceSha256,
                            photo.byteSize.toString(), photo.sourceRelativePath,
                            photo.derivativeRelativePath.orEmpty(),
                        ).joinToString("\t"),
                    )
                }
            }
        }
        output.writeText(lines.joinToString("\n", postfix = "\n"))
    }

    private fun readSnapshot(name: String): Snapshot {
        val lines = File(evidenceDirectory(), name).readLines()
        val reportAId = lines.single { it.startsWith("REPORT\tA\t") }.split('\t')[2]
        val reportBId = lines.single { it.startsWith("REPORT\tB\t") }.split('\t')[2]
        val activeId = lines.single { it.startsWith("ACTIVE\t") }.split('\t')[1]
        val photos = lines.filter { it.startsWith("PHOTO\t") }.map { line ->
            val fields = line.split('\t')
            PhotoSnapshot(
                slot = fields[1],
                id = fields[2],
                reportId = fields[3],
                sha256 = fields[4],
                byteSize = fields[5].toLong(),
                sourceRelativePath = fields[6],
                derivativeRelativePath = fields[7],
            )
        }
        return Snapshot(reportAId, reportBId, activeId, photos)
    }

    private fun assertSnapshotMatchesDatabase(
        snapshot: Snapshot,
        slot: String,
        reportId: String,
        expectedCount: Int,
    ) {
        val expected = snapshot.photos.filter { it.slot == slot }
        val actual = runBlocking { photoRepository.photosForReport(reportId) }
        assertEquals(expectedCount, expected.size)
        assertEquals(expectedCount, actual.size)
        expected.forEach { before ->
            assertEquals(reportId, before.reportId)
            val photo = actual.single { it.id == before.id }
            assertEquals(before.sha256, photo.sourceSha256)
            assertEquals(before.byteSize, photo.byteSize)
            assertEquals(before.sourceRelativePath, photo.sourceRelativePath)
            assertEquals(before.derivativeRelativePath, photo.derivativeRelativePath)
            val source = File(context.filesDir, photo.sourceRelativePath)
            assertTrue(source.isFile)
            assertEquals(before.sha256, sha256(source))
            assertTrue(photo.derivativeRelativePath?.let { File(context.filesDir, it).isFile } == true)
        }
    }

    private fun collectCleanupFor(reportIds: List<String>) {
        reportIds.forEach { reportId ->
            cleanupReportIds += reportId
            runBlocking { photoRepository.photosForReport(reportId) }.forEach { photo ->
                if (photo.sourceRelativePath.startsWith("photos/$reportId/") && !photo.sourceRelativePath.contains("..")) {
                    cleanupSourcePaths += photo.sourceRelativePath
                }
                photo.derivativeRelativePath?.takeIf {
                    it.startsWith("photo-derivatives/$reportId/") && !it.contains("..")
                }?.let(cleanupDerivativePaths::add)
            }
        }
    }


    private fun collectExistingFixtureForCleanup() {
        val fixtureReports = runBlocking { repository.allReports() }
            .filter { it.title == reportATitle || it.title == reportBTitle }
        collectCleanupFor(fixtureReports.map { it.id })
    }

    private fun cleanupFixture() {
        runBlocking { PreferenceActiveReportStore(context, activeKey).set(null) }
        cleanupSourcePaths.forEach { File(context.filesDir, it).delete() }
        cleanupDerivativePaths.forEach { File(context.filesDir, it).delete() }
        cleanupReportIds.forEach { reportId ->
            File(context.filesDir, "photos/$reportId").takeIf { it.isDirectory && it.listFiles().isNullOrEmpty() }?.delete()
            File(context.filesDir, "photo-derivatives/$reportId")
                .takeIf { it.isDirectory && it.listFiles().isNullOrEmpty() }?.delete()
        }
        context.deleteDatabase(databaseName)
        File(context.filesDir, templateDirectoryName).deleteRecursively()
    }

    private fun ensureCameraPermission() {
        if (context.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(
                context.packageName,
                Manifest.permission.CAMERA,
            )
        }
        assertEquals(PackageManager.PERMISSION_GRANTED, context.checkSelfPermission(Manifest.permission.CAMERA))
    }

    private fun awaitVisible(text: String) {
        composeRule.waitUntil(15_000L) {
            runCatching { composeRule.onNodeWithText(text).performScrollTo().assertIsDisplayed() }.isSuccess
        }
    }

    private fun saveEvidenceScreenshot(name: String) {
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        val output = File(evidenceDirectory(), name)
        try {
            FileOutputStream(output).use { stream -> assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) }
        } finally {
            bitmap.recycle()
        }
        assertTrue(output.isFile && output.length() > 0L)
    }

    private fun evidenceDirectory(): File {
        val directory = File(requireNotNull(context.getExternalFilesDir("test-evidence")), "camera-sequence-$token")
        assertTrue(directory.isDirectory || directory.mkdirs())
        return directory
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

    private data class Snapshot(
        val reportAId: String,
        val reportBId: String,
        val activeReportId: String,
        val photos: List<PhotoSnapshot>,
    )

    private data class PhotoSnapshot(
        val slot: String,
        val id: String,
        val reportId: String,
        val sha256: String,
        val byteSize: Long,
        val sourceRelativePath: String,
        val derivativeRelativePath: String,
    )
}
