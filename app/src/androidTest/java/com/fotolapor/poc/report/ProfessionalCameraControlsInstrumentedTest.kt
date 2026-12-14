package com.fotolapor.poc.report

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.os.Build
import android.content.res.Configuration
import android.view.View
import android.view.ViewGroup
import androidx.camera.core.CameraSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.exifinterface.media.ExifInterface
import com.fotolapor.poc.watermark.PhotoWatermarkStyle
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fotolapor.poc.report.data.*
import java.io.File
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Dedicated QA AVD, granted CAMERA by host. No real device, customer file or report required.
 * This tests the supported controls, not the physical flash brightness or focus accuracy. */
@RunWith(AndroidJUnit4::class)
class ProfessionalCameraControlsInstrumentedTest {
    @get:Rule val ui = createComposeRule()
    private val app = ApplicationProvider.getApplicationContext<Context>()

    private fun has(tag: String) = ui.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    private fun tap(tag: String) {
        ui.waitUntil(15_000) { has(tag) }
        val node = ui.onNodeWithTag(tag)
        if (runCatching { node.assertIsDisplayed() }.isFailure) node.performScrollTo()
        node.assertIsEnabled().performClick()
        ui.waitForIdle()
    }
    private fun ready() {
        ui.waitUntil(45_000) {
            has("camera-preview-streaming") &&
                runCatching { ui.onNodeWithTag("camera-capture").assertIsEnabled() }.isSuccess
        }
    }

    private fun preview(view: View): PreviewView? {
        if (view is PreviewView) return view
        if (view is ViewGroup) for (i in 0 until view.childCount) {
            preview(view.getChildAt(i))?.let { return it }
        }
        return null
    }

    /** A negative determinant means the sensor-to-screen transform includes one reflection.
     * Verify the actual PreviewView matrix, not the text label on the switch. */
    private fun verifyPreview(root: View, front: Boolean): Float {
        val determinant = ui.runOnIdle {
            val matrix = checkNotNull(preview(root)?.sensorToViewTransform)
            val v = FloatArray(9)
            matrix.getValues(v)
            v[0] * v[4] - v[1] * v[3]
        }
        assertTrue("Missing sensor transform", determinant.isFinite() && determinant != 0f)
        assertEquals("Preview reflection", front, determinant < 0f)
        ui.onNodeWithTag("camera-watermark-overlay").assertExists()
        return determinant
    }

    private fun verifySaved(root: File, db: ReportDatabase, photo: PhotoEntity, report: String): JSONObject {
        val source = File(root, photo.sourceRelativePath)
        val exif = ExifInterface(source.absolutePath)
        assertFalse("Original unexpectedly mirrored", exif.isFlipped)
        assertEquals(photo.orientationDegrees, exif.rotationDegrees)
        val portrait = if (photo.orientationDegrees % 180 == 0) photo.pixelHeight > photo.pixelWidth
            else photo.pixelWidth > photo.pixelHeight
        assertEquals(app.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT, portrait)
        val proof = runBlocking { checkNotNull(db.photoDao().evidenceForPhoto(photo.id)) }
        assertEquals("SEALED", proof.state)
        assertEquals(report, proof.reportId)
        assertEquals(photo.sourceSha256, source.productPdfSha256())
        assertEquals(photo.sourceSha256, proof.sourceSha256)
        val marked = File(root, checkNotNull(proof.derivativeRelativePath))
        assertEquals(proof.derivativeSha256, marked.productPdfSha256())
        assertNotEquals(proof.sourceSha256, proof.derivativeSha256)
        assertFalse("Watermarked output unexpectedly mirrored", ExifInterface(marked.absolutePath).isFlipped)
        return JSONObject().put("size", "${photo.pixelWidth}x${photo.pixelHeight}")
            .put("rotation", exif.rotationDegrees).put("mirrored", exif.isFlipped)
            .put("portrait", portrait).put("seal", proof.state).put("derivative", proof.derivativeSha256)
    }

