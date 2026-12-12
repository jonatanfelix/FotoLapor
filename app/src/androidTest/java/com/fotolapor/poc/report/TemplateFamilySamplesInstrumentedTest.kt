package com.fotolapor.poc.report

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import androidx.test.platform.app.InstrumentationRegistry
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
            val document = ReportPreviewCompiler.builtInTemplateDocument(
                template = template,
                scalarValues = DocxTemplateCandidatePreviewBuilder.builtInSampleValues(template),
            )
            val plan = DocxTemplateCandidatePreviewBuilder.create(document).layoutPlan
            assertTrue(
                "${template.layoutId} must contain photos",
                plan.pages.any { page -> page.elements.any { it is com.fotolapor.poc.layout.LayoutElement.Photo } },
            )
            val pdf = File(dir, "${template.layoutId}.pdf")
            val realisticAssets = listOf(
                "realistic/hvac-repair.jpg",
                "realistic/hvac-technician-960.jpg",
                "realistic/electric-meter-960.jpg",
                "realistic/electric-meter-installation-960.jpg",
            )
            PdfExportEngine.export(context, plan, pdf) { photo ->
                val asset = realisticAssets[(photo.id.hashCode() and 0x7FFFFFFF) % realisticAssets.size]
                val decoded = runCatching {
                    InstrumentationRegistry.getInstrumentation().context.assets.open(asset)
                        .use { android.graphics.BitmapFactory.decodeStream(it) }
                }.getOrNull()
                val sample = if (decoded != null && decoded.width > 256) {
                    val scaledHeight = (decoded.height * 256 / decoded.width).coerceAtLeast(1)
                    val scaled = Bitmap.createScaledBitmap(decoded, 256, scaledHeight, true)
                    if (scaled !== decoded) decoded.recycle()
                    scaled
                } else {
                    decoded
                }
                if (sample != null) {
                    sample
                } else {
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
