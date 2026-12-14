package com.fotolapor.poc.report

import android.content.Context
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.layout.LayoutPlan
import com.fotolapor.poc.pdf.PdfExportEngine
import com.fotolapor.poc.pdf.PdfExportResult
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.PhotoPlacementJson
import com.fotolapor.poc.report.data.PhotoRepository
import com.fotolapor.poc.report.data.ReportRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.Collections
import java.util.UUID

private val SHA256_HEX = Regex("[0-9a-f]{64}")
private val SAFE_EXPORT_REPORT_ID = Regex("[A-Za-z0-9_-]{1,80}")

internal data class ProductPdfExportSnapshot(
    val previewSnapshot: ReportPreviewSnapshot,
    val layoutPlan: LayoutPlan,
    val photoSources: List<PhotoEntity>,
) {
    companion object {
        fun create(
            compilation: ReportPreviewCompilation,
            orderedPhotoSources: List<PhotoEntity>,
        ): ProductPdfExportSnapshot {
            require(!compilation.isBlocking) {
                compilation.blockingError?.comparisonMessage ?: "A blocking preview cannot be exported."
            }
            val plan = requireNotNull(compilation.plan) { "Preview layout is unavailable." }
            val preview = compilation.snapshot
            require(preview.reportId.isNotBlank() && preview.canonicalDefinition.isNotBlank()) {
                "Pinned report/template snapshot is incomplete."
            }
            require(plan.pages.isNotEmpty()) { "A PDF requires at least one layout page." }

            val sources = Collections.unmodifiableList(
                ArrayList(orderedPhotoSources.map { it.copy() }),
            )
            val expectedIds = preview.photoIds
            val expectedIdSet = expectedIds.toHashSet()
            require(expectedIdSet.size == expectedIds.size) { "Preview photo IDs are not unique." }
            require(sources.map { it.id } == expectedIds) {
                "Photo records no longer match preview order."
            }
            require(preview.photoPlacements.keys == expectedIds.toSet()) {
                "Preview placement snapshot is incomplete."
            }
            sources.forEach { photo ->
                require(photo.reportId == preview.reportId && photo.id.isNotBlank()) {
                    "Photo does not belong to the pinned report."
                }
                require(photo.byteSize > 0L && photo.pixelWidth > 0 && photo.pixelHeight > 0) {
                    "Photo source metadata is invalid."
                }
                require(photo.orientationDegrees in setOf(0, 90, 180, 270)) {
                    "Photo orientation is unsupported."
                }
                require(photo.sourceSha256.matches(SHA256_HEX)) {
                    "Photo source hash is invalid."
                }
                require(
                    photo.sourceRelativePath.isNotBlank() &&
                        !File(photo.sourceRelativePath).isAbsolute &&
                        !photo.sourceRelativePath.contains('\\') &&
                        photo.sourceRelativePath.split('/').all { it.isNotBlank() && it != "." && it != ".." },
                ) {
                    "Photo source path is invalid."
                }
                val placement = requireNotNull(preview.photoPlacements[photo.id])
                require(photo.layoutPlacementJson == PhotoPlacementJson.encode(placement)) {
                    "Photo placement no longer matches preview."
                }
            }

            val plannedPhotoIds = plan.pages.flatMap { page ->
                page.elements.filterIsInstance<LayoutElement.Photo>().map { it.photo.id }
            }
            require(plannedPhotoIds.toHashSet() == expectedIdSet) {
                "Layout must place every report photo at least once and cannot introduce unknown photos."
            }
            if (preview.autoLaporJson.isNotEmpty()) {
                val sourcesById = sources.associateBy(PhotoEntity::id)
                require(plannedPhotoIds.size == expectedIds.size && plan.pages.all { page ->
                    page.elements.filterIsInstance<LayoutElement.Photo>().all { element ->
                        val actual = element.photo
                        val frozen = sourcesById.getValue(actual.id)
                        actual.caption == frozen.caption.orEmpty() && actual.sourceCategoryId == frozen.categoryId &&
                            actual.pairId == frozen.pairId && actual.placement == preview.photoPlacements[actual.id]
                    }
                }) { "AutoLapor must preserve every photo, caption, stage and pair exactly once." }
            }
            val footer = plan.pages.first().footer
            require(plan.pages.all { page ->
                page.widthPoints.isFinite() && page.heightPoints.isFinite() &&
                    page.widthPoints > 0f && page.heightPoints > 0f &&
                    page.footer == footer && footer.left >= 0f && footer.top >= 0f &&
                    footer.right <= page.widthPoints && footer.bottom <= page.heightPoints &&
                    footer.left < footer.right && footer.top < footer.bottom &&
                    page.elements.all { element ->
                        element.bounds.left >= 0f && element.bounds.top >= 0f &&
                            element.bounds.right <= page.widthPoints &&
                            element.bounds.bottom <= page.footer.top
                    }
            }) { "Layout content overlaps or exceeds the fixed footer/page bounds." }

            return ProductPdfExportSnapshot(preview, plan, sources)
        }
    }
}

