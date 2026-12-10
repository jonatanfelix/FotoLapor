package com.fotolapor.poc.report

import android.Manifest
import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.report.data.PhotoRepository
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportDraft
import com.fotolapor.poc.report.data.ReportRepository
import com.fotolapor.poc.watermark.PhotoWatermarkCorner
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/**
 * OpenSpec C02 camera verification driven directly against CameraCaptureScreen
 * with a seeded repository report (dashboard navigation is covered by the
 * report-home suites; this harness isolates the camera behaviors R05-R10).
 */
@RunWith(AndroidJUnit4::class)
class CameraC02InstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val token = UUID.randomUUID().toString().replace("-", "")
    private val databaseName = "reports_c02_$token.db"
    private val activeKey = "active_c02_$token"

    @get:Rule val composeRule = createComposeRule()
    private var databaseOrNull: ReportDatabase? = null

    private lateinit var database: ReportDatabase
    private lateinit var repository: ReportRepository
    private lateinit var photoRepository: PhotoRepository

    @Before fun setUp() {
        // UiAutomation.grantRuntimePermission is API 30+; on older images the host
        // grants CAMERA via `pm grant` before instrumentation instead.
        runCatching {
            InstrumentationRegistry.getInstrumentation().uiAutomation
                .grantRuntimePermission(context.packageName, Manifest.permission.CAMERA)
        }
        database = ReportDatabase.open(context, databaseName)
        databaseOrNull = database
        repository = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, activeKey))
        photoRepository = PhotoRepository(database, context.filesDir)
    }

    @After fun tearDown() {
        databaseOrNull?.close()
        context.deleteDatabase(databaseName)
    }

    private fun seededReport(templateId: String, title: String): ReportDraft {
        val template = BuiltInTemplates.all.single { it.id == templateId }
        val projectId = runBlocking { repository.createProject("C02 project").id }
        return runBlocking { repository.createDraft(projectId, template, title, "2026-10-25", "QA", null) }
    }

    private fun showCamera(report: ReportDraft, onOpenPhoto: (String) -> Unit = {}) {
        composeRule.setContent {
            MaterialTheme {
                CameraCaptureScreen(
                    report = report,
                    projectName = null,
                    photoRepository = photoRepository,
                    lifecycleOwner = LocalLifecycleOwner.current,
                    onBack = {},
                    onOpenPhoto = onOpenPhoto,
                )
            }
        }
        composeRule.waitUntil(30_000L) {
            runCatching {
                composeRule.onNodeWithTag("camera-preview-streaming").assertExists()
            }.isSuccess
        }
    }

    @Test fun categorySelectionAppliesAtCaptureAndPersistsWithoutReasking() {
        val report = seededReport("builtin.ac", "Kategori kamera")
        showCamera(report)

        composeRule.onNodeWithTag("camera-category-before").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("camera-capture").performClick()
        composeRule.waitUntil(60_000L) {
            runCatching { composeRule.onNodeWithTag("camera-photo-count").assertTextEquals("Foto: 1") }.isSuccess
        }
        // Second capture reuses the active category without asking again.
        composeRule.onNodeWithTag("camera-capture").performClick()
        composeRule.waitUntil(60_000L) {
            runCatching { composeRule.onNodeWithTag("camera-photo-count").assertTextEquals("Foto: 2") }.isSuccess
        }

        val captured = runBlocking { photoRepository.photosForReport(report.id) }
        assertEquals(2, captured.size)
        assertTrue(captured.all { it.categoryId == "BEFORE" })
    }

    @Test fun generalTemplateNeedsNoCategorySelection() {
        val report = seededReport("builtin.sales", "Umum kamera")
        showCamera(report)

        composeRule.onAllNodesWithTag("camera-category-row").fetchSemanticsNodes().also {
            assertTrue(it.isEmpty())
        }
        composeRule.onNodeWithTag("camera-capture").performClick()
        composeRule.waitUntil(60_000L) {
            runCatching { composeRule.onNodeWithTag("camera-photo-count").assertTextEquals("Foto: 1") }.isSuccess
        }
        val captured = runBlocking { photoRepository.photosForReport(report.id) }
        assertEquals(1, captured.size)
        assertEquals(null, captured.single().categoryId)
    }

    @Test fun watermarkSheetUpdatesLiveSampleAndPersistsForNextCapture() {
        val report = seededReport("builtin.sales", "Watermark kamera")
        showCamera(report)

        composeRule.onNodeWithTag("camera-watermark-open").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("camera-watermark-sample").assertIsDisplayed()
        composeRule.onNodeWithTag("camera-watermark-corner-top_right").performClick()
        composeRule.onNodeWithTag("camera-watermark-save").performScrollTo().performClick()
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("camera-watermark-save").fetchSemanticsNodes().isEmpty()
        }

        val settings = runBlocking { photoRepository.loadPhotoWatermarkSettings(report.id) }
        assertEquals(PhotoWatermarkCorner.TOP_RIGHT, settings.config.style.corner)
    }

    @Test fun lastPhotoThumbOpensViewerCallbackAfterCapture() {
        val report = seededReport("builtin.sales", "Review kamera")
        var openedPhotoId: String? = null
        showCamera(report) { openedPhotoId = it }

        composeRule.onNodeWithText("Kembali").assertIsDisplayed()
        composeRule.onNodeWithTag("camera-capture").performClick()
        composeRule.waitUntil(60_000L) {
            runCatching { composeRule.onNodeWithTag("camera-photo-count").assertTextEquals("Foto: 1") }.isSuccess
        }
        composeRule.waitUntil(30_000L) {
            runCatching { composeRule.onNodeWithText("Lihat foto").assertIsDisplayed() }.isSuccess
        }
        composeRule.onNodeWithTag("camera-review-photos").performClick()

        val captured = runBlocking { photoRepository.photosForReport(report.id) }.single()
        assertEquals(captured.id, openedPhotoId)
    }
}
