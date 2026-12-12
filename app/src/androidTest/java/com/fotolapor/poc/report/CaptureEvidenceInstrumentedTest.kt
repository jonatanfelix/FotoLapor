package com.fotolapor.poc.report

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fotolapor.poc.report.data.PhotoEvidenceEntity
import com.fotolapor.poc.report.data.PhotoLocation
import com.fotolapor.poc.report.data.PhotoLocationSource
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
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

        val temp = fixtureFile()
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
            includeNote = true,
            customNote = "Hanya foto baru",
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
        assertEquals(evidence.derivativeRelativePath, database.photoDao().photoForReport(report.id, photoId)?.derivativeRelativePath)
        assertEquals(evidence.derivativeSha256, sha256(derivative))
        assertTrue(photoId in photoRepository.preStampedPhotoIdsForReport(report.id))
        val frozenLines = photoRepository.frozenWatermarkLinesForReport(report.id).getValue(photoId)
        assertTrue("Hanya foto baru" !in frozenLines)

        // Compare decoded pixels to the exact signed JPEG, not merely its row or hash.
        val expected = requireNotNull(BitmapFactory.decodeFile(
            derivative.absolutePath, BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 },
        ))
        val images = listOf(
            requireNotNull(photoRepository.thumbnail(committed.photo)),
            requireNotNull(photoRepository.previewBitmap(committed.photo, 1200)),
            photoRepository.exportBitmapForPdf(committed.photo, 1600),
        )
        try {
            images.forEach { assertTrue("old capture must use original signed pixels", expected.sameAs(it)) }
        } finally {
            images.forEach { it.recycle() }
            expected.recycle()
        }
        val b = photoRepository.commitCapturedFile(report.id, fixtureFile(), 1_796_826_560_000L).photo
        val newer = awaitTerminal(b.id)
        assertEquals("SEALED", newer.state)
        assertTrue("Hanya foto baru" in photoRepository.frozenWatermarkLinesForReport(report.id).getValue(b.id))
        assertTrue("new style should affect B only", newer.derivativeSha256 != evidence.derivativeSha256)

        // A lost proof must never become an apparently intact unwatermarked photo.
        assertTrue(derivative.delete())
        assertEquals("BROKEN", photoRepository.evidenceForPhoto(photoId)?.state)
        assertEquals("BROKEN", photoRepository.evidenceStatesForReport(report.id)[photoId])
        assertNull(photoRepository.thumbnail(committed.photo))
        assertNull(photoRepository.previewBitmap(committed.photo, 1200))
        try {
            photoRepository.exportBitmapForPdf(committed.photo, 1600)
            fail("missing sealed derivative silently fell back to the source")
        } catch (_: IOException) { }
        assertShareBlocked(committed.photo)
        assertEquals(evidence.sourceSha256, sha256(File(context.filesDir, committed.photo.sourceRelativePath)))
    }

    @Test fun failedSealCommitRollsBackLinkAndRetryUsesTheOriginalShutterSnapshot() = runBlocking {
        val report = repository.createDraft(
            repository.createProject("Seal rollback").id, BuiltInTemplates.all.first(),
            "Rollback fixture", "2026-10-25", "QA", null,
        )
        val db = database.openHelper.writableDatabase
        // Reject the second write, after photos was linked, on this test database only.
        db.execSQL(
            "CREATE TRIGGER reject_seal BEFORE UPDATE OF state ON photo_evidence " +
                "WHEN NEW.state = 'SEALED' BEGIN SELECT RAISE(IGNORE); END",
        )
        val photo = photoRepository.commitCapturedFile(
            report.id, fixtureFile(), 1_796_826_529_000L,
            frozenWatermarkConfig = ReportPhotoWatermarkConfigV1(includeNote = true, customNote = "Awal"),
            frozenWatermarkLines = listOf("Awal"),
        ).photo
        val failed = awaitTerminal(photo.id)
        assertEquals("FAILED", failed.state)
        assertNull(failed.derivativeRelativePath)
        assertNull(database.photoDao().photoForReport(report.id, photo.id)?.derivativeRelativePath)
        db.execSQL("DROP TRIGGER reject_seal")
        photoRepository.updatePhotoWatermarkSettings(
            report.id, ReportPhotoWatermarkConfigV1(includeNote = true, customNote = "Baru"),
            false, false, false,
        )
        val reopened = PhotoRepository(database, context.filesDir)
        reopened.retryEvidenceSeal(photo.id)
        val recovered = awaitTerminal(photo.id)
        assertEquals("SEALED", recovered.state)
        assertEquals(listOf("Awal"), reopened.frozenWatermarkLinesForReport(report.id)[photo.id])
        assertEquals(recovered.derivativeRelativePath, database.photoDao().photoForReport(report.id, photo.id)?.derivativeRelativePath)
        assertEquals(recovered.derivativeSha256, sha256(File(context.filesDir, requireNotNull(recovered.derivativeRelativePath))))
        assertEquals(failed.sourceSha256, sha256(File(context.filesDir, photo.sourceRelativePath)))
    }

    @Test fun withdrawingGpsRetiresTheSignedCopyAndOptInDoesNotResurrectIt() = runBlocking {
        val report = repository.createDraft(
            repository.createProject("GPS withdrawal").id, BuiltInTemplates.all.first(),
            "GPS fixture", "2026-10-25", "QA", null,
        )
        val gpsRepo = PhotoRepository(database, context.filesDir, hasFineLocationPermission = { true })
        val config = ReportPhotoWatermarkConfigV1()
        gpsRepo.updatePhotoWatermarkSettings(report.id, config, true, false, true)
        val photo = gpsRepo.commitCapturedFile(
            report.id, fixtureFile(), 1_796_826_529_000L,
            PhotoLocation(-6.2, 106.8, PhotoLocationSource.DEVICE, 1.0, 1_796_826_529_000L),
        ).photo
        val original = awaitTerminal(photo.id)
        assertEquals("SEALED", original.state)
        val gps = "-6.20000, 106.80000"
        val frozen = gpsRepo.frozenWatermarkLinesForReport(report.id).getValue(photo.id)
        assertTrue(gps in frozen)
        val retiredFile = File(context.filesDir, requireNotNull(original.derivativeRelativePath))
        assertTrue(retiredFile.isFile)
        gpsRepo.updatePhotoWatermarkSettings(report.id, config.copy(includeStaff = true), true, false, true)
        assertEquals(original.derivativeSha256, sha256(retiredFile))
        gpsRepo.updatePhotoWatermarkSettings(report.id, config, false, false, false)
        assertTrue(!retiredFile.exists())
        assertEquals("GPS_REVOKED", gpsRepo.evidenceForPhoto(photo.id)?.state)
        assertNull(database.photoDao().photoForReport(report.id, photo.id)?.latitude)
        assertNull(database.photoDao().evidenceForPhoto(photo.id)?.locationLatitude)
        gpsRepo.updatePhotoWatermarkSettings(report.id, config, true, false, true)
        gpsRepo.retryEvidenceSeal(photo.id)
        assertEquals("GPS_REVOKED", gpsRepo.evidenceStatesForReport(report.id)[photo.id])
        assertEquals(frozen - gps, gpsRepo.frozenWatermarkLinesForReport(report.id)[photo.id])
        val preview = requireNotNull(gpsRepo.previewBitmap(photo, 1200))
        val pdf = gpsRepo.exportBitmapForPdf(photo, 1200)
        try {
            assertTrue(preview.sameAs(pdf))
        } finally {
            preview.recycle()
            pdf.recycle()
        }
        assertShareBlocked(photo)
        assertEquals(original.sourceSha256, sha256(File(context.filesDir, photo.sourceRelativePath)))
    }

    private suspend fun assertShareBlocked(photo: com.fotolapor.poc.report.data.PhotoEntity) {
        val scratch = File.createTempFile("privacy", ".jpg", context.cacheDir)
        try {
            val outcome = runCatching {
                photoRepository.sealSharingPhoto(photo, scratch) { fail("invalid proof was shared") }
            }
            assertTrue(outcome.exceptionOrNull() is IOException || outcome.exceptionOrNull() is IllegalStateException)
        } finally {
            scratch.delete()
        }
    }

    private suspend fun awaitTerminal(photoId: String): PhotoEvidenceEntity {
        repeat(150) {
            val row = requireNotNull(photoRepository.evidenceForPhoto(photoId))
            if (row.state != "PENDING") return row
            delay(200)
        }
        error("Evidence remained pending")
    }

    private suspend fun fixtureFile(): File {
        val temp = photoRepository.createCaptureTempFile()
        val fixture = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.rgb(40, 120, 80))
        }
        try {
            FileOutputStream(temp).use { output ->
                assertTrue(fixture.compress(Bitmap.CompressFormat.JPEG, 90, output))
            }
        } finally {
            fixture.recycle()
        }
        return temp
    }
}
