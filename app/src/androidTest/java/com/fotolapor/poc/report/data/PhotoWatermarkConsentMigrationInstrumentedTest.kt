package com.fotolapor.poc.report.data

import android.content.Context
import com.fotolapor.poc.report.BuiltInTemplates

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class PhotoWatermarkConsentMigrationInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val databaseName = "watermark_v4_${UUID.randomUUID().toString().replace("-", "")}.db"

    @Test fun existingV4ReportsAndPhotosMigrateWithLocationAndWatermarkOptInsOff() {
        createVersionFourDatabase()
        val migrated = ReportDatabase.open(context, databaseName)
        try {
            val db = migrated.openHelper.writableDatabase
            db.query("PRAGMA user_version").use { cursor ->
                check(cursor.moveToFirst())
                assertEquals(7, cursor.getInt(0))
            }
            assertEquals("Laporan lama", runBlocking { migrated.reportDao().byId("legacy-report")?.title })

            db.query(
                "SELECT allowDeviceGps, readExifGps, watermarkGps, locationPolicyVersion, " +
                    "photoWatermarkConfigVersion, photoWatermarkConfigJson " +
                    "FROM reports WHERE id = 'legacy-report'",
            ).use { cursor ->
                check(cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
                assertEquals(0, cursor.getInt(1))
                assertEquals(0, cursor.getInt(2))
                assertEquals(1, cursor.getInt(3))
                assertEquals(1, cursor.getInt(4))
                val config = JSONObject(cursor.getString(5))
                assertEquals(1, config.getInt("version"))
                assertEquals(true, config.getBoolean("enabled"))
                assertEquals(true, config.getBoolean("includeDate"))
                assertEquals(false, config.getBoolean("includeTime"))
                assertEquals(false, config.getBoolean("includeLocation"))
                assertEquals(false, config.getBoolean("includeStaff"))
                assertEquals(false, config.getBoolean("includeJob"))
                assertEquals(false, config.getBoolean("includeNote"))
                assertEquals("", config.getString("customNote"))
            }

            db.query(
                "SELECT latitude, longitude, locationAccuracyMeters, locationCapturedAtEpochMs, " +
                    "locationSource, derivativeRelativePath FROM photos WHERE id = 'legacy-photo'",
            ).use { cursor ->
                check(cursor.moveToFirst())
                repeat(6) { column -> assertNull(cursor.getString(column)) }
            }
            db.query("SELECT deleteState FROM photos WHERE id = 'legacy-photo'").use { cursor ->
                check(cursor.moveToFirst())
                assertEquals("ACTIVE", cursor.getString(0))
            }
        } finally {
            migrated.close()
            context.deleteDatabase(databaseName)
        }
    }


    @Test fun newReportPersistsTemplateWatermarkSnapshotAndRetryDoesNotReplaceIt() = runBlocking {
        val newDatabaseName = "watermark_new_${UUID.randomUUID().toString().replace("-", "")}.db"
        val activeStore = PreferenceActiveReportStore(
            context,
            "watermark_active_${UUID.randomUUID().toString().replace("-", "")}",
        )
        val newDatabase = ReportDatabase.open(context, newDatabaseName)
        try {
            val repository = ReportRepository(newDatabase.reportDao(), activeStore)
            val projectId = repository.createProject("Fixture project").id
            val template = BuiltInTemplates.all.first()
            val reportId = UUID.randomUUID().toString()
            val draft = repository.createDraft(
                projectId = projectId,
                template = template,
                title = "Snapshot watermark",
                jobDate = "2026-11-06",
                staffName = "QA",
                locationText = null,
                reportId = reportId,
            )
            val sql = newDatabase.openHelper.writableDatabase
            val originalSnapshot = sql.query(
                "SELECT photoWatermarkConfigVersion, photoWatermarkConfigJson, allowDeviceGps, " +
                    "readExifGps, watermarkGps FROM reports WHERE id = ?",
                arrayOf(reportId),
            ).use { cursor ->
                check(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
                val config = JSONObject(cursor.getString(1))
                assertEquals(1, config.getInt("version"))
                assertEquals(true, config.getBoolean("enabled"))
                assertEquals(true, config.getBoolean("includeDate"))
                assertEquals(false, config.getBoolean("includeTime"))
                assertEquals(false, config.getBoolean("includeLocation"))
                assertEquals(false, config.getBoolean("includeStaff"))
                assertEquals(false, config.getBoolean("includeJob"))
                assertEquals(false, config.getBoolean("includeNote"))
                assertEquals("", config.getString("customNote"))
                assertEquals(0, cursor.getInt(2))
                assertEquals(0, cursor.getInt(3))
                assertEquals(0, cursor.getInt(4))
                cursor.getString(1)
            }
            val userOverride = JSONObject(originalSnapshot)
                .put("customNote", "Catatan laporan yang disimpan")
                .toString()
            sql.execSQL(
                "UPDATE reports SET photoWatermarkConfigJson = ?, revision = revision + 1 WHERE id = ?",
                arrayOf(userOverride, reportId),
            )
            val revisionAfterOverride = requireNotNull(repository.report(reportId)).revision

            val retry = repository.createDraft(
                projectId = projectId,
                template = template,
                title = "Snapshot watermark",
                jobDate = "2026-11-06",
                staffName = "QA",
                locationText = null,
                reportId = reportId,
            )

            assertEquals(draft.id, retry.id)
            assertEquals(revisionAfterOverride, retry.revision)
            sql.query(
                "SELECT photoWatermarkConfigJson FROM reports WHERE id = ?",
                arrayOf(reportId),
            ).use { cursor ->
                check(cursor.moveToFirst())
                assertEquals(userOverride, cursor.getString(0))
            }
        } finally {
            activeStore.set(null)
            newDatabase.close()
            context.deleteDatabase(newDatabaseName)
        }
    }
    private fun createVersionFourDatabase() {
        val legacy = context.openOrCreateDatabase(databaseName, Context.MODE_PRIVATE, null)
        try {
            legacy.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)")
            legacy.execSQL(
                "CREATE TABLE reports (id TEXT NOT NULL, templateId TEXT NOT NULL, " +
                    "templateSchemaVersion INTEGER NOT NULL, templateContentRevision INTEGER NOT NULL, " +
                    "templateDefinitionSha256 TEXT NOT NULL, templateName TEXT NOT NULL, title TEXT NOT NULL, " +
                    "jobDate TEXT NOT NULL, staffName TEXT NOT NULL, locationText TEXT, " +
                    "createdAtEpochMs INTEGER NOT NULL, updatedAtEpochMs INTEGER NOT NULL, revision INTEGER NOT NULL, " +
                    "status TEXT NOT NULL, deleteState TEXT NOT NULL, photoOrderMode TEXT NOT NULL DEFAULT 'AUTO', " +
                    "PRIMARY KEY(id))",
            )
            legacy.execSQL("CREATE INDEX index_reports_jobDate ON reports(jobDate)")
            legacy.execSQL(
                "CREATE TABLE photos (id TEXT NOT NULL, reportId TEXT NOT NULL, sourceRelativePath TEXT NOT NULL, " +
                    "sourceKind TEXT NOT NULL, sourceSha256 TEXT NOT NULL, mimeType TEXT NOT NULL, byteSize INTEGER NOT NULL, " +
                    "pixelWidth INTEGER NOT NULL, pixelHeight INTEGER NOT NULL, captureTimeUtcEpochMs INTEGER, " +
                    "importedAtEpochMs INTEGER NOT NULL, orientationDegrees INTEGER NOT NULL, sortOrder INTEGER NOT NULL, " +
                    "processingStatus TEXT NOT NULL, categoryId TEXT, caption TEXT, layoutPlacementJson TEXT NOT NULL " +
                    "DEFAULT '{\"version\":1,\"fitMode\":\"CONTAIN\",\"focalX\":5000,\"focalY\":5000,\"zoomPermille\":1000}', " +
                    "PRIMARY KEY(id), FOREIGN KEY(reportId) REFERENCES reports(id) ON UPDATE NO ACTION ON DELETE RESTRICT)",
            )
            legacy.execSQL("CREATE UNIQUE INDEX index_photos_reportId_sortOrder ON photos(reportId, sortOrder)")
            legacy.execSQL("CREATE INDEX index_photos_reportId_captureTimeUtcEpochMs ON photos(reportId, captureTimeUtcEpochMs)")
            legacy.execSQL("CREATE INDEX index_photos_sourceSha256 ON photos(sourceSha256)")
            legacy.execSQL(
                "INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES (42, ?)",
                arrayOf("289261458bd2933dccf83c4207b9afd6"),
            )
            legacy.execSQL("PRAGMA user_version = 4")
            legacy.execSQL(
                "INSERT INTO reports VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                arrayOf<Any?>(
                    "legacy-report", "builtin.general", 1, 1, "legacy-definition", "Dokumentasi Umum",
                    "Laporan lama", "2026-11-06", "Petugas", null, 1_000L, 1_000L, 3, "DRAFT", "ACTIVE", "AUTO",
                ),
            )
            legacy.execSQL(
                "INSERT INTO photos (id, reportId, sourceRelativePath, sourceKind, sourceSha256, mimeType, byteSize, " +
                    "pixelWidth, pixelHeight, captureTimeUtcEpochMs, importedAtEpochMs, orientationDegrees, sortOrder, " +
                    "processingStatus, categoryId, caption) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                arrayOf<Any?>(
                    "legacy-photo", "legacy-report", "photos/legacy-report/legacy-photo.jpg", "PICKER_IMPORT",
                    "original-hash", "image/jpeg", 123L, 10, 20, null, 2_000L, 0, 0, "SOURCE_SAVED", null, null,
                ),
            )
        } finally {
            legacy.close()
        }
    }
}
