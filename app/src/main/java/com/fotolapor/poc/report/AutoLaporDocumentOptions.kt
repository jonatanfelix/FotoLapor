package com.fotolapor.poc.report

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.report.data.AutoLaporSnapshot
import com.fotolapor.poc.report.data.PAIR_FORMAT
import com.fotolapor.poc.report.data.ReportDensity
import com.fotolapor.poc.report.data.ReportDesignCatalog
import com.fotolapor.poc.report.data.ReportLayoutOptions
import com.fotolapor.poc.report.data.ReportPiece
import com.fotolapor.poc.report.data.displayOptions
import com.fotolapor.poc.report.data.withDisplay

/** The enclosing preset/review form is the only owner of changes and commits one revision. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AutoLaporDocumentOptions(
    options: AutoLaporSnapshot,
    onChange: (AutoLaporSnapshot) -> Unit,
    modifier: Modifier = Modifier,
    withBrand: Boolean = true,
    examplePresetId: String? = null,
    onChooseDesign: () -> Unit = {},
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    val design = ReportDesignCatalog.resolve(options)
    val summary = if (options.gridId.isEmpty()) "${options.photosPerPage} foto" else ReportDesignCatalog.grid(options).label
    if (choosing) {
        ProfessionalDesignPicker(
            options = options, lockFamily = true, withBrand = withBrand, examplePresetId = examplePresetId,
            onBack = { choosing = false },
            onUse = { choice -> onChange(choice); choosing = false; onChooseDesign() },
        )
    }
    val typography = MaterialTheme.typography
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ProfessionalDesignSummary(options, withBrand = withBrand, examplePresetId = examplePresetId)
        OutlinedButton(
            onClick = { choosing = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("auto-doc-design"),
        ) { Text("Pilih desain laporan") }
        OutlinedButton(
            onClick = { expanded = !expanded },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("auto-doc-options"),
        ) {
            Text(if (expanded) "Tutup pengaturan PDF" else "Atur PDF · A4 · $summary · ${options.quality.title}")
        }
        if (!expanded) return@Column
        ProfessionalGridOptions(options) { grid ->
            onChange(ReportDesignCatalog.apply(options, design, grid))
        }
        DocumentSwitch("A4 mendatar", "auto-doc-landscape", options.landscape) {
            onChange(options.copy(landscape = it))
        }
        ReportDisplayControls(options) { onChange(options.withDisplay(it)) }
        OutlinedTextField(
            value = options.footerNote,
            onValueChange = { if (it.length <= 160) onChange(options.copy(footerNote = it)) },
            singleLine = true,
            label = { Text("Catatan kaki") },
            supportingText = { Text("${options.footerNote.length}/160 karakter") },
            modifier = Modifier.fillMaxWidth().testTag("auto-doc-footer"),
        )
        Text("Kualitas PDF", style = typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PdfImageQuality.entries.forEach { quality ->
                FilterChip(
                    selected = options.quality == quality,
                    onClick = { onChange(options.copy(quality = quality)) },
                    label = { Text(quality.title) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("auto-doc-quality-${quality.preferenceValue}"),
                )
            }
        }
        Text(
            when (options.quality) {
                PdfImageQuality.ECONOMY -> "Ukuran lebih kecil untuk dikirim lewat pesan."
                PdfImageQuality.STANDARD -> "Seimbang untuk dibaca di layar atau dicetak."
                PdfImageQuality.HIGH -> "Detail foto lebih tinggi bila tersedia. Berkas lebih besar."
            },
            style = typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Shared by the design preview, report revision and work-preset editor. The host
 * owns the draft; expanding a group or cancelling the picker never edits a report. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ReportDisplayControls(options: AutoLaporSnapshot, onChange: (ReportLayoutOptions) -> Unit) {
    val display = options.displayOptions()
    val typography = MaterialTheme.typography
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    var fields by rememberSaveable { mutableStateOf(false) }
    Text("Jarak antar foto", style = typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ReportDensity.entries.forEach { density ->
            FilterChip(
                selected = display.density == density,
                onClick = { onChange(display.copy(density = density)) },
                label = { Text(density.label) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("design-density-$density"),
            )
        }
    }
    Text("Jika foto tidak memenuhi halaman", style = typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(false, true).forEach { adaptive ->
            FilterChip(
                selected = display.adaptive == adaptive,
                onClick = { onChange(display.copy(adaptive = adaptive)) },
                label = { Text(if (adaptive) "Adaptif" else "Grid tetap") },
                modifier = Modifier.heightIn(min = 48.dp).testTag(if (adaptive) "design-adaptive" else "design-fixed"),
            )
        }
    }
    Text(
        if (display.adaptive) "Foto bisa membesar mengisi ruang kosong. Lihat hasil di preview."
        else "Ukuran kotak mengikuti grid. Kotak yang tidak terisi tetap kosong.",
        style = typography.bodySmall, color = muted,
    )
    OutlinedButton(
        onClick = { fields = !fields },
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("auto-doc-metadata"),
    ) {
        Text(if (fields) "Tutup pilihan teks" else if (display.hidden.isEmpty()) "Atur teks di PDF"
            else "Atur teks di PDF · ${display.hidden.size} disembunyikan")
    }
    if (fields) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = display.hidden.size == ReportPiece.entries.size,
                onClick = { onChange(display.copy(hidden = ReportPiece.entries.toSet())) },
                label = { Text("Judul & foto") },
                modifier = Modifier.heightIn(min = 48.dp).testTag("design-title-photos"),
            )
            FilterChip(
                selected = display.hidden.isEmpty(),
                onClick = { onChange(display.copy(hidden = emptySet())) },
                label = { Text("Tampilkan semua") },
                modifier = Modifier.heightIn(min = 48.dp).testTag("design-all-fields"),
            )
        }
        Text(
            "Cap yang sudah ada pada foto dan footer FotoLapor tetap tampil." +
                if (options.templateId == PAIR_FORMAT) " Label Sebelum dan Sesudah wajib tampil." else "",
            style = typography.bodySmall, color = muted,
        )
        ReportPiece.entries.forEach { piece ->
            DocumentSwitch(piece.label, "design-field-$piece", display.shows(piece)) {
                onChange(display.withVisibility(piece, it))
            }
        }
    }
}

@Composable
private fun DocumentSwitch(label: String, tag: String, selected: Boolean, change: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(tag)
            .toggleable(value = selected, role = Role.Switch, onValueChange = change),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f).padding(end = 8.dp))
        Switch(checked = selected, onCheckedChange = null)
    }
}
