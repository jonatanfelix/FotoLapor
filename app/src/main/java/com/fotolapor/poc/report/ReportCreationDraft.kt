package com.fotolapor.poc.report

import androidx.compose.runtime.saveable.listSaver
import com.fotolapor.poc.report.data.*

/** Upgrade the presentation of a *new* job only. Do not rewrite saved presets,
 * signed photos or the layout JSON of historical reports. */
internal fun AutoLaporPreset.creationLayout(): AutoLaporSnapshot {
    val original = options.templateDefaults()
    return ReportDesignCatalog.apply(original, ReportDesignCatalog.resolve(original), ReportDesignCatalog.grid(original))
}

/** Small, saveable state shared by all three routes. No bitmaps, profile data or
 * example fields. Gallery keeps its single ordered selection in the existing saver. */
internal data class ReportCreationDraft(
    val presetId: String,
    val presetVersion: Int,
    val profileVersion: Int,
    val options: AutoLaporSnapshot,
    val title: String = "",
    val customer: String = "",
    val site: String = "",
) {
    fun use(preset: AutoLaporPreset, selected: AutoLaporSnapshot = preset.creationLayout()) =
        copy(presetId = preset.id, presetVersion = preset.version, options = selected.templateDefaults().validated())

    fun stagesChanged(other: ReportCreationDraft): Boolean =
        options.templateId != other.options.templateId ||
            options.stages.entries.toList() != other.options.stages.entries.toList()

    fun saved(): List<String> = listOf(
        presetId, presetVersion.toString(), profileVersion.toString(),
        options.templateDefaults().encode(), title, customer, site,
    )

    companion object {
        fun initial(state: AutoLaporState): ReportCreationDraft {
            // An explicit default / follow-last setting is respected. For a fresh install
            // the first item in the existing work catalog is Dokumentasi Umum.
            val preset = state.selected
            return ReportCreationDraft(preset.id, preset.version, state.profile.version, preset.creationLayout())
        }

        fun restore(data: List<String>): ReportCreationDraft? = runCatching {
            require(data.size == 7 && data[0].isNotBlank())
            ReportCreationDraft(
                data[0], data[1].toInt(), data[2].toInt(),
                requireNotNull(AutoLaporSnapshot.decode(data[3])).templateDefaults(),
                data[4], data[5], data[6],
            )
        }.getOrNull()

        val saver = listSaver<ReportCreationDraft, String>(save = { it.saved() }, restore = { ReportCreationDraft.restore(it) })
    }
}

/** Assign a single unambiguous stage, otherwise require the operator's choice.
 * A work preset need not contain PROCESS. Nor does a PROCESS extra in an actual
 * comparison represent one side of a pair. Do not manufacture category names. */
internal fun BetaPhotoDraft.forCreation(options: AutoLaporSnapshot): List<GallerySelection>? {
    if (photos.isEmpty() || photos.any { it.caption.orEmpty().length > BetaPhotoDraft.CAPTION_LIMIT }) return null
    if (photos.any { it.photoId.isBlank() } || photos.distinctBy { it.photoId }.size != photos.size) return null
    val only = options.stages.keys.singleOrNull()
    val assignments = photos.map { choice ->
        val stage = choice.categoryId ?: only ?: return null
        if (stage !in options.stages || (choice.pairId != null && options.templateId != PAIR_FORMAT)) return null
        choice.copy(categoryId = stage, caption = choice.caption?.trim()?.ifBlank { null })
    }
    if (runCatching { assignments.validateGalleryPairs(emptySet()) }.isFailure) return null
    return assignments
}
