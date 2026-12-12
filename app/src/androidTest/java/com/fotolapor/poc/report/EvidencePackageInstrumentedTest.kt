package com.fotolapor.poc.report

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.fotolapor.poc.report.data.PhotoPlacementJson
import com.fotolapor.poc.report.data.productPdfSha256
import com.fotolapor.poc.report.data.PhotoEvidenceEntity
import com.fotolapor.poc.report.data.PhotoRepository
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportRepository
import com.fotolapor.poc.watermark.PhotoEvidenceSeal
import com.fotolapor.poc.watermark.PhotoSealKey
import com.fotolapor.poc.watermark.ReportManifestSeal
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * OpenSpec C07 R33/R34: the detached evidence package verifies end to end on a
 * real Keystore-sealed capture, tampering is detectable, and a pending seal
 * refuses the package instead of silently omitting the photo.
 */
@RunWith(AndroidJUnit4::class)
class EvidencePackageInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val token = UUID.randomUUID().toString().replace("-", "")
    private val databaseName = "reports_evidence_pkg_$token.db"

    private lateinit var database: ReportDatabase
    private lateinit var repository: ReportRepository
    private lateinit var photoRepository: PhotoRepository

    @Before fun setUp() {
        database = ReportDatabase.open(context, databaseName)
        repository = ReportRepository(
            database.reportDao(),
            PreferenceActiveReportStore(context, "active_evidence_pkg_$token"),
        )
        photoRepository = PhotoRepository(database, context.filesDir)
    }

    @After fun tearDown() {
        database.close()
        context.deleteDatabase(databaseName)
    }

    private suspend fun seededSealedPhoto(): Pair<String, String> {
        val template = BuiltInTemplates.all.first()
        val projectId = repository.createProject("Evidence package project").id
        val report = repository.createDraft(projectId, template, "Evidence package", "2026-10-25", "QA", null)
        val temp = photoRepository.createCaptureTempFile()
        val fixture = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(90, 140, 110))
        }
        try {
            FileOutputStream(temp).use { output ->
                assertTrue(fixture.compress(Bitmap.CompressFormat.JPEG, 90, output))
            }
        } finally {
            fixture.recycle()
        }
        val committed = photoRepository.commitCapturedFile(
            reportId = report.id,
            temporaryFile = temp,
            captureTimeUtcEpochMs = 1_796_826_529_000L,
            deviceLocation = null,
        )
        var evidence = photoRepository.evidenceForPhoto(committed.photo.id)
        var attempts = 0
        while ((evidence == null || evidence.state == "PENDING") && attempts < 60) {
            delay(500)
            attempts++
            evidence = photoRepository.evidenceForPhoto(committed.photo.id)
        }
        assertEquals("SEALED", evidence?.state)
        return report.id to committed.photo.id
    }

    /** Use the same persisted snapshot, worker and output receipt as the UI. */
    private suspend fun completedExport(reportId: String): ProductPdfExportJobPointer {
        val report = requireNotNull(repository.report(reportId))
        val photos = photoRepository.photosForReport(reportId)
        val preview = ReportPreviewCompiler.compile(
            report = report,
            orderedPhotos = photos,
            photoWatermarkConfig = photoRepository.loadPhotoWatermarkSettings(reportId).config,
            photoPlacements = photos.associate { it.id to PhotoPlacementJson.decode(it.layoutPlacementJson) },
            evidenceStates = photoRepository.evidenceStatesForReport(reportId),
            frozenWatermarkLines = photoRepository.frozenWatermarkLinesForReport(reportId),
            preStampedPhotoIds = photoRepository.preStampedPhotoIdsForReport(reportId),
        )
        val pointer = ProductPdfExportCoordinator(context, databaseName = databaseName).startNew(
            report, preview, photos, preview.warnings.map { it.id },
            maxImageEdgePixels = PdfImageQuality.HIGH.maxImageEdgePixels,
        )
        val manager = WorkManager.getInstance(context)
        val tag = ProductPdfExportCoordinator.attemptTag(pointer.attemptId)
        withTimeout(60_000L) {
            var work = manager.getWorkInfosByTag(tag).get().singleOrNull()
            while (work == null || !work.state.isFinished) {
                delay(100)
                work = manager.getWorkInfosByTag(tag).get().singleOrNull()
            }
            assertEquals(work.outputData.toString(), WorkInfo.State.SUCCEEDED, work.state)
        }
        return pointer
    }

    @Test fun evidencePackageVerifiesAndTamperedPdfIsDetected() = runBlocking {
        val (reportId, _) = seededSealedPhoto()
        val pointer = completedExport(reportId)
        val completed = photoRepository.currentProductPdf(context, reportId, pointer.attemptId)
        val original = completed.pdf.file.readBytes()
        // Prefer the exact retained copy even after Android evicts the worker cache.
        val store = ProductPdfDestinationStore(File(context.filesDir, "product-pdf-destinations"))
        val retained = store.stageVerifiedPdf(
            reportId, pointer.jobId, completed.pdf.file, completed.pdf.pageCount, completed.pdf.byteCount,
        )
        val retainedFile = store.verifyPrivatePdf(retained)
        assertEquals(completed.sha256, retainedFile.productPdfSha256())
        assertTrue(completed.pdf.file.delete())
        // Cache invalidation is not a report edit and does not revoke the seal.
        database.photoDao().invalidateDerivatives(reportId)
        val destination = File(context.cacheDir, "evidence-package-" + token + ".zip")
        val result = photoRepository.exportEvidencePackage(context, reportId, destination, pointer.attemptId)
        assertEquals(retained.pdfSha256, result.pdfSha256)
        assertArrayEquals(original, retainedFile.readBytes())
        assertTrue(destination.isFile && destination.length() > 0)
        ZipFile(destination).use { zip ->
            val names = zip.entries().toList().map { it.name }.toSet()
            assertEquals(setOf("report.pdf", "manifest.json"), names)
            assertArrayEquals(original, zip.getInputStream(zip.getEntry("report.pdf")).use { it.readBytes() })
            val manifest = org.json.JSONObject(
                zip.getInputStream(zip.getEntry("manifest.json")).bufferedReader().use { it.readText() },
            )
            assertEquals(completed.sha256, manifest.getString("pdfSha256"))
            assertEquals(pointer.snapshotSha256, manifest.getString("snapshotSha256"))
            assertEquals(original.size.toLong(), manifest.getLong("pdfBytes"))
            assertEquals(completed.snapshot.report.revision, manifest.getInt("reportRevision"))
            assertEquals(1, manifest.getJSONArray("evidence").length())
        }

        val fingerprint = requireNotNull(PhotoSealKey.localFingerprint())
        val trusted = photoRepository.verifyEvidencePackage(
            destination.inputStream(), setOf(fingerprint),
        )
        assertEquals(ReportManifestSeal.Status.INTACT_TRUSTED, trusted.status)
        val unknown = photoRepository.verifyEvidencePackage(destination.inputStream(), emptySet())
        assertEquals(ReportManifestSeal.Status.INTACT_UNKNOWN_SIGNER, unknown.status)

        suspend fun afterMutation(
            entryName: String,
            mutate: (ByteArray) -> ByteArray,
        ): ReportManifestSeal.Status {
            val tampered = java.io.ByteArrayOutputStream()
            ZipFile(destination).use { source ->
                ZipOutputStream(tampered).use { output ->
                    source.entries().toList().forEach { entry ->
                        val bytes = source.getInputStream(entry).use { it.readBytes() }
                        output.putNextEntry(ZipEntry(entry.name))
                        output.write(if (entry.name == entryName) mutate(bytes) else bytes)
                        output.closeEntry()
                    }
                }
            }
            return photoRepository.verifyEvidencePackage(
                tampered.toByteArray().inputStream(), setOf(fingerprint),
            ).status
        }
        // Original packages had no schema marker and attested only the six
        // legacy columns. Verify the old signature without inventing new claims.
        assertEquals(ReportManifestSeal.Status.INTACT_TRUSTED, afterMutation("manifest.json") { bytes ->
            val old = org.json.JSONObject(String(bytes, Charsets.UTF_8))
            old.remove("snapshotSha256")
            old.remove("evidenceSchema")
            val row = old.getJSONArray("evidence").getJSONObject(0)
            row.remove("evidenceId")
            row.remove("placementSha256")
            val signedColumns = listOf(
                "photoId", "origin", "state", "sourceSha256", "derivativeSha256", "signerFingerprint",
            ).joinToString("|") { row.getString(it) }
            old.put("evidenceEntries", signedColumns)
            val fields = ReportManifestSeal.Fields(
                old.getString("reportId"), old.getInt("reportRevision"),
                old.getString("templateId"), old.getInt("templateRevision"), old.getString("templateDefinitionSha256"),
                old.getString("pdfSha256"), old.getLong("pdfBytes"), signedColumns, fingerprint,
            )
            val signature = ReportManifestSeal.sign(PhotoSealKey.signingKey().private, fields)
            old.put("signatureBase64", android.util.Base64.encodeToString(signature, android.util.Base64.NO_WRAP))
            old.toString().toByteArray()
        })
        assertEquals(ReportManifestSeal.Status.PDF_MISMATCH, afterMutation("report.pdf") { bytes ->
            bytes.apply { this[size / 2] = (this[size / 2] + 1).toByte() }
        })
        // Neither the visible rows nor their render binding can be replaced
        // while leaving the original signed evidenceEntries untouched.
        for (key in listOf("photoId", "evidenceId", "placementSha256", "signatureBase64")) {
            assertEquals(key, ReportManifestSeal.Status.INVALID_SIGNATURE, afterMutation("manifest.json") { bytes ->
                val json = org.json.JSONObject(String(bytes, Charsets.UTF_8))
                json.getJSONArray("evidence").getJSONObject(0).put(key, "replaced")
                json.toString().toByteArray()
            })
        }
        assertEquals(ReportManifestSeal.Status.INVALID_SIGNATURE, afterMutation("manifest.json") { bytes ->
            org.json.JSONObject(String(bytes, Charsets.UTF_8)).put("snapshotSha256", "0".repeat(64))
                .toString().toByteArray()
        })
        assertEquals(ReportManifestSeal.Status.MALFORMED, afterMutation("manifest.json") { bytes ->
            org.json.JSONObject(String(bytes, Charsets.UTF_8)).put("evidenceSchema", 999)
                .toString().toByteArray()
        })
    }

    @Test fun wrongAttemptModifiedCacheAndRetiredRevisionCannotBeSigned() = runBlocking {
        val (reportId, _) = seededSealedPhoto()
        val pointer = completedExport(reportId)
        val completed = photoRepository.currentProductPdf(context, reportId, pointer.attemptId)
        val previous = File(context.cacheDir, "protected-" + token + ".zip").apply { writeText("keep") }

        suspend fun mustRefuse(attempt: String) {
            try {
                photoRepository.exportEvidencePackage(context, reportId, previous, attempt)
                fail("unverified export must never be signed")
            } catch (_: IOException) {
                assertEquals("keep", previous.readText())
            }
        }
        mustRefuse(UUID.randomUUID().toString())
        val original = completed.pdf.file.readBytes()
        try {
            completed.pdf.file.writeBytes(original.copyOf().apply { this[lastIndex] = (last() + 1).toByte() })
            mustRefuse(pointer.attemptId)
        } finally {
            completed.pdf.file.writeBytes(original)
        }
        val report = completed.snapshot.report
        val record = ProductPdfDestinationRecord(
            reportId, pointer.jobId, completed.sha256, completed.pdf.byteCount, completed.pdf.pageCount,
            ProductPdfDestinationStatus.COPYING, ProductPdfDestinationCopyMode.DEFERRED,
        )
        var opens = 0
        val copied = java.io.ByteArrayOutputStream()
        fun deliver(onOpen: () -> Unit) {
            copyPinnedProductPdf(
                context, record, completed.pdf.file, databaseName, pointer.attemptId,
                openOutput = { opens++; onOpen(); copied },
            )
        }
        deliver { }
        assertArrayEquals(original, copied.toByteArray())
        copied.reset()
        try {
            deliver {
                // Consent or another edit can land while a provider opens.
                runBlocking {
                    repository.updateDetails(
                        reportId, report.revision, "Updated title", report.jobDate,
                        report.staffName, report.locationText, report.notes,
                    )
                }
            }
            fail("No PDF bytes may be written after the approved revision changes")
        } catch (_: IOException) {
            assertEquals(0, copied.size())
        }
        try {
            deliver { }
            fail("A delayed stale job must not open the provider")
        } catch (_: IOException) {
            assertEquals(2, opens)
            assertEquals(0, copied.size())
        }
        mustRefuse(pointer.attemptId)
        assertArrayEquals(original, completed.pdf.file.readBytes())
    }

    @Test fun evidencePackageRefusesPendingSealInsteadOfOmittingPhoto() = runBlocking {
        val (reportId, sealedPhotoId) = seededSealedPhoto()
        val sealed = runBlocking { photoRepository.photosForReport(reportId) }
            .single { it.id == sealedPhotoId }
        val manual = sealed.copy(id = "manual-pending", sortOrder = 99)
        database.photoDao().insert(manual)
        database.photoDao().insertEvidence(
            PhotoEvidenceEntity(
                photoId = manual.id,
                evidenceId = UUID.randomUUID().toString(),
                reportId = reportId,
                formatVersion = PhotoEvidenceSeal.FORMAT_VERSION,
                origin = "CAMERA",
                state = "PENDING",
                captureTimeUtcEpochMs = null,
                timestampSource = "DEVICE",
                timezoneOffsetMinutes = 0,
                importedAtEpochMs = System.currentTimeMillis(),
                orientationDegrees = 0,
                sourceSha256 = manual.sourceSha256,
                sourceBytes = manual.byteSize,
                sourceMime = "image/jpeg",
                derivativeRelativePath = null,
                derivativeSha256 = null,
                derivativeBytes = null,
                watermarkConfigJson = "{}",
                watermarkLinesJson = "[]",
                locationLatitude = null,
                locationLongitude = null,
                locationAccuracyMeters = null,
                locationSource = null,
                signerFingerprint = null,
                publicKeyBase64 = null,
                signatureBase64 = null,
                errorMessage = null,
                createdAtEpochMs = System.currentTimeMillis(),
                updatedAtEpochMs = System.currentTimeMillis(),
            ),
        )
        try {
            photoRepository.exportEvidencePackage(
                context, reportId, File(context.cacheDir, "should-not-exist.zip"), UUID.randomUUID().toString(),
            )
            fail("pending evidence must refuse the evidence package")
        } catch (expected: IOException) {
            assertTrue(
                (expected.message ?: "").contains("belum selesai disegel"),
            )
        }
    }

    @Test fun evidenceStatusDistinguishesSealedFromUntrusted() = runBlocking {
        val (_, photoId) = seededSealedPhoto()
        val fingerprint = PhotoSealKey.localFingerprint()!!
        assertEquals(
            PhotoEvidenceSeal.Status.INTACT_TRUSTED,
            photoRepository.verifyEvidence(photoId, setOf(fingerprint))?.status,
        )
        assertEquals(
            PhotoEvidenceSeal.Status.INTACT_UNKNOWN_SIGNER,
            photoRepository.verifyEvidence(photoId, emptySet())?.status,
        )
    }
}
