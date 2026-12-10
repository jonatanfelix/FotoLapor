package com.fotolapor.poc.layout

import com.fotolapor.poc.docx.CanvasAlign
import com.fotolapor.poc.docx.CanvasElement
import com.fotolapor.poc.docx.CanvasElementKind
import com.fotolapor.poc.docx.CanvasPage
import com.fotolapor.poc.docx.CanvasGeometry
import com.fotolapor.poc.template.TemplateStoreException
import com.fotolapor.poc.docx.CanvasTextRole
import com.fotolapor.poc.docx.TemplateBodyBlock
import com.fotolapor.poc.template.CustomTemplateBlock
import com.fotolapor.poc.template.CustomTemplateBlockKind
import com.fotolapor.poc.template.CustomTemplateDocumentFactory
import com.fotolapor.poc.template.TemplateDocumentStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

class CanvasPageTest {
    private fun title(id: String = "t") = CanvasElement(
        id = id,
        kind = CanvasElementKind.TEXT,
        leftPt = 48f,
        topPt = 64f,
        widthPt = 400f,
        heightPt = 40f,
        text = "PROJECT BRIEF",
        textRole = CanvasTextRole.TITLE,
        align = CanvasAlign.CENTER,
    )

    private fun box(id: String = "b") = CanvasElement(
        id = id,
        kind = CanvasElementKind.BOX,
        leftPt = 40f,
        topPt = 120f,
        widthPt = 240f,
        heightPt = 30f,
        fillColor = 0xFF101828.toInt(),
    )

    @Test fun canvasPageRejectsDuplicatesAndOutOfRangeLayers() {
        val duplicate = runCatching { CanvasPage(listOf(title(), title())) }.exceptionOrNull()
        val badLayer = runCatching { title().copy(z = CanvasElement.MAX_CANVAS_Z + 1) }.exceptionOrNull()
        val negative = runCatching { title().copy(leftPt = -4f) }.exceptionOrNull()

        assertTrue(duplicate is IllegalArgumentException)
        assertTrue(badLayer is IllegalArgumentException)
        assertTrue(negative is IllegalArgumentException)
    }

    @Test fun factoryEmitsAnAbsoluteCanvasPageAtSchemaEleven() {
        val document = CustomTemplateDocumentFactory.create(
            listOf(
                CustomTemplateBlock(
                    "canvas",
                    CustomTemplateBlockKind.CANVAS,
                    canvasElements = listOf(title(), box()),
                    showTitle = true,
                ),
            ),
        )

        assertEquals(CanvasPage.CANVAS_SCHEMA_VERSION, document.schemaVersion)
        assertEquals(1, document.canvasPages.size)
        assertTrue(document.bodyBlocks.single() is TemplateBodyBlock.Canvas)
    }

    @Test fun plannerKeepsExactPixelGeometryAndAlignment() {
        val document = CustomTemplateDocumentFactory.create(
            listOf(CustomTemplateBlock("canvas", CustomTemplateBlockKind.CANVAS, canvasElements = listOf(title(), box()))),
        )

        val page = LayoutPlanner.create(document, emptyList()).pages.single()
        val text = page.elements.filterIsInstance<LayoutElement.Text>().single()
        val shape = page.elements.filterIsInstance<LayoutElement.Box>().single()

        assertEquals(48f, text.bounds.left)
        assertEquals(64f, text.bounds.top)
        assertEquals(448f, text.bounds.right)
        assertEquals(LayoutTextStyle.TITLE, text.style)
        assertEquals(LayoutAlign.CENTER, text.align)
        assertEquals(0xFF101828.toInt(), shape.fillColor)
        assertEquals(280f, shape.bounds.right)
    }

