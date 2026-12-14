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
        .apply {
            // Omit new defaults so re-encoding historical v1/v2 settings preserves the original bytes.
            if (!showEvidenceStamp) put("showEvidenceStamp", false)
            if (catalogLayout) put("catalogLayout", true)
            evidenceCode?.let {
                require(it != PhotoWatermarkStyle.PREVIEW_CODE) { "Kode pratinjau bukan bukti foto." }
                put("evidenceCode", it)
            }
            // A missing v2 block is *exactly* the old renderer. Do not change the
            // signed bytes of existing configs or repurpose legacy style defaults.
            if (design != StampDesign.LEGACY) {
                put("appearanceV2", JSONObject()
                    .put("design", design.name).put("center", center.name)
                    .apply {
                        // Omit both fields for old snapshots, including R2 catalog entries.
                        if (catalogRevision != 1) put("catalogRevision", catalogRevision)
                        if (splitCompany) put("splitCompany", true)
                    }
                    .put("font", font.name).put("textScale", textScale).put("bold", bold)
                    .put("textRgb", textRgb).put("panelRgb", panelRgb)
                    .put("backgroundOpacity", backgroundOpacity).put("alignment", alignment.name)
                    .put("padding", padding).put("spacing", spacing).put("margin", margin)
                    .put("datePattern", datePattern.name).put("clock12", clock12)
                    .put("includeCompany", includeCompany).put("includeCustomer", includeCustomer)
                    .put("includeStage", includeStage).put("includeContact", includeContact)
                    .put("useProfileLogo", useProfileLogo).put("logoPngBase64", logoPngBase64)
                    .put("logoRight", logoRight).put("logoSize", logoSize)
                    .put("logoGap", logoGap).put("logoOpacity", logoOpacity))
            }
        }

internal fun JSONObject.photoWatermarkStyle(): PhotoWatermarkStyle {
    if (!has("style")) return PhotoWatermarkStyle.DEFAULT
    val style = getJSONObject("style")
    val base = PhotoWatermarkStyle(
        opacityPercent = style.getInt("opacityPercent"),
        corner = PhotoWatermarkCorner.valueOf(style.getString("corner")),
        showEvidenceStamp = !style.has("showEvidenceStamp") || style.getBoolean("showEvidenceStamp"),
        catalogLayout = style.has("catalogLayout") && style.getBoolean("catalogLayout"),
        evidenceCode = if (style.has("evidenceCode")) style.getString("evidenceCode") else null,
    )
    if (!style.has("appearanceV2")) return base
    return with(style.getJSONObject("appearanceV2")) {
        base.copy(
            design = StampDesign.valueOf(getString("design")).also { require(it != StampDesign.LEGACY) },
            center = StampCenter.valueOf(getString("center")),
            catalogRevision = if (has("catalogRevision")) getInt("catalogRevision") else 1,
            splitCompany = has("splitCompany") && getBoolean("splitCompany"),
            font = StampFont.valueOf(getString("font")), textScale = getInt("textScale"),
            bold = getBoolean("bold"), textRgb = getInt("textRgb"), panelRgb = getInt("panelRgb"),
            backgroundOpacity = getInt("backgroundOpacity"),
            alignment = StampAlignment.valueOf(getString("alignment")),
            padding = getInt("padding"), spacing = getInt("spacing"), margin = getInt("margin"),
            datePattern = StampDate.valueOf(getString("datePattern")), clock12 = getBoolean("clock12"),
            includeCompany = getBoolean("includeCompany"), includeCustomer = getBoolean("includeCustomer"),
            includeStage = getBoolean("includeStage"), includeContact = getBoolean("includeContact"),
            useProfileLogo = getBoolean("useProfileLogo"),
            logoPngBase64 = if (has("logoPngBase64")) getString("logoPngBase64") else null,
            logoRight = getBoolean("logoRight"), logoSize = getInt("logoSize"),
            logoGap = getInt("logoGap"), logoOpacity = getInt("logoOpacity"),
        )
    }
}
