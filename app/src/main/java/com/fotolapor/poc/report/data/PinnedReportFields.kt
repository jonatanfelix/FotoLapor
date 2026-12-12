package com.fotolapor.poc.report.data

import com.fotolapor.poc.docx.TemplateFieldDefinition
import com.fotolapor.poc.report.BuiltInTemplates
import com.fotolapor.poc.report.ReportPreviewCompiler
import com.fotolapor.poc.template.StoredTemplateRevision
import com.fotolapor.poc.template.TemplateDocumentStore
import com.fotolapor.poc.template.TemplateStoreError
import com.fotolapor.poc.template.TemplateStoreException

internal data class PinnedReportFields(
    val fields: List<TemplateFieldDefinition>,
    val values: Map<String, String>,
    val customTemplate: StoredTemplateRevision?,
)

/** Form, preview and PDF checks must read the same revision, never the latest catalog entry. */
internal suspend fun ReportRepository.loadPinnedReportFields(
    report: ReportDraft,
    templateStore: TemplateDocumentStore?,
): PinnedReportFields {
    fun unavailable(): Nothing = throw TemplateStoreException(
        TemplateStoreError.REVISION_UNAVAILABLE,
        "Versi template laporan tidak tersedia. Periksa template lalu muat ulang.",
    )

    val customTemplate: StoredTemplateRevision?
    val fields: List<TemplateFieldDefinition>
    if (report.templateId.startsWith("builtin.")) {
        val pinned = BuiltInTemplates.resolve(
            report.templateId,
            report.templateContentRevision,
            report.templateDefinitionSha256,
        )?.takeIf { it.schemaVersion == report.templateSchemaVersion } ?: unavailable()
        customTemplate = null
        fields = ReportPreviewCompiler.builtInTemplateDocument(
            template = pinned,
            scalarValues = emptyMap(),
            sampleData = false,
        ).formFields
    } else {
        val stored = templateStore?.loadPinnedRevision(
            report.templateId,
            report.templateContentRevision,
            report.templateSchemaVersion,
            report.templateDefinitionSha256,
        )?.takeIf {
            it.metadata.id == report.templateId && it.metadata.name == report.templateName &&
                it.document.schemaVersion == report.templateSchemaVersion
        } ?: unavailable()
        customTemplate = stored
        fields = stored.document.formFields
    }

    // A draft can still have unanswered fields. Validate persisted rows against the pinned types
    // (including unknown field IDs); required-field validation remains part of saving the form.
    val values = reportFieldValues(report.id, fields)
    check(this.report(report.id)?.revision == report.revision) {
        "Data laporan berubah saat informasi tambahan dimuat. Muat ulang laporan."
    }
    return PinnedReportFields(fields, values, customTemplate)
}
