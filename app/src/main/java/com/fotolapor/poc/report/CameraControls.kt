package com.fotolapor.poc.report

import androidx.camera.core.Camera
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.TorchState
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** Camera controls are capability-driven; no simulated zoom or focus state. */
@Composable
internal fun CameraMeteringOverlay(
    camera: Camera, view: PreviewView, grid: Boolean, enabled: Boolean, modifier: Modifier,
) {
    var focusPoint by remember(camera) { mutableStateOf<Offset?>(null) }
    var hint by remember(camera) { mutableStateOf<String?>(null) }
    val control = camera.cameraControl
    val info = camera.cameraInfo
    val executor = remember(view) { ContextCompat.getMainExecutor(view.context) }
    LaunchedEffect(hint, focusPoint) {
        if (hint != null || focusPoint != null) {
            delay(1450)
            hint = null
            focusPoint = null
        }
    }
    fun focus(at: Offset) {
        val action = FocusMeteringAction.Builder(view.meteringPointFactory.createPoint(at.x, at.y))
            .setAutoCancelDuration(3, TimeUnit.SECONDS).build()
        try {
            if (!info.isFocusMeteringSupported(action)) return
            focusPoint = at
            hint = "Mengukur fokus"
            val future = control.startFocusAndMetering(action)
            future.addListener({
                if (focusPoint != at) return@addListener
                hint = when (runCatching { future.get().isFocusSuccessful }.getOrNull()) {
                    true -> "Fokus"
                    false -> "Coba titik lain"
                    null -> null
                }
            }, executor)
        } catch (_: Exception) {
            hint = "Fokus belum tersedia"
        }
    }
    Box(
        modifier.testTag("camera-metering")
            .pointerInput(camera, enabled) { if (enabled) detectTapGestures { focus(it) } }
            .pointerInput(camera, enabled) {
                if (!enabled) return@pointerInput
                var target = info.zoomState.value?.zoomRatio ?: 1f
                detectTransformGestures { _, _, factor, _ ->
                    val zoom = info.zoomState.value ?: return@detectTransformGestures
                    if (factor == 1f || !factor.isFinite() || zoom.maxZoomRatio <= zoom.minZoomRatio) {
                        return@detectTransformGestures
                    }
                    target = (target * factor).coerceIn(zoom.minZoomRatio, zoom.maxZoomRatio)
                    try {
                        control.setZoomRatio(target)
                        hint = String.format(Locale.ROOT, "%.1f×", target)
                    } catch (_: Exception) {
                        hint = "Zoom belum tersedia"
                    }
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            if (grid) {
                for (i in 1..2) {
                    val x = size.width * i / 3f
                    val y = size.height * i / 3f
                    drawLine(Color.White.copy(alpha = .52f), Offset(x, 0f), Offset(x, size.height), 1.dp.toPx())
                    drawLine(Color.White.copy(alpha = .52f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                }
            }
            focusPoint?.let {
                drawCircle(Color.Black.copy(alpha = .5f), 25.dp.toPx(), it, style = Stroke(3.dp.toPx()))
                drawCircle(Color(0xffc0f5d8), 25.dp.toPx(), it, style = Stroke(1.5.dp.toPx()))
            }
        }
        hint?.let {
            Text(it, color = Color.White, style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.align(Alignment.Center).offset(y = (-42).dp)
                    .background(Color(0xd0132421), RoundedCornerShape(12.dp)).padding(8.dp)
                    .testTag("camera-metering-note"))
        }
    }
}

/** The primary lens control belongs by the shutter, not behind the tools menu. */
@Composable
internal fun CameraLensButton(
    front: Boolean, bound: Boolean, hasBoth: Boolean, enabled: Boolean, onSwitch: () -> Unit,
) {
    val current = if (front) "depan" else "belakang"
    val other = if (front) "belakang" else "depan"
    val label = when {
        !bound -> "Menyiapkan kamera"
        !hasBoth -> "Hanya kamera $current tersedia"
        else -> "Ganti ke kamera $other"
    }
    val active = bound && hasBoth && enabled
    Surface(
        onClick = onSwitch, enabled = active, shape = CircleShape,
        color = Color(0xff263e39), contentColor = if (active) Color.White else Color(0xffb8c6c1),
        modifier = Modifier.size(56.dp).testTag("camera-flip").semantics {
            contentDescription = label
            if (bound) stateDescription = "Kamera $current aktif"
        },
    ) {
        val ink = LocalContentColor.current
        Canvas(Modifier.fillMaxSize().padding(11.dp)) {
            val u = size.minDimension / 32f
            val line = 2.3f * u
            val stroke = Stroke(line, cap = StrokeCap.Round)
            // Two refresh arrows around a lens. Do not reflect the overlay or its glyphs.
            for (turn in 0..1) {
                val dir = if (turn == 0) 1f else -1f
                fun at(x: Float, y: Float) = center + Offset(x * u * dir, y * u * dir)
                drawArc(ink, 196f + 180f * turn, 131f, false,
                    Offset(4 * u, 4 * u), Size(24 * u, 24 * u), style = stroke)
                drawLine(ink, at(10f, -6.5f), at(10f, -12f), line, StrokeCap.Round)
                drawLine(ink, at(10f, -6.5f), at(4.5f, -6.5f), line, StrokeCap.Round)
            }
            drawCircle(ink, 3.6f * u, center, style = stroke)
        }
    }
    Text(
        when {
            !bound -> "Balik"
            !hasBoth -> if (front) "Depan saja" else "Belakang saja"
            else -> "Balik"
        },
        color = Color.White, style = MaterialTheme.typography.labelSmall,
        modifier = Modifier.padding(top = 4.dp), maxLines = 2,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CameraToolsSheet(
    camera: Camera, view: PreviewView, imageCapture: ImageCapture, front: Boolean, canSwitch: Boolean,
    grid: Boolean, wide: Boolean, quality: Boolean,
    onGrid: (Boolean) -> Unit, onFlashOff: () -> Unit,
    onConfigure: (front: Boolean, wide: Boolean, quality: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val info = camera.cameraInfo
    val control = camera.cameraControl
    val executor = remember(view) { ContextCompat.getMainExecutor(view.context) }
    var notice by remember { mutableStateOf<String?>(null) }
    var torch by remember(camera) { mutableStateOf(info.torchState.value == TorchState.ON) }
    var targetFront by remember(camera) { mutableStateOf(front) }
    var targetWide by remember(camera) { mutableStateOf(wide) }
    var targetQuality by remember(camera) { mutableStateOf(quality) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Alat kamera", style = MaterialTheme.typography.titleLarge)
            if (canSwitch) {
                CameraSettingSwitch("Kamera depan", targetFront, true, "camera-switch-lens") { targetFront = it }
            } else {
                Text(if (front) "Hanya kamera depan tersedia." else "Hanya kamera belakang tersedia.",
                    style = MaterialTheme.typography.bodySmall)
            }
            if (targetFront) Text("Pratinjau seperti cermin. Foto dan watermark disimpan tanpa efek cermin.",
                style = MaterialTheme.typography.bodySmall)
            CameraSettingSwitch("Garis bantu", grid, true, "camera-show-grid", onGrid)
            CameraSettingSwitch("Bingkai lebar 16:9", targetWide, true, "camera-wide") { targetWide = it }
            if (targetWide) Text(
                "Target 16:9. Jika kamera memberi rasio lain, foto asli disimpan dan Anda akan diberi tahu.",
                style = MaterialTheme.typography.bodySmall,
            )
            CameraSettingSwitch("Utamakan kualitas", targetQuality, true, "camera-quality") { targetQuality = it }
            if (targetQuality) {
                Text("Pemrosesan foto dapat lebih lama.", style = MaterialTheme.typography.bodySmall)
            }
            if (targetFront == front) {
                if (info.hasFlashUnit()) {
                    CameraSettingSwitch("Lampu terus menyala", torch, true, "camera-torch") { turnOn ->
                        if (turnOn) {
                            imageCapture.flashMode = ImageCapture.FLASH_MODE_OFF
                            onFlashOff()
                        }
                        val future = control.enableTorch(turnOn)
                        future.addListener({
                            if (runCatching { future.get() }.isSuccess) torch = turnOn
                            else notice = "Lampu tidak dapat diatur sekarang."
                        }, executor)
                    }
                }
                val zoom = info.zoomState.value
                if (zoom != null && zoom.maxZoomRatio > zoom.minZoomRatio) {
                    var value by remember(camera) { mutableStateOf(zoom.zoomRatio) }
                    Text(String.format(Locale.ROOT, "Zoom %.1f×", value))
                    Slider(value, {
                        value = it
                        control.setZoomRatio(value)
                    }, valueRange = zoom.minZoomRatio..zoom.maxZoomRatio,
                        modifier = Modifier.semantics { contentDescription = "Zoom kamera" }.testTag("camera-zoom"))
                }
                val exposure = info.exposureState
                val range = exposure.exposureCompensationRange
                if (exposure.isExposureCompensationSupported && range.upper > range.lower) {
                    var index by remember(camera) { mutableIntStateOf(exposure.exposureCompensationIndex) }
                    Text(String.format(Locale.ROOT, "Pencahayaan %+.1f EV", index * exposure.exposureCompensationStep.toFloat()))
                    Slider(index.toFloat(), {
                        val newIndex = it.roundToInt().coerceIn(range.lower, range.upper)
                        if (index != newIndex) {
                            index = newIndex
                            val future = control.setExposureCompensationIndex(index)
                            future.addListener({
                                if (index == newIndex && runCatching { future.get() }.isFailure) {
                                    notice = "Perubahan pencahayaan tidak diterapkan."
                                    index = info.exposureState.exposureCompensationIndex
                                }
                            }, executor)
                        }
                    }, valueRange = range.lower.toFloat()..range.upper.toFloat(),
                        modifier = Modifier.semantics { contentDescription = "Pencahayaan kamera" }
                            .testTag("camera-exposure"))
                }
            }
            notice?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            Button(onClick = {
                if (targetFront != front || targetWide != wide || targetQuality != quality) {
                    onConfigure(targetFront, targetWide, targetQuality)
                }
                onDismiss()
            }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("camera-tools-apply")) {
                Text("Kembali ke kamera")
            }
        }
    }
}
