@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.fotolapor.poc.report

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.report.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The acquisition method is the only gallery-specific part of setup. */
internal data class ReportGalleryInput(
    val draft: BetaPhotoDraft,
    val lookup: Map<String, PhotoEntity>,
    val repository: PhotoRepository,
    val enabled: Boolean,
    val onChange: (BetaPhotoDraft) -> Unit,
    val previous: ReportCreationDraft?,
)

/** One unsaved form and one commit request. Source-specific callbacks only navigate
 * after successful persistence; previews never claim the camera slot or write a report. */
@Composable
internal fun ReportCreationGateway(
    repository: AutoLaporRepository?,
    state: AutoLaporState,
    actions: AutoActions,
    gallery: ReportGalleryInput? = null,
    onCancel: (ReportCreationDraft) -> Unit,
    onCommit: suspend (ReportCreationRequest) -> Unit,
) {
    val expectedActiveId = rememberSaveable { state.active?.report?.id.orEmpty() }.ifEmpty { null }
    if (!reportCreationReady(fromGallery = gallery != null)) return
    val app = LocalContext.current.applicationContext
    var form by rememberSaveable(stateSaver = ReportCreationDraft.saver) {
        mutableStateOf(gallery?.previous ?: ReportCreationDraft.initial(state))
    }
    var pickingWork by rememberSaveable { mutableStateOf(false) }
    var pickingDesign by rememberSaveable { mutableStateOf(false) }
    var preview by rememberSaveable { mutableStateOf(false) }
    var details by rememberSaveable { mutableStateOf(false) }
    var pending by rememberSaveable { mutableStateOf<ArrayList<String>?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var catalog by remember { mutableStateOf<List<WatermarkPreset>?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(app, attempt) {
        failed = false
        catalog = null
        try {
            catalog = withContext(Dispatchers.IO) { WatermarkPresetStore(app).list() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) { failed = true }
    }

    val preset = state.presets.find { it.id == form.presetId }
    val versionChanged = preset?.version != form.presetVersion || form.profileVersion != state.profile.version
    val display = form.options
    val recommendation = remember(preset) { preset?.creationLayout() }
    val customized = display != recommendation
    val withBrand = preset?.useProfile == true && state.profile.reportMask != 0
    val stamp = remember(preset?.watermarkId, catalog) {
        if (preset == null || catalog == null) null
        else runCatching { requireNotNull(catalog).workStamp(preset.watermarkId) }
    }
    val enabled = !actions.busy && (gallery?.enabled != false)
    val family = GalleryFamily.entries.single { it.templateId == display.templateId }
    val draft = gallery?.draft?.copy(family = family)
    val origins = if (draft != null && gallery != null)
        rememberCaptureSides(draft, gallery.repository, gallery.onChange) else CaptureSides.READY
    val pairing = if (draft != null && family == GalleryFamily.COMPARISON)
        ComparisonReview(draft.photos, display.stages.keys) else null
    val selections = draft?.forCreation(display)
    val canCommit = enabled && !versionChanged && preset != null && stamp?.isSuccess == true &&
        (gallery == null || (selections != null && origins != CaptureSides.LOADING &&
            selections.all { it.photoId in gallery.lookup }))

    fun close() {
        if (!actions.busy) {
            actions.message = null
            onCancel(form)
        }
    }
    fun accept(next: ReportCreationDraft) {
        // Incompatible assignments can only be cleared *after* explicit confirmation.
        if (form.stagesChanged(next) && gallery != null) {
            gallery.onChange(gallery.draft.copy(
                family = GalleryFamily.entries.single { it.templateId == next.options.templateId },
                photos = gallery.draft.photos.map { it.copy(categoryId = null, pairId = null) },
                pairsConfirmed = false,
            ))
        }
        if (form.presetId != next.presetId || form.presetVersion != next.presetVersion) attempt++
        form = next
        actions.message = null
        pending = null
    }
    fun propose(next: ReportCreationDraft) {
        pickingWork = false
        pickingDesign = false
        val workChanged = form.presetId != next.presetId || form.presetVersion != next.presetVersion
        val hasAssignments = draft?.photos?.any { it.categoryId != null || it.pairId != null } == true
        if ((workChanged && customized) || (form.stagesChanged(next) && hasAssignments)) {
            pending = ArrayList(next.saved())
        } else accept(next)
    }
    fun useWork(next: AutoLaporPreset, layout: AutoLaporSnapshot? = null) {
        val same = next.id == form.presetId && next.version == form.presetVersion
        propose(form.use(next, layout ?: if (same) display else next.creationLayout())
            .copy(profileVersion = state.profile.version))
    }
    fun commit() {
        if (!canCommit || preset == null) return
        val request = ReportCreationRequest(
            preset.id, form.presetVersion, form.profileVersion, display,
            form.title.trim(), form.customer.trim(), form.site.trim(),
            stamp?.getOrNull()?.config, expectedActiveId, selections,
        )
        val previewed = stamp?.getOrNull()
        actions.run("Laporan belum dibuat. Periksa pilihan dan coba lagi.") {
            val latest = withContext(Dispatchers.IO) { WatermarkPresetStore(app).list() }
            val resolved = latest.workStamp(preset.watermarkId)
            if (resolved != previewed) {
                catalog = latest
                error("Desain watermark berubah. Periksa pilihan lalu coba lagi.")
            }
            onCommit(request)
        }
    }

    FullDocumentDialog(::close) {
        val scroll = rememberLazyListState()
        val focus = LocalFocusManager.current
        val scope = rememberCoroutineScope()
        val type = MaterialTheme.typography
        val colors = MaterialTheme.colorScheme
        Column(
            Modifier.fillMaxSize().imePadding().testTag("report-creation-gateway"),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Laporan baru", style = type.titleLarge,
                    modifier = Modifier.weight(1f).semantics { heading() })
                TextButton(onClick = ::close, enabled = !actions.busy,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("gateway-cancel")) { Text("Batal") }
            }
            LazyColumn(
                state = scroll,
                modifier = Modifier.weight(1f).widthIn(max = 600.dp).fillMaxWidth().testTag("beta-editor-list"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item(key = "gateway-form") {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Jenis pekerjaan", style = type.labelLarge)
                        OutlinedButton(
                            onClick = { focus.clearFocus(); pickingWork = true }, enabled = enabled,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("auto-pick-preset"),
                        ) { Text(preset?.name ?: "Pilih pekerjaan") }
                        if (versionChanged) {
                            BetaNotice("Profil atau preset berubah. Pilih ulang pekerjaan untuk memeriksa konfigurasi.")
                        }
                        Text(if (customized) "Desain pilihan Anda" else "Desain rekomendasi", style = type.labelLarge)
                        Surface(
                            color = colors.surface, shape = MaterialTheme.shapes.large,
                            modifier = Modifier.fillMaxWidth().clickable(enabled = enabled, role = Role.Button,
                                onClickLabel = "Preview dan atur grid") { focus.clearFocus(); preview = true },
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                ProfessionalDesignSummary(display, Modifier.fillMaxWidth(), withBrand, form.presetId)
                                val layout = display.displayOptions()
                                Text(
                                    listOfNotNull(layout.density.label, if (layout.adaptive) "Adaptif" else "Grid tetap",
                                        if (layout.hidden.isEmpty()) null else "${layout.hidden.size} teks disembunyikan")
                                        .joinToString(" · "),
                                    style = type.bodySmall, color = colors.onSurfaceVariant,
                                    modifier = Modifier.testTag("gateway-layout"),
                                )
                            }
                        }
                        FlowRow(
                            Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            FilledTonalButton(
                                onClick = { focus.clearFocus(); preview = true }, enabled = enabled,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("auto-design-preview"),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) { Text("Preview & grid") }
                            OutlinedButton(
                                onClick = { focus.clearFocus(); pickingDesign = true }, enabled = enabled,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("auto-design"),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            ) { Text("Ganti desain") }
                        }
                        if (customized && recommendation != null) {
                            TextButton(onClick = { propose(form.copy(options = recommendation)) }, enabled = enabled,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("auto-use-preset-design"),
                            ) { Text("Kembali ke desain rekomendasi") }
                        }
                        AutoField(form.title, "Judul laporan", "auto-title", 120,
                            hint = preset?.let { it.title.ifBlank { it.name } }) {
                            form = form.copy(title = it)
                        }
                        Text("Tahap: " + display.displayStages.values.joinToString(" → "),
                            style = type.bodyMedium, modifier = Modifier.testTag("gateway-stages"))
                        when {
                            failed -> BetaNotice("Desain watermark belum bisa dibaca.", onRetry = { attempt++ })
                            catalog == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
                            stamp?.isFailure == true -> BetaNotice("Watermark tidak tersedia. Pilih pekerjaan lain atau perbarui preset.")
                        }
                        OutlinedButton(
                            onClick = { details = !details }, enabled = enabled,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("auto-details")
                                .semantics { stateDescription = if (details) "Terbuka" else "Tertutup" },
                        ) { Text(if (details) "Tutup rincian" else "Pelanggan, lokasi & rincian") }
                        if (details) {
                            AutoField(form.customer, "Pelanggan (opsional)", "auto-customer", 120) {
                                form = form.copy(customer = it)
                            }
                            AutoField(form.site, "Lokasi (opsional)", "auto-site", 160) {
                                form = form.copy(site = it)
                            }
                            if (stamp?.isSuccess == true) {
                                val label = stamp.getOrNull()?.name ?: "Pengaturan Kamera"
                                Text("Watermark: $label", style = type.bodyMedium,
                                    modifier = Modifier.testTag("auto-start-watermark"))
                            }
                        }
                        if (draft != null) {
                            Text("${draft.photos.size} foto pilihan", style = type.titleMedium)
                            if (pairing != null) GalleryPairSummary(pairing, origins, display.displayStages)
                            else if (display.stages.size > 1 && draft.photos.any { it.categoryId == null }) {
                                Text("Pilih tahap untuk tiap foto.", style = type.bodySmall)
                            }
                        }
                    }
                }
                if (gallery != null && draft != null) {
                    galleryPhotoRows(
                        draft, gallery.lookup, gallery.repository, enabled, gallery.onChange,
                        scroll, focus, scope, origins, pairing, display.displayStages,
                    )
                }
            }
            Column(Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
                actions.message?.let { BetaNotice(it) }
                if (gallery == null && expectedActiveId != null) {
                    Text("Laporan aktif akan dijeda saat kamera dibuka.", style = type.bodySmall)
                }
                if (gallery != null && draft != null && origins == CaptureSides.READY && draft.canSuggestSinglePair()) {
                    ConfirmGalleryPair(draft, gallery.lookup, gallery.repository, enabled, gallery.onChange)
                } else {
                    Button(
                        onClick = { focus.clearFocus(); commit() }, enabled = canCommit,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                            .testTag(if (gallery == null) "auto-begin" else "beta-preview"),
                    ) {
                        Text(when {
                            actions.busy -> "Menyimpan…"
                            gallery != null -> "Buat & lihat laporan"
                            else -> "Mulai kamera"
                        })
                    }
                }
            }
        }
    }
    if (pickingWork) WorkPresetPicker(
        state, form.presetId, onBack = { pickingWork = false }, onUse = { useWork(it) },
        repository = repository, onConfigure = { work, layout -> useWork(work, layout) },
        currentLayout = display.takeUnless { versionChanged },
    )
    if (preview) ProfessionalDesignEditPreview(
        display, withBrand, form.presetId, onChange = { form = form.copy(options = it) },
        onBack = { preview = false },
    )
    if (pickingDesign) ProfessionalDesignPicker(
        display, onBack = { pickingDesign = false },
        onUse = { propose(form.copy(options = it.templateDefaults())) },
        withBrand = withBrand, examplePresetId = form.presetId, workDefaults = recommendation,
        preserveGrid = customized,
    )
    pending?.let { saved ->
        val next = ReportCreationDraft.restore(saved) ?: return@let
        val keep = { pending = null }
        AlertDialog(
            onDismissRequest = keep,
            title = { Text("Ganti pengaturan laporan?") },
            text = {
                Text(buildString {
                    append("Desain: ${ReportDesignCatalog.resolve(next.options).name} · ${ReportDesignCatalog.grid(next.options).label}.")
                    if (customized && display.displayOptions() != next.options.displayOptions()) {
                        append("\nKepadatan dan tampilan teks akan mengikuti pilihan baru.")
                    }
                    if (form.stagesChanged(next)) {
                        append("\nTahap: " + next.options.displayStages.values.joinToString(" → ") + ".")
                        if (draft?.photos?.any { it.categoryId != null || it.pairId != null } == true) {
                            append("\nPilih ulang tahap dan pasangan. Foto, urutan dan keterangan tetap ada.")
                        }
                    }
                    append("\nJudul, pelanggan, dan lokasi tetap ada.")
                })
            },
            confirmButton = {
                TextButton(onClick = { accept(next) }, modifier = Modifier.testTag("gateway-confirm-change")) {
                    Text("Ganti")
                }
            },
            dismissButton = {
                TextButton(onClick = keep, modifier = Modifier.testTag("gateway-cancel-change")) { Text("Pertahankan") }
            },
        )
    }
}
