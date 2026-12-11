package com.fotolapor.poc.report

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertNotNull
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
class ReportHomeActiveSessionRecoveryInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val token = UUID.randomUUID().toString().replace("-", "")
    private val databaseName = "reports_test_$token.db"
    private val activeKey = "active_report_test_$token"
    private lateinit var database: ReportDatabase
    private lateinit var repository: ReportRepository

    private val composeRule = createAndroidComposeRule<ReportHomeTestActivity>()
    private val setupRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                ReportHomeTestActivity.testDatabaseName = databaseName
                ReportHomeTestActivity.testActiveKey = activeKey
                ReportHomeTestActivity.testFailFirstLatestRead = true
                try {
                    seedReports()
                    base.evaluate()
                } finally {
                    runBlocking { PreferenceActiveReportStore(context, activeKey).set(null) }
                    context.deleteDatabase(databaseName)
                    ReportHomeTestActivity.testDatabaseName = null
                    ReportHomeTestActivity.testActiveKey = null
                    ReportHomeTestActivity.testFailFirstLatestRead = false
                }
            }
        }
    }
    @get:Rule val rule: TestRule = RuleChain.outerRule(setupRule).around(composeRule)

    @Before fun setUp() {
        database = ReportDatabase.open(context, databaseName)
        repository = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, activeKey))
    }

    @After fun tearDown() {
        database.close()
    }

    @Test fun activeSessionLookupFailureKeepsSavedListAndAllowsRetry() {
        awaitVisible("Sesi aktif belum dapat dibaca. Daftar laporan tetap tersedia.")
        composeRule.onNodeWithTag("active-session-error").assertIsDisplayed()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasText("Persisted report 0"))
        composeRule.onNodeWithText("Persisted report 0").assertIsDisplayed()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasText("Buat laporan"))
        composeRule.onNodeWithText("Buat laporan").assertIsDisplayed()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasText("Muat ulang sesi aktif"))
        composeRule.onNodeWithText("Muat ulang sesi aktif").performClick()
        awaitVisible("Laporan aktif")

        val activeId = runBlocking { repository.activeReportId() }
        assertNotNull(activeId)
        assertTrue(runBlocking { repository.allReports() }.any { it.id == activeId })
    }


    private fun seedReports() {
        val seedDatabase = ReportDatabase.open(context, databaseName)
        try {
            val store = PreferenceActiveReportStore(context, activeKey)
            val repository = ReportRepository(seedDatabase.reportDao(), store)
            runBlocking {
                val projectId = repository.createProject("Fixture project").id
                repeat(14) { index ->
                    repository.createDraft(
                        projectId,
                        BuiltInTemplates.all.first(),
                        "Persisted report $index",
                        "2026-10-26",
                        "Rina",
                        null,
                        reportId = "seed_${token}_$index",
                    )
                }
                store.set(null)
            }
        } finally {
            seedDatabase.close()
        }
    }

    private fun awaitVisible(text: String) {
        composeRule.waitUntil(10_000L) {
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
}
