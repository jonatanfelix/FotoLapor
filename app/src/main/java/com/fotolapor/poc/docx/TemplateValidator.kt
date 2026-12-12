package com.fotolapor.poc.docx
import com.fotolapor.poc.watermark.PhotoWatermarkConfig

sealed interface TokenBlock {
    data class Text(val value: String) : TokenBlock
    data class Scalar(val name: String) : TokenBlock
    data class ReportField(val fieldId: String) : TokenBlock
    data object PhotoList : TokenBlock
    data class PhotoGrid(val columns: Int, val style: PhotoGridStyle? = null) : TokenBlock
    /** Side-by-side BEFORE/AFTER evidence, optionally limited to one row or requiring both sides. */
    data class PhotoPair(
        val leftCategory: String = "BEFORE",
        val rightCategory: String = "AFTER",
        val pairRepeat: Boolean = true,
        val pairRequired: Boolean = false,
        val pairStudioRules: Boolean = false,
    ) : TokenBlock {
        internal val usesStudioRules: Boolean get() = pairStudioRules || !pairRepeat || pairRequired
    }
    /** Photos grouped by capture date, rendered as a dated evidence timeline. Built-in layouts only. */
    data class PhotoTimeline(val columns: Int = 2) : TokenBlock
    data class PhotoCategory(val category: String) : TokenBlock
    data class InlineImage(
        val partName: String,
        val widthPoints: Float = 72f,
        val heightPoints: Float = 54f
    ) : TokenBlock
}

enum class ReportFieldType {
    SHORT_TEXT,
    LONG_TEXT,
    NUMBER,
    DATE,
    SINGLE_CHOICE,
    CHECKLIST,
    MULTIPLE_CHOICE,
    BOOLEAN,
    REPEATABLE_ROW,
}

data class TemplateFieldOption(val id: String, val label: String)

internal const val TEMPLATE_CHECKLIST_RESPONSE_SCHEMA_VERSION = 19

enum class ChecklistResponseMode(val label: String, val yesLabel: String, val noLabel: String) {
    CHECKMARK("Centang", "", ""),
    YES_NO("Ya/Tidak", "Ya", "Tidak"),
    GOOD_DAMAGED("Baik/Rusak", "Baik", "Rusak"),
    MATCH_MISMATCH("Sesuai/Tidak Sesuai", "Sesuai", "Tidak Sesuai"),
}

internal const val TEMPLATE_TABLE_SETTINGS_SCHEMA_VERSION = 15
internal const val TEMPLATE_TABLE_WIDTH_SCHEMA_VERSION = 17
internal const val TEMPLATE_TABLE_APPEARANCE_SCHEMA_VERSION = 22
internal const val DEFAULT_TABLE_ROW_HEIGHT_POINTS = 28
internal const val MAX_TABLE_ROW_HEIGHT_POINTS = 96
internal const val MAX_TABLE_SAMPLE_ROWS = 8
internal const val MAX_TABLE_SAMPLE_CELL_CHARACTERS = 240

enum class TableColumnType { TEXT, NUMBER, DATE, BOOLEAN }
enum class TableColumnAlignment(val label: String) { LEFT("Kiri"), CENTER("Tengah"), RIGHT("Kanan") }

data class RepeatableTableSettings(
    val columnTypes: Map<String, TableColumnType> = emptyMap(),
    val showHeader: Boolean = true,
    val showBorders: Boolean = true,
    val repeatHeader: Boolean = true,
    val columnWeights: Map<String, Int> = emptyMap(),
    val headerFillColor: Int? = null,
    val columnAlignments: Map<String, TableColumnAlignment> = emptyMap(),
    val minimumRowHeightPoints: Int = DEFAULT_TABLE_ROW_HEIGHT_POINTS,
    val sampleRows: List<Map<String, String>>? = null,
    val allowReportAddRows: Boolean = true,
) {
    internal fun hasCustomAppearance(): Boolean =
        headerFillColor != null || columnAlignments.isNotEmpty() ||
            minimumRowHeightPoints != DEFAULT_TABLE_ROW_HEIGHT_POINTS || sampleRows != null || !allowReportAddRows
}

internal const val TEMPLATE_NOTE_APPEARANCE_SCHEMA_VERSION = 20

data class TemplateNoteAppearance(
    val showBorder: Boolean = false,
    val showBackground: Boolean = false,
)

