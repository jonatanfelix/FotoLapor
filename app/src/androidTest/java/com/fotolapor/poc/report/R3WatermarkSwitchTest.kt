package com.fotolapor.poc.report

import android.Manifest
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.os.Build
import android.util.Base64
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.layout.LayoutRect
import com.fotolapor.poc.report.data.*
import com.fotolapor.poc.watermark.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Compare the same split recipe directly, after Field, and after Editorial. A real CameraX
 * capture is signed for each path. No user report or customer file is touched. The baseline
 * diagnostic was compiled independently against R2; these are always enforcing tests. */
@RunWith(AndroidJUnit4::class)
class R3WatermarkSwitchTest {
    @get:Rule val ui = createComposeRule()
    private val ins = InstrumentationRegistry.getInstrumentation()
    private val app = ins.targetContext
    private val args = InstrumentationRegistry.getArguments()
    // Never allow an instrumentation argument to disable final R3 assertions.
    private val baseline = false

    @Test fun blankProfileCamera() = runCamera(false)
    @Test fun fullProfileCamera() = runCamera(true)

    private fun ready(tag: String): SemanticsNodeInteraction {
        ui.waitUntil(45_000L) {
            ui.onAllNodes(hasTestTag(tag) and isEnabled()).fetchSemanticsNodes().size == 1
        }
        return ui.onNodeWithTag(tag)
    }

    private fun tap(tag: String) {
        val node = ready(tag)
        if (runCatching { node.assertIsDisplayed() }.isFailure) node.performScrollTo()
        node.assertIsDisplayed().performClick()
        ui.waitForIdle()
    }

    private fun cameraReady() {
        ui.waitUntil(60_000L) {
            ui.onAllNodesWithTag("camera-preview-streaming").fetchSemanticsNodes().isNotEmpty() &&
                ui.onAllNodes(hasTestTag("camera-capture") and isEnabled()).fetchSemanticsNodes().size == 1 &&
                ui.onAllNodesWithTag("camera-watermark-save").fetchSemanticsNodes().isEmpty()
        }
    }

    private fun identityLogo(): String {
        val logo = Bitmap.createBitmap(48, 32, Bitmap.Config.ARGB_8888)
        return try {
            logo.eraseColor(Color.rgb(217, 75, 32))
            ByteArrayOutputStream().use {
                check(logo.compress(Bitmap.CompressFormat.PNG, 100, it))
                Base64.encodeToString(it.toByteArray(), Base64.NO_WRAP)
            }
        } finally { logo.recycle() }
    }

    private fun saveBitmap(bitmap: Bitmap, target: File?) {
        if (target == null) return
        target.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }

    // Measured from the transparent renderer pass over the actual derivative bounds. This
    // is not substituted for the real saved JPEG; both files and the source are retained.
    private fun normalizedBounds(config: ReportPhotoWatermarkConfigV1, lines: List<String>,
        photo: File, out: File?): Pair<Double, Double> {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(photo.absolutePath, options)
        val w = options.outWidth
        val h = options.outHeight
        assertTrue(w > 0 && h > 0)
        val frame = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        try {
            PhotoWatermarkRenderer.draw(Canvas(frame), LayoutRect(0f, 0f, w.toFloat(), h.toFloat()), lines, config.style)
            saveBitmap(frame, out)
            var x0 = w
            var x1 = -1
            val row = IntArray(w)
            for (y in 0 until h) {
                frame.getPixels(row, 0, w, 0, y, w, 1)
                for (x in 0 until w) if (Color.alpha(row[x]) > 30) {
                    if (x < x0) x0 = x
                    if (x > x1) x1 = x
                }
            }
            assertTrue("Captured watermark has no printed pixels", x1 >= x0)
            return x0.toDouble() / w to (x1 + 1).toDouble() / w
        } finally { frame.recycle() }
    }

