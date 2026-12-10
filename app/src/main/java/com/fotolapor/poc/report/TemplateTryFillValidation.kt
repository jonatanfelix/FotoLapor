package com.fotolapor.poc.report

import com.fotolapor.poc.docx.TemplateFieldDefinition
import com.fotolapor.poc.report.data.ReportFieldValueCodec

internal object TemplateTryFillValidation {
    fun errors(
        fields: List<TemplateFieldDefinition>,
        values: Map<String, String>,
    ): Map<String, String> = buildMap {
        fields.forEach { field ->
            val error = runCatching {
                ReportFieldValueCodec.encode(field, values[field.fieldId].orEmpty())
            }.exceptionOrNull()?.message
            if (error != null) put(field.fieldId, error)
        }
    }
}
