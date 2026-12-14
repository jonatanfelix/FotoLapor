package com.fotolapor.poc.report

import org.junit.Assert.assertEquals
import org.junit.Test

class DocumentViewportTest {
    @Test fun fitShowsWholeSheetAndPanDoesNotLoseThePage() {
        val fit = DocumentViewport()
        assertEquals(fit, fit.change(300f, 500f, 0.7f, 1f, panX = 200f))
        val max = fit.change(300f, 500f, 0.75f, 10f, panX = 900f, panY = -900f)
        assertEquals(DocumentViewport(4f, 450f, -550f), max)
        assertEquals(fit, max.change(300f, 500f, 0.75f, 0.1f))
    }

    @Test fun pinchAtPointPreservesAnchorAndCentersShortAxis() {
        val zoom = DocumentViewport().change(400f, 500f, factor = 2f, focusX = 90f, focusY = 60f, aspect = 2f)
        assertEquals(DocumentViewport(2f, -90f, 0f), zoom)
        assertEquals(DocumentViewport(2f, -40f, 0f), zoom.change(400f, 500f, 2f, 1f, panX = 50f))
    }

    @Test fun portraitLetterboxingAndResizingKeepScaleButResetNewlyExposedAxes() {
        val zoom = DocumentViewport().change(400f, 400f, 0.5f, 2f, focusX = 40f, focusY = 50f)
        assertEquals(DocumentViewport(2f, 0f, -50f), zoom)
        assertEquals(DocumentViewport(2f, 0f, 0f), zoom.change(100f, 500f, 0.5f, 1f))
        assertEquals(zoom, zoom.change(400f, 400f, 0.5f, Float.NaN))
    }
}
