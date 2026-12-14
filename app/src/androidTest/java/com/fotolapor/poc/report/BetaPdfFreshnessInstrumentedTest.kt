package com.fotolapor.poc.report

import android.accessibilityservice.AccessibilityService
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.layout.LayoutRect
import com.fotolapor.poc.report.data.PhotoRepository
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportRepository
import com.fotolapor.poc.report.data.productPdfSha256
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

/**
 * B11: real Compose preview, Room, WorkManager, provider grant and system chooser.
 * Only test-owned files and a unique test database are used. No share target is selected.
 */
@RunWith(AndroidJUnit4::class)
class BetaPdfFreshnessInstrumentedTest {
    @get:Rule val compose = createAndroidComposeRule<DocxTemplatePreviewTestActivity>()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val token = UUID.randomUUID().toString()
    private val databaseName = "test_b11_$token.db"
    private val database by lazy { ReportDatabase.open(context, databaseName) }
    private val active = PreferenceActiveReportStore(context, "test_b11_$token")
    private val reports by lazy { ReportRepository(database.reportDao(), active) }
    private val photos by lazy { PhotoRepository(database, context.filesDir) }
    private val jobs = ProductPdfExportJobStore(File(context.filesDir, "product-pdf-jobs"))
    private val receipts = File(context.filesDir, "product-pdf-destinations")
    private val output = requireNotNull(context.getExternalFilesDir("beta-b11"))
    private val primary get() = compose.onNodeWithTag("preview-primary-action")
    private var reportId = ""
    private var photoId = ""

