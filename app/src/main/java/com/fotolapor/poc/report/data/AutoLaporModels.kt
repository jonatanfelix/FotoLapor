package com.fotolapor.poc.report.data

import com.fotolapor.poc.report.CameraStampContext
import org.json.JSONObject

internal enum class AutoIdentity(val bit: Int, val label: String) {
    COMPANY(1, "Perusahaan"), OPERATOR(2, "Petugas"), PHONE(4, "Telepon"),
    EMAIL(8, "Email"), ADDRESS(16, "Alamat"), LOGO(32, "Logo"), ACCENT(64, "Aksen");

    fun inMask(mask: Int): Boolean = bit and mask != 0
}

internal fun AutoLaporProfileRow.normalized() = copy(
    company = company.trim(), operator = operator.trim(), phone = phone.trim(), email = email.trim(),
    address = address.trim(),
).also {
    require(it.id == "local" && it.operator.length <= 100 &&
        it.watermarkMask in 0..127 && it.reportMask in 0..127
    ) { "Periksa nama petugas dan pilihan identitas." }
    it.copy(reportMask = 127).brand(AutoLaporSnapshot()).validated()
}

internal fun AutoLaporProfileRow.brand(document: AutoLaporSnapshot) = document.copy(
    company = if (AutoIdentity.COMPANY.inMask(reportMask)) company else "",
    phone = if (AutoIdentity.PHONE.inMask(reportMask)) phone else "",
    email = if (AutoIdentity.EMAIL.inMask(reportMask)) email else "",
    address = if (AutoIdentity.ADDRESS.inMask(reportMask)) address else "",
    logoPngBase64 = if (AutoIdentity.LOGO.inMask(reportMask)) logoPngBase64 else "",
    accentHex = if (AutoIdentity.ACCENT.inMask(reportMask)) accentHex else "",
)

internal fun AutoLaporProfileRow.reportOperator() =
    operator.takeIf { it.isNotBlank() && AutoIdentity.OPERATOR.inMask(reportMask) } ?: "-"

internal fun AutoLaporProfileRow.forCamera(): CameraStampContext {
    fun field(key: AutoIdentity, value: String) = value.takeIf { key.inMask(watermarkMask) && it.isNotBlank() }
    return CameraStampContext(
        company = field(AutoIdentity.COMPANY, company), operator = field(AutoIdentity.OPERATOR, operator),
        phone = field(AutoIdentity.PHONE, phone), email = field(AutoIdentity.EMAIL, email),
        address = field(AutoIdentity.ADDRESS, address), logoPngBase64 = field(AutoIdentity.LOGO, logoPngBase64),
        accentHex = field(AutoIdentity.ACCENT, accentHex),
    )
}

/** No job/customer contact in a reuse preset. This is the stamp-only identity frozen at start. */
internal fun AutoLaporProfileRow.stampSnapshot(): String = forCamera().run {
    JSONObject().put("v", 1).put("company", company).put("operator", operator)
        .put("phone", phone).put("email", email).put("address", address)
        .put("logo", logoPngBase64).put("accent", accentHex).toString()
}

internal fun decodeStampIdentity(json: String): CameraStampContext {
    val data = JSONObject(json)
    require(data.getInt("v") == 1)
    fun text(name: String): String? = data.optString(name, "").takeIf { it.isNotBlank() }
    return CameraStampContext(
        company = text("company"), operator = text("operator"), phone = text("phone"),
        email = text("email"), address = text("address"), logoPngBase64 = text("logo"),
        accentHex = text("accent"),
    )
}

internal data class AutoLaporPreset(
    val id: String,
    val name: String,
    val title: String,
    val options: AutoLaporSnapshot,
    val useProfile: Boolean = true,
    val watermarkId: String = "",
    val suggestions: String = "",
    val version: Int = 0,
) {
    fun normalized(): AutoLaporPreset = copy(
        name = name.trim(), title = title.trim(), options = options.templateDefaults().validated(),
        suggestions = suggestions.lineSequence().map { it.trim() }.filter { it.isNotBlank() }
            .distinct().joinToString("\n"),
    ).also {
        require(it.name.length in 1..50 && it.title.length <= 120) { "Isi nama preset (maksimal 50 karakter)." }
        require(it.suggestions.length <= 600 && it.suggestions.lines().size <= 8) {
            "Gunakan maksimal 8 saran dan 600 karakter."
        }
        require(it.watermarkId.length <= 128) { "Pilihan watermark tidak valid." }
    }

    fun row() = AutoLaporPresetRow(id, version, name, title, options.encode(), useProfile, watermarkId, suggestions)
}

