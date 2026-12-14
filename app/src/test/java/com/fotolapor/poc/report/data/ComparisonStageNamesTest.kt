package com.fotolapor.poc.report.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ComparisonStageNamesTest {
    private val pairs = AutoLaporSnapshot(templateId = PAIR_FORMAT, stages = SERVICE_STAGES)

    @Test fun rejectOppositeSideAndReservedProcessAtSaveNotDecode() {
        for ((id, bad) in listOf("BEFORE" to " SesuDAH! ", "AFTER" to "BEFORE",
            "PROCESS" to "  after ", "PROCESS" to "Foto sebelum", "AFTER" to "Sebe\u200blum")) {
            val old = pairs.copy(stages = SERVICE_STAGES + (id to bad)).validated()
            assertTrue(runCatching { old.requireSafeComparisonNames() }.isFailure)
            assertEquals(SERVICE_STAGES, old.displayStages)
            assertEquals(bad, old.stages[id])
        }
        val swapped = pairs.copy(stages = linkedMapOf("AFTER" to "Sebelum", "BEFORE" to "Sesudah")).validated()
        assertTrue(runCatching { swapped.requireSafeComparisonNames() }.isFailure)
        assertEquals(listOf("Sesudah", "Sebelum"), swapped.displayStages.values.toList())
    }

    @Test fun customNamesAndUnrelatedReportFamiliesAreNotReclassified() {
        val custom = pairs.copy(stages = linkedMapOf("BEFORE" to "Awal", "AFTER" to "Hasil",
            "PROCESS" to "Aftermarket"))
        custom.requireSafeComparisonNames()
        assertEquals(custom.stages, custom.displayStages)
        val work = AutoLaporSnapshot(stages = mapOf("PROCESS" to "Sebelum"))
        work.requireSafeComparisonNames()
        assertEquals(work.stages, work.displayStages)
        pairs.requireSafeComparisonNames()
    }
}
