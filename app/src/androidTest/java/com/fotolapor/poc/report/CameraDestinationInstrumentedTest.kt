package com.fotolapor.poc.report

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fotolapor.poc.report.data.*
import com.fotolapor.poc.watermark.PhotoWatermarkStyle
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import java.io.File
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Synthetic data in a dedicated Room database. Does not touch the installed app's library. */
@RunWith(AndroidJUnit4::class)
class CameraDestinationInstrumentedTest {
    @get:Rule val ui = createComposeRule()
    private val app = ApplicationProvider.getApplicationContext<Context>()
    private val stamp = ReportPhotoWatermarkConfigV1(style = PhotoWatermarkStyle.FIELD)

    @Test fun singleLensAndInFlightStatesCannotDispatchASwitch() {
        val both = mutableStateOf(false)
        val idle = mutableStateOf(true)
        var switched = false
        ui.setContent {
            MaterialTheme {
                Column { CameraLensButton(false, true, both.value, idle.value) { switched = true } }
            }
        }
        val control = ui.onNodeWithTag("camera-flip")
        control.assertIsNotEnabled().assertContentDescriptionEquals("Hanya kamera belakang tersedia")
        control.performTouchInput { click(center) }
        ui.runOnIdle { assertFalse(switched); both.value = true; idle.value = false }
        control.assertIsNotEnabled().performTouchInput { click(center) }
        ui.runOnIdle { assertFalse(switched); idle.value = true }
        control.assertIsEnabled().assertContentDescriptionEquals("Ganti ke kamera depan").performClick()
        ui.runOnIdle { assertTrue(switched) }
    }

    @Test fun choosingQuickOrAnExistingDraftNeverSilentlyReopensACompletedReport() {
        val name = "qa-picker-${UUID.randomUUID()}.db"
        val root = File(app.cacheDir, name).apply { check(mkdirs()) }
        val db = ReportDatabase.open(app, name)
        val photos = PhotoRepository(db, root)
        val repository = AutoLaporRepository(db)
        val visible = mutableStateOf(true)
        val opened = CopyOnWriteArrayList<String>()
        try {
            val completed = runBlocking {
                val id = repository.start("service", "Sudah selesai", watermarkConfig = stamp)
                val image = photos.createCaptureTempFile()
                writeSensorJpeg(image)
                val picture = photos.commitCapturedFile(id, image, System.currentTimeMillis(), categoryId = "BEFORE")
                withTimeout(30_000) {
                    while (db.photoDao().evidenceForPhoto(picture.photo.id)?.state == "PENDING") delay(60)
                }
                assertEquals("SEALED", db.photoDao().evidenceForPhoto(picture.photo.id)?.state)
                repository.finish(id, allowIncomplete = true)
            }
            val paused = runBlocking {
                repository.start("service", "Servis AC", customer = "Pelanggan A", watermarkConfig = stamp)
            }
            val active = runBlocking {
                repository.stage(paused, "PROCESS")
                repository.start("service", "Servis pompa", watermarkConfig = stamp, expectedActiveId = paused)
            }
            runBlocking {
                assertTrue(runCatching { repository.resumeForCamera(completed, active) }.isFailure)
                assertTrue(runCatching { repository.resumeForCamera(paused, null) }.isFailure)
                assertTrue(runCatching {
                    repository.start("service", "Tidak boleh dibuat", watermarkConfig = stamp,
                        expectedPresetVersion = -1, expectedActiveId = active)
                }.isFailure)
                // Failed creation after releasing the slot must leave the original draft active.
                assertEquals(active, db.autoLaporDao().activeSession()?.reportId)
                val rows = repository.cameraChoices().first()
                assertEquals(listOf(active, paused), rows.map { it.reportId })
                assertTrue(rows.all { it.templateName.isNotBlank() && it.jobDate.isNotBlank() && it.photoCount == 0 })
            }
            ui.setContent {
                if (visible.value) {
                    val state = repository.state.collectAsState(initial = null).value
                    if (state != null) MaterialTheme { CameraDestination(repository, state) { opened += it } }
                }
            }
            fun present(tag: String) = ui.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
            ui.waitUntil(10_000) { present("camera-mode-photo") }
            ui.onNodeWithTag("camera-screen").assertDoesNotExist()
            ui.onNodeWithTag("camera-mode-photo").performClick()
            assertEquals(QUICK_PHOTO_ID, opened.single())
            assertEquals(active, runBlocking { db.autoLaporDao().activeSession()?.reportId })
            ui.onNodeWithTag("camera-mode-report").performClick()
            ui.waitUntil(10_000) { present("camera-resume-$active") }
            ui.onNodeWithTag("camera-resume-$active").assertTextContains("Servis pompa").performClick()
            ui.waitUntil(10_000) { opened.last() == active }
            ui.onNodeWithTag("camera-resume-$completed").assertDoesNotExist()
            ui.onNodeWithTag("camera-report-list").performScrollToNode(hasTestTag("camera-resume-$paused"))
            ui.onNodeWithTag("camera-resume-$paused").assertTextContains("Servis AC").assertIsEnabled().performClick()
            ui.waitUntil(10_000) { opened.last() == paused }
            runBlocking {
                val state = repository.state.first()
                assertEquals(paused, state.active?.report?.id)
                assertEquals("PROCESS", state.active?.stageId)
                assertEquals(setOf(active), state.pausedReportIds)
                assertEquals(setOf(completed), state.finishedReportIds)
                val sensor = photos.createCaptureTempFile()
                writeSensorJpeg(sensor)
                val quick = photos.commitCapturedFile(QUICK_PHOTO_ID, sensor, System.currentTimeMillis()).photo
                val selected = listOf(GallerySelection(quick.id))
                for (id in listOf(completed, paused, active)) {
                    assertTrue("Legacy picker bypassed destination checks", runCatching {
                        photos.attachGalleryPhotos(id, selected)
                    }.isFailure)
                }
                assertEquals(1, photos.countForReport(completed))
                assertEquals(0, photos.countForReport(paused))
                assertEquals(0, photos.countForReport(active))
                repository.attach(paused, "PROCESS", selected)
                assertEquals("PROCESS", db.photoDao().photoForReport(paused, quick.id)?.categoryId)
                assertEquals(1, repository.cameraChoices().first().single { it.reportId == paused }.photoCount)
                assertEquals(1, photos.countForReport(QUICK_PHOTO_ID))
            }
        } finally {
            runCatching { ui.runOnIdle { visible.value = false }; ui.waitForIdle() }
            runBlocking { photos.finishSealing().join() }
            db.close()
            app.deleteDatabase(name)
            root.deleteRecursively()
        }
    }

