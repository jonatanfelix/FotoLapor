package com.fotolapor.poc.report

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.layout.LayoutRect
import com.fotolapor.poc.report.data.ReportPhotoWatermarkSettings
import com.fotolapor.poc.watermark.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Geometry and contrast controls use the production renderer, with the proof tab off so
 * its highly visible code cannot hide an empty or unreadable metadata layer. */
@RunWith(AndroidJUnit4::class)
class WatermarkPolishInstrumentedTest {
    private val frames = listOf(600 to 900, 900 to 600)

    private fun capture(design: StampDesign, context: CameraStampContext = CameraStampContext(),
                        withDate: Boolean = true, withTime: Boolean = true): CameraStamp {
        val config = builtInWatermarkPreset(design, showEvidenceStamp = false).config
            .copy(includeDate = withDate, includeTime = withTime)
        val result = cameraStampAt(stampExampleTime(), ReportPhotoWatermarkSettings(config, false, false, false),
            location = null, fineLocationGranted = false, context = context)
        assertEquals(design.name, 2, result.config.style.catalogRevision)
        assertNull(result.config.style.evidenceCode)
        return result
    }

    private fun pixels(mark: CameraStamp, w: Int, h: Int, ground: Int): IntArray {
        val surface = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        try {
            surface.eraseColor(ground)
            PhotoWatermarkRenderer.draw(Canvas(surface), LayoutRect(0f, 0f, w.toFloat(), h.toFloat()),
                mark.lines, mark.config.style)
            return IntArray(w * h).also { surface.getPixels(it, 0, w, 0, 0, w, h) }
        } finally { surface.recycle() }
    }

    @Test fun stockMarksHaveVisibleInkOnLightAndDarkWithoutLogoOrProof() {
        assertEquals(16, builtInWatermarkDesigns.size)
        for (design in builtInWatermarkDesigns) {
            val mark = capture(design)
            assertNull(mark.config.style.logoPngBase64)
            assertTrue(mark.lines.isNotEmpty())
            for ((w, h) in frames) for (ground in listOf(Color.BLACK, Color.WHITE)) {
                val raster = pixels(mark, w, h, ground)
                val detail = "$design $w x $h ground=$ground"
                var changed = 0
                var dark = 1f
                var light = 0f
                for (i in raster.indices) {
                    val color = raster[i]
                    if (color == ground) continue
                    changed++
                    val luminance = Color.luminance(color)
                    dark = minOf(dark, luminance)
                    light = maxOf(light, luminance)
                }
                assertTrue("$detail fraction=$changed", changed in 100..(w * h / 5))
                // A white letter on a white wall is distinguished by its dark outline.
                // This checks the rendered luminance range, not every antialiased pixel.
                if (design == StampDesign.MINIMAL) {
                    dark = minOf(dark, Color.luminance(ground))
                    light = maxOf(light, Color.luminance(ground))
                }
                val contrast = (light + .05f) / (dark + .05f)
                assertTrue("$detail range=$contrast", contrast >= 4.5f)
            }
        }
    }

    @Test fun splitUsesRealPanesOrOneEdgeAndKeepsTheCentreClear() {
        val sample = sampleStampContext()
        val profiles = listOf(
            CameraStampContext(), CameraStampContext(company = "CV Utama"),
            CameraStampContext(logoPngBase64 = sample.logoPngBase64),
            CameraStampContext(company = "CV Utama", logoPngBase64 = sample.logoPngBase64),
            CameraStampContext(location = "Ruang A"),
        )
        for ((w, h) in frames) {
            val checks = profiles.map { capture(StampDesign.SPLIT, it) }
            for ((index, stamp) in checks.withIndex()) {
                val raster = pixels(stamp, w, h, Color.TRANSPARENT)
                val columns = BooleanArray(w)
                for (i in raster.indices) if (Color.alpha(raster[i]) > 0) columns[i % w] = true
                val id = "case $index on $w x $h"
                assertTrue("$id: missing left pane", columns.indexOfFirst { it } in 1 until w / 10)
                assertTrue("$id: missing right pane", columns.indexOfLast { it } in (9 * w / 10) until w - 1)
                assertTrue("$id: unexpected solid band", columns.count { !it } > w / 8)
            }
            val datedName = capture(StampDesign.SPLIT, CameraStampContext(company = "2026-12-12"), withDate = false)
            val named = pixels(datedName, w, h, Color.TRANSPARENT)
            assertTrue("Date-shaped company must not swallow time",
                named.indices.any { it % w > w * .90 && Color.alpha(named[it]) != 0 })
            val single = capture(StampDesign.SPLIT, withDate = false)
            val singlePixels = pixels(single, w, h, Color.TRANSPARENT)
            assertTrue("single time must stay on the right", singlePixels.indices.first { Color.alpha(singlePixels[it]) != 0 } % w > w / 2)
            val none = capture(StampDesign.SPLIT, withDate = false, withTime = false)
            assertTrue("No phantom content", pixels(none, w, h, Color.TRANSPARENT).all { it == Color.TRANSPARENT })
        }
    }
}

