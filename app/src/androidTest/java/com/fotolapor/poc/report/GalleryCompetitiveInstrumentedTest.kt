package com.fotolapor.poc.report

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.exifinterface.media.ExifInterface
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.report.data.*
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Isolated Room origin and synthetic files, never a production user's gallery. */
@RunWith(AndroidJUnit4::class)
class GalleryCompetitiveInstrumentedTest {
    @get:Rule val ui = createAndroidComposeRule<DocxTemplatePreviewTestActivity>()
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val token = UUID.randomUUID().toString()
    private val dbName = "gallery_test_$token.db"
    private val db by lazy { ReportDatabase.open(ctx, dbName) }
    private val repo by lazy { PhotoRepository(db, ctx.filesDir, hasFineLocationPermission = { true }) }
    private val files = mutableSetOf<File>()
    private val visible = mutableStateOf(true)

    private suspend fun ownPhoto(color: Int, gps: Boolean = false): PhotoEntity {
        val source = repo.createCaptureTempFile()
        files += source
        val frame = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888)
        try {
            frame.eraseColor(color)
            source.outputStream().use { check(frame.compress(Bitmap.CompressFormat.JPEG, 95, it)) }
        } finally { frame.recycle() }
        if (gps) repo.updatePhotoWatermarkSettings(
            QUICK_PHOTO_ID, repo.loadPhotoWatermarkSettings(QUICK_PHOTO_ID).config, true, false, true,
        )
        val result = repo.commitCapturedFile(
            QUICK_PHOTO_ID, source, 1_796_826_529_000L,
            deviceLocation = if (gps) PhotoLocation(-1.2, 103.4, PhotoLocationSource.DEVICE, 1.0, 1_796_826_529_000L) else null,
            frozenWatermarkLines = if (gps) listOf("Panel", "-1.20000, 103.40000") else listOf("Panel"),
        ).photo
        files += File(ctx.filesDir, result.sourceRelativePath)
        withTimeout(30_000L) { while (repo.evidenceForPhoto(result.id)?.state == "PENDING") delay(50) }
        val proof = checkNotNull(repo.evidenceForPhoto(result.id))
        assertEquals("SEALED", proof.state)
        files += File(ctx.filesDir, checkNotNull(proof.derivativeRelativePath))
        return result
    }

    // Observe real async loading; don't swallow a composition/Room failure as a 25s timeout.
    // v2 schedules both the initial effect and its off-main continuation on the test clock.
    private fun ready(tag: String, scrollDesign: String? = null) {
        val started = android.os.SystemClock.elapsedRealtime()
        var scrolled = false
        var status = "not composed"
        try {
            ui.waitUntil(25_000L) {
                if (scrollDesign != null && !scrolled &&
                    ui.onAllNodesWithTag("design-list").fetchSemanticsNodes().size == 1
                ) {
                    ui.onNodeWithTag("design-list").performScrollToKey(scrollDesign)
                    scrolled = true
                }
                if (tag in setOf("auto-design", "gallery-check-pairs", "beta-preview") &&
                    ui.onAllNodesWithTag("beta-editor-list").fetchSemanticsNodes().isNotEmpty() &&
                    !ui.onNodeWithTag(tag).isDisplayed()
                ) {
                    if (ui.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty()) {
                        ui.onNodeWithTag("beta-editor-list").performScrollToKey("gateway-form")
                    }
                    if (ui.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()) {
                        ui.onNodeWithTag(tag).performScrollTo()
                    }
                }
                val matches = ui.onAllNodesWithTag(tag).fetchSemanticsNodes()
                status = when {
                    matches.isEmpty() -> "not composed"
                    matches.size > 1 -> "multiple nodes"
                    androidx.compose.ui.semantics.SemanticsProperties.Disabled in matches.single().config -> "disabled"
                    !ui.onNodeWithTag(tag).isDisplayed() -> "offscreen"
                    else -> "ready"
                }
                if (tag == "gallery-zoom-in" && matches.isEmpty()) {
                    ui.onNodeWithText("Foto tidak dapat dibuka.").assertDoesNotExist()
                }
                status == "ready"
            }
        } finally {
            val elapsed = android.os.SystemClock.elapsedRealtime() - started
            android.util.Log.i("FotoLaporGalleryQA", "tag=$tag state=$status elapsedMs=$elapsed keyedScroll=$scrolled")
        }
    }
    private fun tap(tag: String) { ready(tag); ui.onNodeWithTag(tag).performClick() }

    @After fun clean() {
        ui.runOnUiThread { visible.value = false }
        ui.waitForIdle()
        runBlocking { repo.finishSealing().join() }
        db.close()
        ctx.deleteDatabase(dbName)
        files.forEach { it.delete() }
    }

    @Test fun annotatedCopyHasUndoRedoMatchesShareAndPdfAndNeverMutatesCapture() {
        val original = runBlocking { ownPhoto(Color.rgb(33, 74, 81), gps = true) }
        val proof = runBlocking { repo.evidenceForPhoto(original.id) }
        val derivative = AtomicReference<PhotoEntity>()
        ui.setContent {
            MaterialTheme {
                if (visible.value) GalleryViewer(
                    original, repo, db, "", null, true, onClose = {}, onShare = {},
                    onSelect = { _, _ -> }, onEdited = { derivative.set(it); visible.value = false },
                )
            }
        }
        tap("gallery-zoom-in")
        tap("gallery-zoom-reset")
        tap("gallery-annotate")
        ready("gallery-mark-canvas")
        fun draw() {
            ui.onNodeWithTag("gallery-mark-canvas").performTouchInput {
                swipe(Offset(width * .22f, height * .18f), Offset(width * .74f, height * .67f), 360)
            }
        }
        draw()
        tap("gallery-undo")
        ui.onNodeWithTag("gallery-annotation-save").assertIsNotEnabled()
        tap("gallery-redo")
        tap("gallery-tool-CIRCLE")
        draw()
        tap("gallery-tool-RECTANGLE")
        draw()
        ui.onNodeWithTag("gallery-tool-LABEL").performScrollTo()
        tap("gallery-tool-LABEL")
        ui.onNodeWithTag("gallery-label-input").performTextReplacement("A01")
        tap("gallery-label-apply")
        ui.onNodeWithTag("gallery-mark-canvas").performTouchInput { click(center) }
        ui.onNodeWithTag("gallery-annotation-save").assertTextContains("4", substring = true)
        tap("gallery-annotation-save")
        ui.waitUntil(30_000L) { derivative.get() != null }
        val copy = checkNotNull(derivative.get())
        val file = File(ctx.filesDir, copy.sourceRelativePath)
        files += file
        assertNotEquals(original.id, copy.id)
        assertEquals("ANNOTATION", copy.sourceKind)
        assertNull(copy.latitude)
        assertNull(ExifInterface(file).latLong)
        assertTrue(copy.pixelHeight > original.pixelHeight)
        assertEquals(copy.sourceSha256, file.productPdfSha256())
        assertEquals(original.sourceSha256, File(ctx.filesDir, original.sourceRelativePath).productPdfSha256())
        runBlocking {
            assertEquals(proof, repo.evidenceForPhoto(original.id))
            assertNull(repo.evidenceForPhoto(copy.id))
            assertEquals(setOf(original.id), repo.quickCaptureIds())
            val scratch = File.createTempFile("gallery-share-", ".jpg", ctx.cacheDir)
            files += scratch
            var shared = false
            repo.sealSharingPhoto(copy, scratch) {
                assertArrayEquals(file.readBytes(), it.readBytes())
                shared = true
            }
            assertTrue(shared)
            val report = repo.createReportFromSelection("Gambar", listOf(GallerySelection(copy.id)))
            assertTrue(copy.id in repo.preStampedPhotoIdsForReport(report))
            val snapshot = repo.photosForReport(report)
            val row = PdfEvidenceRows.build(snapshot, emptyMap()).getJSONObject(0)
            assertEquals("ANNOTATION", row.getString("origin"))
            assertEquals("ANNOTATION", row.getString("state"))
            assertEquals("", row.getString("signatureBase64"))
            val output = repo.exportBitmapForPdf(snapshot.single(), 1600)
            val check = checkNotNull(repo.previewBitmap(copy, 1600))
            try { assertTrue(output.sameAs(check)) } finally { output.recycle(); check.recycle() }
            val old = repo.loadPhotoWatermarkSettings(QUICK_PHOTO_ID)
            repo.updatePhotoWatermarkSettings(QUICK_PHOTO_ID, old.config, false, false, false)
            assertEquals("GPS_REVOKED", repo.evidenceForPhoto(original.id)?.state)
            assertTrue(runCatching { repo.annotationFrame(original).recycle() }.isFailure)
            assertEquals(copy.sourceSha256, file.productPdfSha256())
            file.appendBytes(byteArrayOf(0x01))
            assertNull(repo.previewBitmap(copy, 1600))
            assertTrue(runCatching { repo.exportBitmapForPdf(snapshot.single(), 1600).recycle() }.isFailure)
        }
    }

    @Test fun reviewPairsCorrectOrderAndBlockLinkedDeletion() {
        val first = runBlocking { ownPhoto(Color.rgb(21, 95, 160)) }
        val second = runBlocking { ownPhoto(Color.rgb(53, 164, 81)) }
        val result = AtomicReference<List<GallerySelection>>()
        ui.setContent {
            MaterialTheme {
                if (visible.value) BetaPhotoGallery(
                    photos = listOf(first, second), photoRepository = repo, database = db,
                    onImport = {}, onCamera = {}, onShare = {},
                    onCreateProfessionalReport = { request ->
                        val selection = requireNotNull(request.selections)
                        val design = request.options
                        check(design.templateId == "builtin.auto.pair")
                        assertEquals("pair.large", design.designId)
                        assertEquals(ReportGrid.PAIR_3, ReportDesignCatalog.grid(design))
                        result.set(selection)
                    },
                )
            }
        }
        tap("gallery-options")
        tap("gallery-select-all")
        tap("beta-create-report")
        continuePastReportGuideIfShown(ui)
        tap("auto-design")
        tap("gallery-family-COMPARISON")
        tap("design-card-pair.large")
        ready("design-preview-page")
        tap("design-preview-zoom-in")
        tap("design-preview-fit")
        tap("design-preview-next")
        tap("design-preview-previous")
        tap("design-grid-open")
        ui.onNodeWithTag("design-grid-PAIR_3").performScrollTo().performClick()
        ui.onNodeWithTag("design-grid-done").performScrollTo().performClick()
        ready("design-preview-page")
        tap("design-use")
        ui.onNodeWithTag("auto-title").performScrollTo().performTextReplacement("Perbandingan")
        // Back from trying another family must keep the confirmed design and the typed title.
        tap("auto-design")
        tap("gallery-family-GENERAL")
        tap("design-back")
        tap("design-back")
        ui.onNodeWithTag("auto-title").assertTextContains("Perbandingan")
        ui.onNodeWithTag("beta-editor-list").performScrollToKey(second.id)
        tap("beta-move-up-" + second.id)
        tap("gallery-check-pairs")
        tap("gallery-confirm-pairs")
        tap("beta-preview")
        ui.waitUntil(15_000L) { result.get() != null }
        val selections = checkNotNull(result.get())
        assertEquals(listOf(second.id, first.id), selections.map { it.photoId })
        assertEquals(listOf("BEFORE", "AFTER"), selections.map { it.categoryId })
        assertNotNull(selections.first().pairId)
        assertEquals(selections.first().pairId, selections.last().pairId)
        runBlocking {
            val reports = ReportRepository(db.reportDao(), PreferenceActiveReportStore(ctx, "gallery-test-$token"))
            val report = reports.createDraft(
                reports.createProject("QA").id, BuiltInTemplates.all.single { it.id == "builtin.cleaning" },
                "QA", "2026-12-12", "QA", null,
            )
            repo.attachGalleryPhotos(report.id, selections)
            assertEquals(selections.map { it.pairId }, repo.photosForReport(report.id).map { it.pairId })
            val trash = GalleryTrash(db, ctx.filesDir)
            assertTrue(runCatching { trash.move(listOf(first.id)) }.isFailure)
            assertTrue(trash.entries().isEmpty())
            assertEquals(2, repo.galleryPhotos().size)
        }
    }

    @Test fun changingGridShowsActualDraftBeforeAnySaveOrExport() {
        val jobs = AutoLaporRepository(db)
        val job = runBlocking {
            val photo = ownPhoto(Color.rgb(11, 121, 99))
            val id = jobs.start("general", title = "Draf asli")
            jobs.attach(id, "PROCESS", listOf(GallerySelection(photo.id, "Panel timur")))
            jobs.watch(id).first()
        }
        val profile = runBlocking { jobs.state.first().profile }
        ui.setContent {
            MaterialTheme {
                if (visible.value) AutoWorkInfo(jobs, job, repo, profile) { visible.value = false }
            }
        }
        ui.onNodeWithTag("auto-info-title").performScrollTo().performTextReplacement("Belum disimpan")
        ui.onNodeWithTag("auto-doc-design").performScrollTo().performClick()
        ready("design-card-doc.full", scrollDesign = "doc.full")
        ui.onNodeWithTag("design-card-doc.full").performClick()
        ready("design-preview-page")
        tap("design-grid-open")
        ui.onNodeWithTag("design-grid-SIDE_BY_SIDE").performScrollTo().performClick()
        ui.onNodeWithTag("design-grid-done").performScrollTo().performClick()
        tap("design-use")
        ready("draft-preview-page")
        ui.onNodeWithText("Preview · Draf").assertIsDisplayed()
        ui.onNodeWithTag("design-subtitle").assertTextEquals("Belum disimpan")
        ui.onNodeWithTag("preview-primary-action").assertDoesNotExist()
        tap("draft-preview-zoom-in")
        tap("draft-preview-fit")
        tap("design-back")
        runBlocking {
            val unchanged = jobs.watch(job.report.id).first()
            assertEquals(job.report, unchanged.report)
            assertEquals(job.photos, unchanged.photos)
            assertTrue(unchanged.active)
        }
        tap("auto-info-save")
        ui.waitUntil(20_000L) { !visible.value }
        runBlocking {
            val saved = jobs.watch(job.report.id).first()
            assertEquals("Belum disimpan", saved.report.title)
            assertEquals("doc.full", saved.options.designId)
            assertEquals(ReportGrid.SIDE_BY_SIDE, ReportDesignCatalog.grid(saved.options))
            assertEquals(job.photos, saved.photos)
            assertEquals(job.report.revision + 1, saved.report.revision)
            assertTrue(saved.active)
        }
    }

    @Test fun largeGalleryKeepsSelectionAcrossScrollFilterAndLongPress() {
        val quick = runBlocking { ownPhoto(Color.rgb(52, 88, 95)) }
        val original = File(ctx.filesDir, quick.sourceRelativePath)
        val photos = runBlocking {
            db.withTransaction {
                val dao = db.photoDao()
                val start = dao.nextSortOrder(QUICK_PHOTO_ID)
                repeat(180) { i ->
                    val id = UUID.randomUUID().toString()
                    val rel = "photos/$QUICK_PHOTO_ID/$id.jpg"
                    val file = File(ctx.filesDir, rel)
                    original.copyTo(file)
                    files += file
                    dao.insertAsset(quick.copy(
                        id = id, sourceRelativePath = rel, sourceKind = "PICKER_IMPORT",
                        importedAtEpochMs = quick.importedAtEpochMs - 1000L * (i + 1),
                        captureTimeUtcEpochMs = null, sortOrder = start + i,
                    ))
                }
            }
            repo.galleryPhotos()
        }
        assertEquals(181, photos.size)
        val last = photos.last()
        val started = android.os.SystemClock.elapsedRealtime()
        ui.setContent {
            MaterialTheme {
                if (visible.value) BetaPhotoGallery(
                    photos = photos, photoRepository = repo, database = db, onImport = {}, onCamera = {},
                    onShare = {}, onCreateProfessionalReport = { error("Unexpected commit while reviewing selection") },
                )
            }
        }
        val firstTag = "beta-photo-" + quick.id
        val lastTag = "beta-photo-" + last.id
        tap(firstTag)
        ui.onNodeWithTag("beta-grid").performScrollToKey(last.id)
        tap(lastTag)
        ui.onNodeWithTag(lastTag).assertIsOn()
        ui.onNodeWithTag("beta-grid").performScrollToKey(quick.id)
        ui.onNodeWithTag(firstTag).assertIsOn()
        android.util.Log.i("FotoLaporGalleryQA", "181 synthetic rows, scroll edges and two selections ms=" +
            (android.os.SystemClock.elapsedRealtime() - started))
        tap("gallery-filter-QUICK")
        ready(firstTag)
        ui.onNodeWithTag(firstTag).assertIsOn()
        ui.onNodeWithTag(lastTag).assertDoesNotExist()
        ui.onNodeWithTag(firstTag).performTouchInput { longClick(center) }
        tap("gallery-close-viewer")
        tap("beta-create-report")
        continuePastReportGuideIfShown(ui)
        ready("beta-editor-list")
        ui.onNodeWithTag("beta-editor-list").performScrollToKey(last.id)
        ui.onNodeWithTag("beta-order-" + last.id).assertExists()
    }
}
