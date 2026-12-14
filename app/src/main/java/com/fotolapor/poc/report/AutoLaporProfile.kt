@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.fotolapor.poc.report

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.report.data.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.fotolapor.poc.watermark.StampLogo

private val ProfileSaver = listSaver<AutoLaporProfileRow, Any>(
    save = { listOf(it.version, it.company, it.operator, it.phone, it.email, it.address, it.accentHex,
        it.logoPngBase64, it.watermarkMask, it.reportMask, it.defaultPresetId, it.lastPresetId) },
    restore = {
        AutoLaporProfileRow("local", it[0] as Int, it[1] as String, it[2] as String, it[3] as String,
            it[4] as String, it[5] as String, it[6] as String, it[7] as String, it[8] as Int, it[9] as Int,
            it[10] as String, it[11] as String)
    },
)

/** Identity and reusable work presets; device backup belongs in Pengaturan. */
@Composable
internal fun AutoLaporProfile(
    repository: AutoLaporRepository,
    state: AutoLaporState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val actions = rememberAutoActions()
    val ctx = LocalContext.current
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    fun dismissInput() {
        focus.clearFocus(force = true)
        keyboard?.hide()
    }
    val saved = state.profile
    var form by rememberSaveable(saved.version, stateSaver = ProfileSaver) { mutableStateOf(saved) }
    var contact by rememberSaveable { mutableStateOf(false) }
    var visibility by rememberSaveable { mutableStateOf(false) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    var newlySaved by rememberSaveable { mutableStateOf<String?>(null) }
    var exit by rememberSaveable { mutableStateOf(false) }
    // Room invalidation can arrive just after the write completes. A saved form is no
    // longer dirty in that gap, but a failed save must still trigger the discard prompt.
    var submitted by remember(saved.version) { mutableStateOf<AutoLaporProfileRow?>(null) }
    val dirty = form != submitted &&
        form.copy(defaultPresetId = saved.defaultPresetId, lastPresetId = saved.lastPresetId) != saved
    fun leave() {
        dismissInput()
        if (!actions.busy) { if (dirty) exit = true else onBack() }
    }
    BackHandler { leave() }
    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) actions.run("Logo belum dimuat. Pilih PNG atau JPEG lain.") {
            val data = withContext(Dispatchers.IO) { StampLogo.importPngBase64(ctx.contentResolver, uri) }
            form = form.copy(logoPngBase64 = data)
        }
    }
    val visibleMessage = actions.message
    val type = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    Column(modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).imePadding()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            IconButton(
                onClick = { leave() }, enabled = !actions.busy,
                modifier = Modifier.size(48.dp).testTag("auto-profile-back"),
            ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kembali") }
            Button(
                enabled = !actions.busy && dirty,
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                onClick = {
                    dismissInput()
                    val input = form
                    actions.run {
                        repository.saveProfile(input)
                        submitted = input
                        actions.message = "Profil tersimpan. Sesi yang sudah dibuat tidak berubah."
                    }
                },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("auto-profile-save"),
            ) { Text(if (actions.busy) "Tunggu…" else "Simpan") }
        }
        if (visibleMessage != null) BetaNotice(visibleMessage)
        LazyColumn(
            Modifier.fillMaxSize().testTag("auto-profile-list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text("Profil kerja", style = type.headlineSmall, modifier = Modifier.semantics { heading() })
                Text("Opsional. Perubahan hanya berlaku untuk pekerjaan baru.",
                    color = colors.onSurfaceVariant, style = type.bodyMedium)
            }
            item {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BrandLogo(form.logoPngBase64)
                    Column(Modifier.weight(1f)) {
                        FilledTonalButton(
                            onClick = {
                                try { logoPicker.launch(arrayOf("image/png", "image/jpeg")) }
                                catch (_: Exception) { actions.message = "Pemilih logo tidak tersedia." }
                            },
                            enabled = !actions.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("auto-logo"),
                        ) { Text(if (form.logoPngBase64.isEmpty()) "Pilih logo" else "Ganti logo") }
                        if (form.logoPngBase64.isNotBlank()) OutlinedButton(
                            onClick = { form = form.copy(logoPngBase64 = "") }, enabled = !actions.busy,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.error),
                            border = BorderStroke(1.dp, colors.error),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("auto-remove-logo"),
                        ) { Text("Hapus logo") }
                    }
                }
            }
            item { AutoField(form.company, "Nama perusahaan", "auto-company", 100) { form = form.copy(company = it) } }
            item { AutoField(form.operator, "Nama petugas", "auto-operator", 100) { form = form.copy(operator = it) } }
            item {
                OutlinedButton(
                    onClick = { dismissInput(); contact = !contact },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("auto-contact"),
                ) { Text(if (contact) "Tutup informasi kontak" else "Edit informasi kontak") }
                if (contact) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AutoField(form.phone, "Nomor telepon", "auto-phone", 40) { form = form.copy(phone = it) }
                    AutoField(form.email, "Email", "auto-email", 120) { form = form.copy(email = it) }
                    AutoField(form.address, "Alamat", "auto-address", 220, multiline = true) {
                        form = form.copy(address = it)
                    }
                }
            }
            item {
                AccentSelector(form.accentHex) { form = form.copy(accentHex = it) }
            }
            item {
                OutlinedButton(
                    onClick = { dismissInput(); visibility = !visibility },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("auto-visibility"),
                ) { Text(if (visibility) "Tutup pengaturan" else "Atur penggunaan informasi") }
                if (visibility) Text(
                    "Centang data yang diizinkan. Desain watermark menentukan isinya.",
                    style = type.bodySmall, color = colors.onSurfaceVariant,
                )
                else Text("Pilih informasi untuk foto dan PDF secara terpisah.", style = type.bodySmall,
                    color = colors.onSurfaceVariant)
            }
            if (visibility) {
                item {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Kolom", style = type.labelLarge, modifier = Modifier.weight(1.4f))
                        Text("Foto", style = type.labelLarge, modifier = Modifier.weight(1f))
                        Text("PDF", style = type.labelLarge, modifier = Modifier.weight(1f))
                    }
                }
                AutoIdentity.entries.forEach { field ->
                    item(key = field.name) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(field.label, modifier = Modifier.weight(1.4f), style = type.bodyMedium)
                            val suffix = field.name.lowercase()
                            IdentityCheck(Modifier.weight(1f), field, form.watermarkMask, "Foto", "auto-wm-$suffix") {
                                form = form.copy(watermarkMask = it)
                            }
                            IdentityCheck(Modifier.weight(1f), field, form.reportMask, "PDF", "auto-pdf-$suffix") {
                                form = form.copy(reportMask = it)
                            }
                        }
                    }
                }
            }
            item {
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                Text("Preset pekerjaan", style = type.titleLarge, modifier = Modifier.semantics { heading() })
                Text("Untuk pekerjaan baru. Nama pelanggan dan lokasi tidak ikut disalin.",
                    style = type.bodyMedium, color = colors.onSurfaceVariant)
            }
            item {
                val current = state.selected
                Surface(shape = MaterialTheme.shapes.large, color = colors.surfaceContainerLow) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            ProfessionalDesignExample(current.options, Modifier.width(76.dp).aspectRatio(210f / 297f),
                                withBrand = current.useProfile && saved.reportMask != 0, examplePresetId = current.id)
                            Column(Modifier.weight(1f)) {
                                Text(when (current.id) {
                                    saved.defaultPresetId -> "Preset utama"
                                    saved.lastPresetId -> "Terakhir dipakai"
                                    else -> "Pilihan awal"
                                }, style = type.labelLarge, color = colors.primary)
                                Text(current.name, style = type.titleMedium, modifier = Modifier.testTag("work-current"))
                                Text(ReportDesignCatalog.grid(current.options).label + " per halaman",
                                    color = colors.onSurfaceVariant, style = type.bodySmall)
                            }
                        }
                        FilledTonalButton(
                            onClick = { dismissInput(); newlySaved = null; choosing = true },
                            enabled = !actions.busy && state.failure == null,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("work-open-picker"),
                        ) { Text("Pilih preset") }
                        OutlinedButton(
                            onClick = { dismissInput(); creating = true },
                            enabled = !actions.busy && state.failure == null,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("auto-new-preset"),
                        ) { Text("Buat preset") }
                        if (saved.defaultPresetId.isNotBlank()) OutlinedButton(
                            onClick = { actions.run {
                                repository.setDefault("")
                                actions.message = "Pekerjaan baru mengikuti pilihan terakhir."
                            } },
                            enabled = !actions.busy && state.failure == null,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("work-follow-last"),
                        ) { Text("Pakai pilihan terakhir") }
                    }
                }
            }
        }
    }
    if (exit) AlertDialog(
        onDismissRequest = { exit = false },
        title = { Text("Keluar tanpa menyimpan profil?") },
        text = { Text("Identitas yang baru diketik akan dibuang.") },
        confirmButton = { Button(
            onClick = { dismissInput(); onBack() },
            colors = ButtonDefaults.buttonColors(containerColor = colors.error, contentColor = colors.onError),
        ) { Text("Buang perubahan") } },
        dismissButton = { OutlinedButton(onClick = { exit = false }) { Text("Lanjut edit") } },
    )
    if (creating) AutoPresetSheet(
        AutoLaporPreset("", "", "", WORK_PRESETS.first().options), repository,
        profileRow = saved,
        onSaved = { id -> newlySaved = id; choosing = true },
    ) { creating = false }
    if (choosing) WorkPresetPicker(
        state = state, selectedId = state.selected.id, repository = repository, selectingDefault = true,
        initialPreview = newlySaved,
        onBack = { choosing = false },
        onUse = { preset ->
            choosing = false
            actions.run {
                withContext(Dispatchers.IO) { WatermarkPresetStore(ctx).list().workStamp(preset.watermarkId) }
                repository.setDefault(preset.id, expectedVersion = preset.version)
                actions.message = preset.name + " jadi preset utama. Pekerjaan lama tidak berubah."
            }
        },
    )
}

