package com.fotolapor.poc.report.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoPlacementTest {
    @Test fun containIsCenteredOneToOneAndRejectsOtherValues() {
        assertEquals(PhotoPlacementV1.DEFAULT, PhotoPlacementV1())
        expectIllegalArgument {
            PhotoPlacementV1(PhotoFitMode.CONTAIN, focalX = 5_001)
        }
        expectIllegalArgument {
            PhotoPlacementV1(PhotoFitMode.CONTAIN, zoomPermille = 1_001)
        }
    }

    @Test fun coverAcceptsInclusiveBoundsAndRejectsInvalidCoordinatesOrZoom() {
        val edge = PhotoPlacementV1(
            PhotoFitMode.COVER,
            focalX = 0,
            focalY = 10_000,
            zoomPermille = 4_000,
        )
        assertEquals(0, edge.focalX)
        assertEquals(10_000, edge.focalY)
        assertEquals(4_000, edge.zoomPermille)
        expectIllegalArgument { PhotoPlacementV1(PhotoFitMode.COVER, focalX = -1) }
        expectIllegalArgument { PhotoPlacementV1(PhotoFitMode.COVER, focalY = 10_001) }
        expectIllegalArgument { PhotoPlacementV1(PhotoFitMode.COVER, zoomPermille = 999) }
        expectIllegalArgument { PhotoPlacementV1(PhotoFitMode.COVER, zoomPermille = 4_001) }
    }

    @Test fun containPreservesOrientedAspectRatioAndCentersLetterboxing() {
        val geometry = PhotoCropResolver.resolve(
            sourceWidth = 4_000,
            sourceHeight = 3_000,
            orientationDegrees = 90,
            frameWidth = 300.0,
            frameHeight = 300.0,
            placement = PhotoPlacementV1.DEFAULT,
        )

        assertEquals(3_000, geometry.orientedWidth)
        assertEquals(4_000, geometry.orientedHeight)
        assertEquals(0.0, geometry.sourceRect.left, 0.0)
        assertEquals(1.0, geometry.sourceRect.right, 0.0)
        assertEquals(0.75, geometry.destinationRect.width, 1e-12)
        assertEquals(1.0, geometry.destinationRect.height, 1e-12)
        assertEquals(0.125, geometry.destinationRect.left, 1e-12)
        assertEquals(0.0, geometry.destinationRect.top, 1e-12)
    }

    @Test fun coverUsesFrameAspectZoomsAroundFocalAndClampsToOrientedBounds() {
        val placement = PhotoPlacementV1(
            fitMode = PhotoFitMode.COVER,
            focalX = 0,
            focalY = 10_000,
            zoomPermille = 4_000,
        )
        val geometry = PhotoCropResolver.resolve(
            sourceWidth = 4_000,
            sourceHeight = 3_000,
            orientationDegrees = 0,
            frameWidth = 300.0,
            frameHeight = 300.0,
            placement = placement,
        )
        val crop = geometry.sourceRect

        assertEquals(0.1875, crop.width, 1e-12)
        assertEquals(0.25, crop.height, 1e-12)
        assertEquals(0.0, crop.left, 0.0)
        assertEquals(0.75, crop.top, 1e-12)
        assertEquals(1.0, crop.bottom, 0.0)
        assertEquals(1.0, geometry.destinationRect.width, 0.0)
        assertEquals(1.0, geometry.destinationRect.height, 0.0)
        assertEquals(1.0, (crop.width * geometry.orientedWidth) / (crop.height * geometry.orientedHeight), 1e-12)
        assertTrue(crop.left >= 0.0 && crop.top >= 0.0)
        assertTrue(crop.right <= 1.0 && crop.bottom <= 1.0)
    }

    @Test fun exifOrientationsUseTheExifOrientedPlaneAndResolveDeterministically() {
        val placement = PhotoPlacementV1(PhotoFitMode.COVER, focalX = 2_500, focalY = 7_500, zoomPermille = 1_750)
        val geometries = listOf(0, 90, 180, 270).map { orientation ->
            PhotoCropResolver.resolve(4_000, 3_000, orientation, 320.0, 240.0, placement)
        }

        assertEquals(4_000, geometries[0].orientedWidth)
        assertEquals(3_000, geometries[0].orientedHeight)
        assertEquals(3_000, geometries[1].orientedWidth)
        assertEquals(4_000, geometries[1].orientedHeight)
        assertEquals(4_000, geometries[2].orientedWidth)
        assertEquals(3_000, geometries[2].orientedHeight)
        assertEquals(3_000, geometries[3].orientedWidth)
        assertEquals(4_000, geometries[3].orientedHeight)
        assertEquals(geometries[1], geometries[3])
        assertEquals(
            geometries[1],
            PhotoCropResolver.resolve(4_000, 3_000, 90, 320.0, 240.0, placement),
        )
    }


    @Test fun containRoundingAtCommonFramePixelSizesStaysInsideNormalizedBounds() {
        listOf(
            Triple(3_000, 2_000, 0),
            Triple(3_000, 2_000, 90),
        ).forEach { (sourceWidth, sourceHeight, orientation) ->
            listOf(210.0, 420.0).forEach { frameSize ->
                val destination = PhotoCropResolver.resolve(
                    sourceWidth = sourceWidth,
                    sourceHeight = sourceHeight,
                    orientationDegrees = orientation,
                    frameWidth = frameSize,
                    frameHeight = frameSize,
                    placement = PhotoPlacementV1.DEFAULT,
                ).destinationRect

                assertTrue(destination.left >= 0.0)
                assertTrue(destination.top >= 0.0)
                assertTrue(destination.right <= 1.0)
                assertTrue(destination.bottom <= 1.0)
            }
        }
    }

    @Test fun invalidImageAndFrameGeometryIsRejected() {
        expectIllegalArgument { PhotoCropResolver.resolve(0, 100, 0, 100.0, 100.0, PhotoPlacementV1.DEFAULT) }
        expectIllegalArgument { PhotoCropResolver.resolve(100, 100, 45, 100.0, 100.0, PhotoPlacementV1.DEFAULT) }
        expectIllegalArgument { PhotoCropResolver.resolve(100, 100, 0, 0.0, 100.0, PhotoPlacementV1.DEFAULT) }
        expectIllegalArgument { PhotoCropResolver.resolve(100, 100, 0, 100.0, Double.NaN, PhotoPlacementV1.DEFAULT) }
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
