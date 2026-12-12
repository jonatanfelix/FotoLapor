package com.fotolapor.poc.template

import com.fotolapor.poc.docx.CanvasElement
import com.fotolapor.poc.docx.CanvasGeometry
import com.fotolapor.poc.docx.CanvasElementKind
import com.fotolapor.poc.docx.CanvasFontFamily
import com.fotolapor.poc.docx.CanvasPage
import com.fotolapor.poc.docx.CanvasTypography
import com.fotolapor.poc.docx.TemplateBodyBlock
import com.fotolapor.poc.docx.TemplateCell
import com.fotolapor.poc.docx.TemplateDocument
import com.fotolapor.poc.docx.TemplateImage
import com.fotolapor.poc.docx.TemplateLogoAlignment
import com.fotolapor.poc.docx.TemplateLogoSettings
import com.fotolapor.poc.docx.TemplateLogoSize
import com.fotolapor.poc.docx.TEMPLATE_LOGO_SETTINGS_SCHEMA_VERSION
import com.fotolapor.poc.docx.TemplatePageMargins
import com.fotolapor.poc.docx.TokenBlock
import com.fotolapor.poc.docx.ReportFieldType
import com.fotolapor.poc.docx.TemplateFieldDefinition
import com.fotolapor.poc.docx.TemplateFieldOption
import com.fotolapor.poc.docx.TemplatePhotoCategory
import com.fotolapor.poc.docx.TEMPLATE_MULTIPLE_CHOICE_SCHEMA_VERSION
import com.fotolapor.poc.docx.TEMPLATE_DESIGN_TOKENS_SCHEMA_VERSION
import com.fotolapor.poc.docx.TEMPLATE_PHOTO_CATEGORY_SCHEMA_VERSION
import com.fotolapor.poc.docx.MAX_TEMPLATE_PHOTO_CATEGORIES
import com.fotolapor.poc.docx.MAX_TEMPLATE_PHOTO_CATEGORY_ID_BYTES
import com.fotolapor.poc.docx.MAX_TEMPLATE_PHOTO_CATEGORY_LABEL_BYTES
import com.fotolapor.poc.watermark.PhotoWatermarkConfig
import com.fotolapor.poc.docx.DOCX_PHOTO_MAPPING_SCHEMA_VERSION
import com.fotolapor.poc.docx.TEMPLATE_PAGE_PHOTO_LIMIT_SCHEMA_VERSION
import com.fotolapor.poc.docx.TEMPLATE_FORM_SCHEMA_VERSION
import com.fotolapor.poc.docx.TEMPLATE_REPEATABLE_ROW_SCHEMA_VERSION
import com.fotolapor.poc.docx.PhotoFlowCategories
import com.fotolapor.poc.docx.MAX_TEMPLATE_PHOTOS_PER_PAGE
import com.fotolapor.poc.docx.PhotoFlowMapping
import com.fotolapor.poc.docx.photoFlowPlaceholders
import com.fotolapor.poc.layout.DOCUMENT_PALETTE_SCHEMA_VERSION
import com.fotolapor.poc.layout.DocumentPalette
import java.io.BufferedInputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.CodingErrorAction
import java.util.UUID

internal enum class TemplateStoreError {
    INVALID_NAME, INVALID_ID, INVALID_SOURCE_KIND, UNKNOWN_PLACEHOLDER, UNSUPPORTED_SCHEMA,
    TEMPLATE_LIMIT_REACHED, REVISION_CONFLICT, REVISION_UNAVAILABLE,
    SIZE_LIMIT_EXCEEDED, CORRUPT, STORAGE_FAILURE
}

internal class TemplateStoreException(
    val code: TemplateStoreError,
    message: String,
    cause: Throwable? = null
) : Exception(message, cause)

internal data class StoredTemplate(
    val id: String,
    val name: String,
    val schemaVersion: Int,
    val contentRevision: Int = 1,
    val sourceKind: String = "IN_APP",
    val contentSha256: String = "",
    val isDeleted: Boolean = false,
)

internal data class StoredTemplateRevision(
    val metadata: StoredTemplate,
    val document: TemplateDocument,
)

/** App-private, versioned persistence for reusable normalized DOCX templates. */
internal class TemplateDocumentStore(private val directory: File) {
    fun list(): List<StoredTemplate> {
        ensureDirectory()
        return templateFiles()
            .filterNot { deletedMarkerFor(idFromFile(it)).isFile }
            .sortedBy { it.name }
            .map { file ->
                try {
                    val (latestFile, header) = latestHeaderFor(idFromFile(file))
                    if (header.contentSha256.isNotEmpty()) {
                        header
                    } else {
                        readRecord(latestFile, header.id).metadata
                    }
                } catch (error: TemplateStoreException) {
                    throw error
                } catch (error: Exception) {
                    throw corrupt(error)
                }
            }
    }

    fun delete(id: String): Boolean {
        val file = fileFor(id)
        if (!file.exists()) return false
        if (!file.isFile || !file.delete()) {
            throw TemplateStoreException(TemplateStoreError.STORAGE_FAILURE, "Template tidak dapat dihapus.")
        }
        return true
    }

    /** Hides a template from selection and retains its immutable file for pinned reports/jobs. */
    fun softDelete(id: String): Boolean {
        val source = fileFor(id)
        if (!source.isFile) return false
        val marker = deletedMarkerFor(id)
        if (marker.exists()) return false
        ensureDirectory()
        val temporary = try {
            File.createTempFile("template-deleted-", ".tmp", directory)
        } catch (error: Exception) {
            throw storageFailure(error)
        }
        try {
            FileOutputStream(temporary).use { fileOutput ->
                val output = DataOutputStream(BufferedOutputStream(fileOutput))
                output.writeInt(DELETED_MARKER_MAGIC)
                output.writeLong(System.currentTimeMillis())
                output.flush()
                fileOutput.fd.sync()
            }
            if (!temporary.renameTo(marker)) {
                temporary.delete()
                if (marker.isFile) return false
                throw TemplateStoreException(TemplateStoreError.STORAGE_FAILURE, "Template tidak dapat diarsipkan.")
            }
            return true
        } catch (error: TemplateStoreException) {
            temporary.delete()
            throw error
        } catch (error: Exception) {
            temporary.delete()
            throw storageFailure(error)
        }
    }

    fun save(
        name: String,
        template: TemplateDocument,
        sourceKind: String = SOURCE_KIND_IN_APP,
    ): StoredTemplate {
        validateTemplateName(name)
        validateSourceKind(sourceKind)
        val storedDocument = normalizedDocument(template)
        validateDocument(storedDocument, sourceKind, forSave = true)
        ensureDirectory()
        val activeCount = templateFiles().count { !deletedMarkerFor(idFromFile(it)).isFile }
        if (activeCount >= MAX_CUSTOM_TEMPLATES) {
            throw TemplateStoreException(
                TemplateStoreError.TEMPLATE_LIMIT_REACHED,
                "Maksimal tiga template kustom tersimpan. Kelola template lama atau batalkan."
            )
        }

        val id = UUID.randomUUID().toString()
        return writeRecord(
            id = id,
            destination = fileFor(id),
            name = name,
            document = storedDocument,
            contentRevision = INITIAL_CONTENT_REVISION,
            sourceKind = sourceKind,
            contentSha256 = documentSha256(name, storedDocument),
        )
    }

    fun saveRevision(
        id: String,
        expectedContentRevision: Int,
        name: String,
        template: TemplateDocument,
    ): StoredTemplate {
        validateTemplateName(name)
        val current = latestRecordFor(id)
        if (current.metadata.isDeleted) {
            throw TemplateStoreException(
                TemplateStoreError.REVISION_UNAVAILABLE,
                "Template yang diarsipkan tidak dapat diedit.",
            )
        }
        if (current.metadata.contentRevision != expectedContentRevision) {
            throw TemplateStoreException(
                TemplateStoreError.REVISION_CONFLICT,
                "Template berubah sejak dibuka. Muat ulang versi terbaru sebelum menyimpan.",
            )
        }
        if (expectedContentRevision == Int.MAX_VALUE) {
            throw TemplateStoreException(
                TemplateStoreError.STORAGE_FAILURE,
                "Versi template tidak dapat ditambah lagi.",
            )
        }
        val storedDocument = normalizedDocument(template)
        validateDocument(storedDocument, current.metadata.sourceKind, forSave = true)
        val contentSha256 = documentSha256(name, storedDocument)
        if (contentSha256 == current.metadata.contentSha256) return current.metadata

        val nextRevision = expectedContentRevision + 1
        val destination = revisionFileFor(id, nextRevision)
        if (destination.exists()) throw corrupt()
        return writeRecord(
            id = id,
            destination = destination,
            name = name,
            document = storedDocument,
            contentRevision = nextRevision,
            sourceKind = current.metadata.sourceKind,
            contentSha256 = contentSha256,
        )
    }

    fun load(id: String): TemplateDocument = latestRecordFor(id).document

    fun loadPinnedRevision(
        id: String,
        contentRevision: Int,
        schemaVersion: Int,
        contentSha256: String,
    ): StoredTemplateRevision {
        if (contentRevision < INITIAL_CONTENT_REVISION ||
            !isSupportedSchemaVersion(schemaVersion) ||
            !SHA256_PATTERN.matches(contentSha256)
        ) {
            throw revisionUnavailable()
        }
        val record = recordForRevision(id, contentRevision)
        if (record.metadata.contentRevision != contentRevision ||
            record.metadata.schemaVersion != schemaVersion ||
            record.metadata.contentSha256 != contentSha256
        ) {
            throw revisionUnavailable()
        }
        return record
    }

