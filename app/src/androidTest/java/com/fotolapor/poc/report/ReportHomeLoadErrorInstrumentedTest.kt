package com.fotolapor.poc.report

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.printToLog
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.ReportDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.Assert.assertTrue
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ReportHomeLoadErrorInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val testToken = UUID.randomUUID().toString().replace("-", "")
    private val databaseName = "reports_test_$testToken.db"
    private val activeKey = "active_report_test_$testToken"
    private lateinit var database: ReportDatabase

    private val composeRule = createAndroidComposeRule<ReportHomeTestActivity>()
    private val testSetupRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                ReportHomeTestActivity.testDatabaseName = databaseName
                ReportHomeTestActivity.testActiveKey = activeKey
                ReportHomeTestActivity.testFailFirstReportRead = true
                try {
                    base.evaluate()
                } finally {
                    runBlocking { PreferenceActiveReportStore(context, activeKey).set(null) }
                    context.deleteDatabase(databaseName)
                    ReportHomeTestActivity.testDatabaseName = null
                    ReportHomeTestActivity.testActiveKey = null
                    ReportHomeTestActivity.testFailFirstReportRead = false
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

    @Test fun unreadableReportListShowsRetryInsteadOfFalseEmptyState() {
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasText("Lihat semua laporan"))
        composeRule.onNodeWithTag("dashboard-all-reports").performClick()
        awaitVisible("Daftar laporan belum dapat dibaca. Muat ulang untuk mencoba lagi.")
        assertTrue(runCatching { composeRule.onNodeWithText("Belum ada laporan").assertIsDisplayed() }.isFailure)
        composeRule.onNodeWithText("Muat ulang daftar").performClick()
        awaitVisible("Belum ada laporan")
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
