package com.fotolapor.poc.report

import com.fotolapor.poc.report.data.AutoLaporSnapshot
import com.fotolapor.poc.report.data.ReportDensity
import com.fotolapor.poc.report.data.ReportDesignCatalog
import com.fotolapor.poc.report.data.ReportGrid
import com.fotolapor.poc.report.data.ReportLayoutOptions
import com.fotolapor.poc.report.data.ReportPiece
import com.fotolapor.poc.report.data.withDisplay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GalleryReportDisplayTest {
    @Test fun savedLayoutSurvivesRecreationWithoutCopyingSampleIdentity() {
        val layout = ReportLayoutOptions(ReportDensity.COMPACT, adaptive = false,
            hidden = setOf(ReportPiece.CONTACT, ReportPiece.CAPTION, ReportPiece.NUMBER))
        val sample = ReportDesignCatalog.apply(AutoLaporSnapshot(company = "Private", phone = "Secret"),
            ReportDesignCatalog.all.first(), ReportGrid.SIXTEEN).withDisplay(layout)
        val draft = BetaPhotoDraft(title = "Dokumentasi").toggle("a").withDesign(sample)
        val saved = draft.savedFields()
        val restored = requireNotNull(BetaPhotoDraft.restore(saved))
        assertEquals(sample.templateDefaults(), restored.designOptions())
        assertEquals(layout, restored.designOptions().layout)
        assertNull(BetaPhotoDraft.restore(saved.toMutableList().also { it[5] = "broken" }))
    }
}
