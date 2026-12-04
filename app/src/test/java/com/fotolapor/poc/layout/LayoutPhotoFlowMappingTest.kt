package com.fotolapor.poc.layout

import com.fotolapor.poc.docx.PhotoFlowMapping
import com.fotolapor.poc.docx.TemplateBodyBlock
import com.fotolapor.poc.docx.TemplateDocument
import com.fotolapor.poc.docx.TokenBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test

class LayoutPhotoFlowMappingTest {
    @Test fun mapsListGridAndCategoryPlaceholdersAndPaginatesTwentyMixedOrientations() {
        val tokens = listOf(
            TokenBlock.PhotoList,
            TokenBlock.PhotoGrid(2),
            TokenBlock.PhotoCategory("BEFORE"),
        )
        val template = TemplateDocument(
            blocks = tokens,
            scalarTokens = emptySet(),
            unknownTokens = emptyList(),
            schemaVersion = 4,
            bodyBlocks = listOf(TemplateBodyBlock.Paragraph(tokens)),
            photoFlowMappings = listOf(
                PhotoFlowMapping(categoryId = "BEFORE"),
                PhotoFlowMapping(categoryId = "PROCESS"),
                PhotoFlowMapping(categoryId = "AFTER"),
            ),
        )
        val photos = (1..20).map { number ->
            val category = when (number) {
                in 1..7 -> "BEFORE"
                in 8..13 -> "PROCESS"
                else -> "AFTER"
            }
            val portrait = number % 2 == 0
            LayoutPhoto(
                id = "P%02d".format(number),
                category = category,
                widthPixels = if (portrait) 1200 else 1800,
                heightPixels = if (portrait) 1800 else 1200,
                caption = "Contoh $number",
            )
        }

        val plan = LayoutPlanner.create(template, photos)
        val renderedPhotos = plan.pages.flatMap { page ->
            val pagePhotos = page.elements.filterIsInstance<LayoutElement.Photo>()
            pagePhotos.forEach { photo ->
                assertTrue(photo.bounds.left >= 0f)
                assertTrue(photo.bounds.right <= page.widthPoints)
                assertTrue(photo.bounds.top >= 0f)
                assertTrue(photo.bounds.bottom <= page.footer.top)
            }
            pagePhotos
        }
        val renderedIds = renderedPhotos.map { it.photo.id }
        plan.pages.forEach { page ->
            val pagePhotos = page.elements.filterIsInstance<LayoutElement.Photo>()
            pagePhotos.forEachIndexed { index, photo ->
                pagePhotos.drop(index + 1).forEach { other ->
                    val overlaps = photo.bounds.left < other.bounds.right &&
                        other.bounds.left < photo.bounds.right &&
                        photo.bounds.top < other.bounds.bottom &&
                        other.bounds.top < photo.bounds.bottom
                    assertFalse("${photo.photo.id} overlaps ${other.photo.id} on one page", overlaps)
                }
            }
        }

        assertEquals(20, renderedIds.size)
        assertEquals(photos.map { it.id }.toSet(), renderedIds.toSet())
        assertEquals(renderedIds.size, renderedIds.toSet().size)
        assertTrue("Twenty mixed-orientation photos must paginate", plan.pages.size > 1)
        assertTrue(renderedPhotos.any { it.photo.heightPixels > it.photo.widthPixels })
        assertTrue(renderedPhotos.any { it.photo.widthPixels > it.photo.heightPixels })
    }

    @Test fun repeatedPhotosRequireExplicitMappingIntent() {
        val tokens = listOf(TokenBlock.PhotoList, TokenBlock.PhotoGrid(2))
        val photos = (1..4).map { number ->
            LayoutPhoto("P$number", "BEFORE", 1200, 1800)
        }

        fun plan(allowRepeat: Boolean) = LayoutPlanner.create(
            TemplateDocument(
                blocks = tokens,
                scalarTokens = emptySet(),
                unknownTokens = emptyList(),
                schemaVersion = 4,
                bodyBlocks = listOf(TemplateBodyBlock.Paragraph(tokens)),
                photoFlowMappings = listOf(
                    PhotoFlowMapping("BEFORE"),
                    PhotoFlowMapping("BEFORE", allowRepeat = allowRepeat),
                ),
            ),
            photos,
        ).pages.flatMap { page -> page.elements.filterIsInstance<LayoutElement.Photo>() }
            .map { it.photo.id }

        val unique = plan(allowRepeat = false)
        val repeated = plan(allowRepeat = true)

        assertEquals(photos.map { it.id }.toSet(), unique.toSet())
        assertEquals(photos.size, unique.size)
        assertEquals(photos.size * 2, repeated.size)
        assertEquals(photos.map { it.id }.toSet(), repeated.toSet())
        assertTrue(repeated.groupingBy { it }.eachCount().values.all { it == 2 })
    }

    @Test fun incompletePhotoFlowMappingIsRejectedBeforeLayout() {
        val tokens = listOf(TokenBlock.PhotoList, TokenBlock.PhotoGrid(2))
        val template = TemplateDocument(
            blocks = tokens,
            scalarTokens = emptySet(),
            unknownTokens = emptyList(),
            schemaVersion = 4,
            bodyBlocks = listOf(TemplateBodyBlock.Paragraph(tokens)),
            photoFlowMappings = listOf(PhotoFlowMapping("BEFORE")),
        )

        val failure = runCatching { LayoutPlanner.create(template, emptyList()) }.exceptionOrNull()

        assertTrue(failure is LayoutException)
        assertEquals("Photo-flow placeholders must be mapped before preview", failure?.message)
    }
}
