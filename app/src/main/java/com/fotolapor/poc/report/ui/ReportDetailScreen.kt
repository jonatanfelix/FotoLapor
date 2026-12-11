package com.fotolapor.poc.report.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.docx.ReportFieldType
import com.fotolapor.poc.docx.TemplateFieldDefinition
import com.fotolapor.poc.report.data.ReportDraft

/**
 * One coherent form for every piece of report information.
 *
 * Sections follow how people think about the job (basic facts, the work itself,
 * notes), the required marker only appears where the template demands it, and
 * every free-text field carries a concrete example as helper text.
 */
@Composable
fun ReportDetailScreen(
    report: ReportDraft,
    fields: List<TemplateFieldDefinition>,
    savedValues: Map<String, String>,
    fieldsError: String?,
    fieldsLoading: Boolean,
    savingBasic: Boolean,
    basicError: String?,
    savingFields: Boolean,
    onBack: () -> Unit,
    onSave: (
        title: String, jobDate: String, staffName: String, locationText: String, notes: String,
        fieldValues: Map<String, String>,
    ) -> Unit,
    onOpenDatePicker: (() -> Unit)?,
) {
    var title by rememberSaveable(report.id, report.revision) { mutableStateOf(report.title) }
    var jobDate by rememberSaveable(report.id, report.revision) { mutableStateOf(report.jobDate) }
    var staffName by rememberSaveable(report.id, report.revision) { mutableStateOf(report.staffName) }
    var location by rememberSaveable(report.id, report.revision) { mutableStateOf(report.locationText.orEmpty()) }
    var notes by rememberSaveable(report.id, report.revision) { mutableStateOf(report.notes) }
    var values by remember(report.id, report.revision, savedValues) { mutableStateOf(savedValues.toMap()) }
    val busy = savingBasic || savingFields
    val error = basicError ?: fieldsError
    var submitted by remember { mutableStateOf(false) }
    // Close only after a real save round-trip finished without an error.
    LaunchedEffect(busy, error, submitted) {
        if (submitted && !busy && error == null) onBack()
    }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().imePadding()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.size(48.dp).testTag("report-detail-back"),
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali ke laporan")
                }
                Text(
                    "Detail laporan",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = onBack, enabled = !busy) { Text("Tutup") }
            }
            Column(
                modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())
                    .testTag("report-detail-scroll")
                    .padding(horizontal = UiSpace.lg),
                verticalArrangement = Arrangement.spacedBy(UiSpace.md),
            ) {
                error?.let {
                    Text(
                        it,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.fillMaxWidth().testTag("report-details-error").semantics {
                            liveRegion = LiveRegionMode.Polite
                        },
                    )
                }
                SectionLabel("Informasi dasar")
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Judul laporan") },
                    placeholder = { Text("Contoh: Servis AC kantor cabang") },
                    supportingText = { Text("Contoh: Servis AC kantor cabang") },
                    singleLine = true,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().testTag("report-edit-title"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(UiSpace.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedTextField(
                        value = jobDate,
                        onValueChange = { jobDate = it },
                        label = { Text("Tanggal") },
                        placeholder = { Text("2026-12-11") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        enabled = !busy,
                        modifier = Modifier.weight(1f).testTag("report-edit-date"),
                    )
                    if (onOpenDatePicker != null) {
                        TextButton(onClick = onOpenDatePicker, enabled = !busy) { Text("Pilih") }
                    }
                }
                OutlinedTextField(
                    value = staffName,
                    onValueChange = { staffName = it },
                    label = { Text("Nama petugas") },
                    placeholder = { Text("Contoh: Budi Santoso") },
                    singleLine = true,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().testTag("report-edit-staff"),
                )
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it },
                    label = { Text("Lokasi (opsional)") },
                    placeholder = { Text("Contoh: Gudang A, Palembang") },
                    supportingText = { Text("Contoh: Gudang A, Palembang") },
                    singleLine = true,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().testTag("report-edit-location"),
                )

                if (fields.isNotEmpty()) {
                    Spacer(Modifier.height(UiSpace.sm))
                    SectionLabel("Informasi pekerjaan")
                    if (fieldsLoading) {
                        Text(
                            "Memuat kolom template…",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    fields.forEach { field ->
                        val value = values[field.fieldId].orEmpty()
                        val label = if (field.required) "${field.label} *" else field.label
                        when (field.type) {
                            ReportFieldType.SHORT_TEXT,
                            ReportFieldType.LONG_TEXT,
                            ReportFieldType.NUMBER,
                            ReportFieldType.DATE,
                            -> OutlinedTextField(
                                value = value,
                                onValueChange = { values = values + (field.fieldId to it) },
                                label = { Text(label) },
                                placeholder = { Text(exampleFor(field)) },
                                supportingText = { Text(exampleFor(field)) },
                                singleLine = field.type != ReportFieldType.LONG_TEXT,
                                minLines = if (field.type == ReportFieldType.LONG_TEXT) 3 else 1,
                                enabled = !busy,
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = when (field.type) {
                                        ReportFieldType.NUMBER -> KeyboardType.Number
                                        ReportFieldType.DATE -> KeyboardType.Number
                                        else -> KeyboardType.Text
                                    },
                                ),
                                modifier = Modifier.fillMaxWidth().testTag("report-field-${field.fieldId}"),
                            )

                            ReportFieldType.SINGLE_CHOICE -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(label, style = MaterialTheme.typography.labelLarge)
                                field.options.forEach { option ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                            .testTag("report-field-${field.fieldId}-option-${option.id}")
                                            .clickable(enabled = !busy) {
                                                values = values + (field.fieldId to option.id)
                                            },
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        RadioButton(
                                            selected = value == option.id,
                                            enabled = !busy,
                                            onClick = null,
                                        )
                                        Text(option.label)
                                    }
                                }
                            }

                            ReportFieldType.BOOLEAN -> Row(
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(label, modifier = Modifier.weight(1f))
                                Switch(
                                    checked = value == "true",
                                    enabled = !busy,
                                    onCheckedChange = { values = values + (field.fieldId to it.toString()) },
                                )
                            }

                            ReportFieldType.CHECKLIST,
                            ReportFieldType.MULTIPLE_CHOICE,
                            -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(label, style = MaterialTheme.typography.labelLarge)
                                val selected = value.split(',').filter(String::isNotBlank).toSet()
                                field.options.forEach { option ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                            .testTag("report-field-option-${field.fieldId}-${option.id}")
                                            .clickable(enabled = !busy) {
                                                val next = if (option.id in selected) {
                                                    selected - option.id
                                                } else {
                                                    selected + option.id
                                                }
                                                values = values + (field.fieldId to next.sorted().joinToString(","))
                                            },
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Checkbox(
                                            checked = option.id in selected,
                                            enabled = !busy,
                                            onCheckedChange = null,
                                        )
                                        Text(option.label)
                                    }
                                }
                            }

                            ReportFieldType.REPEATABLE_ROW -> com.fotolapor.poc.report
                                .RepeatableRowsFieldEditor(
                                    field = field,
                                    value = value,
                                    enabled = !busy,
                                    tagPrefix = "report-field-${field.fieldId}",
                                    onValueChange = { values = values + (field.fieldId to it) },
                                )
                        }
                    }
                }

                Spacer(Modifier.height(UiSpace.sm))
                SectionLabel("Catatan")
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Catatan laporan") },
                    placeholder = { Text("Contoh: Ada 1 temuan minor untuk ditindaklanjuti.") },
                    supportingText = { Text("Contoh: Ada 1 temuan minor untuk ditindaklanjuti.") },
                    minLines = 3,
                    maxLines = 8,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().testTag("report-edit-notes"),
                )
                Spacer(Modifier.height(UiSpace.xxl))
            }
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 3.dp) {
                Button(
                    onClick = {
                        submitted = true
                        onSave(title, jobDate, staffName, location, notes, values)
                    },
                    enabled = !busy,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                        .padding(horizontal = UiSpace.lg, vertical = UiSpace.md)
                        .heightIn(min = 48.dp)
                        .testTag("report-details-save"),
                ) {
                    Text(if (busy) "Menyimpan…" else "Simpan detail", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

private fun exampleFor(field: TemplateFieldDefinition): String {
    val label = field.label.lowercase()
    return when {
        "tujuan" in label -> "Contoh: Menawarkan produk baru kepada pelanggan."
        "hasil" in label -> "Contoh: Pelanggan meminta penawaran harga 100 unit."
        "tindak" in label || "lanjut" in label -> "Contoh: Kirim penawaran sebelum Jumat."
        "lokasi" in label -> "Contoh: Lantai 2, ruang server."
        "catatan" in label || "temuan" in label -> "Contoh: Kabel grounding belum terpasang."
        field.type == ReportFieldType.DATE -> "Contoh: 2026-12-11"
        field.type == ReportFieldType.NUMBER -> "Contoh: 12"
        else -> "Contoh: ${field.label}"
    }
}
