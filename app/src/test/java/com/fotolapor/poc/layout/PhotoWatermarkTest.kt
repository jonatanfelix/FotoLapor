package com.fotolapor.poc.layout

import com.fotolapor.poc.docx.TemplateDocument
import com.fotolapor.poc.docx.TokenBlock
import com.fotolapor.poc.watermark.PhotoWatermarkConfig
import com.fotolapor.poc.watermark.PhotoWatermarkMetadata
import com.fotolapor.poc.watermark.ReportWatermarkSnapshot
import org.junit.Assert.assertEquals
import org.junit.Test

class PhotoWatermarkTest {
    @Test fun reportOverrideSnapshotResolvesOnlySelectedAvailableFields() {
        val template = TemplateDocument(
            blocks = emptyList(),
            scalarTokens = emptySet(),
            unknownTokens = emptyList(),
        )
        val override = PhotoWatermarkConfig(
            enabled = true,
            includeDate = false,
            includeTime = true,
            includeLocation = true,
            includeGps = true,
            includeStaff = false,
            includeJob = true,
            includeNote = true,
        )
        val metadata = PhotoWatermarkMetadata(
            date = "2026-10-25",
            time = "09:15",
            location = "Jakarta",
            gps = null,
            staff = "Ayu",
            job = "Servis AC",
            note = "Cek tekanan",
        )
        val defaultSnapshot = ReportWatermarkSnapshot.create(template.photoWatermarkDefaults)
        val reportSnapshot = ReportWatermarkSnapshot.create(template.photoWatermarkDefaults, override)

        assertEquals(template.photoWatermarkDefaults, defaultSnapshot.config)
        assertEquals(override, reportSnapshot.config)
        assertEquals(listOf("09:15", "Jakarta", "Servis AC", "Cek tekanan"), reportSnapshot.linesFor(metadata))
    }

    @Test fun layoutPlanFreezesReportSnapshotForPreviewAndPdf() {
        val template = TemplateDocument(
            blocks = listOf(TokenBlock.PhotoList),
            scalarTokens = emptySet(),
            unknownTokens = emptyList(),
        )
        val override = PhotoWatermarkConfig(
            enabled = true,
            includeDate = false,
            includeTime = true,
            includeLocation = true,
            includeGps = true,
            includeStaff = false,
            includeJob = true,
            includeNote = true,
        )
        val metadata = PhotoWatermarkMetadata(
            date = "2026-10-25",
            time = "09:15",
            location = "Jakarta",
            gps = null,
            staff = "Ayu",
            job = "Servis AC",
            note = "Cek tekanan",
        )
        val photo = LayoutPhoto(
            id = "P01",
            category = "LIST",
            widthPixels = 1600,
            heightPixels = 1200,
            caption = "fixture",
            watermarkMetadata = metadata,
        )
        val plan = LayoutPlanner.create(
            template = template,
            photos = listOf(photo),
            reportWatermarkOverride = override,
        )
        val photoElement = plan.pages.flatMap { it.elements }
            .filterIsInstance<LayoutElement.Photo>().single()
        val frozenSnapshot = requireNotNull(plan.reportWatermarkSnapshot)

        assertEquals(override, frozenSnapshot.config)
        assertEquals(listOf("09:15", "Jakarta", "Servis AC", "Cek tekanan"), photoElement.watermarkLines)
    }
}
