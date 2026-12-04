package com.fotolapor.poc.report

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.TemplatePagePreviewRenderer
import com.fotolapor.poc.docx.TemplateBodyBlock
import com.fotolapor.poc.docx.TemplateCell
import com.fotolapor.poc.docx.TemplateDocument
import com.fotolapor.poc.docx.TemplatePageMargins
import com.fotolapor.poc.docx.TokenBlock
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.layout.LayoutPhoto
import com.fotolapor.poc.layout.LayoutPlan
import com.fotolapor.poc.layout.LayoutPlanner
import com.fotolapor.poc.pdf.PdfExportEngine
import com.fotolapor.poc.watermark.PhotoWatermarkConfig
import com.fotolapor.poc.watermark.PhotoWatermarkMetadata
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

internal data class G04ScenarioArtifact(
    val pdfFile: File,
    val pageCount: Int,
    val photoIds: Set<String>,
    val drawnPhotoCount: Int,
    val renderedPageFiles: List<File>,
    val footerPixelChecks: List<Boolean>,
)

internal data class G04DesignArtifact(
    val designId: String,
    val compact: G04ScenarioArtifact,
    val multipage: G04ScenarioArtifact,
)

internal object G04SampleArtifactGenerator {
    private const val SAMPLE_PHOTO_COUNT = 20

    fun generate(context: Context, outputDirectory: File): List<G04DesignArtifact> {
        val fixturesDirectory = File(outputDirectory, "fixtures").apply { mkdirs() }
        val pdfDirectory = File(outputDirectory, "pdf").apply { mkdirs() }
        val pagesDirectory = File(outputDirectory, "pages").apply { mkdirs() }
        G04SyntheticPhotoFixtures.writeAll(fixturesDirectory)
        val results = G04SampleCatalog.designs.map { design ->
            val compactPhotoCount = if (design.id == "construction-progress") 4 else 2
            val compact = exportScenario(
                context, design, compactPhotoCount, "compact", pdfDirectory, pagesDirectory,
            )
            val multipage = exportScenario(
                context, design, SAMPLE_PHOTO_COUNT, "20-photo", pdfDirectory, pagesDirectory,
            )
            G04DesignArtifact(design.id, compact, multipage)
        }
        Log.i("FotoLapor-G04", "SYNTHETIC_OUTPUT=${outputDirectory.absolutePath}")
        return results
    }

    private fun exportScenario(
        context: Context,
        design: G04SampleDesign,
        photoCount: Int,
        variant: String,
        pdfDirectory: File,
        pagesDirectory: File,
    ): G04ScenarioArtifact {
        val photos = G04SampleCatalog.photos(design, photoCount)
        val document = G04SampleCatalog.document(
            design = design,
            title = design.title,
            compact = photoCount <= 4,
            editorBlocks = null,
        )
        val plan = LayoutPlanner.create(document, photos)
        val plannedPhotoIds = plan.pages.flatMap { page ->
            page.elements.filterIsInstance<LayoutElement.Photo>().map { it.photo.id }
        }
        check(plannedPhotoIds.size == photoCount) {
            "${design.id}: expected $photoCount placed photos, found ${plannedPhotoIds.size}"
        }
        check(plannedPhotoIds.toSet().size == photoCount) {
            "${design.id}: sample layout repeated a photo ID"
        }

        val drawnIds = linkedSetOf<String>()
        val pdfFile = File(pdfDirectory, "${design.id}-$variant.pdf")
        val result = PdfExportEngine.export(context, plan, pdfFile) { photo ->
            check(drawnIds.add(photo.id)) { "${design.id}: PDF drew ${photo.id} more than once" }
            G04SyntheticPhotoFixtures.create(photo.id.substringAfterLast('-').toInt())
        }
        check(drawnIds.size == photoCount) {
            "${design.id}: PDF drew ${drawnIds.size} of $photoCount unique photos"
        }
        val pageFiles = renderPdfPages(
            pdfFile = pdfFile,
            plan = plan,
            outputDirectory = pagesDirectory,
            namePrefix = "${design.id}-$variant",
        )
        return G04ScenarioArtifact(
            pdfFile = pdfFile,
            pageCount = result.pageCount,
            photoIds = drawnIds,
            drawnPhotoCount = drawnIds.size,
            renderedPageFiles = pageFiles,
            footerPixelChecks = pageFiles.mapIndexed { pageIndex, file ->
                val page = plan.pages[pageIndex]
                footerHasInk(BitmapFactory.decode(file), page.footer.left, page.footer.top,
                    page.footer.right, page.footer.bottom)
            },
        )
    }

