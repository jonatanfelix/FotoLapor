package com.fotolapor.poc.report.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * A report owns the use, never the camera/import asset. The latter retains its ID, disk path
 * and signature across all reports. The v11 FK on photos.reportId is a storage context only.
 */
@Entity(
    tableName = "report_photos",
    primaryKeys = ["reportId", "id"],
    foreignKeys = [
        ForeignKey(ReportEntity::class, ["id"], ["reportId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(PhotoEntity::class, ["id"], ["id"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [Index("id"), Index(value = ["reportId", "sortOrder"], unique = true)],
)
data class ReportPhotoUse(
    val reportId: String,
    val id: String,
    val sortOrder: Int,
    val caption: String? = null,
    val categoryId: String? = null,
    val pairId: String? = null,
    val layoutPlacementJson: String = DEFAULT_PHOTO_PLACEMENT_JSON,
    val deleteState: String = "ACTIVE",
)

// Single projection for report metadata, PDF snapshots, ordering and worker recovery.
// The existing PhotoEntity DTO stays byte-compatible with saved PDF jobs and templates.
internal const val REPORT_PHOTO_ROWS =
    "(SELECT p.id, u.reportId, p.sourceRelativePath, p.sourceKind, p.sourceSha256, " +
    "p.mimeType, p.byteSize, p.pixelWidth, p.pixelHeight, p.captureTimeUtcEpochMs, " +
    "p.importedAtEpochMs, p.orientationDegrees, u.sortOrder, p.processingStatus, " +
    "u.categoryId, u.caption, u.pairId, u.layoutPlacementJson, p.latitude, p.longitude, " +
    "p.locationAccuracyMeters, p.locationCapturedAtEpochMs, p.locationSource, " +
    "p.derivativeRelativePath, u.deleteState FROM report_photos u JOIN photos p ON p.id = u.id)"

internal val PHOTO_USES_11_12 = object : Migration(11, 12) {
    override fun migrate(database: SupportSQLiteDatabase) {
        // An interrupted v11 report deletion owned its photos and may already
        // have removed their files. Quarantine those rows just like old individual
        // photo tombstones. Never delete remaining bytes or rewrite signed proof.
        database.execSQL(
            "UPDATE photos SET deleteState = 'DELETE_PENDING' " +
                "WHERE reportId IN (SELECT id FROM reports WHERE deleteState = 'DELETE_PENDING')",
        )
        database.execSQL(
            "CREATE TABLE report_photos (reportId TEXT NOT NULL, id TEXT NOT NULL, " +
                "sortOrder INTEGER NOT NULL, caption TEXT, categoryId TEXT, pairId TEXT, " +
                "layoutPlacementJson TEXT NOT NULL, deleteState TEXT NOT NULL, " +
                "PRIMARY KEY(reportId, id), FOREIGN KEY(reportId) REFERENCES reports(id) " +
                "ON UPDATE NO ACTION ON DELETE CASCADE, FOREIGN KEY(id) REFERENCES photos(id) " +
                "ON UPDATE NO ACTION ON DELETE RESTRICT)",
        )
        database.execSQL("CREATE INDEX index_report_photos_id ON report_photos(id)")
        database.execSQL(
            "CREATE UNIQUE INDEX index_report_photos_reportId_sortOrder ON report_photos(reportId, sortOrder)",
        )
        database.execSQL(
            "INSERT INTO report_photos(reportId, id, sortOrder, caption, categoryId, pairId, " +
                "layoutPlacementJson, deleteState) SELECT reportId, id, sortOrder, caption, " +
                "categoryId, pairId, layoutPlacementJson, deleteState FROM photos",
        )
    }
}
