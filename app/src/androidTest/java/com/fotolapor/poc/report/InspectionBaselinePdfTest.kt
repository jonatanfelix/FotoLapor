package com.fotolapor.poc.report

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fotolapor.poc.pdf.PdfExportEngine
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportRepository
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.PhotoRepository
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigJson
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.security.MessageDigest

/** Baseline artifact: real PDF for builtin inspection template with 3 real JPEG photos. */
@RunWith(AndroidJUnit4::class)
class InspectionBaselinePdfTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun scene(index: Int): Bitmap {
        val bmp = Bitmap.createBitmap(1600, 1200, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        c.drawColor(Color.rgb(232, 236, 240))
        paint.color = Color.rgb(30, 41, 59)
        c.drawRect(60f, 70f, 1540f, 130f, paint)
        paint.color = Color.rgb(203, 213, 225)
        repeat(4) { shelf ->
            val top = 200f + shelf * 220f
            c.drawRect(80f, top, 1520f, top + 150f, paint)
            paint.color = Color.rgb(148, 163, 184)
            repeat(6) { crate ->
                c.drawRect(110f + crate * 240f, top + 18f, 300f + crate * 240f, top + 132f, paint)
            }
            paint.color = Color.rgb(203, 213, 225)
        }
        paint.color = if (index == 1) Color.rgb(220, 38, 38) else Color.rgb(15, 123, 90)
        c.drawRect(80f, 1080f, 400f, 1150f, paint)
        paint.color = Color.WHITE
        paint.textSize = 60f
        c.drawText("FOTO ${index + 1}", 440f, 1140f, paint)
        return bmp
    }

