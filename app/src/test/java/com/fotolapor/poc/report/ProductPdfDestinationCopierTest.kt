package com.fotolapor.poc.report

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ProductPdfDestinationCopierTest {
    @get:Rule val temporaryFolder = TemporaryFolder()

    @Test fun copiesAndVerifiesPdfWithoutChangingPrivateSource() {
        val sourceBytes = pdfBytes()
        val source = File(temporaryFolder.root, "verified.pdf").apply { writeBytes(sourceBytes) }
        val output = ByteArrayOutputStream()

        val copied = ProductPdfDestinationCopier.copy(
            source = source,
            expectedByteCount = sourceBytes.size.toLong(),
            expectedSha256 = sourceBytes.sha256(),
            openOutput = { output },
        )

        assertEquals(sourceBytes.size.toLong(), copied)
        assertArrayEquals(sourceBytes, output.toByteArray())
        assertArrayEquals(sourceBytes, source.readBytes())
    }

    @Test fun providerCloseFailureCannotBeReportedAsCompletedCopy() {
        val sourceBytes = pdfBytes()
        val source = File(temporaryFolder.root, "verified.pdf").apply { writeBytes(sourceBytes) }
        var closeAttempted = false
        val output = object : ByteArrayOutputStream() {
            override fun close() {
                closeAttempted = true
                super.close()
                throw IOException("provider close failed")
            }
        }

        val failure = runCatching {
            ProductPdfDestinationCopier.copy(
                source = source,
                expectedByteCount = sourceBytes.size.toLong(),
                expectedSha256 = sourceBytes.sha256(),
                openOutput = { output },
            )
        }.exceptionOrNull()

        assertTrue("The copy must fail when the provider close fails", failure is IOException)
        assertTrue("The provider stream must be closed", closeAttempted)
        assertArrayEquals(sourceBytes, source.readBytes())
    }

    @Test fun providerFlushFailureCannotBeReportedAsCompletedCopy() {
        val sourceBytes = pdfBytes()
        val source = File(temporaryFolder.root, "verified.pdf").apply { writeBytes(sourceBytes) }
        var closeAttempted = false
        val output = object : ByteArrayOutputStream() {
            override fun flush() {
                throw IOException("provider flush failed")
            }

            override fun close() {
                closeAttempted = true
                super.close()
            }
        }

        val failure = runCatching {
            ProductPdfDestinationCopier.copy(
                source = source,
                expectedByteCount = sourceBytes.size.toLong(),
                expectedSha256 = sourceBytes.sha256(),
                openOutput = { output },
            )
        }.exceptionOrNull()

        assertTrue("The copy must fail when the provider flush fails", failure is IOException)
        assertTrue("The stream must still close after a flush failure", closeAttempted)
        assertArrayEquals(sourceBytes, source.readBytes())
    }

    private fun pdfBytes() = "%PDF-1.7\nFotoLapor test fixture\n%%EOF\n".toByteArray(Charsets.US_ASCII)

    private fun ByteArray.sha256(): String = MessageDigest.getInstance("SHA-256")
        .digest(this)
        .joinToString("") { "%02x".format(it) }
}