    private suspend fun seedCapture() {
        database.openHelper.writableDatabase.execSQL(
            "INSERT OR IGNORE INTO projects(id, name, createdAtEpochMs, updatedAtEpochMs, isArchived) " +
                "VALUES ('documentation-v1', 'B11', 1, 1, 0)",
        )
        reportId = reports.createDraft(
            "documentation-v1", BuiltInTemplates.all.single { it.id == "builtin.general" },
            "Pengecekan B11", "2026-12-12", "QA", null,
        ).id
        val temporary = photos.createCaptureTempFile()
        val bitmap = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(Color.rgb(30, 106, 89))
            temporary.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it)) }
        } finally {
            bitmap.recycle()
        }
        photoId = photos.commitCapturedFile(reportId, temporary, 1_797_033_600_000L, null).photo.id
        withTimeout(30_000L) {
            while (photos.evidenceForPhoto(photoId)?.state == "PENDING") delay(100L)
        }
        assertEquals("SEALED", photos.evidenceForPhoto(photoId)?.state)
        photos.updatePhotoMetadata(reportId, photoId, null, "VERSILAMA")
    }

    private fun preview() {
        compose.setContent {
            MaterialTheme {
                ReportPreviewScreen(
                    reportId = reportId,
                    defaultPdfImageQuality = PdfImageQuality.STANDARD,
                    reportRepository = reports,
                    photoRepository = photos,
                    databaseName = databaseName,
                    templateStoreDirectory = File(context.filesDir, "templates"),
                    destinationPickerResult = null,
                    onDestinationPickerResultConsumed = {},
                    onLaunchProductPdfDestination = { _, _, _ -> error("Sharing must not launch a save picker") },
                    shareOnDemand = true,
                    onBack = {},
                )
            }
        }
        awaitShareButton()
    }

    private fun awaitShareButton() = compose.waitUntil(45_000L) {
        runCatching {
            compose.onNodeWithTag("preview-page").assertExists()
            primary.assertIsEnabled().assertIsDisplayed().assertTextEquals("Bagikan PDF")
        }.isSuccess
    }

    private fun waitFor(tag: String) = compose.waitUntil(60_000L) {
        runCatching { compose.onNodeWithTag(tag).assertExists() }.isSuccess
    }

    @Test fun changedCaptionRequiresANewExportAndFailureNeverOpensChooser() {
        runBlocking { seedCapture() }
        ProductShareAudit().use { audit ->
            preview()
            // First produce and retain the old exact PDF, without granting it to another app.
            compose.onNodeWithTag("product-pdf-export").performScrollTo().assertIsEnabled().performClick()
            waitFor("product-pdf-ready")
            val first = requireNotNull(jobs.loadPointer(reportId))
            val old = runBlocking { photos.currentProductPdf(context, reportId, first.attemptId) }
            val store = ProductPdfDestinationStore(receipts)
            val retained = store.stageVerifiedPdf(
                reportId, first.jobId, old.pdf.file, old.pdf.pageCount, old.pdf.byteCount,
            )
            assertEquals(old.sha256, retained.pdfSha256)
            val before = store.verifyPrivatePdf(retained).copyTo(File(output, "before.pdf"), overwrite = true)
            assertEquals("VERSILAMA", old.snapshot.orderedPhotoSources.single().caption)
            assertTrue(audit.choosers.isEmpty())

            // Even an already-enabled CTA cannot send the old PDF after a concurrent edit.
            runBlocking { photos.updatePhotoMetadata(reportId, photoId, null, "VERSIBARU") }
            primary.assertIsEnabled().performClick()
            waitFor("product-pdf-share-error")
            assertTrue(audit.choosers.isEmpty())
            assertEquals(first, jobs.loadPointer(reportId))
            compose.waitUntil(15_000L) {
                runCatching { primary.assertIsEnabled().assertTextEquals("Muat ulang preview") }.isSuccess
            }
            primary.performClick()
            waitFor("product-pdf-error")
            awaitShareButton()

            // Force an actual render/IO failure for this fixture only. The prior PDF remains
            // readable and hash-valid in private storage, so an accidental fallback is detectable.
            val directory = File(context.cacheDir, "fotolapor-exports/$reportId")
            val backup = File(directory.parentFile, "test-b11-$token")
            assertTrue(directory.renameTo(backup))
            val failed = try {
                assertTrue(directory.createNewFile())
                primary.performClick()
                waitFor("product-pdf-share-error")
                val attempt = requireNotNull(jobs.loadPointer(reportId))
                assertNotEquals(first.jobId, attempt.jobId)
                val tag = ProductPdfExportCoordinator.attemptTag(attempt.attemptId)
                val info = WorkManager.getInstance(context).getWorkInfosByTag(tag).get().single()
                assertEquals(WorkInfo.State.FAILED, info.state)
                assertTrue(audit.choosers.isEmpty())
                assertEquals(old.sha256, store.verifyPrivatePdf(retained).productPdfSha256())
                attempt
            } finally {
                if (directory.isFile) assertTrue(directory.delete())
                assertTrue(backup.renameTo(directory))
            }

            // Retry via the same pinned CTA. Observe the real outgoing Intent and the actual
            // chooser window; read exactly its granted URI, not a path borrowed from the job.
            awaitShareButton()
            primary.performClick()
            compose.waitUntil(90_000L) { audit.choosers.isNotEmpty() }
            val automation = instrumentation.uiAutomation
            val chooserPackages = setOf("android", "com.android.intentresolver", "com.google.android.intentresolver")
            compose.waitUntil(20_000L) {
                automation.rootInActiveWindow?.packageName?.toString() in chooserPackages
            }
            val shared = try {
                runCatching { automation.waitForIdle(300L, 4_000L) }
                val screenshot = requireNotNull(automation.takeScreenshot())
                try {
                    File(output, "chooser.png").outputStream().use {
                        assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, it))
                    }
                } finally {
                    screenshot.recycle()
                }
                val chooser = audit.choosers.single()
                @Suppress("DEPRECATION")
                val send = requireNotNull(chooser.getParcelableExtra<android.content.Intent>(android.content.Intent.EXTRA_INTENT))
                val uri = requireNotNull(send.clipData?.getItemAt(0)?.uri)
                val report = runBlocking { requireNotNull(reports.report(reportId)) }
                val name = reportPdfDisplayName(report.title, report.jobDate)
                assertEquals(name, send.getStringExtra(android.content.Intent.EXTRA_TITLE))
                val column = android.provider.OpenableColumns.DISPLAY_NAME
                requireNotNull(context.contentResolver.query(uri, arrayOf(column), null, null, null)).use { rows ->
                    assertTrue(rows.moveToFirst())
                    assertEquals(name, rows.getString(rows.getColumnIndexOrThrow(column)))
                }
                audit.copyPdf(chooser, File(output, "from-chooser.pdf"))
            } finally {
                automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
            }
            val latest = requireNotNull(jobs.loadPointer(reportId))
            assertNotEquals(first.jobId, latest.jobId)
            assertNotEquals(failed.jobId, latest.jobId)
            val current = runBlocking { photos.currentProductPdf(context, reportId, latest.attemptId) }
            assertEquals("VERSIBARU", current.snapshot.orderedPhotoSources.single().caption)
            assertNotEquals(old.sha256, current.sha256)
            assertEquals(current.sha256, shared.productPdfSha256())
            assertArrayEquals(current.pdf.file.readBytes(), shared.readBytes())
            assertEquals(old.sha256, before.productPdfSha256())
            assertEquals(old.sha256, store.verifyPrivatePdf(retained).productPdfSha256())

            // PDF text APIs are absent on API 24. On both API levels, compare pixels from
            // the chooser's exact caption region to a fresh reference from the live source.
            val compilation = runBlocking {
                current.snapshot.compile(
                    evidenceStates = photos.evidenceStatesForReport(reportId),
                    frozenWatermarkLines = photos.frozenWatermarkLinesForReport(reportId),
                    preStampedPhotoIds = photos.preStampedPhotoIdsForReport(reportId),
                )
            }
            val (pageIndex, box) = requireNotNull(compilation.plan).pages.flatMapIndexed { index, page ->
                page.elements.filterIsInstance<LayoutElement.Text>()
                    .filter { "VERSIBARU" in it.text }.map { index to it.bounds }
            }.single()
            val expected = runBlocking {
                ProductPdfExporter(context, reports, photos).export(compilation, photos.photosForReport(reportId))
            }
            val pixels = captionPixels(shared, pageIndex, box)
            assertFalse("Caption must change visibly", pixels.contentEquals(captionPixels(before, pageIndex, box)))
            assertArrayEquals(captionPixels(expected.file, pageIndex, box), pixels)
            assertEquals(1, audit.choosers.size)
            File(output, "B11.txt").writeText(
                "API=${Build.VERSION.SDK_INT}\nfirst=${old.sha256}\noldCaption=VERSILAMA\n" +
                    "chooserCountAfterStaleEdit=0\nfailedAttempt=${failed.attemptId}\n" +
                    "chooserCountAfterWorkerFailure=0\nlatest=${latest.attemptId}\n" +
                    "chooserSha256=${shared.productPdfSha256()}\ncaption=VERSIBARU\n" +
                    "captionRegion=$pageIndex:$box\nrenderedReferenceMatches=true\n",
            )
        }
    }

    /** NEW10/24/25: exercise both a fresh and a cached export from the real dialog.
     * A subsequent caption removal must not share either of the old PDFs.
     */
    @Test fun fullScreenSharesOnlyTheCurrentlyPreviewedRevision() {
        runBlocking { seedCapture() }
        ProductShareAudit().use { audit ->
            preview()
            val automation = instrumentation.uiAutomation
            val dialog = compose.onNodeWithTag("preview-fullscreen-action")
            fun awaitDialog(label: String) {
                compose.waitUntil(25_000L) {
                    automation.rootInActiveWindow?.packageName?.toString() == context.packageName &&
                        compose.runOnUiThread { !compose.activity.window.decorView.hasWindowFocus() } &&
                        runCatching { dialog.assertIsDisplayed().assertIsEnabled().assertTextEquals(label) }.isSuccess
                }
            }
            fun openDialog() {
                compose.onNodeWithTag("preview-fullscreen").performClick()
                awaitDialog("Bagikan PDF")
            }
            fun share(number: Int): File {
                dialog.assertIsEnabled().performClick()
                val chooserPackages = setOf("android", "com.android.intentresolver", "com.google.android.intentresolver")
                compose.waitUntil(60_000L) {
                    audit.choosers.size >= number &&
                        automation.rootInActiveWindow?.packageName?.toString() in chooserPackages
                }
                val shared = try {
                    assertEquals(number, audit.choosers.size)
                    val capture = requireNotNull(automation.takeScreenshot())
                    try {
                        File(output, "fullscreen-chooser-$number.png").outputStream().use {
                            assertTrue(capture.compress(Bitmap.CompressFormat.PNG, 100, it))
                        }
                    } finally { capture.recycle() }
                    audit.copyPdf(audit.choosers.last(), File(output, "fullscreen-$number.pdf"))
                } finally {
                    assertTrue(automation.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK))
                }
                awaitDialog("Bagikan PDF")
                return shared
            }

            openDialog()
            val original = share(1)
            val first = requireNotNull(jobs.loadPointer(reportId))
            val old = runBlocking { photos.currentProductPdf(context, reportId, first.attemptId) }
            assertEquals("VERSILAMA", old.snapshot.orderedPhotoSources.single().caption)
            assertEquals(old.sha256, original.productPdfSha256())
            assertArrayEquals(original.readBytes(), share(2).readBytes())
            assertEquals(first, jobs.loadPointer(reportId))

            // The dialog still displays VERSILAMA when an edit arrives elsewhere.
            runBlocking { photos.updatePhotoMetadata(reportId, photoId, null, "") }
            dialog.assertIsEnabled().performClick()
            waitFor("preview-fullscreen-error")
            awaitDialog("Muat ulang preview")
            assertEquals(2, audit.choosers.size)
            assertEquals(first, jobs.loadPointer(reportId))
            dialog.performClick()
            waitFor("product-pdf-error")
            awaitShareButton()
            val description = compose.onNodeWithTag("preview-page").fetchSemanticsNode()
                .config[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription].joinToString()
            assertFalse(photoId in description)
            assertFalse("VERSILAMA" in description)

            openDialog()
            val cleared = share(3)
            val last = requireNotNull(jobs.loadPointer(reportId))
            assertNotEquals(first.attemptId, last.attemptId)
            val current = runBlocking { photos.currentProductPdf(context, reportId, last.attemptId) }
            assertTrue(current.snapshot.orderedPhotoSources.single().caption.isNullOrBlank())
            assertNotEquals(old.sha256, current.sha256)
            assertEquals(current.sha256, cleared.productPdfSha256())
            assertArrayEquals(current.pdf.file.readBytes(), cleared.readBytes())
            assertEquals(3, audit.choosers.size)
            assertEquals("SEALED", runBlocking { photos.evidenceForPhoto(photoId)?.state })
            File(output, "fullscreen-audit.txt").writeText(
                "api=" + Build.VERSION.SDK_INT + "\ninitial=" + old.sha256 + "\nrepeat=" +
                    original.productPdfSha256() + "\nstaleChooserCount=0\ncleared=" +
                    current.sha256 + "\nchoosers=3\n",
            )
        }
    }

    private fun captionPixels(file: File, index: Int, box: LayoutRect): IntArray =
        PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use { document ->
            document.openPage(index).use { page ->
                val bitmap = Bitmap.createBitmap(page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888)
                try {
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    val x = (box.left * 2).toInt()
                    val y = (box.top * 2).toInt()
                    val width = (box.right * 2).toInt() - x
                    val height = (box.bottom * 2).toInt() - y
                    IntArray(width * height).also { bitmap.getPixels(it, 0, width, x, y, width, height) }
                } finally {
                    bitmap.recycle()
                }
            }
        }

    @After fun cleanUpTestFixtureOnly() {
        runBlocking { active.set(null) }
        if (reportId.isNotBlank()) {
            WorkManager.getInstance(context).cancelUniqueWork(ProductPdfExportCoordinator.uniqueWorkName(reportId))
                .result.get()
            jobs.deleteArtifactsForReport(reportId)
            ProductPdfDestinationStore(receipts).deleteArtifactsForReport(reportId)
            File(receipts, "pdfs/$reportId").deleteRecursively()
            File(context.cacheDir, "fotolapor-exports/$reportId").deleteRecursively()
            File(context.filesDir, "reports/$reportId").deleteRecursively()
            if (photoId.isNotBlank()) File(context.filesDir, "photo-evidence-derivatives/$photoId.jpg").delete()
        }
        database.close()
        context.deleteDatabase(databaseName)
    }
}
