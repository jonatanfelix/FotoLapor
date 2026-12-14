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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale

@Composable
internal fun AutoPhotoEditor(
    repository: AutoLaporRepository, photos: PhotoRepository, job: AutoLaporSession,
    photo: PhotoEntity, close: () -> Unit,
) {
    val actions = rememberAutoActions()
    val expected by rememberSaveable { mutableIntStateOf(job.report.revision) }
    val index = job.photos.indexOfFirst { it.id == photo.id }
    val id = job.report.id
    var caption by rememberSaveable { mutableStateOf(photo.caption.orEmpty()) }
    var stage by rememberSaveable { mutableStateOf(photo.categoryId) }
    var unpair by rememberSaveable { mutableStateOf(false) }
    var confirmUnlink by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    var choose by rememberSaveable { mutableStateOf(false) }
    val dirty = caption != photo.caption.orEmpty() || stage != photo.categoryId || selected != null || unpair
    val pairMode = (job.options.templateId == PAIR_FORMAT || photo.pairId != null) &&
        (stage == "BEFORE" || stage == "AFTER")
    val partner = job.photos.singleOrNull {
        !photo.pairId.isNullOrBlank() && it.pairId == photo.pairId && it.id != photo.id &&
            setOf(it.categoryId, photo.categoryId) == setOf("BEFORE", "AFTER")
    }
    AutoSheet(
        "Foto ${index + 1} dari ${job.photos.size}", if (job.active) "Simpan" else "Tutup",
        "auto-photo-save", actions, close,
        onSave = {
            if (job.active && dirty) actions.run {
                repository.updatePhoto(id, expected, photo.id, caption, stage, selected, unpair)
                close()
            } else close()
        },
    ) {
        if (job.active) {
            AutoField(caption, "Keterangan (opsional)", "auto-caption", 2000, multiline = true) { caption = it }
            if (caption.isNotEmpty()) TextButton(
                onClick = { caption = "" },
                modifier = Modifier.heightIn(min = 48.dp).testTag("auto-caption-clear"),
            ) { Text("Hapus keterangan") }
            if (job.suggestions.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    job.suggestions.forEach { option ->
                        SuggestionChip(
                            onClick = { caption = (caption.trimEnd() + " " + option).trimStart().take(2000) },
                            label = { Text(option) }, modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                job.options.displayStages.forEach { (key, name) ->
                    FilterChip(
                        selected = key == stage,
                        onClick = {
                            stage = key
                            selected = null
                            choose = false
                            unpair = photo.pairId != null && key != photo.categoryId
                        },
                        label = { Text(name) },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("auto-photo-${key.lowercase()}"),
                    )
                }
            }
            if (stage != photo.categoryId) Text(
                "Tahap laporan berubah. Cap asli foto tetap sama." + if (unpair) " Pasangan lama akan dilepas." else "",
                style = MaterialTheme.typography.bodySmall,
            )
            if (pairMode) {
                if (photo.pairId != null && partner == null && !unpair) {
                    TextButton(onClick = { unpair = true }, modifier = Modifier.heightIn(min = 48.dp).testTag("auto-release-pair")) {
                        Text("Lepas tautan yang tidak lengkap")
                    }
                } else if (partner != null && !unpair) {
                    val number = job.photos.indexOfFirst { it.id == partner.id } + 1
                    TextButton(onClick = { unpair = true }, modifier = Modifier.heightIn(min = 48.dp).testTag("auto-release-pair")) {
                        Text("Lepas pasangan dengan foto $number")
                    }
                } else {
                    val number = job.photos.indexOfFirst { it.id == selected } + 1
                    OutlinedButton(
                        onClick = { choose = !choose },
                        modifier = Modifier.heightIn(min = 48.dp).testTag("auto-choose-pair"),
                    ) { Text(if (number > 0) "Pasangan: foto $number" else "Pilih pasangan") }
                    if (choose) {
                        val candidates = job.photos.withIndex().filter { (_, candidate) ->
                            candidate.id != photo.id && candidate.pairId == null &&
                                candidate.categoryId == if (stage == "BEFORE") "AFTER" else "BEFORE"
                        }
                        if (candidates.isEmpty()) Text("Belum ada foto pasangan yang tersedia.")
                        else LazyColumn(
                            Modifier.fillMaxWidth().heightIn(max = 190.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            itemsIndexed(candidates, key = { _, target -> target.value.id }) { _, item ->
                                Row(
                                    Modifier.fillMaxWidth().clickable(role = Role.Button) {
                                        selected = item.value.id
                                        choose = false
                                    }.testTag("auto-pair-${item.index}").padding(4.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    BetaThumbnail(item.value, photos, Modifier.size(54.dp))
                                    Text("Foto ${item.index + 1} · ${job.stages[item.value.id]}")
                                }
                            }
                        }
                    }
                }
            }
        } else {
            Text(job.stages[photo.id].orEmpty(), style = MaterialTheme.typography.labelLarge)
            Text(photo.caption ?: "Tanpa keterangan")
        }
        AutoProofImage(photo, photos)
        if (job.active) {
            OutlinedButton(
                onClick = { confirmUnlink = true }, enabled = !actions.busy,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("auto-unlink"),
            ) { Text("Keluarkan dari laporan") }
            if (confirmUnlink) {
                AlertDialog(
                    onDismissRequest = { confirmUnlink = false },
                    title = { Text("Keluarkan foto ${index + 1} dari laporan?") },
                    text = {
                        Text(
                            "Foto asli tetap di Foto. Laporan lain tidak berubah." +
                                (if (photo.pairId != null) " Pasangan dilepas, foto satunya tetap di laporan." else "") +
                                (if (dirty) " Perubahan yang belum disimpan akan hilang." else ""),
                        )
                    },
                    dismissButton = {
                        TextButton(onClick = { confirmUnlink = false },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("auto-unlink-cancel")) { Text("Batal") }
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                confirmUnlink = false
                                actions.run("Foto belum dikeluarkan. Coba lagi.") {
                                    repository.unlink(id, expected, photo.id)
                                    close()
                                }
                            },
                            modifier = Modifier.heightIn(min = 48.dp).testTag("auto-unlink-confirm"),
                        ) { Text("Keluarkan") }
                    },
                )
            }
            val up = job.shifted(photo.id, -1) != null
            val down = job.shifted(photo.id, 1) != null
            if (up || down) {
                Text(if (dirty) "Simpan perubahan sebelum menggeser." else
                    if (photo.pairId == null) "Urutan dalam tahap" else "Urutan pasangan",
                    style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(-1 to "Naik", 1 to "Turun").forEach { (direction, text) ->
                        OutlinedButton(
                            onClick = { actions.run { repository.move(id, expected, photo.id, direction); close() } },
                            enabled = !dirty && !actions.busy && (if (direction < 0) up else down),
                            modifier = Modifier.heightIn(min = 48.dp).testTag("auto-move-$direction"),
                        ) { Text(text) }
                    }
                }
            }
        }
    }
}

@Composable
private fun AutoProofImage(photo: PhotoEntity, photos: PhotoRepository) {
    var loaded by remember(photo) { mutableStateOf(false) }
    val image by produceState<ImageBitmap?>(null, photo, photos) {
        value = try {
            photos.previewBitmap(photo, 840)?.asImageBitmap()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) { null }
        loaded = true
    }
    val preview = image
    if (preview != null) Image(
        preview, "Foto sesuai cap yang tersimpan",
        modifier = Modifier.fillMaxWidth().heightIn(max = 260.dp), contentScale = ContentScale.Fit,
    )
    else if (loaded) Text("Pratinjau belum tersedia.")
    else LinearProgressIndicator(Modifier.fillMaxWidth())
}

@Composable
internal fun AutoWorkInfo(
    repository: AutoLaporRepository, job: AutoLaporSession, photos: PhotoRepository,
    profile: AutoLaporProfileRow, close: () -> Unit,
) {
    val actions = rememberAutoActions()
    val expected by rememberSaveable { mutableIntStateOf(job.report.revision) }
    var title by rememberSaveable { mutableStateOf(job.report.title) }
    var site by rememberSaveable { mutableStateOf(job.report.locationText.orEmpty()) }
    var notes by rememberSaveable { mutableStateOf(job.report.notes) }
    var staff by rememberSaveable { mutableStateOf(job.report.staffName.takeUnless { it == "-" }.orEmpty()) }
    var document by rememberSaveable { mutableStateOf(job.options.encode()) }
    val options = remember(document) { requireNotNull(AutoLaporSnapshot.decode(document)) }
    var brand by rememberSaveable { mutableStateOf(false) }
    var applyLatest by rememberSaveable { mutableStateOf(false) }
    var preview by rememberSaveable { mutableStateOf(false) }
    val canPreview = job.photos.isNotEmpty() && job.pendingCount == 0 && title.isNotBlank() &&
        expected == job.report.revision && !actions.busy
    AutoSheet("Info & desain PDF", "Simpan", "auto-info-save", actions, close,
        onSave = { actions.run {
            repository.updateInfo(job.report.id, expected, title, site, notes, staff, options, applyLatest)
            close()
        } },
    ) {
        AutoField(title, "Judul pekerjaan", "auto-info-title", 150) { title = it }
        AutoField(options.customer, "Pelanggan", "auto-info-customer", 120) { document = options.copy(customer = it).encode() }
        AutoField(site, "Lokasi", "auto-info-site", 160) { site = it }
        AutoField(notes, "Catatan", "auto-info-notes", 2000, multiline = true) { notes = it }
        AutoLaporDocumentOptions(
            options, onChange = { document = it.encode() },
            onChooseDesign = { if (canPreview) preview = true },
        )
        if (job.photos.isNotEmpty()) {
            Button(
                onClick = { preview = true }, enabled = canPreview,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("auto-draft-preview"),
            ) { Text("Preview dengan foto saya") }
        }
        if (preview && canPreview) {
            // Mirror updateInfo without changing the saved revision, finalizing, or sharing.
            val snapshot = if (applyLatest) profile.brand(options) else options
            val operator = if (applyLatest) profile.reportOperator() else staff.trim().ifBlank { "-" }
            ActualDraftPreview(
                job.report.copy(
                    title = title.trim(), locationText = site.trim().ifBlank { null },
                    notes = notes.trim(), staffName = operator, autoLaporJson = snapshot.encode(),
                ),
                photos, onBack = { preview = false },
            )
        }
        OutlinedButton(onClick = { brand = !brand }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
            Text("Identitas laporan")
        }
        if (brand) {
            TextButton(
                onClick = { applyLatest = !applyLatest },
                modifier = Modifier.heightIn(min = 48.dp).testTag("auto-reapply-profile"),
            ) { Text(if (applyLatest) "Batal memakai profil terbaru" else "Terapkan profil terbaru") }
            if (applyLatest) Text(
                "Saat disimpan, profil terbaru akan mengganti identitas laporan dan foto berikutnya. Foto lama tidak berubah.",
            )
            else {
                Text("Khusus PDF ini. Profil dan cap foto tidak berubah.", style = MaterialTheme.typography.bodySmall)
                AutoField(options.company, "Perusahaan", "auto-info-company", 100) {
                    document = options.copy(company = it).encode()
                }
                AutoField(staff, "Petugas", "auto-info-operator", 100) { staff = it }
                AutoField(options.phone, "Telepon", "auto-info-phone", 40) { document = options.copy(phone = it).encode() }
                AutoField(options.email, "Email", "auto-info-email", 120) { document = options.copy(email = it).encode() }
                AutoField(options.address, "Alamat", "auto-info-address", 220, multiline = true) {
                    document = options.copy(address = it).encode()
                }
                AccentSelector(options.accentHex) { document = options.copy(accentHex = it).encode() }
                if (options.logoPngBase64.isNotEmpty()) {
                    BrandLogo(options.logoPngBase64)
                    TextButton(onClick = { document = options.copy(logoPngBase64 = "").encode() }) {
                        Text("Jangan tampilkan logo")
                    }
                }
            }
        }
    }
}
