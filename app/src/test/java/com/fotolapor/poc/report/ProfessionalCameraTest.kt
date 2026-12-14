package com.fotolapor.poc.report

import com.fotolapor.poc.report.data.ReportDraft
import com.fotolapor.poc.report.data.ReportPhotoWatermarkSettings
import com.fotolapor.poc.watermark.*
import java.util.Calendar
import org.junit.Assert.*
import org.junit.Test

class ProfessionalCameraTest {
    private val time = Calendar.getInstance().apply {
        clear()
        set(2026, Calendar.DECEMBER, 12, 18, 59, 59)
    }.timeInMillis

    @Test fun timestampIsSnapshotNotAViewOfCurrentProfile() {
        val style = PhotoWatermarkStyle.FIELD.copy(
            datePattern = StampDate.NUMERIC, includeStage = true, includeCompany = true,
        )
        val owner = CameraStampContext(company = "Tim A", stage = "Sebelum", phone = "PRIVATE")
        val settings = ReportPhotoWatermarkSettings(
            ReportPhotoWatermarkConfigV1(includeTime = true, style = style), false, false, false,
        )
        val previous = cameraStampAt(time, settings, null, false, context = owner)
        val next = cameraStampAt(time + 1000, settings, null, false,
            context = owner.copy(company = "Tim B", stage = "Sesudah"))
        assertTrue("Tim A" in previous.lines && "Sebelum" in previous.lines)
        assertTrue("12/12/2026" in previous.lines && "18:59" in previous.lines)
        assertFalse("PRIVATE" in previous.lines)
        assertTrue("Tim B" in next.lines && "19:00" in next.lines)
        assertFalse("Tim B" in previous.lines)
    }

    @Test fun defaultContrastIsHighWithoutChangingHistoricalDefaults() {
        assertEquals(StampDesign.LEGACY, PhotoWatermarkStyle.DEFAULT.design)
        assertEquals(55, PhotoWatermarkStyle.DEFAULT.opacityPercent)
        assertTrue(PhotoWatermarkStyle.FIELD.opacityPercent >= 95)
        assertTrue(PhotoWatermarkStyle.FIELD.backgroundOpacity >= 75)
        assertEquals(16, StampDesign.entries.count { it != StampDesign.LEGACY })
    }
    @Test fun reportOnlyDataNeverLeaksToSessionStampEvenIfMetadataWasAccidentallySupplied() {
        val privateReport = ReportDraft(
            "r", "builtin.auto.maintenance", 1, 1, "hash", "template", "PRIVATE_JOB",
            "2026-01-31", "PRIVATE_STAFF", "PRIVATE_SITE", "DRAFT", time, time, 1, "ACTIVE",
        )
        val settings = ReportPhotoWatermarkSettings(
            ReportPhotoWatermarkConfigV1(
                includeStaff = true, includeLocation = true, includeJob = true, style = PhotoWatermarkStyle.FIELD,
            ), false, false, false,
        )
        val snapshot = cameraStampAt(time, settings, null, false, privateReport, CameraStampContext(job = "WORK"))
        assertTrue("WORK" in snapshot.lines)
        assertFalse(snapshot.lines.any { "PRIVATE" in it })
    }

    @Test fun onlyOriginalHashBindsAndEachRecipePreservesOptOut() {
        val digest = "a72f91c8" + "9".repeat(56)
        val plain = PhotoWatermarkStyle.FIELD
        assertTrue(plain.showEvidenceStamp)
        assertNull(plain.evidenceCode)
        assertEquals("••••-••••", plain.forEvidencePreview(true).evidenceCode)
        assertNull(plain.forEvidencePreview(false).evidenceCode)
        val frozen = plain.withSourceStamp(digest)
        assertEquals("A72F-91C8", frozen.evidenceCode)
        assertEquals("A72F-91C8", frozen.recordedCodeFor(digest))
        assertNull(frozen.recordedCodeFor("0".repeat(64)))
        assertNull(plain.recordedCodeFor(digest))
        assertNull(plain.forEvidencePreview(true).recordedCodeFor(digest))
        assertNull(plain.copy(showEvidenceStamp = false).withSourceStamp(digest).recordedCodeFor(digest))
        assertNull(plain.evidenceCode)
        assertTrue(runCatching { plain.withSourceStamp("a72f91c8") }.isFailure)
        assertTrue(runCatching { plain.withSourceStamp("z".repeat(64)) }.isFailure)
        val custom = ReportPhotoWatermarkConfigV1(
            includeNote = true, customNote = "Filter B",
            style = plain.copy(showEvidenceStamp = false, logoPngBase64 = "logo"),
        )
        StampDesign.entries.filterNot { it == StampDesign.LEGACY }.forEach { design ->
            val pick = curatedStamp(design, custom)
            assertEquals(design, pick.style.design)
            assertTrue(pick.style.catalogLayout)
            assertEquals("Filter B", pick.customNote)
            assertEquals("logo", pick.style.logoPngBase64)
            assertFalse(pick.style.showEvidenceStamp)
            assertNull(pick.style.forEvidencePreview(true).evidenceCode)
            assertNull(pick.style.withSourceStamp(digest).evidenceCode)
        }
    }

    @Test fun catalogPrioritizesSelectedFieldsButDoesNotInventThemOrOptInToDeviceGps() {
        val context = CameraStampContext(
            location = "Ruang panel", operator = "Dina", stage = "Sebelum",
            company = "Aruna Teknik", job = "Inspeksi panel", phone = "PRIVATE",
        )
        val expected = mapOf(
            StampDesign.CLOCK to "18:59", StampDesign.STAGE to "Tahap: Sebelum",
            StampDesign.FIELD to "Inspeksi panel", StampDesign.LOCATION to "Lokasi: Ruang panel",
            StampDesign.COMPANY to "Aruna Teknik",
        )
        StampDesign.entries.filterNot { it == StampDesign.LEGACY }.forEach { design ->
            val pick = curatedStamp(design, ReportPhotoWatermarkConfigV1())
            val settings = ReportPhotoWatermarkSettings(pick, false, false, false)
            val mark = cameraStampAt(time, settings, null, false, context = context)
            expected[design]?.let { assertEquals(design.name, it, mark.lines.first()) }
            assertNull(mark.location)
            assertFalse(mark.lines.any { it.contains("PRIVATE") })
            val empty = cameraStampAt(time, settings, null, false)
            assertTrue(empty.lines.none { it.isBlank() || it.endsWith(":") || it.contains("null") })
            assertNull(empty.location)
        }
    }
}
