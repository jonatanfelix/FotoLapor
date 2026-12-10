package com.fotolapor.poc.report

import com.fotolapor.poc.docx.ReportFieldType
import com.fotolapor.poc.docx.TemplateFieldDefinition
import com.fotolapor.poc.docx.TemplateFieldOption
import org.junit.Assert.assertEquals
import org.junit.Test

class TemplateTryFillValidationTest {
    @Test fun rejectsInvalidTypedSampleValuesWithFieldScopedErrors() {
        val fields = listOf(
            TemplateFieldDefinition("count", ReportFieldType.NUMBER, "Jumlah"),
            TemplateFieldDefinition("date", ReportFieldType.DATE, "Tanggal"),
            TemplateFieldDefinition(
                "choice",
                ReportFieldType.SINGLE_CHOICE,
                "Kondisi",
                options = listOf(TemplateFieldOption("ok", "Baik")),
            ),
            TemplateFieldDefinition(
                "checks",
                ReportFieldType.CHECKLIST,
                "Pemeriksaan",
                options = listOf(TemplateFieldOption("clean", "Kebersihan")),
            ),
        )

        val errors = TemplateTryFillValidation.errors(
            fields,
            mapOf(
                "count" to "12x",
                "date" to "29 Oktober 2026",
                "choice" to "unknown",
                "checks" to "clean,unknown",
            ),
        )

        assertEquals(
            mapOf(
                "count" to "Jumlah harus berupa angka.",
                "date" to "Tanggal harus menggunakan format YYYY-MM-DD.",
                "choice" to "Pilih salah satu nilai untuk Kondisi.",
                "checks" to "Pilihan Pemeriksaan tidak valid.",
            ),
            errors,
        )
    }

    @Test fun acceptsValidValuesAndOptionalEmptyFields() {
        val fields = listOf(
            TemplateFieldDefinition("count", ReportFieldType.NUMBER, "Jumlah"),
            TemplateFieldDefinition("date", ReportFieldType.DATE, "Tanggal"),
            TemplateFieldDefinition("optional", ReportFieldType.SHORT_TEXT, "Catatan"),
            TemplateFieldDefinition("enabled", ReportFieldType.BOOLEAN, "Aktif"),
        )

        assertEquals(
            emptyMap<String, String>(),
            TemplateTryFillValidation.errors(
                fields,
                mapOf("count" to "12", "date" to "2026-10-29", "optional" to "", "enabled" to "true"),
            ),
        )
    }
}
