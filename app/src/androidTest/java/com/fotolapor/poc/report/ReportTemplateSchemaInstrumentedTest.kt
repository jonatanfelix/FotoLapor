package com.fotolapor.poc.report

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fotolapor.poc.docx.DOCX_PHOTO_MAPPING_SCHEMA_VERSION
import com.fotolapor.poc.docx.TEMPLATE_FORM_SCHEMA_VERSION
import com.fotolapor.poc.docx.TEMPLATE_PHOTO_CATEGORY_SCHEMA_VERSION
import com.fotolapor.poc.docx.TEMPLATE_REPEATABLE_ROW_SCHEMA_VERSION
import com.fotolapor.poc.docx.TEMPLATE_MULTIPLE_CHOICE_SCHEMA_VERSION
import com.fotolapor.poc.docx.MAX_SUPPORTED_TEMPLATE_SCHEMA_VERSION
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportRepository
import com.fotolapor.poc.report.data.ReportTemplateSnapshot
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ReportTemplateSchemaInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val token = UUID.randomUUID().toString().replace("-", "")
    private val databaseName = "template_schema_test_$token.db"
    private val activeKey = "template_schema_active_$token"
    private lateinit var database: ReportDatabase
    private lateinit var activeStore: PreferenceActiveReportStore
    private lateinit var repository: ReportRepository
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

    @Test fun acceptsCurrentDocxPhotoMappingSchemaAndPinsReport() = runBlocking {
        val template = ReportTemplateSnapshot(
            id = "docx.schema4",
            name = "Template Word",
            schemaVersion = DOCX_PHOTO_MAPPING_SCHEMA_VERSION,
            contentRevision = 2,
            definitionSha256 = "c".repeat(64),
        )

        val report = repository.createDraft(
            projectId = projectId,
            template = template,
            title = "Laporan DOCX",
            jobDate = "2026-10-26",
            staffName = "Ayu",
            locationText = null,
        )

        assertEquals(DOCX_PHOTO_MAPPING_SCHEMA_VERSION, report.templateSchemaVersion)
        assertEquals(template.id, report.templateId)
        assertEquals(template.contentRevision, report.templateContentRevision)
        assertEquals(template.definitionSha256, report.templateDefinitionSha256)
        assertEquals(report.id, repository.activeReportId())
    }

    @Test fun acceptsNamedPhotoCategorySchemaAndPinsReport() = runBlocking {
        val template = ReportTemplateSnapshot(
            id = "template.named-area",
            name = "Inspeksi Gudang",
            schemaVersion = TEMPLATE_PHOTO_CATEGORY_SCHEMA_VERSION,
            contentRevision = 1,
            definitionSha256 = "e".repeat(64),
        )
        val report = repository.createDraft(
            projectId = projectId,
            template = template,
            title = "Inspeksi gudang",
            jobDate = "2026-10-31",
            staffName = "Budi Santoso",
            locationText = "Gudang A, Palembang",
        )

        assertEquals(TEMPLATE_PHOTO_CATEGORY_SCHEMA_VERSION, report.templateSchemaVersion)
        assertEquals(template.contentRevision, report.templateContentRevision)
        assertEquals(template.definitionSha256, report.templateDefinitionSha256)
        assertEquals(report.id, repository.activeReportId())
    }

    @Test fun rejectsSchemaAfterCurrentTemplateVersionWithoutPersisting() = runBlocking {
        val failure = runCatching {
            repository.createDraft(
                projectId = projectId,
                template = ReportTemplateSnapshot(
                    id = "template.unknown",
                    name = "Versi tidak dikenal",
                    schemaVersion = MAX_SUPPORTED_TEMPLATE_SCHEMA_VERSION + 1,
                    contentRevision = 1,
                    definitionSha256 = "f".repeat(64),
                ),
                title = "Laporan",
                jobDate = "2026-10-31",
                staffName = "Budi",
                locationText = null,
            )
        }.exceptionOrNull()

        assertTrue(failure is IllegalArgumentException)
        assertEquals("Versi template tidak valid.", failure?.message)
        assertTrue(repository.allReports().isEmpty())
    }

    @Test fun acceptsFormAndPhotoSchemaVersionsThroughMultipleChoice() = runBlocking {
        listOf(
            TEMPLATE_FORM_SCHEMA_VERSION,
            TEMPLATE_REPEATABLE_ROW_SCHEMA_VERSION,
            TEMPLATE_PHOTO_CATEGORY_SCHEMA_VERSION,
            TEMPLATE_MULTIPLE_CHOICE_SCHEMA_VERSION,
        ).forEach { schema ->
            val template = ReportTemplateSnapshot(
                id = "template.schema-$schema",
                name = "Template schema $schema",
                schemaVersion = schema,
                contentRevision = 1,
                definitionSha256 = schema.toString().padStart(64, 'a'),
            )
            val report = repository.createDraft(
                projectId = projectId,
                template = template,
                title = "Laporan schema $schema",
                jobDate = "2026-10-31",
                staffName = "Budi",
                locationText = null,
            )
            assertEquals(schema, report.templateSchemaVersion)
        }
    }

}
