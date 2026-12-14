package com.fotolapor.poc.report

import java.security.MessageDigest
import com.fotolapor.poc.watermark.PhotoWatermarkConfig

data class BuiltInTemplate(
    val id: String,
    val name: String,
    val purpose: String,
    val schemaVersion: Int,
    val contentRevision: Int,
    val canonicalDefinition: String,
    val sha256: String,
    val layoutId: String = "generic",
    val photoCategoryIds: List<String> = listOf("ALL"),
    val photoWatermarkDefaults: PhotoWatermarkConfig = PhotoWatermarkConfig(),
    val sectionHeadings: List<String> = emptyList(),
    val metadataFields: List<String> = listOf("JUDUL", "TANGGAL", "PETUGAS", "LOKASI", "CATATAN"),
)

object BuiltInTemplates {
    private val allCategories = listOf("ALL")
    private val metadataFields = listOf("JUDUL", "TANGGAL", "PETUGAS", "LOKASI", "CATATAN")
    private val acCategories = listOf("BEFORE", "PROCESS", "AFTER")
    private val acSections = listOf("PEMERIKSAAN AC", "Keluhan", "Pemeriksaan", "Tindakan", "Hasil")

    private fun template(
        id: String,
        name: String,
        purpose: String,
        sections: List<String>,
        photoCategoryIds: List<String> = allCategories,
        contentRevision: Int = 1,
        layoutId: String = "generic",
    ): BuiltInTemplate {
        val blocks = sections.joinToString(",") {
            "{\"type\":\"paragraph\",\"runs\":[{\"text\":\"$it\",\"style\":\"body\"}]}"
        }
        val categories = photoCategoryIds.joinToString(",") { "\"$it\"" }
        val metadata = metadataFields.joinToString(",") { "\"$it\"" }
        val layout = if (layoutId == "generic") "" else ",\"layoutId\":\"$layoutId\""
        val definition = "{\"blocks\":[$blocks,{\"type\":\"photoFlow\",\"mode\":\"LIST\",\"categoryIds\":[$categories],\"columns\":1}],\"id\":\"$id\",\"metadataFields\":[$metadata],\"name\":\"$name\",\"page\":{\"marginsPt\":[36,36,36,42],\"orientation\":\"PORTRAIT\",\"size\":\"A4\"},\"schemaVersion\":1,\"sourceKind\":\"BUILT_IN\"$layout}"
        return BuiltInTemplate(
            id = id,
            name = name,
            purpose = purpose,
            schemaVersion = 1,
            contentRevision = contentRevision,
            canonicalDefinition = definition,
            sha256 = sha256(definition),
            layoutId = layoutId,
            photoCategoryIds = photoCategoryIds.toList(),
            photoWatermarkDefaults = PhotoWatermarkConfig(includeTime = true),
            sectionHeadings = sections.toList(),
            metadataFields = metadataFields.toList(),
        )
    }

    private val salesSections = listOf("KUNJUNGAN", "Tujuan", "Hasil", "Tindak lanjut")
    private val cleaningSections = listOf("PEKERJAAN KEBERSIHAN", "Area", "Kegiatan", "Kondisi akhir")
    private val maintenanceSections = listOf("PEMELIHARAAN", "Aset", "Kondisi", "Tindakan", "Status")
    private val installationSections = listOf("INSTALASI PERANGKAT", "Perangkat", "Lokasi pemasangan", "Pengujian", "Hasil")
    private val generalSections = listOf("DOKUMENTASI UMUM", "Kegiatan", "Catatan")
    private val progressSections = listOf("PROGRES PROYEK", "Pekerjaan", "Capaian", "Kendala", "Tindak lanjut")
    private val inspectionSections = listOf("INSPEKSI LOKASI", "Area", "Temuan", "Tindakan yang diperlukan")
    private val legacySales = template("builtin.sales", "Kunjungan Sales", "Catat kunjungan pelanggan", salesSections)
    private val legacyAcRevision1 = template(
        "builtin.ac", "Teknisi AC", "Dokumentasikan pemeriksaan dan servis AC", acSections,
    )
    private val legacyAcRevision2 = template(
        "builtin.ac", "Teknisi AC", "Dokumentasikan pemeriksaan dan servis AC", acSections,
        photoCategoryIds = acCategories,
        contentRevision = 2,
    )
    private val legacyProgress = template(
        "builtin.progress", "Progres Proyek", "Catat perkembangan pekerjaan", progressSections,
    )
    private val legacyInspection = template(
        "builtin.inspection", "Inspeksi Lokasi", "Dokumentasikan kondisi lokasi", inspectionSections,
    )

    // The IDs and definitions in this list remain immutable: existing reports resolve by SHA.
    private val preEditorial = listOf(
        template(
            "builtin.sales", "Kunjungan Sales", "Catat kunjungan pelanggan", salesSections,
            contentRevision = 3, layoutId = "sales-v3",
        ),
        template(
            "builtin.ac", "Teknisi AC", "Dokumentasikan pemeriksaan dan servis AC", acSections,
            photoCategoryIds = acCategories, contentRevision = 3, layoutId = "ac-service-v2",
        ),
        template(
            "builtin.progress", "Progres Proyek", "Catat perkembangan pekerjaan", progressSections,
            contentRevision = 2, layoutId = "construction-progress-v2",
        ),
        template(
            "builtin.inspection", "Inspeksi Lokasi", "Dokumentasikan kondisi lokasi", inspectionSections,
            contentRevision = 3, layoutId = "warehouse-inspection-v3",
        ),
        template(
            "builtin.cleaning", "Cleaning Service", "Catat pekerjaan kebersihan",
            cleaningSections, photoCategoryIds = listOf("BEFORE", "AFTER"),
            contentRevision = 3, layoutId = "cleaning-v3",
        ),
        template(
            "builtin.maintenance", "Maintenance", "Dokumentasikan pemeliharaan",
            maintenanceSections, contentRevision = 3, layoutId = "maintenance-v3",
        ),
        template(
            "builtin.installation", "Instalasi Perangkat", "Catat pemasangan perangkat",
            installationSections, contentRevision = 3, layoutId = "installation-v3",
        ),
        template(
            "builtin.general", "Dokumentasi Umum", "Dokumentasikan pekerjaan lapangan",
            generalSections, contentRevision = 4, layoutId = "general-v4",
        ),
    )