/** Exact device-dependent regression fixture. These are verified SHA values of archived
 * Refinement II day_wide JPEGs, not hashes generated by this build. Opt in only on the
 * reference API 36 emulator: Android font rasterizers and JPEG encoders differ by OS. */
@RunWith(AndroidJUnit4::class)
class ArchivedWatermarkApi36ReferenceTest {
    @Test fun sameDeviceAllSixteenArchivedR2JpegsRemainByteIdentical() {
        val args = InstrumentationRegistry.getArguments()
        assumeTrue("Requires R2 reference AVD and -e verifyR2Goldens true",
            Build.VERSION.SDK_INT == 36 && args.getString("verifyR2Goldens") == "true")
        val test = InstrumentationRegistry.getInstrumentation()
        val fixture = JSONObject(test.context.assets.open("watermark/r2-day-wide.json")
            .bufferedReader().use { it.readText() })
        val source = test.targetContext.assets.open("watermark_scenes/day_wide.jpg").use { it.readBytes() }
        fun sha(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(Locale.ROOT, it.toInt() and 255) }
        val digest = sha(source)
        assertEquals(fixture.getString("sourceSha256"), digest)
        val cases = fixture.getJSONArray("cases")
        assertEquals(16, cases.length())
        val measured = mutableSetOf<StampDesign>()
        val mismatches = mutableListOf<String>()
        val receipt = StringBuilder("design,r2_stored_sha256,r3_replayed_sha256\n")
        for (index in 0 until cases.length()) {
            val entry = cases.getJSONObject(index)
            val config = ReportPhotoWatermarkConfigJson.decode(entry.getJSONObject("config").toString())
            assertEquals(1, config.style.catalogRevision)
            assertTrue(measured.add(config.style.design))
            assertEquals(entry.getString("design"), config.style.design.name)
            // Recreate the archived demonstration fields on the original scene. Replay
            // its *old* layout, not the promoted style a newly pressed shutter would get.
            val sample = stampExample(config, digest)
            val historic = sample.config.style.copy(catalogRevision = 1, splitCompany = false)
            val frame = checkNotNull(BitmapFactory.decodeByteArray(source, 0, source.size,
                BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                    inMutable = true
                }))
            val rendered = try {
                PhotoWatermarkRenderer.draw(Canvas(frame),
                    LayoutRect(0f, 0f, frame.width.toFloat(), frame.height.toFloat()), sample.lines, historic)
                ByteArrayOutputStream().use { out ->
                    check(frame.compress(Bitmap.CompressFormat.JPEG, 88, out))
                    sha(out.toByteArray())
                }
            } finally { frame.recycle() }
            val archived = entry.getString("storedJpegSha256")
            if (archived != rendered) mismatches += config.style.design.name
            receipt.appendLine("${config.style.design.name},$archived,$rendered")
        }
        if (args.getString("watermarkSamples") == "true") {
            val root = File(checkNotNull(test.targetContext.getExternalFilesDir(null)), "refine-watermarks")
            check(root.isDirectory || root.mkdirs())
            File(root, "r2-replay.csv").writeText(receipt.toString())
        }
        assertEquals("R2 JPEG replay differed", emptyList<String>(), mismatches)
    }
}
