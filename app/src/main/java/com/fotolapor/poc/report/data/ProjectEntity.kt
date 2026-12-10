package com.fotolapor.poc.report.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

internal const val LEGACY_PREVIOUS_REPORTS_PROJECT_ID = "legacy-previous-reports"

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey val id: String,
    val name: String,
    val createdAtEpochMs: Long,
    val updatedAtEpochMs: Long,
    @ColumnInfo(defaultValue = "0")
    val isArchived: Boolean = false,
)
