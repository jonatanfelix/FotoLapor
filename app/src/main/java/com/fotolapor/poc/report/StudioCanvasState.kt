package com.fotolapor.poc.report

import com.fotolapor.poc.docx.CanvasElement
import com.fotolapor.poc.docx.CanvasElementKind
import com.fotolapor.poc.docx.CanvasGeometry

internal data class StudioSnapshot(val elements: List<CanvasElement>, val selectedId: String?)

/** Bounded per-dialog history. Gestures commit once, typing coalesces within the selected field. */
internal class StudioCanvasHistory {
    private val past = ArrayDeque<StudioSnapshot>()
    private val future = ArrayDeque<StudioSnapshot>()
    private var typingId: String? = null
    val canUndo get() = past.isNotEmpty()
    val canRedo get() = future.isNotEmpty()

    fun rememberEdit(elements: List<CanvasElement>, selectedId: String?, typing: Boolean) {
        if (!typing || typingId == null || typingId != selectedId) {
            if (past.size >= 40) past.removeFirst()
            past.addLast(StudioSnapshot(elements, selectedId))
        }
        typingId = if (typing) selectedId else null
        future.clear()
    }

    fun restore(undo: Boolean, elements: List<CanvasElement>, selectedId: String?): StudioSnapshot? {
        val source = if (undo) past else future
        val destination = if (undo) future else past
        val result = source.removeLastOrNull() ?: return null
        destination.addLast(StudioSnapshot(elements, selectedId))
        typingId = null
        return result
    }
}

internal fun CanvasElement.insideStudioPage(
    pageWidth: Float,
    pageHeight: Float,
    x: Float = leftPt,
    y: Float = topPt,
    width: Float = widthPt,
    height: Float = heightPt,
): CanvasElement {
    val maxY = if (kind == CanvasElementKind.BOX) pageHeight else CanvasGeometry.footerTop(pageHeight)
    val w = width.coerceIn(if (kind == CanvasElementKind.PHOTO) 60f else 24f, pageWidth)
    val h = height.coerceIn(if (kind == CanvasElementKind.PHOTO) 60f else 16f, maxY)
    return copy(
        leftPt = x.coerceIn(0f, pageWidth - w),
        topPt = y.coerceIn(0f, maxY - h),
        widthPt = w,
        heightPt = h,
    )
}

/** Don't stack duplicate frames invisibly; use the first free cell, then an offset for crowded pages. */
internal fun CanvasElement.nextStudioPosition(
    elements: List<CanvasElement>, pageWidth: Float, pageHeight: Float,
): CanvasElement {
    val frame = insideStudioPage(pageWidth, pageHeight)
    fun available(candidate: CanvasElement) = elements.none {
        it.leftPt < candidate.rightPt && it.rightPt > candidate.leftPt &&
            it.topPt < candidate.bottomPt && it.bottomPt > candidate.topPt
    }
    if (available(frame)) return frame
    for (y in 40..(CanvasGeometry.footerTop(pageHeight) - frame.heightPt).toInt() step 16) {
        for (x in 40..(pageWidth - frame.widthPt).toInt() step 16) {
            val candidate = frame.copy(leftPt = x.toFloat(), topPt = y.toFloat())
            if (available(candidate)) return candidate
        }
    }
    return frame.insideStudioPage(pageWidth, pageHeight, frame.leftPt + 16f, frame.topPt + 16f)
}
