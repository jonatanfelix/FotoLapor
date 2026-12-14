package com.fotolapor.poc.report

import com.fotolapor.poc.report.data.AutoLaporSnapshot
import com.fotolapor.poc.report.data.ComparisonReview
import com.fotolapor.poc.report.data.INSPECTION_FORMAT
import com.fotolapor.poc.report.data.WORK_FORMAT
import com.fotolapor.poc.report.data.comparisonCaptureSide
import com.fotolapor.poc.report.data.GallerySelection
import com.fotolapor.poc.report.data.PAIR_FORMAT
import com.fotolapor.poc.report.data.ReportDesignCatalog
import com.fotolapor.poc.report.data.ReportGrid
import com.fotolapor.poc.report.data.ReportLayoutOptions
import com.fotolapor.poc.report.data.ReportPiece
import org.junit.Assert.*
import org.junit.Test

class ComparisonMembershipTest {
    private fun make(before: Int, after: Int): BetaPhotoDraft {
        val source = buildMap {
            repeat(before) { put("b$it", "BEFORE") }
            repeat(after) { put("a$it", "AFTER") }
        }
        var draft = BetaPhotoDraft(title = "Lokasi", family = GalleryFamily.COMPARISON)
            .selectAll(source.keys.toList()).withCaptureStages(source)
        val count = minOf(before, after)
        repeat(count) { i -> draft = draft.pair("b$i", "a${count - i - 1}") }
        return draft
    }

    @Test fun unequalAndOneSidedCapturesStayOnTheirOriginalSideAcrossGridAndRecreation() {
        for ((before, after) in listOf(6 to 8, 8 to 6, 1 to 0, 0 to 1, 3 to 3)) {
            val initial = make(before, after)
            val original = initial.assignments().associateBy { it.photoId }
            val reordered = initial.move(initial.photos.last().photoId, -1)
            for (grid in listOf(ReportGrid.PAIR_1, ReportGrid.PAIR_2, ReportGrid.PAIR_3)) {
                val options = ReportDesignCatalog.apply(
                    AutoLaporSnapshot(), ReportDesignCatalog.forFamily(PAIR_FORMAT).first(), grid,
                )
                val changed = reordered.withDesign(options)
                val draft = requireNotNull(BetaPhotoDraft.restore(changed.savedFields()))
                assertTrue(draft.ready(original.keys))
                assertEquals(changed, draft)
                val uses = draft.assignments()
                assertEquals(original, uses.associateBy { it.photoId })
                assertEquals(before + after, uses.size)
                assertEquals(before, uses.count { it.categoryId == "BEFORE" })
                assertEquals(after, uses.count { it.categoryId == "AFTER" })
                val review = ComparisonReview(uses)
                assertEquals(minOf(before, after), review.completeCount)
                assertEquals((before - after).coerceAtLeast(0), review.unmatchedBefore)
                assertEquals((after - before).coerceAtLeast(0), review.unmatchedAfter)
                if (after == 8) assertEquals("Masih ada 2 foto Sesudah yang belum memiliki pasangan.", review.warning)
                if (before == 8) assertEquals("Masih ada 2 foto Sebelum yang belum memiliki pasangan.", review.warning)
                repeat(review.completeCount) { i ->
                    assertEquals("a${review.completeCount - i - 1}", review.partners["b$i"])
                }
            }
        }
    }

    @Test fun orderingNeverCreatesPairsOrOverridesAUserSide() {
        val raw = BetaPhotoDraft("Uji", family = GalleryFamily.COMPARISON).toggle("blue").toggle("red")
        assertFalse(raw.copy(pairsConfirmed = true).ready(setOf("blue", "red")))
        assertTrue(runCatching { raw.assignments() }.isFailure)
        assertTrue(raw.canSuggestSinglePair())
        val moved = raw.move("blue", 1)
        assertTrue(runCatching { moved.confirmSinglePair("blue", "red") }.isFailure)
        val confirmed = moved.confirmSinglePair("red", "blue")
        assertEquals("BEFORE", confirmed.photos.first().categoryId)
        assertEquals("red", ComparisonReview(confirmed.photos).partners["blue"])
        val assigned = raw.stage("red", "AFTER")
            .withCaptureStages(mapOf("red" to "BEFORE", "blue" to "AFTER"))
        assertFalse(assigned.canSuggestSinglePair())
        assertTrue(assigned.assignments().all { it.categoryId == "AFTER" && it.pairId == null })
        assertTrue(runCatching { assigned.pair("blue", "red") }.isFailure)
        val both = assigned.stage("blue", "BEFORE")
        assertEquals(2, ComparisonReview(both.assignments()).unmatched)
        assertTrue(ComparisonReview(both.assignments()).partners.isEmpty())
    }