internal class StaleProductPreviewException : IllegalStateException()

/** Product adapter around the already-tested PdfDocument backend; Gate-2 POC entrypoints stay separate. */
internal class ProductPdfExporter(
    private val context: Context,
    private val reportRepository: ReportRepository,
    private val photoRepository: PhotoRepository,
) {
    suspend fun export(
        compilation: ReportPreviewCompilation,
        orderedPhotoSources: List<PhotoEntity>,
        maxImageEdgePixels: Int = PdfImageQuality.STANDARD.maxImageEdgePixels,
    ): PdfExportResult = withContext(Dispatchers.IO) {
        require(PdfImageQuality.fromMaxImageEdgePixels(maxImageEdgePixels) != null) {
            "Product PDF image resolution is unsupported."
        }
        val snapshot = ProductPdfExportSnapshot.create(compilation, orderedPhotoSources)
        if (!SAFE_EXPORT_REPORT_ID.matches(snapshot.previewSnapshot.reportId)) {
            throw IOException("Report ID is invalid for private export.")
        }
        verifyCurrentRevision(snapshot)
        renderSnapshot(snapshot, maxImageEdgePixels) { _, _ -> }
    }

suspend fun validateCurrentRevision(
    compilation: ReportPreviewCompilation,
    orderedPhotoSources: List<PhotoEntity>,
) = withContext(Dispatchers.IO) {
    val snapshot = ProductPdfExportSnapshot.create(compilation, orderedPhotoSources)
    if (!SAFE_EXPORT_REPORT_ID.matches(snapshot.previewSnapshot.reportId)) {
        throw IOException("Report ID is invalid for private export.")
    }
    verifyCurrentRevision(snapshot)
}
    suspend fun exportFrozen(
        compilation: ReportPreviewCompilation,
        orderedPhotoSources: List<PhotoEntity>,
        maxImageEdgePixels: Int = PdfImageQuality.STANDARD.maxImageEdgePixels,
        onPageProgress: (completedPages: Int, totalPages: Int) -> Unit,
    ): PdfExportResult = withContext(Dispatchers.IO) {
        require(PdfImageQuality.fromMaxImageEdgePixels(maxImageEdgePixels) != null) {
            "Product PDF image resolution is unsupported."
        }
        val snapshot = ProductPdfExportSnapshot.create(compilation, orderedPhotoSources)
        if (!SAFE_EXPORT_REPORT_ID.matches(snapshot.previewSnapshot.reportId)) {
            throw IOException("Report ID is invalid for private export.")
        }
        renderSnapshot(snapshot, maxImageEdgePixels, onPageProgress)
    }

    private suspend fun renderSnapshot(
        snapshot: ProductPdfExportSnapshot,
        maxImageEdgePixels: Int,
        onPageProgress: (completedPages: Int, totalPages: Int) -> Unit,
    ): PdfExportResult {
        val reportId = snapshot.previewSnapshot.reportId
        val outputDirectory = File(context.cacheDir, "fotolapor-exports/$reportId")
        removeInterruptedTemporaryPdfs(outputDirectory)
        val destination = File(
            outputDirectory,
            "report-r${snapshot.previewSnapshot.reportRevision}-${UUID.randomUUID()}.pdf",
        )
        val photosById = snapshot.photoSources.associateBy(PhotoEntity::id)
        val exportContext = currentCoroutineContext()
        try {
            val result = PdfExportEngine.exportWithProgress(
                context,
                snapshot.layoutPlan,
                destination,
                onPageProgress = { completedPages, totalPages ->
                    exportContext.ensureActive()
                    onPageProgress(completedPages, totalPages)
                },
            ) { layoutPhoto ->
                exportContext.ensureActive()
                val photo = photosById[layoutPhoto.id]
                    ?: throw IOException("Photo source is missing from the frozen export snapshot.")
                val quality = snapshot.previewSnapshot.autoQuality
                if (quality == null) {
                    photoRepository.exportBitmapForPdf(photo, maxImageEdgePixels)
                } else {
                    // Read the verified historical pixels first. Power-of-two decoding alone
                    // makes two quality settings identical for many sealed camera images.
                    val source = photoRepository.exportBitmapForPdf(photo, PdfImageQuality.HIGH.maxImageEdgePixels)
                    quality.forSessionPdf(source)
                }
            }
            exportContext.ensureActive()
            if (!result.file.isFile || result.file != destination ||
                result.pageCount != snapshot.layoutPlan.pages.size ||
                result.byteCount <= 0L || result.file.length() != result.byteCount
            ) {
                throw IOException("PDF validation did not match the frozen layout.")
            }
            return result
        } catch (failure: Throwable) {
            destination.delete()
            throw failure
        }
    }
    private fun removeInterruptedTemporaryPdfs(outputDirectory: File) {
        if (!outputDirectory.isDirectory) return
        val temporaryFiles = outputDirectory.listFiles { file ->
            file.isFile && file.name.startsWith("fotolapor-") && file.name.endsWith(".pdf.tmp")
        } ?: throw IOException("Interrupted PDF temporary files could not be inspected.")
        temporaryFiles.forEach { file ->
            if (!file.delete() && file.exists()) {
                throw IOException("An interrupted temporary PDF could not be removed safely.")
            }
        }
    }


    private suspend fun verifyCurrentRevision(snapshot: ProductPdfExportSnapshot) {
        val frozen = snapshot.previewSnapshot
        val initialReport = reportRepository.report(frozen.reportId)
            ?: throw StaleProductPreviewException()
        if (!initialReport.matches(frozen)) throw StaleProductPreviewException()

        val currentPhotos = photoRepository.photosForReport(frozen.reportId)
        val currentWatermark = photoRepository.loadPhotoWatermarkSettings(frozen.reportId)
        val latestReport = reportRepository.report(frozen.reportId)
            ?: throw StaleProductPreviewException()
        if (initialReport.revision != latestReport.revision || !latestReport.matches(frozen) ||
            currentWatermark.config != frozen.photoWatermarkConfig ||
            currentWatermark.allowDeviceGps != latestReport.allowDeviceGps ||
            currentWatermark.readExifGps != latestReport.readExifGps ||
            currentWatermark.watermarkGps != latestReport.watermarkGps ||
            !samePhotoInputs(currentPhotos, snapshot.photoSources)
        ) {
            throw StaleProductPreviewException()
        }
    }

    private fun com.fotolapor.poc.report.data.ReportDraft.matches(
        preview: ReportPreviewSnapshot,
    ): Boolean = id == preview.reportId && revision == preview.reportRevision &&
        templateId == preview.templateId &&
        templateSchemaVersion == preview.templateSchemaVersion &&
        templateContentRevision == preview.templateContentRevision &&
        templateDefinitionSha256 == preview.templateDefinitionSha256 && autoLaporJson == preview.autoLaporJson

    private fun samePhotoInputs(current: List<PhotoEntity>, frozen: List<PhotoEntity>): Boolean =
        current.size == frozen.size && current.indices.all { index ->
            val left = current[index]
            val right = frozen[index]
            left.id == right.id && left.reportId == right.reportId &&
                left.sourceRelativePath == right.sourceRelativePath &&
                left.sourceSha256 == right.sourceSha256 && left.byteSize == right.byteSize &&
                left.pixelWidth == right.pixelWidth && left.pixelHeight == right.pixelHeight &&
                left.captureTimeUtcEpochMs == right.captureTimeUtcEpochMs &&
                left.importedAtEpochMs == right.importedAtEpochMs &&
                left.orientationDegrees == right.orientationDegrees &&
                left.sortOrder == right.sortOrder && left.categoryId == right.categoryId &&
                left.caption == right.caption && left.pairId == right.pairId &&
                left.layoutPlacementJson == right.layoutPlacementJson &&
                left.latitude == right.latitude && left.longitude == right.longitude &&
                left.locationSource == right.locationSource
        }

}
