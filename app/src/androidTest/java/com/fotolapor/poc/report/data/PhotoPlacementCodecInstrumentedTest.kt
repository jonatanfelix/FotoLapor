package com.fotolapor.poc.report.data

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhotoPlacementCodecInstrumentedTest {
    @Test fun placementJsonRoundTripsCanonicallyAndRejectsUnsupportedOrInvalidValues() {
        val placement = PhotoPlacementV1(
            fitMode = PhotoFitMode.COVER,
            focalX = 1_250,
            focalY = 8_750,
            zoomPermille = 1_750,
        )
        val encoded = PhotoPlacementJson.encode(placement)

        assertEquals(placement, PhotoPlacementJson.decode(encoded))
        assertEquals(encoded, PhotoPlacementJson.encode(PhotoPlacementJson.decode(encoded)))
        expectIllegalArgument {
            PhotoPlacementJson.decode(encoded.replace("\"version\":1", "\"version\":2"))
        }
        expectIllegalArgument {
            PhotoPlacementJson.decode(encoded.replace("\"focalX\":1250", "\"focalX\":10001"))
        }
        expectIllegalArgument {
            PhotoPlacementJson.decode(
                "{\"version\":1,\"fitMode\":\"CONTAIN\",\"focalX\":5001,\"focalY\":5000,\"zoomPermille\":1000}",
            )
        }
        expectIllegalArgument {
            PhotoPlacementJson.decode("{\"version\":1,\"fitMode\":\"UNKNOWN\",\"focalX\":5000,\"focalY\":5000,\"zoomPermille\":1000}")
        }
    }

    private fun expectIllegalArgument(block: () -> Unit) {
        try {
            block()
        } catch (_: IllegalArgumentException) {
            return
        }
        throw AssertionError("Expected IllegalArgumentException")
    }
}
