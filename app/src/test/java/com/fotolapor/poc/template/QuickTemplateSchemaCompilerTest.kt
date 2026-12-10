package com.fotolapor.poc.template

import com.fotolapor.poc.docx.ReportFieldType
import com.fotolapor.poc.docx.TokenBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class QuickTemplateSchemaCompilerTest {
    @Test fun compilesInformationChecklistAndPhotoLayoutIntoOneReusableDocumentSchema() {
        val draft = QuickTemplateDraft(
            documentTitle = "LAPORAN INSPEKSI GUDANG",
            includeDate = true,
            includeStaff = true,
            includeLocation = true,
            customFields = listOf(
                QuickTemplateFieldDraft("rack-condition", "Kondisi Rak"),
                QuickTemplateFieldDraft(
                    "severity",
                    "Tingkat Temuan",
                    ReportFieldType.SINGLE_CHOICE,
                    listOf("Minor", "Mayor"),
                    required = true,
                ),
            ),
            includeChecklist = true,
            checklistFieldId = "inspection-checks",
            checklistLabel = "Pemeriksaan",
            checklistItems = listOf("Kebersihan", "Keamanan"),
            photoColumns = 3,
            orientation = CustomTemplatePageOrientation.LANDSCAPE,
        )

        val document = QuickTemplateSchemaCompiler.createDocument(draft)

        assertEquals(595f, document.pageHeightPoints)
        assertEquals(842f, document.pageWidthPoints)
        assertEquals(
            listOf("rack-condition", "severity", "inspection-checks"),
            document.formFields.map { it.fieldId },
        )
        assertEquals(ReportFieldType.SHORT_TEXT, document.formFields[0].type)
        assertEquals(ReportFieldType.SINGLE_CHOICE, document.formFields[1].type)
        assertEquals(listOf("Minor", "Mayor"), document.formFields[1].options.map { it.label })
        assertEquals(ReportFieldType.CHECKLIST, document.formFields[2].type)
        assertEquals(listOf("Kebersihan", "Keamanan"), document.formFields[2].options.map { it.label })
        assertEquals(listOf("TANGGAL", "PETUGAS", "LOKASI", "CATATAN"),
            document.bodyBlocks.filterIsInstance<com.fotolapor.poc.docx.TemplateBodyBlock.Paragraph>()
                .flatMap { it.blocks }.filterIsInstance<TokenBlock.Scalar>()
                .map { it.name }.distinct())
        assertTrue(document.blocks.any { it is TokenBlock.PhotoGrid && it.columns == 3 })
        assertEquals(1, document.photoFlowMappings.size)
    }


    @Test fun carriesSelectedCompanyLogoIntoReusableDocumentHeader() {
        val logoBytes = byteArrayOf(1, 2, 3, 4)
        val logo = com.fotolapor.poc.docx.TemplateImage("word/media/logo.png", logoBytes)

        val document = QuickTemplateSchemaCompiler.createDocument(
            QuickTemplateDraft(
                customFields = emptyList(),
                includeChecklist = false,
                logo = logo,
            ),
        )

        assertEquals(listOf("word/media/logo.png"), document.imageParts)
        assertEquals(listOf("word/media/logo.png"), document.headerImageParts)
        assertTrue(document.images.single().bytes.contentEquals(logoBytes))
    }

    @Test fun includesOptionalCompanyInformationInReusableDocument() {
        val company = "CV FotoLapor Contoh · +62 800 1234"
        val document = QuickTemplateSchemaCompiler.createDocument(
            QuickTemplateDraft(
                customFields = emptyList(),
                includeChecklist = false,
                companyInfo = company,
            ),
        )
        val layout = com.fotolapor.poc.report.DocxTemplateCandidatePreviewBuilder.create(
            document,
            samplePhotoCount = 1,
        ).layoutPlan
        val renderedText = layout.pages.flatMap { it.elements }
            .filterIsInstance<com.fotolapor.poc.layout.LayoutElement.Text>()
            .joinToString(" ") { it.text }

        assertTrue(renderedText.contains(company))
        assertTrue(
            QuickTemplateSchemaCompiler.createBlocks(
                QuickTemplateDraft(customFields = emptyList(), includeChecklist = false),
            ).none { it.kind == CustomTemplateBlockKind.COMPANY_FOOTER },
        )
    }

    @Test fun rejectsBlankTitleAndInvalidGridChoiceBeforePersistence() {
        val blankTitle = runCatching {
            QuickTemplateSchemaCompiler.createDocument(QuickTemplateDraft(documentTitle = " "))
        }.exceptionOrNull()
        val badGrid = runCatching {
            QuickTemplateSchemaCompiler.createDocument(QuickTemplateDraft(photoColumns = 5))
        }.exceptionOrNull()

        assertTrue(blankTitle is IllegalArgumentException)
        assertTrue(badGrid is IllegalArgumentException)
    }

    @Test fun compilesEveryQuickBuilderSingleValueFieldType() {
        listOf(
            ReportFieldType.SHORT_TEXT,
            ReportFieldType.LONG_TEXT,
            ReportFieldType.NUMBER,
            ReportFieldType.DATE,
            ReportFieldType.SINGLE_CHOICE,
            ReportFieldType.BOOLEAN,
        ).forEachIndexed { index, fieldType ->
            val options = if (fieldType == ReportFieldType.SINGLE_CHOICE) {
                listOf("Baik", "Perlu tindak lanjut")
            } else {
                emptyList()
            }
            val document = QuickTemplateSchemaCompiler.createDocument(
                QuickTemplateDraft(
                    customFields = listOf(
                        QuickTemplateFieldDraft(
                            id = "field-$index",
                            label = "Informasi $index",
                            type = fieldType,
                            options = options,
                        ),
                    ),
                    includeChecklist = false,
                ),
            )
            val field = document.formFields.single()

            assertEquals(fieldType, field.type)
            assertEquals(
                if (fieldType == ReportFieldType.SINGLE_CHOICE) listOf("choice-1", "choice-2") else emptyList(),
                field.options.map { it.id },
            )
            assertEquals(options, field.options.map { it.label })
        }
    }

    @Test fun quickBuilderCreatesVersionSevenRepeatableColumnsWithStableIds() {
        val document = QuickTemplateSchemaCompiler.createDocument(
            QuickTemplateDraft(
                customFields = listOf(
                    QuickTemplateFieldDraft(
                        id = "work-items",
                        label = "Detail pekerjaan",
                        type = ReportFieldType.REPEATABLE_ROW,
                        options = listOf("Item", "Status"),
                    ),
                ),
                includeChecklist = false,
            ),
        )

        assertTrue("Repeatable rows need schema >= 7 and the design-token floor is 10",
            document.schemaVersion >= 7)
        assertEquals(
            listOf("choice-1" to "Item", "choice-2" to "Status"),
            document.formFields.single().options.map { it.id to it.label },
        )
        assertTrue(document.blocks.any { it == TokenBlock.ReportField("work-items") })
    }

    @Test fun rejectsBlankOrDuplicateQuickBuilderChoices() {
        val blank = runCatching {
            QuickTemplateSchemaCompiler.createDocument(
                QuickTemplateDraft(
                    customFields = listOf(
                        QuickTemplateFieldDraft(
                            id = "choice",
                            label = "Status",
                            type = ReportFieldType.SINGLE_CHOICE,
                            options = listOf("Baik", " "),
                        ),
                    ),
                    includeChecklist = false,
                ),
            )
        }.exceptionOrNull()
        val duplicate = runCatching {
            QuickTemplateSchemaCompiler.createDocument(
                QuickTemplateDraft(
                    customFields = listOf(
                        QuickTemplateFieldDraft(
                            id = "choice",
                            label = "Status",
                            type = ReportFieldType.SINGLE_CHOICE,
                            options = listOf("Baik", "baik"),
                        ),
                    ),
                    includeChecklist = false,
                ),
            )
        }.exceptionOrNull()

        assertTrue(blank is IllegalArgumentException)
        assertTrue(duplicate is IllegalArgumentException)
    }

    @Test fun compilesMultipleDistinctQuickBuilderFieldsAndRejectsDuplicateIds() {
        val fields = listOf(
            QuickTemplateFieldDraft("condition", "Kondisi Rak"),
            QuickTemplateFieldDraft("severity", "Tingkat Temuan", ReportFieldType.NUMBER),
            QuickTemplateFieldDraft("action", "Tindakan", ReportFieldType.LONG_TEXT),
        )
        val document = QuickTemplateSchemaCompiler.createDocument(
            QuickTemplateDraft(customFields = fields, includeChecklist = false),
        )
        val duplicateIds = runCatching {
            QuickTemplateSchemaCompiler.createDocument(
                QuickTemplateDraft(
                    customFields = listOf(
                        QuickTemplateFieldDraft("same", "Satu"),
                        QuickTemplateFieldDraft("same", "Dua"),
                    ),
                ),
            )
        }.exceptionOrNull()

        assertEquals(listOf("condition", "severity", "action"), document.formFields.map { it.fieldId })
        assertEquals(listOf("Kondisi Rak", "Tingkat Temuan", "Tindakan"), document.formFields.map { it.label })
        assertTrue(duplicateIds is IllegalArgumentException)
    }
    @Test fun beforeAndAfterPhotoModeCreatesLabeledCategoryMappedGroups() {
        val document = QuickTemplateSchemaCompiler.createDocument(
            QuickTemplateDraft(
                customFields = emptyList(),
                includeChecklist = false,
                photoMode = QuickTemplatePhotoMode.BEFORE_AFTER,
            ),
        )

        assertEquals(listOf("BEFORE", "AFTER"), document.photoFlowMappings.map { it.categoryId })
        val tokens = document.bodyBlocks.filterIsInstance<com.fotolapor.poc.docx.TemplateBodyBlock.Paragraph>()
            .flatMap { it.blocks }
        assertTrue(tokens.contains(TokenBlock.PhotoPair("BEFORE", "AFTER")))
        assertTrue(
            "Photo mappings need schema >= mapping version and the design-token floor is 10",
            document.schemaVersion >= com.fotolapor.poc.docx.DOCX_PHOTO_MAPPING_SCHEMA_VERSION,
        )
    }

    @Test fun quickBuilderPhotoLabelBecomesTheGridHeadingAndCanBeHidden() {
        fun textOf(draft: QuickTemplateDraft): List<String> =
            QuickTemplateSchemaCompiler.createDocument(draft).bodyBlocks
                .filterIsInstance<com.fotolapor.poc.docx.TemplateBodyBlock.Paragraph>()
                .flatMap { it.blocks }
                .filterIsInstance<TokenBlock.Text>()
                .map { it.value }

        val labeled = QuickTemplateDraft(customFields = emptyList(), photoLabel = "Foto Dokumentasi")
        val hidden = labeled.copy(showPhotoLabel = false)

        assertTrue(textOf(labeled).contains("FOTO DOKUMENTASI"))
        assertTrue(textOf(hidden).none { it == "FOTO DOKUMENTASI" })
    }

    @Test fun namedAreaModeProducesStablePhotoGroupsAndVersionedCategoryDefinitions() {
        val areas = listOf(
            QuickTemplatePhotoArea("area-entry-01", "Area Masuk"),
            QuickTemplatePhotoArea("area-rack-02", "Rak Penyimpanan"),
        )
        val document = QuickTemplateSchemaCompiler.createDocument(
            QuickTemplateDraft(
                customFields = emptyList(),
                includeChecklist = false,
                photoMode = QuickTemplatePhotoMode.BY_AREA,
                photoAreas = areas,
            ),
        )

        assertTrue("Custom categories need schema >= 8 and the design-token floor is 10",
            document.schemaVersion >= 8)
        assertEquals(areas.map { it.categoryId to it.label }, document.photoCategories.map { it.categoryId to it.label })
        assertEquals(areas.map { it.categoryId }, document.photoFlowMappings.map { it.categoryId })
        assertEquals(
            areas.map { it.categoryId },
            document.bodyBlocks.filterIsInstance<com.fotolapor.poc.docx.TemplateBodyBlock.Paragraph>()
                .flatMap { it.blocks }
                .filterIsInstance<TokenBlock.PhotoGrid>()
                .mapIndexed { index, _ -> document.photoFlowMappings[index].categoryId },
        )
        assertTrue(document.bodyText.contains("Area Masuk"))
        assertTrue(document.bodyText.contains("Rak Penyimpanan"))
    }

    @Test fun namedAreaModeRejectsBlankDuplicateAndExcessiveAreas() {
        fun compile(areas: List<QuickTemplatePhotoArea>) = QuickTemplateSchemaCompiler.createDocument(
            QuickTemplateDraft(
                customFields = emptyList(),
                includeChecklist = false,
                photoMode = QuickTemplatePhotoMode.BY_AREA,
                photoAreas = areas,
            ),
        )
        assertTrue(runCatching {
            compile(listOf(QuickTemplatePhotoArea("area-entry", " ")))
        }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching {
            compile(listOf(
                QuickTemplatePhotoArea("same", "Area A"),
                QuickTemplatePhotoArea("same", "Area B"),
            ))
        }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching {
            compile((1..9).map { QuickTemplatePhotoArea("area-$it", "Area $it") })
        }.exceptionOrNull() is IllegalArgumentException)
    }
    @Test fun quickBuilderMultipleChoiceUsesSchemaNineAndStableOptions() {
        val type = ReportFieldType.values().firstOrNull { it.name == "MULTIPLE_CHOICE" }
        assertEquals("MULTIPLE_CHOICE", type?.name)
        val document = QuickTemplateSchemaCompiler.createDocument(
            QuickTemplateDraft(
                customFields = listOf(
                    QuickTemplateFieldDraft(
                        id = "finding-types",
                        label = "Jenis Temuan",
                        type = requireNotNull(type),
                        options = listOf("Keamanan", "Kondisi struktur", "Kerapian"),
                    ),
                ),
                includeChecklist = false,
            ),
        )

        assertTrue("Multiple choice needs schema >= 9 and the design-token floor is 10",
            document.schemaVersion >= 9)
        assertEquals("MULTIPLE_CHOICE", document.formFields.single().type.name)
        assertEquals(
            listOf(
                "choice-1" to "Keamanan",
                "choice-2" to "Kondisi struktur",
                "choice-3" to "Kerapian",
            ),
            document.formFields.single().options.map { it.id to it.label },
        )
    }

    @Test fun timelinePhotoModeCompilesIntoDatedTimelineBlock() {
        val document = QuickTemplateSchemaCompiler.createDocument(
            QuickTemplateDraft(documentTitle = "LAPORAN PROGRES", photoMode = QuickTemplatePhotoMode.TIMELINE),
        )
        val blocks = document.bodyBlocks.filterIsInstance<com.fotolapor.poc.docx.TemplateBodyBlock.Paragraph>()
            .flatMap { it.blocks }
        assertTrue(blocks.any { it is TokenBlock.PhotoTimeline })
    }

    @Test fun beforeAfterQuickModeCompilesIntoOnePairBlock() {
        val document = QuickTemplateSchemaCompiler.createDocument(
            QuickTemplateDraft(documentTitle = "SERVIS", photoMode = QuickTemplatePhotoMode.BEFORE_AFTER),
        )
        val tokens = document.bodyBlocks.filterIsInstance<com.fotolapor.poc.docx.TemplateBodyBlock.Paragraph>()
            .flatMap { it.blocks }
        assertTrue(tokens.contains(TokenBlock.PhotoPair("BEFORE", "AFTER")))
    }
}
