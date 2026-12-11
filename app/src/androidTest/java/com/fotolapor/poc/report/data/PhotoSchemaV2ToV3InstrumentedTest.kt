package com.fotolapor.poc.report.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fotolapor.poc.report.BuiltInTemplates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class PhotoSchemaV2ToV3InstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val databaseName = "reports_v2_test_${UUID.randomUUID().toString().replace("-", "")}.db"

    @Test fun versionTwoDataMigratesThroughCurrentSchemaWithDefaultPlacement() {
        val legacy = context.openOrCreateDatabase(databaseName, Context.MODE_PRIVATE, null)
        val pinnedTemplate = BuiltInTemplates.allRevisions.single {
            it.id == "builtin.ac" && it.contentRevision == 1
        }
        try {
            legacy.execSQL("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
            legacy.execSQL(
                "CREATE TABLE reports (id TEXT NOT NULL, templateId TEXT NOT NULL, " +
                    "templateSchemaVersion INTEGER NOT NULL, templateContentRevision INTEGER NOT NULL, " +
                    "templateDefinitionSha256 TEXT NOT NULL, templateName TEXT NOT NULL, title TEXT NOT NULL, " +
                    "jobDate TEXT NOT NULL, staffName TEXT NOT NULL, locationText TEXT, " +
                    "createdAtEpochMs INTEGER NOT NULL, updatedAtEpochMs INTEGER NOT NULL, revision INTEGER NOT NULL, " +
                    "status TEXT NOT NULL, deleteState TEXT NOT NULL, PRIMARY KEY(id))",
            )
            legacy.execSQL("CREATE INDEX index_reports_jobDate ON reports(jobDate)")
            legacy.execSQL(
                "CREATE TABLE photos (id TEXT NOT NULL, reportId TEXT NOT NULL, sourceRelativePath TEXT NOT NULL, " +
                    "sourceKind TEXT NOT NULL, sourceSha256 TEXT NOT NULL, mimeType TEXT NOT NULL, " +
                    "byteSize INTEGER NOT NULL, pixelWidth INTEGER NOT NULL, pixelHeight INTEGER NOT NULL, " +
                    "captureTimeUtcEpochMs INTEGER, importedAtEpochMs INTEGER NOT NULL, orientationDegrees INTEGER NOT NULL, " +
                    "sortOrder INTEGER NOT NULL, processingStatus TEXT NOT NULL, PRIMARY KEY(id), " +
                    "FOREIGN KEY(reportId) REFERENCES reports(id) ON UPDATE NO ACTION ON DELETE RESTRICT)",
            )
            legacy.execSQL("CREATE UNIQUE INDEX index_photos_reportId_sortOrder ON photos(reportId, sortOrder)")
            legacy.execSQL("CREATE INDEX index_photos_reportId_captureTimeUtcEpochMs ON photos(reportId, captureTimeUtcEpochMs)")
            legacy.execSQL("CREATE INDEX index_photos_sourceSha256 ON photos(sourceSha256)")
            legacy.execSQL(
                "INSERT INTO room_master_table (id, identity_hash) VALUES (42, ?)",
                arrayOf("5e2e8dbe60f3fba90157941fada293d5"),
            )
            legacy.execSQL("PRAGMA user_version = 2")
            legacy.execSQL(
                "INSERT INTO reports VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                arrayOf<Any?>(
                    "legacy-report", pinnedTemplate.id, pinnedTemplate.schemaVersion, pinnedTemplate.contentRevision,
                    pinnedTemplate.sha256, pinnedTemplate.name, "Laporan lama", "2026-10-26", "Rina", null,
                    1000L, 1000L, 4, "DRAFT", "ACTIVE",
                ),
            )
            legacy.execSQL(
                "INSERT INTO photos VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                arrayOf<Any?>(
                    "legacy-photo", "legacy-report", "photos/legacy-report/legacy-photo.jpg", "PICKER_IMPORT",
                    "legacy-photo-sha", "image/jpeg", 123L, 750, 1000, null, 2000L, 90, 0, "SOURCE_SAVED",
                ),
            )
        } finally {
            legacy.close()
        }

        val migrated = ReportDatabase.open(context, databaseName)
        try {
            migrated.openHelper.writableDatabase
            val report = requireNotNull(kotlinx.coroutines.runBlocking { migrated.reportDao().byId("legacy-report") })
            val photo = kotlinx.coroutines.runBlocking { migrated.photoDao().photosForReport("legacy-report").single() }
            assertEquals("AUTO", report.photoOrderMode)
            assertEquals(4, report.revision)
            assertEquals(pinnedTemplate.sha256, report.templateDefinitionSha256)
            assertEquals("legacy-photo", photo.id)
            assertEquals("legacy-photo-sha", photo.sourceSha256)
            assertEquals(0, photo.sortOrder)
            assertEquals(null, photo.categoryId)
            assertEquals(null, photo.caption)
            assertEquals(DEFAULT_PHOTO_PLACEMENT_JSON, photo.layoutPlacementJson)
            migrated.openHelper.writableDatabase.query("PRAGMA user_version").use { cursor ->
                assertNotNull(cursor)
                check(cursor.moveToFirst())
                assertEquals(11, cursor.getInt(0))
            }
        } finally {
            migrated.close()
            context.deleteDatabase(databaseName)
        }
    }
}
