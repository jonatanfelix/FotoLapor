package com.fotolapor.poc.report

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fotolapor.poc.report.data.AutoLaporSnapshot
import com.fotolapor.poc.report.data.PAIR_FORMAT
import com.fotolapor.poc.report.data.ReportDesign
import com.fotolapor.poc.report.data.ReportDesignCatalog
import com.fotolapor.poc.report.data.ReportGrid
import com.fotolapor.poc.report.data.ReportLayoutOptions
import com.fotolapor.poc.report.data.withDisplay

/** Family → visual choices → full-page example. Back never commits a partially edited design. */
@Composable
internal fun ProfessionalDesignPicker(
    options: AutoLaporSnapshot,
    onBack: () -> Unit,
    onUse: (AutoLaporSnapshot) -> Unit,
    lockFamily: Boolean = false,
    previewFirst: Boolean = false,
    withBrand: Boolean = true,
    examplePresetId: String? = null,
    preserveGrid: Boolean = false,
    workDefaults: AutoLaporSnapshot? = null,
) {
    val position = rememberSaveableStateHolder()
    var familyId by rememberSaveable { mutableStateOf(if (lockFamily || previewFirst) options.templateId else "") }
    var designId by rememberSaveable {
        mutableStateOf(if (previewFirst) ReportDesignCatalog.resolve(options).id else "")
    }
    var gridId by rememberSaveable {
        mutableStateOf(if (previewFirst) ReportDesignCatalog.grid(options).name else "")
    }
    var displayKey by rememberSaveable { mutableStateOf<String?>(null) }
    val family = GalleryFamily.entries.find { it.templateId == familyId }
    val design = ReportDesignCatalog.forFamily(familyId).find { it.id == designId }
    fun back() {
        when {
            design != null && !previewFirst -> { designId = ""; gridId = ""; displayKey = null }
            family != null && !lockFamily && !previewFirst -> familyId = ""
            else -> onBack()
        }
    }
    FullDocumentDialog(::back) {
        when {
            family == null -> position.SaveableStateProvider("families") {
                FamilyCards(options, ::back, withBrand, examplePresetId) { familyId = it.templateId }
            }
            design == null -> position.SaveableStateProvider(family.templateId) {
                DesignCards(options, family, ::back, withBrand, examplePresetId, preserveGrid, workDefaults) { choice ->
                    designId = choice.designId
                    gridId = choice.gridId
                }
            }
            else -> {
                val grid = design.grids.find { it.name == gridId } ?: design.defaultGrid
                val selected = if (design.id == options.designId && grid.name == options.gridId) options
                    else ReportDesignCatalog.apply(options, design, grid)
                val resolved = selected.withWorkStages(workDefaults)
                DesignSampleViewer(
                    options = displayKey?.let { resolved.withDisplay(ReportLayoutOptions.decode(it)) } ?: resolved,
                    onDisplay = { displayKey = it.encode() },
                    onBack = ::back, onGrid = { gridId = it.name }, onUse = onUse, withBrand = withBrand,
                    examplePresetId = examplePresetId,
                )
            }
        }
    }
}

// A work preset may have its own stages (and order). Restore these if a user
// switches back to that family, never substitute default names for those stages.
private fun AutoLaporSnapshot.withWorkStages(work: AutoLaporSnapshot?): AutoLaporSnapshot =
    if (work != null && templateId == work.templateId) copy(stages = work.stages) else this

/** Live edits apply to the local creation form only. Back keeps the selected grid,
 * density and text; it cannot change an existing report or the preset catalog. */
@Composable
internal fun ProfessionalDesignEditPreview(
    options: AutoLaporSnapshot, withBrand: Boolean, examplePresetId: String?,
    onChange: (AutoLaporSnapshot) -> Unit, onBack: () -> Unit,
    onUse: (AutoLaporSnapshot) -> Unit = { onBack() },
) {
    FullDocumentDialog(onBack) {
        DesignSampleViewer(
            options, onBack = onBack,
            onGrid = { onChange(ReportDesignCatalog.apply(options, ReportDesignCatalog.resolve(options), it)) },
            onDisplay = { onChange(options.withDisplay(it)) },
            onUse = onUse, withBrand = withBrand, examplePresetId = examplePresetId,
        )
    }
}

@Composable
internal fun ProfessionalDesignReadOnlyPreview(
    options: AutoLaporSnapshot, withBrand: Boolean = true, examplePresetId: String? = null, onBack: () -> Unit,
) {
    FullDocumentDialog(onBack) {
        DesignSampleViewer(options = options, onBack = onBack, withBrand = withBrand, examplePresetId = examplePresetId)
    }
}

