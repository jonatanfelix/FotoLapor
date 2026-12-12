package com.fotolapor.poc.template

import com.fotolapor.poc.docx.TemplateBodyBlock
import com.fotolapor.poc.docx.TemplateCell
import com.fotolapor.poc.docx.TemplateDocument
import com.fotolapor.poc.docx.TemplateImage
import com.fotolapor.poc.docx.TemplateLogoSettings
import com.fotolapor.poc.docx.TEMPLATE_LOGO_SETTINGS_SCHEMA_VERSION
import com.fotolapor.poc.docx.TokenBlock
import com.fotolapor.poc.docx.PhotoGridStyle
import com.fotolapor.poc.docx.PHOTO_GRID_STYLE_SCHEMA_VERSION
import com.fotolapor.poc.docx.TEMPLATE_PAGE_FURNITURE_SCHEMA_VERSION
import com.fotolapor.poc.docx.PageHeadingRole
import com.fotolapor.poc.docx.TemplateCompanyFooter
import com.fotolapor.poc.docx.TemplateValidator
import com.fotolapor.poc.docx.MAX_TEMPLATE_PHOTOS_PER_PAGE
import com.fotolapor.poc.docx.TEMPLATE_FORM_SCHEMA_VERSION
import com.fotolapor.poc.docx.TEMPLATE_PAGE_PHOTO_LIMIT_SCHEMA_VERSION
import com.fotolapor.poc.docx.TEMPLATE_REPEATABLE_ROW_SCHEMA_VERSION
import com.fotolapor.poc.docx.DOCX_PHOTO_MAPPING_SCHEMA_VERSION
import com.fotolapor.poc.docx.PhotoFlowCategories
import com.fotolapor.poc.docx.PhotoFlowMapping
import com.fotolapor.poc.docx.ReportFieldType
import com.fotolapor.poc.docx.TemplateFieldDefinition
import com.fotolapor.poc.docx.TemplateFieldOption
import com.fotolapor.poc.docx.TemplatePhotoCategory
import com.fotolapor.poc.docx.TEMPLATE_PHOTO_CATEGORY_SCHEMA_VERSION
import com.fotolapor.poc.docx.TEMPLATE_MULTIPLE_CHOICE_SCHEMA_VERSION
import com.fotolapor.poc.docx.TEMPLATE_DESIGN_TOKENS_SCHEMA_VERSION
import com.fotolapor.poc.docx.photoFlowPlaceholders
internal enum class CustomTemplateBlockKind {
    HEADER,
    LOGO,
    TEXT,
    FIELD,
    CUSTOM_FIELD,
    PHOTO_LIST,
    PHOTO_GRID,
    PHOTO_TIMELINE,
    PHOTO_PAIR,
    TABLE,
    NOTES,
    SIGNATURE,
    COMPANY_FOOTER,
    CANVAS,
}

internal data class CustomTemplateBlock(
    val id: String,
    val kind: CustomTemplateBlockKind,
    val content: String = "",
    val fieldName: String = "JUDUL",
    val fieldLabel: String = "",
    val columns: Int = 2,
    val fieldId: String = "",
    val fieldType: ReportFieldType = ReportFieldType.SHORT_TEXT,
    val fieldRequired: Boolean = false,
    val fieldOptions: List<TemplateFieldOption> = emptyList(),
    val photoCategoryId: String = "ALL",
    val photoCategoryLabel: String? = null,
    val showTitle: Boolean = true,
    val canvasElements: List<com.fotolapor.poc.docx.CanvasElement> = emptyList(),
    val pairRepeat: Boolean = true,
    val pairRequired: Boolean = false,
    val pairStudioRules: Boolean = false,
    val photoGridStyle: PhotoGridStyle? = null,
    val footerShowPageNumbers: Boolean = true,
    val headingRole: PageHeadingRole? = null,
    val logoSettings: TemplateLogoSettings? = null,
    val tableSettings: com.fotolapor.poc.docx.RepeatableTableSettings? = null,
    val heroGallery: Boolean = false,
    val threePhotoGallery: Boolean = false,
    val explicitPhotoCategory: Boolean = false,
    val tableRows: List<List<String>> = emptyList(),
    val tableFields: List<TemplateFieldDefinition> = emptyList(),
    val checklistResponseMode: com.fotolapor.poc.docx.ChecklistResponseMode =
        com.fotolapor.poc.docx.ChecklistResponseMode.CHECKMARK,
    val noteAppearance: com.fotolapor.poc.docx.TemplateNoteAppearance? = null,
)

internal enum class CustomTemplatePageOrientation(
    val label: String,
    val pageWidthPoints: Float,
    val pageHeightPoints: Float,
) {
    PORTRAIT("A4 · Potret", 595f, 842f),
    LANDSCAPE("A4 · Lanskap", 842f, 595f),
}
internal data class CustomTemplateEditorDefinition(
    val blocks: List<CustomTemplateBlock>,
    val logo: TemplateImage?,
    val orientation: CustomTemplatePageOrientation,
    val photosPerPage: Int?,
    val formFields: List<TemplateFieldDefinition> = emptyList(),
)

 

