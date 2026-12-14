package com.fotolapor.poc.report

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.PhotoFitMode
import com.fotolapor.poc.report.data.PhotoPlacementJson
import com.fotolapor.poc.report.data.PhotoPlacementV1
import com.fotolapor.poc.report.data.PhotoRepository
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportDraft
import com.fotolapor.poc.report.data.ReportRepository
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigJson
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ProductPdfExportJobInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test
    fun persistedSnapshotAndRetryKeepPinnedReportInputsAndLayout() {
        val reportId = "story19-${UUID.randomUUID()}"
        val template = BuiltInTemplates.all.first()
        val watermark = ReportPhotoWatermarkConfigV1(
            includeDate = true,
            includeTime = true,
            includeJob = true,
            includeNote = true,
            customNote = "Catatan beku",
        )
        val report = report(reportId, template, watermark).copy(
            notes = "Catatan laporan beku",
            projectId = "project-for-snapshot",
        )
        val placements = listOf(
            PhotoPlacementV1(PhotoFitMode.COVER, focalX = 6_400, focalY = 4_100, zoomPermille = 1_250),
            PhotoPlacementV1(),
        )
        val photos = listOf(
            photo(reportId, "photo-2", 1, placements[0]),
            photo(reportId, "photo-1", 0, placements[1]),
        )
        val fieldValues = mapOf("field.finding" to "Retak kecil di rak.")
        val compilation = compile(report, photos, watermark, fieldValues)
        val snapshot = ProductPdfExportRequestSnapshot.capture(
            report = report,
            compilation = compilation,
            orderedPhotoSources = photos,
            acceptedWarningIds = compilation.warnings.map { it.id },
            maxImageEdgePixels = PdfImageQuality.HIGH.maxImageEdgePixels,
        )
        val directory = File(context.cacheDir, "story19-snapshot-${UUID.randomUUID()}")
        val firstStore = ProductPdfExportJobStore(directory)
        val jobId = UUID.randomUUID().toString()
        val snapshotHash = firstStore.saveSnapshot(jobId, snapshot)
        val firstAttemptId = UUID.randomUUID().toString()
        val pointer = ProductPdfExportJobPointer(
            reportId = reportId,
            jobId = jobId,
            snapshotSha256 = snapshotHash,
            attemptId = firstAttemptId,
            databaseName = "story19-test.db",
        )
        firstStore.savePointer(pointer)

        val changedLiveReport = report.copy(title = "Judul sesudah antre")
        val changedLivePhotos = photos.reversed()
        assertNotEquals(compilation.snapshot.scalarValues["JUDUL"], changedLiveReport.title)
        assertNotEquals(photos.map { it.id }, changedLivePhotos.map { it.id })

        val reloadedStore = ProductPdfExportJobStore(directory)
        val restored = reloadedStore.loadSnapshot(jobId, snapshotHash)
        val rebuilt = restored.compile()
        val nextPointer = reloadedStore.retryPointer(pointer, UUID.randomUUID().toString())

        assertEquals(report, restored.report)
        assertEquals(PdfImageQuality.HIGH.maxImageEdgePixels, restored.maxImageEdgePixels)
        assertEquals("Catatan laporan beku", restored.report.notes)
        assertEquals("Catatan laporan beku", rebuilt.snapshot.scalarValues["CATATAN"])
        assertEquals(fieldValues, restored.reportFieldValues)
        assertEquals(fieldValues, rebuilt.snapshot.reportFieldValues)
        assertEquals(compilation.plan?.pages, rebuilt.plan?.pages)
        assertEquals(
            compilation.plan?.reportWatermarkSnapshot?.config,
            rebuilt.plan?.reportWatermarkSnapshot?.config,
        )
        assertEquals(snapshotHash, nextPointer.snapshotSha256)
        assertEquals(jobId, nextPointer.jobId)
        assertNotEquals(firstAttemptId, nextPointer.attemptId)
        assertEquals(nextPointer, reloadedStore.loadPointer(reportId))

        // A retry must keep the original before/after group as well as sort order.
        val pairId = UUID.randomUUID().toString()
        val paired = snapshot.copy(orderedPhotoSources = photos.map { it.copy(pairId = pairId) })
        val pairedJob = UUID.randomUUID().toString()
        val pairedDigest = firstStore.saveSnapshot(pairedJob, paired)
        assertEquals(paired, reloadedStore.loadSnapshot(pairedJob, pairedDigest))

        directory.deleteRecursively()
    }

    @Test
    fun legacySchemaOneAndTwoSnapshotsRemainLoadable() {
        val reportId = "story19-${UUID.randomUUID()}"
        val template = BuiltInTemplates.all.first()
        val watermark = ReportPhotoWatermarkConfigV1()
        val report = report(reportId, template, watermark)
        val photos = listOf(photo(reportId, "legacy-photo", 0, PhotoPlacementV1()))
        val compilation = compile(report, photos, watermark)
        val snapshot = ProductPdfExportRequestSnapshot.capture(
            report,
            compilation,
            photos,
            compilation.warnings.map { it.id },
        )
        val directory = File(context.cacheDir, "story19-legacy-snapshot-${UUID.randomUUID()}")
        val store = ProductPdfExportJobStore(directory)
        val jobId = UUID.randomUUID().toString()
        store.saveSnapshot(jobId, snapshot)
        assertEquals(listOf(jobId), store.snapshotJobIdsForReport(reportId))
        val snapshotFile = File(directory, "snapshots/$jobId.json")
        val envelope = JSONObject(snapshotFile.readText(Charsets.UTF_8))
        val payload = JSONObject(envelope.getString("payload"))
        payload.put("schemaVersion", 1)
        payload.getJSONObject("report").remove("notes")
        payload.getJSONObject("report").remove("projectId")
        // v7 introduced autoLaporJson. Even an empty value is an extra key on v1/v2.
        payload.getJSONObject("report").remove("autoLaporJson")
        assertEquals(22, payload.getJSONObject("report").length())
        payload.remove("maxImageEdgePixels")
        payload.remove("reportFieldValues")
        val legacyPayload = payload.toString()
        val digest = sha256(legacyPayload.toByteArray(Charsets.UTF_8))
        snapshotFile.writeText(
            JSONObject()
                .put("schema", 1)
                .put("sha256", digest)
                .put("payload", legacyPayload)
                .toString(),
            Charsets.UTF_8,
        )

        try {
            val schemaOneBytes = snapshotFile.readBytes()
            val restored = store.loadSnapshot(jobId, digest)
            assertEquals(1, restored.schemaVersion)
            assertEquals("", restored.report.autoLaporJson)
            assertEquals("", restored.report.notes)
            assertEquals(PdfImageQuality.STANDARD.maxImageEdgePixels, restored.maxImageEdgePixels)
            assertEquals("", restored.compile().snapshot.scalarValues["CATATAN"])
            assertEquals(listOf(jobId), store.snapshotJobIdsForReport(reportId))
            assertArrayEquals(schemaOneBytes, snapshotFile.readBytes())
            val schemaTwoJobId = UUID.randomUUID().toString()
            store.saveSnapshot(schemaTwoJobId, snapshot)
            val schemaTwoFile = File(directory, "snapshots/$schemaTwoJobId.json")
            val schemaTwoEnvelope = JSONObject(schemaTwoFile.readText(Charsets.UTF_8))
            val schemaTwoPayload = JSONObject(schemaTwoEnvelope.getString("payload")).apply {
                put("schemaVersion", 2)
                getJSONObject("report").remove("projectId")
                getJSONObject("report").remove("autoLaporJson")
                assertEquals(23, getJSONObject("report").length())
                remove("maxImageEdgePixels")
                remove("reportFieldValues")
            }.toString()
            val schemaTwoDigest = sha256(schemaTwoPayload.toByteArray(Charsets.UTF_8))
            schemaTwoFile.writeText(
                JSONObject()
                    .put("schema", 2)
                    .put("sha256", schemaTwoDigest)
                    .put("payload", schemaTwoPayload)
                    .toString(),
                Charsets.UTF_8,
            )
            val schemaTwoBytes = schemaTwoFile.readBytes()
            val restoredSchemaTwo = store.loadSnapshot(schemaTwoJobId, schemaTwoDigest)
            assertArrayEquals(schemaTwoBytes, schemaTwoFile.readBytes())
            assertEquals("", restoredSchemaTwo.report.autoLaporJson)
            assertEquals(2, restoredSchemaTwo.schemaVersion)
            assertEquals(report.notes, restoredSchemaTwo.report.notes)
            assertEquals(PdfImageQuality.STANDARD.maxImageEdgePixels, restoredSchemaTwo.maxImageEdgePixels)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun selectedPdfImageQualityChangesOnlyTheSampledExportRaster() = runBlocking {
        val reportId = "story19-quality-${UUID.randomUUID()}"
        val reportDirectory = File(context.filesDir, "story19-quality-fixtures/$reportId")
        assertTrue(reportDirectory.mkdirs())
        val source = File(reportDirectory, "source.jpg")
        val original = Bitmap.createBitmap(4_000, 3_000, Bitmap.Config.ARGB_8888)
        try {
            original.eraseColor(android.graphics.Color.rgb(65, 115, 155))
            source.outputStream().use { output ->
                assertTrue(original.compress(Bitmap.CompressFormat.JPEG, 92, output))
            }
        } finally {
            original.recycle()
        }
        val originalHash = sha256(source)
        val sourcePhoto = photo(
            reportId,
            "quality-photo",
            0,
            PhotoPlacementV1(),
        ).copy(
            sourceRelativePath = source.relativeTo(context.filesDir).invariantSeparatorsPath,
            sourceSha256 = originalHash,
            byteSize = source.length(),
            pixelWidth = 4_000,
            pixelHeight = 3_000,
        )
        val databaseName = "story19-quality-${UUID.randomUUID()}.db"
        val database = ReportDatabase.open(context, databaseName)
        try {
            val repository = PhotoRepository(database, context.filesDir)
            val standard = withContext(Dispatchers.IO) {
                repository.exportBitmapForPdf(
                    sourcePhoto,
                    PdfImageQuality.STANDARD.maxImageEdgePixels,
                )
            }
            val high = withContext(Dispatchers.IO) {
                repository.exportBitmapForPdf(
                    sourcePhoto,
                    PdfImageQuality.HIGH.maxImageEdgePixels,
                )
            }
            try {
                assertEquals(1_000, standard.width)
                assertEquals(2_000, high.width)
                assertEquals(1_500, high.height)
                assertTrue(high.width > standard.width)
            } finally {
                standard.recycle()
                high.recycle()
            }
            assertEquals(originalHash, sha256(source))
        } finally {
            database.close()
            context.deleteDatabase(databaseName)
            reportDirectory.deleteRecursively()
        }
    }

    @Test
    fun corruptedSnapshotChecksumIsRejectedBeforeRecompilation() {
        val reportId = "story19-${UUID.randomUUID()}"
        val template = BuiltInTemplates.all.first()
        val watermark = ReportPhotoWatermarkConfigV1()
        val report = report(reportId, template, watermark)
        val photos = listOf(photo(reportId, "photo-1", 0, PhotoPlacementV1()))
        val compilation = compile(report, photos, watermark)
        val snapshot = ProductPdfExportRequestSnapshot.capture(
            report,
            compilation,
            photos,
            compilation.warnings.map { it.id },
        )
        val directory = File(context.cacheDir, "story19-corrupt-${UUID.randomUUID()}")
        val store = ProductPdfExportJobStore(directory)
        val jobId = UUID.randomUUID().toString()
        store.saveSnapshot(jobId, snapshot)

        var rejected = false
        try {
            store.loadSnapshot(jobId, "0".repeat(64))
        } catch (_: IllegalStateException) {
            rejected = true
        } finally {
            directory.deleteRecursively()
        }
        assertTrue("A snapshot with a mismatched digest must not be trusted", rejected)
    }

    @Test
    fun cancellationDeletesIncompletePdfAndPreservesOriginalPhotoBytes() = runBlocking {
        val reportId = "story19-${UUID.randomUUID()}"
        val template = BuiltInTemplates.all.first()
        val watermark = ReportPhotoWatermarkConfigV1()
        val report = report(reportId, template, watermark)
        val reportDirectory = File(context.filesDir, "story19-fixtures/$reportId")
        assertTrue(reportDirectory.mkdirs())
        val source = File(reportDirectory, "source.jpg")
        val bitmap = Bitmap.createBitmap(96, 72, Bitmap.Config.ARGB_8888)
        try {
            ByteArrayOutputStream().use { bytes ->
                assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, bytes))
                source.writeBytes(bytes.toByteArray())
            }
        } finally {
            bitmap.recycle()
        }
        val relativePath = source.relativeTo(context.filesDir).invariantSeparatorsPath
        val photo = photo(
            reportId = reportId,
            photoId = "photo-1",
            order = 0,
            placement = PhotoPlacementV1(),
            sourceRelativePath = relativePath,
            sourceSha256 = sha256(source),
            byteSize = source.length(),
        )
        val photos = listOf(photo)
        val compilation = compile(report, photos, watermark)
        val sourceHashBefore = sha256(source)
        val dbName = "story19-cancel-${UUID.randomUUID()}.db"
        val database = ReportDatabase.open(context, dbName)
        val outputDirectory = File(context.cacheDir, "fotolapor-exports/$reportId")
        try {
            val exporter = ProductPdfExporter(
                context,
                ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, "story19-${UUID.randomUUID()}")),
                PhotoRepository(database, context.filesDir),
            )
            var cancelled = false
            try {
                exporter.exportFrozen(compilation, photos) { _, _ ->
                    throw CancellationException("Story 1.9 controlled cancellation")
                }
            } catch (_: CancellationException) {
                cancelled = true
            }
            assertTrue("Cancellation must propagate instead of reporting success", cancelled)
            assertEquals(sourceHashBefore, sha256(source))
            assertTrue(
                "No incomplete or ready PDF may remain after cancellation",
                outputDirectory.listFiles().orEmpty().none { it.extension == "pdf" || it.name.endsWith(".pdf.tmp") },
            )
        } finally {
            database.close()
            context.deleteDatabase(dbName)
            outputDirectory.deleteRecursively()
            reportDirectory.deleteRecursively()
        }
    }

    @Test
    fun nextAttemptRemovesInterruptedTemporaryPdfButRetainsSource() = runBlocking {
        val reportId = "story19-${UUID.randomUUID()}"
        val reportDirectory = File(context.filesDir, "story19-fixtures/$reportId")
        assertTrue(reportDirectory.mkdirs())
        val source = File(reportDirectory, "source.jpg")
        val bitmap = Bitmap.createBitmap(96, 72, Bitmap.Config.ARGB_8888)
        try {
            ByteArrayOutputStream().use { bytes ->
                assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, bytes))
                source.writeBytes(bytes.toByteArray())
            }
        } finally {
            bitmap.recycle()
        }
        val sourceHash = sha256(source)
        val report = report(reportId, BuiltInTemplates.all.first(), ReportPhotoWatermarkConfigV1())
        val photo = photo(
            reportId = reportId,
            photoId = "photo-1",
            order = 0,
            placement = PhotoPlacementV1(),
            sourceRelativePath = source.relativeTo(context.filesDir).invariantSeparatorsPath,
            sourceSha256 = sourceHash,
            byteSize = source.length(),
        )
        val compilation = compile(report, listOf(photo), ReportPhotoWatermarkConfigV1())
        val outputDirectory = File(context.cacheDir, "fotolapor-exports/$reportId")
        assertTrue(outputDirectory.mkdirs())
        val orphan = File(outputDirectory, "fotolapor-interrupted.pdf.tmp")
        orphan.writeBytes(byteArrayOf(0, 1, 2, 3))
        val databaseName = "story19-orphan-${UUID.randomUUID()}.db"
        val database = ReportDatabase.open(context, databaseName)
        val sourceHashBefore = sha256(source)
        try {
            val exporter = ProductPdfExporter(
                context,
                ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, "story19-orphan")),
                PhotoRepository(database, context.filesDir),
            )
            val result = exporter.exportFrozen(compilation, listOf(photo)) { _, _ -> }

            assertTrue(result.file.isFile && result.file.length() > 0L)
            assertTrue(
                "A retry must remove only renderer-owned interrupted temp PDFs in this report cache",
                !orphan.exists(),
            )
            assertEquals(sourceHashBefore, sha256(source))
        } finally {
            database.close()
            context.deleteDatabase(databaseName)
            outputDirectory.deleteRecursively()
            reportDirectory.deleteRecursively()
        }
    }

    private fun compile(
        report: ReportDraft,
        photos: List<PhotoEntity>,
        watermark: ReportPhotoWatermarkConfigV1,
        reportFieldValues: Map<String, String> = emptyMap(),
    ): ReportPreviewCompilation = ReportPreviewCompiler.compile(
        report = report,
        orderedPhotos = photos,
        photoWatermarkConfig = watermark,
        photoPlacements = photos.associate { photo ->
            photo.id to PhotoPlacementJson.decode(photo.layoutPlacementJson)
        },
        reportFieldValues = reportFieldValues,
    )

    private fun report(
        reportId: String,
        template: BuiltInTemplate,
        watermark: ReportPhotoWatermarkConfigV1,
    ) = ReportDraft(
        id = reportId,
        templateId = template.id,
        templateSchemaVersion = template.schemaVersion,
        templateContentRevision = template.contentRevision,
        templateDefinitionSha256 = template.sha256,
        templateName = template.name,
        title = "Judul beku",
        jobDate = "2026-10-26",
        staffName = "Petugas Uji",
        locationText = "Lokasi Dummy",
        status = "DRAFT",
        createdAtEpochMs = 1_800_000_000_000,
        updatedAtEpochMs = 1_800_000_000_100,
        revision = 7,
        deleteState = "ACTIVE",
        photoWatermarkConfigVersion = watermark.version,
        photoWatermarkConfigJson = ReportPhotoWatermarkConfigJson.encode(watermark),
        allowDeviceGps = false,
        readExifGps = false,
        watermarkGps = false,
        projectId = null,
    )

    private fun photo(
        reportId: String,
        photoId: String,
        order: Int,
        placement: PhotoPlacementV1,
        sourceRelativePath: String = "story19-fixtures/$reportId/$photoId.jpg",
        sourceSha256: String = "a".repeat(64),
        byteSize: Long = 512L,
    ) = PhotoEntity(
        id = photoId,
        reportId = reportId,
        sourceRelativePath = sourceRelativePath,
        sourceKind = "PICKER_IMPORT",
        sourceSha256 = sourceSha256,
        mimeType = "image/jpeg",
        byteSize = byteSize,
        pixelWidth = 96,
        pixelHeight = 72,
        captureTimeUtcEpochMs = 1_800_000_000_000L + order,
        importedAtEpochMs = 1_800_000_000_100L + order,
        orientationDegrees = 0,
        sortOrder = order,
        processingStatus = "DERIVATIVE_READY",
        categoryId = "ALL",
        caption = "Foto ${order + 1}",
        layoutPlacementJson = PhotoPlacementJson.encode(placement),
    )

    private fun sha256(file: File): String = sha256(file.readBytes())

    private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes)
        .joinToString("") { "%02x".format(it) }
}
