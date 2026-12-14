package com.fotolapor.poc.report

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.TemplatePagePreviewRenderer
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.layout.LayoutTextStyle
import com.fotolapor.poc.report.data.ReportDensity
import com.fotolapor.poc.report.data.ReportLayoutOptions
import com.fotolapor.poc.report.data.ReportPiece
import com.fotolapor.poc.report.data.show
import com.fotolapor.poc.report.data.withDisplay
import com.fotolapor.poc.layout.LayoutPlan
import com.fotolapor.poc.layout.renderedBounds
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigJson
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import com.fotolapor.poc.report.data.PhotoPlacementJson
import com.fotolapor.poc.report.data.PhotoPlacementV1
import com.fotolapor.poc.report.data.AutoLaporSnapshot
import com.fotolapor.poc.report.data.INSPECTION_FORMAT
import com.fotolapor.poc.report.data.INSPECTION_STAGES
import com.fotolapor.poc.report.data.PAIR_FORMAT
import com.fotolapor.poc.report.data.ReportDesignCatalog
import com.fotolapor.poc.report.data.ReportGrid
import com.fotolapor.poc.report.data.PAIR_STAGES
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.PhotoRepository
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportDraft
import com.fotolapor.poc.report.data.ReportRepository
import com.fotolapor.poc.report.data.SERVICE_STAGES
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.UUID

