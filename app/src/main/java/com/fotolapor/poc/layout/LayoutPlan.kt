package com.fotolapor.poc.layout

import com.fotolapor.poc.docx.CanvasAlign
import com.fotolapor.poc.docx.CanvasElement
import com.fotolapor.poc.docx.CanvasGeometry
import com.fotolapor.poc.docx.CanvasElementKind
import com.fotolapor.poc.docx.CanvasTextRole
import com.fotolapor.poc.docx.CanvasTypography
import com.fotolapor.poc.docx.TemplateBodyBlock
import com.fotolapor.poc.docx.TemplateCell
import com.fotolapor.poc.docx.TemplateDocument
import com.fotolapor.poc.docx.TemplateImage
import com.fotolapor.poc.docx.TemplateLogoAlignment
import com.fotolapor.poc.docx.TokenBlock
import com.fotolapor.poc.docx.ReportFieldType
import com.fotolapor.poc.docx.TemplateFieldDefinition
import com.fotolapor.poc.report.data.ReportFieldValueCodec
import com.fotolapor.poc.docx.DOCX_PHOTO_MAPPING_SCHEMA_VERSION
import com.fotolapor.poc.docx.MAX_TEMPLATE_PHOTOS_PER_PAGE
import com.fotolapor.poc.docx.PhotoFlowCategories
import com.fotolapor.poc.docx.photoFlowPlaceholders
import com.fotolapor.poc.watermark.PhotoWatermarkConfig
import com.fotolapor.poc.docx.TEMPLATE_PHOTO_CATEGORY_SCHEMA_VERSION
import com.fotolapor.poc.docx.TEMPLATE_PHOTO_COMPOSITION_SCHEMA_VERSION
import com.fotolapor.poc.watermark.PhotoWatermarkMetadata
import com.fotolapor.poc.watermark.PhotoWatermarkStyle
import com.fotolapor.poc.report.data.PhotoCropGeometry
import com.fotolapor.poc.report.data.PhotoCropResolver
import com.fotolapor.poc.report.data.PhotoPlacementV1
import com.fotolapor.poc.watermark.ReportWatermarkSnapshot
import java.util.Locale

/** A source image reference. Dimensions are the already-oriented source dimensions. */
data class LayoutPhoto(
    val id: String,
    val category: String,
    val widthPixels: Int,
    val heightPixels: Int,
    val caption: String = "",
    val watermarkMetadata: PhotoWatermarkMetadata = PhotoWatermarkMetadata(),
    val placement: PhotoPlacementV1 = PhotoPlacementV1.DEFAULT,
    val sourceCategoryId: String? = category,
    val pairId: String? = null,
)

data class LayoutRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    init { require(left <= right && top <= bottom) }
}

enum class LayoutTextStyle { TITLE, SECTION, BODY, METADATA, CAPTION, TABLE_HEADER }

enum class LayoutAlign { LEFT, CENTER, RIGHT }

internal fun CanvasElement.toLayoutText(
    bounds: LayoutRect = LayoutRect(leftPt, topPt, rightPt, bottomPt),
): LayoutElement.Text = LayoutElement.Text(
    text = text,
    bounds = bounds,
    style = when (textRole) {
        CanvasTextRole.TITLE -> LayoutTextStyle.TITLE
        CanvasTextRole.SECTION -> LayoutTextStyle.SECTION
        CanvasTextRole.BODY -> LayoutTextStyle.BODY
        CanvasTextRole.CAPTION -> LayoutTextStyle.CAPTION
    },
    align = when (align) {
        CanvasAlign.LEFT -> LayoutAlign.LEFT
        CanvasAlign.CENTER -> LayoutAlign.CENTER
        CanvasAlign.RIGHT -> LayoutAlign.RIGHT
    },
    canvasTypography = typography,
)

sealed interface LayoutElement {
    val bounds: LayoutRect
    data class Text(
        val text: String,
        override val bounds: LayoutRect,
        val style: LayoutTextStyle = LayoutTextStyle.BODY,
        val align: LayoutAlign = LayoutAlign.LEFT,
        val canvasTypography: CanvasTypography? = null,
        val ink: Int? = null,
    ) : LayoutElement
    data class Photo(
        val photo: LayoutPhoto,
        val fitMode: FitMode,
        override val bounds: LayoutRect,
        val watermarkLines: List<String> = emptyList(),
        val cropGeometry: PhotoCropGeometry = PhotoCropResolver.resolve(
            sourceWidth = photo.widthPixels,
            sourceHeight = photo.heightPixels,
            orientationDegrees = 0,
            frameWidth = (bounds.right - bounds.left).toDouble(),
            frameHeight = (bounds.bottom - bounds.top).toDouble(),
            placement = photo.placement,
        ),
        val showBorder: Boolean? = null,
        // Captured pixels, not an empty text list, determine whether another mark is safe.
        val drawReportWatermark: Boolean = true,
    ) : LayoutElement
    data class Image(val partName: String, val bytes: ByteArray, override val bounds: LayoutRect) : LayoutElement
    data class TableCell(
        override val bounds: LayoutRect,
        val isHeader: Boolean = false,
        val headerFillColor: Int? = null,
        val showBorder: Boolean = true,
    ) : LayoutElement

    /** Background and/or outline painted behind canvas shapes and flowing note fragments. */
    data class Box(
        override val bounds: LayoutRect,
        val fillColor: Int,
        val strokeColor: Int? = null,
        val cornerRadius: Float = 0f,
    ) : LayoutElement

    /** Non-content page furniture (bands, rules) drawn behind text. */
    data class Decoration(
        val kind: DecorationKind,
        override val bounds: LayoutRect,
    ) : LayoutElement
}

enum class DecorationKind { HEADER_BAND, HEADER_RULE }

enum class FitMode { CONTAIN, COVER }

enum class LayoutPageOrigin { FLOW, OVERFLOW, MANUAL_CANVAS }

data class LayoutPage(
    val widthPoints: Float,
    val heightPoints: Float,
    val elements: List<LayoutElement>,
    val footer: LayoutRect,
    val tokens: DocumentDesignTokens = DocumentDesignTokens.V1,
    val photoWatermarkStyle: PhotoWatermarkStyle = PhotoWatermarkStyle.DEFAULT,
    val editRegions: List<LayoutEditRegion> = emptyList(),
    val showPageNumbers: Boolean = true,
    val origin: LayoutPageOrigin = LayoutPageOrigin.FLOW,
    val manualCanvasBlockId: String? = null,
)

data class LayoutEditRegion(val blockId: String, val bounds: LayoutRect)

/** Decoration-free hit regions used by the editor only. Never persisted or exported. */
data class LayoutEditOwners(
    val headerTokens: List<String>,
    val bodyBlocks: List<String>,
    val logoBlock: String?,
    val footerBlock: String? = null,
)

data class LayoutPlan(
    val pages: List<LayoutPage>,
    val reportWatermarkSnapshot: ReportWatermarkSnapshot? = null,
    val comparisonOverflowPhotoIds: List<String> = emptyList(),
    val unplacedPhotoIds: List<String> = emptyList(),
)

class LayoutException(message: String) : IllegalArgumentException(message)

internal enum class PhotoPairIssue(val userMessage: String) {
    MISSING_REQUIRED("Perbandingan foto wajib memiliki foto Sebelum dan Sesudah. Lengkapi kedua kelompok dari detail laporan."),
    AMBIGUOUS("Untuk satu perbandingan, pasangkan satu foto Sebelum dengan satu foto Sesudah dari detail laporan. Sisakan hanya satu pasangan terhubung atau gunakan Kelompok berulang."),
}

internal class PhotoPairValidationException(val issue: PhotoPairIssue) : IllegalArgumentException(issue.userMessage)

/**
 * Resolve this for each slot while the plan still knows the immutable source IDs.
 * Empty lines alone cannot distinguish a sealed/annotated raster from a user who
 * requested only a logo. No mutable ID list is retained in the resulting pages.
 */
internal fun List<LayoutElement>.withWatermarkPolicy(
    enabled: Boolean, preStampedPhotoIds: Set<String>,
): List<LayoutElement> = map { slot ->
    if (slot is LayoutElement.Photo && (!enabled || slot.photo.id in preStampedPhotoIds)) {
        slot.copy(drawReportWatermark = false)
    } else slot
}

/** Both catalog and job documents must use the same immutable historical pixels. */
internal fun ReportWatermarkSnapshot.linesForPhoto(
    photo: LayoutPhoto,
    frozen: Map<String, List<String>>,
    preStamped: Set<String>,
): List<String> = when {
    photo.id in preStamped -> emptyList()
    else -> frozen[photo.id] ?: linesFor(photo.watermarkMetadata)
}

/** Deterministic pagination over the imported template geometry. */
object LayoutPlanner {
    private const val FOOTER_HEIGHT = CanvasGeometry.FOOTER_RESERVE_PT
    private const val PHOTO_HEIGHT = 220f
    /** V2 fits more photos per page so the document does not end up half empty. */
    private const val PHOTO_HEIGHT_V2 = 168f
    private const val IMAGE_SIZE = 36f
    private const val GAP = 12f
    private const val MAX_TEXT_CHARS = 45
    private const val TABLE_PHOTO_HEIGHT = 88f
    private const val CAPTION_LINE_HEIGHT = 16f

