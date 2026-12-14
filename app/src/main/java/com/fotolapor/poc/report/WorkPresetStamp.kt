package com.fotolapor.poc.report

import com.fotolapor.poc.report.data.AutoLaporPreset
import com.fotolapor.poc.report.data.AutoLaporProfileRow
import com.fotolapor.poc.report.data.forCamera
import com.fotolapor.poc.report.data.workDesign
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1

/** Unknown named choices fail closed: never substitute a different customer's branding. */
internal fun List<WatermarkPreset>.workStamp(namedId: String): WatermarkPreset? {
    namedId.workDesign()?.let { design ->
        return builtInWatermarkPreset(design)
    }
    if (namedId.isNotBlank()) return requireNotNull(singleOrNull { it.id == namedId }) {
        "Watermark tidak tersedia. Edit preset pekerjaan, lalu pilih desain lain."
    }
    check(count { it.isDefault } <= 1) { "Periksa pilihan watermark utama." }
    return firstOrNull { it.isDefault }
}

/** Shared by the preview and the transaction. No active session, camera notes or GPS permissions. */
internal fun AutoLaporPreset.workProfile(saved: AutoLaporProfileRow): AutoLaporProfileRow =
    if (useProfile) saved else AutoLaporProfileRow(watermarkMask = 0, reportMask = 0)

internal fun AutoLaporPreset.workSnapshotStamp(
    saved: AutoLaporProfileRow,
    selected: ReportPhotoWatermarkConfigV1?,
    quick: ReportPhotoWatermarkConfigV1,
): ReportPhotoWatermarkConfigV1 {
    val origin = selected ?: quick
    val base = origin.copy(customNote = "", includeNote = false, style = origin.style.copy(evidenceCode = null))
    val design = watermarkId.workDesign()
    if (design != null) {
        // Resolve a built-in against a fresh value. Only the user's evidence preference
        // follows Camera. Do not copy an old logo, job note, consent or custom text.
        return builtInWatermarkPreset(design, quick.style.showEvidenceStamp).config
    }
    // A deliberately saved watermark may have its own logo and visibility switches.
    if (selected != null) return base
    val fields = workProfile(saved).forCamera()
    return base.copy(
        includeStaff = fields.operator != null,
        style = base.style.copy(
            includeCompany = fields.company != null,
            includeContact = fields.phone != null || fields.email != null || fields.address != null,
            useProfileLogo = fields.logoPngBase64 != null || base.style.useProfileLogo,
            logoPngBase64 = base.style.logoPngBase64.takeIf { useProfile },
        ),
    )
}
