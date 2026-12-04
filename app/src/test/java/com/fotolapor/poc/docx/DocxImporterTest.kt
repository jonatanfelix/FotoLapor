package com.fotolapor.poc.docx

import com.fotolapor.poc.layout.LayoutPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.concurrent.CancellationException
import java.util.zip.ZipOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.file.Files
import java.util.zip.ZipFile

class DocxImporterTest {

    @Test fun importsBoundedInputStreamWithoutTakingOwnership() {
        val source = TrackingInputStream(packageBytes("{{JUDUL}}"))
        val result = DocxImporter().import(source)
        assertEquals(listOf(TokenBlock.Scalar("JUDUL")), result.blocks)
        assertTrue("Importer must leave stream ownership with its caller", !source.closed)
    }

    @Test fun rejectsInputStreamAbovePackageLimitBeforeParsing() {
        val source = RepeatingInputStream(20 * 1024 * 1024 + 1)
        val error = runCatching { DocxImporter().import(source) }.exceptionOrNull()
        assertTrue("Expected a package-limit error, got $error", error is ImportException)
        assertEquals(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED, (error as ImportException).code)
    }
    @Test fun parsesSupportedTokensInDocumentOrder() {
        val result = DocxImporter().import(packageBytes("{{JUDUL}} {{FOTO_SEBELUM}} {{FOTO_LIST}} {{FOTO_GRID:3}} {{FOTO_SESUDAH}}"))
        assertEquals(listOf("JUDUL"), result.scalarTokens.toList())
        assertEquals(listOf(TokenBlock.Scalar("JUDUL"), TokenBlock.PhotoCategory("BEFORE"), TokenBlock.PhotoList, TokenBlock.PhotoGrid(3), TokenBlock.PhotoCategory("AFTER")), result.blocks)
        assertTrue(result.unknownTokens.isEmpty())
    }

    @Test fun rejectsUnknownTokenWithExactPlaceholder() {
        val error = runCatching { DocxImporter().import(packageBytes("{{UNKNOWN}}")) }.exceptionOrNull()
        val exception = error as ImportException
        assertEquals(ImportErrorCode.UNKNOWN_PLACEHOLDER, exception.code)
        assertEquals(listOf("{{UNKNOWN}}"), exception.unknownTokens)
    }

    @Test fun rejectsMoreThanSixtyFourUnknownPlaceholdersAsPackageLimitExceeded() {
        val text = (1..65).joinToString(" ") { "{{UNKNOWN_$it}}" }
        val error = runCatching { DocxImporter().import(packageBytes(text)) }.exceptionOrNull()

        assertTrue("Expected a bounded diagnostic limit, got $error", error is ImportException)
        assertEquals(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED, (error as ImportException).code)
    }

    @Test fun rejectsAnOversizedUnknownPlaceholderWithoutRetainingIt() {
        val text = "{{${"X".repeat(129)}}}"
        val error = runCatching { DocxImporter().import(packageBytes(text)) }.exceptionOrNull()

        assertTrue("Expected a bounded diagnostic limit, got $error", error is ImportException)
        assertEquals(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED, (error as ImportException).code)
    }


    @Test fun stopsBoundedInputReadWhenThreadIsInterrupted() {
        val source = InterruptingInputStream(packageBytes("{{JUDUL}}"))
        try {
            val error = runCatching { DocxImporter().import(source) }.exceptionOrNull()

            assertTrue("Expected import cancellation, got $error", error is CancellationException)
            assertTrue("Import should stop before consuming the package", source.bytesRead < source.sourceSize)
            assertFalse("Importer must leave the stream open for its caller", source.closed)
        } finally {
            Thread.interrupted()
        }
    }
    @Test fun stopsPlaceholderParserAtCancellationCheckpointWithoutReturningDocument() {
        val text = (1..130).joinToString(" ") { "{{JUDUL}}" }
        var checkpoints = 0
        val error = runCatching {
            TemplateValidator.parse(
                text,
                maxUnknownTokens = 64,
                maxUnknownTokenLength = 128,
                cancellationCheck = {
                    checkpoints++
                    if (checkpoints == 2) throw CancellationException("test cancellation")
                }
            )
        }.exceptionOrNull()

        assertTrue("Expected cancellation before a template document is returned, got $error", error is CancellationException)
        assertEquals(2, checkpoints)
    }
    @Test fun rejectsNonZip() {
        val error = runCatching { DocxImporter().import("not docx".toByteArray()) }.exceptionOrNull()
        assertEquals(ImportErrorCode.NOT_DOCX, (error as ImportException).code)
    }
    @Test fun importsWordGeneratedOptionalPartsWithoutDroppingDocumentText() {
        val imported = DocxImporter().import(packageBytesWithWordOptionalParts())

        assertEquals(listOf("Word-generated report"), imported.bodyText)
    }

