package com.fotolapor.poc.report.data

import java.text.Normalizer
import java.util.Locale

// Keys, not editable labels or list positions, determine the two comparison sides.
private val separators = Regex("[^\\p{L}\\p{M}\\p{Nd}]+")
private val formatChars = Regex("\\p{Cf}")

private fun conflictsWithSide(id: String, label: String): Boolean {
    val words = Normalizer.normalize(label, Normalizer.Form.NFKC)
        .lowercase(Locale.ROOT).replace(formatChars, "").split(separators)
    return words.any { word ->
        when (word) {
            "before", "sebelum" -> id != "BEFORE"
            "after", "sesudah" -> id != "AFTER"
            else -> false
        }
    }
}

/** Write policy, intentionally not part of snapshot validation, decoding, or preset loading. */
internal fun AutoLaporSnapshot.requireSafeComparisonNames() {
    if (templateId != PAIR_FORMAT) return
    stages.forEach { (key, label) ->
        require(!conflictsWithSide(key, label)) {
            "Periksa tahap ${SERVICE_STAGES.getValue(key)}. Nama Sebelum dan Sesudah hanya untuk sisi yang sesuai."
        }
    }
}

/** Never rewrite old JSON. A contradictory historical name must not mislabel the evidence. */
internal val AutoLaporSnapshot.displayStages: Map<String, String>
    get() = if (templateId != PAIR_FORMAT) stages else stages.mapValues { (key, raw) ->
        if (conflictsWithSide(key, raw)) SERVICE_STAGES.getValue(key) else raw
    }
