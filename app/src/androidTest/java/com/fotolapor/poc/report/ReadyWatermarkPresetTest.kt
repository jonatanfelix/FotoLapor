package com.fotolapor.poc.report

import android.content.Context
import android.content.ContextWrapper
import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.util.Base64
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.report.data.*
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigJson
import com.fotolapor.poc.watermark.PhotoWatermarkStyle
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import com.fotolapor.poc.watermark.StampDesign
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Actual designer and preset store. Only the host's filesDir is redirected to a fresh test directory. */
@RunWith(AndroidJUnit4::class)
class ReadyWatermarkPresetTest {
    @get:Rule val ui = createComposeRule()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext
    private val scratch = File(app.cacheDir, "qa-presets-" + UUID.randomUUID()).apply { check(mkdirs()) }
    private val scoped = object : ContextWrapper(app) { override fun getFilesDir() = scratch }
    private val store = WatermarkPresetStore(scoped)
    private var saved: ReportPhotoWatermarkSettings? = null

    @After fun dispose() {
        scratch.deleteRecursively()
    }

    private fun open(config: ReportPhotoWatermarkConfigV1, identity: CameraStampContext, dark: Boolean = false) {
        assertTrue(store.list().isEmpty())
        val initial = ReportPhotoWatermarkSettings(config, false, false, false)
        val fixture = app.assets.open("watermark_scenes/day_tall.jpg").use { BitmapFactory.decodeStream(it) }
        ui.setContent {
            val host = LocalContext.current
            val copy = remember(host) {
                object : ContextWrapper(host) { override fun getApplicationContext(): Context = scoped }
            }
            CompositionLocalProvider(LocalContext provides copy) {
                MaterialTheme(colorScheme = if (dark) darkColorScheme() else lightColorScheme()) {
                    ProfessionalWatermarkSheet(
                        initial, identity, null, stampExampleTime(), false, false, false,
                        onGps = { fail("A preset must not change GPS consent") }, previewPhoto = fixture,
                        saving = false, error = null, onDismiss = { fail("Unexpected dismissal") },
                        onSave = { saved = it },
                    )
                }
            }
        }
        tap("camera-designer-presets")
        ready("camera-presets-built-in").assertTextEquals("Preset bawaan")
        ui.onNodeWithText("Preset saya").assertExists()
        ready("camera-presets-all").assertTextEquals("Lihat semua (16)")
    }

    private fun ready(tag: String): SemanticsNodeInteraction {
        ui.waitUntil(20_000L) {
            ui.onAllNodes(hasTestTag(tag) and isEnabled()).fetchSemanticsNodes().size == 1
        }
        return ui.onNodeWithTag(tag)
    }

    private fun visible(tag: String): SemanticsNodeInteraction {
        val node = ready(tag)
        if (runCatching { node.assertIsDisplayed() }.isFailure) node.performScrollTo()
        return node.assertIsDisplayed()
    }

    private fun tap(tag: String) {
        visible(tag).performClick()
        ui.waitForIdle()
    }

