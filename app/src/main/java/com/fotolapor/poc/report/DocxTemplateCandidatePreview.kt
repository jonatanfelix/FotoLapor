package com.fotolapor.poc.report

import com.fotolapor.poc.report.data.ReportFieldValueCodec
import com.fotolapor.poc.docx.TemplateBodyBlock
import com.fotolapor.poc.docx.TemplateDocument
import com.fotolapor.poc.layout.LayoutElement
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
        val design = com.fotolapor.poc.layout.EditorialDesign.of(template.layoutId)
        val title = when (design?.baseLayout ?: template.layoutId) {
            "sales-v2", "sales-v3" -> "LAPORAN KUNJUNGAN SALES"
            "ac-service-v2" -> "LAPORAN SERVIS AC"
            "construction-progress-v2" -> "LAPORAN PROGRES KONSTRUKSI"
            "warehouse-inspection-v2", "warehouse-inspection-v3" -> "LAPORAN INSPEKSI GUDANG"
            else -> "LAPORAN ${template.name.uppercase()}"
        }
        return sampleValues + ("JUDUL" to title)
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
        val photos = photoCategories.mapIndexed { index, category ->
            val number = index + 1
            val portrait = number % 2 == 0
            LayoutPhoto(
                id = "SAMPLE_%02d".format(number),
                category = category,
                widthPixels = if (portrait) 1200 else 1800,
                heightPixels = if (portrait) 1800 else 1200,
                caption = sampleCaptions.getOrNull(number - 1) ?: "Dokumentasi area $number",
                watermarkMetadata = sampleWatermark,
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
                supplied == null -> defaults.getValue(field.fieldId)
                field.type == com.fotolapor.poc.docx.ReportFieldType.REPEATABLE_ROW -> supplied
                else -> ReportFieldValueCodec.displayValue(field, supplied)
            }
        }

        val layoutPlan = LayoutPlanner.create(
            template = document,
            photos = photos,
            scalarValues = sampleValues + scalarValuesOverrides,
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
