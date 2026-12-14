package com.fotolapor.poc.report

import com.fotolapor.poc.report.data.PhotoLocation
import com.fotolapor.poc.report.data.PhotoLocationSource
import com.fotolapor.poc.report.data.ReportDraft
import com.fotolapor.poc.report.data.ReportPhotoWatermarkSettings
import com.fotolapor.poc.watermark.PhotoWatermarkMetadata
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import com.fotolapor.poc.watermark.ReportWatermarkSnapshot
import com.fotolapor.poc.watermark.StampDesign
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Caller supplies only the profile fields authorized for this camera/session.
 * Never use the currently active report as a fallback for a Quick shot. */
internal data class CameraStampContext(
    val company: String? = null, val operator: String? = null,
    val job: String? = null, val customer: String? = null, val location: String? = null,
    val stage: String? = null, val logoPngBase64: String? = null,
    val phone: String? = null, val email: String? = null, val address: String? = null,
    val accentHex: String? = null,
)

/** Camera preview and shutter use the same resolver. No lookup of an active report or draft
 * after the shutter; the repository still rechecks consent at durable commit. */
internal data class CameraStamp(
    val config: ReportPhotoWatermarkConfigV1,
    val lines: List<String>,
    val location: PhotoLocation?,
)

internal fun cameraStampAt(
    timeMillis: Long,
    settings: ReportPhotoWatermarkSettings,
    location: PhotoLocation?,
    fineLocationGranted: Boolean,
    reportMetadata: ReportDraft? = null,
    context: CameraStampContext = CameraStampContext(),
): CameraStamp {
    // A report-only identity must not sneak into an AutoLapor capture via staffName.
    val legacy = reportMetadata?.takeUnless { it.templateId.startsWith("builtin.auto.") }
    val original = settings.config
    val style = original.style
    val modern = style.design != StampDesign.LEGACY
    val logo = when {
        !original.enabled -> null
        style.useProfileLogo -> context.logoPngBase64?.takeIf { it.isNotBlank() }
        else -> style.logoPngBase64
    }
    // Resolve only while previewing or taking a NEW photo. Historical evidence is decoded
    // directly, never upgraded or re-bound to the current profile. Keep ordinary non-catalog
    // custom styles intact; an existing R2 split in camera settings also gets the fix.
    fun clean(value: String?) = value?.map { if (it.isISOControl()) ' ' else it }?.joinToString("")
        ?.trim()?.takeUnless { it.isEmpty() || it == "-" }
    val company = if (original.enabled && style.includeCompany) clean(context.company) else null
    val revision = if (style.design == StampDesign.SPLIT && style.catalogLayout) 2 else style.catalogRevision
    val config = original.copy(style = style.copy(
        logoPngBase64 = logo, useProfileLogo = false, catalogRevision = revision,
        splitCompany = revision == 2 && style.design == StampDesign.SPLIT && company != null,
    ))
    // Match PhotoRepository's freshness check even if the preview was open for hours.
    val allowed = location?.takeIf {
        val timestamp = it.capturedAtEpochMs
        config.enabled && settings.watermarkGps && settings.allowDeviceGps && fineLocationGranted &&
            it.source == PhotoLocationSource.DEVICE && timestamp != null &&
            it.latitude in -90.0..90.0 && it.longitude in -180.0..180.0 &&
            timeMillis - timestamp in 0L..(15L * 60 * 1_000)
    }
    if (!config.enabled) return CameraStamp(config, emptyList(), null)
    val date = Date(timeMillis)
    val metadata = PhotoWatermarkMetadata(
        date = SimpleDateFormat(style.datePattern.pattern, Locale.forLanguageTag("id-ID")).format(date),
        time = SimpleDateFormat(if (style.clock12) "hh:mm a" else "HH:mm", Locale.US).format(date),
        location = (context.location ?: legacy?.locationText)?.takeUnless { it.isBlank() || it == "-" }
            ?.let { if (modern) "Lokasi: $it" else it },
        // Keep raw coordinates as a separate line: the existing consent revocation
        // contract recognizes and removes this exact format even for signed rows.
        gps = allowed?.let { String.format(Locale.ROOT, "%.5f, %.5f", it.latitude, it.longitude) },
        staff = (context.operator ?: legacy?.staffName)?.takeUnless { it == "-" },
        job = context.job ?: legacy?.title,
        note = config.customNote,
    )
    val lines = ReportWatermarkSnapshot.create(config.rendererConfig(settings.watermarkGps)).linesFor(metadata)
    if (!modern) return CameraStamp(config, lines, allowed)
    val fields = buildList {
        company?.let(::add)
        if (style.includeStage) clean(context.stage)?.let(::add)
        addAll(lines)
        if (style.includeCustomer) clean(context.customer)?.let { add("Pelanggan: $it") }
        if (style.includeContact) listOf(context.phone, context.email, context.address)
            .mapNotNull(::clean).forEach(::add)
    }
    // Reorder only values that already passed the field and consent checks. Keep
    // the GPS row byte-for-byte recognizable by the existing revocation process.
    val headline = when (style.design) {
        StampDesign.FIELD, StampDesign.EDITORIAL, StampDesign.INSPECTION -> clean(metadata.job)
        StampDesign.LOCATION -> clean(metadata.location)
        StampDesign.COORDINATES -> metadata.gps
        StampDesign.STAGE -> clean(context.stage)
        StampDesign.CLOCK -> metadata.time
        else -> null
    }
    val ordered = if (headline != null && headline in fields) listOf(headline) + (fields - headline) else fields
    val presentation = when (style.design) {
        StampDesign.STAGE -> if (style.includeStage && headline != null && ordered.firstOrNull() == headline) {
            listOf("Tahap: $headline") + ordered.drop(1)
        } else ordered
        StampDesign.TECHNICAL -> ordered.map { line ->
            when (line) {
                metadata.gps -> line // Must remain a raw, independently removable coordinate row.
                metadata.date -> "Tanggal: $line"
                metadata.time -> "Waktu: $line"
                clean(metadata.staff) -> "Petugas: $line"
                clean(metadata.job) -> "Pekerjaan: $line"
                else -> line
            }
        }
        else -> ordered
    }
    return CameraStamp(config, presentation, allowed)
}

/** Only describes data the camera is actually allowed to show; never suggests sample identity. */
internal fun CameraStamp.splitFallbackHint(): String? {
    val style = config.style
    if (!config.enabled || style.design != StampDesign.SPLIT || style.splitCompany ||
        !style.logoPngBase64.isNullOrBlank()) return null
    return when {
        config.includeDate && config.includeTime && lines.size >= 2 ->
            "Tanpa nama atau logo: tanggal di kiri, waktu di kanan."
        lines.isEmpty() -> if (style.showEvidenceStamp) "Hanya cap bukti yang akan tampil."
            else "Belum ada data yang ditampilkan."
        else -> "Tanpa nama atau logo: hanya data yang tersedia ditampilkan."
    }
}
