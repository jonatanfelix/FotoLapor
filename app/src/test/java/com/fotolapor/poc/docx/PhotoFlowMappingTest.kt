package com.fotolapor.poc.docx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoFlowMappingTest {
    @Test fun defaultsSemanticBeforeAfterCategoriesAndReportsUnmappedFlowPlaceholdersExactly() {
        val tokens = listOf(
            TokenBlock.Text("Report"),
            TokenBlock.PhotoList,
            TokenBlock.PhotoGrid(2),
            TokenBlock.PhotoCategory("BEFORE"),
            TokenBlock.PhotoCategory("AFTER"),
        )
        val document = TemplateDocument(
            blocks = tokens,
            scalarTokens = emptySet(),
            unknownTokens = emptyList(),
            bodyBlocks = listOf(TemplateBodyBlock.Paragraph(tokens)),
        )

        val drafts = defaultPhotoFlowMappingDrafts(document)
        val issue = photoFlowMappingIssue(document, drafts)

        assertEquals(listOf(null, null, "BEFORE", "AFTER"), drafts.map { it.categoryId })
        assertTrue(issue!!.contains("{{FOTO_LIST}}"))
        assertTrue(issue.contains("{{FOTO_GRID:2}}"))
        assertTrue(issue.contains("Paragraf 1"))

        val completed = drafts.mapIndexed { index, draft ->
            if (draft.categoryId != null) draft else draft.copy(categoryId = if (index == 0) "ALL" else "PROCESS")
        }
        assertNull(photoFlowMappingIssue(document, completed))

        val normalized = normalizePhotoFlowMappings(document, completed)
        assertEquals(DOCX_PHOTO_MAPPING_SCHEMA_VERSION, normalized.schemaVersion)
        assertEquals(
            listOf("ALL", "PROCESS", "BEFORE", "AFTER"),
            normalized.photoFlowMappings.map { it.categoryId },
        )
    }

    @Test fun traversesParagraphsThenTableCellsInTheSameOrderUsedByLayout() {
        val document = TemplateDocument(
            blocks = emptyList(),
            scalarTokens = emptySet(),
            unknownTokens = emptyList(),
            bodyBlocks = listOf(
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.PhotoList)),
                TemplateBodyBlock.Table(listOf(listOf(
                    TemplateCell(listOf(listOf(TokenBlock.PhotoGrid(2)))),
                    TemplateCell(listOf(listOf(TokenBlock.PhotoCategory("AFTER")))),
                ))),
            ),
        )

        val placeholders = document.photoFlowPlaceholders()

        assertEquals(listOf("{{FOTO_LIST}}", "{{FOTO_GRID:2}}", "{{FOTO_SESUDAH}}"), placeholders.map { it.label })
        assertEquals(listOf(0, 1, 2), placeholders.map { it.index })
        assertEquals("Tabel 2 · baris 1 · sel 1 · paragraf 1 · elemen 1", placeholders[1].location)
    }
}
