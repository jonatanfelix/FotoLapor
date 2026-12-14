package com.fotolapor.poc.report

import com.fotolapor.poc.report.data.ReportPhotoWatermarkSettings
import com.fotolapor.poc.report.data.workDesign
import com.fotolapor.poc.report.data.workKey
import com.fotolapor.poc.watermark.PhotoWatermarkStyle
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import com.fotolapor.poc.watermark.StampDesign
import org.junit.Assert.*
import org.junit.Test

class ReadyWatermarkConfigTest {
    @Test fun builtInsAreCompleteFreshRecipesWithSharedVersionedIdentity() {
        val all = builtInWatermarkDesigns.map { builtInWatermarkPreset(it) }
        assertEquals(16, all.size)
        assertEquals(all.size, all.distinctBy { it.id }.size)
        assertEquals(all.size, all.distinctBy { it.config }.size)
        assertTrue(runCatching { builtInWatermarkPreset(StampDesign.LEGACY) }.isFailure)
        all.forEach { ready ->
            val recipe = ready.config
            val design = recipe.style.design
            assertEquals(design.workKey(), ready.id)
            assertEquals(design, ready.id.workDesign())
            assertEquals(ready, emptyList<WatermarkPreset>().workStamp(ready.id))
            assertTrue(recipe.enabled && recipe.style.catalogLayout && recipe.style.showEvidenceStamp)
            assertFalse(recipe.includeNote || recipe.style.includeContact)
            assertTrue(recipe.customNote.isEmpty())
            assertNull(recipe.style.evidenceCode)
            assertNull(recipe.style.logoPngBase64)
            val withoutSeal = builtInWatermarkPreset(design, showEvidenceStamp = false).config
            assertEquals(recipe.copy(style = recipe.style.copy(showEvidenceStamp = false)), withoutSeal)
            val edited = recipe.copy(
                includeNote = true, customNote = "Panel B",
                style = recipe.style.copy(logoPngBase64 = "personal", textScale = 121),
            )
            assertNotEquals(edited, ready.config)
            assertEquals(ready, builtInWatermarkPreset(design))
        }
    }

    @Test fun sampleIdentityNeverLeaksAndStyleAdjustmentsPreserveTheCurrentUserData() {
        val myConfig = ReportPhotoWatermarkConfigV1(includeNote = true, customNote = "Panel B",
            style = PhotoWatermarkStyle.FIELD.copy(logoPngBase64 = "personal", showEvidenceStamp = false))
        builtInWatermarkDesigns.forEach { design ->
            val editedStyle = curatedStamp(design, myConfig)
            assertEquals("Panel B", editedStyle.customNote)
            assertEquals("personal", editedStyle.style.logoPngBase64)
            val clean = builtInWatermarkPreset(design, myConfig.style.showEvidenceStamp).config
            val mark = cameraStampAt(
                1_700_000_000_000L, ReportPhotoWatermarkSettings(clean, false, false, false), null, false,
            )
            assertNull(mark.location)
            assertTrue(mark.lines.isNotEmpty())
            assertFalse(mark.lines.any { line ->
                listOf("Dina", "Panel B", "Aruna", "Tim Operasional", "Sesudah", "Inspeksi unit",
                    "Palembang", "-2.99083", "104.75661").any { it in line }
            })
            assertNull(mark.config.style.logoPngBase64)
            assertNull(mark.config.style.withSourceStamp("f".repeat(64)).evidenceCode)
        }
    }
}
