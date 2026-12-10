package com.fotolapor.poc

import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import com.fotolapor.poc.docx.DocxImporter
import com.fotolapor.poc.docx.ImportErrorCode
import com.fotolapor.poc.docx.ImportException
import com.fotolapor.poc.docx.UnsupportedWordFeature
import com.fotolapor.poc.docx.TemplateBodyBlock
import com.fotolapor.poc.docx.TemplateDocument
import com.fotolapor.poc.docx.TokenBlock
import com.fotolapor.poc.layout.LayoutPage
import com.fotolapor.poc.layout.LayoutPhoto
import com.fotolapor.poc.layout.LayoutPlan
import com.fotolapor.poc.layout.LayoutPlanner
import com.fotolapor.poc.template.StoredTemplate
import com.fotolapor.poc.template.TemplateDocumentStore
import com.fotolapor.poc.template.TemplateStoreError
import com.fotolapor.poc.template.TemplateStoreException
import com.fotolapor.poc.pdf.Gate2ExportJobStatus
import com.fotolapor.poc.pdf.Gate2ExportJobStore
import com.fotolapor.poc.pdf.Gate2DestinationCopyStatus
import java.io.File
import java.util.concurrent.Executors

/** Gate 2 import-review-save proof; report and camera workflows are not implemented here. */
class MainActivity : ComponentActivity() {
    private val worker = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val templateStore by lazy { TemplateDocumentStore(File(filesDir, "templates")) }
    private var screenState by mutableStateOf(ImportScreenState())
    private var ownedPreviewImages: Map<String, Bitmap> = emptyMap()
    private val docxPicker = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importUri(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    TemplateImportScreen(
                        state = screenState,
                        onPickDocument = {
                            if (!screenState.isImporting && !screenState.isSaving) {
                                docxPicker.launch(arrayOf(DOCX_MIME_TYPE))
                            }
                        },
                        onImportExample = { importExample() },
                        onNameChange = { name -> screenState = screenState.copy(name = name, error = null) },
                        onRequestSave = { requestSave() },
                        onConfirmSave = { saveTemplate() },
                        onCancelSave = { screenState = screenState.copy(confirmSave = false) },
                        onCancelPreview = {
                            replacePreviewImages(emptyMap())
                            screenState = screenState.copy(
                                template = null, plan = null, previewImages = emptyMap(),
                                candidateSaved = false, error = null,
                                message = "Preview dibatalkan; sumber DOCX tidak diubah."
                            )
                        },
                        onDeleteRequest = { entry -> screenState = screenState.copy(deleteCandidate = entry) },
                        onConfirmDelete = { deleteTemplate() },
                        onCancelDelete = { screenState = screenState.copy(deleteCandidate = null) },
                        onCloseLimit = { screenState = screenState.copy(limitDialog = false) }
                    )
                }
            }
        }
        worker.execute {
            try {
                val templates = templateStore.list()
                mainHandler.post { if (!isDestroyed) screenState = screenState.copy(savedTemplates = templates) }
            } catch (_: Exception) {
                mainHandler.post {
                    if (!isDestroyed) screenState = screenState.copy(
                        error = "Daftar template tersimpan tidak dapat dibaca. Data sumber tidak diubah."
                    )
                }
            }
            try {
                val exportStore = Gate2ExportJobStore(File(filesDir, "gate2-p02"))
                exportStore.recoverInterruptedJobs()
                val job = exportStore.latestJob()
                val status = job?.let { storedJob ->
                    val description = when {
                        storedJob.destinationCopyStatus == Gate2DestinationCopyStatus.FAILED ->
                            "PDF lengkap tetap aman; penyalinan ke tujuan gagal " +
                                "(${storedJob.destinationCopyErrorCode ?: "DESTINATION_WRITE_FAILED"})."
                        storedJob.destinationCopyStatus == Gate2DestinationCopyStatus.COPYING ->
                            "PDF lengkap; sedang disalin ke tujuan."
                        storedJob.destinationCopyStatus == Gate2DestinationCopyStatus.COPIED ->
                            "PDF tersimpan pada tujuan (${storedJob.pageCount ?: 0} halaman)."
                        else -> when (storedJob.status) {
                            Gate2ExportJobStatus.QUEUED -> "menunggu"
                            Gate2ExportJobStatus.RENDERING -> "sedang berjalan"
                            Gate2ExportJobStatus.FAILED -> "gagal (${storedJob.errorCode ?: "EXPORT_FAILED"})"
                            Gate2ExportJobStatus.SUCCEEDED -> "selesai (${storedJob.pageCount ?: 0} halaman)"
                        }
                    }
                    "Status ekspor terakhir: $description"
                }
                mainHandler.post {
                    if (!isDestroyed) screenState = screenState.copy(exportJobStatus = status)
                }
            } catch (_: Exception) {
                mainHandler.post {
                    if (!isDestroyed) screenState = screenState.copy(
                        exportJobStatus = "Status ekspor terakhir: tidak dapat dibaca."
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        replacePreviewImages(emptyMap())
        worker.shutdownNow()
        super.onDestroy()
    }
    private fun replacePreviewImages(next: Map<String, Bitmap>) {
        recyclePreviewImages(ownedPreviewImages)
        ownedPreviewImages = next
    }

    private fun recyclePreviewImages(images: Map<String, Bitmap>) {
        images.values.forEach { if (!it.isRecycled) it.recycle() }
    }

    private fun importUri(uri: Uri) {
        if (screenState.isImporting || screenState.isSaving) return
        screenState = screenState.copy(isImporting = true, error = null, message = null, confirmSave = false)
        worker.execute {
            try {
                val suggestedName = queryDisplayName(uri)?.let(::templateNameFromFile) ?: "Template DOCX"
                val input = contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("DOCX stream unavailable")
                val document = input.use { DocxImporter().import(it) }
                val plan = createPreview(document)
                val previewImages = TemplateImageRenderer.decodePreviewImages(plan)
                mainHandler.post {
                    if (!isDestroyed) {
                        replacePreviewImages(previewImages)
                        screenState = screenState.copy(
                            isImporting = false, template = document, plan = plan,
                            previewImages = previewImages, name = suggestedName,
                            candidateSaved = false, error = null,
                            message = "Template tervalidasi. DOCX sumber dibaca saja dan tidak diubah."
                        )
                    } else {
                        recyclePreviewImages(previewImages)
                    }
                }
            } catch (error: Exception) {
                finishImportFailure(error)
            }
        }
    }

    private fun importExample() {
        if (screenState.isImporting || screenState.isSaving) return
        screenState = screenState.copy(isImporting = true, error = null, message = null, confirmSave = false)
        worker.execute {
            try {
                val document = assets.open(SAMPLE_ASSET).use { DocxImporter().import(it) }
                val plan = createPreview(document)
                val previewImages = TemplateImageRenderer.decodePreviewImages(plan)
                mainHandler.post {
                    if (!isDestroyed) {
                        replacePreviewImages(previewImages)
                        screenState = screenState.copy(
                            isImporting = false, template = document, plan = plan,
                            previewImages = previewImages, name = "FotoLapor Contoh",
                            candidateSaved = false, error = null,
                            message = "Contoh BMAD tervalidasi. Preview memakai 20 metadata foto dummy."
                        )
                    } else {
                        recyclePreviewImages(previewImages)
                    }
                }
            } catch (error: Exception) {
                finishImportFailure(error)
            }
        }
    }

    private fun finishImportFailure(error: Exception) {
        val message = when (error) {
            is ImportException -> importErrorMessage(error)
            else -> "DOCX tidak dapat dibaca atau dipratinjau. Periksa file lalu coba lagi."
        }
        mainHandler.post {
            if (!isDestroyed) screenState = screenState.copy(isImporting = false, error = message)
        }
    }

    private fun requestSave() {
        if (screenState.template == null || screenState.candidateSaved ||
            screenState.isImporting || screenState.isSaving) return
        if (screenState.savedTemplates.size >= MAX_CUSTOM_TEMPLATES) {
            screenState = screenState.copy(limitDialog = true)
        } else {
            screenState = screenState.copy(confirmSave = true, error = null)
        }
    }

    private fun saveTemplate() {
        val document = screenState.template ?: return
        val name = screenState.name
        if (screenState.isSaving || screenState.isImporting) return
        screenState = screenState.copy(confirmSave = false, isSaving = true, error = null, message = null)
        worker.execute {
            try {
                val saved = templateStore.save(name, document, sourceKind = "DOCX")
                val entries = templateStore.list()
                mainHandler.post {
                    if (!isDestroyed) screenState = screenState.copy(
                        isSaving = false, savedTemplates = entries, candidateSaved = true,
                        message = "Template tersimpan secara lokal (schema v${saved.schemaVersion})."
                    )
                }
            } catch (error: TemplateStoreException) {
                mainHandler.post {
                    if (!isDestroyed) screenState = screenState.copy(
                        isSaving = false,
                        limitDialog = error.code == TemplateStoreError.TEMPLATE_LIMIT_REACHED,
                        error = if (error.code == TemplateStoreError.TEMPLATE_LIMIT_REACHED) null
                            else "Template tidak tersimpan. Periksa nama dan ruang penyimpanan lalu coba lagi."
                    )
                }
            } catch (_: Exception) {
                mainHandler.post {
                    if (!isDestroyed) screenState = screenState.copy(
                        isSaving = false,
                        error = "Template tidak tersimpan. Periksa ruang penyimpanan lalu coba lagi."
                    )
                }
            }
        }
    }

    private fun deleteTemplate() {
        val entry = screenState.deleteCandidate ?: return
        if (screenState.isImporting || screenState.isSaving) return
        screenState = screenState.copy(deleteCandidate = null, isSaving = true, error = null)
        worker.execute {
            try {
                templateStore.delete(entry.id)
                val entries = templateStore.list()
                mainHandler.post {
                    if (!isDestroyed) screenState = screenState.copy(
                        isSaving = false, savedTemplates = entries,
                        message = "Template “${entry.name}” dihapus dari FotoLapor. DOCX sumber tidak disentuh."
                    )
                }
            } catch (_: Exception) {
                mainHandler.post {
                    if (!isDestroyed) screenState = screenState.copy(
                        isSaving = false, error = "Template tidak dapat dihapus. Coba lagi."
                    )
                }
            }
        }
    }

    private fun queryDisplayName(uri: Uri): String? = try {
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (column >= 0 && cursor.moveToFirst()) cursor.getString(column) else null
        }
    } catch (_: Exception) {
        null
    }

    private fun templateNameFromFile(displayName: String): String {
        val base = displayName.substringAfterLast('/').substringBeforeLast('.', displayName)
            .filterNot(Char::isISOControl).trim().take(80)
        return base.ifBlank { "Template DOCX" }
    }

    private fun createPreview(document: TemplateDocument): LayoutPlan =
        LayoutPlanner.create(document, previewPhotos(), PREVIEW_VALUES)

    private fun previewPhotos(): List<LayoutPhoto> = (0 until PREVIEW_PHOTO_COUNT).map { index ->
        val id = "P%02d".format(index + 1)
        val category = when ((index / 5) % 4) {
            0 -> "BEFORE"
            1 -> "LIST"
            2 -> "GRID"
            else -> "AFTER"
        }
        val (width, height) = when (index % 6) {
            0 -> 240 to 400
            1 -> 400 to 240
            2 -> 320 to 480
            3 -> 480 to 320
            4 -> 360 to 640
            else -> 640 to 360
        }
        LayoutPhoto(id, category, width, height, "$id · $category")
    }


    private fun importErrorMessage(error: ImportException): String = when (error.code) {
        ImportErrorCode.NOT_DOCX -> "File bukan DOCX yang dikenali. Pilih dokumen .docx lalu coba lagi."
        ImportErrorCode.PACKAGE_CORRUPT -> "Struktur DOCX rusak atau tidak lengkap. Sumber file tidak diubah."
        ImportErrorCode.PACKAGE_LIMIT_EXCEEDED -> "DOCX melewati batas ukuran atau kompleksitas keamanan FotoLapor."
        ImportErrorCode.UNSAFE_RELATIONSHIP -> "DOCX merujuk konten eksternal atau jalur tidak aman; impor ditolak."
        ImportErrorCode.XML_NOT_SUPPORTED -> "XML DOCX rusak atau memakai deklarasi yang tidak didukung."
        ImportErrorCode.UNKNOWN_PLACEHOLDER -> {
            val tokens = error.unknownTokens.joinToString(", ")
            if (tokens.isBlank()) "Placeholder tidak dikenal. Periksa dokumen Word sebelum mengimpor ulang."
            else "Placeholder tidak dikenal: $tokens. Perbaiki dokumen Word sebelum menyimpan."
        }
        ImportErrorCode.UNSUPPORTED_ELEMENT -> when (error.unsupportedFeature) {
            UnsupportedWordFeature.TEXT_BOX ->
                "Fitur kotak teks belum didukung. Hapus elemen ini di Word atau ganti dengan teks biasa, lalu impor ulang."
            UnsupportedWordFeature.FLOATING_IMAGE ->
                "Fitur gambar mengambang belum didukung. Ubah menjadi gambar sebaris di Word, lalu impor ulang."
            UnsupportedWordFeature.NESTED_TABLE ->
                "Fitur tabel bertingkat belum didukung. Pindahkan isi ke tabel biasa di Word, lalu impor ulang."
            UnsupportedWordFeature.MULTIPLE_SECTIONS ->
                "Dokumen dengan beberapa bagian belum didukung. Gunakan satu bagian halaman di Word, lalu impor ulang."
            null ->
                "DOCX memakai elemen Word di luar profil kompatibel FotoLapor. Gunakan tabel dan placeholder yang didukung."
        }
    }

    internal data class ImportScreenState(
        val isImporting: Boolean = false,
        val isSaving: Boolean = false,
        val template: TemplateDocument? = null,
        val plan: LayoutPlan? = null,
        val previewImages: Map<String, Bitmap> = emptyMap(),
        val name: String = "Template DOCX",
        val savedTemplates: List<StoredTemplate> = emptyList(),
        val candidateSaved: Boolean = false,
        val confirmSave: Boolean = false,
        val limitDialog: Boolean = false,
        val deleteCandidate: StoredTemplate? = null,
        val error: String? = null,
        val message: String? = null,
        val exportJobStatus: String? = null
    )

    private companion object {
        const val DOCX_MIME_TYPE = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        const val SAMPLE_ASSET = "FotoLapor-Contoh-Template.docx"
        const val MAX_CUSTOM_TEMPLATES = 3
        const val PREVIEW_PHOTO_COUNT = 20
        val PREVIEW_VALUES = mapOf(
            "PETUGAS" to "Petugas Contoh",
            "TANGGAL" to "2026-11-06",
            "LOKASI" to "Lokasi Dummy",
            "JUDUL" to "Dokumentasi Pekerjaan",
            "CATATAN" to "Catatan contoh tanpa data pelanggan"
        )
    }
}

@Composable
private fun TemplateImportScreen(
    state: MainActivity.ImportScreenState,
    onPickDocument: () -> Unit,
    onImportExample: () -> Unit,
    onNameChange: (String) -> Unit,
    onRequestSave: () -> Unit,
    onConfirmSave: () -> Unit,
    onCancelSave: () -> Unit,
    onCancelPreview: () -> Unit,
    onDeleteRequest: (StoredTemplate) -> Unit,
    onConfirmDelete: () -> Unit,
    onCancelDelete: () -> Unit,
    onCloseLimit: () -> Unit
) {
    val scrollState = rememberScrollState()
    val coroutineScope = rememberCoroutineScope()

    MaterialTheme {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(scrollState).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("FotoLapor", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
            Text("Gate 2 · DOCX import POC", style = MaterialTheme.typography.titleMedium)
            Text("Impor template Word, periksa layout, lalu simpan secara lokal setelah konfirmasi.")
            Button(onClick = onPickDocument, enabled = !state.isImporting && !state.isSaving) {
                Text("Pilih file DOCX")
            }
            OutlinedButton(onClick = onImportExample, enabled = !state.isImporting && !state.isSaving) {
                Text("Gunakan contoh DOCX BMAD")
            }
            Text("Kustom tersimpan: ${state.savedTemplates.size}/3")

            if (state.isImporting || state.isSaving) {
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text(if (state.isImporting) "Membaca dan memvalidasi DOCX di latar belakang…" else "Menyimpan template…")
            }
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            state.message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            state.exportJobStatus?.let {
                Text(it, modifier = Modifier.testTag("export-job-status"))
            }

            val document = state.template
            val plan = state.plan
            if (document != null && plan != null) {
                Text("Template tervalidasi · schema v${document.schemaVersion}", fontWeight = FontWeight.SemiBold)
                val tokens = requestableTokensForUi(document)
                Text(if (tokens.isEmpty()) "Placeholder FotoLapor tidak ditemukan."
                else "Placeholder dikenali: ${tokens.joinToString(" · ")}")
                Text("Preview memakai 20 metadata foto dummy dengan kategori tetap; foto laporan belum dipilih.")
                OutlinedTextField(
                    value = state.name,
                    onValueChange = onNameChange,
                    modifier = Modifier.fillMaxWidth().testTag("template-name"),
                    label = { Text("Nama template") },
                    singleLine = true,
                    enabled = !state.isSaving && !state.candidateSaved
                )
                Button(
                    onClick = onRequestSave,
                    enabled = !state.isSaving && !state.isImporting && !state.candidateSaved &&
                        state.name.isNotBlank() && state.name == state.name.trim() && state.name.length <= 80
                ) {
                    Text(if (state.candidateSaved) "Template tersimpan" else "Simpan template")
                }
                OutlinedButton(onClick = onCancelPreview, enabled = !state.isSaving && !state.isImporting) {
                    Text("Batalkan pratinjau")
                }
                Text("Preview tata letak · ${plan.pages.size} halaman", style = MaterialTheme.typography.titleMedium)
                Text("Layout dan pagination memakai rencana PDF yang sama; gambar template dirender, foto dummy tetap berupa slot.")
                plan.pages.forEachIndexed { index, page ->
                    Text("Halaman ${index + 1}", fontWeight = FontWeight.Medium)
                    LayoutPagePreview(page, state.previewImages, index)
                }
            }

            Text("Template tersimpan", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (state.savedTemplates.isEmpty()) {
                Text("Belum ada template kustom tersimpan.")
            } else {
                state.savedTemplates.forEach { entry ->
                    Card(modifier = Modifier.fillMaxWidth().testTag("saved-template-name-${entry.name}")) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.name, fontWeight = FontWeight.Medium)
                                Text("Schema v${entry.schemaVersion}")
                            }
                            Spacer(Modifier.width(8.dp))
                            TextButton(
                                onClick = { onDeleteRequest(entry) },
                                modifier = Modifier.testTag("delete-template-name-${entry.name}"),
                                enabled = !state.isSaving && !state.isImporting
                            ) { Text("Hapus") }
                        }
                    }
                }
            }
        }
    }

    if (state.confirmSave) {
        AlertDialog(
            onDismissRequest = onCancelSave,
            title = { Text("Simpan template?") },
            text = {
                Text("“${state.name}” akan disimpan lokal sebagai schema v${state.template?.schemaVersion ?: 1}. File DOCX sumber tetap tidak diubah.")
            },
            confirmButton = {
                Button(onClick = onConfirmSave, modifier = Modifier.testTag("confirm-save")) { Text("Simpan") }
            },
            dismissButton = { TextButton(onClick = onCancelSave) { Text("Batal") } }
        )
    }

    if (state.limitDialog) {
        AlertDialog(
            onDismissRequest = onCloseLimit,
            title = { Text("Batas template tercapai") },
            text = { Text("Tiga template kustom sudah tersimpan. Hapus template yang dipilih dari daftar atau batalkan; tidak ada template yang dihapus otomatis.") },
            confirmButton = {
                Button(
                    onClick = {
                        onCloseLimit()
                        coroutineScope.launch { scrollState.animateScrollTo(scrollState.maxValue) }
                    }
                ) { Text("Kelola template") }
            },
            dismissButton = { TextButton(onClick = onCloseLimit) { Text("Batal") } }
        )
    }

    state.deleteCandidate?.let { entry ->
        AlertDialog(
            onDismissRequest = onCancelDelete,
            title = { Text("Hapus template?") },
            text = { Text("“${entry.name}” akan dihapus dari penyimpanan FotoLapor. DOCX sumber tidak disentuh.") },
            confirmButton = { Button(onClick = onConfirmDelete, modifier = Modifier.testTag("confirm-delete")) { Text("Hapus") } },
            dismissButton = { TextButton(onClick = onCancelDelete) { Text("Batal") } }
        )
    }
}

