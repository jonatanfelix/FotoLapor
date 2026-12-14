package com.fotolapor.poc.report

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.report.data.ComparisonReview
import com.fotolapor.poc.report.data.GallerySelection
import com.fotolapor.poc.report.data.PAIR_STAGES
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.PhotoRepository
import kotlinx.coroutines.CancellationException

internal enum class CaptureSides { LOADING, READY, FAILED }

/** Seed only unassigned sides from the shutter record, never from the list position. */
@Composable
internal fun rememberCaptureSides(
    draft: BetaPhotoDraft,
    photos: PhotoRepository,
    onChange: (BetaPhotoDraft) -> Unit,
): CaptureSides {
    val ids = if (draft.family == GalleryFamily.COMPARISON) draft.photos.map { it.photoId }.sorted() else emptyList()
    val latest by rememberUpdatedState(draft)
    val change by rememberUpdatedState(onChange)
    var state by remember(photos, ids) {
        mutableStateOf(if (ids.isEmpty()) CaptureSides.READY else CaptureSides.LOADING)
    }
    LaunchedEffect(photos, ids) {
        if (ids.isEmpty()) return@LaunchedEffect
        val origins = try {
            photos.originalCameraSides(ids)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            state = CaptureSides.FAILED
            return@LaunchedEffect
        }
        val updated = latest.withCaptureStages(origins)
        if (updated != latest) change(updated)
        state = CaptureSides.READY
    }
    return state
}

@Composable
internal fun GalleryPairSummary(pairing: ComparisonReview, origins: CaptureSides, stages: Map<String, String> = PAIR_STAGES) {
    Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (origins == CaptureSides.LOADING) {
            Text("Memeriksa tahap foto…")
            return@Column
        }
        Text(pairing.summary, style = MaterialTheme.typography.titleSmall, modifier = Modifier.testTag("gallery-pair-counts"))
        if (origins == CaptureSides.FAILED) Text("Tahap dari kamera tidak terbaca. Periksa tiap foto secara manual.")
        if (pairing.unclassified > 0) Text(
            if ("PROCESS" in stages) "Tentukan tahap untuk ${pairing.unclassified} foto. ${stages.getValue("PROCESS")} tidak dipasangkan."
            else "Pilih Sebelum atau Sesudah untuk ${pairing.unclassified} foto.",
        )
        if (pairing.unmatched > 0) {
            Text(pairing.warning)
            Text("Foto tanpa pasangan tetap tampil terpisah di PDF.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
internal fun GalleryPairControls(
    draft: BetaPhotoDraft,
    choice: GallerySelection,
    pairing: ComparisonReview,
    lookup: Map<String, PhotoEntity>,
    photos: PhotoRepository,
    enabled: Boolean,
    onChange: (BetaPhotoDraft) -> Unit,
    stages: Map<String, String> = PAIR_STAGES,
) {
    val focus = LocalFocusManager.current
    val id = choice.photoId
    val stage = choice.categoryId
    val partner = pairing.partners[id]
    var choosing by remember(id, stage) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        stages.forEach { (side, name) ->
            FilterChip(
                selected = stage == side,
                onClick = { focus.clearFocus(); onChange(draft.stage(id, side, stages.keys)) },
                enabled = enabled,
                label = { Text(name) },
                modifier = Modifier.heightIn(min = 48.dp).weight(1f).testTag("gallery-stage-$id-$side"),
            )
        }
    }
    if (stage !in PAIR_STAGES) return
    val paired = partner?.let(lookup::get)
    if (partner != null) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (paired != null) BetaThumbnail(paired, photos, Modifier.size(54.dp), contentScale = ContentScale.Fit)
            Text("Pasangan: foto ${draft.photos.indexOfFirst { it.photoId == partner } + 1}")
        }
        TextButton(
            onClick = { onChange(draft.unpair(id)) },
            enabled = enabled,
            modifier = Modifier.heightIn(min = 48.dp).testTag("gallery-unpair-$id"),
        ) { Text("Lepas pasangan") }
    } else {
        Text("Belum berpasangan", style = MaterialTheme.typography.bodySmall)
    }
    val opposite = if (stage == "BEFORE") "AFTER" else "BEFORE"
    val options = draft.photos.withIndex().filter { (_, item) ->
        item.categoryId == opposite && item.pairId == null && item.photoId in lookup
    }
    if (options.isEmpty()) return
    TextButton(
        onClick = { focus.clearFocus(); choosing = true },
        enabled = enabled,
        modifier = Modifier.heightIn(min = 48.dp).testTag("gallery-choose-pair-$id"),
    ) { Text(if (partner == null) "Pilih pasangan" else "Ganti pasangan") }
    if (choosing) AlertDialog(
        onDismissRequest = { choosing = false },
        title = { Text("Pilih foto ${galleryStageName(opposite)}") },
        text = {
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = 320.dp)) {
                items(options, key = { it.value.photoId }) { (index, other) ->
                    TextButton(
                        onClick = { choosing = false; onChange(draft.pair(id, other.photoId)) },
                        modifier = Modifier.fillMaxWidth().testTag("gallery-pair-$id-${other.photoId}"),
                        enabled = enabled,
                    ) {
                        BetaThumbnail(lookup.getValue(other.photoId), photos, Modifier.size(72.dp), contentScale = ContentScale.Fit)
                        Text("Foto ${index + 1}", modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { choosing = false }) { Text("Batal") } },
    )
}

/** Exactly two unknown photos may be explicitly assigned together after visual review. */
@Composable
internal fun ConfirmGalleryPair(
    draft: BetaPhotoDraft,
    lookup: Map<String, PhotoEntity>,
    photos: PhotoRepository,
    enabled: Boolean,
    onChange: (BetaPhotoDraft) -> Unit,
) {
    val focus = LocalFocusManager.current
    val (before, after) = draft.photos.map { it.photoId }
    var checking by remember(before, after) { mutableStateOf(false) }
    val available = enabled && before in lookup && after in lookup
    TextButton(
        onClick = { focus.clearFocus(); checking = true },
        enabled = available,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("gallery-check-pairs"),
    ) { Text("Periksa satu pasangan") }
    if (checking && available) AlertDialog(
        onDismissRequest = { checking = false },
        title = { Text("Tetapkan tahap dan pasangan?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(before to "1 · Sebelum", after to "2 · Sesudah").forEach { (id, label) ->
                        Column(Modifier.weight(1f)) {
                            BetaThumbnail(lookup.getValue(id), photos, Modifier.fillMaxWidth().aspectRatio(1f), contentScale = ContentScale.Fit)
                            Text(label, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
                Text("Jika bukan pasangan, kembali dan pilih tahap masing-masing.")
            }
        },
        confirmButton = { TextButton(
            onClick = { checking = false; onChange(draft.confirmSinglePair(before, after)) },
            modifier = Modifier.heightIn(min = 48.dp).testTag("gallery-confirm-pairs"),
        ) { Text("Pasangkan 1 dan 2") } },
        dismissButton = { TextButton(onClick = { checking = false }) { Text("Kembali") } },
    )
}
