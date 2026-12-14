package com.fotolapor.poc.report

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.layout.LayoutRect
import com.fotolapor.poc.report.data.*
import com.fotolapor.poc.watermark.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/**
 * A field-photo comparison, not a collection of hand-drawn mockups. Labels are only added
 * in the gutters of the comparison sheets. Standalone samples are untouched renderer output.
 * Pass "-e watermarkSamples true" to also write the audit package to externalFilesDir.
 */
@RunWith(AndroidJUnit4::class)
class WatermarkCatalogInstrumentedTest {
    private val app = ApplicationProvider.getApplicationContext<Context>()
    private val writeSamples = InstrumentationRegistry.getArguments().getString("watermarkSamples") == "true"
    private val output by lazy { folder(File(checkNotNull(app.getExternalFilesDir(null)), "refine-watermarks")) }
    private val designs = builtInWatermarkDesigns
    private val scenes = linkedMapOf(
        "day_wide" to "47bb96610e2927585941ac16276b5b8875a01cf1cd0ed62233fdf85c0ff25f69",
        "day_tall" to "29491f7fba26081d85b45c7c5246dc22762c3fd765daa225b08bb15530415174",
        "night_wide" to "83243e7cacc231ae2f8065ccc2d5846ff9a951f63eafab37c0d9b1887184867c",
        "night_tall" to "9b5c55d2254b23633fb851c7eaf7e3fe6eb58874caaaa9847aecea307fd749ef",
    )

    private fun folder(file: File): File = file.apply { check(isDirectory || mkdirs()) }

    private fun sha(bytes: ByteArray) = MessageDigest.getInstance("SHA-256").digest(bytes)
        .joinToString("") { "%02x".format(Locale.ROOT, it.toInt() and 255) }

    private fun asset(name: String): ByteArray =
        app.assets.open("watermark_scenes/$name.jpg").use { it.readBytes() }
            .also { assertEquals(name, scenes.getValue(name), sha(it)) }

