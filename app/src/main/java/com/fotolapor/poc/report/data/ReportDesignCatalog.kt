package com.fotolapor.poc.report.data

/**
 * Storage names are stable, count is a maximum, never a licence to scale text away.
 * A comparison's count always refers to photographic evidence, not to the number of pairs.
 */
internal enum class ReportGrid(
    val label: String,
    val count: Int,
    val columns: Int,
    val recommendation: String = "",
) {
    SINGLE("1 foto", 1, 1),
    STACKED("2 vertikal", 2, 1, "Dua foto bertumpuk. Cocok untuk foto mendatar."),
    SIDE_BY_SIDE("2 horizontal", 2, 2, "Dua foto berdampingan. Cocok untuk foto tegak."),
    FOUR("2 × 2", 4, 2),
    SIX("2 × 3", 6, 2, "Gunakan A4 tegak. Catatan panjang dapat berlanjut ke halaman berikutnya."),
    EIGHT("2 × 4", 8, 2, "Pilih A4 tegak untuk delapan foto. Foto dapat dipindah bila ruang terlalu sempit."),
    NINE("3 × 3", 9, 3, "Foto kecil. Periksa keterbacaan cap di Preview."),
    TWELVE("3 × 4", 12, 3, "Gunakan A4 tegak. Catatan panjang bisa berlanjut di halaman berikutnya."),
    SIXTEEN("4 × 4", 16, 4, "Foto kecil. Gunakan A4 tegak dan mode Padat; periksa cap di Preview."),
    PAIR_1("1 pasang", 2, 2),
    PAIR_2("2 pasang", 4, 2),
    PAIR_3("3 pasang", 6, 2, "Disarankan A4 tegak. Setiap pasangan tetap satu baris."),
    PAIR_4("4 pasang", 8, 2, "Dua kolom, empat baris pada A4 tegak. Pasangan tidak dipisah."),
    PAIR_6("4 × 3 · 6 pasang", 12, 4, "Dua pasangan per baris. Periksa cap dan keterangan di Preview."),
    PAIR_8("4 × 4 · 8 pasang", 16, 4, "Dua pasangan per baris. Untuk foto kecil, pilih Padat dan periksa Preview.");

    val rows get() = count / columns
}

internal data class ReportDesign(
    val id: String,
    val templateId: String,
    val name: String,
    val summary: String,
    val defaultGrid: ReportGrid,
) {
    val grids: List<ReportGrid> get() = if (templateId == PAIR_FORMAT) pairGrids else photoGrids
    companion object {
        private val photoGrids = ReportGrid.entries.filterNot { it.name.startsWith("PAIR_") }
        private val pairGrids = ReportGrid.entries.filter { it.name.startsWith("PAIR_") }
    }
}

