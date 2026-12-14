package com.fotolapor.poc.report

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.RectF
import android.util.Base64
import android.util.LruCache
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.layout.LayoutRect
import com.fotolapor.poc.report.data.PhotoLocation
import com.fotolapor.poc.report.data.PhotoLocationSource
import com.fotolapor.poc.report.data.ReportPhotoWatermarkSettings
import com.fotolapor.poc.watermark.PhotoWatermarkRenderer
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import com.fotolapor.poc.watermark.StampDesign
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal val stampScenes = linkedMapOf(
    "day_wide" to "Siang · lebar", "night_wide" to "Malam · lebar",
    "day_tall" to "Siang · tegak", "night_tall" to "Malam · tegak",
)

private data class Scene(val photo: Bitmap, val hash: String)

/** Two most recent scenes. Only one decode for all cards, no bitmaps in saved state. */
private object ScenePool {
    private val cache = LruCache<String, Scene>(2)
    @Synchronized fun load(context: Context, name: String): Scene {
        require(name in stampScenes || name == PRINTER_EXAMPLE_SCENE)
        cache[name]?.let { return it }
        val path = if (name == PRINTER_EXAMPLE_SCENE) "template-preview-photos/$name.jpg"
            else "watermark_scenes/$name.jpg"
        val bytes = context.assets.open(path).use { it.readBytes() }
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") {
            "%02x".format(Locale.ROOT, it.toInt() and 255)
        }
        val photo = requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size))
        return Scene(photo, digest).also { cache.put(name, it) }
    }
}

/** Original sample symbol. Never written into a user's profile, preset or capture. */
private val exampleLogo by lazy {
    val bitmap = Bitmap.createBitmap(104, 104, Bitmap.Config.ARGB_8888)
    try {
        val canvas = android.graphics.Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xff07836a.toInt() }
        canvas.drawRoundRect(0f, 0f, 104f, 104f, 24f, 24f, paint)
        paint.color = android.graphics.Color.WHITE
        paint.strokeWidth = 12f
        paint.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(21f, 71f, 49f, 27f, paint)
        canvas.drawLine(49f, 27f, 80f, 71f, paint)
        canvas.drawCircle(50f, 66f, 8f, paint)
        ByteArrayOutputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            Base64.encodeToString(it.toByteArray(), Base64.NO_WRAP)
        }
    } finally {
        bitmap.recycle()
    }
}

internal fun sampleStampContext() = CameraStampContext(
    company = "Aruna Teknik", job = "Inspeksi unit", operator = "Dina",
    stage = "Sesudah", location = "Gedung A, Palembang", customer = "Tim Operasional",
    logoPngBase64 = exampleLogo,
)

internal fun stampExampleTime(): Long = Calendar.getInstance().apply {
    clear()
    set(2026, Calendar.DECEMBER, 12, 14, 38)
}.timeInMillis

/** Illustrative values only, never device location. Use the same resolver as a real shutter. */
internal fun stampExample(
    config: ReportPhotoWatermarkConfigV1,
    sourceHexSha256: String,
    context: CameraStampContext = sampleStampContext(),
): CameraStamp {
    val exampleTime = stampExampleTime()
    val showCoordinates = config.style.design == StampDesign.COORDINATES
    val demonstrationPoint = if (showCoordinates) {
        PhotoLocation(-2.99083, 104.75661, PhotoLocationSource.DEVICE, capturedAtEpochMs = exampleTime)
    } else null
    val stamp = cameraStampAt(
        exampleTime, ReportPhotoWatermarkSettings(config, showCoordinates, false, showCoordinates),
        demonstrationPoint, showCoordinates, context = context,
    )
    return if (!config.enabled) stamp else stamp.copy(
        config = stamp.config.copy(style = stamp.config.style.withSourceStamp(sourceHexSha256)),
    )
}

/** Fitted, uncropped scene with the same Canvas pass used by the sealed JPEG. */
@Composable
internal fun StampScenePreview(
    config: ReportPhotoWatermarkConfigV1,
    context: CameraStampContext,
    modifier: Modifier,
    scene: String = "day_wide",
    /** If set, draw only the already-authorized camera data over this example background. */
    actualMark: CameraStamp? = null,
) {
    val application = LocalContext.current.applicationContext
    key(scene) {
        val photo by produceState<Scene?>(null, scene) {
            value = withContext(Dispatchers.IO) { ScenePool.load(application, scene) }
        }
        val loaded = photo
        Box(modifier.background(Color(0xff132320)), contentAlignment = Alignment.Center) {
            if (loaded == null) {
                CircularProgressIndicator(modifier = Modifier.size(22.dp), color = Color.White)
            } else {
                val stamp = remember(config, context, loaded.hash, actualMark) {
                    // A preview has no original image yet. In particular never bind the sample
                    // scene's hash or simulated GPS to the user's preview, not even for missing data.
                    if (actualMark == null) stampExample(config, loaded.hash, context)
                    else actualMark.copy(config = actualMark.config.copy(
                        style = actualMark.config.style.forEvidencePreview(actualMark.config.enabled)))
                }
                val pixelPaint = remember { Paint(Paint.FILTER_BITMAP_FLAG) }
                Canvas(Modifier.fillMaxSize().testTag("stamp-scene-ready-" +
                    config.style.design.name.lowercase(Locale.ROOT)).semantics {
                    contentDescription = if (actualMark == null)
                        "Contoh " + config.style.design.label + ", " + stampScenes[scene]
                    else "Data saya, " + config.style.design.label + ": " + stamp.lines.joinToString(", ")
                }) {
                    val image = loaded.photo
                    val scale = minOf(size.width / image.width, size.height / image.height)
                    val w = image.width * scale
                    val h = image.height * scale
                    val native = drawContext.canvas.nativeCanvas
                    val saved = native.save()
                    try {
                        native.translate((size.width - w) / 2f, (size.height - h) / 2f)
                        native.drawBitmap(image, null, RectF(0f, 0f, w, h), pixelPaint)
                        if (config.enabled) PhotoWatermarkRenderer.draw(
                            native, LayoutRect(0f, 0f, w, h), stamp.lines, stamp.config.style,
                        )
                    } finally {
                        native.restoreToCount(saved)
                    }
                }
            }
        }
    }
}
