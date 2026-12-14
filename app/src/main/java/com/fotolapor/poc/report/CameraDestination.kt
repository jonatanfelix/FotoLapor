package com.fotolapor.poc.report

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.report.data.AutoLaporRepository
import com.fotolapor.poc.report.data.AutoLaporState
import com.fotolapor.poc.report.data.CameraReportChoice
import com.fotolapor.poc.report.data.QUICK_PHOTO_ID
import kotlinx.coroutines.CancellationException

/** No camera binding or permission request occurs until an explicit destination is chosen.
 * Taking an ordinary photo does not close a draft, copy its customer or attach a photo to it. */
@Composable
internal fun CameraDestination(
    repository: AutoLaporRepository,
    state: AutoLaporState,
    onBusyChanged: (Boolean) -> Unit = {},
    openCamera: (String) -> Unit,
) {
    var choosingReport by rememberSaveable { mutableStateOf(false) }
    var creating by rememberSaveable { mutableStateOf(false) }
    val actions = rememberAutoActions()
    val colors = MaterialTheme.colorScheme
    if (!choosingReport) {
        LazyColumn(
            Modifier.fillMaxSize().testTag("camera-mode"),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                Column(Modifier.widthIn(max = 500.dp).fillMaxWidth()) {
                    Text("Kamera", color = colors.primary, style = MaterialTheme.typography.labelLarge)
                    Text(
                        "Simpan foto ke mana?", style = MaterialTheme.typography.headlineSmall,
                        modifier = Modifier.semantics { heading() },
                    )
                }
            }
            item {
                CameraModeCard(false, "Foto biasa", "Tanpa laporan",
                    "Ambil foto dengan watermark dan simpan ke galeri.") {
                    openCamera(QUICK_PHOTO_ID)
                }
            }
            item {
                CameraModeCard(true, "Foto untuk laporan", null,
                    "Foto otomatis masuk ke laporan yang Anda pilih.") { choosingReport = true }
            }
        }
        return
    }

    var choices by remember { mutableStateOf<List<CameraReportChoice>?>(null) }
    var loadFailed by remember { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(repository, reload) {
        loadFailed = false
        try {
            repository.cameraChoices().collect { choices = it }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            choices = null
            loadFailed = true
        }
    }
    fun back() {
        if (actions.busy) return
        actions.message = null
        creating = false
        choosingReport = false
    }
    BackHandler(enabled = !creating) { back() }
    val currentId = state.active?.report?.id
    val active = choices?.firstOrNull { it.activeSlot == 1 }
    val paused = choices.orEmpty().filter { it.activeSlot == null }
    fun choose(row: CameraReportChoice) {
        actions.run("Laporan belum bisa dibuka. Pilih kembali.") {
            onBusyChanged(true)
            try {
                check(currentId == active?.reportId) { "Daftar laporan berubah. Pilih kembali." }
                repository.resumeForCamera(row.reportId, currentId)
                openCamera(row.reportId)
            } finally {
                onBusyChanged(false)
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { back() }, enabled = !actions.busy, modifier = Modifier.testTag("camera-mode-back")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali ke tujuan foto")
            }
            Text("Pilih laporan", style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f).semantics { heading() })
        }
        if (!creating) actions.message?.let { BetaNotice(it) }
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f).testTag("camera-report-list"),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (active != null) {
                item(key = active.reportId) {
                    CameraReportCard(active, !actions.busy) { choose(active) }
                }
            }
            item {
                Button(
                    onClick = { actions.message = null; creating = true },
                    enabled = !actions.busy, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("auto-start"),
                ) {
                    Icon(Icons.Filled.Add, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Buat laporan baru")
                }
            }
            if (currentId != null) item {
                Text(
                    "Jika memilih laporan lain, laporan aktif dijeda. Foto tetap tersimpan.",
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                )
            }
            when {
                loadFailed -> item { BetaNotice("Daftar laporan belum bisa dibuka.") { reload++ } }
                choices == null -> item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                paused.isNotEmpty() -> {
                    item {
                        Text("Lanjutkan draf", style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.semantics { heading() })
                    }
                    items(paused, key = { it.reportId }) { row ->
                        CameraReportCard(row, !actions.busy) { choose(row) }
                    }
                }
                active == null -> item {
                    Text(
                        "Belum ada draf untuk dilanjutkan. Laporan selesai dapat direvisi lewat tab Laporan.",
                        color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
    if (creating) {
        AutoStartSheet(repository, state, actions, close = { creating = false }, onCreated = openCamera)
    }
}

@Composable
private fun CameraModeCard(report: Boolean, title: String, note: String?, detail: String, onChoose: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onChoose, shape = MaterialTheme.shapes.extraLarge,
        color = if (report) colors.primaryContainer else colors.surfaceVariant,
        contentColor = if (report) colors.onPrimaryContainer else colors.onSurfaceVariant,
        modifier = Modifier.widthIn(max = 500.dp).fillMaxWidth()
            .testTag(if (report) "camera-mode-report" else "camera-mode-photo"),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                DestinationIcon(report)
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null)
            }
            Text(title, style = MaterialTheme.typography.titleLarge)
            if (note != null) Text(note, style = MaterialTheme.typography.labelLarge)
            Text(detail, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun DestinationIcon(report: Boolean) {
    val ink = LocalContentColor.current
    Canvas(Modifier.size(34.dp)) {
        val u = size.minDimension / 32
        val outline = Stroke(2 * u)
        if (report) {
            drawRoundRect(ink, Offset(5 * u, 2 * u), Size(22 * u, 28 * u), CornerRadius(4 * u), style = outline)
            drawRoundRect(ink, Offset(10 * u, 7 * u), Size(12 * u, 8 * u), CornerRadius(2 * u))
            drawLine(ink, Offset(10 * u, 20 * u), Offset(22 * u, 20 * u), 2 * u, StrokeCap.Round)
            drawLine(ink, Offset(10 * u, 25 * u), Offset(17 * u, 25 * u), 2 * u, StrokeCap.Round)
        } else {
            drawRoundRect(ink, Offset(2 * u, 7 * u), Size(28 * u, 21 * u), CornerRadius(5 * u), style = outline)
            drawLine(ink, Offset(12 * u, 4 * u), Offset(20 * u, 4 * u), 3 * u, StrokeCap.Round)
            drawCircle(ink, 6 * u, Offset(16 * u, 17.5f * u), style = outline)
            drawCircle(ink, 1.4f * u, Offset(25 * u, 12 * u))
        }
    }
}

@Composable
private fun CameraReportCard(choice: CameraReportChoice, enabled: Boolean, select: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val active = choice.activeSlot == 1
    Surface(
        onClick = select, enabled = enabled, shape = MaterialTheme.shapes.large,
        color = if (active) colors.primaryContainer else colors.surfaceVariant,
        contentColor = if (active) colors.onPrimaryContainer else colors.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().testTag("camera-resume-${choice.reportId}"),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(if (active) "Lanjutkan laporan aktif" else "Dijeda", style = MaterialTheme.typography.labelLarge)
            Text(choice.title, style = MaterialTheme.typography.titleMedium)
            Text("${choice.templateName} · ${choice.jobDate} · ${choice.photoCount} foto",
                style = MaterialTheme.typography.bodyMedium)
        }
    }
}
