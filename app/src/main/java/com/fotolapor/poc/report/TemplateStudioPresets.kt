package com.fotolapor.poc.report

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.template.CustomTemplateBlock
import com.fotolapor.poc.template.CustomTemplateBlockKind
import com.fotolapor.poc.docx.PhotoGridStyle
import com.fotolapor.poc.docx.ReportFieldType
import com.fotolapor.poc.docx.TemplateFieldOption
import com.fotolapor.poc.template.CustomTemplatePageOrientation

private enum class StudioPreset(val title: String, val description: String, val tag: String) {
    COMPARISON("Sebelum–Sesudah", "Bandingkan kondisi untuk inspeksi, servis, dan bukti perbaikan.", "comparison"),
    PHOTOS("Galeri foto", "Tampilkan semua foto dalam satu galeri, tanpa judul atau kolom bawaan.", "photos"),
    PROGRESS("Progres Proyek · Kustom", "Susun identitas proyek, dokumentasi, tabel progres, dan tindak lanjut.", "progress");

    fun blocks(repeat: Boolean, required: Boolean): List<CustomTemplateBlock> = when (this) {
        COMPARISON -> listOf(
            CustomTemplateBlock("studio-comparison-title", CustomTemplateBlockKind.HEADER, content = title),
            CustomTemplateBlock("studio-comparison-photos", CustomTemplateBlockKind.PHOTO_PAIR,
                pairRepeat = repeat, pairRequired = required, pairStudioRules = true),
        )
        PHOTOS -> listOf(
            CustomTemplateBlock("studio-photo-gallery", CustomTemplateBlockKind.PHOTO_GRID,
                columns = 2, showTitle = false),
        )
        PROGRESS -> progressStudioBlocks()
    }
}

private fun progressStudioBlocks(): List<CustomTemplateBlock> {
    fun field(key: String, name: String, type: ReportFieldType = ReportFieldType.SHORT_TEXT) =
        CustomTemplateBlock(
            id = "studio-progress-$key", kind = CustomTemplateBlockKind.CUSTOM_FIELD,
            fieldId = "studio-progress-$key", fieldLabel = name, fieldType = type,
        )
    fun section(key: String, label: String) =
        CustomTemplateBlock("studio-progress-$key", CustomTemplateBlockKind.TEXT, content = label)
    return listOf(
        CustomTemplateBlock("studio-progress-logo", CustomTemplateBlockKind.LOGO),
        CustomTemplateBlock("studio-progress-title", CustomTemplateBlockKind.HEADER, content = "LAPORAN PROGRES PROYEK",
            headingRole = com.fotolapor.poc.docx.PageHeadingRole.TITLE),
        field("project", "Nama proyek"),
        field("area", "Area kerja"),
        field("date", "Tanggal", ReportFieldType.DATE),
        field("supervisor", "Nama pengawas"),
        section("activity", "INFORMASI KEGIATAN"),
        field("work", "Jenis pekerjaan"),
        field("location", "Lokasi pekerjaan"),
        field("status", "Status pekerjaan"),
        CustomTemplateBlock(
            id = "studio-progress-photos", kind = CustomTemplateBlockKind.PHOTO_GRID,
            fieldLabel = "Dokumentasi", columns = 2,
            photoGridStyle = PhotoGridStyle(showNumber = true, showBorder = true),
        ),
        field("table", "Tabel progres", ReportFieldType.REPEATABLE_ROW).copy(fieldOptions = listOf(
            TemplateFieldOption("work", "Uraian pekerjaan"),
            TemplateFieldOption("volume", "Volume"),
            TemplateFieldOption("unit", "Satuan"),
            TemplateFieldOption("progress", "Progres (%)"),
            TemplateFieldOption("remarks", "Keterangan"),
        )),
        section("notes", "CATATAN"),
        field("obstacle", "Kendala", ReportFieldType.LONG_TEXT),
        field("followup", "Tindak lanjut", ReportFieldType.LONG_TEXT),
        CustomTemplateBlock("studio-progress-footer", CustomTemplateBlockKind.COMPANY_FOOTER, content = "Nama perusahaan"),
    )
}

