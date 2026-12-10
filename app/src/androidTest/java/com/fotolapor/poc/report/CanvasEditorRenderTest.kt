package com.fotolapor.poc.report

import android.graphics.Bitmap
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.click
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class CanvasEditorRenderTest {
    @get:Rule val composeRule = createAndroidComposeRule<CanvasEditorTestActivity>()

    @Test
    fun framesRenderAndMoveWithADrag() {
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithText("PROJECT BRIEF").fetchSemanticsNodes().isNotEmpty()
        }
        val before = position()
        assertTrue("Title must render with a real frame, readout was '$before'", before.startsWith("posisi: x=48"))
        capture("canvas-render-before.png")

        capture("canvas-before-nudge.png")
        repeat(4) { composeRule.onNodeWithTag("canvas-nudge-right").performClick() }
        capture("canvas-after-nudge.png")
        val afterNudge = position()
        assertTrue("Nudging must move the frame right: '$before' -> '$afterNudge'", afterNudge.contains("x=80"))

        capture("canvas-before-drag.png")
        // A real drag on the frame must move it further.
        composeRule.onNodeWithTag("canvas-element-title").performTouchInput {
            swipe(
                start = center,
                end = center + androidx.compose.ui.geometry.Offset(120f, 0f),
                durationMillis = 400,
            )
        }
        val afterDrag = position()
        capture("canvas-render-after.png")
        assertTrue("Drag must move the frame: '$afterNudge' -> '$afterDrag'", afterDrag != afterNudge)

        // Dragging the bottom-right handle must resize the same frame (real gesture, real readout).
        val beforeResize = position()
        composeRule.onNodeWithTag("canvas-element-title").performTouchInput {
            val corner = androidx.compose.ui.geometry.Offset(width - 8f, height - 8f)
            swipe(start = corner, end = corner + androidx.compose.ui.geometry.Offset(70f, 50f), durationMillis = 400)
        }
        val afterResize = position()
        capture("canvas-resize.png")
        assertTrue("Handle drag must resize the frame: '$beforeResize' -> '$afterResize'", afterResize != beforeResize)

        // The QC panel must open and report the page state.
        composeRule.onNodeWithTag("canvas-check").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("canvas-issues-close").fetchSemanticsNodes().isNotEmpty()
        }
        capture("canvas-qc-panel.png")
        composeRule.onNodeWithTag("canvas-issues-close").performClick()

        // Preview mode renders the same page with sample report content.
        composeRule.onNodeWithTag("canvas-preview-toggle").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("CONTOH ISI").fetchSemanticsNodes().isNotEmpty()
        }
        capture("canvas-preview-mode.png")
        composeRule.onNodeWithTag("canvas-preview-toggle").performClick()
        composeRule.waitForIdle()

        // The property dock can be collapsed so the whole page is visible (Canva-style).
        composeRule.onNodeWithTag("canvas-dock-toggle").performClick()
        composeRule.waitForIdle()
        capture("canvas-dock-collapsed.png")
        composeRule.onNodeWithTag("canvas-dock-toggle").performClick()
        composeRule.waitForIdle()

        // Selecting the photo frame exposes its category chips.
        composeRule.onNodeWithTag("canvas-element-photo").performTouchInput { click() }
        composeRule.waitForIdle()
        val afterTap = composeRule.onNodeWithTag("canvas-selection").fetchSemanticsNode()
            .config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)
            ?.joinToString(" ") { it.text }
            .orEmpty()
        assertTrue(
            "Chips must appear after tapping the photo; selection readout: '$afterTap'",
            composeRule.onAllNodesWithTag("canvas-photo-category-before").fetchSemanticsNodes().isNotEmpty(),
        )
        composeRule.onNodeWithTag("canvas-photo-category-before")
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        composeRule.waitUntil(5_000L) {
            composeRule.onNodeWithTag("canvas-photo-category-before").fetchSemanticsNode()
                .config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Selected) == true
        }
        dumpTree("canvas-tree.txt")
        // Scroll like a user until the category buttons are fully on screen, then capture.
        repeat(4) {
            val bounds = composeRule.onNodeWithTag("canvas-photo-category-before")
                .fetchSemanticsNode().boundsInRoot
            if (bounds.width > 0f && bounds.height > 0f) return@repeat
            composeRule.onNodeWithTag("canvas-selection").performTouchInput {
                swipe(start = center, end = center + androidx.compose.ui.geometry.Offset(0f, -220f), durationMillis = 250)
            }
            composeRule.waitForIdle()
        }
        val chipBounds = composeRule.onNodeWithTag("canvas-photo-category-before").fetchSemanticsNode().boundsInRoot
        assertTrue("category buttons must be laid out, was $chipBounds", chipBounds.width > 0f && chipBounds.height > 0f)
        capture("canvas-photo-category.png")
    }

    private fun position(): String {
        val node = composeRule.onNodeWithTag("canvas-position").fetchSemanticsNode()
        return node.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)
            ?.joinToString("") { it.text }
            .orEmpty()
    }

    private fun dumpTree(name: String) {
        composeRule.waitForIdle()
        val dir = File(
            requireNotNull(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null)),
            "canvas-ui",
        ).apply { mkdirs() }
        File(dir, name).writeText(composeRule.onAllNodes(androidx.compose.ui.test.isRoot())[0].printToString())
    }

    private fun capture(name: String) {
        composeRule.waitForIdle()
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return
        val dir = File(
            requireNotNull(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null)),
            "canvas-ui",
        ).apply { mkdirs() }
        File(dir, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }

    @Test
    fun layerUpReordersEqualZElementsForHitTesting() {
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithText("PROJECT BRIEF").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("canvas-element-chip").performTouchInput { click() }
        composeRule.waitForIdle()
        val chipSelection = composeRule.onNodeWithTag("canvas-selection").fetchSemanticsNode()
            .config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)
            ?.joinToString(" ") { it.text }
            .orEmpty()
        assertTrue("chip must be selected before layer-up, was '$chipSelection'", chipSelection.contains("chip"))
        composeRule.onNodeWithTag("canvas-layer-up").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("canvas-element-title").performTouchInput { click() }
        composeRule.waitForIdle()
        val titleSelection = composeRule.onNodeWithTag("canvas-selection").fetchSemanticsNode()
            .config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)
            ?.joinToString(" ") { it.text }
            .orEmpty()
        assertTrue("title must be selected before drag, was '$titleSelection'", titleSelection.contains("title"))
        val beforeDrag = position()
        composeRule.onNodeWithTag("canvas-element-title").performTouchInput {
            swipe(
                start = center,
                end = center + androidx.compose.ui.geometry.Offset(0f, 110f),
                durationMillis = 500,
            )
        }
        composeRule.waitForIdle()
        assertTrue(
            "drag must move title down: '$beforeDrag' -> '${position()}'",
            position() != beforeDrag,
        )
        composeRule.onNodeWithTag("canvas-element-chip").performTouchInput { click() }
        composeRule.waitForIdle()
        val selection = composeRule.onNodeWithTag("canvas-selection").fetchSemanticsNode()
            .config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)
            ?.joinToString(" ") { it.text }
            .orEmpty()
        assertTrue("raised chip must win the overlap tap, selection was '$selection'", selection.contains("chip"))
    }

    @Test
    fun previewModeDragDoesNotMutateElements() {
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithText("PROJECT BRIEF").fetchSemanticsNodes().isNotEmpty()
        }
        val before = position()
        composeRule.onNodeWithTag("canvas-preview-toggle").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("CONTOH ISI").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("canvas-element-title").performTouchInput {
            swipe(
                start = center,
                end = center + androidx.compose.ui.geometry.Offset(120f, 40f),
                durationMillis = 400,
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("canvas-preview-toggle").performClick()
        composeRule.waitForIdle()
        val after = position()
        assertTrue("preview drag must not mutate geometry: '$before' -> '$after'", before == after)
    }
}
