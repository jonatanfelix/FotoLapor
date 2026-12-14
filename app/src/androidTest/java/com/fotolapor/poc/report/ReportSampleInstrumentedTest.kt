package com.fotolapor.poc.report

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.TemplatePagePreviewRenderer
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.report.data.AutoLaporSnapshot
import com.fotolapor.poc.report.data.ReportDesignCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** These are the UI's actual examples, not a second set of mock cover cards. */
@RunWith(AndroidJUnit4::class)
class ReportSampleInstrumentedTest {
    @Test fun printerPresetShowsOnlyPrinterIllustrations() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val preset = com.fotolapor.poc.report.data.WORK_PRESETS.single { it.id == "printer" }
        val media = ReportSampleMedia.load(context, preset.id)
        val example = sampleReport(preset.options, media)
        val photos = example.plan.pages.flatMap { it.elements }.filterIsInstance<LayoutElement.Photo>()
        assertTrue(photos.isNotEmpty())
        assertEquals(setOf("Baki keluaran printer", "Akses kartrid printer"), media.captionSubjects.toSet())
        assertTrue(photos.all { photo -> media.captionSubjects.any { photo.photo.caption.startsWith(it) } })
        assertTrue(example.photos.values.all { it in media.scenes })
        assertTrue(media.scenes.none { it in ReportSampleMedia.load(context).scenes })
    }

    @Test fun everyViewerHasPhotosCaptionsAnotherPageAndNoPrivateData() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val media = ReportSampleMedia.load(context)
        val personal = AutoLaporSnapshot(company = "PRIVATE COMPANY", customer = "PRIVATE CUSTOMER",
            phone = "PRIVATE PHONE", footerNote = "PRIVATE FOOTER")
        for (design in ReportDesignCatalog.all) {
            val options = ReportDesignCatalog.apply(personal, design)
            val example = sampleReport(options, media)
            val pages = example.plan.pages
            assertTrue(design.id, pages.size > 1)
            assertTrue(design.id, example.images.isNotEmpty())
            val elements = pages.flatMap { it.elements }
            val photos = elements.filterIsInstance<LayoutElement.Photo>()
            assertEquals(design.id, example.photos.keys, photos.map { it.photo.id }.toSet())
            assertTrue(design.id, photos.all { it.photo.caption.isNotBlank() })
            val text = elements.filterIsInstance<LayoutElement.Text>().joinToString("\n") { it.text }
            assertFalse(design.id, text.contains("PRIVATE"))
            assertTrue(design.id, text.contains("Contoh", ignoreCase = true))
            val bitmap = Bitmap.createBitmap(600, 860, Bitmap.Config.ARGB_8888)
            try {
                val page = pages.first()
                val scale = minOf(bitmap.width / page.widthPoints, bitmap.height / page.heightPoints)
                TemplatePagePreviewRenderer.draw(Canvas(bitmap), page, scale, scale, example.images,
                    example.photos, 0, pages.size)
                val colors = mutableSetOf<Int>()
                for (x in 0 until bitmap.width step 7) for (y in 0 until bitmap.height step 7) {
                    colors += bitmap.getPixel(x, y)
                }
                assertTrue("Blank example: ${design.id}", colors.size > 100)
            } finally {
                bitmap.recycle()
            }
            val plain = sampleReport(options, media, withBrand = false)
            assertTrue(design.id, plain.images.isEmpty())
            val plainText = plain.plan.pages.flatMap { it.elements }.filterIsInstance<LayoutElement.Text>()
                .joinToString("\n") { it.text }
            assertFalse(design.id, plainText.contains("PRIVATE"))
            assertFalse(design.id, plainText.contains("Ruang Teknik"))
            assertFalse(design.id, plainText.contains("Tim Teknik"))
        }
    }
}
