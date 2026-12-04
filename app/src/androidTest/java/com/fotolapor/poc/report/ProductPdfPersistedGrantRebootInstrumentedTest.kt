package com.fotolapor.poc.report

import android.content.Context
import android.content.ContentValues
import android.content.Intent
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.core.app.ApplicationProvider
import androidx.work.WorkManager
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ProductPdfPersistedGrantRebootInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val testContext = InstrumentationRegistry.getInstrumentation().context

    @Test fun preparePersistableDestinationAndHoldCopyForReboot() {
        assertEquals(36, Build.VERSION.SDK_INT)
        Assume.assumeTrue(
            "Run through the two-phase host reboot harness with gate2P07Phase=prepare.",
            InstrumentationRegistry.getArguments().getString("gate2P07Phase") == "prepare",
        )
        val evidenceDirectory = requireNotNull(context.getExternalFilesDir("gate2-p07"))
        assertTrue(evidenceDirectory.isDirectory || evidenceDirectory.mkdirs())
        val pendingFile = File(evidenceDirectory, "pending.json")
        assertFalse("An earlier reboot test is still pending; recover it before starting another.", pendingFile.exists())

        val token = UUID.randomUUID().toString()
        val reportId = "p07-$token"
        val jobId = token
        val source = File(context.cacheDir, "gate2-p07/$token.pdf")
        val uri = Uri.parse(
            "content://com.fotolapor.poc.test.product-pdf-reboot/document/p07-$token.pdf",
        )
        val returnedFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or
            Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
        var preserveForReboot = false
        try {
            resetProvider(uri)
            assertTrue(source.parentFile?.mkdirs() == true || source.parentFile?.isDirectory == true)
            writeFixturePdf(source)
            val sourceHash = sha256(source)
            val destinationStore = ProductPdfDestinationStore(
                File(context.filesDir, "product-pdf-destinations"),
            )
            val coordinator = ProductPdfDestinationCoordinator(context, destinationStore)
            val staged = runBlocking {
                coordinator.stageVerifiedPdf(reportId, jobId, source, pageCount = 1, byteCount = source.length())
            }
            val awaiting = runBlocking { coordinator.beginDestinationSelection(staged) }
            val authority = "com.fotolapor.poc.test.product-pdf-reboot"
            assertTrue(testContext.packageManager.resolveContentProvider(authority, 0) != null)
            testContext.grantUriPermission(context.packageName, uri, returnedFlags)
            writeJson(
                pendingFile,
                JSONObject()
                    .put("reportId", reportId)
                    .put("jobId", jobId)
                    .put("uri", uri.toString())
                    .put("sourceSha256", sourceHash)
                    .put("byteCount", source.length())
                    .put("returnedFlags", returnedFlags)
                    .put("providerFileName", "p07-$token.pdf"),
            )

            val accepted = runBlocking {
                coordinator.acceptDestination(awaiting, uri, returnedFlags)
            }
            assertEquals(ProductPdfDestinationCopyMode.DEFERRED, accepted.copyMode)
            assertEquals(ProductPdfDestinationStatus.COPYING, accepted.status)
            assertEquals(returnedFlags, accepted.returnedGrantFlags)
            assertEquals(Intent.FLAG_GRANT_WRITE_URI_PERMISSION, accepted.persistedModeFlags)
            assertTrue(
                context.contentResolver.persistedUriPermissions.any {
                    it.uri == uri && it.isWritePermission && !it.isReadPermission
                },
            )
            waitForProviderOpen(uri, timeoutMs = 45_000L)
            assertEquals(ProductPdfDestinationStatus.COPYING, destinationStore.load(reportId, jobId)?.status)
            assertEquals(sourceHash, sha256(destinationStore.verifyPrivatePdf(requireNotNull(destinationStore.load(reportId, jobId)))))
            assertEquals(sourceHash, sha256(source))
            assertFalse(providerState(uri).released)
            preserveForReboot = true
        } finally {
            if (!preserveForReboot) {
                runCatching { setProviderCopyAllowed(uri) }
                runCatching {
                    WorkManager.getInstance(context)
                        .cancelUniqueWork(ProductPdfDestinationCoordinator.uniqueWorkName(reportId, jobId))
                        .result.get()
                }
                runCatching {
                    testContext.revokeUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                    )
                }
                runCatching { testContext.contentResolver.delete(uri, null, null) }
                File(context.filesDir, "product-pdf-destinations/records/$reportId-$jobId.json").delete()
                File(context.filesDir, "product-pdf-destinations/pdfs/$reportId").deleteRecursively()
                File(context.cacheDir, "gate2-p07/$token.pdf").delete()
                File(context.cacheDir, "gate2-p07/$token.pdf").parentFile?.delete()
                pendingFile.delete()
            }
        }
    }

    @Test fun rebootedPersistableGrantCopiesAndReleasesTerminalState() {
        assertEquals(36, Build.VERSION.SDK_INT)
        Assume.assumeTrue(
            "Run through the two-phase host reboot harness with gate2P07Phase=resume.",
            InstrumentationRegistry.getArguments().getString("gate2P07Phase") == "resume",
        )
        val evidenceDirectory = requireNotNull(context.getExternalFilesDir("gate2-p07"))
        val pendingFile = File(evidenceDirectory, "pending.json")
        assertTrue("Prepare the persisted grant before reboot.", pendingFile.isFile)
        val pending = JSONObject(pendingFile.readText())
        val reportId = pending.getString("reportId")
        val jobId = pending.getString("jobId")
        val uri = Uri.parse(pending.getString("uri"))
        val expectedHash = pending.getString("sourceSha256")
        val expectedBytes = pending.getLong("byteCount")
        val destinationStore = ProductPdfDestinationStore(
            File(context.filesDir, "product-pdf-destinations"),
        )
        val beforeRelease = requireNotNull(destinationStore.load(reportId, jobId))
        assertEquals(ProductPdfDestinationStatus.COPYING, beforeRelease.status)
        assertEquals(Intent.FLAG_GRANT_WRITE_URI_PERMISSION, beforeRelease.persistedModeFlags)
        assertTrue(
            "Android must still have the persisted write URI grant after reboot, before copy completion.",
            context.contentResolver.persistedUriPermissions.any {
                it.uri == uri && it.isWritePermission
            },
        )

        val providerBeforeRelease = providerState(uri)
        assertTrue("Worker did not enter the destination provider before reboot.", providerBeforeRelease.entered)
        assertFalse("The test provider must still be holding the destination write.", providerBeforeRelease.released)
        setProviderCopyAllowed(uri)
        val deadline = SystemClock.elapsedRealtime() + 120_000L
        var completed: ProductPdfDestinationRecord? = null
        while (SystemClock.elapsedRealtime() < deadline) {
            val current = destinationStore.load(reportId, jobId)
            if (current?.status == ProductPdfDestinationStatus.SUCCEEDED && current.persistedGrantReleased) {
                completed = current
                break
            }
            if (current?.status == ProductPdfDestinationStatus.DESTINATION_PERMISSION_REQUIRED) {
                throw AssertionError("Persisted destination grant did not survive reboot: ${current.errorCode}")
            }
            Thread.sleep(100L)
        }
        val succeeded = requireNotNull(completed) { "WorkManager did not finish the post-reboot destination copy." }
        assertEquals(null, succeeded.destinationUri)
        assertTrue(destinationStore.verifyPrivatePdf(succeeded).isFile)
        assertEquals(expectedHash, sha256(destinationStore.verifyPrivatePdf(succeeded)))
        assertFalse(
            context.contentResolver.persistedUriPermissions.any {
                it.uri == uri && (it.isReadPermission || it.isWritePermission)
            },
        )

        val providerAfterCopy = providerState(uri)
        assertTrue("Provider was not reopened by the WorkManager retry after reboot.", providerAfterCopy.openCount >= 2)
        val providerOutput = File(evidenceDirectory, "reboot-copied.pdf")
        val providerInput = requireNotNull(testContext.contentResolver.openInputStream(uri))
        providerInput.use { input ->
            FileOutputStream(providerOutput).use { output -> input.copyTo(output) }
        }
        assertEquals(expectedBytes, providerOutput.length())
        assertEquals(expectedHash, sha256(providerOutput))
        ParcelFileDescriptor.open(providerOutput, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer -> assertEquals(1, renderer.pageCount) }
        }
        File(evidenceDirectory, "reboot-results.md").writeText(
            """# PDF-P07 persisted SAF grant reboot recovery — API36

- URI flags returned: ${pending.getInt("returnedFlags")} (read/write/persistable); persisted modes before reboot: WRITE only.
- WorkManager copy entered the test provider before reboot and resumed after reboot; provider opens: ${providerAfterCopy.openCount}.
- Terminal status: ${succeeded.status}; persisted grant released: ${succeeded.persistedGrantReleased}; destination URI cleared: ${succeeded.destinationUri == null}.
- Private PDF and provider copy SHA-256: `$expectedHash`; byte count: $expectedBytes; PDF renderer page count: 1.
- No persisted read/write URI permission remains after terminal copy; output copy: `reboot-copied.pdf`.
""".trimIndent(),
        )

        runBlocking {
            WorkManager.getInstance(context)
                .cancelUniqueWork(ProductPdfDestinationCoordinator.uniqueWorkName(reportId, jobId))
                .result.get()
        }
        runCatching {
            testContext.revokeUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        File(context.filesDir, "product-pdf-destinations/records/$reportId-$jobId.json").delete()
        File(context.filesDir, "product-pdf-destinations/pdfs/$reportId").deleteRecursively()
        File(context.cacheDir, "gate2-p07/$jobId.pdf").delete()
        testContext.contentResolver.delete(uri, null, null)
        pendingFile.delete()
    }

    private fun writeFixturePdf(destination: File) {
        val document = PdfDocument()
        try {
            val page = document.startPage(PdfDocument.PageInfo.Builder(300, 300, 1).create())
            page.canvas.drawText("FotoLapor PDF-P07 reboot fixture", 16f, 36f, Paint())
            document.finishPage(page)
            FileOutputStream(destination).use(document::writeTo)
        } finally {
            document.close()
        }
    }

    private data class ProviderState(
        val openCount: Int,
        val entered: Boolean,
        val released: Boolean,
    )

    private fun providerState(uri: Uri): ProviderState {
        val cursor = requireNotNull(testContext.contentResolver.query(uri, null, null, null, null))
        return cursor.use {
            assertTrue("Test provider returned no state row.", it.moveToFirst())
            ProviderState(
                openCount = it.getInt(0),
                entered = it.getInt(1) != 0,
                released = it.getInt(2) != 0,
            )
        }
    }

    private fun resetProvider(uri: Uri) {
        val values = ContentValues().apply { put("reset", true) }
        assertEquals(1, testContext.contentResolver.update(uri, values, null, null))
    }

    private fun setProviderCopyAllowed(uri: Uri) {
        val values = ContentValues().apply { put("allowCopy", true) }
        assertEquals(1, testContext.contentResolver.update(uri, values, null, null))
    }

    private fun waitForProviderOpen(uri: Uri, timeoutMs: Long) {
        val deadline = SystemClock.elapsedRealtime() + timeoutMs
        var state = providerState(uri)
        while (!state.entered && SystemClock.elapsedRealtime() < deadline) {
            Thread.sleep(50L)
            state = providerState(uri)
        }
        assertTrue("Provider did not reach the held destination write: $state", state.entered)
    }

    private fun writeJson(file: File, json: JSONObject) {
        FileOutputStream(file).use { output ->
            output.write(json.toString().toByteArray(Charsets.UTF_8))
            output.fd.sync()
        }
    }


    private fun sha256(file: File): String = MessageDigest.getInstance("SHA-256")
        .digest(file.readBytes()).joinToString("") { "%02x".format(it) }
}
