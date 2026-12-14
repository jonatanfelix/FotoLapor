package com.fotolapor.poc.report.data

import android.content.ContentValues
import android.content.Context
import android.database.DatabaseUtils
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.Color
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.report.BuiltInTemplates
import com.fotolapor.poc.report.ReportDeletionCoordinator
import com.fotolapor.poc.watermark.PhotoEvidenceSeal
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import java.io.File
import java.util.UUID
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Real Room, filesystem, Android signing key and deletion worker. Synthetic images only. */
@RunWith(AndroidJUnit4::class)
class SharedPhotoContractInstrumentedTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val token = UUID.randomUUID().toString()
    private val name = "shared-$token.db"
    private val fixture = "seed-$token.db"
    private val active = PreferenceActiveReportStore(context, "active-$token")
    private val files = mutableSetOf<File>()

    @get:Rule
    val helper = MigrationTestHelper(
        instrumentation, ReportDatabase::class.java, emptyList(), FrameworkSQLiteOpenHelperFactory(),
    )

    @After fun clean() {
        runBlocking { active.set(null) }
        context.deleteDatabase(name)
        context.deleteDatabase(fixture)
        files.forEach { it.delete() }
    }

    private suspend fun capture(
        repo: PhotoRepository,
        reportId: String,
        tint: Int,
        gps: Boolean = false,
    ): PhotoEntity {
        val image = Bitmap.createBitmap(480, 320, Bitmap.Config.ARGB_8888)
        val staged = repo.createCaptureTempFile()
        files += staged
        try {
            image.eraseColor(tint)
            staged.outputStream().use { check(image.compress(Bitmap.CompressFormat.JPEG, 95, it)) }
        } finally {
            image.recycle()
        }
        val photo = repo.commitCapturedFile(
            reportId, staged, 1_796_826_529_000L,
            frozenWatermarkConfig = ReportPhotoWatermarkConfigV1(includeNote = true, customNote = "Asli"),
            deviceLocation = if (gps) {
                PhotoLocation(-1.2, 103.4, PhotoLocationSource.DEVICE, 1.0, 1_796_826_529_000L)
            } else null,
            frozenWatermarkLines = if (gps) listOf("Asli", "-1.20000, 103.40000") else listOf("Asli"),
        ).photo
        files += File(context.filesDir, photo.sourceRelativePath)
        // Observe the actual post-commit signer before joining its lock. Starting
        // a second signer first could leave the original launch queued at teardown.
        withTimeout(30_000L) {
            while (repo.evidenceForPhoto(photo.id)?.state == "PENDING") delay(50)
        }
        repo.sealEvidence(photo.id)
        val proof = requireNotNull(repo.evidenceForPhoto(photo.id))
        assertEquals("SEALED", proof.state)
        files += File(context.filesDir, requireNotNull(proof.derivativeRelativePath))
        return photo
    }

    /**
     * Populate an actual v11 database from synthetic signed rows, not a version-number
     * hack. Only the old schema's four tables are copied. v11 had caption on photos.
     */
    private suspend fun seedV11(): Pair<PhotoEntity, PhotoEvidenceEntity> {
        val seed = ReportDatabase.open(context, fixture)
        try {
            val reports = ReportRepository(seed.reportDao(), active)
            val a = reports.createDraft(
                reports.createProject("Uji").id, BuiltInTemplates.all.single { it.id == "builtin.general" },
                "A", "2026-12-01", "Uji", null,
            )
            val original = capture(PhotoRepository(seed, context.filesDir), a.id, Color.DKGRAY)
            val proof = requireNotNull(seed.photoDao().evidenceForPhoto(original.id))
            helper.createDatabase(name, 11).use { legacy ->
                for (table in listOf("projects", "reports", "photos", "photo_evidence")) {
                    seed.openHelper.readableDatabase.query("SELECT * FROM $table").use { cursor ->
                        while (cursor.moveToNext()) {
                            val values = ContentValues()
                            DatabaseUtils.cursorRowToContentValues(cursor, values)
                            if (table == "reports") values.remove("autoLaporJson")
                            if (table == "photos") values.put("caption", "Khusus A")
                            check(legacy.insert(table, SQLiteDatabase.CONFLICT_ABORT, values) > 0)
                        }
                    }
                }
            }
            return original to proof
        } finally {
            seed.close()
        }
    }

    @Test fun migrateThenReuseUnlinkDeleteAndReopenWithUnchangedCapture() = runBlocking {
        val (asset, proof) = seedV11()
        val source = File(context.filesDir, asset.sourceRelativePath)
        val derivative = File(context.filesDir, requireNotNull(proof.derivativeRelativePath))
        val sourceBytes = source.readBytes()
        val stampedBytes = derivative.readBytes()
        val a = asset.reportId
        var db = ReportDatabase.open(context, name)
        try {
            val repo = PhotoRepository(db, context.filesDir)
            assertEquals(13, db.openHelper.readableDatabase.version)
            assertEquals("Khusus A", repo.photosForReport(a).single().caption)
            assertEquals(proof, repo.evidenceForPhoto(asset.id))
            assertNull(db.reportDao().byId(QUICK_PHOTO_ID))
            val coldGallery = repo.galleryPhotos().single()
            val coldBitmap = repo.exportBitmapForPdf(coldGallery, 900)
            coldBitmap.recycle()
            assertNull(db.reportDao().byId(QUICK_PHOTO_ID))
            val other = capture(repo, QUICK_PHOTO_ID, Color.BLUE)
            val b = repo.createReportFromSelection(
                "B", listOf(GallerySelection(other.id), GallerySelection(asset.id, "Khusus B")),
            )
            assertEquals(listOf(other.id, asset.id), repo.photosForReport(b).map { it.id })
            assertEquals("Khusus A", repo.photosForReport(a).single().caption)
            assertEquals("Khusus B", repo.photosForReport(b).last().caption)
            repo.reorderPhotos(b, listOf(asset.id, other.id))
            repo.updatePhotoMetadata(b, asset.id, null, "Koreksi B")
            assertEquals("Khusus A", repo.photosForReport(a).single().caption)
            assertEquals(2, repo.galleryPhotos().size)
            assertTrue(repo.galleryPhotos().all { it.caption == null })
            val before = repo.exportBitmapForPdf(repo.photosForReport(a).single(), 900)
            try {
                val deletion = ReportDeletionCoordinator(context, db, name, active)
                deletion.requestPhotoDeletion(a, asset.id)
                withTimeout(60_000) {
                    while (db.photoDao().allPhotosForReport(a).isNotEmpty()) delay(100)
                }
                assertEquals(proof, repo.evidenceForPhoto(asset.id))
                assertEquals("Koreksi B", repo.photosForReport(b).first().caption)
                deletion.requestReportDeletion(a)
                withTimeout(60_000) { while (db.reportDao().byId(a) != null) delay(100) }
                db.close()
                db = ReportDatabase.open(context, name)
                val reopened = PhotoRepository(db, context.filesDir)
                assertNull(db.reportDao().byId(a))
                assertEquals(listOf(b), db.reportDao().all().map { it.id })
                val rows = reopened.photosForReport(b)
                assertEquals(listOf(asset.id, other.id), rows.map { it.id })
                assertEquals("Koreksi B", rows.first().caption)
                assertEquals(b, rows.first().reportId)
                assertEquals(asset.captureTimeUtcEpochMs, rows.first().captureTimeUtcEpochMs)
                assertEquals(asset.sourceSha256, rows.first().sourceSha256)
                assertEquals(proof, db.photoDao().evidenceForReport(b).single { it.photoId == asset.id })
                assertEquals(a, proof.reportId)
                assertEquals(proof, reopened.evidenceForPhoto(asset.id))
                assertEquals(
                    PhotoEvidenceSeal.Status.INTACT_TRUSTED,
                    reopened.verifyEvidence(asset.id, setOf(requireNotNull(proof.signerFingerprint)))?.status,
                )
                assertArrayEquals(sourceBytes, source.readBytes())
                assertArrayEquals(stampedBytes, derivative.readBytes())
                val after = reopened.exportBitmapForPdf(rows.first(), 900)
                try { assertTrue(before.sameAs(after)) } finally { after.recycle() }
                val galleryItem = reopened.galleryPhotos().single { it.id == asset.id }
                val share = File.createTempFile("shared-asset-", ".jpg", context.cacheDir)
                files += share
                var invoked = false
                reopened.sealSharingPhoto(galleryItem, share) {
                    assertArrayEquals(stampedBytes, it.readBytes())
                    invoked = true
                }
                assertTrue(invoked)
            } finally {
                before.recycle()
            }
        } finally {
            db.close()
        }
    }

    @Test fun hiddenGpsInConsumerAndArchivedOriginDoesNotRetireOrExposeSourceProof() = runBlocking {
        val db = ReportDatabase.open(context, name)
        try {
            val repo = PhotoRepository(db, context.filesDir, hasFineLocationPermission = { true })
            val reports = ReportRepository(db.reportDao(), active)
            val a = reports.createDraft(
                reports.createProject("Uji").id, BuiltInTemplates.all.single { it.id == "builtin.general" },
                "A", "2026-12-01", "Uji", null,
            )
            val config = ReportPhotoWatermarkConfigV1()
            repo.updatePhotoWatermarkSettings(a.id, config, true, false, true)
            val image = capture(repo, a.id, Color.BLACK, gps = true)
            val proof = requireNotNull(db.photoDao().evidenceForPhoto(image.id))
            assertTrue("-1.20000, 103.40000" in proof.watermarkLinesJson)
            val b = repo.createReportFromSelection("B", listOf(GallerySelection(image.id)))
            assertEquals("GPS_HIDDEN", repo.evidenceForPhoto(image.id, b)?.state)
            assertEquals("GPS_HIDDEN", repo.evidenceStatesForReport(b)[image.id])
            assertEquals(listOf("Asli"), repo.frozenWatermarkLinesForReport(b).getValue(image.id))
            assertEquals("SEALED", repo.evidenceForPhoto(image.id, a.id)?.state)
            ReportDeletionCoordinator(context, db, name, active).requestReportDeletion(a.id)
            withTimeout(60_000) { while (db.reportDao().byId(a.id) != null) delay(100) }
            val changed = config.copy(includeNote = true, customNote = "Gaya baru")
            repo.updatePhotoWatermarkSettings(QUICK_PHOTO_ID, changed, false, false, false)
            val item = repo.galleryPhotos().single()
            val scratch = File.createTempFile("gps-private-", ".jpg", context.cacheDir)
            files += scratch
            for (gps in listOf(false, true, false)) {
                repo.updatePhotoWatermarkSettings(QUICK_PHOTO_ID, changed, gps, false, gps)
                assertEquals(proof, db.photoDao().evidenceForPhoto(item.id))
                val visible = requireNotNull(repo.evidenceForPhoto(item.id))
                assertEquals("GPS_HIDDEN", visible.state)
                assertNull(visible.locationLatitude)
                assertTrue("-1.20000" !in visible.watermarkLinesJson)
                var sent = false
                val share = runCatching { repo.sealSharingPhoto(item, scratch) { sent = true } }
                assertTrue(share.exceptionOrNull() is java.io.IOException)
                assertTrue(!sent && scratch.length() == 0L)
                assertTrue(File(context.filesDir, requireNotNull(proof.derivativeRelativePath)).isFile)
            }
        } finally {
            db.close()
        }
    }

    @Test fun interruptedV11PhotoRemovalCannotReappearAfterOwnerDeletion() = runBlocking {
        checkLegacyTombstone(wholeReport = false)
    }

    @Test fun interruptedV11ReportDeletionCannotResurrectMissingSources() = runBlocking {
        checkLegacyTombstone(wholeReport = true)
    }

    private suspend fun checkLegacyTombstone(wholeReport: Boolean) {
        val (asset, proof) = seedV11()
        val source = File(context.filesDir, asset.sourceRelativePath)
        val before = source.readBytes()
        context.openOrCreateDatabase(name, Context.MODE_PRIVATE, null).use { legacy ->
            assertEquals(11, legacy.version)
            if (wholeReport) {
                legacy.execSQL("UPDATE reports SET deleteState='DELETE_PENDING'")
                // The v11 cleaner could already have unlinked the original.
                assertTrue(source.delete())
            } else {
                legacy.execSQL("UPDATE photos SET deleteState='DELETE_PENDING'")
                legacy.execSQL(
                    "UPDATE photo_evidence SET state='PENDING', signatureBase64=NULL, publicKeyBase64=NULL, " +
                        "signerFingerprint=NULL, derivativeSha256=NULL, derivativeBytes=NULL, derivativeRelativePath=NULL",
                )
            }
        }
        var db = ReportDatabase.open(context, name)
        try {
            assertTrue(db.photoDao().pendingEvidence(10).isEmpty())
            assertTrue(db.photoDao().galleryAssets().isEmpty())
            val deletion = ReportDeletionCoordinator(context, db, name, active)
            deletion.recoverPending()
            if (!wholeReport) {
                withTimeout(60_000) {
                    while (db.photoDao().allPhotosForReport(asset.reportId).isNotEmpty()) delay(100)
                }
                deletion.requestReportDeletion(asset.reportId)
            }
            withTimeout(60_000) { while (db.reportDao().byId(asset.reportId) != null) delay(100) }
            db.close()
            db = ReportDatabase.open(context, name)
            val repo = PhotoRepository(db, context.filesDir)
            assertEquals("DELETE_PENDING", db.photoDao().storedAssets(QUICK_PHOTO_ID).single().deleteState)
            assertTrue(repo.galleryPhotos().isEmpty())
            assertTrue(db.photoDao().pendingEvidence(10).isEmpty())
            assertNull(repo.previewBitmap(asset.copy(reportId = QUICK_PHOTO_ID), 480))
            assertTrue(runCatching {
                repo.createReportFromSelection("Tolak", listOf(GallerySelection(asset.id)))
            }.isFailure)
            repo.retryEvidenceSeal(asset.id)
            if (wholeReport) {
                assertEquals(proof, db.photoDao().evidenceForPhoto(asset.id))
                assertTrue(!source.exists())
            } else {
                assertEquals("PENDING", db.photoDao().evidenceForPhoto(asset.id)?.state)
                assertArrayEquals(before, source.readBytes())
            }
        } finally {
            db.close()
        }
    }

    @Test fun quickCaptureAndInvalidSelectionsDoNotLeakAnEmptyProjectOrReport() = runBlocking {
        val db = ReportDatabase.open(context, name)
        try {
            val repo = PhotoRepository(db, context.filesDir)
            val reports = ReportRepository(db.reportDao(), active)
            assertNull(repo.quickPhotoDraft().projectId)
            val image = capture(repo, QUICK_PHOTO_ID, Color.DKGRAY)
            assertEquals(QUICK_PHOTO_ID, repo.evidenceForPhoto(image.id)?.reportId)
            assertEquals("CAMERA", repo.evidenceForPhoto(image.id)?.origin)
            assertEquals(image.id, repo.latestPhoto(QUICK_PHOTO_ID)?.id)
            assertEquals(1, repo.countForReport(QUICK_PHOTO_ID))
            for (badInput in listOf(
                listOf(GallerySelection(image.id), GallerySelection("missing")),
                listOf(GallerySelection(image.id), GallerySelection(image.id)),
                emptyList(),
            )) {
                assertTrue(runCatching { repo.createReportFromSelection("Rollback", badInput) }.isFailure)
                assertTrue(reports.allProjects().isEmpty())
                assertTrue(reports.allReports().isEmpty())
                assertNull(reports.activeReport())
                assertEquals(1, repo.galleryPhotos().size)
            }
        } finally {
            db.close()
        }
    }
}
