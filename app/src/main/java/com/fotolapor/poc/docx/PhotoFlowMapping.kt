package com.fotolapor.poc.docx

internal const val DOCX_PHOTO_MAPPING_SCHEMA_VERSION = 4
internal const val TEMPLATE_PAGE_PHOTO_LIMIT_SCHEMA_VERSION = 5
internal const val TEMPLATE_FORM_SCHEMA_VERSION = 6
internal const val TEMPLATE_REPEATABLE_ROW_SCHEMA_VERSION = 7
internal const val TEMPLATE_PHOTO_CATEGORY_SCHEMA_VERSION = 8
internal const val TEMPLATE_MULTIPLE_CHOICE_SCHEMA_VERSION = 9
internal const val TEMPLATE_PAGE_FURNITURE_SCHEMA_VERSION = 14
internal const val TEMPLATE_CATALOG_LAYOUT_SCHEMA_VERSION = 18
internal const val TEMPLATE_PHOTO_COMPOSITION_SCHEMA_VERSION = 23

/** Highest document schema this app can lay out and export. */
internal const val MAX_SUPPORTED_TEMPLATE_SCHEMA_VERSION = 24
internal const val TEMPLATE_EDITORIAL_SCHEMA_VERSION = 24
/** Design-tokens v2 marker: documents at or above this version render with the modern type/colour ramp. */
internal const val TEMPLATE_DESIGN_TOKENS_SCHEMA_VERSION = 10
internal const val MAX_TEMPLATE_PHOTO_CATEGORIES = 8
internal const val MAX_TEMPLATE_PHOTO_CATEGORY_LABEL_CHARACTERS = 48
internal const val MAX_TEMPLATE_PHOTO_CATEGORY_ID_BYTES = 64
internal const val MAX_TEMPLATE_PHOTO_CATEGORY_LABEL_BYTES = 192
internal const val MAX_TEMPLATE_PHOTOS_PER_PAGE = 12

internal data class DocxPhotoPlaceholder(
    val index: Int,
    val token: TokenBlock,
    val label: String,
    val location: String,
    val defaultCategoryId: String?,
)

internal object PhotoFlowCategories {
    val supportedIds = setOf("ALL", "BEFORE", "PROCESS", "AFTER")
    private val customIdPattern = Regex("area-[a-z0-9-]{1,59}")

    fun label(categoryId: String): String = when (categoryId) {
        "ALL" -> "Umum"
        "BEFORE" -> "Sebelum"
        "PROCESS" -> "Proses"
        "AFTER" -> "Sesudah"
        else -> categoryId
    }

    fun label(categoryId: String, custom: List<TemplatePhotoCategory>): String =
        custom.firstOrNull { it.categoryId == categoryId }?.label ?: label(categoryId)

    fun ids(custom: List<TemplatePhotoCategory>): Set<String> =
        supportedIds + custom.map { it.categoryId }

    fun isValidCustom(custom: List<TemplatePhotoCategory>): Boolean {
        if (custom.size > MAX_TEMPLATE_PHOTO_CATEGORIES) return false
        if (custom.any { category ->
                category.categoryId.length > MAX_TEMPLATE_PHOTO_CATEGORY_ID_BYTES ||
                    !customIdPattern.matches(category.categoryId) ||
                    category.label.isBlank() ||
                    category.label != category.label.trim() ||
                    category.label.length > MAX_TEMPLATE_PHOTO_CATEGORY_LABEL_CHARACTERS ||
                    category.label.toByteArray(Charsets.UTF_8).size > MAX_TEMPLATE_PHOTO_CATEGORY_LABEL_BYTES ||
                    category.label.any(Char::isISOControl)
            }
        ) return false
        return custom.map { it.categoryId }.distinct().size == custom.size &&
            custom.map { it.label.lowercase(java.util.Locale.ROOT) }.distinct().size == custom.size
    }

    fun options(custom: List<TemplatePhotoCategory>): List<TemplatePhotoCategory> =
        listOf(
            TemplatePhotoCategory("ALL", "Umum"),
            TemplatePhotoCategory("BEFORE", "Sebelum"),
            TemplatePhotoCategory("PROCESS", "Proses"),
            TemplatePhotoCategory("AFTER", "Sesudah"),
        ) + custom
}

internal data class DocxPhotoFlowDraft(
    val categoryId: String?,
    val allowRepeat: Boolean = false,
)

internal fun defaultPhotoFlowMappingDrafts(document: TemplateDocument): List<DocxPhotoFlowDraft> =
    document.photoFlowPlaceholders().map { placeholder ->
        DocxPhotoFlowDraft(categoryId = placeholder.defaultCategoryId)
    }