    private fun normalizedDocument(template: TemplateDocument): TemplateDocument {
        val requiredSchemaVersion = maxOf(
            if (template.photoFlowMappings.isNotEmpty()) DOCX_PHOTO_MAPPING_SCHEMA_VERSION else MIN_SCHEMA_VERSION,
            if (template.photosPerPage != null) TEMPLATE_PAGE_PHOTO_LIMIT_SCHEMA_VERSION else MIN_SCHEMA_VERSION,
            if (template.photoWatermarkDefaults != PhotoWatermarkConfig()) WATERMARK_SCHEMA_VERSION else MIN_SCHEMA_VERSION,
            if (template.formFields.isEmpty()) MIN_SCHEMA_VERSION else {
                maxOf(
                    TEMPLATE_FORM_SCHEMA_VERSION,
                    if (template.formFields.any { it.type == ReportFieldType.REPEATABLE_ROW }) {
                        TEMPLATE_REPEATABLE_ROW_SCHEMA_VERSION
                    } else {
                        MIN_SCHEMA_VERSION
                    },
                    if (template.formFields.any { it.type == ReportFieldType.MULTIPLE_CHOICE }) {
                        TEMPLATE_MULTIPLE_CHOICE_SCHEMA_VERSION
                    } else {
                        MIN_SCHEMA_VERSION
                    },
                    if (template.formFields.any {
                        it.checklistResponseMode != com.fotolapor.poc.docx.ChecklistResponseMode.CHECKMARK
                    }) com.fotolapor.poc.docx.TEMPLATE_CHECKLIST_RESPONSE_SCHEMA_VERSION else MIN_SCHEMA_VERSION,
                )
            },
            if (template.photoCategories.isEmpty()) MIN_SCHEMA_VERSION
            else TEMPLATE_PHOTO_CATEGORY_SCHEMA_VERSION,
            if (template.documentPalette == DocumentPalette.DEFAULT) MIN_SCHEMA_VERSION
            else DOCUMENT_PALETTE_SCHEMA_VERSION,
            if (template.logoSettings == null) MIN_SCHEMA_VERSION else TEMPLATE_LOGO_SETTINGS_SCHEMA_VERSION,
            if (template.formFields.any { it.noteAppearance != null })
                com.fotolapor.poc.docx.TEMPLATE_NOTE_APPEARANCE_SCHEMA_VERSION else MIN_SCHEMA_VERSION,
            if (template.omitEmptyBuiltInSections || template.bodyBlocks.any { it is TemplateBodyBlock.HeroGallery })
                com.fotolapor.poc.docx.TEMPLATE_CATALOG_LAYOUT_SCHEMA_VERSION else MIN_SCHEMA_VERSION,
            if (template.editorialDesign != null)
                com.fotolapor.poc.docx.TEMPLATE_EDITORIAL_SCHEMA_VERSION else MIN_SCHEMA_VERSION,
            if (template.photoCompositionV2)
                com.fotolapor.poc.docx.TEMPLATE_PHOTO_COMPOSITION_SCHEMA_VERSION else MIN_SCHEMA_VERSION,
            template.schemaVersion,
        )
        return template.copy(schemaVersion = requiredSchemaVersion)
    }

    private fun writeRecord(
        id: String,
        destination: File,
        name: String,
        document: TemplateDocument,
        contentRevision: Int,
        sourceKind: String,
        contentSha256: String,
    ): StoredTemplate {
        val temporary = try {
            File.createTempFile("template-revision-", ".tmp", directory)
        } catch (error: Exception) {
            throw storageFailure(error)
        }
        try {
            FileOutputStream(temporary).use { fileOutput ->
                val bounded = LimitedOutputStream(fileOutput, MAX_STORED_BYTES)
                val output = DataOutputStream(BufferedOutputStream(bounded))
                writeHeader(
                    output,
                    name,
                    document.schemaVersion,
                    contentRevision,
                    sourceKind,
                    contentSha256,
                )
                writeDocument(output, document)
                output.flush()
                fileOutput.fd.sync()
            }
            if (!temporary.renameTo(destination)) {
                throw TemplateStoreException(TemplateStoreError.STORAGE_FAILURE, "Template tidak dapat disimpan.")
            }
            return StoredTemplate(
                id = id,
                name = name,
                schemaVersion = document.schemaVersion,
                contentRevision = contentRevision,
                sourceKind = sourceKind,
                contentSha256 = contentSha256,
            )
        } catch (error: TemplateStoreException) {
            temporary.delete()
            throw error
        } catch (error: Exception) {
            temporary.delete()
            throw storageFailure(error)
        }
    }

    private fun latestRecordFor(id: String): StoredTemplateRevision {
        val (file, header) = latestHeaderFor(id)
        return readRecord(file, header.id)
    }

    private fun latestHeaderFor(id: String): Pair<File, StoredTemplate> {
        val baseFile = fileFor(id)
        if (!baseFile.isFile) {
            throw TemplateStoreException(TemplateStoreError.INVALID_ID, "Template tidak ditemukan.")
        }
        val candidates = buildList {
            add(baseFile)
            addAll(revisionFilesFor(id))
        }.map { file ->
            val header = readHeaderOnly(file, id)
            val fileRevision = if (file == baseFile) null else revisionNumberFromFile(file, id)
            if (fileRevision != null && header.contentRevision != fileRevision) throw corrupt()
            file to header
        }.sortedBy { it.second.contentRevision }
        candidates.forEachIndexed { index, (_, header) ->
            if (header.contentRevision != index + INITIAL_CONTENT_REVISION) throw corrupt()
        }
        return candidates.last()
    }

    private fun recordForRevision(id: String, contentRevision: Int): StoredTemplateRevision {
        latestHeaderFor(id)
        val baseFile = fileFor(id)
        val baseHeader = readHeaderOnly(baseFile, id)
        val file = if (baseHeader.contentRevision == contentRevision) {
            baseFile
        } else {
            revisionFileFor(id, contentRevision).takeIf(File::isFile) ?: throw revisionUnavailable()
        }
        val record = readRecord(file, id)
        if (record.metadata.contentRevision != contentRevision) throw revisionUnavailable()
        return record
    }

    private fun readHeaderOnly(file: File, id: String): StoredTemplate =
        DataInputStream(BufferedInputStream(FileInputStream(file))).use { input -> readHeader(input, id) }

    private fun readRecord(file: File, id: String): StoredTemplateRevision {
        if (file.length() > MAX_STORED_BYTES) {
            throw TemplateStoreException(TemplateStoreError.SIZE_LIMIT_EXCEEDED, "Ukuran template tersimpan melebihi batas aman.")
        }
        try {
            DataInputStream(BufferedInputStream(FileInputStream(file))).use { input ->
                val header = readHeader(input, id)
                val document = readDocument(input, header.schemaVersion)
                if (input.read() != -1) throw corrupt()
                validateDocument(document, header.sourceKind)
                val contentSha256 = documentSha256(header.name, document)
                if (header.contentSha256.isNotEmpty() && contentSha256 != header.contentSha256) throw corrupt()
                return StoredTemplateRevision(header.copy(contentSha256 = contentSha256), document)
            }
        } catch (error: TemplateStoreException) {
            throw error
        } catch (error: Exception) {
            throw corrupt(error)
        }
    }

    private fun revisionFilesFor(id: String): List<File> {
        if (!ID_PATTERN.matches(id)) throw TemplateStoreException(TemplateStoreError.INVALID_ID, "Template tidak ditemukan.")
        val files = directory.listFiles()
            ?: throw TemplateStoreException(TemplateStoreError.STORAGE_FAILURE, "Penyimpanan template tidak dapat dibaca.")
        return files.filter { file ->
            file.isFile && file.name.startsWith("$id.rev-") && file.name.endsWith(REVISION_FILE_EXTENSION)
        }.sortedBy { revisionNumberFromFile(it, id) }
    }

    private fun revisionNumberFromFile(file: File, id: String): Int {
        val version = file.name.removePrefix("$id.rev-").removeSuffix(REVISION_FILE_EXTENSION).toIntOrNull()
        if (version == null || version < 2 || file.name != "$id.rev-$version$REVISION_FILE_EXTENSION") throw corrupt()
        return version
    }

    private fun revisionFileFor(id: String, contentRevision: Int): File {
        if (!ID_PATTERN.matches(id) || contentRevision < 2) {
            throw TemplateStoreException(TemplateStoreError.INVALID_ID, "Versi template tidak ditemukan.")
        }
        val root = try { directory.canonicalFile } catch (error: Exception) { throw storageFailure(error) }
        val file = File(directory, "$id.rev-$contentRevision$REVISION_FILE_EXTENSION")
        val parent = try { file.canonicalFile.parentFile } catch (error: Exception) { throw storageFailure(error) }
        if (parent != root) throw TemplateStoreException(TemplateStoreError.INVALID_ID, "Versi template tidak ditemukan.")
        return file
    }

    private fun revisionUnavailable() = TemplateStoreException(
        TemplateStoreError.REVISION_UNAVAILABLE,
        "Versi template laporan tidak tersedia.",
    )


