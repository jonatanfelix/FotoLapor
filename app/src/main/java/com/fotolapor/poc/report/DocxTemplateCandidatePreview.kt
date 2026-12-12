package com.fotolapor.poc.report

import com.fotolapor.poc.report.data.ReportFieldValueCodec
import com.fotolapor.poc.docx.TemplateBodyBlock
import com.fotolapor.poc.docx.TemplateDocument
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.layout.EditorialDesign
import com.fotolapor.poc.layout.LayoutPhoto
import com.fotolapor.poc.layout.LayoutPlan
import com.fotolapor.poc.layout.LayoutPlanner
import com.fotolapor.poc.docx.TokenBlock
import com.fotolapor.poc.docx.photoFlowPlaceholders
import com.fotolapor.poc.watermark.PhotoWatermarkMetadata

internal data class DocxTemplateCandidatePreview(
    val layoutPlan: LayoutPlan,
    val samplePhotoCount: Int,
    val displayedPhotoCount: Int,
    val distinctPhotoCount: Int,
    val repeatedPhotoIds: Set<String>,
)

internal object DocxTemplateCandidatePreviewBuilder {
    const val SAMPLE_PHOTO_COUNT = 20
    private val sampleWatermark = PhotoWatermarkMetadata(
        date = "29 Oktober 2026",
        time = "09:15",
        location = "Gudang A, Palembang",
        staff = "Budi Santoso",
        job = "Inspeksi Gudang",
        note = "Ada 1 temuan minor untuk ditindaklanjuti.",
    )
    private val sampleCaptions = listOf("Area Masuk", "Rak Penyimpanan", "Area Pengepakan")
    val sampleValues = mapOf(
        "PETUGAS" to "Budi Santoso",
        "TANGGAL" to "29 Oktober 2026",
        "LOKASI" to "Gudang A, Palembang",
        "JUDUL" to "LAPORAN INSPEKSI GUDANG",
        "CATATAN" to "Ada 1 temuan minor untuk ditindaklanjuti.",
    )

    fun builtInSampleValues(template: BuiltInTemplate): Map<String, String> {
        val design = EditorialDesign.of(template.layoutId)
        val title = when (design?.baseLayout ?: template.layoutId) {
            "sales-v2", "sales-v3" -> "LAPORAN KUNJUNGAN SALES"
            "ac-service-v2" -> "LAPORAN SERVIS AC"
            "construction-progress-v2" -> "LAPORAN PROGRES KONSTRUKSI"
            "warehouse-inspection-v2", "warehouse-inspection-v3" -> "LAPORAN INSPEKSI GUDANG"
            else -> "LAPORAN ${template.name.uppercase()}"
        }
        return sampleValues + ("JUDUL" to title) + when (design) {
            EditorialDesign.SALES -> mapOf("CATATAN" to "Kirim pilihan ukuran dan jadwal pengiriman ke pelanggan.")
            EditorialDesign.AC -> mapOf("LOKASI" to "Ruang rapat, Palembang", "CATATAN" to "Periksa kembali filter dalam tiga bulan.")
            EditorialDesign.PROGRESS -> mapOf("LOKASI" to "Gedung B, Palembang", "CATATAN" to "Jalur kerja sudah disiapkan untuk pemasangan berikutnya.")
            EditorialDesign.CLEANING -> mapOf("CATATAN" to "Lantai dan jalur masuk sudah dibersihkan.")
            EditorialDesign.MAINTENANCE -> mapOf("CATATAN" to "Jadwalkan pemeriksaan berkala bulan depan.")
            EditorialDesign.INSTALLATION -> mapOf("CATATAN" to "Fungsi perangkat diperiksa bersama penanggung jawab lokasi.")
            EditorialDesign.GENERAL -> mapOf("CATATAN" to "Dokumentasi area kerja dan penataan barang hari ini.")
            else -> emptyMap()
        }
    }

    // Preview-only examples, kept out of the layout compiler and stored definitions.
    private val exampleAnswers = mapOf(
        "sales-tujuan" to "Meninjau kebutuhan rak gudang",
        "sales-hasil" to "Pelanggan memilih dua ukuran rak.",
        "sales-tindak-lanjut" to "Kirim penawaran harga",
        "sales-tenggat" to "31 Oktober 2026",
        "ac-keluhan" to "Hembusan udara lemah",
        "ac-tindakan" to "Bersihkan filter dan saluran air",
        "ac-hasil" to "Aliran udara kembali lancar.",
        "progress-area" to "Lantai 2, sisi timur",
        "progress-capaian" to "Rangka plafon terpasang",
        "progress-kendala" to "Panel akhir belum tiba",
        "progress-rencana" to "Pasang panel dan periksa sambungan",
        "inspection-ref" to "IN-01",
        "inspection-area" to "Jalur distribusi",
        "inspection-temuan" to "Label rak kurang terbaca",
        "inspection-tindakan" to "Ganti label pada rak B",
        "maintenance-asset" to "Rak B-12",
        "maintenance-condition" to "Baut pengikat longgar",
        "maintenance-action" to "Kencangkan dan uji ulang",
        "maintenance-status" to "Selesai",
    )

