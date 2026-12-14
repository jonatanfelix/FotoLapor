package com.fotolapor.poc.report.data

import com.fotolapor.poc.watermark.StampDesign

// Saved watermarks use UUIDs; a versioned, disjoint key identifies a built-in recipe.
// A job always freezes the resolved config, never a live link to this catalog.
private const val STAMP_KEY = "work.stamp.v1:"
internal fun StampDesign.workKey(): String {
    require(this != StampDesign.LEGACY)
    return STAMP_KEY + name
}

internal fun String.workDesign(): StampDesign? {
    if (!startsWith(STAMP_KEY)) return null
    return requireNotNull(StampDesign.entries.firstOrNull { it != StampDesign.LEGACY && it.name == removePrefix(STAMP_KEY) }) {
        "Desain watermark tidak tersedia. Pilih lagi di pengaturan preset."
    }
}

private fun steps(first: String, work: String, last: String) =
    linkedMapOf("BEFORE" to first, "PROCESS" to work, "AFTER" to last)

private fun comparison(first: String, last: String) =
    linkedMapOf("BEFORE" to first, "AFTER" to last)

private fun recipe(
    id: String, name: String, stamp: StampDesign?, designId: String, grid: ReportGrid,
    stages: Map<String, String>, captions: String, title: String = name,
    useProfile: Boolean = true,
): AutoLaporPreset {
    val design = ReportDesignCatalog.all.single { it.id == designId }
    val base = AutoLaporSnapshot(templateId = design.templateId, stages = stages)
    return AutoLaporPreset(
        id = id, name = name, title = title, options = ReportDesignCatalog.apply(base, design, grid),
        useProfile = useProfile, watermarkId = stamp?.workKey().orEmpty(),
        suggestions = captions.split(" | ").joinToString("\n"),
    ).normalized()
}

/**
 * Jobs, not document templates. Keep the original four IDs for old preferences and saved overrides.
 * Those four still follow camera settings. Captions are optional subjects, not recorded facts.
 * No photo, customer, GPS consent, logo, operator, prior status or result is stored here.
 */
