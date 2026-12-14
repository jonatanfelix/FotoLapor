package com.fotolapor.poc.report

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.net.ConnectivityManager
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.layout.renderedBounds
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.PhotoPlacementJson
import com.fotolapor.poc.report.data.QUICK_PHOTO_ID
import com.fotolapor.poc.report.data.productPdfSha256
import com.fotolapor.poc.watermark.PhotoWatermarkCorner
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * ADB host phases on an explicitly named synthetic, offline AVD. No test CameraX backend,
 * no fake chooser, no network, no customer originals. The benchmark uses Compose actions
 * (one text replacement, not typing each character) and never claims human timing.
 */
@RunWith(AndroidJUnit4::class)
class MinimalBetaJourneyTest {
    private val ui = createAndroidComposeRule<ReportHomeActivity>()
    private val optIn = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                betaRun("capture", "journey", "benchmark")
                base.evaluate()
            }
        }
    }
    @get:Rule val rule: TestRule = RuleChain.outerRule(optIn).around(ui)
    private val automation get() = InstrumentationRegistry.getInstrumentation().uiAutomation
    private val events = JSONArray()
    private var started = 0L

    @Test fun offlineCaptureToVerifiedShare() {
        val phase = requireNotNull(InstrumentationRegistry.getArguments().getString("betaPhase"))
        BetaFixture(betaRun("capture", "journey", "benchmark")).use { f ->
            try {
                runBlocking {
                    val receipt = f.receipt()
                    verifyOffline(f, receipt)
                    when (phase) {
                        "capture" -> captureTwice(f, receipt)
                        "journey" -> {
                            val captured = f.read("capture")
                            assertNotEquals(captured.getInt("pid"), receipt.getInt("pid"))
                            assertEquals(captured.getString("apkSha256"), receipt.getString("apkSha256"))
                            val gallery = f.photos.galleryPhotos().associateBy { it.id }
                            val previous = listOf("first", "second").map { name ->
                                val old = captured.getJSONObject(name)
                                val item = gallery.getValue(old.getString("photoId"))
                                assertEquals(old.toString(), cameraProof(f, item, name).toString())
                                item
                            }
                            runReport(f, phase, previous, receipt)
                        }
                        "benchmark" -> runReport(f, phase, importTen(f), receipt)
                    }
                    verifyOffline(f, receipt)
                    f.store(phase, receipt)
                }
            } catch (failure: Throwable) {
                runCatching { f.screenshot(phase + "-failure") }
                File(f.root, phase + "-actions.json").writeText(events.toString(2))
                throw failure
            }
        }
    }

    private fun verifyOffline(f: BetaFixture, receipt: JSONObject) {
        val app = f.context
        assertEquals(1, Settings.Global.getInt(app.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0))
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        assertNull("Unexpected active network", cm.activeNetwork)
        assertEquals(PackageManager.PERMISSION_GRANTED, app.checkSelfPermission(Manifest.permission.CAMERA))
        for (permission in listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) {
            assertEquals("Location must not be granted", PackageManager.PERMISSION_DENIED, app.checkSelfPermission(permission))
        }
        receipt.put("offline", true).put("locationPermission", false)
    }

    private suspend fun captureTwice(f: BetaFixture, receipt: JSONObject) {
        awaitTag("camera-preview-streaming", visible = false)
        awaitTag("camera-capture")
        f.screenshot("capture-camera")
        receipt.put("existingProjects", f.reports.allProjects().size)
            .put("existingReports", f.reports.allReports().size)
            .put("existingPhotos", f.photos.galleryPhotos().size)
        var previous = f.photos.galleryPhotos().map { it.id }.toSet()
        suspend fun capture(label: String, note: String, corner: PhotoWatermarkCorner): PhotoEntity {
            tap("camera-watermark-open")
            awaitTag("camera-watermark-sample", visible = false)
            val field = ui.onNodeWithTag("camera-watermark-note")
            field.performScrollTo().performTextReplacement(note)
            field.performImeAction()
            val cornerTag = "camera-watermark-corner-" + corner.name.lowercase(java.util.Locale.ROOT)
            ui.onNodeWithTag(cornerTag).performScrollTo().performClick()
            for (tag in listOf("camera-watermark-date", "camera-watermark-time")) {
                val setting = ui.onNodeWithTag(tag).performScrollTo()
                if (setting.fetchSemanticsNode().config[SemanticsProperties.ToggleableState] == ToggleableState.Off) {
                    setting.performClick()
                }
                setting.assertIsOn()
            }
            ui.onNodeWithTag("camera-watermark-save").performScrollTo().performClick()
            ui.waitUntil(30_000L) {
                runCatching {
                    ui.onNodeWithTag("camera-watermark-save").assertDoesNotExist()
                    val description = ui.onNodeWithTag("camera-watermark-overlay")
                        .fetchSemanticsNode().config[SemanticsProperties.ContentDescription]
                    description.any { note in it }
                }.getOrDefault(false)
            }
            val cfg = f.photos.loadPhotoWatermarkSettings(QUICK_PHOTO_ID).config
            assertEquals(note, cfg.customNote)
            assertEquals(corner, cfg.style.corner)
            assertTrue(cfg.enabled && cfg.includeTime && cfg.includeDate && cfg.includeNote)
            val count = f.photos.countForReport(QUICK_PHOTO_ID)
            ui.onNodeWithTag("camera-photo-count").assertTextEquals("Foto: $count")
            awaitTag("camera-capture")
            ui.waitForIdle()
            f.screenshot(label + "-live")
            ui.onNodeWithTag("camera-capture").assertIsEnabled().performTouchInput { click(center) }
            // CameraX saves on an IO thread, then resumes a remembered Compose scope. A
            // wall-clock-only DB loop does not pump that scope under Compose Test v2.
            ui.waitUntil(60_000L) {
                runCatching {
                    ui.onNodeWithTag("camera-photo-count").assertTextEquals("Foto: ${count + 1}")
                }.isSuccess
            }
            val item = f.photos.galleryPhotos().single { it.id !in previous }
            f.awaitSeal(item.id)
            val proof = cameraProof(f, item, label)
            assertTrue(note in proof.getString("lines"))
            assertTrue(note in proof.getString("config"))
            receipt.put(label, proof)
            previous += item.id
            return item
        }
        val old = capture("first", "PANEL A", PhotoWatermarkCorner.TOP_RIGHT)
        val next = capture("second", "PANEL B", PhotoWatermarkCorner.BOTTOM_LEFT)
        assertNotEquals(old.id, next.id)
        assertEquals(receipt.getJSONObject("first").toString(), cameraProof(f, old, "historical").toString())
        tap("camera-review-photos")
        awaitTag("beta-grid")
        f.screenshot("capture-gallery")
    }

    private suspend fun cameraProof(f: BetaFixture, p: PhotoEntity, name: String): JSONObject {
        val e = requireNotNull(f.photos.evidenceForPhoto(p.id))
        assertEquals(QUICK_PHOTO_ID, e.reportId)
        assertEquals("CAMERA", e.origin)
        assertEquals("SEALED", e.state)
        assertNull(e.locationLatitude)
        assertNull(e.locationLongitude)
        assertEquals(e.captureTimeUtcEpochMs, p.captureTimeUtcEpochMs)
        val verified = f.proof(p)
        val marked = File(f.context.filesDir, requireNotNull(e.derivativeRelativePath))
        assertNotEquals(e.sourceSha256, e.derivativeSha256)
        assertEquals(e.derivativeSha256, marked.productPdfSha256())
        val target = File(f.root, name + "-marked.jpg")
        if (!target.exists()) marked.copyTo(target)
        assertEquals(e.derivativeSha256, target.productPdfSha256())
        return verified
    }

    /**
     * Preload via real ContentResolver streams (a test-only external provider, not a
     * simulated camera). This proves import and provenance; Android picker UI is separate.
     */
    private suspend fun importTen(f: BetaFixture): List<PhotoEntity> {
        val resolver = f.context.contentResolver
        val imported = (0 until 10).map { index ->
            val uri = Uri.parse("content://com.fotolapor.poc.test.report-deletion-saf/" + f.run + "-" + index + ".jpg")
            val fixture = Bitmap.createBitmap(720, 500, Bitmap.Config.ARGB_8888)
            try {
                val canvas = Canvas(fixture)
                canvas.drawColor(panel(index))
                val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 46f }
                canvas.drawText("PANEL " + (index + 1), 32f, 100f, pen)
                pen.textSize = 22f
                canvas.drawText("QA " + f.run.take(8), 32f, 145f, pen)
                requireNotNull(resolver.openOutputStream(uri)).use {
                    check(fixture.compress(Bitmap.CompressFormat.JPEG, 95, it))
                }
            } finally { fixture.recycle() }
            val result = f.photos.importPickedPhoto(QUICK_PHOTO_ID, uri, resolver)
            assertEquals("PICKER_IMPORT", result.photo.sourceKind)
            f.awaitSeal(result.photo.id)
            assertEquals("IMPORT", f.photos.evidenceForPhoto(result.photo.id)?.origin)
            result.photo
        }
        assertEquals(10, imported.map { it.sourceSha256 }.distinct().size)
        val gallery = f.photos.galleryPhotos().associateBy { it.id }
        return imported.map { gallery.getValue(it.id) }
    }

    private fun panel(i: Int) = Color.rgb(35 + (i % 4) * 53, 80 + (i / 4) * 55, 124)

    private suspend fun runReport(f: BetaFixture, phase: String, selected: List<PhotoEntity>, receipt: JSONObject) {
        val benchmark = phase == "benchmark"
        val first = selected.first().id
        val second = selected[1].id
        val reportTitle = if (benchmark) "Uji 10 panel" else "Pemeriksaan panel"
        val before = f.reports.allReports().map { it.id }.toSet()
        tap("beta-tab-photos")
        awaitTag("beta-grid")
        // Bring the first card into view before starting the selection timer.
        scroll("beta-grid", first, "beta-photo-" + first, count = false, align = true)
        if (!benchmark) {
            tap("beta-photo-" + first)
            checkPhotoShare(f, selected.first())
            awaitTag("beta-gallery")
            if (runCatching { ui.onNodeWithTag("beta-clear").assertIsDisplayed() }.isSuccess) tap("beta-clear")
        }
        f.screenshot(phase + "-available")
        started = SystemClock.elapsedRealtime()
        for (photo in selected) {
            val tag = "beta-photo-" + photo.id
            scroll("beta-grid", photo.id, tag)
            tap(tag)
            // The first selection adds a toolbar. On short screens LazyGrid
            // may evict a partly visible last row; restore by stable ID, not
            // a second tap. Any extra scroll remains in the timing and log.
            scroll("beta-grid", photo.id, tag)
            ui.onNodeWithTag(tag).assertIsOn()
        }
        tap("beta-create-report")
        continuePastReportGuideIfShown(ui) { tap("report-guide-skip") }
        // Follow-last may currently point at a multi-stage job. Choose the
        // unambiguous single-stage job explicitly before this generic share journey.
        awaitTag("auto-pick-preset", visible = false)
        ui.onNodeWithTag("auto-pick-preset").performScrollTo()
        tap("auto-pick-preset")
        awaitTag("work-catalog")
        ui.onNodeWithTag("work-catalog").performScrollToKey("general")
        awaitTag("work-quick-general", visible = false)
        ui.onNodeWithTag("work-quick-general").performScrollTo()
        tap("work-quick-general")
        awaitTag("auto-design", visible = false)
        ui.onNodeWithTag("auto-design").performScrollTo()
        tap("auto-design")
        tap("gallery-family-GENERAL")
        ui.onNodeWithTag("design-list").performScrollToKey("doc.classic")
        tap("design-card-doc.classic")
        awaitTag("design-preview-page", timeout = 30_000L)
        tap("design-use")
        awaitTag("auto-title", visible = false)
        ui.onNodeWithTag("auto-title").performScrollTo()
        edit("auto-title", reportTitle)
        val captions = mapOf(first to "Titik awal", second to "Titik akhir")
        for ((id, caption) in captions) {
            val tag = "beta-caption-" + id
            scroll("beta-editor-list", id, tag)
            edit(tag, caption)
        }
        val order = selected.map { it.id }.toMutableList()
        if (!benchmark) {
            tap("beta-move-up-" + second)
            order.reverse()
            f.screenshot("journey-edited")
        }
        tap("beta-preview")
        awaitTag("report-preview-screen", timeout = 60_000L)
        awaitTag("preview-primary-action", timeout = 60_000L)
        if (!benchmark) f.screenshot("journey-preview")
        val report = f.reports.allReports().single { it.id !in before && it.title == reportTitle }
        val reportId = report.id
        ProductShareAudit().use { audit ->
            ui.waitUntil(30_000L) {
                runCatching { ui.onNodeWithTag("preview-primary-action").assertIsEnabled() }.isSuccess
            }
            val generationStart = SystemClock.elapsedRealtime()
            tap("preview-primary-action")
            val store = ProductPdfExportJobStore(File(f.context.filesDir, "product-pdf-jobs"))
            val manager = WorkManager.getInstance(f.context)
            ui.waitUntil(90_000L) { store.loadPointer(reportId) != null }
            val pointer = requireNotNull(store.loadPointer(reportId))
            val tag = ProductPdfExportCoordinator.attemptTag(pointer.attemptId)
            withTimeout(90_000L) {
                var work = manager.getWorkInfosByTag(tag).get().singleOrNull()
                while (work == null || !work.state.isFinished) {
                    delay(60)
                    work = manager.getWorkInfosByTag(tag).get().singleOrNull()
                }
                assertEquals(work.outputData.toString(), WorkInfo.State.SUCCEEDED, work.state)
            }
            val generationDone = SystemClock.elapsedRealtime()
            val chooserPackage = awaitChooser(audit, "Bagikan PDF")
            val end = SystemClock.elapsedRealtime()
            f.screenshot(phase + "-chooser")
            val copied = audit.copyPdf(audit.choosers.single(), File(f.root, phase + ".pdf"))
            val live = f.photos.currentProductPdf(f.context, reportId, pointer.attemptId)
            assertEquals(live.sha256, copied.productPdfSha256())
            assertEquals(reportTitle, live.snapshot.report.title)
            val selectedDesign = requireNotNull(
                com.fotolapor.poc.report.data.AutoLaporSnapshot.decode(live.snapshot.report.autoLaporJson),
            )
            assertEquals("doc.classic", selectedDesign.designId)
            assertEquals(order, live.snapshot.orderedPhotoSources.map { it.id })
            assertEquals(order.map { captions[it].orEmpty() }, live.snapshot.orderedPhotoSources.map { it.caption.orEmpty() })
            val rows = f.photos.photosForReport(reportId)
            assertEquals(order.map { it to captions[it].orEmpty() }, rows.map { it.id to it.caption.orEmpty() })
            receipt.put("report", reportId).put("title", reportTitle)
                .put("photoIds", JSONArray(order)).put("captions", JSONArray(order.map { captions[it].orEmpty() }))
                .put("snapshotSha256", pointer.snapshotSha256).put("pdfSha256", live.sha256)
                .put("interactions", events.length()).put("events", events).put("elapsedMs", end - started)
                .put("tapToWorkerSuccessMs", generationDone - generationStart)
                .put("tapToVisibleChooserMs", end - generationStart).put("chooserPackage", chooserPackage)
                .put("observedAttempt", f.run).put("importProvider", if (benchmark) "local test content provider" else "CameraX")
            verifyPages(f, phase, rows, copied, receipt)
            dismissChooser("report-preview-screen")
        }
    }

    private suspend fun verifyPages(
        f: BetaFixture, phase: String, rows: List<PhotoEntity>, copied: File, receipt: JSONObject,
    ) {
        val reportId = receipt.getString("report")
        val preview = ReportPreviewCompiler.compile(
            report = requireNotNull(f.reports.report(reportId)),
            orderedPhotos = rows,
            photoWatermarkConfig = f.photos.loadPhotoWatermarkSettings(reportId).config,
            photoPlacements = rows.associate { it.id to PhotoPlacementJson.decode(it.layoutPlacementJson) },
            evidenceStates = f.photos.evidenceStatesForReport(reportId),
            frozenWatermarkLines = f.photos.frozenWatermarkLinesForReport(reportId),
            preStampedPhotoIds = f.photos.preStampedPhotoIdsForReport(reportId),
        )
        val pages = requireNotNull(preview.plan).pages
        val seen = mutableListOf<String>()
        val samples = JSONArray()
        PdfRenderer(ParcelFileDescriptor.open(copied, ParcelFileDescriptor.MODE_READ_ONLY)).use { renderer ->
            assertEquals(pages.size, renderer.pageCount)
            for ((i, layout) in pages.withIndex()) {
                renderer.openPage(i).use { page ->
                    val image = Bitmap.createBitmap(page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888)
                    try {
                        image.eraseColor(Color.WHITE)
                        page.render(image, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        File(f.root, phase + "-page-" + i + ".png").outputStream().use {
                            check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
                        }
                        for (item in layout.elements.filterIsInstance<LayoutElement.Photo>()) {
                            val box = item.renderedBounds()
                            val x = (box.left + box.right).roundToInt()
                            val y = (box.top + box.bottom).roundToInt()
                            val pixel = image.getPixel(x, y)
                            val entry = JSONObject().put("id", item.photo.id).put("page", i + 1)
                                .put("x2", x).put("y2", y).put("pixel", pixel)
                            if (phase == "benchmark") {
                                val expected = panel(seen.size)
                                val difference = maxOf(
                                    abs(Color.red(pixel) - Color.red(expected)),
                                    abs(Color.green(pixel) - Color.green(expected)),
                                    abs(Color.blue(pixel) - Color.blue(expected)),
                                )
                                entry.put("delta", difference)
                                assertTrue("Image missing or out of order: " + item.photo.id, difference <= 22)
                            }
                            seen += item.photo.id
                            samples.put(entry)
                        }
                    } finally { image.recycle() }
                }
            }
        }
        assertEquals(rows.map { it.id }, seen)
        receipt.put("imageSamples", samples).put("pages", pages.size)
    }

    @Suppress("DEPRECATION")
    private suspend fun checkPhotoShare(f: BetaFixture, photo: PhotoEntity) {
        ProductShareAudit().use { audit ->
            tap("beta-share-photo")
            awaitChooser(audit, "Bagikan foto")
            f.screenshot("journey-photo-chooser")
            val send = requireNotNull(audit.choosers.single().getParcelableExtra<Intent>(Intent.EXTRA_INTENT))
            assertEquals(Intent.ACTION_SEND, send.action)
            assertEquals("image/jpeg", send.type)
            assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
            assertEquals(0, send.flags and Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
            val stream = requireNotNull(send.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
            assertEquals("content", stream.scheme)
            assertEquals(f.context.packageName + ".product-pdf-share", stream.authority)
            assertEquals(stream, send.clipData?.getItemAt(0)?.uri)
            val copy = File(f.root, "journey-photo.jpg")
            requireNotNull(f.context.contentResolver.openInputStream(stream)).use { input ->
                copy.outputStream().use { input.copyTo(it) }
            }
            assertEquals(requireNotNull(f.photos.evidenceForPhoto(photo.id)).derivativeSha256, copy.productPdfSha256())
            dismissChooser("beta-gallery")
        }
    }

    // A callback alone does not establish that the platform chooser became visible.
    private suspend fun awaitChooser(audit: ProductShareAudit, fallbackTitle: String): String {
        ui.waitUntil(40_000L) { audit.choosers.isNotEmpty() }
        val chooser = audit.choosers.single()
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val title = chooser.getCharSequenceExtra(Intent.EXTRA_TITLE)?.toString() ?: fallbackTitle
        val deadline = SystemClock.elapsedRealtime() + 20_000L
        var last = ""
        while (SystemClock.elapsedRealtime() < deadline) {
            val root = automation.rootInActiveWindow
            val owner = root?.packageName?.toString().orEmpty()
            // Nougat's decor root is not always itself marked visible; the actual
            // chooser title and its window can still be visible independently.
            val hasTitle = root?.findAccessibilityNodeInfosByText(title).orEmpty()
                .any { it.text?.toString().equals(title, true) && it.isVisibleToUser }
            val focus = ParcelFileDescriptor.AutoCloseInputStream(
                automation.executeShellCommand("dumpsys window"),
            ).bufferedReader().use { reader ->
                reader.lineSequence().filter { "mCurrentFocus=" in it || "mFocusedWindow=" in it }
                    .joinToString(" ") { it.trim().take(220) }
            }
            val focusedChooser = "ChooserActivity" in focus &&
                ("android/" in focus || ".intentresolver/" in focus)
            val systemOwner = owner == "android" || owner.endsWith(".intentresolver")
            val hasContent = root != null && root.childCount > 0
            last = "owner=$owner title=$hasTitle children=${root?.childCount} focus=$focus"
            if (systemOwner && hasContent && (hasTitle || focusedChooser ||
                    (owner.endsWith(".intentresolver") && root?.isVisibleToUser == true))) {
                println("BETA_CHOOSER $last")
                return owner
            }
            if (focusedChooser && (owner.isEmpty() || owner != "com.fotolapor.poc")) {
                println("BETA_CHOOSER $last")
                return if (".intentresolver/" in focus) "com.android.intentresolver" else "android"
            }
            delay(120)
        }
        error("Chooser intent received but presentation not established: $last")
    }

    private fun dismissChooser(expectedTag: String) {
        check(automation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK))
        // On API 24 the accessibility root can remain null/stale after Back even
        // when our window is in the foreground. Require both real window focus
        // and visible destination content, not background Compose semantics alone.
        ui.waitUntil(20_000L) {
            runCatching {
                val screen = ui.activity
                check(ui.runOnUiThread { screen.hasWindowFocus() })
                ui.onNodeWithTag(expectedTag).assertIsDisplayed()
                true
            }.getOrDefault(false)
        }
    }

    private fun record(action: String) {
        if (started != 0L) events.put(JSONObject().put("action", action).put("atMs", SystemClock.elapsedRealtime() - started))
    }

    private fun edit(tag: String, value: String) {
        awaitTag(tag)
        val field = ui.onNodeWithTag(tag)
        record("focus:" + tag)
        field.performClick()
        record("replace:" + tag)
        field.performTextReplacement(value)
        if (tag == "auto-title") {
            val host = ui.activity
            val ime = host.getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
            ime.hideSoftInputFromWindow(host.window.decorView.windowToken, 0)
            ui.waitForIdle()
        } else {
            record("IME Done")
            field.performImeAction()
        }
    }

    private fun scroll(parent: String, key: String, child: String, count: Boolean = true, align: Boolean = false) {
        if (!align && runCatching { ui.onNodeWithTag(child).assertIsDisplayed() }.isSuccess) return
        if (count) record("scroll:" + parent)
        ui.waitUntil(15_000L) {
            runCatching {
                ui.onNodeWithTag(parent).performScrollToKey(key)
                ui.onNodeWithTag(child).assertIsDisplayed()
            }.isSuccess
        }
    }

    private fun awaitTag(tag: String, visible: Boolean = true, timeout: Long = 30_000L) {
        ui.waitUntil(timeout) {
            runCatching {
                val node = ui.onNodeWithTag(tag).assertExists()
                if (visible) node.assertIsDisplayed()
            }.isSuccess
        }
    }

    private fun tap(tag: String) {
        awaitTag(tag)
        ui.onNodeWithTag(tag).assertIsEnabled()
        record("tap:" + tag)
        ui.onNodeWithTag(tag).performClick()
    }
}
