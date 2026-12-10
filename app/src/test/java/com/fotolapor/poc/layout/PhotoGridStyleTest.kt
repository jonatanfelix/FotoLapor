package com.fotolapor.poc.layout

import com.fotolapor.poc.docx.PhotoGridAspectRatio
import com.fotolapor.poc.docx.PhotoGridSize
import com.fotolapor.poc.docx.PhotoGridStyle
import com.fotolapor.poc.template.CustomTemplateBlock
import com.fotolapor.poc.template.CustomTemplateBlockKind
import com.fotolapor.poc.template.CustomTemplateDocumentFactory
import com.fotolapor.poc.template.TemplateDocumentStore
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Test

class PhotoGridStyleTest {
    private val grid = CustomTemplateBlock("grid", CustomTemplateBlockKind.PHOTO_GRID, columns = 2)
    private val photos = List(4) { index -> LayoutPhoto("photo-$index", "ALL", 800, 600, "Caption $index") }

    @Test fun styleControlsFrameGeometryAndBorder() {
        val style = PhotoGridStyle(
            aspectRatio = PhotoGridAspectRatio.SQUARE, gapPoints = 18,
            showCaption = false, showBorder = true, size = PhotoGridSize.COMPACT,
        )
        val page = LayoutPlanner.create(CustomTemplateDocumentFactory.create(listOf(grid.copy(photoGridStyle = style))), photos)
            .pages.single()
        val frames = page.elements.filterIsInstance<LayoutElement.Photo>()
        val first = frames[0].bounds
        assertEquals(120f, first.right - first.left, 0.01f)
        assertEquals(120f, first.bottom - first.top, 0.01f)
        assertEquals(18f, frames[1].bounds.left - first.right, 0.01f)
        assertEquals(18f, frames[2].bounds.top - first.bottom, 0.01f)
        assertEquals(listOf(true, true, true, true), frames.map { it.showBorder })
        assertEquals(emptyList<String>(), page.elements.filterIsInstance<LayoutElement.Text>().map { it.text })
    }

    @Test fun numberingDoesNotResetOnNewPagesAndUsesReportCaptions() {
        val block = grid.copy(content = "Not a photo caption", photoGridStyle = PhotoGridStyle(showNumber = true))
        val document = CustomTemplateDocumentFactory.create(listOf(block), photosPerPage = 1)
        val captions = LayoutPlanner.create(document, photos).pages.flatMap { page ->
            page.elements.filterIsInstance<LayoutElement.Text>().filter { it.style == LayoutTextStyle.CAPTION }.map { it.text }
        }
        assertEquals(listOf("1. Caption 0", "2. Caption 1", "3. Caption 2", "4. Caption 3"), captions)
    }

    @Test fun numbersCanBeShownWithoutCaptions() {
        val block = grid.copy(photoGridStyle = PhotoGridStyle(showCaption = false, showNumber = true))
        val document = CustomTemplateDocumentFactory.create(listOf(block))
        val captions = LayoutPlanner.create(document, photos.take(2)).pages.single().elements
            .filterIsInstance<LayoutElement.Text>().map { it.text }
        assertEquals(listOf("1.", "2."), captions)
    }

    @Test fun longNarrowCaptionContinuesWithoutLosingCharacters() {
        val block = grid.copy(photoGridStyle = PhotoGridStyle(
            aspectRatio = PhotoGridAspectRatio.PORTRAIT, size = PhotoGridSize.COMPACT,
        ))
        val document = CustomTemplateDocumentFactory.create(
            listOf(
                CustomTemplateBlock("title", CustomTemplateBlockKind.HEADER, content = "Laporan"),
                block,
            ),
            orientation = com.fotolapor.poc.template.CustomTemplatePageOrientation.LANDSCAPE,
        )
        val caption = "ABCDEFGHIJKLMNOPQRSTUVWXYZ".repeat(14).take(360)
        val pages = LayoutPlanner.create(document, listOf(photos.first().copy(caption = caption))).pages
        assertEquals(2, pages.size)
        assertEquals(1, pages.flatMap { it.elements }.filterIsInstance<LayoutElement.Photo>().size)
        assertEquals(caption, pages.flatMap { it.elements }.filterIsInstance<LayoutElement.Text>()
            .filter { it.style == LayoutTextStyle.CAPTION }
            .joinToString("") { it.text })
    }

    @Test fun savedRevisionsRetainBothStyledAndLegacyGrids() {
        val style = PhotoGridStyle(PhotoGridAspectRatio.PORTRAIT, 24, false, true, true, PhotoGridSize.LARGE)
        val directory = Files.createTempDirectory("fotolapor-grid-").toFile()
        try {
            val store = TemplateDocumentStore(directory)
            val document = CustomTemplateDocumentFactory.create(listOf(grid.copy(photoGridStyle = style)))
            val legacy = CustomTemplateDocumentFactory.create(listOf(grid))
            for (original in listOf(document, legacy)) {
                val saved = store.save("Grid Foto", original)
                val loaded = TemplateDocumentStore(directory).load(saved.id)
                assertEquals(original.blocks, loaded.blocks)
                assertEquals(original.bodyBlocks, loaded.bodyBlocks)
                assertEquals(
                    CustomTemplateDocumentFactory.editDefinition(original).blocks,
                    CustomTemplateDocumentFactory.editDefinition(loaded).blocks,
                )
            }
            assertEquals(style, CustomTemplateDocumentFactory.editDefinition(document).blocks.single().photoGridStyle)
        } finally {
            directory.deleteRecursively()
        }
    }
}
