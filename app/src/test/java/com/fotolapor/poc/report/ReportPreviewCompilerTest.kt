package com.fotolapor.poc.report

import com.fotolapor.poc.docx.TemplateBodyBlock
import com.fotolapor.poc.docx.TemplateDocument
import com.fotolapor.poc.docx.TemplatePageMargins
import com.fotolapor.poc.docx.CanvasElement
import com.fotolapor.poc.docx.CanvasElementKind
import com.fotolapor.poc.docx.PhotoFlowMapping
import com.fotolapor.poc.template.StoredTemplate
import com.fotolapor.poc.template.StoredTemplateRevision
import com.fotolapor.poc.docx.TokenBlock
import com.fotolapor.poc.docx.ReportFieldType
import com.fotolapor.poc.docx.TemplateFieldOption
import com.fotolapor.poc.template.CustomTemplateBlock
import com.fotolapor.poc.template.CustomTemplateBlockKind
import com.fotolapor.poc.template.CustomTemplateDocumentFactory
import com.fotolapor.poc.template.TemplateDocumentStore
import java.nio.file.Files
import com.fotolapor.poc.layout.FitMode
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.PhotoFitMode
import com.fotolapor.poc.report.data.PhotoPlacementV1
import com.fotolapor.poc.report.data.ReportDraft
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportPreviewCompilerTest {
    @Test fun cameraFirstReportDoesNotAskForOptionalFieldsButKeepsEvidenceAndMissingPhotoWarnings() {
        val general = BuiltInTemplates.all.single { it.id == "builtin.general" }
        val normal = report(template = general, location = null)
        val quick = normal.copy(projectId = "documentation-v1")
        val photos = listOf(photo("one"))
        val legacyWarnings = compile(normal, photos).warnings.map { it.id }
        assertTrue(legacyWarnings.contains("missing-location"))
        assertTrue(legacyWarnings.contains("missing-report-note"))
        assertTrue(compile(quick, photos).warnings.isEmpty())
        assertTrue(compile(quick, emptyList()).warnings.any { it.id == "no-photos" })
        val broken = ReportPreviewCompiler.compile(
            report = quick,
            orderedPhotos = photos,
            photoWatermarkConfig = ReportPhotoWatermarkConfigV1(),
            photoPlacements = mapOf("one" to PhotoPlacementV1.DEFAULT),
            evidenceStates = mapOf("one" to "BROKEN"),
        )
        assertTrue(broken.warnings.any { it.id == "evidence-broken" })
    }

    @Test fun allCatalogTemplatesKeepTheirCanonicalBlocksAfterEditingAndReloading() {
        val directory = Files.createTempDirectory("catalog-duplicate").toFile()
        try {
            val store = TemplateDocumentStore(directory)
            for (template in BuiltInTemplates.all) {
                val duplicate = duplicateCatalogTemplate(template)
                val editor = duplicate.editor
                val compiled = CustomTemplateDocumentFactory.create(
                    blocks = editor.blocks,
                    orientation = editor.orientation,
                    modernDesign = true,
                    originalDocument = duplicate.source,
                )
                val saved = store.save(template.name, compiled)
                val reloaded = store.loadPinnedRevision(saved.id, saved.contentRevision, saved.schemaVersion, saved.contentSha256)
                assertEquals(template.id, duplicate.source.bodyBlocks, reloaded.document.bodyBlocks)
                assertEquals(template.id, duplicate.source.photoCompositionV2, reloaded.document.photoCompositionV2)
                if (duplicate.source.photoCompositionV2) {
                    assertEquals(com.fotolapor.poc.docx.TEMPLATE_EDITORIAL_SCHEMA_VERSION, saved.schemaVersion)
                    assertNotNull(reloaded.document.editorialDesign)
                    assertEquals(duplicate.source.editorialDesign, reloaded.document.editorialDesign)
                }
                assertEquals(template.id, duplicate.source.headerBlocks, reloaded.document.headerBlocks)
                assertEquals(template.id, duplicate.source.formFields, reloaded.document.formFields)
                assertEquals(template.id, duplicate.source.photoFlowMappings, reloaded.document.photoFlowMappings)
                assertEquals(template.id, duplicate.source.photoWatermarkDefaults, reloaded.document.photoWatermarkDefaults)
                assertEquals(template.id, editor.blocks, CustomTemplateDocumentFactory.editDefinition(reloaded.document).blocks)
                store.delete(saved.id)
            }
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun savedCatalogDuplicateUsesTheSameTableAndGalleryForPreviewAndPdf() {
        val template = BuiltInTemplates.all.single { it.id == "builtin.inspection" }
        val directory = Files.createTempDirectory("catalog-preview").toFile()
        try {
            val duplicate = duplicateCatalogTemplate(template)
            val store = TemplateDocumentStore(directory)
            val saved = store.save(
                "Salinan inspeksi",
                CustomTemplateDocumentFactory.create(
                    duplicate.editor.blocks,
                    modernDesign = true,
                    originalDocument = duplicate.source,
                ),
            )
            val stored = store.loadPinnedRevision(saved.id, saved.contentRevision, saved.schemaVersion, saved.contentSha256)
            val builtInReport = report(template = template)
            val customReport = builtInReport.copy(
                templateId = saved.id,
                templateName = saved.name,
                templateSchemaVersion = saved.schemaVersion,
                templateContentRevision = saved.contentRevision,
                templateDefinitionSha256 = saved.contentSha256,
            )
            for (count in listOf(0, 1, 3, 4)) {
                val photos = List(count) { index -> photo("photo-$index", order = index).copy(sourceSha256 = "a".repeat(64)) }
                val placements = photos.associate { it.id to PhotoPlacementV1.DEFAULT }
                val values = mapOf("inspection-ref" to "CHK-15", "inspection-severity" to "major")
                val builtin = ReportPreviewCompiler.compile(
                    builtInReport, photos, ReportPhotoWatermarkConfigV1(), placements, reportFieldValues = values,
                )
                val custom = ReportPreviewCompiler.compile(
                    customReport, photos, ReportPhotoWatermarkConfigV1(), placements, stored, values,
                )
                assertNull(custom.blockingError)
                assertEquals(builtin.warnings, custom.warnings)
                assertEquals(builtin.plan?.pages, custom.plan?.pages)
                assertEquals(builtin.plan?.reportWatermarkSnapshot?.config, custom.plan?.reportWatermarkSnapshot?.config)
                assertTrue("Mayor" in planText(custom))
                assertEquals(custom.plan, ProductPdfExportSnapshot.create(custom, photos).layoutPlan)
            }
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun compilesPinnedTemplateFromActualReportAndDoesNotRetainCallerPhotoList() {
        val report = report(revision = 4)
        val photos = mutableListOf(
            photo("P-2", order = 0),
            photo("P-1", order = 1),
        )

        val result = compile(report, photos)
        photos.clear()

        assertNull(result.blockingError)
        assertEquals(4, result.snapshot.reportRevision)
        assertEquals(report.templateContentRevision, result.snapshot.templateContentRevision)
        assertEquals(report.templateDefinitionSha256, result.snapshot.templateDefinitionSha256)
        assertEquals(listOf("P-2", "P-1"), result.snapshot.photoIds)
        assertEquals(listOf("P-2", "P-1"), result.plan!!.pages.flatMap { page ->
            page.elements.filterIsInstance<LayoutElement.Photo>().map { it.photo.id }
        })
        assertTrue(runCatching { (result.snapshot.photoIds as MutableList<String>).add("P-3") }
            .exceptionOrNull() is UnsupportedOperationException)
    }

    @Test fun keepsUnmappedPhotosInTheLayoutAndReportsResolvableWarnings() {
        val ac = BuiltInTemplates.all.single { it.id == "builtin.ac" }
        val result = compile(
            report(template = ac, location = null),
            listOf(photo("mapped", category = "BEFORE"), photo("unmapped", category = "UNKNOWN")),
        )

        assertNull(result.blockingError)
        assertTrue(result.warnings.any { it.code == ReportPreviewWarningCode.UNMAPPED_PHOTOS })
        assertTrue(result.warnings.any { it.code == ReportPreviewWarningCode.MISSING_LOCATION })
        assertEquals(
            listOf("mapped", "unmapped"),
            result.plan!!.pages.flatMap { page ->
                page.elements.filterIsInstance<LayoutElement.Photo>().map { it.photo.id }
            },
        )
    }

    @Test fun requiredRepeatedComparisonChecksGroupsWithoutPairingByPosition() {
        compare(pairRepeat = true, pairRequired = true) { compile ->
            val onlyBefore = listOf(photo("before-1", "BEFORE"), photo("before-2", "BEFORE"))
            val missing = compile(onlyBefore)
            assertEquals(ReportPreviewBlockingError.PHOTO_PAIR_REQUIRED, missing.blockingError)
            assertNull(missing.plan)
            assertEquals(
                missing.blockingError?.comparisonMessage,
                runCatching { ProductPdfExportSnapshot.create(missing, onlyBefore) }.exceptionOrNull()?.message,
            )

            val complete = compile(onlyBefore + photo("after", "AFTER"))
            assertNull(complete.blockingError)
            assertFalse(planText(complete).any { it.startsWith("PASANGAN ") })
            assertFalse(planText(complete).contains("Belum ada foto"))
            assertEquals(listOf("before-1", "after", "before-2"), placedPhotoIds(complete))
        }
    }

    @Test fun singleComparisonRequiresAnExplicitPairWhenUnlinkedPhotosAreAmbiguous() {
        compare(pairRepeat = false, pairRequired = false) { compile ->
            val before = photo("before", "BEFORE")
            val after = photo("after", "AFTER")
            val extra = photo("extra", "BEFORE")
            assertEquals(
                ReportPreviewBlockingError.PHOTO_PAIR_AMBIGUOUS,
                compile(listOf(before, after, extra)).blockingError,
            )

            val sources = listOf(before.copy(pairId = "pair"), after.copy(pairId = "pair"), extra)
                .map { it.copy(sourceSha256 = "a".repeat(64)) }
            val linked = compile(sources)
            assertNull(linked.blockingError)
            assertEquals(listOf("before", "after", "extra"), placedPhotoIds(linked))
            assertEquals(listOf("extra"), linked.warnings.single {
                it.code == ReportPreviewWarningCode.COMPARISON_OVERFLOW
            }.photoIds)
            assertEquals(linked.plan, ProductPdfExportSnapshot.create(linked, sources).layoutPlan)
        }
    }

    @Test fun optionalComparisonRendersTheAvailableSideAndItsMissingPlaceholder() {
        compare(pairRepeat = false, pairRequired = false) { compile ->
            val missing = compile(listOf(photo("before", "BEFORE")))
            assertNull(missing.blockingError)
            assertEquals(listOf("before"), placedPhotoIds(missing))
            assertEquals(1, planText(missing).count { it == "Belum ada foto" })
        }
    }

    private fun placedPhotoIds(compilation: ReportPreviewCompilation): List<String> =
        compilation.plan!!.pages.flatMap { page ->
            page.elements.filterIsInstance<LayoutElement.Photo>().map { it.photo.id }
        }

    private fun compare(
        pairRepeat: Boolean,
        pairRequired: Boolean,
        assertions: ((List<PhotoEntity>) -> ReportPreviewCompilation) -> Unit,
    ) {
        val directory = Files.createTempDirectory("fotolapor-comparison-preview-").toFile()
        try {
            val store = TemplateDocumentStore(directory)
            val document = CustomTemplateDocumentFactory.create(
                listOf(
                    CustomTemplateBlock(
                        "comparison",
                        CustomTemplateBlockKind.PHOTO_PAIR,
                        pairRepeat = pairRepeat,
                        pairRequired = pairRequired,
                        pairStudioRules = true,
                    ),
                ),
            )
            val stored = store.save("Perbandingan", document, sourceKind = "IN_APP")
            val pinned = store.loadPinnedRevision(
                stored.id, stored.contentRevision, stored.schemaVersion, stored.contentSha256,
            )
            assertEquals(document, pinned.document)
            val report = report().copy(
                templateId = stored.id,
                templateName = stored.name,
                templateSchemaVersion = stored.schemaVersion,
                templateContentRevision = stored.contentRevision,
                templateDefinitionSha256 = stored.contentSha256,
            )
            assertions { photos ->
                ReportPreviewCompiler.compile(
                    report = report,
                    orderedPhotos = photos,
                    photoWatermarkConfig = ReportPhotoWatermarkConfigV1(),
                    photoPlacements = photos.associate { it.id to PhotoPlacementV1.DEFAULT },
                    customTemplate = pinned,
                )
            }
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun rejectsUnavailablePinnedTemplateAsBlockingInsteadOfFallingBackToLatest() {
        val current = report()
        val stale = current.copy(templateContentRevision = current.templateContentRevision + 100)

        val result = compile(stale, listOf(photo("P-1")))

        assertNotNull(result.blockingError)
        assertNull(result.plan)
        assertTrue(result.isBlocking)
    }

    @Test fun compilesLatestReportRevisionAndKeepsTwentyMixedPhotosInsideReservedFooter() {
        val original = report(revision = 2)
        val latest = original.copy(revision = 3)
        val photos = (0 until 20).map { index ->
            photo(
                id = "P%02d".format(index + 1),
                order = index,
                width = if (index % 2 == 0) 1200 else 1800,
                height = if (index % 2 == 0) 1800 else 1200,
            )
        }

        val result = compile(latest, photos)
        val plan = result.plan!!
        val placed = plan.pages.flatMap { page -> page.elements.filterIsInstance<LayoutElement.Photo>() }

        assertEquals(3, result.snapshot.reportRevision)
        assertEquals(20, placed.size)
        assertEquals(photos.map { it.id }, placed.map { it.photo.id })
        assertTrue(plan.pages.size > 1)
        assertTrue(plan.pages.all { page ->
            page.elements.all { element ->
                element.bounds.left >= page.footer.left &&
                    element.bounds.right <= page.footer.right &&
                    element.bounds.top >= 0f && element.bounds.bottom <= page.footer.top
            } && page.footer.bottom < page.heightPoints
        })
        plan.pages.forEach { page ->
            val frames = page.elements.filterIsInstance<LayoutElement.Photo>()
            frames.forEachIndexed { index, left ->
                frames.drop(index + 1).forEach { right ->
                    assertFalse("photo frames overlap on one page", overlaps(left.bounds, right.bounds))
                }
            }
        }
    }

    @Test fun warnsWhenTheTemplateHasNoPhotosWithoutBlockingAValidPreview() {
        val result = compile(report(), emptyList())

        assertNull(result.blockingError)
        assertTrue(result.warnings.any { it.code == ReportPreviewWarningCode.NO_PHOTOS })
        assertNotNull(result.plan)
        assertFalse(result.isBlocking)
    }

    @Test fun blocksWhenPersistedWatermarkVersionDoesNotMatchThePinnedReport() {
        val result = compile(report().copy(photoWatermarkConfigVersion = 2), emptyList())

        assertEquals(ReportPreviewBlockingError.WATERMARK_CONFIG_INVALID, result.blockingError)
        assertNull(result.plan)
    }

    @Test fun blocksWhenAReportPhotoHasNoResolvedPlacement() {
        val photo = photo("P-1")

        val result = compile(report(), listOf(photo), emptyMap())

        assertEquals(ReportPreviewBlockingError.PHOTO_DATA_INVALID, result.blockingError)
        assertNull(result.plan)
    }

    @Test fun storesAndUsesResolvedPlacementInTheSharedPlan() {
        val photo = photo("P-1")
        val placement = PhotoPlacementV1(PhotoFitMode.COVER, focalX = 2_000, focalY = 6_000, zoomPermille = 1_600)

        val result = compile(report(), listOf(photo), mapOf(photo.id to placement))
        val placed = result.plan!!.pages.flatMap { it.elements.filterIsInstance<LayoutElement.Photo>() }.single()

        assertEquals(FitMode.COVER, placed.fitMode)
        assertEquals(placement, result.snapshot.photoPlacements.getValue(photo.id))
        assertTrue(placed.cropGeometry.sourceRect.width < 1.0)
    }

    @Test fun productPdfSnapshotFreezesPinnedPreviewAndOriginalPhotoOrder() {
        val inputPhotos = listOf(
            photo("photo-b", order = 0).copy(sourceSha256 = "b".repeat(64)),
            photo("photo-a", order = 1).copy(sourceSha256 = "a".repeat(64)),
        )
        val compilation = compile(report(revision = 41), inputPhotos)
        val callerOwnedPhotos = inputPhotos.toMutableList()

        val snapshot = ProductPdfExportSnapshot.create(compilation, callerOwnedPhotos)
        callerOwnedPhotos.clear()

        assertEquals(41, snapshot.previewSnapshot.reportRevision)
        assertEquals(compilation.snapshot.templateSchemaVersion, snapshot.previewSnapshot.templateSchemaVersion)
        assertEquals(compilation.snapshot.templateContentRevision, snapshot.previewSnapshot.templateContentRevision)
        assertEquals(compilation.snapshot.templateDefinitionSha256, snapshot.previewSnapshot.templateDefinitionSha256)
        assertEquals(compilation.snapshot.photoWatermarkConfig, snapshot.previewSnapshot.photoWatermarkConfig)
        assertEquals(listOf("photo-b", "photo-a"), snapshot.previewSnapshot.photoIds)
        assertEquals(listOf("photo-b", "photo-a"), snapshot.photoSources.map { it.id })
        assertEquals(listOf("b".repeat(64), "a".repeat(64)), snapshot.photoSources.map { it.sourceSha256 })
        assertEquals(
            listOf("photo-b", "photo-a"),
            snapshot.layoutPlan.pages.flatMap { page ->
                page.elements.filterIsInstance<LayoutElement.Photo>().map { it.photo.id }
            },
        )
        assertTrue(snapshot.layoutPlan.pages.all { page ->
            page.elements.all { it.bounds.bottom <= page.footer.top }
        })
    }

    @Test fun productPdfSnapshotAllowsRepeatedTemplatePlacementsButRejectsMissingOrForeignPhotos() {
        val photos = listOf(
            photo("photo-a", order = 0).copy(sourceSha256 = "a".repeat(64)),
            photo("photo-b", order = 1).copy(sourceSha256 = "b".repeat(64)),
        )
        val compilation = compile(report(revision = 43), photos)
        val plan = requireNotNull(compilation.plan)
        val firstPhoto = plan.pages.asSequence()
            .flatMap { it.elements.asSequence() }
            .filterIsInstance<LayoutElement.Photo>()
            .first()

        val repeatedPlan = plan.copy(
            pages = plan.pages + plan.pages.first().copy(elements = listOf(firstPhoto)),
        )
        val repeatedSnapshot = ProductPdfExportSnapshot.create(compilation.copy(plan = repeatedPlan), photos)
        val repeatedPhotoIds = repeatedSnapshot.layoutPlan.pages.flatMap { page ->
            page.elements.filterIsInstance<LayoutElement.Photo>().map { it.photo.id }
        }
        assertEquals(photos.map { it.id }.toSet(), repeatedPhotoIds.toSet())
        assertEquals(photos.size + 1, repeatedPhotoIds.size)

        val missingPlan = plan.copy(
            pages = plan.pages.map { page ->
                page.copy(
                    elements = page.elements.filterNot { element ->
                        element is LayoutElement.Photo && element.photo.id == firstPhoto.photo.id
                    },
                )
            },
        )
        assertTrue(
            "A layout must not omit a report photo.",
            runCatching { ProductPdfExportSnapshot.create(compilation.copy(plan = missingPlan), photos) }
                .isFailure,
        )

        val foreignPhoto = firstPhoto.copy(photo = firstPhoto.photo.copy(id = "not-in-report"))
        val foreignPlan = plan.copy(
            pages = plan.pages.map { page ->
                page.copy(
                    elements = page.elements.map { element ->
                        if (element == firstPhoto) foreignPhoto else element
                    },
                )
            },
        )
        assertTrue(
            "A layout must not introduce an unknown report photo.",
            runCatching { ProductPdfExportSnapshot.create(compilation.copy(plan = foreignPlan), photos) }
                .isFailure,
        )
    }

    @Test fun productPdfSnapshotRejectsChangedPhotoOrderAndBlockingPreview() {
        val photos = listOf(
            photo("first", order = 0).copy(sourceSha256 = "1".repeat(64)),
            photo("second", order = 1).copy(sourceSha256 = "2".repeat(64)),
        )
        val compilation = compile(report(revision = 12), photos)

        val orderWasRejected = try {
            ProductPdfExportSnapshot.create(compilation, photos.reversed())
            false
        } catch (_: IllegalArgumentException) {
            true
        }
        assertTrue("Export must not silently reorder a compiled report", orderWasRejected)

        val blocked = compile(report(revision = 12).copy(title = ""), photos)
        val blockingPreviewWasRejected = try {
            ProductPdfExportSnapshot.create(blocked, photos)
            false
        } catch (_: IllegalArgumentException) {
            true
        }
        assertTrue("A blocking preview cannot be exported", blockingPreviewWasRejected)
    }

    @Test fun rendersChecklistLabelsInTemplateOrderAndKeepsStableIdsInSnapshot() {
        val document = CustomTemplateDocumentFactory.create(
            blocks = listOf(
                CustomTemplateBlock(
                    id = "checklist",
                    kind = CustomTemplateBlockKind.CUSTOM_FIELD,
                    fieldId = "warehouse_checks",
                    fieldType = ReportFieldType.CHECKLIST,
                    fieldLabel = "Pemeriksaan",
                    fieldOptions = listOf(
                        TemplateFieldOption("z-clean", "Kebersihan"),
                        TemplateFieldOption("a-security", "Keamanan"),
                    ),
                ),
                CustomTemplateBlock(id = "photos", kind = CustomTemplateBlockKind.PHOTO_LIST),
            ),
        )
        val field = document.formFields.single()
        val directory = Files.createTempDirectory("fotolapor-checklist-preview-").toFile()
        try {
            val store = TemplateDocumentStore(directory)
            val stored = store.save("Checklist", document, sourceKind = "IN_APP")
            val pinned = store.loadPinnedRevision(
                stored.id, stored.contentRevision, stored.schemaVersion, stored.contentSha256,
            )
            val pinnedReport = report().copy(
                templateId = stored.id,
                templateSchemaVersion = stored.schemaVersion,
                templateContentRevision = stored.contentRevision,
                templateDefinitionSha256 = stored.contentSha256,
                templateName = stored.name,
            )
            val rawValue = "a-security,z-clean"
            val result = ReportPreviewCompiler.compile(
                report = pinnedReport,
                orderedPhotos = emptyList(),
                photoWatermarkConfig = ReportPhotoWatermarkConfigV1(),
                photoPlacements = emptyMap(),
                customTemplate = pinned,
                reportFieldValues = mapOf(field.fieldId to rawValue),
            )

            assertNull(result.blockingError)
            assertTrue(planText(result).contains("Pemeriksaan: Kebersihan, Keamanan"))
            assertEquals(rawValue, result.snapshot.reportFieldValues[field.fieldId])
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun pinnedChecklistRendersNegativeAndPositiveAnswersInItemOrder() {
        val document = CustomTemplateDocumentFactory.create(listOf(
            CustomTemplateBlock(
                id = "checks",
                kind = CustomTemplateBlockKind.CUSTOM_FIELD,
                fieldId = "warehouse_checks",
                fieldType = ReportFieldType.CHECKLIST,
                fieldLabel = "Pemeriksaan",
                fieldOptions = listOf(
                    TemplateFieldOption("z-clean", "Kebersihan"),
                    TemplateFieldOption("a-lock", "Kunci"),
                ),
                checklistResponseMode = com.fotolapor.poc.docx.ChecklistResponseMode.MATCH_MISMATCH,
            ),
        ))
        val directory = Files.createTempDirectory("fotolapor-checklist-responses-").toFile()
        try {
            val store = TemplateDocumentStore(directory)
            val stored = store.save("Checklist", document, sourceKind = "IN_APP")
            val pinned = store.loadPinnedRevision(
                stored.id, stored.contentRevision, stored.schemaVersion, stored.contentSha256,
            )
            assertEquals(19, stored.schemaVersion)
            val result = ReportPreviewCompiler.compile(
                report = report().copy(
                    templateId = stored.id,
                    templateSchemaVersion = stored.schemaVersion,
                    templateContentRevision = stored.contentRevision,
                    templateDefinitionSha256 = stored.contentSha256,
                    templateName = stored.name,
                ),
                orderedPhotos = emptyList(),
                photoWatermarkConfig = ReportPhotoWatermarkConfigV1(),
                photoPlacements = emptyMap(),
                customTemplate = pinned,
                reportFieldValues = mapOf("warehouse_checks" to """{"a-lock":true,"z-clean":false}"""),
            )
            assertNull(result.blockingError)
            val text = planText(result).joinToString(" ")
            assertTrue(text, "Pemeriksaan: Kebersihan: Tidak Sesuai, Kunci: Sesuai" in text)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun canvasOnlyReportPlacesLeftoverPhotosInLabeledAppendix() {
        val document = CustomTemplateDocumentFactory.create(
            listOf(
                CustomTemplateBlock(
                    id = "canvas",
                    kind = CustomTemplateBlockKind.CANVAS,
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
        val metadata = StoredTemplate(
            id = "canvas-slot-template",
            name = "Kanvas slot",
            schemaVersion = document.schemaVersion,
            contentRevision = 1,
            sourceKind = "IN_APP",
            contentSha256 = "canvas-slot-sha",
        )
        val photos = listOf(
            photo("in-slot", category = "BEFORE", order = 0),
            photo("extra-1", category = "AFTER", order = 1),
            photo("extra-2", category = "ALL", order = 2),
        )
        val result = ReportPreviewCompiler.compile(
            report = report().copy(
                templateId = metadata.id,
                templateSchemaVersion = metadata.schemaVersion,
                templateContentRevision = metadata.contentRevision,
                templateDefinitionSha256 = metadata.contentSha256,
                templateName = metadata.name,
            ),
            orderedPhotos = photos,
            photoWatermarkConfig = ReportPhotoWatermarkConfigV1(),
            photoPlacements = photos.associate { it.id to PhotoPlacementV1.DEFAULT },
            customTemplate = StoredTemplateRevision(metadata, document),
        )

        assertNull(result.blockingError)
        assertEquals(
            listOf("in-slot", "extra-1", "extra-2"),
            result.plan!!.pages.flatMap { it.elements }.filterIsInstance<LayoutElement.Photo>().map { it.photo.id },
        )
        assertTrue("Foto belum terpetakan" in planText(result).joinToString(" "))
        assertTrue(result.warnings.none { it.id == "unallocated-photos" })
        assertTrue(result.plan.unplacedPhotoIds.isEmpty())
    }

    @Test fun customPreviewUsesTheReportPinnedTemplateRevisionAfterTheLibraryIsEdited() {
        val directory = Files.createTempDirectory("fotolapor-custom-preview-revisions-").toFile()
        try {
            val store = TemplateDocumentStore(directory)
            val originalDocument = customTemplateDocument("Original template text")
            val original = store.save("Pinned custom", originalDocument, sourceKind = "IN_APP")
            val pinnedReport = report().copy(
                templateId = original.id,
                templateSchemaVersion = original.schemaVersion,
                templateContentRevision = original.contentRevision,
                templateDefinitionSha256 = original.contentSha256,
                templateName = original.name,
            )
            val emptyPhotos = emptyList<PhotoEntity>()

            val firstPreview = ReportPreviewCompiler.compile(
                report = pinnedReport,
                orderedPhotos = emptyPhotos,
                photoWatermarkConfig = ReportPhotoWatermarkConfigV1(),
                photoPlacements = emptyMap(),
                customTemplate = store.loadPinnedRevision(
                    original.id, original.contentRevision, original.schemaVersion, original.contentSha256,
                ),
            )
            val queuedSnapshot = ProductPdfExportRequestSnapshot.capture(
                pinnedReport,
                firstPreview,
                emptyPhotos,
                firstPreview.warnings.map { it.id },
            )
            queuedSnapshot.validateReference()
            val updated = store.saveRevision(
                original.id,
                original.contentRevision,
                "Pinned custom",
                customTemplateDocument("Updated template text"),
            )
            val retriedPreview = ReportPreviewCompiler.compile(
                report = pinnedReport,
                orderedPhotos = emptyPhotos,
                photoWatermarkConfig = ReportPhotoWatermarkConfigV1(),
                photoPlacements = emptyMap(),
                customTemplate = store.loadPinnedRevision(
                    pinnedReport.templateId,
                    pinnedReport.templateContentRevision,
                    pinnedReport.templateSchemaVersion,
                    pinnedReport.templateDefinitionSha256,
                ),
            )
            val latestReport = pinnedReport.copy(
                templateSchemaVersion = updated.schemaVersion,
                templateContentRevision = updated.contentRevision,
                templateDefinitionSha256 = updated.contentSha256,
                templateName = updated.name,
            )
            val latestPreview = ReportPreviewCompiler.compile(
                report = latestReport,
                orderedPhotos = emptyPhotos,
                photoWatermarkConfig = ReportPhotoWatermarkConfigV1(),
                photoPlacements = emptyMap(),
                customTemplate = store.loadPinnedRevision(
                    updated.id, updated.contentRevision, updated.schemaVersion, updated.contentSha256,
                ),
            )

            assertNull(firstPreview.blockingError)
            assertNull(retriedPreview.blockingError)
            assertNull(latestPreview.blockingError)
            assertEquals(original.contentSha256, retriedPreview.snapshot.canonicalDefinition)
            assertTrue(planText(firstPreview).contains("Original template text"))
            assertTrue(planText(retriedPreview).contains("Original template text"))
            assertFalse(planText(retriedPreview).contains("Updated template text"))
            assertEquals(updated.contentSha256, latestPreview.snapshot.canonicalDefinition)
            assertTrue(planText(latestPreview).contains("Updated template text"))
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun historicalGenericPinsCompileWithoutChangingTheTemplateOrDroppingPhotos() {
        val pins = BuiltInTemplates.allRevisions.filter { it.layoutId == "generic" }
        assertEquals(9, pins.size)
        for (pin in pins) {
            val draft = report(template = pin)
            val label = "${pin.id} r${pin.contentRevision}"
            for (count in listOf(0, 1, 5, 10)) {
                val input = List(count) { i ->
                    photo("old-$i", category = pin.photoCategoryIds[i % pin.photoCategoryIds.size], order = i)
                }
                val compiled = compile(draft, input)
                assertNull(label, compiled.blockingError)
                assertEquals(label, pin.sha256, compiled.snapshot.templateDefinitionSha256)
                assertEquals(label, pin.canonicalDefinition, compiled.snapshot.canonicalDefinition)
                val plan = requireNotNull(compiled.plan)
                val placed = plan.pages.flatMap { it.elements.filterIsInstance<LayoutElement.Photo>() }
                assertEquals(label, input.map { it.id }, placed.map { it.photo.id })
                assertEquals(label, input.map { it.caption }, placed.map { it.photo.caption })
                assertTrue(label, plan.unplacedPhotoIds.isEmpty())
            }
        }
    }

    @Test fun historicalGenericAcShowsAnUncategorizedPhotoExactlyOnce() {
        val ac = BuiltInTemplates.allRevisions.single { it.id == "builtin.ac" && it.contentRevision == 2 }
        val input = listOf(photo("before", "BEFORE"), photo("unknown", null, order = 1))
        val compiled = compile(report(template = ac), input)
        assertNull(compiled.blockingError)
        val warning = compiled.warnings.single { it.id == "unmapped-photos" }
        assertEquals(listOf("unknown"), warning.photoIds)
        assertTrue(warning.message.contains("dalam daftar"))
        assertFalse(planText(compiled).contains("Foto belum terpetakan"))
        val images = requireNotNull(compiled.plan).pages.flatMap { it.elements.filterIsInstance<LayoutElement.Photo>() }
        assertEquals(input.map { it.id }, images.map { it.photo.id })
    }

    @Test fun historicalCleaningPreservesPairsAndListsUncategorizedPhotosAfterTheWarningHeading() {
        val pins = BuiltInTemplates.allRevisions.filter { it.layoutId in setOf("cleaning-v2", "cleaning-v3") }
        assertEquals(2, pins.size)
        for (pin in pins) {
            val input = listOf(
                photo("before", "BEFORE").copy(pairId = "pair-1"),
                photo("after", "AFTER", order = 1).copy(pairId = "pair-1"),
                photo("unknown", null, order = 2),
            )
            val compiled = compile(report(template = pin), input)
            assertNull(pin.layoutId, compiled.blockingError)
            assertEquals(listOf("unknown"), compiled.warnings.single { it.id == "unmapped-photos" }.photoIds)
            val order = requireNotNull(compiled.plan).pages.flatMap { it.elements }.mapNotNull { element ->
                when (element) {
                    is LayoutElement.Photo -> element.photo.id
                    is LayoutElement.Text -> element.text.takeIf { it == "Foto belum terpetakan" }
                    else -> null
                }
            }
            assertEquals(pin.layoutId, listOf("before", "after", "Foto belum terpetakan", "unknown"), order)
        }
    }

    private fun customTemplateDocument(body: String) = TemplateDocument(
        blocks = listOf(TokenBlock.Text(body), TokenBlock.PhotoList),
        scalarTokens = emptySet(),
        unknownTokens = emptyList(),
        bodyText = listOf(body),
        headerText = listOf("Custom header"),
        tableCells = emptyList(),
        imageParts = emptyList(),
        images = emptyList(),
        headerBlocks = listOf(TokenBlock.Text("Custom header")),
        pageMargins = TemplatePageMargins(36f, 36f, 36f, 42f),
        schemaVersion = 1,
        bodyBlocks = listOf(
            TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text(body))),
            TemplateBodyBlock.Paragraph(listOf(TokenBlock.PhotoList)),
        ),
        pageWidthPoints = 595f,
        pageHeightPoints = 842f,
    )

    private fun planText(compilation: ReportPreviewCompilation): List<String> =
        compilation.plan!!.pages.flatMap { page ->
            page.elements.filterIsInstance<LayoutElement.Text>().map { it.text }
        }

    private fun compile(
        report: ReportDraft,
        photos: List<PhotoEntity>,
        placements: Map<String, PhotoPlacementV1> = photos.associate { it.id to PhotoPlacementV1.DEFAULT },
    ) = ReportPreviewCompiler.compile(
        report = report,
        orderedPhotos = photos,
        photoWatermarkConfig = ReportPhotoWatermarkConfigV1(),
        photoPlacements = placements,
    )

    private fun report(
        revision: Int = 0,
        template: BuiltInTemplate = BuiltInTemplates.all.first(),
        location: String? = "Bandung",
    ) = ReportDraft(
        id = "report-1",
        templateId = template.id,
        templateSchemaVersion = template.schemaVersion,
        templateContentRevision = template.contentRevision,
        templateDefinitionSha256 = template.sha256,
        templateName = template.name,
        title = "Kunjungan Pelanggan",
        jobDate = "2026-11-06",
        staffName = "Rina",
        locationText = location,
        status = "DRAFT",
        createdAtEpochMs = 1L,
        updatedAtEpochMs = 2L,
        revision = revision,
        deleteState = "ACTIVE",
        projectId = "project-fixture",
    )

    private fun photo(
        id: String,
        category: String? = "ALL",
        order: Int = 0,
        width: Int = 1200,
        height: Int = 1800,
    ) = PhotoEntity(
        id = id,
        reportId = "report-1",
        sourceRelativePath = "reports/report-1/photos/$id/original.jpg",
        sourceKind = "PICKER_IMPORT",
        sourceSha256 = "hash-$id",
        mimeType = "image/jpeg",
        byteSize = 1_000L,
        pixelWidth = width,
        pixelHeight = height,
        captureTimeUtcEpochMs = 1_000L + order,
        importedAtEpochMs = 2_000L + order,
        orientationDegrees = 0,
        sortOrder = order,
        processingStatus = "SOURCE_SAVED",
        categoryId = category,
        caption = "Catatan $id",
    )

    private fun overlaps(left: com.fotolapor.poc.layout.LayoutRect, right: com.fotolapor.poc.layout.LayoutRect): Boolean =
        left.left < right.right && left.right > right.left && left.top < right.bottom && left.bottom > right.top
}
