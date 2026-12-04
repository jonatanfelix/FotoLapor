package com.fotolapor.poc.report.data

import android.os.StatFs
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import java.io.File

internal object ProjectMigration7To8 {
    private val migrationBody = object : Migration(7, 8) {
        override fun migrate(database: SupportSQLiteDatabase) {
            val reportCount = rowCount(database, "reports")
            val photoCount = rowCount(database, "photos")

            database.execSQL(
                "CREATE TABLE `projects` (" +
                    "`id` TEXT NOT NULL, `name` TEXT NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, " +
                    "`updatedAtEpochMs` INTEGER NOT NULL, `isArchived` INTEGER NOT NULL DEFAULT 0, " +
                    "PRIMARY KEY(`id`))",
            )

            if (reportCount > 0) {
                val earliestCreatedAt = database.query("SELECT MIN(createdAtEpochMs) FROM reports").use { cursor ->
                    check(cursor.moveToFirst()) { "Could not read the earliest existing report timestamp." }
                    cursor.getLong(0)
                }
                database.execSQL(
                    "INSERT INTO projects(id, name, createdAtEpochMs, updatedAtEpochMs, isArchived) " +
                        "VALUES(?, ?, ?, ?, 0)",
                    arrayOf<Any?>(
                        LEGACY_PREVIOUS_REPORTS_PROJECT_ID,
                        "Laporan Sebelumnya",
                        earliestCreatedAt,
                        earliestCreatedAt,
                    ),
                )
            }

            database.execSQL(
                "CREATE TABLE `reports_v8` (" +
                    "`id` TEXT NOT NULL, `templateId` TEXT NOT NULL, `templateSchemaVersion` INTEGER NOT NULL, " +
                    "`templateContentRevision` INTEGER NOT NULL, `templateDefinitionSha256` TEXT NOT NULL, " +
                    "`templateName` TEXT NOT NULL, `title` TEXT NOT NULL, `jobDate` TEXT NOT NULL, `staffName` TEXT NOT NULL, " +
                    "`locationText` TEXT, `createdAtEpochMs` INTEGER NOT NULL, `updatedAtEpochMs` INTEGER NOT NULL, " +
                    "`revision` INTEGER NOT NULL, `status` TEXT NOT NULL, `deleteState` TEXT NOT NULL, " +
                    "`photoOrderMode` TEXT NOT NULL DEFAULT 'AUTO', `photoWatermarkConfigVersion` INTEGER NOT NULL DEFAULT 1, " +
                    "`photoWatermarkConfigJson` TEXT NOT NULL DEFAULT " +
                    "'${ReportPhotoWatermarkConfigV1.DEFAULT_JSON}', " +
                    "`allowDeviceGps` INTEGER NOT NULL DEFAULT 0, `readExifGps` INTEGER NOT NULL DEFAULT 0, " +
                    "`watermarkGps` INTEGER NOT NULL DEFAULT 0, `locationPolicyVersion` INTEGER NOT NULL DEFAULT 1, " +
                    "`notes` TEXT NOT NULL DEFAULT '', `projectId` TEXT NOT NULL DEFAULT " +
                    "'${LEGACY_PREVIOUS_REPORTS_PROJECT_ID}', PRIMARY KEY(`id`), " +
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
                arrayOf(LEGACY_PREVIOUS_REPORTS_PROJECT_ID),
            )

            database.execSQL(
                "CREATE TABLE `photos_v8` (" +
                    "`id` TEXT NOT NULL, `reportId` TEXT NOT NULL, `sourceRelativePath` TEXT NOT NULL, " +
                    "`sourceKind` TEXT NOT NULL, `sourceSha256` TEXT NOT NULL, `mimeType` TEXT NOT NULL, `byteSize` INTEGER NOT NULL, " +
                    "`pixelWidth` INTEGER NOT NULL, `pixelHeight` INTEGER NOT NULL, `captureTimeUtcEpochMs` INTEGER, " +
                    "`importedAtEpochMs` INTEGER NOT NULL, `orientationDegrees` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, " +
                    "`processingStatus` TEXT NOT NULL, `categoryId` TEXT, `caption` TEXT, " +
                    "`layoutPlacementJson` TEXT NOT NULL DEFAULT " +
                    "'${DEFAULT_PHOTO_PLACEMENT_JSON}', `latitude` REAL, `longitude` REAL, `locationAccuracyMeters` REAL, " +
                    "`locationCapturedAtEpochMs` INTEGER, `locationSource` TEXT, `derivativeRelativePath` TEXT, " +
                    "`deleteState` TEXT NOT NULL DEFAULT 'ACTIVE', PRIMARY KEY(`id`))",
            )
            database.execSQL(
                "INSERT INTO photos_v8(id, reportId, sourceRelativePath, sourceKind, sourceSha256, mimeType, byteSize, " +
                    "pixelWidth, pixelHeight, captureTimeUtcEpochMs, importedAtEpochMs, orientationDegrees, sortOrder, " +
                    "processingStatus, categoryId, caption, layoutPlacementJson, latitude, longitude, " +
                    "locationAccuracyMeters, locationCapturedAtEpochMs, locationSource, derivativeRelativePath, deleteState) " +
                    "SELECT id, reportId, sourceRelativePath, sourceKind, sourceSha256, mimeType, byteSize, pixelWidth, pixelHeight, " +
                    "captureTimeUtcEpochMs, importedAtEpochMs, orientationDegrees, sortOrder, processingStatus, categoryId, caption, " +
                    "layoutPlacementJson, latitude, longitude, locationAccuracyMeters, locationCapturedAtEpochMs, locationSource, " +
                    "derivativeRelativePath, deleteState FROM photos",
            )

            check(rowCount(database, "reports_v8") == reportCount) { "Report count changed during project migration staging." }
            check(rowCount(database, "photos_v8") == photoCount) { "Photo count changed during project migration staging." }

            database.execSQL("DROP TABLE `photos`")
            database.execSQL("DROP TABLE `reports`")
            database.execSQL("ALTER TABLE `reports_v8` RENAME TO `reports`")
            database.execSQL(
                "CREATE TABLE `photos` (" +
                    "`id` TEXT NOT NULL, `reportId` TEXT NOT NULL, `sourceRelativePath` TEXT NOT NULL, " +
                    "`sourceKind` TEXT NOT NULL, `sourceSha256` TEXT NOT NULL, `mimeType` TEXT NOT NULL, `byteSize` INTEGER NOT NULL, " +
                    "`pixelWidth` INTEGER NOT NULL, `pixelHeight` INTEGER NOT NULL, `captureTimeUtcEpochMs` INTEGER, " +
                    "`importedAtEpochMs` INTEGER NOT NULL, `orientationDegrees` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, " +
                    "`processingStatus` TEXT NOT NULL, `categoryId` TEXT, `caption` TEXT, " +
                    "`layoutPlacementJson` TEXT NOT NULL DEFAULT " +
                    "'${DEFAULT_PHOTO_PLACEMENT_JSON}', `latitude` REAL, `longitude` REAL, `locationAccuracyMeters` REAL, " +
                    "`locationCapturedAtEpochMs` INTEGER, `locationSource` TEXT, `derivativeRelativePath` TEXT, " +
                    "`deleteState` TEXT NOT NULL DEFAULT 'ACTIVE', PRIMARY KEY(`id`), " +
                    "FOREIGN KEY(`reportId`) REFERENCES `reports`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT)",
            )
            database.execSQL(
                "INSERT INTO photos(id, reportId, sourceRelativePath, sourceKind, sourceSha256, mimeType, byteSize, " +
                    "pixelWidth, pixelHeight, captureTimeUtcEpochMs, importedAtEpochMs, orientationDegrees, sortOrder, " +
                    "processingStatus, categoryId, caption, layoutPlacementJson, latitude, longitude, " +
                    "locationAccuracyMeters, locationCapturedAtEpochMs, locationSource, derivativeRelativePath, deleteState) " +
                    "SELECT id, reportId, sourceRelativePath, sourceKind, sourceSha256, mimeType, byteSize, pixelWidth, pixelHeight, " +
                    "captureTimeUtcEpochMs, importedAtEpochMs, orientationDegrees, sortOrder, processingStatus, categoryId, caption, " +
                    "layoutPlacementJson, latitude, longitude, locationAccuracyMeters, locationCapturedAtEpochMs, locationSource, " +
                    "derivativeRelativePath, deleteState FROM photos_v8",
            )
            database.execSQL("DROP TABLE `photos_v8`")
            database.execSQL("CREATE INDEX `index_reports_jobDate` ON `reports` (`jobDate`)")
            database.execSQL("CREATE INDEX `index_reports_projectId` ON `reports` (`projectId`)")
            database.execSQL(
                "CREATE UNIQUE INDEX `index_photos_reportId_sortOrder` ON `photos` (`reportId`, `sortOrder`)",
            )
            database.execSQL(
                "CREATE INDEX `index_photos_reportId_captureTimeUtcEpochMs` " +
                    "ON `photos` (`reportId`, `captureTimeUtcEpochMs`)",
            )
            database.execSQL("CREATE INDEX `index_photos_sourceSha256` ON `photos` (`sourceSha256`)")

            val foreignKeyViolations = database.query("PRAGMA foreign_key_check").use { cursor ->
                cursor.moveToFirst()
            }
            check(!foreignKeyViolations) { "Project migration created foreign-key violations." }
            check(rowCount(database, "reports") == reportCount) { "Report count changed after project migration swap." }
            check(rowCount(database, "photos") == photoCount) { "Photo count changed after project migration swap." }
        }
    }