internal object CustomTemplateDocumentFactory {
    private val tableFieldMarker = Regex("\\{\\{FIELD:([a-z0-9][a-z0-9._-]{0,63})\\}\\}")

    fun duplicateTableFields(block: CustomTemplateBlock, copyId: String): CustomTemplateBlock {
        if (block.tableFields.isEmpty()) return block
        val fields = block.tableFields.mapIndexed { index, field -> field.copy(fieldId = "$copyId-$index") }
        val newIds = block.tableFields.map { it.fieldId }.zip(fields.map { it.fieldId }).toMap()
        return block.copy(
            tableFields = fields,
            tableRows = block.tableRows.map { row ->
                row.map { cell ->
                    tableFieldMarker.replace(cell) { match ->
                        newIds[match.groupValues[1]]?.let { "{{FIELD:$it}}" } ?: match.value
                    }
                }
            },
        )
    }
    private val scalarNames = setOf("PETUGAS", "TANGGAL", "LOKASI", "JUDUL", "CATATAN")
    private val defaultLabels = mapOf(
        "PETUGAS" to "Petugas",
        "TANGGAL" to "Tanggal",
        "LOKASI" to "Lokasi",
        "JUDUL" to "Judul",
        "CATATAN" to "Catatan",
    )

    fun create(
        blocks: List<CustomTemplateBlock>,
        logo: TemplateImage? = null,
        orientation: CustomTemplatePageOrientation = CustomTemplatePageOrientation.PORTRAIT,
        photosPerPage: Int? = null,
        modernDesign: Boolean = false,
        documentPalette: com.fotolapor.poc.layout.DocumentPalette = com.fotolapor.poc.layout.DocumentPalette.DEFAULT,
        onBlockCompiled: ((id: String, headerTokenCount: Int, bodyBlockCount: Int) -> Unit)? = null,
        originalDocument: TemplateDocument? = null,
    ): TemplateDocument {
        require(blocks.isNotEmpty()) { "Tambahkan setidaknya satu blok template." }
        require(blocks.size <= MAX_BLOCKS) { "Template mendukung maksimal $MAX_BLOCKS blok." }
        require(blocks.map { it.id }.toSet().size == blocks.size) { "ID blok template harus unik." }
        val logoBlock = if (logo == null) null else blocks.singleOrNull { it.kind == CustomTemplateBlockKind.LOGO }
        require(if (logo == null) blocks.none { it.kind == CustomTemplateBlockKind.LOGO } else logoBlock != null) {
            "Pilih satu logo untuk blok logo, atau hapus blok logo."
        }
        val logoSettings = logoBlock?.logoSettings
        require(photosPerPage == null || photosPerPage in 1..MAX_TEMPLATE_PHOTOS_PER_PAGE) {
            "Jumlah foto per halaman harus 1–$MAX_TEMPLATE_PHOTOS_PER_PAGE atau otomatis."
        }

        val headerText = mutableListOf<String>()
        val bodyText = mutableListOf<String>()
        val tableCells = mutableListOf<String>()
        val headerBlocks = mutableListOf<TokenBlock>()
        val bodyBlocks = mutableListOf<TemplateBodyBlock>()
        val bodyTokens = mutableListOf<TokenBlock>()
        val scalarTokens = linkedSetOf<String>()
        val formFields = mutableListOf<TemplateFieldDefinition>()
        var companyFooter: TemplateCompanyFooter? = null
        val headingRoles = mutableMapOf<Int, PageHeadingRole>()
        val photoFlowMappings = mutableListOf<PhotoFlowMapping>()
        val photoAreaBlocks = blocks.filter {
            (it.kind == CustomTemplateBlockKind.PHOTO_LIST ||
                it.kind == CustomTemplateBlockKind.PHOTO_GRID ||
                it.kind == CustomTemplateBlockKind.PHOTO_TIMELINE) &&
                it.photoCategoryId !in PhotoFlowCategories.supportedIds
        }
        require(photoAreaBlocks.groupBy { it.photoCategoryId }.values.all { group ->
            group.map { it.photoCategoryLabel?.trim() }.distinct().size == 1
        }) { "Nama satu area foto harus konsisten di seluruh blok." }
        val photoCategories = photoAreaBlocks
            .map { block ->
                TemplatePhotoCategory(
                    categoryId = block.photoCategoryId,
                    label = requireText(block.photoCategoryLabel.orEmpty(), "Nama area foto"),
                )
            }
            .distinctBy { it.categoryId }
        require(PhotoFlowCategories.isValidCustom(photoCategories)) {
            "Area foto harus 1–8, memiliki ID stabil, dan nama berbeda."
        }
        val supportedPhotoCategoryIds = PhotoFlowCategories.ids(photoCategories)

        fun parse(text: String): List<TokenBlock> {
            require(text.length <= MAX_TEXT_CHARACTERS) {
                "Teks blok terlalu panjang (maksimal $MAX_TEXT_CHARACTERS karakter)."
            }
            val parsed = TemplateValidator.parse(text)
            require(parsed.unknownTokens.isEmpty()) {
                "Placeholder tidak dikenal: ${parsed.unknownTokens.distinct().joinToString(", ")}. Gunakan PETUGAS, TANGGAL, LOKASI, JUDUL, atau CATATAN."
            }
            scalarTokens += parsed.scalarTokens
            return parsed.blocks
        }

        fun parseTableCell(text: String): List<TokenBlock> {
            val tokens = mutableListOf<TokenBlock>()
            var offset = 0
            for (match in tableFieldMarker.findAll(text)) {
                tokens += parse(text.substring(offset, match.range.first))
                tokens += TokenBlock.ReportField(match.groupValues[1])
                offset = match.range.last + 1
            }
            tokens += parse(text.substring(offset))
            require(tokens.all { it is TokenBlock.Text || it is TokenBlock.Scalar || it is TokenBlock.ReportField }) {
                "Sel tabel hanya mendukung teks dan data laporan."
            }
            return tokens
        }

        val canvasPages = mutableListOf<com.fotolapor.poc.docx.CanvasPage>()
        blocks.forEach { block ->
            val headerStart = headerBlocks.size
            val bodyStart = bodyBlocks.size
            when (block.kind) {
                CustomTemplateBlockKind.HEADER -> {
                    val text = requireText(block.content, "Header")
                    headerText += text
                    headerBlocks += parse(text)
                    block.headingRole?.let { role ->
                        for (index in headerStart until headerBlocks.size) headingRoles[index] = role
                    }
                }
                CustomTemplateBlockKind.LOGO -> Unit
                CustomTemplateBlockKind.TEXT -> {
                    val text = requireText(block.content, "Teks")
                    bodyText += text
                    val tokens = parse(text)
                    bodyTokens += tokens
                    bodyBlocks += TemplateBodyBlock.Paragraph(tokens)
                }
                CustomTemplateBlockKind.FIELD -> {
                    val field = requireField(block.fieldName)
                    val label = requireText(block.fieldLabel.ifBlank { defaultLabels.getValue(field) }, "Label field")
                    val text = "$label: {{$field}}"
                    bodyText += text
                    val tokens = parse(text)
                    bodyTokens += tokens
                    bodyBlocks += TemplateBodyBlock.Paragraph(tokens)
                }
                CustomTemplateBlockKind.CUSTOM_FIELD -> {
                    val fieldId = block.fieldId
                    val label = requireText(block.fieldLabel, "Label kolom")
                    val optionType = block.fieldType == ReportFieldType.SINGLE_CHOICE ||
                        block.fieldType == ReportFieldType.CHECKLIST ||
                        block.fieldType == ReportFieldType.MULTIPLE_CHOICE ||
                        block.fieldType == ReportFieldType.REPEATABLE_ROW
                    val definition = TemplateFieldDefinition(
                        fieldId = fieldId,
                        type = block.fieldType,
                        label = label,
                        required = block.fieldRequired,
                        options = if (optionType) block.fieldOptions else emptyList(),
                        table = block.tableSettings?.takeIf { block.fieldType == ReportFieldType.REPEATABLE_ROW },
                        checklistResponseMode = if (block.fieldType == ReportFieldType.CHECKLIST) {
                            block.checklistResponseMode
                        } else com.fotolapor.poc.docx.ChecklistResponseMode.CHECKMARK,
                        noteAppearance = block.noteAppearance?.takeIf { block.fieldType == ReportFieldType.LONG_TEXT },
                    )
                    formFields += definition
                    val token = TokenBlock.ReportField(fieldId)
                    val tokens = if (block.showTitle) listOf(TokenBlock.Text("$label: "), token) else listOf(token)
                    if (block.showTitle) bodyText += "$label: "
                    bodyTokens += tokens
                    bodyBlocks += TemplateBodyBlock.Paragraph(tokens)
                }
                CustomTemplateBlockKind.PHOTO_LIST -> {
                    require(block.photoCategoryId in supportedPhotoCategoryIds) {
                        "Pilih kelompok foto yang tersedia."
                    }
                    photoFlowMappings += PhotoFlowMapping(block.photoCategoryId)
                    val token = if (block.explicitPhotoCategory) TokenBlock.PhotoCategory(block.photoCategoryId)
                    else TokenBlock.PhotoList
                    bodyTokens += token
                    bodyBlocks += TemplateBodyBlock.Paragraph(listOf(token))
                }
                CustomTemplateBlockKind.CANVAS -> {
                    require(block.canvasElements.isNotEmpty()) {
                        "Kanvas bebas harus memiliki setidaknya satu elemen."
                    }
                    val page = com.fotolapor.poc.docx.CanvasPage(block.canvasElements)
                    bodyBlocks += TemplateBodyBlock.Canvas(page)
                    canvasPages += page
                }
                CustomTemplateBlockKind.PHOTO_GRID -> {
                    require(block.photoCategoryId in supportedPhotoCategoryIds) {
                        "Pilih kelompok foto yang tersedia."
                    }
                    require(block.columns in 1..4) { "Grid foto harus memiliki 1–4 kolom." }
                    photoFlowMappings += PhotoFlowMapping(block.photoCategoryId)
                    if (block.showTitle && block.fieldLabel.isNotBlank()) {
                        val heading = requireText(block.fieldLabel.trim(), "Label nama foto").uppercase()
                        val headingTokens = listOf(TokenBlock.Text(heading))
                        bodyText += heading
                        bodyTokens += headingTokens
                        bodyBlocks += TemplateBodyBlock.Paragraph(headingTokens)
                    }
                    if (block.heroGallery) {
                        bodyBlocks += TemplateBodyBlock.HeroGallery(block.columns, block.threePhotoGallery)
                    } else {
                        val grid = TokenBlock.PhotoGrid(block.columns, block.photoGridStyle)
                        bodyTokens += grid
                        bodyBlocks += TemplateBodyBlock.Paragraph(listOf(grid))
                    }
                }
                CustomTemplateBlockKind.PHOTO_PAIR -> {
                    photoFlowMappings += PhotoFlowMapping("BEFORE")
                    photoFlowMappings += PhotoFlowMapping("AFTER")
                    val pair = TokenBlock.PhotoPair(
                        pairRepeat = block.pairRepeat,
                        pairRequired = block.pairRequired,
                        pairStudioRules = block.pairStudioRules,
                    )
                    bodyTokens += pair
                    bodyBlocks += TemplateBodyBlock.Paragraph(listOf(pair))
                }
                CustomTemplateBlockKind.PHOTO_TIMELINE -> {
                    require(block.photoCategoryId in supportedPhotoCategoryIds) {
                        "Pilih kelompok foto yang tersedia."
                    }
                    require(block.columns in 1..4) { "Timeline foto harus memiliki 1–4 kolom." }
                    photoFlowMappings += PhotoFlowMapping(block.photoCategoryId)
                    if (block.showTitle && block.fieldLabel.isNotBlank()) {
                        val heading = requireText(block.fieldLabel.trim(), "Label timeline")
                        val headingTokens = listOf(TokenBlock.Text(heading.uppercase()))
                        bodyText += heading
                        bodyTokens += headingTokens
                        bodyBlocks += TemplateBodyBlock.Paragraph(headingTokens)
                    }
                    val timeline = TokenBlock.PhotoTimeline(block.columns)
                    bodyTokens += timeline
                    bodyBlocks += TemplateBodyBlock.Paragraph(listOf(timeline))
                }
                CustomTemplateBlockKind.TABLE -> {
                    if (block.tableRows.isNotEmpty()) {
                        val referencedFieldIds = mutableSetOf<String>()
                        val rows = block.tableRows.map { row ->
                            row.map { text ->
                                val tokens = parseTableCell(text)
                                tokens.filterIsInstance<TokenBlock.ReportField>()
                                    .forEach { referencedFieldIds += it.fieldId }
                                tableCells += text
                                bodyTokens += tokens
                                TemplateCell(listOf(tokens))
                            }
                        }
                        val fields = block.tableFields.filter { it.fieldId in referencedFieldIds }
                        require(TemplateFormSchema.validate(fields, referencedFieldIds.toList()).isEmpty()) {
                            "Data dan placeholder di dalam tabel tidak sesuai."
                        }
                        formFields += fields
                        bodyBlocks += TemplateBodyBlock.Table(rows)
                        onBlockCompiled?.invoke(block.id, 0, 1)
                        return@forEach
                    }
                    val field = requireField(block.fieldName)
                    val label = requireText(block.fieldLabel.ifBlank { defaultLabels.getValue(field) }, "Label tabel")
                    val labelTokens = parse(label)
                    val valueTokens = parse("{{$field}}")
                    tableCells += label
                    tableCells += "{{$field}}"
                    bodyTokens += labelTokens
                    bodyTokens += valueTokens
                    bodyBlocks += TemplateBodyBlock.Table(
                        rows = listOf(
                            listOf(
                                TemplateCell(listOf(labelTokens)),
                                TemplateCell(listOf(valueTokens)),
                            ),
                        ),
                    )
                }
                CustomTemplateBlockKind.NOTES -> {
                    val label = requireText(block.fieldLabel.ifBlank { "Catatan" }, "Label catatan")
                    val text = "$label: {{CATATAN}}"
                    bodyText += text
                    val tokens = parse(text)
                    bodyTokens += tokens
                    bodyBlocks += TemplateBodyBlock.Paragraph(tokens)
                }
                CustomTemplateBlockKind.SIGNATURE -> {
                    val label = requireText(block.content.ifBlank { "Tanda tangan" }, "Label tanda tangan")
                    val text = "$label: __________________________"
                    val tokens = listOf(TokenBlock.Text(text))
                    bodyText += text
                    bodyTokens += tokens
                    bodyBlocks += TemplateBodyBlock.Paragraph(tokens)
                }
                CustomTemplateBlockKind.COMPANY_FOOTER -> {
                    require(companyFooter == null) { "Gunakan satu footer perusahaan untuk seluruh dokumen." }
                    companyFooter = TemplateCompanyFooter(block.content.trim(), block.footerShowPageNumbers)
                }
            }
            onBlockCompiled?.invoke(block.id, headerBlocks.size - headerStart, bodyBlocks.size - bodyStart)
        }
        require(TemplateFormSchema.validate(formFields, formFields.map { it.fieldId }).isEmpty()) {
            "Informasi tambahan tidak valid. Periksa nama, jenis, pilihan, dan ID field."
        }
        val preserveCatalogLayout = originalDocument?.omitEmptyBuiltInSections == true
        if (originalDocument?.omitEmptyBuiltInSections == true) {
            scalarTokens += originalDocument.scalarTokens
            val fieldOrder = originalDocument.formFields.mapIndexed { index, field -> field.fieldId to index }.toMap()
            formFields.sortBy { fieldOrder[it.fieldId] ?: Int.MAX_VALUE }
        }


        val images = listOfNotNull(logo)
        val document = TemplateDocument(
            blocks = bodyTokens,
            scalarTokens = scalarTokens,
            unknownTokens = emptyList(),
            bodyText = bodyText,
            headerText = headerText,
            tableCells = tableCells,
            imageParts = images.map { it.partName },
            images = images,
            headerBlocks = headerBlocks,
            pageMargins = originalDocument?.pageMargins ?: com.fotolapor.poc.docx.TemplatePageMargins(),
            schemaVersion = maxOf(
                originalDocument?.schemaVersion ?: 1,
                if (originalDocument?.editorialDesign != null)
                    com.fotolapor.poc.docx.TEMPLATE_EDITORIAL_SCHEMA_VERSION else 1,
                if (preserveCatalogLayout || blocks.any { it.heroGallery })
                    com.fotolapor.poc.docx.TEMPLATE_CATALOG_LAYOUT_SCHEMA_VERSION else 1,
                if (logo == null) 1 else 2,
                if (logoSettings == null) 1 else TEMPLATE_LOGO_SETTINGS_SCHEMA_VERSION,
                if (photosPerPage == null) 1 else TEMPLATE_PAGE_PHOTO_LIMIT_SCHEMA_VERSION,
                if (formFields.isEmpty()) 1 else TEMPLATE_FORM_SCHEMA_VERSION,
                if (formFields.any { it.type == ReportFieldType.REPEATABLE_ROW }) {
                    TEMPLATE_REPEATABLE_ROW_SCHEMA_VERSION
                } else {
                    1
                },
                if (formFields.any { it.type == ReportFieldType.MULTIPLE_CHOICE }) {
                    TEMPLATE_MULTIPLE_CHOICE_SCHEMA_VERSION
                } else {
                    1
                },
                if (photoFlowMappings.any { it.categoryId != "ALL" }) {
                    DOCX_PHOTO_MAPPING_SCHEMA_VERSION
                } else {
                    1
                },
                if (photoCategories.isEmpty()) 1 else TEMPLATE_PHOTO_CATEGORY_SCHEMA_VERSION,
                if (modernDesign) TEMPLATE_DESIGN_TOKENS_SCHEMA_VERSION else 1,
                if (canvasPages.isEmpty()) 1 else com.fotolapor.poc.docx.CanvasPage.CANVAS_SCHEMA_VERSION,
                if (documentPalette == com.fotolapor.poc.layout.DocumentPalette.DEFAULT) 1
                else com.fotolapor.poc.layout.DOCUMENT_PALETTE_SCHEMA_VERSION,
                if (blocks.any { it.kind == CustomTemplateBlockKind.PHOTO_GRID && it.photoGridStyle != null })
                    PHOTO_GRID_STYLE_SCHEMA_VERSION else 1,
                if (companyFooter != null || headingRoles.isNotEmpty()) TEMPLATE_PAGE_FURNITURE_SCHEMA_VERSION else 1,
                if (formFields.any { it.table != null }) com.fotolapor.poc.docx.TEMPLATE_TABLE_SETTINGS_SCHEMA_VERSION else 1,
                if (formFields.any { it.table?.columnWeights?.isNotEmpty() == true })
                    com.fotolapor.poc.docx.TEMPLATE_TABLE_WIDTH_SCHEMA_VERSION else 1,
                if (formFields.any { it.table?.hasCustomAppearance() == true })
                    com.fotolapor.poc.docx.TEMPLATE_TABLE_APPEARANCE_SCHEMA_VERSION else 1,
                if (formFields.any { it.checklistResponseMode != com.fotolapor.poc.docx.ChecklistResponseMode.CHECKMARK })
                    com.fotolapor.poc.docx.TEMPLATE_CHECKLIST_RESPONSE_SCHEMA_VERSION else 1,
                if (formFields.any { it.noteAppearance != null })
                    com.fotolapor.poc.docx.TEMPLATE_NOTE_APPEARANCE_SCHEMA_VERSION else 1,
            ),
            bodyBlocks = bodyBlocks,
            pageWidthPoints = orientation.pageWidthPoints,
            pageHeightPoints = orientation.pageHeightPoints,
            headerImageParts = images.map { it.partName },
            logoSettings = logoSettings,
            photoWatermarkDefaults = originalDocument?.photoWatermarkDefaults
                ?: com.fotolapor.poc.watermark.PhotoWatermarkConfig(),
            photosPerPage = photosPerPage,
            formFields = formFields,
            photoCategories = photoCategories,
            documentPalette = documentPalette,
            companyFooter = companyFooter,
            headingRoles = headingRoles,
            omitEmptyBuiltInSections = preserveCatalogLayout,
            photoCompositionV2 = originalDocument?.photoCompositionV2 == true,
            editorialDesign = originalDocument?.editorialDesign,
        )
        return document.copy(photoFlowMappings = photoFlowMappings)
    }

