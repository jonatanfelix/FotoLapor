package com.fotolapor.poc.report

import com.fotolapor.poc.layout.FitMode
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.layout.LayoutPhoto
import com.fotolapor.poc.layout.LayoutPlan
import com.fotolapor.poc.layout.LayoutPlanner
import com.fotolapor.poc.layout.renderedBounds
import com.fotolapor.poc.watermark.PhotoWatermarkMetadata
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** R18/R20: exercise real report input, not the gallery's illustrative data. */
class StudioBuiltinCatalogTest {
    private val facts = mapOf(
        "JUDUL" to "Kondisi lokasi",
        "TANGGAL" to "2026-12-12",
        "PETUGAS" to "Rini",
        "LOKASI" to "Gudang 2",
        "CATATAN" to "Pemeriksaan selesai",
    )

    private fun photos(template: BuiltInTemplate, count: Int): List<LayoutPhoto> {
        val groups = template.photoCategoryIds
        return List(count) { i ->
            val category = groups[i % groups.size]
            LayoutPhoto(
                id = "qa-$i",
                category = category,
                widthPixels = if (i % 3 == 0) 600 else 800,
                heightPixels = if (i % 3 == 1) 600 else 800,
                caption = "Bukti foto $i",
                pairId = if (category == "BEFORE" || category == "AFTER") "set-${i / groups.size}" else null,
                watermarkMetadata = PhotoWatermarkMetadata(date = "2026-12-12"),
            )
        }
    }

    private fun plan(
        template: BuiltInTemplate,
        photos: List<LayoutPhoto>,
        values: Map<String, String> = facts,
        sealed: Set<String> = emptySet(),
    ): LayoutPlan {
        val doc = ReportPreviewCompiler.builtInTemplateDocument(template, values, sampleData = false)
        return LayoutPlanner.create(
            template = doc, photos = photos, scalarValues = values,
            reportFieldValues = mapOf(
                "ac-keluhan" to "Aliran lemah", "ac-tindakan" to "Bersihkan saringan",
                "ac-hasil" to "Aliran normal", "progress-area" to "Area kerja C",
                "sales-tujuan" to "Survei awal", "maintenance-asset" to "Pompa 2",
                "inspection-area" to "Zona timur",
            ),
            frozenWatermarkLines = photos.associate { it.id to listOf("Segel ${it.id}") },
            preStampedPhotoIds = sealed,
        )
    }

    // Explicitly project the stable geometry and content of the plan: do not hash a
    // framework's PDF bytes, device fonts or the toString() of entire data classes.
    private fun fingerprint(plan: LayoutPlan) = BuiltInTemplates.sha256(buildString {
        for (page in plan.pages) {
            appendLine("${page.widthPoints}|${page.heightPoints}|${page.tokens.version}|${page.footer.top}")
            for (e in page.elements) {
                val b = e.bounds
                append("${b.left}|${b.top}|${b.right}|${b.bottom}|")
                when (e) {
                    is LayoutElement.Text -> appendLine("text|${e.style}|${e.align}|${e.text}")
                    is LayoutElement.Photo -> appendLine("photo|${e.photo.id}|${e.fitMode}|${e.watermarkLines}")
                    is LayoutElement.TableCell -> appendLine("cell|${e.isHeader}|${e.showBorder}")
                    is LayoutElement.Decoration -> appendLine("decoration|${e.kind}")
                    is LayoutElement.Box -> appendLine("box|${e.fillColor}|${e.strokeColor}")
                    is LayoutElement.Image -> appendLine("image|${e.partName}")
                }
            }
        }
    })

    @Test fun existingReportsResolveExactPriorRevisionsAndKeepTheSameContentAndGeometry() {
        // Generated with this fixture on the last Rimba build (0e8f892), not from the new catalog.
        data class Pin(val id: String, val revision: Int, val definition: String, val layout: String)
        val prior = listOf(
            Pin("builtin.sales", 3,
                "0ec1a8726021322b7928cd1ae3e92d0253a87e8ac3cf82d3b83469a13caa6108",
                "617a717ab4abb382ed1967ed9068ec479cf041b1663a4251144e3b3655c425a8"),
            Pin("builtin.ac", 3,
                "2f5e18bf343156efde0eef3b4e61aa65524201d52671f3c2aaa7cc67fcd03c6f",
                "c27d276cc6bd35123d34fab0649365f63dfddbbd57b48e291067f46a289ae7b6"),
            Pin("builtin.progress", 2,
                "7428927e1b667e13b9f923ff390f97d71edbfbb2f2f2afa00affa180670423ab",
                "6bc8eb85581785ad695f89a96d6d39ba11a23be1cafdde42fd48cedac0b735bd"),
            Pin("builtin.inspection", 3,
                "ccc2be3c3accaf648342cf7e4f9bc00a5cba8721aecfba88fe5065cacb488905",
                "95920a1be9161cf4cefab7423f7acdfcb4f1883b7b8277bcf0969a0d3c8984ef"),
            Pin("builtin.cleaning", 3,
                "828f4e625979c71837e1f6694a1dbac2ae91b1a1a36ffbaca365669e1365cbd8",
                "748ceff248be321838db6bf0209d0d4cf495c4ccc6db7780dc0da972fcf1f2b0"),
            Pin("builtin.maintenance", 3,
                "3b1dd42b0719edf37339fc5672555f610f9d1f4b2c6321548ff28347611a7a8b",
                "b853a41d8575fc0b2969065fb9af629f4daba33b198b5850c321a7ba9e6da06f"),
            Pin("builtin.installation", 3,
                "24ae4fe278f4ef5ce99121cd683ed3d12d0fa13789f1bbb5126227553cb6b19e",
                "00e38fdfa393d934c5e3eac4333af3a0456dafd3406960942f7f7d112df88110"),
            Pin("builtin.general", 4,
                "90dfbb273606b6671a558bcdbf6ff811c0ec23f2f2e891b51e1f488b2f5fa2ef",
                "820d387cd8353e3f3833ed6ee3fdaefc731af16c8069ee190bc61778535c1319"),
        )
        for (pin in prior) {
            val stored = requireNotNull(BuiltInTemplates.resolve(pin.id, pin.revision, pin.definition)) {
                "Missing pinned definition for ${pin.id} r${pin.revision}"
            }
            assertEquals(pin.id, pin.definition, BuiltInTemplates.sha256(stored.canonicalDefinition))
            assertEquals(pin.id, pin.layout, fingerprint(plan(stored, photos(stored, 5))))
            val current = BuiltInTemplates.all.single { it.id == pin.id }
            if (current.contentRevision != pin.revision) {
                assertTrue(pin.id, current.contentRevision > pin.revision)
                assertTrue(pin.id, current.sha256 != pin.definition)
                assertTrue(pin.id, BuiltInTemplates.resolve(pin.id, pin.revision, current.sha256) == null)
                assertTrue("${pin.id} changed revision but not the actual page",
                    pin.layout != fingerprint(plan(current, photos(current, 5))))
            }
        }
    }

