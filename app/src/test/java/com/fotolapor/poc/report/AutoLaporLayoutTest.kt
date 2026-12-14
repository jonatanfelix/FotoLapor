package com.fotolapor.poc.report

import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.layout.LayoutPhoto
import com.fotolapor.poc.layout.LayoutPlan
import com.fotolapor.poc.layout.LayoutPlanner
import com.fotolapor.poc.layout.LayoutTextStyle
import com.fotolapor.poc.layout.composeAutoLapor
import com.fotolapor.poc.layout.renderedBounds
import com.fotolapor.poc.report.data.AutoLaporSnapshot
import com.fotolapor.poc.report.data.INSPECTION_FORMAT
import com.fotolapor.poc.report.data.INSPECTION_STAGES
import com.fotolapor.poc.report.data.PAIR_FORMAT
import com.fotolapor.poc.report.data.PAIR_STAGES
import com.fotolapor.poc.report.data.SERVICE_STAGES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoLaporLayoutTest {
    private val values = mapOf(
        "JUDUL" to "Perawatan unit AC", "TANGGAL" to "2026-12-12",
        "PETUGAS" to "Teknisi", "LOKASI" to "Ruang Barat", "CATATAN" to "Periksa kembali.",
    )

    private fun photo(i: Int, category: String = "PROCESS", pair: String? = null) =
        LayoutPhoto("f$i", category, if (i % 2 == 0) 1200 else 900, if (i % 2 == 0) 900 else 1200,
            "Bukti $i", pairId = pair)

    private fun plan(
        options: AutoLaporSnapshot,
        photos: List<LayoutPhoto>,
        scalars: Map<String, String> = values,
        stacked: Set<String> = emptySet(),
    ): LayoutPlan {
        val template = BuiltInTemplates.auto.single { it.id == options.templateId }
        val document = ReportPreviewCompiler.builtInTemplateDocument(template, scalars, sampleData = false)
        return LayoutPlanner.composeAutoLapor(document, options, photos, scalars,
            frozenWatermarkLines = photos.associate { it.id to listOf("Bukti " + it.id) },
            preStampedPhotoIds = stacked,
        )
    }

    private fun LayoutPlan.images() = pages.flatMap { it.elements.filterIsInstance<LayoutElement.Photo>() }
    private fun LayoutPlan.text() = pages.flatMap { it.elements.filterIsInstance<LayoutElement.Text>() }
        .joinToString(" ") { it.text }

    @Test fun a4MixedAspectEveryMembershipOnceInEveryDensityAndOrientation() {
        for (perPage in listOf(1, 2, 4)) for (wide in listOf(false, true)) {
            for (count in listOf(1, 10, 25, 50, 100, 300)) {
                val input = List(count) { photo(it) }
                val layout = plan(AutoLaporSnapshot(photosPerPage = perPage, landscape = wide), input)
                assertEquals((count + perPage - 1) / perPage, layout.pages.size)
                assertEquals(input, layout.images().map { it.photo })
                for (page in layout.pages) {
                    assertEquals(wide, page.widthPoints > page.heightPoints)
                    assertTrue(page.showPageNumbers)
                    assertTrue(page.elements.all { it.bounds.bottom <= page.footer.top })
                    val pictures = page.elements.filterIsInstance<LayoutElement.Photo>()
                    assertTrue(pictures.size in 1..perPage)
                    for (block in pictures) {
                        val b = block.renderedBounds()
                        assertEquals(block.photo.widthPixels.toFloat() / block.photo.heightPixels,
                            (b.right - b.left) / (b.bottom - b.top), 0.001f)
                        assertFalse(page.elements.any { other ->
                            val a = other.bounds
                            other !== block && a.bottom > b.top + 0.01f && a.top < b.bottom - 0.01f &&
                                a.left < b.right - 0.01f && a.right > b.left + 0.01f
                        })
                    }
                }
            }
        }
    }

    @Test fun sectionsUseSnapshotOrderWithoutInventingResultsOrRepeatingWatermarks() {
        val options = AutoLaporSnapshot(
            templateId = INSPECTION_FORMAT, stages = INSPECTION_STAGES, company = "Tunas Utama",
            customer = "PelangganA", footerNote = "Dokumen uji", accentHex = "#eeeeee",
        )
        val input = listOf(photo(3, "AFTER"), photo(1, "BEFORE"), photo(6), photo(2), photo(0, "OTHER"))
        val layout = plan(options, input, stacked = setOf("f1"))
        assertEquals(listOf("f1", "f6", "f2", "f3", "f0"), layout.images().map { it.photo.id })
        assertTrue(layout.images().first().watermarkLines.isEmpty())
        assertEquals(listOf("Bukti f6"), layout.images()[1].watermarkLines)
        listOf("LAPORAN INSPEKSI", "Tunas Utama", "Dokumen uji", "PelangganA", "Inspektor:",
            "Dokumentasi", "Temuan", "Tindakan", "Foto tambahan").forEach { assertTrue(it, it in layout.text()) }
        val hidden = plan(options.copy(showMetadata = false), listOf(photo(1)))
        listOf("Tindakan", "PelangganA", "Teknisi", "Ruang Barat", "2026-12-12", "Selesai", "Lulus")
            .forEach { assertFalse(it, it in hidden.text()) }
        val custom = linkedMapOf("AFTER" to "Hasil", "PROCESS" to "Tindakan", "BEFORE" to "Awal")
        val reordered = plan(options.copy(stages = custom), input)
        assertEquals(listOf("f3", "f6", "f2", "f1", "f0"), reordered.images().map { it.photo.id })
    }

    @Test fun pairsStayAdjacentAndAmbiguousAdditionalPhotosAreNeverAssumedToMatch() {
        val options = AutoLaporSnapshot(templateId = PAIR_FORMAT, stages = PAIR_STAGES, photosPerPage = 2)
        val input = listOf(
            photo(3, "AFTER", "p1"), photo(2, "BEFORE", "p2"), photo(1, "BEFORE", "p1"),
            photo(4, "AFTER", "p2"), photo(5, "BEFORE", "p3"), photo(6, "AFTER"),
            photo(7, "BEFORE", "bad"), photo(8, "AFTER", "bad"), photo(9, "AFTER", "bad"), photo(10),
        )
        val layout = plan(options, input)
        assertEquals(listOf("f1", "f3", "f2", "f4"), layout.images().take(4).map { it.photo.id })
        assertEquals(setOf("f5", "f6", "f7", "f8", "f9"), layout.comparisonOverflowPhotoIds.toSet())
        assertEquals(input.size, layout.images().size)
        assertTrue("Foto tambahan" in layout.text())
        for (page in layout.pages.take(2)) {
            val photos = page.elements.filterIsInstance<LayoutElement.Photo>()
            assertEquals(listOf("BEFORE", "AFTER"), photos.map { it.photo.category })
            assertEquals(photos.first().photo.pairId, photos.last().photo.pairId)
            assertTrue(photos.first().bounds.right < photos.last().bounds.left)
        }
        assertTrue(runCatching { plan(options.copy(photosPerPage = 1), input) }.isFailure)
    }

    @Test fun longCaptionsFlowWithoutLosingTheLastWordOrPaintingAnotherPhoto() {
        val words = (1..850).joinToString(" ") { "nomor$it" } + " • TitikAkhir"
        val options = AutoLaporSnapshot(
            stages = SERVICE_STAGES, footerNote = "teks panjang ".repeat(12), photosPerPage = 4,
            landscape = true,
        )
        val layout = plan(options, listOf(photo(0).copy(caption = words), photo(1), photo(2)),
            values + ("CATATAN" to ""))
        val captions = layout.pages.flatMap { page -> page.elements.filterIsInstance<LayoutElement.Text>() }
            .filter { it.style == LayoutTextStyle.CAPTION }.joinToString("") { it.text }
        fun compact(v: String) = v.filterNot(Char::isWhitespace)
        assertTrue("Bukti 1" in captions && "Bukti 2" in captions)
        assertEquals(compact(words), compact(captions.replace("Bukti 1", "").replace("Bukti 2", "")))
        assertTrue(layout.pages.size >= 3)
        assertEquals(listOf("f0", "f1", "f2"), layout.images().map { it.photo.id })
        assertTrue(layout.pages.all { p -> p.elements.all { it.bounds.bottom <= p.footer.top } })
    }

    @Test fun qualityHasRealResolutionStepsWithoutUpscalingSmallSources() {
        val choices = listOf(PdfImageQuality.ECONOMY, PdfImageQuality.STANDARD, PdfImageQuality.HIGH)
        assertEquals(listOf(960, 1312, 1600), choices.map { it.sessionEdge(1600) })
        assertEquals(listOf(1200, 1600, 2400), choices.map { it.sessionEdge(4096) })
        assertEquals(listOf(480, 480, 480), choices.map { it.sessionEdge(480) })
    }
}
