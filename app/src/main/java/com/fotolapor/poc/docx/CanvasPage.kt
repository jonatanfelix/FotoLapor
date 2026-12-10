package com.fotolapor.poc.docx

/** Absolutely positioned page used by the free-form template editor (schema 11+). */
enum class CanvasElementKind { TEXT, PHOTO, BOX }

enum class CanvasTextRole { TITLE, SECTION, BODY, CAPTION }

enum class CanvasAlign { LEFT, CENTER, RIGHT }

/** Stored by ordinal; append new font families without reordering. */
enum class CanvasFontFamily { SANS_SERIF, SERIF, MONOSPACE }

/** Null overrides retain the design token for the element's current text role. */
data class CanvasTypography(
    val fontFamily: CanvasFontFamily = CanvasFontFamily.SANS_SERIF,
    val fontSizePt: Float? = null,
    val bold: Boolean? = null,
    val italic: Boolean? = null,
    val underline: Boolean = false,
) {
    init {
        require(fontSizePt == null || fontSizePt in MIN_FONT_SIZE_PT..MAX_FONT_SIZE_PT) {
            "Canvas font size is out of range"
        }
    }

    companion object {
        val DEFAULT = CanvasTypography()
        const val MIN_FONT_SIZE_PT = 8f
        const val MAX_FONT_SIZE_PT = 96f
    }
}

data class CanvasElement(
    val id: String,
    val kind: CanvasElementKind,
    val leftPt: Float,
    val topPt: Float,
    val widthPt: Float,
    val heightPt: Float,
    val text: String = "",
    val textRole: CanvasTextRole = CanvasTextRole.BODY,
    val align: CanvasAlign = CanvasAlign.LEFT,
    val photoCategoryId: String = "ALL",
    val fillColor: Int = 0,
    val z: Int = 0,
    val typography: CanvasTypography = CanvasTypography.DEFAULT,
) {
    init {
        require(id.isNotBlank()) { "Canvas element id is required" }
        require(leftPt.isFinite() && topPt.isFinite() && widthPt.isFinite() && heightPt.isFinite()) {
            "Canvas element geometry must be finite"
        }
        require(widthPt > 0f && heightPt > 0f) { "Canvas element must have a positive size" }
        require(leftPt >= 0f && topPt >= 0f) { "Canvas element must start inside the page" }
        require(text.length <= MAX_CANVAS_TEXT_CHARACTERS) { "Canvas text is too long" }
        require(z in 0..MAX_CANVAS_Z) { "Canvas layer is out of range" }
        require(kind == CanvasElementKind.TEXT || typography == CanvasTypography.DEFAULT) {
            "Canvas typography only applies to text"
        }
    }

    val rightPt: Float get() = leftPt + widthPt
    val bottomPt: Float get() = topPt + heightPt

    companion object {
        const val MAX_CANVAS_TEXT_CHARACTERS = 4_000
        const val MAX_CANVAS_Z = 200
    }
}

data class CanvasPage(
    val elements: List<CanvasElement>,
) {
    init {
        require(elements.size <= MAX_CANVAS_ELEMENTS) { "Canvas page has too many elements" }
        require(elements.map { it.id }.toSet().size == elements.size) { "Canvas element ids must be unique" }
    }

    companion object {
        const val MAX_CANVAS_ELEMENTS = 80
        const val CANVAS_SCHEMA_VERSION = 11
    }
}

/**
 * Shared canvas geometry rules (OpenSpec C01 R03): editor lint, store persistence
 * validation, and the layout planner must agree on page bounds and the reserved
 * footer strip so a template that saves is a template that renders.
 */
object CanvasGeometry {
    const val PAGE_TOLERANCE_PT = 0.5f
    const val FOOTER_RESERVE_PT = 24f

    fun footerTop(pageHeightPt: Float): Float = pageHeightPt - FOOTER_RESERVE_PT

    fun exceedsPage(element: CanvasElement, pageWidthPt: Float, pageHeightPt: Float): Boolean =
        element.rightPt > pageWidthPt + PAGE_TOLERANCE_PT ||
            element.bottomPt > pageHeightPt + PAGE_TOLERANCE_PT ||
            element.leftPt < -PAGE_TOLERANCE_PT ||
            element.topPt < -PAGE_TOLERANCE_PT

    /** BOX decorations may sit under the footer strip; text/photo content may not cover the mandatory footer. */
    fun crossesFooter(element: CanvasElement, pageHeightPt: Float): Boolean =
        element.kind != CanvasElementKind.BOX &&
            element.bottomPt > footerTop(pageHeightPt) + PAGE_TOLERANCE_PT
}