    internal fun migrationWithAvailableSpace(availableBytes: (String) -> Long): Migration =
        object : Migration(7, 8) {
            override fun migrate(database: SupportSQLiteDatabase) {
                val databasePath = requireNotNull(database.path) {
                    "Cannot determine the database path for migration storage preflight."
                }
                verifyAvailableSpace(database, databasePath, availableBytes(databasePath))
                migrationBody.migrate(database)
            }
        }

    val migration: Migration = migrationWithAvailableSpace(::filesystemAvailableBytes)

    private fun verifyAvailableSpace(database: SupportSQLiteDatabase, databasePath: String, availableBytes: Long) {
        val pageCount = scalarLong(database, "PRAGMA page_count")
        val databaseBytes = maxOf(
            saturatedMultiply(pageCount, database.pageSize),
            File(databasePath).length(),
        )
        val walBytes = File("$databasePath-wal").length()
        // The rebuild may retain the old pages while staging new tables and transaction journal/WAL data.
        // This conservative preflight is an estimate, not a guarantee; SQLite transaction rollback remains required.
        val requiredBytes = saturatedAdd(
            saturatedAdd(saturatedMultiply(databaseBytes, 2L), walBytes),
            MINIMUM_FREE_HEADROOM_BYTES,
        )
        if (availableBytes < requiredBytes) {
            throw IllegalStateException(
                "Insufficient free storage for safe FotoLapor project migration: " +
                    "estimated need is $requiredBytes bytes, available $availableBytes bytes. " +
                    "Free space and retry. No migration table changes have started.",
            )
        }
    }

    private fun filesystemAvailableBytes(databasePath: String): Long {
        val parent = File(databasePath).parentFile
            ?: throw IllegalStateException("Cannot determine the database filesystem for migration preflight.")
        return StatFs(parent.absolutePath).availableBytes
    }

    private fun scalarLong(database: SupportSQLiteDatabase, sql: String): Long =
        database.query(sql).use { cursor ->
            check(cursor.moveToFirst()) { "Could not read migration storage estimate." }
            cursor.getLong(0)
        }

    private fun saturatedMultiply(value: Long, factor: Long): Long =
        if (value > Long.MAX_VALUE / factor) Long.MAX_VALUE else value * factor

    private fun saturatedAdd(left: Long, right: Long): Long =
        if (left > Long.MAX_VALUE - right) Long.MAX_VALUE else left + right

    private const val MINIMUM_FREE_HEADROOM_BYTES = 16L * 1024L * 1024L

    private fun rowCount(database: SupportSQLiteDatabase, tableName: String): Int =
        database.query("SELECT COUNT(*) FROM `$tableName`").use { cursor ->
            check(cursor.moveToFirst()) { "Could not count rows in $tableName." }
            cursor.getInt(0)
        }
}
