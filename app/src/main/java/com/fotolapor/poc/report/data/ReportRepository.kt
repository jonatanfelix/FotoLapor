package com.fotolapor.poc.report.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.emptyPreferences
import androidx.room.Dao
import androidx.room.Database
import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.ForeignKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Index
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.fotolapor.poc.report.BuiltInTemplate
import com.fotolapor.poc.docx.TEMPLATE_PHOTO_CATEGORY_SCHEMA_VERSION
import com.fotolapor.poc.docx.MAX_SUPPORTED_TEMPLATE_SCHEMA_VERSION
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigJson
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import com.fotolapor.poc.watermark.PhotoWatermarkConfig
import com.fotolapor.poc.docx.TemplateFieldDefinition
import kotlinx.coroutines.flow.first
import java.util.UUID
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
private val Context.activeReportDataStore by preferencesDataStore(
    name = "active_report",
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)
private fun isValidJobDate(value: String): Boolean {
    if (!value.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) return false
    val parser = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { isLenient = false }
    val position = ParsePosition(0)
    return parser.parse(value, position) != null && position.index == value.length
}

@Entity(
    tableName = "reports",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["projectId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index("jobDate"), Index("projectId")],
)
data class ReportEntity(
    @PrimaryKey val id: String,
    val templateId: String,
    val templateSchemaVersion: Int,
    val templateContentRevision: Int,
    val templateDefinitionSha256: String,
    val templateName: String,
    val title: String,
    val jobDate: String,
    val staffName: String,
    val locationText: String?,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val revision: Int,
    val status: String,
    val deleteState: String,
    @ColumnInfo(defaultValue = "'AUTO'")
    val photoOrderMode: String = "AUTO",
    @ColumnInfo(defaultValue = "1")
    val photoWatermarkConfigVersion: Int = ReportPhotoWatermarkConfigV1.VERSION,
    @ColumnInfo(defaultValue = "'${ReportPhotoWatermarkConfigV1.DEFAULT_JSON}'")
    val photoWatermarkConfigJson: String = ReportPhotoWatermarkConfigV1.DEFAULT_JSON,
    @ColumnInfo(defaultValue = "0")
    val allowDeviceGps: Boolean = false,
    @ColumnInfo(defaultValue = "0")
    val readExifGps: Boolean = false,
    @ColumnInfo(defaultValue = "0")
    val watermarkGps: Boolean = false,
    @ColumnInfo(defaultValue = "1")
    val locationPolicyVersion: Int = 1,
    @ColumnInfo(defaultValue = "''")
    val notes: String = "",
    @ColumnInfo(defaultValue = "'legacy-previous-reports'")
    val projectId: String,
    @ColumnInfo(defaultValue = "''")
    val autoLaporJson: String = "",
)
@Entity(
    tableName = "report_field_values",
    primaryKeys = ["reportId", "fieldId"],
    foreignKeys = [
        ForeignKey(
            entity = ReportEntity::class,
            parentColumns = ["id"],
            childColumns = ["reportId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("reportId")],
)
data class ReportFieldValueEntity(
    val reportId: String,
    val fieldId: String,
    val valueType: String,
    val valueJson: String,
    val updatedAtEpochMs: Long,
)

@Dao
interface ReportDao {
    @Query("SELECT * FROM projects WHERE isArchived = 0 AND id != '$QUICK_PROJECT_ID' ORDER BY name COLLATE NOCASE ASC, id ASC")
    suspend fun activeProjects(): List<ProjectEntity>

    @Query("SELECT * FROM projects WHERE isArchived = 1 AND id != '$QUICK_PROJECT_ID' ORDER BY name COLLATE NOCASE ASC, id ASC")
    suspend fun archivedProjects(): List<ProjectEntity>

    @Query("UPDATE projects SET isArchived = :archived, updatedAtEpochMs = :updatedAt WHERE id = :id")
    suspend fun setProjectArchived(id: String, archived: Boolean, updatedAt: Long): Int

    @Query("SELECT * FROM projects WHERE id = :id LIMIT 1")
    suspend fun projectById(id: String): ProjectEntity?

    @Insert
    suspend fun insertProject(project: ProjectEntity)

    @Transaction
    suspend fun insertDraftForActiveProject(report: ReportEntity): ReportEntity {
        require(report.id != QUICK_PHOTO_ID && report.projectId != QUICK_PROJECT_ID) { "ID laporan dicadangkan." }
        val project = projectById(report.projectId)
        require(project != null && !project.isArchived) { "Proyek tidak ditemukan atau sudah diarsipkan." }
        if (insert(report) != -1L) return report
        val existing = byId(report.id) ?: throw IllegalStateException("Laporan tidak dapat disimpan.")
        require(
            existing.projectId == report.projectId &&
                existing.templateId == report.templateId &&
                existing.templateSchemaVersion == report.templateSchemaVersion &&
                existing.templateContentRevision == report.templateContentRevision &&
                existing.templateDefinitionSha256 == report.templateDefinitionSha256 &&
                existing.title == report.title &&
                existing.jobDate == report.jobDate &&
                existing.staffName == report.staffName &&
                existing.locationText == report.locationText
        ) { "ID laporan sudah digunakan untuk data lain." }
        return existing
    }

    @Query("SELECT * FROM reports WHERE projectId != '$QUICK_PROJECT_ID' ORDER BY createdAtEpochMs DESC, id ASC")
    suspend fun all(): List<ReportEntity>

    @Query("SELECT * FROM reports WHERE id = :id LIMIT 1")
    suspend fun byId(id: String): ReportEntity?

    // Synchronous by design: invoked only by the IO worker's streaming guard.
    @Query(
        "SELECT EXISTS(SELECT 1 FROM reports WHERE id = :reportId AND revision = :revision " +
            "AND deleteState = 'ACTIVE' AND NOT EXISTS(SELECT 1 FROM photos WHERE reportId = :reportId " +
            "AND deleteState = 'DELETE_PENDING'))",
    )
    fun canCopyPdfRevision(reportId: String, revision: Int): Boolean
    @Query("SELECT * FROM report_field_values WHERE reportId = :reportId ORDER BY fieldId ASC")
    suspend fun fieldValues(reportId: String): List<ReportFieldValueEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFieldValues(values: List<ReportFieldValueEntity>)

    @Query("DELETE FROM report_field_values WHERE reportId = :reportId")
    suspend fun deleteFieldValues(reportId: String)

    @Transaction
    suspend fun replaceReportFieldValues(
        reportId: String,
        expectedRevision: Int,
        updatedAtEpochMs: Long,
        values: List<ReportFieldValueEntity>,
    ) {
        val current = requireNotNull(byId(reportId)) { "Laporan tidak ditemukan." }
        check(current.deleteState == "ACTIVE") { "Laporan tidak dapat diperbarui." }
        check(current.revision == expectedRevision) {
            "Data laporan berubah. Buka kembali laporan untuk memuat revisi terbaru."
        }
        check(updateFieldValuesRevision(reportId, expectedRevision, updatedAtEpochMs) == 1) {
            "Data laporan berubah. Buka kembali laporan untuk memuat revisi terbaru."
        }
        deleteFieldValues(reportId)
        upsertFieldValues(values)
    }

    /**
     * Atomic combined save: details and template field values in one Room
     * transaction with a single optimistic revision bump. Any failure
     * rolls back both writes; there is no partial save.
     */
    @Transaction
    suspend fun saveDetailsAndFieldValues(
        reportId: String,
        expectedRevision: Int,
        title: String,
        jobDate: String,
        staffName: String,
        locationText: String?,
        notes: String,
        updatedAtEpochMs: Long,
        values: List<ReportFieldValueEntity>?,
    ) {
        val current = requireNotNull(byId(reportId)) { "Laporan tidak ditemukan." }
        check(current.deleteState == "ACTIVE") { "Laporan tidak dapat diperbarui." }
        check(current.revision == expectedRevision) {
            "Data laporan berubah. Buka kembali laporan untuk memuat revisi terbaru."
        }
        val detailsChanged = current.title != title ||
            current.jobDate != jobDate ||
            current.staffName != staffName ||
            current.locationText != locationText ||
            current.notes != notes
        var revisionAdvanced = false
        if (detailsChanged) {
            check(
                updateDetails(
                    id = reportId,
                    expectedRevision = expectedRevision,
                    title = title,
                    jobDate = jobDate,
                    staffName = staffName,
                    locationText = locationText,
                    notes = notes,
                    updatedAtEpochMs = updatedAtEpochMs,
                ) == 1,
            ) { "Data laporan berubah. Buka kembali laporan untuk memuat revisi terbaru." }
            revisionAdvanced = true
        }
        if (values != null) {
            if (!revisionAdvanced) {
                check(
                    updateFieldValuesRevision(reportId, expectedRevision, updatedAtEpochMs) == 1,
                ) { "Data laporan berubah. Buka kembali laporan untuk memuat revisi terbaru." }
            }
            deleteFieldValues(reportId)
            upsertFieldValues(values)
        }
    }

    @Query(
        "UPDATE reports SET revision = revision + 1, updatedAtEpochMs = :updatedAtEpochMs " +
            "WHERE id = :reportId AND revision = :expectedRevision AND deleteState = 'ACTIVE'",
    )
    suspend fun updateFieldValuesRevision(
        reportId: String,
        expectedRevision: Int,
        updatedAtEpochMs: Long,
    ): Int

    @Query("SELECT * FROM reports WHERE deleteState = 'ACTIVE' AND autoLaporJson = '' AND projectId != '$QUICK_PROJECT_ID' ORDER BY createdAtEpochMs DESC, id ASC LIMIT 1")
    suspend fun latest(): ReportEntity?
    @Query("SELECT * FROM reports WHERE deleteState = 'DELETE_PENDING' ORDER BY createdAtEpochMs DESC, id ASC")
    suspend fun reportsPendingDeletion(): List<ReportEntity>

    @Query(
        "UPDATE reports SET deleteState = :nextState, revision = revision + 1, " +
            "updatedAtEpochMs = :updatedAtEpochMs " +
            "WHERE id = :id AND deleteState = :expectedState",
    )
    suspend fun transitionDeleteState(
        id: String,
        expectedState: String,
        nextState: String,
        updatedAtEpochMs: Long,
    ): Int

    @Query("DELETE FROM reports WHERE id = :id AND deleteState = 'DELETE_PENDING'")
    suspend fun deletePendingReport(id: String): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(report: ReportEntity): Long

    @Query(
        "UPDATE reports SET photoOrderMode = COALESCE(:mode, photoOrderMode), " +
            "revision = revision + 1, updatedAtEpochMs = :updatedAtEpochMs " +
            "WHERE id = :id AND deleteState = 'ACTIVE'",
    )
    suspend fun recordPhotoMutation(id: String, updatedAtEpochMs: Long, mode: String?): Int

    @Query(
        "UPDATE reports SET title = :title, jobDate = :jobDate, staffName = :staffName, " +
            "locationText = :locationText, notes = :notes, revision = revision + 1, " +
            "updatedAtEpochMs = :updatedAtEpochMs " +
            "WHERE id = :id AND deleteState = 'ACTIVE' AND revision = :expectedRevision",
    )
    suspend fun updateDetails(
        id: String,
        expectedRevision: Int,
        title: String,
        jobDate: String,
        staffName: String,
        locationText: String?,
        notes: String,
        updatedAtEpochMs: Long,
    ): Int

    @Query(
        "UPDATE reports SET photoWatermarkConfigVersion = :configVersion, " +
            "photoWatermarkConfigJson = :configJson, allowDeviceGps = :allowDeviceGps, " +
            "readExifGps = :readExifGps, watermarkGps = :watermarkGps, " +
            "revision = revision + 1, updatedAtEpochMs = :updatedAtEpochMs " +
            "WHERE id = :id AND deleteState = 'ACTIVE'",
    )
    suspend fun updatePhotoWatermarkSettings(
        id: String,
        configVersion: Int,
        configJson: String,
        allowDeviceGps: Boolean,
        readExifGps: Boolean,
        watermarkGps: Boolean,
        updatedAtEpochMs: Long,
    ): Int
}

@Database(
    entities = [
        ProjectEntity::class,
        ReportEntity::class,
        PhotoEntity::class,
        ReportPhotoUse::class,
        ReportFieldValueEntity::class,
        PhotoEvidenceEntity::class,
        AutoLaporProfileRow::class, AutoLaporPresetRow::class, AutoLaporSessionRow::class,
    ],
    version = 13,
    exportSchema = true,
)
abstract class ReportDatabase : RoomDatabase() {
    abstract fun reportDao(): ReportDao
    abstract fun photoDao(): PhotoDao
    abstract fun autoLaporDao(): AutoLaporDao
    companion object {
        internal fun migrationsForTests(): Array<Migration> = arrayOf(
            MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6,
            MIGRATION_6_7, ProjectMigration7To8.migration, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, PHOTO_USES_11_12, AUTO_LAPOR_12_13,
        )

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "CREATE TABLE IF NOT EXISTS `photos` (`id` TEXT NOT NULL, `reportId` TEXT NOT NULL, " +
                        "`sourceRelativePath` TEXT NOT NULL, `sourceKind` TEXT NOT NULL, `sourceSha256` TEXT NOT NULL, " +
                        "`mimeType` TEXT NOT NULL, `byteSize` INTEGER NOT NULL, `pixelWidth` INTEGER NOT NULL, " +
                        "`pixelHeight` INTEGER NOT NULL, `captureTimeUtcEpochMs` INTEGER, `importedAtEpochMs` INTEGER NOT NULL, " +
                        "`orientationDegrees` INTEGER NOT NULL, `sortOrder` INTEGER NOT NULL, `processingStatus` TEXT NOT NULL, " +
                        "PRIMARY KEY(`id`), FOREIGN KEY(`reportId`) REFERENCES `reports`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE RESTRICT)",
                )
                database.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_photos_reportId_sortOrder` " +
                        "ON `photos` (`reportId`, `sortOrder`)",
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_photos_reportId_captureTimeUtcEpochMs` " +
                        "ON `photos` (`reportId`, `captureTimeUtcEpochMs`)",
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_photos_sourceSha256` ON `photos` (`sourceSha256`)",
                )
            }
        }
        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE `reports` ADD COLUMN `photoOrderMode` TEXT NOT NULL DEFAULT 'AUTO'")
                database.execSQL("ALTER TABLE `photos` ADD COLUMN `categoryId` TEXT")
                database.execSQL("ALTER TABLE `photos` ADD COLUMN `caption` TEXT")
            }
        }
        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "ALTER TABLE `photos` ADD COLUMN `layoutPlacementJson` TEXT NOT NULL " +
                        "DEFAULT '$DEFAULT_PHOTO_PLACEMENT_JSON'",
                )
            }
        }
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE `reports` ADD COLUMN `allowDeviceGps` INTEGER NOT NULL DEFAULT 0")
                database.execSQL("ALTER TABLE `reports` ADD COLUMN `readExifGps` INTEGER NOT NULL DEFAULT 0")
                database.execSQL("ALTER TABLE `reports` ADD COLUMN `watermarkGps` INTEGER NOT NULL DEFAULT 0")
                database.execSQL("ALTER TABLE `reports` ADD COLUMN `locationPolicyVersion` INTEGER NOT NULL DEFAULT 1")
                database.execSQL("ALTER TABLE `reports` ADD COLUMN `photoWatermarkConfigVersion` INTEGER NOT NULL DEFAULT 1")
                database.execSQL(
                    "ALTER TABLE `reports` ADD COLUMN `photoWatermarkConfigJson` TEXT NOT NULL " +
                        "DEFAULT '${ReportPhotoWatermarkConfigV1.DEFAULT_JSON}'",
                )
                database.execSQL("ALTER TABLE `photos` ADD COLUMN `latitude` REAL")
                database.execSQL("ALTER TABLE `photos` ADD COLUMN `longitude` REAL")
                database.execSQL("ALTER TABLE `photos` ADD COLUMN `locationAccuracyMeters` REAL")
                database.execSQL("ALTER TABLE `photos` ADD COLUMN `locationCapturedAtEpochMs` INTEGER")
                database.execSQL("ALTER TABLE `photos` ADD COLUMN `locationSource` TEXT")
                database.execSQL("ALTER TABLE `photos` ADD COLUMN `derivativeRelativePath` TEXT")
            }
        }
        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "ALTER TABLE `photos` ADD COLUMN `deleteState` TEXT NOT NULL DEFAULT 'ACTIVE'",
                )
            }
        }
        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE `reports` ADD COLUMN `notes` TEXT NOT NULL DEFAULT ''")
            }
        }
        internal val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE `photos` ADD COLUMN `pairId` TEXT")
            }
        }
        internal val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(database: SupportSQLiteDatabase) {
                database.execSQL(
                    "CREATE TABLE IF NOT EXISTS `photo_evidence` (`photoId` TEXT NOT NULL, " +
                        "`evidenceId` TEXT NOT NULL, `reportId` TEXT NOT NULL, `formatVersion` INTEGER NOT NULL, " +
                        "`origin` TEXT NOT NULL, `state` TEXT NOT NULL, `captureTimeUtcEpochMs` INTEGER, " +
                        "`timestampSource` TEXT NOT NULL, `timezoneOffsetMinutes` INTEGER NOT NULL, " +
                        "`importedAtEpochMs` INTEGER NOT NULL, `orientationDegrees` INTEGER NOT NULL, " +
                        "`sourceSha256` TEXT NOT NULL, `sourceBytes` INTEGER NOT NULL, `sourceMime` TEXT NOT NULL, " +
                        "`derivativeRelativePath` TEXT, `derivativeSha256` TEXT, `derivativeBytes` INTEGER, " +
                        "`watermarkConfigJson` TEXT NOT NULL, `watermarkLinesJson` TEXT NOT NULL, " +
                        "`locationLatitude` REAL, `locationLongitude` REAL, `locationAccuracyMeters` REAL, " +
                        "`locationSource` TEXT, `signerFingerprint` TEXT, `publicKeyBase64` TEXT, " +
                        "`signatureBase64` TEXT, `errorMessage` TEXT, `createdAtEpochMs` INTEGER NOT NULL, " +
                        "`updatedAtEpochMs` INTEGER NOT NULL, PRIMARY KEY(`photoId`), " +
                        "FOREIGN KEY(`photoId`) REFERENCES `photos`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)",
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_photo_evidence_reportId` ON `photo_evidence` (`reportId`)",
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_photo_evidence_state` ON `photo_evidence` (`state`)",
                )
            }
        }
        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(database: SupportSQLiteDatabase) {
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
            }
        }



        fun open(context: Context, name: String = "reports.db"): ReportDatabase =
            Room.databaseBuilder(context.applicationContext, ReportDatabase::class.java, name)
                .addMigrations(
                    MIGRATION_1_2,
                    MIGRATION_2_3,
                    MIGRATION_3_4,
                    MIGRATION_4_5,
                    MIGRATION_5_6,
                    MIGRATION_6_7,
                    ProjectMigration7To8.migration,
                    MIGRATION_8_9,
                    MIGRATION_9_10,
                    MIGRATION_10_11,
                    PHOTO_USES_11_12, AUTO_LAPOR_12_13,
                )
                .build()


    }
}

class PreferenceActiveReportStore(context: Context, keyName: String = "active_report_id") {
    private val store: DataStore<Preferences> = context.applicationContext.activeReportDataStore
    private val key = stringPreferencesKey(keyName)
    suspend fun get(): String? = store.data.first()[key]
    suspend fun set(id: String?) { store.edit { if (id == null) it.remove(key) else it[key] = id } }
    suspend fun clearForDeletion(id: String) {
        if (get() == id) set(NO_ACTIVE_REPORT_ID)
    }

    companion object {
        const val NO_ACTIVE_REPORT_ID = "__NO_ACTIVE_REPORT__"
    }
}

class PreferenceLastProjectStore(context: Context, keyName: String = "last_project_id") {
    private val store: DataStore<Preferences> = context.applicationContext.activeReportDataStore
    private val key = stringPreferencesKey(keyName)
    suspend fun get(): String? = store.data.first()[key]
    suspend fun set(projectId: String?) {
        store.edit { preferences ->
            if (projectId == null) preferences.remove(key) else preferences[key] = projectId
        }
    }
}

data class ReportDraft(
    val id: String,
    val templateId: String,
    val templateSchemaVersion: Int,
    val templateContentRevision: Int,
    val templateDefinitionSha256: String,
    val templateName: String,
    val title: String,
    val jobDate: String,
    val staffName: String,
    val locationText: String?,
    val status: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    val revision: Int,
    val deleteState: String,
    val photoOrderMode: String = "AUTO",
    val photoWatermarkConfigVersion: Int = ReportPhotoWatermarkConfigV1.VERSION,
    val photoWatermarkConfigJson: String = ReportPhotoWatermarkConfigV1.DEFAULT_JSON,
    val allowDeviceGps: Boolean = false,
    val readExifGps: Boolean = false,
    val watermarkGps: Boolean = false,
    val locationPolicyVersion: Int = 1,
    val notes: String = "",
    val projectId: String? = null,
    val autoLaporJson: String = "",
)

data class ReportTemplateSnapshot(
    val id: String,
    val name: String,
    val schemaVersion: Int,
    val contentRevision: Int,
    val definitionSha256: String,
    val photoWatermarkDefaults: com.fotolapor.poc.watermark.PhotoWatermarkConfig =
        com.fotolapor.poc.watermark.PhotoWatermarkConfig(),
)
class ReportRepository(private val dao: ReportDao, private val activeStore: PreferenceActiveReportStore) {
    suspend fun allProjects(): List<ProjectEntity> = dao.activeProjects()

    suspend fun archivedProjects(): List<ProjectEntity> = dao.archivedProjects()

    suspend fun setProjectArchived(projectId: String, archived: Boolean) {
        require(dao.setProjectArchived(projectId, archived, System.currentTimeMillis()) == 1) {
            "Proyek tidak ditemukan."
        }
    }

    suspend fun createProject(name: String): ProjectEntity {
        val normalizedName = name.trim()
        require(normalizedName.isNotEmpty()) { "Nama proyek wajib diisi." }
        val now = System.currentTimeMillis()
        val project = ProjectEntity(UUID.randomUUID().toString(), normalizedName, now, now)
        dao.insertProject(project)
        return project
    }
    suspend fun reportFieldValues(
        reportId: String,
        fields: List<TemplateFieldDefinition>,
    ): Map<String, String> {
        validateFieldDefinitions(fields)
        val definitions = fields.associateBy(TemplateFieldDefinition::fieldId)
        return dao.fieldValues(reportId).associate { row ->
            val definition = definitions[row.fieldId]
                ?: throw IllegalStateException("Nilai field tidak cocok dengan revisi template laporan.")
            row.fieldId to ReportFieldValueCodec.decode(definition, row.valueType to row.valueJson)
        }
    }

    suspend fun saveReportFieldValues(
        reportId: String,
        expectedRevision: Int,
        fields: List<TemplateFieldDefinition>,
        values: Map<String, String>,
    ): ReportDraft {
        validateFieldDefinitions(fields)
        val definitions = fields.associateBy(TemplateFieldDefinition::fieldId)
        require(values.keys.all(definitions::containsKey)) { "Ada nilai field yang tidak ditemukan pada template." }
        val now = System.currentTimeMillis()
        val rows = fields.map { field ->
            val (type, json) = ReportFieldValueCodec.encode(field, values[field.fieldId].orEmpty())
            ReportFieldValueEntity(
                reportId = reportId,
                fieldId = field.fieldId,
                valueType = type,
                valueJson = json,
                updatedAtEpochMs = now,
            )
        }
        dao.replaceReportFieldValues(reportId, expectedRevision, now, rows)
        return requireNotNull(dao.byId(reportId)) { "Laporan tidak ditemukan." }.toDraft()
    }

    /**
     * Saves basic details and template field values atomically.
     * All validation and field encoding happen before any write, and the
     * write itself is a single Room transaction, so a failure cannot
     * leave a partial save or a stale optimistic revision behind.
     */
    suspend fun saveReportEverything(
        reportId: String,
        expectedRevision: Int,
        title: String,
        jobDate: String,
        staffName: String,
        locationText: String?,
        notes: String,
        fields: List<TemplateFieldDefinition>,
        values: Map<String, String>,
    ): ReportDraft {
        val normalizedTitle = title.trim()
        val normalizedDate = jobDate.trim()
        val normalizedStaff = staffName.trim()
        val normalizedLocation = locationText?.trim()?.takeIf(String::isNotEmpty)
        val normalizedNotes = notes.trim()
        require(normalizedTitle.isNotEmpty()) { "Judul wajib diisi." }
        require(normalizedStaff.isNotEmpty()) { "Nama petugas wajib diisi." }
        require(isValidJobDate(normalizedDate)) {
            "Tanggal tidak valid. Gunakan format YYYY-MM-DD, lalu simpan kembali."
        }
        validateFieldDefinitions(fields)
        val definitions = fields.associateBy(TemplateFieldDefinition::fieldId)
        require(values.keys.all(definitions::containsKey)) { "Ada nilai field yang tidak ditemukan pada template." }
        val current = requireNotNull(dao.byId(reportId)) { "Laporan tidak ditemukan." }
        check(current.deleteState == "ACTIVE") { "Laporan tidak dapat diperbarui." }
        check(current.revision == expectedRevision) {
            "Data laporan berubah. Batal lalu buka kembali untuk memuat data terbaru."
        }
        val now = maxOf(System.currentTimeMillis(), current.updatedAtEpochMs + 1)
        val rows = if (fields.isEmpty()) {
            null
        } else {
            fields.map { field ->
                val (type, json) = ReportFieldValueCodec.encode(field, values[field.fieldId].orEmpty())
                ReportFieldValueEntity(
                    reportId = reportId,
                    fieldId = field.fieldId,
                    valueType = type,
                    valueJson = json,
                    updatedAtEpochMs = now,
                )
            }
        }
        dao.saveDetailsAndFieldValues(
            reportId = reportId,
            expectedRevision = expectedRevision,
            title = normalizedTitle,
            jobDate = jobDate,
            staffName = normalizedStaff,
            locationText = normalizedLocation,
            notes = normalizedNotes,
            updatedAtEpochMs = now,
            values = rows,
        )
        return requireNotNull(dao.byId(reportId)) { "Laporan tidak ditemukan." }.toDraft()
    }

    private fun validateFieldDefinitions(fields: List<TemplateFieldDefinition>) {
        require(fields.size <= 256) { "Template memiliki terlalu banyak field." }
        require(fields.map(TemplateFieldDefinition::fieldId).toSet().size == fields.size) {
            "ID field template tidak unik."
        }
    }


    suspend fun allReports(): List<ReportDraft> = dao.all().map { it.toDraft() }

    suspend fun createDraft(
        projectId: String,
        template: BuiltInTemplate,
        title: String,
        jobDate: String,
        staffName: String,
        locationText: String?,
        reportId: String = UUID.randomUUID().toString(),
        photoWatermarkDefaultsOverride: PhotoWatermarkConfig? = null,
    ): ReportDraft {
        require(template in com.fotolapor.poc.report.BuiltInTemplates.all) {
            "Template bawaan tidak tersedia."
        }
        return createDraft(
            projectId,
            ReportTemplateSnapshot(
                id = template.id,
                name = template.name,
                schemaVersion = template.schemaVersion,
                contentRevision = template.contentRevision,
                definitionSha256 = template.sha256,
                photoWatermarkDefaults = photoWatermarkDefaultsOverride ?: template.photoWatermarkDefaults,
            ),
            title,
            jobDate,
            staffName,
            locationText,
            reportId,
        )
    }

    suspend fun createDraft(
        projectId: String,
        template: ReportTemplateSnapshot,
        title: String,
        jobDate: String,
        staffName: String,
        locationText: String?,
        reportId: String = UUID.randomUUID().toString(),
    ): ReportDraft {
        require(template.id.matches(Regex("[A-Za-z0-9._-]{1,128}"))) {
            "Template tidak valid."
        }
        require(template.name.isNotBlank() && template.name.trim() == template.name &&
            template.name.length <= 80
        ) { "Nama template tidak valid." }
        require(template.schemaVersion in 1..MAX_SUPPORTED_TEMPLATE_SCHEMA_VERSION &&
            template.contentRevision >= 1 && template.definitionSha256.matches(Regex("[0-9a-f]{64}"))
        ) { "Versi template tidak valid." }
        require(title.isNotBlank()) { "Judul wajib diisi." }
        require(staffName.isNotBlank()) { "Nama petugas wajib diisi." }
        require(isValidJobDate(jobDate)) { "Tanggal tidak valid. Gunakan format YYYY-MM-DD, lalu simpan kembali." }
        val now = System.currentTimeMillis()
        val entity = ReportEntity(
            id = reportId,
            templateId = template.id,
            templateSchemaVersion = template.schemaVersion,
            templateContentRevision = template.contentRevision,
            templateDefinitionSha256 = template.definitionSha256,
            templateName = template.name,
            title = title.trim(),
            jobDate = jobDate,
            staffName = staffName.trim(),
            locationText = locationText?.trim()?.takeIf(String::isNotEmpty),
            createdAtEpochMs = now,
            updatedAtEpochMs = now,
            revision = 0,
            status = "DRAFT",
            deleteState = "ACTIVE",
            photoOrderMode = "AUTO",
            photoWatermarkConfigVersion = ReportPhotoWatermarkConfigV1.VERSION,
            photoWatermarkConfigJson = ReportPhotoWatermarkConfigJson.encode(
                ReportPhotoWatermarkConfigV1.fromTemplate(template.photoWatermarkDefaults),
            ),
            allowDeviceGps = false,
            readExifGps = false,
            watermarkGps = template.photoWatermarkDefaults.includeGps,
            locationPolicyVersion = 1,
            projectId = projectId,
        )
        val saved = dao.insertDraftForActiveProject(entity)
        activeStore.set(saved.id)
        return saved.toDraft()
    }

    suspend fun updateDetails(
        reportId: String,
        expectedRevision: Int,
        title: String,
        jobDate: String,
        staffName: String,
        locationText: String?,
        notes: String,
    ): ReportDraft {
        val normalizedTitle = title.trim()
        val normalizedDate = jobDate.trim()
        val normalizedStaff = staffName.trim()
        val normalizedLocation = locationText?.trim()?.takeIf(String::isNotEmpty)
        val normalizedNotes = notes.trim()
        require(normalizedTitle.isNotEmpty()) { "Judul wajib diisi." }
        require(normalizedStaff.isNotEmpty()) { "Nama petugas wajib diisi." }
        require(isValidJobDate(normalizedDate)) {
            "Tanggal tidak valid. Gunakan format YYYY-MM-DD, lalu simpan kembali."
        }

        val current = requireNotNull(dao.byId(reportId)) { "Laporan tidak ditemukan." }
        check(current.deleteState == "ACTIVE") { "Laporan tidak dapat diperbarui." }
        check(current.revision == expectedRevision) {
            "Data laporan berubah. Batal lalu buka kembali untuk memuat data terbaru."
        }
        if (current.title == normalizedTitle &&
            current.jobDate == normalizedDate &&
            current.staffName == normalizedStaff &&
            current.locationText == normalizedLocation &&
            current.notes == normalizedNotes
        ) {
            return current.toDraft()
        }

        val updated = dao.updateDetails(
            id = reportId,
            expectedRevision = expectedRevision,
            title = normalizedTitle,
            jobDate = normalizedDate,
            staffName = normalizedStaff,
            locationText = normalizedLocation,
            notes = normalizedNotes,
            updatedAtEpochMs = maxOf(System.currentTimeMillis(), current.updatedAtEpochMs + 1),
        )
        check(updated == 1) {
            "Data laporan berubah. Batal lalu buka kembali untuk memuat data terbaru."
        }
        return requireNotNull(dao.byId(reportId)) { "Laporan tidak ditemukan." }.toDraft()
    }

    suspend fun selectActiveReport(id: String) {
        val report = requireNotNull(dao.byId(id)) { "Laporan tidak ditemukan." }
        require(report.deleteState == "ACTIVE") { "Laporan tidak dapat dijadikan sesi aktif." }
        activeStore.set(id)
    }
    suspend fun activeReportId(): String? = activeReport()?.id
    suspend fun activeReport(): ReportDraft? {
        val id = activeStore.get()
        if (id == PreferenceActiveReportStore.NO_ACTIVE_REPORT_ID) return null
        if (id == null) {
            val latest = dao.latest() ?: return null
            activeStore.set(latest.id)
            return latest.toDraft()
        }
        val report = dao.byId(id)
        if (report == null || report.deleteState == "DELETE_PENDING") {
            activeStore.set(PreferenceActiveReportStore.NO_ACTIVE_REPORT_ID)
            return null
        }
        if (report.deleteState != "ACTIVE" || report.projectId == QUICK_PROJECT_ID) return null
        return report.toDraft()
    }
    suspend fun report(id: String): ReportDraft? = dao.byId(id)?.toDraft()

}
    internal fun ReportEntity.toDraft() = ReportDraft(
        id,
        templateId,
        templateSchemaVersion,
        templateContentRevision,
        templateDefinitionSha256,
        templateName,
        title,
        jobDate,
        staffName,
        locationText,
        status,
        createdAtEpochMs,
        updatedAtEpochMs,
        revision,
        deleteState,
        photoOrderMode,
        photoWatermarkConfigVersion,
        photoWatermarkConfigJson,
        allowDeviceGps,
        readExifGps,
        watermarkGps,
        locationPolicyVersion,
        notes = notes,
        projectId = projectId,
        autoLaporJson = autoLaporJson,
    )
