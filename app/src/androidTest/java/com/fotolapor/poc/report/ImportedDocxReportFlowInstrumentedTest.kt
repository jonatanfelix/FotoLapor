package com.fotolapor.poc.report

import android.content.Context
import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.os.ParcelFileDescriptor
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkManager
import com.fotolapor.poc.docx.DOCX_PHOTO_MAPPING_SCHEMA_VERSION
import com.fotolapor.poc.docx.TokenBlock
import com.fotolapor.poc.docx.photoFlowPlaceholders
import com.fotolapor.poc.layout.LayoutPage
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportRepository
import com.fotolapor.poc.report.data.PhotoPlacementJson
import com.fotolapor.poc.template.TemplateDocumentStore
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
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ImportedDocxReportFlowInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val token = UUID.randomUUID().toString().replace("-", "")
    private val databaseName = "reports_test_$token.db"
    private val activeKey = "active_report_test_$token"
    private val templateDirectoryName = "templates_test_$token"
    private lateinit var database: ReportDatabase
    private lateinit var repository: ReportRepository

    private val composeRule = createAndroidComposeRule<ReportHomeTestActivity>()
    private val isolatedDataRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                ReportHomeTestActivity.testDatabaseName = databaseName
                ReportHomeTestActivity.testActiveKey = activeKey
                ReportHomeTestActivity.testTemplateStoreDirectoryName = templateDirectoryName
                try {
                    base.evaluate()
                } finally {
                    runBlocking { PreferenceActiveReportStore(context, activeKey).set(null) }
                    context.deleteDatabase(databaseName)
                    File(context.filesDir, templateDirectoryName).deleteRecursively()
                    ReportHomeTestActivity.testDatabaseName = null
                    ReportHomeTestActivity.testActiveKey = null
                    ReportHomeTestActivity.testTemplateStoreDirectoryName = null
                }
            }
        }
    }

    @get:Rule val rule: TestRule = RuleChain.outerRule(isolatedDataRule).around(composeRule)

    @Before fun setUp() {
        database = ReportDatabase.open(context, databaseName)
        repository = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, activeKey))
    }

    @After fun tearDown() {
        database.close()
    }

    @Test fun savedImportedDocxCreatesPinnedReportPreviewAndPdf() {
        val viewModel = ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
        val templateStore = TemplateDocumentStore(File(context.filesDir, templateDirectoryName))
        val source = File(context.cacheDir, "imported-docx-report-$token.docx")
        val templateName = "QA DOCX $token"
        val reportTitle = "Laporan dari Word $token"
        val note = "Catatan laporan Word $token"
        var reportId: String? = null
        val photoFixtures = mutableListOf<PhotoFixture>()
        val docxAssetName = InstrumentationRegistry.getArguments()
            .getString("docxAsset") ?: "FotoLapor-Contoh-Template.docx"
        source.outputStream().use { output ->
            InstrumentationRegistry.getInstrumentation().context.assets
                .open(docxAssetName).use { it.copyTo(output) }
        }

        try {
            awaitVisible("Belum ada laporan")
            // E2E scenario step 2: a project must exist before a report can be saved.
            composeRule.onNodeWithTag("project-create").performClick()
            composeRule.onNodeWithTag("project-name").performTextReplacement("Proyek DOCX $token")
            composeRule.onNodeWithTag("project-save").performClick()
            composeRule.waitUntil(10_000L) {
                composeRule.onAllNodes(hasText("Proyek aktif: Proyek DOCX $token"))
                    .fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.runOnIdle {
                viewModel.importDocxTemplate(Uri.fromFile(source), context.contentResolver)
            }
            composeRule.waitUntil(30_000L) {
                viewModel.docxTemplateImportState !is DocxTemplateImportState.Importing
            }
            val candidate = viewModel.docxTemplateImportState as? DocxTemplateImportState.Ready
                ?: error("DOCX import did not produce a compatible candidate: ${viewModel.docxTemplateImportState}")
            val photoPlaceholders = candidate.document.photoFlowPlaceholders()
            assertEquals(candidate.photoFlowDrafts.size, photoPlaceholders.size)
            composeRule.runOnIdle {
                photoPlaceholders.forEachIndexed { index, placeholder ->
                    val categoryId = when (val token = placeholder.token) {
                        is TokenBlock.PhotoCategory -> token.category
                        TokenBlock.PhotoList -> "PROCESS"
                        is TokenBlock.PhotoGrid -> "PROCESS"
                        else -> error("Unexpected photo flow token in the example DOCX: $token")
                    }
                    viewModel.updateDocxPhotoFlowCategory(index, categoryId)
                    if (placeholder.token is TokenBlock.PhotoGrid) {
                        viewModel.updateDocxPhotoFlowRepeat(index, true)
                    }
                }
            }
            val storedTemplate = runBlocking { viewModel.saveImportedDocxTemplate(templateName) }
            assertEquals("DOCX", storedTemplate.sourceKind)
            assertEquals(DOCX_PHOTO_MAPPING_SCHEMA_VERSION, storedTemplate.schemaVersion)

            // The dashboard entry point for the gallery changed; use the template tab when present.
            if (composeRule.onAllNodesWithTag("bottom-nav-templates").fetchSemanticsNodes().isNotEmpty()) {
                composeRule.onNodeWithTag("bottom-nav-templates").performClick()
            } else {
                composeRule.onAllNodes(hasText("Pilih template bawaan"))[0].performClick()
            }
            awaitVisible("Gunakan template siap pakai untuk laporan lapangan")
            val templateTag = "select-custom-template-${storedTemplate.id}"
            composeRule.previewAndUseTemplate(templateTag)
            awaitVisible("Template kustom · schema ${storedTemplate.schemaVersion} · revisi ${storedTemplate.contentRevision}")
            composeRule.onNodeWithText("Judul").performTextReplacement(reportTitle)
            composeRule.onNodeWithText("Tanggal").performTextReplacement("2026-10-26")
            composeRule.onNodeWithText("Nama petugas").performTextReplacement("Ayu")
            composeRule.onNodeWithText("Simpan laporan").performScrollTo().performClick()

            composeRule.waitUntil(15_000L) { runBlocking { repository.allReports().size == 1 } }
            val created = runBlocking { repository.allReports().single() }
            reportId = created.id
            assertEquals(storedTemplate.id, created.templateId)
            assertEquals(storedTemplate.schemaVersion, created.templateSchemaVersion)
            assertEquals(storedTemplate.contentRevision, created.templateContentRevision)
            assertEquals(storedTemplate.contentSha256, created.templateDefinitionSha256)
            (1..20).forEach { photoFixtures += createPhotoFixture(it) }
            viewModel.importPhotos(created.id, photoFixtures.map(PhotoFixture::uri), context.contentResolver)
            composeRule.waitUntil(60_000L) {
                viewModel.photoImportProgress?.let {
                    it.reportId == created.id && it.completed == 20 && !it.inProgress
                } == true
            }
            val importProgress = requireNotNull(viewModel.photoImportProgress)
            assertEquals(20, importProgress.imported)
            assertEquals(0, importProgress.failedCount)
            val importedPhotos = runBlocking { viewModel.photoRepository.photosForReport(created.id) }
            assertEquals(20, importedPhotos.size)
            assertEquals((0 until 20).toList(), importedPhotos.map { it.sortOrder })
            runBlocking {
                importedPhotos.forEachIndexed { index, photo ->
                    viewModel.photoRepository.updatePhotoMetadata(
                        created.id,
                        photo.id,
                        listOf("BEFORE", "PROCESS", "AFTER")[index % 3],
                        null,
                    )
                }
            }
            importedPhotos.forEach { photo ->
                val original = File(context.filesDir, photo.sourceRelativePath)
                assertEquals(photo.sourceSha256, sha256(original))
                assertTrue(original.isFile)
            }
            fun workspaceItem(tag: String) {
                composeRule.waitUntil(15_000L) {
                    runCatching {
                        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasTestTag(tag))
                        composeRule.onNodeWithTag(tag).assertIsDisplayed()
                    }.isSuccess
                }
            }
            workspaceItem("report-row-${created.id}")
            composeRule.onNodeWithTag("report-row-${created.id}").assertTextContains(reportTitle).performClick()
            workspaceItem("edit-report-details")
            saveScreenshot("imported-docx-report-detail-before-photo-wait.png")
            val firstPhoto = importedPhotos.first()
            val photoTag = "photo-strip-${firstPhoto.id}"
            workspaceItem(photoTag)
            composeRule.onNodeWithTag(photoTag).assertTextContains("Sebelum").performClick()
            composeRule.waitUntil(15_000L) {
                runCatching { composeRule.onNodeWithTag("photo-viewer-category-process").assertIsEnabled() }.isSuccess
            }
            composeRule.onNodeWithTag("photo-viewer-category-process").performScrollTo().performClick()
            composeRule.waitUntil(15_000L) {
                runBlocking { database.photoDao().photoForReport(created.id, firstPhoto.id)?.categoryId == "PROCESS" }
            }
            composeRule.onNodeWithTag("photo-viewer-close").assertIsDisplayed().performClick()
            workspaceItem(photoTag)
            composeRule.waitUntil(15_000L) {
                runCatching { composeRule.onNodeWithTag(photoTag).assertTextContains("Proses") }.isSuccess
            }

            workspaceItem("edit-report-details")
            composeRule.onNodeWithTag("edit-report-details").performClick()
            composeRule.waitUntil(15_000L) {
                runCatching { composeRule.onNodeWithTag("report-details-save").assertIsEnabled() }.isSuccess
            }
            composeRule.onNodeWithTag("report-detail-scroll").assertIsDisplayed()
            composeRule.onNodeWithTag("report-edit-notes").performScrollTo().performTextReplacement(note)
            composeRule.onNodeWithTag("report-details-save").assertIsDisplayed().assertIsEnabled().performClick()
            workspaceItem("report-save-notice")
            composeRule.onNodeWithTag("report-save-notice").assertTextEquals("Detail laporan tersimpan.")
            val editedReport = requireNotNull(runBlocking { repository.report(created.id) })
            assertEquals(note, editedReport.notes)

            assertEquals(storedTemplate.id, editedReport.templateId)
            assertEquals(storedTemplate.name, editedReport.templateName)
            assertEquals(storedTemplate.contentRevision, editedReport.templateContentRevision)
            assertEquals(storedTemplate.contentSha256, editedReport.templateDefinitionSha256)
            workspaceItem("open-report-preview")
            composeRule.onNodeWithTag("open-report-preview").performClick()
            try {
                composeRule.waitUntil(10_000L) {
                    composeRule.onAllNodesWithTag("report-preview-screen")
                        .fetchSemanticsNodes().isNotEmpty()
                }
            } catch (failure: androidx.compose.ui.test.ComposeTimeoutException) {
                saveScreenshot("imported-docx-preview-route-timeout.png")
                throw AssertionError(
                    "The report preview action did not navigate to the preview screen.",
                    failure,
                )
            }
            try {
                composeRule.waitUntil(30_000L) {
                    composeRule.onAllNodesWithTag("preview-page").fetchSemanticsNodes().isNotEmpty()
                }
            } catch (failure: androidx.compose.ui.test.ComposeTimeoutException) {
                saveScreenshot("imported-docx-preview-page-timeout.png")
                throw AssertionError(
                    "Preview route opened, but its rendered PDF page never became available.",
                    failure,
                )
            }
            composeRule.onNodeWithTag("preview-page").assertIsDisplayed()
            composeRule.onNodeWithTag("preview-more").assertIsDisplayed().performClick()
            composeRule.onNodeWithText("Template: ${storedTemplate.name}", substring = true)
                .assertIsDisplayed().performClick()
            if (composeRule.onAllNodesWithTag("preview-warning-toggle").fetchSemanticsNodes().isNotEmpty()) {
                composeRule.onNodeWithTag("preview-warning-toggle").performScrollTo().performClick()
                listOf("missing-location", "missing-report-note", "unmapped-photos").forEach { warningId ->
                    val warningTag = "preview-warning-accept-$warningId"
                    if (composeRule.onAllNodesWithTag(warningTag).fetchSemanticsNodes().isNotEmpty()) {
                        composeRule.onNodeWithTag(warningTag).performScrollTo().performClick()
                    }
                }
            }
            val createPdf = composeRule.onNodeWithTag("preview-primary-action")
            composeRule.waitUntil(15_000L) {
                runCatching { createPdf.assertTextEquals("Buat PDF").assertIsEnabled() }.isSuccess
            }
            saveScreenshot("imported-docx-report-preview.png")
            createPdf.assertIsDisplayed().performClick()
            val jobStore = ProductPdfExportJobStore(File(context.filesDir, "product-pdf-jobs"))
            val workManager = WorkManager.getInstance(context)
            composeRule.waitUntil(30_000L) {
                jobStore.loadPointer(created.id) != null ||
                    composeRule.onAllNodesWithTag("product-pdf-action-error").fetchSemanticsNodes().isNotEmpty()
            }
            val pointer = jobStore.loadPointer(created.id)
            val exportError = composeRule.onAllNodesWithTag("product-pdf-action-error")
                .fetchSemanticsNodes().firstOrNull()?.config?.toString() ?: "no UI error was rendered"
            assertTrue("PDF export did not persist a job: $exportError", pointer != null)
            val exportPointer = requireNotNull(pointer)
            val savedRequest = jobStore.loadSnapshot(exportPointer.jobId, exportPointer.snapshotSha256)
            assertEquals(created.id, savedRequest.report.id)
            assertEquals(editedReport.revision, savedRequest.report.revision)
            assertEquals(storedTemplate.id, savedRequest.report.templateId)
            assertEquals(storedTemplate.schemaVersion, savedRequest.report.templateSchemaVersion)
            assertEquals(storedTemplate.contentRevision, savedRequest.report.templateContentRevision)
            assertEquals(storedTemplate.contentSha256, savedRequest.report.templateDefinitionSha256)
            assertEquals(note, savedRequest.report.notes)
            assertEquals(20, savedRequest.orderedPhotoSources.size)
            assertEquals("PROCESS", savedRequest.orderedPhotoSources.single { it.id == firstPhoto.id }.categoryId)
            val workTag = ProductPdfExportCoordinator.attemptTag(exportPointer.attemptId)
            composeRule.waitUntil(60_000L) {
                workManager.getWorkInfosByTag(workTag).get().singleOrNull()?.state?.isFinished == true
            }
            val work = workManager.getWorkInfosByTag(workTag).get().single()
            assertEquals(androidx.work.WorkInfo.State.SUCCEEDED, work.state)
            composeRule.waitUntil(30_000L) {
                composeRule.onAllNodesWithTag("product-pdf-ready").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("product-pdf-ready").performScrollTo().assertIsDisplayed()

            val pdf = File(requireNotNull(work.outputData.getString(ProductPdfExportWorker.KEY_OUTPUT_PATH)))
            assertTrue(pdf.isFile && pdf.length() > 0L)
            val pinnedTemplate = templateStore.loadPinnedRevision(
                created.templateId,
                created.templateContentRevision,
                created.templateSchemaVersion,
                created.templateDefinitionSha256,
            )
            val photos = runBlocking { viewModel.photoRepository.photosForReport(created.id) }
            val photoState = runBlocking {
                viewModel.photoRepository.loadPhotoWatermarkSettings(created.id)
            }
            assertEquals(20, photos.size)
            val plan = requireNotNull(
                ReportPreviewCompiler.compile(
                    report = editedReport,
                    orderedPhotos = photos,
                    photoWatermarkConfig = photoState.config,
                    photoPlacements = photos.associate { photo ->
                        photo.id to PhotoPlacementJson.decode(photo.layoutPlacementJson)
                    },
                    customTemplate = pinnedTemplate,
                ).plan,
            )
            val placedPhotoIds = plan.pages.flatMap { page ->
                page.elements.filterIsInstance<LayoutElement.Photo>().map { it.photo.id }
            }
            assertEquals(photos.map { it.id }.toSet(), placedPhotoIds.toSet())
            assertEquals(photos.size + photos.count { it.categoryId == "PROCESS" }, placedPhotoIds.size)
            photos.forEach { photo ->
                assertEquals(
                    "PDF processing must preserve original photo bytes",
                    photo.sourceSha256,
                    sha256(File(context.filesDir, photo.sourceRelativePath)),
                )
            }
            ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    assertEquals(plan.pages.size, renderer.pageCount)
                    repeat(renderer.pageCount) { pageIndex ->
                        renderer.openPage(pageIndex).use { page ->
                            val bitmap = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                            try {
                                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                assertEquals(
                                    "Imported DOCX PDF page ${pageIndex + 1} must contain the fixed FotoLapor footer",
                                    0,
                                    footerGlyphMismatchCount(bitmap, plan.pages[pageIndex]),
                                )
                            } finally {
                                bitmap.recycle()
                            }
                        }
                    }
                }
            }

            val outputRoot = InstrumentationRegistry.getArguments()
                .getString("additionalTestOutputDir")
                ?.let(::File)
                ?: requireNotNull(context.getExternalFilesDir("story-docx-runtime"))
            val outputDirectory = File(outputRoot, "story-docx-runtime/output")
            assertTrue(outputDirectory.isDirectory || outputDirectory.mkdirs())
            pdf.copyTo(File(outputDirectory, "imported-docx-report.pdf"), overwrite = true)
            saveScreenshot("imported-docx-report-pdf-ready.png")
        } finally {
            source.delete()
            photoFixtures.forEach { fixture ->
                context.contentResolver.delete(fixture.uri, null, null)
                fixture.sourceFile.delete()
            }
            viewModel.clearDocxTemplateImport()
            reportId?.let { id ->
                runCatching {
                    WorkManager.getInstance(context)
                        .cancelUniqueWork(ProductPdfExportCoordinator.uniqueWorkName(id)).result.get()
                }
                runCatching { ProductPdfExportJobStore(File(context.filesDir, "product-pdf-jobs")).deleteArtifactsForReport(id) }
                runCatching {
                    runBlocking {
                        viewModel.photoRepository.photosForReport(id).forEach { photo ->
                            File(context.filesDir, photo.sourceRelativePath).delete()
                            photo.derivativeRelativePath?.let { File(context.filesDir, it).delete() }
                        }
                    }
                    File(context.filesDir, "photos/$id").deleteRecursively()
                    File(context.filesDir, "photo-derivatives/$id").deleteRecursively()
                }
                File(context.cacheDir, "fotolapor-exports/$id").deleteRecursively()
                File(context.filesDir, "reports/$id").deleteRecursively()
            }
        }
    }

    private fun awaitVisible(text: String, substring: Boolean = false) {
        composeRule.waitUntil(15_000L) {
            if (runCatching {
                    composeRule.onNodeWithText(text, substring = substring).assertIsDisplayed()
                }.isSuccess
            ) {
                true
            } else {
                runCatching {
                    composeRule.onNodeWithText(text, substring = substring)
                        .performScrollTo().assertIsDisplayed()
                }.isSuccess
            }
        }
    }

    private fun saveScreenshot(name: String) {
        val root = InstrumentationRegistry.getArguments()
            .getString("additionalTestOutputDir")
            ?.let(::File)
            ?: requireNotNull(context.getExternalFilesDir("story-docx-runtime"))
        val directory = File(root, "story-docx-runtime/screenshots")
        assertTrue(directory.isDirectory || directory.mkdirs())
        val bitmap = composeRule.onRoot().captureToImage().asAndroidBitmap()
        val outputFile = File(directory, name)
        try {
            FileOutputStream(outputFile).use { output ->
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
            }
        } finally {
            bitmap.recycle()
        }
        assertTrue(outputFile.isFile && outputFile.length() > 0L)
    }

    private fun footerGlyphMismatchCount(bitmap: Bitmap, page: LayoutPage): Int {
        val referenceFile = File.createTempFile("fotolapor-footer-reference", ".pdf", context.cacheDir)
        var expected: Bitmap? = null
        try {
            val document = PdfDocument()
            try {
                val referencePage = document.startPage(
                    PdfDocument.PageInfo.Builder(page.widthPoints.toInt(), page.heightPoints.toInt(), 1).create(),
                )
                referencePage.canvas.drawColor(Color.WHITE)
                // The exporter draws the footer with the shared METADATA paint; the reference
                // must use the same colour or the ink comparison below can never agree.
                val paint = Paint(com.fotolapor.poc.layout.LayoutCanvasStyles.textPaint(
                    com.fotolapor.poc.layout.LayoutTextStyle.METADATA,
                )).apply {
                    textSize = 10f
                    textAlign = Paint.Align.CENTER
                }
                referencePage.canvas.drawText(
                    "Generated with FotoLapor",
                    (page.footer.left + page.footer.right) / 2f,
                    (page.footer.top + page.footer.bottom) / 2f + 3f,
                    paint,
                )
                document.finishPage(referencePage)
                FileOutputStream(referenceFile).use(document::writeTo)
            } finally {
                document.close()
            }
            expected = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
            ParcelFileDescriptor.open(referenceFile, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    assertEquals(1, renderer.pageCount)
                    renderer.openPage(0).use { page ->
                        page.render(requireNotNull(expected), null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    }
                }
            }
            val scaleX = bitmap.width / page.widthPoints
            val scaleY = bitmap.height / page.heightPoints
            val left = (page.footer.left * scaleX).toInt().coerceIn(0, bitmap.width)
            val right = kotlin.math.ceil(page.footer.right * scaleX).toInt().coerceIn(left, bitmap.width)
            val top = (page.footer.top * scaleY).toInt().coerceIn(0, bitmap.height)
            val bottom = kotlin.math.ceil(page.footer.bottom * scaleY).toInt().coerceIn(top, bitmap.height)
            var mismatches = 0
            for (y in top until bottom) {
                for (x in left until right) {
                    val expectedInk = Color.red(requireNotNull(expected).getPixel(x, y)) < 80
                    val actualInk = Color.red(bitmap.getPixel(x, y)) < 80
                    if (expectedInk != actualInk) mismatches++
                }
            }
            return mismatches
        } finally {
            expected?.recycle()
            referenceFile.delete()
        }
    }
    private data class PhotoFixture(val uri: Uri, val sourceFile: File)

    private fun createPhotoFixture(number: Int): PhotoFixture {
        val portrait = number % 2 == 0
        val width = if (portrait) 480 else 640
        val height = if (portrait) 640 else 480
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val bytes = try {
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.rgb((number * 67) % 256, (number * 101) % 256, (number * 139) % 256))
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 42f
            }
            canvas.drawText("Fixture $number", 24f, height / 2f, paint)
            ByteArrayOutputStream().use { output ->
                assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output))
                output.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }
        val name = "fotolapor-docx-$token-$number.jpg"
        val sourceFile = File(context.cacheDir, name).apply { writeBytes(bytes) }
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/FotoLaporTest")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: run {
                sourceFile.delete()
                error("A test-owned MediaStore fixture could not be created.")
            }
        try {
            requireNotNull(context.contentResolver.openOutputStream(uri, "w")).use { it.write(bytes) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                check(
                    context.contentResolver.update(
                        uri,
                        ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) },
                        null,
                        null,
                    ) == 1,
                )
            }
        } catch (failure: Throwable) {
            context.contentResolver.delete(uri, null, null)
            sourceFile.delete()
            throw failure
        }
        return PhotoFixture(uri, sourceFile)
    }

    private fun sha256(file: File): String =
        MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }
}
