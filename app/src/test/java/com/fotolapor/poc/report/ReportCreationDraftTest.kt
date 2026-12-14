package com.fotolapor.poc.report

import com.fotolapor.poc.report.data.*
import org.junit.Assert.*
import org.junit.Test

class ReportCreationDraftTest {
    private fun work(id: String) = WORK_PRESETS.single { it.id == id }

    @Test fun newSetupUsesTheOneCatalogAndNeverPromotesExampleData() {
        assertEquals("general", ReportCreationDraft.initial(AutoLaporState()).presetId)
        for (source in WORK_PRESETS) {
            val state = AutoLaporState(AutoLaporProfileRow(defaultPresetId = source.id))
            val form = ReportCreationDraft.initial(state)
            assertEquals(source.id, form.presetId)
            assertEquals(source.version, form.presetVersion)
            assertEquals(source.options.designId, form.options.designId)
            assertEquals(source.options.gridId, form.options.gridId)
            assertEquals(source.options.stages.entries.toList(), form.options.stages.entries.toList())
            assertEquals(source.options.templateId, form.options.templateId)
            assertEquals(form.options, form.options.templateDefaults())
            assertEquals(form, form.use(source))
        }
    }

    @Test fun editsRemainLocalAndSelectingAnotherWorkPreservesTheForm() {
        val start = ReportCreationDraft.initial(AutoLaporState()).use(work("ac-service"))
            .copy(title = "Ruang kerja", customer = "A", site = "Lokasi 1")
        assertEquals("doc.story", start.options.designId)
        assertEquals(ReportGrid.STACKED, ReportDesignCatalog.grid(start.options))
        val density = ReportLayoutOptions(ReportDensity.COMPACT, false, setOf(ReportPiece.DATE))
        val edited = start.copy(options = ReportDesignCatalog.apply(
            start.options, ReportDesignCatalog.resolve(start.options), ReportGrid.SIXTEEN,
        ).withDisplay(density))
        assertEquals(ReportGrid.SIXTEEN, ReportDesignCatalog.grid(edited.options))
        assertEquals(density, edited.options.displayOptions())
        assertFalse(start.stagesChanged(edited))
        val proposed = edited.use(work("delivery"))
        assertTrue(edited.stagesChanged(proposed))
        assertEquals("Ruang kerja", proposed.title)
        assertEquals("A", proposed.customer)
        assertEquals("Lokasi 1", proposed.site)
        assertEquals(ReportGrid.SIXTEEN, ReportDesignCatalog.grid(edited.options))
        assertEquals(ReportGrid.STACKED, ReportDesignCatalog.grid(work("ac-service").options))
    }

    @Test fun deliveryCannotInventProcessAndSingleStageMayBeInferred() {
        val input = BetaPhotoDraft(photos = listOf(
            GallerySelection("second", "  Label foto  "), GallerySelection("first", "  "),
        ))
        val quick = requireNotNull(input.forCreation(work("general").creationLayout()))
        assertEquals(listOf("second", "first"), quick.map { it.photoId })
        assertEquals(listOf("PROCESS", "PROCESS"), quick.map { it.categoryId })
        assertEquals("Label foto", quick.first().caption)
        assertNull(quick.last().caption)
        val delivery = work("delivery").creationLayout()
        assertNull(input.forCreation(delivery))
        assertNull(input.stage("second", "PROCESS").stage("first", "AFTER").forCreation(delivery))
        assertTrue(runCatching { input.stage("second", "PROCESS", delivery.stages.keys) }.isFailure)
        val assigned = input.stage("second", "AFTER").stage("first", "BEFORE")
        assertEquals(listOf("AFTER", "BEFORE"), assigned.forCreation(delivery)?.map { it.categoryId })
        assertNull(input.copy(photos = input.photos + input.photos.first()).forCreation(delivery))
    }

    @Test fun renovationAllowsUnpairedProgressButNotAProgressPairOrCrossFamilyReuse() {
        val renovation = work("renovation").creationLayout()
        val pair = BetaPhotoDraft(family = GalleryFamily.COMPARISON)
            .selectAll(listOf("left", "right", "extra"))
            .stage("left", "BEFORE").stage("right", "AFTER").pair("left", "right")
            .stage("extra", "PROCESS", renovation.stages.keys)
        val choices = requireNotNull(pair.forCreation(renovation))
        assertEquals(choices.first().pairId, choices[1].pairId)
        assertNotNull(choices.first().pairId)
        assertEquals("PROCESS", choices.last().categoryId)
        assertNull(choices.last().pairId)
        assertNull(pair.forCreation(work("pair").creationLayout()))
        assertNull(pair.forCreation(work("ac-service").creationLayout()))
        val invalid = choices.dropLast(1) + choices.last().copy(pairId = "orphan")
        assertNull(pair.copy(photos = invalid).forCreation(renovation))
        assertEquals(pair, BetaPhotoDraft.restore(pair.savedFields()))
    }

    @Test fun unevenPhotoCountsRemainExplicitWithoutGuessingPairs() {
        val before = (1..6).map { GallerySelection("b" + it, categoryId = "BEFORE") }
        val after = (1..8).map { GallerySelection("a" + it, categoryId = "AFTER") }
        val ordered = after + before
        val draft = BetaPhotoDraft(photos = ordered, family = GalleryFamily.COMPARISON)
        val selected = requireNotNull(draft.forCreation(work("pair").creationLayout()))
        assertEquals(ordered, selected)
        assertTrue(selected.none { it.pairId != null })
        assertNull(draft.copy(photos = ordered + ordered.first()).forCreation(work("pair").creationLayout()))
    }
}
