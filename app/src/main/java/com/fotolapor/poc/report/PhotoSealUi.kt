package com.fotolapor.poc.report

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.PhotoRepository
import androidx.compose.ui.platform.testTag
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.MaterialTheme
import com.fotolapor.poc.report.data.PhotoEvidenceEntity
import com.fotolapor.poc.watermark.PhotoSeal
import java.io.File
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.spec.ECGenParameterSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private object SealKey {
    fun signingKey() = com.fotolapor.poc.watermark.PhotoSealKey.signingKey()

    fun localFingerprint(): String? = com.fotolapor.poc.watermark.PhotoSealKey.localFingerprint()
}

@Composable
internal fun ExportPhotoSealButton(photo: PhotoEntity, repository: PhotoRepository) {
    if (photo.sourceKind == "ANNOTATION") return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var open by remember(photo.id) { mutableStateOf(false) }
    var busy by remember(photo.id) { mutableStateOf(false) }
    var fingerprint by remember(photo.id) { mutableStateOf<String?>(null) }
    var message by remember(photo.id) { mutableStateOf<String?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) scope.launch {
            busy = true
            message = null
            try {
                withContext(Dispatchers.IO) {
                    val jpeg = File.createTempFile("seal-photo-", ".jpg", context.cacheDir)
                    try {
                        repository.sealSharingPhoto(photo, jpeg) { file ->
                            val signer = SealKey.signingKey()
                            check(PhotoSeal.fingerprint(signer.public) == fingerprint)
                            file.inputStream().use { input ->
                                checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).use { output ->
                                    PhotoSeal.write(input, output, signer)
                                }
                            }
                        }
                    } finally { jpeg.delete() }
                }
                message = "Paket ZIP tersimpan. Bagikan ZIP utuh, bukan hasil screenshot atau JPEG saja."
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { message = "Paket gagal disimpan. Jangan bagikan file yang tidak lengkap." }
            finally { busy = false }
        }
    }
    OutlinedButton(onClick = {
        open = true
        if (fingerprint == null && !busy) scope.launch {
            busy = true
            message = null
            try {
                fingerprint = withContext(Dispatchers.IO) { PhotoSeal.fingerprint(SealKey.signingKey().public) }
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { message = "Kunci segel tidak tersedia pada perangkat ini." }
            finally { busy = false }
        }
    }, modifier = Modifier.heightIn(min = 48.dp)) { Text("Segel foto", color = Color.White) }
    if (open) AlertDialog(
        onDismissRequest = { if (!busy) open = false },
        title = { Text("Segel digital foto") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Tandatangani salinan foto yang dibagikan. Foto asli tidak berubah. Segel tidak membuktikan waktu, lokasi, atau kejadian.")
                fingerprint?.let {
                    Text("Sidik jari kunci perangkat. Kirim kode ini lewat jalur terpisah yang dipercaya penerima.")
                    SelectionContainer { Text(it.chunked(16).joinToString("\n")) }
                }
                message?.let { Text(it) }
                if (busy) Text("Memproses segel…")
            }
        },
        confirmButton = {
            TextButton(enabled = !busy && fingerprint != null, onClick = {
                save.launch("FotoLapor-${photo.id.take(8)}-tersegel.zip")
            }) { Text("Simpan paket ZIP") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = { open = false }) { Text("Tutup") } },
    )
}

private data class InspectedSeal(val result: PhotoSeal.Result, val preview: Bitmap?)
private fun inspectSeal(context: Context, uri: Uri, trusted: Set<String>): InspectedSeal {
    val file = File.createTempFile("seal-check-", ".jpg", context.cacheDir)
    try {
        val result = checkNotNull(context.contentResolver.openInputStream(uri)).use { input ->
            file.outputStream().use { PhotoSeal.verify(input, trusted, it) }
        }
        val preview = if (result.status != PhotoSeal.Status.VERIFIED) null else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            require(bounds.outMimeType == "image/jpeg" && bounds.outWidth in 1..8192 && bounds.outHeight in 1..8192)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 640) sample *= 2
            checkNotNull(BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = sample }))
        }
        return InspectedSeal(result, preview)
    } finally { file.delete() }
}

