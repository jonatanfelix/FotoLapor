package com.fotolapor.poc.report

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.layout.LayoutPage

/** Small process cache for bundled, nonpersonal template examples; never reads user photos. */
internal object TemplatePreviewPhotoCache {
    private const val CACHE_KILOBYTES = 4 * 1024
    private val assetNames = listOf(
        "template-preview-photos/warehouse-panorama.jpg",
        "template-preview-photos/warehouse-shelves.jpg",
        "template-preview-photos/construction-interior.jpg",
    )
    private val cache = object : LruCache<String, Bitmap>(CACHE_KILOBYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    fun decodeForPage(context: Context, page: LayoutPage): Map<String, Bitmap> {
        val photos = page.elements.filterIsInstance<LayoutElement.Photo>()
        if (photos.isEmpty()) return emptyMap()
        val result = LinkedHashMap<String, Bitmap>(photos.size)
        photos.forEachIndexed { index, element ->
            val asset = when {
                element.photo.caption.contains("Rak", ignoreCase = true) -> assetNames[1]
                element.photo.caption.contains("Pengepakan", ignoreCase = true) -> assetNames[2]
                element.photo.caption.contains("AC", ignoreCase = true) ->
                    "template-preview-photos/air-conditioning-equipment.jpg"
                else -> assetNames[index % assetNames.size]
            }
            result[element.photo.id] = load(context.applicationContext, asset)
        }
        return result
    }

    private fun load(context: Context, asset: String): Bitmap = synchronized(cache) {
        cache.get(asset)?.let { return it }
        val options = BitmapFactory.Options().apply {
            inSampleSize = 2
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val bitmap = context.assets.open(asset).use { input ->
            BitmapFactory.decodeStream(input, null, options)
        } ?: error("Bundled template preview image is invalid: $asset")
        cache.put(asset, bitmap)
        bitmap
    }
}
