package com.fotolapor.poc.report.data

import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * A report/session unlink is *not* a trash action. Only unreferenced originals may enter
 * TRASH. The private Quick storage row isn't a real report use. PURGING is a durable
 * non-viewable tombstone so a process interruption can never resurrect missing bytes.
 */
internal class GalleryTrash(
    private val database: ReportDatabase,
    private val filesDir: File,
) {
    private companion object {
        val mutations = Mutex()
    }

    suspend fun entries(): List<PhotoEntity> = database.withTransaction {
        val db = database.openHelper.writableDatabase
        val owners = db.query(
            "SELECT DISTINCT reportId FROM photos WHERE deleteState IN ('TRASH','PURGING')",
        ).use { c -> buildList { while (c.moveToNext()) add(c.getString(0)) } }
        owners.flatMap { database.photoDao().storedAssets(it) }
            .filter { it.deleteState == "TRASH" || it.deleteState == "PURGING" }
            .sortedByDescending { it.importedAtEpochMs }
    }

    suspend fun move(photoIds: List<String>): Int = change(photoIds, "ACTIVE", "TRASH")
    suspend fun restore(photoIds: List<String>): Int = change(photoIds, "TRASH", "ACTIVE")

    private fun row(db: SupportSQLiteDatabase, id: String, expected: String): String {
        require(Regex("[A-Za-z0-9_-]{1,100}").matches(id)) { "ID foto tidak valid." }
        db.query(
            "SELECT p.deleteState,p.sourceRelativePath,r.deleteState," +
                "EXISTS(SELECT 1 FROM report_photos u WHERE u.id=p.id AND " +
                "(u.reportId!=? OR u.deleteState='DELETE_PENDING'))," +
                "EXISTS(SELECT 1 FROM photo_evidence e WHERE e.photoId=p.id AND e.state='PENDING') " +
                "FROM photos p JOIN reports r ON r.id=p.reportId WHERE p.id=?",
            arrayOf(QUICK_PHOTO_ID, id),
        ).use { c ->
            require(c.moveToFirst()) { "Foto tidak ditemukan. Muat ulang galeri." }
            val state = c.getString(0)
            require(state == expected || (expected == "PURGING" && state == "TRASH")) {
                if (state == "PURGING") "Penghapusan permanen belum tuntas. Ulangi hapus permanen."
                else "Status foto berubah. Muat ulang galeri."
            }
            require(c.getString(2) == "ACTIVE" && c.getInt(3) == 0) {
                "Foto masih dipakai laporan atau sesi. Lepaskan dari semua laporan dan sesi dahulu."
            }
            require(c.getInt(4) == 0) { "Foto masih disegel. Coba lagi sebentar." }
            val path = c.getString(1)
            checkPhotoPath(path, id)
            return path
        }
    }

    private suspend fun change(ids: List<String>, from: String, to: String): Int = mutations.withLock {
        require(ids.isNotEmpty() && ids.distinct().size == ids.size) { "Pilih foto yang berbeda." }
        database.withTransaction {
            val db = database.openHelper.writableDatabase
            for (id in ids) {
                val path = row(db, id, from)
                if (to == "ACTIVE") require(privateFile(filesDir, path).isFile) {
                    "Foto asli tidak ditemukan. Pemulihan dibatalkan."
                }
                db.execSQL("UPDATE photos SET deleteState=? WHERE id=?", arrayOf(to, id))
                db.execSQL(
                    "UPDATE report_photos SET deleteState=? WHERE id=? AND reportId=?",
                    arrayOf(to, id, QUICK_PHOTO_ID),
                )
            }
            ids.size
        }
    }

    /** Call only after the user explicitly confirms permanent deletion of the selected IDs. */
    suspend fun purge(photoIds: List<String>): Int = mutations.withLock {
        require(photoIds.isNotEmpty() && photoIds.distinct().size == photoIds.size) { "Pilih foto yang berbeda." }
        val paths = database.withTransaction {
            val db = database.openHelper.writableDatabase
            photoIds.associateWith { id ->
                val path = row(db, id, "PURGING")
                db.execSQL("UPDATE photos SET deleteState='PURGING' WHERE id=?", arrayOf(id))
                path
            }
        }
        withContext(Dispatchers.IO + NonCancellable) {
            for ((id, path) in paths) {
                val folder = path.substringAfter('/').substringBefore('/')
                val caches = privateFile(filesDir, "photo-derivatives/" + folder).listFiles().orEmpty()
                    .filter { it.name.matches(Regex(Regex.escape(id) + "-[a-f0-9]{32}[.]jpg")) }
                val originals = listOf(
                    privateFile(filesDir, path),
                    privateFile(filesDir, "photo-evidence-derivatives/" + id + ".jpg"),
                )
                for (file in originals + caches) {
                    require(file.canonicalFile == file.absoluteFile &&
                        (!file.exists() || (file.isFile && file.delete()))) {
                        "File belum terhapus. Ulangi hapus permanen di Sampah."
                    }
                }
            }
            database.withTransaction {
                val db = database.openHelper.writableDatabase
                for (id in photoIds) {
                    row(db, id, "PURGING")
                    db.execSQL("DELETE FROM report_photos WHERE id=? AND reportId=?", arrayOf(id, QUICK_PHOTO_ID))
                    db.execSQL("DELETE FROM photos WHERE id=? AND deleteState='PURGING'", arrayOf(id))
                }
                photoIds.size
            }
        }
    }
}

internal fun checkPhotoPath(path: String, id: String) {
    require(Regex("[A-Za-z0-9_-]{1,100}").matches(id) &&
        Regex("photos/[A-Za-z0-9_-]{1,80}/" + Regex.escape(id) + "[.](jpg|jpeg|png|webp|heic|heif|avif|img)").matches(path)) {
        "Lokasi asli foto tidak sesuai dengan identitasnya."
    }
}

internal fun privateFile(root: File, relative: String): File {
    val base = root.canonicalFile
    val file = File(base, relative).absoluteFile
    require(file.path.startsWith(base.path + File.separator) && file == file.canonicalFile) {
        "Lokasi file privat tidak valid."
    }
    return file
}
