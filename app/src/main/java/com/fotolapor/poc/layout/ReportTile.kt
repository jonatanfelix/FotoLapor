package com.fotolapor.poc.layout

import com.fotolapor.poc.layout.ReportComposition.Treatment
import com.fotolapor.poc.report.data.PhotoCropResolver
import com.fotolapor.poc.report.data.PhotoPlacementV1
import com.fotolapor.poc.report.data.ReportLayoutOptions
import com.fotolapor.poc.report.data.ReportPiece

/** A single evidence tile, laid out in page points before emitting any drawing operations.
 * Labels, captions, and editorial furniture are always outside the photograph itself. */
internal class ReportTile(
    val photo: LayoutPhoto,
    private val left: Float,
    private val right: Float,
    number: Int,
    private val stage: String,
    private val treatment: Treatment,
    private val comparison: Boolean,
    private val layout: ReportLayoutOptions? = null,
    private val unpaired: Boolean = false,
) {
    private val width = right - left
    private val ordinal = number.toString().padStart(2, '0')
    private val showNumber = layout?.shows(ReportPiece.NUMBER) != false
    private val showStage = comparison || unpaired || layout?.shows(ReportPiece.STAGE) != false
    private val hasCaption = layout?.shows(ReportPiece.CAPTION) != false && photo.caption.isNotBlank()
    private val compact = layout != null && width < 195f
    val reference = listOfNotNull(
        if (showNumber) (if (compact) "" else if (comparison) "Pasangan " else "Foto ") + ordinal else null,
        stage.takeIf { showStage },
    ).joinToString("  /  ")
    private val accentRail = if (compact || !showNumber || !showStage) 0f else when (treatment) {
        Treatment.TIMELINE -> 26f
        Treatment.PAIR_RAIL -> if (photo.category == "BEFORE") 26f else 0f
        Treatment.FOLIO -> 30f
        else -> 0f
    }
    private val side = width >= (if (layout == null) 340f else 225f) && hasCaption &&
        treatment in listOf(Treatment.NOTES_RIGHT, Treatment.NOTES_LEFT)
    private val inset = if (treatment in listOf(Treatment.PAIR_NOTES, Treatment.DETAIL)) 10f else 0f
    private val notesLeft = side && treatment == Treatment.NOTES_LEFT
    private val imageLeft = if (notesLeft) left + width * 0.36f else left + accentRail
    private val imageRight = if (side && !notesLeft) right - width * 0.36f else right
    private val noteLeft = if (side && !notesLeft) imageRight + 14f else left + accentRail + inset
    private val noteRight = if (notesLeft) imageLeft - 14f else right - inset
    // Narrow tiles, custom stage names and hidden fields cannot share the fixed-width
    // number/label furniture. Reflow the entire reference before allocating the row.
    private val simpleLabel = layout != null && (compact || !showStage || !showNumber || unpaired ||
        stage.length > 15 || stage.contains('\n') || side && noteRight - noteLeft < 160f)
    private val labelLines = if (!simpleLabel || reference.isBlank()) emptyList()
        else editorialLines(reference, width - 10f, 10.5f)
    val labelHeight = when {
        !simpleLabel -> LABEL
        labelLines.isEmpty() -> 0f
        else -> maxOf(LABEL, labelLines.size * LINE + 4f)
    }
    val lines = if (!hasCaption) emptyList() else editorialLines(photo.caption, noteRight - noteLeft, 10.5f)
    val underLines = if (side) 0 else lines.size
    val naturalHeight = ((imageRight - imageLeft) * photo.heightPixels / photo.widthPixels)
        .coerceAtLeast(if (side) maxOf(90f, lines.size * LINE + LABEL) else 90f)

    fun draw(
        output: MutableList<LayoutElement>, top: Float, imageHeight: Float, maxLines: Int,
        base: EditorialDesign, accent: Int, watermark: List<String>, stamped: Boolean,
    ): Int {
        val after = comparison && photo.category == "AFTER"
        val below = treatment == Treatment.LEGEND || treatment == Treatment.INDEX ||
            (layout != null && treatment == Treatment.MIRROR)
        // Findings and comparison notes lead their evidence. Allocate the note
        // band once per row, never per side, so both pictures stay aligned.
        val leadNote = layout != null && treatment in listOf(Treatment.PAIR_NOTES, Treatment.DETAIL)
        val noteBand = if (leadNote) maxLines * LINE else 0f
        val imageTop = if (below) top else top + labelHeight + noteBand
        val labelY = if (below) top + imageHeight + 2f else top
        val image = LayoutRect(imageLeft, imageTop, imageRight, imageTop + imageHeight)
        val centered = treatment in listOf(Treatment.LEGEND, Treatment.MIRROR, Treatment.VERTICAL)
        fun mark(x: Float, end: Float, y: Float, h: Float, color: Int, radius: Float = 0f) {
            output += LayoutElement.Box(LayoutRect(x, y, end, y + h), color, cornerRadius = radius)
        }
        fun label(
            text: String, x: Float, end: Float, position: LayoutAlign = LayoutAlign.LEFT,
            color: Int = base.ink, style: LayoutTextStyle = LayoutTextStyle.TABLE_HEADER,
        ) {
            output += LayoutElement.Text(text, LayoutRect(x, labelY, end, labelY + 16f), style, position, ink = color)
        }

        if (simpleLabel) {
            val shaded = comparison && !after
            if (comparison) mark(left, right, labelY, labelHeight - 3f, if (shaded) base.ink else base.paper, 2f)
            labelLines.forEachIndexed { index, value ->
                val at = labelY + index * LINE
                output += LayoutElement.Text(
                    value, LayoutRect(left + 4f, at, right - 4f, at + LINE), LayoutTextStyle.TABLE_HEADER,
                    if (centered) LayoutAlign.CENTER else LayoutAlign.LEFT, ink = if (shaded) WHITE else base.ink,
                )
            }
        } else when (treatment) {
            Treatment.LEGEND -> label(reference, left, right, LayoutAlign.CENTER)
            Treatment.MIRROR -> {
                val mid = (left + right) / 2
                mark(mid - 16f, mid + 16f, labelY + 16f, 2f, if (after) accent else base.ink)
                label(reference, left, right, LayoutAlign.CENTER)
            }
            Treatment.NUMBERED, Treatment.CONDITION -> {
                if (treatment == Treatment.CONDITION) mark(left, right, top, 16f, base.paper)
                mark(left, left + 24f, labelY, 16f, base.ink, 3f)
                label(ordinal, left + 1f, left + 23f, LayoutAlign.CENTER, WHITE)
                label(stage, left + 31f, right - 4f)
            }
            Treatment.INDEX -> {
                label(ordinal, left, left + 22f)
                mark(left + 23f, left + 24f, labelY + 4f, 9f, accent)
                label(stage, left + 30f, right)
            }
            Treatment.SIGNATURE, Treatment.PAIR_SIGN, Treatment.SITE -> {
                val marker = if (after) base.ink else accent
                mark(left, right, labelY + 16f, 1f, marker)
                if (treatment == Treatment.SITE) {
                    label("FOTO  /  $ordinal", left, left + 62f)
                    label(stage, left + 68f, right, LayoutAlign.RIGHT)
                } else {
                    label(if (comparison) "Pasangan $ordinal" else "Foto $ordinal", left, left + 72f)
                    label(stage, left + 76f, right, LayoutAlign.RIGHT)
                }
            }
            Treatment.FOLIO -> {
                mark(left + 24f, left + 25f, top, LABEL + imageHeight, accent)
                label(ordinal, left, left + 21f, style = LayoutTextStyle.SECTION)
                label(stage, imageLeft, imageRight, LayoutAlign.RIGHT, style = LayoutTextStyle.SECTION)
            }
            Treatment.SIDES, Treatment.VERTICAL -> {
                val dark = !after
                mark(left, right, top, 17f, if (dark) base.ink else base.paper, 3f)
                label(reference, left + 8f, right - 8f,
                    if (treatment == Treatment.VERTICAL) LayoutAlign.CENTER else LayoutAlign.LEFT,
                    if (dark) WHITE else base.ink)
            }
            Treatment.PAIR_RAIL, Treatment.TIMELINE -> {
                if (accentRail > 0f) {
                    mark(left, left + 20f, top, 17f, base.ink, 4f)
                    label(ordinal, left + 1f, left + 19f, LayoutAlign.CENTER, WHITE)
                    mark(left + 9f, left + 11f, top + 21f, imageHeight - 2f, accent)
                }
                label(stage, imageLeft, imageRight, style = LayoutTextStyle.SECTION)
            }
            Treatment.STAGE, Treatment.PAIR_NOTES, Treatment.DETAIL -> {
                mark(left, left + 4f, top + 3f, 12f, if (after) base.ink else accent)
                label(reference, left + 10f, right, style = LayoutTextStyle.SECTION)
            }
            Treatment.NOTES_LEFT, Treatment.NOTES_RIGHT -> {
                if (side) {
                    label(reference, noteLeft, noteRight, style = LayoutTextStyle.SECTION)
                    mark(noteLeft, noteRight, top + 17f, 1f, accent)
                } else {
                    label(reference, left, right)
                    mark(left, right, top + 17f, 1f, accent)
                }
            }
        }

        // A saved manual crop may be honoured for an ordinary photo, never for
        // already stamped evidence. Preserve the input placement in the snapshot.
        val safe = if (stamped) PhotoPlacementV1.DEFAULT else photo.placement
        output += LayoutElement.Photo(
            photo, FitMode.valueOf(safe.fitMode.name), image, watermark,
            cropGeometry = PhotoCropResolver.resolve(
                photo.widthPixels, photo.heightPixels, 0, (image.right - image.left).toDouble(),
                (image.bottom - image.top).toDouble(), safe,
            ),
            showBorder = false,
        )
        val count = minOf(lines.size, if (side) (imageHeight / LINE).toInt() else maxLines)
        val y = when {
            side -> imageTop
            leadNote -> top + labelHeight
            else -> top + imageHeight + labelHeight
        }
        if (inset > 0 && count > 0) {
            mark(left, right, y, count * LINE, base.paper, 2f)
            mark(left, left + 2f, y, count * LINE, accent)
        }
        repeat(count) { i ->
            output += LayoutElement.Text(
                lines[i], LayoutRect(noteLeft, y + i * LINE, noteRight, y + (i + 1) * LINE),
                LayoutTextStyle.CAPTION, if (centered) LayoutAlign.CENTER else LayoutAlign.LEFT,
            )
        }
        return count
    }

    companion object {
        const val LABEL = 21f
        const val LINE = 15f
        private val WHITE = 0xFFFFFFFF.toInt()
    }
}
