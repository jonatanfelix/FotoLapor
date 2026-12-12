package com.fotolapor.poc.report

import android.content.Context
import android.Manifest
import android.app.UiAutomation
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.printToLog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.test.core.app.ApplicationProvider
import androidx.exifinterface.media.ExifInterface
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsActions
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.PreferenceLastProjectStore
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.ReportRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ReportHomeProjectInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val token = UUID.randomUUID().toString().replace("-", "")
    private val databaseName = "reports_test_$token.db"
    private val activeKey = "active_report_test_$token"
    private val lastProjectKey = "last_project_test_$token"
    private val composeRule = createAndroidComposeRule<ReportHomeTestActivity>()
    private val setup = TestRule { base, description ->
        object : Statement() {
            override fun evaluate() {
                ReportHomeTestActivity.testDatabaseName = databaseName
                ReportHomeTestActivity.testActiveKey = activeKey
                ReportHomeTestActivity.testLastProjectKey = lastProjectKey
                ReportHomeTestActivity.testFontScaleOverride =
                    if (description.methodName.contains("200Percent")) 2.0f else 1.0f
                try { base.evaluate() } finally {
                    runBlocking { PreferenceActiveReportStore(context, activeKey).set(null) }
                    runBlocking { PreferenceLastProjectStore(context, lastProjectKey).set(null) }
                    context.deleteDatabase(databaseName)
                    ReportHomeTestActivity.testDatabaseName = null
                    ReportHomeTestActivity.testActiveKey = null
                    ReportHomeTestActivity.testLastProjectKey = null
                    ReportHomeTestActivity.testFontScaleOverride = null
                }
            }
        }
    }
    @get:Rule val rule: TestRule = RuleChain.outerRule(setup).around(composeRule)

    @Test fun reportCannotBeSavedWithoutExplicitProject() {
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(hasTestTag("active-project"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasTestTag("dashboard-create-report"))
        composeRule.onNodeWithTag("dashboard-create-report").performClick()
        composeRule.previewAndUseTemplate("select-builtin-template-builtin.sales")
        composeRule.onNodeWithTag("create-project-empty").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Judul").performTextInput("Tanpa proyek")
        composeRule.onNodeWithTag("new-report-staff").performTextReplacement("Petugas")
        composeRule.onNodeWithText("Simpan laporan").performScrollTo().performClick()
        composeRule.onNodeWithTag("report-action-error").performScrollTo()
            .assertTextEquals("Pilih atau buat proyek sebelum menyimpan laporan.")
        val emptyDb = ReportDatabase.open(context, databaseName)
        try {
            assertEquals(0, runBlocking { emptyDb.reportDao().all().size })
        } finally { emptyDb.close() }

        composeRule.onNodeWithTag("create-project-inline").performScrollTo().performClick()
        composeRule.onNodeWithTag("project-name").performTextInput("Proyek di dalam form")
        composeRule.onNodeWithTag("project-save").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodes(hasText("Proyek aktif: Proyek di dalam form")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("new-report-title").performScrollTo()
        composeRule.onNodeWithText("Tanpa proyek").assertIsDisplayed()
        composeRule.onNodeWithText("Simpan laporan").performScrollTo().performClick()
        val savedDb = ReportDatabase.open(context, databaseName)
        try {
            composeRule.waitUntil(10_000L) { runBlocking { savedDb.reportDao().all().size == 1 } }
            val saved = runBlocking { savedDb.reportDao().all().single() }
            assertEquals("Tanpa proyek", saved.title)
            assertEquals("Proyek di dalam form", runBlocking { savedDb.reportDao().projectById(saved.projectId) }?.name)
        } finally { savedDb.close() }
    }

    @Test fun changingTemplateAfterRejectedSaveReturnsToPicker() {
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(hasTestTag("active-project")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasTestTag("dashboard-create-report"))
        composeRule.onNodeWithTag("dashboard-create-report").performClick()
        composeRule.previewAndUseTemplate("select-builtin-template-builtin.sales")
        composeRule.onNodeWithText("Judul").performTextInput("Tanpa proyek")
        composeRule.onNodeWithTag("new-report-staff").performTextReplacement("Petugas")
        composeRule.onNodeWithText("Simpan laporan").performScrollTo().performClick()
        composeRule.onNodeWithTag("report-action-error").assertIsDisplayed()
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
            .sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Ganti template").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitForIdle()
        composeRule.onRoot().printToLog("FotoLaporProjectNavigation")
        val screenshot = composeRule.onRoot().captureToImage().asAndroidBitmap()
        try {
            File(requireNotNull(context.getExternalFilesDir(null)), "project-template-return.png")
                .outputStream().use { check(screenshot.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally {
            screenshot.recycle()
        }
        composeRule.onNodeWithTag("select-builtin-template-builtin.sales").assertExists()
    }

    @Test fun createdReportUsesSelectedProject() {
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(hasTestTag("active-project"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("project-create").performClick()
        composeRule.onNodeWithTag("project-name").performTextInput("Proyek A")
        composeRule.onNodeWithTag("project-save").performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(hasText("Proyek aktif: Proyek A"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        val screenshot = composeRule.onRoot().captureToImage().asAndroidBitmap()
        try {
            File(requireNotNull(context.getExternalFilesDir(null)), "project-ui-evidence.png")
                .outputStream().use { check(screenshot.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally {
            screenshot.recycle()
        }
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasTestTag("dashboard-create-report"))
        composeRule.onNodeWithTag("dashboard-create-report").performClick()
        composeRule.previewAndUseTemplate("select-builtin-template-builtin.sales")
        val expectedTemplate = BuiltInTemplates.all.first()
        composeRule.onNodeWithText("Judul").performTextInput("Laporan proyek")
        composeRule.onNodeWithTag("new-report-staff").performTextReplacement("Petugas")
        composeRule.onNodeWithText("Simpan laporan").performScrollTo().performClick()
        composeRule.waitUntil(10_000) {
            val db = ReportDatabase.open(context, databaseName)
            try { runBlocking { db.reportDao().all().isNotEmpty() } } finally { db.close() }
        }
        val db = ReportDatabase.open(context, databaseName)
        try {
            val report = runBlocking { db.reportDao().all().single() }
            assertEquals("Proyek A", runBlocking { db.reportDao().projectById(report.projectId) }?.name)
            assertEquals(expectedTemplate.id, report.templateId)
            assertEquals(expectedTemplate.schemaVersion, report.templateSchemaVersion)
            assertEquals(expectedTemplate.contentRevision, report.templateContentRevision)
            assertEquals(expectedTemplate.sha256, report.templateDefinitionSha256)
        } finally { db.close() }
    }


    @Test fun openingProjectShowsItsReportContextAndCreateAction() {
        val database = ReportDatabase.open(context, databaseName)
        val store = PreferenceActiveReportStore(context, activeKey)
        val repository = ReportRepository(database.reportDao(), store)
        val fixture = try {
            runBlocking {
                val project = repository.createProject("Detail Fixture")
                val report = repository.createDraft(project.id, BuiltInTemplates.all.first(),
                    "Laporan Detail", "2026-10-25", "QA", null)
                repeat(2) { index ->
                    database.photoDao().insert(
                        PhotoEntity(
                            id = "detail-photo-${report.id}-$index",
                            reportId = report.id,
                            sourceRelativePath = "fixture/detail-${report.id}-$index.jpg",
                            sourceKind = "IMPORT",
                            sourceSha256 = ('a' + index).toString().repeat(64),
                            mimeType = "image/jpeg",
                            byteSize = 12L,
                            pixelWidth = 4,
                            pixelHeight = 3,
                            captureTimeUtcEpochMs = 1_000L + index,
                            importedAtEpochMs = 1_000L + index,
                            orientationDegrees = 0,
                            sortOrder = index,
                            processingStatus = "SOURCE_SAVED",
                        ),
                    )
                }
                project.id to report.id
            }
        } finally { database.close() }
        composeRule.activityRule.scenario.recreate()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(hasTestTag("active-project")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("project-open-${fixture.first}"))
        composeRule.onNodeWithTag("project-open-${fixture.first}").performClick()
        composeRule.onNodeWithTag("project-detail-title").assertIsDisplayed()
        composeRule.onNodeWithText("1 laporan").assertIsDisplayed()
        composeRule.onNodeWithTag("project-detail-create-report").assertIsDisplayed()
        composeRule.onNodeWithTag("project-detail-create-report").performClick()
        composeRule.onNodeWithTag("select-builtin-template-builtin.sales").assertExists()
        composeRule.activityRule.scenario.onActivity { activity ->
            activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.onNodeWithTag("project-detail-title").assertIsDisplayed()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("report-row-${fixture.second}"))
        composeRule.onNodeWithTag("report-row-${fixture.second}").assertIsDisplayed()
        val detailScreenshot = composeRule.onRoot().captureToImage().asAndroidBitmap()
        try {
            File(requireNotNull(context.getExternalFilesDir(null)), "project-detail.png")
                .outputStream().use { check(detailScreenshot.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally { detailScreenshot.recycle() }
        composeRule.onNodeWithTag("report-row-${fixture.second}").performClick()
        composeRule.onNodeWithTag("report-project-breadcrumb").assertIsDisplayed()
        composeRule.onNodeWithText("Detail Fixture", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Laporan Detail").assertIsDisplayed()
        composeRule.onNodeWithText("Draf").assertIsDisplayed()
        // The photo-first workspace keeps metadata in Detail, not in a second read-only list.
        val saved = ReportDatabase.open(context, databaseName)
        try {
            val row = requireNotNull(runBlocking { saved.reportDao().byId(fixture.second) })
            assertEquals(fixture.first, row.projectId)
            assertEquals("2026-10-25", row.jobDate)
            assertEquals("DRAFT", row.status)
            assertEquals("AUTO", row.photoOrderMode)
            assertEquals("QA", row.staffName)
            assertEquals(BuiltInTemplates.all.first().name, row.templateName)
        } finally { saved.close() }
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("edit-report-details"))
        composeRule.onNodeWithTag("edit-report-details").assertExists()
        val reportDetailScreenshot = composeRule.onRoot().captureToImage().asAndroidBitmap()
        try {
            File(requireNotNull(context.getExternalFilesDir(null)), "report-detail-project-aware.png")
                .outputStream().use {
                    check(reportDetailScreenshot.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
        } finally { reportDetailScreenshot.recycle() }
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("report-project-breadcrumb"))
        composeRule.onNodeWithTag("report-project-breadcrumb").performClick()
        composeRule.onNodeWithTag("project-detail-title").assertIsDisplayed()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("report-row-${fixture.second}"))
        composeRule.onNodeWithTag("report-row-${fixture.second}").performClick()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("edit-report-details"))
        composeRule.onNodeWithTag("edit-report-details").assertExists()
        repeat(2) { index ->
            val tag = "photo-strip-detail-photo-${fixture.second}-$index"
            composeRule.waitUntil(10_000L) {
                runCatching {
                    composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasTestTag(tag))
                    composeRule.onNodeWithTag(tag).assertIsDisplayed()
                }.isSuccess
            }
        }
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("import-photos"))
        composeRule.onNodeWithTag("import-photos").assertIsDisplayed()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("open-report-preview"))
        composeRule.onNodeWithTag("open-report-preview").performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(hasTestTag("preview-primary-action")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("preview-primary-action").assertIsDisplayed()

    }
    @Test fun lastProjectRestoresAsVisibleContextWithoutChangingActiveReport() {
        val database = ReportDatabase.open(context, databaseName)
        val repository = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, activeKey))
        val ids = try {
            runBlocking {
                val project = repository.createProject("Proyek Terakhir")
                val report = repository.createDraft(project.id, BuiltInTemplates.all.first(),
                    "Laporan Aktif", "2026-10-25", "QA", null)
                PreferenceActiveReportStore(context, activeKey).set(report.id)
                PreferenceLastProjectStore(context, lastProjectKey).set(project.id)
                project.id to report.id
            }
        } finally { database.close() }
        composeRule.activityRule.scenario.recreate()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(hasText("Proyek aktif: Proyek Terakhir")).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(ids.first, runBlocking { PreferenceLastProjectStore(context, lastProjectKey).get() })
        assertEquals(ids.second, runBlocking { PreferenceActiveReportStore(context, activeKey).get() })
    }
    @Test fun selectingProjectShowsOnlyItsReportsWithoutChangingActiveReport() {
        val database = ReportDatabase.open(context, databaseName)
        val store = PreferenceActiveReportStore(context, activeKey)
        val repository = ReportRepository(database.reportDao(), store)
        val fixture = try {
            runBlocking {
                val firstProject = repository.createProject("Alpha Fixture")
                val secondProject = repository.createProject("Beta Fixture")
                val first = repository.createDraft(firstProject.id, BuiltInTemplates.all.first(),
                    "Report Alpha", "2026-10-25", "QA", null)
                val second = repository.createDraft(secondProject.id, BuiltInTemplates.all.first(),
                    "Report Beta", "2026-10-25", "QA", null)
                Triple(firstProject.id, first.id, second.id)
            }
        } finally {
            database.close()
        }
        composeRule.activityRule.scenario.recreate()
        val projectTag = "project-open-${fixture.first}"
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(hasTestTag("active-project")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasTestTag(projectTag))
        composeRule.onNodeWithTag(projectTag).performClick()
        composeRule.waitUntil(10_000) {
            runBlocking { PreferenceLastProjectStore(context, lastProjectKey).get() == fixture.first }
        }
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("report-row-${fixture.second}"))
        val otherProjectVisible = runCatching {
            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasTestTag("report-row-${fixture.third}"))
        }.isSuccess
        assertFalse("A different project's report must not appear in the selected Project", otherProjectVisible)
        assertTrue(runBlocking { store.get() == fixture.third })
        val home = composeRule.onNodeWithTag("report-home-list")
        home.performScrollToNode(hasTestTag("project-detail-back"))
        composeRule.onNodeWithTag("project-detail-back").performClick()
        home.performScrollToNode(hasTestTag("dashboard-capture"))
        composeRule.onNodeWithTag("dashboard-capture").assertTextEquals("Ambil foto · pilih laporan dulu").performClick()
        composeRule.onNodeWithTag("camera-report-title").assertDoesNotExist()
        composeRule.onNodeWithText("Pilih laporan dari proyek Alpha Fixture.").assertIsDisplayed()
        assertEquals(fixture.third, runBlocking { store.get() })
        composeRule.onNodeWithTag("camera-needs-report-choose").performClick()
        home.performScrollToNode(hasTestTag("report-row-${fixture.second}"))
        composeRule.onNodeWithTag("report-row-${fixture.third}").assertDoesNotExist()
        composeRule.onNodeWithTag("report-row-${fixture.second}").performClick()
        home.performScrollToNode(hasTestTag("open-camera"))
        composeRule.onNodeWithTag("open-camera").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodes(hasTestTag("camera-report-title")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("camera-report-title").assertTextEquals("Report Alpha")
        assertEquals(fixture.second, runBlocking { store.get() })
        val cameraRouteScreenshot = composeRule.onRoot().captureToImage().asAndroidBitmap()
        try {
            File(requireNotNull(context.getExternalFilesDir(null)), "project-switch-active-camera.png")
                .outputStream().use {
                    check(cameraRouteScreenshot.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
        } finally { cameraRouteScreenshot.recycle() }
    }

    @Test fun newlyCreatedProjectWithNoReportsNeverOpensThePreviousProjectsCamera() {
        val active = PreferenceActiveReportStore(context, activeKey)
        val last = PreferenceLastProjectStore(context, lastProjectKey)
        val db = ReportDatabase.open(context, databaseName)
        try {
            val repository = ReportRepository(db.reportDao(), active)
            val old = runBlocking {
                val project = repository.createProject("Proyek Lama")
                last.set(project.id)
                repository.createDraft(project.id, BuiltInTemplates.all.first(),
                    "Laporan Lama", "2026-12-12", "QA", null)
            }
            composeRule.activityRule.scenario.recreate()
            composeRule.waitUntil(10_000L) {
                composeRule.onAllNodes(hasText("Proyek aktif: Proyek Lama")).fetchSemanticsNodes().isNotEmpty()
            }
            val home = composeRule.onNodeWithTag("report-home-list")
            home.performScrollToNode(hasTestTag("project-create"))
            composeRule.onNodeWithTag("project-create").performClick()
            composeRule.onNodeWithTag("project-name").performTextInput("Proyek Baru")
            composeRule.onNodeWithTag("project-save").performClick()
            composeRule.waitUntil(10_000L) {
                composeRule.onAllNodes(hasText("Proyek aktif: Proyek Baru")).fetchSemanticsNodes().isNotEmpty()
            }
            // Switching to an empty project must not expose the previous report as a capture target.
            composeRule.onNodeWithTag("dashboard-create-report").assertIsDisplayed()
            composeRule.onAllNodes(hasTestTag("dashboard-active-report")).fetchSemanticsNodes().let {
                assertTrue("Previous project's report must not appear on the dashboard", it.isEmpty())
            }
            home.performScrollToNode(hasTestTag("dashboard-capture"))
            composeRule.onNodeWithTag("dashboard-capture").assertTextEquals("Ambil foto · pilih laporan dulu")
            composeRule.onNodeWithTag("bottom-nav-camera").performClick()
            composeRule.onNodeWithTag("camera-report-title").assertDoesNotExist()
            composeRule.onNodeWithTag("camera-needs-report-choose").assertDoesNotExist()
            composeRule.onNodeWithText("Belum ada laporan aktif di proyek Proyek Baru.").assertIsDisplayed()
            assertEquals(old.id, runBlocking { active.get() })
            composeRule.onNodeWithTag("camera-needs-report-create").performClick()
            composeRule.previewAndUseTemplate("select-builtin-template-builtin.sales")
            composeRule.onNodeWithTag("report-project").assertTextEquals("Proyek aktif: Proyek Baru")
            composeRule.onNodeWithTag("new-report-title").performTextInput("Laporan Baru")
            composeRule.onNodeWithTag("new-report-staff").performTextReplacement("QA")
            composeRule.onNodeWithText("Simpan laporan").performScrollTo().performClick()
            composeRule.waitUntil(15_000L) {
                composeRule.onAllNodes(hasTestTag("camera-report-title")).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("camera-report-title").assertTextEquals("Laporan Baru")
            runBlocking {
                val current = repository.allReports().single { it.title == "Laporan Baru" }
                assertEquals(current.id, active.get())
                assertEquals(current.projectId, last.get())
                assertTrue(current.projectId != old.projectId)
                assertEquals(old.projectId, repository.report(old.id)?.projectId)
                assertTrue(db.photoDao().allPhotosForReport(old.id).isEmpty())
            }
        } finally { db.close() }
    }

    @Test fun archiveAndRestoreProjectPreservesReportAndActiveSession() {
        val database = ReportDatabase.open(context, databaseName)
        val store = PreferenceActiveReportStore(context, activeKey)
        val repository = ReportRepository(database.reportDao(), store)
        val fixture = try {
            runBlocking {
                val project = repository.createProject("Proyek Arsip")
                val report = repository.createDraft(project.id, BuiltInTemplates.all.first(),
                    "Laporan Arsip", "2026-10-25", "QA", null)
                PreferenceLastProjectStore(context, lastProjectKey).set(project.id)
                database.photoDao().insert(
                    PhotoEntity(
                        id = "archive_photo",
                        reportId = report.id,
                        sourceRelativePath = "fixture/archive.jpg",
                        sourceKind = "CAMERA",
                        sourceSha256 = "a".repeat(64),
                        mimeType = "image/jpeg",
                        byteSize = 12L,
                        pixelWidth = 4,
                        pixelHeight = 3,
                        captureTimeUtcEpochMs = 1_000L,
                        importedAtEpochMs = 2_000L,
                        orientationDegrees = 0,
                        sortOrder = 0,
                        processingStatus = "SOURCE_SAVED",
                    ),
                )
                project.id to report.id
            }
        } finally { database.close() }
        composeRule.activityRule.scenario.recreate()
        val archiveTag = "project-archive-${fixture.first}"
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(hasTestTag("active-project")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasTestTag(archiveTag))
        composeRule.onNodeWithTag(archiveTag).performClick()
        composeRule.onNodeWithTag("project-archive-confirm").performClick()
        composeRule.waitUntil(10_000) {
            runBlocking {
                val db = ReportDatabase.open(context, databaseName)
                try { db.reportDao().projectById(fixture.first)?.isArchived == true } finally { db.close() }
            }
        }
        composeRule.waitUntil(10_000) {
            runBlocking { PreferenceLastProjectStore(context, lastProjectKey).get() == null }
        }
        val archived = ReportDatabase.open(context, databaseName)
        try {
            assertEquals(fixture.first, runBlocking { archived.reportDao().byId(fixture.second) }?.projectId)
            assertEquals(1, runBlocking { archived.photoDao().allPhotosForReport(fixture.second).size })
            assertEquals("fixture/archive.jpg", runBlocking {
                archived.photoDao().allPhotosForReport(fixture.second).single().sourceRelativePath
            })
        } finally { archived.close() }
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("project-open-archived-${fixture.first}"))
        composeRule.onNodeWithTag("project-open-archived-${fixture.first}").performClick()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("report-row-${fixture.second}"))
        composeRule.onNodeWithTag("report-row-${fixture.second}").assertIsDisplayed()
        val archiveScreenshot = composeRule.onRoot().captureToImage().asAndroidBitmap()
        try {
            File(requireNotNull(context.getExternalFilesDir(null)), "project-archive-access.png")
                .outputStream().use { check(archiveScreenshot.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally { archiveScreenshot.recycle() }
        composeRule.onNodeWithTag("project-detail-back").performClick()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("project-restore-${fixture.first}"))
        composeRule.onNodeWithTag("project-restore-${fixture.first}").performClick()
        composeRule.waitUntil(10_000) {
            runBlocking {
                val db = ReportDatabase.open(context, databaseName)
                try { db.reportDao().projectById(fixture.first)?.isArchived == false } finally { db.close() }
            }
        }
        val restored = ReportDatabase.open(context, databaseName)
        try {
            assertEquals(fixture.first, runBlocking { restored.reportDao().byId(fixture.second) }?.projectId)
            assertEquals(fixture.second, runBlocking { store.get() })
        } finally { restored.close() }

    }

    @Test fun twoProjectsAndTenReportsKeepDraftCancellationAndEditsScoped() {
        val database = ReportDatabase.open(context, databaseName)
        val repository = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, activeKey))
        val fixture = try {
            runBlocking {
                val alpha = repository.createProject("Alpha Ten")
                val beta = repository.createProject("Beta One")
                val templates = BuiltInTemplates.all
                val alphaReports = (0 until 10).map { index ->
                    repository.createDraft(
                        projectId = alpha.id,
                        template = templates[index % templates.size],
                        title = "Alpha Report ${index + 1}",
                        jobDate = "2026-10-28",
                        staffName = "Fixture QA",
                        locationText = null,
                    )
                }
                val betaReport = repository.createDraft(
                    projectId = beta.id,
                    template = templates.last(),
                    title = "Beta Report 1",
                    jobDate = "2026-10-28",
                    staffName = "Fixture QA",
                    locationText = null,
                )
                PreferenceLastProjectStore(context, lastProjectKey).set(alpha.id)
                repository.selectActiveReport(alphaReports.last().id)
                Triple(alpha.id, beta.id, alphaReports to betaReport)
            }
        } finally { database.close() }

        val (alphaId, betaId, reportFixture) = fixture
        val (alphaReports, betaReport) = reportFixture
        assertTrue(alphaReports.map { it.templateId }.distinct().size > 1)
        assertEquals(10, alphaReports.size)
        fun storedReports() = ReportDatabase.open(context, databaseName).let { db ->
            try { runBlocking { db.reportDao().all() } } finally { db.close() }
        }
        fun storedReport(id: String) = ReportDatabase.open(context, databaseName).let { db ->
            try { runBlocking { db.reportDao().byId(id) } } finally { db.close() }
        }
        composeRule.activityRule.scenario.recreate()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(hasText("Proyek aktif: Alpha Ten")).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(alphaId, runBlocking { PreferenceLastProjectStore(context, lastProjectKey).get() })

        val evidenceDirectory = requireNotNull(context.getExternalFilesDir(null))
        fun saveScreenshot(name: String) {
            val bitmap = composeRule.onRoot().captureToImage().asAndroidBitmap()
            try {
                File(evidenceDirectory, name).outputStream().use {
                    assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
            } finally { bitmap.recycle() }
        }

        val list = composeRule.onNodeWithTag("report-home-list")
        list.performScrollToNode(hasTestTag("project-open-$betaId"))
        composeRule.onNodeWithTag("project-open-$betaId").performClick()
        composeRule.onNodeWithTag("project-detail-title").assertIsDisplayed()
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasText("Beta One"))
        composeRule.onNodeWithText("Beta One").assertIsDisplayed()
        composeRule.onNodeWithText("1 laporan").assertIsDisplayed()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("report-row-${betaReport.id}"))
        composeRule.onNodeWithTag("report-row-${betaReport.id}").assertIsDisplayed()
        saveScreenshot("two-projects-beta-one-report.png")
        composeRule.onNodeWithTag("project-detail-back").performClick()

        val home = composeRule.onNodeWithTag("report-home-list")
        home.performScrollToNode(hasTestTag("project-open-$alphaId"))
        composeRule.onNodeWithTag("project-open-$alphaId").performClick()
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasText("Alpha Ten"))
        composeRule.onNodeWithText("Alpha Ten").assertIsDisplayed()
        composeRule.onNodeWithText("10 laporan").assertIsDisplayed()
        saveScreenshot("two-projects-alpha-ten-reports-at-detail-entry.png")
        for (report in alphaReports) {
            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasTestTag("report-row-${report.id}"))
            composeRule.onNodeWithTag("report-row-${report.id}").assertIsDisplayed()
        }
        val verifiedDatabase = ReportDatabase.open(context, databaseName)
        try {
            val stored = runBlocking { verifiedDatabase.reportDao().all() }
            assertEquals(11, stored.size)
            assertEquals(10, stored.count { it.projectId == alphaId })
            assertTrue(stored.filter { it.projectId == alphaId }.all { row ->
                val expected = BuiltInTemplates.all.single { it.id == row.templateId }
                row.templateSchemaVersion == expected.schemaVersion &&
                    row.templateContentRevision == expected.contentRevision &&
                    row.templateDefinitionSha256 == expected.sha256
            })
            assertEquals(betaId, stored.single { it.id == betaReport.id }.projectId)
        } finally { verifiedDatabase.close() }
        saveScreenshot("two-projects-alpha-ten-reports-list-scrolled.png")

        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("project-detail-create-report"))
        composeRule.onNodeWithTag("project-detail-create-report").performClick()
        composeRule.waitForIdle()
        composeRule.previewAndUseTemplate("select-builtin-template-builtin.ac")
        composeRule.onNodeWithText("Judul").performTextInput("Cancelled Draft")
        composeRule.onNodeWithTag("new-report-staff").performTextReplacement("Fixture QA")
        composeRule.onNodeWithText("Ganti template").performScrollTo().performClick()
        composeRule.onNodeWithTag("select-builtin-template-builtin.ac").assertExists()
        composeRule.activityRule.scenario.onActivity { activity ->
            activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.onNodeWithTag("project-detail-title").assertIsDisplayed()
        assertEquals(
            "Canceling an uncommitted form must not create a Report.",
            11,
            storedReports().size,
        )

        composeRule.onNodeWithTag("project-detail-create-report").performClick()
        composeRule.previewAndUseTemplate("select-builtin-template-builtin.ac")
        composeRule.onNodeWithText("Judul").performTextInput("Alpha New Draft")
        composeRule.onNodeWithTag("new-report-staff").performTextReplacement("Fixture QA")
        composeRule.onNodeWithText("Simpan laporan").performScrollTo().performClick()
        composeRule.waitUntil(10_000) {
            storedReports().any { it.title == "Alpha New Draft" }
        }
        val created = requireNotNull(storedReports().single { it.title == "Alpha New Draft" })
        assertEquals(alphaId, created.projectId)
        val expectedAc = BuiltInTemplates.all.single { it.id == "builtin.ac" }
        assertEquals(expectedAc.id, created.templateId)
        assertEquals(expectedAc.contentRevision, created.templateContentRevision)
        composeRule.waitUntil(10_000) {
            runBlocking { PreferenceActiveReportStore(context, activeKey).get() } == created.id
        }
        assertEquals(created.id, runBlocking { PreferenceActiveReportStore(context, activeKey).get() })
        composeRule.waitUntil(10_000L) {
            runCatching {
                composeRule.onNodeWithTag("report-home-list")
                    .performScrollToNode(hasTestTag("report-row-${created.id}"))
                composeRule.onNodeWithTag("report-row-${created.id}").assertIsDisplayed()
            }.isSuccess
        }
        composeRule.onNodeWithTag("report-row-${created.id}").performClick()
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasTestTag("edit-report-details"))
        composeRule.onNodeWithTag("edit-report-details").performClick()
        composeRule.onNodeWithTag("report-edit-title").performTextReplacement("Alpha Edited Draft")
        composeRule.waitUntil(10_000L) {
            runCatching { composeRule.onNodeWithTag("report-details-save").assertIsEnabled() }.isSuccess
        }
        val details = mapOf(
            "ac-keluhan" to "Pendingin kurang dingin",
            "ac-tindakan" to "Bersihkan filter",
            "ac-hasil" to "Suhu kembali normal",
        )
        details.forEach { (field, value) ->
            composeRule.onNodeWithTag("report-field-$field").performScrollTo().performTextReplacement(value)
        }
        composeRule.onNodeWithTag("report-details-save").performClick()
        composeRule.waitUntil(10_000) { storedReport(created.id)?.title == "Alpha Edited Draft" }
        val fieldsDb = ReportDatabase.open(context, databaseName)
        try {
            val saved = runBlocking { fieldsDb.reportDao().fieldValues(created.id) }.associateBy { it.fieldId }
            details.forEach { (field, value) -> assertTrue(saved.getValue(field).valueJson.contains(value)) }
            assertTrue(runBlocking { fieldsDb.reportDao().fieldValues(betaReport.id) }.isEmpty())
        } finally { fieldsDb.close() }
        assertEquals(alphaId, storedReport(created.id)?.projectId)
        assertEquals(betaId, storedReport(betaReport.id)?.projectId)
        assertEquals("Beta Report 1", storedReport(betaReport.id)?.title)
        assertEquals(
            alphaReports.associate { it.id to it.templateDefinitionSha256 },
            storedReports().filter { it.projectId == alphaId && it.id != created.id }
                .associate { it.id to it.templateDefinitionSha256 },
        )
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodes(hasTestTag("report-edit-title")).fetchSemanticsNodes().isEmpty()
        }
        home.performScrollToNode(hasTestTag("report-save-notice"))
        composeRule.onNodeWithTag("report-save-notice").assertTextEquals("Detail laporan tersimpan.")
        saveScreenshot("two-projects-ten-reports-after-draft-edit.png")
        home.performScrollToNode(hasTestTag("open-camera"))
        composeRule.onNodeWithTag("open-camera").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodes(hasTestTag("camera-report-title")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("camera-report-title").assertTextEquals("Alpha Edited Draft")
        composeRule.onNodeWithTag("report-save-notice").assertDoesNotExist()
    }

    @Test fun cameraLayoutBoundsDoNotOverlapAt100PercentFontScale() {
        verifyCameraLayoutAtFontScale(1.0f, "camera-layout-100-percent.png")
    }

    @Test fun cameraLayoutBoundsDoNotOverlapAt200PercentFontScale() {
        verifyCameraLayoutAtFontScale(2.0f, "camera-layout-200-percent.png")
    }

    @Test fun watermarkStylePersistsWhenSettingsAreReopened() {
        val activeStore = PreferenceActiveReportStore(context, activeKey)
        val database = ReportDatabase.open(context, databaseName)
        try {
            runBlocking {
                val repository = ReportRepository(database.reportDao(), activeStore)
                val project = repository.createProject("Demo proyek")
                val report = repository.createDraft(
                    project.id, BuiltInTemplates.all.first(), "Demo watermark", "2026-11-18", "Rina", null,
                )
                activeStore.set(report.id)
                PreferenceLastProjectStore(context, lastProjectKey).set(project.id)
            }
        } finally {
            database.close()
        }
        composeRule.activityRule.scenario.recreate()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(hasTestTag("active-project")).fetchSemanticsNodes().isNotEmpty()
        }
        fun openSettings() {
            composeRule.onNodeWithTag("bottom-nav-settings").performClick()
            composeRule.onNodeWithTag("settings-active-report-watermark").performScrollTo().performClick()
        }
        openSettings()
        composeRule.onNodeWithText("Posisi: Kiri bawah").performScrollTo().performClick()
        composeRule.onNodeWithText("Kanan atas").performClick()
        composeRule.onNodeWithContentDescription("Opasitas teks watermark").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(35f)) }
        composeRule.onNodeWithText("Simpan pengaturan watermark").performScrollTo().performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(hasTestTag("bottom-nav-settings")).fetchSemanticsNodes().isNotEmpty()
        }
        openSettings()
        composeRule.onNodeWithText("Posisi: Kanan atas").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Opasitas teks · 35%").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Pratinjau watermark").performScrollTo()
        saveCameraLayoutScreenshot("watermark-transparent-settings.png")
    }

    @Test fun portraitAndLandscapeCameraCapturesKeepExifAndActiveReportAssociation() {
        val database = ReportDatabase.open(context, databaseName)
        val activeStore = PreferenceActiveReportStore(context, activeKey)
        val reportId = try {
            runBlocking {
                val repository = ReportRepository(database.reportDao(), activeStore)
                val project = repository.createProject("Orientation Fixture")
                val report = repository.createDraft(
                    project.id,
                    BuiltInTemplates.all.first(),
                    "Orientation Report",
                    "2026-10-28",
                    "QA",
                    null,
                )
                activeStore.set(report.id)
                PreferenceLastProjectStore(context, lastProjectKey).set(project.id)
                report.id
            }
        } finally {
            database.close()
        }

        val photosDatabase = ReportDatabase.open(context, databaseName)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val automation = instrumentation.uiAutomation
        if (context.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            automation.grantRuntimePermission(context.packageName, Manifest.permission.CAMERA)
        }
        composeRule.activityRule.scenario.recreate()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(hasText("Proyek aktif: Orientation Fixture"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("dashboard-capture"))
        composeRule.onNodeWithTag("dashboard-capture").performClick()
        composeRule.waitUntil(20_000) {
            composeRule.onAllNodes(hasTestTag("camera-preview-streaming")).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(reportId, runBlocking { activeStore.get() })

        fun captureAndWait(expectedCount: Int) {
            composeRule.onNodeWithTag("camera-capture").performScrollTo().performClick()
            composeRule.waitUntil(30_000) {
                runCatching {
                    composeRule.onNodeWithTag("camera-photo-count").assertTextEquals("Foto: $expectedCount")
                }.isSuccess
            }
        }
        fun assertPhotoOrientation(photo: PhotoEntity, expectLandscape: Boolean) {
            assertEquals(reportId, photo.reportId)
            val source = File(context.filesDir, photo.sourceRelativePath)
            assertTrue(source.isFile)
            assertEquals(photo.byteSize, source.length())
            val sourceSha256 = java.security.MessageDigest.getInstance("SHA-256")
                .digest(source.readBytes())
                .joinToString("") { "%02x".format(it.toInt() and 0xff) }
            assertEquals(photo.sourceSha256, sourceSha256)
            val rotation = ExifInterface(source.absolutePath).rotationDegrees
            assertEquals(rotation, photo.orientationDegrees)
            val orientedWidth = if (rotation == 90 || rotation == 270) photo.pixelHeight else photo.pixelWidth
            val orientedHeight = if (rotation == 90 || rotation == 270) photo.pixelWidth else photo.pixelHeight
            assertTrue(
                "Expected ${if (expectLandscape) "landscape" else "portrait"} after EXIF: " +
                    "${orientedWidth}x$orientedHeight rotation=$rotation",
                if (expectLandscape) orientedWidth > orientedHeight else orientedHeight > orientedWidth,
            )
        }

        var cancelledCaptureName: String? = null
        try {
            composeRule.waitUntil(20_000) {
                composeRule.onAllNodes(hasTestTag("camera-preview-streaming")).fetchSemanticsNodes().isNotEmpty()
            }
            captureAndWait(1)
            saveCameraLayoutScreenshot("camera-capture-portrait-api36.png")
            val portrait = runBlocking { photosDatabase.photoDao().photosForReport(reportId).single() }
            assertPhotoOrientation(portrait, expectLandscape = false)

            automation.setRotation(UiAutomation.ROTATION_FREEZE_90)
            composeRule.waitUntil(20_000) {
                composeRule.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE &&
                    composeRule.onAllNodes(hasTestTag("camera-preview-streaming")).fetchSemanticsNodes().isNotEmpty()
            }
            captureAndWait(2)
            saveCameraLayoutScreenshot("camera-capture-landscape-api36.png")
            val photos = runBlocking { photosDatabase.photoDao().photosForReport(reportId).sortedBy { it.sortOrder } }
            assertEquals(2, photos.size)
            assertPhotoOrientation(photos[0], expectLandscape = false)
            assertPhotoOrientation(photos[1], expectLandscape = true)
            composeRule.onNodeWithTag("camera-back").performClick()
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodes(hasTestTag("camera-capture")).fetchSemanticsNodes().isEmpty()
            }
            assertEquals(2, runBlocking { photosDatabase.photoDao().countForReport(reportId) })
            assertEquals(reportId, runBlocking { activeStore.get() })
        } finally {
            val fixturePhotos = runBlocking { photosDatabase.photoDao().photosForReport(reportId) }
            fixturePhotos.forEach { photo ->
                File(context.filesDir, photo.sourceRelativePath).delete()
                photo.derivativeRelativePath?.let { File(context.filesDir, it).delete() }
            }
            automation.setRotation(UiAutomation.ROTATION_UNFREEZE)
            photosDatabase.close()
        }
    }


    private fun verifyCameraLayoutAtFontScale(expectedFontScale: Float, screenshotName: String) {
        val database = ReportDatabase.open(context, databaseName)
        val activeStore = PreferenceActiveReportStore(context, activeKey)
        val reportId = try {
            runBlocking {
                val repository = ReportRepository(database.reportDao(), activeStore)
                val project = repository.createProject("Camera Layout Fixture")
                val report = repository.createDraft(
                    project.id,
                    BuiltInTemplates.all.first(),
                    "Camera Layout Report",
                    "2026-10-28",
                    "Fixture QA",
                    null,
                )
                activeStore.set(report.id)
                PreferenceLastProjectStore(context, lastProjectKey).set(project.id)
                report.id
            }
        } finally {
            database.close()
        }

        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        if (context.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            automation.grantRuntimePermission(context.packageName, Manifest.permission.CAMERA)
        }
        composeRule.activityRule.scenario.recreate()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(hasTestTag("active-project")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasTestTag("dashboard-capture"))
        composeRule.onNodeWithTag("dashboard-capture").performClick()
        composeRule.waitUntil(20_000) {
            composeRule.onAllNodes(hasTestTag("camera-preview-streaming")).fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(reportId, runBlocking { activeStore.get() })
        composeRule.onNodeWithTag("camera-project-title").assertTextEquals("Camera Layout Fixture")

        val root = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
        val preview = composeRule.onNodeWithTag("camera-preview").assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        val overlay = composeRule.onNodeWithTag("camera-watermark-overlay").assertIsDisplayed()
        val overlayBounds = overlay.fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Timestamp watermark should overlay the live camera viewfinder: preview=$preview overlay=$overlayBounds",
            overlayBounds.top >= preview.top && overlayBounds.bottom <= preview.bottom &&
                overlayBounds.left >= preview.left && overlayBounds.right <= preview.right,
        )
        assertTrue("Camera viewfinder should fill the available portrait/landscape viewport: $preview root=$root",
            preview.width >= root.width * 0.9f && preview.height >= root.height * 0.75f)
        composeRule.onNodeWithTag("camera-report-title").assertTextEquals("Camera Layout Report")
        composeRule.onNodeWithTag("camera-preview-streaming").assertIsDisplayed()
        val visibleTime = composeRule.onNodeWithTag("camera-watermark-line-1")
            .fetchSemanticsNode().config[SemanticsProperties.Text].joinToString("") { it.text }
        assertTrue("New built-in report camera overlay should show a live HH:mm timestamp: $visibleTime",
            Regex("\\d{2}:\\d{2}").matches(visibleTime))
        composeRule.onNodeWithTag("camera-watermark-line-1").assertIsDisplayed()
        saveCameraLayoutScreenshot(screenshotName)
        val capture = composeRule.onNodeWithTag("camera-capture").assertIsDisplayed()
        val captureBounds = capture.fetchSemanticsNode().boundsInRoot
        assertTrue("Shutter target is smaller than 64dp: $captureBounds",
            captureBounds.height >= 64f * composeRule.activity.resources.displayMetrics.density)
        val controls = composeRule.onNodeWithTag("camera-control-bar").assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        assertTrue("Camera controls should occupy the bottom strip: controls=$controls root=$root",
            controls.bottom <= root.bottom && controls.top > root.top)
        composeRule.onNodeWithTag("camera-photo-count").assertIsDisplayed()
        composeRule.onNodeWithTag("camera-review-photos").assertIsDisplayed()
        composeRule.onNodeWithTag("camera-back").assertIsDisplayed()
        assertTrue("Camera back affordance should remain reachable at the tested font scale",
            composeRule.onNodeWithTag("camera-back").fetchSemanticsNode().boundsInRoot.right <= root.right)
        assertTrue("Camera project title should remain within the viewport",
            composeRule.onNodeWithTag("camera-project-title").fetchSemanticsNode().boundsInRoot.right <= root.right)
        assertTrue("Camera report title should remain within the viewport",
            composeRule.onNodeWithTag("camera-report-title").fetchSemanticsNode().boundsInRoot.right <= root.right)
        assertTrue("Camera gallery review target should remain within the viewport",
            composeRule.onNodeWithTag("camera-review-photos").fetchSemanticsNode().boundsInRoot.right <= root.right)
        assertEquals(reportId, runBlocking { activeStore.get() })
        composeRule.onNodeWithTag("camera-back").performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(hasTestTag("camera-capture")).fetchSemanticsNodes().isEmpty()
        }
        assertEquals(reportId, runBlocking { activeStore.get() })
    }

    private fun saveCameraLayoutScreenshot(name: String) {
        val screenshot = composeRule.onRoot().captureToImage().asAndroidBitmap()
        try {
            File(requireNotNull(context.getExternalFilesDir(null)), name).outputStream().use {
                check(screenshot.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally {
            screenshot.recycle()
        }
        val safeName = name.filter { it.isLetterOrDigit() || it == '.' || it == '_' || it == '-' }
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        automation.executeShellCommand("mkdir -p /sdcard/Download/FotoLaporCameraEvidence").close()
        automation.executeShellCommand(
            "screencap -p /sdcard/Download/FotoLaporCameraEvidence/$safeName",
        ).close()
    }
    private fun contextExternalFiles(): File = requireNotNull(context.getExternalFilesDir(null))

    @Test fun reportPhotoStripOpensFullPreview() {
        val database = ReportDatabase.open(context, databaseName)
        val store = PreferenceActiveReportStore(context, activeKey)
        val repository = ReportRepository(database.reportDao(), store)
        val fixture = try {
            runBlocking {
                val project = repository.createProject("Foto Fixture")
                val report = repository.createDraft(
                    project.id, BuiltInTemplates.all.first(), "Laporan Foto", "2026-10-25", "QA", null,
                )
                repeat(2) { index ->
                    val relativePath = "fixture/strip-${report.id}-$index.jpg"
                    val photoFile = File(context.filesDir, relativePath)
                    photoFile.parentFile?.mkdirs()
                    val canvasBitmap = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888)
                    android.graphics.Canvas(canvasBitmap).apply {
                        drawColor(if (index == 0) 0xFF2F80ED.toInt() else 0xFF0F7B5A.toInt())
                        drawRect(24f, 24f, 296f, 216f, android.graphics.Paint().apply {
                            color = 0xFFFFFFFF.toInt()
                            style = android.graphics.Paint.Style.STROKE
                            strokeWidth = 8f
                        })
                    }
                    photoFile.outputStream().use {
                        canvasBitmap.compress(Bitmap.CompressFormat.JPEG, 92, it)
                    }
                    canvasBitmap.recycle()
                    val digest = java.security.MessageDigest.getInstance("SHA-256")
                        .digest(photoFile.readBytes())
                        .joinToString("") { byte -> "%02x".format(byte) }
                    database.photoDao().insert(
                        PhotoEntity(
                            id = "strip-photo-${report.id}-$index",
                            reportId = report.id,
                            sourceRelativePath = relativePath,
                            sourceKind = "IMPORT",
                            sourceSha256 = digest,
                            mimeType = "image/jpeg",
                            byteSize = photoFile.length(),
                            pixelWidth = 320,
                            pixelHeight = 240,
                            captureTimeUtcEpochMs = 2_000L + index,
                            importedAtEpochMs = 2_000L + index,
                            orientationDegrees = 0,
                            sortOrder = index,
                            processingStatus = "SOURCE_SAVED",
                        ),
                    )
                }
                project.id to report.id
            }
        } finally { database.close() }
        composeRule.activityRule.scenario.recreate()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(hasTestTag("active-project")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("project-open-${fixture.first}"))
        composeRule.onNodeWithTag("project-open-${fixture.first}").performClick()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("report-row-${fixture.second}"))
        composeRule.onNodeWithTag("report-row-${fixture.second}").performClick()

        val stripTag = "photo-strip-strip-photo-${fixture.second}-0"
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasTestTag(stripTag))
        composeRule.onNodeWithTag(stripTag).assertIsDisplayed()
        composeRule.waitForIdle()
        val stripBitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        try {
            File(evidenceDir(), "report-photo-strip.png").outputStream().use {
                assertTrue(stripBitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally { stripBitmap.recycle() }

        composeRule.onNodeWithTag(stripTag).performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(hasTestTag("photo-viewer")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("photo-viewer-image").assertIsDisplayed()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodes(hasText("Preview foto tidak tersedia")).fetchSemanticsNodes().isEmpty()
        }
        composeRule.waitForIdle()
        val viewerBitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        try {
            File(evidenceDir(), "report-photo-viewer.png").outputStream().use {
                assertTrue(viewerBitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally { viewerBitmap.recycle() }
        // Edit metadata straight from the fullscreen viewer.
        val categoryVisible = runCatching {
            composeRule.onNodeWithTag("photo-viewer-category-before").assertExists()
        }.isSuccess
        if (categoryVisible) {
            composeRule.onNodeWithTag("photo-viewer-category-before").performClick()
            composeRule.waitUntil(10_000) {
                runBlocking {
                    val db = ReportDatabase.open(context, databaseName)
                    try {
                        db.photoDao().photoForReport(fixture.second, "strip-photo-${fixture.second}-0")
                            ?.categoryId == "BEFORE"
                    } finally { db.close() }
                }
            }
        }
        composeRule.onNodeWithTag("photo-viewer-caption").performTextReplacement("Catatan dari viewer")
        composeRule.onNodeWithTag("photo-viewer-caption-save").performClick()
        composeRule.waitUntil(10_000) {
            runBlocking {
                val db = ReportDatabase.open(context, databaseName)
                try {
                    db.photoDao().photoForReport(fixture.second, "strip-photo-${fixture.second}-0")
                        ?.caption == "Catatan dari viewer"
                } finally { db.close() }
            }
        }
        val editedBitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        try {
            File(evidenceDir(), "report-photo-viewer-edited.png").outputStream().use {
                assertTrue(editedBitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally { editedBitmap.recycle() }
        composeRule.onNodeWithTag("photo-viewer-close").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasTestTag("photo-viewer")).fetchSemanticsNodes().isEmpty()
        }

        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("open-report-preview"))
        composeRule.onNodeWithTag("open-report-preview").performClick()
        composeRule.waitUntil(30_000) {
            composeRule.onAllNodes(hasTestTag("preview-page")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitUntil(60_000) {
            runCatching {
                composeRule.onNodeWithTag("preview-page").assertIsDisplayed()
            }.isSuccess
        }
        composeRule.waitForIdle()
        val previewBitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        try {
            File(evidenceDir(), "report-preview-screen.png").outputStream().use {
                assertTrue(previewBitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally { previewBitmap.recycle() }
        composeRule.onNodeWithTag("preview-back").assertIsDisplayed().performClick()
    }

    private fun evidenceDir(): File =
        requireNotNull(context.getExternalFilesDir(null)).apply { mkdirs() }
}
