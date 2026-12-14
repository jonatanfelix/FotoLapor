package com.fotolapor.poc.report

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.PhotoRepository
import com.fotolapor.poc.report.data.ReportDatabase
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException

@Composable
internal fun GalleryViewer(
    photo: PhotoEntity,
    repository: PhotoRepository,
    database: ReportDatabase?,
    initialCaption: String,
    activeStage: String?,
    enabled: Boolean,
    onClose: () -> Unit,
    onShare: () -> Unit,
    onSelect: (String, Boolean) -> Unit,
    onEdited: (PhotoEntity) -> Unit,
) {
    var details by rememberSaveable { mutableStateOf(false) }
    var annotation by rememberSaveable { mutableStateOf(false) }
    var editingCaption by rememberSaveable { mutableStateOf(false) }
    var caption by rememberSaveable { mutableStateOf(initialCaption) }
    var loading by remember { mutableStateOf(true) }
    var revision by remember { mutableIntStateOf(0) }
    val preview by produceState<Bitmap?>(null, photo, repository, revision, annotation) {
        value = null
        loading = true
        try {
            if (!annotation) value = repository.previewBitmap(photo, 1600)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            value = null
        } finally {
            loading = false
        }
    }
    if (annotation && database != null) {
        AnnotationEditor(photo, repository, database, onClose = { annotation = false }, onSaved = onEdited)
        return
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().testTag("gallery-viewer")) {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose, modifier = Modifier.testTag("gallery-close-viewer")) {
                        Icon(Icons.Filled.Close, "Tutup foto")
                    }
                    Text(photo.galleryOrigin(), style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f))
                    IconButton(onClick = { details = true }, modifier = Modifier.testTag("gallery-details")) {
                        Icon(Icons.Filled.Info, "Rincian dan integritas foto")
                    }
                    IconButton(onClick = onShare, enabled = enabled && preview != null,
                        modifier = Modifier.testTag("gallery-viewer-share")) {
                        Icon(Icons.Filled.Share, "Periksa dan bagikan foto")
                    }
                }
                Box(Modifier.weight(1f).fillMaxWidth().background(Color(0xff101316)), contentAlignment = Alignment.Center) {
                    val shown = preview
                    when {
                        shown != null -> ZoomablePhoto(shown)
                        loading -> CircularProgressIndicator()
                        else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Foto tidak dapat dibuka.", color = Color.White)
                            Button(onClick = { revision++ }) { Text("Coba lagi") }
                        }
                    }
                }
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = { editingCaption = true }, enabled = enabled,
                        modifier = Modifier.testTag("gallery-caption")) {
                        Text(if (initialCaption.isBlank()) "Keterangan" else "Ubah keterangan")
                    }
                    if (database != null) TextButton(
                        onClick = { annotation = true }, enabled = enabled && preview != null,
                        modifier = Modifier.testTag("gallery-annotate"),
                    ) { Text("Anotasi") }
                    activeStage?.let { Text("Sesi · " + gallerySessionStageLabel(it), style = MaterialTheme.typography.labelMedium) }
                }
                if (initialCaption.isNotBlank()) {
                    Text(initialCaption, style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.heightIn(max = 80.dp).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp))
                }
                Button(
                    onClick = { onSelect(caption, true) },
                    enabled = enabled && preview != null,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)
                        .heightIn(min = 48.dp).testTag("gallery-add-and-create"),
                    shape = MaterialTheme.shapes.medium,
                ) { Text("Susun laporan") }
            }
        }
    }
    if (details) {
        val fmt = remember { SimpleDateFormat("d MMM yyyy · HH:mm:ss", Locale.forLanguageTag("id-ID")) }
        AlertDialog(
            onDismissRequest = { details = false },
            title = { Text("Rincian foto") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(photo.galleryOrigin() + " · ${photo.pixelWidth} × ${photo.pixelHeight} piksel")
                    photo.captureTimeUtcEpochMs?.let {
                        Text((if (photo.sourceKind == "CAMERA") "Diambil " else "Waktu EXIF ") + fmt.format(Date(it)))
                    }
                    Text("Disimpan " + fmt.format(Date(photo.importedAtEpochMs)))
                    Text("Ukuran · ${photo.byteSize} byte")
                    Surface(color = Color(0xff17252a), shape = MaterialTheme.shapes.small) {
                        Column(Modifier.fillMaxWidth().padding(12.dp)) { EvidenceStatusLine(photo, repository) }
                    }
                    Text("SHA-256 berkas tersimpan", style = MaterialTheme.typography.labelMedium)
                    SelectionContainer {
                        Text(photo.sourceSha256.chunked(16).joinToString("\n"), style = MaterialTheme.typography.bodySmall)
                    }
                    Text("Segel memeriksa berkas, bukan membuktikan waktu, tempat, atau kejadian.",
                        style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { details = false }) { Text("Tutup") } },
        )
    }
    if (editingCaption) {
        fun discard() { caption = initialCaption; editingCaption = false }
        val tooLong = caption.length > BetaPhotoDraft.CAPTION_LIMIT
        AlertDialog(
            onDismissRequest = { discard() },
            title = { Text("Keterangan foto") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text("Hanya untuk pilihan laporan ini. Foto dan laporan lain tidak berubah.")
                    OutlinedTextField(
                        caption, { caption = it }, modifier = Modifier.fillMaxWidth().testTag("gallery-viewer-caption"),
                        label = { Text("Keterangan (opsional)") }, maxLines = 4, isError = tooLong,
                        supportingText = { Text("${caption.length} / ${BetaPhotoDraft.CAPTION_LIMIT}") },
                    )
                    if (caption.isNotEmpty()) TextButton(
                        onClick = { caption = "" }, modifier = Modifier.testTag("gallery-clear-caption"),
                    ) { Text("Hapus keterangan") }
                }
            },
            confirmButton = {
                TextButton(onClick = { onSelect(caption, false) }, enabled = !tooLong,
                    modifier = Modifier.testTag("gallery-keep-caption")) { Text("Simpan ke pilihan") }
            },
            dismissButton = { TextButton(onClick = { discard() }) { Text("Batal") } },
        )
    }
}

