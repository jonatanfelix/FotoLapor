package com.fotolapor.poc.pdf

import android.net.Uri
import java.io.FileInputStream
import java.io.IOException
import java.io.OutputStream

/** Copies a verified app-private PDF to one SAF destination without replacing the retained source. */
internal class Gate2SafPdfCopier(
    private val store: Gate2ExportJobStore,
    private val openDestination: (Uri) -> OutputStream?
) {
    fun copyTo(jobId: String, destination: Uri): Gate2ExportJob {
        store.beginDestinationCopy(jobId)
        return try {
            val privatePdf = store.outputFile(jobId)
            val output = openDestination(destination)
                ?: throw IOException("Destination provider did not open a write stream")
            FileInputStream(privatePdf).use { input ->
                output.use { destinationStream -> input.copyTo(destinationStream) }
            }
            store.markDestinationCopySucceeded(jobId)
        } catch (_: Exception) {
            store.markDestinationCopyFailed(jobId)
        }
    }
}
