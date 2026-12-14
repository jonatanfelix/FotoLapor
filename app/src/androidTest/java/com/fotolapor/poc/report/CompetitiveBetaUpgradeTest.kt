package com.fotolapor.poc.report

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fotolapor.poc.report.data.PhotoOrderMode
import com.fotolapor.poc.report.data.PhotoOrdering
import com.fotolapor.poc.report.data.productPdfSha256
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Check a real v12 install with CameraX-sealed assets and shared memberships, upgraded via install -r. */
@RunWith(AndroidJUnit4::class)
class CompetitiveBetaUpgradeTest {
    @Test fun preservesV12ProofAndRendersPreviouslySharedReport() = runBlocking {
        BetaFixture(betaRun("legacy")).use { fixture ->
            val old = fixture.read("capture")
            val priorReport = fixture.read("journey")
            val receipt = fixture.receipt()
            assertEquals(12, old.getInt("schema"))
            assertEquals(12, priorReport.getInt("schema"))
            assertEquals(13, receipt.getInt("schema"))
            assertEquals(old.getString("apkSha256"), priorReport.getString("apkSha256"))
            assertNotEquals(old.getString("apkSha256"), receipt.getString("apkSha256"))
            assertNotEquals(priorReport.getInt("pid"), receipt.getInt("pid"))
            val previousFile = File(fixture.root, "journey.pdf")
            val previousSha = previousFile.productPdfSha256()
            assertEquals(priorReport.getString("pdfSha256"), previousSha)
            val all = fixture.photos.galleryPhotos().associateBy { it.id }
            for (key in listOf("first", "second")) {
                val first = old.getJSONObject(key)
                val compared = fixture.proof(all.getValue(first.getString("photoId")))
                val keys = first.keys().asSequence().toList()
                keys.forEach { name -> assertEquals("Changed immutable field: " + name, first.opt(name), compared.opt(name)) }
            }
            val id = priorReport.getString("report")
            val report = requireNotNull(fixture.reports.report(id))
            assertEquals(priorReport.getString("title"), report.title)
            assertTrue("legacy report must not be silently converted to a session", report.autoLaporJson.isBlank())
            val rows = PhotoOrdering.ordered(fixture.photos.photosForReport(id), PhotoOrderMode.fromStored(report.photoOrderMode))
            val ids = priorReport.getJSONArray("photoIds")
            val captions = priorReport.getJSONArray("captions")
            assertEquals((0 until ids.length()).map(ids::getString), rows.map { it.id })
            assertEquals((0 until captions.length()).map(captions::getString), rows.map { it.caption })
            val fresh = fixture.export("v13-rerender", id, rows)
            assertEquals(previousSha, File(fixture.root, "journey.pdf").productPdfSha256())
            assertEquals(priorReport.getInt("pages"), fresh.getJSONArray("pagePngSha256").length())
            receipt.put("oldApk", old.getString("apkSha256"))
                .put("oldPdfSha256", previousSha)
                .put("newPdf", fresh)
                .put("historicalProofsChecked", 2)
                .put("reportId", id)
            fixture.store("v13-upgrade", receipt)
        }
    }
}
