package com.fotolapor.poc.report

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.ConnectivityManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import android.view.WindowInsets
import android.view.inputmethod.InputMethodManager
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.layout.renderedBounds
import com.fotolapor.poc.report.data.*
import com.fotolapor.poc.watermark.StampDesign
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import java.io.File
import kotlin.math.roundToInt

/**
 * R3-01..11, 17, 20. Dedicated synthetic, offline AVD only; no reset in this test.
 * Use -e betaPhase r3-gateway -e betaRun <fresh 32 hex>. All interactions enter
 * the launcher activity. Two real CameraX captures are used in all three reports.
 * The export phase deliberately calls the production Worker via BetaFixture.export
 * in order to compare the same input on each route without sending a document.
 * System chooser/full-screen share has a separate regression test.
 */
@RunWith(AndroidJUnit4::class)
class UnifiedGatewayJourneyTest {
    private val ui = createAndroidComposeRule<ReportHomeActivity>()
    private val optIn = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                betaRun("r3-gateway")
                base.evaluate()
            }
        }
    }
    @get:Rule val rule: TestRule = RuleChain.outerRule(optIn).around(ui)
    private val events = JSONArray()
    private val epoch = SystemClock.elapsedRealtime()
    private val service = WORK_PRESETS.single { it.id == "ac-service" }
    private val caption = "Filter unit"
    private val customer = "Klien uji gateway"
    private val site = "Ruang uji 03"

    @Test fun threeEntries() {
        BetaFixture(betaRun("r3-gateway")).use { f ->
            val receipt = f.receipt().put("events", events)
            check(!File(f.root, "gateway.json").exists())
            try {
                runBlocking {
                    offline(f)
                    val dao = f.db.autoLaporDao()
                    val atEntry = dao.activeSession()
                    if (atEntry != null) {
                        // Allow a preceding, synthetic guide/launcher run, never an unrelated job.
                        val old = requireNotNull(f.reports.report(atEntry.reportId))
                        check(Regex("(Servis AC |Servis filter )[0-9a-f]{8}").matches(old.title)) {
                            "Use a private idle AVD or a prior synthetic guide/gateway fixture."
                        }
                    }
                    check(dao.presets().none { it.id == service.id })
                    val before = reportIds(f)
                    val saved = dao.presets()
                    val title = "Servis filter " + f.run.take(8)
                    val routes = JSONObject()
                    receipt.put("routes", routes).put("offlineAtStart", true)
                    inList("camera-mode", "camera-mode-report")
                    tap("camera-mode-report")
                    inList("camera-report-list", "auto-start")
                    tap("auto-start")
                    gateway()
                    if (dao.profile()?.let { it.lastPresetId.isBlank() && it.defaultPresetId.isBlank() } != false) {
                        see("auto-pick-preset").assertTextContains("Dokumentasi Umum", substring = true)
                    }
                    configure(f, "camera", title)
                    assertEquals(atEntry, dao.activeSession())
                    assertEquals(before, reportIds(f))
                    tap("auto-begin")
                    val camera = cameraReady(f)
                    atEntry?.let { assertNull(requireNotNull(dao.session(it.reportId)).activeSlot) }
                    val ids = capture(f, camera, receipt)
                    tap("auto-review")
                    addCaption(f, camera)
                    val initial = checkJob(f, "camera", camera, title, ids)
                    routes.put("camera", initial)
                    val active = requireNotNull(dao.activeSession())
                    assertEquals(camera, active.reportId)
                    val original = ids.map { id -> f.proof(f.photos.photosForReport(camera).single { it.id == id }).toString() }
                    receipt.put("signedCaptures", JSONArray(original.map { JSONObject(it) }))

                    // Try a new design while the first report is active. Cancelling
                    // must leave the draft, selection, camera slot and reports unchanged.
                    inList("beta-reports", "beta-new-report")
                    tap("beta-new-report")
                    gateway()
                    edit("auto-title", title)
                    tap("auto-design")
                    inList("design-families", "gallery-family-GENERAL")
                    tap("gallery-family-GENERAL")
                    inList("design-list", "design-card-doc.contact")
                    tap("design-card-doc.contact")
                    see("design-preview-page")
                    tap("design-use")
                    finishChoice("design-use")
                    see("auto-title").assertTextContains(title)
                    tap("auto-design-preview")
                    see("design-preview-page")
                    see("design-subtitle").assertTextContains("Indeks Foto", substring = true)
                    tap("design-back")
                    see("auto-title").assertTextContains(title)
                    assertEquals(active, dao.activeSession())
                    assertEquals(before + camera, reportIds(f))
                    shot(f, "reports-unsaved-design")
                    tap("gateway-cancel")
                    gone("report-creation-gateway")
                    assertEquals(active, dao.activeSession())
                    assertEquals(before + camera, reportIds(f))
                    receipt.put("cancelPreservedActive", active.reportId)

                    // The Reports tab may replace the active camera session only at Save.
                    inList("beta-reports", "beta-new-report")
                    tap("beta-new-report")
                    gateway()
                    configure(f, "reports", title)
                    assertEquals(active, dao.activeSession())
                    assertEquals(before + camera, reportIds(f))
                    tap("auto-begin")
                    val reports = cameraReady(f)
                    assertNotEquals(camera, reports)
                    val previous = requireNotNull(dao.session(camera))
                    assertNull(previous.activeSlot)
                    assertNull(previous.completedAt)
                    tap("beta-tab-photos")
                    select(ids)
                    tap("gallery-options")
                    tap("gallery-attach-session")
                    ui.waitUntil(45_000L) {
                        runBlocking { f.photos.photosForReport(reports).map { it.id } == ids }
                    }
                    tap("beta-tab-reports")
                    inList("beta-reports", "beta-report-" + reports)
                    tap("beta-report-" + reports)
                    addCaption(f, reports)
                    routes.put("reports", checkJob(f, "reports", reports, title, ids))

                    val stillActive = requireNotNull(dao.activeSession())
                    assertEquals(reports, stillActive.reportId)
                    tap("beta-tab-photos")
                    select(ids)
                    shot(f, "gallery-selected")
                    tap("beta-create-report")
                    gateway()
                    // Leave setup once, checking the preselected photo IDs on both sides.
                    assertEquals(stillActive, dao.activeSession())
                    tap("gateway-cancel")
                    gone("report-creation-gateway")
                    assertEquals(before + camera + reports, reportIds(f))
                    assertEquals(stillActive, dao.activeSession())
                    for (id in ids) {
                        inList("beta-grid", "beta-photo-" + id)
                        see("beta-photo-" + id).assertIsOn()
                    }
                    tap("beta-create-report")
                    gateway()
                    configure(f, "gallery", title, ids)
                    assertEquals(stillActive, dao.activeSession())
                    assertEquals(before + camera + reports, reportIds(f))
                    tap("beta-preview")
                    see("report-preview-screen")
                    see("preview-primary-action", enabled = true)
                    shot(f, "gallery-final-preview")
                    val gallery = (reportIds(f) - before - camera - reports).single()
                    assertEquals(stillActive, dao.activeSession())
                    val frozen = requireNotNull(dao.session(gallery))
                    assertNull(frozen.activeSlot)
                    assertNotNull(frozen.completedAt)
                    routes.put("gallery", checkJob(f, "gallery", gallery, title, ids))
                    assertEquals(saved, dao.presets())
                    assertEquals(ReportGrid.STACKED, ReportDesignCatalog.grid(service.options))
                    val routeIds = linkedMapOf("camera" to camera, "reports" to reports, "gallery" to gallery)
                    routeIds.forEach { (route, reportId) ->
                        val row = routes.getJSONObject(route)
                        assertEquals("Different effective configuration: " + route, initial.get("config"), row.get("config"))
                        assertEquals(initial.get("templateIdentity"), row.get("templateIdentity"))
                        val output = export(f, route, reportId, ids)
                        row.put("export", output)
                        val reference = initial.getJSONObject("export")
                        assertEquals("Rendered photo geometry and pixels: " + route,
                            reference.getJSONArray("placements").toString(), output.getJSONArray("placements").toString())
                    }
                    assertEquals(3, routeIds.values.toSet().size)
                    assertEquals(3, routeIds.keys.map {
                        routes.getJSONObject(it).getJSONObject("export").getString("attempt")
                    }.distinct().size)
                    val historical = f.photos.photosForReport(camera)
                    assertEquals(original, historical.map { f.proof(it).toString() })
                    assertEquals(before + routeIds.values, reportIds(f))
                    offline(f)
                    receipt.put("offlineAtEnd", true).put("originalEvidenceUnchanged", true)
                    f.store("gateway", receipt)
                }
            } catch (failure: Throwable) {
                runCatching { f.screenshot("gateway-failure") }
                runCatching { File(f.root, "gateway-failure.json").writeText(receipt.put("error", failure.toString()).toString(2)) }
                runCatching { File(f.root, "gateway-tree.txt").writeText(ui.onRoot().printToString()) }
                throw failure
            }
        }
    }


    private fun configure(f: BetaFixture, route: String, title: String, ids: List<String> = emptyList()) {
        shot(f, route + "-gateway")
        tap("auto-pick-preset")
        inList("work-catalog", "auto-preset-ac-service")
        shot(f, route + "-work-list")
        tap("auto-preset-ac-service")
        see("work-stages").assertTextContains("Kondisi unit", substring = true)
        shot(f, route + "-work")
        tap("work-use-ac-service")
        finishChoice("work-use-ac-service")
        edit("auto-title", title)
        tap("auto-details")
        edit("auto-customer", customer)
        edit("auto-site", site)
        tap("auto-details")
        gone("auto-site")
        if (ids.isNotEmpty()) {
            ids.forEachIndexed { i, id ->
                val stage = "gallery-stage-" + id
                ui.onNodeWithTag("beta-editor-list").performScrollToKey(id)
                tap(stage)
                tap(stage + "-BEFORE")
                if (i == 0) edit("beta-caption-" + id, caption)
            }
            shot(f, "gallery-stages")
        }
        ui.onNodeWithTag("beta-editor-list").performScrollToKey("gateway-form")

        // No detour through design families or a second list to edit a work recommendation.
        tap("auto-design-preview")
        see("design-preview-page")
        see("design-subtitle").assertTextContains("Cerita Lapangan", substring = true)
        ui.onNodeWithTag("design-families").assertDoesNotExist()
        ui.onNodeWithTag("design-list").assertDoesNotExist()
        shot(f, route + "-direct-preview")
        tap("design-grid-open")
        see("design-grid-STACKED").assertIsSelected()
        tap("design-grid-SIXTEEN")
        see("design-grid-SIXTEEN").assertIsSelected()
        see("design-dimensions").assertTextContains("16 foto", substring = true)
        shot(f, route + "-grid")
        tap("design-density-COMPACT")
        tap("design-fixed")
        tap("auto-doc-metadata")
        tap("design-title-photos")
        see("design-field-CAPTION").assertIsOff()
        tap("design-field-CAPTION")
        see("design-field-CAPTION").assertIsOn()
        see("design-field-DATE").assertIsOff()
        shot(f, route + "-display")
        tap("design-grid-done")
        see("design-preview-page")
        shot(f, route + "-custom-preview")
        tap("design-back")
        see("auto-title").assertTextContains(title)
        if (ids.isNotEmpty()) {
            event("recreate:gallery")
            ui.activityRule.scenario.recreate()
            see("report-creation-gateway")
            see("auto-title").assertTextContains(title)
            ui.onNodeWithTag("beta-editor-list").performScrollToKey(ids.first())
            see("beta-caption-" + ids.first()).assertTextContains(caption)
            shot(f, "gallery-restored")
            ui.onNodeWithTag("beta-editor-list").performScrollToKey("gateway-form")
            // A different job can require new stages. Declining the change must
            // leave our chosen stages, captions and layout untouched.
            tap("auto-pick-preset")
            inList("work-catalog", "work-quick-service")
            tap("work-quick-service")
            see("gateway-confirm-change")
            shot(f, "gallery-confirm-switch")
            tap("gateway-cancel-change")
            gone("gateway-confirm-change")
            see("auto-pick-preset").assertTextContains("Servis AC", substring = true)
        }
        tap("auto-design-preview")
        see("design-preview-page")
        tap("design-grid-open")
        see("design-grid-SIXTEEN").assertIsSelected()
        see("design-density-COMPACT").assertIsSelected()
        see("design-fixed").assertIsSelected()
        if (!exists("design-field-CAPTION")) tap("auto-doc-metadata")
        see("design-field-CAPTION").assertIsOn()
        see("design-field-DATE").assertIsOff()
        tap("design-grid-done")
        see("design-preview-page")
        tap("design-use")
        finishChoice("design-use")
        see("auto-title").assertTextContains(title)
        see(if (ids.isEmpty()) "auto-begin" else "beta-preview", enabled = true)
        shot(f, route + "-ready")
    }

    private suspend fun reportIds(f: BetaFixture) = f.reports.allReports().map { it.id }.toSet()

    private suspend fun cameraReady(f: BetaFixture): String {
        gone("report-creation-gateway")
        see("auto-stage-before", enabled = true)
        val s = requireNotNull(f.db.autoLaporDao().activeSession())
        assertEquals(service.id, s.presetId)
        assertEquals("BEFORE", s.stageId)
        assertTrue(f.photos.photosForReport(s.reportId).isEmpty())
        see("camera-capture", enabled = true)
        return s.reportId
    }

    private suspend fun capture(f: BetaFixture, reportId: String, receipt: JSONObject): List<String> {
        val ids = mutableListOf<String>()
        repeat(2) { index ->
            val count = index + 1
            event("touch:camera-capture")
            see("camera-capture", enabled = true).performTouchInput { click(center) }
            ui.waitUntil(60_000L) {
                runCatching { ui.onNodeWithTag("camera-photo-count").assertTextEquals("Foto: " + count) }.isSuccess
            }
            val rows = f.photos.photosForReport(reportId)
            val row = rows.single { it.id !in ids }
            assertEquals(reportId, row.reportId)
            assertEquals("CAMERA", row.sourceKind)
            assertEquals("BEFORE", row.categoryId)
            ids += row.id
            assertEquals(ids, rows.map { it.id })
            f.awaitSeal(row.id)
            val evidence = requireNotNull(f.photos.evidenceForPhoto(row.id))
            val file = File(f.context.filesDir, requireNotNull(evidence.derivativeRelativePath))
                .copyTo(File(f.root, "capture-" + count + ".jpg"))
            assertEquals(evidence.derivativeSha256, file.productPdfSha256())
        }
        receipt.put("photoIds", JSONArray(ids))
        shot(f, "camera-two-captures")
        return ids
    }

    private fun select(ids: List<String>) {
        see("beta-grid")
        for (id in ids) {
            val tag = "beta-photo-" + id
            ui.waitUntil(30_000L) {
                runCatching { ui.onNodeWithTag("beta-grid").performScrollToKey(id) }.isSuccess
            }
            see(tag).assertIsOff()
            tap(tag)
            ui.onNodeWithTag("beta-grid").performScrollToKey(id)
            see(tag).assertIsOn()
        }
    }

    private fun addCaption(f: BetaFixture, reportId: String) {
        inList("auto-review-list", "auto-edit-0")
        tap("auto-edit-0")
        edit("auto-caption", caption)
        tap("auto-photo-save")
        ui.waitUntil(45_000L) {
            runBlocking { f.photos.photosForReport(reportId).firstOrNull()?.caption == caption }
        }
        see("auto-review-list")
        tap("auto-review-back")
        see("beta-reports")
    }

    private suspend fun checkJob(
        f: BetaFixture, route: String, id: String, title: String, ids: List<String>,
    ): JSONObject {
        val s = requireNotNull(f.db.autoLaporDao().session(id))
        assertEquals(service.id, s.presetId)
        assertEquals(service.name, s.presetName)
        assertEquals(service.version, s.presetVersion)
        assertEquals(service.suggestions, s.suggestions)
        val report = requireNotNull(f.reports.report(id))
        assertEquals(title, report.title)
        assertEquals(site, report.locationText)
        val config = requireNotNull(AutoLaporSnapshot.decode(report.autoLaporJson))
        assertEquals(service.options.templateId, report.templateId)
        assertEquals(report.templateId, config.templateId)
        assertEquals("doc.story", config.designId)
        assertEquals(customer, config.customer)
        assertEquals(16, config.photosPerPage)
        assertEquals(ReportGrid.SIXTEEN, ReportDesignCatalog.grid(config))
        assertEquals(ReportDensity.COMPACT, config.displayOptions().density)
        assertFalse(config.displayOptions().adaptive)
        assertEquals(ReportPiece.entries.toSet() - ReportPiece.CAPTION, config.displayOptions().hidden)
        assertEquals(listOf("BEFORE" to "Kondisi unit", "PROCESS" to "Perawatan", "AFTER" to "Pemeriksaan akhir"),
            config.stages.toList())
        val stamp = f.photos.loadPhotoWatermarkSettings(id).config.style.design
        assertEquals(StampDesign.STAGE, stamp)
        val rows = f.photos.photosForReport(id)
        assertEquals(ids, rows.map { it.id })
        assertEquals(listOf("BEFORE", "BEFORE"), rows.map { it.categoryId })
        assertEquals(listOf(caption, ""), rows.map { it.caption.orEmpty() })
        val identity = listOf(report.templateId, report.templateDefinitionSha256, report.templateContentRevision,
            s.profileVersion, s.presetVersion, s.presetId, stamp.name, s.stampIdentityJson).joinToString("|")
        return JSONObject().put("route", route).put("report", id).put("config", config.encode())
            .put("templateIdentity", identity).put("job", s.presetId).put("jobVersion", s.presetVersion)
            .put("photoIds", JSONArray(ids)).put("caption", caption)
    }

    private suspend fun export(f: BetaFixture, route: String, id: String, ids: List<String>): JSONObject {
        event("worker-export:" + route)
        val result = f.export(route, id, f.photos.photosForReport(id))
        val current = f.photos.currentProductPdf(f.context, id, result.getString("attempt"))
        val snapshot = current.snapshot
        val report = requireNotNull(f.reports.report(id))
        assertEquals(report.autoLaporJson, snapshot.report.autoLaporJson)
        assertEquals(report.title, snapshot.report.title)
        assertEquals(report.revision, snapshot.report.revision)
        assertEquals(ids, snapshot.orderedPhotoSources.map { it.id })
        assertEquals(listOf(caption, ""), snapshot.orderedPhotoSources.map { it.caption.orEmpty() })
        assertEquals(listOf("BEFORE", "BEFORE"), snapshot.orderedPhotoSources.map { it.categoryId })
        val preview = snapshot.compile(
            evidenceStates = f.photos.evidenceStatesForReport(id),
            frozenWatermarkLines = f.photos.frozenWatermarkLinesForReport(id),
            preStampedPhotoIds = f.photos.preStampedPhotoIdsForReport(id),
        )
        val pages = requireNotNull(preview.plan).pages
        assertEquals(pages.size, current.pdf.pageCount)
        val placements = JSONArray()
        val seen = mutableListOf<String>()
        for ((page, plan) in pages.withIndex()) {
            // BetaFixture rasterizes every actual PDF page at 2x. Compare geometry and
            // rendered pixels, not raw PDF bytes, which may include per-export IDs.
            val png = File(f.root, route + "-" + page + ".png")
            val image = requireNotNull(BitmapFactory.decodeFile(png.absolutePath))
            try {
                for (item in plan.elements.filterIsInstance<LayoutElement.Photo>()) {
                    val box = item.renderedBounds()
                    val x = (box.left + box.right).roundToInt()
                    val y = (box.top + box.bottom).roundToInt()
                    val samples = JSONArray()
                    for (dy in 1..5) for (dx in 1..5) {
                        val px = (2 * (box.left + (box.right - box.left) * dx / 6)).roundToInt()
                        val py = (2 * (box.top + (box.bottom - box.top) * dy / 6)).roundToInt()
                        samples.put(image.getPixel(px, py))
                    }
                    placements.put(JSONObject().put("id", item.photo.id).put("page", page + 1)
                        .put("x2", x).put("y2", y).put("left", box.left).put("top", box.top)
                        .put("right", box.right).put("bottom", box.bottom).put("pixels", samples))
                    seen += item.photo.id
                }
            } finally {
                image.recycle()
            }
        }
        assertEquals("Plan omitted, duplicated or reordered a photo", ids, seen)
        return result.put("placements", placements)
    }

    private fun offline(f: BetaFixture) {
        assertEquals(1, Settings.Global.getInt(f.context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0))
        val cm = f.context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        assertNull("Test requires an offline AVD", cm.activeNetwork)
        assertEquals(PackageManager.PERMISSION_GRANTED, f.context.checkSelfPermission(Manifest.permission.CAMERA))
    }

    private fun event(action: String) {
        events.put(JSONObject().put("atMs", SystemClock.elapsedRealtime() - epoch).put("action", action))
        android.util.Log.i("GatewayJourney", action)
    }

    private fun shot(f: BetaFixture, label: String) {
        ui.waitForIdle()
        event("screenshot:" + label)
        f.screenshot(label)
    }

    private fun exists(tag: String) = ui.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun gone(tag: String) {
        ui.waitUntil(30_000L) { !exists(tag) }
    }

    private fun gateway() {
        continuePastReportGuideIfShown(ui) { tap("report-guide-skip") }
        see("report-creation-gateway")
    }

    private fun finishChoice(tag: String) {
        ui.waitUntil(30_000L) { exists("gateway-confirm-change") || !exists(tag) }
        if (exists("gateway-confirm-change")) tap("gateway-confirm-change")
        gone(tag)
        see("report-creation-gateway")
    }

    private fun inList(parent: String, tag: String) {
        see(parent)
        if (!ui.onNodeWithTag(tag).isDisplayed()) {
            event("scroll:" + parent + "/" + tag)
            // A Room-backed list can appear one frame before its rows.
            ui.waitUntil(30_000L) {
                runCatching {
                    ui.onNodeWithTag(parent).performScrollToNode(hasTestTag(tag))
                    ui.onNodeWithTag(tag).assertIsDisplayed()
                }.isSuccess
            }
        }
        see(tag)
    }

    private fun see(tag: String, enabled: Boolean = false): SemanticsNodeInteraction {
        val node = ui.onNodeWithTag(tag)
        var lastScroll = -1_000L
        event("wait:" + tag)
        ui.waitUntil(60_000L) {
            if (!node.isDisplayed() && SystemClock.elapsedRealtime() - lastScroll >= 350L) {
                lastScroll = SystemClock.elapsedRealtime()
                if (!exists(tag) && exists("beta-editor-list") &&
                    (tag.startsWith("auto-") || tag == "beta-preview")
                ) {
                    ui.onNodeWithTag("beta-editor-list").performScrollToKey("gateway-form")
                }
                if (exists(tag)) runCatching { node.performScrollTo() }
            }
            node.isDisplayed() && (!enabled || runCatching { node.assertIsEnabled() }.isSuccess)
        }
        return node
    }

    private fun tap(tag: String) {
        val node = see(tag, enabled = true)
        event("tap:" + tag)
        node.performClick()
    }

    private fun edit(tag: String, value: String) {
        val node = see(tag, enabled = true)
        event("replace:" + tag)
        node.performClick()
        node.performTextReplacement(value)
        // The editor belongs to a Dialog, not the Activity's window. Closing
        // the wrong IME token leaves the form panned off-screen on Android 16.
        val field = node.fetchSemanticsNode()
        val owner = (field.root as ViewRootForTest).view
        if (hasImeAction(ImeAction.Done).matches(field)) {
            event("ime-done:" + tag)
            node.performImeAction()
        }
        event("dismiss-keyboard:" + tag)
        ui.runOnIdle {
            val ime = owner.context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            ime.hideSoftInputFromWindow(owner.windowToken, 0)
        }
        if (Build.VERSION.SDK_INT >= 30) {
            ui.waitUntil(10_000L) {
                ui.runOnUiThread { owner.rootWindowInsets?.isVisible(WindowInsets.Type.ime()) != true }
            }
        }
        ui.waitForIdle()
    }
}
