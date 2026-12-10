package com.fotolapor.poc.template

import com.fotolapor.poc.docx.ReportFieldType
import com.fotolapor.poc.docx.TemplateFieldDefinition
import com.fotolapor.poc.docx.TemplateFieldOption
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplateFormSchemaTest {
    @Test fun repeatableRowsRequireUniqueStableColumnDefinitions() {
        val type = requireNotNull(ReportFieldType.values().firstOrNull { it.name == "REPEATABLE_ROW" })
        val valid = TemplateFieldDefinition(
            "work-items",
            type,
            "Pekerjaan",
            options = listOf(
                TemplateFieldOption("item", "Item"),
                TemplateFieldOption("status", "Status"),
            ),
        )
        val layout = listOf(valid.fieldId)

        assertTrue(TemplateFormSchema.validate(listOf(valid), layout).isEmpty())
        assertEquals(
            setOf(TemplateSchemaIssueCode.INVALID_OPTIONS),
            TemplateFormSchema.validate(
                listOf(valid.copy(options = listOf(TemplateFieldOption("item", "Item")))),
                layout,
            ).map { it.code }.toSet(),
        )
    }

    @Test fun acceptsStableFieldIdentityWithRepeatedLayoutReferences() {
        val field = TemplateFieldDefinition(
            fieldId = "finding-status",
            type = ReportFieldType.SHORT_TEXT,
            label = "Kondisi Rak",
            required = true,
        )

        val issues = TemplateFormSchema.validate(
            fields = listOf(field),
            layoutFieldIds = listOf(field.fieldId, field.fieldId),
        )

        assertTrue(issues.isEmpty())
    }

    @Test fun rejectsDuplicateAndMalformedFieldIdsWithoutLosingReferenceDiagnostics() {
        val field = TemplateFieldDefinition(
            fieldId = "Bad ID",
            type = ReportFieldType.SHORT_TEXT,
            label = "Kondisi Rak",
        )

        val issues = TemplateFormSchema.validate(
            fields = listOf(field, field.copy(label = "Kondisi rak kedua")),
            layoutFieldIds = listOf("missing-field"),
        ).map { it.code }.toSet()

        assertEquals(
            setOf(
                TemplateSchemaIssueCode.INVALID_FIELD_ID,
                TemplateSchemaIssueCode.DUPLICATE_FIELD_ID,
                TemplateSchemaIssueCode.MISSING_FIELD_REFERENCE,
            ),
            issues,
        )
    }

    @Test fun requiresUniqueChoicesForChoiceAndChecklistFields() {
        val choice = TemplateFieldDefinition(
            fieldId = "condition",
            type = ReportFieldType.SINGLE_CHOICE,
            label = "Kondisi",
            options = listOf(
                TemplateFieldOption("good", "Baik"),
                TemplateFieldOption("good", "Layak"),
            ),
        )
        val checklist = TemplateFieldDefinition(
            fieldId = "checks",
            type = ReportFieldType.CHECKLIST,
            label = "Pemeriksaan",
        )

        val issues = TemplateFormSchema.validate(
            fields = listOf(choice, checklist),
            layoutFieldIds = listOf("condition", "checks"),
        ).map { it.code }.toSet()

        assertEquals(setOf(TemplateSchemaIssueCode.INVALID_OPTIONS), issues)
    }

    @Test fun doesNotAllowBlankOrUnrenderedFieldDefinitions() {
        val issues = TemplateFormSchema.validate(
            fields = listOf(
                TemplateFieldDefinition(
                    fieldId = "notes",
                    type = ReportFieldType.LONG_TEXT,
                    label = "  ",
                ),
            ),
            layoutFieldIds = emptyList(),
        ).map { it.code }.toSet()

        assertEquals(
            setOf(TemplateSchemaIssueCode.INVALID_LABEL, TemplateSchemaIssueCode.UNREFERENCED_FIELD),
            issues,
        )
    }
    @Test fun multipleChoiceRequiresValidUniqueOptions() {
        val type = ReportFieldType.values().firstOrNull { it.name == "MULTIPLE_CHOICE" }
        assertEquals("MULTIPLE_CHOICE", type?.name)
        val field = TemplateFieldDefinition(
            "finding-types",
            requireNotNull(type),
            "Jenis Temuan",
            options = listOf(
                TemplateFieldOption("safety", "Keamanan"),
                TemplateFieldOption("structure", "Kondisi struktur"),
            ),
        )
        assertTrue(TemplateFormSchema.validate(listOf(field), listOf(field.fieldId)).isEmpty())
        assertEquals(
            setOf(TemplateSchemaIssueCode.INVALID_OPTIONS),
            TemplateFormSchema.validate(
                listOf(field.copy(options = listOf(
                    TemplateFieldOption("same", "Keamanan"),
                    TemplateFieldOption("same", "Struktur"),
                ))),
                listOf(field.fieldId),
            ).map { it.code }.toSet(),
        )
    }
}
