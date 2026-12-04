package com.fotolapor.poc.pdf

import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.MainActivity
import com.fotolapor.poc.PhotoFixture
import com.fotolapor.poc.watermark.PhotoWatermarkConfig
import com.fotolapor.poc.watermark.PhotoWatermarkMetadata
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.security.MessageDigest
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class Gate2SafCopyInstrumentedTest {
    @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()
    @Test fun exportJobRecordsDestinationCopyStateSeparately() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val runId = UUID.randomUUID().toString()
        val root = File(context.filesDir, "gate2-p03")
        val inputDirectory = File(root, "inputs/$runId").apply { check(mkdirs()) }
        val template = File(inputDirectory, "template.docx").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val photo = File(inputDirectory, "P01.jpg").apply { writeBytes(byteArrayOf(4, 5, 6, 7)) }
        val snapshot = Gate2ExportSnapshot(
            reportId = "report-$runId",
            reportRevision = 1L,
            templateSha256 = sha256(template),
            scalarValues = mapOf("JUDUL" to "P03 fixture"),
            reportWatermarkConfig = PhotoWatermarkConfig(),
            photos = listOf(
                Gate2ExportPhotoSnapshot(
                    id = "P01",
                    category = "GENERAL",
                    order = 0,
                    widthPixels = 10,
                    heightPixels = 10,
                    caption = "Synthetic fixture",
                    sourceRelativePath = "inputs/$runId/P01.jpg",
                    sourceSha256 = sha256(photo),
                    captureTimeEpochMillis = 1_798_000_000_000L,
                    watermarkMetadata = PhotoWatermarkMetadata()
                )
            )
        )
        try {
            val store = Gate2ExportJobStore(root)
            store.createJob(runId, snapshot, template)
            val journal = JSONObject(File(File(root, "exports/$runId"), "job.json").readText())
            assertEquals("NOT_REQUESTED", journal.optString("destinationCopyStatus"))
        } finally {
            File(File(root, "exports"), runId).deleteRecursively()
            inputDirectory.deleteRecursively()
        }
    }

    @Test fun legacyP02JournalDefaultsDestinationCopyStateWithoutChangingItsStatus() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val runId = UUID.randomUUID().toString()
        val root = File(context.filesDir, "gate2-p03")
        val inputDirectory = File(root, "inputs/$runId").apply { check(mkdirs()) }
        val template = File(inputDirectory, "template.docx").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val photo = File(inputDirectory, "P01.jpg").apply { writeBytes(byteArrayOf(4, 5, 6, 7)) }
        val snapshot = Gate2ExportSnapshot(
            reportId = "report-$runId",
            reportRevision = 1L,
            templateSha256 = sha256(template),
            scalarValues = mapOf("JUDUL" to "legacy P02"),
            reportWatermarkConfig = PhotoWatermarkConfig(),
            photos = listOf(
                Gate2ExportPhotoSnapshot(
                    id = "P01",
                    category = "GENERAL",
                    order = 0,
                    widthPixels = 10,
                    heightPixels = 10,
                    caption = "Synthetic fixture",
                    sourceRelativePath = "inputs/$runId/P01.jpg",
                    sourceSha256 = sha256(photo),
                    captureTimeEpochMillis = 1_798_000_000_000L,
                    watermarkMetadata = PhotoWatermarkMetadata()
                )
            )
        )
        try {
            val store = Gate2ExportJobStore(root)
            val original = store.createJob(runId, snapshot, template)
            val journalFile = File(File(root, "exports/$runId"), "job.json")
            val legacyJson = JSONObject(journalFile.readText())
            legacyJson.remove("destinationCopyStatus")
            legacyJson.remove("destinationCopyErrorCode")
            journalFile.writeText(legacyJson.toString())
            val reopened = Gate2ExportJobStore(root).loadJob(runId)

            assertEquals(original.status, reopened.status)
            assertEquals(Gate2DestinationCopyStatus.NOT_REQUESTED, reopened.destinationCopyStatus)
            assertTrue(reopened.destinationCopyErrorCode == null)
        } finally {
            File(File(root, "exports"), runId).deleteRecursively()
            inputDirectory.deleteRecursively()
        }
    }

    @Test fun destinationStreamFailureRetainsVerifiedPdfSourcesAndShowsFailure() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val runId = UUID.randomUUID().toString()
        val root = File(context.filesDir, "gate2-p02")
        val inputDirectory = File(root, "inputs/$runId").apply { check(mkdirs()) }
        val template = File(inputDirectory, "template.docx").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val photo = PhotoFixture.create(inputDirectory, count = 1).writeJpegs().single()
        val sourceHash = sha256(photo)
        val snapshot = Gate2ExportSnapshot(
            reportId = "report-$runId",
            reportRevision = 7L,
            templateSha256 = sha256(template),
            scalarValues = mapOf("JUDUL" to "P03 stream failure"),
            reportWatermarkConfig = PhotoWatermarkConfig(),
            photos = listOf(
                Gate2ExportPhotoSnapshot(
                    id = "P01",
                    category = "GENERAL",
                    order = 0,
                    widthPixels = 240,
                    heightPixels = 400,
                    caption = "Synthetic fixture",
                    sourceRelativePath = "inputs/$runId/P01.jpg",
                    sourceSha256 = sourceHash,
                    captureTimeEpochMillis = 1_798_000_000_000L,
                    watermarkMetadata = PhotoWatermarkMetadata()
                )
            )
        )
        val evidenceDirectory = File(
            requireNotNull(context.getExternalFilesDir(null)), "gate2-p03/$runId"
        ).apply { check(mkdirs()) }
        try {
            val store = Gate2ExportJobStore(root)
            store.createJob(runId, snapshot, template)
            store.beginRendering(runId, totalPages = 1)
            val candidate = store.outputPartFile(runId)
            writeOnePagePdf(candidate)
            val rendered = store.markVerifiedSuccess(
                runId, PdfExportResult(candidate, 1, candidate.length())
            )
            assertEquals(Gate2ExportJobStatus.SUCCEEDED, rendered.status)
            val privatePdf = store.outputFile(runId)
            val privatePdfHash = sha256(privatePdf)
            val partialDestination = File(evidenceDirectory, "destination-partial.pdf")
            val destinationUri = Uri.parse("content://test.invalid/reports/$runId.pdf")
            val failed = Gate2SafPdfCopier(store) {
                FailingOutputStream(FileOutputStream(partialDestination), failAfterBytes = 32)
            }.copyTo(runId, destinationUri)

            assertEquals("PDF generation remains successful", Gate2ExportJobStatus.SUCCEEDED, failed.status)
            assertEquals(Gate2DestinationCopyStatus.FAILED, failed.destinationCopyStatus)
            assertEquals("DESTINATION_WRITE_FAILED", failed.destinationCopyErrorCode)
            assertTrue(partialDestination.length() in 1 until privatePdf.length())
            assertTrue(privatePdf.isFile)
            assertEquals(privatePdfHash, sha256(privatePdf))

            ParcelFileDescriptor.open(privatePdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer -> assertEquals(1, renderer.pageCount) }
            }
            assertEquals(snapshot, store.loadSnapshot(runId))
            assertEquals(sourceHash, sha256(photo))

            File(evidenceDirectory, "job.json").writeBytes(
                File(File(root, "exports/$runId"), "job.json").readBytes()
            )
            File(evidenceDirectory, "private-output.pdf").writeBytes(privatePdf.readBytes())
            File(evidenceDirectory, "source-photo.jpg").writeBytes(photo.readBytes())
            File(evidenceDirectory, "validation.txt").writeText(
                "pdfStatus=${failed.status}\ndestinationCopyStatus=${failed.destinationCopyStatus}" +
                    "\ndestinationCopyErrorCode=${failed.destinationCopyErrorCode}" +
                    "\nprivatePdfSha256=${sha256(privatePdf)}\nsourceSha256=${sha256(photo)}" +
                    "\npartialDestinationBytes=${partialDestination.length()}\n"
            )

            composeRule.activityRule.scenario.recreate()
            composeRule.waitForIdle()
            val screenshot = instrumentation.uiAutomation.takeScreenshot()
            File(evidenceDirectory, "visible-failure.png").outputStream().use {
                screenshot.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
            }
            screenshot.recycle()
            composeRule.onNodeWithText(
                "Status ekspor terakhir: PDF lengkap tetap aman; penyalinan ke tujuan gagal (DESTINATION_WRITE_FAILED)."
            ).assertIsDisplayed()
        } finally {
            File(File(root, "exports"), runId).deleteRecursively()
            inputDirectory.deleteRecursively()
        }
    }

    private fun writeOnePagePdf(destination: File) {
        val document = PdfDocument()
        try {
            val page = document.startPage(PdfDocument.PageInfo.Builder(612, 792, 1).create())
            page.canvas.drawText("FotoLapor P03 fixture", 40f, 60f, android.graphics.Paint())
            document.finishPage(page)
            FileOutputStream(destination).use { document.writeTo(it) }
        } finally {
            document.close()
        }
    }

    private class FailingOutputStream(
        private val delegate: OutputStream,
        private val failAfterBytes: Int
    ) : OutputStream() {
        private var written = 0

        override fun write(value: Int) {
            if (written >= failAfterBytes) throw IOException("Injected destination interruption")
            delegate.write(value)
            written += 1
        }

        override fun write(bytes: ByteArray, offset: Int, length: Int) {
            val accepted = minOf(length, failAfterBytes - written)
            if (accepted > 0) {
                delegate.write(bytes, offset, accepted)
                written += accepted
            }
            if (accepted < length || written >= failAfterBytes) {
                throw IOException("Injected destination interruption")
            }
        }

        override fun flush() = delegate.flush()
        override fun close() = delegate.close()
    }

    private fun sha256(file: File): String = MessageDigest.getInstance("SHA-256")
        .digest(file.readBytes()).joinToString("") { "%02x".format(it) }
}