    // Independent camera-source replay. Use the actual shutter snapshot rather than the
    // stored derivative or a rescaled screenshot. The only permitted difference from the
    // pre-shutter preview is the source-bound evidence code (and clock at exposure).
    private fun replayCameraSource(source: File, degrees: Int, snapshot: CameraStamp): String {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(source.absolutePath, bounds)
        val edge = maxOf(bounds.outWidth, bounds.outHeight)
        require(edge > 0 && degrees in setOf(0, 90, 180, 270))
        val decode = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inMutable = true
            inSampleSize = 1
            while (edge / inSampleSize > 1600) inSampleSize *= 2
        }
        val sourceBitmap = requireNotNull(BitmapFactory.decodeFile(source.absolutePath, decode))
        val frame = if (degrees == 0) sourceBitmap else {
            val rotate = android.graphics.Matrix().apply { postRotate(degrees.toFloat()) }
            Bitmap.createBitmap(sourceBitmap, 0, 0, sourceBitmap.width, sourceBitmap.height, rotate, true).also {
                if (it !== sourceBitmap) sourceBitmap.recycle()
            }
        }
        try {
            val expectedStyle = snapshot.config.style.withSourceStamp(source.productPdfSha256())
            PhotoWatermarkRenderer.draw(Canvas(frame),
                LayoutRect(0f, 0f, frame.width.toFloat(), frame.height.toFloat()), snapshot.lines, expectedStyle)
            return ByteArrayOutputStream().use { target ->
                check(frame.compress(Bitmap.CompressFormat.JPEG, 88, target))
                java.security.MessageDigest.getInstance("SHA-256").digest(target.toByteArray())
                    .joinToString("") { "%02x".format(Locale.ROOT, it.toInt() and 255) }
            }
        } finally { frame.recycle() }
    }

    private fun runCamera(full: Boolean) {
        check(Build.HARDWARE.contains("ranchu") || Build.HARDWARE.contains("goldfish") ||
            Build.MODEL.contains("sdk", ignoreCase = true)) { "QA AVD only" }
        assertEquals(PackageManager.PERMISSION_GRANTED, app.checkSelfPermission(Manifest.permission.CAMERA))
        val id = UUID.randomUUID().toString()
        val dbName = "qa-switch-$id.db"
        val db = ReportDatabase.open(app, dbName)
        val scratch = File(app.cacheDir, "qa-switch-$id").apply { check(mkdirs()) }
        val scoped = object : ContextWrapper(app) { override fun getFilesDir() = scratch }
        val photos = PhotoRepository(db, scratch)
        val captured = CopyOnWriteArrayList<String>()
        val mounted = mutableStateOf(true)
        val name = if (full) "full" else "blank"
        val dir = if (args.getString("watermarkSamples") == "true")
            File(checkNotNull(app.getExternalFilesDir(null)), "watermark-switch-r3/$name").apply {
                check(isDirectory || mkdirs())
            } else null
        val profile = if (full) CameraStampContext(
            company = "Bengkel Uji 03", operator = "QA", location = "Area uji",
            logoPngBase64 = identityLogo(), job = "Uji perangkat", customer = "Tim QA",
        ) else CameraStampContext()
        val archived = mutableListOf<Pair<File, String>>()
        val spans = mutableListOf<Pair<Double, Double>>()
        fun screenshot(name: String) {
            if (dir == null) return
            ui.waitForIdle()
            val bitmap = requireNotNull(ins.uiAutomation.takeScreenshot())
            try { saveBitmap(bitmap, File(dir, "$name.png")) } finally { bitmap.recycle() }
        }
        fun select(design: StampDesign, step: String) {
            cameraReady()
            tap("camera-watermark-open")
            tap("camera-designer-presets")
            ready("camera-preset-rail").performScrollToIndex(builtInWatermarkDesigns.indexOf(design))
            val key = design.name.lowercase(Locale.ROOT)
            tap("camera-builtin-$key")
            ui.waitUntil(45_000L) {
                ui.onAllNodes(hasTestTag("stamp-scene-ready-$key") and
                    hasAnyAncestor(hasTestTag("camera-design-full")), useUnmergedTree = true)
                    .fetchSemanticsNodes().size == 1
            }
            if (design == StampDesign.SPLIT) {
                screenshot("$step-example")
                tap("camera-preview-user")
                val stampNode = hasTestTag("stamp-scene-ready-$key") and hasAnyAncestor(hasTestTag("camera-design-full"))
                ui.waitUntil(45_000L) {
                    ui.onAllNodes(stampNode, useUnmergedTree = true).fetchSemanticsNodes().size == 1
                }
                val preview = ui.onNode(stampNode, useUnmergedTree = true)
                val previewText = preview.fetchSemanticsNode().config[SemanticsProperties.ContentDescription]
                    .joinToString()
                assertTrue(previewText.startsWith("Data saya"))
                assertEquals(full, "Bengkel Uji 03" in previewText)
                assertFalse("Aruna" in previewText || "Dina" in previewText || "Gedung A" in previewText)
                if (!full) ready("camera-preview-explanation").assertTextContains("tanggal di kiri", substring = true)
                screenshot("$step-user")
                // Switching the presentation must not change the applied recipe.
            }
            tap("camera-design-apply")
            cameraReady()
            val actual = runBlocking { photos.loadPhotoWatermarkSettings(QUICK_PHOTO_ID) }
            assertEquals(builtInWatermarkPreset(design).config, actual.config)
            assertFalse(actual.watermarkGps || actual.allowDeviceGps)
            ready("camera-watermark-overlay").assertIsDisplayed()
            screenshot("$step-live")
        }
        try {
            ui.setContent {
                if (mounted.value) {
                    val host = LocalContext.current
                    val fixture = remember(host) {
                        object : ContextWrapper(host) {
                            override fun getFilesDir() = scratch
                            override fun getApplicationContext(): Context = scoped
                        }
                    }
                    CompositionLocalProvider(LocalContext provides fixture) {
                        MaterialTheme {
                            QuickPhotoCameraScreen(photos, LocalLifecycleOwner.current, onBack = {},
                                onOpenGallery = {}, onPhotoSaved = { captured += it }, stampContext = profile)
                        }
                    }
                }
            }
            fun capture(step: String) {
                select(StampDesign.SPLIT, step)
                val liveNode = ready("camera-watermark-overlay").fetchSemanticsNode()
                val live = liveNode.config[SemanticsProperties.ContentDescription].joinToString()
                val frame = liveNode.boundsInRoot
                assertTrue(live.startsWith("Watermark: "))
                assertEquals(full, "Bengkel Uji 03" in live)
                assertFalse("Aruna" in live || "Dina" in live || "Gedung A" in live)
                val expectedCount = captured.size + 1
                tap("camera-capture")
                ui.waitUntil(60_000L) { captured.size == expectedCount }
                val photoId = captured.last()
                runBlocking { photos.sealEvidence(photoId) }
                val photo = runBlocking { requireNotNull(db.photoDao().assetById(photoId)) }
                val proof = runBlocking { requireNotNull(db.photoDao().evidenceForPhoto(photoId)) }
                assertEquals("SEALED", proof.state)
                assertEquals(QUICK_PHOTO_ID, proof.reportId)
                val source = File(scratch, photo.sourceRelativePath)
                val marked = File(scratch, checkNotNull(proof.derivativeRelativePath))
                assertEquals(photo.sourceSha256, source.productPdfSha256())
                assertEquals(proof.derivativeSha256, marked.productPdfSha256())
                assertNotEquals(proof.sourceSha256, proof.derivativeSha256)
                archived += source to requireNotNull(photo.sourceSha256)
                archived += marked to requireNotNull(proof.derivativeSha256)
                val frozen = ReportPhotoWatermarkConfigJson.decode(proof.watermarkConfigJson)
                assertEquals(StampDesign.SPLIT, frozen.style.design)
                assertEquals(StampCenter.BOTTOM, frozen.style.center)
                assertEquals(2, frozen.style.catalogRevision)
                assertEquals(full, frozen.style.splitCompany)
                assertEquals(profile.logoPngBase64, frozen.style.logoPngBase64)
                assertFalse(frozen.style.useProfileLogo)
                assertFalse(frozen.style.evidenceCode.isNullOrBlank())
                val verification = runBlocking { requireNotNull(photos.verifyEvidence(photoId)).status }
                assertTrue(verification == PhotoEvidenceSeal.Status.INTACT_UNKNOWN_SIGNER ||
                    verification == PhotoEvidenceSeal.Status.INTACT_TRUSTED)
                val jsonLines = JSONArray(proof.watermarkLinesJson)
                val lines = List(jsonLines.length()) { jsonLines.getString(it) }
                assertEquals(full, "Bengkel Uji 03" in lines)
                assertTrue(lines.none { "Aruna" in it || "Dina" in it || "Gedung A" in it })
                val atShutter = cameraStampAt(requireNotNull(proof.captureTimeUtcEpochMs),
                    ReportPhotoWatermarkSettings(builtInWatermarkPreset(StampDesign.SPLIT).config,
                        false, false, false), null, false, context = profile)
                assertEquals(atShutter.lines, lines)
                assertEquals(atShutter.config.copy(
                    style = atShutter.config.style.withSourceStamp(photo.sourceSha256)), frozen)
                val previewSha = replayCameraSource(source, photo.orientationDegrees, atShutter)
                assertEquals("Actual camera JPEG differs from its exposure rendering", previewSha, proof.derivativeSha256)
                val span = normalizedBounds(frozen, lines, marked, dir?.resolve("$step-layer.png"))
                spans += span
                val receipt = JSONObject().put("api", Build.VERSION.SDK_INT).put("step", step)
                    .put("profile", name).put("baselineDiagnostic", baseline)
                    .put("config", JSONObject(proof.watermarkConfigJson)).put("lines", jsonLines)
                    .put("sourceSha256", photo.sourceSha256).put("derivativeSha256", proof.derivativeSha256)
                    .put("orientationDegrees", photo.orientationDegrees).put("state", proof.state)
                    .put("verification", verification.name).put("live", live)
                    .put("exposureReplaySha256", previewSha)
                    .put("liveBoundsInRoot", JSONArray().put(frame.left.toDouble()).put(frame.top.toDouble())
                        .put(frame.right.toDouble()).put(frame.bottom.toDouble()))
                    .put("leftRatio", span.first).put("rightRatio", span.second)
                if (dir != null) {
                    source.copyTo(File(dir, "$step-source.jpg"), overwrite = true)
                    marked.copyTo(File(dir, "$step-signed.jpg"), overwrite = true)
                    File(dir, "$step.json").writeText(receipt.toString(2))
                }
                android.util.Log.i("R3Watermark", "$name $step span=$span baselineDiagnostic=$baseline")
            }
            capture("01-direct")
            select(StampDesign.FIELD, "02-field")
            capture("03-field-split")
            select(StampDesign.EDITORIAL, "04-editorial")
            capture("05-editorial-split")
            archived.forEach { (f, digest) -> assertEquals("Historical image changed", digest, f.productPdfSha256()) }
            spans.forEach {
                assertTrue("Dua sisi collapsed to $it for $name", it.first < .16 && it.second > .84)
            }
        } finally {
            ui.runOnIdle { mounted.value = false }
            ui.waitForIdle()
            runBlocking { photos.finishSealing().join() }
            db.close()
            app.deleteDatabase(dbName)
            scratch.deleteRecursively()
        }
    }
}
