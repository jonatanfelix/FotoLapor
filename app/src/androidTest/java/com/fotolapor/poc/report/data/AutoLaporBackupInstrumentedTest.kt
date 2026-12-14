package com.fotolapor.poc.report.data

import android.content.Context
import android.graphics.Bitmap
import android.system.Os
import androidx.exifinterface.media.ExifInterface
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.docx.TemplateBodyBlock
import com.fotolapor.poc.docx.TemplateDocument
import com.fotolapor.poc.docx.TokenBlock
import com.fotolapor.poc.template.TemplateDocumentStore
import com.fotolapor.poc.watermark.PhotoEvidenceSeal
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Synthetic local-only databases; the app's normal report store and gallery are never cleared. */
@RunWith(AndroidJUnit4::class)
class AutoLaporBackupInstrumentedTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context: Context = instrumentation.targetContext
    private val prefix = "test-archive-" + UUID.randomUUID()
    private val sourceRoot = File(context.filesDir, prefix + "-a").apply { mkdirs() }
    private val targetRoot = File(context.filesDir, prefix + "-b").apply { mkdirs() }
    private val names = listOf(prefix + "-a.db", prefix + "-b.db", prefix + "-upgrade.db")
    private val source = ReportDatabase.open(context, names[0])
    private val target = ReportDatabase.open(context, names[1])
    private val photos = PhotoRepository(source, sourceRoot)
    private val writer = AutoLaporBackup(context, source, sourceRoot)
    private val reader = AutoLaporBackup(context, target, targetRoot)
    private val password = "uji-sintetis-2026".toCharArray()

    @get:Rule
    val helper = MigrationTestHelper(
        instrumentation, ReportDatabase::class.java, emptyList(), FrameworkSQLiteOpenHelperFactory(),
    )

    @After fun cleanup() {
        runBlocking { photos.finishSealing().join() }
        source.close()
        target.close()
        names.forEach(context::deleteDatabase)
        sourceRoot.deleteRecursively()
        targetRoot.deleteRecursively()
    }

    private suspend fun capture(repo: PhotoRepository = photos, gps: Boolean = false): PhotoEntity {
        val tmp = repo.createCaptureTempFile()
        val bitmap = Bitmap.createBitmap(420, 320, Bitmap.Config.ARGB_8888)
        try {
            bitmap.eraseColor(0xff42665c.toInt())
            tmp.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it)) }
        } finally {
            bitmap.recycle()
        }
        if (gps) ExifInterface(tmp.absolutePath).apply {
            setLatLong(-1.2, 103.4)
            saveAttributes()
        }
        val asset = repo.commitCapturedFile(
            QUICK_PHOTO_ID, tmp, 1_796_826_529_000L,
            deviceLocation = if (gps) {
                PhotoLocation(-1.2, 103.4, PhotoLocationSource.DEVICE, 1.0, 1_796_826_529_000L)
            } else null,
            frozenWatermarkConfig = ReportPhotoWatermarkConfigV1(includeNote = true, customNote = "Bukti"),
            frozenWatermarkLines = if (gps) listOf("Bukti", "-1.20000, 103.40000") else listOf("Bukti"),
        ).photo
        repo.sealEvidence(asset.id)
        assertEquals("SEALED", source.photoDao().evidenceForPhoto(asset.id)?.state)
        return asset
    }

    private suspend fun archive(): ByteArray = ByteArrayOutputStream().apply {
        writer.export(this, password)
    }.toByteArray()

    @Test fun encryptedRoundTripPreservesMembershipAndHistoricalSignatureAndRejectsIdConflict() = runBlocking {
        val item = capture()
        val a = photos.createReportFromSelection("Satu", listOf(GallerySelection(item.id, "Catatan A")))
        val b = photos.createReportFromSelection("Dua", listOf(GallerySelection(item.id, "Catatan B")))
        val proof = requireNotNull(source.photoDao().evidenceForPhoto(item.id))
        val original = File(sourceRoot, item.sourceRelativePath).readBytes()
        val stamp = File(sourceRoot, requireNotNull(proof.derivativeRelativePath)).readBytes()
        val body = listOf(TokenBlock.Text("Dokumentasi pekerjaan"))
        val model = TemplateDocument(
            blocks = body, scalarTokens = emptySet(), unknownTokens = emptyList(),
            bodyText = listOf("Dokumentasi pekerjaan"), bodyBlocks = listOf(TemplateBodyBlock.Paragraph(body)),
        )
        val template = TemplateDocumentStore(File(sourceRoot, "templates")).save("Catatan lapangan", model)
        val db = source.openHelper.writableDatabase
        db.execSQL("INSERT INTO auto_profile " +
            "(id,version,company,operator,phone,email,address,accentHex,logoPngBase64,watermarkMask,reportMask,defaultPresetId,lastPresetId) " +
            "VALUES('local',1,'Studio Uji','Dimas','','','','#244838','',0,99,'','')")
        val watermark = JSONObject().put("version", 1).put("presets", JSONArray().put(
            JSONObject().put("id", "satu").put("name", "Lokasi").put("config", ReportPhotoWatermarkConfigV1.DEFAULT_JSON),
        )).toString()
        File(sourceRoot, "watermark-presets-v1.json").writeText(watermark)
        val bytes = archive()
        assertFalse(bytes.toString(Charsets.ISO_8859_1).contains("Catatan B"))
        PhotoRepository(target, targetRoot).quickPhotoDraft() // A first launch creates its own private shell.
        val result = requireNotNull(reader.restore(bytes.inputStream(), password) {
            it.photos == 1 && it.reports == 2 && it.verified == 1 && it.templates == 1 && it.presets == 1 && it.hasProfile
        })
        assertEquals(1, result.addedPhotos)
        assertEquals(2, result.addedReports)
        val recovered = PhotoRepository(target, targetRoot)
        assertEquals("Catatan A", recovered.photosForReport(a).single().caption)
        assertEquals("Catatan B", recovered.photosForReport(b).single().caption)
        assertEquals(proof, target.photoDao().evidenceForPhoto(item.id))
        assertArrayEquals(original, File(targetRoot, item.sourceRelativePath).readBytes())
        assertArrayEquals(stamp, File(targetRoot, requireNotNull(proof.derivativeRelativePath)).readBytes())
        assertEquals(PhotoEvidenceSeal.Status.INTACT_UNKNOWN_SIGNER, recovered.verifyEvidence(item.id)?.status)
        assertEquals(PhotoEvidenceSeal.Status.INTACT_TRUSTED,
            recovered.verifyEvidence(item.id, setOf(requireNotNull(proof.signerFingerprint)))?.status)
        assertEquals(template.id, TemplateDocumentStore(File(targetRoot, "templates")).list().single().id)
        assertEquals(watermark, File(targetRoot, "watermark-presets-v1.json").readText())
        assertEquals(1, AutoLaporBackupRows.count(target.openHelper.readableDatabase, "auto_profile WHERE company='Studio Uji'"))
        val duplicate = requireNotNull(reader.restore(bytes.inputStream(), password) { true })
        assertEquals(0, duplicate.addedRecords)
        assertEquals(0, duplicate.addedFiles)
        recovered.updatePhotoMetadata(a, item.id, null, "Baru di perangkat")
        assertTrue(runCatching { reader.restore(bytes.inputStream(), password) { true } }.isFailure)
        assertEquals("Baru di perangkat", recovered.photosForReport(a).single().caption)
        assertEquals("Catatan B", recovered.photosForReport(b).single().caption)
    }

    @Test fun activeJobRestoresFrozenIdentityWithoutGrantingGpsOrResurrectingRevokedProof() = runBlocking {
        val camera = PhotoRepository(source, sourceRoot, hasFineLocationPermission = { true })
        val recovered = PhotoRepository(target, targetRoot)
        try {
            val config = ReportPhotoWatermarkConfigV1()
            camera.updatePhotoWatermarkSettings(QUICK_PHOTO_ID, config, true, false, true)
            val item = capture(camera, gps = true)
            val original = File(sourceRoot, item.sourceRelativePath)
            assertNotNull(ExifInterface(original.absolutePath).latLong)
            val derivative = requireNotNull(source.photoDao().evidenceForPhoto(item.id)?.derivativeRelativePath)
            val jobs = AutoLaporRepository(source)
            jobs.saveProfile(AutoLaporProfileRow(company = "Saat mulai", operator = "Ari"))
            val preset = jobs.savePreset(AUTO_PRESETS.single { it.id == "service" }.copy(id = "new", name = "Bengkel"))
            jobs.setDefault(preset)
            val id = jobs.start(preset, title = "Pompa", customer = "Klien", site = "Gudang")
            jobs.attach(id, "BEFORE", listOf(GallerySelection(item.id, "Kondisi awal")))
            jobs.stage(id, "AFTER")
            jobs.saveProfile(requireNotNull(source.autoLaporDao().profile()).copy(company = "Sekarang"))
            camera.updatePhotoWatermarkSettings(id, config, true, true, true)
            val earlier = archive()
            camera.updatePhotoWatermarkSettings(QUICK_PHOTO_ID, config, false, false, false)
            val revoked = requireNotNull(source.photoDao().evidenceForPhoto(item.id))
            assertEquals("GPS_REVOKED", revoked.state)
            assertNull(revoked.derivativeRelativePath)
            assertNull(revoked.locationLatitude)
            val latest = archive()
            val summary = requireNotNull(reader.restore(latest.inputStream(), password) {
                it.sessions == 1 && it.presets == 1 && it.hasProfile && it.verified == 0
            })
            assertEquals(1, summary.addedReports)
            val state = AutoLaporRepository(target).state.first()
            val job = requireNotNull(state.active)
            assertEquals("Sekarang", state.profile.company)
            assertEquals(preset, state.profile.defaultPresetId)
            assertEquals("Bengkel", state.selected.name)
            assertEquals("Saat mulai", job.options.company)
            assertEquals(id, job.row.reportId)
            assertEquals("AFTER", job.stageId)
            assertEquals("BEFORE", job.photos.single().categoryId)
            assertEquals("Kondisi awal", job.photos.single().caption)
            assertFalse(job.report.allowDeviceGps || job.report.readExifGps || job.report.watermarkGps)
            assertEquals(revoked, target.photoDao().evidenceForPhoto(item.id))
            assertArrayEquals(original.readBytes(), File(targetRoot, item.sourceRelativePath).readBytes())
            assertFalse(File(targetRoot, derivative).exists())
            val scratch = File(targetRoot, "share.jpg")
            var sent = false
            assertTrue(runCatching {
                recovered.sealSharingPhoto(recovered.galleryPhotos().single(), scratch) { sent = true }
            }.isFailure)
            assertFalse(sent)
            assertFalse(scratch.exists())
            assertEquals(0, reader.restore(latest.inputStream(), password) { true }?.addedRecords)
            assertTrue(runCatching { reader.restore(earlier.inputStream(), password) { true } }.isFailure)
            assertEquals("GPS_REVOKED", recovered.evidenceForPhoto(item.id, id)?.state)
            assertFalse(File(targetRoot, derivative).exists())
        } finally {
            camera.finishSealing().join()
            recovered.finishSealing().join()
        }
    }

    @Test fun corruptionCancellationAndMidInstallConflictNeverPublishPartialRows() = runBlocking {
        val item = capture()
        val bytes = archive()
        var confirmed = false
        val bad = bytes.copyOf().apply { this[lastIndex] = (last().toInt() xor 64).toByte() }
        assertTrue(runCatching { reader.restore(bad.inputStream(), password) { confirmed = true; true } }.isFailure)
        assertFalse(confirmed)
        assertNull(reader.restore(bytes.inputStream(), password) { false })
        assertNull(target.photoDao().assetById(item.id))
        val collision = File(targetRoot, requireNotNull(source.photoDao().evidenceForPhoto(item.id)?.derivativeRelativePath))
        collision.parentFile!!.mkdirs()
        collision.writeText("Tidak boleh diganti")
        assertTrue(runCatching { reader.restore(bytes.inputStream(), password) { true } }.isFailure)
        assertEquals("Tidak boleh diganti", collision.readText())
        assertFalse(File(targetRoot, item.sourceRelativePath).exists())
        assertNull(target.photoDao().assetById(item.id))
        assertNull(target.reportDao().byId(QUICK_PHOTO_ID))
        check(collision.delete())
        // Simulate interruption after an original was published but the stamp
        // still had an exclusively reserved, journaled name; no DB rows committed.
        val orphan = File(targetRoot, item.sourceRelativePath)
        File(sourceRoot, item.sourceRelativePath).copyTo(orphan)
        check(collision.createNewFile())
        val empty = Os.lstat(collision.path)
        val interrupted = File(targetRoot, ".flbk-private-stage-v1").apply { mkdirs() }
        DataOutputStream(File(interrupted, ".empty-reservation-v1").outputStream()).use { journal ->
            journal.writeUTF(collision.relativeTo(targetRoot).invariantSeparatorsPath)
            journal.writeLong(empty.st_dev)
            journal.writeLong(empty.st_ino)
        }
        val retry = requireNotNull(reader.restore(bytes.inputStream(), password) { true })
        assertEquals(1, retry.addedPhotos)
        assertEquals(1, retry.addedFiles)
        assertTrue(orphan.isFile && collision.isFile)
    }

    @Test fun trashChecksWholeSelectionAndPurgeIsSeparateFromUnlink() = runBlocking {
        val a = capture()
        val b = capture()
        val report = photos.createReportFromSelection("Uji", listOf(GallerySelection(a.id)))
        val trash = GalleryTrash(source, sourceRoot)
        assertTrue(runCatching { trash.move(listOf(b.id, a.id)) }.isFailure)
        assertEquals(2, photos.galleryPhotos().size)
        assertEquals(1, trash.move(listOf(b.id)))
        assertEquals(b.id, trash.entries().single().id)
        assertEquals(listOf(a.id), photos.galleryPhotos().map { it.id })
        assertTrue(runCatching { photos.attachGalleryPhotos(report, listOf(GallerySelection(b.id))) }.isFailure)
        assertEquals(1, trash.restore(listOf(b.id)))
        assertEquals(PhotoEvidenceSeal.Status.INTACT_UNKNOWN_SIGNER, photos.verifyEvidence(b.id)?.status)
        assertTrue(runCatching { trash.purge(listOf(b.id)) }.isFailure)
        assertEquals(1, trash.move(listOf(b.id)))
        assertEquals(1, trash.purge(listOf(b.id)))
        assertFalse(File(sourceRoot, b.sourceRelativePath).exists())
        assertNull(source.photoDao().evidenceForPhoto(b.id))
        assertEquals(a.id, photos.photosForReport(report).single().id)
        assertTrue(File(sourceRoot, a.sourceRelativePath).isFile)
    }

    @Test fun room12UpgradeAddsEmptySessionStateWithoutChangingOldData() {
        helper.createDatabase(names[2], 12).use { v12 ->
            v12.execSQL(
                "INSERT INTO projects(id,name,createdAtEpochMs,updatedAtEpochMs) VALUES('project','Tetap',1,1)",
            )
            v12.execSQL(
                "INSERT INTO reports(id,projectId,templateId,templateSchemaVersion,templateContentRevision," +
                    "templateDefinitionSha256,templateName,title,jobDate,staffName,createdAtEpochMs," +
                    "updatedAtEpochMs,revision,status,deleteState) VALUES('old','project','builtin.general',1,1,'" +
                    "a".repeat(64) + "','Dokumentasi','Lama','2026-12-01','Uji',1,1,7,'DRAFT','ACTIVE')",
            )
        }
        val upgraded = ReportDatabase.open(context, names[2])
        try {
            val db = upgraded.openHelper.readableDatabase
            assertEquals(13, db.version)
            assertEquals(1, AutoLaporBackupRows.count(db, "reports WHERE id='old' AND revision=7 AND autoLaporJson=''"))
            assertEquals(0, AutoLaporBackupRows.count(db, "auto_sessions"))
            assertEquals(0, AutoLaporBackupRows.count(db, "auto_profile"))
            assertEquals(0, AutoLaporBackupRows.count(db, "auto_presets"))
            db.query("PRAGMA foreign_key_check").use { assertFalse(it.moveToFirst()) }
        } finally {
            upgraded.close()
        }
    }
}