@Composable
private fun LayoutPagePreview(page: LayoutPage, previewImages: Map<String, Bitmap>, pageIndex: Int) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val pageHeight = maxWidth * (page.heightPoints / page.widthPoints)
        Canvas(
            modifier = Modifier.fillMaxWidth().height(pageHeight)
                .background(Color.White)
                .border(1.dp, MaterialTheme.colorScheme.outline)
                .testTag("layout-page-preview-$pageIndex")
        ) {
            drawIntoCanvas { composeCanvas ->
                TemplatePagePreviewRenderer.draw(
                    canvas = composeCanvas.nativeCanvas,
                    page = page,
                    scaleX = size.width / page.widthPoints,
                    scaleY = size.height / page.heightPoints,
                    previewImages = previewImages
                )
            }
        }
    }
}

private fun requestableTokensForUi(document: TemplateDocument): List<String> {
    val tokens = buildList {
        addAll(document.blocks)
        addAll(document.headerBlocks)
        document.bodyBlocks.forEach { block ->
            when (block) {
                is TemplateBodyBlock.Paragraph -> addAll(block.blocks)
                is TemplateBodyBlock.Table -> block.rows.flatten().forEach { cell ->
                    cell.paragraphs.forEach(::addAll)
                }
                is TemplateBodyBlock.Canvas -> Unit
                is TemplateBodyBlock.HeroGallery -> Unit
            }
        }
    }
    return tokens.mapNotNull { token ->
        when (token) {
            is TokenBlock.Text -> null
            is TokenBlock.Scalar -> "{{${token.name}}}"
            is TokenBlock.ReportField -> "{{FIELD:${token.fieldId}}}"
            TokenBlock.PhotoList -> "{{FOTO_LIST}}"
            is TokenBlock.PhotoGrid -> "{{FOTO_GRID:${token.columns}}}"
            is TokenBlock.PhotoCategory -> if (token.category == "BEFORE") "{{FOTO_SEBELUM}}" else "{{FOTO_SESUDAH}}"
            is TokenBlock.PhotoPair -> "{{FOTO_SEBELUM}} {{FOTO_SESUDAH}}"
            is TokenBlock.PhotoTimeline -> "{{FOTO_TIMELINE}}"
            is TokenBlock.InlineImage -> null
        }
    }.distinct()
}