internal fun photoFlowMappingIssue(
    document: TemplateDocument,
    drafts: List<DocxPhotoFlowDraft>,
): String? {
    val placeholders = document.photoFlowPlaceholders()
    if (placeholders.size != drafts.size) {
        return "Pemetaan placeholder foto tidak sesuai dengan dokumen. Impor ulang template."
    }
    val missing = placeholders.zip(drafts).filter { (_, draft) -> draft.categoryId.isNullOrBlank() }
    if (missing.isNotEmpty()) {
        val labels = missing.joinToString(", ") { (placeholder, _) ->
            "${placeholder.label} (${placeholder.location})"
        }
        return "Pilih kategori untuk placeholder foto: $labels."
    }
    val unsupported = placeholders.zip(drafts).filter { (_, draft) ->
        draft.categoryId !in PhotoFlowCategories.supportedIds
    }
    if (unsupported.isNotEmpty()) {
        val labels = unsupported.joinToString(", ") { (placeholder, _) ->
            "${placeholder.label} (${placeholder.location})"
        }
        return "Kategori foto tidak didukung untuk: $labels."
    }
    return null
}

internal fun normalizePhotoFlowMappings(
    document: TemplateDocument,
    drafts: List<DocxPhotoFlowDraft>,
): TemplateDocument {
    photoFlowMappingIssue(document, drafts)?.let { throw IllegalArgumentException(it) }
    val placeholders = document.photoFlowPlaceholders()
    if (placeholders.isEmpty()) return document.copy(photoFlowMappings = emptyList())
    return document.copy(
        schemaVersion = maxOf(document.schemaVersion, DOCX_PHOTO_MAPPING_SCHEMA_VERSION),
        photoFlowMappings = drafts.map { draft ->
            PhotoFlowMapping(categoryId = checkNotNull(draft.categoryId), allowRepeat = draft.allowRepeat)
        },
    )
}

/** Stable document-order traversal shared by preview, persistence validation, and PDF layout. */
internal fun TemplateDocument.photoFlowPlaceholders(): List<DocxPhotoPlaceholder> {
    val result = mutableListOf<DocxPhotoPlaceholder>()

    fun addTokens(tokens: List<TokenBlock>, location: String) {
        tokens.forEachIndexed { tokenIndex, token ->
            if (token is TokenBlock.PhotoPair) {
                listOf(token.leftCategory to "{{FOTO_SEBELUM}}", token.rightCategory to "{{FOTO_SESUDAH}}")
                    .forEach { (category, label) ->
                        result += DocxPhotoPlaceholder(
                            index = result.size,
                            token = TokenBlock.PhotoCategory(category),
                            label = label,
                            location = "$location · elemen ${tokenIndex + 1}",
                            defaultCategoryId = category,
                        )
                    }
                return@forEachIndexed
            }
            val label = when (token) {
                TokenBlock.PhotoList -> "{{FOTO_LIST}}"
                is TokenBlock.PhotoGrid -> "{{FOTO_GRID:${token.columns}}}"
                is TokenBlock.PhotoTimeline -> "{{FOTO_TIMELINE}}"
                is TokenBlock.PhotoCategory -> when (token.category) {
                    "BEFORE" -> "{{FOTO_SEBELUM}}"
                    "AFTER" -> "{{FOTO_SESUDAH}}"
                    else -> "{{FOTO_CATEGORY:${token.category}}}"
                }
                else -> null
            } ?: return@forEachIndexed
            val defaultCategory = when (token) {
                is TokenBlock.PhotoCategory -> token.category
                else -> null
            }
            result += DocxPhotoPlaceholder(
                index = result.size,
                token = token,
                label = label,
                location = "$location · elemen ${tokenIndex + 1}",
                defaultCategoryId = defaultCategory,
            )
        }
    }

    val bodyBlocks = bodyBlocks.ifEmpty { listOf(TemplateBodyBlock.Paragraph(blocks)) }
    bodyBlocks.forEachIndexed { blockIndex, block ->
        when (block) {
            is TemplateBodyBlock.Paragraph -> addTokens(block.blocks, "Paragraf ${blockIndex + 1}")
            is TemplateBodyBlock.Canvas -> Unit
            is TemplateBodyBlock.HeroGallery -> result += DocxPhotoPlaceholder(
                index = result.size,
                token = TokenBlock.PhotoGrid(block.columns),
                label = "{{FOTO_GALERI}}",
                location = "Paragraf ${blockIndex + 1} · foto utama",
                defaultCategoryId = null,
            )
            is TemplateBodyBlock.Table -> block.rows.forEachIndexed { rowIndex, row ->
                row.forEachIndexed { cellIndex, cell ->
                    cell.paragraphs.forEachIndexed { paragraphIndex, paragraph ->
                        addTokens(
                            paragraph,
                            "Tabel ${blockIndex + 1} · baris ${rowIndex + 1} · sel ${cellIndex + 1} · paragraf ${paragraphIndex + 1}",
                        )
                    }
                }
            }
        }
    }
    return result
}
