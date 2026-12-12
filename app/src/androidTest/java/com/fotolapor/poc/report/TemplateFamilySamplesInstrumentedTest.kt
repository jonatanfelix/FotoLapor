package com.fotolapor.poc.report

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fotolapor.poc.pdf.PdfExportEngine
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream

/**
 * OpenSpec C04 R18 evidence: every current built-in revision renders a real PDF
 * through the production engine; page 1 of each is saved as a PNG sample.
 */
@RunWith(AndroidJUnit4::class)
class TemplateFamilySamplesInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test fun everyCurrentBuiltInRendersAPdfSample() {
        val dir = File(requireNotNull(context.getExternalFilesDir(null)), "c04-samples")
            .apply { mkdirs() }
        assertTrue("expected 8 current built-ins", BuiltInTemplates.all.size == 8)
        for (template in BuiltInTemplates.all) {
            val sampleValues = DocxTemplateCandidatePreviewBuilder.builtInSampleValues(template)
            val document = ReportPreviewCompiler.builtInTemplateDocument(
                template = template,
                scalarValues = sampleValues,
                sampleData = false,
            )
            val plan = DocxTemplateCandidatePreviewBuilder.create(
                document,
                scalarValuesOverrides = sampleValues,
            ).layoutPlan
            assertTrue(
                "${template.layoutId} sample must use the selected template's title",
                plan.pages.first().elements.filterIsInstance<com.fotolapor.poc.layout.LayoutElement.Text>()
                    .joinToString(" ") { it.text }.contains(sampleValues.getValue("JUDUL"), ignoreCase = true),
            )
            assertTrue(
                "${template.layoutId} must contain photos",
                plan.pages.any { page -> page.elements.any { it is com.fotolapor.poc.layout.LayoutElement.Photo } },
            )
            val pdf = File(dir, "${template.layoutId}.pdf")
            PdfExportEngine.export(context, plan, pdf) { photo ->
                val seed = photo.id.hashCode()
                val colors = intArrayOf(
                    Color.rgb(120 + (seed and 0x3F), 160, 140),
                    Color.rgb(180, 150 + (seed and 0x1F), 110),
                    Color.rgb(140, 165, 175),
                )
                Bitmap.createBitmap(800, 600, Bitmap.Config.ARGB_8888).apply {
                    for (i in 0 until width * height) {
                        setPixel(i % width, i / width, colors[(i / (width * 60)) % colors.size])
                    }
                }
            }
            assertTrue("${template.layoutId} pdf written", pdf.isFile && pdf.length() > 0)

            ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    assertTrue("${template.layoutId} has pages", renderer.pageCount >= 1)
                    renderer.openPage(0).use { rendered ->
                        val bitmap = Bitmap.createBitmap(
                            rendered.width, rendered.height, Bitmap.Config.ARGB_8888,
                        )
                        try {
                            bitmap.eraseColor(Color.WHITE)
                            rendered.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            FileOutputStream(File(dir, "${template.layoutId}.png")).use { output ->
                                assertTrue(
                                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, output),
                                )
                            }
                        } finally {
                            bitmap.recycle()
                        }
                    }
                }
            }
        }
    }
}
