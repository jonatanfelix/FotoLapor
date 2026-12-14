package com.fotolapor.poc.report.data

import androidx.room.withTransaction
import com.fotolapor.poc.report.BuiltInTemplates
import com.fotolapor.poc.watermark.PhotoWatermarkStyle
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigJson
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

internal const val QUICK_PROJECT_ID = "private-camera-v1"
internal const val DOCUMENTATION_PROJECT_ID = "documentation-v1"

/** Storage context only; nothing here selects a project or changes the user's active report. */
internal suspend fun ReportDatabase.quickContext(): ReportEntity = withTransaction {
    val reports = reportDao()
    reports.byId(QUICK_PHOTO_ID)?.let { existing ->
        check(existing.projectId == QUICK_PROJECT_ID && existing.deleteState == "ACTIVE") {
            "Ruang Foto Cepat tidak tersedia. Laporan Anda tidak diubah."
        }
        return@withTransaction existing
    }
    val now = System.currentTimeMillis()
    if (reports.projectById(QUICK_PROJECT_ID) == null) {
        reports.insertProject(ProjectEntity(QUICK_PROJECT_ID, "Foto Cepat", now, now))
    }
    val scope = generalDraft(QUICK_PHOTO_ID, QUICK_PROJECT_ID, "Foto Cepat", now)
    check(reports.insert(scope) != -1L)
    scope
}

/**
 * Preserve immutable originals when their old report goes away. Only the internal
 * storage FK/slot changes. photo_evidence.reportId is the signed historical ID;
 * source/derivative paths are not moved and may still include the old report ID.
 * Call from the same transaction as deleting the old report and its uses.
 */
internal suspend fun ReportDatabase.preserveReportAssets(reportId: String) {
    require(reportId != QUICK_PHOTO_ID)
    val dao = photoDao()
    val originals = dao.storedAssets(reportId)
    if (originals.isEmpty()) return
    quickContext()
    val firstSlot = dao.nextSortOrder(QUICK_PHOTO_ID)
    originals.forEachIndexed { index, original ->
        check(dao.retainAsset(
            reportId, original.id, QUICK_PHOTO_ID, Math.addExact(firstSlot, index),
            DEFAULT_PHOTO_PLACEMENT_JSON,
        ) == 1) { "Foto asli belum tersimpan di galeri. Laporan tidak dihapus." }
    }
}

private fun generalDraft(id: String, projectId: String, title: String, now: Long): ReportEntity {
    val template = BuiltInTemplates.all.single { it.id == "builtin.general" }
    return ReportEntity(
        id = id,
        projectId = projectId,
        templateId = template.id,
        templateSchemaVersion = template.schemaVersion,
        templateContentRevision = template.contentRevision,
        templateDefinitionSha256 = template.sha256,
        templateName = template.name,
        title = title,
        jobDate = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date(now)),
        staffName = "—",
        locationText = null,
        createdAtEpochMs = now,
        updatedAtEpochMs = now,
        revision = 0,
        status = "DRAFT",
        deleteState = "ACTIVE",
        photoWatermarkConfigJson = ReportPhotoWatermarkConfigJson.encode(
            ReportPhotoWatermarkConfigV1.fromTemplate(template.photoWatermarkDefaults).let {
                if (id == QUICK_PHOTO_ID) it.copy(style = PhotoWatermarkStyle.FIELD) else it
            },
        ),
    )
}

/** One transaction for the shell, the ordered uses and the revision. No abandoned empty draft. */
internal suspend fun ReportDatabase.createGalleryDraft(
    title: String,
    photos: List<GallerySelection>,
): String = withTransaction {
    val normalized = title.trim()
    require(normalized.isNotEmpty()) { "Isi judul laporan." }
    val reports = reportDao()
    val now = System.currentTimeMillis()
    val project = reports.activeProjects().firstOrNull {
        it.id == DOCUMENTATION_PROJECT_ID || it.id.startsWith("$DOCUMENTATION_PROJECT_ID-")
    } ?: run {
        val id = if (reports.projectById(DOCUMENTATION_PROJECT_ID) == null) {
            DOCUMENTATION_PROJECT_ID
        } else {
            // Never unarchive someone's old project behind their back.
            "$DOCUMENTATION_PROJECT_ID-${UUID.randomUUID()}"
        }
        ProjectEntity(id, "Dokumentasi", now, now).also { reports.insertProject(it) }
    }
    val report = generalDraft(UUID.randomUUID().toString(), project.id, normalized, now)
    reports.insertDraftForActiveProject(report)
    attachSelections(report.id, photos)
    report.id
}

internal suspend fun ReportDatabase.attachSelections(
    reportId: String,
    photos: List<GallerySelection>,
): List<PhotoEntity> = withTransaction {
    val reports = reportDao()
    val dao = photoDao()
    require(reportId != QUICK_PHOTO_ID && reports.byId(reportId)?.deleteState == "ACTIVE") {
        "Laporan tidak tersedia."
    }
    require(photos.isNotEmpty()) { "Pilih setidaknya satu foto." }
    require(photos.map { it.photoId }.distinct().size == photos.size) { "Foto dipilih dua kali." }
    require(dao.photosPendingDeletion(reportId).isEmpty()) { "Tunggu penghapusan foto selesai." }
    photos.validateGalleryPairs(
        if (photos.any { it.pairId != null }) dao.photosForReport(reportId).mapNotNull { it.pairId }.toSet()
        else emptySet(),
    )
    val firstSlot = dao.nextSortOrder(reportId)
    photos.forEachIndexed { index, selection ->
        val photo = dao.assetById(selection.photoId)
        require(photo != null && photo.deleteState == "ACTIVE" &&
            reports.byId(photo.reportId)?.deleteState == "ACTIVE"
        ) { "Foto tidak tersedia. Muat ulang galeri." }
        require(dao.photoForReport(reportId, selection.photoId) == null) {
            "Foto sudah ada dalam laporan ini."
        }
        dao.insertUse(
            ReportPhotoUse(
                reportId = reportId,
                id = photo.id,
                sortOrder = Math.addExact(firstSlot, index),
                caption = selection.caption?.trim()?.takeIf(String::isNotEmpty),
                categoryId = selection.categoryId,
                pairId = selection.pairId,
            ),
        )
    }
    check(reports.recordPhotoMutation(reportId, System.currentTimeMillis(), PhotoOrderMode.MANUAL.name) == 1)
    val attached = dao.photosForReport(reportId).associateBy { it.id }
    photos.map { attached.getValue(it.photoId) }
}
