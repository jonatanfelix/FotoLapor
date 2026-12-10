package com.fotolapor.poc.template

import com.fotolapor.poc.docx.ReportFieldType
import com.fotolapor.poc.docx.TemplateNoteAppearance
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.layout.LayoutPlanner
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplateNoteAppearanceTest {
    @Test fun publishedFieldsKeepIndependentAppearanceAndEveryCharacterAcrossPages() {
        val directory = Files.createTempDirectory("fotolapor-note-appearance-").toFile()
        try {
            val style = TemplateNoteAppearance(showBorder = true, showBackground = true)
            val document = CustomTemplateDocumentFactory.create(listOf(
                note("styled", style), note("plain", TemplateNoteAppearance()),
            ))
            val store = TemplateDocumentStore(directory)
            val revision = store.save("Flowing notes", document)
            val loaded = store.load(revision.id)
            val values = "  Lead  " + "abc🙂 def  abc ".repeat(160) + "  LAST  "
            val pages = LayoutPlanner.create(loaded, emptyList(), reportFieldValues = mapOf(
                "styled" to values, "plain" to "Plain end",
            )).pages

            assertEquals(20, revision.schemaVersion)
            assertEquals(listOf(style, TemplateNoteAppearance()), loaded.formFields.map { it.noteAppearance })
            assertEquals(listOf(style, TemplateNoteAppearance()),
                CustomTemplateDocumentFactory.editDefinition(loaded).blocks.map { it.noteAppearance })
            assertTrue(pages.size > 1)
            assertEquals(values + "Plain end", pages.flatMap { it.elements }
                .filterIsInstance<LayoutElement.Text>().joinToString("") { it.text })
            pages.forEach { page ->
                val frame = page.elements.filterIsInstance<LayoutElement.Box>().single()
                assertTrue(frame.strokeColor != null && frame.fillColor != 0)
                assertTrue(frame.bounds.bottom <= page.footer.top)
            }
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun flowingNotesKeepBlankLinesAndRenderBackgroundWithoutABorder() {
        val document = CustomTemplateDocumentFactory.create(listOf(
            note("note", TemplateNoteAppearance(showBackground = true)),
        ))
        val elements = LayoutPlanner.create(document, emptyList(),
            reportFieldValues = mapOf("note" to "First\r\n\r\nLast"),
        ).pages.single().elements
        assertEquals(listOf("First", "", "Last"),
            elements.filterIsInstance<LayoutElement.Text>().map { it.text })
        val frame = elements.filterIsInstance<LayoutElement.Box>().single()
        assertTrue(frame.fillColor != 0)
        assertNull(frame.strokeColor)
    }

    @Test fun legacyScalarAndLongTextNotesKeepTheirExistingBindings() {
        val document = CustomTemplateDocumentFactory.create(listOf(
            CustomTemplateBlock("legacy", CustomTemplateBlockKind.NOTES), note("existing", null),
        ))
        assertTrue(document.schemaVersion < 20)
        assertNull(document.formFields.single().noteAppearance)
        val elements = LayoutPlanner.create(document, emptyList(),
            scalarValues = mapOf("CATATAN" to "Saved metadata note"),
            reportFieldValues = mapOf("existing" to "Saved custom note"),
        ).pages.single().elements
        assertEquals(listOf("Catatan: Saved metadata note", "Saved custom note"),
            elements.filterIsInstance<LayoutElement.Text>().map { it.text })
        assertTrue(elements.none { it is LayoutElement.Box })
    }

    private fun note(id: String, appearance: TemplateNoteAppearance?) = CustomTemplateBlock(
        id = id,
        kind = CustomTemplateBlockKind.CUSTOM_FIELD,
        fieldId = id,
        fieldLabel = id,
        fieldType = ReportFieldType.LONG_TEXT,
        showTitle = false,
        noteAppearance = appearance,
    )
}