@Composable
private fun ZoomablePhoto(frame: Bitmap) {
    var factor by remember(frame) { mutableFloatStateOf(1f) }
    var offset by remember(frame) { mutableStateOf(Offset.Zero) }
    var box by remember { mutableStateOf(IntSize.Zero) }
    fun transform(zoom: Float, pan: Offset) {
        factor = (factor * zoom).coerceIn(1f, 6f)
        val fit = minOf(box.width.toFloat() / frame.width, box.height.toFloat() / frame.height)
        val dx = ((frame.width * fit * factor - box.width) / 2f).coerceAtLeast(0f)
        val dy = ((frame.height * fit * factor - box.height) / 2f).coerceAtLeast(0f)
        offset = Offset((offset.x + pan.x).coerceIn(-dx, dx), (offset.y + pan.y).coerceIn(-dy, dy))
    }
    val state = rememberTransformableState { zoom, pan, _ -> transform(zoom, pan) }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().weight(1f).clipToBounds().onSizeChanged { box = it; transform(1f, Offset.Zero) }
            .transformable(state)
            .pointerInput(frame) { detectTapGestures(onDoubleTap = {
                transform(if (factor == 1f) 2f else 1f / factor, Offset.Zero)
            }) },
        ) {
            Image(
                bitmap = frame.asImageBitmap(), contentDescription = "Foto dokumentasi", contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().graphicsLayer {
                    scaleX = factor; scaleY = factor; translationX = offset.x; translationY = offset.y
                },
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            TextButton(
                onClick = { transform(.5f, Offset.Zero) },
                modifier = Modifier.semantics { contentDescription = "Perkecil" }.testTag("gallery-zoom-out"),
            ) { Text("−", color = Color.White) }
            TextButton(onClick = { factor = 1f; offset = Offset.Zero },
                modifier = Modifier.semantics { contentDescription = "Reset ukuran" }.testTag("gallery-zoom-reset")) {
                Text("${(factor * 100).toInt()}%", color = Color.White)
            }
            TextButton(
                onClick = { transform(2f, Offset.Zero) },
                modifier = Modifier.semantics { contentDescription = "Perbesar" }.testTag("gallery-zoom-in"),
            ) { Text("+", color = Color.White) }
        }
    }
}
