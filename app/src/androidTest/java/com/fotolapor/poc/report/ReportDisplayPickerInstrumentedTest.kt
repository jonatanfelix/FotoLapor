package com.fotolapor.poc.report

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fotolapor.poc.report.data.AutoLaporSnapshot
import com.fotolapor.poc.report.data.ReportDensity
import com.fotolapor.poc.report.data.ReportDesignCatalog
import com.fotolapor.poc.report.data.ReportGrid
import com.fotolapor.poc.report.data.ReportPiece
import com.fotolapor.poc.report.data.displayOptions
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Exercise the production selector through its real sample/preview and Use action. */
@RunWith(AndroidJUnit4::class)
class ReportDisplayPickerInstrumentedTest {
    @get:Rule val ui = createAndroidComposeRule<DocxTemplatePreviewTestActivity>()

    private fun ready() {
        ui.waitUntil(30_000L) { ui.onAllNodesWithTag("design-preview-page").fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun chooseDenseFixedGridWithOnlyTitlePhotosAndCaptions() {
        val selected = AtomicReference<AutoLaporSnapshot>()
        val initial = ReportDesignCatalog.apply(AutoLaporSnapshot(),
            ReportDesignCatalog.all.single { it.id == "doc.classic" })
        ui.setContent {
            MaterialTheme {
                ProfessionalDesignPicker(initial, onBack = {}, onUse = { selected.set(it) }, previewFirst = true)
            }
        }
        ready()
        ui.onNodeWithTag("design-grid-open").performClick()
        fun tap(tag: String) = ui.onNodeWithTag(tag).performScrollTo().performClick()
        tap("design-grid-SIXTEEN")
        ui.onNodeWithTag("design-dimensions").assertTextContains("4 kolom × 4 baris", substring = true)
        tap("design-density-COMPACT").assertIsSelected()
        tap("design-fixed").assertIsSelected()
        tap("auto-doc-metadata")
        tap("design-title-photos")
        ui.onNodeWithTag("design-field-CAPTION").assertIsOff()
        tap("design-field-CAPTION").assertIsOn()
        tap("design-grid-done")
        ready()
        ui.onNodeWithTag("design-use").performClick()
        ui.runOnIdle {
            val options = requireNotNull(selected.get())
            assertEquals(ReportGrid.SIXTEEN, ReportDesignCatalog.grid(options))
            val display = options.displayOptions()
            assertEquals(ReportDensity.COMPACT, display.density)
            assertFalse(display.adaptive)
            assertTrue(display.shows(ReportPiece.CAPTION))
            assertEquals(ReportPiece.entries.toSet() - ReportPiece.CAPTION, display.hidden)
            assertEquals(options, AutoLaporSnapshot.decode(options.encode()))
        }
    }
}
