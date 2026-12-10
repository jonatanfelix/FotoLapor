package com.fotolapor.poc.report.data

import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReportDatabaseMigrationTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val DB = "migration-pairid.db"
    private val DB_CHAIN = "migration-chain.db"
    private val DB_BACKUP = "migration-backup.db"
    private val DB_BACKUP_RESTORED = "migration-backup-restored.db"

    @get:Rule
    val helper = MigrationTestHelper(
        instrumentation,
        ReportDatabase::class.java,
        emptyList(),
        FrameworkSQLiteOpenHelperFactory(),
    )

    @After
    fun cleanUp() {
        context.deleteDatabase(DB)
        context.deleteDatabase(DB_CHAIN)
        context.deleteDatabase(DB_BACKUP)
        context.deleteDatabase(DB_BACKUP_RESTORED)
    }

    @Test
    fun migration9To10PreservesPhotosAndAddsNullablePairId() {
        helper.createDatabase(DB, 9).use { db ->
            db.execSQL(
                "INSERT INTO projects (id,name,createdAtEpochMs,updatedAtEpochMs) " +
                    "VALUES ('proj-1','Proyek',1,1)",
            )
            db.execSQL(
                "INSERT INTO reports (id,templateId,templateSchemaVersion,templateContentRevision," +
                    "templateDefinitionSha256,templateName,title,jobDate,staffName,createdAtEpochMs," +
                    "updatedAtEpochMs,revision,status,deleteState) VALUES " +
                    "('rep-1','builtin.ac',1,2,'" + "a".repeat(64) + "','Teknisi AC','Judul','2026-11-01'," +
                    "'Budi',1,1,1,'DRAFT','ACTIVE')",
            )
            db.execSQL(
                "INSERT INTO photos (id,reportId,sourceRelativePath,sourceKind,sourceSha256,mimeType," +
                    "byteSize,pixelWidth,pixelHeight,captureTimeUtcEpochMs,importedAtEpochMs,orientationDegrees," +
                    "sortOrder,processingStatus,categoryId,caption,layoutPlacementJson,deleteState) VALUES " +
                    "('ph-before','rep-1','photos/before.jpg','IMPORT','" + "b".repeat(64) + "','image/jpeg'," +
                    "1000,1600,1200,1,1,0,0,'SOURCE_SAVED','BEFORE','Sebelum'," +
                    "'{\"version\":1,\"fitMode\":\"CONTAIN\",\"focalX\":5000,\"focalY\":5000,\"zoomPermille\":1000}','ACTIVE')",
            )
        }

        helper.runMigrationsAndValidate(DB, 10, true, ReportDatabase.MIGRATION_9_10).use { db ->
            db.query("SELECT pairId, caption FROM photos WHERE id='ph-before'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertNull("legacy photos must keep a null pairId", cursor.getString(0))
                assertEquals("Sebelum", cursor.getString(1))
            }
            db.query("SELECT COUNT(*) FROM photos").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
            }
        }
    }

    @Test
    fun fullMigrationChainFromV1ToV10ValidatesWithoutDestructiveFallback() {
        helper.createDatabase(DB_CHAIN, 1).close()
        helper.runMigrationsAndValidate(
            DB_CHAIN,
            10,
            true,
            *ReportRepositoryMigrationTestAccess.migrations(),
        ).close()
    }

    @Test
    fun databaseFileBackupCanBeRestoredAndReopened() {
        helper.createDatabase(DB_BACKUP, 9).use { db ->
            db.execSQL("INSERT INTO projects (id,name,createdAtEpochMs,updatedAtEpochMs) VALUES ('p','P',1,1)")
            db.execSQL(
                "INSERT INTO reports (id,templateId,templateSchemaVersion,templateContentRevision," +
                    "templateDefinitionSha256,templateName,title,jobDate,staffName,createdAtEpochMs," +
                    "updatedAtEpochMs,revision,status,deleteState) VALUES " +
                    "('r','builtin.ac',1,2,'" + "c".repeat(64) + "','AC','T','2026-11-01','Budi',1,1,1,'DRAFT','ACTIVE')",
            )
            db.execSQL(
                "INSERT INTO photos (id,reportId,sourceRelativePath,sourceKind,sourceSha256,mimeType," +
                    "byteSize,pixelWidth,pixelHeight,captureTimeUtcEpochMs,importedAtEpochMs,orientationDegrees," +
                    "sortOrder,processingStatus,categoryId,caption,deleteState) VALUES " +
                    "('ph','r','p.jpg','IMPORT','" + "d".repeat(64) + "','image/jpeg',1,10,10,1,1,0,0," +
                    "'SOURCE_SAVED','BEFORE','backup-caption','ACTIVE')",
            )
        }
        val source = context.getDatabasePath(DB_BACKUP)
        val restored = context.getDatabasePath(DB_BACKUP_RESTORED)
        source.inputStream().use { input -> restored.outputStream().use(input::copyTo) }
        android.database.sqlite.SQLiteDatabase.openDatabase(
            restored.absolutePath,
            null,
            android.database.sqlite.SQLiteDatabase.OPEN_READONLY,
        ).use { db ->
            db.rawQuery("SELECT caption FROM photos WHERE id='ph'", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("backup-caption", cursor.getString(0))
            }
        }
    }

    @Test
    fun migration10To11PreservesPhotosAndCreatesEmptyEvidenceTable() {
        helper.createDatabase(DB, 10).use { db ->
            db.execSQL(
                "INSERT INTO projects (id,name,createdAtEpochMs,updatedAtEpochMs) " +
                    "VALUES ('proj-1','Proyek',1,1)",
            )
            db.execSQL(
                "INSERT INTO reports (id,templateId,templateSchemaVersion,templateContentRevision," +
                    "templateDefinitionSha256,templateName,title,jobDate,staffName,createdAtEpochMs," +
                    "updatedAtEpochMs,revision,status,deleteState) VALUES " +
                    "('rep-1','builtin.ac',1,2,'" + "a".repeat(64) + "','Teknisi AC','Judul','2026-11-01'," +
                    "'Budi',1,1,1,'DRAFT','ACTIVE')",
            )
            db.execSQL(
                "INSERT INTO photos (id,reportId,sourceRelativePath,sourceKind,sourceSha256,mimeType," +
                    "byteSize,pixelWidth,pixelHeight,captureTimeUtcEpochMs,importedAtEpochMs,orientationDegrees," +
                    "sortOrder,processingStatus,categoryId,caption,layoutPlacementJson,deleteState) VALUES " +
                    "('ph-before','rep-1','photos/before.jpg','CAMERA','" + "b".repeat(64) + "','image/jpeg'," +
                    "1000,1600,1200,1,1,0,0,'SOURCE_SAVED','BEFORE','Sebelum'," +
                    "'{\"version\":1,\"fitMode\":\"CONTAIN\",\"focalX\":5000,\"focalY\":5000,\"zoomPermille\":1000}','ACTIVE')",
            )
        }

        helper.runMigrationsAndValidate(DB, 11, true, ReportDatabase.MIGRATION_10_11).use { db ->
            db.query("SELECT sourceSha256, caption FROM photos WHERE id='ph-before'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("b".repeat(64), cursor.getString(0))
                assertEquals("Sebelum", cursor.getString(1))
            }
            db.query("SELECT COUNT(*) FROM photo_evidence").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(0, cursor.getInt(0))
            }
        }
    }
}
