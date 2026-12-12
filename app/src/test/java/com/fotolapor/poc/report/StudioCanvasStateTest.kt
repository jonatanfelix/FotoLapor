package com.fotolapor.poc.report

import com.fotolapor.poc.docx.CanvasElement
import com.fotolapor.poc.docx.CanvasElementKind
import com.fotolapor.poc.docx.CanvasGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StudioCanvasStateTest {
    private val photo = CanvasElement("foto", CanvasElementKind.PHOTO, 48f, 128f, 224f, 168f)

    @Test fun draggingBeyondEdgesDoesNotConstructInvalidCoordinates() {
        val offscreen = photo.insideStudioPage(595f, 842f, -600f, -456f)
        assertEquals(0f, offscreen.leftPt)
        assertEquals(0f, offscreen.topPt)
        val lowerRight = photo.insideStudioPage(595f, 842f, 999f, 999f)
        assertFalse(CanvasGeometry.exceedsPage(lowerRight, 595f, 842f))
        assertFalse(CanvasGeometry.crossesFooter(lowerRight, 842f))
        assertEquals(818f, lowerRight.bottomPt)
    }

    @Test fun photoResizeRespectsMinimumAndFooterForBothOrientations() {
        listOf(595f to 842f, 842f to 595f).forEach { (w, h) ->
            val tiny = photo.insideStudioPage(w, h, width = -10f, height = 0f)
            assertEquals(60f, tiny.widthPt)
            assertEquals(60f, tiny.heightPt)
            val full = photo.insideStudioPage(w, h, width = 1500f, height = 1500f)
            assertFalse(CanvasGeometry.crossesFooter(full, h))
            assertFalse(CanvasGeometry.exceedsPage(full, w, h))
        }
    }

    @Test fun duplicateIsPlacedInFreeSpaceAndRetainsPhotoBinding() {
        val original = photo.copy(photoCategoryId = "BEFORE")
        val next = original.copy(id = "copy").nextStudioPosition(listOf(original), 595f, 842f)
        assertTrue(next.leftPt >= original.rightPt || next.topPt >= original.bottomPt)
        assertEquals("BEFORE", next.photoCategoryId)
        assertEquals("copy", next.id)
    }

    @Test fun typingIsOneUndoStepAndNewChangesResetRedo() {
        val history = StudioCanvasHistory()
        val a = CanvasElement("a", CanvasElementKind.TEXT, 10f, 10f, 300f, 50f)
        val b = a.copy(text = "te")
        val c = a.copy(text = "tes")
        history.rememberEdit(listOf(a), "a", true)
        history.rememberEdit(listOf(b), "a", true)
        val first = requireNotNull(history.restore(true, listOf(c), "a"))
        assertEquals(listOf(a), first.elements)
        assertEquals("a", first.selectedId)
        assertTrue(history.canRedo)
        assertFalse(history.canUndo)
        assertEquals(listOf(c), history.restore(false, first.elements, "a")?.elements)
        history.restore(true, listOf(c), "a")
        history.rememberEdit(listOf(a), "a", false)
        assertFalse(history.canRedo)
    }
}
