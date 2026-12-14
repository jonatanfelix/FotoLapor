package com.fotolapor.poc.report

import com.fotolapor.poc.report.data.AutoLaporSnapshot
import com.fotolapor.poc.report.data.GallerySelection
import com.fotolapor.poc.report.data.PAIR_FORMAT
import com.fotolapor.poc.report.data.ReportDesignCatalog
import com.fotolapor.poc.report.data.ReportGrid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BetaPhotoDraftTest {
    private val available = setOf("a", "b", "c")

    @Test fun tapOrderWinsAndTheCaptionTravelsWithItsPhoto() {
        val draft = BetaPhotoDraft(title = "Lokasi")
            .toggle("c").toggle("a").toggle("b")
            .caption("a", "Pintu masuk")
        assertEquals(listOf("c", "a", "b"), draft.photos.map { it.photoId })
        val moved = draft.move("a", -1)
        assertEquals(
            listOf(GallerySelection("a", "Pintu masuk"), GallerySelection("c"), GallerySelection("b")),
            moved.photos,
        )
        assertEquals(draft, moved.move("a", 1))
        assertEquals(moved, moved.move("a", -1))
        assertEquals(moved, moved.move("b", 1))
        assertEquals(moved, moved.move("not-present", 1))
    }

    @Test fun captionsAreLocalAndRemovedUsesDoNotReappear() {
        val original = BetaPhotoDraft().toggle("a").toggle("b")
        val reportA = original.caption("a", "Pagi")
        val reportB = original.caption("a", "Sore").copy(editing = true)
        val edited = reportB.toggle("a")
        assertEquals("Pagi", reportA.photos.first().caption)
        assertNull(original.photos.first().caption)
        assertEquals(listOf(GallerySelection("b")), edited.photos)
        assertFalse(edited.toggle("b").editing)
        assertEquals(listOf(GallerySelection("b"), GallerySelection("a")), edited.toggle("a").photos)
    }

    @Test fun savedSelectionPreservesOrderTitleAndExactCaptionsWithoutBitmapOrDelimiterParsing() {
        val draft = BetaPhotoDraft(title = "Judul | 1", editing = true)
            .toggle("b").toggle("a").toggle("c").caption("a", "1|2\nPintu: 🍃")
        assertEquals(draft, BetaPhotoDraft.restore(draft.savedFields()))
        assertNull(BetaPhotoDraft.restore(listOf("Judul", "true", "truncated")))
        assertNull(BetaPhotoDraft.restore(listOf("Judul", "true", "a", "one", "a", "two")))
    }

    @Test fun disappearedPhotoBlocksTheWholeRequestInsteadOfDroppingOnePage() {
        val draft = BetaPhotoDraft(title = "Dokumentasi").toggle("c").toggle("a")
        assertTrue(draft.ready(available))
        assertFalse(draft.ready(setOf("a")))
        assertEquals(1, draft.missingCount(setOf("a")))
        assertEquals(2, draft.photos.size)
        assertTrue(draft.toggle("c").ready(setOf("a")))
    }

    @Test fun validationRejectsEmptyOrOversizeInputWithoutTruncating() {
        val draft = BetaPhotoDraft(title = " ").toggle("b")
        assertFalse(draft.ready(available))
        assertFalse(BetaPhotoDraft(title = "Lokasi").ready(available))
        val valid = draft.copy(title = "x".repeat(80)).caption("b", "z".repeat(240))
        assertTrue(valid.ready(available))
        assertFalse(valid.copy(title = valid.title + "x").ready(available))
        val oversized = valid.caption("b", "z".repeat(241))
        assertFalse(oversized.ready(available))
        assertEquals(241, oversized.photos.single().caption?.length)
    }

    @Test fun chosenDesignSurvivesRecreationButCannotInjectBrandDataOrKeepPairsAcrossFamilies() {
        val options = ReportDesignCatalog.apply(
            AutoLaporSnapshot(company = "Contoh"), ReportDesignCatalog.forFamily(PAIR_FORMAT).first(), ReportGrid.PAIR_3,
        )
        val draft = BetaPhotoDraft(title = "Proyek", editing = true).toggle("a").toggle("b")
            .withDesign(options).copy(pairsConfirmed = true)
        val restored = requireNotNull(BetaPhotoDraft.restore(draft.savedFields()))
        assertEquals(draft, restored)
        assertEquals(options.copy(company = ""), restored.designOptions())
        assertTrue(restored.withDesign(options).pairsConfirmed)
        assertFalse(restored.withDesign(BetaPhotoDraft().designOptions()).pairsConfirmed)
        assertNull(BetaPhotoDraft.restore(draft.savedFields().toMutableList().apply { this[4] = "SIX" }))
    }

    @Test fun v1AndV2DraftsStillRestoreWithoutSilentlyConfirmingMissingPairs() {
        val v1 = requireNotNull(BetaPhotoDraft.restore(listOf("FL:gallery-v3", "true", "a", "caption")))
        assertEquals("FL:gallery-v3", v1.title)
        val v2 = requireNotNull(BetaPhotoDraft.restore(
            listOf("FL:gallery-v2", "COMPARISON", "true", "Lama", "true", "a", "caption", "BEFORE"),
        ))
        assertEquals(GalleryFamily.COMPARISON, v2.family)
        assertEquals("caption", v2.photos.single().caption)
        assertFalse(v2.pairsConfirmed)
    }
}
