package com.fotolapor.poc.report

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.PreferenceLastProjectStore
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportRepository
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement

@RunWith(AndroidJUnit4::class)
class ProjectReportProcessRestartInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val arguments by lazy { InstrumentationRegistry.getArguments() }
    private val phase by lazy { arguments.getString("projectReportRestartPhase") }
    private val token by lazy {
        requireNotNull(arguments.getString("projectReportRestartToken"))
            .also { require(it.matches(Regex("[0-9a-f]{32}"))) }
    }
    private val databaseName by lazy { "reports_test_$token.db" }
    private val activeKey by lazy { "active_report_test_$token" }
    private val lastProjectKey by lazy { "last_project_test_$token" }
    private val projectIdsFile by lazy {
        File(requireNotNull(context.getExternalFilesDir(null)), "project-report-restart-$token/ids.txt")
    }
    private val reportAlphaId by lazy { "report-alpha-$token" }
    private val reportBetaId by lazy { "report-beta-$token" }
    private val composeRule = createAndroidComposeRule<ReportHomeTestActivity>()
    private lateinit var database: ReportDatabase
    private var verified = false

    private val fixtureRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                assumeTrue("Host must select seed or verify phase", phase in setOf("seed", "verify"))
                ReportHomeTestActivity.testDatabaseName = databaseName
                ReportHomeTestActivity.testActiveKey = activeKey
                ReportHomeTestActivity.testLastProjectKey = lastProjectKey
                try {
                    base.evaluate()
                } finally {
                    if (phase == "verify" && verified) cleanupVerifiedFixture()
                    ReportHomeTestActivity.testDatabaseName = null
                    ReportHomeTestActivity.testActiveKey = null
                    ReportHomeTestActivity.testLastProjectKey = null
                }
            }
        }
    }

    @get:Rule val rule: TestRule = RuleChain.outerRule(fixtureRule).around(composeRule)

    @Before fun setUp() {
        database = ReportDatabase.open(context, databaseName)
    }

    @After fun tearDown() {
        database.close()
    }

    @Test fun lastProjectAndActiveReportSurviveTargetProcessRestart() {
        when (phase) {
            "seed" -> seedFixture()
            "verify" -> verifyAfterRestart()
        }
    }

    private fun seedFixture() = runBlocking {
        val repository = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, activeKey))
        val alpha = repository.createProject("Restart Alpha")
        val beta = repository.createProject("Restart Beta")
        projectIdsFile.parentFile?.let { check(it.isDirectory || it.mkdirs()) }
        projectIdsFile.writeText("${alpha.id}\n${beta.id}\n")
        repository.createDraft(
            projectId = alpha.id,
            template = BuiltInTemplates.all.first(),
            title = "Restart Report Alpha",
            jobDate = "2026-10-28",
            staffName = "QA",
            locationText = null,
            reportId = reportAlphaId,
        )
        repository.createDraft(
            projectId = beta.id,
            template = BuiltInTemplates.all.last(),
            title = "Restart Report Beta",
            jobDate = "2026-10-28",
            staffName = "QA",
            locationText = null,
            reportId = reportBetaId,
        )
        PreferenceActiveReportStore(context, activeKey).set(reportBetaId)
        PreferenceLastProjectStore(context, lastProjectKey).set(alpha.id)
        assertEquals(2, repository.allReports().size)
    }

    private fun verifyAfterRestart() {
        val projectIds = projectIdsFile.readLines()
        check(projectIds.size == 2) { "Seed phase must leave both Project IDs in its evidence manifest." }
        val projectAlphaId = projectIds[0]
        val projectBetaId = projectIds[1]
        val repository = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, activeKey))
        runBlocking {
            assertEquals(projectAlphaId, PreferenceLastProjectStore(context, lastProjectKey).get())
            assertEquals(reportBetaId, PreferenceActiveReportStore(context, activeKey).get())
            assertEquals(projectAlphaId, repository.report(reportAlphaId)?.projectId)
            assertEquals(projectBetaId, repository.report(reportBetaId)?.projectId)
            assertNotNull(repository.report(reportAlphaId))
            assertNotNull(repository.report(reportBetaId))
        }

        composeRule.waitUntil(10_000L) {
            runCatching { composeRule.onNodeWithText("Proyek aktif: Restart Alpha").assertIsDisplayed() }.isSuccess
        }
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("report-row-$reportAlphaId"))
        composeRule.onNodeWithTag("report-row-$reportAlphaId").assertIsDisplayed()
        saveScreenshot("project-home-after-cold-restart.png")

        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("dashboard-capture"))
        composeRule.onNodeWithTag("dashboard-capture").performClick()
        // Cold restart preserves both preferences, but Alpha must not silently send photos to Beta.
        composeRule.onNodeWithTag("camera-report-title").assertDoesNotExist()
        composeRule.onNodeWithTag("camera-needs-report-choose").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("report-row-$reportAlphaId"))
        composeRule.onNodeWithTag("report-row-$reportBetaId").assertDoesNotExist()
        assertEquals(reportBetaId, runBlocking { PreferenceActiveReportStore(context, activeKey).get() })
        composeRule.onNodeWithTag("bottom-nav-home").performClick()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("project-open-$projectBetaId"))
        composeRule.onNodeWithTag("project-open-$projectBetaId").performClick()
        composeRule.onNodeWithTag("bottom-nav-camera").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodes(hasTestTag("camera-report-title")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("camera-report-title").assertIsDisplayed()
        composeRule.onNodeWithText("Restart Report Beta").assertIsDisplayed()
        saveScreenshot("camera-destination-after-cold-restart.png")

        composeRule.activityRule.scenario.onActivity { activity ->
            activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodes(hasTestTag("active-project")).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("project-open-$projectAlphaId"))
        composeRule.onNodeWithTag("project-open-$projectAlphaId").performClick()
        composeRule.onNodeWithTag("project-detail-title").assertIsDisplayed()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("report-row-$reportAlphaId"))
        composeRule.onNodeWithTag("report-row-$reportAlphaId").performClick()
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("edit-report-details"))
        composeRule.onNodeWithTag("edit-report-details").assertExists()
        composeRule.activityRule.scenario.onActivity { activity ->
            activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.onNodeWithTag("project-detail-title").assertIsDisplayed()
        composeRule.activityRule.scenario.onActivity { activity ->
            activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.onNodeWithText("Proyek aktif: Restart Alpha").assertIsDisplayed()
        verified = true
    }

    private fun saveScreenshot(name: String) {
        val directory = requireNotNull(context.getExternalFilesDir(null))
        val screenshot = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        try {
            File(directory, "${nameWithoutExtension(name)}-$token.png").outputStream().use {
                check(screenshot.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally {
            screenshot.recycle()
        }
    }

    private fun nameWithoutExtension(name: String): String = name.removeSuffix(".png")

    private fun cleanupVerifiedFixture() {
        runBlocking {
            PreferenceActiveReportStore(context, activeKey).set(null)
            PreferenceLastProjectStore(context, lastProjectKey).set(null)
        }
        context.deleteDatabase(databaseName)
    }
}
