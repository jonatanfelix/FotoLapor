package com.fotolapor.poc.watermark

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import com.fotolapor.poc.layout.LayoutRect
import kotlin.math.min

/**
 * All designs use the same measured rows, anchors, logo and proof footer. Work in
 * units of 1/1000 of the short edge; a thumbnail, shutter and full-size JPEG then
 * use identical line breaks. Draw into the photo bounds, never the containing UI.
 */
internal object StampComposition {
    private val clock = Regex("""\d{2}:\d{2}(?: [AP]M)?""")
    private val date = Regex("""\d{4}-\d{2}-\d{2}|\d{2}/\d{2}/\d{4}|\d{2} \S+ \d{4}""")
    private val coords = Regex("""[+-]?\d{1,3}\.\d{5}, [+-]?\d{1,3}\.\d{5}""")

    fun draw(canvas: Canvas, bounds: LayoutRect, lines: List<String>, style: PhotoWatermarkStyle) {
        val width = bounds.right - bounds.left
        val height = bounds.bottom - bounds.top
        if (width < 1f || height < 1f) return
        val unit = min(width, height) / 1_000f
        val saved = canvas.save()
        try {
            canvas.clipRect(bounds.left, bounds.top, bounds.right, bounds.bottom)
            canvas.translate(bounds.left, bounds.top)
            canvas.scale(unit, unit)
            Plate(canvas, width / unit, height / unit, style).paint(lines)
        } finally {
            canvas.restoreToCount(saved)
        }
    }

    private data class Row(
        val text: String,
        val brush: TextPaint,
        val label: String? = null,
        val rule: Boolean = false,
    ) {
        val height get() = brush.descent() - brush.ascent()
        val width get() = brush.measureText(text)
    }

