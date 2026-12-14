package com.fotolapor.poc.report

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportDraft
import com.fotolapor.poc.report.data.GalleryTrash
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.report.data.AutoLaporRepository
import com.fotolapor.poc.report.data.AutoLaporState
import com.fotolapor.poc.report.data.ReportCreationRequest
import com.fotolapor.poc.report.data.GallerySelection
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.PhotoRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

private val draftSaver = listSaver<BetaPhotoDraft, String>(
    save = { it.savedFields() },
    restore = { BetaPhotoDraft.restore(it) },
)

@Composable
internal fun BetaPhotoGallery(
    photos: List<PhotoEntity>,
    photoRepository: PhotoRepository,
    onImport: () -> Unit,
    onCamera: () -> Unit,
    onShare: (PhotoEntity) -> Unit,
    onCreateProfessionalReport: suspend (ReportCreationRequest) -> Unit,
    busy: Boolean = false,
    message: String? = null,
    session: Int = 0,
    loading: Boolean = false,
    onRetry: () -> Unit = {},
    database: ReportDatabase? = null,
    activeStages: Map<String, String> = emptyMap(),
    activeStageLabel: String? = null,
    onAddToSession: ((List<GallerySelection>) -> Unit)? = null,
    reports: List<ReportDraft> = emptyList(),
    onAttachToReport: ((String, List<GallerySelection>) -> Unit)? = null,
    onShareMany: ((List<PhotoEntity>) -> Unit)? = null,
    reportRepository: AutoLaporRepository? = null,
    reportState: AutoLaporState? = AutoLaporState(),
    onRetryImport: (() -> Unit)? = null,
) {
    // A successful save changes the session even when this tab was not mounted.
    var draft by key(session) { rememberSaveable(stateSaver = draftSaver) { mutableStateOf(BetaPhotoDraft()) } }
    // Back to the selection is not a commit. Retain edits only for this selection
    // session, not for another job after the user deselects every photo.
    var previousSetup by key(session) {
        rememberSaveable { mutableStateOf<ArrayList<String>?>(null) }
    }
    LaunchedEffect(draft.photos.isEmpty()) {
        if (draft.photos.isEmpty()) previousSetup = null
    }
    val lookup = remember(photos) { photos.associateBy { it.id } }
    var filter by rememberSaveable { mutableStateOf(GalleryFilter.ALL) }
    var oldest by rememberSaveable { mutableStateOf(false) }
    var openMenu by remember { mutableStateOf(false) }
    var modal by rememberSaveable { mutableStateOf<String?>(null) }
    var viewerId by rememberSaveable { mutableStateOf<String?>(null) }
    var localNotice by remember { mutableStateOf<String?>(null) }
    var acting by remember { mutableStateOf(false) }
    val filesDir = LocalContext.current.filesDir
    val trash = remember(database, filesDir) { database?.let { GalleryTrash(it, filesDir) } }
    val enabled = !busy && !loading && !acting
    val missing = if (loading) 0 else draft.missingCount(lookup.keys)
    val selected = draft.photos
    val one = selected.singleOrNull()?.let { lookup[it.photoId] }
    val order = remember(selected) { selected.mapIndexed { i, p -> p.photoId to i + 1 }.toMap() }
    var quickIds by remember(photoRepository, photos, filter) { mutableStateOf<Set<String>?>(null) }
    LaunchedEffect(photoRepository, photos, filter) {
        if (filter == GalleryFilter.QUICK) {
            try {
                quickIds = photoRepository.quickCaptureIds()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                localNotice = "Foto Cepat belum dapat difilter. Coba pilih filternya lagi."
                filter = GalleryFilter.ALL
            }
        }
    }
    val findingQuick = filter == GalleryFilter.QUICK && quickIds == null
    val shown = remember(photos, filter, activeStages, if (filter == GalleryFilter.SELECTED) order else null, oldest, quickIds) {
        photos.galleryView(filter, activeStages, order.keys, oldest, quickIds.orEmpty())
    }
    val canUse = enabled && missing == 0 && selected.isNotEmpty() &&
        selected.all { it.caption.orEmpty().length <= BetaPhotoDraft.CAPTION_LIMIT }
    val goBack = { draft = if (draft.editing) draft.copy(editing = false) else BetaPhotoDraft() }
    LaunchedEffect(filter, selected.isEmpty(), onAddToSession == null) {
        if ((filter == GalleryFilter.SELECTED && selected.isEmpty()) ||
            (filter == GalleryFilter.ACTIVE && onAddToSession == null)
        ) filter = GalleryFilter.ALL
    }
    val dismiss = { modal = null }
    if (modal == "attach" && onAttachToReport != null) {
        GalleryReportPicker(reports, selected.size, canUse, dismiss) { id ->
            modal = null
            onAttachToReport(id, draft.plain())
        }
    }
    if (trash != null && (modal == "move" || modal == "trash")) {
        GalleryTrashDialog(
            service = trash,
            moveIds = if (modal == "move") selected.map { it.photoId } else null,
            onDismiss = dismiss, onBusy = { acting = it },
            onRefresh = { moved, notice ->
                localNotice = notice
                if (moved) draft = BetaPhotoDraft()
                onRetry()
            },
        )
    }
    val viewing = viewerId?.let { lookup[it] }
    if (viewing != null) key(viewing.id) {
        GalleryViewer(
            photo = viewing, repository = photoRepository, database = database,
            initialCaption = selected.firstOrNull { it.photoId == viewing.id }?.caption.orEmpty(),
            activeStage = activeStages[viewing.id], enabled = enabled,
            onClose = { viewerId = null },
            onShare = { viewerId = null; localNotice = null; onShare(viewing) },
            onSelect = { caption, create ->
                draft = draft.selectAll(listOf(viewing.id)).caption(viewing.id, caption).copy(editing = create)
                viewerId = null
            },
            onEdited = { copy ->
                draft = draft.annotatedCopy(viewing.id, copy.id)
                oldest = false
                filter = GalleryFilter.ALL
                localNotice = "Salinan anotasi dipilih. Foto asli tetap tersimpan."
                viewerId = null
                onRetry()
            },
        )
    }
    BackHandler(enabled = busy || acting || draft.editing || selected.isNotEmpty()) { if (!busy && !acting) goBack() }

    Column(Modifier.fillMaxSize().testTag("beta-gallery")) {
        if (!enabled || findingQuick) LinearProgressIndicator(Modifier.fillMaxWidth())
        val notice = localNotice ?: message
        if (notice != null && !loading) {
            Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                if (localNotice == null) {
                    BetaNotice(notice, if (enabled && photos.isEmpty() && onRetryImport == null) onRetry else null)
                    if (onRetryImport != null) TextButton(
                        onClick = onRetryImport,
                        enabled = enabled,
                        modifier = Modifier.heightIn(min = 48.dp).testTag("gallery-retry-import"),
                    ) { Text("Ulangi foto yang gagal") }
                }
                else Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(notice, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    IconButton(onClick = { localNotice = null }) { Icon(Icons.Filled.Close, "Tutup pesan") }
                }
            }
        }
        if (draft.editing) {
            if (reportState == null) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                TextButton(onClick = goBack) { Text("Kembali ke pilihan foto") }
            } else if (reportState.failure != null) {
                BetaNotice(reportState.failure) { reportRepository?.retry() }
                TextButton(onClick = goBack) { Text("Kembali ke pilihan foto") }
            } else {
                ReportCreationGateway(
                    repository = reportRepository, state = reportState, actions = rememberAutoActions(),
                    gallery = ReportGalleryInput(
                        draft, lookup, photoRepository, enabled, { draft = it },
                        remember(previousSetup) { previousSetup?.let { ReportCreationDraft.restore(it) } },
                    ),
                    onCancel = { previousSetup = ArrayList(it.saved()); goBack() },
                    onCommit = onCreateProfessionalReport,
                )
            }
            return@Column
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (selected.isNotEmpty()) {
                IconButton(
                    onClick = { draft = BetaPhotoDraft() },
                    enabled = enabled,
                    modifier = Modifier.size(48.dp).testTag("beta-clear"),
                ) {
                    Icon(Icons.Filled.Close, "Batalkan pilihan")
                }
            }
            Text(
                if (selected.isEmpty()) "Foto · ${shown.size}" else "${selected.size} dipilih",
                style = if (selected.isEmpty()) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            TextButton(
                onClick = { localNotice = null; onImport() },
                enabled = enabled,
                modifier = Modifier.heightIn(min = 48.dp).testTag("beta-import"),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Impor")
                    Text("Maks. 50", style = MaterialTheme.typography.labelSmall)
                }
            }
            Box {
                IconButton(enabled = enabled, onClick = { openMenu = true }, modifier = Modifier.testTag("gallery-options")) {
                    Icon(Icons.Filled.MoreVert, "Pilihan galeri")
                }
                DropdownMenu(expanded = openMenu, onDismissRequest = { openMenu = false }) {
                    DropdownMenuItem(
                        text = { Text("Pilih semua · ${shown.size}") },
                        enabled = shown.isNotEmpty(),
                        onClick = { openMenu = false; draft = draft.selectAll(shown.map { it.id }) },
                        modifier = Modifier.testTag("gallery-select-all"),
                    )
                    DropdownMenuItem(
                        text = { Text(if (oldest) "Terbaru dulu" else "Terlama dulu") },
                        onClick = { openMenu = false; oldest = !oldest },
                        modifier = Modifier.testTag("gallery-sort"),
                    )
                    if (selected.isNotEmpty()) {
                        if (onAddToSession != null) DropdownMenuItem(
                            text = { Text("Tambahkan ke sesi" + (activeStageLabel?.let { " · $it" } ?: "")) },
                            enabled = canUse,
                            onClick = { openMenu = false; localNotice = null; onAddToSession(draft.plain()) },
                            modifier = Modifier.testTag("gallery-attach-session"),
                        )
                        if (onAttachToReport != null) DropdownMenuItem(
                            text = { Text("Tambahkan ke laporan") }, enabled = canUse,
                            onClick = { openMenu = false; localNotice = null; modal = "attach" },
                            modifier = Modifier.testTag("gallery-attach-report"),
                        )
                        if (trash != null) DropdownMenuItem(
                            text = { Text("Pindahkan ke sampah", color = MaterialTheme.colorScheme.error) },
                            enabled = enabled && missing == 0,
                            onClick = { openMenu = false; modal = "move" },
                            modifier = Modifier.testTag("gallery-trash-move"),
                        )
                    }
                    if (trash != null) DropdownMenuItem(
                        text = { Text("Sampah") }, onClick = { openMenu = false; modal = "trash" },
                        modifier = Modifier.testTag("gallery-trash-open"),
                    )
                }
            }
        }
        if (photos.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                GalleryFilter.entries.forEach { source ->
                    if (source == GalleryFilter.ACTIVE && onAddToSession == null) return@forEach
                    if (source == GalleryFilter.SELECTED && selected.isEmpty()) return@forEach
                    if (source == GalleryFilter.ANNOTATED && source != filter && photos.none { it.sourceKind == "ANNOTATION" }) return@forEach
                    FilterChip(
                        selected = filter == source, onClick = { localNotice = null; filter = source }, enabled = enabled,
                        label = { Text(source.label) }, modifier = Modifier.testTag("gallery-filter-${source.name}"),
                    )
                }
            }
        }

        if (missing > 0) {
            Box(Modifier.padding(horizontal = 12.dp)) {
                BetaNotice("$missing foto pilihan tidak tersedia. Periksa pilihan sebelum melanjutkan.", onRetry)
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (shown.isNotEmpty()) {
                key(filter, oldest) {
                    BetaPhotoGrid(shown, photoRepository, order, enabled, activeStages, onView = { viewerId = it }) {
                        draft = draft.toggle(it)
                    }
                }
            } else if (enabled && !findingQuick && photos.isNotEmpty()) {
                Column(Modifier.align(Alignment.Center).verticalScroll(rememberScrollState()).padding(16.dp)) {
                    Text("Tidak ada foto di filter ini.", style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { filter = GalleryFilter.ALL }) { Text("Tampilkan semua") }
                }
            } else if (!findingQuick && !loading && !busy && photos.isEmpty() && message == null && missing == 0) {
                Column(
                    Modifier.align(Alignment.Center).verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text("Belum ada foto", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "Ambil foto pertama atau impor dari galeri perangkat.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(
                        onClick = onCamera,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("beta-take-photo"),
                        shape = MaterialTheme.shapes.medium,
                    ) { Text("Ambil foto") }
                }
            }
        }
        if (selected.isNotEmpty()) {
            Surface(color = MaterialTheme.colorScheme.surface) {
                Column {
                    if (selected.size > 50) {
                        Text("Berbagi foto maksimal 50 sekali kirim. Laporan tetap bisa dibuat.",
                            style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 12.dp))
                    }
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (one != null) {
                        OutlinedButton(
                            onClick = { viewerId = one.id }, enabled = enabled,
                            modifier = Modifier.size(52.dp).testTag("gallery-view"),
                            contentPadding = PaddingValues(0.dp), shape = MaterialTheme.shapes.medium,
                        ) { Icon(Icons.Filled.Search, "Lihat foto dan beri anotasi") }
                        OutlinedButton(
                            onClick = { localNotice = null; onShare(one) },
                            enabled = enabled,
                            modifier = Modifier.size(52.dp).testTag("beta-share-photo"),
                            contentPadding = PaddingValues(0.dp),
                            shape = MaterialTheme.shapes.medium,
                        ) { Icon(Icons.Filled.Share, "Bagikan foto") }
                    } else if (onShareMany != null && selected.size in 2..50) {
                        OutlinedButton(
                            onClick = {
                                localNotice = null
                                onShareMany(selected.map { lookup.getValue(it.photoId) })
                            },
                            enabled = enabled && missing == 0,
                            modifier = Modifier.size(52.dp).testTag("gallery-share-many"),
                            contentPadding = PaddingValues(0.dp),
                            shape = MaterialTheme.shapes.medium,
                        ) { Icon(Icons.Filled.Share, "Periksa dan bagikan ${selected.size} foto") }
                    }
                    Button(
                        onClick = { draft = draft.copy(editing = true) },
                        enabled = enabled && missing == 0,
                        modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("beta-create-report"),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Text("Buat laporan", style = MaterialTheme.typography.titleMedium)
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun BetaPhotoGrid(
    photos: List<PhotoEntity>,
    photoRepository: PhotoRepository,
    order: Map<String, Int>,
    enabled: Boolean,
    activeStages: Map<String, String>,
    onView: (String) -> Unit,
    onToggle: (String) -> Unit,
) {
    val indonesia = remember { Locale.forLanguageTag("id-ID") }
    val byDay = remember(photos) {
        val day = SimpleDateFormat("d MMMM yyyy", indonesia)
        photos.groupBy { day.format(Date(it.importedAtEpochMs)) }
    }
    val time = remember { SimpleDateFormat("HH.mm", indonesia) }
    val largeText = LocalDensity.current.fontScale > 1.3f
    LazyVerticalGrid(
        columns = GridCells.Adaptive(if (largeText) 136.dp else 94.dp),
        modifier = Modifier.fillMaxSize().testTag("beta-grid"),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        byDay.forEach { (day, grouped) ->
            item(key = "day-$day", span = { GridItemSpan(maxLineSpan) }) {
                Text(
                    day, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 6.dp).semantics { heading() },
                )
            }
            items(grouped, key = { it.id }) { photo ->
                val number = order[photo.id]
                val origin = photo.galleryOrigin()
                val stage = activeStages[photo.id]?.let(::gallerySessionStageLabel)
                val timestamp = time.format(Date(photo.importedAtEpochMs))
                val shape = MaterialTheme.shapes.small
                val colors = MaterialTheme.colorScheme
                Column(
                    modifier = Modifier.fillMaxWidth().clip(shape)
                        .background(if (number == null) colors.surface else colors.primaryContainer)
                        .testTag("beta-photo-${photo.id}")
                        .combinedClickable(
                            enabled = enabled, role = Role.Checkbox,
                            onClick = { onToggle(photo.id) },
                            onLongClickLabel = "Lihat foto", onLongClick = { onView(photo.id) },
                        )
                        .semantics {
                            toggleableState = ToggleableState(number != null)
                            contentDescription = listOfNotNull(origin, day, timestamp, stage).joinToString(", ")
                            if (number != null) stateDescription = "Dipilih, urutan $number"
                        },
                ) {
                    Box(
                        Modifier.fillMaxWidth().aspectRatio(1f).clip(shape)
                            .then(if (number == null) Modifier else Modifier.border(3.dp, colors.primary, shape)),
                    ) {
                        BetaThumbnail(photo, photoRepository, Modifier.fillMaxSize())
                        Surface(
                            color = if (number == null) colors.surface.copy(alpha = 0.72f) else colors.primary,
                            shape = CircleShape,
                            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                                .border(1.dp, colors.surface, CircleShape).clearAndSetSemantics {},
                        ) {
                            Box(
                                Modifier.sizeIn(minWidth = 24.dp, minHeight = 24.dp).padding(horizontal = 4.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (number != null) {
                                    Text(number.toString(), style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                    Text(
                        "${stage ?: origin} · $timestamp", style = MaterialTheme.typography.labelSmall,
                        color = if (number == null) colors.onSurfaceVariant else colors.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp).clearAndSetSemantics {},
                    )
                }
            }
        }
    }
}

// Bound concurrent decodes even while lazy prefetching. Use the repository's historical,
// privacy-aware sampled derivative, not the original path or the current watermark defaults.
private val thumbnailSlots = Semaphore(2)
private data class TileImage(val bitmap: ImageBitmap?)

@Composable
internal fun BetaThumbnail(
    photo: PhotoEntity, repository: PhotoRepository, modifier: Modifier,
    contentScale: ContentScale = ContentScale.Crop,
) {
    val image by produceState<TileImage?>(null, photo, repository) {
        value = null
        value = try {
            thumbnailSlots.withPermit { TileImage(repository.thumbnail(photo)?.asImageBitmap()) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            TileImage(null)
        }
    }
    Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        val bitmap = image?.bitmap
        if (bitmap != null) {
            Image(bitmap, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = contentScale)
        } else if (image != null) {
            Text(
                "Tak terbaca", style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(4.dp),
            )
        }
    }
}
