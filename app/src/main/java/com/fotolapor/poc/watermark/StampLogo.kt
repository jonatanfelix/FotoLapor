package com.fotolapor.poc.watermark

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
import android.util.LruCache
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import java.io.IOException
import kotlin.math.roundToInt

/** Only normalized PNG pixels cross the profile / preset / signed-capture boundary.
 * A picker URI, original EXIF, mutable filesystem path and full-resolution image never do. */
internal object StampLogo {
    private const val MAX_FILE = 8 * 1024 * 1024
    private const val MAX_PNG = 8192
    private const val EDGE = 256
    private val cache = LruCache<String, Bitmap>(4)

    /** Blocking work. Caller dispatches to IO. */
    fun importPngBase64(resolver: ContentResolver, uri: Uri): String {
        require(uri.scheme == ContentResolver.SCHEME_CONTENT) { "Pilih gambar dari perangkat." }
        val bytes = resolver.openInputStream(uri)?.use { source ->
            val stream = ByteArrayOutputStream()
            val chunk = ByteArray(8192)
            while (true) {
                val n = source.read(chunk)
                if (n == -1) break
                require(n > 0 && stream.size() + n <= MAX_FILE) { "Ukuran logo maksimal 8 MB." }
                stream.write(chunk, 0, n)
            }
            stream.toByteArray()
        } ?: throw IOException("Gambar tidak dapat dibuka.")
        return normalize(bytes)
    }

    private fun bounds(data: ByteArray) = BitmapFactory.Options().apply {
        inJustDecodeBounds = true
        BitmapFactory.decodeByteArray(data, 0, data.size, this)
    }

    internal fun normalize(bytes: ByteArray): String {
        require(bytes.size in 1..MAX_FILE) { "Ukuran logo maksimal 8 MB." }
        val info = bounds(bytes)
        require(info.outMimeType == "image/png" || info.outMimeType == "image/jpeg") {
            "Pilih logo PNG atau JPEG."
        }
        require(info.outWidth in 1..16384 && info.outHeight in 1..16384 &&
            info.outWidth.toLong() * info.outHeight <= 40_000_000L) { "Dimensi logo terlalu besar." }
        val edge = maxOf(info.outWidth, info.outHeight)
        val options = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inSampleSize = 1
            while (edge / inSampleSize > EDGE * 2) inSampleSize *= 2
        }
        val source = requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)) {
            "Isi gambar tidak terbaca."
        }
        try {
            val exif = try { ExifInterface(bytes.inputStream()) } catch (_: IOException) { null }
            val rotate = exif?.rotationDegrees ?: 0
            val mirrored = exif?.isFlipped == true
            val upright = if (rotate == 0 && !mirrored) source else Bitmap.createBitmap(
                source, 0, 0, source.width, source.height,
                Matrix().apply {
                    if (mirrored) postScale(-1f, 1f)
                    postRotate(rotate.toFloat())
                }, true,
            )
            try {
                val longer = maxOf(upright.width, upright.height)
                var target = minOf(longer, EDGE)
                while (true) {
                    val ratio = target.toFloat() / longer
                    val image = Bitmap.createScaledBitmap(
                        upright, (upright.width * ratio).roundToInt().coerceAtLeast(1),
                        (upright.height * ratio).roundToInt().coerceAtLeast(1), true,
                    )
                    val png = try {
                        ByteArrayOutputStream().also { check(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                    } finally {
                        if (image !== upright) image.recycle()
                    }
                    if (png.size() <= MAX_PNG) return Base64.encodeToString(png.toByteArray(), Base64.NO_WRAP)
                    require(target > 32) { "Logo terlalu rumit. Coba gambar lain." }
                    target = maxOf(32, target * 3 / 4)
                }
            } finally {
                if (upright !== source) upright.recycle()
            }
        } finally {
            source.recycle()
        }
    }

    /** Shared read-only bitmap. Do not mutate or recycle it; callers may render concurrently. */
    fun decode(base64: String): Bitmap {
        require(base64.length in 1..10924) { "Ukuran logo tidak valid." }
        cache.get(base64)?.let { return it }
        val bytes = Base64.decode(base64, Base64.NO_WRAP)
        require(bytes.size in 1..MAX_PNG)
        val info = bounds(bytes)
        require(info.outWidth in 1..EDGE && info.outHeight in 1..EDGE && info.outMimeType == "image/png") {
            "Logo tidak valid."
        }
        return requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size)).also { cache.put(base64, it) }
    }
}
