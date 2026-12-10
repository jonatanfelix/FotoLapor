package com.fotolapor.poc.report

import com.fotolapor.poc.docx.TemplateBodyBlock
import com.fotolapor.poc.docx.TemplateDocument
import com.fotolapor.poc.docx.TokenBlock
import com.fotolapor.poc.template.CustomTemplateDocumentFactory
import com.fotolapor.poc.template.CustomTemplateEditorDefinition

internal data class CatalogTemplateDuplicate(
    val source: TemplateDocument,
    val editor: CustomTemplateEditorDefinition,
)

/** Starts from the live report layout, not display headings or catalog-only example rows. */
internal fun duplicateCatalogTemplate(template: BuiltInTemplate): CatalogTemplateDuplicate {
    val canonical = ReportPreviewCompiler.builtInTemplateDocument(
        template = template,
        scalarValues = emptyMap(),
        sampleData = false,
    )
    val source = canonical.copy(
        headerText = canonical.headerBlocks.map { token ->
            when (token) {
                is TokenBlock.Text -> token.value
                is TokenBlock.Scalar -> "{{${token.name}}}"
                else -> error("Unsupported catalog header token: $token")
            }
        },
        blocks = buildList {
            for (block in canonical.bodyBlocks) {
                when (block) {
                    is TemplateBodyBlock.Paragraph -> addAll(block.blocks)
                    is TemplateBodyBlock.Table -> block.rows.forEach { row ->
                        row.forEach { cell -> cell.paragraphs.forEach { addAll(it) } }
                    }
                    is TemplateBodyBlock.Canvas, is TemplateBodyBlock.HeroGallery -> Unit
                }
            }
        },
    )
    return CatalogTemplateDuplicate(source, CustomTemplateDocumentFactory.editDefinition(source))
}
