package com.fotolapor.poc.report

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReportPdfDisplayNameTest {
    @Test fun readableTitleAndDateWithoutDuplicatingThem() {
        assertEquals("FotoLapor - Panel timur - 2026-12-12.pdf", reportPdfDisplayName("Panel timur.PDF", "2026-12-12"))
        assertEquals("FotoLapor - Foto 2026-12-12.pdf", reportPdfDisplayName("Foto 2026-12-12", "2026-12-12"))
    }

    @Test fun noPathsOrExecutableSpoofing() {
        assertEquals("FotoLapor - Panel timur.pdf", reportPdfDisplayName("../Panel\\:*\u202E\n<>\"|?timur. ", "../2026"))
        assertEquals("FotoLapor - Laporan.pdf", reportPdfDisplayName("./\\..\t", ""))
    }

    @Test fun preservesWholeCodePointsAndLeavesRoomForTheExtension() {
        val title = "業".repeat(53) + "📷".repeat(12)
        val output = reportPdfDisplayName(title, "2026-12-12")
        assertTrue(output.startsWith("FotoLapor - 業"))
        assertTrue(output.endsWith(" - 2026-12-12.pdf"))
        assertTrue(output.toByteArray().size < 200)
        assertFalse(output.any { it.isSurrogate() })
        assertEquals("FotoLapor - 📷 Lokasi.pdf", reportPdfDisplayName("📷 Lokasi", ""))
    }
}
