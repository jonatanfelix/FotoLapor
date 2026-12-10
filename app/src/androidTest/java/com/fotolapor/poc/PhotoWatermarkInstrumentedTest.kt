package com.fotolapor.poc

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.docx.TemplateDocument
import com.fotolapor.poc.docx.TokenBlock
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.layout.LayoutPlanner
import com.fotolapor.poc.layout.LayoutRect
import com.fotolapor.poc.layout.renderedBounds
import com.fotolapor.poc.pdf.PdfExportEngine
import com.fotolapor.poc.watermark.PhotoWatermarkConfig
import com.fotolapor.poc.watermark.PhotoWatermarkCorner
import com.fotolapor.poc.watermark.PhotoWatermarkMetadata
import com.fotolapor.poc.watermark.PhotoWatermarkRenderer
import com.fotolapor.poc.watermark.PhotoWatermarkStyle
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigJson
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.security.MessageDigest

@RunWith(AndroidJUnit4::class)
class PhotoWatermarkInstrumentedTest {
    @Test fun watermarkChangesOnlyTranslucentGlyphPixelsAndScalesWithPhoto() {
        for (width in listOf(160, 960)) {
            val height = width * 4 / 3
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            try {
                bitmap.eraseColor(Color.TRANSPARENT)
                PhotoWatermarkRenderer.draw(
                    Canvas(bitmap),
                    LayoutRect(0f, 0f, width.toFloat(), height.toFloat()),
                    listOf("2026-11-18", "16:14"),
                )
                var top = height
                var bottom = -1
                var right = -1
                var left = width
                var ink = 0
                for (y in height * 3 / 4 until height) {
                    for (x in 0 until width) {
                        val alpha = Color.alpha(bitmap.getPixel(x, y))
                        if (alpha == 0) continue
                        assertTrue("Even solid glyph strokes must remain translucent", alpha < 220)
                        ink++
                        left = minOf(left, x)
                        top = minOf(top, y)
                        bottom = maxOf(bottom, y)
                        right = maxOf(right, x)
                    }
                }
                assertTrue("Visible watermark on a ${width}px photo", bottom - top >= width * .03f)
                assertTrue("No panel behind the glyphs", ink < (right - left + 1) * (bottom - top + 1) * .78f)
                assertTrue("Stamp leaves the right edge of the photo untouched", right < width * .90f)
                assertTrue("Stamp leaves an inset below the text", bottom < height - 1)
            } finally {
                bitmap.recycle()
            }
        }
    }