    private fun fileFor(id: String): File {
        if (!ID_PATTERN.matches(id)) throw TemplateStoreException(TemplateStoreError.INVALID_ID, "Template tidak ditemukan.")
        val root = try { directory.canonicalFile } catch (error: Exception) { throw storageFailure(error) }
        val file = File(directory, "$id$FILE_EXTENSION")
        val parent = try { file.canonicalFile.parentFile } catch (error: Exception) { throw storageFailure(error) }
        if (parent != root) throw TemplateStoreException(TemplateStoreError.INVALID_ID, "Template tidak ditemukan.")
        return file
    }

    private fun deletedMarkerFor(id: String): File {
        if (!ID_PATTERN.matches(id)) throw TemplateStoreException(TemplateStoreError.INVALID_ID, "Template tidak ditemukan.")
        val root = try { directory.canonicalFile } catch (error: Exception) { throw storageFailure(error) }
        val marker = File(directory, "$id$DELETED_MARKER_EXTENSION")
        val parent = try { marker.canonicalFile.parentFile } catch (error: Exception) { throw storageFailure(error) }
        if (parent != root) throw TemplateStoreException(TemplateStoreError.INVALID_ID, "Template tidak ditemukan.")
        return marker
    }

    private fun idFromFile(file: File): String {
        val id = file.name.removeSuffix(FILE_EXTENSION)
        if (!ID_PATTERN.matches(id)) throw corrupt()
        return id
    }

    private fun templateFiles(): List<File> = directory.listFiles { file ->
        file.isFile && file.name.endsWith(FILE_EXTENSION)
    }?.toList() ?: throw TemplateStoreException(TemplateStoreError.STORAGE_FAILURE, "Penyimpanan template tidak dapat dibaca.")

    private fun ensureDirectory() {
        if (directory.isDirectory) return
        if (directory.exists() || !directory.mkdirs()) {
            throw TemplateStoreException(TemplateStoreError.STORAGE_FAILURE, "Penyimpanan template tidak tersedia.")
        }
    }

    private fun validateSourceKind(sourceKind: String) {
        if (sourceKind !in TEMPLATE_SOURCE_KINDS) {
            throw TemplateStoreException(TemplateStoreError.INVALID_SOURCE_KIND, "Sumber template tidak didukung.")
        }
    }

    private fun validateDocument(document: TemplateDocument, sourceKind: String, forSave: Boolean = false) {
        if (!isSupportedSchemaVersion(document.schemaVersion)) {
            throw TemplateStoreException(TemplateStoreError.UNSUPPORTED_SCHEMA, "Versi template tidak didukung.")
        }
        if (document.unknownTokens.isNotEmpty()) {
            throw TemplateStoreException(TemplateStoreError.UNKNOWN_PLACEHOLDER, "Placeholder yang belum dikenal tidak dapat disimpan.")
        }
        if (document.scalarTokens.any { it !in SCALAR_NAMES }) throw corrupt()
        val photoFlowPlaceholders = document.photoFlowPlaceholders()
        val allowedPhotoCategories = if (sourceKind == SOURCE_KIND_DOCX) {
            PhotoFlowCategories.supportedIds
        } else {
            PhotoFlowCategories.ids(document.photoCategories)
        }
        if (document.photoFlowMappings.size > MAX_ITEMS ||
            document.photoFlowMappings.any { it.categoryId !in allowedPhotoCategories } ||
            (sourceKind == SOURCE_KIND_DOCX &&
                document.schemaVersion >= DOCX_PHOTO_MAPPING_SCHEMA_VERSION &&
                document.photoFlowMappings.size != photoFlowPlaceholders.size) ||
            (document.schemaVersion < DOCX_PHOTO_MAPPING_SCHEMA_VERSION &&
                document.photoFlowMappings.isNotEmpty())
        ) {
            throw corrupt()
        }
        if (!PhotoFlowCategories.isValidCustom(document.photoCategories) ||
            (document.photoCategories.isNotEmpty() &&
                (sourceKind != SOURCE_KIND_IN_APP ||
                    document.schemaVersion < TEMPLATE_PHOTO_CATEGORY_SCHEMA_VERSION))
        ) {
            throw corrupt()
        }
        if (document.photosPerPage != null &&
            (sourceKind != SOURCE_KIND_IN_APP ||
                document.schemaVersion < TEMPLATE_PAGE_PHOTO_LIMIT_SCHEMA_VERSION ||
                document.photosPerPage !in 1..MAX_TEMPLATE_PHOTOS_PER_PAGE)
        ) {
            throw corrupt()
        }
        val fieldReferences = reportFieldReferences(document)
        if (document.formFields.size > MAX_FORM_FIELDS ||
            ((sourceKind != SOURCE_KIND_IN_APP || document.schemaVersion < TEMPLATE_FORM_SCHEMA_VERSION) &&
                (document.formFields.isNotEmpty() || fieldReferences.isNotEmpty())) ||
            (document.formFields.any { it.type == ReportFieldType.REPEATABLE_ROW } &&
                (sourceKind != SOURCE_KIND_IN_APP ||
                    document.schemaVersion < TEMPLATE_REPEATABLE_ROW_SCHEMA_VERSION)) ||
            (document.formFields.any { it.type == ReportFieldType.MULTIPLE_CHOICE } &&
                (sourceKind != SOURCE_KIND_IN_APP ||
                    document.schemaVersion < TEMPLATE_MULTIPLE_CHOICE_SCHEMA_VERSION)) ||
            document.formFields.any { field ->
                field.checklistResponseMode != com.fotolapor.poc.docx.ChecklistResponseMode.CHECKMARK &&
                    (field.type != ReportFieldType.CHECKLIST ||
                        document.schemaVersion < com.fotolapor.poc.docx.TEMPLATE_CHECKLIST_RESPONSE_SCHEMA_VERSION)
            } ||
            document.formFields.any { field ->
                field.noteAppearance != null && (field.type != ReportFieldType.LONG_TEXT ||
                    document.schemaVersion < com.fotolapor.poc.docx.TEMPLATE_NOTE_APPEARANCE_SCHEMA_VERSION)
            } ||
            TemplateFormSchema.validate(document.formFields, fieldReferences).isNotEmpty()
        ) {
            throw corrupt()
        }
        val imagePartNames = document.imageParts.toSet()
        validateTokens(document.blocks, document.schemaVersion, imagePartNames)
        validateTokens(document.headerBlocks, document.schemaVersion, imagePartNames, allowInlineImages = false)
        document.bodyBlocks.forEach { block ->
            when (block) {
                is TemplateBodyBlock.Paragraph ->
                    validateTokens(block.blocks, document.schemaVersion, imagePartNames)
                is TemplateBodyBlock.HeroGallery -> if (
                    sourceKind != SOURCE_KIND_IN_APP ||
                    document.schemaVersion < com.fotolapor.poc.docx.TEMPLATE_CATALOG_LAYOUT_SCHEMA_VERSION ||
                    block.columns !in 1..4
                ) throw corrupt()
                is TemplateBodyBlock.Canvas -> {
                    val page = block.page
                    if (page.elements.size > com.fotolapor.poc.docx.CanvasPage.MAX_CANVAS_ELEMENTS) throw corrupt()
                    page.elements.forEach { element ->
                        if (CanvasGeometry.exceedsPage(
                                element,
                                document.pageWidthPoints,
                                document.pageHeightPoints,
                            ) ||
                            (forSave && CanvasGeometry.crossesFooter(element, document.pageHeightPoints))
                        ) {
                            throw corrupt()
                        }
                    }
                }
                is TemplateBodyBlock.Table -> {
                    if (block.rows.size > MAX_TABLE_ROWS || block.rows.any { it.size > MAX_TABLE_COLUMNS }) throw corrupt()
                    block.rows.flatten().forEach { cell ->
                        if (cell.paragraphs.size > MAX_CELL_PARAGRAPHS) throw corrupt()
                        cell.paragraphs.forEach { paragraph ->
                            validateTokens(paragraph, document.schemaVersion, imagePartNames)
                        }
                    }
                }
            }
        }
        if (document.bodyBlocks.size > MAX_ITEMS || document.bodyText.size > MAX_ITEMS ||
            document.headerText.size > MAX_ITEMS || document.tableCells.size > MAX_ITEMS ||
            document.imageParts.size > MAX_IMAGES || document.images.size > MAX_IMAGES ||
            document.headerImageParts.size > MAX_IMAGES) throw corrupt()
        if (document.imageParts != document.images.map { it.partName } ||
            document.imageParts.toSet().size != document.imageParts.size ||
            document.headerImageParts.toSet().size != document.headerImageParts.size ||
            document.headerImageParts.any { it !in imagePartNames } ||
            (document.schemaVersion == 1 && document.headerImageParts != document.imageParts)) throw corrupt()
        if (document.logoSettings != null &&
            (document.schemaVersion < TEMPLATE_LOGO_SETTINGS_SCHEMA_VERSION ||
                document.headerImageParts.size != 1)) throw corrupt()
        var mediaBytes = 0L
        document.images.forEach { image ->
            if (!MEDIA_PART_PATTERN.matches(image.partName) || image.bytes.isEmpty() ||
                image.bytes.size > MAX_IMAGE_BYTES) throw corrupt()
            mediaBytes += image.bytes.size
            if (mediaBytes > MAX_TOTAL_IMAGE_BYTES) throw corrupt()
        }
        val pageSizes = listOf(595f to 842f, 842f to 595f, 612f to 792f, 792f to 612f)
        if (pageSizes.none { (width, height) ->
                kotlin.math.abs(width - document.pageWidthPoints) < 0.1f &&
                    kotlin.math.abs(height - document.pageHeightPoints) < 0.1f
            }) throw corrupt()
        val margins = document.pageMargins
        if (listOf(margins.leftPoints, margins.topPoints, margins.rightPoints, margins.bottomPoints)
                .any { !it.isFinite() || it < 0f } ||
            margins.leftPoints + margins.rightPoints >= document.pageWidthPoints ||
            margins.topPoints + margins.bottomPoints >= document.pageHeightPoints) throw corrupt()
    }

