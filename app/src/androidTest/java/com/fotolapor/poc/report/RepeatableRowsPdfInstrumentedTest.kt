package com.fotolapor.poc.report

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fotolapor.poc.docx.ReportFieldType
import com.fotolapor.poc.docx.TemplateFieldDefinition
import com.fotolapor.poc.docx.TemplateFieldOption
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.PhotoFitMode
import com.fotolapor.poc.report.data.PhotoPlacementJson
import com.fotolapor.poc.report.data.PhotoPlacementV1
import com.fotolapor.poc.report.data.PhotoRepository
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportDraft
import com.fotolapor.poc.report.data.ReportRepository
import com.fotolapor.poc.template.CustomTemplateBlock
import com.fotolapor.poc.template.CustomTemplateBlockKind
import com.fotolapor.poc.template.CustomTemplateDocumentFactory
import com.fotolapor.poc.template.TemplateDocumentStore
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigJson
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.security.MessageDigest
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class RepeatableRowsPdfInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun reportTableRowsReachTheRealOfflinePdfAndKeepOriginalPhotoBytes() = runBlocking {
        assertTrue(
            "Evidence export is restricted to the API36 Android emulator",
            Build.VERSION.SDK_INT == 36 && Build.MODEL.startsWith("sdk_gphone64"),
        )
        val testId = UUID.randomUUID().toString()
        val reportId = "rows-$testId"
        val sourceDirectory = File(context.filesDir, "v3-repeatable-rows/$testId/source").apply {
            check(mkdirs())
        }
        val sourceFile = File(sourceDirectory, "fixture.jpg")
        val fixture = Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888)
        try {
            fixture.eraseColor(Color.rgb(74, 132, 104))
            sourceFile.outputStream().use { output ->
                check(fixture.compress(Bitmap.CompressFormat.JPEG, 92, output))
            }
        } finally {
            fixture.recycle()
        }
        val sourceHash = sha256(sourceFile)
        val field = TemplateFieldDefinition(
            "work-items",
            ReportFieldType.REPEATABLE_ROW,
            "Detail pekerjaan",
            options = listOf(
                TemplateFieldOption("item", "Item"),
                TemplateFieldOption("status", "Status"),
            ),
        )
        val document = CustomTemplateDocumentFactory.create(
            blocks = listOf(
                CustomTemplateBlock(
                    id = field.fieldId,
                    kind = CustomTemplateBlockKind.CUSTOM_FIELD,
                    fieldId = field.fieldId,
                    fieldLabel = field.label,
                    fieldType = field.type,
                    fieldOptions = field.options,
                ),
                CustomTemplateBlock(
                    id = "photo-grid",
                    kind = CustomTemplateBlockKind.PHOTO_GRID,
                    photoCategoryId = "ALL",
                    columns = 2,
                ),
            ),
        )
        val templateStore = TemplateDocumentStore(File(context.cacheDir, "v3-row-template-$testId"))
        val templateMetadata = templateStore.save("Inspeksi Gudang Tabel", document, sourceKind = "IN_APP")
        val pinnedTemplate = templateStore.loadPinnedRevision(
            templateMetadata.id,
            templateMetadata.contentRevision,
            templateMetadata.schemaVersion,
            templateMetadata.contentSha256,
        )
        val watermark = ReportPhotoWatermarkConfigV1()
        val report = ReportDraft(
            id = reportId,
            templateId = templateMetadata.id,
            templateSchemaVersion = templateMetadata.schemaVersion,
            templateContentRevision = templateMetadata.contentRevision,
            templateDefinitionSha256 = templateMetadata.contentSha256,
            templateName = templateMetadata.name,
            title = "Laporan Inspeksi Gudang A",
            jobDate = "2026-10-29",
            staffName = "Budi Santoso",
            locationText = "Gudang A, Palembang",
            status = "DRAFT",
            createdAtEpochMs = 1_800_000_000_000,
            updatedAtEpochMs = 1_800_000_000_100,
            revision = 1,
            deleteState = "ACTIVE",
            photoWatermarkConfigVersion = watermark.version,
            photoWatermarkConfigJson = ReportPhotoWatermarkConfigJson.encode(watermark),
            allowDeviceGps = false,
            readExifGps = false,
            watermarkGps = false,
            projectId = null,
        )
        val photo = PhotoEntity(
            id = "fixture-$testId",
            reportId = reportId,
            sourceRelativePath = sourceFile.relativeTo(context.filesDir).invariantSeparatorsPath,
            sourceKind = "PICKER_IMPORT",
            sourceSha256 = sourceHash,
            mimeType = "image/jpeg",
            byteSize = sourceFile.length(),
            pixelWidth = 800,
            pixelHeight = 600,
            captureTimeUtcEpochMs = 1_800_000_000_000,
            importedAtEpochMs = 1_800_000_000_100,
            orientationDegrees = 0,
            sortOrder = 0,
            processingStatus = "DERIVATIVE_READY",
            categoryId = "ALL",
            caption = "Area Masuk",
            layoutPlacementJson = PhotoPlacementJson.encode(PhotoPlacementV1()),
        )
        val rowValues = mapOf(
            field.fieldId to """[["Ganti filter","Selesai"],["Ukur tekanan","Normal"]]""",
        )
        val compilation = ReportPreviewCompiler.compile(
            report = report,
            orderedPhotos = listOf(photo),
            photoWatermarkConfig = watermark,
            photoPlacements = mapOf(photo.id to PhotoPlacementJson.decode(photo.layoutPlacementJson)),
            customTemplate = pinnedTemplate,
            reportFieldValues = rowValues,
        )
        assertTrue("The product preview must compile", !compilation.isBlocking)
        val text = compilation.plan!!.pages.flatMap { it.elements }
            .filterIsInstance<LayoutElement.Text>().map { it.text }
        assertTrue(text.contains("Item"))
        assertTrue(text.contains("Status"))
        assertTrue(text.contains("Ganti filter"))
        assertTrue(text.contains("Ukur tekanan"))

        val databaseName = "v3-repeatable-rows-$testId.db"
        val database = ReportDatabase.open(context, databaseName)
        val exportDirectory = File(context.getExternalFilesDir(null), "v3-repeatable-rows/$testId").apply {
            check(mkdirs())
        }
        try {
            val exporter = ProductPdfExporter(
                context,
                ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, "v3-rows-$testId")),
                PhotoRepository(database, context.filesDir),
            )
            val result = exporter.exportFrozen(compilation, listOf(photo)) { _, _ -> }
            val savedPdf = File(exportDirectory, "report.pdf").apply { result.file.copyTo(this, overwrite = true) }
            assertTrue(savedPdf.isFile && savedPdf.length() > 0L)
            ParcelFileDescriptor.open(savedPdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    assertEquals(compilation.plan!!.pages.size, renderer.pageCount)
                    for (index in 0 until renderer.pageCount) {
                        renderer.openPage(index).use { page ->
                            val bitmap = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                            try {
                                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                val png = File(exportDirectory, "page-${index + 1}.png")
                                png.outputStream().use { output ->
                                    check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
                                }
                                assertTrue(png.length() > 0L)
                            } finally {
                                bitmap.recycle()
                            }
                        }
                    }
                }
            }
            assertEquals(sourceHash, sha256(sourceFile))
            publishEvidence(savedPdf, "repeatable-rows-$testId.pdf", "application/pdf")
            publishEvidence(
                File(exportDirectory, "page-1.png"),
                "repeatable-rows-$testId-page-1.png",
                "image/png",
            )
        } finally {
            database.close()
            context.deleteDatabase(databaseName)
            File(context.cacheDir, "fotolapor-exports/$reportId").deleteRecursively()
        }
    }

    private fun publishEvidence(file: File, displayName: String, mimeType: String) {
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(
                MediaStore.MediaColumns.RELATIVE_PATH,
                "${Environment.DIRECTORY_DOWNLOADS}/FotoLapor-V3",
            )
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = requireNotNull(
            context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values),
        ) { "Unable to create emulator evidence artifact $displayName" }
        try {
            context.contentResolver.openOutputStream(uri, "w").use { output ->
                requireNotNull(output) { "Unable to open evidence output $displayName" }
                file.inputStream().use { input -> input.copyTo(output) }
            }
            val published = context.contentResolver.update(
                uri,
                ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                null,
                null,
            )
            assertEquals("Evidence artifact should be published", 1, published)
        } catch (failure: Throwable) {
            context.contentResolver.delete(uri, null, null)
            throw failure
        }
    }

    private fun sha256(file: File): String = MessageDigest.getInstance("SHA-256")
        .digest(file.readBytes()).joinToString("") { "%02x".format(it) }
}
