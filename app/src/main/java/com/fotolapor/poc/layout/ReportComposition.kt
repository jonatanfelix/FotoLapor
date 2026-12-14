package com.fotolapor.poc.layout

import com.fotolapor.poc.report.data.AutoLaporSnapshot
import com.fotolapor.poc.report.data.ReportGrid

/** A spread describes structure, not a new renderer. Photo pixels and type are always
 * composed by LayoutPlanner and passed to the standard preview/export painters.
 * The frozen snapshot version and stable design ID together select the layout edition. */
internal data class ReportComposition(
    val heading: Heading,
    val treatment: Treatment,
    val gap: Float = 12f,
    val titlePoints: Float = 22f,
) {
    enum class Heading { FOCUS, RULE, INK, INDEX, LETTERHEAD, JOURNAL, INVENTORY, SITE }

    enum class Treatment {
        LEGEND, NUMBERED, NOTES_RIGHT, INDEX, SIGNATURE, FOLIO,
        MIRROR, SIDES, VERTICAL, PAIR_RAIL, PAIR_NOTES, PAIR_SIGN,
        STAGE, NOTES_LEFT, DETAIL, CONDITION, TIMELINE, SITE,
    }

    companion object {
        fun forSnapshot(options: AutoLaporSnapshot): ReportComposition? = when (options.designId) {
            "" -> null // Historical v1 documents use their frozen composition.
            "doc.full" -> ReportComposition(Heading.FOCUS, Treatment.LEGEND, 14f, 26f)
            "doc.classic" -> ReportComposition(Heading.RULE, Treatment.NUMBERED)
            "doc.story" -> ReportComposition(Heading.INK, Treatment.NOTES_RIGHT, 16f)
            "doc.contact" -> ReportComposition(Heading.INDEX, Treatment.INDEX, 7f, 18f)
            "doc.corporate" -> ReportComposition(Heading.LETTERHEAD, Treatment.SIGNATURE, 15f)
            "doc.editorial" -> ReportComposition(Heading.JOURNAL, Treatment.FOLIO, 18f, 28f)

            "pair.large" -> ReportComposition(Heading.FOCUS, Treatment.MIRROR, 9f, 25f)
            "pair.side" -> ReportComposition(Heading.RULE, Treatment.SIDES)
            "pair.vertical" -> ReportComposition(Heading.INK, Treatment.VERTICAL)
            "pair.multi" -> ReportComposition(Heading.INDEX, Treatment.PAIR_RAIL, 8f, 18f)
            "pair.notes" -> ReportComposition(Heading.JOURNAL, Treatment.PAIR_NOTES, 14f)
            "pair.corporate" -> ReportComposition(Heading.LETTERHEAD, Treatment.PAIR_SIGN, 16f)

            "inspect.overview" -> ReportComposition(Heading.INVENTORY, Treatment.STAGE, 12f, 21f)
            "inspect.findings" -> ReportComposition(Heading.RULE, Treatment.NOTES_LEFT, 16f)
            "inspect.detail" -> ReportComposition(Heading.FOCUS, Treatment.DETAIL, 13f, 25f)
            "inspect.conditions" -> ReportComposition(Heading.INDEX, Treatment.CONDITION, 8f, 18f)
            "inspect.action" -> ReportComposition(Heading.INK, Treatment.TIMELINE, 15f)
            "inspect.site" -> ReportComposition(Heading.SITE, Treatment.SITE, 15f, 23f)
            else -> error("Desain laporan tidak dikenal.")
        }
    }

    fun stackedPair(comparison: Boolean, grid: ReportGrid) =
        comparison && treatment == Treatment.VERTICAL && grid == ReportGrid.PAIR_1
}
