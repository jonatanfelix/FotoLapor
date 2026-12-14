package com.fotolapor.poc.report

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.report.data.GalleryTrash
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.ReportDraft
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun GalleryReportPicker(
    reports: List<ReportDraft>,
    count: Int,
    enabled: Boolean,
    close: () -> Unit,
    onAttach: (String) -> Unit,
) {
    AlertDialog(
        onDismissRequest = close,
        title = { Text("Masukkan $count foto ke laporan") },
        text = {
            if (reports.isEmpty()) Text("Belum ada laporan yang bisa diubah. Gunakan Buat laporan.")
            else LazyColumn(Modifier.fillMaxWidth().heightIn(max = 360.dp).testTag("gallery-reports")) {
                items(reports, key = { it.id }) { report ->
                    TextButton(
                        enabled = enabled,
                        onClick = { onAttach(report.id) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("gallery-report-" + report.id),
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            Text(report.title, style = MaterialTheme.typography.titleSmall)
                            Text(report.jobDate + " · " + report.id.take(8),
                                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = close) { Text("Batal") } },
    )
}

/** Moving, restoring and irreversibly purging have distinct labels and paths. */
@Composable
internal fun GalleryTrashDialog(
    service: GalleryTrash,
    moveIds: List<String>?,
    onDismiss: () -> Unit,
    onBusy: (Boolean) -> Unit,
    onRefresh: (moved: Boolean, notice: String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf<List<PhotoEntity>?>(null) }
    var target by remember { mutableStateOf<PhotoEntity?>(null) }
    var changed by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val fmt = remember { SimpleDateFormat("d MMM yyyy · HH:mm:ss", Locale.forLanguageTag("id-ID")) }
    fun details(photo: PhotoEntity): String = photo.galleryOrigin() + " · " + fmt.format(Date(photo.importedAtEpochMs)) +
        "\n" + photo.pixelWidth + " × " + photo.pixelHeight + " · ID " + photo.id.take(8)

    LaunchedEffect(service, changed) {
        if (moveIds == null) {
            rows = null
            try {
                rows = service.entries()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                problem = "Sampah belum dapat dibuka."
            }
        }
    }

    fun mutate(move: List<String>? = null, restore: String? = null, permanently: String? = null) {
        if (busy) return
        busy = true
        onBusy(true)
        problem = null
        scope.launch {
            try {
                val message = when {
                    move != null -> service.move(move).toString() + " foto dipindahkan ke Sampah."
                    restore != null -> service.restore(listOf(restore)).toString() + " foto dipulihkan."
                    else -> service.purge(listOf(checkNotNull(permanently))).toString() + " foto dihapus permanen."
                }
                onRefresh(move != null, message)
                target = null
                if (move != null) onDismiss() else changed++
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                problem = (failure as? IllegalArgumentException)?.message ?: "Perubahan gagal. Periksa foto lalu coba lagi."
                if (move == null) {
                    target = null
                    changed++
                }
            } finally {
                busy = false
                onBusy(false)
            }
        }
    }

    val confirm = target
    val moving = moveIds != null
    val close = { if (!busy) { if (target != null) target = null else onDismiss() } }
    AlertDialog(
        onDismissRequest = close,
        title = {
            Text(when {
                moving -> "Pindahkan ${moveIds?.size} foto ke Sampah?"
                confirm != null -> "Hapus permanen?"
                else -> "Sampah"
            })
        },
        text = {
            if (moving || confirm != null) {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (confirm != null) {
                        Text(details(confirm), style = MaterialTheme.typography.labelLarge)
                        Text("Berkas foto ini dan bukti terkait di FotoLapor akan hilang dan tidak bisa dipulihkan. " +
                            "Berkas di luar aplikasi tidak terpengaruh.")
                    } else {
                        Text("Foto bisa dipulihkan dari Sampah. Foto yang masih dipakai laporan atau sesi tidak dapat dipindahkan.")
                        Text("Untuk mengeluarkan foto dari satu laporan atau sesi, buka laporan atau sesi tersebut.")
                    }
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            } else {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 370.dp).testTag("gallery-trash-list")) {
                    if (busy || (rows == null && problem == null)) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    problem?.let { error ->
                        item {
                            Text(error, color = MaterialTheme.colorScheme.error)
                            TextButton(enabled = !busy, onClick = { problem = null; changed++ }) { Text("Muat ulang") }
                        }
                    }
                    if (rows?.isEmpty() == true) item { Text("Sampah kosong.") }
                    items(rows.orEmpty(), key = { it.id }) { photo ->
                        val purging = photo.deleteState == "PURGING"
                        Text(details(photo), style = MaterialTheme.typography.bodyMedium)
                        if (purging) Text("Penghapusan belum tuntas.", color = MaterialTheme.colorScheme.error)
                        if (!purging) TextButton(
                            enabled = !busy,
                            onClick = { mutate(restore = photo.id) },
                            modifier = Modifier.testTag("gallery-restore-" + photo.id),
                        ) { Text("Pulihkan") }
                        TextButton(
                            enabled = !busy,
                            onClick = { target = photo; problem = null },
                            modifier = Modifier.testTag("gallery-purge-" + photo.id),
                        ) {
                            Text(if (purging) "Lanjutkan hapus permanen" else "Hapus permanen",
                                color = MaterialTheme.colorScheme.error)
                        }
                        HorizontalDivider(Modifier.padding(bottom = 10.dp))
                    }
                }
            }
        },
        confirmButton = {
            when {
                moving -> TextButton(
                    enabled = !busy,
                    onClick = { mutate(move = checkNotNull(moveIds)) },
                    modifier = Modifier.testTag("gallery-trash-confirm"),
                ) { Text("Pindahkan") }
                confirm != null -> TextButton(
                    enabled = !busy,
                    onClick = { mutate(permanently = confirm.id) },
                    modifier = Modifier.testTag("gallery-purge-confirm"),
                ) { Text("Hapus permanen", color = MaterialTheme.colorScheme.error) }
                else -> TextButton(enabled = !busy, onClick = close) { Text("Tutup") }
            }
        },
        dismissButton = {
            if (moving || confirm != null) TextButton(enabled = !busy, onClick = close) { Text("Batal") }
        },
    )
}