    private fun validateTokens(
        tokens: List<TokenBlock>,
        schemaVersion: Int,
        imagePartNames: Set<String>,
        allowInlineImages: Boolean = true
    ) {
        if (tokens.size > MAX_ITEMS) throw corrupt()
        tokens.forEach { token ->
            when (token) {
                is TokenBlock.Text -> validateStringSize(token.value)
                is TokenBlock.Scalar -> if (token.name !in SCALAR_NAMES) throw corrupt()
                is TokenBlock.ReportField -> if (schemaVersion < TEMPLATE_FORM_SCHEMA_VERSION) throw corrupt()
                TokenBlock.PhotoList -> Unit
                is TokenBlock.PhotoGrid -> if (token.columns !in 1..4) throw corrupt()
                is TokenBlock.PhotoCategory -> if (
                    token.category != "BEFORE" && token.category != "AFTER" &&
                    !(token.category == "PROCESS" &&
                        schemaVersion >= com.fotolapor.poc.docx.TEMPLATE_CATALOG_LAYOUT_SCHEMA_VERSION)
                ) throw corrupt()
                is TokenBlock.PhotoPair -> {
                    if (token.usesStudioRules) {
                        if (token.leftCategory != "BEFORE" || token.rightCategory != "AFTER") throw corrupt()
                    } else if (token.leftCategory !in PHOTO_PAIR_CATEGORIES || token.rightCategory !in PHOTO_PAIR_CATEGORIES) {
                        throw corrupt()
                    }
                }
                is TokenBlock.PhotoTimeline -> if (token.columns !in 1..4) throw corrupt()
                is TokenBlock.InlineImage -> {
                    if (!allowInlineImages || schemaVersion < 2 ||
                        !MEDIA_PART_PATTERN.matches(token.partName) || token.partName !in imagePartNames ||
                        !token.widthPoints.isFinite() || !token.heightPoints.isFinite() ||
                        token.widthPoints <= 0f || token.heightPoints <= 0f) throw corrupt()
                }
            }
        }
    }

    private fun reportFieldReferences(document: TemplateDocument): List<String> = buildList {
        fun collect(tokens: List<TokenBlock>) {
            tokens.filterIsInstance<TokenBlock.ReportField>().forEach { add(it.fieldId) }
        }
        collect(document.blocks)
        collect(document.headerBlocks)
        document.bodyBlocks.forEach { block ->
            when (block) {
                is TemplateBodyBlock.Paragraph -> collect(block.blocks)
                is TemplateBodyBlock.Table -> block.rows.flatten().forEach { cell ->
                    cell.paragraphs.forEach(::collect)
                }
                is TemplateBodyBlock.Canvas -> Unit
                is TemplateBodyBlock.HeroGallery -> Unit
            }
        }
    }

