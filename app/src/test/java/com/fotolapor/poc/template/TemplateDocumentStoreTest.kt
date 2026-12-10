package com.fotolapor.poc.template

import com.fotolapor.poc.docx.TemplateBodyBlock
import com.fotolapor.poc.docx.TemplateCell
import com.fotolapor.poc.docx.TemplateDocument
import com.fotolapor.poc.docx.TemplateImage
import com.fotolapor.poc.docx.TemplatePageMargins
import com.fotolapor.poc.docx.TokenBlock
import com.fotolapor.poc.docx.PhotoFlowMapping
import com.fotolapor.poc.watermark.PhotoWatermarkConfig
import com.fotolapor.poc.docx.ReportFieldType
import com.fotolapor.poc.docx.TemplateFieldDefinition
import com.fotolapor.poc.docx.TemplateFieldOption
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.io.File

class TemplateDocumentStoreTest {

    @Test fun storesPhotoWatermarkDefaultsInSchemaThreeAndKeepsOlderSchemasReadable() {
        val directory = Files.createTempDirectory("fotolapor-watermark-store-").toFile()
        try {
            val store = TemplateDocumentStore(directory)
            val legacy = store.save("Legacy defaults", sampleTemplate())
            val defaults = PhotoWatermarkConfig(
                enabled = true,
                includeDate = false,
                includeTime = true,
                includeLocation = true,
                includeGps = true,
                includeStaff = false,
                includeJob = true,
                includeNote = true
            )

            val saved = store.save(
                "Watermark defaults",
                sampleTemplate().copy(photoWatermarkDefaults = defaults)
            )

            assertEquals(3, saved.schemaVersion)
            assertEquals(defaults, store.load(saved.id).photoWatermarkDefaults)
            assertEquals(1, store.load(legacy.id).schemaVersion)
            assertEquals(PhotoWatermarkConfig(), store.load(legacy.id).photoWatermarkDefaults)
        } finally {
            directory.deleteRecursively()
        }
    }
    @Test fun storesMappedPhotoFlowsInSchemaFourAndKeepsSchemaThreeReadable() {
        val directory = Files.createTempDirectory("fotolapor-photo-flow-store-").toFile()
        try {
            val store = TemplateDocumentStore(directory)
            val tokens = listOf(TokenBlock.PhotoList, TokenBlock.PhotoGrid(2))
            val mapped = sampleTemplate().copy(
                blocks = tokens,
                schemaVersion = 4,
                bodyBlocks = listOf(TemplateBodyBlock.Paragraph(tokens)),
                photoFlowMappings = listOf(
                    PhotoFlowMapping("BEFORE"),
                    PhotoFlowMapping("BEFORE", allowRepeat = true),
                ),
            )
            val legacy = store.save(
                "Legacy schema three",
                sampleTemplate().copy(photoWatermarkDefaults = PhotoWatermarkConfig(includeDate = false)),
            )

            val saved = store.save("Mapped photo flows", mapped, sourceKind = "DOCX")
            val loaded = store.load(saved.id)

            assertEquals(4, saved.schemaVersion)
            assertEquals(mapped.photoFlowMappings, loaded.photoFlowMappings)
            assertEquals(3, store.load(legacy.id).schemaVersion)
            assertTrue(store.load(legacy.id).photoFlowMappings.isEmpty())
        } finally {
            directory.deleteRecursively()
        }
    }
    @Test fun storesPhotosPerPageInSchemaFiveAndKeepsSchemaFourPhotoMappingsReadable() {
        val directory = Files.createTempDirectory("fotolapor-page-limit-store-").toFile()
        try {
            val store = TemplateDocumentStore(directory)
            val grid = TokenBlock.PhotoGrid(2)
            val legacySchemaFour = sampleTemplate().copy(
                blocks = listOf(grid),
                schemaVersion = 4,
                bodyBlocks = listOf(TemplateBodyBlock.Paragraph(listOf(grid))),
                photoFlowMappings = listOf(PhotoFlowMapping("BEFORE")),
            )
            val legacy = store.save("Mapped schema four", legacySchemaFour, sourceKind = "DOCX")
            val custom = TemplateDocument(
                blocks = listOf(grid),
                scalarTokens = emptySet(),
                unknownTokens = emptyList(),
                schemaVersion = 2,
                bodyBlocks = listOf(TemplateBodyBlock.Paragraph(listOf(grid))),
                photosPerPage = 2,
            )

            val saved = store.save("Two photos per page", custom)
            val loaded = store.load(saved.id)

            assertEquals(4, legacy.schemaVersion)
            assertEquals(legacySchemaFour.photoFlowMappings, store.load(legacy.id).photoFlowMappings)
            assertTrue(store.load(legacy.id).photosPerPage == null)
            assertEquals(5, saved.schemaVersion)
            assertEquals(2, loaded.photosPerPage)
            assertEquals(listOf(grid), loaded.blocks)
            assertTrue(loaded.photoFlowMappings.isEmpty())
        } finally {
            directory.deleteRecursively()
        }
    }
    @Test fun storesStableFormFieldsAndReportFieldLayoutInSchemaSix() {
        val directory = Files.createTempDirectory("fotolapor-form-schema-store-").toFile()
        try {
            val store = TemplateDocumentStore(directory)
            val fields = listOf(
                TemplateFieldDefinition(
                    fieldId = "condition",
                    type = ReportFieldType.SINGLE_CHOICE,
                    label = "Kondisi",
                    required = true,
                    options = listOf(TemplateFieldOption("good", "Baik"), TemplateFieldOption("follow-up", "Perlu tindak lanjut")),
                ),
            )
            val fieldToken = TokenBlock.ReportField("condition")
            val document = sampleTemplate().copy(
                blocks = listOf(TokenBlock.Text("Status: "), fieldToken),
                bodyBlocks = listOf(TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("Status: "), fieldToken))),
                formFields = fields,
            )

