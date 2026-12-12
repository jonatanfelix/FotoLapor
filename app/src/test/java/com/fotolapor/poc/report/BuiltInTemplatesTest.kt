package com.fotolapor.poc.report

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BuiltInTemplatesTest {
    @Test fun builtInDefinitionsAreCanonicalVersionedAndDeterministicallyHashed() {
        val templates = BuiltInTemplates.all
        assertEquals(8, templates.size)
        assertEquals(listOf("Kunjungan Sales", "Teknisi AC", "Progres Proyek", "Inspeksi Lokasi", "Cleaning Service", "Maintenance", "Instalasi Perangkat", "Dokumentasi Umum"), templates.map { it.name })
        assertEquals(8, templates.map { it.id }.toSet().size)
        assertTrue(templates.all { it.schemaVersion == 1 })
        assertEquals(listOf(4, 4, 3, 4, 4, 4, 4, 5), templates.map { it.contentRevision })
        assertTrue(templates.all { it.sha256 == BuiltInTemplates.sha256(it.canonicalDefinition) && it.sha256.length == 64 })
        assertTrue(templates.all {
            it.metadataFields == listOf("JUDUL", "TANGGAL", "PETUGAS", "LOKASI", "CATATAN")
        })
        assertEquals(
            listOf(
                listOf("KUNJUNGAN", "Tujuan", "Hasil", "Tindak lanjut"),
                listOf("PEMERIKSAAN AC", "Keluhan", "Pemeriksaan", "Tindakan", "Hasil"),
                listOf("PROGRES PROYEK", "Pekerjaan", "Capaian", "Kendala", "Tindak lanjut"),
                listOf("INSPEKSI LOKASI", "Area", "Temuan", "Tindakan yang diperlukan"),
                listOf("PEKERJAAN KEBERSIHAN", "Area", "Kegiatan", "Kondisi akhir"),
                listOf("PEMELIHARAAN", "Aset", "Kondisi", "Tindakan", "Status"),
                listOf("INSTALASI PERANGKAT", "Perangkat", "Lokasi pemasangan", "Pengujian", "Hasil"),
                listOf("DOKUMENTASI UMUM", "Kegiatan", "Catatan"),
            ),
            templates.map { it.sectionHeadings },
        )
        assertNotEquals(templates[0].sha256, templates[1].sha256)
    }


    @Test fun builtInReportsDefaultToLiveDateAndTimeWatermarks() {
        assertTrue(
            BuiltInTemplates.all.all {
                it.photoWatermarkDefaults.enabled &&
                    it.photoWatermarkDefaults.includeDate &&
                    it.photoWatermarkDefaults.includeTime
            },
        )
    }
    @Test fun visualLayoutsUseNewImmutableRevisionsAndKeepPreviouslyPinnedDefinitions() {
        val revisions = listOf(
            "builtin.sales" to 1,
            "builtin.ac" to 1,
            "builtin.ac" to 2,
            "builtin.progress" to 1,
            "builtin.inspection" to 1,
        )
        revisions.forEach { (id, revision) ->
            val stored = BuiltInTemplates.allRevisions.single {
                it.id == id && it.contentRevision == revision
            }
            assertEquals(stored, BuiltInTemplates.resolve(id, revision, stored.sha256))
            assertEquals("generic", stored.layoutId)
        }
        assertEquals("sales-v3-folio-1", BuiltInTemplates.all.single { it.id == "builtin.sales" }.layoutId)
        assertEquals("ac-service-v2-folio-1", BuiltInTemplates.all.single { it.id == "builtin.ac" }.layoutId)
        assertEquals("construction-progress-v2-folio-1", BuiltInTemplates.all.single { it.id == "builtin.progress" }.layoutId)
        assertEquals("warehouse-inspection-v3-folio-1", BuiltInTemplates.all.single { it.id == "builtin.inspection" }.layoutId)
        assertEquals("cleaning-v3-folio-1", BuiltInTemplates.all.single { it.id == "builtin.cleaning" }.layoutId)
        assertEquals("maintenance-v3-folio-1", BuiltInTemplates.all.single { it.id == "builtin.maintenance" }.layoutId)
        assertEquals("installation-v3-folio-1", BuiltInTemplates.all.single { it.id == "builtin.installation" }.layoutId)
        assertEquals("general-v4-folio-1", BuiltInTemplates.all.single { it.id == "builtin.general" }.layoutId)
        listOf(
            "builtin.cleaning" to "cleaning-v2",
            "builtin.installation" to "installation-v2",
            "builtin.general" to "general-v2",
        ).forEach { (id, layoutId) ->
            val previous = BuiltInTemplates.allRevisions.single {
                it.id == id && it.contentRevision == 2
            }
            assertEquals(layoutId, previous.layoutId)
            assertEquals(previous, BuiltInTemplates.resolve(id, 2, previous.sha256))
        }
    }

    @Test fun acJourneyCategoriesHaveANewRevisionWithoutReplacingPinnedContent() {
        val current = BuiltInTemplates.all.single { it.id == "builtin.ac" }
        assertEquals(4, current.contentRevision)
        assertEquals(listOf("BEFORE", "PROCESS", "AFTER"), current.photoCategoryIds)
        assertTrue(current.canonicalDefinition.contains("\"categoryIds\":[\"BEFORE\",\"PROCESS\",\"AFTER\"]"))

        val legacy = BuiltInTemplates.allRevisions.single {
            it.id == "builtin.ac" && it.contentRevision == 1
        }
        val previous = BuiltInTemplates.allRevisions.single {
            it.id == "builtin.ac" && it.contentRevision == 2
        }
        assertEquals(listOf("ALL"), legacy.photoCategoryIds)
        assertEquals(listOf("BEFORE", "PROCESS", "AFTER"), previous.photoCategoryIds)
        assertEquals(legacy, BuiltInTemplates.resolve(legacy.id, 1, legacy.sha256))
        assertEquals(previous, BuiltInTemplates.resolve(previous.id, 2, previous.sha256))
        assertNotEquals(legacy.sha256, current.sha256)
        assertNotEquals(previous.sha256, current.sha256)
    }

}
