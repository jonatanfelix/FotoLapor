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

    @Test fun modernCompositionEnlargesFramesAndAddsFurnitureOnlyToPageOne() {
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

        fun firstPhoto(plan: LayoutPlan): LayoutElement.Photo =
            plan.pages.first().elements.filterIsInstance<LayoutElement.Photo>().first()
        fun firstPhotoHeight(plan: LayoutPlan): Float =
            firstPhoto(plan).bounds.bottom - firstPhoto(plan).bounds.top

        // Visual-refinement composition (schema 23): modern documents grow
        // frames toward full cell width; legacy documents keep historical size.
        assertTrue(
            "V2 composition enlarges frames",
            firstPhotoHeight(modern) > firstPhotoHeight(legacy),
        )
        val modernRect = firstPhoto(modern).bounds
        assertEquals(
            4f / 3f,
            (modernRect.right - modernRect.left) / (modernRect.bottom - modernRect.top),
            0.02f,
        )
        assertTrue("Legacy pages carry no furniture",
            legacy.pages.none { page -> page.elements.any { it is LayoutElement.Decoration } })
        assertEquals(
            listOf(DecorationKind.HEADER_BAND, DecorationKind.HEADER_RULE),
            modern.pages.first().elements.filterIsInstance<LayoutElement.Decoration>().map { it.kind },
        )
        assertTrue("Furniture belongs to page 1 only",
            modern.pages.drop(1).none { page -> page.elements.any { it is LayoutElement.Decoration } })
        // The page header stays where it was.
        fun firstTextBounds(plan: LayoutPlan) = plan.pages.first().elements
            .filterIsInstance<LayoutElement.Text>()
            .first().bounds
        assertEquals(firstTextBounds(legacy), firstTextBounds(modern))
        assertTrue(
            "V2 still places photos on page 1",
            modern.pages.first().elements.any { it is LayoutElement.Photo },
        )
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