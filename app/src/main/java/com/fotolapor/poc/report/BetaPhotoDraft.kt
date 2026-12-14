package com.fotolapor.poc.report

import com.fotolapor.poc.report.data.AutoLaporSnapshot
import com.fotolapor.poc.report.data.GallerySelection
import com.fotolapor.poc.report.data.ReportDesignCatalog
import com.fotolapor.poc.report.data.ReportGrid
import com.fotolapor.poc.report.data.ReportLayoutOptions
import com.fotolapor.poc.report.data.displayOptions
import com.fotolapor.poc.report.data.INSPECTION_FORMAT
import com.fotolapor.poc.report.data.PAIR_FORMAT
import com.fotolapor.poc.report.data.PAIR_STAGES
import com.fotolapor.poc.report.data.WORK_FORMAT
import com.fotolapor.poc.report.data.validateGalleryPairs
import java.util.UUID

internal enum class GalleryFamily(val templateId: String, val label: String) {
    GENERAL(WORK_FORMAT, "Dokumentasi"),
    COMPARISON(PAIR_FORMAT, "Sebelum & Sesudah"),
    INSPECTION(INSPECTION_FORMAT, "Inspeksi"),
}

/** The order is the user's selection, never the grid index or the camera's chronology. */
internal data class BetaPhotoDraft(
    val title: String = "",
    val photos: List<GallerySelection> = emptyList(),
    val editing: Boolean = false,
    val family: GalleryFamily = GalleryFamily.GENERAL,
    val pairsConfirmed: Boolean = false,
    val designId: String = "",
    val gridId: String = "",
    val layoutKey: String = "",
) {
    // Only the presentation IDs cross the gallery boundary. The repository applies the saved
    // profile and the work preset at creation, never a sample document or its dummy branding.
    fun designOptions(): AutoLaporSnapshot {
        val design = if (designId.isEmpty()) ReportDesignCatalog.resolve(AutoLaporSnapshot(templateId = family.templateId))
            else ReportDesignCatalog.forFamily(family.templateId).single { it.id == designId }
        val grid = if (gridId.isEmpty()) design.defaultGrid else ReportGrid.valueOf(gridId)
        val selected = ReportDesignCatalog.apply(AutoLaporSnapshot(), design, grid)
        return if (layoutKey.isEmpty()) selected else selected.copy(layout = ReportLayoutOptions.decode(layoutKey))
    }

    fun withDesign(options: AutoLaporSnapshot): BetaPhotoDraft {
        val next = GalleryFamily.entries.single { it.templateId == options.templateId }
        val design = ReportDesignCatalog.resolve(options)
        return copy(
            family = next, designId = design.id, gridId = ReportDesignCatalog.grid(options).name,
            layoutKey = options.displayOptions().takeUnless { it == ReportLayoutOptions() }?.encode().orEmpty(),
            pairsConfirmed = next == family && pairsConfirmed,
            // Technical keys are family-local: Tindakan in an inspection is not Sesudah.
            // Keep IDs, order and captions; Comparison will re-read immutable shutter sides.
            photos = if (next == family) photos else photos.map { it.copy(categoryId = null, pairId = null) },
        )
    }

    fun toggle(id: String): BetaPhotoDraft {
        val updated = if (photos.any { it.photoId == id }) {
            withoutPair(id).filterNot { it.photoId == id }
        } else {
            photos + GallerySelection(id)
        }
        return copy(photos = updated, editing = editing && updated.isNotEmpty(), pairsConfirmed = false)
    }

    fun selectAll(ids: List<String>): BetaPhotoDraft {
        val seen = photos.mapTo(mutableSetOf()) { it.photoId }
        val more = ids.filter { seen.add(it) }.map { GallerySelection(it) }
        return if (more.isEmpty()) this else copy(photos = photos + more, pairsConfirmed = false)
    }

    fun annotatedCopy(original: String, derivative: String): BetaPhotoDraft {
        require(original != derivative && photos.none { it.photoId == derivative })
        return if (photos.any { it.photoId == original }) {
            copy(photos = withoutPair(original).map { if (it.photoId == original) it.copy(photoId = derivative) else it }, pairsConfirmed = false)
        } else toggle(derivative)
    }

    private fun withoutPair(id: String): List<GallerySelection> {
        val pair = photos.find { it.photoId == id }?.pairId ?: return photos
        return photos.map { if (it.pairId == pair) it.copy(pairId = null) else it }
    }

    fun unpair(id: String) = copy(photos = withoutPair(id), pairsConfirmed = false)

    fun stage(id: String, category: String, available: Set<String>? = null): BetaPhotoDraft {
        require(available == null || category in available)
        require(category in PAIR_STAGES || category == "PROCESS" &&
            (family != GalleryFamily.COMPARISON || available?.contains("PROCESS") == true))
        if (photos.find { it.photoId == id }?.categoryId == category) return this
        return copy(
            photos = withoutPair(id).map { if (it.photoId == id) it.copy(categoryId = category) else it },
            pairsConfirmed = false,
        )
    }

    /** Only immutable capture defaults. Other reports' pair IDs, captions and edits are NOT copied. */
    fun withCaptureStages(origins: Map<String, String>): BetaPhotoDraft {
        if (family != GalleryFamily.COMPARISON || origins.isEmpty()) return this
        return copy(photos = photos.map {
            val stage = origins[it.photoId]
            if (it.categoryId == null && stage in PAIR_STAGES) it.copy(categoryId = stage) else it
        })
    }

    /** One deliberate choice of two specific IDs. Never regenerate links at preview/export. */
    fun pair(id: String, otherId: String): BetaPhotoDraft {
        require(family == GalleryFamily.COMPARISON && id != otherId)
        val source = photos.single { it.photoId == id }
        val other = photos.single { it.photoId == otherId }
        require(setOf(source.categoryId, other.categoryId) == PAIR_STAGES.keys)
        if (source.pairId != null && source.pairId == other.pairId) return this
        require(other.pairId == null)
        val pair = UUID.randomUUID().toString()
        return copy(
            photos = withoutPair(id).map {
                if (it.photoId == id || it.photoId == otherId) it.copy(pairId = pair) else it
            },
            pairsConfirmed = true,
        )
    }

    // Only a visible, one-pair proposal for TWO unclassified images. Confirmation is tied
    // to both explicitly displayed IDs, not a generic approve flag for the whole list.
    fun canSuggestSinglePair() = family == GalleryFamily.COMPARISON && photos.size == 2 &&
        photos.all { it.categoryId == null && it.pairId == null }

    fun confirmSinglePair(beforeId: String, afterId: String): BetaPhotoDraft {
        require(canSuggestSinglePair() && photos.map { it.photoId } == listOf(beforeId, afterId))
        return stage(beforeId, "BEFORE").stage(afterId, "AFTER").pair(beforeId, afterId)
    }

    /** Never carry assignments from one report or template into another context. */
    fun plain(): List<GallerySelection> = photos.map { GallerySelection(it.photoId, it.normalizedCaption()) }

    private fun GallerySelection.normalizedCaption() = caption?.trim()?.takeIf(String::isNotEmpty)

    private fun validComparison() = photos.isNotEmpty() && photos.all { it.categoryId in PAIR_STAGES } &&
        photos.distinctBy { it.photoId }.size == photos.size &&
        runCatching { photos.validateGalleryPairs(emptySet()) }.isSuccess

    /** Input to the existing report transaction; explicit unpaired sides are allowed. */
    fun assignments(): List<GallerySelection> = when (family) {
        GalleryFamily.GENERAL -> plain()
        GalleryFamily.INSPECTION -> photos.map {
            it.copy(caption = it.normalizedCaption(), categoryId = it.categoryId ?: "PROCESS", pairId = null)
        }
        GalleryFamily.COMPARISON -> {
            require(validComparison()) { "Pilih tahap foto dan periksa pasangan sebelum melanjutkan." }
            photos.map { it.copy(caption = it.normalizedCaption()) }
        }
    }

    fun caption(id: String, text: String) = copy(
        photos = photos.map { if (it.photoId == id) it.copy(caption = text.ifBlank { null }) else it },
    )

    fun move(id: String, delta: Int): BetaPhotoDraft {
        val index = photos.indexOfFirst { it.photoId == id }
        if (index < 0 || index + delta !in photos.indices) return this
        return copy(photos = photos.toMutableList().apply { add(index + delta, removeAt(index)) }, pairsConfirmed = false)
    }

    fun missingCount(available: Set<String>): Int = photos.count { it.photoId !in available }

    fun ready(available: Set<String>): Boolean =
        title.trim().length in 1..TITLE_LIMIT && photos.isNotEmpty() && missingCount(available) == 0 &&
            photos.none { it.caption.orEmpty().length > CAPTION_LIMIT } &&
            (family != GalleryFamily.COMPARISON || validComparison())

    // Only IDs + report-specific text go into saved instance state, never bitmaps, paths or evidence.
    fun savedFields(): List<String> = buildList {
        add("FL:gallery-v4")
        add(family.name)
        add(pairsConfirmed.toString())
        add(designId)
        add(gridId)
        add(layoutKey)
        add(title)
        add(editing.toString())
        photos.forEach {
            add(it.photoId)
            add(it.caption.orEmpty())
            add(it.categoryId.orEmpty())
            add(it.pairId.orEmpty())
        }
    }

    companion object {
        const val TITLE_LIMIT = 80
        const val CAPTION_LIMIT = 240

        fun restore(fields: List<String>): BetaPhotoDraft? {
            if (fields.size < 2) return null
            // A v1 title can be any text, including a newer version marker.
            val tagged = fields[1] !in setOf("true", "false")
            val v4 = tagged && fields.first() == "FL:gallery-v4"
            val v3 = v4 || tagged && fields.first() == "FL:gallery-v3"
            val hasFamily = v3 || tagged && fields.first() == "FL:gallery-v2"
            val first = if (v4) 8 else if (v3) 7 else if (hasFamily) 5 else 2
            val width = if (v4) 4 else if (hasFamily) 3 else 2
            if (fields.size < first || (fields.size - first) % width != 0) return null
            val photos = fields.drop(first).chunked(width).map { row ->
                val category = row.getOrNull(2)?.ifEmpty { null }
                if (category !in setOf(null, "BEFORE", "PROCESS", "AFTER")) return null
                GallerySelection(row[0], row[1].ifEmpty { null }, category, row.getOrNull(3)?.ifEmpty { null })
            }
            if (photos.any { it.photoId.isBlank() } || photos.distinctBy { it.photoId }.size != photos.size) return null
            val family = if (hasFamily) GalleryFamily.entries.firstOrNull { it.name == fields[1] } ?: return null
                else GalleryFamily.GENERAL
            val design = if (v3) fields[3] else ""
            val grid = if (v3) fields[4] else ""
            val layoutKey = if (v4) fields[5] else ""
            if (layoutKey.isNotEmpty() && (design.isEmpty() || grid.isEmpty() ||
                runCatching { ReportLayoutOptions.decode(layoutKey) }.isFailure)
            ) return null
            if (photos.any { it.pairId != null } && (family != GalleryFamily.COMPARISON ||
                runCatching { photos.validateGalleryPairs(emptySet()) }.isFailure)
            ) return null
            if (design.isNotEmpty() || grid.isNotEmpty()) {
                val choice = ReportDesignCatalog.forFamily(family.templateId).find { it.id == design } ?: return null
                if (choice.grids.none { it.name == grid }) return null
            }
            return BetaPhotoDraft(
                fields[first - 2], photos, fields[first - 1].toBoolean() && photos.isNotEmpty(),
                family, v4 && fields[2].toBoolean() && photos.isNotEmpty(),
                design, grid, layoutKey,
            )
        }
    }
}
