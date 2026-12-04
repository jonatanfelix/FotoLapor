package com.fotolapor.poc.report

import com.fotolapor.poc.docx.PhotoFlowMapping
import com.fotolapor.poc.docx.TemplateBodyBlock
import com.fotolapor.poc.docx.TemplateDocument
import com.fotolapor.poc.docx.TokenBlock
import com.fotolapor.poc.layout.LayoutElement
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DocxTemplateCandidatePreviewTest {
    @Test fun buildsA20PhotoMixedOrientationPaginatedCandidatePreview() {
        val tokens = listOf(TokenBlock.PhotoList)
        val document = TemplateDocument(
            blocks = tokens,
            scalarTokens = emptySet(),
            unknownTokens = emptyList(),
            schemaVersion = 4,
            bodyBlocks = listOf(TemplateBodyBlock.Paragraph(tokens)),
            photoFlowMappings = listOf(PhotoFlowMapping("ALL")),
        )

        val preview = DocxTemplateCandidatePreviewBuilder.create(document)
        val photoElements = preview.layoutPlan.pages.flatMap { page ->
            page.elements.filterIsInstance<LayoutElement.Photo>()
        }

        assertEquals(20, preview.samplePhotoCount)
        assertEquals(20, preview.displayedPhotoCount)
        assertEquals(20, preview.distinctPhotoCount)
        assertTrue(preview.layoutPlan.pages.size > 1)
        assertTrue(photoElements.any { it.photo.heightPixels > it.photo.widthPixels })
        assertTrue(photoElements.any { it.photo.widthPixels > it.photo.heightPixels })
        assertTrue(preview.repeatedPhotoIds.isEmpty())
    }
    @Test fun editorCanUseBoundedPhotoSampleWhileCandidatePreviewKeepsTwentyPhotosByDefault() {
        val photoList = listOf(TokenBlock.PhotoList)
        val document = TemplateDocument(
            blocks = photoList,
            scalarTokens = emptySet(),
            unknownTokens = emptyList(),
            schemaVersion = 4,
            bodyBlocks = listOf(TemplateBodyBlock.Paragraph(photoList)),
            photoFlowMappings = listOf(PhotoFlowMapping("ALL")),
        )

        val editorPreview = DocxTemplateCandidatePreviewBuilder.create(
            document,
            samplePhotoCount = 4,
        )
        val fullPreview = DocxTemplateCandidatePreviewBuilder.create(document)
        val withoutPhotos = DocxTemplateCandidatePreviewBuilder.create(document, samplePhotoCount = 0)

        assertEquals(4, editorPreview.samplePhotoCount)
        assertEquals(4, editorPreview.displayedPhotoCount)
        assertEquals(4, editorPreview.distinctPhotoCount)
        assertEquals(20, fullPreview.samplePhotoCount)
        assertEquals(0, withoutPhotos.displayedPhotoCount)
        assertEquals(1, withoutPhotos.layoutPlan.pages.size)
        assertTrue(editorPreview.layoutPlan.pages.size > withoutPhotos.layoutPlan.pages.size)
    }

    @Test fun syntheticComparisonCanRenderBothSidesOrShowAMissingSideWithoutBlocking() {
        val pair = TokenBlock.PhotoPair(pairRepeat = false, pairRequired = true, pairStudioRules = true)
        val document = TemplateDocument(
            blocks = listOf(pair),
            scalarTokens = emptySet(),
            unknownTokens = emptyList(),
            bodyBlocks = listOf(TemplateBodyBlock.Paragraph(listOf(pair))),
        )
        val complete = DocxTemplateCandidatePreviewBuilder.create(document)
        val missing = DocxTemplateCandidatePreviewBuilder.create(document, sampleComparisonMissing = true)

        fun elements(preview: DocxTemplateCandidatePreview) = preview.layoutPlan.pages.flatMap { it.elements }
        assertEquals(
            listOf("BEFORE", "AFTER"),
            elements(complete).filterIsInstance<LayoutElement.Photo>().map { it.photo.category },
        )
        assertEquals(
            listOf("BEFORE"),
            elements(missing).filterIsInstance<LayoutElement.Photo>().map { it.photo.category },
        )
        assertTrue(elements(missing).filterIsInstance<LayoutElement.Text>().any { it.text == "Belum ada foto" })
    }
    @Test fun candidatePreviewUsesSingleOwnerApprovedInspeksiGudangSample() {
        val scalars = listOf("JUDUL", "PETUGAS", "TANGGAL", "LOKASI", "CATATAN")
            .map(TokenBlock::Scalar)
        val document = TemplateDocument(
            blocks = scalars,
            scalarTokens = scalars.map { (it as TokenBlock.Scalar).name }.toSet(),
            unknownTokens = emptyList(),
            schemaVersion = 4,
            bodyBlocks = listOf(TemplateBodyBlock.Paragraph(scalars)),
            photoFlowMappings = emptyList(),
        )

        val renderedText = DocxTemplateCandidatePreviewBuilder.create(document)
            .layoutPlan.pages.flatMap { it.elements }
            .filterIsInstance<LayoutElement.Text>()
            .map { it.text }
            .joinToString(" ")

        assertTrue(renderedText.contains("LAPORAN INSPEKSI GUDANG"))
        assertTrue(renderedText.contains("Budi Santoso"))
        assertTrue(renderedText.contains("29 Oktober 2026"))
        assertTrue(renderedText.contains("Gudang A, Palembang"))
        assertTrue(renderedText.contains("1 temuan minor"))
    }


    @Test fun candidatePreviewCanOverrideDocumentTitleWithoutChangingSharedSampleDefaults() {
        val title = TokenBlock.Scalar("JUDUL")
        val staff = TokenBlock.Scalar("PETUGAS")
        val tokens = listOf(title, staff)
        val document = TemplateDocument(
            blocks = tokens,
            scalarTokens = setOf("JUDUL", "PETUGAS"),
            unknownTokens = emptyList(),
            schemaVersion = 4,
            bodyBlocks = listOf(TemplateBodyBlock.Paragraph(tokens)),
            photoFlowMappings = emptyList(),
        )

        val renderedText = DocxTemplateCandidatePreviewBuilder.create(
            document,
            scalarValuesOverrides = mapOf("JUDUL" to "LAPORAN SERVIS UNIT A"),
        ).layoutPlan.pages.flatMap { it.elements }
            .filterIsInstance<LayoutElement.Text>()
            .joinToString(" ") { it.text }

        assertTrue(renderedText.contains("LAPORAN SERVIS UNIT A"))
        assertTrue(renderedText.contains("Budi Santoso"))
    }
    @Test fun candidatePreviewUsesEphemeralReportFieldOverrides() {
        val document = com.fotolapor.poc.template.CustomTemplateDocumentFactory.create(
            listOf(
                com.fotolapor.poc.template.CustomTemplateBlock(
                    id = "rack-condition",
                    kind = com.fotolapor.poc.template.CustomTemplateBlockKind.CUSTOM_FIELD,
                    fieldId = "rack-condition",
                    fieldLabel = "Kondisi Rak",
                ),
            ),
        )

        val renderedText = DocxTemplateCandidatePreviewBuilder.create(
            document,
            reportFieldValues = mapOf("rack-condition" to "Rak aman"),
        ).layoutPlan.pages.flatMap { it.elements }
            .filterIsInstance<LayoutElement.Text>()
            .joinToString(" ") { it.text }

        assertTrue(renderedText.contains("Kondisi Rak"))
        assertTrue(renderedText.contains("Rak aman"))
        val clearedText = DocxTemplateCandidatePreviewBuilder.create(
            document,
            reportFieldValues = mapOf("rack-condition" to ""),
        ).layoutPlan.pages.flatMap { it.elements }
            .filterIsInstance<LayoutElement.Text>()
            .joinToString(" ") { it.text }
        assertTrue(!clearedText.contains("Kondisi Rak"))
        assertTrue(!clearedText.contains("Data contoh"))
    }

    @Test fun previewRendersRepeatableFieldAsTemplateHeaderAndSampleRows() {
        val field = com.fotolapor.poc.docx.TemplateFieldDefinition(
            "work-items",
            com.fotolapor.poc.docx.ReportFieldType.REPEATABLE_ROW,
            "Detail pekerjaan",
            options = listOf(
                com.fotolapor.poc.docx.TemplateFieldOption("item", "Item"),
                com.fotolapor.poc.docx.TemplateFieldOption("status", "Status"),
            ),
        )
        val document = com.fotolapor.poc.template.CustomTemplateDocumentFactory.create(
            listOf(
                com.fotolapor.poc.template.CustomTemplateBlock(
                    id = field.fieldId,
                    kind = com.fotolapor.poc.template.CustomTemplateBlockKind.CUSTOM_FIELD,
                    fieldId = field.fieldId,
                    fieldLabel = field.label,
                    fieldType = field.type,
                    fieldOptions = field.options,
                ),
            ),
        )

        val generatedSample = DocxTemplateCandidatePreviewBuilder.create(document)
            .layoutPlan.pages.flatMap { it.elements }
            .filterIsInstance<LayoutElement.Text>()
            .map { it.text }
        val suppliedRows = DocxTemplateCandidatePreviewBuilder.create(
            document,
            reportFieldValues = mapOf(
                field.fieldId to """[["Ganti filter","Selesai"],["Ukur tekanan","Normal"]]""",
            ),
        ).layoutPlan.pages.flatMap { it.elements }
            .filterIsInstance<LayoutElement.Text>()
            .map { it.text }

        assertTrue(generatedSample.contains("Item"))
        assertTrue(generatedSample.any { it.startsWith("Contoh Item") })
        assertEquals(
            listOf("Detail pekerjaan", "Item", "Status", "Ganti filter", "Selesai", "Ukur tekanan", "Normal"),
            suppliedRows,
        )
    }

    @Test fun explicitlyAllowedRepeatedCategoryIsListedInCandidatePreview() {
        val tokens = listOf(TokenBlock.PhotoList, TokenBlock.PhotoGrid(2))
        val document = TemplateDocument(
            blocks = tokens,
            scalarTokens = emptySet(),
            unknownTokens = emptyList(),
            schemaVersion = 4,
            bodyBlocks = listOf(TemplateBodyBlock.Paragraph(tokens)),
            photoFlowMappings = listOf(
                PhotoFlowMapping("ALL"),
                PhotoFlowMapping("ALL", allowRepeat = true),
            ),
        )

        val preview = DocxTemplateCandidatePreviewBuilder.create(document)

        assertEquals(40, preview.displayedPhotoCount)
        assertEquals(20, preview.distinctPhotoCount)
        assertEquals(20, preview.repeatedPhotoIds.size)
    }

    @Test fun mappedCategoryPreviewPopulatesAllTwentySamples() {
        val tokens = listOf(TokenBlock.PhotoCategory("BEFORE"))
        val document = TemplateDocument(
            blocks = tokens,
            scalarTokens = emptySet(),
            unknownTokens = emptyList(),
            schemaVersion = 4,
            bodyBlocks = listOf(TemplateBodyBlock.Paragraph(tokens)),
            photoFlowMappings = listOf(PhotoFlowMapping("BEFORE")),
        )

        val preview = DocxTemplateCandidatePreviewBuilder.create(document)

        assertEquals(20, preview.samplePhotoCount)
        assertEquals(20, preview.displayedPhotoCount)
        assertEquals(20, preview.distinctPhotoCount)
        assertTrue(preview.layoutPlan.pages.size > 1)
    }

}
