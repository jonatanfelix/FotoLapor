package com.fotolapor.poc.layout

import android.util.Base64
import com.fotolapor.poc.docx.CanvasGeometry
import com.fotolapor.poc.docx.TemplateDocument
import com.fotolapor.poc.report.data.AutoLaporSnapshot
import com.fotolapor.poc.report.data.INSPECTION_FORMAT
import com.fotolapor.poc.report.data.PAIR_FORMAT
import com.fotolapor.poc.report.data.PAIR_STAGES
import com.fotolapor.poc.report.data.ReportDesignCatalog
import com.fotolapor.poc.report.data.ReportDensity
import com.fotolapor.poc.report.data.ReportPiece
import com.fotolapor.poc.report.data.show
import com.fotolapor.poc.report.data.displayStages
import com.fotolapor.poc.layout.ReportComposition.Heading
import com.fotolapor.poc.layout.ReportComposition.Treatment
import com.fotolapor.poc.watermark.PhotoWatermarkConfig
import com.fotolapor.poc.watermark.ReportWatermarkSnapshot

/**
 * A session is another native layout, not another PDF renderer. Resolve immutable report
 * data once. The same page objects, crop math, stamped pixels and footer feed preview,
 * PDF export and an interrupted job's retry. No profile, clock or network lookups here.
 */
internal fun LayoutPlanner.composeAutoLapor(
    template: TemplateDocument,
    options: AutoLaporSnapshot,
    photos: List<LayoutPhoto>,
    scalarValues: Map<String, String>,
    reportWatermarkOverride: PhotoWatermarkConfig? = null,
    frozenWatermarkLines: Map<String, List<String>> = emptyMap(),
    preStampedPhotoIds: Set<String> = emptySet(),
): LayoutPlan {
    options.validated()
    val watermark = ReportWatermarkSnapshot.create(template.photoWatermarkDefaults, reportWatermarkOverride)
    val logo = options.logoPngBase64.takeIf { options.show(ReportPiece.BRAND) && it.isNotBlank() }?.let {
        Base64.decode(it, Base64.DEFAULT).also { bytes -> require(bytes.size in 1..9_000) }
    }
    val pages = JobPages(template, options, scalarValues, logo, watermark, preStampedPhotoIds) { photo ->
        watermark.linesForPhoto(photo, frozenWatermarkLines, preStampedPhotoIds)
    }
    val explicitGrid = if (options.designId.isEmpty()) null else ReportDesignCatalog.grid(options)
    val pairs = options.templateId == PAIR_FORMAT
    val extras = mutableListOf<String>()
    val grouped = photos.groupBy { it.category }
    val ordered = options.stages.keys.flatMap { grouped[it].orEmpty() } +
        photos.filterNot { it.category in options.stages }
    val sheets = buildList {
        if (pairs) {
            // A side is never inferred from position. A duplicate or incomplete pair
            // remains visible in the extra section and raises a review warning.
            val complete = photos.filter { !it.pairId.isNullOrBlank() }
                .groupBy { it.pairId }.values.mapNotNull { members ->
                    if (members.size != 2) return@mapNotNull null
                    val before = members.singleOrNull { it.category == "BEFORE" } ?: return@mapNotNull null
                    val after = members.singleOrNull { it.category == "AFTER" } ?: return@mapNotNull null
                    listOf(before, after)
                }
            val pairedIds = complete.flatten().mapTo(mutableSetOf()) { it.id }
            val additional = ordered.filterNot { it.id in pairedIds }
            extras += additional.filter { it.category in setOf("BEFORE", "AFTER") }.map { it.id }
            // A pair is the smallest addressable unit. Four columns = two complete
            // comparisons per row, never four independently sorted photographs.
            val columns = explicitGrid?.columns ?: 2
            complete.chunked(options.photosPerPage / 2).forEach { spread ->
                add(Sheet(spread.chunked(columns / 2).map { it.flatten() }, true))
            }
            additional.chunked(options.photosPerPage).forEach { add(Sheet(it.chunked(columns))) }
        } else {
            ordered.chunked(options.photosPerPage).forEach { group ->
                // Two landscape pictures on portrait A4 read best stacked. Two
                // portrait pictures, or an explicit comparison, stay side by side.
                val columns = explicitGrid?.columns ?: if (group.size == 2 && !options.landscape &&
                    group.all { it.widthPixels > it.heightPixels }) 1 else 2
                add(Sheet(group.chunked(columns)))
            }
        }
    }
    val plan = pages.compose(sheets, photos.size).copy(comparisonOverflowPhotoIds = extras)
    val placed = plan.pages.flatMap { page ->
        page.elements.filterIsInstance<LayoutElement.Photo>().map { it.photo.id }
    }
    require(placed.size == photos.size && placed.toSet().size == photos.size &&
        placed.toSet() == photos.mapTo(mutableSetOf()) { it.id }
    ) { "An AutoLapor document must contain every membership exactly once." }
    return plan
}

