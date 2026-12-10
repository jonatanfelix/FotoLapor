package com.fotolapor.poc.template

import com.fotolapor.poc.docx.PhotoFlowCategories
import com.fotolapor.poc.docx.ReportFieldType
import com.fotolapor.poc.docx.TemplateDocument
import com.fotolapor.poc.docx.TemplateFieldOption
import com.fotolapor.poc.docx.TemplatePhotoCategory
import java.util.UUID

internal enum class QuickTemplatePhotoMode {
    GENERAL,
    BEFORE_AFTER,
    BY_AREA,
    TIMELINE,
}

internal data class QuickTemplatePhotoArea(
    val categoryId: String = "area-${UUID.randomUUID()}",
    val label: String,
)

internal data class QuickTemplateFieldDraft(
    val id: String = UUID.randomUUID().toString(),
    val label: String = "",
    val type: ReportFieldType = ReportFieldType.SHORT_TEXT,
    val options: List<String> = emptyList(),
    val required: Boolean = false,
)
internal data class QuickTemplateDraft(
    val documentTitle: String = "LAPORAN INSPEKSI GUDANG",
    val includeDate: Boolean = true,
    val includeStaff: Boolean = true,
    val includeLocation: Boolean = true,
    val customFields: List<QuickTemplateFieldDraft> = listOf(
        QuickTemplateFieldDraft(label = "Kondisi area"),
    ),
    val includeChecklist: Boolean = false,
    val checklistFieldId: String = UUID.randomUUID().toString(),
    val checklistLabel: String = "Pemeriksaan",
    val checklistItems: List<String> = listOf("Kebersihan", "Keamanan", "Kondisi Rak"),
    val photoColumns: Int = 2,
    val photoLabel: String = "Foto Dokumentasi",
    val showPhotoLabel: Boolean = true,
    val photoMode: QuickTemplatePhotoMode = QuickTemplatePhotoMode.GENERAL,
    val photoAreas: List<QuickTemplatePhotoArea> = emptyList(),
    val orientation: CustomTemplatePageOrientation = CustomTemplatePageOrientation.PORTRAIT,
    val logo: com.fotolapor.poc.docx.TemplateImage? = null,
    val companyInfo: String = "",
    val checklistResponseMode: com.fotolapor.poc.docx.ChecklistResponseMode =
        com.fotolapor.poc.docx.ChecklistResponseMode.CHECKMARK,
)

