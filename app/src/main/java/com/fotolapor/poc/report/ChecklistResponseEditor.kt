package com.fotolapor.poc.report

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.docx.TemplateFieldDefinition
import com.fotolapor.poc.docx.ChecklistResponseMode
import com.fotolapor.poc.report.data.ReportFieldValueCodec

@Composable
internal fun ChecklistResponseEditor(
    field: TemplateFieldDefinition,
    label: String,
    value: String,
    enabled: Boolean,
    tagPrefix: String,
    onValueChange: (String) -> Unit,
) {
    val answers = ReportFieldValueCodec.parseChecklistResponses(field, value)
    val mode = field.checklistResponseMode
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge)
        field.options.forEach { option ->
            Column(Modifier.selectableGroup()) {
                Text(option.label)
                for ((response, responseLabel) in listOf(true to mode.yesLabel, false to mode.noLabel)) {
                    val selected = answers[option.id] == response
                    Row(
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .testTag("$tagPrefix-${option.id}-$response")
                            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton) {
                                val next = if (selected) answers - option.id else answers + (option.id to response)
                                onValueChange(ReportFieldValueCodec.encodeChecklistResponsesDraft(field, next))
                            },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selected, enabled = enabled, onClick = null)
                        Text(responseLabel)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ChecklistResponseModePicker(
    selected: ChecklistResponseMode,
    tag: String,
    onChange: (ChecklistResponseMode) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Text("Format jawaban per item", style = MaterialTheme.typography.labelLarge)
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.testTag(tag)) {
            Text(selected.label)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            ChecklistResponseMode.entries.forEach { mode ->
                DropdownMenuItem(text = { Text(mode.label) }, onClick = {
                    expanded = false
                    onChange(mode)
                })
            }
        }
    }
}
