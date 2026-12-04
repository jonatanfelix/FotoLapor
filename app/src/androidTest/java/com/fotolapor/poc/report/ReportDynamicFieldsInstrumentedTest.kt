package com.fotolapor.poc.report

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fotolapor.poc.docx.ReportFieldType
import com.fotolapor.poc.docx.TemplateFieldDefinition
import com.fotolapor.poc.docx.TemplateFieldOption
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportRepository
import com.fotolapor.poc.report.data.ReportTemplateSnapshot
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ReportDynamicFieldsInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun fieldValuesAreTypedReportScopedRevisionCheckedAndPersistent() {
        runBlocking {
        val databaseName = "dynamic-fields-${UUID.randomUUID()}.db"
        val database = ReportDatabase.open(context, databaseName)
        val repository = ReportRepository(
            database.reportDao(),
            PreferenceActiveReportStore(context, "dynamic-fields-${UUID.randomUUID()}"),
        )
        try {
            val project = repository.createProject("Synthetic project")
            val template = ReportTemplateSnapshot(
                id = UUID.randomUUID().toString(),
                name = "Synthetic inspection",
                schemaVersion = 7,
                contentRevision = 1,
                definitionSha256 = "a".repeat(64),
            )
            val first = repository.createDraft(
                project.id, template, "Report A", "2026-10-30", "Tester", "Lab A",
            )
            val second = repository.createDraft(
                project.id, template, "Report B", "2026-10-30", "Tester", "Lab A",
            )
            val fields = listOf(
                TemplateFieldDefinition("finding", ReportFieldType.LONG_TEXT, "Temuan", required = true),
                TemplateFieldDefinition(
                    "condition", ReportFieldType.SINGLE_CHOICE, "Kondisi",
                    options = listOf(TemplateFieldOption("good", "Baik"), TemplateFieldOption("repair", "Perlu perbaikan")),
                ),
                TemplateFieldDefinition(
                    "work-items",
                    ReportFieldType.REPEATABLE_ROW,
                    "Detail pekerjaan",
                    options = listOf(
                        TemplateFieldOption("item", "Item"),
                        TemplateFieldOption("status", "Status"),
                    ),
                ),
            )

            val values = mapOf(
                "finding" to "Retak kecil pada rak",
                "condition" to "repair",
                "work-items" to """[["Ganti filter","Selesai"],["Ukur tekanan","Normal"]]""",
            )
            val updated = repository.saveReportFieldValues(
                first.id,
                first.revision,
                fields,
                values,
            )

            assertEquals(first.revision + 1, updated.revision)
            assertEquals(values, repository.reportFieldValues(first.id, fields))
            assertEquals(emptyMap<String, String>(), repository.reportFieldValues(second.id, fields))
            assertThrows(IllegalStateException::class.java) {
                runBlocking {
                    repository.saveReportFieldValues(first.id, first.revision, fields, mapOf("finding" to "Stale"))
                }
            }
            assertThrows(IllegalArgumentException::class.java) {
                runBlocking {
                    repository.saveReportFieldValues(
                        second.id, second.revision, fields, mapOf("finding" to "", "condition" to "unknown"),
                    )
                }
            }
        } finally {
            database.close()
            context.deleteDatabase(databaseName)
        }
    }
    }
}
