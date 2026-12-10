package com.fotolapor.poc.watermark

import org.json.JSONException
import org.json.JSONObject

/** Versioned report-owned photo overlay choices. Source-consent choices live on the report separately. */
data class ReportPhotoWatermarkConfigV1(
    val enabled: Boolean = true,
    val includeDate: Boolean = true,
    val includeTime: Boolean = false,
    val includeLocation: Boolean = false,
    val includeStaff: Boolean = false,
    val includeJob: Boolean = false,
    val includeNote: Boolean = false,
    val customNote: String = "",
    val version: Int = VERSION,
    val style: PhotoWatermarkStyle = PhotoWatermarkStyle.DEFAULT,
) {
    init {
        require(version == VERSION) { "Versi watermark foto tidak didukung." }
    }

    fun rendererConfig(watermarkGps: Boolean): PhotoWatermarkConfig = PhotoWatermarkConfig(
        enabled = enabled,
        includeDate = includeDate,
        includeTime = includeTime,
        includeLocation = includeLocation,
        includeGps = watermarkGps,
        includeStaff = includeStaff,
        includeJob = includeJob,
        includeNote = includeNote,
        style = style,
    )

    companion object {
        const val VERSION = 1
        const val DEFAULT_JSON = "{\"version\":1,\"enabled\":true,\"includeDate\":true," +
            "\"includeTime\":false,\"includeLocation\":false,\"includeStaff\":false," +
            "\"includeJob\":false,\"includeNote\":false,\"customNote\":\"\"}"

        fun fromTemplate(defaults: PhotoWatermarkConfig): ReportPhotoWatermarkConfigV1 =
            ReportPhotoWatermarkConfigV1(
                enabled = defaults.enabled,
                includeDate = defaults.includeDate,
                includeTime = defaults.includeTime,
                includeLocation = defaults.includeLocation,
                includeStaff = defaults.includeStaff,
                includeJob = defaults.includeJob,
                includeNote = defaults.includeNote,
                style = defaults.style,
            )
    }
}

object ReportPhotoWatermarkConfigJson {
    fun encode(config: ReportPhotoWatermarkConfigV1): String {
        require(config.version == ReportPhotoWatermarkConfigV1.VERSION)
        return JSONObject()
            .put("version", config.version)
            .put("enabled", config.enabled)
            .put("includeDate", config.includeDate)
            .put("includeTime", config.includeTime)
            .put("includeLocation", config.includeLocation)
            .put("includeStaff", config.includeStaff)
            .put("includeJob", config.includeJob)
            .put("includeNote", config.includeNote)
            .put("customNote", config.customNote)
            .put("style", config.style.toJsonOverride())
            .toString()
    }

    fun decode(encoded: String): ReportPhotoWatermarkConfigV1 {
        try {
            val json = JSONObject(encoded)
            val version = json.getInt("version")
            require(version == ReportPhotoWatermarkConfigV1.VERSION) {
                "Versi watermark foto $version tidak didukung."
            }
            return ReportPhotoWatermarkConfigV1(
                enabled = json.getBoolean("enabled"),
                includeDate = json.getBoolean("includeDate"),
                includeTime = json.getBoolean("includeTime"),
                includeLocation = json.getBoolean("includeLocation"),
                includeStaff = json.getBoolean("includeStaff"),
                includeJob = json.getBoolean("includeJob"),
                includeNote = json.getBoolean("includeNote"),
                customNote = json.getString("customNote"),
                version = version,
                style = json.photoWatermarkStyle(),
            )
        } catch (failure: JSONException) {
            throw IllegalArgumentException("Konfigurasi watermark foto tidak valid.", failure)
        }
    }
}

internal fun PhotoWatermarkStyle.toJsonOverride(): JSONObject? =
    if (this == PhotoWatermarkStyle.DEFAULT) null else JSONObject()
        .put("opacityPercent", opacityPercent)
        .put("corner", corner.name)

internal fun JSONObject.photoWatermarkStyle(): PhotoWatermarkStyle {
    if (!has("style")) return PhotoWatermarkStyle.DEFAULT
    val style = getJSONObject("style")
    return PhotoWatermarkStyle(
        opacityPercent = style.getInt("opacityPercent"),
        corner = PhotoWatermarkCorner.valueOf(style.getString("corner")),
    )
}
