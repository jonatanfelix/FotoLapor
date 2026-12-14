package com.fotolapor.poc.report.data

import androidx.room.withTransaction
import com.fotolapor.poc.report.BuiltInTemplates
import com.fotolapor.poc.report.workProfile
import com.fotolapor.poc.report.workSnapshotStamp
import com.fotolapor.poc.watermark.PhotoWatermarkStyle
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigJson
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** One confirmed, versioned request. Null selections mean Camera; an empty list is
 * never interpreted as Camera, even if a gallery asset disappears during setup. */
internal data class ReportCreationRequest(
    val presetId: String,
    val presetVersion: Int,
    val profileVersion: Int,
    val options: AutoLaporSnapshot,
    val title: String,
    val customer: String,
    val site: String,
    val watermark: ReportPhotoWatermarkConfigV1?,
    val expectedActiveId: String?,
    val selections: List<GallerySelection>? = null,
)

/** All writes affecting report contents and PDF eligibility share the original Room transaction. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class AutoLaporRepository(private val db: ReportDatabase) {
    private val dao = db.autoLaporDao()
    private val reports = db.reportDao()
    private val photos = db.photoDao()
    private val retries = MutableStateFlow(0)
    private fun now() = System.currentTimeMillis()

    fun retry() { retries.update { it + 1 } }

    private val invalidations get() = db.invalidationTracker.createFlow(
        "auto_profile", "auto_presets", "auto_sessions", "reports", "report_photos", "photo_evidence",
    )

    val state: Flow<AutoLaporState> = retries.flatMapLatest {
        invalidations.map {
            db.withTransaction {
                val rows = dao.sessions()
                val active = rows.singleOrNull { it.activeSlot == 1 }
                AutoLaporState(
                    profile = profile(),
                    presets = presets(),
                    active = active?.let { read(it.reportId) },
                    pausedReportIds = rows.filter { it.activeSlot == null && it.completedAt == null }
                        .mapTo(linkedSetOf()) { it.reportId },
                    finishedReportIds = rows.filter { it.completedAt != null }.mapTo(linkedSetOf()) { it.reportId },
                )
            }
        }.catch { e ->
            if (e is CancellationException) throw e
            emit(AutoLaporState(failure = "Sesi belum bisa dibaca. Muat ulang sebelum memotret."))
        }
    }.distinctUntilChanged()

    fun watch(reportId: String): Flow<AutoLaporSession> = invalidations.map {
        db.withTransaction { read(reportId) }
    }.distinctUntilChanged()

    private suspend fun profile() = dao.profile() ?: AutoLaporProfileRow()

    private suspend fun presets() = workPresetsWith(dao.presets())

    /** Read-only: browsing a preset must not create a Quick report or touch the active job. */
    suspend fun quickWorkStamp(): ReportPhotoWatermarkConfigV1 = reports.byId(QUICK_PHOTO_ID)?.let {
        ReportPhotoWatermarkConfigJson.decode(it.photoWatermarkConfigJson)
    } ?: ReportPhotoWatermarkConfigV1(style = PhotoWatermarkStyle.FIELD)

    private suspend fun read(id: String): AutoLaporSession {
        val row = requireNotNull(dao.session(id)) { "Pekerjaan tidak tersedia." }
        val report = requireNotNull(reports.byId(id)?.takeIf { it.deleteState == "ACTIVE" }) {
            "Laporan tidak tersedia."
        }
        val snapshot = requireNotNull(AutoLaporSnapshot.decode(report.autoLaporJson))
        require(row.stageId in snapshot.stages && report.templateId == snapshot.templateId) {
            "Tahap atau format pekerjaan tidak tersedia."
        }
        return AutoLaporSession(
            row, report.toDraft(), snapshot,
            autoOrderGroups(
                PhotoOrdering.ordered(photos.photosForReport(id), PhotoOrderMode.fromStored(report.photoOrderMode)),
                snapshot,
            ).flatten(),
            dao.pendingCount(id), decodeStampIdentity(row.stampIdentityJson),
        )
    }

    suspend fun saveProfile(value: AutoLaporProfileRow) = db.withTransaction {
        val previous = profile()
        check(previous.version == value.version) { "Profil berubah. Buka kembali profil." }
        dao.setProfile(value.normalized().copy(
            version = Math.addExact(previous.version, 1),
            lastPresetId = previous.lastPresetId, defaultPresetId = previous.defaultPresetId,
        ))
    }

    suspend fun savePreset(value: AutoLaporPreset): String = db.withTransaction {
        val normalized = value.normalized()
        normalized.options.requireSafeComparisonNames()
        val old = presets().find { it.id == normalized.id }
        check((old?.version ?: 0) == value.version) { "Preset berubah. Buka ulang pengaturan." }
        val id = old?.id ?: UUID.randomUUID().toString()
        val updated = normalized.copy(id = id, version = Math.addExact(value.version, 1))
        // New built-ins must not reserve names people already use (e.g. "Servis AC").
        // Personal names stay unique; the picker labels the two groups and always chooses by ID.
        require(dao.presets().none { it.id != id && it.name.equals(updated.name, ignoreCase = true) }) {
            "Nama sudah dipakai. Pilih nama lain."
        }
        dao.setPreset(updated.row())
        id
    }

    suspend fun setDefault(id: String, expectedVersion: Int? = null) = db.withTransaction {
        if (id.isNotEmpty()) {
            val choice = requireNotNull(presets().find { it.id == id }) { "Preset tidak tersedia." }
            check(expectedVersion == null || choice.version == expectedVersion) { "Preset berubah. Pilih ulang preset." }
        }
        dao.setProfile(profile().copy(defaultPresetId = id))
    }

    fun cameraChoices(): Flow<List<CameraReportChoice>> = dao.cameraChoices().distinctUntilChanged()

    /** Only an explicit camera choice may replace a still-open draft. A stale chooser cannot
     * steal the slot, and a failed switch rolls the pause back with the rest of the transaction. */
    private suspend fun releaseCameraSlot(expectedActiveId: String?) {
        val current = dao.activeSession()
        check(current?.reportId == expectedActiveId) { "Laporan aktif berubah. Pilih kembali tujuan foto." }
        if (current != null) {
            check(current.completedAt == null) { "Laporan sudah selesai. Periksa daftar laporan." }
            persist(current.copy(activeSlot = null))
        }
    }

    suspend fun resumeForCamera(reportId: String, expectedActiveId: String?) = db.withTransaction {
        val target = read(reportId)
        check(!target.completed) { "Laporan sudah selesai. Pilih revisi dari tab Laporan." }
        check(target.report.projectId?.let { reports.projectById(it) }?.isArchived == false) {
            "Pulihkan proyek dari arsip terlebih dahulu."
        }
        if (target.active) {
            check(expectedActiveId == reportId) { "Laporan aktif berubah. Pilih kembali tujuan foto." }
        } else {
            releaseCameraSlot(expectedActiveId)
            persist(target.row.copy(activeSlot = 1))
        }
    }

    suspend fun createReport(request: ReportCreationRequest): String = with(request) {
        start(
            presetId, title, customer, site, watermark, presetVersion, profileVersion,
            options, expectedActiveId, selections?.toList(),
        )
    }

    suspend fun start(
        presetId: String, title: String = "", customer: String = "", site: String = "",
        watermarkConfig: ReportPhotoWatermarkConfigV1? = null, expectedPresetVersion: Int? = null,
        expectedProfileVersion: Int? = null, layoutOverride: AutoLaporSnapshot? = null,
        expectedActiveId: String? = null,
        gallerySelections: List<GallerySelection>? = null,
    ): String = db.withTransaction {
        // The active slot is frozen at entry and rechecked only on confirmation.
        // A gallery report does not own that slot, even for a single selected photo.
        if (gallerySelections == null) releaseCameraSlot(expectedActiveId)
        val preset = requireNotNull(presets().find { it.id == presetId }) { "Preset tidak tersedia." }
        val profile = profile()
        check(expectedPresetVersion == null || expectedPresetVersion == preset.version) { "Preset berubah. Pilih ulang preset." }
        check(expectedProfileVersion == null || expectedProfileVersion == profile.version) { "Profil berubah. Coba lagi." }
        require(preset.watermarkId.isBlank() || watermarkConfig != null) {
            "Watermark belum tersedia. Pilih watermark lain pada preset."
        }
        // A visual choice controls this report only. Branding and customer still come from
        // createDraft; never change the saved preset or reuse a different report's identity.
        val layout = layoutOverride?.templateDefaults()?.validated() ?: preset.options
        if (gallerySelections != null) {
            require(gallerySelections.isNotEmpty()) { "Pilih setidaknya satu foto." }
            require(gallerySelections.all { it.categoryId in layout.stages }) { "Periksa tahap setiap foto." }
            require(gallerySelections.all { it.pairId == null || layout.templateId == PAIR_FORMAT }) {
                "Pasangan hanya berlaku untuk laporan perbandingan."
            }
            gallerySelections.validateGalleryPairs(emptySet())
        }
        val id = createDraft(
            preset.copy(options = layout), profile, title, customer, site, watermarkConfig,
            active = gallerySelections == null,
        )
        if (gallerySelections != null) db.attachSelections(id, gallerySelections)
        dao.setProfile(profile.copy(lastPresetId = presetId))
        id
    }

    private suspend fun createDraft(
        preset: AutoLaporPreset, savedProfile: AutoLaporProfileRow, title: String, customer: String,
        site: String, watermarkConfig: ReportPhotoWatermarkConfigV1?, active: Boolean,
    ): String {
        val profile = preset.workProfile(savedProfile)
        val snapshot = profile.brand(preset.options.templateDefaults()).copy(customer = customer.trim()).validated()
        val time = now()
        val date = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date(time))
        val job = title.trim().ifBlank { preset.title.ifBlank { preset.name } + " · " + date }
        require(job.length <= 150 && site.trim().length <= 160) { "Ringkas judul atau lokasi pekerjaan." }
        val template = BuiltInTemplates.auto.single { it.id == snapshot.templateId }
        val project = reports.activeProjects().firstOrNull {
            it.id == DOCUMENTATION_PROJECT_ID || it.id.startsWith("$DOCUMENTATION_PROJECT_ID-")
        } ?: run {
            val projectId = if (reports.projectById(DOCUMENTATION_PROJECT_ID) == null) DOCUMENTATION_PROJECT_ID
                else DOCUMENTATION_PROJECT_ID + "-" + UUID.randomUUID()
            ProjectEntity(projectId, "Dokumentasi", time, time).also { reports.insertProject(it) }
        }
        val quick = if (watermarkConfig == null || preset.watermarkId.workDesign() != null) {
            quickWorkStamp()
        } else watermarkConfig
        val config = preset.workSnapshotStamp(savedProfile, watermarkConfig, quick)
        val id = UUID.randomUUID().toString()
        val entity = ReportEntity(
            id = id, projectId = project.id, templateId = template.id,
            templateSchemaVersion = template.schemaVersion, templateContentRevision = template.contentRevision,
            templateDefinitionSha256 = template.sha256, templateName = template.name, title = job, jobDate = date,
            staffName = profile.reportOperator(), locationText = site.trim().ifBlank { null },
            createdAtEpochMs = time, updatedAtEpochMs = time, revision = 0, status = "DRAFT",
            deleteState = "ACTIVE", photoOrderMode = PhotoOrderMode.MANUAL.name,
            photoWatermarkConfigJson = ReportPhotoWatermarkConfigJson.encode(config),
            autoLaporJson = snapshot.encode(),
        )
        reports.insertDraftForActiveProject(entity)
        dao.addSession(AutoLaporSessionRow(
            reportId = id, activeSlot = if (active) 1 else null, completedAt = if (active) null else time,
            stageId = snapshot.stages.keys.first(), presetId = preset.id, presetVersion = preset.version,
            presetName = preset.name, profileVersion = profile.version, stampIdentityJson = profile.stampSnapshot(),
            suggestions = preset.suggestions, updatedAt = time,
        ))
        return id
    }

    /** Gallery title → frozen report and ordered uses together, without touching the camera destination. */
    suspend fun createGalleryReport(
        title: String, selections: List<GallerySelection>, family: String = WORK_FORMAT,
    ): String = createGalleryReport(title, selections, family, null)

    suspend fun createGalleryReport(
        title: String, selections: List<GallerySelection>, design: AutoLaporSnapshot,
    ): String = createGalleryReport(title, selections, design.templateId, design.validated())

    private suspend fun createGalleryReport(
        title: String, selections: List<GallerySelection>, family: String, design: AutoLaporSnapshot?,
    ): String = db.withTransaction {
        require(family != PAIR_FORMAT || selections.all { it.categoryId in PAIR_STAGES }) {
            "Pilih tahap Sebelum atau Sesudah untuk setiap foto."
        }
        val preset = AUTO_PRESETS.single { it.id == when (family) {
            PAIR_FORMAT -> "pair"
            INSPECTION_FORMAT -> "inspection"
            WORK_FORMAT, "" -> "general"
            else -> error("Format tidak tersedia.")
        } }
        val chosen = if (design == null) preset else preset.copy(
            options = ReportDesignCatalog.apply(
                preset.options, ReportDesignCatalog.resolve(design), ReportDesignCatalog.grid(design),
            ).withDisplay(design.displayOptions()),
        )
        val id = createDraft(chosen, profile(), title, "", "", null, active = false)
        val attached = db.attachSelections(id, selections.toList())
        attached.filter { it.categoryId == null && preset.id != "pair" }.forEach { photo ->
            check(photos.updateMetadata(id, photo.id, "PROCESS", photo.caption) == 1)
        }
        id
    }

    suspend fun attach(reportId: String, stageId: String, selection: List<GallerySelection>) = db.withTransaction {
        val session = read(reportId)
        check(session.active && session.stageId == stageId) { "Pekerjaan atau tahap berubah. Pilih kembali." }
        val added = db.attachSelections(reportId, selection.toList())
        added.forEach { photo ->
            require(photo.pairId == null) { "Pilih pasangan saat memeriksa laporan." }
            check(photos.updateMetadata(reportId, photo.id, stageId, photo.caption) == 1)
        }
    }

    private suspend fun persist(row: AutoLaporSessionRow) {
        check(dao.updateSession(row.copy(updatedAt = now())) == 1) { "Sesi tidak tersedia. Muat ulang." }
    }

    suspend fun stage(reportId: String, stageId: String) = db.withTransaction {
        val session = read(reportId)
        check(session.active && stageId in session.options.stages) { "Tahap tidak tersedia." }
        // This changes future captures only. It is not a mutation of an existing report photo.
        persist(session.row.copy(stageId = stageId))
    }

    suspend fun pause(reportId: String) = db.withTransaction {
        val session = read(reportId)
        check(session.active) { "Sesi sudah berubah. Muat ulang." }
        persist(session.row.copy(activeSlot = null))
    }

    /** Reactivating never displaces another job; reopening a completed report invalidates old PDF eligibility. */
    suspend fun resume(reportId: String) = db.withTransaction {
        val session = read(reportId)
        if (session.active) return@withTransaction
        check(dao.activeSession() == null) { "Jeda dahulu pekerjaan lain yang sedang aktif." }
        check(session.report.projectId?.let { reports.projectById(it) }?.isArchived == false) {
            "Pulihkan proyek dari arsip terlebih dahulu."
        }
        if (session.completed) touch(session)
        persist(session.row.copy(activeSlot = 1, completedAt = null))
    }

    suspend fun finish(reportId: String, allowIncomplete: Boolean = false, expectedRevision: Int? = null): String =
        db.withTransaction {
            val session = read(reportId)
            if (session.completed) return@withTransaction reportId
            check(session.active) { "Lanjutkan sesi untuk menyelesaikan pekerjaan." }
            check(expectedRevision == null || expectedRevision == session.report.revision) {
                "Isi berubah. Periksa kembali laporan."
            }
            require(session.photos.isNotEmpty()) { "Tambahkan setidaknya satu foto." }
            check(session.pendingCount == 0) { "Tunggu foto selesai disimpan, lalu coba lagi." }
            require(allowIncomplete || session.missing.isEmpty() && session.unmatched == 0 &&
                (session.pairing?.unclassified ?: 0) == 0) {
                "Periksa tahap yang kosong atau foto tanpa pasangan."
            }
            persist(session.row.copy(activeSlot = null, completedAt = now()))
            reportId
        }

    private suspend fun mutableReport(id: String, expected: Int): AutoLaporSession {
        val session = read(id)
        check(session.active && session.report.revision == expected) { "Laporan berubah. Buka kembali untuk mengedit." }
        return session
    }

    private suspend fun touch(session: AutoLaporSession) {
        check(reports.updateFieldValuesRevision(session.report.id, session.report.revision, now()) == 1) {
            "Perubahan belum disimpan. Muat ulang laporan."
        }
    }

    suspend fun updateInfo(
        reportId: String, expected: Int, title: String, site: String, notes: String, operator: String,
        options: AutoLaporSnapshot, applyProfile: Boolean = false,
    ) = db.withTransaction {
        val session = mutableReport(reportId, expected)
        require(title.trim().length in 1..150 && site.length <= 160 && operator.length <= 100 && notes.length <= 2_000) {
            "Periksa judul atau panjang informasi."
        }
        require(options.templateId == session.options.templateId &&
            options.stages.entries.toList() == session.options.stages.entries.toList()) {
            "Gunakan format dan tahap yang disimpan pada pekerjaan ini."
        }
        val profile = if (applyProfile) profile() else null
        val snapshot = (profile?.brand(options) ?: options).validated()
        val staff = profile?.reportOperator() ?: operator.trim().ifBlank { "-" }
        check(dao.updateReport(reportId, expected, title.trim(), site.trim().ifBlank { null },
            notes.trim(), staff, snapshot.encode(), now()) == 1) { "Laporan berubah. Muat ulang." }
        if (profile != null) persist(session.row.copy(
            stampIdentityJson = profile.stampSnapshot(), profileVersion = profile.version,
        ))
    }

    suspend fun updatePhoto(
        reportId: String, expected: Int, photoId: String, caption: String, stageId: String?,
        otherId: String? = null, unpair: Boolean = false,
    ) = db.withTransaction {
        val session = mutableReport(reportId, expected)
        val photo = requireNotNull(session.photos.find { it.id == photoId }) { "Foto tidak tersedia." }
        require((stageId in session.options.stages || stageId == photo.categoryId) && caption.length <= 2_000) { "Periksa tahap dan keterangan." }
        if (photo.pairId != null && (unpair || photo.categoryId != stageId || otherId != null)) {
            val count = session.photos.count { it.pairId == photo.pairId }
            check(photos.clearPairGroup(reportId, photo.pairId) == count) { "Pasangan berubah. Muat ulang." }
        }
        check(photos.updateMetadata(reportId, photoId, stageId, caption.trim().ifBlank { null }) == 1)
        if (otherId != null) {
            val other = requireNotNull(session.photos.find { it.id == otherId && it.pairId == null })
            require(other.id != photoId && setOf(other.categoryId, stageId) == setOf("BEFORE", "AFTER")) {
                "Pilih satu foto sebelum dan satu sesudah."
            }
            val pair = UUID.randomUUID().toString()
            check(photos.updatePairId(reportId, photoId, pair) == 1 && photos.updatePairId(reportId, other.id, pair) == 1)
        }
        touch(session)
    }

    /**
     * Remove this use only, even when the original was captured directly into this report.
     * Both DAO state changes affect report_photos only and commit together. Never invoke
     * file cleanup, rehome a source, touch its seal or invalidate a second report here.
     */
    suspend fun unlink(reportId: String, expected: Int, photoId: String) = db.withTransaction {
        val session = mutableReport(reportId, expected)
        val use = requireNotNull(session.photos.singleOrNull { it.id == photoId }) { "Foto tidak tersedia." }
        check(photos.evidenceForPhoto(photoId)?.state != "PENDING") {
            "Tunggu foto selesai disimpan, lalu coba lagi."
        }
        use.pairId?.let { pairId ->
            val count = session.photos.count { it.pairId == pairId }
            check(photos.clearPairGroup(reportId, pairId) == count) { "Pasangan berubah. Muat ulang." }
        }
        check(photos.markDeletePending(reportId, photoId) == 1)
        check(photos.deletePendingPhoto(reportId, photoId) == 1)
        touch(session)
    }

    suspend fun move(reportId: String, expected: Int, id: String, delta: Int) = db.withTransaction {
        val session = mutableReport(reportId, expected)
        val order = requireNotNull(session.shifted(id, delta)) { "Tidak dapat digeser ke tahap lain." }
        check(photos.stageManualOrder(reportId) == order.size)
        order.forEachIndexed { slot, photoId -> check(photos.updateSortOrder(reportId, photoId, slot) == 1) }
        check(reports.recordPhotoMutation(reportId, now(), PhotoOrderMode.MANUAL.name) == 1)
    }
}
