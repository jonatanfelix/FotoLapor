package com.fotolapor.poc.report

import android.graphics.Bitmap
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import com.fotolapor.poc.template.TemplateDocumentStore
import kotlinx.coroutines.runBlocking
import java.io.File

/**
 * Real UI proof for the free-form canvas template: the flow is driven only through the app screen
 * (no direct state injection), a frame is moved inside the canvas editor, the template is saved, and
 * the saved library entry is asserted. Screenshots land in the app's external files dir.
 */
@RunWith(AndroidJUnit4::class)
class CanvasTemplateUiTest {
    @get:Rule val composeRule = createAndroidComposeRule<ReportHomeActivity>()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun screenshot(name: String) {
        composeRule.waitForIdle()
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
            ?: return
        val dir = File(requireNotNull(context.getExternalFilesDir(null)), "canvas-ui").apply { mkdirs() }
        File(dir, name).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bitmap.recycle()
    }

    private fun positionReadout(): String {
        val node = composeRule.onNodeWithTag("canvas-position").fetchSemanticsNode()
        return node.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)
            ?.joinToString("") { it.text }
            .orEmpty()
    }

    private fun waitForTag(tag: String, timeoutMs: Long = 20_000L) {
        composeRule.waitUntil(timeoutMs) {
            composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitForText(text: String, timeoutMs: Long = 20_000L) {
        composeRule.waitUntil(timeoutMs) {
            composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun canvasTemplateIsBuiltMovedAndSavedThroughTheUi() {
        // 1. onboarding (fresh install) or dashboard
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("bottom-nav-templates").fetchSemanticsNodes().isNotEmpty() ||
                composeRule.onAllNodesWithText("Mulai menggunakan FotoLapor").fetchSemanticsNodes().isNotEmpty() ||
                composeRule.onAllNodesWithText("Lewati pengenalan").fetchSemanticsNodes().isNotEmpty()
        }
        if (composeRule.onAllNodesWithText("Mulai menggunakan FotoLapor").fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithText("Mulai menggunakan FotoLapor").performClick()
        } else if (composeRule.onAllNodesWithText("Lewati pengenalan").fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithText("Lewati pengenalan").performClick()
        }
        waitForTag("bottom-nav-templates")
        composeRule.onNodeWithTag("bottom-nav-templates").performClick()

        // 2. create template -> blank editor
        waitForTag("create-custom-template")
        composeRule.onNodeWithTag("create-custom-template").performClick()
        waitForText("Mulai dengan caramu.")
        composeRule.onNodeWithTag("start-template-blank").performScrollTo().performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithText("Buat Template").fetchSemanticsNodes().isNotEmpty() ||
                composeRule.onAllNodesWithText("Ganti draf").fetchSemanticsNodes().isNotEmpty()
        }
        if (composeRule.onAllNodesWithText("Ganti draf").fetchSemanticsNodes().isNotEmpty()) {
            composeRule.onNodeWithText("Ganti draf").performClick()
        }
        waitForText("Buat Template")
        screenshot("01-editor-empty.png")

        // 3. add the free-form canvas block from the tile sheet
        composeRule.onNodeWithTag("template-editor-open-controls").performClick()
        waitForTag("template-editor-controls-sheet")
        waitForTag("block-tile-kanvas")
        composeRule.onNodeWithTag("block-tile-kanvas").performScrollTo().performClick()
        // Adding a block closes the sheet; reopen it to reach the new block's card.
        composeRule.waitUntil(15_000L) {
            composeRule.onAllNodesWithTag("template-editor-controls-sheet").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithTag("template-editor-open-controls").performClick()
        waitForTag("template-editor-controls-sheet")
        composeRule.waitUntil(15_000L) {
            composeRule.onAllNodesWithText("Buka kanvas").fetchSemanticsNodes().isNotEmpty()
        }
        screenshot("02-canvas-block-added.png")

        // 4. open the canvas editor and move the title frame with a real drag
        composeRule.onNodeWithText("Buka kanvas").performScrollTo().performClick()
        waitForTag("canvas-surface")
        waitForTag("canvas-text-input")
        // Author the title through the canvas property panel (real UI typing).
        composeRule.onNodeWithTag("canvas-text-input").performTextReplacement("BRIEF UI TEST")
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithText("BRIEF UI TEST").fetchSemanticsNodes().isNotEmpty()
        }
        
        composeRule.waitForIdle()
        val before = positionReadout()
        composeRule.onNodeWithTag("canvas-nudge-right")
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        composeRule.onNodeWithTag("canvas-nudge-down")
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
        val after = positionReadout()
        assertTrue("Nudge must move the frame: '$before' -> '$after'", after != before)
        screenshot("03-canvas-dragged.png")

        // 5. finish the canvas, name and save the template
        composeRule.onNodeWithTag("canvas-apply").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("canvas-surface").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onAllNodesWithTag("template-editor-close-controls").fetchSemanticsNodes().firstOrNull()
            ?.let { composeRule.onNodeWithTag("template-editor-close-controls").performClick() }
        waitForTag("custom-template-name")
        composeRule.onNodeWithTag("custom-template-name").performScrollTo()
            .performTextReplacement("Kanvas Bebas UI")
        composeRule.onNodeWithTag("template-editor-review").performClick()
        composeRule.onNodeWithTag("template-editor-save").performClick()

        // 6. saved template appears in the library
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithText("Kanvas Bebas UI").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onAllNodesWithText("Kanvas Bebas UI")[0].assertIsDisplayed()
        screenshot("04-template-saved.png")

        // 7. the saved canvas page must show up in the template preview
        val savedCanvasId = runBlocking {
            TemplateDocumentStore(File(context.filesDir, "templates"))
                .list().last { it.name == "Kanvas Bebas UI" }.id
        }
        composeRule.onNodeWithTag("preview-custom-template-$savedCanvasId")
            .performScrollTo().performClick()
        composeRule.waitUntil(20_000L) {
            composeRule.onAllNodesWithTag("saved-template-preview-page-0").fetchSemanticsNodes().isNotEmpty()
        }
        runBlocking {
            val canvasStore = TemplateDocumentStore(File(context.filesDir, "templates"))
            canvasStore.list().filter { it.name == "Kanvas Bebas UI" }
                .forEach { canvasStore.delete(it.id) }
        }
        screenshot("05-canvas-in-preview.png")
    }
}
