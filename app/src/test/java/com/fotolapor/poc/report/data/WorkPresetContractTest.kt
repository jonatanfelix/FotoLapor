package com.fotolapor.poc.report.data

import com.fotolapor.poc.report.WatermarkPreset
import com.fotolapor.poc.report.WorkWatermarks
import com.fotolapor.poc.report.reportFields
import com.fotolapor.poc.report.workProfile
import com.fotolapor.poc.report.workSnapshotStamp
import com.fotolapor.poc.report.workStamp
import com.fotolapor.poc.watermark.PhotoWatermarkStyle
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import com.fotolapor.poc.watermark.StampDesign
import org.junit.Assert.*
import org.junit.Test

class WorkPresetContractTest {
    private val quick = ReportPhotoWatermarkConfigV1(
        includeNote = true, customNote = "Privat",
        style = PhotoWatermarkStyle.FIELD.copy(logoPngBase64 = "local", showEvidenceStamp = false),
    )
    private val profile = AutoLaporProfileRow(
        company = "Perusahaan contoh", operator = "Petugas", phone = "123", email = "privat",
        watermarkMask = AutoIdentity.COMPANY.bit, reportMask = AutoIdentity.OPERATOR.bit,
    )

    @Test fun eachScenarioHasIndependentSubjectsAndAValidDocumentGrid() {
        val presets = WORK_PRESETS
        assertEquals(21, presets.size)
        assertEquals(presets.size, presets.distinctBy { it.id }.size)
        assertEquals(presets.size, presets.distinctBy { it.name }.size)
        assertEquals(presets.size, presets.distinctBy { it.suggestions }.size)
        assertEquals(presets.size, presets.distinctBy { it.options.stages }.size)
        assertEquals(AUTO_FORMATS.toSet(), presets.map { it.options.templateId }.toSet())
        assertTrue(presets.map { it.options.designId }.distinct().size >= 12)
        assertTrue(presets.mapNotNull { it.watermarkId.workDesign() }.toSet().size >= 10)
        for (item in presets) {
            assertEquals(item, item.normalized())
            assertEquals(item.options.templateDefaults(), item.options)
            assertTrue(item.suggestions.lines().size in 3..8)
            assertTrue(item.options.designId.isNotBlank())
            val grid = ReportDesignCatalog.grid(item.options)
            assertEquals(item.options.photosPerPage, grid.count)
            assertEquals(item.options.gridId, grid.name)
            assertTrue(grid in ReportDesignCatalog.resolve(item.options).grids)
            assertEquals(item.id, AutoLaporState(profile.copy(defaultPresetId = item.id)).selected.id)
        }
    }

    @Test fun originalFourIdsKeepTheirCameraAndStageSemantics() {
        for (seed in AUTO_PRESETS) {
            val recipe = WORK_PRESETS.single { it.id == seed.id }
            assertEquals(seed.name, recipe.name)
            assertEquals(seed.title, recipe.title)
            assertEquals(seed.options.stages, recipe.options.stages)
            assertEquals(seed.options.templateId, recipe.options.templateId)
            assertEquals(seed.options.photosPerPage, recipe.options.photosPerPage)
            assertTrue(recipe.watermarkId.isBlank())
        }
        assertEquals("printer", AutoLaporState(profile.copy(defaultPresetId = "gone", lastPresetId = "printer")).selected.id)
        assertEquals("general", AutoLaporState(profile.copy(defaultPresetId = "gone", lastPresetId = "gone")).selected.id)
    }

    @Test fun resolvedSamplesUseTheSameConfigAsNewJobsAndNeverPullOldCustomerData() {
        val sources = WorkWatermarks(quick)
        for (preset in WORK_PRESETS) {
            val preview = requireNotNull(sources.preview(preset, profile))
            val selected = emptyList<WatermarkPreset>().workStamp(preset.watermarkId)
            assertEquals(preset.workSnapshotStamp(profile, selected?.config, quick), preview.config)
            assertEquals("", preview.config.customNote)
            assertFalse(preview.config.includeNote)
            assertFalse(preview.config.style.showEvidenceStamp)
            assertNull(preview.identity.location)
            assertNull(preview.identity.customer)
            assertNull(preview.identity.phone)
            assertNull(preview.identity.email)
            assertNull(preview.identity.operator)
            assertEquals(if (preset.useProfile) profile.company else null, preview.identity.company)
            assertEquals(preset.options.stages.values.first(), preview.identity.stage)
            assertFalse(preset.reportFields(profile).contains("Perusahaan"))
            assertEquals(preset.useProfile, preset.reportFields(profile).contains("Petugas"))
            if (preset.watermarkId.isNotBlank()) {
                assertEquals(preset.watermarkId.workDesign(), preview.config.style.design)
                assertNull(preview.config.style.logoPngBase64)
            }
        }
    }

    @Test fun disablingProfileDiscardsProfileAndAnUnrelatedQuickLogo() {
        val privateJob = WORK_PRESETS.first().copy(useProfile = false)
        val all = profile.copy(reportMask = 127, watermarkMask = 127)
        val permitted = privateJob.workProfile(all)
        assertEquals(AutoLaporSnapshot(), permitted.brand(AutoLaporSnapshot()))
        assertEquals("-", permitted.reportOperator())
        assertNull(permitted.forCamera().company)
        val preview = requireNotNull(WorkWatermarks(quick).preview(privateJob, all))
        assertNull(preview.config.style.logoPngBase64)
        assertNull(preview.identity.operator)
        assertNull(preview.identity.phone)
        assertFalse(preview.config.style.includeContact)
    }

    @Test fun metadataAndPerPhotoEvidenceAreNeverInventedForTheNextJob() {
        val preset = WORK_PRESETS.first().copy(options = AutoLaporSnapshot(showMetadata = false))
        val fields = preset.reportFields(profile)
        assertFalse(fields.contains("Petugas"))
        assertFalse(fields.contains("Pelanggan"))
        assertFalse(fields.contains("Tanggal"))
        assertFalse(fields.contains("Lokasi"))
        val issued = ReportPhotoWatermarkConfigV1(style = PhotoWatermarkStyle.FIELD.withSourceStamp("0".repeat(64)))
        assertNotNull(issued.style.evidenceCode)
        assertNull(preset.workSnapshotStamp(profile, issued, quick).style.evidenceCode)
        assertNull(preset.workSnapshotStamp(profile, null, issued).style.evidenceCode)
    }

    @Test fun chosenDesignNeverFallsBackToTheWrongWatermark() {
        val selected = WatermarkPreset("saved", "Pilihan", quick, true)
        val named = listOf(selected)
        assertEquals(selected, named.workStamp(""))
        assertEquals(selected, named.workStamp("saved"))
        for (design in StampDesign.entries.filterNot { it == StampDesign.LEGACY }) {
            assertEquals(design, design.workKey().workDesign())
            assertEquals(design, named.workStamp(design.workKey())?.config?.style?.design)
        }
        for (badKey in listOf("deleted", "work.stamp.v1:LEGACY", "work.stamp.v1:future")) {
            assertTrue(runCatching { named.workStamp(badKey) }.isFailure)
            assertNull(WorkWatermarks(quick, named).preview(WORK_PRESETS.first().copy(watermarkId = badKey), profile))
        }
    }
}
