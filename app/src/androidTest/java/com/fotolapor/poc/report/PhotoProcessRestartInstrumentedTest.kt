package com.fotolapor.poc.report

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.report.data.PhotoRepository
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportRepository
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
class PhotoProcessRestartInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val arguments by lazy { InstrumentationRegistry.getArguments() }
    private val phase by lazy { arguments.getString("story12PhotoRestartPhase") }
    private val token by lazy {
        requireNotNull(arguments.getString("story12PhotoRestartToken"))
            .also { require(it.matches(Regex("[0-9a-f]{32}"))) }
    }
    private val databaseName by lazy { "reports_test_$token.db" }
    private val activeKey by lazy { "active_report_test_$token" }
    private val reportId by lazy { "capture_$token" }
    private lateinit var database: ReportDatabase
    private var verified = false

    private val composeRule = createAndroidComposeRule<ReportHomeTestActivity>()
    private val isolatedFixtureRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                assumeTrue("Host must opt into seed or verify phase", phase in setOf("seed", "verify"))
                ReportHomeTestActivity.testDatabaseName = databaseName
                ReportHomeTestActivity.testActiveKey = activeKey
                try {
                    base.evaluate()
                } finally {
                    if (phase == "verify" && verified) cleanupVerifiedFixture()
                    ReportHomeTestActivity.testDatabaseName = null
                    ReportHomeTestActivity.testActiveKey = null
                }
            }
        }
    }
    @get:Rule val rule: TestRule = RuleChain.outerRule(isolatedFixtureRule).around(composeRule)

    @Before fun setUp() {
        database = ReportDatabase.open(context, databaseName)
    }

    @After fun tearDown() {
        database.close()
    }

    @Test fun cameraPhotoRowAndPrivateFileSurviveTargetProcessRestart() {
        when (phase) {
            "seed" -> seedPhoto()
            "verify" -> {
                verifyPhoto()
                verified = true
            }
        }
    }

    private fun seedPhoto() {
        val report = runBlocking {
            val repository = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, activeKey))
            repository.createDraft(
                projectId = repository.createProject("Fixture project").id,
                template = BuiltInTemplates.all.first(),
                title = "Story 1.2 restart photo fixture",
                jobDate = "2026-10-26",
                staffName = "QA fixture",
                locationText = "API36 emulator",
                reportId = reportId,
            )
        }
        val photos = PhotoRepository(database, context.filesDir)
        val pending = photos.createCaptureTempFile()
        val bitmap = Bitmap.createBitmap(32, 24, Bitmap.Config.ARGB_8888)
        try {
            FileOutputStream(pending).use { output ->
                assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output))
            }
        } finally {
            bitmap.recycle()
        }
        val photo = runBlocking { photos.commitCapturedFile(report.id, pending, 1_760_000_000_000L) }.photo
        assertEquals(report.id, photo.reportId)
        assertEquals("CAMERA", photo.sourceKind)
        assertTrue(File(context.filesDir, photo.sourceRelativePath).isFile)
        val evidence = restartEvidenceFile()
        evidence.parentFile?.let { assertTrue(it.isDirectory || it.mkdirs()) }
        evidence.writeText("${photo.id}\n${photo.sourceSha256}\n${photo.byteSize}\n")
    }

    private fun verifyPhoto() {
        val evidenceLines = restartEvidenceFile().readLines()
        assertEquals(3, evidenceLines.size)
        val report = runBlocking {
            ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, activeKey))
                .report(reportId)
        }
        assertNotNull(report)
        assertEquals("Story 1.2 restart photo fixture", report?.title)
        assertEquals(reportId, runBlocking { PreferenceActiveReportStore(context, activeKey).get() })
        composeRule.waitUntil(10_000L) {
            try {
                composeRule.onNodeWithText("Story 1.2 restart photo fixture").assertIsDisplayed()
                true
            } catch (_: AssertionError) {
                false
            }
        }

        val photo = requireNotNull(runBlocking { database.photoDao().latestForReport(reportId) })
        assertEquals(evidenceLines[0], photo.id)
        assertEquals("CAMERA", photo.sourceKind)
        assertEquals(evidenceLines[1], photo.sourceSha256)
        assertEquals(evidenceLines[2].toLong(), photo.byteSize)
        val original = File(context.filesDir, photo.sourceRelativePath)
        assertTrue(original.isFile)
        assertEquals(photo.byteSize, original.length())
        assertEquals(photo.sourceSha256, sha256(original))
        assertEquals(1, runBlocking { database.photoDao().countForReport(reportId) })
        saveRestartScreenshot()
    }

    private fun evidenceDirectory(): File = File(context.filesDir, "test-evidence/story-1-2-$token")

    private fun restartEvidenceFile(): File = File(evidenceDirectory(), "photo-restart-$token.txt")

    private fun saveRestartScreenshot() {
        val directory = evidenceDirectory()
        assertTrue(directory.isDirectory || directory.mkdirs())
        val screenshot = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        try {
            FileOutputStream(File(directory, "photo-process-restart-$token.png")).use { output ->
                assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, output))
            }
        } finally {
            screenshot.recycle()
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(8 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    private fun cleanupVerifiedFixture() {
        runBlocking { PreferenceActiveReportStore(context, activeKey).set(null) }
        context.deleteDatabase(databaseName)
        File(context.filesDir, "photos/$reportId").deleteRecursively()
    }
}