data class TemplateFieldDefinition(
    val fieldId: String,
    val type: ReportFieldType,
    val label: String,
    val required: Boolean = false,
    val options: List<TemplateFieldOption> = emptyList(),
    val table: RepeatableTableSettings? = null,
    val checklistResponseMode: ChecklistResponseMode = ChecklistResponseMode.CHECKMARK,
    val noteAppearance: TemplateNoteAppearance? = null,
)

data class PhotoFlowMapping(
    val categoryId: String,
    val allowRepeat: Boolean = false,
)

data class TemplateCell(val paragraphs: List<List<TokenBlock>>)

sealed interface TemplateBodyBlock {
    data class Paragraph(val blocks: List<TokenBlock>) : TemplateBodyBlock
    data class Table(val rows: List<List<TemplateCell>>) : TemplateBodyBlock
    /** One absolutely positioned page (schema 11+). Renders before the flowing body continues. */
    data class Canvas(val page: CanvasPage) : TemplateBodyBlock
    /** Lead photo and supporting grid; inspection uses this arrangement only for three photos. */
    data class HeroGallery(val columns: Int = 2, val threePhotoOnly: Boolean = false) : TemplateBodyBlock
}

data class TemplatePageMargins(
    val leftPoints: Float = 36f,
    val topPoints: Float = 36f,
    val rightPoints: Float = 36f,
    val bottomPoints: Float = 42f
)
data class TemplateImage(val partName: String, val bytes: ByteArray)

internal const val TEMPLATE_LOGO_SETTINGS_SCHEMA_VERSION = 16

enum class TemplateLogoSize(val points: Float) { SMALL(24f), MEDIUM(36f), LARGE(54f) }

enum class TemplateLogoAlignment { LEFT, CENTER, RIGHT }

data class TemplateLogoSettings(
    val size: TemplateLogoSize = TemplateLogoSize.MEDIUM,
    val alignment: TemplateLogoAlignment = TemplateLogoAlignment.LEFT,
)

data class TemplatePhotoCategory(
    val categoryId: String,
    val label: String,
)

enum class PageHeadingRole { TITLE, SECTION, PLAIN }

data class TemplateCompanyFooter(val text: String, val showPageNumbers: Boolean = true) {
    init {
        require(text.isNotBlank() && text.length <= MAX_CHARACTERS) {
            "Isi footer perusahaan harus 1–$MAX_CHARACTERS karakter."
        }
        require(text.lineSequence().count { it.isNotBlank() } <= 4) {
            "Footer perusahaan mendukung maksimal 4 baris."
        }
    }

    companion object {
        const val MAX_CHARACTERS = 360
    }
}

data class TemplateDocument(
    val blocks: List<TokenBlock>,
    val scalarTokens: Set<String>,
    val unknownTokens: List<String>,
    val bodyText: List<String> = emptyList(),
    val headerText: List<String> = emptyList(),
    val tableCells: List<String> = emptyList(),
    val imageParts: List<String> = emptyList(),
    val images: List<TemplateImage> = emptyList(),
    val headerBlocks: List<TokenBlock> = emptyList(),
    val pageMargins: TemplatePageMargins = TemplatePageMargins(),
    val schemaVersion: Int = 1,
    val bodyBlocks: List<TemplateBodyBlock> = emptyList(),
    val pageWidthPoints: Float = 595f,
    val pageHeightPoints: Float = 842f,
    val headerImageParts: List<String> = imageParts,
    val photoWatermarkDefaults: PhotoWatermarkConfig = PhotoWatermarkConfig(),
    val photoFlowMappings: List<PhotoFlowMapping> = emptyList(),
    val photosPerPage: Int? = null,
    val formFields: List<TemplateFieldDefinition> = emptyList(),
    val photoCategories: List<TemplatePhotoCategory> = emptyList(),
    val documentPalette: com.fotolapor.poc.layout.DocumentPalette = com.fotolapor.poc.layout.DocumentPalette.DEFAULT,
    val companyFooter: TemplateCompanyFooter? = null,
    val headingRoles: Map<Int, PageHeadingRole> = emptyMap(),
    /** Native built-ins can opt into hiding a section heading when its next block has no data. */
    internal val omitEmptyBuiltInSections: Boolean = false,
    /** Opt-in catalog photo composition. Never infer it from the current app version. */
    internal val photoCompositionV2: Boolean = false,
    /** Optional placement for a single header logo; imported headers retain their original layout. */
    val logoSettings: TemplateLogoSettings? = null,
    /** Only new catalog revisions and their saved copies opt into editorial composition. */
    internal val editorialDesign: com.fotolapor.poc.layout.EditorialDesign? = null,
) {
    /** Derived, never stored twice: canvas pages live inside [bodyBlocks]. */
    val canvasPages: List<CanvasPage>
        get() = bodyBlocks.filterIsInstance<TemplateBodyBlock.Canvas>().map { it.page }
}


