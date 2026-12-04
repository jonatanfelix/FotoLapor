package com.fotolapor.poc.report

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportRepository
import java.io.File
import java.io.FileOutputStream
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
class ReportHomeProcessRestartTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val phase: String? by lazy {
        InstrumentationRegistry.getArguments().getString("story11RestartPhase")
    }
    private lateinit var database: ReportDatabase
    private lateinit var repository: ReportRepository

    private val composeRule = createAndroidComposeRule<ReportHomeActivity>()
    private val hostOrchestrationRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                assumeTrue("This host-orchestrated check is opt-in", phase in setOf("seed", "verify"))
                assumeTrue(
                    "This test writes only to the verified API36 sdk_gphone64_x86_64 emulator",
                    Build.VERSION.SDK_INT == 36 && Build.MODEL == "sdk_gphone64_x86_64",
                )
                base.evaluate()
            }
        }
    }
    @get:Rule val rule: TestRule = RuleChain.outerRule(hostOrchestrationRule).around(composeRule)

    @Before fun setUp() {
        database = ReportDatabase.open(context)
        repository = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context))
    }

    @After fun tearDown() {
        database.close()
    }

    @Test fun hostOrchestratedProcessRestartPreservesProductDraft() {
        when (phase) {
            "seed" -> createSyntheticReportWithoutTouchingExistingData()
            "verify" -> verifyPersistedReport(capture = true)
        }
    }

    private fun createSyntheticReportWithoutTouchingExistingData() {
        val existing = runBlocking { repository.allReports() }
        assumeTrue("Refusing to write into a non-empty app database", existing.isEmpty())
        assumeTrue("Refusing to overwrite an existing active-report selection", runBlocking { repository.activeReportId() == null })

        composeRule.onNodeWithText("Belum ada laporan").assertIsDisplayed()
        composeRule.onNodeWithText("Pilih template bawaan").performClick()
        composeRule.onNodeWithText("Kunjungan Sales").performScrollTo()
        composeRule.onNodeWithText("Kunjungan Sales").performClick()
        composeRule.confirmTemplatePreviewIfOpen()
        composeRule.onNodeWithText("Judul").performTextReplacement("TEST Story 1.1 restart")
        composeRule.onNodeWithText("Tanggal").performTextReplacement("2026-10-25")
        composeRule.onNodeWithText("Nama petugas").performTextReplacement("QA Fixture")
        composeRule.onNodeWithText("Lokasi (opsional)").performTextReplacement("Lab")
        composeRule.onNodeWithText("Simpan laporan").performClick()
        composeRule.onNodeWithText("TEST Story 1.1 restart").assertIsDisplayed()
        composeRule.onNodeWithText("2026-10-25 · DRAFT").assertIsDisplayed()

        val reports = runBlocking { repository.allReports() }
        assertEquals(1, reports.size)
        assertEquals("builtin.sales", reports.single().templateId)
        assertEquals("QA Fixture", reports.single().staffName)
        assertEquals("Lab", reports.single().locationText)
        assertEquals(reports.single().id, runBlocking { repository.activeReportId() })
    }

    private fun verifyPersistedReport(capture: Boolean) {
        val matches = runBlocking { repository.allReports() }.filter { it.title == "TEST Story 1.1 restart" }
        assertEquals(1, matches.size)
        val report = matches.single()
        assertEquals("builtin.sales", report.templateId)
        assertEquals("Kunjungan Sales", report.templateName)
        assertEquals("2026-10-25", report.jobDate)
        assertEquals("QA Fixture", report.staffName)
        assertEquals("Lab", report.locationText)
        assertEquals(report.id, runBlocking { repository.activeReportId() })
        awaitVisible("TEST Story 1.1 restart")
        composeRule.onNodeWithText("TEST Story 1.1 restart").assertIsDisplayed()
        awaitVisible("2026-10-25 · DRAFT")
        composeRule.onNodeWithText("2026-10-25 · DRAFT").assertIsDisplayed()
        composeRule.onNodeWithText("Lanjutkan laporan aktif").performClick()
        composeRule.onNodeWithText("Petugas: QA Fixture").assertIsDisplayed()
        composeRule.onNodeWithText("Lokasi: Lab").assertIsDisplayed()
        if (capture) saveCurrentScreen()
    }

    private fun awaitVisible(text: String) {
        composeRule.waitUntil(5_000L) {
            try {
                composeRule.onNodeWithText(text).assertIsDisplayed()
                true
            } catch (_: AssertionError) {
                false
            }
        }
    }


    private fun saveCurrentScreen() {
        composeRule.waitForIdle()
        val directory = requireNotNull(context.getExternalFilesDir("story-1-1"))
        assertTrue(directory.exists() || directory.mkdirs())
        val screenshot = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        val output = File(directory, "product-report-after-process-restart.png")
        FileOutputStream(output).use { stream ->
            assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, stream))
        }
        screenshot.recycle()
    }

}
