package com.fotolapor.poc.report

import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.docx.DocxImporter
import com.fotolapor.poc.docx.detectedDocxPlaceholders
import com.fotolapor.poc.docx.photoFlowPlaceholders
import com.fotolapor.poc.docx.TokenBlock
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DocxTemplateMappingScreenInstrumentedTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<DocxTemplatePreviewTestActivity>()
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun mapsPhotoFlowsAndRendersA20PhotoPaginatedCandidate() {
        val docxAssetName = InstrumentationRegistry.getArguments()
            .getString("docxAsset") ?: "FotoLapor-Contoh-Template.docx"
        val screenshotName = if (docxAssetName == "representative-word-authored-ac-maintenance.docx") {
            "story-2-3-word-saved-docx-mapping-preview.png"
        } else {
            "story-2-3-docx-mapping-preview.png"
        }
        val source = InstrumentationRegistry.getInstrumentation().context.assets
            .open(docxAssetName).use { it.readBytes() }
        val document = DocxImporter().import(source)
        val ready = DocxTemplateImportState.Ready(
            documentName = docxAssetName,
            document = document,
            detectedPlaceholders = detectedDocxPlaceholders(document),
        )
        val placeholders = document.photoFlowPlaceholders()
        assertTrue("The fixture must cover list, grid and before/after photo categories", placeholders.size >= 4)

        composeRule.setContent {
            val candidate = remember { mutableStateOf(ready) }
            MaterialTheme {
                DocxTemplateImportScreen(
                    state = candidate.value,
                    templateName = "Preview QA",
                    errorMessage = null,
                    saving = false,
                    limitReached = false,
                    onNameChange = {},
                    onPickDocx = {},
                    onCategoryChange = { index, categoryId ->
                        val drafts = candidate.value.photoFlowDrafts.toMutableList()
                        drafts[index] = drafts[index].copy(categoryId = categoryId)
                        candidate.value = candidate.value.copy(photoFlowDrafts = drafts)
                    },
                    onRepeatChange = { index, allowRepeat ->
                        val drafts = candidate.value.photoFlowDrafts.toMutableList()
                        drafts[index] = drafts[index].copy(allowRepeat = allowRepeat)
                        candidate.value = candidate.value.copy(photoFlowDrafts = drafts)
                    },
                    onSave = {},
                    onManageTemplates = {},
                    onDismissLimit = {},
                    onBack = {},
                )
            }
        }

        composeRule.onNodeWithTag("save-docx-template").performScrollTo().assertIsNotEnabled()
        placeholders.forEach { placeholder ->
            val category = placeholder.defaultCategoryId ?: "ALL"
            val draft = ready.photoFlowDrafts[placeholder.index]
            if (draft.categoryId != category) {
                composeRule.onNodeWithTag("docx-photo-flow-category-${placeholder.index}")
                    .performScrollTo()
                    .performClick()
                composeRule.onNodeWithTag("docx-photo-flow-option-${placeholder.index}-$category")
                    .performClick()
            }
        }
        val repeatedIndex = placeholders.first {
            it.token is TokenBlock.PhotoGrid
        }.index
        composeRule.onNodeWithTag("docx-photo-flow-repeat-$repeatedIndex")
            .performScrollTo()
            .performClick()

        try {
            composeRule.waitUntil(30_000L) {
                composeRule.onAllNodesWithTag("docx-candidate-preview-page-0")
                    .fetchSemanticsNodes().isNotEmpty()
            }
        } catch (failure: Throwable) {
            saveScreenshot("story-2-3-docx-mapping-preview-timeout.png")
            throw failure
        }
        composeRule.onNodeWithText("20 foto contoh", substring = true)
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Foto contoh yang berulang", substring = true)
            .performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("save-docx-template").performScrollTo().assertIsEnabled()
        composeRule.onNodeWithTag("docx-candidate-preview-page-0").performScrollTo().assertIsDisplayed()
        saveScreenshot(screenshotName)
    }

    private fun saveScreenshot(name: String) {
        composeRule.waitForIdle()
        val bitmapReference = AtomicReference<Bitmap?>()
        val result = AtomicInteger(PixelCopy.ERROR_UNKNOWN)
        val copied = CountDownLatch(1)
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val window = composeRule.activity.window
            val decor = window.decorView
            check(decor.width > 0 && decor.height > 0) { "Preview window has no drawable bounds." }
            val bitmap = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
            bitmapReference.set(bitmap)
            PixelCopy.request(
                window,
                bitmap,
                { copyResult ->
                    result.set(copyResult)
                    copied.countDown()
                },
                Handler(Looper.getMainLooper()),
            )
        }
        val screenshot = requireNotNull(bitmapReference.get())
        try {
            assertTrue("Timed out waiting for the preview window screenshot.", copied.await(10, TimeUnit.SECONDS))
            assertEquals(PixelCopy.SUCCESS, result.get())
            val contentInkPixels = (48 until screenshot.height - 96 step 2).sumOf { y ->
                (0 until screenshot.width step 2).count { x ->
                    val pixel = screenshot.getPixel(x, y)
                    android.graphics.Color.red(pixel) < 220 &&
                        android.graphics.Color.green(pixel) < 220 &&
                        android.graphics.Color.blue(pixel) < 220
                }
            }
            assertTrue(
                "The imported-template screen rendered a blank surface ($contentInkPixels content ink pixels).",
                contentInkPixels > 500,
            )
            val directory = File(requireNotNull(context.getExternalFilesDir("story-2-3")), "screenshots")
            assertTrue(directory.exists() || directory.mkdirs())
            val output = File(directory, name)
            FileOutputStream(output).use { stream ->
                assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, stream))
            }
            assertTrue(output.isFile && output.length() > 0L)
        } finally {
            screenshot.recycle()
        }
    }
}
