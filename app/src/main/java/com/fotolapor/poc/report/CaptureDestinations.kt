package com.fotolapor.poc.report

import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.ProjectEntity
import com.fotolapor.poc.report.data.ReportDraft

/** Browsing a project must not overwrite the user's global resume preference.
 *  Only an explicitly active report belonging to the displayed scope is a one-tap target.
 *  In particular, a sole remaining report is not an implicit replacement.
 */
internal class CaptureDestinations(
    reports: List<ReportDraft>,
    projects: List<ProjectEntity>,
    val projectId: String?,
    activeId: String?,
) {
    private val available = projects.filterNot { it.isArchived }.associateBy { it.id }
    val candidates = reports.filter {
        it.deleteState == "ACTIVE" && it.projectId != null && it.projectId in available &&
            (projectId == null || it.projectId == projectId)
    }
    val active = candidates.firstOrNull { it.id == activeId }
    val projectName = projectId?.let { available[it]?.name }
    val activeProjectName = active?.projectId?.let { available[it]?.name }

    // Even if state changed between composition and tap, never substitute a new destination.
    fun forTap(currentProjectId: String?, currentActiveId: String?): ReportDraft? =
        active?.takeIf { projectId == currentProjectId && it.id == currentActiveId }
}

/** Filter AFTER indexing: "Foto 2" must still mean tile 2, even when it is the first option. */
internal fun matchingPhotoChoices(photos: List<PhotoEntity>, source: PhotoEntity): List<IndexedValue<PhotoEntity>> {
    val counterpart = when (source.categoryId) {
        "BEFORE" -> "AFTER"
        "AFTER" -> "BEFORE"
        else -> return emptyList()
    }
    return photos.withIndex().filter { (_, photo) ->
        photo.reportId == source.reportId && photo.id != source.id &&
            photo.pairId == null && photo.categoryId == counterpart
    }
}