    @Test fun inspectionTemplateProducesRealPdfWithThreePhotos() {
        val dbName = "inspection_baseline.db"
        context.deleteDatabase(dbName)
        val database = ReportDatabase.open(context, dbName)
        val repo = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, "inspection_baseline_active"))
        val photoRepo = PhotoRepository(database, context.filesDir)
        val external = File(requireNotNull(context.getExternalFilesDir(null)), "inspection-improved").apply { mkdirs() }
        external.listFiles()?.forEach { it.delete() }
        val reportId = runBlocking {
            val project = repo.createProject("Gudang A, Palembang")
            val template = com.fotolapor.poc.report.BuiltInTemplates.all.first { it.id == "builtin.inspection" }
            val created = repo.createDraft(
                project.id, template, "Inspeksi Gudang", "2026-10-29", "Budi Santoso", "Gudang A, Palembang",
            )
            val draft = repo.updateDetails(
                created.id, created.revision, created.title, created.jobDate, created.staffName,
                created.locationText,
                "Inspeksi rutin area penyimpanan. Rak baris B perlu perbaikan kaki rak; jalur evakuasi bersih.",
            )
            repeat(3) { index ->
                val dir = File(context.filesDir, "inspection-photos").apply { mkdirs() }
                val file = File(dir, "photo-${index + 1}.jpg")
                scene(index).compress(Bitmap.CompressFormat.JPEG, 92, file.outputStream())
                val bytes = file.readBytes()
                database.photoDao().insert(
                    PhotoEntity(
                        id = "inspection-photo-${index + 1}",
                        reportId = draft.id,
                        sourceRelativePath = "inspection-photos/photo-${index + 1}.jpg",
                        sourceKind = "IMPORT",
                        sourceSha256 = sha256(bytes),
                        mimeType = "image/jpeg",
                        byteSize = bytes.size.toLong(),
                        pixelWidth = 1600,
                        pixelHeight = 1200,
                        captureTimeUtcEpochMs = 1_793_000_000_000L + index,
                        importedAtEpochMs = 1_793_000_000_000L + index,
                        orientationDegrees = 0,
                        sortOrder = index,
                        processingStatus = "SOURCE_SAVED",
                        categoryId = "ALL",
                        caption = listOf("Area rak A", "Jalur evakuasi", "Rak baris B — kaki rak longgar")[index],
                    ),
                )
            }
            draft.id
        }
        val report = runBlocking { repo.report(reportId) } ?: error("report missing")
        val photos = runBlocking { database.photoDao().allPhotosForReport(reportId) }
        assertTrue("three photos expected", photos.size == 3)
        val watermarkConfig = ReportPhotoWatermarkConfigJson.decode(report.photoWatermarkConfigJson)
        val placements = photos.associate { it.id to com.fotolapor.poc.report.data.PhotoPlacementJson.decode(it.layoutPlacementJson) }
        val compilation = ReportPreviewCompiler.compile(report, photos, watermarkConfig, placements)
        assertTrue("layout must compile, blocking=${compilation.blockingError}", !compilation.isBlocking)
        val plan = requireNotNull(compilation.plan)
        val pdf = File(external, "inspection-improved.pdf")
        val firstFile = File(context.filesDir, photos.first().sourceRelativePath)
        val diag = "exists=${firstFile.isFile} len=${firstFile.length()} size=${photos.first().byteSize} " +
            "shaFile=${if (firstFile.isFile) sha256(firstFile.readBytes()) else "-"} shaRow=${photos.first().sourceSha256} " +
            "report=${photos.first().reportId} orient=${photos.first().orientationDegrees}"
        assertTrue("photo row integrity: $diag", firstFile.isFile && firstFile.length() == photos.first().byteSize &&
            firstFile.isFile && sha256(firstFile.readBytes()) == photos.first().sourceSha256)
        val photosById = photos.associateBy { it.id }
        val exportStartedNanos = System.nanoTime()
        val result = PdfExportEngine.export(context, plan, pdf) { layoutPhoto ->
            val entity = photosById[layoutPhoto.id]
            assertTrue(
                "export photo missing: id=${layoutPhoto.id} known=${photosById.keys}",
                entity != null,
            )
            assertTrue(
                "export photo invalid: id=${entity!!.id} report=${entity.reportId} len=${entity.reportId.length} " +
                    "orient=${entity.orientationDegrees} sha=${entity.sourceSha256} shaOk=${Regex("[0-9a-f]{64}").matches(entity.sourceSha256)}",
                Regex("[A-Za-z0-9_-]{1,80}").matches(entity.reportId) &&
                    entity.orientationDegrees in setOf(0, 90, 180, 270) &&
                    Regex("[0-9a-f]{64}").matches(entity.sourceSha256),
            )
            photoRepo.exportBitmapForPdf(entity, 1600)
        }
        assertTrue("pdf exists", pdf.isFile && pdf.length() > 0)
        ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                for (page in 0 until renderer.pageCount) {
                    renderer.openPage(page).use { p ->
                        val bmp = Bitmap.createBitmap(p.width, p.height, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        File(external, "page-${page + 1}.png").outputStream().use {
                            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
                        }
                        bmp.recycle()
                    }
                }
            }
        }
        photos.forEach { photo ->
            val source = File(context.filesDir, photo.sourceRelativePath)
            assertTrue(
                "original photo unchanged: ${photo.id}",
                source.isFile && sha256(source.readBytes()) == photo.sourceSha256 &&
                    source.length() == photo.byteSize,
            )
        }
        val exportMilliseconds = (System.nanoTime() - exportStartedNanos) / 1_000_000
        File(external, "improved-info.txt").writeText(
            "pages=${result.pageCount}\nbytes=${result.byteCount}\npdfSha256=${sha256(pdf.readBytes())}\n" +
                "template=${report.templateId} rev=${report.templateContentRevision}\nphotos=${photos.size}\n" +
                "exportMilliseconds=$exportMilliseconds\n",
        )
        database.close()
    }

    @Test fun inspectionTemplateWithTenPhotosUsesGridAndKeepsPagesFilled() {
        val dbName = "inspection_many.db"
        context.deleteDatabase(dbName)
        val database = ReportDatabase.open(context, dbName)
        val repo = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, "inspection_many_active"))
        val photoRepo = PhotoRepository(database, context.filesDir)
        val external = File(requireNotNull(context.getExternalFilesDir(null)), "inspection-many").apply { mkdirs() }
        external.listFiles()?.forEach { it.delete() }
        val count = 10
        val reportId = runBlocking {
            val project = repo.createProject("Gudang B")
            val template = com.fotolapor.poc.report.BuiltInTemplates.all.first { it.id == "builtin.inspection" }
            val created = repo.createDraft(project.id, template, "Inspeksi Gudang 10 Foto", "2026-10-30", "Budi Santoso", "Gudang B")
            repeat(count) { index ->
                val dir = File(context.filesDir, "inspection-many").apply { mkdirs() }
                val file = File(dir, "photo-${index + 1}.jpg")
                scene(index).compress(Bitmap.CompressFormat.JPEG, 90, file.outputStream())
                val bytes = file.readBytes()
                database.photoDao().insert(
                    PhotoEntity(
                        id = "many-photo-${index + 1}", reportId = created.id,
                        sourceRelativePath = "inspection-many/photo-${index + 1}.jpg", sourceKind = "IMPORT",
                        sourceSha256 = sha256(bytes), mimeType = "image/jpeg", byteSize = bytes.size.toLong(),
                        pixelWidth = 1600, pixelHeight = 1200,
                        captureTimeUtcEpochMs = 1_793_000_000_000L + index * 86_400_000L,
                        importedAtEpochMs = 1_793_000_000_000L + index, orientationDegrees = 0,
                        sortOrder = index, processingStatus = "SOURCE_SAVED", categoryId = "ALL",
                        caption = "Foto inspeksi ${index + 1} — area rak ${'A' + index % 5}",
                    ),
                )
            }
            created.id
        }
        val report = runBlocking { repo.report(reportId) } ?: error("report missing")
        val photos = runBlocking { database.photoDao().allPhotosForReport(reportId) }
        val watermarkConfig = ReportPhotoWatermarkConfigJson.decode(report.photoWatermarkConfigJson)
        val placements = photos.associate { it.id to com.fotolapor.poc.report.data.PhotoPlacementJson.decode(it.layoutPlacementJson) }
        val compilation = ReportPreviewCompiler.compile(report, photos, watermarkConfig, placements)
        assertTrue("layout must compile, blocking=${compilation.blockingError}", !compilation.isBlocking)
        val plan = requireNotNull(compilation.plan)
        val heroCount = plan.pages.flatMap { it.elements }.count { it is com.fotolapor.poc.layout.LayoutElement.Photo }
        assertTrue("all $count photos must be placed, got $heroCount", heroCount == count)
        val pdf = File(external, "inspection-many.pdf")
        val photosById = photos.associateBy { it.id }
        val result = PdfExportEngine.export(context, plan, pdf) { layoutPhoto ->
            photosById[layoutPhoto.id]?.let { photoRepo.exportBitmapForPdf(it, 1600) }
        }
        assertTrue("pdf exists", pdf.isFile && pdf.length() > 0)
        val pageInk = mutableListOf<Double>()
        ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                for (page in 0 until renderer.pageCount) {
                    renderer.openPage(page).use { p ->
                        val bmp = Bitmap.createBitmap(p.width, p.height, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        File(external, "page-${page + 1}.png").outputStream().use {
                            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
                        }
                        var ink = 0
                        for (y in 0 until bmp.height step 4) {
                            for (x in 0 until bmp.width step 4) {
                                if (Color.red(bmp.getPixel(x, y)) < 245) ink++
                            }
                        }
                        pageInk += ink.toDouble() / ((bmp.width / 4 + 1) * (bmp.height / 4 + 1))
                        bmp.recycle()
                    }
                }
            }
        }
        File(external, "many-info.txt").writeText(
            "pages=${result.pageCount}\nbytes=${result.byteCount}\npdfSha256=${sha256(pdf.readBytes())}\n" +
                "photos=$count\ninkPerPage=${pageInk.joinToString(",") { "%.3f".format(it) }}\n",
        )
        assertTrue("every page must carry real content, ink=$pageInk", pageInk.all { it > 0.01 })
        database.close()
    }

    @Test fun singlePhotoWithLongCaptionKeepsPagesReadable() {
        val dbName = "inspection_long.db"
        context.deleteDatabase(dbName)
        val database = ReportDatabase.open(context, dbName)
        val repo = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, "inspection_long_active"))
        val photoRepo = PhotoRepository(database, context.filesDir)
        val external = File(requireNotNull(context.getExternalFilesDir(null)), "inspection-long").apply { mkdirs() }
        external.listFiles()?.forEach { it.delete() }
        val longCaption = "Rak baris B terlihat miring pada sisi kanan; kaki rak penyangga longgar dan perlu dikencangkan " +
            "sebelum menyimpan barang berat. Jalur evakuasi di depan rak tetap bersih dan tidak terhalang palet."
        val longNotes = "Inspeksi dilakukan bersama kepala gudang. Temuan utama: kaki rak baris B longgar, satu palet " +
            "menutup sebagian jalur evakuasi, dan lampu sorot area belakang mati. Tindak lanjut: kencangkan kaki rak, " +
            "pindahkan palet ke zona C, ganti lampu, lalu lakukan inspeksi ulang pekan depan."
        val reportId = runBlocking {
            val project = repo.createProject("Gudang C")
            val template = com.fotolapor.poc.report.BuiltInTemplates.all.first { it.id == "builtin.inspection" }
            val created = repo.createDraft(project.id, template, "Inspeksi Gudang Satu Foto", "2026-10-31", "Budi Santoso", "Gudang C")
            val updated = repo.updateDetails(created.id, created.revision, created.title, created.jobDate, created.staffName, created.locationText, longNotes)
            val dir = File(context.filesDir, "inspection-long").apply { mkdirs() }
            val file = File(dir, "photo-1.jpg")
            scene(0).compress(Bitmap.CompressFormat.JPEG, 90, file.outputStream())
            val bytes = file.readBytes()
            database.photoDao().insert(
                PhotoEntity(
                    id = "long-photo-1", reportId = updated.id, sourceRelativePath = "inspection-long/photo-1.jpg",
                    sourceKind = "IMPORT", sourceSha256 = sha256(bytes), mimeType = "image/jpeg",
                    byteSize = bytes.size.toLong(), pixelWidth = 1600, pixelHeight = 1200,
                    captureTimeUtcEpochMs = 1_793_000_000_000L, importedAtEpochMs = 1_793_000_000_000L,
                    orientationDegrees = 0, sortOrder = 0, processingStatus = "SOURCE_SAVED", categoryId = "ALL",
                    caption = longCaption,
                ),
            )
            updated.id
        }
        val report = runBlocking { repo.report(reportId) } ?: error("report missing")
        val photos = runBlocking { database.photoDao().allPhotosForReport(reportId) }
        val watermarkConfig = ReportPhotoWatermarkConfigJson.decode(report.photoWatermarkConfigJson)
        val placements = photos.associate { it.id to com.fotolapor.poc.report.data.PhotoPlacementJson.decode(it.layoutPlacementJson) }
        val compilation = ReportPreviewCompiler.compile(report, photos, watermarkConfig, placements)
        assertTrue("layout must compile, blocking=${compilation.blockingError}", !compilation.isBlocking)
        val plan = requireNotNull(compilation.plan)
        val pdf = File(external, "inspection-long.pdf")
        val photosById = photos.associateBy { it.id }
        val result = PdfExportEngine.export(context, plan, pdf) { layoutPhoto ->
            photosById[layoutPhoto.id]?.let { photoRepo.exportBitmapForPdf(it, 1600) }
        }
        val ink = mutableListOf<Double>()
        ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                for (page in 0 until renderer.pageCount) {
                    renderer.openPage(page).use { p ->
                        val bmp = Bitmap.createBitmap(p.width, p.height, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        File(external, "page-${page + 1}.png").outputStream().use {
                            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
                        }
                        var count = 0
                        for (y in 0 until bmp.height step 4) for (x in 0 until bmp.width step 4) {
                            if (Color.red(bmp.getPixel(x, y)) < 245) count++
                        }
                        ink += count.toDouble() / ((bmp.width / 4 + 1) * (bmp.height / 4 + 1))
                        bmp.recycle()
                    }
                }
            }
        }
        File(external, "long-info.txt").writeText(
            "pages=${result.pageCount}\nbytes=${result.byteCount}\nphotos=1\ncaptionChars=${longCaption.length}\n" +
                "notesChars=${longNotes.length}\ninkPerPage=${ink.joinToString(",") { "%.3f".format(it) }}\n",
        )
        assertTrue("caption/notes page must carry content, ink=$ink", ink.all { it > 0.01 })
        database.close()
    }

    private fun makeReport(
        dbName: String,
        photoCount: Int,
        title: String,
        dirName: String,
        templateId: String = "builtin.inspection",
    ): Triple<ReportDatabase, String, File> {
        context.deleteDatabase(dbName)
        val database = ReportDatabase.open(context, dbName)
        val repo = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, dbName + "_active"))
        val external = File(requireNotNull(context.getExternalFilesDir(null)), dirName).apply { mkdirs() }
        external.listFiles()?.forEach { it.delete() }
        val reportId = runBlocking {
            val project = repo.createProject("Proyek " + dirName)
            val template = com.fotolapor.poc.report.BuiltInTemplates.all.first { it.id == templateId }
            val created = repo.createDraft(project.id, template, title, "2026-11-01", "Budi Santoso", "Gudang D")
            val dir = File(context.filesDir, "$dirName-photos").apply { mkdirs() }
            repeat(photoCount) { index ->
                val file = File(dir, "photo-${index + 1}.jpg")
                scene(index).compress(Bitmap.CompressFormat.JPEG, 88, file.outputStream())
                val bytes = file.readBytes()
                database.photoDao().insert(
                    PhotoEntity(
                        id = "$dirName-photo-${index + 1}", reportId = created.id,
                        sourceRelativePath = "$dirName-photos/photo-${index + 1}.jpg", sourceKind = "IMPORT",
                        sourceSha256 = sha256(bytes), mimeType = "image/jpeg", byteSize = bytes.size.toLong(),
                        pixelWidth = 1600, pixelHeight = 1200,
                        captureTimeUtcEpochMs = 1_793_000_000_000L + index * 86_400_000L,
                        importedAtEpochMs = 1_793_000_000_000L + index, orientationDegrees = 0,
                        sortOrder = index, processingStatus = "SOURCE_SAVED", categoryId = "ALL",
                        caption = if (index < 30) "Foto inspeksi ${index + 1}" else null,
                    ),
                )
            }
            created.id
        }
        return Triple(database, reportId, external)
    }

    @Test fun zeroAndThirtyPhotoReportsStillProduceValidPdfs() {
        listOf(0 to "inspection-zero", 30 to "inspection-thirty").forEach { (count, dirName) ->
            val (database, reportId, external) = makeReport("$dirName.db", count, if (count == 0) "Inspeksi Tanpa Foto" else "Inspeksi 30 Foto", dirName)
            val repo = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, dirName + "_active"))
            val photoRepo = PhotoRepository(database, context.filesDir)
            val report = runBlocking { repo.report(reportId) } ?: error("report missing")
            val photos = runBlocking { database.photoDao().allPhotosForReport(reportId) }
            val watermarkConfig = ReportPhotoWatermarkConfigJson.decode(report.photoWatermarkConfigJson)
            val placements = photos.associate { it.id to com.fotolapor.poc.report.data.PhotoPlacementJson.decode(it.layoutPlacementJson) }
            val compilation = ReportPreviewCompiler.compile(report, photos, watermarkConfig, placements)
            assertTrue("$dirName layout must compile, blocking=${compilation.blockingError}", !compilation.isBlocking)
            val plan = requireNotNull(compilation.plan)
            val placedPhotos = plan.pages.flatMap { it.elements }.count { it is com.fotolapor.poc.layout.LayoutElement.Photo }
            assertTrue("$dirName photos placed $placedPhotos != $count", placedPhotos == count)
            val pdf = File(external, "$dirName.pdf")
            val photosById = photos.associateBy { it.id }
            val result = PdfExportEngine.export(context, plan, pdf) { layoutPhoto ->
                photosById[layoutPhoto.id]?.let { photoRepo.exportBitmapForPdf(it, 1600) }
            }
            assertTrue("$dirName pdf exists", pdf.isFile && pdf.length() > 0)
            val inks = mutableListOf<Double>()
            ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    for (page in 0 until renderer.pageCount) {
                        renderer.openPage(page).use { p ->
                            val bmp = Bitmap.createBitmap(p.width, p.height, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(Color.WHITE)
                            p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            File(external, "page-${page + 1}.png").outputStream().use {
                                bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
                            }
                            var ink = 0
                            for (y in 0 until bmp.height step 5) for (x in 0 until bmp.width step 5) {
                                if (Color.red(bmp.getPixel(x, y)) < 245) ink++
                            }
                            inks += ink.toDouble() / ((bmp.width / 5 + 1) * (bmp.height / 5 + 1))
                            bmp.recycle()
                        }
                    }
                }
            }
            File(external, "$dirName-info.txt").writeText(
                "photos=$count\npages=${result.pageCount}\nbytes=${result.byteCount}\n" +
                    "inkPerPage=${inks.joinToString(",") { "%.3f".format(it) }}\n",
            )
            assertTrue("$dirName every page carries content, ink=$inks", inks.all { it > 0.005 })
            database.close()
        }
    }

    @Test fun previewRendererAndPdfCarryTheSamePageComposition() {
        val (database, reportId, external) = makeReport("inspection_parity.db", 3, "Inspeksi Paritas", "inspection-parity")
        val repo = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, "inspection_parity_active"))
        val photoRepo = PhotoRepository(database, context.filesDir)
        val report = runBlocking { repo.report(reportId) } ?: error("report missing")
        val photos = runBlocking { database.photoDao().allPhotosForReport(reportId) }
        val watermarkConfig = ReportPhotoWatermarkConfigJson.decode(report.photoWatermarkConfigJson)
        val placements = photos.associate { it.id to com.fotolapor.poc.report.data.PhotoPlacementJson.decode(it.layoutPlacementJson) }
        val compilation = ReportPreviewCompiler.compile(report, photos, watermarkConfig, placements)
        val plan = requireNotNull(compilation.plan)
        val pdf = File(external, "inspection-parity.pdf")
        val photosById = photos.associateBy { it.id }
        val result = PdfExportEngine.export(context, plan, pdf) { layoutPhoto ->
            photosById[layoutPhoto.id]?.let { photoRepo.exportBitmapForPdf(it, 1400) }
        }
        var pdfPage: Bitmap? = null
        ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                renderer.openPage(0).use { p ->
                    val bmp = Bitmap.createBitmap(p.width, p.height, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(Color.WHITE)
                    p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    pdfPage = bmp
                    File(external, "pdf-page1.png").outputStream().use {
                        bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
                    }
                }
            }
        }
        val base = requireNotNull(pdfPage)
        val preview = Bitmap.createBitmap(base.width, base.height, Bitmap.Config.ARGB_8888)
        val previewCanvas = Canvas(preview)
        previewCanvas.drawColor(Color.WHITE)
        val bitmaps = photos.associate { it.id to photoRepo.exportBitmapForPdf(it, 1400) }
        com.fotolapor.poc.TemplatePagePreviewRenderer.draw(
            canvas = previewCanvas,
            page = plan.pages.first(),
            scaleX = base.width / plan.pages.first().widthPoints,
            scaleY = base.height / plan.pages.first().heightPoints,
            previewImages = emptyMap(),
            photoBitmaps = bitmaps,
        )
        File(external, "preview-page1.png").outputStream().use {
            preview.compress(Bitmap.CompressFormat.PNG, 100, it)
        }
        fun ink(bmp: Bitmap): Double {
            var count = 0
            var total = 0
            for (y in 0 until bmp.height step 4) for (x in 0 until bmp.width step 4) {
                total++
                if (Color.red(bmp.getPixel(x, y)) < 245) count++
            }
            return count.toDouble() / total
        }
        val pdfInk = ink(base)
        val previewInk = ink(preview)
        File(external, "parity-info.txt").writeText(
            "pages=${result.pageCount}\npdfInk=%.3f\npreviewInk=%.3f\ndiff=%.3f\n".format(
                pdfInk, previewInk, kotlin.math.abs(pdfInk - previewInk),
            ),
        )
        base.recycle(); preview.recycle(); bitmaps.values.forEach { it.recycle() }
        database.close()
        assertTrue("preview and pdf ink differ too much: pdf=$pdfInk preview=$previewInk",
            kotlin.math.abs(pdfInk - previewInk) < 0.08)
    }

    @Test fun threeHundredPhotosExportCompletesWithoutLosingPhotos() {
        val (database, reportId, external) = makeReport("inspection_300.db", 300, "Inspeksi 300 Foto", "inspection-300")
        val repo = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, "inspection_300_active"))
        val photoRepo = PhotoRepository(database, context.filesDir)
        val report = runBlocking { repo.report(reportId) } ?: error("report missing")
        val photos = runBlocking { database.photoDao().allPhotosForReport(reportId) }
        assertEquals(300, photos.size)
        val watermarkConfig = ReportPhotoWatermarkConfigJson.decode(report.photoWatermarkConfigJson)
        val placements = photos.associate { it.id to com.fotolapor.poc.report.data.PhotoPlacementJson.decode(it.layoutPlacementJson) }
        val compilation = ReportPreviewCompiler.compile(report, photos, watermarkConfig, placements)
        assertTrue("layout must compile", !compilation.isBlocking)
        val plan = requireNotNull(compilation.plan)
        val placed = plan.pages.flatMap { it.elements }.count { it is com.fotolapor.poc.layout.LayoutElement.Photo }
        assertEquals("all photos must be placed", 300, placed)
        val pdf = File(external, "inspection-300.pdf")
        val photosById = photos.associateBy { it.id }
        val started = System.nanoTime()
        val result = PdfExportEngine.export(context, plan, pdf) { layoutPhoto ->
            photosById[layoutPhoto.id]?.let { photoRepo.exportBitmapForPdf(it, 1200) }
        }
        val seconds = (System.nanoTime() - started) / 1_000_000_000.0
        assertTrue("pdf exists", pdf.isFile && pdf.length() > 0)
        File(external, "inspection-300-info.txt").writeText(
            "photos=300\npages=${result.pageCount}\nbytes=${result.byteCount}\nseconds=%.1f\n".format(seconds),
        )
        assertEquals("page count must match result", plan.pages.size, result.pageCount)
        database.close()
    }

    @Test fun acServiceTemplateProducesBeforeProcessAfterEvidence() {
        val dbName = "ac_service_evidence.db"
        context.deleteDatabase(dbName)
        val database = ReportDatabase.open(context, dbName)
        val repo = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, "ac_service_active"))
        val photoRepo = PhotoRepository(database, context.filesDir)
        val external = File(requireNotNull(context.getExternalFilesDir(null)), "ac-service").apply { mkdirs() }
        external.listFiles()?.forEach { it.delete() }
        val categories = listOf("BEFORE", "PROCESS", "AFTER")
        val captions = listOf("Kondisi sebelum servis", "Proses penggantian filter", "Hasil setelah servis")
        val reportId = runBlocking {
            val project = repo.createProject("Servis AC")
            val template = com.fotolapor.poc.report.BuiltInTemplates.all.first { it.id == "builtin.ac" }
            val created = repo.createDraft(project.id, template, "Servis AC Ruang Server", "2026-11-01", "Budi Santoso", "Ruang Server Lt. 2")
            val dir = File(context.filesDir, "ac-service-photos").apply { mkdirs() }
            categories.forEachIndexed { index, category ->
                val file = File(dir, "photo-${index + 1}.jpg")
                scene(index).compress(Bitmap.CompressFormat.JPEG, 88, file.outputStream())
                val bytes = file.readBytes()
                database.photoDao().insert(
                    PhotoEntity(
                        id = "ac-photo-${index + 1}", reportId = created.id,
                        sourceRelativePath = "ac-service-photos/photo-${index + 1}.jpg", sourceKind = "IMPORT",
                        sourceSha256 = sha256(bytes), mimeType = "image/jpeg", byteSize = bytes.size.toLong(),
                        pixelWidth = 1600, pixelHeight = 1200, captureTimeUtcEpochMs = 1_793_100_000_000L + index,
                        importedAtEpochMs = 1_793_100_000_000L + index, orientationDegrees = 0,
                        sortOrder = index, processingStatus = "SOURCE_SAVED", categoryId = category,
                        caption = captions[index],
                    ),
                )
            }
            created.id
        }
        val createdReport = runBlocking { repo.report(reportId) } ?: error("report missing")
        val acTemplate = com.fotolapor.poc.report.BuiltInTemplates.all.first { it.id == "builtin.ac" }
        val acFields = ReportPreviewCompiler.builtInTemplateDocument(
            template = acTemplate,
            scalarValues = emptyMap(),
        ).formFields
        val fieldValues = mapOf(
            "ac-keluhan" to "AC tidak dingin sejak kemarin, filter berdebu.",
            "ac-tindakan" to "Bersihkan filter, isi freon, dan kencangkan baut panel.",
            "ac-hasil" to "Suhu keluar 16 derajat, arus 4,2 A, tidak ada kebocoran.",
        )
        runBlocking {
            repo.saveReportFieldValues(reportId, createdReport.revision, acFields, fieldValues)
        }
        val report = runBlocking { repo.report(reportId) } ?: error("report missing after fields")
        val storedFieldValues = runBlocking { repo.reportFieldValues(reportId, acFields) }
        val photos = runBlocking { database.photoDao().allPhotosForReport(reportId) }
        val watermarkConfig = ReportPhotoWatermarkConfigJson.decode(report.photoWatermarkConfigJson)
        val placements = photos.associate { it.id to com.fotolapor.poc.report.data.PhotoPlacementJson.decode(it.layoutPlacementJson) }
        val compilation = ReportPreviewCompiler.compile(
            report = report,
            orderedPhotos = photos,
            photoWatermarkConfig = watermarkConfig,
            photoPlacements = placements,
            reportFieldValues = storedFieldValues,
        )
        assertTrue(
            "layout must compile, blocking=${compilation.blockingError}, warnings=" +
                compilation.warnings.joinToString(" | "),
            !compilation.isBlocking,
        )
        val plan = requireNotNull(compilation.plan)
        val renderedTexts = plan.pages.flatMap { it.elements }
            .filterIsInstance<com.fotolapor.poc.layout.LayoutElement.Text>()
            .joinToString(" ") { it.text }
        fieldValues.values.forEach { value ->
            assertTrue("AC field value must reach the PDF: $value", renderedTexts.contains(value))
        }
        val placedCategories = plan.pages.flatMap { it.elements }
            .filterIsInstance<com.fotolapor.poc.layout.LayoutElement.Photo>()
            .mapNotNull { layoutPhoto -> photos.firstOrNull { it.id == layoutPhoto.photo.id }?.categoryId }
        assertEquals("all three categories must appear", categories.toSet(), placedCategories.toSet())
        val pdf = File(external, "ac-service.pdf")
        val photosById = photos.associateBy { it.id }
        val result = PdfExportEngine.export(context, plan, pdf) { layoutPhoto ->
            photosById[layoutPhoto.id]?.let { photoRepo.exportBitmapForPdf(it, 1600) }
        }
        ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                for (page in 0 until renderer.pageCount) {
                    renderer.openPage(page).use { p ->
                        val bmp = Bitmap.createBitmap(p.width, p.height, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        File(external, "page-${page + 1}.png").outputStream().use {
                            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
                        }
                        bmp.recycle()
                    }
                }
            }
        }
        File(external, "ac-info.txt").writeText(
            "pages=${result.pageCount}\nbytes=${result.byteCount}\nphotos=3\ncategories=" + categories.joinToString(","),
        )
        database.close()
    }

    @Test fun salesVisitTemplateUsesHeroAndEvidenceRail() {
        val (database, reportId, external) = makeReport(
            "sales_visit.db", 3, "Kunjungan Toko Sinar", "sales-visit", templateId = "builtin.sales",
        )
        val repo = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, "sales_visit_active"))
        val photoRepo = PhotoRepository(database, context.filesDir)
        val createdReport = runBlocking { repo.report(reportId) } ?: error("report missing")
        val salesTemplate = com.fotolapor.poc.report.BuiltInTemplates.all.first { it.id == "builtin.sales" }
        val salesFields = ReportPreviewCompiler.builtInTemplateDocument(
            template = salesTemplate,
            scalarValues = emptyMap(),
        ).formFields
        val salesValues = mapOf(
            "sales-tujuan" to "Perkenalkan produk baru dan cek stok display.",
            "sales-hasil" to "Toko tertarik, minta penawaran resmi.",
            "sales-tindak-lanjut" to "Kirim penawaran dan jadwalkan kunjungan ulang.",
            "sales-tenggat" to "2026-11-05",
        )
        runBlocking {
            repo.saveReportFieldValues(reportId, createdReport.revision, salesFields, salesValues)
        }
        val report = runBlocking { repo.report(reportId) } ?: error("report missing after fields")
        val storedFieldValues = runBlocking { repo.reportFieldValues(reportId, salesFields) }
        val photos = runBlocking { database.photoDao().allPhotosForReport(reportId) }
        val watermarkConfig = ReportPhotoWatermarkConfigJson.decode(report.photoWatermarkConfigJson)
        val placements = photos.associate { it.id to com.fotolapor.poc.report.data.PhotoPlacementJson.decode(it.layoutPlacementJson) }
        val compilation = ReportPreviewCompiler.compile(
            report = report,
            orderedPhotos = photos,
            photoWatermarkConfig = watermarkConfig,
            photoPlacements = placements,
            reportFieldValues = storedFieldValues,
        )
        assertTrue("layout must compile, blocking=${compilation.blockingError}", !compilation.isBlocking)
        val plan = requireNotNull(compilation.plan)
        val rendered = plan.pages.flatMap { it.elements }
            .filterIsInstance<com.fotolapor.poc.layout.LayoutElement.Text>()
            .joinToString(" ") { it.text }
        salesValues.values.forEach { value ->
            assertTrue("Sales field value must reach the PDF: $value", rendered.contains(value))
        }
        val pdf = File(external, "sales-visit.pdf")
        val photosById = photos.associateBy { it.id }
        val result = PdfExportEngine.export(context, plan, pdf) { layoutPhoto ->
            photosById[layoutPhoto.id]?.let { photoRepo.exportBitmapForPdf(it, 1600) }
        }
        ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                for (page in 0 until renderer.pageCount) {
                    renderer.openPage(page).use { p ->
                        val bmp = Bitmap.createBitmap(p.width, p.height, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        File(external, "page-${page + 1}.png").outputStream().use {
                            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
                        }
                        bmp.recycle()
                    }
                }
            }
        }
        File(external, "sales-info.txt").writeText("pages=${result.pageCount}\nbytes=${result.byteCount}\nphotos=3")
        database.close()
    }

    @Test fun constructionProgressTemplateShowsPeriodMetadataAndEvidence() {
        val (database, reportId, external) = makeReport(
            "project_progress.db", 3, "Progres Gedung B", "project-progress", templateId = "builtin.progress",
        )
        val repo = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, "project_progress_active"))
        val photoRepo = PhotoRepository(database, context.filesDir)
        val createdReport = runBlocking { repo.report(reportId) } ?: error("report missing")
        val progressTemplate = com.fotolapor.poc.report.BuiltInTemplates.all.first { it.id == "builtin.progress" }
        val progressFields = ReportPreviewCompiler.builtInTemplateDocument(
            template = progressTemplate,
            scalarValues = emptyMap(),
        ).formFields
        val progressValues = mapOf(
            "progress-area" to "Zona B - struktur lantai 2",
            "progress-capaian" to "Pengecoran pelat selesai 80 persen.",
            "progress-kendala" to "Material besi terlambat dua hari.",
            "progress-rencana" to "Lanjutkan pengecoran dan inspeksi mutu.",
        )
        runBlocking {
            repo.saveReportFieldValues(reportId, createdReport.revision, progressFields, progressValues)
        }
        val report = runBlocking { repo.report(reportId) } ?: error("report missing after fields")
        val storedFieldValues = runBlocking { repo.reportFieldValues(reportId, progressFields) }
        val photos = runBlocking { database.photoDao().allPhotosForReport(reportId) }
        val watermarkConfig = ReportPhotoWatermarkConfigJson.decode(report.photoWatermarkConfigJson)
        val placements = photos.associate { it.id to com.fotolapor.poc.report.data.PhotoPlacementJson.decode(it.layoutPlacementJson) }
        val compilation = ReportPreviewCompiler.compile(
            report = report,
            orderedPhotos = photos,
            photoWatermarkConfig = watermarkConfig,
            photoPlacements = placements,
            reportFieldValues = storedFieldValues,
        )
        assertTrue("layout must compile, blocking=${compilation.blockingError}", !compilation.isBlocking)
        val plan = requireNotNull(compilation.plan)
        val labels = plan.pages.flatMap { it.elements }
            .filterIsInstance<com.fotolapor.poc.layout.LayoutElement.Text>()
            .joinToString(" ") { it.text }
        listOf("PERIODE & PENANGGUNG JAWAB", "DOKUMENTASI PROGRES").forEach { label ->
            assertTrue("missing section: $label", labels.contains(label))
        }
        progressValues.values.forEach { value ->
            assertTrue("Progress field value must reach the PDF: $value", labels.contains(value))
        }
        val pdf = File(external, "project-progress.pdf")
        val photosById = photos.associateBy { it.id }
        PdfExportEngine.export(context, plan, pdf) { layoutPhoto ->
            photosById[layoutPhoto.id]?.let { photoRepo.exportBitmapForPdf(it, 1600) }
        }
        ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                for (page in 0 until renderer.pageCount) {
                    renderer.openPage(page).use { p ->
                        val bmp = Bitmap.createBitmap(p.width, p.height, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        File(external, "page-${page + 1}.png").outputStream().use {
                            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
                        }
                        bmp.recycle()
                    }
                }
            }
        }
        File(external, "progress-info.txt").writeText("pages=${plan.pages.size}\nphotos=3")
        database.close()
    }

    @Test fun everyBuiltInTemplateKeepsFooterPhotosAndInkWithinGoldenRanges() {
        val cases = listOf(
            "builtin.inspection" to "Inspection",
            "builtin.ac" to "Ac",
            "builtin.sales" to "Sales",
            "builtin.progress" to "Progress",
        )
        val summary = StringBuilder()
        cases.forEach { (templateId, label) ->
            val dirName = "golden-" + label.lowercase()
            val (database, reportId, external) = makeReport(
                "${label}Golden.db", 3, "Golden $label", dirName, templateId = templateId,
            )
            val repo = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, "${label}GoldenActive"))
            val photoRepo = PhotoRepository(database, context.filesDir)
            val report = runBlocking { repo.report(reportId) } ?: error("report missing")
            val photos = runBlocking { database.photoDao().allPhotosForReport(reportId) }
            val watermarkConfig = ReportPhotoWatermarkConfigJson.decode(report.photoWatermarkConfigJson)
            val placements = photos.associate { it.id to com.fotolapor.poc.report.data.PhotoPlacementJson.decode(it.layoutPlacementJson) }
            val compilation = ReportPreviewCompiler.compile(report, photos, watermarkConfig, placements)
            assertTrue("$label layout must compile, blocking=${compilation.blockingError}", !compilation.isBlocking)
            val plan = requireNotNull(compilation.plan)
            val placedPhotos = plan.pages.flatMap { it.elements }
                .filterIsInstance<com.fotolapor.poc.layout.LayoutElement.Photo>()
            assertEquals("$label must place every photo", 3, placedPhotos.size)
            plan.pages.forEachIndexed { index, page ->
                assertTrue(
                    "$label page ${index + 1} footer band must sit inside the page",
                    page.footer.top > page.heightPoints - 120f && page.footer.bottom <= page.heightPoints,
                )
            }
            val pdf = File(external, "$dirName.pdf")
            val photosById = photos.associateBy { it.id }
            PdfExportEngine.export(context, plan, pdf) { layoutPhoto ->
                photosById[layoutPhoto.id]?.let { photoRepo.exportBitmapForPdf(it, 1400) }
            }
            var previewInk = 0.0
            val pdfInks = mutableListOf<Double>()
            ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    for (page in 0 until renderer.pageCount) {
                        renderer.openPage(page).use { p ->
                            val bmp = Bitmap.createBitmap(p.width, p.height, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(Color.WHITE)
                            p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            var ink = 0
                            var total = 0
                            for (y in 0 until bmp.height step 4) for (x in 0 until bmp.width step 4) {
                                total++
                                if (Color.red(bmp.getPixel(x, y)) < 245) ink++
                            }
                            pdfInks += ink.toDouble() / total
                            File(external, "page-${page + 1}.png").outputStream().use {
                                bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
                            }
                            bmp.recycle()
                        }
                    }
                }
            }
            pdfInks.forEachIndexed { index, ink ->
                assertTrue("$label page ${index + 1} ink too sparse: $ink", ink > 0.02)
                assertTrue("$label page ${index + 1} ink too dense: $ink", ink < 0.65)
            }
            val base = BitmapFactory.decodeFile(File(external, "page-1.png").absolutePath)
            val preview = Bitmap.createBitmap(base.width, base.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(preview)
            canvas.drawColor(Color.WHITE)
            val bitmaps = photos.associate { it.id to photoRepo.exportBitmapForPdf(it, 1400) }
            com.fotolapor.poc.TemplatePagePreviewRenderer.draw(
                canvas = canvas,
                page = plan.pages.first(),
                scaleX = base.width / plan.pages.first().widthPoints,
                scaleY = base.height / plan.pages.first().heightPoints,
                previewImages = emptyMap(),
                photoBitmaps = bitmaps,
            )
            var previewCount = 0
            var previewTotal = 0
            for (y in 0 until preview.height step 4) for (x in 0 until preview.width step 4) {
                previewTotal++
                if (Color.red(preview.getPixel(x, y)) < 245) previewCount++
            }
            previewInk = previewCount.toDouble() / previewTotal
            File(external, "preview-page-1.png").outputStream().use {
                preview.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            val parityDiff = kotlin.math.abs(pdfInks.first() - previewInk)
            assertTrue("$label preview/PDF parity drift $parityDiff", parityDiff < 0.08)
            summary.append("$label pages=${pdfInks.size} ink=${pdfInks.joinToString(",") { "%.3f".format(it) }} ")
                .append("parity=%.3f\n".format(parityDiff))
            base.recycle(); preview.recycle(); bitmaps.values.forEach { it.recycle() }
            database.close()
        }
        File(requireNotNull(context.getExternalFilesDir(null)), "golden-summary.txt").writeText(summary.toString())
    }

    @Test fun quickTimelineCustomTemplateReachesPdfWithDatedGroups() {
        val document = com.fotolapor.poc.template.QuickTemplateSchemaCompiler.createDocument(
            com.fotolapor.poc.template.QuickTemplateDraft(
                documentTitle = "PROGRES TIMELINE UI",
                photoMode = com.fotolapor.poc.template.QuickTemplatePhotoMode.TIMELINE,
                photoColumns = 2,
            ),
        )
        val timelineStoreDir = File(context.filesDir, "templates-test-timeline")
        timelineStoreDir.deleteRecursively()
        timelineStoreDir.mkdirs()
        val templateStore = com.fotolapor.poc.template.TemplateDocumentStore(timelineStoreDir)
        val savedTemplate = templateStore.save("Timeline UI Test", document)
        val stored = com.fotolapor.poc.template.StoredTemplateRevision(
            metadata = savedTemplate,
            document = templateStore.load(savedTemplate.id),
        )
        val dbName = "custom_timeline.db"
        context.deleteDatabase(dbName)
        val database = ReportDatabase.open(context, dbName)
        val repo = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, "custom_timeline_active"))
        val photoRepo = PhotoRepository(database, context.filesDir)
        val external = File(requireNotNull(context.getExternalFilesDir(null)), "custom-timeline").apply { mkdirs() }
        external.listFiles()?.forEach { it.delete() }
        val captureDates = listOf("2026-10-29", "2026-10-30", "2026-10-30")
        val reportId = runBlocking {
            val project = repo.createProject("Timeline UI")
            val created = repo.createDraft(
                projectId = project.id,
                template = com.fotolapor.poc.report.data.ReportTemplateSnapshot(
                    id = stored.metadata.id,
                    name = stored.metadata.name,
                    schemaVersion = stored.metadata.schemaVersion,
                    contentRevision = stored.metadata.contentRevision,
                    definitionSha256 = savedTemplate.contentSha256,
                    photoWatermarkDefaults = document.photoWatermarkDefaults,
                ),
                title = "Progres Timeline UI",
                jobDate = "2026-10-31",
                staffName = "Budi Santoso",
                locationText = "Gudang E",
            )
            val dir = File(context.filesDir, "custom-timeline-photos").apply { mkdirs() }
            captureDates.forEachIndexed { index, date ->
                val file = File(dir, "photo-${index + 1}.jpg")
                scene(index).compress(Bitmap.CompressFormat.JPEG, 88, file.outputStream())
                val bytes = file.readBytes()
                database.photoDao().insert(
                    PhotoEntity(
                        id = "timeline-photo-${index + 1}", reportId = created.id,
                        sourceRelativePath = "custom-timeline-photos/photo-${index + 1}.jpg", sourceKind = "IMPORT",
                        sourceSha256 = sha256(bytes), mimeType = "image/jpeg", byteSize = bytes.size.toLong(),
                        pixelWidth = 1600, pixelHeight = 1200,
                        captureTimeUtcEpochMs = 1_793_000_000_000L + index * 86_400_000L,
                        importedAtEpochMs = 1_793_000_000_000L + index, orientationDegrees = 0,
                        sortOrder = index, processingStatus = "SOURCE_SAVED", categoryId = "ALL",
                        caption = "Foto $date",
                    ),
                )
            }
            created.id
        }
        val report = runBlocking { repo.report(reportId) } ?: error("report missing")
        val photos = runBlocking { database.photoDao().allPhotosForReport(reportId) }
        val watermarkConfig = ReportPhotoWatermarkConfigJson.decode(report.photoWatermarkConfigJson)
        val placements = photos.associate { it.id to com.fotolapor.poc.report.data.PhotoPlacementJson.decode(it.layoutPlacementJson) }
        val compilation = ReportPreviewCompiler.compile(
            report = report,
            orderedPhotos = photos,
            photoWatermarkConfig = watermarkConfig,
            photoPlacements = placements,
            customTemplate = stored,
        )
        assertTrue("layout must compile, blocking=${compilation.blockingError}", !compilation.isBlocking)
        val plan = requireNotNull(compilation.plan)
        val labels = plan.pages.flatMap { it.elements }
            .filterIsInstance<com.fotolapor.poc.layout.LayoutElement.Text>()
            .joinToString(" ") { it.text }
        assertTrue("timeline must date the first capture group", labels.contains("TANGGAL 2026-10-26"))
        assertTrue("timeline must date the second capture group", labels.contains("TANGGAL 2026-10-27"))
        val pdf = File(external, "custom-timeline.pdf")
        val photosById = photos.associateBy { it.id }
        val result = PdfExportEngine.export(context, plan, pdf) { layoutPhoto ->
            photosById[layoutPhoto.id]?.let { photoRepo.exportBitmapForPdf(it, 1600) }
        }
        ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                for (page in 0 until renderer.pageCount) {
                    renderer.openPage(page).use { p ->
                        val bmp = Bitmap.createBitmap(p.width, p.height, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        File(external, "page-${page + 1}.png").outputStream().use {
                            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
                        }
                        bmp.recycle()
                    }
                }
            }
        }
        File(external, "custom-timeline-info.txt").writeText(
            "pages=${result.pageCount}\nbytes=${result.byteCount}\nphotos=3\ndates=" + captureDates.joinToString(","),
        )
        database.close()
    }

    @Test fun quickBeforeAfterCustomTemplateReachesPdfAsSideBySidePair() {
        val document = com.fotolapor.poc.template.QuickTemplateSchemaCompiler.createDocument(
            com.fotolapor.poc.template.QuickTemplateDraft(
                documentTitle = "SERVIS PAIR UI",
                photoMode = com.fotolapor.poc.template.QuickTemplatePhotoMode.BEFORE_AFTER,
            ),
        )
        val storeDir = File(context.filesDir, "templates-test-pair")
        storeDir.deleteRecursively()
        storeDir.mkdirs()
        val store = com.fotolapor.poc.template.TemplateDocumentStore(storeDir)
        val savedTemplate = store.save("Pair UI Test", document)
        val stored = com.fotolapor.poc.template.StoredTemplateRevision(savedTemplate, store.load(savedTemplate.id))
        val dbName = "custom_pair.db"
        context.deleteDatabase(dbName)
        val database = ReportDatabase.open(context, dbName)
        val repo = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, "custom_pair_active"))
        val photoRepo = PhotoRepository(database, context.filesDir)
        val external = File(requireNotNull(context.getExternalFilesDir(null)), "custom-pair").apply { mkdirs() }
        external.listFiles()?.forEach { it.delete() }
        val categories = listOf("BEFORE", "AFTER")
        val reportId = runBlocking {
            val project = repo.createProject("Servis Pair")
            val created = repo.createDraft(
                projectId = project.id,
                template = com.fotolapor.poc.report.data.ReportTemplateSnapshot(
                    id = stored.metadata.id,
                    name = stored.metadata.name,
                    schemaVersion = stored.metadata.schemaVersion,
                    contentRevision = stored.metadata.contentRevision,
                    definitionSha256 = stored.metadata.contentSha256,
                    photoWatermarkDefaults = document.photoWatermarkDefaults,
                ),
                title = "Servis Pair UI",
                jobDate = "2026-10-31",
                staffName = "Budi Santoso",
                locationText = "Ruang Server",
            )
            val dir = File(context.filesDir, "custom-pair-photos").apply { mkdirs() }
            categories.forEachIndexed { index, category ->
                val file = File(dir, "photo-${index + 1}.jpg")
                scene(index).compress(Bitmap.CompressFormat.JPEG, 88, file.outputStream())
                val bytes = file.readBytes()
                database.photoDao().insert(
                    PhotoEntity(
                        id = "pair-photo-${index + 1}", reportId = created.id,
                        sourceRelativePath = "custom-pair-photos/photo-${index + 1}.jpg", sourceKind = "IMPORT",
                        sourceSha256 = sha256(bytes), mimeType = "image/jpeg", byteSize = bytes.size.toLong(),
                        pixelWidth = 1600, pixelHeight = 1200, captureTimeUtcEpochMs = 1_793_000_000_000L + index,
                        importedAtEpochMs = 1_793_000_000_000L + index, orientationDegrees = 0,
                        sortOrder = index, processingStatus = "SOURCE_SAVED", categoryId = category,
                        caption = if (category == "BEFORE") "Sebelum servis" else "Sesudah servis",
                    ),
                )
            }
            created.id
        }
        val report = runBlocking { repo.report(reportId) } ?: error("report missing")
        val photos = runBlocking { database.photoDao().allPhotosForReport(reportId) }
        val watermarkConfig = ReportPhotoWatermarkConfigJson.decode(report.photoWatermarkConfigJson)
        val placements = photos.associate { it.id to com.fotolapor.poc.report.data.PhotoPlacementJson.decode(it.layoutPlacementJson) }
        val compilation = ReportPreviewCompiler.compile(
            report = report,
            orderedPhotos = photos,
            photoWatermarkConfig = watermarkConfig,
            photoPlacements = placements,
            customTemplate = stored,
        )
        assertTrue("layout must compile, blocking=${compilation.blockingError}", !compilation.isBlocking)
        val plan = requireNotNull(compilation.plan)
        val labels = plan.pages.flatMap { it.elements }
            .filterIsInstance<com.fotolapor.poc.layout.LayoutElement.Text>()
            .joinToString(" ") { it.text }
        assertTrue(labels.contains("SEBELUM"))
        assertTrue(labels.contains("SESUDAH"))
        val pairPhotos = plan.pages.flatMap { it.elements }
            .filterIsInstance<com.fotolapor.poc.layout.LayoutElement.Photo>()
        assertEquals(2, pairPhotos.size)
        assertEquals(
            "pair cells must share one row",
            pairPhotos.map { it.bounds.top }.distinct().size,
            1,
        )
        val pdf = File(external, "custom-pair.pdf")
        val photosById = photos.associateBy { it.id }
        val result = PdfExportEngine.export(context, plan, pdf) { layoutPhoto ->
            photosById[layoutPhoto.id]?.let { photoRepo.exportBitmapForPdf(it, 1600) }
        }
        ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                for (page in 0 until renderer.pageCount) {
                    renderer.openPage(page).use { p ->
                        val bmp = Bitmap.createBitmap(p.width, p.height, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        File(external, "page-${page + 1}.png").outputStream().use {
                            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
                        }
                        bmp.recycle()
                    }
                }
            }
        }
        File(external, "custom-pair-info.txt").writeText("pages=${result.pageCount}\nbytes=${result.byteCount}\nphotos=2")
        database.close()
    }

    @Test fun acServiceMultiplePairsReachPdfWithNumberedRows() {
        val dbName = "ac_multi_pair.db"
        context.deleteDatabase(dbName)
        val database = ReportDatabase.open(context, dbName)
        val repo = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, "ac_multi_pair_active"))
        val photoRepo = PhotoRepository(database, context.filesDir)
        val external = File(requireNotNull(context.getExternalFilesDir(null)), "ac-multi-pair").apply { mkdirs() }
        external.listFiles()?.forEach { it.delete() }
        val categories = listOf("BEFORE", "BEFORE", "AFTER", "AFTER", "PROCESS")
        val reportId = runBlocking {
            val project = repo.createProject("Servis Multi Pair")
            val template = com.fotolapor.poc.report.BuiltInTemplates.all.first { it.id == "builtin.ac" }
            val created = repo.createDraft(project.id, template, "Servis Dua Unit", "2026-11-01", "Budi Santoso", "Ruang Server")
            val dir = File(context.filesDir, "ac-multi-photos").apply { mkdirs() }
            categories.forEachIndexed { index, category ->
                val file = File(dir, "photo-${index + 1}.jpg")
                scene(index).compress(Bitmap.CompressFormat.JPEG, 88, file.outputStream())
                val bytes = file.readBytes()
                database.photoDao().insert(
                    PhotoEntity(
                        id = "ac-multi-${index + 1}", reportId = created.id,
                        sourceRelativePath = "ac-multi-photos/photo-${index + 1}.jpg", sourceKind = "IMPORT",
                        sourceSha256 = sha256(bytes), mimeType = "image/jpeg", byteSize = bytes.size.toLong(),
                        pixelWidth = 1600, pixelHeight = 1200, captureTimeUtcEpochMs = 1_793_100_000_000L + index,
                        importedAtEpochMs = 1_793_100_000_000L + index, orientationDegrees = 0,
                        sortOrder = index, processingStatus = "SOURCE_SAVED", categoryId = category,
                        caption = "Foto ${category.lowercase()} ${index + 1}",
                    ),
                )
            }
            created.id
        }
        val report = runBlocking { repo.report(reportId) } ?: error("report missing")
        val photos = runBlocking { database.photoDao().allPhotosForReport(reportId) }
        val watermarkConfig = ReportPhotoWatermarkConfigJson.decode(report.photoWatermarkConfigJson)
        val placements = photos.associate { it.id to com.fotolapor.poc.report.data.PhotoPlacementJson.decode(it.layoutPlacementJson) }
        val compilation = ReportPreviewCompiler.compile(report, photos, watermarkConfig, placements)
        assertTrue("layout must compile, blocking=${compilation.blockingError}", !compilation.isBlocking)
        val plan = requireNotNull(compilation.plan)
        val rendered = plan.pages.flatMap { it.elements }
            .filterIsInstance<com.fotolapor.poc.layout.LayoutElement.Text>()
            .joinToString(" ") { it.text }
        assertTrue(rendered.contains("PASANGAN 1"))
        assertTrue(rendered.contains("PASANGAN 2"))
        assertEquals(
            5,
            plan.pages.flatMap { it.elements }
                .filterIsInstance<com.fotolapor.poc.layout.LayoutElement.Photo>().size,
        )
        val pdf = File(external, "ac-multi-pair.pdf")
        val photosById = photos.associateBy { it.id }
        val result = PdfExportEngine.export(context, plan, pdf) { layoutPhoto ->
            photosById[layoutPhoto.id]?.let { photoRepo.exportBitmapForPdf(it, 1600) }
        }
        ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                for (page in 0 until renderer.pageCount) {
                    renderer.openPage(page).use { p ->
                        val bmp = Bitmap.createBitmap(p.width, p.height, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        File(external, "page-${page + 1}.png").outputStream().use {
                            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
                        }
                        bmp.recycle()
                    }
                }
            }
        }
        File(external, "ac-multi-info.txt").writeText("pages=${result.pageCount}\nbytes=${result.byteCount}\nphotos=5")
        database.close()
    }

    @Test fun warehouseInspectionFindingsReachPdfWithSeverity() {
        val (database, reportId, external) = makeReport(
            "inspection_findings.db", 3, "Inspeksi Temuan", "inspection-findings",
        )
        val repo = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, "inspection_findings_active"))
        val photoRepo = PhotoRepository(database, context.filesDir)
        val createdReport = runBlocking { repo.report(reportId) } ?: error("report missing")
        val template = com.fotolapor.poc.report.BuiltInTemplates.all.first { it.id == "builtin.inspection" }
        val fields = ReportPreviewCompiler.builtInTemplateDocument(template, emptyMap()).formFields
        val repeatable = fields.first { it.fieldId == "inspection-findings" }
        val rowsDraft = com.fotolapor.poc.report.data.ReportFieldValueCodec.encodeRepeatableRowsDraft(
            repeatable,
            listOf(
                listOf("F-001", "Rak baris B", "Kaki rak longgar", "Mayor", "Kencangkan kaki rak"),
                listOf("F-002", "Jalur evakuasi", "Palet menutup jalur", "Kritis", "Pindahkan palet"),
            ),
        )
        val findingsJson = com.fotolapor.poc.report.data.ReportFieldValueCodec.encode(repeatable, rowsDraft).second
        val values = mapOf(
            "inspection-findings" to findingsJson,
            "inspection-ref" to "F-001",
            "inspection-area" to "Rak baris B",
            "inspection-temuan" to "Kaki rak longgar dan palet menutup jalur evakuasi.",
            "inspection-severity" to "major",
            "inspection-tindakan" to "Kencangkan kaki rak, pindahkan palet, inspeksi ulang.",
        )
        runBlocking { repo.saveReportFieldValues(reportId, createdReport.revision, fields, values) }
        val report = runBlocking { repo.report(reportId) } ?: error("report missing after fields")
        val stored = runBlocking { repo.reportFieldValues(reportId, fields) }
        val photos = runBlocking { database.photoDao().allPhotosForReport(reportId) }
        val watermarkConfig = ReportPhotoWatermarkConfigJson.decode(report.photoWatermarkConfigJson)
        val placements = photos.associate { it.id to com.fotolapor.poc.report.data.PhotoPlacementJson.decode(it.layoutPlacementJson) }
        val compilation = ReportPreviewCompiler.compile(
            report = report,
            orderedPhotos = photos,
            photoWatermarkConfig = watermarkConfig,
            photoPlacements = placements,
            reportFieldValues = stored,
        )
        assertTrue("layout must compile, blocking=${compilation.blockingError}", !compilation.isBlocking)
        val plan = requireNotNull(compilation.plan)
        val rendered = plan.pages.flatMap { it.elements }
            .filterIsInstance<com.fotolapor.poc.layout.LayoutElement.Text>()
            .joinToString(" ") { it.text }
        assertTrue(rendered.contains("F-001"))
        assertTrue(rendered.contains("F-002"))
        assertTrue(rendered.contains("Palet menutup jalur"))
        assertTrue(rendered.contains("Rak baris B"))
        assertTrue(rendered.contains("Mayor"))
        assertTrue(rendered.contains("Kencangkan kaki rak"))
        val pdf = File(external, "inspection-findings.pdf")
        val photosById = photos.associateBy { it.id }
        val result = PdfExportEngine.export(context, plan, pdf) { layoutPhoto ->
            photosById[layoutPhoto.id]?.let { photoRepo.exportBitmapForPdf(it, 1600) }
        }
        ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                for (page in 0 until renderer.pageCount) {
                    renderer.openPage(page).use { p ->
                        val bmp = Bitmap.createBitmap(p.width, p.height, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        File(external, "page-${page + 1}.png").outputStream().use {
                            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
                        }
                        bmp.recycle()
                    }
                }
            }
        }
        File(external, "inspection-findings-info.txt").writeText("pages=${result.pageCount}\nbytes=${result.byteCount}\nphotos=3")
        database.close()
    }

    @Test fun explicitPairIdsSurviveReorderRestartAndReachPdf() {
        val dbName = "pairid_evidence.db"
        context.deleteDatabase(dbName)
        var database = ReportDatabase.open(context, dbName)
        var repo = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, "pairid_active"))
        var photoRepo = PhotoRepository(database, context.filesDir)
        val external = File(requireNotNull(context.getExternalFilesDir(null)), "pairid").apply { mkdirs() }
        external.listFiles()?.forEach { it.delete() }
        val order = listOf("before-1", "after-2", "before-2", "after-1", "process-1")
        val category = mapOf(
            "before-1" to "BEFORE", "before-2" to "BEFORE",
            "after-1" to "AFTER", "after-2" to "AFTER", "process-1" to "PROCESS",
        )
        val reportId = runBlocking {
            val project = repo.createProject("PairId")
            val template = com.fotolapor.poc.report.BuiltInTemplates.all.first { it.id == "builtin.ac" }
            val created = repo.createDraft(project.id, template, "PairId Stability", "2026-11-01", "Budi Santoso", "Ruang Server")
            val dir = File(context.filesDir, "pairid-photos").apply { mkdirs() }
            order.forEachIndexed { index, photoId ->
                val file = File(dir, "$photoId.jpg")
                scene(index).compress(Bitmap.CompressFormat.JPEG, 88, file.outputStream())
                val bytes = file.readBytes()
                database.photoDao().insert(
                    PhotoEntity(
                        id = photoId, reportId = created.id,
                        sourceRelativePath = "pairid-photos/$photoId.jpg", sourceKind = "IMPORT",
                        sourceSha256 = sha256(bytes), mimeType = "image/jpeg", byteSize = bytes.size.toLong(),
                        pixelWidth = 1600, pixelHeight = 1200, captureTimeUtcEpochMs = 1_793_000_000_000L + index,
                        importedAtEpochMs = 1_793_000_000_000L + index, orientationDegrees = 0,
                        sortOrder = index, processingStatus = "SOURCE_SAVED", categoryId = category.getValue(photoId),
                        caption = photoId,
                    ),
                )
            }
            photoRepo.pairPhotos(created.id, "before-1", "after-1")
            photoRepo.pairPhotos(created.id, "before-2", "after-2")
            photoRepo.reorderPhotos(created.id, order.reversed())
            created.id
        }
        database.close()
        database = ReportDatabase.open(context, dbName)
        repo = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, "pairid_active"))
        photoRepo = PhotoRepository(database, context.filesDir)
        val photosAfterRestart = runBlocking { database.photoDao().allPhotosForReport(reportId) }
        val paired = photosAfterRestart.filter { it.pairId != null }
        assertEquals(4, paired.size)
        val byPair = paired.groupBy { it.pairId }
        assertEquals(2, byPair.size)
        assertTrue(byPair.values.all { group -> group.map { it.categoryId }.toSet() == setOf("BEFORE", "AFTER") })
        val report = runBlocking { repo.report(reportId) } ?: error("report missing")
        val watermarkConfig = ReportPhotoWatermarkConfigJson.decode(report.photoWatermarkConfigJson)
        val placements = photosAfterRestart.associate { it.id to com.fotolapor.poc.report.data.PhotoPlacementJson.decode(it.layoutPlacementJson) }
        val compilation = ReportPreviewCompiler.compile(report, photosAfterRestart, watermarkConfig, placements)
        assertTrue("layout must compile", !compilation.isBlocking)
        val plan = requireNotNull(compilation.plan)
        val photoElements = plan.pages.flatMap { it.elements }
            .filterIsInstance<com.fotolapor.poc.layout.LayoutElement.Photo>()
        assertEquals(5, photoElements.size)
        val rows = photoElements.groupBy { it.bounds.top }.values
        val pairRows = rows.filter { row -> row.size == 2 }
        assertEquals(2, pairRows.size)
        pairRows.forEach { row ->
            assertEquals(setOf("BEFORE", "AFTER"), row.map { it.photo.sourceCategoryId }.toSet())
        }
        assertTrue(rows.any { row -> row.size == 1 && row.single().photo.sourceCategoryId == "PROCESS" })
        val launchedBefore = photoElements.first { it.photo.caption == "before-1" }
        val pairedAfter = photoElements.first { it.bounds.top == launchedBefore.bounds.top && it.photo.caption != "before-1" }
        assertEquals("after-1", pairedAfter.photo.caption)
        val pdf = File(external, "pairid.pdf")
        val photosById = photosAfterRestart.associateBy { it.id }
        val result = PdfExportEngine.export(context, plan, pdf) { layoutPhoto ->
            photosById[layoutPhoto.id]?.let { photoRepo.exportBitmapForPdf(it, 1600) }
        }
        ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
            PdfRenderer(descriptor).use { renderer ->
                for (page in 0 until renderer.pageCount) {
                    renderer.openPage(page).use { p ->
                        val bmp = Bitmap.createBitmap(p.width, p.height, Bitmap.Config.ARGB_8888)
                        bmp.eraseColor(Color.WHITE)
                        p.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        File(external, "page-${page + 1}.png").outputStream().use {
                            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
                        }
                        bmp.recycle()
                    }
                }
            }
        }
        runBlocking { photoRepo.unpairPhotos(reportId, "before-1") }
        val afterUnpair = runBlocking { database.photoDao().allPhotosForReport(reportId) }
        assertEquals(3, afterUnpair.count { it.pairId == null })
        assertEquals(2, afterUnpair.count { it.pairId != null })
        File(external, "pairid-info.txt").writeText(
            "pages=${result.pageCount}\nbytes=${result.byteCount}\npairs=2\nphotos=5\n" +
                "reorder=reversed\nrestart=verified\nunpair=verified",
        )
        database.close()
    }
}
