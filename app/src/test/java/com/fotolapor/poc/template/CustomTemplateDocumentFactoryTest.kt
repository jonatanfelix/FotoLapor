package com.fotolapor.poc.template

import com.fotolapor.poc.docx.TemplateBodyBlock
import com.fotolapor.poc.docx.TokenBlock
import com.fotolapor.poc.docx.TemplateImage
import com.fotolapor.poc.docx.PhotoFlowMapping
import com.fotolapor.poc.docx.TemplateDocument
import com.fotolapor.poc.docx.ReportFieldType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CustomTemplateDocumentFactoryTest {
    @Test fun mapsSupportedEditorBlocksToTheSharedVersionedDocumentModel() {
        val document = CustomTemplateDocumentFactory.create(
            listOf(
                CustomTemplateBlock("header", CustomTemplateBlockKind.HEADER, content = "{{JUDUL}}"),
                CustomTemplateBlock(
                    "field", CustomTemplateBlockKind.FIELD,
                    fieldName = "PETUGAS", fieldLabel = "Nama petugas",
                ),
                CustomTemplateBlock("photos", CustomTemplateBlockKind.PHOTO_LIST),
                CustomTemplateBlock("grid", CustomTemplateBlockKind.PHOTO_GRID, columns = 2),
                CustomTemplateBlock("table", CustomTemplateBlockKind.TABLE, fieldName = "LOKASI", fieldLabel = "Lokasi"),
                CustomTemplateBlock("notes", CustomTemplateBlockKind.NOTES),
                CustomTemplateBlock("signature", CustomTemplateBlockKind.SIGNATURE),
                CustomTemplateBlock("footer", CustomTemplateBlockKind.COMPANY_FOOTER, content = "Tim Operasional"),
            ),
        )

        assertEquals(com.fotolapor.poc.docx.TEMPLATE_PAGE_FURNITURE_SCHEMA_VERSION, document.schemaVersion)
        assertTrue(document.unknownTokens.isEmpty())
        assertEquals(setOf("JUDUL", "PETUGAS", "LOKASI", "CATATAN"), document.scalarTokens)
        assertEquals(listOf(TokenBlock.Scalar("JUDUL")), document.headerBlocks)
        assertTrue(document.bodyBlocks.any { it is TemplateBodyBlock.Table })
        val bodyTokens = document.bodyBlocks.filterIsInstance<TemplateBodyBlock.Paragraph>().flatMap { it.blocks }
        assertTrue(bodyTokens.contains(TokenBlock.PhotoList))
        assertTrue(bodyTokens.contains(TokenBlock.PhotoGrid(2)))
        assertTrue(bodyTokens.contains(TokenBlock.Scalar("CATATAN")))
        assertTrue(bodyTokens.any { it is TokenBlock.Text && it.value.contains("Tanda tangan") })
        assertEquals("Tim Operasional", document.companyFooter?.text)
        assertTrue(bodyTokens.none { it == TokenBlock.Text("Tim Operasional") })
        val rebuilt = CustomTemplateDocumentFactory.create(
            CustomTemplateDocumentFactory.editDefinition(document).blocks,
        )
        assertEquals(document.companyFooter, rebuilt.companyFooter)
    }
    @Test fun customFieldDefinitionAndLayoutSurviveEditorRoundTrip() {
        val original = CustomTemplateDocumentFactory.create(
            listOf(
                CustomTemplateBlock(
                    id = "field-block-1",
                    kind = CustomTemplateBlockKind.CUSTOM_FIELD,
                    fieldId = "rack-condition",
                    fieldType = ReportFieldType.LONG_TEXT,
                    fieldRequired = true,
                    fieldLabel = "Kondisi rak",
                ),
            ),
        )

        val editable = CustomTemplateDocumentFactory.editDefinition(original)
        val regenerated = CustomTemplateDocumentFactory.create(editable.blocks)

        assertEquals(6, original.schemaVersion)
        assertEquals(original.formFields, editable.formFields)
        assertEquals(original.formFields, regenerated.formFields)
        assertEquals(original.blocks, regenerated.blocks)
        assertEquals(original.bodyBlocks, regenerated.bodyBlocks)
        assertTrue(original.bodyBlocks.filterIsInstance<TemplateBodyBlock.Paragraph>().single().blocks
            .contains(TokenBlock.ReportField("rack-condition")))
    }

    @Test fun editorReconstructionRoundTripsSupportedInAppTemplateLayout() {
        val logo = TemplateImage("word/media/logo.png", byteArrayOf(1, 2, 3))
        val original = CustomTemplateDocumentFactory.create(
            listOf(
                CustomTemplateBlock("logo", CustomTemplateBlockKind.LOGO),
                CustomTemplateBlock("header", CustomTemplateBlockKind.HEADER, content = "Laporan {{JUDUL}}"),
                CustomTemplateBlock("intro", CustomTemplateBlockKind.TEXT, content = "Petugas {{PETUGAS}}"),
                CustomTemplateBlock("field", CustomTemplateBlockKind.FIELD, fieldName = "TANGGAL", fieldLabel = "Waktu"),
                CustomTemplateBlock("photos", CustomTemplateBlockKind.PHOTO_LIST),
                CustomTemplateBlock("grid", CustomTemplateBlockKind.PHOTO_GRID, columns = 2),
                CustomTemplateBlock("table", CustomTemplateBlockKind.TABLE, fieldName = "LOKASI", fieldLabel = "Area"),
                CustomTemplateBlock("notes", CustomTemplateBlockKind.NOTES, fieldLabel = "Catatan teknisi"),
                CustomTemplateBlock("signature", CustomTemplateBlockKind.SIGNATURE, content = "Disetujui"),
                CustomTemplateBlock("footer", CustomTemplateBlockKind.COMPANY_FOOTER, content = "Tim Lapangan"),
            ),
            logo = logo,
            orientation = CustomTemplatePageOrientation.LANDSCAPE,
        )

        val editable = CustomTemplateDocumentFactory.editDefinition(original)
        val regenerated = CustomTemplateDocumentFactory.create(
            editable.blocks,
            editable.logo,
            editable.orientation,
        ).copy(pageMargins = original.pageMargins, photoWatermarkDefaults = original.photoWatermarkDefaults)

        assertEquals(original.headerBlocks, regenerated.headerBlocks)
        assertEquals(original.bodyBlocks, regenerated.bodyBlocks)
        assertEquals(original.blocks, regenerated.blocks)
        assertEquals(original.headerText, regenerated.headerText)
        assertEquals(original.bodyText, regenerated.bodyText)
        assertEquals(original.tableCells, regenerated.tableCells)
        assertEquals(original.pageWidthPoints, regenerated.pageWidthPoints)
        assertEquals(original.pageHeightPoints, regenerated.pageHeightPoints)
        assertEquals(original.schemaVersion, regenerated.schemaVersion)
        assertEquals(original.imageParts, regenerated.imageParts)
        assertTrue(original.images.single() === regenerated.images.single())
    }
    @Test fun pageCappedPhotoBlocksDefaultToAllPhotosAndRemainEditable() {
        val original = CustomTemplateDocumentFactory.create(
            listOf(
                CustomTemplateBlock("photos", CustomTemplateBlockKind.PHOTO_LIST),
                CustomTemplateBlock("grid", CustomTemplateBlockKind.PHOTO_GRID, columns = 2),
            ),
            photosPerPage = 2,
        )

        assertEquals(5, original.schemaVersion)
        assertEquals(listOf(PhotoFlowMapping("ALL"), PhotoFlowMapping("ALL")), original.photoFlowMappings)
        val editable = CustomTemplateDocumentFactory.editDefinition(original)
        assertEquals(2, editable.photosPerPage)

        val regenerated = CustomTemplateDocumentFactory.create(
            editable.blocks,
            editable.logo,
            editable.orientation,
            editable.photosPerPage,
        )
        assertEquals(original.bodyBlocks, regenerated.bodyBlocks)
        assertEquals(original.photoFlowMappings, regenerated.photoFlowMappings)
    }

    @Test fun uncappedPhotoBlocksDefaultToAllPhotosAndRemainEditable() {
        val original = CustomTemplateDocumentFactory.create(
            listOf(
                CustomTemplateBlock("photos", CustomTemplateBlockKind.PHOTO_LIST),
                CustomTemplateBlock("grid", CustomTemplateBlockKind.PHOTO_GRID, columns = 2),
            ),
        )

        assertEquals(listOf(PhotoFlowMapping("ALL"), PhotoFlowMapping("ALL")), original.photoFlowMappings)
        val editable = CustomTemplateDocumentFactory.editDefinition(original)
        val regenerated = CustomTemplateDocumentFactory.create(
            editable.blocks,
            editable.logo,
            editable.orientation,
            editable.photosPerPage,
        )

        assertEquals(original.photoFlowMappings, regenerated.photoFlowMappings)
        assertEquals(original.bodyBlocks, regenerated.bodyBlocks)
    }



    @Test fun editorRoundTripPreservesBoundaryWhitespaceFromImportedParagraphs() {
        val text = "  Keep this spacing  "
        val original = TemplateDocument(
            blocks = listOf(TokenBlock.Text(text)),
            scalarTokens = emptySet(),
            unknownTokens = emptyList(),
            bodyText = listOf(text),
            bodyBlocks = listOf(TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text(text)))),
        )

        val editable = CustomTemplateDocumentFactory.editDefinition(original)
        val regenerated = CustomTemplateDocumentFactory.create(editable.blocks, editable.logo, editable.orientation)

        assertEquals(text, editable.blocks.single().content)
        assertEquals(original.bodyBlocks, regenerated.bodyBlocks)
        assertEquals(original.bodyText, regenerated.bodyText)
    }
    @Test fun supportedPhotoCategoryMappingsSurviveEditorRoundTrip() {
        val base = CustomTemplateDocumentFactory.create(
            listOf(
                CustomTemplateBlock("before", CustomTemplateBlockKind.PHOTO_GRID),
                CustomTemplateBlock("after", CustomTemplateBlockKind.PHOTO_LIST),
            ),
        )
        val original = base.copy(
            schemaVersion = com.fotolapor.poc.docx.DOCX_PHOTO_MAPPING_SCHEMA_VERSION,
            photoFlowMappings = listOf(
                PhotoFlowMapping("BEFORE"),
                PhotoFlowMapping("AFTER"),
            ),
        )

        val editable = runCatching { CustomTemplateDocumentFactory.editDefinition(original) }
        assertTrue(editable.exceptionOrNull()?.message.orEmpty(), editable.isSuccess)
        val definition = editable.getOrThrow()
        assertEquals(
            listOf("BEFORE", "AFTER"),
            definition.blocks.filter {
                it.kind == CustomTemplateBlockKind.PHOTO_GRID ||
                    it.kind == CustomTemplateBlockKind.PHOTO_LIST
            }.map { it.photoCategoryId },
        )
        val regenerated = CustomTemplateDocumentFactory.create(
            definition.blocks,
            definition.logo,
            definition.orientation,
            definition.photosPerPage,
        )

        assertEquals(original.bodyBlocks, regenerated.bodyBlocks)
        assertEquals(original.photoFlowMappings, regenerated.photoFlowMappings)
        assertEquals(com.fotolapor.poc.docx.DOCX_PHOTO_MAPPING_SCHEMA_VERSION, regenerated.schemaVersion)
    }

    @Test fun refusesEditorRoundTripThatWouldLosePhotoCategoryMapping() {
        val document = CustomTemplateDocumentFactory.create(
            listOf(CustomTemplateBlock("photos", CustomTemplateBlockKind.PHOTO_LIST)),
        ).copy(
            schemaVersion = com.fotolapor.poc.docx.DOCX_PHOTO_MAPPING_SCHEMA_VERSION,
            photoFlowMappings = listOf(PhotoFlowMapping("BEFORE", allowRepeat = true)),
        )

        val failure = runCatching { CustomTemplateDocumentFactory.editDefinition(document) }.exceptionOrNull()

        assertTrue(failure is IllegalArgumentException)
        assertTrue(failure?.message.orEmpty().contains("gunakan ubah nama"))
    }
    @Test fun namedPhotoCategoriesSurviveAdvancedEditorRoundTrip() {
        val quickBlocks = QuickTemplateSchemaCompiler.createBlocks(
            QuickTemplateDraft(
                customFields = emptyList(),
                includeChecklist = false,
                photoMode = QuickTemplatePhotoMode.BY_AREA,
                photoAreas = listOf(
                    QuickTemplatePhotoArea("area-entry", "Area Masuk"),
                    QuickTemplatePhotoArea("area-rack", "Rak Penyimpanan"),
                ),
            ),
        )
        val original = CustomTemplateDocumentFactory.create(quickBlocks)

        val editable = CustomTemplateDocumentFactory.editDefinition(original)
        val photoBlocks = editable.blocks.filter {
            it.kind == CustomTemplateBlockKind.PHOTO_GRID ||
                it.kind == CustomTemplateBlockKind.PHOTO_LIST
        }
        val regenerated = CustomTemplateDocumentFactory.create(
            editable.blocks,
            editable.logo,
            editable.orientation,
            editable.photosPerPage,
        )

        assertEquals(8, original.schemaVersion)
        assertEquals(listOf("Area Masuk", "Rak Penyimpanan"), original.photoCategories.map { it.label })
        assertEquals(listOf("Area Masuk", "Rak Penyimpanan"), photoBlocks.map { it.photoCategoryLabel })
        assertEquals(original.photoCategories, regenerated.photoCategories)
        assertEquals(original.photoFlowMappings, regenerated.photoFlowMappings)
        assertEquals(original.bodyBlocks, regenerated.bodyBlocks)
    }


    @Test fun photoGridEmitsItsOwnerFacingHeadingOnlyWhenRequested() {
        fun headings(block: CustomTemplateBlock): List<String> = CustomTemplateDocumentFactory.create(listOf(block))
            .bodyBlocks
            .filterIsInstance<TemplateBodyBlock.Paragraph>()
            .map { paragraph ->
                paragraph.blocks.filterIsInstance<TokenBlock.Text>().joinToString("") { it.value }
            }
            .filter(String::isNotEmpty)

        val withHeading = CustomTemplateBlock(
            "grid", CustomTemplateBlockKind.PHOTO_GRID,
            columns = 3, fieldLabel = "Foto Dokumentasi",
        )
        val withoutTitle = withHeading.copy(showTitle = false)
        val blankLabel = withHeading.copy(fieldLabel = "")

        assertEquals(listOf("FOTO DOKUMENTASI"), headings(withHeading))
        assertTrue(headings(withoutTitle).isEmpty())
        assertTrue(headings(blankLabel).isEmpty())
    }

    @Test fun rejectsUnsupportedFieldsAndPhotoGridColumns() {
        val unknownField = runCatching {
            CustomTemplateDocumentFactory.create(
                listOf(CustomTemplateBlock("field", CustomTemplateBlockKind.FIELD, fieldName = "UNKNOWN")),
            )
        }.exceptionOrNull()
        val invalidGrid = runCatching {
            CustomTemplateDocumentFactory.create(
                listOf(CustomTemplateBlock("grid", CustomTemplateBlockKind.PHOTO_GRID, columns = 5)),
            )
        }.exceptionOrNull()

        assertTrue(unknownField is IllegalArgumentException)
        assertTrue(invalidGrid is IllegalArgumentException)
    }

    @Test fun mapsTimelineBlockToPhotoTimelineToken() {
        val document = CustomTemplateDocumentFactory.create(
            listOf(
                CustomTemplateBlock(
                    id = "timeline",
                    kind = CustomTemplateBlockKind.PHOTO_TIMELINE,
                    columns = 3,
                    photoCategoryId = "ALL",
                    showTitle = false,
                ),
            ),
        )
        val tokens = document.bodyBlocks.filterIsInstance<TemplateBodyBlock.Paragraph>().flatMap { it.blocks }
        assertTrue(tokens.contains(TokenBlock.PhotoTimeline(3)))
        assertEquals(listOf(PhotoFlowMapping("ALL")), document.photoFlowMappings)
    }

    @Test fun progressPhotoTimelineKeepsColumnCountAndAreaWhenReopened() {
        val document = CustomTemplateDocumentFactory.create(listOf(
            CustomTemplateBlock(
                id = "progress",
                kind = CustomTemplateBlockKind.PHOTO_TIMELINE,
                columns = 3,
                photoCategoryId = "BEFORE",
            ),
        ))
        val definition = CustomTemplateDocumentFactory.editDefinition(document)
        val rebuilt = CustomTemplateDocumentFactory.create(definition.blocks)
        assertEquals(document.bodyBlocks, rebuilt.bodyBlocks)
        assertEquals(document.photoFlowMappings, rebuilt.photoFlowMappings)
    }

    @Test fun mapsBeforeAfterBlockToSinglePhotoPairToken() {
        val document = CustomTemplateDocumentFactory.create(
            listOf(CustomTemplateBlock(id = "pair", kind = CustomTemplateBlockKind.PHOTO_PAIR)),
        )
        val tokens = document.bodyBlocks.filterIsInstance<TemplateBodyBlock.Paragraph>().flatMap { it.blocks }
        assertTrue(tokens.contains(TokenBlock.PhotoPair("BEFORE", "AFTER")))
        assertEquals(listOf(PhotoFlowMapping("BEFORE"), PhotoFlowMapping("AFTER")), document.photoFlowMappings)
    }

    @Test fun preservesComparisonPhotoRulesWhenReopeningATemplate() {
        val document = CustomTemplateDocumentFactory.create(
            listOf(
                CustomTemplateBlock(
                    id = "one-required",
                    kind = CustomTemplateBlockKind.PHOTO_PAIR,
                    pairRepeat = false,
                    pairRequired = true,
                    pairStudioRules = true,
                ),
                CustomTemplateBlock("gallery", CustomTemplateBlockKind.PHOTO_GRID),
            ),
        )

        val comparison = document.blocks.filterIsInstance<TokenBlock.PhotoPair>().single()
        assertEquals(
            TokenBlock.PhotoPair("BEFORE", "AFTER", pairRepeat = false, pairRequired = true, pairStudioRules = true),
            comparison,
        )
        val editable = CustomTemplateDocumentFactory.editDefinition(document).blocks
        assertEquals(listOf(CustomTemplateBlockKind.PHOTO_PAIR, CustomTemplateBlockKind.PHOTO_GRID), editable.map { it.kind })
        assertEquals(false, editable.first().pairRepeat)
        assertEquals(true, editable.first().pairRequired)
        assertEquals(true, editable.first().pairStudioRules)
        assertEquals(document, CustomTemplateDocumentFactory.create(editable))
    }
}
