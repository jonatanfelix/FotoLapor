package com.fotolapor.poc.report
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.performSemanticsAction

import android.content.Context
import android.graphics.Bitmap
import android.view.KeyEvent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.printToLog
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.swipeDown
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.PhotoRepository
import com.fotolapor.poc.report.data.ReportRepository
import com.fotolapor.poc.report.data.ReportDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import java.io.File
import java.io.FileOutputStream
import java.io.FileInputStream
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ReportHomeFontScaleInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val testToken = UUID.randomUUID().toString().replace("-", "")
    private val databaseName = "reports_test_$testToken.db"
    private val activeKey = "active_report_test_$testToken"
    private val templateStoreDirectoryName = "templates_test_$testToken"
    private lateinit var database: ReportDatabase
    private var seededReportId: String? = null
    private var seededRowTag: String? = null
    private var seededCommittedPhotos: List<com.fotolapor.poc.report.data.PhotoEntity> = emptyList()
    private var seededOriginalPhotos: List<com.fotolapor.poc.report.data.PhotoEntity> = emptyList()

    private val composeRule = createAndroidComposeRule<ReportHomeTestActivity>()
    private val testSetupRule = TestRule { base, description ->
        object : Statement() {
            override fun evaluate() {
                ReportHomeTestActivity.testDatabaseName = databaseName
                ReportHomeTestActivity.testActiveKey = activeKey
                ReportHomeTestActivity.testTemplateStoreDirectoryName = templateStoreDirectoryName
                ReportHomeTestActivity.testFontScaleOverride =
                    if (description.methodName.contains("130Percent")) 1.3f else 2.0f
                if (description.methodName == "reportEditorControlsRemainAccessibleAt200PercentFontScale") {
                    seedEditorFixture()
                }
                try {
                    base.evaluate()
                } finally {
                    runBlocking { PreferenceActiveReportStore(context, activeKey).set(null) }
                    context.deleteDatabase(databaseName)
                    File(context.filesDir, templateStoreDirectoryName).deleteRecursively()
                    ReportHomeTestActivity.testDatabaseName = null
                    ReportHomeTestActivity.testActiveKey = null
                    ReportHomeTestActivity.testFontScaleOverride = null
                    ReportHomeTestActivity.testTemplateStoreDirectoryName = null
                }
            }
        }
    }
    @get:Rule val rule: TestRule = RuleChain.outerRule(testSetupRule).around(composeRule)

    @Before fun setUp() {
        database = ReportDatabase.open(context, databaseName)
    }

    @After fun tearDown() {
        database.close()
    }

    // Seeds the editor fixture before the activity launches so the UI loads it
    // on first composition. Avoids scenario.recreate(), which loses the
    // compose test owner on API 24 (semantics queries then throw IllegalState).
    private fun seedEditorFixture() {
        val seedDatabase = ReportDatabase.open(context, databaseName)
        try {
            val reportRepository = ReportRepository(
                seedDatabase.reportDao(),
                PreferenceActiveReportStore(context, activeKey),
            )
            val report = runBlocking {
                reportRepository.createDraft(
                    projectId = reportRepository.createProject("Fixture project").id,
                    template = BuiltInTemplates.all.single { it.id == "builtin.ac" },
                    title = "Editor aksesibel",
                    jobDate = "2026-10-25",
                    staffName = "Rina",
                    locationText = null,
                )
            }
            seededReportId = report.id
            seededRowTag = "report-row-${report.id}"
            val photoRepository = PhotoRepository(seedDatabase, context.filesDir)
            val committed = mutableListOf<com.fotolapor.poc.report.data.PhotoEntity>()
            repeat(2) { index ->
                val pending = photoRepository.createCaptureTempFile()
                val bitmap = Bitmap.createBitmap(
                    if (index == 0) 96 else 64,
                    if (index == 0) 64 else 96,
                    Bitmap.Config.ARGB_8888,
                )
                try {
                    bitmap.eraseColor(if (index == 0) 0xff336699.toInt() else 0xff936442.toInt())
                    FileOutputStream(pending).use { output ->
                        assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output))
                    }
                    committed += runBlocking {
                        photoRepository.commitCapturedFile(
                            reportId = report.id,
                            temporaryFile = pending,
                            captureTimeUtcEpochMs = 1_760_000_000_000L + index,
                        ).photo
                    }
                } finally {
                    bitmap.recycle()
                    photoRepository.deleteCaptureTempFile(pending)
                }
            }
            seededCommittedPhotos = committed
            seededOriginalPhotos = runBlocking { photoRepository.photosForReport(report.id) }
            assertEquals(2, seededOriginalPhotos.size)
        } finally {
            seedDatabase.close()
        }
    }

    @Test fun templateAndSaveActionsExpandAt130PercentFontScale() {
        verifyControlsExpandAtFontScale(1.3f, 56.5f, 52f, "product-font-scale-130.png")
    }

    @Test fun templateAndSaveActionsExpandAt200PercentFontScale() {
        verifyControlsExpandAtFontScale(2.0f, 70f, 53f, "product-font-scale-200.png")
    }
    @Test fun invalidDateErrorIsVisibleBesideSaveAndAnnouncedAt130PercentFontScale() {
        assertSaveValidationErrorIsAccessible("product-save-error-font-scale-130.png")
    }

    @Test fun invalidDateErrorIsVisibleBesideSaveAndAnnouncedAt200PercentFontScale() {
        assertSaveValidationErrorIsAccessible("product-save-error-font-scale-200.png")
    }
    @Test fun templateEditorSheetKeepsPreviewVisibleAt130PercentFontScale() {
        assertTemplateEditorSheetAtFontScale(1.3f, "template-editor-bounded-sheet-130.png")
    }

    @Test fun templateEditorSheetKeepsPreviewVisibleAt200PercentFontScale() {
        assertTemplateEditorSheetAtFontScale(2.0f, "template-editor-bounded-sheet-200.png")
    }

    @Test fun quickBuilderControlsRemainReachableAt130PercentFontScale() {
        assertQuickBuilderControlsAtFontScale(1.3f, "quick-builder-controls-font-scale-130.png")
    }

    @Test fun quickBuilderControlsRemainReachableAt200PercentFontScale() {
        assertQuickBuilderControlsAtFontScale(2f, "quick-builder-controls-font-scale-200.png")
    }
    private fun ensureProjectSelected() {
        // Create/select through the real UI. Avoids scenario.recreate(), which
        // loses the compose test owner on API 24 (semantics queries then throw).
        val reportRepository = ReportRepository(
            database.reportDao(),
            PreferenceActiveReportStore(context, activeKey),
        )
        composeRule.onNodeWithTag("bottom-nav-projects").performClick()
        if (runBlocking { reportRepository.allProjects() }.isEmpty()) {
            composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasTestTag("project-create"))
            composeRule.onNodeWithTag("project-create").performClick()
            composeRule.onNodeWithTag("project-name").performTextReplacement("Proyek uji")
            composeRule.onNodeWithTag("project-save").performClick()
            awaitVisible("Proyek aktif: Proyek uji")
        } else {
            val projectId = runBlocking { reportRepository.allProjects().first().id }
            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasTestTag("project-open-$projectId"))
            composeRule.onNodeWithTag("project-open-$projectId").performClick()
            composeRule.onNodeWithTag("project-detail-back").performClick()
        }
        composeRule.onNodeWithTag("bottom-nav-home").performClick()
        composeRule.waitForIdle()
    }


    @Test fun cameraControlsRemainAccessibleAt200PercentFontScale() {
        assertTrue(
            "Camera accessibility check must use 200% system font scale",
            composeRule.activity.resources.configuration.fontScale >= 1.99f,
        )
        awaitVisible("Buat laporan")
        ensureProjectSelected()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("dashboard-create-report"))
        composeRule.onNodeWithTag("dashboard-create-report").performScrollTo().performClick()
        composeRule.onNodeWithText("Kunjungan Sales").performScrollTo().performClick()
        composeRule.waitUntil(15_000L) {
            composeRule.onAllNodesWithTag("saved-template-preview-use").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("saved-template-preview-use").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitUntil(15_000L) {
            composeRule.onAllNodesWithTag("new-report-title").fetchSemanticsNodes().isNotEmpty()
        }
        val reportFormList = composeRule.onNodeWithTag("report-home-list")
        repeat(6) {
            val titleFieldAvailable = runCatching {
                composeRule.onNodeWithText("Judul").fetchSemanticsNode()
            }.isSuccess
            if (!titleFieldAvailable) reportFormList.performTouchInput { swipeUp() }
        }
        composeRule.waitUntil(5_000L) {
            runCatching { composeRule.onNodeWithText("Judul").fetchSemanticsNode() }.isSuccess
        }
        composeRule.onNodeWithText("Judul").performScrollTo().performTextReplacement("Kamera aksesibel")
        composeRule.onNodeWithText("Tanggal").performScrollTo().performTextReplacement("2026-10-25")
        composeRule.onNodeWithText("Nama petugas").performScrollTo().performTextReplacement("Rina")
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Simpan laporan").performScrollTo().performClick()
        awaitVisible("Kamera aksesibel")
        composeRule.onNodeWithText("Kamera aksesibel").performClick()
        val reportDetailList = composeRule.onNodeWithTag("report-home-list")
        reportDetailList.performScrollToNode(hasText("Detail laporan"))
        composeRule.onNodeWithText("Detail laporan").assertIsDisplayed()

        val reportList = composeRule.onNodeWithTag("report-home-list")
        val activeReportId = runBlocking { PreferenceActiveReportStore(context, activeKey).get() }
        if (activeReportId == null || activeReportId == PreferenceActiveReportStore.NO_ACTIVE_REPORT_ID) {
            reportList.performScrollToNode(hasText("Pilih sebagai laporan aktif"))
            composeRule.onNodeWithText("Pilih sebagai laporan aktif").performClick()
            awaitVisible("Laporan aktif")
        }
        grantCameraPermission()
        reportList.performScrollToNode(hasTestTag("open-camera"))
        composeRule.onNodeWithTag("open-camera").performClick()
        composeRule.waitUntil(20_000L) {
            runCatching { composeRule.onNodeWithTag("camera-preview-streaming").assertExists() }.isSuccess
        }
        composeRule.onNodeWithTag("camera-report-title").assertTextEquals("Kamera aksesibel")
        composeRule.onNodeWithTag("camera-preview").assertIsDisplayed()
        composeRule.onNodeWithTag("camera-project-title").assertIsDisplayed()
        val titleBounds = composeRule.onNodeWithTag("camera-report-title").fetchSemanticsNode().boundsInRoot
        val previewBounds = composeRule.onNodeWithTag("camera-preview").fetchSemanticsNode().boundsInRoot
        val projectTitleBounds = composeRule.onNodeWithTag("camera-project-title").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Camera title must be fully visible over the preview: title=$titleBounds preview=$previewBounds",
            titleBounds.top >= 0f &&
                titleBounds.bottom <= previewBounds.bottom &&
                titleBounds.left >= previewBounds.left &&
                titleBounds.right <= previewBounds.right,
        )
        assertTrue(
            "Project title must remain fully visible over the preview: preview=$previewBounds project=$projectTitleBounds",
            projectTitleBounds.top >= 0f &&
                projectTitleBounds.bottom <= previewBounds.bottom &&
                projectTitleBounds.left >= previewBounds.left &&
                projectTitleBounds.right <= previewBounds.right,
        )
        composeRule.onNodeWithTag("camera-photo-count").assertTextEquals("Foto: 0")
        val streaming = composeRule.onNodeWithTag("camera-preview-streaming").fetchSemanticsNode()
        assertEquals(LiveRegionMode.Polite, streaming.config[SemanticsProperties.LiveRegion])
        saveScreenshot("camera-live-preview-font-scale-200.png", "story-1-2")

        val captureAction = composeRule.onNodeWithTag("camera-capture").performScrollTo()
        captureAction.assertIsDisplayed()
        val captureNode = captureAction.fetchSemanticsNode()
        assertEquals(Role.Button, captureNode.config[SemanticsProperties.Role])
        assertTrue("Capture action must be exposed to TalkBack", captureNode.config.contains(SemanticsActions.OnClick))
        val captureHeightDp = captureNode.boundsInRoot.height /
            composeRule.activity.resources.displayMetrics.density
        assertTrue("Capture target must remain at least 56dp high: $captureHeightDp", captureHeightDp >= 56f)

        val backAction = composeRule.onNodeWithContentDescription("Kembali ke laporan")
        backAction.assertIsDisplayed()
        val backNode = backAction.fetchSemanticsNode()
        assertEquals(Role.Button, backNode.config[SemanticsProperties.Role])
        assertTrue("Back action must be exposed to TalkBack", backNode.config.contains(SemanticsActions.OnClick))
        val backHeightDp = backNode.boundsInRoot.height /
            composeRule.activity.resources.displayMetrics.density
        assertTrue("Back target must remain at least 48dp high: $backHeightDp", backHeightDp >= 48f)
        saveScreenshot("camera-controls-font-scale-200.png", "story-1-2")
    }

    @Test fun settingsControlsRemainAccessibleAt200PercentFontScale() {
        assertTrue(
            "Settings accessibility check must use 200% system font scale",
            composeRule.activity.resources.configuration.fontScale >= 1.99f,
        )
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("bottom-nav-settings")
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        // Both the settings headline and the bottom-nav label read "Pengaturan"
        // once settings open, so onNodeWithText("Pengaturan") matches two nodes;
        // wait on the unique settings screen tag instead, keeping the text check.
        composeRule.waitUntil(10_000L) {
            runCatching { composeRule.onNodeWithTag("app-settings-screen").assertIsDisplayed() }.isSuccess &&
                composeRule.onAllNodesWithText("Pengaturan").fetchSemanticsNodes().isNotEmpty()
        }
        val settings = composeRule.onNodeWithTag("app-settings-screen")
        saveScreenshot("settings-font-scale-200-top.png", "accessibility-settings")

        // Settings is a scrollable Column, not a lazy list: bring targets into
        // view with performScrollTo() instead of the lazy-only performScrollToNode.
        composeRule.onNodeWithTag("default-staff-name").performScrollTo()
        val staffField = composeRule.onNodeWithTag("default-staff-name")
        staffField.assertIsDisplayed()
        assertTrue(
            "Default staff field must expose editable text semantics",
            staffField.fetchSemanticsNode().config.contains(SemanticsProperties.EditableText),
        )
        composeRule.onNodeWithText("Nama petugas").assertIsDisplayed()

        fun assertActionableTarget(testTag: String, role: Role, minimumHeightDp: Float) {
            composeRule.onNodeWithTag(testTag).performScrollTo()
            val control = composeRule.onNodeWithTag(testTag)
            control.assertIsDisplayed()
            val node = control.fetchSemanticsNode()
            assertEquals("$testTag role", role, node.config[SemanticsProperties.Role])
            assertTrue("$testTag must expose a TalkBack click action", node.config.contains(SemanticsActions.OnClick))
            val heightDp = node.boundsInRoot.height / composeRule.activity.resources.displayMetrics.density
            assertTrue("$testTag target must be at least $minimumHeightDp dp high: $heightDp", heightDp >= minimumHeightDp)
        }

        assertActionableTarget("pdf-image-quality-standard", Role.RadioButton, 48f)
        assertActionableTarget("app-theme-system", Role.RadioButton, 48f)
        assertActionableTarget("watermark-default-apply", Role.Switch, 48f)

        composeRule.onNodeWithText("Bantuan penggunaan").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Tentang FotoLapor").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Kamera dokumentasi kerja dengan laporan yang disimpan secara lokal.").performScrollTo().assertIsDisplayed()
        saveScreenshot("settings-font-scale-200-about-bottom.png", "accessibility-settings")

        val back = composeRule.onNodeWithTag("settings-back").performScrollTo()
        val backNode = back.fetchSemanticsNode()
        assertEquals(Role.Button, backNode.config[SemanticsProperties.Role])
        assertTrue("Settings back action must remain available to TalkBack", backNode.config.contains(SemanticsActions.OnClick))
        val backHeightDp = backNode.boundsInRoot.height / composeRule.activity.resources.displayMetrics.density
        assertTrue("Settings back target must remain at least 48dp high: $backHeightDp", backHeightDp >= 48f)
        back.performClick()
        awaitVisible("Belum ada laporan")
    }
    @Test fun reportEditorControlsRemainAccessibleAt200PercentFontScale() {
        assertTrue(
            "Report editor accessibility check must use 200% system font scale",
            composeRule.activity.resources.configuration.fontScale >= 1.99f,
        )
        val reportId = requireNotNull(seededReportId)
        val reportRowTag = requireNotNull(seededRowTag)
        val photoRepository = PhotoRepository(database, context.filesDir)
        val committedPhotos = seededCommittedPhotos
        val originalPhotos = seededOriginalPhotos
        try {
            awaitVisible("Editor aksesibel")
            val reportList = composeRule.onNodeWithTag("report-home-list")
            reportList.performScrollToNode(hasTestTag(reportRowTag))
            composeRule.onNodeWithTag(reportRowTag).performClick()
            composeRule.waitUntil(30_000L) {
                composeRule.onAllNodesWithTag("edit-report-details").fetchSemanticsNodes().isNotEmpty()
            }

            fun assertActionableTarget(testTag: String) {
                runCatching {
                    composeRule.onNodeWithTag("report-detail-scroll")
                        .performScrollToNode(hasTestTag(testTag))
                }.onFailure {
                    runCatching { reportList.performScrollToNode(hasTestTag(testTag)) }
                }
                val control = composeRule.onNodeWithTag(testTag)
                runCatching { control.performScrollTo() }
                control.assertIsDisplayed()
                val node = control.fetchSemanticsNode()
                assertEquals("$testTag role", Role.Button, node.config[SemanticsProperties.Role])
                assertTrue(
                    "$testTag must expose a TalkBack click action",
                    node.config.contains(SemanticsActions.OnClick),
                )
                val heightDp = node.boundsInRoot.height /
                    composeRule.activity.resources.displayMetrics.density
                assertTrue("$testTag must be at least 48dp high: $heightDp", heightDp >= 48f)
            }

            fun assertEditableField(testTag: String) {
                runCatching {
                    composeRule.onNodeWithTag("report-detail-scroll")
                        .performScrollToNode(hasTestTag(testTag))
                }.onFailure {
                    runCatching { reportList.performScrollToNode(hasTestTag(testTag)) }
                }
                val field = composeRule.onNodeWithTag(testTag)
                runCatching { field.performScrollTo() }
                field.assertIsDisplayed()
                val node = field.fetchSemanticsNode()
                assertTrue(
                    "$testTag must expose editable text semantics",
                    node.config.contains(SemanticsProperties.EditableText),
                )
                val heightDp = node.boundsInRoot.height /
                    composeRule.activity.resources.displayMetrics.density
                assertTrue("$testTag must be at least 48dp high: $heightDp", heightDp >= 48f)
            }

            reportList.performScrollToNode(hasTestTag("edit-report-details"))
            assertActionableTarget("edit-report-details")
            composeRule.onNodeWithTag("edit-report-details").performClick()
            listOf(
                "report-edit-title",
                "report-edit-date",
                "report-edit-staff",
                "report-edit-location",
                "report-edit-notes",
            ).forEach(::assertEditableField)

            composeRule.onNodeWithTag("report-edit-title")
                .performScrollTo().performTextReplacement("Editor aksesibel diperbarui")
            composeRule.onNodeWithTag("report-edit-date")
                .performScrollTo().performTextReplacement("2026-11-09")
            composeRule.onNodeWithTag("report-edit-staff")
                .performScrollTo().performTextReplacement("Petugas Uji")
            composeRule.onNodeWithTag("report-edit-location")
                .performScrollTo().performTextReplacement("Lokasi Uji")
            composeRule.onNodeWithTag("report-edit-notes")
                .performScrollTo().performTextReplacement("Catatan editor uji font besar.")
            // Atomic save (P0-UI-06) validates required template fields too.
            listOf("ac-keluhan", "ac-tindakan", "ac-hasil").forEach { fieldId ->
                runCatching {
                    composeRule.onNodeWithTag("report-field-$fieldId")
                        .performScrollTo().performTextReplacement("Isi uji $fieldId")
                }
            }
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            composeRule.waitForIdle()
            // Unsaved changes: back must ask first (P0-UI-06). When the IME is
            // open the first back only dismisses it, so handle the dialog if shown.
            runCatching {
                composeRule.waitUntil(3_000L) {
                    composeRule.onAllNodesWithText("Buang perubahan?")
                        .fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
                }
                composeRule.onNodeWithText("Lanjutkan mengedit").performClick()
            }
            composeRule.waitForIdle()
            // Save lives in the pinned bar; no scrolling needed.
            assertActionableTarget("report-details-save")
            saveScreenshot("report-editor-font-scale-200-details.png", "accessibility-report-editor")
            composeRule.waitUntil(10_000L) {
                runCatching {
                    composeRule.onNodeWithTag("report-details-save").assertIsEnabled()
                }.isSuccess
            }
            composeRule.onNodeWithTag("report-details-save").performClick()
            composeRule.waitUntil(10_000L) {
                runBlocking {
                    database.reportDao().byId(reportId)?.let {
                        it.title == "Editor aksesibel diperbarui" &&
                            it.jobDate == "2026-11-09" &&
                            it.staffName == "Petugas Uji" &&
                            it.locationText == "Lokasi Uji" &&
                            it.notes == "Catatan editor uji font besar."
                    } == true
                }
            }


            val firstPhoto = originalPhotos.first()
            // Photo controls are contextual now: they live in the viewer, not inline.
            runCatching { composeRule.onNodeWithTag("report-detail-back").performClick() }
            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasTestTag("photo-strip-${firstPhoto.id}"))
            composeRule.onNodeWithTag("photo-strip-${firstPhoto.id}").performClick()
            composeRule.waitUntil(10_000L) {
                composeRule.onAllNodesWithTag("photo-viewer").fetchSemanticsNodes().isNotEmpty()
            }
            val categoryTag = "photo-viewer-category-before"
            assertActionableTarget(categoryTag)
            composeRule.onNodeWithTag(categoryTag).performClick()
            composeRule.waitUntil(10_000L) {
                runBlocking {
                    database.photoDao().photosForReport(reportId)
                        .firstOrNull { it.id == firstPhoto.id }?.categoryId == "BEFORE"
                }
            }
            val captionTag = "photo-viewer-caption"
            val captionField = composeRule.onNodeWithTag(captionTag)
            captionField.performScrollTo().assertIsDisplayed()
            val captionNode = captionField.fetchSemanticsNode()
            assertTrue(
                "Photo caption must expose editable text semantics",
                captionNode.config.contains(SemanticsProperties.EditableText),
            )
            val captionHeightDp = captionNode.boundsInRoot.height /
                composeRule.activity.resources.displayMetrics.density
            assertTrue("Photo caption must be at least 48dp high: $captionHeightDp", captionHeightDp >= 48f)
            captionField.performTextReplacement("Sebelum servis")
            val saveCaptionTag = "photo-viewer-caption-save"
            assertActionableTarget(saveCaptionTag)
            saveScreenshot("report-editor-font-scale-200-photo-fields.png", "accessibility-report-editor")
            composeRule.onNodeWithTag(saveCaptionTag).performClick()
            composeRule.waitUntil(10_000L) {
                runBlocking {
                    database.photoDao().photosForReport(reportId)
                        .firstOrNull { it.id == firstPhoto.id }?.caption == "Sebelum servis"
                }
            }
            // Keyboard covers the lower viewer controls at 200% font; dismiss it
            // (system BACK would instead trigger the activity back handler).
            (context.getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager)
                .hideSoftInputFromWindow(composeRule.activity.window.decorView.windowToken, 0)
            composeRule.waitForIdle()

            val moveDownTag = "photo-viewer-down"
            assertActionableTarget(moveDownTag)
            composeRule.onNodeWithTag(moveDownTag).performClick()
            composeRule.waitUntil(10_000L) {
                runBlocking { photoRepository.photosForReport(reportId).map { it.id } == originalPhotos.map { it.id }.reversed() }
            }
            val moveUpTag = "photo-viewer-up"
            assertActionableTarget(moveUpTag)
            saveScreenshot("report-editor-font-scale-200-reorder.png", "accessibility-report-editor")
            composeRule.onNodeWithTag(moveUpTag).performClick()
            composeRule.waitUntil(10_000L) {
                runBlocking { photoRepository.photosForReport(reportId).map { it.id } == originalPhotos.map { it.id } }
            }
        } finally {
            val reloadedPhotos = runCatching {
                runBlocking { photoRepository.photosForReport(reportId) }
            }.getOrDefault(emptyList())
            (committedPhotos + reloadedPhotos).distinctBy { it.id }.forEach { photo ->
                File(context.filesDir, photo.sourceRelativePath).delete()
                photo.derivativeRelativePath?.let { File(context.filesDir, it).delete() }
            }
        }
    }


    @Test fun customTemplateEditorControlsRemainAccessibleAt130PercentFontScale() {
        assertCustomTemplateEditorAccessible(1.3f, "story-2-1-editor-accessibility-font-scale-130.png")
    }

    @Test fun customTemplateEditorControlsRemainAccessibleAt200PercentFontScale() {
        assertCustomTemplateEditorAccessible(2.0f, "story-2-1-editor-accessibility-font-scale-200.png")
    }

    private fun assertCustomTemplateEditorAccessible(expectedFontScale: Float, screenshot: String) {
        assertTrue(
            "Custom-template editor must use the requested font-scale override",
            composeRule.activity.resources.configuration.fontScale >= expectedFontScale - 0.01f,
        )
        saveScreenshot("font-scale-custom-editor-initial.png", evidenceDirectory = "story-2-1")
        if (composeRule.onAllNodesWithTag("bottom-nav-home").fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithTag("bottom-nav-home").performClick()
        }
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("dashboard-create-report"))
        try {
            composeRule.waitUntil(10_000L) {
                composeRule.onAllNodesWithTag("dashboard-create-report")
                    .fetchSemanticsNodes().isNotEmpty()
            }
        } catch (failure: androidx.compose.ui.test.ComposeTimeoutException) {
            composeRule.onRoot(useUnmergedTree = true).printToLog("FONT_SCALE_ROOT")
            saveScreenshot("font-scale-custom-editor-timeout.png", evidenceDirectory = "story-2-1")
            throw failure
        }
        composeRule.onNodeWithTag("dashboard-create-report").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-category-mine").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("create-custom-template")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("create-custom-template").performClick()
        openStudioComparisonPreset()
        composeRule.waitForIdle()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("template-editor-open-controls")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("template-editor-name-action").assertIsDisplayed().performClick()

        val nameField = composeRule.onNodeWithTag("custom-template-name")
        saveScreenshot("font-scale-custom-editor-name-200-before-assert.png", evidenceDirectory = "story-2-1")
        nameField.assertIsDisplayed()
        saveScreenshot("font-scale-custom-editor-name-200.png", evidenceDirectory = "story-2-1")
        nameField.performClick()
        composeRule.waitForIdle()
        assertTrue(
            "The labeled template name field must receive accessibility focus",
            nameField.fetchSemanticsNode().config[SemanticsProperties.Focused],
        )
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("template-editor-open-controls").assertIsDisplayed().performClick()

        if (composeRule.onAllNodesWithTag("template-editor-show-order").fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithTag("template-editor-show-order").performClick()
            composeRule.waitForIdle()
        }
        // The block card with the Naik/Turun buttons only renders for the focused
        // block; the sheet opens in outline mode, so focus the comparison preset's
        // Header block through its outline chip before asserting on its move action.
        if (composeRule.onAllNodesWithTag("template-outline-studio-comparison-title")
                .fetchSemanticsNodes().isNotEmpty()
        ) {
            composeRule.onNodeWithTag("template-outline-studio-comparison-title")
                .performScrollTo().performClick()
            composeRule.waitForIdle()
        }
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithContentDescription("Pindahkan Header ke bawah")
                .fetchSemanticsNodes().isNotEmpty()
        }
        val moveHeaderDown = composeRule
            .onNodeWithContentDescription("Pindahkan Header ke bawah")
            .performScrollTo()
            .fetchSemanticsNode()
        assertEquals(Role.Button, moveHeaderDown.config[SemanticsProperties.Role])
        assertTrue(moveHeaderDown.config.contains(SemanticsActions.OnClick))
        val moveTargetHeightDp =
            moveHeaderDown.boundsInRoot.height / composeRule.activity.resources.displayMetrics.density
        assertTrue("Reorder control must remain at least 48dp high: $moveTargetHeightDp", moveTargetHeightDp >= 48f)
        // Clear the preset name so the review dialog surfaces the name-validation
        // error this test asserts below (a named preset would save cleanly).
        composeRule.onNodeWithTag("template-editor-close-controls").performScrollTo().performClick()
        nameField.assertIsDisplayed().performTextReplacement("")

        val saveAction = composeRule.onNodeWithTag("template-editor-review").assertIsDisplayed()
        val saveNode = saveAction.fetchSemanticsNode()
        assertEquals(Role.Button, saveNode.config[SemanticsProperties.Role])
        assertTrue(saveNode.config.contains(SemanticsActions.OnClick))
        val saveTargetHeightDp =
            saveNode.boundsInRoot.height / composeRule.activity.resources.displayMetrics.density
        assertTrue("Save control must remain at least 52dp high: $saveTargetHeightDp", saveTargetHeightDp >= 52f)
        val saveWidthDp = saveNode.boundsInRoot.width /
            composeRule.activity.resources.displayMetrics.density
        val screenWidthDp = composeRule.activity.resources.displayMetrics.widthPixels /
            composeRule.activity.resources.displayMetrics.density
        assertTrue(
            "Template save should be the prominent full-width action: $saveWidthDp dp of $screenWidthDp dp",
            saveWidthDp >= screenWidthDp * 0.8f,
        )

        saveAction.performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("template-editor-error")
                .fetchSemanticsNodes().isNotEmpty()
        }
        val errorNode = composeRule.onNodeWithTag("template-editor-error").performScrollTo()
        errorNode.assertIsDisplayed()
        val errorSemantics = errorNode.fetchSemanticsNode()
        val errorText = errorSemantics.config[SemanticsProperties.Text].joinToString(" ") { it.text }
        assertTrue("Validation must identify the template name field: $errorText", errorText.contains("nama template", true))
        assertEquals(LiveRegionMode.Polite, errorSemantics.config[SemanticsProperties.LiveRegion])
        saveScreenshot(screenshot, evidenceDirectory = "story-2-1")
    }


    @Test fun reportPreviewAndWarningsRemainAccessibleAt200PercentFontScale() {
        assertTrue(
            "The preview accessibility check must use 200% system font scale",
            composeRule.activity.resources.configuration.fontScale >= 1.99f,
        )
        awaitVisible("Belum ada laporan")
        ensureProjectSelected()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("dashboard-create-report"))
        composeRule.onNodeWithTag("dashboard-create-report").performScrollTo().performClick()
        composeRule.onNodeWithText("Kunjungan Sales").performScrollTo().performClick()
        composeRule.waitUntil(15_000L) {
            composeRule.onAllNodesWithTag("saved-template-preview-use").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("saved-template-preview-use").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitUntil(15_000L) {
            composeRule.onAllNodesWithTag("new-report-title").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Judul").performScrollTo().performTextReplacement("Preview aksesibel")
        composeRule.onNodeWithText("Tanggal").performScrollTo().performTextReplacement("2026-10-25")
        composeRule.onNodeWithText("Nama petugas").performScrollTo().performTextReplacement("Rina")
        composeRule.onNodeWithText("Lokasi (opsional)").performScrollTo().performTextReplacement("Bandung")
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Simpan laporan").performScrollTo().performClick()
        awaitVisible("Preview aksesibel")
        composeRule.onNodeWithText("Preview aksesibel").performClick()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasText("Detail laporan"))
        composeRule.onNodeWithText("Detail laporan").assertIsDisplayed()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("open-report-preview"))
        val previewButton = composeRule.onNodeWithTag("open-report-preview")
        previewButton.assertIsDisplayed()
        saveScreenshot("story17-preview-open-button-font-scale-200.png", "story-1-7")
        previewButton.performClick()
        composeRule.waitForIdle()
        saveScreenshot("story17-preview-after-open-font-scale-200.png", "story-1-7")
        try {
            composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("report-preview-screen").fetchSemanticsNodes().isNotEmpty()
        }
        } catch (failure: Throwable) {
            saveScreenshot("story17-preview-navigation-failure.png", "story-1-7")
            throw failure
        }

        // Warnings start collapsed (P1-UI-03): open the summary explicitly.
        composeRule.onNodeWithTag("preview-warning-toggle").assertIsDisplayed().performClick()
        val warningText = "Laporan belum memiliki foto. Tambahkan foto dari detail laporan atau terima peringatan ini."
        composeRule.onNodeWithText(warningText).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("preview-warning-accept-no-photos")
            .performScrollTo().assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("preview-warning-status-no-photos")
            .performScrollTo().assertIsDisplayed()
        composeRule.waitUntil(30_000L) {
            try {
                composeRule.onNodeWithTag("preview-page").assertExists()
                true
            } catch (_: AssertionError) {
                false
            }
        }

        val page = composeRule.onNodeWithTag("preview-page")
        val previewScreen = composeRule.onNodeWithTag("report-preview-screen")
        var pageVisible = false
        repeat(8) {
            if (!pageVisible) {
                pageVisible = try {
                    page.performScrollTo()
                    page.assertIsDisplayed()
                    true
                } catch (_: AssertionError) {
                    previewScreen.performTouchInput { swipeDown() }
                    false
                }
            }
        }
        if (!pageVisible) page.assertIsDisplayed()

        val pageNode = page.fetchSemanticsNode()
        assertEquals(Role.Image, pageNode.config[SemanticsProperties.Role])
        val pageDescription = pageNode.config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue(pageDescription.contains("Halaman 1 dari 1"))
        assertTrue(pageDescription.contains("Preview aksesibel"))
        assertTrue(pageDescription.contains("Generated with FotoLapor"))
        saveScreenshot("story17-preview-font-scale-200.png", "story-1-7")

        composeRule.onNodeWithTag("preview-page-indicator").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("preview-page-previous").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("preview-page-next").performScrollTo().assertIsDisplayed()
        // Top bar is fixed outside the scroll viewport (P0-UI-02): no scrolling needed.
        composeRule.onNodeWithTag("preview-more").assertIsDisplayed()
        composeRule.onNodeWithTag("preview-more").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithText("Muat ulang preview", useUnmergedTree = true)
                .fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        }
        composeRule.onNodeWithText("Muat ulang preview", useUnmergedTree = true).performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("preview-page").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("preview-back").assertIsDisplayed()
    }

    private fun saveScreenshot(name: String, evidenceDirectory: String = "story-1-1") {
        val collectedOutput = InstrumentationRegistry.getArguments().getString("additionalTestOutputDir")
        val root = collectedOutput?.let(::File) ?: requireNotNull(context.getExternalFilesDir(evidenceDirectory))
        val directory = File(root, "screenshots/$evidenceDirectory")
        assertTrue(directory.exists() || directory.mkdirs())
        val screenshot = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        FileOutputStream(File(directory, name)).use { stream ->
            assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, stream))
        }
        screenshot.recycle()
    }

    @Suppress("DEPRECATION")
    private fun grantCameraPermission() {
        val output = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(
            "pm grant ${context.packageName} android.permission.CAMERA",
        )
        FileInputStream(output.fileDescriptor).bufferedReader().use { it.readText() }
        assertEquals(
            android.content.pm.PackageManager.PERMISSION_GRANTED,
            context.checkSelfPermission(android.Manifest.permission.CAMERA),
        )
    }
    private fun assertQuickBuilderControlsAtFontScale(expectedScale: Float, screenshotName: String) {
        val actualScale = composeRule.activity.resources.configuration.fontScale
        assertTrue(
            "Quick Builder must be tested at $expectedScale font scale; actual=$actualScale",
            actualScale >= expectedScale - 0.01f && actualScale <= expectedScale + 0.01f,
        )

        composeRule.onNodeWithTag("bottom-nav-templates").assertIsDisplayed().performClick()
        awaitVisible("Gunakan template siap pakai untuk laporan lapangan")
        composeRule.onNodeWithTag("template-category-mine").performClick()
        composeRule.onNodeWithTag("create-custom-template").performClick()
        awaitVisible("Mulai dengan caramu.")
        composeRule.onNodeWithTag("start-template-quick").performScrollTo().performClick()
        awaitVisible("Langkah 1 dari 4")
        saveScreenshot(screenshotName.replace(".png", "-step-1.png"), "v3-font-scale")
        if (expectedScale >= 1.99f) {
            val headingBounds = composeRule.onNodeWithText("BUAT TEMPLATE · MUDAH")
                .fetchSemanticsNode().boundsInRoot
            val viewportWidth = composeRule.onRoot().fetchSemanticsNode().boundsInRoot.width
            assertTrue(
                "At 200% font scale, Quick Builder heading must have enough width to wrap as a phrase: " +
                    "heading=${headingBounds.width}, viewport=$viewportWidth",
                headingBounds.width >= viewportWidth * 0.65f,
            )
        }

        for (step in 1..3) {
            val next = composeRule.onNodeWithTag("quick-builder-next")
            next.assertIsDisplayed()
            val heightDp = next.fetchSemanticsNode().boundsInRoot.height /
                composeRule.activity.resources.displayMetrics.density
            assertTrue(
                "Quick Builder step $step next target must be at least 48dp at $expectedScale: $heightDp",
                heightDp >= 48f,
            )
            next.performClick()
            awaitVisible("Langkah ${step + 1} dari 4")
        }

        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("quick-builder-preview-page-0")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("quick-builder-preview-page-0").performScrollTo().assertIsDisplayed()
        val tryFill = composeRule.onNodeWithTag("quick-builder-try-fill")
        tryFill.assertIsDisplayed()
        val tryFillHeightDp = tryFill.fetchSemanticsNode().boundsInRoot.height /
            composeRule.activity.resources.displayMetrics.density
        assertTrue(
            "Coba Isi target must be at least 48dp at $expectedScale: $tryFillHeightDp",
            tryFillHeightDp >= 48f,
        )
        val save = composeRule.onNodeWithTag("quick-builder-save")
        save.assertIsDisplayed()
        val saveHeightDp = save.fetchSemanticsNode().boundsInRoot.height /
            composeRule.activity.resources.displayMetrics.density
        assertTrue(
            "Save target must be at least 48dp at $expectedScale: $saveHeightDp",
            saveHeightDp >= 48f,
        )
        saveScreenshot(screenshotName, "v3-font-scale")

        composeRule.onNodeWithTag("quick-builder-try-fill").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("template-sandbox-sample-label")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("template-sandbox-sample-label").assertIsDisplayed()
        composeRule.onNodeWithTag("template-sandbox-back").performClick()
        awaitVisible("Langkah 4 dari 4")
        composeRule.onNodeWithTag("quick-builder-save").assertIsDisplayed()
    }

    private fun assertTemplateEditorSheetAtFontScale(expectedScale: Float, screenshotName: String) {
        assertTrue(
            "Test activity must use font scale $expectedScale",
            composeRule.activity.resources.configuration.fontScale >= expectedScale - 0.01f,
        )
        composeRule.onNodeWithTag("project-create").performClick()
        composeRule.onNodeWithTag("project-name").performTextReplacement("Proyek UI font scale")
        composeRule.onNodeWithTag("project-save").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodes(hasText("Proyek aktif: Proyek UI font scale"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasTestTag("dashboard-create-report"))
        composeRule.onNodeWithTag("dashboard-create-report").performClick()
        awaitVisible("Gunakan template siap pakai untuk laporan lapangan")
        composeRule.onNodeWithTag("template-library-list")
            .performScrollToNode(hasTestTag("template-category-mine"))
        composeRule.onNodeWithTag("template-category-mine").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("create-custom-template")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("create-custom-template").performClick()
        openStudioComparisonPreset()
        awaitVisible("Buat Template")
        val previewTag = "custom-template-preview-page-0"
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag(previewTag).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag(previewTag).performScrollTo()
        composeRule.onNodeWithTag("template-editor-open-controls").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("template-editor-controls-sheet")
                .fetchSemanticsNodes().isNotEmpty()
        }
        val screenHeightPx = composeRule.activity.resources.displayMetrics.heightPixels.toFloat()
        val sheet = composeRule.onNodeWithTag("template-editor-controls-sheet")
            .fetchSemanticsNode().boundsInWindow
        assertTrue(
            "The template controls sheet must remain bounded at font scale $expectedScale: " +
                "sheet=$sheet screenHeight=$screenHeightPx",
            sheet.height <= screenHeightPx * 0.48f,
        )
        assertTrue(
            "The editor sheet should expose enough controls without scrolling immediately",
            sheet.height >= screenHeightPx * 0.38f,
        )
        val preview = composeRule.onNodeWithTag(previewTag).fetchSemanticsNode().boundsInWindow
        val screenWidthPx = composeRule.activity.resources.displayMetrics.widthPixels.toFloat()
        assertTrue(
            "The editor page should remain visually dominant at $expectedScale: " +
                "page=${preview.width}, screen=$screenWidthPx",
            preview.width >= screenWidthPx * 0.55f,
        )
        assertTrue(
            "The document preview must remain visible while editing at $expectedScale: " +
                "page=$preview sheet=$sheet",
            minOf(preview.bottom, sheet.top) - preview.top >= preview.height * 0.12f,
        )
        saveScreenshot(screenshotName, "ui-quality-pass-2")
    }

    private fun openStudioComparisonPreset() {
        awaitVisible("Mulai dengan caramu.")
        listOf(
            "start-template-ready", "studio-preset-comparison", "studio-preset-use", "studio-apply-preset",
        ).forEach { tag -> composeRule.onNodeWithTag(tag).performScrollTo().performClick() }
    }

    private fun assertSaveValidationErrorIsAccessible(screenshotName: String) {
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("dashboard-create-report").performScrollTo().performClick()
        composeRule.onNodeWithText("Kunjungan Sales").performScrollTo().performClick()
        composeRule.confirmTemplatePreviewIfOpen()
        composeRule.onNodeWithText("Judul").performScrollTo().performTextReplacement("Tanggal invalid")
        composeRule.onNodeWithText("Tanggal").performScrollTo().performTextReplacement("2026-02-30")
        composeRule.onNodeWithText("Nama petugas").performScrollTo().performTextReplacement("Rina")
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Simpan laporan").performScrollTo().performClick()

        val error = composeRule.onNodeWithTag("report-action-error")
        error.assertIsDisplayed()
        assertEquals(LiveRegionMode.Polite, error.fetchSemanticsNode().config[SemanticsProperties.LiveRegion])
        composeRule.onNodeWithText("Simpan laporan").assertIsDisplayed()
        saveScreenshot(screenshotName)
    }


    private fun verifyControlsExpandAtFontScale(
        expectedScale: Float,
        minimumTemplateHeightDp: Float,
        minimumSaveHeightDp: Float,
        screenshotName: String,
    ) {
        assertTrue(
            "Test activity must use font scale $expectedScale",
            composeRule.activity.resources.configuration.fontScale >= expectedScale - 0.01f,
        )
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasText("Belum ada laporan"))
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("dashboard-create-report").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-library-list")
            .performScrollToNode(hasTestTag("select-builtin-template-builtin.sales"))
        val templateOption = composeRule.onNodeWithText("Kunjungan Sales")
        templateOption.performScrollTo()
        val templateHeightDp = templateOption.fetchSemanticsNode().boundsInRoot.height /
            composeRule.activity.resources.displayMetrics.density
        templateOption.performClick()
        composeRule.waitUntil(20_000L) {
            composeRule.onAllNodesWithTag("saved-template-preview-use")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("saved-template-preview-use").performClick()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasText("Simpan laporan"))
        val saveAction = composeRule.onNodeWithText("Simpan laporan")
        saveAction.performScrollTo()
        val saveHeightDp = saveAction.fetchSemanticsNode().boundsInRoot.height /
            composeRule.activity.resources.displayMetrics.density
        saveScreenshot(screenshotName)

        assertTrue(
            "Large text must expand the template option and save action instead of clipping: " +
                "template=${templateHeightDp}dp, save=${saveHeightDp}dp at $expectedScale",
            templateHeightDp >= minimumTemplateHeightDp && saveHeightDp >= minimumSaveHeightDp,
        )
    }

    private fun awaitVisible(text: String, substring: Boolean = false) {
        try {
        composeRule.waitUntil(30_000L) {
            if (runCatching {
                    composeRule.onNodeWithText(text, substring = substring).assertIsDisplayed()
                }.isSuccess
            ) {
                true
            } else if (runCatching {
                    composeRule.onNodeWithText(text, substring = substring)
                        .performScrollTo().assertIsDisplayed()
                }.isSuccess
            ) {
                true
            } else if (runCatching {
                    // Forward-only scroll actions lose targets above the folded
                    // header; reset to the first item before searching downward.
                    composeRule.onNodeWithTag("report-home-list").performScrollToIndex(0)
                    composeRule.onNodeWithText(text, substring = substring).assertIsDisplayed()
                }.isSuccess
            ) {
                true
            } else if (runCatching {
                    composeRule.onNodeWithTag("report-home-list")
                        .performScrollToNode(hasText(text, substring = substring))
                    composeRule.onNodeWithText(text, substring = substring).assertIsDisplayed()
                }.isSuccess
            ) {
                true
            } else {
                // LazyColumn only composes visible items; swipe the dashboard
                // list so below-fold content enters composition, then re-check.
                runCatching {
                    composeRule.onNodeWithTag("report-home-list").performTouchInput {
                        swipe(
                            start = center,
                            end = center + androidx.compose.ui.geometry.Offset(0f, -320f),
                            durationMillis = 300,
                        )
                    }
                }
                runCatching {
                    composeRule.onNodeWithText(text, substring = substring).assertIsDisplayed()
                }.isSuccess
            }
        }
        } catch (failure: Throwable) {
            saveScreenshot("fontscale-timeout.png")
            runCatching {
                val probe = runCatching {
                    composeRule.onAllNodesWithText(text, substring = substring, useUnmergedTree = true)
                        .fetchSemanticsNodes(atLeastOneRootRequired = false).size
                }.exceptionOrNull()
                android.util.Log.i(
                    "FONTSCALE_DUMP",
                    "probe=" + (probe?.let { it.javaClass.name + ": " + it.message } ?: "OK"),
                )
                val listNode = runCatching {
                    composeRule.onNodeWithTag("report-home-list", useUnmergedTree = true).fetchSemanticsNode()
                }
                android.util.Log.i(
                    "FONTSCALE_DUMP",
                    "listNode=" + (listNode.exceptionOrNull()?.let { it.javaClass.name + ": " + it.message } ?: "OK"),
                )
            }
            throw failure
        }
    }
}
