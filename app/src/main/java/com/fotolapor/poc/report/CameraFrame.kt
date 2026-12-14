package com.fotolapor.poc.report

import kotlin.math.abs

/** Describe the dimensions CameraX actually delivered. Never rewrite a camera JPEG to
 * make a ratio claim true: the unmodified delivered bytes are the signed original. */
internal fun cameraFrameNotice(width: Int, height: Int, wide: Boolean): String? {
    require(width > 0 && height > 0)
    val long = maxOf(width, height)
    val short = minOf(width, height)
    val expected = if (wide) "16:9" else "4:3"
    val actual = when {
        abs(long - short * (16.0 / 9.0)) <= 2.0 -> "16:9"
        abs(long - short * (4.0 / 3.0)) <= 2.0 -> "4:3"
        else -> "$width × $height"
    }
    return if (actual == expected) null else "Hasil kamera $actual, bukan $expected. Foto asli dipertahankan."
}
