package com.fotolapor.poc.report

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.Process
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.PhotoPlacementJson
import com.fotolapor.poc.report.data.PhotoRepository
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportRepository
import com.fotolapor.poc.report.data.ReportTemplateSnapshot
import com.fotolapor.poc.report.data.productPdfSha256
import com.fotolapor.poc.template.CustomTemplateBlock
import com.fotolapor.poc.template.CustomTemplateBlockKind
import com.fotolapor.poc.template.CustomTemplateDocumentFactory
import com.fotolapor.poc.template.TemplateDocumentStore
import com.fotolapor.poc.watermark.PhotoEvidenceSeal
import com.fotolapor.poc.watermark.PhotoSealKey
import com.fotolapor.poc.watermark.ReportManifestSeal
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.Closeable
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile

/**
 * Host-driven B14. The seed test must be compiled with the actual pre-beta app (5ab00c2),
 * not a hand-made SQLite schema. Do not reinstall/clear data between phases. The fixture
 * only accepts a fresh, dedicated emulator; no customer records or key material are read.
 */
@RunWith(AndroidJUnit4::class)
class MinimalBetaSeedTest {
    @Test fun seedLegacyData() {
        val run = betaRun("seed")
        val context = ApplicationProvider.getApplicationContext<Context>()
        check(!context.getDatabasePath("reports.db").exists()) { "Use an unused test AVD, not an existing installation." }
        check(!File(context.filesDir, "templates").exists())
        BetaFixture(run).use { f ->
            runBlocking {
                assertEquals(11, f.db.openHelper.readableDatabase.version)
                val project = f.reports.createProject("QA Migration " + run.take(8))
                val template = f.templates.save(
                    name = "QA retained template",
                    template = CustomTemplateDocumentFactory.create(
                        listOf(
                            CustomTemplateBlock("banner", CustomTemplateBlockKind.HEADER, content = "Laporan QA"),
                            CustomTemplateBlock("panels", CustomTemplateBlockKind.PHOTO_LIST),
                        ),
                    ),
                    sourceKind = "IN_APP",
                )
                val other = f.reports.createDraft(
                    project.id,
                    ReportTemplateSnapshot(
                        template.id, template.name, template.schemaVersion, template.contentRevision, template.contentSha256,
                    ),
                    "QA retained report", "2026-12-01", "QA", null,
                )
                val origin = f.reports.createDraft(
                    project.id, BuiltInTemplates.all.single { it.id == "builtin.general" },
                    "QA Legacy A", "2026-12-01", "QA", null,
                )
                f.photos.updatePhotoWatermarkSettings(
                    origin.id,
                    ReportPhotoWatermarkConfigV1(includeNote = true, customNote = "CAP LAMA", includeTime = true),
                    false, false, false,
                )
                val ids = (0..1).map { i ->
                    val pending = f.photos.createCaptureTempFile()
                    f.writeCard(pending, i)
                    val p = f.photos.commitCapturedFile(origin.id, pending, 1_796_826_529_000L + 1000L * i).photo
                    f.awaitSeal(p.id)
                    f.photos.updatePhotoMetadata(origin.id, p.id, null, "A-" + i)
                    p.id
                }
                val ordered = f.photos.photosForReport(origin.id)
                assertEquals(ids.toSet(), ordered.map { it.id }.toSet())
                val receipts = JSONArray()
                ordered.forEach { photo ->
                    assertTrue("Missing old stamp", "CAP LAMA" in f.photos.frozenWatermarkLinesForReport(origin.id).getValue(photo.id))
                    receipts.put(f.proof(photo).put("captionA", photo.caption))
                }
                val seed = f.receipt()
                    .put("reportA", origin.id).put("other", other.id).put("project", project.id)
                    .put("proofs", receipts).put("pdf", f.export("legacy-A", origin.id, ordered))
                f.store("seed", seed)
            }
        }
    }
}

internal fun betaRun(vararg phases: String): String {
    val args = InstrumentationRegistry.getArguments()
    assumeTrue("Host-driven emulator fixture only", args.getString("betaPhase") in phases.toList())
    check(Build.HARDWARE.startsWith("ranchu") || Build.HARDWARE.startsWith("goldfish")) { "Emulator only" }
    return requireNotNull(args.getString("betaRun")).also { require(it.matches(Regex("[0-9a-f]{32}"))) }
}

