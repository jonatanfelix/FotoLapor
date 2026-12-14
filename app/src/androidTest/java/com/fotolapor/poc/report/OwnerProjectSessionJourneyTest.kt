package com.fotolapor.poc.report

import android.graphics.Bitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.report.data.*
import com.fotolapor.poc.watermark.PhotoWatermarkStyle
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import java.io.File

/** Project navigation must not let a completed session bypass Revisi laporan. */
@RunWith(AndroidJUnit4::class)
class OwnerProjectSessionJourneyTest {
    private val ui = createAndroidComposeRule<ReportHomeTestActivity>()
    private val instrumentation get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = instrumentation.targetContext
    private lateinit var row: ReportEntity
    private lateinit var finished: AutoLaporSessionRow
    private lateinit var dbName: String
    private lateinit var directory: File
    private lateinit var evidence: File
    private val fixture = TestRule { test, _ ->
        object : Statement() {
            override fun evaluate() {
                val token = betaRun("catalog-project")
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
                    seed()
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

    private fun seed() {
        val db = ReportDatabase.open(ctx, dbName)
        try {
            runBlocking {
                val repo = AutoLaporRepository(db)
                val id = repo.start("service", "Servis selesai",
                    watermarkConfig = ReportPhotoWatermarkConfigV1(style = PhotoWatermarkStyle.FIELD))
                val photos = PhotoRepository(db, ctx.filesDir)
                val file = photos.createCaptureTempFile()
                val bitmap = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888)
                try {
                    bitmap.eraseColor(android.graphics.Color.BLUE)
                    file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 96, it)) }
                } finally { bitmap.recycle() }
                val picture = photos.commitCapturedFile(id, file, System.currentTimeMillis(), categoryId = "BEFORE")
                withTimeout(30_000L) {
                    while (db.photoDao().evidenceForPhoto(picture.photo.id)?.state == "PENDING") delay(60)
                }
                assertEquals("SEALED", db.photoDao().evidenceForPhoto(picture.photo.id)?.state)
                repo.finish(id, allowIncomplete = true)
                row = requireNotNull(db.reportDao().byId(id))
                finished = requireNotNull(db.autoLaporDao().session(id))
                assertNotNull(finished.completedAt)
            }
        } finally { db.close() }
    }

    private fun tap(tag: String, list: String? = null) {
        ui.waitUntil(30_000L) {
            runCatching {
                if (list != null) ui.onNodeWithTag(list).performScrollToNode(hasTestTag(tag))
                ui.onNodeWithTag(tag).assertIsEnabled().assertHasClickAction()
            }.isSuccess
        }
        ui.onNodeWithTag(tag).performClick()
    }

    @Test fun projectRowOpensReviewWithoutActivatingOrEditing() {
        tap("beta-tab-reports")
        tap("reports-projects", "beta-reports")
        tap("project-open-${row.projectId}", "report-home-list")
        val tag = "report-row-${row.id}"
        ui.waitUntil(30_000L) {
            runCatching { ui.onNodeWithTag("report-home-list").performScrollToNode(hasTestTag(tag)) }.isSuccess
        }
        ui.onNodeWithTag("select-active-${row.id}").assertDoesNotExist()
        tap(tag)
        ui.waitUntil(30_000L) {
            runCatching {
                ui.onNodeWithTag("auto-review-list").performScrollToNode(hasTestTag("auto-revise"))
            }.isSuccess
        }
        ui.onNodeWithTag("auto-revise").assertIsDisplayed().assertIsEnabled()
        listOf("edit-report-details", "auto-work-info", "select-active-${row.id}", "report-home-list")
            .forEach { ui.onNodeWithTag(it).assertDoesNotExist() }
        val db = ReportDatabase.open(ctx, dbName)
        try {
            runBlocking {
                assertEquals(row, db.reportDao().byId(row.id))
                assertEquals(finished, db.autoLaporDao().session(row.id))
                assertNull(db.autoLaporDao().activeSession())
                assertEquals(1, db.photoDao().countForReport(row.id))
            }
        } finally { db.close() }
        File(evidence, "project-review.json").writeText(JSONObject()
            .put("apkSha256", File(ctx.applicationInfo.sourceDir).productPdfSha256())
            .put("completedAt", finished.completedAt).put("revision", row.revision)
            .put("photoCount", 1).put("requiresRevision", true).toString(2))
    }
}