    private fun documentSha256(name: String, document: TemplateDocument): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val digestOutput = object : OutputStream() {
            override fun write(value: Int) {
                digest.update(value.toByte())
            }

            override fun write(buffer: ByteArray, offset: Int, length: Int) {
                digest.update(buffer, offset, length)
            }
        }
        DataOutputStream(digestOutput).use { output ->
            writeString(output, name, MAX_NAME_BYTES)
            writeDocument(output, document)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun writeHeader(
        output: DataOutputStream,
        name: String,
        schemaVersion: Int,
        contentRevision: Int,
        sourceKind: String,
        contentSha256: String,
    ) {
        output.writeInt(MAGIC)
        output.writeInt(FILE_FORMAT_VERSION)
        writeString(output, name, MAX_NAME_BYTES)
        output.writeInt(schemaVersion)
        output.writeInt(contentRevision)
        writeString(output, sourceKind, MAX_SOURCE_KIND_BYTES)
        writeString(output, contentSha256, SHA256_HEX_LENGTH)
    }

    private fun readHeader(input: DataInputStream, id: String): StoredTemplate {
        if (input.readInt() != MAGIC) throw corrupt()
        val fileFormatVersion = input.readInt()
        if (fileFormatVersion !in MIN_FILE_FORMAT_VERSION..FILE_FORMAT_VERSION) throw corrupt()
        val name = readString(input, MAX_NAME_BYTES)
        try { validateTemplateName(name) } catch (_: TemplateStoreException) { throw corrupt() }
        val schemaVersion = input.readInt()
        if (!isSupportedSchemaVersion(schemaVersion)) {
            throw TemplateStoreException(TemplateStoreError.UNSUPPORTED_SCHEMA, "Versi template tidak didukung.")
        }
        val contentRevision = if (fileFormatVersion >= 2) input.readInt() else INITIAL_CONTENT_REVISION
        val sourceKind = if (fileFormatVersion >= 2) {
            readString(input, MAX_SOURCE_KIND_BYTES)
        } else {
            SOURCE_KIND_DOCX
        }
        val contentSha256 = if (fileFormatVersion >= 2) {
            readString(input, SHA256_HEX_LENGTH)
        } else {
            ""
        }
        if (contentRevision < INITIAL_CONTENT_REVISION || sourceKind !in TEMPLATE_SOURCE_KINDS ||
            (fileFormatVersion >= 2 && contentSha256.isEmpty()) ||
            (contentSha256.isNotEmpty() && !SHA256_PATTERN.matches(contentSha256))
        ) {
            throw corrupt()
        }
        return StoredTemplate(
            id = id,
            name = name,
            schemaVersion = schemaVersion,
            contentRevision = contentRevision,
            sourceKind = sourceKind,
            contentSha256 = contentSha256,
            isDeleted = deletedMarkerFor(id).isFile,
        )
    }

    private fun writeDocument(output: DataOutputStream, document: TemplateDocument) {
        writeTokens(output, document.blocks, document.schemaVersion)
        writeStrings(output, document.scalarTokens.toList())
        writeStrings(output, document.unknownTokens)
        writeStrings(output, document.bodyText)
        writeStrings(output, document.headerText)
        writeStrings(output, document.tableCells)
        writeStrings(output, document.imageParts)
        output.writeInt(document.images.size)
        document.images.forEach { image ->
            writeString(output, image.partName, MAX_STRING_BYTES)
            output.writeInt(image.bytes.size)
            output.write(image.bytes)
        }
        writeTokens(output, document.headerBlocks, document.schemaVersion)
        output.writeFloat(document.pageMargins.leftPoints)
        output.writeFloat(document.pageMargins.topPoints)
        output.writeFloat(document.pageMargins.rightPoints)
        output.writeFloat(document.pageMargins.bottomPoints)
        output.writeInt(document.bodyBlocks.size)
        document.bodyBlocks.forEach { block ->
            when (block) {
                is TemplateBodyBlock.Paragraph -> {
                    output.writeByte(BLOCK_PARAGRAPH)
                    writeTokens(output, block.blocks, document.schemaVersion)
                }
                is TemplateBodyBlock.HeroGallery -> {
                    output.writeByte(BLOCK_HERO_GALLERY)
                    output.writeByte(block.columns)
                    output.writeBoolean(block.threePhotoOnly)
                }
                is TemplateBodyBlock.Canvas -> writeCanvasPage(output, block.page)
                is TemplateBodyBlock.Table -> {
                    output.writeByte(BLOCK_TABLE)
                    output.writeInt(block.rows.size)
                    block.rows.forEach { row ->
                        output.writeInt(row.size)
                        row.forEach { cell ->
                            output.writeInt(cell.paragraphs.size)
                            cell.paragraphs.forEach { paragraph ->
                                writeTokens(output, paragraph, document.schemaVersion)
                            }
                        }
                    }
                }
            }
        }
        output.writeFloat(document.pageWidthPoints)
        output.writeFloat(document.pageHeightPoints)
        if (document.schemaVersion >= 2) {
            writeCount(output, document.headerImageParts.size, MAX_IMAGES)
            document.headerImageParts.forEach { writeString(output, it, MAX_STRING_BYTES) }
        }
        if (document.schemaVersion >= WATERMARK_SCHEMA_VERSION) {
            output.writeBoolean(document.photoWatermarkDefaults.enabled)
            output.writeBoolean(document.photoWatermarkDefaults.includeDate)
            output.writeBoolean(document.photoWatermarkDefaults.includeTime)
            output.writeBoolean(document.photoWatermarkDefaults.includeLocation)
            output.writeBoolean(document.photoWatermarkDefaults.includeGps)
            output.writeBoolean(document.photoWatermarkDefaults.includeStaff)
            output.writeBoolean(document.photoWatermarkDefaults.includeJob)
            output.writeBoolean(document.photoWatermarkDefaults.includeNote)
        }
        if (document.schemaVersion >= DOCX_PHOTO_MAPPING_SCHEMA_VERSION) {
            writeCount(output, document.photoFlowMappings.size, MAX_ITEMS)
            document.photoFlowMappings.forEach { mapping ->
                writeString(output, mapping.categoryId, MAX_STRING_BYTES)
                output.writeBoolean(mapping.allowRepeat)
            }
        }
        if (document.schemaVersion >= TEMPLATE_PAGE_PHOTO_LIMIT_SCHEMA_VERSION) {
            output.writeInt(document.photosPerPage ?: 0)
        }
        if (document.schemaVersion >= TEMPLATE_FORM_SCHEMA_VERSION) {
            writeFormFields(output, document.formFields, document.schemaVersion)
        }
        if (document.schemaVersion >= TEMPLATE_PHOTO_CATEGORY_SCHEMA_VERSION) {
            writeCount(output, document.photoCategories.size, MAX_TEMPLATE_PHOTO_CATEGORIES)
            document.photoCategories.forEach { category ->
                writeString(output, category.categoryId, MAX_TEMPLATE_PHOTO_CATEGORY_ID_BYTES)
                writeString(output, category.label, MAX_TEMPLATE_PHOTO_CATEGORY_LABEL_BYTES)
            }
        }
        if (document.schemaVersion >= DOCUMENT_PALETTE_SCHEMA_VERSION) {
            output.writeByte(document.documentPalette.storageId)
        }
        if (document.schemaVersion >= com.fotolapor.poc.docx.TEMPLATE_PAGE_FURNITURE_SCHEMA_VERSION) {
            val footer = document.companyFooter
            writeString(output, footer?.text.orEmpty(), com.fotolapor.poc.docx.TemplateCompanyFooter.MAX_CHARACTERS * 4)
            if (footer != null) output.writeBoolean(footer.showPageNumbers)
            writeCount(output, document.headingRoles.size, document.headerBlocks.size)
            for ((index, role) in document.headingRoles.toSortedMap()) {
                if (index !in document.headerBlocks.indices) throw corrupt()
                output.writeInt(index)
                output.writeByte(role.ordinal)
            }
        } else if (document.companyFooter != null || document.headingRoles.isNotEmpty()) throw corrupt()
        if (document.schemaVersion >= TEMPLATE_LOGO_SETTINGS_SCHEMA_VERSION) {
            val logo = document.logoSettings
            output.writeBoolean(logo != null)
            if (logo != null) {
                output.writeByte(logo.size.ordinal)
                output.writeByte(logo.alignment.ordinal)
            }
        }
        if (document.schemaVersion >= com.fotolapor.poc.docx.TEMPLATE_CATALOG_LAYOUT_SCHEMA_VERSION) {
            output.writeBoolean(document.omitEmptyBuiltInSections)
        }
        if (document.schemaVersion >= com.fotolapor.poc.docx.TEMPLATE_PHOTO_COMPOSITION_SCHEMA_VERSION) {
            output.writeBoolean(document.photoCompositionV2)
        }
        if (document.schemaVersion >= com.fotolapor.poc.docx.TEMPLATE_EDITORIAL_SCHEMA_VERSION) {
            output.writeByte(document.editorialDesign?.storageId ?: 0)
        }
    }

    private fun writeCanvasPage(output: DataOutputStream, page: CanvasPage) {
        // Keep unstyled pages byte-for-byte intact so existing revision checksums still match.
        val styled = page.elements.any { it.typography != CanvasTypography.DEFAULT }
        output.writeByte(if (styled) BLOCK_STYLED_CANVAS else BLOCK_CANVAS)
        output.writeInt(page.elements.size)
        page.elements.forEach { element ->
            writeString(output, element.id, MAX_STRING_BYTES)
            output.writeByte(element.kind.ordinal)
            output.writeFloat(element.leftPt)
            output.writeFloat(element.topPt)
            output.writeFloat(element.widthPt)
            output.writeFloat(element.heightPt)
            writeString(output, element.text, CanvasElement.MAX_CANVAS_TEXT_CHARACTERS * 4)
            output.writeByte(element.textRole.ordinal)
            output.writeByte(element.align.ordinal)
            writeString(output, element.photoCategoryId, MAX_STRING_BYTES)
            output.writeInt(element.fillColor)
            output.writeInt(element.z)
            if (styled && element.kind == CanvasElementKind.TEXT) {
                writeCanvasTypography(output, element.typography)
            }
        }
    }

    private fun readCanvasPage(input: DataInputStream, styled: Boolean): CanvasPage {
        val count = readCount(input, CanvasPage.MAX_CANVAS_ELEMENTS)
        val elements = ArrayList<CanvasElement>(count)
        repeat(count) {
            val id = readString(input, MAX_STRING_BYTES)
            val kind = CanvasElementKind.entries.getOrNull(input.readUnsignedByte()) ?: throw corrupt()
            val left = input.readFloat()
            val top = input.readFloat()
            val width = input.readFloat()
            val height = input.readFloat()
            val text = readString(input, CanvasElement.MAX_CANVAS_TEXT_CHARACTERS * 4)
            val role = com.fotolapor.poc.docx.CanvasTextRole.entries.getOrNull(input.readUnsignedByte())
                ?: throw corrupt()
            val align = com.fotolapor.poc.docx.CanvasAlign.entries.getOrNull(input.readUnsignedByte())
                ?: throw corrupt()
            val category = readString(input, MAX_STRING_BYTES)
            val fill = input.readInt()
            val z = input.readInt()
            elements += try {
                CanvasElement(
                    id = id,
                    kind = kind,
                    leftPt = left,
                    topPt = top,
                    widthPt = width,
                    heightPt = height,
                    text = text,
                    textRole = role,
                    align = align,
                    photoCategoryId = category,
                    fillColor = fill,
                    z = z,
                    typography = if (styled && kind == CanvasElementKind.TEXT) {
                        readCanvasTypography(input)
                    } else {
                        CanvasTypography.DEFAULT
                    },
                )
            } catch (_: IllegalArgumentException) {
                throw corrupt()
            }
        }
        return CanvasPage(elements)
    }

    private fun writeCanvasTypography(output: DataOutputStream, typography: CanvasTypography) {
        output.writeByte(typography.fontFamily.ordinal)
        output.writeBoolean(typography.fontSizePt != null)
        typography.fontSizePt?.let(output::writeFloat)
        writeCanvasFontToggle(output, typography.bold)
        writeCanvasFontToggle(output, typography.italic)
        output.writeBoolean(typography.underline)
    }

    private fun readCanvasTypography(input: DataInputStream): CanvasTypography = CanvasTypography(
        fontFamily = CanvasFontFamily.entries.getOrNull(input.readUnsignedByte()) ?: throw corrupt(),
        fontSizePt = if (input.readBoolean()) input.readFloat() else null,
        bold = readCanvasFontToggle(input),
        italic = readCanvasFontToggle(input),
        underline = input.readBoolean(),
    )

    private fun writeCanvasFontToggle(output: DataOutputStream, enabled: Boolean?) {
        output.writeByte(when (enabled) {
            null -> 0
            false -> 1
            true -> 2
        })
    }

    private fun readCanvasFontToggle(input: DataInputStream): Boolean? = when (input.readUnsignedByte()) {
        0 -> null
        1 -> false
        2 -> true
        else -> throw corrupt()
    }

    private fun readDocument(input: DataInputStream, schemaVersion: Int): TemplateDocument {
        val blocks = readTokens(input, schemaVersion)
        val scalarTokens = readStrings(input, MAX_ITEMS).toCollection(linkedSetOf())
        val unknownTokens = readStrings(input, MAX_ITEMS)
        val bodyText = readStrings(input, MAX_ITEMS)
        val headerText = readStrings(input, MAX_ITEMS)
        val tableCells = readStrings(input, MAX_ITEMS)
        val imageParts = readStrings(input, MAX_IMAGES)
        val imageCount = readCount(input, MAX_IMAGES)
        var mediaBytes = 0L
        val images = ArrayList<TemplateImage>(imageCount)
        repeat(imageCount) {
            val partName = readString(input, MAX_STRING_BYTES)
            val byteCount = readCount(input, MAX_IMAGE_BYTES)
            mediaBytes += byteCount
            if (byteCount == 0 || mediaBytes > MAX_TOTAL_IMAGE_BYTES) throw corrupt()
            val bytes = ByteArray(byteCount)
            input.readFully(bytes)
            images += TemplateImage(partName, bytes)
        }
        val headerBlocks = readTokens(input, schemaVersion)
        val margins = TemplatePageMargins(input.readFloat(), input.readFloat(), input.readFloat(), input.readFloat())
        val bodyBlockCount = readCount(input, MAX_ITEMS)
        val bodyBlocks = ArrayList<TemplateBodyBlock>(bodyBlockCount)
        repeat(bodyBlockCount) {
            when (input.readUnsignedByte()) {
                BLOCK_PARAGRAPH -> bodyBlocks += TemplateBodyBlock.Paragraph(readTokens(input, schemaVersion))
                BLOCK_CANVAS -> bodyBlocks += TemplateBodyBlock.Canvas(readCanvasPage(input, styled = false))
                BLOCK_STYLED_CANVAS -> bodyBlocks += TemplateBodyBlock.Canvas(readCanvasPage(input, styled = true))
                BLOCK_HERO_GALLERY -> {
                    if (schemaVersion < com.fotolapor.poc.docx.TEMPLATE_CATALOG_LAYOUT_SCHEMA_VERSION) throw corrupt()
                    bodyBlocks += TemplateBodyBlock.HeroGallery(input.readUnsignedByte(), input.readBoolean())
                }
                BLOCK_TABLE -> {
                    val rowCount = readCount(input, MAX_TABLE_ROWS)
                    val rows = ArrayList<List<TemplateCell>>(rowCount)
                    repeat(rowCount) {
                        val columnCount = readCount(input, MAX_TABLE_COLUMNS)
                        val row = ArrayList<TemplateCell>(columnCount)
                        repeat(columnCount) {
                            val paragraphCount = readCount(input, MAX_CELL_PARAGRAPHS)
                            val paragraphs = ArrayList<List<TokenBlock>>(paragraphCount)
                            repeat(paragraphCount) { paragraphs += readTokens(input, schemaVersion) }
                            row += TemplateCell(paragraphs)
                        }
                        rows += row
                    }
                    bodyBlocks += TemplateBodyBlock.Table(rows)
                }
                else -> throw corrupt()
            }
        }
        val width = input.readFloat()
        val height = input.readFloat()
        val headerImageParts = if (schemaVersion >= 2) readStrings(input, MAX_IMAGES) else imageParts
        val photoWatermarkDefaults = if (schemaVersion >= WATERMARK_SCHEMA_VERSION) {
            PhotoWatermarkConfig(
                enabled = input.readBoolean(),
                includeDate = input.readBoolean(),
                includeTime = input.readBoolean(),
                includeLocation = input.readBoolean(),
                includeGps = input.readBoolean(),
                includeStaff = input.readBoolean(),
                includeJob = input.readBoolean(),
                includeNote = input.readBoolean()
            )
        } else {
            PhotoWatermarkConfig()
        }
        val photoFlowMappings = if (schemaVersion >= DOCX_PHOTO_MAPPING_SCHEMA_VERSION) {
            List(readCount(input, MAX_ITEMS)) {
                PhotoFlowMapping(
                    categoryId = readString(input, MAX_STRING_BYTES),
                    allowRepeat = input.readBoolean(),
                )
            }
        } else {
            emptyList()
        }
        val photosPerPage = if (schemaVersion >= TEMPLATE_PAGE_PHOTO_LIMIT_SCHEMA_VERSION) {
            input.readInt().takeIf { it != 0 }
        } else {
            null
        }
        val formFields = if (schemaVersion >= TEMPLATE_FORM_SCHEMA_VERSION) {
            readFormFields(input, schemaVersion)
        } else {
            emptyList()
        }
        val photoCategories = if (schemaVersion >= TEMPLATE_PHOTO_CATEGORY_SCHEMA_VERSION) {
            List(readCount(input, MAX_TEMPLATE_PHOTO_CATEGORIES)) {
                TemplatePhotoCategory(
                    categoryId = readString(input, MAX_TEMPLATE_PHOTO_CATEGORY_ID_BYTES),
                    label = readString(input, MAX_TEMPLATE_PHOTO_CATEGORY_LABEL_BYTES),
                )
            }
        } else {
            emptyList()
        }
        val palette = if (schemaVersion >= DOCUMENT_PALETTE_SCHEMA_VERSION) {
            val storageId = input.readUnsignedByte()
            DocumentPalette.entries.firstOrNull { it.storageId == storageId } ?: throw corrupt()
        } else DocumentPalette.DEFAULT
        val hasPageFurniture = schemaVersion >= com.fotolapor.poc.docx.TEMPLATE_PAGE_FURNITURE_SCHEMA_VERSION
        val companyFooter = if (hasPageFurniture) {
            val text = readString(input, com.fotolapor.poc.docx.TemplateCompanyFooter.MAX_CHARACTERS * 4)
            if (text.isEmpty()) null else com.fotolapor.poc.docx.TemplateCompanyFooter(text, input.readBoolean())
        } else null
        val headingRoles = if (hasPageFurniture) buildMap {
            repeat(readCount(input, headerBlocks.size)) {
                val index = input.readInt()
                val role = com.fotolapor.poc.docx.PageHeadingRole.entries.getOrNull(input.readUnsignedByte())
                    ?: throw corrupt()
                if (index !in headerBlocks.indices || put(index, role) != null) throw corrupt()
            }
        } else emptyMap()
        val logoSettings = if (schemaVersion >= TEMPLATE_LOGO_SETTINGS_SCHEMA_VERSION && input.readBoolean()) {
            val size = TemplateLogoSize.entries.getOrNull(input.readUnsignedByte()) ?: throw corrupt()
            val alignment = TemplateLogoAlignment.entries.getOrNull(input.readUnsignedByte()) ?: throw corrupt()
            TemplateLogoSettings(size, alignment)
        } else null
        val omitEmptyBuiltInSections =
            schemaVersion >= com.fotolapor.poc.docx.TEMPLATE_CATALOG_LAYOUT_SCHEMA_VERSION && input.readBoolean()
        val photoCompositionV2 =
            schemaVersion >= com.fotolapor.poc.docx.TEMPLATE_PHOTO_COMPOSITION_SCHEMA_VERSION && input.readBoolean()
        val editorialDesign = if (schemaVersion >= com.fotolapor.poc.docx.TEMPLATE_EDITORIAL_SCHEMA_VERSION) {
            val id = input.readUnsignedByte()
            if (id == 0) null else com.fotolapor.poc.layout.EditorialDesign.entries
                .singleOrNull { it.storageId == id } ?: throw corrupt()
        } else null
        return TemplateDocument(
            blocks = blocks,
            scalarTokens = scalarTokens,
            unknownTokens = unknownTokens,
            bodyText = bodyText,
            headerText = headerText,
            tableCells = tableCells,
            imageParts = imageParts,
            images = images,
            headerBlocks = headerBlocks,
            pageMargins = margins,
            schemaVersion = schemaVersion,
            bodyBlocks = bodyBlocks,
            pageWidthPoints = width,
            pageHeightPoints = height,
            headerImageParts = headerImageParts,
            photoWatermarkDefaults = photoWatermarkDefaults,
            photoFlowMappings = photoFlowMappings,
            photosPerPage = photosPerPage,
            formFields = formFields,
            photoCategories = photoCategories,
            omitEmptyBuiltInSections = omitEmptyBuiltInSections,
            photoCompositionV2 = photoCompositionV2,
            editorialDesign = editorialDesign,
            documentPalette = palette,
            companyFooter = companyFooter,
            headingRoles = headingRoles,
            logoSettings = logoSettings,
        )
    }

    private fun writeFormFields(output: DataOutputStream, fields: List<TemplateFieldDefinition>, schemaVersion: Int) {
        writeCount(output, fields.size, MAX_FORM_FIELDS)
        fields.forEach { field ->
            writeString(output, field.fieldId, MAX_FIELD_ID_BYTES)
            writeString(output, field.type.name, MAX_FIELD_TYPE_BYTES)
            writeString(output, field.label, MAX_NAME_BYTES)
            output.writeBoolean(field.required)
            writeCount(output, field.options.size, MAX_FIELD_OPTIONS)
            field.options.forEach { option ->
                writeString(output, option.id, MAX_FIELD_ID_BYTES)
                writeString(output, option.label, MAX_NAME_BYTES)
            }
            val table = field.table
            if (schemaVersion >= com.fotolapor.poc.docx.TEMPLATE_TABLE_SETTINGS_SCHEMA_VERSION) {
                output.writeBoolean(table != null)
                if (table != null) {
                    if (field.type != ReportFieldType.REPEATABLE_ROW) throw corrupt()
                    output.writeBoolean(table.showHeader)
                    output.writeBoolean(table.showBorders)
                    output.writeBoolean(table.repeatHeader)
                    for (option in field.options) {
                        output.writeByte((table.columnTypes[option.id]?.ordinal ?: -1) + 1)
                        if (schemaVersion >= com.fotolapor.poc.docx.TEMPLATE_TABLE_WIDTH_SCHEMA_VERSION) {
                            val weight = table.columnWeights[option.id] ?: 0
                            if (weight !in 0..3) throw corrupt()
                            output.writeByte(weight)
                        }
                    }
                    if (schemaVersion >= com.fotolapor.poc.docx.TEMPLATE_TABLE_APPEARANCE_SCHEMA_VERSION) {
                        output.writeBoolean(table.headerFillColor != null)
                        table.headerFillColor?.let(output::writeInt)
                        output.writeBoolean(table.allowReportAddRows)
                        if (table.minimumRowHeightPoints !in com.fotolapor.poc.docx.DEFAULT_TABLE_ROW_HEIGHT_POINTS..
                            com.fotolapor.poc.docx.MAX_TABLE_ROW_HEIGHT_POINTS) throw corrupt()
                        output.writeByte(table.minimumRowHeightPoints)
                        for (option in field.options) {
                            output.writeByte((table.columnAlignments[option.id]?.ordinal ?: -1) + 1)
                        }
                        val rows = table.sampleRows
                        output.writeBoolean(rows != null)
                        if (rows != null) {
                            writeCount(output, rows.size, com.fotolapor.poc.docx.MAX_TABLE_SAMPLE_ROWS)
                            for (row in rows) for (option in field.options) {
                                val cell = row[option.id]
                                output.writeBoolean(cell != null)
                                if (cell != null) {
                                    if (cell.length > com.fotolapor.poc.docx.MAX_TABLE_SAMPLE_CELL_CHARACTERS) throw corrupt()
                                    writeString(output, cell, com.fotolapor.poc.docx.MAX_TABLE_SAMPLE_CELL_CHARACTERS * 4)
                                }
                            }
                        }
                    } else if (table.hasCustomAppearance()) throw corrupt()
                }
            } else if (table != null) throw corrupt()
            if (schemaVersion >= com.fotolapor.poc.docx.TEMPLATE_CHECKLIST_RESPONSE_SCHEMA_VERSION &&
                field.type == ReportFieldType.CHECKLIST
            ) output.writeByte(field.checklistResponseMode.ordinal)
            if (schemaVersion >= com.fotolapor.poc.docx.TEMPLATE_NOTE_APPEARANCE_SCHEMA_VERSION &&
                field.type == ReportFieldType.LONG_TEXT
            ) {
                val note = field.noteAppearance
                output.writeByte(if (note == null) 0 else 1 +
                    (if (note.showBorder) 1 else 0) + (if (note.showBackground) 2 else 0))
            }
        }
    }

    private fun readFormFields(input: DataInputStream, schemaVersion: Int): List<TemplateFieldDefinition> =
        List(readCount(input, MAX_FORM_FIELDS)) {
            val fieldId = readString(input, MAX_FIELD_ID_BYTES)
            val typeName = readString(input, MAX_FIELD_TYPE_BYTES)
            val type = ReportFieldType.values().firstOrNull { it.name == typeName } ?: throw corrupt()
            val label = readString(input, MAX_NAME_BYTES)
            val required = input.readBoolean()
            val options = List(readCount(input, MAX_FIELD_OPTIONS)) {
                TemplateFieldOption(
                    id = readString(input, MAX_FIELD_ID_BYTES),
                    label = readString(input, MAX_NAME_BYTES),
                )
            }
            val table = if (schemaVersion >= com.fotolapor.poc.docx.TEMPLATE_TABLE_SETTINGS_SCHEMA_VERSION && input.readBoolean()) {
                if (type != ReportFieldType.REPEATABLE_ROW) throw corrupt()
                val header = input.readBoolean()
                val borders = input.readBoolean()
                val repeatHeader = input.readBoolean()
                val weights = mutableMapOf<String, Int>()
                val columnTypes = buildMap {
                    for (option in options) {
                        val code = input.readUnsignedByte()
                        if (code != 0) put(option.id, com.fotolapor.poc.docx.TableColumnType.entries.getOrNull(code - 1)
                            ?: throw corrupt())
                        if (schemaVersion >= com.fotolapor.poc.docx.TEMPLATE_TABLE_WIDTH_SCHEMA_VERSION) {
                            val weight = input.readUnsignedByte()
                            if (weight !in 0..3) throw corrupt()
                            if (weight != 0) weights[option.id] = weight
                        }
                    }
                }
                val base = com.fotolapor.poc.docx.RepeatableTableSettings(columnTypes, header, borders, repeatHeader, weights)
                if (schemaVersion < com.fotolapor.poc.docx.TEMPLATE_TABLE_APPEARANCE_SCHEMA_VERSION) base else {
                    val headerFill = if (input.readBoolean()) input.readInt() else null
                    val allowAddRows = input.readBoolean()
                    val rowHeight = input.readUnsignedByte()
                    if (rowHeight !in com.fotolapor.poc.docx.DEFAULT_TABLE_ROW_HEIGHT_POINTS..
                        com.fotolapor.poc.docx.MAX_TABLE_ROW_HEIGHT_POINTS) throw corrupt()
                    val alignments = buildMap {
                        for (option in options) {
                            val code = input.readUnsignedByte()
                            if (code != 0) put(option.id, com.fotolapor.poc.docx.TableColumnAlignment.entries.getOrNull(code - 1)
                                ?: throw corrupt())
                        }
                    }
                    val rows: List<Map<String, String>>? = if (!input.readBoolean()) null else
                        List(readCount(input, com.fotolapor.poc.docx.MAX_TABLE_SAMPLE_ROWS)) {
                            buildMap {
                                for (option in options) if (input.readBoolean()) {
                                    val cell = readString(input, com.fotolapor.poc.docx.MAX_TABLE_SAMPLE_CELL_CHARACTERS * 4)
                                    if (cell.length > com.fotolapor.poc.docx.MAX_TABLE_SAMPLE_CELL_CHARACTERS) throw corrupt()
                                    put(option.id, cell)
                                }
                            }
                        }
                    base.copy(
                        headerFillColor = headerFill,
                        columnAlignments = alignments,
                        minimumRowHeightPoints = rowHeight,
                        sampleRows = rows,
                        allowReportAddRows = allowAddRows,
                    )
                }
            } else null
            val checklistResponseMode = if (
                schemaVersion >= com.fotolapor.poc.docx.TEMPLATE_CHECKLIST_RESPONSE_SCHEMA_VERSION &&
                type == ReportFieldType.CHECKLIST
            ) {
                com.fotolapor.poc.docx.ChecklistResponseMode.entries.getOrNull(input.readUnsignedByte())
                    ?: throw corrupt()
            } else com.fotolapor.poc.docx.ChecklistResponseMode.CHECKMARK
            val note = if (schemaVersion >= com.fotolapor.poc.docx.TEMPLATE_NOTE_APPEARANCE_SCHEMA_VERSION &&
                type == ReportFieldType.LONG_TEXT
            ) {
                val code = input.readUnsignedByte()
                when (code) {
                    0 -> null
                    in 1..4 -> com.fotolapor.poc.docx.TemplateNoteAppearance(
                        showBorder = ((code - 1) and 1) != 0,
                        showBackground = ((code - 1) and 2) != 0,
                    )
                    else -> throw corrupt()
                }
            } else null
            TemplateFieldDefinition(fieldId, type, label, required, options, table, checklistResponseMode, note)
        }

    private fun writeStrings(output: DataOutputStream, values: List<String>) {
        writeCount(output, values.size, MAX_ITEMS)
        values.forEach { writeString(output, it, MAX_STRING_BYTES) }
    }

    private fun readStrings(input: DataInputStream, maxItems: Int): List<String> {
        val count = readCount(input, maxItems)
        return List(count) { readString(input, MAX_STRING_BYTES) }
    }

    private fun writeTokens(output: DataOutputStream, values: List<TokenBlock>, schemaVersion: Int) {
        writeCount(output, values.size, MAX_ITEMS)
        values.forEach { token ->
            when (token) {
                is TokenBlock.Text -> {
                    output.writeByte(TOKEN_TEXT)
                    writeString(output, token.value, MAX_STRING_BYTES)
                }
                is TokenBlock.Scalar -> {
                    output.writeByte(TOKEN_SCALAR)
                    writeString(output, token.name, MAX_STRING_BYTES)
                }
                is TokenBlock.ReportField -> {
                    if (schemaVersion < TEMPLATE_FORM_SCHEMA_VERSION) throw corrupt()
                    output.writeByte(TOKEN_REPORT_FIELD)
                    writeString(output, token.fieldId, MAX_FIELD_ID_BYTES)
                }
                TokenBlock.PhotoList -> output.writeByte(TOKEN_PHOTO_LIST)
                is TokenBlock.PhotoGrid -> {
                    val style = token.style
                    if (style != null) {
                        if (schemaVersion < com.fotolapor.poc.docx.PHOTO_GRID_STYLE_SCHEMA_VERSION) throw corrupt()
                        output.writeByte(TOKEN_STYLED_PHOTO_GRID)
                        output.writeInt(token.columns)
                        output.writeByte(style.aspectRatio.ordinal)
                        output.writeByte(style.size.ordinal)
                        output.writeByte(style.gapPoints)
                        output.writeBoolean(style.showCaption)
                        output.writeBoolean(style.showNumber)
                        output.writeBoolean(style.showBorder)
                    } else {
                        output.writeByte(TOKEN_PHOTO_GRID)
                        output.writeInt(token.columns)
                    }
                }
                is TokenBlock.PhotoCategory -> {
                    output.writeByte(TOKEN_PHOTO_CATEGORY)
                    writeString(output, token.category, MAX_STRING_BYTES)
                }
                is TokenBlock.PhotoPair -> {
                    if (token.usesStudioRules) {
                        output.writeByte(TOKEN_COMPARISON_PHOTO_RULES)
                        var flags = 0
                        if (!token.pairRepeat) flags = flags or PAIR_SINGLE
                        if (token.pairRequired) flags = flags or PAIR_REQUIRED
                        if (token.pairStudioRules) flags = flags or PAIR_STUDIO
                        output.writeByte(flags)
                    } else {
                        // Keep existing template checksums stable when re-encoding old revisions.
                        output.writeByte(TOKEN_PHOTO_PAIR)
                        writeString(output, token.leftCategory, MAX_STRING_BYTES)
                        writeString(output, token.rightCategory, MAX_STRING_BYTES)
                    }
                }
                is TokenBlock.PhotoTimeline -> {
                    output.writeByte(TOKEN_PHOTO_TIMELINE)
                    output.writeInt(token.columns)
                }
                is TokenBlock.InlineImage -> {
                    if (schemaVersion < 2) throw corrupt()
                    output.writeByte(TOKEN_INLINE_IMAGE)
                    writeString(output, token.partName, MAX_STRING_BYTES)
                    output.writeFloat(token.widthPoints)
                    output.writeFloat(token.heightPoints)
                }
            }
        }
    }

    private fun readTokens(input: DataInputStream, schemaVersion: Int): List<TokenBlock> {
        val count = readCount(input, MAX_ITEMS)
        return List(count) {
            when (input.readUnsignedByte()) {
                TOKEN_TEXT -> TokenBlock.Text(readString(input, MAX_STRING_BYTES))
                TOKEN_SCALAR -> TokenBlock.Scalar(readString(input, MAX_STRING_BYTES))
                TOKEN_REPORT_FIELD -> {
                    if (schemaVersion < TEMPLATE_FORM_SCHEMA_VERSION) throw corrupt()
                    TokenBlock.ReportField(readString(input, MAX_FIELD_ID_BYTES))
                }
                TOKEN_PHOTO_LIST -> TokenBlock.PhotoList
                TOKEN_PHOTO_GRID -> TokenBlock.PhotoGrid(input.readInt())
                TOKEN_STYLED_PHOTO_GRID -> {
                    if (schemaVersion < com.fotolapor.poc.docx.PHOTO_GRID_STYLE_SCHEMA_VERSION) throw corrupt()
                    val columns = input.readInt()
                    val ratio = com.fotolapor.poc.docx.PhotoGridAspectRatio.entries.getOrNull(input.readUnsignedByte())
                        ?: throw corrupt()
                    val size = com.fotolapor.poc.docx.PhotoGridSize.entries.getOrNull(input.readUnsignedByte())
                        ?: throw corrupt()
                    val gap = input.readUnsignedByte()
                    if (gap !in com.fotolapor.poc.docx.PhotoGridStyle.MIN_GAP_POINTS..com.fotolapor.poc.docx.PhotoGridStyle.MAX_GAP_POINTS)
                        throw corrupt()
                    TokenBlock.PhotoGrid(columns, com.fotolapor.poc.docx.PhotoGridStyle(
                        aspectRatio = ratio, gapPoints = gap, size = size,
                        showCaption = input.readBoolean(), showNumber = input.readBoolean(), showBorder = input.readBoolean(),
                    ))
                }
                TOKEN_PHOTO_CATEGORY -> TokenBlock.PhotoCategory(readString(input, MAX_STRING_BYTES))
                TOKEN_PHOTO_PAIR -> TokenBlock.PhotoPair(
                    readString(input, MAX_STRING_BYTES),
                    readString(input, MAX_STRING_BYTES),
                )
                TOKEN_COMPARISON_PHOTO_RULES -> {
                    val flags = input.readUnsignedByte()
                    if (flags !in 1..(PAIR_SINGLE or PAIR_REQUIRED or PAIR_STUDIO)) throw corrupt()
                    TokenBlock.PhotoPair(
                        pairRepeat = (flags and PAIR_SINGLE) == 0,
                        pairRequired = (flags and PAIR_REQUIRED) != 0,
                        pairStudioRules = (flags and PAIR_STUDIO) != 0,
                    )
                }
                TOKEN_PHOTO_TIMELINE -> TokenBlock.PhotoTimeline(input.readInt())
                TOKEN_INLINE_IMAGE -> {
                    if (schemaVersion < 2) throw corrupt()
                    TokenBlock.InlineImage(
                        readString(input, MAX_STRING_BYTES),
                        input.readFloat(),
                        input.readFloat()
                    )
                }
                else -> throw corrupt()
            }
        }
    }

    private fun writeString(output: DataOutputStream, value: String, limit: Int) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        if (bytes.size > limit) throw TemplateStoreException(TemplateStoreError.SIZE_LIMIT_EXCEEDED, "Data template terlalu besar.")
        output.writeInt(bytes.size)
        output.write(bytes)
    }

