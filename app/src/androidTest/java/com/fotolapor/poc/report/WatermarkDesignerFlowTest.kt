package com.fotolapor.poc.report

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.report.data.ReportPhotoWatermarkSettings
import com.fotolapor.poc.watermark.PhotoWatermarkStyle
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import com.fotolapor.poc.watermark.StampDesign
import java.io.File
import java.util.Locale
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Read the actual scene node, not fixed coordinates on the device screen. */
internal fun SemanticsNodeInteraction.renderedWatermarkScene(): Bitmap {
    assertIsDisplayed()
    val bitmap = captureToImage().asAndroidBitmap()
    val pixels = requireNotNull(bitmap.copy(Bitmap.Config.ARGB_8888, false))
    val colors = mutableSetOf<Int>()
    for (x in 2..18) for (y in 5..15) {
        colors += pixels.getPixel(pixels.width * x / 20, pixels.height * y / 20)
    }
    if (colors.size < 16) {
        pixels.recycle()
        error("Watermark preview node did not contain rendered photo pixels (colors=" + colors.size + ")")
    }
    return pixels
}

/** Synthetic data only. Exercise the actual bottom sheet, gallery, zoom and save callback. */
@RunWith(AndroidJUnit4::class)
class WatermarkDesignerFlowTest {
    @get:Rule val ui = createComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext
    private val designList = StampDesign.entries.filterNot { it == StampDesign.LEGACY }

    private fun ready(tag: String, unmerged: Boolean = false): SemanticsNodeInteraction {
        ui.waitUntil(20_000L) {
            ui.onAllNodesWithTag(tag, useUnmergedTree = unmerged).fetchSemanticsNodes().size == 1
        }
        return ui.onNodeWithTag(tag, useUnmergedTree = unmerged)
    }

    private fun tap(tag: String) {
        val node = ready(tag)
        if (runCatching { node.assertIsDisplayed() }.isFailure) node.performScrollTo()
        node.assertIsDisplayed().assertIsEnabled().performClick()
        ui.waitForIdle()
    }

    private fun capture(name: String, sceneId: String? = null) {
        if (InstrumentationRegistry.getArguments().getString("watermarkSamples") != "true") return
        check(Build.HARDWARE.contains("ranchu") || Build.HARDWARE.contains("goldfish") ||
            Build.MODEL.contains("sdk", ignoreCase = true)) { "Screenshots only on test AVD" }
        val folder = File(checkNotNull(app.getExternalFilesDir(null)), "watermark-ui")
            .apply { check(isDirectory || mkdirs()) }
        val image = if (sceneId == null) requireNotNull(instrumentation.uiAutomation.takeScreenshot())
            else ui.onNode(hasTestTag("stamp-scene-ready-$sceneId") and
                hasAnyAncestor(hasTestTag("camera-design-full")), useUnmergedTree = true).renderedWatermarkScene()
        try {
            File(folder, "$name.png").outputStream().use {
                assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally {
            image.recycle()
        }
    }

    @Test fun browseAllFullPreviewsApplyAndSaveWithoutReenablingEvidence() {
        val original = ReportPhotoWatermarkConfigV1(includeTime = true, style = PhotoWatermarkStyle.FIELD)
        val initial = ReportPhotoWatermarkSettings(original, false, false, false)
        var saved: ReportPhotoWatermarkSettings? = null
        val fixture = app.assets.open("watermark_scenes/day_tall.jpg").use { BitmapFactory.decodeStream(it) }
        val context = sampleStampContext()
        ui.setContent {
            MaterialTheme {
                ProfessionalWatermarkSheet(
                    initial, context, null, stampExampleTime(), false, false, false,
                    onGps = { fail("Preview must not request GPS") }, previewPhoto = fixture,
                    saving = false, error = null, onDismiss = { fail("Unexpected dismissal") },
                    onSave = { saved = it },
                )
            }
        }
        val sample = ready("camera-watermark-sample")
        ui.waitForIdle()
        ready("camera-evidence-stamp").assertIsOn()
        val top = sample.fetchSemanticsNode().boundsInRoot.top
        capture("01-designer")
        for (tab in listOf("appearance", "position", "logo", "content")) {
            tap("camera-designer-$tab")
            assertEquals("Preview jumped on $tab", top, sample.fetchSemanticsNode().boundsInRoot.top, 2f)
        }
        tap("camera-design-browse")
        val gallery = ready("camera-design-gallery")
        gallery.performScrollToIndex(designList.indexOf(StampDesign.FIELD))
        ready("camera-design-field").assertIsSelected()
        ready("stamp-scene-ready-field", true)
        capture("02-gallery")
        for (scene in stampScenes.keys) {
            tap("camera-design-scene-$scene")
            gallery.performScrollToIndex(0)
            ready("stamp-scene-ready-minimal", true)
            ui.waitForIdle()
            capture("03-$scene")
        }
        tap("camera-design-scene-day_wide")
        designList.forEachIndexed { index, design ->
            val id = design.name.lowercase(Locale.ROOT)
            gallery.performScrollToIndex(index)
            ready("stamp-scene-ready-$id", true)
            tap("camera-design-$id")
            ready("camera-design-full").assertIsDisplayed()
            ready("stamp-scene-ready-$id", true)
            if (index == 0) {
                capture("04-full", id)
                if (ui.onAllNodesWithTag("camera-design-zoom-in").fetchSemanticsNodes().isNotEmpty()) {
                    tap("camera-design-zoom-in")
                    ready("camera-design-zoom-reset").assertTextEquals("160%")
                    capture("05-zoom", id)
                    tap("camera-design-zoom-reset")
                    ready("camera-design-zoom-reset").assertTextEquals("100%")
                }
            }
            if (index != designList.lastIndex) tap("camera-design-close")
        }
        assertNull("Browsing committed the template", saved)
        tap("camera-design-apply")
        ready("camera-evidence-stamp").assertIsOn()
        tap("camera-evidence-stamp")
        ready("camera-evidence-stamp").assertIsOff()
        capture("06-disabled")
        tap("camera-design-browse")
        ready("camera-design-gallery").performScrollToIndex(designList.lastIndex)
        ready("camera-design-evidence").assertIsSelected()
        ready("camera-design-gallery").performScrollToIndex(designList.indexOf(StampDesign.CLOCK))
        tap("camera-design-clock")
        tap("camera-design-apply")
        ready("camera-evidence-stamp").assertIsOff()
        tap("camera-watermark-save")
        val result = requireNotNull(saved)
        assertFalse(result.config.style.showEvidenceStamp)
        assertEquals(StampDesign.CLOCK, result.config.style.design)
        assertNull(result.config.style.evidenceCode)
        assertNull(result.config.style.logoPngBase64)
        assertFalse(result.allowDeviceGps || result.watermarkGps)
    }
}
