package com.fotolapor.poc.docx

import android.graphics.BitmapFactory
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.concurrent.CancellationException
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

class DocxImporter {
    fun import(input: InputStream): TemplateDocument = import(input) {}

    internal fun import(input: InputStream, cancellationCheck: () -> Unit): TemplateDocument {
        checkImportCancellation(cancellationCheck)
        val initialCapacity = try {
            input.available().coerceIn(0, MAX_PACKAGE_BYTES)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            0
        }.coerceAtLeast(32)
        val buffer = ExactByteArrayOutputStream(initialCapacity)
        val chunk = ByteArray(8192)
        while (true) {
            checkImportCancellation(cancellationCheck)
            val count = input.read(chunk)
            checkImportCancellation(cancellationCheck)
            if (count < 0) break
            if (count == 0) {
                val next = input.read()
                checkImportCancellation(cancellationCheck)
                if (next < 0) break
                if (buffer.size() == MAX_PACKAGE_BYTES) fail(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED)
                buffer.write(next)
            } else {
                if (buffer.size() > MAX_PACKAGE_BYTES - count) {
                    fail(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED)
                }
                buffer.write(chunk, 0, count)
            }
        }
        checkImportCancellation(cancellationCheck)
        return import(buffer.exactBytes(), cancellationCheck)
    }

    fun import(bytes: ByteArray): TemplateDocument = import(bytes) {}