    @Test fun actualCameraControlsRebindAndSaveWithRequestedAspect() {
        check(Build.FINGERPRINT.contains("generic") || Build.HARDWARE.contains("ranchu") ||
            Build.HARDWARE.contains("goldfish") || Build.MODEL.contains("sdk", ignoreCase = true)) {
            "QA emulator only"
        }
        assertEquals(PackageManager.PERMISSION_GRANTED, app.checkSelfPermission(Manifest.permission.CAMERA))
        val root = File(app.cacheDir, "qa-controls-${UUID.randomUUID()}").apply { check(mkdirs()) }
        val name = "qa-controls-${UUID.randomUUID()}.db"
        val db = ReportDatabase.open(app, name)
        val photos = PhotoRepository(db, root)
        val saved = CopyOnWriteArrayList<String>()
        val visible = mutableStateOf(true)
        val receipt = JSONObject().put("api", Build.VERSION.SDK_INT)
        lateinit var window: View
        try {
            ui.setContent {
                if (visible.value) {
                    val host = LocalContext.current
                    val hostView = LocalView.current
                    SideEffect { window = hostView.rootView }
                    val fixture = remember(host) {
                        object : ContextWrapper(host) { override fun getFilesDir() = root }
                    }
                    CompositionLocalProvider(LocalContext provides fixture) {
                        MaterialTheme {
                            QuickPhotoCameraScreen(
                                photos, LocalLifecycleOwner.current, onBack = {}, onOpenGallery = {},
                                onPhotoSaved = { saved += it },
                            )
                        }
                    }
                }
            }
            ready()
            val provider = ProcessCameraProvider.getInstance(app).get()
            val rear = provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
            val both = rear && provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
            receipt.put("initialTransform", verifyPreview(window, !rear).toDouble())
            val flip = ui.onNodeWithTag("camera-flip").assertIsDisplayed()
            if (both) {
                flip.assertIsEnabled().assertContentDescriptionEquals("Ganti ke kamera depan")
                tap("camera-flip")
                ready()
                receipt.put("frontTransform", verifyPreview(window, true).toDouble())
                flip.assertContentDescriptionEquals("Ganti ke kamera belakang")
                tap("camera-flip")
                ready()
                receipt.put("rearTransform", verifyPreview(window, false).toDouble())
            } else {
                flip.assertIsNotEnabled().assertContentDescriptionEquals(
                    if (rear) "Hanya kamera belakang tersedia" else "Hanya kamera depan tersedia",
                )
            }
            val metering = ui.onNodeWithTag("camera-metering")
            metering.performTouchInput { click(center) }
            receipt.put("tapFocusFeedback", has("camera-metering-note"))
            val flash = has("camera-flash")
            receipt.put("flashExposed", flash)
            if (flash) {
                tap("camera-flash")
                ui.onNodeWithText("Flash aktif").assertExists()
                tap("camera-flash")
                ui.onNodeWithText("Flash aktif").assertDoesNotExist()
            }
            // Send a two-finger spread directly to the production metering surface.
            metering.performTouchInput {
                down(0, center - Offset(width * .10f, 0f))
                down(1, center + Offset(width * .10f, 0f))
                for (step in 1..7) {
                    val delta = Offset(width * (.10f + step * .033f), 0f)
                    updatePointerTo(0, center - delta)
                    updatePointerTo(1, center + delta)
                    move(25)
                }
                up(1)
                up(0)
            }
            tap("camera-tools")
            val zoom = has("camera-zoom")
            receipt.put("zoomExposed", zoom).put("torchExposed", has("camera-torch"))
                .put("exposureExposed", has("camera-exposure"))
            if (zoom) {
                val value = ui.onNodeWithTag("camera-zoom").fetchSemanticsNode()
                    .config[SemanticsProperties.ProgressBarRangeInfo]
                receipt.put("zoomAfterSpread", value.current.toDouble())
                if (value.range.endInclusive > 1.01f) assertTrue("Pinch zoom did not change", value.current > 1f)
            }
            val switch = has("camera-switch-lens")
            assertEquals("Menu and direct lens controls disagree", both, switch)
            receipt.put("dualCamera", switch)
            tap("camera-show-grid")
            tap("camera-wide")
            tap("camera-quality")
            if (switch) tap("camera-switch-lens")
            tap("camera-tools-apply")
            ready()
            tap("camera-tools")
            listOf("camera-show-grid", "camera-wide", "camera-quality").forEach {
                ui.onNodeWithTag(it).assertIsOn()
            }
            if (switch) ui.onNodeWithTag("camera-switch-lens").assertIsOn()
            tap("camera-tools-apply")
            ready()
            verifyPreview(window, switch || !rear)
            tap("camera-capture")
            ui.waitUntil(60_000) { saved.size == 1 }
            val wide = runBlocking { requireNotNull(db.photoDao().assetById(saved.single())) }
            val ratio = maxOf(wide.pixelWidth, wide.pixelHeight).toDouble() / minOf(wide.pixelWidth, wide.pixelHeight)
            receipt.put("wideAspect", ratio)
            assertEquals("16:9 saved crop", 16.0 / 9.0, ratio, .04)
            tap("camera-tools")
            if (switch) tap("camera-switch-lens")
            tap("camera-wide")
            tap("camera-quality")
            tap("camera-tools-apply")
            ready()
            verifyPreview(window, !rear)
            tap("camera-capture")
            ui.waitUntil(60_000) { saved.size == 2 }
            val standard = runBlocking { requireNotNull(db.photoDao().assetById(saved.last())) }
            val ratio2 = maxOf(standard.pixelWidth, standard.pixelHeight).toDouble() /
                minOf(standard.pixelWidth, standard.pixelHeight)
            receipt.put("standardAspect", ratio2)
            assertEquals("4:3 saved crop", 4.0 / 3.0, ratio2, .04)
            assertNotEquals(wide.id, standard.id)
            runBlocking { photos.finishSealing().join() }
            receipt.put("wideSaved", verifySaved(root, db, wide, QUICK_PHOTO_ID))
            receipt.put("standardSaved", verifySaved(root, db, standard, QUICK_PHOTO_ID))
            receipt.put("captureCount", saved.size)
        } finally {
            runCatching { ui.runOnIdle { visible.value = false }; ui.waitForIdle() }
            runBlocking { photos.finishSealing().join() }
            db.close()
            app.deleteDatabase(name)
            root.deleteRecursively()
            val out = File(checkNotNull(app.getExternalFilesDir(null)), "competitive-camera")
            check(out.isDirectory || out.mkdirs())
            File(out, "capabilities.json").writeText(receipt.toString(2))
        }
    }

