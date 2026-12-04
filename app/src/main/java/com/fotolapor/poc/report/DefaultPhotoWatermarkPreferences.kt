package com.fotolapor.poc.report

import com.fotolapor.poc.watermark.PhotoWatermarkConfig

data class DefaultPhotoWatermarkPreferences(
    val applyToNewReports: Boolean = false,
    val enabled: Boolean = true,
    val includeDate: Boolean = true,
    val includeTime: Boolean = false,
    val includeLocation: Boolean = false,
) {
    fun applyTo(templateDefaults: PhotoWatermarkConfig): PhotoWatermarkConfig =
        if (!applyToNewReports) {
            templateDefaults
        } else {
            templateDefaults.copy(
                enabled = enabled,
                includeDate = includeDate,
                includeTime = includeTime,
                includeLocation = includeLocation,
            )
        }
}
