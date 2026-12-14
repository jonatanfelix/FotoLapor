package com.fotolapor.poc.report

import android.content.ContentResolver
import android.database.sqlite.SQLiteConstraintException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.report.data.AutoLaporBackup
import com.fotolapor.poc.report.data.BackupSummary
import com.fotolapor.poc.report.data.ReportDatabase
import java.io.EOFException
import java.io.IOException
import java.security.DigestOutputStream
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun BackupSummary.describe(): String = buildString {
    append(photos).append(" foto · ").append(reports).append(" laporan · ").append(sessions).append(" sesi")
    append("\n").append(presets).append(" preset · ").append(templates).append(" template kustom")
    if (hasProfile) append(" · profil")
    append("\n").append(verified).append(" tanda tangan foto terverifikasi")
}

/** Check the actual file after the provider closes it, not just bytes handed to the stream. */
private suspend fun writeAndVerify(
    resolver: ContentResolver,
    uri: Uri,
    archive: AutoLaporBackup,
    password: CharArray,
): String {
    val digest = MessageDigest.getInstance("SHA-256")
    val summary = (resolver.openOutputStream(uri, "wt") ?: throw IOException()).use { output ->
        archive.export(DigestOutputStream(output, digest), password)
    }
    val readback = MessageDigest.getInstance("SHA-256")
    try {
        (resolver.openInputStream(uri) ?: throw IOException()).use { input ->
            val bytes = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(bytes)
                if (n < 0) break
                if (n > 0) readback.update(bytes, 0, n)
            }
        }
    } catch (error: Exception) {
        return "File ditulis, tetapi belum bisa dibaca kembali. Verifikasi dulu sebelum mengandalkan cadangan ini."
    }
    check(MessageDigest.isEqual(digest.digest(), readback.digest())) {
        "Isi file yang tersimpan berbeda. Buat cadangan baru di lokasi lain."
    }
    return "Cadangan tersimpan dan diperiksa.\n" + summary.describe()
}

private fun backupFailure(error: Exception): String = when (error) {
    is SQLiteConstraintException -> "Ada data atau sesi aktif yang bertabrakan. Pemulihan dibatalkan."
    is GeneralSecurityException, is EOFException -> "Kata sandi keliru atau file cadangan rusak. Periksa dan coba lagi."
    is IllegalArgumentException, is IllegalStateException -> error.message?.takeIf {
        it.startsWith("Data ") || it.startsWith("Versi ") || it.startsWith("Pilih ") ||
            it.startsWith("Foto ") || it.startsWith("Ruang ") || it.startsWith("Tunggu ") ||
            it.startsWith("File ") || it.startsWith("Isi ") || it.startsWith("Tanda tangan ") ||
            it.startsWith("Checksum ") || it.startsWith("Cadangan ")
    } ?: "Cadangan tidak cocok atau rusak. Periksa file dan coba lagi."
    else -> "Belum berhasil. Cek ruang penyimpanan, izin file, dan kelengkapan cadangan."
}

private enum class BackupMode { SAVE, OPEN }

