package com.fotolapor.poc.report.data

import androidx.room.migration.Migration

internal object ReportRepositoryMigrationTestAccess {
    fun migrations(): Array<Migration> = ReportDatabase.migrationsForTests()
}
