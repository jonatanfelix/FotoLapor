package com.fotolapor.poc.report.data

import com.fotolapor.poc.report.CameraStampContext
import com.fotolapor.poc.report.WatermarkPreset
import com.fotolapor.poc.report.workStamp
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import com.fotolapor.poc.watermark.PhotoWatermarkStyle
import org.junit.Assert.*
import org.junit.Test

class AutoLaporContractTest {
    @Test fun namedThenDefaultThenSavedQuickNeverSilentlyFallsBackToAnotherLogo() {
        val primary = WatermarkPreset("default", "A",
            ReportPhotoWatermarkConfigV1(style = PhotoWatermarkStyle.FIELD.copy(logoPngBase64 = "A")),
            isDefault = true)
        val other = WatermarkPreset("other", "B",
            ReportPhotoWatermarkConfigV1(style = PhotoWatermarkStyle.FIELD.copy(logoPngBase64 = "B")))
        val catalog = listOf(other, primary)
        assertEquals(primary, catalog.workStamp(""))
        assertEquals(other, catalog.workStamp("other"))
        assertNull(listOf(other).workStamp(""))
        assertTrue(runCatching { catalog.workStamp("removed") }.isFailure)
        assertTrue(runCatching { (catalog + other.copy(isDefault = true)).workStamp("") }.isFailure)
    }

    @Test fun profileSeparatesAllowedPhotoAndReportData() {
        val profile = AutoLaporProfileRow(
            company = "Bengkel", operator = "Dea", phone = "000", email = "qa@example.invalid",
            address = "Uji", logoPngBase64 = "logo",
            watermarkMask = AutoIdentity.OPERATOR.bit or AutoIdentity.PHONE.bit,
            reportMask = AutoIdentity.COMPANY.bit or AutoIdentity.LOGO.bit,
        )
        assertEquals(CameraStampContext(operator = "Dea", phone = "000"), profile.forCamera())
        assertEquals("-", profile.reportOperator())
        assertEquals(AutoLaporSnapshot(company = "Bengkel", logoPngBase64 = "logo"),
            profile.brand(AutoLaporSnapshot()))
        val disabled = profile.copy(watermarkMask = 0, reportMask = 0)
        assertEquals(CameraStampContext(), disabled.forCamera())
        assertEquals(AutoLaporSnapshot(), disabled.brand(AutoLaporSnapshot()))
    }

    @Test fun noReusedCustomerOrBrandInPreset() {
        val saved = AutoLaporPreset("example", " Kunjungan ", "Uji",
            AutoLaporSnapshot(company = "Nama lama", customer = "Alpha", phone = "123", logoPngBase64 = "private"),
            suggestions = "  Filter  \n\nKompresor\nFilter").normalized()
        assertEquals(AutoLaporSnapshot(), saved.options)
        assertEquals("Kunjungan", saved.name)
        assertEquals("Filter\nKompresor", saved.suggestions)
    }

    @Test fun presetsAreDistinctAndDefaultDoesNotOverrideLastUntilChosen() {
        assertEquals(4, AUTO_PRESETS.map { it.options.stages }.distinct().size)
        assertEquals("general", AutoLaporState().selected.id)
        val profile = AutoLaporProfileRow(lastPresetId = "service")
        assertEquals("service", AutoLaporState(profile = profile).selected.id)
        val selected = AutoLaporState(profile = profile.copy(defaultPresetId = "inspection")).selected
        assertEquals(listOf("Dokumentasi", "Temuan", "Tindakan"), selected.options.stages.values.toList())
    }

    @Test fun invalidMeaninglessStagesAndOnePhotoComparisonCannotBeSaved() {
        listOf(
            AutoLaporSnapshot(stages = mapOf("BEFORE" to "A", "AFTER" to " a ")),
            AutoLaporSnapshot(stages = emptyMap()),
            AutoLaporSnapshot(stages = mapOf("X" to "X")),
            AutoLaporSnapshot(stages = PAIR_STAGES, templateId = PAIR_FORMAT, photosPerPage = 1),
            AutoLaporSnapshot(accentHex = "color"),
        ).forEach { item -> assertTrue(runCatching { item.validated() }.isFailure) }
    }

    @Test fun stagesRespectChosenOrderAndPreservePhotoOrderWithinStage() {
        val options = AutoLaporSnapshot(stages = linkedMapOf("AFTER" to "Hasil", "BEFORE" to "Awal"))
        val rows = listOf(image("a", "BEFORE"), image("b", "AFTER"), image("c", "AFTER"), image("d", null))
        assertEquals(listOf("b", "c", "a", "d"), autoOrderGroups(rows, options).flatten().map { it.id })
    }

    @Test fun pairsRemainIntactAndUnmatchedImagesNeverGetInferredPartners() {
        val options = AutoLaporSnapshot(templateId = PAIR_FORMAT, stages = PAIR_STAGES, photosPerPage = 2)
        val rows = listOf(
            image("a", "AFTER", "P"), image("b", "BEFORE"), image("c", "BEFORE", "P"),
            image("d", "AFTER"), image("e", "AFTER", "Broken"), image("f", null),
        )
        assertEquals(
            listOf(listOf("c", "a"), listOf("b"), listOf("d"), listOf("e"), listOf("f")),
            autoOrderGroups(rows, options).map { group -> group.map { it.id } },
        )
    }

    private fun image(id: String, stage: String?, pair: String? = null) = PhotoEntity(
        id, "work", "test.jpg", "PICKER_IMPORT", "a".repeat(64), "image/jpeg", 1L,
        10, 10, null, 1L, 0, 0, "READY", categoryId = stage, pairId = pair,
    )
}
