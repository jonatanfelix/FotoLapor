package com.fotolapor.poc.layout

import com.fotolapor.poc.docx.TemplateBodyBlock
import com.fotolapor.poc.docx.TemplateCell
import com.fotolapor.poc.docx.TemplateDocument
import com.fotolapor.poc.docx.TemplateImage
import com.fotolapor.poc.docx.TokenBlock
import com.fotolapor.poc.docx.PhotoFlowMapping
import com.fotolapor.poc.docx.TemplatePhotoCategory
import com.fotolapor.poc.docx.ReportFieldType
import com.fotolapor.poc.docx.TemplateFieldDefinition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutPlanTest {
    @Test fun mapsPhotoBlocksInTemplateOrderAndReservesFooter() {
        val photos = buildList {
            repeat(20) { index ->
                val category = when (index / 5) {
                    0 -> "BEFORE"
                    1 -> "LIST"
                    2 -> "GRID"
                    else -> "AFTER"
                }
                add(LayoutPhoto("P%02d".format(index + 1), category, 1200, if (index % 2 == 0) 1800 else 900))
            }
        }
        val template = TemplateDocument(
            blocks = listOf(
                TokenBlock.PhotoCategory("BEFORE"), TokenBlock.PhotoList,
                TokenBlock.PhotoGrid(2), TokenBlock.PhotoCategory("AFTER")
            ), scalarTokens = emptySet(), unknownTokens = emptyList()
        )

        val plan = LayoutPlanner.create(template, photos)

        assertEquals((1..20).map { "P%02d".format(it) }, plan.pages.flatMap { page ->
            page.elements.filterIsInstance<LayoutElement.Photo>().map { it.photo.id }
        })
        assertTrue(plan.pages.all { page ->
            page.elements.all {
                it.bounds.left >= 36f && it.bounds.right <= 559f &&
                    it.bounds.top >= 36f && it.bounds.bottom <= page.footer.top
            } && page.footer.left == 36f && page.footer.right == 559f &&
                page.footer.top == 776f && page.footer.bottom == 800f &&
                page.footer.bottom < page.heightPoints
        })
    }

    @Test fun routesCustomNamedPhotoCategoryOnlyToItsMatchingLayoutBlock() {
        val template = TemplateDocument(
            blocks = listOf(TokenBlock.PhotoGrid(2)),
            scalarTokens = emptySet(),
            unknownTokens = emptyList(),
            schemaVersion = 8,
            bodyBlocks = listOf(TemplateBodyBlock.Paragraph(listOf(TokenBlock.PhotoGrid(2)))),
            photoFlowMappings = listOf(PhotoFlowMapping("area-entry-01")),
            photoCategories = listOf(TemplatePhotoCategory("area-entry-01", "Area Masuk")),
        )
        val photos = listOf(
            LayoutPhoto("entry", "area-entry-01", 1200, 1600),
            LayoutPhoto("rack", "area-rack-02", 1600, 1200),
        )

        val placed = LayoutPlanner.create(template, photos).pages
            .flatMap { it.elements }
            .filterIsInstance<LayoutElement.Photo>()

        assertEquals(listOf("entry"), placed.map { it.photo.id })
    }

    @Test fun rendersAdjacentTextAndScalarTokensOnTheSameLine() {
        val template = TemplateDocument(
            blocks = emptyList(),
            scalarTokens = setOf("PETUGAS"),
            unknownTokens = emptyList(),
            bodyBlocks = listOf(
                TemplateBodyBlock.Paragraph(
                    listOf(TokenBlock.Text("Petugas lapangan: "), TokenBlock.Scalar("PETUGAS")),
                ),
            ),
        )

        val renderedText = LayoutPlanner.create(
            template = template,
            photos = emptyList(),
            scalarValues = mapOf("PETUGAS" to "Budi Santoso"),
        ).pages.single().elements.filterIsInstance<LayoutElement.Text>().map { it.text }

        assertEquals(listOf("Petugas lapangan: Budi Santoso"), renderedText)
    }
    @Test fun resolvesStableReportFieldValuesInlineInSharedLayout() {
        val field = TemplateFieldDefinition(
            fieldId = "condition",
            type = ReportFieldType.SHORT_TEXT,
            label = "Kondisi Rak",
        )
        val template = TemplateDocument(
            blocks = listOf(TokenBlock.Text("Kondisi rak: "), TokenBlock.ReportField(field.fieldId)),
            scalarTokens = emptySet(),
            unknownTokens = emptyList(),
            formFields = listOf(field),
        )

        val plan = LayoutPlanner.create(
            template = template,
            photos = emptyList(),
            reportFieldValues = mapOf(field.fieldId to "Baik"),
        )

        assertEquals(
            listOf("Kondisi rak: Baik"),
            plan.pages.single().elements.filterIsInstance<LayoutElement.Text>().map { it.text },
        )
    }
    @Test fun expandsRepeatableReportFieldIntoPaginatedNativeTableRows() {
        val field = TemplateFieldDefinition(
            fieldId = "work-items",
            type = ReportFieldType.REPEATABLE_ROW,
            label = "Pekerjaan",
            options = listOf(
                com.fotolapor.poc.docx.TemplateFieldOption("item", "Item"),
                com.fotolapor.poc.docx.TemplateFieldOption("status", "Status"),
            ),
        )
        val template = TemplateDocument(
            blocks = emptyList(),
            scalarTokens = emptySet(),
            unknownTokens = emptyList(),
            schemaVersion = 7,
            bodyBlocks = listOf(TemplateBodyBlock.Paragraph(listOf(TokenBlock.ReportField(field.fieldId)))),
            formFields = listOf(field),
        )

        val plan = LayoutPlanner.create(
            template = template,
            photos = emptyList(),
            reportFieldValues = mapOf(field.fieldId to """[["Ganti filter","Selesai"]]"""),
        )
        val cells = plan.pages.flatMap { it.elements.filterIsInstance<LayoutElement.Text>() }

        assertEquals(listOf("Item", "Status", "Ganti filter", "Selesai"), cells.map { it.text })
        assertTrue(cells.first().style == LayoutTextStyle.TABLE_HEADER)
        assertTrue(cells.none { it.text.contains("[[") })
    }

    @Test fun keepsAuthoredNoticeBeforeOptionalBlankNotes() {
        val notice = TokenBlock.Text("PEKERJAAN DIHENTIKAN")
        val notes = TokenBlock.Scalar("CATATAN")
        val document = TemplateDocument(
            listOf(notice, notes), setOf("CATATAN"), emptyList(),
            bodyBlocks = listOf(
                TemplateBodyBlock.Paragraph(listOf(notice)),
                TemplateBodyBlock.Paragraph(listOf(notes)),
            ),
        )
        val text = LayoutPlanner.create(document, emptyList()).pages.single().elements
            .filterIsInstance<LayoutElement.Text>().map { it.text }
        assertEquals(listOf(notice.value), text)
    }

    @Test fun configuredTableShowsItsHeadersBeforeRowsAreEntered() {
        val field = TemplateFieldDefinition(
            "work", ReportFieldType.REPEATABLE_ROW, "Progres",
            options = listOf(
                com.fotolapor.poc.docx.TemplateFieldOption("desc", "Uraian"),
                com.fotolapor.poc.docx.TemplateFieldOption("qty", "Volume"),
            ),
            table = com.fotolapor.poc.docx.RepeatableTableSettings(showHeader = true),
        )
        val document = TemplateDocument(listOf(TokenBlock.ReportField(field.fieldId)), emptySet(), emptyList(),
            formFields = listOf(field))
        val elements = LayoutPlanner.create(document, emptyList()).pages.single().elements
        assertEquals(listOf("Uraian", "Volume"), elements.filterIsInstance<LayoutElement.Text>().map { it.text })
    }

    @Test fun authoredTableAppearanceSurvivesReopeningWithoutLeakingSampleRows() {
        val settings = com.fotolapor.poc.docx.RepeatableTableSettings(
            showBorders = false,
            headerFillColor = 0xFFABCDEF.toInt(),
            columnAlignments = mapOf("qty" to com.fotolapor.poc.docx.TableColumnAlignment.RIGHT),
            minimumRowHeightPoints = 48,
            sampleRows = listOf(mapOf("work" to "Contoh saja", "qty" to "9")),
            allowReportAddRows = false,
        )
        val field = TemplateFieldDefinition("work", ReportFieldType.REPEATABLE_ROW, "Progres",
            options = listOf(com.fotolapor.poc.docx.TemplateFieldOption("qty", "Jumlah"),
                com.fotolapor.poc.docx.TemplateFieldOption("work", "Pekerjaan")),
            table = settings)
        val document = TemplateDocument(listOf(TokenBlock.ReportField("work")), emptySet(), emptyList(),
            formFields = listOf(field), schemaVersion = 22)
        val directory = java.nio.file.Files.createTempDirectory("table-appearance-").toFile()
        val reopened = try {
            val store = com.fotolapor.poc.template.TemplateDocumentStore(directory)
            store.load(store.save("Progres", document).id)
        } finally {
            directory.deleteRecursively()
        }
        assertEquals(settings, reopened.formFields.single().table)
        val elements = LayoutPlanner.create(reopened, emptyList(), reportFieldValues = mapOf("work" to """[["2","Pasang"]]"""))
            .pages.single().elements
        val header = elements.filterIsInstance<LayoutElement.TableCell>().first()
        assertEquals(settings.headerFillColor, header.headerFillColor)
        assertEquals(false, header.showBorder)
        assertEquals(48f, header.bounds.bottom - header.bounds.top, 0.01f)
        val text = elements.filterIsInstance<LayoutElement.Text>()
        assertEquals(LayoutAlign.RIGHT, text.single { it.text == "2" }.align)
        assertEquals(listOf("Jumlah", "Pekerjaan", "2", "Pasang"), text.map { it.text })
        val preview = com.fotolapor.poc.report.DocxTemplateCandidatePreviewBuilder.create(
            reopened, samplePhotoCount = 0,
        )
        val previewText = preview.layoutPlan.pages.single().elements.filterIsInstance<LayoutElement.Text>()
        assertEquals(listOf("Jumlah", "Pekerjaan", "9", "Contoh saja"), previewText.map { it.text })
    }

    @Test fun tableColumnWidthsFollowStableColumnIds() {
        val field = TemplateFieldDefinition(
            "work", ReportFieldType.REPEATABLE_ROW, "Progres",
            options = listOf(
                com.fotolapor.poc.docx.TemplateFieldOption("qty", "Jumlah"),
                com.fotolapor.poc.docx.TemplateFieldOption("work", "Pekerjaan"),
            ),
            table = com.fotolapor.poc.docx.RepeatableTableSettings(columnWeights = mapOf("work" to 2)),
        )
        val document = TemplateDocument(listOf(TokenBlock.ReportField("work")), emptySet(), emptyList(),
            formFields = listOf(field), schemaVersion = com.fotolapor.poc.docx.TEMPLATE_TABLE_WIDTH_SCHEMA_VERSION)
        val directory = java.nio.file.Files.createTempDirectory("table-widths-").toFile()
        val reopened = try {
            val store = com.fotolapor.poc.template.TemplateDocumentStore(directory)
            store.load(store.save("Progres", document).id)
        } finally {
            directory.deleteRecursively()
        }
        val header = LayoutPlanner.create(reopened, emptyList(), reportFieldValues = mapOf("work" to """[["2","Pasang"]]"""))
            .pages.single().elements.filterIsInstance<LayoutElement.TableCell>().filter { it.isHeader }
        val narrow = header[0].bounds
        val wide = header[1].bounds
        assertEquals(2 * (narrow.right - narrow.left), wide.right - wide.left, 0.01f)
    }

    @Test fun structuredTableRepeatsHeadersAndKeepsAllRowsWithoutBorders() {
        val field = TemplateFieldDefinition(
            fieldId = "tasks",
            type = ReportFieldType.REPEATABLE_ROW,
            label = "Tugas",
            options = listOf(
                com.fotolapor.poc.docx.TemplateFieldOption("item", "Item"),
                com.fotolapor.poc.docx.TemplateFieldOption("qty", "Jumlah"),
            ),
            table = com.fotolapor.poc.docx.RepeatableTableSettings(showBorders = false),
        )
        val token = TokenBlock.ReportField(field.fieldId)
        val template = TemplateDocument(
            listOf(token), emptySet(), emptyList(), formFields = listOf(field),
            schemaVersion = com.fotolapor.poc.docx.TEMPLATE_TABLE_SETTINGS_SCHEMA_VERSION,
        )
        val directory = java.nio.file.Files.createTempDirectory("table-settings-").toFile()
        val reopened = try {
            val store = com.fotolapor.poc.template.TemplateDocumentStore(directory)
            store.load(store.save("Tugas", template).id)
        } finally {
            directory.deleteRecursively()
        }
        val rows = List(40) { index -> listOf("Item-$index", "$index") }
        val plan = LayoutPlanner.create(reopened, emptyList(), reportFieldValues = mapOf(
            field.fieldId to com.fotolapor.poc.report.data.ReportFieldValueCodec.encodeRepeatableRowsDraft(field, rows),
        ))
        assertTrue(plan.pages.size > 1)
        plan.pages.forEach { page ->
            assertTrue(page.elements.none { it is LayoutElement.TableCell })
            assertEquals("Item", page.elements.filterIsInstance<LayoutElement.Text>().first().text)
        }
        assertEquals(rows.map { it.first() }, plan.pages.flatMap { page ->
            page.elements.filterIsInstance<LayoutElement.Text>().map { it.text }.filter { it.startsWith("Item-") }
        })
    }

    @Test fun longNotesFlowAcrossPagesWithoutDroppingWords() {
        val tokens = listOf(TokenBlock.Text("Catatan: "), TokenBlock.Scalar("CATATAN"))
        val notes = List(900) { "word$it" }
        val plan = LayoutPlanner.create(
            TemplateDocument(tokens, setOf("CATATAN"), emptyList()), emptyList(),
            scalarValues = mapOf("CATATAN" to notes.joinToString(" ")),
        )
        assertTrue(plan.pages.size > 1)
        assertEquals(notes, plan.pages.flatMap { page ->
            page.elements.filterIsInstance<LayoutElement.Text>().flatMap { it.text.split(' ') }
        }.drop(1))
    }

    @Test fun enforcesExplicitPhotosPerPageWithoutDroppingOrReorderingPhotos() {
        val photos = (1..5).map { index ->
            LayoutPhoto("P%02d".format(index), "GRID", 1200, if (index % 2 == 0) 900 else 1800)
        }
        val template = TemplateDocument(
            blocks = listOf(TokenBlock.PhotoGrid(3)),
            scalarTokens = emptySet(),
            unknownTokens = emptyList(),
            photosPerPage = 2,
        )

        val plan = LayoutPlanner.create(template, photos)

        assertEquals(listOf(2, 2, 1), plan.pages.map { page ->
            page.elements.count { it is LayoutElement.Photo }
        })
        assertEquals(photos.map { it.id }, plan.pages.flatMap { page ->
            page.elements.filterIsInstance<LayoutElement.Photo>().map { it.photo.id }
        })
        assertTrue(plan.pages.all { page ->
            page.elements.filterIsInstance<LayoutElement.Photo>().all {
                it.bounds.bottom <= page.footer.top
            }
        })
    }

    @Test fun tableRowsFormContinuousGridWithSpaceBeforeFollowingContent() {
        fun cell(text: String) = TemplateCell(listOf(listOf(TokenBlock.Text(text))))
        val template = TemplateDocument(
            blocks = emptyList(),
            scalarTokens = emptySet(),
            unknownTokens = emptyList(),
            bodyBlocks = listOf(
                TemplateBodyBlock.Table(listOf(
                    listOf(cell("Nama"), cell("Nilai")),
                    listOf(cell("Lokasi"), cell("Gudang")),
                    listOf(cell("Petugas"), cell("Budi")),
                )),
                TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("CATATAN"))),
            ),
        )
        val page = LayoutPlanner.create(template, emptyList()).pages.single()
        val rows = page.elements.filterIsInstance<LayoutElement.TableCell>().chunked(2)
        assertEquals(3, rows.size)
        assertEquals(rows[0][0].bounds.bottom, rows[1][0].bounds.top, 0.01f)
        assertEquals(rows[1][0].bounds.bottom, rows[2][0].bounds.top, 0.01f)
        val heading = page.elements.filterIsInstance<LayoutElement.Text>()
            .single { it.text == "CATATAN" }
        assertTrue(heading.bounds.top > rows.last()[0].bounds.bottom)
        assertTrue(page.elements.all { it.bounds.bottom <= page.footer.top })
    }

    @Test fun fullLandscapeGridRowStaysInsideTheContentWidth() {
        val blocks = listOf(
            com.fotolapor.poc.template.CustomTemplateBlock(
                id = "h",
                kind = com.fotolapor.poc.template.CustomTemplateBlockKind.HEADER,
                content = "{{JUDUL}}",
            ),
            com.fotolapor.poc.template.CustomTemplateBlock(
                id = "g",
                kind = com.fotolapor.poc.template.CustomTemplateBlockKind.PHOTO_GRID,
                columns = 3,
            ),
        )
        val document = com.fotolapor.poc.template.CustomTemplateDocumentFactory.create(
            blocks,
            orientation = com.fotolapor.poc.template.CustomTemplatePageOrientation.LANDSCAPE,
        )
        val photos = (1..3).map { LayoutPhoto("P0$it", "ALL", 1200, 900, "Foto $it") }

        val plan = LayoutPlanner.create(document, photos, mapOf("JUDUL" to "Uji"))

        val page = plan.pages.single()
        val placed = page.elements.filterIsInstance<LayoutElement.Photo>()
        assertEquals("A full three-column row must place all three photos", 3, placed.size)
        val contentRight = page.widthPoints - 36f
        assertTrue(
            "Grid cells must not overshoot the right margin, got ${placed.maxOf { it.bounds.right }}",
            placed.maxOf { it.bounds.right } <= contentRight + 0.001f,
        )
    }

    @Test fun keepsPhotoHeadingWithFirstPhotoWhenGridWouldPaginate() {
        val template = TemplateDocument(
            blocks = emptyList(),
            scalarTokens = emptySet(),
            unknownTokens = emptyList(),
            bodyBlocks = buildList {
                repeat(20) { index ->
                    add(TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("SECTION $index"))))
                }
                add(TemplateBodyBlock.Paragraph(listOf(TokenBlock.Text("DOKUMENTASI FOTO"))))
                add(TemplateBodyBlock.Paragraph(listOf(TokenBlock.PhotoList)))
            },
        )
        val photo = LayoutPhoto("P01", "LIST", 1200, 800)

        val plan = LayoutPlanner.create(template, listOf(photo))

        val headingPage = plan.pages.indexOfFirst { page ->
            page.elements.filterIsInstance<LayoutElement.Text>().any {
                it.text == "DOKUMENTASI FOTO"
            }
        }
        val photoPage = plan.pages.indexOfFirst { page ->
            page.elements.filterIsInstance<LayoutElement.Photo>().any { it.photo.id == photo.id }
        }
        assertEquals(headingPage, photoPage)
    }

    @Test fun preservesInlineBodyAndTableImageOrderWithinLayoutBounds() {
        val media = byteArrayOf(7, 8, 9)
        val partName = "word/media/body.png"
        val template = TemplateDocument(
            blocks = listOf(
                TokenBlock.Text("Before "),
                TokenBlock.InlineImage(partName),
                TokenBlock.Text(" after"),
                TokenBlock.Text("Cell "),
                TokenBlock.InlineImage(partName),
                TokenBlock.Text(" tail")
            ),
            scalarTokens = emptySet(),
            unknownTokens = emptyList(),
            imageParts = listOf(partName),
            images = listOf(TemplateImage(partName, media)),
            schemaVersion = 2,
            bodyBlocks = listOf(
                TemplateBodyBlock.Paragraph(listOf(
                    TokenBlock.Text("Before "),
                    TokenBlock.InlineImage(partName),
                    TokenBlock.Text(" after")
                )),
                TemplateBodyBlock.Table(listOf(listOf(
                    TemplateCell(listOf(listOf(
                        TokenBlock.Text("Cell "),
                        TokenBlock.InlineImage(partName),
                        TokenBlock.Text(" tail")
                    )))
                )))
            ),
            headerImageParts = emptyList()
        )

        val plan = LayoutPlanner.create(template, emptyList())
        val page = plan.pages.single()
        val images = page.elements.filterIsInstance<LayoutElement.Image>()
        val before = page.elements.filterIsInstance<LayoutElement.Text>().single { it.text == "Before " }
        val after = page.elements.filterIsInstance<LayoutElement.Text>().single { it.text == " after" }
        val cellText = page.elements.filterIsInstance<LayoutElement.Text>().single { it.text == "Cell " }
        val cellTail = page.elements.filterIsInstance<LayoutElement.Text>().single { it.text == " tail" }

        assertEquals(2, images.size)
        assertEquals(listOf(partName, partName), images.map { it.partName })
        assertTrue(before.bounds.bottom <= images[0].bounds.top)
        assertTrue(images[0].bounds.bottom <= after.bounds.top)
        assertTrue(cellText.bounds.bottom <= images[1].bounds.top)
        assertTrue(images[1].bounds.bottom <= cellTail.bounds.top)
        assertTrue(page.elements.all { it.bounds.bottom <= page.footer.top })
    }

    @Test fun rejectsDuplicateIdentifiersAndUnsupportedGridBounds() {
        val photo = LayoutPhoto("P01", "LIST", 100, 100)
        val duplicate = runCatching {
            LayoutPlanner.create(TemplateDocument(listOf(TokenBlock.PhotoList), emptySet(), emptyList()), listOf(photo, photo))
        }.exceptionOrNull()
        assertTrue(duplicate is LayoutException)

        val invalidGrid = runCatching {
            LayoutPlanner.create(TemplateDocument(listOf(TokenBlock.PhotoGrid(5)), emptySet(), emptyList()), emptyList())
        }.exceptionOrNull()
        assertTrue(invalidGrid is LayoutException)
        val invalidPhotoPageLimit = runCatching {
            LayoutPlanner.create(
                TemplateDocument(
                    blocks = listOf(TokenBlock.PhotoList),
                    scalarTokens = emptySet(),
                    unknownTokens = emptyList(),
                    photosPerPage = 13,
                ),
                listOf(photo),
            )
        }.exceptionOrNull()
        assertTrue(invalidPhotoPageLimit is LayoutException)
    }
    @Test fun wrapsLongTemplateTextWithinPageWidth() {
        val template = TemplateDocument(listOf(TokenBlock.Text("word ".repeat(60))), emptySet(), emptyList())
        val plan = LayoutPlanner.create(template, emptyList())
        val lines = plan.pages.flatMap { it.elements.filterIsInstance<LayoutElement.Text>() }
        assertTrue(lines.size > 1)
        assertTrue(lines.all { it.bounds.left == 36f && it.bounds.right == 559f })
    }
    @Test fun wrapsLongPhotoCaptionsWithoutEnteringFooterBand() {
        val template = TemplateDocument(listOf(TokenBlock.PhotoList), emptySet(), emptyList())
        val photo = LayoutPhoto("P01", "LIST", 1200, 1800, "caption ".repeat(40))
        val plan = LayoutPlanner.create(template, listOf(photo))
        val page = plan.pages.single()
        val captions = page.elements.filterIsInstance<LayoutElement.Text>()
        assertTrue(captions.size > 1)
        assertTrue(captions.all { it.bounds.bottom <= page.footer.top })
    }

    @Test fun expandsTablePhotoPlaceholderAcrossPagesWithoutClipping() {
        val photos = (1..10).map { index ->
            LayoutPhoto("P%02d".format(index), "BEFORE",
                if (index % 2 == 0) 1200 else 800, if (index % 2 == 0) 800 else 1200)
        }
        val template = TemplateDocument(
            blocks = emptyList(),
            scalarTokens = emptySet(),
            unknownTokens = emptyList(),
            bodyBlocks = listOf(TemplateBodyBlock.Table(listOf(listOf(
                TemplateCell(listOf(listOf(TokenBlock.Text("Before")))),
                TemplateCell(listOf(listOf(TokenBlock.PhotoCategory("BEFORE"))))
            ))))
        )

        val plan = LayoutPlanner.create(template, photos)
        val placed = plan.pages.flatMap { page -> page.elements.filterIsInstance<LayoutElement.Photo>() }
        val cells = plan.pages.flatMap { page -> page.elements.filterIsInstance<LayoutElement.TableCell>() }

        assertEquals(photos.map { it.id }, placed.map { it.photo.id })
        assertEquals(20, cells.size)
        assertTrue(plan.pages.size > 1)
        assertTrue(placed.all { photo ->
            cells.any { cell ->
                photo.bounds.left > cell.bounds.left && photo.bounds.top > cell.bounds.top &&
                    photo.bounds.right < cell.bounds.right && photo.bounds.bottom < cell.bounds.bottom
            }
        })
        assertTrue(plan.pages.all { page ->
            page.elements.all { it.bounds.bottom <= page.footer.top } && page.footer.bottom < page.heightPoints
        })
    }
    @Test fun stacksTextAbovePhotoWhenBothShareOneTableCell() {
        val template = TemplateDocument(
            blocks = emptyList(),
            scalarTokens = emptySet(),
            unknownTokens = emptyList(),
            bodyBlocks = listOf(TemplateBodyBlock.Table(listOf(listOf(
                TemplateCell(listOf(listOf(TokenBlock.Text("Before"), TokenBlock.PhotoCategory("BEFORE"))))
            ))))
        )
        val photo = LayoutPhoto("P01", "BEFORE", 1200, 1800)
        val page = LayoutPlanner.create(template, listOf(photo)).pages.single()
        val text = page.elements.filterIsInstance<LayoutElement.Text>().single { it.text == "Before" }
        val placedPhoto = page.elements.filterIsInstance<LayoutElement.Photo>().single()
        assertTrue("table-cell text must not overlap its photo", text.bounds.bottom <= placedPhoto.bounds.top)
        assertTrue(placedPhoto.bounds.bottom <= page.footer.top)
    }

    @Test fun keepsTableCellPhotoFlowTokensAtTheirTemplatePositions() {
        val partName = "word/media/body.png"
        listOf(
            TokenBlock.PhotoCategory("BEFORE") to "BEFORE",
            TokenBlock.PhotoList to "LIST"
        ).forEach { (photoToken, category) ->
            val template = TemplateDocument(
                blocks = emptyList(),
                scalarTokens = emptySet(),
                unknownTokens = emptyList(),
                imageParts = listOf(partName),
                images = listOf(TemplateImage(partName, byteArrayOf(7, 8, 9))),
                schemaVersion = 2,
                bodyBlocks = listOf(TemplateBodyBlock.Table(listOf(listOf(
                    TemplateCell(listOf(listOf(
                        TokenBlock.Text("before"),
                        photoToken,
                        TokenBlock.InlineImage(partName, 36f, 27f),
                        TokenBlock.Text("after")
                    )))
                ))))
            )
            val photo = LayoutPhoto("P01", category, 1200, 1800)
            val page = LayoutPlanner.create(template, listOf(photo)).pages.single()
            val cell = page.elements.filterIsInstance<LayoutElement.TableCell>().single()
            val cellItems = page.elements.filter { element ->
                element !is LayoutElement.TableCell &&
                    element.bounds.left >= cell.bounds.left &&
                    element.bounds.right <= cell.bounds.right &&
                    element.bounds.top >= cell.bounds.top &&
                    element.bounds.bottom <= cell.bounds.bottom
            }
            val actualOrder = cellItems.map { element ->
                when (element) {
                    is LayoutElement.Text -> "text:${element.text}"
                    is LayoutElement.Photo -> "photo:${element.photo.id}"
                    is LayoutElement.Image -> "image:${element.partName}"
                    is LayoutElement.TableCell -> error("Cell marker excluded above")
                    is LayoutElement.Decoration -> "decoration:${element.kind}"
            is LayoutElement.Box -> "box:${element.fillColor}"
                    is LayoutElement.Box -> "box:${element.fillColor}"
                }
            }

            assertEquals(
                "Both photo-flow token forms must stay between preceding text and inline image",
                listOf("text:before", "photo:P01", "image:$partName", "text:after"),
                actualOrder
            )
            assertTrue(cellItems.zipWithNext().all { (first, second) ->
                first.bounds.bottom <= second.bounds.top
            })
        }
    }

    @Test fun preservesOffsetsForMultipleTableCellPhotoGroupsAcrossColumnsAndRepeatedRows() {
        val partName = "word/media/body.png"
        val template = TemplateDocument(
            blocks = emptyList(),
            scalarTokens = emptySet(),
            unknownTokens = emptyList(),
            imageParts = listOf(partName),
            images = listOf(TemplateImage(partName, byteArrayOf(7, 8, 9))),
            schemaVersion = 2,
            bodyBlocks = listOf(TemplateBodyBlock.Table(listOf(listOf(
                TemplateCell(listOf(listOf(
                    TokenBlock.Text("left-before"),
                    TokenBlock.PhotoCategory("BEFORE"),
                    TokenBlock.InlineImage(partName, 36f, 27f),
                    TokenBlock.Text("left-middle"),
                    TokenBlock.PhotoCategory("MISSING"),
                    TokenBlock.PhotoList,
                    TokenBlock.Text("left-after")
                ))),
                TemplateCell(listOf(listOf(
                    TokenBlock.Text("right-before"),
                    TokenBlock.PhotoCategory("AFTER"),
                    TokenBlock.InlineImage(partName, 36f, 27f),
                    TokenBlock.Text("right-after")
                )))
            ))))
        )
        val photos = listOf(
            LayoutPhoto("B1", "BEFORE", 1200, 1800, "caption-B1"),
            LayoutPhoto("B2", "BEFORE", 1200, 1800, "caption-B2"),
            LayoutPhoto("A1", "AFTER", 1200, 1800, "caption-A1"),
            LayoutPhoto("L1", "LIST", 1200, 1800, "caption-L1")
        )
        val page = LayoutPlanner.create(template, photos).pages.single()
        val cells = page.elements.filterIsInstance<LayoutElement.TableCell>()
        assertEquals("three repeated rows, two columns", 6, cells.size)
        assertEquals(listOf("B1", "A1", "B2", "L1"),
            page.elements.filterIsInstance<LayoutElement.Photo>().map { it.photo.id })

        fun label(element: LayoutElement): String = when (element) {
            is LayoutElement.Text -> "text:${element.text}"
            is LayoutElement.Photo -> "photo:${element.photo.id}"
            is LayoutElement.Image -> "image:${element.partName}"
            is LayoutElement.TableCell -> error("Cell marker excluded below")
            is LayoutElement.Decoration -> "decoration:${element.kind}"
            is LayoutElement.Box -> "box:${element.fillColor}"
        }
        fun contentIn(cell: LayoutElement.TableCell): List<LayoutElement> =
            page.elements.filter { element ->
                element !is LayoutElement.TableCell &&
                    element.bounds.left >= cell.bounds.left &&
                    element.bounds.right <= cell.bounds.right &&
                    element.bounds.top >= cell.bounds.top &&
                    element.bounds.bottom <= cell.bounds.bottom
            }

        val leftRows = mutableListOf<List<String>>()
        val rightRows = mutableListOf<List<String>>()
        cells.chunked(2).forEach { rowCells ->
            val left = rowCells[0]
            val right = rowCells[1]
            assertTrue("cell columns must remain in left-to-right order", left.bounds.right <= right.bounds.left)
            val leftContent = contentIn(left)
            val rightContent = contentIn(right)
            leftRows += leftContent.map(::label)
            rightRows += rightContent.map(::label)
            assertTrue(leftContent.zipWithNext().all { (first, second) ->
                first.bounds.bottom <= second.bounds.top
            })
            assertTrue(rightContent.zipWithNext().all { (first, second) ->
                first.bounds.bottom <= second.bounds.top
            })
        }

        assertEquals(listOf(
            listOf("text:left-before", "photo:B1", "text:caption-B1", "image:$partName",
                "text:left-middle", "text:left-after"),
            listOf("text:left-before", "photo:B2", "text:caption-B2", "image:$partName",
                "text:left-middle", "text:left-after"),
            listOf("text:left-before", "image:$partName", "text:left-middle", "photo:L1",
                "text:caption-L1", "text:left-after")
        ), leftRows)
        assertEquals(listOf(
            listOf("text:right-before", "photo:A1", "text:caption-A1", "image:$partName",
                "text:right-after"),
            listOf("text:right-before", "image:$partName", "text:right-after"),
            listOf("text:right-before", "image:$partName", "text:right-after")
        ), rightRows)
    }

    @Test fun layoutIsDeterministicAcrossPhotoCounts() {
        val template = TemplateDocument(
            blocks = listOf(TokenBlock.PhotoCategory("ALL")),
            scalarTokens = emptySet(),
            unknownTokens = emptyList(),
        )
        listOf(0, 1, 4, 5, 17).forEach { count ->
            val photos = (1..count).map { LayoutPhoto("P%02d".format(it), "ALL", 1200, 900) }
            val first = LayoutPlanner.create(template, photos)
            val second = LayoutPlanner.create(template, photos)
            val placed = { plan: LayoutPlan ->
                plan.pages.flatMap { it.elements }.filterIsInstance<LayoutElement.Photo>().map { it.photo.id }
            }
            assertEquals(placed(first), placed(second))
            assertEquals(first.pages.size, second.pages.size)
            assertEquals((1..count).map { "P%02d".format(it) }, placed(first))
            assertEquals(placed(first).toSet().size, placed(first).size)
            assertTrue(first.unplacedPhotoIds.isEmpty())
        }
    }

}