    @Test fun canvasSurvivesAStoreRoundTrip() {
        val directory = Files.createTempDirectory("fotolapor-canvas-store-").toFile()
        try {
            val store = TemplateDocumentStore(directory)
            val document = CustomTemplateDocumentFactory.create(
                listOf(CustomTemplateBlock("canvas", CustomTemplateBlockKind.CANVAS, canvasElements = listOf(title(), box()))),
            )
            val saved = store.save("Kanvas bebas", document)
            val loaded = store.load(saved.id)

            assertEquals(document.canvasPages, loaded.canvasPages)
            assertEquals(document.schemaVersion, loaded.schemaVersion)
            assertEquals(
                document.bodyBlocks.filterIsInstance<TemplateBodyBlock.Canvas>().single().page,
                loaded.bodyBlocks.filterIsInstance<TemplateBodyBlock.Canvas>().single().page,
            )
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun elementOutsideThePageIsRejectedByThePlanner() {
        val runaway = box().copy(topPt = 800f, heightPt = 120f)
        val document = CustomTemplateDocumentFactory.create(
            listOf(CustomTemplateBlock("canvas", CustomTemplateBlockKind.CANVAS, canvasElements = listOf(runaway))),
        )

        val failure = runCatching { LayoutPlanner.create(document, emptyList()) }.exceptionOrNull()

        assertTrue(failure is LayoutException)
    }

    @Test fun canvasPhotoCarriesItsCaptionUnderTheFrame() {
        val photoElement = CanvasElement(
            id = "photo",
            kind = CanvasElementKind.PHOTO,
            leftPt = 48f,
            topPt = 200f,
            widthPt = 200f,
            heightPt = 140f,
            photoCategoryId = "ALL",
        )
        val document = CustomTemplateDocumentFactory.create(
            listOf(CustomTemplateBlock("canvas", CustomTemplateBlockKind.CANVAS, canvasElements = listOf(photoElement))),
        )
        val photo = LayoutPhoto("P01", "ALL", 1200, 900, "Area Masuk")

        val page = LayoutPlanner.create(document, listOf(photo)).pages.single()

        val caption = page.elements.filterIsInstance<LayoutElement.Text>().single { it.text == "Area Masuk" }
        assertEquals(LayoutTextStyle.CAPTION, caption.style)
        assertTrue("caption sits under the photo frame", caption.bounds.top >= 340f)
        assertEquals(48f, caption.bounds.left, 0.5f)
    }

    @Test fun canvasPhotoFramePicksThePhotoFromItsCategory() {
        val photoElement = CanvasElement(
            id = "photo-before",
            kind = CanvasElementKind.PHOTO,
            leftPt = 48f,
            topPt = 120f,
            widthPt = 200f,
            heightPt = 140f,
            photoCategoryId = "BEFORE",
        )
        val document = CustomTemplateDocumentFactory.create(
            listOf(CustomTemplateBlock("canvas", CustomTemplateBlockKind.CANVAS, canvasElements = listOf(photoElement))),
        )
        val photos = listOf(
            LayoutPhoto("P01", "AFTER", 1200, 900, "Sesudah"),
            LayoutPhoto("P02", "BEFORE", 1200, 900, "Sebelum"),
        )

        val page = LayoutPlanner.create(document, photos).pages.single()

        val placed = page.elements.filterIsInstance<LayoutElement.Photo>().single()
        assertEquals("P02", placed.photo.id)
    }

    @Test fun twoCanvasBlocksProduceTwoAbsolutePages() {
        val blocks = listOf(
            CustomTemplateBlock(
                "canvas-1",
                CustomTemplateBlockKind.CANVAS,
                canvasElements = listOf(title("t1")),
            ),
            CustomTemplateBlock(
                "canvas-2",
                CustomTemplateBlockKind.CANVAS,
                canvasElements = listOf(title("t2").copy(topPt = 200f)),
            ),
        )
        val document = CustomTemplateDocumentFactory.create(blocks)

        val plan = LayoutPlanner.create(document, emptyList())

        assertEquals(2, plan.pages.size)
        assertTrue(plan.pages.all { page -> page.elements.any { it is LayoutElement.Text } })
    }

    @Test fun canvasPageOrderSurvivesStorageAndReopeningInTheEditor() {
        val directory = Files.createTempDirectory("fotolapor-canvas-reopen-").toFile()
        try {
            val store = TemplateDocumentStore(directory)
            val original = CustomTemplateDocumentFactory.create(listOf(
                CustomTemplateBlock("first", CustomTemplateBlockKind.CANVAS, canvasElements = listOf(title("first"))),
                CustomTemplateBlock("intro", CustomTemplateBlockKind.TEXT, content = "Between canvas pages"),
                CustomTemplateBlock("last", CustomTemplateBlockKind.CANVAS, canvasElements = listOf(box("last"))),
            ))
            val saved = store.save("Two manual pages", original)
            val loaded = store.load(saved.id)

            val editorBlocks = CustomTemplateDocumentFactory.editDefinition(loaded).blocks
            assertEquals(listOf(CustomTemplateBlockKind.CANVAS, CustomTemplateBlockKind.TEXT, CustomTemplateBlockKind.CANVAS),
                editorBlocks.map { it.kind })
            val rebuilt = CustomTemplateDocumentFactory.create(editorBlocks)
            assertEquals(original.bodyBlocks, rebuilt.bodyBlocks)
            assertEquals(original.schemaVersion, rebuilt.schemaVersion)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun missingSamplePhotoDoesNotTurnManualCanvasIntoOverflow() {
        val document = CustomTemplateDocumentFactory.create(
            listOf(
                CustomTemplateBlock("photos", CustomTemplateBlockKind.PHOTO_LIST),
                CustomTemplateBlock("manual", CustomTemplateBlockKind.CANVAS, canvasElements = listOf(
                    box().copy(kind = CanvasElementKind.PHOTO, photoCategoryId = "BEFORE"),
                )),
                CustomTemplateBlock("closing", CustomTemplateBlockKind.TEXT, content = "Closing paragraph"),
            ),
            photosPerPage = 1,
        )
        val plan = LayoutPlanner.create(
            document,
            listOf(LayoutPhoto("p1", "AFTER", 800, 600), LayoutPhoto("p2", "AFTER", 800, 600)),
            editOwners = LayoutEditOwners(emptyList(), listOf("photos", "manual", "closing"), null),
        )

        assertEquals(
            listOf(LayoutPageOrigin.FLOW, LayoutPageOrigin.OVERFLOW, LayoutPageOrigin.MANUAL_CANVAS, LayoutPageOrigin.FLOW),
            plan.pages.map { it.origin },
        )
        assertEquals("manual", plan.pages[2].manualCanvasBlockId)
        assertTrue(plan.pages[2].editRegions.isEmpty())
    }
    @Test fun sharedGeometryUsesOneToleranceAndFooterReserve() {
        // Page 595x842 (A4 portrait as built by the factory).
        val withinTolerance = box().copy(leftPt = 48f, widthPt = 547.3f, topPt = 100f, heightPt = 40f)
        val beyondTolerance = box().copy(leftPt = 48f, widthPt = 547.6f, topPt = 100f, heightPt = 40f)
        assertTrue(!CanvasGeometry.exceedsPage(withinTolerance, 595f, 842f))
        assertTrue(CanvasGeometry.exceedsPage(beyondTolerance, 595f, 842f))

        val textCrossingFooter = title().copy(topPt = 800f, heightPt = 40f)
        val boxCrossingFooter = box().copy(topPt = 800f, heightPt = 40f)
        assertTrue(CanvasGeometry.crossesFooter(textCrossingFooter, 842f))
        assertTrue(!CanvasGeometry.crossesFooter(boxCrossingFooter, 842f))
    }

    @Test fun storeSaveRejectsTextCrossingTheReservedFooter() {
        val directory = Files.createTempDirectory("fotolapor-canvas-footer-").toFile()
        try {
            val store = TemplateDocumentStore(directory)
            val document = CustomTemplateDocumentFactory.create(
                listOf(
                    CustomTemplateBlock(
                        "canvas",
                        CustomTemplateBlockKind.CANVAS,
                        canvasElements = listOf(title().copy(topPt = 800f, heightPt = 40f)),
                    ),
                ),
            )
            val failure = runCatching { store.save("Footer clash", document) }.exceptionOrNull()
            assertTrue(failure is TemplateStoreException)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun canvasOnlyTemplateAccountsEveryPhotoAsPlacedOrUnplaced() {
        val document = CustomTemplateDocumentFactory.create(
            listOf(
                CustomTemplateBlock(
                    "canvas",
                    CustomTemplateBlockKind.CANVAS,
                    canvasElements = listOf(
                        CanvasElement(
                            id = "slot-before",
                            kind = CanvasElementKind.PHOTO,
                            leftPt = 48f,
                            topPt = 120f,
                            widthPt = 200f,
                            heightPt = 140f,
                            photoCategoryId = "BEFORE",
                        ),
                    ),
                ),
            ),
        )
        val photos = listOf(
            LayoutPhoto("P01", "BEFORE", 1200, 900),
            LayoutPhoto("P02", "AFTER", 1200, 900),
            LayoutPhoto("P03", "ALL", 1200, 900),
        )

        val plan = LayoutPlanner.create(document, photos)

        val placed = plan.pages.flatMap { it.elements }.filterIsInstance<LayoutElement.Photo>().map { it.photo.id }
        assertEquals(listOf("P01"), placed)
        assertEquals(listOf("P02", "P03"), plan.unplacedPhotoIds)
    }

}