    @Test fun replacingOrRemovingDetachesOnlyTheAffectedPartner() {
        val original = make(3, 4)
        val originalLinks = ComparisonReview(original.photos).partners
        val edited = original.pair("b0", "a3")
        val changed = ComparisonReview(edited.assignments())
        assertEquals("a3", changed.partners["b0"])
        assertNull(changed.partners["a2"])
        assertEquals(originalLinks["b1"], changed.partners["b1"])
        assertTrue(runCatching { original.pair("b0", "a1") }.isFailure)
        val removed = edited.toggle("a3")
        assertEquals(6, removed.assignments().size)
        assertNull(removed.photos.single { it.photoId == "b0" }.pairId)
        assertEquals(2, ComparisonReview(removed.assignments()).completeCount)
        assertEquals(2, ComparisonReview(edited.unpair("a3").assignments()).completeCount)
        val corrected = edited.stage("a3", "BEFORE")
        assertNull(corrected.photos.single { it.photoId == "b0" }.pairId)
        assertEquals("BEFORE", corrected.photos.single { it.photoId == "a3" }.categoryId)
        val derivative = edited.annotatedCopy("a3", "new")
        assertNull(derivative.photos.single { it.photoId == "new" }.pairId)
        assertEquals(2, ComparisonReview(derivative.assignments()).completeCount)
        assertEquals(originalLinks, ComparisonReview(original.assignments()).partners)
    }

    @Test fun restoredLegacyApprovalNeverAuthorizesInventedPairsOrBrokenLinks() {
        val saved = listOf("FL:gallery-v3", "COMPARISON", "true", "", "", "Lokasi", "true",
            "idA", "Pintu", "", "idB", "", "")
        val legacy = requireNotNull(BetaPhotoDraft.restore(saved))
        assertFalse(legacy.pairsConfirmed)
        assertFalse(legacy.ready(setOf("idA", "idB")))
        assertTrue(runCatching { legacy.assignments() }.isFailure)
        val malformed = make(1, 1).let { it.copy(photos = it.photos.dropLast(1)) }
        assertNull(BetaPhotoDraft.restore(malformed.savedFields()))
        assertEquals(1, ComparisonReview(malformed.photos).unmatchedBefore)
        val sameSide = listOf(GallerySelection("p", categoryId = "AFTER", pairId = "m"),
            GallerySelection("q", categoryId = "AFTER", pairId = "m"))
        assertEquals(0, ComparisonReview(sameSide).completeCount)
        assertEquals(2, ComparisonReview(sameSide).unmatchedAfter)
    }

    @Test fun optionalCaptionsTrimClearAndNeverCrossReportUses() {
        for (family in GalleryFamily.entries) {
            val blank = if (family == GalleryFamily.COMPARISON) make(1, 0)
                else BetaPhotoDraft("Lokasi", family = family).toggle("b0")
            assertTrue(blank.ready(setOf("b0")))
            assertNull(blank.assignments().single().caption)
            val first = blank.caption("b0", "  Pintu  ")
            val second = blank.caption("b0", "Lain")
            assertEquals("Pintu", first.assignments().single().caption)
            assertNull(first.caption("b0", "   ").assignments().single().caption)
            assertNull(first.caption("b0", "").assignments().single().caption)
            assertEquals("Lain", second.assignments().single().caption)
        }
    }

