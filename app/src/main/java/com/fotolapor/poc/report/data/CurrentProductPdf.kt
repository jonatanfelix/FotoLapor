package com.fotolapor.poc.report.data

import android.content.Context
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.fotolapor.poc.pdf.PdfExportResult
import com.fotolapor.poc.report.ProductPdfDestinationStore
import com.fotolapor.poc.report.ProductPdfExportCoordinator
import com.fotolapor.poc.report.ProductPdfExportJobPointer
import com.fotolapor.poc.report.ProductPdfExportJobStore
import com.fotolapor.poc.report.ProductPdfExportRequestSnapshot
import com.fotolapor.poc.report.ProductPdfExportWorker
import com.fotolapor.poc.template.TemplateDocumentStore
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest

internal fun File.productPdfSha256(): String {
    val digest = MessageDigest.getInstance("SHA-256")
    inputStream().buffered().use { input ->
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            digest.update(buffer, 0, n)
        }
    }
    return digest.digest().hexDigest()
}

private fun ByteArray.hexDigest(): String = joinToString("") { "%02x".format(it.toInt() and 255) }

private fun String.digest(): String =
    MessageDigest.getInstance("SHA-256").digest(toByteArray(Charsets.UTF_8)).hexDigest()

/**
 * The v1 signature envelope signs evidenceEntries. Schema 2 of that field
 * additionally binds the exact render snapshot (including quality, placements
 * and accepted warnings) and the full ordered evidence projection. No raw
 * locations, captions, filesystem paths, consent flags or private keys leave
 * the device in this metadata. Old rows retain only their original six claims.
 */
internal object PdfEvidenceRows {
    const val SCHEMA = 2
    private val legacy = listOf("photoId", "origin", "state", "sourceSha256", "derivativeSha256", "signerFingerprint")
    private val extra = listOf("evidenceId", "placementSha256", "signatureBase64", "publicKeyBase64")

    fun build(photos: List<PhotoEntity>, evidence: Map<String, PhotoEvidenceEntity>): JSONArray =
        JSONArray().apply {
            photos.forEach { photo ->
                val proof = evidence[photo.id]
                put(JSONObject().apply {
                    put("photoId", photo.id)
                    val unsigned = if (photo.sourceKind == "ANNOTATION") "ANNOTATION" else "LEGACY"
                    put("origin", proof?.origin ?: unsigned)
                    put("state", proof?.state ?: unsigned)
                    put("sourceSha256", proof?.sourceSha256 ?: photo.sourceSha256)
                    put("derivativeSha256", proof?.derivativeSha256.orEmpty())
                    put("signerFingerprint", proof?.signerFingerprint.orEmpty())
                    put("evidenceId", proof?.evidenceId.orEmpty())
                    put("placementSha256", photo.layoutPlacementJson.digest())
                    put("signatureBase64", proof?.signatureBase64.orEmpty())
                    put("publicKeyBase64", proof?.publicKeyBase64.orEmpty())
                })
            }
        }

    fun entries(rows: JSONArray, snapshotSha256: String?): String {
        val lines = mutableListOf<String>()
        if (snapshotSha256 != null) {
            require(snapshotSha256.matches(Regex("[a-f0-9]{64}")))
            lines += "FotoLapor.evidence-v2|" + snapshotSha256
        }
        repeat(rows.length()) { i ->
            val row = rows.getJSONObject(i)
            val keys = if (snapshotSha256 == null) legacy else legacy + extra
            if (snapshotSha256 != null) require(row.length() == keys.size)
            lines += keys.joinToString("|") { key ->
                val value = row.get(key) as String
                require('|' !in value && '\n' !in value && '\r' !in value)
                if (key == "signatureBase64" || key == "publicKeyBase64") value.digest() else value
            }
        }
        return lines.joinToString("\n")
    }

    fun digest(rows: JSONArray, snapshotSha256: String): String = entries(rows, snapshotSha256).digest()

    // A signed original can be visible with different location consent in two reports.
    // Bind that decision separately, without changing the historical evidence ZIP schema.
    fun visibleDigest(states: Map<String, String>): String = JSONArray().apply {
        states.toSortedMap().forEach { (id, state) -> put(JSONArray().put(id).put(state)) }
    }.toString().digest()
}

/** Never take a caller-supplied file/digest as authority for a signature. */
internal data class CurrentProductPdf(
    val pointer: ProductPdfExportJobPointer,
    val snapshot: ProductPdfExportRequestSnapshot,
    val pdf: PdfExportResult,
    val sha256: String,
    val evidenceDigest: String,
)

