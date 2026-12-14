package com.fotolapor.poc.report

import android.graphics.Bitmap
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.report.data.*
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The actual gallery editor with neutral projections backed by generated, sealed shutter JPEGs. */
@RunWith(AndroidJUnit4::class)
class GalleryPairingInstrumentedTest {
    @get:Rule val ui = createAndroidComposeRule<DocxTemplatePreviewTestActivity>()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val token = "paired-gallery-" + UUID.randomUUID()
    private val scratch = File(context.cacheDir, token).apply { check(mkdir()) }
    private val db = ReportDatabase.open(context, "$token.db")
    private val photos = PhotoRepository(db, scratch)
    private val jobs = AutoLaporRepository(db)
    private val visible = mutableStateOf(true)

    private suspend fun shutter(reportId: String, side: String, i: Int): String {
        jobs.stage(reportId, side)
        val frozen = jobs.watch(reportId).first().stageId
        val file = photos.createCaptureTempFile()
        val frame = Bitmap.createBitmap(480, 320, Bitmap.Config.ARGB_8888)
        try {
            frame.eraseColor(0xff204060.toInt() + i * 0x202018)
            file.outputStream().use { check(frame.compress(Bitmap.CompressFormat.JPEG, 95, it)) }
        } finally { frame.recycle() }
        val asset = photos.commitCapturedFile(
            reportId, file, 1_796_826_529_000L + i, categoryId = frozen, frozenWatermarkLines = listOf("Panel $i"),
        ).photo
        photos.sealEvidence(asset.id)
        assertEquals("SEALED", photos.evidenceForPhoto(asset.id)?.state)
        return asset.id
    }

    @After fun close() {
        ui.runOnUiThread { visible.value = false }
        ui.waitForIdle()
        runBlocking { photos.finishSealing().join() }
        db.close()
        context.deleteDatabase("$token.db")
        check(scratch.canonicalFile.parentFile == context.cacheDir.canonicalFile && scratch.name == token)
        scratch.deleteRecursively()
    }

    @Test fun cameraSidesSurviveGalleryAndManualPartnerReplacementWithoutCaptions() {
        val source = runBlocking { jobs.start("pair") }
        val before = runBlocking { shutter(source, "BEFORE", 1) }
        val after1 = runBlocking { shutter(source, "AFTER", 2) }
        val after2 = runBlocking { shutter(source, "AFTER", 3) }
        val lookup = runBlocking { photos.galleryPhotos().associateBy { it.id } }
        assertTrue(lookup.values.all { it.categoryId == null && it.pairId == null && it.caption == null })
        val state = runBlocking { jobs.state.first() }
        assertEquals("pair", state.selected.id)
        val draft = mutableStateOf(BetaPhotoDraft(editing = true)
            .selectAll(listOf(after2, before, after1)).caption(before, "Sementara"))
        val result = AtomicReference<ReportCreationRequest>()
        ui.setContent {
            MaterialTheme {
                if (visible.value) ReportCreationGateway(
                    repository = jobs, state = state, actions = rememberAutoActions(),
                    gallery = ReportGalleryInput(draft.value, lookup, photos, true, { draft.value = it }, null),
                    onCancel = { error("Unexpected cancel") }, onCommit = { result.set(it) },
                )
            }
        }
        continuePastReportGuideIfShown(ui)
        ui.waitUntil(30_000L) { draft.value.photos.all { it.categoryId != null } }
        ui.onNodeWithTag("auto-title").performScrollTo().performTextReplacement("Panel")
        ui.onNodeWithTag("gallery-check-pairs").assertDoesNotExist()
        ui.onNodeWithTag("gallery-pair-counts").assertTextContains("Sebelum 1", substring = true)
        ui.onNodeWithTag("gallery-pair-counts").assertTextContains("Sesudah 2", substring = true)
        fun tapRow(tag: String) {
            ui.onNodeWithTag("beta-editor-list").performScrollToKey(before)
            ui.onNodeWithTag(tag, useUnmergedTree = true).performScrollTo().assertIsEnabled().performClick()
        }
        tapRow("beta-clear-caption-$before")
        for (after in listOf(after1, after2)) {
            tapRow("gallery-choose-pair-$before")
            ui.onNodeWithTag("gallery-pair-$before-$after").performClick()
            ui.runOnIdle { assertEquals(after, ComparisonReview(draft.value.photos).partners[before]) }
        }
        tapRow("gallery-unpair-$before")
        ui.runOnIdle { assertEquals(3, ComparisonReview(draft.value.photos).unmatched) }
        tapRow("gallery-choose-pair-$before")
        ui.onNodeWithTag("gallery-pair-$before-$after2").performClick()
        ui.onNodeWithTag("beta-preview").assertIsEnabled().performClick()
        ui.waitUntil(30_000L) { result.get() != null }
        val request = requireNotNull(result.get())
        assertEquals("pair", request.presetId)
        assertEquals("Panel", request.title)
        val selected = requireNotNull(request.selections)
        assertEquals(listOf(after2, before, after1), selected.map { it.photoId })
        assertEquals(listOf("AFTER", "BEFORE", "AFTER"), selected.map { it.categoryId })
        assertTrue(selected.all { it.caption == null })
        assertEquals(after2, ComparisonReview(selected).partners[before])
        assertNull(selected.last().pairId)
        runBlocking {
            val id = jobs.createReport(request)
            assertEquals(source, db.autoLaporDao().activeSession()?.reportId)
            val saved = jobs.watch(id).first()
            assertEquals(1, saved.pairing?.completeCount)
            assertEquals(1, saved.pairing?.unmatchedAfter)
            assertEquals(after2, saved.pairing?.partners?.get(before))
            assertTrue(jobs.watch(source).first().photos.all { it.pairId == null && it.caption == null })
        }
    }
}