enum class ImportErrorCode {
    NOT_DOCX, PACKAGE_CORRUPT, PACKAGE_LIMIT_EXCEEDED, UNSAFE_RELATIONSHIP,
    XML_NOT_SUPPORTED, UNKNOWN_PLACEHOLDER, UNSUPPORTED_ELEMENT
}

enum class UnsupportedWordFeature {
    TEXT_BOX, FLOATING_IMAGE, NESTED_TABLE, MULTIPLE_SECTIONS
}

class ImportException(
    val code: ImportErrorCode,
    val unknownTokens: List<String> = emptyList(),
    val unsupportedFeature: UnsupportedWordFeature? = null
) : Exception(code.name)

internal object TemplateValidator {
    private val scalarNames = setOf("PETUGAS", "TANGGAL", "LOKASI", "JUDUL", "CATATAN")
    private val tokenLike = Regex("\\{\\{.*?\\}\\}")

    fun parse(
        text: String,
        maxUnknownTokens: Int? = null,
        maxUnknownTokenLength: Int? = null,
        cancellationCheck: () -> Unit = {},
    ): TemplateDocument {
        val blocks = mutableListOf<TokenBlock>()
        val scalars = linkedSetOf<String>()
        val unknown = linkedSetOf<String>()
        var cursor = 0
        fun addUnknown(start: Int, endExclusive: Int) {
            val length = endExclusive - start
            if (maxUnknownTokenLength != null && length > maxUnknownTokenLength) {
                throw ImportException(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED)
            }
            val token = text.substring(start, endExclusive)
            if (maxUnknownTokens != null && token !in unknown && unknown.size >= maxUnknownTokens) {
                throw ImportException(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED)
            }
            unknown += token
        }
        var matchCount = 0
        for (match in tokenLike.findAll(text)) {
            if ((matchCount++ and 63) == 0) cancellationCheck()
            val length = match.range.last - match.range.first + 1
            if (maxUnknownTokenLength != null && length > maxUnknownTokenLength) {
                throw ImportException(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED)
            }
            if (match.range.first > cursor) {
                val literal = text.substring(cursor, match.range.first)
                if (literal.any { !it.isWhitespace() }) blocks += TokenBlock.Text(literal)
            }
            val token = match.value
            when {
                token in scalarNames.map { "{{${it}}}" } -> {
                    val name = token.substring(2, token.length - 2)
                    scalars += name
                    blocks += TokenBlock.Scalar(name)
                }
                token == "{{FOTO_LIST}}" -> blocks += TokenBlock.PhotoList
                token == "{{FOTO_SEBELUM}}" -> blocks += TokenBlock.PhotoCategory("BEFORE")
                token == "{{FOTO_SESUDAH}}" -> blocks += TokenBlock.PhotoCategory("AFTER")
                token.startsWith("{{FOTO_GRID:") && token.endsWith("}}") -> {
                    val columns = token.substringAfter(':').dropLast(2).toIntOrNull()
                    if (columns != null && columns in 1..4) blocks += TokenBlock.PhotoGrid(columns)
                    else addUnknown(match.range.first, match.range.last + 1)
                }
                else -> addUnknown(match.range.first, match.range.last + 1)
            }
            cursor = match.range.last + 1
        }
        var malformedStart = -1
        var index = 0
        while (index + 1 < text.length) {
            if ((index and 4095) == 0) cancellationCheck()
            when {
                text.startsWith("{{", index) -> {
                    if (malformedStart >= 0) addUnknown(malformedStart, index)
                    malformedStart = index
                    index += 2
                }
                text.startsWith("}}", index) -> {
                    if (malformedStart < 0) addUnknown(index, index + 2)
                    malformedStart = -1
                    index += 2
                }
                else -> index++
            }
        }
        if (malformedStart >= 0) addUnknown(malformedStart, text.length)
        if (cursor < text.length) {
            val literal = text.substring(cursor)
            if (literal.any { !it.isWhitespace() }) blocks += TokenBlock.Text(literal)
        }
        return TemplateDocument(blocks, scalars, unknown.toList())
    }
}