    @Test fun persistedStyleMovesWatermarkAndChangesItsPeakOpacity() {
        val bitmap = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888)
        try {
            fun peakAlpha(opacity: Int): Int {
                bitmap.eraseColor(Color.TRANSPARENT)
                val config = ReportPhotoWatermarkConfigV1(
                    style = PhotoWatermarkStyle(opacity, PhotoWatermarkCorner.TOP_RIGHT),
                )
                val restored = ReportPhotoWatermarkConfigJson.decode(ReportPhotoWatermarkConfigJson.encode(config))
                PhotoWatermarkRenderer.draw(
                    Canvas(bitmap), LayoutRect(0f, 0f, 320f, 240f), listOf("Foto"), restored.style,
                )
                var peak = 0
                for (y in 0 until bitmap.height) {
                    for (x in 0 until bitmap.width) {
                        val alpha = Color.alpha(bitmap.getPixel(x, y))
                        if (alpha == 0) continue
                        assertTrue("Only the selected top-right corner should have ink", x > 240 && y < 42)
                        peak = maxOf(alpha, peak)
                    }
                }
                return peak
            }
            val low = peakAlpha(25)
            val high = peakAlpha(70)
            assertTrue("Opacity control must visibly change the glyphs without becoming opaque", low in 40..100 && high in 160..215)
        } finally {
            bitmap.recycle()
        }
    }

    @Test fun frozenReportSnapshotIsSharedByPreviewAndPdfAndBrandingIsIndependent() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        assertFalse(
            "FotoLapor must not require Internet for the local render path",
            context.packageManager.checkPermission(
                android.Manifest.permission.INTERNET,
                context.packageName
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        )
        val evidence = File(
            checkNotNull(context.getExternalFilesDir(null)),
            "docx-p05-watermark-${SystemClock.elapsedRealtime()}"
        ).apply { check(mkdirs()) }
        val inputs = File(evidence, "test-inputs").apply { check(mkdirs()) }
        val fixture = PhotoFixture.create(inputs, count = 1)
        val sourceFile = fixture.writeJpegs().single()
        val sourceHash = sha256(sourceFile)

        val templateDefaults = PhotoWatermarkConfig(
            enabled = true,
            includeDate = true,
            includeTime = false,
            includeLocation = false,
            includeGps = false,
            includeStaff = false,
            includeJob = false,
            includeNote = false
        )
        val template = TemplateDocument(
            blocks = listOf(TokenBlock.PhotoCategory("BEFORE")),
            scalarTokens = emptySet(),
            unknownTokens = emptyList(),
            photoWatermarkDefaults = templateDefaults
        )
        val photo = fixture.photos.single().copy(
            watermarkMetadata = PhotoWatermarkMetadata(
                date = "2026-10-25",
                time = "09:15",
                location = "Synthetic location",
                gps = "-6.2000,106.8167",
                staff = "QA fixture",
                job = "AC inspection",
                note = "Synthetic note"
            )
        )
        val reportOverride = PhotoWatermarkConfig(
            enabled = true,
            includeDate = false,
            includeTime = true,
            includeLocation = true,
            includeGps = false,
            includeStaff = true,
            includeJob = false,
            includeNote = false,
            style = PhotoWatermarkStyle(55, PhotoWatermarkCorner.TOP_RIGHT),
        )
        val expectedLines = listOf("09:15", "Synthetic location", "QA fixture")
        val plan = LayoutPlanner.create(
            template,
            listOf(photo),
            reportWatermarkOverride = reportOverride
        )
        assertEquals(templateDefaults, template.photoWatermarkDefaults)
        assertEquals(reportOverride, plan.reportWatermarkSnapshot?.config)
        val photoElement = plan.pages.single().elements.filterIsInstance<LayoutElement.Photo>().single()
        assertEquals(expectedLines, photoElement.watermarkLines)
        assertEquals(1, plan.pages.size)

        val page = plan.pages.single()
        var previewWatermarkPixels = 0
        val previewPhoto = checkNotNull(fixture.bitmap(photo))
        val preview = try {
            renderPreview(page, mapOf(photo.id to previewPhoto))
        } finally {
            previewPhoto.recycle()
        }
        try {
            savePng(File(evidence, "preview-watermarked.png"), preview)
            val contentBounds = photoElement.renderedBounds()
            val watermarkBounds = watermarkBounds(contentBounds)
            previewWatermarkPixels = countPixels(preview, watermarkBounds, page.widthPoints, page.heightPoints, bright = true)
            assertTrue("Preview must visibly render the watermark in the selected top-right corner", previewWatermarkPixels > 0)
        } finally {
            preview.recycle()
        }

        val pdf = File(evidence, "report-watermarked.pdf")
        val export = PdfExportEngine.export(context, plan, pdf, fixture::bitmap)
        assertEquals(1, export.pageCount)
        assertTrue(pdf.isFile && pdf.length() > 0L)
        assertTrue("The PDF exporter must recycle its decoded photo", fixture.priorBitmapRecycled)
        val pdfWatermarkPixels = renderAndCount(
            pdf,
            File(evidence, "pdf-watermarked-rendered.png"),
            page,
            watermarkBounds(photoElement.renderedBounds()),
            bright = true,
        )
        assertTrue("PDF must visibly render the same photo watermark", pdfWatermarkPixels > 0)

        val disabledPlan = LayoutPlanner.create(
            template,
            listOf(photo),
            reportWatermarkOverride = reportOverride.copy(enabled = false)
        )
        val disabledPage = disabledPlan.pages.single()
        val disabledPhoto = disabledPage.elements.filterIsInstance<LayoutElement.Photo>().single()
        assertTrue("Disabling photo metadata must remove only the photo overlay", disabledPhoto.watermarkLines.isEmpty())
        val disabledPreview = renderPreview(disabledPage)
        try {
            savePng(File(evidence, "preview-photo-watermark-disabled.png"), disabledPreview)
            assertTrue(
                "Mandatory brand footer must remain in preview when photo watermark is disabled",
                countPixels(disabledPreview, disabledPage.footer, disabledPage.widthPoints,
                    disabledPage.heightPoints) > 0
            )
        } finally {
            disabledPreview.recycle()
        }
        val disabledPdf = File(evidence, "report-photo-watermark-disabled.pdf")
        val disabledExport = PdfExportEngine.export(context, disabledPlan, disabledPdf, fixture::bitmap)
        assertEquals(1, disabledExport.pageCount)
        val footerPixels = renderAndCount(
            disabledPdf,
            File(evidence, "pdf-photo-watermark-disabled.png"),
            disabledPage,
            disabledPage.footer
        )
        assertTrue("Mandatory Generated with FotoLapor footer must remain in PDF", footerPixels > 0)
        assertEquals("Rendering must not modify the preserved JPEG source", sourceHash, sha256(sourceFile))

        File(evidence, "result.json").writeText(JSONObject()
            .put("test", "frozenReportSnapshotIsSharedByPreviewAndPdfAndBrandingIsIndependent")
            .put("apiLevel", android.os.Build.VERSION.SDK_INT)
            .put("internetPermission", false)
            .put("templateWatermarkDefaults", templateDefaults.toString())
            .put("reportOverride", reportOverride.toString())
            .put("resolvedWatermarkLines", expectedLines.joinToString(" | "))
            .put("previewWatermarkPixels", previewWatermarkPixels)
            .put("pdfWatermarkPixels", pdfWatermarkPixels)
            .put("disabledPhotoWatermarkLines", disabledPhoto.watermarkLines.size)
            .put("disabledPlanBrandFooterInkPixels", footerPixels)
            .put("photoSourceSha256Unchanged", true)
            .put("templateDefaultUnchangedAfterOverride", template.photoWatermarkDefaults == templateDefaults)
            .put("watermarkAndBrandingVerified", true)
            .toString(2))
    }

    private fun renderPreview(page: com.fotolapor.poc.layout.LayoutPage, photos: Map<String, Bitmap> = emptyMap()): Bitmap =
        Bitmap.createBitmap(page.widthPoints.toInt(), page.heightPoints.toInt(), Bitmap.Config.ARGB_8888)
            .also { bitmap ->
                val canvas = Canvas(bitmap).apply { drawColor(Color.WHITE) }
                TemplatePagePreviewRenderer.draw(canvas, page, 1f, 1f, emptyMap(), photoBitmaps = photos)
            }

    private fun renderAndCount(
        pdf: File,
        rasterFile: File,
        page: com.fotolapor.poc.layout.LayoutPage,
        bounds: LayoutRect,
        bright: Boolean = false,
    ): Int = ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
        PdfRenderer(descriptor).use { renderer ->
            assertEquals(1, renderer.pageCount)
            renderer.openPage(0).use { pdfPage ->
                val bitmap = Bitmap.createBitmap(pdfPage.width, pdfPage.height, Bitmap.Config.ARGB_8888)
                try {
                    pdfPage.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    savePng(rasterFile, bitmap)
                    countPixels(bitmap, bounds, page.widthPoints, page.heightPoints, bright)
                } finally {
                    bitmap.recycle()
                }
            }
        }
    }

    private fun watermarkBounds(photoBounds: LayoutRect): LayoutRect = LayoutRect(
        photoBounds.left + (photoBounds.right - photoBounds.left) * .65f,
        photoBounds.top + 2f,
        photoBounds.right - 2f,
        photoBounds.top + (photoBounds.bottom - photoBounds.top) * .20f,
    )

    private fun countPixels(bitmap: Bitmap, bounds: LayoutRect, pageWidth: Float, pageHeight: Float, bright: Boolean = false): Int {
        val scaleX = bitmap.width / pageWidth
        val scaleY = bitmap.height / pageHeight
        val left = (bounds.left * scaleX).toInt().coerceIn(0, bitmap.width - 1)
        val right = (bounds.right * scaleX).toInt().coerceIn(left + 1, bitmap.width)
        val top = (bounds.top * scaleY).toInt().coerceIn(0, bitmap.height - 1)
        val bottom = (bounds.bottom * scaleY).toInt().coerceIn(top + 1, bitmap.height)
        var count = 0
        for (y in top until bottom) {
            for (x in left until right) {
                val color = bitmap.getPixel(x, y)
                if (bright) {
                    if (Color.red(color) in 48..215) count++
                } else if (Color.red(color) < 160 && Color.green(color) < 160 && Color.blue(color) < 160) {
                    count++
                }
            }
        }
        return count
    }

    private fun savePng(file: File, bitmap: Bitmap) {
        file.outputStream().use { output -> check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) }
    }

    private fun sha256(file: File): String = MessageDigest.getInstance("SHA-256")
        .digest(file.readBytes()).joinToString("") { "%02x".format(it) }
}
