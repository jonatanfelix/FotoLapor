package com.fotolapor.poc.report

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.fotolapor.poc.report.data.workKey
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import com.fotolapor.poc.watermark.StampDesign
import com.fotolapor.poc.watermark.StampCenter
import java.util.Locale
import kotlin.math.roundToInt

private fun sceneRatio(scene: String) = when (scene) {
    "day_tall" -> 961f / 1440f
    "night_tall" -> 811f / 1440f
    "night_wide" -> 1.5f
    else -> 16f / 9f
}

@Composable
internal fun WatermarkDesignChooser(
    config: ReportPhotoWatermarkConfigV1,
    enabled: Boolean,
    onApply: (ReportPhotoWatermarkConfigV1) -> Unit,
    previewContext: CameraStampContext? = null,
    onUsePreset: ((ReportPhotoWatermarkConfigV1) -> Unit)? = null,
    actualPreview: ((ReportPhotoWatermarkConfigV1) -> CameraStamp)? = null,
) {
    var show by rememberSaveable { mutableStateOf(false) }
    var inspecting by rememberSaveable { mutableStateOf<StampDesign?>(null) }
    var scene by rememberSaveable { mutableStateOf("day_wide") }
    val presets = onUsePreset != null
    val designs = builtInWatermarkDesigns
    fun recipe(design: StampDesign): ReportPhotoWatermarkConfigV1 =
        if (presets) builtInWatermarkPreset(design, config.style.showEvidenceStamp).config
        else curatedStamp(design, config)
    if (!presets) {
        OutlinedButton(
            onClick = { show = true }, enabled = enabled,
            modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("camera-design-browse"),
        ) {
            Text("Pilih desain · " + config.style.design.label, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (!show) return
    }
    val context = remember(previewContext) { previewContext ?: sampleStampContext() }
    if (presets) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Preset bawaan", style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f).testTag("camera-presets-built-in"))
            OutlinedButton(
                onClick = { show = true }, enabled = enabled, contentPadding = PaddingValues(horizontal = 12.dp),
                modifier = Modifier.heightIn(min = 48.dp).widthIn(max = 160.dp).testTag("camera-presets-all"),
            ) { Text("Lihat semua (${designs.size})") }
        }
        LazyRow(
            Modifier.fillMaxWidth().testTag("camera-preset-rail"),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(designs, key = { it.workKey() }) { design ->
                val sample = remember(design, config.style.showEvidenceStamp) { recipe(design) }
                ChoiceCard(
                    design, sample, context, "day_wide", sample == config, enabled,
                    modifier = Modifier.width(178.dp), compact = true,
                    onOpen = { inspecting = design; show = true },
                )
            }
        }
        Text("Contoh foto dan data. Ketuk untuk melihat, memakai, atau menyesuaikan.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (!show) return
    val grid = rememberLazyGridState()
    fun close() { if (inspecting != null) inspecting = null else show = false }
    Dialog(
        onDismissRequest = ::close,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        BackHandler { close() }
        Surface(Modifier.fillMaxSize()) {
            BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
                val short = maxHeight < 370.dp || (maxHeight < 480.dp && LocalDensity.current.fontScale > 1.35f)
                val choice = inspecting
                Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = ::close, modifier = Modifier.heightIn(min = 48.dp)
                            .testTag("camera-design-close")) { Text(if (choice == null) "Tutup" else "Kembali") }
                        val heading = choice?.label ?: if (presets) "Preset bawaan" else "Desain watermark"
                        Text(heading, style = MaterialTheme.typography.titleMedium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    }
                    if (choice == null) {
                        if (!short) Text("Contoh foto dan data · ketuk untuk memperbesar",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            stampScenes.forEach { (key, label) ->
                                FilterChip(selected = key == scene, onClick = { scene = key },
                                    label = { Text(label) }, modifier = Modifier.heightIn(min = 48.dp)
                                        .testTag("camera-design-scene-$key"))
                            }
                        }
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = 274.dp), state = grid,
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(vertical = 8.dp),
                            modifier = Modifier.fillMaxWidth().weight(1f).testTag("camera-design-gallery"),
                        ) {
                            items(designs, key = { it.workKey() }) { design ->
                                val sample = remember(design, config) { recipe(design) }
                                ChoiceCard(
                                    design, sample, context, scene,
                                    if (presets) sample == config else config.style.design == design,
                                    enabled, modifier = Modifier.fillMaxWidth(), compact = false,
                                    onOpen = { inspecting = design },
                                )
                            }
                        }
                    } else {
                        val sample = remember(choice, config) { recipe(choice) }
                        var showActual by rememberSaveable(choice) { mutableStateOf(false) }
                        val actual = if (showActual) actualPreview?.invoke(sample) else null
                        if (actualPreview != null) {
                            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(!showActual, { showActual = false }, label = { Text("Contoh") },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("camera-preview-example"))
                                FilterChip(showActual, { showActual = true }, label = { Text("Data saya") },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("camera-preview-user"))
                            }
                        }
                        val hint = actual?.splitFallbackHint()
                        if (hint != null || !short) Text(
                            hint ?: if (actual == null) "Foto dan data contoh. Cubit untuk zoom."
                            else if (actual.config.enabled && actual.config.style.showEvidenceStamp)
                                "Data kamera. Kode muncul setelah memotret."
                            else "Data kamera tanpa cap bukti.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag("camera-preview-explanation"),
                        )
                        key(scene, choice, showActual) {
                            ZoomableScene(sample, context, scene, short, Modifier.weight(1f).fillMaxWidth(), actual)
                        }
                        fun choose(action: (ReportPhotoWatermarkConfigV1) -> Unit) {
                            inspecting = null
                            show = false
                            action(sample) // Never copy the presentation-only metadata or sample logo.
                        }
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (presets) {
                                OutlinedButton(
                                    onClick = { choose(onApply) }, enabled = enabled,
                                    contentPadding = PaddingValues(horizontal = 8.dp),
                                    modifier = Modifier.weight(1f).heightIn(min = 50.dp)
                                        .testTag("camera-preset-customize"),
                                ) { Text("Sesuaikan") }
                            }
                            Button(
                                onClick = { choose(onUsePreset ?: onApply) }, enabled = enabled,
                                contentPadding = PaddingValues(horizontal = 8.dp),
                                modifier = Modifier.weight(1.35f).heightIn(min = 50.dp)
                                    .testTag("camera-design-apply"),
                            ) { Text(if (presets) "Gunakan preset" else "Gunakan desain") }
                        }
                    }
                }
            }
        }
    }
}