internal val WORK_PRESETS: List<AutoLaporPreset> by lazy {
    listOf(
        recipe("general", "Dokumentasi Umum", null, "doc.classic", ReportGrid.FOUR,
            GENERAL_STAGES, "Gambaran umum | Detail objek | Catatan lapangan", title = "Dokumentasi"),
        recipe("service", "Servis / Maintenance", null, "doc.story", ReportGrid.STACKED,
            SERVICE_STAGES, "Kondisi awal | Bagian yang diperiksa | Tindakan | Kondisi akhir", title = "Servis"),
        recipe("pair", "Before & After", null, "pair.side", ReportGrid.PAIR_1,
            PAIR_STAGES, "Sudut pengambilan | Kondisi awal | Kondisi pembanding", title = "Sebelum dan sesudah"),
        recipe("inspection", "Inspeksi Lokasi", null, "inspect.overview", ReportGrid.STACKED,
            INSPECTION_STAGES, "Area pemeriksaan | Titik temuan | Rincian kondisi | Tindak lanjut", title = "Inspeksi"),

        recipe("daily", "Dokumentasi Harian", StampDesign.CLOCK, "doc.editorial", ReportGrid.FOUR,
            steps("Awal hari", "Aktivitas", "Akhir hari"),
            "Kondisi awal hari | Aktivitas utama | Kendala di lapangan | Catatan akhir hari"),
        recipe("ac-service", "Servis AC", StampDesign.STAGE, "doc.story", ReportGrid.STACKED,
            steps("Kondisi unit", "Perawatan", "Pemeriksaan akhir"),
            "Unit dalam | Unit luar | Kondisi filter | Sirip dan koil | Saluran pembuangan | Pengujian unit"),
        recipe("ac-install", "Instalasi AC", StampDesign.FIELD, "doc.classic", ReportGrid.FOUR,
            steps("Lokasi awal", "Pemasangan", "Hasil instalasi"),
            "Titik pemasangan | Dudukan unit | Jalur pipa | Jalur pembuangan | Posisi akhir unit"),
        recipe("printer", "Servis Printer", StampDesign.TECHNICAL, "inspect.action", ReportGrid.STACKED,
            steps("Kondisi mesin", "Perbaikan", "Uji cetak"),
            "Model dan identitas mesin | Jalur kertas | Pola uji awal | Bagian yang diperiksa | Pola uji ulang"),
        recipe("machine", "Maintenance Mesin", StampDesign.PANEL, "inspect.findings", ReportGrid.FOUR,
            steps("Kondisi mesin", "Tindakan", "Pengujian"),
            "Identitas aset | Komponen yang diperiksa | Indikator mesin | Detail tindakan | Catatan uji fungsi"),
        recipe("electrical", "Teknisi Elektrikal", StampDesign.INSPECTION, "inspect.detail", ReportGrid.SINGLE,
            steps("Panel", "Temuan", "Pekerjaan"),
            "Kode panel | Label rangkaian | Titik pemeriksaan | Detail temuan | Dokumentasi tindakan"),
        recipe("network", "Instalasi Jaringan", StampDesign.STRIP, "doc.contact", ReportGrid.SIX,
            steps("Perangkat", "Jalur kabel", "Titik akhir"),
            "Posisi perangkat | Label port | Jalur kabel | Titik terminasi | Catatan pengujian"),
        recipe("cctv", "Instalasi CCTV", StampDesign.CORNER, "doc.story", ReportGrid.SIDE_BY_SIDE,
            steps("Lokasi kamera", "Pemasangan", "Sudut pandang"),
            "Kode kamera | Titik pemasangan | Arah kamera | Bidang pandang | Area yang perlu ditinjau"),
        recipe("cleaning", "Cleaning Service", StampDesign.MINIMAL, "pair.multi", ReportGrid.PAIR_3,
            comparison("Sebelum dibersihkan", "Sesudah dibersihkan"),
            "Nama area | Lantai | Permukaan | Sudut ruangan | Detail pembanding"),
        recipe("renovation", "Renovasi", StampDesign.SPLIT, "pair.notes", ReportGrid.PAIR_2,
            steps("Sebelum", "Progres", "Sesudah"),
            "Area renovasi | Kondisi awal | Detail pengerjaan | Perbandingan sudut yang sama"),
        recipe("construction", "Progres Konstruksi", StampDesign.LOCATION, "doc.contact", ReportGrid.EIGHT,
            steps("Area kerja", "Tahap pekerjaan", "Tinjauan progres"),
            "Zona dan titik kerja | Material | Detail tahap | Hambatan | Catatan progres"),
        recipe("property", "Inspeksi Properti", StampDesign.VERTICAL, "inspect.site", ReportGrid.FOUR,
            steps("Ruangan", "Kondisi", "Detail temuan"),
            "Nama ruangan | Dinding dan plafon | Lantai | Pintu dan jendela | Detail permukaan"),
        recipe("vehicle", "Inspeksi Kendaraan", StampDesign.INSPECTION, "inspect.conditions", ReportGrid.SIX,
            steps("Eksterior", "Interior", "Temuan"),
            "Tampak kendaraan | Ban dan pelek | Lampu dan kaca | Kabin | Panel indikator | Detail temuan"),
        recipe("damage", "Dokumentasi Kerusakan", StampDesign.EVIDENCE, "inspect.detail", ReportGrid.SINGLE,
            steps("Objek", "Titik kerusakan", "Detail kerusakan"),
            "Gambaran objek | Letak bagian | Acuan ukuran | Tampak dekat | Sudut lain", useProfile = false),
        recipe("handover", "Serah Terima Barang", StampDesign.COMPANY, "doc.corporate", ReportGrid.FOUR,
            steps("Barang", "Kondisi", "Serah terima"),
            "Jenis dan jumlah barang | Kelengkapan | Kondisi kemasan | Dokumentasi penyerahan"),
        recipe("delivery", "Bukti Pengiriman", StampDesign.LOCATION, "doc.full", ReportGrid.SINGLE,
            comparison("Kondisi paket", "Titik penyerahan"),
            "Kemasan paket | Kondisi segel | Posisi paket | Patokan lokasi", useProfile = false),
        recipe("visit", "Kunjungan Pelanggan", StampDesign.EDITORIAL, "doc.corporate", ReportGrid.STACKED,
            steps("Lokasi kunjungan", "Aktivitas", "Catatan kunjungan"),
            "Area kunjungan | Tujuan kunjungan | Detail aktivitas | Hal yang perlu ditindaklanjuti"),
    )
}

/** Overlay old edits by stable ID, never by translated name or list position. */
internal fun workPresetsWith(saved: List<AutoLaporPresetRow>): List<AutoLaporPreset> {
    if (saved.isEmpty()) return WORK_PRESETS
    val remaining = saved.associateByTo(linkedMapOf()) { it.id }
    return WORK_PRESETS.map { remaining.remove(it.id)?.asPreset() ?: it } + remaining.values.map { it.asPreset() }
}
