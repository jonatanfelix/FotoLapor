package com.fotolapor.poc.report

import com.fotolapor.poc.report.data.AUTO_FORMATS
import com.fotolapor.poc.report.data.AutoLaporSnapshot
import com.fotolapor.poc.report.data.ReportDesignCatalog
import com.fotolapor.poc.report.data.WORK_PRESETS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** NEW19: design identity, not just a localized label or a matching card count. */
class OwnerCatalogIdentityTest {
    @Test fun cameraReportGalleryAndPresetsResolveTheSameImmutableTemplate() {
        val families = GalleryFamily.entries.map { it.templateId }.toSet()
        assertEquals(AUTO_FORMATS.toSet(), families)
        assertEquals(families, BuiltInTemplates.auto.map { it.id }.toSet())
        val designs = ReportDesignCatalog.all
        assertEquals(designs.size, designs.distinctBy { it.id }.size)
        assertEquals(families, designs.map { it.templateId }.toSet())
        assertEquals("doc.classic", designs.single { it.name == "Dokumentasi Klasik" }.id)
        for (design in designs) {
            val template = BuiltInTemplates.auto.single { it.id == design.templateId }
            for (grid in design.grids) {
                val camera = ReportDesignCatalog.apply(AutoLaporSnapshot(), design, grid)
                val report = camera.templateDefaults().validated()
                val gallery = BetaPhotoDraft().withDesign(camera).designOptions().validated()
                for (choice in listOf(camera, report, gallery)) {
                    assertEquals(design, ReportDesignCatalog.resolve(choice))
                    assertEquals(grid, ReportDesignCatalog.grid(choice))
                    assertEquals(template, BuiltInTemplates.resolve(
                        choice.templateId, template.contentRevision, template.sha256,
                    ))
                }
            }
        }
        assertTrue(WORK_PRESETS.isNotEmpty())
        WORK_PRESETS.forEach { preset ->
            val definition = ReportDesignCatalog.resolve(preset.options)
            val gallery = BetaPhotoDraft().withDesign(preset.options).designOptions()
            assertEquals(definition, ReportDesignCatalog.resolve(gallery))
            assertEquals(ReportDesignCatalog.grid(preset.options), ReportDesignCatalog.grid(gallery))
        }
    }

    @Test fun suggestingModernDesignDoesNotUpgradeAnOldReportInPlace() {
        val original = AutoLaporSnapshot(customer = "Aruna", company = "Utama")
        val restored = original.copy().validated()
        assertTrue(restored.designId.isEmpty() && restored.gridId.isEmpty())
        assertEquals("doc.classic", ReportDesignCatalog.resolve(restored).id)
        assertEquals(original, restored)
    }
}