    fun editDefinition(document: TemplateDocument): CustomTemplateEditorDefinition {
        require(document.unknownTokens.isEmpty()) {
            "Template memiliki placeholder yang tidak dikenal dan hanya dapat diubah namanya."
        }
        require(
            PhotoFlowCategories.isValidCustom(document.photoCategories) &&
                (document.photoCategories.isEmpty() || document.schemaVersion >= TEMPLATE_PHOTO_CATEGORY_SCHEMA_VERSION),
        ) { "Kategori area template ini tidak valid; gunakan ubah nama agar isi tidak berubah." }
        val placeholders = document.photoFlowPlaceholders()
        val supportedPhotoCategoryIds = PhotoFlowCategories.ids(document.photoCategories)
        val photoMappings = when {
            document.photoFlowMappings.isEmpty() -> {
                require(document.schemaVersion < DOCX_PHOTO_MAPPING_SCHEMA_VERSION || placeholders.isEmpty()) {
                    "Pemetaan kelompok foto template tidak lengkap; gunakan ubah nama agar tidak kehilangan isi."
                }
                placeholders.map { PhotoFlowMapping(it.defaultCategoryId ?: "ALL") }
            }
            document.photoFlowMappings.size == placeholders.size &&
                document.photoFlowMappings.all {
                    it.categoryId in supportedPhotoCategoryIds && !it.allowRepeat
                } -> document.photoFlowMappings
            else -> throw IllegalArgumentException(
                "Pemetaan kategori foto ini tidak didukung editor; gunakan ubah nama agar tidak kehilangan isi.",
            )
        }
        val orientation = when {
            document.pageWidthPoints == CustomTemplatePageOrientation.PORTRAIT.pageWidthPoints &&
                document.pageHeightPoints == CustomTemplatePageOrientation.PORTRAIT.pageHeightPoints ->
                CustomTemplatePageOrientation.PORTRAIT
            document.pageWidthPoints == CustomTemplatePageOrientation.LANDSCAPE.pageWidthPoints &&
                document.pageHeightPoints == CustomTemplatePageOrientation.LANDSCAPE.pageHeightPoints ->
                CustomTemplatePageOrientation.LANDSCAPE
            else -> throw IllegalArgumentException(
                "Ukuran halaman template ini tidak didukung editor blok; gunakan ubah nama agar layout tetap utuh.",
            )
        }
        require(document.images.size <= 1 &&
            document.imageParts == document.images.map { it.partName } &&
            document.headerImageParts == document.imageParts
        ) {
            "Gambar di luar logo header tidak dapat diedit dengan aman; template hanya dapat diubah namanya."
        }
        val parsedHeaderGroups = document.headerText.map { text ->
            val parsed = TemplateValidator.parse(text)
            require(parsed.unknownTokens.isEmpty()) {
                "Header template memiliki placeholder yang tidak dikenal; gunakan ubah nama."
            }
            parsed.blocks
        }
        require(parsedHeaderGroups.flatten() == document.headerBlocks) {
            "Struktur header template tidak dapat direkonstruksi tanpa mengubah layout; gunakan ubah nama."
        }
        val bodyBlocks = document.bodyBlocks.ifEmpty {
            listOf(TemplateBodyBlock.Paragraph(document.blocks))
        }
        val flattenedBody = mutableListOf<TokenBlock>()
        val editorBlocks = mutableListOf<CustomTemplateBlock>()
        document.images.singleOrNull()?.let {
            editorBlocks += CustomTemplateBlock("edit-logo", CustomTemplateBlockKind.LOGO, logoSettings = document.logoSettings)
        }
        var headerIndex = 0
        document.headerText.forEachIndexed { index, text ->
            val count = parsedHeaderGroups[index].size
            val headingRole = document.headingRoles[headerIndex]
            require((headerIndex until headerIndex + count).all { document.headingRoles[it] == headingRole }) {
                "Jenjang judul template ini tidak dapat diedit tanpa mengubah tata letaknya."
            }
            headerIndex += count
            editorBlocks += CustomTemplateBlock(
                id = "edit-header-$index",
                kind = CustomTemplateBlockKind.HEADER,
                content = text,
                headingRole = headingRole,
            )
        }
        var photoMappingIndex = 0
        fun nextPhotoCategoryId(): String =
            photoMappings.getOrNull(photoMappingIndex++)?.categoryId ?: "ALL"
        fun photoCategoryLabel(categoryId: String): String? =
            document.photoCategories.firstOrNull { it.categoryId == categoryId }?.label

        
        bodyBlocks.forEachIndexed { index, bodyBlock ->
            when (bodyBlock) {
                is TemplateBodyBlock.HeroGallery -> {
                    val categoryId = nextPhotoCategoryId()
                    editorBlocks += CustomTemplateBlock(
                        id = "edit-body-$index",
                        kind = CustomTemplateBlockKind.PHOTO_GRID,
                        columns = bodyBlock.columns,
                        photoCategoryId = categoryId,
                        photoCategoryLabel = photoCategoryLabel(categoryId),
                        heroGallery = true,
                        threePhotoGallery = bodyBlock.threePhotoOnly,
                    )
                }
                is TemplateBodyBlock.Canvas -> editorBlocks += CustomTemplateBlock(
                    id = "edit-canvas-$index",
                    kind = CustomTemplateBlockKind.CANVAS,
                    canvasElements = bodyBlock.page.elements,
                )
                is TemplateBodyBlock.Paragraph -> {
                    flattenedBody += bodyBlock.blocks
                    val reportFieldToken = bodyBlock.blocks.lastOrNull() as? TokenBlock.ReportField
                    val reportField = reportFieldToken?.let { token ->
                        document.formFields.singleOrNull { it.fieldId == token.fieldId }
                    }
                    val block = if (reportField != null) {
                        val labelPrefix = tokensToEditableText(bodyBlock.blocks.dropLast(1))
                        require(labelPrefix.isEmpty() || labelPrefix.endsWith(": ")) {
                            "Field kustom memiliki label yang tidak didukung editor."
                        }
                        CustomTemplateBlock(
                            id = "edit-body-$index",
                            kind = CustomTemplateBlockKind.CUSTOM_FIELD,
                            fieldId = reportField.fieldId,
                            fieldType = reportField.type,
                            fieldRequired = reportField.required,
                            fieldOptions = reportField.options,
                            tableSettings = reportField.table,
                            checklistResponseMode = reportField.checklistResponseMode,
                            noteAppearance = reportField.noteAppearance,
                            fieldLabel = if (labelPrefix.isEmpty()) reportField.label else labelPrefix.removeSuffix(": "),
                            showTitle = labelPrefix.isNotEmpty(),
                        )
                    } else {
                        when (val only = bodyBlock.blocks.singleOrNull()) {
                            TokenBlock.PhotoList -> {
                                val categoryId = nextPhotoCategoryId()
                                CustomTemplateBlock(
                                    "edit-body-$index",
                                    CustomTemplateBlockKind.PHOTO_LIST,
                                    photoCategoryId = categoryId,
                                    photoCategoryLabel = photoCategoryLabel(categoryId),
                                )
                            }
                            is TokenBlock.PhotoCategory -> {
                                val categoryId = nextPhotoCategoryId()
                                require(categoryId == only.category) {
                                    "Pemetaan kategori foto tidak cocok dengan kategori placeholder."
                                }
                                CustomTemplateBlock(
                                    "edit-body-$index",
                                    CustomTemplateBlockKind.PHOTO_LIST,
                                    photoCategoryId = categoryId,
                                    photoCategoryLabel = photoCategoryLabel(categoryId),
                                    explicitPhotoCategory = true,
                                )
                            }
                            is TokenBlock.PhotoGrid -> {
                                val categoryId = nextPhotoCategoryId()
                                CustomTemplateBlock(
                                    "edit-body-$index",
                                    CustomTemplateBlockKind.PHOTO_GRID,
                                    columns = only.columns,
                                    photoCategoryId = categoryId,
                                    photoCategoryLabel = photoCategoryLabel(categoryId),
                                    photoGridStyle = only.style,
                                )
                            }
                            is TokenBlock.PhotoTimeline -> {
                                val categoryId = nextPhotoCategoryId()
                                CustomTemplateBlock(
                                    "edit-body-$index",
                                    CustomTemplateBlockKind.PHOTO_TIMELINE,
                                    columns = only.columns,
                                    photoCategoryId = categoryId,
                                    photoCategoryLabel = photoCategoryLabel(categoryId),
                                )
                            }
                            is TokenBlock.PhotoPair -> {
                                require(
                                    nextPhotoCategoryId() == "BEFORE" &&
                                        nextPhotoCategoryId() == "AFTER" &&
                                        only.leftCategory == "BEFORE" &&
                                        only.rightCategory == "AFTER",
                                ) { "Perbandingan ini harus memakai kelompok Sebelum dan Sesudah." }
                                CustomTemplateBlock(
                                    "edit-body-$index",
                                    CustomTemplateBlockKind.PHOTO_PAIR,
                                    pairRepeat = only.pairRepeat,
                                    pairRequired = only.pairRequired,
                                    pairStudioRules = only.pairStudioRules,
                                )
                            }
                            else -> CustomTemplateBlock(
                                "edit-body-$index",
                                CustomTemplateBlockKind.TEXT,
                                content = tokensToEditableText(bodyBlock.blocks),
                            )
                        }
                    }
                    editorBlocks += block
                }
                is TemplateBodyBlock.Table -> {
                    if (document.omitEmptyBuiltInSections && bodyBlock.rows.size > 1) {
                        val fieldIds = mutableSetOf<String>()
                        val rows = bodyBlock.rows.map { row ->
                            row.map { cell ->
                                val tokens = cell.paragraphs.single()
                                flattenedBody += tokens
                                buildString {
                                    for (token in tokens) {
                                        if (token is TokenBlock.ReportField) {
                                            fieldIds += token.fieldId
                                            append("{{FIELD:").append(token.fieldId).append("}}")
                                        } else {
                                            append(tokensToEditableText(listOf(token)))
                                        }
                                    }
                                }
                            }
                        }
                        editorBlocks += CustomTemplateBlock(
                            id = "edit-body-$index",
                            kind = CustomTemplateBlockKind.TABLE,
                            tableRows = rows,
                            tableFields = document.formFields.filter { it.fieldId in fieldIds },
                        )
                        return@forEachIndexed
                    }
                    require(bodyBlock.rows.size == 1 && bodyBlock.rows.single().size == 2) {
                        "Tabel lebih dari satu baris atau dua kolom hanya dapat diubah namanya agar tidak kehilangan isi."
                    }
                    val cells = bodyBlock.rows.single()
                    val labelTokens = cells[0].paragraphs.flatten()
                    val valueTokens = cells[1].paragraphs.flatten()
                    val field = valueTokens.singleOrNull() as? TokenBlock.Scalar
                    require(field != null && cells.all { it.paragraphs.size == 1 }) {
                        "Tabel ini tidak sesuai format field sederhana; gunakan ubah nama agar tetap utuh."
                    }
                    flattenedBody += labelTokens
                    flattenedBody += valueTokens
                    editorBlocks += CustomTemplateBlock(
                        id = "edit-body-$index",
                        kind = CustomTemplateBlockKind.TABLE,
                        fieldName = field.name,
                        fieldLabel = tokensToEditableText(labelTokens),
                    )
                }
            }
        }
        require(flattenedBody == document.blocks) {
            "Susunan blok template tidak konsisten; gunakan ubah nama agar tidak mengubah isi."
        }
        document.companyFooter?.let { footer ->
            editorBlocks += CustomTemplateBlock(
                id = "edit-company-footer", kind = CustomTemplateBlockKind.COMPANY_FOOTER,
                content = footer.text, footerShowPageNumbers = footer.showPageNumbers,
            )
        }
        require(editorBlocks.isNotEmpty() && editorBlocks.size <= MAX_BLOCKS) {
            "Jumlah blok template tidak didukung editor; gunakan ubah nama."
        }
        return CustomTemplateEditorDefinition(
            blocks = editorBlocks,
            logo = document.images.singleOrNull(),
            orientation = orientation,
            photosPerPage = document.photosPerPage,
            formFields = document.formFields,
        )
    }

