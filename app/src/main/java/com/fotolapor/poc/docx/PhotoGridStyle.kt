package com.fotolapor.poc.docx

internal const val PHOTO_GRID_STYLE_SCHEMA_VERSION = 13

/** The ratio describes the frame, not the aspect of an individual report photo. */
enum class PhotoGridAspectRatio(val widthOverHeight: Float) {
    LANDSCAPE(4f / 3f),
    SQUARE(1f),
    PORTRAIT(3f / 4f),
    WIDE(16f / 9f),
}

/** Upper limit for frame height; columns may constrain the frame further. */
enum class PhotoGridSize(val maxHeightPoints: Float) {
    COMPACT(120f),
    STANDARD(168f),
    LARGE(220f),
}

data class PhotoGridStyle(
    val aspectRatio: PhotoGridAspectRatio = PhotoGridAspectRatio.LANDSCAPE,
    val gapPoints: Int = 12,
    val showCaption: Boolean = true,
    val showNumber: Boolean = false,
    val showBorder: Boolean = false,
    val size: PhotoGridSize = PhotoGridSize.STANDARD,
) {
    init {
        require(gapPoints in MIN_GAP_POINTS..MAX_GAP_POINTS) { "Jarak grid foto tidak valid." }
    }

    companion object {
        const val MIN_GAP_POINTS = 0
        const val MAX_GAP_POINTS = 24
    }
}
