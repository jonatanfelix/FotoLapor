package com.fotolapor.poc.docx

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.charset.StandardCharsets

internal enum class DocxImportDiagnosticCode {
    SOURCE_READ_FAILED,
    NOT_DOCX,
    PACKAGE_CORRUPT,
    PACKAGE_LIMIT_EXCEEDED,
    UNSAFE_RELATIONSHIP,
    XML_NOT_SUPPORTED,
    UNKNOWN_PLACEHOLDER,
    UNSUPPORTED_ELEMENT,
}

/** App-private diagnostics contain stable codes only: never names, URIs, token values, or provider text. */
internal class DocxImportDiagnosticStore(
    private val directory: File,
    private val nowMillis: () -> Long = System::currentTimeMillis,
) {
    @Synchronized
    fun record(
        code: DocxImportDiagnosticCode,
        unsupportedFeature: UnsupportedWordFeature? = null,
    ) {
        if (!directory.isDirectory && !directory.mkdirs()) {
            throw IOException("DOCX diagnostic storage unavailable")
        }
        val diagnosticFile = File(directory, FILE_NAME)
        val priorRecords = if (diagnosticFile.isFile && diagnosticFile.length() <= MAX_FILE_BYTES) {
            runCatching { diagnosticFile.readLines(StandardCharsets.UTF_8) }
                .getOrDefault(emptyList())
                .filter(::isSafeRecord)
        } else {
            emptyList()
        }
        val feature = if (code == DocxImportDiagnosticCode.UNSUPPORTED_ELEMENT) {
            unsupportedFeature?.name ?: "-"
        } else {
            "-"
        }
        val record = "v1\t${nowMillis()}\t${code.name}\t$feature"
        val retained = (priorRecords + record).takeLast(MAX_RECORDS)
        val bytes = (retained.joinToString(separator = "\n", postfix = "\n"))
            .toByteArray(StandardCharsets.UTF_8)
        if (bytes.size > MAX_FILE_BYTES) throw IOException("DOCX diagnostic storage limit reached")
        FileOutputStream(diagnosticFile, false).use { output ->
            output.write(bytes)
            output.fd.sync()
        }
    }

    private fun isSafeRecord(line: String): Boolean {
        val fields = line.split('\t')
        if (fields.size != 4 || fields[0] != "v1" || fields[1].toLongOrNull() == null) return false
        if (DocxImportDiagnosticCode.values().none { it.name == fields[2] }) return false
        return fields[3] == "-" || UnsupportedWordFeature.values().any { it.name == fields[3] }
    }

    private companion object {
        const val FILE_NAME = "docx-import-diagnostics.log"
        const val MAX_RECORDS = 64
        const val MAX_FILE_BYTES = 8 * 1024
    }
}
