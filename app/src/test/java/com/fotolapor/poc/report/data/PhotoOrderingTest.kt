package com.fotolapor.poc.report.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PhotoOrderingTest {
    @Test fun autoUsesCaptureTimeWithImportedAtFallbackAndPhotoIdTieBreak() {
        val photos = listOf(
            photo("capture-later", captureTime = 200L, importedAt = 1L, sortOrder = 0),
            photo("missing-b", captureTime = null, importedAt = 300L, sortOrder = 1),
            photo("capture-a", captureTime = 200L, importedAt = 999L, sortOrder = 2),
            photo("missing-a", captureTime = null, importedAt = 300L, sortOrder = 3),
        )

        assertEquals(
            listOf("capture-a", "capture-later", "missing-a", "missing-b"),
            PhotoOrdering.ordered(photos, PhotoOrderMode.AUTO).map { it.id },
        )
    }

    @Test fun manualOrderUsesThePersistedCompleteSequenceRatherThanCaptureTimes() {
        val photos = listOf(
            photo("later", captureTime = 200L, importedAt = 1L, sortOrder = 1),
            photo("first", captureTime = null, importedAt = 500L, sortOrder = 0),
            photo("last", captureTime = 1L, importedAt = 1L, sortOrder = 2),
        )

        assertEquals(
            listOf("first", "later", "last"),
            PhotoOrdering.ordered(photos, PhotoOrderMode.MANUAL).map { it.id },
        )
    }

    @Test fun movingOnePhotoProducesACompleteSequenceWithoutChangingOtherIds() {
        assertEquals(
            listOf("b", "c", "a"),
            PhotoOrdering.move(listOf("a", "b", "c"), fromIndex = 0, toIndex = 2),
        )
    }

    private fun photo(
        id: String,
        captureTime: Long?,
        importedAt: Long,
        sortOrder: Int,
    ) = PhotoEntity(
        id = id,
        reportId = "report",
        sourceRelativePath = "photos/$id.jpg",
        sourceKind = "PICKER_IMPORT",
        sourceSha256 = "hash-$id",
        mimeType = "image/jpeg",
        byteSize = 1L,
        pixelWidth = 1,
        pixelHeight = 1,
        captureTimeUtcEpochMs = captureTime,
        importedAtEpochMs = importedAt,
        orientationDegrees = 0,
        sortOrder = sortOrder,
        processingStatus = "SOURCE_SAVED",
    )
}
