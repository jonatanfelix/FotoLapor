package com.fotolapor.poc.template

import com.fotolapor.poc.docx.TemplateImage
import com.fotolapor.poc.docx.TemplateLogoAlignment
import com.fotolapor.poc.docx.TemplateLogoSettings
import com.fotolapor.poc.docx.TemplateLogoSize
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.layout.LayoutPlanner
import com.fotolapor.poc.layout.LayoutRect
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplateLogoPlacementTest {
    @Test fun savedLogoPlacementSurvivesReopeningAndControlsSharedPdfLayout() {
        val directory = Files.createTempDirectory("fotolapor-logo-placement-").toFile()
        try {
            val store = TemplateDocumentStore(directory)
            val settings = TemplateLogoSettings(TemplateLogoSize.LARGE, TemplateLogoAlignment.RIGHT)
            val saved = store.save("Custom logo", template(settings))
            val loaded = store.load(saved.id)

            assertEquals(16, saved.schemaVersion)
            assertEquals(settings, loaded.logoSettings)
            assertEquals(settings, CustomTemplateDocumentFactory.editDefinition(loaded).blocks.first().logoSettings)
            val elements = LayoutPlanner.create(loaded, emptyList()).pages.single().elements
            val image = elements.filterIsInstance<LayoutElement.Image>().single()
            val header = elements.filterIsInstance<LayoutElement.Text>().first()
            assertEquals(LayoutRect(505f, 36f, 559f, 90f), image.bounds)
            assertTrue(header.bounds.right < image.bounds.left)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun legacyLogoStillUsesTheOriginalLeftHeaderGeometry() {
        val legacy = template()
        assertEquals(2, legacy.schemaVersion)
        assertNull(legacy.logoSettings)
        val elements = LayoutPlanner.create(legacy, emptyList()).pages.single().elements
        val image = elements.filterIsInstance<LayoutElement.Image>().single()
        val header = elements.filterIsInstance<LayoutElement.Text>().first()
        assertEquals(LayoutRect(36f, 36f, 72f, 72f), image.bounds)
        assertEquals(84f, header.bounds.left, 0f)
    }

    @Test fun centeredLogoReservesItsOwnRowAboveTheHeaderText() {
        val centered = template(TemplateLogoSettings(TemplateLogoSize.SMALL, TemplateLogoAlignment.CENTER))
        val elements = LayoutPlanner.create(centered, emptyList()).pages.single().elements
        val image = elements.filterIsInstance<LayoutElement.Image>().single()
        val header = elements.filterIsInstance<LayoutElement.Text>().first()
        assertEquals(LayoutRect(285.5f, 36f, 309.5f, 60f), image.bounds)
        assertEquals(36f, header.bounds.left, 0f)
        assertTrue(header.bounds.top > image.bounds.bottom)
    }

    private fun template(settings: TemplateLogoSettings? = null) = CustomTemplateDocumentFactory.create(
        blocks = listOf(
            CustomTemplateBlock("logo", CustomTemplateBlockKind.LOGO, logoSettings = settings),
            CustomTemplateBlock("header", CustomTemplateBlockKind.HEADER, content = "PT Contoh"),
            CustomTemplateBlock("body", CustomTemplateBlockKind.TEXT, content = "Isi laporan"),
        ),
        logo = TemplateImage("word/media/logo.png", byteArrayOf(1, 2, 3)),
    )
}
