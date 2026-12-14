package com.fotolapor.poc.report.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.report.WatermarkPreset
import com.fotolapor.poc.report.workStamp
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Real Room transactions against a private database, not camera or PDF evidence.
 * The companion UnifiedGatewayJourneyTest supplies those with actual captures.
 */
@RunWith(AndroidJUnit4::class)
class UnifiedGatewayTransactionTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val name = "gateway-r3-" + UUID.randomUUID() + ".db"
    private var db = ReportDatabase.open(context, name)
    private var repo = AutoLaporRepository(db)
    private val dao get() = db.autoLaporDao()

    @After fun close() {
        db.close()
        context.deleteDatabase(name)
    }

    private fun reopen() {
        db.close()
        db = ReportDatabase.open(context, name)
        repo = AutoLaporRepository(db)
    }

    private suspend fun assets(count: Int): List<GallerySelection> {
        db.quickContext()
        return List(count) { i ->
            val row = PhotoEntity(
                "fixture-" + i, QUICK_PHOTO_ID, "fixture-" + i + ".jpg", "PICKER_IMPORT",
                i.toString().padStart(64, '0'), "image/jpeg", 1L, 10, 10, null, i.toLong(), 0, i, "READY",
            )
            check(db.photoDao().insert(row) != -1L)
            GallerySelection(row.id)
        }
    }

    private suspend fun request(id: String, gallery: List<GallerySelection>? = null): ReportCreationRequest {
        val state = repo.state.first()
        assertNull(state.failure)
        val preset = state.presets.single { it.id == id }
        return ReportCreationRequest(
            preset.id, preset.version, state.profile.version, preset.options,
            "Laporan uji", "Pelanggan uji", "Tempat uji", emptyList<WatermarkPreset>().workStamp(preset.watermarkId)?.config,
            state.active?.report?.id, gallery,
        )
    }

    private suspend fun reject(input: ReportCreationRequest) {
        val active = dao.activeSession()
        val history = dao.sessions().associateBy { it.reportId }
        val reports = db.reportDao().all().associateBy { it.id }
        val profile = dao.profile()
        val presets = dao.presets()
        val failure = runCatching { repo.createReport(input) }.exceptionOrNull()
        assertTrue("Expected a rejected setup, got: " + failure, failure is IllegalArgumentException || failure is IllegalStateException)
        assertEquals(active, dao.activeSession())
        assertEquals(history, dao.sessions().associateBy { it.reportId })
        assertEquals(reports, db.reportDao().all().associateBy { it.id })
        assertEquals(profile, dao.profile())
        assertEquals(presets, dao.presets())
    }

    @Test fun staleCameraPresetAndProfileCannotTakeTheActiveSlot() = runBlocking {
        val first = repo.createReport(request("general"))
        val oldScreen = request("service")
        val second = repo.createReport(request("ac-service"))
        assertEquals(second, dao.activeSession()?.reportId)
        assertNull(requireNotNull(dao.session(first)).activeSlot)
        reject(oldScreen)
        reject(oldScreen.copy(expectedActiveId = null))
        // The check on the profile happens after the tentative pause: Room
        // must roll that pause back if the version no longer matches.
        val oldProfile = request("service")
        repo.saveProfile(requireNotNull(dao.profile()).copy(company = "Baru"))
        reject(oldProfile)
        val custom = repo.savePreset(WORK_PRESETS.single { it.id == "general" }.copy(id = "", name = "Uji lokal"))
        val oldPreset = request(custom)
        val override = repo.state.first().presets.single { it.id == custom }
        repo.savePreset(override.copy(name = "Uji direvisi"))
        reject(oldPreset)
        val camera = requireNotNull(dao.activeSession())
        reopen()
        assertEquals(camera, dao.activeSession())
        assertEquals(second, camera.reportId)
        assertEquals(setOf(first, second), dao.sessions().map { it.reportId }.toSet())
        assertEquals("ac-service", dao.profile()?.lastPresetId)
    }

    @Test fun missingSecondPhotoAndInvalidAssignmentsRollBackTheEntireGalleryRequest() = runBlocking {
        val raw = assets(3)
        val active = repo.createReport(request("general"))
        val valid = raw[0].copy(categoryId = "BEFORE", caption = "Hanya untuk laporan ini")
        val second = raw[1].copy(categoryId = "AFTER")
        val gallery = request("delivery", listOf(valid, second))
        reject(gallery.copy(selections = emptyList()))
        reject(gallery.copy(selections = listOf(valid, valid)))
        reject(gallery.copy(selections = listOf(valid, second.copy(photoId = "missing"))))
        reject(gallery.copy(selections = listOf(valid, second.copy(categoryId = "PROCESS"))))
        reject(gallery.copy(selections = listOf(valid, raw[1])))
        reject(gallery.copy(selections = listOf(valid.copy(pairId = "p"), second.copy(pairId = "p"))))
        val success = repo.createReport(gallery)
        reopen()
        assertEquals(active, dao.activeSession()?.reportId)
        assertEquals(setOf(active, success), dao.sessions().map { it.reportId }.toSet())
        assertEquals("delivery", dao.profile()?.lastPresetId)
        val job = repo.watch(success).first()
        assertTrue(job.completed)
        assertFalse(job.active)
        assertEquals(listOf("BEFORE", "AFTER"), job.options.stages.keys.toList())
        assertEquals(listOf(valid.photoId, second.photoId), job.photos.map { it.id })
        assertEquals(listOf(valid.caption, null), job.photos.map { it.caption })
        assertNull(db.photoDao().assetById(valid.photoId)?.caption)
    }

    @Test fun comparisonKeepsSixAndEightAndRenovationProcessIsIndependent() = runBlocking {
        val raw = assets(15)
        val active = repo.createReport(request("service"))
        val grouped = raw.take(14).mapIndexed { i, photo ->
            val side = if (i < 6) "BEFORE" else "AFTER"
            val index = if (i < 6) i else i - 6
            photo.copy(categoryId = side, pairId = if (index < 6) "link-" + index else null)
        }
        val progress = raw.last().copy(categoryId = "PROCESS", caption = "Progres")
        reject(request("pair", grouped + progress))
        reject(request("pair", grouped.drop(1)))
        val idA = repo.createReport(request("pair", grouped))
        val idB = repo.createReport(request("renovation", grouped + progress))
        val mirrored = grouped.map {
            it.copy(categoryId = if (it.categoryId == "BEFORE") "AFTER" else "BEFORE")
        }
        val idC = repo.createReport(request("pair", mirrored))
        reopen()
        assertEquals(active, dao.activeSession()?.reportId)
        for (id in listOf(idA, idB, idC)) {
            val job = repo.watch(id).first()
            assertEquals(if (id == idC) 8 else 6, job.counts["BEFORE"])
            assertEquals(if (id == idC) 6 else 8, job.counts["AFTER"])
            assertEquals(6, job.pairing?.completeCount)
            assertEquals(2, job.unmatched)
            assertEquals(if (id == idC) 0 else 2, job.pairing?.unmatchedAfter)
            assertEquals(0, job.pairing?.unclassified)
            val expected = when (id) {
                idA -> grouped
                idB -> grouped + progress
                else -> mirrored
            }
            assertEquals(expected.associate { it.photoId to (it.categoryId to it.pairId) },
                job.photos.associate { it.id to (it.categoryId to it.pairId) })
            if (id == idB) {
                assertEquals(1, job.counts["PROCESS"])
                assertEquals("Progres", job.stages[progress.photoId])
                assertNull(job.photos.single { it.id == progress.photoId }.pairId)
            }
        }
        raw.forEach { item ->
            val asset = requireNotNull(db.photoDao().assetById(item.photoId))
            assertNull(asset.caption)
            assertNull(asset.pairId)
            assertNull(asset.categoryId)
        }
    }

    @Test fun jobPrivacyAndRecommendationRemainIndependentFromDesignIdentity() = runBlocking {
        val raw = assets(1).map { it.copy(categoryId = "BEFORE") }
        repo.saveProfile(AutoLaporProfileRow(company = "Uji internal", operator = "Operator uji", reportMask = 3, watermarkMask = 3))
        val ids = listOf("service", "ac-service", "delivery", "damage").associateWith {
            repo.createReport(request(it, raw))
        }
        reopen()
        val service = repo.watch(ids.getValue("service")).first()
        val ac = repo.watch(ids.getValue("ac-service")).first()
        assertEquals("doc.story", ac.options.designId)
        assertEquals(service.options.designId, ac.options.designId)
        assertEquals(service.options.gridId, ac.options.gridId)
        assertNotEquals(service.options.stages, ac.options.stages)
        assertEquals("Kondisi unit", ac.stages[raw.single().photoId])
        assertEquals("Uji internal", ac.options.company)
        assertEquals("Operator uji", ac.report.staffName)
        for (key in listOf("delivery", "damage")) {
            val job = repo.watch(ids.getValue(key)).first()
            assertEquals(key, job.row.presetId)
            assertEquals("", job.options.company)
            assertEquals("-", job.report.staffName)
            assertNull(job.identity.operator)
            assertNull(job.identity.company)
            assertEquals("Pelanggan uji", job.options.customer)
        }
        assertNull(dao.activeSession())
    }
}
