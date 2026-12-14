package com.fotolapor.poc.report

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.report.data.AppSettingsStore
import com.fotolapor.poc.report.data.AutoLaporSnapshot
import com.fotolapor.poc.report.data.WORK_PRESETS
import com.fotolapor.poc.watermark.StampDesign
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import java.io.File

/**
 * NEW01/02/04, FL-06: run guide-first then guide-restart with the same betaRun, same
 * installed APK and no data reset between instrumentation processes. Dedicated AVD with
 * camera permission granted, no active session, no pre-set tutorial opt-out.
 */
@RunWith(AndroidJUnit4::class)
class ReportGuideJourneyTest {
    private val ui = createAndroidComposeRule<ReportHomeActivity>()
    private val phases = arrayOf("guide-first", "guide-restart")
    private val optIn = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                betaRun(*phases)
                base.evaluate()
            }
        }
    }
    @get:Rule val rule: TestRule = RuleChain.outerRule(optIn).around(ui)
    private val taps = JSONArray()

    @Test fun throughCamera() {
        val phase = requireNotNull(InstrumentationRegistry.getArguments().getString("betaPhase"))
        BetaFixture(betaRun(*phases)).use { f ->
            val settings = AppSettingsStore(f.context)
            val receipt = f.receipt().put("phase", phase).put("taps", taps)
            val dao = f.db.autoLaporDao()
            check(!File(f.root, phase + ".json").exists())
            try {
                runBlocking {
                    assertNull("Use an idle test AVD", dao.activeSession())
                    assertEquals(phase == "guide-restart", settings.reportGuideHidden())
                    waitFor("camera-mode")
                    ui.onNodeWithTag("camera-mode").performScrollToNode(hasTestTag("camera-mode-report"))
                    ui.onNodeWithTag("report-guide").assertDoesNotExist()
                    f.screenshot(phase + "-entry")
                    tap("camera-mode-report")
                    waitFor("auto-start")
                    ui.onNodeWithTag("report-guide").assertDoesNotExist()
                    tap("auto-start")
                    if (phase == "guide-first") {
                        waitFor("report-guide")
                        ui.onNodeWithTag("report-guide-hide").assertIsOff()
                        ui.onNodeWithText("Sebelum → Sesudah").assertExists()
                        ui.onNodeWithText("Saya sudah mengerti").assertExists()
                        f.screenshot("guide-first-steps")
                        tap("report-guide-skip")
                        waitFor("auto-begin", enabled = true)
                        assertFalse(settings.reportGuideHidden())
                        f.screenshot("guide-first-recommendation")
                        ui.onNodeWithTag("auto-customer").assertDoesNotExist()
                        tap("auto-design-preview")
                        waitFor("design-preview-page")
                        f.screenshot("guide-first-preview")
                        tap("design-back")
                        waitFor("auto-begin", enabled = true)
                        ui.onNodeWithText("Batal").performClick()
                        tap("auto-start")
                        waitFor("report-guide")
                        tap("report-guide-hide")
                        ui.waitUntil(10_000) {
                            runCatching {
                                ui.onNodeWithTag("report-guide-hide").assertIsOn().assertIsEnabled()
                            }.isSuccess
                        }
                        ui.onNodeWithTag("report-guide-continue").performScrollTo().assertIsDisplayed()
                        f.screenshot("guide-first-opt-out")
                        tap("report-guide-continue")
                        waitFor("auto-begin", enabled = true)
                        assertTrue(settings.reportGuideHidden())
                        assertNull("A guide must not create a report", dao.activeSession())
                    } else {
                        val prior = f.read("guide-first")
                        assertNotEquals(prior.getInt("pid"), receipt.getInt("pid"))
                        assertEquals(prior.getString("apkSha256"), receipt.getString("apkSha256"))
                        waitFor("auto-begin", enabled = true)
                        ui.onNodeWithTag("report-guide").assertDoesNotExist()
                        f.screenshot("guide-restart-no-dialog")
                        tap("auto-pick-preset")
                        waitFor("work-catalog")
                        ui.onNodeWithTag("work-catalog").performScrollToNode(hasTestTag("auto-preset-ac-service"))
                        tap("auto-preset-ac-service")
                        tap("work-use-ac-service")
                        waitFor("auto-begin", enabled = true)
                        ui.onNodeWithTag("auto-pick-preset").assertTextEquals("Servis AC")
                        ui.onNodeWithTag("auto-design").assertExists()
                        ui.onNodeWithTag("auto-customer").assertDoesNotExist()
                        val title = "Servis AC " + f.run.take(8)
                        ui.onNodeWithTag("auto-title").performScrollTo().performTextReplacement(title)
                        f.screenshot("guide-restart-service")
                        tap("auto-begin")
                        waitFor("auto-stage-before")
                        waitFor("camera-capture", enabled = true)
                        ui.onNodeWithTag("auto-stage-before").assertIsSelected()
                        f.screenshot("guide-restart-camera")
                        val session = requireNotNull(dao.activeSession())
                        assertEquals("ac-service", session.presetId)
                        val draft = requireNotNull(f.reports.report(session.reportId))
                        assertEquals(title, draft.title)
                        val options = requireNotNull(AutoLaporSnapshot.decode(draft.autoLaporJson))
                        val expected = WORK_PRESETS.single { it.id == "ac-service" }.options
                        assertEquals(expected.designId, options.designId)
                        assertEquals(expected.gridId, options.gridId)
                        assertEquals(expected.stages.entries.toList(), options.stages.entries.toList())
                        val stamp = f.photos.loadPhotoWatermarkSettings(session.reportId).config.style.design
                        assertEquals(StampDesign.STAGE, stamp)
                        receipt.put("reportId", session.reportId).put("design", options.designId)
                            .put("grid", options.gridId).put("watermark", stamp.name)
                            .put("stages", JSONArray(options.stages.values.toList()))
                    }
                    f.store(phase, receipt.put("hidden", settings.reportGuideHidden()))
                }
            } catch (error: Throwable) {
                runCatching { f.screenshot(phase + "-failure") }
                runCatching { File(f.root, phase + "-failed.json").writeText(receipt.toString(2)) }
                throw error
            }
        }
    }

    private fun waitFor(tag: String, enabled: Boolean = false) {
        ui.waitUntil(30_000L) {
            runCatching {
                val node = ui.onNodeWithTag(tag).assertExists()
                if (enabled) node.assertIsEnabled()
            }.isSuccess
        }
    }

    private fun tap(tag: String) {
        waitFor(tag, enabled = true)
        val node = ui.onNodeWithTag(tag)
        if (runCatching { node.assertIsDisplayed() }.isFailure) node.performScrollTo()
        taps.put(tag)
        node.assertIsDisplayed().performClick()
    }
}
