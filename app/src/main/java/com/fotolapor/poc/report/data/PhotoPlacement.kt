package com.fotolapor.poc.report.data

import org.json.JSONObject

internal const val DEFAULT_PHOTO_PLACEMENT_JSON =
    "{\"version\":1,\"fitMode\":\"CONTAIN\",\"focalX\":5000,\"focalY\":5000,\"zoomPermille\":1000}"

enum class PhotoFitMode {
    CONTAIN,
    COVER,
}

data class PhotoPlacementV1(
    val fitMode: PhotoFitMode = PhotoFitMode.CONTAIN,
    val focalX: Int = 5_000,
    val focalY: Int = 5_000,
    val zoomPermille: Int = 1_000,
) {
    val version: Int get() = 1

    init {
        require(focalX in 0..10_000) { "Focal X must be between 0 and 10000." }
        require(focalY in 0..10_000) { "Focal Y must be between 0 and 10000." }
        require(zoomPermille in 1_000..4_000) { "Zoom must be between 1000 and 4000 permille." }
        if (fitMode == PhotoFitMode.CONTAIN) {
            require(focalX == 5_000 && focalY == 5_000 && zoomPermille == 1_000) {
                "CONTAIN placement must use its centered 1x defaults."
            }
        }
    }

    fun withFitMode(mode: PhotoFitMode): PhotoPlacementV1 = when (mode) {
        PhotoFitMode.CONTAIN -> DEFAULT
        PhotoFitMode.COVER -> copy(fitMode = PhotoFitMode.COVER)
    }

    fun moveFocalPoint(deltaX: Int = 0, deltaY: Int = 0): PhotoPlacementV1 =
        copy(
            focalX = (focalX.toLong() + deltaX).coerceIn(0L, 10_000L).toInt(),
            focalY = (focalY.toLong() + deltaY).coerceIn(0L, 10_000L).toInt(),
        )

    fun adjustZoom(deltaPermille: Int): PhotoPlacementV1 =
        copy(zoomPermille = (zoomPermille.toLong() + deltaPermille).coerceIn(1_000L, 4_000L).toInt())

    companion object {
        val DEFAULT = PhotoPlacementV1()
    }
}

internal object PhotoPlacementJson {
    private val expectedKeys = setOf("version", "fitMode", "focalX", "focalY", "zoomPermille")

    fun encode(placement: PhotoPlacementV1): String =
        "{\"version\":${placement.version},\"fitMode\":\"${placement.fitMode.name}\"," +
            "\"focalX\":${placement.focalX},\"focalY\":${placement.focalY}," +
            "\"zoomPermille\":${placement.zoomPermille}}"

    fun decode(serialized: String): PhotoPlacementV1 {
        val json = JSONObject(serialized)
        require(json.length() == expectedKeys.size && expectedKeys.all(json::has)) {
            "Photo placement JSON has an unsupported shape."
        }
        require(integer(json, "version") == 1) { "Unsupported photo placement version." }
        val fitModeName = json.get("fitMode") as? String
            ?: throw IllegalArgumentException("Photo placement fit mode is invalid.")
        val fitMode = PhotoFitMode.values().firstOrNull { it.name == fitModeName }
            ?: throw IllegalArgumentException("Photo placement fit mode is unsupported.")
        return PhotoPlacementV1(
            fitMode = fitMode,
            focalX = integer(json, "focalX"),
            focalY = integer(json, "focalY"),
            zoomPermille = integer(json, "zoomPermille"),
        )
    }

    private fun integer(json: JSONObject, key: String): Int {
        val value = json.get(key)
        require(value is Int || value is Long) { "Photo placement $key must be an integer." }
        val longValue = (value as Number).toLong()
        require(longValue in Int.MIN_VALUE.toLong()..Int.MAX_VALUE.toLong()) {
            "Photo placement $key is outside the supported integer range."
        }
        return longValue.toInt()
    }
}

data class NormalizedPhotoRect(
    val left: Double,
    val top: Double,
    val right: Double,
    val bottom: Double,
) {
    init {
        require(left.isFinite() && top.isFinite() && right.isFinite() && bottom.isFinite())
        require(left in 0.0..1.0 && top in 0.0..1.0 && right in 0.0..1.0 && bottom in 0.0..1.0)
        require(left < right && top < bottom)
    }

    val width: Double get() = right - left
    val height: Double get() = bottom - top
}

data class PhotoCropGeometry(
    val orientedWidth: Int,
    val orientedHeight: Int,
    val sourceRect: NormalizedPhotoRect,
    val destinationRect: NormalizedPhotoRect,
)

object PhotoCropResolver {
    private val unitRect = NormalizedPhotoRect(0.0, 0.0, 1.0, 1.0)

    fun resolve(
        sourceWidth: Int,
        sourceHeight: Int,
        orientationDegrees: Int,
        frameWidth: Double,
        frameHeight: Double,
        placement: PhotoPlacementV1,
    ): PhotoCropGeometry {
        require(sourceWidth > 0 && sourceHeight > 0) { "Photo dimensions must be positive." }
        require(
            orientationDegrees == 0 || orientationDegrees == 90 ||
                orientationDegrees == 180 || orientationDegrees == 270,
        ) { "EXIF orientation must be 0, 90, 180, or 270 degrees." }
        require(frameWidth.isFinite() && frameHeight.isFinite() && frameWidth > 0.0 && frameHeight > 0.0) {
            "Frame dimensions must be finite and positive."
        }
        val swapsDimensions = orientationDegrees == 90 || orientationDegrees == 270
        val orientedWidth = if (swapsDimensions) sourceHeight else sourceWidth
        val orientedHeight = if (swapsDimensions) sourceWidth else sourceHeight
        val sourceAspect = orientedWidth.toDouble() / orientedHeight
        val frameAspect = frameWidth / frameHeight

        if (placement.fitMode == PhotoFitMode.CONTAIN) {
            val scale = minOf(frameWidth / orientedWidth, frameHeight / orientedHeight)
            val displayedWidth = ((orientedWidth * scale) / frameWidth).coerceIn(0.0, 1.0)
            val displayedHeight = ((orientedHeight * scale) / frameHeight).coerceIn(0.0, 1.0)
            val left = (1.0 - displayedWidth) / 2.0
            val top = (1.0 - displayedHeight) / 2.0
            return PhotoCropGeometry(
                orientedWidth,
                orientedHeight,
                unitRect,
                NormalizedPhotoRect(left, top, left + displayedWidth, top + displayedHeight),
            )
        }

        val baseWidth: Double
        val baseHeight: Double
        if (sourceAspect > frameAspect) {
            baseWidth = frameAspect / sourceAspect
            baseHeight = 1.0
        } else {
            baseWidth = 1.0
            baseHeight = sourceAspect / frameAspect
        }
        val zoom = placement.zoomPermille / 1_000.0
        val cropWidth = baseWidth / zoom
        val cropHeight = baseHeight / zoom
        val focalX = placement.focalX / 10_000.0
        val focalY = placement.focalY / 10_000.0
        val left = (focalX - cropWidth / 2.0).coerceIn(0.0, 1.0 - cropWidth)
        val top = (focalY - cropHeight / 2.0).coerceIn(0.0, 1.0 - cropHeight)

        return PhotoCropGeometry(
            orientedWidth,
            orientedHeight,
            NormalizedPhotoRect(left, top, left + cropWidth, top + cropHeight),
            unitRect,
        )
    }
}
