package com.fotolapor.poc.docx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DocxImportPresentationTest {
    @Test fun displayNameDropsProviderPathAndControlCharacters() {
        val name = safeDocxDisplayName("C:\\private\\Report\u0000 Final.docx")
        assertEquals("Report Final.docx", name)
        assertFalse(name.contains("private"))
        assertFalse(name.any(Char::isISOControl))
    }

    @Test fun reviewListsSupportedPlaceholdersOnceInStableOrder() {
        val document = TemplateDocument(
            blocks = listOf(
                TokenBlock.PhotoCategory("AFTER"),
                TokenBlock.PhotoGrid(2),
                TokenBlock.PhotoList,
                TokenBlock.Scalar("PETUGAS"),
            ),
            scalarTokens = linkedSetOf("PETUGAS", "JUDUL", "TANGGAL"),
            unknownTokens = emptyList(),
            headerBlocks = listOf(TokenBlock.Scalar("TANGGAL")),
        )

        assertEquals(
            listOf("{{PETUGAS}}", "{{TANGGAL}}", "{{JUDUL}}", "{{FOTO_LIST}}", "{{FOTO_GRID:2}}", "{{FOTO_SESUDAH}}"),
            detectedDocxPlaceholders(document),
        )
    }

    @Test fun unsupportedFeatureMessageNamesTheWordFeatureAndCorrection() {
        val message = docxImportErrorMessage(
            ImportException(ImportErrorCode.UNSUPPORTED_ELEMENT, unsupportedFeature = UnsupportedWordFeature.TEXT_BOX),
        )

        assertTrue(message.contains("kotak teks"))
        assertTrue(message.contains("teks biasa"))
    }

    @Test fun unknownPlaceholderMessagePreservesTheExactTokenForCorrection() {
        val message = docxImportErrorMessage(
            ImportException(ImportErrorCode.UNKNOWN_PLACEHOLDER, listOf("{{CUSTOM_SITE}}")),
        )

        assertTrue(message.contains("{{CUSTOM_SITE}}"))
        assertTrue(message.contains("Perbaiki dokumen Word"))
    }
}
