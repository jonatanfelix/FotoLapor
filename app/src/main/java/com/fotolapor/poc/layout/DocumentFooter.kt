package com.fotolapor.poc.layout

import android.graphics.Canvas
import android.graphics.Paint

/**
 * Footer furniture shared by the Compose preview and the PDF exporter.
 *
 * V1 keeps the original centred "Generated with FotoLapor" line so older documents stay identical.
 * V2 splits the line: branding on the left, "Hal n/m" on the right, both inside the reserved footer band.
 */
internal object DocumentFooter {
    const val BRANDING = "Generated with FotoLapor"

    fun draw(canvas: Canvas, page: LayoutPage, pageIndex: Int, pageCount: Int) {
        val tokens = page.tokens
        val baseline = (page.footer.top + page.footer.bottom) / 2f + 3f
        val paint = Paint(LayoutCanvasStyles.textPaint(LayoutTextStyle.METADATA, tokens)).apply {
            textSize = tokens.footerTextSize
        }
        if (tokens.version >= 2) {
            paint.textAlign = Paint.Align.LEFT
            canvas.drawText(BRANDING, page.footer.left, baseline, paint)
            if (page.showPageNumbers) {
                paint.textAlign = Paint.Align.RIGHT
                canvas.drawText("Hal ${(pageIndex + 1).coerceAtLeast(1)}/${pageCount.coerceAtLeast(1)}",
                    page.footer.right, baseline, paint)
            }
        } else {
            paint.textAlign = Paint.Align.CENTER
            canvas.drawText(BRANDING, (page.footer.left + page.footer.right) / 2f, baseline, paint)
        }
    }
}