    @Test fun emptySingleAndMultiPageReportsPreserveEveryPhotoAndItsCaption() {
        assertEquals(8, BuiltInTemplates.all.size)
        for (template in BuiltInTemplates.all) {
            for (count in listOf(0, 1, 17)) {
                val label = "${template.layoutId} ($count)"
                val source = photos(template, count).mapIndexed { i, photo ->
                    photo.copy(caption = "Awal-$i " + "Periksa aliran dengan saksama. ".repeat(4) + "Akhir-$i.")
                }
                val metadata = facts + ("CATATAN" to "Cek area kerja. ".repeat(38) + "AkhirCatatan")
                val sealed = setOf("qa-0")
                val result = plan(template, source, metadata, sealed)
                assertTrue(label, result.pages.isNotEmpty())
                if (count == 17) assertTrue(label, result.pages.size > 1)
                val all = result.pages.flatMap { it.elements }
                val pictures = all.filterIsInstance<LayoutElement.Photo>()
                assertEquals(label, source.map { it.id }.sorted(), pictures.map { it.photo.id }.sorted())
                val rendered = all.filterIsInstance<LayoutElement.Text>().joinToString("") { it.text }
                    .filterNot(Char::isWhitespace)
                assertTrue("$label missing notes tail", "AkhirCatatan" in rendered)
                for (picture in pictures) {
                    val photo = picture.photo
                    assertEquals(label, FitMode.CONTAIN, picture.fitMode)
                    val expected = if (photo.id in sealed) emptyList() else listOf("Segel ${photo.id}")
                    assertEquals("$label stamp ${photo.id}", expected, picture.watermarkLines)
                    assertTrue("$label caption ${photo.id}", photo.caption.filterNot(Char::isWhitespace) in rendered)
                    val box = picture.renderedBounds()
                    assertEquals(label, photo.widthPixels.toDouble() / photo.heightPixels,
                        ((box.right - box.left) / (box.bottom - box.top)).toDouble(), 0.002)
                }
                result.pages.forEachIndexed { i, page ->
                    assertEquals("$label width", 595f, page.widthPoints, 1f)
                    assertEquals("$label height", 842f, page.heightPoints, 1f)
                    for (e in page.elements) {
                        val b = e.bounds
                        assertTrue("$label page $i outside A4 $b", b.left >= -0.01f && b.top >= -0.01f &&
                            b.right <= page.widthPoints + 0.01f && b.bottom <= page.heightPoints + 0.01f)
                        if (e is LayoutElement.Photo) {
                            assertTrue("$label page $i covers footer", b.bottom <= page.footer.top + 0.01f)
                        }
                    }
                }
            }
        }
    }

    @Test fun comparisonPagesFollowExplicitPairIdsNotListPosition() {
        for (t in BuiltInTemplates.all.filter { "BEFORE" in it.photoCategoryIds }) {
            val source = photos(t, t.photoCategoryIds.size * 3)
            val reversedAfter = source.filter { it.category == "AFTER" }.reversed()
            val mixed = source.filterNot { it.category == "AFTER" } + reversedAfter
            val result = plan(t, mixed)
            source.filter { it.category == "BEFORE" }.forEach { before ->
                val matches = result.pages.single { page ->
                    page.elements.filterIsInstance<LayoutElement.Photo>().any { it.photo.id == before.id }
                }.elements.filterIsInstance<LayoutElement.Photo>().filter { it.photo.pairId == before.pairId }
                assertEquals("${t.layoutId} ${before.id}", listOf("BEFORE", "AFTER"), matches.map { it.photo.category })
            }
        }
    }
}
