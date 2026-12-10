package com.fotolapor.poc.report

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fotolapor.poc.report.data.PhotoRepository
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportRepository
import com.fotolapor.poc.watermark.PhotoEvidenceSeal
import com.fotolapor.poc.watermark.PhotoSealKey
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import com.fotolapor.poc.watermark.PhotoWatermarkCorner
import com.fotolapor.poc.watermark.PhotoWatermarkStyle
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
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID

/**
 * OpenSpec C03: a camera capture is sealed (derivative + signature) before it is
 * report-ready; verification distinguishes trusted/unknown/tampered; changing
 * report watermark settings afterwards never rewrites the frozen snapshot.
 */
@RunWith(AndroidJUnit4::class)
class CaptureEvidenceInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val token = UUID.randomUUID().toString().replace("-", "")
    private val databaseName = "reports_evidence_$token.db"

    private lateinit var database: ReportDatabase
    private lateinit var repository: ReportRepository
    private lateinit var photoRepository: PhotoRepository

    @Before fun setUp() {
        database = ReportDatabase.open(context, databaseName)
        repository = ReportRepository(
            database.reportDao(),
            PreferenceActiveReportStore(context, "active_evidence_$token"),
        )
        photoRepository = PhotoRepository(database, context.filesDir)
    }

    @After fun tearDown() {
        database.close()
        context.deleteDatabase(databaseName)
    }

    private fun sha256(file: File): String =
        MessageDigest.getInstance("SHA-256").digest(file.readBytes())
            .joinToString("") { "%02x".format(it.toInt() and 255) }

    @Test fun captureIsSealedVerifiesAndKeepsFrozenWatermarkAfterSettingsChange() = runBlocking {
        val template = BuiltInTemplates.all.first()
        val projectId = repository.createProject("Evidence project").id
        val report = repository.createDraft(projectId, template, "Evidence capture", "2026-10-25", "QA", null)

        val temp = photoRepository.createCaptureTempFile()
        val fixture = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(40, 120, 80))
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
        val photoId = committed.photo.id

        // Sealing runs async right after commit; poll for the terminal state.
        var evidence = photoRepository.evidenceForPhoto(photoId)
        var attempts = 0
        while ((evidence == null || evidence.state == "PENDING") && attempts < 60) {
            delay(500)
            attempts++
            evidence = photoRepository.evidenceForPhoto(photoId)
        }
        assertNotNull("evidence record must exist after capture", evidence)
        evidence = evidence!!
        assertEquals("SEALED", evidence.state)
        assertEquals("CAMERA", evidence.origin)
        val derivative = File(context.filesDir, evidence.derivativeRelativePath!!)
        assertTrue("sealed derivative persisted", derivative.isFile)
        assertEquals(evidence.derivativeSha256, sha256(derivative))
        assertEquals(evidence.sourceSha256, committed.photo.sourceSha256)

        val fingerprint = PhotoSealKey.localFingerprint()
        assertNotNull(fingerprint)
        val trusted = photoRepository.verifyEvidence(photoId, setOf(fingerprint!!))
        assertEquals(PhotoEvidenceSeal.Status.INTACT_TRUSTED, trusted?.status)
        val unknown = photoRepository.verifyEvidence(photoId, emptySet())
        assertEquals(PhotoEvidenceSeal.Status.INTACT_UNKNOWN_SIGNER, unknown?.status)

        // Tamper with the derivative bytes: verification must blame the derivative.
        val originalBytes = derivative.readBytes()
        derivative.writeBytes(originalBytes.copyOf().also { it[it.size / 2] = (it[it.size / 2] + 1).toByte() })
        val tampered = photoRepository.verifyEvidence(photoId, setOf(fingerprint))
        assertEquals(PhotoEvidenceSeal.Status.DERIVATIVE_MISMATCH, tampered?.status)
        derivative.writeBytes(originalBytes)

        // Changing report watermark settings afterwards must not rewrite the frozen
        // snapshot (R14-S01) nor invalidate the sealed record.
        val frozenConfigJson = evidence.watermarkConfigJson
        val changedConfig = ReportPhotoWatermarkConfigV1(
            style = PhotoWatermarkStyle(corner = PhotoWatermarkCorner.TOP_RIGHT),
        )
        photoRepository.updatePhotoWatermarkSettings(
            reportId = report.id,
            config = changedConfig,
            allowDeviceGps = false,
            readExifGps = false,
            watermarkGps = false,
        )
        val after = photoRepository.evidenceForPhoto(photoId)!!
        assertEquals(frozenConfigJson, after.watermarkConfigJson)
        assertEquals("SEALED", after.state)
        val stillIntact = photoRepository.verifyEvidence(photoId, setOf(fingerprint))
        assertEquals(PhotoEvidenceSeal.Status.INTACT_TRUSTED, stillIntact?.status)
        if (evidence.derivativeRelativePath == null) fail("derivative path missing")
    }
}
