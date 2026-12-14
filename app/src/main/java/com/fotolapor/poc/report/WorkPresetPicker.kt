package com.fotolapor.poc.report

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fotolapor.poc.report.data.*

private val AutoLaporPreset.origin: String get() = if (version == 0) "Bawaan" else "Preset saya"

/**
 * Same library for Profile and Camera. Selecting a card has no side effect. The caller
 * decides whether to pin the user's explicit selection or use it just for this new job.
 */
@Composable
internal fun WorkPresetPicker(
    state: AutoLaporState,
    selectedId: String,
    onBack: () -> Unit,
    onUse: (AutoLaporPreset) -> Unit,
    repository: AutoLaporRepository? = null,
    selectingDefault: Boolean = false,
    initialPreview: String? = null,
    // Only a new report passes this hook. Profile continues to show a read-only example.
    onConfigure: ((AutoLaporPreset, AutoLaporSnapshot) -> Unit)? = null,
    currentLayout: AutoLaporSnapshot? = null,
) {
    var previewId by rememberSaveable { mutableStateOf(initialPreview) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var copying by rememberSaveable { mutableStateOf(false) }
    var savedId by rememberSaveable { mutableStateOf(initialPreview) }
    var query by rememberSaveable { mutableStateOf("") }
    var mine by rememberSaveable { mutableStateOf(false) }
    val list = rememberLazyListState()
    val sources = rememberWorkWatermarks(repository)
    val current = state.presets.firstOrNull { it.id == previewId }
    LaunchedEffect(query, mine) {
        if (previewId == null && list.firstVisibleItemIndex > 0) list.scrollToItem(0)
    }
    fun back() {
        if (previewId != null) {
            previewId = null
            savedId = null
            editing = false
        } else onBack()
    }
    Dialog(
        onDismissRequest = ::back,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val type = MaterialTheme.typography
        val colors = MaterialTheme.colorScheme
        val focus = LocalFocusManager.current
        val keyboard = LocalSoftwareKeyboardController.current
        Surface(Modifier.fillMaxSize(), color = colors.surface) {
            Column(
                Modifier.windowInsetsPadding(WindowInsets.safeDrawing).imePadding()
                    .widthIn(max = 600.dp).fillMaxSize().padding(horizontal = 16.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OutlinedButton(
                        onClick = ::back, modifier = Modifier.heightIn(min = 48.dp).testTag("work-back"),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    ) { Text("Kembali") }
                    Text(if (previewId == null) "Preset pekerjaan" else "Preview preset",
                        style = type.titleMedium, modifier = Modifier.weight(1f).semantics { heading() })
                }
                if (state.failure != null) {
                    BetaNotice(state.failure)
                } else if (previewId == null) {
                    val visible = remember(state.presets, query, mine) {
                        val term = query.trim()
                        state.presets.filter { preset ->
                            (!mine || preset.version > 0) && (preset.name.contains(term, ignoreCase = true) ||
                                preset.options.displayStages.values.any { it.contains(term, ignoreCase = true) })
                        }.sortedByDescending { it.version > 0 }
                    }
                    AutoField(query, "Cari pekerjaan atau tahap", "work-search", 60) { query = it }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("${visible.size} preset", style = type.labelLarge, color = colors.onSurfaceVariant,
                            modifier = Modifier.weight(1f))
                        if (state.presets.any { it.version > 0 }) {
                            FilterChip(mine, { mine = !mine }, label = { Text("Preset saya") },
                                modifier = Modifier.heightIn(min = 48.dp).testTag("work-mine"))
                        }
                    }
                    LazyColumn(
                        Modifier.fillMaxWidth().weight(1f).testTag("work-catalog"), state = list,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 20.dp),
                    ) {
                        if (onConfigure != null && visible.isNotEmpty()) item(key = "work-explanation") {
                            Text("Pekerjaan menentukan desain awal, grid, tahap, dan watermark. " +
                                "Anda bisa mengatur tampilan untuk laporan ini.",
                                style = type.bodySmall, color = colors.onSurfaceVariant)
                        }
                        if (visible.isEmpty()) item {
                            Text("Tidak ada yang cocok. Coba kata lain.", style = type.bodyMedium)
                        }
                        items(visible, key = { it.id }) { preset ->
                            WorkPresetCard(preset, selectedId == preset.id, state.profile.reportMask != 0,
                                quickUse = if (onConfigure == null) null else ({
                                    focus.clearFocus(force = true)
                                    keyboard?.hide()
                                    onUse(preset)
                                }),
                            ) {
                                focus.clearFocus(force = true)
                                keyboard?.hide()
                                previewId = preset.id
                            }
                        }
                    }
                } else if (current != null) {
                    key(current.id, current.version) {
                        WorkPresetDetail(
                            current, state.profile, sources, selectingDefault, savedId == current.id,
                            canSave = repository != null && onConfigure == null,
                            onEdit = { duplicate -> copying = duplicate; editing = true },
                            onUse = { onUse(current) },
                            onConfigure = onConfigure,
                            initialLayout = currentLayout?.takeIf { current.id == selectedId },
                        )
                    }
                } else {
                    // Room invalidation can arrive a frame after a successful insert.
                    Text(if (savedId == previewId) "Preset tersimpan. Memuat contoh…" else "Preset tidak tersedia.",
                        style = type.bodyMedium)
                    OutlinedButton(onClick = ::back) { Text("Lihat daftar") }
                }
            }
        }
    }
    if (editing && current != null && repository != null) {
        val source = if (!copying) current else current.copy(
            id = "", version = 0, name = ("Salinan " + current.name).take(50),
            options = current.options.templateDefaults(),
        )
        AutoPresetSheet(
            source, repository, profileRow = state.profile,
            onSaved = { id ->
                query = ""
                mine = true
                savedId = id
                previewId = id
            },
        ) { editing = false }
    }
}

