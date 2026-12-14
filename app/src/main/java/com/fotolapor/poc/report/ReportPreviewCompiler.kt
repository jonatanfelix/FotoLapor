package com.fotolapor.poc.report

import com.fotolapor.poc.docx.DOCX_PHOTO_MAPPING_SCHEMA_VERSION
import com.fotolapor.poc.docx.PhotoFlowMapping
import com.fotolapor.poc.docx.TemplateBodyBlock
import com.fotolapor.poc.docx.TemplateDocument
import com.fotolapor.poc.docx.TemplatePageMargins
import com.fotolapor.poc.docx.TokenBlock
import com.fotolapor.poc.docx.ReportFieldType
import com.fotolapor.poc.docx.TemplateFieldDefinition
import com.fotolapor.poc.docx.TemplateFieldOption
import com.fotolapor.poc.docx.photoFlowPlaceholders
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.layout.LayoutException
import com.fotolapor.poc.layout.LayoutPhoto
import com.fotolapor.poc.layout.LayoutPlan
import com.fotolapor.poc.layout.LayoutPlanner
import com.fotolapor.poc.layout.composeAutoLapor
import com.fotolapor.poc.report.data.AutoLaporSnapshot
import com.fotolapor.poc.layout.PhotoPairIssue
import com.fotolapor.poc.layout.PhotoPairValidationException
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.PhotoPlacementV1
import com.fotolapor.poc.report.data.ReportFieldValueCodec
import com.fotolapor.poc.report.data.ReportDraft
import com.fotolapor.poc.template.StoredTemplateRevision
import com.fotolapor.poc.watermark.PhotoWatermarkMetadata
import com.fotolapor.poc.watermark.ReportPhotoWatermarkConfigV1
import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Date
import java.util.Locale

internal enum class ReportPreviewWarningCode {
    NO_PHOTOS,
    MISSING_LOCATION,
    MISSING_REPORT_NOTE,
    UNMAPPED_PHOTOS,
    COMPARISON_OVERFLOW,
    EVIDENCE_PENDING,
}

internal enum class ReportPreviewBlockingError(val comparisonMessage: String? = null) {
    REPORT_UNAVAILABLE,
    TEMPLATE_REVISION_UNAVAILABLE,
    PHOTO_DATA_INVALID,
    WATERMARK_CONFIG_INVALID,
    TEMPLATE_CONTENT_UNSUPPORTED,
    PHOTO_PAIR_REQUIRED(PhotoPairIssue.MISSING_REQUIRED.userMessage),
    PHOTO_PAIR_AMBIGUOUS(PhotoPairIssue.AMBIGUOUS.userMessage),
    LAYOUT_INVALID,
}

internal data class ReportPreviewWarning(
    val id: String,
    val code: ReportPreviewWarningCode,
    val message: String,
    val photoIds: List<String> = emptyList(),
)

internal data class ReportPreviewSnapshot(
    val reportId: String,
    val reportRevision: Int,
    val templateId: String,
    val templateSchemaVersion: Int,
    val templateContentRevision: Int,
    val templateDefinitionSha256: String,
    val canonicalDefinition: String,
    val photoWatermarkConfig: ReportPhotoWatermarkConfigV1,
    val photoIds: List<String>,
    val photoPlacements: Map<String, PhotoPlacementV1>,
    val scalarValues: Map<String, String>,
    val reportFieldValues: Map<String, String>,
    val autoLaporJson: String = "",
    val autoQuality: PdfImageQuality? = null,
)

internal data class ReportPreviewCompilation(
    val snapshot: ReportPreviewSnapshot,
    val plan: LayoutPlan?,
    val warnings: List<ReportPreviewWarning>,
    val blockingError: ReportPreviewBlockingError? = null,
) {
    val isBlocking: Boolean get() = blockingError != null || plan == null
}

/** Compiles one pinned built-in template and an already-effective photo sequence without re-sorting. */
internal const val HEADER_METADATA_MAX_CHARS = 100

internal object ReportPreviewCompiler {
    private val fieldLabels = mapOf(
        "JUDUL" to "Judul",
        "TANGGAL" to "Tanggal",
        "PETUGAS" to "Petugas",
        "LOKASI" to "Lokasi",
        "CATATAN" to "Catatan",
    )

    private fun inspectionSummaryFields() = listOf(
        TemplateFieldDefinition("inspection-ref", ReportFieldType.SHORT_TEXT, "ID temuan"),
        TemplateFieldDefinition("inspection-area", ReportFieldType.SHORT_TEXT, "Area inspeksi"),
        TemplateFieldDefinition("inspection-temuan", ReportFieldType.LONG_TEXT, "Temuan"),
        TemplateFieldDefinition(
            "inspection-severity",
            ReportFieldType.SINGLE_CHOICE,
            "Tingkat temuan",
            options = listOf(
                TemplateFieldOption("minor", "Minor"),
                TemplateFieldOption("major", "Mayor"),
                TemplateFieldOption("critical", "Kritis"),
            ),
        ),
        TemplateFieldDefinition("inspection-tindakan", ReportFieldType.LONG_TEXT, "Tindakan yang diperlukan"),
    )