@Composable
internal fun VerifyPhotoSealButton() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val trust = remember(context) { context.getSharedPreferences("photo-seal-trust", Context.MODE_PRIVATE) }
    var open by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var expected by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<InspectedSeal?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    fun verify(uri: Uri) {
        scope.launch {
            busy = true
            result = null
            message = null
            try {
                val candidate = expected.filterNot(Char::isWhitespace).lowercase()
                val checked = withContext(Dispatchers.IO) {
                    val stored = trust.getStringSet("fingerprints", emptySet()).orEmpty().toSet()
                    val known = stored + listOfNotNull(SealKey.localFingerprint(), candidate.takeIf { it.matches(Regex("[0-9a-f]{64}")) })
                    val checked = inspectSeal(context, uri, known)
                    if (checked.result.status == PhotoSeal.Status.VERIFIED && checked.result.fingerprint == candidate) {
                        check(trust.edit().putStringSet("fingerprints", stored + candidate).commit())
                    }
                    checked
                }
                result = checked
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { message = "Paket tidak dapat dibaca sebagai foto tersegel." }
            finally { busy = false }
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(::verify) }
    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Periksa segel foto") }
    if (open) AlertDialog(
        onDismissRequest = { if (!busy) open = false },
        title = { Text("Periksa segel foto") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Pilih ZIP FotoLapor. Untuk pengirim baru, masukkan sidik jari yang diterima lewat jalur terpisah. Jangan percaya kode yang hanya berasal dari ZIP itu sendiri.")
                OutlinedTextField(value = expected, onValueChange = { expected = it.take(96) }, enabled = !busy,
                    label = { Text("Sidik jari kunci (opsional)") }, modifier = Modifier.fillMaxWidth())
                val status = result?.result?.status
                when (status) {
                    PhotoSeal.Status.VERIFIED -> Text("Terverifikasi: foto ini tidak berubah sejak ditandatangani oleh kunci yang dipercaya.")
                    PhotoSeal.Status.UNKNOWN_KEY -> Text("Belum terverifikasi: tanda tangan cocok, tetapi kunci pengirim belum dipercaya.")
                    PhotoSeal.Status.INVALID -> Text("Segel tidak valid. Foto, tanda tangan, atau paket rusak atau berubah.")
                    null -> Unit
                }
                result?.preview?.let { Image(it.asImageBitmap(), "Foto yang diverifikasi", Modifier.fillMaxWidth().heightIn(max = 220.dp)) }
                message?.let { Text(it) }
                if (busy) Text("Memeriksa…")
            }
        },
        confirmButton = { TextButton(enabled = !busy, onClick = { pick.launch(arrayOf("application/zip", "application/octet-stream")) }) { Text("Pilih paket ZIP") } },
        dismissButton = { TextButton(enabled = !busy, onClick = { open = false }) { Text("Tutup") } },
    )
}

/**
 * Capture-evidence status for the photo viewer (OpenSpec C03 R13/R15).
 * Wording stays honest: sealed means intact since capture on this device,
 * never "verified by a trusted authority".
 */
@Composable
internal fun EvidenceStatusLine(photo: PhotoEntity, repository: PhotoRepository) {
    if (photo.sourceKind == "ANNOTATION") {
        Text("Salinan beranotasi · Bukan bukti tangkapan asli.", color = Color.White,
            style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("photo-evidence-status"))
        return
    }
    var evidence by remember(photo) { mutableStateOf<PhotoEvidenceEntity?>(null) }
    var loaded by remember(photo) { mutableStateOf(false) }
    var retrying by remember(photo) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(photo) {
        var attempts = 0
        do {
            evidence = try {
                repository.evidenceForPhoto(photo.id, photo.reportId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                null
            }
            loaded = true
            if (evidence?.state != "PENDING") break
            kotlinx.coroutines.delay(300)
        } while (++attempts < 20)
    }
    val current = evidence
    when {
        !loaded -> Text("Memuat status segel…", color = Color.White, style = MaterialTheme.typography.bodySmall)
        current == null -> Text(
            "Foto lama atau impor tanpa segel tangkapan. Integritasnya tidak disegel sejak diambil.",
            color = Color(0xFFB8C0CC),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.testTag("photo-evidence-status"),
        )
        current.state == "GPS_HIDDEN" -> Text(
            "Koordinat disembunyikan. Segel asli tetap tersimpan, tetapi tidak berlaku untuk salinan ini.",
            color = Color(0xFFB8C0CC),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.testTag("photo-evidence-status"),
        )
        current.state == "BROKEN" || current.state == "GPS_REVOKED" -> Text(
            if (current.state == "BROKEN") "Segel tidak utuh. Periksa foto asli dan salinan tersegel."
            else "Izin GPS dicabut. Salinan tanpa koordinat ini bukan bukti tersegel.",
            color = Color(0xFFFFB4AB),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.testTag("photo-evidence-status"),
        )
        current.state == "SEALED" -> {
            // evidenceForPhoto already rechecked the signature and both file digests.
            // The short code refers to the original file, not to the signer's key.
            val code = remember(current) {
                if (current.origin != "CAMERA") null else try {
                    val frozen = com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigJson
                        .decode(current.watermarkConfigJson)
                    if (frozen.enabled) frozen.style.recordedCodeFor(current.sourceSha256) else null
                } catch (_: IllegalArgumentException) { null }
            }
            if (code != null) {
                Text("Kode foto $code", color = Color.White, style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.testTag("photo-evidence-code"))
            }
            Text(
                "Tersegel ${if (current.origin == "CAMERA") "saat diambil" else "saat diimpor"} · " +
                    "berkas cocok dengan segel.\nKunci penyegel: ${current.signerFingerprint?.take(12) ?: "?"}…",
                color = Color(0xFFB8C0CC),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("photo-evidence-status"),
            )
        }
        else -> {
            Text(
                "Segel bukti belum selesai (${current.state}). Foto asli tetap aman; segel bisa dicoba lagi.",
                color = Color(0xFFFFB4AB),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("photo-evidence-status"),
            )
            TextButton(
                enabled = !retrying,
                onClick = {
                    retrying = true
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) { repository.retryEvidenceSeal(photo.id) }
                            evidence = withContext(Dispatchers.IO) {
                                runCatching { repository.evidenceForPhoto(photo.id, photo.reportId) }.getOrNull()
                            }
                        } finally {
                            retrying = false
                        }
                    }
                },
                modifier = Modifier.heightIn(min = 48.dp).testTag("photo-evidence-retry"),
            ) { Text(if (retrying) "Menyegel ulang…" else "Coba segel lagi", color = Color.White) }
        }
    }
}
