package com.fotolapor.poc.report

/** Shape coordinates are relative to the upright source, not to device pixels or padding. */
internal enum class MarkTool(val label: String) {
    ARROW("Panah"), CIRCLE("Lingkaran"), RECTANGLE("Kotak"), LABEL("Teks"),
}

internal enum class MarkInk(val label: String, val argb: Int) {
    YELLOW("Kuning", 0xFFFFD24D.toInt()), RED("Merah", 0xFFFF524C.toInt()),
    CYAN("Toska", 0xFF30E6D1.toInt()), WHITE("Putih", 0xFFFFFFFF.toInt()),
}

internal data class GalleryMark(
    val tool: MarkTool, val ink: MarkInk, val x1: Float, val y1: Float,
    val x2: Float = x1, val y2: Float = y1, val label: String = "",
) {
    init {
        require(listOf(x1, y1, x2, y2).all { it in 0f..1f })
        require(label.length <= 48 && '\n' !in label && '\r' !in label)
    }

    val valid: Boolean get() = when (tool) {
        MarkTool.LABEL -> label.isNotBlank()
        MarkTool.ARROW -> kotlin.math.abs(x2 - x1) + kotlin.math.abs(y2 - y1) > .01f
        MarkTool.RECTANGLE, MarkTool.CIRCLE ->
            kotlin.math.abs(x2 - x1) > .01f && kotlin.math.abs(y2 - y1) > .01f
    }
}

internal data class MarkHistory(val marks: List<GalleryMark> = emptyList(), val cursor: Int = marks.size) {
    init { require(cursor in 0..marks.size) }
    val visible get() = marks.take(cursor)
    fun append(mark: GalleryMark) = if (mark.valid) MarkHistory(visible + mark) else this
    fun undo() = if (cursor == 0) this else copy(cursor = cursor - 1)
    fun redo() = if (cursor == marks.size) this else copy(cursor = cursor + 1)

    fun save() = buildList {
        add(cursor.toString())
        marks.forEach {
            add(it.tool.name); add(it.ink.name); add(it.x1.toString()); add(it.y1.toString())
            add(it.x2.toString()); add(it.y2.toString()); add(it.label)
        }
    }

    companion object {
        fun restore(fields: List<String>): MarkHistory? = runCatching {
            val marks = fields.drop(1).chunked(7).map {
                GalleryMark(MarkTool.valueOf(it[0]), MarkInk.valueOf(it[1]),
                    it[2].toFloat(), it[3].toFloat(), it[4].toFloat(), it[5].toFloat(), it[6])
            }
            require(marks.all { it.valid })
            MarkHistory(marks, fields.first().toInt())
        }.getOrNull()
    }
}