    private fun decode(bytes: ByteArray): Bitmap = checkNotNull(BitmapFactory.decodeByteArray(
        bytes, 0, bytes.size, BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inMutable = true
        },
    ))

    private fun png(bitmap: Bitmap, file: File) {
        file.outputStream().buffered().use { check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
    }

    private fun paint(output: Bitmap, stamp: CameraStamp) {
        val bounds = LayoutRect(0f, 0f, output.width.toFloat(), output.height.toFloat())
        PhotoWatermarkRenderer.draw(Canvas(output), bounds, stamp.lines, stamp.config.style)
    }

    private fun config(design: StampDesign) = builtInWatermarkPreset(design).config
        .also { assertEquals(design, it.style.design) }

    private fun title(index: Int, design: StampDesign) = "%02d-%s".format(Locale.ROOT, index + 1, design.name)

    // Compare decoded pixels before lossy JPEG compression. The bounding box includes
    // gaps in a split composition; 'changed' counts actual touched pixels, not that box.
    private data class Footprint(
        val changed: Int,
        val left: Int, val top: Int, val right: Int, val bottom: Int,
        val maskDigest: String,
    )

    private fun footprint(original: Bitmap, rendered: Bitmap): Footprint {
        val w = original.width
        val h = original.height
        val before = IntArray(w)
        val after = IntArray(w)
        val mask = ByteArray(w)
        val digest = MessageDigest.getInstance("SHA-256")
        var changed = 0
        var left = w
        var right = -1
        var top = h
        var bottom = -1
        for (y in 0 until h) {
            original.getPixels(before, 0, w, 0, y, w, 1)
            rendered.getPixels(after, 0, w, 0, y, w, 1)
            for (x in 0 until w) {
                if (before[x] == after[x]) {
                    mask[x] = 0
                } else {
                    mask[x] = 1
                    changed++
                    left = minOf(left, x)
                    top = minOf(top, y)
                    right = maxOf(right, x)
                    bottom = y
                }
            }
            digest.update(mask)
        }
        return Footprint(changed, left, top, right, bottom,
            digest.digest().joinToString("") { "%02x".format(Locale.ROOT, it.toInt() and 255) })
    }

    // A full, uncropped frame for every design, with constant lighting within a sheet.
    private class ComparisonSheet(width: Int, height: Int, scene: String) {
        private val tileW = if (width > height) 520 else 300
        private val tileH = tileW * height / width
        private val stepX = tileW + 16
        private val stepY = tileH + 46
        val bitmap = Bitmap.createBitmap(4 * stepX + 16, 4 * stepY + 84, Bitmap.Config.ARGB_8888)
        private val canvas = Canvas(bitmap)
        private val imagePaint = Paint(Paint.FILTER_BITMAP_FLAG)
        private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(23, 53, 52)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            textSize = 26f
        }

        init {
            canvas.drawColor(Color.rgb(248, 247, 241))
            canvas.drawText("FotoLapor  /  Contoh watermark  /  $scene  /  API " + Build.VERSION.SDK_INT, 16f, 42f, label)
            label.textSize = 20f
        }

        fun add(i: Int, design: StampDesign, frame: Bitmap) {
            val x = 16f + (i % 4) * stepX
            val y = 68f + (i / 4) * stepY
            canvas.drawBitmap(frame, null, RectF(x, y, x + tileW, y + tileH), imagePaint)
            canvas.drawText("%02d   %s".format(Locale.ROOT, i + 1, design.label), x, y + tileH + 27f, label)
        }
    }

    /** Enlarged crops of the same measured PNGs for visual review. Never redraw a
     * watermark here: the full-frame sheets remain the reference for actual scale. */
    private class DetailSheet(private val scene: String) {
        val bitmap = Bitmap.createBitmap(1496, 1396, Bitmap.Config.ARGB_8888)
        private val canvas = Canvas(bitmap)
        private val filter = Paint(Paint.FILTER_BITMAP_FLAG)
        private val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(23, 53, 52)
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            textSize = 24f
        }

        fun add(index: Int, design: StampDesign, frame: Bitmap, ink: Footprint) {
            val cell = index % 8
            if (cell == 0) {
                canvas.drawColor(Color.rgb(248, 247, 241))
                canvas.drawText("FotoLapor  /  Detail potongan  /  $scene  /  API " + Build.VERSION.SDK_INT,
                    24f, 40f, label)
            }
            val x = 24f + (cell % 2) * 736f
            val y = 66f + (cell / 2) * 330f
            val border = minOf(frame.width, frame.height) / 50
            val source = Rect(maxOf(0, ink.left - border), maxOf(0, ink.top - border),
                minOf(frame.width, ink.right + border + 1), minOf(frame.height, ink.bottom + border + 1))
            val scale = minOf(712f / source.width(), 264f / source.height())
            val width = scale * source.width()
            val height = scale * source.height()
            val top = y + (264f - height) / 2
            canvas.drawBitmap(frame, source, RectF(x, top, x + width, top + height), filter)
            canvas.drawText("%02d   %s".format(Locale.ROOT, index + 1, design.label), x, y + 298f, label)
        }
    }

    @Test fun realSceneMatrixAndContactSheets() {
        assertEquals(16, designs.size)
        assertEquals(designs.size, designs.distinctBy { it.label }.size)
        val inventory = StringBuilder("api,scene,design,width,height,changed_pixels,percent,x1,y1,x2,y2,mask_sha256,source_sha256,code,png_sha256\n")
        scenes.forEach { (scene, digest) ->
            val source = asset(scene)
            val original = decode(source)
            val w = original.width
            val h = original.height
            assertEquals(scene.endsWith("_tall"), h > w)
            assertTrue(maxOf(w, h) >= 1280)
            val proofs = mutableSetOf<String>()
            val sheet = if (writeSamples) ComparisonSheet(w, h, scene) else null
            val details = if (writeSamples) DetailSheet(scene) else null
            val files = if (writeSamples) folder(File(output, scene)) else null
            try {
                designs.forEachIndexed { index, design ->
                    val tag = "$scene/$design"
                    val mark = stampExample(config(design), digest)
                    val style = mark.config.style
                    assertTrue("$tag defaults off", style.showEvidenceStamp)
                    val code = digest.take(8).uppercase(Locale.ROOT).chunked(4).joinToString("-")
                    assertEquals("$tag source code", code, style.evidenceCode)
                    assertEquals("$tag demo GPS", design == StampDesign.COORDINATES, mark.location != null)
                    assertFalse("$tag blank row", mark.lines.any { it.isBlank() })
                    val frame = checkNotNull(original.copy(Bitmap.Config.ARGB_8888, true))
                    try {
                        paint(frame, mark)
                        val ink = footprint(original, frame)
                        assertTrue("$tag empty/oversized: $ink", ink.changed in 100..(w * h * 0.35).toInt())
                        assertTrue("$tag touches a frame edge: $ink", ink.left > 0 && ink.top > 0 &&
                            ink.right < w - 1 && ink.bottom < h - 1)
                        assertTrue("$tag duplicates an existing footprint", proofs.add(ink.maskDigest))
                        if (files != null && sheet != null) {
                            val file = File(files, title(index, design) + ".png")
                            png(frame, file)
                            sheet.add(index, design, frame)
                            if (details != null) {
                                details.add(index, design, frame, ink)
                                if (index % 8 == 7) png(details.bitmap, File(output, "detail-$scene-${index / 8 + 1}.png"))
                            }
                            val percent = "%.4f".format(Locale.ROOT, 100.0 * ink.changed / (w * h))
                            inventory.appendLine(listOf(Build.VERSION.SDK_INT, scene, design.name, w, h, ink.changed,
                                percent, ink.left, ink.top, ink.right, ink.bottom, ink.maskDigest, digest, code,
                                sha(file.readBytes())).joinToString(","))
                        }
                    } finally { frame.recycle() }
                }
                assertEquals(16, proofs.size)
                if (sheet != null) png(sheet.bitmap, File(output, "contact-$scene.png"))
            } finally {
                details?.bitmap?.recycle()
                sheet?.bitmap?.recycle()
                original.recycle()
            }
        }
        if (writeSamples) {
            File(output, "matrix.csv").writeText(inventory.toString())
            val catalog = org.json.JSONArray()
            designs.forEach { design ->
                val preset = builtInWatermarkPreset(design)
                catalog.put(org.json.JSONObject()
                    .put("id", preset.id).put("name", preset.name)
                    .put("config", org.json.JSONObject(ReportPhotoWatermarkConfigJson.encode(preset.config))))
            }
            File(output, "catalog.json").writeText(catalog.toString(2))
        }
    }

    @Test fun savedChoicesEmptyFieldsLongFieldsAndOptionalCode() {
        // Dedicated preset path; never edits the tester's saved settings or profiles.
        val scratch = folder(File(app.cacheDir, "qa-catalog-" + UUID.randomUUID()))
        val sandbox = object : ContextWrapper(app) { override fun getFilesDir() = scratch }
        val store = WatermarkPresetStore(sandbox)
        val digest = scenes.getValue("night_tall")
        val another = scenes.getValue("day_tall")
        val longText = "Pengecekan unit pendingin area produksi dan gudang lantai 12 • blok C ".repeat(3)
        val context = CameraStampContext(
            company = longText, operator = "Ayu", job = longText, customer = longText,
            location = longText, stage = "Sesudah",
        )
        try {
            designs.forEach { design ->
                val base = config(design)
                val edited = base.copy(includeNote = true, customNote = longText,
                    style = base.style.copy(textScale = 125, logoRight = true))
                val preset = store.save("Contoh " + design.label, edited)
                val restored = WatermarkPresetStore(sandbox)
                    .list().single { it.id == preset.id }.config
                assertEquals(design.name, edited, restored)
                assertNull(restored.style.evidenceCode)
                val saved = stampExample(restored, digest, context)
                val blank = cameraStampAt(stampExampleTime(),
                    ReportPhotoWatermarkSettings(base, false, false, false), null, false,
                    context = CameraStampContext())
                assertFalse(design.name, blank.lines.any { it.isBlank() || it.contains("null") || it.endsWith(":") })
                assertNull(blank.location)
                assertNull(blank.config.style.logoPngBase64)
                val empty = blank.copy(config = blank.config.copy(style = blank.config.style.withSourceStamp(digest)))
                val disabled = stampExample(edited.copy(style = edited.style.copy(showEvidenceStamp = false)),
                    digest, context)
                assertNull(disabled.config.style.evidenceCode)
                val other = stampExample(restored, another, context)
                assertNotEquals(saved.config.style.evidenceCode, other.config.style.evidenceCode)
                val before = Bitmap.createBitmap(480, 720, Bitmap.Config.ARGB_8888)
                val after = Bitmap.createBitmap(480, 720, Bitmap.Config.ARGB_8888)
                try {
                    // Flat surfaces are used only for negative controls, never as the sample catalog.
                    for (color in listOf(Color.WHITE, Color.BLACK)) {
                        before.eraseColor(color)
                        after.eraseColor(color)
                        paint(after, empty)
                        assertFalse("$design missing fallback", after.sameAs(before))
                        after.eraseColor(color)
                        paint(after, saved)
                        val ink = footprint(before, after)
                        assertTrue("$design long text: $ink", ink.changed > 0 && ink.left > 0 && ink.top > 0 &&
                            ink.right < before.width - 1 && ink.bottom < before.height - 1)
                        paint(before, disabled)
                        assertFalse("$design code-off output identical", after.sameAs(before))
                        before.eraseColor(color)
                        paint(before, other)
                        assertFalse("$design different source invisible", after.sameAs(before))
                    }
                } finally {
                    before.recycle()
                    after.recycle()
                }
            }
        } finally { scratch.deleteRecursively() }
    }

    @Test fun gallerySampleMatchesEverySealedDerivativeAndTheOriginalSurvives() = runBlocking {
        // Exercise the real repository in an isolated database. Fixture JPEGs replace camera
        // hardware only. A seventeenth run switches the visual code off but retains sealing.
        val id = UUID.randomUUID()
        val scratch = folder(File(app.cacheDir, "qa-wm-seal-$id"))
        val dbName = "qa-wm-seal-$id.db"
        val database = ReportDatabase.open(app, dbName)
        val repository = PhotoRepository(database, scratch, hasFineLocationPermission = { true })
        val source = asset("day_wide")
        val sourceSha = sha(source)
        val files = if (writeSamples) folder(File(output, "capture-day_wide")) else null
        val inventory = StringBuilder("api,design,stamp_on,source_sha256,code,preview_jpeg_sha256,stored_jpeg_sha256,verification\n")
        try {
            repository.quickPhotoDraft()
            // This consent is confined to a throwaway test DB. No real GPS is queried.
            repository.updatePhotoWatermarkSettings(QUICK_PHOTO_ID, config(StampDesign.MINIMAL), true, false, true)
            val snapshots = mutableListOf<Pair<PhotoEntity, CameraStamp>>()
            for ((i, design) in (designs + StampDesign.MINIMAL).withIndex()) {
                val base = config(design)
                val options = if (i < designs.size) base else base.copy(style = base.style.copy(showEvidenceStamp = false))
                val sample = stampExample(options, sourceSha)
                // Simulate the moment of exposure: the app knows the recipe but not the JPEG digest yet.
                val frozen = sample.config.copy(style = sample.config.style.copy(evidenceCode = null))
                // Avoid a test-only burst of 17 simultaneous full-size bitmap decodes on API 24.
                val writer = PhotoRepository(database, scratch, hasFineLocationPermission = { true })
                val shot = try {
                    val input = writer.createCaptureTempFile().apply { writeBytes(source) }
                    writer.commitCapturedFile(
                        QUICK_PHOTO_ID, input, stampExampleTime(), deviceLocation = sample.location,
                        frozenWatermarkConfig = frozen, frozenWatermarkLines = sample.lines,
                    )
                } finally { writer.finishSealing().join() }
                snapshots.add(shot.photo to sample)
            }
            assertEquals(17, snapshots.map { it.first.id }.toSet().size)
            // Changing later defaults must not restyle any earlier photo or turn off the internal seal.
            val off = config(StampDesign.MINIMAL)
            repository.updatePhotoWatermarkSettings(QUICK_PHOTO_ID,
                off.copy(style = off.style.copy(showEvidenceStamp = false)), true, false, true)
            val derivatives = mutableSetOf<String>()
            snapshots.forEachIndexed { index, (photo, sample) ->
                val design = sample.config.style.design
                val tag = if (index < designs.size) title(index, design) else "17-MINIMAL-code-off"
                val evidence = checkNotNull(database.photoDao().evidenceForPhoto(photo.id))
                assertEquals(tag, "SEALED", evidence.state)
                assertEquals(tag, sourceSha, evidence.sourceSha256)
                assertArrayEquals(tag, source, File(scratch, photo.sourceRelativePath).readBytes())
                val saved = ReportPhotoWatermarkConfigJson.decode(evidence.watermarkConfigJson)
                assertEquals(tag, sample.config, saved)
                if (index == designs.size) assertNull(saved.style.evidenceCode) else assertNotNull(saved.style.evidenceCode)
                val verification = checkNotNull(repository.verifyEvidence(photo.id)).status
                assertTrue("$tag seal: $verification", verification == PhotoEvidenceSeal.Status.INTACT_UNKNOWN_SIGNER ||
                    verification == PhotoEvidenceSeal.Status.INTACT_TRUSTED)
                val actual = File(scratch, checkNotNull(evidence.derivativeRelativePath)).readBytes()
                val actualSha = sha(actual)
                assertEquals(tag, evidence.derivativeSha256, actualSha)
                val reference = decode(source)
                val expectedSha = try {
                    paint(reference, sample)
                    // Matches the storage codec, not the lossless PNG exported for visual review.
                    ByteArrayOutputStream().use { out ->
                        check(reference.compress(Bitmap.CompressFormat.JPEG, 88, out))
                        sha(out.toByteArray())
                    }
                } finally { reference.recycle() }
                if (files != null) File(files, "$tag.jpg").writeBytes(actual)
                assertEquals("$tag preview differs from saved JPEG", expectedSha, actualSha)
                assertTrue("$tag identical output", derivatives.add(actualSha))
                inventory.appendLine(listOf(Build.VERSION.SDK_INT, design.name, saved.style.showEvidenceStamp,
                    sourceSha, saved.style.evidenceCode.orEmpty(), expectedSha, actualSha, verification.name).joinToString(","))
            }
            if (writeSamples) File(output, "seal-parity.csv").writeText(inventory.toString())
        } finally {
            repository.finishSealing().join()
            database.close()
            app.deleteDatabase(dbName)
            scratch.deleteRecursively()
        }
        Unit
    }
}
