package com.fotolapor.poc.report.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.report.ProductPdfExporter
import com.fotolapor.poc.report.ReportPreviewCompilation
import com.fotolapor.poc.report.ReportPreviewCompiler
import com.fotolapor.poc.report.StaleProductPreviewException
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigJson
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The grid changes but the number of photos stays two. Guard against comparing density alone.
 * Uses isolated, real Room rows; source bytes aren't needed to validate a preview revision.
 * AutoLaporPdfInstrumentedTest covers the subsequent native export with real fixture JPEGs. */
@RunWith(AndroidJUnit4::class)
class ReportGridPersistenceInstrumentedTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "grid-revision-" + UUID.randomUUID() + ".db"
    private var db = ReportDatabase.open(context, name)
    private var jobs = AutoLaporRepository(db)

    private fun reopen() {
        db.close()
        db = ReportDatabase.open(context, name)
        jobs = AutoLaporRepository(db)
    }

    @After fun tearDown() {
        db.close()
        context.deleteDatabase(name)
    }

    private fun compile(session: AutoLaporSession): ReportPreviewCompilation {
        val config = ReportPhotoWatermarkConfigJson.decode(session.report.photoWatermarkConfigJson)
        val placements = session.photos.associate { it.id to PhotoPlacementJson.decode(it.layoutPlacementJson) }
        val preview = ReportPreviewCompiler.compile(session.report, session.photos, config, placements)
        assertFalse("Preview failed: " + preview.blockingError, preview.isBlocking)
        return preview
    }

    private fun frames(preview: ReportPreviewCompilation) = requireNotNull(preview.plan)
        .pages.single().elements.filterIsInstance<LayoutElement.Photo>().map { it.bounds }

    private suspend fun verify(
        session: AutoLaporSession, preview: ReportPreviewCompilation, expectStale: Boolean = false,
    ) {
        val exporter = ProductPdfExporter(
            context, ReportRepository(db.reportDao(), PreferenceActiveReportStore(context, name)),
            PhotoRepository(db, context.filesDir),
        )
        val failure = runCatching { exporter.validateCurrentRevision(preview, session.photos) }.exceptionOrNull()
        if (expectStale) assertTrue("Expected stale preview; got $failure", failure is StaleProductPreviewException)
        else if (failure != null) throw failure
    }

    @Test fun sameDensityGridAndCaptionEditsSurviveReopenAndRejectPriorPreviews() = runBlocking(Dispatchers.IO) {
        val id = jobs.start("service", "Pemeriksaan unit")
        val initial = jobs.watch(id).first()
        val category = initial.options.stages.keys.first()
        repeat(2) { i ->
            val asset = PhotoEntity(
                id = "fixture-$i", reportId = id, sourceRelativePath = "reports/$id/sources/fixture-$i.jpg",
                sourceKind = "PICKER_IMPORT", sourceSha256 = i.toString().padStart(64, '0'),
                mimeType = "image/jpeg", byteSize = 128L, pixelWidth = 1200, pixelHeight = 800,
                captureTimeUtcEpochMs = null, importedAtEpochMs = 1_797_066_000_000L + i,
                orientationDegrees = 0, sortOrder = i, processingStatus = "DERIVATIVE_READY",
                categoryId = category, caption = "Kondisi $i", layoutPlacementJson = PhotoPlacementJson.encode(PhotoPlacementV1()),
            )
            assertTrue(db.photoDao().insert(asset) != -1L)
        }
        val design = ReportDesignCatalog.forFamily(initial.options.templateId).first()
        suspend fun save(current: AutoLaporSession, grid: ReportGrid) {
            val options = ReportDesignCatalog.apply(current.options, design, grid)
            jobs.updateInfo(id, current.report.revision, "Pemeriksaan unit", "Palembang", "", "Adi", options)
        }

        save(jobs.watch(id).first(), ReportGrid.STACKED)
        reopen()
        val stacked = jobs.watch(id).first()
        assertEquals(ReportGrid.STACKED, ReportDesignCatalog.grid(stacked.options))
        val vertical = compile(stacked)
        val (top, bottom) = frames(vertical)
        assertTrue(top.bottom < bottom.top)
        verify(stacked, vertical)

        save(stacked, ReportGrid.SIDE_BY_SIDE)
        reopen()
        val beside = jobs.watch(id).first()
        assertEquals(ReportGrid.SIDE_BY_SIDE, ReportDesignCatalog.grid(beside.options))
        assertEquals(stacked.options.photosPerPage, beside.options.photosPerPage)
        assertEquals(stacked.report.revision + 1, beside.report.revision)
        assertEquals(stacked.photos, beside.photos)
        assertTrue(runCatching { save(stacked, ReportGrid.STACKED) }.isFailure)
        val horizontal = compile(beside)
        val (left, right) = frames(horizontal)
        assertTrue(left.right < right.left)
        verify(stacked, vertical, expectStale = true)
        verify(beside, horizontal)

        jobs.updatePhoto(id, beside.report.revision, beside.photos.first().id, "Catatan revisi", category)
        reopen()
        val current = jobs.watch(id).first()
        assertEquals(beside.report.revision + 1, current.report.revision)
        assertEquals("Catatan revisi", current.photos.first().caption)
        assertEquals(beside.options, current.options)
        verify(beside, horizontal, expectStale = true)
        val original = compile(current)
        verify(current, original)
        val presentation = ReportLayoutOptions(ReportDensity.COMPACT, adaptive = false,
            hidden = setOf(ReportPiece.CAPTION, ReportPiece.STAFF))
        val formatted = current.options.withDisplay(presentation)
        jobs.updateInfo(id, current.report.revision, "Pemeriksaan unit", "Palembang", "", "Adi", formatted)
        reopen()
        val revised = jobs.watch(id).first()
        assertEquals(current.report.revision + 1, revised.report.revision)
        assertEquals(current.options.gridId, revised.options.gridId)
        assertEquals(presentation, revised.options.displayOptions())
        assertEquals(current.photos, revised.photos)
        val changed = compile(revised)
        val text = requireNotNull(changed.plan).pages.flatMap { it.elements.filterIsInstance<LayoutElement.Text>() }
            .joinToString(" ") { it.text }
        assertFalse("Catatan revisi" in text || "Adi" in text)
        assertTrue("Palembang" in text)
        verify(current, original, expectStale = true)
        verify(revised, changed)
    }
}