    @Test fun familyChangesDiscardHomonymousStagesButRetainCaptionsAndSelectedDisplay() {
        val display = ReportLayoutOptions(adaptive = false, hidden = setOf(ReportPiece.CAPTION))
        fun design(family: GalleryFamily) = BetaPhotoDraft(family = family).designOptions().copy(layout = display)
        val inspection = design(GalleryFamily.INSPECTION)
        val comparison = design(GalleryFamily.COMPARISON)
        val general = design(GalleryFamily.GENERAL)
        val origins = mapOf("cameraBefore" to "BEFORE", "cameraAfter" to "AFTER")
        val draft = BetaPhotoDraft("Panel").selectAll(listOf("cameraBefore", "cameraAfter", "import"))
            .caption("cameraBefore", "Tetap").withDesign(inspection)
            .stage("cameraBefore", "AFTER").stage("cameraAfter", "BEFORE").stage("import", "AFTER")
        assertEquals(draft.photos, draft.withDesign(inspection).photos)
        for (viaGeneral in listOf(false, true)) {
            val switched = (if (viaGeneral) draft.withDesign(general) else draft).withDesign(comparison)
            val restored = requireNotNull(BetaPhotoDraft.restore(switched.savedFields()))
            assertTrue(restored.photos.all { it.categoryId == null && it.pairId == null })
            assertEquals(display.encode(), restored.layoutKey)
            assertEquals(display, restored.designOptions().layout)
            val seeded = restored.withCaptureStages(origins)
            assertEquals(listOf("BEFORE", "AFTER", null), seeded.photos.map { it.categoryId })
            assertFalse(seeded.ready(setOf("cameraBefore", "cameraAfter", "import")))
            val paired = seeded.stage("import", "BEFORE").pair("cameraBefore", "cameraAfter")
            val changedGrid = ReportDesignCatalog.apply(
                comparison, ReportDesignCatalog.resolve(comparison), ReportGrid.PAIR_3,
            )
            assertEquals(paired.photos, paired.withDesign(changedGrid).photos)
            val back = (if (viaGeneral) paired.withDesign(general) else paired).withDesign(inspection)
            assertEquals(draft.plain(), back.photos)
            assertFalse(back.pairsConfirmed)
            assertTrue(back.assignments().all { it.categoryId == "PROCESS" && it.pairId == null })
            assertEquals(display, back.designOptions().layout)
        }
    }

    @Test fun progressIsAnExtraOnlyWhenTheReportDefinesThatStage() {
        val uses = make(1, 1).assignments() + GallerySelection("progress", categoryId = "PROCESS")
        assertEquals(1, ComparisonReview(uses).unclassified)
        val stages = setOf("BEFORE", "PROCESS", "AFTER")
        val review = ComparisonReview(uses, stages)
        assertEquals(1, review.completeCount)
        assertEquals(0, review.unmatched)
        assertEquals(0, review.unclassified)
        assertEquals("", review.warning)
        assertFalse(review.isSide("PROCESS"))
        assertFalse(review.needsClassification("PROCESS"))
        assertTrue(review.needsClassification(null))
        assertTrue(review.needsClassification("UNKNOWN"))
        assertNull(review.partners["progress"])
    }

    @Test fun frozenWorkRolesNeverBecomeComparisonSidesByKeyAlone() {
        for (stages in listOf(
            mapOf("BEFORE" to "Perangkat", "AFTER" to "Titik akhir"),
            mapOf("BEFORE" to "Barang", "AFTER" to "Serah terima"),
            mapOf("BEFORE" to "Sesudah", "AFTER" to "Sebelum"),
            mapOf("BEFORE" to "Sebelum dibersihkan", "AFTER" to "After delivery"),
            null,
        )) {
            assertNull(comparisonCaptureSide(WORK_FORMAT, "BEFORE", stages))
            assertNull(comparisonCaptureSide(WORK_FORMAT, "AFTER", stages))
        }
        for (labels in listOf("Sebelum" to "Sesudah", " BEFORE " to "After")) {
            val stages = mapOf("BEFORE" to labels.first, "AFTER" to labels.second)
            assertEquals("BEFORE", comparisonCaptureSide(WORK_FORMAT, "BEFORE", stages))
            assertEquals("AFTER", comparisonCaptureSide(WORK_FORMAT, "AFTER", stages))
            assertNull(comparisonCaptureSide(INSPECTION_FORMAT, "AFTER", stages))
        }
        assertEquals("BEFORE", comparisonCaptureSide(PAIR_FORMAT, "BEFORE", null))
        assertNull(comparisonCaptureSide(PAIR_FORMAT, "PROCESS", null))
        assertEquals("Sebelum dibersihkan", gallerySessionStageLabel("Sebelum dibersihkan"))
        assertEquals("Perangkat", gallerySessionStageLabel("Perangkat"))
    }

    @Test fun activeStageLabelsDoNotCollapseToGenericSession() {
        assertEquals("Sebelum", galleryStageName("BEFORE"))
        assertEquals("Sebelum", galleryStageName("Sebelum"))
        assertEquals("Sesudah", galleryStageName("Sesudah"))
        assertEquals("Tindakan", galleryStageName("Tindakan"))
        assertEquals("Sesi ini", galleryStageName("unknown"))
    }
}
