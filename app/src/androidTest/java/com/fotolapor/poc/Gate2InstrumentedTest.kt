package com.fotolapor.poc

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.Color
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.provider.Settings
import android.os.Looper
import android.os.ParcelFileDescriptor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.docx.DocxImporter
import com.fotolapor.poc.docx.ImportErrorCode
import com.fotolapor.poc.docx.ImportException
import com.fotolapor.poc.docx.UnsupportedWordFeature
import com.fotolapor.poc.docx.TemplateBodyBlock
import com.fotolapor.poc.docx.TokenBlock
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.layout.LayoutPage
import com.fotolapor.poc.layout.LayoutPhoto
import com.fotolapor.poc.pdf.PdfExportResult
import com.fotolapor.poc.layout.LayoutPlanner
import com.fotolapor.poc.pdf.PdfExportEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import android.os.Build
import android.os.Debug
import android.os.SystemClock
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class Gate2InstrumentedTest {
    @Test fun importsTwentyPhotosAndRendersEveryFooterOfflineOffMainThread() {
        runTwentyPhotoPoc(requireAirplaneMode = true)
    }

    @Test fun importsTwentyPhotosWithoutRequiringAirplaneMode() {
        runTwentyPhotoPoc(requireAirplaneMode = false)
    }
    @Test fun importsRepresentativeTemplateAndRendersTwentyPhotosOffline() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val requestedAssetName = InstrumentationRegistry.getArguments()
            .getString("representativeDocxAsset")
        val syntheticAssetName = "representative-ac-maintenance-ooxml.docx"
        val wordSavedAssetName = "representative-word-authored-ac-maintenance.docx"
        val assetName = requestedAssetName ?: syntheticAssetName
        assertTrue("Asset must be a registered representative fixture",
            assetName == syntheticAssetName || assetName == wordSavedAssetName)
        val wordAuthoredOrSaved = assetName == wordSavedAssetName
        val airplaneModeOn = Settings.Global.getInt(
            context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0
        ) == 1
        assertTrue("Representative DOCX run requires the offline API36 AVD", airplaneModeOn)
        assertFalse("The application must not request INTERNET",
            context.packageManager.checkPermission(android.Manifest.permission.INTERNET, context.packageName) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED)

        val evidencePrefix = if (wordAuthoredOrSaved) "representative-word-saved" else "representative-ooxml"
        val evidence = File(checkNotNull(context.getExternalFilesDir(null)),
            "$evidencePrefix-${SystemClock.elapsedRealtime()}").apply { check(mkdirs()) }
        val inputs = File(evidence, "test-inputs").apply { check(mkdirs()) }
        val fixture = PhotoFixture.create(inputs)
        val docxBytes = instrumentation.context.assets.open(assetName).use { it.readBytes() }
        val inputDocx = File(inputs, assetName).apply { writeBytes(docxBytes) }
        val docxHashBefore = sha256(inputDocx)
        val template = DocxImporter().import(docxBytes)

        assertEquals(1, template.schemaVersion)
        assertTrue(template.scalarTokens.containsAll(
            setOf("PETUGAS", "TANGGAL", "LOKASI", "JUDUL", "CATATAN")
        ))
        assertEquals(6, template.blocks.filterIsInstance<TokenBlock.Scalar>().size)
        assertEquals(4, template.blocks.count {
            it is TokenBlock.PhotoList || it is TokenBlock.PhotoGrid || it is TokenBlock.PhotoCategory
        })
        assertTrue(template.headerText.any { it.contains("FOTOLAPOR") })
        assertTrue("Header logo must be an embedded, referenced image part",
            template.headerImageParts.isNotEmpty() &&
                template.headerImageParts.all { it in template.imageParts })
        val tables = template.bodyBlocks.filterIsInstance<TemplateBodyBlock.Table>()
        assertEquals(listOf(5, 3), tables.map { it.rows.size })

        val scalarValues = mapOf(
            "PETUGAS" to "QA Fixture",
            "TANGGAL" to "2026-10-25",
            "LOKASI" to "Lokasi dummy",
            "JUDUL" to "Pemeliharaan AC",
            "CATATAN" to "Catatan sintetis untuk validasi template"
        )
        val worker = Executors.newSingleThreadExecutor()
        val destination = File(evidence, "report.pdf")
        var footerLayouts: List<LayoutPage> = emptyList()
        val footerInkCounts = mutableListOf<Int>()
        val photoCenterColorErrors = mutableListOf<Int>()
        var photoHashesBefore: Map<String, String> = emptyMap()
        try {
            val exported = worker.submit<PdfExportResult> {
                check(Looper.myLooper() != Looper.getMainLooper())
                val photoFiles = fixture.writeJpegs()
                assertEquals(20, photoFiles.size)
                photoHashesBefore = photoFiles.associate { it.name to sha256(it) }
                val plan = LayoutPlanner.create(template, fixture.photos, scalarValues)
                footerLayouts = plan.pages
                val placements = plan.pages.flatMapIndexed { pageIndex, page ->
                    page.elements.filterIsInstance<LayoutElement.Photo>().map { pageIndex to it }
                }
                assertEquals((1..20).map { "P%02d".format(it) },
                    placements.map { it.second.photo.id })
                assertTrue("Representative report must paginate", plan.pages.size > 1)
                assertTrue(plan.pages.flatMap { it.elements }.count { it is LayoutElement.TableCell } >= 16)
                val resolvedText = plan.pages.flatMap { page ->
                    page.elements.filterIsInstance<LayoutElement.Text>().map { it.text }
                }
                assertTrue(resolvedText.any { it.contains("Pemeliharaan AC") })
                assertTrue(resolvedText.any { it.contains("QA Fixture") })
                assertTrue(resolvedText.any { it.contains("Lokasi dummy") })
                assertTrue(resolvedText.any { it.contains("Catatan sintetis") })
                assertTrue(resolvedText.any { it.contains("2026-10-25") })
                assertTrue(plan.pages.first().elements.any { it is LayoutElement.Image })
                assertTrue(plan.pages.all { page ->
                    page.elements.filterIsInstance<LayoutElement.Photo>().all { photo ->
                        photo.bounds.left >= 0f && photo.bounds.right <= page.widthPoints &&
                            photo.bounds.top >= 0f && photo.bounds.bottom <= page.footer.top
                    }
                })
                plan.pages.forEach { page ->
                    val pagePhotos = page.elements.filterIsInstance<LayoutElement.Photo>()
                    pagePhotos.forEachIndexed { index, left ->
                        pagePhotos.drop(index + 1).forEach { right ->
                            val overlapWidth = minOf(left.bounds.right, right.bounds.right) -
                                maxOf(left.bounds.left, right.bounds.left)
                            val overlapHeight = minOf(left.bounds.bottom, right.bounds.bottom) -
                                maxOf(left.bounds.top, right.bounds.top)
                            assertFalse("Photo placements overlap on the same page",
                                overlapWidth > 0f && overlapHeight > 0f)
                        }
                    }
                }

                val result = PdfExportEngine.export(context, plan, destination, fixture::bitmap)
                assertEquals(photoHashesBefore, photoFiles.associate { it.name to sha256(it) })
                assertTrue("Exporter must release each decoded fixture bitmap", fixture.priorBitmapRecycled)
                assertEquals(docxHashBefore, sha256(inputDocx))
                assertTrue(result.byteCount > 0)
                assertTrue(result.pageCount > 1)
                result
            }.get(5, TimeUnit.MINUTES)

            assertTrue(destination.isFile)
            ParcelFileDescriptor.open(destination, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    assertEquals(exported.pageCount, renderer.pageCount)
                    assertEquals(20, footerLayouts.flatMap { page ->
                        page.elements.filterIsInstance<LayoutElement.Photo>().map { it.photo.id }
                    }.toSet().size)
                    repeat(renderer.pageCount) { pageIndex ->
                        renderer.openPage(pageIndex).use { pdfPage ->
                            val raster = Bitmap.createBitmap(
                                pdfPage.width, pdfPage.height, Bitmap.Config.ARGB_8888
                            )
                            try {
                                pdfPage.render(raster, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                val layoutPage = footerLayouts[pageIndex]
                                val ink = footerInkPixels(raster, layoutPage)
                                assertTrue("FotoLapor footer missing from page ${pageIndex + 1}", ink > 0)
                                assertEquals(0, footerGlyphMismatchCount(raster, layoutPage))
                                footerInkCounts += ink
                                val scaleX = raster.width / layoutPage.widthPoints
                                val scaleY = raster.height / layoutPage.heightPoints
                                layoutPage.elements.filterIsInstance<LayoutElement.Photo>().forEach { photo ->
                                    val source = BitmapFactory.decodeFile(
                                        File(inputs, "${photo.photo.id}.jpg").absolutePath
                                    ) ?: throw AssertionError("Photo ${photo.photo.id} must decode")
                                    try {
                                        val expected = source.getPixel(source.width / 2, source.height / 2)
                                        val x = (((photo.bounds.left + photo.bounds.right) / 2f) * scaleX)
                                            .toInt().coerceIn(0, raster.width - 1)
                                        val y = (((photo.bounds.top + photo.bounds.bottom) / 2f) * scaleY)
                                            .toInt().coerceIn(0, raster.height - 1)
                                        val actual = raster.getPixel(x, y)
                                        val error = maxOf(
                                            kotlin.math.abs(Color.red(expected) - Color.red(actual)),
                                            kotlin.math.abs(Color.green(expected) - Color.green(actual)),
                                            kotlin.math.abs(Color.blue(expected) - Color.blue(actual))
                                        )
                                        assertTrue("Photo ${photo.photo.id} is not visible at its PDF placement; RGB error=$error",
                                            error <= 40)
                                        photoCenterColorErrors += error
                                    } finally {
                                        source.recycle()
                                    }
                                }
                                File(evidence, "page-%02d.png".format(pageIndex + 1)).outputStream().use {
                                    assertTrue(raster.compress(Bitmap.CompressFormat.PNG, 100, it))
                                }
                            } finally {
                                raster.recycle()
                            }
                        }
                    }
                }
            }
            val photosJson = JSONArray()
            fixture.photos.forEach { photo ->
                photosJson.put(JSONObject()
                    .put("id", photo.id)
                    .put("category", photo.category)
                    .put("sha256", photoHashesBefore.getValue("${photo.id}.jpg")))
            }
            File(evidence, "benchmark.json").writeText(JSONObject()
                .put("testAsset", assetName)
                .put("inputDocxSha256", docxHashBefore)
                .put("wordAuthoredOrSaved", wordAuthoredOrSaved)
                .put("userAuthored", false)
                .put("sdk", Build.VERSION.SDK_INT)
                .put("airplaneMode", airplaneModeOn)
                .put("internetPermission", false)
                .put("photoCount", fixture.photos.size)
                .put("photos", photosJson)
                .put("pdfBytes", exported.byteCount)
                .put("pdfPageCount", exported.pageCount)
                .put("photoCenterColorErrors", JSONArray(photoCenterColorErrors))
                .put("footerInkPixelsByPage", JSONArray(footerInkCounts))
                .put("pdfRendererVerified", true)
                .put("sourceDocxUnchanged", docxHashBefore == sha256(inputDocx))
                .put("allPhotoSourcesUnchanged", photoHashesBefore ==
                    fixture.jpegFiles.associate { it.name to sha256(it) })
                .put("formalGate2", "IN_PROGRESS")
                .toString(2))
            File(evidence, "status.json").writeText(JSONObject()
                .put("evidenceDirectory", evidence.absolutePath)
                .put("instrumentation", "PASS")
                .put("pdfRenderer", "PASS")
                .put("photoVisibility", "PASS")
                .put("paginationAndFooter", "PASS")
                .put("manualPdfReview", "PENDING")
                .put("formalGate2", "IN_PROGRESS")
                .toString(2))
        } finally {
            worker.shutdownNow()
        }
    }


    private fun runTwentyPhotoPoc(requireAirplaneMode: Boolean) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val testAssets = instrumentation.context.assets
        val airplaneModeOn = Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
        if (requireAirplaneMode) {
            assertTrue("Enable airplane mode before running Gate 2", airplaneModeOn)
        }
        assertFalse("The application must not request INTERNET",
            context.packageManager.checkPermission(android.Manifest.permission.INTERNET, context.packageName) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED)

        val evidence = File(checkNotNull(context.getExternalFilesDir(null)),
            "gate2-evidence-${SystemClock.elapsedRealtime()}").apply { check(mkdirs()) }
        val inputDirectory = File(evidence, "test-inputs").apply { check(mkdirs()) }
        val photos = PhotoFixture.create(inputDirectory)
        val scalarValues = mapOf(
            "PETUGAS" to "QA Fixture",
            "TANGGAL" to "2026-11-06",
            "LOKASI" to "Jakarta dummy",
            "JUDUL" to "Inspeksi offline",
            "CATATAN" to "Catatan deterministik tanpa data pelanggan"
        )
        val worker = Executors.newSingleThreadExecutor()
        val destination = File(evidence, "gate2-output.pdf")
        val footerInkCounts = mutableListOf<Int>()
        var footerLayouts: List<LayoutPage> = emptyList()
        try {
            val exported = worker.submit<PdfExportResult> {
                check(Looper.myLooper() != Looper.getMainLooper())
                val fixtureStarted = SystemClock.elapsedRealtime()
                val fixtureFiles = photos.writeJpegs()
                val fixtureGenerationMillis = SystemClock.elapsedRealtime() - fixtureStarted
                assertEquals(20, fixtureFiles.size)
                assertEquals(10, photos.photos.count { it.heightPixels > it.widthPixels })
                assertEquals(10, photos.photos.count { it.widthPixels > it.heightPixels })

                val input = testAssets.open("FotoLapor-Contoh-Template.docx").use { it.readBytes() }
                val inputDocx = File(evidence, "input.docx").apply { writeBytes(input) }
                val importStarted = SystemClock.elapsedRealtime()
                val template = DocxImporter().import(input)
                val importMillis = SystemClock.elapsedRealtime() - importStarted
                val pssAfterImportKb = Debug.getPss()
                assertEquals(595f, template.pageWidthPoints, 0f)
                assertEquals(842f, template.pageHeightPoints, 0f)
                assertEquals(72f, template.pageMargins.leftPoints, 0f)
                assertEquals(72f, template.pageMargins.topPoints, 0f)
                assertEquals(72f, template.pageMargins.rightPoints, 0f)
                assertEquals(72f, template.pageMargins.bottomPoints, 0f)
                assertEquals(1, template.schemaVersion)
                assertTrue(template.scalarTokens.containsAll(setOf("PETUGAS", "TANGGAL", "LOKASI", "JUDUL", "CATATAN")))
                assertEquals(6, template.blocks.filterIsInstance<TokenBlock.Scalar>().size)
                assertEquals(4, template.blocks.count {
                    it is TokenBlock.PhotoList || it is TokenBlock.PhotoGrid || it is TokenBlock.PhotoCategory
                })
                assertTrue(template.headerText.any { it.contains("FOTOLAPOR") })
                assertTrue(template.tableCells.any { it.contains("Petugas") })
                assertTrue(template.imageParts.any { it.endsWith("logo.png") })
                val tables = template.bodyBlocks.filterIsInstance<TemplateBodyBlock.Table>()
                assertEquals(listOf(4, 1), tables.map { it.rows.size })
                assertTrue(tables[1].rows.single()[1].paragraphs.flatten()
                    .contains(TokenBlock.PhotoCategory("BEFORE")))

                val plan = LayoutPlanner.create(template, photos.photos, scalarValues)
                footerLayouts = plan.pages
                assertTrue(plan.pages.flatMap { it.elements }.any { it is LayoutElement.Image })
                assertTrue(plan.pages.all { page ->
                    page.elements.any { it is LayoutElement.Image } &&
                        page.elements.filterIsInstance<LayoutElement.Text>().any { it.text.contains("FOTOLAPOR") }
                })
                val placed = plan.pages.flatMap { page ->
                    page.elements.filterIsInstance<LayoutElement.Photo>().map { it.photo.id }
                }
                assertEquals((1..20).map { "P%02d".format(it) }, placed)
                val resolvedText = plan.pages.flatMap { page ->
                    page.elements.filterIsInstance<LayoutElement.Text>().map { it.text }
                }
                assertTrue(resolvedText.any { it.contains("QA Fixture") })
                assertTrue(resolvedText.any { it.contains("Jakarta dummy") })
                assertTrue(resolvedText.any { it.contains("Catatan deterministik") })
                assertTrue(resolvedText.any { it.contains("2026-11-06") })
                assertTrue(plan.pages.flatMap { it.elements }.count { it is LayoutElement.TableCell } >= 18)

                val photoHashesBefore = photos.jpegFiles.associate { it.name to sha256(it) }
                val exportStarted = SystemClock.elapsedRealtime()
                val result = PdfExportEngine.export(context, plan, destination, photos::bitmap)
                val exportMillis = SystemClock.elapsedRealtime() - exportStarted
                val photoHashesAfter = photos.jpegFiles.associate { it.name to sha256(it) }
                assertEquals(photoHashesBefore, photoHashesAfter)
                assertTrue("Photo bitmaps must be recycled between decodes", photos.priorBitmapRecycled)
                assertTrue(result.byteCount > 0)
                assertTrue(result.pageCount > 0)
                val photoDetails = JSONArray()
                photos.photos.forEach { photo ->
                    photoDetails.put(JSONObject()
                        .put("id", photo.id)
                        .put("category", photo.category)
                        .put("width", photo.widthPixels)
                        .put("height", photo.heightPixels)
                        .put("orientation", if (photo.heightPixels > photo.widthPixels) "portrait" else "landscape")
                        .put("captureTimestamp", photo.caption.substringAfter(' ').substringBefore('|').trim())
                        .put("sha256", photoHashesBefore.getValue("${photo.id}.jpg")))
                }
                JSONObject()
                    .put("sdk", Build.VERSION.SDK_INT)
                    .put("abi", Build.SUPPORTED_ABIS.firstOrNull().orEmpty())
                    .put("deviceFingerprint", Build.FINGERPRINT)
                    .put("appVersion", context.packageManager.getPackageInfo(context.packageName, 0).versionName)
                    .put("apkBytes", File(context.applicationInfo.sourceDir).length())
                    .put("inputDocxSha256", sha256(inputDocx))
                    .put("fixtureGenerationMillis", fixtureGenerationMillis)
                    .put("photoCount", photos.photos.size)
                    .put("photoFixtures", photoDetails)
                    .put("dummyMetadata", JSONObject(scalarValues))
                    .put("importMillis", importMillis)
                    .put("exportMillis", exportMillis)
                    .put("pssAfterImportKb", pssAfterImportKb)
                    .put("pssAfterExportKb", Debug.getPss())
                    .put("pssSampling", "Two snapshots only; not peak memory")
                    .put("photoBitmapLifecycleVerified", photos.priorBitmapRecycled)
                    .put("photoSourcesUnchanged", photoHashesBefore == photoHashesAfter)
                    .put("offlineAirplaneMode", airplaneModeOn)
                    .put("pdfBytes", result.byteCount)
                    .put("pdfPageCount", result.pageCount)
                    .put("candidateResults", JSONObject()
                        .put("boundedOoxmlPdfDocument", "MEASURED")
                        .put("apachePoi", "NOT_RUN")
                        .put("poiTl", "NOT_RUN")
                        .put("docx4j", "NOT_RUN"))
                    .put("runStatus", "PDF_RENDERED_PENDING_REVIEW")
                    .toString(2)
                    .let { File(evidence, "benchmark.json").writeText(it) }
                result
            }.get(5, TimeUnit.MINUTES)

            assertTrue(destination.isFile)
            ParcelFileDescriptor.open(destination, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    assertEquals(exported.pageCount, renderer.pageCount)
                    repeat(renderer.pageCount) { index ->
                        renderer.openPage(index).use { page ->
                            val bitmap = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                            try {
                                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                assertEquals(
                                    "PDF page must have an opaque white background on page ${index + 1}",
                                    Color.WHITE,
                                    bitmap.getPixel(10, 10)
                                )
                                val inkInFooter = footerInkPixels(bitmap, footerLayouts[index])
                                assertTrue("Branding footer missing on page ${index + 1}", inkInFooter > 0)
                                val footerGlyphMismatches = footerGlyphMismatchCount(
                                    bitmap, footerLayouts[index]
                                )
                                assertEquals(
                                    "Footer glyphs differ from exact branding on page ${index + 1}",
                                    0,
                                    footerGlyphMismatches
                                )
                                footerInkCounts += inkInFooter
                                File(evidence, "page-%02d.png".format(index + 1)).outputStream().use {
                                    assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
                                }
                            } finally {
                                bitmap.recycle()
                            }
                        }
                    }
                }
            }
            val benchmarkFile = File(evidence, "benchmark.json")
            val benchmark = JSONObject(benchmarkFile.readText())
                .put("pdfRendererVerified", true)
                .put("footerInkPixelsByPage", JSONArray(footerInkCounts))
                .put("runStatus", "RENDERED_PENDING_MANUAL_REVIEW")
            benchmarkFile.writeText(benchmark.toString(2))
            File(evidence, "status.json").writeText(JSONObject()
                .put("instrumentation", "PASS")
                .put("manualPdfReview", "PENDING")
                .put("formalGate2", "IN_PROGRESS")
                .put("pageCount", exported.pageCount)
                .toString(2))
        } finally {
            worker.shutdownNow()
        }
    }

    @Test fun exportsStressMatrixTenFiftyHundredAndThreeHundredPhotosOffline() {
        runStressMatrix(requireAirplaneMode = true, photoCounts = listOf(10, 50, 100, 300))
    }

    @Test fun exportsTenFiftyAndHundredPhotosWithCurrentNetworkState() {
        runStressMatrix(requireAirplaneMode = null, photoCounts = listOf(10, 50, 100))
    }

    @Test fun exportsOnePhotoOffline() {
        runStressMatrix(requireAirplaneMode = true, photoCounts = listOf(1))
    }

    @Test fun exportsRealisticMixedOrientationPhotosOfflineWithPaginationAndBranding() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        assertEquals("Run this characterization on the API36 baseline", 36, Build.VERSION.SDK_INT)
        assertEquals(
            "Offline characterization requires airplane mode",
            1,
            Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0)
        )
        assertFalse(
            "The application must not request INTERNET",
            context.packageManager.checkPermission(
                android.Manifest.permission.INTERNET, context.packageName
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        )
        assertFalse("PDF export must not block the UI thread", Looper.myLooper() == Looper.getMainLooper())

        val evidence = File(
            checkNotNull(context.getExternalFilesDir(null)),
            "gate2-realistic-photo-${SystemClock.elapsedRealtime()}"
        ).apply { check(mkdirs()) }
        val inputDirectory = File(evidence, "test-inputs").apply { check(mkdirs()) }
        val assets = instrumentation.context.assets
        fun hashBytes(bytes: ByteArray): String =
            MessageDigest.getInstance("SHA-256").digest(bytes)
                .joinToString("") { "%02x".format(it) }

        val expectedAssetHashes = mapOf(
            "hvac-repair.jpg" to "da6f901e0b21d63d2fc98e5a21300e8b21b80c40b42b50ac9cc5fb479b08f63d",
            "hvac-technician-960.jpg" to "c802bc6328dff1b32f28341b902c9069f4b34b96b93fbad4f24c87accaca2c2c",
            "electric-meter-960.jpg" to "334c76804de26bee145ab8ee580092d7cd2a6944a7b5f7d1f36a5beef8652227",
            "electric-meter-installation-960.jpg" to "25ce3de73ddc7f6090cd48680d5325a55f7f043f96acdec2d24ec8ba29e746f5"
        )
        val expectedDimensions = mapOf(
            "hvac-repair.jpg" to (750 to 1000),
            "hvac-technician-960.jpg" to (960 to 720),
            "electric-meter-960.jpg" to (960 to 1280),
            "electric-meter-installation-960.jpg" to (960 to 1289)
        )
        val assetBytes = expectedAssetHashes.keys.associateWith { assetName ->
            assets.open("realistic/$assetName").use { it.readBytes() }
        }
        val assetHashesBefore = assetBytes.mapValues { (_, bytes) -> hashBytes(bytes) }
        assertEquals(expectedAssetHashes, assetHashesBefore)

        data class RealisticPhoto(
            val id: String,
            val category: String,
            val assetName: String,
            val sourceFile: File,
            val layoutPhoto: LayoutPhoto,
            val sourceSha256: String
        )
        val assignments = listOf(
            "BEFORE" to "hvac-repair.jpg",
            "BEFORE" to "hvac-technician-960.jpg",
            "LIST" to "hvac-technician-960.jpg",
            "LIST" to "electric-meter-960.jpg",
            "GRID" to "electric-meter-960.jpg",
            "GRID" to "electric-meter-installation-960.jpg",
            "AFTER" to "electric-meter-installation-960.jpg",
            "AFTER" to "hvac-repair.jpg"
        )
        val realisticPhotos = assignments.mapIndexed { index, (category, assetName) ->
            val id = "R%02d".format(index + 1)
            val bytes = assetBytes.getValue(assetName)
            val sourceFile = File(inputDirectory, "$id.jpg").apply { writeBytes(bytes) }
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(sourceFile.absolutePath, bounds)
            val dimensions = expectedDimensions.getValue(assetName)
            assertEquals("Unexpected width for $assetName", dimensions.first, bounds.outWidth)
            assertEquals("Unexpected height for $assetName", dimensions.second, bounds.outHeight)
            val sourceHash = hashBytes(bytes)
            assertEquals(sourceHash, sha256(sourceFile))
            RealisticPhoto(
                id = id,
                category = category,
                assetName = assetName,
                sourceFile = sourceFile,
                layoutPhoto = LayoutPhoto(
                    id = id,
                    category = category,
                    widthPixels = bounds.outWidth,
                    heightPixels = bounds.outHeight,
                    caption = "$id | 2026-11-06 09:%02d | $category | offline fixture".format(index * 2)
                ),
                sourceSha256 = sourceHash
            )
        }
        assertEquals(8, realisticPhotos.size)
        assertEquals(6, realisticPhotos.count { it.layoutPhoto.heightPixels > it.layoutPhoto.widthPixels })
        assertEquals(2, realisticPhotos.count { it.layoutPhoto.widthPixels > it.layoutPhoto.heightPixels })
        assertEquals(
            listOf(2, 2, 2, 2),
            listOf("BEFORE", "LIST", "GRID", "AFTER").map { category ->
                realisticPhotos.count { it.category == category }
            }
        )

        val docxBytes = assets.open("FotoLapor-Contoh-Template.docx").use { it.readBytes() }
        val docxFile = File(evidence, "input.docx").apply { writeBytes(docxBytes) }
        val template = DocxImporter().import(docxBytes)
        assertTrue(template.blocks.contains(TokenBlock.PhotoList))
        assertTrue(template.blocks.filterIsInstance<TokenBlock.PhotoGrid>().any { it.columns == 2 })
        assertTrue(template.blocks.contains(TokenBlock.PhotoCategory("BEFORE")))
        assertTrue(template.blocks.contains(TokenBlock.PhotoCategory("AFTER")))
        val scalarValues = mapOf(
            "PETUGAS" to "QA realistic-photo fixture",
            "TANGGAL" to "2026-11-06",
            "LOKASI" to "Synthetic test location",
            "JUDUL" to "Offline field-work characterization",
            "CATATAN" to "CC0 fixtures; no customer or user data"
        )
        val layoutStarted = SystemClock.elapsedRealtime()
        val plan = LayoutPlanner.create(template, realisticPhotos.map { it.layoutPhoto }, scalarValues)
        val layoutMillis = SystemClock.elapsedRealtime() - layoutStarted
        assertTrue("Realistic mixed-orientation input must exercise pagination", plan.pages.size >= 2)

        fun overlaps(first: com.fotolapor.poc.layout.LayoutRect,
                      second: com.fotolapor.poc.layout.LayoutRect): Boolean =
            first.left < second.right && second.left < first.right &&
                first.top < second.bottom && second.top < first.bottom

        val plannedPhotoElements = plan.pages.flatMapIndexed { pageIndex, page ->
            page.elements.filterIsInstance<LayoutElement.Photo>().map { pageIndex to it }
        }
        val plannedPhotoIds = plannedPhotoElements.map { it.second.photo.id }
        assertEquals(realisticPhotos.map { it.id }.sorted(), plannedPhotoIds.sorted())
        assertEquals("Each realistic input must be placed exactly once", plannedPhotoIds.size,
            plannedPhotoIds.toSet().size)
        plan.pages.forEachIndexed { pageIndex, page ->
            val photosOnPage = page.elements.filterIsInstance<LayoutElement.Photo>()
            photosOnPage.forEachIndexed { index, photoElement ->
                val bounds = photoElement.bounds
                assertTrue(bounds.left >= template.pageMargins.leftPoints)
                assertTrue(bounds.right <= template.pageWidthPoints - template.pageMargins.rightPoints)
                assertTrue(bounds.top >= template.pageMargins.topPoints)
                assertTrue(bounds.bottom <= page.footer.top)
                assertFalse("Photo must not enter the fixed footer on page ${pageIndex + 1}",
                    overlaps(bounds, page.footer))
                photosOnPage.drop(index + 1).forEach { other ->
                    assertFalse("Photo boxes must not overlap on page ${pageIndex + 1}",
                        overlaps(bounds, other.bounds))
                }
                page.elements.filter {
                    it is LayoutElement.Text || it is LayoutElement.Image
                }.forEach { other ->
                    assertFalse("Photo overlaps text/template image on page ${pageIndex + 1}",
                        overlaps(bounds, other.bounds))
                }
            }
        }

        val sourceHashesBefore = realisticPhotos.associate { it.id to sha256(it.sourceFile) }
        val destination = File(evidence, "report-realistic-mixed-orientation.pdf")
        val callbacks = mutableListOf<String>()
        var previousPhotoBitmap: Bitmap? = null
        var lastPhotoBitmap: Bitmap? = null
        var maxSampledPssKb = Debug.getPss()
        var pssSamplesAfterDecode = 0
        val exportStarted = SystemClock.elapsedRealtime()
        val exported = PdfExportEngine.export(context, plan, destination) { requestedPhoto ->
            assertTrue(
                "Exporter must recycle each realistic photo bitmap before requesting the next",
                previousPhotoBitmap?.isRecycled != false
            )
            val fixture = realisticPhotos.single { it.id == requestedPhoto.id }
            val bitmap = BitmapFactory.decodeFile(fixture.sourceFile.absolutePath)
                ?: throw AssertionError("Unable to decode realistic fixture ${fixture.id}")
            previousPhotoBitmap = bitmap
            lastPhotoBitmap = bitmap
            assertEquals(fixture.layoutPhoto.widthPixels, bitmap.width)
            assertEquals(fixture.layoutPhoto.heightPixels, bitmap.height)
            callbacks += requestedPhoto.id
            maxSampledPssKb = maxOf(maxSampledPssKb, Debug.getPss())
            pssSamplesAfterDecode++
            bitmap
        }
        val exportMillis = SystemClock.elapsedRealtime() - exportStarted
        assertEquals("Every placed photo must be sent to the renderer once", plannedPhotoIds, callbacks)
        assertEquals(realisticPhotos.size, callbacks.size)
        assertTrue("The final photo bitmap must be recycled by PdfExportEngine",
            lastPhotoBitmap?.isRecycled == true)
        assertEquals(sourceHashesBefore, realisticPhotos.associate { it.id to sha256(it.sourceFile) })
        val assetHashesAfter = expectedAssetHashes.keys.associateWith { assetName ->
            val bytes = assets.open("realistic/$assetName").use { it.readBytes() }
            hashBytes(bytes)
        }
        assertEquals("Packaged CC0 source assets must remain unchanged", assetHashesBefore, assetHashesAfter)
        assertTrue(destination.isFile && destination.length() > 0L)
        assertEquals(destination.length(), exported.byteCount)
        assertEquals(plan.pages.size, exported.pageCount)

        val renderedPageDirectory = File(evidence, "pdf-pages").apply { check(mkdirs()) }
        val footerInkByPage = mutableListOf<Int>()
        val visibilityByPhoto = JSONObject()
        ParcelFileDescriptor.open(destination, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                assertEquals("PDF viewer page count must match pagination plan",
                    plan.pages.size, renderer.pageCount)
                repeat(renderer.pageCount) { pageIndex ->
                    renderer.openPage(pageIndex).use { page ->
                        val raster = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                        try {
                            page.render(raster, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            val pageLayout = plan.pages[pageIndex]
                            val footerInk = footerInkPixels(raster, pageLayout)
                            assertTrue("Branding footer must have ink on page ${pageIndex + 1}", footerInk > 0)
                            assertEquals(
                                "Footer raster must exactly match mandatory FotoLapor branding on page ${pageIndex + 1}",
                                0,
                                footerGlyphMismatchCount(raster, pageLayout)
                            )
                            footerInkByPage += footerInk
                            pageLayout.elements.filterIsInstance<LayoutElement.Photo>().forEach { placement ->
                                val fixture = realisticPhotos.single { it.id == placement.photo.id }
                                val matchedSamples = assertRealisticPhotoVisibleInPdfRaster(
                                    fixture.sourceFile, raster, pageLayout, placement
                                )
                                visibilityByPhoto.put(placement.photo.id, JSONObject()
                                    .put("asset", fixture.assetName)
                                    .put("category", fixture.category)
                                    .put("sourceSha256", fixture.sourceSha256)
                                    .put("matchedSourceSamples", matchedSamples)
                                    .put("sampleGrid", "9x9"))
                            }
                            File(renderedPageDirectory, "page-%03d.png".format(pageIndex + 1))
                                .outputStream().use { output ->
                                    assertTrue(raster.compress(Bitmap.CompressFormat.PNG, 100, output))
                                }
                        } finally {
                            raster.recycle()
                        }
                    }
                }
            }
        }
        assertEquals(realisticPhotos.size, visibilityByPhoto.length())
        assertEquals(plan.pages.size, footerInkByPage.size)
        val sourceHashesAfter = realisticPhotos.associate { it.id to sha256(it.sourceFile) }
        assertEquals(sourceHashesBefore, sourceHashesAfter)

        File(evidence, "photo-visibility.json").writeText(visibilityByPhoto.toString(2))
        File(evidence, "benchmark.json").writeText(JSONObject()
            .put("apiLevel", Build.VERSION.SDK_INT)
            .put("deviceFingerprint", Build.FINGERPRINT)
            .put("abi", Build.SUPPORTED_ABIS.firstOrNull().orEmpty())
            .put("offlineAirplaneMode", true)
            .put("applicationHasInternetPermission", false)
            .put("templateSha256", sha256(docxFile))
            .put("fixturePhotoCount", realisticPhotos.size)
            .put("uniqueCc0AssetCount", assetHashesBefore.size)
            .put("photoFixtures", JSONArray(realisticPhotos.map { fixture ->
                JSONObject()
                    .put("id", fixture.id)
                    .put("category", fixture.category)
                    .put("asset", fixture.assetName)
                    .put("widthPixels", fixture.layoutPhoto.widthPixels)
                    .put("heightPixels", fixture.layoutPhoto.heightPixels)
                    .put("orientation", if (fixture.layoutPhoto.heightPixels > fixture.layoutPhoto.widthPixels)
                        "portrait" else "landscape")
                    .put("sourceSha256", fixture.sourceSha256)
            }))
            .put("layoutPlanningMillis", layoutMillis)
            .put("pdfExportMillis", exportMillis)
            .put("pdfPageCount", exported.pageCount)
            .put("pdfBytes", exported.byteCount)
            .put("pdfSha256", sha256(destination))
            .put("placedPhotoIds", JSONArray(plannedPhotoIds))
            .put("rendererCallbackIds", JSONArray(callbacks))
            .put("renderedPhotoCount", callbacks.size)
            .put("visibleSourceSamplesByPhoto", visibilityByPhoto)
            .put("footerInkPixelsByPage", JSONArray(footerInkByPage))
            .put("singlePhotoBitmapLifecycleVerified", lastPhotoBitmap?.isRecycled == true)
            .put("decodedBitmapPssSamples", pssSamplesAfterDecode)
            .put("maxSampledProcessPssKb", maxSampledPssKb)
            .put("pssSampling", "Before export and after each single-photo decode; sampled process PSS, not continuous peak or Java heap")
            .put("allCopiedPhotoHashesUnchanged", true)
            .put("packagedAssetHashesUnchanged", true)
            .put("pdfRendererOpenedEveryPage", true)
            .put("mandatoryFooterExactOnEveryPage", true)
            .put("formalGate2", "IN_PROGRESS")
            .toString(2))
        File(evidence, "status.json").writeText(JSONObject()
            .put("instrumentation", "PASS")
            .put("pdfRenderer", "PASS")
            .put("photoVisibility", "PASS")
            .put("photoSourcePreservation", "PASS")
            .put("pagination", "PASS")
            .put("footerEveryPage", "PASS")
            .put("formalGate2", "IN_PROGRESS")
            .toString(2))
    }
    @Test fun doesNotCountOneBrightPdfPixelMultipleTimesForPhotoLabel() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val sourceDirectory = File(context.cacheDir,
            "single-bright-pixel-${SystemClock.elapsedRealtime()}").apply { check(mkdirs()) }
        val fixture = PhotoFixture.create(sourceDirectory, 1)
        val sourceFile = fixture.writeJpegs().single()
        val template = InstrumentationRegistry.getInstrumentation().context.assets
            .open("FotoLapor-Contoh-Template.docx").use { DocxImporter().import(it.readBytes()) }
        val page = LayoutPlanner.create(template, fixture.photos, mapOf(
            "PETUGAS" to "Raster regression",
            "TANGGAL" to "2026-11-06",
            "LOKASI" to "Synthetic",
            "JUDUL" to "Single raster pixel",
            "CATATAN" to "Synthetic"
        )).pages.first { planPage -> planPage.elements.any { it is LayoutElement.Photo } }
        val photo = page.elements.filterIsInstance<LayoutElement.Photo>().single()
        val renderedPage = Bitmap.createBitmap(
            page.widthPoints.toInt(), page.heightPoints.toInt(), Bitmap.Config.ARGB_8888
        )
        try {
            renderedPage.eraseColor(Color.BLACK)
            val source = BitmapFactory.decodeFile(sourceFile.absolutePath)
                ?: throw AssertionError("Synthetic photo must decode")
            try {
                val labelSourcePixels = mutableListOf<Pair<Int, Int>>()
                val labelRight = minOf(source.width / 3, 96)
                val labelBottom = minOf(source.height / 5, 80)
                for (y in 0 until labelBottom) {
                    for (x in 0 until labelRight) {
                        val pixel = source.getPixel(x, y)
                        if (Color.red(pixel) >= 200 && Color.green(pixel) >= 200 &&
                            Color.blue(pixel) >= 200
                        ) {
                            labelSourcePixels += x to y
                        }
                    }
                }
                val bounds = photo.bounds
                val imageScale = minOf(
                    (bounds.right - bounds.left) / source.width,
                    (bounds.bottom - bounds.top) / source.height
                )
                val drawnLeft = (bounds.left + bounds.right - source.width * imageScale) / 2f
                val drawnTop = (bounds.top + bounds.bottom - source.height * imageScale) / 2f
                val mappedLabelPixels = labelSourcePixels.map { (sourceX, sourceY) ->
                    val x = ((drawnLeft + (sourceX + 0.5f) * imageScale) *
                        renderedPage.width / page.widthPoints).toInt()
                    val y = ((drawnTop + (sourceY + 0.5f) * imageScale) *
                        renderedPage.height / page.heightPoints).toInt()
                    x to y
                }.toSet()
                val singleBrightPixel = mappedLabelPixels.firstOrNull { (candidateX, candidateY) ->
                    mappedLabelPixels.count { (x, y) ->
                        kotlin.math.abs(x - candidateX) <= 1 &&
                            kotlin.math.abs(y - candidateY) <= 1
                    } >= 3
                } ?: throw AssertionError("Synthetic source label must contain a neighboring pixel cluster")
                renderedPage.setPixel(singleBrightPixel.first, singleBrightPixel.second, Color.WHITE)
            } finally {
                source.recycle()
            }
            val failure = runCatching {
                assertPhotoLabelVisibleInPdfRaster(sourceFile, renderedPage, page, photo)
            }.exceptionOrNull()
            assertTrue(
                "One bright PDF pixel must not satisfy three source-label matches",
                failure is AssertionError &&
                    failure.message.orEmpty().contains("PDF raster must retain multiple pixels")
            )
        } finally {
            renderedPage.recycle()
            sourceDirectory.deleteRecursively()
        }
    }

    @Test fun doesNotAcceptBlankWhiteMarkerAsVisibleP01Glyph() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val sourceDirectory = File(context.cacheDir,
            "blank-p01-marker-${SystemClock.elapsedRealtime()}").apply { check(mkdirs()) }
        val fixture = PhotoFixture.create(sourceDirectory, 1)
        val sourceFile = fixture.writeJpegs().single()
        val template = instrumentation.context.assets
            .open("FotoLapor-Contoh-Template.docx").use { DocxImporter().import(it.readBytes()) }
        val page = LayoutPlanner.create(template, fixture.photos, mapOf(
            "PETUGAS" to "Raster regression",
            "TANGGAL" to "2026-11-06",
            "LOKASI" to "Synthetic",
            "JUDUL" to "Blank P01 marker",
            "CATATAN" to "Synthetic"
        )).pages.first { planPage -> planPage.elements.any { it is LayoutElement.Photo } }
        val photo = page.elements.filterIsInstance<LayoutElement.Photo>().single()
        val renderedPage = Bitmap.createBitmap(
            page.widthPoints.toInt(), page.heightPoints.toInt(), Bitmap.Config.ARGB_8888
        )
        try {
            renderedPage.eraseColor(Color.BLACK)
            val source = BitmapFactory.decodeFile(sourceFile.absolutePath)
                ?: throw AssertionError("Synthetic photo must decode")
            try {
                val bounds = photo.bounds
                val imageScale = minOf(
                    (bounds.right - bounds.left) / source.width,
                    (bounds.bottom - bounds.top) / source.height
                )
                val drawnLeft = (bounds.left + bounds.right - source.width * imageScale) / 2f
                val drawnTop = (bounds.top + bounds.bottom - source.height * imageScale) / 2f
                val scaleX = renderedPage.width / page.widthPoints
                val scaleY = renderedPage.height / page.heightPoints
                for (sourceY in 8 until minOf(source.height, 60)) {
                    for (sourceX in 8 until minOf(source.width, 120)) {
                        val x = ((drawnLeft + (sourceX + 0.5f) * imageScale) * scaleX)
                            .toInt().coerceIn(0, renderedPage.width - 1)
                        val y = ((drawnTop + (sourceY + 0.5f) * imageScale) * scaleY)
                            .toInt().coerceIn(0, renderedPage.height - 1)
                        renderedPage.setPixel(x, y, Color.WHITE)
                    }
                }
            } finally {
                source.recycle()
            }
            val failure = runCatching {
                assertPhotoLabelVisibleInPdfRaster(sourceFile, renderedPage, page, photo)
            }.exceptionOrNull()
            assertTrue(
                "A blank white label block must fail P01 glyph validation",
                failure is AssertionError &&
                    failure.message.orEmpty().contains("P01 glyph must be visible")
            )
        } finally {
            renderedPage.recycle()
            sourceDirectory.deleteRecursively()
        }
    }


    private fun runStressMatrix(requireAirplaneMode: Boolean?, photoCounts: List<Int>) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        assertFalse("Stress export must not block the UI thread", Looper.myLooper() == Looper.getMainLooper())
        val airplaneModeOn = Settings.Global.getInt(
            context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0
        ) == 1
        requireAirplaneMode?.let { expected ->
            assertEquals("Unexpected airplane-mode state for this stress profile", expected, airplaneModeOn)
        }
        assertFalse(context.packageManager.checkPermission(
            android.Manifest.permission.INTERNET, context.packageName
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED)
        val evidence = File(checkNotNull(context.getExternalFilesDir(null)),
            "fotolapor-stress-${SystemClock.elapsedRealtime()}").apply { check(mkdirs()) }
        val input = instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx")
            .use { it.readBytes() }
        val template = DocxImporter().import(input)
        val scalarValues = mapOf(
            "PETUGAS" to "Stress Fixture",
            "TANGGAL" to "2026-11-06",
            "LOKASI" to "Synthetic location",
            "JUDUL" to "Offline scale characterization",
            "CATATAN" to "Synthetic test only"
        )
        val runs = JSONArray()

        photoCounts.forEach { photoCount ->
            val runDirectory = File(evidence, "$photoCount-photos").apply { check(mkdirs()) }
            val fixture = PhotoFixture.create(runDirectory, photoCount)
            val fixtureStarted = SystemClock.elapsedRealtime()
            fixture.writeJpegs()
            val fixtureMillis = SystemClock.elapsedRealtime() - fixtureStarted
            val sourceHashesBefore = fixture.jpegFiles.associate { it.name to sha256(it) }

            val layoutStarted = SystemClock.elapsedRealtime()
            val plan = LayoutPlanner.create(template, fixture.photos, scalarValues)
            val layoutMillis = SystemClock.elapsedRealtime() - layoutStarted
            val placedIds = plan.pages.flatMap { page ->
                page.elements.filterIsInstance<LayoutElement.Photo>().map { it.photo.id }
            }
            assertEquals("Every source photo must be placed at $photoCount", photoCount, placedIds.size)
            assertEquals("No source photo may be duplicated at $photoCount", photoCount, placedIds.toSet().size)

            if (photoCount == 1) {
                assertEquals("One-photo PDF must plan exactly its sole source photo", listOf("P01"), placedIds)
            }
            val destination = File(runDirectory, "report-$photoCount.pdf")
            val pssBeforeExportKb = Debug.getPss()
            var maxSampledPssDuringExportKb = pssBeforeExportKb
            var pssSamplesAfterPhotoDecode = 0
            val photoBitmapCallbacks = mutableListOf<String>()
            val exportStarted = SystemClock.elapsedRealtime()
            val exported = PdfExportEngine.export(context, plan, destination) { photo ->
                photoBitmapCallbacks += photo.id
                val bitmap = fixture.bitmap(photo)
                maxSampledPssDuringExportKb = maxOf(maxSampledPssDuringExportKb, Debug.getPss())
                pssSamplesAfterPhotoDecode++
                bitmap
            }
            val exportMillis = SystemClock.elapsedRealtime() - exportStarted
            val pssAfterExportKb = Debug.getPss()
            maxSampledPssDuringExportKb = maxOf(maxSampledPssDuringExportKb, pssAfterExportKb)
            assertEquals("One post-decode PSS sample is expected per photo", photoCount, pssSamplesAfterPhotoDecode)
            assertEquals(
                "Every planned photo must be supplied to the PDF renderer exactly once",
                placedIds,
                photoBitmapCallbacks
            )
            if (photoCount == 1) {
                assertEquals("One-photo PDF must decode and render exactly one source photo",
                    listOf("P01"), photoBitmapCallbacks)
            }
            assertTrue(destination.isFile && exported.byteCount > 0)
            assertEquals(plan.pages.size, exported.pageCount)
            if (photoCount == 1) {
                // The single photo may legitimately continue onto a second page when the template body
                // already fills the first one; what must never happen is an empty page or a lost photo.
                assertTrue(
                    "Every planned page must carry content at 1 photo",
                    plan.pages.all { it.elements.isNotEmpty() },
                )
                assertEquals(
                    "The sole available photo is placed exactly once",
                    1,
                    plan.pages.sumOf { page -> page.elements.count { it is LayoutElement.Photo } },
                )
            }
            assertTrue("Decoded bitmaps must be recycled at $photoCount photos", fixture.priorBitmapRecycled)
            assertEquals(sourceHashesBefore, fixture.jpegFiles.associate { it.name to sha256(it) })

            val footerInkByPage = mutableListOf<Int>()
            var singlePhotoRasterSampleArgb: Int? = null
            var singlePhotoSourceLabelMatches = 0
            ParcelFileDescriptor.open(destination, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    assertEquals(exported.pageCount, renderer.pageCount)
                    repeat(renderer.pageCount) { pageIndex ->
                        renderer.openPage(pageIndex).use { page ->
                            val bitmap = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                            try {
                                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                assertEquals(Color.WHITE, bitmap.getPixel(10, 10))
                                if (photoCount == 1) {
                                    val pageLayout = plan.pages[pageIndex]
                                    val pagePhotos = pageLayout.elements.filterIsInstance<LayoutElement.Photo>()
                                    if (pagePhotos.isNotEmpty()) {
                                        assertEquals("Exactly one photo is planned for the one-photo PDF", 1, pagePhotos.size)
                                        val photoElement = pagePhotos.single()
                                        val bounds = photoElement.bounds
                                        val sampleX = (((bounds.left + bounds.right) / 2f /
                                            pageLayout.widthPoints) * bitmap.width).toInt().coerceIn(0, bitmap.width - 1)
                                        val sampleY = (((bounds.top + bounds.bottom) / 2f /
                                            pageLayout.heightPoints) * bitmap.height).toInt().coerceIn(0, bitmap.height - 1)
                                        val pixel = bitmap.getPixel(sampleX, sampleY)
                                        assertTrue(
                                            "Rendered one-photo center must contain the dark synthetic image, got 0x%08X"
                                                .format(pixel),
                                            Color.red(pixel) < 48 && Color.green(pixel) < 48 && Color.blue(pixel) < 48
                                        )
                                        singlePhotoRasterSampleArgb = pixel
                                        singlePhotoSourceLabelMatches = assertPhotoLabelVisibleInPdfRaster(
                                            fixture.jpegFiles.single(), bitmap, pageLayout, photoElement
                                        )
                                        File(runDirectory, "single-photo-page-%03d.png".format(pageIndex + 1))
                                            .outputStream().use { output ->
                                                assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
                                            }
                                    }
                                }
                                val inkInFooter = footerInkPixels(bitmap, plan.pages[pageIndex])
                                assertTrue("Footer missing on page ${pageIndex + 1} at $photoCount photos",
                                    inkInFooter > 0)
                                footerInkByPage += inkInFooter
                                if (pageIndex == 0 || pageIndex == renderer.pageCount - 1) {
                                    File(runDirectory, "page-%03d.png".format(pageIndex + 1))
                                        .outputStream().use { output ->
                                            assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
                                        }
                                }
                            } finally {
                                bitmap.recycle()
                            }
                        }
                    }
                }
            }
            assertTrue(
                "The one-photo PDF must render its single source image",
                photoCount != 1 || singlePhotoRasterSampleArgb != null
            )
            assertTrue(
                "The P01 source label must appear as multiple matching PDF pixels",
                photoCount != 1 || singlePhotoSourceLabelMatches >= 3
            )

            runs.put(JSONObject()
                .put("photoCount", photoCount)
                .put("fixtureGenerationMillis", fixtureMillis)
                .put("layoutPlanningMillis", layoutMillis)
                .put("pdfExportMillis", exportMillis)
                .put("pageCount", exported.pageCount)
                .put("pdfBytes", exported.byteCount)
                .put("pssDeltaKb", pssAfterExportKb - pssBeforeExportKb)
                .put("maxSampledPssDuringExportKb", maxSampledPssDuringExportKb)
                .put("pssSamplesAfterPhotoDecode", pssSamplesAfterPhotoDecode)
                .put("pssSampling", "Before/after export and after each photo decode; sampled process PSS, not continuous peak or Java heap")
                .put("pdfRendererPageCountVerified", true)
                .put("footerInkPixelsByPage", JSONArray(footerInkByPage))
                .put("photoBitmapCallbacks", JSONArray(photoBitmapCallbacks))
                .put("renderedPhotoCount", photoBitmapCallbacks.size)
                .put("photoSourceHashesUnchanged", true)
                .put("singleDecodedBitmapLifecycleVerified", true)
                .put("singlePhotoRasterVerified", photoCount != 1 ||
                    (singlePhotoRasterSampleArgb != null && singlePhotoSourceLabelMatches >= 3))
                .put("singlePhotoSourceLabelMatchedPixels", singlePhotoSourceLabelMatches)
                .put("singlePhotoRasterSampleArgb", singlePhotoRasterSampleArgb ?: JSONObject.NULL))
        }

        File(evidence, "benchmark.json").writeText(JSONObject()
            .put("deviceFingerprint", Build.FINGERPRINT)
            .put("sdk", Build.VERSION.SDK_INT)
            .put("abi", Build.SUPPORTED_ABIS.firstOrNull().orEmpty())
            .put("offlineAirplaneMode", airplaneModeOn)
            .put("photoCounts", JSONArray(photoCounts))
            .put("runs", runs)
            .toString(2))
        File(evidence, "status.json").writeText(JSONObject()
            .put("instrumentation", "PASS")
            .put("pdfRenderer", "PASS")
            .put("formalGate2", "IN_PROGRESS")
            .toString(2))
    }

    @Test fun rejectsInvalidDocxInputs() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val importer = DocxImporter()
        listOf(
            "invalid/not-docx.docx" to ImportErrorCode.NOT_DOCX,
            "invalid/corrupt-package.docx" to ImportErrorCode.PACKAGE_CORRUPT
        ).forEach { (asset, expected) ->
            val error = runCatching {
                importer.import(instrumentation.context.assets.open(asset).use { it.readBytes() })
            }.exceptionOrNull()
            assertTrue("Expected ImportException for $asset", error is ImportException)
            assertEquals(expected, (error as ImportException).code)
        }
    }
    @Test fun rejectsDocumentTypeDeclarationsWithoutExternalDiskReadsOnAndroid() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val source = instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx")
            .use { it.readBytes() }
        val xml = """<!DOCTYPE w:document [<!ENTITY local SYSTEM "file:///dev/null/fotolapor-should-never-be-opened">]><w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body><w:p><w:r><w:t>&local;</w:t></w:r></w:p>${supportedSectionXml()}</w:body></w:document>"""
            .toByteArray(Charsets.UTF_8)
        val candidate = replaceZipPart(source, "word/document.xml", xml)
        val observesDiskReads = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P
        val previousPolicy = android.os.StrictMode.getThreadPolicy()
        val diskReadViolations = mutableListOf<String>()
        try {
            if (observesDiskReads) {
                android.os.StrictMode.setThreadPolicy(
                    android.os.StrictMode.ThreadPolicy.Builder()
                        .detectDiskReads()
                        .penaltyListener(
                            java.util.concurrent.Executor { command -> command.run() },
                            android.os.StrictMode.OnThreadViolationListener { violation ->
                                diskReadViolations += violation.toString()
                            }
                        )
                        .build()
                )
            }
            val error = runCatching { DocxImporter().import(candidate) }.exceptionOrNull()
            assertTrue("Expected an import exception for a DOCTYPE declaration", error is ImportException)
            assertEquals(ImportErrorCode.XML_NOT_SUPPORTED, (error as ImportException).code)
            if (observesDiskReads) {
                assertTrue("DOCTYPE processing attempted a disk read: $diskReadViolations", diskReadViolations.isEmpty())
            }
        } finally {
            android.os.StrictMode.setThreadPolicy(previousPolicy)
        }
    }

    @Test fun rejectsExternalRelationshipsOnAndroid() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val source = instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx")
            .use { it.readBytes() }
        val relationshipPart = "word/_rels/header1.xml.rels"
        val relationshipXml = String(readZipPart(source, relationshipPart), Charsets.UTF_8)
        assertTrue(
            "Fixture must contain the internally resolvable logo relationship",
            relationshipXml.contains("""Target="media/logo.png"""") &&
                readZipPart(source, "word/media/logo.png").isNotEmpty()
        )
        val closeTag = "</Relationships>"
        assertEquals(1, Regex(Regex.escape(closeTag)).findAll(relationshipXml).count())
        val injectedRelationship = """<Relationship Id="rIdFotoLaporExternalProbe" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/logo.png" TargetMode="External"/>"""
        val mutatedRelationships = relationshipXml.replace(
            closeTag, "$injectedRelationship$closeTag"
        ).toByteArray(Charsets.UTF_8)
        val candidate = replaceZipPart(source, relationshipPart, mutatedRelationships)
        val error = runCatching { DocxImporter().import(candidate) }.exceptionOrNull()
        assertTrue("Expected an external relationship rejection, got $error", error is ImportException)
        assertEquals(ImportErrorCode.UNSAFE_RELATIONSHIP, (error as ImportException).code)
    }

    @Test fun rejectsExternalRelationshipsInRootAndDocumentPartsOnAndroid() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val source = instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx")
            .use { it.readBytes() }
        val relationshipCases = listOf(
            Triple(
                "_rels/.rels",
                "word/document.xml",
                "http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument"
            ),
            Triple(
                "word/_rels/document.xml.rels",
                "styles.xml",
                "http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles"
            )
        )

        relationshipCases.forEach { (relationshipPart, target, relationshipType) ->
            val relationshipXml = String(readZipPart(source, relationshipPart), Charsets.UTF_8)
            val targetPart = if (relationshipPart == "_rels/.rels") target else "word/$target"
            assertTrue(
                "$relationshipPart must contain the valid internal target $target",
                relationshipXml.contains("Target=\"$target\"") &&
                    readZipPart(source, targetPart).isNotEmpty()
            )
            val closeTag = "</Relationships>"
            assertEquals(1, Regex(Regex.escape(closeTag)).findAll(relationshipXml).count())
            val injectedRelationship =
                """<Relationship Id="rIdFotoLaporExternalProbe" Type="$relationshipType" Target="$target" TargetMode="External"/>"""
            val mutatedRelationships = relationshipXml.replace(
                closeTag, "$injectedRelationship$closeTag"
            ).toByteArray(Charsets.UTF_8)
            val candidate = replaceZipPart(source, relationshipPart, mutatedRelationships)
            val error = runCatching { DocxImporter().import(candidate) }.exceptionOrNull()
            assertTrue(
                "$relationshipPart: expected external relationship rejection, got $error",
                error is ImportException
            )
            assertEquals(
                "$relationshipPart: external relationship must have stable unsafe classification",
                ImportErrorCode.UNSAFE_RELATIONSHIP,
                (error as ImportException).code
            )
        }
    }

    @Test fun acceptsOnlyOmittedOrInternalRelationshipTargetModeOnAndroid() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val source = instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx")
            .use { it.readBytes() }
        val relationshipPart = "word/_rels/header1.xml.rels"
        val relationshipXml = String(readZipPart(source, relationshipPart), Charsets.UTF_8)
        val targetAttribute = """Target="media/logo.png""""
        assertEquals(1, Regex(Regex.escape(targetAttribute)).findAll(relationshipXml).count())
        assertTrue(
            "The unmodified BMAD DOCX is the valid omitted-mode control",
            runCatching { DocxImporter().import(source) }.isSuccess
        )

        fun candidateWithMode(mode: String) = replaceZipPart(
            source,
            relationshipPart,
            relationshipXml.replace(
                targetAttribute, "$targetAttribute TargetMode=\"$mode\""
            ).toByteArray(Charsets.UTF_8)
        )

        assertTrue(
            "Explicit TargetMode=Internal must remain supported",
            runCatching { DocxImporter().import(candidateWithMode("Internal")) }.isSuccess
        )
        listOf("external", "Unexpected").forEach { mode ->
            val error = runCatching { DocxImporter().import(candidateWithMode(mode)) }.exceptionOrNull()
            assertTrue("$mode must be rejected as an unsafe relationship, got $error", error is ImportException)
            assertEquals(
                "$mode must have stable unsafe-relationship classification",
                ImportErrorCode.UNSAFE_RELATIONSHIP,
                (error as ImportException).code
            )
        }
    }

    @Test fun importsXmlAtNodeLimitOnAndroid() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val source = instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx")
            .use { it.readBytes() }
        val partName = "word/document.xml"
        val documentRelationships = String(
            readZipPart(source, "word/_rels/document.xml.rels"),
            Charsets.UTF_8
        )
        val headerRelationshipId = documentHeaderRelationshipId(documentRelationships)
        val sectionXml = supportedSectionXml()
            .replace(
                "<w:sectPr>",
                """<w:sectPr><w:headerReference w:type="default" r:id="$headerRelationshipId"/>"""
            )
            .replace(
                """<w:pgSz w:w="11906" w:h="16838"/>""",
                """<w:pgSz w:w="11906" w:h="16838"></w:pgSz>"""
            )
        val nodeLimit = 100_000
        val runXml = "<w:r><w:t></w:t></w:r>"
        val twoEventRunXml = "<w:r></w:r>"

        fun makeDocument(runCount: Int, twoEventRunCount: Int): ByteArray {
            val runs = runXml.repeat(runCount)
            val twoEventRuns = twoEventRunXml.repeat(twoEventRunCount)
            return """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><w:body><w:p><w:r><w:t>Node boundary baseline</w:t></w:r>$runs$twoEventRuns</w:p>$sectionXml</w:body></w:document>"""
                .toByteArray(Charsets.UTF_8)
        }


        fun parserStats(xml: ByteArray): Triple<Int, Int, Int> {
            val parser = org.xmlpull.v1.XmlPullParserFactory.newInstance().apply {
                isNamespaceAware = true
                isValidating = false
            }.newPullParser()
            parser.setFeature(org.xmlpull.v1.XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
            parser.setInput(java.io.ByteArrayInputStream(xml), "UTF-8")
            var nodes = 0
            var depth = 0
            var maximumDepth = 0
            while (parser.eventType != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
                nodes++
                when (parser.eventType) {
                    org.xmlpull.v1.XmlPullParser.START_TAG -> {
                        depth++
                        maximumDepth = maxOf(maximumDepth, depth)
                    }
                    org.xmlpull.v1.XmlPullParser.END_TAG -> depth--
                }
                parser.next()
            }
            return Triple(nodes, maximumDepth, depth)
        }
        val baselineXml = makeDocument(runCount = 0, twoEventRunCount = 0)
        val baselineStats = parserStats(baselineXml)
        assertTrue("Baseline document must be below the XML event cap",
            baselineStats.first < nodeLimit)
        val remainingEvents = nodeLimit - baselineStats.first
        assertEquals("Remaining events must be representable by run start/end events",
            0, remainingEvents % 2)
        assertEquals("An empty run must contribute one start and one end event",
            baselineStats.first + 2, parserStats(makeDocument(0, 1)).first)

        val twoEventRunCount = (remainingEvents % 4) / 2
        val runCount = (remainingEvents - twoEventRunCount * 2) / 4
        val xml = makeDocument(runCount, twoEventRunCount)

        val stats = parserStats(xml)
        assertEquals("Fixture must reach the importer's exact event count",
            nodeLimit, stats.first)
        assertTrue("Fixture nesting depth must remain below the independent 64-level cap",
            stats.second <= 64)
        assertEquals("XML nesting must balance", 0, stats.third)
        assertTrue("Main document XML must stay below its independent 4 MiB byte cap",
            xml.size < 4 * 1024 * 1024)

        val candidate = replaceZipPart(
            source, partName, xml, java.util.zip.Deflater.NO_COMPRESSION
        )
        val entries = zipEntrySizesStreaming(candidate)
        val documentSizes = checkNotNull(entries[partName])
        assertEquals(xml.size.toLong(), documentSizes.first)
        assertTrue("Exact-node fixture package must remain below 20 MiB",
            candidate.size.toLong() < 20L * 1024 * 1024)
        assertTrue("Exact-node fixture expansion must remain below 64 MiB",
            entries.values.sumOf { it.first } < 64L * 1024 * 1024)
        assertTrue("Exact-node fixture must have at most 512 ZIP entries", entries.size <= 512)
        assertTrue("Main XML entry must remain below the 200:1 ratio cap",
            documentSizes.second > 0L && documentSizes.first <= documentSizes.second * 200L)
        entries.values.filter { it.first > 1024L * 1024 }.forEach { (expanded, compressed) ->
            assertTrue("Every entry above 1 MiB must remain at or below 200:1",
                compressed > 0L && expanded <= compressed * 200L)
        }

        val importer = DocxImporter()
        val expected = importer.import(
            replaceZipPart(
                source, partName, baselineXml, java.util.zip.Deflater.NO_COMPRESSION
            )
        )
        val imported = importer.import(candidate)
        assertEquals(
            "Exact-node import must preserve ordered image part names",
            expected.images.map { it.partName },
            imported.images.map { it.partName }
        )
        val emptyImageBytes = ByteArray(0)
        assertEquals(
            "Import at exactly 100,000 events must preserve the semantic template model",
            expected.copy(images = expected.images.map { it.copy(bytes = emptyImageBytes) }),
            imported.copy(images = imported.images.map { it.copy(bytes = emptyImageBytes) })
        )
        assertTrue(
            "Imported logo payload must match the source BMAD DOCX media part",
            sha256ZipPart(source, "word/media/logo.png").contentEquals(
                MessageDigest.getInstance("SHA-256").digest(imported.images.single().bytes)
            )
        )
    }

    @Test fun rejectsXmlAboveNodeLimitOnAndroid() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val source = instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx")
            .use { it.readBytes() }
        // Each run contributes four XML events; 25,001 exceeds the documented 100,000-node cap.
        val repeatedRuns = "<w:r><w:t></w:t></w:r>".repeat(25_001)
        val xml = """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body><w:p>$repeatedRuns</w:p>${supportedSectionXml()}</w:body></w:document>"""
            .toByteArray(Charsets.UTF_8)
        assertTrue("XML node-limit fixture must remain below the 4 MiB part cap", xml.size < 4 * 1024 * 1024)
        val candidate = replaceZipPart(source, "word/document.xml", xml)
        val error = runCatching { DocxImporter().import(candidate) }.exceptionOrNull()
        assertTrue("Expected an import exception for excess XML nodes", error is ImportException)
        assertEquals(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED, (error as ImportException).code)
    }

    @Test fun rejectsXmlAboveDepthLimitOnAndroid() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val source = instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx")
            .use { it.readBytes() }
        // Document/body/paragraph wrappers plus 65 nested elements exceed the depth-64 cap.
        val nested = "<w:customXml>".repeat(65) + "</w:customXml>".repeat(65)
        val xml = """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body><w:p>$nested</w:p>${supportedSectionXml()}</w:body></w:document>"""
            .toByteArray(Charsets.UTF_8)
        assertTrue("XML depth fixture must remain below the 4 MiB part cap", xml.size < 4 * 1024 * 1024)
        val candidate = replaceZipPart(source, "word/document.xml", xml)
        val error = runCatching { DocxImporter().import(candidate) }.exceptionOrNull()
        assertTrue("Expected an import exception for excessive XML depth", error is ImportException)
        assertEquals(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED, (error as ImportException).code)
    }
    @Test fun rejectsXmlPartAboveBoundedSizeOnAndroid() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val source = instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx")
            .use { it.readBytes() }
        val xmlPartLimit = 4 * 1024 * 1024
        val oversizedText = "x".repeat(xmlPartLimit + 1)
        val xml = """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body><w:p><w:r><w:t>$oversizedText</w:t></w:r></w:p>${supportedSectionXml()}</w:body></w:document>"""
            .toByteArray(Charsets.UTF_8)
        val candidate = replaceZipPart(
            source,
            "word/document.xml",
            xml,
            java.util.zip.Deflater.NO_COMPRESSION
        )
        val sizes = zipPartSizes(candidate, "word/document.xml")
        assertTrue("Expanded XML part must exceed the 4 MiB cap", sizes.first > xmlPartLimit)
        assertTrue("Fixture must not trigger the expansion-ratio guard first", sizes.first <= sizes.second * 200L)
        assertTrue("Fixture package must remain below the 20 MiB package cap",
            candidate.size.toLong() < 20L * 1024 * 1024)

        val error = runCatching { DocxImporter().import(candidate) }.exceptionOrNull()
        assertTrue("Expected an import exception for an oversized XML part", error is ImportException)
        assertEquals(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED, (error as ImportException).code)
    }

    @Test fun importsXmlPartAtByteLimitOnAndroid() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val source = instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx")
            .use { it.readBytes() }
        val partName = "word/document.xml"
        val xmlPartLimit = 4 * 1024 * 1024
        val baselineXml = readZipPart(source, partName)
        assertTrue("Bundled BMAD document XML must fit below the exact-boundary fixture size",
            baselineXml.size < xmlPartLimit)
        val xml = baselineXml.copyOf(xmlPartLimit)
        java.util.Arrays.fill(xml, baselineXml.size, xml.size, ' '.code.toByte())
        assertEquals(xmlPartLimit, xml.size)
        assertTrue("XML fixture must end in legal trailing XML whitespace",
            xml.last() == ' '.code.toByte())

        val candidate = replaceZipPart(
            source, partName, xml, java.util.zip.Deflater.NO_COMPRESSION
        )
        val entries = zipEntrySizesStreaming(candidate)
        val documentEntry = checkNotNull(entries[partName])
        val totalExpandedBytes = entries.values.sumOf { it.first }
        assertEquals(xmlPartLimit.toLong(), documentEntry.first)
        assertTrue("Expanded DOCX must stay below 64 MiB",
            totalExpandedBytes < 64L * 1024 * 1024)
        assertTrue("Compressed DOCX must stay below 20 MiB",
            candidate.size.toLong() < 20L * 1024 * 1024)
        assertTrue("DOCX entry count must stay at or below 512", entries.size <= 512)
        entries.values.filter { it.first > 1024L * 1024 }.forEach { (expanded, compressed) ->
            assertTrue("Every entry above 1 MiB must stay at or below 200:1",
                compressed > 0L && expanded <= compressed * 200L)
        }

        val importer = DocxImporter()
        val expected = importer.import(source)
        val imported = importer.import(candidate)
        assertEquals(
            "Imported BMAD image part names must match",
            expected.images.map { it.partName },
            imported.images.map { it.partName }
        )
        val emptyImageBytes = ByteArray(0)
        val expectedComparable = expected.copy(
            images = expected.images.map { image -> image.copy(bytes = emptyImageBytes) }
        )
        val importedComparable = imported.copy(
            images = imported.images.map { image -> image.copy(bytes = emptyImageBytes) }
        )
        assertEquals(
            "A valid XML part exactly at the 4 MiB cap must preserve the BMAD template model",
            expectedComparable,
            importedComparable
        )
        assertTrue(
            "Imported image payload must match the bundled BMAD DOCX media part",
            sha256ZipPart(source, "word/media/logo.png").contentEquals(
                MessageDigest.getInstance("SHA-256").digest(imported.images.single().bytes)
            )
        )
    }

    @Test fun rejectsTextBoxesOnAndroid() {
        val body = """<w:p><w:r><w:drawing><wp:inline><w:txbxContent><w:p><w:r><w:t>Text in a Word text box</w:t></w:r></w:p></w:txbxContent></wp:inline></w:drawing></w:r></w:p>""" + supportedSectionXml()
        assertUnsupportedDocument("text box", body, UnsupportedWordFeature.TEXT_BOX)
    }

    @Test fun rejectsFloatingImagesOnAndroid() {
        val body = """<w:p><w:r><w:drawing><wp:anchor><wp:extent cx="100" cy="100"/></wp:anchor></w:drawing></w:r></w:p>""" + supportedSectionXml()
        assertUnsupportedDocument("floating image", body, UnsupportedWordFeature.FLOATING_IMAGE)
    }

    @Test fun rejectsNestedTablesOnAndroid() {
        val body = """<w:tbl><w:tr><w:tc><w:p><w:r><w:t>Outer</w:t></w:r></w:p><w:tbl><w:tr><w:tc><w:p><w:r><w:t>Nested</w:t></w:r></w:p></w:tc></w:tr></w:tbl></w:tc></w:tr></w:tbl>""" + supportedSectionXml()
        assertUnsupportedDocument("nested table", body, UnsupportedWordFeature.NESTED_TABLE)
    }

    @Test fun rejectsMultipleSectionsOnAndroid() {
        val section = supportedSectionXml()
        val body = """<w:p><w:pPr>$section</w:pPr></w:p>""" + section
        assertUnsupportedDocument("multiple sections", body, UnsupportedWordFeature.MULTIPLE_SECTIONS)
    }

    private fun assertUnsupportedDocument(
        label: String,
        body: String,
        expectedFeature: UnsupportedWordFeature
    ) {
        val document = """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"><w:body>$body</w:body></w:document>"""
        val source = InstrumentationRegistry.getInstrumentation().context.assets
            .open("FotoLapor-Contoh-Template.docx").use { it.readBytes() }
        val candidate = replaceZipPart(source, "word/document.xml", document.toByteArray(Charsets.UTF_8))
        val error = runCatching { DocxImporter().import(candidate) }.exceptionOrNull()
        assertTrue("Expected $label to be rejected on Android, got $error", error is ImportException)
        val importError = error as ImportException
        assertEquals("$label must be reported as unsupported", ImportErrorCode.UNSUPPORTED_ELEMENT, importError.code)
        assertEquals("$label must have a specific feature classification", expectedFeature, importError.unsupportedFeature)
    }

    private fun supportedSectionXml(): String =
        """<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="720" w:right="720" w:bottom="840" w:left="720"/></w:sectPr>"""

    @Test fun importsSafeDirectoryEntriesInDocxOnAndroid() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val source = instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx")
            .use { it.readBytes() }
        val template = DocxImporter().import(withDirectoryEntries(source, listOf("word/", "word/_rels/")))
        assertTrue("Expected DOCX scalar tokens after import", template.scalarTokens.contains("JUDUL"))
    }

    @Test fun rejectsTraversalDirectoryEntriesOnAndroid() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val source = instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx")
            .use { it.readBytes() }
        val error = runCatching {
            DocxImporter().import(withDirectoryEntries(source, listOf("word/../")))
        }.exceptionOrNull()
        assertTrue("Traversal directory records must be rejected", error is ImportException)
        assertEquals(ImportErrorCode.PACKAGE_CORRUPT, (error as ImportException).code)
    }



    @Test fun rejectsPackageAboveEntryLimitOnAndroid() {
        val error = runCatching { DocxImporter().import(docxWithMoreThan512Entries()) }.exceptionOrNull()
        assertTrue("Expected an import exception for too many package entries", error is ImportException)
        assertEquals(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED, (error as ImportException).code)
    }

    @Test fun importsDocxAtExact512EntryLimitOnAndroid() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val source = instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx")
            .use { it.readBytes() }
        val candidate = docxWithExactly512Entries(source)

        var actualEntryCount = 0
        java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(candidate)).use { zip ->
            while (zip.nextEntry != null) {
                actualEntryCount++
                zip.closeEntry()
            }
        }
        assertEquals("ZIP stream must contain exactly the supported entry limit", 512, actualEntryCount)

        val entries = zipEntrySizesStreaming(candidate)
        assertEquals("Entry names must remain unique", 512, entries.size)
        assertTrue("Compressed package must remain below 20 MiB",
            candidate.size.toLong() < 20L * 1024 * 1024)
        assertTrue("Expanded package must remain below 64 MiB",
            entries.values.sumOf { it.first } < 64L * 1024 * 1024)
        val xmlEntries = entries.filterKeys { it.endsWith(".xml") || it.endsWith(".rels") }
        assertTrue("Every XML part must remain below 4 MiB",
            xmlEntries.isNotEmpty() && xmlEntries.values.all { it.first < 4L * 1024 * 1024 })
        val mediaEntries = entries.filterKeys { it.startsWith("word/media/") }
        assertTrue("Aggregate media must remain below 32 MiB",
            mediaEntries.values.sumOf { it.first } < 32L * 1024 * 1024)
        assertTrue("Every image part must remain below 12 MiB",
            mediaEntries.values.all { it.first < 12L * 1024 * 1024 })
        entries.values.filter { it.first > 1024L * 1024 }.forEach { (expanded, compressed) ->
            assertTrue("Every entry above 1 MiB must remain at or below 200:1",
                compressed > 0L && expanded <= compressed * 200L)
        }

        val importer = DocxImporter()
        val expected = importer.import(source)
        val imported = importer.import(candidate)
        assertEquals("Exact-entry import must preserve ordered image parts",
            expected.imageParts, imported.imageParts)
        val emptyImageBytes = ByteArray(0)
        assertEquals(
            "Import at exactly 512 entries must preserve the semantic template model",
            expected.copy(images = expected.images.map { it.copy(bytes = emptyImageBytes) }),
            imported.copy(images = imported.images.map { it.copy(bytes = emptyImageBytes) })
        )
        assertTrue(
            "Imported logo payload must match the source BMAD DOCX media part",
            sha256ZipPart(source, "word/media/logo.png").contentEquals(
                MessageDigest.getInstance("SHA-256").digest(imported.images.single().bytes)
            )
        )
    }

    @Test fun rejectsInputStreamAbovePackageByteLimitWithoutReadingPastOverflowByteOnAndroid() {
        val source = RepeatingInputStream(20 * 1024 * 1024 + 1)
        val error = runCatching { DocxImporter().import(source) }.exceptionOrNull()
        assertTrue("Expected package byte-limit rejection before DOCX parsing, got $error", error is ImportException)
        assertEquals(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED, (error as ImportException).code)
        assertFalse("Importer must stop at the first byte over the package cap", source.readAfterFixtureEnd)
    }
    @Test fun rejectsDuplicateCentralDirectoryPartNames() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val validDocx = instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx")
            .use { it.readBytes() }
        val duplicate = withDuplicateCentralDirectoryEntry(validDocx, "word/document.xml")
        val error = runCatching { DocxImporter().import(duplicate) }.exceptionOrNull()
        assertTrue("Expected an import exception for duplicate ZIP part names", error is ImportException)
        assertEquals(ImportErrorCode.PACKAGE_CORRUPT, (error as ImportException).code)
    }


    @Test fun rejectsCorruptEmbeddedPngPayload() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val validDocx = instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx")
            .use { it.readBytes() }
        val image = readZipPart(validDocx, "word/media/logo.png")
        val idatOffset = indexOfAscii(image, "IDAT")
        assertTrue("Expected PNG image data", idatOffset >= 4)
        val dataLength = java.nio.ByteBuffer.wrap(image, idatOffset - 4, 4).int
        assertTrue("Expected non-empty PNG image data", dataLength > 0)
        val corruptImage = image.copyOf().apply {
            val payloadByte = idatOffset + 4
            this[payloadByte] = (this[payloadByte].toInt() xor 0x01).toByte()
        }
        val corruptDocx = replaceZipPart(validDocx, "word/media/logo.png", corruptImage)
        val error = runCatching { DocxImporter().import(corruptDocx) }.exceptionOrNull()
        assertTrue("Corrupt embedded image must be rejected", error is ImportException)
        assertEquals(ImportErrorCode.UNSUPPORTED_ELEMENT, (error as ImportException).code)
    }

    @Test fun acceptsEmbeddedPngAtDimensionLimit() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val docx = instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx")
            .use { it.readBytes() }
        val atLimit = replaceZipPart(docx, "word/media/logo.png", pngBytes(8192, 1))
        val imported = DocxImporter().import(atLimit)
        assertEquals(1, imported.images.size)
    }

    @Test fun acceptsEmbeddedPngAtExactPixelLimitOnAndroid() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val source = instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx")
            .use { it.readBytes() }
        val width = 4_000
        val height = 4_000
        val expectedPixelCount = 16_000_000L
        val image = streamingPngBytes(width, height)
        val bounds = android.graphics.BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        android.graphics.BitmapFactory.decodeByteArray(image, 0, image.size, bounds)
        assertEquals(width, bounds.outWidth)
        assertEquals(height, bounds.outHeight)
        assertEquals(expectedPixelCount, bounds.outWidth.toLong() * bounds.outHeight.toLong())

        val candidate = replaceZipPart(source, "word/media/logo.png", image)
        val entrySizes = zipEntrySizesStreaming(candidate)
        val mediaEntries = entrySizes.filterKeys { it.startsWith("word/media/") }
        val xmlEntries = entrySizes.filterKeys { it.endsWith(".xml") || it.endsWith(".rels") }
        val totalExpandedBytes = entrySizes.values.sumOf { it.first }
        val totalMediaBytes = mediaEntries.values.sumOf { it.first }
        assertTrue("Compressed package must remain below 20 MiB",
            candidate.size.toLong() < 20L * 1024 * 1024)
        assertTrue("Expanded package must remain below 64 MiB",
            totalExpandedBytes < 64L * 1024 * 1024)
        assertTrue("Entry count must remain within 512",
            entrySizes.size <= 512)
        assertTrue("XML and relationship parts must remain below 4 MiB each",
            xmlEntries.isNotEmpty() && xmlEntries.values.all { it.first < 4L * 1024 * 1024 })
        assertTrue("Aggregate embedded media must remain below 32 MiB",
            totalMediaBytes < 32L * 1024 * 1024)
        assertTrue("Each embedded image must remain below 12 MiB",
            mediaEntries.values.all { it.first < 12L * 1024 * 1024 })
        entrySizes.values.filter { it.first > 1024L * 1024 }.forEach { (expanded, compressed) ->
            assertTrue("Entries above 1 MiB must remain within the 200:1 expansion ratio",
                compressed > 0L && expanded <= compressed * 200L)
        }

        val expected = DocxImporter().import(source)
        val imported = DocxImporter().import(candidate)
        assertEquals(
            "Import at exactly 16,000,000 pixels must preserve ordered image parts",
            expected.images.map { it.partName },
            imported.images.map { it.partName }
        )
        val emptyImageBytes = ByteArray(0)
        assertEquals(
            "Exact pixel-limit import must preserve the semantic template model",
            expected.copy(images = expected.images.map { it.copy(bytes = emptyImageBytes) }),
            imported.copy(images = imported.images.map { it.copy(bytes = emptyImageBytes) })
        )
        assertEquals(image.size, imported.images.single().bytes.size)
        assertTrue(
            "Imported image payload must match the exact-limit DOCX media part",
            sha256ZipPart(candidate, "word/media/logo.png").contentEquals(
                MessageDigest.getInstance("SHA-256").digest(imported.images.single().bytes)
            )
        )
    }



    @Test fun importsEmbeddedJpegPartsForJpgAndJpegExtensionsOnAndroid() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val source = instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx")
            .use { it.readBytes() }
        val expected = DocxImporter().import(source)
        assertEquals(listOf("word/media/logo.png"), expected.imageParts)

        val bitmap = Bitmap.createBitmap(32, 24, Bitmap.Config.ARGB_8888)
        val jpeg = try {
            for (y in 0 until bitmap.height) {
                for (x in 0 until bitmap.width) {
                    bitmap.setPixel(x, y, Color.rgb(x * 8, y * 10, (x + y) * 4))
                }
            }
            val output = java.io.ByteArrayOutputStream()
            assertTrue("Android must encode the synthetic JPEG", bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output))
            output.toByteArray()
        } finally {
            bitmap.recycle()
        }
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, bounds)
        assertEquals("image/jpeg", bounds.outMimeType)
        assertEquals(32, bounds.outWidth)
        assertEquals(24, bounds.outHeight)

        for (extension in listOf("jpg", "jpeg")) {
            val mediaPart = "word/media/logo.$extension"
            val candidate = docxWithJpegLogo(source, extension, jpeg)
            val entries = zipEntrySizesStreaming(candidate)
            val xmlEntries = entries.filterKeys { it.endsWith(".xml") || it.endsWith(".rels") }
            val mediaEntries = entries.filterKeys { it.startsWith("word/media/") }
            val expandedBytes = entries.values.sumOf { it.first }
            val aggregateMediaBytes = mediaEntries.values.sumOf { it.first }

            assertTrue("Compressed package must remain below 20 MiB",
                candidate.size.toLong() < 20L * 1024 * 1024)
            assertTrue("Expanded package must remain below 64 MiB",
                expandedBytes < 64L * 1024 * 1024)
            assertTrue("ZIP entry count must remain within 512", entries.size <= 512)
            assertTrue("Every XML/relationship part must remain below 4 MiB",
                xmlEntries.isNotEmpty() && xmlEntries.values.all { it.first < 4L * 1024 * 1024 })
            assertEquals(setOf(mediaPart), mediaEntries.keys)
            assertTrue("Aggregate media must remain below 32 MiB",
                aggregateMediaBytes < 32L * 1024 * 1024)
            assertTrue("Every image part must remain below 12 MiB",
                mediaEntries.values.all { it.first < 12L * 1024 * 1024 })
            entries.values.filter { it.first > 1024L * 1024 }.forEach { (expanded, compressed) ->
                assertTrue("Entries above 1 MiB must remain within the 200:1 expansion ratio",
                    compressed > 0L && expanded <= compressed * 200L)
            }
            assertFalse("The renamed DOCX must not retain the old PNG media part",
                entries.containsKey("word/media/logo.png"))
            assertTrue("The valid JPEG payload must be stored at its renamed package part",
                jpeg.contentEquals(readZipPart(candidate, mediaPart)))
            val contentTypes = String(readZipPart(candidate, "[Content_Types].xml"), Charsets.UTF_8)
            assertTrue("The JPEG extension must have the image/jpeg OPC default",
                contentTypes.contains("""<Default Extension="$extension" ContentType="image/jpeg"/>"""))
            val relationships = String(
                readZipPart(candidate, "word/_rels/header1.xml.rels"),
                Charsets.UTF_8
            )
            assertTrue("The internal header relationship must target the renamed JPEG part",
                relationships.contains("Target=\"media/logo.$extension\""))
            assertFalse("The header relationship must not retain its old PNG target",
                relationships.contains("Target=\"media/logo.png\""))

            val imported = DocxImporter().import(candidate)
            assertEquals(listOf(mediaPart), imported.imageParts)
            assertEquals(listOf(mediaPart), imported.images.map { it.partName })
            val emptyImageBytes = ByteArray(0)
            val expectedComparable = expected.copy(
                imageParts = listOf(mediaPart),
                headerImageParts = listOf(mediaPart),
                images = expected.images.map { it.copy(partName = mediaPart, bytes = emptyImageBytes) }
            )
            val importedComparable = imported.copy(
                images = imported.images.map { it.copy(bytes = emptyImageBytes) }
            )
            assertEquals(
                "JPEG import must preserve every non-media semantic field from the BMAD template",
                expectedComparable,
                importedComparable
            )
            val sourcePayload = readZipPart(candidate, mediaPart)
            val importedPayload = imported.images.single().bytes
            assertEquals(sourcePayload.size, importedPayload.size)
            assertTrue(
                "Imported JPEG bytes must match the DOCX ZIP part",
                MessageDigest.getInstance("SHA-256").digest(sourcePayload)
                    .contentEquals(MessageDigest.getInstance("SHA-256").digest(importedPayload))
            )
        }
    }

    @Test fun importsInlineBodyImageFromDocumentRelationshipWithoutLosingOrderOnAndroid() {
        val source = InstrumentationRegistry.getInstrumentation().context.assets
            .open("FotoLapor-Contoh-Template.docx").use { it.readBytes() }
        val imagePart = "word/media/logo.png"
        val imageBytes = readZipPart(source, imagePart)
        val candidate = bodyInlineImageDocx(source)

        val entries = zipEntrySizesStreaming(candidate)
        val xmlEntries = entries.filterKeys { it.endsWith(".xml") || it.endsWith(".rels") }
        val mediaEntries = entries.filterKeys { it.startsWith("word/media/") }
        assertTrue("Compressed package must remain below 20 MiB", candidate.size.toLong() < 20L * 1024 * 1024)
        assertTrue("Expanded package must remain below 64 MiB", entries.values.sumOf { it.first } < 64L * 1024 * 1024)
        assertTrue("ZIP entry count must remain within 512", entries.size <= 512)
        assertTrue("XML and relationship parts must remain below 4 MiB",
            xmlEntries.isNotEmpty() && xmlEntries.values.all { it.first < 4L * 1024 * 1024 })
        assertEquals("Body-inline image fixture must retain its one media part", setOf(imagePart), mediaEntries.keys)
        assertTrue("Aggregate media must remain below 32 MiB",
            mediaEntries.values.sumOf { it.first } < 32L * 1024 * 1024)
        assertTrue("Each image must remain below 12 MiB", mediaEntries.values.all { it.first < 12L * 1024 * 1024 })
        entries.values.filter { it.first > 1024L * 1024 }.forEach { (expanded, compressed) ->
            assertTrue("Entries above 1 MiB must remain within the 200:1 ratio",
                compressed > 0L && expanded <= compressed * 200L)
        }
        val bodyRelationships =
            String(readZipPart(candidate, "word/_rels/document.xml.rels"), Charsets.UTF_8)
        assertTrue("The main-document image relationship must resolve to the expected internal part",
            bodyRelationships.contains("""Target="media/logo.png""""))
        val contentTypes = String(readZipPart(candidate, "[Content_Types].xml"), Charsets.UTF_8)
        assertTrue("The BMAD DOCX must declare the PNG OPC MIME type",
            contentTypes.contains("image/png"))
        assertTrue("The exact source image payload must be carried into the candidate",
            imageBytes.contentEquals(readZipPart(candidate, imagePart)))

        val imported = DocxImporter().import(candidate)
        val expectedParagraph = TemplateBodyBlock.Paragraph(listOf(
            TokenBlock.Text("Before image "),
            TokenBlock.InlineImage(imagePart, 72f, 54f),
            TokenBlock.Text(" after image")
        ))
        assertEquals("A body-inline image requires schema 2", 2, imported.schemaVersion)
        assertEquals(listOf(imagePart), imported.imageParts)
        assertEquals(listOf(imagePart), imported.headerImageParts)
        assertEquals(listOf(expectedParagraph), imported.bodyBlocks)
        assertEquals(expectedParagraph.blocks, imported.blocks)
        assertTrue("The body text around the inline image must survive import",
            imported.bodyText.any { it.contains("Before image") } &&
                imported.bodyText.any { it.contains("after image") })
        val plan = LayoutPlanner.create(imported, emptyList())
        val page = plan.pages.single()
        val before = page.elements.filterIsInstance<LayoutElement.Text>().single { it.text == "Before image " }
        val after = page.elements.filterIsInstance<LayoutElement.Text>().single { it.text == " after image" }
        val bodyImage = page.elements.filterIsInstance<LayoutElement.Image>()
            .single { it.bounds.top >= before.bounds.bottom }
        assertEquals(imagePart, bodyImage.partName)
        assertEquals(72f, bodyImage.bounds.right - bodyImage.bounds.left, 0f)
        assertEquals(54f, bodyImage.bounds.bottom - bodyImage.bounds.top, 0f)
        assertTrue("The body image must stay between its surrounding text runs",
            before.bounds.bottom <= bodyImage.bounds.top && bodyImage.bounds.bottom <= after.bounds.top)
        assertTrue("The inline layout must retain exact image payload bytes", imageBytes.contentEquals(bodyImage.bytes))
        assertTrue("Every page element must stay above the mandatory footer",
            page.elements.all { it.bounds.bottom <= page.footer.top })
        assertTrue("Imported media bytes must match the source DOCX",
            MessageDigest.getInstance("SHA-256").digest(imageBytes)
                .contentEquals(MessageDigest.getInstance("SHA-256").digest(imported.images.single().bytes)))
        assertPdfImageRasterMatchesSource(
            InstrumentationRegistry.getInstrumentation().targetContext,
            plan,
            0,
            bodyImage,
            imageBytes,
            "body-paragraph-png"
        )
    }

    @Test fun importsInlineBodyImageInsideSimpleTableCellOnAndroid() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val source = instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx")
            .use { it.readBytes() }
        val candidate = bodyInlineImageDocx(
            source,
            bodyDocument = bodyInlineImageDocument(insideTable = true)
        )
        val imported = DocxImporter().import(candidate)
        val expectedPart = "word/media/logo.png"
        assertEquals(2, imported.schemaVersion)
        assertEquals(listOf(expectedPart), imported.imageParts)

        val table = imported.bodyBlocks.single() as TemplateBodyBlock.Table
        val cell = table.rows.single().single()
        val inlineImage = cell.paragraphs.single().filterIsInstance<TokenBlock.InlineImage>().single()
        assertEquals(expectedPart, inlineImage.partName)
        val sourceImage = readZipPart(candidate, expectedPart)
        assertTrue(sourceImage.contentEquals(imported.images.single().bytes))

        val plan = LayoutPlanner.create(imported, emptyList())
        val page = plan.pages.single()
        val cellBounds = page.elements.filterIsInstance<LayoutElement.TableCell>().single().bounds
        val imagesInsideCell = page.elements.filterIsInstance<LayoutElement.Image>().filter { image ->
            image.bounds.left >= cellBounds.left && image.bounds.top >= cellBounds.top &&
                image.bounds.right <= cellBounds.right && image.bounds.bottom <= cellBounds.bottom
        }
        assertEquals("Exactly one body image must remain inside the table cell",
            1, imagesInsideCell.size)
        val image = imagesInsideCell.single()
        assertTrue("The table-cell image must remain above the mandatory footer",
            image.bounds.bottom <= page.footer.top)
        assertTrue("The layout image must preserve the imported media bytes",
            sourceImage.contentEquals(image.bytes))
        assertPdfImageRasterMatchesSource(
            instrumentation.targetContext, plan, 0, image, sourceImage, "body-table-png"
        )
    }




    @Test fun importsInlineJpegBodyImagesForJpgAndJpegExtensionsOnAndroid() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val source = instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx")
            .use { it.readBytes() }
        val sourceBitmap = Bitmap.createBitmap(24, 16, Bitmap.Config.ARGB_8888)
        val jpeg = try {
            for (y in 0 until sourceBitmap.height) {
                for (x in 0 until sourceBitmap.width) {
                    sourceBitmap.setPixel(x, y, Color.rgb(x * 9, y * 12, (x + y) * 5))
                }
            }
            java.io.ByteArrayOutputStream().also {
                assertTrue(sourceBitmap.compress(Bitmap.CompressFormat.JPEG, 90, it))
            }.toByteArray()
        } finally {
            sourceBitmap.recycle()
        }
        for (extension in listOf("jpg", "jpeg")) {
            val mediaPart = "word/media/logo.$extension"
            val converted = docxWithJpegLogo(source, extension, jpeg)
            val imported = DocxImporter().import(
                bodyInlineImageDocx(converted, imagePart = mediaPart)
            )
            assertEquals(2, imported.schemaVersion)
            assertEquals(listOf(mediaPart), imported.headerImageParts)
            assertEquals(listOf(TokenBlock.InlineImage(mediaPart, 72f, 54f)),
                imported.bodyBlocks.filterIsInstance<TemplateBodyBlock.Paragraph>()
                    .single().blocks.filterIsInstance<TokenBlock.InlineImage>())
            val image = imported.images.single()
            assertTrue("Inline JPEG payload must match its source package part",
                MessageDigest.getInstance("SHA-256").digest(jpeg)
                    .contentEquals(MessageDigest.getInstance("SHA-256").digest(image.bytes)))
            val plan = LayoutPlanner.create(imported, emptyList())
            val page = plan.pages.single()
            val before = page.elements.filterIsInstance<LayoutElement.Text>()
                .single { it.text == "Before image " }
            val after = page.elements.filterIsInstance<LayoutElement.Text>()
                .single { it.text == " after image" }
            val bodyImage = page.elements.filterIsInstance<LayoutElement.Image>()
                .single { it.bounds.top >= before.bounds.bottom }
            assertEquals(mediaPart, bodyImage.partName)
            assertTrue("Body JPEG must remain between its text runs",
                before.bounds.bottom <= bodyImage.bounds.top &&
                    bodyImage.bounds.bottom <= after.bounds.top)
            assertTrue("JPEG body content must retain the source payload",
                bodyImage.bytes.contentEquals(jpeg))
            assertPdfImageRasterMatchesSource(
                instrumentation.targetContext,
                plan,
                0,
                bodyImage,
                jpeg,
                "body-inline-jpeg-$extension"
            )
        }
    }

    private fun assertPdfImageRasterMatchesSource(
        context: android.content.Context,
        plan: com.fotolapor.poc.layout.LayoutPlan,
        pageIndex: Int,
        image: LayoutElement.Image,
        sourceBytes: ByteArray,
        label: String
    ) {
        assertTrue("$label layout bytes must match the source media part",
            image.bytes.contentEquals(sourceBytes))
        assertTrue("$label page index must exist", pageIndex in plan.pages.indices)
        val expected = android.graphics.BitmapFactory.decodeByteArray(
            sourceBytes, 0, sourceBytes.size
        ) ?: throw AssertionError("$label source image must decode")
        val page = plan.pages[pageIndex]
        val destination = File(
            context.cacheDir,
            "fotolapor-$label-${SystemClock.elapsedRealtimeNanos()}.pdf"
        )
        val worker = Executors.newSingleThreadExecutor()
        try {
            val exported = worker.submit<PdfExportResult> {
                check(Looper.myLooper() != Looper.getMainLooper())
                PdfExportEngine.export(context, plan, destination) { null }
            }.get(60, TimeUnit.SECONDS)
            assertEquals(plan.pages.size, exported.pageCount)
            assertTrue(destination.isFile && destination.length() > 0L)
            ParcelFileDescriptor.open(destination, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    assertEquals(plan.pages.size, renderer.pageCount)
                    renderer.openPage(pageIndex).use { renderedPage ->
                        val actual = Bitmap.createBitmap(
                            renderedPage.width,
                            renderedPage.height,
                            Bitmap.Config.ARGB_8888
                        )
                        try {
                            renderedPage.render(
                                actual, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                            )
                            val target = image.bounds
                            val imageScale = minOf(
                                (target.right - target.left) / expected.width,
                                (target.bottom - target.top) / expected.height
                            )
                            val drawnWidth = expected.width * imageScale
                            val drawnHeight = expected.height * imageScale
                            val drawnLeft = target.left + (target.right - target.left - drawnWidth) / 2f
                            val drawnTop = target.top + (target.bottom - target.top - drawnHeight) / 2f
                            val scaleX = actual.width / page.widthPoints
                            val scaleY = actual.height / page.heightPoints
                            val sampleFractions = floatArrayOf(0.12f, 0.31f, 0.5f, 0.69f, 0.88f)
                            var visibleSourceSamples = 0
                            sampleFractions.forEach { fractionY ->
                                sampleFractions.forEach { fractionX ->
                                    val sourceX = (fractionX * expected.width).toInt()
                                        .coerceIn(0, expected.width - 1)
                                    val sourceY = (fractionY * expected.height).toInt()
                                        .coerceIn(0, expected.height - 1)
                                    val expectedColor = expected.getPixel(sourceX, sourceY)
                                    val alpha = android.graphics.Color.alpha(expectedColor)
                                    val expectedRed =
                                        (android.graphics.Color.red(expectedColor) * alpha +
                                            255 * (255 - alpha)) / 255
                                    val expectedGreen =
                                        (android.graphics.Color.green(expectedColor) * alpha +
                                            255 * (255 - alpha)) / 255
                                    val expectedBlue =
                                        (android.graphics.Color.blue(expectedColor) * alpha +
                                            255 * (255 - alpha)) / 255
                                    if (expectedRed < 245 || expectedGreen < 245 || expectedBlue < 245) {
                                        visibleSourceSamples++
                                    }
                                    val actualX = ((drawnLeft + drawnWidth * fractionX) * scaleX)
                                        .toInt().coerceIn(0, actual.width - 1)
                                    val actualY = ((drawnTop + drawnHeight * fractionY) * scaleY)
                                        .toInt().coerceIn(0, actual.height - 1)
                                    val actualColor = actual.getPixel(actualX, actualY)
                                    assertTrue(
                                        "$label PDF raster source mismatch at ($fractionX,$fractionY): " +
                                            "expected=($expectedRed,$expectedGreen,$expectedBlue), " +
                                            "actual=(${android.graphics.Color.red(actualColor)}," +
                                            "${android.graphics.Color.green(actualColor)}," +
                                            "${android.graphics.Color.blue(actualColor)})",
                                        kotlin.math.abs(android.graphics.Color.red(actualColor) - expectedRed) <= 64 &&
                                            kotlin.math.abs(android.graphics.Color.green(actualColor) - expectedGreen) <= 64 &&
                                            kotlin.math.abs(android.graphics.Color.blue(actualColor) - expectedBlue) <= 64
                                    )
                                }
                            }
                            assertTrue("$label samples must include actual source image content",
                                visibleSourceSamples > 0)
                            assertEquals("Mandatory PDF branding footer must remain exact",
                                0, footerGlyphMismatchCount(actual, page))
                        } finally {
                            actual.recycle()
                        }
                    }
                }
            }
        } finally {
            worker.shutdownNow()
            expected.recycle()
            destination.delete()
        }
    }

    @Test fun rejectsInlineImageWithoutGraphicParentOnAndroid() {
        val source = InstrumentationRegistry.getInstrumentation().context.assets
            .open("FotoLapor-Contoh-Template.docx").use { it.readBytes() }
        val candidate = bodyInlineImageDocx(
            source,
            bodyDocument = bodyInlineImageDocument(includeGraphicParent = false)
        )
        val failure = runCatching { DocxImporter().import(candidate) }.exceptionOrNull()
        assertTrue("A missing DrawingML graphic parent must be rejected, got $failure",
            failure is ImportException)
        assertEquals(ImportErrorCode.UNSUPPORTED_ELEMENT, (failure as ImportException).code)
    }

    @Test fun rejectsNonCanonicalImageRelationshipTypeOnAndroid() {
        val source = InstrumentationRegistry.getInstrumentation().context.assets
            .open("FotoLapor-Contoh-Template.docx").use { it.readBytes() }
        val candidate = bodyInlineImageDocx(
            source,
            relationshipType = "https://example.invalid/image"
        )
        val failure = runCatching { DocxImporter().import(candidate) }.exceptionOrNull()
        assertTrue("A non-OOXML image relationship type must be rejected, got $failure",
            failure is ImportException)
        assertEquals(ImportErrorCode.UNSUPPORTED_ELEMENT, (failure as ImportException).code)
    }

    @Test fun rejectsUnreferencedHeaderImageRelationshipFromInlineTemplateOnAndroid() {
        val source = InstrumentationRegistry.getInstrumentation().context.assets
            .open("FotoLapor-Contoh-Template.docx").use { it.readBytes() }
        val failure = runCatching {
            DocxImporter().import(bodyInlineImageDocx(source, addUnreferencedHeaderImage = true))
        }.exceptionOrNull()

        assertTrue("Unreferenced header image relationships must be rejected", failure is ImportException)
        assertEquals(ImportErrorCode.UNSUPPORTED_ELEMENT, (failure as ImportException).code)
    }

    @Test fun rejectsUnreferencedHeaderPartInSchemaTwoOnAndroid() {
        val source = InstrumentationRegistry.getInstrumentation().context.assets
            .open("FotoLapor-Contoh-Template.docx").use { it.readBytes() }
        val failure = runCatching {
            DocxImporter().import(bodyInlineImageDocx(source, includeActiveHeader = false))
        }.exceptionOrNull()

        assertTrue("A schema-two document with an unreferenced header part must be rejected",
            failure is ImportException)
        assertEquals(ImportErrorCode.UNSUPPORTED_ELEMENT, (failure as ImportException).code)
    }

    @Test fun rejectsUnreferencedMediaWithoutBodyInlineImagesOnAndroid() {
        val source = InstrumentationRegistry.getInstrumentation().context.assets
            .open("FotoLapor-Contoh-Template.docx").use { it.readBytes() }
        val candidate = appendZipPart(
            source,
            "word/media/unreferenced.png",
            readZipPart(source, "word/media/logo.png")
        )
        val failure = runCatching { DocxImporter().import(candidate) }.exceptionOrNull()

        assertTrue("Unreferenced media must not be assigned to the legacy header", failure is ImportException)
        assertEquals(ImportErrorCode.UNSUPPORTED_ELEMENT, (failure as ImportException).code)
    }

    @Test fun bodyImagePreviewUsesImportedPixelsInsteadOfPlaceholderLabel() {
        val source = Bitmap.createBitmap(4, 2, Bitmap.Config.ARGB_8888)
        for (y in 0 until source.height) {
            for (x in 0 until source.width) {
                source.setPixel(x, y, if (x < 2) Color.RED else Color.BLUE)
            }
        }
        val encoded = java.io.ByteArrayOutputStream().also {
            assertTrue(source.compress(Bitmap.CompressFormat.PNG, 100, it))
        }.toByteArray()
        source.recycle()
        val output = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        val worker = Executors.newSingleThreadExecutor()
        var previewImages: Map<String, Bitmap> = emptyMap()
        try {
            val page = LayoutPage(
                100f,
                100f,
                listOf(LayoutElement.Image(
                    "memory.png",
                    encoded,
                    com.fotolapor.poc.layout.LayoutRect(20f, 20f, 80f, 80f)
                )),
                com.fotolapor.poc.layout.LayoutRect(10f, 90f, 90f, 100f)
            )
            previewImages = worker.submit<Map<String, Bitmap>> {
                TemplateImageRenderer.decodePreviewImages(
                    com.fotolapor.poc.layout.LayoutPlan(listOf(page))
                )
            }.get(5, TimeUnit.SECONDS)
            val canvas = android.graphics.Canvas(output).apply { drawColor(Color.WHITE) }
            TemplatePagePreviewRenderer.draw(canvas, page, 1f, 1f, previewImages)
            assertEquals("Preview must paint the imported first half of the image",
                Color.RED, output.getPixel(35, 50))
            assertEquals("Aspect-fit letterboxing must retain the preview background",
                Color.rgb(238, 241, 244), output.getPixel(35, 25))
        } finally {
            worker.shutdownNow()
            previewImages.values.forEach { if (!it.isRecycled) it.recycle() }
            output.recycle()
        }
    }

    @Test fun pdfTemplateImageCacheReusesDecodedImageAndRecyclesOnClose() {
        val source = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        val output = java.io.ByteArrayOutputStream()
        try {
            assertTrue(source.compress(Bitmap.CompressFormat.PNG, 100, output))
            val image = LayoutElement.Image(
                "word/media/reused.png",
                output.toByteArray(),
                com.fotolapor.poc.layout.LayoutRect(0f, 0f, 100f, 100f)
            )
            val cache = TemplateImageRenderer.PdfImageCache()
            val decoded = cache.bitmapFor(image)
            try {
                repeat(1_000) {
                    assertTrue("Repeated placements must reuse one decode",
                        decoded === cache.bitmapFor(image))
                }
            } finally {
                cache.close()
            }
            assertTrue("Cached template bitmap must be recycled at export end",
                decoded.isRecycled)
        } finally {
            source.recycle()
        }
    }
    @Test fun pdfTemplateImageCacheEvictsLeastRecentlyUsedBitmap() {
        val cache = TemplateImageRenderer.PdfImageCache()
        val decoded = mutableListOf<Bitmap>()
        try {
            val images = (0 until 5).map(::largeTemplateImageFixture)
            repeat(4) { index ->
                decoded += cache.bitmapFor(images[index])
            }
            val recentUse = cache.bitmapFor(images.first())
            assertTrue("A cache hit must return the retained bitmap", decoded.first() === recentUse)
            decoded += cache.bitmapFor(images.last())
            assertFalse("The recently accessed bitmap must survive LRU eviction",
                decoded.first().isRecycled)
            assertTrue("The next least-recently-used bitmap must be recycled",
                decoded[1].isRecycled)
            assertFalse("The newly inserted bitmap must remain cached",
                decoded.last().isRecycled)
        } finally {
            cache.close()
        }
        assertTrue("All cached and evicted template bitmaps must be recycled",
            decoded.all(Bitmap::isRecycled))
    }

    @Test fun pdfTemplateImageCacheRejectsCumulativeDecodeBudgetOverflow() {
        val cache = TemplateImageRenderer.PdfImageCache()
        try {
            repeat(32) { index ->
                cache.bitmapFor(largeTemplateImageFixture(index))
            }
            val failure = runCatching {
                cache.bitmapFor(largeTemplateImageFixture(32))
            }.exceptionOrNull()
            assertTrue("The next image after 32 million decoded pixels must be rejected",
                failure is java.io.IOException)
        } finally {
            cache.close()
        }
    }

    private fun largeTemplateImageFixture(index: Int): LayoutElement.Image {
        val source = Bitmap.createBitmap(1_000, 1_000, Bitmap.Config.ARGB_8888)
        val output = java.io.ByteArrayOutputStream()
        try {
            val red = (index * 47) % 256
            val green = (index * 83) % 256
            val blue = (index * 131) % 256
            android.graphics.Canvas(source).drawColor(Color.rgb(red, green, blue))
            check(source.compress(Bitmap.CompressFormat.JPEG, 80, output))
        } finally {
            source.recycle()
        }
        return LayoutElement.Image(
            "word/media/cache-boundary-$index.jpg",
            output.toByteArray(),
            com.fotolapor.poc.layout.LayoutRect(0f, 0f, 100f, 100f)
        )
    }
    @Test fun deletesTemporaryPdfAfterRenderThrowsError() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val outputDirectory = File(
            context.cacheDir,
            "pdf-error-cleanup-${SystemClock.elapsedRealtime()}"
        ).apply { check(mkdirs()) }
        val destination = File(outputDirectory, "report.pdf")
        val page = LayoutPage(
            100f,
            100f,
            listOf(LayoutElement.Photo(
                com.fotolapor.poc.layout.LayoutPhoto("P1", "TEST", 1, 1),
                com.fotolapor.poc.layout.FitMode.CONTAIN,
                com.fotolapor.poc.layout.LayoutRect(0f, 0f, 50f, 50f)
            )),
            com.fotolapor.poc.layout.LayoutRect(0f, 80f, 100f, 100f)
        )
        try {
            val failure = runCatching {
                PdfExportEngine.export(
                    context,
                    com.fotolapor.poc.layout.LayoutPlan(listOf(page)),
                    destination
                ) { throw AssertionError("synthetic renderer failure") }
            }.exceptionOrNull()
            assertTrue(
                "The renderer failure must remain visible; received ${failure?.stackTraceToString()}",
                failure is AssertionError
            )
            assertFalse("A failed export must not create a final PDF", destination.exists())
            val remainingFiles = checkNotNull(outputDirectory.listFiles()) {
                "Cannot inspect failed export directory"
            }
            assertTrue("A failed export must not leave its temporary PDF", remainingFiles.isEmpty())
        } finally {
            outputDirectory.deleteRecursively()
        }
    }

    @Test fun deletesTemporaryPdfAfterTemplateImageDecodeThenPhotoRenderThrowsError() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val outputDirectory = File(
            context.cacheDir,
            "pdf-template-image-error-cleanup-${SystemClock.elapsedRealtime()}"
        ).apply { check(mkdirs()) }
        val destination = File(outputDirectory, "report.pdf")
        val decodedImages = mutableListOf<Bitmap>()
        val page = LayoutPage(
            100f,
            100f,
            listOf(
                largeTemplateImageFixture(73),
                LayoutElement.Photo(
                    com.fotolapor.poc.layout.LayoutPhoto("P1", "TEST", 1, 1),
                    com.fotolapor.poc.layout.FitMode.CONTAIN,
                    com.fotolapor.poc.layout.LayoutRect(0f, 0f, 50f, 50f)
                )
            ),
            com.fotolapor.poc.layout.LayoutRect(0f, 80f, 100f, 100f)
        )
        val rendererFailure = AssertionError("synthetic photo failure after template image draw")
        try {
            val failure = runCatching {
                PdfExportEngine.exportWithTemplateImageDecodeObserver(
                    context,
                    com.fotolapor.poc.layout.LayoutPlan(listOf(page)),
                    destination,
                    onTemplateImageDecoded = { bitmap ->
                        assertEquals("The template image must decode at its fixture dimensions", 1_000, bitmap.width)
                        assertEquals("The template image must decode at its fixture dimensions", 1_000, bitmap.height)
                        assertFalse("The decoded image must remain live while drawing", bitmap.isRecycled)
                        decodedImages += bitmap
                    },
                    bitmapForPhoto = {
                        assertEquals("The template image must be decoded before the photo renderer runs",
                            1, decodedImages.size)
                        throw rendererFailure
                    }
                )
            }.exceptionOrNull()
            assertTrue(
                "The later photo failure must propagate after template-image rendering; received " +
                    failure?.stackTraceToString(),
                failure === rendererFailure
            )
            assertEquals("Exactly one template image must have decoded", 1, decodedImages.size)
            assertTrue("The exporter must release its cached decoded image after failure",
                decodedImages.single().isRecycled)
            assertFalse("A failed export must not create a final PDF", destination.exists())
            val remainingFiles = checkNotNull(outputDirectory.listFiles()) {
                "Cannot inspect failed export directory"
            }
            assertTrue("A failure after template-image decoding must remove temporary PDF files",
                remainingFiles.isEmpty())
        } finally {
            outputDirectory.deleteRecursively()
        }
    }
    @Test fun deletesTemporaryPdfWhenFinalDestinationCannotBeReplaced() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val outputDirectory = File(
            context.cacheDir,
            "pdf-finalize-cleanup-${SystemClock.elapsedRealtime()}"
        ).apply { check(mkdirs()) }
        val destination = File(outputDirectory, "report.pdf").apply { check(mkdir()) }
        val sentinelContents = "pre-existing destination data".toByteArray(Charsets.UTF_8)
        val sentinel = File(destination, "existing.marker")
        val page = LayoutPage(
            100f,
            100f,
            emptyList(),
            com.fotolapor.poc.layout.LayoutRect(0f, 80f, 100f, 100f)
        )
        try {
            sentinel.writeBytes(sentinelContents)
            val failure = runCatching {
                PdfExportEngine.export(
                    context,
                    com.fotolapor.poc.layout.LayoutPlan(listOf(page)),
                    destination
                ) { null }
            }.exceptionOrNull()
            assertTrue(
                "PDF rendering and page verification must succeed before finalization fails; received " +
                    failure?.stackTraceToString(),
                failure is java.io.IOException && failure.message == "Cannot finalize PDF output"
            )
            assertTrue("The existing destination directory must not be replaced", destination.isDirectory)
            val originalContents = checkNotNull(destination.listFiles()) {
                "Cannot inspect the existing destination"
            }
            assertEquals("The sentinel must remain the only destination child", 1, originalContents.size)
            assertEquals("The existing destination file name must remain unchanged",
                "existing.marker", originalContents.single().name)
            assertEquals("The existing destination entry must remain unchanged", sentinel, originalContents.single())
            assertTrue("The existing destination entry must remain a regular file",
                originalContents.single().isFile)
            assertTrue("The existing destination file bytes must remain unchanged",
                originalContents.single().readBytes().contentEquals(sentinelContents))
            val outputFiles = checkNotNull(outputDirectory.listFiles()) {
                "Cannot inspect the export output directory"
            }
            assertEquals("Only the original destination directory may remain", 1, outputFiles.size)
            assertTrue("Temporary PDF files must be removed after finalization failure",
                outputFiles.single() == destination)
        } finally {
            outputDirectory.deleteRecursively()
        }
    }
    @Test fun preservesOriginalsAndRemovesPartialPdfWhenStorageRunsOut() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val arguments = InstrumentationRegistry.getArguments()
        val isolatedLowStorageTarget =
            Build.VERSION.SDK_INT == 36 &&
                Build.MODEL == "sdk_gphone64_x86_64" &&
                arguments.getString("gate2LowStorageAvd") == "FotoLapor_API36_LowStorage" &&
                android.os.StatFs(context.filesDir.absolutePath).totalBytes <=
                8L * 1024 * 1024 * 1024
        org.junit.Assume.assumeTrue(
            "Requires explicit opt-in on the disposable API36 low-storage AVD",
            isolatedLowStorageTarget
        )
        val token = SystemClock.elapsedRealtime()
        val outputDirectory = File(context.cacheDir, "pdf-low-storage-$token").apply { check(mkdirs()) }
        val reserveFile = File(context.filesDir, "fotolapor-low-storage-reserve.bin")
        try {
            check(!reserveFile.exists() || reserveFile.delete()) { "Cannot clear the test-owned storage reserve" }
            val sourceDirectory = File(outputDirectory, "sources").apply { check(mkdirs()) }
        val destination = File(outputDirectory, "report.pdf")
        val imageSize = 768
        val sourceFiles = (0 until 12).map { index ->
            val pixels = IntArray(imageSize * imageSize)
            val random = java.util.Random(0xF070L + index)
            for (pixel in pixels.indices) {
                pixels[pixel] = Color.rgb(random.nextInt(256), random.nextInt(256), random.nextInt(256))
            }
            val bitmap = Bitmap.createBitmap(imageSize, imageSize, Bitmap.Config.ARGB_8888)
            val source = File(sourceDirectory, "storage-%02d.jpg".format(index + 1))
            try {
                bitmap.setPixels(pixels, 0, imageSize, 0, 0, imageSize, imageSize)
                source.outputStream().use { output ->
                    assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 100, output))
                }
            } finally {
                bitmap.recycle()
            }
            source
        }
        val photosById = sourceFiles.mapIndexed { index, file ->
            "P%02d".format(index + 1) to LayoutPhoto(
                "P%02d".format(index + 1), "LOW_STORAGE", imageSize, imageSize, file.name
            )
        }.toMap()
        val sourceFilesById = sourceFiles.associateBy { it.nameWithoutExtension.replace("storage-", "P") }
        val plan = com.fotolapor.poc.layout.LayoutPlan(
            photosById.values.map { photo ->
                LayoutPage(
                    612f, 792f,
                    listOf(LayoutElement.Photo(
                        photo,
                        com.fotolapor.poc.layout.FitMode.CONTAIN,
                        com.fotolapor.poc.layout.LayoutRect(36f, 36f, 576f, 738f)
                    )),
                    com.fotolapor.poc.layout.LayoutRect(36f, 754f, 576f, 782f)
                )
            }
        )
        val sourceHashesBefore = sourceFiles.associate { it.name to sha256(it) }

        fun decodeSource(photo: LayoutPhoto): Bitmap? =
            BitmapFactory.decodeFile(checkNotNull(sourceFilesById[photo.id]).absolutePath)

            val baseline = File(outputDirectory, "baseline.pdf")
            val baselineResult = PdfExportEngine.export(context, plan, baseline, ::decodeSource)
            val baselineBytes = baselineResult.byteCount
            assertEquals("Baseline must render every synthetic source", sourceFiles.size, baselineResult.pageCount)
            assertTrue("The deterministic baseline must exceed 256 KiB", baselineBytes > 256L * 1024L)
            assertTrue("Remove the baseline before constraining storage", baseline.delete())

            val freeSpace = android.os.StatFs(context.filesDir.absolutePath)
            fun availableBytesNow(): Long {
                freeSpace.restat(context.filesDir.absolutePath)
                return freeSpace.availableBytes
            }
            val targetFreeBytes = minOf(256L * 1024L, baselineBytes / 4).coerceAtLeast(64L * 1024L)
            val fillChunk = ByteArray(1024 * 1024) { 0x5a.toByte() }
            val maximumFillBytes = 5L * 1024 * 1024 * 1024 + 256L * 1024 * 1024
            var filledBytes = 0L
            java.io.FileOutputStream(reserveFile).use { filler ->
                while (availableBytesNow() > targetFreeBytes && filledBytes < maximumFillBytes) {
                    val request = minOf(
                        fillChunk.size.toLong(),
                        availableBytesNow() - targetFreeBytes,
                        maximumFillBytes - filledBytes
                    ).toInt()
                    if (request <= 0) break
                    filler.write(fillChunk, 0, request)
                    filledBytes += request
                }
                filler.fd.sync()
            }
            val freeBytesBeforeRetry = availableBytesNow()
            assertTrue(
                "The bounded fixture must leave less free space than the known PDF needs: " +
                    "free=$freeBytesBeforeRetry baseline=$baselineBytes filled=$filledBytes",
                freeBytesBeforeRetry in 1 until baselineBytes
            )
            assertTrue("The low-storage fixture must stay within its 5.25 GiB safety bound",
                filledBytes <= maximumFillBytes)
            val reserveBytesBeforeRetry = reserveFile.length()
            assertEquals("The persistent reserve must occupy the bytes reported as filled",
                filledBytes, reserveBytesBeforeRetry)
            android.util.Log.i(
                "Gate2LowStorage",
                "before_retry baselineBytes=$baselineBytes freeBytes=$freeBytesBeforeRetry " +
                    "filledBytes=$filledBytes reserveBytes=$reserveBytesBeforeRetry"
            )


            val failure = runCatching {
                PdfExportEngine.export(context, plan, destination, ::decodeSource)
            }.exceptionOrNull()
            val failureMessages = generateSequence(failure) { it.cause }
                .joinToString(" | ") { it.message.orEmpty() }
            val freeBytesAfterRetry = availableBytesNow()
            val reserveBytesAfterRetry = reserveFile.length()
            val destinationBytes = if (destination.isFile) destination.length() else 0L
            android.util.Log.i(
                "Gate2LowStorage",
                "after_retry failure=${failure?.javaClass?.name}:${failureMessages} " +
                    "freeBytes=$freeBytesAfterRetry reserveBytes=$reserveBytesAfterRetry " +
                    "destinationBytes=$destinationBytes"
            )
            val failedForStorage = failure is java.io.IOException &&
                (failureMessages.contains("ENOSPC", ignoreCase = true) ||
                    failureMessages.contains("No space left on device", ignoreCase = true) ||
                    failureMessages.contains("Unable to load the document!", ignoreCase = true))
            assertTrue(
                "Low-space export must fail on write or reject the truncated PDF; " +
                    "baseline=$baselineBytes freeBefore=$freeBytesBeforeRetry " +
                    "freeAfter=$freeBytesAfterRetry filled=$filledBytes " +
                    "reserveBefore=$reserveBytesBeforeRetry reserveAfter=$reserveBytesAfterRetry " +
                    "destinationBytes=$destinationBytes failure=${failure?.stackTraceToString()}",
                failedForStorage
            )
            assertEquals("The persistent reserve must not be reclaimed during export",
                filledBytes, reserveBytesAfterRetry)
            assertFalse("Storage exhaustion must not publish a partial final PDF", destination.exists())
            assertEquals(
                "A failed low-storage export must remove its temporary PDF",
                listOf("sources"),
                checkNotNull(outputDirectory.listFiles()).map { it.name }.sorted()
            )
            assertEquals("Low-storage export must not alter any source image",
                sourceHashesBefore, sourceFiles.associate { it.name to sha256(it) })
        } finally {
            reserveFile.delete()
            outputDirectory.deleteRecursively()
        }
    }


    private fun bodyInlineImageDocx(
        source: ByteArray,
        imagePart: String = "word/media/logo.png",
        relationshipType: String =
            "http://schemas.openxmlformats.org/officeDocument/2006/relationships/image",
        bodyDocument: String? = null,
        includeActiveHeader: Boolean = true,
        addUnreferencedHeaderImage: Boolean = false
    ): ByteArray {
        val documentRelationshipsPart = "word/_rels/document.xml.rels"
        val documentRelationships = String(
            readZipPart(source, documentRelationshipsPart),
            Charsets.UTF_8
        )
        val headerRelationshipId = if (includeActiveHeader) {
            documentHeaderRelationshipId(documentRelationships)
        } else {
            null
        }
        val originalBody = bodyDocument ?: bodyInlineImageDocument()
        val bodyXml = if (headerRelationshipId == null) {
            originalBody
        } else {
            val sectionStart = "<w:sectPr>"
            check(originalBody.contains(sectionStart))
            originalBody.replace(
                sectionStart,
                """$sectionStart<w:headerReference w:type="default" r:id="$headerRelationshipId"/>"""
            )
        }
        val withDocument = replaceZipPart(
            source,
            "word/document.xml",
            bodyXml.toByteArray(Charsets.UTF_8)
        )
        val bodyRelationship = """<Relationship Id="rIdBodyLogo" Type="$relationshipType" Target="media/${imagePart.substringAfterLast('/')}"/>"""
        check(!documentRelationships.contains("""Id="rIdBodyLogo""""))
        val withBodyRelationship = replaceZipPart(
            withDocument,
            documentRelationshipsPart,
            documentRelationships.replace(
                "</Relationships>",
                "$bodyRelationship</Relationships>"
            ).toByteArray(Charsets.UTF_8)
        )
        if (!addUnreferencedHeaderImage) return withBodyRelationship

        val unusedPart = "word/media/unreferenced.png"
        val withUnusedMedia = appendZipPart(
            withBodyRelationship,
            unusedPart,
            readZipPart(source, "word/media/logo.png")
        )
        val headerRelationshipsPart = "word/_rels/header1.xml.rels"
        val headerRelationships = String(
            readZipPart(withUnusedMedia, headerRelationshipsPart),
            Charsets.UTF_8
        )
        check(!headerRelationships.contains("""Id="rIdUnreferencedImage""""))
        val unusedRelationship =
            """<Relationship Id="rIdUnreferencedImage" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/image" Target="media/unreferenced.png"/>"""
        return replaceZipPart(
            withUnusedMedia,
            headerRelationshipsPart,
            headerRelationships.replace(
                "</Relationships>",
                "$unusedRelationship</Relationships>"
            ).toByteArray(Charsets.UTF_8)
        )
    }

    private fun bodyInlineImagesDocx(source: ByteArray, imageParts: List<String>): ByteArray {
        require(imageParts.isNotEmpty())
        require(imageParts.first() == "word/media/logo.png")
        require(imageParts.distinct().size == imageParts.size)

        val relationshipIds = imageParts.indices.map { index ->
            if (index == 0) "rIdBodyLogo" else "rIdBodyBoundary$index"
        }
        val singleImageDocument = bodyInlineImageDocument()
        val singleImageParagraph = singleImageDocument
            .substringAfter("<w:body>")
            .substringBefore(supportedSectionXml())
        val paragraphs = imageParts.mapIndexed { index, imagePart ->
            singleImageParagraph
                .replace("""r:embed="rIdBodyLogo"""", """r:embed="${relationshipIds[index]}"""")
                .replace(
                    """<wp:docPr id="2" name="Body logo"/>""",
                    """<wp:docPr id="${index + 2}" name="Boundary image $index"/>"""
                )
                .replace(
                    """<pic:cNvPr id="0" name="logo.png"/>""",
                    """<pic:cNvPr id="${index + 1}" name="${imagePart.substringAfterLast('/')}"/>"""
                )
        }.joinToString("")
        val bodyDocument = singleImageDocument.substringBefore("<w:body>") +
            "<w:body>$paragraphs${supportedSectionXml()}</w:body></w:document>"
        var candidate = bodyInlineImageDocx(
            source,
            imagePart = imageParts.first(),
            bodyDocument = bodyDocument
        )
        if (imageParts.size == 1) return candidate

        val relationshipsPart = "word/_rels/document.xml.rels"
        val relationships = String(readZipPart(candidate, relationshipsPart), Charsets.UTF_8)
        val imageRelationshipType =
            "http://schemas.openxmlformats.org/officeDocument/2006/relationships/image"
        val additionalRelationships = imageParts.drop(1).mapIndexed { offset, imagePart ->
            val relationshipId = relationshipIds[offset + 1]
            check(!relationships.contains("""Id="$relationshipId""""))
            """<Relationship Id="$relationshipId" Type="$imageRelationshipType" """ +
                """Target="media/${imagePart.substringAfterLast('/')}"/>"""
        }.joinToString("")
        candidate = replaceZipPart(
            candidate,
            relationshipsPart,
            relationships.replace(
                "</Relationships>",
                "$additionalRelationships</Relationships>"
            ).toByteArray(Charsets.UTF_8)
        )
        return candidate
    }
    private fun documentHeaderRelationshipId(relationshipsXml: String): String {
        val parser = android.util.Xml.newPullParser()
        parser.setInput(java.io.StringReader(relationshipsXml))
        while (parser.eventType != org.xmlpull.v1.XmlPullParser.END_DOCUMENT) {
            if (parser.eventType == org.xmlpull.v1.XmlPullParser.START_TAG &&
                parser.name == "Relationship" &&
                parser.getAttributeValue(null, "Type") ==
                "http://schemas.openxmlformats.org/officeDocument/2006/relationships/header" &&
                parser.getAttributeValue(null, "Target") == "header1.xml") {
                return parser.getAttributeValue(null, "Id")
                    ?: error("Example DOCX header relationship has no Id")
            }
            parser.next()
        }
        error("Example DOCX has no header1 relationship")
    }

    private fun bodyInlineImageDocument(
        includeGraphicParent: Boolean = true,
        insideTable: Boolean = false
    ): String {
        val graphicStart = if (includeGraphicParent) "<a:graphic>" else ""
        val graphicEnd = if (includeGraphicParent) "</a:graphic>" else ""
        val paragraph = """<w:p><w:r><w:t xml:space="preserve">Before image </w:t></w:r><w:r><w:drawing><wp:inline distT="0" distB="0" distL="0" distR="0"><wp:extent cx="914400" cy="685800"/><wp:effectExtent l="0" t="0" r="0" b="0"/><wp:docPr id="2" name="Body logo"/><wp:cNvGraphicFramePr><a:graphicFrameLocks noChangeAspect="1"/></wp:cNvGraphicFramePr>$graphicStart<a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture"><pic:pic><pic:nvPicPr><pic:cNvPr id="0" name="logo.png"/><pic:cNvPicPr/></pic:nvPicPr><pic:blipFill><a:blip r:embed="rIdBodyLogo"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill><pic:spPr><a:xfrm><a:off x="0" y="0"/><a:ext cx="914400" cy="685800"/></a:xfrm><a:prstGeom prst="rect"><a:avLst/></a:prstGeom></pic:spPr></pic:pic></a:graphicData>$graphicEnd</wp:inline></w:drawing></w:r><w:r><w:t xml:space="preserve"> after image</w:t></w:r></w:p>"""
        val bodyContent = if (insideTable) {
            """<w:tbl><w:tr><w:tc>$paragraph</w:tc></w:tr></w:tbl>"""
        } else {
            paragraph
        }
        return """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships" xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture"><w:body>$bodyContent${supportedSectionXml()}</w:body></w:document>"""
    }

    private fun appendZipPart(packageBytes: ByteArray, name: String, content: ByteArray): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(packageBytes)).use { input ->
            java.util.zip.ZipOutputStream(output).use { zip ->
                while (true) {
                    val entry = input.nextEntry ?: break
                    check(entry.name != name) { "Cannot append a duplicate DOCX part: $name" }
                    zip.putNextEntry(java.util.zip.ZipEntry(entry.name))
                    input.copyTo(zip)
                    zip.closeEntry()
                }
                zip.putNextEntry(java.util.zip.ZipEntry(name))
                zip.write(content)
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }

    private fun docxWithJpegLogo(
        packageBytes: ByteArray,
        extension: String,
        jpegBytes: ByteArray
    ): ByteArray {
        require(extension == "jpg" || extension == "jpeg")
        val oldImagePart = "word/media/logo.png"
        val newImagePart = "word/media/logo.$extension"
        val oldTarget = "Target=\"media/logo.png\""
        val newTarget = "Target=\"media/logo.$extension\""
        val output = java.io.ByteArrayOutputStream()
        var foundContentTypes = false
        var foundRelationship = false
        var foundImage = false
        java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(packageBytes)).use { input ->
            java.util.zip.ZipOutputStream(output).use { zip ->
                while (true) {
                    val entry = input.nextEntry ?: break
                    val bytes = input.readBytes()
                    val outputName: String
                    val outputBytes = when (entry.name) {
                        "[Content_Types].xml" -> {
                            check(!foundContentTypes)
                            foundContentTypes = true
                            val xml = String(bytes, Charsets.UTF_8)
                            check(xml.indexOf("</Types>") == xml.lastIndexOf("</Types>"))
                            val jpegDefault = """<Default Extension="$extension" ContentType="image/jpeg"/>"""
                            check(jpegDefault !in xml)
                            xml.replace("</Types>", "$jpegDefault</Types>").toByteArray(Charsets.UTF_8)
                        }
                        "word/_rels/header1.xml.rels" -> {
                            check(!foundRelationship)
                            foundRelationship = true
                            val xml = String(bytes, Charsets.UTF_8)
                            check(xml.indexOf(oldTarget) >= 0 && xml.indexOf(oldTarget) == xml.lastIndexOf(oldTarget))
                            xml.replace(oldTarget, newTarget).toByteArray(Charsets.UTF_8)
                        }
                        oldImagePart -> {
                            check(!foundImage)
                            foundImage = true
                            jpegBytes
                        }
                        else -> bytes
                    }
                    outputName = if (entry.name == oldImagePart) newImagePart else entry.name
                    zip.putNextEntry(java.util.zip.ZipEntry(outputName))
                    zip.write(outputBytes)
                    zip.closeEntry()
                }
            }
        }
        check(foundContentTypes && foundRelationship && foundImage)
        return output.toByteArray()
    }

    private fun streamingPngBytes(width: Int, height: Int): ByteArray {
        require(width in 1..8_192 && height in 1..8_192)
        val output = java.io.ByteArrayOutputStream()
        output.write(
            byteArrayOf(
                0x89.toByte(), 0x50.toByte(), 0x4e.toByte(), 0x47.toByte(),
                0x0d.toByte(), 0x0a.toByte(), 0x1a.toByte(), 0x0a.toByte()
            )
        )

        fun writeChunk(type: String, data: ByteArray) {
            val typeBytes = type.toByteArray(Charsets.US_ASCII)
            writePngUInt32(output, data.size)
            output.write(typeBytes)
            output.write(data)
            val crc = java.util.zip.CRC32().apply {
                update(typeBytes)
                update(data)
            }
            writePngUInt32(output, crc.value.toInt())
        }

        val header = java.io.ByteArrayOutputStream(13)
        writePngUInt32(header, width)
        writePngUInt32(header, height)
        header.write(8)
        header.write(6)
        header.write(0)
        header.write(0)
        header.write(0)
        writeChunk("IHDR", header.toByteArray())

        val compressedPixels = java.io.ByteArrayOutputStream()
        val row = ByteArray(width * 4 + 1)
        java.util.zip.DeflaterOutputStream(compressedPixels).use { deflater ->
            repeat(height) { deflater.write(row) }
        }
        writeChunk("IDAT", compressedPixels.toByteArray())
        writeChunk("IEND", ByteArray(0))
        return output.toByteArray()
    }

    @Test fun rejectsEmbeddedPngAboveDimensionLimit() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val docx = instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx")
            .use { it.readBytes() }
        val overLimit = replaceZipPart(docx, "word/media/logo.png", pngBytes(8193, 1))
        val error = runCatching { DocxImporter().import(overLimit) }.exceptionOrNull()
        assertTrue(error is ImportException)
        assertEquals(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED, (error as ImportException).code)
    }

    @Test fun rejectsEmbeddedPngAbovePixelLimitBeforeDecode() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val docx = instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx")
            .use { it.readBytes() }
        val source = readZipPart(docx, "word/media/logo.png")
        val oversized = source.copyOf().apply {
            java.nio.ByteBuffer.wrap(this).putInt(16, 4096).putInt(20, 4097)
            val checksum = java.util.zip.CRC32()
            checksum.update(this, 12, 17)
            val crc = checksum.value.toInt()
            java.nio.ByteBuffer.wrap(this).putInt(29, crc)
        }
        val overLimit = replaceZipPart(docx, "word/media/logo.png", oversized)
        val error = runCatching { DocxImporter().import(overLimit) }.exceptionOrNull()
        assertTrue(error is ImportException)
        assertEquals(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED, (error as ImportException).code)
    }
    @Test fun rejectsEmbeddedImagePartAboveByteLimitBeforeDecodeOnAndroid() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val docx = instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx")
            .use { it.readBytes() }
        val imageByteLimit = 12 * 1024 * 1024
        // Invalid image bytes make the expected limit error distinguishable from a later decoder rejection.
        val oversizedImage = ByteArray(imageByteLimit + 1)
        val candidate = replaceZipPart(
            docx,
            "word/media/logo.png",
            oversizedImage,
            java.util.zip.Deflater.NO_COMPRESSION
        )
        val sizes = zipPartSizes(candidate, "word/media/logo.png")
        assertEquals(oversizedImage.size.toLong(), sizes.first)
        assertTrue("Synthetic image part must have a positive compressed size", sizes.second > 0L)
        assertTrue("Synthetic image part must remain below the expansion-ratio guard",
            sizes.first <= sizes.second * 200L)
        assertTrue("Compressed DOCX must remain below the 20 MiB package cap",
            candidate.size.toLong() < 20L * 1024 * 1024)

        val error = runCatching { DocxImporter().import(candidate) }.exceptionOrNull()
        assertTrue("Expected an import exception for an oversized image part", error is ImportException)
        assertEquals(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED, (error as ImportException).code)
    }

    @Test fun importsEmbeddedImageAtByteLimitOnAndroid() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val docx = instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx")
            .use { it.readBytes() }
        val mediaName = "word/media/logo.png"
        val imagePartBytes = 12 * 1024 * 1024
        val candidate = docxWithMediaParts(docx, listOf(mediaName), listOf(imagePartBytes))
        val entrySizes = zipEntrySizesStreaming(candidate)
        val mediaEntries = entrySizes.filterKeys { it.startsWith("word/media/") }
        val mediaEntry = checkNotNull(mediaEntries[mediaName])
        val totalMediaBytes = mediaEntries.values.sumOf { it.first }
        val totalExpandedBytes = entrySizes.values.sumOf { it.first }

        assertEquals(setOf(mediaName), mediaEntries.keys)

        assertEquals(imagePartBytes.toLong(), mediaEntry.first)
        assertEquals(imagePartBytes.toLong(), totalMediaBytes)
        assertTrue(totalMediaBytes < 32L * 1024 * 1024)
        assertTrue("Complete expanded package must stay below the 64 MiB guard",
            totalExpandedBytes < 64L * 1024 * 1024)
        assertTrue("Compressed DOCX must stay below the 20 MiB package guard",
            candidate.size.toLong() < 20L * 1024 * 1024)
        assertTrue("Fixture must stay below the 512-entry package guard", entrySizes.size <= 512)
        entrySizes.values.filter { it.first > 1024L * 1024 }.forEach { (expanded, compressed) ->
            assertTrue("Every expanded entry above 1 MiB must stay at or below 200:1",
                compressed > 0L && expanded <= compressed * 200L)
        }

        val expected = DocxImporter().import(docx)
        val imported = DocxImporter().import(candidate)
        val emptyImageBytes = ByteArray(0)
        val expectedComparable = expected.copy(
            imageParts = imported.imageParts,
            headerImageParts = imported.headerImageParts,
            images = imported.images.map { it.copy(bytes = emptyImageBytes) }
        )
        val importedComparable = imported.copy(
            images = imported.images.map { it.copy(bytes = emptyImageBytes) }
        )
        assertEquals(
            "The exact image-part boundary must preserve the BMAD template structure",
            expectedComparable,
            importedComparable
        )
        assertEquals(listOf(mediaName), imported.imageParts)
        assertEquals(listOf(mediaName), imported.images.map { it.partName })
        assertEquals(listOf(imagePartBytes), imported.images.map { it.bytes.size })
        assertTrue(
            "Imported image payload must match the embedded DOCX part",
            sha256ZipPart(candidate, mediaName).contentEquals(
                MessageDigest.getInstance("SHA-256").digest(imported.images.single().bytes)
            )
        )
    }

    @Test fun rejectsEmbeddedMediaAboveAggregateByteLimitOnAndroid() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val docx = instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx")
            .use { it.readBytes() }
        val mediaNames = listOf(
            "word/media/logo.png",
            "word/media/aggregate-two.png",
            "word/media/aggregate-three.png"
        )
        val imagePartBytes = 11 * 1024 * 1024
        val candidate = docxWithMediaParts(
            docx,
            mediaNames,
            List(mediaNames.size) { imagePartBytes }
        )
        val entrySizes = zipEntrySizesStreaming(candidate)
        val mediaSizes = mediaNames.map { name -> checkNotNull(entrySizes[name]) }
        val totalMediaBytes = mediaSizes.sumOf { it.first }
        val totalExpandedBytes = entrySizes.values.sumOf { it.first }

        assertEquals(3, mediaSizes.size)
        assertTrue(mediaSizes.all { it.first == imagePartBytes.toLong() })
        assertTrue(mediaSizes.all { it.first < 12L * 1024 * 1024 })
        assertTrue(totalMediaBytes > 32L * 1024 * 1024)
        assertTrue(totalMediaBytes < 64L * 1024 * 1024)
        assertTrue("Complete expanded package must stay below the 64 MiB guard",
            totalExpandedBytes < 64L * 1024 * 1024)
        assertTrue("Compressed DOCX must stay below the 20 MiB package guard",
            candidate.size.toLong() < 20L * 1024 * 1024)
        assertTrue("Fixture must stay below the 512-entry package guard", entrySizes.size <= 512)
        mediaSizes.forEach { (expanded, compressed) ->
            assertTrue("Every media part must have positive compressed bytes", compressed > 0L)
            assertTrue("Every actual media-part ratio must stay at or below 200:1",
                expanded <= compressed * 200L)
        }

        val error = runCatching { DocxImporter().import(candidate) }.exceptionOrNull()
        assertTrue("Expected aggregate embedded-media limit rejection", error is ImportException)
        assertEquals(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED, (error as ImportException).code)
    }

    @Test fun importsEmbeddedMediaAtAggregateByteLimitOnAndroid() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val docx = instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx")
            .use { it.readBytes() }
        val mediaNames = listOf(
            "word/media/logo.png",
            "word/media/aggregate-two.png",
            "word/media/aggregate-three.png"
        )
        val mediaPartSizes = listOf(10, 11, 11).map { it * 1024 * 1024 }
        val referencedTemplate = bodyInlineImagesDocx(docx, mediaNames)
        val candidate = docxWithMediaParts(referencedTemplate, mediaNames, mediaPartSizes)
        val entrySizes = zipEntrySizesStreaming(candidate)
        val mediaSizes = mediaNames.map { name -> checkNotNull(entrySizes[name]) }
        val totalMediaBytes = mediaSizes.sumOf { it.first }
        val totalExpandedBytes = entrySizes.values.sumOf { it.first }

        assertEquals(3, mediaSizes.size)
        assertEquals(mediaPartSizes.map { it.toLong() }, mediaSizes.map { it.first })
        assertEquals(32L * 1024 * 1024, totalMediaBytes)
        assertTrue(mediaSizes.all { it.first < 12L * 1024 * 1024 })
        assertTrue("Complete expanded package must stay below the 64 MiB guard",
            totalExpandedBytes < 64L * 1024 * 1024)
        assertTrue("Compressed DOCX must stay below the 20 MiB package guard",
            candidate.size.toLong() < 20L * 1024 * 1024)
        assertTrue("Fixture must stay below the 512-entry package guard", entrySizes.size <= 512)
        entrySizes.values.filter { it.first > 1024L * 1024 }.forEach { (expanded, compressed) ->
            assertTrue("Every expanded entry above 1 MiB must stay at or below 200:1",
                compressed > 0L && expanded <= compressed * 200L)
        }

        val imported = DocxImporter().import(candidate)
        assertEquals(2, imported.schemaVersion)
        assertEquals(listOf("word/media/logo.png"), imported.headerImageParts)

        val smallBoundaryCandidate = docxWithMediaParts(
            referencedTemplate,
            mediaNames,
            List(mediaNames.size) { 1_024 }
        )
        val expected = DocxImporter().import(smallBoundaryCandidate)
        val emptyImageBytes = ByteArray(0)
        assertEquals(
            "Exact-media boundary must preserve the valid template's semantic model",
            expected.copy(images = expected.images.map { it.copy(bytes = emptyImageBytes) }),
            imported.copy(images = imported.images.map { it.copy(bytes = emptyImageBytes) })
        )
        assertEquals(mediaNames, imported.imageParts)
        assertEquals(mediaNames, imported.images.map { it.partName })
        assertEquals(mediaPartSizes, imported.images.map { it.bytes.size })
    }


    @Test fun rejectsValidZip64PackageAsUnsupported() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val docx = instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx")
            .use { it.readBytes() }
        val zip64Docx = withZip64EndRecords(docx)
        val outputDir = checkNotNull(instrumentation.targetContext.getExternalFilesDir(null))
        check(outputDir.isDirectory || outputDir.mkdirs())
        val packageFile = File(outputDir, "zip64-fixture-${SystemClock.elapsedRealtime()}.docx")
            .apply { writeBytes(zip64Docx) }
        try {
            java.util.zip.ZipFile(packageFile).use { archive ->
                assertTrue("ZIP64 fixture must be readable by Android ZipFile", archive.entries().hasMoreElements())
            }
        } finally {
            packageFile.delete()
        }
        val error = runCatching { DocxImporter().import(zip64Docx) }.exceptionOrNull()
        assertTrue("ZIP64 DOCX is outside the bounded v1 profile", error is ImportException)
        assertEquals(ImportErrorCode.UNSUPPORTED_ELEMENT, (error as ImportException).code)
    }
    @Test fun rejectsForgedCentralCompressedSizeOnAndroid() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val source = instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx")
            .use { it.readBytes() }
        val wordNamespace = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
        val expandedDocument = """
            <w:document xmlns:w="$wordNamespace"><w:body><w:p><w:r><w:t>${"x".repeat(2 * 1024 * 1024)}</w:t></w:r></w:p>
            <w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="720" w:right="720" w:bottom="840" w:left="720"/></w:sectPr>
            </w:body></w:document>
        """.trimIndent().toByteArray()
        val expandedDocx = replaceZipPart(source, "word/document.xml", expandedDocument)
        val forgedDocx = overrideCentralCompressedSize(expandedDocx, "word/document.xml", 16 * 1024)
        val error = runCatching { DocxImporter().import(forgedDocx) }.exceptionOrNull()
        assertTrue("Forged compressed size must be rejected as an import error", error is ImportException)
        assertEquals(ImportErrorCode.PACKAGE_CORRUPT, (error as ImportException).code)
    }

    @Test fun rejectsHighlyCompressedXmlAboveExpansionRatioOnAndroid() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val source = instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx")
            .use { it.readBytes() }
        val wordNamespace = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
        val documentRelationships = String(
            readZipPart(source, "word/_rels/document.xml.rels"),
            Charsets.UTF_8
        )
        val headerRelationshipId = documentHeaderRelationshipId(documentRelationships)
        val sectionXml = supportedSectionXml().replace(
            "<w:sectPr>",
            """<w:sectPr><w:headerReference w:type="default" r:id="$headerRelationshipId"/>"""
        )
        val expandedDocument = """
            <?xml version="1.0" encoding="UTF-8"?>
            <w:document xmlns:w="$wordNamespace" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
              <w:body>
                <!--${"x".repeat(1_100_000)}-->
                <w:p><w:r><w:t>Expansion ratio fixture</w:t></w:r></w:p>
                $sectionXml
              </w:body>
            </w:document>
        """.trimIndent().toByteArray(Charsets.UTF_8)
        assertTrue("Expanded XML must exceed 1 MiB", expandedDocument.size > 1024 * 1024)
        assertTrue("Expanded XML must remain below the 4 MiB part cap", expandedDocument.size < 4 * 1024 * 1024)

        val control = replaceZipPart(
            source,
            "word/document.xml",
            expandedDocument,
            java.util.zip.Deflater.NO_COMPRESSION
        )
        val controlSizes = zipPartSizes(control, "word/document.xml")
        assertEquals(expandedDocument.size.toLong(), controlSizes.first)
        assertTrue("Control must have a measured compressed size", controlSizes.second > 0L)
        assertTrue(
            "Uncompressed control must not exceed the 200:1 ratio",
            controlSizes.first <= controlSizes.second * 200L
        )
        assertEquals(listOf("word/media/logo.png"), DocxImporter().import(control).imageParts)

        val compressed = replaceZipPart(source, "word/document.xml", expandedDocument)
        val compressedSizes = zipPartSizes(compressed, "word/document.xml")
        assertEquals(expandedDocument.size.toLong(), compressedSizes.first)
        assertTrue("Compressed XML must have a positive measured size", compressedSizes.second > 0L)
        android.util.Log.i(
            "Gate2ZipRatio",
            "expanded=${compressedSizes.first} compressed=${compressedSizes.second} ratio=${compressedSizes.first.toDouble() / compressedSizes.second}"
        )
        assertTrue(
            "Synthetic XML must exceed the 200:1 ratio using actual ZIP stream sizes",
            compressedSizes.first > compressedSizes.second * 200L
        )
        val error = runCatching { DocxImporter().import(compressed) }.exceptionOrNull()
        assertTrue("Highly compressed XML must be rejected as an import error", error is ImportException)
        assertEquals(ImportErrorCode.PACKAGE_LIMIT_EXCEEDED, (error as ImportException).code)
    }

    @Test fun rejectsStoredEntryWithUnaccountedTrailingData() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val source = instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx")
            .use { it.readBytes() }
        val logo = readZipPart(source, "word/media/logo.png")
        val storedPayload = logo + ByteArray(1024 * 1024) { 'x'.code.toByte() }
        val forgedDocx = withStoredLastPart(
            source,
            "word/media/logo.png",
            storedPayload,
            forgedVisibleSize = logo.size
        )
        val error = runCatching { DocxImporter().import(forgedDocx) }.exceptionOrNull()
        assertTrue("Stored entry with bytes beyond its declared extent must be rejected", error is ImportException)
        assertEquals(ImportErrorCode.PACKAGE_CORRUPT, (error as ImportException).code)
    }
    @Test fun importsValidStoredEntryAtItsDeclaredExtent() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val source = instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx")
            .use { it.readBytes() }
        val logo = readZipPart(source, "word/media/logo.png")
        val validStoredDocx = withStoredLastPart(source, "word/media/logo.png", logo)
        val imported = DocxImporter().import(validStoredDocx)
        assertEquals(listOf("word/media/logo.png"), imported.imageParts)
    }

    @Test fun rejectsStoredEntryGapBeforeFollowingLocalHeader() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val source = instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx")
            .use { it.readBytes() }
        val partName = "word/media/logo.png"
        val validStoredPackage = withStoredFirstPartAndGap(source, partName, byteArrayOf())
        assertEquals(listOf(partName), DocxImporter().import(validStoredPackage).imageParts)

        val gapPackage = withStoredFirstPartAndGap(
            source,
            partName,
            ByteArray(32) { 0x47.toByte() }
        )
        val error = runCatching { DocxImporter().import(gapPackage) }.exceptionOrNull()
        assertTrue("STORED payload followed by unaccounted gap must be rejected", error is ImportException)
        assertEquals(ImportErrorCode.PACKAGE_CORRUPT, (error as ImportException).code)
    }


    private fun overrideCentralCompressedSize(bytes: ByteArray, partName: String, size: Int): ByteArray {
        val result = bytes.copyOf()
        fun u16(offset: Int): Int =
            (result[offset].toInt() and 0xff) or ((result[offset + 1].toInt() and 0xff) shl 8)
        fun u32(offset: Int): Long =
            (u16(offset).toLong() and 0xffff) or ((u16(offset + 2).toLong() and 0xffff) shl 16)

        val searchStart = maxOf(0, result.size - 65_557)
        var end = -1
        for (offset in result.size - 22 downTo searchStart) {
            if (u32(offset) == 0x06054b50L && offset + 22 + u16(offset + 20) == result.size) {
                end = offset
                break
            }
        }
        check(end >= 0)
        var cursor = u32(end + 16).toInt()
        while (cursor < end) {
            check(u32(cursor) == 0x02014b50L)
            val nameLength = u16(cursor + 28)
            val extraLength = u16(cursor + 30)
            val commentLength = u16(cursor + 32)
            val name = String(result, cursor + 46, nameLength, Charsets.US_ASCII)
            if (name == partName) {
                java.nio.ByteBuffer.wrap(result)
                    .order(java.nio.ByteOrder.LITTLE_ENDIAN)
                    .putInt(cursor + 20, size)
                return result
            }
            cursor += 46 + nameLength + extraLength + commentLength
        }
        error("Missing central directory entry: $partName")
    }
    private fun withStoredFirstPartAndGap(
        packageBytes: ByteArray,
        partName: String,
        gap: ByteArray
    ): ByteArray {
        val parts = linkedMapOf<String, ByteArray>()
        java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(packageBytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                parts[entry.name] = zip.readBytes()
            }
        }
        val storedPayload = parts.remove(partName) ?: error("Missing ZIP part: $partName")
        val output = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(output).use { zip ->
            val crc = java.util.zip.CRC32().apply { update(storedPayload) }.value
            val storedEntry = java.util.zip.ZipEntry(partName).apply {
                method = java.util.zip.ZipEntry.STORED
                size = storedPayload.size.toLong()
                compressedSize = storedPayload.size.toLong()
                this.crc = crc
            }
            zip.putNextEntry(storedEntry)
            zip.write(storedPayload)
            zip.closeEntry()
            parts.forEach { (name, content) ->
                zip.putNextEntry(java.util.zip.ZipEntry(name))
                zip.write(content)
                zip.closeEntry()
            }
        }
        val validPackage = output.toByteArray()
        if (gap.isEmpty()) return validPackage

        val source = java.nio.ByteBuffer.wrap(validPackage)
            .order(java.nio.ByteOrder.LITTLE_ENDIAN)
        val eocdOffset = (validPackage.size - 22 downTo maxOf(0, validPackage.size - 65_557))
            .firstOrNull { offset ->
                source.getInt(offset) == 0x06054b50 &&
                    offset + 22 + (source.getShort(offset + 20).toInt() and 0xffff) == validPackage.size
            } ?: error("Missing ZIP end-of-central-directory record")
        val directoryOffset = source.getInt(eocdOffset + 16).toLong() and 0xffff_ffffL
        var cursor = directoryOffset.toInt()
        val centralRecords = mutableListOf<Pair<Int, Long>>()
        var storedLocalOffset: Long? = null
        while (cursor < eocdOffset) {
            check(source.getInt(cursor) == 0x02014b50)
            val nameLength = source.getShort(cursor + 28).toInt() and 0xffff
            val extraLength = source.getShort(cursor + 30).toInt() and 0xffff
            val commentLength = source.getShort(cursor + 32).toInt() and 0xffff
            val name = String(validPackage, cursor + 46, nameLength, Charsets.US_ASCII)
            val localOffset = source.getInt(cursor + 42).toLong() and 0xffff_ffffL
            centralRecords += cursor to localOffset
            if (name == partName) storedLocalOffset = localOffset
            cursor += 46 + nameLength + extraLength + commentLength
        }
        check(cursor == eocdOffset)
        val localOffset = checkNotNull(storedLocalOffset)
        val nextLocalOffset = centralRecords.asSequence()
            .map(Pair<Int, Long>::second)
            .filter { it > localOffset }
            .minOrNull() ?: error("STORED entry must precede another local header")
        val localNameLength = source.getShort(localOffset.toInt() + 26).toInt() and 0xffff
        val localExtraLength = source.getShort(localOffset.toInt() + 28).toInt() and 0xffff
        val dataOffset = localOffset.toInt() + 30 + localNameLength + localExtraLength
        val insertionOffset = dataOffset + storedPayload.size
        check(nextLocalOffset == insertionOffset.toLong()) {
            "Expected the following local header immediately after the STORED payload"
        }

        val result = ByteArray(validPackage.size + gap.size)
        validPackage.copyInto(result, endIndex = insertionOffset)
        gap.copyInto(result, destinationOffset = insertionOffset)
        validPackage.copyInto(
            result,
            destinationOffset = insertionOffset + gap.size,
            startIndex = insertionOffset
        )
        val patched = java.nio.ByteBuffer.wrap(result).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        centralRecords.forEach { (recordOffset, oldLocalOffset) ->
            if (oldLocalOffset >= insertionOffset) {
                patched.putInt(recordOffset + gap.size + 42, (oldLocalOffset + gap.size).toInt())
            }
        }
        patched.putInt(eocdOffset + gap.size + 16, (directoryOffset + gap.size).toInt())
        return result
    }
    private fun withStoredLastPart(
        packageBytes: ByteArray,
        partName: String,
        storedPayload: ByteArray,
        forgedVisibleSize: Int? = null
    ): ByteArray {
        require(forgedVisibleSize == null || forgedVisibleSize in 0..storedPayload.size)
        val parts = linkedMapOf<String, ByteArray>()
        java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(packageBytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                parts[entry.name] = zip.readBytes()
            }
        }
        val packageOutput = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(packageOutput).use { zip ->
            parts.filterKeys { it != partName }.forEach { (name, bytes) ->
                zip.putNextEntry(java.util.zip.ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
            val fullCrc = java.util.zip.CRC32().apply { update(storedPayload) }.value
            val entry = java.util.zip.ZipEntry(partName).apply {
                method = java.util.zip.ZipEntry.STORED
                size = storedPayload.size.toLong()
                compressedSize = storedPayload.size.toLong()
                crc = fullCrc
            }
            zip.putNextEntry(entry)
            zip.write(storedPayload)
            zip.closeEntry()
        }
        val validPackage = packageOutput.toByteArray()
        if (forgedVisibleSize == null) return validPackage
        val prefixCrc = java.util.zip.CRC32().apply {
            update(storedPayload, 0, forgedVisibleSize)
        }.value.toInt()
        return forgeStoredSizeAndCrc(validPackage, partName, forgedVisibleSize, prefixCrc)
    }

    private fun forgeStoredSizeAndCrc(bytes: ByteArray, partName: String, size: Int, crc: Int): ByteArray {
        val result = bytes.copyOf()
        fun u16(offset: Int): Int =
            (result[offset].toInt() and 0xff) or ((result[offset + 1].toInt() and 0xff) shl 8)
        fun u32(offset: Int): Long =
            (u16(offset).toLong() and 0xffff) or ((u16(offset + 2).toLong() and 0xffff) shl 16)

        val searchStart = maxOf(0, result.size - 65_557)
        var end = -1
        for (offset in result.size - 22 downTo searchStart) {
            if (u32(offset) == 0x06054b50L && offset + 22 + u16(offset + 20) == result.size) {
                end = offset
                break
            }
        }
        check(end >= 0)
        var cursor = u32(end + 16).toInt()
        while (cursor < end) {
            check(u32(cursor) == 0x02014b50L)
            val nameLength = u16(cursor + 28)
            val extraLength = u16(cursor + 30)
            val commentLength = u16(cursor + 32)
            val name = String(result, cursor + 46, nameLength, Charsets.US_ASCII)
            if (name == partName) {
                val localOffset = u32(cursor + 42).toInt()
                val buffer = java.nio.ByteBuffer.wrap(result).order(java.nio.ByteOrder.LITTLE_ENDIAN)
                buffer.putInt(localOffset + 14, crc)
                    .putInt(localOffset + 18, size)
                    .putInt(localOffset + 22, size)
                    .putInt(cursor + 16, crc)
                    .putInt(cursor + 20, size)
                    .putInt(cursor + 24, size)
                return result
            }
            cursor += 46 + nameLength + extraLength + commentLength
        }
        error("Missing central directory entry: $partName")
    }



    private fun pngBytes(width: Int, height: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        return try {
            java.io.ByteArrayOutputStream().use { output ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
                output.toByteArray()
            }
        } finally {
            bitmap.recycle()
        }
    }

    private fun docxWithMediaParts(
        source: ByteArray,
        mediaPartNames: List<String>,
        mediaPartSizes: List<Int>
    ): ByteArray {
        require(mediaPartNames.isNotEmpty())
        require(mediaPartNames.size == mediaPartSizes.size)
        require(mediaPartNames.first() == "word/media/logo.png")
        require(mediaPartNames.distinct().size == mediaPartNames.size)
        require(mediaPartSizes.all { it > 0 })
        val mediaParts = mediaPartNames.mapIndexed { index, name ->
            name to (mediaPartSizes[index] to (0xF07AL + index))
        }.toMap()
        val output = java.io.ByteArrayOutputStream()
        val seen = mutableSetOf<String>()
        java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(source)).use { input ->
            java.util.zip.ZipOutputStream(output).use { zip ->
                while (true) {
                    val entry = input.nextEntry ?: break
                    val bytes = input.readBytes()
                    zip.putNextEntry(java.util.zip.ZipEntry(entry.name))
                    val mediaPart = mediaParts[entry.name]
                    if (mediaPart == null) {
                        zip.write(bytes)
                    } else {
                        writeValidatedLargePng(zip, mediaPart.first, mediaPart.second)
                    }
                    zip.closeEntry()
                    seen += entry.name
                }
                check(mediaPartNames.first() in seen)
                mediaPartNames.drop(1).forEach { name ->
                    check(name !in seen)
                    zip.putNextEntry(java.util.zip.ZipEntry(name))
                    val (targetBytes, seed) = checkNotNull(mediaParts[name])
                    writeValidatedLargePng(zip, targetBytes, seed)
                    zip.closeEntry()
                    seen += name
                }
                check(seen.containsAll(mediaPartNames))
            }
        }
        return output.toByteArray()
    }

    private fun writeValidatedLargePng(
        zip: java.util.zip.ZipOutputStream,
        targetBytes: Int,
        seed: Long
    ) {
        val image = pngWithLargeTextChunk(pngBytes(1, 1), targetBytes, seed)
        val decoded = checkNotNull(
            android.graphics.BitmapFactory.decodeByteArray(image, 0, image.size)
        ) {
            "Synthetic large PNG fixture must decode before DOCX packing"
        }
        try {
            check(decoded.width == 1 && decoded.height == 1)
        } finally {
            decoded.recycle()
        }
        zip.write(image)
    }

    private fun pngWithLargeTextChunk(base: ByteArray, targetBytes: Int, seed: Long): ByteArray {
        val iendTypeOffset = indexOfAscii(base, "IEND")
        check(iendTypeOffset >= 4)
        val iendChunkOffset = iendTypeOffset - 4
        val keyword = "Comment\u0000".toByteArray(Charsets.US_ASCII)
        val chunkDataBytes = targetBytes - base.size - 12
        check(chunkDataBytes > keyword.size)
        val chunkType = "tEXt".toByteArray(Charsets.US_ASCII)
        val output = java.io.ByteArrayOutputStream(targetBytes)
        val crc = java.util.zip.CRC32()

        output.write(base, 0, iendChunkOffset)
        writePngUInt32(output, chunkDataBytes)
        output.write(chunkType)
        crc.update(chunkType)
        output.write(keyword)
        crc.update(keyword)

        var remaining = chunkDataBytes - keyword.size
        val random = java.util.Random(seed)
        while (remaining > 0) {
            if (remaining == 1) {
                val finalByte = byteArrayOf(32)
                output.write(finalByte)
                crc.update(finalByte)
                remaining--
                continue
            }
            val blockBytes = minOf(16 * 1024, remaining / 2)
            val block = ByteArray(blockBytes)
            random.nextBytes(block)
            block.indices.forEach { index ->
                block[index] = (32 + (block[index].toInt() and 0xff) % 95).toByte()
            }
            output.write(block)
            output.write(block)
            crc.update(block)
            crc.update(block)
            remaining -= blockBytes * 2
        }

        writePngUInt32(output, crc.value.toInt())
        output.write(base, iendChunkOffset, base.size - iendChunkOffset)
        check(output.size() == targetBytes)
        return output.toByteArray()
    }

    private fun writePngUInt32(output: java.io.ByteArrayOutputStream, value: Int) {
        output.write(value ushr 24 and 0xff)
        output.write(value ushr 16 and 0xff)
        output.write(value ushr 8 and 0xff)
        output.write(value and 0xff)
    }

    private fun zipEntrySizesStreaming(packageBytes: ByteArray): Map<String, Pair<Long, Long>> {
        val sizes = linkedMapOf<String, Pair<Long, Long>>()
        val buffer = ByteArray(8 * 1024)
        java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(packageBytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                var expandedBytes = 0L
                while (true) {
                    val count = zip.read(buffer)
                    if (count < 0) break
                    expandedBytes += count
                }
                zip.closeEntry()
                sizes[entry.name] = expandedBytes to entry.compressedSize
            }
        }
        return sizes
    }

    private fun sha256ZipPart(packageBytes: ByteArray, partName: String): ByteArray {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(8 * 1024)
        java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(packageBytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.name != partName) {
                    zip.closeEntry()
                    continue
                }
                while (true) {
                    val count = zip.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
                return digest.digest()
            }
        }
        error("Missing ZIP part: $partName")
    }


    private fun indexOfAscii(bytes: ByteArray, value: String): Int {
        val target = value.toByteArray(Charsets.US_ASCII)
        return (0..bytes.size - target.size).firstOrNull { offset ->
            target.indices.all { index -> bytes[offset + index] == target[index] }
        } ?: -1
    }

    private fun readZipPart(packageBytes: ByteArray, name: String): ByteArray =
        java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(packageBytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val bytes = zip.readBytes()
                if (entry.name == name) return@use bytes
            }
            error("Missing ZIP part: $name")
        }

    private fun zipPartSizes(packageBytes: ByteArray, name: String): Pair<Long, Long> {
        var sizes: Pair<Long, Long>? = null
        java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(packageBytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val expanded = zip.readBytes()
                zip.closeEntry()
                if (entry.name == name) {
                    sizes = expanded.size.toLong() to entry.compressedSize
                }
            }
        }
        return checkNotNull(sizes) { "Missing ZIP part: $name" }
    }

    private fun replaceZipPart(
        packageBytes: ByteArray,
        name: String,
        replacement: ByteArray,
        compressionLevel: Int = java.util.zip.Deflater.DEFAULT_COMPRESSION
    ): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(packageBytes)).use { input ->
            java.util.zip.ZipOutputStream(output).use { zip ->
                zip.setLevel(compressionLevel)
                while (true) {
                    val entry = input.nextEntry ?: break
                    val bytes = input.readBytes()
                    zip.putNextEntry(java.util.zip.ZipEntry(entry.name))
                    zip.write(if (entry.name == name) replacement else bytes)
                    zip.closeEntry()
                }
            }
        }
        return output.toByteArray()
    }

    private fun docxWithMoreThan512Entries(): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(output).use { zip ->
            fun part(name: String, body: String) {
                zip.putNextEntry(java.util.zip.ZipEntry(name))
                zip.write(body.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            part("[Content_Types].xml", """<Types><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/></Types>""")
            part("_rels/.rels", """<Relationships><Relationship Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>""")
            part("word/document.xml", """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body/></w:document>""")
            part("word/_rels/document.xml.rels", "<Relationships/>")
            repeat(509) { index ->
                part("word/header$index.xml", """<w:hdr xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"/>""")
            }
        }
        return output.toByteArray()
    }

    private fun docxWithExactly512Entries(source: ByteArray): ByteArray {
        val originalEntries = mutableListOf<Pair<String, ByteArray>>()
        val originalNames = mutableSetOf<String>()
        java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(source)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val bytes = zip.readBytes()
                check(originalNames.add(entry.name)) {
                    "Bundled DOCX unexpectedly contains duplicate entries"
                }
                originalEntries += entry.name to bytes
            }
        }
        check(originalEntries.size < 512) { "Bundled DOCX must leave room for synthetic entries" }

        val output = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(output).use { zip ->
            originalEntries.forEach { (name, bytes) ->
                zip.putNextEntry(java.util.zip.ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
            var directoryIndex = 0
            repeat(512 - originalEntries.size) {
                var name: String
                do {
                    name = "word/fotolapor-boundary-$directoryIndex/"
                    directoryIndex++
                } while (!originalNames.add(name))
                zip.putNextEntry(java.util.zip.ZipEntry(name))
                zip.closeEntry()
            }
        }
        return output.toByteArray()
    }
    private fun withDuplicateCentralDirectoryEntry(bytes: ByteArray, duplicateName: String): ByteArray {
        val eocdOffset = indexOfAscii(bytes, "PK\u0005\u0006")
        check(eocdOffset >= 0)
        val source = java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        val entryCount = source.getShort(eocdOffset + 10).toInt() and 0xffff
        val directorySize = source.getInt(eocdOffset + 12).toLong() and 0xffff_ffffL
        val directoryOffset = source.getInt(eocdOffset + 16).toLong() and 0xffff_ffffL
        var cursor = directoryOffset.toInt()
        var duplicateRecord: ByteArray? = null
        repeat(entryCount) {
            check(source.getInt(cursor) == 0x02014b50)
            val nameLength = source.getShort(cursor + 28).toInt() and 0xffff
            val extraLength = source.getShort(cursor + 30).toInt() and 0xffff
            val commentLength = source.getShort(cursor + 32).toInt() and 0xffff
            val recordLength = 46 + nameLength + extraLength + commentLength
            val name = String(bytes, cursor + 46, nameLength, Charsets.US_ASCII)
            if (name == duplicateName) {
                duplicateRecord = bytes.copyOfRange(cursor, cursor + recordLength)
            }
            cursor += recordLength
        }
        val record = checkNotNull(duplicateRecord) { "Missing central-directory entry $duplicateName" }
        check(cursor == eocdOffset)
        val output = ByteArray(bytes.size + record.size)
        bytes.copyInto(output, endIndex = eocdOffset)
        record.copyInto(output, destinationOffset = eocdOffset)
        bytes.copyInto(output, destinationOffset = eocdOffset + record.size, startIndex = eocdOffset)
        val newEocdOffset = eocdOffset + record.size
        java.nio.ByteBuffer.wrap(output).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
            putShort(newEocdOffset + 8, (entryCount + 1).toShort())
            putShort(newEocdOffset + 10, (entryCount + 1).toShort())
            putInt(newEocdOffset + 12, (directorySize + record.size).toInt())
        }
        return output
    }


    private fun withZip64EndRecords(bytes: ByteArray): ByteArray {
        val eocdOffset = indexOfAscii(bytes, "PK\u0005\u0006")
        check(eocdOffset >= 0)
        val source = java.nio.ByteBuffer.wrap(bytes).order(java.nio.ByteOrder.LITTLE_ENDIAN)
        val entriesOnDisk = source.getShort(eocdOffset + 8).toInt() and 0xffff
        val entryCount = source.getShort(eocdOffset + 10).toInt() and 0xffff
        val directorySize = source.getInt(eocdOffset + 12).toLong() and 0xffff_ffffL
        val directoryOffset = source.getInt(eocdOffset + 16).toLong() and 0xffff_ffffL
        val commentLength = source.getShort(eocdOffset + 20).toInt() and 0xffff
        val comment = bytes.copyOfRange(eocdOffset + 22, eocdOffset + 22 + commentLength)
        val output = java.io.ByteArrayOutputStream()
        output.write(bytes, 0, eocdOffset)

        val zip64Offset = eocdOffset.toLong()
        output.write(java.nio.ByteBuffer.allocate(56).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
            putInt(0x06064b50)
            putLong(44L)
            putShort(45)
            putShort(45)
            putInt(0)
            putInt(0)
            putLong(entriesOnDisk.toLong())
            putLong(entryCount.toLong())
            putLong(directorySize)
            putLong(directoryOffset)
        }.array())
        output.write(java.nio.ByteBuffer.allocate(20).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
            putInt(0x07064b50)
            putInt(0)
            putLong(zip64Offset)
            putInt(1)
        }.array())
        output.write(java.nio.ByteBuffer.allocate(22 + comment.size).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply {
            putInt(0x06054b50)
            putShort(0)
            putShort(0)
            putShort(0xffff.toShort())
            putShort(0xffff.toShort())
            putInt(0xffff_ffff.toInt())
            putInt(0xffff_ffff.toInt())
            putShort(comment.size.toShort())
            put(comment)
        }.array())
        return output.toByteArray()
    }

    private fun assertRealisticPhotoVisibleInPdfRaster(
        sourceFile: File,
        renderedPage: Bitmap,
        page: LayoutPage,
        photo: LayoutElement.Photo
    ): Int {
        val source = BitmapFactory.decodeFile(sourceFile.absolutePath)
            ?: throw AssertionError("Realistic source photo must decode: ${sourceFile.name}")
        try {
            assertEquals(photo.photo.widthPixels, source.width)
            assertEquals(photo.photo.heightPixels, source.height)
            val bounds = photo.bounds
            val scale = minOf(
                (bounds.right - bounds.left) / source.width,
                (bounds.bottom - bounds.top) / source.height
            )
            val drawnWidth = source.width * scale
            val drawnHeight = source.height * scale
            val drawnLeft = (bounds.left + bounds.right - drawnWidth) / 2f
            val drawnTop = (bounds.top + bounds.bottom - drawnHeight) / 2f
            val scaleX = renderedPage.width / page.widthPoints
            val scaleY = renderedPage.height / page.heightPoints
            val fractions = (1..9).map { it / 10f }
            val matchedRasterPixels = mutableSetOf<Pair<Int, Int>>()
            for (sourceYFraction in fractions) {
                for (sourceXFraction in fractions) {
                    val sourceX = (source.width * sourceXFraction).toInt()
                        .coerceIn(0, source.width - 1)
                    val sourceY = (source.height * sourceYFraction).toInt()
                        .coerceIn(0, source.height - 1)
                    val expected = source.getPixel(sourceX, sourceY)
                    val rasterX = ((drawnLeft + (sourceX + 0.5f) * scale) * scaleX)
                        .toInt().coerceIn(0, renderedPage.width - 1)
                    val rasterY = ((drawnTop + (sourceY + 0.5f) * scale) * scaleY)
                        .toInt().coerceIn(0, renderedPage.height - 1)
                    var matched = false
                    for (dy in -1..1) {
                        for (dx in -1..1) {
                            val x = rasterX + dx
                            val y = rasterY + dy
                            if (x !in 0 until renderedPage.width || y !in 0 until renderedPage.height) {
                                continue
                            }
                            val actual = renderedPage.getPixel(x, y)
                            val closeEnough =
                                kotlin.math.abs(Color.red(expected) - Color.red(actual)) <= 48 &&
                                    kotlin.math.abs(Color.green(expected) - Color.green(actual)) <= 48 &&
                                    kotlin.math.abs(Color.blue(expected) - Color.blue(actual)) <= 48
                            if (closeEnough) {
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
                "PDF raster must preserve sampled pixels from ${sourceFile.name}; " +
                    "matched=${matchedRasterPixels.size}/81",
                matchedRasterPixels.size >= 49
            )
            return matchedRasterPixels.size
        } finally {
            source.recycle()
        }
    }

    private fun assertPhotoLabelVisibleInPdfRaster(
        sourceFile: File,
        renderedPage: Bitmap,
        page: LayoutPage,
        photo: LayoutElement.Photo
    ): Int {
        val source = BitmapFactory.decodeFile(sourceFile.absolutePath)
            ?: throw AssertionError("P01 source photo must decode")
        try {
            assertEquals(photo.photo.widthPixels, source.width)
            assertEquals(photo.photo.heightPixels, source.height)
            val labelBackgroundSourcePixels = mutableListOf<Pair<Int, Int>>()
            for (y in 8 until minOf(source.height, 60)) {
                for (x in 8 until minOf(source.width, 120)) {
                    val pixel = source.getPixel(x, y)
                    if (Color.red(pixel) >= 200 && Color.green(pixel) >= 200 &&
                        Color.blue(pixel) >= 200
                    ) {
                        labelBackgroundSourcePixels += x to y
                    }
                }
            }
            assertTrue(
                "P01 source fixture must contain a bright label background",
                labelBackgroundSourcePixels.size >= 5
            )

            val glyphSourcePixels = mutableListOf<Pair<Int, Int>>()
            for (y in 12 until minOf(source.height, 56)) {
                for (x in 16 until minOf(source.width, 96)) {
                    val pixel = source.getPixel(x, y)
                    if (Color.red(pixel) <= 64 && Color.green(pixel) <= 64 &&
                        Color.blue(pixel) <= 64
                    ) {
                        glyphSourcePixels += x to y
                    }
                }
            }
            assertTrue("P01 source fixture must contain dark glyph pixels", glyphSourcePixels.size >= 5)

            val bounds = photo.bounds
            val imageScale = minOf(
                (bounds.right - bounds.left) / source.width,
                (bounds.bottom - bounds.top) / source.height
            )
            val drawnWidth = source.width * imageScale
            val drawnHeight = source.height * imageScale
            val drawnLeft = (bounds.left + bounds.right - drawnWidth) / 2f
            val drawnTop = (bounds.top + bounds.bottom - drawnHeight) / 2f
            val scaleX = renderedPage.width / page.widthPoints
            val scaleY = renderedPage.height / page.heightPoints
            fun mapToPdf(sourcePixels: List<Pair<Int, Int>>): Set<Pair<Int, Int>> =
                sourcePixels.map { (sourceX, sourceY) ->
                    val x = ((drawnLeft + (sourceX + 0.5f) * imageScale) * scaleX)
                        .toInt().coerceIn(0, renderedPage.width - 1)
                    val y = ((drawnTop + (sourceY + 0.5f) * imageScale) * scaleY)
                        .toInt().coerceIn(0, renderedPage.height - 1)
                    x to y
                }.toSet()
            fun matchingPixels(
                mappedSourcePixels: Set<Pair<Int, Int>>,
                matches: (Int) -> Boolean
            ): Int {
                val matchedRasterPixels = mutableSetOf<Pair<Int, Int>>()
                mappedSourcePixels.forEach { (x, y) ->
                    for (dy in -1..1) {
                        for (dx in -1..1) {
                            val sampleX = x + dx
                            val sampleY = y + dy
                            if (sampleX in 0 until renderedPage.width &&
                                sampleY in 0 until renderedPage.height &&
                                matches(renderedPage.getPixel(sampleX, sampleY))
                            ) {
                                matchedRasterPixels += sampleX to sampleY
                            }
                        }
                    }
                }
                return matchedRasterPixels.size
            }

            val matchingBackgroundPixels = matchingPixels(mapToPdf(labelBackgroundSourcePixels)) { pixel ->
                Color.red(pixel) >= 160 && Color.green(pixel) >= 160 && Color.blue(pixel) >= 160
            }
            assertTrue(
                "PDF raster must retain multiple pixels from the P01 label background; matched=$matchingBackgroundPixels",
                matchingBackgroundPixels >= 3
            )
            val matchingGlyphPixels = matchingPixels(mapToPdf(glyphSourcePixels)) { pixel ->
                Color.red(pixel) <= 120 && Color.green(pixel) <= 120 && Color.blue(pixel) <= 120
            }
            assertTrue(
                "P01 glyph must be visible in PDF raster; matched=$matchingGlyphPixels",
                matchingGlyphPixels >= 3
            )
            return matchingGlyphPixels
        } finally {
            source.recycle()
        }
    }
    private companion object {
        /**
         * The exported branding line uses LayoutTextStyle.METADATA (0xFF526575, red channel 82).
         * A black-ink threshold of 80 can never match it, so "any non-white pixel" is the honest test
         * for "the footer was painted" and for glyph shape comparison.
         */
        const val BRANDING_INK_THRESHOLD = 200
    }

    private fun footerInkPixels(bitmap: Bitmap, page: LayoutPage): Int {
        val scaleX = bitmap.width / page.widthPoints
        val scaleY = bitmap.height / page.heightPoints
        val left = (page.footer.left * scaleX).toInt().coerceIn(0, bitmap.width)
        val right = kotlin.math.ceil(page.footer.right * scaleX).toInt().coerceIn(left, bitmap.width)
        val top = (page.footer.top * scaleY).toInt().coerceIn(0, bitmap.height)
        val bottom = kotlin.math.ceil(page.footer.bottom * scaleY).toInt().coerceIn(top, bitmap.height)
        var ink = 0
        for (y in top until bottom) {
            for (x in left until right) {
                if (Color.red(bitmap.getPixel(x, y)) < BRANDING_INK_THRESHOLD) ink++
            }
        }
        return ink
    }
    private fun footerGlyphMismatchCount(bitmap: Bitmap, page: LayoutPage): Int {
        val referenceFile = File.createTempFile(
            "fotolapor-footer-reference",
            ".pdf",
            InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
        )
        var expectedForCleanup: Bitmap? = null
        try {
            val expected = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888)
            expectedForCleanup = expected
            val document = PdfDocument()
            try {
                val pageInfo = PdfDocument.PageInfo.Builder(
                    page.widthPoints.toInt(), page.heightPoints.toInt(), 1
                ).create()
                val referencePage = document.startPage(pageInfo)
                referencePage.canvas.drawColor(Color.WHITE)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    // Matches PdfExportEngine: LayoutTextStyle.METADATA colour with 10 pt centred text.
                    color = 0xFF526575.toInt()
                    textSize = 10f
                    textAlign = Paint.Align.CENTER
                }
                referencePage.canvas.drawText(
                    "Generated with FotoLapor",
                    (page.footer.left + page.footer.right) / 2f,
                    (page.footer.top + page.footer.bottom) / 2f + 3f,
                    paint
                )
                document.finishPage(referencePage)
                java.io.FileOutputStream(referenceFile).use { output -> document.writeTo(output) }
            } finally {
                document.close()
            }

            ParcelFileDescriptor.open(referenceFile, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    assertEquals(1, renderer.pageCount)
                    renderer.openPage(0).use { referencePage ->
                        referencePage.render(
                            expected, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY
                        )
                    }
                }
            }

            val footer = page.footer
            val scaleX = bitmap.width / page.widthPoints
            val scaleY = bitmap.height / page.heightPoints
            val left = (footer.left * scaleX).toInt().coerceIn(0, bitmap.width)
            val right = kotlin.math.ceil(footer.right * scaleX).toInt().coerceIn(left, bitmap.width)
            val top = (footer.top * scaleY).toInt().coerceIn(0, bitmap.height)
            val bottom = kotlin.math.ceil(footer.bottom * scaleY).toInt().coerceIn(top, bitmap.height)
            var mismatches = 0
            for (y in top until bottom) {
                for (x in left until right) {
                    val expectedInk = Color.red(expected.getPixel(x, y)) < BRANDING_INK_THRESHOLD
                    val actualInk = Color.red(bitmap.getPixel(x, y)) < BRANDING_INK_THRESHOLD
                    if (expectedInk != actualInk) mismatches++
                }
            }
            return mismatches
        } finally {
            expectedForCleanup?.recycle()
            referenceFile.delete()
        }
    }




    private fun withDirectoryEntries(docx: ByteArray, directoryNames: List<String>): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(output).use { outputZip ->
            java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(docx)).use { input ->
                directoryNames.forEach { name ->
                    outputZip.putNextEntry(java.util.zip.ZipEntry(name))
                    outputZip.closeEntry()
                }
                while (true) {
                    val entry = input.nextEntry ?: break
                    if (!entry.isDirectory) {
                        outputZip.putNextEntry(java.util.zip.ZipEntry(entry.name))
                        input.copyTo(outputZip)
                        outputZip.closeEntry()
                    }
                    input.closeEntry()
                }
            }
        }
        return output.toByteArray()
    }

    private fun sha256(file: File): String =
        MessageDigest.getInstance("SHA-256").digest(file.readBytes())
            .joinToString("") { "%02x".format(it) }

    private class RepeatingInputStream(private var remaining: Int) : java.io.InputStream() {
        var readAfterFixtureEnd = false

        override fun available(): Int = remaining

        override fun read(): Int {
            if (remaining == 0) {
                readAfterFixtureEnd = true
                throw java.io.IOException("Read after synthetic package-limit fixture")
            }
            remaining--
            return 0
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
            if (length == 0) return 0
            if (remaining == 0) {
                readAfterFixtureEnd = true
                throw java.io.IOException("Read after synthetic package-limit fixture")
            }
            val count = minOf(length, remaining)
            buffer.fill(0, offset, offset + count)
            remaining -= count
            return count
        }
    }

}
