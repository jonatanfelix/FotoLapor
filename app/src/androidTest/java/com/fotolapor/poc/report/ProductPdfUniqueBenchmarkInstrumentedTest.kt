package com.fotolapor.poc.report

import android.app.ActivityManager
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.StatFs
import android.os.SystemClock
import androidx.core.content.FileProvider
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.layout.LayoutPlan
import com.fotolapor.poc.layout.LayoutPage
import com.fotolapor.poc.layout.renderedBounds
import com.fotolapor.poc.report.data.LEGACY_PREVIOUS_REPORTS_PROJECT_ID
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.PhotoPlacementJson
import com.fotolapor.poc.report.data.PhotoPlacementV1
import com.fotolapor.poc.report.data.PhotoRepository
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.ProjectEntity
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportDraft
import com.fotolapor.poc.report.data.ReportEntity
import com.fotolapor.poc.report.data.ReportRepository
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigJson
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.random.Random

/** Host-driven, synthetic-only measurement of the exact product ProductPdfExporter path. */
@RunWith(AndroidJUnit4::class)
class ProductPdfUniqueBenchmarkInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val args get() = InstrumentationRegistry.getArguments()

    @Test
    fun runRequestedPhase() = runBlocking {
        assertEquals("The unique-photo benchmark is API 36 emulator-only.", 36, android.os.Build.VERSION.SDK_INT)
        val token = requireNotNull(args.getString("runToken"))
        require(token.matches(Regex("[0-9a-f]{32}"))) { "runToken must be 32 lowercase hexadecimal characters." }
        when (args.getString("phase")) {
            "prepare" -> prepareFixtures(token, args.getString("seed")?.toLongOrNull() ?: DEFAULT_SEED)
            "run" -> runCase(
                token = token,
                count = args.getString("count")?.toIntOrNull() ?: -1,
                qualityName = requireNotNull(args.getString("quality")),
            )
            "verify-source-provenance" -> verifySourceProvenance(token)
            "cleanup" -> cleanupFixtures(token)
            else -> error("Unsupported benchmark phase.")
        }
    }

    private fun prepareFixtures(token: String, seed: Long) {
        val internalRoot = internalRoot(token)
        require(!internalRoot.exists()) { "Run token already has fixture state; refusing to overwrite." }
        val availableBefore = StatFs(context.filesDir.absolutePath).availableBytes
        require(availableBefore >= MINIMUM_FIXTURE_FREE_BYTES) {
            "Refusing to generate fixtures with only $availableBefore bytes free; no storage was consumed."
        }
        val fixtureDirectory = File(internalRoot, "fixtures")
        check(fixtureDirectory.mkdirs()) { "Could not create synthetic fixture directory." }
        val manifest = JSONArray()
        val hashes = HashSet<String>()
        val random = Random(seed)
        try {
            val sourceAssets = REALISTIC_SOURCE_ASSETS.associateWith { assetName ->
                InstrumentationRegistry.getInstrumentation().context.assets.open("realistic/$assetName").use { it.readBytes() }
            }
            val sourceAssetHashes = sourceAssets.mapValues { (_, bytes) -> sha256(bytes) }
            repeat(FIXTURE_COUNT) { index ->
                val longEdge = 2_000 + (index % 6) * 400
                val shortEdge = 1_000 + ((index * 97) % 2_001)
                val landscape = index % 2 == 0
                val width = if (landscape) longEdge else shortEdge
                val height = if (landscape) shortEdge else longEdge
                val orientation = if (index % 11 == 0) 90 else 0
                val centerColor = Color.rgb(
                    (index + 17) % 256,
                    (index / 256 + 71) % 256,
                    (221 - index % 200),
                )
                val file = File(fixtureDirectory, "photo-${index.toString().padStart(3, '0')}.jpg")
                val sourceAsset = writeSyntheticJpeg(file, width, height, centerColor, index, random, sourceAssets)
                val digest = sha256(file)
                check(hashes.add(digest)) { "Synthetic fixture content was not unique at index $index." }
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                assertEquals(width, bounds.outWidth)
                assertEquals(height, bounds.outHeight)
                val centerRgb = readSampledCenter(file)
                val detail = index % 2 == 0
                val sampledColors = sampledDistinctColorCount(file)
                if (!detail) {
                    check(sampledColors < 256) {
                        "Smooth fixture $index is not distinguishable from detailed photos: sampled colors=$sampledColors."
                    }
                }
                manifest.put(
                    JSONObject()
                        .put("index", index)
                        .put("photoId", photoId(index))
                        .put("sourceRelativePath", file.relativeTo(context.filesDir).invariantSeparatorsPath)
                        .put("sha256", digest)
                        .put("bytes", file.length())
                        .put("rawWidth", width)
                        .put("rawHeight", height)
                        .put("orientationDegrees", orientation)
                        .put("orientedWidth", if (orientation == 90) height else width)
                        .put("orientedHeight", if (orientation == 90) width else height)
                        .put("landscape", (if (orientation == 90) height > width else width > height))
                        .put("centerRgb", centerRgb)
                        .put("detail", detail)
                        .put("sampledDistinctColorCount", sampledColors)
                        .put("sourceAsset", sourceAsset)
                        .put("sourceAssetSha256", sourceAssetHashes[sourceAsset].orEmpty()),
                )
            }
            assertEquals(FIXTURE_COUNT, hashes.size)
            val root = externalRoot(token)
            val fixtureManifest = JSONObject()
                .put("schemaVersion", 1)
                .put("seed", seed)
                .put("fixtureCount", FIXTURE_COUNT)
                .put("encoding", "JPEG quality 90; 150 unique crop/resolution variants from four attributed CC0 photos plus 150 smooth procedural panels; one target/source Bitmap at a time")
                .put("sourceAssetLicense", "CC0 1.0; exact local sources and SHA-256 in app/src/androidTest/assets/realistic/ATTRIBUTION.md")
                .put("sourceAssets", JSONArray(REALISTIC_SOURCE_ASSETS))
                .put("availableBytesBefore", availableBefore)
                .put("availableBytesAfter", StatFs(context.filesDir.absolutePath).availableBytes)
                .put("fixtures", manifest)
            writeTextAtomically(File(internalRoot, "fixture-manifest.json"), fixtureManifest.toString(2))
            writeTextAtomically(File(root, "fixture-manifest.json"), fixtureManifest.toString(2))
            verifySourceProvenance(token)
            writeTextAtomically(
                File(root, "fixture-generation.txt"),
                "seed=$seed\nfixtureCount=$FIXTURE_COUNT\nuniqueSha256=${hashes.size}\n" +
                    "api=${android.os.Build.VERSION.SDK_INT}\nmodel=${android.os.Build.MODEL}\n" +
                    "availableBytesBefore=$availableBefore\navailableBytesAfter=${StatFs(context.filesDir.absolutePath).availableBytes}\n",
            )
        } catch (failure: Throwable) {
            internalRoot.deleteRecursively()
            throw failure
        }
    }

    private suspend fun runCase(token: String, count: Int, qualityName: String) {
        require(count in SUPPORTED_COUNTS) { "Unsupported photo count $count." }
        val quality = PdfImageQuality.valueOf(qualityName.uppercase(Locale.ROOT))
        val internalRoot = internalRoot(token)
        val manifestFile = File(internalRoot, "fixture-manifest.json")
        check(manifestFile.isFile) { "Fixture manifest is missing; run phase=prepare first." }
        val fixtureArray = JSONObject(manifestFile.readText()).getJSONArray("fixtures")
        assertEquals(FIXTURE_COUNT, fixtureArray.length())
        val fixtures = (0 until count).map { index ->
            val item = fixtureArray.getJSONObject(index)
            val source = File(context.filesDir, item.getString("sourceRelativePath"))
            check(source.isFile && source.length() == item.getLong("bytes")) { "Fixture $index is missing or changed." }
            check(sha256(source) == item.getString("sha256")) { "Fixture $index hash changed before export." }
            BenchmarkFixture(
                index = index,
                photoId = item.getString("photoId"),
                source = source,
                sha256 = item.getString("sha256"),
                byteSize = item.getLong("bytes"),
                rawWidth = item.getInt("rawWidth"),
                rawHeight = item.getInt("rawHeight"),
                orientationDegrees = item.getInt("orientationDegrees"),
                orientedWidth = item.getInt("orientedWidth"),
                orientedHeight = item.getInt("orientedHeight"),
            )
        }
        val runId = requireNotNull(args.getString("caseId"))
        require(runId.matches(Regex("[A-Za-z0-9_-]{1,64}"))) { "Invalid caseId." }
        val reportId = "g08_${token.take(12)}_${count}_${quality.name.lowercase(Locale.ROOT)}"
        val databaseName = "g08_${token.take(12)}_${count}_${quality.name.lowercase(Locale.ROOT)}.db"
        context.deleteDatabase(databaseName)
        val template = BuiltInTemplates.all.first { it.id == "builtin.sales" }
        val watermark = ReportPhotoWatermarkConfigV1()
        val now = System.currentTimeMillis()
        val projectId = "g08-project-${token.take(12)}"
        val database = ReportDatabase.open(context, databaseName)
        val outputDirectory = File(context.cacheDir, "fotolapor-exports/$reportId")
        val shareCopy = File(context.filesDir, "product-pdf-destinations/pdfs/g08-$token-20.pdf")
        try {
            database.openHelper.writableDatabase.execSQL(
                "INSERT INTO projects(id,name,createdAtEpochMs,updatedAtEpochMs,isArchived) VALUES(?,?,?,?,0)",
                arrayOf<Any?>(projectId, "Synthetic PDF benchmark", now, now),
            )
            database.reportDao().insert(
                ReportEntity(
                    id = reportId,
                    templateId = template.id,
                    templateSchemaVersion = template.schemaVersion,
                    templateContentRevision = template.contentRevision,
                    templateDefinitionSha256 = template.sha256,
                    templateName = template.name,
                    title = "Synthetic PDF benchmark $count",
                    jobDate = "2026-10-28",
                    staffName = "Offline QA fixture",
                    locationText = "API 36 emulator fixture",
                    createdAtEpochMs = now,
                    updatedAtEpochMs = now,
                    revision = 0,
                    status = "DRAFT",
                    deleteState = "ACTIVE",
                    photoOrderMode = "MANUAL",
                    photoWatermarkConfigVersion = watermark.version,
                    photoWatermarkConfigJson = ReportPhotoWatermarkConfigJson.encode(watermark),
                    allowDeviceGps = false,
                    readExifGps = false,
                    watermarkGps = false,
                    locationPolicyVersion = 1,
                    notes = "Deterministic synthetic benchmark; no user media.",
                    projectId = projectId,
                ),
            )
            val rows = fixtures.map { fixture ->
                PhotoEntity(
                    id = fixture.photoId,
                    reportId = reportId,
                    sourceRelativePath = fixture.source.relativeTo(context.filesDir).invariantSeparatorsPath,
                    sourceKind = "PICKER_IMPORT",
                    sourceSha256 = fixture.sha256,
                    mimeType = "image/jpeg",
                    byteSize = fixture.byteSize,
                    pixelWidth = fixture.rawWidth,
                    pixelHeight = fixture.rawHeight,
                    captureTimeUtcEpochMs = now + fixture.index,
                    importedAtEpochMs = now + 1_000L + fixture.index,
                    orientationDegrees = fixture.orientationDegrees,
                    sortOrder = fixture.index,
                    processingStatus = "SOURCE_SAVED",
                    categoryId = "ALL",
                    caption = "Synthetic photo ${fixture.index + 1}",
                    layoutPlacementJson = PhotoPlacementJson.encode(PhotoPlacementV1()),
                )
            }
            database.withTransaction { rows.forEach { database.photoDao().insert(it) } }
            val reportRepository = ReportRepository(
                database.reportDao(),
                PreferenceActiveReportStore(context, "g08-active-${token.take(12)}-$count-${quality.name.lowercase(Locale.ROOT)}"),
            )
            val photoRepository = PhotoRepository(database, context.filesDir)
            val report = requireNotNull(reportRepository.report(reportId))
            val orderedPhotos = photoRepository.photosForReport(reportId)
            assertEquals(count, orderedPhotos.size)
            val compilation = ReportPreviewCompiler.compile(
                report = report,
                orderedPhotos = orderedPhotos,
                photoWatermarkConfig = watermark,
                photoPlacements = orderedPhotos.associate { it.id to PhotoPlacementJson.decode(it.layoutPlacementJson) },
            )
            assertFalse("Synthetic report must compile through the product preview compiler.", compilation.isBlocking)
            val plan = requireNotNull(compilation.plan)
            val expectedIds = orderedPhotos.map { it.id }
            val plannedIds = plan.pages.flatMap { page ->
                page.elements.filterIsInstance<LayoutElement.Photo>().map { it.photo.id }
            }
            assertEquals("Every unique photo must occur once and in persisted order.", expectedIds, plannedIds)
            assertEquals(count, plannedIds.toSet().size)

            val originalHashes = fixtures.associate { it.photoId to sha256(it.source) }
            val storageBefore = StatFs(context.cacheDir.absolutePath).availableBytes
            val sampler = ExportSampler(context)
            val startedAt = SystemClock.elapsedRealtime()
            sampler.start()
            val result = try {
                ProductPdfExporter(context, reportRepository, photoRepository).export(
                    compilation,
                    orderedPhotos,
                    quality.maxImageEdgePixels,
                )
            } finally {
                sampler.stop()
            }
            val durationMs = SystemClock.elapsedRealtime() - startedAt
            val storageAfter = StatFs(context.cacheDir.absolutePath).availableBytes
            assertTrue(result.file.isFile && result.byteCount == result.file.length() && result.byteCount > 0)
            assertEquals(plan.pages.size, result.pageCount)
            val pdfSha256 = sha256(result.file)
            val renderEvidenceDirectory = File(externalRoot(token), "renders/${quality.name.lowercase(Locale.ROOT)}-$count")
            val retainPdf = quality == PdfImageQuality.STANDARD && count in setOf(10, 20, 300)
            val retainedPdf = if (retainPdf) File(File(externalRoot(token), "pdfs"), "standard-$count.pdf") else null
            retainedPdf?.parentFile?.let { check(it.isDirectory || it.mkdirs()) }
            retainedPdf?.let { result.file.copyTo(it, overwrite = true) }
            val pageValidation = validatePdfPages(
                pdf = result.file,
                plan = plan,
                fixturesByPhotoId = fixtures.associateBy(BenchmarkFixture::photoId),
                maxImageEdgePixels = quality.maxImageEdgePixels,
                renderEvidenceDirectory = if (retainPdf) renderEvidenceDirectory else null,
            )
            assertEquals(result.pageCount, pageValidation.pagesOpened)
            assertEquals(count, pageValidation.photosVerified)
            assertEquals(result.pageCount, pageValidation.footersVisible)
            assertTrue("Every rendered page must open successfully.", pageValidation.pagesOpened == plan.pages.size)
            assertTrue("Footer area must contain visible branding on every page.", pageValidation.footersVisible == plan.pages.size)
            assertEquals("Photo source hashes must remain unchanged after export.", originalHashes,
                fixtures.associate { it.photoId to sha256(it.source) })

            var sharePayloadVerified = false
            if (count == 20 && quality == PdfImageQuality.STANDARD) {
                check(shareCopy.parentFile?.isDirectory == true || shareCopy.parentFile?.mkdirs() == true)
                result.file.copyTo(shareCopy, overwrite = true)
                sharePayloadVerified = verifySharePayload(shareCopy)
            }
            val metrics = sampler.snapshot()
            val resultRecord = JSONObject()
                .put("schemaVersion", 1)
                .put("runId", runId)
                .put("count", count)
                .put("quality", quality.name)
                .put("maxImageEdgePixels", quality.maxImageEdgePixels)
                .put("seed", JSONObject(manifestFile.readText()).getLong("seed"))
                .put("reportId", reportId)
                .put("templateId", template.id)
                .put("templateRevision", template.contentRevision)
                .put("templateSha256", template.sha256)
                .put("orderedPhotoIdsSha256", sha256(expectedIds.joinToString("\n").toByteArray()))
                .put("inputCount", count)
                .put("inputHashesUnique", originalHashes.values.toSet().size == count)
                .put("outputPdfBytes", result.byteCount)
                .put("bytesPerPhoto", result.byteCount / count)
                .put("outputPdfSha256", pdfSha256)
                .put("pageCount", result.pageCount)
                .put("durationMs", durationMs)
                .put("sampledPssPeakKb", metrics.maxPssKb.get())
                .put("sampledJavaHeapPeakBytes", metrics.maxJavaHeapBytes.get())
                .put("sampleIntervalTargetMs", SAMPLE_INTERVAL_MS)
                .put("sampleCount", metrics.samples.get())
                .put("mainLooperPingMaxMs", metrics.maxMainLooperPingMs.get())
                .put("freeCacheBytesBefore", storageBefore)
                .put("freeCacheBytesAfter", storageAfter)
                .put("photosValidated", pageValidation.photosVerified)
                .put("pagesOpened", pageValidation.pagesOpened)
                .put("visibleBrandingFooterPages", pageValidation.footersVisible)
                .put("minimumSourceRasterSamplesMatchedPerPhoto", pageValidation.minimumSourceRasterSamplesMatchedPerPhoto)
                .put("totalSourceRasterSamplesMatched", pageValidation.totalSourceRasterSamplesMatched)
                .put("sourceHashesUnchanged", true)
                .put("sharePayloadVerified", sharePayloadVerified)
                .put("retainedPdfPath", retainedPdf?.absolutePath ?: "")
                .put("processId", Process.myPid())
                .put("apiLevel", android.os.Build.VERSION.SDK_INT)
                .put("emulatorName", android.os.Build.DEVICE)
                .put("memoryMeasurement", "sampled maximum PSS + sampled runtime heap; not true peak memory")
                .put("responsivenessMeasurement", "sampled Instrumentation.runOnMainSync ping; not full UI interaction latency")
            appendJsonLine(File(externalRoot(token), "results.ndjson"), resultRecord)
            assertTrue("PSS/heap/main looper sampler must collect export samples.", metrics.samples.get() > 0)
            assertTrue("Sampled PSS must be available for the target process.", metrics.maxPssKb.get() > 0)
            assertTrue("Sampled heap must be available.", metrics.maxJavaHeapBytes.get() > 0)
            if (count == 20 && quality == PdfImageQuality.STANDARD) {
                assertTrue("The 10-30 photo share payload path must produce a readable PDF URI.", sharePayloadVerified)
            }
            if (retainedPdf != null) {
                assertTrue("Retained sample PDF must exist.", retainedPdf.isFile && retainedPdf.length() == result.byteCount)
            }
            result.file.delete()
        } finally {
            shareCopy.delete()
            outputDirectory.deleteRecursively()
            database.close()
            context.deleteDatabase(databaseName)
        }
    }

    private fun validatePdfPages(
        pdf: File,
        plan: LayoutPlan,
        fixturesByPhotoId: Map<String, BenchmarkFixture>,
        maxImageEdgePixels: Int,
        renderEvidenceDirectory: File?,
    ): PageValidation {
        var openedPages = 0
        var verifiedPhotos = 0
        var visibleFooters = 0
        var minimumSourceRasterSamplesMatchedPerPhoto = SOURCE_RASTER_SAMPLE_COUNT
        var totalSourceRasterSamplesMatched = 0
        ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                assertEquals("Actual PDF page count must equal the shared layout plan.", plan.pages.size, renderer.pageCount)
                val visualReviewPageIndices = if (renderEvidenceDirectory == null) {
                    emptySet()
                } else {
                    setOf(0, 1, renderer.pageCount / 2 - 1, renderer.pageCount / 2, renderer.pageCount - 1)
                }
                for (pageIndex in 0 until renderer.pageCount) {
                    val layoutPage = plan.pages[pageIndex]
                    renderer.openPage(pageIndex).use { page ->
                        val bitmap = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                        try {
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            verifyFooterPixels(bitmap, page.width, page.height, layoutPage)
                            visibleFooters++
                            val pagePhotoElements = layoutPage.elements.filterIsInstance<LayoutElement.Photo>()
                            for (photo in pagePhotoElements) {
                                val fixture = fixturesByPhotoId[photo.photo.id]
                                    ?: error("The layout referenced a photo absent from the unique fixture manifest.")
                                val rendered = photo.renderedBounds()
                                val expectedAspect = fixture.orientedWidth.toFloat() / fixture.orientedHeight.toFloat()
                                val actualAspect = (rendered.right - rendered.left) / (rendered.bottom - rendered.top)
                                assertTrue(
                                    "Photo ${fixture.index} aspect/orientation changed: expected=$expectedAspect actual=$actualAspect",
                                    abs(actualAspect - expectedAspect) / expectedAspect < 0.025f,
                                )
                                val matchedSamples = assertPhotoVisibleInPdfRaster(
                                    fixture = fixture,
                                    renderedPage = bitmap,
                                    page = layoutPage,
                                    photo = photo,
                                    maxImageEdgePixels = maxImageEdgePixels,
                                )
                                minimumSourceRasterSamplesMatchedPerPhoto =
                                    min(minimumSourceRasterSamplesMatchedPerPhoto, matchedSamples)
                                totalSourceRasterSamplesMatched += matchedSamples
                                verifiedPhotos++
                            }
                            if (pageIndex in visualReviewPageIndices) {
                                check(renderEvidenceDirectory!!.isDirectory || renderEvidenceDirectory.mkdirs())
                                val name = "page-${(pageIndex + 1).toString().padStart(3, '0')}.png"
                                FileOutputStream(File(renderEvidenceDirectory, name)).use { output ->
                                    assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
                                    output.fd.sync()
                                }
                            }
                        } finally {
                            bitmap.recycle()
                        }
                    }
                    openedPages++
                }
            }
        }
        assertEquals("Layout must contain every supplied unique photo once.", fixturesByPhotoId.size, verifiedPhotos)
        return PageValidation(
            pagesOpened = openedPages,
            photosVerified = verifiedPhotos,
            footersVisible = visibleFooters,
            minimumSourceRasterSamplesMatchedPerPhoto = minimumSourceRasterSamplesMatchedPerPhoto,
            totalSourceRasterSamplesMatched = totalSourceRasterSamplesMatched,
        )
    }

    private fun verifyFooterPixels(bitmap: Bitmap, pageWidth: Int, pageHeight: Int, page: LayoutPage) {
        val left = floor(page.footer.left * bitmap.width / page.widthPoints).toInt().coerceIn(0, bitmap.width - 1)
        val right = (page.footer.right * bitmap.width / page.widthPoints).toInt().coerceIn(left + 1, bitmap.width)
        val top = floor(page.footer.top * bitmap.height / page.heightPoints).toInt().coerceIn(0, bitmap.height - 1)
        val bottom = (page.footer.bottom * bitmap.height / page.heightPoints).toInt().coerceIn(top + 1, bitmap.height)
        var darkPixels = 0
        for (y in top until bottom) {
            for (x in left until right) {
                val pixel = bitmap.getPixel(x, y)
                if (Color.red(pixel) < 210 && Color.green(pixel) < 210 && Color.blue(pixel) < 210) darkPixels++
            }
        }
        assertTrue(
            "Mandatory FotoLapor branding must visibly occupy the reserved footer on each PDF page; " +
                "page=$pageWidth x $pageHeight footerInk=$darkPixels",
            darkPixels >= MIN_BRANDING_INK_PIXELS,
        )
    }

    private fun verifySharePayload(pdf: File): Boolean {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.product-pdf-share", pdf)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newUri(context.contentResolver, "FotoLapor PDF", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        assertEquals("application/pdf", sendIntent.type)
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, sendIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION)
        assertEquals(uri, sendIntent.clipData?.getItemAt(0)?.uri)
        val streamUri = sendIntent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        assertEquals(uri, streamUri)
        context.contentResolver.openFileDescriptor(uri, "r").use { descriptor ->
            assertTrue("Shared PDF URI must open with read access.", descriptor != null)
            val header = ParcelFileDescriptor.AutoCloseInputStream(requireNotNull(descriptor)).use { input ->
                ByteArray(4).also { bytes -> assertEquals(4, input.read(bytes)) }
            }
            assertEquals("%PDF", String(header, Charsets.US_ASCII))
        }
        return true
    }

    private fun writeSyntheticJpeg(
        file: File,
        width: Int,
        height: Int,
        centerColor: Int,
        index: Int,
        random: Random,
        sourceAssets: Map<String, ByteArray>,
    ): String {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        var sourceAssetName = "procedural-smooth-panels"
        try {
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            if (index % 2 == 0) {
                sourceAssetName = REALISTIC_SOURCE_ASSETS.elementAt((index / 2) % REALISTIC_SOURCE_ASSETS.size)
                val sourceBytes = sourceAssets.getValue(sourceAssetName)
                val source = requireNotNull(BitmapFactory.decodeByteArray(sourceBytes, 0, sourceBytes.size)) {
                    "Could not decode CC0 fixture $sourceAssetName."
                }
                try {
                    val sourceAspect = source.width.toFloat() / source.height
                    val targetAspect = width.toFloat() / height
                    val baseCropWidth: Float
                    val baseCropHeight: Float
                    if (sourceAspect > targetAspect) {
                        baseCropWidth = source.height * targetAspect
                        baseCropHeight = source.height.toFloat()
                    } else {
                        baseCropWidth = source.width.toFloat()
                        baseCropHeight = source.width / targetAspect
                    }
                    val zoom = 0.72f + random.nextFloat() * 0.28f
                    val cropWidth = (baseCropWidth * zoom).toInt().coerceIn(1, source.width)
                    val cropHeight = (baseCropHeight * zoom).toInt().coerceIn(1, source.height)
                    val left = if (source.width > cropWidth) random.nextInt(source.width - cropWidth + 1) else 0
                    val top = if (source.height > cropHeight) random.nextInt(source.height - cropHeight + 1) else 0
                    canvas.drawBitmap(
                        source,
                        android.graphics.Rect(left, top, left + cropWidth, top + cropHeight),
                        RectF(0f, 0f, width.toFloat(), height.toFloat()),
                        Paint().apply { isFilterBitmap = true },
                    )
                } finally {
                    source.recycle()
                }
            } else {
                val baseColor = Color.rgb(
                    22 + (index * 29) % 190,
                    24 + (index * 47) % 185,
                    26 + (index * 61) % 180,
                )
                bitmap.eraseColor(baseColor)
                paint.style = Paint.Style.FILL
                paint.color = Color.rgb(40 + index % 180, 30 + index % 190, 50 + index % 170)
                canvas.drawRect(RectF(0f, height * 0.12f, width * 0.17f, height * 0.88f), paint)
                paint.color = Color.rgb(50 + index % 170, 35 + index % 180, 25 + index % 200)
                canvas.drawRect(RectF(width * 0.78f, height * 0.18f, width.toFloat(), height * 0.82f), paint)
                paint.color = centerColor
                canvas.drawRect(RectF(width * 0.42f, height * 0.42f, width * 0.58f, height * 0.58f), paint)
            }
            file.parentFile?.let { check(it.isDirectory || it.mkdirs()) }
            FileOutputStream(file).use { output ->
                assertTrue("JPEG encoding failed for synthetic photo $index.", bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output))
                output.fd.sync()
            }
        } finally {
            bitmap.recycle()
        }
        return sourceAssetName
    }

    private fun readSampledCenter(file: File): Int {
        val options = BitmapFactory.Options().apply { inSampleSize = 8; inPreferredConfig = Bitmap.Config.ARGB_8888 }
        val bitmap = requireNotNull(BitmapFactory.decodeFile(file.absolutePath, options))
        return try { bitmap.getPixel(bitmap.width / 2, bitmap.height / 2) } finally { bitmap.recycle() }
    }

    private fun sampledDistinctColorCount(file: File): Int {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        var sampleSize = 1
        while (max(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > 64) {
            sampleSize *= 2
        }
        val bitmap = requireNotNull(
            BitmapFactory.decodeFile(
                file.absolutePath,
                BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.RGB_565
                },
            ),
        )
        return try {
            val colors = HashSet<Int>()
            for (y in 0 until bitmap.height) {
                for (x in 0 until bitmap.width) colors.add(bitmap.getPixel(x, y))
            }
            colors.size
        } finally {
            bitmap.recycle()
        }
    }
    private fun sampledPixelSignature(file: File): JSONObject {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Could not read fixture dimensions: $file" }
        var sampleSize = 1
        while (max(bounds.outWidth / sampleSize, bounds.outHeight / sampleSize) > 512) sampleSize *= 2
        val bitmap = requireNotNull(
            BitmapFactory.decodeFile(
                file.absolutePath,
                BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                },
            ),
        ) { "Could not decode fixture pixels: $file" }
        return try {
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            val encoded = ByteBuffer.allocate(12 + pixels.size * Int.SIZE_BYTES)
                .putInt(bitmap.width)
                .putInt(bitmap.height)
                .putInt(sampleSize)
            for (pixel in pixels) encoded.putInt(pixel)
            val signature = MessageDigest.getInstance("SHA-256")
                .digest(encoded.array())
                .joinToString("") { "%02x".format(it) }
            JSONObject()
                .put("width", bitmap.width)
                .put("height", bitmap.height)
                .put("sampleSize", sampleSize)
                .put("sha256", signature)
        } finally {
            bitmap.recycle()
        }
    }

    private fun assertPhotoVisibleInPdfRaster(
        fixture: BenchmarkFixture,
        renderedPage: Bitmap,
        page: LayoutPage,
        photo: LayoutElement.Photo,
        maxImageEdgePixels: Int,
    ): Int {
        val sourceBounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(fixture.source.absolutePath, sourceBounds)
        var sampleSize = 1
        while (max(sourceBounds.outWidth / sampleSize, sourceBounds.outHeight / sampleSize) > maxImageEdgePixels) {
            sampleSize *= 2
        }
        val decoded = requireNotNull(
            BitmapFactory.decodeFile(
                fixture.source.absolutePath,
                BitmapFactory.Options().apply {
                    inSampleSize = sampleSize
                    inPreferredConfig = Bitmap.Config.RGB_565
                },
            ),
        ) { "Photo ${fixture.photoId} source must decode for raster verification." }
        val oriented = if (fixture.orientationDegrees == 0) {
            decoded
        } else {
            Bitmap.createBitmap(
                decoded,
                0,
                0,
                decoded.width,
                decoded.height,
                android.graphics.Matrix().apply { postRotate(fixture.orientationDegrees.toFloat()) },
                true,
            )
        }
        var scaled: Bitmap? = null
        try {
            val bounds = photo.renderedBounds()
            val scale = min(
                (bounds.right - bounds.left) / oriented.width,
                (bounds.bottom - bounds.top) / oriented.height,
            )
            val drawnWidth = oriented.width * scale
            val drawnHeight = oriented.height * scale
            val drawnLeft = (bounds.left + bounds.right - drawnWidth) / 2f
            val drawnTop = (bounds.top + bounds.bottom - drawnHeight) / 2f
            val scaleX = renderedPage.width / page.widthPoints
            val scaleY = renderedPage.height / page.heightPoints
            val expectedBitmap = Bitmap.createScaledBitmap(
                oriented,
                max(1, (drawnWidth * scaleX).toInt()),
                max(1, (drawnHeight * scaleY).toInt()),
                true,
            )
            scaled = expectedBitmap
            val fractions = (1..9).map { it / 10f }
            val matchedRasterPixels = HashSet<Pair<Int, Int>>()
            for (yFraction in fractions) {
                for (xFraction in fractions) {
                    val sourceX = (expectedBitmap.width * xFraction).toInt().coerceIn(0, expectedBitmap.width - 1)
                    val sourceY = (expectedBitmap.height * yFraction).toInt().coerceIn(0, expectedBitmap.height - 1)
                    val expected = expectedBitmap.getPixel(sourceX, sourceY)
                    val rasterX = ((drawnLeft + xFraction * drawnWidth) * scaleX)
                        .toInt().coerceIn(0, renderedPage.width - 1)
                    val rasterY = ((drawnTop + yFraction * drawnHeight) * scaleY)
                        .toInt().coerceIn(0, renderedPage.height - 1)
                    var matched = false
                    for (dy in -1..1) {
                        for (dx in -1..1) {
                            val x = rasterX + dx
                            val y = rasterY + dy
                            if (x !in 0 until renderedPage.width || y !in 0 until renderedPage.height) continue
                            val actual = renderedPage.getPixel(x, y)
                            if (
                                abs(Color.red(expected) - Color.red(actual)) <= COLOR_TOLERANCE &&
                                abs(Color.green(expected) - Color.green(actual)) <= COLOR_TOLERANCE &&
                                abs(Color.blue(expected) - Color.blue(actual)) <= COLOR_TOLERANCE
                            ) {
                                matchedRasterPixels += x to y
                                matched = true
                                break
                            }
                        }
                        if (matched) break
                    }
                }
            }
            assertTrue(
                "PDF raster must preserve sampled pixels from ${fixture.photoId}; " +
                    "matched=${matchedRasterPixels.size}/$SOURCE_RASTER_SAMPLE_COUNT",
                matchedRasterPixels.size >= MIN_SOURCE_RASTER_MATCHES,
            )
            return matchedRasterPixels.size
        } finally {
            if (scaled !== oriented) scaled?.recycle()
            if (oriented !== decoded) oriented.recycle()
            decoded.recycle()
        }
    }

    private fun verifySourceProvenance(token: String) {
        val manifestFile = File(externalRoot(token), "fixture-manifest.json")
        require(manifestFile.isFile) { "Fixture manifest is missing for run $token." }
        val fixtures = JSONObject(manifestFile.readText()).getJSONArray("fixtures")
        check(fixtures.length() == FIXTURE_COUNT) { "Expected $FIXTURE_COUNT fixtures, found ${fixtures.length()}." }
        val testAssets = InstrumentationRegistry.getInstrumentation().context.assets
        val allowedAssets = REALISTIC_SOURCE_ASSETS.associateWith { assetName ->
            val bytes = testAssets.open("realistic/$assetName").use { it.readBytes() }
            sha256(bytes)
        }
        val sourceHashes = HashSet<String>()
        val pixelHashes = HashSet<String>()
        val pixelRows = JSONArray()
        repeat(fixtures.length()) { index ->
            val item = fixtures.getJSONObject(index)
            val sourceAsset = item.optString("sourceAsset")
            val sampledColors = item.getInt("sampledDistinctColorCount")
            if (item.getBoolean("detail")) {
                check(sourceAsset in REALISTIC_SOURCE_ASSETS) {
                    "Detailed fixture $index must derive from an attributed CC0 photo asset; found '$sourceAsset'."
                }
                check(item.getString("sourceAssetSha256") == allowedAssets.getValue(sourceAsset)) {
                    "Detailed fixture $index does not match the immutable source-asset hash."
                }
            } else {
                check(sourceAsset == "procedural-smooth-panels") {
                    "Smooth fixture $index has unexpected source '$sourceAsset'."
                }
                check(sampledColors < 256) { "Smooth fixture $index has $sampledColors sampled colors." }
            }
            check(sourceHashes.add(item.getString("sha256"))) { "Fixture $index repeats a source hash." }
            val source = File(context.filesDir, item.getString("sourceRelativePath"))
            check(source.isFile) { "Fixture $index is missing: ${source.absolutePath}" }
            val pixelSignature = sampledPixelSignature(source)
            val pixelHash = pixelSignature.getString("sha256")
            check(pixelHashes.add(pixelHash)) { "Fixture $index repeats decoded sampled pixel content." }
            pixelRows.put(
                JSONObject()
                    .put("photoId", item.getString("photoId"))
                    .put("sourceSha256", item.getString("sha256"))
                    .put("sampledPixels", pixelSignature),
            )
        }
        check(sourceHashes.size == FIXTURE_COUNT)
        check(pixelHashes.size == FIXTURE_COUNT)
        writeTextAtomically(
            File(externalRoot(token), "pixel-content-validation.json"),
            JSONObject()
                .put("method", "SHA-256 over sampled decoded ARGB_8888 pixels plus sample dimensions and inSampleSize; decoded maximum edge <= 512")
                .put("fixtureCount", FIXTURE_COUNT)
                .put("uniquePixelSignatures", pixelHashes.size)
                .put("fixtures", pixelRows)
                .toString(2),
        )
    }

    private fun cleanupFixtures(token: String) {
        val root = internalRoot(token)
        if (root.exists()) check(root.deleteRecursively()) { "Synthetic fixture cleanup failed." }
    }

    private fun internalRoot(token: String) = File(context.filesDir, "v2-g08/$token")

    private fun externalRoot(token: String): File {
        val base = requireNotNull(context.getExternalFilesDir("v2-g08")) { "Emulator app-specific external storage is unavailable." }
        return File(base, token).apply { check(isDirectory || mkdirs()) }
    }

    private fun appendJsonLine(file: File, value: JSONObject) {
        check(file.parentFile?.isDirectory == true || file.parentFile?.mkdirs() == true)
        file.appendText(value.toString() + "\n", Charsets.UTF_8)
    }

    private fun writeTextAtomically(file: File, text: String) {
        check(file.parentFile?.isDirectory == true || file.parentFile?.mkdirs() == true)
        val temp = File(file.parentFile, "${file.name}.tmp")
        FileOutputStream(temp).use { output ->
            output.write(text.toByteArray(Charsets.UTF_8))
            output.fd.sync()
        }
        check(temp.renameTo(file)) { "Could not finalize ${file.name}." }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(256 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes).joinToString("") { "%02x".format(it) }

    private data class BenchmarkFixture(
        val index: Int,
        val photoId: String,
        val source: File,
        val sha256: String,
        val byteSize: Long,
        val rawWidth: Int,
        val rawHeight: Int,
        val orientationDegrees: Int,
        val orientedWidth: Int,
        val orientedHeight: Int,
    )

    private data class PageValidation(
        val pagesOpened: Int,
        val photosVerified: Int,
        val footersVisible: Int,
        val minimumSourceRasterSamplesMatchedPerPhoto: Int,
        val totalSourceRasterSamplesMatched: Int,
    )

    private class ExportSampler(private val context: Context) {
        val maxPssKb = AtomicInteger()
        val maxJavaHeapBytes = AtomicLong()
        val maxMainLooperPingMs = AtomicLong()
        val samples = AtomicInteger()
        private val executor = Executors.newSingleThreadScheduledExecutor { task ->
            Thread(task, "fotolapor-g08-sampler").apply { isDaemon = true }
        }

        fun start() {
            val manager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            executor.scheduleWithFixedDelay({
                runCatching {
                    val pid = manager.runningAppProcesses?.firstOrNull { it.processName == context.packageName }?.pid
                        ?: Process.myPid()
                    val pss = manager.getProcessMemoryInfo(intArrayOf(pid)).firstOrNull()?.totalPss ?: 0
                    maxPssKb.updateAndGet { max(it, pss) }
                    val runtime = Runtime.getRuntime()
                    val heap = runtime.totalMemory() - runtime.freeMemory()
                    maxJavaHeapBytes.updateAndGet { max(it, heap) }
                    val beforePing = SystemClock.elapsedRealtime()
                    InstrumentationRegistry.getInstrumentation().runOnMainSync { }
                    maxMainLooperPingMs.updateAndGet { max(it, SystemClock.elapsedRealtime() - beforePing) }
                    samples.incrementAndGet()
                }
            }, 0, SAMPLE_INTERVAL_MS, TimeUnit.MILLISECONDS)
        }

        fun stop() {
            executor.shutdownNow()
            executor.awaitTermination(5, TimeUnit.SECONDS)
        }

        fun snapshot() = this
    }

    private companion object {
        const val FIXTURE_COUNT = 300
        const val DEFAULT_SEED = 2026102801L
        const val SAMPLE_INTERVAL_MS = 250L
        const val MINIMUM_FIXTURE_FREE_BYTES = 512L * 1024L * 1024L
        const val MIN_BRANDING_INK_PIXELS = 8
        const val COLOR_TOLERANCE = 48
        const val SOURCE_RASTER_SAMPLE_COUNT = 81
        const val MIN_SOURCE_RASTER_MATCHES = 49
        val SUPPORTED_COUNTS = setOf(10, 20, 50, 100, 300)
        val REALISTIC_SOURCE_ASSETS = setOf(
            "hvac-repair.jpg",
            "hvac-technician-960.jpg",
            "electric-meter-960.jpg",
            "electric-meter-installation-960.jpg",
        )

        fun photoId(index: Int) = "g08-photo-${index.toString().padStart(3, '0')}"
    }
}