@Composable
internal fun TemplateStudioPresets(
    onBack: () -> Unit,
    onBlank: () -> Unit,
    onApply: (String, List<CustomTemplateBlock>) -> Unit,
    onBuiltInPreview: (BuiltInTemplate) -> Unit,
) {
    var preset by rememberSaveable { mutableStateOf<StudioPreset?>(null) }
    var configuring by rememberSaveable { mutableStateOf(false) }
    var repeat by rememberSaveable { mutableStateOf(false) }
    var required by rememberSaveable { mutableStateOf(false) }
    val current = preset
    fun back() {
        when {
            configuring -> configuring = false
            current != null -> preset = null
            else -> onBack()
        }
    }
    BackHandler(onBack = ::back)
    val scroll = rememberScrollState()
    androidx.compose.runtime.LaunchedEffect(current, configuring) { scroll.scrollTo(0) }
    Column(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(scroll).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = ::back, modifier = Modifier.heightIn(min = 48.dp)) { Text("‹ Kembali") }
        StudioLabel(if (current == null) "TEMPLATE STUDIO / 01" else "TEMPLATE STUDIO / 02")
        Text(
            when { configuring -> "Atur perbandingan"; current != null -> "Contoh desain"; else -> "Desain siap pakai" },
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        when {
            current == null -> {
                Text(
                    "Pakai desain bawaan langsung atau buat salinan untuk diedit.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
                val columns = templateGalleryColumns()
                BuiltInTemplates.all.chunked(columns).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEach { template ->
                            BuiltInDesignCard(template, "studio-builtin-${template.id}", Modifier.weight(1f)) {
                                onBuiltInPreview(template)
                            }
                        }
                        if (row.size < columns) Spacer(Modifier.weight(1f))
                    }
                }
                StudioLabel("RANCANGAN SIAP DIEDIT")
                StudioPreset.entries.forEach { design ->
                    StudioPanel {
                        StudioLabel(when (design) {
                            StudioPreset.COMPARISON -> "BANDINGKAN KONDISI"
                            StudioPreset.PHOTOS -> "DOKUMENTASI FOTO"
                            StudioPreset.PROGRESS -> "LAPORAN LAPANGAN"
                        })
                        Text(design.title, style = MaterialTheme.typography.titleLarge)
                        Text(design.description)
                        Button(
                            onClick = { preset = design; repeat = false; required = false },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("studio-preset-${design.tag}"),
                        ) { Text("Lihat contoh") }
                    }
                }
                OutlinedButton(onClick = onBlank, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("Mulai kosong")
                }
            }
            configuring -> {
                StudioPanel {
                    StudioLabel("01 / JUMLAH FOTO")
                    StudioChoice("Satu pasangan", !repeat, "studio-single-pair") { repeat = false }
                    StudioChoice("Kelompok berulang", repeat, "studio-repeat-pairs") { repeat = true }
                }
                StudioPanel {
                    StudioLabel("02 / SUMBER FOTO")
                    Text("Kiri ← kelompok Sebelum")
                    Text("Kanan ← kelompok Sesudah")
                }
                StudioPanel {
                    StudioLabel("03 / JIKA KELOMPOK KOSONG")
                    StudioChoice("Wajib lengkap", required, "studio-require-both") { required = true }
                    StudioChoice("Boleh kosong", !required, "studio-allow-empty") { required = false }
                    Text(if (required) "Lengkapi kedua kelompok sebelum ekspor laporan." else "Sisi kosong akan menampilkan ‘Belum ada foto’.")
                }
                Button(
                    onClick = { onApply(current.title, current.blocks(repeat, required)) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("studio-apply-preset"),
                ) { Text("Terapkan ke draft") }
            }
            else -> {
                val sample = remember(current) { current.blocks(repeat = false, required = false) }
                StudioLabel("DATA CONTOH · TIDAK DISIMPAN")
                Button(
                    onClick = {
                        if (current == StudioPreset.COMPARISON) configuring = true
                        else onApply(current.title, sample)
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("studio-preset-use"),
                ) { Text("Pakai desain ini") }
                if (current == StudioPreset.PROGRESS) {
                    Text("Logo contoh hanya untuk preview. Sebelum menyimpan, pilih logo perusahaan atau hapus blok logo.")
                }
                CustomTemplateDraftPreview(
                    blocks = sample,
                    logo = null,
                    orientation = CustomTemplatePageOrientation.PORTRAIT,
                    photosPerPage = null,
                    samplePhotoCount = if (current == StudioPreset.PROGRESS) 4 else DocxTemplateCandidatePreviewBuilder.SAMPLE_PHOTO_COUNT,
                    pageWidthFraction = 1f,
                    compact = true,
                    previewTagPrefix = "studio-preset",
                )
                Text(current.title, style = MaterialTheme.typography.titleLarge)
                Text("Melihat contoh tidak membuat laporan atau menyimpan template.")
            }
        }
    }
}

@Composable
private fun StudioLabel(text: String) = Text(
    text, color = MaterialTheme.colorScheme.primary,
    fontWeight = FontWeight.Bold,
    style = MaterialTheme.typography.labelMedium,
)

@Composable
private fun StudioPanel(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@Composable
private fun StudioChoice(label: String, selected: Boolean, tag: String, onClick: () -> Unit) {
    val modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(tag)
    if (selected) Button(onClick = onClick, modifier = modifier) { Text("✓ $label") }
    else OutlinedButton(onClick = onClick, modifier = modifier) { Text(label) }
}
