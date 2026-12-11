package com.fotolapor.poc.report.data

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fotolapor.poc.report.BuiltInTemplates
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class PhotoExifLocationConsentInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val token = UUID.randomUUID().toString().replace("-", "")
    private val databaseName = "exif_consent_$token.db"
    private val activeStore = PreferenceActiveReportStore(context, "exif_consent_active_$token")
    private lateinit var database: ReportDatabase
    private lateinit var reportRepository: ReportRepository
    private lateinit var photoRepository: PhotoRepository

    @Before fun setUp() {
        database = ReportDatabase.open(context, databaseName)
        reportRepository = ReportRepository(database.reportDao(), activeStore)
        photoRepository = PhotoRepository(database, context.filesDir)
    }

    @After fun tearDown() {
        runBlocking { activeStore.set(null) }
        database.close()
        context.deleteDatabase(databaseName)
    }

    @Test fun importedExifCoordinatesAreAbsentByDefaultAndStoredOnlyAfterExifOptIn() = runBlocking {
        val report = reportRepository.createDraft(
            projectId = reportRepository.createProject("Fixture project").id,
            template = BuiltInTemplates.all.first(),
            title = "EXIF consent fixture",
            jobDate = "2026-11-06",
            staffName = "QA",
            locationText = null,
        )
        val fixture = createGeotaggedImage()
        try {
            val first = photoRepository.importPickedPhoto(report.id, fixture.uri, context.contentResolver).photo
            assertNull(first.latitude)
            assertNull(first.longitude)
            assertNull(first.locationSource)
            assertEquals(fixture.sha256, first.sourceSha256)

            val revisionBeforeSettings = requireNotNull(database.reportDao().byId(report.id)).revision
            assertEquals(
                true,
                photoRepository.updatePhotoWatermarkSettings(
                    reportId = report.id,
                    config = ReportPhotoWatermarkConfigV1(),
                    allowDeviceGps = false,
                    readExifGps = true,
                    watermarkGps = true,
                ),
            )
            assertEquals(
                revisionBeforeSettings + 1,
                requireNotNull(database.reportDao().byId(report.id)).revision,
            )
            val backfilled = requireNotNull(database.photoDao().photoForReport(report.id, first.id))
            assertEquals(-6.2, requireNotNull(backfilled.latitude), 0.0001)
            assertEquals(106.8, requireNotNull(backfilled.longitude), 0.0001)
            val second = photoRepository.importPickedPhoto(report.id, fixture.uri, context.contentResolver).photo
            assertEquals(-6.2, requireNotNull(second.latitude), 0.0001)
            assertEquals(106.8, requireNotNull(second.longitude), 0.0001)
            assertEquals("EXIF", second.locationSource)
            assertNull(second.locationAccuracyMeters)
            assertNull(second.locationCapturedAtEpochMs)
            assertEquals(fixture.sha256, second.sourceSha256)
            assertEquals(fixture.bytes.size.toLong(), second.byteSize)
            val original = File(context.filesDir, second.sourceRelativePath)
            val originalBeforePreview = original.readBytes()
            val preview = requireNotNull(photoRepository.thumbnail(second))
            try {
                val cached = requireNotNull(database.photoDao().photoForReport(report.id, second.id))
                assertEquals("DERIVATIVE_READY", cached.processingStatus)
                var derivative = File(context.filesDir, requireNotNull(cached.derivativeRelativePath))
                assertEquals(true, derivative.isFile)
                // Async seal may supersede the plain derivative at any moment;
                // always re-read the currently linked derivative before use.
                derivative = File(
                    context.filesDir,
                    requireNotNull(database.photoDao().photoForReport(report.id, second.id)?.derivativeRelativePath),
                )
                val coordinates = FloatArray(2)
                assertEquals(false, ExifInterface(derivative.absolutePath).getLatLong(coordinates))
                assertEquals(originalBeforePreview.toList(), original.readBytes().toList())
                val center = preview.getPixel(preview.width / 2, preview.height / 2)
                val stampVisible = (preview.height * 3 / 5 until preview.height).any { y ->
                    (0 until preview.width).any { x ->
                        kotlin.math.abs(luminance(preview.getPixel(x, y)) - luminance(center)) > 12
                    }
                }
                assertTrue("The metadata stamp must be visible inside the photo", stampVisible)
                val oldDerivativePath = requireNotNull(
                    database.photoDao().photoForReport(report.id, second.id)?.derivativeRelativePath,
                )
                derivative = File(context.filesDir, oldDerivativePath)
                val gpsTextPixels = brightPixelsInWatermarkBand(derivative)
                val revisionBeforeRevocation =
                    requireNotNull(database.reportDao().byId(report.id)).revision
                assertEquals(
                    true,
                    photoRepository.updatePhotoWatermarkSettings(
                        reportId = report.id,
                        config = ReportPhotoWatermarkConfigV1(),
                        allowDeviceGps = false,
                        readExifGps = false,
                        watermarkGps = true,
                    ),
                )
                assertEquals(
                    revisionBeforeRevocation + 1,
                    requireNotNull(database.reportDao().byId(report.id)).revision,
                )
                val revoked = requireNotNull(database.photoDao().photoForReport(report.id, second.id))
                assertNull(revoked.latitude)
                assertNull(revoked.longitude)
                assertNull(revoked.locationSource)
                assertNull(revoked.derivativeRelativePath)
                assertEquals("SOURCE_SAVED", revoked.processingStatus)
                assertTrue("old derivative must be deleted: ${derivative.absolutePath} parent=${derivative.parentFile?.list()?.joinToString()}", !derivative.exists())

                val regeneratedPreview = requireNotNull(photoRepository.thumbnail(revoked))
                try {
                    val regenerated = requireNotNull(database.photoDao().photoForReport(report.id, second.id))
                    val regeneratedPath = requireNotNull(regenerated.derivativeRelativePath)
                    val regeneratedFile = File(context.filesDir, regeneratedPath)
                    assertEquals(false, oldDerivativePath == regeneratedPath)
                    assertEquals(true, regeneratedFile.isFile)
                    assertEquals(
                        false,
                        ExifInterface(regeneratedFile.absolutePath).getLatLong(FloatArray(2)),
                    )
                    assertTrue(gpsTextPixels > brightPixelsInWatermarkBand(regeneratedFile))
                    assertEquals(originalBeforePreview.toList(), original.readBytes().toList())
                } finally {
                    regeneratedPreview.recycle()
                }
            } finally {
                preview.recycle()
            }
        } finally {
            context.contentResolver.delete(fixture.uri, null, null)
            fixture.file.delete()
        }
    }

    private fun luminance(color: Int): Int =
        (android.graphics.Color.red(color) * 299 +
            android.graphics.Color.green(color) * 587 +
            android.graphics.Color.blue(color) * 114) / 1000
    private fun brightPixelsInWatermarkBand(file: File): Int {
        val bitmap = requireNotNull(BitmapFactory.decodeFile(file.absolutePath))
        try {
            var brightPixels = 0
            val top = bitmap.height * 3 / 5
            for (y in top until bitmap.height) {
                for (x in 0 until bitmap.width) {
                    if (luminance(bitmap.getPixel(x, y)) > 160) brightPixels++
                }
            }
            return brightPixels
        } finally {
            bitmap.recycle()
        }
    }

    private data class ImageFixture(val uri: Uri, val file: File, val bytes: ByteArray, val sha256: String)

    private fun createGeotaggedImage(): ImageFixture {
        val file = File(context.cacheDir, "exif-consent-$token.jpg")
        val bitmap = Bitmap.createBitmap(480, 320, Bitmap.Config.ARGB_8888)
        try {
            for (y in 0 until bitmap.height) {
                for (x in 0 until bitmap.width) bitmap.setPixel(x, y, 0xff336699.toInt())
            }
            FileOutputStream(file).use { output ->
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, 92, output))
            }
        } finally {
            bitmap.recycle()
        }
        ExifInterface(file.absolutePath).apply {
            setLatLong(-6.2, 106.8)
            saveAttributes()
        }
        val sourceCoordinates = requireNotNull(ExifInterface(file.absolutePath).latLong)
        assertEquals(-6.2, sourceCoordinates[0], 0.0001)
        assertEquals(106.8, sourceCoordinates[1], 0.0001)
        val bytes = file.readBytes()
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "exif-consent-$token.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/FotoLaporTest")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri = requireNotNull(context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values))
        try {
            requireNotNull(context.contentResolver.openOutputStream(uri, "w")).use { it.write(bytes) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                context.contentResolver.update(
                    uri,
                    ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) },
                    null,
                    null,
                )
            }
        } catch (failure: Throwable) {
            context.contentResolver.delete(uri, null, null)
            file.delete()
            throw failure
        }
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
        return ImageFixture(uri, file, bytes, digest)
    }
}