    private fun renderPdfPages(
        pdfFile: File,
        plan: LayoutPlan,
        outputDirectory: File,
        namePrefix: String,
    ): List<File> = ParcelFileDescriptor.open(
        pdfFile,
        ParcelFileDescriptor.MODE_READ_ONLY,
    ).use { descriptor ->
        PdfRenderer(descriptor).use { renderer ->
            check(renderer.pageCount == plan.pages.size) {
                "$namePrefix: exported ${renderer.pageCount} pages, planned ${plan.pages.size}"
            }
            (0 until renderer.pageCount).map { index ->
                val rendered = renderer.openPage(index)
                val bitmap = Bitmap.createBitmap(rendered.width, rendered.height, Bitmap.Config.ARGB_8888)
                try {
                    rendered.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    val imageFile = File(outputDirectory, "$namePrefix-page-${index + 1}.png")
                    FileOutputStream(imageFile).use { stream ->
                        check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream))
                    }
                    imageFile
                } finally {
                    rendered.close()
                    bitmap.recycle()
                }
            }
        }
    }

    private fun footerHasInk(
        bitmap: Bitmap,
        leftPoints: Float,
        topPoints: Float,
        rightPoints: Float,
        bottomPoints: Float,
    ): Boolean {
        val left = leftPoints.toInt().coerceIn(0, bitmap.width - 1)
        val top = topPoints.toInt().coerceIn(0, bitmap.height - 1)
        val right = rightPoints.toInt().coerceIn(left + 1, bitmap.width)
        val bottom = bottomPoints.toInt().coerceIn(top + 1, bitmap.height)
        val pixels = IntArray((right - left) * (bottom - top))
        bitmap.getPixels(pixels, 0, right - left, left, top, right - left, bottom - top)
        val foundInk = pixels.any { pixel ->
            val alpha = pixel ushr 24 and 0xff
            val red = pixel ushr 16 and 0xff
            val green = pixel ushr 8 and 0xff
            val blue = pixel and 0xff
            alpha > 0xe0 && red < 0x90 && green < 0x90 && blue < 0x90
        }
        bitmap.recycle()
        return foundInk
    }

    private object BitmapFactory {
        fun decode(file: File): Bitmap = android.graphics.BitmapFactory.decodeFile(file.absolutePath)
            ?: error("Could not decode rendered page ${file.name}")
    }
}

internal data class G04SampleDesign(
    val id: String,
    val title: String,
)

internal object G04SampleCatalog {
    val designs = listOf(
        G04SampleDesign("sales", "Kunjungan Sales"),
        G04SampleDesign("ac-service", "Servis AC"),
        G04SampleDesign("inspection", "Inspeksi Lokasi"),
        G04SampleDesign("construction-progress", "Progres Proyek"),
    )

    fun salesMultiPage(): G04SampleEditorState = G04SampleEditorState(
        title = "Kunjungan Sales · DATA CONTOH",
        photos = photos(designs.first(), 20),
    )

    fun compactPlan(design: G04SampleDesign): LayoutPlan {
        val photoCount = if (design.id == "construction-progress") 4 else 2
        val document = document(
            design = design,
            title = design.title,
            compact = true,
            editorBlocks = null,
        )
        return LayoutPlanner.create(document, photos(design, photoCount))
    }

