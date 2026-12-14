package com.fotolapor.poc.report.data

/**
 * A read-only view of report uses. Only two distinct, opposite sides sharing an explicit
 * nonblank ID form a pair. Malformed historical links stay visible, never repaired by position.
 */
internal class ComparisonReview(
    uses: List<GallerySelection>,
    private val configuredStages: Set<String> = PAIR_STAGES.keys,
) {
    // A Renovasi progress shot is an intentional extra, never a comparison side.
    fun isSide(stage: String?) = stage in PAIR_STAGES
    fun needsClassification(stage: String?) =
        !isSide(stage) && !(stage == "PROCESS" && stage in configuredStages)

    private val complete = uses.filterNot { it.pairId.isNullOrBlank() }.groupBy { it.pairId }.values
        .filter { p -> p.size == 2 && p[0].photoId != p[1].photoId &&
            setOf(p[0].categoryId, p[1].categoryId) == PAIR_STAGES.keys }
    val partners = buildMap {
        for ((a, b) in complete) {
            put(a.photoId, b.photoId)
            put(b.photoId, a.photoId)
        }
    }
    private val before = uses.count { it.categoryId == "BEFORE" }
    private val after = uses.count { it.categoryId == "AFTER" }
    val unclassified = uses.count { needsClassification(it.categoryId) }
    val completeCount = complete.size
    val unmatchedBefore = before - completeCount
    val unmatchedAfter = after - completeCount
    val unmatched = unmatchedBefore + unmatchedAfter
    val summary = "Sebelum $before  /  Sesudah $after  ·  $completeCount pasangan"
    val warning = buildList {
        if (unmatchedBefore > 0) add("Masih ada $unmatchedBefore foto Sebelum yang belum memiliki pasangan.")
        if (unmatchedAfter > 0) add("Masih ada $unmatchedAfter foto Sesudah yang belum memiliki pasangan.")
    }.joinToString(" ")
}

/** Work recipes reuse BEFORE/AFTER for unrelated roles. Trust only explicit snapshot labels. */
internal fun comparisonCaptureSide(
    templateId: String, rawStage: String?, workStages: Map<String, String>?,
): String? {
    if (rawStage == null || rawStage !in PAIR_STAGES) return null
    if (templateId == PAIR_FORMAT) return rawStage
    if (templateId != WORK_FORMAT) return null
    val label = workStages?.get(rawStage)?.trim()?.lowercase() ?: return null
    return when {
        rawStage == "BEFORE" && label in setOf("sebelum", "before") -> rawStage
        rawStage == "AFTER" && label in setOf("sesudah", "after") -> rawStage
        else -> null
    }
}
