package com.fotolapor.poc.report

import org.junit.Assert.*
import org.junit.Test

class CameraFrameTest {
    @Test fun nativeJpegsAndPixelRoundingNeedNoWarning() {
        assertNull(cameraFrameNotice(1920, 1080, true))
        assertNull(cameraFrameNotice(1080, 1920, true))
        assertNull(cameraFrameNotice(4032, 2269, true))
        assertNull(cameraFrameNotice(3024, 4032, false))
        assertNull(cameraFrameNotice(640, 480, false))
    }

    @Test fun unsupportedRatioDisclosesTheActualFrameForBothSensorRotations() {
        for ((w, h) in listOf(640 to 480, 480 to 640)) {
            val message = checkNotNull(cameraFrameNotice(w, h, true))
            assertTrue("4:3, bukan 16:9" in message && "asli" in message)
        }
        for ((w, h) in listOf(1080 to 1920, 1920 to 1080)) {
            val message = checkNotNull(cameraFrameNotice(w, h, false))
            assertTrue("16:9, bukan 4:3" in message && "asli" in message)
        }
    }

    @Test fun nonstandardAspectReportsExactPixels() {
        assertTrue("3024 × 3024" in checkNotNull(cameraFrameNotice(3024, 3024, true)))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectUndecodableSensorBounds() {
        cameraFrameNotice(-1, -1, true)
    }
}
