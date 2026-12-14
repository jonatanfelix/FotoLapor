package com.fotolapor.poc.report

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fotolapor.poc.TemplatePagePreviewRenderer
import com.fotolapor.poc.docx.TemplateDocument
import com.fotolapor.poc.docx.TokenBlock
import com.fotolapor.poc.layout.*
import com.fotolapor.poc.pdf.PdfExportEngine
import com.fotolapor.poc.report.data.*
import com.fotolapor.poc.watermark.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Real repository, renderer, Preview and PDF. The gray camera frame makes logo colors unambiguous. */
@RunWith(AndroidJUnit4::class)
class HistoricalLogoInstrumentedTest {
    private val app = ApplicationProvider.getApplicationContext<Context>()

    private fun swatch(color: Int, width: Int, height: Int, format: Bitmap.CompressFormat): ByteArray {
        val image = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        return try {
            image.eraseColor(color)
            ByteArrayOutputStream().use { data ->
                check(image.compress(format, 98, data))
                data.toByteArray()
            }
        } finally { image.recycle() }
    }

    private fun config(color: Int, corner: PhotoWatermarkCorner) = ReportPhotoWatermarkConfigV1(
        includeDate = false,
        style = PhotoWatermarkStyle.FIELD.copy(
            catalogLayout = true, corner = corner, logoSize = 20,
            logoPngBase64 = Base64.encodeToString(swatch(color, 48, 48, Bitmap.CompressFormat.PNG), Base64.NO_WRAP),
        ),
    )

    private fun assertMarks(label: String, bitmap: Bitmap, old: Boolean, current: Boolean) {
        val row = IntArray(bitmap.width)
        var pink = 0
        var green = 0
        for (y in 0 until bitmap.height) {
            bitmap.getPixels(row, 0, row.size, 0, y, row.size, 1)
            for (c in row) {
                if (Color.red(c) > 190 && Color.blue(c) > 190 && Color.green(c) < 70) pink++
                if (Color.green(c) > 190 && Color.red(c) < 70 && Color.blue(c) < 70) green++
            }
        }
        assertEquals("$label: old logo ($pink px)", old, pink > 20)
        assertEquals("$label: new logo ($green px)", current, green > 20)
    }

    @Test fun sealedLogoDoesNotChangeWhenAReportLogoIsReplaced() = runBlocking {
        val key = "qa-historical-logo-" + UUID.randomUUID()
        val dir = File(app.cacheDir, key).apply { check(mkdirs()) }
        val db = ReportDatabase.open(app, "$key.db")
        val repo = PhotoRepository(db, dir)
        try {
            repo.quickPhotoDraft()
            val markA = config(Color.MAGENTA, PhotoWatermarkCorner.BOTTOM_LEFT)
            val markB = config(Color.GREEN, PhotoWatermarkCorner.TOP_RIGHT)
            repo.updatePhotoWatermarkSettings(QUICK_PHOTO_ID, markA, false, false, false)
            val writer = PhotoRepository(db, dir)
            val original = try {
                val frame = writer.createCaptureTempFile().apply {
                    writeBytes(swatch(Color.GRAY, 640, 480, Bitmap.CompressFormat.JPEG))
                }
                writer.commitCapturedFile(QUICK_PHOTO_ID, frame, stampExampleTime(),
                    frozenWatermarkConfig = markA, frozenWatermarkLines = emptyList()).photo
            } finally { writer.finishSealing().join() }
            val proof = checkNotNull(repo.evidenceForPhoto(original.id))
            assertEquals("SEALED", proof.state)
            repo.updatePhotoWatermarkSettings(QUICK_PHOTO_ID, markB, false, false, false)
            val updated = repo.loadPhotoWatermarkSettings(QUICK_PHOTO_ID).config
            assertEquals(markB, updated)
            val ids = repo.preStampedPhotoIdsForReport(QUICK_PHOTO_ID)
            assertTrue(original.id in ids)
            val options = ReportDesignCatalog.apply(
                AutoLaporSnapshot(), ReportDesignCatalog.forFamily(WORK_FORMAT).first(), ReportGrid.SINGLE,
            )
            val fields = mapOf("JUDUL" to "Unit 01", "TANGGAL" to "12 Desember 2026")
            val auto = ReportPreviewCompiler.builtInTemplateDocument(
                BuiltInTemplates.auto.single { it.id == options.templateId }, fields, sampleData = false,
            )
            val manual = TemplateDocument(
                blocks = listOf(TokenBlock.PhotoCategory("BEFORE")),
                scalarTokens = emptySet(), unknownTokens = emptyList(),
            )
            for (job in listOf(false, true)) {
                for (state in listOf("sealed", "logo-only", "off")) {
                    val tag = (if (job) "auto" else "manual") + "-$state"
                    val real = state == "sealed"
                    val paint = state == "logo-only"
                    val style = updated.copy(enabled = state != "off").rendererConfig(false)
                    val slot = LayoutPhoto(if (real) original.id else "unsealed", if (job) "PROCESS" else "BEFORE", 640, 480)
                    val plan = if (job) LayoutPlanner.composeAutoLapor(
                        auto, options, listOf(slot), fields, reportWatermarkOverride = style, preStampedPhotoIds = ids,
                    ) else LayoutPlanner.create(
                        manual, listOf(slot), reportWatermarkOverride = style, preStampedPhotoIds = ids,
                    )
                    val page = plan.pages.single()
                    val tile = page.elements.filterIsInstance<LayoutElement.Photo>().single()
                    assertEquals(tag, paint, tile.drawReportWatermark)
                    assertTrue(tag, tile.watermarkLines.isEmpty())

                    fun gray() = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.GRAY) }
                    val input = if (real) checkNotNull(repo.previewBitmap(original, 1200)) else gray()
                    val preview = Bitmap.createBitmap(page.widthPoints.toInt(), page.heightPoints.toInt(), Bitmap.Config.ARGB_8888)
                    try {
                        TemplatePagePreviewRenderer.draw(Canvas(preview), page, 1f, 1f, emptyMap(),
                            photoBitmaps = mapOf(slot.id to input))
                        assertMarks("$tag preview", preview, real, paint)
                    } finally { input.recycle(); preview.recycle() }

                    val output = File(dir, "$tag.pdf")
                    PdfExportEngine.export(app, plan, output) {
                        if (real) repo.exportBitmapForPdf(original, 1200) else gray()
                    }
                    ParcelFileDescriptor.open(output, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                        PdfRenderer(descriptor).use { renderer ->
                            renderer.openPage(0).use { pdfPage ->
                                val raster = Bitmap.createBitmap(pdfPage.width, pdfPage.height, Bitmap.Config.ARGB_8888)
                                try {
                                    pdfPage.render(raster, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                    assertMarks("$tag PDF", raster, real, paint)
                                } finally { raster.recycle() }
                            }
                        }
                    }
                }
            }
            assertEquals(proof, repo.evidenceForPhoto(original.id))
            assertEquals(PhotoEvidenceSeal.Status.INTACT_UNKNOWN_SIGNER,
                repo.verifyEvidence(original.id, emptySet())?.status)
        } finally {
            repo.finishSealing().join()
            db.close()
            app.deleteDatabase("$key.db")
            dir.deleteRecursively()
        }
        Unit
    }
}