package com.fotolapor.poc.report

import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.docx.CanvasElement
import com.fotolapor.poc.docx.CanvasElementKind
import com.fotolapor.poc.docx.CanvasTypography
import com.fotolapor.poc.docx.TemplateFieldOption
import com.fotolapor.poc.docx.TemplateImage
import com.fotolapor.poc.layout.DocumentPalette
import com.fotolapor.poc.template.CustomTemplateBlock
import com.fotolapor.poc.template.CustomTemplateBlockKind
import com.fotolapor.poc.template.CustomTemplatePageOrientation
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File
import java.util.UUID

class TemplateDraftFileTest {
    @Test fun reopensCatalogDraftWithEditableTablesFieldsAndAdaptiveHero() {
        val directory = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, UUID.randomUUID().toString())
        try {
            val template = BuiltInTemplates.all.single { it.id == "builtin.inspection" }
            val duplicate = duplicateCatalogTemplate(template)
            val original = duplicate.source
            val draft = CustomTemplateEditorDraft(
                name = "Salinan inspeksi",
                blocks = duplicate.editor.blocks,
                orientation = duplicate.editor.orientation,
                logo = duplicate.editor.logo,
                originalDocument = original,
            )
            TemplateDraftFile(directory).write(draft)
            val restored = requireNotNull(TemplateDraftFile(directory).read())
            val compiled = com.fotolapor.poc.template.CustomTemplateDocumentFactory.create(
                restored.blocks, orientation = restored.orientation, originalDocument = restored.originalDocument,
            )
            assertEquals(draft.blocks, restored.blocks)
            assertEquals(original.bodyBlocks, compiled.bodyBlocks)
            assertEquals(original.formFields, compiled.formFields)
            assertEquals(original.scalarTokens, compiled.scalarTokens)
            assertEquals(original.omitEmptyBuiltInSections, compiled.omitEmptyBuiltInSections)
            assertEquals(original.photoCompositionV2, compiled.photoCompositionV2)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun reopensIncompleteDraftWithStylesLogoAndRevisionIdentity() {
        val directory = File(InstrumentationRegistry.getInstrumentation().targetContext.cacheDir, UUID.randomUUID().toString())
        try {
            val draft = CustomTemplateEditorDraft(
                name = "",
                blocks = listOf(
                    CustomTemplateBlock("field", CustomTemplateBlockKind.CUSTOM_FIELD, fieldId = "field",
                        fieldOptions = listOf(TemplateFieldOption("item", ""))),
                    CustomTemplateBlock("checks", CustomTemplateBlockKind.CUSTOM_FIELD, fieldId = "checks",
                        fieldType = com.fotolapor.poc.docx.ReportFieldType.CHECKLIST,
                        fieldOptions = listOf(TemplateFieldOption("door-lock", "Kunci pintu")),
                        checklistResponseMode = com.fotolapor.poc.docx.ChecklistResponseMode.YES_NO),
                    CustomTemplateBlock("canvas", CustomTemplateBlockKind.CANVAS, canvasElements = listOf(
                        CanvasElement("heading", CanvasElementKind.TEXT, 48f, 70f, 300f, 70f,
                            text = "Progress", typography = CanvasTypography(fontSizePt = 36f, bold = true)),
                    )),
                ),
                orientation = CustomTemplatePageOrientation.LANDSCAPE,
                logo = TemplateImage("logo.png", byteArrayOf(1, 2, 3)),
                templateId = "test-template", expectedContentRevision = 3,
                documentPalette = DocumentPalette.OCEAN,
            )
            TemplateDraftFile(directory).write(draft)
            val reopened = requireNotNull(TemplateDraftFile(directory).read())
            assertEquals(draft.copy(logo = null), reopened.copy(logo = null))
            assertArrayEquals(draft.logo!!.bytes, reopened.logo!!.bytes)
            TemplateDraftFile(directory).write(null)
            assertNull(TemplateDraftFile(directory).read())
        } finally {
            directory.deleteRecursively()
        }
    }
}