    fun photos(design: G04SampleDesign, count: Int): List<LayoutPhoto> = (1..count).map { number ->
        val portrait = number % 2 == 1
        val category = when (design.id) {
            "ac-service" -> when {
                count <= 3 && number == 1 -> "BEFORE"
                count <= 3 && number == count -> "AFTER"
                number <= 5 -> "BEFORE"
                number <= 15 -> "PROCESS"
                else -> "AFTER"
            }
            else -> "GRID"
        }
        LayoutPhoto(
            id = "${design.id}-photo-${number.toString().padStart(2, '0')}",
            category = category,
            widthPixels = if (portrait) 480 else 720,
            heightPixels = if (portrait) 720 else 480,
            caption = if (number == 2) {
                "DATA CONTOH — pemeriksaan detail pada sisi timur, kondisi terlihat jelas setelah pekerjaan lapangan selesai"
            } else {
                "DATA CONTOH · Foto %02d".format(Locale.ROOT, number)
            },
            watermarkMetadata = PhotoWatermarkMetadata(
                date = "2026-10-28",
                time = "09:%02d".format(Locale.ROOT, number % 60),
                location = "Lokasi contoh",
                staff = "Petugas contoh",
                job = design.title,
                note = "DATA CONTOH",
            ),
        )
    }

    fun document(
        design: G04SampleDesign,
        title: String,
        compact: Boolean,
        editorBlocks: List<G04PrototypeBlock>?,
    ): TemplateDocument {
        val body = when {
            design.id == "sales" && compact -> salesCompactBody(title)
            design.id == "sales" -> salesBody(title, editorBlocks)
            design.id == "ac-service" && compact -> acServiceCompactBody()
            design.id == "ac-service" -> acServiceBody()
            design.id == "inspection" && compact -> inspectionCompactBody()
            design.id == "inspection" -> inspectionBody()
            design.id == "construction-progress" && compact -> constructionCompactBody()
            design.id == "construction-progress" -> constructionBody()
            else -> error("Unknown G04 sample ${design.id}")
        }
        val flatTokens = body.flatMap { block ->
            when (block) {
                is TemplateBodyBlock.Paragraph -> block.blocks
                is TemplateBodyBlock.Table -> block.rows.flatMap { row ->
                    row.flatMap { cell -> cell.paragraphs.flatten() }
                }
                is TemplateBodyBlock.Canvas -> emptyList()
                is TemplateBodyBlock.HeroGallery -> emptyList()
            }
        }
        return TemplateDocument(
            blocks = flatTokens,
            scalarTokens = emptySet(),
            unknownTokens = emptyList(),
            bodyText = emptyList(),
            headerText = emptyList(),
            headerBlocks = listOf(
                TokenBlock.Text("DATA CONTOH"),
                TokenBlock.Text("Laporan: $title"),
                TokenBlock.Text("Petugas: Rina Contoh · Tanggal: 2026-10-28"),
                TokenBlock.Text("Lokasi: Site Contoh, Jakarta"),
            ),
            pageMargins = TemplatePageMargins(),
            bodyBlocks = body,
            pageWidthPoints = 595f,
            pageHeightPoints = 842f,
            photoWatermarkDefaults = PhotoWatermarkConfig(
                enabled = true,
                includeDate = true,
                includeTime = true,
                includeLocation = true,
                includeStaff = true,
                includeJob = true,
                includeNote = true,
            ),
        )
    }

    private fun salesBody(title: String, editorBlocks: List<G04PrototypeBlock>?): List<TemplateBodyBlock> {
        val samples = listOf(
            text("Ringkasan kunjungan"),
            table(listOf(
                listOf("Pelanggan", "Toko Cempaka"),
                listOf("Tujuan", "Review stok dan penataan"),
                listOf("Hasil", "Produk utama tersedia"),
            )),
        )
        val editable = editorBlocks?.map { block ->
            when (block.id) {
                "sales-title" -> text(title)
                "sales-follow-up" -> text(block.value)
                "sales-photos" -> paragraph(TokenBlock.PhotoGrid(2))
                else -> error("Unsupported prototype block ${block.id}")
            }
        } ?: listOf(
            text(title),
            text("Tindak lanjut: kirim katalog dan jadwalkan kunjungan pekan depan."),
            paragraph(TokenBlock.PhotoGrid(2)),
        )
        return samples + editable + listOf(
            text("Catatan: seluruh informasi dan foto pada halaman ini adalah DATA CONTOH."),
            text("Nama sales: ______________________________"),
        )
    }
    private fun salesCompactBody(title: String): List<TemplateBodyBlock> = listOf(
        text("Ringkasan kunjungan"),
        table(listOf(
            listOf("Pelanggan", "Toko Cempaka"),
            listOf("Tujuan", "Review stok dan penataan"),
        )),
        text(title),
        paragraph(TokenBlock.PhotoGrid(2)),
        text("Tindak lanjut: kirim katalog dan jadwalkan kunjungan berikutnya."),
        text("Catatan: DATA CONTOH."),
    )

