package com.fotolapor.poc.watermark

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import com.fotolapor.poc.layout.LayoutRect
import kotlin.math.min

/** One photo-relative compositor for CameraX overlay, designer, private JPEG,
 * old-proof redactions, gallery and PDF. The legacy painter stays byte-compatible. */
internal object ProfessionalStampRenderer {
    private val clock = Regex("""\d{2}:\d{2}(?: [AP]M)?""")
    private val date = Regex("""\d{4}-\d{2}-\d{2}|\d{2}/\d{2}/\d{4}|\d{2} \S+ \d{4}""")
    private val coords = Regex("""[+-]?\d{1,3}\.\d{5}, [+-]?\d{1,3}\.\d{5}""")

    fun draw(canvas: Canvas, bounds: LayoutRect, lines: List<String>, style: PhotoWatermarkStyle) {
        val w = bounds.right - bounds.left
        val h = bounds.bottom - bounds.top
        if (w < 1f || h < 1f) return
        val d = min(w, h)
        val outer = d * style.margin / 100f
        val panel = style.design == StampDesign.PANEL
        val company = style.design == StampDesign.COMPANY
        val field = style.design == StampDesign.FIELD
        val base = (if (panel) .033f else if (company) .040f else .038f) * d * style.textScale / 100f
        val pad = base * style.padding / 100f
        val rail = if (field) base * .13f else 0f
        val brand = style.logoPngBase64?.let(StampLogo::decode)
        val logoMax = d * style.logoSize / 100f
        val logoScale = if (brand == null) 0f else logoMax / maxOf(brand.width, brand.height)
        val logoW = (brand?.width ?: 0) * logoScale
        val logoH = (brand?.height ?: 0) * logoScale
        val gap = if (brand == null || lines.isEmpty()) 0f else d * style.logoGap / 100f
        val maxWidth = min(w - 2 * outer, if (panel) w * .94f else w * .89f)
        val maxTextWidth = maxWidth - 2f * pad - logoW - gap - rail
        if (maxTextWidth <= 0f) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            color = opaque(style.textRgb)
            alpha = 255 * style.opacityPercent / 100
            typeface = Typeface.create(style.font.family, if (style.bold) Typeface.BOLD else Typeface.NORMAL)
            textSize = base
        }
        val headline = Paint(paint).apply {
            textSize = base * when {
                company -> 1.26f
                panel -> 1.13f
                else -> 1f
            }
        }
        val header = mutableListOf<String>()
        for (raw in lines) {
            val line = if (coords.matches(raw)) "GPS  $raw" else raw
            if (clock.matches(line) && header.lastOrNull()?.let(date::matches) == true) {
                header[header.lastIndex] = header.last() + "  ·  " + line
            } else if (line.isNotBlank()) header += line
        }
        val space = base * style.spacing / 100f
        val lineH = paint.descent() - paint.ascent() + space
        val firstH = headline.descent() - headline.ascent()
        val extra = if (panel && header.size > 1) base * .58f else 0f
        val maxH = min(h - outer * 2, h * if (panel) .53f else .45f) - pad * 2
        val allowed = (1 + ((maxH - firstH - extra) / lineH).toInt()).coerceIn(1, 12)
        val displayed = ArrayList<String>()
        for (entry in header) {
            var remaining = entry
            while (remaining.isNotBlank() && displayed.size <= allowed) {
                val brush = if (displayed.isEmpty()) headline else paint
                var length = brush.breakText(remaining, true, maxTextWidth, null)
                if (length <= 0) break
                if (length < remaining.length) {
                    val boundary = remaining.lastIndexOf(' ', length)
                    if (boundary > 0) length = boundary
                    else if (remaining[length - 1].isHighSurrogate()) length--
                }
                if (length == 0) break
                displayed += remaining.take(length).trimEnd()
                remaining = remaining.drop(length).trimStart()
            }
            if (displayed.size > allowed) break
        }
        if (displayed.size > allowed) {
            displayed.removeAt(displayed.lastIndex)
            val last = displayed.last()
            val brush = if (displayed.size == 1) headline else paint
            var n = brush.breakText(last, true, (maxTextWidth - brush.measureText("…")).coerceAtLeast(0f), null)
            if (n > 0 && last[n - 1].isHighSurrogate()) n--
            displayed[displayed.lastIndex] = last.take(n).trimEnd() + "…"
        }
        if (displayed.isEmpty() && brand == null) return
        val measured = displayed.mapIndexed { index, value ->
            (if (index == 0) headline else paint).measureText(value)
        }.maxOrNull() ?: 0f
        val textH = if (displayed.isEmpty()) 0f else firstH + (displayed.size - 1) * lineH + extra
        val totalW = min(maxWidth, maxOf(if (panel) maxWidth * .72f else 0f, measured + 2 * pad + logoW + gap + rail))
        val totalH = maxOf(logoH, textH) + pad * 2
        val left = when {
            style.center != StampCenter.NONE -> bounds.left + (w - totalW) / 2
            style.corner.isRight -> bounds.right - outer - totalW
            else -> bounds.left + outer
        }
        val top = when {
            style.center == StampCenter.MIDDLE -> bounds.top + (h - totalH) / 2
            style.center == StampCenter.TOP || style.center == StampCenter.NONE && style.corner.isTop -> bounds.top + outer
            else -> bounds.bottom - outer - totalH
        }
        val panelRect = RectF(left, top, left + totalW, top + totalH)
        val radius = min(pad * .9f, base * .48f)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = opaque(style.panelRgb)
            alpha = 255 * style.backgroundOpacity / 100
        }
        val decoration = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (field && style.panelRgb != 0xffffff) 0xff8ee5bf.toInt() else opaque(style.textRgb)
            alpha = 210 * style.opacityPercent / 100
        }
        val saved = canvas.save()
        try {
            canvas.clipRect(bounds.left, bounds.top, bounds.right, bounds.bottom)
            canvas.drawRoundRect(panelRect, radius, radius, bg)
            if (field) {
                canvas.drawRoundRect(left + pad * .42f, top + pad, left + pad * .42f + rail,
                    top + totalH - pad, rail / 2, rail / 2, decoration)
            }
            if (brand != null) {
                val logoLeft = if (style.logoRight) left + totalW - pad - logoW else left + pad + rail
                val logoTop = top + (totalH - logoH) / 2
                canvas.drawBitmap(brand, null, RectF(logoLeft, logoTop, logoLeft + logoW, logoTop + logoH),
                    Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                        alpha = 255 * style.logoOpacity / 100
                    })
            }
            val txLeft = left + pad + rail + if (style.logoRight) 0f else logoW + gap
            val txRight = left + totalW - pad - if (style.logoRight) logoW + gap else 0f
            val firstTop = top + (totalH - textH) / 2f
            if (extra > 0 && displayed.size > 1) {
                val y = firstTop + firstH + extra / 2
                decoration.alpha = decoration.alpha / 2
                canvas.drawRect(txLeft, y, txRight, y + base * .045f, decoration)
            }
            displayed.forEachIndexed { index, text ->
                val pen = if (index == 0) headline else paint
                val y = if (index == 0) firstTop - pen.ascent()
                    else firstTop + firstH + extra + space + (index - 1) * lineH - pen.ascent()
                val x = when (style.alignment) {
                    StampAlignment.LEFT -> txLeft
                    StampAlignment.RIGHT -> txRight - pen.measureText(text)
                    StampAlignment.CENTER -> (txLeft + txRight - pen.measureText(text)) * .5f
                }
                if (style.backgroundOpacity < 65) {
                    val stroke = Paint(pen).apply {
                        color = if (Color.green(opaque(style.textRgb)) < 110) Color.WHITE else Color.BLACK
                        alpha = 190 * style.opacityPercent / 100
                        this.style = Paint.Style.STROKE
                        strokeWidth = base * .105f
                        strokeJoin = Paint.Join.ROUND
                    }
                    canvas.drawText(text, x, y, stroke)
                }
                canvas.drawText(text, x, y, pen)
            }
        } finally {
            canvas.restoreToCount(saved)
        }
    }

    private fun opaque(rgb: Int): Int = rgb or 0xff000000.toInt()
}
