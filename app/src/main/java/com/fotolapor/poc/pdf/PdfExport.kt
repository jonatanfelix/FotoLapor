package com.fotolapor.poc.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import com.fotolapor.poc.layout.LayoutCanvasStyles
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import com.fotolapor.poc.TemplateImageRenderer
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.layout.LayoutPlan
import com.fotolapor.poc.layout.renderedBounds
import com.fotolapor.poc.watermark.PhotoWatermarkRenderer
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import kotlin.math.roundToInt

data class PdfExportResult(val file: File, val pageCount: Int, val byteCount: Long)

/** PdfDocument backend. Invoke from a worker thread; each returned photo bitmap transfers to the exporter for recycling. */
object PdfExportEngine {

    fun export(
        context: Context,
        plan: LayoutPlan,
        destination: File,
        bitmapForPhoto: (com.fotolapor.poc.layout.LayoutPhoto) -> Bitmap?
    ): PdfExportResult = exportInternal(context, plan, destination, null, bitmapForPhoto, null)

    internal fun exportWithProgress(
        context: Context,
        plan: LayoutPlan,
        destination: File,
        onPageProgress: (completedPages: Int, totalPages: Int) -> Unit,
        bitmapForPhoto: (com.fotolapor.poc.layout.LayoutPhoto) -> Bitmap?,
    ): PdfExportResult = exportInternal(context, plan, destination, null, bitmapForPhoto, onPageProgress)
    /** Test seam observes the real template decode/draw path before a later export failure. */
    internal fun exportWithTemplateImageDecodeObserver(
        context: Context,
        plan: LayoutPlan,
        destination: File,
        onTemplateImageDecoded: (Bitmap) -> Unit,
        bitmapForPhoto: (com.fotolapor.poc.layout.LayoutPhoto) -> Bitmap?
    ): PdfExportResult =
        exportInternal(context, plan, destination, onTemplateImageDecoded, bitmapForPhoto, null)

    private fun exportInternal(
        context: Context,
        plan: LayoutPlan,
        destination: File,
        onTemplateImageDecoded: ((Bitmap) -> Unit)?,
        bitmapForPhoto: (com.fotolapor.poc.layout.LayoutPhoto) -> Bitmap?,
        onPageProgress: ((completedPages: Int, totalPages: Int) -> Unit)?,
    ): PdfExportResult {
        require(plan.pages.isNotEmpty()) { "A PDF requires at least one layout page" }
        destination.parentFile?.let { if (!it.exists() && !it.mkdirs()) throw IOException("Cannot create export directory") }
        val templateImages = TemplateImageRenderer.PdfImageCache()
        val temporary = File.createTempFile("fotolapor-", ".pdf.tmp", destination.parentFile ?: context.cacheDir)
        try {
            val document = PdfDocument()
            var documentFailure: Throwable? = null
            try {
                plan.pages.forEachIndexed { index, page ->
                    val pdfPage = document.startPage(PdfDocument.PageInfo.Builder(
                        page.widthPoints.toInt(), page.heightPoints.toInt(), index + 1
                    ).create())
                    var drawingFailure: Throwable? = null
                    try {
                        drawPage(
                            pdfPage.canvas,
                            page,
                            bitmapForPhoto,
                            templateImages,
                            onTemplateImageDecoded,
                            index,
                            plan.pages.size,
                        )
                    } catch (failure: Throwable) {
                        drawingFailure = failure
                        throw failure
                    } finally {
                        try {
                            document.finishPage(pdfPage)
                        } catch (finishFailure: Throwable) {
                            val original = drawingFailure
                            if (original == null) throw finishFailure
                            if (original !== finishFailure) original.addSuppressed(finishFailure)
                        }
                    }
                    onPageProgress?.invoke(index + 1, plan.pages.size)
                }
                FileOutputStream(temporary).use { fileOutput ->
                    val checkedOutput = FailureTrackingOutputStream(fileOutput)
                    document.writeTo(checkedOutput)
                    checkedOutput.throwIfFailed()
                }
            } catch (failure: Throwable) {
                documentFailure = failure
                throw failure
            } finally {
                try {
                    document.close()
                } catch (closeFailure: Throwable) {
                    val original = documentFailure
                    if (original == null) throw closeFailure
                    if (original !== closeFailure) original.addSuppressed(closeFailure)
                }
            }
            if (!temporary.isFile || temporary.length() <= 0L) throw IOException("PDF output is empty")
            val verifiedPages = FileOutputStreamMarker.openPageCount(temporary)
            if (verifiedPages != plan.pages.size) throw IOException("PDF page count does not match layout")
            if (!temporary.renameTo(destination)) throw IOException("Cannot finalize PDF output")
            return PdfExportResult(destination, verifiedPages, destination.length())
        } finally {
            try {
                templateImages.close()
            } finally {
                temporary.delete()
            }
        }
    }