    private fun screenshot(name: String) {
        if (InstrumentationRegistry.getArguments().getString("watermarkSamples") != "true") return
        check(Build.HARDWARE.contains("ranchu") || Build.HARDWARE.contains("goldfish") ||
            Build.MODEL.contains("sdk", ignoreCase = true))
        val dir = File(checkNotNull(app.getExternalFilesDir(null)), "watermark-ui")
        check(dir.isDirectory || dir.mkdirs())
        ui.waitForIdle()
        val bitmap = if (name == "02-direct" || name == "04-clock") {
            ui.onNode(hasTestTag("stamp-scene-ready-" + if (name == "04-clock") "clock" else "company") and
                hasAnyAncestor(hasTestTag("camera-design-full")), useUnmergedTree = true).renderedWatermarkScene()
        } else requireNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            File(dir, "preset-$name.png").outputStream().use {
                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally { bitmap.recycle() }
    }

    private fun fullPreviewReady(id: String) {
        ui.waitUntil(30_000L) {
            ui.onAllNodes(
                hasTestTag("stamp-scene-ready-$id") and hasAnyAncestor(hasTestTag("camera-design-full")),
                useUnmergedTree = true,
            ).fetchSemanticsNodes().size == 1
        }
    }

    @Test fun freshCatalogHas16PreviewsAndCanBeUsedWithoutSavingACustomPreset() {
        val initial = ReportPhotoWatermarkConfigV1(
            includeNote = true, customNote = "Old job",
            style = PhotoWatermarkStyle.FIELD.copy(showEvidenceStamp = false),
        )
        open(initial, CameraStampContext())
        val rail = ready("camera-preset-rail")
        builtInWatermarkDesigns.forEachIndexed { index, design ->
            val id = design.name.lowercase(Locale.ROOT)
            rail.performScrollToIndex(index)
            ready("camera-builtin-$id").assertHasClickAction()
            ui.waitUntil(20_000L) {
                ui.onAllNodesWithTag("stamp-scene-ready-$id", useUnmergedTree = true)
                    .fetchSemanticsNodes().isNotEmpty()
            }
            if (index == 0) screenshot("01-fresh")
        }
        assertNull(saved)
        assertTrue(store.list().isEmpty())
        tap("camera-presets-all")
        tap("camera-design-scene-night_wide")
        val gallery = ready("camera-design-gallery")
        gallery.performScrollToIndex(builtInWatermarkDesigns.indexOf(StampDesign.COMPANY))
        tap("camera-design-company")
        ready("camera-design-full").assertIsDisplayed()
        ready("camera-design-apply").assertTextEquals("Gunakan preset")
        fullPreviewReady("company")
        screenshot("02-direct")
        tap("camera-design-apply")
        val next = requireNotNull(saved)
        assertEquals(builtInWatermarkPreset(StampDesign.COMPANY, false).config, next.config)
        assertFalse(next.watermarkGps || next.allowDeviceGps)
        assertTrue(store.list().isEmpty())
        val actual = cameraStampAt(stampExampleTime(), next, null, false)
        assertNull(actual.config.style.logoPngBase64)
        assertNull(actual.config.style.evidenceCode)
        assertTrue(actual.lines.none { "Old job" in it || "Aruna" in it || "Dina" in it })
    }

    /** Private QA AVD only. Use the real quick-camera entry, persisted settings and signed derivative.
     * A new database and files directory keep all report and profile fixtures isolated. */
    @Test fun directPresetSurvivesCameraReopenAndSealsRealCapture() {
        check(Build.HARDWARE.contains("ranchu") || Build.HARDWARE.contains("goldfish") ||
            Build.MODEL.contains("sdk", ignoreCase = true)) { "QA emulator only" }
        assertEquals(PackageManager.PERMISSION_GRANTED, app.checkSelfPermission(Manifest.permission.CAMERA))
        val name = "qa-preset-${UUID.randomUUID()}.db"
        val db = ReportDatabase.open(app, name)
        val photos = PhotoRepository(db, scratch)
        val captured = CopyOnWriteArrayList<String>()
        val mounted = mutableStateOf(true)
        fun cameraReady() {
            ui.waitUntil(60_000L) {
                ui.onAllNodesWithTag("camera-preview-streaming").fetchSemanticsNodes().isNotEmpty() &&
                    ui.onAllNodes(hasTestTag("camera-capture") and isEnabled()).fetchSemanticsNodes().size == 1 &&
                    ui.onAllNodesWithTag("camera-watermark-save").fetchSemanticsNodes().isEmpty()
            }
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
                            QuickPhotoCameraScreen(
                                photos, LocalLifecycleOwner.current, onBack = {}, onOpenGallery = {},
                                onPhotoSaved = { captured += it },
                            )
                        }
                    }
                }
            }
            cameraReady()
            val before = runBlocking { photos.loadPhotoWatermarkSettings(QUICK_PHOTO_ID) }
            assertTrue(before.config.style.showEvidenceStamp)
            val preset = builtInWatermarkPreset(StampDesign.CLOCK)
            assertNotEquals(preset.config, before.config)
            tap("camera-watermark-open")
            tap("camera-designer-presets")
            ready("camera-preset-rail").performScrollToIndex(builtInWatermarkDesigns.indexOf(StampDesign.CLOCK))
            tap("camera-builtin-clock")
            fullPreviewReady("clock")
            screenshot("04-clock")
            tap("camera-design-apply")
            cameraReady()
            val persisted = runBlocking { photos.loadPhotoWatermarkSettings(QUICK_PHOTO_ID) }
            assertEquals(before.copy(config = preset.config), persisted)
            assertTrue(store.list().isEmpty())
            ui.runOnIdle { mounted.value = false }
            ui.waitForIdle()
            ui.runOnIdle { mounted.value = true }
            cameraReady()
            ready("camera-watermark-overlay").assertIsDisplayed()
            screenshot("05-live")
            tap("camera-capture")
            ui.waitUntil(60_000L) { captured.size == 1 }
            runBlocking { photos.finishSealing().join() }
            val photo = runBlocking { requireNotNull(db.photoDao().assetById(captured.single())) }
            val proof = runBlocking { requireNotNull(db.photoDao().evidenceForPhoto(photo.id)) }
            assertEquals("SEALED", proof.state)
            assertEquals(QUICK_PHOTO_ID, proof.reportId)
            assertEquals(photo.sourceSha256, proof.sourceSha256)
            val source = File(scratch, photo.sourceRelativePath)
            val marked = File(scratch, checkNotNull(proof.derivativeRelativePath))
            assertEquals(photo.sourceSha256, source.productPdfSha256())
            assertEquals(proof.derivativeSha256, marked.productPdfSha256())
            assertNotEquals(proof.sourceSha256, proof.derivativeSha256)
            val actual = ReportPhotoWatermarkConfigJson.decode(proof.watermarkConfigJson)
            assertFalse(actual.style.evidenceCode.isNullOrBlank())
            assertEquals(preset.config, actual.copy(style = actual.style.copy(evidenceCode = null)))
            assertFalse(proof.watermarkLinesJson.contains("Aruna") || proof.watermarkLinesJson.contains("Dina"))
            if (InstrumentationRegistry.getArguments().getString("watermarkSamples") == "true") {
                val dir = File(checkNotNull(app.getExternalFilesDir(null)), "watermark-ui")
                check(dir.isDirectory || dir.mkdirs())
                val receipt = JSONObject().put("api", Build.VERSION.SDK_INT).put("preset", preset.id)
                    .put("stored", JSONObject(ReportPhotoWatermarkConfigJson.encode(persisted.config)))
                    .put("frozen", JSONObject(proof.watermarkConfigJson))
                    .put("lines", proof.watermarkLinesJson).put("state", proof.state)
                    .put("sourceSha256", photo.sourceSha256).put("derivativeSha256", proof.derivativeSha256)
                marked.copyTo(File(dir, "preset-06-capture.jpg"), overwrite = true)
                File(dir, "preset-06-capture.json").writeText(receipt.toString(2))
            }
        } finally {
            ui.runOnIdle { mounted.value = false }
            ui.waitForIdle()
            runBlocking { photos.finishSealing().join() }
            db.close()
            app.deleteDatabase(name)
        }
    }

    @Test fun customizeWithOwnProfileLogoLeavesBuiltInAndEvidenceChoiceUntouched() {
        val logo = Bitmap.createBitmap(60, 24, Bitmap.Config.ARGB_8888)
        val png = try {
            logo.eraseColor(0xffc74400.toInt())
            ByteArrayOutputStream().use {
                check(logo.compress(Bitmap.CompressFormat.PNG, 100, it))
                Base64.encodeToString(it.toByteArray(), Base64.NO_WRAP)
            }
        } finally { logo.recycle() }
        val profile = CameraStampContext(logoPngBase64 = png)
        val original = builtInWatermarkPreset(StampDesign.MINIMAL)
        open(ReportPhotoWatermarkConfigV1(), profile, dark = true)
        tap("camera-builtin-minimal")
        tap("camera-preset-customize")
        assertNull(saved)
        ready("camera-evidence-stamp").assertIsOn()
        tap("camera-designer-logo")
        ready("camera-profile-logo").assertIsOff()
        tap("camera-profile-logo")
        ready("camera-profile-logo").assertIsOn()
        tap("camera-designer-presets")
        val field = visible("camera-preset-name")
        field.performClick()
        field.performTextReplacement("Panel B")
        field.performImeAction()
        tap("camera-preset-new")
        ui.waitUntil(20_000L) { store.list().size == 1 }
        val personal = WatermarkPresetStore(scoped).list().single()
        assertEquals("Panel B", personal.name)
        assertNotEquals(original.id, personal.id)
        assertTrue(personal.config.style.useProfileLogo)
        assertNull(personal.config.style.logoPngBase64)
        visible("camera-preset-" + personal.id).assertIsSelected()
        screenshot("03-personal")
        tap("camera-watermark-save")
        val actual = cameraStampAt(stampExampleTime(), requireNotNull(saved), null, false, context = profile)
        assertEquals(png, actual.config.style.logoPngBase64)
        assertEquals(original, builtInWatermarkPreset(StampDesign.MINIMAL))
        assertFalse(original.config.style.useProfileLogo)
        assertTrue(original.config.style.showEvidenceStamp)
        // Reapplying a built-in after editing a personal copy must not edit or delete that copy.
        tap("camera-builtin-minimal")
        tap("camera-design-apply")
        assertEquals(original.config, requireNotNull(saved).config)
        assertEquals(listOf(personal), store.list())
    }
}
