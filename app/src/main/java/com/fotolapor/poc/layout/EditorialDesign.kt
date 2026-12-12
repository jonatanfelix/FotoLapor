package com.fotolapor.poc.layout

/**
 * The key is part of the canonical definition. Never reassign a storage id or
 * repurpose a published layout id; old reports use their original composition.
 */
enum class EditorialDesign(
    val storageId: Int,
    internal val baseLayout: String,
    internal val edition: String,
    internal val ink: Int,
    internal val paper: Int,
    internal val accent: Int,
) {
    SALES(1, "sales-v3", "KUNJUNGAN  /  SALES", 0xFF533145.toInt(), 0xFFF6ECEE.toInt(), 0xFFF3AC83.toInt()),
    AC(2, "ac-service-v2", "SERVIS  /  TEKNIK AC", 0xFF104B50.toInt(), 0xFFE2F1ED.toInt(), 0xFF87E1C2.toInt()),
    PROGRESS(3, "construction-progress-v2", "PROGRES  /  PROYEK", 0xFF273841.toInt(), 0xFFF0F2F1.toInt(), 0xFFFFBA65.toInt()),
    INSPECTION(4, "warehouse-inspection-v3", "INSPEKSI  /  LOKASI", 0xFF663E28.toInt(), 0xFFF7EEE1.toInt(), 0xFFF5C063.toInt()),
    CLEANING(5, "cleaning-v3", "KEBERSIHAN  /  AREA", 0xFF265247.toInt(), 0xFFE7F2E9.toInt(), 0xFFBADD8F.toInt()),
    MAINTENANCE(6, "maintenance-v3", "PERAWATAN  /  ASET", 0xFF3D3E31.toInt(), 0xFFF2F2E6.toInt(), 0xFFDBE573.toInt()),
    INSTALLATION(7, "installation-v3", "INSTALASI  /  PERANGKAT", 0xFF393554.toInt(), 0xFFF0EDF7.toInt(), 0xFFC6B4F2.toInt()),
    GENERAL(8, "general-v4", "DOKUMENTASI  /  LAPANGAN", 0xFF244838.toInt(), 0xFFF0EFE3.toInt(), 0xFFE9B384.toInt());

    internal val layoutId get() = "$baseLayout-folio-1"
    private val lightCover get() = this == SALES || this == CLEANING || this == INSPECTION || this == GENERAL
    internal val centered get() = this == GENERAL || this == CLEANING

    internal fun tokens(base: DocumentDesignTokens, palette: DocumentPalette): DocumentDesignTokens {
        val brand = if (palette == DocumentPalette.DEFAULT) ink else base.sectionColor
        val wash = if (palette == DocumentPalette.DEFAULT) paper else base.tableHeaderFill
        return base.copy(
            version = 3,
            titleColor = brand, titleSize = 23f,
            sectionColor = brand, sectionSize = 10.5f, sectionTracking = 0.065f,
            bodyColor = 0xFF202C2B.toInt(), bodySize = 11.5f,
            metadataColor = 0xFF485450.toInt(), metadataSize = 9f,
            captionColor = 0xFF394743.toInt(), captionItalic = false,
            tableHeaderColor = brand, tableHeaderFill = wash,
            sectionRuleStroke = 0f, headerBandFill = 0, headerRuleStroke = 0f,
        )
    }

    /** A composed masthead and a family-specific geometric mark, not an image under the evidence. */
    internal fun masthead(
        title: List<String>,
        left: Float, top: Float, right: Float,
        tokens: DocumentDesignTokens, palette: DocumentPalette,
        continuation: Boolean = false,
    ): List<LayoutElement> = buildList {
        val brand = tokens.titleColor
        val wash = tokens.tableHeaderFill
        val detail = if (palette == DocumentPalette.DEFAULT) accent else wash
        val white = 0xFFFFFFFF.toInt()
        val center = (left + right) / 2f
        fun shape(x: Float, y: Float, w: Float, h: Float, fill: Int, radius: Float = 0f) {
            add(LayoutElement.Box(LayoutRect(x, y, x + w, y + h), fill, cornerRadius = radius))
        }
        if (continuation) {
            shape(left, top, 22f, 6f, brand, 3f)
            shape(left + 26f, top, 8f, 6f, detail, 3f)
            add(LayoutElement.Text(edition, LayoutRect(left, top + 10f, right, top + 25f), LayoutTextStyle.TABLE_HEADER))
            title.forEachIndexed { index, text ->
                val y = top + 25f + index * 15f
                add(LayoutElement.Text(text, LayoutRect(left, y, right, y + 15f), LayoutTextStyle.BODY))
            }
            return@buildList
        }
        val height = 58f + title.size * 29f
        val foreground = if (lightCover) brand else white
        val background = if (lightCover) wash else brand
        shape(left, top, right - left, height, background, 9f)
        val start = if (centered) left + 39f else left + 19f
        val end = if (centered) right - 39f else right - 93f
        val align = if (centered) LayoutAlign.CENTER else LayoutAlign.LEFT
        add(LayoutElement.Text(edition, LayoutRect(start, top + 12f, end, top + 28f),
            LayoutTextStyle.TABLE_HEADER, align, ink = if (lightCover) brand else detail))
        title.forEachIndexed { index, text ->
            val y = top + 32f + index * 29f
            add(LayoutElement.Text(text, LayoutRect(start, y, end, y + 29f), LayoutTextStyle.TITLE, align, ink = foreground))
        }
        val y = top + height / 2f
        val x = right - 48f
        when (this@EditorialDesign) {
            SALES -> {
                shape(x - 30f, y - 20f, 40f, 40f, brand, 20f)
                shape(x - 10f, y - 20f, 40f, 40f, detail, 20f)
                shape(x - 9f, y - 9f, 18f, 18f, wash, 9f)
            }
            AC -> repeat(3) { i ->
                shape(x - 26f + i * 7f, y - 18f + i * 14f, 48f - i * 8f, 8f, if (i == 1) white else detail, 4f)
            }
            PROGRESS -> repeat(4) { i ->
                shape(x - 28f + i * 15f, y + 12f - 11f * i, 10f, 12f + 11f * i, if (i == 3) white else detail, 2f)
            }
            INSPECTION -> repeat(9) { i ->
                shape(x - 23f + i % 3 * 17f, y - 23f + i / 3 * 17f,
                    12f, 12f, if (i == 4 || i == 8) brand else detail, 3f)
            }
            CLEANING -> listOf(left + 23f, right - 23f).forEach { cx ->
                shape(cx - 11f, y - 20f, 22f, 22f, detail, 11f)
                shape(cx - 6f, y + 6f, 12f, 12f, brand, 6f)
            }
            MAINTENANCE -> {
                shape(x - 25f, y - 25f, 50f, 50f, detail, 25f)
                shape(x - 15f, y - 15f, 30f, 30f, brand, 15f)
                shape(x - 4f, y - 4f, 8f, 8f, white, 4f)
            }
            INSTALLATION -> repeat(4) { i ->
                shape(x - 24f + i % 2 * 26f, y - 24f + i / 2 * 26f, 22f, 22f,
                    if (i == 1) white else detail, if (i == 0 || i == 3) 11f else 2f)
            }
            GENERAL -> {
                shape(center - 16f, top + height - 14f, 32f, 3f, brand, 1.5f)
                listOf(left + 20f, right - 28f).forEach { cx ->
                    shape(cx, y - 20f, 8f, 40f, if (palette == DocumentPalette.DEFAULT) detail else brand, 4f)
                }
            }
        }
    }

    companion object {
        internal fun of(layoutId: String) = entries.firstOrNull { it.layoutId == layoutId }
    }
}
