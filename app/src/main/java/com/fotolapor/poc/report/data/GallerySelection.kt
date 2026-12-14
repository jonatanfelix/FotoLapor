package com.fotolapor.poc.report.data

/** A reserved private camera context, never an active or user-facing report. */
internal const val QUICK_PHOTO_ID = "quick-photo-v1"

/** Ordered report input. The database validates identity and reads original bytes by photoId. */
internal data class GallerySelection(
    val photoId: String,
    val caption: String? = null,
    val categoryId: String? = null,
    val pairId: String? = null,
)

/** Unique, complete, intentional pairs only; never consume/alter a pair already in a report. */
internal fun List<GallerySelection>.validateGalleryPairs(existingPairs: Set<String>) {
    require(all { it.categoryId in setOf(null, "BEFORE", "PROCESS", "AFTER") }) {
        "Tahap foto tidak dikenal."
    }
    filter { it.pairId != null }.groupBy { requireNotNull(it.pairId) }.forEach { (id, pair) ->
        require(id.isNotBlank() && id.length <= 80 && id !in existingPairs &&
            pair.size == 2 && pair[0].photoId != pair[1].photoId &&
            pair.map { it.categoryId }.toSet() == setOf("BEFORE", "AFTER")
        ) { "Pasangan perlu satu foto sebelum dan satu sesudah yang berbeda." }
    }
}
