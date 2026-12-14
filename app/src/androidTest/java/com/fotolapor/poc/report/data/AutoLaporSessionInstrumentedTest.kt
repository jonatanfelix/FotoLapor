package com.fotolapor.poc.report.data

import android.graphics.Bitmap
import android.net.Uri
import com.fotolapor.poc.report.BuiltInTemplates
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.report.ProductPdfExporter
import com.fotolapor.poc.report.ReportPreviewCompilation
import com.fotolapor.poc.report.ReportPreviewCompiler
import com.fotolapor.poc.report.StaleProductPreviewException
import com.fotolapor.poc.report.WatermarkPreset
import com.fotolapor.poc.report.workStamp
import com.fotolapor.poc.watermark.PhotoWatermarkStyle
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigJson
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Real Room tests with synthetic inputs. Unlink exercises the real source/mark pipeline on
 * a generated JPEG, not hardware capture. The separate journey tests exercise CameraX and PDF.
 */
@RunWith(AndroidJUnit4::class)
class AutoLaporSessionInstrumentedTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "auto-session-" + UUID.randomUUID() + ".db"
    private var db = ReportDatabase.open(context, name)
    private var repo = AutoLaporRepository(db)

    @After fun close() {
        db.close()
        context.deleteDatabase(name)
    }

    private fun reopen() {
        db.close()
        db = ReportDatabase.open(context, name)
        repo = AutoLaporRepository(db)
    }

    private suspend fun seed(count: Int): List<GallerySelection> {
        db.quickContext()
        return List(count) { n ->
            val photo = PhotoEntity(
                "photo-" + n, QUICK_PHOTO_ID, "fixture-" + n + ".jpg", "PICKER_IMPORT",
                n.toString().padStart(64, '0'), "image/jpeg", 1L, 10, 10, null, n.toLong(), 0, n, "READY",
            )
            check(db.photoDao().insert(photo) != -1L)
            GallerySelection(photo.id)
        }
    }

    @Test fun defaultAndNamedChoicesAreFrozenEvenIfPersistedCameraStyleChanges() = runBlocking {
        db.quickContext()
        val camera = ReportPhotoWatermarkConfigV1(style = PhotoWatermarkStyle.FIELD.copy(textScale = 85))
        check(db.reportDao().updatePhotoWatermarkSettings(
            QUICK_PHOTO_ID, 1, ReportPhotoWatermarkConfigJson.encode(camera), false, false, false, 101L,
        ) == 1)
        val selected = WatermarkPreset("A", "Utama", camera.copy(style = camera.style.copy(textScale = 123)), true)
        val named = WatermarkPreset("B", "Desain", camera.copy(style = camera.style.copy(textScale = 94)))
        val presets = listOf(named, selected)
        val firstId = repo.start("service", watermarkConfig = presets.workStamp("")?.config)
        repo.pause(firstId)
        val custom = repo.savePreset(AUTO_PRESETS.first().copy(id = "", name = "Khusus", watermarkId = "B"))
        val secondId = repo.start(custom, watermarkConfig = presets.workStamp("B")?.config)
        check(db.reportDao().updatePhotoWatermarkSettings(
            QUICK_PHOTO_ID, 1, ReportPhotoWatermarkConfigJson.encode(camera.copy(enabled = false)),
            false, false, false, 102L,
        ) == 1)
        reopen()
        suspend fun config(id: String) =
            ReportPhotoWatermarkConfigJson.decode(requireNotNull(db.reportDao().byId(id)).photoWatermarkConfigJson)
        assertEquals(selected.config, config(firstId))
        assertEquals(named.config, config(secondId))
        assertEquals(secondId, db.autoLaporDao().activeSession()?.reportId)
        assertFalse(config(QUICK_PHOTO_ID).enabled)
    }

    @Test fun profileWorkPresetAndCustomerRemainFrozenAcrossUpdateAndColdOpen() = runBlocking {
        repo.saveProfile(AutoLaporProfileRow(
            company = "Contoh", operator = "Uji", phone = "999", address = "Privat",
            reportMask = AutoIdentity.COMPANY.bit, watermarkMask = AutoIdentity.OPERATOR.bit,
        ))
        val service = AUTO_PRESETS.single { it.id == "service" }
        val presetId = repo.savePreset(service.copy(id = "", name = "Servis AC", suggestions = "Filter\nBak air"))
        val id = repo.start(
            presetId, "Pekerjaan A", "Pelanggan A", "Lokasi A",
            ReportPhotoWatermarkConfigV1(includeNote = true, customNote = "Catatan lama"),
        )
        val first = repo.state.first()
        val job = requireNotNull(first.active)
        assertEquals("Contoh", job.options.company)
        assertEquals("-", job.report.staffName)
        assertEquals("", job.options.phone)
        assertEquals("", job.options.address)
        assertNull(first.cameraStampContext().company)
        assertEquals("Uji", first.cameraStampContext().operator)
        assertEquals("Pelanggan A", first.cameraStampContext().customer)
        assertTrue(job.report.autoLaporJson.contains("Pelanggan A"))
        assertFalse(job.report.autoLaporJson.contains("Privat"))
        assertFalse(job.row.stampIdentityJson.contains("999"))
        assertEquals("", ReportPhotoWatermarkConfigJson.decode(job.report.photoWatermarkConfigJson).customNote)
        assertFalse(job.report.allowDeviceGps || job.report.readExifGps || job.report.watermarkGps)
        repo.saveProfile(first.profile.copy(company = "Baru", operator = "Budi"))
        val originalPreset = first.presets.single { it.id == presetId }
        repo.savePreset(originalPreset.copy(options = AutoLaporSnapshot(), suggestions = "Baru"))
        assertTrue(runCatching { repo.savePreset(originalPreset) }.isFailure)
        reopen()
        val cold = repo.state.first()
        assertEquals(job, cold.active)
        assertEquals("Uji", cold.cameraStampContext().operator)
        assertNull(db.reportDao().latest())
        repo.pause(id)
        reopen()
        val secondId = repo.start(presetId)
        assertNotEquals(id, secondId)
        val second = requireNotNull(repo.state.first().active)
        assertEquals("Baru", second.options.company)
        assertEquals(listOf("Baru"), second.suggestions)
        assertEquals("", second.options.customer)
        assertNull(second.report.locationText)
        assertTrue(second.photos.isEmpty())
        assertTrue(runCatching { repo.resume(id) }.isFailure)
        assertEquals(secondId, db.autoLaporDao().activeSession()?.reportId)
        assertEquals(2, db.reportDao().all().size)
    }

    @Test fun stageCorrectionCompletionReopenAndReuseAreIdempotentAndSeparate() = runBlocking {
        val input = seed(10)
        val id = repo.start("service", "Pemeriksaan")
        assertTrue(runCatching { repo.finish(id, allowIncomplete = true) }.isFailure)
        repo.attach(id, "BEFORE", input.take(3))
        assertTrue(runCatching { repo.finish(id) }.isFailure)
        repo.stage(id, "PROCESS")
        assertTrue(runCatching { repo.attach(id, "BEFORE", input.drop(3).take(1)) }.isFailure)
        repo.attach(id, "PROCESS", input.drop(3).take(4))
        repo.stage(id, "AFTER")
        reopen()
        val restored = requireNotNull(repo.state.first().active)
        assertEquals("AFTER", restored.stageId)
        assertEquals(listOf("Sesudah"), restored.missing)
        val revision = restored.report.revision
        assertTrue(runCatching { repo.attach(id, "AFTER", listOf(input[7], input[0])) }.isFailure)
        assertEquals(revision, db.reportDao().byId(id)?.revision)
        assertEquals(7, db.photoDao().countForReport(id))
        repo.attach(id, "AFTER", input.takeLast(3))
        val start = requireNotNull(repo.state.first().active)
        assertEquals(listOf(3, 4, 3), start.counts.values.toList())
        repo.updatePhoto(id, start.report.revision, input[0].photoId, "Kondisi awal", "PROCESS")
        assertTrue(runCatching { repo.finish(id, true, start.report.revision) }.isFailure)
        val changed = requireNotNull(repo.state.first().active)
        assertEquals(listOf(2, 5, 3), changed.counts.values.toList())
        repo.updatePhoto(id, changed.report.revision, input[0].photoId, "Kondisi awal", "BEFORE")
        val corrected = requireNotNull(repo.state.first().active)
        repo.move(id, corrected.report.revision, input[0].photoId, 1)
        val moved = requireNotNull(repo.state.first().active)
        assertEquals(input[0].photoId, moved.photos[1].id)
        repo.updatePhoto(id, moved.report.revision, input[9].photoId, "Hasil", "AFTER")
        val last = requireNotNull(repo.state.first().active)
        assertEquals(2, last.photos.count { it.caption != null })
        assertEquals(id, repo.finish(id))
        assertEquals(id, repo.finish(id))
        assertTrue(runCatching { repo.attach(id, "AFTER", input.take(1)) }.isFailure)
        reopen()
        assertEquals(setOf(id), repo.state.first().finishedReportIds)
        assertNull(repo.state.first().active)
        repo.resume(id)
        val resumed = requireNotNull(repo.state.first().active)
        assertTrue(resumed.report.revision > last.report.revision)
        assertEquals(10, resumed.photos.size)
        assertEquals(1, db.reportDao().all().size)
        val another = repo.createGalleryReport("B", listOf(input[0].copy(caption = "B")))
        assertEquals("B", db.photoDao().photosForReport(another).single().caption)
        assertEquals("Kondisi awal", db.photoDao().photoForReport(id, input[0].photoId)?.caption)
        assertEquals(QUICK_PHOTO_ID, db.photoDao().assetById(input[0].photoId)?.reportId)
        assertEquals(id, db.autoLaporDao().activeSession()?.reportId)
    }

    @Test fun parallelStartAndFailedCreationNeverLeaveOrphanDrafts() = runBlocking {
        val results = coroutineScope {
            List(3) { index ->
                async(Dispatchers.IO) { runCatching { repo.start("service", "Sesi " + index) } }
            }.awaitAll()
        }
        assertEquals(1, results.count { it.isSuccess })
        assertEquals(1, db.reportDao().all().size)
        val id = requireNotNull(db.autoLaporDao().activeSession()).reportId
        assertEquals(results.single { it.isSuccess }.getOrThrow(), id)
        val bad = listOf(GallerySelection("missing"))
        assertTrue(runCatching { repo.createGalleryReport("Kosong", bad) }.isFailure)
        assertEquals(1, db.reportDao().all().size)
        assertEquals(id, db.autoLaporDao().activeSession()?.reportId)
    }

    @Test fun unlinkingOriginPreservesSealedBytesPairPartnerAndSecondUse() = runBlocking {
        val scratch = File(context.cacheDir, "unlink-" + UUID.randomUUID()).apply { check(mkdir()) }
        val sources = PhotoRepository(db, scratch)
        try {
            val id = repo.start("pair")
            val frozen = requireNotNull(db.autoLaporDao().activeSession()).stageId
            // A long-running shutter uses the stage at tap, not the stage by commit time.
            repo.stage(id, "AFTER")
            val staged = sources.createCaptureTempFile()
            val bitmap = Bitmap.createBitmap(480, 320, Bitmap.Config.ARGB_8888)
            try {
                bitmap.eraseColor(0xff689781.toInt())
                staged.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it)) }
            } finally { bitmap.recycle() }
            val asset = sources.commitCapturedFile(
                id, staged, 1_796_826_529_000L, categoryId = frozen,
                frozenWatermarkConfig = ReportPhotoWatermarkConfigV1(includeNote = true, customNote = "Awal"),
                frozenWatermarkLines = listOf("Awal"),
            ).photo
            sources.finishSealing().join()
            val photo = asset.id
            val proof = requireNotNull(db.photoDao().evidenceForPhoto(photo))
            assertEquals("SEALED", proof.state)
            assertEquals(id, proof.reportId)
            assertEquals("BEFORE", db.photoDao().photoForReport(id, photo)?.categoryId)
            val raw = File(scratch, asset.sourceRelativePath)
            val mark = File(scratch, requireNotNull(proof.derivativeRelativePath))
            val rawBytes = raw.readBytes()
            val markedBytes = mark.readBytes()
            val next = seed(1).single()
            repo.attach(id, "AFTER", listOf(next))
            val first = requireNotNull(repo.state.first().active)
            repo.updatePhoto(id, first.report.revision, photo, "A", "AFTER")
            val corrected = requireNotNull(repo.state.first().active)
            assertEquals("AFTER", corrected.photos.single { it.id == photo }.categoryId)
            assertEquals(mapOf(photo to "BEFORE"), sources.originalCameraSides(listOf(photo, next.photoId)))
            repo.updatePhoto(id, corrected.report.revision, photo, "A", "BEFORE", next.photoId)
            val other = repo.createGalleryReport("B", listOf(GallerySelection(photo, "Untuk B")))
            val oldOther = requireNotNull(db.reportDao().byId(other))
            val current = requireNotNull(repo.state.first().active)
            assertEquals(0, current.unmatched)
            assertTrue(runCatching { repo.unlink(id, first.report.revision, photo) }.isFailure)
            assertEquals(current, repo.state.first().active)
            repo.unlink(id, current.report.revision, photo)
            val changed = requireNotNull(repo.state.first().active)
            assertEquals(current.report.revision + 1, changed.report.revision)
            assertEquals(next.photoId, changed.photos.single().id)
            assertNull(changed.photos.single().pairId)
            assertEquals(1, changed.unmatched)
            assertNull(db.photoDao().photoForReport(id, photo))
            assertEquals(oldOther, db.reportDao().byId(other))
            assertEquals("Untuk B", db.photoDao().photoForReport(other, photo)?.caption)
            assertEquals(id, db.photoDao().galleryAssets().single { it.id == photo }.reportId)
            assertEquals(proof, db.photoDao().evidenceForPhoto(photo))
            assertArrayEquals(rawBytes, raw.readBytes())
            assertArrayEquals(markedBytes, mark.readBytes())
            val trash = GalleryTrash(db, scratch)
            assertTrue(runCatching { trash.move(listOf(photo)) }.isFailure)
            assertTrue(runCatching { repo.unlink(other, oldOther.revision, photo) }.isFailure)
            repo.pause(id)
            repo.resume(other)
            repo.unlink(other, requireNotNull(repo.state.first().active).report.revision, photo)
            assertEquals(1, trash.move(listOf(photo)))
            assertEquals(1, trash.restore(listOf(photo)))
            assertEquals(proof, db.photoDao().evidenceForPhoto(photo))
            assertArrayEquals(rawBytes, raw.readBytes())
            assertArrayEquals(markedBytes, mark.readBytes())
        } finally {
            sources.finishSealing().join()
            check(scratch.canonicalFile.parentFile == context.cacheDir.canonicalFile && scratch.name.startsWith("unlink-"))
            scratch.deleteRecursively()
        }
    }

    @Test fun unevenGalleryGroupsPreserveIdentityAcrossMovePauseColdOpenAndRealCompletion() = runBlocking {
        val raw = seed(16)
        // An even number of unclassified imports is not evidence of any pair.
        assertTrue(runCatching { repo.createGalleryReport("Unknown", raw.take(2), PAIR_FORMAT) }.isFailure)
        for (before in listOf(6, 8)) {
            val selections = raw.take(14).mapIndexed { i, photo ->
                val ordinal = if (i < before) i else i - before
                photo.copy(
                    categoryId = if (i < before) "BEFORE" else "AFTER",
                    pairId = if (ordinal < 6) "link-$ordinal" else null,
                )
            }
            val id = repo.createGalleryReport("Uji $before", selections, PAIR_FORMAT)
            repo.resume(id)
            val original = repo.watch(id).first()
            assertEquals(before, original.counts["BEFORE"])
            assertEquals(14 - before, original.counts["AFTER"])
            assertEquals(6, original.pairing?.completeCount)
            assertEquals(2, original.unmatched)
            assertTrue(runCatching { repo.finish(id) }.isFailure)
            repo.move(id, original.report.revision, selections.first().photoId, 1)
            repo.pause(id)
            reopen()
            val cold = repo.watch(id).first()
            assertFalse(cold.active)
            assertEquals(14, cold.photos.size)
            assertEquals(selections.associate { it.photoId to (it.categoryId to it.pairId) },
                cold.photos.associate { it.id to (it.categoryId to it.pairId) })
            assertEquals("link-1", cold.photos.first().pairId)
            assertEquals(2, cold.unmatched)
            val needed = if (before == 6) "BEFORE" else "AFTER"
            val extras = cold.photos.filter { it.pairId == null }
            assertTrue(extras.none { it.categoryId == needed })
            repo.resume(id)
            repo.stage(id, needed)
            repo.attach(id, needed, raw.takeLast(2))
            assertEquals(4, repo.watch(id).first().unmatched)
            extras.forEachIndexed { index, extra ->
                val current = repo.watch(id).first()
                repo.updatePhoto(id, current.report.revision, raw[index + 14].photoId,
                    "", needed, extra.id)
            }
            val complete = repo.watch(id).first()
            assertEquals(16, complete.photos.map { it.id }.distinct().size)
            assertEquals(8, complete.pairing?.completeCount)
            assertEquals(0, complete.unmatched)
            assertTrue(complete.photos.all { it.caption == null })
            assertEquals(id, repo.finish(id))
        }
        for (photo in raw) {
            val original = requireNotNull(db.photoDao().assetById(photo.photoId))
            assertNull(original.categoryId)
            assertNull(original.pairId)
            assertNull(original.caption)
        }
    }

    @Test fun clearingACaptionRejectsPriorExportWithoutChangingAnotherUse() = runBlocking(Dispatchers.IO) {
        db.quickContext()
        val asset = PhotoEntity(
            id = "blank-caption", reportId = QUICK_PHOTO_ID, sourceRelativePath = "fixture/source.jpg",
            sourceKind = "PICKER_IMPORT", sourceSha256 = "6".repeat(64),
            mimeType = "image/jpeg", byteSize = 128L, pixelWidth = 1200, pixelHeight = 800,
            captureTimeUtcEpochMs = null, importedAtEpochMs = 1_797_066_000_000L,
            orientationDegrees = 0, sortOrder = 0, processingStatus = "DERIVATIVE_READY",
            layoutPlacementJson = PhotoPlacementJson.encode(PhotoPlacementV1()),
        )
        check(db.photoDao().insert(asset) != -1L)
        val id = repo.createGalleryReport("A", listOf(GallerySelection(asset.id, "Pintu A")))
        val other = repo.createGalleryReport("B", listOf(GallerySelection(asset.id, "Pintu B")))
        val originalOther = repo.watch(other).first()
        repo.resume(id)
        fun preview(current: AutoLaporSession): ReportPreviewCompilation {
            val stamp = ReportPhotoWatermarkConfigJson.decode(current.report.photoWatermarkConfigJson)
            val placements = current.photos.associate { it.id to PhotoPlacementJson.decode(it.layoutPlacementJson) }
            return ReportPreviewCompiler.compile(current.report, current.photos, stamp, placements).also {
                assertFalse("Preview failed: " + it.blockingError, it.isBlocking)
            }
        }
        fun exporter() = ProductPdfExporter(
            context, ReportRepository(db.reportDao(), PreferenceActiveReportStore(context, name)),
            PhotoRepository(db, context.filesDir),
        )
        val old = repo.watch(id).first()
        val prior = preview(old)
        exporter().validateCurrentRevision(prior, old.photos)
        repo.updatePhoto(id, old.report.revision, asset.id, "   ", "PROCESS")
        reopen()
        val cleared = repo.watch(id).first()
        assertEquals(old.report.revision + 1, cleared.report.revision)
        assertNull(cleared.photos.single().caption)
        assertNull(db.photoDao().assetById(asset.id)?.caption)
        assertEquals("Pintu B", repo.watch(other).first().photos.single().caption)
        assertEquals(originalOther, repo.watch(other).first())
        val failure = runCatching { exporter().validateCurrentRevision(prior, old.photos) }.exceptionOrNull()
        assertTrue("Expected stale preview; got $failure", failure is StaleProductPreviewException)
        exporter().validateCurrentRevision(preview(cleared), cleared.photos)
        assertEquals(id, repo.finish(id))
    }

    @Test fun renovationCompletesWithPairedSidesAndIndependentProgressWithoutOverride() = runBlocking {
        val input = seed(3)
        val id = repo.start("renovation", watermarkConfig = emptyList<WatermarkPreset>().workStamp(
            WORK_PRESETS.single { it.id == "renovation" }.watermarkId,
        )?.config)
        listOf("BEFORE", "PROCESS", "AFTER").forEachIndexed { index, stage ->
            repo.stage(id, stage)
            repo.attach(id, stage, listOf(input[index]))
        }
        val unpaired = repo.watch(id).first()
        assertEquals(2, unpaired.unmatched)
        assertTrue(runCatching { repo.finish(id) }.isFailure)
        repo.updatePhoto(id, unpaired.report.revision, input[0].photoId, "", "BEFORE", input[2].photoId)
        reopen()
        val job = repo.watch(id).first()
        assertEquals(3, job.photos.size)
        assertEquals("Progres", job.stages[input[1].photoId])
        assertNull(job.photos.single { it.id == input[1].photoId }.pairId)
        assertEquals(1, job.pairing?.completeCount)
        assertEquals(0, job.unmatched)
        assertEquals(0, job.pairing?.unclassified)
        assertEquals(id, repo.finish(id))
    }

    @Test fun stageLessPickerCannotMutateAutoButQuickRevisionAndLegacyImportsStillWork() = runBlocking {
        val scratch = File(context.cacheDir, "picker-guard-" + UUID.randomUUID()).apply { check(mkdir()) }
        val sources = PhotoRepository(db, scratch)
        try {
            val file = File(scratch, "input.jpg")
            val bitmap = Bitmap.createBitmap(480, 320, Bitmap.Config.ARGB_8888)
            try {
                bitmap.eraseColor(0xff408060.toInt())
                file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it)) }
            } finally { bitmap.recycle() }
            val uri = Uri.fromFile(file)
            val first = seed(1)
            val id = repo.start("pair")
            repo.attach(id, "BEFORE", first)
            suspend fun blocked() {
                val old = repo.watch(id).first()
                val failure = runCatching { sources.importPickedPhoto(id, uri, context.contentResolver) }.exceptionOrNull()
                assertTrue(failure is PhotoImportException && failure.issue == PhotoImportIssue.REPORT_UNAVAILABLE)
                assertEquals(old, repo.watch(id).first())
            }
            blocked()
            repo.pause(id)
            blocked()
            repo.resume(id)
            repo.finish(id, allowIncomplete = true)
            blocked()
            assertEquals(1, sources.galleryPhotos().size)
            val quick = sources.importPickedPhoto(QUICK_PHOTO_ID, uri, context.contentResolver).photo
            sources.finishSealing().join()
            repo.resume(id)
            repo.stage(id, "AFTER")
            repo.attach(id, "AFTER", listOf(GallerySelection(quick.id)))
            assertEquals("AFTER", db.photoDao().photoForReport(id, quick.id)?.categoryId)
            val reports = ReportRepository(db.reportDao(), PreferenceActiveReportStore(context, name))
            val legacy = reports.createDraft(
                reports.createProject("QA").id, BuiltInTemplates.all.single { it.id == "builtin.cleaning" },
                "QA", "2026-12-12", "QA", null,
            )
            val imported = sources.importPickedPhoto(legacy.id, uri, context.contentResolver).photo
            assertEquals(legacy.id, imported.reportId)
            assertEquals(quick.sourceSha256, imported.sourceSha256)
        } finally {
            sources.finishSealing().join()
            check(scratch.canonicalFile.parentFile == context.cacheDir.canonicalFile && scratch.name.startsWith("picker-guard-"))
            scratch.deleteRecursively()
        }
    }

    @Test fun explicitPairsMoveTogetherWithoutChangingOriginalPhoto() = runBlocking {
        val input = seed(4)
        val id = repo.start("pair")
        repo.attach(id, "BEFORE", input.take(2))
        repo.stage(id, "AFTER")
        repo.attach(id, "AFTER", input.drop(2))
        assertTrue(runCatching { repo.finish(id) }.isFailure)
        for (i in 0..1) {
            val current = requireNotNull(repo.state.first().active)
            repo.updatePhoto(id, current.report.revision, input[i].photoId, "", "BEFORE", input[i + 2].photoId)
        }
        val paired = requireNotNull(repo.state.first().active)
        assertEquals(0, paired.unmatched)
        repo.move(id, paired.report.revision, input[0].photoId, 1)
        val shifted = requireNotNull(repo.state.first().active)
        assertEquals(listOf(1, 3, 0, 2).map { input[it].photoId }, shifted.photos.map { it.id })
        assertNull(db.photoDao().assetById(input[0].photoId)?.pairId)
        assertEquals(id, repo.finish(id))
    }
}
