package com.fotolapor.poc.report

import com.fotolapor.poc.report.data.PhotoLocation
import com.fotolapor.poc.report.data.PhotoLocationSource
import com.fotolapor.poc.report.data.ReportPhotoWatermarkSettings
import com.fotolapor.poc.watermark.*
import org.junit.Assert.*
import org.junit.Test

class R3StampResolutionTest {
    private val instant = 1_798_200_000_000L
    private val fix = PhotoLocation(-2.98, 104.76, PhotoLocationSource.DEVICE, capturedAtEpochMs = instant)
    private val full = CameraStampContext(
        company = "Uji Dokumen", operator = "Petugas QA", stage = "Ruang mesin",
        job = "Sambungan", location = "Ruang QA", logoPngBase64 = "profile-mark",
        customer = "Area teliti", phone = "do-not-opt-in",
    )
    private val blank = CameraStampContext()
    private fun resolve(
        config: ReportPhotoWatermarkConfigV1,
        identity: CameraStampContext = blank,
        gps: Boolean = false,
        granted: Boolean = gps,
    ) = cameraStampAt(instant,
        ReportPhotoWatermarkSettings(config, allowDeviceGps = gps, readExifGps = false, watermarkGps = gps),
        fix, granted, context = identity)

    @Test fun allOrderedPairsPreserveOnlyAuthorizedFieldsAndEvidenceChoice() {
        val designs = builtInWatermarkDesigns
        assertEquals(16, designs.size)
        for (showCode in listOf(false, true)) for (profile in listOf(blank, full)) {
            for (gps in listOf(false, true)) {
                val clean = designs.associateWith { target ->
                    resolve(builtInWatermarkPreset(target, showCode).config, profile, gps)
                }
                for (before in designs) for (after in designs) {
                    // Start from a prior customized visual position, with a private embedded logo
                    // and stale note. Selecting a ready preset must not carry any of these fields.
                    val initial = builtInWatermarkPreset(before, showCode).config
                    val old = initial.copy(customNote = "OLD CASE", includeNote = true,
                        style = initial.style.copy(center = StampCenter.MIDDLE, corner = PhotoWatermarkCorner.TOP_RIGHT,
                            logoPngBase64 = "old-brand", logoRight = true, useProfileLogo = false))
                    val picked = builtInWatermarkPreset(after, old.style.showEvidenceStamp).config
                    val actual = resolve(picked, profile, gps)
                    assertEquals("$before > $after", clean.getValue(after), actual)
                    assertEquals(2, actual.config.style.catalogRevision)
                    assertNull(actual.config.style.evidenceCode)
                    assertEquals(showCode, actual.config.style.withSourceStamp("0".repeat(64)).evidenceCode != null)
                    assertFalse(actual.config.style.useProfileLogo)
                    assertFalse(actual.lines.any { it.contains("OLD CASE") || it.contains("do-not-opt-in") })
                    assertEquals(if (gps) fix else null, actual.location)
                    assertEquals(gps, "-2.98000, 104.76000" in actual.lines)
                    assertEquals(profile.logoPngBase64.takeIf { picked.style.useProfileLogo },
                        actual.config.style.logoPngBase64)
                    assertEquals(after == StampDesign.SPLIT && profile == full, actual.config.style.splitCompany)
                    // Changing the visual style from Isi has a distinct contract: keep deliberate
                    // current content and profile preferences, but never inherit position.
                    val edited = curatedStamp(after, old)
                    assertEquals("OLD CASE", edited.customNote)
                    assertEquals("old-brand", edited.style.logoPngBase64)
                    assertEquals(picked.style.center, edited.style.center)
                    assertEquals(picked.style.corner, edited.style.corner)
                    assertEquals(picked.style.alignment, edited.style.alignment)
                    assertEquals(picked.style.logoRight, edited.style.logoRight)
                }
            }
        }
    }

    @Test fun splitHasExplicitRolesSoMissingIdentityCannotBecomeFakeBranding() {
        val split = builtInWatermarkPreset(StampDesign.SPLIT).config
        val empty = resolve(split)
        assertEquals(2, empty.lines.size)
        assertTrue(empty.splitFallbackHint()!!.contains("tanggal di kiri"))
        assertFalse(empty.config.style.splitCompany)
        assertNull(empty.config.style.logoPngBase64)
        val logoOnly = resolve(split, CameraStampContext(logoPngBase64 = "logo"))
        assertFalse(logoOnly.config.style.splitCompany)
        assertEquals("logo", logoOnly.config.style.logoPngBase64)
        assertNull(logoOnly.splitFallbackHint())
        val named = resolve(split, full.copy(company = "2026-01-02", logoPngBase64 = null))
        assertEquals("2026-01-02", named.lines.first())
        assertTrue(named.config.style.splitCompany)
        assertNull(named.splitFallbackHint())
        val noConsent = resolve(split, blank.copy(company = "   -  "), gps = true, granted = false)
        assertEquals(empty, noConsent)
        val noName = resolve(split.copy(style = split.style.copy(includeCompany = false, useProfileLogo = false)), full)
        assertFalse(noName.config.style.splitCompany)
        assertFalse("Uji Dokumen" in noName.lines)
        assertNull(noName.config.style.logoPngBase64)
        assertNull(resolve(split.copy(enabled = false), full).splitFallbackHint())
        val codeOnly = split.copy(includeDate = false, includeTime = false)
        assertTrue(resolve(codeOnly).splitFallbackHint()!!.contains("cap bukti"))
        assertTrue(resolve(codeOnly.copy(style = split.style.copy(showEvidenceStamp = false)))
            .splitFallbackHint()!!.contains("Belum ada data"))
    }

    @Test fun priorCameraSelectionUpgradesOnlyAtNewExposureAndNeverBindsAnOldIdentity() {
        val current = builtInWatermarkPreset(StampDesign.SPLIT).config
        val prior = current.copy(style = current.style.copy(catalogRevision = 1))
        val historical = prior.copy(style = prior.style.withSourceStamp("ab".repeat(32)))
        val live = resolve(prior, full)
        assertTrue(live.config.style.splitCompany)
        assertEquals(2, live.config.style.catalogRevision)
        assertEquals(1, prior.style.catalogRevision)
        assertEquals(1, historical.style.catalogRevision)
        assertEquals("ABAB-ABAB", historical.style.evidenceCode)
        val discardedIdentity = resolve(live.config.copy(style = live.config.style.copy(
            useProfileLogo = true, logoPngBase64 = null)), blank)
        assertFalse(discardedIdentity.config.style.splitCompany)
        assertNull(discardedIdentity.config.style.logoPngBase64)
        assertEquals(resolve(current), discardedIdentity)
    }
}
