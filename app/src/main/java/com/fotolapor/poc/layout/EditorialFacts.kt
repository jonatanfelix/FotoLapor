package com.fotolapor.poc.layout

import com.fotolapor.poc.docx.ReportFieldType
import com.fotolapor.poc.docx.TemplateBodyBlock
import com.fotolapor.poc.docx.TemplateFieldDefinition
import com.fotolapor.poc.docx.TokenBlock

/** A run of adjacent facts. The original block indices remain the hit targets in Studio. */
internal data class EditorialFact(
    val index: Int,
    val label: String,
    val value: String,
    val columns: Int,
)

internal fun editorialFact(
    block: TemplateBodyBlock,
    index: Int,
    scalars: Map<String, String>,
    answers: Map<String, String>,
    definitions: Map<String, TemplateFieldDefinition>,
): EditorialFact? {
    val tokens = (block as? TemplateBodyBlock.Paragraph)?.blocks ?: return null
    if (tokens.size != 2) return null
    val prefix = (tokens.first() as? TokenBlock.Text)?.value ?: return null
    if (!prefix.endsWith(": ") || prefix.length > 42 || '\n' in prefix) return null
    return when (val token = tokens.last()) {
        is TokenBlock.Scalar -> {
            val text = scalars[token.name].orEmpty()
            EditorialFact(index, prefix.trimEnd(), text, when {
                token.name == "CATATAN" || text.length > 85 -> 1
                text.length > 48 -> 2
                else -> 3
            })
        }
        is TokenBlock.ReportField -> {
            val field = definitions[token.fieldId] ?: return null
            if (field.type == ReportFieldType.REPEATABLE_ROW || field.noteAppearance != null) return null
            val text = answers[token.fieldId].orEmpty()
            EditorialFact(index, prefix.trimEnd(), text, if (text.length > 100) 1 else 2)
        }
        else -> null
    }
}

/**
 * Platform-independent width estimate, in ems. IDs, wide capitals and non-Latin
 * text need fewer characters per line than ordinary prose. The common Android
 * preview/PDF painter still checks the actual run width as a final safeguard.
 */
internal fun editorialLines(text: String, width: Float, size: Float): List<String> = buildList {
    val budget = (width / size).coerceAtLeast(1f)
    for (paragraph in text.lineSequence()) {
        if (paragraph.isEmpty()) add("")
        var start = 0
        while (start < paragraph.length) {
            var used = 0f
            var end = start
            var space = -1
            while (end < paragraph.length) {
                val point = paragraph.codePointAt(end)
                val em = when {
                    point > 0x2ff -> 1.04f
                    point.toChar() in "MWmw@%&#" -> 0.97f
                    point.toChar() in " ilI!.,:'|/" -> 0.34f
                    Character.isUpperCase(point) -> 0.70f
                    else -> 0.58f
                }
                if (used + em > budget && end > start) break
                used += em
                if (point == 32) space = end
                end += Character.charCount(point)
            }
            if (end < paragraph.length && paragraph[end] != ' ' && space > start) end = space
            add(paragraph.substring(start, end))
            start = end
            while (start < paragraph.length && paragraph[start] == ' ') start++
        }
    }
}

/** Flow each group together; an exceptionally long note can continue on subsequent pages. */
internal class EditorialRow(
    facts: List<EditorialFact>,
    private val left: Float,
    private val right: Float,
    private val tokens: DocumentDesignTokens,
) {
    private val gap = 10f
    private val width = (right - left - gap * (facts.size - 1)) / facts.size
    private val items = facts.map { it to editorialLines(it.value, width - 24f, tokens.bodySize) }
    val lines = items.maxOf { it.second.size }
    val fixedHeight = 31f
    val lineHeight = 15.5f
    fun height(count: Int) = fixedHeight + count * lineHeight

    fun draw(
        top: Float, offset: Int, count: Int,
        emit: (Int, LayoutElement) -> Unit,
    ) {
        items.forEachIndexed { column, (item, parts) ->
            if (offset >= parts.size) return@forEachIndexed
            val x = left + column * (width + gap)
            val end = if (column == items.lastIndex) right else x + width
            val bottom = top + height(count)
            val background = when (item.columns) {
                3 -> tokens.tableHeaderFill
                2 -> 0xFFF5F6F4.toInt()
                else -> 0xFFF7F5F0.toInt()
            }
            emit(item.index, LayoutElement.Box(LayoutRect(x, top, end, bottom), background, cornerRadius = 6f))
            if (item.columns == 1) {
                emit(item.index, LayoutElement.Box(LayoutRect(x, top + 8, x + 3, bottom - 8),
                    tokens.sectionColor, cornerRadius = 1.5f))
            }
            val heading = if (offset == 0) item.label else item.label.removeSuffix(":") + " (lanjutan):"
            emit(item.index, LayoutElement.Text(heading, LayoutRect(x + 11, top + 5f, end - 11, top + 20f),
                LayoutTextStyle.TABLE_HEADER))
            for (i in offset until minOf(offset + count, parts.size)) {
                val y = top + 22f + (i - offset) * lineHeight
                emit(item.index, LayoutElement.Text(parts[i], LayoutRect(x + 11, y, end - 11, y + lineHeight)))
            }
        }
    }
}
