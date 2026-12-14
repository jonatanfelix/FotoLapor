package com.fotolapor.poc.layout

import com.fotolapor.poc.docx.TokenBlock
import com.fotolapor.poc.template.CustomTemplateBlock
import com.fotolapor.poc.template.CustomTemplateBlockKind
import com.fotolapor.poc.template.CustomTemplateDocumentFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentDesignTokensTest {
    @Test fun v1ReproducesTheOriginalHardCodedLook() {
        val v1 = DocumentDesignTokens.V1

        assertEquals(1, v1.version)
        assertEquals(0xFF16324F.toInt(), v1.titleColor)
        assertEquals(19f, v1.titleSize)
        assertEquals(0xFF087A55.toInt(), v1.sectionColor)
        assertEquals(11.5f, v1.sectionSize)
        assertEquals(0.35f, v1.sectionTracking)
        assertEquals(0xFF243544.toInt(), v1.bodyColor)
        assertEquals(11f, v1.bodySize)
        assertEquals(0xFF526575.toInt(), v1.metadataColor)
        assertEquals(9.5f, v1.metadataSize)
        assertEquals(0xFF667085.toInt(), v1.captionColor)
        assertEquals(9f, v1.captionSize)
        assertEquals(0xFF174A3A.toInt(), v1.tableHeaderColor)
        assertEquals(0xFFE8F4EE.toInt(), v1.tableHeaderFill)
        assertEquals(0xFFB4C7BD.toInt(), v1.cellBorder)
        assertEquals(0x33087A55, v1.sectionRule)
        assertEquals(0xFFCBD5DF.toInt(), v1.photoFrame)
        assertTrue("Caption stays italic in V1", v1.captionItalic)
    }

    @Test fun v2ModernizesHierarchyAndDropsItalicCaptions() {
        val v2 = DocumentDesignTokens.V2

        assertEquals(2, v2.version)
        // Display-to-body ratio must clear the 2.3x hierarchy target from the design analysis.
        assertTrue(v2.titleSize / v2.bodySize >= 2.3f)
        assertFalse(v2.captionItalic)
        assertTrue(v2.captionSize >= 9.5f)
        // One neutral ramp for secondary text: metadata and caption share a colour in V2.
        assertEquals(v2.metadataColor, v2.captionColor)
        assertTrue(v2.sectionRuleStroke <= 0.6f)
        // Hairline cell borders replace the heavier V1 box grid.
        assertTrue(v2.cellBorderStroke < DocumentDesignTokens.V1.cellBorderStroke)
    }

    @Test fun schemaVersionSelectsTheTokenSet() {
        assertEquals(1, DocumentDesignTokens.forSchema(8).version)
        assertEquals(1, DocumentDesignTokens.forSchema(9).version)
        assertEquals(2, DocumentDesignTokens.forSchema(10).version)
        assertEquals(2, DocumentDesignTokens.forSchema(11).version)
    }

    @Test fun modernFactoryDocumentsPlanWithV2TokensAndLegacyOnesKeepV1() {
        val blocks = listOf(
            CustomTemplateBlock("header", CustomTemplateBlockKind.HEADER, content = "{{JUDUL}}"),
            CustomTemplateBlock("grid", CustomTemplateBlockKind.PHOTO_GRID, columns = 2),
        )
        val photos = listOf(LayoutPhoto("P01", "ALL", 1200, 900, "Foto 1"))

        val modern = CustomTemplateDocumentFactory.create(blocks, modernDesign = true)
        val legacy = CustomTemplateDocumentFactory.create(blocks)

        assertEquals(10, modern.schemaVersion)
        assertEquals(1, legacy.schemaVersion)
        assertEquals(2, LayoutPlanner.create(modern, photos, mapOf("JUDUL" to "Modern")).pages.first().tokens.version)
        assertEquals(1, LayoutPlanner.create(legacy, photos, mapOf("JUDUL" to "Legacy")).pages.first().tokens.version)
    }

    @Test fun modernTokensTightenPhotoRowsAndAddFurnitureOnlyToPageOne() {
        val blocks = listOf(
            CustomTemplateBlock("header", CustomTemplateBlockKind.HEADER, content = "{{JUDUL}}"),
            CustomTemplateBlock("photos", CustomTemplateBlockKind.PHOTO_LIST),
        )
        val photos = (1..6).map { LayoutPhoto("P0$it", "ALL", 1200, 900, "Foto $it") }

        val legacy = LayoutPlanner.create(CustomTemplateDocumentFactory.create(blocks), photos, mapOf("JUDUL" to "X"))
        val modern = LayoutPlanner.create(
            CustomTemplateDocumentFactory.create(blocks, modernDesign = true),
            photos,
            mapOf("JUDUL" to "X"),
        )

        fun firstPhotoHeight(plan: LayoutPlan): Float {
            val photo = plan.pages.first().elements.filterIsInstance<LayoutElement.Photo>().first()
            return photo.bounds.bottom - photo.bounds.top
        }

        assertTrue("V2 packs photos tighter", firstPhotoHeight(modern) < firstPhotoHeight(legacy))
        assertTrue("Legacy pages carry no furniture",
            legacy.pages.none { page -> page.elements.any { it is LayoutElement.Decoration } })
        assertEquals(
            listOf(DecorationKind.HEADER_BAND, DecorationKind.HEADER_RULE),
            modern.pages.first().elements.filterIsInstance<LayoutElement.Decoration>().map { it.kind },
        )
        assertTrue("Furniture belongs to page 1 only",
            modern.pages.drop(1).none { page -> page.elements.any { it is LayoutElement.Decoration } })
        // The page header stays where it was; tighter photo rows simply let more photos through.
        fun firstTextBounds(plan: LayoutPlan) = plan.pages.first().elements
            .filterIsInstance<LayoutElement.Text>()
            .first().bounds
        assertEquals(firstTextBounds(legacy), firstTextBounds(modern))
        assertTrue(
            "V2 places at least as many photos on page 1",
            modern.pages.first().elements.count { it is LayoutElement.Photo } >=
                legacy.pages.first().elements.count { it is LayoutElement.Photo },
        )
    }

    @Test fun onlyStoredStandaloneMain23PhotosUseTheLargerHistoricalFrameBudget() {
        val base = CustomTemplateDocumentFactory.create(
            listOf(CustomTemplateBlock("photos", CustomTemplateBlockKind.PHOTO_LIST)),
            modernDesign = true,
        )
        val stored = base.copy(schemaVersion = 23, photoCompositionV2 = true)
        val unchanged = listOf(
            base,
            stored.copy(photoCompositionV2 = false),
            stored.copy(omitEmptyBuiltInSections = true),
            stored.copy(schemaVersion = 24),
        )
        for (count in listOf(1, 6, 8, 20)) {
            val photos = List(count) { i ->
                if (i % 2 == 0) LayoutPhoto("p$i", "ALL", 900, 1200, "Foto $i")
                else LayoutPhoto("p$i", "ALL", 1200, 900, "Foto $i")
            }
            val normalHeight = if (count >= 8) 168f * 0.78f else 168f
            for (document in unchanged + stored) {
                val expected = if (document == stored) normalHeight * 1.5f else normalHeight
                val pages = LayoutPlanner.create(document, photos).pages
                val placed = pages.flatMap { it.elements.filterIsInstance<LayoutElement.Photo>() }
                assertEquals(photos, placed.map { it.photo })
                placed.forEach { assertEquals(expected, it.bounds.bottom - it.bounds.top, 0.01f) }
                if (document == stored && count == 6) assertEquals(3, pages.size)
            }
        }
    }

    @Test fun photoGridBlockStillEmitsItsHeadingUnderModernDesign() {
        val document = CustomTemplateDocumentFactory.create(
            listOf(
                CustomTemplateBlock(
                    "grid",
                    CustomTemplateBlockKind.PHOTO_GRID,
                    columns = 3,
                    fieldLabel = "Foto Dokumentasi",
                ),
            ),
            modernDesign = true,
        )

        assertTrue(document.bodyBlocks.isNotEmpty())
        assertTrue(document.blocks.any { it is TokenBlock.PhotoGrid })
    }
}