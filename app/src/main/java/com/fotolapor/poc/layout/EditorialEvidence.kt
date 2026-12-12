package com.fotolapor.poc.layout

/**
 * Keep a section and its date with the first row even when the real caption
 * wraps to more lines than the initial space estimate. Only generated section
 * marks participate; custom canvas items and previous editions never move.
 */
internal fun MutableList<LayoutElement>.carryEditorialHeading(
    cursor: Float,
    nextTop: Float,
    available: Float,
    owners: MutableMap<LayoutElement, String>?,
    target: MutableList<LayoutElement>,
): Float {
    var start = size
    var headingTop = cursor
    while (start >= 2) {
        val label = this[start - 1] as? LayoutElement.Text ?: break
        if (label.style != LayoutTextStyle.SECTION) break
        val mark = this[start - 2] as? LayoutElement.Box ?: break
        if (mark.cornerRadius != 2.5f || cursor - label.bounds.top > available) break
        headingTop = label.bounds.top
        start -= 2
    }
    if (start == size || start == 0) return nextTop
    val originals = subList(start, size)
    val shift = nextTop - headingTop
    for (e in originals) {
        val moved = e.bounds.copy(top = e.bounds.top + shift, bottom = e.bounds.bottom + shift)
        val copy = when (e) {
            is LayoutElement.Text -> e.copy(bounds = moved)
            is LayoutElement.Box -> e.copy(bounds = moved)
            else -> error("Unexpected section mark")
        }
        owners?.remove(e)?.let { owners[copy] = it }
        target += copy
    }
    originals.clear()
    return nextTop + (cursor - headingTop)
}

/** Keep headings out of the actual evidence rectangle, including the stamp. */
internal fun MutableList<LayoutElement>.addComparisonLabel(
    text: String,
    rect: LayoutRect,
    tokens: DocumentDesignTokens,
    before: Boolean,
) {
    if (tokens.version != 3) {
        add(LayoutElement.Text(text, rect, LayoutTextStyle.CAPTION))
        return
    }
    val background = if (before) tokens.tableHeaderFill else tokens.sectionColor
    val foreground = if (before) tokens.sectionColor else 0xFFFFFFFF.toInt()
    add(LayoutElement.Box(rect, background, cornerRadius = 4f))
    add(LayoutElement.Text(
        text, rect.copy(bottom = rect.bottom - 3f), LayoutTextStyle.TABLE_HEADER, LayoutAlign.CENTER,
        ink = foreground,
    ))
}
