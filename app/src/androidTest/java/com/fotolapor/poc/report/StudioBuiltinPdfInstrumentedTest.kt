package com.fotolapor.poc.report

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.layout.LayoutPhoto
import com.fotolapor.poc.layout.LayoutPlanner
import com.fotolapor.poc.layout.renderedBounds
import com.fotolapor.poc.pdf.PdfExportEngine
import com.fotolapor.poc.watermark.PhotoWatermarkMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Render every page through the production PDF writer and read it back using Android's PDF engine.
 * Pull Android/data/com.fotolapor.poc/files/studio-builtin-qa for side-by-side visual checks.
 * PNGs are test rasterizations of that PDF, not an additional user export format.
 */
@RunWith(AndroidJUnit4::class)
class StudioBuiltinPdfInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun eightRealDocumentsRenderAllPhotosOnA4() {
        val dir = File(requireNotNull(context.getExternalFilesDir(null)), "studio-builtin-qa")
        assertTrue(dir.isDirectory || dir.mkdirs())
        assertEquals(8, BuiltInTemplates.all.size)
        for (template in BuiltInTemplates.all) {
            val values = mapOf(
                "JUDUL" to template.name,
                "TANGGAL" to "12 Desember 2026",
                "PETUGAS" to "Tim uji",
                "LOKASI" to "Gedung A, lantai 2",
                "CATATAN" to "Data simulasi untuk peninjauan desain. Foto dan identitas hanya contoh.",
            )
            val doc = ReportPreviewCompiler.builtInTemplateDocument(template, values, sampleData = false)
            val sources = List(9) { index ->
                val categories = template.photoCategoryIds
                val category = categories[index % categories.size]
                LayoutPhoto(
                    id = index.toString(), category = category,
                    widthPixels = if (index % 3 == 1) 360 else 480,
                    heightPixels = if (index % 3 == 0) 360 else 480,
                    caption = "Titik ${index + 1} · " + when (category) {
                        "BEFORE" -> "Kondisi awal"
                        "AFTER" -> "Hasil akhir"
                        "PROCESS" -> "Saat dikerjakan"
                        else -> "Hasil pemeriksaan"
                    },
                    watermarkMetadata = PhotoWatermarkMetadata(date = "2026-12-12", time = "08:10"),
                    pairId = if (category == "BEFORE" || category == "AFTER") "pasang-${index / categories.size}" else null,
                )
            }
            val plan = LayoutPlanner.create(
                template = doc, photos = sources, scalarValues = values,
                reportFieldValues = mapOf(
                    "ac-keluhan" to "Aliran udara lemah", "ac-tindakan" to "Saringan dibersihkan",
                    "ac-hasil" to "Aliran kembali normal", "sales-tujuan" to "Ukur area pemasangan",
                    "progress-capaian" to "Pengukuran selesai", "maintenance-asset" to "Pompa utama",
                    "inspection-area" to "Area penyimpanan",
                ),
            )
            val name = template.layoutId
            val pdf = File(dir, "$name.pdf")
            val seen = mutableListOf<String>()
            val export = PdfExportEngine.export(context, plan, pdf) { photo ->
                seen += photo.id
                syntheticPanel(photo)
            }
            assertEquals("$name: omitted or repeated photo", sources.map { it.id }.sorted(), seen.sorted())
            assertEquals(name, plan.pages.size, export.pageCount)
            assertTrue("$name: expected continuation pages", export.pageCount > 1)
            ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
                PdfRenderer(fd).use { renderer ->
                    assertEquals(name, plan.pages.size, renderer.pageCount)
                    for (index in plan.pages.indices) renderer.openPage(index).use { page ->
                        val label = "$name page ${index + 1}"
                        assertEquals(label, 595, page.width)
                        assertEquals(label, 842, page.height)
                        val image = Bitmap.createBitmap(page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888)
                        try {
                            image.eraseColor(Color.WHITE)
                            page.render(image, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            File(dir, "$name-${index + 1}.png").outputStream().use { out ->
                                assertTrue(label, image.compress(Bitmap.CompressFormat.PNG, 100, out))
                            }
                            for (photo in plan.pages[index].elements.filterIsInstance<LayoutElement.Photo>()) {
                                val bounds = photo.renderedBounds()
                                val x = (bounds.left + bounds.right).roundToInt()
                                val y = (bounds.top + bounds.bottom).roundToInt()
                                val sampled = image.getPixel(x, y)
                                val expected = panelColor(photo.photo.id.toInt())
                                val difference = maxOf(
                                    abs(Color.red(sampled) - Color.red(expected)),
                                    abs(Color.green(sampled) - Color.green(expected)),
                                    abs(Color.blue(sampled) - Color.blue(expected)),
                                )
                                assertTrue("$label: missing/wrong image at ${photo.photo.id}: $difference", difference <= 22)
                                assertTrue("$label: missing date on ${photo.photo.id}", photo.watermarkLines.any { "2026-12-12" in it })
                            }
                        } finally {
                            image.recycle()
                        }
                    }
                }
            }
        }
    }

    // Unique center color per photo catches swapped bitmaps even when the planner IDs are right.
    private fun panelColor(i: Int) = Color.rgb(40 + (i % 3) * 65, 70 + (i / 3) * 50, 105)

    private fun syntheticPanel(photo: LayoutPhoto): Bitmap {
        val bitmap = Bitmap.createBitmap(photo.widthPixels, photo.heightPixels, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val w = bitmap.width.toFloat()
        val h = bitmap.height.toFloat()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        canvas.drawColor(Color.rgb(213, 228, 225))
        paint.color = Color.rgb(237, 177, 105)
        canvas.drawCircle(w * .78f, h * .19f, w * .08f, paint)
        paint.color = Color.rgb(46, 60, 55)
        canvas.drawRect(0f, h * .68f, w, h, paint)
        paint.color = panelColor(photo.id.toInt())
        canvas.drawRect(w * .08f, h * .29f, w * .89f, h * .78f, paint)
        paint.color = Color.WHITE
        paint.textSize = w * .125f
        paint.isFakeBoldText = true
        canvas.drawText("0${photo.id.toInt() + 1}", w * .13f, h * .56f, paint)
        return bitmap
    }
}