/** Called on IO, on presentation and again at each user-authorized handoff. */
internal suspend fun readCurrentProductPdf(
    context: Context,
    database: ReportDatabase,
    templateStore: TemplateDocumentStore?,
    photos: PhotoRepository,
    reportId: String,
    expectedAttemptId: String,
): CurrentProductPdf {
    fun stale(): Nothing = throw IOException("PDF tidak lagi cocok dengan laporan. Buat ulang PDF dari pratinjau saat ini.")
    val jobs = ProductPdfExportJobStore(File(context.filesDir, "product-pdf-jobs"))
    val pointer = jobs.loadPointer(reportId) ?: stale()
    if (pointer.reportId != reportId || pointer.databaseName != database.openHelper.databaseName ||
        pointer.attemptId != expectedAttemptId
    ) stale()
    val info = WorkManager.getInstance(context).getWorkInfosByTag(
        ProductPdfExportCoordinator.attemptTag(pointer.attemptId),
    ).get().singleOrNull() ?: stale()
    val output = info.outputData
    if (info.state != WorkInfo.State.SUCCEEDED ||
        output.getString(ProductPdfExportWorker.KEY_JOB_ID) != pointer.jobId ||
        output.getString(ProductPdfExportWorker.KEY_REPORT_ID) != reportId ||
        output.getString(ProductPdfExportWorker.KEY_SNAPSHOT_SHA256) != pointer.snapshotSha256
    ) stale()
    val snapshot = jobs.loadSnapshot(pointer.jobId, pointer.snapshotSha256)
    val report = snapshot.report
    if (report.id != reportId || report.deleteState != "ACTIVE") stale()
    val expectedHash = output.getString(ProductPdfExportWorker.KEY_OUTPUT_SHA256) ?: stale()
    val evidenceDigest = output.getString(ProductPdfExportWorker.KEY_EVIDENCE_SHA256) ?: stale()
    val pageCount = output.getInt(ProductPdfExportWorker.KEY_PAGE_COUNT, 0)
    val byteCount = output.getLong(ProductPdfExportWorker.KEY_BYTE_COUNT, 0L)
    if (pageCount <= 0 || byteCount <= 0L) stale()

    // Once a destination copy exists it is the PDF the user actually saw.
    // Never substitute a newly rendered (or even a different equal-size) PDF.
    val destinations = ProductPdfDestinationStore(File(context.filesDir, "product-pdf-destinations"))
    val retained = destinations.load(reportId, pointer.jobId)
    val file = if (retained != null) {
        if (retained.pdfSha256 != expectedHash || retained.pdfByteCount != byteCount ||
            retained.pageCount != pageCount
        ) stale()
        destinations.verifyPrivatePdf(retained)
    } else {
        val path = output.getString(ProductPdfExportWorker.KEY_OUTPUT_PATH) ?: stale()
        val parent = File(context.cacheDir, "fotolapor-exports/" + reportId).canonicalFile
        val file = File(path).canonicalFile
        if (file.parentFile != parent || !file.isFile || file.length() != byteCount ||
            file.productPdfSha256() != expectedHash
        ) stale()
        file
    }
    val reports = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context))
    if (reports.report(reportId) != report || database.photoDao().photosPendingDeletion(reportId).isNotEmpty()) stale()
    val pinned = reports.loadPinnedReportFields(report, templateStore)
    if (snapshot.reportFieldValues != pinned.values) stale()
    val currentPhotos = photos.photosForReport(reportId)
    // The thumbnail cache can be rebuilt without a report edit. Everything
    // else, including pair membership, crop, source identity and order, must match.
    if (currentPhotos.size != snapshot.orderedPhotoSources.size || currentPhotos.indices.any { i ->
            val frozen = snapshot.orderedPhotoSources[i]
            currentPhotos[i].copy(
                derivativeRelativePath = frozen.derivativeRelativePath,
                processingStatus = frozen.processingStatus,
            ) != frozen
        }
    ) stale()
    val visible = photos.evidenceStatesForReport(reportId)
    val evidence = database.photoDao().evidenceForReport(reportId).associateBy { it.photoId }
    if ("BROKEN" in visible.values) stale()
    val expectedVisible = output.getString(ProductPdfExportWorker.KEY_VISIBLE_STATES_SHA256)
    if (expectedVisible == null) {
        // Old jobs did not store effective consent. Never reuse an unverifiable redaction.
        if (visible != evidence.mapValues { it.value.state }) stale()
    } else if (PdfEvidenceRows.visibleDigest(visible) != expectedVisible) stale()
    if (PdfEvidenceRows.digest(PdfEvidenceRows.build(currentPhotos, evidence), pointer.snapshotSha256) != evidenceDigest ||
        jobs.loadPointer(reportId) != pointer || reports.report(reportId) != report
    ) stale()
    return CurrentProductPdf(pointer, snapshot, PdfExportResult(file, pageCount, byteCount), expectedHash, evidenceDigest)
}
