package com.fotolapor.poc.report

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fotolapor.poc.report.data.AutoLaporSnapshot
import com.fotolapor.poc.report.data.ReportDesignCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Android's real JSONObject must be used to exercise report persistence. */
@RunWith(AndroidJUnit4::class)
class OwnerCatalogSerializationTest {
    @Test fun everyPickerDesignAndGridRoundTripsAcrossSerializedReportAndGallery() {
        for (design in ReportDesignCatalog.all) {
            for (grid in design.grids) {
                val camera = ReportDesignCatalog.apply(AutoLaporSnapshot(), design, grid)
                val report = requireNotNull(AutoLaporSnapshot.decode(camera.templateDefaults().encode()))
                val gallery = BetaPhotoDraft().withDesign(report).designOptions().validated()
                for (choice in listOf(report, gallery)) {
                    assertEquals(design, ReportDesignCatalog.resolve(choice))
                    assertEquals(grid, ReportDesignCatalog.grid(choice))
                    val template = BuiltInTemplates.auto.single { it.id == design.templateId }
                    assertEquals(template, BuiltInTemplates.resolve(
                        choice.templateId, template.contentRevision, template.sha256,
                    ))
                }
            }
        }
    }

    @Test fun suggestingAModernDesignPreservesTheLegacySerializedSnapshot() {
        val original = AutoLaporSnapshot(customer = "Aruna", company = "Utama").encode()
        val restored = requireNotNull(AutoLaporSnapshot.decode(original))
        assertTrue(restored.designId.isEmpty() && restored.gridId.isEmpty())
        assertEquals("doc.classic", ReportDesignCatalog.resolve(restored).id)
        assertEquals(original, restored.encode())
    }
}
