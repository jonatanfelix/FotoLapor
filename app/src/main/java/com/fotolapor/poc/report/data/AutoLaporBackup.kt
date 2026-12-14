package com.fotolapor.poc.report.data

import android.content.Context
import android.system.Os
import android.system.OsConstants
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import com.fotolapor.poc.template.TemplateDocumentStore
import com.fotolapor.poc.watermark.PhotoEvidenceSeal
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigJson
import com.fotolapor.poc.watermark.StampLogo
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject

internal data class BackupSummary(
    val photos: Int,
    val reports: Int,
    val sessions: Int,
    val verified: Int,
    val presets: Int,
    val templates: Int,
    val hasProfile: Boolean,
    val addedPhotos: Int = 0,
    val addedReports: Int = 0,
    val addedRecords: Int = 0,
    val addedFiles: Int = 0,
)

/** Private on-device staging. No raw database files, keys, app preferences, jobs or OS grants. */
internal class AutoLaporBackup(
    private val context: Context,
    private val database: ReportDatabase,
    private val files: File = context.filesDir,
) {
    private companion object {
        val lock = Mutex()
        const val WATERMARK = "watermark-presets-v1.json"
        const val STAGE_DB = "flbk-private-stage-v1.db"
        const val RESERVATION = ".empty-reservation-v1"
        const val BAD_FILE = "Isi file cadangan tidak cocok dengan daftar foto."
        const val COLLISION = "File lokal berbeda. Pemulihan dibatalkan tanpa menimpa data."
        const val TEMPLATE_ID = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}"
        val templatePath = Regex("templates/" + TEMPLATE_ID + "([.]fltpl([.]deleted)?|[.]rev-[0-9]+[.]flrev)")
    }

    private data class Asset(val size: Long, val hash: String)
    private val stageDir get() = privateFile(files, ".flbk-private-stage-v1")

    /** Drop a previous interrupted private stage only, never the existing user database. */
    private fun removeStage() {
        val dir = stageDir
        if (dir.exists()) {
            recoverReservation(dir)
            require(dir.isDirectory && dir.deleteRecursively()) { "Area sementara belum bisa dibersihkan." }
        }
        if (context.getDatabasePath(STAGE_DB).exists()) {
            check(context.deleteDatabase(STAGE_DB)) { "Basis data sementara masih digunakan." }
        }
    }

    private suspend fun <T> staged(work: suspend (ReportDatabase) -> T): T = withContext(Dispatchers.IO) {
        lock.withLock {
            check(database.openHelper.databaseName != STAGE_DB)
            removeStage()
            check(stageDir.mkdirs()) { "Ruang untuk pemeriksaan cadangan tidak tersedia." }
            val stage = ReportDatabase.open(context.applicationContext, STAGE_DB)
            try {
                work(stage)
            } finally {
                stage.close()
                removeStage()
            }
        }
    }

    private fun required(db: SupportSQLiteDatabase): Map<String, Asset> {
        val assets = linkedMapOf<String, Asset>()
        db.query(
            "SELECT p.id,p.sourceRelativePath,p.byteSize,p.sourceSha256,p.sourceKind," +
                "e.state,e.derivativeRelativePath,e.derivativeBytes,e.derivativeSha256,e.sourceBytes," +
                "e.sourceSha256,e.origin FROM photos p LEFT JOIN photo_evidence e ON e.photoId=p.id " +
                "ORDER BY p.id",
        ).use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0)
                val path = c.getString(1)
                checkPhotoPath(path, id)
                val original = Asset(c.getLong(2), c.getString(3))
                require(original.size > 0 && assets.put(path, original) == null) { BAD_FILE }
                if (c.isNull(5)) continue // Legacy and non-evidence annotation copies stay unsealed.
                require(c.getLong(9) == original.size && c.getString(10) == original.hash &&
                    c.getString(11) == (if (c.getString(4) == "CAMERA") "CAMERA" else "IMPORT")) { BAD_FILE }
                if (c.getString(5) == "SEALED") {
                    val stamp = "photo-evidence-derivatives/" + id + ".jpg"
                    require(c.getString(6) == stamp && c.getLong(7) > 0 &&
                        assets.put(stamp, Asset(c.getLong(7), c.getString(8))) == null) { BAD_FILE }
                }
            }
        }
        return assets
    }

    private fun extras(root: File): List<String> = buildList {
        val templates = privateFile(root, "templates")
        if (templates.exists()) {
            val files = requireNotNull(templates.listFiles()) { "Folder template tidak dapat dibaca." }
            addAll(files.map { "templates/" + it.name }.filter(templatePath::matches).sorted())
        }
        require(!privateFile(root, WATERMARK + ".bak").exists() &&
            !privateFile(root, WATERMARK + ".new").exists()) {
            "Tunggu preset watermark selesai disimpan. Buka kembali daftar preset lalu coba lagi."
        }
        if (privateFile(root, WATERMARK).isFile) add(WATERMARK)
    }

    private fun streamFile(input: InputStream, output: OutputStream, size: Long): String {
        val buf = ByteArray(64 * 1024)
        val digest = MessageDigest.getInstance("SHA-256")
        var left = size
        while (left > 0) {
            val n = input.read(buf, 0, minOf(buf.size.toLong(), left).toInt())
            require(n > 0) { "Cadangan terputus atau file foto tidak lengkap." }
            output.write(buf, 0, n)
            digest.update(buf, 0, n)
            left -= n
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
    }

    private fun saveFiles(out: DataOutputStream, assets: Map<String, Asset>) {
        for (name in assets.keys + extras(files)) {
            val file = privateFile(files, name)
            val size = file.length()
            val asset = assets[name]
            require(file.isFile && size > 0 && (asset == null || size == asset.size)) { BAD_FILE }
            out.writeUTF(name)
            out.writeLong(size)
            val hash = file.inputStream().use { streamFile(it, out, size) }
            require(asset == null || hash == asset.hash) { BAD_FILE }
            out.writeUTF(hash)
        }
        out.writeUTF("")
    }

    private fun readFiles(input: DataInputStream, assets: Map<String, Asset>): Map<String, String> {
        val hashes = linkedMapOf<String, String>()
        val dir = stageDir
        while (true) {
            val name = input.readUTF()
            if (name.isEmpty()) break
            val asset = assets[name]
            require(name !in hashes && (asset != null || templatePath.matches(name) || name == WATERMARK)) { BAD_FILE }
            val size = input.readLong()
            require(size > 0 && when {
                asset != null -> size == asset.size
                name == WATERMARK -> size <= 8L * 1024 * 1024
                else -> size <= 128L * 1024 * 1024
            }) { BAD_FILE }
            require(size <= dir.usableSpace - 1024 * 1024) { "Ruang penyimpanan tidak cukup untuk pemulihan." }
            val file = privateFile(dir, name)
            val parent = requireNotNull(file.parentFile)
            check(parent.isDirectory || parent.mkdirs()) { "Folder sementara tidak tersedia." }
            val hash = FileOutputStream(file).use { out ->
                streamFile(input, out, size).also { out.fd.sync() }
            }
            require(input.readUTF() == hash && (asset == null || hash == asset.hash)) { BAD_FILE }
            hashes[name] = hash
        }
        require(hashes.keys.containsAll(assets.keys)) { BAD_FILE }
        return hashes
    }

    private suspend fun validate(stage: ReportDatabase, root: File): BackupSummary {
        val db = stage.openHelper.readableDatabase
        val stamps = privateFile(root, WATERMARK)
        var stampCount = 0
        if (stamps.isFile) {
            require(stamps.length() in 1L..8L * 1024 * 1024) { "Ukuran preset watermark tidak didukung." }
            val record = JSONObject(stamps.readText())
            require(record.getInt("version") == 1) { "Versi preset watermark tidak didukung." }
            val saved = record.getJSONArray("presets")
            stampCount = saved.length()
            val ids = mutableSetOf<String>()
            repeat(stampCount) {
                val preset = saved.getJSONObject(it)
                val id = preset.getString("id")
                val name = preset.getString("name").trim()
                require(id.isNotBlank() && ids.add(id) && name.length in 1..64 && name.none(Char::isISOControl))
                val config = ReportPhotoWatermarkConfigJson.decode(preset.getString("config"))
                config.style.logoPngBase64?.let { StampLogo.decode(it) }
            }
            require(record.isNull("defaultId") || record.getString("defaultId") in ids)
        }
        val jobs = stage.autoLaporDao()
        jobs.profile()?.let { profile ->
            require(profile.version >= 0)
            profile.normalized()
            if (profile.logoPngBase64.isNotBlank()) StampLogo.decode(profile.logoPngBase64)
        }
        for (row in jobs.presets()) {
            require(row.version >= 0)
            row.asPreset().normalized()
        }
        val templateStore = TemplateDocumentStore(privateFile(root, "templates"))
        val templates = extras(root).filter { it.endsWith(".fltpl") }
        for (entry in templates) templateStore.load(entry.substringAfter('/').removeSuffix(".fltpl"))
        val reports = ReportRepository(stage.reportDao(), PreferenceActiveReportStore(context))
        for (report in reports.allReports()) {
            val config = ReportPhotoWatermarkConfigJson.decode(report.photoWatermarkConfigJson)
            require(config.version == report.photoWatermarkConfigVersion)
            config.style.logoPngBase64?.let { StampLogo.decode(it) }
            val options = AutoLaporSnapshot.decode(report.autoLaporJson)
            require(options == null || options.templateId == report.templateId)
            options?.logoPngBase64?.takeIf { it.isNotBlank() }?.let { StampLogo.decode(it) }
            jobs.session(report.id)?.let { row ->
                require(row.stageId in requireNotNull(options).stages)
                require(row.activeSlot == null || row.completedAt == null)
                decodeStampIdentity(row.stampIdentityJson).logoPngBase64?.let { StampLogo.decode(it) }
            }
            reports.loadPinnedReportFields(report, templateStore)
        }
        val photos = PhotoRepository(stage, root)
        var verified = 0
        try {
            db.query("SELECT photoId FROM photo_evidence WHERE state='SEALED' ORDER BY photoId").use { cursor ->
                while (cursor.moveToNext()) {
                    currentCoroutineContext().ensureActive()
                    val check = photos.verifyEvidence(cursor.getString(0), emptySet())
                    require(check?.status == PhotoEvidenceSeal.Status.INTACT_UNKNOWN_SIGNER) {
                        "Tanda tangan foto lama tidak cocok. Proses dibatalkan."
                    }
                    verified++
                }
            }
        } finally {
            photos.finishSealing()
        }
        return BackupSummary(
            photos = AutoLaporBackupRows.count(db, "photos"),
            reports = AutoLaporBackupRows.count(db, "reports WHERE id != 'quick-photo-v1'"),
            sessions = AutoLaporBackupRows.count(db, "auto_sessions"),
            verified = verified,
            presets = stampCount + AutoLaporBackupRows.count(db, "auto_presets"),
            templates = templates.size,
            hasProfile = AutoLaporBackupRows.count(db, "auto_profile") > 0,
        )
    }

    suspend fun export(destination: OutputStream, password: CharArray): BackupSummary = staged { stage ->
        val snapshot = stage.openHelper.writableDatabase
        // The only live DB lock is for the metadata copy. Neither a SAF writer nor
        // slow media/encryption sits inside the user's Room transaction.
        database.withTransaction {
            val live = database.openHelper.readableDatabase
            AutoLaporBackupRows.writableSnapshot(live)
            snapshot.beginTransaction()
            try {
                AutoLaporBackupRows.merge(live, snapshot, restoring = false)
                snapshot.setTransactionSuccessful()
            } finally {
                snapshot.endTransaction()
            }
        }
        val summary = validate(stage, files)
        val assets = required(snapshot)
        AutoLaporBackupCipher.write(destination, password) { data ->
            AutoLaporBackupRows.write(snapshot, data)
            saveFiles(data, assets)
        }
        summary
    }

    suspend fun restore(
        source: InputStream,
        password: CharArray,
        confirm: suspend (BackupSummary) -> Boolean,
    ): BackupSummary? = staged { stage ->
        val snapshot = stage.openHelper.writableDatabase
        val hashes: Map<String, String>
        snapshot.beginTransaction()
        try {
            var parsed: Map<String, String>? = null
            AutoLaporBackupCipher.read(source, password) { input ->
                AutoLaporBackupRows.read(input, snapshot)
                parsed = readFiles(input, required(snapshot))
            }
            hashes = checkNotNull(parsed)
            snapshot.setTransactionSuccessful()
        } finally {
            snapshot.endTransaction()
        }
        val summary = validate(stage, stageDir)
        if (!confirm(summary)) return@staged null
        currentCoroutineContext().ensureActive()
        // Only this step touches the real store. Repeat conflict and reference checks
        // at commit time. Never replace an existing file, even during a rename race.
        withContext(NonCancellable) { install(snapshot, hashes, summary) }
    }

    /** A marker/revision cannot quietly hide or change an already installed template. */
    private fun validateCatalog(destination: File, incoming: Set<String>) {
        val local = extras(destination).filter(templatePath::matches).groupBy { it.substringBefore('.') }
        val groups = incoming.filter(templatePath::matches).groupBy { it.substringBefore('.') }
        for ((prefix, names) in groups) {
            val base = prefix + ".fltpl"
            require(base in names) { BAD_FILE }
            val previous = local[prefix] ?: continue
            // In a failed installation revisions may have been linked before the base file.
            require(if (base in previous) previous.toSet() == names.toSet() else names.containsAll(previous)) {
                COLLISION
            }
        }
    }

    /** Only paths this process created may be rolled back; never remove a replacement. */
    private data class OwnedFile(val file: File, val device: Long, val inode: Long, val size: Long) {
        fun unchanged(): Boolean = runCatching {
            val current = Os.lstat(file.path)
            current.st_dev == device && current.st_ino == inode && current.st_size == size &&
                file.isFile && file.canonicalFile == file.absoluteFile
        }.getOrDefault(false)

        fun removeIfOwned() {
            if (unchanged()) file.delete()
        }
    }

    /** A crash can leave an empty reserved name. Never discard a complete published file. */
    private fun recoverReservation(dir: File) {
        val journal = privateFile(dir, RESERVATION)
        if (!journal.isFile || journal.length() !in 1L..1024L) return
        val empty = runCatching {
            DataInputStream(journal.inputStream()).use { input ->
                val path = input.readUTF()
                require(path == WATERMARK || templatePath.matches(path) ||
                    path.startsWith("photos/") || path.startsWith("photo-evidence-derivatives/"))
                val owned = OwnedFile(privateFile(files, path), input.readLong(), input.readLong(), 0L)
                require(input.read() == -1)
                owned
            }
        }.getOrNull() ?: return
        empty.removeIfOwned()
    }

    /**
     * Android 7 app sandboxes may reject hard links (EACCES). The download is
     * already SHA-verified and fsynced in a sibling tree on this private volume.
     * Reserve exactly one absent name with O_EXCL, journal the empty inode and
     * only rename onto that reservation, never onto an unrelated existing file.
     * Room serializes writers and the backup mutex serializes restore attempts.
     */
    private fun publish(path: String, from: File, dest: File, installed: MutableList<OwnedFile>) {
        val staged = Os.lstat(from.path)
        check(staged.st_size > 0 && from.isFile) { BAD_FILE }
        val committed = OwnedFile(dest, staged.st_dev, staged.st_ino, staged.st_size)
        val journal = privateFile(stageDir, RESERVATION)
        val fd = Os.open(dest.path, OsConstants.O_WRONLY or OsConstants.O_CREAT or OsConstants.O_EXCL,
            OsConstants.S_IRUSR or OsConstants.S_IWUSR)
        try {
            val stat = Os.fstat(fd)
            val empty = OwnedFile(dest, stat.st_dev, stat.st_ino, 0L)
            try {
                FileOutputStream(journal).use { out ->
                    val record = DataOutputStream(out)
                    record.writeUTF(path)
                    record.writeLong(empty.device)
                    record.writeLong(empty.inode)
                    record.flush()
                    out.fd.sync()
                }
                check(empty.unchanged()) { COLLISION }
                Os.rename(from.path, dest.path)
                installed.add(committed)
                check(committed.unchanged()) { BAD_FILE }
                check(journal.delete()) { "File sementara belum dapat dibersihkan." }
            } catch (failure: Throwable) {
                empty.removeIfOwned()
                throw failure
            }
        } finally {
            Os.close(fd)
        }
    }

    private suspend fun install(
        snapshot: SupportSQLiteDatabase,
        hashes: Map<String, String>,
        summary: BackupSummary,
    ): BackupSummary {
        val installed = mutableListOf<OwnedFile>()
        var reachedCommit = false
        val dir = stageDir
        try {
            return database.withTransaction {
                val live = database.openHelper.writableDatabase
                val before = AutoLaporBackupRows.count(live, "photos")
                val existing = AutoLaporBackupRows.count(live, "reports WHERE id != 'quick-photo-v1'")
                val rows = AutoLaporBackupRows.merge(snapshot, live, restoring = true)
                validateCatalog(files, hashes.keys)
                // Publish a template only after its revision files and deletion marker.
                for ((path, digest) in hashes.entries.sortedBy { if (it.key.endsWith(".fltpl")) 1 else 0 }) {
                    val dest = privateFile(files, path)
                    if (dest.exists()) {
                        require(dest.isFile && dest.productPdfSha256() == digest) { COLLISION }
                        continue
                    }
                    val parent = requireNotNull(dest.parentFile)
                    check(parent.isDirectory || parent.mkdirs()) { "Folder tujuan tidak tersedia." }
                    publish(path, privateFile(dir, path), dest, installed)
                }
                summary.copy(
                    addedPhotos = AutoLaporBackupRows.count(live, "photos") - before,
                    addedReports = AutoLaporBackupRows.count(live, "reports WHERE id != 'quick-photo-v1'") - existing,
                    addedRecords = rows,
                    addedFiles = installed.size,
                ).also { reachedCommit = true }
            }
        } catch (failure: Throwable) {
            // An exception while committing or notifying Room may arrive after SQLite
            // durably committed. Retain complete files on an ambiguous outcome; a
            // second restore checks their hashes and cannot overwrite or double count.
            if (reachedCommit) throw failure
            for (file in installed.asReversed()) runCatching { file.removeIfOwned() }
            throw failure
        }
    }
}
