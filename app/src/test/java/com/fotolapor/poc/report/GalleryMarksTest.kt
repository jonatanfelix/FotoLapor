package com.fotolapor.poc.report

import org.junit.Assert.*
import org.junit.Test

class GalleryMarksTest {
    @Test fun undoRedoAndRecreateDoNotLoseTextOrPosition() {
        val marks = MarkTool.entries.map { tool ->
            GalleryMark(tool, MarkInk.CYAN, .25f, .33f, .90f, .80f, "Panel A | 10%")
        }
        val full = marks.fold(MarkHistory()) { history, mark -> history.append(mark) }
        assertEquals(marks, full.visible)
        val part = full.undo().undo()
        assertEquals(marks.take(2), part.visible)
        val restored = requireNotNull(MarkHistory.restore(part.save()))
        assertEquals(part, restored)
        assertEquals(full, restored.redo().redo().redo())
        assertEquals(marks.take(2) + marks.last(), restored.append(marks.last()).redo().visible)
        assertEquals(0, MarkHistory().undo().cursor)
    }

    @Test fun invalidGeometryAndBrokenStateFailClosed() {
        val arrow = GalleryMark(MarkTool.ARROW, MarkInk.YELLOW, .3f, .4f)
        assertFalse(arrow.valid)
        assertEquals(MarkHistory(), MarkHistory().append(arrow))
        assertNull(MarkHistory.restore(listOf("99")))
        assertNull(MarkHistory.restore(listOf("1", "arrow", "red")))
        assertThrows(IllegalArgumentException::class.java) { arrow.copy(x2 = Float.NaN) }
        assertThrows(IllegalArgumentException::class.java) { arrow.copy(y1 = -0.01f) }
        assertThrows(IllegalArgumentException::class.java) { arrow.copy(label = "a".repeat(49)) }
        assertFalse(arrow.copy(tool = MarkTool.LABEL, label = " ").valid)
    }
}
