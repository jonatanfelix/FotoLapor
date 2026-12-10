package com.fotolapor.poc.report

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.docx.ReportFieldType
import com.fotolapor.poc.docx.TemplateDocument
import com.fotolapor.poc.docx.TemplateFieldDefinition
import com.fotolapor.poc.docx.TemplateImage
import com.fotolapor.poc.template.CustomTemplateBlock
import com.fotolapor.poc.template.CustomTemplateBlockKind
import com.fotolapor.poc.template.CustomTemplatePageOrientation
import com.fotolapor.poc.report.data.ReportFieldValueCodec
import com.fotolapor.poc.report.data.hasPerItemResponses

@Composable
internal fun TemplateTryFillScreen(
    document: TemplateDocument,
    blocks: List<CustomTemplateBlock>,
    logo: TemplateImage?,
    orientation: CustomTemplatePageOrientation,
    photosPerPage: Int?,
    onBack: () -> Unit,
) {
    var values by remember(document.formFields) {
        mutableStateOf(document.formFields.associate { it.fieldId to sampleValue(it) })
    }
    var validateValues by rememberSaveable { mutableStateOf(false) }
    var sampleComparisonMissing by rememberSaveable { mutableStateOf(false) }
    val hasComparison = blocks.any { it.kind == CustomTemplateBlockKind.PHOTO_PAIR }
    val comparisonError = if (sampleComparisonMissing &&
        blocks.any { it.kind == CustomTemplateBlockKind.PHOTO_PAIR && it.pairRequired }
    ) "Foto Sesudah wajib diisi sebelum laporan dapat diekspor." else null
    val validationErrors = TemplateTryFillValidation.errors(document.formFields, values)

    Column(
        modifier = Modifier.fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(
                onClick = onBack,
                modifier = Modifier.heightIn(min = 48.dp).testTag("template-sandbox-back"),
            ) { Text("‹ Kembali") }
            Text(
                "Coba isi template",
                modifier = Modifier.weight(1f).padding(start = 12.dp),
                style = MaterialTheme.typography.titleLarge,
            )
        }
        Text(
            "DATA CONTOH — tidak disimpan",
            modifier = Modifier.testTag("template-sandbox-sample-label"),
            color = MaterialTheme.colorScheme.primary,
            style = MaterialTheme.typography.labelLarge,
        )
        Text(
            "Isi contoh untuk melihat bagaimana informasi masuk ke dokumen. Tidak ada laporan, foto, atau template yang dibuat dari layar ini.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "Mode isi laporan · nilai di sini hanya contoh dan tidak disimpan ke template mana pun.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )

        if (document.formFields.isEmpty()) {
            Text("Belum ada kolom isian. Tambahkan kolom data di editor untuk mencoba formulir.")
        } else {
            document.formFields.forEach { field ->
                SandboxField(
                    field = field,
                    value = values[field.fieldId].orEmpty(),
                    validationError = if (validateValues) validationErrors[field.fieldId] else null,
                    onValueChange = { next -> values = values + (field.fieldId to next) },
                )
            }
        }
        if (hasComparison) {
            Text("Foto perbandingan contoh", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !sampleComparisonMissing,
                    onClick = { sampleComparisonMissing = false },
                    label = { Text("Kedua sisi terisi") },
                    modifier = Modifier.testTag("template-sandbox-comparison-complete"),
                )
                FilterChip(
                    selected = sampleComparisonMissing,
                    onClick = { sampleComparisonMissing = true },
                    label = { Text("Tanpa foto Sesudah") },
                    modifier = Modifier.testTag("template-sandbox-comparison-missing"),
                )
            }
        }
        Button(
            onClick = { validateValues = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .testTag("template-sandbox-check-required"),
        ) { Text("Periksa isian contoh") }
        if (validateValues) {
            val errors = if (comparisonError == null) validationErrors.values
            else validationErrors.values + comparisonError
            Text(
                if (errors.isEmpty()) "Isian contoh valid."
                else "Periksa: ${errors.joinToString(" ")}",
                color = if (errors.isEmpty()) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("template-sandbox-validation"),
            )
        }
        Text("Preview dokumen", style = MaterialTheme.typography.titleMedium)
        Column(Modifier.fillMaxWidth().testTag("template-sandbox-preview")) {
            CustomTemplateDraftPreview(
                blocks = blocks,
                logo = logo,
                orientation = orientation,
                photosPerPage = photosPerPage,
                reportFieldValues = values,
                previewTagPrefix = "template-sandbox",
                sampleComparisonMissing = sampleComparisonMissing,
                documentPalette = document.documentPalette,
            )
        }
    }
}

