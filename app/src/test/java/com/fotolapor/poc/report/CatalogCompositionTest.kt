package com.fotolapor.poc.report

import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.layout.LayoutPhoto
import com.fotolapor.poc.layout.LayoutPlan
import com.fotolapor.poc.layout.LayoutPlanner
import com.fotolapor.poc.layout.LayoutTextStyle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogCompositionTest {
    private val details = mapOf(
        "JUDUL" to "Servis aset kantor",
        "PETUGAS" to "Rini",
        "TANGGAL" to "2026-12-12",
        "LOKASI" to "Ruang 1",
        "CATATAN" to "Catatan terakhir",
    )

    private fun current(id: String) = BuiltInTemplates.all.single { it.id == "builtin.$id" }
    private fun photo(index: Int, caption: String = "Caption $index") =
        LayoutPhoto("p$index", "ALL", 1200, 900, caption)

    private fun render(
        template: BuiltInTemplate,
        photos: List<LayoutPhoto> = emptyList(),
        fields: Map<String, String> = emptyMap(),
        values: Map<String, String> = details,
    ): LayoutPlan {
        val document = ReportPreviewCompiler.builtInTemplateDocument(template, values, sampleData = false)
        return LayoutPlanner.create(document, photos, values, reportFieldValues = fields)
    }

    private fun text(plan: LayoutPlan) = plan.pages.flatMap { page ->
        page.elements.filterIsInstance<LayoutElement.Text>().map { it.text }
    }

    @Test fun previousCatalogHashesAndHeroGeometryStillResolve() {
        val prior = listOf(
            Triple("sales", 2, "ab1be175c9a66c829e6034a9d5dab0cd234ef2a0513c47d1e3a396ceb72668f3"),
            Triple("inspection", 2, "0845bb6788cb7a1d216b5dc7653206bf1eedbaa344ca00e455954154a1971adb"),
            Triple("maintenance", 2, "50701b6aba39bdadefc43c6c3511d84502e4cee0991b62750dcea0b58e479562"),
            Triple("general", 3, "c07059af6ee893bb6a7ae1421ad1a1dca88fdbc2a88bf5562299d5c7d8a6479c"),
        )
        for ((name, revision, hash) in prior) {
            val old = requireNotNull(BuiltInTemplates.resolve("builtin.$name", revision, hash))
            val new = current(name)
            val rimba = BuiltInTemplates.allRevisions.single {
                it.id == old.id && it.contentRevision == revision + 1
            }
            assertEquals(rimba, BuiltInTemplates.resolve(old.id, revision + 1, rimba.sha256))
            assertTrue(ReportPreviewCompiler.builtInTemplateDocument(rimba, details).photoCompositionV2)
            assertEquals(revision + 2, new.contentRevision)
            assertFalse(ReportPreviewCompiler.builtInTemplateDocument(old, details).photoCompositionV2)
            assertTrue(ReportPreviewCompiler.builtInTemplateDocument(new, details).photoCompositionV2)
            if (name != "maintenance") {
                val plan = render(old, List(3) { photo(it) })
                val elements = plan.pages.flatMap { it.elements }
                val hero = elements.filterIsInstance<LayoutElement.Photo>().single { it.photo.id == "p0" }
                assertEquals(200f, hero.bounds.bottom - hero.bounds.top, 0.01f)
                val firstRailCaption = elements.filterIsInstance<LayoutElement.Text>().single { it.text == "Caption 1" }
                assertEquals(hero.bounds.bottom + 8f, firstRailCaption.bounds.top, 0.01f)
            }
        }
    }

    @Test fun maintenanceMetadataNeverMasqueradesAsAnAssetRow() {
        val maintenance = current("maintenance")
        val empty = render(maintenance)
        assertFalse(empty.pages.flatMap { it.elements }.any { it is LayoutElement.TableCell })
        val labels = text(empty)
        assertTrue("Petugas:" in labels && "Rini" in labels)
        assertTrue("Tanggal:" in labels && "2026-12-12" in labels)
        assertTrue("Lokasi:" in labels && "Ruang 1" in labels)
        assertFalse(labels.any { it.startsWith("Aset:") || it == "DOKUMENTASI KONDISI" })
        val fields = mapOf(
            "maintenance-asset" to "Pompa 2",
            "maintenance-condition" to "Filter kotor",
            "maintenance-action" to "Filter diganti",
            "maintenance-status" to "Selesai",
        )
        val complete = text(render(maintenance, listOf(photo(1)), fields))
        assertTrue("Aset:" in complete && "Pompa 2" in complete)
        assertTrue("Kondisi:" in complete && "Filter kotor" in complete)
        assertTrue("Tindakan:" in complete && "Filter diganti" in complete)
        assertTrue("Status:" in complete && "Selesai" in complete)
        assertTrue("DOKUMENTASI KONDISI" in complete)
    }

    @Test fun captionsSitUnderTheirOwnRailImagesBeforeTheNextOne() {
        for (name in listOf("sales", "inspection", "general")) {
            val photos = List(3) { photo(it) }
            val plan = render(current(name), photos)
            val page = plan.pages.single { p -> p.elements.any { it is LayoutElement.Photo } }
            val images = page.elements.filterIsInstance<LayoutElement.Photo>()
            assertEquals(photos, images.map { it.photo })
            val captions = page.elements.filterIsInstance<LayoutElement.Text>()
                .filter { it.style == LayoutTextStyle.CAPTION }
            for (image in images) {
                val caption = captions.single { it.text == image.photo.caption }
                assertEquals(image.bounds.left, caption.bounds.left, 0.01f)
                assertEquals(image.bounds.right, caption.bounds.right, 0.01f)
                assertTrue(caption.bounds.top >= image.bounds.bottom)
                assertTrue(caption.bounds.top - image.bounds.bottom <= 8.01f)
            }
            assertTrue(captions.single { it.text == "Caption 1" }.bounds.bottom < images[2].bounds.top)
        }
    }

    @Test fun aShortSummaryNeverBecomesTheLastPageAfterTheGallery() {
        val photos = List(20) { photo(it) }
        val plan = render(current("general"), photos)
        assertTrue(plan.pages.size > 1)
        assertTrue(plan.pages.first().elements.any {
            it is LayoutElement.Text && it.text == "Catatan terakhir"
        })
        assertTrue(plan.pages.last().elements.any { it is LayoutElement.Photo })
        assertEquals(photos, plan.pages.flatMap { it.elements.filterIsInstance<LayoutElement.Photo>() }.map { it.photo })
        val noNotes = text(render(current("general"), values = details - "CATATAN"))
        assertFalse(noNotes.any { it.startsWith("Ringkasan") || it == "BUKTI PEKERJAAN" })
    }

    @Test fun longRailCaptionFlowsAcrossPagesWithoutLosingTheTailOrRepeatingPhotos() {
        val caption = "x".repeat(1900) + "TAIL"
        val photos = listOf(photo(0, ""), photo(1, caption), photo(2, ""))
        val plan = render(current("sales"), photos)
        val elements = plan.pages.flatMap { it.elements }
        assertTrue(plan.pages.size > 1)
        assertEquals(photos, elements.filterIsInstance<LayoutElement.Photo>().map { it.photo })
        assertEquals(caption, elements.filterIsInstance<LayoutElement.Text>()
            .filter { it.style == LayoutTextStyle.CAPTION }.joinToString("") { it.text })
        assertTrue("Catatan:" in text(plan) && "Catatan terakhir" in text(plan))
    }
}