    private fun tokensToEditableText(tokens: List<TokenBlock>): String = buildString {
        tokens.forEach { token ->
            when (token) {
                is TokenBlock.Text -> append(token.value)
                is TokenBlock.Scalar -> append("{{").append(token.name).append("}}")
                is TokenBlock.ReportField,
                TokenBlock.PhotoList, is TokenBlock.PhotoGrid,
                is TokenBlock.PhotoCategory, is TokenBlock.PhotoPair,
                is TokenBlock.PhotoTimeline, is TokenBlock.InlineImage,
                -> throw IllegalArgumentException(
                    "Blok foto atau gambar ini tidak dapat diubah sebagai teks; gunakan ubah nama.",
                )
            }
        }
    }

    private fun requireField(field: String): String {
        require(field in scalarNames) { "Field template tidak didukung." }
        return field
    }

    private fun requireText(value: String, description: String): String {
        require(value.isNotBlank()) { "$description tidak boleh kosong." }
        require(value.length <= MAX_TEXT_CHARACTERS) {
            "$description terlalu panjang (maksimal $MAX_TEXT_CHARACTERS karakter)."
        }
        require(value.none(Char::isISOControl)) { "$description mengandung karakter kontrol." }
        return value
    }

    private const val MAX_BLOCKS = 64
    private const val MAX_TEXT_CHARACTERS = 2_000
}