/** Real Android PdfDocument + PdfRenderer. Repeated CC0 fixtures are examples, not a real customer job. */
@RunWith(AndroidJUnit4::class)
class AutoLaporPdfInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val run = UUID.randomUUID().toString()
    private val databaseName = "auto-report-$run.db"
    private val snapshotDirectory = File(context.cacheDir, "auto-jobs-$run")
    private val store = ProductPdfExportJobStore(snapshotDirectory)
    private val ids = mutableListOf<String>()
    private lateinit var db: ReportDatabase
    private lateinit var exporter: ProductPdfExporter
    private val output by lazy { requireNotNull(context.getExternalFilesDir("autolapor-pdf-qa")) }

    @Before fun prepare() {
        db = ReportDatabase.open(context, databaseName)
        exporter = ProductPdfExporter(context, ReportRepository(db.reportDao(),
            PreferenceActiveReportStore(context, "auto-active-$run")), PhotoRepository(db, context.filesDir))
        assertTrue(output.isDirectory || output.mkdirs())
    }

    @After fun release() {
        db.close()
        context.deleteDatabase(databaseName)
        ids.forEach { id ->
            File(context.filesDir, "reports/$id").deleteRecursively()
            File(context.cacheDir, "fotolapor-exports/$id").deleteRecursively()
        }
        snapshotDirectory.deleteRecursively()
    }

    private fun logo(): String {
        val b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(b)
        val ink = Paint(Paint.ANTI_ALIAS_FLAG)
        ink.color = Color.rgb(21, 75, 63)
        canvas.drawCircle(48f, 48f, 47f, ink)
        ink.color = Color.WHITE
        ink.strokeWidth = 7f
        canvas.drawLine(23f, 51f, 40f, 68f, ink)
        canvas.drawLine(40f, 68f, 73f, 28f, ink)
        val stream = ByteArrayOutputStream()
        assertTrue(b.compress(Bitmap.CompressFormat.PNG, 100, stream))
        b.recycle()
        return Base64.encodeToString(stream.toByteArray(), Base64.NO_WRAP)
    }

    private fun brand() = AutoLaporSnapshot(
        company = "Lintas Teknik", phone = "0800 000 000", email = "teknisi@example.org",
        customer = "Wisma Sore", address = "Palembang, Sumatera Selatan", accentHex = "#C6682D",
        logoPngBase64 = logo(), footerNote = "Simulasi untuk tinjauan tata letak. Foto ilustrasi CC0.",
    )

    private data class Shot(
        val asset: Int, val caption: String, val category: String = "PROCESS", val pair: String? = null,
    )
    private val fixtures = listOf("hvac-repair.jpg", "hvac-technician-960.jpg",
        "electric-meter-960.jpg", "electric-meter-installation-960.jpg")

    private fun sha(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(32_768)
            while (true) {
                val bytes = input.read(buffer)
                if (bytes < 0) break
                digest.update(buffer, 0, bytes)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun source(id: String, i: Int, shot: Shot, stress: Boolean): PhotoEntity {
        val path = "reports/$id/sources/f$i.jpg"
        val file = File(context.filesDir, path)
        requireNotNull(file.parentFile).mkdirs()
        InstrumentationRegistry.getInstrumentation().context.assets.open("realistic/" + fixtures[shot.asset]).use { input ->
            file.outputStream().use { out ->
                if (stress) {
                    // Test pagination and memory independently from the full resolution visual suite.
                    val bitmap = requireNotNull(BitmapFactory.decodeStream(input, null, BitmapFactory.Options().apply {
                        inSampleSize = 4
                    }))
                    assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out))
                    bitmap.recycle()
                } else input.copyTo(out)
            }
        }
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, size)
        return PhotoEntity(
            id = "photo-$i", reportId = id, sourceRelativePath = path, sourceKind = "PICKER_IMPORT",
            sourceSha256 = sha(file), mimeType = "image/jpeg", byteSize = file.length(),
            pixelWidth = size.outWidth, pixelHeight = size.outHeight, captureTimeUtcEpochMs = null,
            importedAtEpochMs = 1_797_066_000_000L + i, orientationDegrees = 0,
            sortOrder = i, processingStatus = "DERIVATIVE_READY", categoryId = shot.category,
            caption = shot.caption, pairId = shot.pair, layoutPlacementJson = PhotoPlacementJson.encode(PhotoPlacementV1()),
        )
    }

    private fun verifyRendered(file: File, plan: LayoutPlan): Int {
        var checked = 0
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                assertEquals(plan.pages.size, renderer.pageCount)
                plan.pages.forEachIndexed { index, expected ->
                    renderer.openPage(index).use { page ->
                        assertEquals(expected.widthPoints.toInt(), page.width)
                        assertEquals(expected.heightPoints.toInt(), page.height)
                        val pixels = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                        pixels.eraseColor(Color.WHITE)
                        page.render(pixels, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        for (frame in expected.elements.filterIsInstance<LayoutElement.Photo>()) {
                            val b = frame.renderedBounds()
                            var low = 255
                            var high = 0
                            for (i in 1..17) for (j in 1..17) {
                                val pixel = pixels.getPixel((b.left + i * (b.right - b.left) / 18f).toInt(),
                                    (b.top + j * (b.bottom - b.top) / 18f).toInt())
                                val brightness = (Color.red(pixel) + Color.green(pixel) + Color.blue(pixel)) / 3
                                low = minOf(low, brightness)
                                high = maxOf(high, brightness)
                            }
                            assertTrue("Blank photo ${frame.photo.id} on page ${index + 1}", high - low > 25)
                            checked++
                        }
                        if (index == 0 && expected.elements.any { it is LayoutElement.Image }) {
                            val logo = expected.elements.filterIsInstance<LayoutElement.Image>().single().bounds
                            val pixel = pixels.getPixel((logo.left + 21f).toInt(), (logo.top + 8f).toInt())
                            assertTrue("Missing logo in exported PDF", Color.green(pixel) > Color.red(pixel) + 20)
                        }
                        pixels.recycle()
                    }
                }
            }
        }
        return checked
    }

    /** Save the real preview canvas next to Android's PDF, not a screenshot of a mock layout. */
    private fun savePreview(name: String, plan: LayoutPlan, sources: List<PhotoEntity>) {
        val page = plan.pages.first()
        val images = page.elements.filterIsInstance<LayoutElement.Image>().associate {
            it.partName to requireNotNull(BitmapFactory.decodeByteArray(it.bytes, 0, it.bytes.size))
        }
        val photos = page.elements.filterIsInstance<LayoutElement.Photo>().associate { frame ->
            val file = File(context.filesDir, sources.single { it.id == frame.photo.id }.sourceRelativePath)
            val bitmap = BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = 2 })
            frame.photo.id to requireNotNull(bitmap)
        }
        val pixels = Bitmap.createBitmap(page.widthPoints.toInt() * 2, page.heightPoints.toInt() * 2,
            Bitmap.Config.ARGB_8888)
        try {
            TemplatePagePreviewRenderer.draw(Canvas(pixels), page, 2f, 2f, images, photos, 0, plan.pages.size)
            File(output, "$name-preview.png").outputStream().use {
                assertTrue(pixels.compress(Bitmap.CompressFormat.PNG, 100, it))
            }
        } finally {
            pixels.recycle()
            photos.values.forEach { it.recycle() }
            images.values.forEach { it.recycle() }
        }
    }

    private suspend fun render(
        name: String,
        options: AutoLaporSnapshot,
        title: String,
        shots: List<Shot>,
        stress: Boolean = false,
        saveFirstPreview: Boolean = false,
        sameInput: Boolean = false,
    ): Long {
        val id = "auto-" + UUID.randomUUID()
        ids += id
        val template = BuiltInTemplates.auto.single { it.id == options.templateId }
        val watermark = ReportPhotoWatermarkConfigV1()
        val report = ReportDraft(
            id = id, templateId = template.id, templateSchemaVersion = template.schemaVersion,
            templateContentRevision = template.contentRevision, templateDefinitionSha256 = template.sha256,
            templateName = template.name, title = title, jobDate = "2026-12-12", staffName = "Adi",
            locationText = "Gedung Barat", status = "DRAFT", createdAtEpochMs = 1_797_066_000_000L,
            updatedAtEpochMs = 1_797_066_001_000L, revision = 2, deleteState = "ACTIVE",
            photoWatermarkConfigJson = ReportPhotoWatermarkConfigJson.encode(watermark),
            notes = if (sameInput || options.templateId == INSPECTION_FORMAT) "Pemeriksaan lanjutan perlu dijadwalkan." else "",
            autoLaporJson = options.encode(),
        )
        val sources = shots.mapIndexed { i, shot -> source(id, i, shot, stress) }
        val start = SystemClock.elapsedRealtime()
        val placements = sources.associate { it.id to PhotoPlacementV1() }
        val initial = ReportPreviewCompiler.compile(report, sources, watermark, placements)
        assertFalse("Preview blocked: ${initial.blockingError}", initial.isBlocking)
        val warnings = initial.warnings.map { it.id }
        val snapshot = ProductPdfExportRequestSnapshot.capture(report, initial, sources, warnings)
        val job = UUID.randomUUID().toString()
        val snapshotDigest = store.saveSnapshot(job, snapshot)
        val frozen = store.loadSnapshot(job, snapshotDigest)
        assertEquals(snapshot, frozen)
        assertEquals(options.quality.maxImageEdgePixels, frozen.maxImageEdgePixels)
        val current = frozen.compile()
        val plan = requireNotNull(current.plan)
        val initialPlan = requireNotNull(initial.plan)
        assertEquals(initialPlan.pages.map { it.elements.map { element -> element.bounds } },
            plan.pages.map { it.elements.map { element -> element.bounds } })
        assertEquals(shots.size, plan.pages.sumOf { p -> p.elements.count { it is LayoutElement.Photo } })
        val printed = plan.pages.flatMap { it.elements.filterIsInstance<LayoutElement.Text>() }
            .joinToString(" ") { it.text }
        assertTrue(name, title in printed)
        assertEquals(name, options.show(ReportPiece.BRAND), options.company in printed)
        assertEquals(name, options.show(ReportPiece.BRAND), plan.pages.first().elements.any { it is LayoutElement.Image })
        assertEquals(name, options.show(ReportPiece.CUSTOMER), options.customer in printed)
        assertEquals(name, options.show(ReportPiece.CONTACT), options.phone in printed)
        if (!options.show(ReportPiece.CAPTION) || (shots.all { it.caption.isBlank() } && report.notes.isNullOrBlank())) {
            assertTrue(name, plan.pages.none { page ->
                page.elements.any { it is LayoutElement.Text && it.style == LayoutTextStyle.CAPTION }
            })
        }
        if (saveFirstPreview) savePreview(name, initialPlan, sources)
        assertEquals(name, sources.map { it.id }.sorted(),
            plan.pages.flatMap { it.elements.filterIsInstance<LayoutElement.Photo>() }.map { it.photo.id }.sorted())
        for (page in plan.pages) {
            val elements = page.elements.filterNot { it is LayoutElement.Box }
            for (entry in elements) {
                val a = entry.bounds
                assertTrue(name, a.top >= 0f && a.bottom <= page.footer.top && a.left >= 0f && a.right <= page.widthPoints)
                assertFalse("$name: overlap at $a", elements.any {
                    val b = it.bounds
                    it !== entry && a.top < b.bottom - 0.02f && a.bottom > b.top + 0.02f &&
                        a.left < b.right - 0.02f && a.right > b.left + 0.02f
                })
                if (entry is LayoutElement.Photo) {
                    if (saveFirstPreview) {
                        assertTrue("$name: stamp omitted", entry.drawReportWatermark && entry.watermarkLines.isNotEmpty())
                    }
                    val b = entry.renderedBounds()
                    assertEquals(name, entry.photo.widthPixels.toFloat() / entry.photo.heightPixels,
                        (b.right - b.left) / (b.bottom - b.top), 0.001f)
                }
            }
        }
        if (options.templateId == PAIR_FORMAT && options.designId.isEmpty()) {
            val firstRow = plan.pages.first().elements.filterIsInstance<LayoutElement.Photo>()
            assertEquals(listOf("BEFORE", "AFTER"), firstRow.map { it.photo.category })
            assertEquals("pair1", firstRow.first().photo.pairId)
            assertTrue("Foto tambahan" in printed)
        }
        if (options.designId.isNotEmpty()) {
            val design = ReportDesignCatalog.resolve(options)
            val count = plan.pages.first().elements.count { it is LayoutElement.Photo }
            // Expected IDs come from fixture inputs, not from the renderer under test.
            val unmatched = shots.mapIndexedNotNull { index, shot ->
                if (options.templateId == PAIR_FORMAT && shot.category in PAIR_STAGES &&
                    (shot.pair == null || shot.pair == "terbuka")) "photo-$index" else null
            }.toSet()
            assertEquals(name, minOf(options.photosPerPage, shots.size - unmatched.size), count)
            if (shots.any { it.caption.endsWith("AkhirCatatan") }) {
                assertEquals("$name: long caption marker visibility", options.show(ReportPiece.CAPTION),
                    "AkhirCatatan" in printed)
            }
            if (options.templateId == PAIR_FORMAT) {
                val paired = plan.pages.flatMap { page ->
                    val photos = page.elements.filterIsInstance<LayoutElement.Photo>()
                    photos.filterNot { it.photo.id in unmatched }.chunked(2).map { pair ->
                        assertEquals(listOf("BEFORE", "AFTER"), pair.map { it.photo.category })
                        assertEquals(pair.first().photo.pairId, pair.last().photo.pairId)
                        val (a, b) = pair.map { it.bounds }
                        if (design.id == "pair.vertical" && options.gridId == ReportGrid.PAIR_1.name) {
                            assertTrue(a.bottom < b.top)
                        } else {
                            assertTrue(a.right < b.left)
                            assertEquals(a.top, b.top, 0.01f)
                        }
                        pair.first().photo.pairId
                    }
                }
                assertEquals(shots.mapNotNull { it.pair }.filterNot { it == "terbuka" }.distinct(), paired)
                assertEquals(unmatched, plan.comparisonOverflowPhotoIds.toSet())
                assertEquals(unmatched.size, plan.comparisonOverflowPhotoIds.size)
                if (unmatched.isNotEmpty()) {
                    assertTrue("Belum berpasangan" in printed)
                }
            }
            val alternate = design.grids.first { it.name != options.gridId }
            val other = ReportDesignCatalog.forFamily(options.templateId).first { it != design }
            for (changed in listOf(
                ReportDesignCatalog.apply(options, design, alternate),
                ReportDesignCatalog.apply(options, other, ReportDesignCatalog.grid(options)),
                options.withDisplay((options.layout ?: ReportLayoutOptions()).copy(
                    adaptive = options.layout?.adaptive == false)),
            )) {
                val afterEdit = report.copy(autoLaporJson = changed.encode())
                assertTrue("Stale draft accepted: $name", runCatching {
                    ProductPdfExportRequestSnapshot.capture(afterEdit, initial, sources, warnings)
                }.isFailure)
                val recompiled = ReportPreviewCompiler.compile(afterEdit, sources, watermark, placements)
                assertFalse("Grid edit blocked: " + recompiled.blockingError, recompiled.isBlocking)
                assertEquals(changed.encode(), recompiled.snapshot.autoLaporJson)
            }
        }
        if (!stress) {
            val replacement = report.copy(autoLaporJson = options.copy(company = "Berubah").encode())
            assertTrue(runCatching {
                ProductPdfExportRequestSnapshot.capture(replacement, initial, sources, warnings)
            }.isFailure)
            assertTrue(ReportPreviewCompiler.compile(report.copy(autoLaporJson = "{"), sources, watermark, placements).isBlocking)
            assertTrue(runCatching { frozen.copy(maxImageEdgePixels = 999).validateReference() }.isFailure)
            assertTrue(runCatching { ProductPdfExportSnapshot.create(current,
                sources.mapIndexed { i, photo -> if (i == 0) photo.copy(caption = "Diganti") else photo }) }.isFailure)
        }
        val result = exporter.exportFrozen(current, sources, frozen.maxImageEdgePixels) { _, _ -> }
        val elapsed = SystemClock.elapsedRealtime() - start
        assertTrue(result.file.isFile && result.byteCount > 0L)
        val count = verifyRendered(result.file, plan)
        assertEquals(shots.size, count)
        sources.forEach { assertEquals(it.sourceSha256, sha(File(context.filesDir, it.sourceRelativePath))) }
        val digest = sha(result.file)
        val copy = result.file.copyTo(File(output, "$name.pdf"), overwrite = true)
        assertEquals(digest, sha(copy))
        File(output, "$name.txt").writeText(
            "CC0 illustration, Android API ${android.os.Build.VERSION.SDK_INT}\n" +
                "template=${options.templateId}\nquality=${options.quality}\n" +
                "design=${options.designId}\ngrid=${options.gridId}\n" +
                "display=${options.layout?.encode()}\n" +
                "photos=$count\nper_page=${options.photosPerPage}\npages=${result.pageCount}\n" +
                "input_sampling=${if (stress) "1/4" else "original"}\n" +
                "bytes=${result.byteCount}\ncompile_snapshot_export_ms=$elapsed\n" +
                "snapshot_sha256=$snapshotDigest\npdf_sha256=$digest\n" +
                "source_sha256_unchanged=true\nrendered_slots_checked=$count\n" +
                plan.pages.mapIndexed { index, p ->
                    "page_${index + 1}=" + p.elements.filterIsInstance<LayoutElement.Photo>()
                        .joinToString(",") { "${it.photo.id}:${it.photo.category}" }
                }.joinToString("\n"),
        )
        assertTrue(result.file.delete())
        return result.byteCount
    }

    /** Native samples for visual review, not simulated composition diagrams. */
    @Test fun everyReportDesignExportsThroughTheFrozenPreview() = runBlocking(Dispatchers.IO) {
        val base = brand()
        val pairTitles = listOf("Pipa pendingin", "Panel meter", "Unit luar", "Instalasi")
        fun pairs(n: Int): List<Shot> = List(n) { index ->
            val label = pairTitles[index % pairTitles.size]
            // Explicit ids, intentionally supplied after then before.
            listOf(
                Shot((index * 2 + 1) % 4, "$label: tampak akhir.", "AFTER", "p$index"),
                Shot(index * 2 % 4, "$label: tampak awal.", "BEFORE", "p$index"),
            )
        }.flatten()
        val work = listOf(
            "Sambungan unit dalam.", "Pemeriksaan sisi luar.", "Meter di lantai dua.", "Panel listrik.",
            "Pipa pendingin.", "Unit pendingin atap.", "Meter di lantai tiga.", "Pemasangan panel.",
        )
        val long = "Ruang servis sisi barat, jalur pipa di atas pintu masuk. ".repeat(6) + "AkhirCatatan"
        for (design in ReportDesignCatalog.all) {
            val options = ReportDesignCatalog.apply(base, design)
            assertEquals(options, AutoLaporSnapshot.decode(options.encode()))
            val title = when (design.templateId) {
                PAIR_FORMAT -> "Perbandingan kondisi"
                INSPECTION_FORMAT -> "Inspeksi fasilitas"
                else -> "Dokumentasi gedung"
            }
            val n = options.photosPerPage
            val shots = when (design.templateId) {
                PAIR_FORMAT -> pairs(n / 2 + 1).toMutableList().apply {
                    this[n] = this[n].copy(caption = long)
                    this[n + 1] = this[n + 1].copy(caption = "")
                }
                else -> List(n + 2) { i ->
                    val stage = if (design.templateId == INSPECTION_FORMAT)
                        listOf("BEFORE", "PROCESS", "AFTER")[i % 3] else "PROCESS"
                    Shot(i % 4, when (i) { n -> long; n + 1 -> ""; else -> work[i] }, stage)
                }
            }
            render("catalog-${design.id}", options, title, shots)
        }
        val compact = ReportDesignCatalog.all.first { it.id == "pair.multi" }
        for (grid in compact.grids) {
            val options = ReportDesignCatalog.apply(base, compact, grid)
            render("grid-pair-${grid.count / 2}", options, "Panel dan unit AC", pairs(grid.count / 2) +
                Shot(1, "Bagian belum lengkap.", "BEFORE", "terbuka"))
        }
        val byPhoto = ReportDesignCatalog.all.first { it.id == "doc.classic" }
        for (grid in byPhoto.grids) {
            val options = ReportDesignCatalog.apply(base, byPhoto, grid)
            render("grid-doc-${grid.name}", options, "Ruang servis", List(grid.count) { Shot(it % 4, work[it % work.size]) })
        }
        assertEquals(base, AutoLaporSnapshot.decode(base.encode()))
        assertTrue(base.encode().startsWith("{\"version\":1,"))
        assertFalse(base.encode().contains("\"grid\""))
    }

    /** Identical source order, text, title and identity for all eighteen designs.
     * Only the semantic family assigns its own stage labels and explicit pair IDs. */
    @Test fun compareTheSameEightPhotosAcrossEveryPublishedDesign() = runBlocking(Dispatchers.IO) {
        val base = brand()
        val captions = listOf("Pipa di unit dalam.", "Kondisi unit luar.", "Posisi awal meter.", "Panel di ruang utama.",
            "Sambungan pipa.", "Kabel kipas.", "Pengukuran arus.", "Pemeriksaan akhir.")
        for (design in ReportDesignCatalog.all) {
            val options = ReportDesignCatalog.apply(base, design)
            val shots = captions.mapIndexed { index, text ->
                when (design.templateId) {
                    PAIR_FORMAT -> Shot(index % 4, text, if (index % 2 == 0) "BEFORE" else "AFTER", "p${index / 2}")
                    INSPECTION_FORMAT -> Shot(index % 4, text, when (index) {
                        0, 1 -> "BEFORE"
                        6, 7 -> "AFTER"
                        else -> "PROCESS"
                    })
                    else -> Shot(index % 4, text)
                }
            }
            render("same-${design.id}", options, "Pemeriksaan fasilitas", shots, sameInput = true)
        }
    }

    @Test fun denseFixedAdaptiveVisibilityAndUnbalancedSidesExportRealPreviews() = runBlocking(Dispatchers.IO) {
        val base = brand()
        val title = "Pemeriksaan fasilitas"
        val classic = ReportDesignCatalog.all.single { it.id == "doc.classic" }
        val compact = ReportDesignCatalog.all.single { it.id == "pair.multi" }
        val titles = ReportLayoutOptions(hidden = ReportPiece.entries.toSet())
        val full = ReportLayoutOptions(ReportDensity.COMPACT, false)
        val dense = ReportDesignCatalog.apply(base, classic, ReportGrid.SIXTEEN)
        val shots = List(16) { i ->
            val caption = if (i == 12) "Catatan teknisi untuk lokasi ke-13. ".repeat(6) + "AkhirCatatan"
                else "Titik ${i + 1}"
            Shot(i % 4, caption)
        }
        render("dense-visible", dense.withDisplay(full), title, shots, saveFirstPreview = true)
        render("dense-empty", dense.withDisplay(full), title, shots.map { it.copy(caption = "") },
            saveFirstPreview = true)
        render("dense-hidden", dense.withDisplay(titles), title, shots, saveFirstPreview = true)
        val partial = ReportDesignCatalog.apply(base, classic, ReportGrid.FOUR)
        for (adaptive in listOf(true, false)) {
            val id = if (adaptive) "adaptive" else "fixed"
            render("partial-$id", partial.withDisplay(ReportLayoutOptions(adaptive = adaptive)),
                title, shots.take(1), saveFirstPreview = true)
        }
        val pairs = ReportDesignCatalog.apply(base, compact, ReportGrid.PAIR_6).withDisplay(titles)
        for (side in PAIR_STAGES.keys) {
            val combined = List(12) { i ->
                Shot(i % 4, "Titik ${i + 1}", if (i % 2 == 0) "BEFORE" else "AFTER", "p${i / 2}")
            } + List(2) { Shot(it % 4, "Titik tambahan", side, "terbuka") }
            val key = if (side == "BEFORE") "8-6" else "6-8"
            render("unbalanced-$key", pairs, title, combined, saveFirstPreview = true)
        }
        val historical = partial.copy(layout = null)
        assertTrue(historical.encode().startsWith("{\"version\":2,"))
        assertEquals(historical, AutoLaporSnapshot.decode(historical.encode()))
        val valid = dense.encode()
        assertEquals(dense, AutoLaporSnapshot.decode(valid))
        for (broken in listOf(valid.replace("\"version\":3", "\"version\":2"),
            valid.replace("1|STANDARD", "1|BROKEN"), valid.replace("ADAPTIVE", "AUTO"))) {
            assertTrue(runCatching { AutoLaporSnapshot.decode(broken) }.isFailure)
        }
    }

    /** Normal gallery path: two extra shots have no pair ID, not even a duplicate malformed ID. */
    @Test fun ordinaryUnlinkedPhotosStayOnTheirOwnSideInRealExports() = runBlocking(Dispatchers.IO) {
        val design = ReportDesignCatalog.all.single { it.id == "pair.multi" }
        val options = ReportDesignCatalog.apply(brand(), design, ReportGrid.PAIR_6)
        for (side in PAIR_STAGES.keys) {
            val paired = List(12) { i ->
                Shot(i % 4, "Titik ${i / 2 + 1}", if (i % 2 == 0) "BEFORE" else "AFTER", "pair${i / 2}")
            }
            val extras = List(2) { index -> Shot(index, "Tambahan ${index + 1}", side, pair = null) }
            val key = if (side == "BEFORE") "8-6" else "6-8"
            render("unlinked-$key", options, "Pemeriksaan fasilitas", paired + extras, saveFirstPreview = true)
        }
    }

    @Test fun realDocumentsAndThreeOutputQualities() = runBlocking(Dispatchers.IO) {
        val base = brand()
        val hvac = listOf(
            Shot(1, "Pemeriksaan sisi luar unit pendingin.", "BEFORE"),
            Shot(0, "Teknisi memeriksa sambungan pipa.", "PROCESS"),
        )
        val lengths = listOf(PdfImageQuality.ECONOMY, PdfImageQuality.STANDARD, PdfImageQuality.HIGH)
            .map { quality ->
                render("service-${quality.preferenceValue}", base.copy(stages = SERVICE_STAGES, photosPerPage = 2,
                    quality = quality), "Perawatan unit AC", hvac)
            }
        assertTrue("Output sizes should respond to resolution: $lengths",
            lengths[0] < lengths[1] && lengths[1] < lengths[2])
        render("documentation", base.copy(photosPerPage = 1, showMetadata = false),
            "Pemeriksaan sambungan", listOf(Shot(0, "Titik sambungan pipa bagian dalam.")))
        render("comparison", base.copy(templateId = PAIR_FORMAT, stages = PAIR_STAGES,
            photosPerPage = 2, landscape = true), "Perbandingan kondisi", listOf(
                Shot(3, "Ilustrasi tahap akhir pemasangan.", "AFTER", "pair1"),
                Shot(2, "Ilustrasi pemeriksaan awal.", "BEFORE", "pair1"),
                Shot(0, "Foto tambahan: area sambungan unit AC."),
            ))
        render("inspection", base.copy(templateId = INSPECTION_FORMAT, stages = INSPECTION_STAGES),
            "Inspeksi fasilitas gedung", listOf(
                Shot(2, "Petugas memeriksa area meter listrik.", "BEFORE"),
                Shot(0, "Sambungan pipa perlu diperiksa kembali.", "PROCESS"),
                Shot(1, "Pengecekan unit luar pendingin.", "AFTER"),
                Shot(3, "Pemeriksaan pemasangan panel meter.", "AFTER"),
            ))
        render("pagination", base.copy(photosPerPage = 4, landscape = true), "Catatan lapangan",
            List(10) { i -> Shot(i % 4, if (i == 0)
                "Jalur pipa dan kondisi sambungan dicatat untuk kunjungan berikutnya. ".repeat(6) + "TitikAkhir"
                else "Dokumentasi titik ${i + 1}.") })
        Unit
    }

    @Test fun supportedWorkloadPagination() = runBlocking(Dispatchers.IO) {
        for (n in listOf(1, 10, 25, 50, 100)) {
            render("workload-$n", brand().copy(stages = SERVICE_STAGES), "Dokumentasi area kerja",
                List(n) { i ->
                    val stage = if (i < n * 3 / 10) "BEFORE" else if (i < n * 7 / 10) "PROCESS" else "AFTER"
                    Shot(i % 4, "Titik pengamatan ${i + 1}", stage)
                }, stress = true)
        }
    }
}