    private fun previewCaption(design: EditorialDesign, category: String, number: Int): String = when {
        design == EditorialDesign.AC -> when (category) {
            "BEFORE" -> "AC sebelum servis"
            "AFTER" -> "AC setelah servis"
            else -> "Proses servis AC"
        }
        design == EditorialDesign.CLEANING -> if (category == "BEFORE") "Area sebelum dibersihkan" else "Area setelah dibersihkan"
        design == EditorialDesign.PROGRESS -> "Area proyek / tahap $number"
        design == EditorialDesign.INSTALLATION -> "Lokasi instalasi / tahap $number"
        design == EditorialDesign.MAINTENANCE -> "Rak penyimpanan / titik $number"
        else -> sampleCaptions.getOrNull(number - 1) ?: "Dokumentasi area $number"
    }
    private val mappedSampleCategories = listOf("BEFORE", "PROCESS", "AFTER")

    fun create(
        document: TemplateDocument,
        reportFieldValues: Map<String, String> = emptyMap(),
        samplePhotoCount: Int = SAMPLE_PHOTO_COUNT,
        scalarValuesOverrides: Map<String, String> = emptyMap(),
        sampleComparisonMissing: Boolean = false,
        editOwners: com.fotolapor.poc.layout.LayoutEditOwners? = null,
    ): DocxTemplateCandidatePreview {
        require(samplePhotoCount in 0..SAMPLE_PHOTO_COUNT) {
            "Jumlah foto contoh harus 0–$SAMPLE_PHOTO_COUNT."
        }
        val mappedCategories = document.photoFlowMappings
            .map { it.categoryId }
            .filter { it != "ALL" }
            .distinct()
        val sampleCategories = when {
            document.photoFlowMappings.any { it.categoryId == "ALL" } -> mappedSampleCategories
            mappedCategories.isNotEmpty() -> mappedCategories
            else -> document.photoFlowPlaceholders().mapNotNull { placeholder ->
                when (val token = placeholder.token) {
                    TokenBlock.PhotoList -> "LIST"
                    is TokenBlock.PhotoGrid -> "GRID"
                    is TokenBlock.PhotoCategory -> token.category
                    else -> null
                }
            }.distinct().ifEmpty { listOf("LIST") }
        }
        val pairs = if (document.bodyBlocks.isEmpty()) {
            document.blocks.filterIsInstance<TokenBlock.PhotoPair>()
        } else {
            document.bodyBlocks.filterIsInstance<TemplateBodyBlock.Paragraph>()
                .flatMap { it.blocks.filterIsInstance<TokenBlock.PhotoPair>() }
        }
        val studioPairs = pairs.filter { it.usesStudioRules }
        val photoCategories = when {
            samplePhotoCount == 0 -> emptyList()
            studioPairs.isNotEmpty() -> {
                val comparison = if (sampleComparisonMissing) listOf("BEFORE") else listOf("BEFORE", "AFTER")
                val additional = sampleCategories.filterNot { it == "BEFORE" || it == "AFTER" }
                val cycle = if (pairs.any { it.pairRepeat }) comparison + additional else additional
                if (cycle.isEmpty()) comparison else comparison + List(
                    maxOf(0, samplePhotoCount - comparison.size),
                ) { cycle[it % cycle.size] }
            }
            sampleComparisonMissing && pairs.isNotEmpty() -> {
                val cycle = sampleCategories.filterNot { it == "AFTER" }.ifEmpty { listOf("BEFORE") }
                List(samplePhotoCount) { cycle[it % cycle.size] }
            }
            else -> List(samplePhotoCount) { sampleCategories[it % sampleCategories.size] }
        }
        val linkSamplePair = !sampleComparisonMissing && studioPairs.any { !it.pairRepeat }
        val editorial = document.editorialDesign
        val editorialDefaults = editorial?.let { design ->
            BuiltInTemplates.all.firstOrNull { it.layoutId == design.layoutId }?.let(::builtInSampleValues)
        }.orEmpty()
        val previewValues = sampleValues + editorialDefaults + scalarValuesOverrides
        val watermark = if (editorial == null) sampleWatermark else sampleWatermark.copy(
            job = previewValues["JUDUL"], location = previewValues["LOKASI"],
            staff = previewValues["PETUGAS"], date = previewValues["TANGGAL"], note = previewValues["CATATAN"],
        )
        val photos = photoCategories.mapIndexed { index, category ->
            val number = index + 1
            val portrait = number % 2 == 0
            val caption = if (editorial == null) {
                sampleCaptions.getOrNull(number - 1) ?: "Dokumentasi area $number"
            } else previewCaption(editorial, category, number)
            LayoutPhoto(
                id = "SAMPLE_%02d".format(number),
                category = category,
                widthPixels = if (editorial != null) 960 else if (portrait) 1200 else 1800,
                heightPixels = when {
                    editorial == null -> if (portrait) 1800 else 1200
                    editorial == EditorialDesign.AC -> 723
                    caption.contains("Rak") -> 720
                    else -> 480
                },
                caption = caption,
                watermarkMetadata = watermark,
                pairId = if (linkSamplePair && index < 2) "sample-comparison" else null,
            )
        }
        val defaults = document.formFields.associate { field ->
            field.fieldId to when (field.type) {
                com.fotolapor.poc.docx.ReportFieldType.SHORT_TEXT -> "Data contoh"
                com.fotolapor.poc.docx.ReportFieldType.LONG_TEXT -> "Catatan contoh untuk ${field.label.lowercase()}"
                com.fotolapor.poc.docx.ReportFieldType.NUMBER -> "12"
                com.fotolapor.poc.docx.ReportFieldType.DATE -> "29 Oktober 2026"
                com.fotolapor.poc.docx.ReportFieldType.SINGLE_CHOICE ->
                    field.options.firstOrNull()?.label.orEmpty()
                com.fotolapor.poc.docx.ReportFieldType.CHECKLIST ->
                    ReportFieldValueCodec.displayValue(field, ReportFieldValueCodec.sampleChecklistValue(field))
                com.fotolapor.poc.docx.ReportFieldType.MULTIPLE_CHOICE ->
                    field.options.firstOrNull()?.label.orEmpty()
                com.fotolapor.poc.docx.ReportFieldType.BOOLEAN -> "Ya"
                com.fotolapor.poc.docx.ReportFieldType.REPEATABLE_ROW ->
                    ReportFieldValueCodec.encodeRepeatableRowsDraft(
                        field,
                        field.sampleTableRows(),
                    )
            }
        }
        val sampleFieldValues = document.formFields.associate { field ->
            val supplied = reportFieldValues[field.fieldId]
            field.fieldId to when {
                supplied == null && editorial == EditorialDesign.INSPECTION &&
                    field.type == com.fotolapor.poc.docx.ReportFieldType.REPEATABLE_ROW &&
                    field.fieldId == "inspection-findings" &&
                    field.options.map { it.id } == listOf("finding-ref", "finding-area", "finding-note", "finding-severity", "finding-action") ->
                    ReportFieldValueCodec.encodeRepeatableRowsDraft(field, listOf(
                        listOf("IN-01", "Jalur distribusi", "Label rak pudar", "Minor", "Ganti label"),
                    ))
                supplied == null && editorial != null && field.type in listOf(
                    com.fotolapor.poc.docx.ReportFieldType.SHORT_TEXT,
                    com.fotolapor.poc.docx.ReportFieldType.LONG_TEXT,
                    com.fotolapor.poc.docx.ReportFieldType.DATE,
                ) -> exampleAnswers[field.fieldId] ?: defaults.getValue(field.fieldId)
                supplied == null -> defaults.getValue(field.fieldId)
                field.type == com.fotolapor.poc.docx.ReportFieldType.REPEATABLE_ROW -> supplied
                else -> ReportFieldValueCodec.displayValue(field, supplied)
            }
        }

        val layoutPlan = LayoutPlanner.create(
            template = document,
            photos = photos,
            scalarValues = previewValues,
            reportFieldValues = sampleFieldValues,
            allowMissingRequiredComparisonSample = sampleComparisonMissing || samplePhotoCount == 0,
            editOwners = editOwners,
        )
        val displayedIds = layoutPlan.pages.flatMap { page ->
            page.elements.filterIsInstance<LayoutElement.Photo>().map { it.photo.id }
        }
        val counts = displayedIds.groupingBy { it }.eachCount()
        return DocxTemplateCandidatePreview(
            layoutPlan = layoutPlan,
            samplePhotoCount = photos.size,
            displayedPhotoCount = displayedIds.size,
            distinctPhotoCount = counts.size,
            repeatedPhotoIds = counts.filterValues { it > 1 }.keys,
        )
    }
}
