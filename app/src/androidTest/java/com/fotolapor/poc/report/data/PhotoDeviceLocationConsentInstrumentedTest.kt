package com.fotolapor.poc.report.data

import android.content.Context
import android.Manifest
import android.content.pm.PackageManager
import android.location.LocationManager
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fotolapor.poc.report.BuiltInTemplates
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.FileOutputStream
import org.junit.Assume.assumeTrue
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class PhotoDeviceLocationConsentInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val token = UUID.randomUUID().toString().replace("-", "")
    private val databaseName = "device_location_$token.db"
    private val activeStore = PreferenceActiveReportStore(context, "device_location_active_$token")
    private lateinit var database: ReportDatabase
    private lateinit var reportRepository: ReportRepository

    @Before fun setUp() {
        database = ReportDatabase.open(context, databaseName)
        reportRepository = ReportRepository(database.reportDao(), activeStore)
    }

    @After fun tearDown() {
        runBlocking { activeStore.set(null) }
        database.close()
        context.deleteDatabase(databaseName)
    }

    @Test fun deviceCoordinatesRequireReportConsentAndRuntimePermission() = runBlocking {
        val report = reportRepository.createDraft(
            projectId = reportRepository.createProject("Fixture project").id,
            template = BuiltInTemplates.all.first(),
            title = "Device GPS consent fixture",
            jobDate = "2026-11-06",
            staffName = "QA",
            locationText = null,
        )
        val location = PhotoLocation(
            latitude = -6.2,
            longitude = 106.8,
            source = PhotoLocationSource.DEVICE,
            accuracyMeters = 4.5,
            capturedAtEpochMs = 1_798_286_400_000L,
        )
        val reportPermissionRepository = PhotoRepository(
            database,
            context.filesDir,
            hasFineLocationPermission = { true },
        )
        val noReportConsent = reportPermissionRepository.commitCapturedFile(
            report.id,
            jpegTemp(reportPermissionRepository),
            1_798_286_400_000L,
            location,
        ).photo
        assertNull(noReportConsent.latitude)
        assertNull(noReportConsent.longitude)
        assertNull(noReportConsent.locationSource)

        assertEquals(
            1,
            database.reportDao().updatePhotoWatermarkSettings(
                id = report.id,
                configVersion = ReportPhotoWatermarkConfigV1.VERSION,
                configJson = ReportPhotoWatermarkConfigV1.DEFAULT_JSON,
                allowDeviceGps = true,
                readExifGps = false,
                watermarkGps = false,
                updatedAtEpochMs = System.currentTimeMillis(),
            ),
        )
        val noRuntimePermissionRepository = PhotoRepository(
            database,
            context.filesDir,
            hasFineLocationPermission = { false },
        )
        val noRuntimePermission = noRuntimePermissionRepository.commitCapturedFile(
            report.id,
            jpegTemp(noRuntimePermissionRepository),
            1_798_286_400_000L,
            location,
        ).photo
        assertNull(noRuntimePermission.latitude)
        assertNull(noRuntimePermission.longitude)
        assertNull(noRuntimePermission.locationSource)

        val permittedRepository = PhotoRepository(
            database,
            context.filesDir,
            hasFineLocationPermission = { true },
        )
        val permitted = permittedRepository.commitCapturedFile(
            report.id,
            jpegTemp(permittedRepository),
            1_798_286_400_000L,
            location,
        ).photo
        assertEquals(-6.2, requireNotNull(permitted.latitude), 0.0001)
        assertEquals(106.8, requireNotNull(permitted.longitude), 0.0001)
        assertEquals("DEVICE", permitted.locationSource)
        assertEquals(4.5, requireNotNull(permitted.locationAccuracyMeters), 0.0001)
        assertEquals(location.capturedAtEpochMs, permitted.locationCapturedAtEpochMs)
    }

    @Test fun currentDeviceGpsIsNotReadUntilReportAndRuntimeConsent() = runBlocking {
        val report = reportRepository.createDraft(
            projectId = reportRepository.createProject("Fixture project").id,
            template = BuiltInTemplates.all.first(),
            title = "GPS policy fixture",
            jobDate = "2026-11-06",
            staffName = "QA",
            locationText = null,
        )
        val locationManager = requireNotNull(context.getSystemService(LocationManager::class.java))
        val permissionGranted = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val repository = PhotoRepository(
            database,
            context.filesDir,
            hasFineLocationPermission = { permissionGranted },
        )
        assertNull(repository.latestAllowedDeviceLocation(report.id, locationManager))
        assertEquals(
            1,
            database.reportDao().updatePhotoWatermarkSettings(
                id = report.id,
                configVersion = ReportPhotoWatermarkConfigV1.VERSION,
                configJson = ReportPhotoWatermarkConfigV1.DEFAULT_JSON,
                allowDeviceGps = true,
                readExifGps = false,
                watermarkGps = false,
                updatedAtEpochMs = System.currentTimeMillis(),
            ),
        )
        assertNull(
            PhotoRepository(database, context.filesDir, hasFineLocationPermission = { false })
                .latestAllowedDeviceLocation(report.id, locationManager),
        )
    }

    @Test fun authorizedFreshGpsProviderLocationIsReturnedWhenAvailable() = runBlocking {
        assumeTrue(
            context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED,
        )
        val locationManager = requireNotNull(context.getSystemService(LocationManager::class.java))
        val expected = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER)
        assumeTrue(expected != null && System.currentTimeMillis() - expected.time in 0L..15 * 60 * 1000L)
        val expectedFix = requireNotNull(expected)
        val report = reportRepository.createDraft(
            projectId = reportRepository.createProject("Fixture project").id,
            template = BuiltInTemplates.all.first(),
            title = "GPS provider fixture",
            jobDate = "2026-11-06",
            staffName = "QA",
            locationText = null,
        )
        val repository = PhotoRepository(
            database,
            context.filesDir,
            hasFineLocationPermission = {
                context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
                    PackageManager.PERMISSION_GRANTED
            },
        )
        assertEquals(
            true,
            repository.updatePhotoWatermarkSettings(
                reportId = report.id,
                config = ReportPhotoWatermarkConfigV1(),
                allowDeviceGps = true,
                readExifGps = false,
                watermarkGps = false,
            ),
        )
        val actual = requireNotNull(repository.latestAllowedDeviceLocation(report.id, locationManager))
        assertEquals(expectedFix.latitude, actual.latitude, 0.0001)
        assertEquals(expectedFix.longitude, actual.longitude, 0.0001)
        assertEquals(PhotoLocationSource.DEVICE, actual.source)
        assertEquals(expectedFix.time, actual.capturedAtEpochMs)
    }

    private fun jpegTemp(repository: PhotoRepository) = repository.createCaptureTempFile().also { file ->
        val bitmap = Bitmap.createBitmap(16, 12, Bitmap.Config.ARGB_8888)
        try {
            FileOutputStream(file).use { output ->
                check(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output))
                output.fd.sync()
            }
        } finally {
            bitmap.recycle()
        }
    }
}