    private val legacyCleaning = template(
        "builtin.cleaning", "Cleaning Service", "Catat pekerjaan kebersihan", cleaningSections,
    )
    private val legacyMaintenance = template(
        "builtin.maintenance", "Maintenance", "Dokumentasikan pemeliharaan", maintenanceSections,
    )
    private val legacyInstallation = template(
        "builtin.installation", "Instalasi Perangkat", "Catat pemasangan perangkat", installationSections,
    )
    private val legacyGeneral = template(
        "builtin.general", "Dokumentasi Umum", "Dokumentasikan pekerjaan lapangan", generalSections,
    )
    private val legacyCleaningV2 = template(
        "builtin.cleaning", "Cleaning Service", "Catat pekerjaan kebersihan",
        cleaningSections, photoCategoryIds = listOf("BEFORE", "AFTER"),
        contentRevision = 2, layoutId = "cleaning-v2",
    )
    private val legacyInstallationV2 = template(
        "builtin.installation", "Instalasi Perangkat", "Catat pemasangan perangkat",
        installationSections, contentRevision = 2, layoutId = "installation-v2",
    )
    private val legacyGeneralV2 = template(
        "builtin.general", "Dokumentasi Umum", "Dokumentasikan pekerjaan lapangan",
        generalSections, contentRevision = 2, layoutId = "general-v2",
    )

    // Keep the original constructors, layout IDs and hashes for reports pinned before
    // the caption/metadata update. Only a new report selects the redesigned layout.
    private val legacySalesV2 = template(
        "builtin.sales", "Kunjungan Sales", "Catat kunjungan pelanggan", salesSections,
        contentRevision = 2, layoutId = "sales-v2",
    )
    private val legacyInspectionV2 = template(
        "builtin.inspection", "Inspeksi Lokasi", "Dokumentasikan kondisi lokasi", inspectionSections,
        contentRevision = 2, layoutId = "warehouse-inspection-v2",
    )
    private val legacyMaintenanceV2 = template(
        "builtin.maintenance", "Maintenance", "Dokumentasikan pemeliharaan",
        maintenanceSections, contentRevision = 2, layoutId = "maintenance-v2",
    )
    private val legacyGeneralV3 = template(
        "builtin.general", "Dokumentasi Umum", "Dokumentasikan pekerjaan lapangan",
        generalSections, contentRevision = 3, layoutId = "general-v3",
    )

    val all = preEditorial.map { previous ->
        val design = com.fotolapor.poc.layout.EditorialDesign.entries.single {
            it.baseLayout == previous.layoutId
        }
        template(
            previous.id, previous.name, previous.purpose, previous.sectionHeadings,
            previous.photoCategoryIds, previous.contentRevision + 1, design.layoutId,
        )
    }

    // Session-only pins share the existing preview, export and revision checks.
    // Keep them out of the Studio catalog: a new session also needs a frozen
    // branding/layout snapshot, which an ordinary catalog draft cannot supply.
    val auto = listOf(
        template(
            "builtin.auto.work", "Dokumentasi pekerjaan", "Foto sesuai urutan tahap pekerjaan",
            listOf("DOKUMENTASI PEKERJAAN", "Tahap", "Catatan"),
            photoCategoryIds = acCategories, layoutId = "auto-work-v1",
        ),
        template(
            "builtin.auto.pair", "Sebelum & sesudah", "Bandingkan dua foto yang sudah dipasangkan",
            listOf("PERBANDINGAN", "Sebelum", "Sesudah", "Foto tambahan", "Catatan"),
            photoCategoryIds = acCategories, layoutId = "auto-pair-v1",
        ),
        template(
            "builtin.auto.inspection", "Inspeksi lokasi", "Foto inspeksi, temuan dan tindakan",
            listOf("INSPEKSI LOKASI", "Dokumentasi", "Temuan", "Tindakan", "Catatan"),
            photoCategoryIds = acCategories, layoutId = "auto-inspection-v1",
        ),
    )

    val allRevisions = all + auto + preEditorial + listOf(
        legacySalesV2,
        legacyInspectionV2,
        legacyMaintenanceV2,
        legacyGeneralV3,
        legacyCleaning,
        legacyMaintenance,
        legacyInstallation,
        legacyGeneral,
        legacySales,
        legacyAcRevision1,
        legacyAcRevision2,
        legacyProgress,
        legacyInspection,
        legacyCleaningV2,
        legacyInstallationV2,
        legacyGeneralV2,
    )

    fun resolve(templateId: String, contentRevision: Int, definitionSha256: String): BuiltInTemplate? =
        allRevisions.firstOrNull {
            it.id == templateId && it.contentRevision == contentRevision && it.sha256 == definitionSha256
        }

    fun sha256(canonicalDefinition: String): String = MessageDigest.getInstance("SHA-256")
        .digest(canonicalDefinition.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
}
