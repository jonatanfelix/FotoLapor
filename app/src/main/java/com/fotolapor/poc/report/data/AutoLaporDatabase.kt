package com.fotolapor.poc.report.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

// One local identity; Work Presets can choose to use it or omit it.
// Default/last preset IDs are preferences and not a hidden switch on a current job.
@Entity(tableName = "auto_profile")
data class AutoLaporProfileRow(
    @PrimaryKey val id: String = "local",
    val version: Int = 0,
    val company: String = "",
    val operator: String = "",
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val accentHex: String = "#244838",
    val logoPngBase64: String = "",
    val watermarkMask: Int = 0,
    val reportMask: Int = 99,
    val defaultPresetId: String = "",
    val lastPresetId: String = "",
)

@Entity(tableName = "auto_presets")
data class AutoLaporPresetRow(
    @PrimaryKey val id: String,
    val version: Int,
    val name: String,
    val title: String,
    val formatJson: String,
    val useProfile: Boolean,
    val watermarkId: String,
    val suggestions: String,
)

/**
 * Reports already own title, site, current revision, format, frozen watermark, and timestamps.
 * report_photos already owns each use, order, caption, pair, placement and category.
 * A nullable unique slot makes concurrent start/resume safe even across processes.
 */
@Entity(
    tableName = "auto_sessions",
    foreignKeys = [ForeignKey(ReportEntity::class, ["id"], ["reportId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["activeSlot"], unique = true)],
)
data class AutoLaporSessionRow(
    @PrimaryKey val reportId: String,
    val activeSlot: Int?,
    val completedAt: Long?,
    val stageId: String,
    val presetId: String,
    val presetVersion: Int,
    val presetName: String,
    val profileVersion: Int,
    val stampIdentityJson: String,
    val suggestions: String,
    val updatedAt: Long,
)

data class AutoLaporRef(val reportId: String, val activeSlot: Int?, val completedAt: Long?)

/** Projection only; don't load photo metadata, evidence or a profile/logo into the picker. */
data class CameraReportChoice(
    val reportId: String, val title: String, val templateName: String, val jobDate: String,
    val activeSlot: Int?, val photoCount: Int,
)

@Dao
interface AutoLaporDao {
    @Query("SELECT * FROM auto_profile WHERE id = 'local'")
    suspend fun profile(): AutoLaporProfileRow?

    @Upsert
    suspend fun setProfile(value: AutoLaporProfileRow)

    @Query("SELECT * FROM auto_presets ORDER BY name COLLATE NOCASE, id")
    suspend fun presets(): List<AutoLaporPresetRow>

    @Upsert
    suspend fun setPreset(value: AutoLaporPresetRow)

    @Query("SELECT * FROM auto_sessions WHERE activeSlot = 1")
    suspend fun activeSession(): AutoLaporSessionRow?

    @Query("SELECT * FROM auto_sessions WHERE reportId = :reportId")
    suspend fun session(reportId: String): AutoLaporSessionRow?

    @Query(
        "SELECT s.reportId, s.activeSlot, s.completedAt FROM auto_sessions s " +
            "JOIN reports r ON r.id = s.reportId WHERE r.deleteState = 'ACTIVE' ORDER BY s.updatedAt DESC",
    )
    suspend fun sessions(): List<AutoLaporRef>

    @Query(
        "SELECT s.reportId, r.title, r.templateName, r.jobDate, s.activeSlot, " +
            "(SELECT COUNT(*) FROM report_photos u WHERE u.reportId = s.reportId " +
            "AND u.deleteState = 'ACTIVE') AS photoCount " +
            "FROM auto_sessions s JOIN reports r ON r.id = s.reportId " +
            "JOIN projects p ON p.id = r.projectId WHERE r.deleteState = 'ACTIVE' " +
            "AND p.isArchived = 0 AND s.completedAt IS NULL " +
            "ORDER BY s.activeSlot DESC, s.updatedAt DESC, s.reportId ASC",
    )
    fun cameraChoices(): kotlinx.coroutines.flow.Flow<List<CameraReportChoice>>

    @Insert
    suspend fun addSession(row: AutoLaporSessionRow)

    @Update
    suspend fun updateSession(row: AutoLaporSessionRow): Int

    @Query(
        "UPDATE reports SET title = :title, locationText = :site, notes = :notes, staffName = :operator, " +
            "autoLaporJson = :snapshot, updatedAtEpochMs = :now, revision = revision + 1 " +
            "WHERE id = :reportId AND revision = :expected AND deleteState = 'ACTIVE'",
    )
    suspend fun updateReport(
        reportId: String, expected: Int, title: String, site: String?, notes: String,
        operator: String, snapshot: String, now: Long,
    ): Int

    @Query(
        "SELECT count(*) FROM report_photos u JOIN photo_evidence e ON e.photoId = u.id " +
            "WHERE u.reportId = :id AND u.deleteState = 'ACTIVE' AND e.state = 'PENDING'",
    )
    suspend fun pendingCount(id: String): Int
}

internal val AUTO_LAPOR_12_13 = object : Migration(12, 13) {
    override fun migrate(database: SupportSQLiteDatabase) {
        database.execSQL("ALTER TABLE reports ADD COLUMN autoLaporJson TEXT NOT NULL DEFAULT ''")
        database.execSQL(
            "CREATE TABLE auto_profile (id TEXT NOT NULL PRIMARY KEY, version INTEGER NOT NULL, " +
                "company TEXT NOT NULL, operator TEXT NOT NULL, phone TEXT NOT NULL, email TEXT NOT NULL, " +
                "address TEXT NOT NULL, accentHex TEXT NOT NULL, logoPngBase64 TEXT NOT NULL, " +
                "watermarkMask INTEGER NOT NULL, reportMask INTEGER NOT NULL, defaultPresetId TEXT NOT NULL, " +
                "lastPresetId TEXT NOT NULL)",
        )
        database.execSQL(
            "CREATE TABLE auto_presets (id TEXT NOT NULL PRIMARY KEY, version INTEGER NOT NULL, " +
                "name TEXT NOT NULL, title TEXT NOT NULL, formatJson TEXT NOT NULL, useProfile INTEGER NOT NULL, " +
                "watermarkId TEXT NOT NULL, suggestions TEXT NOT NULL)",
        )
        database.execSQL(
            "CREATE TABLE auto_sessions (reportId TEXT NOT NULL PRIMARY KEY, activeSlot INTEGER, " +
                "completedAt INTEGER, stageId TEXT NOT NULL, presetId TEXT NOT NULL, presetVersion INTEGER NOT NULL, " +
                "presetName TEXT NOT NULL, profileVersion INTEGER NOT NULL, stampIdentityJson TEXT NOT NULL, " +
                "suggestions TEXT NOT NULL, updatedAt INTEGER NOT NULL, FOREIGN KEY(reportId) " +
                "REFERENCES reports(id) ON UPDATE NO ACTION ON DELETE CASCADE)",
        )
        database.execSQL("CREATE UNIQUE INDEX index_auto_sessions_activeSlot ON auto_sessions(activeSlot)")
    }
}