    private fun writeSensorJpeg(file: File) {
        val bitmap = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap)
            canvas.drawColor(Color.WHITE)
            canvas.drawRect(0f, 60f, 320f, 420f, Paint().apply { color = Color.RED })
            canvas.drawRect(320f, 60f, 640f, 420f, Paint().apply { color = Color.BLUE })
            file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 98, it)) }
        } finally {
            bitmap.recycle()
        }
        ExifInterface(file.absolutePath).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }
    }

    @Test fun unsupportedFrameRetainsEveryDeliveredByteAndReportsActualRatio() {
        val name = "qa-frame-${UUID.randomUUID()}.db"
        val root = File(app.cacheDir, name).apply { check(mkdirs()) }
        val db = ReportDatabase.open(app, name)
        val photos = PhotoRepository(db, root)
        try {
            runBlocking {
                photos.quickPhotoDraft()
                val native = photos.createCaptureTempFile()
                writeSensorJpeg(native)
                val untouched = native.productPdfSha256()
                val committed = photos.commitCapturedFile(QUICK_PHOTO_ID, native, System.currentTimeMillis()).photo
                val original = File(root, committed.sourceRelativePath)
                val exif = ExifInterface(original.absolutePath)
                assertEquals(90, exif.rotationDegrees)
                assertFalse(exif.isFlipped)
                val frame = checkNotNull(BitmapFactory.decodeFile(original.absolutePath))
                try {
                    assertEquals(640, frame.width)
                    assertEquals(480, frame.height)
                    assertTrue("4:3, bukan 16:9" in checkNotNull(cameraFrameNotice(frame.width, frame.height, true)))
                    assertNull(cameraFrameNotice(frame.width, frame.height, false))
                    val left = frame.getPixel(50, 70)
                    val right = frame.getPixel(600, 410)
                    assertTrue(Color.red(left) > 200 && Color.blue(left) < 50)
                    assertTrue(Color.red(right) < 50 && Color.blue(right) > 200)
                    // The white margins would be lost if the staged original were cropped.
                    assertTrue(Color.green(frame.getPixel(50, 10)) > 240)
                    assertTrue(Color.green(frame.getPixel(600, 470)) > 240)
                } finally {
                    frame.recycle()
                }
                photos.finishSealing().join()
                assertEquals(1, photos.countForReport(QUICK_PHOTO_ID))
                val proof = checkNotNull(db.photoDao().evidenceForPhoto(committed.id))
                assertEquals("SEALED", proof.state)
                assertEquals(90, proof.orientationDegrees)
                assertEquals(proof.sourceSha256, File(root, committed.sourceRelativePath).productPdfSha256())
                assertEquals(untouched, proof.sourceSha256)
                assertFalse(native.exists())
            }
        } finally {
            runBlocking { photos.finishSealing().join() }
            db.close()
            app.deleteDatabase(name)
            root.deleteRecursively()
        }
    }
}
