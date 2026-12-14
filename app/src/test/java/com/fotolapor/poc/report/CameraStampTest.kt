package com.fotolapor.poc.report

import com.fotolapor.poc.report.data.PhotoLocation
import com.fotolapor.poc.report.data.PhotoLocationSource
import com.fotolapor.poc.report.data.ReportPhotoWatermarkSettings
import com.fotolapor.poc.watermark.PhotoWatermarkCorner
import com.fotolapor.poc.watermark.PhotoWatermarkStyle
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CameraStampTest {
    private val time = Calendar.getInstance().apply {
        clear()
        set(2026, Calendar.DECEMBER, 12, 18, 59, 59)
    }.timeInMillis

    private val settings = ReportPhotoWatermarkSettings(
        config = ReportPhotoWatermarkConfigV1(
            includeDate = true,
            includeTime = true,
            includeJob = true,
            includeStaff = true,
            includeNote = true,
            customNote = "  Gardu A\nBlok 2  ",
            style = PhotoWatermarkStyle(72, PhotoWatermarkCorner.TOP_RIGHT),
        ),
        allowDeviceGps = true,
        readExifGps = true,
        watermarkGps = true,
    )
    private val fix = PhotoLocation(-2.98, 104.76, PhotoLocationSource.DEVICE, capturedAtEpochMs = time)

    @Test fun noPermissionStillFreezesCustomTextAndAppearanceWithoutInternalDestination() {
        val preview = cameraStampAt(time, settings, fix, false)
        assertEquals(listOf("2026-12-12", "18:59", "Gardu A Blok 2"), preview.lines)
        assertNull(preview.location)
        assertEquals(PhotoWatermarkCorner.TOP_RIGHT, preview.config.style.corner)
        assertEquals(72, preview.config.style.opacityPercent)
        assertEquals(preview, cameraStampAt(time, settings, fix, false))
    }

    @Test fun shutterUsesItsActualMinuteAndNewSettingsDoNotChangeAnEarlierSnapshot() {
        val original = cameraStampAt(time, settings, null, false)
        val next = cameraStampAt(
            time + 1_000,
            settings.copy(config = settings.config.copy(includeDate = false, customNote = "Baru")),
            null,
            false,
        )
        assertEquals(listOf("19:00", "Baru"), next.lines)
        assertEquals(listOf("2026-12-12", "18:59", "Gardu A Blok 2"), original.lines)
    }

    @Test fun noStaleFutureOrExifLocationEvenWhenDeviceGpsIsEnabled() {
        val fresh = cameraStampAt(time, settings, fix, true)
        assertEquals(fix, fresh.location)
        assertEquals("-2.98000, 104.76000", fresh.lines[2])
        val candidates = listOf(
            null,
            fix.copy(capturedAtEpochMs = null),
            fix.copy(capturedAtEpochMs = time + 1),
            fix.copy(capturedAtEpochMs = time - 900_001),
            fix.copy(source = PhotoLocationSource.EXIF, capturedAtEpochMs = null),
        )
        candidates.forEach {
            val stamp = cameraStampAt(time, settings, it, true)
            assertNull(stamp.location)
            assertEquals(listOf("2026-12-12", "18:59", "Gardu A Blok 2"), stamp.lines)
        }
    }

    @Test fun consentAndDisplayAreSeparateAndAnOffStampDoesNotGatherCoordinates() {
        listOf(
            settings.copy(allowDeviceGps = false),
            settings.copy(watermarkGps = false),
        ).forEach {
            val stamp = cameraStampAt(time, it, fix, true)
            assertNull(stamp.location)
            assertEquals(3, stamp.lines.size)
        }
        val disabled = cameraStampAt(time, settings.copy(config = settings.config.copy(enabled = false)), fix, true)
        assertEquals(emptyList<String>(), disabled.lines)
        assertNull(disabled.location)
    }
}