    @Test fun rejectsActualFootnoteContentInWordOptionalParts() {
        val error = runCatching {
            DocxImporter().import(packageBytesWithWordOptionalParts(includeActualFootnote = true))
        }.exceptionOrNull()

        assertTrue("Expected Word footnote content to be rejected, got $error", error is ImportException)
        assertEquals(ImportErrorCode.UNSUPPORTED_ELEMENT, (error as ImportException).code)
    }

    @Test fun rejectsDirectoryRecordsWithTraversalPaths() {
        val error = runCatching {
            DocxImporter().import(packageBytes("", directoryEntries = listOf("word/../")))
        }.exceptionOrNull()
        assertTrue("Expected an unsafe package-path error, got $error", error is ImportException)
        assertEquals(ImportErrorCode.PACKAGE_CORRUPT, (error as ImportException).code)
    }

    @Test fun rejectsExternalRelationship() {
        val error = runCatching { DocxImporter().import(packageBytes("", "<Relationship Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/image\" TargetMode=\"External\" Target=\"https://example.invalid\"/>")) }.exceptionOrNull()
        assertEquals(ImportErrorCode.UNSAFE_RELATIONSHIP, (error as ImportException).code)
    }

    @Test fun rejectsRelationshipTraversal() {
        val error = runCatching { DocxImporter().import(packageBytes("", "<Relationship Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/image\" Target=\"../evil.xml\"/>")) }.exceptionOrNull()
        assertEquals(ImportErrorCode.UNSAFE_RELATIONSHIP, (error as ImportException).code)
    }

    @Test fun rejectsGridOutsideBounds() {
        val error = runCatching { DocxImporter().import(packageBytes("{{FOTO_GRID:5}}")) }.exceptionOrNull()
        assertEquals(ImportErrorCode.UNKNOWN_PLACEHOLDER, (error as ImportException).code)
    }
    @Test fun rejectsMalformedXmlAndPackagePathEscapes() {
        val malformed = runCatching { DocxImporter().import(packageBytesFromDocument("<not-closed>")) }.exceptionOrNull()
        assertEquals(ImportErrorCode.XML_NOT_SUPPORTED, (malformed as ImportException).code)
        val unsafe = runCatching { DocxImporter().import(packageBytesWithPart("../outside.xml", "x")) }.exceptionOrNull()
        assertEquals(ImportErrorCode.PACKAGE_CORRUPT, (unsafe as ImportException).code)
    }

    @Test fun tokenMayBeSplitAcrossAdjacentRuns() {
        val result = DocxImporter().import(packageBytesFromDocument(
            """<w:document xmlns:w="urn:w"><w:body><w:p><w:r><w:t>{{JU</w:t></w:r><w:r><w:t>DUL}}</w:t></w:r></w:p></w:body></w:document>"""
        ))
        assertEquals(listOf(TokenBlock.Scalar("JUDUL")), result.blocks)
    }
    @Test fun preservesOrdinaryTextAroundTokens() {
        val result = DocxImporter().import(packageBytes("Heading {{JUDUL}} tail"))
        assertEquals(
            listOf(TokenBlock.Text("Heading "), TokenBlock.Scalar("JUDUL"), TokenBlock.Text(" tail")),
            result.blocks
        )
    }

    @Test fun acceptsGridColumnBoundaries() {
        assertEquals(listOf(TokenBlock.PhotoGrid(1)),
            DocxImporter().import(packageBytes("{{FOTO_GRID:1}}")).blocks)
        assertEquals(listOf(TokenBlock.PhotoGrid(4)),
            DocxImporter().import(packageBytes("{{FOTO_GRID:4}}")).blocks)
    }

    @Test fun rejectsDocumentTypeMissingFromContentTypes() {
        val incomplete = """<Types><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/></Types>"""
        val error = runCatching {
            DocxImporter().import(packageBytes("", contentTypes = incomplete))
        }.exceptionOrNull()
        assertEquals(ImportErrorCode.PACKAGE_CORRUPT, (error as ImportException).code)
    }

