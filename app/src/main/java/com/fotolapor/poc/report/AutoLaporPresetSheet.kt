@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.fotolapor.poc.report

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.report.data.*
import com.fotolapor.poc.watermark.PhotoWatermarkStyle
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import com.fotolapor.poc.watermark.StampDesign
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.selection.toggleable

@Composable
internal fun AutoPresetSheet(
    source: AutoLaporPreset,
    repository: AutoLaporRepository,
    profileRow: AutoLaporProfileRow = AutoLaporProfileRow(),
    onSaved: (String) -> Unit = {},
    close: () -> Unit,
) {
    val actions = rememberAutoActions()
    val ctx = LocalContext.current.applicationContext
    val sources = rememberWorkWatermarks(repository)
    val originalVersion = rememberSaveable(source.id) { source.version }
    var name by rememberSaveable { mutableStateOf(source.name) }
    var title by rememberSaveable { mutableStateOf(source.title) }
    var profile by rememberSaveable { mutableStateOf(source.useProfile) }
    var watermarkId by rememberSaveable { mutableStateOf(source.watermarkId) }
    var suggestions by rememberSaveable { mutableStateOf(source.suggestions) }
    var json by rememberSaveable { mutableStateOf(source.options.encode()) }
    val options = remember(json) { requireNotNull(AutoLaporSnapshot.decode(json)) }
    var before by rememberSaveable { mutableStateOf(options.stages["BEFORE"] ?: "Sebelum") }
    var process by rememberSaveable { mutableStateOf(options.stages["PROCESS"] ?: "Proses") }
    var after by rememberSaveable { mutableStateOf(options.stages["AFTER"] ?: "Sesudah") }
    fun label(id: String) = when (id) { "BEFORE" -> before; "AFTER" -> after; else -> process }
    fun change(id: String, value: String) {
        when (id) { "BEFORE" -> before = value; "AFTER" -> after = value; else -> process = value }
    }
    fun ordered(ids: List<String>) {
        val stages = ids.associateWith { SERVICE_STAGES.getValue(it) }
        json = options.copy(stages = stages).encode()
    }
    fun family(id: String) {
        val target = when (id) {
            PAIR_FORMAT -> PAIR_STAGES
            INSPECTION_FORMAT -> INSPECTION_STAGES
            else -> SERVICE_STAGES
        }
        target.forEach { (key, value) -> change(key, value) }
        val familyOptions = options.copy(templateId = id, stages = target, designId = "", gridId = "")
        json = ReportDesignCatalog.apply(familyOptions, ReportDesignCatalog.forFamily(id).first()).encode()
    }
    val firstStage = label(options.stages.keys.first()).trim()
    val stampPreview = remember(sources, watermarkId, profile, profileRow, title, name, options, firstStage) {
        val draft = source.copy(name = name, title = title, watermarkId = watermarkId,
            options = options.copy(stages = options.stages.keys.associateWith { label(it) }), useProfile = profile)
        sources.preview(draft, profileRow)
    }
    AutoSheet(
        if (source.id.isBlank()) "Buat preset" else "Edit preset",
        "Simpan", "auto-preset-save", actions, close,
        onSave = {
            actions.run {
                val stages = options.stages.keys.associateWith { label(it).trim() }
                val edited = options.copy(stages = stages)
                edited.requireSafeComparisonNames()
                val input = source.copy(
                    name = name, title = title, options = edited, useProfile = profile,
                    watermarkId = watermarkId, suggestions = suggestions, version = originalVersion,
                ).normalized()
                withContext(Dispatchers.IO) { WatermarkPresetStore(ctx).list().workStamp(input.watermarkId) }
                val id = repository.savePreset(input)
                onSaved(id)
                close()
            }
        },
    ) {
        AutoField(name, "Nama preset", "auto-preset-name", 50) { name = it }
        AutoField(title, "Judul umum (opsional)", "auto-preset-title", 120,
            hint = "Misal: Servis berkala") { title = it }
        Text("Jangan isi nama pelanggan di sini. Preset dipakai berulang.",
            style = MaterialTheme.typography.bodySmall)
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(profile, role = Role.Switch) { profile = it },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Pakai identitas profil", modifier = Modifier.weight(1f))
            Switch(profile, onCheckedChange = null)
        }
        WorkWatermarkExample(sources, stampPreview)
        // Browse the same real photo examples as Camera, without inheriting a saved logo or note.
        WatermarkDesignChooser(
            config = ReportPhotoWatermarkConfigV1(style = PhotoWatermarkStyle.FIELD.copy(
                design = stampPreview?.config?.style?.design ?: StampDesign.FIELD,
                showEvidenceStamp = sources.quick?.style?.showEvidenceStamp ?: true,
            )),
            enabled = sources.quick != null && !actions.busy,
            onApply = { watermarkId = it.style.design.workKey() },
            previewContext = CameraStampContext(job = title.ifBlank { name }, stage = firstStage),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FilterChip(watermarkId.isBlank(), { watermarkId = "" },
                label = { Text("Ikuti Kamera") },
                modifier = Modifier.heightIn(min = 48.dp).testTag("work-stamp-auto"))
            sources.named.forEach { wm ->
                FilterChip(watermarkId == wm.id, { watermarkId = wm.id }, label = { Text(wm.name) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("auto-stamp-" + wm.id))
            }
        }
        Text("Format laporan", style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(WORK_FORMAT to "Pekerjaan", PAIR_FORMAT to "Perbandingan", INSPECTION_FORMAT to "Inspeksi")
                .forEach { (id, title) ->
                    FilterChip(options.templateId == id, { if (id != options.templateId) family(id) },
                        label = { Text(title) }, modifier = Modifier.heightIn(min = 48.dp))
                }
        }
        Text("Urutan tahap", style = MaterialTheme.typography.titleSmall)
        val ids = options.stages.keys.toList()
        ids.forEachIndexed { i, id ->
            val field = if (options.templateId == PAIR_FORMAT) "Tahap ${i + 1} · ${SERVICE_STAGES.getValue(id)}"
                else "Tahap ${i + 1}"
            AutoField(label(id), field, "auto-label-${id.lowercase()}", 32) { change(id, it) }
            FlowRow {
                if (i > 0) OutlinedButton(
                    onClick = { ordered(PhotoOrdering.move(ids, i, i - 1)) }, modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Naik") }
                if (i < ids.lastIndex) OutlinedButton(
                    onClick = { ordered(PhotoOrdering.move(ids, i, i + 1)) }, modifier = Modifier.heightIn(min = 48.dp),
                ) { Text("Turun") }
                if (ids.size > 1 && (options.templateId != PAIR_FORMAT || id == "PROCESS")) {
                    OutlinedButton(
                        onClick = { ordered(ids - id) }, modifier = Modifier.heightIn(min = 48.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Text("Hapus tahap")
                    }
                }
            }
        }
        if (ids.size < 3) OutlinedButton(onClick = {
            val next = SERVICE_STAGES.keys.first { it !in ids }
            change(next, SERVICE_STAGES.getValue(next))
            ordered(ids + next)
        }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Tambah tahap") }
        AutoField(suggestions, "Saran keterangan", "auto-suggestions", 600, multiline = true,
            hint = "Satu per baris, hingga 8 saran") { suggestions = it }
        AutoLaporDocumentOptions(options, { json = it.encode() }, withBrand = profile && profileRow.reportMask != 0)
    }
}
