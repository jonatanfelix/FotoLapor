package com.fotolapor.poc.report

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.docx.ReportFieldType
import com.fotolapor.poc.docx.TEMPLATE_MULTIPLE_CHOICE_SCHEMA_VERSION
import com.fotolapor.poc.docx.TemplateBodyBlock
import com.fotolapor.poc.docx.TemplateDocument
import com.fotolapor.poc.docx.TemplateFieldDefinition
import com.fotolapor.poc.docx.TemplateFieldOption
import com.fotolapor.poc.docx.TokenBlock
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.PreferenceLastProjectStore
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportRepository
import com.fotolapor.poc.report.data.ReportTemplateSnapshot
import com.fotolapor.poc.template.TemplateDocumentStore
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement

@RunWith(AndroidJUnit4::class)
class MultipleChoiceTemplateRestartInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val arguments by lazy { InstrumentationRegistry.getArguments() }
    private val phase by lazy { arguments.getString("multipleChoiceRestartPhase") }
    private val token by lazy {
        requireNotNull(arguments.getString("multipleChoiceRestartToken"))
            .also { require(it.matches(Regex("[0-9a-f]{32}"))) }
    }
    private val databaseName by lazy { "reports_test_$token.db" }
    private val activeKey by lazy { "active_report_test_$token" }
    private val lastProjectKey by lazy { "last_project_test_$token" }
    private val templateDirectoryName by lazy { "templates_test_$token" }
    private val templateIdFile by lazy { File(evidenceDirectory, "fixture.txt") }
    private val evidenceDirectory by lazy {
        File(requireNotNull(context.getExternalFilesDir(null)), "v3-multiple-choice-restart-$token")
    }
    private val composeRule = createAndroidComposeRule<ReportHomeTestActivity>()
    private lateinit var database: ReportDatabase
    private lateinit var repository: ReportRepository
    private lateinit var templateStore: TemplateDocumentStore
    private var verified = false

    private val isolatedFixtureRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                assumeTrue("Host must select seed, verify, or cleanup phase", phase in setOf("seed", "verify", "cleanup"))
                assumeTrue(
                    "This fixture is restricted to Android Emulator API 36",
                    android.os.Build.VERSION.SDK_INT == 36 && android.os.Build.MODEL == "sdk_gphone64_x86_64",
                )
                ReportHomeTestActivity.testDatabaseName = databaseName
                ReportHomeTestActivity.testActiveKey = activeKey
                ReportHomeTestActivity.testLastProjectKey = lastProjectKey
                ReportHomeTestActivity.testTemplateStoreDirectoryName = templateDirectoryName
                ReportHomeTestActivity.testOnboardingMode = false
                try {
                    base.evaluate()
                } finally {
                    if (phase == "cleanup" || (phase == "verify" && verified)) cleanupVerifiedFixture()
                    ReportHomeTestActivity.testDatabaseName = null
                    ReportHomeTestActivity.testActiveKey = null
                    ReportHomeTestActivity.testLastProjectKey = null
                    ReportHomeTestActivity.testTemplateStoreDirectoryName = null
                    ReportHomeTestActivity.testOnboardingMode = false
                }
            }
        }
    }

    @get:Rule
    val rule: TestRule = RuleChain.outerRule(isolatedFixtureRule).around(composeRule)

    @Before
    fun setUp() {
        database = ReportDatabase.open(context, databaseName)
        repository = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, activeKey))
        templateStore = TemplateDocumentStore(File(context.filesDir, templateDirectoryName))
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun pinnedMultipleChoiceRevisionsAndReportValuesSurviveTargetProcessRestart() {
        when (phase) {
            "seed" -> seedTwoPinnedRevisions()
            "verify" -> {
                verifyPinnedDataAfterRestart()
                verifyReportUiAfterRestart()
                verified = true
            }
            "cleanup" -> verified = true
        }
    }

    private fun seedTwoPinnedRevisions() = runBlocking {
        assertTrue("Isolated test database must be empty", repository.allReports().isEmpty())
        assertTrue("Isolated template store must be empty", templateStore.list().isEmpty())
        assertEquals(null, repository.activeReportId())

        val project = repository.createProject("Restart QA ${token.take(8)}")
        val fieldId = "finding-kind"
        val firstDocument = document("Jenis Temuan", "Keamanan")
        val revisionOne = templateStore.save("Jenis Temuan Restart", firstDocument)
        val reportOneId = "restart-report-a-$token"
        val reportOne = repository.createDraft(
            projectId = project.id,
            template = revisionOne.toSnapshot(),
            title = "Restart Report A ${token.take(8)}",
            jobDate = "2026-10-29",
            staffName = "QA Fixture",
            locationText = "Gudang A, Palembang",
            reportId = reportOneId,
        )
        repository.saveReportFieldValues(
            reportId = reportOne.id,
            expectedRevision = reportOne.revision,
            fields = firstDocument.formFields,
            values = mapOf(fieldId to "choice-1,choice-3"),
        )

        val secondDocument = document("Kategori Temuan", "Keamanan lokasi")
        val revisionTwo = templateStore.saveRevision(
            id = revisionOne.id,
            expectedContentRevision = revisionOne.contentRevision,
            name = revisionOne.name,
            template = secondDocument,
        )
        val reportTwoId = "restart-report-b-$token"
        val reportTwo = repository.createDraft(
            projectId = project.id,
            template = revisionTwo.toSnapshot(),
            title = "Restart Report B ${token.take(8)}",
            jobDate = "2026-10-30",
            staffName = "QA Fixture",
            locationText = "Gudang A, Palembang",
            reportId = reportTwoId,
        )
        repository.saveReportFieldValues(
            reportId = reportTwo.id,
            expectedRevision = reportTwo.revision,
            fields = secondDocument.formFields,
            values = mapOf(fieldId to "choice-2"),
        )
        PreferenceActiveReportStore(context, activeKey).set(reportTwo.id)
        PreferenceLastProjectStore(context, lastProjectKey).set(project.id)

        evidenceDirectory.mkdirs()
        templateIdFile.writeText(
            listOf(
                "projectId=${project.id}",
                "templateId=${revisionOne.id}",
                "revisionOne=${revisionOne.contentRevision}",
                "revisionOneHash=${revisionOne.contentSha256}",
                "revisionTwo=${revisionTwo.contentRevision}",
                "revisionTwoHash=${revisionTwo.contentSha256}",
                "reportOneId=${reportOne.id}",
                "reportTwoId=${reportTwo.id}",
                "fieldId=$fieldId",
            ).joinToString("\n", postfix = "\n"),
        )
    }

    private fun verifyPinnedDataAfterRestart() = runBlocking {
        val manifest = templateIdFile.readLines().mapNotNull { line ->
            line.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] }
        }.toMap()
        val projectId = requireNotNull(manifest["projectId"])
        val templateId = requireNotNull(manifest["templateId"])
        val fieldId = requireNotNull(manifest["fieldId"])
        val reportOneId = requireNotNull(manifest["reportOneId"])
        val reportTwoId = requireNotNull(manifest["reportTwoId"])
        val reportOne = requireNotNull(repository.report(reportOneId))
        val reportTwo = requireNotNull(repository.report(reportTwoId))
        val currentTemplate = templateStore.list().single { it.id == templateId }
        assertEquals(projectId, reportOne.projectId)
        assertEquals(projectId, reportTwo.projectId)
        assertEquals(templateId, reportOne.templateId)
        assertEquals(templateId, reportTwo.templateId)
        assertEquals(1, reportOne.templateContentRevision)
        assertEquals(2, reportTwo.templateContentRevision)
        assertEquals(manifest["revisionOneHash"], reportOne.templateDefinitionSha256)
        assertEquals(manifest["revisionTwoHash"], reportTwo.templateDefinitionSha256)
        assertEquals(2, currentTemplate.contentRevision)

        val revisionOne = templateStore.loadPinnedRevision(
            reportOne.templateId,
            reportOne.templateContentRevision,
            reportOne.templateSchemaVersion,
            reportOne.templateDefinitionSha256,
        )
        val revisionTwo = templateStore.loadPinnedRevision(
            reportTwo.templateId,
            reportTwo.templateContentRevision,
            reportTwo.templateSchemaVersion,
            reportTwo.templateDefinitionSha256,
        )
        val firstField = revisionOne.document.formFields.single { it.fieldId == fieldId }
        val secondField = revisionTwo.document.formFields.single { it.fieldId == fieldId }
        assertEquals("Jenis Temuan", firstField.label)
        assertEquals("Keamanan", firstField.options.first().label)
        assertEquals("Kategori Temuan", secondField.label)
        assertEquals("Keamanan lokasi", secondField.options.first().label)
        assertEquals(
            "choice-1,choice-3",
            repository.reportFieldValues(reportOne.id, revisionOne.document.formFields)[fieldId],
        )
        assertEquals(
            "choice-2",
            repository.reportFieldValues(reportTwo.id, revisionTwo.document.formFields)[fieldId],
        )
        assertEquals(reportTwo.id, PreferenceActiveReportStore(context, activeKey).get())
        assertEquals(projectId, PreferenceLastProjectStore(context, lastProjectKey).get())
    }

    private fun verifyReportUiAfterRestart() {
        val manifest = templateIdFile.readLines().mapNotNull { line ->
            line.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] }
        }.toMap()
        val projectId = requireNotNull(manifest["projectId"])
        val reportOneId = requireNotNull(manifest["reportOneId"])
        val reportTwoId = requireNotNull(manifest["reportTwoId"])

        awaitVisible("Proyek aktif: Restart QA ${token.take(8)}")
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("project-open-$projectId"))
        composeRule.onNodeWithTag("project-open-$projectId").performClick()
        composeRule.onNodeWithTag("project-detail-title").assertIsDisplayed()

        openReportAndAssert(
            reportOneId,
            "Jenis Temuan: Keamanan, Kondisi struktur",
            "report-a-revision-1-after-restart.png",
        )
        openReportAndAssert(
            reportTwoId,
            "Kategori Temuan: Kerapian",
            "report-b-revision-2-after-restart.png",
        )
    }

    private fun openReportAndAssert(reportId: String, expectedFieldSummary: String, screenshotName: String) {
        val reportRow = "report-row-$reportId"
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasTestTag(reportRow))
        composeRule.onNodeWithTag(reportRow).performClick()
        composeRule.waitUntil(20_000L) {
            runCatching {
                composeRule.onNodeWithTag("report-home-list")
                    .performScrollToNode(hasTestTag("edit-report-details"))
            }.isSuccess
        }
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasText(expectedFieldSummary))
        awaitVisible(expectedFieldSummary)
        composeRule.onNodeWithText(expectedFieldSummary).assertIsDisplayed()
        saveScreenshot(screenshotName)
        composeRule.activityRule.scenario.onActivity { activity ->
            activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("project-detail-title"))
        composeRule.onNodeWithTag("project-detail-title").assertIsDisplayed()
    }

    private fun document(label: String, firstOptionLabel: String): TemplateDocument {
        val field = TemplateFieldDefinition(
            fieldId = "finding-kind",
            type = ReportFieldType.MULTIPLE_CHOICE,
            label = label,
            required = true,
            options = listOf(
                TemplateFieldOption("choice-1", firstOptionLabel),
                TemplateFieldOption("choice-2", "Kerapian"),
                TemplateFieldOption("choice-3", "Kondisi struktur"),
            ),
        )
        val body = listOf(TokenBlock.Text("$label: "), TokenBlock.ReportField(field.fieldId))
        return TemplateDocument(
            blocks = body,
            scalarTokens = emptySet(),
            unknownTokens = emptyList(),
            bodyText = listOf("$label: "),
            schemaVersion = TEMPLATE_MULTIPLE_CHOICE_SCHEMA_VERSION,
            bodyBlocks = listOf(TemplateBodyBlock.Paragraph(body)),
            formFields = listOf(field),
        )
    }

    private fun com.fotolapor.poc.template.StoredTemplate.toSnapshot() = ReportTemplateSnapshot(
        id = id,
        name = name,
        schemaVersion = schemaVersion,
        contentRevision = contentRevision,
        definitionSha256 = contentSha256,
    )

    private fun awaitVisible(text: String) {
        composeRule.waitUntil(10_000L) {
            runCatching { composeRule.onNodeWithText(text).assertIsDisplayed() }.isSuccess
        }
    }

    private fun saveScreenshot(name: String) {
        assertTrue(evidenceDirectory.isDirectory || evidenceDirectory.mkdirs())
        val screenshot = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        try {
            File(evidenceDirectory, name).outputStream().use { output ->
                assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, output))
            }
        } finally {
            screenshot.recycle()
        }
    }

    private fun cleanupVerifiedFixture() {
        runBlocking {
            PreferenceActiveReportStore(context, activeKey).set(null)
            PreferenceLastProjectStore(context, lastProjectKey).set(null)
        }
        context.deleteDatabase(databaseName)
        File(context.filesDir, templateDirectoryName).deleteRecursively()
        templateIdFile.delete()
    }
}
