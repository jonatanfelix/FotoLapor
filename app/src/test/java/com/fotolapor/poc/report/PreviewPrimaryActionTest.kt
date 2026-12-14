package com.fotolapor.poc.report

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreviewPrimaryActionTest {
    private fun resolve(
        verified: Boolean = false,
        status: ProductPdfDestinationStatus? = null,
        warnings: Int = 0,
        pageReady: Boolean = true,
        pointerLoaded: Boolean = true,
        pageLoadFailed: Boolean = false,
        exportActive: Boolean = false,
        exportStale: Boolean = false,
        destinationInProgress: Boolean = false,
        shareOnDemand: Boolean = false,
        sharing: Boolean = false,
    ) = resolvePreviewPrimaryAction(
        pointerLoaded = pointerLoaded,
        pageReady = pageReady,
        pageLoadFailed = pageLoadFailed,
        pendingWarningCount = warnings,
        verifiedPdfPresent = verified,
        exportActive = exportActive,
        exportStale = exportStale,
        destinationStatus = status,
        destinationInProgress = destinationInProgress,
        shareOnDemand = shareOnDemand,
        sharing = sharing,
    )

    @Test
    fun verifiedPdfWithoutDestinationSharesThePrivateCopyDirectly() {
        val state = resolve(verified = true)
        assertEquals(PreviewPrimaryActionKind.SHARE_PDF, state.kind)
        assertEquals("Bagikan PDF", state.label)
        assertTrue(state.enabled)
    }

    @Test
    fun sharingAlsoWorksAfterDestinationSucceeded() {
        val state = resolve(verified = true, status = ProductPdfDestinationStatus.SUCCEEDED)
        assertEquals(PreviewPrimaryActionKind.SHARE_PDF, state.kind)
        assertEquals("Bagikan PDF", state.label)
        assertTrue(state.enabled)
    }

    @Test
    fun savePermissionOrCancelledPickerDoesNotBlockPrivateSharing() {
        for (status in listOf(
            ProductPdfDestinationStatus.DESTINATION_PERMISSION_REQUIRED,
            ProductPdfDestinationStatus.AWAITING_DESTINATION,
        )) {
            val state = resolve(verified = true, status = status)
            assertEquals(PreviewPrimaryActionKind.SHARE_PDF, state.kind)
            assertEquals("Bagikan PDF", state.label)
        }
    }

    @Test
    fun betaShareCreatesFirstAndHonorsPreviewGuards() {
        val create = resolve(shareOnDemand = true)
        assertEquals(PreviewPrimaryActionKind.CREATE_AND_SHARE_PDF, create.kind)
        assertEquals("Bagikan PDF", create.label)
        assertTrue(create.enabled)
        assertEquals(PreviewPrimaryActionKind.OPEN_WARNINGS, resolve(shareOnDemand = true, warnings = 1).kind)
        assertFalse(resolve(shareOnDemand = true, pageReady = false).enabled)
        assertFalse(resolve(shareOnDemand = true, sharing = true).enabled)
        assertFalse(resolve(shareOnDemand = true, exportActive = true, verified = true).enabled)
        assertFalse(resolve(shareOnDemand = true, pageLoadFailed = true, verified = true).enabled)
        assertEquals(
            PreviewPrimaryActionKind.RELOAD_PREVIEW,
            resolve(shareOnDemand = true, verified = true, exportStale = true).kind,
        )
    }

    @Test
    fun copyingAndInProgressDestinationAreDisabled() {
        assertFalse(
            resolve(verified = true, status = ProductPdfDestinationStatus.COPYING).enabled,
        )
        assertFalse(resolve(verified = true, destinationInProgress = true).enabled)
    }

    @Test
    fun pendingWarningsOpenReviewInsteadOfExporting() {
        val state = resolve(warnings = 2)
        assertEquals(PreviewPrimaryActionKind.OPEN_WARNINGS, state.kind)
        assertTrue(state.enabled)
    }

    @Test
    fun staleExportReloadsPreview() {
        val state = resolve(exportStale = true)
        assertEquals(PreviewPrimaryActionKind.RELOAD_PREVIEW, state.kind)
        assertTrue(state.enabled)
    }

    @Test
    fun notReadyStatesAreDisabledCreate() {
        assertEquals(PreviewPrimaryActionKind.NONE, resolve(pageReady = false).kind)
        assertEquals(PreviewPrimaryActionKind.NONE, resolve(pointerLoaded = false).kind)
        assertEquals(PreviewPrimaryActionKind.NONE, resolve(pageLoadFailed = true).kind)
        assertEquals(PreviewPrimaryActionKind.NONE, resolve(exportActive = true).kind)
    }

    @Test
    fun readyStateCreatesPdf() {
        val state = resolve()
        assertEquals(PreviewPrimaryActionKind.CREATE_PDF, state.kind)
        assertEquals("Buat PDF", state.label)
        assertTrue(state.enabled)
    }
}
