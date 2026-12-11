package com.fotolapor.poc.report.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.testing.MigrationTestHelper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ReportDetailsMigrationInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    @get:Rule
    val migrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        ReportDatabase::class.java,
    )

    @Test fun schemaSixDraftMigratesWithEmptyNotesAndKeepsExistingMetadata() = runBlocking {
        val token = UUID.randomUUID().toString().replace("-", "")
        val databaseName = "report_details_migration_$token.db"
        val activeKey = "report_details_migration_active_$token"
        val reportId = "legacy-$token"
        val activeStore = PreferenceActiveReportStore(context, activeKey)

        // Seed a genuine schema-6 database (no notes column yet) with one draft.
        val legacy = migrationTestHelper.createDatabase(databaseName, 6)
        try {
            legacy.execSQL(
                "INSERT INTO reports(id, templateId, templateSchemaVersion, templateContentRevision, " +
                    "templateDefinitionSha256, templateName, title, jobDate, staffName, locationText, " +
                    "createdAtEpochMs, updatedAtEpochMs, revision, status, deleteState, photoOrderMode, " +
                    "photoWatermarkConfigVersion, photoWatermarkConfigJson, allowDeviceGps, readExifGps, " +
                    "watermarkGps, locationPolicyVersion) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                arrayOf<Any?>(
                    reportId, "builtin.general", 1, 1, "legacy-hash", "Dokumentasi Umum",
                    "Laporan lama", "2026-11-09", "Ayu", "Bandung", 1_000L, 1_000L, 0, "DRAFT", "ACTIVE",
                    "AUTO", 1,
                    "{\"version\":1,\"enabled\":true,\"includeDate\":true,\"includeTime\":false," +
                        "\"includeLocation\":false,\"includeStaff\":false,\"includeJob\":false," +
                        "\"includeNote\":false,\"customNote\":\"\"}",
                    0, 0, 0, 1,
                ),
            )
        } finally {
            legacy.close()
        }

        val database = ReportDatabase.open(context, databaseName)
        try {
            database.openHelper.writableDatabase
            val migrated = requireNotNull(database.reportDao().byId(reportId))
            assertEquals("Laporan lama", migrated.title)
            assertEquals("2026-11-09", migrated.jobDate)
            assertEquals("Ayu", migrated.staffName)
            assertEquals("Bandung", migrated.locationText)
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
            assertEquals(11, database.openHelper.writableDatabase.version)
        } finally {
            database.close()
            activeStore.set(null)
            context.deleteDatabase(databaseName)
        }
    }
}
