package com.fotolapor.poc.report

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Ignore
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * POC-B: runs the bundled pdfme generator inside an Android WebView (offline, file:// assets)
 * to measure whether the JS engine can produce the same 3-photo report as the native renderer.
 */
@RunWith(AndroidJUnit4::class)
class PdfmeWebViewPocTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Ignore("POC-B harness: requires pdfme bundle/font pushed to files/pdfme-web; see engine-decision doc")
    @Test
    fun pdfmeWebViewProducesThreePhotoPdfOffline() {
        val dir = File(requireNotNull(context.getExternalFilesDir(null)), "pdfme-web")
        val index = File(dir, "index.html")
        assertTrue("WebView POC assets are missing: ${index.absolutePath}", index.isFile)

        val latch = CountDownLatch(1)
        val payload = AtomicReference<JSONObject>()
        var webView: WebView? = null
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        instrumentation.runOnMainSync {
            WebView.setWebContentsDebuggingEnabled(true)
            val web = WebView(context)
            web.settings.javaScriptEnabled = true
            web.settings.allowFileAccess = true
            web.settings.allowFileAccessFromFileURLs = true
            web.settings.allowUniversalAccessFromFileURLs = true
            web.addJavascriptInterface(
                object {
                    @JavascriptInterface
                    fun onDone(json: String) {
                        payload.set(JSONObject(json))
                        latch.countDown()
                    }
                },
                "AndroidPoc",
            )
            web.loadUrl("file://${index.absolutePath}")
            webView = web
        }

        assertTrue("pdfme WebView did not finish within 180s", latch.await(180, TimeUnit.SECONDS))
        val result = payload.get()
        val error = result.optString("error")
        assertTrue("pdfme WebView failed: $error", error.isNullOrEmpty())
        val bytes = result.getInt("bytes")
        val milliseconds = result.getInt("ms")
        val pdfBytes = Base64.decode(result.getString("base64"), Base64.DEFAULT)
        assertEquals("reported byte count must match decoded payload", bytes, pdfBytes.size)

        val outDir = File(dir, "out").apply { mkdirs() }
        val pdf = File(outDir, "pdfme-webview.pdf")
        pdf.writeBytes(pdfBytes)
        ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                renderer.openPage(0).use { page ->
                    val bitmap = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    File(outDir, "page-1.png").outputStream().use {
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                    }
                    bitmap.recycle()
                }
                File(outDir, "pdfme-webview-info.txt").writeText(
                    "pages=${renderer.pageCount}\nbytes=$bytes\nmilliseconds=$milliseconds\nruntime=Android WebView",
                )
            }
        }
        instrumentation.runOnMainSync { webView?.destroy() }
    }
}
