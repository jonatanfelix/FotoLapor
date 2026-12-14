package com.fotolapor.poc.report

import android.graphics.Bitmap
import kotlin.math.roundToInt

/** Maximum long-edge decode resolution for each photo copied into a new PDF export. */
enum class PdfImageQuality(
    val preferenceValue: String,
    val maxImageEdgePixels: Int,
    val title: String,
    val description: String,
) {
    ECONOMY(
        preferenceValue = "economy",
        maxImageEdgePixels = 1_200,
        title = "Ringan",
        description = "Foto PDF dibatasi hingga 1.200 piksel pada sisi panjang; foto asli tetap utuh.",
    ),
    STANDARD(
        preferenceValue = "standard",
        maxImageEdgePixels = 1_600,
        title = "Standar",
        description = "Foto PDF dibatasi hingga 1.600 piksel pada sisi panjang.",
    ),
    HIGH(
        preferenceValue = "high",
        maxImageEdgePixels = 2_400,
        title = "Tinggi",
        description = "Foto PDF dibatasi hingga 2.400 piksel pada sisi panjang; PDF dapat lebih besar.",
    );

    /** Preserve small sources and never upscale evidence. Limit sampling to one photo at a time. */
    internal fun sessionEdge(sourceLongEdge: Int): Int {
        require(sourceLongEdge > 0)
        val requested = when (this) {
            ECONOMY -> (sourceLongEdge * 0.60f).roundToInt().coerceAtLeast(640)
            STANDARD -> (sourceLongEdge * 0.82f).roundToInt().coerceAtLeast(800)
            HIGH -> sourceLongEdge
        }
        return minOf(requested, maxImageEdgePixels, sourceLongEdge)
    }

    /** Consumes the caller-owned decode. The exporter recycles the returned bitmap. */
    internal fun forSessionPdf(source: Bitmap): Bitmap {
        val longEdge = maxOf(source.width, source.height)
        val target = sessionEdge(longEdge)
        if (target == longEdge) return source
        val scale = target.toDouble() / longEdge
        val bitmap = try {
            Bitmap.createScaledBitmap(
                source,
                (source.width * scale).roundToInt().coerceAtLeast(1),
                (source.height * scale).roundToInt().coerceAtLeast(1),
                true,
            )
        } catch (failure: Throwable) {
            source.recycle()
            throw failure
        }
        if (source !== bitmap) source.recycle()
        return bitmap
    }

    companion object {
        fun fromPreferenceValue(value: String?): PdfImageQuality =
            values().firstOrNull { it.preferenceValue == value } ?: STANDARD

        fun fromMaxImageEdgePixels(value: Int): PdfImageQuality? =
            values().firstOrNull { it.maxImageEdgePixels == value }
    }
}
