package com.fotolapor.poc.report.data

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException

/** A logical snapshot; no executable DDL, preferences, live SQLite pages, WAL, or jobs are imported. */
internal object AutoLaporBackupRows {
    private class Table(val name: String, val keys: List<String>, val filter: String = "1")
    private val tables = listOf(
        Table("projects", listOf("id")),
        Table("reports", listOf("id")),
        Table("photos", listOf("id"), "deleteState='ACTIVE'"),
        Table("report_photos", listOf("reportId", "id"), "deleteState='ACTIVE'"),
        Table("report_field_values", listOf("reportId", "fieldId")),
        Table("photo_evidence", listOf("photoId"), "photoId IN (SELECT id FROM photos WHERE deleteState='ACTIVE')"),
        Table("auto_profile", listOf("id")),
        Table("auto_presets", listOf("id")),
        Table("auto_sessions", listOf("reportId")),
    )
    private const val MAX_TEXT = 1_800_000 // Less than a single CursorWindow on Android 7.
    private const val FORMAT_SCHEMA = 13
    private val GPS_FLAGS = listOf("allowDeviceGps", "readExifGps", "watermarkGps")
    private const val BAD_FORMAT = "Struktur data cadangan tidak sesuai."
    private const val CONFLICT = "Data dengan ID yang sama sudah berubah. Tidak ada data yang ditimpa."

    private fun columns(db: SupportSQLiteDatabase, table: Table): Map<String, String> =
        db.query("PRAGMA table_info(" + table.name + ")").use { c ->
            sortedMapOf<String, String>().apply {
                while (c.moveToNext()) put(c.getString(1), c.getString(2))
                require(isNotEmpty() && keys.containsAll(table.keys)) { BAD_FORMAT }
            }
        }

    private fun row(cursor: Cursor): ContentValues = ContentValues(cursor.columnCount).apply {
        for (i in 0 until cursor.columnCount) {
            val name = cursor.getColumnName(i)
            when (cursor.getType(i)) {
                Cursor.FIELD_TYPE_NULL -> putNull(name)
                Cursor.FIELD_TYPE_STRING -> put(name, cursor.getString(i))
                Cursor.FIELD_TYPE_INTEGER -> put(name, cursor.getLong(i))
                Cursor.FIELD_TYPE_FLOAT -> put(name, cursor.getDouble(i))
                else -> throw IOException(BAD_FORMAT)
            }
        }
    }

    private inline fun rows(db: SupportSQLiteDatabase, table: Table, read: (ContentValues) -> Unit) {
        db.query(
            "SELECT * FROM " + table.name + " WHERE " + table.filter +
                " ORDER BY " + table.keys.joinToString(","),
        ).use { cursor -> while (cursor.moveToNext()) read(row(cursor)) }
    }

    fun count(db: SupportSQLiteDatabase, sql: String): Int =
        db.query("SELECT count(*) FROM " + sql).use { it.moveToFirst(); it.getInt(0) }

    fun writableSnapshot(db: SupportSQLiteDatabase) {
        require(db.version == FORMAT_SCHEMA) { "Versi basis data belum didukung cadangan ini." }
        require(count(db, "reports WHERE deleteState!='ACTIVE'") == 0 &&
            count(db, "report_photos WHERE deleteState='DELETE_PENDING'") == 0) {
            "Tunggu penghapusan laporan selesai sebelum mencadangkan."
        }
        require(count(db, "photo_evidence e JOIN photos p ON p.id=e.photoId " +
            "WHERE p.deleteState='ACTIVE' AND e.state='PENDING'") == 0) {
            "Tunggu penyegelan foto selesai sebelum mencadangkan."
        }
    }

    fun write(db: SupportSQLiteDatabase, out: DataOutputStream) {
        out.writeInt(FORMAT_SCHEMA)
        for (table in tables) {
            val columns = columns(db, table)
            out.writeUTF(table.name)
            out.writeUTF(columns.entries.joinToString("|") { it.key + ":" + it.value })
            rows(db, table) { item ->
                out.writeByte(1)
                for ((name, type) in columns) {
                    val value = item.get(name)
                    if (value == null) {
                        out.writeByte(0)
                        continue
                    }
                    out.writeByte(1)
                    when (type) {
                        "TEXT" -> {
                            val bytes = (value as String).toByteArray(Charsets.UTF_8)
                            require(bytes.size <= MAX_TEXT) { "Metadata terlalu besar untuk dicadangkan." }
                            out.writeInt(bytes.size)
                            out.write(bytes)
                        }
                        "INTEGER" -> out.writeLong((value as Number).toLong())
                        "REAL" -> out.writeDouble((value as Number).toDouble())
                        else -> throw IOException(BAD_FORMAT)
                    }
                }
            }
            out.writeByte(0)
        }
    }

    private fun DataInputStream.flag(): Boolean = readUnsignedByte().also { require(it <= 1) { BAD_FORMAT } } == 1

