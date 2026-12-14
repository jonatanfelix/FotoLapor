package com.fotolapor.poc

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import com.fotolapor.poc.layout.LayoutCanvasStyles
import com.fotolapor.poc.layout.LayoutTextStyle
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.layout.LayoutPage
import com.fotolapor.poc.layout.renderedBounds
import com.fotolapor.poc.watermark.PhotoWatermarkRenderer
import kotlin.math.roundToInt

internal object TemplatePagePreviewRenderer {
    private val pageBackgroundPaint = Paint().apply {
        color = android.graphics.Color.WHITE
    }
    fun draw(
        canvas: Canvas,
        page: LayoutPage,
        scaleX: Float,
        scaleY: Float,
        previewImages: Map<String, Bitmap>,
        photoBitmaps: Map<String, Bitmap> = emptyMap(),
        pageIndex: Int = 0,
        pageCount: Int = 1,
    ) {
        val saveCount = canvas.save()
        try {
            canvas.scale(scaleX, scaleY)
            canvas.clipRect(0f, 0f, page.widthPoints, page.heightPoints)
            canvas.drawRect(0f, 0f, page.widthPoints, page.heightPoints, pageBackgroundPaint)
            val tokens = page.tokens
            val placeholderTextPaint = LayoutCanvasStyles.textPaint(LayoutTextStyle.METADATA, tokens)
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = tokens.photoFrame
                style = Paint.Style.STROKE
                strokeWidth = tokens.photoFrameStroke
            }
            val photoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.rgb(247, 248, 250)
                style = Paint.Style.FILL
            }
            val photoImagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            page.elements.forEach { element ->
                val rect = RectF(
                    element.bounds.left,
                    element.bounds.top,
                    element.bounds.right,
                    element.bounds.bottom
                )
                when (element) {
                    is LayoutElement.Text -> LayoutCanvasStyles.drawText(canvas, element, tokens)
                    is LayoutElement.Photo -> {
                        canvas.drawRect(rect, photoPaint)
                        val bitmap = photoBitmaps[element.photo.id]
                        val renderedBounds = element.renderedBounds()
                        if (bitmap == null) {
                            val orientation = if (element.photo.heightPixels > element.photo.widthPixels) {
                                "portrait"
                            } else {
                                "landscape"
                            }
                            canvas.drawRect(rect, borderPaint)
                            canvas.drawText(
                                "DATA CONTOH · ${element.photo.caption.ifBlank { orientation }}",
                                rect.left + 5f,
                                rect.top + 14f,
                                placeholderTextPaint,
                            )
                        } else {
                            val source = element.cropGeometry.sourceRect
                            val sourceLeft = (source.left * bitmap.width).roundToInt().coerceIn(0, bitmap.width - 1)
                            val sourceTop = (source.top * bitmap.height).roundToInt().coerceIn(0, bitmap.height - 1)
                            val sourceRight = (source.right * bitmap.width).roundToInt()
                                .coerceIn(sourceLeft + 1, bitmap.width)
                            val sourceBottom = (source.bottom * bitmap.height).roundToInt()
                                .coerceIn(sourceTop + 1, bitmap.height)
                            val destination = RectF(
                                renderedBounds.left,
                                renderedBounds.top,
                                renderedBounds.right,
                                renderedBounds.bottom,
                            )
                            canvas.drawBitmap(
                                bitmap,
                                Rect(sourceLeft, sourceTop, sourceRight, sourceBottom),
                                destination,
                                photoImagePaint,
                            )
                        }
                        if (element.drawReportWatermark) {
                            PhotoWatermarkRenderer.draw(canvas, renderedBounds, element.watermarkLines, page.photoWatermarkStyle)
                        }
                        when (element.showBorder) {
                            true -> LayoutCanvasStyles.drawPhotoDecoration(canvas, element.bounds, tokens)
                            null -> if (bitmap != null) canvas.drawRect(rect, borderPaint)
                            false -> Unit
                        }
                    }
                    is LayoutElement.Image -> {
                        canvas.drawRect(rect, photoPaint)
                        val bitmap = previewImages[element.partName]
                            ?: throw IllegalStateException("Preview image was not prepared: ${element.partName}")
                        TemplateImageRenderer.draw(canvas, bitmap, element.bounds)
                        canvas.drawRect(rect, borderPaint)
                    }
                    is LayoutElement.TableCell -> LayoutCanvasStyles.drawTableCell(
                        canvas,
                        element,
                        tokens,
                    )
                    is LayoutElement.Box -> LayoutCanvasStyles.drawBox(canvas, element, tokens)
                    is LayoutElement.Decoration -> LayoutCanvasStyles.drawDecoration(canvas, element, tokens)
                }
            }
            com.fotolapor.poc.layout.DocumentFooter.draw(canvas, page, pageIndex, pageCount)
        } finally {
            canvas.restoreToCount(saveCount)
        }
    }
}
