package com.fotolapor.poc.report.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fotolapor.poc.report.BuiltInTemplates
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ReportDetailsMigrationInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @Test fun schemaSixDraftMigratesWithEmptyNotesAndKeepsExistingMetadata() = runBlocking {
        val token = UUID.randomUUID().toString().replace("-", "")
        val databaseName = "report_details_migration_$token.db"
        val activeKey = "report_details_migration_active_$token"
        val reportId = "legacy-$token"
        val activeStore = PreferenceActiveReportStore(context, activeKey)
        var database = ReportDatabase.open(context, databaseName)
        try {
            database.openHelper.writableDatabase
            val repository = ReportRepository(database.reportDao(), activeStore)
            val original = repository.createDraft(
                projectId = repository.createProject("Fixture project").id,
                template = BuiltInTemplates.all.single { it.id == "builtin.general" },
                title = "Laporan lama",
                jobDate = "2026-11-09",
                staffName = "Ayu",
                locationText = "Bandung",
                reportId = reportId,
            )
            database.close()

            SQLiteDatabase.openDatabase(
                context.getDatabasePath(databaseName).absolutePath,
                null,
                SQLiteDatabase.OPEN_READWRITE,
            ).use { legacy ->
                val version = legacy.rawQuery("PRAGMA user_version", null).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    cursor.getInt(0)
                }
                if (version == 7) {
                    legacy.execSQL("ALTER TABLE reports DROP COLUMN notes")
                } else {
                    assertEquals("The test setup must begin from schema 6 or its one-column-later form", 6, version)
                }
                legacy.execSQL("PRAGMA user_version = 6")
            }

            database = ReportDatabase.open(context, databaseName)
            database.openHelper.writableDatabase
            val migrated = requireNotNull(database.reportDao().byId(reportId))
            assertEquals(original.title, migrated.title)
            assertEquals(original.jobDate, migrated.jobDate)
            assertEquals(original.staffName, migrated.staffName)
            assertEquals(original.locationText, migrated.locationText)
            SQLiteDatabase.openDatabase(
                context.getDatabasePath(databaseName).absolutePath,
                null,
                SQLiteDatabase.OPEN_READONLY,
            ).use { migratedSql ->
                migratedSql.rawQuery("SELECT notes FROM reports WHERE id = ?", arrayOf(reportId)).use { cursor ->
                    assertTrue("Migrated report notes must be present", cursor.moveToFirst())
                    assertEquals("", cursor.getString(0))
                }
            }
            assertEquals(7, database.openHelper.writableDatabase.version)
        } finally {
            database.close()
            activeStore.set(null)
            context.deleteDatabase(databaseName)
        }
    }
}
