package com.fotolapor.poc.report

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.docx.TemplateImage
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class QuickTemplateBuilderLogoInstrumentedTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<DocxTemplatePreviewTestActivity>()

    @Test
    fun quickBuilderLogoAndCompanyInfoAppearInPreviewAndStayInSavedDraft() {
        val bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(0, 120, 82))
        }
        val logoBytes = java.io.ByteArrayOutputStream().use { output ->
            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
            bitmap.recycle()
            output.toByteArray()
        }
        val logo = TemplateImage("word/media/logo.png", logoBytes)
        var savedDraft: com.fotolapor.poc.template.QuickTemplateDraft? = null

        composeRule.setContent {
            TemplateWorkspaceTheme {
                QuickTemplateBuilderScreen(
                    templateCount = 0,
                    isSaving = false,
                    limitReached = false,
                    errorMessage = null,
                    logo = logo,
                    onChooseLogo = {},
                    onRemoveLogo = {},
                    onSave = { _, draft -> savedDraft = draft },
                    onOpenAdvanced = { _, _ -> },
                    onBack = {},
                )
            }
        }

        composeRule.onNodeWithTag("quick-builder-logo-status")
            .assertTextEquals("Logo tersimpan di template lokal (107 byte).")
        composeRule.onNodeWithTag("quick-builder-company-info")
            .performTextInput("CV FotoLapor Contoh · +62 800 1234")
        assertEquals(
            "CV FotoLapor Contoh · +62 800 1234",
            composeRule.onNodeWithTag("quick-builder-company-info").fetchSemanticsNode().config[
                androidx.compose.ui.semantics.SemanticsProperties.EditableText
            ].text,
        )
        repeat(3) { composeRule.onNodeWithTag("quick-builder-next").performClick() }
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("quick-builder-preview-page-0")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("quick-builder-save").performClick()
        composeRule.runOnIdle {
            assertTrue(savedDraft?.logo?.bytes?.contentEquals(logoBytes) == true)
            assertEquals("CV FotoLapor Contoh · +62 800 1234", savedDraft?.companyInfo)
        }
        val previewNode = composeRule.onNodeWithTag("quick-builder-preview-page-0")
        val previewDescription = previewNode.fetchSemanticsNode().config[
            androidx.compose.ui.semantics.SemanticsProperties.ContentDescription
        ].joinToString(" ")
        assertTrue(previewDescription.contains("Footer Generated with FotoLapor"))

        val preview = previewNode.captureToImage().asAndroidBitmap()
        val outputRoot = InstrumentationRegistry.getArguments()
            .getString("additionalTestOutputDir")
            ?.let(::File)
            ?: requireNotNull(composeRule.activity.getExternalFilesDir("test-evidence"))
        val evidenceDirectory = File(outputRoot, "v3/quick-builder-logo")
        check(evidenceDirectory.mkdirs() || evidenceDirectory.isDirectory)
        FileOutputStream(File(evidenceDirectory, "quick-builder-identity-preview.png")).use { output ->
            assertTrue(preview.compress(Bitmap.CompressFormat.PNG, 100, output))
        }
        preview.recycle()
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
    }
}