private data class Sheet(val rows: List<List<LayoutPhoto>>, val comparison: Boolean = false)
private data class Tile(val photo: LayoutPhoto, val left: Float, val right: Float, val label: String, val lines: List<String>)

private class JobPages(
    template: TemplateDocument,
    private val options: AutoLaporSnapshot,
    private val values: Map<String, String>,
    private val logo: ByteArray?,
    private val watermark: ReportWatermarkSnapshot,
    private val preStampedPhotoIds: Set<String>,
    private val stamp: (LayoutPhoto) -> List<String>,
) {
    private val edition = ReportComposition.forSnapshot(options)
    private val stageNames = options.displayStages
    private val inspection = options.templateId == INSPECTION_FORMAT
    private val pair = options.templateId == PAIR_FORMAT
    private val family = when {
        pair -> "SEBELUM  /  SESUDAH"
        inspection -> "LAPORAN INSPEKSI"
        options.stages.size == 1 -> "DOKUMENTASI FOTO"
        else -> "LAPORAN PEKERJAAN"
    }
    private val base = when {
        pair -> EditorialDesign.CLEANING
        inspection -> EditorialDesign.INSPECTION
        else -> EditorialDesign.GENERAL
    }
    private val accent = if (options.accentHex.isEmpty()) base.ink
        else 0xFF000000.toInt() or options.accentHex.drop(1).toInt(16)
    // Accent is a rule, not an uncontrolled foreground. A pale company colour
    // must not turn labels or captions white on white.
    private val tokens = base.tokens(DocumentDesignTokens.V2, DocumentPalette.DEFAULT).copy(
        titleColor = 0xFF172D2B.toInt(), titleSize = edition?.titlePoints ?: 23f, sectionTracking = 0.03f,
        sectionColor = 0xFF233E37.toInt(), tableHeaderColor = 0xFF243F39.toInt(),
        captionSize = 10.5f, captionColor = 0xFF2C3935.toInt(),
    )
    private val width = if (options.landscape) template.pageHeightPoints else template.pageWidthPoints
    private val height = if (options.landscape) template.pageWidthPoints else template.pageHeightPoints
    private val left = template.pageMargins.leftPoints
    private val right = width - template.pageMargins.rightPoints
    private val top = template.pageMargins.topPoints
    private val footerBottom = height - template.pageMargins.bottomPoints
    private val footer = LayoutRect(left, footerBottom - CanvasGeometry.FOOTER_RESERVE_PT, right, footerBottom)
    private val footerLines = if (!options.show(ReportPiece.NOTES)) emptyList() else
        lines(options.footerNote.replace(Regex("\\s+"), " "), right - left, tokens.metadataSize)
    private val bottom = footer.top - footerLines.size * 13f - 12f
    private val pages = mutableListOf<LayoutPage>()
    private val elements = mutableListOf<LayoutElement>()
    private var y = top
    private var photoNumber = 0
    private var pairNumber = 0

    fun compose(sheets: List<Sheet>, total: Int): LayoutPlan {
        if (edition == null) firstHeader(total) else designedHeader(edition, total, sheets)
        for ((index, sheet) in sheets.withIndex()) {
            // A long caption may have moved to a fresh page. Reuse the remaining
            // space for the next spread, without mixing unpaired evidence into pairs.
            val continuation = edition != null && index > 0 &&
                sheets[index - 1].comparison == sheet.comparison && elements.none { it is LayoutElement.Photo }
            if (index > 0 && !continuation) nextPage()
            if (edition == null) photoSheet(sheet) else designedSheet(sheet, edition)
        }
        finish()
        return LayoutPlan(pages, watermark)
    }

    private fun lines(value: String?, width: Float, size: Float): List<String> =
        if (value.isNullOrBlank()) emptyList() else editorialLines(value, width, size)

    private fun text(
        value: String, x: Float, edge: Float, at: Float, h: Float,
        style: LayoutTextStyle, align: LayoutAlign = LayoutAlign.LEFT, ink: Int? = null,
    ) {
        elements += LayoutElement.Text(value, LayoutRect(x, at, edge, at + h), style, align, ink = ink)
    }

    private fun rule(x: Float, edge: Float, at: Float, h: Float, color: Int = accent) {
        elements += LayoutElement.Box(LayoutRect(x, at, edge, at + h), color)
    }

    private fun finish() {
        rule(left, right, bottom + 6f, 0.8f, tokens.cellBorder)
        footerLines.forEachIndexed { index, line ->
            text(line, left, right, bottom + 11f + index * 13f, 13f, LayoutTextStyle.METADATA)
        }
        require(elements.all {
            val b = it.bounds
            b.left >= left && b.top >= top && b.right <= right && b.bottom <= footer.top
        }) { "AutoLapor content exceeded the page." }
        pages += LayoutPage(
            width, height, elements.withWatermarkPolicy(watermark.config.enabled, preStampedPhotoIds),
            footer, tokens, watermark.config.style,
            origin = if (pages.isEmpty()) LayoutPageOrigin.FLOW else LayoutPageOrigin.OVERFLOW,
        )
        elements.clear()
    }

    private fun nextPage() {
        finish()
        y = top
        val summary = options.show(ReportPiece.SUMMARY)
        val date = options.show(ReportPiece.DATE) && (options.layout == null || !values["TANGGAL"].isNullOrBlank())
        if (summary) {
            rule(left, left + 23f, y + 6f, 3f)
            text(family, left + 33f, right - 160f, y, 16f, LayoutTextStyle.TABLE_HEADER)
        }
        if (date) text(
            values["TANGGAL"].orEmpty(), right - 156f, right, y, 16f, LayoutTextStyle.METADATA, LayoutAlign.RIGHT,
        )
        if (summary || date) y += 20f
        // Body already contains the unabridged title. Never ellipsize the only copy.
        val title = lines(values["JUDUL"], right - left, tokens.bodySize)
        if (title.size in 1..3) for (line in title) {
            text(line, left, right, y, 16f, LayoutTextStyle.BODY)
            y += 16f
        }
        y += 8f
    }

    private fun paragraph(value: String?, style: LayoutTextStyle, lineHeight: Float, x: Float = left) {
        for (line in lines(value, right - x, tokens.size(style))) {
            if (y + lineHeight > bottom) nextPage()
            text(line, x, right, y, lineHeight, style)
            y += lineHeight
        }
    }

    /** Optional fields consume no rows. All fields, including the title and the stage totals,
     * can continue onto a new page, with the same margin and footer budget as the photos. */
    private fun designedHeader(edition: ReportComposition, total: Int, sheets: List<Sheet>) {
        val header = edition.heading
        val center = header == Heading.FOCUS
        val align = if (center) LayoutAlign.CENTER else LayoutAlign.LEFT
        fun write(
            value: String?, style: LayoutTextStyle, height: Float, x: Float = left, end: Float = right,
            alignment: LayoutAlign = align, band: Boolean = false,
        ) {
            val inset = if (band) 10f else 0f
            for (line in lines(value, end - x - inset * 2, tokens.size(style))) {
                if (y + height > bottom) nextPage()
                if (band) rule(x, end, y, height, base.ink)
                text(line, x + inset, end - inset, y, height, style, alignment, if (band) WHITE else null)
                y += height
            }
        }

        val company = options.company.takeIf { options.show(ReportPiece.BRAND) }.orEmpty()
        val contact = options.show(ReportPiece.CONTACT)
        val address = options.address.takeIf { contact }.orEmpty()
        val identity = if (contact) listOf(options.phone, options.email)
            .filter(String::isNotBlank).joinToString("    /    ") else ""
        fun brand() {
            if (logo == null && company.isBlank() && identity.isBlank() && address.isBlank()) return
            val start = y
            val mark = if (header in listOf(Heading.LETTERHEAD, Heading.SITE)) 42f else 32f
            val endMark = header in listOf(Heading.JOURNAL, Heading.INK, Heading.INDEX)
            val x = if (logo != null && !endMark) left + mark + 10f else left
            val edge = if (logo != null && endMark) right - mark - 10f else right
            if (logo != null) {
                val lx = if (endMark) right - mark else left
                elements += LayoutElement.Image("autolapor-profile-logo", logo, LayoutRect(lx, y, lx + mark, y + mark))
            }
            val nameStyle = if (mark > 32f) LayoutTextStyle.SECTION else LayoutTextStyle.TABLE_HEADER
            if (options.layout != null && header == Heading.LETTERHEAD && company.isNotBlank() &&
                (identity.isNotBlank() || address.isNotBlank())) {
                // A real letterhead: organisation and contact details have independent columns.
                // For unusually long content use the normal flowing paragraph path below.
                val split = x + (edge - x) * 0.43f
                val title = lines(company, split - x - 8f, tokens.size(nameStyle))
                val info = listOf(identity, address).flatMap { lines(it, edge - split - 8f, tokens.metadataSize) }
                val height = maxOf(title.size * 16f, info.size * 13f)
                if (y + height < bottom - 72f) {
                    title.forEachIndexed { i, line -> text(line, x, split - 8f, y + i * 16f, 16f, nameStyle) }
                    info.forEachIndexed { i, line ->
                        text(line, split + 8f, edge, y + i * 13f, 13f, LayoutTextStyle.METADATA, LayoutAlign.RIGHT)
                    }
                    y += maxOf(height, if (logo != null) mark else 0f) + 7f
                    return
                }
            }
            write(company, nameStyle, 15f, x, edge, LayoutAlign.LEFT)
            write(identity, LayoutTextStyle.METADATA, 13f, x, edge, LayoutAlign.LEFT)
            write(address, LayoutTextStyle.METADATA, 13f, x, edge, LayoutAlign.LEFT)
            if (logo != null) y = maxOf(y, start + mark)
            y += 7f
        }
        brand()
        if (y + 62f > bottom) nextPage()
        val count = "$total foto"
        val summaryVisible = options.show(ReportPiece.SUMMARY)
        if (summaryVisible) when (header) {
            Heading.FOCUS -> {
                val mid = (left + right) / 2
                rule(mid - 20f, mid + 20f, y, 3f)
                y += 6f
                write("$family    /    $count", LayoutTextStyle.TABLE_HEADER, 15f)
            }
            Heading.INK -> {
                rule(left, right, y, 3f)
                y += 3f
                write("$family      /      $count", LayoutTextStyle.TABLE_HEADER, 19f, band = true)
            }
            Heading.JOURNAL -> {
                rule(left, left + 57f, y, 5f)
                rule(left + 61f, right, y + 4f, 1f, base.ink)
                y += 9f
                text(family, left + 56f, right, y, 15f, LayoutTextStyle.SECTION)
                text(count, left, left + 48f, y, 15f, LayoutTextStyle.TABLE_HEADER)
                y += 16f
            }
            Heading.INDEX -> {
                rule(left, right, y, 19f, base.paper)
                rule(left, left + 4f, y, 19f)
                text(family, left + 10f, right - 88f, y + 2f, 15f, LayoutTextStyle.TABLE_HEADER)
                text(count, right - 85f, right - 8f, y + 2f, 15f, LayoutTextStyle.TABLE_HEADER, LayoutAlign.RIGHT)
                y += 21f
            }
            else -> {
                val letterhead = header == Heading.LETTERHEAD || header == Heading.SITE
                if (letterhead) {
                    rule(left, right, y, 2f)
                    rule(left, right, y + 4f, 0.7f, base.ink)
                    y += 9f
                } else rule(left, left + 23f, y + 6f, 4f)
                text(family, left + if (letterhead) 0f else 33f, right - 94f, y, 16f, LayoutTextStyle.SECTION)
                text(count, right - 90f, right, y, 16f, LayoutTextStyle.TABLE_HEADER, LayoutAlign.RIGHT)
                y += 18f
            }
        }
        write(values["JUDUL"], LayoutTextStyle.TITLE, tokens.titleSize + 8f,
            if (summaryVisible && header == Heading.JOURNAL) left + 56f else left, band = header == Heading.INK)
        if (header == Heading.INK) y += 4f
        fun fact(key: String) = values[key]?.takeIf { it.isNotBlank() && it != "-" }
        val location = fact("LOKASI")?.takeIf { options.show(ReportPiece.LOCATION) }
        val info = buildList {
            if (options.show(ReportPiece.DATE)) fact("TANGGAL")?.let { add(it) }
            if (options.show(ReportPiece.STAFF)) fact("PETUGAS")?.let {
                add((if (inspection) "Inspektor: " else "Petugas: ") + it)
            }
            if (options.show(ReportPiece.CUSTOMER) && options.customer.isNotBlank()) add("Pelanggan: " + options.customer)
            if (header != Heading.SITE && location != null) add("Lokasi: $location")
        }
        if (header == Heading.SITE && location != null) {
            write("Lokasi: $location", LayoutTextStyle.SECTION, 17f, band = options.layout != null)
        }
        write(info.joinToString("    /    "), LayoutTextStyle.METADATA, 15f)
        if (header == Heading.INVENTORY && summaryVisible && options.show(ReportPiece.STAGE)) {
            val counts = sheets.flatMap { it.rows }.flatten().groupingBy { it.category }.eachCount()
            val summary = options.stages.mapNotNull { (key, label) -> counts[key]?.let { "$label  $it" } }
            if (summary.isNotEmpty()) {
                y += 5f
                write(summary.joinToString("       /       "), LayoutTextStyle.TABLE_HEADER, 18f, band = true)
            }
        }
        if (options.show(ReportPiece.NOTES)) fact("CATATAN")?.let {
            if (y + 37f > bottom) nextPage()
            y += 4f
            write("CATATAN", LayoutTextStyle.TABLE_HEADER, 15f, alignment = LayoutAlign.LEFT)
            write(it, LayoutTextStyle.CAPTION, 15f, alignment = LayoutAlign.LEFT)
        }
        y += if (header == Heading.INDEX) 8f else 12f
    }

    /** Plan whole logical rows first. Dense grids are an upper bound: a short landscape
     * sheet moves a row intact rather than shrinking labels or dividing a comparison. */
    private fun designedSheet(sheet: Sheet, edition: ReportComposition) {
        val grid = ReportDesignCatalog.grid(options)
        val layout = options.layout
        val fixed = layout?.adaptive == false
        val vertical = edition.stackedPair(sheet.comparison, grid)
        val rows = when {
            vertical -> sheet.rows.single().map { listOf(it) }
            // Only an explicitly adaptive, partial spread may use empty rows to
            // enlarge horizontal evidence. A one-row grid always stays one row.
            !pair && layout?.adaptive == true && !options.landscape && grid.columns > 1 &&
                sheet.rows.sumOf { it.size } <= grid.rows &&
                sheet.rows.all { row -> row.all { it.widthPixels > it.heightPixels } } ->
                sheet.rows.flatMap { row -> row.map { listOf(it) } }
            else -> sheet.rows
        }
        val gridRows = if (vertical) 2 else grid.rows
        val gridCols = if (vertical) 1 else grid.columns
        val fourRows = if (layout == null) sheet.rows.size == 4 else gridRows == 4
        val baseGap = if (fourRows) minOf(edition.gap, 8f) else edition.gap
        val gap = when (layout?.density) {
            ReportDensity.OPEN -> baseGap + 6f
            ReportDensity.COMPACT -> maxOf(4f, baseGap * 0.54f)
            else -> baseGap
        }
        val minImage = when {
            layout != null && fourRows && !options.landscape -> 72f
            fourRows && !options.landscape -> 80f
            else -> 90f
        }
        val photoRows = rows.mapIndexed { index, row ->
            val columns = if (fixed) gridCols else row.size
            val tileWidth = (right - left - (columns - 1) * gap) / columns
            val stagger = if (layout?.adaptive == true && row.size == 2 && edition.treatment == Treatment.FOLIO)
                tileWidth * (if (index % 2 == 0) 0.18f else -0.18f) else 0f
            row.mapIndexed { column, photo ->
                if (sheet.comparison && (if (vertical) index == 0 else column % 2 == 0)) pairNumber++
                val x = left + column * (tileWidth + gap) + if (column == 1) stagger else 0f
                val width = tileWidth + if (column == 0) stagger else -stagger
                val number = if (sheet.comparison) pairNumber else ++photoNumber
                val rawStage = stageNames[photo.category] ?: "Foto tambahan"
                val stage = if (layout == null) rawStage else rawStage.trim().replace(Regex("\\s+"), " ")
                val isExtra = pair && !sheet.comparison
                val unpaired = isExtra && photo.category in PAIR_SIDES
                val required = PAIR_STAGES[photo.category]?.takeIf { pair && layout != null }
                val side = when {
                    required == null -> stage
                    !options.show(ReportPiece.STAGE) || stage in PAIR_STAGES.values -> required
                    else -> "$required: $stage"
                }
                val label = when {
                    unpaired -> "Belum berpasangan  /  $side"
                    isExtra && stage != "Foto tambahan" -> "Foto tambahan  /  $stage"
                    else -> side
                }
                ReportTile(
                    photo, x, minOf(x + width, right), number, label,
                    if (isExtra) Treatment.NUMBERED else edition.treatment, sheet.comparison, layout, unpaired,
                )
            }
        }
        val tiles = photoRows.flatten()
        val labelHeight = tiles.maxOf { it.labelHeight }
        val minCaption = if (layout == null || tiles.any { it.underLines > 0 }) ReportTile.LINE else 0f
        val minHeight = minImage + labelHeight + minCaption
        if (vertical && bottom - y < minHeight * 2 + gap) nextPage()
        val overflow = mutableListOf<Pair<ReportTile, Int>>()
        var row = 0
        while (row < photoRows.size) {
            if (bottom - y < minHeight) nextPage()
            val capacity = ((bottom - y + gap) / (minHeight + gap)).toInt()
            val onPage = minOf(photoRows.size - row, capacity)
            check(onPage > 0 && (!vertical || onPage == 2)) { "Halaman terlalu kecil untuk susunan pilihan." }
            // In fixed mode empty cells still have a budget. Never widen the last
            // row or enlarge the last photograph merely because slots are empty.
            val slots = if (fixed) minOf(gridRows, capacity) else onPage
            val allocation = (bottom - y - (slots - 1) * gap) / slots
            repeat(onPage) {
                val cells = photoRows[row++]
                val maxCaption = cells.maxOf { it.underLines }
                val fit = ((allocation - labelHeight - minImage) / ReportTile.LINE).toInt().coerceAtLeast(1)
                val lineCount = minOf(fit, maxCaption)
                val frameH = allocation - labelHeight - lineCount * ReportTile.LINE
                val imageH = if (fixed) frameH else minOf(frameH, cells.maxOf { it.naturalHeight })
                val lead = minOf(32f, (frameH - imageH) * 0.2f)
                for (tile in cells) {
                    val n = tile.draw(elements, y + lead + (labelHeight - tile.labelHeight), imageH, lineCount,
                        base, accent, stamp(tile.photo), tile.photo.id in preStampedPhotoIds)
                    if (n < tile.lines.size) overflow += tile to n
                }
                y += allocation + gap
            }
        }
        // Preserve every word, but don't split paired rows across caption pages or repeat
        // evidence. An ordinal ties overflow explicitly to the original image and side.
        for ((tile, first) in overflow) {
            val rest = lines(tile.lines.drop(first).joinToString("\n"), right - left, tokens.captionSize)
            var offset = 0
            while (offset < rest.size) {
                if (bottom - y < 20f + ReportTile.LINE) nextPage()
                val heading = if (tile.reference.isBlank()) "Keterangan lanjutan" else tile.reference + "  /  lanjutan"
                text(heading, left, right, y, 16f, LayoutTextStyle.TABLE_HEADER)
                y += 20f
                val n = minOf(rest.size - offset, ((bottom - y) / ReportTile.LINE).toInt())
                check(n > 0)
                repeat(n) {
                    text(rest[offset++], left, right, y, ReportTile.LINE, LayoutTextStyle.CAPTION)
                    y += ReportTile.LINE
                }
                y += gap
            }
        }
    }

    private fun firstHeader(total: Int) {
        val companyLeft = left + if (logo != null) 54f else 0f
        if (logo != null) elements += LayoutElement.Image(
            "autolapor-profile-logo", logo, LayoutRect(left, y, left + 42f, y + 42f),
        )
        text(family, companyLeft, right - 96f, y, 15f, LayoutTextStyle.SECTION)
        text("$total foto", right - 90f, right, y, 15f, LayoutTextStyle.TABLE_HEADER, LayoutAlign.RIGHT)
        y += 18f
        paragraph(options.company, LayoutTextStyle.TABLE_HEADER, 14f, companyLeft)
        paragraph(
            listOf(options.phone, options.email).filter(String::isNotBlank).joinToString("    /    "),
            LayoutTextStyle.METADATA, 13f, companyLeft,
        )
        paragraph(options.address, LayoutTextStyle.METADATA, 13f, companyLeft)
        y = maxOf(y, if (logo == null) top else top + 42f) + 7f
        if (y + 16f > bottom) nextPage()
        rule(left, right, y, 2.5f)
        y += 13f
        paragraph(values["JUDUL"], LayoutTextStyle.TITLE, 29f)
        if (options.showMetadata) {
            y += 4f
            val info = buildList {
                add(values["TANGGAL"].orEmpty())
                values["PETUGAS"]?.takeIf { it.isNotBlank() && it != "-" }?.let {
                    add((if (inspection) "Inspektor: " else "Petugas: ") + it)
                }
                if (options.customer.isNotBlank()) add("Pelanggan: " + options.customer)
                values["LOKASI"]?.takeIf(String::isNotBlank)?.let { add("Lokasi: $it") }
            }
            paragraph(info.joinToString("    /    "), LayoutTextStyle.BODY, 16f)
        }
        if (!values["CATATAN"].isNullOrBlank()) {
            y += 7f
            if (y + 32f > bottom) nextPage()
            paragraph("CATATAN", LayoutTextStyle.TABLE_HEADER, 15f)
            paragraph(values["CATATAN"], LayoutTextStyle.CAPTION, LINE)
        }
        y += 13f
    }

    private fun photoSheet(sheet: Sheet) {
        val rows = sheet.rows
        for ((rowIndex, row) in rows.withIndex()) {
            val paired = sheet.comparison
            if (paired) pairNumber++
            val tileWidth = (right - left - (row.size - 1) * GAP) / row.size
            val tiles = row.mapIndexed { index, photo ->
                val x = left + index * (tileWidth + GAP)
                val stage = stageNames[photo.category] ?: "Foto tambahan"
                val label = when {
                    paired -> "Pasangan $pairNumber   /   $stage"
                    pair -> if (stage == "Foto tambahan") stage else "Foto tambahan   /   $stage"
                    else -> (++photoNumber).toString().padStart(2, '0') + "    /    " + stage
                }
                Tile(photo, x, minOf(x + tileWidth, right), label, lines(photo.caption, tileWidth, tokens.captionSize))
            }
            val maxLines = tiles.maxOf { it.lines.size }
            // Reserve a meaningful first fragment with every image. A huge text
            // cannot steal a neighbouring tile or cause the picture to be repeated.
            val minimum = 110f + LABEL + minOf(maxLines, 3) * LINE
            if (y + minimum > bottom) nextPage()
            val remainingRows = rows.size - rowIndex
            val share = (bottom - y - (remainingRows - 1) * GAP) / remainingRows
            val allocation = if (share < minimum) bottom - y else share
            val captionCount = minOf(maxLines, ((allocation - LABEL - 106f) / LINE).toInt().coerceAtLeast(0))
            val imageHeight = allocation - LABEL - captionCount * LINE
            require(imageHeight >= 100f) { "Insufficient space for a photo." }
            for (tile in tiles) {
                val photo = tile.photo
                val isAfter = paired && photo.category == "AFTER"
                val labelRect = LayoutRect(tile.left, y, tile.right, y + 19f)
                if (paired) {
                    elements.addComparisonLabel(tile.label, labelRect, tokens, !isAfter)
                } else {
                    rule(tile.left, tile.left + 3f, y + 2f, 12f)
                    text(tile.label, tile.left + 9f, tile.right, y, 17f, LayoutTextStyle.SECTION)
                }
                val frame = LayoutRect(tile.left, y + LABEL, tile.right, y + LABEL + imageHeight)
                val image = LayoutElement.Photo(
                    photo, FitMode.valueOf(photo.placement.fitMode.name), frame, stamp(photo), showBorder = false,
                )
                elements += image
                caption(tile, frame.bottom, 0, captionCount)
            }
            y += allocation + GAP
            var offset = captionCount
            while (offset < maxLines) {
                nextPage()
                val count = minOf(maxLines - offset, ((bottom - y - LABEL) / LINE).toInt())
                require(count > 0)
                tiles.filter { it.lines.size > offset }.forEach { tile ->
                    text(tile.label + " (lanjutan)", tile.left, tile.right, y, 17f, LayoutTextStyle.TABLE_HEADER)
                    caption(tile, y + LABEL, offset, count)
                }
                y += LABEL + count * LINE + GAP
                offset += count
            }
        }
    }

    private fun caption(tile: Tile, at: Float, offset: Int, count: Int) {
        for (i in offset until minOf(tile.lines.size, offset + count)) {
            text(tile.lines[i], tile.left, tile.right, at + (i - offset) * LINE, LINE, LayoutTextStyle.CAPTION)
        }
    }

    companion object {
        private val PAIR_SIDES = setOf("BEFORE", "AFTER")
        private val WHITE = 0xFFFFFFFF.toInt()
        private const val LINE = 16f
        private const val GAP = 16f
        private const val LABEL = 22f
    }
}
