package com.fotolapor.poc.report

import android.app.ActivityManager
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.PhotoPlacementJson
import com.fotolapor.poc.report.data.PhotoRepository
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.max

@RunWith(AndroidJUnit4::class)
class ProductPdfExportStressInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val token = UUID.randomUUID().toString().replace("-", "")
    private val databaseName = "story19_stress_$token.db"
    private val activeKey = "story19_stress_active_$token"
    private val workManager by lazy { WorkManager.getInstance(context) }
    private val jobStore by lazy { ProductPdfExportJobStore(File(context.filesDir, "product-pdf-jobs")) }
    private val pointers = mutableListOf<ProductPdfExportJobPointer>()
    private val reportIds = mutableListOf<String>()
    private lateinit var database: ReportDatabase
    private lateinit var reportRepository: ReportRepository
    private lateinit var photoRepository: PhotoRepository
    private lateinit var coordinator: ProductPdfExportCoordinator

    @Before
    fun setUp() {
        database = ReportDatabase.open(context, databaseName)
        reportRepository = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, activeKey))
        photoRepository = PhotoRepository(database, context.filesDir)
        coordinator = ProductPdfExportCoordinator(
            context = context,
            store = jobStore,
            workManager = workManager,
            databaseName = databaseName,
        )
    }

    @After
    fun tearDown() {
        pointers.forEach { pointer ->
            runCatching { workManager.cancelUniqueWork(ProductPdfExportCoordinator.uniqueWorkName(pointer.reportId)).result.get() }
            runCatching { File(context.filesDir, "product-pdf-jobs/snapshots/${pointer.jobId}.json").delete() }
            runCatching { File(context.filesDir, "product-pdf-jobs/latest/${pointer.reportId}.json").delete() }
        }
        reportIds.forEach { reportId ->
            File(context.filesDir, "reports/$reportId").deleteRecursively()
            File(context.cacheDir, "fotolapor-exports/$reportId").deleteRecursively()
        }
        runCatching { runBlocking { PreferenceActiveReportStore(context, activeKey).set(null) } }
        database.close()
        context.deleteDatabase(databaseName)
    }

    @Test
    fun offlineReportExportStressMatrixCapturesBaselines() = runBlocking(Dispatchers.Default) {
        assertEquals("API 36 emulator must be the active target", 36, android.os.Build.VERSION.SDK_INT)
        assertEquals("Airplane mode must stay enabled for this offline run", 1, Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0))
        assertEquals("Wi-Fi must stay disabled for this offline run", "0", Settings.Global.getString(context.contentResolver, "wifi_on"))
        assertEquals("Product package must not request internet", android.content.pm.PackageManager.PERMISSION_DENIED,
            context.packageManager.checkPermission(android.Manifest.permission.INTERNET, context.packageName))

        val evidenceDir = requireNotNull(context.getExternalFilesDir("story-1-9"))
        assertTrue(evidenceDir.isDirectory || evidenceDir.mkdirs())
        val resultFile = File(evidenceDir, "stress-matrix-$token.md")
        resultFile.writeText(
            "# Story 1.9 export stress baseline\n\n" +
                "Device API=${android.os.Build.VERSION.SDK_INT}; offline=true; package has no INTERNET permission.\n" +
                "Fixture methodology: four locally bundled CC0 realistic JPEGs, reused round-robin to reach each row count; " +
                "portrait and landscape originals retained. This characterizes repeated realistic input, not 300 unique images.\n" +
                "PSS is sampled from the FotoLapor process; Java heap is sampled in the instrumentation process; " +
                "main-thread ping is a lightweight handler barrier, not a full interaction-latency benchmark. No numeric pass thresholds are set.\n\n" +
                "| Rows | Duration ms | Max PSS KiB | Max sampled heap bytes | Main ping max ms | Samples | Pages | PDF bytes | Free cache bytes before/after | Order SHA-256 |\n" +
                "|---:|---:|---:|---:|---:|---:|---:|---:|---:|---|\n",
        )

        val fixtureNames = listOf(
            "hvac-repair.jpg",
            "hvac-technician-960.jpg",
            "electric-meter-960.jpg",
            "electric-meter-installation-960.jpg",
        )
        val fixtureFiles = fixtureNames.map { name ->
            val destination = File(context.cacheDir, "story19-stress-fixtures/$name")
            destination.parentFile?.mkdirs()
            InstrumentationRegistry.getInstrumentation().context.assets.open("realistic/$name").use { input ->
                destination.outputStream().use(input::copyTo)
            }
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(destination.absolutePath, options)
            assertTrue("Fixture must have valid dimensions: $name", options.outWidth > 0 && options.outHeight > 0)
            Fixture(name, destination, options.outWidth, options.outHeight, sha256(destination))
        }
        assertTrue("Fixture set must include portrait and landscape", fixtureFiles.any { it.width > it.height } && fixtureFiles.any { it.height > it.width })

        try {
            for (photoCount in listOf(10, 50, 100, 300)) {
                val reportId = "stress19_${token}_$photoCount"
                reportIds += reportId
                val report = reportRepository.createDraft(
                    projectId = reportRepository.createProject("Fixture project").id,
                    template = BuiltInTemplates.all.first(),
                    title = "Story 1.9 $photoCount photo baseline",
                    jobDate = "2026-11-06",
                    staffName = "Offline QA fixture",
                    locationText = "API 36 emulator",
                    reportId = reportId,
                )
                val fixtureDir = File(context.filesDir, "reports/$reportId/photos/stress-fixtures")
                assertTrue(fixtureDir.isDirectory || fixtureDir.mkdirs())
                val copiedFixtures = fixtureFiles.map { fixture ->
                    val destination = File(fixtureDir, fixture.name)
                    fixture.file.copyTo(destination, overwrite = true)
                    assertEquals("Fixture copy must preserve source digest", fixture.sha256, sha256(destination))
                    fixture.copy(file = destination, relativePath = "reports/$reportId/photos/stress-fixtures/${fixture.name}")
                }
                val capturedAt = 1_800_000_000_000L
                val rows = (0 until photoCount).map { index ->
                    val fixture = copiedFixtures[index % copiedFixtures.size]
                    PhotoEntity(
                        id = "$token-$photoCount-$index",
                        reportId = reportId,
                        sourceRelativePath = fixture.relativePath,
                        sourceKind = "PICKER_IMPORT",
                        sourceSha256 = fixture.sha256,
                        mimeType = "image/jpeg",
                        byteSize = fixture.file.length(),
                        pixelWidth = fixture.width,
                        pixelHeight = fixture.height,
                        captureTimeUtcEpochMs = capturedAt + index,
                        importedAtEpochMs = capturedAt + 1_000L + index,
                        orientationDegrees = 0,
                        sortOrder = index,
                        processingStatus = "SOURCE_SAVED",
                        categoryId = "ALL",
                        caption = "Stress fixture photo ${index + 1}",
                    )
                }
                rows.forEach { database.photoDao().insert(it) }
                val ordered = photoRepository.photosForReport(reportId)
                assertEquals(photoCount, ordered.size)
                val watermark = photoRepository.loadPhotoWatermarkSettings(reportId)
                val compilation = ReportPreviewCompiler.compile(
                    report = report,
                    orderedPhotos = ordered,
                    photoWatermarkConfig = watermark.config,
                    photoPlacements = ordered.associate { it.id to PhotoPlacementJson.decode(it.layoutPlacementJson) },
                )
                assertFalse("$photoCount photo report must compile without blocking errors", compilation.isBlocking)
                val expectedOrder = ordered.map { it.id }
                val plannedOrder = requireNotNull(compilation.plan).pages
                    .flatMap { it.elements }
                    .mapNotNull { (it as? LayoutElement.Photo)?.photo?.id }
                assertEquals("Layout plan must retain every photo exactly once and in the saved order", expectedOrder, plannedOrder)
                assertEquals(photoCount, plannedOrder.toSet().size)

                val originalHashes = copiedFixtures.associate { it.relativePath to sha256(it.file) }
                val freeBefore = context.cacheDir.usableSpace
                val monitor = ExportMonitor(context)
                val startedAt = SystemClock.elapsedRealtime()
                monitor.start()
                val pointer = coordinator.startNew(
                    report = report,
                    compilation = compilation,
                    orderedPhotoSources = ordered,
                    acceptedWarningIds = compilation.warnings.map { it.id },
                )
                pointers += pointer
                val terminal = try {
                    withTimeout(8 * 60_000L) {
                        workManager.getWorkInfosByTagFlow(ProductPdfExportCoordinator.attemptTag(pointer.attemptId))
                            .first { infos -> infos.any { it.state.isFinished } }
                            .first { it.state.isFinished }
                    }
                } finally {
                    monitor.stop()
                }
                val durationMs = SystemClock.elapsedRealtime() - startedAt
                assertEquals("Export failed for $photoCount photo rows: ${terminal.outputData}", WorkInfo.State.SUCCEEDED, terminal.state)
                val outputPath = requireNotNull(terminal.outputData.getString(ProductPdfExportWorker.KEY_OUTPUT_PATH))
                val output = File(outputPath).canonicalFile
                assertTrue("Completed export must be a nonempty private PDF", output.isFile && output.length() > 0)
                assertEquals(output.length(), terminal.outputData.getLong(ProductPdfExportWorker.KEY_BYTE_COUNT, -1L))
                val pageCount = terminal.outputData.getInt(ProductPdfExportWorker.KEY_PAGE_COUNT, -1)
                assertEquals(requireNotNull(compilation.plan).pages.size, pageCount)
                ParcelFileDescriptor.open(output, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                    PdfRenderer(descriptor).use { renderer ->
                        assertEquals(pageCount, renderer.pageCount)
                        for (pageIndex in 0 until renderer.pageCount) renderer.openPage(pageIndex).close()
                    }
                }
                assertEquals("Retry/export must not change source fixture bytes", originalHashes,
                    copiedFixtures.associate { it.relativePath to sha256(it.file) })
                assertEquals("Snapshot checksum must be the completed result's checksum", pointer.snapshotSha256,
                    terminal.outputData.getString(ProductPdfExportWorker.KEY_SNAPSHOT_SHA256))

                val metrics = monitor.snapshot()
                val orderHash = sha256(expectedOrder.joinToString("\n").toByteArray())
                val freeAfter = context.cacheDir.usableSpace
                resultFile.appendText(
                    "| $photoCount | $durationMs | ${metrics.maxPssKb.get()} | ${metrics.maxHeapBytes.get()} | " +
                        "${metrics.maxMainPingMs.get()} | ${metrics.samples.get()} | $pageCount | ${output.length()} | " +
                        "$freeBefore/$freeAfter | $orderHash |\n",
                )
                assertTrue("PSS/heap/main-loop sampler must collect data during export", metrics.samples.get() > 0)
                assertTrue("The actual export must produce at least one PSS sample", metrics.maxPssKb.get() > 0)
                assertTrue("The actual export must produce at least one heap sample", metrics.maxHeapBytes.get() > 0)

                assertTrue("Verified output must be removed after measurement", output.delete())
                File(context.cacheDir, "fotolapor-exports/$reportId").deleteRecursively()
                jobStore.loadPointer(reportId)?.let { saved ->
                    File(context.filesDir, "product-pdf-jobs/snapshots/${saved.jobId}.json").delete()
                    File(context.filesDir, "product-pdf-jobs/latest/$reportId.json").delete()
                }
                pointers.remove(pointer)
            }
            resultFile.appendText("\nAll four export sizes completed, PDFs opened page-by-page, layout order matched saved order, and fixture digests were unchanged.\n")
        } catch (failure: Throwable) {
            resultFile.appendText("\nFAILURE: ${failure.javaClass.name}: ${failure.message}\n")
            throw failure
        } finally {
            File(context.cacheDir, "story19-stress-fixtures").deleteRecursively()
        }
    }

    private data class Fixture(
        val name: String,
        val file: File,
        val width: Int,
        val height: Int,
        val sha256: String,
        val relativePath: String = "",
    )

    private data class MemorySnapshot(
        val maxPssKb: AtomicInteger = AtomicInteger(),
        val maxHeapBytes: AtomicLong = AtomicLong(),
        val maxMainPingMs: AtomicLong = AtomicLong(),
        val samples: AtomicInteger = AtomicInteger(),
    )

    private class ExportMonitor(private val context: Context) {
        private val metrics = MemorySnapshot()
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        private var sampler: Job? = null

        fun start() {
            val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
            sampler = scope.launch {
                while (true) {
                    val pid = activityManager.runningAppProcesses
                        ?.firstOrNull { it.processName == context.packageName }
                        ?.pid ?: Process.myPid()
                    val pss = runCatching {
                        activityManager.getProcessMemoryInfo(intArrayOf(pid)).firstOrNull()?.totalPss ?: 0
                    }.getOrDefault(0)
                    metrics.maxPssKb.updateAndGet { max(it, pss) }
                    val runtime = Runtime.getRuntime()
                    val usedHeap = runtime.totalMemory() - runtime.freeMemory()
                    metrics.maxHeapBytes.updateAndGet { max(it, usedHeap) }
                    val pingStarted = SystemClock.elapsedRealtime()
                    InstrumentationRegistry.getInstrumentation().runOnMainSync { }
                    val pingMs = SystemClock.elapsedRealtime() - pingStarted
                    metrics.maxMainPingMs.updateAndGet { max(it, pingMs) }
                    metrics.samples.incrementAndGet()
                    delay(250)
                }
            }
        }

        suspend fun stop() {
            sampler?.cancelAndJoin()
            scope.coroutineContext[Job]?.cancelAndJoin()
        }

        fun snapshot(): MemorySnapshot = metrics
    }

    private fun sha256(file: File): String = MessageDigest.getInstance("SHA-256").digest(file.readBytes())
        .joinToString("") { "%02x".format(it) }

    private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256").digest(bytes)
        .joinToString("") { "%02x".format(it) }
}