    fun builtInTemplateDocument(
        template: BuiltInTemplate,
        scalarValues: Map<String, String>,
        includeUnmappedPhotos: Boolean = false,
        sampleData: Boolean = true,
    ): TemplateDocument {
        // The running header carries only the title. Metadata stays in the body.
        // Opt in by immutable layout ID, not by whether a revision is currently listed.
        val editorialDesign = com.fotolapor.poc.layout.EditorialDesign.of(template.layoutId)
        val layoutId = editorialDesign?.baseLayout ?: template.layoutId
        val photoCompositionV2 = editorialDesign != null || when (layoutId) {
            "sales-v3", "warehouse-inspection-v3", "maintenance-v3", "general-v4" -> true
            else -> false
        }
        val headerBlocks = buildList { add(TokenBlock.Scalar("JUDUL")) }
        fun cell(vararg blocks: TokenBlock) =
            com.fotolapor.poc.docx.TemplateCell(listOf(blocks.toList()))
        fun table(vararg rows: List<com.fotolapor.poc.docx.TemplateCell>) =
            TemplateBodyBlock.Table(rows.toList())

        // Simple label/value facts read better as lines than as a bordered table;
        // genuinely tabular data (checklists, progress packages) keeps its table.
        fun meta(label: String,vararg value: TokenBlock) =
            TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("$label: ")).plus(value.toList()))
        val bodyBlocks = (if (editorialDesign != null) {
            editorialBlocks(editorialDesign, sampleData)
        } else when (layoutId) {
            "sales-v2", "sales-v3" -> listOf(
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("RINGKASAN KUNJUNGAN"))),
                meta("Tujuan kunjungan", TokenBlock.ReportField("sales-tujuan")),
                meta("Hasil kunjungan", TokenBlock.ReportField("sales-hasil")),
                meta("Tindak lanjut", TokenBlock.ReportField("sales-tindak-lanjut")),
                meta("Tenggat tindak lanjut", TokenBlock.ReportField("sales-tenggat")),
                meta("Lokasi", TokenBlock.Scalar("LOKASI")),
                meta("Petugas", TokenBlock.Scalar("PETUGAS")),
                *if (layoutId == "sales-v3") arrayOf(
                    meta("Tanggal", TokenBlock.Scalar("TANGGAL")),
                    meta("Catatan", TokenBlock.Scalar("CATATAN")),
                ) else emptyArray(),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("BUKTI KUNJUNGAN"))),
                TemplateBodyBlock.HeroGallery(columns = 2),
            )
            "ac-service-v2" -> listOf(
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("DATA SERVIS"))),
                *if (sampleData) arrayOf(
                    meta("Unit", TokenBlock.Text("Sistem pendingin ruangan")),
                    meta("Keluhan", TokenBlock.Text("Pemeriksaan rutin")),
                ) else emptyArray(),
                meta("Petugas", TokenBlock.Scalar("PETUGAS")),
                meta("Lokasi", TokenBlock.Scalar("LOKASI")),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("PERBANDINGAN SEBELUM / SESUDAH"))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.PhotoPair("BEFORE", "AFTER"))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("KELUHAN & DIAGNOSIS"))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.ReportField("ac-keluhan"))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("PROSES SERVIS"))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.PhotoCategory("PROCESS"))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("TINDAKAN TEKNISI"))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.ReportField("ac-tindakan"))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("UJI FUNGSI & HASIL"))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.ReportField("ac-hasil"))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("CATATAN TEKNISI"))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Scalar("CATATAN"))),
            )
            "warehouse-inspection-v2", "warehouse-inspection-v3" -> listOf(
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("INFORMASI INSPEKSI"))),
                *if (layoutId == "warehouse-inspection-v3") arrayOf(
                    meta("Tanggal", TokenBlock.Scalar("TANGGAL")),
                    meta("Lokasi", TokenBlock.Scalar("LOKASI")),
                    meta("Inspektor", TokenBlock.Scalar("PETUGAS")),
                ) else arrayOf(
                    table(
                        listOf(cell(TokenBlock.Text("Informasi")), cell(TokenBlock.Text("Data"))),
                        listOf(cell(TokenBlock.Text("Tanggal")), cell(TokenBlock.Scalar("TANGGAL"))),
                        listOf(cell(TokenBlock.Text("Lokasi")), cell(TokenBlock.Scalar("LOKASI"))),
                        listOf(cell(TokenBlock.Text("Inspektor")), cell(TokenBlock.Scalar("PETUGAS"))),
                    ),
                ),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("CHECKLIST KONDISI"))),
                if (sampleData) {
                    table(
                        listOf(
                            cell(TokenBlock.Text("Kriteria")),
                            cell(TokenBlock.Text("Status")),
                            cell(TokenBlock.Text("Keterangan")),
                        ),
                        listOf(cell(TokenBlock.Text("Kebersihan")), cell(TokenBlock.Text("Baik")), cell(TokenBlock.Text("Area tertata"))),
                        listOf(
                            cell(TokenBlock.Text("Keamanan")),
                            cell(TokenBlock.Text("Perlu tindak lanjut")),
                            cell(TokenBlock.Text("Satu temuan minor")),
                        ),
                        listOf(cell(TokenBlock.Text("Kondisi Rak")), cell(TokenBlock.Text("Baik")), cell(TokenBlock.Text("Stabil"))),
                    )
                } else {
                    table(
                        listOf(
                            cell(TokenBlock.Text("Kriteria")),
                            cell(TokenBlock.Text("Status")),
                            cell(TokenBlock.Text("Keterangan")),
                        ),
                        listOf(cell(TokenBlock.Text("Kebersihan")), cell(TokenBlock.Text("UNANSWERED")), cell(TokenBlock.Text("Belum diperiksa"))),
                        listOf(cell(TokenBlock.Text("Keamanan")), cell(TokenBlock.Text("UNANSWERED")), cell(TokenBlock.Text("Belum diperiksa"))),
                        listOf(cell(TokenBlock.Text("Kondisi Rak")), cell(TokenBlock.Text("UNANSWERED")), cell(TokenBlock.Text("Belum diperiksa"))),
                    )
                },
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("RINGKASAN TEMUAN"))),
                table(
                    listOf(cell(TokenBlock.Text("Aspek")), cell(TokenBlock.Text("Keterangan"))),
                    listOf(cell(TokenBlock.Text("ID temuan")), cell(TokenBlock.ReportField("inspection-ref"))),
                    listOf(cell(TokenBlock.Text("Area")), cell(TokenBlock.ReportField("inspection-area"))),
                    listOf(cell(TokenBlock.Text("Temuan")), cell(TokenBlock.ReportField("inspection-temuan"))),
                    listOf(cell(TokenBlock.Text("Tingkat")), cell(TokenBlock.ReportField("inspection-severity"))),
                    listOf(cell(TokenBlock.Text("Tindakan")), cell(TokenBlock.ReportField("inspection-tindakan"))),
                ),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("DAFTAR TEMUAN"))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.ReportField("inspection-findings"))),
                *if (layoutId == "warehouse-inspection-v3") arrayOf(
                    meta("Catatan & kesimpulan", TokenBlock.Scalar("CATATAN")),
                ) else emptyArray(),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("DOKUMENTASI FOTO"))),
                TemplateBodyBlock.HeroGallery(columns = 2, threePhotoOnly = true),
                *if (layoutId == "warehouse-inspection-v2") arrayOf(
                    TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("CATATAN & KESIMPULAN"))),
                    TemplateBodyBlock.Paragraph(listOf(TokenBlock.Scalar("CATATAN"))),
                ) else emptyArray(),
            )
            "construction-progress-v2" -> listOf(
                *if (sampleData) arrayOf(
                    TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("RINGKASAN PROGRES"))),
                    table(
                        listOf(cell(TokenBlock.Text("Paket pekerjaan")), cell(TokenBlock.Text("Progres kumulatif")), cell(TokenBlock.Text("Status"))),
                        listOf(
                            cell(TokenBlock.Text("Struktur dan area kerja")),
                            cell(TokenBlock.Text("65%")),
                            cell(TokenBlock.Text("Berjalan")),
                        ),
                        listOf(
                            cell(TokenBlock.Text("Inspeksi mutu")),
                            cell(TokenBlock.Text("80%")),
                            cell(TokenBlock.Text("Perlu tindak lanjut")),
                        ),
                    ),
                ) else emptyArray(),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("RINGKASAN KEGIATAN"))),
                meta("Area kerja", TokenBlock.ReportField("progress-area")),
                meta("Capaian pekerjaan", TokenBlock.ReportField("progress-capaian")),
                meta("Hambatan", TokenBlock.ReportField("progress-kendala")),
                meta("Rencana berikutnya", TokenBlock.ReportField("progress-rencana")),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("PERIODE & PENANGGUNG JAWAB"))),
                meta("Tanggal", TokenBlock.Scalar("TANGGAL")),
                meta("Lokasi", TokenBlock.Scalar("LOKASI")),
                meta("Petugas", TokenBlock.Scalar("PETUGAS")),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("DOKUMENTASI PROGRES"))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.PhotoTimeline(2))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("HAMBATAN & RENCANA"))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Scalar("CATATAN"))),
            )
            "cleaning-v3" -> listOf(
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("RINGKASAN PEKERJAAN"))),
                *if (sampleData) arrayOf(
                    meta("Area", TokenBlock.Text("Area masuk dan area kerja")),
                ) else emptyArray(),
                meta("Petugas", TokenBlock.Scalar("PETUGAS")),
                meta("Tanggal", TokenBlock.Scalar("TANGGAL")),
                meta("Lokasi", TokenBlock.Scalar("LOKASI")),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("PERBANDINGAN SEBELUM / SESUDAH"))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.PhotoPair("BEFORE", "AFTER"))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("CATATAN PEKERJAAN"))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Scalar("CATATAN"))),
            )
            "cleaning-v2" -> listOf(
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("RINGKASAN PEKERJAAN"))),
                *if (sampleData) arrayOf(
                    meta("Area", TokenBlock.Text("Area masuk dan area kerja")),
                ) else emptyArray(),
                meta("Petugas", TokenBlock.Scalar("PETUGAS")),
                meta("Tanggal", TokenBlock.Scalar("TANGGAL")),
                meta("Lokasi", TokenBlock.Scalar("LOKASI")),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("DOKUMENTASI SEBELUM"))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.PhotoGrid(3))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("DOKUMENTASI SESUDAH"))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.PhotoGrid(3))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("CATATAN PEKERJAAN"))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Scalar("CATATAN"))),
            )
            "maintenance-v3" -> listOf(
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("PEMELIHARAAN ASET"))),
                meta("Tanggal", TokenBlock.Scalar("TANGGAL")),
                meta("Petugas", TokenBlock.Scalar("PETUGAS")),
                meta("Lokasi", TokenBlock.Scalar("LOKASI")),
                meta("Aset", TokenBlock.ReportField("maintenance-asset")),
                meta("Kondisi", TokenBlock.ReportField("maintenance-condition")),
                meta("Tindakan", TokenBlock.ReportField("maintenance-action")),
                meta("Status", TokenBlock.ReportField("maintenance-status")),
                meta("Catatan teknisi", TokenBlock.Scalar("CATATAN")),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("DOKUMENTASI KONDISI"))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.PhotoGrid(2))),
            )
            "maintenance-v2" -> listOf(
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("DATA ASET"))),
                table(
                    listOf(cell(TokenBlock.Text("Aset")), cell(TokenBlock.Text("Kondisi")), cell(TokenBlock.Text("Tindakan"))),
                    *if (sampleData) arrayOf(
                        listOf(
                            cell(TokenBlock.Text("Unit utama")),
                            cell(TokenBlock.Text("Perlu pemeliharaan")),
                            cell(TokenBlock.Text("Pembersihan berkala")),
                        ),
                    ) else emptyArray(),
                    listOf(cell(TokenBlock.Text("Petugas")), cell(TokenBlock.Scalar("PETUGAS")), cell(TokenBlock.Scalar("TANGGAL"))),
                ),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("DOKUMENTASI KONDISI"))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.PhotoGrid(2))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("CATATAN TEKNISI"))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Scalar("CATATAN"))),
            )
            "installation-v3" -> listOf(
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("DATA INSTALASI"))),
                *if (sampleData) arrayOf(
                    meta("Perangkat utama", TokenBlock.Text("Berfungsi")),
                ) else emptyArray(),
                meta("Lokasi pemasangan", TokenBlock.Scalar("LOKASI")),
                meta("Petugas", TokenBlock.Scalar("PETUGAS")),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("TAHAP PEMASANGAN"))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.PhotoTimeline(2))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("CATATAN SERAH TERIMA"))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Scalar("CATATAN"))),
            )
            "installation-v2" -> listOf(
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("DATA INSTALASI"))),
                *if (sampleData) arrayOf(
                    meta("Perangkat utama", TokenBlock.Text("Berfungsi")),
                ) else emptyArray(),
                meta("Lokasi pemasangan", TokenBlock.Scalar("LOKASI")),
                meta("Petugas", TokenBlock.Scalar("PETUGAS")),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("DOKUMENTASI PEMASANGAN"))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.PhotoGrid(2))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("CATATAN SERAH TERIMA"))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Scalar("CATATAN"))),
            )
            "general-v4" -> listOf(
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("DOKUMENTASI UMUM"))),
                meta("Tanggal", TokenBlock.Scalar("TANGGAL")),
                meta("Petugas", TokenBlock.Scalar("PETUGAS")),
                meta("Lokasi", TokenBlock.Scalar("LOKASI")),
                // Keep even a one-line summary with the report instead of a final page of its own.
                meta("Ringkasan", TokenBlock.Scalar("CATATAN")),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("BUKTI PEKERJAAN"))),
                TemplateBodyBlock.HeroGallery(columns = 2),
            )
            "general-v3" -> listOf(
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("DOKUMENTASI UMUM"))),
                meta("Tanggal", TokenBlock.Scalar("TANGGAL")),
                meta("Petugas", TokenBlock.Scalar("PETUGAS")),
                meta("Lokasi", TokenBlock.Scalar("LOKASI")),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("BUKTI PEKERJAAN"))),
                TemplateBodyBlock.HeroGallery(columns = 2),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("RINGKASAN"))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Scalar("CATATAN"))),
            )
            "general-v2" -> listOf(
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("INFORMASI PEKERJAAN"))),
                meta("Tanggal", TokenBlock.Scalar("TANGGAL")),
                meta("Petugas", TokenBlock.Scalar("PETUGAS")),
                meta("Lokasi", TokenBlock.Scalar("LOKASI")),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("RINGKASAN"))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Scalar("CATATAN"))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("RINGKASAN TEMUAN"))),
                meta("ID temuan", TokenBlock.ReportField("inspection-ref")),
                meta("Area inspeksi", TokenBlock.ReportField("inspection-area")),
                meta("Temuan", TokenBlock.ReportField("inspection-temuan")),
                meta("Tingkat temuan", TokenBlock.ReportField("inspection-severity")),
                meta("Tindakan yang diperlukan", TokenBlock.ReportField("inspection-tindakan")),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("DOKUMENTASI FOTO"))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.PhotoGrid(2))),
            )
            else -> buildList {
                template.sectionHeadings.forEach { heading ->
                    add(TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text(heading))))
                }
                add(TemplateBodyBlock.Paragraph(listOf(TokenBlock.PhotoList)))
            }
        }).let { blocks ->
            // The generic list already displays every source photo in report order.
            if (!includeUnmappedPhotos || layoutId == "generic") blocks else blocks + listOf(
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("Foto belum terpetakan"))),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.PhotoCategory("UNMAPPED"))),
            )
        }
        val formFields = when (layoutId) {
            "warehouse-inspection-v2", "warehouse-inspection-v3" -> listOf(
                TemplateFieldDefinition(
                    "inspection-findings",
                    ReportFieldType.REPEATABLE_ROW,
                    "Daftar temuan",
                    options = listOf(
                        TemplateFieldOption("finding-ref", "ID temuan"),
                        TemplateFieldOption("finding-area", "Area"),
                        TemplateFieldOption("finding-note", "Temuan"),
                        TemplateFieldOption("finding-severity", "Tingkat"),
                        TemplateFieldOption("finding-action", "Tindakan"),
                    ),
                ),
            ) + inspectionSummaryFields()
            "construction-progress-v2" -> listOf(
                TemplateFieldDefinition("progress-area", ReportFieldType.SHORT_TEXT, "Area kerja"),
                TemplateFieldDefinition("progress-capaian", ReportFieldType.LONG_TEXT, "Capaian pekerjaan"),
                TemplateFieldDefinition("progress-kendala", ReportFieldType.LONG_TEXT, "Hambatan"),
                TemplateFieldDefinition("progress-rencana", ReportFieldType.LONG_TEXT, "Rencana berikutnya"),
            )
            "sales-v2", "sales-v3" -> listOf(
                TemplateFieldDefinition("sales-tujuan", ReportFieldType.LONG_TEXT, "Tujuan kunjungan"),
                TemplateFieldDefinition("sales-hasil", ReportFieldType.LONG_TEXT, "Hasil kunjungan"),
                TemplateFieldDefinition("sales-tindak-lanjut", ReportFieldType.LONG_TEXT, "Tindak lanjut"),
                TemplateFieldDefinition("sales-tenggat", ReportFieldType.DATE, "Tenggat tindak lanjut"),
            )
            "ac-service-v2" -> listOf(
                TemplateFieldDefinition("ac-keluhan", ReportFieldType.LONG_TEXT, "Keluhan & diagnosis", required = true),
                TemplateFieldDefinition("ac-tindakan", ReportFieldType.LONG_TEXT, "Tindakan teknisi", required = true),
                TemplateFieldDefinition("ac-hasil", ReportFieldType.LONG_TEXT, "Uji fungsi & hasil", required = true),
            )
            "maintenance-v3" -> listOf(
                TemplateFieldDefinition("maintenance-asset", ReportFieldType.SHORT_TEXT, "Aset"),
                TemplateFieldDefinition("maintenance-condition", ReportFieldType.LONG_TEXT, "Kondisi"),
                TemplateFieldDefinition("maintenance-action", ReportFieldType.LONG_TEXT, "Tindakan"),
                TemplateFieldDefinition("maintenance-status", ReportFieldType.SHORT_TEXT, "Status"),
            )
            "general-v2" -> inspectionSummaryFields()
            else -> emptyList()
        }
        val photoFlowMappings = when (layoutId) {
            // Historical generic pins contain one PhotoList. Their definition predates
            // explicit mappings, but today's document schema requires one per slot.
            "generic", "auto-work-v1", "auto-inspection-v1", "auto-pair-v1" -> listOf(PhotoFlowMapping("ALL"))
            "ac-service-v2" -> buildList {
                add(PhotoFlowMapping("BEFORE"))
                add(PhotoFlowMapping("AFTER"))
                add(PhotoFlowMapping("PROCESS"))
                if (includeUnmappedPhotos) add(PhotoFlowMapping("ALL"))
            }
            "cleaning-v2", "cleaning-v3" -> buildList {
                add(PhotoFlowMapping("BEFORE"))
                add(PhotoFlowMapping("AFTER"))
                if (includeUnmappedPhotos) add(PhotoFlowMapping("ALL"))
            }
            "sales-v3", "warehouse-inspection-v3", "maintenance-v3", "general-v4",
            "sales-v2", "warehouse-inspection-v2", "construction-progress-v2",
            "maintenance-v2", "installation-v2", "installation-v3", "general-v2", "general-v3" ->
                listOf(PhotoFlowMapping("ALL"))
            else -> emptyList()
        }
        return TemplateDocument(
            blocks = emptyList(),
            scalarTokens = template.metadataFields.toSet(),
            unknownTokens = emptyList(),
            headerBlocks = headerBlocks,
            pageMargins = TemplatePageMargins(36f, 36f, 36f, 42f),
            bodyBlocks = bodyBlocks,
            pageWidthPoints = 595f,
            pageHeightPoints = 842f,
            headerImageParts = emptyList(),
            photoWatermarkDefaults = template.photoWatermarkDefaults,
            photoFlowMappings = photoFlowMappings,
            formFields = formFields,
            schemaVersion = com.fotolapor.poc.layout.DocumentDesignTokens.DESIGN_TOKENS_SCHEMA_VERSION,
            omitEmptyBuiltInSections = true,
            photoCompositionV2 = photoCompositionV2,
            editorialDesign = editorialDesign,
        )
    }

    fun compile(
        report: ReportDraft,
        orderedPhotos: List<PhotoEntity>,
        photoWatermarkConfig: ReportPhotoWatermarkConfigV1,
        photoPlacements: Map<String, PhotoPlacementV1>,
        customTemplate: StoredTemplateRevision? = null,
        reportFieldValues: Map<String, String> = emptyMap(),
        evidenceStates: Map<String, String> = emptyMap(),
        frozenWatermarkLines: Map<String, List<String>> = emptyMap(),
        preStampedPhotoIds: Set<String> = emptySet(),
    ): ReportPreviewCompilation {
        val builtInTemplate = BuiltInTemplates.resolve(
            report.templateId,
            report.templateContentRevision,
            report.templateDefinitionSha256,
        )
        val pinnedCustomTemplate = customTemplate?.takeIf { stored ->
            stored.metadata.id == report.templateId &&
                stored.metadata.name == report.templateName &&
                stored.metadata.schemaVersion == report.templateSchemaVersion &&
                stored.metadata.contentRevision == report.templateContentRevision &&
                stored.metadata.contentSha256 == report.templateDefinitionSha256 &&
                stored.document.schemaVersion == report.templateSchemaVersion
        }
        val canonicalDefinition = builtInTemplate?.canonicalDefinition
            ?: pinnedCustomTemplate?.metadata?.contentSha256.orEmpty()
        val photoSnapshot = immutableList(orderedPhotos.map { it.copy() })
        val scalarValues = immutableMap(
            linkedMapOf(
                "JUDUL" to report.title,
                "TANGGAL" to report.jobDate,
                "PETUGAS" to report.staffName,
                "LOKASI" to report.locationText.orEmpty(),
                "CATATAN" to report.notes,
            ),
        )
        val placementSnapshot = immutableMap(photoPlacements)
        val fieldValueSnapshot = immutableMap(reportFieldValues.toSortedMap())
        // A missing profile is valid for old layouts. A missing/corrupt snapshot
        // on an AutoLapor job must never silently substitute today's profile.
        val auto = try {
            AutoLaporSnapshot.decode(report.autoLaporJson)
        } catch (_: Exception) {
            null
        }
        val snapshot = ReportPreviewSnapshot(
            reportId = report.id,
            reportRevision = report.revision,
            templateId = report.templateId,
            templateSchemaVersion = report.templateSchemaVersion,
            templateContentRevision = report.templateContentRevision,
            templateDefinitionSha256 = report.templateDefinitionSha256,
            canonicalDefinition = canonicalDefinition,
            photoWatermarkConfig = photoWatermarkConfig,
            photoIds = immutableList(photoSnapshot.map { it.id }),
            photoPlacements = placementSnapshot,
            scalarValues = scalarValues,
            reportFieldValues = fieldValueSnapshot,
            autoLaporJson = report.autoLaporJson,
            autoQuality = auto?.quality,
        )
        fun blocked(error: ReportPreviewBlockingError) = ReportPreviewCompilation(
            snapshot = snapshot,
            plan = null,
            warnings = emptyList(),
            blockingError = error,
        )

        if (report.id.isBlank() || report.deleteState != "ACTIVE" || report.title.isBlank() ||
            report.jobDate.isBlank() || report.staffName.isBlank()
        ) {
            return blocked(ReportPreviewBlockingError.REPORT_UNAVAILABLE)
        }
        if (builtInTemplate in BuiltInTemplates.auto) {
            if (auto == null || auto.templateId != report.templateId) {
                return blocked(ReportPreviewBlockingError.TEMPLATE_CONTENT_UNSUPPORTED)
            }
        } else if (report.autoLaporJson.isNotEmpty()) {
            return blocked(ReportPreviewBlockingError.TEMPLATE_CONTENT_UNSUPPORTED)
        }
        if (builtInTemplate == null && pinnedCustomTemplate == null) {
            return blocked(ReportPreviewBlockingError.TEMPLATE_REVISION_UNAVAILABLE)
        }
        if (builtInTemplate != null &&
            (builtInTemplate.schemaVersion != report.templateSchemaVersion ||
                builtInTemplate.sectionHeadings.isEmpty() ||
                builtInTemplate.metadataFields.isEmpty() ||
                builtInTemplate.metadataFields.any { it !in fieldLabels })
        ) {
            return blocked(ReportPreviewBlockingError.TEMPLATE_CONTENT_UNSUPPORTED)
        }
        val customDocument = pinnedCustomTemplate?.document
        val layoutFieldDefinitions = customDocument?.formFields ?: builtInTemplate?.let { template ->
            builtInTemplateDocument(
                template = template,
                scalarValues = scalarValues,
                sampleData = false,
            ).formFields
        }.orEmpty()
        val layoutFieldValues = if (layoutFieldDefinitions.isEmpty()) {
            fieldValueSnapshot
        } else {
            layoutFieldDefinitions.associate { field ->
                field.fieldId to if (field.type == ReportFieldType.REPEATABLE_ROW) {
                    fieldValueSnapshot[field.fieldId].orEmpty()
                } else {
                    ReportFieldValueCodec.displayValue(
                        field,
                        fieldValueSnapshot[field.fieldId].orEmpty(),
                    )
                }
            }
        }
        if (customDocument != null &&
            (customDocument.unknownTokens.isNotEmpty() ||
                customDocument.bodyBlocks.isEmpty() && customDocument.blocks.isEmpty() &&
                customDocument.headerBlocks.isEmpty())
        ) {
            return blocked(ReportPreviewBlockingError.TEMPLATE_CONTENT_UNSUPPORTED)
        }
        val metadataFields = builtInTemplate?.metadataFields ?: customDocument?.scalarTokens.orEmpty()
        if (photoSnapshot.any { photo ->
                photo.reportId != report.id || photo.id.isBlank() || photo.pixelWidth <= 0 ||
                    photo.pixelHeight <= 0 || photo.orientationDegrees !in setOf(0, 90, 180, 270)
            } || photoSnapshot.map { it.id }.toSet().size != photoSnapshot.size
        ) {
            return blocked(ReportPreviewBlockingError.PHOTO_DATA_INVALID)
        }
        val expectedPhotoIds = photoSnapshot.mapTo(linkedSetOf()) { it.id }
        if (photoWatermarkConfig.version != report.photoWatermarkConfigVersion) {
            return blocked(ReportPreviewBlockingError.WATERMARK_CONFIG_INVALID)
        }
        if (placementSnapshot.keys != expectedPhotoIds) {
            return blocked(ReportPreviewBlockingError.PHOTO_DATA_INVALID)
        }

        val warnings = mutableListOf<ReportPreviewWarning>()
        if (photoSnapshot.isEmpty()) {
            warnings += ReportPreviewWarning(
                id = "no-photos",
                code = ReportPreviewWarningCode.NO_PHOTOS,
                message = "Laporan belum memiliki foto. Tambahkan foto dari detail laporan atau terima peringatan ini.",
            )
        }
        // The camera-first flow only asks for a title and optional captions. Blank
        // report metadata is intentional there; integrity and photo warnings still apply.
        val quickReport = auto != null ||
            (report.projectId == "documentation-v1" && report.templateId == "builtin.general")
        if (!quickReport && "LOKASI" in metadataFields && report.locationText.isNullOrBlank()) {
            warnings += ReportPreviewWarning(
                id = "missing-location",
                code = ReportPreviewWarningCode.MISSING_LOCATION,
                message = "Lokasi laporan belum diisi. Periksa detail laporan atau terima peringatan ini.",
            )
        }
        if (!quickReport && "CATATAN" in metadataFields && report.notes.isBlank()) {
            warnings += ReportPreviewWarning(
                id = "missing-report-note",
                code = ReportPreviewWarningCode.MISSING_REPORT_NOTE,
                message = "Catatan laporan belum diisi. Preview membiarkannya kosong.",
            )
        }

        val customPhotoMappings = customDocument?.photoFlowMappings.orEmpty()
        val customPhotoSlots = customDocument?.photoFlowPlaceholders()?.isNotEmpty() == true
        val hasCanvasBlocks = customDocument?.bodyBlocks?.any { it is TemplateBodyBlock.Canvas } == true
        val mappedPhotoCategories = when {
            builtInTemplate != null -> builtInTemplate.photoCategoryIds
            customPhotoMappings.isNotEmpty() -> customPhotoMappings.mapTo(linkedSetOf()) { it.categoryId }
            customPhotoSlots -> setOf("ALL")
            else -> emptySet()
        }
        val allCategories = "ALL" in mappedPhotoCategories
        val unmappedIds = photoSnapshot.filter { photo ->
            !allCategories && photo.categoryId !in mappedPhotoCategories
        }.map { it.id }
        if (unmappedIds.isNotEmpty() && !hasCanvasBlocks) {
            warnings += ReportPreviewWarning(
                id = "unmapped-photos",
                code = ReportPreviewWarningCode.UNMAPPED_PHOTOS,
                message = if (builtInTemplate?.layoutId == "generic") {
                    "${unmappedIds.size} foto belum dipetakan ke kategori template; foto tetap ditampilkan dalam daftar."
                } else {
                    "${unmappedIds.size} foto belum dipetakan ke kategori template; foto tetap ditampilkan di bagian terpisah."
                },
                photoIds = immutableList(unmappedIds),
            )
        }
        val layoutPhotos = try {
            photoSnapshot.map { photo ->
                val placement = placementSnapshot.getValue(photo.id)
                val mapped = allCategories || photo.categoryId in mappedPhotoCategories
                val timestamp = photo.captureTimeUtcEpochMs ?: photo.importedAtEpochMs
                val locationSourceAllowed = when (photo.locationSource) {
                    "DEVICE" -> report.allowDeviceGps
                    "EXIF" -> report.readExifGps
                    else -> false
                }
                val gps = if (report.watermarkGps && locationSourceAllowed &&
                    photo.latitude != null && photo.longitude != null
                ) {
                    String.format(Locale.ROOT, "%.5f, %.5f", photo.latitude, photo.longitude)
                } else {
                    null
                }
                val width = if (photo.orientationDegrees == 90 || photo.orientationDegrees == 270) {
                    photo.pixelHeight
                } else {
                    photo.pixelWidth
                }
                val height = if (photo.orientationDegrees == 90 || photo.orientationDegrees == 270) {
                    photo.pixelWidth
                } else {
                    photo.pixelHeight
                }
                val layoutCategory = when {
                    customDocument?.omitEmptyBuiltInSections == true &&
                        customPhotoMappings.all { it.categoryId == "ALL" } && mapped -> "LIST"
                    customPhotoMappings.isNotEmpty() -> photo.categoryId ?: "UNMAPPED"
                    builtInTemplate != null && builtInTemplate.photoCategoryIds != listOf("ALL") ->
                        photo.categoryId ?: "UNMAPPED"
                    mapped -> "LIST"
                    else -> "UNMAPPED"
                }
                LayoutPhoto(
                    id = photo.id,
                    category = layoutCategory,
                    widthPixels = width,
                    heightPixels = height,
                    caption = photo.caption.orEmpty(),
                    watermarkMetadata = PhotoWatermarkMetadata(
                        date = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date(timestamp)),
                        time = SimpleDateFormat("HH:mm", Locale.ROOT).format(Date(timestamp)),
                        location = report.locationText,
                        gps = gps,
                        staff = report.staffName,
                        job = report.title,
                        note = photoWatermarkConfig.customNote,
                    ),
                    placement = placement,
                    sourceCategoryId = photo.categoryId,
                    pairId = photo.pairId,
                )
            }
        } catch (_: Exception) {
            return blocked(ReportPreviewBlockingError.PHOTO_DATA_INVALID)
        }

        val document = customDocument ?: builtInTemplateDocument(
            template = requireNotNull(builtInTemplate),
            scalarValues = scalarValues,
            includeUnmappedPhotos = unmappedIds.isNotEmpty(),
            sampleData = false,
        )
        val layoutDocument = if (customDocument != null && unmappedIds.isNotEmpty()) {
            val originalBody = customDocument.bodyBlocks.ifEmpty {
                listOf(TemplateBodyBlock.Paragraph(customDocument.blocks))
            }
            customDocument.copy(
                schemaVersion = maxOf(customDocument.schemaVersion, DOCX_PHOTO_MAPPING_SCHEMA_VERSION),
                blocks = customDocument.blocks + TokenBlock.Text("Foto belum terpetakan") + TokenBlock.PhotoList,
                bodyText = customDocument.bodyText + "Foto belum terpetakan",
                bodyBlocks = originalBody + listOf(
                    TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("Foto belum terpetakan"))),
                    TemplateBodyBlock.Paragraph(listOf(TokenBlock.PhotoList)),
                ),
                photoFlowMappings = customDocument.photoFlowMappings + PhotoFlowMapping("ALL"),
            )
        } else {
            document
        }
        val layout = try {
            if (auto != null) LayoutPlanner.composeAutoLapor(
                template = layoutDocument,
                options = auto,
                photos = layoutPhotos,
                scalarValues = scalarValues,
                reportWatermarkOverride = photoWatermarkConfig.rendererConfig(report.watermarkGps),
                frozenWatermarkLines = frozenWatermarkLines,
                preStampedPhotoIds = preStampedPhotoIds,
            ) else LayoutPlanner.create(
                template = layoutDocument,
                photos = layoutPhotos,
                scalarValues = scalarValues,
                reportWatermarkOverride = photoWatermarkConfig.rendererConfig(report.watermarkGps),
                reportFieldValues = layoutFieldValues,
                frozenWatermarkLines = frozenWatermarkLines,
                preStampedPhotoIds = preStampedPhotoIds,
            )
        } catch (comparisonError: PhotoPairValidationException) {
            return blocked(when (comparisonError.issue) {
                PhotoPairIssue.MISSING_REQUIRED -> ReportPreviewBlockingError.PHOTO_PAIR_REQUIRED
                PhotoPairIssue.AMBIGUOUS -> ReportPreviewBlockingError.PHOTO_PAIR_AMBIGUOUS
            })
        } catch (layoutError: LayoutException) {
            android.util.Log.e("FotoLaporLayout", "layout invalid", layoutError)
            return blocked(ReportPreviewBlockingError.LAYOUT_INVALID)
        } catch (_: IllegalArgumentException) {
            return blocked(ReportPreviewBlockingError.LAYOUT_INVALID)
        }
        if (layout.comparisonOverflowPhotoIds.isNotEmpty()) {
            val photoIds = layout.comparisonOverflowPhotoIds
            warnings += ReportPreviewWarning(
                id = "comparison-overflow",
                code = ReportPreviewWarningCode.COMPARISON_OVERFLOW,
                message = if (auto != null) {
                    "${photoIds.size} foto belum berpasangan. Periksa pasangan atau tampilkan sebagai foto tambahan."
                } else {
                    "${photoIds.size} foto tidak masuk ke satu pasangan. Foto tetap ditampilkan di bagian Foto Tambahan Perbandingan."
                },
                photoIds = immutableList(photoIds),
            )
        }
        if (layout.unplacedPhotoIds.isNotEmpty()) {
            // R02: photos the layout could not place in any slot must be surfaced by
            // exact identity, never silently dropped. Category-based warnings above
            // cannot see canvas-placed photos, so ground truth comes from the plan.
            val covered = (if (hasCanvasBlocks) emptySet() else unmappedIds.toSet()) +
                layout.comparisonOverflowPhotoIds.toSet()
            val uncovered = layout.unplacedPhotoIds.filter { it !in covered }
            if (uncovered.isNotEmpty()) {
                warnings += ReportPreviewWarning(
                    id = "unallocated-photos",
                    code = ReportPreviewWarningCode.UNMAPPED_PHOTOS,
                    message = "${uncovered.size} foto tidak masuk ke slot template mana pun dan tidak ikut ke PDF. " +
                        "Periksa kategori foto atau tambahkan blok foto yang sesuai.",
                    photoIds = immutableList(uncovered),
                )
            }
        }
        val broken = photoSnapshot.map { it.id }.filter { evidenceStates[it] == "BROKEN" }
        if (broken.isNotEmpty()) {
            warnings += ReportPreviewWarning(
                id = "evidence-broken",
                code = ReportPreviewWarningCode.EVIDENCE_PENDING,
                message = "Salinan tersegel hilang atau berubah. Periksa foto sebelum ekspor.",
                photoIds = immutableList(broken),
            )
        }
        val redacted = photoSnapshot.map { it.id }.filter {
            evidenceStates[it] == "GPS_REVOKED" || evidenceStates[it] == "GPS_HIDDEN"
        }
        if (redacted.isNotEmpty()) {
            warnings += ReportPreviewWarning(
                id = "evidence-redacted",
                code = ReportPreviewWarningCode.EVIDENCE_PENDING,
                message = "Koordinat disembunyikan. Salinan tanpa koordinat bukan bukti tersegel.",
                photoIds = immutableList(redacted),
            )
        }
        val pendingEvidenceIds = photoSnapshot.map { it.id }.filter {
            evidenceStates[it] == "PENDING" || evidenceStates[it] == "FAILED"
        }
        if (pendingEvidenceIds.isNotEmpty()) {
            warnings += ReportPreviewWarning(
                id = "evidence-pending",
                code = ReportPreviewWarningCode.EVIDENCE_PENDING,
                message = "${pendingEvidenceIds.size} foto belum selesai disegel bukti. " +
                    "PDF tetap dibuat, tetapi belum lengkap sebagai bukti.",
                photoIds = immutableList(pendingEvidenceIds),
            )
        }
        return ReportPreviewCompilation(
            snapshot = snapshot,
            plan = immutablePlan(layout),
            warnings = immutableList(warnings),
        )
    }

    private fun immutablePlan(plan: LayoutPlan): LayoutPlan = plan.copy(
        pages = immutableList(plan.pages.map { page ->
            page.copy(elements = immutableList(page.elements.map { element ->
                if (element is LayoutElement.Photo) {
                    element.copy(watermarkLines = immutableList(element.watermarkLines))
                } else {
                    element
                }
            }))
        }),
        comparisonOverflowPhotoIds = immutableList(plan.comparisonOverflowPhotoIds),
    )

    private fun <T> immutableList(values: List<T>): List<T> =
        Collections.unmodifiableList(ArrayList(values))

    private fun <K, V> immutableMap(values: Map<K, V>): Map<K, V> =
        Collections.unmodifiableMap(LinkedHashMap(values))
}
