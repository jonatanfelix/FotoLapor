package com.fotolapor.poc.report

/** Presentation only. Never use a title as a path or replace the job/attempt binding. */
internal fun reportPdfDisplayName(title: String, jobDate: String): String {
    // Preserve non-Latin titles and emoji. Avoid path separators, control/bidi tricks,
    // invalid Windows file characters and repeated file extensions on downloaded copies.
    val clean = title.replace(Regex("""[\\/:*?"<>|\p{Cc}\u202A-\u202E\u2066-\u2069]"""), " ")
        .replace(Regex("""\s+"""), " ")
        .trim(' ', '.', '-')
        .replace(Regex("""(?i)(\.pdf)+$"""), "")
        .trim(' ', '.', '-')
    val stem = buildString {
        var bytes = 0
        var pos = 0
        while (pos < clean.length) {
            val next = clean.codePointAt(pos)
            val length = when {
                next <= 0x7F -> 1
                next <= 0x7FF -> 2
                next <= 0xFFFF -> 3
                else -> 4
            }
            if (bytes + length > 160) break
            appendCodePoint(next)
            bytes += length
            pos += Character.charCount(next)
        }
    }.trimEnd(' ', '.', '-').ifEmpty { "Laporan" }
    val date = jobDate.takeIf { it.matches(Regex("""\d{4}-\d{2}-\d{2}""")) && it !in stem }
    return "FotoLapor - $stem" + (date?.let { " - $it" }.orEmpty()) + ".pdf"
}