    private fun drawPage(
        canvas: Canvas,
        page: com.fotolapor.poc.layout.LayoutPage,
        bitmapForPhoto: (com.fotolapor.poc.layout.LayoutPhoto) -> Bitmap?,
        templateImages: TemplateImageRenderer.PdfImageCache,
        onTemplateImageDecoded: ((Bitmap) -> Unit)?,
        pageIndex: Int = 0,
        pageCount: Int = 1,
    ) {
        canvas.drawColor(android.graphics.Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.BLACK; textSize = 11f }
        page.elements.forEach { element ->
            when (element) {
                is LayoutElement.Text -> LayoutCanvasStyles.drawText(canvas, element, page.tokens)
                is LayoutElement.Photo -> {
                    val bitmap = bitmapForPhoto(element.photo) ?: throw IOException("Photo source unavailable")
                    try {
                        val frameFill = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                            color = android.graphics.Color.rgb(247, 248, 250)
                            style = android.graphics.Paint.Style.FILL
                        }
                        canvas.drawRect(
                            element.bounds.left,
                            element.bounds.top,
                            element.bounds.right,
                            element.bounds.bottom,
                            frameFill,
                        )
                        val source = element.cropGeometry.sourceRect
                        val sourceLeft = (source.left * bitmap.width).roundToInt().coerceIn(0, bitmap.width - 1)
                        val sourceTop = (source.top * bitmap.height).roundToInt().coerceIn(0, bitmap.height - 1)
                        val sourceRight = (source.right * bitmap.width).roundToInt()
                            .coerceIn(sourceLeft + 1, bitmap.width)
                        val sourceBottom = (source.bottom * bitmap.height).roundToInt()
                            .coerceIn(sourceTop + 1, bitmap.height)
                        val destination = element.renderedBounds()
                        canvas.drawBitmap(
                            bitmap,
                            Rect(sourceLeft, sourceTop, sourceRight, sourceBottom),
                            RectF(destination.left, destination.top, destination.right, destination.bottom),
                            paint
                        )
                        if (element.drawReportWatermark) {
                            PhotoWatermarkRenderer.draw(canvas, destination, element.watermarkLines, page.photoWatermarkStyle)
                        }
                        if (element.showBorder == true) LayoutCanvasStyles.drawPhotoDecoration(canvas, element.bounds, page.tokens)
                    } finally {
                        bitmap.recycle()
                    }
                }
                is LayoutElement.Image -> templateImages.draw(canvas, element, onTemplateImageDecoded)
                is LayoutElement.TableCell -> LayoutCanvasStyles.drawTableCell(
                    canvas,
                    element,
                    page.tokens,
                )
                is LayoutElement.Box -> LayoutCanvasStyles.drawBox(canvas, element, page.tokens)
                is LayoutElement.Decoration -> LayoutCanvasStyles.drawDecoration(canvas, element, page.tokens)
            }
        }
        com.fotolapor.poc.layout.DocumentFooter.draw(canvas, page, pageIndex, pageCount)
    }

    private object FileOutputStreamMarker {
        fun openPageCount(file: File): Int = android.os.ParcelFileDescriptor.open(
            file, android.os.ParcelFileDescriptor.MODE_READ_ONLY
        ).use { descriptor -> PdfRenderer(descriptor).use { it.pageCount } }
    }
    /**
     * Keeps OutputStream callback errors visible when PdfDocument's native writer clears them.
     */
    private class FailureTrackingOutputStream(
        private val delegate: OutputStream
    ) : OutputStream() {
        private var writeFailure: Throwable? = null

        override fun write(value: Int) {
            writeFailure?.let { throw it }
            try {
                delegate.write(value)
            } catch (failure: Throwable) {
                writeFailure = failure
                throw failure
            }
        }

        override fun write(bytes: ByteArray, offset: Int, length: Int) {
            writeFailure?.let { throw it }
            try {
                delegate.write(bytes, offset, length)
            } catch (failure: Throwable) {
                writeFailure = failure
                throw failure
            }
        }

        override fun flush() {
            writeFailure?.let { throw it }
            try {
                delegate.flush()
            } catch (failure: Throwable) {
                writeFailure = failure
                throw failure
            }
        }

        fun throwIfFailed() {
            writeFailure?.let { throw it }
        }
    }
}
