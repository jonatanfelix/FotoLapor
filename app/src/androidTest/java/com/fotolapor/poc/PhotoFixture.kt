package com.fotolapor.poc

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.fotolapor.poc.layout.LayoutPhoto
import java.io.File

/** Deterministic mixed-orientation JPEG fixtures; the exporter decodes one source image at a time. */
internal object PhotoFixture {
    data class Fixture(val photos: List<LayoutPhoto>, private val directory: File) {
        private var previousBitmap: Bitmap? = null

        val jpegFiles: List<File>
            get() = photos.map { File(directory, "${it.id}.jpg") }
        val priorBitmapRecycled: Boolean
            get() = previousBitmap?.isRecycled != false

        fun writeJpegs(): List<File> {
            check(directory.exists() || directory.mkdirs())
            return photos.mapIndexed { index, photo ->
                val bitmap = createBitmap(photo, index)
                val destination = File(directory, "${photo.id}.jpg")
                try {
                    destination.outputStream().use { output ->
                        check(bitmap.compress(Bitmap.CompressFormat.JPEG, 88, output))
                    }
                } finally {
                    bitmap.recycle()
                }
                destination
            }
        }

        fun bitmap(photo: LayoutPhoto): Bitmap? {
            check(previousBitmap?.isRecycled != false) {
                "PdfExportEngine retained the previous decoded bitmap"
            }
            val file = File(directory, "${photo.id}.jpg")
            val bitmap = BitmapFactory.decodeFile(file.absolutePath) ?: return null
            previousBitmap = bitmap
            return bitmap
        }
    }

    fun create(directory: File, count: Int = 20): Fixture {
        val photos = (0 until count).map { index ->
            val id = "P%02d".format(index + 1)
            val category = when ((index / 5) % 4) {
                0 -> "BEFORE"
                1 -> "LIST"
                2 -> "GRID"
                else -> "AFTER"
            }
            val (width, height) = when (index % 6) {
                0 -> 240 to 400
                1 -> 400 to 240
                2 -> 320 to 480
                3 -> 480 to 320
                4 -> 360 to 640
                else -> 640 to 360
            }
            val captureMinute = index * 2
            val caption = "$id 2026-11-06 09:%02d | $category | Note $id".format(captureMinute)
            LayoutPhoto(id, category, width, height, caption)
        }
        return Fixture(photos, directory)
    }

    private fun createBitmap(photo: LayoutPhoto, index: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(photo.widthPixels, photo.heightPixels, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.rgb((index * 37) % 255, (index * 71) % 255, (index * 97) % 255))
        Paint(Paint.ANTI_ALIAS_FLAG).also { paint ->
            if (photo.id == "P01") {
                paint.color = Color.WHITE
                canvas.drawRect(8f, 8f, 120f, 60f, paint)
                paint.color = Color.BLACK
                paint.textSize = 28f
                canvas.drawText(photo.id, 18f, 42f, paint)
            } else {
                paint.color = Color.WHITE
                paint.textSize = 28f
                canvas.drawText(photo.id, 12f, 40f, paint)
            }
        }
        return bitmap
    }
}