internal class BetaFixture(val run: String) : Closeable {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val root = File(context.filesDir, "test-evidence/beta-" + run).apply { check(isDirectory || mkdirs()) }
    val db = ReportDatabase.open(context)
    val active = PreferenceActiveReportStore(context)
    val reports = ReportRepository(db.reportDao(), active)
    val templates = TemplateDocumentStore(File(context.filesDir, "templates"))
    val photos = PhotoRepository(db, context.filesDir)
    override fun close() = db.close()

    fun receipt() = JSONObject().put("run", run).put("pid", Process.myPid()).put("api", Build.VERSION.SDK_INT)
        .put("schema", db.openHelper.readableDatabase.version)
        .put("apkSha256", File(context.applicationInfo.sourceDir).productPdfSha256())

    fun store(name: String, json: JSONObject) {
        val dest = File(root, name + ".json")
        check(!dest.exists()) { "Duplicate fixture phase " + name }
        dest.writeText(json.toString(2))
        println("BETA_RECEIPT " + name + " " + dest.productPdfSha256())
    }

    fun read(name: String) = JSONObject(File(root, name + ".json").readText()).also {
        assertEquals(run, it.getString("run"))
        assertEquals(Build.VERSION.SDK_INT, it.getInt("api"))
    }

    suspend fun awaitSeal(id: String) = withTimeout(45_000L) {
        while (true) {
            val evidence = photos.evidenceForPhoto(id)
            if (evidence != null && evidence.state != "PENDING") {
                assertEquals("SEALED", evidence.state)
                break
            }
            delay(120)
        }
    }

