package com.fotolapor.poc.report

import com.fotolapor.poc.docx.TemplateBodyBlock
import com.fotolapor.poc.docx.TemplateCell
import com.fotolapor.poc.docx.TokenBlock
import com.fotolapor.poc.layout.EditorialDesign

/**
 * Compose with real editable blocks. No flattened background, and no sample value is
 * stored in a report: the same scalar, repeatable and evidence bindings survive a copy.
 */
internal fun editorialBlocks(design: EditorialDesign, sampleData: Boolean) = buildList<TemplateBodyBlock> {
    fun line(vararg blocks: TokenBlock) { add(TemplateBodyBlock.Paragraph(blocks.toList())) }
    fun section(text: String) = line(TokenBlock.Text(text))
    fun info(label: String, field: String) = line(TokenBlock.Text("$label: "), TokenBlock.Scalar(field))
    fun answer(label: String, field: String) = line(TokenBlock.Text("$label: "), TokenBlock.ReportField(field))
    fun pairs() = line(TokenBlock.PhotoPair("BEFORE", "AFTER"))
    fun timeline() = line(TokenBlock.PhotoTimeline(2))
    fun table(vararg rows: List<String>) {
        add(TemplateBodyBlock.Table(rows.map { row ->
            row.map { TemplateCell(listOf(listOf(TokenBlock.Text(it)))) }
        }))
    }

    // A single typographic strip replaces the old stacked label/value table.
    info("Tanggal", "TANGGAL")
    info(if (design == EditorialDesign.INSPECTION) "Inspektor" else "Petugas", "PETUGAS")
    info("Lokasi", "LOKASI")
    when (design) {
        EditorialDesign.SALES -> {
            answer("Tujuan kunjungan", "sales-tujuan")
            answer("Hasil kunjungan", "sales-hasil")
            answer("Tindak lanjut", "sales-tindak-lanjut")
            answer("Tenggat tindak lanjut", "sales-tenggat")
            info("Catatan", "CATATAN")
            section("BUKTI KUNJUNGAN")
            add(TemplateBodyBlock.HeroGallery(columns = 2))
        }
        EditorialDesign.AC -> {
            answer("Keluhan & diagnosis", "ac-keluhan")
            answer("Tindakan teknisi", "ac-tindakan")
            answer("Uji fungsi & hasil", "ac-hasil")
            info("Catatan teknisi", "CATATAN")
            section("PERBANDINGAN SEBELUM / SESUDAH")
            pairs()
            section("PROSES SERVIS")
            line(TokenBlock.PhotoCategory("PROCESS"))
        }
        EditorialDesign.PROGRESS -> {
            answer("Area kerja", "progress-area")
            answer("Capaian pekerjaan", "progress-capaian")
            answer("Hambatan", "progress-kendala")
            answer("Rencana berikutnya", "progress-rencana")
            info("Catatan", "CATATAN")
            if (sampleData) table(
                listOf("Paket pekerjaan", "Progres kumulatif", "Status"),
                listOf("Struktur dan area kerja", "65%", "Berjalan"),
                listOf("Inspeksi mutu", "80%", "Perlu tindak lanjut"),
            )
            section("DOKUMENTASI PROGRES")
            timeline()
        }
        EditorialDesign.INSPECTION -> {
            answer("ID temuan", "inspection-ref")
            answer("Area inspeksi", "inspection-area")
            answer("Temuan", "inspection-temuan")
            answer("Tingkat temuan", "inspection-severity")
            answer("Tindakan yang diperlukan", "inspection-tindakan")
            info("Catatan & kesimpulan", "CATATAN")
            section("DAFTAR TEMUAN")
            line(TokenBlock.ReportField("inspection-findings"))
            section("DOKUMENTASI FOTO")
            add(TemplateBodyBlock.HeroGallery(columns = 2, threePhotoOnly = true))
            // These three criteria are not individual answer fields. Never infer their
            // status from a free-text finding or copy an example answer into a real report.
            section("CHECKLIST KONDISI")
            if (sampleData) table(
                listOf("Kriteria", "Status", "Keterangan"),
                listOf("Kebersihan", "Baik", "Area tertata"),
                listOf("Keamanan", "Perlu tindak lanjut", "Satu temuan minor"),
                listOf("Kondisi Rak", "Baik", "Stabil"),
            ) else table(
                listOf("Kriteria", "Status"),
                listOf("Kebersihan", "Belum diperiksa"),
                listOf("Keamanan", "Belum diperiksa"),
                listOf("Kondisi Rak", "Belum diperiksa"),
            )
        }
        EditorialDesign.CLEANING -> {
            info("Catatan pekerjaan", "CATATAN")
            section("PERBANDINGAN SEBELUM / SESUDAH")
            pairs()
        }
        EditorialDesign.MAINTENANCE -> {
            answer("Aset", "maintenance-asset")
            answer("Status", "maintenance-status")
            answer("Kondisi", "maintenance-condition")
            answer("Tindakan", "maintenance-action")
            info("Catatan teknisi", "CATATAN")
            section("DOKUMENTASI KONDISI")
            line(TokenBlock.PhotoGrid(2))
        }
        EditorialDesign.INSTALLATION -> {
            info("Catatan serah terima", "CATATAN")
            section("TAHAP PEMASANGAN")
            timeline()
        }
        EditorialDesign.GENERAL -> {
            info("Ringkasan", "CATATAN")
            section("BUKTI PEKERJAAN")
            add(TemplateBodyBlock.HeroGallery(columns = 2))
        }
    }
}
