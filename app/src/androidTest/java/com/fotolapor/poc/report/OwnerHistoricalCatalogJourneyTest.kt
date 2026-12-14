package com.fotolapor.poc.report

import android.graphics.Bitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportEntity
import com.fotolapor.poc.report.data.ReportRepository
import com.fotolapor.poc.report.data.ReportTemplateSnapshot
import com.fotolapor.poc.report.data.productPdfSha256
import com.fotolapor.poc.template.CustomTemplateBlock
import com.fotolapor.poc.template.CustomTemplateBlockKind
import com.fotolapor.poc.template.CustomTemplateDocumentFactory
import com.fotolapor.poc.template.TemplateDocumentStore
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import java.io.File

/**
 * NEW20. The inherited production launcher uses isolated synthetic storage only.
 * Seed two real template revisions before launch; the older draft must still
 * render revision 1. This is a pinned-content test, not an APK migration test.
 */
@RunWith(AndroidJUnit4::class)
class OwnerHistoricalCatalogJourneyTest {
    private val ui = createAndroidComposeRule<ReportHomeTestActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = instrumentation.targetContext
    private lateinit var row: ReportEntity
    private lateinit var dbName: String
    private lateinit var directory: File
    private lateinit var evidence: File
    private val fixture = TestRule { test, _ ->
        object : Statement() {
            override fun evaluate() {
                val token = betaRun("catalog-history")
                dbName = "reports_test_$token.db"
                directory = File(ctx.filesDir, "templates_test_$token")
                evidence = File(ctx.filesDir, "test-evidence/beta-$token")
                check(!ctx.getDatabasePath(dbName).exists() && !directory.exists()) { "Use a new betaRun ID" }
                check(evidence.isDirectory || evidence.mkdirs())
                val key = "active_report_test_$token"
                val oldMode = ReportHomeTestActivity.testBetaExperience
                check(ReportHomeTestActivity.testDatabaseName == null)
                ReportHomeTestActivity.testDatabaseName = dbName
                ReportHomeTestActivity.testActiveKey = key
                ReportHomeTestActivity.testTemplateStoreDirectoryName = directory.name
                ReportHomeTestActivity.testBetaExperience = true
                try {
                    seed(key)
                    test.evaluate()
                } finally {
                    ReportHomeTestActivity.testBetaExperience = oldMode
                    ReportHomeTestActivity.testDatabaseName = null
                    ReportHomeTestActivity.testActiveKey = null
                    ReportHomeTestActivity.testTemplateStoreDirectoryName = null
                }
            }
        }
    }
    @get:Rule val rules: TestRule = RuleChain.outerRule(fixture).around(ui)

    private fun seed(key: String) {
        fun design(label: String) = CustomTemplateDocumentFactory.create(listOf(
            CustomTemplateBlock("banner", CustomTemplateBlockKind.HEADER, content = label),
            CustomTemplateBlock("panels", CustomTemplateBlockKind.PHOTO_LIST),
        ))
        val store = TemplateDocumentStore(directory)
        val original = store.save("Arsip", design("ARSIPPERTAMA"))
        val db = ReportDatabase.open(ctx, dbName)
        try {
            runBlocking {
                val repo = ReportRepository(db.reportDao(), PreferenceActiveReportStore(ctx, key))
                val project = repo.createProject("Dokumentasi lama")
                val draft = repo.createDraft(
                    project.id,
                    ReportTemplateSnapshot(original.id, original.name, original.schemaVersion,
                        original.contentRevision, original.contentSha256),
                    "Laporan dari arsip", "2026-12-01", "Rani", null,
                )
                row = requireNotNull(db.reportDao().byId(draft.id))
            }
        } finally { db.close() }
        val newer = store.saveRevision(original.id, original.contentRevision, "Arsip", design("ARSIPKEDUA"))
        assertEquals(row.templateContentRevision + 1, newer.contentRevision)
        assertNotEquals(row.templateDefinitionSha256, newer.contentSha256)
    }

    private fun show(tag: String) {
        ui.waitUntil(30_000L) { ui.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun reportOpensWithItsOriginalDesignFromTheReportsTab() {
        show("beta-tab-reports")
        ui.onNodeWithTag("beta-tab-reports").performClick()
        show("beta-reports")
        val tag = "beta-report-" + row.id
        ui.waitUntil(30_000L) {
            runCatching {
                ui.onNodeWithTag("beta-reports").performScrollToNode(hasTestTag(tag))
                ui.onNodeWithTag(tag).assertIsEnabled()
            }.isSuccess
        }
        ui.onNodeWithTag(tag).performClick()
        show("report-home-list")
        ui.waitUntil(30_000L) {
            runCatching {
                ui.onNodeWithTag("report-home-list").performScrollToNode(hasTestTag("open-report-preview"))
            }.isSuccess
        }
        ui.onNodeWithTag("open-report-preview").performClick()
        show("preview-page")
        val page = ui.onNodeWithTag("preview-page").assertIsDisplayed()
            .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString()
        assertTrue(page, "ARSIPPERTAMA" in page)
        assertFalse(page, "ARSIPKEDUA" in page)
        ui.onNodeWithTag("create-custom-template").assertDoesNotExist()
        // Semantics become ready before the PDF preview's first frame on API 24.
        ui.waitForIdle()
        instrumentation.waitForIdleSync()
        instrumentation.uiAutomation.waitForIdle(350L, 8_000L)
        val png = requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            File(evidence, "historical-template.png").outputStream().use {
                check(png.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally { png.recycle() }
        ui.onNodeWithTag("preview-back").performClick()
        show("report-home-list")
        val db = ReportDatabase.open(ctx, dbName)
        try { assertEquals(row, runBlocking { db.reportDao().byId(row.id) }) } finally { db.close() }
        val store = TemplateDocumentStore(directory)
        val pinned = store.loadPinnedRevision(row.templateId, row.templateContentRevision,
            row.templateSchemaVersion, row.templateDefinitionSha256)
        assertEquals(row.templateDefinitionSha256, pinned.metadata.contentSha256)
        val latest = store.list().single()
        assertEquals(row.templateContentRevision + 1, latest.contentRevision)
        File(evidence, "historical-template.json").writeText(JSONObject()
            .put("apkSha256", File(ctx.applicationInfo.sourceDir).productPdfSha256())
            .put("originalRevision", row.templateContentRevision).put("latestRevision", latest.contentRevision)
            .put("pinnedHash", pinned.metadata.contentSha256).put("latestHash", latest.contentSha256)
            .put("pageDescription", page).toString(2))
    }
}
