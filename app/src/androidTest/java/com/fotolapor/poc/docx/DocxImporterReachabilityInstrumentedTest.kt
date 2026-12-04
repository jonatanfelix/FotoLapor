package com.fotolapor.poc.docx

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import java.util.zip.ZipFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DocxImporterReachabilityInstrumentedTest {
    @Test fun rejectsUnreferencedMediaInVersionOneTemplate() {
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val source = assets.open("FotoLapor-Contoh-Template.docx").use { it.readBytes() }
        val parsed = DocxImporter().import(source)
        assertEquals("The bundled v1 header-logo fixture must stay in scope", 1, parsed.schemaVersion)
        val logo = parsed.images.single { it.partName.endsWith("logo.png") }.bytes
        val candidate = appendUnreferencedMedia(source, "word/media/orphan.png", logo)

        val error = runCatching { DocxImporter().import(candidate) }.exceptionOrNull()
        assertTrue("Expected unreferenced media to be rejected, got $error", error is ImportException)
        assertEquals(ImportErrorCode.UNSUPPORTED_ELEMENT, (error as ImportException).code)
    }
    @Test fun rejectsPerEntryZip64SizesAsUnsupportedOnAndroid() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val source = instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx").use { it.readBytes() }
        val zip64 = withPerEntryZip64Sizes(source, "word/document.xml")
        val cacheDir = instrumentation.targetContext.cacheDir
        check(cacheDir.isDirectory || cacheDir.mkdirs())
        val file = File.createTempFile("fotolapor-zip64-entry-", ".docx", cacheDir)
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
                val extra = ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN)
                    .putShort(1.toShort())
                    .putShort(16.toShort())
                    .putLong(uncompressedSize)
                    .putLong(compressedSize)
                    .array()
                val insertAt = cursor + 46 + nameLength + extraLength
                val result = ByteArray(bytes.size + extra.size)
                bytes.copyInto(result, 0, 0, insertAt)
                extra.copyInto(result, insertAt)
                bytes.copyInto(result, insertAt + extra.size, insertAt)
                ByteBuffer.wrap(result).order(ByteOrder.LITTLE_ENDIAN).apply {
                    putShort(cursor + 6, 45.toShort())
                    putShort(cursor + 30, (extraLength + extra.size).toShort())
                    putInt(cursor + 20, -1)
                    putInt(cursor + 24, -1)
                    putShort(localHeaderOffset + 4, 45.toShort())
                    putInt(end + extra.size + 12, (directorySize + extra.size).toInt())
                }
                return result
            }
            cursor += 46 + nameLength + extraLength + commentLength
        }
        error("Missing central directory entry: $partName")
    }


    private fun appendUnreferencedMedia(source: ByteArray, name: String, bytes: ByteArray): ByteArray {
        val result = ByteArrayOutputStream()
        ZipInputStream(ByteArrayInputStream(source)).use { input ->
            ZipOutputStream(result).use { output ->
                while (true) {
                    val entry = input.nextEntry ?: break
                    output.putNextEntry(ZipEntry(entry.name))
                    if (!entry.isDirectory) input.copyTo(output)
                    output.closeEntry()
                    input.closeEntry()
                }
                output.putNextEntry(ZipEntry(name))
                output.write(bytes)
                output.closeEntry()
            }
        }
        return result.toByteArray()
    }
}
