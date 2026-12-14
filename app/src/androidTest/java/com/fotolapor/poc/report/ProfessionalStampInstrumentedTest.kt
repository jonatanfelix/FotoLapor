package com.fotolapor.poc.report

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fotolapor.poc.layout.LayoutRect
import com.fotolapor.poc.report.data.*
import com.fotolapor.poc.watermark.*
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProfessionalStampInstrumentedTest {
    private val app = ApplicationProvider.getApplicationContext<Context>()
    private val samples = File(checkNotNull(app.getExternalFilesDir(null)), "competitive-camera")
        .apply { check(isDirectory || mkdirs()) }

    private fun encode(bitmap: Bitmap, format: Bitmap.CompressFormat) =
        ByteArrayOutputStream().use { output ->
            check(bitmap.compress(format, 95, output))
            output.toByteArray()
        }

    private fun logo(width: Int, height: Int, format: Bitmap.CompressFormat = Bitmap.CompressFormat.PNG): String {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        return try {
            val canvas = Canvas(bitmap)
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xff007c61.toInt() }
            canvas.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), height * .2f, height * .2f, p)
            p.color = 0xfff4d974.toInt()
            canvas.drawCircle(width * .32f, height * .5f, height * .24f, p)
            p.color = Color.WHITE
            p.textSize = height * .4f
            canvas.drawText("QA", width * .53f, height * .63f, p)
            StampLogo.normalize(encode(bitmap, format))
        } finally { bitmap.recycle() }
    }

    @Test fun pngTransparencyJpegAndCorruptLogoValidation() {
        val png = StampLogo.decode(logo(160, 80))
        assertEquals(160, png.width)
        assertEquals(80, png.height)
        assertEquals(0, Color.alpha(png.getPixel(0, 0)))
        val jpeg = StampLogo.decode(logo(160, 80, Bitmap.CompressFormat.JPEG))
        assertEquals(2.0, jpeg.width.toDouble() / jpeg.height, .06)
        assertEquals(255, Color.alpha(jpeg.getPixel(0, 0)))
        assertTrue(runCatching { StampLogo.normalize(byteArrayOf(1, 2, 3)) }.isFailure)
        assertTrue(runCatching { StampLogo.decode("abc") }.isFailure)
        assertTrue(runCatching { StampLogo.decode("A".repeat(15000)) }.isFailure)
    }

    private fun scenario(style: PhotoWatermarkStyle, input: List<String>, width: Int, height: Int, color: Int): Bitmap {
        val b = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        b.eraseColor(color)
        val rect = LayoutRect(0f, 0f, width.toFloat(), height.toFloat())
        PhotoWatermarkRenderer.draw(Canvas(b), rect, input, style)
        return b
    }

    @Test fun allSevenAnchorsAreInsetAndDoNotLeakWithExtremeLogos() {
        val anchors = PhotoWatermarkCorner.entries.map { PhotoWatermarkStyle.FIELD.copy(corner = it) } +
            StampCenter.entries.drop(1).map { PhotoWatermarkStyle.FIELD.copy(center = it) }
        assertEquals(7, anchors.size)
        for ((i, position) in anchors.withIndex()) {
            val style = position.copy(logoPngBase64 = if (i % 2 == 0) logo(512, 24) else logo(24, 512),
                logoRight = i % 2 != 0, logoGap = 6, logoOpacity = 68, logoSize = 21, margin = 5)
            val c = ReportPhotoWatermarkConfigV1(style = style)
            assertEquals(c, ReportPhotoWatermarkConfigJson.decode(ReportPhotoWatermarkConfigJson.encode(c)))
            // Keep the archived v2 anchor checks and run the identical geometry
            // assertions on a new capture with its source-bound proof footer.
            for (painter in listOf(style, style.withSourceStamp("a".repeat(64)))) {
                val suffix = if (painter.catalogLayout) "-catalog" else ""
                for ((w, h) in listOf(360 to 480, 480 to 360)) {
                    val output = scenario(painter, listOf("Panel A"), w, h, Color.TRANSPARENT)
                    try {
                        var x1 = w
                        var x2 = 0
                        var y1 = h
                        var y2 = 0
                        for (y in 0 until h) for (x in 0 until w) {
                            if (Color.alpha(output.getPixel(x, y)) != 0) {
                                x1 = minOf(x1, x); x2 = maxOf(x2, x)
                                y1 = minOf(y1, y); y2 = maxOf(y2, y)
                            }
                        }
                        assertTrue("$i $w×$h: empty or out of bounds", x1 >= 17 && y1 >= 17 &&
                            x2 <= w - 17 && y2 <= h - 17 && x2 > x1 && y2 > y1)
                        val centerX = (x1 + x2) / 2
                        val centerY = (y1 + y2) / 2
                        if (style.center != StampCenter.NONE) assertEquals(w / 2.0, centerX.toDouble(), 2.0)
                        else assertEquals(style.corner.isRight, centerX > w / 2)
                        when (style.center) {
                            StampCenter.MIDDLE -> assertEquals(h / 2.0, centerY.toDouble(), 2.0)
                            StampCenter.TOP -> assertTrue(centerY < h / 2)
                            StampCenter.BOTTOM -> assertTrue(centerY > h / 2)
                            StampCenter.NONE -> assertEquals(style.corner.isTop, centerY < h / 2)
                        }
                        if (w < h) File(samples, "logo-position-$i$suffix.png").writeBytes(encode(output, Bitmap.CompressFormat.PNG))
                    } finally { output.recycle() }
                }
            }
        }
    }

    @Test fun fourRealRendererSamplesAndBrightDarkJpegContrast() {
        val brand = logo(160, 80)
        val context = CameraStampContext(
            company = "Aruna Teknik", operator = "Dina", job = "Servis pendingin",
            customer = "Tim operasional", location = "Ruang panel", stage = "Sesudah", logoPngBase64 = brand,
        )
        val saved = mutableSetOf<String>()
        StampDesign.entries.filter { it != StampDesign.LEGACY }.forEachIndexed { index, design ->
            val config = curatedStamp(design,
                ReportPhotoWatermarkConfigV1(includeNote = true, customNote = "Panel A · Filter baru"))
            val stamp = cameraStampAt(1_795_791_120_000L,
                ReportPhotoWatermarkSettings(config, false, false, false), null, false, context = context)
            val width = if (index % 2 == 0) 720 else 960
            val height = if (index % 2 == 0) 960 else 720
            val b = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            try {
                val canvas = Canvas(b)
                val p = Paint(Paint.ANTI_ALIAS_FLAG)
                p.shader = LinearGradient(0f, 0f, 0f, height.toFloat(),
                    0xffade1fb.toInt(), 0xfff5f6ec.toInt(), Shader.TileMode.CLAMP)
                canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), p)
                p.shader = null
                p.color = 0xff65736f.toInt()
                canvas.drawRect(0f, height * .28f, width.toFloat(), height.toFloat(), p)
                p.color = 0xffe0e4d8.toInt()
                canvas.drawRect(width * .13f, height * .13f, width * .87f, height * .76f, p)
                for (i in 0..15) {
                    val y = height * (.33f + i * .022f)
                    p.color = if (i % 2 == 0) 0xff343d42.toInt() else 0xff95a09b.toInt()
                    canvas.drawRect(width * .17f, y, width * .83f, y + height * .018f, p)
                }
                p.color = 0xff102f28.toInt()
                p.textSize = width * .028f
                canvas.drawText("PANEL A   /   SIMULASI", width * .17f, height * .23f, p)
                PhotoWatermarkRenderer.draw(canvas, LayoutRect(0f, 0f, width.toFloat(), height.toFloat()),
                    stamp.lines, stamp.config.style)
                val file = File(samples, "stamp-${design.name}.jpg")
                file.writeBytes(encode(b, Bitmap.CompressFormat.JPEG))
                assertTrue(file.length() > 1000)
                saved += file.name
            } finally { b.recycle() }
        }
        assertEquals(16, saved.size)
        for (color in listOf(Color.WHITE, Color.BLACK, 0xff93cff2.toInt())) {
            val bitmap = scenario(PhotoWatermarkStyle.FIELD, listOf("PANEL A", "Tes panjang ".repeat(35)),
                960, 720, color)
            val bytes = encode(bitmap, Bitmap.CompressFormat.JPEG)
            bitmap.recycle()
            val jpeg = requireNotNull(BitmapFactory.decodeByteArray(bytes, 0, bytes.size))
            try {
                // Sample only inside the reliably occupied interior (not the background
                // sky, original unmarked photo, or anti-aliased outer corners).
                var dark = 0
                var bright = 0
                for (y in 460..665) for (x in 55..360) {
                    val lum = Color.luminance(jpeg.getPixel(x, y))
                    if (lum < .08f) dark++
                    if (lum > .86f) bright++
                }
                assertTrue("No visible dark scrim or bright text; $dark / $bright", dark > 9000 && bright > 180)
            } finally { jpeg.recycle() }
        }
    }

    @Test fun localPresetsRoundTripAndNeverRebindAnEarlierLogo() {
        val root = File(app.cacheDir, "qa-stamp-${UUID.randomUUID()}").apply { check(mkdirs()) }
        val sandbox = object : ContextWrapper(app) { override fun getFilesDir() = root }
        val store = WatermarkPresetStore(sandbox)
        val style = PhotoWatermarkStyle.FIELD.copy(
            design = StampDesign.COMPANY, font = StampFont.SERIF, textScale = 125,
            panelRgb = 0xfbe8c1, textRgb = 0x0d1520, center = StampCenter.TOP, alignment = StampAlignment.CENTER,
            useProfileLogo = true,
        )
        val config = ReportPhotoWatermarkConfigV1(style = style)
        val one = store.save("Panel", config)
        val originalLogo = logo(160, 80)
        val original = cameraStampAt(1_795_791_120_000L, ReportPhotoWatermarkSettings(one.config, false, false, false),
            null, false, context = CameraStampContext(logoPngBase64 = originalLogo))
        val bytes = ReportPhotoWatermarkConfigJson.encode(original.config)
        store.setDefault(one.id)
        val two = store.save("Salinan", one.config)
        val revised = store.save("Baru", one.config.copy(includeDate = false,
            style = style.copy(showEvidenceStamp = false)), one.id)
        assertFalse(revised.config.style.showEvidenceStamp)
        assertTrue(runCatching {
            store.save("Tidak boleh", one.config.copy(style = style.withSourceStamp("a".repeat(64))))
        }.isFailure)
        assertTrue(revised.isDefault)
        assertEquals(revised, WatermarkPresetStore(sandbox).list().first())
        assertTrue(runCatching { store.save("Baru", one.config) }.isFailure)
        store.delete(one.id)
        assertEquals(listOf(two), store.list())
        val old = ReportPhotoWatermarkConfigJson.decode(bytes)
        assertEquals(originalLogo, old.style.logoPngBase64)
        assertFalse(old.style.useProfileLogo)
        assertTrue(old.includeDate)
        assertEquals(original.config, old)
        store.delete(two.id)
        assertTrue(store.list().isEmpty())
        File(root, "watermark-presets-v1.json").delete()
        root.delete()
    }

    @Test fun importNeverFabricatesDeviceCaptureOrCurrentProfile() = runBlocking {
        val root = File(app.cacheDir, "qa-import-${UUID.randomUUID()}").apply { check(mkdirs()) }
        val name = "stamp-import-${UUID.randomUUID()}.db"
        val database = ReportDatabase.open(app, name)
        val photos = PhotoRepository(database, root)
        try {
            photos.quickPhotoDraft()
            val config = ReportPhotoWatermarkConfigV1(
                includeDate = false, includeTime = true,
                includeJob = true, includeLocation = true, includeStaff = true,
                style = PhotoWatermarkStyle.FIELD.copy(clock12 = true, useProfileLogo = true),
            )
            val file = File(root, "picker.jpg")
            val sample = Bitmap.createBitmap(480, 640, Bitmap.Config.ARGB_8888)
            sample.eraseColor(Color.WHITE)
            try { file.writeBytes(encode(sample, Bitmap.CompressFormat.JPEG)) } finally { sample.recycle() }
            suspend fun importSample(settings: ReportPhotoWatermarkConfigV1): PhotoEvidenceEntity {
                photos.updatePhotoWatermarkSettings(QUICK_PHOTO_ID, settings, false, false, false)
                // finishSealing closes a repository's queue; give each fixture its own worker.
                val worker = PhotoRepository(database, root)
                val saved = try {
                    worker.importPickedPhoto(QUICK_PHOTO_ID, Uri.fromFile(file), app.contentResolver).photo
                } finally { worker.finishSealing().join() }
                assertArrayEquals(file.readBytes(), File(root, saved.sourceRelativePath).readBytes())
                val evidence = requireNotNull(database.photoDao().evidenceForPhoto(saved.id))
                assertEquals("SEALED", evidence.state)
                assertEquals("IMPORT", evidence.origin)
                assertNull(evidence.locationLatitude)
                assertNull(evidence.locationLongitude)
                val frozen = ReportPhotoWatermarkConfigJson.decode(evidence.watermarkConfigJson)
                assertFalse(frozen.includeJob || frozen.includeStaff || frozen.includeLocation)
                assertFalse(frozen.style.useProfileLogo)
                assertNull(frozen.style.logoPngBase64)
                return evidence
            }
            val plain = importSample(config)
            assertEquals("IMPORT", plain.timestampSource)
            assertNull(plain.captureTimeUtcEpochMs)
            assertTrue(plain.watermarkLinesJson.contains("Impor · "))
            ExifInterface(file.absolutePath).apply {
                setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2026:11:28 18:45:00")
                setLatLong(-2.98, 104.76)
                saveAttributes()
            }
            val tagged = importSample(config)
            assertEquals("EXIF", tagged.timestampSource)
            assertNotNull(tagged.captureTimeUtcEpochMs)
            assertTrue(tagged.watermarkLinesJson.contains("EXIF · 06:45 PM"))
            assertFalse(tagged.watermarkLinesJson.contains("104.76000"))
            val off = importSample(config.copy(enabled = false, style = config.style.copy(
                logoPngBase64 = logo(160, 80), useProfileLogo = false,
            )))
            assertEquals("[]", off.watermarkLinesJson)
        } finally {
            photos.finishSealing().join()
            database.close()
            app.deleteDatabase(name)
            root.deleteRecursively()
        }
        Unit
    }

    @Test fun withdrawalInTrashCannotResurrectCoordinatesOnRestore() = runBlocking {
        val root = File(app.cacheDir, "qa-stamp-${UUID.randomUUID()}").apply { check(mkdirs()) }
        val name = "stamp-trash-${UUID.randomUUID()}.db"
        val database = ReportDatabase.open(app, name)
        val photos = PhotoRepository(database, root, hasFineLocationPermission = { true })
        try {
            photos.quickPhotoDraft()
            val config = ReportPhotoWatermarkConfigV1(style = PhotoWatermarkStyle.FIELD)
            photos.updatePhotoWatermarkSettings(QUICK_PHOTO_ID, config, true, false, true)
            val stampTime = System.currentTimeMillis()
            val file = photos.createCaptureTempFile()
            val sample = Bitmap.createBitmap(480, 640, Bitmap.Config.ARGB_8888)
            sample.eraseColor(Color.WHITE)
            try { file.writeBytes(encode(sample, Bitmap.CompressFormat.JPEG)) } finally { sample.recycle() }
            val saved = photos.commitCapturedFile(QUICK_PHOTO_ID, file, stampTime,
                PhotoLocation(-2.98, 104.76, PhotoLocationSource.DEVICE, capturedAtEpochMs = stampTime),
                frozenWatermarkConfig = config,
                frozenWatermarkLines = listOf("2026-12-12", "-2.98000, 104.76000")).photo
            photos.finishSealing().join()
            val evidence = requireNotNull(database.photoDao().evidenceForPhoto(saved.id))
            assertEquals("SEALED", evidence.state)
            val old = File(root, requireNotNull(evidence.derivativeRelativePath))
            assertTrue(old.isFile)
            val trash = GalleryTrash(database, root)
            assertEquals(1, trash.move(listOf(saved.id)))
            photos.updatePhotoWatermarkSettings(QUICK_PHOTO_ID, config, false, false, false)
            val revoked = requireNotNull(database.photoDao().evidenceForPhoto(saved.id))
            assertEquals("GPS_REVOKED", revoked.state)
            assertFalse(revoked.watermarkLinesJson.contains("104.76000"))
            assertNull(revoked.locationLatitude)
            assertNull(revoked.locationLongitude)
            assertFalse(old.exists())
            photos.updatePhotoWatermarkSettings(QUICK_PHOTO_ID, config, true, false, true)
            assertEquals(1, trash.restore(listOf(saved.id)))
            val restored = requireNotNull(database.photoDao().assetById(saved.id))
            assertEquals(saved.sourceSha256, restored.sourceSha256)
            assertNull(restored.latitude)
            assertNull(restored.longitude)
            assertEquals("GPS_REVOKED", database.photoDao().evidenceForPhoto(saved.id)?.state)
            assertTrue(File(root, restored.sourceRelativePath).isFile)
        } finally {
            photos.finishSealing().join()
            database.close()
            app.deleteDatabase(name)
            root.deleteRecursively()
        }
        Unit
    }

    @Test fun optOutRoundTripsAndHistoricalConfigsNeverInferANewCode() {
        val previous = ReportPhotoWatermarkConfigV1(style = PhotoWatermarkStyle.FIELD)
        val previousJson = ReportPhotoWatermarkConfigJson.encode(previous)
        assertFalse(previousJson.contains("showEvidenceStamp"))
        assertFalse(previousJson.contains("evidenceCode"))
        assertFalse(previousJson.contains("catalogLayout"))
        val restored = ReportPhotoWatermarkConfigJson.decode(previousJson)
        assertTrue(restored.style.showEvidenceStamp)
        assertNull(restored.style.evidenceCode)
        assertEquals(previousJson, ReportPhotoWatermarkConfigJson.encode(restored))
        val historic = scenario(restored.style, emptyList(), 720, 960, Color.WHITE)
        val blank = Bitmap.createBitmap(720, 960, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        try {
            assertTrue("Old empty photo was restyled", historic.sameAs(blank))
            val now = restored.style.withSourceStamp("a72f91c8" + "a".repeat(56))
            val stamped = scenario(now, emptyList(), 720, 960, Color.WHITE)
            try { assertFalse("Code alone invisible", stamped.sameAs(blank)) } finally { stamped.recycle() }
            val off = restored.style.copy(showEvidenceStamp = false)
            val stored = ReportPhotoWatermarkConfigJson.encode(previous.copy(style = off))
            assertEquals(off, ReportPhotoWatermarkConfigJson.decode(stored).style)
            val muted = scenario(off.withSourceStamp("f".repeat(64)), emptyList(), 720, 960, Color.WHITE)
            try { assertTrue("Disabled code still visible", muted.sameAs(blank)) } finally { muted.recycle() }
            val preview = restored.style.forEvidencePreview(true)
            assertTrue(runCatching {
                ReportPhotoWatermarkConfigJson.encode(previous.copy(style = preview))
            }.isFailure)
            assertNull(ReportPhotoWatermarkConfigJson.decode(previousJson).style.evidenceCode)
        } finally {
            historic.recycle()
            blank.recycle()
        }
    }
}