            val saved = store.save("Dynamic inspection", document)
            val loaded = store.load(saved.id)

            assertEquals(6, saved.schemaVersion)
            assertEquals(fields, loaded.formFields)
            assertEquals(document.blocks, loaded.blocks)
            assertEquals(document.bodyBlocks, loaded.bodyBlocks)
        } finally {
            directory.deleteRecursively()
        }
    }
    @Test fun storesRepeatableRowsInSchemaSevenAndKeepsSchemaSixReadable() {
        val directory = Files.createTempDirectory("fotolapor-repeatable-row-store-").toFile()
        try {
            val store = TemplateDocumentStore(directory)
            val legacyField = TemplateFieldDefinition(
                "condition",
                ReportFieldType.SHORT_TEXT,
                "Kondisi Rak",
            )
            val legacyToken = TokenBlock.ReportField(legacyField.fieldId)
            val legacy = store.save(
                "Legacy dynamic template",
                sampleTemplate().copy(
                    blocks = listOf(legacyToken),
                    bodyBlocks = listOf(TemplateBodyBlock.Paragraph(listOf(legacyToken))),
                    formFields = listOf(legacyField),
                ),
            )
            val rowField = TemplateFieldDefinition(
                "work-items",
                ReportFieldType.REPEATABLE_ROW,
                "Detail pekerjaan",
                options = listOf(
                    TemplateFieldOption("item", "Item"),
                    TemplateFieldOption("status", "Status"),
                ),
            )
            val rowToken = TokenBlock.ReportField(rowField.fieldId)
            val saved = store.save(
                "Maintenance table",
                sampleTemplate().copy(
                    blocks = listOf(rowToken),
                    bodyBlocks = listOf(TemplateBodyBlock.Paragraph(listOf(rowToken))),
                    formFields = listOf(rowField),
                ),
            )

            assertEquals(6, legacy.schemaVersion)
            assertEquals(legacyField, store.load(legacy.id).formFields.single())
            assertEquals(7, saved.schemaVersion)
            assertEquals(rowField, store.load(saved.id).formFields.single())
            assertEquals(rowToken, store.load(saved.id).blocks.single())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun storesNamedPhotoCategoriesInSchemaEightAndLeavesSchemaSevenReadable() {
        val directory = Files.createTempDirectory("fotolapor-photo-category-store-").toFile()
        try {
            val store = TemplateDocumentStore(directory)
            val legacyField = TemplateFieldDefinition(
                "rows",
                ReportFieldType.REPEATABLE_ROW,
                "Detail",
                options = listOf(
                    TemplateFieldOption("item", "Item"),
                    TemplateFieldOption("status", "Status"),
                ),
            )
            val legacyToken = TokenBlock.ReportField(legacyField.fieldId)
            val legacy = store.save(
                "Repeatable schema seven",
                sampleTemplate().copy(
                    schemaVersion = 7,
                    blocks = listOf(legacyToken),
                    bodyBlocks = listOf(TemplateBodyBlock.Paragraph(listOf(legacyToken))),
                    formFields = listOf(legacyField),
                ),
            )
            val categories = listOf(
                com.fotolapor.poc.docx.TemplatePhotoCategory("area-entry-01", "Area Masuk"),
                com.fotolapor.poc.docx.TemplatePhotoCategory("area-rack-02", "Rak Penyimpanan"),
            )
            val photoToken = TokenBlock.PhotoGrid(2)
            val document = sampleTemplate().copy(
                blocks = listOf(photoToken),
                bodyBlocks = listOf(TemplateBodyBlock.Paragraph(listOf(photoToken))),
                photoFlowMappings = listOf(PhotoFlowMapping("area-entry-01")),
                photoCategories = categories,
            )

            val saved = store.save("Named warehouse areas", document)
            val loaded = store.load(saved.id)

            assertEquals(8, saved.schemaVersion)
            assertEquals(categories, loaded.photoCategories)
            assertEquals(listOf(PhotoFlowMapping("area-entry-01")), loaded.photoFlowMappings)
            assertEquals(7, store.list().single { it.id == legacy.id }.schemaVersion)
            assertTrue(store.load(legacy.id).photoCategories.isEmpty())
            assertEquals(ReportFieldType.REPEATABLE_ROW, store.load(legacy.id).formFields.single().type)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun rejectsCustomFieldsWithoutPresentationReference() {
        val directory = Files.createTempDirectory("fotolapor-unreferenced-field-store-").toFile()
        try {
            val store = TemplateDocumentStore(directory)
            val invalid = sampleTemplate().copy(
                formFields = listOf(
                    TemplateFieldDefinition(
                        fieldId = "orphan",
                        type = ReportFieldType.SHORT_TEXT,
                        label = "Temuan",
                    ),
                ),
            )

            val failure = runCatching { store.save("Invalid field", invalid) }.exceptionOrNull()

            assertTrue(failure is TemplateStoreException)
            assertEquals(TemplateStoreError.CORRUPT, (failure as TemplateStoreException).code)
            assertTrue(store.list().isEmpty())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun rejectsPhotosPerPageOutsideTheEditorRange() {
        val directory = Files.createTempDirectory("fotolapor-page-limit-invalid-").toFile()
        try {
            val store = TemplateDocumentStore(directory)
            val grid = TokenBlock.PhotoGrid(2)
            val invalid = TemplateDocument(
                blocks = listOf(grid),
                scalarTokens = emptySet(),
                unknownTokens = emptyList(),
                schemaVersion = 5,
                bodyBlocks = listOf(TemplateBodyBlock.Paragraph(listOf(grid))),
                photosPerPage = 13,
            )

            val failure = runCatching { store.save("Invalid page limit", invalid) }.exceptionOrNull()

            assertTrue(failure is TemplateStoreException)
            assertEquals(TemplateStoreError.CORRUPT, (failure as TemplateStoreException).code)
            assertTrue(store.list().isEmpty())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun invalidPhotoFlowMappingsAreRejectedWithoutLeavingAStoredTemplate() {
        val directory = Files.createTempDirectory("fotolapor-invalid-photo-flow-store-").toFile()
        try {
            val store = TemplateDocumentStore(directory)
            val tokens = listOf(TokenBlock.PhotoList, TokenBlock.PhotoGrid(2))
            val invalid = sampleTemplate().copy(
                blocks = tokens,
                schemaVersion = 4,
                bodyBlocks = listOf(TemplateBodyBlock.Paragraph(tokens)),
                photoFlowMappings = listOf(PhotoFlowMapping("UNSUPPORTED")),
            )

            val failure = runCatching { store.save("Invalid mapping", invalid, sourceKind = "DOCX") }
                .exceptionOrNull()

            assertTrue(failure is TemplateStoreException)
            assertEquals(TemplateStoreError.CORRUPT, (failure as TemplateStoreException).code)
            assertTrue(store.list().isEmpty())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun savesAndReloadsTheCompleteNormalizedDocument() {
        val directory = Files.createTempDirectory("fotolapor-template-store-").toFile()
        try {
            val store = TemplateDocumentStore(directory)
            val template = sampleTemplate()
            assertTrue(store.list().isEmpty())

            val saved = store.save("Kunjungan lokasi", template)

            assertEquals("Kunjungan lokasi", saved.name)
            assertEquals(listOf(saved), store.list())
            val loaded = store.load(saved.id)
            assertEquals(template.schemaVersion, loaded.schemaVersion)
            assertEquals(template.blocks, loaded.blocks)
            assertEquals(template.scalarTokens, loaded.scalarTokens)
            assertEquals(template.unknownTokens, loaded.unknownTokens)
            assertEquals(template.bodyText, loaded.bodyText)
            assertEquals(template.headerText, loaded.headerText)
            assertEquals(template.tableCells, loaded.tableCells)
            assertEquals(template.imageParts, loaded.imageParts)
            assertEquals(template.headerBlocks, loaded.headerBlocks)
            assertEquals(template.pageMargins, loaded.pageMargins)
            assertEquals(template.bodyBlocks, loaded.bodyBlocks)
            assertEquals(template.pageWidthPoints, loaded.pageWidthPoints)
            assertEquals(template.pageHeightPoints, loaded.pageHeightPoints)
            assertEquals(template.images.single().partName, loaded.images.single().partName)
            assertArrayEquals(template.images.single().bytes, loaded.images.single().bytes)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun storesSchemaTwoInlineImagesAndKeepsSchemaOneReadable() {
        val directory = Files.createTempDirectory("fotolapor-template-store-").toFile()
        try {
            val store = TemplateDocumentStore(directory)
            val legacyTemplate = sampleTemplate()
            val legacy = store.save("Legacy", legacyTemplate)
            val bodyImagePart = "word/media/body.jpeg"
            val bodyParagraph = TemplateBodyBlock.Paragraph(listOf(
                TokenBlock.Text("Before "),
                TokenBlock.InlineImage(bodyImagePart, 91.25f, 47.5f),
                TokenBlock.Text(" after")
            ))
            val bodyTable = TemplateBodyBlock.Table(listOf(listOf(
                TemplateCell(listOf(listOf(
                    TokenBlock.Text("Cell "),
                    TokenBlock.InlineImage(bodyImagePart, 91.25f, 47.5f),
                    TokenBlock.Text(" tail")
                )))
            )))
            val inlineTemplate = legacyTemplate.copy(
                blocks = listOf(
                    TokenBlock.Text("Before "),
                    TokenBlock.InlineImage(bodyImagePart, 91.25f, 47.5f),
                    TokenBlock.Text(" after"),
                    TokenBlock.Text("Cell "),
                    TokenBlock.InlineImage(bodyImagePart, 91.25f, 47.5f),
                    TokenBlock.Text(" tail")
                ),
                imageParts = listOf("word/media/logo.png", bodyImagePart),
                images = listOf(
                    TemplateImage("word/media/logo.png", byteArrayOf(1, 2, 3, 4)),
                    TemplateImage(bodyImagePart, byteArrayOf(5, 6, 7, 8))
                ),
                schemaVersion = 2,
                bodyBlocks = listOf(bodyParagraph, bodyTable),
                headerImageParts = listOf("word/media/logo.png")
            )

            val stored = store.save("Inline images", inlineTemplate)
            val loaded = store.load(stored.id)

            assertEquals(2, stored.schemaVersion)
            assertEquals(inlineTemplate.schemaVersion, loaded.schemaVersion)
            assertEquals(inlineTemplate.blocks, loaded.blocks)
            assertEquals(inlineTemplate.bodyBlocks, loaded.bodyBlocks)
            assertEquals(inlineTemplate.imageParts, loaded.imageParts)
            assertEquals(inlineTemplate.headerImageParts, loaded.headerImageParts)
            assertEquals(1, store.load(legacy.id).schemaVersion)
            assertEquals(legacyTemplate.bodyBlocks, store.load(legacy.id).bodyBlocks)
            assertEquals(
                inlineTemplate.images.map { it.partName to it.bytes.toList() },
                loaded.images.map { it.partName to it.bytes.toList() }
            )
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun unknownPlaceholdersAreNeverPersisted() {
        val directory = Files.createTempDirectory("fotolapor-template-store-").toFile()
        try {
            val store = TemplateDocumentStore(directory)
            val invalid = sampleTemplate().copy(unknownTokens = listOf("{{CUSTOM_FIELD}}"))
            val failure = runCatching { store.save("Invalid", invalid) }.exceptionOrNull()

            assertTrue("Unknown-placeholder template must be rejected", failure is TemplateStoreException)
            assertTrue("Rejected template must not leave a stored record", store.list().isEmpty())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun fourthCustomTemplateIsBlockedWithoutDeletingSavedTemplates() {
        val directory = Files.createTempDirectory("fotolapor-template-store-").toFile()
        try {
            val store = TemplateDocumentStore(directory)
            val saved = (1..3).map { index -> store.save("Template $index", sampleTemplate()) }

            val failure = runCatching { store.save("Template 4", sampleTemplate()) }.exceptionOrNull()

            assertTrue("Fourth custom template must be blocked", failure is TemplateStoreException)
            assertEquals(TemplateStoreError.TEMPLATE_LIMIT_REACHED, (failure as TemplateStoreException).code)
            assertEquals(saved.map { it.id }.toSet(), store.list().map { it.id }.toSet())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun editingAFullLibraryDoesNotConsumeAnotherSlot() {
        val directory = Files.createTempDirectory("fotolapor-template-store-edit-full-").toFile()
        try {
            val store = TemplateDocumentStore(directory)
            val saved = (1..3).map { index -> store.save("Template $index", sampleTemplate()) }
            val originalIds = saved.map { it.id }.toSet()

            val edited = store.saveRevision(
                saved.first().id,
                saved.first().contentRevision,
                "Template 1 revisi",
                sampleTemplate().copy(bodyText = listOf("Revisi dua")),
            )

            assertEquals(2, edited.contentRevision)
            assertEquals(originalIds, store.list().map { it.id }.toSet())
            assertEquals(3, store.list().size)
            val failure = runCatching { store.save("Template 4", sampleTemplate()) }.exceptionOrNull()
            assertEquals(
                TemplateStoreError.TEMPLATE_LIMIT_REACHED,
                (failure as TemplateStoreException).code,
            )
            assertEquals(originalIds, store.list().map { it.id }.toSet())
            assertEquals(originalIds, store.list().map { it.id }.toSet())
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun deletingAnExplicitlySelectedTemplateFreesItsSlot() {
        val directory = Files.createTempDirectory("fotolapor-template-store-").toFile()
        try {
            val store = TemplateDocumentStore(directory)
            val saved = store.save("Old template", sampleTemplate())

            assertTrue(store.delete(saved.id))
            assertTrue(store.list().isEmpty())
            assertTrue(!store.delete(saved.id))
        } finally {
            directory.deleteRecursively()
        }
    }


    @Test fun newInAppTemplatePinsAnInitialContentRevisionAndHash() {
        val directory = Files.createTempDirectory("fotolapor-custom-template-revision-").toFile()
        try {
            val store = TemplateDocumentStore(directory)

            val saved = store.save("Custom template", sampleTemplate(), sourceKind = "IN_APP")

            assertEquals(1, saved.contentRevision)
            assertEquals("IN_APP", saved.sourceKind)
            assertTrue(saved.contentSha256.matches(Regex("[0-9a-f]{64}")))
            assertEquals(saved.contentSha256, store.list().single().contentSha256)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun editedTemplateKeepsTheReportPinnedRevisionAndSeparatesSchemaFromContentRevision() {
        val directory = Files.createTempDirectory("fotolapor-template-revisions-").toFile()
        try {
            val store = TemplateDocumentStore(directory)
            val originalDocument = sampleTemplate()
            val original = store.save("Field report", originalDocument, sourceKind = "IN_APP")
            val editedDocument = originalDocument.copy(
                blocks = listOf(TokenBlock.Text("Revised "), TokenBlock.Scalar("JUDUL")),
                bodyText = listOf("Revised {{JUDUL}}"),
                bodyBlocks = listOf(TemplateBodyBlock.Paragraph(
                    listOf(TokenBlock.Text("Revised "), TokenBlock.Scalar("JUDUL")),
                )),
                photoWatermarkDefaults = PhotoWatermarkConfig(includeDate = false),
            )

            val updated = store.saveRevision(original.id, 1, "Field report v2", editedDocument)
            val pinnedOriginal = store.loadPinnedRevision(
                original.id, 1, original.schemaVersion, original.contentSha256,
            )
            val pinnedUpdate = store.loadPinnedRevision(
                updated.id, 2, updated.schemaVersion, updated.contentSha256,
            )

            assertEquals(1, original.contentRevision)
            assertEquals(1, original.schemaVersion)
            assertEquals(2, updated.contentRevision)
            assertEquals(3, updated.schemaVersion)
            assertTrue(original.contentSha256 != updated.contentSha256)
            assertEquals(updated, store.list().single())
            assertEquals(original.name, pinnedOriginal.metadata.name)
            assertEquals(original.contentSha256, pinnedOriginal.metadata.contentSha256)
            assertEquals(originalDocument.bodyText, pinnedOriginal.document.bodyText)
            assertEquals(originalDocument.bodyBlocks, pinnedOriginal.document.bodyBlocks)
            assertEquals("Field report v2", pinnedUpdate.metadata.name)
            assertEquals(editedDocument.bodyText, pinnedUpdate.document.bodyText)
            assertEquals(updated.contentSha256, store.list().single().contentSha256)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun staleTemplateRevisionCannotOverwriteTheLatestDefinition() {
        val directory = Files.createTempDirectory("fotolapor-template-stale-revision-").toFile()
        try {
            val store = TemplateDocumentStore(directory)
            val original = store.save("Field report", sampleTemplate())
            val latest = store.saveRevision(
                original.id, original.contentRevision, "Field report v2",
                sampleTemplate().copy(bodyText = listOf("Revision two")),
            )

            val failure = runCatching {
                store.saveRevision(original.id, original.contentRevision, "Stale", sampleTemplate())
            }.exceptionOrNull()

            assertTrue(failure is TemplateStoreException)
            assertEquals(TemplateStoreError.REVISION_CONFLICT, (failure as TemplateStoreException).code)
            assertEquals(latest, store.list().single())
            assertEquals(listOf("Revision two"), store.load(original.id).bodyText)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun unknownStoredTemplateSchemaIsRejectedExplicitly() {
        val directory = Files.createTempDirectory("fotolapor-unknown-template-schema-").toFile()
        try {
            val store = TemplateDocumentStore(directory)
            val saved = store.save("Future schema", sampleTemplate())
            setStoredSchemaVersion(File(directory, "${saved.id}.fltpl"), 99)

            val failure = runCatching { store.load(saved.id) }.exceptionOrNull()

            assertTrue(failure is TemplateStoreException)
            assertEquals(TemplateStoreError.UNSUPPORTED_SCHEMA, (failure as TemplateStoreException).code)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun contentHashIncludesTheStoredTemplateName() {
        val directory = Files.createTempDirectory("fotolapor-template-name-hash-").toFile()
        try {
            val store = TemplateDocumentStore(directory)
            val first = store.save("Template A", sampleTemplate())
            val second = store.save("Template B", sampleTemplate())

            assertTrue(first.contentSha256 != second.contentSha256)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun legacyV1TemplateHasAHashBeforeItCanBeSelected() {
        val directory = Files.createTempDirectory("fotolapor-template-v1-hash-").toFile()
        try {
            val store = TemplateDocumentStore(directory)
            val saved = store.save("Legacy template", sampleTemplate())
            downgradeToLegacyFormatV1(File(directory, "${saved.id}.fltpl"))

            val listed = store.list().single()

            assertEquals(saved.id, listed.id)
            assertEquals(saved.contentSha256, listed.contentSha256)
            assertTrue(listed.contentSha256.matches(Regex("[0-9a-f]{64}")))
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun currentFormatWithMissingContentHashIsCorruptNotLegacy() {
        val directory = Files.createTempDirectory("fotolapor-template-v2-hash-").toFile()
        try {
            val store = TemplateDocumentStore(directory)
            val saved = store.save("Missing hash", sampleTemplate())
            clearCurrentFormatHash(File(directory, "${saved.id}.fltpl"))

            val failure = try {
                store.list()
                null
            } catch (error: TemplateStoreException) {
                error
            }

            assertEquals(TemplateStoreError.CORRUPT, failure?.code)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun softDeleteHidesTemplateFreesSlotAndRetainsItsPinnedDefinition() {
        val directory = Files.createTempDirectory("fotolapor-soft-delete-template-").toFile()
        try {
            val store = TemplateDocumentStore(directory)
            val saved = (1..3).map { index -> store.save("Template $index", sampleTemplate()) }
            val pinnedDocument = store.load(saved[1].id)

            assertTrue(store.softDelete(saved[1].id))

            assertEquals(setOf(saved[0].id, saved[2].id), store.list().map { it.id }.toSet())
            val retainedDocument = store.load(saved[1].id)
            assertEquals(pinnedDocument.copy(images = emptyList()), retainedDocument.copy(images = emptyList()))
            assertEquals(pinnedDocument.images.size, retainedDocument.images.size)
            pinnedDocument.images.zip(retainedDocument.images).forEach { (expected, actual) ->
                assertEquals(expected.partName, actual.partName)
                assertArrayEquals(expected.bytes, actual.bytes)
            }
            assertFalse(store.softDelete(saved[1].id))
            val fourth = store.save("Template 4", sampleTemplate())
            assertEquals(3, store.list().size)
            assertTrue(store.list().any { it.id == fourth.id })
            val retainedAfterSlotReuse = store.load(saved[1].id)
            assertEquals(pinnedDocument.copy(images = emptyList()), retainedAfterSlotReuse.copy(images = emptyList()))
            assertEquals(pinnedDocument.images.size, retainedAfterSlotReuse.images.size)
            pinnedDocument.images.zip(retainedAfterSlotReuse.images).forEach { (expected, actual) ->
                assertEquals(expected.partName, actual.partName)
                assertArrayEquals(expected.bytes, actual.bytes)
            }
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun downgradeToLegacyFormatV1(file: File) {
        val legacyRecord = java.io.DataInputStream(java.io.FileInputStream(file)).use { input ->
            val magic = input.readInt()
            assertEquals(2, input.readInt())
            val nameBytes = readLengthPrefixedBytes(input)
            val schemaVersion = input.readInt()
            input.readInt()
            readLengthPrefixedBytes(input)
            readLengthPrefixedBytes(input)
            val document = input.readBytes()
            java.io.ByteArrayOutputStream().also { bytes ->
                java.io.DataOutputStream(bytes).use { output ->
                    output.writeInt(magic)
                    output.writeInt(1)
                    output.writeInt(nameBytes.size)
                    output.write(nameBytes)
                    output.writeInt(schemaVersion)
                    output.write(document)
                }
            }.toByteArray()
        }
        file.writeBytes(legacyRecord)
    }

    private fun clearCurrentFormatHash(file: File) {
        val record = java.io.DataInputStream(java.io.FileInputStream(file)).use { input ->
            val magic = input.readInt()
            assertEquals(2, input.readInt())
            val nameBytes = readLengthPrefixedBytes(input)
            val schemaVersion = input.readInt()
            val contentRevision = input.readInt()
            val sourceKindBytes = readLengthPrefixedBytes(input)
            readLengthPrefixedBytes(input)
            val document = input.readBytes()
            java.io.ByteArrayOutputStream().also { bytes ->
                java.io.DataOutputStream(bytes).use { output ->
                    output.writeInt(magic)
                    output.writeInt(2)
                    output.writeInt(nameBytes.size)
                    output.write(nameBytes)
                    output.writeInt(schemaVersion)
                    output.writeInt(contentRevision)
                    output.writeInt(sourceKindBytes.size)
                    output.write(sourceKindBytes)
                    output.writeInt(0)
                    output.write(document)
                }
            }.toByteArray()
        }
        file.writeBytes(record)
    }

    private fun readLengthPrefixedBytes(input: java.io.DataInputStream): ByteArray {
        val length = input.readInt()
        return ByteArray(length).also(input::readFully)
    }

    private fun setStoredSchemaVersion(file: File, schemaVersion: Int) {
        java.io.RandomAccessFile(file, "rw").use { record ->
            record.seek(8L)
            val nameByteCount = record.readInt()
            record.seek(12L + nameByteCount)
            record.writeInt(schemaVersion)
        }
    }

    private fun sampleTemplate() = TemplateDocument(
        blocks = listOf(TokenBlock.Text("Laporan "), TokenBlock.Scalar("JUDUL"), TokenBlock.PhotoList),
        scalarTokens = linkedSetOf("JUDUL", "PETUGAS"),
        unknownTokens = emptyList(),
        bodyText = listOf("Laporan {{JUDUL}}", "{{FOTO_LIST}}"),
        headerText = listOf("Contoh header"),
        tableCells = listOf("Petugas", "{{PETUGAS}}"),
        imageParts = listOf("word/media/logo.png"),
        images = listOf(TemplateImage("word/media/logo.png", byteArrayOf(1, 2, 3, 4))),
        headerBlocks = listOf(TokenBlock.Text("FotoLapor "), TokenBlock.Scalar("PETUGAS")),
        pageMargins = TemplatePageMargins(30f, 32f, 34f, 40f),
        schemaVersion = 1,
        bodyBlocks = listOf(
            TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("Judul: "), TokenBlock.Scalar("JUDUL"))),
            TemplateBodyBlock.Table(listOf(listOf(
                TemplateCell(listOf(listOf(TokenBlock.Text("Petugas")))),
                TemplateCell(listOf(listOf(TokenBlock.Scalar("PETUGAS"))))
            )))
        ),
        pageWidthPoints = 595f,
        pageHeightPoints = 842f
    )
    @Test fun multipleChoiceUsesSchemaNineAndLeavesSchemaEightRevisionsReadable() {
        val directory = Files.createTempDirectory("fotolapor-multi-choice-store-").toFile()
        try {
            val store = TemplateDocumentStore(directory)
            val legacyField = TemplateFieldDefinition(
                "legacy-condition",
                ReportFieldType.SHORT_TEXT,
                "Kondisi lama",
            )
            val legacyToken = TokenBlock.ReportField(legacyField.fieldId)
            val legacy = store.save(
                "Schema eight text field",
                sampleTemplate().copy(
                    schemaVersion = 8,
                    blocks = listOf(legacyToken),
                    bodyBlocks = listOf(TemplateBodyBlock.Paragraph(listOf(legacyToken))),
                    formFields = listOf(legacyField),
                ),
            )

            val type = ReportFieldType.values().firstOrNull { it.name == "MULTIPLE_CHOICE" }
            assertEquals("MULTIPLE_CHOICE", type?.name)
            val field = TemplateFieldDefinition(
                "finding-types",
                requireNotNull(type),
                "Jenis Temuan",
                options = listOf(
                    TemplateFieldOption("safety", "Keamanan"),
                    TemplateFieldOption("structure", "Kondisi struktur"),
                ),
            )
            val fieldToken = TokenBlock.ReportField(field.fieldId)
            val created = store.save(
                "Multiple-choice template",
                sampleTemplate().copy(
                    schemaVersion = 8,
                    blocks = listOf(fieldToken),
                    bodyBlocks = listOf(TemplateBodyBlock.Paragraph(listOf(fieldToken))),
                    formFields = listOf(field),
                ),
            )
            val loaded = store.load(created.id)

            assertEquals(8, store.load(legacy.id).schemaVersion)
            assertEquals(legacyField, store.load(legacy.id).formFields.single())
            assertEquals(9, created.schemaVersion)
            assertEquals(field, loaded.formFields.single())
            assertEquals(fieldToken, loaded.blocks.single())
            assertEquals(created.contentSha256, store.list().single { it.id == created.id }.contentSha256)
        } finally {
            directory.deleteRecursively()
        }
    }
}
