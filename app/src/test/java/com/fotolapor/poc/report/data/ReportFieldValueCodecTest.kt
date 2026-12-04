package com.fotolapor.poc.report.data

import com.fotolapor.poc.docx.ReportFieldType
import com.fotolapor.poc.docx.TemplateFieldDefinition
import com.fotolapor.poc.docx.TemplateFieldOption
import com.fotolapor.poc.report.sampleTableRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ReportFieldValueCodecTest {

    @Test fun numericColumnsRejectTextWhenSavingReport() {
        val field = TemplateFieldDefinition(
            "progress", ReportFieldType.REPEATABLE_ROW, "Progres",
            options = listOf(TemplateFieldOption("work", "Uraian"), TemplateFieldOption("qty", "Jumlah")),
            table = com.fotolapor.poc.docx.RepeatableTableSettings(
                columnTypes = mapOf("qty" to com.fotolapor.poc.docx.TableColumnType.NUMBER),
            ),
        )
        assertThrows(IllegalArgumentException::class.java) {
            ReportFieldValueCodec.encode(field, """[["Pemasangan","banyak"]]""")
        }
        assertEquals("""[["Pemasangan","2,5"]]""",
            ReportFieldValueCodec.encode(field, """[["Pemasangan","2,5"]]""").second)
        val sample = ReportFieldValueCodec.encodeRepeatableRowsDraft(field, listOf(field.sampleTableRow()))
        assertEquals("""[["Contoh Uraian","12"]]""", ReportFieldValueCodec.encode(field, sample).second)
    }

    @Test fun repeatableRowsRoundTripAsAValidatedReportValue() {
        val type = ReportFieldType.values().firstOrNull { it.name == "REPEATABLE_ROW" }
        assertEquals("REPEATABLE_ROW", type?.name)
        val field = TemplateFieldDefinition(
            "work-items",
            requireNotNull(type),
            "Pekerjaan",
            options = listOf(
                TemplateFieldOption("item", "Item"),
                TemplateFieldOption("status", "Status"),
            ),
        )
        val rows = """[["Ganti filter","Selesai"],["Ukur tekanan","Normal"]]"""
        val encoded = ReportFieldValueCodec.encode(field, rows)

        assertEquals("REPEATABLE_ROW" to rows, encoded)
        assertEquals(rows, ReportFieldValueCodec.decode(field, encoded))
        assertEquals("2 baris", ReportFieldValueCodec.displayValue(field, rows))
    }

    @Test fun repeatableRowsRejectShapeMismatchAndRequiredEmptyValues() {
        val type = requireNotNull(ReportFieldType.values().firstOrNull { it.name == "REPEATABLE_ROW" })
        val optional = TemplateFieldDefinition(
            "work-items",
            type,
            "Pekerjaan",
            options = listOf(
                TemplateFieldOption("item", "Item"),
                TemplateFieldOption("status", "Status"),
            ),
        )
        val required = optional.copy(required = true)

        assertThrows(IllegalArgumentException::class.java) {
            ReportFieldValueCodec.encode(optional, """[["Only one cell"]]""")
        }
        assertThrows(IllegalArgumentException::class.java) {
            ReportFieldValueCodec.encode(required, "[]")
        }
    }

    @Test fun textValuesRoundTripJsonEscapesAndNewlines() {
        val field = TemplateFieldDefinition("finding", ReportFieldType.LONG_TEXT, "Temuan")
        val value = "Rak \"A\"\nPerlu diperbaiki"

        assertEquals(value, ReportFieldValueCodec.decode(field, ReportFieldValueCodec.encode(field, value)))
    }


    @Test fun optionalEmptyValuesRoundTripWithoutJsonDecoding() {
        val optionalFields = listOf(
            TemplateFieldDefinition("notes", ReportFieldType.SHORT_TEXT, "Catatan"),
            TemplateFieldDefinition(
                "customer",
                ReportFieldType.SINGLE_CHOICE,
                "Pelanggan",
                options = listOf(TemplateFieldOption("none", "Belum dipilih")),
            ),
        )

        optionalFields.forEach { field ->
            val encoded = ReportFieldValueCodec.encode(field, "")
            assertEquals(field.type.name to "", encoded)
            assertEquals("", ReportFieldValueCodec.decode(field, encoded))
        }
        val required = TemplateFieldDefinition("required", ReportFieldType.SHORT_TEXT, "Wajib", required = true)
        assertThrows(IllegalArgumentException::class.java) {
            ReportFieldValueCodec.decode(required, required.type.name to "")
        }

    }
    @Test fun requiredAndTypedValuesAreValidated() {
        val required = TemplateFieldDefinition("date", ReportFieldType.DATE, "Tanggal", required = true)
        val number = TemplateFieldDefinition("count", ReportFieldType.NUMBER, "Jumlah")

        assertThrows(IllegalArgumentException::class.java) { ReportFieldValueCodec.encode(required, " ") }
        assertThrows(IllegalArgumentException::class.java) { ReportFieldValueCodec.encode(number, "2x") }
        assertEquals("12", ReportFieldValueCodec.decode(number, ReportFieldValueCodec.encode(number, "12")))
    }

    @Test fun choicesAndBooleansMustBelongToDefinition() {
        val choice = TemplateFieldDefinition(
            "condition", ReportFieldType.SINGLE_CHOICE, "Kondisi",
            options = listOf(TemplateFieldOption("good", "Baik"), TemplateFieldOption("repair", "Perlu perbaikan")),
        )
        val bool = TemplateFieldDefinition("checked", ReportFieldType.BOOLEAN, "Selesai")

        assertThrows(IllegalArgumentException::class.java) { ReportFieldValueCodec.encode(choice, "unknown") }
        assertEquals("good", ReportFieldValueCodec.decode(choice, ReportFieldValueCodec.encode(choice, "good")))
        assertThrows(IllegalArgumentException::class.java) { ReportFieldValueCodec.encode(bool, "yes") }
        assertEquals("false", ReportFieldValueCodec.decode(bool, ReportFieldValueCodec.encode(bool, "false")))
    }

    @Test fun checklistLabelsUseTemplateOrderInsteadOfOpaqueOptionIdOrder() {
        val field = TemplateFieldDefinition(
            "checks",
            ReportFieldType.CHECKLIST,
            "Pemeriksaan",
            options = listOf(
                TemplateFieldOption("z-first", "Kebersihan"),
                TemplateFieldOption("a-second", "Keamanan"),
            ),
        )

        assertEquals(
            "Kebersihan, Keamanan",
            ReportFieldValueCodec.displayValue(field, "a-second,z-first"),
        )
        val encoded = ReportFieldValueCodec.encode(field, "z-first,a-second")
        assertEquals("CHECKLIST" to "\"a-second,z-first\"", encoded)
        assertEquals("a-second,z-first", ReportFieldValueCodec.decode(field, encoded))
    }

    @Test fun perItemChecklistPersistsNegativeAnswersSeparatelyFromUnansweredItems() {
        val field = TemplateFieldDefinition(
            "checks", ReportFieldType.CHECKLIST, "Pemeriksaan",
            options = listOf(
                TemplateFieldOption("z-clean", "Kebersihan"),
                TemplateFieldOption("a-lock", "Kunci"),
                TemplateFieldOption("unknown-yet", "Lampu"),
            ),
            checklistResponseMode = com.fotolapor.poc.docx.ChecklistResponseMode.GOOD_DAMAGED,
        )
        val raw = """{"z-clean":false,"a-lock":true}"""
        val encoded = ReportFieldValueCodec.encode(field, raw)
        assertEquals("CHECKLIST" to raw, encoded)
        assertEquals(raw, ReportFieldValueCodec.decode(field, encoded))
        assertEquals("Kebersihan: Rusak, Kunci: Baik", ReportFieldValueCodec.displayValue(field, raw))
        assertThrows(IllegalArgumentException::class.java) {
            ReportFieldValueCodec.encode(field, """{"wrong-id":false}""")
        }
        assertThrows(IllegalArgumentException::class.java) {
            ReportFieldValueCodec.encode(field.copy(required = true), raw)
        }
    }
    @Test fun multipleChoicePersistsStableIdsAndDisplaysLabelsInTemplateOrder() {
        val type = ReportFieldType.values().firstOrNull { it.name == "MULTIPLE_CHOICE" }
        assertEquals("MULTIPLE_CHOICE", type?.name)
        val field = TemplateFieldDefinition(
            "finding-types",
            requireNotNull(type),
            "Jenis Temuan",
            options = listOf(
                TemplateFieldOption("safety", "Keamanan"),
                TemplateFieldOption("cleanliness", "Kebersihan"),
                TemplateFieldOption("structure", "Kondisi struktur"),
            ),
        )

        val encoded = ReportFieldValueCodec.encode(field, "structure,safety")

        assertEquals("MULTIPLE_CHOICE" to "\"safety,structure\"", encoded)
        assertEquals("safety,structure", ReportFieldValueCodec.decode(field, encoded))
        assertEquals(
            "Keamanan, Kondisi struktur",
            ReportFieldValueCodec.displayValue(field, "structure,safety"),
        )
        assertThrows(IllegalArgumentException::class.java) {
            ReportFieldValueCodec.encode(field, "unknown")
        }
    }
}