    private class Plate(
        private val canvas: Canvas,
        private val width: Float,
        private val height: Float,
        private val settings: PhotoWatermarkStyle,
    ) {
        private val design = settings.design
        // The revision is frozen with each capture, not inferred from the current app version.
        // Keep the original measurement and drawing defaults for old photos, including GPS redactions.
        private val refined = settings.catalogRevision >= 2
        private val base = 31f * settings.textScale / 100f
        private val pad = base * settings.padding / 100f
        private val gap = base * settings.spacing / 100f
        private val inset = 10f * settings.margin
        private val background = settings.panelRgb or Color.BLACK
        private val ink = settings.textRgb or Color.BLACK
        private val contrast = if (Color.luminance(ink) > .42f) Color.BLACK else Color.WHITE
        private val panel = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = background
            alpha = settings.backgroundOpacity * 255 / 100
        }
        private val accent = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ink
            alpha = settings.opacityPercent * 255 / 100
        }
        // Only the stock colorways opt in to a contrasting location/field marker. A manually
        // chosen ink or panel always wins, including a user's opacity selection.
        private val keyline = Paint(accent).apply {
            val inheritedAlpha = alpha
            color = when {
                design == StampDesign.FIELD && settings.panelRgb == 0x09281f && settings.textRgb == 0xffffff -> 0xff8ae2b6.toInt()
                design == StampDesign.COORDINATES && settings.panelRgb == 0x0d222f && settings.textRgb == 0xdff7fc -> 0xff86d8e1.toInt()
                design == StampDesign.LOCATION && settings.panelRgb == 0xf2f8eb && settings.textRgb == 0x10372e -> 0xff136948.toInt()
                else -> ink
            }
            alpha = inheritedAlpha
        }
        private val hairline = Paint(accent).apply {
            alpha = alpha / 2
            strokeWidth = 2f
            this.style = Paint.Style.STROKE
        }
        private val logo = settings.logoPngBase64?.let(StampLogo::decode)
        private val vertical = design == StampDesign.VERTICAL
        private val board = design == StampDesign.PANEL
        private val compact = design == StampDesign.STRIP
        private val technical = design == StampDesign.TECHNICAL
        private val ledger = design == StampDesign.EVIDENCE
        private val split = design == StampDesign.SPLIT
        private val twoPane = split && refined
        private val body = font(base)
        private val small = font(base * if (refined) .88f else .8f, supporting = refined)
        private val detail = if (refined) font(base, supporting = true) else body
        private val head = font(base * when (design) {
            StampDesign.CLOCK -> if (refined) 2.36f else 2.25f
            StampDesign.EDITORIAL -> if (refined) 1.76f else 1.68f
            StampDesign.FIELD, StampDesign.COMPANY, StampDesign.LOCATION -> if (refined) 1.39f else 1.32f
            StampDesign.CORNER, StampDesign.VERTICAL -> if (refined) 1.24f else 1.15f
            StampDesign.PANEL, StampDesign.INSPECTION -> if (refined) 1.27f else 1.2f
            StampDesign.SPLIT -> if (refined) 1.21f else 1.2f
            StampDesign.TECHNICAL, StampDesign.STRIP, StampDesign.LEGACY, StampDesign.MINIMAL -> 1f
            else -> 1.2f
        })
        private val proof = font(if (ledger) 25f else 21.5f, mono = true)
        private val tag = settings.evidenceCode?.let { "FotoLapor · Bukti $it" }

        private fun font(size: Float, mono: Boolean = false, supporting: Boolean = false) = TextPaint(
            Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG
        ).also { p ->
            p.textSize = size
            val family = when {
                mono -> "monospace"
                supporting && design == StampDesign.EDITORIAL && settings.font == StampFont.SERIF -> "sans-serif"
                else -> settings.font.family
            }
            p.typeface = Typeface.create(family,
                if ((settings.bold && !supporting) || mono) Typeface.BOLD else Typeface.NORMAL)
            if (refined && !mono) {
                // Fixed-width digits without forcing captions and names into a monospaced typeface.
                p.fontFeatureSettings = "tnum"
                if (supporting && design == StampDesign.EDITORIAL) p.letterSpacing = .04f
            }
            p.color = ink
            p.alpha = if (mono) 255 else settings.opacityPercent * 255 / 100
        }

        private fun aligned(room: Float): Float = when (settings.alignment) {
            StampAlignment.LEFT -> 0f
            StampAlignment.CENTER -> room / 2f
            StampAlignment.RIGHT -> room
        }

        private fun anchorX(w: Float) = when {
            settings.center != StampCenter.NONE -> (width - w) / 2f
            settings.corner.isRight -> width - inset - w
            else -> inset
        }

        private fun anchorY(h: Float) = when (settings.center) {
            StampCenter.TOP -> inset
            StampCenter.MIDDLE -> (height - h) / 2f
            StampCenter.BOTTOM -> height - inset - h
            StampCenter.NONE -> if (settings.corner.isTop) inset else height - inset - h
        }

        /** Draw an actual glyph contour for thin/transparent backgrounds. Shadows alone
         * disappear on bright walls and are not rendered consistently on older GPUs. */
        private fun write(text: String, x: Float, y: Float, p: TextPaint, inverse: Boolean = false) {
            val baseline = y - p.ascent()
            if (inverse) {
                canvas.drawText(text, x, baseline, Paint(p).apply { color = contrast })
                return
            }
            if (settings.backgroundOpacity < 75 || kotlin.math.abs(Color.luminance(ink) - Color.luminance(background)) < .34f) {
                val outline = Paint(p).apply {
                    color = contrast
                    alpha = p.alpha * 9 / 10
                    strokeJoin = Paint.Join.ROUND
                    strokeWidth = p.textSize * if (refined && settings.backgroundOpacity == 0) .16f else .115f
                    this.style = Paint.Style.STROKE
                }
                canvas.drawText(text, x, baseline + 1f, outline)
            }
            canvas.drawText(text, x, baseline, p)
        }

        private fun limit(text: String, brush: TextPaint, room: Float): String =
            TextUtils.ellipsize(text, brush, room.coerceAtLeast(1f), TextUtils.TruncateAt.END).toString()

        private fun normalize(input: List<String>): MutableList<String> {
            val lines = mutableListOf<String>()
            input.filter(String::isNotBlank).forEach { raw ->
                val value = when {
                    // Role, not spelling: a date-shaped business name is still an identity.
                    twoPane && settings.splitCompany && lines.isEmpty() -> raw
                    coords.matches(raw) -> if (design == StampDesign.COORDINATES) raw else "GPS: $raw"
                    design == StampDesign.LOCATION -> raw.removePrefix("Lokasi: ")
                    design == StampDesign.STAGE && lines.isEmpty() -> raw.removePrefix("Tahap: ")
                    else -> raw
                }
                if (clock.matches(value) && lines.lastOrNull()?.let(date::matches) == true &&
                    !vertical && design != StampDesign.CORNER &&
                    // With neither a name nor a left-hand logo, date and time *are* the two sides.
                    // Do not fuse them and leave a small, centred single line on a real camera.
                    (!twoPane || if (settings.splitCompany) lines.size > 1 else logo != null && !settings.logoRight)
                ) {
                    lines[lines.lastIndex] = lines.last() + "  ·  " + value
                } else lines += value
            }
            if (design == StampDesign.EDITORIAL) {
                val dated = lines.indexOfFirst { date.matches(it.substringBefore("  ·  ")) }
                if (dated > 0) lines.add(0, lines.removeAt(dated))
            }
            return lines
        }

        fun paint(raw: List<String>) {
            val content = normalize(raw)
            if (content.isEmpty() && logo == null && tag == null) return
            val maxWidth = min(width - 2 * inset, when {
                vertical -> 435f
                design == StampDesign.CORNER -> 490f
                ledger -> 645f
                compact || split -> width * .94f
                else -> min(width * .9f, 1150f)
            })
            val rail = if (design == StampDesign.FIELD) (if (refined) 8f else 10f) else 0f
            // Missing fields (especially after GPS withdrawal) must lose their semantic
            // cue as well. A date is not a measured coordinate or a work stage.
            val first = raw.firstOrNull().orEmpty()
            val bullet = design == StampDesign.STAGE && first.startsWith("Tahap: ")
            val side = bullet || (design == StampDesign.CLOCK && clock.matches(first))
            val icon = when (design) {
                StampDesign.LOCATION -> first.startsWith("Lokasi: ")
                StampDesign.COORDINATES -> coords.matches(first)
                StampDesign.INSPECTION -> true
                else -> false
            }
            val badge = if (icon && content.isNotEmpty()) base * 1.68f else 0f
            val logoScale = if (logo == null) 0f else min(10f * settings.logoSize, maxWidth * .36f) /
                maxOf(logo.width, logo.height)
            val logoW = (logo?.width ?: 0) * logoScale
            val logoH = (logo?.height ?: 0) * logoScale
            // An authorized company always occupies the left pane. Without one, either the
            // profile mark fills that role or the first of two real fields becomes the lead.
            // A lone metadata field stays on the right. Never invent a missing company or GPS.
            val leftLogo = logo != null && !settings.logoRight
            val leftText = twoPane && content.isNotEmpty() &&
                (settings.splitCompany || (!leftLogo && content.size > 1))
            val logoHasNeighbor = when {
                !twoPane -> content.isNotEmpty()
                leftLogo -> leftText
                else -> content.size > (if (leftText) 1 else 0)
            }
            val logoGap = if (logo != null && logoHasNeighbor) 10f * settings.logoGap else 0f
            val iconRoom = rail + badge
            val beside = if (vertical) 0f else logoW + logoGap
            val gutter = if (twoPane && (leftLogo || leftText)) 2 * pad + base else 0f
            val textMax = (maxWidth - 2 * pad - beside - iconRoom - gutter).coerceAtLeast(1f)
            val separate = if (twoPane) leftText else (side || split) && content.size >= 2 && textMax > 260f
            val leadPaint = if (split && !twoPane) body else head
            val leadRoom = textMax * when {
                twoPane && content.size == 1 -> 1f
                twoPane && !settings.splitCompany -> .53f
                split -> .43f
                else -> .51f
            }
            val lead = if (separate) limit(content.removeAt(0), leadPaint, leadRoom) else ""
            val leadW = if (separate) leadPaint.measureText(lead) + when {
                twoPane -> 0f
                bullet -> base * 1.4f
                else -> base
            } else 0f
            val available = (textMax - leadW).coerceAtLeast(1f)
            val labelW = if (technical) min(available * .39f, small.measureText("Pekerjaan") + base * .8f) else 0f
            val rows = rows(content, available, labelW, separate)
            val textW = rows.maxOfOrNull { it.width + if (it.label != null) labelW else 0f } ?: 0f
            val rowsH = rows.fold(0f) { sum, row ->
                sum + row.height + if (row.rule) base * .55f else 0f
            } + (rows.size - 1).coerceAtLeast(0) * gap
            val leadH = if (separate) leadPaint.descent() - leadPaint.ascent() + if (bullet) base * .48f else 0f else 0f
            val copyH = maxOf(rowsH, leadH, badge * .8f)
            val totalH = if (vertical) copyH + logoH + logoGap else maxOf(copyH, logoH)
            val proofH = if (tag == null) 0f else (proof.descent() - proof.ascent()) + 11f
            val proofW = if (tag == null) 0f else proof.measureText(tag) + 22f
            val contentW = maxOf(logoW, textW + leadW + beside + iconRoom)
            // The proof tab gets its own width: a short vertical lockup no longer needs an
            // oversized empty panel just to house the signature underneath.
            val independent = refined && !ledger
            val plateW = min(maxWidth, maxOf(contentW + 2 * pad, if (independent) 0f else proofW,
                if (twoPane || split && separate) maxWidth else 0f))
            val span = if (independent) maxOf(plateW, proofW) else plateW
            val plateH = if (totalH > 0f) totalH + 2 * pad else 0f
            val total = plateH + proofH
            // Fit overly dense custom presets as a group; do not truncate the proof
            // or silently lose the final metadata rows.
            val fit = min(1f, min(height - 2 * inset, height * .36f) / total.coerceAtLeast(1f))
            canvas.translate(anchorX(span * fit) + aligned(span - plateW) * fit, anchorY(total * fit))
            canvas.scale(fit, fit)
            val y = if (ledger) proofH else 0f
            val radius = when (design) {
                StampDesign.PANEL, StampDesign.EDITORIAL, StampDesign.CORNER, StampDesign.TECHNICAL -> 0f
                StampDesign.STRIP -> 50f
                StampDesign.INSPECTION, StampDesign.FIELD -> 5f
                else -> 15f
            }
            if (plateH > 0f) {
                when {
                    twoPane -> {
                        // Lay out the panels separately. Transparent negative space between
                        // them leaves the centre of the photograph available for the subject.
                        val leftW = leadW + if (leftLogo) beside else 0f
                        val rightW = textW + if (settings.logoRight) beside else 0f
                        if (leftW > 0f) canvas.drawRoundRect(0f, y, leftW + 2 * pad, y + plateH, radius, radius, panel)
                        if (rightW > 0f) canvas.drawRoundRect(plateW - rightW - 2 * pad, y, plateW, y + plateH, radius, radius, panel)
                    }
                    refined && ledger && tag != null -> {
                        // A single compact receipt, not an unrelated second badge above the date.
                        canvas.drawRoundRect(0f, 0f, plateW, total, radius, radius, panel)
                        canvas.drawLine(pad, proofH, plateW - pad, proofH, hairline)
                    }
                    else -> canvas.drawRoundRect(0f, y, plateW, y + plateH, radius, radius, panel)
                }
                if (rail > 0) canvas.drawRect(0f, y, rail, y + plateH, if (refined) keyline else accent)
                if (refined && (board || design == StampDesign.INSPECTION) && rows.size > 1 && logo == null) {
                    // Group a project/inspection heading separately, following a wrapped title
                    // to its last line. A ticket is not a status or a verification checkmark.
                    val heading = rows.indexOfFirst { it.rule }
                    if (heading >= 0) {
                        var stop = y + pad + heading * gap + .275f * base
                        for (index in 0..heading) stop += rows[index].height
                        val tint = Paint(accent).apply { alpha = panel.alpha / 12 }
                        canvas.drawRect(0f, y, plateW, stop, tint)
                    }
                }
                if (design == StampDesign.CORNER) {
                    val edge = if (refined) 7f else 4f
                    canvas.drawRect(edge, y + edge, plateW - edge, y + plateH - edge, hairline)
                }
            }
            if (logo != null) {
                val x = when {
                    settings.logoRight -> plateW - pad - logoW
                    vertical -> pad + aligned(plateW - 2 * pad - logoW)
                    else -> pad + rail
                }
                val top = y + if (vertical) pad else (plateH - logoH) / 2
                if (refined && design == StampDesign.COMPANY && logoGap > 0f) {
                    // A quiet rule separates the actual letterhead, even for wide wordmarks.
                    val ruleX = if (settings.logoRight) x - logoGap / 2 else x + logoW + logoGap / 2
                    canvas.drawLine(ruleX, y + pad, ruleX, y + plateH - pad, hairline)
                }
                canvas.drawBitmap(logo, null, RectF(x, top, x + logoW, top + logoH),
                    Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { alpha = settings.logoOpacity * 255 / 100 })
            }
            val x = pad + rail + (if (settings.logoRight) 0f else beside)
            val top = y + pad + if (vertical) logoH + logoGap else (totalH - copyH) / 2f
            if (badge > 0f) drawIcon(x, top, badge)
            if (separate) {
                val left = x + badge
                val mid = top + copyH / 2f
                val leadTop = mid - (leadPaint.descent() - leadPaint.ascent()) / 2f
                if (bullet) {
                    canvas.drawRoundRect(left, mid - leadH / 2, left + leadW - base * .5f, mid + leadH / 2,
                        7f, 7f, accent)
                } else if (!split) {
                    canvas.drawLine(left + leadW - base * .5f, top, left + leadW - base * .5f, top + copyH, hairline)
                }
                write(lead, left + if (bullet) base * .45f else 0f, leadTop, leadPaint, inverse = bullet)
            }
            val start = if (twoPane) plateW - pad - textW - (if (settings.logoRight) beside else 0f)
                else x + badge + leadW
            val room = if (twoPane) textW else plateW - 2 * pad - beside - iconRoom - leadW
            var lineTop = top + (copyH - rowsH) / 2f
            rows.forEach { row ->
                val reserved = if (row.label == null) 0f else labelW
                row.label?.let { label ->
                    write(label, start, lineTop + (row.height - small.descent() + small.ascent()) / 2f, small)
                }
                write(row.text, start + reserved + aligned(room - reserved - row.width), lineTop, row.brush)
                lineTop += row.height
                if (row.rule) {
                    lineTop += base * .275f
                    val ruleW = if (refined && design == StampDesign.EDITORIAL) min(room, 3.1f * base) else room
                    val ruleLeft = start + aligned(room - ruleW)
                    canvas.drawLine(ruleLeft, lineTop, ruleLeft + ruleW, lineTop, hairline)
                    lineTop += base * .275f
                }
                lineTop += gap
            }
            if (tag != null) {
                val proofY = if (ledger) 0f else plateH
                val left = aligned(plateW - proofW)
                if (!refined || !ledger || plateH == 0f || settings.backgroundOpacity < 75) {
                    val tab = Paint(panel).apply { color = contrast; alpha = if (refined) 224 else 207 }
                    canvas.drawRoundRect(left, proofY, left + proofW, proofY + proofH, 7f, 7f, tab)
                }
                write(tag, left + 11f, proofY + 5.5f, proof)
            }
        }

        private fun rows(lines: List<String>, width: Float, labelWidth: Float, hasLead: Boolean): List<Row> {
            val output = mutableListOf<Row>()
            val items = if (compact) {
                // Pack the strip by measured width. Never join or edit the saved GPS record.
                buildList<String> {
                    var current = ""
                    lines.forEach { value ->
                        val joined = if (current.isBlank()) value else "$current   /   $value"
                        if (current.isNotBlank() && body.measureText(joined) > width) {
                            add(current)
                            current = value
                        } else current = joined
                    }
                    if (current.isNotBlank()) add(current)
                }
            } else lines
            val editorial = design == StampDesign.EDITORIAL && items.size > 1 &&
                (!refined || date.matches(items.first().substringBefore("  ·  ")))
            items.forEachIndexed { index, original ->
                val labeled = technical && ": " in original && original.substringBefore(": ") in
                    setOf("Tanggal", "Waktu", "Pekerjaan", "Petugas", "Lokasi", "GPS", "Pelanggan")
                val label = if (labeled) limit(original.substringBefore(": "), small, labelWidth - 6f) else null
                val room = if (label == null) width else width - labelWidth
                val primary = if (editorial) index == 1 else index == 0 && !hasLead
                val brush = when {
                    twoPane && index == 0 && clock.matches(original) -> head
                    twoPane && index == 0 -> body
                    primary -> head
                    editorial && index == 0 -> small
                    refined && (compact || design == StampDesign.CLOCK || design == StampDesign.STAGE) -> body
                    else -> detail
                }
                val line = if (labeled) original.substringAfter(": ") else original
                val divider = index < items.lastIndex && (technical || primary &&
                    (board || editorial || design == StampDesign.COMPANY || design == StampDesign.CORNER ||
                        refined && (design == StampDesign.INSPECTION || vertical)))
                // A single long title gets two lines. Additional detail stays in the
                // immutable snapshot; ellipses are measured without splitting UTF-16 pairs.
                if (primary && items.size < 7 && brush.measureText(line) > room) {
                    var cut = brush.breakText(line, true, room, null)
                    val word = line.lastIndexOf(' ', cut)
                    if (word > cut / 2) cut = word
                    if (cut > 0 && line[cut - 1].isHighSurrogate()) cut--
                    if (cut in 1 until line.length) {
                        output += Row(line.take(cut).trimEnd(), brush, label)
                        output += Row(limit(line.drop(cut).trimStart(), brush, room), brush, rule = divider)
                        return@forEachIndexed
                    }
                }
                output += Row(limit(line, brush, room), brush, label, divider)
            }
            return output
        }

        private fun drawIcon(x: Float, y: Float, size: Float) {
            val cx = x + size * .4f
            val cy = y + size * .4f
            val radius = size * .25f
            val marker = if (refined) keyline else accent
            val line = Paint(marker).apply {
                strokeWidth = size * .055f
                strokeCap = Paint.Cap.ROUND
                this.style = Paint.Style.STROKE
            }
            when (design) {
                StampDesign.LOCATION -> {
                    canvas.drawCircle(cx, cy - radius * .29f, radius, line)
                    canvas.drawCircle(cx, cy - radius * .29f, radius * .36f, marker)
                    canvas.drawLine(cx - radius * .78f, cy + radius * .36f, cx, cy + radius * 1.4f, line)
                    canvas.drawLine(cx + radius * .78f, cy + radius * .36f, cx, cy + radius * 1.4f, line)
                }
                StampDesign.COORDINATES -> {
                    val arm = radius * 1.47f
                    canvas.drawCircle(cx, cy, radius, line)
                    canvas.drawLine(cx - arm, cy, cx + arm, cy, line)
                    canvas.drawLine(cx, cy - arm, cx, cy + arm, line)
                }
                else -> {
                    // A punched inspection tag, not an assertion of verification.
                    canvas.drawCircle(cx, cy, radius * .68f, line)
                    canvas.drawLine(cx + radius, cy - radius, cx + radius, cy + radius, line)
                }
            }
        }
    }
}