    fun writeCard(file: File, index: Int) {
        val card = Bitmap.createBitmap(640, 440, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(card)
            canvas.drawColor(if (index == 0) Color.rgb(14, 170, 109) else Color.rgb(226, 76, 34))
            val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 60f }
            canvas.drawText("QA 0" + (index + 1), 50f, 100f, pen)
            canvas.drawLine(50f, 130f, 590f, 130f, pen)
            file.outputStream().use { check(card.compress(Bitmap.CompressFormat.JPEG, 94, it)) }
        } finally { card.recycle() }
    }

    /** Compare the actual bytes, immutable signature, chronology, config, lines and decoded PDF input. */
    suspend fun proof(p: PhotoEntity): JSONObject {
        val e = requireNotNull(photos.evidenceForPhoto(p.id))
        val fingerprint = requireNotNull(PhotoSealKey.localFingerprint())
        assertEquals("SEALED", e.state)
        assertEquals("CAMERA", e.origin)
        assertEquals(p.captureTimeUtcEpochMs, e.captureTimeUtcEpochMs)
        assertEquals(fingerprint, e.signerFingerprint)
        assertEquals(PhotoEvidenceSeal.Status.INTACT_TRUSTED, photos.verifyEvidence(p.id, setOf(fingerprint))?.status)
        val original = File(context.filesDir, p.sourceRelativePath)
        val stamped = File(context.filesDir, requireNotNull(e.derivativeRelativePath))
        assertEquals(e.sourceSha256, original.productPdfSha256())
        assertEquals(e.derivativeSha256, stamped.productPdfSha256())
        assertEquals(p.sourceSha256, e.sourceSha256)
        assertEquals(p.byteSize, original.length())
        assertEquals(e.derivativeBytes, stamped.length())
        val expected = requireNotNull(BitmapFactory.decodeFile(
            stamped.absolutePath, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 },
        ))
        try {
            val decoded = photos.exportBitmapForPdf(p, maxEdgePixels = 1600)
            try { assertTrue("PDF input differs from old sealed derivative", expected.sameAs(decoded)) }
            finally { decoded.recycle() }
        } finally { expected.recycle() }
        return JSONObject().put("photoId", p.id).put("evidenceId", e.evidenceId)
            .put("reportId", e.reportId).put("origin", e.origin).put("captureTime", e.captureTimeUtcEpochMs)
            .put("imported", e.importedAtEpochMs).put("sourceSha256", e.sourceSha256)
            .put("derivativeSha256", e.derivativeSha256).put("config", e.watermarkConfigJson)
            .put("lines", e.watermarkLinesJson).put("signer", fingerprint)
            .put("signatureSha256", digest(requireNotNull(e.signatureBase64)))
    }

    private fun digest(text: String) = MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
        .joinToString("") { "%02x".format(it.toInt() and 255) }

    /** Exercise the real persisted export worker; never accept an old cached PDF as a fresh render. */
    suspend fun export(name: String, reportId: String, ordered: List<PhotoEntity>): JSONObject {
        val report = requireNotNull(reports.report(reportId))
        val preview = ReportPreviewCompiler.compile(
            report = report,
            orderedPhotos = ordered,
            photoWatermarkConfig = photos.loadPhotoWatermarkSettings(reportId).config,
            photoPlacements = ordered.associate { it.id to PhotoPlacementJson.decode(it.layoutPlacementJson) },
            evidenceStates = photos.evidenceStatesForReport(reportId),
            frozenWatermarkLines = photos.frozenWatermarkLinesForReport(reportId),
            preStampedPhotoIds = photos.preStampedPhotoIdsForReport(reportId),
        )
        val pointer = ProductPdfExportCoordinator(context, databaseName = "reports.db").startNew(
            report, preview, ordered, preview.warnings.map { it.id },
            maxImageEdgePixels = PdfImageQuality.HIGH.maxImageEdgePixels,
        )
        val workManager = WorkManager.getInstance(context)
        val tag = ProductPdfExportCoordinator.attemptTag(pointer.attemptId)
        withTimeout(90_000L) {
            var work = workManager.getWorkInfosByTag(tag).get().singleOrNull()
            while (work == null || !work.state.isFinished) {
                delay(120)
                work = workManager.getWorkInfosByTag(tag).get().singleOrNull()
            }
            assertEquals(work.outputData.toString(), WorkInfo.State.SUCCEEDED, work.state)
        }
        val current = photos.currentProductPdf(context, reportId, pointer.attemptId)
        assertEquals(ordered.map { it.id to it.caption }, current.snapshot.orderedPhotoSources.map { it.id to it.caption })
        val file = current.pdf.file.copyTo(File(root, name + ".pdf"))
        assertEquals(current.sha256, file.productPdfSha256())
        val pngHashes = JSONArray()
        PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)).use { renderer ->
            assertTrue(renderer.pageCount > 0)
            assertEquals(current.pdf.pageCount, renderer.pageCount)
            repeat(renderer.pageCount) { n ->
                renderer.openPage(n).use { page ->
                    val bitmap = Bitmap.createBitmap(page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888)
                    try {
                        bitmap.eraseColor(Color.WHITE)
                        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        val png = File(root, name + "-" + n + ".png")
                        png.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                        pngHashes.put(png.productPdfSha256())
                    } finally { bitmap.recycle() }
                }
            }
        }
        val zipFile = File(root, name + ".zip")
        val result = photos.exportEvidencePackage(context, reportId, zipFile, pointer.attemptId)
        assertEquals(current.sha256, result.pdfSha256)
        val trusted = setOf(requireNotNull(PhotoSealKey.localFingerprint()))
        val manifestStatus = photos.verifyEvidencePackage(zipFile.inputStream(), trusted).status
        assertEquals(ReportManifestSeal.Status.INTACT_TRUSTED, manifestStatus)
        ZipFile(zipFile).use { zip ->
            val manifest = JSONObject(zip.getInputStream(zip.getEntry("manifest.json")).bufferedReader().use { it.readText() })
            val rows = manifest.getJSONArray("evidence")
            assertEquals(current.sha256, manifest.getString("pdfSha256"))
            assertEquals(pointer.snapshotSha256, manifest.getString("snapshotSha256"))
            assertEquals(ordered.size, rows.length())
            ordered.forEachIndexed { index, photo ->
                val row = rows.getJSONObject(index)
                val evidence = requireNotNull(photos.evidenceForPhoto(photo.id))
                assertEquals(photo.id, row.getString("photoId"))
                assertEquals(evidence.evidenceId, row.getString("evidenceId"))
                assertEquals(evidence.origin, row.getString("origin"))
                assertEquals(evidence.sourceSha256, row.getString("sourceSha256"))
                assertEquals(evidence.derivativeSha256, row.getString("derivativeSha256"))
                assertEquals(evidence.signatureBase64, row.getString("signatureBase64"))
            }
        }
        return JSONObject().put("attempt", pointer.attemptId).put("sha256", current.sha256)
            .put("snapshot", pointer.snapshotSha256).put("pagePngSha256", pngHashes)
            .put("zipSha256", zipFile.productPdfSha256()).put("verified", manifestStatus.name)
    }
}
