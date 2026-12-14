package com.fotolapor.poc.report

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.layout.LayoutRect
import com.fotolapor.poc.report.data.productPdfSha256
import com.fotolapor.poc.watermark.PhotoWatermarkRenderer
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigJson
import com.fotolapor.poc.watermark.StampDesign
import java.io.ByteArrayOutputStream
import java.io.File
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Device-local goldens come exclusively from a separate run against the unmodified R2 APK
 * on the same AVD. A run without that baseline is explicitly skipped, never called evidence.
 */
@RunWith(AndroidJUnit4::class)
class R3HistoricalStampReplayTest {
    @Test fun previouslyCapturedR2ConfigurationAndPixelsAreUnchanged() {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val ext = checkNotNull(app.getExternalFilesDir(null))
        val root = File(ext, "watermark-switch-r2")
        assumeTrue("Copy the real same-device R2 diagnostic output first", root.isDirectory)
        val receipts = JSONArray()
        for (profile in listOf("blank", "full")) {
            val dir = File(root, profile)
            for (step in listOf("01-direct", "03-field-split", "05-editorial-split")) {
                val path = "$profile/$step"
                val sample = JSONObject(dir.resolve("$step.json").readText())
                assertTrue(path, sample.getBoolean("baselineDiagnostic"))
                assertEquals(path, Build.VERSION.SDK_INT, sample.getInt("api"))
                assertEquals(path, "SEALED", sample.getString("state"))
                val oldJson = sample.getJSONObject("config").toString()
                assertFalse(oldJson.contains("catalogRevision"))
                assertFalse(oldJson.contains("splitCompany"))
                val restored = ReportPhotoWatermarkConfigJson.decode(oldJson)
                assertEquals(path, StampDesign.SPLIT, restored.style.design)
                assertEquals(path, 1, restored.style.catalogRevision)
                assertEquals(path, oldJson, ReportPhotoWatermarkConfigJson.encode(restored))
                val values = sample.getJSONArray("lines")
                val lines = List(values.length()) { values.getString(it) }
                val golden = dir.resolve("$step-layer.png")
                val expected = checkNotNull(BitmapFactory.decodeFile(golden.absolutePath))
                val replay = Bitmap.createBitmap(expected.width, expected.height, Bitmap.Config.ARGB_8888)
                try {
                    PhotoWatermarkRenderer.draw(Canvas(replay),
                        LayoutRect(0f, 0f, replay.width.toFloat(), replay.height.toFloat()), lines, restored.style)
                    // Use the same codec round-trip on both sides, including partially transparent edges.
                    val bytes = ByteArrayOutputStream().use { out ->
                        check(replay.compress(Bitmap.CompressFormat.PNG, 100, out))
                        out.toByteArray()
                    }
                    val decoded = checkNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size))
                    try {
                        assertTrue("Historical pixels changed: $path", expected.sameAs(decoded))
                    } finally { decoded.recycle() }
                } finally { expected.recycle(); replay.recycle() }
                assertEquals(path, sample.getString("sourceSha256"), dir.resolve("$step-source.jpg").productPdfSha256())
                assertEquals(path, sample.getString("derivativeSha256"), dir.resolve("$step-signed.jpg").productPdfSha256())
                receipts.put(JSONObject().put("fixture", path).put("revision", restored.style.catalogRevision)
                    .put("source", sample.getString("sourceSha256"))
                    .put("saved", sample.getString("derivativeSha256"))
                    .put("layer", golden.productPdfSha256()).put("pixelsMatch", true)
                    .put("configRoundTrip", true))
            }
        }
        assertEquals(6, receipts.length())
        if (InstrumentationRegistry.getArguments().getString("watermarkSamples") == "true") {
            val out = File(ext, "watermark-switch-r3").apply { check(isDirectory || mkdirs()) }
            out.resolve("historical.json").writeText(receipts.toString(2))
        }
    }
}
