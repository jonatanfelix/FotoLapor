package com.fotolapor.poc.report

import com.fotolapor.poc.layout.FitMode
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.layout.LayoutPhoto
import com.fotolapor.poc.layout.LayoutPlan
import com.fotolapor.poc.layout.LayoutPlanner
import com.fotolapor.poc.layout.LayoutTextStyle
import com.fotolapor.poc.layout.composeAutoLapor
import com.fotolapor.poc.layout.renderedBounds
import com.fotolapor.poc.report.data.AUTO_FORMATS
import com.fotolapor.poc.report.data.AutoLaporSnapshot
import com.fotolapor.poc.report.data.INSPECTION_FORMAT
import com.fotolapor.poc.report.data.PAIR_FORMAT
import com.fotolapor.poc.report.data.PAIR_STAGES
import com.fotolapor.poc.report.data.PhotoFitMode
import com.fotolapor.poc.report.data.PhotoPlacementV1
import com.fotolapor.poc.report.data.ReportDesign
import com.fotolapor.poc.report.data.ReportDesignCatalog
import com.fotolapor.poc.report.data.ReportGrid
import com.fotolapor.poc.report.data.ReportDensity
import com.fotolapor.poc.report.data.ReportLayoutOptions
import com.fotolapor.poc.report.data.ReportPiece
import com.fotolapor.poc.report.data.displayOptions
import com.fotolapor.poc.report.data.withDisplay
import com.fotolapor.poc.report.data.SERVICE_STAGES
import com.fotolapor.poc.report.data.WORK_FORMAT
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CuratedReportLayoutTest {
    private val catalog = ReportDesignCatalog
    private val facts = mapOf(
        "JUDUL" to "Perawatan unit AC", "TANGGAL" to "12 Desember 2026", "LOKASI" to "Gedung Melati",
        "PETUGAS" to "Ari", "CATATAN" to "Pemeriksaan rutin.",
    )
    private val brand = AutoLaporSnapshot(
        company = "Lintas Teknik", phone = "0800 000 000", email = "teknisi@example.org",
        customer = "Wisma Sore", address = "Palembang, Sumatera Selatan", accentHex = "#FFFFFF",
        footerNote = "Disusun untuk pencatatan.",
    )

    private fun input(size: Int, pair: Boolean = false) = List(size) { i ->
        val wide = i % 3 == 1
        val category = if (pair) (if (i % 2 == 0) "BEFORE" else "AFTER") else "PROCESS"
        LayoutPhoto("f$i", category, if (wide) 1200 else 900, if (wide) 900 else 1200,
            "Bukti $i", pairId = if (pair) "p" + (i / 2) else null)
    }

    private fun plan(
        options: AutoLaporSnapshot, photos: List<LayoutPhoto>, values: Map<String, String> = facts,
        stamped: Set<String> = emptySet(),
    ): LayoutPlan {
        val template = BuiltInTemplates.auto.single { it.id == options.templateId }
        val document = ReportPreviewCompiler.builtInTemplateDocument(template, values, sampleData = false)
        return LayoutPlanner.composeAutoLapor(
            document, options, photos, values,
            frozenWatermarkLines = photos.associate { it.id to listOf("Bukti " + it.id) },
            preStampedPhotoIds = stamped,
        )
    }

    private fun LayoutPlan.elements() = pages.flatMap { it.elements }
    private fun LayoutPlan.photos() = elements().filterIsInstance<LayoutElement.Photo>()
    private fun LayoutPlan.text() = elements().filterIsInstance<LayoutElement.Text>().joinToString(" ") { it.text }
    private fun ReportDesign.pair() = templateId == PAIR_FORMAT

    private fun audit(tag: String, plan: LayoutPlan, photos: List<LayoutPhoto>, max: Int) {
        assertEquals(tag, photos.sortedBy { it.id }, plan.photos().map { it.photo }.sortedBy { it.id })
        for (page in plan.pages) {
            assertTrue(tag, page.elements.count { it is LayoutElement.Photo } <= max)
            assertTrue(tag, page.elements.all { element ->
                val b = element.bounds
                b.left >= 0f && b.top >= 0f && b.right <= page.widthPoints && b.bottom <= page.footer.top
            })
            val content = page.elements.filterNot { it is LayoutElement.Box }
            for (element in content) {
                val b = element.bounds
                assertFalse("$tag: overlapping $element", content.any { other ->
                    val a = other.bounds
                    element !== other && a.bottom > b.top + 0.02f && a.top < b.bottom - 0.02f &&
                        a.left < b.right - 0.02f && a.right > b.left + 0.02f
                })
                if (element is LayoutElement.Photo) {
                    val r = element.renderedBounds()
                    assertEquals(FitMode.CONTAIN, element.fitMode)
                    assertEquals(1.0, element.cropGeometry.sourceRect.width, 0.0001)
                    assertEquals(1.0, element.cropGeometry.sourceRect.height, 0.0001)
                    assertEquals(element.photo.widthPixels.toFloat() / element.photo.heightPixels,
                        (r.right - r.left) / (r.bottom - r.top), 0.001f)
                }
            }
        }
    }

    @Test fun everyCombinationIsLosslessLegibleAndBoundedInBothOrientations() {
        var combinations = 0
        for (design in catalog.all) for (grid in design.grids) for (wide in listOf(false, true)) {
            val tag = "${design.id} $grid landscape=$wide"
            val options = catalog.apply(brand.copy(landscape = wide), design, grid)
            val photos = input(17, design.pair())
            val plan = plan(options, photos)
            audit(tag, plan, photos, grid.count)
            assertEquals(tag, photos, plan.photos().map { it.photo })
            assertTrue(tag, plan.pages.all { (it.widthPoints > it.heightPoints) == wide })
            if (!wide) {
                val n = plan.pages.first().elements.count { it is LayoutElement.Photo }
                assertEquals(tag, grid.count, n)
            }
            if (design.pair()) {
                assertEquals(listOf("f16"), plan.comparisonOverflowPhotoIds)
                assertTrue("Belum berpasangan" in plan.text())
                plan.pages.forEach { page ->
                    page.elements.filterIsInstance<LayoutElement.Photo>().filterNot { it.photo.id == "f16" }
                        .chunked(2).forEach { pair ->
                            assertEquals(tag, listOf("BEFORE", "AFTER"), pair.map { it.photo.category })
                            assertEquals(pair.first().photo.pairId, pair.last().photo.pairId)
                            val (a, b) = pair.map { it.bounds }
                            if (design.id == "pair.vertical" && grid == ReportGrid.PAIR_1) {
                                assertTrue(tag, a.bottom < b.top)
                            } else {
                                assertEquals(a.top, b.top, 0.01f)
                                assertTrue(tag, a.right < b.left)
                            }
                        }
                }
            }
            combinations++
        }
        assertEquals(288, combinations)
    }

    @Test fun eachFamilyHasSixDifferentStructuresEvenWithTheSameDensityAndNoOptionalFields() {
        assertEquals(18, catalog.all.map { it.id }.distinct().size)
        for (family in AUTO_FORMATS) {
            val templates = catalog.forFamily(family)
            val reference = if (family == PAIR_FORMAT) ReportGrid.PAIR_2 else ReportGrid.FOUR
            val bodies = templates.map { design ->
                val options = catalog.apply(AutoLaporSnapshot(), design, reference)
                val photos = input(4, design.pair()).map { it.copy(caption = "") }
                val layout = plan(options, photos, mapOf("JUDUL" to "Pemeriksaan"))
                audit(design.id, layout, photos, 4)
                assertFalse(layout.text().contains("CATATAN"))
                assertFalse(layout.text().contains("Pelanggan:"))
                assertFalse(layout.text().contains("Inspektor:"))
                assertFalse(layout.text().contains("Lulus"))
                assertFalse(layout.elements().any { it is LayoutElement.Text && it.style == LayoutTextStyle.CAPTION })
                layout.elements().filterNot { it is LayoutElement.Box }.map { it.bounds }
            }
            assertEquals(family, 6, bodies.distinct().size)
        }
    }

    @Test fun longWordsLongCaptionsBrandAndMixedStagesSurviveEveryDesign() {
        val large = brand.copy(
            company = "K".repeat(100), address = "A".repeat(220), footerNote = "M".repeat(160),
            email = "M".repeat(120), customer = "W".repeat(120), landscape = true,
        )
        for (design in catalog.all) {
            val options = catalog.apply(large, design, design.grids.first { it.count == 8 })
            val values = facts + ("CATATAN" to ("Kalimat pertama. ".repeat(95) + "UjungCatatan"))
            val photos = input(11, design.pair()).mapIndexed { i, photo ->
                photo.copy(caption = if (i % 3 == 0) "${i}awal " + "W".repeat(1300) + " akhir$i" else "")
            }
            val layout = plan(options, photos, values)
            audit(design.id, layout, photos, 8)
            val text = layout.text()
            assertTrue("UjungCatatan" in text)
            for (i in 0..10 step 3) {
                assertTrue("${i}awal" in text)
                assertTrue("akhir$i" in text)
            }
            assertTrue(layout.pages.size > 2)
        }
    }

    @Test fun explicitOrientationOverridesAspectAndPreStampedEvidenceCanNeverBeCropped() {
        val photos = input(2).map { it.copy(widthPixels = 1920, heightPixels = 1080,
            placement = PhotoPlacementV1(PhotoFitMode.COVER, zoomPermille = 3200)) }
        val design = catalog.forFamily(WORK_FORMAT).first()
        fun frames(grid: ReportGrid) = plan(catalog.apply(brand, design, grid), photos,
            stamped = photos.map { it.id }.toSet()).photos()
        val stacked = frames(ReportGrid.STACKED)
        val beside = frames(ReportGrid.SIDE_BY_SIDE)
        assertTrue(stacked[0].bounds.bottom < stacked[1].bounds.top)
        assertTrue(beside[0].bounds.right < beside[1].bounds.left)
        assertTrue((stacked + beside).all { it.watermarkLines.isEmpty() &&
            it.cropGeometry.sourceRect.width == 1.0 && it.cropGeometry.sourceRect.height == 1.0 })
    }

    @Test fun noSyntheticComparisonWhenDuplicatedMissingOrSameSide() {
        val options = catalog.apply(brand, catalog.forFamily(PAIR_FORMAT).first(), ReportGrid.PAIR_4)
        val input = input(6, pair = true)
        val photos = listOf(input[1], input[0], input[2], input[3].copy(category = "BEFORE"),
            input[4].copy(pairId = null), input[5], input[5].copy(id = "f6"))
        val layout = plan(options, photos)
        assertEquals(listOf("f0", "f1"), layout.photos().take(2).map { it.photo.id })
        assertEquals(setOf("f2", "f3", "f4", "f5", "f6"), layout.comparisonOverflowPhotoIds.toSet())
        assertEquals(2, layout.pages.first().elements.count { it is LayoutElement.Photo })
        assertTrue(layout.pages.drop(1).none { p -> p.elements.filterIsInstance<LayoutElement.Text>()
            .any { "Pasangan " in it.text } })
    }

    @Test fun continuationPageWithRoomTakesNextPhotoRowInsteadOfOrphaningAFewLines() {
        val design = catalog.all.single { it.id == "inspect.conditions" }
        val options = catalog.apply(brand, design, ReportGrid.SIX)
        val photos = input(8).mapIndexed { i, photo ->
            if (i == 0) photo.copy(caption = "W".repeat(265) + " akhir") else photo
        }
        val layout = plan(options, photos)
        audit(design.id, layout, photos, 6)
        assertEquals(listOf(6, 2), layout.pages.map { page -> page.elements.count { it is LayoutElement.Photo } })
        val second = layout.pages.last().elements.filterIsInstance<LayoutElement.Text>().joinToString(" ") { it.text }
        assertTrue("lanjutan" in second && "akhir" in second)
    }

    @Test fun v3SettingsRoundTripCanonicallyAndRejectInvalidDraftKeys() {
        val all = ReportPiece.entries.toSet()
        val variants = listOf(emptySet(), all) + all.map { setOf(it) }
        for (density in ReportDensity.entries) for (adaptive in listOf(true, false)) for (hidden in variants) {
            val value = ReportLayoutOptions(density, adaptive, hidden)
            assertEquals(value, ReportLayoutOptions.decode(value.encode()))
        }
        listOf("", "2|STANDARD|FIXED|", "1|STANDARD|GRID|", "1|SMALL|FIXED|", "1|OPEN|FIXED|FUTURE",
            "1|OPEN|FIXED|DATE,DATE", "1|OPEN|FIXED|STAFF,DATE").forEach {
            assertTrue(it, runCatching { ReportLayoutOptions.decode(it) }.isFailure)
        }
        val old = brand.copy(showMetadata = false)
        val edited = old.withDisplay(old.displayOptions().copy(adaptive = false))
        assertTrue(old.layout == null && old.designId.isEmpty())
        assertTrue(edited.validated().layout?.adaptive == false)
        assertTrue(edited.displayOptions().hidden.containsAll(listOf(ReportPiece.DATE, ReportPiece.CUSTOMER,
            ReportPiece.STAFF, ReportPiece.LOCATION)))
        val dense = catalog.apply(brand, catalog.forFamily(WORK_FORMAT).first(), ReportGrid.SIXTEEN)
        assertTrue(runCatching { dense.copy(layout = null).validated() }.isFailure)
    }

    @Test fun fixedGridKeepsPartialCellAndAdaptiveCanUseEmptySpaceWithoutStretchingOrCrop() {
        val design = catalog.all.single { it.id == "doc.classic" }
        val options = catalog.apply(brand, design, ReportGrid.FOUR)
        val fixed = options.withDisplay(ReportLayoutOptions(adaptive = false))
        val one = input(1)
        val single = plan(fixed, one)
        val four = plan(fixed, input(4))
        assertEquals(four.photos().first().bounds, single.photos().single().bounds)
        val expanded = plan(options, one)
        audit("adaptive", expanded, one, 4)
        val small = single.photos().single().renderedBounds()
        val large = expanded.photos().single().renderedBounds()
        assertTrue(large.right - large.left > small.right - small.left)
        assertTrue(large.bottom - large.top > small.bottom - small.top)
        val wide = input(2).map { it.copy(widthPixels = 1600, heightPixels = 900) }
        val full = plan(options, wide)
        audit("two wide", full, wide, 4)
        assertTrue(full.photos().first().bounds.bottom < full.photos().last().bounds.top)
        val partial = plan(fixed, wide)
        assertTrue(partial.photos().first().bounds.right < partial.photos().last().bounds.left)
        assertEquals(ReportGrid.FOUR, ReportDesignCatalog.grid(options))
        val gaps = ReportDensity.entries.map {
            val row = plan(fixed.withDisplay(ReportLayoutOptions(it, false)), wide).photos()
            row.last().bounds.left - row.first().bounds.right
        }
        assertTrue(gaps[0] > gaps[1] && gaps[1] > gaps[2])
    }

    @Test fun denseGridsHaveTheDeclaredGeometryAndKeepAllSidesCaptionsAndStamps() {
        val photoDesign = catalog.all.single { it.id == "doc.classic" }
        val pairDesign = catalog.all.single { it.id == "pair.multi" }
        for (grid in listOf(ReportGrid.NINE, ReportGrid.TWELVE, ReportGrid.SIXTEEN, ReportGrid.PAIR_6, ReportGrid.PAIR_8)) {
            val pair = grid.name.startsWith("PAIR")
            for (density in ReportDensity.entries) for (adaptive in listOf(false, true)) {
                val chosen = catalog.apply(brand, if (pair) pairDesign else photoDesign, grid)
                    .withDisplay(ReportLayoutOptions(density, adaptive))
                val photos = input(grid.count, pair).mapIndexed { i, photo ->
                    if (i == 3) photo.copy(caption = "Catatan tentang kondisi sebelum pekerjaan. ".repeat(25) +
                        " AKHIR") else photo
                }
                val layout = plan(chosen, photos)
                val label = "$grid $density $adaptive"
                audit(label, layout, photos, grid.count)
                val first = layout.pages.first().elements.filterIsInstance<LayoutElement.Photo>()
                assertEquals(label, grid.count, first.size)
                assertEquals(label, grid.columns, first.distinctBy { it.bounds.left }.size)
                assertEquals(label, grid.rows, first.distinctBy { it.bounds.top }.size)
                assertTrue(label, "AKHIR" in layout.text())
                if (pair) {
                    first.chunked(2).forEachIndexed { i, row ->
                        val ordinal = (i + 1).toString().padStart(2, '0')
                        assertTrue(label, "$ordinal  /  Sebelum" in layout.text())
                        assertTrue(label, "$ordinal  /  Sesudah" in layout.text())
                        assertEquals(row.first().photo.pairId, row.last().photo.pairId)
                    }
                }
            }
        }
    }

    @Test fun titleOnlyRemovesOptionalFieldsAndCaptionSpaceButDoesNotChangeEvidence() {
        for (design in catalog.all) {
            val shown = catalog.apply(brand, design)
            val options = shown.withDisplay(ReportLayoutOptions(hidden = ReportPiece.entries.toSet()))
            val photos = input(4, design.pair())
            val layout = plan(options, photos)
            audit(design.id, layout, photos, shown.photosPerPage)
            val text = layout.text()
            assertTrue("Perawatan unit AC" in text)
            for (value in listOf("Lintas", "0800", "teknisi", "Wisma", "Palembang", "Disusun",
                "Desember", "Gedung", "Ari", "Pemeriksaan rutin", "CATATAN", "Bukti", "Temuan", "Dokumentasi")) {
                assertFalse("${design.id}: $value in $text", value in text)
            }
            assertEquals(design.pair(), text.contains("Sebelum") && text.contains("Sesudah"))
            assertFalse(layout.elements().any { it is LayoutElement.Text && it.style == LayoutTextStyle.CAPTION })
            val blank = plan(options, photos.map { it.copy(caption = "") })
            assertEquals(blank.photos().map { it.bounds }, layout.photos().map { it.bounds })
            assertEquals(photos, layout.photos().map { it.photo })
        }
    }

    @Test fun bothSixVsEightImbalancesAreVisibleAndNeverReclassifiedOrPairedByPosition() {
        val design = catalog.all.single { it.id == "pair.side" }
        val options = catalog.apply(brand, design, ReportGrid.PAIR_6)
            .withDisplay(ReportLayoutOptions(hidden = ReportPiece.entries.toSet()))
        for (side in PAIR_STAGES.keys) {
            val list = input(16, true).filterNot { it.category == side && it.pairId in listOf("p6", "p7") }
            val layout = plan(options, list)
            audit(side, layout, list, 12)
            assertEquals(list.map { it.id }.takeLast(2), layout.comparisonOverflowPhotoIds)
            assertTrue("Belum berpasangan" in layout.text())
            val first = layout.pages.first().elements.filterIsInstance<LayoutElement.Photo>()
            assertEquals(12, first.size)
            first.chunked(2).forEach { pair ->
                assertEquals(listOf("BEFORE", "AFTER"), pair.map { it.photo.category })
                assertEquals(pair.first().photo.pairId, pair.last().photo.pairId)
            }
        }
    }

    @Test fun matchingDensityChangesInformationOrderNotJustColorsAndCaptionsReclaimSpace() {
        fun layout(id: String, grid: ReportGrid, caption: String): LayoutPlan {
            val choice = catalog.all.single { it.id == id }
            val options = catalog.apply(brand, choice, grid).withDisplay(ReportLayoutOptions(adaptive = false))
            return plan(options, input(grid.count, choice.pair()).map { it.copy(caption = caption) },
                mapOf("JUDUL" to "Dokumentasi"))
        }
        for ((id, grid) in listOf("pair.notes" to ReportGrid.PAIR_2, "inspect.detail" to ReportGrid.FOUR,
            "doc.classic" to ReportGrid.SIXTEEN)) {
            val with = layout(id, grid, "Uraian")
            val first = with.photos().first().bounds
            val caption = with.elements().filterIsInstance<LayoutElement.Text>().first { it.text == "Uraian" }.bounds
            if (id == "doc.classic") assertTrue(caption.top >= first.bottom - 0.01f)
            else assertTrue(caption.bottom <= first.top + 0.01f)
            val empty = layout(id, grid, "   ").photos().first().bounds
            assertTrue(empty.bottom - empty.top > first.bottom - first.top)
        }
    }

    @Test fun invalidDraftCannotSilentlyChangeFamilyCountOrGrid() {
        val pair = catalog.forFamily(PAIR_FORMAT).first()
        val valid = catalog.apply(brand, pair)
        val service = brand.copy(stages = SERVICE_STAGES)
        assertEquals(SERVICE_STAGES, catalog.apply(service, catalog.forFamily(WORK_FORMAT).last()).stages)
        assertEquals(PAIR_STAGES, catalog.apply(service, pair).stages)
        assertTrue(runCatching { catalog.apply(service, pair, ReportGrid.SINGLE) }.isFailure)
        listOf(valid.copy(photosPerPage = 8), valid.copy(templateId = INSPECTION_FORMAT),
            valid.copy(designId = "future"), valid.copy(designId = ""), valid.copy(gridId = ""),
            valid.copy(gridId = ReportGrid.SIDE_BY_SIDE.name), brand.copy(photosPerPage = 6)
        ).forEach { assertTrue(runCatching { it.validated() }.isFailure) }
    }
}
