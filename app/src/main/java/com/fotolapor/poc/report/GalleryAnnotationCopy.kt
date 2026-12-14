package com.fotolapor.poc.report

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import androidx.room.withTransaction
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.PhotoRepository
import com.fotolapor.poc.report.data.QUICK_PHOTO_ID
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.privateFile
import com.fotolapor.poc.report.data.productPdfSha256
import com.fotolapor.poc.report.data.quickContext
import java.io.File
import java.util.UUID
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Use exactly the same native drawing primitives for editor preview and saved copy. */
internal fun Canvas.drawGalleryMarks(width: Float, height: Float, marks: List<GalleryMark>) {
    val base = min(width, height)
    val stroke = base * .009f
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        typeface = Typeface.DEFAULT_BOLD
    }
    for (mark in marks) {
        val left = mark.x1 * width
        val top = mark.y1 * height
        val right = mark.x2 * width
        val bottom = mark.y2 * height
        fun shape() {
            when (mark.tool) {
                MarkTool.ARROW -> {
                    drawLine(left, top, right, bottom, paint)
                    val angle = atan2(bottom - top, right - left)
                    val length = min(base * .058f, .42f * kotlin.math.hypot(right - left, bottom - top))
                    for (offset in listOf(-.53f, .53f)) {
                        drawLine(right, bottom, right - length * cos(angle + offset),
                            bottom - length * sin(angle + offset), paint)
                    }
                }
                MarkTool.CIRCLE -> drawOval(RectF(left, top, right, bottom).apply { sort() }, paint)
                MarkTool.RECTANGLE -> drawRect(RectF(left, top, right, bottom).apply { sort() }, paint)
                MarkTool.LABEL -> Unit
            }
        }
        if (mark.tool == MarkTool.LABEL) {
            paint.style = Paint.Style.FILL
            paint.textSize = base * .049f
            val pad = base * .014f
            val measured = paint.measureText(mark.label)
            if (measured > width - 2 * pad) paint.textSize *= (width - 2 * pad) / measured
            val w = paint.measureText(mark.label) + 2 * pad
            val h = paint.descent() - paint.ascent() + 2 * pad
            val x = left.coerceIn(0f, (width - w).coerceAtLeast(0f))
            val y = top.coerceIn(0f, (height - h).coerceAtLeast(0f))
            paint.color = Color.argb(224, 17, 25, 30)
            drawRoundRect(x, y, x + w, y + h, pad * .65f, pad * .65f, paint)
            paint.color = mark.ink.argb
            drawText(mark.label, x + pad, y + pad - paint.ascent(), paint)
        } else {
            paint.style = Paint.Style.STROKE
            paint.color = Color.argb(188, 13, 20, 24)
            paint.strokeWidth = stroke * 1.6f
            shape()
            paint.color = mark.ink.argb
            paint.strokeWidth = stroke
            shape()
        }
    }
}

/** Editor never owns the original, its signature, or a path supplied by the caller. */
internal suspend fun saveAnnotatedCopy(
    db: ReportDatabase,
    repository: PhotoRepository,
    filesDir: File,
    original: PhotoEntity,
    marks: List<GalleryMark>,
): PhotoEntity = withContext(Dispatchers.IO) {
    require(marks.isNotEmpty() && marks.all { it.valid })
    val frame = repository.annotationFrame(original)
    try {
        val w = frame.width
        val h = frame.height
        val footer = (min(w, h) * .064f).toInt().coerceAtLeast(1)
        val output = Bitmap.createBitmap(w, h + footer, Bitmap.Config.ARGB_8888)
        val id = UUID.randomUUID().toString()
        val relativePath = "photos/$QUICK_PHOTO_ID/$id.jpg"
        val file = privateFile(filesDir, relativePath)
        var created = false
        var inserted = false
        try {
            val canvas = Canvas(output)
            canvas.drawColor(Color.rgb(23, 37, 42))
            canvas.drawBitmap(frame, 0f, 0f, null)
            canvas.save()
            canvas.clipRect(0, 0, w, h)
            canvas.drawGalleryMarks(w.toFloat(), h.toFloat(), marks)
            canvas.restore()
            val label = "ANOTASI  ·  SUMBER " + original.sourceSha256.take(12).uppercase()
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                typeface = Typeface.DEFAULT_BOLD
                textSize = footer * .55f
                textAlign = Paint.Align.CENTER
                textSize *= min(1f, w * .92f / measureText(label))
            }
            canvas.drawText(label, w / 2f, h + (footer - paint.descent() - paint.ascent()) / 2f, paint)
            file.parentFile?.let { check(it.isDirectory || it.mkdirs()) }
            check(file.createNewFile())
            created = true
            file.outputStream().use {
                check(output.compress(Bitmap.CompressFormat.JPEG, 95, it))
                it.fd.sync()
            }
            val digest = file.productPdfSha256()
            currentCoroutineContext().ensureActive()
            withContext(NonCancellable) {
                val added = db.withTransaction {
                    val dao = db.photoDao()
                    val saved = checkNotNull(dao.assetById(original.id))
                    check(saved.sourceSha256 == original.sourceSha256)
                    check(db.reportDao().byId(saved.reportId)?.deleteState == "ACTIVE")
                    val proof = dao.evidenceForPhoto(saved.id)
                    check(proof == null || proof.state == "SEALED")
                    db.quickContext()
                    val edited = PhotoEntity(
                        id = id, reportId = QUICK_PHOTO_ID, sourceRelativePath = relativePath,
                        sourceKind = "ANNOTATION", sourceSha256 = digest, mimeType = "image/jpeg",
                        byteSize = file.length(), pixelWidth = w, pixelHeight = h + footer,
                        captureTimeUtcEpochMs = null, importedAtEpochMs = System.currentTimeMillis(),
                        orientationDegrees = 0, sortOrder = dao.nextSortOrder(QUICK_PHOTO_ID),
                        processingStatus = "SOURCE_SAVED",
                    )
                    // No fake CAMERA/IMPORT row, no second signature, no new report use.
                    dao.insertAsset(edited)
                    edited
                }
                inserted = true
                added
            }
        } finally {
            output.recycle()
            if (created && !inserted) file.delete()
        }
    } finally { frame.recycle() }
}
