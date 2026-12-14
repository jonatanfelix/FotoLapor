package com.fotolapor.poc.report

import com.fotolapor.poc.report.data.GallerySelection
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.validateGalleryPairs
import org.junit.Assert.*
import org.junit.Test

class GalleryOrganizationTest {
    private fun photo(i: Int, kind: String = "CAMERA") = PhotoEntity(
        "p$i", "origin", "never-used", kind, "0".repeat(64), "image/jpeg",
        101, 800, 600, null, 10_000L - i, 0, i, "SOURCE_SAVED",
    )

    @Test fun sourceSessionAndDateOrderDoNotRewriteSelection() {
        val photos = listOf(photo(1), photo(2, "PICKER_IMPORT"), photo(3, "ANNOTATION"), photo(4))
        val active = mapOf("p2" to "PROCESS", "p4" to "AFTER")
        val selection = BetaPhotoDraft().toggle("p4").caption("p4", "awal")
        fun ids(filter: GalleryFilter, reverse: Boolean = false) =
            photos.galleryView(filter, active, setOf("p1", "p4"), reverse, setOf("p1")).map { it.id }
        assertEquals(listOf("p1", "p2", "p3", "p4"), ids(GalleryFilter.ALL))
        assertEquals(listOf("p4", "p2"), ids(GalleryFilter.ACTIVE, true))
        assertEquals(listOf("p2"), ids(GalleryFilter.IMPORTED))
        assertEquals(listOf("p3"), ids(GalleryFilter.ANNOTATED))
        assertEquals(listOf("p1"), ids(GalleryFilter.QUICK))
        assertEquals(listOf("p1", "p4"), ids(GalleryFilter.CAMERA))
        assertEquals(listOf("p1", "p4"), ids(GalleryFilter.SELECTED))
        val addFiltered = selection.selectAll(ids(GalleryFilter.ACTIVE))
        assertEquals(listOf(GallerySelection("p4", "awal"), GallerySelection("p2")), addFiltered.photos)
        assertEquals(addFiltered, addFiltered.selectAll(listOf("p2", "p2", "p4")))
    }

    @Test fun editedAssetIsSeparateAndDoesNotLeakPairOrStageToAnotherReport() {
        val original = BetaPhotoDraft().toggle("x").caption("x", "Panel").stage("x", "BEFORE")
        val edited = original.annotatedCopy("x", "a")
        assertEquals("x", original.photos.single().photoId)
        assertEquals("BEFORE", edited.photos.single().categoryId)
        assertEquals(GallerySelection("a", "Panel"), edited.plain().single())
        assertEquals("a", edited.assignments().single().photoId)
        assertEquals("BEFORE", edited.copy(family = GalleryFamily.INSPECTION).assignments().single().categoryId)
        assertNull(edited.assignments().single().categoryId)
    }

    @Test fun explicitPairReviewIsRequiredAndReorderCannotRewriteConfirmedMemberships() {
        val ids = listOf("b1", "a1", "b2", "a2")
        val draft = BetaPhotoDraft("Servis", family = GalleryFamily.COMPARISON).selectAll(ids)
        assertFalse(draft.ready(ids.toSet()))
        assertThrows(IllegalArgumentException::class.java) { draft.assignments() }
        // A legacy approval flag alone cannot authorize automatic alternation.
        assertFalse(draft.copy(pairsConfirmed = true).ready(ids.toSet()))
        val confirmed = draft.stage("b1", "BEFORE").stage("a1", "AFTER")
            .stage("b2", "BEFORE").stage("a2", "AFTER")
            .pair("b1", "a1").pair("b2", "a2")
        assertTrue(confirmed.ready(ids.toSet()))
        assertEquals(confirmed, BetaPhotoDraft.restore(confirmed.savedFields()))
        val choices = confirmed.assignments()
        choices.validateGalleryPairs(emptySet())
        assertEquals(ids, choices.map { it.photoId })
        assertEquals(listOf("BEFORE", "AFTER", "BEFORE", "AFTER"), choices.map { it.categoryId })
        assertEquals(choices[0].pairId, choices[1].pairId)
        assertEquals(choices[2].pairId, choices[3].pairId)
        assertNotEquals(choices[0].pairId, choices[2].pairId)
        assertEquals(choices.toSet(), confirmed.move("a1", -1).assignments().toSet())
        val removed = confirmed.toggle("b2")
        assertTrue(removed.ready(ids.toSet()))
        assertNull(removed.assignments().single { it.photoId == "a2" }.pairId)
        assertFalse(confirmed.selectAll(listOf("b3", "a3")).pairsConfirmed)
        assertTrue(confirmed.caption("b1", "ket").pairsConfirmed)
    }

    @Test fun invalidOrCollidingPairsRejectedBeforeInsertion() {
        val before = GallerySelection("x", categoryId = "BEFORE", pairId = "pair")
        val after = GallerySelection("y", categoryId = "AFTER", pairId = "pair")
        listOf(
            listOf(before),
            listOf(before, after.copy(categoryId = "BEFORE")),
            listOf(before, after.copy(photoId = "x")),
            listOf(before.copy(categoryId = "WRONG"), after),
            listOf(before, after, after.copy(photoId = "z")),
        ).forEach { choices ->
            assertThrows(IllegalArgumentException::class.java) { choices.validateGalleryPairs(emptySet()) }
        }
        assertThrows(IllegalArgumentException::class.java) { listOf(before, after).validateGalleryPairs(setOf("pair")) }
    }

    @Test fun betaLegacyDraftAndLongGallerySurviveRecreation() {
        assertEquals("detil", BetaPhotoDraft.restore(listOf("FL:gallery-v2", "true", "a", "detil"))?.photos?.single()?.caption)
        val photos = List(5_000) { photo(it) }
        val ids = photos.map { it.id }
        val draft = BetaPhotoDraft("Laporan").selectAll(ids)
        assertEquals(draft, BetaPhotoDraft.restore(draft.savedFields()))
        assertEquals(ids.reversed(), photos.galleryView(GalleryFilter.SELECTED, emptyMap(), ids.toSet(), true).map { it.id })
    }
}
