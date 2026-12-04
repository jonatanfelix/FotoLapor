package com.fotolapor.poc.report.data

internal enum class PhotoLocationSource { DEVICE, EXIF }

internal data class PhotoLocation(
    val latitude: Double,
    val longitude: Double,
    val source: PhotoLocationSource,
    val accuracyMeters: Double? = null,
    val capturedAtEpochMs: Long? = null,
) {
    init {
        require(latitude.isFinite() && latitude in -90.0..90.0)
        require(longitude.isFinite() && longitude in -180.0..180.0)
        require(accuracyMeters == null || accuracyMeters.isFinite() && accuracyMeters >= 0.0)
        require(capturedAtEpochMs == null || capturedAtEpochMs > 0L)
        require(source == PhotoLocationSource.DEVICE || (accuracyMeters == null && capturedAtEpochMs == null))
    }
}
