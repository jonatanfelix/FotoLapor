package com.fotolapor.poc.report.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.report.WatermarkPreset
import com.fotolapor.poc.report.workStamp
import com.fotolapor.poc.watermark.PhotoWatermarkStyle
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigJson
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import com.fotolapor.poc.watermark.StampDesign
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Uses only a disposable, uniquely named Room database. No user reports or preferences. */
@RunWith(AndroidJUnit4::class)
class WorkPresetHistoryInstrumentedTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val dbName = "work-presets-" + UUID.randomUUID() + ".db"
    private var db = ReportDatabase.open(context, dbName)
    private var repo = AutoLaporRepository(db)

    @After fun close() {
        db.close()
        context.deleteDatabase(dbName)
    }

    private fun reopen() {
        db.close()
        db = ReportDatabase.open(context, dbName)
        repo = AutoLaporRepository(db)
    }

    @Test fun eachPresetRoundTripsThroughRealJobsWithoutCarryingCustomerOrQuickNote() = runBlocking {
        db.quickContext()
        val quick = ReportPhotoWatermarkConfigV1(
            includeNote = true, customNote = "Not for a report",
            style = PhotoWatermarkStyle.FIELD.copy(showEvidenceStamp = false),
        )
        check(db.reportDao().updatePhotoWatermarkSettings(
            QUICK_PHOTO_ID, 1, ReportPhotoWatermarkConfigJson.encode(quick), false, false, false, 101L,
        ) == 1)
        val original = repo.start("general", "Original", "Synthetic customer", "Site")
        repo.pause(original)
        val history = repo.watch(original).first()
        val stamps = emptyList<WatermarkPreset>()
        for (preset in WORK_PRESETS) {
            assertEquals(preset, preset.row().asPreset())
            val id = repo.start(preset.id, watermarkConfig = stamps.workStamp(preset.watermarkId)?.config)
            val job = repo.watch(id).first()
            assertEquals(preset.id, job.row.presetId)
            assertEquals(preset.options, job.options.templateDefaults())
            assertEquals(preset.suggestions.lines(), job.suggestions)
            assertEquals("", job.options.customer)
            assertNull(job.report.locationText)
            assertFalse(job.report.readExifGps || job.report.watermarkGps || job.report.allowDeviceGps)
            val config = ReportPhotoWatermarkConfigJson.decode(job.report.photoWatermarkConfigJson)
            assertEquals("", config.customNote)
            assertFalse(config.style.showEvidenceStamp)
            assertNull(config.style.evidenceCode)
            preset.watermarkId.workDesign()?.let { assertEquals(it, config.style.design) }
            repo.pause(id)
        }
        reopen()
        assertEquals(history, repo.watch(original).first())
    }

    @Test fun customCopyEditedAfterAJobPreservesFrozenDesignBrandAndIdentityAfterColdOpen() = runBlocking {
        val stamps = emptyList<WatermarkPreset>()
        val seed = WORK_PRESETS.single { it.id == "printer" }
        repo.saveProfile(AutoLaporProfileRow(company = "Synthetic", watermarkMask = AutoIdentity.COMPANY.bit))
        val id = repo.savePreset(seed.copy(id = "", name = "Workshop", title = "Daily"))
        repo.setDefault(id)
        val first = repo.state.first().selected
        assertEquals(id, first.id)
        assertNotEquals(seed.id, id)
        assertTrue(runCatching { repo.savePreset(seed.copy(id = "", name = "workshop")) }.isFailure)
        val reportId = repo.start(
            id, customer = "Job A", site = "Location A",
            watermarkConfig = stamps.workStamp(first.watermarkId)?.config,
        )
        repo.pause(reportId)
        val frozen = repo.watch(reportId).first()
        assertEquals("Job A", frozen.options.customer)
        assertEquals("Synthetic", frozen.identity.company)
        val updated = WORK_PRESETS.single { it.id == "cleaning" }
        repo.savePreset(first.copy(
            useProfile = false, options = updated.options, watermarkId = updated.watermarkId,
            suggestions = updated.suggestions,
        ))
        repo.setDefault("general")
        assertTrue(runCatching { repo.setDefault(id, expectedVersion = first.version) }.isFailure)
        assertEquals("general", repo.state.first().selected.id)
        repo.setDefault(id, expectedVersion = first.version + 1)
        repo.saveProfile(repo.state.first().profile.copy(company = "Changed"))
        reopen()
        assertEquals(frozen, repo.watch(reportId).first())
        val second = repo.state.first().selected
        assertEquals(id, second.id)
        assertEquals(updated.options, second.options)
        assertEquals(first.version + 1, second.version)
        val reportB = repo.start(id, watermarkConfig = stamps.workStamp(second.watermarkId)?.config)
        val latest = repo.watch(reportB).first()
        assertEquals("", latest.options.customer)
        assertEquals("", latest.options.company)
        assertNull(latest.identity.company)
        assertNull(latest.report.locationText)
        assertEquals(updated.suggestions.lines(), latest.suggestions)
        assertEquals(StampDesign.MINIMAL,
            ReportPhotoWatermarkConfigJson.decode(latest.report.photoWatermarkConfigJson).style.design)
        assertEquals(frozen, repo.watch(reportId).first())
        assertEquals(seed, repo.state.first().presets.single { it.id == seed.id })
    }
}
