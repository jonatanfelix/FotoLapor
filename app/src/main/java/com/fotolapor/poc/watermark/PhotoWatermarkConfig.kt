package com.fotolapor.poc.watermark

/** Immutable template defaults or per-report choices for photo metadata overlays. */
data class PhotoWatermarkConfig(
    val enabled: Boolean = true,
    val includeDate: Boolean = true,
    val includeTime: Boolean = false,
    val includeLocation: Boolean = false,
    val includeGps: Boolean = false,
    val includeStaff: Boolean = false,
    val includeJob: Boolean = false,
    val includeNote: Boolean = false,
    val style: PhotoWatermarkStyle = PhotoWatermarkStyle.DEFAULT,
)

enum class PhotoWatermarkCorner(val isTop: Boolean, val isRight: Boolean) {
    BOTTOM_LEFT(false, false),
    BOTTOM_RIGHT(false, true),
    TOP_LEFT(true, false),
    TOP_RIGHT(true, true),
}

data class PhotoWatermarkStyle(
    val opacityPercent: Int = 55,
    val corner: PhotoWatermarkCorner = PhotoWatermarkCorner.BOTTOM_LEFT,
) {
    init {
        require(opacityPercent in MIN_OPACITY..MAX_OPACITY)
    }

    companion object {
        const val MIN_OPACITY = 20
        const val MAX_OPACITY = 75
        val DEFAULT = PhotoWatermarkStyle()
    }
}

/** Already-authorized, locally available values; this type never reads location or EXIF data. */
data class PhotoWatermarkMetadata(
    val date: String? = null,
    val time: String? = null,
    val location: String? = null,
    val gps: String? = null,
    val staff: String? = null,
    val job: String? = null,
    val note: String? = null
)