    private fun acServiceCompactBody(): List<TemplateBodyBlock> = listOf(
        text("Ringkasan servis"),
        table(listOf(
            listOf("Unit", "AC split contoh"),
            listOf("Tindakan", "Pembersihan filter"),
        )),
        text("Kondisi sebelum dan sesudah"),
        TemplateBodyBlock.Table(listOf(listOf(
            cell("SEBELUM", TokenBlock.PhotoCategory("BEFORE")),
            cell("SESUDAH", TokenBlock.PhotoCategory("AFTER")),
        ))),
        text("Catatan teknisi: aliran udara normal setelah servis."),
    )

    private fun inspectionCompactBody(): List<TemplateBodyBlock> = listOf(
        text("Checklist inspeksi lokasi"),
        table(listOf(
            listOf("No", "Objek", "Hasil", "Status"),
            listOf("01", "Panel listrik", "Label terbaca", "Sesuai"),
            listOf("02", "Pintu akses", "Mudah dibuka", "Sesuai"),
        )),
        text("Foto bukti inspeksi"),
        paragraph(TokenBlock.PhotoGrid(2)),
        text("Temuan: periksa lampu koridor pada kunjungan berikutnya."),
        text("Inspektor: ____________________"),
    )

    private fun constructionCompactBody(): List<TemplateBodyBlock> = listOf(
        text("Ringkasan progres"),
        table(listOf(
            listOf("Paket", "Rencana", "Aktual"),
            listOf("Struktur", "70%", "65%"),
        )),
        text("Progres kumulatif: 65% · DATA CONTOH"),
        text("Foto progres lapangan · grid empat kolom"),
        paragraph(TokenBlock.PhotoGrid(4)),
        text("Catatan: data contoh, inspeksi berikutnya pekan depan."),
    )

    private fun acServiceBody(): List<TemplateBodyBlock> = listOf(
        text("Servis dan pemeriksaan unit"),
        table(listOf(
            listOf("Unit", "AC split contoh"),
            listOf("Pekerjaan", "Pembersihan dan pemeriksaan"),
        )),
        text("Ringkasan pemeriksaan"),
        table(listOf(
            listOf("Komponen", "Hasil contoh"),
            listOf("Filter", "Bersih setelah servis"),
            listOf("Aliran udara", "Normal"),
        )),
        text("Catatan teknisi: tekanan dan aliran udara berada pada rentang pemeriksaan contoh."),
        text("Teknisi: ____________________    Pelanggan: ____________________"),
        text("Perbandingan sebelum dan sesudah"),
        TemplateBodyBlock.Table(listOf(listOf(
            cell("SEBELUM", TokenBlock.PhotoCategory("BEFORE")),
            cell("SESUDAH", TokenBlock.PhotoCategory("AFTER")),
        ))),
        text("Foto proses pekerjaan"),
        paragraph(TokenBlock.PhotoCategory("PROCESS")),
    )

    private fun inspectionBody(): List<TemplateBodyBlock> = listOf(
        text("Data inspeksi"),
        table(listOf(
            listOf("Area", "Gedung Contoh"),
            listOf("Inspektor", "Dewi Contoh"),
        )),
        text("Checklist kondisi lokasi"),
        table(listOf(
            listOf("No", "Objek", "Hasil", "Status"),
            listOf("01", "Panel listrik", "Label terbaca", "Sesuai"),
            listOf("02", "Jalur kabel", "Tidak terhalang", "Sesuai"),
            listOf("03", "Pintu akses", "Mudah dibuka", "Sesuai"),
            listOf("04", "Penerangan", "Satu lampu redup", "Perlu tindak lanjut"),
            listOf("05", "Penanda area", "Terpasang", "Sesuai"),
        )),
        text("Foto bukti inspeksi"),
        paragraph(TokenBlock.PhotoGrid(2)),
        text("Temuan: periksa ulang lampu pada kunjungan berikutnya."),
        text("Tanda tangan inspektor: ____________________"),
    )

