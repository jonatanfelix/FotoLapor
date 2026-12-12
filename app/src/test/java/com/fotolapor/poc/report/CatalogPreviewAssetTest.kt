package com.fotolapor.poc.report

import org.junit.Assert.assertEquals
import org.junit.Test

class CatalogPreviewAssetTest {
    @Test fun bundledPhotosFollowTheTypeOfWorkRatherThanAccidentalSubstrings() {
        fun sample(caption: String) = previewAssetForCaption(caption, 0).substringAfterLast('/')
        assertEquals("air-conditioning-equipment.jpg", sample("Proses servis AC #02"))
        assertEquals("construction-interior.jpg", sample("Proyek lantai 2"))
        assertEquals("warehouse-shelves.jpg", sample("Rak penyimpanan"))
        assertEquals("warehouse-panorama.jpg", sample("Acara pemasangan sensor gerak"))
    }
}