@Composable
private fun IdentityCheck(
    modifier: Modifier, field: AutoIdentity, mask: Int, target: String, tag: String, toggle: (Int) -> Unit,
) {
    val selected = field.inMask(mask)
    Box(
        modifier.heightIn(min = 48.dp).testTag(tag).semantics { contentDescription = "${field.label} di $target" }
            .toggleable(selected, role = Role.Checkbox) { toggle(mask xor field.bit) },
    ) {
        Checkbox(checked = selected, onCheckedChange = null, modifier = Modifier.size(48.dp))
    }
}

@Composable
internal fun BrandLogo(value: String) {
    val image = remember(value) {
        if (value.isBlank()) null else runCatching { StampLogo.decode(value).asImageBitmap() }.getOrNull()
    }
    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = MaterialTheme.shapes.medium) {
        Box(Modifier.size(76.dp).padding(8.dp), contentAlignment = Alignment.Center) {
            if (image != null) Image(image, "Logo perusahaan", contentScale = ContentScale.Fit)
            else Text(if (value.isEmpty()) "Logo" else "Cek logo", style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
internal fun AccentSelector(accentHex: String, onSelect: (String) -> Unit) {
    val colors = listOf("#244838" to "Hutan", "#824332" to "Terakota", "#25526D" to "Laut",
        "#663E71" to "Anggur", "#393D41" to "Grafit")
    val current = colors.find { it.first == accentHex }?.second ?: accentHex
    Text("Pilih warna aksen" + if (current.isNotBlank()) " · $current" else "",
        style = MaterialTheme.typography.titleSmall)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        colors.forEach { (hex, name) ->
            val chosen = accentHex == hex
            val tone = Color(android.graphics.Color.parseColor(hex))
            Box(
                Modifier.size(48.dp).testTag("auto-color-$name").clip(CircleShape)
                    .clickable(role = Role.RadioButton) { onSelect(hex) }
                    .semantics { contentDescription = name; selected = chosen }
                    .border(if (chosen) 2.dp else 1.dp,
                        if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                    .padding(5.dp).background(tone, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (chosen) Text("✓", color = Color.White, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
