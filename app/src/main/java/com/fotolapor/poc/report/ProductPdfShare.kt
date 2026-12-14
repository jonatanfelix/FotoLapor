package com.fotolapor.poc.report

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.fotolapor.poc.report.data.PhotoRepository
import com.fotolapor.poc.report.data.ReportDraft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Sharing and saving are separate destinations. Stage only the verified, job-specific private
 * PDF in the existing narrow provider path. Never share the worker cache or a user's SAF URI.
 * Recheck the attempt and report *after* the copy, so an edit/retry during IO fails closed.
 */
internal suspend fun verifiedProductPdfChooser(
    context: Context,
    photos: PhotoRepository,
    destinations: ProductPdfDestinationCoordinator,
    report: ReportDraft,
    pointer: ProductPdfExportJobPointer,
): Intent = withContext(Dispatchers.IO) {
    val active = photos.currentProductPdf(context, report.id, pointer.attemptId)
    if (active.pointer != pointer || active.snapshot.report != report) throw StaleProductPreviewException()
    val staged = destinations.stageVerifiedPdf(
        reportId = report.id,
        jobId = pointer.jobId,
        source = active.pdf.file,
        pageCount = active.pdf.pageCount,
        byteCount = active.pdf.byteCount,
    )
    check(staged.pdfSha256 == active.sha256 && staged.status != ProductPdfDestinationStatus.COPYING)
    val current = photos.currentProductPdf(context, report.id, pointer.attemptId)
    check(current.pointer == pointer && current.snapshot.report == report && current.sha256 == staged.pdfSha256)
    // Keep the exact attempt's URI path. A display name is metadata, not another copy
    // with an unverified lifetime, and must not rename the file a later retry relies on.
    val name = reportPdfDisplayName(report.title, report.jobDate)
    val uri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.product-pdf-share",
        current.pdf.file,
        name,
    )
    Intent.createChooser(
        Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, name)
            clipData = ClipData.newUri(context.contentResolver, name, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        },
        "Bagikan PDF",
    )
}