@Composable
private fun WorkPresetCard(
    preset: AutoLaporPreset, selected: Boolean, branding: Boolean, quickUse: (() -> Unit)?, preview: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    Surface(
        onClick = preview, shape = MaterialTheme.shapes.large,
        color = if (selected) colors.surfaceContainerHigh else colors.surfaceContainerLow,
        border = BorderStroke(if (selected) 2.dp else 1.dp,
            if (selected) colors.primary else colors.outlineVariant),
        modifier = Modifier.fillMaxWidth().testTag("auto-preset-" + preset.id),
    ) {
        Row(
            Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ProfessionalDesignExample(preset.options, Modifier.width(84.dp).aspectRatio(210f / 297f),
                withBrand = preset.useProfile && branding, examplePresetId = preset.id)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(preset.origin + if (selected) " · Dipilih" else "", style = type.labelMedium,
                    color = if (selected) colors.primary else colors.onSurfaceVariant)
                Text(preset.name, style = type.titleMedium)
                Text(preset.options.displayStages.values.joinToString(" → "), style = type.bodySmall,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, color = colors.onSurfaceVariant)
                FilledTonalButton(
                    onClick = preview, modifier = Modifier.heightIn(min = 48.dp).testTag("work-preview-" + preset.id),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                ) { Text("Preview") }
                if (quickUse != null) TextButton(
                    onClick = quickUse, modifier = Modifier.heightIn(min = 48.dp).testTag("work-quick-" + preset.id),
                ) { Text("Gunakan langsung") }
            }
        }
    }
}

