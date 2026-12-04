package com.fotolapor.poc.report

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportRepository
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
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ReportHomeActiveSwitchErrorInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val token = UUID.randomUUID().toString().replace("-", "")
    private val databaseName = "reports_test_$token.db"
    private val activeKey = "active_report_test_$token"
    private val targetId = "target_$token"
    private val targetTitle = "Long-list target $token"
    private lateinit var database: ReportDatabase
    private lateinit var repository: ReportRepository

    private val composeRule = createAndroidComposeRule<ReportHomeTestActivity>()
    private val setupRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                ReportHomeTestActivity.testDatabaseName = databaseName
                ReportHomeTestActivity.testActiveKey = activeKey
                ReportHomeTestActivity.testFailByIdRead = targetId
                ReportHomeTestActivity.testFailByIdReadOnce.set(false)
                try {
                    seedReports()
                    base.evaluate()
                } finally {
                    ReportHomeTestActivity.testFailByIdRead = null
                    ReportHomeTestActivity.testFailByIdReadOnce.set(false)
                    runBlocking { PreferenceActiveReportStore(context, activeKey).set(null) }
                    context.deleteDatabase(databaseName)
                    ReportHomeTestActivity.testDatabaseName = null
                    ReportHomeTestActivity.testActiveKey = null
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

    @Test fun failedActiveSwitchIsAnnouncedBesideActionInLongList() {
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasText(targetTitle))
        composeRule.onNodeWithTag("select-active-$targetId").performClick()
        composeRule.waitUntil(5_000L) { ReportHomeTestActivity.testFailByIdReadOnce.get() }
        val error = composeRule.onNodeWithTag("active-selection-error-$targetId", useUnmergedTree = true)
        composeRule.waitUntil(10_000L) {
            try {
                error.assertExists()
                true
            } catch (_: AssertionError) {
                false
            }
        }
        saveScreenshot("active-switch-error-long-list.png")
        error.assertIsDisplayed()
        composeRule.onNodeWithTag("select-active-$targetId").assertIsDisplayed()
        assertEquals(LiveRegionMode.Polite, error.fetchSemanticsNode().config[SemanticsProperties.LiveRegion])
    }

    private fun seedReports() {
        val seedDatabase = ReportDatabase.open(context, databaseName)
        try {
            val store = PreferenceActiveReportStore(context, activeKey)
            val repository = ReportRepository(seedDatabase.reportDao(), store)
            runBlocking {
                val projectId = repository.createProject("Fixture project").id
                repeat(20) { index ->
                    repository.createDraft(
                        projectId,
                        BuiltInTemplates.all.first(),
                        if (index == 10) targetTitle else "Long-list report $index",
                        "2026-10-26",
                        "Rina",
                        null,
                        reportId = if (index == 10) targetId else "seed_${token}_$index",
                    )
                }
                store.set("seed_${token}_0")
            }
        } finally {
            seedDatabase.close()
        }
    }

    private fun saveScreenshot(name: String) {
        val directory = requireNotNull(context.getExternalFilesDir("story-1-1"))
        assertTrue(directory.exists() || directory.mkdirs())
        val screenshot = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        FileOutputStream(File(directory, name)).use { stream ->
            assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, stream))
        }
        screenshot.recycle()
    }
}
