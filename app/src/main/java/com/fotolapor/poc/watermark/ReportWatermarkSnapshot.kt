package com.fotolapor.poc.watermark

/** Resolved once for a report; later template-default changes cannot change this value. */
class ReportWatermarkSnapshot private constructor(
    val config: PhotoWatermarkConfig
) {
    fun linesFor(metadata: PhotoWatermarkMetadata): List<String> {
        if (!config.enabled) return emptyList()
        return buildList(7) {
            addIfSelected(config.includeDate, metadata.date)
            addIfSelected(config.includeTime, metadata.time)
            addIfSelected(config.includeLocation, metadata.location)
            addIfSelected(config.includeGps, metadata.gps)
            addIfSelected(config.includeStaff, metadata.staff)
            addIfSelected(config.includeJob, metadata.job)
            addIfSelected(config.includeNote, metadata.note)
        }
    }

    private fun MutableList<String>.addIfSelected(selected: Boolean, value: String?) {
        if (!selected || value.isNullOrBlank()) return
        val normalized = buildString(value.length) {
            value.forEach { append(if (it.isISOControl()) ' ' else it) }
        }.trim()
        if (normalized.isNotEmpty()) add(normalized)
    }

    companion object {
        /** A report override replaces defaults; without one, the template value is copied once. */
        @JvmStatic
        fun create(
            templateDefaults: PhotoWatermarkConfig,
            reportOverride: PhotoWatermarkConfig? = null
        ): ReportWatermarkSnapshot = ReportWatermarkSnapshot(
            (reportOverride ?: templateDefaults).copy()
        )
    }
}
