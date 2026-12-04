package com.fotolapor.poc.report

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
        title = "Hemat",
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

    companion object {
        fun fromPreferenceValue(value: String?): PdfImageQuality =
            values().firstOrNull { it.preferenceValue == value } ?: STANDARD

        fun fromMaxImageEdgePixels(value: Int): PdfImageQuality? =
            values().firstOrNull { it.maxImageEdgePixels == value }
    }
}