    private fun constructionBody(): List<TemplateBodyBlock> = listOf(
        text("Ringkasan paket pekerjaan"),
        table(listOf(
            listOf("Paket", "Rencana", "Aktual"),
            listOf("Persiapan", "Selesai", "Selesai"),
            listOf("Struktur", "70%", "65%"),
            listOf("Utilitas", "20%", "15%"),
        )),
        text("Progres kumulatif: 65% · DATA CONTOH"),
        text("Foto progres lapangan · 2 kolom"),
        paragraph(TokenBlock.PhotoGrid(2)),
        text("Catatan: cuaca cerah; jadwal inspeksi berikutnya pekan depan."),
        text("Kontraktor: _______________    Pengawas: _______________"),
    )

    private fun table(rows: List<List<String>>) = TemplateBodyBlock.Table(
        rows.map { row -> row.map { value -> TemplateCell(listOf(listOf(TokenBlock.Text(value)))) } },
    )

    private fun cell(label: String, photoToken: TokenBlock) = TemplateCell(
        listOf(listOf(TokenBlock.Text(label)), listOf(photoToken)),
    )

    private fun text(value: String) = paragraph(TokenBlock.Text(value))

    private fun paragraph(block: TokenBlock) = TemplateBodyBlock.Paragraph(listOf(block))
}

internal data class G04PrototypeBlock(
    val id: String,
    val label: String,
    val value: String = "",
)

internal class G04SampleEditorState(
    title: String,
    private val photos: List<LayoutPhoto>,
) {
    private var titleState by mutableStateOf(title)
    private var selectedBlockState by mutableStateOf("sales-title")
    private var blockState by mutableStateOf(
        listOf(
            G04PrototypeBlock("sales-title", "Judul laporan", title),
            G04PrototypeBlock(
                "sales-follow-up",
                "Tindak lanjut",
                "Tindak lanjut: kirim katalog dan jadwalkan kunjungan pekan depan.",
            ),
            G04PrototypeBlock("sales-photos", "Grid foto (2 kolom)"),
        ),
    )

    val title: String get() = titleState
    val blocks: List<G04PrototypeBlock> get() = blockState
    val selectedBlockId: String get() = selectedBlockState
    val selectedBlockLabel: String
        get() = blockState.firstOrNull { it.id == selectedBlockState }?.label.orEmpty()
    val selectedPropertyValue: String
        get() = blockState.firstOrNull { it.id == selectedBlockState }?.value.orEmpty()

    fun selectBlock(id: String) {
        if (blockState.any { it.id == id }) selectedBlockState = id
    }

    fun updateSelectedProperty(value: String) {
        val index = blockState.indexOfFirst { it.id == selectedBlockState }
        if (index < 0 || selectedBlockState == "sales-photos") return
        blockState = blockState.toMutableList().also { blocks ->
            blocks[index] = blocks[index].copy(value = value)
        }
        if (selectedBlockState == "sales-title") titleState = value
    }

    fun moveBlock(id: String, delta: Int) {
        val from = blockState.indexOfFirst { it.id == id }
        if (from < 0) return
        val to = (from + delta).coerceIn(0, blockState.lastIndex)
        if (from == to) return
        val reordered = blockState.toMutableList()
        val moved = reordered.removeAt(from)
        reordered.add(to, moved)
        blockState = reordered
    }

    fun reorderedBlockIds(): List<String> = blockState.map { it.id }

    fun saveTo(file: File) {
        file.parentFile?.mkdirs()
        file.writeText(buildString {
            appendLine("schemaVersion=1")
            appendLine("designId=sales")
            appendLine("title=$titleState")
            blockState.forEach { appendLine("${it.id}=${it.value}") }
            appendLine("blockOrder=${reorderedBlockIds().joinToString("|")}")
        })
    }

    fun layoutPlan(): LayoutPlan {
        val design = G04SampleCatalog.designs.first()
        val document = G04SampleCatalog.document(
            design = design,
            title = titleState,
            compact = false,
            editorBlocks = blockState,
        )
        return LayoutPlanner.create(document, photos)
    }
}

