package com.fotolapor.poc.report

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.ConnectivityManager
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.provider.Settings
import android.view.accessibility.AccessibilityNodeInfo
import android.view.inputmethod.InputMethodManager
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.report.data.AutoLaporSnapshot
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.QUICK_PHOTO_ID
import com.fotolapor.poc.report.data.productPdfSha256
import com.fotolapor.poc.watermark.PhotoEvidenceSeal
import com.fotolapor.poc.watermark.PhotoSealKey
import com.fotolapor.poc.watermark.PhotoWatermarkCorner
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigJson
import com.fotolapor.poc.watermark.StampDesign
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import java.io.File

/**
 * Explicit opt-in on disposable, synthetic AVDs only. AndroidTest shares the existing beta
 * audit utilities. All product mutations use the real Compose screens and CameraX; database
 * and PDF reads below are oracles, not a second way to create the report.
 *
 * -e betaRun <32 lowercase hex> -e betaPhase autolapor for the uninterrupted journey.
 * Alternative: auto-start7, stop/start instrumentation, auto-resume3 using the same ID.
 * With the same run, auto-repeat verifies a second customer, without profile setup.
 * auto-quick20 is a separate sequential (not burst/rapid-fire) standalone camera scenario.
 * auto-revise after D/E uses their exact ID to test newer PDF eligibility and safe unlink.
 * auto-watermark is Scenario A on an English/Indonesian AVD. Put only the synthetic
 * ArunaQA.png in Downloads, index it, then run with no existing default watermark.
 * All timings are automated wall-clock observations INCLUDING synchronization, checks and
 * screenshots. The deadlines below are hang guards, not latency targets or a human study.
 */
