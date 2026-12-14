package com.fotolapor.poc.watermark

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import com.fotolapor.poc.layout.LayoutRect

/** Draws a non-destructive metadata overlay on the rendered photo bounds. */
internal object PhotoWatermarkRenderer {
    private const val MAX_LINES = 3
    private const val TEXT_SCALE = 0.052f
    private val typeface = Typeface.create("sans-serif", Typeface.BOLD)
    private const val ELLIPSIS = "…"
    private const val SEPARATOR = " · "

    fun draw(
        canvas: Canvas,
        bounds: LayoutRect,
        lines: List<String>,
        style: PhotoWatermarkStyle = PhotoWatermarkStyle.DEFAULT,
    ) {
        // Only explicit catalog snapshots use this layout. In particular, do not add
        // a stamp or restyle existing sealed, pending or GPS-redacted evidence.
        if (style.catalogLayout || style.evidenceCode != null) {
            StampComposition.draw(canvas, bounds, lines, style)
            return
        }
        if (style.design != StampDesign.LEGACY) {
            if (lines.isNotEmpty() || style.logoPngBase64 != null) {
                ProfessionalStampRenderer.draw(canvas, bounds, lines, style)
            }
            return
        }
        if (lines.isEmpty()) return
        val width = bounds.right - bounds.left
        val height = bounds.bottom - bounds.top
        if (width <= 0f || height <= 0f) return

        // Use photo-relative units so a full-resolution derivative and a PDF
        // thumbnail get the same visual treatment, regardless of raster size.
        val size = minOf(width * TEXT_SCALE, height * 0.09f)
        val inset = size * 0.55f
        val maxTextWidth = width * 0.88f - 2f * inset
        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            alpha = 255 * style.opacityPercent / 100
            textSize = size
            typeface = PhotoWatermarkRenderer.typeface
        }
        val ascent = textPaint.ascent()
        val lineHeight = textPaint.descent() - ascent
        val visibleLineCount = ((height * 0.32f - inset) / lineHeight)
            .toInt().coerceIn(1, MAX_LINES)
        val displayLines = wrap(lines.joinToString(SEPARATOR), textPaint, maxTextWidth, visibleLineCount)
        if (displayLines.isEmpty()) return
        val x = if (style.corner.isRight) bounds.right - inset else bounds.left + inset
        val top = if (style.corner.isTop) bounds.top + inset
            else bounds.bottom - inset - displayLines.size * lineHeight
        textPaint.textAlign = if (style.corner.isRight) Paint.Align.RIGHT else Paint.Align.LEFT
        val outline = Paint(textPaint).apply {
            color = Color.BLACK
            alpha = 110 * style.opacityPercent / 100
            this.style = Paint.Style.STROKE
            strokeWidth = size * 0.065f
            strokeJoin = Paint.Join.ROUND
        }
        val saveCount = canvas.save()
        try {
            canvas.clipRect(bounds.left, bounds.top, bounds.right, bounds.bottom)
            displayLines.forEachIndexed { index, text ->
                val baseline = top - ascent + index * lineHeight
                canvas.drawText(text, x, baseline, outline)
                canvas.drawText(text, x, baseline, textPaint)
            }
        } finally {
            canvas.restoreToCount(saveCount)
        }
    }

    private fun wrap(text: String, paint: Paint, maxWidth: Float, maxLines: Int): List<String> {
        val result = ArrayList<String>(maxLines)
        var start = 0
        while (start < text.length && result.size < maxLines) {
            val count = paint.breakText(text, start, text.length, true, maxWidth, null)
            if (count <= 0) break
            val limit = start + count
            // Prefer breaking between metadata fields, not inside a name or date.
            val separator = if (limit < text.length) text.lastIndexOf(SEPARATOR, limit) else -1
            val space = if (separator <= start && limit < text.length) text.lastIndexOf(' ', limit - 1) else -1
            val end = when {
                separator > start -> separator
                space > start -> space
                else -> limit
            }
            var line = text.substring(start, end).trimEnd()
            start = if (separator > start) separator + SEPARATOR.length else end
            while (start < text.length && text[start].isWhitespace()) start++
            if (result.size == maxLines - 1 && start < text.length) {
                line = fitWithEllipsis(line, paint, maxWidth)
            }
            result += line
        }
        if (result.isEmpty() && text.isNotEmpty() && paint.measureText(ELLIPSIS) <= maxWidth) {
            result += ELLIPSIS
        }
        return result
    }

    private fun fitWithEllipsis(value: String, paint: Paint, maxWidth: Float): String {
        val candidate = value + ELLIPSIS
        if (paint.measureText(candidate) <= maxWidth) return candidate
        val widthWithoutEllipsis = (maxWidth - paint.measureText(ELLIPSIS)).coerceAtLeast(0f)
        val count = paint.breakText(value, true, widthWithoutEllipsis, null)
        return if (count <= 0) ELLIPSIS else value.substring(0, count).trimEnd() + ELLIPSIS
    }
}
