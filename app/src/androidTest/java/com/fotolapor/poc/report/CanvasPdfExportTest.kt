package com.fotolapor.poc.report

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.TemplatePagePreviewRenderer
import com.fotolapor.poc.docx.CanvasElement
import com.fotolapor.poc.docx.CanvasElementKind
import com.fotolapor.poc.docx.CanvasFontFamily
import com.fotolapor.poc.docx.CanvasTypography
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.layout.LayoutPlanner
import com.fotolapor.poc.pdf.PdfExportEngine
import com.fotolapor.poc.template.CustomTemplateBlock
import com.fotolapor.poc.template.CustomTemplateBlockKind
import com.fotolapor.poc.template.CustomTemplateDocumentFactory
import com.fotolapor.poc.template.TemplateDocumentStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

/**
 * Takes the template the UI just saved (same app storage), exports a real PDF with the production
 * engine and proves the free-form page reached the PDF: its text frame sits at the nudged position.
 */
@RunWith(AndroidJUnit4::class)
class CanvasPdfExportTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun customCanvasTypographySurvivesSavingAndDrawsInPreviewAndPdf() {
        val directory = File(context.cacheDir, "canvas-type-${UUID.randomUUID()}").apply { check(mkdir()) }
        try {
            val typography = CanvasTypography(
                fontFamily = CanvasFontFamily.MONOSPACE,
                fontSizePt = 32f,
                bold = true,
                italic = true,
                underline = true,
            )
            val text = CanvasElement(
                "styled", CanvasElementKind.TEXT, 48f, 64f, 200f, 56f,
                text = "Lapor", typography = typography,
            )
            val box = CanvasElement("box", CanvasElementKind.BOX, 48f, 144f, 100f, 20f, fillColor = Color.GREEN)
            val elements = listOf(text, box)
            val document = CustomTemplateDocumentFactory.create(
                listOf(CustomTemplateBlock("canvas", CustomTemplateBlockKind.CANVAS, canvasElements = elements)),
            )
            val store = TemplateDocumentStore(directory)
            val saved = store.save("Tipografi kanvas", document)
            val loaded = store.load(saved.id)
            assertEquals(elements, loaded.canvasPages.single().elements)

            val plan = LayoutPlanner.create(loaded, emptyList())
            val page = plan.pages.single()
            assertEquals(typography, page.elements.filterIsInstance<LayoutElement.Text>().single().canvasTypography)

            val preview = Bitmap.createBitmap(page.widthPoints.toInt(), page.heightPoints.toInt(), Bitmap.Config.ARGB_8888)
            try {
                TemplatePagePreviewRenderer.draw(Canvas(preview), page, 1f, 1f, emptyMap())
                assertTrue("Preview renders the underline", longestInkRun(preview) > 60)
            } finally {
                preview.recycle()
            }

            val file = File(directory, "typography.pdf")
            PdfExportEngine.export(context, plan, file) { null }
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    renderer.openPage(0).use { rendered ->
                        val bitmap = Bitmap.createBitmap(rendered.width, rendered.height, Bitmap.Config.ARGB_8888)
                        try {
                            bitmap.eraseColor(Color.WHITE)
                            rendered.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            assertTrue("PDF renders the underline", longestInkRun(bitmap) > 60)
                        } finally {
                            bitmap.recycle()
                        }
                    }
                }
            }
        } finally {
            directory.deleteRecursively()
        }
    }

    // This unadorned BODY frame contains no rule; only the underline spans most of the word.
    private fun longestInkRun(bitmap: Bitmap): Int {
        var longest = 0
        for (y in 64 until 120) {
            var run = 0
            for (x in 48 until 248) {
                run = if (Color.red(bitmap.getPixel(x, y)) < 200) run + 1 else 0
                longest = maxOf(longest, run)
            }
        }
        return longest
    }

    @Test
    fun savedCanvasPageReachesThePdfAtItsNudgedPosition() {
        val directory = File(context.cacheDir, "canvas-pdf-${UUID.randomUUID()}").apply { check(mkdir()) }
        try {
            val elements = listOf(
                CanvasElement("title", CanvasElementKind.TEXT, 56f, 64f, 400f, 44f, text = "BRIEF UI TEST"),
                CanvasElement("body", CanvasElementKind.TEXT, 48f, 120f, 300f, 60f, text = "Isi dokumen kampanye"),
            )
            val document = CustomTemplateDocumentFactory.create(
                listOf(CustomTemplateBlock("canvas", CustomTemplateBlockKind.CANVAS, canvasElements = elements)),
            )
            val store = TemplateDocumentStore(directory)
            store.save("Kanvas PDF mandiri", document)
            val loaded = store.load(store.list().single().id)
            assertEquals(elements, loaded.canvasPages.single().elements)

            val plan = LayoutPlanner.create(loaded, emptyList())
            val page = plan.pages.first()
        val texts = page.elements.filterIsInstance<LayoutElement.Text>()
        val title = texts.first { it.text.contains("BRIEF UI TEST") }
        assertEquals("canvas title nudged right once", 56f, title.bounds.left, 0.5f)
        assertEquals("canvas title nudged down once", 64f, title.bounds.top, 0.5f)
        assertTrue("canvas page holds the free-form text frames", texts.size >= 2)
        assertTrue("canvas page is not a photo grid", page.elements.none { it is LayoutElement.Photo })

        val file = File(context.cacheDir, "canvas-export.pdf")
        val evidenceDir = File(requireNotNull(context.getExternalFilesDir(null)), "canvas-ui").apply { mkdirs() }
        PdfExportEngine.export(context, plan, file) { null }
        file.copyTo(File(evidenceDir, "canvas-export.pdf"), overwrite = true)
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                renderer.openPage(0).use { rendered ->
                    val bitmap = Bitmap.createBitmap(rendered.width, rendered.height, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(Color.WHITE)
                    rendered.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    val scaleY = bitmap.height / page.heightPoints
                    val top = (title.bounds.top * scaleY).toInt()
                    val bottom = (title.bounds.bottom * scaleY).toInt()
                    val left = (title.bounds.left * (bitmap.width / page.widthPoints)).toInt()
                    val right = (title.bounds.right * (bitmap.width / page.widthPoints)).toInt()
                    var ink = 0
                    for (y in top until bottom) for (x in left until minOf(right, bitmap.width)) {
                        if (Color.red(bitmap.getPixel(x, y)) < 200) ink++
                    }
                    val dir = File(requireNotNull(context.getExternalFilesDir(null)), "canvas-ui").apply { mkdirs() }
                    File(dir, "06-canvas-pdf-page1.png").outputStream().use {
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                    }
                    bitmap.recycle()
                    assertTrue("PDF must contain the canvas title at the nudged x=56 ($ink ink px)", ink > 40)
                }
            }
        }
        } finally {
            directory.deleteRecursively()
        }
    }
}
