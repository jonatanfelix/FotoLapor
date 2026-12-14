package com.fotolapor.poc.report.data

/** Only PDF presentation. Never delete a caption, reorder evidence, or modify camera stamps here. */
internal enum class ReportDensity(val label: String) {
    OPEN("Renggang"), STANDARD("Standar"), COMPACT("Padat"),
}

internal enum class ReportPiece(val label: String) {
    CAPTION("Keterangan foto"),
    NUMBER("Nomor foto"),
    STAGE("Label tahap"),
    DATE("Tanggal"),
    STAFF("Petugas"),
    CUSTOMER("Pelanggan"),
    LOCATION("Lokasi"),
    BRAND("Perusahaan dan logo"),
    CONTACT("Telepon, email dan alamat"),
    SUMMARY("Jenis laporan dan jumlah foto"),
    NOTES("Catatan laporan dan catatan kaki"),
}

/** Encoded by stable storage names, not label, locale or ordinal. The same small key can be
 * saved in a gallery draft without carrying private profile/customer fields into a new job. */
internal data class ReportLayoutOptions(
    val density: ReportDensity = ReportDensity.STANDARD,
    val adaptive: Boolean = true,
    val hidden: Set<ReportPiece> = emptySet(),
) {
    fun shows(piece: ReportPiece) = piece !in hidden

    fun withVisibility(piece: ReportPiece, visible: Boolean) =
        copy(hidden = if (visible) hidden - piece else hidden + piece)

    fun encode(): String = listOf(
        "1", density.name, if (adaptive) "ADAPTIVE" else "FIXED",
        hidden.map { it.name }.sorted().joinToString(","),
    ).joinToString("|")

    companion object {
        fun decode(value: String): ReportLayoutOptions {
            require(value.length in 1..512)
            val fields = value.split('|')
            require(fields.size == 4 && fields[0] == "1")
            val density = ReportDensity.valueOf(fields[1])
            val adaptive = when (fields[2]) {
                "ADAPTIVE" -> true
                "FIXED" -> false
                else -> error("Mode grid tidak tersedia.")
            }
            val hidden = if (fields[3].isEmpty()) emptySet() else
                fields[3].split(',').map { ReportPiece.valueOf(it) }.toSet()
            return ReportLayoutOptions(density, adaptive, hidden).also { require(it.encode() == value) }
        }
    }
}

private val legacyMetadata = setOf(ReportPiece.DATE, ReportPiece.STAFF, ReportPiece.CUSTOMER, ReportPiece.LOCATION)

/** Preserve the existing combined metadata switch until individual visibility is edited. */
internal fun AutoLaporSnapshot.displayOptions(): ReportLayoutOptions {
    val current = layout ?: ReportLayoutOptions()
    return if (showMetadata) current else current.copy(hidden = current.hidden + legacyMetadata)
}

internal fun AutoLaporSnapshot.show(piece: ReportPiece) =
    (showMetadata || piece !in legacyMetadata) && layout?.shows(piece) != false

internal fun AutoLaporSnapshot.withDisplay(value: ReportLayoutOptions): AutoLaporSnapshot {
    val selected = if (designId.isEmpty()) {
        ReportDesignCatalog.apply(this, ReportDesignCatalog.resolve(this), ReportDesignCatalog.grid(this))
    } else this
    return selected.copy(layout = value, showMetadata = true)
}
