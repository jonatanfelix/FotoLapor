package com.fotolapor.poc.report

import androidx.test.core.app.ApplicationProvider
import android.Manifest
import android.content.pm.PackageManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.PhotoPlacementV1
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportRepository
import com.fotolapor.poc.report.data.loadPinnedReportFields
import com.fotolapor.poc.report.data.ReportTemplateSnapshot
import com.fotolapor.poc.template.TemplateStoreException
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigJson
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ReportRepositoryInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val testToken = UUID.randomUUID().toString().replace("-", "")
    private val databaseName = "reports_test_$testToken.db"
    private val activeKey = "active_report_test_$testToken"
    private lateinit var repository: ReportRepository
    private lateinit var database: ReportDatabase
    private lateinit var activeStore: PreferenceActiveReportStore
    private lateinit var projectId: String

    @Before fun setUp() {
        database = ReportDatabase.open(context, databaseName)
        activeStore = PreferenceActiveReportStore(context, activeKey)
        repository = ReportRepository(database.reportDao(), activeStore)
        projectId = runBlocking { repository.createProject("Fixture project").id }
    }

    @After fun tearDown() {
        database.close()
        runBlocking { activeStore.set(null) }
        context.deleteDatabase(databaseName)
    }

    @Test fun savedAcFieldsReachPreviewAndRestoredPdfJob() = runBlocking {
        val draft = repository.createDraft(
            projectId, BuiltInTemplates.all.single { it.id == "builtin.ac" },
            "Servis unit", "2026-12-12", "Ayu", null,
        )
        val fields = repository.loadPinnedReportFields(draft, null).fields
        val values = mapOf(
            "ac-keluhan" to "DOTQAKel12",
            "ac-tindakan" to "DOTQATin12",
            "ac-hasil" to "DOTQAHas12",
        )
        assertEquals(values.keys, fields.filter { it.required }.map { it.fieldId }.toSet())
        assertTrue(runCatching {
            repository.saveReportFieldValues(draft.id, draft.revision, fields, values - "ac-hasil")
        }.exceptionOrNull() is IllegalArgumentException)
        repository.saveReportEverything(
            draft.id, draft.revision, draft.title, draft.jobDate, draft.staffName,
            draft.locationText, draft.notes, fields, values,
        )
        database.close()
        database = ReportDatabase.open(context, databaseName)
        repository = ReportRepository(database.reportDao(), activeStore)
        val report = requireNotNull(repository.report(draft.id))
        val loaded = repository.loadPinnedReportFields(report, null)
        assertNull(loaded.customTemplate)
        assertEquals(values, loaded.values)
        assertTrue(runCatching { repository.loadPinnedReportFields(draft, null) }.isFailure)
        val photos = listOf("BEFORE", "AFTER").mapIndexed { index, category ->
            PhotoEntity(
                id = "photo-$index", reportId = report.id, sourceRelativePath = "fixture/$index.jpg",
                sourceKind = "PICKER_IMPORT", sourceSha256 = index.toString().repeat(64),
                mimeType = "image/jpeg", byteSize = 512L, pixelWidth = 960, pixelHeight = 720,
                captureTimeUtcEpochMs = 1000L + index, importedAtEpochMs = 2000L + index,
                orientationDegrees = 0, sortOrder = index, processingStatus = "DERIVATIVE_READY",
                categoryId = category, caption = "Foto $index", pairId = "fixture-pair",
            )
        }
        val preview = ReportPreviewCompiler.compile(
            report, photos, ReportPhotoWatermarkConfigJson.decode(report.photoWatermarkConfigJson),
            photos.associate { it.id to PhotoPlacementV1.DEFAULT }, loaded.customTemplate, loaded.values,
        )
        fun assertAcText(compilation: ReportPreviewCompilation) {
            assertNull(compilation.blockingError)
            assertEquals(values, compilation.snapshot.reportFieldValues)
            val text = requireNotNull(compilation.plan).pages.flatMap { page ->
                page.elements.filterIsInstance<LayoutElement.Text>().map { it.text }
            }
            values.values.forEach { token -> assertEquals(token, 1, text.count { token in it }) }
        }
        assertAcText(preview)
        val request = ProductPdfExportRequestSnapshot.capture(report, preview, photos, preview.warnings.map { it.id })
        val directory = File(context.cacheDir, "fields-$testToken")
        try {
            val jobId = UUID.randomUUID().toString()
            val hash = ProductPdfExportJobStore(directory).saveSnapshot(jobId, request)
            val restored = ProductPdfExportJobStore(directory).loadSnapshot(jobId, hash)
            assertAcText(restored.compile())
            assertTrue(runCatching {
                restored.copy(report = report.copy(templateSchemaVersion = 999)).validateReference()
            }.isFailure)
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test fun pinnedFieldsKeepLegacyAndOptionalDefinitionsButRejectMismatches() = runBlocking {
        suspend fun draftFor(id: String, revision: Int) = BuiltInTemplates.allRevisions.single {
            it.id == id && it.contentRevision == revision
        }.let { template ->
            repository.createDraft(
                projectId,
                ReportTemplateSnapshot(
                    template.id, template.name, template.schemaVersion, template.contentRevision, template.sha256,
                ),
                "Arsip", "2026-12-12", "Ayu", null,
            )
        }
        val legacy = draftFor("builtin.ac", 2)
        assertTrue(repository.loadPinnedReportFields(legacy, null).fields.isEmpty())
        for (invalid in listOf(
            legacy.copy(templateSchemaVersion = 999),
            legacy.copy(templateContentRevision = 3),
            legacy.copy(templateDefinitionSha256 = "0".repeat(64)),
        )) {
            assertTrue(runCatching {
                repository.loadPinnedReportFields(invalid, null)
            }.exceptionOrNull() is TemplateStoreException)
        }
        val sales = draftFor("builtin.sales", 2)
        val fields = repository.loadPinnedReportFields(sales, null).fields
        val updated = repository.saveReportFieldValues(
            sales.id, sales.revision, fields, mapOf("sales-tujuan" to "Inspeksi"),
        )
        val loaded = repository.loadPinnedReportFields(updated, null)
        assertEquals("Inspeksi", loaded.values["sales-tujuan"])
        assertEquals("", loaded.values["sales-tenggat"])
    }

    @Test fun createsOnePinnedDraftAndExplicitSwitchPreservesBoth() = runBlocking {
        val first = repository.createDraft(projectId, BuiltInTemplates.all.first(), "Servis rutin", "2026-10-25", "Ayu", "Bandung")
        val retry = repository.createDraft(projectId, BuiltInTemplates.all.first(), "Servis rutin", "2026-10-25", "Ayu", "Bandung", first.id)
        assertEquals(first.id, retry.id)
        assertEquals(1, repository.allReports().size)
        assertEquals("DRAFT", first.status)
        assertEquals(1, first.templateSchemaVersion)
        assertEquals(BuiltInTemplates.all.first().contentRevision, first.templateContentRevision)
        assertTrue(first.templateDefinitionSha256.matches(Regex("[0-9a-f]{64}")))
        assertEquals(0, first.revision)
        assertEquals("ACTIVE", first.deleteState)
        assertEquals(first.createdAtEpochMs, first.updatedAtEpochMs)
        assertEquals("Servis rutin", first.title)
        assertEquals("2026-10-25", first.jobDate)
        assertEquals("Ayu", first.staffName)
        assertEquals("Bandung", first.locationText)
        assertEquals(first.id, repository.activeReportId())

        val second = repository.createDraft(projectId, BuiltInTemplates.all[1], "Pemeriksaan", "2026-10-26", "Budi", null)
        repository.selectActiveReport(first.id)
        assertEquals(first.id, repository.activeReportId())
        assertEquals(2, repository.allReports().size)
        assertEquals(setOf(first.id, second.id), repository.allReports().map { it.id }.toSet())
    }

    @Test fun rejectsReusingReportIdForDifferentContentWithoutMutatingSavedDraft() = runBlocking {
        val original = repository.createDraft(projectId, BuiltInTemplates.all.first(), "Laporan asli", "2026-10-25", "Ayu", null)
        try {
            repository.createDraft(
                projectId,
                BuiltInTemplates.all.first(),
                "Laporan berubah",
                "2026-10-25",
                "Ayu",
                null,
                reportId = original.id,
            )
            throw AssertionError("A stable report ID must not silently identify different content.")
        } catch (failure: IllegalArgumentException) {
            assertEquals("ID laporan sudah digunakan untuk data lain.", failure.message)
        }
        assertEquals(original, repository.report(original.id))
        assertEquals(1, repository.allReports().size)
    }

    @Test fun reopeningDatabaseAndActiveStoreResumesSameDraftWithoutDuplication() = runBlocking {
        val created = repository.createDraft(projectId, BuiltInTemplates.all[2], "Progres lantai 2", "2026-10-24", "Sari", null)
        database.close()
        database = ReportDatabase.open(context, databaseName)
        repository = ReportRepository(database.reportDao(), activeStore)
        val reports = repository.allReports()
        assertEquals(1, reports.size)
        assertEquals(created, reports.single())
        assertEquals(created.id, repository.activeReportId())
        assertNotNull(repository.activeReport())
        assertEquals(created.id, repository.activeReport()!!.id)
    }


    @Test fun persistsCustomTemplateIdentityAndPinnedHashAcrossDatabaseReopen() = runBlocking {
        val templateId = UUID.randomUUID().toString()
        val hash = "a".repeat(64)
        val template = ReportTemplateSnapshot(
            id = templateId,
            name = "Checklist gedung",
            schemaVersion = 2,
            contentRevision = 1,
            definitionSha256 = hash,
            photoWatermarkDefaults = com.fotolapor.poc.watermark.PhotoWatermarkConfig(
                enabled = true,
                includeDate = false,
                includeTime = true,
            ),
        )

        val created = repository.createDraft(projectId, template, "Pemeriksaan panel", "2026-10-26", "Dina", "Bandung")

        assertEquals(templateId, created.templateId)
        assertEquals(2, created.templateSchemaVersion)
        assertEquals(1, created.templateContentRevision)
        assertEquals(hash, created.templateDefinitionSha256)
        assertEquals("Checklist gedung", created.templateName)
        database.close()
        database = ReportDatabase.open(context, databaseName)
        repository = ReportRepository(database.reportDao(), activeStore)

        assertEquals(created, repository.report(created.id))
        assertEquals(created.id, repository.activeReportId())
    }
    @Test fun allEightBuiltInsAreAvailableOfflineAndDefinitionsHaveStableHashes() {
        assertEquals(listOf("Kunjungan Sales", "Teknisi AC", "Progres Proyek", "Inspeksi Lokasi", "Cleaning Service", "Maintenance", "Instalasi Perangkat", "Dokumentasi Umum"), BuiltInTemplates.all.map { it.name })
        assertEquals(8, BuiltInTemplates.all.map { it.id }.toSet().size)
        val expectedRevisions = mapOf(
            "builtin.sales" to 4,
            "builtin.ac" to 4,
            "builtin.progress" to 3,
            "builtin.inspection" to 4,
            "builtin.cleaning" to 4,
            "builtin.maintenance" to 4,
            "builtin.installation" to 4,
            "builtin.general" to 5,
        )
        assertEquals(expectedRevisions, BuiltInTemplates.all.associate { it.id to it.contentRevision })
        assertTrue(BuiltInTemplates.all.all {
            it.schemaVersion == 1 &&
                it.canonicalDefinition.isNotBlank() &&
                it.sha256 == BuiltInTemplates.sha256(it.canonicalDefinition)
        })
    }
    @Test fun builtInPickerNeedsNoInternetPermission() {
        assertEquals(PackageManager.PERMISSION_DENIED, context.packageManager.checkPermission(Manifest.permission.INTERNET, context.packageName))
        assertEquals(8, BuiltInTemplates.all.size)
    }

    @Test fun repairsMissingActivePreferenceByResumingMostRecentPersistedDraft() = runBlocking {
        val created = repository.createDraft(projectId, BuiltInTemplates.all.first(), "Draft tersimpan", "2026-10-25", "Dina", null)
        activeStore.set(null)
        assertEquals(created.id, repository.activeReportId())
        assertEquals(created.id, activeStore.get())
        assertEquals(1, repository.allReports().size)
    }

    @Test fun projectsPersistAndDraftsRequireAnActiveExplicitProject() = runBlocking {
        val second = repository.createProject("  Proyek kedua  ")
        assertEquals("Proyek kedua", second.name)
        assertEquals(setOf(projectId, second.id), repository.allProjects().map { it.id }.toSet())
        val draft = repository.createDraft(second.id, BuiltInTemplates.all.first(), "Laporan", "2026-10-25", "Ayu", null)
        assertEquals(second.id, draft.projectId)
        assertEquals(second.id, repository.report(draft.id)?.projectId)
        assertTrue(runCatching {
            repository.createDraft("missing", BuiltInTemplates.all.first(), "Laporan", "2026-10-25", "Ayu", null)
        }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching { repository.createProject("  ") }.exceptionOrNull() is IllegalArgumentException)
        database.openHelper.writableDatabase.execSQL("UPDATE projects SET isArchived = 1 WHERE id = ?", arrayOf(second.id))
        assertEquals(listOf(projectId), repository.allProjects().map { it.id })
        assertTrue(runCatching {
            repository.createDraft(second.id, BuiltInTemplates.all.first(), "Laporan", "2026-10-25", "Ayu", null)
        }.exceptionOrNull() is IllegalArgumentException)
        assertEquals(draft, repository.report(draft.id))
    }

    @Test fun retryCannotReuseIdAcrossProjects() = runBlocking {
        val second = repository.createProject("Proyek kedua")
        val draft = repository.createDraft(projectId, BuiltInTemplates.all.first(), "Laporan", "2026-10-25", "Ayu", null)
        assertTrue(runCatching {
            repository.createDraft(second.id, BuiltInTemplates.all.first(), "Laporan", "2026-10-25", "Ayu", null, draft.id)
        }.exceptionOrNull() is IllegalArgumentException)
        assertEquals(draft, repository.report(draft.id))
        assertEquals(1, repository.allReports().size)
    }

    @Test fun missingActiveReportIsClearedWithoutInventingReport() = runBlocking {
        activeStore.set(UUID.randomUUID().toString())
        assertNull(repository.activeReport())
        assertNull(repository.activeReportId())
        assertTrue(repository.allReports().isEmpty())
    }
}
