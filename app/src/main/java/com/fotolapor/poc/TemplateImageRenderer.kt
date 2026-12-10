package com.fotolapor.poc

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.Looper
import android.util.LruCache
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.layout.LayoutPlan
import com.fotolapor.poc.layout.LayoutRect
import java.io.IOException

/** Decodes only bounded derivatives for PDF and preview rendering; imported image bytes remain unchanged. */
object TemplateImageRenderer {
    private const val MAX_IMAGE_PIXELS = 16_000_000L
    private const val PDF_DECODE_PIXELS = 4_000_000L
    private const val PDF_CACHE_PIXELS = 4_000_000L
    private const val MAX_PDF_DECODE_PIXELS_PER_EXPORT = 32_000_000L
    private const val PREVIEW_TOTAL_PIXELS = 1_000_000L
    internal class PdfImageCache : AutoCloseable {
        private data class ImageKey(val partName: String, val bytes: ByteArray)

        private var decodedPixels = 0L
        private val images = object : LruCache<ImageKey, Bitmap>(PDF_CACHE_PIXELS.toInt()) {
            override fun sizeOf(key: ImageKey, value: Bitmap): Int =
                (value.width.toLong() * value.height).toInt()

            override fun entryRemoved(
                evicted: Boolean,
                key: ImageKey,
                oldValue: Bitmap,
                newValue: Bitmap?
            ) {
                if (oldValue !== newValue && !oldValue.isRecycled) oldValue.recycle()
            }
        }

        @Synchronized
        fun bitmapFor(image: LayoutElement.Image): Bitmap {
            val key = ImageKey(image.partName, image.bytes)
            images.get(key)?.let { return it }
            val remainingPixels = MAX_PDF_DECODE_PIXELS_PER_EXPORT - decodedPixels
            if (remainingPixels <= 0) {
                throw IOException("Template image rendering exceeds the export pixel budget")
            }
            val bitmap = decode(
                image.bytes,
                minOf(PDF_DECODE_PIXELS, remainingPixels),
                remainingPixels
            )
            decodedPixels += bitmap.width.toLong() * bitmap.height
            images.put(key, bitmap)
            return bitmap
        }

        @Synchronized
        fun draw(
            canvas: Canvas,
            image: LayoutElement.Image,
            onDecoded: ((Bitmap) -> Unit)? = null
        ) {
            val bitmap = bitmapFor(image)
            this@TemplateImageRenderer.draw(canvas, bitmap, image.bounds)
            onDecoded?.invoke(bitmap)
        }
        @Synchronized
        override fun close() {
            images.evictAll()
        }
    }

    fun draw(canvas: Canvas, bitmap: Bitmap, bounds: LayoutRect) {
        val target = RectF(bounds.left, bounds.top, bounds.right, bounds.bottom)
        val scale = minOf(target.width() / bitmap.width, target.height() / bitmap.height)
        val width = bitmap.width * scale
        val height = bitmap.height * scale
        val fitted = RectF(
            target.centerX() - width / 2f,
            target.centerY() - height / 2f,
            target.centerX() + width / 2f,
            target.centerY() + height / 2f
        )
        canvas.drawBitmap(bitmap, null, fitted, Paint(Paint.ANTI_ALIAS_FLAG))
    }

    /** Call from a worker; total decoded preview pixels are bounded across the whole layout plan. */
    fun decodePreviewImages(plan: LayoutPlan): Map<String, Bitmap> {
        check(Looper.myLooper() != Looper.getMainLooper()) {
            "Template preview image decoding must run off the main thread"
        }
        val sources = linkedMapOf<String, ByteArray>()
        plan.pages.forEach { page ->
            page.elements.forEach { element ->
                if (element is LayoutElement.Image && element.partName !in sources) {
                    sources[element.partName] = element.bytes
                }
            }
        }
        if (sources.isEmpty()) return emptyMap()

        val perImagePixelBudget = (PREVIEW_TOTAL_PIXELS / sources.size).coerceAtLeast(1L)
        val previews = linkedMapOf<String, Bitmap>()
        try {
            sources.forEach { (partName, bytes) ->
                previews[partName] = decode(bytes, perImagePixelBudget)
            }
            return previews
        } catch (failure: Exception) {
            previews.values.forEach(Bitmap::recycle)
            throw failure
        }
    }

    private fun decode(
        bytes: ByteArray,
        pixelBudget: Long,
        aggregatePixelBudget: Long? = null
    ): Bitmap {
        if (pixelBudget <= 0L) throw IOException("Template image decode budget is exhausted")
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val pixels = bounds.outWidth.toLong() * bounds.outHeight.toLong()
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0 || pixels > MAX_IMAGE_PIXELS) {
            throw IOException("Template image is invalid")
        }
        var sampleSize = 1
        fun sampledPixels(): Long {
            val width = (bounds.outWidth.toLong() + sampleSize - 1) / sampleSize
            val height = (bounds.outHeight.toLong() + sampleSize - 1) / sampleSize
            return width * height
        }
        while (sampledPixels() > pixelBudget) sampleSize *= 2
        if (aggregatePixelBudget != null && sampledPixels() > aggregatePixelBudget) {
            throw IOException("Template image rendering exceeds the export pixel budget")
        }
        val bitmap = BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sampleSize }
        ) ?: throw IOException("Template image is invalid")
        val decodedPixels = bitmap.width.toLong() * bitmap.height
        if (decodedPixels > pixelBudget ||
            aggregatePixelBudget != null && decodedPixels > aggregatePixelBudget) {
            bitmap.recycle()
            throw IOException("Template image exceeds the decode pixel budget")
        }
        return bitmap
    }
}
