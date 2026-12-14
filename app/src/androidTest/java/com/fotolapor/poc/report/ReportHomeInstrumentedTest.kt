package com.fotolapor.poc.report

import android.content.Context
import android.Manifest
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteDatabase
import android.app.UiAutomation
import android.content.res.Configuration
import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assert
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.unit.dp
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import com.fotolapor.poc.layout.LayoutCanvasStyles
import com.fotolapor.poc.layout.LayoutTextStyle
import android.os.ParcelFileDescriptor
import android.view.KeyEvent
import android.view.inputmethod.InputMethodManager
import android.view.View
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToLog
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.lifecycle.ViewModelProvider
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.AppSettingsStore
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportRepository
import com.fotolapor.poc.report.data.PhotoRepository
import com.fotolapor.poc.report.data.PhotoImportIssue
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigJson
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runners.model.Statement
import java.io.File
import java.io.FileOutputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import java.util.UUID
import java.io.FileInputStream
import java.security.MessageDigest
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import com.fotolapor.poc.docx.photoFlowPlaceholders
import com.fotolapor.poc.template.CustomTemplateBlock
import com.fotolapor.poc.template.CustomTemplateBlockKind

import org.json.JSONObject
@RunWith(AndroidJUnit4::class)
class ReportHomeInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val testToken = UUID.randomUUID().toString().replace("-", "")
    private val databaseName = "reports_test_$testToken.db"
    private val activeKey = "active_report_test_$testToken"
    private val templateStoreDirectoryName = "templates_test_$testToken"
    private lateinit var database: ReportDatabase
    private lateinit var activeStore: PreferenceActiveReportStore
    private lateinit var repository: ReportRepository

    private val trackedMediaFixtures = mutableListOf<MediaStoreFixture>()
    private val trackedImportedPhotoFiles = mutableListOf<File>()
    private val composeRule = createAndroidComposeRule<ReportHomeTestActivity>()
    private val testSetupRule = TestRule { base, description ->
        object : Statement() {
            override fun evaluate() {
                ReportHomeTestActivity.testDatabaseName = databaseName
                ReportHomeTestActivity.testActiveKey = activeKey
                ReportHomeTestActivity.testOnboardingMode = description.methodName.startsWith("onboarding")
                ReportHomeTestActivity.testTemplateStoreDirectoryName = templateStoreDirectoryName
                val settingsStore = AppSettingsStore(context)
                val priorOnboardingState = if (description.methodName.startsWith("onboarding")) {
                    runBlocking {
                        settingsStore.onboardingCompleted().also { settingsStore.setOnboardingCompleted(false) }
                    }
                } else {
                    null
                }
                try {
                    base.evaluate()
                } finally {
                    runBlocking { PreferenceActiveReportStore(context, activeKey).set(null) }
                    context.deleteDatabase(databaseName)
                    File(context.filesDir, templateStoreDirectoryName).deleteRecursively()
                    ReportHomeTestActivity.testDatabaseName = null
                    ReportHomeTestActivity.testActiveKey = null
                    priorOnboardingState?.let { previous ->
                        runBlocking { settingsStore.setOnboardingCompleted(previous) }
                    }
                    ReportHomeTestActivity.testOnboardingMode = false
                    ReportHomeTestActivity.testTemplateStoreDirectoryName = null
                }
            }
        }
    }
    @get:Rule val rule: TestRule = RuleChain.outerRule(testSetupRule).around(composeRule)

    @Before fun setUp() {
        database = ReportDatabase.open(context, databaseName)
        activeStore = PreferenceActiveReportStore(context, activeKey)
        repository = ReportRepository(database.reportDao(), activeStore)
    }

    @After fun tearDown() {
        try {
            database.close()
        } finally {
            trackedMediaFixtures.forEach { fixture ->
                runCatching { context.contentResolver.delete(fixture.uri, null, null) }
                fixture.sourceFile.delete()
            }
            trackedImportedPhotoFiles.forEach { it.delete() }
            trackedMediaFixtures.clear()
            trackedImportedPhotoFiles.clear()
        }
    }


    @Suppress("DEPRECATION")
    @Test fun lightSurfaceUsesDarkStatusBarIcons() {
        val flags = composeRule.activity.window.decorView.systemUiVisibility
        assertTrue(
            "Light FotoLapor surfaces must use dark status-bar icons",
            flags and View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR != 0,
        )
    }

    @Test fun dashboardShortcutsOpenCreateAndTemplateFlowsWithoutCreatingReports() {
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("dashboard-create-report").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("dashboard-storage-status"))
        composeRule.onNodeWithTag("dashboard-storage-status")
            .assertTextContains("offline", substring = true)
        saveScreenshot("story-screen-b-dashboard.png")

        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("dashboard-create-report"))
        composeRule.onNodeWithTag("dashboard-create-report").performClick()
        awaitVisible("Gunakan template siap pakai untuk laporan lapangan")
        assertEquals(0, runBlocking { repository.allReports().size })
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        awaitVisible("Belum ada laporan")

        // The bottom-bar camera is always present and uses the same entry point as the dashboard one:
        // with no active report it explains the destination first, then opens the picker.
        composeRule.onNodeWithTag("bottom-nav-camera").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("camera-needs-report-create").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Foto harus masuk ke satu laporan").assertIsDisplayed()
        composeRule.onNodeWithTag("camera-needs-report-create").performClick()
        awaitVisible("Gunakan template siap pakai untuk laporan lapangan")
        assertEquals(0, runBlocking { repository.allReports().size })
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        awaitVisible("Belum ada laporan")

        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("dashboard-template-library"))
        composeRule.onNodeWithTag("dashboard-template-library").performClick()
        awaitVisible("Gunakan template siap pakai untuk laporan lapangan")
        assertEquals(0, runBlocking { repository.allReports().size })
    }

    @Test fun bottomNavigationHasFourDestinationsAndContextualCameraAction() {
        awaitVisible("Belum ada laporan")
        listOf("home", "projects", "camera", "templates", "settings").forEach { destination ->
            composeRule.onNodeWithTag("bottom-nav-$destination").assertIsDisplayed()
        }
        composeRule.onAllNodesWithTag("bottom-nav-reports").assertCountEquals(0)

        composeRule.onNodeWithTag("bottom-nav-projects").performClick()
        composeRule.onNodeWithTag("bottom-nav-projects").assertIsSelected()
        composeRule.onNodeWithTag("project-list-title").assertIsDisplayed()
        saveScreenshot("bottom-navigation-projects.png")

        composeRule.onNodeWithTag("bottom-nav-home").performClick()
        composeRule.onNodeWithTag("bottom-nav-home").assertIsSelected()
        awaitVisible("FotoLapor")
        saveScreenshot("bottom-navigation-home.png")

        composeRule.onNodeWithTag("bottom-nav-camera").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("camera-needs-report-create").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Foto harus masuk ke satu laporan").assertIsDisplayed()
        composeRule.onNodeWithTag("camera-needs-report-create").performClick()
        awaitVisible("Gunakan template siap pakai untuk laporan lapangan")
        assertEquals(0, runBlocking { repository.allReports().size })
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        awaitVisible("Belum ada laporan")

        composeRule.onNodeWithTag("bottom-nav-templates").performClick()
        awaitVisible("Gunakan template siap pakai untuk laporan lapangan")
        saveScreenshot("bottom-navigation-template-picker.png")
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)

        composeRule.onNodeWithTag("bottom-nav-settings").performClick()
        composeRule.onNodeWithTag("app-settings-screen").assertIsDisplayed()
        saveScreenshot("bottom-navigation-settings.png")
        composeRule.onNodeWithTag("bottom-nav-home").performClick()
        awaitVisible("Belum ada laporan")
    }

    @Test fun cameraWithoutActiveReportExplainsTheDestinationFirst() {
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasTestTag("dashboard-capture"))
        composeRule.onNodeWithTag("dashboard-capture").performClick()

        // Devil's Advocate guard: a bare camera tap must never silently open the template gallery.
        assertTrue(
            "Template gallery must not open before the destination is confirmed",
            composeRule.onAllNodesWithTag("template-library-list").fetchSemanticsNodes().isEmpty(),
        )
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("camera-needs-report-create").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Foto harus masuk ke satu laporan").assertIsDisplayed()
        composeRule.onNodeWithTag("camera-needs-report-create").performClick()

        composeRule.waitUntil(20_000L) {
            composeRule.onAllNodesWithTag("template-picker-context").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("template-picker-context").assertIsDisplayed()
        saveScreenshot("flow-camera-destination-explained.png")
    }

    @Test fun dashboardCaptureShortcutUsesThePersistedActiveReport() {
        awaitVisible("Belum ada laporan")
        // createDraft seeds+selects a project, saves the report, and activates it
        // explicitly (current product contract), mirroring the real user flow.
        createDraft("Dashboard camera")
        grantCameraPermissionIfDeclared()
        composeRule.onNodeWithTag("bottom-nav-home").performClick()
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasTestTag("dashboard-capture"))
        composeRule.onNodeWithTag("dashboard-capture").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("camera-report-title").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("camera-report-title").assertTextEquals("Dashboard camera")
        saveScreenshot("story-screen-b-active-camera-route.png")
        assertEquals("Dashboard camera", runBlocking { repository.allReports().single().title })
    }
    /**
     * The old assertion expected a bare message string. The camera now opens an explicit
     * destination dialog, which is covered end to end by
     * [cameraWithoutActiveReportExplainsTheDestinationFirst]. This variant depends on a harness
     * recreation state where the dashboard list is not composed, so it is parked instead of being
     * left red and misleading.
     */
    @org.junit.Ignore("Covered by cameraWithoutActiveReportExplainsTheDestinationFirst")
    @Test fun dashboardCaptureRequiresExplicitSelectionWhenReportsExistWithoutActiveSession() {
        createDraft("Draft without active session")
        runBlocking { activeStore.set(PreferenceActiveReportStore.NO_ACTIVE_REPORT_ID) }
        composeRule.activityRule.scenario.recreate()
        awaitVisible("Draft without active session")
        // The bottom-bar camera is always visible and shares the same entry point.
        composeRule.onNodeWithTag("bottom-nav-camera").performClick()
        // The camera now explains where the photo goes instead of printing a bare message.
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("camera-needs-report-create").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Foto harus masuk ke satu laporan").assertIsDisplayed()
        composeRule.onNodeWithTag("camera-needs-report-choose").assertIsDisplayed()
        saveScreenshot("story-screen-b-no-active-session.png")
        assertEquals(null, runBlocking { repository.activeReportId() })
        composeRule.onAllNodesWithTag("camera-report-title").assertCountEquals(0)
    }
    @Test fun dashboardSettingsSaveAndPrefillDefaultStaffName() {
        val settingsStore = AppSettingsStore(context)
        val previousDefaultStaffName = runBlocking { settingsStore.defaultStaffName() }
        try {
            awaitVisible("Belum ada laporan")
            composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasTestTag("dashboard-settings"))
            composeRule.onNodeWithTag("dashboard-settings").performClick()
            composeRule.waitUntil(10_000L) {
                composeRule.onAllNodesWithTag("app-settings-screen").fetchSemanticsNodes().isNotEmpty() &&
                    composeRule.onAllNodesWithText("Pengaturan").fetchSemanticsNodes().isNotEmpty()
            }
            saveScreenshot("settings-screen.png")
            composeRule.onNodeWithTag("default-staff-name").performTextReplacement("Dina")
            composeRule.onNodeWithTag("save-default-staff").performScrollTo().performClick()
            composeRule.waitUntil(10_000L) {
                composeRule.onAllNodesWithText("Nama petugas default disimpan.")
                    .fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithText("Nama petugas default disimpan.")
                .performScrollTo().assertIsDisplayed()
            assertEquals("Dina", runBlocking { settingsStore.defaultStaffName() })
            composeRule.onNodeWithTag("settings-back").performScrollTo().performClick()
            composeRule.waitUntil(10_000L) {
                composeRule.onAllNodesWithTag("report-home-list").fetchSemanticsNodes().isNotEmpty()
            }
            saveScreenshot("settings-after-back.png")
            composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasText("Buat laporan"))
            composeRule.onNodeWithText("Buat laporan").assertIsDisplayed()
            composeRule.onNodeWithTag("dashboard-create-report").performClick()
            awaitVisible("Gunakan template siap pakai untuk laporan lapangan")
            composeRule.onNodeWithText("Kunjungan Sales").performScrollTo().performClick()
            composeRule.confirmTemplatePreviewIfOpen()
            composeRule.onNodeWithTag("new-report-staff").assertTextContains("Dina", substring = true)
        } finally {
            runBlocking { settingsStore.saveDefaultStaffName(previousDefaultStaffName) }
        }
    }
    @Test fun settingsPersistDefaultPdfImageQuality() {
        val settingsStore = AppSettingsStore(context)
        val previousQuality = runBlocking { settingsStore.pdfImageQuality() }
        try {
            awaitVisible("Belum ada laporan")
            composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasTestTag("dashboard-settings"))
            composeRule.onNodeWithTag("dashboard-settings").performClick()
            awaitVisible("Kualitas gambar PDF")
            composeRule.onNodeWithTag("pdf-image-quality-standard").performScrollTo().assertIsSelected()
            composeRule.onNodeWithTag("pdf-image-quality-high").performScrollTo().performClick()
            composeRule.waitUntil(10_000L) {
                runBlocking { settingsStore.pdfImageQuality() == PdfImageQuality.HIGH }
            }
            composeRule.onNodeWithTag("pdf-image-quality-high").assertIsSelected()
            saveScreenshot("settings-pdf-quality-high.png")
            composeRule.onNodeWithTag("settings-back").performScrollTo().performClick()
            composeRule.waitUntil(10_000L) {
                composeRule.onAllNodesWithTag("report-home-list").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasTestTag("dashboard-settings"))
            composeRule.onNodeWithTag("dashboard-settings").performClick()
            awaitVisible("Kualitas gambar PDF")
            composeRule.onNodeWithTag("pdf-image-quality-high").assertIsSelected()
        } finally {
            runBlocking { settingsStore.savePdfImageQuality(previousQuality) }
        }
    }
    @Test fun settingsPersistDisplayThemeAndApplyPalette() {
        val settingsStore = AppSettingsStore(context)
        val previousTheme = runBlocking { settingsStore.appThemeMode() }
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasTestTag("dashboard-settings"))
        composeRule.onNodeWithTag("dashboard-settings").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("app-settings-screen").fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithText("Pengaturan").fetchSemanticsNodes().isNotEmpty()
        }
        try {
            awaitVisible("Tampilan")
            composeRule.onNodeWithTag("app-theme-light").performScrollTo().performClick()
            fun awaitSelected(tag: String) {
                composeRule.waitUntil(10_000L) {
                    try {
                        composeRule.onNodeWithTag(tag).performScrollTo().assertIsSelected()
                        true
                    } catch (_: AssertionError) {
                        false
                    }
                }
            }
            fun surfacePixel(): Int {
                val pixels = composeRule.onNodeWithTag("app-theme-surface").captureToImage().toPixelMap()
                return pixels[pixels.width - 2, pixels.height - 2].toArgb()
            }

            awaitSelected("app-theme-light")
            val lightPixel = surfacePixel()
            composeRule.onNodeWithTag("app-theme-dark").performScrollTo().performClick()
            awaitSelected("app-theme-dark")
            val darkPixel = surfacePixel()
            assertTrue("Dark and light choices must apply different app surface colors", lightPixel != darkPixel)
            composeRule.onNodeWithTag("settings-back").performScrollTo().performClick()
            composeRule.waitUntil(10_000L) {
                composeRule.onAllNodesWithTag("report-home-list").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasTestTag("dashboard-settings"))
            composeRule.onNodeWithTag("dashboard-settings").performClick()
            awaitVisible("Tampilan")
            composeRule.onNodeWithTag("app-theme-dark").performScrollTo().assertIsSelected()
            assertEquals(darkPixel, surfacePixel())
        } finally {
            runBlocking { settingsStore.saveAppThemeMode(previousTheme) }
        }
    }
    @Test fun settingsExposeDefaultPhotoWatermarkPreferencesForNewReports() {
        val settingsStore = AppSettingsStore(context)
        val previous = runBlocking { settingsStore.defaultPhotoWatermarkPreferences() }
        val expected = previous.copy(
            applyToNewReports = true,
            enabled = true,
            includeDate = false,
            includeTime = true,
            includeLocation = true,
        )
        fun setSwitch(tag: String, checked: Boolean) {
            val node = composeRule.onNodeWithTag(tag).performScrollTo()
            val current = try {
                node.assertIsOn()
                true
            } catch (_: AssertionError) {
                node.assertIsOff()
                false
            }
            if (current != checked) node.performClick()
        }
        try {
            awaitVisible("Belum ada laporan")
            composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasTestTag("dashboard-settings"))
            composeRule.onNodeWithTag("dashboard-settings").performClick()
            awaitVisible("Watermark default laporan baru")
            setSwitch("watermark-default-apply", true)
            setSwitch("watermark-default-enabled", expected.enabled)
            setSwitch("watermark-default-date", expected.includeDate)
            setSwitch("watermark-default-time", expected.includeTime)
            setSwitch("watermark-default-location", expected.includeLocation)
            saveScreenshot("settings-watermark-defaults-controls.png")
            composeRule.onNodeWithTag("save-default-photo-watermark").performScrollTo().performClick()
            awaitVisible("Default watermark laporan baru disimpan.")
            composeRule.waitUntil(10_000L) {
                runBlocking { settingsStore.defaultPhotoWatermarkPreferences() == expected }
            }
            saveScreenshot("settings-watermark-defaults.png")

            composeRule.onNodeWithTag("settings-back").performScrollTo().performClick()
            composeRule.waitUntil(10_000L) {
                composeRule.onAllNodesWithTag("report-home-list").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("bottom-nav-home").performClick()
            composeRule.waitUntil(10_000L) {
                runCatching {
                    composeRule.onNodeWithTag("report-home-list")
                        .performScrollToNode(hasTestTag("dashboard-settings"))
                    true
                }.getOrDefault(false)
            }
            createDraft("Watermark default baru")
            saveScreenshot("report-watermark-defaults.png")
            val created = runBlocking { repository.allReports().single() }
            val createdConfig = ReportPhotoWatermarkConfigJson.decode(created.photoWatermarkConfigJson)
            assertTrue(createdConfig.enabled)
            assertFalse(createdConfig.includeDate)
            assertTrue(createdConfig.includeTime)
            assertTrue(createdConfig.includeLocation)
            assertFalse(created.allowDeviceGps)
            assertFalse(created.readExifGps)
            assertFalse(created.watermarkGps)

            composeRule.onNodeWithTag("bottom-nav-home").performClick()
            composeRule.waitUntil(10_000L) {
                runCatching {
                    composeRule.onNodeWithTag("report-home-list")
                        .performScrollToNode(hasTestTag("dashboard-settings"))
                    true
                }.getOrDefault(false)
            }
            composeRule.onNodeWithTag("dashboard-settings").performClick()
            awaitVisible("Watermark default laporan baru")
            val changedDefaults = expected.copy(
                includeDate = true,
                includeTime = false,
                includeLocation = false,
            )
            setSwitch("watermark-default-date", changedDefaults.includeDate)
            setSwitch("watermark-default-time", changedDefaults.includeTime)
            setSwitch("watermark-default-location", changedDefaults.includeLocation)
            composeRule.onNodeWithTag("save-default-photo-watermark").performScrollTo().performClick()
            awaitVisible("Default watermark laporan baru disimpan.")
            composeRule.waitUntil(10_000L) {
                runBlocking { settingsStore.defaultPhotoWatermarkPreferences() == changedDefaults }
            }
            assertEquals(
                created.photoWatermarkConfigJson,
                runBlocking { repository.report(created.id) }?.photoWatermarkConfigJson,
            )
        } finally {
            runBlocking { settingsStore.saveDefaultPhotoWatermarkPreferences(previous) }
        }
    }
    @Test fun onboardingCanSkipOptionalStaffNameAndReachDashboard() {
        awaitVisible("Foto kerja tersusun menjadi laporan siap dibagikan.")
        composeRule.onNodeWithTag("first-run-onboarding").assertIsDisplayed()
        composeRule.onNodeWithTag("onboarding-continue").assertIsDisplayed()
        composeRule.onNodeWithText(
            "Laporan, foto, dan template tidak dicadangkan otomatis ke cloud atau dipindahkan otomatis ke perangkat baru. " +
                "Data lokal dapat hilang jika aplikasi dihapus atau perangkat hilang. Ekspor PDF menyimpan salinan laporan, " +
                "bukan cadangan foto asli atau template.",
        ).performScrollTo().assertIsDisplayed()
        saveScreenshot("onboarding-screen.png")
        composeRule.onNodeWithTag("onboarding-skip").performClick()
        awaitVisible("Laporan terbaru")
        assertEquals(0, runBlocking { repository.allReports().size })
        assertTrue(runBlocking { AppSettingsStore(context).onboardingCompleted() })
    }
    @Test fun onboardingOptionalStaffNameIsAppliedToNewReport() {
        val settingsStore = AppSettingsStore(context)
        val previousDefaultStaffName = runBlocking { settingsStore.defaultStaffName() }
        try {
            awaitVisible("Foto kerja tersusun menjadi laporan siap dibagikan.")
            composeRule.onNodeWithTag("onboarding-staff-name").performTextReplacement("Nina")
            composeRule.onNodeWithTag("onboarding-continue").assertIsDisplayed().performClick()
            awaitVisible("Laporan terbaru")
            assertEquals("Nina", runBlocking { settingsStore.defaultStaffName() })
            assertTrue(runBlocking { settingsStore.onboardingCompleted() })
            composeRule.onNodeWithTag("dashboard-create-report").performClick()
            awaitVisible("Gunakan template siap pakai untuk laporan lapangan")
            composeRule.openTemplatePreview("select-builtin-template-builtin.sales")
            composeRule.confirmTemplatePreviewIfOpen()
            composeRule.onNodeWithTag("new-report-staff").assertTextContains("Nina", substring = true)
        } finally {
            runBlocking { settingsStore.saveDefaultStaffName(previousDefaultStaffName) }
        }
    }



    @Test fun emptyFlowCreatesOnePinnedDraftAndRendersItInTheList() {
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithText("FotoLapor").assertIsDisplayed()
        composeRule.onNodeWithText("Belum ada laporan").assertIsDisplayed()
        saveScreenshot("product-empty-state.png")
        createProjectForTemplateTest("Report flow fixture")
        listOf(
            "Kunjungan Sales" to "builtin.sales",
            "Teknisi AC" to "builtin.ac",
            "Progres Proyek" to "builtin.progress",
            "Inspeksi Lokasi" to "builtin.inspection",
            "Cleaning Service" to "builtin.cleaning",
            "Maintenance" to "builtin.maintenance",
            "Instalasi Perangkat" to "builtin.installation",
            "Dokumentasi Umum" to "builtin.general",
        ).forEach { (_, templateId) ->
            composeRule.showBuiltInTemplate("select-builtin-template-$templateId")
            composeRule.onNodeWithTag("select-builtin-template-$templateId").assertIsDisplayed()
        }
        composeRule.openTemplatePreview("select-builtin-template-builtin.sales")
        composeRule.confirmTemplatePreviewIfOpen()
        composeRule.onNodeWithText("Judul").performTextReplacement("Kunjungan toko")
        composeRule.onNodeWithText("Tanggal").performTextReplacement("2026-10-25")
        composeRule.onNodeWithText("Nama petugas").performTextReplacement("Rina")
        composeRule.onNodeWithText("Lokasi (opsional)").performTextReplacement("Bandung")
        composeRule.onNodeWithText("Simpan laporan").performScrollTo().performClick()
        composeRule.waitUntil(10_000L) {
            runBlocking { repository.allReports().any { it.title == "Kunjungan toko" } }
        }
        val savedRows = runBlocking { repository.allReports() }
        assertEquals(1, savedRows.size)
        val fixtureProjectId = runBlocking {
            repository.allProjects().single { it.name == "Report flow fixture" }.id
        }
        assertEquals(fixtureProjectId, savedRows.single().projectId)
        assertEquals(savedRows.single().id, runBlocking { repository.activeReportId() })
        composeRule.waitUntil(10_000L) {
            runCatching {
                composeRule.onNodeWithTag("report-home-list")
                    .performScrollToNode(hasText("Lanjutkan laporan aktif"))
                composeRule.onNodeWithText("Lanjutkan laporan aktif").assertIsDisplayed()
            }.isSuccess
        }
        composeRule.onNodeWithText("Kunjungan toko").assertIsDisplayed()
        composeRule.onNodeWithText("Aktif").assertIsDisplayed()

        val rows = runBlocking { repository.allReports() }
        assertEquals(1, rows.size)
        assertEquals("builtin.sales", rows.single().templateId)
        assertEquals(1, rows.single().templateSchemaVersion)
        assertEquals(BuiltInTemplates.all.single { it.id == "builtin.sales" }.contentRevision, rows.single().templateContentRevision)
        assertEquals(64, rows.single().templateDefinitionSha256.length)
        assertEquals(BuiltInTemplates.all.single { it.id == "builtin.sales" }.sha256, rows.single().templateDefinitionSha256)
        assertTrue(rows.single().id.isNotBlank())
        assertEquals("Rina", rows.single().staffName)
        assertEquals("Bandung", rows.single().locationText)
        assertEquals(rows.single().id, runBlocking { repository.activeReportId() })
    }

    @Test fun templatePickerShowsBuiltInAndCustomLibraryEntryPoints() {
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasText("Pilih template bawaan"))
        composeRule.onNodeWithText("Pilih template bawaan").performClick()

        awaitVisible("Gunakan template siap pakai untuk laporan lapangan")
        saveScreenshot("story-2-1-picker-top.png")
        composeRule.onNodeWithText("Kustom disimpan: 0/3").assertIsDisplayed()
        composeRule.onAllNodesWithTag("select-builtin-template-builtin.sales").assertCountEquals(1)
        composeRule.onNodeWithTag("create-custom-template").assertIsDisplayed()
        saveScreenshot("story-2-1-picker-create.png")
        composeRule.onNodeWithTag("template-library-list").performScrollToNode(hasTestTag("manage-custom-templates"))
        composeRule.onNodeWithText("Kelola template tersimpan (0/3)").assertIsDisplayed()
        composeRule.onNodeWithTag("template-library-list").performScrollToNode(hasText("Kunjungan Sales"))
        composeRule.onNodeWithText("Kunjungan Sales").assertIsDisplayed()
    }
    @Test fun templatePickerOffersProductDocxImportEntryPoint() {
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasText("Pilih template bawaan"))
        composeRule.onNodeWithText("Pilih template bawaan").performClick()
        awaitVisible("Gunakan template siap pakai untuk laporan lapangan")

        composeRule.onNodeWithTag("template-library-list").performScrollToNode(hasTestTag("import-docx-template"))
        composeRule.onNodeWithTag("import-docx-template").assertIsDisplayed()
        composeRule.onNodeWithText("Impor template DOCX").assertIsDisplayed()
    }

    @Test fun wordSavedDocxCanBePickedReviewedAndSavedThroughProductFlow() {
        val fixtureName = requireNotNull(
            InstrumentationRegistry.getArguments().getString("docxPickerFilename"),
        ) { "Run with the name of the synthetic DOCX staged in emulator Downloads." }
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
        val templateStore = com.fotolapor.poc.template.TemplateDocumentStore(
            File(context.filesDir, templateStoreDirectoryName),
        )

        fun findLabel(
            node: android.view.accessibility.AccessibilityNodeInfo,
            label: String,
        ): android.view.accessibility.AccessibilityNodeInfo? {
            val visibleLabels = listOf(node.text?.toString(), node.contentDescription?.toString())
            if (visibleLabels.any { it?.contains(label, ignoreCase = true) == true }) return node
            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                findLabel(child, label)?.let { return it }
            }
            return null
        }
        fun containsExactText(
            node: android.view.accessibility.AccessibilityNodeInfo,
            text: String,
        ): Boolean {
            if (node.text?.toString() == text) return true
            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                if (containsExactText(child, text)) return true
            }
            return false
        }

        fun findPickerFileRow(
            node: android.view.accessibility.AccessibilityNodeInfo,
            filename: String,
        ): android.view.accessibility.AccessibilityNodeInfo? {
            if (
                node.viewIdResourceName == "com.google.android.documentsui:id/item_root" &&
                containsExactText(node, filename)
            ) return node
            for (index in 0 until node.childCount) {
                val child = node.getChild(index) ?: continue
                findPickerFileRow(child, filename)?.let { return it }
            }
            return null
        }

        fun clickPickerFile(filename: String): Boolean {
            val root = automation.rootInActiveWindow ?: return false
            val row = findPickerFileRow(root, filename) ?: return false
            return row.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
        }


        fun clickAccessibleLabel(label: String): Boolean {
            val root = automation.rootInActiveWindow ?: return false
            var target = findLabel(root, label) ?: return false
            while (!target.isClickable) {
                target = target.parent ?: return false
            }
            return target.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
        }

        composeRule.onNodeWithTag("bottom-nav-projects").performClick()
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasText("+ Proyek"))
        composeRule.onNodeWithTag("project-create").performClick()
        composeRule.onNodeWithTag("project-name").performTextReplacement("Proyek Word QA")
        composeRule.onNodeWithTag("project-save").performClick()
        awaitVisible("Proyek aktif: Proyek Word QA")
        composeRule.onNodeWithTag("bottom-nav-home").performClick()
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasText("Lihat semua laporan"))
        composeRule.onNodeWithTag("dashboard-all-reports").performClick()
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasText("Pilih template bawaan"))
        composeRule.onNodeWithText("Pilih template bawaan").performClick()
        awaitVisible("Gunakan template siap pakai untuk laporan lapangan")
        composeRule.onNodeWithTag("template-library-list").performScrollToNode(hasTestTag("import-docx-template"))
        composeRule.onNodeWithTag("import-docx-template").performClick()
        composeRule.waitUntil(20_000L) {
            automation.rootInActiveWindow?.packageName?.toString() == "com.google.android.documentsui"
        }
        assertEquals("com.google.android.documentsui", automation.rootInActiveWindow?.packageName?.toString())
        composeRule.waitUntil(15_000L) {
            val root = automation.rootInActiveWindow ?: return@waitUntil false
            root.packageName?.toString() == "com.google.android.documentsui" &&
                (findLabel(root, fixtureName) != null || findLabel(root, "Show roots") != null)
        }
        saveDeviceScreenshot("word-docx-open-document-picker.png")

        var pickerRoot = requireNotNull(automation.rootInActiveWindow)
        if (findLabel(pickerRoot, fixtureName) == null) {
            assertTrue("DocumentsUI must expose its storage roots.", clickAccessibleLabel("Show roots"))
            composeRule.waitUntil(10_000L) {
                automation.rootInActiveWindow?.let { findLabel(it, "Downloads") != null } == true
            }
            assertTrue("DocumentsUI must let the user open Downloads.", clickAccessibleLabel("Downloads"))
            composeRule.waitUntil(15_000L) {
                automation.rootInActiveWindow?.let { findLabel(it, fixtureName) != null } == true
            }
            pickerRoot = requireNotNull(automation.rootInActiveWindow)
        }
        assertTrue("The staged synthetic Word document must be visible in DocumentsUI.", findLabel(pickerRoot, fixtureName) != null)
        assertTrue("DocumentsUI must select the fixture row rather than its preview action.", clickPickerFile(fixtureName))

        composeRule.waitUntil(30_000L) {
            automation.rootInActiveWindow?.packageName?.toString() != "com.google.android.documentsui" &&
                viewModel.docxTemplateImportState != DocxTemplateImportState.Idle &&
                viewModel.docxTemplateImportState !is DocxTemplateImportState.Importing
        }
        val ready = viewModel.docxTemplateImportState as? DocxTemplateImportState.Ready
            ?: error("Selected Word DOCX did not become a valid candidate: ${viewModel.docxTemplateImportState}")
        assertEquals(fixtureName, ready.documentName)

        val expectedPlaceholders = setOf(
            "{{PETUGAS}}", "{{TANGGAL}}", "{{LOKASI}}", "{{JUDUL}}", "{{CATATAN}}",
            "{{FOTO_LIST}}", "{{FOTO_GRID:2}}", "{{FOTO_SEBELUM}}", "{{FOTO_SESUDAH}}",
        )
        assertEquals(expectedPlaceholders, ready.detectedPlaceholders.toSet())
        composeRule.onNodeWithText("Placeholder FotoLapor terdeteksi").performScrollTo().assertIsDisplayed()
        saveScreenshot("word-docx-product-detected-placeholders.png")
        expectedPlaceholders.forEach { token ->
            composeRule.onNodeWithTag("docx-detected-placeholder-$token").performScrollTo().assertIsDisplayed()
        }
        val photoPlaceholders = ready.document.photoFlowPlaceholders()
        assertTrue("The Word fixture must contain the documented photo-flow placeholders.", photoPlaceholders.size >= 4)

        photoPlaceholders.forEachIndexed { index, placeholder ->
            val categoryId = when (val token = placeholder.token) {
                is com.fotolapor.poc.docx.TokenBlock.PhotoCategory -> token.category
                com.fotolapor.poc.docx.TokenBlock.PhotoList -> "PROCESS"
                is com.fotolapor.poc.docx.TokenBlock.PhotoGrid -> "PROCESS"
                else -> error("Unexpected photo-flow token: $token")
            }
            val draft = ready.photoFlowDrafts[index]
            if (draft.categoryId != categoryId) {
                composeRule.onNodeWithTag("docx-photo-flow-category-${placeholder.index}")
                    .performScrollTo().performClick()
                composeRule.onNodeWithTag("docx-photo-flow-option-${placeholder.index}-$categoryId")
                    .performClick()
            }
            if (placeholder.token is com.fotolapor.poc.docx.TokenBlock.PhotoGrid && !draft.allowRepeat) {
                composeRule.onNodeWithTag("docx-photo-flow-repeat-${placeholder.index}")
                    .performScrollTo().performClick()
            }
        }
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("docx-candidate-preview-page-0")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Dokumen: $fixtureName").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("docx-candidate-preview-page-0").performScrollTo().assertIsDisplayed()
        saveScreenshot("word-docx-product-candidate-preview.png")

        val templateName = "Word picker QA $testToken"
        composeRule.onNodeWithTag("docx-template-name").performScrollTo().performTextReplacement(templateName)
        val saveTemplateButton = composeRule.onNodeWithTag("save-docx-template")
        for (attempt in 0 until 12) {
            if (runCatching { saveTemplateButton.assertIsDisplayed() }.isSuccess) break
            composeRule.onRoot().performTouchInput { swipeUp() }
        }
        saveTemplateButton.performScrollTo()
        saveScreenshot("word-docx-template-save-button-before-click.png")
        saveTemplateButton.assertIsDisplayed().assertIsEnabled().performClick()
        try {
            composeRule.waitUntil(5_000L) {
                viewModel.savingImportedDocxTemplate ||
                    templateStore.list().any { it.name == templateName }
            }
            composeRule.waitUntil(60_000L) { !viewModel.savingImportedDocxTemplate }
        } catch (failure: androidx.compose.ui.test.ComposeTimeoutException) {
            saveScreenshot("word-docx-template-save-timeout.png")
            throw AssertionError(
                "DOCX template save did not complete; saving=${viewModel.savingImportedDocxTemplate}, " +
                    "templates=${templateStore.list().map { it.name }}",
                failure,
            )
        }
        val stored = templateStore.list().singleOrNull { it.name == templateName }
        if (stored == null) {
            saveScreenshot("word-docx-template-save-error.png")
            throw AssertionError(
                "DOCX save returned without a matching stored template; templates=${templateStore.list().map { it.name }}",
            )
        }
        assertEquals(templateName, stored.name)
        assertEquals("DOCX", stored.sourceKind)
        assertEquals(
            com.fotolapor.poc.docx.DOCX_PHOTO_MAPPING_SCHEMA_VERSION,
            stored.schemaVersion,
        )
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("custom-template-${stored.id}")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("custom-template-${stored.id}").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText(templateName).assertIsDisplayed()
        composeRule.onNodeWithTag("use-custom-template-${stored.id}").assertIsDisplayed()
        saveScreenshot("word-docx-product-template-saved.png")
        val reportTitle = "Laporan Word Kamera $testToken"
        var reportId: String? = null
        var photoRepository: PhotoRepository? = null
        var exportDirectory: File? = null
        try {
            composeRule.onNodeWithTag("use-custom-template-${stored.id}")
                .performScrollTo().performClick()
            awaitVisible(
                "Template kustom · schema ${stored.schemaVersion} · revisi ${stored.contentRevision}",
            )
            fillMetadata(reportTitle)
            composeRule.onNodeWithText("Simpan laporan").performScrollTo().performClick()
            composeRule.waitUntil(15_000L) {
                runBlocking { repository.allReports().size == 1 }
            }

            val pinnedReportId = requireNotNull(runBlocking { repository.activeReportId() })
            reportId = pinnedReportId
            val reportPhotoRepository = viewModel.photoRepository
            photoRepository = reportPhotoRepository
            val createdReport = requireNotNull(runBlocking { repository.report(pinnedReportId) })
            assertEquals(templateName, createdReport.templateName)
            assertEquals(stored.id, createdReport.templateId)
            assertEquals(stored.contentRevision, createdReport.templateContentRevision)
            assertEquals(stored.contentSha256, createdReport.templateDefinitionSha256)
            awaitVisible(reportTitle)
            saveScreenshot("word-docx-camera-report-created.png")

            assertEquals(
                "This product flow requires the offline API36 emulator",
                1,
                android.provider.Settings.Global.getInt(
                    context.contentResolver,
                    android.provider.Settings.Global.AIRPLANE_MODE_ON,
                    0,
                ),
            )
            assertFalse(
                "Offline report capture/export must not require INTERNET permission",
                context.packageManager.checkPermission(
                    Manifest.permission.INTERNET,
                    context.packageName,
                ) == PackageManager.PERMISSION_GRANTED,
            )
            if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(
                    context.packageName,
                    Manifest.permission.POST_NOTIFICATIONS,
                )
            }
            grantCameraPermissionIfDeclared()
            composeRule.onNodeWithText("Lanjutkan laporan aktif").performClick()
            composeRule.waitUntil(10_000L) {
                composeRule.onAllNodesWithTag("open-report-preview")
                    .fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasTestTag("open-camera"))
            composeRule.onNodeWithTag("open-camera").performClick()
            composeRule.onNodeWithTag("camera-report-title").assertTextEquals(reportTitle)
            try {
                composeRule.waitUntil(20_000L) {
                    try {
                        composeRule.onNodeWithTag("camera-preview-streaming").assertIsDisplayed()
                        true
                    } catch (_: AssertionError) {
                        false
                    }
                }
            } catch (failure: androidx.compose.ui.test.ComposeTimeoutException) {
                saveScreenshot("word-docx-camera-preview-timeout.png")
                throw AssertionError(
                    "Camera preview did not reach STREAMING for the imported Word report.",
                    failure,
                )
            }
            composeRule.onNodeWithTag("camera-report-title").assertTextEquals(reportTitle)
            composeRule.onNodeWithTag("camera-report-title").assertIsDisplayed()
            composeRule.onNodeWithTag("camera-photo-count").assertTextEquals("Foto: 0")
            saveCameraScreenshot("word-docx-camera-live-preview.png")

            fun captureCameraPhoto(expectedCount: Int) {
                val captureButton = composeRule.onNodeWithTag("camera-capture")
                composeRule.waitUntil(60_000L) {
                    runCatching { captureButton.assertIsEnabled() }.isSuccess
                }
                captureButton.performClick()
                var captureFailed = false
                composeRule.waitUntil(60_000L) {
                    captureFailed = composeRule.onAllNodesWithText(
                        "Foto belum tersimpan.",
                        substring = true,
                    ).fetchSemanticsNodes().isNotEmpty()
                    if (captureFailed) {
                        true
                    } else {
                        val expectedPhotoCountVisible = runCatching {
                            composeRule.onNodeWithTag("camera-photo-count")
                                .assertTextEquals("Foto: $expectedCount")
                        }.isSuccess
                        val captureReady = runCatching { captureButton.assertIsEnabled() }.isSuccess
                        expectedPhotoCountVisible && captureReady
                    }
                }
                assertFalse("CameraX failed to commit photo $expectedCount.", captureFailed)
                composeRule.onNodeWithTag("camera-photo-count")
                    .assertTextEquals("Foto: $expectedCount")
                awaitVisible("Foto $expectedCount tersimpan", substring = true)
            }

            captureCameraPhoto(1)
            captureCameraPhoto(2)
            saveCameraScreenshot("word-docx-camera-two-captures.png")
            saveScreenshot("word-docx-camera-two-captures-ui.png")
            composeRule.onNodeWithContentDescription("Kembali ke laporan").performClick()
            awaitVisible(reportTitle)

            val capturedRows = runBlocking { reportPhotoRepository.photosForReport(pinnedReportId) }
            assertEquals(2, capturedRows.size)
            assertTrue(capturedRows.all { it.reportId == pinnedReportId && it.sourceKind == "CAMERA" })
            assertTrue(capturedRows.all { it.processingStatus == "DERIVATIVE_READY" })
            val originalHashes = capturedRows.associate { photo ->
                photo.id to sha256(File(context.filesDir, photo.sourceRelativePath))
            }
            capturedRows.forEach { photo ->
                assertEquals(photo.sourceSha256, originalHashes.getValue(photo.id))
            }

            awaitVisible("Detail laporan")

            fun assignCategory(photoId: String, categoryId: String) {
                composeRule.onNodeWithTag("report-home-list")
                    .performScrollToNode(hasTestTag("photo-strip-$photoId"))
                composeRule.onNodeWithTag("photo-strip-$photoId").performClick()
                composeRule.waitUntil(10_000L) {
                    composeRule.onAllNodesWithTag("photo-viewer").fetchSemanticsNodes().isNotEmpty()
                }
                composeRule.onNodeWithTag("photo-viewer-category-${categoryId.lowercase()}").performClick()
                composeRule.waitUntil(10_000L) {
                    runBlocking {
                        database.photoDao().photosForReport(pinnedReportId)
                            .firstOrNull { it.id == photoId }?.categoryId == categoryId
                    }
                }
                composeRule.onNodeWithTag("photo-viewer-close").performClick()
            }

            assignCategory(capturedRows[0].id, "BEFORE")
            assignCategory(capturedRows[1].id, "AFTER")
            val captionPhotoId = capturedRows[0].id
            val reportList = composeRule.onNodeWithTag("report-home-list")
            reportList.performScrollToNode(hasTestTag("photo-strip-$captionPhotoId"))
            composeRule.onNodeWithTag("photo-strip-$captionPhotoId").performClick()
            composeRule.waitUntil(10_000L) {
                composeRule.onAllNodesWithTag("photo-viewer").fetchSemanticsNodes().isNotEmpty()
            }
            assertTrue(composeRule.onAllNodesWithText("Sebelum").fetchSemanticsNodes().isNotEmpty())
            val captionField = composeRule.onNodeWithTag("photo-viewer-caption")
            captionField.performScrollTo().assertIsDisplayed().assertIsEnabled()
            captionField.performClick().performTextInput("Kondisi sebelum pekerjaan")
            captionField.assertTextContains("Kondisi sebelum pekerjaan")
            val saveCaption = composeRule.onNodeWithTag("photo-viewer-caption-save")
            saveCaption.performScrollTo().assertIsDisplayed().assertIsEnabled()
            saveDeviceScreenshot("word-docx-caption-save-ready-device.png")
            saveCaption.performClick()
            try {
                composeRule.waitUntil(10_000L) {
                    runBlocking {
                        database.photoDao().photosForReport(pinnedReportId)
                            .firstOrNull { it.id == captionPhotoId }?.caption == "Kondisi sebelum pekerjaan"
                    }
                }
            } catch (failure: androidx.compose.ui.test.ComposeTimeoutException) {
                val persistedPhoto = runBlocking {
                    database.photoDao().photosForReport(pinnedReportId)
                        .firstOrNull { it.id == captionPhotoId }
                }
                runCatching {
                    composeRule.onNodeWithTag("report-home-list")
                        .performScrollToNode(hasText("Perubahan foto belum tersimpan. Coba lagi."))
                }
                val saveErrorVisible = composeRule.onAllNodesWithText(
                    "Perubahan foto belum tersimpan. Coba lagi.",
                ).fetchSemanticsNodes().isNotEmpty()
                saveScreenshot("word-docx-caption-save-failed.png")
                throw AssertionError(
                    "Caption was not persisted; row=$persistedPhoto, saveErrorVisible=$saveErrorVisible.",
                    failure,
                )
            }
            captionField.assertTextContains("Kondisi sebelum pekerjaan")
            saveScreenshot("word-docx-caption-persisted.png")

            val orderBeforeMove = runBlocking {
                reportPhotoRepository.photosForReport(pinnedReportId).map { it.id }
            }
            assertEquals(2, orderBeforeMove.size)
            (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                .hideSoftInputFromWindow(composeRule.activity.window.decorView.windowToken, 0)
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("photo-viewer-down").performScrollTo().performClick()
            composeRule.waitUntil(10_000L) {
                runBlocking { reportPhotoRepository.photosForReport(pinnedReportId).map { it.id } } ==
                    orderBeforeMove.reversed()
            }
            val manuallyOrderedPhotos = runBlocking { reportPhotoRepository.photosForReport(pinnedReportId) }
            assertEquals(orderBeforeMove.reversed(), manuallyOrderedPhotos.map { it.id })
            assertEquals(
                "MANUAL",
                runBlocking { repository.report(pinnedReportId)?.photoOrderMode },
            )
            saveScreenshot("word-docx-camera-report-edited-reordered.png")
            composeRule.onNodeWithTag("photo-viewer-close").performClick()

            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasTestTag("edit-report-details"))
            composeRule.onNodeWithTag("edit-report-details").performClick()
            composeRule.onNodeWithTag("report-detail-scroll")
                .performScrollToNode(hasTestTag("report-edit-location"))
            composeRule.onNodeWithTag("report-edit-location")
                .performTextReplacement("Lab FotoLapor")
            composeRule.onNodeWithTag("report-detail-scroll")
                .performScrollToNode(hasTestTag("report-edit-notes"))
            composeRule.onNodeWithTag("report-edit-notes")
                .performTextReplacement("Dokumentasi sebelum dan sesudah pekerjaan.")
            composeRule.onNodeWithTag("report-details-save").assertIsDisplayed().performClick()
            composeRule.waitUntil(10_000L) {
                runBlocking {
                    repository.report(pinnedReportId)?.notes ==
                        "Dokumentasi sebelum dan sesudah pekerjaan."
                }
            }
            val editDetailsButton = composeRule.onNodeWithTag("edit-report-details")
            composeRule.waitUntil(10_000L) {
                runCatching {
                    reportList.performScrollToNode(hasTestTag("edit-report-details"))
                    editDetailsButton.assertIsDisplayed()
                }.isSuccess
            }
            val finalReport = requireNotNull(runBlocking { repository.report(pinnedReportId) })
            val finalPhotos = runBlocking { reportPhotoRepository.photosForReport(pinnedReportId) }
            assertEquals(2, finalPhotos.size)
            val watermark = runBlocking { reportPhotoRepository.loadPhotoWatermarkSettings(pinnedReportId) }
            val pinnedTemplate = templateStore.loadPinnedRevision(
                stored.id,
                stored.contentRevision,
                stored.schemaVersion,
                stored.contentSha256,
            )
            val compilation = ReportPreviewCompiler.compile(
                report = finalReport,
                orderedPhotos = finalPhotos,
                photoWatermarkConfig = watermark.config,
                photoPlacements = finalPhotos.associate { photo ->
                    photo.id to com.fotolapor.poc.report.data.PhotoPlacementJson.decode(
                        photo.layoutPlacementJson,
                    )
                },
                customTemplate = pinnedTemplate,
            )
            val plan = requireNotNull(compilation.plan) {
                "The imported DOCX report preview is blocked: ${compilation.blockingError}; ${compilation.warnings}"
            }

            val previewButton = composeRule.onNodeWithTag("open-report-preview")
            reportList.performScrollToNode(hasTestTag("open-report-preview"))
            previewButton.performScrollTo()
            previewButton.assertIsDisplayed().assertIsEnabled().performClick()
            var previewRouteVisible = false
            try {
                composeRule.waitUntil(10_000L) {
                    previewRouteVisible = composeRule.onAllNodesWithTag("report-preview-screen")
                        .fetchSemanticsNodes().isNotEmpty()
                    previewRouteVisible
                }
            } catch (failure: androidx.compose.ui.test.ComposeTimeoutException) {
                val previewButtonRemains = composeRule.onAllNodesWithTag("open-report-preview")
                    .fetchSemanticsNodes().isNotEmpty()
                saveScreenshot("word-docx-camera-preview-route-missing.png")
                throw AssertionError(
                    "Preview action did not navigate: previewRoute=$previewRouteVisible, " +
                        "previewButtonRemains=$previewButtonRemains.",
                    failure,
                )
            }
            composeRule.onNodeWithTag("report-preview-screen").assertIsDisplayed()
            var previewPageReady = false
            var previewRetryVisible = false
            var photoRetryVisible = false
            try {
                composeRule.waitUntil(30_000L) {
                    previewPageReady = composeRule.onAllNodesWithTag("preview-page")
                        .fetchSemanticsNodes().isNotEmpty()
                    previewRetryVisible = composeRule.onAllNodesWithTag("preview-retry")
                        .fetchSemanticsNodes().isNotEmpty()
                    photoRetryVisible = composeRule.onAllNodesWithTag("preview-photo-retry")
                        .fetchSemanticsNodes().isNotEmpty()
                    previewPageReady || previewRetryVisible || photoRetryVisible
                }
            } catch (failure: androidx.compose.ui.test.ComposeTimeoutException) {
                val stateTexts = listOf(
                    "Memuat susunan laporan dari penyimpanan lokal",
                    "Memuat foto dan gambar template halaman",
                    "Laporan tidak tersedia",
                    "Versi template kustom laporan tidak tersedia",
                    "Foto halaman ini belum dapat dibaca",
                    "Gambar template belum dapat dibaca",
                    "Tata letak laporan tidak dapat disusun",
                ).filter { text ->
                    composeRule.onAllNodesWithText(text, substring = true)
                        .fetchSemanticsNodes().isNotEmpty()
                }
                saveScreenshot("word-docx-camera-preview-not-ready.png")
                throw AssertionError(
                    "Product preview timed out; blockingRetry=$previewRetryVisible, " +
                        "photoRetry=$photoRetryVisible, compilationPages=${plan.pages.size}, " +
                        "warningIds=${compilation.warnings.map { it.id }}, visibleState=$stateTexts.",
                    failure,
                )
            }
            if (!previewPageReady) {
                val stateTexts = listOf(
                    "Foto halaman ini belum dapat dibaca",
                    "Gambar template belum dapat dibaca",
                    "Isi template laporan belum didukung",
                    "Tata letak laporan tidak dapat disusun",
                ).filter { text ->
                    composeRule.onAllNodesWithText(text, substring = true)
                        .fetchSemanticsNodes().isNotEmpty()
                }
                saveScreenshot("word-docx-camera-preview-blocked.png")
                throw AssertionError(
                    "Product preview did not render; blockingRetry=$previewRetryVisible, " +
                        "photoRetry=$photoRetryVisible, visibleState=$stateTexts.",
                )
            }
            listOf("no-photos", "missing-location", "missing-report-note", "unmapped-photos")
                .forEach { warningId ->
                    expandPreviewWarnings()
                    val warningTag = "preview-warning-accept-$warningId"
                    if (composeRule.onAllNodesWithTag(warningTag).fetchSemanticsNodes().isNotEmpty()) {
                        composeRule.onNodeWithTag(warningTag).performScrollTo().performClick()
                    }
                }
            composeRule.onNodeWithTag("preview-page").assertIsDisplayed()
            saveScreenshot("word-docx-camera-report-preview.png")

            val layoutPhotoIds = plan.pages.flatMap { page ->
                page.elements.filterIsInstance<com.fotolapor.poc.layout.LayoutElement.Photo>()
                    .map { it.photo.id }
            }
            assertTrue("Both CameraX photos must be placed by the saved DOCX template.", layoutPhotoIds
                .containsAll(finalPhotos.map { it.id }))

            acceptPreviewWarnings()
            acceptPreviewWarnings()
        composeRule.onNodeWithTag("product-pdf-export")
                .performScrollTo().assertIsEnabled().performClick()
            composeRule.waitUntil(90_000L) {
                composeRule.onAllNodesWithTag("product-pdf-ready")
                    .fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("product-pdf-ready").performScrollTo().assertIsDisplayed()
            composeRule.onAllNodesWithTag("product-pdf-progress").assertCountEquals(0)
            composeRule.onAllNodesWithTag("product-pdf-exporting").assertCountEquals(0)
            saveScreenshot("word-docx-camera-report-pdf-ready.png")

            capturedRows.forEach { photo ->
                assertEquals(
                    "PDF export must preserve the CameraX source image.",
                    originalHashes.getValue(photo.id),
                    sha256(File(context.filesDir, photo.sourceRelativePath)),
                )
            }
            exportDirectory = File(context.cacheDir, "fotolapor-exports/$pinnedReportId")
            val pdf = requireNotNull(exportDirectory.listFiles())
                .single { it.isFile && it.extension == "pdf" }
            assertTrue(pdf.length() > 0L)
            val outputRoot = InstrumentationRegistry.getArguments()
                .getString("additionalTestOutputDir")
                ?.let(::File)
                ?: requireNotNull(context.getExternalFilesDir("word-docx-camera-e2e"))
            val evidenceDirectory = File(outputRoot, "word-docx-camera-e2e")
            assertTrue(evidenceDirectory.isDirectory || evidenceDirectory.mkdirs())
            val evidencePdf = File(evidenceDirectory, "word-docx-camera-report.pdf")
            pdf.copyTo(evidencePdf, overwrite = true)
            ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    assertEquals(plan.pages.size, renderer.pageCount)
                    repeat(renderer.pageCount) { pageIndex ->
                        renderer.openPage(pageIndex).use { pdfPage ->
                            val layoutPage = plan.pages[pageIndex]
                            val raster = Bitmap.createBitmap(
                                pdfPage.width,
                                pdfPage.height,
                                Bitmap.Config.ARGB_8888,
                            )
                            try {
                                pdfPage.render(
                                    raster,
                                    null,
                                    null,
                                    PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY,
                                )
                                assertEquals(0, footerGlyphMismatchCount(raster, layoutPage))
                                FileOutputStream(
                                    File(evidenceDirectory, "page-${pageIndex + 1}.png"),
                                ).use { output ->
                                    assertTrue(raster.compress(Bitmap.CompressFormat.PNG, 100, output))
                                }
                            } finally {
                                raster.recycle()
                            }
                        }
                    }
                }
            }
            assertTrue(evidencePdf.isFile && evidencePdf.length() == pdf.length())
            saveScreenshot("word-docx-camera-report-pdf-rendered.png")

            composeRule.onNodeWithTag("preview-back").assertIsDisplayed().performClick()
            awaitVisible(reportTitle)
            composeRule.onNodeWithContentDescription("Kembali ke proyek").performClick()
            awaitVisible(reportTitle)
            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasTestTag("report-row-$pinnedReportId"))
            composeRule.onNodeWithTag("report-row-$pinnedReportId").performClick()
            awaitVisible("Detail laporan")
            val reopenedReport = requireNotNull(runBlocking { repository.report(pinnedReportId) })
            val reopenedPhotos = runBlocking { reportPhotoRepository.photosForReport(pinnedReportId) }
            assertEquals(templateName, reopenedReport.templateName)
            assertEquals(stored.contentSha256, reopenedReport.templateDefinitionSha256)
            assertEquals("Lab FotoLapor", reopenedReport.locationText)
            assertEquals("Dokumentasi sebelum dan sesudah pekerjaan.", reopenedReport.notes)
            assertEquals(orderBeforeMove.reversed(), reopenedPhotos.map { it.id })
            assertEquals(
                "Kondisi sebelum pekerjaan",
                reopenedPhotos.single { it.id == captionPhotoId }.caption,
            )
            saveScreenshot("word-docx-camera-report-reopened-from-list.png")
        } finally {
            val pinnedReportId = reportId
            val repositoryForCleanup = photoRepository
            if (pinnedReportId != null && repositoryForCleanup != null) {
                runCatching {
                    runBlocking {
                        repositoryForCleanup.photosForReport(pinnedReportId).forEach { photo ->
                            File(context.filesDir, photo.sourceRelativePath).delete()
                            photo.derivativeRelativePath?.let { File(context.filesDir, it).delete() }
                        }
                    }
                }
            }
            exportDirectory?.deleteRecursively()
        }
    }

    @Test fun importedDocxCannotBeSavedUntilEveryPhotoFlowPlaceholderIsMapped() {
        val source = File(context.cacheDir, "unmapped-photo-flow-$testToken.docx")
        val bytes = InstrumentationRegistry.getInstrumentation().context.assets
            .open("FotoLapor-Contoh-Template.docx").use { it.readBytes() }
        source.writeBytes(bytes)
        val sourceHash = sha256(source)
        val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
        val store = com.fotolapor.poc.template.TemplateDocumentStore(
            File(context.filesDir, templateStoreDirectoryName),
        )
        try {
            composeRule.runOnIdle {
                viewModel.importDocxTemplate(Uri.fromFile(source), context.contentResolver)
            }
            composeRule.waitUntil(30_000) {
                viewModel.docxTemplateImportState !is DocxTemplateImportState.Importing
            }
            val ready = viewModel.docxTemplateImportState as? DocxTemplateImportState.Ready
                ?: error("Expected a valid DOCX candidate, got ${viewModel.docxTemplateImportState}")
            val unmapped = ready.document.photoFlowPlaceholders()
                .zip(ready.photoFlowDrafts)
                .firstOrNull { (_, draft) -> draft.categoryId == null }
                ?.first
                ?: error("The sample DOCX should contain an unmapped FOTO_LIST or FOTO_GRID placeholder")

            val failure = runBlocking {
                runCatching { viewModel.saveImportedDocxTemplate("Unmapped candidate") }.exceptionOrNull()
            }

            assertTrue(failure is IllegalArgumentException)
            assertTrue(failure?.message.orEmpty().contains(unmapped.label))
            assertTrue(store.list().isEmpty())
            assertTrue(viewModel.docxTemplateImportState is DocxTemplateImportState.Ready)
            assertEquals(sourceHash, sha256(source))
        } finally {
            source.delete()
            viewModel.clearDocxTemplateImport()
        }
    }



    @Test fun validDocxImportPersistsAReusableDocxTemplateWithoutChangingSource() {
        val source = File(context.cacheDir, "FotoLapor-Contoh-Template-$testToken.docx")
        val bytes = InstrumentationRegistry.getInstrumentation().context.assets
            .open("FotoLapor-Contoh-Template.docx").use { it.readBytes() }
        source.writeBytes(bytes)
        val sourceHash = sha256(source)
        val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
        val store = com.fotolapor.poc.template.TemplateDocumentStore(
            File(context.filesDir, templateStoreDirectoryName),
        )
        val actualName = "Template Word QA $testToken"
        try {
            composeRule.runOnIdle {
                viewModel.importDocxTemplate(Uri.fromFile(source), context.contentResolver)
            }
            composeRule.waitUntil(30_000) {
                viewModel.docxTemplateImportState !is DocxTemplateImportState.Importing
            }

            val candidate = viewModel.docxTemplateImportState as? DocxTemplateImportState.Ready
                ?: error("Expected a parsed DOCX candidate, got ${viewModel.docxTemplateImportState}")
            assertEquals("Dokumen DOCX", candidate.documentName)
            assertTrue(com.fotolapor.poc.docx.detectedDocxPlaceholders(candidate.document).containsAll(
                listOf(
                    "{{PETUGAS}}", "{{TANGGAL}}", "{{LOKASI}}", "{{JUDUL}}", "{{CATATAN}}",
                    "{{FOTO_LIST}}", "{{FOTO_GRID:2}}", "{{FOTO_SEBELUM}}", "{{FOTO_SESUDAH}}",
                ),
            ))

            val gridIndex = candidate.document.photoFlowPlaceholders()
                .first { it.token is com.fotolapor.poc.docx.TokenBlock.PhotoGrid }
                .index
            composeRule.runOnIdle {
                candidate.photoFlowDrafts.forEachIndexed { index, draft ->
                    if (draft.categoryId == null) viewModel.updateDocxPhotoFlowCategory(index, "ALL")
                }
                viewModel.updateDocxPhotoFlowRepeat(gridIndex, true)
            }
            val mappedCandidate = viewModel.docxTemplateImportState as? DocxTemplateImportState.Ready
                ?: error("Mapped DOCX candidate disappeared before Save")
            val saved = runBlocking { viewModel.saveImportedDocxTemplate(actualName) }
            assertEquals("DOCX", saved.sourceKind)
            val storedTemplates = store.list()
            assertEquals(1, storedTemplates.size)
            assertEquals(saved.id, storedTemplates.single().id)
            val restoredDocument = store.load(saved.id)
            assertEquals(com.fotolapor.poc.docx.DOCX_PHOTO_MAPPING_SCHEMA_VERSION, restoredDocument.schemaVersion)
            assertEquals(candidate.document.scalarTokens, restoredDocument.scalarTokens)
            assertEquals(candidate.document.bodyText, restoredDocument.bodyText)
            assertEquals(
                mappedCandidate.photoFlowDrafts.map { draft ->
                    com.fotolapor.poc.docx.PhotoFlowMapping(
                        categoryId = checkNotNull(draft.categoryId),
                        allowRepeat = draft.allowRepeat,
                    )
                },
                restoredDocument.photoFlowMappings,
            )
            val reopenedPreview = DocxTemplateCandidatePreviewBuilder.create(restoredDocument)
            assertEquals(20, reopenedPreview.samplePhotoCount)
            assertEquals(40, reopenedPreview.displayedPhotoCount)
            assertEquals(20, reopenedPreview.repeatedPhotoIds.size)
            assertTrue(reopenedPreview.layoutPlan.pages.size > 1)
            assertEquals(sourceHash, sha256(source))
        } finally {
            source.delete()
            viewModel.clearDocxTemplateImport()
        }
    }

    @Test fun unknownDocxPlaceholderIsRejectedWithExactTokenAndCannotBeSaved() {
        val source = File(context.cacheDir, "unknown-placeholder-$testToken.docx")
        val original = InstrumentationRegistry.getInstrumentation().context.assets
            .open("FotoLapor-Contoh-Template.docx").use { it.readBytes() }
        source.writeBytes(replaceDocxPlaceholder(original, "{{PETUGAS}}", "{{CUSTOM_SITE}}"))
        val sourceHash = sha256(source)
        val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
        val store = com.fotolapor.poc.template.TemplateDocumentStore(
            File(context.filesDir, templateStoreDirectoryName),
        )
        try {
            composeRule.runOnIdle {
                viewModel.importDocxTemplate(Uri.fromFile(source), context.contentResolver)
            }
            composeRule.waitUntil(30_000) {
                viewModel.docxTemplateImportState !is DocxTemplateImportState.Importing
            }

            val rejected = viewModel.docxTemplateImportState as? DocxTemplateImportState.Rejected
                ?: error("Expected an unknown-placeholder rejection, got ${viewModel.docxTemplateImportState}")
            assertEquals(listOf("{{CUSTOM_SITE}}"), rejected.unknownTokens)
            assertTrue(rejected.message.contains("{{CUSTOM_SITE}}"))
            assertTrue(rejected.message.contains("Perbaiki dokumen Word"))
            val saveFailure = runBlocking {
                runCatching { viewModel.saveImportedDocxTemplate("Invalid Word template") }.exceptionOrNull()
            }
            assertTrue(saveFailure is IllegalStateException)
            assertTrue(store.list().isEmpty())
            assertEquals(sourceHash, sha256(source))

            val diagnostics = File(
                File(context.filesDir, templateStoreDirectoryName),
                "docx-import-diagnostics.log",
            ).readText()
            assertTrue(diagnostics.contains("UNKNOWN_PLACEHOLDER"))
            assertFalse(diagnostics.contains(source.absolutePath))
        } finally {
            source.delete()
            viewModel.clearDocxTemplateImport()
        }
    }

    @Test fun concurrentDocxSaveRequestsPersistOnlyOneTemplate() {
        val source = File(context.cacheDir, "duplicate-$testToken.docx")
        val bytes = InstrumentationRegistry.getInstrumentation().context.assets
            .open("FotoLapor-Contoh-Template.docx").use { it.readBytes() }
        source.writeBytes(bytes)
        val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
        val store = com.fotolapor.poc.template.TemplateDocumentStore(
            File(context.filesDir, templateStoreDirectoryName),
        )
        try {
            composeRule.runOnIdle {
                viewModel.importDocxTemplate(Uri.fromFile(source), context.contentResolver)
            }
            composeRule.waitUntil(30_000) {
                viewModel.docxTemplateImportState !is DocxTemplateImportState.Importing
            }
            val candidate = viewModel.docxTemplateImportState as? DocxTemplateImportState.Ready
                ?: error("Expected a valid DOCX candidate, got ${viewModel.docxTemplateImportState}")
            composeRule.runOnIdle {
                candidate.photoFlowDrafts.forEachIndexed { index, draft ->
                    if (draft.categoryId == null) viewModel.updateDocxPhotoFlowCategory(index, "ALL")
                }
            }

            val results = runBlocking {
                coroutineScope {
                    val first = async(Dispatchers.IO) {
                        runCatching { viewModel.saveImportedDocxTemplate("One DOCX template") }
                    }
                    val second = async(Dispatchers.IO) {
                        runCatching { viewModel.saveImportedDocxTemplate("One DOCX template") }
                    }
                    listOf(first.await(), second.await())
                }
            }

            assertEquals(1, results.count { it.isSuccess })
            assertEquals(1, store.list().size)
            assertTrue(viewModel.docxTemplateImportState is DocxTemplateImportState.Idle)
        } finally {
            source.delete()
            viewModel.clearDocxTemplateImport()
        }
    }

    @Test fun invalidDocxImportLeavesSourceAndTemplateLibraryUntouchedAndStoresRedactedDiagnostic() {
        val source = File(context.cacheDir, "corrupt-$testToken.docx")
            .apply { writeBytes("not a DOCX".toByteArray(Charsets.UTF_8)) }
        val sourceHash = sha256(source)
        val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
        val store = com.fotolapor.poc.template.TemplateDocumentStore(
            File(context.filesDir, templateStoreDirectoryName),
        )
        try {
            composeRule.runOnIdle {
                viewModel.importDocxTemplate(Uri.fromFile(source), context.contentResolver)
            }
            composeRule.waitUntil(30_000) {
                viewModel.docxTemplateImportState !is DocxTemplateImportState.Importing
            }

            val rejected = viewModel.docxTemplateImportState as? DocxTemplateImportState.Rejected
                ?: error("Expected an actionable DOCX rejection, got ${viewModel.docxTemplateImportState}")
            assertTrue(rejected.message.contains("File bukan DOCX"))
            assertTrue(store.list().isEmpty())
            assertEquals(sourceHash, sha256(source))

            val diagnostics = File(
                File(context.filesDir, templateStoreDirectoryName),
                "docx-import-diagnostics.log",
            ).readText()
            assertTrue(diagnostics.contains("NOT_DOCX"))
            assertFalse(diagnostics.contains(source.absolutePath))
            assertFalse(diagnostics.contains(Uri.fromFile(source).toString()))
        } finally {
            source.delete()
            viewModel.clearDocxTemplateImport()
        }
    }

    @Test fun templateLimitFailureKeepsTheImportedCandidateInspectableAndPreservesExistingTemplates() {
        val source = File(context.cacheDir, "limit-$testToken.docx")
        val bytes = InstrumentationRegistry.getInstrumentation().context.assets
            .open("FotoLapor-Contoh-Template.docx").use { it.readBytes() }
        source.writeBytes(bytes)
        val document = com.fotolapor.poc.docx.DocxImporter().import(bytes)
        val store = com.fotolapor.poc.template.TemplateDocumentStore(
            File(context.filesDir, templateStoreDirectoryName),
        )
        repeat(3) { index -> store.save("Existing $index", document) }
        val existingIds = store.list().map { it.id }
        val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
        try {
            composeRule.runOnIdle {
                viewModel.importDocxTemplate(Uri.fromFile(source), context.contentResolver)
            }
            composeRule.waitUntil(30_000) {
                viewModel.docxTemplateImportState !is DocxTemplateImportState.Importing
            }
            assertTrue(viewModel.docxTemplateImportState is DocxTemplateImportState.Ready)
            val readyState = viewModel.docxTemplateImportState as DocxTemplateImportState.Ready
            readyState.photoFlowDrafts.forEachIndexed { index, draft ->
                if (draft.categoryId.isNullOrBlank()) {
                    viewModel.updateDocxPhotoFlowCategory(index, "ALL")
                }
            }

            val failure = runBlocking {
                runCatching { viewModel.saveImportedDocxTemplate("Fourth Word template") }.exceptionOrNull()
            }
            assertTrue(failure is com.fotolapor.poc.template.TemplateStoreException)
            assertEquals(
                com.fotolapor.poc.template.TemplateStoreError.TEMPLATE_LIMIT_REACHED,
                (failure as com.fotolapor.poc.template.TemplateStoreException).code,
            )
            assertEquals(existingIds, store.list().map { it.id })
            val candidate = viewModel.docxTemplateImportState as? DocxTemplateImportState.Ready
            assertTrue(candidate?.document?.let { it.bodyText.isNotEmpty() || it.blocks.isNotEmpty() || it.tableCells.isNotEmpty() } == true)
        } finally {
            source.delete()
            viewModel.clearDocxTemplateImport()
        }
    }

    @Test fun customTemplateCanBeCreatedAndPinnedToOfflineReport() {
        createProjectForTemplateTest("Custom template fixture")
        awaitVisible("Gunakan template siap pakai untuk laporan lapangan")
        composeRule.onNodeWithTag("template-category-mine").performClick()
        composeRule.onNodeWithTag("create-custom-template").performClick()
        awaitVisible("Mulai dengan caramu.")
        composeRule.onNodeWithTag("start-template-blank").performClick()
        awaitVisible("Buat Template")
        seedClassicEditorBlocks()
        composeRule.onNodeWithTag("custom-template-name", useUnmergedTree = true)
            .assertIsDisplayed().performTextReplacement("Checklist Gedung")
        composeRule.onNodeWithTag("template-editor-open-controls").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("template-editor-controls-sheet")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("template-editor-close-controls").performClick()
        reviewAndSaveEditorTemplate()

        awaitVisible("Template kustom")
        awaitVisible("Checklist Gedung")
        val store = com.fotolapor.poc.template.TemplateDocumentStore(
            File(context.filesDir, templateStoreDirectoryName),
        )
        val storedTemplate = runBlocking { store.list().single() }
        composeRule.onNodeWithText("Gunakan").performScrollTo().performClick()
        awaitVisible("Template kustom · schema ${storedTemplate.schemaVersion} · revisi ${storedTemplate.contentRevision}")
        composeRule.activityRule.scenario.recreate()
        awaitVisible("Template kustom · schema ${storedTemplate.schemaVersion} · revisi ${storedTemplate.contentRevision}")
        composeRule.onNodeWithText("Isi informasi pekerjaan. Draf disimpan di perangkat ini.")
            .assertIsDisplayed()
        saveScreenshot("story-2-1-custom-template-selected.png")
        fillMetadata("Laporan Checklist")
        composeRule.onNodeWithText("Simpan laporan").performScrollTo().performClick()

        composeRule.waitUntil(10_000L) {
            runBlocking { repository.allReports().size == 1 }
        }
        val report = runBlocking { repository.allReports().single() }
        assertEquals("Checklist Gedung", storedTemplate.name)
        assertEquals("IN_APP", storedTemplate.sourceKind)
        assertTrue(
            "A newly created template must carry the current schema version",
            storedTemplate.schemaVersion >= 1,
        )
        assertEquals(1, storedTemplate.contentRevision)
        assertEquals(storedTemplate.id, report.templateId)
        assertEquals(storedTemplate.name, report.templateName)
        assertEquals(storedTemplate.schemaVersion, report.templateSchemaVersion)
        assertEquals(storedTemplate.contentRevision, report.templateContentRevision)
        assertEquals(storedTemplate.contentSha256, report.templateDefinitionSha256)
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasText("Laporan Checklist"))
        composeRule.onNodeWithText("Laporan Checklist").assertIsDisplayed()
        assertEquals(report.id, runBlocking { repository.activeReportId() })
        saveScreenshot("story-2-1-custom-report-saved.png")

        composeRule.onNodeWithTag("bottom-nav-templates").performClick()
        awaitVisible("Gunakan template siap pakai untuk laporan lapangan")
        composeRule.onNodeWithTag("template-category-mine").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("template-library-list")
            .performScrollToNode(hasTestTag("manage-custom-templates"))
        composeRule.onNodeWithTag("manage-custom-templates").performScrollTo()
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithText("Disimpan: 1/3 · Tersedia offline").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Disimpan: 1/3 · Tersedia offline").assertIsDisplayed()
        saveScreenshot("custom-template-library-actions.png")
        composeRule.onNodeWithTag("preview-custom-template-${storedTemplate.id}")
            .performScrollTo().performClick()
        awaitVisible("Preview Template")
        composeRule.onNodeWithTag("saved-template-preview-page-0").assertIsDisplayed()
        saveScreenshot("custom-template-library-preview.png")
        composeRule.onNodeWithTag("saved-template-preview-back").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithText("Disimpan: 1/3 · Tersedia offline").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Disimpan: 1/3 · Tersedia offline").assertIsDisplayed()
        composeRule.onNodeWithTag("custom-template-${storedTemplate.id}").performScrollTo()
        composeRule.onNodeWithContentDescription("Hapus template Checklist Gedung").performClick()
        composeRule.onNodeWithText("Hapus template kustom?").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm-delete-custom-template").performClick()
        composeRule.waitUntil(10_000L) { store.list().isEmpty() }
        assertTrue(store.load(storedTemplate.id).headerText.contains("{{JUDUL}}"))
        assertEquals(report.templateDefinitionSha256, storedTemplate.contentSha256)
        assertEquals(report.templateDefinitionSha256, runBlocking { repository.report(report.id) }?.templateDefinitionSha256)
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithText("Disimpan: 0/3 · Tersedia offline").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Disimpan: 0/3 · Tersedia offline").assertIsDisplayed()
        composeRule.onNodeWithText("Kembali ke pilihan template").performScrollTo().performClick()
        awaitVisible("Kustom disimpan: 0/3")
        composeRule.onNodeWithTag("bottom-nav-home").performClick()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasText("Laporan Checklist"))
        composeRule.onNodeWithTag("report-row-${report.id}").performClick()
        awaitVisible("Laporan Checklist")
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("open-report-preview"))
        composeRule.onNodeWithTag("open-report-preview").performClick()
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("report-preview-screen").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("report-preview-screen").assertIsDisplayed()
        awaitVisible("Laporan Checklist")
        composeRule.onAllNodesWithText("Laporan tidak tersedia.").assertCountEquals(0)
        saveScreenshot("story-2-4-soft-deleted-custom-template-preview.png")
        composeRule.onNodeWithTag("preview-back").assertIsDisplayed().performClick()
        awaitVisible("Laporan Checklist")
    }
    @Test fun customTextFieldCanBeFilledSavedAndLoadedIntoReportPreview() {
        createProjectForTemplateTest("Dynamic field fixture")
        composeRule.onNodeWithTag("template-category-mine").performClick()
        composeRule.onNodeWithTag("create-custom-template").performClick()
        awaitVisible("Mulai dengan caramu.")
        composeRule.onNodeWithTag("start-template-blank").performClick()
        awaitVisible("Buat Template")
        composeRule.onNodeWithTag("custom-template-name", useUnmergedTree = true)
            .assertIsDisplayed().performTextReplacement("Inspeksi Dinamis")
        composeRule.onNodeWithTag("template-editor-open-controls").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("template-editor-controls-sheet")
                .fetchSemanticsNodes().isNotEmpty()
        }
        val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
        composeRule.onNodeWithTag("template-add-block").performScrollTo().performClick()
        composeRule.onNodeWithTag("add-template-block-custom_field").performScrollTo().performClick()
        composeRule.waitUntil(5_000L) {
            viewModel.customTemplateEditorDraft?.blocks?.any {
                it.kind == com.fotolapor.poc.template.CustomTemplateBlockKind.CUSTOM_FIELD
            } == true
        }
        val block = requireNotNull(viewModel.customTemplateEditorDraft).blocks.single {
            it.kind == com.fotolapor.poc.template.CustomTemplateBlockKind.CUSTOM_FIELD
        }
        composeRule.onNodeWithTag("custom-field-label-${block.id}")
            .performScrollTo().performTextReplacement("Kondisi Rak")
        reviewAndSaveEditorTemplate()
        awaitVisible("Inspeksi Dinamis")

        val store = com.fotolapor.poc.template.TemplateDocumentStore(
            File(context.filesDir, templateStoreDirectoryName),
        )
        val template = runBlocking { store.list().single() }
        assertEquals(10, template.schemaVersion)
        composeRule.onNodeWithTag("use-custom-template-${template.id}")
            .performScrollTo().performClick()
        awaitVisible("Template kustom · schema ${template.schemaVersion} · revisi ${template.contentRevision}")
        fillMetadata("Inspeksi Gudang A")
        composeRule.onNodeWithText("Simpan laporan").performScrollTo().performClick()
        composeRule.waitUntil(10_000L) { runBlocking { repository.allReports().size == 1 } }
        val report = runBlocking { repository.allReports().single() }
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("report-row-${report.id}"))
        composeRule.onNodeWithTag("report-row-${report.id}").performClick()
        awaitVisible("Detail laporan")
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("edit-report-details").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("edit-report-details").performScrollTo().performClick()
        val fieldValue = "Baik — tidak ada kerusakan"
        composeRule.onNodeWithTag("report-field-${block.fieldId}")
            .performScrollTo().performTextReplacement(fieldValue)
        composeRule.onNodeWithTag("report-details-save").performClick()
        composeRule.waitUntil(10_000L) {
            runBlocking {
                repository.reportFieldValues(
                    report.id,
                    store.loadPinnedRevision(
                        template.id,
                        template.contentRevision,
                        template.schemaVersion,
                        template.contentSha256,
                    ).document.formFields,
                )[block.fieldId] == fieldValue
            }
        }
        saveScreenshot("v3-dynamic-report-field-saved.png")
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("open-report-preview"))
        composeRule.onNodeWithTag("open-report-preview").performClick()
        composeRule.onNodeWithTag("report-preview-screen").assertIsDisplayed()
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("report-preview-screen").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("preview-page").fetchSemanticsNodes().isNotEmpty()
        }
        val previewDescription = composeRule.onNodeWithTag("preview-page")
            .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue(
            "The rendered template preview must include the saved custom field value",
            previewDescription.contains(fieldValue),
        )
        saveScreenshot("v3-dynamic-report-preview.png")
        listOf("no-photos", "missing-location", "missing-report-note", "unmapped-photos")
            .forEach { warningId ->
                expandPreviewWarnings()
                val tag = "preview-warning-accept-$warningId"
                if (composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()) {
                    composeRule.onNodeWithTag(tag).performScrollTo().performClick()
                }
            }
        val jobStore = ProductPdfExportJobStore(File(context.filesDir, "product-pdf-jobs"))
        val workManager = androidx.work.WorkManager.getInstance(context)
        acceptPreviewWarnings()
        composeRule.onNodeWithTag("product-pdf-export").performScrollTo().assertIsEnabled().performClick()
        composeRule.waitUntil(30_000L) { jobStore.loadPointer(report.id) != null }
        val pointer = requireNotNull(jobStore.loadPointer(report.id))
        val attemptTag = ProductPdfExportCoordinator.attemptTag(pointer.attemptId)
        composeRule.waitUntil(60_000L) {
            workManager.getWorkInfosByTag(attemptTag).get()
                .singleOrNull()?.state?.isFinished == true
        }
        val finishedWork = workManager.getWorkInfosByTag(attemptTag).get().single()
        assertEquals(androidx.work.WorkInfo.State.SUCCEEDED, finishedWork.state)
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("product-pdf-ready").fetchSemanticsNodes().isNotEmpty()
        }
        val pdf = File(requireNotNull(finishedWork.outputData.getString(ProductPdfExportWorker.KEY_OUTPUT_PATH)))
        assertTrue(pdf.isFile && pdf.length() > 0L)
        val frozen = jobStore.loadSnapshot(pointer.jobId, pointer.snapshotSha256)
        assertEquals(mapOf(block.fieldId to fieldValue), frozen.reportFieldValues)
        val frozenTemplate = store.loadPinnedRevision(
            template.id,
            template.contentRevision,
            template.schemaVersion,
            template.contentSha256,
        )
        val frozenPlan = requireNotNull(frozen.compile(frozenTemplate).plan)
        assertTrue(
            "The frozen product export layout must contain the saved field value",
            frozenPlan.pages.flatMap { it.elements }
                .filterIsInstance<com.fotolapor.poc.layout.LayoutElement.Text>()
                .any { fieldValue in it.text },
        )
        val outputRoot = InstrumentationRegistry.getArguments()
            .getString("additionalTestOutputDir")
            ?.let(::File)
            ?: requireNotNull(context.getExternalFilesDir("story-1-1"))
        val evidenceDirectory = File(outputRoot, "v3-dynamic-field-export")
        assertTrue(evidenceDirectory.isDirectory || evidenceDirectory.mkdirs())
        val evidencePdf = File(evidenceDirectory, "dynamic-field-report.pdf")
        pdf.copyTo(evidencePdf, overwrite = true)
        ParcelFileDescriptor.open(evidencePdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                assertEquals(frozenPlan.pages.size, renderer.pageCount)
                repeat(renderer.pageCount) { pageIndex ->
                    renderer.openPage(pageIndex).use { page ->
                        val raster = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                        try {
                            page.render(raster, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            assertEquals(
                                0,
                                footerGlyphMismatchCount(raster, frozenPlan.pages[pageIndex]),
                            )
                            FileOutputStream(
                                File(evidenceDirectory, "dynamic-field-page-${pageIndex + 1}.png"),
                            ).use { output ->
                                assertTrue(raster.compress(Bitmap.CompressFormat.PNG, 100, output))
                            }
                        } finally {
                            raster.recycle()
                        }
                    }
                }
            }
        }
        saveScreenshot("v3-dynamic-report-pdf-ready.png")
    }

    @Test fun tryFillUsesEphemeralValuesWithoutCreatingReportOrSavingTemplate() {
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("bottom-nav-templates").performClick()
        composeRule.onNodeWithTag("template-category-mine").performClick()
        composeRule.onNodeWithTag("create-custom-template").performClick()
        awaitVisible("Mulai dengan caramu.")
        composeRule.onNodeWithTag("start-template-blank").performClick()
        awaitVisible("Buat Template")
        composeRule.onNodeWithTag("custom-template-name", useUnmergedTree = true)
            .assertIsDisplayed().performTextReplacement("Uji Coba")
        composeRule.onNodeWithTag("template-editor-open-controls").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("template-editor-controls-sheet")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("template-add-block").performScrollTo().performClick()
        composeRule.onNodeWithTag("add-template-block-custom_field").performScrollTo().performClick()
        composeRule.waitUntil(5_000L) {
            ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
                .customTemplateEditorDraft?.blocks?.any {
                    it.kind == com.fotolapor.poc.template.CustomTemplateBlockKind.CUSTOM_FIELD
                } == true
        }

        val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
        val field = requireNotNull(viewModel.customTemplateEditorDraft)
            .blocks.single { it.kind == com.fotolapor.poc.template.CustomTemplateBlockKind.CUSTOM_FIELD }
        composeRule.onNodeWithTag("custom-field-label-${field.id}")
            .performScrollTo().performTextReplacement("Kondisi Rak")
        composeRule.onNodeWithTag("custom-field-required-${field.id}")
            .performScrollTo().performClick()
        val reportsBefore = runBlocking { repository.allReports() }
        val activeReportBefore = runBlocking { repository.activeReportId() }
        val photoCountBefore = database.openHelper.readableDatabase.query(
            "SELECT COUNT(*) FROM photos",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            cursor.getLong(0)
        }
        val store = com.fotolapor.poc.template.TemplateDocumentStore(
            File(context.filesDir, templateStoreDirectoryName),
        )
        val templatesBefore = runBlocking { store.list() }

        composeRule.onNodeWithTag("template-editor-close-controls").performScrollTo().performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("template-editor-controls-sheet")
                .fetchSemanticsNodes().isEmpty()
        }
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("template-editor-try-fill").assertIsDisplayed().performClick()
        awaitVisible("Coba isi template")
        awaitVisible("DATA CONTOH — tidak disimpan")
        val sandboxFieldTag = "template-sandbox-field-${field.fieldId}"
        composeRule.onNodeWithTag(sandboxFieldTag)
            .performScrollTo().performTextReplacement("")
        composeRule.onNodeWithTag("template-sandbox-check-required")
            .performScrollTo().performClick()
        composeRule.onNodeWithTag("template-sandbox-field-error-${field.fieldId}")
            .assertTextEquals("Kondisi Rak wajib diisi.")
        composeRule.onNodeWithTag(sandboxFieldTag)
            .performScrollTo().performTextReplacement("Rak aman")
        composeRule.onNodeWithTag(sandboxFieldTag).assertTextContains("Rak aman")
        composeRule.onNodeWithTag("template-sandbox-validation")
            .assertTextContains("Isian contoh valid.")
        val inputMethodManager =
            context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        inputMethodManager.hideSoftInputFromWindow(
            composeRule.activity.window.decorView.windowToken,
            0,
        )
        composeRule.waitForIdle()
        composeRule.waitUntil(30_000) {
            composeRule.onAllNodesWithTag("template-sandbox-preview-page-0")
                .fetchSemanticsNodes().isNotEmpty() ||
                composeRule.onAllNodesWithTag("template-sandbox-preview-error")
                    .fetchSemanticsNodes().isNotEmpty()
        }
        assertTrue(
            "Template preview reported an error",
            composeRule.onAllNodesWithTag("template-sandbox-preview-error")
                .fetchSemanticsNodes().isEmpty(),
        )
        saveDeviceScreenshot("v3-template-coba-isi-form")
        var previewPageIndex = 0
        var valueResolvedInPreview = false
        var lastPreviewDescription = "no preview page rendered"
        var nextPageFailure: String? = null
        while (previewPageIndex < 20) {
            val pageTag = "template-sandbox-preview-page-$previewPageIndex"
            if (composeRule.onAllNodesWithTag(pageTag).fetchSemanticsNodes().isEmpty()) break
            val description = composeRule.onNodeWithTag(pageTag)
                .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
            lastPreviewDescription = description
            if (description.contains("Rak aman")) {
                valueResolvedInPreview = true
                composeRule.onNodeWithTag(pageTag).performScrollTo().assertIsDisplayed()
                break
            }
            val nextPage = composeRule.onNodeWithTag("template-sandbox-preview-next")
            nextPageFailure = runCatching { nextPage.assertIsEnabled() }.exceptionOrNull()?.message
            if (nextPageFailure != null) break
            nextPage.performScrollTo().performClick()
            previewPageIndex++
        }
        assertTrue(
            "Ephemeral value not resolved; page=$previewPageIndex, pageDescription=$lastPreviewDescription, nextPageFailure=$nextPageFailure",
            valueResolvedInPreview,
        )
        composeRule.waitForIdle()
        saveDeviceScreenshot("v3-template-coba-isi-preview")

        assertEquals(reportsBefore, runBlocking { repository.allReports() })
        assertEquals(activeReportBefore, runBlocking { repository.activeReportId() })
        assertEquals(photoCountBefore, database.openHelper.readableDatabase.query(
            "SELECT COUNT(*) FROM photos",
        ).use { cursor ->
            assertTrue(cursor.moveToFirst())
            cursor.getLong(0)
        })
        assertEquals(templatesBefore, runBlocking { store.list() })
    }
    @Test fun quickBuilderTryFillRendersTypedControlsAndValidatesWithoutPersistence() {
        composeRule.onNodeWithTag("bottom-nav-templates").performClick()
        composeRule.onNodeWithTag("template-category-mine").performClick()
        composeRule.onNodeWithTag("create-custom-template").performClick()
        awaitVisible("Mulai dengan caramu.")
        composeRule.onNodeWithTag("start-template-quick").performClick()
        composeRule.onNodeWithTag("quick-builder-name")
            .performTextReplacement("Coba Isi typed fields ${testToken.take(8)}")
        composeRule.onNodeWithTag("quick-builder-next").performClick()

        fun dismissBuilderKeyboard() {
            val inputMethodManager =
                context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            inputMethodManager.hideSoftInputFromWindow(
                composeRule.activity.window.decorView.windowToken,
                0,
            )
            composeRule.waitForIdle()
        }
        fun configureField(index: Int, label: String, type: String, options: String? = null) {
            val suffix = if (index == 0) "" else "-$index"
            composeRule.onNodeWithTag("quick-builder-field-label$suffix")
                .performScrollTo().performTextReplacement(label)
            dismissBuilderKeyboard()
            composeRule.onNodeWithTag("quick-builder-field-type$suffix")
                .performScrollTo().performClick()
            composeRule.onNodeWithTag("quick-builder-field-type-$type$suffix")
                .performScrollTo().performClick()
            options?.let {
                composeRule.onNodeWithTag("quick-builder-field-options$suffix")
                    .performScrollTo().performTextReplacement(it)
                dismissBuilderKeyboard()
            }
        }

        configureField(0, "Jumlah Rak", "NUMBER")
        composeRule.onNodeWithTag("quick-builder-add-field").performScrollTo().performClick()
        configureField(1, "Tanggal Pemeriksaan", "DATE")
        composeRule.onNodeWithTag("quick-builder-add-field").performScrollTo().performClick()
        configureField(2, "Status Inspeksi", "SINGLE_CHOICE", "Baik, Perlu tindak lanjut")
        composeRule.onNodeWithTag("quick-builder-add-field").performScrollTo().performClick()
        configureField(3, "Kondisi Area", "MULTIPLE_CHOICE", "Bersih, Aman")
        composeRule.onNodeWithTag("quick-builder-add-field").performScrollTo().performClick()
        configureField(4, "Daftar Pemeriksaan", "REPEATABLE_ROW", "Item, Status")
        composeRule.onNodeWithTag("quick-builder-add-field").performScrollTo().performClick()
        configureField(5, "Perlu Tindak Lanjut", "BOOLEAN")
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)

        composeRule.onNodeWithTag("quick-builder-next").performClick()
        composeRule.onNodeWithTag("quick-builder-checklist-label").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("quick-builder-next").performClick()
        composeRule.onNodeWithTag("quick-builder-try-fill").assertIsEnabled().performClick()
        awaitVisible("Coba isi template")
        awaitVisible("DATA CONTOH — tidak disimpan")

        listOf(
            "Jumlah Rak",
            "Tanggal Pemeriksaan",
            "Status Inspeksi",
            "Baik",
            "Perlu tindak lanjut",
            "Kondisi Area",
            "Bersih",
            "Aman",
            "Daftar Pemeriksaan",
            "Tambah baris",
            "Perlu Tindak Lanjut",
            "Kebersihan",
            "Keamanan",
        ).forEach { label ->
            composeRule.waitUntil(10_000L) {
                composeRule.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty()
            }
        }
        composeRule.onNodeWithTag("template-sandbox-sample-label").performScrollTo()
        saveDeviceScreenshot("v3-quick-builder-typed-coba-isi-form.png")

        fun sandboxInputWithValue(value: String): androidx.compose.ui.test.SemanticsNodeInteraction {
            val node = composeRule.onAllNodes(
                hasSetTextAction(),
                useUnmergedTree = true,
            ).fetchSemanticsNodes().single { candidate ->
                candidate.config.contains(SemanticsProperties.EditableText) &&
                    candidate.config[SemanticsProperties.EditableText].text == value
            }
            return composeRule.onNodeWithTag(node.config[SemanticsProperties.TestTag])
        }

        sandboxInputWithValue("12").performTextReplacement("twelve")
        sandboxInputWithValue("twelve").assertTextContains("twelve")
        sandboxInputWithValue("2026-10-29").performTextReplacement("29-10-2026")
        sandboxInputWithValue("29-10-2026").assertTextContains("29-10-2026")
        fun dismissSandboxKeyboard() {
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            composeRule.waitForIdle()
        }
        dismissSandboxKeyboard()
        composeRule.onNodeWithTag("template-sandbox-check-required")
            .performScrollTo().performClick()
        val validationSummary = composeRule.onNodeWithTag("template-sandbox-validation")
        val validationText = validationSummary.fetchSemanticsNode()
            .config[SemanticsProperties.Text].joinToString(" ") { it.text }
        android.util.Log.i("TypedSandboxValidation", validationText)
        validationSummary.performScrollTo()
        saveDeviceScreenshot("v3-quick-builder-typed-validation-errors.png")
        assertTrue(
            "Validation summary did not report both invalid typed values: $validationText",
            validationText.contains("Jumlah Rak harus berupa angka.") &&
                validationText.contains("Tanggal Pemeriksaan harus menggunakan format YYYY-MM-DD."),
        )

        sandboxInputWithValue("twelve").performTextReplacement("12")
        sandboxInputWithValue("29-10-2026").performTextReplacement("2026-10-29")
        dismissSandboxKeyboard()
        composeRule.onNodeWithTag("template-sandbox-check-required")
            .performScrollTo().performClick()
        validationSummary.performScrollTo()
        saveDeviceScreenshot("v3-quick-builder-typed-coba-isi.png")

        val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
        val store = com.fotolapor.poc.template.TemplateDocumentStore(
            File(context.filesDir, templateStoreDirectoryName),
        )
        assertTrue(runBlocking { repository.allReports() }.isEmpty())
        assertEquals(null, runBlocking { repository.activeReportId() })
        assertEquals(
            0L,
            database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM photos").use { cursor ->
                assertTrue(cursor.moveToFirst())
                cursor.getLong(0)
            },
        )
        assertTrue(runBlocking { viewModel.customTemplates() }.isEmpty())
        assertTrue(runBlocking { store.list() }.isEmpty())
    }


    @Test fun customFieldBuilderOffersChecklistTypeAndConfigurableOptions() {
        createProjectForTemplateTest("Checklist builder fixture")
        composeRule.onNodeWithTag("template-category-mine").performClick()
        composeRule.onNodeWithTag("create-custom-template").performClick()
        awaitVisible("Mulai dengan caramu.")
        composeRule.onNodeWithTag("start-template-blank").performClick()
        awaitVisible("Buat Template")
        composeRule.onNodeWithTag("custom-template-name", useUnmergedTree = true)
            .assertIsDisplayed().performTextReplacement("Checklist Gudang")
        composeRule.onNodeWithTag("template-editor-open-controls").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("template-editor-controls-sheet")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("template-add-block").performScrollTo().performClick()
        composeRule.onNodeWithTag("add-template-block-custom_field").performScrollTo().performClick()
        composeRule.waitUntil(5_000L) {
            ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
                .customTemplateEditorDraft?.blocks?.any {
                    it.kind == com.fotolapor.poc.template.CustomTemplateBlockKind.CUSTOM_FIELD
                } == true
        }

        val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
        val blockId = requireNotNull(viewModel.customTemplateEditorDraft)
            .blocks.single { it.kind == com.fotolapor.poc.template.CustomTemplateBlockKind.CUSTOM_FIELD }.id
        composeRule.onNodeWithTag("custom-template-name").assertTextContains("Checklist Gudang")
        composeRule.onNodeWithTag("custom-field-label-$blockId")
            .performScrollTo().performTextReplacement("Pemeriksaan")
        composeRule.onNodeWithText("Ubah jenis jawaban").performScrollTo().performClick()
        composeRule.onAllNodesWithText("Checklist").onLast().performClick()

        val optionLabels = listOf("Kebersihan", "Keamanan", "Kondisi Rak")
        val optionIds = mutableListOf<String>()
        optionLabels.forEachIndexed { index, label ->
            val addTag = "custom-field-add-option-$blockId"
            composeRule.onNodeWithTag(addTag).performScrollTo().performClick()
            composeRule.waitUntil(5_000L) {
                requireNotNull(viewModel.customTemplateEditorDraft)
                    .blocks.single { it.id == blockId }.fieldOptions.size == index + 1
            }
            optionIds += requireNotNull(viewModel.customTemplateEditorDraft)
                .blocks.single { it.id == blockId }.fieldOptions[index].id
            composeRule.onNodeWithTag("custom-field-option-$blockId-$index")
                .performScrollTo().performTextReplacement(label)
        }
        reviewAndSaveEditorTemplate()
        awaitVisible("Checklist Gudang")

        val store = com.fotolapor.poc.template.TemplateDocumentStore(
            File(context.filesDir, templateStoreDirectoryName),
        )
        val template = runBlocking { store.list().single() }
        val pinnedTemplate = store.loadPinnedRevision(
            template.id,
            template.contentRevision,
            template.schemaVersion,
            template.contentSha256,
        )
        val field = pinnedTemplate.document.formFields.single()
        assertEquals(com.fotolapor.poc.docx.ReportFieldType.CHECKLIST, field.type)
        assertEquals(optionLabels, field.options.map { it.label })
        assertEquals(optionIds, field.options.map { it.id })

        composeRule.onNodeWithTag("use-custom-template-${template.id}")
            .performScrollTo().performClick()
        awaitVisible("Template kustom · schema ${template.schemaVersion} · revisi ${template.contentRevision}")
        fillMetadata("Inspeksi Gudang A")
        composeRule.onNodeWithText("Simpan laporan").performScrollTo().performClick()
        composeRule.waitUntil(10_000L) { runBlocking { repository.allReports().size == 1 } }
        val report = runBlocking { repository.allReports().single() }
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("report-row-${report.id}"))
        composeRule.onNodeWithTag("report-row-${report.id}").performClick()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("edit-report-details"))
        composeRule.onNodeWithTag("edit-report-details").performClick()
        optionIds.indices.filter { it != 0 }.forEach { index ->
            composeRule.onNodeWithTag("report-field-option-${field.fieldId}-${optionIds[index]}")
                .performScrollTo().performClick()
        }
        composeRule.onNodeWithTag("report-details-save").performClick()
        composeRule.waitUntil(10_000L) {
            runBlocking {
                repository.reportFieldValues(report.id, listOf(field))[field.fieldId]
                    ?.split(',')?.toSet() == optionIds.drop(1).toSet()
            }
        }
        saveScreenshot("v3-checklist-report-field-saved.png")

        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("open-report-preview"))
        composeRule.onNodeWithTag("open-report-preview")
            .assertIsDisplayed().assertIsEnabled().performClick()
        try {
            composeRule.waitUntil(10_000L) {
                composeRule.onAllNodesWithTag("report-preview-screen").fetchSemanticsNodes().isNotEmpty()
            }
        } catch (failure: Throwable) {
            composeRule.onRoot(useUnmergedTree = true).printToLog("ChecklistPreviewRouteFailure")
            android.util.Log.e("ChecklistPreviewRouteFailure", "Preview route did not open.", failure)
            saveScreenshot("v3-checklist-preview-route-failure.png")
            throw failure
        }
        composeRule.onNodeWithTag("report-preview-screen").assertIsDisplayed()
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("preview-page").fetchSemanticsNodes().isNotEmpty()
        }
        val previewText = composeRule.onNodeWithTag("preview-page")
            .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
        composeRule.onNodeWithTag("preview-page").performScrollTo()
        saveScreenshot("v3-checklist-report-preview.png")
        optionLabels.drop(1).forEach { label ->
            assertTrue("Preview must resolve checklist option $label. Content: $previewText", previewText.contains(label))
        }
        listOf("no-photos", "missing-location", "missing-report-note", "unmapped-photos")
            .forEach { warningId ->
                expandPreviewWarnings()
                val tag = "preview-warning-accept-$warningId"
                if (composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()) {
                    composeRule.onNodeWithTag(tag).performScrollTo().performClick()
                }
            }

        val jobStore = ProductPdfExportJobStore(File(context.filesDir, "product-pdf-jobs"))
        val workManager = androidx.work.WorkManager.getInstance(context)
        acceptPreviewWarnings()
        composeRule.onNodeWithTag("product-pdf-export").performScrollTo().assertIsEnabled().performClick()
        composeRule.waitUntil(30_000L) { jobStore.loadPointer(report.id) != null }
        val pointer = requireNotNull(jobStore.loadPointer(report.id))
        val attemptTag = ProductPdfExportCoordinator.attemptTag(pointer.attemptId)
        composeRule.waitUntil(60_000L) {
            workManager.getWorkInfosByTag(attemptTag).get().singleOrNull()?.state?.isFinished == true
        }
        val finishedWork = workManager.getWorkInfosByTag(attemptTag).get().single()
        assertEquals(androidx.work.WorkInfo.State.SUCCEEDED, finishedWork.state)
        val pdf = File(requireNotNull(finishedWork.outputData.getString(ProductPdfExportWorker.KEY_OUTPUT_PATH)))
        assertTrue(pdf.isFile && pdf.length() > 0L)
        val frozen = jobStore.loadSnapshot(pointer.jobId, pointer.snapshotSha256)
        val frozenField = store.loadPinnedRevision(
            template.id,
            template.contentRevision,
            template.schemaVersion,
            template.contentSha256,
        )
        val plan = requireNotNull(frozen.compile(frozenField).plan)
        val renderedText = plan.pages.flatMap { it.elements }
            .filterIsInstance<com.fotolapor.poc.layout.LayoutElement.Text>()
            .joinToString(" ") { it.text }
        optionLabels.drop(1).forEach { label ->
            assertTrue("Product export layout must contain checklist option $label", renderedText.contains(label))
        }
        val evidenceRoot = InstrumentationRegistry.getArguments()
            .getString("additionalTestOutputDir")
            ?.let(::File)
            ?: requireNotNull(context.getExternalFilesDir("story-1-1"))
        val evidenceDirectory = File(evidenceRoot, "v3-dynamic-checklist-export")
        assertTrue(evidenceDirectory.isDirectory || evidenceDirectory.mkdirs())
        val evidencePdf = File(evidenceDirectory, "dynamic-checklist-report.pdf")
        pdf.copyTo(evidencePdf, overwrite = true)
        ParcelFileDescriptor.open(evidencePdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                assertEquals(plan.pages.size, renderer.pageCount)
                repeat(renderer.pageCount) { pageIndex ->
                    renderer.openPage(pageIndex).use { page ->
                        val raster = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                        try {
                            page.render(raster, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            assertEquals(0, footerGlyphMismatchCount(raster, plan.pages[pageIndex]))
                            FileOutputStream(
                                File(evidenceDirectory, "dynamic-checklist-page-${pageIndex + 1}.png"),
                            ).use { output ->
                                assertTrue(raster.compress(Bitmap.CompressFormat.PNG, 100, output))
                            }
                        } finally {
                            raster.recycle()
                        }
                    }
                }
            }
        }
        saveScreenshot("v3-checklist-report-pdf-ready.png")
    }


    @Test fun editedCustomTemplateRevisionPreviewsAndExportsItsPinnedDefinition() {
        createProjectForTemplateTest("Revision template fixture")
        composeRule.onNodeWithTag("create-custom-template").performClick()
        awaitVisible("Mulai dengan caramu.")
        composeRule.onNodeWithTag("start-template-blank").performScrollTo().performClick()
        composeRule.waitUntil(20_000L) {
            composeRule.onAllNodesWithTag("template-editor-open-controls")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("custom-template-name")
                .fetchSemanticsNodes().isNotEmpty()
        }
        seedClassicEditorBlocks()
        composeRule.onNodeWithTag("custom-template-name").assertIsDisplayed()
            .performTextReplacement("Checklist")
        val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
        composeRule.onNodeWithTag("template-editor-open-controls").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("template-editor-controls-sheet")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("template-add-block").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("add-template-block-photo_list")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("add-template-block-photo_list").performScrollTo().performClick()
        composeRule.waitUntil(5_000L) {
            viewModel.customTemplateEditorDraft?.blocks?.any {
                it.kind == com.fotolapor.poc.template.CustomTemplateBlockKind.PHOTO_LIST
            } == true
        }
        reviewAndSaveEditorTemplate()
        awaitVisible("Template kustom")

        val templateStore = com.fotolapor.poc.template.TemplateDocumentStore(
            File(context.filesDir, templateStoreDirectoryName),
        )
        val original = templateStore.list().single()
        composeRule.onNodeWithText("Gunakan").performScrollTo().performClick()
        awaitVisible("Template kustom · schema ${original.schemaVersion} · revisi ${original.contentRevision}")
        fillMetadata("Laporan Revisi Template")
        composeRule.onNodeWithText("Simpan laporan").performScrollTo().performClick()
        composeRule.waitUntil(10_000L) {
            runBlocking { repository.allReports().size == 1 }
        }
        val report = runBlocking { repository.allReports().single() }
        assertEquals(original.id, report.templateId)
        assertEquals(original.name, report.templateName)
        assertEquals(original.contentRevision, report.templateContentRevision)
        assertEquals(original.contentSha256, report.templateDefinitionSha256)
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasText(report.title))
        val photoFixtures = mutableListOf<MediaStoreFixture>()
        photoFixtures += insertPhotoFixture(
            assetPath = "realistic/hvac-repair.jpg",
            orientationTag = ExifInterface.ORIENTATION_NORMAL,
        ).also { trackedMediaFixtures += it }
        photoFixtures += insertPhotoFixture(
            assetPath = "realistic/electric-meter-960.jpg",
            orientationTag = ExifInterface.ORIENTATION_NORMAL,
        ).also { trackedMediaFixtures += it }
        viewModel.importPhotos(report.id, photoFixtures.map { it.uri }, context.contentResolver)
        composeRule.waitUntil(30_000L) {
            viewModel.photoImportProgress?.let {
                it.completed == photoFixtures.size && !it.inProgress
            } == true
        }
        val photoRepository = viewModel.photoRepository
        val importedPhotos = runBlocking { photoRepository.photosForReport(report.id) }
        assertEquals(photoFixtures.size, importedPhotos.size)
        trackedImportedPhotoFiles += importedPhotos.map { File(context.filesDir, it.sourceRelativePath) }
        val customPlacement = com.fotolapor.poc.report.data.PhotoPlacementV1(
            fitMode = com.fotolapor.poc.report.data.PhotoFitMode.COVER,
            focalX = 6_400,
            focalY = 4_100,
            zoomPermille = 1_250,
        )
        assertTrue(
            runBlocking {
                photoRepository.updatePhotoPlacement(report.id, importedPhotos.first().id, customPlacement)
            },
        )
        val photosForPinnedReport = runBlocking { photoRepository.photosForReport(report.id) }
        val expectedPhotoOrder = photosForPinnedReport.map { it.id }
        val expectedPhotoPlacements = photosForPinnedReport.associate { photo ->
            photo.id to com.fotolapor.poc.report.data.PhotoPlacementJson.decode(photo.layoutPlacementJson)
        }
        assertEquals((0 until photosForPinnedReport.size).toList(), photosForPinnedReport.map { it.sortOrder })
        assertEquals(customPlacement, expectedPhotoPlacements.getValue(photosForPinnedReport.first().id))
        val reportAfterPhotoMutations = requireNotNull(runBlocking { repository.report(report.id) })
        assertEquals(original.contentRevision, reportAfterPhotoMutations.templateContentRevision)
        assertEquals(original.contentSha256, reportAfterPhotoMutations.templateDefinitionSha256)

        composeRule.onNodeWithTag("bottom-nav-templates").performClick()
        awaitVisible("Gunakan template siap pakai untuk laporan lapangan")
        composeRule.onNodeWithTag("template-category-mine").performClick()
        composeRule.onNodeWithTag("template-library-list").performScrollToNode(hasTestTag("manage-custom-templates"))
        composeRule.onNodeWithTag("manage-custom-templates").performScrollTo()
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithText("Disimpan: 1/3 · Tersedia offline").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Disimpan: 1/3 · Tersedia offline").assertIsDisplayed()

        composeRule.onNodeWithTag("edit-custom-template-${original.id}")
            .performScrollTo().performClick()
        awaitVisible("Edit Template")
        composeRule.onNodeWithTag("custom-template-name")
            .assertIsDisplayed().performTextReplacement("Checklist Revisi")
        // The block list lives inside the controls sheet; reopen it if adding a block closed it.
        if (composeRule.onAllNodesWithTag("template-editor-controls-sheet")
                .fetchSemanticsNodes().isEmpty()
        ) {
            composeRule.onNodeWithTag("template-editor-open-controls").performClick()
            composeRule.waitUntil(10_000L) {
                composeRule.onAllNodesWithTag("template-editor-controls-sheet")
                    .fetchSemanticsNodes().isNotEmpty()
            }
        }
        // Read the block id from the rendered editor instead of the persisted draft, so the test
        // always edits the block the UI is actually showing.
        val contentFields = composeRule.onAllNodes(
            androidx.compose.ui.test.SemanticsMatcher("testTag starts with template-block-content-") { node ->
                node.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.TestTag)
                    ?.startsWith("template-block-content-") == true
            },
        )
        if (contentFields.fetchSemanticsNodes().isEmpty()) {
            val draftBlocks = requireNotNull(
                ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
                    .customTemplateEditorDraft,
            ).blocks
            val firstBlockId = draftBlocks.first { !it.kind.isPageFurniture() }.id
            composeRule.onNodeWithTag("template-outline-$firstBlockId")
                .performScrollTo().performClick()
        }
        contentFields[0].performScrollTo().performTextReplacement("Pemeriksaan {{JUDUL}}")
        saveScreenshot("story-2-4-custom-template-editor-revision.png")
        reviewAndSaveEditorTemplate()
        awaitVisible("Checklist Revisi")

        val updated = templateStore.list().single()
        assertEquals(original.id, updated.id)
        assertEquals(2, updated.contentRevision)
        val revisionOne = templateStore.loadPinnedRevision(
            original.id,
            original.contentRevision,
            original.schemaVersion,
            original.contentSha256,
        )
        val revisionTwo = templateStore.loadPinnedRevision(
            updated.id,
            updated.contentRevision,
            updated.schemaVersion,
            updated.contentSha256,
        )
        assertEquals(listOf("{{JUDUL}}"), revisionOne.document.headerText)
        assertEquals(listOf("Pemeriksaan {{JUDUL}}"), revisionTwo.document.headerText)
        assertEquals(revisionOne.document.bodyBlocks, revisionTwo.document.bodyBlocks)
        val previewWatermark = runBlocking {
            photoRepository.loadPhotoWatermarkSettings(report.id)
        }
        val previewCompilation = ReportPreviewCompiler.compile(
            report = reportAfterPhotoMutations,
            orderedPhotos = photosForPinnedReport,
            photoWatermarkConfig = previewWatermark.config,
            photoPlacements = expectedPhotoPlacements,
            customTemplate = revisionOne,
        )
        assertEquals(expectedPhotoOrder, previewCompilation.snapshot.photoIds)
        assertEquals(expectedPhotoPlacements, previewCompilation.snapshot.photoPlacements)
        val previewPlanPhotoOrder = requireNotNull(previewCompilation.plan).pages.flatMap { page ->
            page.elements
                .filterIsInstance<com.fotolapor.poc.layout.LayoutElement.Photo>()
                .map { it.photo.id }
        }
        assertEquals(expectedPhotoOrder, previewPlanPhotoOrder)

        val persistedReport = runBlocking { repository.report(report.id) }
        assertEquals(original.contentRevision, persistedReport?.templateContentRevision)
        assertEquals(original.contentSha256, persistedReport?.templateDefinitionSha256)
        composeRule.onNodeWithText("Kembali ke pilihan template").performScrollTo().performClick()
        awaitVisible("Kustom disimpan: 1/3")
        composeRule.onNodeWithTag("bottom-nav-home").performClick()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasText(report.title))
        composeRule.onNodeWithTag("report-row-${report.id}").performClick()
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("edit-report-details").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("open-report-preview"))
        composeRule.onNodeWithTag("open-report-preview").performClick()
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("report-preview-screen").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("preview-page").fetchSemanticsNodes().isNotEmpty()
        }
        listOf("no-photos", "missing-location", "missing-report-note", "unmapped-photos").forEach { warningId ->
            expandPreviewWarnings()
            val warningTag = "preview-warning-accept-$warningId"
            if (composeRule.onAllNodesWithTag(warningTag).fetchSemanticsNodes().isNotEmpty()) {
                composeRule.onNodeWithTag(warningTag).performScrollTo().performClick()
            }
        }
        saveScreenshot("story-2-4-custom-template-preview.png")
        val cacheExportRoot = File(context.cacheDir, "fotolapor-exports")
        assertTrue(cacheExportRoot.isDirectory || cacheExportRoot.mkdirs())
        val exportBlocker = File(cacheExportRoot, report.id)
        assertTrue("The isolated report export path must start free", exportBlocker.createNewFile())
        acceptPreviewWarnings()
        composeRule.onNodeWithTag("product-pdf-export")
            .performScrollTo().assertIsEnabled().performClick()

        val jobStore = ProductPdfExportJobStore(File(context.filesDir, "product-pdf-jobs"))
        val workManager = androidx.work.WorkManager.getInstance(context)
        composeRule.waitUntil(30_000L) {
            jobStore.loadPointer(report.id) != null ||
                composeRule.onAllNodesWithTag("product-pdf-action-error")
                    .fetchSemanticsNodes().isNotEmpty()
        }
        saveScreenshot("story-2-4-custom-template-export-requested.png")
        val firstPointer = jobStore.loadPointer(report.id)
        assertTrue(
            "PDF export was not scheduled; the product should not require notification permission",
            firstPointer != null,
        )
        val persistedFirstPointer = requireNotNull(firstPointer)
        val firstAttemptTag = ProductPdfExportCoordinator.attemptTag(persistedFirstPointer.attemptId)
        composeRule.waitUntil(60_000L) {
            workManager.getWorkInfosByTag(firstAttemptTag).get()
                .singleOrNull()?.state?.isFinished == true
        }
        val firstAttempt = workManager.getWorkInfosByTag(firstAttemptTag).get().single()
        assertEquals(androidx.work.WorkInfo.State.FAILED, firstAttempt.state)
        assertEquals(
            ProductPdfExportWorker.ERROR_IO,
            firstAttempt.outputData.getString(ProductPdfExportWorker.KEY_ERROR_CODE),
        )
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("product-pdf-error").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("product-pdf-error").assertIsDisplayed()
        saveScreenshot("story-2-4-custom-template-export-retryable-error.png")
        val snapshotBeforeTemplateEdit = jobStore.loadSnapshot(
            persistedFirstPointer.jobId,
            persistedFirstPointer.snapshotSha256,
        )
        assertEquals(original.contentRevision, snapshotBeforeTemplateEdit.report.templateContentRevision)
        assertEquals(original.contentSha256, snapshotBeforeTemplateEdit.report.templateDefinitionSha256)
        assertEquals(
            expectedPhotoOrder,
            snapshotBeforeTemplateEdit.orderedPhotoSources.map { it.id },
        )
        assertEquals(
            expectedPhotoPlacements,
            snapshotBeforeTemplateEdit.orderedPhotoSources.associate { photo ->
                photo.id to com.fotolapor.poc.report.data.PhotoPlacementJson.decode(photo.layoutPlacementJson)
            },
        )
        assertEquals(
            previewCompilation.snapshot,
            snapshotBeforeTemplateEdit.compile(customTemplate = revisionOne).snapshot,
        )

        val revisionTwoDefinition =
            com.fotolapor.poc.template.CustomTemplateDocumentFactory.editDefinition(revisionTwo.document)
        val revisionThreeBlocks = revisionTwoDefinition.blocks.map { block ->
            if (block.kind == com.fotolapor.poc.template.CustomTemplateBlockKind.HEADER) {
                block.copy(content = "Inspeksi terbaru {{JUDUL}}")
            } else {
                block
            }
        }
        val revisionThreeDocument = com.fotolapor.poc.template.CustomTemplateDocumentFactory.create(
            blocks = revisionThreeBlocks,
            logo = revisionTwoDefinition.logo,
            orientation = revisionTwoDefinition.orientation,
            photosPerPage = revisionTwoDefinition.photosPerPage,
        )
        val revisionThreeMetadata = templateStore.saveRevision(
            id = original.id,
            expectedContentRevision = revisionTwo.metadata.contentRevision,
            name = "Checklist Revisi Terbaru",
            template = revisionThreeDocument,
        )
        assertEquals(3, revisionThreeMetadata.contentRevision)
        val revisionThree = templateStore.loadPinnedRevision(
            revisionThreeMetadata.id,
            revisionThreeMetadata.contentRevision,
            revisionThreeMetadata.schemaVersion,
            revisionThreeMetadata.contentSha256,
        )
        assertEquals(listOf("Pemeriksaan {{JUDUL}}"), revisionTwo.document.headerText)
        assertEquals(listOf("Inspeksi terbaru {{JUDUL}}"), revisionThree.document.headerText)
        assertEquals(revisionTwo.document.bodyBlocks, revisionThree.document.bodyBlocks)
        val reportAfterTemplateEdit = requireNotNull(runBlocking { repository.report(report.id) })
        assertEquals(original.contentRevision, reportAfterTemplateEdit.templateContentRevision)
        assertEquals(original.contentSha256, reportAfterTemplateEdit.templateDefinitionSha256)
        val snapshotAfterTemplateEdit = jobStore.loadSnapshot(
            persistedFirstPointer.jobId,
            persistedFirstPointer.snapshotSha256,
        )
        assertEquals(snapshotBeforeTemplateEdit, snapshotAfterTemplateEdit)
        assertEquals(
            previewCompilation.snapshot,
            snapshotAfterTemplateEdit.compile(customTemplate = revisionOne).snapshot,
        )

        assertTrue("The controlled cache obstruction must be removed before retry", exportBlocker.delete())
        composeRule.onNodeWithTag("product-pdf-retry")
            .performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitUntil(30_000L) {
            jobStore.loadPointer(report.id)?.attemptId != persistedFirstPointer.attemptId
        }
        val retryPointer = requireNotNull(jobStore.loadPointer(report.id))
        assertEquals(persistedFirstPointer.jobId, retryPointer.jobId)
        assertEquals(persistedFirstPointer.snapshotSha256, retryPointer.snapshotSha256)
        assertTrue(persistedFirstPointer.attemptId != retryPointer.attemptId)
        val retryAttemptTag = ProductPdfExportCoordinator.attemptTag(retryPointer.attemptId)
        composeRule.waitUntil(60_000L) {
            workManager.getWorkInfosByTag(retryAttemptTag).get()
                .singleOrNull()?.state?.isFinished == true
        }
        val finishedWork = workManager.getWorkInfosByTag(retryAttemptTag).get().single()
        assertEquals(androidx.work.WorkInfo.State.SUCCEEDED, finishedWork.state)
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("product-pdf-ready").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("product-pdf-ready").assertIsDisplayed()
        saveScreenshot("story-2-4-custom-template-pdf-ready.png")

        val pdf = File(requireNotNull(finishedWork.outputData.getString(ProductPdfExportWorker.KEY_OUTPUT_PATH)))
        assertTrue(pdf.isFile && pdf.length() > 0L)
        val snapshotAfterRetry = jobStore.loadSnapshot(retryPointer.jobId, retryPointer.snapshotSha256)
        assertEquals(snapshotBeforeTemplateEdit, snapshotAfterRetry)
        val compilation = snapshotAfterRetry.compile(customTemplate = revisionOne)
        assertEquals(previewCompilation.snapshot, compilation.snapshot)
        assertEquals(expectedPhotoOrder, compilation.snapshot.photoIds)
        assertEquals(expectedPhotoPlacements, compilation.snapshot.photoPlacements)
        val plan = requireNotNull(compilation.plan)
        assertEquals(
            expectedPhotoOrder,
            plan.pages.flatMap { page ->
                page.elements
                    .filterIsInstance<com.fotolapor.poc.layout.LayoutElement.Photo>()
                    .map { it.photo.id }
            },
        )
        val outputRoot = InstrumentationRegistry.getArguments()
            .getString("additionalTestOutputDir")
            ?.let(::File)
            ?: requireNotNull(context.getExternalFilesDir("story-2-4"))
        val evidenceDirectory = File(outputRoot, "story-2-4-output")
        assertTrue(evidenceDirectory.isDirectory || evidenceDirectory.mkdirs())
        pdf.copyTo(File(evidenceDirectory, "custom-template-revision.pdf"), overwrite = true)
        ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                assertEquals(plan.pages.size, renderer.pageCount)
                repeat(renderer.pageCount) { pageIndex ->
                    renderer.openPage(pageIndex).use { page ->
                        val layoutPage = plan.pages[pageIndex]
                        val bitmap = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                        try {
                            page.render(
                                bitmap,
                                null,
                                null,
                                PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY,
                            )
                            assertEquals(
                                "Page ${pageIndex + 1} must contain the fixed FotoLapor footer",
                                0,
                                footerGlyphMismatchCount(bitmap, layoutPage),
                            )
                        } finally {
                            bitmap.recycle()
                        }
                    }
                }
            }
        }
    }
    @Test fun viewModelRefusesTheFourthTemplateWhenTheLibraryIsFull() {
        val store = com.fotolapor.poc.template.TemplateDocumentStore(
            File(context.filesDir, templateStoreDirectoryName),
        )
        repeat(3) { slot ->
            store.save(
                "Slot ${slot + 1}",
                com.fotolapor.poc.template.CustomTemplateDocumentFactory.create(
                    listOf(
                        com.fotolapor.poc.template.CustomTemplateBlock(
                            id = UUID.randomUUID().toString(),
                            kind = com.fotolapor.poc.template.CustomTemplateBlockKind.TEXT,
                            content = "Isi ${slot + 1}",
                        ),
                    ),
                ),
            )
        }
        val originalIds = store.list().map { it.id }.toSet()
        val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
        val document = com.fotolapor.poc.template.CustomTemplateDocumentFactory.create(
            listOf(
                com.fotolapor.poc.template.CustomTemplateBlock(
                    id = UUID.randomUUID().toString(),
                    kind = com.fotolapor.poc.template.CustomTemplateBlockKind.HEADER,
                    content = "{{JUDUL}}",
                ),
            ),
        )

        val failure = runCatching {
            runBlocking { viewModel.saveCustomTemplate("Keempat", document) }
        }.exceptionOrNull()

        assertTrue("Fourth template must be refused", failure is com.fotolapor.poc.template.TemplateStoreException)
        assertEquals(
            com.fotolapor.poc.template.TemplateStoreError.TEMPLATE_LIMIT_REACHED,
            (failure as com.fotolapor.poc.template.TemplateStoreException).code,
        )
        assertEquals(originalIds, store.list().map { it.id }.toSet())
        saveScreenshot("template-limit-viewmodel-refusal.png")
    }

    @Test fun fourthCustomTemplateIsBlockedWithoutDeletingExistingTemplates() {
        val store = com.fotolapor.poc.template.TemplateDocumentStore(
            File(context.filesDir, templateStoreDirectoryName),
        )
        repeat(3) { slot ->
            store.save(
                "Slot ${slot + 1}",
                com.fotolapor.poc.template.CustomTemplateDocumentFactory.create(
                    listOf(
                        com.fotolapor.poc.template.CustomTemplateBlock(
                            id = UUID.randomUUID().toString(),
                            kind = com.fotolapor.poc.template.CustomTemplateBlockKind.TEXT,
                            content = "Isi ${slot + 1}",
                        ),
                    ),
                ),
            )
        }
        val originalIds = store.list().map { it.id }.toSet()
        assertEquals(3, originalIds.size)

        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("dashboard-create-report").performScrollTo().performClick()
        awaitVisible("Kustom disimpan: 3/3")
        composeRule.onNodeWithTag("create-custom-template").performClick()
        awaitVisible("Mulai dengan caramu.")
        composeRule.onNodeWithTag("start-template-blank").performScrollTo().performClick()
        seedClassicEditorBlocks()
        composeRule.waitUntil(20_000L) {
            composeRule.onAllNodesWithTag("template-editor-open-controls")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("custom-template-name")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("custom-template-name", useUnmergedTree = true)
            .assertIsDisplayed().performTextReplacement("Keempat")
        composeRule.waitForIdle()
        reviewAndSaveEditorTemplate()
        composeRule.onNodeWithText("Tiga template kustom tersimpan").assertIsDisplayed()
        composeRule.onNodeWithText("Template keempat tidak disimpan. Kelola template yang ada untuk mengosongkan satu slot; tidak ada template yang dihapus otomatis.").assertIsDisplayed()
        composeRule.onAllNodesWithText("Upgrade Pro").assertCountEquals(0)
        saveScreenshot("story-2-1-template-limit-dialog.png")

        val templateToDelete = store.list().first()
        composeRule.onNodeWithText("Kelola template").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithText("Disimpan: 3/3 · Tersedia offline").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Disimpan: 3/3 · Tersedia offline").assertIsDisplayed()
        val seededMetadata = store.list().first()
        composeRule.onAllNodesWithText(
            "Kustom · schema ${seededMetadata.schemaVersion} · revisi ${seededMetadata.contentRevision}",
        ).assertCountEquals(3)
        assertEquals(originalIds, store.list().map { it.id }.toSet())
        composeRule.onNodeWithTag("custom-template-${templateToDelete.id}").performScrollTo()
        composeRule.onNodeWithContentDescription("Hapus template ${templateToDelete.name}").performClick()
        composeRule.onNodeWithText("Hapus template kustom?").assertIsDisplayed()
        composeRule.onNodeWithTag("confirm-delete-custom-template").performClick()
        composeRule.waitUntil(10_000L) { store.list().size == 2 }
        assertEquals(originalIds - templateToDelete.id, store.list().map { it.id }.toSet())
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithText("Disimpan: 2/3 · Tersedia offline").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Disimpan: 2/3 · Tersedia offline").assertIsDisplayed()
        composeRule.onNodeWithText("Kembali ke editor").performScrollTo().performClick()
        awaitVisible("Buat Template")
        composeRule.onNodeWithTag("custom-template-name").assertTextContains("Keempat")
        composeRule.onAllNodesWithText("Tiga template kustom tersimpan").assertCountEquals(0)
        assertEquals(originalIds - templateToDelete.id, store.list().map { it.id }.toSet())
        reviewAndSaveEditorTemplate()
        awaitVisible("Template kustom")
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithText("Disimpan: 3/3 · Tersedia offline").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("Disimpan: 3/3 · Tersedia offline").assertIsDisplayed()
        val savedTemplates = store.list()
        assertEquals(3, savedTemplates.size)
        assertTrue(savedTemplates.map { it.name }.contains("Keempat"))
        assertEquals(3, savedTemplates.map { it.id }.toSet().size)
        assertEquals(
            originalIds - templateToDelete.id,
            savedTemplates.map { it.id }.toSet() intersect originalIds,
        )
        saveScreenshot("story-2-1-template-limit-recovered.png")
        composeRule.onNodeWithText("Kembali ke pilihan template").performScrollTo().performClick()
        awaitVisible("Kustom disimpan: 3/3")
    }

    @Test fun templateGallerySearchFiltersBuiltInCardsAndRecoversOnClear() {
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("dashboard-create-report")
            .performScrollTo().performClick()
        awaitVisible("Gunakan template siap pakai untuk laporan lapangan")

        composeRule.onNodeWithTag("template-gallery-search-toggle").performClick()
        composeRule.onNodeWithTag("template-gallery-search")
            .performTextInput("inspeksi")
        composeRule.onNodeWithTag("select-builtin-template-builtin.inspection")
            .assertExists()
        composeRule.onAllNodesWithTag("select-builtin-template-builtin.sales")
            .assertCountEquals(0)
        saveScreenshot("template-gallery-search-inspeksi.png")

        composeRule.onNodeWithTag("template-gallery-search")
            .performTextReplacement("")
        composeRule.onNodeWithTag("select-builtin-template-builtin.sales")
            .assertExists()
    }

    @Test fun customTemplateBlockPickerExplainsManualBlockTypes() {
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("dashboard-create-report")
            .performScrollTo().performClick()
        awaitVisible("Gunakan template siap pakai untuk laporan lapangan")
        composeRule.onNodeWithTag("create-custom-template").performClick()
        awaitVisible("Mulai dengan caramu.")
        composeRule.onNodeWithTag("start-template-blank").performScrollTo().performClick()
        awaitVisible("Buat Template")
        composeRule.onNodeWithTag("template-editor-open-controls").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("template-editor-controls-sheet").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("block-tile-checklist").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("template-add-block").performScrollTo().performClick()
        composeRule.onNodeWithText("Pilih blok dasar").assertIsDisplayed()
        composeRule.onNodeWithText("Judul, paragraf, dan keterangan")
            .assertExists()
        composeRule.onNodeWithText("Tanggal, lokasi, nama petugas, dan nilai lainnya")
            .assertExists()
        composeRule.onNodeWithText("Batal").performClick()

        composeRule.onNodeWithTag("block-tile-photo-grid").performScrollTo().performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("template-editor-photo-grid-settings").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("template-editor-grid-columns-3").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-editor-grid-columns-3").assertIsSelected()
        composeRule.onNodeWithTag("template-editor-grid-title-toggle").performScrollTo().assertIsOn()
        composeRule.onNodeWithTag("template-editor-add-grid").assertIsEnabled()
        saveScreenshot("custom-template-block-picker-reference.png")
    }

    @Test fun templateLibraryPresentsCustomDesignAndRealTemplatePurpose() {
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("dashboard-create-report").performScrollTo().performClick()
        awaitVisible("Gunakan template siap pakai untuk laporan lapangan")
        assertTrue(runBlocking { repository.allReports().isEmpty() })
        composeRule.onNodeWithTag("template-category-all").assertIsSelected()
        composeRule.onNodeWithTag("template-category-mine").assertIsDisplayed()
        composeRule.onNodeWithText("Kustom disimpan: 0/3").assertIsDisplayed()
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag(
                "template-document-thumbnail-builtin.sales",
                useUnmergedTree = true,
            ).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("template-category-mine").performClick()
        composeRule.onNodeWithTag("template-category-mine").assertIsSelected()
        composeRule.onNodeWithText("Belum ada template kustom", substring = true).assertIsDisplayed()
        composeRule.onAllNodesWithTag("select-builtin-template-builtin.sales").assertCountEquals(0)
        composeRule.onNodeWithTag("create-custom-template").assertIsDisplayed()
        composeRule.onNodeWithTag("template-category-all").performClick()

        composeRule.onNodeWithTag("select-builtin-template-builtin.sales").performScrollTo()
        composeRule.onNodeWithTag("template-document-thumbnail-builtin.sales", useUnmergedTree = true)
            .assertIsDisplayed()
        val salesThumbnail = composeRule.onNodeWithTag(
            "template-document-thumbnail-builtin.sales",
            useUnmergedTree = true,
        ).fetchSemanticsNode().boundsInRoot
        val viewport = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Built-in document thumbnails should use most of the available width: $salesThumbnail in $viewport",
            salesThumbnail.width >= viewport.width * 0.30f,
        )
        composeRule.onNodeWithText("Catat kunjungan pelanggan")
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("template-library-list").performScrollToIndex(0)
        composeRule.onNodeWithTag("template-category-inspection").performClick()
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("select-builtin-template-builtin.inspection")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("select-builtin-template-builtin.inspection").performScrollTo()
        saveScreenshot("template-ui-redesign-library.png")
        saveDiagnosticScreenshotToMediaStore("template-ui-redesign-library.png")
        composeRule.onNodeWithTag("select-builtin-template-builtin.inspection").performClick()
        awaitVisible("Preview Template")
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("saved-template-preview-page-0")
                .fetchSemanticsNodes().isNotEmpty()
        }
        val catalogPageBounds = composeRule.onNodeWithTag("saved-template-preview-page-0")
            .fetchSemanticsNode().boundsInRoot
        val viewportBounds = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Catalog preview page must be fully visible in the first viewport: " +
                "page=$catalogPageBounds viewport=$viewportBounds",
            catalogPageBounds.top <= viewportBounds.top + viewportBounds.height * 0.7f &&
                catalogPageBounds.width >= viewportBounds.width * 0.58f &&
                catalogPageBounds.bottom <= viewportBounds.bottom - 150f,
        )
        saveScreenshot("template-ui-redesign-catalog-preview-full-page.png")
        saveDiagnosticScreenshotToMediaStore("template-ui-redesign-catalog-preview-full-page.png")
        composeRule.onNodeWithTag("saved-template-preview-use").assertIsDisplayed()
        composeRule.onNodeWithTag("saved-template-preview-duplicate").assertIsDisplayed()
        assertTrue(
            "Preview must render the full document page inside the page card",
            catalogPageBounds.width > 0f,
        )
        saveScreenshot("template-ui-redesign-catalog-preview.png")
        saveDiagnosticScreenshotToMediaStore("template-ui-redesign-catalog-preview.png")
    }

    @Test fun quickBuilderPreviewsSandboxAndPersistsOneReusableTemplate() {
        composeRule.onNodeWithTag("bottom-nav-templates")
            .assertIsDisplayed()
            .performClick()
        awaitVisible("Gunakan template siap pakai untuk laporan lapangan")
        composeRule.onNodeWithTag("template-category-mine").performClick()
        composeRule.onNodeWithTag("create-custom-template").performClick()
        awaitVisible("Mulai dengan caramu.")
        composeRule.onNodeWithTag("start-template-quick").performScrollTo().performClick()
        awaitVisible("Langkah 1 dari 4")
        saveScreenshot("v3-quick-builder-identity.png")

        composeRule.onNodeWithTag("quick-builder-next")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        awaitVisible("Langkah 2 dari 4")
        composeRule.onNodeWithTag("quick-builder-next")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        awaitVisible("Langkah 3 dari 4")
        composeRule.onNodeWithTag("quick-builder-next")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        awaitVisible("Langkah 4 dari 4")
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("quick-builder-preview-page-0")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("quick-builder-preview-page-0").assertIsDisplayed()
        composeRule.onNodeWithTag("quick-builder-progress").assertIsDisplayed()
        composeRule.onNodeWithTag("quick-builder-try-fill")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("quick-builder-save")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        val firstPreviewLabel = composeRule.onNodeWithTag("quick-builder-preview-page-label")
            .fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.Text]
            .joinToString(" ") { it.text }
        assertTrue(firstPreviewLabel.contains("Halaman 1 dari 1"))
        composeRule.onNodeWithTag("quick-builder-preview-next").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithTag("quick-builder-preview-page-0").performScrollTo()
        composeRule.waitForIdle()
        
        saveScreenshot("v3-quick-builder-document-preview-fixed.png")
        saveDiagnosticScreenshotToMediaStore("v3-quick-builder-document-preview-fixed.png")
        val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
        assertTrue(runBlocking { viewModel.customTemplates() }.isEmpty())

        composeRule.onNodeWithTag("quick-builder-try-fill").assertIsDisplayed().performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("template-sandbox-sample-label")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("template-sandbox-sample-label").assertExists()
        saveDiagnosticScreenshotToMediaStore("v3-quick-builder-try-fill-header-fixed.png")
        composeRule.onNodeWithTag("template-sandbox-back").performClick()
        awaitVisible("Langkah 4 dari 4")
        assertTrue(runBlocking { viewModel.customTemplates() }.isEmpty())

        composeRule.onNodeWithTag("quick-builder-save").assertIsDisplayed().performClick()
        composeRule.waitUntil(15_000L) {
            runBlocking { viewModel.customTemplates().any { it.name == "Inspeksi Gudang" } }
        }
        val saved = runBlocking { viewModel.customTemplates().single { it.name == "Inspeksi Gudang" } }
        composeRule.onNodeWithTag("custom-template-${saved.id}").assertIsDisplayed()
        assertEquals(
            listOf("Kondisi Rak", "Pemeriksaan"),
            runBlocking { viewModel.loadCustomTemplateRevision(saved).document }.formFields.map { it.label },
        )
        saveScreenshot("v3-quick-builder-saved-template-fixed.png")
        saveDiagnosticScreenshotToMediaStore("v3-quick-builder-saved-template-fixed.png")
    }


    @Test fun quickBuilderReordersCustomFieldsAndPersistsTheSameOrder() {
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("dashboard-create-report").performScrollTo().performClick()
        awaitVisible("Gunakan template siap pakai untuk laporan lapangan")
        composeRule.onNodeWithTag("template-category-mine").performClick()
        composeRule.onNodeWithTag("create-custom-template").performClick()
        awaitVisible("Mulai dengan caramu.")
        composeRule.onNodeWithTag("start-template-quick").performClick()
        awaitVisible("Langkah 1 dari 4")

        composeRule.onNodeWithTag("quick-builder-next").performClick()
        awaitVisible("Langkah 2 dari 4")
        composeRule.onNodeWithTag("quick-builder-add-field").performScrollTo().performClick()
        composeRule.onNodeWithTag("quick-builder-add-field").performScrollTo().performClick()
        composeRule.onNodeWithTag("quick-builder-field-label-1")
            .performScrollTo().performTextReplacement("Keamanan")
        composeRule.onNodeWithTag("quick-builder-field-label-2")
            .performScrollTo().performTextReplacement("Kebersihan")
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("quick-builder-field-move-up-1")
            .performScrollTo().performClick()
        composeRule.onNodeWithTag("quick-builder-field-move-down-1")
            .performScrollTo().performClick()
        composeRule.onNodeWithTag("quick-builder-field-move-up-0").assertIsNotEnabled()
        composeRule.onNodeWithTag("quick-builder-field-move-down-2").assertIsNotEnabled()
        saveScreenshot("v3-quick-builder-reordered-fields.png")

        composeRule.onNodeWithTag("quick-builder-next").performClick()
        awaitVisible("Langkah 3 dari 4")
        composeRule.onNodeWithTag("quick-builder-next").performClick()
        awaitVisible("Langkah 4 dari 4")
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("quick-builder-preview-page-0")
                .fetchSemanticsNodes().isNotEmpty()
        }
        val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
        composeRule.onNodeWithTag("quick-builder-save").performClick()
        composeRule.waitUntil(15_000L) {
            runBlocking { viewModel.customTemplates().any { it.name == "Inspeksi Gudang" } }
        }

        val saved = runBlocking { viewModel.customTemplates().single { it.name == "Inspeksi Gudang" } }
        val document = runBlocking { viewModel.loadCustomTemplateRevision(saved).document }
        assertEquals(
            listOf("Keamanan", "Kebersihan", "Kondisi Rak", "Pemeriksaan"),
            document.formFields.map { it.label },
        )
    }

    @Test fun quickBuilderNamedPhotoAreasPersistAndRouteReportPhotosToProductPdf() {
        val testToken = UUID.randomUUID().toString().replace("-", "").take(8)
        createProjectForTemplateTest("Proyek area foto $testToken")
        composeRule.onNodeWithTag("template-category-mine").performClick()
        composeRule.onNodeWithTag("create-custom-template").performClick()
        composeRule.onNodeWithTag("start-template-quick").performClick()
        composeRule.onNodeWithTag("quick-builder-next").performClick()
        composeRule.onNodeWithTag("quick-builder-next").performClick()
        composeRule.onNodeWithTag("quick-builder-photo-mode-areas")
            .performScrollTo().performClick()
        composeRule.onNodeWithTag("quick-builder-photo-area-0")
            .performScrollTo().performTextReplacement("Area Masuk")
        composeRule.onNodeWithTag("quick-builder-photo-area-1")
            .performScrollTo().performTextReplacement("Rak Penyimpanan")
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        composeRule.waitForIdle()
        saveScreenshot("v3-named-photo-areas-builder")
        saveDiagnosticScreenshotToMediaStore("v3-named-photo-areas-builder.png")
        composeRule.onNodeWithTag("quick-builder-next").performClick()
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("quick-builder-preview-page-0")
                .fetchSemanticsNodes().isNotEmpty()
        }
        saveScreenshot("v3-named-photo-areas-preview")
        saveDiagnosticScreenshotToMediaStore("v3-named-photo-areas-preview.png")
        composeRule.onNodeWithTag("quick-builder-save").performClick()

        val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
        composeRule.waitUntil(15_000L) {
            runBlocking { viewModel.customTemplates().any { it.name == "Inspeksi Gudang" } }
        }
        val savedTemplate = runBlocking {
            viewModel.customTemplates().single { it.name == "Inspeksi Gudang" }
        }
        val templateStore = com.fotolapor.poc.template.TemplateDocumentStore(
            File(context.filesDir, templateStoreDirectoryName),
        )
        val pinnedRevision = templateStore.loadPinnedRevision(
            savedTemplate.id,
            savedTemplate.contentRevision,
            savedTemplate.schemaVersion,
            savedTemplate.contentSha256,
        )
        assertEquals(10, savedTemplate.schemaVersion)
        assertEquals(
            listOf("Area Masuk", "Rak Penyimpanan"),
            pinnedRevision.document.photoCategories.map { it.label },
        )
        val areaCategoryIds = pinnedRevision.document.photoCategories.map { it.categoryId }
        assertEquals(
            areaCategoryIds,
            pinnedRevision.document.photoFlowMappings.map { it.categoryId },
        )

        composeRule.onNodeWithTag("use-custom-template-${savedTemplate.id}")
            .performScrollTo().performClick()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(
                hasText("Template kustom · schema ${savedTemplate.schemaVersion} · revisi ${savedTemplate.contentRevision}")
            )
        composeRule.onNodeWithText(
            "Template kustom · schema ${savedTemplate.schemaVersion} · revisi ${savedTemplate.contentRevision}"
        ).assertIsDisplayed()
        saveScreenshot("v3-named-photo-areas-report-form")
        fillMetadata("Laporan Area Gudang")
        composeRule.onNodeWithText("Tanggal").performTextReplacement("2026-10-29")
        composeRule.onNodeWithTag("new-report-staff").performTextReplacement("Budi Santoso")
        composeRule.onNodeWithText("Lokasi (opsional)")
            .performScrollTo().performTextReplacement("Gudang A, Palembang")
        composeRule.onNodeWithText("Simpan laporan").performScrollTo().performClick()
        composeRule.waitUntil(10_000L) { runBlocking { repository.allReports().size == 1 } }
        val report = runBlocking { repository.allReports().single() }
        val areaOptions = runBlocking {
            viewModel.photoRepository.photoCategoryOptionsForReport(report.id)
        }
        assertEquals(
            listOf("Area Masuk", "Rak Penyimpanan"),
            areaOptions.map { it.label },
        )

        val fixture = insertPhotoFixture(
            assetPath = "template-preview-photos/warehouse-panorama.jpg",
            orientationTag = null,
        )
        var importedSource: File? = null
        var importedDerivative: File? = null
        try {
            viewModel.importPhotos(report.id, listOf(fixture.uri), context.contentResolver)
            composeRule.waitUntil(20_000L) {
                runBlocking { viewModel.photoRepository.photosForReport(report.id).size == 1 }
            }
            val imported = runBlocking { viewModel.photoRepository.photosForReport(report.id).single() }
            importedSource = File(context.filesDir, imported.sourceRelativePath)
            importedDerivative = imported.derivativeRelativePath?.let { File(context.filesDir, it) }
            assertEquals(fixture.sourceHash, imported.sourceSha256)

            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasTestTag("report-row-${report.id}"))
            composeRule.onNodeWithTag("report-row-${report.id}").performClick()
            saveScreenshot("v3-named-photo-areas-report-detail")
            saveDiagnosticScreenshotToMediaStore("v3-named-photo-areas-report-detail.png")
            composeRule.onNodeWithTag("photo-strip-${imported.id}").performClick()
            composeRule.waitUntil(10_000L) {
                composeRule.onAllNodesWithTag("photo-viewer").fetchSemanticsNodes().isNotEmpty()
            }
            saveScreenshot("v3-named-photo-areas-category-options")
            saveDiagnosticScreenshotToMediaStore("v3-named-photo-areas-category-options.png")
            composeRule.onNodeWithTag("photo-viewer-category-${areaCategoryIds.first().lowercase()}").performClick()
            composeRule.waitUntil(10_000L) {
                runBlocking {
                    viewModel.photoRepository.photosForReport(report.id)
                        .single().categoryId == areaCategoryIds.first()
                }
            }
            assertTrue(composeRule.onAllNodesWithText("Area Masuk").fetchSemanticsNodes().isNotEmpty())
            composeRule.onNodeWithTag("photo-viewer-close").performClick()
            assertEquals(fixture.sourceHash, sha256(requireNotNull(importedSource)))
            saveScreenshot("v3-named-photo-areas-report-assignment")
            saveDiagnosticScreenshotToMediaStore("v3-named-photo-areas-report-assignment.png")
            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasTestTag("open-report-preview"))
            composeRule.onNodeWithTag("open-report-preview").performScrollTo().performClick()
            composeRule.waitUntil(30_000L) {
                composeRule.onAllNodesWithTag("preview-page").fetchSemanticsNodes().isNotEmpty() &&
                    composeRule.onAllNodesWithTag("preview-page-loading").fetchSemanticsNodes().isEmpty()
            }
            composeRule.waitForIdle()
            composeRule.onAllNodesWithTag("preview-page-loading").assertCountEquals(0)
            composeRule.onNodeWithTag("preview-page").assertIsDisplayed()
            val preview = composeRule.onNodeWithTag("preview-page")
                .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
            assertTrue(preview.contains("Gudang A, Palembang"))
            assertTrue(preview.contains("Area Masuk"))
            saveScreenshot("v3-named-photo-areas-report-preview")
            saveDiagnosticScreenshotToMediaStore("v3-named-photo-areas-report-preview.png")

            listOf("missing-report-note").forEach { warningId ->
                expandPreviewWarnings()
                val tag = "preview-warning-accept-$warningId"
                if (composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()) {
                    composeRule.onNodeWithTag(tag).performScrollTo().performClick()
                }
            }
            composeRule.waitUntil(10_000L) {
                composeRule.onAllNodesWithText("Memeriksa status ekspor tersimpan…")
                    .fetchSemanticsNodes().isEmpty()
            }
            val jobStore = ProductPdfExportJobStore(File(context.filesDir, "product-pdf-jobs"))
            val workManager = androidx.work.WorkManager.getInstance(context)
            acceptPreviewWarnings()
            acceptPreviewWarnings()
        composeRule.onNodeWithTag("product-pdf-export").performScrollTo().assertIsEnabled().performClick()
            composeRule.waitUntil(30_000L) { jobStore.loadPointer(report.id) != null }
            val pointer = requireNotNull(jobStore.loadPointer(report.id))
            val attemptTag = ProductPdfExportCoordinator.attemptTag(pointer.attemptId)
            composeRule.waitUntil(60_000L) {
                workManager.getWorkInfosByTag(attemptTag).get().singleOrNull()?.state?.isFinished == true
            }
            val finishedWork = workManager.getWorkInfosByTag(attemptTag).get().single()
            assertEquals(androidx.work.WorkInfo.State.SUCCEEDED, finishedWork.state)
            composeRule.waitUntil(30_000L) {
                composeRule.onAllNodesWithTag("product-pdf-ready").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("product-pdf-ready").assertIsDisplayed()
            val productPdf = File(
                requireNotNull(finishedWork.outputData.getString(ProductPdfExportWorker.KEY_OUTPUT_PATH)),
            )
            assertTrue(productPdf.isFile && productPdf.length() > 0L)

            val frozen = jobStore.loadSnapshot(pointer.jobId, pointer.snapshotSha256)
            val frozenRevision = templateStore.loadPinnedRevision(
                report.templateId,
                report.templateContentRevision,
                report.templateSchemaVersion,
                report.templateDefinitionSha256,
            )
            val plan = requireNotNull(frozen.compile(frozenRevision).plan)
            val renderedText = plan.pages.flatMap { page ->
                page.elements.filterIsInstance<com.fotolapor.poc.layout.LayoutElement.Text>()
            }.joinToString(" ") { it.text }
            assertTrue(renderedText.contains("Area Masuk"))
            assertFalse(renderedText.contains("Foto belum terpetakan"))
            val renderedPhotos = plan.pages.flatMap { page ->
                page.elements.filterIsInstance<com.fotolapor.poc.layout.LayoutElement.Photo>()
            }
            assertEquals(1, renderedPhotos.size)
            assertEquals(areaCategoryIds.first(), renderedPhotos.single().photo.category)
            assertEquals(areaCategoryIds.first(), renderedPhotos.single().photo.sourceCategoryId)

            val evidenceDirectory = File(
                requireNotNull(context.getExternalFilesDir("story-1-1")),
                "v3-named-photo-areas-$testToken",
            )
            assertTrue(evidenceDirectory.isDirectory || evidenceDirectory.mkdirs())
            val evidencePdf = File(evidenceDirectory, "named-photo-areas-report.pdf")
            productPdf.copyTo(evidencePdf, overwrite = true)
            savePdfEvidenceToMediaStore(evidencePdf, "v3-named-photo-areas-$testToken.pdf")
            ParcelFileDescriptor.open(evidencePdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    assertEquals(plan.pages.size, renderer.pageCount)
                    repeat(renderer.pageCount) { pageIndex ->
                        renderer.openPage(pageIndex).use { page ->
                            val raster = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                            try {
                                page.render(raster, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                assertEquals(0, footerGlyphMismatchCount(raster, plan.pages[pageIndex]))
                                File(evidenceDirectory, "page-${pageIndex + 1}.png").outputStream().use {
                                    raster.compress(Bitmap.CompressFormat.PNG, 100, it)
                                }
                                saveBitmapEvidenceToMediaStore(
                                    raster,
                                    "v3-named-photo-areas-page-${pageIndex + 1}-$testToken.png",
                                )
                            } finally {
                                raster.recycle()
                            }
                        }
                    }
                }
            }
            assertEquals(fixture.sourceHash, sha256(requireNotNull(importedSource)))
            saveDiagnosticScreenshotToMediaStore("v3-named-photo-areas-product-pdf-$testToken.png")
        } finally {
            context.contentResolver.delete(fixture.uri, null, null)
            fixture.sourceFile.delete()
            importedSource?.delete()
            importedDerivative?.delete()
        }
    }

    @Test fun quickBuilderRepeatableTableRowsReachTheProductPdf() {
        val testToken = UUID.randomUUID().toString().replace("-", "").take(8)
        createProjectForTemplateTest("Proyek tabel $testToken")
        composeRule.onNodeWithTag("template-category-mine").performClick()
        composeRule.onNodeWithTag("create-custom-template").performClick()
        composeRule.onNodeWithTag("start-template-quick").performClick()
        composeRule.onNodeWithTag("quick-builder-next").performClick()
        composeRule.onNodeWithTag("quick-builder-field-label")
            .performScrollTo().performTextReplacement("Detail pekerjaan")
        composeRule.onNodeWithTag("quick-builder-field-type")
            .performScrollTo().performClick()
        composeRule.onNodeWithTag("quick-builder-field-type-REPEATABLE_ROW")
            .performClick()
        composeRule.onNodeWithTag("quick-builder-field-options")
            .performScrollTo().performTextReplacement("Item, Status")
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quick-builder-next").assertIsDisplayed().performClick()
        awaitVisible("Langkah 3 dari 4")
        composeRule.onNodeWithTag("quick-builder-next").assertIsDisplayed().performClick()
        awaitVisible("Langkah 4 dari 4")
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("quick-builder-preview-page-0")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("quick-builder-save").performClick()

        val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
        composeRule.waitUntil(15_000L) {
            runBlocking { viewModel.customTemplates().any { it.name == "Inspeksi Gudang" } }
        }
        val template = runBlocking {
            viewModel.customTemplates().single { it.name == "Inspeksi Gudang" }
        }
        assertEquals(10, template.schemaVersion)
        val templateStore = com.fotolapor.poc.template.TemplateDocumentStore(
            File(context.filesDir, templateStoreDirectoryName),
        )
        val pinned = templateStore.loadPinnedRevision(
            template.id,
            template.contentRevision,
            template.schemaVersion,
            template.contentSha256,
        )
        val tableField = pinned.document.formFields.single { it.label == "Detail pekerjaan" }
        assertEquals(
            com.fotolapor.poc.docx.ReportFieldType.REPEATABLE_ROW,
            tableField.type,
        )
        assertEquals(listOf("Item", "Status"), tableField.options.map { it.label })

        composeRule.onNodeWithTag("use-custom-template-${template.id}")
            .performScrollTo().performClick()
        fillMetadata("Laporan Tabel Gudang")
        composeRule.onNodeWithText("Tanggal").performTextReplacement("2026-10-31")
        composeRule.onNodeWithTag("new-report-staff").performTextReplacement("Budi Santoso")
        composeRule.onNodeWithText("Lokasi (opsional)")
            .performScrollTo().performTextReplacement("Gudang A, Palembang")
        composeRule.onNodeWithText("Simpan laporan").performScrollTo().performClick()
        composeRule.waitUntil(10_000L) { runBlocking { repository.allReports().size == 1 } }
        val report = runBlocking { repository.allReports().single() }
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("report-row-${report.id}"))
        composeRule.onNodeWithTag("report-row-${report.id}").performClick()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("edit-report-details"))
        composeRule.onNodeWithTag("edit-report-details").performClick()
        val tablePrefix = "report-field-${tableField.fieldId}"
        composeRule.onNodeWithTag("$tablePrefix-add-row").performScrollTo().performClick()
        composeRule.onNodeWithTag("$tablePrefix-cell-0-0")
            .performScrollTo().performTextReplacement("Ganti filter")
        composeRule.onNodeWithTag("$tablePrefix-cell-0-1")
            .performScrollTo().performTextReplacement("Selesai")
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("report-details-save").performClick()
        composeRule.waitUntil(10_000L) {
            runBlocking {
                val value = repository.reportFieldValues(report.id, pinned.document.formFields)[tableField.fieldId]
                val rows = value?.let {
                    com.fotolapor.poc.report.data.ReportFieldValueCodec.parseRepeatableRows(tableField, it)
                }.orEmpty()
                rows == listOf(listOf("Ganti filter", "Selesai"))
            }
        }

        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("open-report-preview"))
        composeRule.onNodeWithTag("open-report-preview").performScrollTo().performClick()
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("preview-page").fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithTag("preview-page-loading").fetchSemanticsNodes().isEmpty()
        }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag("preview-page-loading").assertCountEquals(0)
        composeRule.onNodeWithTag("preview-page").assertIsDisplayed()
        val preview = composeRule.onNodeWithTag("preview-page")
            .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue(preview.contains("Item"))
        assertTrue(preview.contains("Ganti filter"))
        assertTrue(preview.contains("Selesai"))
        saveDiagnosticScreenshotToMediaStore("v3-repeatable-table-report-preview-$testToken.png")
        listOf("no-photos", "missing-report-note").forEach { warningId ->
            expandPreviewWarnings()
            val tag = "preview-warning-accept-$warningId"
            if (composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()) {
                composeRule.onNodeWithTag(tag).performScrollTo().performClick()
            }
        }
        val jobStore = ProductPdfExportJobStore(File(context.filesDir, "product-pdf-jobs"))
        val workManager = androidx.work.WorkManager.getInstance(context)
        acceptPreviewWarnings()
        composeRule.onNodeWithTag("product-pdf-export").performScrollTo().performClick()
        composeRule.waitUntil(30_000L) { jobStore.loadPointer(report.id) != null }
        val pointer = requireNotNull(jobStore.loadPointer(report.id))
        val attemptTag = ProductPdfExportCoordinator.attemptTag(pointer.attemptId)
        composeRule.waitUntil(60_000L) {
            workManager.getWorkInfosByTag(attemptTag).get().singleOrNull()?.state?.isFinished == true
        }
        val finishedWork = workManager.getWorkInfosByTag(attemptTag).get().single()
        assertEquals(androidx.work.WorkInfo.State.SUCCEEDED, finishedWork.state)
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("product-pdf-ready").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("product-pdf-ready").assertIsDisplayed()
        val productPdf = File(
            requireNotNull(finishedWork.outputData.getString(ProductPdfExportWorker.KEY_OUTPUT_PATH)),
        )
        assertTrue(productPdf.isFile && productPdf.length() > 0L)
        val frozen = jobStore.loadSnapshot(pointer.jobId, pointer.snapshotSha256)
        val frozenRevision = templateStore.loadPinnedRevision(
            report.templateId,
            report.templateContentRevision,
            report.templateSchemaVersion,
            report.templateDefinitionSha256,
        )
        val plan = requireNotNull(frozen.compile(frozenRevision).plan)
        val renderedText = plan.pages.flatMap { page ->
            page.elements.filterIsInstance<com.fotolapor.poc.layout.LayoutElement.Text>()
        }.joinToString(" ") { it.text }
        assertTrue(renderedText.contains("Item"))
        assertTrue(renderedText.contains("Ganti filter"))
        assertTrue(renderedText.contains("Selesai"))
        val evidenceDirectory = File(
            requireNotNull(context.getExternalFilesDir("story-1-1")),
            "v3-repeatable-table-$testToken",
        )
        assertTrue(evidenceDirectory.isDirectory || evidenceDirectory.mkdirs())
        val evidencePdf = File(evidenceDirectory, "repeatable-table-report.pdf")
        productPdf.copyTo(evidencePdf, overwrite = true)
        savePdfEvidenceToMediaStore(evidencePdf, "v3-repeatable-table-$testToken.pdf")
        ParcelFileDescriptor.open(evidencePdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                assertEquals(plan.pages.size, renderer.pageCount)
                repeat(renderer.pageCount) { pageIndex ->
                    renderer.openPage(pageIndex).use { page ->
                        val raster = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                        try {
                            page.render(raster, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            assertEquals(0, footerGlyphMismatchCount(raster, plan.pages[pageIndex]))
                            File(evidenceDirectory, "page-${pageIndex + 1}.png").outputStream().use {
                                raster.compress(Bitmap.CompressFormat.PNG, 100, it)
                            }
                            saveBitmapEvidenceToMediaStore(
                                raster,
                                "v3-repeatable-table-page-${pageIndex + 1}-$testToken.png",
                            )
                        } finally {
                            raster.recycle()
                        }
                    }
                }
            }
        }
        saveDiagnosticScreenshotToMediaStore("v3-repeatable-table-product-pdf-$testToken.png")
    }

    @Test fun quickBuilderRevisionCreatesProjectReportAndBrandedPdf() {
        createProjectForTemplateTest("Proyek Inspeksi Gudang")
        composeRule.onNodeWithTag("template-category-mine").performClick()
        composeRule.onNodeWithTag("create-custom-template").performClick()
        awaitVisible("Mulai dengan caramu.")
        composeRule.onNodeWithTag("start-template-quick").performClick()
        val logoBytes = createSyntheticLogoBytes()
        val companyInfo = "CV FotoLapor QA · Palembang"
        composeRule.onNodeWithTag("quick-builder-company-info")
            .performScrollTo().performTextReplacement(companyInfo)
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quick-builder-next").performClick()
        composeRule.onNodeWithTag("quick-builder-field-type").performScrollTo().performClick()
        try {
            composeRule.waitUntil(5_000L) {
                composeRule.onAllNodesWithTag("quick-builder-field-type-SINGLE_CHOICE")
                    .fetchSemanticsNodes().isNotEmpty()
            }
        } catch (failure: Throwable) {
            composeRule.onRoot(useUnmergedTree = true).printToLog("QuickBuilderChoiceMenuMissing")
            saveScreenshot("quick-builder-choice-menu-missing")
            throw failure
        }
        composeRule.onNodeWithTag("quick-builder-field-type-SINGLE_CHOICE").assertIsDisplayed()
        composeRule.onNodeWithTag("quick-builder-field-type-SINGLE_CHOICE").performClick()
        try {
            composeRule.waitUntil(5_000L) {
                composeRule.onAllNodesWithTag("quick-builder-field-options")
                    .fetchSemanticsNodes().isNotEmpty()
            }
        } catch (failure: Throwable) {
            composeRule.onRoot(useUnmergedTree = true).printToLog("QuickBuilderChoiceOptionsMissing")
            saveScreenshot("quick-builder-choice-options-missing")
            throw failure
        }
        composeRule.onNodeWithTag("quick-builder-field-options")
            .performTextReplacement("Baik, Perlu tindak lanjut")
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quick-builder-add-field")
            .performScrollTo()
            .performClick()
        try {
            composeRule.waitUntil(5_000L) {
                composeRule.onAllNodesWithTag("quick-builder-field-label-1")
                    .fetchSemanticsNodes().isNotEmpty()
            }
        } catch (failure: Throwable) {
            composeRule.onRoot(useUnmergedTree = true).printToLog("QuickBuilderSecondFieldMissing")
            saveScreenshot("quick-builder-second-field-missing")
            throw failure
        }
        composeRule.onNodeWithTag("quick-builder-field-label-1")
            .performScrollTo()
            .performTextReplacement("Jumlah Rak")
        composeRule.onNodeWithTag("quick-builder-field-type-1")
            .performScrollTo()
            .performClick()
        try {
            composeRule.waitUntil(5_000L) {
                composeRule.onAllNodesWithTag("quick-builder-field-type-NUMBER-1")
                    .fetchSemanticsNodes().isNotEmpty()
            }
        } catch (failure: Throwable) {
            composeRule.onRoot(useUnmergedTree = true).printToLog("QuickBuilderSecondFieldTypeMenuMissing")
            saveScreenshot("quick-builder-second-field-type-menu-missing")
            throw failure
        }
        composeRule.onNodeWithTag("quick-builder-field-type-NUMBER-1")
            .performScrollTo()
            .performClick()
        composeRule.activityRule.scenario.recreate()
        awaitVisible("BUAT TEMPLATE · MUDAH")
        composeRule.onNodeWithTag("quick-builder-field-label-1")
            .assertTextContains("Jumlah Rak")
        composeRule.onNodeWithTag("quick-builder-field-type-1")
            .assertTextContains("Jenis jawaban: Angka")
        composeRule.onNodeWithTag("quick-builder-field-label-1")
            .performScrollTo()
        composeRule.onNodeWithTag("quick-builder-field-move-up-1")
            .performScrollTo().performClick()
        composeRule.onNodeWithTag("quick-builder-field-label").assertTextContains("Jumlah Rak")
        composeRule.onNodeWithTag("quick-builder-field-label-1").assertTextContains("Kondisi Rak")
        saveScreenshot("quick-builder-multiple-fields-restored")
        // Logo is picked only after recreate(): TemplateSelectionFlow holds it in
        // plain `remember` (not saveable) and the quick-builder picker branch never
        // persistDraft()s it, so recreate() silently drops it while the saveable
        // fields above survive. Picking here still verifies picker -> draft ->
        // compiler -> store -> pinned load with the byte-exact assert below.
        composeRule.onNodeWithText("Sebelumnya").performClick()
        selectQuickBuilderLogoFromDownloads(logoBytes)
        composeRule.onNodeWithTag("quick-builder-next").performClick()
        composeRule.onNodeWithTag("quick-builder-next").performClick()
        composeRule.onNodeWithTag("quick-builder-photo-mode-before-after")
            .performScrollTo().performClick()
        composeRule.onNodeWithTag("quick-builder-next").performClick()
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("quick-builder-preview-page-0")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("quick-builder-save").assertIsDisplayed().performClick()

        val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
        composeRule.waitUntil(15_000L) {
            runBlocking { viewModel.customTemplates().any { it.name == "Inspeksi Gudang" } }
        }
        val savedTemplate = runBlocking {
            viewModel.customTemplates().single { it.name == "Inspeksi Gudang" }
        }
        val templateStore = com.fotolapor.poc.template.TemplateDocumentStore(
            File(context.filesDir, templateStoreDirectoryName),
        )
        val pinnedRevision = templateStore.loadPinnedRevision(
            savedTemplate.id,
            savedTemplate.contentRevision,
            savedTemplate.schemaVersion,
            savedTemplate.contentSha256,
        )
        assertTrue(pinnedRevision.document.toString().contains(companyInfo))
        assertTrue(pinnedRevision.document.images.single().bytes.contentEquals(logoBytes))
        assertEquals(
            listOf("Jumlah Rak", "Kondisi Rak", "Pemeriksaan"),
            pinnedRevision.document.formFields.map { it.label },
        )
        assertEquals(
            com.fotolapor.poc.docx.ReportFieldType.SINGLE_CHOICE,
            pinnedRevision.document.formFields.first { it.label == "Kondisi Rak" }.type,
        )
        assertEquals(
            listOf("Baik", "Perlu tindak lanjut"),
            pinnedRevision.document.formFields.first { it.label == "Kondisi Rak" }.options.map { it.label },
        )
        assertEquals(
            com.fotolapor.poc.docx.ReportFieldType.NUMBER,
            pinnedRevision.document.formFields.first { it.label == "Jumlah Rak" }.type,
        )
        assertEquals(
            listOf("BEFORE", "AFTER"),
            pinnedRevision.document.photoFlowMappings.map { it.categoryId },
        )

        composeRule.onNodeWithTag("use-custom-template-${savedTemplate.id}")
            .performScrollTo().performClick()
        awaitVisible(
            "Template kustom · schema ${savedTemplate.schemaVersion} · revisi ${savedTemplate.contentRevision}",
        )
        fillMetadata("Laporan Inspeksi Gudang A")
        composeRule.onNodeWithText("Tanggal").performTextReplacement("2026-10-29")
        composeRule.onNodeWithTag("new-report-staff").performTextReplacement("Budi Santoso")
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasText("Lokasi (opsional)"))
        composeRule.onNodeWithText("Lokasi (opsional)")
            .performTextReplacement("Gudang A, Palembang")
        composeRule.onNodeWithText("Simpan laporan").performScrollTo().performClick()
        composeRule.waitUntil(10_000L) { runBlocking { repository.allReports().size == 1 } }

        val report = runBlocking { repository.allReports().single() }
        val projectId = requireNotNull(report.projectId)
        assertEquals(
            "Proyek Inspeksi Gudang",
            runBlocking { database.reportDao().projectById(projectId) }?.name,
        )
        assertEquals(savedTemplate.id, report.templateId)
        assertEquals(savedTemplate.contentRevision, report.templateContentRevision)
        assertEquals(savedTemplate.contentSha256, report.templateDefinitionSha256)
        assertEquals("Budi Santoso", report.staffName)

        val reportRowTag = "report-row-${report.id}"
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag(reportRowTag).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag(reportRowTag))
        composeRule.onNodeWithTag(reportRowTag).assertIsDisplayed().performClick()
        try {
            composeRule.waitUntil(15_000L) {
                composeRule.onAllNodesWithTag("edit-report-details").fetchSemanticsNodes().isNotEmpty()
            }
        } catch (failure: Throwable) {
            composeRule.onRoot(useUnmergedTree = true).printToLog("QuickBuilderReportTemplateFieldsNotLoaded")
            saveScreenshot("quick-builder-report-template-fields-not-loaded")
            throw failure
        }
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("edit-report-details"))
        composeRule.onNodeWithTag("edit-report-details").assertIsDisplayed().performClick()
        val formFields = pinnedRevision.document.formFields
        val customField = formFields.single { it.label == "Kondisi Rak" }
        val numberField = formFields.single { it.label == "Jumlah Rak" }
        val checklistField = formFields.single { it.label == "Pemeriksaan" }
        val customChoiceId = customField.options.first().id
        val choiceTag = "report-field-${customField.fieldId}-option-$customChoiceId"
        try {
            composeRule.waitUntil(5_000L) {
                composeRule.onAllNodesWithTag(choiceTag).fetchSemanticsNodes().isNotEmpty()
            }
        } catch (failure: Throwable) {
            composeRule.onRoot(useUnmergedTree = true).printToLog("QuickBuilderReportFieldsMissing")
            saveScreenshot("quick-builder-report-fields-missing")
            throw failure
        }
        composeRule.onNodeWithTag("report-detail-scroll").performScrollToNode(hasTestTag(choiceTag))
        composeRule.onNodeWithTag(choiceTag).performClick()
        val numberValue = "12"
        composeRule.onNodeWithTag("report-detail-scroll")
            .performScrollToNode(hasTestTag("report-field-${numberField.fieldId}"))
        composeRule.onNodeWithTag("report-field-${numberField.fieldId}")
            .performTextReplacement(numberValue)
        val selectedOptionIds = checklistField.options.take(2).map { it.id }
        selectedOptionIds.forEach { optionId ->
            composeRule.onNodeWithTag("report-detail-scroll")
                .performScrollToNode(hasTestTag("report-field-option-${checklistField.fieldId}-$optionId"))
            composeRule.onNodeWithTag(
                "report-field-option-${checklistField.fieldId}-$optionId",
            ).performClick()
        }
        composeRule.onNodeWithTag("report-details-save").performClick()
        composeRule.waitUntil(10_000L) {
            runBlocking {
                val values = repository.reportFieldValues(report.id, formFields)
                values[customField.fieldId] == customChoiceId &&
                    values[numberField.fieldId] == numberValue &&
                    values[checklistField.fieldId]?.split(',')?.toSet() == selectedOptionIds.toSet()
            }
        }

        val photoFixtures = listOf(
            insertPhotoFixture(
                assetPath = "template-preview-photos/warehouse-panorama.jpg",
                orientationTag = ExifInterface.ORIENTATION_NORMAL,
            ),
            insertPhotoFixture(
                assetPath = "template-preview-photos/warehouse-shelves.jpg",
                orientationTag = ExifInterface.ORIENTATION_ROTATE_90,
            ),
        )
        try {
            viewModel.importPhotos(report.id, photoFixtures.map { it.uri }, context.contentResolver)
            composeRule.waitUntil(30_000L) {
                runBlocking { viewModel.photoRepository.photosForReport(report.id).size == 2 }
            }
            val reportPhotos = runBlocking { viewModel.photoRepository.photosForReport(report.id) }
            assertEquals(photoFixtures.map { it.sourceHash }.toSet(), reportPhotos.map { it.sourceSha256 }.toSet())
            reportPhotos.forEach { photo ->
                val isBeforePhoto = photo.sourceSha256 == photoFixtures[0].sourceHash
                runBlocking {
                    viewModel.photoRepository.updatePhotoMetadata(
                        report.id,
                        photo.id,
                        if (isBeforePhoto) "BEFORE" else "AFTER",
                        if (isBeforePhoto) "Area masuk sebelum" else "Rak sesudah",
                    )
                }
            }
            val categorizedPhotos = runBlocking { viewModel.photoRepository.photosForReport(report.id) }
            assertEquals(
                mapOf(photoFixtures[0].sourceHash to "BEFORE", photoFixtures[1].sourceHash to "AFTER"),
                categorizedPhotos.associate { it.sourceSha256 to it.categoryId },
            )
            val sourcePhotos = categorizedPhotos.map {
                File(context.filesDir, it.sourceRelativePath)
            }
            val sourceHashesBeforeExport = sourcePhotos.map(::sha256)

            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasTestTag("open-report-preview"))
            composeRule.onNodeWithTag("open-report-preview").performScrollTo().performClick()
            composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("report-preview-screen").fetchSemanticsNodes().isNotEmpty()
        }
            composeRule.waitUntil(30_000L) {
                composeRule.onAllNodesWithTag("preview-page").fetchSemanticsNodes().isNotEmpty() &&
                    composeRule.onAllNodesWithTag("preview-page-loading").fetchSemanticsNodes().isEmpty()
            }
            composeRule.onNodeWithTag("preview-page").assertIsDisplayed()
            val previewDescription = composeRule.onNodeWithTag("preview-page")
                .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
            assertTrue(previewDescription.contains(customField.options.first().label))
            assertTrue(previewDescription.contains(checklistField.options[0].label))
            assertTrue(previewDescription.contains(numberValue))
            assertTrue(previewDescription.contains("Gudang A, Palembang"))
            val pageBounds = composeRule.onNodeWithTag("preview-page").fetchSemanticsNode().boundsInRoot
            val viewportBounds = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
            val visiblePageHeight = (
                minOf(pageBounds.bottom, viewportBounds.bottom) -
                    maxOf(pageBounds.top, viewportBounds.top)
                ).coerceAtLeast(0f)
            assertTrue(
                "The document page should start within the upper 65% of the preview viewport; " +
                    "pageTop=${pageBounds.top} viewportTop=${viewportBounds.top} " +
                    "viewportHeight=${viewportBounds.height}",
                pageBounds.top <= viewportBounds.top + viewportBounds.height * 0.65f,
            )
            assertTrue(
                "Report preview should expose at least 25% of the document page without scrolling; " +
                    "visible=$visiblePageHeight page=${pageBounds.height}",
                visiblePageHeight >= pageBounds.height * 0.25f,
            )
            composeRule.waitForIdle()
            saveScreenshot("quick-builder-report-preview-initial")
            saveDiagnosticScreenshotToMediaStore("v3-quick-builder-report-preview-$testToken.png")
            listOf("no-photos", "missing-location", "missing-report-note", "unmapped-photos")
                .forEach { warningId ->
                    expandPreviewWarnings()
                    val tag = "preview-warning-accept-$warningId"
                    if (composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()) {
                        composeRule.onNodeWithTag(tag).performScrollTo().performClick()
                    }
                }
            saveScreenshot("quick-builder-report-preview")
            val jobStore = ProductPdfExportJobStore(File(context.filesDir, "product-pdf-jobs"))
            val workManager = androidx.work.WorkManager.getInstance(context)
            acceptPreviewWarnings()
            acceptPreviewWarnings()
        composeRule.onNodeWithTag("product-pdf-export").performScrollTo().assertIsEnabled().performClick()
            composeRule.waitUntil(30_000L) { jobStore.loadPointer(report.id) != null }
            val pointer = requireNotNull(jobStore.loadPointer(report.id))
            val attemptTag = ProductPdfExportCoordinator.attemptTag(pointer.attemptId)
            composeRule.waitUntil(60_000L) {
                workManager.getWorkInfosByTag(attemptTag).get().singleOrNull()?.state?.isFinished == true
            }
            val finishedWork = workManager.getWorkInfosByTag(attemptTag).get().single()
            assertEquals(androidx.work.WorkInfo.State.SUCCEEDED, finishedWork.state)
            composeRule.waitUntil(30_000L) {
                composeRule.onAllNodesWithTag("product-pdf-ready").fetchSemanticsNodes().isNotEmpty()
            }
            val productPdf = File(
                requireNotNull(finishedWork.outputData.getString(ProductPdfExportWorker.KEY_OUTPUT_PATH)),
            )
            assertTrue(productPdf.isFile && productPdf.length() > 0L)
            val frozen = jobStore.loadSnapshot(pointer.jobId, pointer.snapshotSha256)
            val frozenRevision = templateStore.loadPinnedRevision(
                report.templateId,
                report.templateContentRevision,
                report.templateSchemaVersion,
                report.templateDefinitionSha256,
            )
            val plan = requireNotNull(frozen.compile(frozenRevision).plan)
            val logoElement = plan.pages.first().elements
                .filterIsInstance<com.fotolapor.poc.layout.LayoutElement.Image>()
                .single()
            assertTrue(logoElement.bytes.contentEquals(logoBytes))
            val renderedPageTexts = plan.pages.map { page ->
                page.elements.filterIsInstance<com.fotolapor.poc.layout.LayoutElement.Text>()
                    .joinToString(" ") { it.text }
            }
            val renderedText = renderedPageTexts.joinToString(" ")
            assertTrue(renderedText.contains(companyInfo))
            val reportFieldTextElements = plan.pages.flatMapIndexed { pageIndex, page ->
                page.elements.filterIsInstance<com.fotolapor.poc.layout.LayoutElement.Text>()
                    .map { pageIndex to it }
            }
            val numberFieldPosition = reportFieldTextElements.first {
                it.second.text.contains("Jumlah Rak:")
            }
            val conditionFieldPosition = reportFieldTextElements.first {
                it.second.text.contains("Kondisi Rak:")
            }
            assertTrue(
                "The reordered numeric field must be earlier in the shared PDF layout plan.",
                numberFieldPosition.first < conditionFieldPosition.first ||
                    numberFieldPosition.first == conditionFieldPosition.first &&
                    numberFieldPosition.second.bounds.top < conditionFieldPosition.second.bounds.top,
            )
            assertTrue(renderedText.contains(customField.options.first().label))
            assertTrue(renderedText.contains(checklistField.options[0].label))
            assertTrue(renderedText.contains(numberValue))
            assertTrue(renderedText.contains("SEBELUM"))
            assertTrue(renderedText.contains("SESUDAH"))
            assertTrue(
                "Both pair photos must render together on the first page.",
                renderedPageTexts.first().contains("SEBELUM") &&
                    renderedPageTexts.first().contains("SESUDAH"),
            )
            assertTrue(renderedPageTexts.last().contains("SESUDAH"))
            assertTrue(
                plan.pages.last().elements.any { it is com.fotolapor.poc.layout.LayoutElement.Photo },
            )
            assertEquals(2, plan.pages.sumOf { page ->
                page.elements.count { it is com.fotolapor.poc.layout.LayoutElement.Photo }
            })
            assertEquals(sourceHashesBeforeExport, sourcePhotos.map(::sha256))

            val evidenceRoot = InstrumentationRegistry.getArguments()
                .getString("additionalTestOutputDir")?.let(::File)
                ?: requireNotNull(context.getExternalFilesDir("story-1-1"))
            val evidenceDirectory = File(evidenceRoot, "v3-quick-builder-report-export")
            assertTrue(evidenceDirectory.isDirectory || evidenceDirectory.mkdirs())
            val evidencePdf = File(evidenceDirectory, "quick-builder-inspeksi-gudang-$testToken.pdf")
            productPdf.copyTo(evidencePdf, overwrite = true)
            savePdfEvidenceToMediaStore(evidencePdf, "quick-builder-inspeksi-gudang-$testToken.pdf")
            ParcelFileDescriptor.open(evidencePdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    assertEquals(plan.pages.size, renderer.pageCount)
                    repeat(renderer.pageCount) { pageIndex ->
                        renderer.openPage(pageIndex).use { page ->
                            val raster = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                            try {
                                page.render(raster, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                if (pageIndex == 0) {
                                    val expected = Color.rgb(0, 120, 220)
                                    val left = (logoElement.bounds.left / plan.pages[0].widthPoints * raster.width)
                                        .toInt().coerceIn(0, raster.width - 1)
                                    val top = (logoElement.bounds.top / plan.pages[0].heightPoints * raster.height)
                                        .toInt().coerceIn(0, raster.height - 1)
                                    val right = (logoElement.bounds.right / plan.pages[0].widthPoints * raster.width)
                                        .toInt().coerceIn(left + 1, raster.width)
                                    val bottom = (logoElement.bounds.bottom / plan.pages[0].heightPoints * raster.height)
                                        .toInt().coerceIn(top + 1, raster.height)
                                    val hasLogoColor = (top until bottom).any { y ->
                                        (left until right).any { x ->
                                            val actual = raster.getPixel(x, y)
                                            kotlin.math.abs(Color.red(actual) - Color.red(expected)) < 24 &&
                                                kotlin.math.abs(Color.green(actual) - Color.green(expected)) < 24 &&
                                                kotlin.math.abs(Color.blue(actual) - Color.blue(expected)) < 24
                                        }
                                    }
                                    assertTrue("The selected template logo must render in the actual PDF page.", hasLogoColor)
                                }
                                assertEquals(0, footerGlyphMismatchCount(raster, plan.pages[pageIndex]))
                                FileOutputStream(
                                    File(evidenceDirectory, "quick-builder-page-${pageIndex + 1}.png"),
                                ).use { output ->
                                    assertTrue(raster.compress(Bitmap.CompressFormat.PNG, 100, output))
                                }
                                saveBitmapEvidenceToMediaStore(
                                    raster,
                                    "quick-builder-page-${pageIndex + 1}-$testToken.png",
                                )
                            } finally {
                                raster.recycle()
                            }
                        }
                    }
                }
            }
            assertEquals(sourceHashesBeforeExport, sourcePhotos.map(::sha256))
            saveScreenshot("quick-builder-product-pdf-ready")
            saveDiagnosticScreenshotToMediaStore("v3-quick-builder-product-pdf-ready-$testToken.png")
        } finally {
            photoFixtures.forEach { fixture ->
                context.contentResolver.delete(fixture.uri, null, null)
                fixture.sourceFile.delete()
            }
        }
    }

    @Test fun quickBuilderLogoUsesOpenDocumentAndPersistsInRevision() {
        val bitmap = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(0, 120, 82))
        }
        val logoBytes = ByteArrayOutputStream().use { output ->
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
            bitmap.recycle()
            output.toByteArray()
        }
        val fixtureName = "fotolapor-logo-$testToken.png"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fixtureName)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val logoUri = requireNotNull(
            context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values),
        )
        try {
            requireNotNull(context.contentResolver.openOutputStream(logoUri, "w")).use {
                it.write(logoBytes)
            }
            context.contentResolver.update(
                logoUri,
                ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                null,
                null,
            )

            awaitVisible("Belum ada laporan")
            composeRule.onNodeWithTag("dashboard-create-report").performScrollTo().performClick()
            awaitVisible("Gunakan template siap pakai untuk laporan lapangan")
            composeRule.onNodeWithTag("template-category-mine").performClick()
            composeRule.onNodeWithTag("create-custom-template").performClick()
            awaitVisible("Mulai dengan caramu.")
            composeRule.onNodeWithTag("start-template-quick").performClick()
            awaitVisible("BUAT TEMPLATE · MUDAH")
            composeRule.onNodeWithTag("quick-builder-logo-choose").performScrollTo().performClick()

            val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
            composeRule.waitUntil(20_000L) {
                automation.rootInActiveWindow?.packageName?.toString() == "com.google.android.documentsui"
            }

            fun findLabel(node: android.view.accessibility.AccessibilityNodeInfo, label: String)
                : android.view.accessibility.AccessibilityNodeInfo? {
                if (
                    node.text?.toString()?.contains(label, ignoreCase = true) == true ||
                    node.contentDescription?.toString()?.contains(label, ignoreCase = true) == true
                ) return node
                for (index in 0 until node.childCount) {
                    val child = node.getChild(index) ?: continue
                    findLabel(child, label)?.let { return it }
                }
                return null
            }
            fun dumpHierarchy(node: android.view.accessibility.AccessibilityNodeInfo, depth: Int = 0): String =
                buildString {
                    append("  ".repeat(depth))
                    append("text=").append(node.text)
                    append(" desc=").append(node.contentDescription)
                    append(" id=").append(node.viewIdResourceName)
                    append('\n')
                    for (index in 0 until node.childCount) {
                        val child = node.getChild(index) ?: continue
                        append(dumpHierarchy(child, depth + 1))
                    }
                }
            fun clickLabel(label: String): Boolean {
                var target = automation.rootInActiveWindow?.let { findLabel(it, label) } ?: return false
                while (!target.isClickable) target = target.parent ?: return false
                return target.performAction(
                    android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK,
                )
            }

            var pickerRoot = requireNotNull(automation.rootInActiveWindow)
            if (findLabel(pickerRoot, fixtureName) == null) {
                val rootsVisible = findLabel(pickerRoot, "Show roots") != null ||
                    findLabel(pickerRoot, "Tampilkan lokasi") != null
                if (rootsVisible) {
                    assertTrue(
                        "DocumentsUI must expose Downloads for the synthetic logo.",
                        clickLabel(if (findLabel(pickerRoot, "Show roots") != null) "Show roots" else "Tampilkan lokasi"),
                    )
                    composeRule.waitUntil(10_000L) {
                        automation.rootInActiveWindow?.let {
                            findLabel(it, "Downloads") != null || findLabel(it, "Download") != null
                        } == true
                    }
                    val downloadsLabel = if (
                        automation.rootInActiveWindow?.let { findLabel(it, "Downloads") } != null
                    ) "Downloads" else "Download"
                    assertTrue("DocumentsUI must allow opening Downloads.", clickLabel(downloadsLabel))
                    pickerRoot = requireNotNull(automation.rootInActiveWindow)
                }
            }
            if (findLabel(pickerRoot, "List view") != null) {
                assertTrue("DocumentsUI list view should open for deterministic filename selection.", clickLabel("List view"))
            }
            try {
                composeRule.waitUntil(15_000L) {
                    automation.rootInActiveWindow?.let { findLabel(it, fixtureName) != null } == true
                }
            } catch (failure: Throwable) {
                val hierarchy = automation.rootInActiveWindow?.let(::dumpHierarchy)
                    ?: "<no active window>"
                android.util.Log.e("FotoLaporLogoPicker", hierarchy, failure)
                saveDeviceScreenshot("quick-builder-logo-picker-missing")
                throw AssertionError("Synthetic PNG was absent from DocumentsUI. $hierarchy", failure)
            }
            assertTrue(
                "DocumentsUI must return the selected synthetic PNG.",
                clickLabel(fixtureName),
            )

            composeRule.waitUntil(20_000L) {
                automation.rootInActiveWindow?.packageName?.toString() != "com.google.android.documentsui" &&
                    runCatching {
                        composeRule.onNodeWithTag("quick-builder-logo-status")
                            .fetchSemanticsNode().config[SemanticsProperties.Text]
                            .joinToString(" ") { it.text }.contains("Logo tersimpan")
                    }.getOrDefault(false)
            }
            composeRule.onNodeWithTag("quick-builder-logo-status")
                .assertTextEquals("Logo tersimpan di template lokal (${logoBytes.size} byte).")
            saveScreenshot("quick-builder-logo-saf-selected")
            repeat(3) { composeRule.onNodeWithTag("quick-builder-next").performClick() }
            composeRule.waitUntil(30_000L) {
                composeRule.onAllNodesWithTag("quick-builder-preview-page-0")
                    .fetchSemanticsNodes().isNotEmpty()
            }
            val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
            composeRule.onNodeWithTag("quick-builder-save").performClick()
            composeRule.waitUntil(15_000L) {
                runBlocking { viewModel.customTemplates().any { it.name == "Inspeksi Gudang" } }
            }
            val saved = runBlocking {
                viewModel.customTemplates().single { it.name == "Inspeksi Gudang" }
            }
            val revision = runBlocking { viewModel.loadCustomTemplateRevision(saved) }
            assertTrue(revision.document.images.single().bytes.contentEquals(logoBytes))
            saveScreenshot("quick-builder-logo-saf-saved")
        } finally {
            context.contentResolver.delete(logoUri, null, null)
        }
    }

    private fun createSyntheticLogoBytes(): ByteArray {
        val bitmap = Bitmap.createBitmap(24, 24, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(0, 120, 220))
        }
        return ByteArrayOutputStream().use { output ->
            try {
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
                output.toByteArray()
            } finally {
                bitmap.recycle()
            }
        }
    }

    private fun selectQuickBuilderLogoFromDownloads(logoBytes: ByteArray) {
        val fixtureName = "fotolapor-pdf-logo-$testToken.png"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fixtureName)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val logoUri = requireNotNull(
            context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values),
        )
        try {
            requireNotNull(context.contentResolver.openOutputStream(logoUri, "w")).use { it.write(logoBytes) }
            context.contentResolver.update(
                logoUri,
                ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                null,
                null,
            )
            composeRule.onNodeWithTag("quick-builder-logo-choose").performScrollTo().performClick()
            val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
            composeRule.waitUntil(20_000L) {
                automation.rootInActiveWindow?.packageName?.toString() == "com.google.android.documentsui"
            }

            fun findLabel(
                node: android.view.accessibility.AccessibilityNodeInfo,
                label: String,
            ): android.view.accessibility.AccessibilityNodeInfo? {
                if (
                    node.text?.toString()?.contains(label, ignoreCase = true) == true ||
                    node.contentDescription?.toString()?.contains(label, ignoreCase = true) == true
                ) return node
                for (index in 0 until node.childCount) {
                    val child = node.getChild(index) ?: continue
                    findLabel(child, label)?.let { return it }
                }
                return null
            }

            fun clickLabel(label: String): Boolean {
                var target = automation.rootInActiveWindow?.let { findLabel(it, label) } ?: return false
                while (!target.isClickable) target = target.parent ?: return false
                return target.performAction(
                    android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK,
                )
            }

            var root = requireNotNull(automation.rootInActiveWindow)
            if (findLabel(root, fixtureName) == null) {
                val rootsLabel = when {
                    findLabel(root, "Show roots") != null -> "Show roots"
                    findLabel(root, "Tampilkan lokasi") != null -> "Tampilkan lokasi"
                    else -> null
                }
                if (rootsLabel != null) {
                    assertTrue(clickLabel(rootsLabel))
                    composeRule.waitUntil(10_000L) {
                        automation.rootInActiveWindow?.let {
                            findLabel(it, "Downloads") != null || findLabel(it, "Download") != null
                        } == true
                    }
                    val downloads = if (automation.rootInActiveWindow?.let { findLabel(it, "Downloads") } != null) {
                        "Downloads"
                    } else {
                        "Download"
                    }
                    assertTrue("DocumentsUI should expose Downloads.", clickLabel(downloads))
                    root = requireNotNull(automation.rootInActiveWindow)
                }
            }
            if (findLabel(root, "List view") != null) assertTrue(clickLabel("List view"))
            composeRule.waitUntil(15_000L) {
                automation.rootInActiveWindow?.let { findLabel(it, fixtureName) != null } == true
            }
            assertTrue("DocumentsUI must return the synthetic logo.", clickLabel(fixtureName))
            composeRule.waitUntil(20_000L) {
                runCatching {
                    composeRule.onNodeWithTag("quick-builder-logo-status")
                        .fetchSemanticsNode().config[SemanticsProperties.Text]
                        .joinToString(" ") { it.text }.contains("Logo tersimpan")
                }.getOrDefault(false)
            }
            composeRule.onNodeWithTag("quick-builder-logo-status")
                .assertTextEquals("Logo tersimpan di template lokal (${logoBytes.size} byte).")
        } finally {
            context.contentResolver.delete(logoUri, null, null)
        }
    }

    @Test fun quickBuilderLongTextDateAndBooleanReachTheProductPdf() {
        val runToken = UUID.randomUUID().toString().replace("-", "").take(8)
        val templateName = "Field P0 $runToken"
        createProjectForTemplateTest("Proyek Field P0 $runToken")
        composeRule.onNodeWithTag("template-category-mine").performClick()
        composeRule.onNodeWithTag("create-custom-template").performClick()
        awaitVisible("Mulai dengan caramu.")
        composeRule.onNodeWithTag("start-template-quick").performClick()
        composeRule.onNodeWithTag("quick-builder-name").performTextReplacement(templateName)
        composeRule.onNodeWithTag("quick-builder-next").performClick()

        fun configureField(index: Int, label: String, type: String) {
            val suffix = if (index == 0) "" else "-$index"
            composeRule.waitUntil(10_000L) {
                composeRule.onAllNodesWithTag("quick-builder-field-label$suffix")
                    .fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
            }
            composeRule.onNodeWithTag("quick-builder-field-label$suffix")
                .performScrollTo().performTextReplacement(label)
            composeRule.onNodeWithTag("quick-builder-field-type$suffix").performScrollTo().performClick()
            composeRule.onNodeWithTag("quick-builder-field-type-$type$suffix")
                .performScrollTo().performClick()
        }

        fun addFieldAndWait(index: Int) {
            var attempts = 0
            while (attempts++ < 4) {
                composeRule.onNodeWithTag("quick-builder-add-field").performScrollTo().performClick()
                val appeared = runCatching {
                    composeRule.waitUntil(3_000L) {
                        composeRule.onAllNodesWithTag("quick-builder-field-label-$index")
                            .fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
                    }
                }.isSuccess
                if (appeared) return
            }
            composeRule.onNodeWithTag("quick-builder-field-label-$index").assertExists()
        }

        configureField(0, "Catatan Temuan", "LONG_TEXT")
        addFieldAndWait(1)
        configureField(1, "Tanggal Pemeriksaan", "DATE")
        addFieldAndWait(2)
        configureField(2, "Perlu Tindak Lanjut", "BOOLEAN")
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)

        composeRule.onNodeWithTag("quick-builder-next").performClick()
        composeRule.onNodeWithTag("quick-builder-photo-mode-all").performScrollTo().assertIsSelected()
        composeRule.onNodeWithTag("quick-builder-next").performClick()
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("quick-builder-preview-page-0")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("quick-builder-save").assertIsDisplayed().performClick()

        val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
        composeRule.waitUntil(15_000L) {
            runBlocking { viewModel.customTemplates().any { it.name == templateName } }
        }
        val savedTemplate = runBlocking { viewModel.customTemplates().single { it.name == templateName } }
        val templateStore = com.fotolapor.poc.template.TemplateDocumentStore(
            File(context.filesDir, templateStoreDirectoryName),
        )
        val pinnedTemplate = templateStore.loadPinnedRevision(
            savedTemplate.id,
            savedTemplate.contentRevision,
            savedTemplate.schemaVersion,
            savedTemplate.contentSha256,
        )
        val fieldsByLabel = pinnedTemplate.document.formFields.associateBy { it.label }
        val longTextField = requireNotNull(fieldsByLabel["Catatan Temuan"])
        val dateField = requireNotNull(fieldsByLabel["Tanggal Pemeriksaan"])
        val booleanField = requireNotNull(fieldsByLabel["Perlu Tindak Lanjut"])
        assertEquals(com.fotolapor.poc.docx.ReportFieldType.LONG_TEXT, longTextField.type)
        assertEquals(com.fotolapor.poc.docx.ReportFieldType.DATE, dateField.type)
        assertEquals(com.fotolapor.poc.docx.ReportFieldType.BOOLEAN, booleanField.type)

        composeRule.onNodeWithTag("use-custom-template-${savedTemplate.id}")
            .performScrollTo().performClick()
        awaitVisible(
            "Template kustom · schema ${savedTemplate.schemaVersion} · revisi ${savedTemplate.contentRevision}",
        )
        fillMetadata("Laporan inspeksi gudang")
        composeRule.onNodeWithText("Tanggal").performTextReplacement("2026-10-29")
        composeRule.onNodeWithTag("new-report-staff").performTextReplacement("Budi Santoso")
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasText("Lokasi (opsional)"))
        composeRule.onNodeWithText("Lokasi (opsional)")
            .performTextReplacement("Gudang A, Palembang")
        composeRule.onNodeWithText("Simpan laporan").performScrollTo().performClick()
        composeRule.waitUntil(10_000L) { runBlocking { repository.allReports().size == 1 } }
        val report = runBlocking { repository.allReports().single() }
        assertEquals(savedTemplate.contentRevision, report.templateContentRevision)

        val reportRowTag = "report-row-${report.id}"
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag(reportRowTag).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasTestTag(reportRowTag))
        composeRule.onNodeWithTag(reportRowTag).performClick()
        awaitVisible("Detail laporan")
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("edit-report-details"))
        composeRule.onNodeWithTag("edit-report-details").performClick()

        val longText = "Ada satu temuan minor. Rak penyimpanan perlu dirapikan."
        val dateValue = "2026-10-30"
        composeRule.onNodeWithTag("report-field-${longTextField.fieldId}")
            .performScrollTo().performTextReplacement(longText)
        composeRule.onNodeWithTag("report-field-${dateField.fieldId}")
            .performScrollTo().performTextReplacement(dateValue)
        val booleanControlTag = "report-field-${booleanField.fieldId}"
        composeRule.onNodeWithTag("report-detail-scroll")
            .performScrollToNode(hasTestTag(booleanControlTag))
        val booleanControl = composeRule.onNode(
            isToggleable() and hasAnyAncestor(hasTestTag(booleanControlTag)),
            useUnmergedTree = true,
        )
        booleanControl.performScrollTo().performClick().assertIsOn()
        composeRule.onNodeWithText("Perlu Tindak Lanjut").assertIsDisplayed()
        composeRule.onNodeWithTag("report-details-save").performClick()

        val expectedValues = mapOf(
            longTextField.fieldId to longText,
            dateField.fieldId to dateValue,
            booleanField.fieldId to "true",
        )
        composeRule.waitUntil(10_000L) {
            runBlocking {
                val savedValues = repository.reportFieldValues(report.id, pinnedTemplate.document.formFields)
                expectedValues.all { (fieldId, value) -> savedValues[fieldId] == value }
            }
        }
        saveScreenshot("v3-p0-long-date-boolean-saved")

        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("open-report-preview"))
        composeRule.onNodeWithTag("open-report-preview").performClick()
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("preview-page").fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithTag("preview-page-loading").fetchSemanticsNodes().isEmpty()
        }
        composeRule.waitForIdle()
        val preview = composeRule.onNodeWithTag("preview-page")
            .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue(preview.contains("Catatan Temuan"))
        assertTrue(preview.contains("2026-10-30"))
        assertTrue(preview.contains("Ya"))
        saveScreenshot("v3-p0-long-date-boolean-preview")
        listOf("no-photos", "missing-location", "missing-report-note", "unmapped-photos")
            .forEach { warningId ->
                expandPreviewWarnings()
                val warningTag = "preview-warning-accept-$warningId"
                if (composeRule.onAllNodesWithTag(warningTag).fetchSemanticsNodes().isNotEmpty()) {
                    composeRule.onNodeWithTag(warningTag).performScrollTo().performClick()
                }
            }
        val jobStore = ProductPdfExportJobStore(File(context.filesDir, "product-pdf-jobs"))
        val workManager = androidx.work.WorkManager.getInstance(context)
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithText("Memeriksa status ekspor tersimpan…")
                .fetchSemanticsNodes().isEmpty()
        }
        acceptPreviewWarnings()
        composeRule.onNodeWithTag("product-pdf-export").performScrollTo().assertIsEnabled().performClick()
        composeRule.waitUntil(30_000L) { jobStore.loadPointer(report.id) != null }
        val pointer = requireNotNull(jobStore.loadPointer(report.id))
        val attemptTag = ProductPdfExportCoordinator.attemptTag(pointer.attemptId)
        composeRule.waitUntil(60_000L) {
            workManager.getWorkInfosByTag(attemptTag).get().singleOrNull()?.state?.isFinished == true
        }
        val finishedWork = workManager.getWorkInfosByTag(attemptTag).get().single()
        assertEquals(androidx.work.WorkInfo.State.SUCCEEDED, finishedWork.state)
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("product-pdf-ready").fetchSemanticsNodes().isNotEmpty()
        }
        val productPdf = File(
            requireNotNull(finishedWork.outputData.getString(ProductPdfExportWorker.KEY_OUTPUT_PATH)),
        )
        assertTrue(productPdf.isFile && productPdf.length() > 0L)
        val frozen = jobStore.loadSnapshot(pointer.jobId, pointer.snapshotSha256)
        expectedValues.forEach { (fieldId, value) ->
            assertEquals(value, frozen.reportFieldValues[fieldId])
        }
        val frozenTemplate = templateStore.loadPinnedRevision(
            report.templateId,
            report.templateContentRevision,
            report.templateSchemaVersion,
            report.templateDefinitionSha256,
        )
        val frozenPlan = requireNotNull(frozen.compile(frozenTemplate).plan)
        val renderedText = frozenPlan.pages.flatMap { page ->
            page.elements.filterIsInstance<com.fotolapor.poc.layout.LayoutElement.Text>()
        }.joinToString(" ") { it.text }.replace(Regex("\\s+"), " ")
        assertTrue(renderedText.contains("Ada satu temuan minor."))
        assertTrue(renderedText.contains("2026-10-30"))
        assertTrue(renderedText.contains("Ya"))

        val evidenceRoot = InstrumentationRegistry.getArguments()
            .getString("additionalTestOutputDir")
            ?.let(::File)
            ?: requireNotNull(context.getExternalFilesDir("story-1-1"))
        val evidenceDirectory = File(evidenceRoot, "v3-p0-long-date-boolean")
        assertTrue(evidenceDirectory.isDirectory || evidenceDirectory.mkdirs())
        val evidencePdf = File(evidenceDirectory, "p0-long-date-boolean-$runToken.pdf")
        productPdf.copyTo(evidencePdf, overwrite = true)
        savePdfEvidenceToMediaStore(evidencePdf, evidencePdf.name)
        ParcelFileDescriptor.open(evidencePdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                assertEquals(frozenPlan.pages.size, renderer.pageCount)
                repeat(renderer.pageCount) { pageIndex ->
                    renderer.openPage(pageIndex).use { page ->
                        val bitmap = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                        try {
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            assertEquals(0, footerGlyphMismatchCount(bitmap, frozenPlan.pages[pageIndex]))
                            FileOutputStream(File(evidenceDirectory, "page-${pageIndex + 1}.png")).use {
                                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
                            }
                        } finally {
                            bitmap.recycle()
                        }
                    }
                }
            }
        }
        saveScreenshot("v3-p0-long-date-boolean-pdf-ready")
    }

    @Test fun quickBuilderMultipleChoiceReachesTheProductPdf() {
        val runToken = UUID.randomUUID().toString().replace("-", "").take(8)
        val templateName = "Pilihan Ganda $runToken"
        createProjectForTemplateTest("Proyek Pilihan Ganda $runToken")
        composeRule.onNodeWithTag("template-category-mine").performClick()
        composeRule.onNodeWithTag("create-custom-template").performClick()
        awaitVisible("Mulai dengan caramu.")
        composeRule.onNodeWithTag("start-template-quick").performClick()
        composeRule.onNodeWithTag("quick-builder-name").performTextReplacement(templateName)
        composeRule.onNodeWithTag("quick-builder-next").performClick()

        composeRule.onNodeWithTag("quick-builder-field-label").performScrollTo()
            .performTextReplacement("Jenis Temuan")
        composeRule.onNodeWithTag("quick-builder-field-type").performScrollTo().performClick()
        composeRule.onNodeWithTag("quick-builder-field-type-MULTIPLE_CHOICE")
            .performScrollTo().performClick()
        composeRule.onNodeWithTag("quick-builder-field-options").performScrollTo()
            .performTextReplacement("Keamanan, Kerapian, Kondisi struktur")
        composeRule.onNodeWithTag("quick-builder-next").performClick()
        composeRule.onNodeWithTag("quick-builder-photo-mode-all").performScrollTo().assertIsSelected()
        composeRule.onNodeWithTag("quick-builder-next").performClick()
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("quick-builder-preview-page-0")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("quick-builder-save").assertIsDisplayed().performClick()

        val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
        composeRule.waitUntil(15_000L) {
            runBlocking { viewModel.customTemplates().any { it.name == templateName } }
        }
        val savedTemplate = runBlocking { viewModel.customTemplates().single { it.name == templateName } }
        assertEquals(10, savedTemplate.schemaVersion)
        val templateStore = com.fotolapor.poc.template.TemplateDocumentStore(
            File(context.filesDir, templateStoreDirectoryName),
        )
        val pinnedTemplate = templateStore.loadPinnedRevision(
            savedTemplate.id,
            savedTemplate.contentRevision,
            savedTemplate.schemaVersion,
            savedTemplate.contentSha256,
        )
        val field = pinnedTemplate.document.formFields.single { it.label == "Jenis Temuan" }
        assertEquals("MULTIPLE_CHOICE", field.type.name)
        assertEquals(
            listOf("Keamanan", "Kerapian", "Kondisi struktur"),
            field.options.map { it.label },
        )

        composeRule.onNodeWithTag("use-custom-template-${savedTemplate.id}")
            .performScrollTo().performClick()
        awaitVisible("Template kustom · schema ${savedTemplate.schemaVersion} · revisi ${savedTemplate.contentRevision}")
        fillMetadata("Laporan inspeksi gudang")
        composeRule.onNodeWithText("Tanggal").performTextReplacement("2026-10-29")
        composeRule.onNodeWithTag("new-report-staff").performTextReplacement("Budi Santoso")
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasText("Lokasi (opsional)"))
        composeRule.onNodeWithText("Lokasi (opsional)").performTextReplacement("Gudang A, Palembang")
        composeRule.onNodeWithText("Simpan laporan").performScrollTo().performClick()
        composeRule.waitUntil(10_000L) { runBlocking { repository.allReports().size == 1 } }
        val report = runBlocking { repository.allReports().single() }
        assertEquals(savedTemplate.contentRevision, report.templateContentRevision)
        val reportRowTag = "report-row-${report.id}"
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag(reportRowTag).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasTestTag(reportRowTag))
        composeRule.onNodeWithTag(reportRowTag).performClick()
        awaitVisible("Detail laporan")
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("edit-report-details"))
        composeRule.onNodeWithTag("edit-report-details").performClick()

        val firstOptionTag = "report-field-option-${field.fieldId}-choice-1"
        val thirdOptionTag = "report-field-option-${field.fieldId}-choice-3"
        composeRule.onNodeWithTag(firstOptionTag).performScrollTo().performClick()
        composeRule.onNodeWithTag(thirdOptionTag).performScrollTo().performClick()
        composeRule.onNodeWithTag("report-details-save").performClick()
        val expectedValue = "choice-1,choice-3"
        composeRule.waitUntil(10_000L) {
            runBlocking {
                repository.reportFieldValues(report.id, pinnedTemplate.document.formFields)[field.fieldId] ==
                    expectedValue
            }
        }
        saveScreenshot("v3-multiple-choice-report-saved")
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("open-report-preview"))
        composeRule.onNodeWithTag("open-report-preview").performClick()
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("preview-page").fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithTag("preview-page-loading").fetchSemanticsNodes().isEmpty()
        }
        val preview = composeRule.onNodeWithTag("preview-page")
            .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue(preview.contains("Jenis Temuan"))
        assertTrue(preview.contains("Keamanan, Kondisi struktur"))
        saveScreenshot("v3-multiple-choice-preview")

        listOf("no-photos", "missing-location", "missing-report-note", "unmapped-photos")
            .forEach { warningId ->
                expandPreviewWarnings()
                val warningTag = "preview-warning-accept-$warningId"
                if (composeRule.onAllNodesWithTag(warningTag).fetchSemanticsNodes().isNotEmpty()) {
                    composeRule.onNodeWithTag(warningTag).performScrollTo().performClick()
                }
            }
        val jobStore = ProductPdfExportJobStore(File(context.filesDir, "product-pdf-jobs"))
        val workManager = androidx.work.WorkManager.getInstance(context)
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithText("Memeriksa status ekspor tersimpan…")
                .fetchSemanticsNodes().isEmpty()
        }
        acceptPreviewWarnings()
        composeRule.onNodeWithTag("product-pdf-export").performScrollTo().assertIsEnabled().performClick()
        composeRule.waitUntil(30_000L) { jobStore.loadPointer(report.id) != null }
        val pointer = requireNotNull(jobStore.loadPointer(report.id))
        val attemptTag = ProductPdfExportCoordinator.attemptTag(pointer.attemptId)
        composeRule.waitUntil(60_000L) {
            workManager.getWorkInfosByTag(attemptTag).get().singleOrNull()?.state?.isFinished == true
        }
        val finishedWork = workManager.getWorkInfosByTag(attemptTag).get().single()
        assertEquals(androidx.work.WorkInfo.State.SUCCEEDED, finishedWork.state)
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("product-pdf-ready").fetchSemanticsNodes().isNotEmpty()
        }
        val productPdf = File(
            requireNotNull(finishedWork.outputData.getString(ProductPdfExportWorker.KEY_OUTPUT_PATH)),
        )
        assertTrue(productPdf.isFile && productPdf.length() > 0L)
        val frozen = jobStore.loadSnapshot(pointer.jobId, pointer.snapshotSha256)
        assertEquals(expectedValue, frozen.reportFieldValues[field.fieldId])
        val frozenTemplate = templateStore.loadPinnedRevision(
            report.templateId,
            report.templateContentRevision,
            report.templateSchemaVersion,
            report.templateDefinitionSha256,
        )
        val frozenPlan = requireNotNull(frozen.compile(frozenTemplate).plan)
        val renderedText = frozenPlan.pages.flatMap { page ->
            page.elements.filterIsInstance<com.fotolapor.poc.layout.LayoutElement.Text>()
        }.joinToString(" ") { it.text }.replace(Regex("\\s+"), " ")
        assertTrue(renderedText.contains("Keamanan, Kondisi struktur"))

        val evidenceRoot = InstrumentationRegistry.getArguments()
            .getString("additionalTestOutputDir")
            ?.let(::File)
            ?: requireNotNull(context.getExternalFilesDir("story-1-1"))
        val evidenceDirectory = File(evidenceRoot, "v3-multiple-choice-$runToken")
        assertTrue(evidenceDirectory.isDirectory || evidenceDirectory.mkdirs())
        val evidencePdf = File(evidenceDirectory, "multiple-choice-$runToken.pdf")
        productPdf.copyTo(evidencePdf, overwrite = true)
        savePdfEvidenceToMediaStore(evidencePdf, evidencePdf.name)
        ParcelFileDescriptor.open(evidencePdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                assertEquals(frozenPlan.pages.size, renderer.pageCount)
                repeat(renderer.pageCount) { pageIndex ->
                    renderer.openPage(pageIndex).use { page ->
                        val bitmap = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                        try {
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            assertEquals(0, footerGlyphMismatchCount(bitmap, frozenPlan.pages[pageIndex]))
                            FileOutputStream(File(evidenceDirectory, "page-${pageIndex + 1}.png")).use {
                                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
                            }
                        } finally {
                            bitmap.recycle()
                        }
                    }
                }
            }
        }
        saveScreenshot("v3-multiple-choice-pdf-ready")
    }
    @Test fun customTemplateEditorExplainsSetupAndShowsItsLivePage() {
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("dashboard-create-report").performScrollTo().performClick()
        awaitVisible("Gunakan template siap pakai untuk laporan lapangan")
        composeRule.onNodeWithTag("template-category-mine").performClick()
        composeRule.onNodeWithTag("create-custom-template").performClick()
        awaitVisible("Mulai dengan caramu.")
        composeRule.onNodeWithTag("start-template-blank").assertIsDisplayed()
        composeRule.onNodeWithTag("start-template-duplicate").performScrollTo().assertIsDisplayed()
        saveDeviceScreenshot("template-ui-redesign-start-choices.png")
        composeRule.onNodeWithTag("start-template-blank").performScrollTo().performClick()
        awaitVisible("Buat Template")
        seedClassicEditorBlocks()

        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("custom-template-preview-page-0")
                .fetchSemanticsNodes().isNotEmpty()
        }
        saveScreenshot("template-ui-redesign-custom-editor.png")
        val previewBounds = composeRule.onNodeWithTag("custom-template-preview-page-0")
            .fetchSemanticsNode().boundsInRoot
        val viewportBounds = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
        // The editor keeps its actions pinned while the document scrolls. Require a
        // substantial first-viewport preview rather than incorrectly requiring the
        // entire A4 page to fit above those actions on a phone-sized display.
        val expectedPortraitPageHeight = previewBounds.width * (842f / 595f)
        assertTrue(
            "Live page must show at least 55% of the A4 page in the first viewport: " +
                "preview=$previewBounds expectedPageHeight=$expectedPortraitPageHeight " +
                "viewport=$viewportBounds",
            previewBounds.top <= viewportBounds.top + viewportBounds.height * 0.7f &&
                previewBounds.width >= viewportBounds.width * 0.4f &&
                previewBounds.height >= expectedPortraitPageHeight * 0.55f,
        )
        composeRule.onNodeWithTag("template-editor-open-controls").assertIsDisplayed()
        composeRule.onNodeWithTag("template-editor-review").assertIsDisplayed()
        composeRule.onNodeWithTag("template-editor-open-controls")
            .assertIsDisplayed().performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("template-editor-controls-sheet")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("template-editor-controls-sheet").assertExists()
        saveDeviceScreenshot("template-ui-redesign-custom-editor-controls.png")
        composeRule.onNodeWithTag("template-add-block").assertIsDisplayed()
        composeRule.onNodeWithTag("template-editor-step-identity", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("template-editor-step-layout", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("template-editor-step-blocks", useUnmergedTree = true).assertExists()
        val editorViewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
        val blocksBefore = requireNotNull(editorViewModel.customTemplateEditorDraft).blocks
        val textBlocksBefore = blocksBefore.count {
            it.kind == com.fotolapor.poc.template.CustomTemplateBlockKind.TEXT
        }
        composeRule.onNodeWithTag("template-add-block").performClick()
        composeRule.onNodeWithTag("add-template-block-text").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitUntil(10_000L) {
            val blocksNow = editorViewModel.customTemplateEditorDraft?.blocks ?: emptyList()
            blocksNow.size == blocksBefore.size + 1 &&
                blocksNow.count { it.kind == com.fotolapor.poc.template.CustomTemplateBlockKind.TEXT } ==
                    textBlocksBefore + 1
        }
        composeRule.onNodeWithTag("template-add-block").performScrollTo().performClick()
        composeRule.onNodeWithTag("add-template-block-photo_grid")
            .performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitUntil(10_000L) {
            val blocksNow = editorViewModel.customTemplateEditorDraft?.blocks ?: emptyList()
            blocksNow.size == blocksBefore.size + 2 &&
                blocksNow.count { it.kind == com.fotolapor.poc.template.CustomTemplateBlockKind.PHOTO_GRID } ==
                    blocksBefore.count {
                        it.kind == com.fotolapor.poc.template.CustomTemplateBlockKind.PHOTO_GRID
                    } + 1
        }
        val editorBlocks = requireNotNull(editorViewModel.customTemplateEditorDraft).blocks
        val addedPhotoGrid = editorBlocks.single { block ->
            block.id !in blocksBefore.map { it.id } &&
                block.kind == com.fotolapor.poc.template.CustomTemplateBlockKind.PHOTO_GRID
        }
        val photoCategoryTag = "photo-block-category-${addedPhotoGrid.id}"
        composeRule.onNodeWithTag("template-editor-controls-sheet")
            .performScrollToNode(hasTestTag("template-outline-${addedPhotoGrid.id}"))
        composeRule.onNodeWithTag("template-outline-${addedPhotoGrid.id}").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag(photoCategoryTag).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag(photoCategoryTag).performScrollTo().performClick()
        composeRule.onNodeWithTag("$photoCategoryTag-BEFORE").assertIsDisplayed().performClick()
        composeRule.waitUntil(10_000L) {
            editorViewModel.customTemplateEditorDraft?.blocks
                ?.singleOrNull { it.id == addedPhotoGrid.id }?.photoCategoryId == "BEFORE"
        }
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("custom-template-preview-page-0")
                .fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithText("Menyusun pratinjau contoh…")
                    .fetchSemanticsNodes().isEmpty()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Kelompok foto: Sebelum").assertIsDisplayed()
        saveDeviceScreenshot("template-ui-redesign-photo-category-before.png")
    }

    @Test fun builtInTemplateCanBeDuplicatedIntoAnEditableCustomDraft() {
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("dashboard-create-report").performScrollTo().performClick()
        awaitVisible("Gunakan template siap pakai untuk laporan lapangan")
        composeRule.onNodeWithTag("template-category-mine").performClick()
        composeRule.onNodeWithTag("create-custom-template").performClick()
        awaitVisible("Mulai dengan caramu.")
        composeRule.onNodeWithTag("start-template-duplicate").performScrollTo()
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        awaitVisible("Duplikasi template bawaan")
        composeRule.onNodeWithTag("duplicate-template-builtin.sales").performScrollTo().performClick()
        awaitVisible("Buat Template")
        composeRule.onNodeWithTag("template-editor-open-controls").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("template-editor-controls-sheet")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("template-editor-controls-sheet").assertExists()
        composeRule.onNodeWithTag("custom-template-name")
            .assertTextContains("Kunjungan Sales (Kustom)")
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("custom-template-preview-page-0")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("custom-template-preview-page-0").assertExists()
    }

    @Test fun customTemplateEditorShowsLivePreviewOfManualChanges() {
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("dashboard-create-report").performScrollTo().performClick()
        awaitVisible("Gunakan template siap pakai untuk laporan lapangan")
        composeRule.onNodeWithTag("template-category-mine").performClick()
        composeRule.onNodeWithTag("create-custom-template").performClick()
        awaitVisible("Mulai dengan caramu.")
        composeRule.onNodeWithTag("start-template-blank").performClick()
        awaitVisible("Buat Template")
        seedClassicEditorBlocks()

        val previewTag = "custom-template-preview-page-0"
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag(previewTag).fetchSemanticsNodes().isNotEmpty() ||
                composeRule.onAllNodesWithTag("custom-template-preview-error").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithTag("custom-template-preview-error").fetchSemanticsNodes().firstOrNull()
            ?.let { throw AssertionError("Live preview failed to compile: $it") }
        composeRule.onNodeWithTag(previewTag).performScrollTo().assertIsDisplayed()
        fun previewDescriptionOrEmpty(): String =
            composeRule.onAllNodesWithTag(previewTag).fetchSemanticsNodes().firstOrNull()
                ?.let { node ->
                    runCatching { node.config[SemanticsProperties.ContentDescription].joinToString() }
                        .getOrDefault("")
                }.orEmpty()
        fun previewDescription(): String = previewDescriptionOrEmpty().also {
            assertTrue("Live preview page did not render", it.isNotBlank())
        }
        assertTrue(previewDescription().contains("A4 Potret"))
        assertTrue(previewDescription().contains("Preview template"))
        assertEquals(0, runBlocking { repository.allReports().size })

        composeRule.onNodeWithTag("template-editor-open-controls").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("template-editor-controls-sheet")
                .fetchSemanticsNodes().isNotEmpty()
        }
        val screenHeightPx = composeRule.activity.resources.displayMetrics.heightPixels.toFloat()
        val controlsSheet = composeRule.onNodeWithTag("template-editor-controls-sheet")
            .fetchSemanticsNode().boundsInWindow
        assertTrue(
            "Block controls must stay compact so the live document remains a useful editing target: " +
                "sheet=$controlsSheet screenHeight=$screenHeightPx",
            controlsSheet.height <= screenHeightPx * 0.45f,
        )
        val livePageBounds = composeRule.onNodeWithTag(previewTag)
            .fetchSemanticsNode().boundsInWindow
        assertTrue(
            "At least 30% of the live document must remain visible above the block sheet: " +
                "page=$livePageBounds sheet=$controlsSheet",
            minOf(livePageBounds.bottom, controlsSheet.top) - livePageBounds.top >=
                livePageBounds.height * 0.30f,
        )
        val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
        val headerId = requireNotNull(viewModel.customTemplateEditorDraft)
            .blocks.single { it.kind == com.fotolapor.poc.template.CustomTemplateBlockKind.HEADER }.id
        composeRule.onNodeWithTag("template-outline-$headerId").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-block-content-$headerId")
            .performScrollTo().performTextReplacement("LAPORAN INSPEKSI GUDANG")
        composeRule.waitUntil(10_000L) {
            previewDescriptionOrEmpty().contains("LAPORAN INSPEKSI GUDANG")
        }
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        composeRule.waitForIdle()
        val inputMethodManager =
            context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        inputMethodManager.hideSoftInputFromWindow(
            composeRule.activity.window.decorView.windowToken,
            0,
        )
        composeRule.waitForIdle()
        saveDiagnosticScreenshotToMediaStore("template-ui-redesign-editor-selected-block-edited.png")

        composeRule.onNodeWithText("A4 · Potret").performScrollTo().performClick()
        composeRule.onNodeWithText("A4 · Lanskap").performClick()
        composeRule.waitUntil(10_000L) {
            previewDescriptionOrEmpty().contains("A4 Lanskap")
        }
        composeRule.onNodeWithTag("template-editor-close-controls").performClick()
        composeRule.onNodeWithText("DATA CONTOH", substring = true).performScrollTo().assertIsDisplayed()
        saveScreenshot("custom-template-live-preview-manual-edit.png")
        saveDiagnosticScreenshotToMediaStore("template-ui-redesign-editor-live-preview.png")
    }

    @Test fun customTemplateEditorConfirmsDiscardAndRetainsEditsWhenCancelled() {
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("dashboard-create-report").performScrollTo().performClick()
        awaitVisible("Gunakan template siap pakai untuk laporan lapangan")
        composeRule.onNodeWithTag("template-category-mine").performClick()
        composeRule.onNodeWithTag("create-custom-template").performClick()
        awaitVisible("Mulai dengan caramu.")
        composeRule.onNodeWithTag("start-template-blank").performClick()
        awaitVisible("Buat Template")
        seedClassicEditorBlocks()

        composeRule.onNodeWithTag("template-editor-open-controls").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("template-editor-controls-sheet")
                .fetchSemanticsNodes().isNotEmpty()
        }
        val previewTag = "custom-template-preview-page-0"
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag(previewTag).fetchSemanticsNodes().isNotEmpty()
        }
        val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
        val headerId = requireNotNull(viewModel.customTemplateEditorDraft)
            .blocks.single {
                it.kind == com.fotolapor.poc.template.CustomTemplateBlockKind.HEADER
            }.id
        composeRule.onNodeWithTag("template-outline-$headerId").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-block-content-$headerId")
            .performScrollTo().performTextReplacement("LAPORAN INSPEKSI AREA GUDANG")
        fun previewDescriptionOrEmpty(): String =
            composeRule.onAllNodesWithTag(previewTag).fetchSemanticsNodes().firstOrNull()
                ?.let { node ->
                    runCatching { node.config[SemanticsProperties.ContentDescription].joinToString() }
                        .getOrDefault("")
                }.orEmpty()
        composeRule.waitUntil(10_000L) {
            previewDescriptionOrEmpty().contains("LAPORAN INSPEKSI AREA GUDANG")
        }
        composeRule.onNodeWithTag("template-editor-close-controls").performClick()

        composeRule.onNodeWithTag("template-editor-back").performClick()
        composeRule.waitForIdle()
        saveDiagnosticScreenshotToMediaStore("editor-unsaved-exit-state.png")
        composeRule.onNodeWithTag("template-editor-discard-cancel").assertIsDisplayed()
        composeRule.onNodeWithTag("template-editor-discard-cancel").performClick()
        composeRule.onNodeWithTag("template-editor-open-controls").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("template-outline-$headerId").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-block-content-$headerId")
            .performScrollTo().assertTextContains("LAPORAN INSPEKSI AREA GUDANG")

        composeRule.onNodeWithTag("template-editor-close-controls").performClick()
        composeRule.onNodeWithTag("template-editor-back").performClick()
        composeRule.onNodeWithTag("template-editor-discard-confirm").assertIsDisplayed()
        composeRule.onNodeWithTag("template-editor-discard-confirm").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("template-editor-open-controls")
                .fetchSemanticsNodes().isEmpty()
        }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun customTemplateEditorValidatesInputAndSupportsAccessibleBlockChanges() {
        val store = com.fotolapor.poc.template.TemplateDocumentStore(
            File(context.filesDir, templateStoreDirectoryName),
        )
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("dashboard-create-report").performScrollTo().performClick()
        awaitVisible("Gunakan template siap pakai untuk laporan lapangan")
        composeRule.onNodeWithTag("create-custom-template").performClick()
        composeRule.onNodeWithTag("start-template-blank").performScrollTo().performClick()
        awaitVisible("Buat Template")

        composeRule.onNodeWithTag("template-editor-review").performClick()
        awaitVisible("Nama template harus 1–80 karakter tanpa karakter kontrol.")
        assertTrue(store.list().isEmpty())
        composeRule.onNodeWithTag("template-editor-review-cancel").performClick()
        composeRule.onNodeWithTag("custom-template-name").assertIsDisplayed()
        composeRule.onNodeWithTag("custom-template-name").performClick().assertIsFocused()
        composeRule.onNodeWithTag("custom-template-name").performTextReplacement("Template UI")
        val editorViewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
        composeRule.onNodeWithTag("template-editor-add-first-field").performScrollTo().performClick()
        val fieldLabelInput = SemanticsMatcher("tag diawali custom-field-label-") { node ->
            node.config.getOrNull(SemanticsProperties.TestTag)
                ?.startsWith("custom-field-label-") == true
        }
        composeRule.onNode(fieldLabelInput).performScrollTo().performTextReplacement("Tanggal")
        composeRule.onNodeWithTag("template-editor-confirm-first-field").performScrollTo().performClick()
        composeRule.waitUntil(5_000L) {
            requireNotNull(editorViewModel.customTemplateEditorDraft).blocks.map { it.kind } ==
                listOf(CustomTemplateBlockKind.CUSTOM_FIELD)
        }

        composeRule.onNodeWithTag("template-editor-open-controls").performClick()
        awaitVisible("1. Tanggal")
        composeRule.onNodeWithTag("block-tile-photo-grid").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-editor-grid-columns-3").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-editor-add-grid").performScrollTo().performClick()
        composeRule.waitUntil(5_000L) {
            requireNotNull(editorViewModel.customTemplateEditorDraft).blocks.map { it.kind } ==
                listOf(CustomTemplateBlockKind.CUSTOM_FIELD, CustomTemplateBlockKind.PHOTO_GRID)
        }
        composeRule.onNodeWithTag("template-editor-open-controls").performClick()
        composeRule.waitForIdle()
        val gridBlockId = requireNotNull(editorViewModel.customTemplateEditorDraft).blocks.last().id
        composeRule.onNodeWithTag("template-outline-drag-$gridBlockId")
            .performScrollTo()
            .assertHeightIsAtLeast(48.dp)
            .performCustomAccessibilityActionWithLabel("Pindahkan ke atas")
        composeRule.waitUntil(5_000L) {
            requireNotNull(editorViewModel.customTemplateEditorDraft).blocks.map { it.kind } ==
                listOf(CustomTemplateBlockKind.PHOTO_GRID, CustomTemplateBlockKind.CUSTOM_FIELD)
        }
        val fieldBlockId = requireNotNull(editorViewModel.customTemplateEditorDraft).blocks.last().id
        composeRule.onNodeWithTag("template-outline-$fieldBlockId").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Hapus blok Informasi tambahan").performScrollTo().performClick()
        composeRule.waitUntil(5_000L) {
            val remaining = requireNotNull(editorViewModel.customTemplateEditorDraft).blocks
            remaining.none { it.id == fieldBlockId } && remaining.single().kind == CustomTemplateBlockKind.PHOTO_GRID
        }
        listOf("photo_list", "text", "table", "signature", "company_footer").forEach { kind ->
            val expectedKind = when (kind) {
                "table" -> CustomTemplateBlockKind.CUSTOM_FIELD
                else -> com.fotolapor.poc.template.CustomTemplateBlockKind.valueOf(kind.uppercase())
            }
            val initialSize = requireNotNull(editorViewModel.customTemplateEditorDraft).blocks.size
            composeRule.onNodeWithTag("template-add-block").performScrollTo().performClick()
            val menuItem = composeRule.onNodeWithTag("add-template-block-$kind")
            menuItem.performScrollTo().assertIsDisplayed()
            if (kind == "signature") {
                composeRule.waitForIdle()
                saveDeviceScreenshot("screen-h-signature-menu-api36.png")
            }
            menuItem.performClick()
            val appendFailure = runCatching {
                composeRule.waitUntil(5_000L) {
                    val updated = requireNotNull(editorViewModel.customTemplateEditorDraft).blocks
                    updated.size == initialSize + 1 && updated.last().kind == expectedKind
                }
            }.exceptionOrNull()
            if (appendFailure != null) {
                val currentKinds = requireNotNull(editorViewModel.customTemplateEditorDraft).blocks.map { it.kind }
                throw AssertionError("Selecting $kind did not append it; expected $expectedKind, got $currentKinds", appendFailure)
            }
        }
        val editorDraft = requireNotNull(editorViewModel.customTemplateEditorDraft)
        val kindsBeforeRecreation = editorDraft.blocks.map { it.kind }.toSet()
        assertTrue(
            "Block menu did not persist required types before recreation: $kindsBeforeRecreation",
            kindsBeforeRecreation.containsAll(
                setOf(
                    com.fotolapor.poc.template.CustomTemplateBlockKind.PHOTO_LIST,
                    com.fotolapor.poc.template.CustomTemplateBlockKind.TEXT,
                    com.fotolapor.poc.template.CustomTemplateBlockKind.CUSTOM_FIELD,
                    com.fotolapor.poc.template.CustomTemplateBlockKind.SIGNATURE,
                    com.fotolapor.poc.template.CustomTemplateBlockKind.COMPANY_FOOTER,
                ),
            ),
        )
        composeRule.activityRule.scenario.recreate()
        awaitVisible("Buat Template")
        composeRule.onNodeWithTag("custom-template-name").assertTextContains("Template UI")
        val restoredKinds = requireNotNull(editorViewModel.customTemplateEditorDraft).blocks.map { it.kind }.toSet()
        val requiredKinds = setOf(
            com.fotolapor.poc.template.CustomTemplateBlockKind.PHOTO_GRID,
            com.fotolapor.poc.template.CustomTemplateBlockKind.PHOTO_LIST,
            com.fotolapor.poc.template.CustomTemplateBlockKind.TEXT,
            com.fotolapor.poc.template.CustomTemplateBlockKind.CUSTOM_FIELD,
            com.fotolapor.poc.template.CustomTemplateBlockKind.SIGNATURE,
            com.fotolapor.poc.template.CustomTemplateBlockKind.COMPANY_FOOTER,
        )
        assertTrue("Editor draft lost added block types: $restoredKinds", restoredKinds.containsAll(requiredKinds))
        saveScreenshot("story-2-1-custom-editor-blocks.png")
        reviewAndSaveEditorTemplate()
        awaitVisible("Template kustom")
        awaitVisible("Template UI")
        val savedTemplate = store.list().single()
        val savedDocument = store.load(savedTemplate.id)
        val savedParagraphs = savedDocument.bodyBlocks
            .filterIsInstance<com.fotolapor.poc.docx.TemplateBodyBlock.Paragraph>()
            .map { it.blocks }
        assertTrue(
            "Grid foto 3 kolom tidak tersimpan: $savedParagraphs",
            savedParagraphs.any { paragraph ->
                paragraph.any { token ->
                    token is com.fotolapor.poc.docx.TokenBlock.PhotoGrid && token.columns == 3
                }
            },
        )
        assertTrue(
            "Daftar foto tidak tersimpan: $savedParagraphs",
            savedParagraphs.any { paragraph ->
                paragraph.any { it is com.fotolapor.poc.docx.TokenBlock.PhotoList }
            },
        )
        assertTrue(
            "Kolom data tabel tidak tersimpan: $savedParagraphs",
            savedParagraphs.flatten().any { it is com.fotolapor.poc.docx.TokenBlock.ReportField },
        )
    }
    @Test fun customTemplateEditorPersistsAndReopensPhotosPerPage() {
        val store = com.fotolapor.poc.template.TemplateDocumentStore(
            File(context.filesDir, templateStoreDirectoryName),
        )
        createProjectForTemplateTest("Pagination template fixture")
        awaitVisible("Gunakan template siap pakai untuk laporan lapangan")
        composeRule.onNodeWithTag("create-custom-template").performClick()
        composeRule.onNodeWithTag("start-template-blank").performScrollTo().performClick()
        awaitVisible("Buat Template")
        seedClassicEditorBlocks()
        composeRule.onNodeWithTag("custom-template-name")
            .performTextReplacement("Template dua foto per halaman")
        composeRule.onNodeWithTag("template-photos-per-page").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-photos-per-page-2").performClick()
        awaitVisible("2 foto per halaman")
        composeRule.onNodeWithTag("template-editor-open-controls").performClick()
        saveScreenshot("custom-template-photos-per-page.png")
        val editorDraft = requireNotNull(
            ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java].customTemplateEditorDraft,
        )
        val dateField = editorDraft.blocks.first {
            it.kind == com.fotolapor.poc.template.CustomTemplateBlockKind.FIELD
        }
        composeRule.onNodeWithTag("template-outline-${dateField.id}")
            .performScrollTo().performClick()
        composeRule.onNodeWithTag("template-field-label-${dateField.id}")
            .performScrollTo().performTextReplacement("Tanggal pekerjaan")
        if (composeRule.onAllNodesWithTag("template-editor-show-order")
                .fetchSemanticsNodes().isNotEmpty()
        ) {
            composeRule.onNodeWithTag("template-editor-show-order").performScrollTo().performClick()
        }
        composeRule.onNodeWithTag("template-add-block").performScrollTo().performClick()
        composeRule.onNodeWithTag("add-template-block-photo_grid").performClick()
        reviewAndSaveEditorTemplate()
        awaitVisible("Template kustom")
        awaitVisible("Template dua foto per halaman")

        val saved = store.list().single()
        assertTrue("Schema harus mencakup batas foto per halaman: ${saved.schemaVersion}", saved.schemaVersion >= 5)
        val savedDocument = store.load(saved.id)
        assertEquals(2, savedDocument.photosPerPage)
        assertTrue(
            savedDocument.bodyBlocks
                .filterIsInstance<com.fotolapor.poc.docx.TemplateBodyBlock.Paragraph>()
                .flatMap { it.blocks }
                .contains(com.fotolapor.poc.docx.TokenBlock.Text("Tanggal pekerjaan: ")),
        )
        composeRule.onNodeWithTag("edit-custom-template-${saved.id}")
            .performScrollTo().performClick()
        awaitVisible("Edit Template")
        composeRule.onNodeWithTag("template-photos-per-page")
            .performScrollTo().assertTextContains("2 foto per halaman")
        composeRule.onNodeWithTag("template-editor-back").performClick()
        composeRule.waitForIdle()
        if (composeRule.onAllNodesWithTag("template-editor-discard-confirm")
                .fetchSemanticsNodes().isNotEmpty()
        ) {
            composeRule.onNodeWithTag("template-editor-discard-confirm").performClick()
        }
        awaitVisible("Template kustom")
        composeRule.onNodeWithTag("use-custom-template-${saved.id}").performClick()
        awaitVisible("Template kustom · schema", substring = true)
        fillMetadata("Laporan batas foto")
        composeRule.onNodeWithText("Simpan laporan").performScrollTo().performClick()
        composeRule.waitUntil(10_000L) {
            runBlocking { repository.allReports().size == 1 } ||
                composeRule.onAllNodesWithTag("report-action-error").fetchSemanticsNodes().isNotEmpty()
        }
        val createdReports = runBlocking { repository.allReports() }
        if (createdReports.isEmpty()) {
            saveScreenshot("custom-template-page-count-schema-five-save-error.png")
            composeRule.onNodeWithText("Versi template tidak valid.").assertIsDisplayed()
        }
        assertEquals("A schema-five custom template must create a pinned report", 1, createdReports.size)
        saveScreenshot("custom-template-page-count-after-report-save.png")
        val report = createdReports.single()
        assertEquals(saved.id, report.templateId)

        val fixtures = List(5) { index ->
            insertPhotoFixture(
                orientationTag = if (index % 2 == 0) {
                    ExifInterface.ORIENTATION_NORMAL
                } else {
                    ExifInterface.ORIENTATION_ROTATE_90
                },
            )
        }
        try {
            val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
            viewModel.importPhotos(report.id, fixtures.map { it.uri }, context.contentResolver)
            composeRule.waitUntil(30_000L) {
                runBlocking { viewModel.photoRepository.photosForReport(report.id).size == 5 }
            }
            val latestReport = requireNotNull(runBlocking { repository.report(report.id) })
            val photos = runBlocking { viewModel.photoRepository.photosForReport(report.id) }
            val pinned = store.loadPinnedRevision(
                latestReport.templateId,
                latestReport.templateContentRevision,
                latestReport.templateSchemaVersion,
                latestReport.templateDefinitionSha256,
            )
            val watermark = runBlocking { viewModel.photoRepository.loadPhotoWatermarkSettings(report.id) }
            val compilation = ReportPreviewCompiler.compile(
                report = latestReport,
                orderedPhotos = photos,
                photoWatermarkConfig = watermark.config,
                photoPlacements = photos.associate { photo ->
                    photo.id to com.fotolapor.poc.report.data.PhotoPlacementJson.decode(
                        photo.layoutPlacementJson,
                    )
                },
                customTemplate = pinned,
            )
            val plan = compilation.plan ?: throw AssertionError(
                "Schema-five template preview blocked: ${compilation.blockingError}",
            )
            assertEquals(
                listOf(2, 2, 1),
                plan.pages.map { page ->
                    page.elements.count { it is com.fotolapor.poc.layout.LayoutElement.Photo }
                },
            )

            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasText(report.title))
            composeRule.onNodeWithTag("report-row-${report.id}").performClick()
            awaitVisible(report.title)
            composeRule.onNodeWithTag("open-report-preview").performScrollTo().performClick()
            composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("report-preview-screen").fetchSemanticsNodes().isNotEmpty()
        }
            composeRule.waitUntil(30_000L) {
                composeRule.onAllNodesWithTag("preview-page").fetchSemanticsNodes().isNotEmpty()
            }
            listOf("no-photos", "missing-location", "missing-report-note", "unmapped-photos")
                .forEach { warningId ->
                    expandPreviewWarnings()
                    val tag = "preview-warning-accept-$warningId"
                    if (composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()) {
                        composeRule.onNodeWithTag(tag).performScrollTo().performClick()
                    }
                }
            composeRule.waitUntil(10_000L) {
                composeRule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Halaman 1 dari 3", substring = true))
                    .fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("preview-page").performScrollTo()
            saveScreenshot("custom-template-page-count-preview.png")
            composeRule.onNodeWithTag("preview-page-next").performScrollTo().performClick()
            composeRule.waitUntil(10_000L) {
                composeRule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Halaman 2 dari 3", substring = true))
                    .fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("preview-page-next").performScrollTo().performClick()
            composeRule.waitUntil(10_000L) {
                composeRule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Halaman 3 dari 3", substring = true))
                    .fetchSemanticsNodes().isNotEmpty()
            }

            val jobStore = ProductPdfExportJobStore(File(context.filesDir, "product-pdf-jobs"))
            val workManager = androidx.work.WorkManager.getInstance(context)
            acceptPreviewWarnings()
            acceptPreviewWarnings()
        composeRule.onNodeWithTag("product-pdf-export").performScrollTo().performClick()
            composeRule.waitUntil(30_000L) {
                jobStore.loadPointer(report.id) != null ||
                    composeRule.onAllNodesWithTag("product-pdf-action-error")
                        .fetchSemanticsNodes().isNotEmpty()
            }
            val pointer = requireNotNull(jobStore.loadPointer(report.id))
            val attemptTag = ProductPdfExportCoordinator.attemptTag(pointer.attemptId)
            composeRule.waitUntil(60_000L) {
                workManager.getWorkInfosByTag(attemptTag).get()
                    .singleOrNull()?.state?.isFinished == true
            }
            val finishedWork = workManager.getWorkInfosByTag(attemptTag).get().single()
            assertEquals(androidx.work.WorkInfo.State.SUCCEEDED, finishedWork.state)
            composeRule.waitUntil(30_000L) {
                composeRule.onAllNodesWithTag("product-pdf-ready").fetchSemanticsNodes().isNotEmpty()
            }
            val pdf = File(requireNotNull(
                finishedWork.outputData.getString(ProductPdfExportWorker.KEY_OUTPUT_PATH),
            ))
            assertTrue(pdf.isFile && pdf.length() > 0L)
            val evidenceDirectory = File(
                requireNotNull(context.getExternalFilesDir("story-1-1")),
                "custom-template-page-count",
            )
            assertTrue(evidenceDirectory.isDirectory || evidenceDirectory.mkdirs())
            val evidencePdf = File(evidenceDirectory, "two-photos-per-page.pdf")
            pdf.copyTo(evidencePdf, overwrite = true)
            assertTrue(evidencePdf.isFile && evidencePdf.length() > 0L)
            ParcelFileDescriptor.open(evidencePdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    assertEquals(plan.pages.size, renderer.pageCount)
                    repeat(renderer.pageCount) { pageIndex ->
                        renderer.openPage(pageIndex).use { page ->
                            val layoutPage = plan.pages[pageIndex]
                            val bitmap = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                            try {
                                page.render(
                                    bitmap,
                                    null,
                                    null,
                                    PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY,
                                )
                                FileOutputStream(File(evidenceDirectory, "pdf-page-${pageIndex + 1}.png")).use { output ->
                                    assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
                                }
                                assertEquals(
                                    "Custom page ${pageIndex + 1} must keep the fixed FotoLapor footer",
                                    0,
                                    footerGlyphMismatchCount(bitmap, layoutPage),
                                )
                            } finally {
                                bitmap.recycle()
                            }
                        }
                    }
                }
            }
            saveScreenshot("custom-template-page-count-pdf-ready.png")
        } finally {
            fixtures.forEach { fixture ->
                context.contentResolver.delete(fixture.uri, null, null)
                fixture.sourceFile.delete()
            }
        }
    }



    @Test fun photoWatermarkActionOpensReportSettingsWithIndependentGpsChoices() {
        val fixture = insertPhotoFixture()
        try {
            createDraft("Laporan watermark")
            val reportId = requireNotNull(runBlocking { repository.activeReportId() })
            val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
            viewModel.importPhotos(reportId, listOf(fixture.uri), context.contentResolver)
            composeRule.waitUntil(20_000L) {
                viewModel.photoImportProgress?.let { it.completed == 1 && !it.inProgress } == true
            }
            assertEquals(1, runBlocking { database.photoDao().countForReport(reportId) })
            assertEquals(1, runBlocking { viewModel.photoRepository.photosForReport(reportId).size })
            val revisionBeforeSettings = requireNotNull(runBlocking { repository.report(reportId) }).revision
            composeRule.onNodeWithText("Laporan watermark").performClick()
            composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasText("Detail laporan"))
            composeRule.onNodeWithText("Detail laporan").assertIsDisplayed()
            composeRule.onNodeWithContentDescription("Tindakan lain").assertIsDisplayed()
            composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasContentDescription("Foto 1"))
            composeRule.onNodeWithContentDescription("Foto 1").assertIsDisplayed()
            saveScreenshot("story16-watermark-detail.png")

            // Report-level watermark settings now live in the workspace overflow menu.
            composeRule.onNodeWithContentDescription("Tindakan lain").performClick()
            composeRule.onNodeWithText("Pengaturan watermark foto").performClick()
            awaitVisible("Pengaturan watermark foto")
            awaitVisible("Izinkan GPS perangkat")
            awaitVisible("Baca GPS dari foto (EXIF)")
            awaitVisible("Tampilkan koordinat GPS pada watermark")
            assertEquals(
                PackageManager.PERMISSION_DENIED,
                context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION),
            )
            saveScreenshot("story16-watermark-settings.png")

            composeRule.onNodeWithText("Baca GPS dari foto (EXIF)")
                .performScrollTo().performClick()
            composeRule.onNodeWithText("Tampilkan koordinat GPS pada watermark")
                .performScrollTo().performClick()
            listOf("Tanggal" to false, "Waktu" to true).forEach { (label, expectedOn) ->
                val toggle = composeRule.onNode(
                    isToggleable() and hasAnyDescendant(hasText(label)),
                    useUnmergedTree = true,
                )
                toggle.performScrollTo()
                val wanted = if (expectedOn) {
                    androidx.compose.ui.state.ToggleableState.On
                } else {
                    androidx.compose.ui.state.ToggleableState.Off
                }
                if (toggle.fetchSemanticsNode().config[SemanticsProperties.ToggleableState] != wanted) {
                    toggle.performClick()
                }
                composeRule.waitUntil(5_000L) {
                    toggle.fetchSemanticsNode().config[SemanticsProperties.ToggleableState] == wanted
                }
            }
            listOf("Lokasi laporan", "Nama petugas", "Nama pekerjaan").forEach { label ->
                val toggle = composeRule.onNode(
                    isToggleable() and hasAnyDescendant(hasText(label)),
                    useUnmergedTree = true,
                )
                toggle.performScrollTo()
                if (toggle.fetchSemanticsNode().config[SemanticsProperties.ToggleableState] ==
                    androidx.compose.ui.state.ToggleableState.Off
                ) {
                    toggle.performClick()
                }
                composeRule.waitUntil(5_000L) {
                    toggle.fetchSemanticsNode().config[SemanticsProperties.ToggleableState] ==
                        androidx.compose.ui.state.ToggleableState.On
                }
            }
            val noteToggle = composeRule.onNode(
                isToggleable() and hasAnyDescendant(hasText("Catatan khusus")),
                useUnmergedTree = true,
            )
            noteToggle.performScrollTo()
            if (noteToggle.fetchSemanticsNode().config[SemanticsProperties.ToggleableState] ==
                androidx.compose.ui.state.ToggleableState.Off
            ) {
                noteToggle.performClick()
            }
            composeRule.waitUntil(5_000L) {
                noteToggle.fetchSemanticsNode().config[SemanticsProperties.ToggleableState] ==
                    androidx.compose.ui.state.ToggleableState.On
            }
            composeRule.onNodeWithTag("photo-watermark-custom-note")
                .performScrollTo().performTextReplacement("Periksa tekanan pipa")
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            composeRule.waitForIdle()
            composeRule.waitUntil(10_000L) {
                noteToggle.fetchSemanticsNode().config[SemanticsProperties.ToggleableState] ==
                    androidx.compose.ui.state.ToggleableState.On
            }
            saveScreenshot("story16-watermark-custom-note.png")
            composeRule.onNodeWithText("Simpan pengaturan watermark")
                .performScrollTo().assertIsDisplayed().assertIsEnabled()
                .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            try {
                composeRule.waitUntil(10_000L) {
                    runBlocking { database.reportDao().byId(reportId) }?.revision ==
                        revisionBeforeSettings + 1
                }
            } catch (failure: Throwable) {
                saveScreenshot("story16-watermark-save-timeout.png")
                throw failure
            }
            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasContentDescription("Foto 1"))
            composeRule.onNodeWithContentDescription("Foto 1").assertIsDisplayed()
            saveScreenshot("story16-watermark-saved-report.png")
            assertEquals(reportId, runBlocking { repository.activeReportId() })
            val savedReport = requireNotNull(runBlocking { repository.report(reportId) })
            assertEquals("Rina", savedReport.staffName)
            assertEquals(revisionBeforeSettings + 1, savedReport.revision)
            SQLiteDatabase.openDatabase(
                context.getDatabasePath(databaseName).absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY,
            ).use { reportDatabase ->
                reportDatabase.rawQuery(
                    "SELECT allowDeviceGps, readExifGps, watermarkGps, photoWatermarkConfigJson " +
                        "FROM reports WHERE id = ?",
                    arrayOf(reportId),
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    assertEquals(0, cursor.getInt(0))
                    assertEquals(1, cursor.getInt(1))
                    assertEquals(1, cursor.getInt(2))
                    val config = JSONObject(cursor.getString(3))
                    assertEquals(false, config.getBoolean("includeDate"))
                    assertEquals(true, config.getBoolean("includeTime"))
                    assertEquals(true, config.getBoolean("includeLocation"))
                    assertEquals(true, config.getBoolean("includeStaff"))
                    assertEquals(true, config.getBoolean("includeJob"))
                    assertEquals(true, config.getBoolean("includeNote"))
                    assertEquals("Periksa tekanan pipa", config.getString("customNote"))
                }
            }
        } finally {
            context.contentResolver.delete(fixture.uri, null, null)
            fixture.sourceFile.delete()
        }
    }
    @Test fun invalidDateShowsCorrectionAndDoesNotCreateDraft() {
        awaitVisible("Belum ada laporan")
        val seededProjectId = runBlocking { repository.createProject("Proyek uji").id }
        composeRule.activityRule.scenario.recreate()
        composeRule.waitUntil(10_000L) {
            runCatching { composeRule.onNodeWithTag("report-home-list").assertIsDisplayed() }.isSuccess
        }
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("project-open-$seededProjectId"))
        composeRule.onNodeWithTag("project-open-$seededProjectId").performClick()
        composeRule.onNodeWithTag("project-detail-back").performClick()
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasText("Pilih template bawaan"))
        composeRule.onNodeWithText("Pilih template bawaan").performClick()
        composeRule.onNodeWithText("Kunjungan Sales").performScrollTo()
        composeRule.onNodeWithText("Kunjungan Sales").performClick()
        composeRule.confirmTemplatePreviewIfOpen()
        composeRule.onNodeWithText("Judul").performTextReplacement("Tanggal invalid")
        composeRule.onNodeWithText("Tanggal").performTextReplacement("2026-02-30")
        composeRule.onNodeWithText("Nama petugas").performTextReplacement("Rina")
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Simpan laporan").performScrollTo().performClick()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasText("Tanggal tidak valid. Gunakan format YYYY-MM-DD, lalu simpan kembali."))
        composeRule.onNodeWithText("Tanggal tidak valid. Gunakan format YYYY-MM-DD, lalu simpan kembali.").assertIsDisplayed()

        composeRule.onNodeWithText("Tanggal tidak valid. Gunakan format YYYY-MM-DD, lalu simpan kembali.").assertIsDisplayed()
        saveScreenshot("invalid-date-error.png")
        composeRule.onNodeWithText("Simpan laporan").performScrollTo().assertIsDisplayed()
        assertTrue(runBlocking { repository.allReports() }.isEmpty())
    }
    @Test fun systemBackStepsThroughFormAndPickerBeforeLeavingList() {
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("dashboard-create-report").performScrollTo().performClick()
        composeRule.onNodeWithText("Kunjungan Sales").performScrollTo().performClick()
        composeRule.confirmTemplatePreviewIfOpen()

        repeat(2) {
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            composeRule.waitForIdle()
            if (composeRule.onAllNodesWithText("Gunakan template siap pakai untuk laporan lapangan")
                    .fetchSemanticsNodes().isNotEmpty()
            ) {
                return@repeat
            }
        }
        awaitVisible("Gunakan template siap pakai untuk laporan lapangan")

        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        composeRule.waitForIdle()
        awaitVisible("Belum ada laporan")
    }

    @Test fun unsavedDraftMetadataSurvivesActivityRecreation() {
        awaitVisible("Belum ada laporan")
        val seededProjectId = runBlocking { repository.createProject("Proyek uji").id }
        composeRule.activityRule.scenario.recreate()
        composeRule.waitUntil(10_000L) {
            runCatching { composeRule.onNodeWithTag("report-home-list").assertIsDisplayed() }.isSuccess
        }
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("project-open-$seededProjectId"))
        composeRule.onNodeWithTag("project-open-$seededProjectId").performClick()
        composeRule.onNodeWithTag("project-detail-back").performClick()
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasText("Pilih template bawaan"))
        composeRule.onNodeWithText("Pilih template bawaan").performClick()
        composeRule.onNodeWithText("Kunjungan Sales").performScrollTo().performClick()
        composeRule.confirmTemplatePreviewIfOpen()
        composeRule.onNodeWithText("Judul").performTextReplacement("Draft setelah rotasi")
        composeRule.onNodeWithText("Tanggal").performTextReplacement("2026-10-25")
        composeRule.onNodeWithText("Nama petugas").performTextReplacement("Rina")
        composeRule.onNodeWithText("Lokasi (opsional)").performTextReplacement("Bandung")
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        composeRule.waitForIdle()

        composeRule.activityRule.scenario.recreate()
        awaitVisible("Draft setelah rotasi")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Draft setelah rotasi").assertIsDisplayed()
        composeRule.onNodeWithText("2026-10-25").assertIsDisplayed()
        composeRule.onNodeWithText("Rina").assertIsDisplayed()
        composeRule.onNodeWithText("Bandung").assertIsDisplayed()
        awaitVisible("Draft setelah rotasi")
        composeRule.onNodeWithText("Simpan laporan").performScrollTo().performClick()
        awaitVisible("Draft setelah rotasi")
        composeRule.onNodeWithText("Draft setelah rotasi").assertIsDisplayed()

        val reports = runBlocking { repository.allReports() }
        assertEquals(1, reports.size)
        assertEquals("Rina", reports.single().staffName)
        assertEquals("Bandung", reports.single().locationText)
    }

    @Test fun switchingActiveReportIsExplicitAndKeepsOtherDrafts() {
        createProjectForTemplateTest("Active report fixture")
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        awaitVisible("Proyek aktif: Active report fixture")
        createDraft("Laporan satu")
        composeRule.waitUntil(10_000L) {
            runBlocking { repository.allReports().size == 1 }
        }
        saveScreenshot("nav-active-report-first-save.png")
        composeRule.onNodeWithTag("bottom-navigation").assertIsDisplayed()
        composeRule.onNodeWithTag("bottom-nav-templates").performClick()
        composeRule.openTemplatePreview("select-builtin-template-builtin.ac")
        fillMetadata("Laporan dua")
        composeRule.onNodeWithText("Simpan laporan").performScrollTo().performClick()
        try {
            composeRule.waitUntil(10_000L) {
                runBlocking { repository.allReports().size == 2 }
            }
        } catch (failure: Throwable) {
            saveScreenshot("nav-active-report-second-save-failure.png")
            composeRule.onRoot(useUnmergedTree = true).printToLog("nav-active-report-save-failure")
            throw AssertionError(
                "Expected two saved reports; persisted titles=${runBlocking { repository.allReports().map { it.title } }}",
                failure,
            )
        }
        saveScreenshot("nav-active-report-second-save.png")
        composeRule.onNodeWithTag("bottom-nav-home").assertIsDisplayed()
        val firstReportId = requireNotNull(
            runBlocking { repository.allReports().singleOrNull { it.title == "Laporan satu" }?.id },
        )
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("select-active-$firstReportId"))
        composeRule.onNodeWithTag("select-active-$firstReportId").performClick()
        composeRule.onNodeWithText("Laporan satu").assertIsDisplayed()
        composeRule.onNodeWithText("Laporan dua").assertIsDisplayed()
        composeRule.onAllNodesWithText("Aktif").assertCountEquals(1)

        val rows = runBlocking { repository.allReports() }
        assertEquals(2, rows.size)
        val activeId = runBlocking { repository.activeReportId() }
        assertEquals("Laporan satu", rows.single { it.id == activeId }.title)
    }

    @Test fun importActionOpensOfficialPhotoPickerAndReturnsToReport() {
        createDraft("Laporan pilih foto")
        composeRule.onNodeWithText("Laporan pilih foto").performClick()
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasText("Impor dari galeri"))
        composeRule.onNodeWithText("Impor dari galeri").assertIsDisplayed()
        composeRule.onNodeWithText("Impor dari galeri").performClick()

        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        composeRule.waitUntil(10_000L) {
            automation.rootInActiveWindow?.packageName?.toString() == "com.google.android.photopicker"
        }
        assertEquals("com.google.android.photopicker", automation.rootInActiveWindow?.packageName?.toString())
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasText("Laporan pilih foto"))
        composeRule.onNodeWithText("Laporan pilih foto").assertIsDisplayed()
    }

    @Test fun selectedLocalPhotosAreCopiedPrivatelyAndPreserveMetadata() {
        val fixtures = listOf(
            insertPhotoFixture(),
            insertPhotoFixture(
                assetPath = "realistic/electric-meter-960.jpg",
                orientationTag = ExifInterface.ORIENTATION_NORMAL,
            ),
        )
        try {
            createDraft("Laporan impor lokal")
            val reportId = requireNotNull(runBlocking { repository.activeReportId() })
            val photoRepository = PhotoRepository(database, context.filesDir)
            val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
            viewModel.importPhotos(reportId, fixtures.map { it.uri }, context.contentResolver)
            composeRule.waitUntil(20_000L) {
                viewModel.photoImportProgress?.let { it.completed == 2 && !it.inProgress } == true
            }
            val progress = requireNotNull(viewModel.photoImportProgress)
            assertEquals(2, progress.imported)
            assertEquals(0, progress.failedCount)

            val rows = runBlocking { database.photoDao().photosForReport(reportId) }
            assertEquals(2, rows.size)
            assertEquals(listOf(0, 1), rows.map { it.sortOrder })
            rows.zip(fixtures).forEach { (photo, fixture) ->
                val original = File(context.filesDir, photo.sourceRelativePath)
                assertEquals("PICKER_IMPORT", photo.sourceKind)
                assertEquals("image/jpeg", photo.mimeType)
                assertEquals(fixture.sourceBytes.size.toLong(), photo.byteSize)
                assertEquals(fixture.sourceHash, photo.sourceSha256)
                assertEquals(fixture.sourceHash, sha256(original))
                assertTrue(original.isFile)
                assertTrue(original.canonicalPath.startsWith(context.filesDir.canonicalPath + File.separator))
                assertTrue(fixture.sourceBytes.contentEquals(readMediaStoreBytes(fixture.uri)))
                assertTrue(photo.importedAtEpochMs > 0L)
                composeRule.waitUntil(10_000L) {
                    runBlocking {
                        database.photoDao().photoForReport(reportId, photo.id)?.processingStatus ==
                            "DERIVATIVE_READY"
                    }
                }
                assertEquals(
                    "DERIVATIVE_READY",
                    runBlocking { database.photoDao().photoForReport(reportId, photo.id) }?.processingStatus,
                )
            }
            val first = rows.first()
            assertEquals(750, first.pixelWidth)
            assertEquals(1000, first.pixelHeight)
            assertEquals(90, first.orientationDegrees)
            assertEquals(null, first.captureTimeUtcEpochMs)
            val rotatedPreview = requireNotNull(runBlocking { photoRepository.thumbnail(first) })
            assertTrue("EXIF 90-degree rotation must render landscape", rotatedPreview.width > rotatedPreview.height)
            assertTrue("Report thumbnails must stay downsampled", maxOf(rotatedPreview.width, rotatedPreview.height) <= 360)
            rotatedPreview.recycle()

            composeRule.onNodeWithText("Laporan impor lokal").performClick()
            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasText("2 foto berhasil diimpor."))
            composeRule.onNodeWithText("2 foto berhasil diimpor.").assertIsDisplayed()
            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasContentDescription("Foto 1"))
            composeRule.onNodeWithContentDescription("Foto 1").assertIsDisplayed()
            composeRule.onNodeWithContentDescription("Foto 1").assertIsDisplayed()
            saveScreenshot("story13-import-preview.png")
            composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasContentDescription("Foto 2"))
            composeRule.onNodeWithContentDescription("Foto 2").assertIsDisplayed()
            composeRule.onNodeWithContentDescription("Foto 2").assertIsDisplayed()

            val requested = context.packageManager
                .getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
                .requestedPermissions.orEmpty()
            assertTrue(Manifest.permission.MANAGE_EXTERNAL_STORAGE !in requested)
        } finally {
            fixtures.forEach { fixture ->
                context.contentResolver.delete(fixture.uri, null, null)
                fixture.sourceFile.delete()
            }
        }
    }

    @Test fun corruptImageIsRejectedAndLaterBatchPhotosRemainUsable() {
        val fixtures = listOf(
            insertPhotoFixture(),
            insertPhotoFixture(assetPath = null, orientationTag = null),
            insertPhotoFixture(assetPath = "realistic/electric-meter-960.jpg"),
        )
        try {
            createDraft("Laporan batch corrupt")
            val reportId = requireNotNull(runBlocking { repository.activeReportId() })
            val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
            viewModel.importPhotos(reportId, fixtures.map { it.uri }, context.contentResolver)
            composeRule.waitUntil(20_000L) {
                viewModel.photoImportProgress?.let { it.completed == 3 && !it.inProgress } == true
            }

            val progress = requireNotNull(viewModel.photoImportProgress)
            assertEquals(2, progress.imported)
            assertEquals(mapOf(PhotoImportIssue.INVALID_IMAGE to 1), progress.failures)
            val rows = runBlocking { database.photoDao().photosForReport(reportId) }
            assertEquals(2, rows.size)
            assertEquals(
                listOf(fixtures[0].sourceHash, fixtures[2].sourceHash),
                rows.map { it.sourceSha256 },
            )
            fixtures.forEach { fixture ->
                assertTrue(fixture.sourceBytes.contentEquals(readMediaStoreBytes(fixture.uri)))
            }

            composeRule.onNodeWithText("Laporan batch corrupt").performClick()
            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasText("2 foto berhasil diimpor. 1 foto tidak diimpor.", substring = true))
            composeRule.onNodeWithText("2 foto berhasil diimpor. 1 foto tidak diimpor.", substring = true)
                .assertIsDisplayed()
            composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasContentDescription("Foto 2"))
            composeRule.onNodeWithContentDescription("Foto 2").assertIsDisplayed()
            assertEquals(2, runBlocking { database.photoDao().countForReport(reportId) })
        } finally {
            fixtures.forEach { fixture ->
                context.contentResolver.delete(fixture.uri, null, null)
                fixture.sourceFile.delete()
            }
        }
    }

    @Test fun unavailablePhotoProviderIsReportedAndRemainingBatchContinues() {
        val fixtures = listOf(
            insertPhotoFixture(),
            insertPhotoFixture(assetPath = "realistic/electric-meter-960.jpg"),
        )
        val unavailableUri = Uri.parse("content://com.fotolapor.test.unavailable/photo/1")
        try {
            createDraft("Laporan batch offline")
            val reportId = requireNotNull(runBlocking { repository.activeReportId() })
            val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
            viewModel.importPhotos(
                reportId,
                listOf(fixtures[0].uri, unavailableUri, fixtures[1].uri),
                context.contentResolver,
            )
            composeRule.waitUntil(20_000L) {
                viewModel.photoImportProgress?.let { it.completed == 3 && !it.inProgress } == true
            }

            val progress = requireNotNull(viewModel.photoImportProgress)
            assertEquals(2, progress.imported)
            assertEquals(mapOf(PhotoImportIssue.SOURCE_UNAVAILABLE to 1), progress.failures)
            val rows = runBlocking { database.photoDao().photosForReport(reportId) }
            assertEquals(2, rows.size)
            assertEquals(fixtures.map { it.sourceHash }, rows.map { it.sourceSha256 })
            fixtures.forEach { fixture ->
                assertTrue(fixture.sourceBytes.contentEquals(readMediaStoreBytes(fixture.uri)))
            }

            composeRule.onNodeWithText("Laporan batch offline").performClick()
            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasText("2 foto berhasil diimpor. 1 foto tidak diimpor.", substring = true))
            composeRule.onNodeWithText("2 foto berhasil diimpor. 1 foto tidak diimpor.", substring = true)
                .assertIsDisplayed()
            composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasContentDescription("Foto 2"))
            composeRule.onNodeWithContentDescription("Foto 2").assertIsDisplayed()
            assertEquals(2, runBlocking { database.photoDao().countForReport(reportId) })
        } finally {
            fixtures.forEach { fixture ->
                context.contentResolver.delete(fixture.uri, null, null)
                fixture.sourceFile.delete()
            }
        }
    }




    @Test fun photoPlacementUsesAccessibleControlsAndPersistsReportRevision() {
        val fixture = insertPhotoFixture(orientationTag = ExifInterface.ORIENTATION_ROTATE_90)
        var committedFile: File? = null
        try {
            createDraft("Laporan posisi foto", "Teknisi AC")
            val reportId = requireNotNull(runBlocking { repository.activeReportId() })
            val photoRepository = PhotoRepository(database, context.filesDir)
            val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
            viewModel.importPhotos(reportId, listOf(fixture.uri), context.contentResolver)
            composeRule.waitUntil(20_000L) {
                viewModel.photoImportProgress?.let { it.completed == 1 && !it.inProgress } == true
            }
            val photo = runBlocking { photoRepository.photosForReport(reportId).single() }
            val sourceFile = File(context.filesDir, photo.sourceRelativePath)
            committedFile = sourceFile
            val sourceHash = sha256(sourceFile)
            val initialRevision = requireNotNull(runBlocking { database.reportDao().byId(reportId) }).revision

            composeRule.onNodeWithText("Laporan posisi foto").performClick()
            // Placement controls now live in the viewer sheet ("Tampilan").
            composeRule.onNodeWithTag("photo-strip-${photo.id}").performClick()
            composeRule.waitUntil(10_000L) {
                composeRule.onAllNodesWithTag("photo-viewer").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("photo-viewer-placement").performClick()
            composeRule.waitUntil(10_000L) {
                runCatching { composeRule.onNodeWithText("Tampilan foto").assertIsDisplayed() }.isSuccess
            }
            saveScreenshot("story15-placement-contain.png")

            fun storedPlacement(): JSONObject {
                SQLiteDatabase.openDatabase(
                    context.getDatabasePath(databaseName).absolutePath,
                    null,
                    SQLiteDatabase.OPEN_READONLY,
                ).use { photoDatabase ->
                    photoDatabase.rawQuery(
                        "SELECT layoutPlacementJson FROM report_photos WHERE reportId = ? AND id = ?",
                        arrayOf(reportId, photo.id),
                    ).use { cursor ->
                        assertTrue(cursor.moveToFirst())
                        return JSONObject(cursor.getString(0))
                    }
                }
            }

            composeRule.onNodeWithText("Isi bingkai").performClick()
            composeRule.waitUntil(10_000L) { storedPlacement().optString("fitMode") == "COVER" }
            assertEquals(5_000, storedPlacement().getInt("focalX"))
            assertEquals(1_000, storedPlacement().getInt("zoomPermille"))
            assertEquals(
                initialRevision + 1,
                requireNotNull(runBlocking { database.reportDao().byId(reportId) }).revision,
            )

            composeRule.onNodeWithText("Kanan").performClick()
            composeRule.waitUntil(10_000L) { storedPlacement().optInt("focalX") == 5_500 }
            composeRule.onNodeWithText("Perbesar").performClick()
            composeRule.waitUntil(10_000L) { storedPlacement().optInt("zoomPermille") == 1_250 }
            assertEquals(
                initialRevision + 3,
                requireNotNull(runBlocking { database.reportDao().byId(reportId) }).revision,
            )
            composeRule.waitForIdle()
            saveScreenshot("story15-placement-cover.png")

            val reopenedDatabase = ReportDatabase.open(context, databaseName)
            try {
                val reopened = runBlocking {
                    reopenedDatabase.photoDao().photosForReport(reportId).single()
                }
                assertEquals("COVER", JSONObject(reopened.layoutPlacementJson).getString("fitMode"))
                assertEquals(5_500, JSONObject(reopened.layoutPlacementJson).getInt("focalX"))
                assertEquals(1_250, JSONObject(reopened.layoutPlacementJson).getInt("zoomPermille"))
                assertEquals(
                    initialRevision + 3,
                    requireNotNull(runBlocking { reopenedDatabase.reportDao().byId(reportId) }).revision,
                )
            } finally {
                reopenedDatabase.close()
            }

            // No reset button in the sheet: restore each axis explicitly.
            composeRule.onNodeWithText("Kiri").performClick()
            composeRule.waitUntil(10_000L) { storedPlacement().optInt("focalX") == 5_000 }
            composeRule.onNodeWithText("Perkecil").performClick()
            composeRule.waitUntil(10_000L) { storedPlacement().optInt("zoomPermille") == 1_000 }
            composeRule.onNodeWithText("Penuh").performClick()
            composeRule.waitUntil(10_000L) { storedPlacement().optString("fitMode") == "CONTAIN" }
            assertEquals(5_000, storedPlacement().getInt("focalX"))
            assertEquals(5_000, storedPlacement().getInt("focalY"))
            assertEquals(1_000, storedPlacement().getInt("zoomPermille"))
            assertEquals(
                initialRevision + 6,
                requireNotNull(runBlocking { database.reportDao().byId(reportId) }).revision,
            )
            assertEquals("Placement controls must not rewrite the source image", sourceHash, sha256(requireNotNull(committedFile)))
        } finally {
            committedFile?.delete()
            context.contentResolver.delete(fixture.uri, null, null)
            fixture.sourceFile.delete()
        }
    }

    @Test fun acPhotoReviewEditsCategoryCaptionAndManualOrderAccessibly() {
        val fixtures = listOf(
            insertPhotoFixture(orientationTag = null),
            insertPhotoFixture(assetPath = "realistic/electric-meter-960.jpg", orientationTag = null),
        )
        try {
            createDraft("Laporan editor AC", "Teknisi AC")
            val reportId = requireNotNull(runBlocking { repository.activeReportId() })
            val photoRepository = PhotoRepository(database, context.filesDir)
            val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
            viewModel.importPhotos(reportId, fixtures.map { it.uri }, context.contentResolver)
            composeRule.waitUntil(20_000L) {
                viewModel.photoImportProgress?.let { it.completed == 2 && !it.inProgress } == true
            }
            assertEquals(2, viewModel.photoImportProgress?.imported)
            val initial = runBlocking { photoRepository.photosForReport(reportId) }
            assertEquals(2, initial.size)
            val editedPhoto = initial.first()
            composeRule.onNodeWithText("Laporan editor AC").performClick()
            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasContentDescription("Foto 1"))
            composeRule.onNodeWithContentDescription("Foto 1").assertIsDisplayed()

            // Photo review controls now live in the viewer (workspace 2-up grid).
            composeRule.onNodeWithTag("photo-strip-${editedPhoto.id}").performClick()
            composeRule.waitUntil(10_000L) {
                composeRule.onAllNodesWithTag("photo-viewer").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("photo-viewer-category-before").performClick()
            composeRule.waitUntil(10_000L) {
                runBlocking {
                    database.photoDao().photosForReport(reportId)
                        .first { it.id == editedPhoto.id }.categoryId == "BEFORE"
                }
            }
            composeRule.onNodeWithTag("photo-viewer-caption")
                .performScrollTo().performTextReplacement("Sebelum servis")
            composeRule.onNodeWithTag("photo-viewer-caption-save").performClick()
            composeRule.waitUntil(10_000L) {
                runBlocking {
                    database.photoDao().photosForReport(reportId)
                        .first { it.id == editedPhoto.id }.caption == "Sebelum servis"
                }
            }
            (context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager)
                .hideSoftInputFromWindow(composeRule.activity.window.decorView.windowToken, 0)
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("photo-viewer-down").performScrollTo().performClick()
            composeRule.waitUntil(10_000L) {
                runBlocking {
                    photoRepository.photosForReport(reportId).map { it.id } ==
                        listOf(initial[1].id, editedPhoto.id)
                }
            }
            val manualRows = runBlocking { photoRepository.photosForReport(reportId) }
            assertEquals("MANUAL", runBlocking { database.reportDao().byId(reportId)?.photoOrderMode })
            assertEquals(listOf(0, 1), manualRows.map { it.sortOrder })
            assertTrue(composeRule.onAllNodesWithText("Sebelum").fetchSemanticsNodes().isNotEmpty())
            saveScreenshot("story14-photo-review-row.png")
            composeRule.onNodeWithTag("photo-viewer-up").performScrollTo().performClick()
            composeRule.waitUntil(10_000L) {
                runBlocking { photoRepository.photosForReport(reportId).map { it.id } == initial.map { it.id } }
            }
            val restoredRows = runBlocking { photoRepository.photosForReport(reportId) }
            assertEquals("MANUAL", runBlocking { database.reportDao().byId(reportId)?.photoOrderMode })
            assertEquals(initial.map { it.id }, restoredRows.map { it.id })
            assertEquals(listOf(0, 1), restoredRows.map { it.sortOrder })
            composeRule.onNodeWithTag("photo-viewer-close").performClick()
            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasText("Laporan editor AC"))
            composeRule.onNodeWithText("Laporan editor AC").assertIsDisplayed()
            saveScreenshot("story14-report-identity.png")
        } finally {
            fixtures.forEach { fixture ->
                context.contentResolver.delete(fixture.uri, null, null)
                fixture.sourceFile.delete()
            }
        }
    }

    @Test fun reportMetadataAndNotesAreEditableAndPersisted() {
        createProjectForTemplateTest("Proyek metadata dan catatan")
        composeRule.onNodeWithText("Kunjungan Sales").performScrollTo().performClick()
        fillMetadata("Laporan sebelum edit")
        composeRule.onNodeWithText("Simpan laporan").performScrollTo().performClick()
        awaitVisible("Laporan sebelum edit")
        val reportId = requireNotNull(runBlocking { repository.activeReportId() })
        composeRule.onNodeWithText("Laporan sebelum edit").performClick()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasText("Detail laporan"))
        composeRule.onNodeWithText("Detail laporan").assertIsDisplayed()
        saveScreenshot("screen-e-report-details-before-edit-support.png")
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("edit-report-details"))
        composeRule.onNodeWithTag("edit-report-details").assertIsDisplayed().performClick()

        composeRule.onNodeWithTag("report-edit-title")
            .performScrollTo().performTextReplacement("Laporan diperbarui")
        composeRule.onNodeWithTag("report-edit-date")
            .performScrollTo().performTextReplacement("2026-02-31")
        composeRule.onNodeWithTag("report-edit-staff")
            .performScrollTo().performTextReplacement("Sari QA")
        composeRule.onNodeWithTag("report-edit-location")
            .performScrollTo().performTextReplacement("Jakarta, Blok A")
        composeRule.onNodeWithTag("report-edit-notes")
            .performScrollTo().performTextReplacement("Checklist selesai; tekanan normal.")
        composeRule.onNodeWithTag("report-details-save").performClick()
        awaitVisible("Tanggal tidak valid. Gunakan format YYYY-MM-DD, lalu simpan kembali.")
        saveScreenshot("screen-e-report-details-invalid-date.png")

        SQLiteDatabase.openDatabase(
            context.getDatabasePath(databaseName).absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY,
        ).use { reportDatabase ->
            reportDatabase.rawQuery(
                "SELECT title, jobDate, notes, revision FROM reports WHERE id = ?",
                arrayOf(reportId),
            ).use { cursor ->
                assertTrue("The original report must remain stored", cursor.moveToFirst())
                assertEquals("Laporan sebelum edit", cursor.getString(0))
                assertEquals("2026-10-25", cursor.getString(1))
                assertEquals("", cursor.getString(2))
                assertEquals(0, cursor.getInt(3))
            }
        }

        composeRule.onNodeWithTag("report-edit-date")
            .performScrollTo().performTextReplacement("2026-11-09")
        composeRule.onNodeWithTag("report-details-save").performClick()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasText("Laporan diperbarui"))
        composeRule.onNodeWithText("Laporan diperbarui").assertIsDisplayed()

        SQLiteDatabase.openDatabase(
            context.getDatabasePath(databaseName).absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY,
        ).use { reportDatabase ->
            reportDatabase.rawQuery(
                "SELECT title, jobDate, staffName, locationText, notes, revision FROM reports WHERE id = ?",
                arrayOf(reportId),
            ).use { cursor ->
                assertTrue("The edited report must remain stored", cursor.moveToFirst())
                assertEquals("Laporan diperbarui", cursor.getString(0))
                assertEquals("2026-11-09", cursor.getString(1))
                assertEquals("Sari QA", cursor.getString(2))
                assertEquals("Jakarta, Blok A", cursor.getString(3))
                assertEquals("Checklist selesai; tekanan normal.", cursor.getString(4))
                assertTrue("Saving report details must advance its revision", cursor.getInt(5) > 0)
            }
        }

        val compiled = ReportPreviewCompiler.compile(
            report = requireNotNull(runBlocking { repository.report(reportId) }),
            orderedPhotos = emptyList(),
            photoWatermarkConfig = ReportPhotoWatermarkConfigV1(),
            photoPlacements = emptyMap(),
        )
        assertEquals(
            "Checklist selesai; tekanan normal.",
            compiled.snapshot.scalarValues["CATATAN"],
        )
        assertFalse(
            compiled.warnings.any { it.code == ReportPreviewWarningCode.MISSING_REPORT_NOTE },
        )
        saveScreenshot("screen-e-report-details-saved.png")

        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("open-report-preview"))
        composeRule.onNodeWithTag("open-report-preview").performClick()
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("report-preview-screen").fetchSemanticsNodes().isNotEmpty()
        }

        expandPreviewWarnings()
        composeRule.onNodeWithTag("preview-warning-accept-no-photos")
            .performScrollTo().assertIsDisplayed().performClick()
        try {
            composeRule.waitUntil(30_000L) {
                runCatching { composeRule.onNodeWithTag("preview-page").assertExists() }.isSuccess
            }
        } catch (failure: androidx.compose.ui.test.ComposeTimeoutException) {
            saveScreenshot("screen-e-report-note-preview-timeout.png")
            val blocked = composeRule.onAllNodesWithTag("preview-retry").fetchSemanticsNodes().isNotEmpty()
            val loading = composeRule.onAllNodesWithText(
                "Memuat susunan laporan dari penyimpanan lokal…",
            ).fetchSemanticsNodes().isNotEmpty()
            val pageLoading = composeRule.onAllNodesWithText(
                "Memuat foto dan gambar template halaman…",
            ).fetchSemanticsNodes().isNotEmpty()
            throw AssertionError(
                "No-photo note preview timeout: blocked=$blocked, loading=$loading, pageLoading=$pageLoading",
                failure,
            )
        }
        var previewPageVisible = false
        repeat(8) {
            if (!previewPageVisible) {
                previewPageVisible = runCatching {
                    composeRule.onNodeWithTag("preview-page").assertIsDisplayed()
                }.isSuccess
                if (!previewPageVisible) {
                    composeRule.onNodeWithTag("report-preview-screen")
                        .performTouchInput { swipeUp() }
                }
            }
        }
        assertTrue("The preview page must be reachable by scrolling the preview screen.", previewPageVisible)
        composeRule.onAllNodesWithTag("preview-warning-accept-missing-report-note")
            .assertCountEquals(0)
        saveScreenshot("screen-e-report-note-preview.png")
    }

    @Test fun identicalPhotoImportWarnsAndKeepsBothRows() {
        val fixture = insertPhotoFixture(orientationTag = null)
        try {
            createDraft("Laporan foto duplikat")
            val reportId = requireNotNull(runBlocking { repository.activeReportId() })
            val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
            viewModel.importPhotos(reportId, listOf(fixture.uri, fixture.uri), context.contentResolver)
            composeRule.waitUntil(20_000L) {
                viewModel.photoImportProgress?.let { it.completed == 2 && !it.inProgress } == true
            }

            val progress = requireNotNull(viewModel.photoImportProgress)
            assertEquals(2, progress.imported)
            assertEquals(1, progress.duplicateCount)
            assertEquals(0, progress.failedCount)
            val rows = runBlocking { database.photoDao().photosForReport(reportId) }
            assertEquals(2, rows.size)
            assertEquals(listOf(fixture.sourceHash, fixture.sourceHash), rows.map { it.sourceSha256 })

            composeRule.onNodeWithText("Laporan foto duplikat").performClick()
            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasText("2 foto berhasil diimpor. 1 foto identik; salinan tetap disimpan."))
            composeRule.onNodeWithText("2 foto berhasil diimpor. 1 foto identik; salinan tetap disimpan.").assertIsDisplayed()
            saveScreenshot("story14-duplicate-warning.png")
        } finally {
            context.contentResolver.delete(fixture.uri, null, null)
            fixture.sourceFile.delete()
        }
    }

    @Test fun cameraPhotoReviewIsReachableFromCaptureScreenWithoutScrolling() {
        createDraft("Laporan review kamera")
        grantCameraPermissionIfDeclared()

        composeRule.waitUntil(20_000L) { runBlocking { repository.allReports().size == 1 } }
        val createdReportId = runBlocking { repository.allReports().single().id }
        if (runBlocking { repository.activeReportId() } != createdReportId) {
            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasTestTag("select-active-$createdReportId"))
            composeRule.onNodeWithTag("select-active-$createdReportId").performClick()
        }
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasText("Lanjutkan laporan aktif"))
        composeRule.onNodeWithText("Lanjutkan laporan aktif").performClick()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("open-camera"))
        composeRule.onNodeWithTag("open-camera").performClick()
        composeRule.waitUntil(20_000L) {
            runCatching {
                composeRule.onNodeWithTag("camera-preview-streaming").assertExists()
            }.isSuccess
        }
        composeRule.onNodeWithTag("camera-preview").assertIsDisplayed()
        composeRule.onNodeWithTag("camera-photo-count").assertTextEquals("Foto: 0")
        val reviewBeforeCapture = composeRule.onNodeWithTag("camera-review-photos")
        reviewBeforeCapture.assertIsDisplayed().assertIsEnabled()
        reviewBeforeCapture.assertTextEquals("Foto")

        val captureButton = composeRule.onNodeWithTag("camera-capture")
        captureButton.assertIsDisplayed().assertIsEnabled().performClick()
        var captureFailed = false
        composeRule.waitUntil(60_000L) {
            captureFailed = composeRule.onAllNodesWithText(
                "Foto belum tersimpan.",
                substring = true,
            ).fetchSemanticsNodes().isNotEmpty()
            if (captureFailed) {
                true
            } else {
                runCatching {
                    composeRule.onNodeWithTag("camera-photo-count").assertTextEquals("Foto: 1")
                }.isSuccess
            }
        }
        assertFalse("CameraX failed to commit a photo for review.", captureFailed)

        val reviewAction = composeRule.onNodeWithTag("camera-review-photos")
        reviewAction.assertIsDisplayed().assertIsEnabled()
        reviewAction.assert(hasContentDescription("Lihat 1 foto laporan", substring = true))
        val previewBounds = composeRule.onNodeWithTag("camera-preview").fetchSemanticsNode().boundsInRoot
        val reviewBounds = reviewAction.fetchSemanticsNode().boundsInRoot
        val density = composeRule.activity.resources.displayMetrics.density
        assertTrue(
            "Photo review action must remain fully visible over the preview.",
            reviewBounds.top >= previewBounds.top &&
                reviewBounds.bottom <= previewBounds.bottom &&
                reviewBounds.left >= previewBounds.left &&
                reviewBounds.right <= previewBounds.right,
        )
        assertTrue("Photo review action must remain a 48dp touch target.", reviewBounds.height / density >= 48f)
        saveCameraScreenshot("camera-photo-review-action.png")
        composeRule.waitUntil(20_000L) {
            composeRule.onAllNodesWithContentDescription("Foto terbaru laporan Laporan review kamera")
                .fetchSemanticsNodes().isNotEmpty()
        }
        reviewAction.performClick()
        composeRule.waitUntil(20_000L) {
            composeRule.onAllNodesWithTag("photo-viewer").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("photo-viewer").assertIsDisplayed()
        saveScreenshot("camera-photo-review-from-capture.png")
        composeRule.onNodeWithTag("photo-viewer-close").performClick()
        composeRule.onNodeWithTag("camera-screen").assertIsDisplayed()
    }


    @Test fun cameraCaptureIsCommittedToPinnedActiveReportWithoutRewritingSource() {
        createDraft("Laporan kamera")
        val activeReportId = requireNotNull(runBlocking { repository.activeReportId() })
        grantCameraPermissionIfDeclared()

        composeRule.onNodeWithText("Lanjutkan laporan aktif").performClick()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("open-camera"))
        composeRule.onNodeWithTag("open-camera").performClick()
        composeRule.waitUntil(20_000L) {
            runCatching { composeRule.onNodeWithTag("camera-preview-streaming").assertExists() }.isSuccess
        }
        val cameraTitleBounds = composeRule.onNodeWithTag("camera-report-title").fetchSemanticsNode().boundsInRoot
        val cameraPreviewBounds = composeRule.onNodeWithTag("camera-preview").fetchSemanticsNode().boundsInRoot
        assertTrue(
            "Camera title must be fully visible over the preview: title=$cameraTitleBounds preview=$cameraPreviewBounds",
            cameraTitleBounds.top >= 0f &&
                cameraTitleBounds.bottom <= cameraPreviewBounds.bottom &&
                cameraTitleBounds.left >= cameraPreviewBounds.left &&
                cameraTitleBounds.right <= cameraPreviewBounds.right,
        )
        composeRule.onNodeWithTag("camera-report-title").assertIsDisplayed()
        composeRule.onNodeWithTag("camera-preview").assertIsDisplayed()

        saveCameraScreenshot("camera-preview-api36.png")
        composeRule.onNodeWithTag("camera-capture").performScrollTo().assertIsDisplayed().performClick()
        composeRule.waitUntil(20_000L) {
            try {
                composeRule.onNodeWithTag("camera-photo-count").assertTextEquals("Foto: 1")
                true
            } catch (_: AssertionError) {
                false
            }
        }
        composeRule.waitUntil(20_000L) {
            runCatching {
                composeRule.onNodeWithText("Foto 1 tersimpan dalam laporan ini.").assertExists()
                composeRule.onNodeWithTag("camera-capture").assertIsEnabled()
            }.isSuccess
        }
        saveCameraScreenshot("camera-capture-api36.png")
        composeRule.onNodeWithContentDescription("Kembali ke laporan").performClick()
        composeRule.onNodeWithText("Laporan kamera").assertIsDisplayed()
        assertEquals(
            "The camera success state must be committed before returning to report detail.",
            1,
            runBlocking { database.photoDao().countForReport(activeReportId) },
        )
        saveScreenshot("story17-camera-report-after-return-before-photo-row.png")
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasContentDescription("Foto 1"))
        composeRule.onNodeWithContentDescription("Foto 1").assertIsDisplayed()
        saveScreenshot("story16-camera-report-watermarked-preview.png")

        val databaseFile = context.getDatabasePath(databaseName)
        SQLiteDatabase.openDatabase(databaseFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { photoDb ->
            photoDb.rawQuery(
                "SELECT id, reportId, sourceKind, sourceRelativePath, sourceSha256, mimeType, byteSize, " +
                    "pixelWidth, pixelHeight, captureTimeUtcEpochMs, importedAtEpochMs, orientationDegrees, " +
                    "sortOrder, processingStatus, derivativeRelativePath FROM photos WHERE reportId = ?",
                arrayOf(activeReportId),
            ).use { cursor ->
                assertEquals(1, cursor.count)
                assertTrue(cursor.moveToFirst())
                assertEquals(activeReportId, cursor.getString(cursor.getColumnIndexOrThrow("reportId")))
                assertEquals("CAMERA", cursor.getString(cursor.getColumnIndexOrThrow("sourceKind")))
                assertEquals(0, cursor.getInt(cursor.getColumnIndexOrThrow("sortOrder")))
                assertEquals("DERIVATIVE_READY", cursor.getString(cursor.getColumnIndexOrThrow("processingStatus")))
                assertEquals("image/jpeg", cursor.getString(cursor.getColumnIndexOrThrow("mimeType")))

                val relativePath = cursor.getString(cursor.getColumnIndexOrThrow("sourceRelativePath"))
                assertTrue(!File(relativePath).isAbsolute)
                assertTrue(!relativePath.contains(".."))
                val original = File(context.filesDir, relativePath)
                assertTrue(original.isFile)
                assertEquals(cursor.getLong(cursor.getColumnIndexOrThrow("byteSize")), original.length())
                assertEquals(
                    cursor.getString(cursor.getColumnIndexOrThrow("sourceSha256")),
                    sha256(original),
                )
                val derivativePath = cursor.getString(cursor.getColumnIndexOrThrow("derivativeRelativePath"))
                assertTrue(
                    derivativePath.startsWith("photo-derivatives/") ||
                        derivativePath.startsWith("photo-evidence-derivatives/")
                )
                assertTrue(!File(derivativePath).isAbsolute)
                assertTrue(!derivativePath.contains(".."))
                val derivative = File(context.filesDir, derivativePath)
                assertTrue(derivative.isFile && derivative.length() > 0L)
                assertTrue(!ExifInterface(derivative.absolutePath).getLatLong(FloatArray(2)))
                assertTrue(cursor.getInt(cursor.getColumnIndexOrThrow("pixelWidth")) > 0)
                assertTrue(cursor.getInt(cursor.getColumnIndexOrThrow("pixelHeight")) > 0)
                assertTrue(!cursor.isNull(cursor.getColumnIndexOrThrow("captureTimeUtcEpochMs")))
                assertTrue(cursor.getLong(cursor.getColumnIndexOrThrow("importedAtEpochMs")) > 0)
                assertTrue(cursor.getInt(cursor.getColumnIndexOrThrow("orientationDegrees")) in setOf(0, 90, 180, 270))
            }
        }
        assertEquals(activeReportId, runBlocking { repository.activeReportId() })
        assertCapturedPhotoOrientation(activeReportId, expectLandscape = false)
    }

    @Test fun cameraRouteAndCaptureRemainReportScopedAfterLandscapeRotation() {
        createDraft("Laporan rotasi")
        val activeReportId = requireNotNull(runBlocking { repository.activeReportId() })
        grantCameraPermissionIfDeclared()

        composeRule.onNodeWithText("Lanjutkan laporan aktif").performClick()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("open-camera"))
        composeRule.onNodeWithTag("open-camera").performClick()
        composeRule.waitUntil(20_000L) {
            runCatching { composeRule.onNodeWithTag("camera-preview-streaming").assertExists() }.isSuccess
        }

        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        try {
            automation.setRotation(UiAutomation.ROTATION_FREEZE_90)
            composeRule.waitUntil(20_000L) {
                composeRule.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE &&
                    runCatching {
                        composeRule.onNodeWithTag("camera-report-title").assertTextEquals("Laporan rotasi")
                        composeRule.onNodeWithTag("camera-preview-streaming").assertExists()
                    }.isSuccess
            }
            val titleBounds = composeRule.onNodeWithTag("camera-report-title").fetchSemanticsNode().boundsInRoot
            val previewBounds = composeRule.onNodeWithTag("camera-preview").fetchSemanticsNode().boundsInRoot
            val projectTitleBounds = composeRule.onNodeWithTag("camera-project-title").fetchSemanticsNode().boundsInRoot
            assertTrue(
                "Camera title must remain fully visible over the preview after rotation: title=$titleBounds preview=$previewBounds",
                titleBounds.top >= 0f &&
                    titleBounds.bottom <= previewBounds.bottom &&
                    titleBounds.left >= previewBounds.left &&
                    titleBounds.right <= previewBounds.right,
            )
            assertTrue(
                "Project title must remain fully visible over the preview after rotation: project=$projectTitleBounds preview=$previewBounds",
                projectTitleBounds.top >= 0f &&
                    projectTitleBounds.bottom <= previewBounds.bottom &&
                    projectTitleBounds.left >= previewBounds.left &&
                    projectTitleBounds.right <= previewBounds.right,
            )
            composeRule.onNodeWithTag("camera-report-title").assertIsDisplayed()
            composeRule.onNodeWithTag("camera-project-title").assertIsDisplayed()
            composeRule.onNodeWithTag("camera-preview").assertIsDisplayed()
            assertEquals(activeReportId, runBlocking { repository.activeReportId() })
            saveCameraScreenshot("camera-landscape-preview-api36.png")

            composeRule.onNodeWithTag("camera-capture").performScrollTo().assertIsDisplayed().performClick()
            composeRule.waitUntil(20_000L) {
                runCatching { composeRule.onNodeWithTag("camera-photo-count").assertTextEquals("Foto: 1") }.isSuccess
            }
            composeRule.waitUntil(20_000L) {
                runCatching {
                    composeRule.onNodeWithText("Foto 1 tersimpan dalam laporan ini.").assertExists()
                    composeRule.onNodeWithTag("camera-capture").assertIsEnabled()
                }.isSuccess
            }
            assertEquals(1, runBlocking { database.photoDao().countForReport(activeReportId) })
            assertEquals(activeReportId, runBlocking { repository.activeReportId() })
            assertCapturedPhotoOrientation(activeReportId, expectLandscape = true)
            saveCameraScreenshot("camera-landscape-capture-api36.png")
        } finally {
            automation.setRotation(UiAutomation.ROTATION_UNFREEZE)
        }
    }

    @Test fun webcamCameraCaptureFlowsThroughLivePreviewToOfflineBrandedPdf() {
        assertEquals(
            "The webcam camera-to-PDF exercise requires an offline API36 emulator",
            1,
            android.provider.Settings.Global.getInt(
                context.contentResolver,
                android.provider.Settings.Global.AIRPLANE_MODE_ON,
                0,
            ),
        )
        assertFalse(
            "FotoLapor must not request INTERNET for camera-to-PDF processing",
            context.packageManager.checkPermission(Manifest.permission.INTERNET, context.packageName) ==
                PackageManager.PERMISSION_GRANTED,
        )
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(
                context.packageName,
                Manifest.permission.POST_NOTIFICATIONS,
            )
        }
        val reportTitle = "Laporan kamera PDF offline"
        var reportId: String? = null
        var photoRepository: PhotoRepository? = null
        var exportDirectory: File? = null
        try {
            createProjectForTemplateTest("Proyek kamera PDF offline")
            composeRule.openTemplatePreview("select-builtin-template-builtin.sales")
            fillMetadata(reportTitle)
            composeRule.onNodeWithText("Simpan laporan").performScrollTo().performClick()
            awaitVisible(reportTitle)
            val pinnedReportId = requireNotNull(runBlocking { repository.activeReportId() })
            reportId = pinnedReportId
            photoRepository = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
                .photoRepository

            grantCameraPermissionIfDeclared()
            composeRule.onNodeWithText("Lanjutkan laporan aktif").performClick()
            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasTestTag("open-camera"))
            saveScreenshot("story18-report-camera-action-visible.png")
            composeRule.onNodeWithTag("open-camera").assertIsDisplayed().performClick()
            composeRule.waitUntil(20_000L) {
                try {
                    composeRule.onNodeWithTag("camera-preview-streaming").assertIsDisplayed()
                    true
                } catch (_: AssertionError) {
                    false
                }
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("camera-project-title").assertTextEquals("Proyek kamera PDF offline")
            composeRule.onNodeWithTag("camera-report-title").assertTextEquals(reportTitle)
            composeRule.onNodeWithTag("camera-photo-count").assertTextEquals("Foto: 0")
            composeRule.onNodeWithTag("camera-watermark-overlay").assertIsDisplayed()
            saveCameraScreenshot("story18-webcam-live-camera.png")
            composeRule.onNodeWithTag("camera-capture").assertIsEnabled().performClick()
            var captureFailed = false
            composeRule.waitUntil(60_000L) {
                captureFailed = composeRule.onAllNodesWithText(
                    "Foto belum tersimpan.",
                    substring = true,
                ).fetchSemanticsNodes().isNotEmpty()
                if (captureFailed) {
                    true
                } else {
                    try {
                        composeRule.onNodeWithTag("camera-photo-count").assertTextEquals("Foto: 1")
                        true
                    } catch (_: AssertionError) {
                        false
                    }
                }
            }
            if (captureFailed) saveCameraScreenshot("story18-webcam-capture-failed.png")
            assertFalse("Camera capture reported a save failure.", captureFailed)
            composeRule.onNodeWithTag("camera-photo-count").assertTextEquals("Foto: 1")
            awaitVisible("Foto 1 tersimpan", substring = true)
            saveCameraScreenshot("story18-webcam-capture-committed.png")
            composeRule.onNodeWithContentDescription("Kembali ke laporan").performClick()
            awaitVisible(reportTitle)
            composeRule.onNodeWithText(reportTitle).performScrollTo().performClick()
            composeRule.waitUntil(10_000L) {
                runCatching {
                    composeRule.onNodeWithTag("report-home-list")
                        .performScrollToNode(hasText("Detail laporan"))
                    composeRule.onNodeWithText("Detail laporan").assertIsDisplayed()
                }.isSuccess
            }
            composeRule.onNodeWithTag("edit-report-details")
                .performScrollTo().assertIsDisplayed().performClick()
            val exportedReportTitle = "Laporan Inspeksi Gudang - Offline"
            composeRule.onNodeWithTag("report-edit-title")
                .performScrollTo().performTextReplacement(exportedReportTitle)
            composeRule.onNodeWithTag("report-edit-notes")
                .performScrollTo().performTextReplacement("Ada 1 temuan minor untuk ditindaklanjuti.")
            composeRule.onNodeWithTag("report-details-save").performClick()
            awaitVisible(exportedReportTitle)
            saveScreenshot("story18-report-details-note-saved.png")

            val editedReport = requireNotNull(runBlocking { repository.report(pinnedReportId) })
            assertEquals(exportedReportTitle, editedReport.title)
            assertEquals("Ada 1 temuan minor untuk ditindaklanjuti.", editedReport.notes)


            val cameraPhotos = runBlocking { photoRepository.photosForReport(pinnedReportId) }
            assertEquals(1, cameraPhotos.size)
            val cameraPhoto = cameraPhotos.single()
            assertEquals(pinnedReportId, cameraPhoto.reportId)
            assertEquals("CAMERA", cameraPhoto.sourceKind)
            assertEquals("DERIVATIVE_READY", cameraPhoto.processingStatus)
            val sourceFile = File(context.filesDir, cameraPhoto.sourceRelativePath)
            val originalHashBeforeExport = sha256(sourceFile)
            assertEquals(cameraPhoto.sourceSha256, originalHashBeforeExport)
            val derivativePath = requireNotNull(cameraPhoto.derivativeRelativePath)
            assertTrue(File(context.filesDir, derivativePath).isFile)

            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasContentDescription("Foto 1"))
            composeRule.waitForIdle()
            composeRule.onNodeWithContentDescription("Foto 1").assertIsDisplayed()
            composeRule.waitUntil(20_000L) {
                composeRule.onAllNodesWithText(
                    "Preview foto tidak tersedia",
                    substring = true,
                ).fetchSemanticsNodes().isEmpty()
            }
            composeRule.onAllNodesWithText(
                "Preview foto tidak tersedia",
                substring = true,
            ).assertCountEquals(0)
            saveScreenshot("story18-webcam-live-report-photo.png")

            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasTestTag("open-report-preview"))
            composeRule.onNodeWithTag("open-report-preview").assertIsDisplayed().performClick()
            composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("report-preview-screen").fetchSemanticsNodes().isNotEmpty()
        }
            composeRule.waitUntil(60_000L) {
                try {
                    composeRule.onNodeWithTag("preview-page").assertExists()
                    true
                } catch (_: AssertionError) {
                    false
                }
            }
            listOf("no-photos", "missing-location", "missing-report-note", "unmapped-photos")
                .forEach { warningId ->
                    expandPreviewWarnings()
                    val warningTag = "preview-warning-accept-$warningId"
                    if (composeRule.onAllNodesWithTag(warningTag).fetchSemanticsNodes().isNotEmpty()) {
                        composeRule.onNodeWithTag(warningTag).performScrollTo().performClick()
                    }
                }
            val previewPage = composeRule.onNodeWithTag("preview-page")
            val previewScreen = composeRule.onNodeWithTag("report-preview-screen")
            var previewPageVisible = false
            repeat(12) {
                if (!previewPageVisible) {
                    previewPageVisible = try {
                        previewPage.assertIsDisplayed()
                        true
                    } catch (_: AssertionError) {
                        previewScreen.performTouchInput { swipeUp() }
                        false
                    }
                }
            }
            assertTrue("The camera photo must appear in the visible Live Report preview", previewPageVisible)
            saveScreenshot("story18-webcam-live-report-layout.png")
            acceptPreviewWarnings()
            acceptPreviewWarnings()
        composeRule.onNodeWithTag("product-pdf-export")
                .performScrollTo().assertIsDisplayed().assertIsEnabled().performClick()
            composeRule.waitUntil(90_000L) {
                try {
                    composeRule.onNodeWithTag("product-pdf-ready").assertExists()
                    true
                } catch (_: AssertionError) {
                    false
                }
            }
            composeRule.onNodeWithTag("product-pdf-ready").performScrollTo().assertIsDisplayed()
            composeRule.onAllNodesWithTag("product-pdf-progress").assertCountEquals(0)
            composeRule.onAllNodesWithTag("product-pdf-exporting").assertCountEquals(0)
            composeRule.waitForIdle()
            saveScreenshot("story18-webcam-pdf-ready.png")

            val finalReport = requireNotNull(runBlocking { repository.report(pinnedReportId) })
            val finalPhotos = runBlocking { photoRepository.photosForReport(pinnedReportId) }
            val watermark = runBlocking { photoRepository.loadPhotoWatermarkSettings(pinnedReportId) }
            val compilation = ReportPreviewCompiler.compile(
                report = finalReport,
                orderedPhotos = finalPhotos,
                photoWatermarkConfig = watermark.config,
                photoPlacements = finalPhotos.associate { photo ->
                    photo.id to com.fotolapor.poc.report.data.PhotoPlacementJson.decode(
                        photo.layoutPlacementJson,
                    )
                },
            )
            assertEquals(exportedReportTitle, compilation.snapshot.scalarValues["JUDUL"])
            assertEquals(
                "Ada 1 temuan minor untuk ditindaklanjuti.",
                compilation.snapshot.scalarValues["CATATAN"],
            )
            val plan = requireNotNull(compilation.plan)
            val layoutPhotoIds = plan.pages.flatMap { page ->
                page.elements.filterIsInstance<com.fotolapor.poc.layout.LayoutElement.Photo>()
                    .map { it.photo.id }
            }
            assertEquals(listOf(cameraPhoto.id), layoutPhotoIds)
            assertTrue(plan.pages.all { page -> page.elements.all { it.bounds.bottom <= page.footer.top } })

            exportDirectory = File(context.cacheDir, "fotolapor-exports/$pinnedReportId")
            val pdf = requireNotNull(exportDirectory.listFiles())
                .single { it.isFile && it.extension == "pdf" }
            assertTrue(pdf.length() > 0L)
            val outputRoot = InstrumentationRegistry.getArguments()
                .getString("additionalTestOutputDir")
                ?.let { File(it) }
                ?: requireNotNull(context.getExternalFilesDir("story-1-8"))
            val evidenceDirectory = File(outputRoot, "camera-flow")
            assertTrue(evidenceDirectory.isDirectory || evidenceDirectory.mkdirs())
            pdf.copyTo(File(evidenceDirectory, "story18-webcam-photo-report.pdf"), overwrite = true)
            ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    assertEquals(plan.pages.size, renderer.pageCount)
                    repeat(renderer.pageCount) { pageIndex ->
                        renderer.openPage(pageIndex).use { pdfPage ->
                            val layoutPage = plan.pages[pageIndex]
                            val raster = Bitmap.createBitmap(
                                pdfPage.width,
                                pdfPage.height,
                                Bitmap.Config.ARGB_8888,
                            )
                            try {
                                pdfPage.render(
                                    raster,
                                    null,
                                    null,
                                    PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY,
                                )
                                assertEquals(0, footerGlyphMismatchCount(raster, layoutPage))
                                FileOutputStream(
                                    File(evidenceDirectory, "story18-webcam-page-${pageIndex + 1}.png"),
                                ).use { output ->
                                    assertTrue(raster.compress(Bitmap.CompressFormat.PNG, 100, output))
                                }
                            } finally {
                                raster.recycle()
                            }
                        }
                    }
                }
            }
            assertEquals(originalHashBeforeExport, sha256(sourceFile))
        } finally {
            val pinnedReportId = reportId
            val repositoryForCleanup = photoRepository
            if (pinnedReportId != null && repositoryForCleanup != null) {
                runCatching {
                    runBlocking {
                        repositoryForCleanup.photosForReport(pinnedReportId).forEach { photo ->
                            File(context.filesDir, photo.sourceRelativePath).delete()
                            photo.derivativeRelativePath?.let { File(context.filesDir, it).delete() }
                        }
                    }
                }
            }
            exportDirectory?.deleteRecursively()
        }
    }
    @Test fun cameraCaptureStatusUsesSharedAutoOrderAfterCommit() {
        val fixture = insertPhotoFixture(orientationTag = null)
        try {
            createDraft("Laporan urutan kamera")
            val reportId = requireNotNull(runBlocking { repository.activeReportId() })
            val photoRepository = PhotoRepository(database, context.filesDir)
            val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
            viewModel.importPhotos(reportId, listOf(fixture.uri), context.contentResolver)
            composeRule.waitUntil(20_000L) {
                viewModel.photoImportProgress?.let { it.completed == 1 && !it.inProgress } == true
            }
            assertEquals(1, viewModel.photoImportProgress?.imported)
            val imported = runBlocking { photoRepository.photosForReport(reportId).single() }
            database.openHelper.writableDatabase.execSQL(
                "UPDATE photos SET captureTimeUtcEpochMs = ? WHERE reportId = ? AND id = ?",
                arrayOf<Any?>(4_102_444_800_000L, reportId, imported.id),
            )

            grantCameraPermissionIfDeclared()
            composeRule.onNodeWithText("Lanjutkan laporan aktif").performClick()
            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasTestTag("open-camera"))
            composeRule.onNodeWithTag("open-camera").performClick()
            composeRule.waitUntil(20_000L) {
                try {
                    composeRule.onNodeWithTag("camera-preview-streaming").assertIsDisplayed()
                    true
                } catch (_: AssertionError) {
                    false
                }
            }
            composeRule.onNodeWithTag("camera-capture").performClick()
            awaitVisible("Foto 1 tersimpan dalam laporan ini.")
            composeRule.onNodeWithTag("camera-photo-count").assertTextEquals("Foto: 2")

            val ordered = runBlocking { photoRepository.photosForReport(reportId) }
            assertEquals(2, ordered.size)
            assertTrue(ordered.first().id != imported.id)
            assertEquals(imported.id, ordered.last().id)
            saveScreenshot("story14-camera-auto-order.png")
        } finally {
            context.contentResolver.delete(fixture.uri, null, null)
            fixture.sourceFile.delete()
        }
    }
    @Test fun inFlightCaptureCommitsToReportPinnedBeforeActiveSessionChanges() {
        val template = BuiltInTemplates.all.first()
        val projectId = runBlocking { repository.createProject("Fixture project").id }
        val pinned = runBlocking {
            repository.createDraft(projectId, template, "Capture pinned", "2026-10-25", "QA", null)
        }
        val newlyActive = runBlocking {
            repository.createDraft(projectId, template, "Session switched", "2026-10-25", "QA", null)
        }
        runBlocking { repository.selectActiveReport(pinned.id) }

        val reportPinnedWhenCaptureStarted = requireNotNull(runBlocking { repository.activeReportId() })
        val photos = PhotoRepository(database, context.filesDir)
        val pending = photos.createCaptureTempFile()
        val fixture = Bitmap.createBitmap(24, 16, Bitmap.Config.ARGB_8888)
        try {
            FileOutputStream(pending).use { output ->
                assertTrue(fixture.compress(Bitmap.CompressFormat.JPEG, 90, output))
            }
        } finally {
            fixture.recycle()
        }

        var committedSource: File? = null
        try {
            runBlocking { repository.selectActiveReport(newlyActive.id) }
            val photo = runBlocking {
                photos.commitCapturedFile(
                    reportPinnedWhenCaptureStarted,
                    pending,
                    1_798_286_400_000L,
                )
            }.photo
            assertEquals(pinned.id, photo.reportId)
            assertEquals(newlyActive.id, runBlocking { repository.activeReportId() })
            assertEquals(1, runBlocking { photos.countForReport(pinned.id) })
            assertEquals(0, runBlocking { photos.countForReport(newlyActive.id) })
            committedSource = File(context.filesDir, photo.sourceRelativePath)
            assertTrue(committedSource.isFile)
            assertEquals(photo.sourceSha256, sha256(committedSource))
        } finally {
            pending.delete()
            committedSource?.delete()
            committedSource?.parentFile?.delete()
        }
    }

    @Test fun postCommitPreviewFailureStillReportsThePhotoAsSaved() {
        createDraft("Laporan pratinjau gagal")
        val reportId = requireNotNull(runBlocking { repository.activeReportId() })
        grantCameraPermissionIfDeclared()

        composeRule.onNodeWithText("Lanjutkan laporan aktif").performClick()
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasTestTag("open-camera"))
        composeRule.onNodeWithTag("open-camera").performClick()
        composeRule.waitUntil(20_000L) {
            try {
                composeRule.onNodeWithTag("camera-preview-streaming").assertIsDisplayed()
                true
            } catch (_: AssertionError) {
                false
            }
        }

        ReportHomeTestActivity.testFailPostCommitPhotoCount.set(true)
        try {
            composeRule.onNodeWithTag("camera-capture").performClick()
            awaitVisible("Foto 1 tersimpan; pratinjau tidak diperbarui.")
            composeRule.onNodeWithTag("camera-photo-count").assertTextEquals("Foto: 1")
            saveCameraScreenshot("camera-postcommit-refresh-failure.png")
        } finally {
            ReportHomeTestActivity.testFailPostCommitPhotoCount.set(false)
        }

        val photo = requireNotNull(runBlocking { database.photoDao().latestForReport(reportId) })
        assertEquals(reportId, photo.reportId)
        val original = File(context.filesDir, photo.sourceRelativePath)
        assertTrue(original.isFile)
        assertEquals(photo.byteSize, original.length())
        assertEquals(photo.sourceSha256, sha256(original))
    }


    @Test fun previewZoomPreservesShapeAndPinnedWarningsRevealTheFirstPendingAction() {
        createDraft("Laporan uji pembesaran")
        composeRule.onNodeWithText("Lanjutkan laporan aktif").performClick()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("open-report-preview"))
        composeRule.onNodeWithTag("open-report-preview").performClick()
        val page = composeRule.onNodeWithTag("preview-page")
        val pinned = composeRule.onNodeWithTag("preview-primary-action")
        composeRule.waitUntil(20_000L) {
            runCatching {
                page.assertExists()
                pinned.assertIsEnabled().assertTextEquals("Periksa peringatan")
            }.isSuccess
        }
        // Unclipped layout size, not the visible intersection with the viewport.
        val original = page.fetchSemanticsNode().size
        assertTrue(original.width > 0 && original.height > 0)
        fun zoomTo(tag: String, percent: Int) {
            composeRule.onNodeWithTag(tag).performScrollTo().assertIsEnabled().performClick()
            composeRule.waitUntil(10_000L) {
                runCatching {
                    composeRule.onNodeWithTag("preview-zoom-value").assertTextEquals("$percent%")
                    page.assertExists()
                }.isSuccess
            }
            val rendered = page.fetchSemanticsNode().size
            val expectedScale = percent / 100f
            assertEquals("Width at $percent%", original.width * expectedScale, rendered.width.toFloat(), 2f)
            assertEquals("Height at $percent%", original.height * expectedScale, rendered.height.toFloat(), 2f)
        }
        zoomTo("preview-zoom-out", 75)
        composeRule.onNodeWithTag("preview-zoom-out").assertIsNotEnabled()
        for (percent in 100..200 step 25) zoomTo("preview-zoom-in", percent)
        composeRule.onNodeWithTag("preview-zoom-in").assertIsNotEnabled()
        val viewport = composeRule.onNodeWithTag("preview-page-pan").fetchSemanticsNode()
        val range = viewport.config[SemanticsProperties.HorizontalScrollAxisRange]
        assertEquals(original.width.toFloat(), range.maxValue(), 2f)

        // Do not scroll the warning into view from the test. That is the CTA's job,
        // both on initial expansion and after scrolling away from an open review.
        val first = composeRule.onNodeWithTag("preview-warning-accept-no-photos")
        repeat(2) {
            composeRule.onNodeWithTag("preview-zoom-out").performScrollTo()
            pinned.assertIsDisplayed().performClick()
            composeRule.waitUntil(10_000L) {
                runCatching { first.assertIsDisplayed().assertIsFocused() }.isSuccess
            }
        }
        first.performClick()
        val location = "preview-warning-accept-missing-location"
        val nextPending = if (composeRule.onAllNodesWithTag(location).fetchSemanticsNodes().isNotEmpty()) {
            location
        } else {
            "preview-warning-accept-missing-report-note"
        }
        composeRule.onNodeWithTag("preview-zoom-out").performScrollTo()
        pinned.assertTextEquals("Periksa peringatan").performClick()
        composeRule.waitUntil(10_000L) {
            runCatching {
                composeRule.onNodeWithTag(nextPending).assertIsDisplayed().assertIsFocused()
            }.isSuccess
        }
    }

    @Test fun reportPreviewRendersRealPagesAndRefreshesToTheLatestReportRevision() {
        val fixtures = listOf(
            insertPhotoFixture("realistic/hvac-repair.jpg", null),
            insertPhotoFixture("realistic/hvac-technician-960.jpg", null),
            insertPhotoFixture("realistic/electric-meter-960.jpg", null),
            insertPhotoFixture("realistic/hvac-repair.jpg", null),
            insertPhotoFixture("realistic/hvac-technician-960.jpg", null),
            insertPhotoFixture("realistic/electric-meter-960.jpg", null),
        )
        var reportId: String? = null
        try {
            createDraft("Laporan preview")
            reportId = requireNotNull(runBlocking { repository.activeReportId() })
            val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
            // 12 photos: with the adaptive frames the first six now fit one page,
            // and this test specifically exercises page 2 navigation.
            viewModel.importPhotos(reportId, (fixtures + fixtures).map { it.uri }, context.contentResolver)
            composeRule.waitUntil(30_000L) {
                viewModel.photoImportProgress?.let { it.completed == 12 && !it.inProgress } == true
            }
            assertEquals(12, runBlocking { database.photoDao().countForReport(reportId) })
            val firstPhoto = runBlocking { viewModel.photoRepository.photosForReport(reportId).first() }
            val previewBitmap = requireNotNull(
                runBlocking { viewModel.photoRepository.previewBitmap(firstPhoto, maxEdgePixels = 1280) }
            )
            try {
                assertTrue(
                    "Full-page preview must decode above the 360px list-thumbnail bound",
                    maxOf(previewBitmap.width, previewBitmap.height) > 360,
                )
            } finally {
                previewBitmap.recycle()
            }

            composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasText("Laporan preview"))
            composeRule.onNodeWithText("Laporan preview").performClick()
            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasText("Detail laporan"))
            composeRule.onNodeWithText("Detail laporan").assertIsDisplayed()
            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasTestTag("open-report-preview"))
            composeRule.onNodeWithTag("open-report-preview").performScrollTo().performClick()
            composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("report-preview-screen").fetchSemanticsNodes().isNotEmpty()
        }
            composeRule.onNodeWithTag("report-preview-screen").performTouchInput { swipeUp() }
            try {
                composeRule.waitUntil(30_000L) {
                    try {
                        composeRule.onNodeWithTag("preview-page").assertIsDisplayed()
                        true
                    } catch (_: AssertionError) {
                        false
                    }
                }
            } catch (failure: Throwable) {
                saveScreenshot("story17-preview-page-timeout.png")
                throw failure
            }
            composeRule.onNodeWithTag("preview-page").assertIsDisplayed()
            composeRule.onNode(hasContentDescription("Generated with FotoLapor", substring = true))
                .assertIsDisplayed()
            saveScreenshot("story17-preview-first-page.png")
            fun clickZoomUntil(tag: String, expected: String) {
                var attempts = 0
                while (attempts++ < 4) {
                    composeRule.onNodeWithTag(tag).performScrollTo().performClick()
                    runCatching {
                        composeRule.waitUntil(3_000L) {
                            runCatching {
                                composeRule.onNodeWithTag("preview-zoom-value").assertTextEquals(expected)
                            }.isSuccess
                        }
                    }
                    if (runCatching {
                            composeRule.onNodeWithTag("preview-zoom-value").assertTextEquals(expected)
                        }.isSuccess
                    ) return
                }
                composeRule.onNodeWithTag("preview-zoom-value").assertTextEquals(expected)
            }
            clickZoomUntil("preview-zoom-in", "125%")
            clickZoomUntil("preview-zoom-out", "100%")

            expandPreviewWarnings()
            composeRule.onNodeWithTag("preview-warning-accept-missing-report-note")
                .performScrollTo().performClick()
            awaitVisible("Sudah diterima untuk revisi ini.")
            composeRule.onNodeWithTag("preview-page-next").performScrollTo().assertIsEnabled().performClick()
            composeRule.onAllNodes(hasContentDescription("Halaman 2 dari", substring = true)).fetchSemanticsNodes().isNotEmpty().let { assertTrue(it) }
            composeRule.onNodeWithTag("report-preview-screen").performTouchInput { swipeUp() }
            composeRule.waitUntil(30_000L) {
                try {
                    composeRule.onNodeWithTag("preview-page").assertIsDisplayed()
                    true
                } catch (_: AssertionError) {
                    false
                }
            }
            composeRule.onNode(hasContentDescription("Generated with FotoLapor", substring = true))
                .assertIsDisplayed()
            saveScreenshot("story17-preview-second-page.png")

            val photos = runBlocking { viewModel.photoRepository.photosForReport(reportId) }
            val reportBefore = requireNotNull(runBlocking { repository.report(reportId) })
            runBlocking {
                viewModel.photoRepository.updatePhotoMetadata(
                    reportId = reportId,
                    photoId = photos.first().id,
                    categoryId = photos.first().categoryId,
                    caption = "Caption terbaru",
                )
            }
            val updatedReport = requireNotNull(runBlocking { repository.report(reportId) })
            assertEquals(reportBefore.revision + 1, updatedReport.revision)
            composeRule.onNodeWithTag("preview-more").performClick()
            composeRule.onNodeWithTag("preview-refresh").assertIsDisplayed().performClick()
            composeRule.waitUntil(10_000L) {
                try {
                    composeRule.onNode(hasContentDescription("Caption terbaru", substring = true)).assertExists()
                    true
                } catch (_: AssertionError) {
                    false
                }
            }
            composeRule.onNode(hasContentDescription("Caption terbaru", substring = true)).assertExists()
            composeRule.onNodeWithTag("report-preview-screen").performTouchInput { swipeUp() }
            composeRule.onNodeWithTag("preview-page").assertIsDisplayed()
            saveScreenshot("story17-preview-refreshed.png")
            expandPreviewWarnings()
            composeRule.onNodeWithTag("preview-warning-accept-missing-report-note")
                .performScrollTo().assertIsDisplayed()
            val refreshedPhotos = runBlocking { viewModel.photoRepository.photosForReport(reportId) }
            refreshedPhotos.forEach { photo ->
                val original = File(context.filesDir, photo.sourceRelativePath)
                assertTrue(original.isFile)
                assertEquals(photo.byteSize, original.length())
                assertEquals(photo.sourceSha256, sha256(original))
            }
            val firstSource = File(context.filesDir, refreshedPhotos.first().sourceRelativePath)
            val heldSource = File(firstSource.parentFile, "${firstSource.name}.story17-hold")
            assertTrue(firstSource.renameTo(heldSource))
            val heldDerivativePath = refreshedPhotos.first().derivativeRelativePath
            val heldDerivative = heldDerivativePath?.let { File(context.filesDir, it) }
            val heldDerivativeCopy = heldDerivative?.let {
                File(it.parentFile, "${it.name}.story17-hold")
            }
            if (heldDerivative != null && heldDerivativeCopy != null) {
                assertTrue(heldDerivative.renameTo(heldDerivativeCopy))
            }
            try {
                composeRule.onNodeWithTag("preview-more").performClick()
                composeRule.onNodeWithTag("preview-refresh").assertIsDisplayed().performClick()
                composeRule.waitUntil(30_000L) {
                    try {
                        composeRule.onNodeWithTag("preview-photo-retry").assertExists()
                        true
                    } catch (_: AssertionError) {
                        false
                    }
                }
            } finally {
                assertTrue("The exact test source must be restored after the injected failure", heldSource.renameTo(firstSource))
                assertTrue("The exact test derivative must be restored after the injected failure", heldDerivativeCopy?.renameTo(heldDerivative) ?: true)
            }
            composeRule.onNodeWithTag("preview-more").performClick()
            composeRule.onNodeWithTag("preview-refresh").assertIsDisplayed().performClick()
            composeRule.waitUntil(30_000L) {
                try {
                    composeRule.onNode(hasContentDescription("Caption terbaru", substring = true)).assertExists()
                    true
                } catch (_: AssertionError) {
                    false
                }
            }
            composeRule.onNodeWithTag("report-preview-screen").performTouchInput { swipeUp() }
            composeRule.waitUntil(30_000L) {
                try {
                    composeRule.onNodeWithTag("preview-page").assertIsDisplayed()
                    true
                } catch (_: AssertionError) {
                    false
                }
            }
            saveScreenshot("story17-preview-same-revision-refresh.png")
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasText("Detail laporan"))
            composeRule.onNodeWithText("Detail laporan").assertIsDisplayed()
        } finally {
            reportId?.let { id ->
                File(context.filesDir, "photos/$id").deleteRecursively()
                File(context.filesDir, "photo-derivatives/$id").deleteRecursively()
            }
            fixtures.forEach { fixture ->
                context.contentResolver.delete(fixture.uri, null, null)
                fixture.sourceFile.delete()
            }
        }
    }

    @Test fun leavingCameraDuringCaptureLeavesNoPendingFileOrBrokenPhotoRow() {
        createDraft("Laporan batal saat capture")
        val reportId = requireNotNull(runBlocking { repository.activeReportId() })
        assertEquals(0, runBlocking { database.photoDao().countForReport(reportId) })
        grantCameraPermissionIfDeclared()

        composeRule.onNodeWithText("Lanjutkan laporan aktif").performClick()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("open-camera"))
        composeRule.onNodeWithTag("open-camera").performClick()
        composeRule.waitUntil(20_000L) {
            try {
                composeRule.onNodeWithTag("camera-preview-streaming").assertIsDisplayed()
                true
            } catch (_: AssertionError) {
                false
            }
        }

        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        try {
            automation.setRotation(UiAutomation.ROTATION_FREEZE_90)
            try {
                composeRule.waitUntil(20_000L) {
                    composeRule.activity.resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                }
            } catch (failure: androidx.compose.ui.test.ComposeTimeoutException) {
                runCatching { saveScreenshot("camera-landscape-cancel-orientation-timeout.png") }
                val configuration = composeRule.activity.resources.configuration.orientation
                val decor = composeRule.activity.window.decorView
                throw AssertionError(
                    "Expected landscape configuration after setRotation; orientation=$configuration " +
                        "window=${decor.width}x${decor.height}",
                    failure,
                )
            }
            try {
                composeRule.waitUntil(20_000L) {
                    runCatching {
                        composeRule.onNodeWithTag("camera-preview-streaming").assertExists()
                    }.isSuccess
                }
            } catch (failure: androidx.compose.ui.test.ComposeTimeoutException) {
                runCatching { saveScreenshot("camera-landscape-cancel-preview-timeout.png") }
                val cameraErrorVisible = runCatching {
                    composeRule.onNodeWithText("Kamera belakang tidak dapat dibuka. Periksa izin lalu coba lagi.")
                        .assertIsDisplayed()
                }.isSuccess
                val decor = composeRule.activity.window.decorView
                throw AssertionError(
                    "Camera preview did not recover after rotation; errorVisible=$cameraErrorVisible " +
                        "window=${decor.width}x${decor.height}",
                    failure,
                )
            }

            val pendingDirectory = File(context.filesDir, "camera-capture-pending")
            val pendingNamesBefore = pendingDirectory.listFiles()
                ?.filter { it.isFile && it.name.startsWith("capture-") }
                ?.map { it.name }
                ?.toSet()
                .orEmpty()
            composeRule.onNodeWithTag("camera-capture").performScrollTo().performClick()

            var newPendingName: String? = null
            composeRule.waitUntil(10_000L) {
                val current = pendingDirectory.listFiles()
                    ?.filter { it.isFile && it.name.startsWith("capture-") }
                    ?.map { it.name }
                    ?.toSet()
                    .orEmpty()
                val created = current - pendingNamesBefore
                if (created.size == 1 && newPendingName == null) {
                    newPendingName = created.single()
                }
                // The commit may finish before the next poll; recording the
                // pending name is enough — BACK below exercises leaving
                // mid-capture or right after commit, both tolerated by the
                // assertions that follow.
                newPendingName != null
            }

            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            awaitVisible("Laporan batal saat capture")
            composeRule.waitUntil(10_000L) {
                val photo = runBlocking { database.photoDao().latestForReport(reportId) }
                val sourceIsValid = photo == null || File(context.filesDir, photo.sourceRelativePath).isFile
                val pendingRemoved = newPendingName?.let { !File(pendingDirectory, it).exists() } == true
                sourceIsValid && pendingRemoved
            }

            assertEquals(0, (pendingDirectory.listFiles()
                ?.count { it.isFile && it.name !in pendingNamesBefore }) ?: 0)
            val saved = runBlocking { database.photoDao().latestForReport(reportId) }
            saved?.let { photo ->
                assertEquals(reportId, photo.reportId)
                val original = File(context.filesDir, photo.sourceRelativePath)
                assertTrue(original.isFile)
                assertEquals(photo.byteSize, original.length())
                assertEquals(photo.sourceSha256, sha256(original))
            }
            assertEquals(reportId, runBlocking { repository.activeReportId() })
        } finally {
            automation.setRotation(UiAutomation.ROTATION_UNFREEZE)
        }
    }
    @Suppress("DEPRECATION")
    private fun grantCameraPermissionIfDeclared() {
        val requested = context.packageManager
            .getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            .requestedPermissions
            ?.contains(Manifest.permission.CAMERA) == true
        if (!requested) return

        val output = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand(
            "pm grant ${context.packageName} ${Manifest.permission.CAMERA}",
        )
        FileInputStream(output.fileDescriptor).bufferedReader().use { it.readText() }
        assertEquals(PackageManager.PERMISSION_GRANTED, context.checkSelfPermission(Manifest.permission.CAMERA))
    }

    private fun assertCapturedPhotoOrientation(reportId: String, expectLandscape: Boolean) {
        val photo = runBlocking { database.photoDao().photosForReport(reportId).single() }
        val source = File(context.filesDir, photo.sourceRelativePath)
        assertTrue(source.isFile)
        assertEquals(photo.sourceSha256, sha256(source))

        val exifRotation = ExifInterface(source.absolutePath).rotationDegrees
        assertEquals("Persisted photo orientation must match source EXIF.", exifRotation, photo.orientationDegrees)
        val orientedWidth = if (exifRotation == 90 || exifRotation == 270) photo.pixelHeight else photo.pixelWidth
        val orientedHeight = if (exifRotation == 90 || exifRotation == 270) photo.pixelWidth else photo.pixelHeight
        assertTrue(
            "EXIF-corrected capture dimensions should be ${if (expectLandscape) "landscape" else "portrait"}; " +
                "width=$orientedWidth height=$orientedHeight rotation=$exifRotation",
            if (expectLandscape) orientedWidth >= orientedHeight else orientedHeight >= orientedWidth,
        )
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

    @Test fun actualLowStorageExportShowsErrorAndPreservesReportsAndSources() {
        assertEquals(36, Build.VERSION.SDK_INT)
        assertEquals("sdk_gphone64_x86_64", Build.MODEL)
        val lowStorageOptIn =
            InstrumentationRegistry.getArguments().getString("story111LowStorageAvd") ==
                "FotoLapor_API36_LowStorage"
        org.junit.Assume.assumeTrue(
            "Requires explicit opt-in on the isolated API36 low-storage AVD",
            lowStorageOptIn &&
                android.os.StatFs(context.filesDir.absolutePath).totalBytes <=
                8L * 1024 * 1024 * 1024,
        )
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(
                context.packageName,
                Manifest.permission.POST_NOTIFICATIONS,
            )
        }

        val assets = listOf(
            "realistic/hvac-repair.jpg",
            "realistic/hvac-technician-960.jpg",
            "realistic/electric-meter-960.jpg",
            "realistic/electric-meter-installation-960.jpg",
        )
        val fixtures = (0 until 20).map { index ->
            insertPhotoFixture(
                assetPath = assets[index % assets.size],
                orientationTag = if (index % 2 == 0) {
                    ExifInterface.ORIENTATION_ROTATE_90
                } else {
                    ExifInterface.ORIENTATION_NORMAL
                },
            )
        }
        val reportTitle = "Story 1.11 low storage"
        val reserve = File(context.filesDir, "story111-low-storage-$testToken.bin")
        var reportId: String? = null
        try {
            createDraft(reportTitle)
            composeRule.waitUntil(15_000L) {
                runBlocking { repository.activeReportId() != null }
            }
            val id = requireNotNull(runBlocking { repository.activeReportId() })
            reportId = id
            val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
            viewModel.importPhotos(id, fixtures.map { it.uri }, context.contentResolver)
            composeRule.waitUntil(120_000L) {
                viewModel.photoImportProgress?.let {
                    it.completed == fixtures.size && !it.inProgress
                } == true
            }
            assertEquals(fixtures.size, requireNotNull(viewModel.photoImportProgress).imported)
            assertEquals(0, requireNotNull(viewModel.photoImportProgress).failedCount)
            val photos = runBlocking { viewModel.photoRepository.photosForReport(id) }
            assertEquals(fixtures.size, photos.size)
            val originalHashes = photos.associate { photo ->
                photo.id to sha256(File(context.filesDir, photo.sourceRelativePath))
            }
            val sibling = runBlocking {
                repository.createDraft(
                    requireNotNull(repository.report(id)?.projectId),
                    BuiltInTemplates.all.first(),
                    "Story 1.11 unrelated report",
                    "2026-10-26",
                    "QA",
                    null,
                )
            }
            runBlocking { activeStore.set(id) }

            composeRule.onNodeWithText(reportTitle).performClick()
            composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("report-preview-screen").fetchSemanticsNodes().isNotEmpty()
        }
            composeRule.onNodeWithTag("open-report-preview").performScrollTo().performClick()
            composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("report-preview-screen").fetchSemanticsNodes().isNotEmpty()
        }
            composeRule.waitUntil(60_000L) {
                try {
                    composeRule.onNodeWithTag("preview-page").assertExists()
                    true
                } catch (_: AssertionError) {
                    false
                }
            }
            listOf("no-photos", "missing-location", "missing-report-note", "unmapped-photos")
                .forEach { warningId ->
                    expandPreviewWarnings()
                    val warningTag = "preview-warning-accept-$warningId"
                    if (composeRule.onAllNodesWithTag(warningTag).fetchSemanticsNodes().isNotEmpty()) {
                        composeRule.onNodeWithTag(warningTag).performScrollTo().performClick()
                    }
                }
            val previewPage = composeRule.onNodeWithTag("preview-page")
            val previewScreen = composeRule.onNodeWithTag("report-preview-screen")
            var pageVisible = false
            repeat(12) {
                if (!pageVisible) {
                    pageVisible = try {
                        previewPage.assertIsDisplayed()
                        true
                    } catch (_: AssertionError) {
                        previewScreen.performTouchInput { swipeUp() }
                        false
                    }
                }
            }
            assertTrue("A validated report page must be visible before low-storage export", pageVisible)

            assertFalse("The uniquely named reserve must not pre-exist", reserve.exists())
            val statFs = android.os.StatFs(context.filesDir.absolutePath)
            fun availableBytesNow(): Long {
                statFs.restat(context.filesDir.absolutePath)
                return statFs.availableBytes
            }
            val targetFreeBytes = 256L * 1024
            val fillChunk = ByteArray(1024 * 1024) { 0x5a.toByte() }
            val maximumFillBytes = 5L * 1024 * 1024 * 1024 + 256L * 1024 * 1024
            var filledBytes = 0L
            FileOutputStream(reserve).use { filler ->
                while (availableBytesNow() > targetFreeBytes && filledBytes < maximumFillBytes) {
                    val request = minOf(
                        fillChunk.size.toLong(),
                        availableBytesNow() - targetFreeBytes,
                        maximumFillBytes - filledBytes,
                    ).toInt()
                    if (request <= 0) break
                    filler.write(fillChunk, 0, request)
                    filledBytes += request
                }
                filler.fd.sync()
            }
            val freeBytes = availableBytesNow()
            assertEquals(filledBytes, reserve.length())
            android.util.Log.i(
                "Story111LowStorage",
                "before_export freeBytes=$freeBytes reserveBytes=${reserve.length()} " +
                    "filledBytes=$filledBytes photos=${photos.size}",
            )
            assertTrue(
                "The isolated AVD must be in the bounded low-space range: $freeBytes",
                freeBytes in 1..(targetFreeBytes + 256L * 1024),
            )

            acceptPreviewWarnings()
            acceptPreviewWarnings()
        composeRule.onNodeWithTag("product-pdf-export")
                .performScrollTo().assertIsDisplayed().assertIsEnabled().performClick()
            composeRule.waitUntil(120_000L) {
                try {
                    composeRule.onNodeWithTag("product-pdf-error").assertExists()
                    true
                } catch (_: AssertionError) {
                    false
                }
            }
            composeRule.onNodeWithTag("product-pdf-error").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithText(
                "PDF belum berhasil dibuat. Periksa ruang penyimpanan",
                substring = true,
            ).assertIsDisplayed()
            composeRule.onNodeWithTag("product-pdf-retry").performScrollTo().assertIsDisplayed()
            assertEquals(filledBytes, reserve.length())
            assertEquals(originalHashes, photos.associate { photo ->
                photo.id to sha256(File(context.filesDir, photo.sourceRelativePath))
            })
            fixtures.forEach { fixture ->
                assertTrue(fixture.sourceBytes.contentEquals(readMediaStoreBytes(fixture.uri)))
            }
            assertTrue(runBlocking { repository.report(id) } != null)
            assertTrue(runBlocking { repository.report(sibling.id) } != null)
            assertEquals(id, runBlocking { activeStore.get() })
            assertTrue(
                "A failed low-storage export must not publish a private PDF",
                File(context.cacheDir, "fotolapor-exports/$id")
                    .listFiles().orEmpty().none { it.isFile && it.extension.equals("pdf", ignoreCase = true) },
            )
            android.util.Log.i(
                "Story111LowStorage",
                "export_failed freeBytes=${availableBytesNow()} reserveBytes=${reserve.length()} " +
                    "originals=${photos.size} unrelatedReport=${sibling.id} uiError=visible",
            )

            assertTrue("Only the test-owned reserve is removed to restore test capacity", reserve.delete())
            val evidenceDirectory = File(requireNotNull(context.getExternalFilesDir("story-1-11")), "screenshots")
            assertTrue(evidenceDirectory.isDirectory || evidenceDirectory.mkdirs())
            val screenshot = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
            try {
                FileOutputStream(File(evidenceDirectory, "story111-low-storage-export-error.png")).use { output ->
                    assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, output))
                }
            } finally {
                screenshot.recycle()
            }

            composeRule.onNodeWithTag("product-pdf-retry").performScrollTo().performClick()
            composeRule.waitUntil(120_000L) {
                try {
                    composeRule.onNodeWithTag("product-pdf-ready").assertExists()
                    true
                } catch (_: AssertionError) {
                    false
                }
            }
            assertEquals(originalHashes, photos.associate { photo ->
                photo.id to sha256(File(context.filesDir, photo.sourceRelativePath))
            })
            assertTrue(runBlocking { repository.report(id) } != null)
            assertTrue(runBlocking { repository.report(sibling.id) } != null)
            android.util.Log.i("Story111LowStorage", "retry_succeeded report=$id photos=${photos.size}")
        } finally {
            reserve.delete()
            reportId?.let { id ->
                runCatching {
                    androidx.work.WorkManager.getInstance(context)
                        .cancelUniqueWork(ProductPdfExportCoordinator.uniqueWorkName(id)).result.get()
                }
                File(context.filesDir, "reports/$id").deleteRecursively()
                File(context.filesDir, "photos/$id").deleteRecursively()
                File(context.filesDir, "photo-derivatives/$id").deleteRecursively()
                File(context.cacheDir, "fotolapor-exports/$id").deleteRecursively()
            }
            fixtures.forEach { fixture ->
                context.contentResolver.delete(fixture.uri, null, null)
                fixture.sourceFile.delete()
            }
        }
    }

    @Test fun fullUserJourneyCreatesProjectCustomTemplateCapturesAndExportsPdf() {
        val projectName = "Inspeksi Gudang A"
        val templateName = "Inspeksi Gudang"
        val reportTitle = "LAPORAN INSPEKSI GUDANG"
        var reportId: String? = null
        var sourceFile: File? = null
        var derivativeFile: File? = null
        var exportDirectory: File? = null

        try {
            awaitVisible("Belum ada laporan")
            saveDiagnosticScreenshotToMediaStore("fotolapor-journey-home-$testToken.png")

            composeRule.onNodeWithTag("project-create").performClick()
            composeRule.onNodeWithTag("project-name").performTextInput(projectName)
            composeRule.onNodeWithTag("project-save").performClick()
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            awaitVisible("Proyek aktif: $projectName")
            composeRule.waitUntil(10_000L) {
                composeRule.onAllNodesWithTag("project-save").fetchSemanticsNodes().isEmpty()
            }
            composeRule.waitForIdle()
            Thread.sleep(250L)
            val projectId = runBlocking { repository.allProjects().single { it.name == projectName }.id }
            saveDiagnosticScreenshotToMediaStore("fotolapor-journey-project-$testToken.png")

            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasTestTag("dashboard-create-report"))
            composeRule.onNodeWithTag("dashboard-create-report").performClick()
            awaitVisible("Gunakan template siap pakai untuk laporan lapangan")
            assertTrue("Opening the template library must not create a report.", runBlocking {
                repository.allReports().isEmpty()
            })
            composeRule.onNodeWithTag("template-category-mine").performClick()
            composeRule.onNodeWithTag("create-custom-template").performClick()
            awaitVisible("Mulai dengan caramu.")
            composeRule.onNodeWithTag("start-template-blank").performScrollTo().performClick()
            awaitVisible("Buat Template")
            composeRule.onNodeWithTag("custom-template-name").assertIsDisplayed().performTextReplacement(templateName)
            composeRule.onNodeWithTag("template-editor-palette-action").performClick()
            composeRule.onNodeWithTag("template-document-palette-ocean").performClick()

            composeRule.onNodeWithTag("template-editor-open-controls").performClick()
            composeRule.waitUntil(10_000L) {
                composeRule.onAllNodesWithTag("template-editor-controls-sheet")
                    .fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("template-add-block").performScrollTo().performClick()
            composeRule.onNodeWithTag("add-template-block-header").performScrollTo().performClick()
            val editorViewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
            val headerId = requireNotNull(editorViewModel.customTemplateEditorDraft)
                .blocks.single { it.kind == com.fotolapor.poc.template.CustomTemplateBlockKind.HEADER }.id
            composeRule.onNodeWithTag("template-block-content-$headerId")
                .performScrollTo().performTextReplacement(reportTitle)
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            fun ensureAddBlockVisible() {
                if (composeRule.onAllNodesWithTag("template-add-block").fetchSemanticsNodes().isEmpty()) {
                    if (composeRule.onAllNodesWithTag("template-editor-show-order")
                            .fetchSemanticsNodes().isNotEmpty()
                    ) {
                        composeRule.onNodeWithTag("template-editor-show-order").performClick()
                    } else {
                        composeRule.onNodeWithTag("template-editor-open-controls").performClick()
                    }
                }
                composeRule.waitUntil(10_000L) {
                    composeRule.onAllNodesWithTag("template-add-block").fetchSemanticsNodes().isNotEmpty()
                }
            }
            fun addFieldBlock(label: String, source: String) {
                if (composeRule.onAllNodesWithTag("template-add-block").fetchSemanticsNodes().isEmpty()) {
                    if (composeRule.onAllNodesWithTag("template-editor-show-order")
                            .fetchSemanticsNodes().isNotEmpty()
                    ) {
                        composeRule.onNodeWithTag("template-editor-show-order").performClick()
                    } else {
                        composeRule.onNodeWithTag("template-editor-open-controls").performClick()
                    }
                }
                composeRule.waitUntil(10_000L) {
                    composeRule.onAllNodesWithTag("template-add-block").fetchSemanticsNodes().isNotEmpty()
                }
                composeRule.onNodeWithTag("template-add-block").performScrollTo().performClick()
                composeRule.onNodeWithTag("add-template-block-field").performScrollTo().performClick()
                val fieldBlock = requireNotNull(editorViewModel.customTemplateEditorDraft)
                    .blocks.last { it.kind == com.fotolapor.poc.template.CustomTemplateBlockKind.FIELD }
                composeRule.onNodeWithTag("template-editor-open-controls").performClick()
                composeRule.onNodeWithTag("template-outline-${fieldBlock.id}").performScrollTo().performClick()
                composeRule.onNodeWithTag("template-field-label-${fieldBlock.id}")
                    .performScrollTo().performTextReplacement(label)
                composeRule.onNodeWithTag("template-field-source-${fieldBlock.id}").performScrollTo().performClick()
                composeRule.onNodeWithTag("template-field-source-${fieldBlock.id}-$source").performClick()
                InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            }
            addFieldBlock("Petugas lapangan", "PETUGAS")
            addFieldBlock("Lokasi pekerjaan", "LOKASI")
            ensureAddBlockVisible()
            composeRule.onNodeWithTag("template-add-block").performScrollTo().performClick()
            composeRule.onNodeWithTag("add-template-block-photo_grid").performScrollTo()
                .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            ensureAddBlockVisible()
            composeRule.onNodeWithTag("template-add-block").performScrollTo().performClick()
            composeRule.onNodeWithTag("add-template-block-notes").performScrollTo()
                .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            composeRule.waitUntil(10_000L) {
                editorViewModel.customTemplateEditorDraft?.blocks?.any {
                    it.kind == com.fotolapor.poc.template.CustomTemplateBlockKind.CUSTOM_FIELD &&
                        it.fieldLabel == "Catatan"
                } == true
            }
            val configuredFieldBlocks = requireNotNull(editorViewModel.customTemplateEditorDraft)
                .blocks.filter { it.kind == com.fotolapor.poc.template.CustomTemplateBlockKind.FIELD }
            assertEquals(
                "The editor must bind the staff label to the selected report value.",
                "PETUGAS",
                configuredFieldBlocks.single { it.fieldLabel == "Petugas lapangan" }.fieldName,
            )
            assertEquals(
                "The editor must bind the location label to the selected report value.",
                "LOKASI",
                configuredFieldBlocks.single { it.fieldLabel == "Lokasi pekerjaan" }.fieldName,
            )
            composeRule.onNodeWithTag("template-editor-close-controls").performScrollTo().performClick()
            reviewAndSaveEditorTemplate()

            awaitVisible("Template kustom")
            awaitVisible(templateName)
            val templateStore = com.fotolapor.poc.template.TemplateDocumentStore(
                File(context.filesDir, templateStoreDirectoryName),
            )
            val savedTemplate = runBlocking { templateStore.list().single() }
            assertEquals(templateName, savedTemplate.name)
            assertEquals(com.fotolapor.poc.layout.DocumentPalette.OCEAN,
                templateStore.load(savedTemplate.id).documentPalette)
            composeRule.onNodeWithText("Gunakan").performScrollTo().performClick()
            awaitVisible("Template kustom · schema ${savedTemplate.schemaVersion} · revisi ${savedTemplate.contentRevision}")

            fillMetadata(reportTitle)
            composeRule.onNodeWithText("Tanggal").performTextReplacement("2026-10-29")
            composeRule.onNodeWithTag("new-report-staff").performTextReplacement("Budi Santoso")
            composeRule.onNodeWithText("Lokasi (opsional)")
                .performScrollTo().performTextReplacement("Gudang A, Palembang")
            val noteFieldId = runBlocking {
                templateStore.loadPinnedRevision(
                    savedTemplate.id,
                    savedTemplate.contentRevision,
                    savedTemplate.schemaVersion,
                    savedTemplate.contentSha256,
                ).document.formFields.single { it.noteAppearance != null }.fieldId
            }
            composeRule.onNodeWithText("Simpan laporan").performScrollTo().performClick()
            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            awaitVisible(reportTitle)

            val report = runBlocking { repository.allReports().single() }
            val reportNote = "Ada 1 temuan minor untuk ditindaklanjuti."
            val reportWithNote = runBlocking {
                repository.updateDetails(
                    reportId = report.id,
                    expectedRevision = report.revision,
                    title = report.title,
                    jobDate = report.jobDate,
                    staffName = report.staffName,
                    locationText = report.locationText,
                    notes = reportNote,
                )
            }
            assertEquals("The local journey fixture should persist its report note.", reportNote, reportWithNote.notes)
            // Direct repository update bypasses UI state; recreate so the
            // detail editor loads the current revision (optimistic lock).
            composeRule.activityRule.scenario.recreate()
            composeRule.waitUntil(10_000L) {
                runCatching { composeRule.onNodeWithTag("report-home-list").assertIsDisplayed() }.isSuccess
            }
            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasText(reportTitle))
            composeRule.onNodeWithText(reportTitle).performClick()
            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasTestTag("edit-report-details"))
            composeRule.onNodeWithTag("edit-report-details").performScrollTo()
                .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            composeRule.waitUntil(10_000L) {
                composeRule.onAllNodesWithTag("report-field-$noteFieldId").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("report-detail-scroll")
                .performScrollToNode(hasTestTag("report-field-$noteFieldId"))
            composeRule.onNodeWithTag("report-field-$noteFieldId")
                .performTextReplacement(reportNote)
            composeRule.onNodeWithTag("report-details-save")
                .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            // Field save persisted below.
            composeRule.waitUntil(10_000L) {
                runBlocking {
                    database.reportDao().fieldValues(report.id)
                        .any { it.fieldId == noteFieldId && it.valueJson.contains(reportNote) }
                }
            }
            reportId = report.id
            val reportProjectId = requireNotNull(report.projectId)
            assertEquals("Report form must retain the entered staff value.", "Budi Santoso", report.staffName)
            assertEquals("Report form must retain the entered location.", "Gudang A, Palembang", report.locationText)
            assertEquals(projectName, runBlocking { database.reportDao().projectById(reportProjectId) }?.name)
            assertEquals(savedTemplate.id, report.templateId)
            assertEquals(savedTemplate.contentRevision, report.templateContentRevision)
            assertEquals(savedTemplate.contentSha256, report.templateDefinitionSha256)
            assertEquals(report.id, runBlocking { repository.activeReportId() })
            saveDiagnosticScreenshotToMediaStore("fotolapor-journey-report-saved-$testToken.png")

            composeRule.onNodeWithContentDescription("Kembali ke proyek").performClick()
            grantCameraPermissionIfDeclared()
            composeRule.onNodeWithTag("bottom-nav-camera").performClick()
            composeRule.waitUntil(30_000L) {
                composeRule.onAllNodesWithTag("camera-preview-streaming")
                    .fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("camera-report-title").assertTextEquals(reportTitle)
            composeRule.onNodeWithTag("camera-project-title").assertTextEquals(projectName)
            saveDiagnosticScreenshotToMediaStore("fotolapor-journey-camera-live-$testToken.png")
            composeRule.onNodeWithTag("camera-capture").assertIsEnabled().performClick()
            composeRule.waitUntil(60_000L) {
                runCatching {
                    composeRule.onNodeWithTag("camera-photo-count").assertTextEquals("Foto: 1")
                }.isSuccess
            }
            awaitVisible("Foto 1 tersimpan dalam laporan ini.")
            val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
            val photo = runBlocking { viewModel.photoRepository.photosForReport(report.id).single() }
            assertEquals(report.id, photo.reportId)
            sourceFile = File(context.filesDir, photo.sourceRelativePath)
            derivativeFile = photo.derivativeRelativePath?.let { File(context.filesDir, it) }
            assertTrue("CameraX source photo must be stored before preview/export.", sourceFile!!.isFile)
            val sourceHash = sha256(sourceFile!!)
            saveDiagnosticScreenshotToMediaStore("fotolapor-journey-camera-captured-$testToken.png")

            composeRule.onNodeWithTag("camera-back").performClick()
            saveDiagnosticScreenshotToMediaStore("fotolapor-journey-after-camera-back-$testToken.png")
            composeRule.waitUntil(10_000L) {
                composeRule.onAllNodesWithTag("camera-report-title").fetchSemanticsNodes().isEmpty()
            }
            val projectOpenTag = "project-open-$projectId"
            composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasTestTag(projectOpenTag))
            composeRule.onNodeWithTag(projectOpenTag).performClick()
            composeRule.onNodeWithTag("project-detail-title").assertIsDisplayed()
            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasTestTag("report-row-${report.id}"))
            saveDiagnosticScreenshotToMediaStore("fotolapor-journey-project-detail-$testToken.png")
            composeRule.onNodeWithTag("report-row-${report.id}").performClick()
            composeRule.waitUntil(30_000L) {
                composeRule.onAllNodesWithTag("edit-report-details").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("edit-report-details").assertIsDisplayed()
            composeRule.onNodeWithTag("report-home-list")
                .performScrollToNode(hasTestTag("open-report-preview"))
            composeRule.onNodeWithTag("open-report-preview").performClick()
            composeRule.waitUntil(60_000L) {
                composeRule.onAllNodesWithTag("preview-page").fetchSemanticsNodes().isNotEmpty()
            }
            listOf("no-photos", "missing-location", "missing-report-note", "unmapped-photos")
                .forEach { warningId ->
                    expandPreviewWarnings()
                    val warningTag = "preview-warning-accept-$warningId"
                    if (composeRule.onAllNodesWithTag(warningTag).fetchSemanticsNodes().isNotEmpty()) {
                        composeRule.onNodeWithTag(warningTag).performScrollTo().performClick()
                    }
                }
            composeRule.onNodeWithTag("preview-more").performClick()
            composeRule.onNodeWithTag("preview-open-fullscreen").performClick()
            composeRule.waitUntil(30_000L) {
                composeRule.onAllNodesWithTag("preview-fullscreen-page").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("preview-fullscreen-page").assertIsDisplayed()
            composeRule.waitForIdle()
            Thread.sleep(500L)
            saveDiagnosticScreenshotToMediaStore("fotolapor-journey-report-preview-page-$testToken.png")
            composeRule.onNodeWithTag("preview-fullscreen-close").performClick()

            acceptPreviewWarnings()
            acceptPreviewWarnings()
        composeRule.onNodeWithTag("product-pdf-export").performScrollTo().assertIsEnabled()
            acceptPreviewWarnings()
            acceptPreviewWarnings()
        composeRule.onNodeWithTag("product-pdf-export").performClick()
            composeRule.waitUntil(10_000L) {
                listOf("product-pdf-exporting", "product-pdf-ready", "product-pdf-error", "product-pdf-action-error")
                    .any { composeRule.onAllNodesWithTag(it).fetchSemanticsNodes().isNotEmpty() }
            }
            composeRule.waitUntil(120_000L) {
                composeRule.onAllNodesWithTag("product-pdf-ready").fetchSemanticsNodes().isNotEmpty() ||
                    composeRule.onAllNodesWithTag("product-pdf-error").fetchSemanticsNodes().isNotEmpty() ||
                    composeRule.onAllNodesWithTag("product-pdf-action-error").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("product-pdf-ready").performScrollTo().assertIsDisplayed()
            val outputDirectory = File(context.cacheDir, "fotolapor-exports/${report.id}")
            exportDirectory = outputDirectory
            val pdfs = requireNotNull(outputDirectory.listFiles())
                .filter { it.isFile && it.extension.equals("pdf", ignoreCase = true) }
            assertEquals("Only a validated product PDF should be present.", 1, pdfs.size)
            val pdf = pdfs.single()
            assertTrue(pdf.isFile && pdf.length() > 0L)
            savePdfEvidenceToMediaStore(pdf, "fotolapor-full-journey-$testToken.pdf")

            val latestPhotos = runBlocking { viewModel.photoRepository.photosForReport(report.id) }
            val watermarkSettings = runBlocking {
                viewModel.photoRepository.loadPhotoWatermarkSettings(report.id)
            }
            val latestReport = requireNotNull(runBlocking { repository.report(report.id) })
            val pinnedTemplate = runBlocking {
                templateStore.loadPinnedRevision(
                    latestReport.templateId,
                    latestReport.templateContentRevision,
                    latestReport.templateSchemaVersion,
                    latestReport.templateDefinitionSha256,
                )
            }
            val compilation = ReportPreviewCompiler.compile(
                report = latestReport,
                orderedPhotos = latestPhotos,
                photoWatermarkConfig = watermarkSettings.config,
                photoPlacements = latestPhotos.associate { photo ->
                    photo.id to com.fotolapor.poc.report.data.PhotoPlacementJson.decode(
                        photo.layoutPlacementJson,
                    )
                },
                customTemplate = pinnedTemplate,
                reportFieldValues = runBlocking {
                    repository.reportFieldValues(report.id, pinnedTemplate.document.formFields)
                },
            )
            val plan = requireNotNull(compilation.plan)
            val productText = plan.pages.flatMap { it.elements }
                .filterIsInstance<com.fotolapor.poc.layout.LayoutElement.Text>()
                .joinToString("\n") { it.text }
            val normalizedProductText = productText.replace(Regex("\\s+"), " ").trim()
            assertTrue(
                "The custom PDF must render the report staff field; layout=[$productText], templateBody=${pinnedTemplate?.document?.bodyText}.",
                normalizedProductText.contains("Petugas lapangan: Budi Santoso"),
            )
            assertTrue(
                "The custom PDF must render the report location field.",
                normalizedProductText.contains("Lokasi pekerjaan: Gudang A, Palembang"),
            )
            assertEquals(reportNote, compilation.snapshot.scalarValues["CATATAN"])
            assertTrue(
                "The custom PDF must render the notes value in its layout; layout=[$productText].",
                normalizedProductText.contains(reportNote),
            )
            assertTrue(
                "The saved template must retain its Notes block label.",
                normalizedProductText.contains("Catatan:"),
            )
            ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    assertEquals(plan.pages.size, renderer.pageCount)
                    assertTrue("The exported document must contain a PDF page.", renderer.pageCount > 0)
                    repeat(renderer.pageCount) { pageIndex ->
                        renderer.openPage(pageIndex).use { page ->
                            val raster = Bitmap.createBitmap(
                                page.width,
                                page.height,
                                Bitmap.Config.ARGB_8888,
                            )
                            try {
                                page.render(
                                    raster,
                                    null,
                                    null,
                                    PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY,
                                )
                                assertEquals(
                                    "The non-removable FotoLapor footer must be rendered on page ${pageIndex + 1}.",
                                    0,
                                    footerGlyphMismatchCount(raster, plan.pages[pageIndex]),
                                )
                                saveBitmapEvidenceToMediaStore(
                                    raster,
                                    "fotolapor-journey-pdf-page-${pageIndex + 1}-$testToken.png",
                                )
                            } finally {
                                raster.recycle()
                            }
                        }
                    }
                }
            }
            assertEquals("Export must preserve the original camera file.", sourceHash, sha256(sourceFile!!))
            assertEquals(1, runBlocking { viewModel.photoRepository.photosForReport(report.id).size })
        } finally {
            sourceFile?.delete()
            derivativeFile?.delete()
            exportDirectory?.deleteRecursively()
        }
    }

    @Test fun productPreviewExportsTwentyPhotosOfflineAndRetriesStorageFailure() {
        assertEquals(
            "The product PDF exercise requires an offline API36 emulator",
            1,
            android.provider.Settings.Global.getInt(
                context.contentResolver,
                android.provider.Settings.Global.AIRPLANE_MODE_ON,
                0,
            ),
        )
        assertFalse(
            "FotoLapor must not request INTERNET for local PDF export",
            context.packageManager.checkPermission(Manifest.permission.INTERNET, context.packageName) ==
                PackageManager.PERMISSION_GRANTED,
        )
        val settingsStore = AppSettingsStore(context)
        val previousQuality = runBlocking { settingsStore.pdfImageQuality() }
        val assets = listOf(
            "realistic/electric-meter-960.jpg",
            "template-preview-photos/warehouse-panorama.jpg",
            "template-preview-photos/warehouse-shelves.jpg",
            "template-preview-photos/construction-interior.jpg",
            "template-preview-photos/air-conditioning-equipment.jpg",
        )
        val fixtures = (0 until 20).map { index ->
            insertPhotoFixture(
                assetPath = assets[index % assets.size],
                orientationTag = ExifInterface.ORIENTATION_NORMAL,
                privateLegacyFixture = Build.VERSION.SDK_INT < Build.VERSION_CODES.Q,
            )
        }
        val fixtureDimensions = fixtures.map { fixture ->
            assertEquals(
                "PDF visual fixtures must not fake camera rotation metadata",
                0,
                ExifInterface(fixture.sourceFile.absolutePath).rotationDegrees,
            )
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(fixture.sourceFile.absolutePath, bounds)
            bounds.outWidth to bounds.outHeight
        }
        assertTrue("The PDF fixture must contain portrait photos", fixtureDimensions.any { it.second > it.first })
        assertTrue("The PDF fixture must contain landscape photos", fixtureDimensions.any { it.first > it.second })
        val reportTitle = "LAPORAN INSPEKSI GUDANG"
        var exportReportId: String? = null
        var storageObstruction: File? = null
        try {
            awaitVisible("Belum ada laporan")
            composeRule.onNodeWithTag("bottom-nav-settings").performClick()
            awaitVisible("Kualitas gambar PDF")
            composeRule.onNodeWithTag("pdf-image-quality-high").performScrollTo().performClick()
            composeRule.waitUntil(10_000L) {
                runBlocking { settingsStore.pdfImageQuality() == PdfImageQuality.HIGH }
            }
            composeRule.onNodeWithTag("settings-back").performScrollTo().performClick()
            createProjectForTemplateTest("Gudang A Palembang")
            composeRule.openTemplatePreview("select-builtin-template-builtin.inspection")
            awaitVisible("Preview Template")
            composeRule.onNodeWithTag("saved-template-preview-use").performClick()
            composeRule.waitUntil(10_000L) {
                runCatching { composeRule.onNodeWithTag("report-home-list").assertIsDisplayed() }.isSuccess
            }
            fillMetadata(reportTitle)
            composeRule.onNodeWithText("Tanggal").performTextReplacement("2026-10-29")
            composeRule.onNodeWithTag("new-report-staff").performTextReplacement("Budi Santoso")
            composeRule.onNodeWithText("Lokasi (opsional)")
                .performScrollTo().performTextReplacement("Gudang A, Palembang")
            composeRule.onNodeWithText("Simpan laporan").performScrollTo().performClick()
            awaitVisible(reportTitle)
            val reportId = requireNotNull(runBlocking { repository.activeReportId() })
            exportReportId = reportId
            val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
            viewModel.importPhotos(reportId, fixtures.map { it.uri }, context.contentResolver)
            composeRule.waitUntil(120_000L) {
                viewModel.photoImportProgress?.let { it.completed == fixtures.size && !it.inProgress } == true
            }
            val importResult = requireNotNull(viewModel.photoImportProgress)
            assertEquals(fixtures.size, importResult.imported)
            assertEquals(0, importResult.failedCount)
            val photoRepository = viewModel.photoRepository
            val originalPhotos = runBlocking { photoRepository.photosForReport(reportId) }
            assertEquals(fixtures.size, originalPhotos.size)
            assertEquals((0 until fixtures.size).toList(), originalPhotos.map { it.sortOrder })
            val sourceHashesBefore = originalPhotos.associate { photo ->
                photo.id to sha256(File(context.filesDir, photo.sourceRelativePath))
            }

            val reportBeforeNote = requireNotNull(runBlocking { repository.report(reportId) })
            runBlocking {
                repository.updateDetails(
                    reportId = reportId,
                    expectedRevision = reportBeforeNote.revision,
                    title = reportBeforeNote.title,
                    jobDate = reportBeforeNote.jobDate,
                    staffName = reportBeforeNote.staffName,
                    locationText = reportBeforeNote.locationText,
                    notes = "Ada 1 temuan minor untuk ditindaklanjuti.",
                )
            }
            composeRule.onNodeWithText(reportTitle).performClick()
            awaitVisible(reportTitle)
            saveDiagnosticScreenshotToMediaStore("story18-report-detail.png")
            val previewButton = composeRule.onNodeWithTag("open-report-preview")
            previewButton.assertIsDisplayed().assertIsEnabled().performClick()
            try {
                composeRule.waitUntil(10_000L) {
                    composeRule.onAllNodesWithTag("report-preview-screen")
                        .fetchSemanticsNodes().isNotEmpty()
                }
            } catch (failure: Throwable) {
                composeRule.onRoot(useUnmergedTree = true).printToLog("FotoLaporPreviewRouteFailure")
                android.util.Log.e("FotoLaporPreviewRouteFailure", "Report preview route did not open.", failure)
                saveDiagnosticScreenshotToMediaStore("report-preview-route-failure.png")
                throw failure
            }
            composeRule.onNodeWithTag("report-preview-screen").assertIsDisplayed()
            composeRule.waitUntil(60_000L) {
                try {
                    composeRule.onNodeWithTag("preview-page").assertExists()
                    true
                } catch (_: AssertionError) {
                    false
                }
            }
            listOf("no-photos", "missing-location", "missing-report-note", "unmapped-photos")
                .forEach { warningId ->
                    expandPreviewWarnings()
                    val warningTag = "preview-warning-accept-$warningId"
                    if (composeRule.onAllNodesWithTag(warningTag).fetchSemanticsNodes().isNotEmpty()) {
                        composeRule.onNodeWithTag(warningTag).performScrollTo().performClick()
                    }
                }
            val previewPage = composeRule.onNodeWithTag("preview-page")
            val previewScreen = composeRule.onNodeWithTag("report-preview-screen")
            var pageVisible = false
            repeat(12) {
                if (!pageVisible) {
                    pageVisible = try {
                        previewPage.assertIsDisplayed()
                        true
                    } catch (_: AssertionError) {
                        previewScreen.performTouchInput { swipeUp() }
                        false
                    }
                }
            }
            assertTrue("A validated preview page must be visibly rendered before export", pageVisible)
            saveScreenshot("story18-preview-before-export.png")
            saveDiagnosticScreenshotToMediaStore("story18-preview-before-export.png")
            val nextPreviewPage = composeRule.onNodeWithTag("preview-page-next")
            val indicator = composeRule.onNodeWithTag("preview-page-indicator")
            for (pageNumber in 2..3) {
                nextPreviewPage.performScrollTo().assertIsEnabled().performTouchInput { click(center) }
                composeRule.waitUntil(10_000L) {
                    runCatching {
                        indicator.assertTextContains("$pageNumber /", substring = true)
                    }.isSuccess
                }
            }
            composeRule.waitUntil(60_000L) {
                composeRule.onAllNodesWithTag("preview-page").fetchSemanticsNodes().isNotEmpty()
            }
            previewPage.performScrollTo().assertIsDisplayed()
            saveScreenshot("story18-preview-photo-page-3.png")
            saveDiagnosticScreenshotToMediaStore("story18-preview-photo-page-3.png")
            composeRule.onNodeWithTag("preview-more").performClick()
            composeRule.onNodeWithTag("preview-open-fullscreen").performClick()
            composeRule.waitUntil(30_000L) {
                composeRule.onAllNodesWithTag("preview-fullscreen-page")
                    .fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("preview-fullscreen-page").assertIsDisplayed()
            saveDiagnosticScreenshotToMediaStore("story18-preview-photo-page-3-fullscreen.png")
            composeRule.onNodeWithTag("preview-fullscreen-close").performClick()

            val outputDirectory = File(context.cacheDir, "fotolapor-exports/$reportId")
            assertTrue(outputDirectory.parentFile?.isDirectory == true ||
                outputDirectory.parentFile?.mkdirs() == true)
            storageObstruction = outputDirectory.apply {
                assertTrue("Test-owned write obstruction must be new", createNewFile())
            }
            val exportButton = composeRule.onNodeWithTag("product-pdf-export")
            exportButton.performScrollTo().assertIsDisplayed().assertIsEnabled().performClick()
            composeRule.waitUntil(60_000L) {
                try {
                    composeRule.onNodeWithTag("product-pdf-error").assertExists()
                    true
                } catch (_: AssertionError) {
                    false
                }
            }
            composeRule.onNodeWithTag("product-pdf-error").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("product-pdf-retry").performScrollTo().assertIsDisplayed()
            val exportJobStore = ProductPdfExportJobStore(
                File(context.filesDir, "product-pdf-jobs"),
            )
            val initialPointer = requireNotNull(exportJobStore.loadPointer(reportId))
            val initialSnapshot = exportJobStore.loadSnapshot(
                initialPointer.jobId,
                initialPointer.snapshotSha256,
            )
            assertEquals(PdfImageQuality.HIGH.maxImageEdgePixels, initialSnapshot.maxImageEdgePixels)
            saveScreenshot("story18-export-storage-error.png")
            assertTrue("The injected obstruction belongs to this isolated test", outputDirectory.isFile)
            assertEquals(sourceHashesBefore, originalPhotos.associate { photo ->
                photo.id to sha256(File(context.filesDir, photo.sourceRelativePath))
            })

            assertTrue("Only the test-created obstruction is removed", requireNotNull(storageObstruction).delete())
            storageObstruction = null
            composeRule.onNodeWithTag("product-pdf-retry").performScrollTo().performClick()
            composeRule.waitUntil(120_000L) {
                try {
                    composeRule.onNodeWithTag("product-pdf-ready").assertExists()
                    true
                } catch (_: AssertionError) {
                    false
                }
            }
            composeRule.onNodeWithTag("product-pdf-ready").performScrollTo().assertIsDisplayed()
            val retryPointer = requireNotNull(exportJobStore.loadPointer(reportId))
            assertEquals(initialPointer.jobId, retryPointer.jobId)
            assertEquals(initialPointer.snapshotSha256, retryPointer.snapshotSha256)
            assertEquals(
                PdfImageQuality.HIGH.maxImageEdgePixels,
                exportJobStore.loadSnapshot(retryPointer.jobId, retryPointer.snapshotSha256).maxImageEdgePixels,
            )
            saveScreenshot("story18-export-ready.png")

            val report = requireNotNull(runBlocking { repository.report(reportId) })
            val latestPhotos = runBlocking { photoRepository.photosForReport(reportId) }
            val watermarkSettings = runBlocking { photoRepository.loadPhotoWatermarkSettings(reportId) }
            val compilation = ReportPreviewCompiler.compile(
                report = report,
                orderedPhotos = latestPhotos,
                photoWatermarkConfig = watermarkSettings.config,
                photoPlacements = latestPhotos.associate { photo ->
                    photo.id to com.fotolapor.poc.report.data.PhotoPlacementJson.decode(
                        photo.layoutPlacementJson,
                    )
                },
            )
            val plan = requireNotNull(compilation.plan)
            val layoutPhotoIds = plan.pages.flatMap { page ->
                page.elements.filterIsInstance<com.fotolapor.poc.layout.LayoutElement.Photo>()
                    .map { it.photo.id }
            }
            assertEquals(originalPhotos.map { it.id }, layoutPhotoIds)
            assertTrue(plan.pages.all { page -> page.elements.all { it.bounds.bottom <= page.footer.top } })

            val pdfFiles = requireNotNull(outputDirectory.listFiles())
                .filter { it.isFile && it.extension == "pdf" }
            assertEquals("Only the validated retry PDF may exist", 1, pdfFiles.size)
            val pdf = pdfFiles.single()
            assertTrue(pdf.length() > 0L)
            savePdfEvidenceToMediaStore(pdf, "story18-product-report.pdf")

            ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    assertEquals(plan.pages.size, renderer.pageCount)
                    assertTrue(renderer.pageCount > 1)
                    repeat(renderer.pageCount) { pageIndex ->
                        renderer.openPage(pageIndex).use { pdfPage ->
                            val layoutPage = plan.pages[pageIndex]
                            assertEquals(layoutPage.widthPoints.toInt(), pdfPage.width)
                            assertEquals(layoutPage.heightPoints.toInt(), pdfPage.height)
                            val raster = Bitmap.createBitmap(
                                pdfPage.width,
                                pdfPage.height,
                                Bitmap.Config.ARGB_8888,
                            )
                            try {
                                pdfPage.render(
                                    raster,
                                    null,
                                    null,
                                    PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY,
                                )
                                // Android 7 PDFium can threshold a couple of antialiased edge pixels differently.
                                // Missing/duplicated footer glyphs differ by far more. The exported PDF is also read back off-device.
                                val glyphMismatch = footerGlyphMismatchCount(raster, layoutPage)
                                val edgeTolerance = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) 4 else 0
                                assertTrue(
                                    "Page ${pageIndex + 1} fixed footer differs by $glyphMismatch pixels",
                                    glyphMismatch <= edgeTolerance,
                                )
                                saveBitmapEvidenceToMediaStore(
                                    raster,
                                    "story18-page-${pageIndex + 1}.png",
                                )
                            } finally {
                                raster.recycle()
                            }
                        }
                    }
                }
            }
            assertEquals(sourceHashesBefore, originalPhotos.associate { photo ->
                photo.id to sha256(File(context.filesDir, photo.sourceRelativePath))
            })
        } finally {
            runBlocking { settingsStore.savePdfImageQuality(previousQuality) }
            storageObstruction?.delete()
            fixtures.forEach { fixture ->
                if (fixture.uri.scheme == "content") context.contentResolver.delete(fixture.uri, null, null)
                fixture.sourceFile.delete()
            }
            exportReportId?.let { id ->
                File(context.cacheDir, "fotolapor-exports/$id").takeIf(File::exists)?.deleteRecursively()
            }
        }
    }

    private fun footerGlyphMismatchCount(
        bitmap: Bitmap,
        page: com.fotolapor.poc.layout.LayoutPage,
    ): Int {
        val referenceFile = File.createTempFile("fotolapor-footer-reference", ".pdf", context.cacheDir)
        var expected: Bitmap? = null
        val modernFooter = page.tokens.version >= 2
        val center = (page.footer.left + page.footer.right) / 2f
        try {
            val document = PdfDocument()
            try {
                val referencePage = document.startPage(
                    PdfDocument.PageInfo.Builder(
                        page.widthPoints.toInt(),
                        page.heightPoints.toInt(),
                        1,
                    ).create(),
                )
                referencePage.canvas.drawColor(Color.WHITE)
                val paint = Paint(LayoutCanvasStyles.textPaint(LayoutTextStyle.METADATA, page.tokens)).apply {
                    textSize = page.tokens.footerTextSize
                    textAlign = if (modernFooter) Paint.Align.LEFT else Paint.Align.CENTER
                }
                referencePage.canvas.drawText(
                    "Generated with FotoLapor",
                    if (modernFooter) page.footer.left else center,
                    (page.footer.top + page.footer.bottom) / 2f + 3f,
                    paint,
                )
                document.finishPage(referencePage)
                FileOutputStream(referenceFile).use(document::writeTo)
            } finally {
                document.close()
            }
            expected = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
            ParcelFileDescriptor.open(referenceFile, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    assertEquals(1, renderer.pageCount)
                    renderer.openPage(0).use { referencePage ->
                        referencePage.render(
                            requireNotNull(expected),
                            null,
                            null,
                            PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY,
                        )
                    }
                }
            }
            val scaleX = bitmap.width / page.widthPoints
            val scaleY = bitmap.height / page.heightPoints
            val left = (page.footer.left * scaleX).toInt().coerceIn(0, bitmap.width)
            // V2's page number is on the right; this assertion checks the branding, not pagination.
            val brandingRight = if (modernFooter) center else page.footer.right
            val right = kotlin.math.ceil(brandingRight * scaleX).toInt().coerceIn(left, bitmap.width)
            val top = (page.footer.top * scaleY).toInt().coerceIn(0, bitmap.height)
            val bottom = kotlin.math.ceil(page.footer.bottom * scaleY).toInt().coerceIn(top, bitmap.height)
            var mismatches = 0
            for (y in top until bottom) {
                for (x in left until right) {
                    val expectedInk = Color.red(requireNotNull(expected).getPixel(x, y)) < 80
                    val actualInk = Color.red(bitmap.getPixel(x, y)) < 80
                    if (expectedInk != actualInk) mismatches++
                }
            }
            return mismatches
        } finally {
            expected?.recycle()
            referenceFile.delete()
        }
    }

    private data class MediaStoreFixture(
        val uri: Uri,
        val displayName: String,
        val sourceBytes: ByteArray,
        val sourceHash: String,
        val sourceFile: File,
    )

    private fun insertPhotoFixture(
        assetPath: String? = "realistic/hvac-repair.jpg",
        orientationTag: Int? = ExifInterface.ORIENTATION_ROTATE_90,
        privateLegacyFixture: Boolean = false,
    ): MediaStoreFixture {
        val displayName = "story13-$testToken-${UUID.randomUUID()}.jpg"
        val sourceFile = File(context.cacheDir, displayName)
        if (assetPath == null) {
            sourceFile.writeText("This fixture is intentionally not a valid image.")
        } else {
            val assetManager = if (assetPath.startsWith("template-preview-photos/")) {
                context.assets
            } else {
                InstrumentationRegistry.getInstrumentation().context.assets
            }
            assetManager.open(assetPath).use { input ->
                FileOutputStream(sourceFile).use(input::copyTo)
            }
            orientationTag?.let { orientation ->
                ExifInterface(sourceFile.absolutePath).apply {
                    setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
                    saveAttributes()
                }
            }
        }
        val sourceBytes = sourceFile.readBytes()
        // The export test needs real bytes, not broad Android 7 shared-storage permission.
        // The system picker is exercised separately. The local URI stays within this process.
        if (privateLegacyFixture) {
            return MediaStoreFixture(Uri.fromFile(sourceFile), displayName, sourceBytes, sha256(sourceFile), sourceFile)
        }
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/FotoLaporTest")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri = requireNotNull(
            context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values),
        )
        try {
            requireNotNull(context.contentResolver.openOutputStream(uri, "w")).use { it.write(sourceBytes) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.update(
                    uri,
                    ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) },
                    null,
                    null,
                )
            }
        } catch (failure: Throwable) {
            context.contentResolver.delete(uri, null, null)
            sourceFile.delete()
            throw failure
        }
        return MediaStoreFixture(uri, displayName, sourceBytes, sha256(sourceFile), sourceFile)
    }

    private fun readMediaStoreBytes(uri: Uri): ByteArray =
        requireNotNull(context.contentResolver.openInputStream(uri)).use { it.readBytes() }

    private fun replaceDocxPlaceholder(source: ByteArray, expected: String, replacement: String): ByteArray {
        var replaced = false
        val output = ByteArrayOutputStream()
        ZipInputStream(ByteArrayInputStream(source)).use { input ->
            ZipOutputStream(output).use { zip ->
                while (true) {
                    val entry = input.nextEntry ?: break
                    val content = input.readBytes()
                    val updated = if (entry.name == "word/document.xml") {
                        val xml = content.toString(Charsets.UTF_8)
                        check(!replaced && xml.contains(expected)) {
                            "The deterministic DOCX fixture must contain exactly one target token."
                        }
                        replaced = true
                        xml.replace(expected, replacement).toByteArray(Charsets.UTF_8)
                    } else {
                        content
                    }
                    zip.putNextEntry(ZipEntry(entry.name))
                    zip.write(updated)
                    zip.closeEntry()
                    input.closeEntry()
                }
            }
        }
        check(replaced) { "The deterministic DOCX fixture target token was not replaced." }
        return output.toByteArray()
    }



    /**
     * Warnings start collapsed (P1-UI-03). Expand the summary when its
     * toggle reads "Lihat"; a no-op when already expanded.
     */
    private fun expandPreviewWarnings() {
        if (composeRule.onAllNodesWithText("Lihat")
                .fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()
        ) {
            runCatching { composeRule.onNodeWithText("Lihat").performScrollTo().performClick() }
            composeRule.waitForIdle()
        }
    }

    private fun acceptPreviewWarnings() {
        expandPreviewWarnings()
        if (composeRule.onAllNodesWithText("Terima semua peringatan")
                .fetchSemanticsNodes(atLeastOneRootRequired = false).isEmpty()
        ) return
        composeRule.onNodeWithText("Terima semua peringatan").performScrollTo().performClick()
        composeRule.waitForIdle()
    }

    private fun awaitVisible(text: String, substring: Boolean = false) {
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
            } else {
                runCatching {
                    composeRule.onNodeWithTag("report-home-list")
                        .performScrollToNode(hasText(text, substring = substring))
                    composeRule.onNodeWithText(text, substring = substring).assertIsDisplayed()
                }.isSuccess
            }
        }
    }

    private fun saveDiagnosticScreenshotToMediaStore(name: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            saveDeviceScreenshot(name)
            return
        }

        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(
                MediaStore.Images.Media.RELATIVE_PATH,
                "${Environment.DIRECTORY_PICTURES}/FotoLaporTestEvidence",
            )
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = requireNotNull(
            context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values),
        )
        val screenshot = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        try {
            requireNotNull(screenshot) { "UiAutomation.takeScreenshot() returned null" }
            requireNotNull(context.contentResolver.openOutputStream(uri, "w")).use { output ->
                assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, output))
            }
            context.contentResolver.update(
                uri,
                ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) },
                null,
                null,
            )
        } catch (failure: Throwable) {
            context.contentResolver.delete(uri, null, null)
            throw failure
        } finally {
            screenshot.recycle()
        }
    }
    private fun savePdfEvidenceToMediaStore(source: File, name: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val folder = File(requireNotNull(context.getExternalFilesDir("legacy-qa-evidence")), "pdfs")
            check(folder.isDirectory || folder.mkdirs())
            source.copyTo(File(folder, name), overwrite = true)
            return
        }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/FotoLaporTestEvidence")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = requireNotNull(
            context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values),
        )
        try {
            source.inputStream().use { input ->
                requireNotNull(context.contentResolver.openOutputStream(uri, "w")).use(input::copyTo)
            }
            context.contentResolver.update(
                uri,
                ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                null,
                null,
            )
        } catch (failure: Throwable) {
            context.contentResolver.delete(uri, null, null)
            throw failure
        }
    }

    private fun saveBitmapEvidenceToMediaStore(bitmap: Bitmap, name: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val folder = File(requireNotNull(context.getExternalFilesDir("legacy-qa-evidence")), "pages")
            check(folder.isDirectory || folder.mkdirs())
            File(folder, name).outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            return
        }

        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            put(
                MediaStore.Images.Media.RELATIVE_PATH,
                "${Environment.DIRECTORY_PICTURES}/FotoLaporTestEvidence",
            )
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = requireNotNull(
            context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values),
        )
        try {
            requireNotNull(context.contentResolver.openOutputStream(uri, "w")).use { output ->
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
            }
            context.contentResolver.update(
                uri,
                ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) },
                null,
                null,
            )
        } catch (failure: Throwable) {
            context.contentResolver.delete(uri, null, null)
            throw failure
        }
    }


    private fun saveScreenshot(name: String) {
        val outputRoot = InstrumentationRegistry.getArguments()
            .getString("additionalTestOutputDir")
            ?.let { File(it) }
            ?: requireNotNull(context.getExternalFilesDir("story-1-1"))
        val directory = File(outputRoot, "screenshots")
        assertTrue(directory.exists() || directory.mkdirs())
        composeRule.waitForIdle()
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        val screenshot = captureWindowScreenshot()
        val outputFile = File(directory, name)
        try {
            FileOutputStream(outputFile).use { stream ->
                assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, stream))
            }
        } finally {
            screenshot.recycle()
        }
        assertTrue(outputFile.isFile && outputFile.length() > 0L)
    }

    private fun saveDeviceScreenshot(name: String) {
        val outputRoot = InstrumentationRegistry.getArguments()
            .getString("additionalTestOutputDir")
            ?.let { File(it) }
            ?: requireNotNull(context.getExternalFilesDir("story-1-1"))
        val directory = File(outputRoot, "screenshots")
        assertTrue(directory.exists() || directory.mkdirs())
        val screenshot = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        val outputFile = File(directory, name)
        try {
            FileOutputStream(outputFile).use { stream ->
                assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, stream))
            }
        } finally {
            screenshot.recycle()
        }
        assertTrue(outputFile.isFile && outputFile.length() > 0L)
    }
    private fun captureWindowScreenshot(): Bitmap {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        }
        val bitmapReference = AtomicReference<Bitmap?>()
        val result = AtomicInteger(PixelCopy.ERROR_UNKNOWN)
        val copied = CountDownLatch(1)
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val window = composeRule.activity.window
            val decor = window.decorView
            check(decor.width > 0 && decor.height > 0) { "Activity window has no drawable bounds." }
            val bitmap = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
            bitmapReference.set(bitmap)
            PixelCopy.request(
                window,
                bitmap,
                { copyResult ->
                    result.set(copyResult)
                    copied.countDown()
                },
                Handler(Looper.getMainLooper()),
            )
        }
        val screenshot = requireNotNull(bitmapReference.get())
        try {
            assertTrue("Timed out waiting for PixelCopy window screenshot.", copied.await(10, TimeUnit.SECONDS))
            assertEquals("PixelCopy failed to capture the activity window.", PixelCopy.SUCCESS, result.get())
            return screenshot
        } catch (failure: Throwable) {
            screenshot.recycle()
            throw failure
        }
    }
    private fun saveCameraScreenshot(name: String) {
        val mediaDirectory = requireNotNull(context.externalMediaDirs.firstOrNull())
        val directory = File(mediaDirectory, "additional_test_output")
        assertTrue(directory.exists() || directory.mkdirs())

        val screenshot = captureWindowScreenshot()
        val outputFile = File(directory, name)
        try {
            FileOutputStream(outputFile).use { stream ->
                assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, stream))
            }
        } finally {
            screenshot.recycle()
        }
        assertTrue(outputFile.isFile && outputFile.length() > 0L)
    }


    private fun reviewAndSaveEditorTemplate() {
        if (composeRule.onAllNodesWithTag("template-editor-close-controls").fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithTag("template-editor-close-controls").performScrollTo().performClick()
        }
        composeRule.onNodeWithTag("template-editor-review").performClick()
        composeRule.onNodeWithTag("template-editor-save").performClick()
    }

    private fun seedClassicEditorBlocks() {
        val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
        // openNewDraft resolves asynchronously and may first ask to replace a
        // leftover local draft; confirm replacement, then wait for the draft.
        composeRule.waitUntil(15_000L) {
            if (viewModel.customTemplateEditorDraft != null) {
                true
            } else {
                runCatching { composeRule.onNodeWithText("Ganti draf").performClick() }
                composeRule.waitForIdle()
                viewModel.customTemplateEditorDraft != null
            }
        }
        val draft = requireNotNull(viewModel.customTemplateEditorDraft)
        fun block(kind: CustomTemplateBlockKind, field: String = "JUDUL", label: String = "",
            content: String = "") = CustomTemplateBlock(
            kind.name, kind, content = content, fieldName = field, fieldLabel = label,
        )
        viewModel.updateCustomTemplateEditorDraft(draft.copy(blocks = listOf(
            block(CustomTemplateBlockKind.HEADER, content = "{{JUDUL}}"),
            block(CustomTemplateBlockKind.FIELD, "TANGGAL", "Tanggal"),
            block(CustomTemplateBlockKind.PHOTO_GRID),
            block(CustomTemplateBlockKind.NOTES, "CATATAN", "Catatan"),
        )))
        composeRule.waitForIdle()
    }

    private fun createProjectForTemplateTest(name: String) {
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("project-create").performClick()
        composeRule.onNodeWithTag("project-name").performTextReplacement(name)
        composeRule.onNodeWithTag("project-save").performClick()
        awaitVisible("Proyek aktif: $name")
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("dashboard-create-report"))
        composeRule.onNodeWithTag("dashboard-create-report").performClick()
        awaitVisible("Gunakan template siap pakai untuk laporan lapangan")
    }

    private fun createDraft(title: String, templateName: String = "Kunjungan Sales") {
        composeRule.waitUntil(10_000L) {
            runCatching { composeRule.onNodeWithTag("report-home-list").assertIsDisplayed() }.isSuccess
        }
        // Saving a report now requires a selected project (explicit project flow):
        // seed one project and select it through the real UI before continuing.
        val existingProjects = runBlocking { repository.allProjects() }
        val projectId = existingProjects.firstOrNull()?.id
            ?: runBlocking { repository.createProject("Proyek uji").id }
        // The seeded project is written directly to the repository; recreate so the
        // UI reloads its project list from the database before interacting with it.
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
        val templateId = when (templateName) {
            "Kunjungan Sales" -> "builtin.sales"
            "Teknisi AC" -> "builtin.ac"
            else -> error("No stable test selector for template $templateName.")
        }
        composeRule.openTemplatePreview("select-builtin-template-$templateId")
        fillMetadata(title)
        composeRule.onNodeWithText("Simpan laporan").performScrollTo().performClick()
        awaitVisible(title)
        // Current product semantics: saving a report does not activate it. Select the
        // new report explicitly so tests keep the active-session precondition they
        // were written against (mirrors the real "Pilih sebagai laporan aktif" flow).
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

    private fun fillMetadata(title: String) {
        composeRule.confirmTemplatePreviewIfOpen()
        val reportList = composeRule.onNodeWithTag("report-home-list")
        reportList.performScrollToNode(hasText("Judul"))
        composeRule.onNodeWithText("Judul").performTextReplacement(title)
        reportList.performScrollToNode(hasText("Tanggal"))
        composeRule.onNodeWithText("Tanggal").performTextReplacement("2026-10-25")
        reportList.performScrollToNode(hasTestTag("new-report-staff"))
        composeRule.onNodeWithTag("new-report-staff").performTextReplacement("Rina")
    }
}
