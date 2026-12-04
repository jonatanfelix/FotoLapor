package com.fotolapor.poc.report

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.PhotoRepository
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportRepository
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class PhotoOrderingRepositoryInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val token = UUID.randomUUID().toString().replace("-", "")
    private val databaseName = "photo_order_$token.db"
    private val activeKey = "photo_order_active_$token"
    private lateinit var database: ReportDatabase
    private lateinit var activeStore: PreferenceActiveReportStore
    private lateinit var reportRepository: ReportRepository
    private lateinit var photoRepository: PhotoRepository
    private val committedFixtures = mutableListOf<File>()

    @Before fun setUp() {
        database = ReportDatabase.open(context, databaseName)
        activeStore = PreferenceActiveReportStore(context, activeKey)
        reportRepository = ReportRepository(database.reportDao(), activeStore)
        photoRepository = PhotoRepository(database, context.filesDir)
    }

    @After fun tearDown() {
        committedFixtures.forEach { it.delete() }
        runBlocking { activeStore.set(null) }
        database.close()
        context.deleteDatabase(databaseName)
    }

    @Test fun repositoryAutoOrderUsesCaptureFallbackThenStablePhotoId() = runBlocking {
        val report = createAcReport()
        listOf(
            photo("tie-z", report.id, capture = 100L, imported = 1L, order = 0),
            photo("fallback", report.id, capture = null, imported = 150L, order = 1),
            photo("later", report.id, capture = 200L, imported = 1L, order = 2),
            photo("tie-a", report.id, capture = 100L, imported = 999L, order = 3),
        ).forEach { database.photoDao().insert(it) }

        assertEquals(
            listOf("tie-a", "tie-z", "fallback", "later"),
            photoRepository.photosForReport(report.id).map { it.id },
        )
        assertEquals("AUTO", database.reportDao().byId(report.id)?.photoOrderMode)
    }

    @Test fun metadataAndManualOrderPersistAndNewCameraPhotosAppendInCommitOrderAfterReopen() = runBlocking {
        val report = createAcReport()
        listOf(
            photo("photo-a", report.id, capture = 100L, imported = 100L, order = 0),
            photo("photo-b", report.id, capture = 200L, imported = 200L, order = 1),
            photo("photo-c", report.id, capture = 300L, imported = 300L, order = 2),
        ).forEach { database.photoDao().insert(it) }

        photoRepository.updatePhotoMetadata(report.id, "photo-a", "BEFORE", "Sebelum servis")
        val afterMetadata = requireNotNull(database.photoDao().photosForReport(report.id).firstOrNull { it.id == "photo-a" })
        assertEquals("BEFORE", afterMetadata.categoryId)
        assertEquals("Sebelum servis", afterMetadata.caption)
        assertEquals(1, database.reportDao().byId(report.id)?.revision)

        var invalidCategoryRejected = false
        try {
            photoRepository.updatePhotoMetadata(report.id, "photo-a", "UNKNOWN", "Teks tidak boleh tersimpan")
        } catch (_: IllegalArgumentException) {
            invalidCategoryRejected = true
        }
        assertTrue("A category not declared by the pinned template must be rejected", invalidCategoryRejected)
        assertEquals("Sebelum servis", database.photoDao().photosForReport(report.id).first { it.id == "photo-a" }.caption)
        assertEquals(1, database.reportDao().byId(report.id)?.revision)

        val manualIds = listOf("photo-c", "photo-a", "photo-b")
        photoRepository.reorderPhotos(report.id, manualIds)
        assertEquals(manualIds, photoRepository.photosForReport(report.id).map { it.id })
        assertEquals(listOf(0, 1, 2), photoRepository.photosForReport(report.id).map { it.sortOrder })
        assertEquals("MANUAL", database.reportDao().byId(report.id)?.photoOrderMode)
        assertEquals(2, database.reportDao().byId(report.id)?.revision)

        var invalidSequenceRejected = false
        try {
            photoRepository.reorderPhotos(report.id, listOf("photo-a", "photo-a", "photo-c"))
        } catch (_: IllegalArgumentException) {
            invalidSequenceRejected = true
        }
        assertTrue("Manual order must contain every photo ID exactly once", invalidSequenceRejected)
        assertEquals(manualIds, photoRepository.photosForReport(report.id).map { it.id })

        val committedPhotos = listOf(
            "realistic/hvac-repair.jpg" to 5_000L,
            "realistic/electric-meter-960.jpg" to 1_000L,
        ).mapIndexed { index, (assetPath, captureTimeUtcEpochMs) ->
            val pending = photoRepository.createCaptureTempFile()
            committedFixtures += pending
            InstrumentationRegistry.getInstrumentation().context.assets
                .open(assetPath).use { input ->
                    FileOutputStream(pending).use(input::copyTo)
                }
            val committed = photoRepository.commitCapturedFile(
                report.id,
                pending,
                captureTimeUtcEpochMs = captureTimeUtcEpochMs,
            )
            committedFixtures += File(context.filesDir, committed.photo.sourceRelativePath)
            assertFalse(committed.isDuplicate)
            assertEquals(3 + index, committed.photo.sortOrder)
            committed.photo
        }
        val expectedIds = manualIds + committedPhotos.map { it.id }
        assertEquals(expectedIds, photoRepository.photosForReport(report.id).map { it.id })
        assertEquals(4, database.reportDao().byId(report.id)?.revision)

        database.close()
        database = ReportDatabase.open(context, databaseName)
        reportRepository = ReportRepository(database.reportDao(), activeStore)
        photoRepository = PhotoRepository(database, context.filesDir)
        assertEquals("MANUAL", database.reportDao().byId(report.id)?.photoOrderMode)
        assertEquals(expectedIds, photoRepository.photosForReport(report.id).map { it.id })
        val reopened = photoRepository.photosForReport(report.id).first { it.id == "photo-a" }
        assertEquals("BEFORE", reopened.categoryId)
        assertEquals("Sebelum servis", reopened.caption)
    }

    private suspend fun createAcReport() = reportRepository.createDraft(
        projectId = reportRepository.createProject("Fixture project").id,
        template = BuiltInTemplates.all.single { it.id == "builtin.ac" },
        title = "Story 1.4 metadata",
        jobDate = "2026-10-26",
        staffName = "Test operator",
        locationText = null,
    )

    private fun photo(
        id: String,
        reportId: String,
        capture: Long?,
        imported: Long,
        order: Int,
    ) = PhotoEntity(
        id = id,
        reportId = reportId,
        sourceRelativePath = "photos/$reportId/$id.jpg",
        sourceKind = "PICKER_IMPORT",
        sourceSha256 = "hash-$id",
        mimeType = "image/jpeg",
        byteSize = 100L,
        pixelWidth = 20,
        pixelHeight = 20,
        captureTimeUtcEpochMs = capture,
        importedAtEpochMs = imported,
        orientationDegrees = 0,
        sortOrder = order,
        processingStatus = "SOURCE_SAVED",
    )
}