internal object G04SyntheticPhotoFixtures {
    fun writeAll(directory: File) {
        (1..20).forEach { number ->
            val bitmap = create(number)
            try {
                FileOutputStream(File(directory, "photo-${number.toString().padStart(2, '0')}.png")).use { output ->
                    check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
                }
            } finally {
                bitmap.recycle()
            }
        }
    }

    fun create(number: Int): Bitmap {
        require(number in 1..20)
        val portrait = number % 2 == 1
        val width = if (portrait) 480 else 720
        val height = if (portrait) 720 else 480
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(bitmap)
        val hue = (number * 31f) % 360f
        canvas.drawColor(android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.22f, 0.92f)))
        val accent = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.HSVToColor(floatArrayOf((hue + 96f) % 360f, 0.62f, 0.58f))
        }
        canvas.drawRect(width * 0.08f, height * 0.16f, width * 0.92f, height * 0.21f, accent)
        canvas.drawCircle(width * 0.72f, height * 0.42f, minOf(width, height) * 0.13f, accent)
        accent.style = Paint.Style.STROKE
        accent.strokeWidth = minOf(width, height) * 0.018f
        canvas.drawRoundRect(
            RectF(width * 0.12f, height * 0.28f, width * 0.88f, height * 0.78f),
            24f,
            24f,
            accent,
        )
        val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.rgb(30, 38, 42)
            textSize = minOf(width, height) * 0.055f
            typeface = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL)
        }
        canvas.drawText("DATA CONTOH", width * 0.12f, height * 0.55f, text)
        canvas.drawText("FOTO %02d".format(Locale.ROOT, number), width * 0.12f, height * 0.64f, text)
        canvas.drawText(if (portrait) "PORTRAIT" else "LANDSCAPE", width * 0.12f, height * 0.73f, text)
        return bitmap
    }
}

@Composable
internal fun G04TemplatePrototypeScreen(sample: G04SampleEditorState) {
    var selectedDesignId by remember(sample) { mutableStateOf<String?>(null) }
    var editing by remember(sample) { mutableStateOf(false) }
    val selectedDesign = G04SampleCatalog.designs.firstOrNull { it.id == selectedDesignId }

    when {
        selectedDesign == null -> G04DesignPickerScreen { design ->
            selectedDesignId = design.id
            editing = false
        }
        !editing -> G04DesignSamplePreviewScreen(
            design = selectedDesign,
            onBack = { selectedDesignId = null },
            onEdit = { editing = true },
        )
        else -> G04TemplateEditorScreen(sample) { editing = false }
    }
}

@Composable
private fun G04DesignPickerScreen(onSelect: (G04SampleDesign) -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Pilih desain contoh", style = MaterialTheme.typography.titleLarge)
        Text("Setiap pilihan membuka contoh halaman sebelum editor.")
        G04SampleCatalog.designs.forEach { design ->
            OutlinedButton(
                onClick = { onSelect(design) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .testTag("g04-design-${design.id}"),
            ) {
                Text("Lihat contoh · ${design.title}")
            }
        }
    }
}

@Composable
private fun G04DesignSamplePreviewScreen(
    design: G04SampleDesign,
    onBack: () -> Unit,
    onEdit: () -> Unit,
) {
    val plan = remember(design.id) { G04SampleCatalog.compactPlan(design) }
    val page = plan.pages.firstOrNull()
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Contoh · ${design.title}", style = MaterialTheme.typography.titleLarge)
        Text("DATA CONTOH · ${plan.pages.size} halaman")
        if (page != null) {
            ComposeCanvas(
                modifier = Modifier.fillMaxWidth()
                    .aspectRatio(page.widthPoints / page.heightPoints)
                    .border(1.dp, MaterialTheme.colorScheme.outline)
                    .testTag("g04-design-preview"),
            ) {
                drawIntoCanvas { canvas ->
                    TemplatePagePreviewRenderer.draw(
                        canvas = canvas.nativeCanvas,
                        page = page,
                        scaleX = size.width / page.widthPoints,
                        scaleY = size.height / page.heightPoints,
                        previewImages = emptyMap(),
                    )
                }
            }
        }
        OutlinedButton(
            onClick = onEdit,
            enabled = design.id == "sales",
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("g04-preview-edit"),
        ) {
            Text(if (design.id == "sales") "Edit blok contoh" else "Edit (demo Sales saja)")
        }
        if (design.id != "sales") {
            Text("Editor blok pada prototipe ini hanya didemonstrasikan dengan contoh Sales.")
        }
        OutlinedButton(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("g04-preview-back"),
        ) { Text("Kembali ke desain") }
    }
}

