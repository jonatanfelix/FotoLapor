package com.fotolapor.poc.watermark

/** Immutable template defaults or per-report choices for photo metadata overlays. */
data class PhotoWatermarkConfig(
    val enabled: Boolean = true,
    val includeDate: Boolean = true,
    val includeTime: Boolean = false,
    val includeLocation: Boolean = false,
    val includeGps: Boolean = false,
    val includeStaff: Boolean = false,
    val includeJob: Boolean = false,
    val includeNote: Boolean = false,
    val style: PhotoWatermarkStyle = PhotoWatermarkStyle.DEFAULT,
)

enum class PhotoWatermarkCorner(val isTop: Boolean, val isRight: Boolean) {
    BOTTOM_LEFT(false, false),
    BOTTOM_RIGHT(false, true),
    TOP_LEFT(true, false),
    TOP_RIGHT(true, true),
}

enum class StampDesign(val label: String) {
    LEGACY("Klasik"), MINIMAL("Minimal"), COMPANY("Perusahaan"), FIELD("Lapangan"), PANEL("Papan proyek"),
    CLOCK("Jam digital"), EDITORIAL("Editorial"), STRIP("Pita ringkas"), CORNER("Stempel sudut"),
    SPLIT("Dua sisi"), TECHNICAL("Data teknis"), LOCATION("Lokasi utama"), COORDINATES("Koordinat"),
    INSPECTION("Label inspeksi"), STAGE("Tahap kerja"), VERTICAL("Kolom identitas"), EVIDENCE("Bukti ringkas"),
}
enum class StampDate(val pattern: String) {
    ISO("yyyy-MM-dd"), NUMERIC("dd/MM/yyyy"), LONG("dd MMM yyyy"),
}
enum class StampFont(val label: String, val family: String) {
    SANS("Sans", "sans-serif"), SERIF("Serif", "serif"), MONO("Mono", "monospace"),
}
enum class StampAlignment(val label: String) { LEFT("Kiri"), CENTER("Tengah"), RIGHT("Kanan") }
enum class StampCenter { NONE, TOP, MIDDLE, BOTTOM }

/** Immutable appearance. Null logo means no embedded bitmap; session/profile values
 * are resolved to an actual normalized PNG only at preview/shutter, never by a worker. */
data class PhotoWatermarkStyle(
    val opacityPercent: Int = 55,
    val corner: PhotoWatermarkCorner = PhotoWatermarkCorner.BOTTOM_LEFT,
    val design: StampDesign = StampDesign.LEGACY,
    val center: StampCenter = StampCenter.NONE,
    val font: StampFont = StampFont.SANS,
    val textScale: Int = 100,
    val bold: Boolean = true,
    val textRgb: Int = 0xffffff,
    val panelRgb: Int = 0x102321,
    val backgroundOpacity: Int = 82,
    val alignment: StampAlignment = StampAlignment.LEFT,
    val padding: Int = 55,
    val spacing: Int = 12,
    val margin: Int = 3,
    val datePattern: StampDate = StampDate.ISO,
    val clock12: Boolean = false,
    val includeCompany: Boolean = false,
    val includeCustomer: Boolean = false,
    val includeStage: Boolean = false,
    val includeContact: Boolean = false,
    val useProfileLogo: Boolean = false,
    val logoPngBase64: String? = null,
    val logoRight: Boolean = false,
    val logoSize: Int = 15,
    val logoGap: Int = 2,
    val logoOpacity: Int = 100,
    /** A choice for the next capture; never read it to infer a code for an old photo. */
    val showEvidenceStamp: Boolean = true,
    /** Only the captured, signed snapshot has a code. Old snapshots have neither key. */
    val evidenceCode: String? = null,
    val catalogLayout: Boolean = false,
    /** Missing on older signed records: their measured composition must remain identical. */
    val catalogRevision: Int = 1,
    /** Captured field role, not an inference from a date-like or location-like company name. */
    val splitCompany: Boolean = false,
) {
    init {
        require(catalogRevision in 1..2)
        require(!splitCompany || (catalogRevision == 2 && design == StampDesign.SPLIT && includeCompany))
        require(opacityPercent in MIN_OPACITY..MAX_OPACITY)
        require(textScale in 70..145 && textRgb in 0..0xffffff && panelRgb in 0..0xffffff)
        require(backgroundOpacity in 0..100 && padding in 15..100 && spacing in 0..50 && margin in 1..12)
        require(evidenceCode == null || (showEvidenceStamp &&
            (evidenceCode == PREVIEW_CODE || evidenceCode.matches(Regex("[0-9A-F]{4}-[0-9A-F]{4}")))))
        require(logoSize in 6..28 && logoGap in 1..8 && logoOpacity in 10..100)
        require(logoPngBase64 == null || (logoPngBase64.isNotBlank() && logoPngBase64.length <= 10924))
    }

    /** Always recompute from the immutable ORIGINAL bytes, never a derivative or an ID supplied by a preset. */
    fun withSourceStamp(sourceHexSha256: String): PhotoWatermarkStyle {
        require(sourceHexSha256.matches(Regex("[0-9a-fA-F]{64}")))
        val code = sourceHexSha256.take(8).uppercase(java.util.Locale.ROOT).chunked(4).joinToString("-")
        return copy(catalogLayout = true, evidenceCode = code.takeIf { showEvidenceStamp })
    }

    /** Never invent a code for an old record, an opt-out, or a different original. */
    internal fun recordedCodeFor(sourceHexSha256: String): String? = evidenceCode?.takeIf {
        it != PREVIEW_CODE && it == withSourceStamp(sourceHexSha256).evidenceCode
    }

    /** A live view has no source yet. Use unmistakable placeholders, never a made-up identifier. */
    fun forEvidencePreview(enabled: Boolean): PhotoWatermarkStyle = copy(
        catalogLayout = enabled, evidenceCode = PREVIEW_CODE.takeIf { enabled && showEvidenceStamp },
    )

    companion object {
        internal const val PREVIEW_CODE = "••••-••••"
        const val MIN_OPACITY = 20
        const val MAX_OPACITY = 100
        val DEFAULT = PhotoWatermarkStyle()
        val FIELD = PhotoWatermarkStyle(
            opacityPercent = 100, design = StampDesign.FIELD,
            includeStage = true, backgroundOpacity = 86,
        )
    }
}

/** Already-authorized, locally available values; this type never reads location or EXIF data. */
data class PhotoWatermarkMetadata(
    val date: String? = null,
    val time: String? = null,
    val location: String? = null,
    val gps: String? = null,
    val staff: String? = null,
    val job: String? = null,
    val note: String? = null
)