@Composable
private fun SandboxField(
    field: TemplateFieldDefinition,
    value: String,
    validationError: String?,
    onValueChange: (String) -> Unit,
) {
    val label = if (field.required) "${field.label} *" else field.label
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        when (field.type) {
            ReportFieldType.SHORT_TEXT,
            ReportFieldType.LONG_TEXT,
            ReportFieldType.NUMBER,
            ReportFieldType.DATE,
            -> OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                label = { Text(label) },
                singleLine = field.type != ReportFieldType.LONG_TEXT,
                minLines = if (field.type == ReportFieldType.LONG_TEXT) 3 else 1,
                modifier = Modifier.fillMaxWidth().testTag("template-sandbox-field-${field.fieldId}"),
            )
            ReportFieldType.SINGLE_CHOICE -> Column {
                Text(label, style = MaterialTheme.typography.labelLarge)
                field.options.forEach { option ->
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .clickable { onValueChange(option.id) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(
                            selected = value == option.id,
                            onClick = { onValueChange(option.id) },
                        )
                        Text(option.label)
                    }
                }
            }
            ReportFieldType.CHECKLIST, ReportFieldType.MULTIPLE_CHOICE -> if (field.hasPerItemResponses) {
                ChecklistResponseEditor(
                    field, label, value, true, "template-sandbox-field-${field.fieldId}", onValueChange,
                )
            } else Column {
                Text(label, style = MaterialTheme.typography.labelLarge)
                val selected = value.split(',').filter(String::isNotBlank).toSet()
                field.options.forEach { option ->
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .clickable {
                                val next = if (option.id in selected) selected - option.id else selected + option.id
                                onValueChange(next.sorted().joinToString(","))
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(
                            checked = option.id in selected,
                            onCheckedChange = { checked ->
                                val next = if (checked) selected + option.id else selected - option.id
                                onValueChange(next.sorted().joinToString(","))
                            },
                        )
                        Text(option.label)
                    }
                }
            }
            ReportFieldType.REPEATABLE_ROW -> RepeatableRowsFieldEditor(
                field = field,
                value = value,
                enabled = true,
                tagPrefix = "template-sandbox-field-${field.fieldId}",
                onValueChange = onValueChange,
            )
            ReportFieldType.BOOLEAN -> Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, modifier = Modifier.weight(1f))
                Switch(checked = value == "true", onCheckedChange = { onValueChange(it.toString()) })
            }
        }
        validationError?.let { error ->
            Text(
                error,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.testTag("template-sandbox-field-error-${field.fieldId}"),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

private fun sampleValue(field: TemplateFieldDefinition): String = when (field.type) {
    ReportFieldType.SHORT_TEXT -> "Contoh ${field.label}"
    ReportFieldType.LONG_TEXT -> "Catatan contoh untuk ${field.label.lowercase()}"
    ReportFieldType.NUMBER -> "12"
    ReportFieldType.DATE -> "2026-10-29"
    ReportFieldType.CHECKLIST -> ReportFieldValueCodec.sampleChecklistValue(field)
    ReportFieldType.SINGLE_CHOICE, ReportFieldType.MULTIPLE_CHOICE ->
        field.options.firstOrNull()?.id.orEmpty()
    ReportFieldType.REPEATABLE_ROW -> ReportFieldValueCodec.encodeRepeatableRowsDraft(
        field,
        field.sampleTableRows(),
    )
    ReportFieldType.BOOLEAN -> "true"
}

internal fun TemplateFieldDefinition.sampleTableRow(): List<String> = options.map { column ->
    when (table?.columnTypes?.get(column.id)) {
        com.fotolapor.poc.docx.TableColumnType.NUMBER -> "12"
        com.fotolapor.poc.docx.TableColumnType.DATE -> "2026-10-29"
        com.fotolapor.poc.docx.TableColumnType.BOOLEAN -> "Ya"
        else -> "Contoh ${column.label}"
    }
}

internal fun TemplateFieldDefinition.sampleTableRows(): List<List<String>> =
    table?.sampleRows?.map { row -> options.map { row[it.id].orEmpty() } }
        ?: listOf(sampleTableRow())