    internal fun import(bytes: ByteArray, cancellationCheck: () -> Unit): TemplateDocument {
        checkImportCancellation(cancellationCheck)
        if (bytes.size > MAX_PACKAGE_BYTES) fail(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED)
        if (bytes.size < 4 || bytes[0] != 0x50.toByte() || bytes[1] != 0x4b.toByte()) fail(ImportErrorCode.NOT_DOCX)
        val parts = linkedMapOf<String, ByteArray>()
        val centralEntries = readCentralDirectory(bytes, cancellationCheck)
            ?: fail(ImportErrorCode.PACKAGE_CORRUPT)
        var total = 0L
        var entryCount = 0
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
                while (true) {
                    checkImportCancellation(cancellationCheck)
                    val entry = zip.nextEntry ?: break
                    if (++entryCount > MAX_ENTRIES) fail(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED)
                    val name = canonicalZipEntryName(entry.name)
                    val centralEntry = centralEntries[name] ?: fail(ImportErrorCode.PACKAGE_CORRUPT)
                    if (entry.method != centralEntry.method) fail(ImportErrorCode.PACKAGE_CORRUPT)
                    if (entry.isDirectory) {
                        if (centralEntries.containsKey(name.dropLast(1)) || zip.read() != -1) {
                            fail(ImportErrorCode.PACKAGE_CORRUPT)
                        }
                        zip.closeEntry()
                        verifyEntryAgainstCentral(entry, centralEntry)
                        continue
                    }
                    if (parts.containsKey(name)) fail(ImportErrorCode.PACKAGE_CORRUPT)
                    if (!allowedPart(name)) fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                    val cap = when {
                        name.endsWith(".xml") || name.endsWith(".rels") -> MAX_XML_BYTES
                        name.startsWith("word/media/") -> MAX_IMAGE_BYTES
                        else -> 64 * 1024
                    }
                    var partExpanded = 0
                    val part = zip.readBounded(cap, cancellationCheck) { amount ->
                        partExpanded += amount
                        total += amount
                        if (total > MAX_EXPANDED_BYTES) fail(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED)
                    }
                    zip.closeEntry()
                    verifyEntryAgainstCentral(entry, centralEntry)
                    val actualCompressedSize = entry.compressedSize
                    if (partExpanded > 1024 * 1024 &&
                        (actualCompressedSize == 0L ||
                            partExpanded.toLong() > actualCompressedSize * MAX_EXPANSION_RATIO)) {
                        fail(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED)
                    }
                    parts[name] = part
                }
            }
        } catch (e: ImportException) { throw e }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { fail(ImportErrorCode.PACKAGE_CORRUPT) }
        if (entryCount != centralEntries.size) fail(ImportErrorCode.PACKAGE_CORRUPT)
        checkImportCancellation(cancellationCheck)

        if (!parts.containsKey("[Content_Types].xml") || !parts.containsKey("word/document.xml") ||
            !parts.containsKey("_rels/.rels")) fail(ImportErrorCode.PACKAGE_CORRUPT)
        val contentTypesByPart = validateContentTypes(
            parts.getValue("[Content_Types].xml"), parts, cancellationCheck
        )
        val rootRelationships =
            validateRelationships(parts["_rels/.rels"], "_rels/.rels", parts, cancellationCheck)
        if (rootRelationships.types.none { it.endsWith("/officeDocument") }) {
            fail(ImportErrorCode.PACKAGE_CORRUPT)
        }
        val documentRelationships = validateRelationships(
            parts["word/_rels/document.xml.rels"],
            "word/_rels/document.xml.rels",
            parts,
            cancellationCheck
        )
        validateDefaultWordNotePart(
            parts["word/footnotes.xml"], "footnotes", "footnote", cancellationCheck
        )
        validateDefaultWordNotePart(
            parts["word/endnotes.xml"], "endnotes", "endnote", cancellationCheck
        )
        val headerNames = parts.keys.filter { it.matches(Regex("word/header[0-9]+\\.xml")) }
        val headerRelationships = headerNames.associateWith { header ->
            checkImportCancellation(cancellationCheck)
            val rels = "word/_rels/${header.substringAfterLast('/')}.rels"
            validateRelationships(parts[rels], rels, parts, cancellationCheck)
        }
        val footerNames = parts.keys.filter { it.matches(Regex("word/footer[0-9]+\\.xml")) }
        if (footerNames.any { footer ->
                checkImportCancellation(cancellationCheck)
                parseDocumentText(parts.getValue(footer), cancellationCheck = cancellationCheck)
                    .any(String::isNotBlank)
            }) {
            fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
        }
        val mediaNames = parts.keys.filter { it.startsWith("word/media/") }
        var mediaBytes = 0L
        mediaNames.forEach { name ->
            checkImportCancellation(cancellationCheck)
            val data = parts.getValue(name)
            mediaBytes += data.size
            if (mediaBytes > MAX_MEDIA_BYTES) fail(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED)
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
            val expectedMime = when (name.substringAfterLast('.').lowercase()) {
                "png" -> "image/png"
                "jpg", "jpeg" -> "image/jpeg"
                else -> fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
            }
            if (contentTypesByPart[name] != expectedMime || bounds.outMimeType != expectedMime) {
                fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
            }
            val pixels = bounds.outWidth.toLong() * bounds.outHeight.toLong()
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
            if (bounds.outWidth > MAX_IMAGE_DIMENSION || bounds.outHeight > MAX_IMAGE_DIMENSION ||
                pixels > MAX_IMAGE_PIXELS) fail(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED)
            var sampleSize = 1
            while ((bounds.outWidth / sampleSize).toLong() * (bounds.outHeight / sampleSize) >
                MAX_IMAGE_DECODE_PIXELS) {
                checkImportCancellation(cancellationCheck)
                sampleSize *= 2
            }
            val decoded = BitmapFactory.decodeByteArray(data, 0, data.size,
                BitmapFactory.Options().apply { inSampleSize = sampleSize })
                ?: fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
            decoded.recycle()
        }
        val mainDocument = parseDocument(
            parts.getValue("word/document.xml"),
            allowInlineImage = true,
            requirePageSettings = true,
            inlineImageRelationships = documentRelationships.imageTargets,
            cancellationCheck = cancellationCheck
        )
        val bodyHasInlineImages = mainDocument.bodyBlocks.any(::containsInlineImage)
        val schemaVersion = if (bodyHasInlineImages) 2 else 1
        val referencedHeaderNames = mainDocument.headerReferenceIds.map { relationshipId ->
            checkImportCancellation(cancellationCheck)
            val target = documentRelationships.targetsById[relationshipId]
                ?: fail(ImportErrorCode.UNSAFE_RELATIONSHIP)
            if (documentRelationships.typesById[relationshipId] != HEADER_RELATIONSHIP_TYPE ||
                target !in headerNames) {
                fail(ImportErrorCode.UNSAFE_RELATIONSHIP)
            }
            target
        }.distinct()
        if (referencedHeaderNames.toSet() != headerNames.toSet()) {
            fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
        }
        val mainText = mainDocument.paragraphs
        val parsedHeaders = referencedHeaderNames.map { header ->
            checkImportCancellation(cancellationCheck)
            parseDocument(
                parts.getValue(header),
                allowInlineImage = true,
                inlineImageRelationships = headerRelationships.getValue(header).imageTargets,
                cancellationCheck = cancellationCheck
            )
        }
        val headerText = parsedHeaders.flatMap { it.paragraphs }
        val headerImageParts = parsedHeaders.flatMap { parsed ->
            parsed.bodyBlocks.flatMap(::inlineImageParts)
        }.distinct()
        val referencedMediaNames = (
            mainDocument.bodyBlocks.flatMap(::inlineImageParts) + headerImageParts
        ).toSet()
        if (referencedMediaNames != mediaNames.toSet()) {
            fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
        }
        val bodyTokens = TemplateValidator.parse(
            mainText.joinToString("\n"),
            maxUnknownTokens = MAX_UNKNOWN_PLACEHOLDER_COUNT,
            maxUnknownTokenLength = MAX_UNKNOWN_PLACEHOLDER_LENGTH,
            cancellationCheck = { checkImportCancellation(cancellationCheck) }
        )
        val headerTokens = TemplateValidator.parse(
            headerText.joinToString("\n"),
            maxUnknownTokens = MAX_UNKNOWN_PLACEHOLDER_COUNT,
            maxUnknownTokenLength = MAX_UNKNOWN_PLACEHOLDER_LENGTH,
            cancellationCheck = { checkImportCancellation(cancellationCheck) }
        )
        val unknownTokenSet = linkedSetOf<String>()
        fun addUnknownTokens(tokens: List<String>) {
            tokens.forEach { token ->
                checkImportCancellation(cancellationCheck)
                if (token.length > MAX_UNKNOWN_PLACEHOLDER_LENGTH ||
                    (token !in unknownTokenSet &&
                        unknownTokenSet.size >= MAX_UNKNOWN_PLACEHOLDER_COUNT)) {
                    fail(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED)
                }
                unknownTokenSet += token
            }
        }
        addUnknownTokens(bodyTokens.unknownTokens)
        addUnknownTokens(mainDocument.unknownTokens)
        addUnknownTokens(headerTokens.unknownTokens)
        val unknownTokens = unknownTokenSet.toList()
        if (unknownTokens.isNotEmpty()) {
            throw ImportException(ImportErrorCode.UNKNOWN_PLACEHOLDER, unknownTokens)
        }
        if (headerTokens.blocks.any { it !is TokenBlock.Text && it !is TokenBlock.Scalar }) {
            fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
        }

        checkImportCancellation(cancellationCheck)
        return bodyTokens.copy(
            blocks = flattenBodyTokens(mainDocument.bodyBlocks),
            scalarTokens = bodyTokens.scalarTokens + headerTokens.scalarTokens,
            unknownTokens = unknownTokens,
            bodyText = mainText,
            headerText = headerText,
            tableCells = mainDocument.tableCells,
            imageParts = mediaNames,
            images = mediaNames.map { TemplateImage(it, parts.getValue(it)) },
            headerBlocks = headerTokens.blocks,
            pageMargins = mainDocument.pageMargins,
            pageWidthPoints = mainDocument.pageWidthPoints,
            pageHeightPoints = mainDocument.pageHeightPoints,
            schemaVersion = schemaVersion,
            bodyBlocks = mainDocument.bodyBlocks,
            headerImageParts = headerImageParts
        )
    }

    private fun validateContentTypes(
        xml: ByteArray,
        parts: Map<String, ByteArray>,
        cancellationCheck: () -> Unit
    ): Map<String, String> {
        val defaults = linkedMapOf<String, String>()
        val overrides = linkedMapOf<String, String>()
        var rootSeen = false
        try {
            val parser = secureParser(xml)
            var nodes = 0
            var depth = 0
            while (parser.eventType != XmlPullParser.END_DOCUMENT) {
                checkImportCancellation(cancellationCheck)
                if (++nodes > MAX_XML_NODES) fail(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED)
                when (parser.eventType) {
                    XmlPullParser.DOCDECL -> fail(ImportErrorCode.XML_NOT_SUPPORTED)
                    XmlPullParser.START_TAG -> {
                        if (++depth > MAX_XML_DEPTH) fail(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED)
                        when {
                            depth == 1 && parser.name == "Types" -> rootSeen = true
                            depth == 2 && parser.name == "Default" -> {
                                val extension = parser.getAttributeValue(null, "Extension")
                                    ?.lowercase() ?: fail(ImportErrorCode.PACKAGE_CORRUPT)
                                val type = parser.getAttributeValue(null, "ContentType")
                                    ?: fail(ImportErrorCode.PACKAGE_CORRUPT)
                                if (!extension.matches(Regex("[a-z0-9]+")) || type.isBlank() ||
                                    defaults.put(extension, type) != null) fail(ImportErrorCode.PACKAGE_CORRUPT)
                            }
                            depth == 2 && parser.name == "Override" -> {
                                val rawName = parser.getAttributeValue(null, "PartName")
                                    ?: fail(ImportErrorCode.PACKAGE_CORRUPT)
                                val type = parser.getAttributeValue(null, "ContentType")
                                    ?: fail(ImportErrorCode.PACKAGE_CORRUPT)
                                if (!rawName.startsWith("/") || rawName.startsWith("//") || type.isBlank()) {
                                    fail(ImportErrorCode.PACKAGE_CORRUPT)
                                }
                                val name = canonical(rawName.removePrefix("/"))
                                if (overrides.put(name, type) != null) fail(ImportErrorCode.PACKAGE_CORRUPT)
                            }
                            else -> fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                        }
                    }
                    XmlPullParser.END_TAG -> depth--
                }
                parser.next()
            }
            if (!rootSeen || depth != 0) fail(ImportErrorCode.XML_NOT_SUPPORTED)
        } catch (e: ImportException) { throw e }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { fail(ImportErrorCode.XML_NOT_SUPPORTED) }

        if (overrides.keys.any { it !in parts } || overrides["word/document.xml"] != MAIN_DOCUMENT_CONTENT_TYPE) {
            fail(ImportErrorCode.PACKAGE_CORRUPT)
        }
        return parts.keys.filter { it != "[Content_Types].xml" }.associateWith { name ->
            val expected = expectedContentType(name) ?: fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
            val extension = name.substringAfterLast('.', "").lowercase()
            val declared = overrides[name] ?: defaults[extension]
                ?: fail(ImportErrorCode.PACKAGE_CORRUPT)
            if (declared != expected) fail(ImportErrorCode.PACKAGE_CORRUPT)
            declared
        }
    }

    private fun expectedContentType(name: String): String? = when {
        name == "_rels/.rels" || name.endsWith(".rels") -> RELATIONSHIPS_CONTENT_TYPE
        name == "word/document.xml" -> MAIN_DOCUMENT_CONTENT_TYPE
        name == "word/styles.xml" -> STYLES_CONTENT_TYPE
        name == "word/settings.xml" -> SETTINGS_CONTENT_TYPE
        name == "word/webSettings.xml" -> WEB_SETTINGS_CONTENT_TYPE
        name == "word/fontTable.xml" -> FONT_TABLE_CONTENT_TYPE
        name == "word/theme/theme1.xml" -> THEME_CONTENT_TYPE
        name == "word/footnotes.xml" -> FOOTNOTES_CONTENT_TYPE
        name == "word/endnotes.xml" -> ENDNOTES_CONTENT_TYPE
        name.matches(Regex("word/header[0-9]+\\.xml")) -> HEADER_CONTENT_TYPE
        name.matches(Regex("word/footer[0-9]+\\.xml")) -> FOOTER_CONTENT_TYPE
        name == "docProps/core.xml" -> CORE_PROPERTIES_CONTENT_TYPE
        name == "docProps/app.xml" -> EXTENDED_PROPERTIES_CONTENT_TYPE
        name.startsWith("word/media/") -> when (name.substringAfterLast('.').lowercase()) {
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            else -> null
        }
        else -> null
    }
    private fun validateDefaultWordNotePart(
        xml: ByteArray?,
        rootName: String,
        noteName: String,
        cancellationCheck: () -> Unit
    ) {
        if (xml == null) return
        try {
            val parser = secureParser(xml)
            val noteTypes = mutableSetOf<String>()
            var nodes = 0
            var depth = 0
            var rootSeen = false
            while (parser.eventType != XmlPullParser.END_DOCUMENT) {
                checkImportCancellation(cancellationCheck)
                if (++nodes > MAX_XML_NODES) fail(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED)
                when (parser.eventType) {
                    XmlPullParser.DOCDECL -> fail(ImportErrorCode.XML_NOT_SUPPORTED)
                    XmlPullParser.START_TAG -> {
                        if (++depth > MAX_XML_DEPTH) fail(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED)
                        when (depth) {
                            1 -> {
                                if (rootSeen || parser.namespace != WORD_NAMESPACE || parser.name != rootName) {
                                    fail(ImportErrorCode.XML_NOT_SUPPORTED)
                                }
                                rootSeen = true
                            }
                            2 -> {
                                if (parser.namespace != WORD_NAMESPACE || parser.name != noteName) {
                                    fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                }
                                val noteType = parser.getAttributeValue(WORD_NAMESPACE, "type")
                                    ?: fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                if (noteType !in DEFAULT_WORD_NOTE_TYPES || !noteTypes.add(noteType)) {
                                    fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                }
                            }
                            else -> if (parser.namespace != WORD_NAMESPACE ||
                                parser.name !in DEFAULT_WORD_NOTE_ELEMENTS) {
                                fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (depth == 0) fail(ImportErrorCode.XML_NOT_SUPPORTED)
                        depth--
                    }
                    XmlPullParser.TEXT, XmlPullParser.CDSECT ->
                        if (!parser.text.isNullOrBlank()) fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                    XmlPullParser.ENTITY_REF -> fail(ImportErrorCode.XML_NOT_SUPPORTED)
                }
                parser.next()
            }
            if (!rootSeen || depth != 0) fail(ImportErrorCode.XML_NOT_SUPPORTED)
        } catch (e: ImportException) {
            throw e
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            fail(ImportErrorCode.XML_NOT_SUPPORTED)
        }
    }


    private data class ValidatedRelationships(
        val types: Set<String>,
        val imageTargets: Map<String, String>,
        val targetsById: Map<String, String>,
        val typesById: Map<String, String>
    )

    private fun validateRelationships(
        xml: ByteArray?,
        owner: String,
        parts: Map<String, ByteArray>,
        cancellationCheck: () -> Unit
    ): ValidatedRelationships {
        if (xml == null) {
            return ValidatedRelationships(emptySet(), emptyMap(), emptyMap(), emptyMap())
        }
        val relationshipTypes = linkedSetOf<String>()
        val relationshipIds = mutableSetOf<String>()
        val imageTargets = linkedMapOf<String, String>()
        val targetsById = linkedMapOf<String, String>()
        val typesById = linkedMapOf<String, String>()
        try {
            val parser = secureParser(xml)
            var nodes = 0
            var depth = 0
            while (parser.eventType != XmlPullParser.END_DOCUMENT) {
                checkImportCancellation(cancellationCheck)
                if (++nodes > MAX_XML_NODES) fail(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED)
                when (parser.eventType) {
                    XmlPullParser.DOCDECL -> fail(ImportErrorCode.XML_NOT_SUPPORTED)
                    XmlPullParser.START_TAG -> {
                        if (++depth > MAX_XML_DEPTH) fail(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED)
                        if (parser.name == "Relationship") {
                            val targetMode = parser.getAttributeValue(null, "TargetMode")
                            if (targetMode != null && targetMode != "Internal") {
                                fail(ImportErrorCode.UNSAFE_RELATIONSHIP)
                            }
                            val id = parser.getAttributeValue(null, "Id")
                            if (id != null && (!RELATIONSHIP_ID_PATTERN.matches(id) || !relationshipIds.add(id))) {
                                fail(ImportErrorCode.PACKAGE_CORRUPT)
                            }
                            val type = parser.getAttributeValue(null, "Type") ?: fail(ImportErrorCode.PACKAGE_CORRUPT)
                            val target = parser.getAttributeValue(null, "Target") ?: fail(ImportErrorCode.PACKAGE_CORRUPT)
                            val optionalWordPartTarget = OPTIONAL_WORD_DOCUMENT_RELATIONSHIPS[type]
                            if (!type.endsWith("/officeDocument") && !type.endsWith("/core-properties") &&
                                !type.endsWith("/extended-properties") && !type.endsWith("/styles") &&
                                type != HEADER_RELATIONSHIP_TYPE && type != IMAGE_RELATIONSHIP_TYPE &&
                                optionalWordPartTarget == null) {
                                fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                            }
                            checkImportCancellation(cancellationCheck)
                            val resolved = resolveTarget(owner, target)
                            if (resolved !in parts) fail(ImportErrorCode.PACKAGE_CORRUPT)
                            val isImage = type == IMAGE_RELATIONSHIP_TYPE
                            val targetAllowed = when {
                                type.endsWith("/officeDocument") ->
                                    owner == "_rels/.rels" && resolved == "word/document.xml"
                                type.endsWith("/core-properties") ->
                                    owner == "_rels/.rels" && resolved == "docProps/core.xml"
                                type.endsWith("/extended-properties") ->
                                    owner == "_rels/.rels" && resolved == "docProps/app.xml"
                                type.endsWith("/styles") ->
                                    owner == "word/_rels/document.xml.rels" && resolved == "word/styles.xml"
                                type == HEADER_RELATIONSHIP_TYPE ->
                                    owner == "word/_rels/document.xml.rels" &&
                                        resolved.matches(Regex("word/header[0-9]+\\.xml"))
                                isImage ->
                                    (owner == "word/_rels/document.xml.rels" ||
                                        owner.matches(Regex("word/_rels/header[0-9]+\\.xml\\.rels"))) &&
                                        resolved.matches(Regex("word/media/[A-Za-z0-9_.-]+\\.(png|jpe?g)"))
                                optionalWordPartTarget != null ->
                                    owner == "word/_rels/document.xml.rels" &&
                                        resolved == optionalWordPartTarget
                                else -> false
                            }
                            if (!targetAllowed) fail(ImportErrorCode.UNSAFE_RELATIONSHIP)
                            if (id != null) {
                                targetsById[id] = resolved
                                typesById[id] = type
                            }
                            if (isImage) {
                                val imageId = id ?: fail(ImportErrorCode.PACKAGE_CORRUPT)
                                imageTargets[imageId] = resolved
                            }
                            relationshipTypes += type
                        }
                    }
                    XmlPullParser.END_TAG -> depth--
                }
                parser.next()
            }
            if (depth != 0) fail(ImportErrorCode.XML_NOT_SUPPORTED)
        } catch (e: ImportException) { throw e }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { fail(ImportErrorCode.XML_NOT_SUPPORTED) }
        return ValidatedRelationships(relationshipTypes, imageTargets, targetsById, typesById)
    }

    private fun flattenBodyTokens(blocks: List<TemplateBodyBlock>): List<TokenBlock> = buildList {
        blocks.forEach { block ->
            when (block) {
                is TemplateBodyBlock.Paragraph -> addAll(block.blocks)
                is TemplateBodyBlock.Table -> block.rows.forEach { row ->
                    row.forEach { cell -> cell.paragraphs.forEach(::addAll) }
                }
                is TemplateBodyBlock.Canvas -> Unit
                is TemplateBodyBlock.HeroGallery -> Unit
            }
        }
    }
    private fun containsInlineImage(block: TemplateBodyBlock): Boolean = when (block) {
        is TemplateBodyBlock.Paragraph -> block.blocks.any { it is TokenBlock.InlineImage }
        is TemplateBodyBlock.Table -> block.rows.any { row ->
            row.any { cell -> cell.paragraphs.any { paragraph ->
                paragraph.any { it is TokenBlock.InlineImage }
            } }
        }
        is TemplateBodyBlock.Canvas -> false
        is TemplateBodyBlock.HeroGallery -> false
    }

    private fun inlineImageParts(block: TemplateBodyBlock): List<String> = when (block) {
        is TemplateBodyBlock.Paragraph -> block.blocks.filterIsInstance<TokenBlock.InlineImage>()
            .map { it.partName }
        is TemplateBodyBlock.Table -> block.rows.flatMap { row ->
            row.flatMap { cell -> cell.paragraphs.flatMap { paragraph ->
                paragraph.filterIsInstance<TokenBlock.InlineImage>().map { it.partName }
            } }
        }
        is TemplateBodyBlock.Canvas -> emptyList()
        is TemplateBodyBlock.HeroGallery -> emptyList()
    }

    private data class ParsedDocument(
        val paragraphs: List<String>,
        val tableCells: List<String>,
        val bodyBlocks: List<TemplateBodyBlock>,
        val unknownTokens: List<String> = emptyList(),
        val pageWidthPoints: Float = 595f,
        val pageHeightPoints: Float = 842f,
        val pageMargins: TemplatePageMargins = TemplatePageMargins(),
        val headerReferenceIds: Set<String> = emptySet()
    )


    private fun parseDocumentText(
        xml: ByteArray,
        allowInlineImage: Boolean = false,
        cancellationCheck: () -> Unit = {}
    ): List<String> = parseDocument(
        xml, allowInlineImage, cancellationCheck = cancellationCheck
    ).paragraphs

    private fun parseDocument(
        xml: ByteArray,
        allowInlineImage: Boolean = false,
        requirePageSettings: Boolean = false,
        inlineImageRelationships: Map<String, String>? = null,
        cancellationCheck: () -> Unit = {}
    ): ParsedDocument {
        try {
            val parser = secureParser(xml)
            val paragraphs = mutableListOf<String>()
            val tableCells = mutableListOf<String>()
            val bodyBlocks = mutableListOf<TemplateBodyBlock>()
            val unknownTokens = linkedSetOf<String>()
            val headerReferenceIds = linkedSetOf<String>()
            val current = StringBuilder()
            val paragraphText = StringBuilder()
            val paragraphTokens = mutableListOf<TokenBlock>()
            val cellText = StringBuilder()
            var currentCellParagraphs: MutableList<List<TokenBlock>>? = null
            var currentRow: MutableList<TemplateCell>? = null
            var currentTable: MutableList<List<TemplateCell>>? = null
            var nodes = 0
            var depth = 0
            var insideParagraph = false
            var insideCell = false
            var tableDepth = 0
            var sectionCount = 0
            var sectionDepth: Int? = null
            var pageSizeSeen = false
            var pageMarginsSeen = false
            var pageWidthPoints = 595f
            var pageHeightPoints = 842f
            var pageMargins = TemplatePageMargins()
            var drawingDepth: Int? = null
            var inlineDepth: Int? = null
            var graphicDepth: Int? = null
            var graphicDataDepth: Int? = null
            var pictureDepth: Int? = null
            var blipFillDepth: Int? = null
            var blipDepth: Int? = null
            var drawingExtentSeen = false
            var drawingGraphicSeen = false
            var drawingGraphicDataSeen = false
            var drawingPictureSeen = false
            var drawingBlipFillSeen = false
            var drawingBlipSeen = false
            var drawingImagePart: String? = null
            var drawingWidthPoints: Float? = null
            var drawingHeightPoints: Float? = null

            fun flushTextSegment() {
                if (current.isEmpty()) return
                val parsed = TemplateValidator.parse(
                    current.toString(),
                    maxUnknownTokens = MAX_UNKNOWN_PLACEHOLDER_COUNT,
                    maxUnknownTokenLength = MAX_UNKNOWN_PLACEHOLDER_LENGTH,
                    cancellationCheck = { checkImportCancellation(cancellationCheck) }
                )
                paragraphTokens += parsed.blocks
                parsed.unknownTokens.forEach { token ->
                    checkImportCancellation(cancellationCheck)
                    if (token.length > MAX_UNKNOWN_PLACEHOLDER_LENGTH ||
                        (token !in unknownTokens &&
                            unknownTokens.size >= MAX_UNKNOWN_PLACEHOLDER_COUNT)) {
                        fail(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED)
                    }
                    unknownTokens += token
                }
                current.clear()
            }
            while (parser.eventType != XmlPullParser.END_DOCUMENT) {
                checkImportCancellation(cancellationCheck)
                if (++nodes > MAX_XML_NODES) fail(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED)
                when (parser.eventType) {
                    XmlPullParser.DOCDECL -> fail(ImportErrorCode.XML_NOT_SUPPORTED)
                    XmlPullParser.START_TAG -> {
                        if (++depth > MAX_XML_DEPTH) fail(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED)
                        val activeDrawingDepth = drawingDepth
                        if (parser.namespace == WORD_NAMESPACE && parser.name == "txbxContent") {
                            fail(ImportErrorCode.UNSUPPORTED_ELEMENT, UnsupportedWordFeature.TEXT_BOX)
                        }
                        if (parser.namespace == WORD_DRAWING_NAMESPACE && parser.name == "anchor") {
                            fail(ImportErrorCode.UNSUPPORTED_ELEMENT, UnsupportedWordFeature.FLOATING_IMAGE)
                        }
                        if (inlineImageRelationships != null && activeDrawingDepth != null &&
                            depth > activeDrawingDepth) {
                            val expectedNamespace = when (parser.name) {
                                "inline", "extent", "effectExtent", "docPr", "cNvGraphicFramePr" ->
                                    WORD_DRAWING_NAMESPACE
                                "graphic", "graphicData", "graphicFrameLocks", "blip", "stretch",
                                "fillRect", "xfrm", "off", "ext", "prstGeom", "avLst" ->
                                    DRAWINGML_NAMESPACE
                                "pic", "nvPicPr", "cNvPr", "cNvPicPr", "blipFill", "spPr" ->
                                    PICTURE_NAMESPACE
                                else -> fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                            }
                            if (parser.namespace != expectedNamespace) fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                            when (parser.name) {
                                "inline" -> {
                                    if (depth != activeDrawingDepth + 1 || inlineDepth != null) {
                                        fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    }
                                    if (listOf("distT", "distB", "distL", "distR").any { name ->
                                            val value = parser.getAttributeValue(null, name)
                                            value != null && value.toLongOrNull() != 0L
                                        }) {
                                        fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    }
                                    inlineDepth = depth
                                }
                                "extent" -> {
                                    val activeInlineDepth =
                                        inlineDepth ?: fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    if (depth != activeInlineDepth + 1 || drawingExtentSeen ||
                                        drawingGraphicSeen) {
                                        fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    }
                                    val width = parser.getAttributeValue(null, "cx")?.toLongOrNull()
                                    val height = parser.getAttributeValue(null, "cy")?.toLongOrNull()
                                    if (width == null || height == null || width <= 0L || height <= 0L) {
                                        fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    }
                                    val widthPoints = width / 12700f
                                    val heightPoints = height / 12700f
                                    if (!widthPoints.isFinite() || !heightPoints.isFinite()) {
                                        fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    }
                                    drawingWidthPoints = widthPoints
                                    drawingHeightPoints = heightPoints
                                    drawingExtentSeen = true
                                }
                                "effectExtent" -> {
                                    val activeInlineDepth =
                                        inlineDepth ?: fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    if (depth != activeInlineDepth + 1 || drawingGraphicSeen ||
                                        !drawingExtentSeen || listOf("l", "t", "r", "b").any { name ->
                                            val value = parser.getAttributeValue(null, name)
                                            value != null && value.toLongOrNull() != 0L
                                        }) {
                                        fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    }
                                }
                                "graphic" -> {
                                    val activeInlineDepth =
                                        inlineDepth ?: fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    if (depth != activeInlineDepth + 1 || drawingGraphicSeen ||
                                        !drawingExtentSeen) {
                                        fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    }
                                    graphicDepth = depth
                                    drawingGraphicSeen = true
                                }
                                "graphicData" -> {
                                    val activeGraphicDepth =
                                        graphicDepth ?: fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    if (depth != activeGraphicDepth + 1 ||
                                        parser.getAttributeValue(null, "uri") != PICTURE_NAMESPACE ||
                                        drawingGraphicDataSeen) {
                                        fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    }
                                    graphicDataDepth = depth
                                    drawingGraphicDataSeen = true
                                }
                                "pic" -> {
                                    val activeGraphicDataDepth =
                                        graphicDataDepth ?: fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    if (depth != activeGraphicDataDepth + 1 || drawingPictureSeen) {
                                        fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    }
                                    pictureDepth = depth
                                    drawingPictureSeen = true
                                }
                                "blipFill" -> {
                                    val activePictureDepth =
                                        pictureDepth ?: fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    if (depth != activePictureDepth + 1 || drawingBlipFillSeen) {
                                        fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    }
                                    blipFillDepth = depth
                                    drawingBlipFillSeen = true
                                }
                                "blip" -> {
                                    val activeBlipFillDepth =
                                        blipFillDepth ?: fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    if (depth != activeBlipFillDepth + 1 || drawingBlipSeen) {
                                        fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    }
                                    blipDepth = depth
                                    drawingBlipSeen = true
                                    if (parser.getAttributeValue(RELATIONSHIPS_NAMESPACE, "link") != null) {
                                        fail(ImportErrorCode.UNSAFE_RELATIONSHIP)
                                    }
                                    val relationshipId =
                                        parser.getAttributeValue(RELATIONSHIPS_NAMESPACE, "embed")
                                            ?: fail(ImportErrorCode.UNSAFE_RELATIONSHIP)
                                    drawingImagePart = inlineImageRelationships[relationshipId]
                                        ?: fail(ImportErrorCode.UNSAFE_RELATIONSHIP)
                                }
                            }
                        } else {
                        val currentSectionDepth = sectionDepth
                        if (currentSectionDepth != null) {
                            if (depth != currentSectionDepth + 1) fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                            when (parser.name) {
                                "pgSz" -> {
                                    if (pageSizeSeen) fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    val size = parsePageSize(parser)
                                    pageWidthPoints = size.widthPoints
                                    pageHeightPoints = size.heightPoints
                                    pageSizeSeen = true
                                }
                                "pgMar" -> {
                                    if (pageMarginsSeen) fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    pageMargins = parsePageMargins(parser)
                                    pageMarginsSeen = true
                                }
                                "headerReference" -> {
                                    if (parser.namespace != WORD_NAMESPACE ||
                                        wordAttribute(parser, "type") != "default") {
                                        fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    }
                                    val relationshipId =
                                        parser.getAttributeValue(RELATIONSHIPS_NAMESPACE, "id")
                                            ?: fail(ImportErrorCode.UNSAFE_RELATIONSHIP)
                                    if (!headerReferenceIds.add(relationshipId)) {
                                        fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    }
                                }
                                "footerReference" -> {
                                    if (parser.namespace != WORD_NAMESPACE ||
                                        wordAttribute(parser, "type") != "default") {
                                        fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    }
                                }
                                "type" -> if (wordAttribute(parser, "val") != "nextPage") {
                                    fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                }
                                "cols" -> {
                                    val columns = wordAttribute(parser, "num")?.toIntOrNull() ?: 1
                                    if (columns != 1 || wordAttribute(parser, "sep") == "1") {
                                        fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    }
                                }
                                else -> fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                            }
                        } else {
                            when (parser.name) {
                                "p" -> {
                                    if (insideParagraph) fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    insideParagraph = true
                                }
                                "tbl" -> {
                                    if (insideCell || tableDepth > 0) {
                                        fail(ImportErrorCode.UNSUPPORTED_ELEMENT, UnsupportedWordFeature.NESTED_TABLE)
                                    }
                                    if (currentTable != null) fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    tableDepth++
                                    currentTable = mutableListOf()
                                }
                                "tr" -> {
                                    if (tableDepth != 1 || currentRow != null || insideCell) {
                                        fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    }
                                    currentRow = mutableListOf()
                                }
                                "tc" -> {
                                    if (tableDepth != 1 || currentRow == null || insideCell) {
                                        fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    }
                                    insideCell = true
                                    currentCellParagraphs = mutableListOf()
                                    cellText.clear()
                                }
                                "sectPr" -> {
                                    if (++sectionCount > 1) {
                                        fail(ImportErrorCode.UNSUPPORTED_ELEMENT, UnsupportedWordFeature.MULTIPLE_SECTIONS)
                                    }
                                    sectionDepth = depth
                                }
                                "altChunk", "object", "txbxContent", "anchor", "gridSpan", "vMerge",
                                "fldChar", "instrText", "footnoteReference", "endnoteReference",
                                "commentRangeStart", "commentRangeEnd", "commentReference", "sdt",
                                "del", "delText", "ins", "moveFrom", "moveTo",
                                "moveFromRangeStart", "moveFromRangeEnd", "moveToRangeStart", "moveToRangeEnd",
                                "pgSz", "pgMar", "headerReference", "footerReference", "type", "cols" ->
                                    fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                "drawing" -> {
                                    if (!allowInlineImage) fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    if (inlineImageRelationships != null) {
                                        if (parser.namespace != WORD_NAMESPACE || !insideParagraph || drawingDepth != null) {
                                            fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                        }
                                        drawingDepth = depth
                                        flushTextSegment()
                                        inlineDepth = null
                                        graphicDepth = null
                                        graphicDataDepth = null
                                        pictureDepth = null
                                        blipFillDepth = null
                                        blipDepth = null
                                        drawingExtentSeen = false
                                        drawingGraphicSeen = false
                                        drawingGraphicDataSeen = false
                                        drawingPictureSeen = false
                                        drawingBlipFillSeen = false
                                        drawingBlipSeen = false
                                        drawingWidthPoints = null
                                        drawingHeightPoints = null
                                        drawingImagePart = null
                                    }
                                }
                                "inline" -> if (!allowInlineImage || inlineImageRelationships != null) {
                                    fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                }
                                "graphic", "graphicData", "pic", "blipFill", "blip" ->
                                    if (inlineImageRelationships != null) fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                "br", "cr" -> if (insideParagraph) {
                                    current.append('\n')
                                    paragraphText.append('\n')
                                }
                                "tab" -> if (insideParagraph) {
                                    current.append("    ")
                                    paragraphText.append("    ")
                                } else fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                            }
                        }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        if (inlineImageRelationships != null && drawingDepth != null) {
                            when {
                                parser.name == "blip" && parser.namespace == DRAWINGML_NAMESPACE -> {
                                    if (depth != blipDepth || drawingImagePart == null) {
                                        fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    }
                                    blipDepth = null
                                }
                                parser.name == "blipFill" && parser.namespace == PICTURE_NAMESPACE -> {
                                    if (depth != blipFillDepth || blipDepth != null || !drawingBlipSeen) {
                                        fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    }
                                    blipFillDepth = null
                                }
                                parser.name == "pic" && parser.namespace == PICTURE_NAMESPACE -> {
                                    if (depth != pictureDepth || blipFillDepth != null ||
                                        !drawingBlipFillSeen) {
                                        fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    }
                                    pictureDepth = null
                                }
                                parser.name == "graphicData" && parser.namespace == DRAWINGML_NAMESPACE -> {
                                    if (depth != graphicDataDepth || pictureDepth != null ||
                                        !drawingPictureSeen) {
                                        fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    }
                                    graphicDataDepth = null
                                }
                                parser.name == "graphic" && parser.namespace == DRAWINGML_NAMESPACE -> {
                                    if (depth != graphicDepth || graphicDataDepth != null ||
                                        !drawingGraphicDataSeen) {
                                        fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    }
                                    graphicDepth = null
                                }
                                parser.name == "inline" && parser.namespace == WORD_DRAWING_NAMESPACE -> {
                                    if (inlineDepth != depth || graphicDepth != null ||
                                        graphicDataDepth != null || pictureDepth != null ||
                                        blipFillDepth != null || blipDepth != null ||
                                        !drawingExtentSeen || !drawingGraphicSeen ||
                                        !drawingGraphicDataSeen || !drawingPictureSeen ||
                                        !drawingBlipFillSeen || !drawingBlipSeen ||
                                        drawingImagePart == null) {
                                        fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    }
                                    inlineDepth = null
                                }
                                parser.name == "drawing" && parser.namespace == WORD_NAMESPACE -> {
                                    if (depth != drawingDepth || inlineDepth != null ||
                                        graphicDepth != null || graphicDataDepth != null ||
                                        pictureDepth != null || blipFillDepth != null ||
                                        blipDepth != null || !drawingExtentSeen ||
                                        !drawingGraphicSeen || !drawingGraphicDataSeen ||
                                        !drawingPictureSeen || !drawingBlipFillSeen ||
                                        !drawingBlipSeen) {
                                        fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    }
                                    val imagePart = drawingImagePart
                                        ?: fail(ImportErrorCode.UNSAFE_RELATIONSHIP)
                                    paragraphTokens += TokenBlock.InlineImage(
                                        imagePart,
                                        drawingWidthPoints ?: fail(ImportErrorCode.UNSUPPORTED_ELEMENT),
                                        drawingHeightPoints ?: fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                    )
                                    drawingDepth = null
                                    inlineDepth = null
                                    graphicDepth = null
                                    graphicDataDepth = null
                                    pictureDepth = null
                                    blipFillDepth = null
                                    blipDepth = null
                                    drawingExtentSeen = false
                                    drawingGraphicSeen = false
                                    drawingGraphicDataSeen = false
                                    drawingPictureSeen = false
                                    drawingBlipFillSeen = false
                                    drawingBlipSeen = false
                                    drawingImagePart = null
                                    drawingWidthPoints = null
                                    drawingHeightPoints = null
                                }
                            }
                        }
                        when (parser.name) {
                            "sectPr" -> if (sectionDepth == depth) sectionDepth = null
                            "p" -> if (insideParagraph) {
                                flushTextSegment()
                                val paragraph = paragraphText.toString()
                                if (paragraph.isNotEmpty() || paragraphTokens.isNotEmpty()) {
                                    if (paragraph.isNotEmpty()) paragraphs += paragraph
                                    val blocks = paragraphTokens.toList()
                                    if (insideCell) {
                                        if (cellText.isNotEmpty()) cellText.append('\n')
                                        cellText.append(paragraph)
                                        currentCellParagraphs?.add(blocks)
                                            ?: fail(ImportErrorCode.XML_NOT_SUPPORTED)
                                    } else {
                                        if (tableDepth != 0) fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                        bodyBlocks += TemplateBodyBlock.Paragraph(blocks)
                                    }
                                }
                                current.clear()
                                paragraphText.clear()
                                paragraphTokens.clear()
                                insideParagraph = false
                            }
                            "tc" -> {
                                val cellParagraphs = currentCellParagraphs
                                    ?: fail(ImportErrorCode.XML_NOT_SUPPORTED)
                                val row = currentRow ?: fail(ImportErrorCode.XML_NOT_SUPPORTED)
                                if (cellParagraphs.size > MAX_CELL_PARAGRAPHS) {
                                    fail(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED)
                                }
                                row += TemplateCell(cellParagraphs.toList())
                                tableCells += cellText.toString()
                                cellText.clear()
                                currentCellParagraphs = null
                                insideCell = false
                            }
                            "tr" -> {
                                val row = currentRow ?: fail(ImportErrorCode.XML_NOT_SUPPORTED)
                                if (row.isEmpty() || row.size > MAX_TABLE_COLUMNS) {
                                    fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                }
                                val table = currentTable ?: fail(ImportErrorCode.XML_NOT_SUPPORTED)
                                if (table.size >= MAX_TABLE_ROWS) fail(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED)
                                table += row.toList()
                                currentRow = null
                            }
                            "tbl" -> {
                                val table = currentTable ?: fail(ImportErrorCode.XML_NOT_SUPPORTED)
                                if (table.isEmpty() || currentRow != null || insideCell) {
                                    fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                                }
                                bodyBlocks += TemplateBodyBlock.Table(table.toList())
                                currentTable = null
                                tableDepth--
                            }
                        }
                        depth--
                    }
                    XmlPullParser.TEXT -> if (insideParagraph) {
                        if (inlineImageRelationships != null && drawingDepth != null) {
                            if (parser.text.any { !it.isWhitespace() }) {
                                fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
                            }
                        } else {
                            current.append(parser.text)
                            paragraphText.append(parser.text)
                        }
                    }
                }
                parser.next()
            }
            if (depth != 0 || tableDepth != 0 || insideParagraph || insideCell ||
                currentTable != null || currentRow != null || sectionDepth != null ||
                drawingDepth != null || inlineDepth != null) {
                fail(ImportErrorCode.XML_NOT_SUPPORTED)
            }
            if (requirePageSettings && (sectionCount != 1 || !pageSizeSeen || !pageMarginsSeen)) {
                fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
            }
            return ParsedDocument(
                paragraphs,
                tableCells,
                bodyBlocks,
                unknownTokens.toList(),
                pageWidthPoints,
                pageHeightPoints,
                pageMargins,
                headerReferenceIds.toSet()
            )
        } catch (e: ImportException) { throw e }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { fail(ImportErrorCode.XML_NOT_SUPPORTED) }
    }

    private data class PageSize(val widthPoints: Float, val heightPoints: Float, val orientation: String)

    private fun parsePageSize(parser: XmlPullParser): PageSize {
        val width = requiredWordInteger(parser, "w", 1)
        val height = requiredWordInteger(parser, "h", 1)
        fun near(actual: Int, expected: Int) = kotlin.math.abs(actual - expected) <= 20
        val result = when {
            near(width, 11906) && near(height, 16838) -> PageSize(595f, 842f, "portrait")
            near(width, 16838) && near(height, 11906) -> PageSize(842f, 595f, "landscape")
            near(width, 12240) && near(height, 15840) -> PageSize(612f, 792f, "portrait")
            near(width, 15840) && near(height, 12240) -> PageSize(792f, 612f, "landscape")
            else -> fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
        }
        val declaredOrientation = wordAttribute(parser, "orient")
        if (declaredOrientation != null && declaredOrientation != result.orientation) {
            fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
        }
        return result
    }

    private fun parsePageMargins(parser: XmlPullParser): TemplatePageMargins {
        val gutterText = wordAttribute(parser, "gutter")
        val gutter = if (gutterText == null) 0
            else gutterText.toIntOrNull() ?: fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
        if (gutter != 0) fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
        return TemplatePageMargins(
            leftPoints = requiredWordInteger(parser, "left", 0) / 20f,
            topPoints = requiredWordInteger(parser, "top", 0) / 20f,
            rightPoints = requiredWordInteger(parser, "right", 0) / 20f,
            bottomPoints = requiredWordInteger(parser, "bottom", 0) / 20f
        )
    }

    private fun requiredWordInteger(parser: XmlPullParser, name: String, minimum: Int): Int {
        val value = wordAttribute(parser, name)?.toIntOrNull() ?: fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
        if (value < minimum) fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
        return value
    }

    private fun wordAttribute(parser: XmlPullParser, name: String): String? =
        parser.getAttributeValue(WORD_NAMESPACE, name)

    private fun checkImportCancellation(cancellationCheck: () -> Unit) {
        if (Thread.currentThread().isInterrupted) {
            throw CancellationException("DOCX import cancelled")
        }
        cancellationCheck()
    }

    private fun secureParser(xml: ByteArray): XmlPullParser {
        val parser = XmlPullParserFactory.newInstance().apply {
            isNamespaceAware = true
            isValidating = false
        }.newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
        parser.setInput(ByteArrayInputStream(xml), "UTF-8")
        return parser
    }

    private fun canonical(name: String): String {
        if (name.isEmpty() || name.startsWith('/') || name.contains('\\') ||
            name.any { it.code !in 0x20..0x7e } || name.contains('%') || name.contains('?') ||
            name.contains('#') || name.contains(':')) fail(ImportErrorCode.PACKAGE_CORRUPT)
        if (name.split('/').any { it.isEmpty() || it == "." || it == ".." }) fail(ImportErrorCode.PACKAGE_CORRUPT)
        return name
    }
    private fun canonicalZipEntryName(name: String): String {
        if (!name.endsWith('/')) return canonical(name)
        return "${canonical(name.dropLast(1))}/"
    }
    private fun verifyEntryAgainstCentral(entry: ZipEntry, central: LocalZipRecord) {
        if (entry.method != central.method ||
            entry.compressedSize != central.centralCompressedSize ||
            entry.size != central.centralUncompressedSize ||
            entry.crc != central.centralCrc) {
            fail(ImportErrorCode.PACKAGE_CORRUPT)
        }
    }

    private data class LocalZipRecord(
        val localOffset: Long,
        val dataOffset: Long,
        val flags: Int,
        val method: Int,
        val centralCrc: Long,
        val centralCompressedSize: Long,
        val centralUncompressedSize: Long,
        val localCrc: Long,
        val localCompressedSize: Long,
        val localUncompressedSize: Long
    )

    private fun readCentralDirectory(
        bytes: ByteArray,
        cancellationCheck: () -> Unit
    ): Map<String, LocalZipRecord>? {
        fun u16(offset: Int): Int =
            (bytes[offset].toInt() and 0xff) or ((bytes[offset + 1].toInt() and 0xff) shl 8)
        fun u32(offset: Int): Long =
            (u16(offset).toLong() and 0xffff) or ((u16(offset + 2).toLong() and 0xffff) shl 16)
        fun zip64ExtraLength(startOffset: Int, length: Int): Int? {
            val limitLong = startOffset.toLong() + length
            if (startOffset < 0 || length < 0 || limitLong > bytes.size) {
                fail(ImportErrorCode.PACKAGE_CORRUPT)
            }
            val limit = limitLong.toInt()
            var extraCursor = startOffset
            var zip64Length: Int? = null
            while (extraCursor < limit) {
                checkImportCancellation(cancellationCheck)
                if (limit - extraCursor < 4) fail(ImportErrorCode.PACKAGE_CORRUPT)
                val identifier = u16(extraCursor)
                val fieldLength = u16(extraCursor + 2)
                val fieldEnd = extraCursor.toLong() + 4L + fieldLength
                if (fieldEnd > limit) fail(ImportErrorCode.PACKAGE_CORRUPT)
                if (identifier == ZIP64_EXTRA_FIELD_ID) {
                    if (zip64Length != null) fail(ImportErrorCode.PACKAGE_CORRUPT)
                    zip64Length = fieldLength
                }
                extraCursor = fieldEnd.toInt()
            }
            return zip64Length
        }

        val start = maxOf(0, bytes.size - ZIP_EOCD_MAX_SIZE)
        var end = -1
        for (offset in bytes.size - ZIP_EOCD_MIN_SIZE downTo start) {
            if ((offset and 255) == 0) checkImportCancellation(cancellationCheck)
            if (u32(offset) == ZIP_EOCD_SIGNATURE &&
                offset + ZIP_EOCD_MIN_SIZE + u16(offset + 20) == bytes.size) {
                end = offset
                break
            }
        }
        if (end < 0 || u16(end + 4) != 0 || u16(end + 6) != 0) return null
        val diskEntries = u16(end + 8)
        val totalEntries = u16(end + 10)
        val directorySize = u32(end + 12)
        val directoryOffset = u32(end + 16)
        if (diskEntries != totalEntries) return null
        val usesZip64Sentinels = diskEntries == ZIP_U16_MAX || totalEntries == ZIP_U16_MAX ||
            directorySize == ZIP_U32_MAX || directoryOffset == ZIP_U32_MAX
        if (usesZip64Sentinels) {
            val locator = end - ZIP64_LOCATOR_SIZE
            if (locator >= 0 && u32(locator) == ZIP64_LOCATOR_SIGNATURE &&
                u32(locator + 4) == 0L && u32(locator + 16) == 1L) {
                fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
            }
            return null
        }
        if (totalEntries > MAX_ENTRIES) fail(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED)
        if (directoryOffset + directorySize != end.toLong()) return null
        var cursor = directoryOffset.toInt()
        val recordsByName = linkedMapOf<String, LocalZipRecord>()
        val localRecords = ArrayList<LocalZipRecord>(totalEntries)
        repeat(totalEntries) {
            checkImportCancellation(cancellationCheck)
            if (cursor < 0 || cursor + ZIP_CENTRAL_HEADER_SIZE > end ||
                u32(cursor) != ZIP_CENTRAL_SIGNATURE) return null
            val flags = u16(cursor + 8)
            val method = u16(cursor + 10)
            val crc = u32(cursor + 16)
            val compressedSize = u32(cursor + 20)
            val uncompressedSize = u32(cursor + 24)
            val nameLength = u16(cursor + 28)
            val extraLength = u16(cursor + 30)
            val commentLength = u16(cursor + 32)
            val diskStart = u16(cursor + 34)
            val localHeaderOffset = u32(cursor + 42)
            val next = cursor.toLong() + ZIP_CENTRAL_HEADER_SIZE + nameLength + extraLength + commentLength
            if (nameLength == 0 || next > end) return null
            val centralZip64Length = zip64ExtraLength(cursor + ZIP_CENTRAL_HEADER_SIZE + nameLength, extraLength)
            val centralZip64RequiredBytes =
                (if (uncompressedSize == ZIP_U32_MAX) 8 else 0) +
                    (if (compressedSize == ZIP_U32_MAX) 8 else 0) +
                    (if (localHeaderOffset == ZIP_U32_MAX) 8 else 0) +
                    (if (diskStart == ZIP_U16_MAX) 4 else 0)
            if (centralZip64Length != null) {
                if (centralZip64Length < centralZip64RequiredBytes ||
                    centralZip64Length == 0 || centralZip64Length % 4 != 0
                ) {
                    fail(ImportErrorCode.PACKAGE_CORRUPT)
                }
                fail(ImportErrorCode.UNSUPPORTED_ELEMENT)
            }
            if (centralZip64RequiredBytes > 0) fail(ImportErrorCode.PACKAGE_CORRUPT)
            if (localHeaderOffset + ZIP_LOCAL_HEADER_SIZE > directoryOffset ||
                u32(localHeaderOffset.toInt()) != ZIP_LOCAL_SIGNATURE) return null
            val nameOffset = cursor + ZIP_CENTRAL_HEADER_SIZE
            val localOffset = localHeaderOffset.toInt()
            val localNameLength = u16(localOffset + 26)
            val localExtraLength = u16(localOffset + 28)
            if (localNameLength != nameLength ||
                localOffset + ZIP_LOCAL_HEADER_SIZE + localNameLength + localExtraLength > directoryOffset ||
                flags != u16(localOffset + 6) || method != u16(localOffset + 8)) return null
            val localCompressedSize = u32(localOffset + 18)
            val localUncompressedSize = u32(localOffset + 22)
            val dataOffset = localHeaderOffset + ZIP_LOCAL_HEADER_SIZE + localNameLength + localExtraLength
            val localCrc = u32(localOffset + 14)
            val record = LocalZipRecord(
                localHeaderOffset, dataOffset, flags, method, crc, compressedSize,
                uncompressedSize, localCrc, localCompressedSize, localUncompressedSize
            )
            localRecords += record
            for (index in 0 until nameLength) {
                if ((index and 4095) == 0) checkImportCancellation(cancellationCheck)
                val value = bytes[nameOffset + index].toInt() and 0xff
                if (value !in 0x20..0x7e ||
                    bytes[nameOffset + index] != bytes[localOffset + ZIP_LOCAL_HEADER_SIZE + index]) return null
            }
            val name = canonicalZipEntryName(String(bytes, nameOffset, nameLength, Charsets.US_ASCII))
            if (recordsByName.put(name, record) != null) return null
            cursor = next.toInt()
        }
        if (cursor.toLong() != directoryOffset + directorySize) return null
        val orderedLocalRecords = localRecords.sortedBy(LocalZipRecord::localOffset)
        orderedLocalRecords.forEachIndexed { index, record ->
            checkImportCancellation(cancellationCheck)
            if (record.method == ZIP_METHOD_STORED) {
                if (record.flags and ZIP_FLAG_DATA_DESCRIPTOR != 0 ||
                    record.localCrc != record.centralCrc ||
                    record.localCompressedSize != record.centralCompressedSize ||
                    record.localUncompressedSize != record.centralUncompressedSize) return null
                val dataEnd = orderedLocalRecords.getOrNull(index + 1)?.localOffset ?: directoryOffset
                val actualStoredSize = dataEnd - record.dataOffset
                if (actualStoredSize < 0L ||
                    actualStoredSize != record.centralCompressedSize ||
                    actualStoredSize != record.centralUncompressedSize) return null
            }
        }
        return recordsByName
    }

    private fun resolveTarget(owner: String, target: String): String {
        if (target.startsWith('/') || target.contains('\\') || target.contains('%') || target.contains('?') ||
            target.contains('#') || target.contains(':')) fail(ImportErrorCode.UNSAFE_RELATIONSHIP)
        val base = when (owner) {
            "_rels/.rels" -> emptyList()
            else -> owner.removeSuffix(".rels").substringBeforeLast('/').split('/').filter { it.isNotEmpty() && it != "_rels" }
        }.toMutableList()
        target.split('/').forEach { segment ->
            when (segment) {
                "", ".", ".." -> fail(ImportErrorCode.UNSAFE_RELATIONSHIP)
                else -> {
                    if (segment.any { it.code !in 0x21..0x7e }) fail(ImportErrorCode.UNSAFE_RELATIONSHIP)
                    base += segment
                }
            }
        }
        return base.joinToString("/")
    }

    private fun allowedPart(name: String): Boolean =
        name in ALLOWED_FIXED_PARTS ||
            name.matches(Regex("word/(header|footer)[0-9]+\\.xml")) ||
            name.matches(Regex("word/_rels/header[0-9]+\\.xml\\.rels")) ||
            name.matches(Regex("word/media/[A-Za-z0-9_.-]+\\.(png|jpe?g)"))

    private inline fun ZipInputStream.readBounded(
        cap: Int,
        noinline cancellationCheck: () -> Unit,
        onBytes: (Int) -> Unit
    ): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            checkImportCancellation(cancellationCheck)
            val count = read(buffer)
            checkImportCancellation(cancellationCheck)
            if (count < 0) break
            if (out.size() + count > cap) fail(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED)
            onBytes(count)
            out.write(buffer, 0, count)
        }
        return out.toByteArray()
    }


    private class ExactByteArrayOutputStream(initialCapacity: Int) : ByteArrayOutputStream(initialCapacity) {
        fun exactBytes(): ByteArray = if (count == buf.size) buf else buf.copyOf(count)
    }

    companion object {
        private const val WORD_NAMESPACE =
            "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
        private const val WORD_DRAWING_NAMESPACE =
            "http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
        private const val DRAWINGML_NAMESPACE =
            "http://schemas.openxmlformats.org/drawingml/2006/main"
        private const val PICTURE_NAMESPACE =
            "http://schemas.openxmlformats.org/drawingml/2006/picture"
        private const val HEADER_RELATIONSHIP_TYPE =
            "http://schemas.openxmlformats.org/officeDocument/2006/relationships/header"
        private const val IMAGE_RELATIONSHIP_TYPE =
            "http://schemas.openxmlformats.org/officeDocument/2006/relationships/image"
        private const val RELATIONSHIPS_NAMESPACE =
            "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
        private const val ZIP_EOCD_SIGNATURE = 0x06054b50L
        private const val ZIP_CENTRAL_SIGNATURE = 0x02014b50L
        private const val ZIP_LOCAL_SIGNATURE = 0x04034b50L
        private const val ZIP_EOCD_MAX_SIZE = 65_557
        private const val ZIP_EOCD_MIN_SIZE = 22
        private const val ZIP_CENTRAL_HEADER_SIZE = 46
        private const val ZIP_LOCAL_HEADER_SIZE = 30
        private const val ZIP_U32_MAX = 0xffffffffL
        private const val ZIP_U16_MAX = 0xffff
        private const val ZIP64_LOCATOR_SIGNATURE = 0x07064b50L
        private const val ZIP64_LOCATOR_SIZE = 20
        private const val ZIP64_EXTRA_FIELD_ID = 0x0001
        private const val ZIP_METHOD_STORED = 0
        private const val ZIP_FLAG_DATA_DESCRIPTOR = 0x8
        private const val MAX_MEDIA_BYTES = 32 * 1024 * 1024
        private const val MAX_IMAGE_DIMENSION = 8192
        private const val MAX_IMAGE_PIXELS = 16_000_000L
        private const val MAX_IMAGE_DECODE_PIXELS = 1_000_000L
        private const val MAIN_DOCUMENT_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"
        private const val RELATIONSHIPS_CONTENT_TYPE =
            "application/vnd.openxmlformats-package.relationships+xml"
        private const val STYLES_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"
        private const val HEADER_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.wordprocessingml.header+xml"
        private const val FOOTER_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.wordprocessingml.footer+xml"
        private const val CORE_PROPERTIES_CONTENT_TYPE =
            "application/vnd.openxmlformats-package.core-properties+xml"
        private const val EXTENDED_PROPERTIES_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.extended-properties+xml"
        private const val SETTINGS_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.wordprocessingml.settings+xml"
        private const val WEB_SETTINGS_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.wordprocessingml.webSettings+xml"
        private const val FONT_TABLE_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.wordprocessingml.fontTable+xml"
        private const val THEME_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.theme+xml"
        private const val FOOTNOTES_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.wordprocessingml.footnotes+xml"
        private const val ENDNOTES_CONTENT_TYPE =
            "application/vnd.openxmlformats-officedocument.wordprocessingml.endnotes+xml"
        private val ALLOWED_FIXED_PARTS = setOf(
            "[Content_Types].xml", "_rels/.rels", "word/document.xml", "word/_rels/document.xml.rels",
            "word/styles.xml", "docProps/core.xml", "docProps/app.xml", "word/settings.xml",
            "word/webSettings.xml", "word/fontTable.xml", "word/theme/theme1.xml",
            "word/footnotes.xml", "word/endnotes.xml"
        )
        private val OPTIONAL_WORD_DOCUMENT_RELATIONSHIPS = mapOf(
            "http://schemas.openxmlformats.org/officeDocument/2006/relationships/settings" to
                "word/settings.xml",
            "http://schemas.openxmlformats.org/officeDocument/2006/relationships/webSettings" to
                "word/webSettings.xml",
            "http://schemas.openxmlformats.org/officeDocument/2006/relationships/fontTable" to
                "word/fontTable.xml",
            "http://schemas.openxmlformats.org/officeDocument/2006/relationships/theme" to
                "word/theme/theme1.xml",
            "http://schemas.openxmlformats.org/officeDocument/2006/relationships/footnotes" to
                "word/footnotes.xml",
            "http://schemas.openxmlformats.org/officeDocument/2006/relationships/endnotes" to
                "word/endnotes.xml"
        )
        private val DEFAULT_WORD_NOTE_TYPES = setOf("separator", "continuationSeparator")
        private val DEFAULT_WORD_NOTE_ELEMENTS =
            setOf("p", "pPr", "spacing", "r", "separator", "continuationSeparator")
        private const val MAX_TABLE_ROWS = 256
        private const val MAX_TABLE_COLUMNS = 8
        private const val MAX_CELL_PARAGRAPHS = 64
        private const val MAX_PACKAGE_BYTES = 20 * 1024 * 1024
        private const val MAX_EXPANDED_BYTES = 64L * 1024 * 1024
        private const val MAX_XML_BYTES = 4 * 1024 * 1024
        private const val MAX_IMAGE_BYTES = 12 * 1024 * 1024
        private const val MAX_ENTRIES = 512
        private const val MAX_XML_DEPTH = 64
        private const val MAX_XML_NODES = 100_000
        private const val MAX_EXPANSION_RATIO = 200
        private const val MAX_UNKNOWN_PLACEHOLDER_COUNT = 64
        private const val MAX_UNKNOWN_PLACEHOLDER_LENGTH = 128
        private val RELATIONSHIP_ID_PATTERN = Regex("[A-Za-z_][A-Za-z0-9_.-]{0,127}")
        private fun fail(
            code: ImportErrorCode,
            unsupportedFeature: UnsupportedWordFeature? = null
        ): Nothing = throw ImportException(code, unsupportedFeature = unsupportedFeature)
    }
}