/** Scoped Access Framework only. A passphrase is never persisted across process death or rotation. */
@Composable
internal fun AutoLaporBackupActions(database: ReportDatabase, onRestored: () -> Unit) {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val archive = remember(context, database) { AutoLaporBackup(context, database) }
    var mode by remember { mutableStateOf<BackupMode?>(null) }
    var uri by remember { mutableStateOf<Uri?>(null) }
    var password by remember { mutableStateOf("") }
    var repeat by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var preview by remember { mutableStateOf<Pair<BackupSummary, CompletableDeferred<Boolean>>?>(null) }

    fun reset() {
        mode = null
        uri = null
        password = ""
        repeat = ""
    }
    fun start(target: Uri, saving: Boolean) {
        val secret = password.toCharArray()
        reset()
        busy = true
        message = null
        scope.launch {
            var changed = false
            try {
                message = withContext(Dispatchers.IO) {
                    val resolver = context.contentResolver
                    if (saving) return@withContext writeAndVerify(resolver, target, archive, secret)
                    val result = (resolver.openInputStream(target) ?: throw IOException()).use { stream ->
                        archive.restore(stream, secret) { summary ->
                            withContext(Dispatchers.Main) {
                                val answer = CompletableDeferred<Boolean>()
                                preview = summary to answer
                                try { answer.await() } finally { preview = null }
                            }
                        }
                    }
                    if (result == null) return@withContext "Pemulihan dibatalkan."
                    changed = result.addedRecords > 0 || result.addedFiles > 0
                    if (changed) {
                        "Dipulihkan: " + result.addedPhotos + " foto dan " + result.addedReports +
                            " laporan baru. Salinan yang sama dilewati.\n" + result.describe()
                    } else "Data cadangan sudah ada. Tidak ada yang ditambahkan."
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                message = backupFailure(failure)
            } finally {
                secret.fill('\u0000')
                busy = false
            }
            if (changed) onRestored()
        }
    }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) {
        if (it == null || password.isEmpty()) {
            reset()
            message = "Tidak ada cadangan baru. Pilih lokasi dan coba lagi."
        } else start(it, saving = true)
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { selected ->
        reset()
        if (selected != null) {
            uri = selected
            mode = BackupMode.OPEN
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Cadangan lokal", style = MaterialTheme.typography.titleMedium)
        Text("File terenkripsi untuk pindah perangkat atau memulihkan pekerjaan.", style = MaterialTheme.typography.bodySmall)
        OutlinedButton(
            onClick = { reset(); mode = BackupMode.SAVE },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("backup-create"),
        ) { Text("Cadangkan data") }
        OutlinedButton(
            onClick = { runCatching { open.launch(arrayOf("*/*")) }.onFailure { message = "Pemilih file tidak tersedia." } },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("backup-open"),
        ) { Text("Pulihkan data") }
        message?.let { Text(it, Modifier.testTag("backup-result"), style = MaterialTheme.typography.bodySmall) }
    }
    mode?.let { current ->
        val saving = current == BackupMode.SAVE
        AlertDialog(
            onDismissRequest = ::reset,
            title = { Text(if (saving) "Buat cadangan" else "Periksa cadangan") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(if (saving) {
                        "Termasuk foto asli beserta EXIF (bisa memuat lokasi), laporan, sesi, profil, preset dan template. " +
                            "Sampah, PDF hasil ekspor, dan kunci penandatanganan tidak disalin."
                    } else "Masukkan kata sandi cadangan (.flbk). Data belum diubah sampai kamu mengonfirmasi.")
                    if (saving) Text("Simpan kata sandi terpisah. Jika hilang, file tidak dapat dipulihkan.")
                    OutlinedTextField(
                        value = password,
                        onValueChange = { if (it.length <= 128) password = it },
                        label = { Text("Kata sandi (min. 8)") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("backup-password"),
                    )
                    if (saving) OutlinedTextField(
                        value = repeat,
                        onValueChange = { if (it.length <= 128) repeat = it },
                        label = { Text("Ulangi kata sandi") },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                        isError = repeat.isNotEmpty() && password != repeat,
                        modifier = Modifier.fillMaxWidth().testTag("backup-confirm-password"),
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = password.length >= 8 && password.isNotBlank() && (!saving || password == repeat),
                    onClick = {
                        if (saving) {
                            mode = null
                            val date = SimpleDateFormat("yyyyMMdd-HHmm", Locale.ROOT).format(Date())
                            runCatching { create.launch("FotoLapor-" + date + ".flbk") }.onFailure {
                                reset()
                                message = "Tidak bisa membuka pemilih lokasi."
                            }
                        } else uri?.let { start(it, saving = false) }
                    },
                    modifier = Modifier.testTag("backup-continue"),
                ) { Text(if (saving) "Pilih lokasi" else "Periksa") }
            },
            dismissButton = { TextButton(onClick = ::reset) { Text("Batal") } },
        )
    }
    val request = preview
    if (request != null) {
        AlertDialog(
            onDismissRequest = { request.second.complete(false) },
            title = { Text("Pulihkan data ini?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(request.first.describe())
                    Text("Hanya data baru yang ditambahkan. ID sama dengan isi berbeda membatalkan pemulihan. " +
                        "Pengaturan Foto Cepat yang sudah ada tetap dipakai.")
                    Text("Foto asli bisa memuat lokasi EXIF. GPS pada laporan baru tetap nonaktif. " +
                        "Tanda tangan lama bisa diperiksa " +
                        "dengan kunci publiknya, bukan dipakai untuk menandatangani foto baru.")
                }
            },
            confirmButton = {
                Button(onClick = { request.second.complete(true) }, modifier = Modifier.testTag("backup-restore-confirm")) {
                    Text("Pulihkan")
                }
            },
            dismissButton = { TextButton(onClick = { request.second.complete(false) }) { Text("Batal") } },
        )
    } else if (busy) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Memproses cadangan") },
            text = { CircularProgressIndicator() },
            confirmButton = {},
        )
    }
}
