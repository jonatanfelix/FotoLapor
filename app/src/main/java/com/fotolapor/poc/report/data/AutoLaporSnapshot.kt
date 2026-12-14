package com.fotolapor.poc.report.data

import com.fotolapor.poc.report.PdfImageQuality
import org.json.JSONArray
import org.json.JSONObject

internal const val WORK_FORMAT = "builtin.auto.work"
internal const val INSPECTION_FORMAT = "builtin.auto.inspection"
internal const val PAIR_FORMAT = "builtin.auto.pair"
internal val AUTO_FORMATS = listOf(WORK_FORMAT, INSPECTION_FORMAT, PAIR_FORMAT)
internal val SERVICE_STAGES = linkedMapOf("BEFORE" to "Sebelum", "PROCESS" to "Proses", "AFTER" to "Sesudah")
internal val GENERAL_STAGES = mapOf("PROCESS" to "Dokumentasi")
internal val INSPECTION_STAGES = linkedMapOf("BEFORE" to "Dokumentasi", "PROCESS" to "Temuan", "AFTER" to "Tindakan")
internal val PAIR_STAGES = linkedMapOf("BEFORE" to "Sebelum", "AFTER" to "Sesudah")

/**
 * Publicly printable data only. A profile is filtered BEFORE this value is created.
 * The worker never reads a mutable current profile or a customer's last job.
 * Stage order is a JSON array, not object-key iteration order.
 */
internal data class AutoLaporSnapshot(
    val templateId: String = WORK_FORMAT,
    val company: String = "",
    val phone: String = "",
    val email: String = "",
    val address: String = "",
    val customer: String = "",
    val accentHex: String = "",
    val logoPngBase64: String = "",
    val stages: Map<String, String> = GENERAL_STAGES,
    val photosPerPage: Int = 4,
    val footerNote: String = "",
    val showMetadata: Boolean = true,
    val landscape: Boolean = false,
    val quality: PdfImageQuality = PdfImageQuality.STANDARD,
    // Empty together is the original v1 edition: retain its exact page composition and JSON.
    val designId: String = "",
    val gridId: String = "",
    // Null is the exact prior snapshot edition (v1/v2). Never upgrade on read or retry.
    val layout: ReportLayoutOptions? = null,
) {
    fun validated(): AutoLaporSnapshot = apply {
        require(templateId in AUTO_FORMATS) { "Format tidak tersedia." }
        if (designId.isEmpty() && gridId.isEmpty()) {
            require(layout == null)
            require(photosPerPage in listOf(1, 2, 4)) { "Pilih 1, 2, atau 4 foto." }
        } else {
            require(designId.isNotBlank() && gridId.isNotBlank()) { "Desain atau susunan belum lengkap." }
            val grid = ReportDesignCatalog.grid(this)
            require(layout != null || grid.count <= 8) { "Grid padat memerlukan susunan terbaru." }
        }
        require(templateId != PAIR_FORMAT || photosPerPage >= 2 && "BEFORE" in stages && "AFTER" in stages) {
            "Perbandingan memerlukan tahap sebelum dan sesudah serta minimal dua foto per halaman."
        }
        require(stages.isNotEmpty() && stages.size <= 3 && SERVICE_STAGES.keys.containsAll(stages.keys)) {
            "Pilih satu hingga tiga tahap dokumentasi."
        }
        require(stages.values.all { it.isNotBlank() && it.length <= 32 } &&
            stages.values.map { it.trim().lowercase() }.distinct().size == stages.size
        ) { "Nama tahap harus berbeda, masing-masing 1–32 karakter." }
        require(accentHex.isEmpty() || accentHex.matches(Regex("#[A-Fa-f0-9]{6}"))) { "Warna tidak valid." }
        require(company.length <= 100 && phone.length <= 40 && email.length <= 120 &&
            address.length <= 220 && customer.length <= 120 && footerNote.length <= 160 &&
            logoPngBase64.length <= 12_000
        ) { "Identitas terlalu panjang. Ringkas teks atau gunakan logo lebih kecil." }
    }

    fun templateDefaults(): AutoLaporSnapshot = copy(
        company = "", phone = "", email = "", address = "", customer = "", accentHex = "", logoPngBase64 = "",
    )

    fun encode(): String = validated().run {
        JSONObject()
            .put("version", if (designId.isEmpty()) 1 else if (layout == null) 2 else 3).put("format", templateId)
            .also { if (designId.isNotEmpty()) it.put("design", designId).put("grid", gridId) }
            .also { if (layout != null) it.put("layout", layout.encode()) }
            .put("company", company).put("phone", phone)
            .put("email", email).put("address", address).put("customer", customer)
            .put("accent", accentHex).put("logo", logoPngBase64)
            .put("stages", JSONArray().also { rows ->
                stages.forEach { (id, label) -> rows.put(JSONArray().put(id).put(label)) }
            })
            .put("perPage", photosPerPage).put("footer", footerNote)
            .put("metadata", showMetadata).put("landscape", landscape)
            .put("quality", quality.name).toString()
    }

    companion object {
        /** Absence means a legacy report. A corrupt saved snapshot is not a valid fallback. */
        fun decode(json: String): AutoLaporSnapshot? {
            if (json.isEmpty()) return null
            require(json.length <= 32_768) { "Data format terlalu besar." }
            val raw = JSONObject(json)
            val version = raw.getInt("version")
            require(version in 1..3) { "Versi format laporan belum didukung." }
            if (version >= 2) require(raw.getString("design").isNotBlank() && raw.getString("grid").isNotBlank())
            else require(!raw.has("design") && !raw.has("grid"))
            require(raw.has("layout") == (version == 3)) { "Versi pengaturan tidak cocok." }
            val stages = linkedMapOf<String, String>()
            val rows = raw.getJSONArray("stages")
            for (index in 0 until rows.length()) {
                val item = rows.getJSONArray(index)
                require(stages.put(item.getString(0), item.getString(1)) == null) { "Tahap ganda." }
            }
            return AutoLaporSnapshot(
                templateId = raw.getString("format"),
                company = raw.getString("company"), phone = raw.getString("phone"),
                email = raw.getString("email"), address = raw.getString("address"),
                customer = raw.getString("customer"), accentHex = raw.getString("accent"),
                logoPngBase64 = raw.getString("logo"), stages = stages,
                photosPerPage = raw.getInt("perPage"), footerNote = raw.getString("footer"),
                showMetadata = raw.getBoolean("metadata"), landscape = raw.getBoolean("landscape"),
                quality = PdfImageQuality.valueOf(raw.getString("quality")),
                designId = if (version >= 2) raw.getString("design") else "",
                gridId = if (version >= 2) raw.getString("grid") else "",
                layout = if (version == 3) ReportLayoutOptions.decode(raw.getString("layout")) else null,
            ).validated()
        }
    }
}
