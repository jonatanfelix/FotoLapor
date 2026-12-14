package com.fotolapor.poc.report

import com.fotolapor.poc.report.data.PhotoEntity

internal enum class GalleryFilter(val label: String) {
    ALL("Semua"), ACTIVE("Sesi ini"), QUICK("Foto Cepat"), CAMERA("Kamera"), IMPORTED("Impor"), ANNOTATED("Anotasi"), SELECTED("Pilihan")
}

internal fun PhotoEntity.galleryOrigin(): String = when (sourceKind) {
    "CAMERA" -> "Kamera"
    "PICKER_IMPORT", "IMPORT" -> "Impor"
    "ANNOTATION" -> "Anotasi"
    else -> "Foto lama"
}

/** This is a frozen display name from the current report, not a category key. */
internal fun gallerySessionStageLabel(label: String?) =
    label?.trim()?.takeIf { it.length in 1..32 } ?: "Sesi ini"

internal fun galleryStageName(id: String?) = when (id) {
    "BEFORE" -> "Sebelum"
    "PROCESS" -> "Proses"
    "AFTER" -> "Sesudah"
    // Active sessions expose display labels, while draft selections use internal keys.
    "Sebelum", "Proses", "Sesudah", "Dokumentasi", "Temuan", "Tindakan", "Tambahan" -> id.orEmpty()
    else -> "Sesi ini"
}

/** Repository order is most recently added first. Never sort the user's working selection. */
internal fun List<PhotoEntity>.galleryView(
    filter: GalleryFilter,
    activeStages: Map<String, String>,
    selected: Set<String>,
    oldestFirst: Boolean,
    quickIds: Set<String> = emptySet(),
): List<PhotoEntity> {
    val result = when (filter) {
        GalleryFilter.ALL -> this
        GalleryFilter.ACTIVE -> filter { activeStages.containsKey(it.id) }
        GalleryFilter.QUICK -> filter { it.id in quickIds }
        GalleryFilter.CAMERA -> filter { it.sourceKind == "CAMERA" }
        GalleryFilter.IMPORTED -> filter { it.sourceKind == "PICKER_IMPORT" || it.sourceKind == "IMPORT" }
        GalleryFilter.ANNOTATED -> filter { it.sourceKind == "ANNOTATION" }
        GalleryFilter.SELECTED -> filter { it.id in selected }
    }
    return if (oldestFirst) result.asReversed() else result
}