@Composable
private fun G04TemplateEditorScreen(sample: G04SampleEditorState, onBack: () -> Unit) {
    val context = LocalContext.current
    val title = sample.title
    val blocks = sample.blocks
    val selectedBlockId = sample.selectedBlockId
    val plan = remember(sample, title, blocks) { sample.layoutPlan() }
    var pageIndex by remember(sample) { mutableIntStateOf(0) }
    var saved by remember(sample) { mutableStateOf(false) }
    val visiblePageIndex = pageIndex.coerceIn(0, (plan.pages.size - 1).coerceAtLeast(0))
    val page = plan.pages.getOrNull(visiblePageIndex)
    val saveFile = File(
        requireNotNull(context.getExternalFilesDir(null)),
        "g04-template-prototype-saved.txt",
    )

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Editor blok · DATA CONTOH", style = MaterialTheme.typography.titleLarge)
        OutlinedButton(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("g04-editor-back"),
        ) { Text("Kembali ke contoh") }
        Text("Pilih blok", style = MaterialTheme.typography.titleMedium)
        blocks.forEachIndexed { index, block ->
            OutlinedButton(
                onClick = { sample.selectBlock(block.id) },
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .testTag("g04-select-block-${block.id}"),
            ) {
                Text(if (selectedBlockId == block.id) "Dipilih · ${block.label}" else block.label)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { sample.moveBlock(block.id, -1) },
                    enabled = index > 0,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag(
                        if (block.id == "sales-follow-up") "g04-move-section-up"
                        else "g04-move-up-${block.id}",
                    ),
                ) { Text("Naik") }
                OutlinedButton(
                    onClick = { sample.moveBlock(block.id, 1) },
                    enabled = index < blocks.lastIndex,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        .testTag("g04-move-down-${block.id}"),
                ) { Text("Turun") }
            }
        }
        OutlinedTextField(
            value = sample.selectedPropertyValue,
            onValueChange = sample::updateSelectedProperty,
            enabled = selectedBlockId != "sales-photos",
            label = { Text("Properti · ${sample.selectedBlockLabel}") },
            modifier = Modifier.fillMaxWidth().testTag("g04-edit-property"),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { pageIndex = (visiblePageIndex - 1).coerceAtLeast(0) },
                enabled = visiblePageIndex > 0,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("g04-preview-previous"),
            ) { Text("‹") }
            Text(
                "Halaman ${visiblePageIndex + 1} / ${plan.pages.size}",
                modifier = Modifier.weight(2f).padding(top = 14.dp).testTag("g04-page-indicator"),
            )
            OutlinedButton(
                onClick = { pageIndex = (visiblePageIndex + 1).coerceAtMost(plan.pages.lastIndex) },
                enabled = visiblePageIndex < plan.pages.lastIndex,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("g04-preview-next"),
            ) { Text("›") }
        }
        if (page != null) {
            ComposeCanvas(
                modifier = Modifier.fillMaxWidth()
                    .aspectRatio(page.widthPoints / page.heightPoints)
                    .border(1.dp, MaterialTheme.colorScheme.outline)
                    .semantics {
                        contentDescription = "Halaman preview ${visiblePageIndex + 1} dari ${plan.pages.size}"
                    }
                    .testTag("g04-prototype-page"),
            ) {
                drawIntoCanvas { canvas ->
                    TemplatePagePreviewRenderer.draw(
                        canvas = canvas.nativeCanvas,
                        page = page,
                        scaleX = size.width / page.widthPoints,
                        scaleY = size.height / page.heightPoints,
                        previewImages = emptyMap(),
                    )
                }
            }
        }
        OutlinedButton(
            onClick = {
                sample.saveTo(saveFile)
                saved = true
            },
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("g04-save-template"),
        ) { Text("Simpan contoh lokal") }
        if (saved) {
            Text(
                "Tersimpan · ${saveFile.name}",
                modifier = Modifier.testTag("g04-save-status"),
            )
        }
    }
}
