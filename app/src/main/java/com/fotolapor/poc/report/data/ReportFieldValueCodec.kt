package com.fotolapor.poc.report.data

import com.fotolapor.poc.docx.ChecklistResponseMode
import com.fotolapor.poc.docx.ReportFieldType
import com.fotolapor.poc.docx.TemplateFieldDefinition
import java.math.BigDecimal
import java.text.ParsePosition
import java.text.SimpleDateFormat
import java.util.Locale

internal object ReportFieldValueCodec {
    fun encode(field: TemplateFieldDefinition, input: String): Pair<String, String> {
        val value = input.trim()
        require(!field.required || value.isNotEmpty()) { "${field.label} wajib diisi." }
        if (value.isEmpty()) return field.type.name to ""
        if (field.hasPerItemResponses) {
            val answers = parseChecklistResponses(field, value)
            require(!field.required || answers.size == field.options.size) {
                "Jawab setiap item pada ${field.label}."
            }
            return field.type.name to encodeChecklistResponsesDraft(field, answers)
        }
        val canonical = when (field.type) {
            ReportFieldType.SHORT_TEXT -> {
                require(value.length <= 240) { "${field.label} maksimal 240 karakter." }
                value
            }
            ReportFieldType.LONG_TEXT -> {
                require(value.length <= 4000) { "${field.label} maksimal 4000 karakter." }
                value
            }
            ReportFieldType.NUMBER -> runCatching { BigDecimal(value).stripTrailingZeros().toPlainString() }
                .getOrElse { throw IllegalArgumentException("${field.label} harus berupa angka.") }
            ReportFieldType.DATE -> {
                val format = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).apply { isLenient = false }
                val position = ParsePosition(0)
                require(value.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) &&
                    format.parse(value, position) != null && position.index == value.length
                ) { "${field.label} harus menggunakan format YYYY-MM-DD." }
                value
            }
            ReportFieldType.SINGLE_CHOICE -> {
                require(field.options.any { it.id == value }) { "Pilih salah satu nilai untuk ${field.label}." }
                value
            }
            ReportFieldType.CHECKLIST, ReportFieldType.MULTIPLE_CHOICE -> {
                val selected = value.split(',').filter(String::isNotBlank).distinct()
                require(selected.all { id -> field.options.any { it.id == id } }) {
                    "Pilihan ${field.label} tidak valid."
                }
                selected.sorted().joinToString(",")
            }
            ReportFieldType.BOOLEAN -> {
                require(value == "true" || value == "false") { "${field.label} harus bernilai ya atau tidak." }
                value
            }
            ReportFieldType.REPEATABLE_ROW -> canonicalRepeatableRows(
                field,
                parseRepeatableRowsJson(field, value),
                requireNonEmpty = field.required,
            )
        }
        val json = if (field.type == ReportFieldType.NUMBER ||
            field.type == ReportFieldType.BOOLEAN || field.type == ReportFieldType.REPEATABLE_ROW
        ) {
            canonical
        } else {
            quoteJson(canonical)
        }
        return field.type.name to json
    }

    fun decode(field: TemplateFieldDefinition, encoded: Pair<String, String>): String {
        require(encoded.first == field.type.name) { "Tipe data ${field.label} tidak cocok dengan template." }
        val raw = encoded.second
        if (raw.isEmpty()) {
            require(!field.required) { "${field.label} wajib diisi." }
            return ""
        }
        if (field.hasPerItemResponses) return encode(field, raw).second
        val value = when (field.type) {
            ReportFieldType.NUMBER, ReportFieldType.BOOLEAN, ReportFieldType.REPEATABLE_ROW -> raw
            else -> unquoteJson(raw)
        }
        if (value.isNotEmpty()) encode(field, value)
        return value
    }

    fun displayValue(field: TemplateFieldDefinition, value: String): String {
        if (field.hasPerItemResponses) {
            val answers = parseChecklistResponses(field, value)
            val mode = field.checklistResponseMode
            return field.options.mapNotNull { option ->
                answers[option.id]?.let { "${option.label}: ${if (it) mode.yesLabel else mode.noLabel}" }
            }.joinToString(", ")
        }
        return displayStandardValue(field, value)
    }

    private fun displayStandardValue(field: TemplateFieldDefinition, value: String): String = when (field.type) {
        ReportFieldType.SINGLE_CHOICE -> field.options.firstOrNull { it.id == value }?.label ?: value
        ReportFieldType.CHECKLIST, ReportFieldType.MULTIPLE_CHOICE -> {
            val selectedIds = value.split(',').filter(String::isNotBlank).toSet()
            val knownOptions = field.options.filter { it.id in selectedIds }
            val knownIds = knownOptions.mapTo(HashSet()) { it.id }
            (knownOptions.map { it.label } + selectedIds.filterNot(knownIds::contains).sorted())
                .joinToString(", ")
        }
        ReportFieldType.BOOLEAN -> if (value == "true") "Ya" else if (value == "false") "Tidak" else value
        ReportFieldType.REPEATABLE_ROW ->
            "${parseRepeatableRows(field, value).size} baris"
        else -> value
    }

    fun encodeChecklistResponsesDraft(field: TemplateFieldDefinition, answers: Map<String, Boolean>): String {
        if (answers.isEmpty()) return ""
        return field.options.filter { it.id in answers }.joinToString(",", "{", "}") {
            "${quoteJson(it.id)}:${answers.getValue(it.id)}"
        }
    }

    fun parseChecklistResponses(field: TemplateFieldDefinition, value: String): Map<String, Boolean> {
        val json = value.trim()
        if (json.isEmpty()) return emptyMap()
        val error = "Jawaban ${field.label} tidak valid."
        require(json.startsWith('{') && json.endsWith('}')) { error }
        val body = json.substring(1, json.lastIndex)
        if (body.isBlank()) return emptyMap()
        return buildMap {
            for (entry in body.split(',')) {
                val match = checklistEntry.matchEntire(entry) ?: throw IllegalArgumentException(error)
                val id = match.groupValues[1]
                require(id !in this && field.options.any { it.id == id }) { error }
                put(id, match.groupValues[2] == "true")
            }
        }
    }

    fun sampleChecklistValue(field: TemplateFieldDefinition): String =
        if (field.hasPerItemResponses) {
            encodeChecklistResponsesDraft(field, field.options.mapIndexed { index, option ->
                option.id to (index % 2 == 0)
            }.toMap())
        } else field.options.firstOrNull()?.id.orEmpty()

    private val checklistEntry = Regex("""\s*"([a-z0-9][a-z0-9._-]{0,63})"\s*:\s*(true|false)\s*""")

    /** Serializes editable row drafts; required/content validation occurs on Report save. */
    fun encodeRepeatableRowsDraft(
        field: TemplateFieldDefinition,
        rows: List<List<String>>,
    ): String = canonicalRepeatableRows(field, rows, requireNonEmpty = false, validateCells = false)

    /** Parses a structurally valid draft. Individual cell/required validation is enforced by encode(). */
    fun parseRepeatableRows(field: TemplateFieldDefinition, value: String): List<List<String>> {
        require(field.type == ReportFieldType.REPEATABLE_ROW) { "Field bukan tabel berulang." }
        return parseRepeatableRowsJson(field, value).also {
            validateRepeatableRowShape(field, it, validateCells = false)
        }
    }


    private fun canonicalRepeatableRows(
        field: TemplateFieldDefinition,
        rows: List<List<String>>,
        requireNonEmpty: Boolean,
        validateCells: Boolean = true,
    ): String {
        validateRepeatableRowShape(field, rows, validateCells)
        require(!requireNonEmpty || rows.isNotEmpty()) { "${field.label} minimal memiliki satu baris." }
        if (validateCells) {
            require(rows.none { row -> row.all(String::isBlank) }) {
                "${field.label} memiliki baris kosong."
            }
        }
        val encoded = rows.joinToString(separator = ",", prefix = "[", postfix = "]") { row ->
            row.joinToString(separator = ",", prefix = "[", postfix = "]", transform = ::quoteJson)
        }
        require(encoded.length <= MAX_REPEATABLE_VALUE_CHARS) {
            "${field.label} terlalu besar untuk disimpan."
        }
        return encoded
    }

    private fun validateRepeatableRowShape(
        field: TemplateFieldDefinition,
        rows: List<List<String>>,
        validateCells: Boolean,
    ) {
        require(field.options.size in 2..MAX_REPEATABLE_COLUMNS) {
            "${field.label} harus memiliki 2–$MAX_REPEATABLE_COLUMNS kolom."
        }
        require(rows.size <= MAX_REPEATABLE_ROWS) {
            "${field.label} maksimal memiliki $MAX_REPEATABLE_ROWS baris."
        }
        require(rows.all { it.size == field.options.size }) {
            "Jumlah kolom pada ${field.label} tidak sesuai template."
        }
        if (validateCells) {
            require(rows.flatten().all { cell ->
                cell.length <= MAX_REPEATABLE_CELL_CHARACTERS && cell.none(Char::isISOControl)
            }) { "Isi sel ${field.label} terlalu panjang atau berisi karakter yang tidak didukung." }
            val columnTypes = field.table?.columnTypes.orEmpty()
            if (columnTypes.isNotEmpty()) rows.forEachIndexed { rowIndex, row ->
                row.forEachIndexed { columnIndex, cell ->
                    val column = field.options[columnIndex]
                    val value = cell.trim()
                    val valid = value.isEmpty() || when (columnTypes[column.id]) {
                        com.fotolapor.poc.docx.TableColumnType.NUMBER -> value.replace(',', '.').toBigDecimalOrNull() != null
                        com.fotolapor.poc.docx.TableColumnType.DATE -> runCatching {
                            val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
                            fmt.format(checkNotNull(fmt.parse(value))) == value
                        }.getOrDefault(false)
                        com.fotolapor.poc.docx.TableColumnType.BOOLEAN ->
                            value.equals("Ya", true) || value.equals("Tidak", true)
                        else -> true
                    }
                    require(valid) { "${field.label}, baris ${rowIndex + 1}: periksa format kolom ${column.label}." }
                }
            }
        }
    }

    private fun parseRepeatableRowsJson(
        field: TemplateFieldDefinition,
        value: String,
    ): List<List<String>> {
        require(value.length <= MAX_REPEATABLE_VALUE_CHARS) {
            "${field.label} terlalu besar untuk dibaca."
        }
        if (value.isEmpty()) return emptyList()
        var index = 0
        fun whitespace() {
            while (index < value.length && value[index].isWhitespace()) index++
        }
        fun expect(char: Char) {
            whitespace()
            require(index < value.length && value[index] == char) { "Nilai tabel ${field.label} rusak." }
            index++
        }
        fun readString(): String {
            whitespace()
            require(index < value.length && value[index] == '"') { "Nilai tabel ${field.label} rusak." }
            val start = index++
            var escaped = false
            while (index < value.length) {
                val char = value[index++]
                if (escaped) {
                    escaped = false
                } else if (char == '\\') {
                    escaped = true
                } else if (char == '"') {
                    return unquoteJson(value.substring(start, index))
                } else {
                    require(char.code >= 0x20) { "Nilai tabel ${field.label} rusak." }
                }
            }
            throw IllegalArgumentException("Nilai tabel ${field.label} rusak.")
        }
        expect('[')
        whitespace()
        if (index < value.length && value[index] == ']') {
            index++
            whitespace()
            require(index == value.length) { "Nilai tabel ${field.label} rusak." }
            return emptyList()
        }
        val rows = mutableListOf<List<String>>()
        while (true) {
            expect('[')
            val row = mutableListOf<String>()
            whitespace()
            if (index < value.length && value[index] != ']') {
                while (true) {
                    row += readString()
                    whitespace()
                    if (index < value.length && value[index] == ',') {
                        index++
                    } else {
                        break
                    }
                }
            }
            expect(']')
            rows += row
            require(rows.size <= MAX_REPEATABLE_ROWS) {
                "${field.label} maksimal memiliki $MAX_REPEATABLE_ROWS baris."
            }
            whitespace()
            if (index < value.length && value[index] == ',') {
                index++
            } else {
                break
            }
        }
        expect(']')
        whitespace()
        require(index == value.length) { "Nilai tabel ${field.label} rusak." }
        return rows
    }

    private fun quoteJson(value: String): String = buildString(value.length + 2) {
        append('"')
        value.forEach { char ->
            when (char) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\b' -> append("\\b")
                '\u000C' -> append("\\f")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> if (char.code < 0x20) append("\\u%04x".format(Locale.ROOT, char.code)) else append(char)
            }
        }
        append('"')
    }

    private fun unquoteJson(json: String): String {
        require(json.length >= 2 && json.first() == '"' && json.last() == '"') { "Nilai field tersimpan rusak." }
        val output = StringBuilder(json.length - 2)
        var index = 1
        while (index < json.lastIndex) {
            val char = json[index++]
            if (char != '\\') {
                require(char.code >= 0x20) { "Nilai field tersimpan rusak." }
                output.append(char)
                continue
            }
            require(index < json.lastIndex) { "Nilai field tersimpan rusak." }
            when (val escaped = json[index++]) {
                '"', '\\', '/' -> output.append(escaped)
                'b' -> output.append('\b')
                'f' -> output.append('\u000C')
                'n' -> output.append('\n')
                'r' -> output.append('\r')
                't' -> output.append('\t')
                'u' -> {
                    require(index + 4 <= json.lastIndex) { "Nilai field tersimpan rusak." }
                    val code = json.substring(index, index + 4).toIntOrNull(16)
                        ?: throw IllegalArgumentException("Nilai field tersimpan rusak.")
                    output.append(code.toChar())
                    index += 4
                }
                else -> throw IllegalArgumentException("Nilai field tersimpan rusak.")
            }
        }
        return output.toString()
    }
    private const val MAX_REPEATABLE_COLUMNS = 8
    private const val MAX_REPEATABLE_ROWS = 200
    private const val MAX_REPEATABLE_CELL_CHARACTERS = 240
    private const val MAX_REPEATABLE_VALUE_CHARS = 128 * 1024
}

internal val TemplateFieldDefinition.hasPerItemResponses: Boolean
    get() = type == ReportFieldType.CHECKLIST && checklistResponseMode != ChecklistResponseMode.CHECKMARK
