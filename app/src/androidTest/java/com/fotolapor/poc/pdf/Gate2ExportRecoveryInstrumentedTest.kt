package com.fotolapor.poc.pdf

import android.graphics.BitmapFactory
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import com.fotolapor.poc.MainActivity
import com.fotolapor.poc.PhotoFixture
import com.fotolapor.poc.docx.DocxImporter
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.layout.LayoutPhoto
import com.fotolapor.poc.layout.LayoutPlanner
import com.fotolapor.poc.watermark.PhotoWatermarkConfig
import com.fotolapor.poc.watermark.PhotoWatermarkMetadata
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.Rule
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class Gate2ExportRecoveryInstrumentedTest {
    @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()
    @Test fun interruptedExportReopensAsFailedAndRetriesTheSameReportSnapshot() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val runId = UUID.randomUUID().toString()
        val root = File(context.filesDir, "gate2-p02")
        val inputs = File(root, "inputs/$runId").apply { check(mkdirs()) }
        val template = File(inputs, "template.docx").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }
        val photo = File(inputs, "P01.jpg").apply { writeBytes(byteArrayOf(9, 8, 7, 6, 5)) }
        val snapshot = Gate2ExportSnapshot(
            reportId = "report-$runId",
            reportRevision = 7L,
            templateSha256 = sha256(template),
            scalarValues = mapOf("PETUGAS" to "QA fixture", "JUDUL" to "Recovery POC"),
            reportWatermarkConfig = PhotoWatermarkConfig(includeTime = true, includeLocation = true),
            photos = listOf(
                Gate2ExportPhotoSnapshot(
                    id = "P01",
                    order = 0,
                    category = "LIST",
                    widthPixels = 240,
                    heightPixels = 400,
                    caption = "P01 fixture",
                    sourceRelativePath = "inputs/$runId/P01.jpg",
                    sourceSha256 = sha256(photo),
                    captureTimeEpochMillis = 1_798_000_000_000L,
                    watermarkMetadata = PhotoWatermarkMetadata(
                        time = "09:15", location = "Synthetic location", staff = "QA fixture"
                    )
                )
            )
        )
        val jobId = runId
        val store = Gate2ExportJobStore(root)
        try {
            val queued = store.createJob(jobId, snapshot, template)
            assertEquals(Gate2ExportJobStatus.QUEUED, queued.status)
            assertEquals(snapshot.reportRevision, queued.reportRevision)
            assertEquals(snapshot, store.loadSnapshot(jobId))
            val stableSnapshotHash = queued.snapshotSha256

            val rendering = store.beginRendering(jobId, totalPages = 2)
            assertEquals(Gate2ExportJobStatus.RENDERING, rendering.status)
            assertEquals(1, rendering.attemptCount)
            assertEquals(2, rendering.totalUnits)

            val jobDirectory = File(File(root, "exports"), jobId)
            val interruptedTemporary = File(jobDirectory, "fotolapor-interrupted.pdf.tmp")
                .apply { writeText("partial PDF bytes") }
            val unverifiedFinal = File(jobDirectory, "output.pdf").apply { writeText("partial PDF bytes") }
            val reopenedStore = Gate2ExportJobStore(root)
            val recovered = reopenedStore.recoverInterrupted(jobId)

            assertEquals(Gate2ExportJobStatus.FAILED, recovered.status)
            assertEquals("PROCESS_INTERRUPTED", recovered.errorCode)
            assertEquals(1, recovered.attemptCount)
            assertFalse("An interrupted temporary PDF must be removed", interruptedTemporary.exists())
            assertFalse("Unverified bytes must not remain under the successful output name", unverifiedFinal.exists())
            assertFalse(reopenedStore.outputFile(jobId).exists())
            assertEquals(stableSnapshotHash, recovered.snapshotSha256)
            assertEquals(snapshot, reopenedStore.loadSnapshot(jobId))

            val retry = reopenedStore.retry(jobId)
            assertEquals(Gate2ExportJobStatus.RENDERING, retry.status)
            assertEquals(2, retry.attemptCount)
            assertEquals(stableSnapshotHash, retry.snapshotSha256)
            assertEquals(snapshot.reportRevision, retry.reportRevision)
            assertEquals(snapshot, reopenedStore.loadSnapshot(jobId))
        } finally {
            File(File(root, "exports"), jobId).deleteRecursively()
            inputs.deleteRecursively()
        }
    }

    @Test fun holdsRealPdfRenderUntilHostKillsProcess() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val runId = requireNotNull(InstrumentationRegistry.getArguments().getString("p02RunId"))
        val root = File(context.filesDir, "gate2-p02")
        val fixture = prepareRun(root, runId, instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx"))
        val store = Gate2ExportJobStore(root)
        val job = store.createJob(runId, fixture.snapshot, fixture.templateFile)
        val template = DocxImporter().import(store.templateFile(runId).readBytes())
        val photos = fixture.snapshot.photos.sortedBy { it.order }.map { it.toLayoutPhoto() }
        val plan = LayoutPlanner.create(
            template, photos, fixture.snapshot.scalarValues, fixture.snapshot.reportWatermarkConfig
        )
        val orderedIds = plan.pages.flatMap { page ->
            page.elements.filterIsInstance<LayoutElement.Photo>().map { it.photo.id }
        }
        assertEquals(fixture.snapshot.photos.map { it.id }, orderedIds)
        store.beginRendering(runId, plan.pages.size)

        val enteredPhotoRenderer = CountDownLatch(1)
        val worker = Executors.newSingleThreadExecutor()
        val future = worker.submit<PdfExportResult> {
            PdfExportEngine.export(context, plan, store.outputPartFile(runId)) { photo ->
                val snapshotPhoto = fixture.snapshot.photos.single { it.id == photo.id }
                val source = File(root, snapshotPhoto.sourceRelativePath)
                val bitmap = BitmapFactory.decodeFile(source.absolutePath)
                    ?: throw IllegalStateException("Synthetic source photo could not be decoded")
                if (photo.id == "P01") {
                    Log.i(TAG, "P02_RENDERING_READY run=$runId snapshot=${job.snapshotSha256}")
                    enteredPhotoRenderer.countDown()
                    CountDownLatch(1).await()
                }
                bitmap
            }
        }
        assertTrue("PDF rendering did not reach the host-controlled kill point",
            enteredPhotoRenderer.await(90, TimeUnit.SECONDS))
        future.get()
    }

    @Test fun recoversAfterProcessDeathAndRetriesFromTheSameSnapshot() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val runId = requireNotNull(InstrumentationRegistry.getArguments().getString("p02RunId"))
        val root = File(context.filesDir, "gate2-p02")
        val store = Gate2ExportJobStore(root)
        val jobDirectory = File(File(root, "exports"), runId)
        val interruptedStatus = "Status ekspor terakhir: gagal (PROCESS_INTERRUPTED)"
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithText(interruptedStatus).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText(interruptedStatus).assertIsDisplayed()
        val statusEvidence = File(checkNotNull(context.getExternalFilesDir(null)), "gate2-p02/$runId")
            .apply { check(mkdirs() || isDirectory) }
        val statusScreenshot = File(statusEvidence, "recovered-status.png")
        val statusBitmap = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        try {
            statusScreenshot.outputStream().use { output ->
                assertTrue("Recovered export state screenshot must be encoded",
                    statusBitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
            }
        } finally {
            statusBitmap.recycle()
        }

        val before = store.loadJob(runId)
        assertEquals(Gate2ExportJobStatus.FAILED, before.status)
        assertEquals("PROCESS_INTERRUPTED", before.errorCode)
        assertEquals(1, before.attemptCount)
        val remainingTemporaries = jobDirectory.listFiles().orEmpty().filter {
            it.name.startsWith("fotolapor-") && it.name.endsWith(".pdf.tmp")
        }
        assertTrue("Recovery must remove renderer temporaries", remainingTemporaries.isEmpty())
        val snapshotBefore = store.loadSnapshot(runId)
        val recovered = store.recoverInterrupted(runId)
        assertEquals(Gate2ExportJobStatus.FAILED, recovered.status)
        assertFalse(store.outputFile(runId).exists())
        assertFalse(store.outputPartFile(runId).exists())
        assertEquals(before.snapshotSha256, recovered.snapshotSha256)
        assertEquals(snapshotBefore, store.loadSnapshot(runId))

        val retry = store.retry(runId)
        assertEquals(Gate2ExportJobStatus.RENDERING, retry.status)
        assertEquals(2, retry.attemptCount)
        assertEquals(before.reportRevision, retry.reportRevision)
        assertEquals(before.snapshotSha256, retry.snapshotSha256)
        val snapshot = store.loadSnapshot(runId)
        assertEquals(snapshotBefore, snapshot)

        val template = DocxImporter().import(store.templateFile(runId).readBytes())
        val photos = snapshot.photos.sortedBy { it.order }.map { it.toLayoutPhoto() }
        val plan = LayoutPlanner.create(template, photos, snapshot.scalarValues, snapshot.reportWatermarkConfig)
        val originalHashes = snapshot.photos.associate { it.id to it.sourceSha256 }
        val startedAt = SystemClock.elapsedRealtime()
        val worker = Executors.newSingleThreadExecutor()
        val result = try {
            worker.submit<PdfExportResult> {
                check(Looper.myLooper() != Looper.getMainLooper())
                PdfExportEngine.export(context, plan, store.outputPartFile(runId)) { photo ->
                    val source = snapshot.photos.single { it.id == photo.id }
                    BitmapFactory.decodeFile(File(root, source.sourceRelativePath).absolutePath)
                        ?: throw IllegalStateException("Retry photo source could not be decoded")
                }
            }.get(5, TimeUnit.MINUTES)
        } finally {
            worker.shutdownNow()
        }
        val durationMs = SystemClock.elapsedRealtime() - startedAt
        val succeeded = store.markVerifiedSuccess(runId, result)
        assertEquals(Gate2ExportJobStatus.SUCCEEDED, succeeded.status)
        assertEquals(2, succeeded.attemptCount)
        assertEquals(plan.pages.size, succeeded.pageCount)
        assertEquals(result.byteCount, succeeded.outputBytes)
        val output = store.outputFile(runId)
        assertTrue(output.isFile && output.length() > 0L)
        ParcelFileDescriptor.open(output, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                assertEquals(plan.pages.size, renderer.pageCount)
                (0 until renderer.pageCount).forEach { index -> renderer.openPage(index).use { } }
            }
        }
        snapshot.photos.forEach { photo ->
            assertEquals(originalHashes.getValue(photo.id), sha256(File(root, photo.sourceRelativePath)))
        }
        assertEquals(before.snapshotSha256, store.loadJob(runId).snapshotSha256)
        assertEquals(snapshotBefore, store.loadSnapshot(runId))

        val evidence = File(checkNotNull(context.getExternalFilesDir(null)), "gate2-p02/$runId")
            .apply { check(mkdirs() || isDirectory) }
        output.copyTo(File(evidence, "retry-output.pdf"), overwrite = true)
        File(jobDirectory, "snapshot.json").copyTo(File(evidence, "snapshot.json"), overwrite = true)
        File(jobDirectory, "job.json").copyTo(File(evidence, "job.json"), overwrite = true)
        File(evidence, "result.json").writeText(JSONObject()
            .put("runId", runId)
            .put("status", succeeded.status.name)
            .put("recoveredFrom", recovered.status.name)
            .put("attemptCount", succeeded.attemptCount)
            .put("reportId", succeeded.reportId)
            .put("reportRevision", succeeded.reportRevision)
            .put("snapshotSha256", succeeded.snapshotSha256)
            .put("photoCount", snapshot.photos.size)
            .put("photoIdsInOrder", org.json.JSONArray(snapshot.photos.sortedBy { it.order }.map { it.id }))
            .put("pageCount", succeeded.pageCount)
            .put("outputBytes", succeeded.outputBytes)
            .put("outputSha256", sha256(output))
            .put("sourceHashesUnchanged", true)
            .put("durationMs", durationMs)
            .toString(2))
    }

    private data class PreparedRun(
        val snapshot: Gate2ExportSnapshot,
        val templateFile: File
    )

    private fun prepareRun(root: File, runId: String, templateAsset: java.io.InputStream): PreparedRun {
        val inputDirectory = File(root, "inputs/$runId").apply { check(mkdirs()) }
        val photoDirectory = File(inputDirectory, "photos")
        val fixture = PhotoFixture.create(photoDirectory, count = 20)
        val photoFiles = fixture.writeJpegs()
        val templateFile = File(inputDirectory, "template.docx")
        templateAsset.use { input -> templateFile.outputStream().use(input::copyTo) }
        val photos = fixture.photos.mapIndexed { index, photo ->
            val file = photoFiles[index]
            Gate2ExportPhotoSnapshot(
                id = photo.id,
                order = index,
                category = photo.category,
                widthPixels = photo.widthPixels,
                heightPixels = photo.heightPixels,
                caption = photo.caption,
                sourceRelativePath = "inputs/$runId/photos/${file.name}",
                sourceSha256 = sha256(file),
                captureTimeEpochMillis = 1_798_000_000_000L + index * 60_000L,
                watermarkMetadata = PhotoWatermarkMetadata(
                    date = "2026-11-06",
                    time = "%02d:%02d".format(9, index * 2),
                    location = "Synthetic location",
                    staff = "QA fixture",
                    job = "Gate 2 recovery POC",
                    note = "No customer data"
                )
            )
        }
        return PreparedRun(
            snapshot = Gate2ExportSnapshot(
                reportId = "report-$runId",
                reportRevision = 7L,
                templateSha256 = sha256(templateFile),
                scalarValues = mapOf(
                    "PETUGAS" to "QA fixture",
                    "TANGGAL" to "2026-11-06",
                    "LOKASI" to "Synthetic location",
                    "JUDUL" to "Crash recovery POC",
                    "CATATAN" to "Stable snapshot retry"
                ),
                reportWatermarkConfig = PhotoWatermarkConfig(
                    includeDate = true, includeTime = true, includeLocation = true,
                    includeStaff = true, includeJob = true, includeNote = true
                ),
                photos = photos
            ),
            templateFile = templateFile
        )
    }

    private fun Gate2ExportPhotoSnapshot.toLayoutPhoto() = LayoutPhoto(
        id = id,
        category = category,
        widthPixels = widthPixels,
        heightPixels = heightPixels,
        caption = caption,
        watermarkMetadata = watermarkMetadata
    )

    private fun sha256(file: File): String = MessageDigest.getInstance("SHA-256")
        .digest(file.readBytes()).joinToString("") { "%02x".format(it) }

    private fun requireRunId(): String {
        val runId = requireNotNull(InstrumentationRegistry.getArguments().getString("p02RunId"))
        check(Regex("[0-9a-fA-F-]{36}").matches(runId))
        return runId
    }

    private companion object {
        const val TAG = "FotoLaporP02"
    }
}