    @Test fun rejectsDocumentTypeDeclarations() {
        val document = """<!DOCTYPE w:document [<!ENTITY local SYSTEM "file:///etc/passwd">]><w:document xmlns:w="urn:w"><w:body><w:p><w:r><w:t>&local;</w:t></w:r></w:p></w:body></w:document>"""
        val error = runCatching {
            DocxImporter().import(packageBytesFromDocument(document))
        }.exceptionOrNull()
        assertEquals(ImportErrorCode.XML_NOT_SUPPORTED, (error as ImportException).code)
    }

    @Test fun preservesDocumentOrderAndSimpleTableCellsInVersionedModel() {
        val document = """<w:document xmlns:w="urn:w"><w:body><w:p><w:r><w:t>Before</w:t></w:r></w:p><w:tbl><w:tr><w:tc><w:p><w:r><w:t>Petugas</w:t></w:r></w:p></w:tc><w:tc><w:p><w:r><w:t>{{PETUGAS}}</w:t></w:r></w:p></w:tc></w:tr></w:tbl></w:body></w:document>"""
        val result = DocxImporter().import(packageBytesFromDocument(document))
        assertEquals(1, result.schemaVersion)
        assertEquals(
            listOf(
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("Before"))),
                TemplateBodyBlock.Table(listOf(listOf(
                    TemplateCell(listOf(listOf(TokenBlock.Text("Petugas")))),
                    TemplateCell(listOf(listOf(TokenBlock.Scalar("PETUGAS"))))
                )))
            ),
            result.bodyBlocks
        )
    }

    @Test fun rejectsMalformedPlaceholderSyntax() {
        val error = runCatching { DocxImporter().import(packageBytes("{{JUDUL")) }.exceptionOrNull()
        assertEquals(ImportErrorCode.UNKNOWN_PLACEHOLDER, (error as ImportException).code)
    }
    @Test fun rejectsTraversalFromHeaderRelationships() {
        val error = runCatching { DocxImporter().import(packageBytesWithHeaderTraversal()) }.exceptionOrNull()
        assertEquals(ImportErrorCode.UNSAFE_RELATIONSHIP, (error as ImportException).code)
    }

    @Test fun rejectsTrackedDeletionsInsteadOfImportingDeletedText() {
        val document = """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body><w:p><w:r><w:t>Keep</w:t></w:r><w:del><w:r><w:delText>deleted</w:delText></w:r></w:del></w:p></w:body></w:document>"""
        val error = runCatching {
            DocxImporter().import(packageBytesFromDocument(document))
        }.exceptionOrNull()
        assertEquals(ImportErrorCode.UNSUPPORTED_ELEMENT, (error as ImportException).code)
    }

    @Test fun preservesWordTabAsVisibleWhitespace() {
        val document = """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body><w:p><w:r><w:t>Site</w:t><w:tab/><w:t>North</w:t></w:r></w:p></w:body></w:document>"""
        val result = DocxImporter().import(packageBytesFromDocument(document))
        assertEquals(listOf("Site    North"), result.bodyText)
    }

    @Test fun importsLetterLandscapePageGeometryAndExplicitMargins() {
        val document = """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body><w:p><w:r><w:t>Landscape</w:t></w:r></w:p><w:sectPr><w:pgSz w:w="15840" w:h="12240" w:orient="landscape"/><w:pgMar w:top="720" w:right="1080" w:bottom="900" w:left="1080" w:gutter="0"/></w:sectPr></w:body></w:document>"""
        val template = DocxImporter().import(packageBytesFromDocument(document))
        val page = LayoutPlanner.create(template, emptyList()).pages.single()
        assertEquals(792f, page.widthPoints, 0f)
        assertEquals(612f, page.heightPoints, 0f)
        assertEquals(54f, page.footer.left, 0f)
        assertEquals(738f, page.footer.right, 0f)
        assertEquals(543f, page.footer.top, 0f)
        assertEquals(567f, page.footer.bottom, 0f)
    }

    @Test fun rejectsPageGeometryOutsideA4OrLetterProfile() {
        val document = """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body><w:p><w:r><w:t>Custom</w:t></w:r></w:p><w:sectPr><w:pgSz w:w="10000" w:h="15000"/><w:pgMar w:top="720" w:right="720" w:bottom="720" w:left="720"/></w:sectPr></w:body></w:document>"""
        val error = runCatching {
            DocxImporter().import(packageBytesFromDocument(document))
        }.exceptionOrNull()
        assertEquals(ImportErrorCode.UNSUPPORTED_ELEMENT, (error as ImportException).code)
    }

    @Test fun requiresSupportedPageSizeAndMarginsInTheSingleSection() {
        val document = """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body><w:p><w:r><w:t>Missing margins</w:t></w:r></w:p><w:sectPr><w:pgSz w:w="11906" w:h="16838"/></w:sectPr></w:body></w:document>"""
        val error = runCatching {
            DocxImporter().import(packageBytesFromDocument(document))
        }.exceptionOrNull()
        assertEquals(ImportErrorCode.UNSUPPORTED_ELEMENT, (error as ImportException).code)
    }
    @Test fun rejectsMalformedGutterRatherThanTreatingItAsZero() {
        val document = """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body><w:p><w:r><w:t>Bad gutter</w:t></w:r></w:p><w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="720" w:right="720" w:bottom="840" w:left="720" w:gutter="invalid"/></w:sectPr></w:body></w:document>"""
        val error = runCatching {
            DocxImporter().import(packageBytesFromDocument(document))
        }.exceptionOrNull()
        assertEquals(ImportErrorCode.UNSUPPORTED_ELEMENT, (error as ImportException).code)
    }
    @Test fun rejectsTextBoxesInsteadOfSilentlyDroppingTheirText() {
        val document = """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"><w:body><w:p><w:r><w:drawing><wp:inline><w:txbxContent><w:p><w:r><w:t>Text in a Word text box</w:t></w:r></w:p></w:txbxContent></wp:inline></w:drawing></w:r></w:p></w:body></w:document>"""
        assertUnsupportedStructure("text box", document)
    }

    @Test fun rejectsFloatingImagesInsteadOfSilentlyDroppingPlacement() {
        val document = """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"><w:body><w:p><w:r><w:drawing><wp:anchor><wp:extent cx="100" cy="100"/></wp:anchor></w:drawing></w:r></w:p></w:body></w:document>"""
        assertUnsupportedStructure("floating image", document)
    }

    @Test fun rejectsNestedTablesInsteadOfFlatteningThem() {
        val document = """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body><w:tbl><w:tr><w:tc><w:p><w:r><w:t>Outer cell</w:t></w:r></w:p><w:tbl><w:tr><w:tc><w:p><w:r><w:t>Nested cell</w:t></w:r></w:p></w:tc></w:tr></w:tbl></w:tc></w:tr></w:tbl></w:body></w:document>"""
        assertUnsupportedStructure("nested table", document)
    }

    @Test fun rejectsMultipleSectionsInsteadOfAssumingOnePageGeometry() {
        val section = """<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="720" w:right="720" w:bottom="840" w:left="720"/></w:sectPr>"""
        val document = """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body><w:p><w:pPr>$section</w:pPr></w:p>$section</w:body></w:document>"""
        assertUnsupportedStructure("multiple sections", document)
    }



    private fun packageBytesWithHeaderTraversal(): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            fun part(name: String, body: String) { zip.putNextEntry(ZipEntry(name)); zip.write(body.toByteArray()); zip.closeEntry() }
            part("[Content_Types].xml", supportedContentTypes(includeHeader = true))
            part("_rels/.rels", """<Relationships><Relationship Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>""")
            part("word/document.xml", """<w:document xmlns:w="urn:w"><w:body/></w:document>""")
            part("word/_rels/document.xml.rels", """<Relationships><Relationship Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/header" Target="header1.xml"/></Relationships>""")
            part("word/header1.xml", """<w:hdr xmlns:w="urn:w"><w:p/></w:hdr>""")
            part("word/_rels/header1.xml.rels", """<Relationships><Relationship Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="../evil.xml"/></Relationships>""")
        }
        return out.toByteArray()
    }

    @Test fun rejectsXmlPartAboveBoundedSize() {
        val body = "<w:document xmlns:w=\"urn:w\"><w:body><w:p><w:r><w:t>${"x".repeat(4 * 1024 * 1024 + 1)}</w:t></w:r></w:p></w:body></w:document>"
        val error = runCatching { DocxImporter().import(packageBytesFromDocument(body)) }.exceptionOrNull()
        assertEquals(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED, (error as ImportException).code)
    }
    @Test fun rejectsHighlyCompressedXmlAboveExpansionRatio() {
        val expandedText = "x".repeat(2 * 1024 * 1024)
        val error = runCatching {
            DocxImporter().import(packageBytes(expandedText))
        }.exceptionOrNull()
        assertEquals(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED, (error as ImportException).code)
    }

    @Test fun rejectsMoreThan512PackageEntriesAsLimitExceeded() {
        val error = runCatching { DocxImporter().import(packageWithHeaderParts(509)) }.exceptionOrNull()
        assertTrue("Expected a package-limit error, got $error", error is ImportException)
        assertEquals(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED, (error as ImportException).code)
    }
    @Test fun rejectsCentralDirectoryCompressedSizeMismatch() {
        val compressed = packageBytes("x".repeat(2 * 1024 * 1024))
        val forgedDirectorySize = overrideCentralCompressedSize(
            compressed,
            "word/document.xml",
            16 * 1024
        )
        val error = runCatching { DocxImporter().import(forgedDirectorySize) }.exceptionOrNull()
        assertTrue("Expected a corrupt-package error after central-directory size forgery, got $error", error is ImportException)
        assertEquals(ImportErrorCode.PACKAGE_CORRUPT, (error as ImportException).code)
    }

    @Test fun rejectsDeflatedCentralDirectoryCrcMismatch() {
        val source = packageBytes("{{JUDUL}}")
        val forged = overrideCentralU32(source, "word/document.xml", 16, 0L)
        val error = runCatching { DocxImporter().import(forged) }.exceptionOrNull()

        assertTrue("Expected a corrupt-package error after CRC forgery, got $error", error is ImportException)
        assertEquals(ImportErrorCode.PACKAGE_CORRUPT, (error as ImportException).code)
    }

    @Test fun rejectsDeflatedCentralDirectoryUncompressedSizeMismatch() {
        val source = packageBytes("{{JUDUL}}")
        val forged = overrideCentralU32(source, "word/document.xml", 24, 999_999L)
        val error = runCatching { DocxImporter().import(forged) }.exceptionOrNull()

        assertTrue("Expected a corrupt-package error after expanded-size forgery, got $error", error is ImportException)
        assertEquals(ImportErrorCode.PACKAGE_CORRUPT, (error as ImportException).code)
    }

    @Test fun rejectsPerEntryZip64SizesAsUnsupported() {
        val source = packageBytes("{{JUDUL}}")
        val zip64 = withPerEntryZip64Sizes(source, "word/document.xml")
        val file = Files.createTempFile("fotolapor-per-entry-zip64-", ".docx").toFile()
        try {
            file.writeBytes(zip64)
            ZipFile(file).use { archive ->
                val entry = requireNotNull(archive.getEntry("word/document.xml"))
                val content = archive.getInputStream(entry).use { it.readBytes() }
                assertEquals(entry.size, content.size.toLong())
            }

            val error = runCatching { DocxImporter().import(zip64) }.exceptionOrNull()
            assertTrue("Expected valid per-entry ZIP64 to be unsupported, got $error", error is ImportException)
            assertEquals(ImportErrorCode.UNSUPPORTED_ELEMENT, (error as ImportException).code)
        } finally {
            file.delete()
        }
    }

    @Test fun rejectsUnreferencedVersionOneHeaderInsteadOfImportingItsText() {
        val header = """<w:hdr xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:p><w:r><w:t>ORPHAN HEADER</w:t></w:r></w:p></w:hdr>"""
        val error = runCatching {
            DocxImporter().import(
                packageBytes(
                    "",
                    contentTypes = supportedContentTypes(includeHeader = true),
                    extraParts = listOf("word/header1.xml" to header),
                )
            )
        }.exceptionOrNull()

        assertTrue("Expected an unsupported-part rejection, got $error", error is ImportException)
        assertEquals(ImportErrorCode.UNSUPPORTED_ELEMENT, (error as ImportException).code)
    }

    private fun withPerEntryZip64Sizes(bytes: ByteArray, partName: String): ByteArray {
        fun u16(offset: Int): Int =
            (bytes[offset].toInt() and 0xff) or ((bytes[offset + 1].toInt() and 0xff) shl 8)
        fun u32(offset: Int): Long =
            (u16(offset).toLong() and 0xffff) or ((u16(offset + 2).toLong() and 0xffff) shl 16)

        val searchStart = maxOf(0, bytes.size - 65_557)
        var end = -1
        for (offset in bytes.size - 22 downTo searchStart) {
            if (u32(offset) == 0x06054b50L && offset + 22 + u16(offset + 20) == bytes.size) {
                end = offset
                break
            }
        }
        check(end >= 0)
        val directorySize = u32(end + 12)
        var cursor = u32(end + 16).toInt()
        while (cursor < end) {
            check(u32(cursor) == 0x02014b50L)
            val nameLength = u16(cursor + 28)
            val extraLength = u16(cursor + 30)
            val commentLength = u16(cursor + 32)
            val name = String(bytes, cursor + 46, nameLength, Charsets.US_ASCII)
            if (name == partName) {
                val compressedSize = u32(cursor + 20)
                val uncompressedSize = u32(cursor + 24)
                val localHeaderOffset = u32(cursor + 42).toInt()
                val zip64Extra = ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN)
                    .putShort(1.toShort())
                    .putShort(16.toShort())
                    .putLong(uncompressedSize)
                    .putLong(compressedSize)
                    .array()
                val insertAt = cursor + 46 + nameLength + extraLength
                val result = ByteArray(bytes.size + zip64Extra.size)
                bytes.copyInto(result, 0, 0, insertAt)
                zip64Extra.copyInto(result, insertAt)
                bytes.copyInto(result, insertAt + zip64Extra.size, insertAt)
                ByteBuffer.wrap(result).order(ByteOrder.LITTLE_ENDIAN).apply {
                    putShort(cursor + 6, 45.toShort())
                    putShort(cursor + 30, (extraLength + zip64Extra.size).toShort())
                    putInt(cursor + 20, -1)
                    putInt(cursor + 24, -1)
                    putShort(localHeaderOffset + 4, 45.toShort())
                    putInt(end + zip64Extra.size + 12, (directorySize + zip64Extra.size).toInt())
                }
                return result
            }
            cursor += 46 + nameLength + extraLength + commentLength
        }
        error("Missing central directory entry: $partName")
    }

    private fun overrideCentralU32(bytes: ByteArray, partName: String, fieldOffset: Int, value: Long): ByteArray {
        val result = bytes.copyOf()
        fun u16(offset: Int): Int =
            (result[offset].toInt() and 0xff) or ((result[offset + 1].toInt() and 0xff) shl 8)
        fun u32(offset: Int): Long =
            (u16(offset).toLong() and 0xffff) or ((u16(offset + 2).toLong() and 0xffff) shl 16)

        val searchStart = maxOf(0, result.size - 65_557)
        var end = -1
        for (offset in result.size - 22 downTo searchStart) {
            if (u32(offset) == 0x06054b50L && offset + 22 + u16(offset + 20) == result.size) {
                end = offset
                break
            }
        }
        check(end >= 0)
        var cursor = u32(end + 16).toInt()
        while (cursor < end) {
            check(u32(cursor) == 0x02014b50L)
            val nameLength = u16(cursor + 28)
            val extraLength = u16(cursor + 30)
            val commentLength = u16(cursor + 32)
            val name = String(result, cursor + 46, nameLength, Charsets.US_ASCII)
            if (name == partName) {
                java.nio.ByteBuffer.wrap(result)
                    .order(java.nio.ByteOrder.LITTLE_ENDIAN)
                    .putInt(cursor + fieldOffset, value.toInt())
                return result
            }
            cursor += 46 + nameLength + extraLength + commentLength
        }
        error("Missing central directory entry: $partName")
    }

    private fun overrideCentralCompressedSize(bytes: ByteArray, partName: String, size: Int): ByteArray {
        val result = bytes.copyOf()
        fun u16(offset: Int): Int =
            (result[offset].toInt() and 0xff) or ((result[offset + 1].toInt() and 0xff) shl 8)
        fun u32(offset: Int): Long =
            (u16(offset).toLong() and 0xffff) or ((u16(offset + 2).toLong() and 0xffff) shl 16)

        val searchStart = maxOf(0, result.size - 65_557)
        var end = -1
        for (offset in result.size - 22 downTo searchStart) {
            if (u32(offset) == 0x06054b50L && offset + 22 + u16(offset + 20) == result.size) {
                end = offset
                break
            }
        }
        check(end >= 0)
        var cursor = u32(end + 16).toInt()
        while (cursor < end) {
            check(u32(cursor) == 0x02014b50L)
            val nameLength = u16(cursor + 28)
            val extraLength = u16(cursor + 30)
            val commentLength = u16(cursor + 32)
            val name = String(result, cursor + 46, nameLength, Charsets.US_ASCII)
            if (name == partName) {
                java.nio.ByteBuffer.wrap(result)
                    .order(java.nio.ByteOrder.LITTLE_ENDIAN)
                    .putInt(cursor + 20, size)
                return result
            }
            cursor += 46 + nameLength + extraLength + commentLength
        }
        error("Missing central directory entry: $partName")
    }


    private fun packageBytesFromDocument(document: String): ByteArray = packageBytes("", document = document)

    private fun packageBytesWithWordOptionalParts(includeActualFootnote: Boolean = false): ByteArray {
        val wordNamespace = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
        val notes = if (includeActualFootnote) {
            """<w:footnote w:id="1"><w:p><w:r><w:t>Unsupported note</w:t></w:r></w:p></w:footnote>"""
        } else {
            """<w:footnote w:type="separator" w:id="-1"><w:p><w:r><w:separator/></w:r></w:p></w:footnote><w:footnote w:type="continuationSeparator" w:id="0"><w:p><w:r><w:continuationSeparator/></w:r></w:p></w:footnote>"""
        }
        val wordParts = listOf(
            "word/styles.xml" to """<w:styles xmlns:w="$wordNamespace"/>""",
            "word/settings.xml" to """<w:settings xmlns:w="$wordNamespace"/>""",
            "word/webSettings.xml" to """<w:webSettings xmlns:w="$wordNamespace"/>""",
            "word/fontTable.xml" to """<w:fonts xmlns:w="$wordNamespace"/>""",
            "word/theme/theme1.xml" to """<a:theme xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"/>""",
            "word/footnotes.xml" to """<w:footnotes xmlns:w="$wordNamespace">$notes</w:footnotes>""",
            "word/endnotes.xml" to """<w:endnotes xmlns:w="$wordNamespace"><w:endnote w:type="separator" w:id="-1"><w:p><w:r><w:separator/></w:r></w:p></w:endnote><w:endnote w:type="continuationSeparator" w:id="0"><w:p><w:r><w:continuationSeparator/></w:r></w:p></w:endnote></w:endnotes>"""
        )
        val relationships = listOf(
            "styles" to "styles.xml",
            "settings" to "settings.xml",
            "webSettings" to "webSettings.xml",
            "fontTable" to "fontTable.xml",
            "theme" to "theme/theme1.xml",
            "footnotes" to "footnotes.xml",
            "endnotes" to "endnotes.xml"
        ).joinToString("") { (type, target) ->
            """<Relationship Id="rId-$type" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/$type" Target="$target"/>"""
        }
        val overrides = listOf(
            "word/styles.xml" to "application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml",
            "word/settings.xml" to "application/vnd.openxmlformats-officedocument.wordprocessingml.settings+xml",
            "word/webSettings.xml" to "application/vnd.openxmlformats-officedocument.wordprocessingml.webSettings+xml",
            "word/fontTable.xml" to "application/vnd.openxmlformats-officedocument.wordprocessingml.fontTable+xml",
            "word/theme/theme1.xml" to "application/vnd.openxmlformats-officedocument.theme+xml",
            "word/footnotes.xml" to "application/vnd.openxmlformats-officedocument.wordprocessingml.footnotes+xml",
            "word/endnotes.xml" to "application/vnd.openxmlformats-officedocument.wordprocessingml.endnotes+xml"
        ).joinToString("") { (part, type) ->
            """<Override PartName="/$part" ContentType="$type"/>"""
        }
        val contentTypes = supportedContentTypes().replace("</Types>", "$overrides</Types>")
        return packageBytes(
            text = "Word-generated report",
            relationship = relationships,
            contentTypes = contentTypes,
            extraParts = wordParts
        )
    }

    private fun packageWithHeaderParts(headerCount: Int): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            fun part(name: String, body: String) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(body.toByteArray())
                zip.closeEntry()
            }
            part("[Content_Types].xml", supportedContentTypes())
            part("_rels/.rels", """<Relationships><Relationship Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>""")
            part("word/document.xml", """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body/></w:document>""")
            part("word/_rels/document.xml.rels", "<Relationships/>")
            repeat(headerCount) { index ->
                part("word/header$index.xml", """<w:hdr xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"/>""")
            }
        }
        return out.toByteArray()
    }

    private fun packageBytesWithPart(name: String, value: String): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("[Content_Types].xml")); zip.write(supportedContentTypes().toByteArray()); zip.closeEntry()
            zip.putNextEntry(ZipEntry("word/document.xml")); zip.write("""<w:document xmlns:w="urn:w"><w:body/></w:document>""".toByteArray()); zip.closeEntry()
            zip.putNextEntry(ZipEntry(name)); zip.write(value.toByteArray()); zip.closeEntry()
        }
        return out.toByteArray()
    }

    private fun packageBytes(
        text: String,
        relationship: String? = null,
        document: String? = null,
        contentTypes: String = supportedContentTypes(),
        directoryEntries: List<String> = emptyList(),
        extraParts: List<Pair<String, String>> = emptyList()
    ): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            directoryEntries.forEach { name ->
                zip.putNextEntry(ZipEntry(name))
                zip.closeEntry()
            }
            fun part(name: String, body: String) { zip.putNextEntry(ZipEntry(name)); zip.write(body.toByteArray()); zip.closeEntry() }
            part("[Content_Types].xml", contentTypes)
            part("_rels/.rels", """<Relationships><Relationship Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>""")
            val sourceDocument = document ?: """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body><w:p><w:r><w:t>$text</w:t></w:r></w:p></w:body></w:document>"""
            val wordNamespace = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
            val normalizedDocument = sourceDocument.replace(
                "xmlns:w=\"urn:w\"", "xmlns:w=\"$wordNamespace\""
            )
            val defaultSection = """<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="720" w:right="720" w:bottom="840" w:left="720"/></w:sectPr>"""
            val documentWithSection = if ("<w:sectPr" in normalizedDocument) normalizedDocument
                else normalizedDocument.replace("</w:body>", "$defaultSection</w:body>")
            part("word/document.xml", documentWithSection)
            extraParts.forEach { (name, body) -> part(name, body) }
            part("word/_rels/document.xml.rels", "<Relationships>${relationship.orEmpty()}</Relationships>")
        }
        return out.toByteArray()
    }

    private fun supportedContentTypes(includeHeader: Boolean = false): String {
        val headerOverride = if (includeHeader) {
            """<Override PartName="/word/header1.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.header+xml"/>"""
        } else ""
        return """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Default Extension="png" ContentType="image/png"/><Default Extension="jpg" ContentType="image/jpeg"/><Default Extension="jpeg" ContentType="image/jpeg"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>$headerOverride</Types>"""
    }
    private fun assertUnsupportedStructure(label: String, document: String) {
        val error = runCatching { DocxImporter().import(packageBytesFromDocument(document)) }.exceptionOrNull()
        assertTrue("Expected $label to be rejected, got $error", error is ImportException)
        assertEquals("$label must be rejected explicitly", ImportErrorCode.UNSUPPORTED_ELEMENT, (error as ImportException).code)
    }

    private class TrackingInputStream(private val source: ByteArray) : ByteArrayInputStream(source) {
        var closed = false
            private set

        override fun close() {
            closed = true
        }
    }

    private class RepeatingInputStream(private var remaining: Int) : InputStream() {
        override fun read(): Int {
            if (remaining == 0) return -1
            remaining--
            return 0
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (remaining == 0) return -1
            val count = minOf(length, remaining)
            buffer.fill(0, offset, offset + count)
            remaining -= count
            return count
        }
    }
    private class InterruptingInputStream(val source: ByteArray) : InputStream() {
        val sourceSize: Int get() = source.size
        var bytesRead = 0
            private set
        var closed = false
            private set

        override fun available(): Int = source.size - bytesRead

        override fun read(): Int {
            if (bytesRead >= source.size) return -1
            val value = source[bytesRead++].toInt() and 0xff
            Thread.currentThread().interrupt()
            return value
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (bytesRead >= source.size) return -1
            val count = minOf(length, 1, source.size - bytesRead)
            source.copyInto(buffer, offset, bytesRead, bytesRead + count)
            bytesRead += count
            Thread.currentThread().interrupt()
            return count
        }

        override fun close() {
            closed = true
        }
    }
}


