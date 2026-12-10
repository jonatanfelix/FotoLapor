package com.fotolapor.poc.template

import com.fotolapor.poc.docx.ReportFieldType
import com.fotolapor.poc.docx.TemplateFieldDefinition

internal enum class TemplateSchemaIssueCode {
    INVALID_FIELD_ID,
    DUPLICATE_FIELD_ID,
    INVALID_LABEL,
    INVALID_OPTIONS,
    MISSING_FIELD_REFERENCE,
    UNREFERENCED_FIELD,
}

internal data class TemplateSchemaIssue(
    val code: TemplateSchemaIssueCode,
    val fieldId: String? = null,
)

/** Validates the single field definition set and its presentation references. */
internal object TemplateFormSchema {
    fun validate(
        fields: List<TemplateFieldDefinition>,
        layoutFieldIds: List<String>,
    ): List<TemplateSchemaIssue> {
        val issues = mutableListOf<TemplateSchemaIssue>()
        fields.map { it.fieldId }.groupingBy { it }.eachCount().filterValues { it > 1 }.keys.forEach { duplicate ->
            issues += TemplateSchemaIssue(TemplateSchemaIssueCode.DUPLICATE_FIELD_ID, duplicate)
        }
        fields.filterNot { FIELD_ID_PATTERN.matches(it.fieldId) }.forEach { invalid ->
            issues += TemplateSchemaIssue(TemplateSchemaIssueCode.INVALID_FIELD_ID, invalid.fieldId)
        }
        fields.forEach { field ->
            if (field.label.isBlank() || field.label != field.label.trim() ||
                field.label.length > MAX_LABEL_CHARACTERS || field.label.any(Char::isISOControl)
            ) {
                issues += TemplateSchemaIssue(TemplateSchemaIssueCode.INVALID_LABEL, field.fieldId)
            }
            val choiceType = field.type == ReportFieldType.SINGLE_CHOICE ||
                field.type == ReportFieldType.CHECKLIST ||
                field.type == ReportFieldType.MULTIPLE_CHOICE
            val rowType = field.type == ReportFieldType.REPEATABLE_ROW
            val optionIds = field.options.map { it.id }
            val validOptions = field.options.all { option ->
                OPTION_ID_PATTERN.matches(option.id) && option.label.isNotBlank() &&
                    option.label == option.label.trim() && option.label.length <= MAX_LABEL_CHARACTERS &&
                    option.label.none(Char::isISOControl)
            }
            val invalidOptions = when {
                rowType -> field.options.size !in 2..MAX_REPEATABLE_COLUMNS ||
                    optionIds.toSet().size != optionIds.size || !validOptions
                choiceType -> field.options.isEmpty() ||
                    optionIds.any { !OPTION_ID_PATTERN.matches(it) } ||
                    optionIds.toSet().size != optionIds.size || !validOptions
                else -> field.options.isNotEmpty()
            }
            if (invalidOptions) {
                issues += TemplateSchemaIssue(TemplateSchemaIssueCode.INVALID_OPTIONS, field.fieldId)
            }
        }
        val declared = fields.filter { FIELD_ID_PATTERN.matches(it.fieldId) }.map { it.fieldId }.toSet()
        layoutFieldIds.filterNot { it in declared }.distinct().forEach { missing ->
            issues += TemplateSchemaIssue(TemplateSchemaIssueCode.MISSING_FIELD_REFERENCE, missing)
        }
        val referenced = layoutFieldIds.toSet()
        fields.filter { FIELD_ID_PATTERN.matches(it.fieldId) && it.fieldId !in referenced }
            .forEach { field ->
                issues += TemplateSchemaIssue(TemplateSchemaIssueCode.UNREFERENCED_FIELD, field.fieldId)
            }
        return issues
    }

    private val FIELD_ID_PATTERN = Regex("[a-z0-9][a-z0-9._-]{0,63}")
    private val OPTION_ID_PATTERN = Regex("[a-z0-9][a-z0-9._-]{0,63}")
    private const val MAX_LABEL_CHARACTERS = 80
    private const val MAX_REPEATABLE_COLUMNS = 8
}