    private fun readString(input: DataInputStream, limit: Int): String {
        val length = readCount(input, limit)
        val bytes = ByteArray(length)
        input.readFully(bytes)
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes)).toString()
        } catch (error: CharacterCodingException) {
            throw corrupt(error)
        }
    }

    private fun writeCount(output: DataOutputStream, count: Int, limit: Int) {
        if (count < 0 || count > limit) throw TemplateStoreException(TemplateStoreError.SIZE_LIMIT_EXCEEDED, "Data template terlalu besar.")
        output.writeInt(count)
    }

    private fun readCount(input: DataInputStream, limit: Int): Int {
        val count = input.readInt()
        if (count < 0 || count > limit) throw corrupt()
        return count
    }

    private fun validateStringSize(value: String) {
        if (value.toByteArray(Charsets.UTF_8).size > MAX_STRING_BYTES) {
            throw TemplateStoreException(TemplateStoreError.SIZE_LIMIT_EXCEEDED, "Data template terlalu besar.")
        }
    }

    private fun storageFailure(error: Throwable) = TemplateStoreException(
        TemplateStoreError.STORAGE_FAILURE,
        "Template tidak dapat disimpan. Periksa ruang penyimpanan lalu coba lagi.",
        error
    )

    private fun corrupt(cause: Throwable? = null) = TemplateStoreException(
        TemplateStoreError.CORRUPT,
        "Data template tersimpan rusak dan tidak dapat dibuka.",
        cause
    )
    private fun isSupportedSchemaVersion(schemaVersion: Int): Boolean =
        schemaVersion in MIN_SCHEMA_VERSION..CURRENT_SCHEMA_VERSION

    private class LimitedOutputStream(output: FileOutputStream, private val limit: Long) : FilterOutputStream(output) {
        private var written = 0L

        override fun write(value: Int) {
            if (written >= limit) throw IOException("Template exceeds storage bound")
            out.write(value)
            written++
        }

        override fun write(buffer: ByteArray, offset: Int, length: Int) {
            if (length < 0 || written > limit - length) throw IOException("Template exceeds storage bound")
            out.write(buffer, offset, length)
            written += length
        }
    }

    private companion object {
        const val MAGIC = 0x464C5450
        const val FILE_FORMAT_VERSION = 2
        const val MIN_FILE_FORMAT_VERSION = 1
        const val MIN_SCHEMA_VERSION = 1
        const val CURRENT_SCHEMA_VERSION = com.fotolapor.poc.docx.MAX_SUPPORTED_TEMPLATE_SCHEMA_VERSION
        const val WATERMARK_SCHEMA_VERSION = 3
        const val FILE_EXTENSION = ".fltpl"
        const val REVISION_FILE_EXTENSION = ".flrev"
        const val DELETED_MARKER_EXTENSION = ".fltpl.deleted"
        const val DELETED_MARKER_MAGIC = 0x464C5444
        const val MAX_CUSTOM_TEMPLATES = 3
        const val MAX_STORED_BYTES = 128L * 1024 * 1024
        const val MAX_SOURCE_KIND_BYTES = 16
        const val SHA256_HEX_LENGTH = 64
        const val INITIAL_CONTENT_REVISION = 1
        const val MAX_STRING_BYTES = 4 * 1024 * 1024
        const val MAX_ITEMS = 100_000
        const val MAX_FORM_FIELDS = 256
        const val MAX_FIELD_OPTIONS = 256
        const val MAX_FIELD_ID_BYTES = 64
        const val MAX_FIELD_TYPE_BYTES = 32
        const val MAX_IMAGES = 512
        const val MAX_IMAGE_BYTES = 12 * 1024 * 1024
        const val MAX_TOTAL_IMAGE_BYTES = 32L * 1024 * 1024
        const val MAX_TABLE_ROWS = 256
        const val MAX_TABLE_COLUMNS = 8
        const val MAX_CELL_PARAGRAPHS = 64
        const val TOKEN_TEXT = 1
        const val TOKEN_SCALAR = 2
        const val TOKEN_PHOTO_LIST = 3
        const val TOKEN_PHOTO_GRID = 4
        const val TOKEN_PHOTO_CATEGORY = 5
        const val TOKEN_INLINE_IMAGE = 6
        const val TOKEN_REPORT_FIELD = 7
        const val TOKEN_PHOTO_PAIR = 8
        const val TOKEN_PHOTO_TIMELINE = 9
        const val TOKEN_COMPARISON_PHOTO_RULES = 10
        const val TOKEN_STYLED_PHOTO_GRID = 11
        const val PAIR_SINGLE = 1
        const val PAIR_REQUIRED = 2
        const val PAIR_STUDIO = 4
        val PHOTO_PAIR_CATEGORIES = setOf("BEFORE", "AFTER")
        const val BLOCK_PARAGRAPH = 1
        const val BLOCK_TABLE = 2
        const val BLOCK_CANVAS = 3
        const val BLOCK_STYLED_CANVAS = 4
        const val BLOCK_HERO_GALLERY = 5
        const val SOURCE_KIND_IN_APP = "IN_APP"
        const val SOURCE_KIND_DOCX = "DOCX"
        val TEMPLATE_SOURCE_KINDS = setOf(SOURCE_KIND_IN_APP, SOURCE_KIND_DOCX)
        val SHA256_PATTERN = Regex("[0-9a-f]{$SHA256_HEX_LENGTH}")
        val ID_PATTERN = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
        val MEDIA_PART_PATTERN = Regex("word/media/[A-Za-z0-9_.-]+\\.(png|jpe?g)")
        val SCALAR_NAMES = setOf("PETUGAS", "TANGGAL", "LOKASI", "JUDUL", "CATATAN")
    }
}

private const val MAX_NAME_CHARACTERS = 80
private const val MAX_NAME_BYTES = 512

internal fun validateTemplateName(name: String) {
    if (name.isBlank() || name.length > MAX_NAME_CHARACTERS || name.trim() != name ||
        name.any(Char::isISOControl) || name.toByteArray(Charsets.UTF_8).size > MAX_NAME_BYTES
    ) {
        throw TemplateStoreException(TemplateStoreError.INVALID_NAME, "Nama template harus 1–80 karakter tanpa karakter kontrol.")
    }
}