    /** Destination is always an isolated database created by our own Room schema. */
    fun read(input: DataInputStream, stage: SupportSQLiteDatabase) {
        require(input.readInt() == FORMAT_SCHEMA && stage.version == FORMAT_SCHEMA) {
            "Versi basis data cadangan tidak kompatibel."
        }
        for (table in tables) {
            val columns = columns(stage, table)
            require(input.readUTF() == table.name &&
                input.readUTF() == columns.entries.joinToString("|") { it.key + ":" + it.value }) { BAD_FORMAT }
            while (input.flag()) {
                val values = ContentValues()
                for ((name, type) in columns) {
                    if (!input.flag()) {
                        values.putNull(name)
                        continue
                    }
                    when (type) {
                        "TEXT" -> {
                            val n = input.readInt()
                            require(n in 0..MAX_TEXT) { BAD_FORMAT }
                            val bytes = ByteArray(n).also(input::readFully)
                            val text = String(bytes, Charsets.UTF_8)
                            require(text.toByteArray(Charsets.UTF_8).contentEquals(bytes)) { BAD_FORMAT }
                            values.put(name, text)
                        }
                        "INTEGER" -> values.put(name, input.readLong())
                        "REAL" -> values.put(name, input.readDouble().also { require(it.isFinite()) { BAD_FORMAT } })
                        else -> throw IOException(BAD_FORMAT)
                    }
                }
                checkValues(table, values)
                insert(stage, table, values)
            }
        }
        stage.query("PRAGMA foreign_key_check").use { require(!it.moveToFirst()) { BAD_FORMAT } }
        writableSnapshot(stage)
    }

    private fun checkValues(table: Table, item: ContentValues) {
        require(table.keys.all { !item.getAsString(it).isNullOrBlank() }) { BAD_FORMAT }
        if (item.containsKey("deleteState")) require(item.getAsString("deleteState") == "ACTIVE") { BAD_FORMAT }
        if (item.containsKey("reportId")) require(
            Regex("[A-Za-z0-9_-]{1,80}").matches(item.getAsString("reportId")),
        ) { BAD_FORMAT }
        when (table.name) {
            "reports" -> {
                require(Regex("[A-Za-z0-9_-]{1,80}").matches(item.getAsString("id"))) { BAD_FORMAT }
                require((item.getAsString("id") == QUICK_PHOTO_ID) ==
                    (item.getAsString("projectId") == QUICK_PROJECT_ID)) { BAD_FORMAT }
                require(item.getAsLong("revision") in 0L..Int.MAX_VALUE.toLong()) { BAD_FORMAT }
                require(GPS_FLAGS.all { item.getAsLong(it) in 0L..1L }) { BAD_FORMAT }
            }
            "photos" -> {
                val id = item.getAsString("id")
                checkPhotoPath(item.getAsString("sourceRelativePath"), id)
                val derivative = item.getAsString("derivativeRelativePath")
                if (derivative != null && derivative != "photo-evidence-derivatives/" + id + ".jpg") {
                    // Rebuildable thumbnails are never copied from another installation.
                    require(derivative.startsWith("photo-derivatives/")) { BAD_FORMAT }
                    item.putNull("derivativeRelativePath")
                    item.put("processingStatus", "SOURCE_SAVED")
                }
            }
            "photo_evidence" -> {
                require(item.getAsString("state") in setOf("SEALED", "GPS_REVOKED", "FAILED") &&
                    item.getAsInteger("formatVersion") == 2) { BAD_FORMAT }
                if (item.getAsString("state") != "SEALED") {
                    require(item.getAsString("derivativeRelativePath") == null) { BAD_FORMAT }
                }
                if (item.getAsString("state") == "GPS_REVOKED") {
                    require(listOf("locationLatitude", "locationLongitude", "locationAccuracyMeters",
                        "locationSource").all { item.get(it) == null }) { BAD_FORMAT }
                }
            }
            "auto_profile" -> require(item.getAsString("id") == "local") { BAD_FORMAT }
            "auto_sessions" -> require(item.getAsInteger("activeSlot") in listOf(null, 1)) { BAD_FORMAT }
        }
    }

    private fun insert(db: SupportSQLiteDatabase, table: Table, item: ContentValues) {
        check(db.insert(table.name, SQLiteDatabase.CONFLICT_ABORT, item) != -1L) { BAD_FORMAT }
    }

    /** Called inside the destination transaction. Never use SQL REPLACE, even for an identical ID. */
    fun merge(source: SupportSQLiteDatabase, target: SupportSQLiteDatabase, restoring: Boolean): Int {
        var added = 0
        for (table in tables) {
            val where = table.keys.joinToString(" AND ") { it + "=?" }
            rows(source, table) { incoming ->
                if (!restoring) {
                    insert(target, table, incoming)
                    return@rows
                }
                val args = table.keys.map { incoming.getAsString(it) }.toTypedArray()
                val existing = target.query("SELECT * FROM " + table.name + " WHERE " + where, args)
                    .use { c -> if (c.moveToFirst()) row(c) else null }
                // Historical, signed bytes are immutable. Location consent is device-local:
                // do not enable capture, EXIF lookup, or GPS display from a backup. Existing
                // unchanged local reports keep their local choice; repeats compare identically.
                if (table.name == "reports" && incoming != existing && GPS_FLAGS.any { incoming.getAsLong(it) != 0L }) {
                    GPS_FLAGS.forEach { incoming.put(it, 0L) }
                    incoming.put("revision", Math.addExact(incoming.getAsInteger("revision"), 1).toLong())
                }
                val quick = (table.name == "projects" && args[0] == QUICK_PROJECT_ID) ||
                    (table.name == "reports" && args[0] == QUICK_PHOTO_ID)
                if (existing != null) {
                    if (table.name == "photos") {
                        // Cache churn is not an asset change.
                        for (key in listOf("derivativeRelativePath", "processingStatus")) {
                            existing.remove(key)
                            incoming.remove(key)
                        }
                    }
                    require(existing == incoming || (quick &&
                        (table.name == "projects" || (existing.getAsString("deleteState") == "ACTIVE" &&
                            existing.getAsString("projectId") == QUICK_PROJECT_ID)))) { CONFLICT }
                } else {
                    insert(target, table, incoming)
                    added++
                }
            }
        }
        return added
    }
}