    fun create(
        template: TemplateDocument,
        photos: List<LayoutPhoto>,
        scalarValues: Map<String, String> = emptyMap(),
        reportWatermarkOverride: PhotoWatermarkConfig? = null,
        reportFieldValues: Map<String, String> = emptyMap(),
        allowMissingRequiredComparisonSample: Boolean = false,
        editOwners: LayoutEditOwners? = null,
        frozenWatermarkLines: Map<String, List<String>> = emptyMap(),
        preStampedPhotoIds: Set<String> = emptySet(),
    ): LayoutPlan {
        if (template.unknownTokens.isNotEmpty()) throw LayoutException("Template contains unsupported placeholders")
        if (photos.any { it.id.isBlank() || it.category.isBlank() || it.widthPixels <= 0 || it.heightPixels <= 0 }) {
            throw LayoutException("Invalid photo metadata")
        }
        if (template.photosPerPage != null &&
            template.photosPerPage !in 1..MAX_TEMPLATE_PHOTOS_PER_PAGE
        ) {
            throw LayoutException("Photo count per page is outside the supported range")
        }
        if (photos.map { it.id }.toSet().size != photos.size) throw LayoutException("Photo identifiers must be unique")
        val reportFieldDefinitions = template.formFields.associateBy { it.fieldId }
        fun wrap(text: String, maxChars: Int): List<String> {
            val lines = mutableListOf<String>()
            var start = 0
            while (start < text.length) {
                var end = minOf(start + maxChars, text.length)
                if (end < text.length) {
                    val space = text.lastIndexOf(' ', end)
                    if (space > start) end = space
                }
                lines += text.substring(start, end)
                start = end
                while (start < text.length && text[start].isWhitespace()) start++
            }
            return lines
        }
        val pageWidth = template.pageWidthPoints
        val pageHeight = template.pageHeightPoints
        val margins = template.pageMargins
        val contentLeft = margins.leftPoints
        val contentRight = pageWidth - margins.rightPoints
        val bodyTop = margins.topPoints
        val footerBottom = pageHeight - margins.bottomPoints
        val reportWatermarkSnapshot = ReportWatermarkSnapshot.create(
            template.photoWatermarkDefaults,
            reportWatermarkOverride
        )
        fun watermarkLinesFor(photo: LayoutPhoto): List<String> =
            reportWatermarkSnapshot.linesForPhoto(photo, frozenWatermarkLines, preStampedPhotoIds)
        val editorial = template.editorialDesign
        val baseTokens = DocumentDesignTokens.forSchema(template.schemaVersion, template.documentPalette)
        val designTokens = editorial?.tokens(baseTokens, template.documentPalette) ?: baseTokens
        val basePhotoHeight = if (designTokens.version >= 2) PHOTO_HEIGHT_V2 else PHOTO_HEIGHT
        // Dense reports keep two gallery rows per page instead of leaving half a page empty.
        val photoHeight = if (editorial != null) {
            when {
                editorial == EditorialDesign.INSPECTION && photos.size >= 8 -> 159f
                photos.size >= 8 -> 171f
                photos.size >= 4 -> 196f
                else -> 237f
            }
        } else if (photos.size >= 8) basePhotoHeight * 0.78f else basePhotoHeight
        // Parallel main (62076ad) wrote this combination for independent custom
        // flows. Rimba inherited the flag only on catalogue copies (omitEmpty =
        // true). Never infer a renderer for ambiguous built-in pins from their SHA.
        val mainCustomFlow = template.schemaVersion == TEMPLATE_PHOTO_COMPOSITION_SCHEMA_VERSION &&
            template.photoCompositionV2 && !template.omitEmptyBuiltInSections && editorial == null
        val flowCap = if (mainCustomFlow) photoHeight * 1.5f else photoHeight
        fun flowHeight(width: Float, ratio: Float) =
            if (mainCustomFlow) minOf(width / ratio, flowCap) else photoHeight
        val footerText = template.companyFooter?.text?.lineSequence()
            ?.filter { it.isNotBlank() }
            ?.flatMap { wrap(it, maxOf(1, ((contentRight - contentLeft) / 10f).toInt())).asSequence() }
            ?.toList().orEmpty()
        val bodyFooterTop = footerBottom - FOOTER_HEIGHT
        val footerDetailLineHeight = 11f
        val footerTop = bodyFooterTop - footerDetailLineHeight * footerText.size
        val imagesByPart = template.images.associateBy { it.partName }
        if (imagesByPart.size != template.images.size ||
            template.headerImageParts.toSet().size != template.headerImageParts.size) {
            throw LayoutException("Template image references are ambiguous")
        }
        val photoFlowPlaceholders = template.photoFlowPlaceholders()
        val photoFlowMappings = template.photoFlowMappings
        val usesSelfDescribingPhotos = template.bodyBlocks.any { block ->
            block is TemplateBodyBlock.HeroGallery ||
                (block is TemplateBodyBlock.Paragraph && block.blocks.any {
                    it is TokenBlock.PhotoPair || it is TokenBlock.PhotoTimeline
                })
        }
        if (!usesSelfDescribingPhotos &&
            (photoFlowMappings.isNotEmpty() || template.schemaVersion >= DOCX_PHOTO_MAPPING_SCHEMA_VERSION) &&
            photoFlowMappings.size != photoFlowPlaceholders.size
        ) {
            throw LayoutException("Photo-flow placeholders must be mapped before preview")
        }
        if (!PhotoFlowCategories.isValidCustom(template.photoCategories) ||
            (template.photoCategories.isNotEmpty() && template.schemaVersion < TEMPLATE_PHOTO_CATEGORY_SCHEMA_VERSION)
        ) {
            throw LayoutException("Template contains invalid named photo categories")
        }
        if (photoFlowMappings.any { it.categoryId !in PhotoFlowCategories.ids(template.photoCategories) }) {
            throw LayoutException("Photo-flow mapping contains an unsupported category")
        }
        var photoFlowIndex = 0
        val alreadyPlacedPhotoIds = mutableSetOf<String>()
        fun selectedPhotosForFlow(defaultCategoryId: String): List<LayoutPhoto> {
            if (photoFlowMappings.isEmpty()) {
                return if (defaultCategoryId == "ALL") photos
                else photos.filter { it.category == defaultCategoryId }
            }
            if (photoFlowIndex >= photoFlowMappings.size) {
                throw LayoutException("Photo-flow mapping count does not match placeholders")
            }
            val mapping = photoFlowMappings[photoFlowIndex++]
            val selected = if (mapping.categoryId == "ALL") photos
            else photos.filter { it.category == mapping.categoryId }
            if (mapping.allowRepeat) {
                alreadyPlacedPhotoIds += selected.map { it.id }
                return selected
            }
            return selected.filter { alreadyPlacedPhotoIds.add(it.id) }
        }
        fun imageFor(partName: String): TemplateImage =
            imagesByPart[partName] ?: throw LayoutException("Template image data is missing")
        if (!pageWidth.isFinite() || !pageHeight.isFinite() ||
            !contentLeft.isFinite() || !contentRight.isFinite() || !bodyTop.isFinite() ||
            !footerTop.isFinite() || !footerBottom.isFinite() ||
            contentLeft < 0f || contentRight > pageWidth || contentRight <= contentLeft ||
            bodyTop < 0f || footerBottom > pageHeight || footerTop <= bodyTop) {
            throw LayoutException("Template page geometry is invalid")
        }
        val headerElements = mutableListOf<LayoutElement>()
        val logo = template.logoSettings
        val hasHeaderImages = template.headerImageParts.isNotEmpty()
        val contentWidth = contentRight - contentLeft
        val logoSize = logo?.size?.points?.coerceAtMost(contentWidth) ?: IMAGE_SIZE
        val logoAlignment = logo?.alignment ?: TemplateLogoAlignment.LEFT
        val logoLeft = when (logoAlignment) {
            TemplateLogoAlignment.LEFT -> contentLeft
            TemplateLogoAlignment.CENTER -> contentLeft + (contentWidth - logoSize) / 2f
            TemplateLogoAlignment.RIGHT -> contentRight - logoSize
        }
        val stackedLogo = hasHeaderImages && logo != null &&
            (logoAlignment == TemplateLogoAlignment.CENTER || logoSize + GAP >= contentWidth)
        var imageTop = bodyTop
        val elementOwners = if (editOwners != null) java.util.IdentityHashMap<LayoutElement, String>() else null
        template.headerImageParts.forEach { partName ->
            val image = imageFor(partName)
            headerElements += LayoutElement.Image(image.partName, image.bytes,
                LayoutRect(logoLeft, imageTop, logoLeft + logoSize, imageTop + logoSize))
            editOwners?.logoBlock?.let { elementOwners?.put(headerElements.last(), it) }
            imageTop += logoSize + 6f
        }
        val headerTextLeft = if (hasHeaderImages && !stackedLogo && logoAlignment == TemplateLogoAlignment.LEFT)
            logoLeft + logoSize + GAP else contentLeft
        val headerTextRight = if (hasHeaderImages && !stackedLogo && logoAlignment == TemplateLogoAlignment.RIGHT)
            logoLeft - GAP else contentRight
        var headerTextTop = if (stackedLogo && template.headerBlocks.isNotEmpty()) imageTop - 6f + GAP else bodyTop
        val headerMaxChars = maxOf(1, minOf(MAX_TEXT_CHARS, ((headerTextRight - headerTextLeft) / 6f).toInt()))
        template.headerBlocks.forEachIndexed { index, block ->
            val text = when (block) {
                is TokenBlock.Text -> block.value
                is TokenBlock.Scalar -> scalarValues[block.name].orEmpty()
                is TokenBlock.ReportField -> reportFieldValues[block.fieldId].orEmpty()
                else -> throw LayoutException("Photo blocks are not supported in page headers")
            }
            val style = when (template.headingRoles[index]) {
                com.fotolapor.poc.docx.PageHeadingRole.TITLE -> LayoutTextStyle.TITLE
                com.fotolapor.poc.docx.PageHeadingRole.SECTION -> LayoutTextStyle.SECTION
                com.fotolapor.poc.docx.PageHeadingRole.PLAIN -> LayoutTextStyle.BODY
                null -> when (block) {
                    is TokenBlock.Scalar -> if (block.name == "JUDUL") LayoutTextStyle.TITLE else LayoutTextStyle.METADATA
                    is TokenBlock.Text -> if (text.startsWith("LAPORAN", ignoreCase = true)) {
                        LayoutTextStyle.TITLE
                    } else {
                        LayoutTextStyle.METADATA
                    }
                    else -> LayoutTextStyle.METADATA
                }
            }
            val lineHeight = if (style == LayoutTextStyle.TITLE) 28f else 18f
            val maxChars = if (template.headingRoles[index] == null) headerMaxChars else {
                maxOf(1, ((headerTextRight - headerTextLeft) / (designTokens.size(style) * 1.1f)).toInt())
            }
            wrap(text, maxChars).forEach { line ->
                headerElements += LayoutElement.Text(
                    line,
                    LayoutRect(headerTextLeft, headerTextTop, headerTextRight, headerTextTop + lineHeight),
                    style,
                )
                editOwners?.headerTokens?.getOrNull(index)?.let { elementOwners?.put(headerElements.last(), it) }
                headerTextTop += lineHeight
            }
            if (text.isNotEmpty()) headerTextTop += 4f
        }
        // The large cover and compact running title are generated from the user's actual title.
        // A custom logo or an edited multi-token masthead keeps its own explicit header geometry.
        val cover = editorial?.takeIf {
            !hasHeaderImages && contentWidth >= 300f && template.headerBlocks == listOf(TokenBlock.Scalar("JUDUL")) &&
                template.headingRoles.isEmpty()
        }
        val continuationHeader = if (cover != null) {
            val titleWidth = contentWidth - if (cover.centered) 78f else 112f
            val title = editorialLines(scalarValues["JUDUL"].orEmpty(), titleWidth, designTokens.titleSize)
            fun header(continued: Boolean) = cover.masthead(
                title, contentLeft, bodyTop, contentRight, designTokens, template.documentPalette, continued,
            ).also { elements ->
                editOwners?.headerTokens?.firstOrNull()?.let { id ->
                    elements.forEach { elementOwners?.put(it, id) }
                }
            }
            headerElements.clear()
            headerElements += header(false)
            header(true)
        } else headerElements
        var contentStartY = when {
            headerElements.isEmpty() -> bodyTop
            cover != null -> headerElements.maxOf { it.bounds.bottom } + GAP
            else -> maxOf(imageTop - 6f, headerTextTop) + GAP
        }
        if (contentStartY >= footerTop) throw LayoutException("Header exceeds page body bounds")
        val pages = mutableListOf<MutableList<LayoutElement>>()
        var manualPageOwners: MutableMap<Int, String?>? = null
        var page = mutableListOf<LayoutElement>()
        var cursor = contentStartY
        var pagePhotoCount = 0
        fun newPage(keepHeadingWith: Float? = null) {
            val next = mutableListOf<LayoutElement>()
            if (cover != null && (page.isNotEmpty() || pages.isNotEmpty())) {
                contentStartY = continuationHeader.maxOf { it.bounds.bottom } + GAP
            }
            cursor = if (editorial != null && keepHeadingWith != null) {
                page.carryEditorialHeading(
                    cursor, contentStartY, footerTop - contentStartY - keepHeadingWith, elementOwners, next,
                )
            } else contentStartY
            if (page.isNotEmpty()) pages += page
            page = next
            pagePhotoCount = 0
        }
        fun addLine(line: String, height: Float = 22f, gap: Float = GAP) {
            if (line.isEmpty()) return
            if (cursor + height > footerTop) newPage()
            val isHeading = line.any(Char::isLetter) && line == line.uppercase(Locale.ROOT)
            val accent = editorial != null && isHeading
            val centered = accent && editorial?.centered == true
            if (accent) {
                page += LayoutElement.Box(LayoutRect(contentLeft, cursor + 2f, contentLeft + 5f, cursor + height - 2f),
                    designTokens.sectionColor, cornerRadius = 2.5f)
            }
            page += LayoutElement.Text(
                line,
                LayoutRect(if (accent && !centered) contentLeft + 13f else contentLeft, cursor, contentRight, cursor + height),
                if (isHeading) LayoutTextStyle.SECTION else LayoutTextStyle.BODY,
                align = if (centered) LayoutAlign.CENTER else LayoutAlign.LEFT,
            )
            cursor += height + gap
        }
        fun addText(text: String) {
            var paragraphStart = 0
            while (paragraphStart < text.length) {
                val newline = text.indexOf('\n', paragraphStart).let { if (it < 0) text.length else it }
                val paragraphLines = mutableListOf<String>()
                var lineStart = paragraphStart
                while (lineStart < newline) {
                    var lineEnd = minOf(lineStart + MAX_TEXT_CHARS, newline)
                    if (lineEnd < newline) {
                        val space = text.lastIndexOf(' ', lineEnd)
                        if (space > lineStart) lineEnd = space
                    }
                    paragraphLines += text.substring(lineStart, lineEnd)
                    lineStart = lineEnd
                    while (lineStart < newline && text[lineStart].isWhitespace()) lineStart++
                }
                // Keep a short paragraph together: an orphan last line on a near-empty page
                // reads worse than a small gap before the page break.
                val paragraphHeight = paragraphLines.sumOf { 17.0 }.toFloat() +
                    GAP * (paragraphLines.size - 1).coerceAtLeast(0)
                if (paragraphLines.isNotEmpty() &&
                    cursor + paragraphHeight > footerTop &&
                    paragraphHeight <= footerTop - contentStartY &&
                    page.isNotEmpty()
                ) {
                    newPage()
                }
                paragraphLines.forEachIndexed { lineIndex, line ->
                    addLine(line, 17f, if (lineIndex == paragraphLines.lastIndex) GAP else 0f)
                }
                paragraphStart = newline + 1
            }
        }
        fun addNote(text: String, appearance: com.fotolapor.poc.docx.TemplateNoteAppearance) {
            if (text.isEmpty()) return
            val framed = appearance.showBorder || appearance.showBackground
            val padding = if (framed) 8f else 0f
            val lineHeight = maxOf(17f, designTokens.bodySize + 6f)
            val width = contentWidth - padding * 2
            if (width <= 0f || contentStartY + lineHeight + padding * 2 > footerTop) {
                throw LayoutException("Note cannot fit the page body")
            }
            // The shared planner does not depend on platform font measurement.
            val lineCapacity = maxOf(1, (width / (designTokens.bodySize * 1.25f)).toInt())
            var firstLine = -1
            var fragmentTop = 0f
            fun finishFragment() {
                if (firstLine < 0) return
                cursor += padding
                if (framed) {
                    page.add(firstLine, LayoutElement.Box(
                        bounds = LayoutRect(contentLeft, fragmentTop, contentRight, cursor),
                        fillColor = if (appearance.showBackground) designTokens.tableHeaderFill else 0,
                        strokeColor = designTokens.cellBorder.takeIf { appearance.showBorder },
                    ))
                }
                firstLine = -1
            }
            fun addNoteLine(line: String) {
                val inset = if (firstLine < 0) padding * 2 else padding
                if (cursor + lineHeight + inset > footerTop) {
                    finishFragment()
                    newPage()
                }
                if (firstLine < 0) {
                    firstLine = page.size
                    fragmentTop = cursor
                    cursor += padding
                }
                page += LayoutElement.Text(line, LayoutRect(
                    contentLeft + padding, cursor, contentRight - padding, cursor + lineHeight,
                ))
                cursor += lineHeight
            }
            for (paragraph in text.lineSequence()) {
                if (paragraph.isEmpty()) addNoteLine("")
                var start = 0
                while (start < paragraph.length) {
                    var end = start
                    var wordBreak = start
                    var remaining = lineCapacity
                    while (end < paragraph.length && remaining-- > 0) {
                        val point = paragraph.codePointAt(end)
                        end += Character.charCount(point)
                        if (Character.isWhitespace(point)) wordBreak = end
                    }
                    if (end < paragraph.length && wordBreak > start) end = wordBreak
                    addNoteLine(paragraph.substring(start, end))
                    start = end
                }
            }
            finishFragment()
            cursor += GAP
        }

        fun photoCaptionLines(value: String, width: Float): List<String> = when {
            editorial == null -> wrap(value, maxOf(1, minOf(MAX_TEXT_CHARS, (width / 6f).toInt())))
            value.isEmpty() -> emptyList()
            else -> editorialLines(value, width, designTokens.size(LayoutTextStyle.CAPTION))
        }
        // Continue in the same columns. Do not redraw a sealed photo or silently truncate a caption.
        fun continueCaptions(
            captions: List<List<String>>, firstOffset: Int, rowLeft: Float,
            width: Float, gap: Float, label: (Int) -> String,
        ) {
            var offset = firstOffset
            val count = captions.maxOfOrNull { it.size } ?: 0
            val labelHeight = if (editorial == null) 0f else 21f
            while (offset < count) {
                newPage()
                val available = ((footerTop - contentStartY - labelHeight) / CAPTION_LINE_HEIGHT).toInt()
                if (available <= 0) throw LayoutException("Photo caption exceeds page body bounds")
                val end = minOf(count, offset + available)
                for (column in captions.indices) {
                    val lines = captions[column]
                    if (offset >= lines.size) continue
                    val left = rowLeft + column * (width + gap)
                    val right = minOf(left + width, contentRight)
                    if (editorial != null) {
                        page += LayoutElement.Text("${label(column)} (lanjutan)",
                            LayoutRect(left, cursor, right, cursor + 16f), LayoutTextStyle.TABLE_HEADER)
                    }
                    for (index in offset until minOf(end, lines.size)) {
                        val top = cursor + labelHeight + (index - offset) * CAPTION_LINE_HEIGHT
                        page += LayoutElement.Text(lines[index], LayoutRect(left, top, right, top + CAPTION_LINE_HEIGHT),
                            LayoutTextStyle.CAPTION)
                    }
                }
                cursor += labelHeight + (end - offset) * CAPTION_LINE_HEIGHT + gap
                offset = end
            }
        }
        fun unstyledRatio(row: List<LayoutPhoto>): Float {
            val portraitShare = row.count { it.heightPixels > it.widthPixels }.toFloat() / row.size.coerceAtLeast(1)
            return when {
                portraitShare >= 0.6f -> 3f / 4f
                portraitShare <= 0.2f -> 4f / 3f
                else -> 1f
            }
        }
        fun addPhotos(items: List<LayoutPhoto>, columns: Int, style: com.fotolapor.poc.docx.PhotoGridStyle? = null) {
            if (columns !in 1..4) throw LayoutException("Grid column count is outside the supported range")
            val gap = style?.gapPoints?.toFloat() ?: GAP
            val availableWidth = (contentRight - contentLeft - gap * (columns - 1)) / columns
            val ratio = style?.aspectRatio?.widthOverHeight ?: 1f
            val cellWidth = if (style == null) availableWidth else minOf(availableWidth, style.size.maxHeightPoints * ratio)
            if (cellWidth <= 0f) throw LayoutException("Photo grid spacing exceeds page body width")
            val frameHeight = if (style == null) flowCap else cellWidth / ratio
            val firstPageCaptionLines = when {
                style == null && !template.photoCompositionV2 -> Int.MAX_VALUE
                else -> {
                    val captionGap = if (style == null) 8f else 0f
                    ((footerTop - contentStartY - frameHeight - captionGap) / CAPTION_LINE_HEIGHT)
                        .toInt().coerceAtLeast(0)
                }
            }
            var nextIndex = 0
            while (nextIndex < items.size) {
                val pageLimit = template.photosPerPage
                if (pageLimit != null && pagePhotoCount >= pageLimit) newPage()
                fun rowCapacity(): Int {
                    val available = pageLimit?.minus(pagePhotoCount) ?: columns
                    return minOf(columns, available, items.size - nextIndex)
                }
                var count = rowCapacity()
                if (count <= 0) {
                    newPage()
                    count = rowCapacity()
                }
                var row = items.subList(nextIndex, nextIndex + count)

                // Portrait photography in a landscape frame leaves large empty bands.
                // Pick the frame ratio from the row's own orientation mix, keeping the
                // template ratio as the upper bound for the cell width.
                fun frameFor(photos: List<LayoutPhoto>): Triple<Float, Float, Float> {
                    // An explicit template style always wins: the template author chose it.
                    val ratio = style?.aspectRatio?.widthOverHeight ?: unstyledRatio(photos)
                    if (style != null) {
                        val width = minOf(availableWidth, style.size.maxHeightPoints * ratio)
                        return Triple(width, width / ratio, ratio)
                    }
                    // Built-in (unstyled) grids must use the computed ratio for the
                    // actual frame. The frame is the box the photo fit into under
                    // the historical height budget (photoHeight, which design
                    // tokens tighten in V2), so visible photo sizes are unchanged
                    // while bounds now carry the honest aspect ratio.
                    val width = minOf(availableWidth, flowHeight(availableWidth, ratio) * ratio)
                    return Triple(width, width / ratio, ratio)
                }

                var (rowCellWidth, rowFrameHeight, _) = frameFor(row)
                fun metrics(photos: List<LayoutPhoto>): Pair<List<List<String>>, Float> {
                    val captions = photos.mapIndexed { index, photo ->
                        val caption = if (style?.showCaption == false) "" else photo.caption
                        val text = if (style?.showNumber == true) "${nextIndex + index + 1}. $caption".trimEnd() else caption
                        photoCaptionLines(text, rowCellWidth)
                    }
                    val captionLines = minOf(firstPageCaptionLines, captions.maxOfOrNull { it.size } ?: 0)
                    val rowHeight = rowFrameHeight + captionLines * CAPTION_LINE_HEIGHT +
                        if (style != null) 0f else if (captionLines > 0) 8f else 12f
                    return captions to rowHeight
                }
                var (captions, rowHeight) = metrics(row)
                if (rowHeight > footerTop - contentStartY) {
                    throw LayoutException("Photo row exceeds page body bounds")
                }
                if (cursor + rowHeight > footerTop) {
                    newPage(rowHeight)
                    count = rowCapacity()
                    row = items.subList(nextIndex, nextIndex + count)
                    frameFor(row).let { (w, h, _) -> rowCellWidth = w; rowFrameHeight = h }
                    val freshPageMetrics = metrics(row)
                    captions = freshPageMetrics.first
                    rowHeight = freshPageMetrics.second
                    if (rowHeight > footerTop - contentStartY) {
                        throw LayoutException("Photo row exceeds page body bounds")
                    }
                }
                val rowTotalWidth = row.size * rowCellWidth + (row.size - 1).coerceAtLeast(0) * gap
                val rowStartX = contentLeft +
                    maxOf(0f, (contentRight - contentLeft - rowTotalWidth) / 2f)
                row.forEachIndexed { index, photo ->
                    val x = rowStartX + index * (rowCellWidth + gap)
                    // fraction past the right margin, which the bounds check rejects. Clamp so a
                    // full row always ends exactly on the content edge.
                    val right = minOf(x + rowCellWidth, contentRight)
                    page += LayoutElement.Photo(
                        photo,
                        FitMode.valueOf(photo.placement.fitMode.name),
                        LayoutRect(x, cursor, right, cursor + rowFrameHeight),
                        watermarkLinesFor(photo),
                        showBorder = style?.showBorder,
                    )
                    val lines = captions[index]
                    for (lineIndex in 0 until minOf(lines.size, firstPageCaptionLines)) {
                        val top = cursor + rowFrameHeight + lineIndex * CAPTION_LINE_HEIGHT
                        page += LayoutElement.Text(
                            lines[lineIndex],
                            LayoutRect(x, top, right, top + CAPTION_LINE_HEIGHT),
                            LayoutTextStyle.CAPTION,
                        )
                    }
                }
                pagePhotoCount += row.size
                nextIndex += row.size
                cursor += rowHeight + gap
                continueCaptions(captions, firstPageCaptionLines, rowStartX, rowCellWidth, gap) { column ->
                    "Foto ${nextIndex - row.size + column + 1}"
                }
            }
        }
        fun addPhotoTimeline(items: List<LayoutPhoto>, columns: Int) {
            if (items.isEmpty()) return
            val grouped = items.groupBy { it.watermarkMetadata.date?.takeIf(String::isNotBlank) ?: "TANPA TANGGAL" }
                .toSortedMap()
            grouped.forEach { (dateLabel, dayPhotos) ->
                if (cursor + photoHeight + 40f > footerTop && page.isNotEmpty()) newPage(photoHeight + 40f)
                addText(if (editorial == null) "TANGGAL $dateLabel" else "TANGGAL ${dateLabel.uppercase(Locale.ROOT)}")
                cursor += 4f
                addPhotos(dayPhotos, columns)
            }
        }
        var comparisonOverflowCandidates: MutableSet<String>? = null
        fun studioComparisonRows(token: TokenBlock.PhotoPair): List<Pair<LayoutPhoto?, LayoutPhoto?>> {
            if (token.leftCategory != "BEFORE" || token.rightCategory != "AFTER") {
                throw LayoutException("Comparison photos require fixed BEFORE and AFTER categories")
            }
            if (photoFlowMappings.isNotEmpty()) {
                photoFlowIndex += 2
                if (photoFlowIndex > photoFlowMappings.size) {
                    throw LayoutException("Photo-flow mapping count does not match placeholders")
                }
            }
            // A generic gallery placed earlier must not take away evidence from the comparison.
            val before = photos.filter { it.category == token.leftCategory }
            val after = photos.filter { it.category == token.rightCategory }
            if (token.pairRequired && (before.isEmpty() || after.isEmpty()) &&
                !allowMissingRequiredComparisonSample
            ) {
                throw PhotoPairValidationException(PhotoPairIssue.MISSING_REQUIRED)
            }
            if (token.pairRepeat) {
                before.forEach { alreadyPlacedPhotoIds.add(it.id) }
                after.forEach { alreadyPlacedPhotoIds.add(it.id) }
                // These are independent columns; the row position does not establish a relation.
                return List(maxOf(before.size, after.size)) { index ->
                    before.getOrNull(index) to after.getOrNull(index)
                }
            }
            val selected = if (before.isEmpty() || after.isEmpty()) {
                before.firstOrNull() to after.firstOrNull()
            } else {
                val afterById = after.filter { it.pairId != null }.groupBy { it.pairId }
                var linked: Pair<LayoutPhoto, LayoutPhoto>? = null
                for (left in before) {
                    val matching = afterById[left.pairId] ?: continue
                    if (linked != null || matching.size != 1) {
                        throw PhotoPairValidationException(PhotoPairIssue.AMBIGUOUS)
                    }
                    linked = left to matching.single()
                }
                linked ?: if (before.size == 1 && after.size == 1 &&
                    before.single().pairId == null && after.single().pairId == null
                ) {
                    before.single() to after.single()
                } else {
                    throw PhotoPairValidationException(PhotoPairIssue.AMBIGUOUS)
                }
            }
            selected.first?.let { alreadyPlacedPhotoIds.add(it.id) }
            selected.second?.let { alreadyPlacedPhotoIds.add(it.id) }
            if (before.size > 1 || after.size > 1) {
                val candidates = comparisonOverflowCandidates ?: mutableSetOf<String>().also {
                    comparisonOverflowCandidates = it
                }
                before.forEach { if (it.id != selected.first?.id) candidates += it.id }
                after.forEach { if (it.id != selected.second?.id) candidates += it.id }
            }
            return if (selected.first == null && selected.second == null) emptyList() else listOf(selected)
        }
        fun legacyPairRows(token: TokenBlock.PhotoPair): List<Pair<LayoutPhoto?, LayoutPhoto?>> {
            val leftFlow = selectedPhotosForFlow(token.leftCategory)
            val rightFlow = selectedPhotosForFlow(token.rightCategory)
            val pairIdRows = mutableListOf<Pair<LayoutPhoto?, LayoutPhoto?>>()
            if (leftFlow.any { it.pairId != null } || rightFlow.any { it.pairId != null }) {
                val leftByPair = leftFlow.filter { it.pairId != null }.groupBy { it.pairId }
                val rightByPair = rightFlow.filter { it.pairId != null }.groupBy { it.pairId }
                val orderedPairIds = LinkedHashSet<String>()
                leftFlow.forEach { photo -> photo.pairId?.let(orderedPairIds::add) }
                rightFlow.forEach { photo -> photo.pairId?.let(orderedPairIds::add) }
                orderedPairIds.forEach { id ->
                    pairIdRows += leftByPair[id]?.firstOrNull() to rightByPair[id]?.firstOrNull()
                }
                val unpairedLeft = leftFlow.filter { it.pairId == null }
                val unpairedRight = rightFlow.filter { it.pairId == null }
                for (index in 0 until maxOf(unpairedLeft.size, unpairedRight.size)) {
                    pairIdRows += unpairedLeft.getOrNull(index) to unpairedRight.getOrNull(index)
                }
            } else {
                for (index in 0 until maxOf(leftFlow.size, rightFlow.size)) {
                    pairIdRows += leftFlow.getOrNull(index) to rightFlow.getOrNull(index)
                }
            }
            return pairIdRows
        }
        fun addPhotoPair(token: TokenBlock.PhotoPair) {
            val pairIdRows = if (token.usesStudioRules) studioComparisonRows(token) else legacyPairRows(token)
            val missingLabel = if (token.usesStudioRules) "Belum ada foto" else "Belum tersedia"
            val showPairNumbers = !token.usesStudioRules && pairIdRows.size > 1
            val pairCount = pairIdRows.size
            val cellWidth = (contentRight - contentLeft - GAP) / 2f
            val labelHeight = if (editorial == null) 13f else 21f
            if (pairCount == 0) {
                val cellHeight = 40f
                val rowHeight = labelHeight + 4f + cellHeight + GAP
                if (rowHeight > footerTop - contentStartY) {
                    throw LayoutException("Photo pair exceeds page body bounds")
                }
                if (cursor + rowHeight > footerTop && page.isNotEmpty()) newPage(rowHeight)
                listOf("SEBELUM", "SESUDAH").forEachIndexed { index, label ->
                    val left = contentLeft + index * (cellWidth + GAP)
                    val right = left + cellWidth
                    page.addComparisonLabel(label, LayoutRect(left, cursor, right, cursor + labelHeight),
                        designTokens, before = index == 0)
                    page += LayoutElement.Text(
                        missingLabel,
                        LayoutRect(left, cursor + labelHeight + 4f, right, cursor + labelHeight + 4f + cellHeight),
                        LayoutTextStyle.BODY,
                    )
                }
                cursor += rowHeight
                return
            }
            for (pairIndex in 0 until pairCount) {
                val cells = listOf(pairIdRows[pairIndex].first, pairIdRows[pairIndex].second)
                var bestLines = 0
                val captions = cells.map { photo ->
                    if (photo == null) emptyList()
                    else photoCaptionLines(photo.caption, cellWidth).also {
                        bestLines = maxOf(bestLines, it.size)
                    }
                }
                val pairLabelHeight = if (!showPairNumbers) 0f else if (editorial == null) 14f else 20f
                val fixed = pairLabelHeight + labelHeight + 4f + photoHeight + GAP
                val linesOnPhotoPage = if (editorial == null) bestLines else {
                    // Keep both images on one page and carry only their captions to the next.
                    val capacity = ((footerTop - contentStartY - fixed - 6f - 30f) / CAPTION_LINE_HEIGHT).toInt()
                    minOf(bestLines, capacity.coerceAtLeast(0))
                }
                val captionBand = if (linesOnPhotoPage > 0) 6f + linesOnPhotoPage * CAPTION_LINE_HEIGHT else 0f
                val rowHeight = fixed + captionBand
                if (rowHeight > footerTop - contentStartY) {
                    throw LayoutException("Photo pair exceeds page body bounds")
                }
                if (cursor + rowHeight > footerTop && page.isNotEmpty()) newPage(rowHeight)
                if (showPairNumbers) {
                    page += LayoutElement.Text(
                        "PASANGAN ${pairIndex + 1}",
                        LayoutRect(contentLeft, cursor, contentRight, cursor + pairLabelHeight),
                        LayoutTextStyle.SECTION,
                    )
                }
                val rowTop = cursor + pairLabelHeight
                cells.forEachIndexed { index, photo ->
                    if (photo == null && token.usesStudioRules && token.pairRepeat && pairIndex > 0) {
                        return@forEachIndexed
                    }
                    val left = contentLeft + index * (cellWidth + GAP)
                    val right = left + cellWidth
                    val label = if (index == 0) "SEBELUM" else "SESUDAH"
                    page.addComparisonLabel(label, LayoutRect(left, rowTop, right, rowTop + labelHeight),
                        designTokens, before = index == 0)
                    if (photo != null) {
                        page += LayoutElement.Photo(
                            photo,
                            FitMode.valueOf(photo.placement.fitMode.name),
                            LayoutRect(left, rowTop + labelHeight + 4f, right, rowTop + labelHeight + 4f + photoHeight),
                            watermarkLinesFor(photo),
                        )
                    } else {
                        page += LayoutElement.Text(
                            missingLabel,
                            LayoutRect(left, rowTop + labelHeight + 4f, right, rowTop + labelHeight + 4f + 40f),
                            LayoutTextStyle.BODY,
                        )
                    }
                    captions[index].take(linesOnPhotoPage).forEachIndexed { lineIndex, line ->
                        val top = rowTop + labelHeight + 4f + photoHeight + lineIndex * CAPTION_LINE_HEIGHT
                        page += LayoutElement.Text(
                            line,
                            LayoutRect(left, top, right, top + CAPTION_LINE_HEIGHT),
                            LayoutTextStyle.CAPTION,
                        )
                    }
                }
                cursor += rowHeight
                continueCaptions(captions, linesOnPhotoPage, contentLeft, cellWidth, GAP) { index ->
                    val side = if (index == 0) "Sebelum" else "Sesudah"
                    "Pasangan ${pairIndex + 1} / $side"
                }
            }
        }
        fun imageSize(block: TokenBlock.InlineImage, maxWidth: Float, maxHeight: Float): Pair<Float, Float> {
            if (!block.widthPoints.isFinite() || !block.heightPoints.isFinite() ||
                block.widthPoints <= 0f || block.heightPoints <= 0f ||
                !maxWidth.isFinite() || !maxHeight.isFinite() || maxWidth <= 0f || maxHeight <= 0f) {
                throw LayoutException("Template inline image geometry is invalid")
            }
            val scale = minOf(1f, maxWidth / block.widthPoints, maxHeight / block.heightPoints)
            val width = block.widthPoints * scale
            val height = block.heightPoints * scale
            if (!width.isFinite() || !height.isFinite() || width <= 0f || height <= 0f) {
                throw LayoutException("Template inline image cannot fit the page")
            }
            return width to height
        }

        data class CellFlowItem(
            val text: String? = null,
            val image: TokenBlock.InlineImage? = null,
            val photos: List<LayoutPhoto>? = null,
            val photoOffset: Int = 0
        )
        data class CellContent(val flow: List<CellFlowItem>, val photoCount: Int)
        data class CellRenderItem(
            val lines: List<String>,
            val image: TokenBlock.InlineImage? = null,
            val photo: LayoutPhoto? = null,
            val imageWidth: Float = 0f,
            val height: Float,
            val textStyle: LayoutTextStyle = LayoutTextStyle.BODY,
        )
        fun contentFor(cell: TemplateCell): CellContent {
            val flow = mutableListOf<CellFlowItem>()
            var photoCount = 0
            fun appendText(value: String) {
                if (value.isEmpty()) return
                val last = flow.lastOrNull()
                if (last?.text != null) {
                    flow[flow.lastIndex] = CellFlowItem(text = last.text + value)
                } else {
                    flow += CellFlowItem(text = value)
                }
            }
            fun appendPhotos(selected: List<LayoutPhoto>) {
                if (selected.isEmpty()) return
                flow += CellFlowItem(photos = selected, photoOffset = photoCount)
                photoCount += selected.size
            }
            cell.paragraphs.forEachIndexed { paragraphIndex, paragraph ->
                if (paragraphIndex > 0) appendText("\n")
                paragraph.forEach { block ->
                    when (block) {
                        is TokenBlock.Text -> appendText(block.value)
                        is TokenBlock.Scalar -> appendText(scalarValues[block.name].orEmpty())
                        is TokenBlock.ReportField -> appendText(reportFieldValues[block.fieldId].orEmpty())
                        TokenBlock.PhotoList -> appendPhotos(selectedPhotosForFlow("LIST"))
                        is TokenBlock.PhotoCategory ->
                            appendPhotos(selectedPhotosForFlow(block.category))
                        is TokenBlock.PhotoGrid ->
                            throw LayoutException("Photo grids inside table cells are not supported")
                        is TokenBlock.PhotoPair ->
                            throw LayoutException("Photo pairs inside table cells are not supported")
                        is TokenBlock.PhotoTimeline ->
                            throw LayoutException("Photo timelines inside table cells are not supported")
                        is TokenBlock.InlineImage -> flow += CellFlowItem(image = block)
                    }
                }
            }
            return CellContent(flow, photoCount)
        }
        fun wrappedLines(text: String, maxChars: Int): List<String> =
            text.split('\n').flatMap { wrap(it, maxChars) }
        fun rowIsEmptyDynamic(row: List<TemplateCell>): Boolean {
            val dynamicValues = mutableListOf<Boolean>()
            row.forEach { cell ->
                cell.paragraphs.forEach { paragraph ->
                    paragraph.forEach { token ->
                        when (token) {
                            is TokenBlock.Scalar ->
                                dynamicValues += scalarValues[token.name].orEmpty().isNotBlank()
                            is TokenBlock.ReportField ->
                                dynamicValues += reportFieldValues[token.fieldId].orEmpty().isNotBlank()
                            else -> Unit
                        }
                    }
                }
            }
            return dynamicValues.isNotEmpty() && dynamicValues.none { it }
        }
        fun addTable(
            table: TemplateBodyBlock.Table, caption: String = "", repeatHeader: Boolean = false,
            showBorders: Boolean = true, hasHeader: Boolean = true,
            keepEmptyHeader: Boolean = false,
            columnWeights: List<Int>? = null,
            headerFillColor: Int? = null,
            columnAlignments: List<LayoutAlign>? = null,
            minimumRowHeight: Float = com.fotolapor.poc.docx.DEFAULT_TABLE_ROW_HEIGHT_POINTS.toFloat(),
        ) {
            if (table.rows.isEmpty()) throw LayoutException("Template table has no rows")
            val rows = table.rows.filterIndexed { index, row ->
                index == 0 || !rowIsEmptyDynamic(row)
            }
            val headerOnlyHasVisuals = rows.firstOrNull()?.any { cell ->
                cell.paragraphs.any { paragraph ->
                    paragraph.any { token ->
                        token is TokenBlock.PhotoCategory || token is TokenBlock.PhotoList ||
                            token is TokenBlock.PhotoGrid || token is TokenBlock.InlineImage
                    }
                }
            } == true
            if (hasHeader && rows.size <= 1 && !keepEmptyHeader && !headerOnlyHasVisuals) return
            val columnCount = rows.maxOf { it.size }
            if (columnCount !in 1..8 || rows.any { it.isEmpty() || it.size > columnCount }) {
                throw LayoutException("Template table has unsupported column count")
            }
            val width = contentRight - contentLeft
            val edges = if (columnWeights == null) null else FloatArray(columnCount + 1).also {
                val total = columnWeights.sum()
                var weight = 0
                for (column in 0 until columnCount) {
                    weight += columnWeights[column]
                    it[column + 1] = if (column == columnCount - 1) width else width * weight / total
                }
            }
            val defaultWidth = width / columnCount
            var headerPage: List<LayoutElement>? = null
            var headerStart = 0
            var headerEnd = 0
            var headerTop = 0f
            var headerHeight = 0f
            rows.forEachIndexed { rowIndex, sourceRow ->
                val isHeader = hasHeader && rowIndex == 0
                val contents = sourceRow.map(::contentFor) +
                    List(columnCount - sourceRow.size) { CellContent(emptyList(), 0) }
                val photoRowCount = contents.maxOf { it.photoCount }.coerceAtLeast(1)
                repeat(photoRowCount) { photoIndex ->
                    val flowItemsByColumn = contents.mapIndexed { column, content ->
                        val cellWidth = if (edges == null) defaultWidth else edges[column + 1] - edges[column]
                        val maxChars = maxOf(1, ((cellWidth - 12f) / 6f).toInt())
                        content.flow.mapNotNull { item ->
                            when {
                                item.text != null -> {
                                    val lines = wrappedLines(item.text, maxChars)
                                    if (lines.isEmpty()) null else CellRenderItem(
                                        lines = lines,
                                        height = lines.size * 16f,
                                        textStyle = if (isHeader) LayoutTextStyle.TABLE_HEADER else LayoutTextStyle.BODY,
                                    )
                                }
                                item.image != null -> {
                                    val (imageWidth, imageHeight) = imageSize(
                                        item.image,
                                        cellWidth - 10f,
                                        footerTop - contentStartY
                                    )
                                    CellRenderItem(
                                        lines = emptyList(),
                                        image = item.image,
                                        imageWidth = imageWidth,
                                        height = imageHeight
                                    )
                                }
                                item.photos != null -> {
                                    val photo = item.photos.getOrNull(photoIndex - item.photoOffset)
                                        ?: return@mapNotNull null
                                    val captions = wrappedLines(photo.caption, maxChars)
                                    CellRenderItem(
                                        lines = captions,
                                        photo = photo,
                                        height = TABLE_PHOTO_HEIGHT +
                                            captions.size * CAPTION_LINE_HEIGHT
                                    )
                                }
                                else -> throw LayoutException("Invalid table content")
                            }
                        }
                    }
                    val rowPhotoCount = flowItemsByColumn.sumOf { items ->
                        items.count { it.photo != null }
                    }
                    template.photosPerPage?.let { limit ->
                        if (rowPhotoCount > limit) {
                            throw LayoutException("Table photo row exceeds the per-page photo limit")
                        }
                        if (pagePhotoCount + rowPhotoCount > limit) newPage()
                    }
                    val flowHeights = flowItemsByColumn.map { items ->
                        items.sumOf { it.height.toDouble() }.toFloat() +
                            maxOf(0, items.size - 1) * 4f
                    }
                    val rowHeight = maxOf(minimumRowHeight, contents.indices.maxOf { column ->
                        8f + flowHeights[column]
                    })
                    if (rowHeight > footerTop - contentStartY) {
                        throw LayoutException("Template table row exceeds page body bounds")
                    }
                    if (rowIndex == 0 && photoIndex == 0 && caption.isNotBlank()) {
                        // Keep the table label with its grid rather than leave it at a page foot.
                        val captionHeight = wrap(caption, MAX_TEXT_CHARS).size * (17f + GAP)
                        if (cursor + captionHeight + rowHeight > footerTop && page.isNotEmpty()) newPage()
                        addText(caption)
                    }
                    // Keep the checklist title and first data row together. A four-row
                    // inspection checklist is short enough to travel as a whole.
                    val reserve = if (editorial != null && rowIndex == 0 && isHeader) {
                        rowHeight * minOf(4, table.rows.size)
                    } else rowHeight
                    if (cursor + reserve > footerTop && (cursor + rowHeight > footerTop || page.isNotEmpty())) {
                        newPage(reserve)
                        val previous = headerPage
                        if (previous != null && cursor + headerHeight + rowHeight <= footerTop) {
                            val shift = cursor - headerTop
                            for (index in headerStart until headerEnd) {
                                val element = previous[index]
                                val shifted = element.bounds.copy(
                                    top = element.bounds.top + shift,
                                    bottom = element.bounds.bottom + shift,
                                )
                                page += when (element) {
                                    is LayoutElement.Text -> element.copy(bounds = shifted)
                                    is LayoutElement.TableCell -> element.copy(bounds = shifted)
                                    else -> error("Repeatable table header must contain only text cells")
                                }
                            }
                            cursor += headerHeight
                        }
                    }
                    if (repeatHeader && isHeader) {
                        headerPage = page
                        headerStart = page.size
                        headerTop = cursor
                        headerHeight = rowHeight
                    }
                    for (column in 0 until columnCount) {
                        val cellWidth = if (edges == null) defaultWidth else edges[column + 1] - edges[column]
                        val left = contentLeft + (edges?.get(column) ?: (column * defaultWidth))
                        val cellBounds = LayoutRect(left, cursor, left + cellWidth, cursor + rowHeight)
                        if (showBorders || (isHeader && headerFillColor != null)) {
                            if (editorial != null && showBorders && headerFillColor == null) {
                                // Real tabular data still aligns by column without a spreadsheet-like lattice.
                                if (!isHeader && rowIndex % 2 == 0) page += LayoutElement.Box(cellBounds, 0xFFF6F7F5.toInt())
                                page += LayoutElement.TableCell(cellBounds, isHeader, showBorder = false)
                            } else {
                                page += LayoutElement.TableCell(cellBounds, isHeader, headerFillColor, showBorders)
                            }
                        }
                        val flowItems = flowItemsByColumn[column]
                        var flowTop = cursor + 4f
                        flowItems.forEachIndexed { itemIndex, item ->
                            when {
                                item.image != null -> {
                                    val image = imageFor(item.image.partName)
                                    page += LayoutElement.Image(
                                        image.partName,
                                        image.bytes,
                                        LayoutRect(left + 5f, flowTop, left + 5f + item.imageWidth,
                                            flowTop + item.height)
                                    )
                                    flowTop += item.height
                                }
                                item.photo != null -> {
                                    page += LayoutElement.Photo(
                                        item.photo,
                                        FitMode.valueOf(item.photo.placement.fitMode.name),
                                        LayoutRect(left + 5f, flowTop, left + cellWidth - 5f,
                                            flowTop + TABLE_PHOTO_HEIGHT),
                                        watermarkLinesFor(item.photo)
                                    )
                                    item.lines.forEachIndexed { lineIndex, line ->
                                        val top = flowTop + TABLE_PHOTO_HEIGHT +
                                            lineIndex * CAPTION_LINE_HEIGHT
                                        page += LayoutElement.Text(
                                            line,
                                            LayoutRect(left + 5f, top, left + cellWidth - 5f,
                                                top + CAPTION_LINE_HEIGHT),
                                            LayoutTextStyle.CAPTION,
                                        )
                                    }
                                    flowTop += item.height
                                }
                                else -> {
                                    item.lines.forEach { line ->
                                        page += LayoutElement.Text(
                                            line,
                                            LayoutRect(left + 6f, flowTop, left + cellWidth - 6f,
                                                flowTop + 16f),
                                            item.textStyle,
                                            align = columnAlignments?.get(column) ?: LayoutAlign.LEFT,
                                        )
                                        flowTop += 16f
                                    }
                                }
                            }
                            if (itemIndex < flowItems.lastIndex) flowTop += 4f
                        }
                    }
                    if (repeatHeader && isHeader) headerEnd = page.size
                    cursor += rowHeight
                    pagePhotoCount += rowPhotoCount
                }
            }
            cursor += GAP
        }
        fun addTokenBlock(block: TokenBlock) {
            when (block) {
                is TokenBlock.Text -> addText(block.value)
                is TokenBlock.Scalar -> addText(scalarValues[block.name].orEmpty())
                is TokenBlock.ReportField -> addText(reportFieldValues[block.fieldId].orEmpty())
                TokenBlock.PhotoList -> addPhotos(selectedPhotosForFlow("LIST"), 1)
                is TokenBlock.PhotoGrid -> addPhotos(selectedPhotosForFlow("GRID"), block.columns, block.style)
                is TokenBlock.PhotoCategory -> addPhotos(selectedPhotosForFlow(block.category), 1)
                is TokenBlock.PhotoPair -> addPhotoPair(block)
                is TokenBlock.PhotoTimeline -> addPhotoTimeline(
                    if (photoFlowMappings.isEmpty()) photos else selectedPhotosForFlow("TIMELINE"),
                    block.columns,
                )
                is TokenBlock.InlineImage -> {
                    val (imageWidth, imageHeight) =
                        imageSize(block, contentRight - contentLeft, footerTop - contentStartY)
                    if (cursor + imageHeight > footerTop) newPage()
                    val image = imageFor(block.partName)
                    page += LayoutElement.Image(
                        image.partName,
                        image.bytes,
                        LayoutRect(contentLeft, cursor, contentLeft + imageWidth, cursor + imageHeight)
                    )
                    cursor += imageHeight + GAP
                }
            }
        }
        fun addParagraphTokens(blocks: List<TokenBlock>) {
            val inlineText = StringBuilder()
            fun flushInlineText() {
                if (inlineText.isNotEmpty()) {
                    addText(inlineText.toString())
                    inlineText.clear()
                }
            }
            blocks.forEach { block ->
                when (block) {
                    is TokenBlock.Text -> inlineText.append(block.value)
                    is TokenBlock.Scalar -> inlineText.append(scalarValues[block.name].orEmpty())
                    is TokenBlock.ReportField -> {
                        val field = reportFieldDefinitions[block.fieldId]
                        if (field?.type == ReportFieldType.REPEATABLE_ROW) {
                            val repeatableFieldCount = blocks.count { token ->
                                val reference = token as? TokenBlock.ReportField
                                reference != null &&
                                    reportFieldDefinitions[reference.fieldId]?.type == ReportFieldType.REPEATABLE_ROW
                            }
                            if (blocks.lastOrNull() != block || repeatableFieldCount != 1) {
                                throw LayoutException("Repeatable report tables must be a final standalone block")
                            }
                            val caption = inlineText.toString().trim().removeSuffix(":")
                            inlineText.clear()
                            val rows = ReportFieldValueCodec.parseRepeatableRows(
                                field,
                                reportFieldValues[block.fieldId].orEmpty(),
                            )
                            val settings = field.table
                            val hasHeader = settings?.showHeader != false
                            val tableRows = if (hasHeader) listOf(field.options.map { it.label }) + rows else rows
                            if (tableRows.isEmpty()) return@forEach
                            addTable(
                                TemplateBodyBlock.Table(
                                    tableRows.map { row ->
                                        row.map { text ->
                                            TemplateCell(listOf(listOf(TokenBlock.Text(text))))
                                        }
                                    },
                                ),
                                caption = caption,
                                repeatHeader = settings?.repeatHeader != false,
                                showBorders = settings?.showBorders != false,
                                keepEmptyHeader = settings?.showHeader == true,
                                hasHeader = hasHeader,
                                columnWeights = settings?.columnWeights?.takeIf { it.isNotEmpty() }?.let { weights ->
                                    field.options.map { (weights[it.id] ?: 1).coerceIn(1, 3) }
                                },
                                headerFillColor = settings?.headerFillColor,
                                columnAlignments = settings?.columnAlignments?.takeIf { it.isNotEmpty() }?.let { alignments ->
                                    field.options.map { option ->
                                        when (alignments[option.id]) {
                                            com.fotolapor.poc.docx.TableColumnAlignment.CENTER -> LayoutAlign.CENTER
                                            com.fotolapor.poc.docx.TableColumnAlignment.RIGHT -> LayoutAlign.RIGHT
                                            else -> LayoutAlign.LEFT
                                        }
                                    }
                                },
                                minimumRowHeight = (settings?.minimumRowHeightPoints
                                    ?: com.fotolapor.poc.docx.DEFAULT_TABLE_ROW_HEIGHT_POINTS).toFloat(),
                            )
                        } else if (field?.noteAppearance != null) {
                            val value = reportFieldValues[block.fieldId].orEmpty()
                            if (value.isNotEmpty()) addNote(inlineText.append(value).toString(), field.noteAppearance)
                            inlineText.clear()
                        } else {
                            inlineText.append(reportFieldValues[block.fieldId].orEmpty())
                        }
                    }
                    else -> {
                        flushInlineText()
                        addTokenBlock(block)
                    }
                }
            }
            flushInlineText()
        }
        fun addHeroGallery(items: List<LayoutPhoto>, columns: Int) {
            if (items.isEmpty()) return
            if (columns !in 1..4) throw LayoutException("Grid column count is outside the supported range")
            val hero = items.first()
            val candidates = items.drop(1)
            val totalWidth = contentRight - contentLeft
            val attached = template.photoCompositionV2
            val heroBandHeight = when {
                attached && candidates.isEmpty() -> 300f
                attached -> 260f
                candidates.isEmpty() -> 240f
                else -> 200f
            }
            // New revisions reserve room below EACH supporting image for its own
            // caption. Older reports retain their original grouped caption band.
            var stackCount = minOf(candidates.size, if (attached) 2 else 4)
            while (stackCount > 1 && (heroBandHeight - GAP * (stackCount - 1)) / stackCount < 60f) {
                stackCount--
            }
            val rest = candidates.take(stackCount)
            val overflow = candidates.drop(stackCount)
            // Actual hero frame follows the hero photo orientation (3:4 portrait,
            // 4:3 landscape, 1:1 square) within the historical band budget.
            val heroRatio = when {
                hero.heightPixels > hero.widthPixels -> 3f / 4f
                hero.widthPixels > hero.heightPixels -> 4f / 3f
                else -> 1f
            }
            val desiredHeroWidth = if (rest.isEmpty()) totalWidth else (totalWidth - GAP) * 0.6f
            val heroWidth = minOf(desiredHeroWidth, heroBandHeight * heroRatio)
            val heroHeight = heroWidth / heroRatio
            val heroX = if (rest.isEmpty()) {
                contentLeft + (totalWidth - heroWidth) / 2f
            } else {
                contentLeft
            }
            val rightWidth = maxOf(0f, totalWidth - heroWidth - GAP)
            val heroCaption = photoCaptionLines(hero.caption, heroWidth)
            val restCaptions = rest.map { photoCaptionLines(it.caption, rightWidth) }
            val railCaptionHeight = if (!attached) 0f else restCaptions.sumOf { lines ->
                if (lines.isEmpty()) 0.0 else 4.0 + lines.size * CAPTION_LINE_HEIGHT
            }.toFloat()
            val cellHeight = if (rest.isEmpty()) heroHeight else
                (heroHeight - GAP * (rest.size - 1) - railCaptionHeight) / rest.size
            val bandLines = if (attached) heroCaption.size else maxOf(heroCaption.size, restCaptions.sumOf { it.size })
            val bandHeight = if (bandLines > 0) 8f + bandLines * CAPTION_LINE_HEIGHT else 0f
            val blockHeight = heroHeight + bandHeight
            if (attached && (cellHeight < 72f || blockHeight > footerTop - contentStartY ||
                    template.photosPerPage?.let { pagePhotoCount + rest.size + 1 > it } == true)) {
                // Do not shrink evidence to a sliver or truncate its caption: the
                // regular flow can continue very long captions onto another page.
                addPhotos(items, columns)
                return
            }
            if (blockHeight > footerTop - contentStartY) {
                throw LayoutException("Hero photo exceeds page body bounds")
            }
            if (cursor + blockHeight > footerTop && page.isNotEmpty()) newPage(blockHeight)
            page += LayoutElement.Photo(
                hero,
                FitMode.valueOf(hero.placement.fitMode.name),
                LayoutRect(heroX, cursor, heroX + heroWidth, cursor + heroHeight),
                watermarkLinesFor(hero),
            )
            heroCaption.forEachIndexed { index, line ->
                val lineTop = cursor + heroHeight + 8f + index * CAPTION_LINE_HEIGHT
                page += LayoutElement.Text(
                    line,
                    LayoutRect(heroX, lineTop, heroX + heroWidth, lineTop + CAPTION_LINE_HEIGHT),
                    LayoutTextStyle.CAPTION,
                )
            }
            val railLeft = contentLeft + heroWidth + GAP
            var railTop = cursor
            fun railCaption(lines: List<String>, start: Float): Float {
                var y = start
                lines.forEach { line ->
                    page += LayoutElement.Text(
                        line,
                        LayoutRect(railLeft, y, contentRight, y + CAPTION_LINE_HEIGHT),
                        LayoutTextStyle.CAPTION,
                    )
                    y += CAPTION_LINE_HEIGHT
                }
                return y
            }
            rest.forEachIndexed { index, photo ->
                val top = if (attached) railTop else cursor + index * (cellHeight + GAP)
                page += LayoutElement.Photo(
                    photo,
                    FitMode.valueOf(photo.placement.fitMode.name),
                    LayoutRect(railLeft, top, contentRight, top + cellHeight),
                    watermarkLinesFor(photo),
                )
                if (attached) {
                    val lines = restCaptions[index]
                    val captionGap = if (lines.isEmpty()) 0f else 4f
                    railTop = railCaption(lines, top + cellHeight + captionGap) + GAP
                }
            }
            if (attached) pagePhotoCount += 1 + rest.size
            else railCaption(restCaptions.flatten(), cursor + heroHeight + 8f)
            cursor += blockHeight + if (attached) GAP else 0f
            if (overflow.isNotEmpty()) addPhotos(overflow, columns)
        }
        val bodyBlocks = template.bodyBlocks.ifEmpty {
            listOf(TemplateBodyBlock.Paragraph(template.blocks))
        }
        fun pendingGalleryPhotoCount(): Int {
            val mapping = photoFlowMappings.getOrNull(photoFlowIndex) ?: return photos.size
            return photos.count { photo ->
                (mapping.categoryId == "ALL" || photo.category == mapping.categoryId) &&
                    (mapping.allowRepeat || photo.id !in alreadyPlacedPhotoIds)
            }
        }
        fun photoColumns(block: TemplateBodyBlock): Int? {
            if (block is TemplateBodyBlock.HeroGallery && block.threePhotoOnly) {
                return when (pendingGalleryPhotoCount()) {
                    3 -> null
                    1 -> 1
                    else -> block.columns
                }
            }
            if (block !is TemplateBodyBlock.Paragraph) return null
            return block.blocks.firstNotNullOfOrNull { token ->
                when (token) {
                    TokenBlock.PhotoList, is TokenBlock.PhotoCategory -> 1
                    is TokenBlock.PhotoGrid -> token.columns
                    else -> null
                }
            }
        }
        fun photoRowHeight(columns: Int): Float {
            val cellWidth = (contentRight - contentLeft - GAP * (columns - 1)) / columns
            val maxCaptionChars = maxOf(1, minOf(MAX_TEXT_CHARS, (cellWidth / 6f).toInt()))
            val captionLines = photos.maxOfOrNull { wrap(it.caption, maxCaptionChars).size } ?: 0
            val frame = if (mainCustomFlow) flowHeight(cellWidth, unstyledRatio(photos)) else photoHeight
            return frame + captionLines * CAPTION_LINE_HEIGHT +
                if (captionLines > 0) 8f else 12f
        }
        fun paragraphIsEmptyLabel(block: TemplateBodyBlock): Boolean {
            if (block !is TemplateBodyBlock.Paragraph || block.blocks.isEmpty()) return false
            val label = StringBuilder()
            block.blocks.forEach { token ->
                when (token) {
                    is TokenBlock.Text -> if (token.value.isNotBlank()) label.append(token.value)
                    is TokenBlock.Scalar -> if (scalarValues[token.name].orEmpty().isNotBlank()) return false
                    is TokenBlock.ReportField -> if (
                        reportFieldValues[token.fieldId].orEmpty().isNotBlank() ||
                        reportFieldDefinitions[token.fieldId]?.table?.showHeader == true
                    ) return false
                    else -> return false
                }
            }
            return label.isNotBlank() && label.toString().trimEnd().endsWith(":")
        }
        fun paragraphRendersEmpty(block: TemplateBodyBlock?): Boolean {
            if (block !is TemplateBodyBlock.Paragraph || block.blocks.isEmpty()) return false
            return block.blocks.all { token ->
                when (token) {
                    is TokenBlock.Text -> token.value.isBlank()
                    is TokenBlock.Scalar -> scalarValues[token.name].orEmpty().isBlank()
                    is TokenBlock.ReportField -> reportFieldValues[token.fieldId].orEmpty().isBlank()
                    else -> false
                }
            }
        }
        fun blockHasNoPhotos(block: TemplateBodyBlock?): Boolean = when (block) {
            is TemplateBodyBlock.HeroGallery ->
                (!block.threePhotoOnly || template.photoCompositionV2) && pendingGalleryPhotoCount() == 0
            is TemplateBodyBlock.Paragraph -> {
                val category = block.blocks.singleOrNull() as? TokenBlock.PhotoCategory
                when {
                    category != null -> photos.none { it.sourceCategoryId == category.category || it.category == category.category }
                    photos.isEmpty() -> block.blocks.any { it is TokenBlock.PhotoTimeline ||
                        (template.photoCompositionV2 && it is TokenBlock.PhotoGrid) }
                    else -> false
                }
            }
            else -> false
        }
        val facts = if (editorial != null && contentWidth >= 300f) bodyBlocks.mapIndexed { index, block ->
            editorialFact(block, index, scalarValues, reportFieldValues, reportFieldDefinitions)
        } else emptyList()
        var consumedThrough = -1
        bodyBlocks.forEachIndexed { index, bodyBlock ->
            if (index <= consumedThrough) return@forEachIndexed
            val fact = facts.getOrNull(index)
            if (fact != null) {
                val items = mutableListOf<EditorialFact>()
                var next = index
                while (items.size < fact.columns) {
                    val candidate = facts.getOrNull(next) ?: break
                    if (candidate.columns != fact.columns) break
                    if (candidate.value.isNotBlank()) items += candidate
                    next++
                }
                consumedThrough = next - 1
                if (items.isEmpty()) return@forEachIndexed
                val row = EditorialRow(items, contentLeft, contentRight, designTokens)
                if (cursor + row.height(row.lines) > footerTop && page.isNotEmpty() &&
                    (row.height(row.lines) <= footerTop - contentStartY || cursor + row.height(3) > footerTop)) {
                    newPage()
                }
                var offset = 0
                while (offset < row.lines) {
                    val room = ((footerTop - cursor - row.fixedHeight) / row.lineHeight).toInt()
                    if (room <= 0) {
                        if (page.isEmpty()) throw LayoutException("Editorial fact exceeds page body bounds")
                        newPage()
                        continue
                    }
                    val count = minOf(room, row.lines - offset)
                    row.draw(cursor, offset, count) { owner, element ->
                        page += element
                        editOwners?.bodyBlocks?.getOrNull(owner)?.let { elementOwners?.put(element, it) }
                    }
                    cursor += row.height(count) + 9f
                    offset += count
                    if (offset < row.lines) newPage()
                }
                return@forEachIndexed
            }
            val heading = (bodyBlock as? TemplateBodyBlock.Paragraph)
                ?.blocks?.singleOrNull() as? TokenBlock.Text
            if (
                template.omitEmptyBuiltInSections &&
                heading != null &&
                heading.value.isNotBlank() &&
                (heading.value == heading.value.uppercase(Locale.ROOT) || heading.value.endsWith(":")) &&
                (paragraphRendersEmpty(bodyBlocks.getOrNull(index + 1)) ||
                    blockHasNoPhotos(bodyBlocks.getOrNull(index + 1)))
            ) {
                return@forEachIndexed
            }
            if (paragraphIsEmptyLabel(bodyBlock)) return@forEachIndexed
            val nextBlock = bodyBlocks.getOrNull(index + 1)
            if (template.photoCompositionV2 && heading != null && nextBlock is TemplateBodyBlock.Table &&
                nextBlock.rows.size > 1 && nextBlock.rows.drop(1).all(::rowIsEmptyDynamic)) {
                return@forEachIndexed
            }
            val nextPhotoColumns = nextBlock?.let(::photoColumns)
            if (
                heading != null &&
                heading.value.isNotBlank() &&
                heading.value == heading.value.uppercase(Locale.ROOT) &&
                nextPhotoColumns != null &&
                photos.isNotEmpty() &&
                cursor + 22f + GAP + photoRowHeight(nextPhotoColumns) > footerTop
            ) {
                newPage()
            }
            val blockOwner = editOwners?.bodyBlocks?.getOrNull(index)
            val pageAtStart = page
            val pageCountAtStart = pages.size
            val elementCountAtStart = page.size
            when (bodyBlock) {
                is TemplateBodyBlock.Paragraph -> addParagraphTokens(bodyBlock.blocks)
                is TemplateBodyBlock.Table -> addTable(bodyBlock)
                is TemplateBodyBlock.HeroGallery -> {
                    val selected = selectedPhotosForFlow("ALL")
                    if (bodyBlock.threePhotoOnly && selected.size != 3) {
                        addPhotos(selected, if (selected.size == 1) 1 else bodyBlock.columns)
                    } else {
                        addHeroGallery(selected, bodyBlock.columns)
                    }
                }
                is TemplateBodyBlock.Canvas -> {
                    if (page.isNotEmpty()) pages += page
                    val canvasElements = mutableListOf<LayoutElement>()
                    bodyBlock.page.elements
                        .sortedWith(compareBy({ it.z }, { it.topPt }, { it.leftPt }))
                        .forEach { element ->
                            val rect = LayoutRect(
                                element.leftPt,
                                element.topPt,
                                element.rightPt,
                                element.bottomPt,
                            )
                            if (CanvasGeometry.exceedsPage(element, pageWidth, pageHeight)) {
                                throw LayoutException("Canvas element exceeds the page")
                            }
                            when (element.kind) {
                                CanvasElementKind.TEXT -> canvasElements += element.toLayoutText(rect)
                                CanvasElementKind.BOX -> canvasElements += LayoutElement.Box(rect, element.fillColor)
                                CanvasElementKind.PHOTO -> {
                                    val photo = photos.firstOrNull {
                                        (element.photoCategoryId == "ALL" || it.category == element.photoCategoryId) &&
                                            alreadyPlacedPhotoIds.add(it.id)
                                    }
                                    if (photo != null) {
                                        canvasElements += LayoutElement.Photo(
                                            photo,
                                            FitMode.COVER,
                                            rect,
                                            watermarkLinesFor(photo),
                                        )
                                        val caption = photo.caption.trim()
                                        if (caption.isNotEmpty() && rect.bottom + 2f + CAPTION_LINE_HEIGHT <= footerTop) {
                                            canvasElements += LayoutElement.Text(
                                                caption,
                                                LayoutRect(
                                                    rect.left,
                                                    rect.bottom + 2f,
                                                    rect.right,
                                                    rect.bottom + 2f + CAPTION_LINE_HEIGHT,
                                                ),
                                                LayoutTextStyle.CAPTION,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    val owners = manualPageOwners ?: mutableMapOf<Int, String?>().also { manualPageOwners = it }
                    owners[pages.size] = blockOwner
                    pages += canvasElements
                    page = mutableListOf()
                    cursor = contentStartY
                    pagePhotoCount = 0
                }
            }
            if (blockOwner != null && elementOwners != null) {
                fun record(elements: List<LayoutElement>) {
                    val start = if (elements === pageAtStart) elementCountAtStart else 0
                    for (i in start until elements.size) {
                        if (elements[i] !in elementOwners) elementOwners[elements[i]] = blockOwner
                    }
                }
                for (i in pageCountAtStart until pages.size) record(pages[i])
                record(page)
            }
        }
        val comparisonOverflow = comparisonOverflowCandidates?.let { candidates ->
            fun excludeRendered(elements: List<LayoutElement>) {
                elements.forEach { element ->
                    if (element is LayoutElement.Photo) candidates.remove(element.photo.id)
                }
            }
            pages.forEach(::excludeRendered)
            excludeRendered(page)
            photos.filter { it.id in candidates }
        }.orEmpty()
        if (comparisonOverflow.isNotEmpty()) {
            if (cursor + photoHeight + 40f > footerTop && page.isNotEmpty()) newPage()
            addText("FOTO TAMBAHAN PERBANDINGAN")
            addPhotos(comparisonOverflow, 2)
        }
        if (page.isNotEmpty() || pages.isEmpty()) pages += page
        val footer = LayoutRect(contentLeft, bodyFooterTop, contentRight, footerBottom)
        val footerElements = footerText.mapIndexed { index, text ->
            val top = footerTop + index * footerDetailLineHeight
            LayoutElement.Text(text, LayoutRect(contentLeft, top, contentRight, top + footerDetailLineHeight),
                LayoutTextStyle.METADATA)
        }
        editOwners?.footerBlock?.let { id -> footerElements.forEach { elementOwners?.put(it, id) } }
        val headerFurniture = if (editorial == null && designTokens.version >= 2 && headerElements.isNotEmpty()) {
            val headerBottom = headerElements.maxOf { it.bounds.bottom }
            val bandTop = bodyTop
            val bandBottom = minOf(headerBottom + 10f, footerTop)
            listOf(
                LayoutElement.Decoration(
                    DecorationKind.HEADER_BAND,
                    LayoutRect(contentLeft, bandTop, contentRight, bandBottom),
                ),
                LayoutElement.Decoration(
                    DecorationKind.HEADER_RULE,
                    LayoutRect(contentLeft, bandBottom, contentRight, bandBottom + 1f),
                ),
            )
        } else {
            emptyList()
        }
        val placedPhotoIds = pages.flatMap { elements ->
            elements.filterIsInstance<LayoutElement.Photo>().map { it.photo.id }
        }.toSet()
        val unplacedPhotoIds = photos.map { it.id }.filter { it !in placedPhotoIds }
        return LayoutPlan(
            pages = pages.mapIndexed { index, elements ->
                val furniture = if (index == 0) headerFurniture else emptyList()
                val header = if (index == 0) headerElements else continuationHeader
                val pageElements = furniture + header + elements
                if (pageElements.any { element ->
                        element !is LayoutElement.Decoration && (
                            element.bounds.left < contentLeft || element.bounds.right > contentRight ||
                                element.bounds.top < bodyTop || element.bounds.bottom > footerTop
                            )
                    }) {
                    throw LayoutException("Layout element exceeds page body bounds")
                }
                val allElements = if (footerElements.isEmpty()) pageElements else pageElements + footerElements
                LayoutPage(pageWidth, pageHeight,
                    allElements.withWatermarkPolicy(reportWatermarkSnapshot.config.enabled, preStampedPhotoIds),
                    footer, designTokens,
                    photoWatermarkStyle = reportWatermarkSnapshot.config.style,
                    showPageNumbers = template.companyFooter?.showPageNumbers ?: true,
                    origin = when {
                        manualPageOwners?.containsKey(index) == true -> LayoutPageOrigin.MANUAL_CANVAS
                        index == 0 || manualPageOwners?.containsKey(index - 1) == true -> LayoutPageOrigin.FLOW
                        else -> LayoutPageOrigin.OVERFLOW
                    },
                    manualCanvasBlockId = manualPageOwners?.get(index),
                    editRegions = if (elementOwners == null) emptyList() else allElements.mapNotNull { element ->
                        elementOwners[element]?.let { LayoutEditRegion(it, element.bounds) }
                    },
                )
            },
            reportWatermarkSnapshot = reportWatermarkSnapshot,
            comparisonOverflowPhotoIds = comparisonOverflow.map { it.id },
            unplacedPhotoIds = unplacedPhotoIds,
        )
    }
}
fun LayoutElement.Photo.renderedBounds(): LayoutRect {
    val width = bounds.right - bounds.left
    val height = bounds.bottom - bounds.top
    val destination = cropGeometry.destinationRect
    return LayoutRect(
        bounds.left + destination.left.toFloat() * width,
        bounds.top + destination.top.toFloat() * height,
        bounds.left + destination.right.toFloat() * width,
        bounds.top + destination.bottom.toFloat() * height,
    )
}
