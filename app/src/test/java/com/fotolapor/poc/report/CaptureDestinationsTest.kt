package com.fotolapor.poc.report

import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.ProjectEntity
import com.fotolapor.poc.report.data.ReportDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureDestinationsTest {
    private val alpha = ProjectEntity("A", "Alpha", 1L, 1L)
    private val beta = ProjectEntity("B", "Beta", 2L, 2L)
    private val projects = listOf(alpha, beta)
    private val reportA = ReportDraft(
        id = "report-a", templateId = "template", templateSchemaVersion = 1,
        templateContentRevision = 1, templateDefinitionSha256 = "0".repeat(64),
        templateName = "Sales", title = "Same title", jobDate = "2026-12-12",
        staffName = "QA", locationText = null, status = "DRAFT",
        createdAtEpochMs = 1L, updatedAtEpochMs = 1L, revision = 0,
        deleteState = "ACTIVE", projectId = alpha.id, photoWatermarkConfigJson = "{}",
    )
    private val reportB = reportA.copy(id = "report-b", projectId = beta.id)

    @Test fun newEmptyProjectCannotCaptureIntoPreviouslyActiveReport() {
        val dashboard = CaptureDestinations(listOf(reportA), projects, beta.id, reportA.id)
        assertNull(dashboard.active)
        assertTrue(dashboard.candidates.isEmpty())
        assertNull(dashboard.forTap(beta.id, reportA.id))
    }

    @Test fun sameNameIsNotIdentityAndSingleCandidateIsNotAutomaticConsent() {
        val rows = listOf(reportA, reportB)
        val dashboard = CaptureDestinations(rows, projects, beta.id, reportA.id)
        assertEquals(listOf(reportB), dashboard.candidates)
        assertNull(dashboard.active)
        val back = CaptureDestinations(rows, projects, alpha.id, reportA.id)
        assertEquals(reportA, back.forTap(alpha.id, reportA.id))
        assertEquals("Alpha", back.activeProjectName)
        assertNull(back.forTap(beta.id, reportA.id))
        assertNull(back.forTap(alpha.id, reportB.id))
        assertNull(back.forTap(null, reportA.id))
    }

    @Test fun archivesOrPendingDeletionDoNotBecomeAnImplicitReplacement() {
        val invalid = listOf(
            reportA.copy(deleteState = "DELETE_PENDING"),
            reportB,
            reportB.copy(id = "orphan", projectId = null),
            reportB.copy(id = "gone", projectId = "C"),
        )
        val dashboard = CaptureDestinations(invalid, listOf(alpha, beta.copy(isArchived = true)), null, reportB.id)
        assertTrue(dashboard.candidates.isEmpty())
        assertNull(dashboard.active)
    }

    @Test fun filteredPairsKeepOriginalGalleryPositionAndReportIdentity() {
        val before = PhotoEntity(
            id = "1", reportId = reportA.id, sourceRelativePath = "fixture/a.jpg", sourceKind = "IMPORT",
            sourceSha256 = "a".repeat(64), mimeType = "image/jpeg", byteSize = 1L, pixelWidth = 4,
            pixelHeight = 3, captureTimeUtcEpochMs = 1L, importedAtEpochMs = 1L,
            orientationDegrees = 0, sortOrder = 0, processingStatus = "SOURCE_SAVED", categoryId = "BEFORE",
        )
        val after = before.copy(id = "2", categoryId = "AFTER")
        val photos = listOf(
            before, after, after.copy(id = "3", pairId = "pair"), after.copy(id = "4"),
            after.copy(id = "5", reportId = reportB.id),
        )
        assertEquals(listOf(2, 4), matchingPhotoChoices(photos, before).map { it.index + 1 })
        assertEquals(listOf(1), matchingPhotoChoices(photos, after).map { it.index + 1 })
    }
}
