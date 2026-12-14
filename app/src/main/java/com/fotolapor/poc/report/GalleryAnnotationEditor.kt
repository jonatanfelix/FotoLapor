package com.fotolapor.poc.report

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.PhotoRepository
import com.fotolapor.poc.report.data.ReportDatabase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private val historySaver = listSaver<MarkHistory, String>(save = { it.save() }, restore = { MarkHistory.restore(it) })

@Composable
internal fun AnnotationEditor(
    photo: PhotoEntity,
    repository: PhotoRepository,
    database: ReportDatabase,
    onClose: () -> Unit,
    onSaved: (PhotoEntity) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val filesDir = LocalContext.current.filesDir
    var history by rememberSaveable(stateSaver = historySaver) { mutableStateOf(MarkHistory()) }
    var tool by rememberSaveable { mutableStateOf(MarkTool.ARROW) }
    var ink by rememberSaveable { mutableStateOf(MarkInk.YELLOW) }
    var saving by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var discard by rememberSaveable { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var text by rememberSaveable { mutableStateOf("") }
    var input by rememberSaveable { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    val frame by produceState<Bitmap?>(null, photo, repository, retry) {
        loading = true
        try {
            value = repository.annotationFrame(photo)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            message = "Foto belum siap, segel tidak utuh, atau izin lokasi berubah. Asli tetap aman."
        } finally { loading = false }
    }
    fun exit() {
        if (!saving) {
            if (history.marks.isNotEmpty()) discard = true else onClose()
        }
    }
    fun save() {
        if (saving || frame == null || history.cursor == 0) return
        val selected = history.visible
        saving = true
        message = null
        scope.launch {
            try {
                onSaved(saveAnnotatedCopy(database, repository, filesDir, photo, selected))
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                message = "Salinan belum tersimpan. Periksa ruang perangkat atau izin foto lalu coba lagi."
            } finally { saving = false }
        }
    }
    Dialog(onDismissRequest = { exit() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().testTag("gallery-annotation")) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(enabled = !saving, onClick = { exit() }, modifier = Modifier.testTag("gallery-annotation-close")) {
                        Icon(Icons.Filled.Close, "Tutup anotasi")
                    }
                    Row(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                        TextButton(enabled = !saving && history.cursor > 0, onClick = { history = history.undo() },
                            modifier = Modifier.testTag("gallery-undo")) { Text("Urung") }
                        TextButton(enabled = !saving && history.cursor < history.marks.size,
                            onClick = { history = history.redo() }, modifier = Modifier.testTag("gallery-redo")) { Text("Ulang") }
                    }
                }
                Box(Modifier.fillMaxWidth().weight(1f).background(Color(0xff101316)), contentAlignment = Alignment.Center) {
                    val shown = frame
                    if (loading) CircularProgressIndicator()
                    else if (shown != null) MarkCanvas(shown, tool, ink, text, history, !saving) { mark ->
                        history = history.append(mark)
                    } else Button(onClick = { message = null; retry++ }) { Text("Coba lagi") }
                }
                if (saving) LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(
                    message ?: if (tool == MarkTool.LABEL) "Ketuk foto untuk menaruh teks."
                        else "Geser pada foto. Salinan baru tanpa GPS, bukan bukti asli.",
                    modifier = Modifier.fillMaxWidth().heightIn(max = 82.dp).verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (message != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    MarkTool.entries.forEach { option ->
                        FilterChip(
                            selected = tool == option, enabled = !saving && frame != null,
                            onClick = { if (option == MarkTool.LABEL) input = true else tool = option },
                            label = { Text(option.label) },
                            modifier = Modifier.testTag("gallery-tool-${option.name}"),
                        )
                    }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    MarkInk.entries.forEach { option ->
                        FilterChip(
                            selected = ink == option, enabled = !saving, onClick = { ink = option },
                            leadingIcon = { Box(Modifier.size(14.dp).background(Color(option.argb), CircleShape)) },
                            label = { Text(option.label) },
                            modifier = Modifier.testTag("gallery-ink-${option.name}"),
                        )
                    }
                }
                Button(
                    onClick = { save() }, enabled = history.cursor > 0 && frame != null && !saving,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp)
                        .heightIn(min = 48.dp).testTag("gallery-annotation-save"),
                    shape = MaterialTheme.shapes.medium,
                ) { Text(if (saving) "Menyimpan…" else "Simpan salinan · ${history.cursor}") }
            }
        }
    }
    if (input) {
        var draft by rememberSaveable { mutableStateOf(text) }
        AlertDialog(
            onDismissRequest = { input = false }, title = { Text("Teks anotasi") },
            text = {
                OutlinedTextField(
                    draft, { draft = it.replace('\n', ' ').replace('\r', ' ') },
                    singleLine = true, isError = draft.length > 48, supportingText = { Text("${draft.length} / 48") },
                    modifier = Modifier.testTag("gallery-label-input"),
                )
            },
            confirmButton = {
                TextButton(
                    enabled = draft.isNotBlank() && draft.length <= 48,
                    onClick = { text = draft.trim(); tool = MarkTool.LABEL; input = false },
                    modifier = Modifier.testTag("gallery-label-apply"),
                ) { Text("Pilih posisi") }
            },
            dismissButton = { TextButton(onClick = { input = false }) { Text("Batal") } },
        )
    }
    if (discard) AlertDialog(
        onDismissRequest = { discard = false }, title = { Text("Buang anotasi?") },
        text = { Text("Perubahan belum disimpan. Foto asli tidak berubah.") },
        confirmButton = { TextButton(onClick = onClose) { Text("Buang") } },
        dismissButton = { TextButton(onClick = { discard = false }) { Text("Lanjutkan") } },
    )
}

@Composable
private fun MarkCanvas(
    frame: Bitmap, tool: MarkTool, ink: MarkInk, text: String, history: MarkHistory,
    enabled: Boolean, onMark: (GalleryMark) -> Unit,
) {
    var pending by remember(frame, tool, ink, enabled) { mutableStateOf<GalleryMark?>(null) }
    val latestOnMark by rememberUpdatedState(onMark)
    val visible = remember(history) { history.visible }
    Box(
        Modifier.aspectRatio(frame.width.toFloat() / frame.height).clipToBounds()
            .semantics { contentDescription = "Area anotasi, ${tool.label}, ${ink.label}" }
            .testTag("gallery-mark-canvas")
            .pointerInput(frame, tool, ink, text, enabled) {
                if (!enabled) return@pointerInput
                fun x(v: Float) = (v / size.width).coerceIn(0f, 1f)
                fun y(v: Float) = (v / size.height).coerceIn(0f, 1f)
                if (tool == MarkTool.LABEL) {
                    detectTapGestures { point -> latestOnMark(GalleryMark(tool, ink, x(point.x), y(point.y), label = text)) }
                } else {
                    detectDragGestures(
                        onDragStart = { pending = GalleryMark(tool, ink, x(it.x), y(it.y)) },
                        onDragEnd = { pending?.let(latestOnMark); pending = null },
                        onDragCancel = { pending = null },
                    ) { change, _ ->
                        change.consume()
                        pending = pending?.copy(x2 = x(change.position.x), y2 = y(change.position.y))
                    }
                }
            },
    ) {
        Image(frame.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
        Canvas(Modifier.fillMaxSize()) {
            drawContext.canvas.nativeCanvas.drawGalleryMarks(size.width, size.height, visible + listOfNotNull(pending))
        }
    }
}