/** Rail and gallery use the same scene/renderer. The metadata is illustrative, never persisted. */
@Composable
private fun ChoiceCard(
    design: StampDesign,
    sample: ReportPhotoWatermarkConfigV1,
    context: CameraStampContext,
    scene: String,
    isCurrent: Boolean,
    enabled: Boolean,
    modifier: Modifier,
    compact: Boolean,
    onOpen: () -> Unit,
) {
    val shape = RoundedCornerShape(if (compact) 12.dp else 16.dp)
    val color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    val prefix = if (compact) "camera-builtin-" else "camera-design-"
    Column(
        modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceVariant)
            .border(if (isCurrent) 3.dp else 1.dp, color, shape)
            .clickable(enabled = enabled, onClickLabel = "Lihat foto utuh", onClick = onOpen)
            .testTag(prefix + design.name.lowercase(Locale.ROOT))
            .semantics { selected = isCurrent },
    ) {
        StampScenePreview(sample, context, Modifier.fillMaxWidth().aspectRatio(sceneRatio(scene)), scene)
        Row(Modifier.fillMaxWidth().padding(if (compact) 10.dp else 14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            Text(design.label, style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f))
            if (isCurrent && !compact) Text("Terpilih", color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun ZoomableScene(
    config: ReportPhotoWatermarkConfigV1,
    context: CameraStampContext,
    scene: String,
    short: Boolean,
    modifier: Modifier,
    actualMark: CameraStamp?,
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var size by remember { mutableStateOf(IntSize.Zero) }
    fun zoom(to: Float, delta: Offset = Offset.Zero) {
        val next = to.coerceIn(1f, 6f)
        // Fit uses the photograph, not its letterboxed viewport. Panning must
        // never expose additional blank canvas along the shorter axis.
        val ratio = sceneRatio(scene)
        val fitW = minOf(size.width.toFloat(), size.height * ratio)
        val dx = ((fitW * next - size.width) / 2f).coerceAtLeast(0f)
        val dy = ((fitW / ratio * next - size.height) / 2f).coerceAtLeast(0f)
        val moved = pan * (next / scale) + delta
        pan = Offset(moved.x.coerceIn(-dx, dx), moved.y.coerceIn(-dy, dy))
        scale = next
    }
    val transform = rememberTransformableState { centroid, change, offset, _ ->
        val center = Offset(size.width / 2f, size.height / 2f)
        val focus = if (centroid.isSpecified) center - centroid else Offset.Zero
        val next = (scale * change).coerceIn(1f, 6f)
        zoom(next, focus * (next / scale - 1f) + offset)
    }
    fun zoomToStamp() {
        // The button must enlarge the selected stamp, not move a corner stamp
        // outside the visible part of the photograph on the first tap.
        val style = config.style
        val x = when {
            style.center != StampCenter.NONE -> 0f
            style.corner.isRight -> -size.width / 2f
            else -> size.width / 2f
        }
        val y = when (style.center) {
            StampCenter.TOP -> size.height / 2f
            StampCenter.MIDDLE -> 0f
            StampCenter.BOTTOM -> -size.height / 2f
            StampCenter.NONE -> if (style.corner.isTop) size.height / 2f else -size.height / 2f
        }
        val next = (scale * 1.6f).coerceAtMost(6f)
        zoom(next, Offset(x, y) * (next / scale - 1f))
    }
    Column(modifier) {
        Box(
            Modifier.fillMaxWidth().weight(1f).onSizeChanged { size = it; zoom(scale) }
                .background(Color(0xff132320)).clipToBounds()
                .testTag("camera-design-full")
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = { at ->
                        val focus = Offset(size.width / 2f, size.height / 2f) - at
                        if (scale > 1f) zoom(1f) else zoom(3f, focus * 2f)
                    })
                }.transformable(transform),
        ) {
            StampScenePreview(config, context, Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = pan.x
                translationY = pan.y
            }, scene, actualMark = actualMark)
        }
        if (!short) Row(
            Modifier.align(Alignment.CenterHorizontally).horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton({ zoom(scale / 1.6f) }, enabled = scale > 1f,
                modifier = Modifier.testTag("camera-design-zoom-out")) { Text("Perkecil") }
            TextButton({ zoom(1f) }, modifier = Modifier.testTag("camera-design-zoom-reset")) {
                Text((scale * 100f).roundToInt().toString() + "%")
            }
            TextButton({ zoomToStamp() }, enabled = scale < 6f,
                modifier = Modifier.testTag("camera-design-zoom-in")) { Text("Perbesar") }
        }
    }
}
