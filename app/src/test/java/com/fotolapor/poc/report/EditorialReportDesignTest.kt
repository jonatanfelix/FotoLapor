package com.fotolapor.poc.report

import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.layout.LayoutPhoto
import com.fotolapor.poc.layout.LayoutPlanner
import com.fotolapor.poc.report.data.ReportFieldValueCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EditorialReportDesignTest {
    @Test fun inspectionAlwaysKeepsUnansweredCriteriaAndActualFindingsDistinct() {
        val template = BuiltInTemplates.all.single { it.id == "builtin.inspection" }
        val values = mapOf("JUDUL" to "Gudang", "PETUGAS" to "Ardi")
        val document = ReportPreviewCompiler.builtInTemplateDocument(template, values, sampleData = false)
        val field = document.formFields.single { it.fieldId == "inspection-findings" }
        val encoded = ReportFieldValueCodec.encodeRepeatableRowsDraft(
            field, listOf(listOf("R-22", "Barat", "Panel retak", "Minor", "Perbaiki")),
        )
        for (count in listOf(0, 1, 9)) {
            val photos = List(count) { LayoutPhoto("foto-$it", "ALL", 1024, 768) }
            val answers = if (count == 0) emptyMap() else mapOf(
                "inspection-area" to "Depo utara",
                "inspection-findings" to encoded,
            )
            val plan = LayoutPlanner.create(
                template = document, photos = photos, scalarValues = values, reportFieldValues = answers,
            )
            val elements = plan.pages.flatMap { it.elements }
            val words = elements.filterIsInstance<LayoutElement.Text>().map { it.text }
            val rendered = words.joinToString(" ")
            assertEquals(3, words.count { it == "Belum diperiksa" })
            val checklist = plan.pages.single { page -> page.elements.any {
                it is LayoutElement.Text && it.text == "CHECKLIST KONDISI"
            } }
            val statuses = checklist.elements.filterIsInstance<LayoutElement.Text>()
                .filter { it.text == "Belum diperiksa" }
            assertEquals(3, statuses.size)
            assertEquals(1, statuses.map { it.bounds.top }.distinct().size)
            for (name in listOf("CHECKLIST KONDISI", "Kebersihan", "Keamanan", "Kondisi Rak")) {
                assertEquals(name, 1, words.count { it == name })
            }
            assertFalse(rendered.contains("Area tertata"))
            assertFalse(rendered.contains("Satu temuan minor"))
            if (count > 0) {
                for (answer in listOf("Depo utara", "R-22", "Panel retak", "Perbaiki")) {
                    assertTrue("$answer in $rendered", rendered.contains(answer))
                }
                val lastPhoto = elements.indexOfLast { it is LayoutElement.Photo }
                assertTrue(lastPhoto >= 0 && lastPhoto < elements.indexOfFirst {
                    it is LayoutElement.Text && it.text == "CHECKLIST KONDISI"
                })
            }
        }
    }
    @Test fun exceptionallyLongPairCaptionsContinueWithoutDuplicatingTheImages() {
        val template = BuiltInTemplates.all.single { it.id == "builtin.ac" }
        val values = mapOf("JUDUL" to "Servis AC", "PETUGAS" to "Rani")
        val document = ReportPreviewCompiler.builtInTemplateDocument(template, values, sampleData = false)
        val source = listOf("BEFORE", "AFTER").mapIndexed { i, side ->
            LayoutPhoto("p-$i", side, 1024, 768, "Periksa ".repeat(500) + "Akhir-$i", pairId = "ac")
        }
        val plan = LayoutPlanner.create(template = document, photos = source, scalarValues = values)
        val all = plan.pages.flatMap { it.elements }
        assertTrue(plan.pages.size > 1)
        assertEquals(source, all.filterIsInstance<LayoutElement.Photo>().map { it.photo })
        val text = all.filterIsInstance<LayoutElement.Text>().joinToString(" ") { it.text }
        assertEquals(1000, Regex("Periksa").findAll(text).count())
        assertTrue("Akhir-0" in text && "Akhir-1" in text)
        assertTrue("Pasangan 1 / Sebelum (lanjutan)" in text)
        assertTrue("Pasangan 1 / Sesudah (lanjutan)" in text)
    }
}