internal fun AutoLaporPresetRow.asPreset() = AutoLaporPreset(
    id, name, title, requireNotNull(AutoLaporSnapshot.decode(formatJson)), useProfile, watermarkId, suggestions, version,
)

internal val AUTO_PRESETS = listOf(
    AutoLaporPreset("general", "Dokumentasi Umum", "Dokumentasi", AutoLaporSnapshot()),
    AutoLaporPreset("service", "Servis / Maintenance", "Servis",
        AutoLaporSnapshot(stages = SERVICE_STAGES, photosPerPage = 2)),
    AutoLaporPreset("pair", "Before & After", "Sebelum dan sesudah",
        AutoLaporSnapshot(templateId = PAIR_FORMAT, stages = PAIR_STAGES, photosPerPage = 2)),
    AutoLaporPreset("inspection", "Inspeksi Lokasi", "Inspeksi",
        AutoLaporSnapshot(templateId = INSPECTION_FORMAT, stages = INSPECTION_STAGES, photosPerPage = 2)),
)

internal data class AutoLaporSession(
    val row: AutoLaporSessionRow,
    val report: ReportDraft,
    val options: AutoLaporSnapshot,
    val photos: List<PhotoEntity>,
    val pendingCount: Int,
    val identity: CameraStampContext,
) {
    val stageId get() = row.stageId
    private val stageNames = options.displayStages
    val stageLabel get() = stageNames.getValue(stageId)
    val stages = photos.associate { it.id to (stageNames[it.categoryId] ?: "Tambahan") }
    val counts = options.stages.mapValues { (id, _) -> photos.count { it.categoryId == id } }
    val missing = stageNames.filterKeys { counts[it] == 0 }.values.toList()
    val active get() = row.activeSlot == 1
    val completed get() = row.completedAt != null
    val status get() = when { active -> "Aktif"; completed -> "Selesai"; else -> "Dijeda" }
    val suggestions = row.suggestions.lines().filter(String::isNotBlank)
    val pairing = if (report.templateId == PAIR_FORMAT) {
        ComparisonReview(
            photos.map { GallerySelection(it.id, categoryId = it.categoryId, pairId = it.pairId) },
            configuredStages = options.stages.keys,
        )
    } else null
    val unmatched = pairing?.unmatched ?: 0
}

internal data class AutoLaporState(
    val profile: AutoLaporProfileRow = AutoLaporProfileRow(),
    val presets: List<AutoLaporPreset> = WORK_PRESETS,
    val active: AutoLaporSession? = null,
    val pausedReportIds: Set<String> = emptySet(),
    val finishedReportIds: Set<String> = emptySet(),
    val failure: String? = null,
) {
    val selected get() = presets.find { it.id == profile.defaultPresetId }
        ?: presets.find { it.id == profile.lastPresetId } ?: presets.first()

    fun cameraStampContext(): CameraStampContext =
        active?.run {
            identity.copy(
                job = report.title, customer = options.customer.takeIf { it.isNotBlank() },
                location = report.locationText, stage = stageLabel,
            )
        } ?: profile.forCamera()
}

/** Match the PDF compiler: compare confirmed pairs first, never zip two independent stage lists. */
internal fun autoOrderGroups(ordered: List<PhotoEntity>, options: AutoLaporSnapshot): List<List<PhotoEntity>> {
    val pairs = if (options.templateId == PAIR_FORMAT) ordered.filterNot { it.pairId.isNullOrBlank() }
        .groupBy { it.pairId }.values
        .filter { entries -> entries.size == 2 && entries.map { it.categoryId }.toSet() == PAIR_STAGES.keys }
        .map { entries -> entries.sortedBy { if (it.categoryId == "BEFORE") 0 else 1 } } else emptyList()
    val used = pairs.flatten().mapTo(mutableSetOf()) { it.id }
    val ranks = options.stages.keys.withIndex().associate { it.value to it.index }
    return pairs + ordered.asSequence().filter { it.id !in used }
        .sortedBy { ranks[it.categoryId] ?: Int.MAX_VALUE }.map { listOf(it) }.toList()
}

internal fun AutoLaporSession.shifted(id: String, delta: Int): List<String>? {
    require(delta == 1 || delta == -1)
    val groups = autoOrderGroups(photos, options).toMutableList()
    val index = groups.indexOfFirst { group -> group.any { it.id == id } }
    if (index < 0 || index + delta !in groups.indices) return null
    val from = groups[index]
    val to = groups[index + delta]
    if (from.size != to.size || from.first().categoryId != to.first().categoryId) return null
    groups[index] = to
    groups[index + delta] = from
    return groups.flatten().map { it.id }
}
