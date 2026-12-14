package com.fotolapor.poc.report

import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.fotolapor.poc.report.data.GallerySelection
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

/** B12-14: a real upgrade, not an in-memory model of the proposed schema. */
@RunWith(AndroidJUnit4::class)
class MinimalBetaUpgradeTest {
    private val ui = createAndroidComposeRule<ReportHomeActivity>()
    private val optIn = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                betaRun("upgrade", "verify")
                base.evaluate()
            }
        }
    }
    @get:Rule val rule: TestRule = RuleChain.outerRule(optIn).around(ui)

    @Test fun oldProofSurvivesReuseDeletionAndRestart() {
        val run = betaRun("upgrade", "verify")
        val phase = InstrumentationRegistry.getArguments().getString("betaPhase")
        BetaFixture(run).use { f ->
            runBlocking {
                val old = f.read("seed")
                val now = f.receipt()
                val a = old.getString("reportA")
                val project = old.getString("project")
                val proofs = old.getJSONArray("proofs")
                assertEquals(11, old.getInt("schema"))
                assertNotEquals("Expected an APK upgrade", old.getString("apkSha256"), now.getString("apkSha256"))
                assertTrue(now.getInt("schema") > old.getInt("schema"))
                assertEquals(2, proofs.length())
                verifyKeptTemplate(f, old)
                val gallery = f.photos.galleryPhotos().associateBy { it.id }
                for (i in 0 until proofs.length()) {
                    val record = proofs.getJSONObject(i)
                    val photo = gallery.getValue(record.getString("photoId"))
                    assertEquals(a, record.getString("reportId"))
                    assertLegacyProof(record, f.proof(photo))
                }
                val memberships = (proofs.length() - 1 downTo 0).map { i ->
                    GallerySelection(proofs.getJSONObject(i).getString("photoId"), "B-" + i)
                }
                if (phase == "upgrade") {
                    val reportA = requireNotNull(f.reports.report(a))
                    assertEquals("QA Legacy A", reportA.title)
                    assertEquals(project, reportA.projectId)
                    val oldLinks = f.photos.photosForReport(a)
                    assertEquals((0..1).map { proofs.getJSONObject(it).getString("photoId") }, oldLinks.map { it.id })
                    assertEquals((0..1).map { proofs.getJSONObject(it).getString("captionA") }, oldLinks.map { it.caption })
                    val b = f.reports.createDraft(
                        project, BuiltInTemplates.all.single { it.id == "builtin.general" },
                        "QA Reuse B", "2026-12-02", "QA", null,
                    ).id
                    f.photos.updatePhotoWatermarkSettings(
                        b, ReportPhotoWatermarkConfigV1(includeNote = true, customNote = "CAP BARU"),
                        false, false, false,
                    )
                    f.photos.attachGalleryPhotos(b, memberships)
                    val bLinks = verifyB(f, b, proofs)
                    assertEquals(oldLinks.map { it.id to it.caption }, f.photos.photosForReport(a).map { it.id to it.caption })
                    now.put("reportB", b).put("pdfA", f.export("upgrade-A", a, oldLinks))
                    now.put("pdfB", f.export("upgrade-B", b, bLinks))
                    assertNotEquals(now.getJSONObject("pdfA").getString("sha256"), now.getJSONObject("pdfB").getString("sha256"))
                    // Keep one asset attached while removing its sibling. Both must survive deletion of A.
                    val first = oldLinks.first().id
                    val second = oldLinks.last().id
                    openLegacyA(a)
                    scroll("photo-strip-" + first)
                    tap("photo-strip-" + first)
                    tap("photo-viewer-delete")
                    awaitTag("confirm-delete-photo-" + first)
                    f.screenshot("remove-A-reference")
                    tap("confirm-delete-photo-" + first)
                    awaitDeletion(f, a) {
                        f.photos.photosForReport(a).map { it.id } == listOf(second) &&
                            f.db.photoDao().photosPendingDeletion(a).isEmpty()
                    }
                    verifyB(f, b, proofs)
                    scroll("photo-strip-" + second)
                    ui.onNodeWithTag("report-home-list").performScrollToNode(hasContentDescription("Tindakan lain"))
                    ui.onNodeWithContentDescription("Tindakan lain").assertIsDisplayed().performClick()
                    ui.onNodeWithText("Hapus laporan").assertIsDisplayed().performClick()
                    awaitTag("confirm-delete-report")
                    f.screenshot("delete-A")
                    tap("confirm-delete-report")
                    awaitDeletion(f, a) { f.db.reportDao().byId(a) == null }
                    assertNull(f.reports.report(a))
                    verifyB(f, b, proofs)
                    verifyKeptTemplate(f, old)
                    f.screenshot("after-delete-A")
                    now.put("removedFromA", first).put("stillAttachedAtDelete", second)
                    f.store("upgrade", now)
                } else {
                    val upgraded = f.read("upgrade")
                    assertNotEquals("Process must restart", upgraded.getInt("pid"), now.getInt("pid"))
                    assertEquals(upgraded.getString("apkSha256"), now.getString("apkSha256"))
                    assertNull(f.db.reportDao().byId(a))
                    val b = upgraded.getString("reportB")
                    val links = verifyB(f, b, proofs)
                    val before = upgraded.getJSONObject("pdfB")
                    val after = f.export("restart-B", b, links)
                    assertNotEquals(before.getString("attempt"), after.getString("attempt"))
                    // PDF metadata may change between attempts; all rendered page pixels must match.
                    assertEquals(before.getJSONArray("pagePngSha256").toString(), after.getJSONArray("pagePngSha256").toString())
                    val retained = JSONArray()
                    links.forEach { retained.put(f.proof(it).put("captionB", it.caption)) }
                    now.put("proofs", retained).put("reportB", b).put("pdfB", after)
                    tap("beta-tab-photos")
                    awaitTag("beta-grid")
                    ui.waitUntil(20_000L) { runCatching { ui.onNodeWithTag("beta-grid").performScrollToKey(links.first().id) }.isSuccess }
                    awaitTag("beta-photo-" + links.first().id)
                    f.screenshot("restart-gallery")
                    f.store("verify", now)
                }
            }
        }
    }

    private suspend fun verifyKeptTemplate(f: BetaFixture, old: JSONObject) {
        val retained = requireNotNull(f.reports.report(old.getString("other")))
        assertEquals("QA retained report", retained.title)
        assertEquals(old.getString("project"), retained.projectId)
        val pinned = f.templates.loadPinnedRevision(
            retained.templateId, retained.templateContentRevision, retained.templateSchemaVersion, retained.templateDefinitionSha256,
        )
        assertEquals("QA retained template", pinned.metadata.name)
        assertFalse(pinned.metadata.isDeleted)
        assertTrue(f.templates.list().any { it.id == pinned.metadata.id })
    }

    private suspend fun verifyB(f: BetaFixture, b: String, proofs: JSONArray): List<PhotoEntity> {
        assertEquals("QA Reuse B", requireNotNull(f.reports.report(b)).title)
        val ordered = f.photos.photosForReport(b)
        assertEquals((1 downTo 0).map { proofs.getJSONObject(it).getString("photoId") }, ordered.map { it.id })
        assertEquals(listOf("B-1", "B-0"), ordered.map { it.caption })
        val stamped = f.photos.preStampedPhotoIdsForReport(b)
        val lines = f.photos.frozenWatermarkLinesForReport(b)
        val gallery = f.photos.galleryPhotos()
        ordered.forEachIndexed { i, photo ->
            assertTrue(photo.id in stamped)
            assertTrue("CAP LAMA" in lines.getValue(photo.id))
            assertFalse("CAP BARU" in lines.getValue(photo.id))
            val record = proofs.getJSONObject(1 - i)
            assertLegacyProof(record, f.proof(photo))
            assertLegacyProof(record, f.proof(gallery.single { it.id == photo.id }))
        }
        return ordered
    }

    private fun assertLegacyProof(before: JSONObject, after: JSONObject) {
        after.keys().forEach { key -> assertEquals("Changed proof: " + key, before.get(key), after.get(key)) }
        assertEquals(before.length() - 1, after.length()) // Only the local caption belongs to A.
    }

    private suspend fun awaitDeletion(f: BetaFixture, a: String, completed: suspend () -> Boolean) {
        val wm = WorkManager.getInstance(f.context)
        withTimeout(60_000L) {
            while (!completed() || wm.getWorkInfosByTag(ReportDeletionWorker.tag(a)).get().none { it.state == WorkInfo.State.SUCCEEDED }) {
                delay(120)
            }
        }
    }

    private fun openLegacyA(a: String) {
        tap("beta-tab-reports")
        awaitTag("beta-reports")
        ui.waitUntil(20_000L) { runCatching { ui.onNodeWithTag("beta-reports").performScrollToKey(a) }.isSuccess }
        tap("beta-report-" + a)
        scroll("edit-report-details")
    }

    private fun scroll(tag: String) {
        ui.waitUntil(20_000L) {
            runCatching {
                ui.onNodeWithTag("report-home-list").performScrollToNode(hasTestTag(tag))
                ui.onNodeWithTag(tag).assertIsDisplayed()
            }.isSuccess
        }
    }

    private fun awaitTag(tag: String) {
        ui.waitUntil(20_000L) { runCatching { ui.onNodeWithTag(tag).assertIsDisplayed() }.isSuccess }
    }

    private fun tap(tag: String) {
        awaitTag(tag)
        ui.onNodeWithTag(tag).performClick()
    }
}

internal fun BetaFixture.screenshot(label: String) {
    val snap = requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
    try {
        File(root, label + ".png").outputStream().use { check(snap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    } finally { snap.recycle() }
}