/** The family owns data semantics. Design, grid, and orientation are independent choices. */
internal object ReportDesignCatalog {
    val all = listOf(
        ReportDesign("doc.full", WORK_FORMAT, "Fokus Foto", "Judul ringkas dan foto dominan untuk bukti utama.", ReportGrid.SINGLE),
        ReportDesign("doc.classic", WORK_FORMAT, "Dokumentasi Klasik", "Nomor foto, tahap dan keterangan dalam kartu berurutan.", ReportGrid.FOUR),
        ReportDesign("doc.story", WORK_FORMAT, "Cerita Lapangan", "Foto dan catatan berdampingan untuk menjelaskan proses.", ReportGrid.STACKED),
        ReportDesign("doc.contact", WORK_FORMAT, "Indeks Foto", "Kontak foto berindeks ringkas untuk memindai banyak titik.", ReportGrid.EIGHT),
        ReportDesign("doc.corporate", WORK_FORMAT, "Lembar Perusahaan", "Kop identitas, logo dan ruang keterangan untuk serah terima.", ReportGrid.FOUR),
        ReportDesign("doc.editorial", WORK_FORMAT, "Jurnal Visual", "Nomor rubrik besar dan pembuka asimetris ala majalah.", ReportGrid.SIDE_BY_SIDE),

        ReportDesign("pair.large", PAIR_FORMAT, "Perbandingan Besar", "Sepasang bukti dominan dengan keterangan terpusat.", ReportGrid.PAIR_1),
        ReportDesign("pair.side", PAIR_FORMAT, "Berdampingan", "Dua kolom berlabel tetap dengan nomor pasangan.", ReportGrid.PAIR_2),
        ReportDesign("pair.vertical", PAIR_FORMAT, "Atas & Bawah", "Satu pasang bertumpuk; beberapa pasang memakai baris berdampingan.", ReportGrid.PAIR_1),
        ReportDesign("pair.multi", PAIR_FORMAT, "Indeks Pasangan", "Baris per lokasi dengan nomor urut di sisi kiri.", ReportGrid.PAIR_4),
        ReportDesign("pair.notes", PAIR_FORMAT, "Perbandingan & Catatan", "Catatan sejajar di atas setiap sisi untuk membandingkan perubahan.", ReportGrid.PAIR_2),
        ReportDesign("pair.corporate", PAIR_FORMAT, "Perbandingan Resmi", "Kop identitas dan penanda sebelum/sesudah untuk pelanggan.", ReportGrid.PAIR_2),

        ReportDesign("inspect.overview", INSPECTION_FORMAT, "Ringkasan Inspeksi", "Jumlah foto per tahap dan bukti kondisi lokasi.", ReportGrid.FOUR),
        ReportDesign("inspect.findings", INSPECTION_FORMAT, "Daftar Temuan", "Bukti dan uraian petugas disusun seperti daftar pemeriksaan.", ReportGrid.STACKED),
        ReportDesign("inspect.detail", INSPECTION_FORMAT, "Detail Pemeriksaan", "Baca keterangan dahulu, lalu periksa detail foto besar.", ReportGrid.SINGLE),
        ReportDesign("inspect.conditions", INSPECTION_FORMAT, "Indeks Kondisi", "Nomor objek, tahap dan foto dalam kisi ringkas.", ReportGrid.SIX),
        ReportDesign("inspect.action", INSPECTION_FORMAT, "Jejak Tindakan", "Urutan tahap dan keterangan petugas, tanpa menyimpulkan hasil.", ReportGrid.STACKED),
        ReportDesign("inspect.site", INSPECTION_FORMAT, "Laporan Lokasi", "Identitas perusahaan dan lokasi diikuti dokumentasi bertahap.", ReportGrid.FOUR),
    )
    private val byId = all.associateBy { it.id }
    fun forFamily(templateId: String): List<ReportDesign> = all.filter { it.templateId == templateId }

    /** Legacy metadata is a suggested starting point only. It never switches the original renderer. */
    fun resolve(options: AutoLaporSnapshot): ReportDesign {
        val id = options.designId.ifEmpty {
            when (options.templateId) {
                PAIR_FORMAT -> "pair.side"
                INSPECTION_FORMAT -> "inspect.overview"
                else -> "doc.classic"
            }
        }
        return requireNotNull(byId[id]?.takeIf { it.templateId == options.templateId }) {
            "Desain dan jenis laporan tidak sesuai."
        }
    }

    fun grid(options: AutoLaporSnapshot): ReportGrid {
        val design = resolve(options)
        return requireNotNull(design.grids.firstOrNull {
            it.count == options.photosPerPage && (options.gridId.isEmpty() || it.name == options.gridId)
        }) { "Susunan foto tidak sesuai dengan desain laporan." }
    }

    fun apply(
        options: AutoLaporSnapshot,
        design: ReportDesign,
        grid: ReportGrid = design.defaultGrid,
    ): AutoLaporSnapshot {
        require(byId[design.id] == design && grid in design.grids) { "Pilih desain dan susunan yang tersedia." }
        val stages = when {
            options.templateId == design.templateId -> options.stages
            design.templateId == PAIR_FORMAT -> PAIR_STAGES
            design.templateId == INSPECTION_FORMAT -> INSPECTION_STAGES
            else -> GENERAL_STAGES
        }
        return options.copy(
            templateId = design.templateId, stages = stages, designId = design.id,
            gridId = grid.name, photosPerPage = grid.count, layout = options.layout ?: ReportLayoutOptions(),
        )
    }
}
