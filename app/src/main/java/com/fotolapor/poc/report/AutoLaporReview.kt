@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.fotolapor.poc.report

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.report.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.activity.compose.BackHandler

/** One draft, from first shutter to final review. No duplicate report or reselection step. */
@Composable
internal fun AutoLaporReview(
    repository: AutoLaporRepository,
    state: AutoLaporState,
    reportId: String,
    photoRepository: PhotoRepository,
    onBack: () -> Unit,
    onCamera: () -> Unit,
    onPreview: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val actions = rememberAutoActions()
    var current by remember(reportId) { mutableStateOf<AutoLaporSession?>(null) }
    var retry by remember(reportId) { mutableIntStateOf(0) }
    var failure by remember(reportId) { mutableStateOf(false) }
    var confirm by rememberSaveable(reportId) { mutableStateOf<Int?>(null) }
    var edit by rememberSaveable(reportId) { mutableStateOf<String?>(null) }
    var info by rememberSaveable(reportId) { mutableStateOf(false) }
    var preset by rememberSaveable(reportId) { mutableStateOf(false) }
    LaunchedEffect(repository, reportId, retry) {
        failure = false
        try {
            repository.watch(reportId).collect { current = it }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) { failure = true }
    }
    BackHandler { if (!actions.busy) onBack() }
    val type = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack, enabled = !actions.busy,
                modifier = Modifier.heightIn(min = 48.dp).testTag("auto-review-back")) { Text("Kembali") }
            Text("Periksa laporan", style = type.titleMedium,
                modifier = Modifier.weight(1f).semantics { heading() })
            if (!failure && current?.active == true) TextButton(
                onClick = { actions.run { repository.pause(reportId); onBack() } },
                enabled = !actions.busy,
                modifier = Modifier.heightIn(min = 48.dp).testTag("auto-pause"),
            ) { Text("Jeda") }
        }
        val job = current
        if (failure) {
            BetaNotice("Pekerjaan belum bisa dibaca.", onRetry = { retry++ })
            return@Column
        }
        if (job == null) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
            return@Column
        }
        val photos = job.photos
        val active = job.active
        val editable = active && !actions.busy
        val title = job.report.title
        val missing = job.missing.joinToString(", ")
        val warning = listOfNotNull(
            if (missing.isNotBlank()) "Belum ada foto: $missing." else null,
            job.pairing?.warning?.takeIf { it.isNotBlank() },
            job.pairing?.unclassified?.takeIf { it > 0 }?.let { "$it foto belum ditandai Sebelum atau Sesudah." },
        ).joinToString(" ")
        fun finish(accept: Boolean, expected: Int) {
            actions.run("Dokumentasi belum selesai. Coba lagi.") {
                val id = repository.finish(reportId, accept, expected)
                confirm = null
                onPreview(id)
            }
        }
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f).testTag("auto-review-list"),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "summary") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(shape = MaterialTheme.shapes.large, color = colors.primaryContainer) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text("${job.status}  ·  ${job.row.presetName}", style = type.labelLarge)
                            Text(title, style = type.headlineSmall)
                            val details = listOfNotNull(
                                job.options.customer.takeIf { it.isNotBlank() }, job.report.locationText,
                                job.report.jobDate, job.report.staffName.takeUnless { it == "-" },
                                job.options.company.takeIf { it.isNotBlank() },
                            )
                            Text(details.joinToString("  ·  "), style = type.bodyMedium)
                            Text(job.options.displayStages.entries.joinToString("  /  ") { (key, name) ->
                                "$name ${job.counts[key]}"
                            }, style = type.labelLarge, modifier = Modifier.testTag("auto-counts"))
                        }
                    }
                    if (warning.isNotEmpty()) BetaNotice(warning)
                    if (job.pairing != null && photos.isNotEmpty()) {
                        Text("${job.pairing.completeCount} pasangan", style = type.titleSmall,
                            modifier = Modifier.testTag("auto-pair-counts"))
                        if (job.unmatched > 0) {
                            Text(if (active) "Ketuk foto untuk memilih pasangan. Jeda untuk menyimpan draf, atau lanjutkan dengan foto terpisah di PDF."
                                else "Foto tanpa pasangan tampil terpisah di PDF.", style = type.bodySmall)
                        }
                    }
                    if (job.pendingCount > 0) {
                        BetaNotice("${job.pendingCount} foto masih diproses. Tunggu sebelum menyelesaikan.")
                    }
                    if (!active && state.active != null && state.active.report.id != reportId) {
                        BetaNotice("Jeda “${state.active.report.title}” sebelum melanjutkan pekerjaan ini.")
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (active) OutlinedButton(
                            onClick = { info = true }, enabled = editable,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("auto-work-info"),
                        ) { Text("Info & desain PDF") }
                        if (job.completed || active) TextButton(
                            onClick = { preset = true }, enabled = !actions.busy,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("auto-save-format"),
                        ) { Text("Simpan sebagai preset") }
                        if (job.completed) TextButton(
                            onClick = { actions.run { repository.resume(reportId) } },
                            enabled = !actions.busy && state.active == null,
                            modifier = Modifier.heightIn(min = 48.dp).testTag("auto-revise"),
                        ) { Text("Revisi laporan") }
                    }
                    Text("${photos.size} foto", style = type.titleMedium)
                    if (photos.isEmpty()) Text("Ambil foto di Kamera atau tambahkan dari Foto.", style = type.bodyMedium)
                }
            }
            itemsIndexed(photos, key = { _, photo -> photo.id }) { index, photo ->
                Surface(shape = MaterialTheme.shapes.medium, color = colors.surfaceContainerLow) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 78.dp).testTag("auto-edit-$index")
                            .clickable(role = Role.Button, enabled = !actions.busy) { edit = photo.id }
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        BetaThumbnail(photo, photoRepository, Modifier.size(66.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            val partnerId = job.pairing?.partners?.get(photo.id)
                            val partner = if (partnerId != null) photos.indexOfFirst { it.id == partnerId } else -1
                            val label = when {
                                partner >= 0 -> " · Pasangan: foto ${partner + 1}"
                                job.pairing == null -> ""
                                job.pairing.isSide(photo.categoryId) -> " · Belum berpasangan"
                                job.pairing.needsClassification(photo.categoryId) -> " · Tahap belum dipilih"
                                else -> ""
                            }
                            Text(
                                "${index + 1} · ${job.stages[photo.id]}$label",
                                style = type.titleSmall,
                            )
                            Text(
                                photo.caption?.takeIf { it.isNotBlank() } ?: if (active) "Tambah keterangan (opsional)" else "Lihat foto",
                                style = type.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                                color = colors.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider()
        actions.message?.let { BetaNotice(it) }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (job.completed) Button(
                onClick = { onPreview(reportId) }, enabled = !actions.busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("auto-preview"),
            ) { Text("Lihat laporan terbaru") }
            else if (!active) Button(
                onClick = { actions.run { repository.resume(reportId); onCamera() } },
                enabled = !actions.busy && state.active == null,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("auto-resume"),
            ) { Text("Lanjutkan di kamera") }
            else {
                OutlinedButton(
                    onClick = onCamera, enabled = editable,
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp).testTag("auto-more-photos"),
                ) { Text("Kamera") }
                Button(
                    onClick = {
                        if (warning.isNotEmpty()) confirm = job.report.revision
                        else finish(false, job.report.revision)
                    },
                    enabled = editable && photos.isNotEmpty() && job.pendingCount == 0,
                    modifier = Modifier.weight(1.7f).heightIn(min = 52.dp).testTag("auto-complete"),
                ) { Text(if (actions.busy) "Menyimpan…" else "Selesai & lihat PDF") }
            }
        }
        confirm?.let { revision ->
            AlertDialog(
                onDismissRequest = { confirm = null },
                title = { Text("Lanjut tanpa melengkapi?") },
                text = { Text(warning.ifEmpty { "Isi pekerjaan telah berubah. Periksa kembali." }) },
                confirmButton = { TextButton(
                    onClick = { confirm = null; finish(true, revision) },
                    modifier = Modifier.heightIn(min = 48.dp).testTag("auto-confirm-incomplete"),
                ) { Text("Tetap lanjut") } },
                dismissButton = { TextButton(onClick = { confirm = null }) { Text("Periksa lagi") } },
            )
        }
        edit?.let { id ->
            val photo = photos.find { it.id == id }
            if (photo != null) key(id) {
                AutoPhotoEditor(repository, photoRepository, job, photo) { edit = null }
            }
        }
        if (info && active) AutoWorkInfo(repository, job, photoRepository, state.profile) { info = false }
        if (preset) AutoPresetSheet(
            AutoLaporPreset(
                "", "", "", job.options.templateDefaults().copy(footerNote = ""),
                useProfile = job.row.profileVersion > 0, suggestions = job.row.suggestions,
            ),
            repository,
        ) { preset = false }
    }
}
