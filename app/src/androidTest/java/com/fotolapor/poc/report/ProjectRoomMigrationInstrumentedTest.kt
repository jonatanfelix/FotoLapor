package com.fotolapor.poc.report

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.testing.MigrationTestHelper
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.ReportFieldValueEntity
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ProjectMigration7To8
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import androidx.sqlite.db.SupportSQLiteDatabase
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy
import org.junit.Assume.assumeTrue
import org.junit.Assert.assertFalse
import java.io.File
import java.security.MessageDigest
import java.util.Properties
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ProjectRoomMigrationInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val databaseNames = mutableListOf<String>()
    private val activeKeys = mutableListOf<String>()

    @get:Rule
    val migrationTestHelper = MigrationTestHelper(
        InstrumentationRegistry.getInstrumentation(),
        ReportDatabase::class.java,
    )

    private var room8RestartVerified = false

    @After
    fun cleanup() = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        val phase = args.getString("room8RestartPhase")
        if (phase == "prepare" || (phase == "verify" && !room8RestartVerified)) return@runBlocking
        activeKeys.forEach { PreferenceActiveReportStore(context, it).set(null) }
        databaseNames.forEach { context.deleteDatabase(it) }
        if (phase == "verify" || phase == "cleanup") {
            val token = requireNotNull(args.getString("room8RestartToken"))
            require(Regex("[0-9a-f]{32}").matches(token))
            PreferenceActiveReportStore(context, "room8_active_$token").set(null)
            context.deleteDatabase("room8_restart_$token.db")
            File(context.filesDir, "room8-restart-$token").deleteRecursively()
            File(context.filesDir, "room8-restart-$token.properties").delete()
        }
    }

    @Test
    fun everySupportedRoomVersionMigratesPopulatedReportsAndPhotosToV9() = runBlocking {
        for (fromVersion in 1..7) {
            val name = "room_project_v${fromVersion}_${UUID.randomUUID().toString().replace("-", "")}.db"
            val activeKey = "room_project_active_${UUID.randomUUID().toString().replace("-", "")}"
            databaseNames += name
            activeKeys += activeKey
            val activeReportId = "active-v$fromVersion"
            val previous = migrationTestHelper.createDatabase(name, fromVersion)
            seedReports(previous, fromVersion, activeReportId)
            if (fromVersion >= 2) seedPhotos(previous, fromVersion, activeReportId)
            val reportBefore = rows(previous, "reports")
            val photosBefore = if (tableExists(previous, "photos")) rows(previous, "photos") else emptyList()
            val reportColumns = reportBefore.first().keys.toList()
            val photoColumns = photosBefore.firstOrNull()?.keys?.toList()
            PreferenceActiveReportStore(context, activeKey).set(activeReportId)
            previous.close()

            val upgraded = ReportDatabase.open(context, name)
            try {
                assertEquals(2, upgraded.reportDao().all().size)
                val database = upgraded.openHelper.writableDatabase
                assertEquals(11, scalarInt(database, "PRAGMA user_version"))
                assertEquals(1, scalarInt(database, "SELECT COUNT(*) FROM projects"))
                assertEquals(
                    1,
                    scalarInt(
                        database,
                        "SELECT COUNT(*) FROM projects WHERE id='legacy-previous-reports' " +
                            "AND name='Laporan Sebelumnya' AND isArchived=0",
                    ),
                )
                assertEquals(2, scalarInt(database, "SELECT COUNT(*) FROM reports WHERE projectId='legacy-previous-reports'"))
                assertEquals(
                    1,
                    scalarInt(database, "SELECT COUNT(*) FROM reports WHERE projectId='legacy-previous-reports' AND id='pending-v$fromVersion'"),
                )
                assertEquals(reportBefore, rows(database, "reports", reportColumns))
                assertEquals(photosBefore, rows(database, "photos", photoColumns))
                assertTrue(foreignKeyViolations(database).isEmpty())
                assertEquals(setOf("projects"), foreignKeyParents(database, "reports"))
                assertEquals(setOf("reports"), foreignKeyParents(database, "photos"))
                assertTrue(indexNames(database, "reports").containsAll(setOf("index_reports_jobDate", "index_reports_projectId")))
                assertTrue(
                    indexNames(database, "photos").containsAll(
                        setOf(
                            "index_photos_reportId_sortOrder",
                            "index_photos_reportId_captureTimeUtcEpochMs",
                            "index_photos_sourceSha256",
                        ),
                    ),
                )
                assertEquals(activeReportId, PreferenceActiveReportStore(context, activeKey).get())
                assertEquals(
                    "07a55d86afcb1958c4ef9f86c7a2b3da",
                    scalarText(database, "SELECT identity_hash FROM room_master_table WHERE id=42"),
                )
            } finally {
                upgraded.close()
            }
        }
    }

    @Test
    fun emptyV7DatabaseMigratesWithoutCreatingALegacyProject() {
        val name = "room_project_empty_${UUID.randomUUID().toString().replace("-", "")}.db"
        databaseNames += name
        migrationTestHelper.createDatabase(name, 7).close()

        val upgraded = ReportDatabase.open(context, name)
        try {
            assertTrue(runBlocking { upgraded.reportDao().all().isEmpty() })
            val database = upgraded.openHelper.writableDatabase
            assertEquals(11, scalarInt(database, "PRAGMA user_version"))
            assertEquals(0, scalarInt(database, "SELECT COUNT(*) FROM projects"))
            assertEquals(0, scalarInt(database, "SELECT COUNT(*) FROM reports"))
            assertTrue(foreignKeyViolations(database).isEmpty())
        } finally {
            upgraded.close()
        }
    }
    @Test
    fun v8ToV9AddsReportFieldValuesWithoutChangingExistingRowsAndSupportsReopen() = runBlocking {
        val name = "room_fields_v8_${UUID.randomUUID().toString().replace("-", "")}.db"
        databaseNames += name
        val previous = migrationTestHelper.createDatabase(name, 8)
        previous.execSQL(
            "INSERT INTO projects(id, name, createdAtEpochMs, updatedAtEpochMs, isArchived) " +
                "VALUES('legacy-previous-reports', 'Laporan Sebelumnya', 1, 1, 0)",
        )
        seedReports(previous, 8, "active-v8")
        val reportsBefore = rows(previous, "reports")
        previous.close()

        var upgraded = ReportDatabase.open(context, name)
        try {
            val database = upgraded.openHelper.writableDatabase
            assertEquals(11, scalarInt(database, "PRAGMA user_version"))
            assertEquals(reportsBefore, rows(database, "reports", reportsBefore.first().keys.toList()))
            assertEquals(0, scalarInt(database, "SELECT COUNT(*) FROM report_field_values"))
            assertTrue(foreignKeyViolations(database).isEmpty())
            assertEquals(setOf("reports"), foreignKeyParents(database, "report_field_values"))

            upgraded.reportDao().upsertFieldValues(
                listOf(
                    ReportFieldValueEntity("active-v8", "finding", "LONG_TEXT", "\"Rak stabil\"", 123L),
                    ReportFieldValueEntity("pending-v8", "condition", "SINGLE_CHOICE", "\"good\"", 124L),
                ),
            )
            assertEquals(2, upgraded.reportDao().fieldValues("active-v8").size +
                upgraded.reportDao().fieldValues("pending-v8").size)
        } finally {
            upgraded.close()
        }

        upgraded = ReportDatabase.open(context, name)
        try {
            assertEquals("\"Rak stabil\"", upgraded.reportDao().fieldValues("active-v8").single().valueJson)
            assertEquals(1, upgraded.reportDao().deletePendingReport("pending-v8"))
            assertTrue(upgraded.reportDao().fieldValues("pending-v8").isEmpty())
        } finally {
            upgraded.close()
        }
    }



    @Test
    fun injectedFailureAfterV8ToV9BodyLeavesFixtureReadableAndRetryable() {
        val name = "room_fields_rollback_${UUID.randomUUID().toString().replace("-", "")}.db"
        databaseNames += name
        val previous = migrationTestHelper.createDatabase(name, 8)
        previous.execSQL(
            "INSERT INTO projects(id, name, createdAtEpochMs, updatedAtEpochMs, isArchived) " +
                "VALUES('legacy-previous-reports', 'Laporan Sebelumnya', 1, 1, 0)",
        )
        seedReports(previous, 8, "rollback-active")
        seedPhotos(previous, 8, "rollback-active")
        val reportBefore = rows(previous, "reports")
        val photosBefore = rows(previous, "photos")
        previous.close()

        val injected = IllegalStateException("injected failure after v8-to-v9 migration body")
        val failingMigration = object : Migration(8, 9) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                // Mirror the current 8→9 DDL for a deterministic Room rollback probe;
                // recovery is then retried through the production ReportDatabase chain.
                database.execSQL(
                    "CREATE TABLE IF NOT EXISTS `report_field_values` (" +
                        "`reportId` TEXT NOT NULL, `fieldId` TEXT NOT NULL, " +
                        "`valueType` TEXT NOT NULL, `valueJson` TEXT NOT NULL, " +
                        "`updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`reportId`, `fieldId`), " +
                        "FOREIGN KEY(`reportId`) REFERENCES `reports`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_report_field_values_reportId` " +
                        "ON `report_field_values` (`reportId`)",
                )
                throw injected
            }
        }
        val failedOpen = Room.databaseBuilder(context, ReportDatabase::class.java, name)
            .addMigrations(failingMigration, *ReportDatabase.migrationsForTests().filter { it.startVersion >= 9 }.toTypedArray())
            .build()
        val failure = runCatching { failedOpen.openHelper.writableDatabase }.exceptionOrNull()
        failedOpen.close()
        assertTrue(
            "The injected v8-to-v9 failure must escape Room's migration transaction. Actual: " +
                (failure?.stackTraceToString() ?: "no exception"),
            generateSequence(failure) { it.cause }.any { it === injected },
        )

        val raw = SQLiteDatabase.openDatabase(
            context.getDatabasePath(name).absolutePath,
            null,
            SQLiteDatabase.OPEN_READWRITE,
        )
        try {
            assertEquals(8, raw.version)
            assertEquals(reportBefore, rawRows(raw, "reports"))
            assertEquals(photosBefore, rawRows(raw, "photos"))
            assertEquals(
                0,
                rawScalarInt(
                    raw,
                    "SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name='report_field_values'",
                ),
            )
            assertEquals(0, rawForeignKeyViolations(raw))
        } finally {
            raw.close()
        }

        val retried = ReportDatabase.open(context, name)
        try {
            val database = retried.openHelper.writableDatabase
            assertEquals(11, scalarInt(database, "PRAGMA user_version"))
            assertEquals(reportBefore, rows(database, "reports", reportBefore.first().keys.toList()))
            assertEquals(photosBefore, rows(database, "photos", photosBefore.first().keys.toList()))
            assertEquals(0, scalarInt(database, "SELECT COUNT(*) FROM report_field_values"))
            assertTrue(foreignKeyViolations(database).isEmpty())
            assertTrue(indexNames(database, "report_field_values").contains("index_report_field_values_reportId"))
        } finally {
            retried.close()
        }
    }


    @Test
    fun failureImmediatelyBeforeFirstSwapRollsBackStagedCopiesAndCanRetry() {
        val name = "room_project_pre_swap_${UUID.randomUUID().toString().replace("-", "")}.db"
        databaseNames += name
        val previous = migrationTestHelper.createDatabase(name, 7)
        seedReports(previous, 7, "pre-swap-active")
        seedPhotos(previous, 7, "pre-swap-active")
        val reportBefore = rows(previous, "reports")
        val photosBefore = rows(previous, "photos")
        previous.close()

        val injected = IllegalStateException("injected immediately before first table swap")
        var injectedAtBoundary = false
        val failingMigration = object : Migration(7, 8) {
            override fun migrate(database: SupportSQLiteDatabase) {
                val interceptingDatabase = Proxy.newProxyInstance(
                    SupportSQLiteDatabase::class.java.classLoader,
                    arrayOf(SupportSQLiteDatabase::class.java),
                ) { _, method, args ->
                    val sql = args?.firstOrNull() as? String
                    if (method.name == "execSQL" && sql?.trim() == "DROP TABLE `photos`") {
                        assertTrue(tableExists(database, "reports_v8"))
                        assertTrue(tableExists(database, "photos_v8"))
                        assertEquals(reportBefore.size, scalarInt(database, "SELECT COUNT(*) FROM reports_v8"))
                        assertEquals(photosBefore.size, scalarInt(database, "SELECT COUNT(*) FROM photos_v8"))
                        assertTrue(tableExists(database, "reports"))
                        assertTrue(tableExists(database, "photos"))
                        injectedAtBoundary = true
                        throw injected
                    }
                    try {
                        method.invoke(database, *(args ?: emptyArray()))
                    } catch (failure: InvocationTargetException) {
                        throw failure.targetException
                    }
                } as SupportSQLiteDatabase
                ProjectMigration7To8.migration.migrate(interceptingDatabase)
            }
        }
        val failingOpen = Room.databaseBuilder(context, ReportDatabase::class.java, name)
            .addMigrations(failingMigration, *ReportDatabase.migrationsForTests().filter { it.startVersion >= 8 }.toTypedArray())
            .build()
        val failure = runCatching { failingOpen.openHelper.writableDatabase }.exceptionOrNull()
        failingOpen.close()
        assertTrue("The pre-swap failpoint must be reached after both copies are complete.", injectedAtBoundary)
        assertTrue(
            "The injected failure must escape Room's migration transaction.",
            generateSequence(failure) { it.cause }.any { it === injected },
        )

        val raw = SQLiteDatabase.openDatabase(
            context.getDatabasePath(name).absolutePath,
            null,
            SQLiteDatabase.OPEN_READWRITE,
        )
        try {
            assertEquals(7, raw.version)
            assertEquals(reportBefore, rawRows(raw, "reports"))
            assertEquals(photosBefore, rawRows(raw, "photos"))
            assertEquals(0, rawScalarInt(raw, "SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name='projects'"))
            assertEquals(
                0,
                rawScalarInt(raw, "SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name IN ('reports_v8', 'photos_v8')"),
            )
            assertEquals(0, rawForeignKeyViolations(raw))
        } finally {
            raw.close()
        }

        val retried = ReportDatabase.open(context, name)
        try {
            val database = retried.openHelper.writableDatabase
            assertEquals(11, scalarInt(database, "PRAGMA user_version"))
            assertEquals(reportBefore, rows(database, "reports", reportBefore.first().keys.toList()))
            assertEquals(photosBefore, rows(database, "photos", photosBefore.first().keys.toList()))
            assertTrue(foreignKeyViolations(database).isEmpty())
        } finally {
            retried.close()
        }
    }

    @Test
    fun registeredV9FixtureSurvivesHostOrchestratedProcessRestart() = runBlocking {
        val args = InstrumentationRegistry.getArguments()
        val phase = args.getString("room8RestartPhase")
        assumeTrue("Host must select prepare, verify, or cleanup phase", phase in setOf("prepare", "verify", "cleanup"))
        val token = requireNotNull(args.getString("room8RestartToken"))
        require(Regex("[0-9a-f]{32}").matches(token))
        val databaseName = "room8_restart_$token.db"
        val activeKey = "room8_active_$token"
        val fixtureDirectory = File(context.filesDir, "room8-restart-$token")
        val manifestFile = File(context.filesDir, "room8-restart-$token.properties")
        if (phase == "cleanup") return@runBlocking

        if (phase == "prepare") {
            assertFalse("UUID fixture DB must not pre-exist", context.getDatabasePath(databaseName).exists())
            assertFalse("UUID fixture directory must not pre-exist", fixtureDirectory.exists())
            val previous = migrationTestHelper.createDatabase(databaseName, 7)
            seedReports(previous, 7, "active-v7")
            seedPhotos(previous, 7, "active-v7")
            fixtureDirectory.mkdirs()

            val templateBytes = listOf(
                """{"id":"custom.fixture","revision":3,"title":"Synthetic template A"}""".toByteArray(),
                """{"id":"custom.fixture","revision":4,"title":"Synthetic template B"}""".toByteArray(),
            )
            val templateFiles = templateBytes.mapIndexed { index, bytes ->
                File(fixtureDirectory, "template-$index.json").apply { writeBytes(bytes) }
            }
            previous.execSQL(
                "UPDATE reports SET templateDefinitionSha256=? WHERE id=?",
                arrayOf(digestBytes(templateBytes[0]), "active-v7"),
            )
            previous.execSQL(
                "UPDATE reports SET templateDefinitionSha256=? WHERE id=?",
                arrayOf(digestBytes(templateBytes[1]), "pending-v7"),
            )
            val photoFiles = (0..1).map { index ->
                val file = File(fixtureDirectory, "photo-$index.bin")
                val bytes = "synthetic-room8-photo-$token-$index".toByteArray()
                file.writeBytes(bytes)
                previous.execSQL(
                    "UPDATE photos SET sourceRelativePath=?, sourceSha256=?, byteSize=? WHERE id=?",
                    arrayOf<Any?>(
                        "room8-restart-$token/${file.name}",
                        digestBytes(bytes),
                        bytes.size.toLong(),
                        "photo-7-$index",
                    ),
                )
                file
            }
            val exportFile = File(fixtureDirectory, "export-snapshot.pdf").apply {
                writeBytes("synthetic room migration export snapshot".toByteArray())
            }
            val reportsBeforeMigration = rows(previous, "reports")
            val photosBeforeMigration = rows(previous, "photos")
            previous.close()
            PreferenceActiveReportStore(context, activeKey).set("active-v7")

            val migrated = ReportDatabase.open(context, databaseName)
            val expectedReportDigest: String
            val expectedPhotoDigest: String
            try {
                assertEquals(2, migrated.reportDao().all().size)
                val database = migrated.openHelper.writableDatabase
                assertEquals(11, scalarInt(database, "PRAGMA user_version"))
                assertEquals(1, scalarInt(database, "SELECT COUNT(*) FROM projects"))
                assertTrue(foreignKeyViolations(database).isEmpty())
                val migratedReports = rows(database, "reports")
                val migratedPhotos = rows(database, "photos")
                assertEquals(2, migratedReports.size)
                assertEquals(2, migratedPhotos.size)
                assertEquals(reportsBeforeMigration.map { it["id"] }.toSet(), migratedReports.map { it["id"] }.toSet())
                assertEquals(photosBeforeMigration.map { it["id"] }.toSet(), migratedPhotos.map { it["id"] }.toSet())
                expectedReportDigest = digestRows(migratedReports)
                expectedPhotoDigest = digestRows(migratedPhotos)
            } finally {
                migrated.close()
            }

            val files = templateFiles + photoFiles + exportFile
            val manifest = Properties().apply {
                setProperty("databaseName", databaseName)
                setProperty("activeKey", activeKey)
                setProperty("activeReportId", "active-v7")
                setProperty("reportDigest", expectedReportDigest)
                setProperty("photoDigest", expectedPhotoDigest)
                setProperty("fileCount", files.size.toString())
                files.forEachIndexed { index, file ->
                    setProperty("file.$index", file.name)
                    setProperty("fileHash.$index", digestBytes(file.readBytes()))
                }
            }
            manifestFile.outputStream().use { manifest.store(it, "Synthetic Room-v8 process-restart fixture") }
            return@runBlocking
        }

        assertTrue("Prepare manifest must survive the host process stop", manifestFile.isFile)
        val manifest = Properties().apply { manifestFile.inputStream().use(::load) }
        assertEquals(databaseName, manifest.getProperty("databaseName"))
        assertEquals(activeKey, manifest.getProperty("activeKey"))
        val reopened = ReportDatabase.open(context, databaseName)
        try {
            val reports = reopened.reportDao().all()
            assertEquals(2, reports.size)
            val database = reopened.openHelper.writableDatabase
            assertEquals(11, scalarInt(database, "PRAGMA user_version"))
            assertEquals(
                "07a55d86afcb1958c4ef9f86c7a2b3da",
                scalarText(database, "SELECT identity_hash FROM room_master_table WHERE id=42"),
            )
            assertEquals(1, scalarInt(database, "SELECT COUNT(*) FROM projects"))
            assertEquals(2, scalarInt(database, "SELECT COUNT(*) FROM reports WHERE projectId='legacy-previous-reports'"))
            assertEquals(manifest.getProperty("reportDigest"), digestRows(rows(database, "reports")))
            assertEquals(manifest.getProperty("photoDigest"), digestRows(rows(database, "photos")))
            assertTrue(foreignKeyViolations(database).isEmpty())
            assertEquals(setOf("projects"), foreignKeyParents(database, "reports"))
            assertEquals(setOf("reports"), foreignKeyParents(database, "photos"))
            assertEquals("active-v7", PreferenceActiveReportStore(context, activeKey).get())
            assertEquals(manifest.getProperty("activeReportId"), PreferenceActiveReportStore(context, activeKey).get())
        } finally {
            reopened.close()
        }
        repeat(manifest.getProperty("fileCount").toInt()) { index ->
            val file = File(fixtureDirectory, requireNotNull(manifest.getProperty("file.$index")))
            assertTrue("Synthetic referenced fixture must survive restart: ${file.name}", file.isFile)
            assertEquals(manifest.getProperty("fileHash.$index"), digestBytes(file.readBytes()))
        }
        room8RestartVerified = true
    }


    @Test
    fun insufficientStoragePreflightRefusesBeforeStagingAndPreservesV7ForRetry() {
        val name = "room_project_low_space_${UUID.randomUUID().toString().replace("-", "")}.db"
        databaseNames += name
        val previous = migrationTestHelper.createDatabase(name, 7)
        seedReports(previous, 7, "low-space-active")
        seedPhotos(previous, 7, "low-space-active")
        val reportBefore = rows(previous, "reports")
        val photosBefore = rows(previous, "photos")
        previous.close()

        var probedDatabasePath: String? = null
        val lowSpaceMigration = ProjectMigration7To8.migrationWithAvailableSpace { path ->
            probedDatabasePath = path
            0L
        }
        val lowSpaceOpen = Room.databaseBuilder(context, ReportDatabase::class.java, name)
            .addMigrations(lowSpaceMigration, *ReportDatabase.migrationsForTests().filter { it.startVersion >= 8 }.toTypedArray())
            .build()
        val failure = runCatching { lowSpaceOpen.openHelper.writableDatabase }.exceptionOrNull()
        lowSpaceOpen.close()
        assertTrue("The preflight must inspect this disposable database path.", !probedDatabasePath.isNullOrBlank())
        val failureChain = generateSequence(failure) { it.cause }
            .joinToString(" <- ") { "${it.javaClass.simpleName}: ${it.message}" }
        assertTrue(
            "The error must explain that migration is recoverable after freeing storage. Failure chain: $failureChain",
            failureChain.contains("Insufficient free storage") &&
                failureChain.contains("Free space and retry"),
        )

        val raw = SQLiteDatabase.openDatabase(
            context.getDatabasePath(name).absolutePath,
            null,
            SQLiteDatabase.OPEN_READWRITE,
        )
        try {
            assertEquals(7, raw.version)
            assertEquals(reportBefore, rawRows(raw, "reports"))
            assertEquals(photosBefore, rawRows(raw, "photos"))
            assertEquals(0, rawScalarInt(raw, "SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name='projects'"))
            assertEquals(
                0,
                rawScalarInt(raw, "SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name IN ('reports_v8', 'photos_v8')"),
            )
            assertEquals(0, rawForeignKeyViolations(raw))
        } finally {
            raw.close()
        }

        val retried = ReportDatabase.open(context, name)
        try {
            val database = retried.openHelper.writableDatabase
            assertEquals(11, scalarInt(database, "PRAGMA user_version"))
            assertEquals(reportBefore, rows(database, "reports", reportBefore.first().keys.toList()))
            assertEquals(photosBefore, rows(database, "photos", photosBefore.first().keys.toList()))
            assertTrue(foreignKeyViolations(database).isEmpty())
        } finally {
            retried.close()
        }
    }
    private fun digestRows(rows: List<Map<String, String?>>): String = digestBytes(
        rows.joinToString("\n") { row ->
            row.toSortedMap().entries.joinToString("\u001f") { (key, value) ->
                "$key\u001e${value ?: "<null>"}"
            }
        }.toByteArray(),
    )

    private fun digestBytes(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { byte ->
            "%02x".format(byte.toInt() and 0xff)
        }
    private fun seedReports(database: androidx.sqlite.db.SupportSQLiteDatabase, version: Int, activeReportId: String) {
        val columns = "id, templateId, templateSchemaVersion, templateContentRevision, templateDefinitionSha256, " +
            "templateName, title, jobDate, staffName, locationText, createdAtEpochMs, updatedAtEpochMs, revision, status, deleteState"
        val values = "?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?"
        database.execSQL(
            "INSERT INTO reports($columns) VALUES($values)",
            arrayOf<Any?>(
                activeReportId,
                "custom.v$version",
                version,
                version + 2,
                "a".repeat(64),
                "Fixture $version",
                "Pekerjaan Ω $version",
                "2026-10-28",
                "Petugas sintetis",
                "Lokasi uji — offline",
                1_000L,
                1_100L,
                7,
                "COMPLETE",
                "ACTIVE",
            ),
        )
        database.execSQL(
            "INSERT INTO reports($columns) VALUES($values)",
            arrayOf<Any?>(
                "pending-v$version",
                "builtin.inspection",
                1,
                3,
                "b".repeat(64),
                "Inspection",
                "Pending review",
                "2026-10-27",
                "",
                null,
                900L,
                950L,
                2,
                "DRAFT",
                "DELETE_PENDING",
            ),
        )
        if (version >= 3) {
            database.execSQL(
                "UPDATE reports SET photoOrderMode='MANUAL' WHERE id=?",
                arrayOf(activeReportId),
            )
        }
        if (version >= 5) {
            database.execSQL(
                "UPDATE reports SET photoWatermarkConfigVersion=1, " +
                    "photoWatermarkConfigJson='fixture-watermark', allowDeviceGps=1, readExifGps=1, " +
                    "watermarkGps=1, locationPolicyVersion=3 WHERE id=?",
                arrayOf(activeReportId),
            )
        }
        if (version >= 7) {
            database.execSQL("UPDATE reports SET notes='Retain notes Ω' WHERE id=?", arrayOf(activeReportId))
        }
    }

    private fun seedPhotos(database: androidx.sqlite.db.SupportSQLiteDatabase, version: Int, reportId: String) {
        val columns = "id, reportId, sourceRelativePath, sourceKind, sourceSha256, mimeType, byteSize, " +
            "pixelWidth, pixelHeight, captureTimeUtcEpochMs, importedAtEpochMs, orientationDegrees, sortOrder, processingStatus"
        val values = "?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?"
        repeat(2) { index ->
            val id = "photo-$version-$index"
            database.execSQL(
                "INSERT INTO photos($columns) VALUES($values)",
                arrayOf<Any?>(
                    id,
                    reportId,
                    "fixture/v$version/$id.jpg",
                    "IMPORT",
                    ("c" + index).repeat(32),
                    "image/jpeg",
                    123L + index,
                    16 + index,
                    12 + index,
                    1_000L + index,
                    1_200L + index,
                    if (index == 0) 90 else 0,
                    if (index == 0) Int.MIN_VALUE else Int.MAX_VALUE,
                    "SOURCE_SAVED",
                ),
            )
            if (version >= 3) {
                database.execSQL(
                    "UPDATE photos SET categoryId=?, caption=? WHERE id=?",
                    arrayOf("category-$index", "Caption Ω $index", id),
                )
            }
            if (version >= 4) {
                database.execSQL(
                    "UPDATE photos SET layoutPlacementJson=? WHERE id=?",
                    arrayOf("placement-$index", id),
                )
            }
            if (version >= 5) {
                database.execSQL(
                    "UPDATE photos SET latitude=?, longitude=?, locationAccuracyMeters=?, " +
                        "locationCapturedAtEpochMs=?, locationSource=?, derivativeRelativePath=? WHERE id=?",
                    arrayOf<Any?>(10.0 + index, 20.0 + index, 3.5, 1_300L, "EXIF", "fixture/derivative-$index.jpg", id),
                )
            }
            if (version >= 6 && index == 1) {
                database.execSQL("UPDATE photos SET deleteState='DELETE_PENDING' WHERE id=?", arrayOf(id))
            }
        }
    }

    private fun rows(
        database: androidx.sqlite.db.SupportSQLiteDatabase,
        table: String,
        columns: List<String>? = null,
    ): List<Map<String, String?>> {
        val selectedColumns = columns?.joinToString(", ") { "`$it`" } ?: "*"
        return database.query("SELECT $selectedColumns FROM `$table` ORDER BY id").use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(cursor.columnNames.indices.associate { index ->
                        cursor.getColumnName(index) to if (cursor.isNull(index)) null else cursor.getString(index)
                    })
                }
            }
        }
    }
    private fun rawRows(database: SQLiteDatabase, table: String): List<Map<String, String?>> =
        database.rawQuery("SELECT * FROM `$table` ORDER BY id", null).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(cursor.columnNames.indices.associate { index ->
                        cursor.getColumnName(index) to if (cursor.isNull(index)) null else cursor.getString(index)
                    })
                }
            }
        }

    private fun rawScalarInt(database: SQLiteDatabase, sql: String): Int =
        database.rawQuery(sql, null).use { cursor ->
            check(cursor.moveToFirst()) { "No result for $sql" }
            cursor.getInt(0)
        }

    private fun rawForeignKeyViolations(database: SQLiteDatabase): Int =
        database.rawQuery("PRAGMA foreign_key_check", null).use { cursor ->
            var count = 0
            while (cursor.moveToNext()) count++
            count
        }


    private fun scalarInt(database: androidx.sqlite.db.SupportSQLiteDatabase, sql: String): Int =
        database.query(sql).use { cursor ->
            check(cursor.moveToFirst()) { "No result for $sql" }
            cursor.getInt(0)
        }

    private fun scalarText(database: androidx.sqlite.db.SupportSQLiteDatabase, sql: String): String =
        database.query(sql).use { cursor ->
            check(cursor.moveToFirst()) { "No result for $sql" }
            cursor.getString(0)
        }

    private fun foreignKeyViolations(database: androidx.sqlite.db.SupportSQLiteDatabase): List<String> =
        database.query("PRAGMA foreign_key_check").use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add((0 until cursor.columnCount).joinToString("|") { cursor.getString(it) })
                }
            }
        }

    private fun foreignKeyParents(database: androidx.sqlite.db.SupportSQLiteDatabase, table: String): Set<String> =
        database.query("PRAGMA foreign_key_list(`$table`)").use { cursor ->
            buildSet {
                val tableColumn = cursor.getColumnIndexOrThrow("table")
                while (cursor.moveToNext()) add(cursor.getString(tableColumn))
            }
        }

    private fun indexNames(database: androidx.sqlite.db.SupportSQLiteDatabase, table: String): Set<String> =
        database.query("PRAGMA index_list(`$table`)").use { cursor ->
            buildSet {
                val nameColumn = cursor.getColumnIndexOrThrow("name")
                while (cursor.moveToNext()) add(cursor.getString(nameColumn))
            }
        }

    private fun tableExists(database: androidx.sqlite.db.SupportSQLiteDatabase, table: String): Boolean =
        scalarInt(database, "SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name='$table'") > 0
}
