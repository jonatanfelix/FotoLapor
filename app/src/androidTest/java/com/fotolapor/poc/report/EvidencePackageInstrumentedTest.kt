package com.fotolapor.poc.report

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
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
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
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

    @Test fun evidencePackageVerifiesAndTamperedPdfIsDetected() = runBlocking {
        val (reportId, _) = seededSealedPhoto()
        val destination = File(context.cacheDir, "evidence-package.zip")
        val result = photoRepository.exportEvidencePackage(context, reportId, destination)
        assertTrue(destination.isFile && destination.length() > 0)
        ZipFile(destination).use { zip ->
            val names = zip.entries().toList().map { it.name }.toSet()
            assertEquals(setOf("report.pdf", "manifest.json"), names)
        }

        val fingerprint = PhotoSealKey.localFingerprint()
        assertNotNull(fingerprint)
        val trusted = photoRepository.verifyEvidencePackage(
            destination.inputStream(), setOf(fingerprint!!),
        )
        assertEquals(ReportManifestSeal.Status.INTACT_TRUSTED, trusted.status)
        assertEquals(result.pdfSha256.let { trusted.status }, ReportManifestSeal.Status.INTACT_TRUSTED)
        val unknown = photoRepository.verifyEvidencePackage(destination.inputStream(), emptySet())
        assertEquals(ReportManifestSeal.Status.INTACT_UNKNOWN_SIGNER, unknown.status)

        // Tamper one byte of the enclosed PDF: digest must no longer match.
        val tampered = File(context.cacheDir, "evidence-package-tampered.zip")
        ZipFile(destination).use { source ->
            ZipOutputStream(FileOutputStream(tampered)).use { output ->
                source.entries().toList().forEach { entry ->
                    val bytes = source.getInputStream(entry).readBytes()
                    val written = if (entry.name == "report.pdf") {
                        bytes.copyOf().also { it[it.size / 2] = (it[it.size / 2] + 1).toByte() }
                    } else {
                        bytes
                    }
                    output.putNextEntry(ZipEntry(entry.name))
                    output.write(written)
                    output.closeEntry()
                }
            }
        }
        val tamperedResult = photoRepository.verifyEvidencePackage(tampered.inputStream(), setOf(fingerprint))
        assertEquals(ReportManifestSeal.Status.PDF_MISMATCH, tamperedResult.status)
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
                context, reportId, File(context.cacheDir, "should-not-exist.zip"),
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
