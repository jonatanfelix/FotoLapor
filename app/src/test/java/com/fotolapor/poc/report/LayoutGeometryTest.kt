package com.fotolapor.poc.report

import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.layout.LayoutPhoto
import com.fotolapor.poc.layout.LayoutPlan
import com.fotolapor.poc.layout.LayoutPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import com.fotolapor.poc.docx.PhotoFlowMapping

class LayoutGeometryTest {
    private fun photo(id: String, w: Int, h: Int, caption: String = "") =
        LayoutPhoto(id = id, category = "ALL", widthPixels = w, heightPixels = h, caption = caption)

    private fun photoRects(plan: LayoutPlan): List<Pair<LayoutElement.Photo, Float>> =
        plan.pages.flatMap { it.elements.filterIsInstance<LayoutElement.Photo>() }.map { element ->
            val rect = element.bounds
            element to (rect.right - rect.left) / (rect.bottom - rect.top)
        }

    private fun installationV2Plan(photos: List<LayoutPhoto>): LayoutPlan {
        val template = BuiltInTemplates.allRevisions.single {
            it.id == "builtin.installation" && it.contentRevision == 2
        }
        val document = ReportPreviewCompiler.builtInTemplateDocument(
            template = template,
            scalarValues = DocxTemplateCandidatePreviewBuilder.sampleValues,
        )
        return LayoutPlanner.create(
            template = document,
            photos = photos,
            scalarValues = DocxTemplateCandidatePreviewBuilder.sampleValues,
        )
    }

    @Test
    fun portraitGridUsesThreeQuarterActualFrames() {
        val photos = (1..4).map { photo("p$it", 900, 1200, "Foto $it") }
        val rects = photoRects(installationV2Plan(photos))
        assertEquals(4, rects.size)
        rects.forEach { (_, aspect) ->
            assertEquals(0.75f, aspect, 0.02f)
        }
    }

    @Test
    fun landscapeGridUsesFourThirdsActualFrames() {
        val photos = (1..4).map { photo("l$it", 1600, 900, "Foto $it") }
        val rects = photoRects(installationV2Plan(photos))
        assertEquals(4, rects.size)
        rects.forEach { (_, aspect) ->
            assertEquals(4f / 3f, aspect, 0.02f)
        }
    }

    @Test
    fun everyPhotoRectStaysWithinPageBounds() {
        val photos = (1..9).map { index ->
            if (index % 2 == 0) photo("m$index", 1600, 900) else photo("m$index", 900, 1200)
        }
        val plan = installationV2Plan(photos)
        assertEquals(9, photoRects(plan).size)
        plan.pages.forEach { page ->
            photoRects(plan).filter { it.first in page.elements }.forEach { (element, _) ->
                val rect = element.bounds
                assertTrue(rect.left >= 0f && rect.top >= 0f)
                assertTrue(rect.right <= page.widthPoints + 0.5f)
                assertTrue(rect.bottom <= page.heightPoints + 0.5f)
            }
        }
    }

    @Test
    fun heroPortraitPhotoGetsPortraitFrame() {
        val template = BuiltInTemplates.all.single { it.id == "builtin.sales" }
        val document = ReportPreviewCompiler.builtInTemplateDocument(
            template = template,
            scalarValues = DocxTemplateCandidatePreviewBuilder.sampleValues,
        )
        val photos = listOf(
            photo("hero", 900, 1200),
            photo("second", 1600, 900),
        )
        val plan = LayoutPlanner.create(
            template = document,
            photos = photos,
            scalarValues = DocxTemplateCandidatePreviewBuilder.sampleValues,
        )
        val hero = photoRects(plan).single { it.first.photo.id == "hero" }
        val rect = hero.first.bounds
        assertEquals(0.75f, (rect.right - rect.left) / (rect.bottom - rect.top), 0.02f)
    }

    @Test
    fun modernCompositionEnlargesPortraitFrames() {
        val photos = (1..4).map { photo("v2p$it", 900, 1200, "Foto $it") }
        val rects = photoRects(installationV2Plan(photos))
        assertEquals(4, rects.size)
        rects.forEach { (element, aspect) ->
            assertEquals(0.75f, aspect, 0.02f)
            // Cap is photoHeight(168) * 1.5 = 252, well above the historical 168.
            assertEquals(252f, element.bounds.bottom - element.bounds.top, 2f)
        }
    }

    @Test
    fun legacyGenericLayoutKeepsHistoricalFrameHeight() {
        val legacySales = BuiltInTemplates.allRevisions.single {
            it.id == "builtin.sales" && it.contentRevision == 1
        }
        val document = ReportPreviewCompiler.builtInTemplateDocument(
            template = legacySales,
            scalarValues = DocxTemplateCandidatePreviewBuilder.sampleValues,
        ).copy(photoFlowMappings = listOf(PhotoFlowMapping("ALL")))
        val photos = (1..3).map { photo("leg$it", 900, 1200, "Foto $it") }
        val plan = LayoutPlanner.create(
            template = document,
            photos = photos,
            scalarValues = DocxTemplateCandidatePreviewBuilder.sampleValues,
        )
        val rects = photoRects(plan)
        assertEquals(3, rects.size)
        rects.forEach { (element, aspect) ->
            assertEquals(0.75f, aspect, 0.02f)
            // Historical budget: design-tokens V2 height 168, unchanged for generic.
            assertEquals(168f, element.bounds.bottom - element.bounds.top, 2f)
        }
    }

    @Test
    fun pinnedLegacyRevisionsResolveByExactHash() {
        val legacySales = BuiltInTemplates.allRevisions.single {
            it.id == "builtin.sales" && it.contentRevision == 1
        }
        val currentSales = BuiltInTemplates.all.single { it.id == "builtin.sales" }
        assertNotNull(BuiltInTemplates.resolve("builtin.sales", 1, legacySales.sha256))
        assertNotNull(BuiltInTemplates.resolve("builtin.sales", 2, currentSales.sha256))
        assertNull(BuiltInTemplates.resolve("builtin.sales", 1, currentSales.sha256))
        assertNull(BuiltInTemplates.resolve("builtin.sales", 1, "0".repeat(64)))
        assertEquals("generic", legacySales.layoutId)
        assertEquals("sales-v2", currentSales.layoutId)
    }
}
