package com.fotolapor.poc.docx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class DocxImportDiagnosticStoreTest {
    @Test fun storesOnlyBoundedStableFailureCodes() {
        val directory = Files.createTempDirectory("fotolapor-docx-diagnostics-").toFile()
        try {
            var now = 1_000L
            val store = DocxImportDiagnosticStore(directory) { now++ }
            store.record(DocxImportDiagnosticCode.UNKNOWN_PLACEHOLDER)
            store.record(DocxImportDiagnosticCode.UNSUPPORTED_ELEMENT, UnsupportedWordFeature.TEXT_BOX)
            val diagnosticsFile = File(directory, "docx-import-diagnostics.log")
            val initialRecords = diagnosticsFile.readLines()
            assertEquals(2, initialRecords.size)
            assertEquals("v1\t1000\tUNKNOWN_PLACEHOLDER\t-", initialRecords[0])
            assertEquals("v1\t1001\tUNSUPPORTED_ELEMENT\tTEXT_BOX", initialRecords[1])
            repeat(70) { store.record(DocxImportDiagnosticCode.SOURCE_READ_FAILED) }

            val records = diagnosticsFile.readLines()
            assertEquals(64, records.size)
            assertEquals("v1\t1008\tSOURCE_READ_FAILED\t-", records.first())
            assertEquals("v1\t1071\tSOURCE_READ_FAILED\t-", records.last())
            assertTrue(records.all { it.matches(Regex("v1\\t[0-9]+\\t[A-Z_]+\\t(?:-|[A-Z_]+)")) })
            assertFalse(records.joinToString("\n").contains("{{PRIVATE_PLACEHOLDER}}"))
            assertFalse(records.joinToString("\n").contains("content://private/document"))
        } finally {
            directory.deleteRecursively()
        }
    }
}
