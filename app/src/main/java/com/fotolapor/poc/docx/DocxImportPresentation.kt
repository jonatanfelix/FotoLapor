package com.fotolapor.poc.docx

internal fun safeDocxDisplayName(rawName: String?): String {
    val name = rawName
        ?.substringAfterLast('/')
        ?.substringAfterLast('\\')
        ?.filterNot(Char::isISOControl)
        ?.trim()
        ?.take(MAX_DISPLAY_NAME_LENGTH)
        .orEmpty()
    return name.ifBlank { "Dokumen DOCX" }
}

internal fun detectedDocxPlaceholders(document: TemplateDocument): List<String> {
    val scalarOrder = listOf("PETUGAS", "TANGGAL", "LOKASI", "JUDUL", "CATATAN")
    val scalars = scalarOrder.filter { it in document.scalarTokens }.map { "{{$it}}" }
    val photoBlocks = document.blocks.filter { it !is TokenBlock.Text && it !is TokenBlock.Scalar }
    val hasPhotoList = photoBlocks.any { it == TokenBlock.PhotoList }
    val grids = photoBlocks.filterIsInstance<TokenBlock.PhotoGrid>()
        .map { it.columns }
        .distinct()
        .sorted()
    val categories = photoBlocks.filterIsInstance<TokenBlock.PhotoCategory>()
        .map { it.category }
        .toSet()

    return buildList {
        addAll(scalars)
        if (hasPhotoList) add("{{FOTO_LIST}}")
        grids.forEach { add("{{FOTO_GRID:$it}}") }
        if ("BEFORE" in categories) add("{{FOTO_SEBELUM}}")
        if ("AFTER" in categories) add("{{FOTO_SESUDAH}}")
    }
}

internal fun docxImportErrorMessage(error: ImportException): String = when (error.code) {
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

private const val MAX_DISPLAY_NAME_LENGTH = 120
