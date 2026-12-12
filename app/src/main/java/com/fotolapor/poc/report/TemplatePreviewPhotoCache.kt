package com.fotolapor.poc.report

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.layout.LayoutPage

// Resolve only bundled demo assets. Match whole words, so "acara" cannot turn a
// general report into AC maintenance and "gerak" is not mistaken for warehouse racks.
private val acLabel = Regex("""\bAC\b""", RegexOption.IGNORE_CASE)
private val siteLabel = Regex("""\b(proyek|konstruksi|pengepakan)\b""", RegexOption.IGNORE_CASE)
private val rackLabel = Regex("""\brak\b""", RegexOption.IGNORE_CASE)
private val sampleAssets = listOf(
    "template-preview-photos/warehouse-panorama.jpg",
    "template-preview-photos/warehouse-shelves.jpg",
    "template-preview-photos/construction-interior.jpg",
)

internal fun previewAssetForCaption(caption: String, fallbackIndex: Int): String = when {
    acLabel.containsMatchIn(caption) -> "template-preview-photos/air-conditioning-equipment.jpg"
    siteLabel.containsMatchIn(caption) -> sampleAssets[2]
    rackLabel.containsMatchIn(caption) -> sampleAssets[1]
    else -> sampleAssets[fallbackIndex % sampleAssets.size]
}

/** Small process cache for bundled, nonpersonal template examples; never reads user photos. */
internal object TemplatePreviewPhotoCache {
    private const val CACHE_KILOBYTES = 4 * 1024
    private val cache = object : LruCache<String, Bitmap>(CACHE_KILOBYTES) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    fun decodeForPage(context: Context, page: LayoutPage): Map<String, Bitmap> {
        val photos = page.elements.filterIsInstance<LayoutElement.Photo>()
        if (photos.isEmpty()) return emptyMap()
        val result = LinkedHashMap<String, Bitmap>(photos.size)
        photos.forEachIndexed { index, element ->
            val asset = previewAssetForCaption(element.photo.caption, index)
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
