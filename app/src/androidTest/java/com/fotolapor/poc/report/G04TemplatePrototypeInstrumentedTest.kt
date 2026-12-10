package com.fotolapor.poc.report

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.layout.LayoutPlanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertFalse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

@RunWith(AndroidJUnit4::class)
class G04TemplatePrototypeInstrumentedTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<DocxTemplatePreviewTestActivity>()
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun fourDesignsProduceOnePageAndTwentyPhotoEngineBackedPdfSamples() = runBlocking {
        val output = requireNotNull(context.getExternalFilesDir(null))
            .resolve("g04-template-prototype-run-${System.currentTimeMillis()}")
            .apply { mkdirs() }
        val results = withContext(Dispatchers.IO) {
            G04SampleArtifactGenerator.generate(context, output)
        }

        assertEquals(listOf("sales", "ac-service", "inspection", "construction-progress"),
            results.map { it.designId })
        results.forEach { result ->
            assertEquals("${result.designId} compact sample must be one page", 1, result.compact.pageCount)
            assertEquals("${result.designId} must contain exactly 20 distinct photo rows", 20,
                result.multipage.photoIds.size)
            assertEquals(20, result.multipage.drawnPhotoCount)
            assertTrue("${result.designId} must paginate", result.multipage.pageCount > 1)
            assertEquals(result.multipage.pageCount, result.multipage.renderedPageFiles.size)
            assertTrue(result.compact.pdfFile.isFile && result.compact.pdfFile.length() > 0L)
            assertTrue(result.multipage.pdfFile.isFile && result.multipage.pdfFile.length() > 0L)
            assertTrue(result.compact.footerPixelChecks.all { it })
            assertTrue(result.multipage.footerPixelChecks.all { it })
        }
        val fixtureFiles = File(output, "fixtures").listFiles { file -> file.extension == "png" }
            ?.sortedBy { it.name }.orEmpty()
        assertEquals(20, fixtureFiles.size)
        assertEquals(20, fixtureFiles.map(::sha256).toSet().size)
        assertEquals(8, File(output, "pdf").listFiles { file -> file.extension == "pdf" }?.size)
    }

    @Test
    fun acServiceSignoffDoesNotCreateATextOnlyTrailingPage() {
        val design = G04SampleCatalog.designs.single { it.id == "ac-service" }
        val plan = LayoutPlanner.create(
            G04SampleCatalog.document(design, design.title, compact = false, editorBlocks = null),
            G04SampleCatalog.photos(design, 20),
        )
        val lastSignoffPage = plan.pages.indexOfLast { page ->
            page.elements.filterIsInstance<LayoutElement.Text>().any { text ->
                text.text.contains("Teknisi:") ||
                    text.text.contains("Pelanggan:") ||
                    text.text.contains("___")
            }
        }
        val lastPhotoPage = plan.pages.indexOfLast { page ->
            page.elements.any { it is LayoutElement.Photo }
        }

        assertTrue("AC sample must include its sign-off", lastSignoffPage >= 0)
        assertTrue(
            "The last sign-off fragment on page ${lastSignoffPage + 1} must not trail photo evidence on page ${lastPhotoPage + 1}",
            lastSignoffPage < lastPhotoPage,
        )
        assertEquals(
            "Photo evidence should end the sample, not leave a text-only trailing page",
            plan.pages.lastIndex,
            lastPhotoPage,
        )
    }

    @Test
    fun constructionMultipageGridUsesLargerFramesThanCompactFourUpSample() {
        val design = G04SampleCatalog.designs.single { it.id == "construction-progress" }
        val compactWidths = G04SampleCatalog.compactPlan(design).pages
            .flatMap { page -> page.elements.filterIsInstance<LayoutElement.Photo>() }
            .map { it.bounds.right - it.bounds.left }
        val multipagePlan = LayoutPlanner.create(
            G04SampleCatalog.document(design, design.title, compact = false, editorBlocks = null),
            G04SampleCatalog.photos(design, 20),
        )
        val multipageWidths = multipagePlan.pages
            .flatMap { page -> page.elements.filterIsInstance<LayoutElement.Photo>() }
            .map { it.bounds.right - it.bounds.left }

        assertEquals(4, compactWidths.size)
        assertEquals(20, multipageWidths.size)
        assertTrue(
            "Multi-page photo frames (${multipageWidths.first()}pt) should be wider than the compact four-up frames (${compactWidths.first()}pt)",
            multipageWidths.min() > compactWidths.max(),
        )

        val renderedText = multipagePlan.pages
            .flatMap { page -> page.elements.filterIsInstance<LayoutElement.Text>() }
            .map { it.text }
        assertFalse(
            "The two-column section label should not leave a standalone wrapped DATA CONTOH line",
            renderedText.any { it.trim() == "CONTOH" },
        )
    }

    @Test
    fun selectedDesignCanBePreviewedEditedReorderedAndSavedLocally() {
        val sample = G04SampleCatalog.salesMultiPage()
        val marker = System.currentTimeMillis().toString()
        val editedTitle = "Kunjungan cabang Cempaka · $marker"
        val editedFollowUp = "Tindak lanjut: kirim katalog minggu ini · $marker."
        val external = requireNotNull(context.getExternalFilesDir(null))
        val screenshotDirectory = File(external, "g04-design-flow-${System.currentTimeMillis()}")
            .apply { mkdirs() }
        val savedFile = File(external, "g04-template-prototype-saved.txt")
        savedFile.delete()
        composeRule.setContent {
            MaterialTheme {
                G04TemplatePrototypeScreen(sample)
            }
        }

        val catalog = composeRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(catalog, File(screenshotDirectory, "design-catalog.png"))
        catalog.recycle()
        composeRule.onNodeWithTag("g04-design-sales").performScrollTo().performClick()
        composeRule.onNodeWithTag("g04-design-preview").performScrollTo().assertIsDisplayed()
        val samplePreview = composeRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(samplePreview, File(screenshotDirectory, "sample-preview.png"))
        samplePreview.recycle()
        composeRule.onNodeWithTag("g04-preview-edit").performScrollTo().performClick()
        composeRule.onNodeWithTag("g04-select-block-sales-title").performScrollTo().performClick()

        val page = composeRule.onNodeWithTag("g04-prototype-page").performScrollTo()
        val before = page.captureToImage().asAndroidBitmap()
        saveBitmap(before, File(screenshotDirectory, "before-edit.png"))
        composeRule.onNodeWithTag("g04-edit-property").performScrollTo()
            .performTextReplacement(editedTitle)
        val afterTitle = composeRule.onNodeWithTag("g04-prototype-page").performScrollTo()
            .captureToImage().asAndroidBitmap()
        saveBitmap(afterTitle, File(screenshotDirectory, "after-title-edit.png"))
        assertFalse("Editing the selected title block must change preview pixels", before.sameAs(afterTitle))
        assertTrue(sample.layoutPlan().pages.first().elements.filterIsInstance<LayoutElement.Text>()
            .any { it.text == editedTitle })

        composeRule.onNodeWithTag("g04-select-block-sales-follow-up").performScrollTo().performClick()
        composeRule.onNodeWithTag("g04-edit-property").performScrollTo()
            .performTextReplacement(editedFollowUp)
        composeRule.onNodeWithTag("g04-move-section-up").performScrollTo().performClick()
        val reordered = composeRule.onNodeWithTag("g04-prototype-page").performScrollTo()
            .captureToImage().asAndroidBitmap()
        saveBitmap(reordered, File(screenshotDirectory, "after-block-reorder.png"))
        val orderedIds = sample.reorderedBlockIds()
        assertEquals(listOf("sales-follow-up", "sales-title", "sales-photos"), orderedIds)
        val renderedText = sample.layoutPlan().pages.first().elements
            .filterIsInstance<LayoutElement.Text>().map { it.text }
        val renderedFlow = renderedText.joinToString(" ")
        assertTrue(
            "Wrapped follow-up must remain visible: rendered=$renderedText expected=$editedFollowUp",
            renderedFlow.contains(editedFollowUp),
        )
        val followUpIndex = renderedText.indexOfFirst { it.startsWith("Tindak lanjut:") }
        val bodyTitleIndex = renderedText.indexOf(editedTitle)
        assertTrue(
            "Body follow-up should precede the title block: rendered=$renderedText",
            followUpIndex >= 0 && bodyTitleIndex > followUpIndex,
        )
        composeRule.onNodeWithTag("g04-move-down-sales-follow-up").performScrollTo().performClick()
        assertEquals(
            listOf("sales-title", "sales-follow-up", "sales-photos"),
            sample.reorderedBlockIds(),
        )
        composeRule.onNodeWithTag("g04-move-section-up").performScrollTo().performClick()
        assertEquals(orderedIds, sample.reorderedBlockIds())
        val reorderedScreen = composeRule.onRoot().captureToImage().asAndroidBitmap()
        saveBitmap(reorderedScreen, File(screenshotDirectory, "after-block-reorder-screen.png"))
        reorderedScreen.recycle()


        composeRule.onNodeWithTag("g04-save-template").performScrollTo().performClick()
        composeRule.onNodeWithTag("g04-save-status").assertTextContains(savedFile.name, substring = true)
        assertTrue("Save must write a local prototype artifact", savedFile.isFile)
        val savedText = savedFile.readText()
        assertTrue(savedText.contains("title=$editedTitle"))
        assertTrue(savedText.contains(editedFollowUp))
        assertTrue(savedText.contains("blockOrder=sales-follow-up|sales-title|sales-photos"))
        before.recycle()
        afterTitle.recycle()
        reordered.recycle()
    }


    @Test
    fun boundedBlockEditAndMoveUpdateTheRenderedLayoutPlanImmediately() {
        val sample = G04SampleCatalog.salesMultiPage()
        composeRule.setContent {
            MaterialTheme {
                G04TemplatePrototypeScreen(sample = sample)
            }
        }

        composeRule.onNodeWithTag("g04-design-sales").performScrollTo().performClick()
        composeRule.onNodeWithTag("g04-preview-edit").performScrollTo().performClick()
        composeRule.onNodeWithTag("g04-select-block-sales-title").performScrollTo().performClick()
        composeRule.onNodeWithTag("g04-page-indicator").assertTextContains("1 /", substring = true)
        composeRule.onNodeWithTag("g04-preview-next").performScrollTo().performClick()
        composeRule.onNodeWithTag("g04-page-indicator").assertTextContains("2 /", substring = true)
        composeRule.onNodeWithTag("g04-preview-previous").performScrollTo().performClick()

        val pageNode = composeRule.onNodeWithTag("g04-prototype-page").performScrollTo()
        pageNode.assertIsDisplayed()
        val before = pageNode.captureToImage().asAndroidBitmap()
        val uiEvidence = File(requireNotNull(context.getExternalFilesDir(null)),
            "g04-template-prototype-ui-${System.currentTimeMillis()}").apply { mkdirs() }
        saveBitmap(before, File(uiEvidence, "live-edit-before.png"))

        composeRule.onNodeWithTag("g04-edit-property").performScrollTo()
            .performTextReplacement("Kunjungan cabang Cempaka")
        val updatedPageNode = composeRule.onNodeWithTag("g04-prototype-page").performScrollTo()
        val after = updatedPageNode.captureToImage().asAndroidBitmap()
        saveBitmap(after, File(uiEvidence, "live-edit-after.png"))
        assertFalse("Changing the title must change actual rendered page pixels", before.sameAs(after))
        assertTrue(sample.layoutPlan().pages.first().elements.filterIsInstance<LayoutElement.Text>()
            .any { it.text == "Kunjungan cabang Cempaka" })
        composeRule.onNodeWithTag("g04-move-section-up").performScrollTo().performClick()
        val reorderedPageNode = composeRule.onNodeWithTag("g04-prototype-page").performScrollTo()
        val reorderedPage = reorderedPageNode.captureToImage().asAndroidBitmap()
        saveBitmap(reorderedPage, File(uiEvidence, "live-edit-reordered.png"))
        assertFalse("Moving a block must change actual rendered page pixels", after.sameAs(reorderedPage))
        val reorderedIds = sample.reorderedBlockIds()
        assertEquals(listOf("sales-follow-up", "sales-title", "sales-photos"), reorderedIds)
        val reorderedTexts = sample.layoutPlan().pages.first().elements
            .filterIsInstance<LayoutElement.Text>().map { it.text }
        val followUpIndex = reorderedTexts.indexOfFirst { it.startsWith("Tindak lanjut:") }
        val titleIndex = reorderedTexts.indexOf("Kunjungan cabang Cempaka")
        assertTrue(
            "Moved block order $reorderedIds, rendered text order $reorderedTexts",
            followUpIndex >= 0 && titleIndex >= 0 && followUpIndex < titleIndex,
        )
        after.recycle()
        before.recycle()
        reorderedPage.recycle()
    }

    private fun saveBitmap(bitmap: Bitmap, file: File) {
        FileOutputStream(file).use { output ->
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
        }
    }

    private fun sha256(file: File): String =
        MessageDigest.getInstance("SHA-256").digest(file.readBytes())
            .joinToString("") { "%02x".format(it) }
}
