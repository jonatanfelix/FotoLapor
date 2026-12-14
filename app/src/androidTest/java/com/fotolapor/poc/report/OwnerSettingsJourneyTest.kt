package com.fotolapor.poc.report

import android.Manifest
import android.view.KeyEvent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.report.data.QUICK_PHOTO_ID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement

/**
 * Disposable emulator only: -e betaPhase catalog-settings -e betaRun <32 hex>.
 * Use the shipping launcher. No seeds, profile changes or database cleanup.
 */
@RunWith(AndroidJUnit4::class)
class OwnerSettingsJourneyTest {
    private val ui = createAndroidComposeRule<ReportHomeActivity>()
    private val optIn = TestRule { test, _ ->
        object : Statement() {
            override fun evaluate() {
                betaRun("catalog-settings")
                test.evaluate()
            }
        }
    }
    @get:Rule val rules: TestRule = RuleChain.outerRule(optIn).around(ui)

    private fun find(tag: String) = ui.onNodeWithTag(tag)
    private fun present(tag: String) = ui.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    private fun await(tag: String) = ui.waitUntil(30_000L) { present(tag) }
    private fun tap(tag: String) {
        await(tag)
        find(tag).assertHasClickAction().assertIsEnabled().performClick()
    }
    private fun scrollTap(tag: String) {
        await(tag)
        find(tag).performScrollTo()
        tap(tag)
    }
    // Compose semantics can precede the first frame of an Android dialog. Wait
    // for the window transition to finish before taking evidence or pressing Back.
    private fun settled() {
        ui.waitForIdle()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.waitForIdleSync()
        instrumentation.uiAutomation.waitForIdle(350L, 8_000L)
    }
    private fun capture(f: BetaFixture, name: String) {
        settled()
        f.screenshot(name)
    }
    private fun cancelDialog() {
        settled()
        ui.onNodeWithText("Batal").assertIsDisplayed().assertIsEnabled().performClick()
    }
    private fun back() {
        settled()
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        ui.waitForIdle()
    }
    private fun noAuthoring() {
        listOf("reports-templates", "bottom-nav-templates", "dashboard-template-library",
            "project-detail-create-report", "create-custom-template", "start-template-blank",
            "template-editor-open-controls", "canvas-surface").forEach { find(it).assertDoesNotExist() }
    }

    @Test fun launcherToSettingsAndCanonicalReportDesigns() {
        BetaFixture(betaRun("catalog-settings")).use { f ->
            val cameraPermission = f.context.checkSelfPermission(Manifest.permission.CAMERA)
            val historical = runBlocking { f.db.reportDao().all().filterNot { it.id == QUICK_PHOTO_ID } }
            val beforeTemplates = f.templates.list().map { it.id }.sorted()
            tap("beta-tab-reports")
            await("beta-reports")
            ui.waitUntil(30_000L) {
                runCatching { find("beta-new-report").assertIsEnabled() }.isSuccess
            }
            fun reportTool(tag: String) {
                await("beta-reports")
                find("beta-reports").performScrollToNode(hasTestTag(tag))
                tap(tag)
            }
            noAuthoring()
            capture(f, "reports")
            reportTool("reports-projects")
            await("project-list-title")
            noAuthoring()
            tap("workspace-back-to-reports")
            reportTool("reports-settings")
            await("app-settings-screen")
            noAuthoring()
            listOf("default-staff-name", "watermark-default-apply", "save-default-photo-watermark",
                "settings-active-report-watermark").forEach { find(it).assertDoesNotExist() }
            capture(f, "settings")
            scrollTap("report-guide-open")
            await("report-guide")
            capture(f, "settings-guide")
            back()
            ui.waitUntil(30_000L) { !present("report-guide") }
            scrollTap("settings-profile")
            await("auto-profile-back")
            val backButton = find("auto-profile-back").assertHasClickAction().fetchSemanticsNode()
            val saveButton = find("auto-profile-save").assertIsNotEnabled().fetchSemanticsNode()
            assertTrue("Back needs a full touch target", backButton.size.width >=
                (48 * f.context.resources.displayMetrics.density).toInt())
            assertTrue("Save should dominate Back", saveButton.size.width > backButton.size.width)
            capture(f, "profile")
            tap("auto-profile-back")
            scrollTap("settings-watermark")
            await("camera-watermark-sample")
            find("camera-screen").assertDoesNotExist()
            find("camera-watermark-save").assertHasClickAction()
            assertEquals(cameraPermission, f.context.checkSelfPermission(Manifest.permission.CAMERA))
            capture(f, "settings-watermark")
            cancelDialog()
            await("app-settings-screen")
            // Native Back may first dismiss the IME; a second Back must return to settings.
            scrollTap("settings-watermark")
            await("camera-watermark-sample")
            settled()
            find("camera-watermark-sample").assertIsDisplayed()
            back()
            if (!present("app-settings-screen")) {
                find("camera-watermark-sample").assertIsDisplayed()
                capture(f, "settings-watermark-after-first-back")
                back()
            }
            await("app-settings-screen")
            find("backup-open").performScrollTo().assertIsDisplayed().assertHasClickAction()
            capture(f, "settings-backup")
            scrollTap("backup-create")
            await("backup-password")
            cancelDialog()
            ui.waitUntil(30_000L) { !present("backup-password") }
            scrollTap("settings-back")
            reportTool("beta-new-report")
            continuePastReportGuideIfShown(ui)
            await("auto-begin")
            noAuthoring()
            scrollTap("auto-design")
            await("design-families")
            tap("gallery-family-GENERAL")
            await("design-list")
            find("design-list").performScrollToNode(hasTestTag("design-card-doc.classic"))
            tap("design-card-doc.classic")
            ui.waitUntil(30_000L) {
                runCatching { find("design-use").assertIsEnabled() }.isSuccess
            }
            noAuthoring()
            capture(f, "reports-documentation")
            tap("design-use")
            ui.waitUntil(30_000L) { !present("design-use") && present("auto-begin") }
            cancelDialog()
            ui.waitUntil(30_000L) { !present("auto-begin") }
            await("beta-reports")
            assertEquals(historical, runBlocking { f.db.reportDao().all().filterNot { it.id == QUICK_PHOTO_ID } })
            assertEquals(beforeTemplates, f.templates.list().map { it.id }.sorted())
            f.store("catalog-settings", f.receipt()
                .put("historicalReports", historical.size)
                .put("historicalTemplates", beforeTemplates.size)
                .put("cameraPermission", cameraPermission)
                .put("saveWidthPx", saveButton.size.width)
                .put("backWidthPx", backButton.size.width)
                .put("screenWidthDp", f.context.resources.configuration.screenWidthDp)
                .put("fontScale", f.context.resources.configuration.fontScale.toDouble()))
        }
    }
}
