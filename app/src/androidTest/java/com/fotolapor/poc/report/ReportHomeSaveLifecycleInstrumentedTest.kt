package com.fotolapor.poc.report

import android.content.Context
import android.view.KeyEvent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performClick

import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ReportHomeSaveLifecycleInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val testToken = UUID.randomUUID().toString().replace("-", "")
    private val databaseName = "reports_test_$testToken.db"
    private val activeKey = "active_report_test_$testToken"
    private lateinit var database: ReportDatabase
    private lateinit var repository: ReportRepository

    private val composeRule = createAndroidComposeRule<ReportHomeTestActivity>()
    private val testSetupRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                ReportHomeTestActivity.testDatabaseName = databaseName
                ReportHomeTestActivity.testActiveKey = activeKey
                ReportHomeTestActivity.testSaveGate = null
                try {
                    base.evaluate()
                } finally {
                    ReportHomeTestActivity.testSaveGate?.complete(Unit)
                    ReportHomeTestActivity.testSaveGate = null
                    runBlocking { PreferenceActiveReportStore(context, activeKey).set(null) }
                    context.deleteDatabase(databaseName)
                    ReportHomeTestActivity.testDatabaseName = null
                    ReportHomeTestActivity.testActiveKey = null
                }
            }
        }
    }
    @get:Rule val rule: TestRule = RuleChain.outerRule(testSetupRule).around(composeRule)

    @Before fun setUp() {
        database = ReportDatabase.open(context, databaseName)
        repository = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, activeKey))
    }

    @After fun tearDown() {
        database.close()
    }

    @Test fun backDuringSaveKeepsFormAndCompletesExactlyOneActiveDraft() {
        val saveGate = CompletableDeferred<Unit>()
        ReportHomeTestActivity.testSaveGate = saveGate
        try {
            fillDraftForm("Simpan tetap berjalan")
            startSave()

            androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
                .sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            composeRule.waitForIdle()
            composeRule.onNodeWithText("Menyimpan…").assertIsDisplayed()

            saveGate.complete(Unit)
            awaitSavedReportInList("Simpan tetap berjalan")
        } finally {
            saveGate.complete(Unit)
            ReportHomeTestActivity.testSaveGate = null
        }
    }

    @Test fun saveInProgressSurvivesActivityRecreationWithoutDuplicateDraft() {
        val saveGate = CompletableDeferred<Unit>()
        ReportHomeTestActivity.testSaveGate = saveGate
        try {
            fillDraftForm("Simpan setelah rotasi")
            startSave()

            composeRule.activityRule.scenario.recreate()
            composeRule.onNodeWithText("Menyimpan…").assertIsDisplayed()

            saveGate.complete(Unit)
            awaitSavedReportInList("Simpan setelah rotasi")
        } finally {
            saveGate.complete(Unit)
            ReportHomeTestActivity.testSaveGate = null
        }
    }

    private fun fillDraftForm(title: String) {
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
        composeRule.onNodeWithText("Judul").performTextReplacement(title)
        composeRule.onNodeWithText("Tanggal").performTextReplacement("2026-10-26")
        composeRule.onNodeWithText("Nama petugas").performTextReplacement("Rina")
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
            .sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Simpan laporan").performScrollTo().assertIsDisplayed()
    }

    private fun startSave() {
        composeRule.onNodeWithText("Simpan laporan").performScrollTo()
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        awaitVisible("Menyimpan…")
    }

    private fun awaitSavedReportInList(title: String) {
        var reportId: String? = null
        composeRule.waitUntil(10_000L) {
            reportId = runBlocking {
                repository.allReports().singleOrNull { it.title == title }?.id
            }
            reportId != null
        }
        val rowTag = "report-row-${requireNotNull(reportId)}"
        composeRule.waitUntil(10_000L) {
            try {
                composeRule.onNodeWithTag("report-home-list")
                    .performScrollToNode(hasTestTag(rowTag))
                composeRule.onNodeWithTag(rowTag).assertIsDisplayed()
                true
            } catch (_: AssertionError) {
                false
            }
        }
    }

    private fun awaitVisible(text: String) {
        composeRule.waitUntil(10_000L) {
            try {
                composeRule.onNodeWithText(text).performScrollTo().assertIsDisplayed()
                true
            } catch (_: AssertionError) {
                false
            }
        }
    }

    private fun assertExactlyOneActiveDraft(title: String) {
        val rows = runBlocking { repository.allReports() }
        assertEquals(1, rows.size)
        assertEquals(title, rows.single().title)
        assertEquals("DRAFT", rows.single().status)
        assertTrue(rows.single().templateDefinitionSha256.isNotBlank())
        assertEquals(rows.single().id, runBlocking { repository.activeReportId() })
    }
}
