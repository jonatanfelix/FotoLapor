package com.fotolapor.poc.report

/** All transforms are relative to fit-to-page and the centre of the visible desk, in pixels. */
internal data class DocumentViewport(val zoom: Float = 1f, val x: Float = 0f, val y: Float = 0f) {
    fun change(
        width: Float, height: Float, aspect: Float, factor: Float,
        focusX: Float = 0f, focusY: Float = 0f, panX: Float = 0f, panY: Float = 0f,
    ): DocumentViewport {
        if (width <= 0 || height <= 0 || aspect <= 0 || !factor.isFinite()) return this
        val next = (zoom * factor).coerceIn(1f, 4f)
        if (next == 1f) return DocumentViewport()
        val ratio = next / zoom
        val paperWidth = minOf(width, height * aspect) * next
        val maxX = ((paperWidth - width) / 2).coerceAtLeast(0f)
        val maxY = ((paperWidth / aspect - height) / 2).coerceAtLeast(0f)
        return DocumentViewport(
            next,
            if (maxX == 0f) 0f else ((x - focusX) * ratio + focusX + panX).coerceIn(-maxX, maxX),
            if (maxY == 0f) 0f else ((y - focusY) * ratio + focusY + panY).coerceIn(-maxY, maxY),
        )
    }
}
