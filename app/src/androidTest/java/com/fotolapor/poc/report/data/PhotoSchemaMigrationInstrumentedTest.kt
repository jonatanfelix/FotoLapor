package com.fotolapor.poc.report.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class PhotoSchemaMigrationInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val databaseName = "reports_v1_test_${UUID.randomUUID().toString().replace("-", "")}.db"

    @Test fun versionOneReportsMigrateWithoutLosingDraftsAndGainPhotoStorage() {
        val legacy = context.openOrCreateDatabase(databaseName, Context.MODE_PRIVATE, null)
        try {
            legacy.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            legacy.execSQL(
                "CREATE TABLE IF NOT EXISTS reports (id TEXT NOT NULL, templateId TEXT NOT NULL, " +
                    "templateSchemaVersion INTEGER NOT NULL, templateContentRevision INTEGER NOT NULL, " +
                    "templateDefinitionSha256 TEXT NOT NULL, templateName TEXT NOT NULL, title TEXT NOT NULL, " +
                    "jobDate TEXT NOT NULL, staffName TEXT NOT NULL, locationText TEXT, " +
                    "createdAtEpochMs INTEGER NOT NULL, updatedAtEpochMs INTEGER NOT NULL, revision INTEGER NOT NULL, " +
                    "status TEXT NOT NULL, deleteState TEXT NOT NULL, PRIMARY KEY(id))",
            )
            legacy.execSQL("CREATE INDEX IF NOT EXISTS index_reports_jobDate ON reports(jobDate)")
            legacy.execSQL(
                "INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, ?)",
                arrayOf("74c51206966c260719d2b905469b6505"),
            )
            legacy.execSQL("PRAGMA user_version = 1")
            legacy.execSQL(
                "INSERT INTO reports VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                arrayOf<Any?>(
                    "legacy-report", "builtin-general", 1, 1, "legacy-hash", "Dokumentasi Umum", "Laporan lama",
                    "2026-10-26", "Rina", null, 1000L, 1000L, 0, "DRAFT", "ACTIVE",
                ),
            )
        } finally {
            legacy.close()
        }

        val migrated = ReportDatabase.open(context, databaseName)
        try {
            migrated.openHelper.writableDatabase
            assertEquals("Laporan lama", runBlocking { migrated.reportDao().byId("legacy-report")?.title })
            migrated.openHelper.writableDatabase.query("SELECT COUNT(*) FROM photos").use { cursor ->
                check(cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
            }
            migrated.openHelper.writableDatabase.query("PRAGMA user_version").use { cursor ->
                check(cursor.moveToFirst())
                assertEquals(11, cursor.getInt(0))
            }
        } finally {
            migrated.close()
            context.deleteDatabase(databaseName)
        }
    }
}
