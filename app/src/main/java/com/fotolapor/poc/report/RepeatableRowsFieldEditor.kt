package com.fotolapor.poc.report

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.docx.TemplateFieldDefinition
import com.fotolapor.poc.report.data.ReportFieldValueCodec

@Composable
internal fun RepeatableRowsFieldEditor(
    field: TemplateFieldDefinition,
    value: String,
    enabled: Boolean,
    tagPrefix: String,
    onValueChange: (String) -> Unit,
) {
    val parsedRows = remember(field, value) {
        runCatching { ReportFieldValueCodec.parseRepeatableRows(field, value.ifBlank { "[]" }) }
    }
    val allowAddRows = field.table?.allowReportAddRows != false
    val storedRows = parsedRows.getOrDefault(emptyList())
    // A fixed table must still be fillable without copying template sample data into the report.
    val rows = if (!allowAddRows && storedRows.isEmpty() && field.options.size in 2..8) {
        listOf(List(field.options.size) { "" })
    } else storedRows

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(if (field.required) "${field.label} *" else field.label, style = MaterialTheme.typography.titleSmall)
        parsedRows.exceptionOrNull()?.let { error ->
            Text(
                error.message ?: "Isi tabel tidak valid.",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
        rows.forEachIndexed { rowIndex, row ->
            Card(
                modifier = Modifier.fillMaxWidth().testTag("$tagPrefix-row-$rowIndex"),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Row(modifier = Modifier.fillMaxWidth()) {
                        Text("Baris ${rowIndex + 1}", modifier = Modifier.weight(1f))
                        if (rowIndex in storedRows.indices) TextButton(
                            enabled = enabled,
                            onClick = {
                                val next = rows.filterIndexed { index, _ -> index != rowIndex }
                                onValueChange(ReportFieldValueCodec.encodeRepeatableRowsDraft(field, next))
                            },
                            modifier = Modifier.heightIn(min = 48.dp)
                                .testTag("$tagPrefix-remove-row-$rowIndex"),
                        ) { Text("Hapus") }
                    }
                    field.options.forEachIndexed { columnIndex, column ->
                        OutlinedTextField(
                            value = row.getOrElse(columnIndex) { "" },
                            onValueChange = { cell ->
                                if (cell.length <= 240) {
                                    val next = rows.mapIndexed { index, existing ->
                                        if (index != rowIndex) existing else existing.toMutableList().also {
                                            it[columnIndex] = cell
                                        }
                                    }
                                    val updatedRows = if (!allowAddRows && next.size == 1 && next[0].all(String::isBlank)) {
                                        emptyList()
                                    } else next
                                    onValueChange(ReportFieldValueCodec.encodeRepeatableRowsDraft(field, updatedRows))
                                }
                            },
                            label = { Text(column.label) },
                            singleLine = true,
                            enabled = enabled,
                            supportingText = { Text("Maksimal 240 karakter") },
                            modifier = Modifier.fillMaxWidth()
                                .testTag("$tagPrefix-cell-$rowIndex-$columnIndex"),
                        )
                    }
                }
            }
        }
        if (allowAddRows) OutlinedButton(
            enabled = enabled && rows.size < 200 && field.options.size in 2..8,
            onClick = {
                onValueChange(
                    ReportFieldValueCodec.encodeRepeatableRowsDraft(
                        field,
                        rows + listOf(List(field.options.size) { "" }),
                    ),
                )
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("$tagPrefix-add-row"),
            colors = ButtonDefaults.outlinedButtonColors(),
        ) { Text("Tambah baris") }
        Text(
            if (allowAddRows) "${field.options.size} kolom · Maksimal 200 baris"
            else "${field.options.size} kolom · Penambahan baris dinonaktifkan",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