@RunWith(AndroidJUnit4::class)
class AutoLaporJourneyTest {
    private val ui = createAndroidComposeRule<ReportHomeActivity>()
    private val phases = arrayOf(
        "autolapor", "auto-start7", "auto-resume3", "auto-repeat", "auto-quick20", "auto-watermark", "auto-revise",
    )
    private val optIn = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                betaRun(*phases)
                base.evaluate()
            }
        }
    }
    @get:Rule val rule: TestRule = RuleChain.outerRule(optIn).around(ui)
    private val automation get() = InstrumentationRegistry.getInstrumentation().uiAutomation
    private val events = JSONArray()
    private val trace = JSONArray()
    private val durations = JSONObject()
    private var origin = 0L
    private var current = ""
    private var currentStart = 0L
    private val company = "Bengkel Aruna"
    private val operatorName = "Rani"
    private val stageKeys = List(3) { "BEFORE" } + List(4) { "PROCESS" } + List(3) { "AFTER" }

    @Test fun runOffline() {
        val phase = requireNotNull(InstrumentationRegistry.getArguments().getString("betaPhase"))
        BetaFixture(betaRun(*phases)).use { f ->
            val result = f.receipt().put("phase", phase).put("actions", events)
                .put("captureTrace", trace).put("timingsMs", durations)
                .put("method", "Automated UI + assertions + screenshots; no physical or human measurement")
            check(!File(f.root, phase + ".json").exists()) { "Use a fresh test run ID" }
            try {
                runBlocking {
                    offline(f)
                    begin("fixtureToCamera")
                    // Launch now presents a deliberate destination, not an implicit active report.
                    if (phase == "auto-resume3") {
                        tap("camera-mode-report")
                        tap("camera-resume-" + f.read("auto-start7").getString("reportId"))
                    } else {
                        tap("camera-mode-photo")
                    }
                    await("camera-preview-streaming", visible = false)
                    await("camera-capture", enabled = true)
                    if (phase != "auto-resume3" && phase != "auto-quick20") tap("camera-back")
                    when (phase) {
                        "auto-quick20" -> quick(f, result)
                        "auto-watermark" -> watermark(f, result)
                        "auto-revise" -> revise(f, result)
                        else -> auto(f, phase, result)
                    }
                    offline(f)
                    f.store(phase, result)
                }
            } catch (error: Throwable) {
                runCatching { f.screenshot(phase + "-failure") }
                runCatching { File(f.root, phase + "-failed.json").writeText(result.toString(2)) }
                throw error
            }
        }
    }

    private fun offline(f: BetaFixture) {
        val c = f.context
        assertEquals(1, Settings.Global.getInt(c.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0))
        assertNull((c.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).activeNetwork)
        assertEquals(PackageManager.PERMISSION_GRANTED, c.checkSelfPermission(Manifest.permission.CAMERA))
        listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION).forEach {
            assertEquals(PackageManager.PERMISSION_DENIED, c.checkSelfPermission(it))
        }
    }

    private suspend fun auto(f: BetaFixture, phase: String, receipt: JSONObject) {
        val dao = f.db.autoLaporDao()
        val resume = phase == "auto-resume3"
        val repeated = phase == "auto-repeat"
        val firstHalf = phase == "auto-start7"
        val title = if (repeated) "Servis printer B" else "Servis printer A"
        val customer = if (repeated) "Pelanggan B" else "Pelanggan A"
        val captions = if (repeated) listOf("Rol awal", "Uji tarik akhir") else listOf("Garis pada pola awal", "Pola uji akhir")
        val order = mutableListOf<String>()
        val previous = when {
            resume -> f.read("auto-start7")
            repeated -> f.read(if (File(f.root, "autolapor.json").isFile) "autolapor" else "auto-resume3")
            else -> null
        }
        if (previous != null) {
            assertNotEquals(previous.getInt("pid"), receipt.getInt("pid"))
            assertEquals(previous.getString("apkSha256"), receipt.getString("apkSha256"))
        }
        if (!resume) {
            check(dao.activeSession() == null) { "Use a synthetic AVD with no work in progress." }
            if (!repeated) {
                val old = dao.profile()
                check(old == null || old.company.isBlank() || old.company == company) { "Refusing to edit a non-fixture identity" }
                begin("initialProfile")
                tap("beta-tab-reports")
                tap("autolapor-open-profile")
                await("auto-profile-list")
                edit("auto-company", company)
                edit("auto-operator", operatorName)
                tap("auto-visibility")
                enable("auto-wm-company")
                enable("auto-wm-operator")
                f.screenshot("auto-profile")
                tap("auto-profile-save")
                waitDb { dao.profile()?.let { it.company == company && it.operator == operatorName } == true }
                // Saving does not dismiss the profile: return explicitly as a user would.
                ui.waitUntil(20_000L) {
                    runCatching { ui.onNodeWithTag("auto-profile-back").assertDoesNotExist() }.isSuccess ||
                        runCatching { ui.onNodeWithTag("auto-profile-back").assertIsEnabled() }.isSuccess
                }
                if (displayed("auto-profile-back")) tap("auto-profile-back")
                await("beta-tab-camera")
                tap("beta-tab-camera")
                tap("camera-mode-photo")
                await("camera-capture", enabled = true)
                tap("camera-watermark-open")
                chooseStamp(StampDesign.FIELD)
                f.screenshot(phase + "-watermark")
                tap("camera-watermark-save")
                ui.waitUntil(30_000L) { runCatching { ui.onNodeWithTag("camera-watermark-save").assertDoesNotExist() }.isSuccess }
                waitDb { f.photos.loadPhotoWatermarkSettings(QUICK_PHOTO_ID).config.style.design == StampDesign.FIELD }
                tap("camera-back")
            }
            begin("configuration")
            configureService(repeated)
            await("auto-customer", visible = false)
            val oldCustomer = ui.onNodeWithTag("auto-customer").fetchSemanticsNode()
                .config[SemanticsProperties.EditableText].text
            assertTrue("Customer leaked into new job", oldCustomer.isBlank())
            edit("auto-title", title)
            edit("auto-customer", customer)
            f.screenshot(phase + "-preset")
            tap("auto-begin")
            waitDb { dao.activeSession() != null }
        } else {
            begin("resume")
            val saved = requireNotNull(previous)
            val old = saved.getJSONArray("photoIds")
            repeat(old.length()) { order += old.getString(it) }
            assertEquals(7, order.size)
            assertEquals(saved.getString("reportId"), dao.activeSession()?.reportId)
            assertEquals("PROCESS", dao.activeSession()?.stageId)
        }
        await("auto-stage-before")
        await("camera-capture", enabled = true)
        val session = requireNotNull(dao.activeSession())
        val id = session.reportId
        assertEquals("service", session.presetId)
        assertNotEquals(QUICK_PHOTO_ID, id)
        val draft = requireNotNull(f.reports.report(id))
        val options = requireNotNull(AutoLaporSnapshot.decode(draft.autoLaporJson))
        assertEquals(company, options.company)
        assertEquals(operatorName, draft.staffName)
        assertEquals(customer, options.customer)
        assertEquals(title, draft.title)
        assertEquals(listOf("BEFORE", "PROCESS", "AFTER"), options.stages.keys.toList())
        assertEquals(order, f.photos.photosForReport(id).map { it.id })
        receipt.put("reportId", id).put("title", title).put("customer", customer)
            .put("profileVersion", session.profileVersion).put("presetId", session.presetId)
            .put("initialRevision", draft.revision)
        if (repeated) {
            val old = requireNotNull(previous)
            assertNotEquals(old.getString("reportId"), id)
            assertEquals(old.getInt("profileVersion"), session.profileVersion)
            assertEquals(old.getString("presetId"), session.presetId)
            assertTrue(old.getString("customer") !in draft.autoLaporJson)
        }
        val originalCount = f.photos.countForReport(QUICK_PHOTO_ID)
        val until = if (firstHalf) 7 else 10
        for (index in order.size until until) {
            val stage = stageKeys[index]
            if (index == 0 || stageKeys[index - 1] != stage) {
                begin("grouping")
                if (dao.activeSession()?.stageId != stage) {
                    tap("auto-stage-" + stage.lowercase(java.util.Locale.ROOT))
                    waitDb { dao.activeSession()?.stageId == stage }
                    ui.waitForIdle()
                }
                ui.waitUntil(20_000L) {
                    runCatching { ui.onNodeWithTag("auto-stage-" + stage.lowercase(java.util.Locale.ROOT)).assertIsSelected() }.isSuccess
                }
                f.screenshot(phase + "-" + stage)
            }
            begin("capture")
            val item = take(f, id, index + 1, order.toSet())
            assertEquals("Wrong capture stage at shutter " + (index + 1), stage, item.categoryId)
            order += item.id
            // Each durable shot is already a member without Gallery reselection.
            val membership = f.photos.photosForReport(id)
            assertEquals(order, membership.map { it.id })
            assertEquals(stageKeys.take(index + 1), membership.map { it.categoryId })
        }
        assertEquals(originalCount, f.photos.countForReport(QUICK_PHOTO_ID))
        assertEquals(until, order.distinct().size)
        receipt.put("photoIds", JSONArray(order)).put("stages", JSONArray(stageKeys.take(until)))
        begin("review")
        waitDb { dao.pendingCount(id) == 0 }
        f.screenshot(phase + "-captured")
        if (firstHalf) {
            receipt.put("elapsedMs", finish()).put("proofs", proofs(f, id, f.photos.photosForReport(id)))
            return
        }
        tap("auto-review")
        await("auto-review-list")
        f.screenshot(phase + "-review")
        begin("caption")
        val expected = MutableList(10) { "" }
        listOf(0, 9).forEachIndexed { i, index ->
            val target = "auto-edit-" + index
            if (!displayed(target)) {
                event("scroll:" + index)
                ui.onNodeWithTag("auto-review-list").performScrollToIndex(index + 1)
            }
            tap(target)
            edit("auto-caption", captions[i])
            tap("auto-photo-save")
            expected[index] = captions[i]
            waitDb { f.photos.photosForReport(id).getOrNull(index)?.caption == captions[i] }
            await("auto-review-list")
        }
        receipt.put("captions", JSONArray(expected))
        begin("review")
        if (!displayed("auto-complete")) {
            event("scroll:summary")
            ui.onNodeWithTag("auto-review-list").performScrollToIndex(0)
        }
        tap("auto-complete")
        await("report-preview-screen", timeout = 60_000L)
        await("preview-primary-action", enabled = true, timeout = 60_000L)
        val completed = requireNotNull(dao.session(id))
        assertNull(completed.activeSlot)
        assertTrue(completed.completedAt != null)
        val rows = f.photos.photosForReport(id)
        assertEquals(order, rows.map { it.id })
        assertEquals(expected, rows.map { it.caption.orEmpty() })
        assertEquals(stageKeys, rows.map { it.categoryId })
        val updated = requireNotNull(f.reports.report(id))
        assertTrue(updated.revision > draft.revision)
        receipt.put("finalRevision", updated.revision)
        f.screenshot(phase + "-preview")
        share(f, id, rows, phase, receipt)
        val proofs = proofs(f, id, rows)
        receipt.put("proofs", proofs)
        if (resume) {
            val old = requireNotNull(previous).getJSONArray("proofs")
            repeat(old.length()) { i ->
                assertEquals(old.getJSONObject(i).toString(), proofs.getJSONObject(i).toString())
            }
        }
        if (repeated) {
            val original = requireNotNull(previous)
            val firstId = original.getString("reportId")
            val firstRows = f.photos.photosForReport(firstId)
            assertEquals(original.getJSONArray("photoIds").toString(), JSONArray(firstRows.map { it.id }).toString())
            assertTrue(firstRows.none { it.id in order })
            val oldPdf = f.photos.currentProductPdf(f.context, firstId, original.getString("attempt"))
            assertEquals(original.getString("pdfSha256"), oldPdf.pdf.file.productPdfSha256())
            assertEquals(original.getString("customer"), requireNotNull(AutoLaporSnapshot.decode(oldPdf.snapshot.report.autoLaporJson)).customer)
        }
    }

    /** Same run ID as a successful ten-photo journey. Reopen the latest fixture,
     * prove the old attempt ineligible, then make a second, visibly different PDF.
     * Only one membership is removed; the original and its proof must survive.
     */
    private suspend fun revise(f: BetaFixture, receipt: JSONObject) {
        val priorPhase = listOf("auto-repeat", "autolapor", "auto-resume3").first {
            File(f.root, it + ".json").isFile
        }
        val prior = f.read(priorPhase)
        assertNotEquals(prior.getInt("pid"), receipt.getInt("pid"))
        assertEquals(prior.getString("apkSha256"), receipt.getString("apkSha256"))
        val id = prior.getString("reportId")
        val oldAttempt = prior.getString("attempt")
        val oldHash = prior.getString("pdfSha256")
        val old = f.photos.currentProductPdf(f.context, id, oldAttempt)
        assertEquals(oldHash, old.pdf.file.productPdfSha256())
        val original = f.photos.photosForReport(id)
        assertEquals(stageKeys, original.map { it.categoryId })
        assertEquals(prior.getJSONArray("photoIds").toString(), JSONArray(original.map { it.id }).toString())
        val originalProofs = original.associate { it.id to requireNotNull(f.db.photoDao().evidenceForPhoto(it.id)) }
        assertNull(f.db.autoLaporDao().activeSession())
        receipt.put("reportId", id).put("priorPhase", priorPhase)
            .put("oldPdfSha256", oldHash).put("oldAttempt", oldAttempt)
            .put("initialRevision", old.snapshot.report.revision)
        begin("reopen")
        tap("beta-tab-reports")
        val card = "beta-report-" + id
        await("beta-reports")
        if (!displayed(card)) {
            event("scroll-to-prior-report")
            ui.onNodeWithTag("beta-reports").performScrollToNode(hasTestTag(card))
        }
        tap(card)
        await("auto-review-list")
        tap("auto-revise")
        await("auto-complete")
        assertEquals(id, f.db.autoLaporDao().activeSession()?.reportId)
        val revision = requireNotNull(f.reports.report(id)).revision
        assertTrue(revision > old.snapshot.report.revision)
        suspend fun assertOldIneligible() {
            val error = runCatching { f.photos.currentProductPdf(f.context, id, oldAttempt) }.exceptionOrNull()
            check(error is java.io.IOException && error.message.orEmpty().contains("PDF tidak lagi cocok")) {
                "Old PDF was accepted, or verification failed for an unexpected reason: " + error
            }
            assertEquals(oldHash, old.pdf.file.productPdfSha256())
            assertEquals(oldHash, File(f.root, priorPhase + ".pdf").productPdfSha256())
        }
        assertOldIneligible()
        receipt.put("oldAttemptRejectedAfterReopen", true)
        fun open(index: Int) {
            val tag = "auto-edit-" + index
            await("auto-review-list")
            if (!displayed(tag)) {
                event("scroll:" + index)
                ui.onNodeWithTag("auto-review-list").performScrollToIndex(index + 1)
            }
            tap(tag)
            await("auto-photo-save")
        }
        begin("correct")
        open(0)
        val caption = "Revisi: hasil uji nosel awal"
        edit("auto-caption", caption)
        tap("auto-photo-save")
        waitDb { f.photos.photosForReport(id).firstOrNull()?.caption == caption }
        // Last process shot is reassigned as the first result without changing its shutter stamp.
        open(6)
        tap("auto-photo-after")
        f.screenshot("revise-stage")
        tap("auto-photo-save")
        waitDb { f.photos.photosForReport(id).getOrNull(6)?.categoryId == "AFTER" }
        val beforeUnlink = requireNotNull(f.reports.report(id)).revision
        open(1)
        tap("auto-unlink")
        f.screenshot("revise-unlink")
        tap("auto-unlink-cancel")
        assertEquals(beforeUnlink, f.reports.report(id)?.revision)
        assertEquals(10, f.photos.countForReport(id))
        tap("auto-unlink")
        tap("auto-unlink-confirm")
        waitDb { f.photos.countForReport(id) == 9 }
        val unlinked = original[1].id
        val remaining = f.photos.photosForReport(id)
        assertEquals(original.map { it.id }.filterNot { it == unlinked }, remaining.map { it.id })
        assertTrue(f.photos.galleryPhotos().any { it.id == unlinked })
        val revisedStages = List(2) { "BEFORE" } + List(3) { "PROCESS" } + List(4) { "AFTER" }
        assertEquals(revisedStages, remaining.map { it.categoryId })
        assertEquals(caption, remaining.first().caption)
        assertEquals(original.last().caption, remaining.last().caption)
        val latest = requireNotNull(f.reports.report(id))
        assertTrue(latest.revision > beforeUnlink && beforeUnlink > revision)
        receipt.put("unlinkedId", unlinked).put("correctedStageId", original[6].id)
            .put("photoIds", JSONArray(remaining.map { it.id })).put("stages", JSONArray(revisedStages))
            .put("captions", JSONArray(remaining.map { it.caption.orEmpty() })).put("finalRevision", latest.revision)
        begin("review")
        tap("auto-complete")
        await("report-preview-screen", timeout = 60_000L)
        await("preview-primary-action", enabled = true, timeout = 60_000L)
        f.screenshot("revise-preview")
        share(f, id, remaining, "auto-revise", receipt, oldAttempt, revisedStages)
        assertNotEquals(oldAttempt, receipt.getString("attempt"))
        assertNotEquals(oldHash, receipt.getString("pdfSha256"))
        assertOldIneligible()
        for (item in original) {
            val proof = requireNotNull(f.db.photoDao().evidenceForPhoto(item.id))
            assertEquals(originalProofs.getValue(item.id), proof)
            assertEquals(proof.sourceSha256, File(f.context.filesDir, item.sourceRelativePath).productPdfSha256())
            assertEquals(proof.derivativeSha256,
                File(f.context.filesDir, requireNotNull(proof.derivativeRelativePath)).productPdfSha256())
        }
        receipt.put("retainedProofs", originalProofs.size).put("oldAttemptRejectedAfterExport", true)
    }

    /** Scenario A uses a real Android document picker on an isolated seeded AVD.
     * Only a synthetic PNG named exactly ArunaQA.png may be chosen. Coordinates remain
     * denied: the user-entered job site is not a GPS measurement. The two captures
     * exercise both a named work session and its subsequent standalone Quick entry.
     */
    private suspend fun watermark(f: BetaFixture, receipt: JSONObject) {
        val dao = f.db.autoLaporDao()
        assertNull(dao.activeSession())
        val original = dao.profile()
        check(original == null || original.company == company || original.company.isBlank())
        val catalog = WatermarkPresetStore(f.context)
        val before = catalog.list()
        check(before.none { it.isDefault }) { "Use a synthetic AVD without a prior default preset" }
        val name = "Tim Aruna " + f.run.take(6)
        val title = "Servis Panel"
        val site = "Bengkel Timur"
        val hidden = "PRIVATEQA"
        val custom = "Panel utama"
        receipt.put("locationMode", "manual job site; device GPS denied")
        begin("profileAndLogo")
        tap("beta-tab-reports")
        tap("autolapor-open-profile")
        tap("auto-logo")
        chooseLogo(f, receipt)
        ui.waitUntil(30_000L) {
            runCatching { ui.onNodeWithTag("auto-logo").assertTextEquals("Ganti logo") }.isSuccess
        }
        f.screenshot("identity-logo")
        edit("auto-company", company)
        edit("auto-operator", operatorName)
        tap("auto-contact")
        edit("auto-address", hidden)
        tap("auto-contact")
        tap("auto-visibility")
        enable("auto-wm-company")
        enable("auto-wm-operator")
        enable("auto-wm-logo")
        f.screenshot("identity-visibility")
        tap("auto-profile-save")
        waitDb { dao.profile()?.let { it.address == hidden && it.logoPngBase64.isNotBlank() } == true }
        val profile = requireNotNull(dao.profile())
        assertEquals(0, profile.watermarkMask and 16)
        assertEquals(0, profile.reportMask and 16)
        tap("auto-profile-back")
        tap("beta-tab-camera")
        begin("manualSite")
        configureService(repeated = false)
        edit("auto-title", title)
        edit("auto-customer", "Klien QA")
        edit("auto-site", site)
        tap("auto-begin")
        await("auto-stage-before")
        val session = requireNotNull(dao.activeSession())
        val id = session.reportId
        assertTrue(hidden !in session.stampIdentityJson)
        assertTrue(hidden !in requireNotNull(f.reports.report(id)).autoLaporJson)
        begin("designer")
        tap("camera-watermark-open")
        chooseStamp(StampDesign.COMPANY)
        edit("camera-watermark-note", custom)
        enable("camera-watermark-location")
        tap("camera-designer-appearance")
        tap("camera-ink-ffffff")
        tap("camera-panel-e392d")
        f.screenshot("designer-colors")
        tap("camera-designer-position")
        tap("camera-watermark-corner-top_right")
        f.screenshot("designer-corner")
        tap("camera-designer-logo")
        enable("camera-profile-logo")
        tap("camera-logo-side-true")
        f.screenshot("designer-logo")
        begin("savePreset")
        tap("camera-designer-presets")
        await("camera-preset-name", enabled = true, visible = false)
        edit("camera-preset-name", name)
        tap("camera-preset-new")
        waitDb { catalog.list().any { it.name == name } }
        val created = catalog.list().single { it.name == name }
        assertTrue(created.config.style.useProfileLogo)
        assertTrue(created.config.style.logoPngBase64 == null)
        assertEquals(custom, created.config.customNote)
        tap("camera-preset-default")
        waitDb { catalog.list().any { it.id == created.id && it.isDefault } }
        f.screenshot("designer-presets")
        tap("camera-watermark-save")
        waitDb { f.photos.loadPhotoWatermarkSettings(id).config == created.config }
        await("camera-capture", enabled = true)
        receipt.put("setupMs", now() - origin).put("setupEvents", events.length())
            .put("presetId", created.id).put("reportId", id)
        f.screenshot("designer-on-camera")
        begin("capture")
        val shot = take(f, id, 1, emptySet())
        val first = proofs(f, id, listOf(shot))
        val evidence = requireNotNull(f.photos.evidenceForPhoto(shot.id))
        val sealed = ReportPhotoWatermarkConfigJson.decode(evidence.watermarkConfigJson)
        val lines = evidence.watermarkLinesJson
        assertEquals(StampDesign.COMPANY, sealed.style.design)
        assertTrue(sealed.includeDate && sealed.includeTime && sealed.includeLocation)
        assertEquals(0xffffff, sealed.style.textRgb)
        assertEquals(0x0e392d, sealed.style.panelRgb)
        assertEquals(PhotoWatermarkCorner.TOP_RIGHT, sealed.style.corner)
        assertTrue(sealed.style.logoRight)
        assertEquals(profile.logoPngBase64, sealed.style.logoPngBase64)
        assertTrue(listOf(site, custom, title).all { it in lines })
        assertTrue(listOf("Klien QA", hidden).none { it in lines })
        assertTrue(Regex("[0-9]{2}:[0-9]{2}").containsMatchIn(lines))
        assertTrue(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}").containsMatchIn(lines))
        receipt.put("jobProof", first)
        begin("reuse")
        tap("auto-review")
        tap("auto-pause")
        waitDb { dao.activeSession() == null }
        tap("beta-tab-camera")
        tap("camera-mode-photo")
        await("camera-capture", enabled = true)
        val previousQuick = f.photos.photosForReport(QUICK_PHOTO_ID).map { it.id }.toSet()
        val quick = take(f, QUICK_PHOTO_ID, previousQuick.size + 1, previousQuick)
        val quickProofs = proofs(f, QUICK_PHOTO_ID, listOf(quick))
        val after = requireNotNull(f.photos.evidenceForPhoto(quick.id))
        // Same preset and resolved logo, but each photo must reference its OWN original bytes.
        assertNotNull(sealed.style.evidenceCode)
        assertEquals(sealed.style.withSourceStamp(evidence.sourceSha256), sealed.style)
        assertEquals(sealed.copy(style = sealed.style.withSourceStamp(after.sourceSha256)),
            ReportPhotoWatermarkConfigJson.decode(after.watermarkConfigJson))
        assertTrue(listOf(company, operatorName, custom).all { it in after.watermarkLinesJson })
        assertTrue(listOf(site, title, "Klien QA", hidden, "Sebelum").none { it in after.watermarkLinesJson })
        receipt.put("quickProof", quickProofs)
        f.screenshot("quick-default")
        begin("presetMaintenance")
        tap("camera-watermark-open")
        tap("camera-designer-presets")
        tap("camera-preset-" + created.id)
        val copyName = name + " v2"
        edit("camera-preset-name", copyName)
        tap("camera-preset-update")
        waitDb { catalog.list().any { it.id == created.id && it.name == copyName } }
        tap("camera-preset-duplicate")
        waitDb { catalog.list().size == before.size + 2 }
        val copy = catalog.list().single { it.id != created.id && it !in before }
        assertEquals(created.config, copy.config)
        await("camera-preset-" + copy.id, visible = false)
        ui.onNodeWithTag("camera-preset-" + copy.id).assertIsSelected()
        tap("camera-preset-delete")
        tap("camera-preset-confirm-delete")
        waitDb { catalog.list().none { it.id == copy.id } }
        tap("camera-preset-" + created.id)
        tap("camera-preset-default")
        waitDb { catalog.list().none { it.isDefault } }
        tap("camera-watermark-save")
        await("camera-capture", enabled = true)
        assertEquals(before + created.copy(name = copyName), catalog.list())
        assertEquals(first.toString(), proofs(f, id, listOf(shot)).toString())
        assertEquals(quickProofs.toString(), proofs(f, QUICK_PHOTO_ID, listOf(quick)).toString())
        receipt.put("elapsedMs", finish()).put("actionCount", events.length())
    }

    private suspend fun chooseLogo(f: BetaFixture, receipt: JSONObject) {
        val filename = "ArunaQA.png"
        fun root() = automation.rootInActiveWindow?.takeIf {
            it.packageName?.toString() in setOf("com.google.android.documentsui", "com.android.documentsui")
        }
        fun find(node: AccessibilityNodeInfo, names: Set<String>): AccessibilityNodeInfo? {
            if (node.isVisibleToUser &&
                (node.text?.toString() in names || node.contentDescription?.toString() in names)) return node
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                find(child, names)?.let { return it }
            }
            return null
        }
        fun matching(vararg names: String) = root()?.let { find(it, names.toSet()) }
        fun click(node: AccessibilityNodeInfo, label: String) {
            var candidate = node
            while (!candidate.isClickable) candidate = requireNotNull(candidate.parent)
            event("DocumentsUI:" + label)
            check(candidate.performAction(AccessibilityNodeInfo.ACTION_CLICK))
        }
        suspend fun awaitOne(vararg labels: String) = withTimeout(20_000L) {
            var node = matching(*labels)
            while (node == null) {
                delay(120)
                node = matching(*labels)
            }
            requireNotNull(node)
        }
        withTimeout(20_000L) { while (root() == null) delay(80) }
        receipt.put("picker", requireNotNull(root()).packageName.toString())
        val roots = arrayOf("Show roots", "Tampilkan root", "Show navigation drawer", "Tampilkan panel navigasi")
        val downloads = arrayOf("Downloads", "Download", "Unduhan")
        awaitOne(filename, *roots, *downloads)
        if (matching(filename) == null) {
            val opener = matching(*roots)
            if (opener != null) click(opener, "show roots")
            click(awaitOne(*downloads), "Downloads")
        }
        val target = awaitOne(filename)
        f.screenshot("identity-picker")
        click(target, filename)
        withTimeout(20_000L) { while (root() != null) delay(100) }
    }

    private suspend fun quick(f: BetaFixture, receipt: JSONObject) {
        assertNull(f.db.autoLaporDao().activeSession())
        val reports = f.reports.allReports().map { it.id }.toSet()
        val before = f.photos.photosForReport(QUICK_PHOTO_ID).map { it.id }.toSet()
        val captures = mutableListOf<PhotoEntity>()
        begin("capture")
        for (n in 1..20) {
            val photo = take(f, QUICK_PHOTO_ID, before.size + n, before + captures.map { it.id })
            captures += photo
        }
        receipt.put("elapsedMs", finish())
        assertEquals(20, captures.map { it.id }.distinct().size)
        assertEquals(reports, f.reports.allReports().map { it.id }.toSet())
        assertEquals(before + captures.map { it.id }, f.photos.photosForReport(QUICK_PHOTO_ID).map { it.id }.toSet())
        receipt.put("proofs", proofs(f, QUICK_PHOTO_ID, captures))
        f.screenshot("quick20-saved")
    }

    private suspend fun take(
        f: BetaFixture, id: String, expectedCount: Int, existing: Set<String>,
    ): PhotoEntity {
        await("camera-capture", enabled = true, timeout = 60_000L)
        val start = now()
        event("touch:camera-capture")
        ui.onNodeWithTag("camera-capture").performTouchInput { click(center) }
        ui.waitUntil(60_000L) {
            runCatching { ui.onNodeWithTag("camera-photo-count").assertTextEquals("Foto: " + expectedCount) }.isSuccess
        }
        val counter = now()
        val rows = f.photos.photosForReport(id)
        assertEquals("Photo counter vs persisted uses", expectedCount, rows.size)
        val item = rows.single { it.id !in existing }
        assertEquals(id, item.reportId)
        assertEquals("CAMERA", item.sourceKind)
        trace.put(JSONObject().put("id", item.id).put("order", expectedCount).put("category", item.categoryId)
            .put("touchToCountMs", counter - start).put("touchToDbReadMs", now() - start))
        return item
    }

    private suspend fun proofs(f: BetaFixture, id: String, rows: List<PhotoEntity>): JSONArray {
        val result = JSONArray()
        val signer = requireNotNull(PhotoSealKey.localFingerprint())
        for ((i, row) in rows.withIndex()) {
            f.awaitSeal(row.id)
            val e = requireNotNull(f.photos.evidenceForPhoto(row.id))
            assertEquals(id, e.reportId)
            assertEquals("CAMERA", e.origin)
            assertEquals("SEALED", e.state)
            assertNull(e.locationLatitude)
            assertNull(e.locationLongitude)
            if (id != QUICK_PHOTO_ID) {
                val label = mapOf("BEFORE" to "Sebelum", "PROCESS" to "Proses", "AFTER" to "Sesudah").getValue(requireNotNull(row.categoryId))
                assertTrue("Missing company in stamped evidence", company in e.watermarkLinesJson)
                assertTrue("Missing operator in stamped evidence", operatorName in e.watermarkLinesJson)
                assertTrue("Missing stage in stamped evidence", label in e.watermarkLinesJson)
            }
            assertEquals(signer, e.signerFingerprint)
            assertEquals(PhotoEvidenceSeal.Status.INTACT_TRUSTED, f.photos.verifyEvidence(row.id, setOf(signer))?.status)
            assertEquals(e.sourceSha256, File(f.context.filesDir, row.sourceRelativePath).productPdfSha256())
            val jpeg = File(f.context.filesDir, requireNotNull(e.derivativeRelativePath))
            assertEquals(e.derivativeSha256, jpeg.productPdfSha256())
            assertNotEquals(e.sourceSha256, e.derivativeSha256)
            if (i in listOf(0, 3, 7)) {
                val copy = File(f.root, id + "-" + i + "-marked.jpg")
                if (!copy.exists()) jpeg.copyTo(copy)
                assertEquals(e.derivativeSha256, copy.productPdfSha256())
            }
            result.put(JSONObject().put("photoId", row.id).put("proofId", e.evidenceId)
                .put("original", e.sourceSha256).put("marked", e.derivativeSha256)
                .put("capturedAt", e.captureTimeUtcEpochMs).put("stamp", e.watermarkLinesJson)
                .put("signer", signer).put("origin", e.origin))
        }
        return result
    }

    private suspend fun share(
        f: BetaFixture, id: String, rows: List<PhotoEntity>, phase: String, receipt: JSONObject,
        previousAttempt: String? = null, expectedStages: List<String> = stageKeys,
    ) {
        val store = ProductPdfExportJobStore(File(f.context.filesDir, "product-pdf-jobs"))
        val manager = WorkManager.getInstance(f.context)
        ProductShareAudit().use { audit ->
            val action = ui.onNodeWithTag("preview-primary-action")
            action.assertTextEquals("Bagikan PDF")
            begin("export")
            val start = now()
            tap("preview-primary-action")
            ui.waitUntil(90_000L) {
                store.loadPointer(id)?.attemptId?.let { it != previousAttempt } == true
            }
            val pointer = requireNotNull(store.loadPointer(id))
            val workerTag = ProductPdfExportCoordinator.attemptTag(pointer.attemptId)
            withTimeout(90_000L) {
                var work = manager.getWorkInfosByTag(workerTag).get().singleOrNull()
                while (work == null || !work.state.isFinished) {
                    delay(60)
                    work = manager.getWorkInfosByTag(workerTag).get().singleOrNull()
                }
                assertEquals(work.outputData.toString(), WorkInfo.State.SUCCEEDED, work.state)
            }
            val exported = now()
            ui.waitUntil(45_000L) { audit.choosers.isNotEmpty() }
            val focus = withTimeout(20_000L) {
                var focused: String? = null
                while (focused == null) {
                    val text = ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand("dumpsys window"))
                        .bufferedReader().use { reader ->
                            reader.readText().lineSequence().firstOrNull {
                                ("mCurrentFocus=" in it || "mFocusedWindow=" in it) && "ChooserActivity" in it &&
                                    ("android/" in it || ".intentresolver/" in it)
                            }
                        }
                    if (text == null) delay(120) else focused = text.trim().take(220)
                }
                focused
            }
            val completed = now()
            receipt.put("elapsedMs", finish()).put("tapToWorkerSuccessMs", exported - start)
                .put("tapToChooserFocusMs", completed - start).put("chooser", focus)
                .put("actionCount", events.length())
            f.screenshot(phase + "-chooser")
            val copy = audit.copyPdf(audit.choosers.single(), File(f.root, phase + ".pdf"))
            val currentPdf = f.photos.currentProductPdf(f.context, id, pointer.attemptId)
            assertEquals(currentPdf.sha256, copy.productPdfSha256())
            val snapshot = currentPdf.snapshot
            val report = requireNotNull(f.reports.report(id))
            assertEquals(id, snapshot.report.id)
            assertEquals(report.autoLaporJson, snapshot.report.autoLaporJson)
            assertEquals(report.revision, snapshot.report.revision)
            assertEquals(report.title, snapshot.report.title)
            assertEquals(rows.map { it.id }, snapshot.orderedPhotoSources.map { it.id })
            assertEquals(rows.map { it.caption.orEmpty() }, snapshot.orderedPhotoSources.map { it.caption.orEmpty() })
            assertEquals(expectedStages, snapshot.orderedPhotoSources.map { it.categoryId })
            val compiled = snapshot.compile(
                evidenceStates = f.photos.evidenceStatesForReport(id),
                frozenWatermarkLines = f.photos.frozenWatermarkLinesForReport(id),
                preStampedPhotoIds = f.photos.preStampedPhotoIdsForReport(id),
            )
            val pages = requireNotNull(compiled.plan).pages
            val planIds = pages.flatMap { it.elements }.filterIsInstance<LayoutElement.Photo>().map { it.photo.id }
            assertEquals("Plan omitted, duplicated or reordered a photo", rows.map { it.id }, planIds)
            val hashes = JSONArray()
            PdfRenderer(ParcelFileDescriptor.open(copy, ParcelFileDescriptor.MODE_READ_ONLY)).use { pdf ->
                assertEquals(pages.size, pdf.pageCount)
                repeat(pdf.pageCount) { i ->
                    pdf.openPage(i).use { page ->
                        val bitmap = Bitmap.createBitmap(page.width * 2, page.height * 2, Bitmap.Config.ARGB_8888)
                        try {
                            bitmap.eraseColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            val file = File(f.root, phase + "-page-" + (i + 1) + ".png")
                            file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
                            hashes.put(file.productPdfSha256())
                        } finally { bitmap.recycle() }
                    }
                }
            }
            receipt.put("attempt", pointer.attemptId).put("snapshotSha256", pointer.snapshotSha256)
                .put("pdfSha256", currentPdf.sha256).put("pageHashes", hashes)
                .put("pdfBytes", copy.length()).put("pageCount", pages.size)
            assertEquals(1, audit.choosers.size)
            // Never select a recipient or send anything outside the device.
            check(automation.performGlobalAction(android.accessibilityservice.AccessibilityService.GLOBAL_ACTION_BACK))
        }
    }

    private fun begin(next: String) {
        val time = now()
        if (current.isNotEmpty()) durations.put(current, durations.optLong(current) + time - currentStart)
        if (origin == 0L) origin = time
        current = next
        currentStart = time
    }

    private fun finish(): Long {
        begin("")
        return currentStart - origin
    }

    private fun event(action: String) {
        events.put(JSONObject().put("step", action).put("phase", current).put("ms", now() - origin))
        println("AUTO_ACTION " + action + " at " + (now() - origin))
    }

    private fun now() = SystemClock.elapsedRealtime()

    private fun waitDb(predicate: suspend () -> Boolean) {
        ui.waitUntil(45_000L) { runBlocking { predicate() } }
    }

    private fun displayed(tag: String) = runCatching { ui.onNodeWithTag(tag).assertIsDisplayed() }.isSuccess

    private fun await(tag: String, visible: Boolean = true, enabled: Boolean = false, timeout: Long = 30_000L) {
        ui.waitUntil(timeout) {
            runCatching {
                val node = ui.onNodeWithTag(tag).assertExists()
                if (visible) node.assertIsDisplayed()
                if (enabled) node.assertIsEnabled()
            }.isSuccess
        }
    }

    private fun reveal(tag: String, enabled: Boolean = false) {
        if (!displayed(tag) && tag == "autolapor-open-profile") {
            await("beta-reports")
            event("scroll-reports:" + tag)
            ui.onNodeWithTag("beta-reports").performScrollToNode(hasTestTag(tag))
        }
        val identityControls = setOf(
            "auto-logo", "auto-company", "auto-operator", "auto-contact", "auto-address", "auto-visibility",
            "auto-wm-company", "auto-wm-operator", "auto-wm-logo",
        )
        if (!displayed(tag) && tag in identityControls) {
            await("auto-profile-list")
            event("scroll-profile:" + tag)
            ui.onNodeWithTag("auto-profile-list").performScrollToNode(hasTestTag(tag))
        }
        await(tag, visible = false)
        // ModalBottomSheet can remeasure during the API 24 IME transition. Scroll
        // again if a row that appeared in the first frame is now below the fold.
        val node = ui.onNodeWithTag(tag)
        var scrolls = 0
        var lastScroll = -1_000L
        ui.waitUntil(30_000L) {
            if (!displayed(tag) && scrolls < 5 && now() - lastScroll >= 400L) {
                event("scroll:" + tag)
                scrolls++
                lastScroll = now()
                runCatching { node.performScrollTo() }
            }
            runCatching {
                node.assertIsDisplayed()
                if (enabled) node.assertIsEnabled()
            }.isSuccess
        }
    }

    private fun chooseStamp(design: StampDesign) {
        tap("camera-design-browse")
        await("camera-design-gallery")
        val index = StampDesign.entries.filterNot { it == StampDesign.LEGACY }.indexOf(design)
        ui.onNodeWithTag("camera-design-gallery").performScrollToIndex(index)
        tap("camera-design-" + design.name.lowercase(java.util.Locale.ROOT))
        await("camera-design-full")
        tap("camera-design-apply")
        await("camera-watermark-save")
    }

    private fun configureService(repeated: Boolean) {
        tap("camera-mode-report")
        tap("auto-start")
        continuePastReportGuideIfShown(ui) { tap("report-guide-skip") }
        if (!repeated) {
            tap("auto-pick-preset")
            await("work-catalog")
            ui.onNodeWithTag("work-catalog").performScrollToNode(hasTestTag("auto-preset-service"))
            tap("auto-preset-service")
            tap("work-use-service")
        }
        tap("auto-design")
        await("design-families")
        ui.onNodeWithTag("design-families").performScrollToNode(hasTestTag("gallery-family-GENERAL"))
        tap("gallery-family-GENERAL")
        await("design-list")
        ui.onNodeWithTag("design-list").performScrollToNode(hasTestTag("design-card-doc.story"))
        tap("design-card-doc.story")
        await("design-preview-page")
        tap("design-use")
        await("auto-begin")
        tap("auto-details")
    }

    private fun tap(tag: String) {
        reveal(tag, enabled = true)
        event("tap:" + tag)
        ui.onNodeWithTag(tag).performClick()
    }

    private fun edit(tag: String, value: String) {
        reveal(tag, enabled = true)
        val field = ui.onNodeWithTag(tag)
        event("focus:" + tag)
        field.performClick()
        event("replace:" + tag)
        field.performTextReplacement(value)
        if (tag == "camera-watermark-note" || tag == "camera-preset-name") {
            event("ime-done:" + tag)
            field.performImeAction()
        }
        if (tag.startsWith("auto-")) {
            val host = ui.activity
            val ime = host.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            ime.hideSoftInputFromWindow(host.window.decorView.windowToken, 0)
            ui.waitForIdle()
        }
    }

    private fun enable(tag: String) {
        reveal(tag)
        val node = ui.onNodeWithTag(tag)
        if (node.fetchSemanticsNode().config[SemanticsProperties.ToggleableState] == ToggleableState.Off) tap(tag)
        node.assertIsOn()
    }
}