@Composable
private fun ColumnScope.WorkPresetDetail(
    preset: AutoLaporPreset,
    profile: AutoLaporProfileRow,
    sources: WorkWatermarks,
    selectingDefault: Boolean,
    saved: Boolean,
    canSave: Boolean,
    onEdit: (Boolean) -> Unit,
    onUse: () -> Unit,
    onConfigure: ((AutoLaporPreset, AutoLaporSnapshot) -> Unit)?,
    initialLayout: AutoLaporSnapshot?,
) {
    val type = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    // Edits are scoped to this visit; the preset itself stays immutable.
    var edited by rememberSaveable(preset.id, preset.version) { mutableStateOf<String?>(null) }
    val options = if (onConfigure == null) preset.options else
        edited?.let { AutoLaporSnapshot.decode(it) } ?: initialLayout ?: preset.creationLayout()
    val effectivePreset = preset.copy(options = options)
    val withBrand = preset.useProfile && profile.reportMask != 0
    val design = ReportDesignCatalog.resolve(options)
    val grid = ReportDesignCatalog.grid(options)
    val preview = remember(sources, effectivePreset, profile) { sources.preview(effectivePreset, profile) }
    var fullPage by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.weight(1f).fillMaxWidth().testTag("work-detail").verticalScroll(rememberScrollState())
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (saved) Text("Preset tersimpan. Pilih Gunakan preset untuk memakainya.",
            color = colors.primary, style = type.labelLarge, modifier = Modifier.testTag("work-saved"))
        Text(preset.name, style = type.headlineSmall,
            modifier = Modifier.semantics { heading() }.testTag("work-title"))
        Text(options.displayStages.values.joinToString(" → "), style = type.titleSmall, color = colors.primary,
            modifier = Modifier.testTag("work-stages"))
        WorkWatermarkExample(sources, preview, examplePresetId = preset.id)
        HorizontalDivider()
        Text("Contoh laporan · " + if (options.designId.isBlank()) "Format lama" else design.name,
            style = type.titleMedium)
        Text(grid.label + " per halaman · " + (if (options.landscape) "A4 mendatar" else "A4 tegak"),
            style = type.bodyMedium, color = colors.onSurfaceVariant, modifier = Modifier.testTag("work-layout"))
        val ratio = if (options.landscape) 297f / 210f else 210f / 297f
        ProfessionalDesignExample(
            options, Modifier.align(Alignment.CenterHorizontally).widthIn(max = 275.dp).fillMaxWidth()
                .aspectRatio(ratio).clickable(role = Role.Button, onClickLabel = "Perbesar contoh laporan") {
                    fullPage = true
                },
            withBrand = withBrand, examplePresetId = preset.id,
        )
        OutlinedButton(
            onClick = { fullPage = true },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("work-full"),
        ) { Text(if (onConfigure == null) "Perbesar contoh laporan" else "Preview & atur grid") }
        Text("Informasi di laporan", style = type.titleSmall)
        Text(effectivePreset.reportFields(profile), style = type.bodyMedium, modifier = Modifier.testTag("work-fields"))
        Text(if (preset.useProfile) "Hanya data yang diizinkan di profil. Pelanggan dan lokasi diisi per pekerjaan."
            else "Tanpa identitas profil. Pelanggan dan lokasi diisi per pekerjaan.",
            style = type.bodySmall, color = colors.onSurfaceVariant)
        if (preset.suggestions.isNotBlank()) {
            Text("Saran keterangan", style = type.titleSmall)
            Text(preset.suggestions.lines().joinToString(" · "), style = type.bodyMedium,
                color = colors.onSurfaceVariant)
        }
        if (canSave) {
            FilledTonalButton(
                onClick = { onEdit(true) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("auto-copy-" + preset.id),
            ) { Text("Simpan sebagai preset sendiri") }
            if (preset.version > 0) OutlinedButton(
                onClick = { onEdit(false) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("auto-adjust-" + preset.id),
            ) { Text("Edit preset saya") }
        }
    }
    if (selectingDefault) Text("Pilihan utama untuk pekerjaan baru", style = type.bodySmall,
        color = colors.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
    Button(
        onClick = {
            if (onConfigure != null && edited != null) onConfigure(preset, options) else onUse()
        },
        enabled = preview != null,
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).heightIn(min = 48.dp)
            .testTag("work-use-" + preset.id),
    ) { Text("Gunakan preset") }
    if (fullPage) {
        if (onConfigure == null) {
            ProfessionalDesignReadOnlyPreview(options, withBrand = withBrand, examplePresetId = preset.id) { fullPage = false }
        } else {
            ProfessionalDesignEditPreview(
                options, withBrand = withBrand, examplePresetId = preset.id,
                onChange = { edited = it.templateDefaults().encode() },
                onBack = { fullPage = false },
                onUse = { onConfigure(preset, it) },
            )
        }
    }
}
