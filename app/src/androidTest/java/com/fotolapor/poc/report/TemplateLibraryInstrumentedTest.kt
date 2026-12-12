package com.fotolapor.poc.report

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.content.Context
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToLog
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.swipe
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.report.data.ReportFieldValueCodec
import com.fotolapor.poc.layout.LayoutElement
import com.fotolapor.poc.layout.LayoutPhoto
import com.fotolapor.poc.layout.LayoutPlanner
import com.fotolapor.poc.pdf.PdfExportEngine
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportRepository
import com.fotolapor.poc.layout.DocumentPalette
import com.fotolapor.poc.template.CustomTemplateBlock
import com.fotolapor.poc.template.CustomTemplateBlockKind
import com.fotolapor.poc.template.CustomTemplateDocumentFactory
import com.fotolapor.poc.template.TemplateDocumentStore
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class TemplateLibraryInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val token = UUID.randomUUID().toString().replace("-", "")
    private val databaseName = "reports_test_$token.db"
    private val activeKey = "active_report_test_$token"
    private val templateDirectoryName = "templates_test_$token"
    private lateinit var database: ReportDatabase
    private lateinit var repository: ReportRepository
    private lateinit var seededTemplateId: String
    private lateinit var seededTemplateStore: TemplateDocumentStore

    private val composeRule = createAndroidComposeRule<ReportHomeTestActivity>()
    private val isolatedDataRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                ReportHomeTestActivity.testDatabaseName = databaseName
                ReportHomeTestActivity.testActiveKey = activeKey
                ReportHomeTestActivity.testTemplateStoreDirectoryName = templateDirectoryName
                try {
                    seededTemplateStore = TemplateDocumentStore(File(context.filesDir, templateDirectoryName))
                    seededTemplateId = seededTemplateStore.save(
                        name = "QA Preview Kustom",
                        template = CustomTemplateDocumentFactory.create(
                            listOf(
                                CustomTemplateBlock(
                                    id = "preview-heading",
                                    kind = CustomTemplateBlockKind.HEADER,
                                    content = "Preview FotoLapor",
                                ),
                                CustomTemplateBlock(
                                    id = "preview-photo-list",
                                    kind = CustomTemplateBlockKind.PHOTO_LIST,
                                ),
                            ),
                        ),
                        sourceKind = "IN_APP",
                    ).id
                    base.evaluate()
                } finally {
                    runBlocking { PreferenceActiveReportStore(context, activeKey).set(null) }
                    context.deleteDatabase(databaseName)
                    File(context.filesDir, templateDirectoryName).deleteRecursively()
                    ReportHomeTestActivity.testDatabaseName = null
                    ReportHomeTestActivity.testActiveKey = null
                    ReportHomeTestActivity.testTemplateStoreDirectoryName = null
                }
            }
        }
    }

    @get:Rule val rule: TestRule = RuleChain.outerRule(isolatedDataRule).around(composeRule)

    @Before fun setUp() {
        database = ReportDatabase.open(context, databaseName)
        repository = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, activeKey))
    }

    @After fun tearDown() {
        database.close()
    }


    @Test fun reopenedRevisionDraftIsNotDiscardedByBack() {
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("bottom-nav-templates").performClick()
        composeRule.onNodeWithTag("template-library-list").performScrollToNode(hasTestTag("manage-custom-templates"))
        composeRule.onNodeWithTag("manage-custom-templates").performClick()
        composeRule.onNodeWithTag("edit-custom-template-$seededTemplateId").performScrollTo().performClick()
        composeRule.onNodeWithTag("custom-template-name").performScrollTo().performTextReplacement("Revisi belum terbit")
        composeRule.onNodeWithTag("template-editor-back").performClick()
        composeRule.onNodeWithTag("template-editor-save-draft").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("resume-template-draft").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("resume-template-draft").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-editor-back").performClick()
        composeRule.onNodeWithTag("template-editor-save-draft").assertIsDisplayed()
        assertEquals("QA Preview Kustom", seededTemplateStore.list().single().name)
    }

    @Test fun pendingLogoDoesNotHideTheDocument() {
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("bottom-nav-templates").performClick()
        composeRule.onNodeWithTag("create-custom-template").performClick()
        composeRule.onNodeWithTag("start-template-blank").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-editor-open-empty-canvas").performScrollTo().performClick()
        composeRule.onNodeWithTag("canvas-surface").assertIsDisplayed()
        assertTrue(composeRule.onAllNodes(androidx.compose.ui.test.hasText("JUDUL LAPORAN")).fetchSemanticsNodes().isEmpty())
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        composeRule.onNodeWithTag("template-editor-open-controls").performClick()
        composeRule.onNodeWithTag("block-tile-logo").performScrollTo().performClick()
        val pageTag = "custom-template-preview-page-0"
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag(pageTag).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag(pageTag).assertIsDisplayed()
        assertEquals(1, seededTemplateStore.list().size)
    }

    @Test fun addingTwoNotesCreatesTwoIndependentLongReportFields() {
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("bottom-nav-templates").performClick()
        composeRule.onNodeWithTag("create-custom-template").performClick()
        composeRule.onNodeWithTag("start-template-blank").performScrollTo().performClick()
        composeRule.onNodeWithTag("custom-template-name").performScrollTo().performTextReplacement("Catatan terpisah")
        repeat(2) {
            composeRule.onNodeWithTag("template-editor-open-controls").performClick()
            composeRule.onNodeWithTag("block-tile-catatan").performScrollTo().performClick()
        }
        composeRule.onNodeWithTag("template-editor-review").performClick()
        composeRule.onNodeWithTag("template-editor-save").performClick()
        awaitVisible("Template kustom")
        val saved = seededTemplateStore.list().single { it.name == "Catatan terpisah" }
        val document = seededTemplateStore.load(saved.id)
        val fields = document.formFields
        assertEquals(2, fields.map { it.fieldId }.distinct().size)
        assertTrue(fields.all { it.type == com.fotolapor.poc.docx.ReportFieldType.LONG_TEXT })
        assertTrue("CATATAN" !in document.scalarTokens)
    }

    @Test fun undoAndRedoKeepDuplicatedTableFieldsIndependent() {
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("bottom-nav-templates").performClick()
        composeRule.onNodeWithTag("create-custom-template").performClick()
        composeRule.onNodeWithTag("start-template-blank").performScrollTo().performClick()
        composeRule.onNodeWithTag("custom-template-name").performScrollTo().performTextReplacement("Tabel ganda")
        composeRule.onNodeWithTag("template-editor-open-controls").performClick()
        composeRule.onNodeWithTag("block-tile-tabel").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-editor-open-controls").performClick()
        composeRule.onNodeWithText("Duplikasi blok").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-editor-close-controls").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-editor-undo").performClick()
        composeRule.onNodeWithTag("template-editor-open-controls").performClick()
        assertEquals(1, composeRule.onAllNodes(androidx.compose.ui.test.hasText("Duplikasi blok")).fetchSemanticsNodes().size)
        composeRule.onNodeWithTag("template-editor-close-controls").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-editor-redo").performClick()
        composeRule.onNodeWithTag("template-editor-review").performClick()
        composeRule.onNodeWithTag("template-editor-save").performClick()
        awaitVisible("Template kustom")
        val saved = seededTemplateStore.list().single { it.name == "Tabel ganda" }
        val fields = seededTemplateStore.load(saved.id).formFields
        assertEquals(2, fields.map { it.fieldId }.distinct().size)
        assertEquals(fields.first().options, fields.last().options)
    }

    @Test fun progressDesignSavesAndExportsRealRowsAndCaptionsAcrossPages() {
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("bottom-nav-templates").performClick()
        composeRule.onNodeWithTag("create-custom-template").performClick()
        composeRule.onNodeWithTag("start-template-ready").performScrollTo().performClick()
        composeRule.onNodeWithTag("studio-preset-progress").performScrollTo().performClick()
        // The preview action only exists after the sample pages finish rendering.
        studioAction("studio-preset-preview-fullscreen", scroll = true).performClick()
        composeRule.onNodeWithTag("studio-preset-large-preview-page-0").assertIsDisplayed()
        saveScreenshot("builder-progress-page-1.png", wholeDisplay = true)
        composeRule.onNodeWithText("Halaman ›").performClick()
        composeRule.onNodeWithTag("studio-preset-large-preview-page-1").assertIsDisplayed()
        saveScreenshot("builder-progress-page-2.png", wholeDisplay = true)
        composeRule.onNodeWithTag("studio-preset-preview-close-fullscreen").performClick()
        composeRule.onNodeWithTag("studio-preset-use").performScrollTo().performClick()
        studioAction("template-editor-open-controls").performClick()
        composeRule.onNodeWithTag("template-outline-studio-progress-logo").performScrollTo().performClick()
        assertTrue(composeRule.onAllNodesWithTag("template-block-content-studio-progress-title").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithContentDescription("Hapus blok Logo").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-outline-studio-progress-title").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-block-content-studio-progress-title")
            .performScrollTo().performTextReplacement("Progres Gudang Selatan")
        composeRule.onNodeWithTag("template-editor-show-order").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-outline-studio-progress-footer").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-block-content-studio-progress-footer")
            .performScrollTo().performTextReplacement("PT Progres Nusantara\nBandung")
        composeRule.onNodeWithTag("template-footer-page-numbers").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-editor-close-controls").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-editor-review").performClick()
        composeRule.onNodeWithTag("template-editor-save").performClick()
        awaitVisible("Template kustom")
        val saved = seededTemplateStore.list().single { it.name == "Progres Proyek · Kustom" }
        val document = seededTemplateStore.load(saved.id)
        val table = document.formFields.single { it.fieldId == "studio-progress-table" }
        val rows = List(24) { index -> listOf("Pemasangan ${index + 1}", "12", "m²", "80", "Berjalan") }
        val plan = LayoutPlanner.create(
            template = document,
            photos = List(3) { index -> LayoutPhoto("photo-$index", "ALL", 80, 60, "Bukti lapangan ${index + 1}") },
            reportFieldValues = mapOf(
                table.fieldId to ReportFieldValueCodec.encodeRepeatableRowsDraft(table, rows),
                "studio-progress-project" to "Gudang Selatan",
                "studio-progress-obstacle" to "Menunggu pasokan material",
            ),
        )
        val actual = plan.pages.flatMap { page -> page.elements.filterIsInstance<LayoutElement.Text>().map { it.text } }
        assertTrue(actual.any { it.contains("Gudang Selatan") })
        assertTrue(actual.any { it.contains("Bukti lapangan 3") })
        assertTrue(actual.any { it.contains("Pemasangan 24") })
        assertTrue(actual.any { it.contains("Menunggu pasokan material") })
        assertTrue(actual.none { it.contains("Data contoh", ignoreCase = true) })
        val title = plan.pages.first().elements.filterIsInstance<LayoutElement.Text>()
            .filter { it.style == com.fotolapor.poc.layout.LayoutTextStyle.TITLE }
            .joinToString(" ") { it.text }
        assertEquals("Progres Gudang Selatan", title)
        val tableStart = plan.pages.first { page ->
            page.elements.any { it is LayoutElement.Text && it.text == "Tabel progres" }
        }
        assertTrue(tableStart.elements.any { it is LayoutElement.TableCell && it.isHeader })
        val rowPages = plan.pages.filter { page ->
            page.elements.any { it is LayoutElement.Text && it.text.startsWith("Pemasangan ") }
        }
        assertTrue(rowPages.size > 1)
        assertTrue(rowPages.all { page ->
            page.elements.filterIsInstance<LayoutElement.TableCell>().count { it.isHeader } == 5
        })
        assertTrue(plan.pages.all { page ->
            val details = page.elements.filterIsInstance<LayoutElement.Text>().filter {
                it.text == "PT Progres Nusantara" || it.text == "Bandung"
            }
            !page.showPageNumbers && details.size == 2 && details.last().bounds.bottom <= page.footer.top
        })
        assertTrue(plan.pages.size > 1)
        val pdf = File.createTempFile("progress-studio-", ".pdf", context.cacheDir)
        try {
            PdfExportEngine.export(context, plan, pdf) {
                Bitmap.createBitmap(80, 60, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.DKGRAY) }
            }
            ParcelFileDescriptor.open(pdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    assertEquals(plan.pages.size, renderer.pageCount)
                    renderer.openPage(renderer.pageCount - 1).use { page ->
                        assertTrue(page.width > 0)
                    }
                }
            }
        } finally {
            pdf.delete()
        }
    }

    @Test fun changesPhotoGridRatioAndSavesItInTheReusableTemplate() {
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("bottom-nav-templates").performClick()
        composeRule.onNodeWithTag("create-custom-template").performClick()
        composeRule.onNodeWithTag("start-template-blank").performScrollTo().performClick()
        composeRule.onNodeWithTag("custom-template-name").performScrollTo().performTextReplacement("Grid dokumentasi")
        composeRule.onNodeWithTag("template-editor-open-controls").performClick()
        composeRule.onNodeWithTag("block-tile-photo-grid").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-editor-add-grid").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-editor-open-controls").performClick()
        composeRule.onNodeWithText("1:1").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-editor-close-controls").performScrollTo().performClick()
        saveScreenshot("builder-square-photo-grid.png")
        composeRule.onNodeWithTag("template-editor-review").performClick()
        composeRule.onNodeWithTag("template-editor-save").performClick()
        awaitVisible("Template kustom")
        val saved = seededTemplateStore.list().single { it.name == "Grid dokumentasi" }
        val grid = seededTemplateStore.load(saved.id).blocks.filterIsInstance<com.fotolapor.poc.docx.TokenBlock.PhotoGrid>()
            .single()
        assertEquals(com.fotolapor.poc.docx.PhotoGridAspectRatio.SQUARE, grid.style?.aspectRatio)
    }

    @Test fun savedTemplateCanBeRenamedAndCopiedWithoutChangingItsLayout() {
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("bottom-nav-templates").performClick()
        composeRule.onNodeWithTag("template-library-list").performScrollToNode(hasTestTag("manage-custom-templates"))
        composeRule.onNodeWithTag("manage-custom-templates").performClick()
        composeRule.onNodeWithTag("rename-custom-template-$seededTemplateId").performScrollTo().performClick()
        composeRule.onNodeWithTag("rename-custom-template-name").performTextReplacement("Inspeksi QA")
        composeRule.onNodeWithTag("confirm-rename-custom-template").performClick()
        awaitVisible("Inspeksi QA")
        composeRule.onNodeWithTag("duplicate-custom-template-$seededTemplateId").performScrollTo().performClick()
        awaitVisible("Inspeksi QA (Salinan)")
        composeRule.onNodeWithTag("template-editor-review").performClick()
        composeRule.onNodeWithTag("template-editor-save").performClick()
        awaitVisible("Template kustom")
        val copy = seededTemplateStore.list().single { it.name == "Inspeksi QA (Salinan)" }
        val original = seededTemplateStore.list().single { it.name == "Inspeksi QA" }
        assertTrue(copy.id != original.id)
        assertEquals(seededTemplateStore.load(original.id).bodyBlocks, seededTemplateStore.load(copy.id).bodyBlocks)
    }

    @Test fun tappingTitleOnThePageEditsTheSameLiveDocument() {
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("bottom-nav-templates").performClick()
        composeRule.onNodeWithTag("create-custom-template").performClick()
        composeRule.onNodeWithTag("start-template-blank").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-editor-open-controls").performClick()
        composeRule.onNodeWithTag("block-tile-judul").performScrollTo().performClick()
        val pageTag = "custom-template-preview-page-0"
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag(pageTag).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("template-editor-full-preview").performClick()
        val largePage = "custom-template-large-preview-page-0"
        composeRule.onNodeWithTag(largePage).assertIsDisplayed()
        composeRule.onNodeWithText("Halaman ›").assertIsDisplayed()
        saveScreenshot("builder-expanded-preview.png", wholeDisplay = true)
        composeRule.onNodeWithTag(largePage).performTouchInput {
            click(Offset(width * .20f, width * .073f))
        }
        // A successful page hit closes fullscreen and opens the selected block, not the
        // generic block library. Don't depend on the previous "Properti elemen" heading.
        studioAction("template-editor-show-order", scroll = true)
        composeRule.onNodeWithTag(largePage).assertDoesNotExist()
        val titleField = androidx.compose.ui.test.SemanticsMatcher("editable title") {
            it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("template-block-content-") == true
        }
        composeRule.onNode(titleField, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
            .performTextReplacement("Inspeksi Area Selatan")
        studioAction("template-editor-close-controls", scroll = true).performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag(pageTag).fetchSemanticsNodes().any { node ->
                node.config.getOrNull(SemanticsProperties.ContentDescription)
                    ?.any { it.replace(" · ", " ").contains("Inspeksi Area Selatan") } == true
            }
        }
        assertEquals(1, seededTemplateStore.list().size)
    }

    @Test fun savesAnEditableRepeatableTableAfterDraftExitAndResume() {
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("bottom-nav-templates").performClick()
        composeRule.onNodeWithTag("create-custom-template").performClick()
        composeRule.onNodeWithTag("start-template-blank").performScrollTo().performClick()
        composeRule.onNodeWithTag("custom-template-name").performScrollTo().performTextReplacement("Tabel progres")
        composeRule.onNodeWithTag("template-editor-open-controls").performClick()
        composeRule.onNodeWithTag("block-tile-tabel").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-editor-open-controls").performClick()
        composeRule.onNodeWithTag("table-column-width-0-2").performScrollTo().performClick()
        composeRule.onNodeWithTag("table-column-align-0-RIGHT").performScrollTo().performClick()
        composeRule.onNodeWithText("Warna header: Tema").performScrollTo().performClick()
        composeRule.onNodeWithText("Biru").performClick()
        composeRule.onNodeWithText("Edit baris contoh").performScrollTo().performClick()
        composeRule.onNodeWithTag("table-sample-0-0").performScrollTo().performTextReplacement("Tahap persiapan")
        composeRule.onNodeWithTag("template-editor-close-controls").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-editor-back").performClick()
        composeRule.onNodeWithTag("template-editor-save-draft").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithTag("resume-template-draft").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("resume-template-draft").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-editor-review").performClick()
        composeRule.onNodeWithTag("template-editor-save").performClick()
        awaitVisible("Template kustom")
        val table = seededTemplateStore.list().single { it.name == "Tabel progres" }
        val field = seededTemplateStore.load(table.id).formFields.single()
        assertEquals(com.fotolapor.poc.docx.ReportFieldType.REPEATABLE_ROW, field.type)
        assertEquals(listOf("Kolom 1", "Kolom 2"), field.options.map { it.label })
        assertEquals(mapOf("col-1" to 2), field.table?.columnWeights)
        assertEquals(0xFFE1EDFA.toInt(), field.table?.headerFillColor)
        assertEquals(com.fotolapor.poc.docx.TableColumnAlignment.RIGHT, field.table?.columnAlignments?.get("col-1"))
        assertEquals("Tahap persiapan", field.table?.sampleRows?.single()?.get("col-1"))
    }

    @Test fun studioShowsRealBuiltInDesignsWithoutCreatingAReport() {
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("bottom-nav-templates").performClick()
        composeRule.onNodeWithTag("create-custom-template").performClick()
        composeRule.onNodeWithTag("start-template-ready").performScrollTo().performClick()
        BuiltInTemplates.all.forEach { template ->
            composeRule.onNodeWithTag("studio-builtin-${template.id}").performScrollTo().assertIsDisplayed()
        }
        composeRule.onNodeWithTag("studio-builtin-builtin.progress").performScrollTo().performClick()
        awaitVisible("Preview Template")
        awaitVisible(BuiltInTemplates.all.single { it.id == "builtin.progress" }.name)
        assertTrue(runBlocking { repository.allReports().isEmpty() })
    }

    @Test fun studioSavesPresetRulesButDoesNotSaveAnEmptyDraftOrCreateAReport() {
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("dashboard-create-report"))
        composeRule.onNodeWithTag("dashboard-create-report").performClick()
        composeRule.onNodeWithTag("create-custom-template").performClick()
        composeRule.onNodeWithTag("start-template-ready").performScrollTo().performClick()
        composeRule.onNodeWithTag("studio-preset-comparison").performScrollTo().performClick()
        composeRule.onNodeWithTag("studio-preset-use").performScrollTo().performClick()
        composeRule.onNodeWithTag("studio-repeat-pairs").performScrollTo().performClick()
        composeRule.onNodeWithTag("studio-require-both").performScrollTo().performClick()
        composeRule.onNodeWithTag("studio-apply-preset").performScrollTo().performClick()
        // The redesigned footer says "Simpan"; review still precedes persistence.
        studioAction("template-editor-review")
        studioAction("template-editor-palette-action").performClick()
        composeRule.onNodeWithTag("template-document-palette-ocean").performClick()
        assertTrue(runBlocking { repository.allReports().isEmpty() })
        assertEquals(1, seededTemplateStore.list().size)
        composeRule.onNodeWithTag("template-editor-review").performClick()
        composeRule.onNodeWithTag("template-editor-save").performClick()
        try {
            awaitVisible("Template kustom")
        } catch (failure: Throwable) {
            composeRule.onRoot().printToLog("StudioSaveFailure")
            saveScreenshot("studio-preset-save-failure.png")
            throw failure
        }
        assertEquals(2, seededTemplateStore.list().size)
        val comparison = seededTemplateStore.list().single { it.name == "Sebelum–Sesudah" }
        val document = seededTemplateStore.load(comparison.id)
        assertEquals(DocumentPalette.OCEAN, document.documentPalette)
        val definition = CustomTemplateDocumentFactory.editDefinition(document)
        val pair = definition.blocks.single { it.kind == CustomTemplateBlockKind.PHOTO_PAIR }
        assertTrue(pair.pairStudioRules && pair.pairRepeat && pair.pairRequired)

        awaitVisible("Template kustom")
        composeRule.onNodeWithTag("create-custom-template").performScrollTo().performClick()
        composeRule.onNodeWithTag("start-template-blank").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-editor-empty-preview").assertIsDisplayed()
        composeRule.onNodeWithTag("template-editor-review").performClick()
        assertTrue(composeRule.onAllNodesWithTag("template-editor-save").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("template-editor-review-cancel").performClick()
        composeRule.onNodeWithTag("template-editor-add-first-field").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-editor-confirm-first-field").performClick()
        awaitVisible("Label kolom tidak boleh kosong.")
        composeRule.onNodeWithTag("template-editor-close-controls").performClick()
        composeRule.onNodeWithTag("template-editor-empty-preview").assertIsDisplayed()
        assertEquals(2, seededTemplateStore.list().size)
    }

    @Test fun directTemplateChoiceOpensPreviewWithoutCreatingReport() {
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("dashboard-create-report"))
        composeRule.onNodeWithTag("dashboard-create-report").performClick()
        awaitVisible("Gunakan template siap pakai untuk laporan lapangan")
        composeRule.onNodeWithTag("select-builtin-template-builtin.sales")
            .performScrollTo().performClick()
        awaitVisible("Preview Template")
        awaitVisible("Kunjungan Sales")
        assertTrue(runBlocking { repository.allReports().isEmpty() })
        composeRule.onNodeWithTag("saved-template-preview-back").performClick()
        awaitVisible("Gunakan template siap pakai untuk laporan lapangan")
        composeRule.onNodeWithTag("template-library-list").performScrollToNode(
            hasTestTag("select-custom-template-$seededTemplateId"),
        )
        composeRule.onNodeWithTag("select-custom-template-$seededTemplateId").performClick()
        awaitVisible("Preview Template")
        awaitVisible("QA Preview Kustom")
        assertTrue(runBlocking { repository.allReports().isEmpty() })
    }
    @Test fun galleryShowsWholePaperAndPagesThroughSampleWithoutCreatingReport() {
        composeRule.onNodeWithTag("bottom-nav-templates").assertIsDisplayed().performClick()
        val tile = "select-builtin-template-builtin.ac"
        val thumbnail = "template-document-thumbnail-builtin.ac"
        composeRule.onNodeWithTag("template-library-list").performScrollToNode(hasTestTag(tile))
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag(thumbnail, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        val bounds = composeRule.onNodeWithTag(thumbnail, useUnmergedTree = true)
            .performScrollTo().assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("The gallery should show the whole A4 page, not a clipped header",
            bounds.height > 0f && kotlin.math.abs(bounds.width / bounds.height - 210f / 297f) < 0.02f)
        composeRule.onNodeWithTag(tile).performClick()
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("saved-template-preview-page-0").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("saved-template-preview-page-0").assertIsDisplayed()
        composeRule.onNodeWithTag("saved-template-preview-next").performScrollTo().assertIsEnabled().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("saved-template-preview-page-1").assertIsDisplayed()
        composeRule.onNodeWithTag("saved-template-preview-enlarge").performClick()
        composeRule.onNodeWithTag("saved-template-preview-zoom-page")
            .assertIsDisplayed().assertContentDescriptionEquals("Halaman 2, footer Generated with FotoLapor")
        composeRule.onNodeWithTag("saved-template-preview-close-zoom").performClick()
        composeRule.onNodeWithTag("saved-template-preview-page-1").assertIsDisplayed()
        composeRule.onNodeWithTag("saved-template-preview-prev").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("saved-template-preview-page-0").assertIsDisplayed()
        composeRule.onNodeWithTag("saved-template-preview-use").assertIsEnabled()
        composeRule.onNodeWithTag("saved-template-preview-duplicate").assertIsEnabled()
        assertTrue(runBlocking { repository.allReports().isEmpty() })
    }

    @Test fun builtInTemplateGalleryShowsTwoDocumentCardsOnFirstRow() {
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("dashboard-create-report"))
        composeRule.onNodeWithTag("dashboard-create-report")
            .assertIsDisplayed().performClick()
        composeRule.waitUntil(15_000L) {
            composeRule.onAllNodesWithTag("template-library-list").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onRoot().printToLog("ui-reference-template-gallery")
        composeRule.onNodeWithTag("template-library-list").assertIsDisplayed()
        composeRule.onNodeWithTag("bottom-nav-home").assertIsDisplayed()
        composeRule.onNodeWithTag("bottom-nav-projects").assertIsDisplayed()
        composeRule.onNodeWithTag("bottom-nav-templates").assertIsDisplayed()
        composeRule.onNodeWithTag("bottom-nav-settings").assertIsDisplayed()
        saveScreenshot("ui-reference-template-gallery.png")
        composeRule.onNodeWithText("Kunjungan Sales").assertIsDisplayed()

        composeRule.onNodeWithTag("built-in-gallery-row-builtin.sales").assertIsDisplayed()
        val sales = composeRule.onNodeWithTag("select-builtin-template-builtin.sales")
            .fetchSemanticsNode().boundsInRoot
        val technician = composeRule.onNodeWithTag("select-builtin-template-builtin.ac")
            .fetchSemanticsNode().boundsInRoot
        val navigationTop = composeRule.onNodeWithTag("bottom-nav-templates")
            .fetchSemanticsNode().boundsInRoot.top
        val titleBottom = composeRule.onNodeWithText("Kunjungan Sales")
            .fetchSemanticsNode().boundsInRoot.bottom
        assertTrue(
            "First-row template name must be readable above bottom navigation",
            titleBottom <= navigationTop,
        )
        assertTrue(
            "First-row template cards should finish above the fixed bottom navigation",
            sales.bottom <= navigationTop,
        )
        val density = composeRule.activity.resources.displayMetrics.density

        assertTrue(
            "Template cards should follow the two-column reference; first row centers were ${sales.center.x} and ${technician.center.x}",
            technician.center.x > sales.center.x,
        )
        assertTrue(
            "Cards should share a row, with a small vertical offset only",
            kotlin.math.abs(sales.top - technician.top) <= 12f * density,
        )
        assertTrue(
            "Document preview should fit fully in a compact gallery card",
            sales.height <= 280f * density,
        )
        composeRule.onNodeWithTag("bottom-nav-projects").performClick()
        composeRule.onNodeWithTag("project-list-title").assertIsDisplayed()
        composeRule.onNodeWithTag("bottom-nav-templates").performClick()
        composeRule.onNodeWithTag("template-library-list").assertIsDisplayed()
    }


    @Test fun categoriesFilterBuiltInsAndSavedTemplatesPreviewAndReuseWithoutCreatingReports() {
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("dashboard-create-report"))
        composeRule.onNodeWithTag("dashboard-create-report").performClick()
        awaitVisible("Gunakan template siap pakai untuk laporan lapangan")
        awaitVisible("Kustom disimpan: 1/3")

        val categoryCases = listOf(
            "sales" to "builtin.sales",
            "technician" to "builtin.ac",
            "project" to "builtin.progress",
            "inspection" to "builtin.inspection",
        )
        categoryCases.forEach { (categoryId, templateId) ->
            composeRule.onNodeWithTag("template-library-list").performScrollToIndex(0)
            composeRule.waitForIdle()
            composeRule.waitUntil(10_000L) {
                composeRule.onAllNodesWithTag("template-category-$categoryId")
                    .fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("template-category-$categoryId").performClick()
            composeRule.onNodeWithTag("select-builtin-template-$templateId")
                .performScrollTo().assertIsDisplayed()
            val unrelatedTemplateId = if (templateId == "builtin.sales") "builtin.ac" else "builtin.sales"
            assertTrue(
                "Category $categoryId must filter out built-in $unrelatedTemplateId",
                composeRule.onAllNodesWithTag("select-builtin-template-$unrelatedTemplateId")
                    .fetchSemanticsNodes().isEmpty(),
            )
            composeRule.onNodeWithTag("template-library-list").performScrollToNode(
                hasTestTag("select-custom-template-$seededTemplateId"),
            )
            composeRule.onNodeWithTag("select-custom-template-$seededTemplateId").assertIsDisplayed()
        }

        composeRule.onNodeWithTag("template-library-list").performScrollToIndex(0)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("template-category-technician").performClick()
        composeRule.onNodeWithTag("select-builtin-template-builtin.ac").performScrollTo().performClick()
        awaitVisible("Preview Template")
        awaitVisible("Teknisi AC")
        awaitVisible("20 foto portrait/landscape", substring = true)
        awaitVisible("Foto contoh ditempatkan: 20")
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("saved-template-preview-page-0").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("saved-template-preview-page-0").assertIsDisplayed()
        composeRule.onNodeWithTag("saved-template-preview-page-0")
            .assertContentDescriptionEquals("Halaman 1, footer Generated with FotoLapor")
        assertTrue(runBlocking { repository.allReports().isEmpty() })
        saveScreenshot("story25-builtin-template-preview.png")
        composeRule.onNodeWithTag("saved-template-preview-use").assertIsDisplayed()
        saveScreenshot("story25-builtin-template-preview-footer.png")

        composeRule.onNodeWithTag("saved-template-preview-back").performClick()
        awaitVisible("Gunakan template siap pakai untuk laporan lapangan")
        composeRule.onNodeWithTag("select-builtin-template-builtin.ac").performScrollTo().performClick()
        awaitVisible("Preview Template")
        composeRule.onNodeWithTag("saved-template-preview-use").performClick()
        awaitVisible("Teknisi AC")
        awaitVisible("TEMPLATE PILIHAN")
        assertEquals(0, runBlocking { repository.allReports().size })
        composeRule.onNodeWithText("Judul").performScrollTo().assertIsDisplayed()
        assertEquals(0, runBlocking { repository.allReports().size })
        composeRule.onNodeWithText("Ganti template").performScrollTo().performClick()
        awaitVisible("Gunakan template siap pakai untuk laporan lapangan")
        composeRule.onNodeWithTag("template-category-mine").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-library-list").performScrollToNode(
            hasTestTag("select-custom-template-$seededTemplateId"),
        )
        composeRule.onNodeWithTag("select-custom-template-$seededTemplateId").performClick()
        awaitVisible("Preview Template")
        awaitVisible("QA Preview Kustom")
        val selectedTemplate = seededTemplateStore.list().single()
        awaitVisible("Schema ${selectedTemplate.schemaVersion} · revisi ${selectedTemplate.contentRevision}")
        awaitVisible("20 foto portrait/landscape", substring = true)
        awaitVisible("Foto contoh ditempatkan: 20")
        composeRule.waitUntil(30_000L) {
            composeRule.onAllNodesWithTag("saved-template-preview-page-0").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("saved-template-preview-page-0").assertIsDisplayed()
        composeRule.onNodeWithTag("saved-template-preview-page-0")
            .assertContentDescriptionEquals("Halaman 1, footer Generated with FotoLapor")
        assertTrue(runBlocking { repository.allReports().isEmpty() })
        saveScreenshot("story25-custom-template-preview.png")
        composeRule.onNodeWithTag("saved-template-preview-use").assertIsDisplayed()
        saveScreenshot("story25-custom-template-preview-footer.png")

        composeRule.onNodeWithTag("saved-template-preview-use").performClick()
        awaitVisible("TEMPLATE PILIHAN")
        assertEquals(0, runBlocking { repository.allReports().size })
    }

    @Test fun blockDragCommitsOneUndoableOrderChangeAndKeepsAccessibleMoves() {
        val template = seededTemplateStore.save("QA Drag Blok", CustomTemplateDocumentFactory.create(listOf(
            CustomTemplateBlock("first", CustomTemplateBlockKind.TEXT, content = "Paragraf pertama"),
            CustomTemplateBlock("second", CustomTemplateBlockKind.TEXT, content = "Paragraf kedua"),
        )))
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("bottom-nav-templates").performClick()
        composeRule.onNodeWithTag("template-library-list").performScrollToNode(hasTestTag("manage-custom-templates"))
        composeRule.onNodeWithTag("manage-custom-templates").performClick()
        composeRule.onNodeWithTag("edit-custom-template-${template.id}").performScrollTo().performClick()
        studioAction("template-editor-open-controls").performClick()
        val first = composeRule.onNodeWithTag("template-outline-drag-edit-body-0", useUnmergedTree = true)
        val second = composeRule.onNodeWithTag("template-outline-drag-edit-body-1", useUnmergedTree = true)
        second.performScrollTo().assertIsDisplayed()
        first.assertIsDisplayed()
        val travel = second.fetchSemanticsNode().boundsInRoot.center.y - first.fetchSemanticsNode().boundsInRoot.center.y
        assertTrue(travel > 0f)
        first.performTouchInput { swipe(center, center + Offset(0f, travel + 2f), 350L) }
        composeRule.onNodeWithText("1. Paragraf kedua").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("template-editor-close-controls").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-editor-undo").performClick()
        studioAction("template-editor-open-controls").performClick()
        composeRule.onNodeWithText("1. Paragraf pertama").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("template-outline-edit-body-0").performScrollTo().performClick()
        composeRule.onNodeWithContentDescription("Pindahkan Teks ke bawah").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-editor-show-order").performScrollTo().performClick()
        composeRule.onNodeWithText("1. Paragraf kedua").performScrollTo().assertIsDisplayed()
    }

    @Test fun managesManualPagesWithoutTreatingSampleOverflowAsAnEditablePage() {
        awaitVisible("Belum ada laporan")
        composeRule.onNodeWithTag("bottom-nav-templates").performClick()
        composeRule.onNodeWithTag("template-library-list").performScrollToNode(hasTestTag("manage-custom-templates"))
        composeRule.onNodeWithTag("manage-custom-templates").performClick()
        composeRule.onNodeWithTag("edit-custom-template-$seededTemplateId").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-preview-sample-photos-12").performScrollTo().performClick()
        composeRule.waitUntil(15_000L) {
            composeRule.onAllNodesWithTag("custom-template-preview-next").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("custom-template-preview-next").performScrollTo().performClick()
        awaitVisible("Lanjutan otomatis", substring = true)
        composeRule.onNodeWithTag("template-editor-manage-pages").performScrollTo().performClick()
        awaitVisible("Belum ada halaman manual.")
        composeRule.onNodeWithTag("template-editor-add-manual-page").performClick()
        composeRule.onNodeWithTag("canvas-add").performClick()
        composeRule.onNodeWithTag("canvas-add-text").performClick()
        composeRule.onNodeWithTag("canvas-apply").performClick()
        awaitVisible("Kanvas manual", substring = true)
        composeRule.onNodeWithTag("template-editor-manage-pages").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-editor-delete-manual-page-0").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-editor-confirm-delete-manual-page").performClick()
        awaitVisible("Belum ada halaman manual.")
        composeRule.onNodeWithTag("template-editor-close-pages").performClick()
        composeRule.onNodeWithTag("template-editor-undo").performClick()
        composeRule.onNodeWithTag("template-editor-manage-pages").performScrollTo().performClick()
        composeRule.onNodeWithTag("template-editor-open-manual-page-0").performScrollTo().performClick()
        composeRule.onNodeWithTag("canvas-surface").assertIsDisplayed()
    }

    /** Wait for the actual tagged control, including nested Material actions. The click
     * stays outside the wait so an asynchronous editor transition cannot double-apply it. */
    private fun studioAction(tag: String, scroll: Boolean = false): SemanticsNodeInteraction {
        val action = composeRule.onNodeWithTag(tag, useUnmergedTree = true)
        composeRule.waitUntil(15_000L) {
            composeRule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().size == 1
        }
        if (scroll) action.performScrollTo()
        return action.assertIsDisplayed().assertIsEnabled()
    }

    private fun awaitVisible(text: String, substring: Boolean = false) {
        composeRule.waitUntil(15_000L) {
            if (runCatching {
                    composeRule.onNodeWithText(text, substring = substring).assertIsDisplayed()
                }.isSuccess
            ) {
                true
            } else {
                runCatching {
                    composeRule.onNodeWithText(text, substring = substring)
                        .performScrollTo().assertIsDisplayed()
                }.isSuccess
            }
        }
    }

    private fun saveScreenshot(name: String, wholeDisplay: Boolean = false) {
        val outputRoot = InstrumentationRegistry.getArguments()
            .getString("additionalTestOutputDir")
            ?.let(::File)
            ?: requireNotNull(context.getExternalFilesDir("story-2-5"))
        val screenshotDirectory = File(outputRoot, "story-2-5/screenshots")
        assertTrue(screenshotDirectory.isDirectory || screenshotDirectory.mkdirs())
        val bitmap = if (wholeDisplay) {
            requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        } else composeRule.onRoot().captureToImage().asAndroidBitmap()
        val output = File(screenshotDirectory, name)
        try {
            FileOutputStream(output).use { assertTrue(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)) }
        } finally {
            bitmap.recycle()
        }
        assertTrue(output.isFile && output.length() > 0L)
    }
}