@Composable
internal fun FullDocumentDialog(onBack: () -> Unit, content: @Composable () -> Unit) {
    Dialog(onDismissRequest = onBack, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) { content() }
        }
    }
}

@Composable
internal fun DesignHeading(title: String, secondary: String, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(end = 12.dp).heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(48.dp).testTag("design-back")) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali")
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() }, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(secondary, modifier = Modifier.testTag("design-subtitle"),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun FamilyCards(
    options: AutoLaporSnapshot, onBack: () -> Unit, withBrand: Boolean, examplePresetId: String?,
    choose: (GalleryFamily) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        DesignHeading("Jenis laporan", "Pilih jenis, lalu lihat contoh desain", onBack)
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f).testTag("design-families"),
            contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(GalleryFamily.entries, key = { it.name }) { family ->
                val initial = ReportDesignCatalog.resolve(AutoLaporSnapshot(templateId = family.templateId))
                val example = ReportDesignCatalog.apply(options, initial)
                Surface(
                    onClick = { choose(family) }, shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth().testTag("gallery-family-${family.name}"),
                ) {
                    Row(
                        Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ProfessionalDesignExample(example, Modifier.width(90.dp).height(128.dp), withBrand,
                            examplePresetId = examplePresetId)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(family.label, style = MaterialTheme.typography.titleMedium)
                            Text(
                                when (family) {
                                    GalleryFamily.GENERAL -> "Susun kumpulan foto beserta keterangannya."
                                    GalleryFamily.COMPARISON -> "Bandingkan dua kondisi untuk setiap titik."
                                    GalleryFamily.INSPECTION -> "Catat kondisi, temuan, dan tindakan."
                                },
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "${ReportDesignCatalog.forFamily(family.templateId).size} desain",
                                    style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                                )
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, null,
                                    Modifier.padding(start = 6.dp).size(16.dp), tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DesignCards(
    options: AutoLaporSnapshot, family: GalleryFamily, onBack: () -> Unit, withBrand: Boolean,
    examplePresetId: String?, preserveGrid: Boolean, workDefaults: AutoLaporSnapshot?,
    choose: (AutoLaporSnapshot) -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        DesignHeading("Pilih desain", "Contoh · ${family.label}", onBack)
        Text(
            if (family.templateId == PAIR_FORMAT) "Hingga 8 pasang per halaman. Setiap pasangan tetap bersama."
            else "Pilih 1 foto hingga 4 kolom × 4 baris per halaman.",
            Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyVerticalGrid(
            columns = GridCells.Adaptive(if (LocalDensity.current.fontScale > 1.35f) 224.dp else 142.dp),
            modifier = Modifier.fillMaxWidth().weight(1f).testTag("design-list"),
            contentPadding = PaddingValues(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(ReportDesignCatalog.forFamily(family.templateId), key = { it.id }) { design ->
                val current = options.designId == design.id
                val retained = if (preserveGrid) ReportDesignCatalog.grid(options).takeIf { it in design.grids } else null
                val choice = if (current) options else ReportDesignCatalog.apply(
                    options, design, retained ?: design.defaultGrid,
                ).withWorkStages(workDefaults)
                Surface(
                    onClick = { choose(choice) }, shape = MaterialTheme.shapes.large,
                    color = if (current) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth().testTag("design-card-${design.id}"),
                ) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        ProfessionalDesignExample(choice, Modifier.fillMaxWidth().aspectRatio(0.73f), withBrand,
                            examplePresetId = examplePresetId)
                        Text(design.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            (if (current) "Dipilih · " else "") + ReportDesignCatalog.grid(choice).label,
                            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                        )
                        Text(design.summary, style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun DesignSampleViewer(
    options: AutoLaporSnapshot,
    onBack: () -> Unit,
    onGrid: ((ReportGrid) -> Unit)? = null,
    onDisplay: ((ReportLayoutOptions) -> Unit)? = null,
    onUse: ((AutoLaporSnapshot) -> Unit)? = null,
    withBrand: Boolean = true,
    examplePresetId: String? = null,
) {
    val design = ReportDesignCatalog.resolve(options)
    var page by rememberSaveable(options.designId, options.gridId, options.layout?.encode()) { mutableIntStateOf(0) }
    var retry by rememberSaveable { mutableIntStateOf(0) }
    var grids by rememberSaveable { mutableStateOf(false) }
    val sample = rememberReportSample(options, retry, withBrand, examplePresetId = examplePresetId)
    Column(Modifier.fillMaxSize().padding(horizontal = 8.dp)) {
        DesignHeading("Preview · Contoh", if (options.designId.isEmpty()) "Format awal" else design.name, onBack)
        when (sample) {
            is ReportSample.Ready -> {
                val pages = sample.plan.pages
                val index = page.coerceIn(0, pages.lastIndex)
                DocumentPageViewport(
                    pages[index], sample.images, sample.photos, index, pages.size,
                    onPage = { page = it }, description = "Contoh ${design.name}, halaman ${index + 1} dari ${pages.size}",
                    tag = "design-preview", modifier = Modifier.fillMaxWidth().weight(1f),
                )
            }
            ReportSample.Loading -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            ReportSample.Unavailable -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Contoh belum bisa dimuat.")
                    OutlinedButton({ retry++ }) { Text("Coba lagi") }
                }
            }
        }
        if (onGrid != null && onUse != null) {
            Row(
                Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = { grids = true }, contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("design-grid-open"),
                ) {
                    Text("Grid · ${ReportDesignCatalog.grid(options).label}", modifier = Modifier.weight(1f, fill = false))
                    Icon(Icons.Filled.KeyboardArrowDown, "Atur grid", Modifier.size(20.dp))
                }
                Button(
                    onClick = { onUse(options) }, enabled = sample is ReportSample.Ready,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1.2f).heightIn(min = 52.dp).testTag("design-use"),
                ) { Text("Gunakan desain") }
            }
            if (grids) {
                Dialog(onDismissRequest = { grids = false }) {
                    Surface(shape = MaterialTheme.shapes.large) {
                        Column(Modifier.verticalScroll(rememberScrollState()).padding(18.dp)) {
                            ProfessionalGridOptions(options, onGrid)
                            if (onDisplay != null) ReportDisplayControls(options, onDisplay)
                            Button(
                                onClick = { grids = false },
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("design-grid-done"),
                            ) { Text("Lihat preview") }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProfessionalGridOptions(options: AutoLaporSnapshot, onGrid: (ReportGrid) -> Unit) {
    val design = ReportDesignCatalog.resolve(options)
    val pair = options.templateId == PAIR_FORMAT
    val selected = ReportDesignCatalog.grid(options)
    Text(if (pair) "Pasangan per halaman" else "Foto per halaman", style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        design.grids.forEach { grid ->
            FilterChip(
                selected = options.gridId.isNotBlank() && selected == grid,
                onClick = { onGrid(grid) },
                leadingIcon = { GridGlyph(design, grid) },
                label = { Text(grid.label) },
                modifier = Modifier.heightIn(min = 48.dp).testTag("design-grid-${grid.name}"),
            )
        }
    }
    if (options.gridId.isNotBlank()) {
        val columns = if (design.id == "pair.vertical" && selected == ReportGrid.PAIR_1) 1 else selected.columns
        Text(
            "$columns kolom × ${selected.count / columns} baris · maks. ${selected.count} foto",
            Modifier.testTag("design-dimensions"), style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    val guide = when {
        options.gridId.isBlank() -> "Susunan otomatis lama. Memilih grid akan memakai desain ${design.name}."
        design.id == "pair.vertical" && selected == ReportGrid.PAIR_1 -> "Sebelum di atas dan sesudah di bawah."
        selected.recommendation.isNotEmpty() -> selected.recommendation
        pair -> "Setiap pasangan tetap satu baris."
        else -> "Batas maksimum. Keterangan panjang dapat berlanjut di halaman berikutnya."
    }
    Text(
        if (selected.count >= 9) "$guide Jika tidak muat, foto atau teks berlanjut di halaman berikutnya." else guide,
        Modifier.padding(vertical = 6.dp), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun GridGlyph(design: ReportDesign, grid: ReportGrid) {
    val color = MaterialTheme.colorScheme.primary
    val columns = if (design.id == "pair.vertical" && grid == ReportGrid.PAIR_1) 1 else grid.columns
    val rows = grid.count / columns
    Canvas(Modifier.size(20.dp)) {
        val gap = 1.5.dp.toPx()
        val width = (size.width - gap * (columns - 1)) / columns
        val height = (size.height - gap * (rows - 1)) / rows
        repeat(grid.count) { index ->
            drawRoundRect(
                color, Offset(index % columns * (width + gap), index / columns * (height + gap)),
                Size(width, height), CornerRadius(1.dp.toPx()),
            )
        }
    }
}
