package com.fotolapor.poc.report

import com.fotolapor.poc.docx.TemplateBodyBlock
import com.fotolapor.poc.docx.TokenBlock
import com.fotolapor.poc.layout.LayoutTextStyle
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.layout.LayoutPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BuiltInReportLayoutsTest {
    @Test fun salesVisitUsesSummaryTableAndTwoColumnPhotoEvidence() {
        val plan = plan("builtin.sales")
        assertTrue("Sales visit needs structured summary lines", texts(plan).any { it.contains("Tujuan kunjungan:") })
        assertTrue("Sales visit photos should use a two-column evidence row", maxPhotosInRow(plan) >= 2)
        assertTrue(texts(plan).any { it.contains("Tindak lanjut", ignoreCase = true) })
    }

    @Test fun acServiceSeparatesBeforeProcessAndAfterEvidence() {
        val photos = photoElements(plan("builtin.ac"))
        assertEquals(setOf("BEFORE", "PROCESS", "AFTER"), photos.map { it.photo.category }.toSet())
        val labels = texts(plan("builtin.ac")).map(String::uppercase)
        assertTrue(labels.any { "SEBELUM" in it })
        assertTrue(labels.any { "PROSES" in it })
        assertTrue(labels.any { "SESUDAH" in it })
        assertTrue(texts(plan("builtin.ac")).any { it.contains("Petugas:") })
    }

    @Test fun warehouseInspectionShowsItsThreeChecklistCriteriaAndPhotoGrid() {
        val plan = plan("builtin.inspection")
        val rendered = texts(plan).joinToString(" ")
        listOf("Kebersihan", "Keamanan", "Kondisi Rak").forEach { criterion ->
            assertTrue("Missing inspection criterion: $criterion", rendered.contains(criterion, ignoreCase = true))
        }
        assertTrue("Inspection checklist should render as a table", tableCellCount(plan) > 0)
        assertTrue("Inspection evidence should use a photo grid", maxPhotosInRow(plan) >= 2)
    }

    @Test fun constructionProgressShowsWorkPackageTableAndTwoColumnPhotos() {
        val plan = plan("builtin.progress")
        val rendered = texts(plan).joinToString(" ")
        assertTrue(rendered.contains("Progres kumulatif", ignoreCase = true))
        assertTrue(rendered.contains("Paket pekerjaan", ignoreCase = true))
        assertTrue(tableCellCount(plan) > 0)
        assertTrue(maxPhotosInRow(plan) >= 2)
    }

    @Test fun warehouseDocumentMarksItsTitleSectionsAndTableHeadersForVisualHierarchy() {
        val plan = plan("builtin.inspection")
        val texts = plan.pages.flatMap { it.elements.filterIsInstance<LayoutElement.Text>() }
        assertEquals(LayoutTextStyle.TITLE, texts.first { it.text == "LAPORAN INSPEKSI GUDANG" }.style)
        assertTrue(texts.any { it.style == LayoutTextStyle.SECTION })
        assertTrue(plan.pages.flatMap { it.elements.filterIsInstance<LayoutElement.TableCell>() }
            .any { it.isHeader })
    }

    @Test fun templateCatalogSampleTitleMatchesTheSelectedBuiltInLayout() {
        val expectedTitles = mapOf(
            "builtin.sales" to "LAPORAN KUNJUNGAN SALES",
            "builtin.ac" to "LAPORAN SERVIS AC",
            "builtin.progress" to "LAPORAN PROGRES KONSTRUKSI",
            "builtin.inspection" to "LAPORAN INSPEKSI GUDANG",
        )
        expectedTitles.forEach { (templateId, expectedTitle) ->
            val template = BuiltInTemplates.all.single { it.id == templateId }
            val sampleValues = DocxTemplateCandidatePreviewBuilder.builtInSampleValues(template)
            val document = ReportPreviewCompiler.builtInTemplateDocument(
                template = template,
                scalarValues = template.metadataFields.associateWith {
                    sampleValues[it] ?: "Data contoh"
                },
            )
            val preview = DocxTemplateCandidatePreviewBuilder.create(
                document,
                scalarValuesOverrides = sampleValues,
            )
            assertTrue(
                "${template.name} preview must have its own title",
                texts(preview.layoutPlan).contains(expectedTitle),
            )
        }
    }

    @Test fun realReportDocumentsNeverCarryIllustrativeSampleValues() {
        val illustrative = listOf(
            "Sistem pendingin ruangan",
            "Pemeriksaan rutin",
            "Area tertata",
            "Satu temuan minor",
            "65%",
            "80%",
            "Berjalan",
        )
        val scalarValues = mapOf(
            "JUDUL" to "Laporan nyata",
            "TANGGAL" to "29 Oktober 2026",
            "PETUGAS" to "Budi Santoso",
            "LOKASI" to "Gudang A, Palembang",
            "CATATAN" to "Ada 1 temuan minor untuk ditindaklanjuti.",
        )
        BuiltInTemplates.all.forEach { template ->
            val document = ReportPreviewCompiler.builtInTemplateDocument(
                template = template,
                scalarValues = scalarValues,
                sampleData = false,
            )
            val rendered = texts(DocxTemplateCandidatePreviewBuilder.create(document).layoutPlan)
                .joinToString(" ")
            illustrative.forEach { phrase ->
                assertTrue(
                    "${template.id} real report must not fabricate '$phrase', rendered=$rendered",
                    !rendered.contains(phrase, ignoreCase = true),
                )
            }
        }
    }

    private fun plan(id: String): LayoutPlan {
        val template = BuiltInTemplates.all.single { it.id == id }
        return DocxTemplateCandidatePreviewBuilder.create(
            ReportPreviewCompiler.builtInTemplateDocument(
                template = template,
                scalarValues = DocxTemplateCandidatePreviewBuilder.sampleValues,
            ),
        ).layoutPlan
    }

    private fun texts(plan: LayoutPlan): List<String> = plan.pages.flatMap { page ->
        page.elements.filterIsInstance<LayoutElement.Text>().map { it.text }
    }

    private fun tableCellCount(plan: LayoutPlan): Int = plan.pages.sumOf { page ->
        page.elements.count { it is LayoutElement.TableCell }
    }

    private fun photoElements(plan: LayoutPlan): List<LayoutElement.Photo> = plan.pages.flatMap { page ->
        page.elements.filterIsInstance<LayoutElement.Photo>()
    }

    private fun maxPhotosInRow(plan: LayoutPlan): Int = photoElements(plan)
        .groupBy { it.bounds.top }
        .values
        .maxOfOrNull { it.size } ?: 0

    @Test fun acServicePairRendersPlaceholderWhenAfterPhotoIsMissing() {
        val template = BuiltInTemplates.all.single { it.id == "builtin.ac" }
        val document = ReportPreviewCompiler.builtInTemplateDocument(
            template = template,
            scalarValues = DocxTemplateCandidatePreviewBuilder.sampleValues,
        )
        val plan = com.fotolapor.poc.layout.LayoutPlanner.create(
            template = document,
            photos = listOf(
                com.fotolapor.poc.layout.LayoutPhoto(
                    id = "only-before",
                    category = "BEFORE",
                    widthPixels = 1200,
                    heightPixels = 900,
                    caption = "Kondisi sebelum",
                ),
            ),
            scalarValues = DocxTemplateCandidatePreviewBuilder.sampleValues,
        )
        val rendered = texts(plan).joinToString(" ")
        assertTrue("missing side must be explained", rendered.contains("Belum tersedia"))
        assertEquals(1, photoElements(plan).size)
    }

    @Test fun constructionProgressGroupsEvidenceByCaptureDate() {
        val template = BuiltInTemplates.all.single { it.id == "builtin.progress" }
        val document = ReportPreviewCompiler.builtInTemplateDocument(
            template = template,
            scalarValues = DocxTemplateCandidatePreviewBuilder.sampleValues,
        )
        val plan = com.fotolapor.poc.layout.LayoutPlanner.create(
            template = document,
            photos = listOf(
                com.fotolapor.poc.layout.LayoutPhoto(
                    id = "day-1",
                    category = "ALL",
                    widthPixels = 1200,
                    heightPixels = 900,
                    watermarkMetadata = com.fotolapor.poc.watermark.PhotoWatermarkMetadata(date = "2026-10-29"),
                ),
                com.fotolapor.poc.layout.LayoutPhoto(
                    id = "day-2",
                    category = "ALL",
                    widthPixels = 1600,
                    heightPixels = 900,
                    watermarkMetadata = com.fotolapor.poc.watermark.PhotoWatermarkMetadata(date = "2026-10-30"),
                ),
            ),
            scalarValues = DocxTemplateCandidatePreviewBuilder.sampleValues,
        )
        val rendered = texts(plan).joinToString(" ")
        assertTrue(rendered.contains("TANGGAL 2026-10-29"))
        assertTrue(rendered.contains("TANGGAL 2026-10-30"))
        assertEquals(2, photoElements(plan).size)
    }

    @Test fun zeroPhotoDocumentsDoNotLeaveEmptyEvidenceHeadings() {
        val sales = BuiltInTemplates.all.single { it.id == "builtin.sales" }
        val salesPlan = com.fotolapor.poc.layout.LayoutPlanner.create(
            template = ReportPreviewCompiler.builtInTemplateDocument(
                template = sales,
                scalarValues = DocxTemplateCandidatePreviewBuilder.sampleValues,
            ),
            photos = emptyList(),
            scalarValues = DocxTemplateCandidatePreviewBuilder.sampleValues,
        )
        assertTrue(
            "empty sales document must not print a dangling evidence heading",
            texts(salesPlan).none { it == "BUKTI KUNJUNGAN" },
        )
        val progress = BuiltInTemplates.all.single { it.id == "builtin.progress" }
        val progressPlan = com.fotolapor.poc.layout.LayoutPlanner.create(
            template = ReportPreviewCompiler.builtInTemplateDocument(
                template = progress,
                scalarValues = DocxTemplateCandidatePreviewBuilder.sampleValues,
            ),
            photos = emptyList(),
            scalarValues = DocxTemplateCandidatePreviewBuilder.sampleValues,
        )
        assertTrue(
            "empty progress document must not print a dangling timeline heading",
            texts(progressPlan).none { it == "DOKUMENTASI PROGRES" },
        )
    }

    @Test fun progressTimelineFallsBackWhenCaptureDateIsMissing() {
        val template = BuiltInTemplates.all.single { it.id == "builtin.progress" }
        val plan = com.fotolapor.poc.layout.LayoutPlanner.create(
            template = ReportPreviewCompiler.builtInTemplateDocument(
                template = template,
                scalarValues = DocxTemplateCandidatePreviewBuilder.sampleValues,
            ),
            photos = listOf(
                com.fotolapor.poc.layout.LayoutPhoto(
                    id = "no-date",
                    category = "ALL",
                    widthPixels = 1200,
                    heightPixels = 900,
                ),
            ),
            scalarValues = DocxTemplateCandidatePreviewBuilder.sampleValues,
        )
        assertTrue(texts(plan).any { it == "TANGGAL TANPA TANGGAL" })
        assertEquals(1, photoElements(plan).size)
    }

    @Test fun timelineDateHeadingAlwaysKeepsItsFirstPhotoRowOnTheSamePage() {
        val template = BuiltInTemplates.all.single { it.id == "builtin.progress" }
        val photos = (1..30).map { number ->
            com.fotolapor.poc.layout.LayoutPhoto(
                id = "p-$number",
                category = "ALL",
                widthPixels = 1200,
                heightPixels = 900,
                watermarkMetadata = com.fotolapor.poc.watermark.PhotoWatermarkMetadata(
                    date = if (number <= 15) "2026-10-29" else "2026-10-30",
                ),
            )
        }
        val plan = com.fotolapor.poc.layout.LayoutPlanner.create(
            template = ReportPreviewCompiler.builtInTemplateDocument(
                template = template,
                scalarValues = DocxTemplateCandidatePreviewBuilder.sampleValues,
            ),
            photos = photos,
            scalarValues = DocxTemplateCandidatePreviewBuilder.sampleValues,
        )
        assertEquals(30, photoElements(plan).size)
        plan.pages.forEachIndexed { index, page ->
            val pageTexts = page.elements.filterIsInstance<LayoutElement.Text>()
            val dateHeadings = pageTexts.filter { it.text.startsWith("TANGGAL ") }
            dateHeadings.forEach { heading ->
                val hasPhotoBelow = page.elements.filterIsInstance<LayoutElement.Photo>()
                    .any { it.bounds.top >= heading.bounds.top }
                assertTrue(
                    "page ${index + 1} date heading '${heading.text}' must keep a photo row on the same page",
                    hasPhotoBelow,
                )
            }
        }
        assertTrue(
            plan.pages.flatMap { it.elements }.filterIsInstance<LayoutElement.Text>()
                .any { it.text == "TANGGAL 2026-10-30" },
        )
    }

    @Test fun acServiceExposesDiagnosisActionAndFunctionTestFields() {
        val template = BuiltInTemplates.all.single { it.id == "builtin.ac" }
        val document = ReportPreviewCompiler.builtInTemplateDocument(
            template = template,
            scalarValues = emptyMap(),
        )
        assertEquals(
            listOf("ac-keluhan", "ac-tindakan", "ac-hasil"),
            document.formFields.map { it.fieldId },
        )
        val tokens = document.bodyBlocks.filterIsInstance<TemplateBodyBlock.Paragraph>().flatMap { it.blocks }
        assertTrue(tokens.contains(TokenBlock.ReportField("ac-keluhan")))
        assertTrue(tokens.contains(TokenBlock.ReportField("ac-tindakan")))
        assertTrue(tokens.contains(TokenBlock.ReportField("ac-hasil")))
    }

    @Test fun acServiceRendersOrderedPairsWithNumbersWhenMultiplePairsExist() {
        val template = BuiltInTemplates.all.single { it.id == "builtin.ac" }
        val categories = listOf("BEFORE", "BEFORE", "AFTER", "AFTER", "PROCESS")
        val photos = categories.mapIndexed { index, category ->
            com.fotolapor.poc.layout.LayoutPhoto(
                id = "pair-$index",
                category = category,
                widthPixels = 1200,
                heightPixels = 900,
                caption = "Foto ${index + 1}",
            )
        }
        val plan = com.fotolapor.poc.layout.LayoutPlanner.create(
            template = ReportPreviewCompiler.builtInTemplateDocument(
                template = template,
                scalarValues = emptyMap(),
            ),
            photos = photos,
            scalarValues = emptyMap(),
        )
        val rendered = texts(plan).joinToString(" ")
        assertTrue(rendered.contains("PASANGAN 1"))
        assertTrue(rendered.contains("PASANGAN 2"))
        assertEquals(5, photoElements(plan).size)
    }

    @Test fun builtInTemplatesExposeTheirStructuredFields() {
        fun fieldIds(id: String): List<String> {
            val template = BuiltInTemplates.all.single { it.id == id }
            return ReportPreviewCompiler.builtInTemplateDocument(template, emptyMap()).formFields.map { it.fieldId }
        }
        assertEquals(
            listOf("sales-tujuan", "sales-hasil", "sales-tindak-lanjut", "sales-tenggat"),
            fieldIds("builtin.sales"),
        )
        assertEquals(
            listOf("inspection-findings", "inspection-ref", "inspection-area", "inspection-temuan", "inspection-severity", "inspection-tindakan"),
            fieldIds("builtin.inspection"),
        )
        assertEquals(
            listOf("progress-area", "progress-capaian", "progress-kendala", "progress-rencana"),
            fieldIds("builtin.progress"),
        )
        assertEquals(
            listOf("ac-keluhan", "ac-tindakan", "ac-hasil"),
            fieldIds("builtin.ac"),
        )
    }

    @Test fun photoPairingFollowsExplicitPairIdsRegardlessOfPhotoOrder() {
        val template = BuiltInTemplates.all.single { it.id == "builtin.ac" }
        fun photo(id: String, category: String, pair: String?) = com.fotolapor.poc.layout.LayoutPhoto(
            id = id,
            category = category,
            widthPixels = 1200,
            heightPixels = 900,
            caption = id,
            pairId = pair,
        )
        val plan = com.fotolapor.poc.layout.LayoutPlanner.create(
            template = ReportPreviewCompiler.builtInTemplateDocument(template, emptyMap()),
            photos = listOf(
                photo("before-a", "BEFORE", "pair-a"),
                photo("after-b", "AFTER", "pair-b"),
                photo("before-b", "BEFORE", "pair-b"),
                photo("after-a", "AFTER", "pair-a"),
            ),
            scalarValues = emptyMap(),
        )
        val photos = photoElements(plan)
        val byCaptionTop = photos.groupBy { it.bounds.top }.values
        val rowA = byCaptionTop.first { row -> row.any { it.photo.caption == "before-a" } }
        val rowB = byCaptionTop.first { row -> row.any { it.photo.caption == "before-b" } }
        assertEquals(setOf("before-a", "after-a"), rowA.map { it.photo.caption }.toSet())
        assertEquals(setOf("before-b", "after-b"), rowB.map { it.photo.caption }.toSet())
    }

    @Test fun cleaningPairsBeforeAndAfterPhotosIntoSharedRows() {
        val template = BuiltInTemplates.all.single { it.id == "builtin.cleaning" }
        val document = ReportPreviewCompiler.builtInTemplateDocument(
            template = template,
            scalarValues = DocxTemplateCandidatePreviewBuilder.sampleValues,
        )
        fun photo(id: String, category: String) = com.fotolapor.poc.layout.LayoutPhoto(
            id = id, category = category, widthPixels = 1200, heightPixels = 900, caption = id,
        )
        val plan = com.fotolapor.poc.layout.LayoutPlanner.create(
            template = document,
            photos = listOf(
                photo("before-1", "BEFORE"), photo("after-1", "AFTER"),
                photo("before-2", "BEFORE"), photo("after-2", "AFTER"),
            ),
            scalarValues = DocxTemplateCandidatePreviewBuilder.sampleValues,
        )
        val rows = photoElements(plan).groupBy { it.bounds.top }.values
        assertEquals(2, rows.size)
        assertTrue(rows.all { it.size == 2 })
        assertTrue(plan.unplacedPhotoIds.isEmpty())
    }

    @Test fun cleaningUnmatchedBeforePhotoStillAppearsInsteadOfVanishing() {
        val template = BuiltInTemplates.all.single { it.id == "builtin.cleaning" }
        val document = ReportPreviewCompiler.builtInTemplateDocument(
            template = template,
            scalarValues = DocxTemplateCandidatePreviewBuilder.sampleValues,
        )
        fun photo(id: String, category: String) = com.fotolapor.poc.layout.LayoutPhoto(
            id = id, category = category, widthPixels = 1200, heightPixels = 900, caption = id,
        )
        val plan = com.fotolapor.poc.layout.LayoutPlanner.create(
            template = document,
            photos = listOf(photo("before-1", "BEFORE"), photo("before-2", "BEFORE"), photo("after-1", "AFTER")),
            scalarValues = DocxTemplateCandidatePreviewBuilder.sampleValues,
        )
        assertEquals(3, photoElements(plan).size)
        assertTrue(plan.unplacedPhotoIds.isEmpty())
    }

    @Test fun installationGroupsStagePhotosByCaptureDate() {
        val template = BuiltInTemplates.all.single { it.id == "builtin.installation" }
        val document = ReportPreviewCompiler.builtInTemplateDocument(
            template = template,
            scalarValues = DocxTemplateCandidatePreviewBuilder.sampleValues,
        )
        val plan = com.fotolapor.poc.layout.LayoutPlanner.create(
            template = document,
            photos = listOf(
                com.fotolapor.poc.layout.LayoutPhoto(
                    id = "stage-1", category = "ALL", widthPixels = 1200, heightPixels = 900,
                    watermarkMetadata = com.fotolapor.poc.watermark.PhotoWatermarkMetadata(date = "2026-10-29"),
                ),
                com.fotolapor.poc.layout.LayoutPhoto(
                    id = "stage-2", category = "ALL", widthPixels = 1200, heightPixels = 900,
                    watermarkMetadata = com.fotolapor.poc.watermark.PhotoWatermarkMetadata(date = "2026-10-30"),
                ),
            ),
            scalarValues = DocxTemplateCandidatePreviewBuilder.sampleValues,
        )
        val rendered = texts(plan).joinToString(" ")
        assertTrue(rendered.contains("TANGGAL 2026-10-29"))
        assertTrue(rendered.contains("TANGGAL 2026-10-30"))
        assertEquals(2, photoElements(plan).size)
    }

    @Test fun generalLeadsWithHeroPhotoAndOmitsEmptyEvidenceHeading() {
        val template = BuiltInTemplates.all.single { it.id == "builtin.general" }
        val document = ReportPreviewCompiler.builtInTemplateDocument(
            template = template,
            scalarValues = DocxTemplateCandidatePreviewBuilder.sampleValues,
        )
        fun photo(id: String) = com.fotolapor.poc.layout.LayoutPhoto(
            id = id, category = "ALL", widthPixels = 1200, heightPixels = 900, caption = id,
        )
        val plan = com.fotolapor.poc.layout.LayoutPlanner.create(
            template = document,
            photos = (1..5).map { photo("g$it") },
            scalarValues = DocxTemplateCandidatePreviewBuilder.sampleValues,
        )
        val widest = photoElements(plan).maxOf { it.bounds.right - it.bounds.left }
        assertTrue("hero photo must dominate the first page", widest > 260f)
        assertEquals(5, photoElements(plan).size)

        val emptyPlan = com.fotolapor.poc.layout.LayoutPlanner.create(
            template = document,
            photos = emptyList(),
            scalarValues = DocxTemplateCandidatePreviewBuilder.sampleValues,
        )
        assertTrue(texts(emptyPlan).none { it == "BUKTI PEKERJAAN" })
    }
}
