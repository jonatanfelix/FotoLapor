package com.fotolapor.poc.layout

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.fotolapor.poc.docx.CanvasFontFamily
import com.fotolapor.poc.docx.CanvasTypography
import java.util.concurrent.ConcurrentHashMap

/**
 * Shared drawing styles keep the Compose page preview and Android PdfDocument visually aligned.
 *
 * Role defaults come from [DocumentDesignTokens]; free-form text can override its typography.
 */
internal object LayoutCanvasStyles {
    private val textPaintCache = ConcurrentHashMap<Pair<DocumentDesignTokens, LayoutTextStyle>, Paint>()

    fun textPaint(style: LayoutTextStyle, tokens: DocumentDesignTokens): Paint {
        // R01: the cache key is the complete immutable token identity, not just the
        // schema version — palettes sharing version 2 must not leak each other's colors.
        // Callers receive a copy so concurrent preview/export renders cannot mutate
        // one another's paint.
        val cached = textPaintCache.getOrPut(tokens to style) {
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = tokens.color(style)
                textSize = tokens.size(style)
                if (style == LayoutTextStyle.SECTION) letterSpacing = tokens.sectionTracking
                typeface = Typeface.create(
                    "sans-serif",
                    typefaceStyle(defaultBold(style), defaultItalic(style, tokens)),
                )
            }
        }
        return Paint(cached)
    }

    fun textPaint(style: LayoutTextStyle): Paint = textPaint(style, DocumentDesignTokens.V1)

    fun defaultBold(style: LayoutTextStyle): Boolean =
        style == LayoutTextStyle.TITLE || style == LayoutTextStyle.SECTION || style == LayoutTextStyle.TABLE_HEADER

    fun defaultItalic(style: LayoutTextStyle, tokens: DocumentDesignTokens): Boolean =
        style == LayoutTextStyle.CAPTION && tokens.captionItalic

    private fun typefaceStyle(bold: Boolean, italic: Boolean): Int =
        (if (bold) Typeface.BOLD else Typeface.NORMAL) or (if (italic) Typeface.ITALIC else Typeface.NORMAL)

    fun canvasTextPaint(element: LayoutElement.Text, tokens: DocumentDesignTokens): Paint {
        val rolePaint = textPaint(element.style, tokens)
        val typography = element.canvasTypography ?: return rolePaint
        if (typography == CanvasTypography.DEFAULT) return rolePaint
        return Paint(rolePaint).apply {
            textSize = typography.fontSizePt ?: textSize
            val family = when (typography.fontFamily) {
                CanvasFontFamily.SANS_SERIF -> "sans-serif"
                CanvasFontFamily.SERIF -> "serif"
                CanvasFontFamily.MONOSPACE -> "monospace"
            }
            typeface = Typeface.create(
                family,
                typefaceStyle(
                    typography.bold ?: defaultBold(element.style),
                    typography.italic ?: defaultItalic(element.style, tokens),
                ),
            )
            isUnderlineText = typography.underline
        }
    }

    fun drawText(canvas: Canvas, element: LayoutElement.Text, tokens: DocumentDesignTokens) {
        if (element.canvasTypography != null) {
            drawCanvasText(canvas, element, tokens, canvasTextPaint(element, tokens))
        } else {
            val paint = textPaint(element.style, tokens)
            val text = element.text
            if (tokens.version == 3) {
                // Reflow uses conservative line budgets in page points. A wide glyph run
                // still must not intrude into another card or the cover illustration.
                element.ink?.let { paint.color = it }
                val available = element.bounds.right - element.bounds.left
                val measured = paint.measureText(text)
                if (measured > available && available > 0f) paint.textScaleX = available / measured
            }
            val x = alignedTextX(element, paint, text, 0, text.length)
            canvas.drawText(text, x, element.bounds.bottom - 4f, paint)
            drawTextDecoration(canvas, element.style, element.bounds, tokens)
        }
    }

    /** Canvas text uses physical page points, honors explicit line breaks and stays in its frame. */
    fun drawCanvasText(canvas: Canvas, element: LayoutElement.Text, tokens: DocumentDesignTokens, paint: Paint) {
        val bounds = element.bounds
        val text = element.text
        val saveCount = canvas.save()
        try {
            canvas.clipRect(bounds.left, bounds.top, bounds.right, bounds.bottom)
            val spacing = paint.fontSpacing
            val lineBreaks = text.count { it == '\n' }
            var baseline = maxOf(
                bounds.top - paint.ascent(),
                bounds.bottom - bottomInset(paint) - lineBreaks * spacing,
            )
            forEachTextLine(text) { start, end ->
                if (start < end) {
                    val x = alignedTextX(element, paint, text, start, end)
                    canvas.drawText(text, start, end, x, baseline, paint)
                }
                baseline += spacing
            }
            drawTextDecoration(canvas, element.style, bounds, tokens)
        } finally {
            canvas.restoreToCount(saveCount)
        }
    }

    fun fitsCanvasText(element: LayoutElement.Text, tokens: DocumentDesignTokens): Boolean {
        val paint = canvasTextPaint(element, tokens)
        val bounds = element.bounds
        val width = bounds.right - bounds.left
        var height = bottomInset(paint) - paint.ascent()
        forEachTextLine(element.text) { start, end ->
            if (paint.measureText(element.text, start, end) > width) return false
            if (start != 0) height += paint.fontSpacing
        }
        return height <= bounds.bottom - bounds.top
    }

    private fun bottomInset(paint: Paint): Float = maxOf(4f, paint.descent())

    private fun alignedTextX(element: LayoutElement.Text, paint: Paint, text: String, start: Int, end: Int): Float =
        when (element.align) {
            LayoutAlign.LEFT -> element.bounds.left
            LayoutAlign.CENTER -> (element.bounds.left + element.bounds.right - paint.measureText(text, start, end)) / 2f
            LayoutAlign.RIGHT -> element.bounds.right - paint.measureText(text, start, end)
        }

    private inline fun forEachTextLine(text: String, draw: (start: Int, end: Int) -> Unit) {
        var start = 0
        while (true) {
            val end = text.indexOf('\n', start)
            if (end < 0) {
                draw(start, text.length)
                return
            }
            draw(start, end)
            start = end + 1
        }
    }

    /** Section headings get a hairline rule so long reports read as distinct blocks in preview and PDF. */
    fun drawTextDecoration(
        canvas: Canvas,
        style: LayoutTextStyle,
        bounds: LayoutRect,
        tokens: DocumentDesignTokens = DocumentDesignTokens.V1,
    ) {
        if (style != LayoutTextStyle.SECTION || tokens.sectionRuleStroke <= 0f) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tokens.sectionRule
            this.style = Paint.Style.STROKE
            strokeWidth = tokens.sectionRuleStroke
        }
        val y = bounds.bottom - tokens.sectionRuleStroke
        canvas.drawLine(bounds.left, y, bounds.right, y, paint)
    }

    /** Photos are framed so gallery rows read as document cards rather than loose images. */
    fun drawPhotoDecoration(
        canvas: Canvas,
        bounds: LayoutRect,
        tokens: DocumentDesignTokens = DocumentDesignTokens.V1,
    ) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tokens.photoFrame
            style = Paint.Style.STROKE
            strokeWidth = tokens.photoFrameStroke
        }
        val inset = tokens.photoFrameStroke / 2f
        val rect = RectF(
            bounds.left + inset,
            bounds.top + inset,
            bounds.right - inset,
            bounds.bottom - inset,
        )
        canvas.drawRect(rect, paint)
    }

    fun drawTableCell(
        canvas: Canvas,
        cell: LayoutElement.TableCell,
        tokens: DocumentDesignTokens = DocumentDesignTokens.V1,
    ) {
        val bounds = cell.bounds
        val rect = RectF(bounds.left, bounds.top, bounds.right, bounds.bottom)
        if (cell.isHeader) {
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = cell.headerFillColor ?: tokens.tableHeaderFill
                style = Paint.Style.FILL
            }
            canvas.drawRect(rect, fill)
        }
        if (!cell.showBorder) return
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = tokens.cellBorder
            style = Paint.Style.STROKE
            strokeWidth = tokens.cellBorderStroke
        }
        canvas.drawRect(rect, border)
    }

    fun drawBox(canvas: Canvas, box: LayoutElement.Box, tokens: DocumentDesignTokens) {
        val bounds = box.bounds
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        if (box.fillColor != 0) {
            paint.color = box.fillColor
            if (box.cornerRadius > 0f) {
                canvas.drawRoundRect(bounds.left, bounds.top, bounds.right, bounds.bottom, box.cornerRadius, box.cornerRadius, paint)
            } else {
                canvas.drawRect(bounds.left, bounds.top, bounds.right, bounds.bottom, paint)
            }
        }
        box.strokeColor?.let { color ->
            paint.color = color
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = tokens.cellBorderStroke
            val inset = paint.strokeWidth / 2f
            canvas.drawRect(bounds.left + inset, bounds.top + inset, bounds.right - inset, bounds.bottom - inset, paint)
        }
    }

    /** Page furniture: a soft band behind the running header plus its hairline rule. */
    fun drawDecoration(canvas: Canvas, element: LayoutElement.Decoration, tokens: DocumentDesignTokens) {
        val rect = RectF(
            element.bounds.left,
            element.bounds.top,
            element.bounds.right,
            element.bounds.bottom,
        )
        when (element.kind) {
            DecorationKind.HEADER_BAND -> {
                if (tokens.headerBandFill == 0) return
                val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = tokens.headerBandFill
                    style = Paint.Style.FILL
                }
                canvas.drawRect(rect, fill)
            }
            DecorationKind.HEADER_RULE -> {
                if (tokens.headerRuleStroke <= 0f) return
                val rule = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = tokens.headerRule
                    style = Paint.Style.STROKE
                    strokeWidth = tokens.headerRuleStroke
                }
                val y = rect.bottom - tokens.headerRuleStroke / 2f
                canvas.drawLine(rect.left, y, rect.right, y, rule)
            }
        }
    }
}
