package com.fotolapor.poc.report

import android.content.Intent
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.intent.IntentCallback
import androidx.test.runner.intent.IntentMonitorRegistry
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import java.io.Closeable
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/** Observe intents sent through the real instrumentation. Never intercept, stub or redirect them. */
internal class ProductShareAudit : Closeable {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val monitor = IntentMonitorRegistry.getInstance()
    private val recorded = CopyOnWriteArrayList<Intent>()
    private val callback = IntentCallback { intent ->
        if (intent.action == Intent.ACTION_CHOOSER) recorded.add(Intent(intent))
    }

    init { monitor.addIntentCallback(callback) }

    val choosers: List<Intent> get() = recorded.toList()

    @Suppress("DEPRECATION")
    fun copyPdf(chooser: Intent, output: File): File {
        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        val send = requireNotNull(chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT))
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("application/pdf", send.type)
        val uri = requireNotNull(send.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))
        assertEquals("content", uri.scheme)
        assertEquals(context.packageName + ".product-pdf-share", uri.authority)
        assertEquals(1, send.clipData?.itemCount)
        assertEquals(uri, send.clipData?.getItemAt(0)?.uri)
        val grants = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
            Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
        assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, send.flags and grants)
        output.parentFile?.mkdirs()
        requireNotNull(context.contentResolver.openInputStream(uri)).use { stream ->
            output.outputStream().use { stream.copyTo(it) }
        }
        output.inputStream().use { input ->
            val signature = ByteArray(5)
            assertEquals(5, input.read(signature))
            assertArrayEquals("%PDF-".toByteArray(), signature)
        }
        PdfRenderer(ParcelFileDescriptor.open(output, ParcelFileDescriptor.MODE_READ_ONLY)).use { pdf ->
            assertTrue(pdf.pageCount > 0)
            repeat(pdf.pageCount) { index -> pdf.openPage(index).close() }
        }
        return output
    }

    override fun close() { monitor.removeIntentCallback(callback) }
}