internal object QuickTemplateSchemaCompiler {
    fun createBlocks(draft: QuickTemplateDraft): List<CustomTemplateBlock> = buildList {
        if (draft.logo != null) {
            add(CustomTemplateBlock(id = "quick-logo", kind = CustomTemplateBlockKind.LOGO))
        }
        val title = draft.documentTitle.trim()
        require(title.isNotEmpty()) { "Judul dokumen wajib diisi." }
        val fieldIds = draft.customFields.map { it.id }
        require(fieldIds.all(String::isNotBlank) && fieldIds.distinct().size == fieldIds.size) {
            "Setiap informasi harus memiliki ID field yang berbeda."
        }
        if (draft.includeChecklist) {
            require(draft.checklistFieldId.isNotBlank() && draft.checklistFieldId !in fieldIds) {
                "Setiap informasi harus memiliki ID field yang berbeda."
            }
        }
        add(CustomTemplateBlock("quick-header", CustomTemplateBlockKind.HEADER, content = "{{JUDUL}}"))
        if (draft.includeDate) add(
            CustomTemplateBlock("quick-date", CustomTemplateBlockKind.FIELD, fieldName = "TANGGAL", fieldLabel = "Tanggal"),
        )
        if (draft.includeStaff) add(
            CustomTemplateBlock("quick-staff", CustomTemplateBlockKind.FIELD, fieldName = "PETUGAS", fieldLabel = "Petugas"),
        )
        if (draft.includeLocation) add(
            CustomTemplateBlock("quick-location", CustomTemplateBlockKind.FIELD, fieldName = "LOKASI", fieldLabel = "Lokasi"),
        )
        draft.customFields.forEach { field ->
            require(field.label.isNotBlank()) { "Nama informasi tambahan wajib diisi." }
            val optionBased = field.type == ReportFieldType.SINGLE_CHOICE ||
                field.type == ReportFieldType.MULTIPLE_CHOICE ||
                field.type == ReportFieldType.REPEATABLE_ROW
            val options = if (optionBased) {
                val choices = field.options.mapIndexed { index, label ->
                    TemplateFieldOption("choice-${index + 1}", label.trim())
                }
                val minimum = 2
                val maximum = if (field.type == ReportFieldType.REPEATABLE_ROW) 8 else Int.MAX_VALUE
                require(choices.size in minimum..maximum && choices.all { it.label.isNotEmpty() }) {
                    if (field.type == ReportFieldType.REPEATABLE_ROW) {
                        "Tambahkan 2–8 nama kolom tabel."
                    } else {
                        "Tambahkan minimal dua pilihan yang tidak kosong."
                    }
                }
                require(choices.map { it.label.lowercase() }.distinct().size == choices.size) {
                    "Setiap pilihan atau kolom harus berbeda."
                }
                choices
            } else {
                emptyList()
            }
            add(
                CustomTemplateBlock(
                    id = "quick-custom-${field.id}",
                    kind = CustomTemplateBlockKind.CUSTOM_FIELD,
                    fieldId = field.id,
                    fieldLabel = field.label.trim(),
                    fieldType = field.type,
                    fieldOptions = options,
                    fieldRequired = field.required,
                ),
            )
        }
        if (draft.includeChecklist) {
            require(draft.checklistLabel.isNotBlank()) { "Nama checklist wajib diisi." }
            val options = draft.checklistItems.mapIndexed { index, label ->
                TemplateFieldOption("check-${index + 1}", label.trim())
            }
            require(options.isNotEmpty() && options.all { it.label.isNotEmpty() }) {
                "Tambahkan minimal satu nama pemeriksaan yang tidak kosong."
            }
            add(
                CustomTemplateBlock(
                    id = "quick-checklist-${draft.checklistFieldId}",
                    kind = CustomTemplateBlockKind.CUSTOM_FIELD,
                    fieldId = draft.checklistFieldId,
                    fieldLabel = draft.checklistLabel.trim(),
                    fieldType = ReportFieldType.CHECKLIST,
                    fieldOptions = options,
                    checklistResponseMode = draft.checklistResponseMode,
                ),
            )
        }
        require(draft.photoColumns in 1..4) { "Pilih layout foto dengan 1–4 kolom." }
        when (draft.photoMode) {
            QuickTemplatePhotoMode.GENERAL -> {
                val label = draft.photoLabel.trim()
                require(!draft.showPhotoLabel || label.isNotEmpty()) {
                    "Isi label nama foto atau matikan judul foto."
                }
                add(
                    CustomTemplateBlock(
                        id = "quick-photo-grid",
                        kind = CustomTemplateBlockKind.PHOTO_GRID,
                        columns = draft.photoColumns,
                        photoCategoryId = "ALL",
                        fieldLabel = label,
                        showTitle = draft.showPhotoLabel,
                    ),
                )
            }
            QuickTemplatePhotoMode.BEFORE_AFTER -> {
                add(
                    CustomTemplateBlock(
                        id = "quick-photo-pair",
                        kind = CustomTemplateBlockKind.PHOTO_PAIR,
                        showTitle = false,
                    ),
                )
            }
            QuickTemplatePhotoMode.TIMELINE -> {
                add(
                    CustomTemplateBlock(
                        id = "quick-photo-timeline",
                        kind = CustomTemplateBlockKind.PHOTO_TIMELINE,
                        columns = draft.photoColumns,
                        photoCategoryId = "ALL",
                        showTitle = false,
                    ),
                )
            }
            QuickTemplatePhotoMode.BY_AREA -> {
                val categories = draft.photoAreas.map { area ->
                    TemplatePhotoCategory(area.categoryId, area.label.trim())
                }
                require(PhotoFlowCategories.isValidCustom(categories)) {
                    "Tambahkan 1–8 area foto dengan nama berbeda."
                }
                draft.photoAreas.forEachIndexed { index, area ->
                    val label = area.label.trim()
                    add(
                        CustomTemplateBlock(
                            id = "quick-photo-area-label-$index",
                            kind = CustomTemplateBlockKind.TEXT,
                            content = label,
                        ),
                    )
                    add(
                        CustomTemplateBlock(
                            id = "quick-photo-area-grid-$index",
                            kind = CustomTemplateBlockKind.PHOTO_GRID,
                            columns = draft.photoColumns,
                            photoCategoryId = area.categoryId,
                            photoCategoryLabel = label,
                            showTitle = false,
                        ),
                    )
                }
            }
        }
        add(
            CustomTemplateBlock(
                id = "quick-notes",
                kind = CustomTemplateBlockKind.NOTES,
                fieldName = "CATATAN",
                fieldLabel = "Catatan",
            ),
        )
        draft.companyInfo.trim().takeIf(String::isNotEmpty)?.let { companyInfo ->
            add(
                CustomTemplateBlock(
                    id = "quick-company-info",
                    kind = CustomTemplateBlockKind.COMPANY_FOOTER,
                    content = companyInfo,
                ),
            )
        }
    }

    fun createDocument(draft: QuickTemplateDraft): TemplateDocument =
        CustomTemplateDocumentFactory.create(
            blocks = createBlocks(draft),
            logo = draft.logo,
            orientation = draft.orientation,
            modernDesign = true,
        )
}

