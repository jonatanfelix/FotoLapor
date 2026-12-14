package com.fotolapor.poc.report

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fotolapor.poc.report.data.AppSettingsStore
import java.io.IOException
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Only entered for an explicit new report. Opening the app, ordinary photography,
 * resuming a draft and attaching to an existing report never pass through here.
 * An unreadable preference must not trap the user or re-open a hidden tutorial.
 */
@Composable
internal fun reportCreationReady(fromGallery: Boolean = false): Boolean {
    var entered by rememberSaveable { mutableStateOf(false) }
    if (!entered) {
        ReportGuide(fromGallery = fromGallery, manual = false, onContinue = { entered = true })
    }
    return entered
}

/** The same guide remains available, even if automatic hints have been disabled. */
@Composable
internal fun ReportGuideSettingsEntry() {
    var open by rememberSaveable { mutableStateOf(false) }
    Card(Modifier.fillMaxWidth().testTag("settings-report-guide")) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Bantuan & Panduan", style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() })
            OutlinedButton(
                onClick = { open = true },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("report-guide-open"),
            ) { Text("Cara membuat laporan") }
        }
    }
    if (open) ReportGuide(fromGallery = false, manual = true, onContinue = { open = false })
}

@Composable
private fun ReportGuide(fromGallery: Boolean, manual: Boolean, onContinue: () -> Unit) {
    val app = LocalContext.current.applicationContext
    val settings = remember(app) { AppSettingsStore(app) }
    var loaded by remember { mutableStateOf(false) }
    var hidden by remember { mutableStateOf<Boolean?>(null) }
    val actions = rememberAutoActions()
    LaunchedEffect(settings, manual) {
        hidden = try {
            withTimeoutOrNull(3_000L) { settings.reportGuideHidden() }
        } catch (_: IOException) {
            null
        }
        if (!manual && hidden != false) onContinue() else loaded = true
    }
    if (!loaded) {
        LinearProgressIndicator(Modifier.fillMaxWidth().testTag("report-guide-loading"))
        return
    }
    val type = MaterialTheme.typography
    val colors = MaterialTheme.colorScheme
    val dismiss = { if (!actions.busy) onContinue() }
    Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(
            modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .widthIn(max = 500.dp).fillMaxWidth().testTag("report-guide"),
            shape = MaterialTheme.shapes.extraLarge,
        ) {
            // Include every control in the scroll range: the smallest landscape screen
            // with a 200% font cannot accommodate a fixed header and a fixed footer.
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Cara membuat laporan", style = type.titleLarge,
                        modifier = Modifier.weight(1f).semantics { heading() })
                    OutlinedButton(
                        onClick = dismiss, enabled = !actions.busy,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        modifier = Modifier.heightIn(min = 48.dp).testTag("report-guide-skip"),
                    ) { Text(if (manual) "Tutup" else "Lewati") }
                }
                if (fromGallery) {
                    GuideStep(1, "Pilih pekerjaan", "Cukup susun foto pilihan? Gunakan Dokumentasi Umum.")
                    GuideStep(2, "Periksa desain", "Desain sudah disiapkan. Ubah grid langsung dari preview bila perlu.")
                    GuideStep(3, "Beri judul", "Urutkan foto. Keterangan boleh dikosongkan.")
                } else {
                    GuideStep(1, "Pilih pekerjaan", "Cukup kumpulkan foto? Pilih Dokumentasi Umum.")
                    GuideStep(2, "Lihat desain dan beri judul", "Desain sudah disiapkan. Grid mengatur jumlah foto di tiap halaman.")
                    GuideStep(3, "Ambil foto", "Foto masuk otomatis ke laporan ini. Pilih tahap sesuai kondisi di lapangan.")
                }
                GuideStep(4, "Periksa dan bagikan", "Buka pratinjau, lalu bagikan PDF saat sudah sesuai.")
                Surface(shape = MaterialTheme.shapes.medium, color = colors.primaryContainer) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Sebelum → Sesudah", style = type.titleSmall)
                        Text(
                            if (fromGallery) "Tandai tahap tiap foto, lalu pasangkan foto dari titik yang sama."
                            else "Pilih tahap sebelum memotret. Ambil dari sudut yang sama, lalu pasangkan kedua foto di laporan.",
                            style = type.bodyMedium,
                        )
                    }
                }
                if (manual) Text("Sudah punya foto? Pilih di tab Foto, lalu ketuk Buat laporan.", style = type.bodyMedium)
                if (hidden != null) {
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .toggleable(
                                value = hidden == true, role = Role.Checkbox, enabled = !actions.busy,
                                onValueChange = { value ->
                                    actions.run("Pilihan belum tersimpan. Anda tetap bisa melanjutkan.") {
                                        check(withTimeoutOrNull(3_000L) {
                                            settings.setReportGuideHidden(value)
                                            true
                                        } == true) { "Pilihan belum tersimpan. Anda tetap bisa melanjutkan." }
                                        hidden = value
                                    }
                                },
                            ).testTag("report-guide-hide"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Checkbox(checked = hidden == true, onCheckedChange = null, enabled = !actions.busy)
                        Text("Jangan tampilkan lagi", style = type.bodyLarge)
                    }
                } else {
                    Text("Pengaturan panduan belum bisa dibaca.", style = type.bodyMedium, color = colors.error)
                }
                actions.message?.let { BetaNotice(it) }
                Button(onClick = dismiss, enabled = !actions.busy,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("report-guide-continue")) {
                    Text(if (actions.busy) "Menyimpan…" else "Saya sudah mengerti")
                }
            }
        }
    }
}

@Composable
private fun GuideStep(index: Int, title: String, explanation: String) {
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.secondaryContainer) {
            Box(Modifier.sizeIn(minWidth = 30.dp, minHeight = 30.dp).padding(4.dp),
                contentAlignment = Alignment.Center) {
                Text(index.toString(), style = MaterialTheme.typography.labelLarge)
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(explanation, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
