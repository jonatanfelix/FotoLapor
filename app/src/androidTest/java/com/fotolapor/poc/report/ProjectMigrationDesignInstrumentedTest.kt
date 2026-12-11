package com.fotolapor.poc.report

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.util.UUID
import java.util.Properties

@RunWith(AndroidJUnit4::class)
class ProjectMigrationDesignInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val restartPhase by lazy {
        InstrumentationRegistry.getArguments().getString("migrationRestartPhase")
    }
    private val token by lazy {
        val supplied = InstrumentationRegistry.getArguments().getString("migrationRestartToken")
        if (supplied == null) UUID.randomUUID().toString().replace("-", "") else {
            require(Regex("[0-9a-f]{32}").matches(supplied)) { "migrationRestartToken must be 32 lowercase hex characters" }
            supplied
        }
    }
    private val databaseName by lazy { "project_migration_$token.db" }
    private val backupDatabaseName by lazy { "project_migration_backup_$token.db" }
    private val activeKey by lazy { "project_migration_active_$token" }
    private val fixtureDirectoryName by lazy { "project-migration-fixture-$token" }
    private val exportDirectoryName by lazy { "project-migration-export-$token" }
    private val restartManifestFile by lazy {
        File(context.filesDir, "project-migration-restart-$token.properties")
    }
    private var restartVerified = false

    @After
    fun cleanup() {
        if (restartPhase == "prepare" || (restartPhase == "verify" && !restartVerified)) return
        runBlocking { PreferenceActiveReportStore(context, activeKey).set(null) }
        context.deleteDatabase(databaseName)
        context.deleteDatabase(backupDatabaseName)
        File(context.filesDir, fixtureDirectoryName).deleteRecursively()
        File(context.cacheDir, exportDirectoryName).deleteRecursively()
        restartManifestFile.delete()
    }
    @Test
    fun directForeignKeyRebuildPreservesLegacyReportAndFileInvariants() = runBlocking {
        val fixture = createPopulatedV7Fixture()
        val raw = openWritableFixture()
        try {
            raw.setForeignKeyConstraintsEnabled(true)
            val reportsBefore = rows(raw, "reports")
            val photosBefore = rows(raw, "photos")
            val photoHashesBefore = fixture.photoFiles.associate { it.name to sha256(it.readBytes()) }
            val templateHashesBefore = fixture.templateFiles.associate { it.name to sha256(it.readBytes()) }
            val exportHashBefore = sha256(fixture.exportFile.readBytes())

            migrateDirectForeignKeyCandidate(raw)

            assertEquals(reportsBefore, rows(raw, "reports").map { it - "projectId" })
            assertEquals(photosBefore, rows(raw, "photos"))
            assertEquals(3, scalarInt(raw, "SELECT COUNT(*) FROM reports"))
            assertEquals(1, scalarInt(raw, "SELECT COUNT(*) FROM projects"))
            assertEquals(0, scalarInt(raw, "SELECT COUNT(*) FROM reports r LEFT JOIN projects p ON p.id = r.projectId WHERE p.id IS NULL"))
            assertEquals(1, scalarInt(raw, "SELECT COUNT(*) FROM projects WHERE id = 'legacy-previous-reports' AND name = 'Laporan Sebelumnya' AND isArchived = 0"))
            assertEquals(1_000L, scalarLong(raw, "SELECT createdAtEpochMs FROM projects WHERE id = 'legacy-previous-reports'"))
            assertEquals(1_000L, scalarLong(raw, "SELECT updatedAtEpochMs FROM projects WHERE id = 'legacy-previous-reports'"))
            assertTrue(foreignKeyViolations(raw).isEmpty())
            assertTrue(indexNames(raw, "reports").containsAll(setOf("index_reports_jobDate", "index_reports_projectId")))
            assertTrue(indexNames(raw, "photos").containsAll(setOf(
                "index_photos_reportId_sortOrder",
                "index_photos_reportId_captureTimeUtcEpochMs",
                "index_photos_sourceSha256",
            )))
            assertEquals(setOf("reports"), foreignKeyParents(raw, "photos"))
            assertEquals(setOf("projects"), foreignKeyParents(raw, "reports"))
            assertTrue(reportColumnIsNotNull(raw, "projectId"))
            assertEquals(setOf("RESTRICT"), foreignKeyDeleteActions(raw, "reports"))
            assertEquals(setOf("RESTRICT"), foreignKeyDeleteActions(raw, "photos"))
            assertEquals(1, scalarInt(raw, "SELECT COUNT(*) FROM reports WHERE id = '${fixture.activeReportId}'"))
            assertEquals(photoHashesBefore, fixture.photoFiles.associate { it.name to sha256(it.readBytes()) })
            assertEquals(templateHashesBefore, fixture.templateFiles.associate { it.name to sha256(it.readBytes()) })
            assertEquals(exportHashBefore, sha256(fixture.exportFile.readBytes()))
            assertEquals(fixture.activeReportId, PreferenceActiveReportStore(context, activeKey).get())
            assertEquals(7, scalarInt(raw, "PRAGMA user_version"))
        } finally {
            raw.close()
        }
    }

    @Test
    fun emptyV7FixtureDoesNotSeedAnUnattachedLegacyProjectInCandidate() {
        createV7Database(emptyList(), emptyList())

        val raw = openWritableFixture()
        try {
            assertEquals(7, scalarInt(raw, "PRAGMA user_version"))
            assertEquals(0, scalarInt(raw, "SELECT COUNT(*) FROM reports"))
            assertEquals(0, scalarInt(raw, "SELECT COUNT(*) FROM photos"))

            migrateDirectForeignKeyCandidate(raw)

            assertEquals(0, scalarInt(raw, "SELECT COUNT(*) FROM reports"))
            assertEquals(0, scalarInt(raw, "SELECT COUNT(*) FROM photos"))
            assertEquals(0, scalarInt(raw, "SELECT COUNT(*) FROM projects"))
            assertTrue(foreignKeyViolations(raw).isEmpty())
            assertTrue(indexNames(raw, "reports").containsAll(setOf("index_reports_jobDate", "index_reports_projectId")))
            assertTrue(indexNames(raw, "photos").contains("index_photos_reportId_sortOrder"))
            assertEquals(7, scalarInt(raw, "PRAGMA user_version"))
        } finally {
            raw.close()
        }
    }

    @Test
    fun directForeignKeyCandidatePreservesExtremePhotoOrdersAndUniqueConstraint() {
        val fixture = createPopulatedV7Fixture()
        val raw = openWritableFixture()
        try {
            raw.setForeignKeyConstraintsEnabled(true)
            raw.execSQL(
                "UPDATE photos SET sortOrder = ? WHERE id = ?",
                arrayOf<Any?>(Int.MIN_VALUE, fixture.photos[0].id),
            )
            raw.execSQL(
                "UPDATE photos SET sortOrder = ? WHERE id = ?",
                arrayOf<Any?>(Int.MAX_VALUE, fixture.photos[1].id),
            )
            val photosBefore = rows(raw, "photos")

            migrateDirectForeignKeyCandidate(raw)

            assertEquals(photosBefore, rows(raw, "photos"))
            assertEquals(1, scalarInt(raw, "SELECT COUNT(*) FROM photos WHERE sortOrder = ${Int.MIN_VALUE}"))
            assertEquals(1, scalarInt(raw, "SELECT COUNT(*) FROM photos WHERE sortOrder = ${Int.MAX_VALUE}"))
            val duplicateOrderFailure = runCatching {
                raw.execSQL(
                    "UPDATE photos SET sortOrder = ? WHERE id = ?",
                    arrayOf<Any?>(Int.MIN_VALUE, fixture.photos[1].id),
                )
            }.exceptionOrNull()
            assertTrue(
                "The migrated per-report unique order constraint must reject duplicate positions",
                duplicateOrderFailure is SQLiteConstraintException,
            )
            assertTrue(foreignKeyViolations(raw).isEmpty())
            assertEquals(7, scalarInt(raw, "PRAGMA user_version"))
        } finally {
            raw.close()
        }
    }

    @Test
    fun associationTableDoesNotEnforceExactlyOneProjectPerReport() {
        createPopulatedV7Fixture()
        val raw = openWritableFixture()
        try {
            raw.setForeignKeyConstraintsEnabled(true)
            raw.beginTransaction()
            try {
                raw.execSQL(projectsTableSql())
                raw.execSQL(
                    "CREATE TABLE report_projects (reportId TEXT NOT NULL PRIMARY KEY, projectId TEXT NOT NULL, " +
                        "FOREIGN KEY(reportId) REFERENCES reports(id) ON UPDATE NO ACTION ON DELETE RESTRICT, " +
                        "FOREIGN KEY(projectId) REFERENCES projects(id) ON UPDATE NO ACTION ON DELETE RESTRICT)",
                )
                raw.execSQL(
                    "INSERT INTO projects(id, name, createdAtEpochMs, updatedAtEpochMs, isArchived) VALUES(?, ?, ?, ?, 0)",
                    arrayOf<Any?>("legacy-previous-reports", "Laporan Sebelumnya", 1_000L, 1_000L),
                )
                raw.execSQL(
                    "INSERT INTO report_projects(reportId, projectId) SELECT id, ? FROM reports WHERE id != ?",
                    arrayOf("legacy-previous-reports", "${token}_pending"),
                )
                raw.setTransactionSuccessful()
            } finally {
                raw.endTransaction()
            }
            assertEquals(1, scalarInt(raw,
                "SELECT COUNT(*) FROM reports r LEFT JOIN report_projects rp ON rp.reportId = r.id WHERE rp.reportId IS NULL",
            ))
            assertTrue(foreignKeyViolations(raw).isEmpty())
        } finally {
            raw.close()
        }
    }

    @Test
    fun injectedFailureAfterStagingLeavesV7DatabaseReadable() = runBlocking {
        val fixture = createPopulatedV7Fixture()
        val reportsBefore = openWritableFixture().use { rows(it, "reports") }
        val photosBefore = openWritableFixture().use { rows(it, "photos") }
        val fileHashesBefore = (fixture.photoFiles + fixture.templateFiles + fixture.exportFile)
            .associate { it.absolutePath to sha256(it.readBytes()) }
        val raw = openWritableFixture()
        try {
            raw.setForeignKeyConstraintsEnabled(true)
            val failed = runCatching { migrateDirectForeignKeyCandidate(raw, failAfterStaging = true) }
                .exceptionOrNull()
            assertTrue("The controlled failpoint must be reached", failed is InjectedMigrationFailure)
            assertFalse(tableExists(raw, "projects"))
            assertFalse(tableExists(raw, "reports_v8"))
            assertFalse(tableExists(raw, "photos_v8"))
            assertEquals(7, scalarInt(raw, "PRAGMA user_version"))
            assertEquals(reportsBefore, rows(raw, "reports"))
            assertEquals(photosBefore, rows(raw, "photos"))
            assertTrue(foreignKeyViolations(raw).isEmpty())
        } finally {
            raw.close()
        }

        val reopened = ReportDatabase.open(context, databaseName)
        try {
            assertEquals(3, reopened.reportDao().all().size)
            assertEquals(3, reopened.photoDao().allPhotosPendingDeletion().size +
                reopened.reportDao().all().sumOf { reopened.photoDao().countForReport(it.id) })
            assertEquals(fixture.activeReportId, PreferenceActiveReportStore(context, activeKey).get())
        } finally {
            reopened.close()
        }
        val fileHashesAfter = (fixture.photoFiles + fixture.templateFiles + fixture.exportFile)
            .associate { it.absolutePath to sha256(it.readBytes()) }
        assertEquals(fileHashesBefore, fileHashesAfter)
    }

    @Test
    fun rollbackFixtureSurvivesHostOrchestratedProcessRestart() = runBlocking {
        val currentPhase = restartPhase
        assumeTrue(
            "Host must select prepare, verify, or cleanup phase",
            currentPhase in setOf("prepare", "verify", "cleanup"),
        )
        if (currentPhase == "cleanup") return@runBlocking

        if (currentPhase == "prepare") {
            val fixture = createPopulatedV7Fixture()
            val reportRowsBefore = openWritableFixture().use { rows(it, "reports") }
            val photoRowsBefore = openWritableFixture().use { rows(it, "photos") }
            val fixtureFiles = fixture.photoFiles + fixture.templateFiles + fixture.exportFile
            val fileHashesBefore = fixtureFiles.associate { it.absolutePath to sha256(it.readBytes()) }
            val raw = openWritableFixture()
            try {
                raw.setForeignKeyConstraintsEnabled(true)
                val failure = runCatching {
                    migrateDirectForeignKeyCandidate(raw, failAfterStaging = true)
                }.exceptionOrNull()
                assertTrue("The controlled failure must occur after candidate staging", failure is InjectedMigrationFailure)
                assertEquals(7, scalarInt(raw, "PRAGMA user_version"))
                assertFalse(tableExists(raw, "projects"))
                assertFalse(tableExists(raw, "reports_v8"))
                assertFalse(tableExists(raw, "photos_v8"))
                assertEquals(rowDigest(reportRowsBefore), rowDigest(rows(raw, "reports")))
                assertEquals(rowDigest(photoRowsBefore), rowDigest(rows(raw, "photos")))
                assertTrue(foreignKeyViolations(raw).isEmpty())
            } finally {
                raw.close()
            }

            val manifest = Properties().apply {
                setProperty("databaseName", databaseName)
                setProperty("activeKey", activeKey)
                setProperty("activeReportId", fixture.activeReportId)
                setProperty("reportRowsSha256", rowDigest(reportRowsBefore))
                setProperty("photoRowsSha256", rowDigest(photoRowsBefore))
                setProperty("fixtureFileCount", fileHashesBefore.size.toString())
                fileHashesBefore.entries.sortedBy { it.key }.forEachIndexed { index, entry ->
                    setProperty("fixtureFile.$index.path", entry.key)
                    setProperty("fixtureFile.$index.sha256", entry.value)
                }
            }
            restartManifestFile.outputStream().use {
                manifest.store(it, "Synthetic Room-v7 fixture; contains no user data")
            }
            return@runBlocking
        }

        assertEquals("verify", currentPhase)
        assertTrue("Prepare-phase manifest must survive until verification", restartManifestFile.isFile)
        val manifest = Properties().apply {
            restartManifestFile.inputStream().use(::load)
        }
        assertEquals(databaseName, manifest.getProperty("databaseName"))
        assertEquals(activeKey, manifest.getProperty("activeKey"))

        val reopened = ReportDatabase.open(context, databaseName)
        try {
            val reports = reopened.reportDao().all()
            assertEquals(3, reports.size)
            val photoCount = reopened.photoDao().allPhotosPendingDeletion().size +
                reports.sumOf { reopened.photoDao().countForReport(it.id) }
            assertEquals(3, photoCount)
            assertEquals(
                manifest.getProperty("activeReportId"),
                PreferenceActiveReportStore(context, activeKey).get(),
            )
        } finally {
            reopened.close()
        }

        val raw = openWritableFixture()
        try {
            assertEquals(7, scalarInt(raw, "PRAGMA user_version"))
            assertEquals(manifest.getProperty("reportRowsSha256"), rowDigest(rows(raw, "reports")))
            assertEquals(manifest.getProperty("photoRowsSha256"), rowDigest(rows(raw, "photos")))
            assertFalse(tableExists(raw, "projects"))
            assertFalse(tableExists(raw, "reports_v8"))
            assertFalse(tableExists(raw, "photos_v8"))
            assertTrue(foreignKeyViolations(raw).isEmpty())
        } finally {
            raw.close()
        }

        val fileCount = manifest.getProperty("fixtureFileCount").toInt()
        repeat(fileCount) { index ->
            val file = File(requireNotNull(manifest.getProperty("fixtureFile.$index.path")))
            assertTrue("Synthetic fixture file must remain present: ${file.name}", file.isFile)
            assertEquals(
                manifest.getProperty("fixtureFile.$index.sha256"),
                sha256(file.readBytes()),
            )
        }
        restartVerified = true
    }



    @Test
    fun checkpointedClosedWalV7CopyReopensAndPreservesRows() = runBlocking {
        val fixture = createPopulatedV7Fixture()
        val databaseFile = context.getDatabasePath(databaseName)
        val marker = "wal-backup-marker-$token"
        var expectedReports: List<Map<String, String?>> = emptyList()
        var expectedPhotos: List<Map<String, String?>> = emptyList()

        val source = openWritableFixture()
        try {
            val journalMode = source.rawQuery("PRAGMA journal_mode=WAL", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                cursor.getString(0).lowercase()
            }
            assertEquals("wal", journalMode)
            source.rawQuery("PRAGMA wal_autocheckpoint=0", null).close()
            source.execSQL(
                "UPDATE reports SET notes = ? WHERE id = ?",
                arrayOf<Any?>(marker, fixture.activeReportId),
            )
            assertEquals(
                marker,
                source.rawQuery(
                    "SELECT notes FROM reports WHERE id = ?",
                    arrayOf(fixture.activeReportId),
                ).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    cursor.getString(0)
                },
            )
            val walFile = File(databaseFile.absolutePath + "-wal")
            assertTrue("The committed fixture update must be present in a non-empty WAL", walFile.isFile && walFile.length() > 0L)
            expectedReports = rows(source, "reports")
            expectedPhotos = rows(source, "photos")
            assertEquals(
                "ok",
                source.rawQuery("PRAGMA quick_check", null).use { cursor ->
                    assertTrue(cursor.moveToFirst())
                    cursor.getString(0)
                },
            )
            assertTrue(foreignKeyViolations(source).isEmpty())

            val checkpoint = source.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                Triple(cursor.getInt(0), cursor.getInt(1), cursor.getInt(2))
            }
            assertEquals("Checkpoint must not report a busy reader", 0, checkpoint.first)
            assertEquals("All WAL frames must be checkpointed", checkpoint.second, checkpoint.third)
        } finally {
            source.close()
        }

        val backupFile = context.getDatabasePath(backupDatabaseName).apply {
            parentFile?.mkdirs()
        }
        assertTrue(databaseFile.isFile)
        assertTrue("Backup must be a separate file", databaseFile.absolutePath != backupFile.absolutePath)
        databaseFile.copyTo(backupFile, overwrite = false)
        assertEquals(sha256(databaseFile.readBytes()), sha256(backupFile.readBytes()))

        val copied = SQLiteDatabase.openDatabase(
            backupFile.absolutePath,
            null,
            SQLiteDatabase.OPEN_READWRITE,
        )
        try {
            assertEquals(7, scalarInt(copied, "PRAGMA user_version"))
            assertEquals("ok", copied.rawQuery("PRAGMA quick_check", null).use { cursor ->
                assertTrue(cursor.moveToFirst())
                cursor.getString(0)
            })
            assertTrue(foreignKeyViolations(copied).isEmpty())
            assertEquals(rowDigest(expectedReports), rowDigest(rows(copied, "reports")))
            assertEquals(rowDigest(expectedPhotos), rowDigest(rows(copied, "photos")))
        } finally {
            copied.close()
        }

        val reopened = ReportDatabase.open(context, backupDatabaseName)
        try {
            val reports = reopened.reportDao().all()
            assertEquals(3, reports.size)
            assertEquals(
                3,
                reopened.photoDao().allPhotosPendingDeletion().size +
                    reports.sumOf { reopened.photoDao().countForReport(it.id) },
            )
            assertEquals(marker, reports.single { it.id == fixture.activeReportId }.notes)
        } finally {
            reopened.close()
        }
        assertEquals(fixture.activeReportId, PreferenceActiveReportStore(context, activeKey).get())
        val fixtureFiles = fixture.photoFiles + fixture.templateFiles + fixture.exportFile
        assertTrue(fixtureFiles.all { it.isFile })
    }
    private fun createPopulatedV7Fixture(): Fixture = runBlocking {
        val fixtureDirectory = File(context.filesDir, fixtureDirectoryName).apply { mkdirs() }
        val templateContents = listOf(
            "{\"id\":\"custom.fixture\",\"revision\":1,\"label\":\"模板一\"}",
            "{\"id\":\"custom.fixture\",\"revision\":2,\"label\":\"Template two\"}",
        )
        val templateFiles = templateContents.mapIndexed { index, content ->
            File(fixtureDirectory, "template-revision-${index + 1}.json").apply { writeText(content) }
        }
        val reports = listOf(
            report("${token}_draft", "Draf résumé 東京", "DRAFT", "ACTIVE", 1_000L, templateFiles[0], "Lokasi 東京", "Catatan 🧰"),
            report("${token}_completed", "Completed — no photos", "COMPLETED", "ACTIVE", 2_000L, templateFiles[1], null, "Tuntas"),
            report("${token}_pending", "Pending delete", "DRAFT", "DELETE_PENDING", 3_000L, templateFiles[0], null, "Pending"),
        )
        val photoSpecifications = listOf(
            Triple(reports[0], 0, "before"),
            Triple(reports[0], 1, "after"),
            Triple(reports[2], 0, "pending"),
        )
        val photoFiles = mutableListOf<File>()
        val photos = photoSpecifications.mapIndexed { index, (report, order, category) ->
            val file = File(fixtureDirectory, "${report.id}-photo-$order.jpg")
            val bytes = writeUniqueJpeg(file, index)
            photoFiles += file
            PhotoEntity(
                id = "${report.id}_photo_$order",
                reportId = report.id,
                sourceRelativePath = "photos/${report.id}/${file.name}",
                sourceKind = if (index == 0) "CAMERA" else "PICKER_IMPORT",
                sourceSha256 = sha256(bytes),
                mimeType = "image/jpeg",
                byteSize = bytes.size.toLong(),
                pixelWidth = 4,
                pixelHeight = 3,
                captureTimeUtcEpochMs = if (index == 1) null else 10_000L + index,
                importedAtEpochMs = 20_000L + index,
                orientationDegrees = if (index == 1) 90 else 0,
                sortOrder = order,
                processingStatus = if (index == 0) "DERIVATIVE_READY" else "SOURCE_SAVED",
                categoryId = category,
                caption = if (index == 1) null else "Keterangan 東京 $index",
                latitude = if (index == 0) -6.2 else null,
                longitude = if (index == 0) 106.8 else null,
                locationAccuracyMeters = if (index == 0) 7.5 else null,
                locationCapturedAtEpochMs = if (index == 0) 15_000L else null,
                locationSource = if (index == 0) "DEVICE" else null,
                derivativeRelativePath = if (index == 0) "derivatives/${file.name}" else null,
                deleteState = if (index == 2) "DELETE_PENDING" else "ACTIVE",
            )
        }
        val exportFile = File(File(context.cacheDir, exportDirectoryName).apply { mkdirs() }, "fixture.pdf")
            .apply { writeBytes("synthetic-export-snapshot".toByteArray()) }
        val activeReportId = reports.first().id
        PreferenceActiveReportStore(context, activeKey).set(activeReportId)

        createV7Database(reports, photos)
        Fixture(reports, photos, photoFiles, templateFiles, exportFile, activeReportId)
    }

    /**
     * Builds a genuine Room-v7 database file with raw SQL (DDL mirrors
     * app/schemas/.../7.json). Creating the fixture through today's Room would
     * produce the current schema (projects table + FK), not the v7 shape these
     * candidate-migration tests exercise.
     */
    private fun createV7Database(reports: List<ReportEntity>, photos: List<PhotoEntity>) {
        val path = context.getDatabasePath(databaseName).absolutePath
        File(path).delete()
        File("$path-wal").delete()
        File("$path-shm").delete()
        File("$path-journal").delete()
        SQLiteDatabase.openOrCreateDatabase(path, null).use { db ->
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `reports` (`id` TEXT NOT NULL, `templateId` TEXT NOT NULL, " +
                    "`templateSchemaVersion` INTEGER NOT NULL, `templateContentRevision` INTEGER NOT NULL, " +
                    "`templateDefinitionSha256` TEXT NOT NULL, `templateName` TEXT NOT NULL, `title` TEXT NOT NULL, " +
                    "`jobDate` TEXT NOT NULL, `staffName` TEXT NOT NULL, `locationText` TEXT, " +
                    "`createdAtEpochMs` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, " +
                    "`revision` INTEGER NOT NULL, `status` TEXT NOT NULL, `deleteState` TEXT NOT NULL, " +
                    "`photoOrderMode` TEXT NOT NULL DEFAULT 'AUTO', `photoWatermarkConfigVersion` INTEGER NOT NULL DEFAULT 1, " +
                    "`photoWatermarkConfigJson` TEXT NOT NULL DEFAULT '{\"version\":1,\"enabled\":true,\"includeDate\":true,\"includeTime\":false,\"includeLocation\":false,\"includeStaff\":false,\"includeJob\":false,\"includeNote\":false,\"customNote\":\"\"}', " +
                    "`allowDeviceGps` INTEGER NOT NULL DEFAULT 0, `readExifGps` INTEGER NOT NULL DEFAULT 0, " +
                    "`watermarkGps` INTEGER NOT NULL DEFAULT 0, `locationPolicyVersion` INTEGER NOT NULL DEFAULT 1, " +
                    "`notes` TEXT NOT NULL DEFAULT '', PRIMARY KEY(`id`))",
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_reports_jobDate` ON `reports` (`jobDate`)")
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `photos` (`id` TEXT NOT NULL, `reportId` TEXT NOT NULL, " +
                    "`sourceRelativePath` TEXT NOT NULL, `sourceKind` TEXT NOT NULL, `sourceSha256` TEXT NOT NULL, " +
                    "`mimeType` TEXT NOT NULL, `byteSize` INTEGER NOT NULL, `pixelWidth` INTEGER NOT NULL, " +
                    "`pixelHeight` INTEGER NOT NULL, `captureTimeUtcEpochMs` INTEGER, `importedAtEpochMs` INTEGER NOT NULL, " +
                    "`orientationDegrees` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `processingStatus` TEXT NOT NULL, " +
                    "`categoryId` TEXT, `caption` TEXT, " +
                    "`layoutPlacementJson` TEXT NOT NULL DEFAULT '{\"version\":1,\"fitMode\":\"CONTAIN\",\"focalX\":5000,\"focalY\":5000,\"zoomPermille\":1000}', " +
                    "`latitude` REAL, `longitude` REAL, `locationAccuracyMeters` REAL, `locationCapturedAtEpochMs` INTEGER, " +
                    "`locationSource` TEXT, `derivativeRelativePath` TEXT, `deleteState` TEXT NOT NULL DEFAULT 'ACTIVE', " +
                    "PRIMARY KEY(`id`), FOREIGN KEY(`reportId`) REFERENCES `reports`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )",
            )
            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_photos_reportId_sortOrder` ON `photos` (`reportId`, `sortOrder`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_photos_reportId_captureTimeUtcEpochMs` ON `photos` (`reportId`, `captureTimeUtcEpochMs`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_photos_sourceSha256` ON `photos` (`sourceSha256`)")
            reports.forEach { r ->
                db.execSQL(
                    "INSERT INTO reports(id, templateId, templateSchemaVersion, templateContentRevision, " +
                        "templateDefinitionSha256, templateName, title, jobDate, staffName, locationText, " +
                        "createdAtEpochMs, updatedAtEpochMs, revision, status, deleteState, photoOrderMode, " +
                        "allowDeviceGps, readExifGps, watermarkGps, notes) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                    arrayOf<Any?>(
                        r.id, r.templateId, r.templateSchemaVersion, r.templateContentRevision,
                        r.templateDefinitionSha256, r.templateName, r.title, r.jobDate, r.staffName,
                        r.locationText, r.createdAtEpochMs, r.updatedAtEpochMs, r.revision, r.status,
                        r.deleteState, r.photoOrderMode, if (r.allowDeviceGps) 1 else 0,
                        if (r.readExifGps) 1 else 0, if (r.watermarkGps) 1 else 0, r.notes,
                    ),
                )
            }
            photos.forEach { p ->
                db.execSQL(
                    "INSERT INTO photos(id, reportId, sourceRelativePath, sourceKind, sourceSha256, mimeType, " +
                        "byteSize, pixelWidth, pixelHeight, captureTimeUtcEpochMs, importedAtEpochMs, " +
                        "orientationDegrees, sortOrder, processingStatus, categoryId, caption, latitude, longitude, " +
                        "locationAccuracyMeters, locationCapturedAtEpochMs, locationSource, derivativeRelativePath, " +
                        "deleteState) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                    arrayOf<Any?>(
                        p.id, p.reportId, p.sourceRelativePath, p.sourceKind, p.sourceSha256, p.mimeType,
                        p.byteSize, p.pixelWidth, p.pixelHeight, p.captureTimeUtcEpochMs, p.importedAtEpochMs,
                        p.orientationDegrees, p.sortOrder, p.processingStatus, p.categoryId, p.caption,
                        p.latitude, p.longitude, p.locationAccuracyMeters, p.locationCapturedAtEpochMs,
                        p.locationSource, p.derivativeRelativePath, p.deleteState,
                    ),
                )
            }
            db.version = 7
        }
    }

    private fun report(
        id: String,
        title: String,
        status: String,
        deleteState: String,
        createdAt: Long,
        templateFile: File,
        location: String?,
        notes: String,
    ) = ReportEntity(
        id = id,
        templateId = "custom.fixture",
        templateSchemaVersion = 1,
        templateContentRevision = if (templateFile.name.endsWith("1.json")) 1 else 2,
        templateDefinitionSha256 = sha256(templateFile.readBytes()),
        templateName = "Fixture template",
        title = title,
        jobDate = "2026-10-28",
        staffName = "Teknisi Fixture",
        locationText = location,
        createdAtEpochMs = createdAt,
        updatedAtEpochMs = createdAt + 100L,
        revision = 4,
        status = status,
        deleteState = deleteState,
        photoOrderMode = "MANUAL",
        allowDeviceGps = true,
        readExifGps = true,
        watermarkGps = false,
        notes = notes,
        projectId = "legacy-previous-reports",
    )

    private fun writeUniqueJpeg(file: File, variant: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(4, 3, Bitmap.Config.ARGB_8888)
        for (y in 0 until 3) for (x in 0 until 4) {
            bitmap.setPixel(x, y, Color.rgb((x * 31 + variant * 47) % 256, (y * 53 + variant * 29) % 256, (x * 17 + y * 23 + variant * 71) % 256))
        }
        val output = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 90, output)
        bitmap.recycle()
        val bytes = output.toByteArray()
        file.writeBytes(bytes)
        return bytes
    }

    private fun openWritableFixture(): SQLiteDatabase = SQLiteDatabase.openDatabase(
        context.getDatabasePath(databaseName).absolutePath,
        null,
        SQLiteDatabase.OPEN_READWRITE,
    )

    private fun migrateDirectForeignKeyCandidate(database: SQLiteDatabase, failAfterStaging: Boolean = false) {
        database.beginTransaction()
        try {
            database.execSQL(projectsTableSql())
            if (scalarInt(database, "SELECT COUNT(*) FROM reports") > 0) {
                val earliestCreated = scalarLong(database, "SELECT MIN(createdAtEpochMs) FROM reports")
                database.execSQL(
                    "INSERT INTO projects(id, name, createdAtEpochMs, updatedAtEpochMs, isArchived) VALUES(?, ?, ?, ?, 0)",
                    arrayOf<Any?>("legacy-previous-reports", "Laporan Sebelumnya", earliestCreated, earliestCreated),
                )
            }
            database.execSQL(
                "CREATE TABLE reports_v8 (" +
                    "`id` TEXT NOT NULL, `templateId` TEXT NOT NULL, `templateSchemaVersion` INTEGER NOT NULL, " +
                    "`templateContentRevision` INTEGER NOT NULL, `templateDefinitionSha256` TEXT NOT NULL, " +
                    "`templateName` TEXT NOT NULL, `title` TEXT NOT NULL, `jobDate` TEXT NOT NULL, `staffName` TEXT NOT NULL, " +
                    "`locationText` TEXT, `createdAtEpochMs` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, " +
                    "`revision` INTEGER NOT NULL, `status` TEXT NOT NULL, `deleteState` TEXT NOT NULL, " +
                    "`photoOrderMode` TEXT NOT NULL DEFAULT 'AUTO', `photoWatermarkConfigVersion` INTEGER NOT NULL DEFAULT 1, " +
                    "`photoWatermarkConfigJson` TEXT NOT NULL DEFAULT '{\"version\":1,\"enabled\":true,\"includeDate\":true,\"includeTime\":false,\"includeLocation\":false,\"includeStaff\":false,\"includeJob\":false,\"includeNote\":false,\"customNote\":\"\"}', " +
                    "`allowDeviceGps` INTEGER NOT NULL DEFAULT 0, `readExifGps` INTEGER NOT NULL DEFAULT 0, " +
                    "`watermarkGps` INTEGER NOT NULL DEFAULT 0, `locationPolicyVersion` INTEGER NOT NULL DEFAULT 1, " +
                    "`notes` TEXT NOT NULL DEFAULT '', `projectId` TEXT NOT NULL, PRIMARY KEY(`id`), " +
                    "FOREIGN KEY(`projectId`) REFERENCES `projects`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT)",
            )
            database.execSQL(
                "INSERT INTO reports_v8(id, templateId, templateSchemaVersion, templateContentRevision, " +
                    "templateDefinitionSha256, templateName, title, jobDate, staffName, locationText, createdAtEpochMs, " +
                    "updatedAtEpochMs, revision, status, deleteState, photoOrderMode, photoWatermarkConfigVersion, " +
                    "photoWatermarkConfigJson, allowDeviceGps, readExifGps, watermarkGps, locationPolicyVersion, notes, projectId) " +
                    "SELECT id, templateId, templateSchemaVersion, templateContentRevision, templateDefinitionSha256, " +
                    "templateName, title, jobDate, staffName, locationText, createdAtEpochMs, updatedAtEpochMs, revision, " +
                    "status, deleteState, photoOrderMode, photoWatermarkConfigVersion, photoWatermarkConfigJson, " +
                    "allowDeviceGps, readExifGps, watermarkGps, locationPolicyVersion, notes, ? FROM reports",
                arrayOf("legacy-previous-reports"),
            )
            database.execSQL(
                "CREATE TABLE photos_v8 (`id` TEXT NOT NULL, `reportId` TEXT NOT NULL, `sourceRelativePath` TEXT NOT NULL, " +
                    "`sourceKind` TEXT NOT NULL, `sourceSha256` TEXT NOT NULL, `mimeType` TEXT NOT NULL, `byteSize` INTEGER NOT NULL, " +
                    "`pixelWidth` INTEGER NOT NULL, `pixelHeight` INTEGER NOT NULL, `captureTimeUtcEpochMs` INTEGER, " +
                    "`importedAtEpochMs` INTEGER NOT NULL, `orientationDegrees` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, " +
                    "`processingStatus` TEXT NOT NULL, `categoryId` TEXT, `caption` TEXT, " +
                    "`layoutPlacementJson` TEXT NOT NULL DEFAULT '{\"version\":1,\"fitMode\":\"CONTAIN\",\"focalX\":5000,\"focalY\":5000,\"zoomPermille\":1000}', " +
                    "`latitude` REAL, `longitude` REAL, `locationAccuracyMeters` REAL, `locationCapturedAtEpochMs` INTEGER, " +
                    "`locationSource` TEXT, `derivativeRelativePath` TEXT, `deleteState` TEXT NOT NULL DEFAULT 'ACTIVE', " +
                    "PRIMARY KEY(`id`), FOREIGN KEY(`reportId`) REFERENCES `reports_v8`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT)",
            )
            database.execSQL("INSERT INTO photos_v8 SELECT * FROM photos")
            checkEquals(scalarInt(database, "SELECT COUNT(*) FROM reports"), scalarInt(database, "SELECT COUNT(*) FROM reports_v8"), "staged report count")
            checkEquals(scalarInt(database, "SELECT COUNT(*) FROM photos"), scalarInt(database, "SELECT COUNT(*) FROM photos_v8"), "staged photo count")
            if (failAfterStaging) throw InjectedMigrationFailure()

            database.execSQL("DROP TABLE photos")
            database.execSQL("DROP TABLE reports")
            database.execSQL("ALTER TABLE reports_v8 RENAME TO reports")
            database.execSQL("ALTER TABLE photos_v8 RENAME TO photos")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_reports_jobDate ON reports(jobDate)")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_reports_projectId ON reports(projectId)")
            database.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_photos_reportId_sortOrder ON photos(reportId, sortOrder)")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_photos_reportId_captureTimeUtcEpochMs ON photos(reportId, captureTimeUtcEpochMs)")
            database.execSQL("CREATE INDEX IF NOT EXISTS index_photos_sourceSha256 ON photos(sourceSha256)")
            checkTrue(foreignKeyViolations(database).isEmpty(), "foreign_key_check must be empty after table swap")
            database.setTransactionSuccessful()
        } finally {
            database.endTransaction()
        }
    }

    private fun projectsTableSql() =
        "CREATE TABLE projects (id TEXT NOT NULL, name TEXT NOT NULL, createdAtEpochMs INTEGER NOT NULL, " +
            "updatedAtEpochMs INTEGER NOT NULL, isArchived INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(id))"

    private fun rows(database: SQLiteDatabase, table: String): List<Map<String, String?>> =
        database.rawQuery("SELECT * FROM `$table` ORDER BY id", null).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(cursor.columnNames.indices.associate { index ->
                        cursor.getColumnName(index) to if (cursor.isNull(index)) null else cursor.getString(index)
                    })
                }
            }
        }

    private fun scalarInt(database: SQLiteDatabase, sql: String): Int =
        database.rawQuery(sql, null).use { cursor -> checkTrue(cursor.moveToFirst(), "No scalar result for $sql"); cursor.getInt(0) }

    private fun scalarLong(database: SQLiteDatabase, sql: String): Long =
        database.rawQuery(sql, null).use { cursor -> checkTrue(cursor.moveToFirst(), "No scalar result for $sql"); cursor.getLong(0) }

    private fun foreignKeyViolations(database: SQLiteDatabase): List<String> =
        database.rawQuery("PRAGMA foreign_key_check", null).use { cursor ->
            buildList { while (cursor.moveToNext()) add((0 until cursor.columnCount).joinToString("|") { cursor.getString(it) }) }
        }

    private fun indexNames(database: SQLiteDatabase, table: String): Set<String> =
        database.rawQuery("PRAGMA index_list(`$table`)", null).use { cursor ->
            buildSet { while (cursor.moveToNext()) add(cursor.getString(cursor.getColumnIndexOrThrow("name"))) }
        }

    private fun foreignKeyParents(database: SQLiteDatabase, table: String): Set<String> =
        database.rawQuery("PRAGMA foreign_key_list(`$table`)", null).use { cursor ->
            buildSet { while (cursor.moveToNext()) add(cursor.getString(cursor.getColumnIndexOrThrow("table"))) }
        }
    private fun reportColumnIsNotNull(database: SQLiteDatabase, column: String): Boolean =
        database.rawQuery("PRAGMA table_info(reports)", null).use { cursor ->
            var notNull = false
            val nameIndex = cursor.getColumnIndexOrThrow("name")
            val notNullIndex = cursor.getColumnIndexOrThrow("notnull")
            while (cursor.moveToNext()) {
                if (cursor.getString(nameIndex) == column) notNull = cursor.getInt(notNullIndex) == 1
            }
            notNull
        }

    private fun foreignKeyDeleteActions(database: SQLiteDatabase, table: String): Set<String> =
        database.rawQuery("PRAGMA foreign_key_list(`$table`)", null).use { cursor ->
            buildSet { while (cursor.moveToNext()) add(cursor.getString(cursor.getColumnIndexOrThrow("on_delete"))) }
        }

    private fun tableExists(database: SQLiteDatabase, table: String): Boolean =
        scalarInt(database, "SELECT COUNT(*) FROM sqlite_master WHERE type = 'table' AND name = '$table'") > 0

    private fun rowDigest(rows: List<Map<String, String?>>): String {
        val canonical = rows.joinToString("\n") { row ->
            row.toSortedMap().entries.joinToString("") { (key, value) ->
                val encodedValue = value ?: ""
                "${key.length}:$key${if (value == null) -1 else encodedValue.length}:$encodedValue;"
            }
        }
        return sha256(canonical.toByteArray())
    }

    private fun sha256(bytes: ByteArray): String = MessageDigest.getInstance("SHA-256")
        .digest(bytes).joinToString("") { "%02x".format(it) }

    private fun checkEquals(expected: Int, actual: Int, label: String) {
        if (expected != actual) throw IllegalStateException("$label: expected=$expected actual=$actual")
    }

    private fun checkTrue(value: Boolean, message: String) {
        if (!value) throw IllegalStateException(message)
    }

    private data class Fixture(
        val reports: List<ReportEntity>,
        val photos: List<PhotoEntity>,
        val photoFiles: List<File>,
        val templateFiles: List<File>,
        val exportFile: File,
        val activeReportId: String,
    )

    private class InjectedMigrationFailure : RuntimeException("intentional fixture failure after staging copy")
}