    @Test fun alternatingLensesKeepTheChosenDraftAndFreezeEachStageAtShutter() {
        check(Build.FINGERPRINT.contains("generic") || Build.HARDWARE.contains("ranchu") ||
            Build.HARDWARE.contains("goldfish") || Build.MODEL.contains("sdk", ignoreCase = true)) {
            "QA emulator only"
        }
        assertEquals(PackageManager.PERMISSION_GRANTED, app.checkSelfPermission(Manifest.permission.CAMERA))
        val root = File(app.cacheDir, "qa-stage-${UUID.randomUUID()}").apply { check(mkdirs()) }
        val name = "qa-stage-${UUID.randomUUID()}.db"
        val db = ReportDatabase.open(app, name)
        val photos = PhotoRepository(db, root)
        val auto = AutoLaporRepository(db)
        val saved = CopyOnWriteArrayList<String>()
        val visible = mutableStateOf(true)
        val receipt = JSONObject().put("api", Build.VERSION.SDK_INT)
        lateinit var window: View
        try {
            val target = runBlocking {
                auto.start("service", "Periksa lensa", watermarkConfig =
                    ReportPhotoWatermarkConfigV1(style = PhotoWatermarkStyle.FIELD))
            }
            ui.setContent {
                if (visible.value) {
                    val host = LocalContext.current
                    val hostView = LocalView.current
                    SideEffect { window = hostView.rootView }
                    val fixture = remember(host) {
                        object : ContextWrapper(host) { override fun getFilesDir() = root }
                    }
                    val state = auto.state.collectAsState(initial = null).value
                    val session = state?.active
                    if (state != null && session != null) CompositionLocalProvider(LocalContext provides fixture) {
                        MaterialTheme {
                            QuickPhotoCameraScreen(
                                photos, LocalLifecycleOwner.current, onBack = {}, onOpenGallery = {},
                                onPhotoSaved = { saved += it },
                                sessionReport = session.report, sessionStageId = session.stageId,
                                stampContext = state.cameraStampContext(),
                                sessionBar = { busy, stageChanged ->
                                    AutoLaporBar(auto, state, busy, onReview = {}, onStageChanging = stageChanged)
                                },
                            )
                        }
                    }
                }
            }
            ready()
            val provider = ProcessCameraProvider.getInstance(app).get()
            val rear = provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
            val both = rear && provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
            receipt.put("dualCamera", both).put("draft", target)
            ui.onNodeWithTag("auto-stage-before").assertIsSelected()
            verifyPreview(window, !rear)

            // Both gestures land in a single UI turn, before recomposition can disable the
            // second control. A stale callback must not rebind a lens under a pending JPEG.
            val shutter = checkNotNull(ui.onNodeWithTag("camera-capture").fetchSemanticsNode()
                .config[SemanticsActions.OnClick].action)
            val flip = if (both) checkNotNull(ui.onNodeWithTag("camera-flip").fetchSemanticsNode()
                .config[SemanticsActions.OnClick].action) else null
            ui.runOnUiThread {
                check(shutter())
                flip?.invoke()
            }
            ui.waitUntil(60_000) { saved.size == 1 }
            ready()
            verifyPreview(window, !rear)
            receipt.put("busySwitchGuard", if (both) "blocked" else "single-lens")
            val changeStage = checkNotNull(ui.onNodeWithTag("auto-stage-after").fetchSemanticsNode()
                .config[SemanticsActions.OnClick].action)
            ui.runOnUiThread {
                check(changeStage())
                shutter() // same-frame tap must not capture the still-displayed old stage
            }
            ui.waitUntil(20_000) {
                runCatching { ui.onNodeWithTag("auto-stage-after").assertIsSelected() }.isSuccess
            }
            ready()
            assertEquals("Shutter ran under an unacknowledged stage", 1, saved.size)
            receipt.put("stageSwitchGuard", "blocked")
            if (both) tap("camera-flip")
            ready()
            verifyPreview(window, both || !rear)
            ui.onNodeWithTag("auto-stage-after").assertIsSelected()
            tap("camera-capture")
            ui.waitUntil(60_000) { saved.size == 2 }
            runBlocking { photos.finishSealing().join() }
            val records = runBlocking { saved.map { checkNotNull(db.photoDao().assetById(it)) } }
            assertEquals(listOf("BEFORE", "AFTER"), records.map { it.categoryId })
            assertEquals(listOf(target, target), records.map { it.reportId })
            assertEquals(0, runBlocking { photos.countForReport(QUICK_PHOTO_ID) })
            assertEquals(2, runBlocking { photos.countForReport(target) })
            records.forEach { receipt.put(checkNotNull(it.categoryId), verifySaved(root, db, it, target)) }
        } finally {
            runCatching { ui.runOnIdle { visible.value = false }; ui.waitForIdle() }
            runBlocking { photos.finishSealing().join() }
            db.close()
            app.deleteDatabase(name)
            root.deleteRecursively()
            val out = File(checkNotNull(app.getExternalFilesDir(null)), "competitive-camera")
            check(out.isDirectory || out.mkdirs())
            File(out, "lens-stage.json").writeText(receipt.toString(2))
        }
    }
}
