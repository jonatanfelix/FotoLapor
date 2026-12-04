package com.fotolapor.poc.report.data

internal enum class PhotoOrderMode {
    AUTO,
    MANUAL,

    ;

    companion object {
        fun fromStored(value: String): PhotoOrderMode =
            entries.firstOrNull { it.name == value }
                ?: throw IllegalStateException("Mode urutan laporan tidak valid.")
    }
}

internal object PhotoOrdering {
    private val autoComparator = Comparator<PhotoEntity> { left, right ->
        val leftTime = left.captureTimeUtcEpochMs ?: left.importedAtEpochMs
        val rightTime = right.captureTimeUtcEpochMs ?: right.importedAtEpochMs
        leftTime.compareTo(rightTime).takeIf { it != 0 } ?: left.id.compareTo(right.id)
    }

    private val manualComparator = Comparator<PhotoEntity> { left, right ->
        left.sortOrder.compareTo(right.sortOrder).takeIf { it != 0 } ?: left.id.compareTo(right.id)
    }

    fun ordered(photos: List<PhotoEntity>, mode: PhotoOrderMode): List<PhotoEntity> =
        photos.sortedWith(if (mode == PhotoOrderMode.AUTO) autoComparator else manualComparator)

    fun move(ids: List<String>, fromIndex: Int, toIndex: Int): List<String> {
        require(fromIndex in ids.indices && toIndex in ids.indices) { "Posisi foto tidak valid." }
        if (fromIndex == toIndex) return ids
        return ids.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
    }
}
