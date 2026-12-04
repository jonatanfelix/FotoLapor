package com.fotolapor.poc.layout

enum class DocumentPalette(val label: String, val storageId: Int) {
    DEFAULT("Hijau studio", 0),
    INK("Tinta monokrom", 1),
    OCEAN("Biru laut", 2),
}

internal const val DOCUMENT_PALETTE_SCHEMA_VERSION = 12

/**
 * Document design tokens.
 *
 * V1 reproduces the original hard-coded values exactly, so templates created before the
 * design-tokens schema version keep rendering byte-for-byte the same PDF.
 * V2 is the modernized ramp: stronger display size, one accent, three neutral text roles,
 * non-italic captions and hairlines instead of boxes.
 */
data class DocumentDesignTokens(
    val version: Int,
    val titleColor: Int,
    val titleSize: Float,
    val sectionColor: Int,
    val sectionSize: Float,
    val sectionTracking: Float,
    val bodyColor: Int,
    val bodySize: Float,
    val metadataColor: Int,
    val metadataSize: Float,
    val captionColor: Int,
    val captionSize: Float,
    val captionItalic: Boolean,
    val tableHeaderColor: Int,
    val tableHeaderSize: Float,
    val tableHeaderFill: Int,
    val cellBorder: Int,
    val cellBorderStroke: Float,
    val sectionRule: Int,
    val sectionRuleStroke: Float,
    val photoFrame: Int,
    val photoFrameStroke: Float,
    val footerTextSize: Float,
    val headerBandFill: Int,
    val headerRule: Int,
    val headerRuleStroke: Float,
) {
    fun color(style: LayoutTextStyle): Int = when (style) {
        LayoutTextStyle.TITLE -> titleColor
        LayoutTextStyle.SECTION -> sectionColor
        LayoutTextStyle.BODY -> bodyColor
        LayoutTextStyle.METADATA -> metadataColor
        LayoutTextStyle.CAPTION -> captionColor
        LayoutTextStyle.TABLE_HEADER -> tableHeaderColor
    }

    fun size(style: LayoutTextStyle): Float = when (style) {
        LayoutTextStyle.TITLE -> titleSize
        LayoutTextStyle.SECTION -> sectionSize
        LayoutTextStyle.BODY -> bodySize
        LayoutTextStyle.METADATA -> metadataSize
        LayoutTextStyle.CAPTION -> captionSize
        LayoutTextStyle.TABLE_HEADER -> tableHeaderSize
    }

    companion object {
        /** Design-tokens schema version marker. Documents at or above this version use V2. */
        internal const val DESIGN_TOKENS_SCHEMA_VERSION = 10

        val V1 = DocumentDesignTokens(
            version = 1,
            titleColor = 0xFF16324F.toInt(),
            titleSize = 19f,
            sectionColor = 0xFF087A55.toInt(),
            sectionSize = 11.5f,
            sectionTracking = 0.35f,
            bodyColor = 0xFF243544.toInt(),
            bodySize = 11f,
            metadataColor = 0xFF526575.toInt(),
            metadataSize = 9.5f,
            captionColor = 0xFF667085.toInt(),
            captionSize = 9f,
            captionItalic = true,
            tableHeaderColor = 0xFF174A3A.toInt(),
            tableHeaderSize = 9.5f,
            tableHeaderFill = 0xFFE8F4EE.toInt(),
            cellBorder = 0xFFB4C7BD.toInt(),
            cellBorderStroke = 0.8f,
            sectionRule = 0x33087A55,
            sectionRuleStroke = 0.6f,
            photoFrame = 0xFFCBD5DF.toInt(),
            photoFrameStroke = 0.7f,
            footerTextSize = 10f,
            headerBandFill = 0x00000000,
            headerRule = 0x00000000,
            headerRuleStroke = 0f,
        )

        val V2 = DocumentDesignTokens(
            version = 2,
            titleColor = 0xFF101828.toInt(),
            titleSize = 26f,
            sectionColor = 0xFF0F7B5A.toInt(),
            sectionSize = 12.5f,
            sectionTracking = 0.2f,
            bodyColor = 0xFF101828.toInt(),
            bodySize = 11f,
            metadataColor = 0xFF475467.toInt(),
            metadataSize = 9.5f,
            captionColor = 0xFF475467.toInt(),
            captionSize = 9.5f,
            captionItalic = false,
            tableHeaderColor = 0xFF101828.toInt(),
            tableHeaderSize = 9.5f,
            tableHeaderFill = 0xFFE7F2ED.toInt(),
            cellBorder = 0xFFE4E7EC.toInt(),
            cellBorderStroke = 0.6f,
            sectionRule = 0x1A0F7B5A,
            sectionRuleStroke = 0.6f,
            photoFrame = 0xFFD0D5DD.toInt(),
            photoFrameStroke = 0.6f,
            footerTextSize = 9f,
            headerBandFill = 0x0A0F7B5A,
            headerRule = 0x330F7B5A,
            headerRuleStroke = 0.8f,
        )

        private val ink = V2.copy(
            sectionColor = 0xFF344054.toInt(),
            tableHeaderFill = 0xFFF2F4F7.toInt(),
            sectionRule = 0x1A344054,
            headerBandFill = 0x0A344054,
            headerRule = 0x33344054,
        )
        private val ocean = V2.copy(
            sectionColor = 0xFF175C89.toInt(),
            tableHeaderFill = 0xFFE5F1F8.toInt(),
            sectionRule = 0x1A175C89,
            headerBandFill = 0x0A175C89,
            headerRule = 0x33175C89,
        )

        fun forSchema(schemaVersion: Int, palette: DocumentPalette = DocumentPalette.DEFAULT): DocumentDesignTokens =
            when (palette) {
                DocumentPalette.DEFAULT -> if (schemaVersion >= DESIGN_TOKENS_SCHEMA_VERSION) V2 else V1
                DocumentPalette.INK -> ink
                DocumentPalette.OCEAN -> ocean
            }
    }
}
