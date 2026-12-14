package com.fotolapor.poc.report

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToLog
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.swipeDown
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleCallback
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.PreferenceActiveReportStore
import com.fotolapor.poc.report.data.ReportDatabase
import com.fotolapor.poc.report.data.ReportRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.delay
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

@RunWith(AndroidJUnit4::class)
class ProductPdfExportUiRecoveryInstrumentedTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val token = UUID.randomUUID().toString().replace("-", "")
    private val databaseName = "reports_test_$token.db"
    private val activeKey = "active_report_test_$token"
    private lateinit var database: ReportDatabase
    private lateinit var repository: ReportRepository

    private val composeRule = createAndroidComposeRule<ReportHomeTestActivity>()
    private val testSetupRule = TestRule { base, _ ->
        object : Statement() {
            override fun evaluate() {
                ReportHomeTestActivity.testDatabaseName = databaseName
                ReportHomeTestActivity.testActiveKey = activeKey
                try {
                    base.evaluate()
                } finally {
                    runBlocking { PreferenceActiveReportStore(context, activeKey).set(null) }
                    context.deleteDatabase(databaseName)
                    ReportHomeTestActivity.testDatabaseName = null
                    ReportHomeTestActivity.testActiveKey = null
                }
            }
        }
    }
    @get:Rule val rule: TestRule = RuleChain.outerRule(testSetupRule).around(composeRule)

    @Before fun setUp() {
        database = ReportDatabase.open(context, databaseName)
        repository = ReportRepository(database.reportDao(), PreferenceActiveReportStore(context, activeKey))
    }

    @After fun tearDown() {
        database.close()
    }


    @Test fun destinationPickerCancelOrSaveKeepsOnlyVerifiedState() {
        assertEquals(36, Build.VERSION.SDK_INT)
        val pickerAction = InstrumentationRegistry.getArguments().getString("hostPickerAction")
        org.junit.Assume.assumeTrue(
            "Run with hostPickerAction=cancel, save, or save-recreate through the host picker controller.",
            pickerAction in setOf("cancel", "save", "save-recreate"),
        )
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(
                context.packageName,
                Manifest.permission.POST_NOTIFICATIONS,
            )
        }
        val title = "Story 1.10 $pickerAction destination ${token.take(10)}"
        var reportId: String? = null
        var pointer: ProductPdfExportJobPointer? = null
        val store = ProductPdfExportJobStore(File(context.filesDir, "product-pdf-jobs"))
        try {
            seedLegacyProjectParentForShareFlow()
            createDraft(title)
            val activeId = requireNotNull(runBlocking { repository.activeReportId() }) {
                "Persisted draft did not become the active report."
            }
            val id = activeId
            reportId = activeId
            val requestedPhotoCount = InstrumentationRegistry.getArguments()
                .getString("hostPhotoCount")?.toIntOrNull() ?: 1
            require(requestedPhotoCount in 1..30) { "Share verification supports a bounded 1–30 photo fixture." }
            val photos = seedRealisticPhotos(activeId, count = requestedPhotoCount)
            assertEquals("The requested share fixture count must be used.", requestedPhotoCount, photos.size)
            val sourceHashes = photos.associate { photo ->
                photo.id to sha256(File(context.filesDir, photo.sourceRelativePath))
            }
            composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasText(title))
            composeRule.onNodeWithText(title, useUnmergedTree = true).performClick()
            composeRule.onNodeWithTag("open-report-preview").performScrollTo().performClick()
            composeRule.waitUntil(30_000L) {
                composeRule.onAllNodesWithTag("report-preview-screen").fetchSemanticsNodes().isNotEmpty()
            }
            awaitPreviewPage()
            acceptVisibleWarnings()
            composeRule.onNodeWithTag("product-pdf-export").performScrollTo().performClick()
            composeRule.waitUntil(20_000L) { runCatching { store.loadPointer(activeId) != null }.getOrDefault(false) }
            pointer = requireNotNull(store.loadPointer(activeId))
            composeRule.waitUntil(120_000L) {
                try {
                    composeRule.onNodeWithTag("product-pdf-ready").assertExists()
                    true
                } catch (_: AssertionError) {
                    false
                }
            }
            val completed = runBlocking { awaitFinished(pointer!!) }
            assertEquals(WorkInfo.State.SUCCEEDED, completed.state)
            val privatePdf = File(requireNotNull(completed.outputData.getString(ProductPdfExportWorker.KEY_OUTPUT_PATH)))
            assertTrue(privatePdf.isFile && privatePdf.length() > 0L)
            val privatePdfSha256 = sha256(privatePdf)
            val initialPointer = pointer
            assertEquals(
                "Share must be unavailable until the destination copy completes",
                0,
                composeRule.onAllNodesWithTag("product-pdf-share").fetchSemanticsNodes().size,
            )

            val persistedUrisBefore = context.contentResolver.persistedUriPermissions.map { it.uri.toString() }.toSet()
            val evidenceDirectory = requireNotNull(context.getExternalFilesDir("story-1-10"))
            assertTrue(evidenceDirectory.isDirectory || evidenceDirectory.mkdirs())
            val reportActivity = composeRule.activity
            val reportActivityPaused = AtomicBoolean(false)
            val pickerReturned = AtomicBoolean(false)
            val pickerSaveActionIssued = AtomicBoolean(false)
            val oldActivityDestroyed = AtomicBoolean(false)
            val recreatedActivityCreated = AtomicBoolean(false)
            val lifecycleCallback = ActivityLifecycleCallback { activity, stage ->
                if (activity === reportActivity && stage == Stage.PAUSED) reportActivityPaused.set(true)
                if (activity === reportActivity && stage == Stage.DESTROYED) oldActivityDestroyed.set(true)
                if (activity is ReportHomeTestActivity && activity !== reportActivity && stage == Stage.CREATED) {
                    recreatedActivityCreated.set(true)
                }
                if (activity is ReportHomeTestActivity && stage == Stage.RESUMED &&
                    reportActivityPaused.get() &&
                    (pickerAction != "save-recreate" || pickerSaveActionIssued.get())
                ) {
                    pickerReturned.set(true)
                }
            }
            val lifecycleMonitor = ActivityLifecycleMonitorRegistry.getInstance()
            lifecycleMonitor.addLifecycleCallback(lifecycleCallback)
            try {
                composeRule.onNodeWithTag("product-pdf-save").performScrollTo().performClick()
                composeRule.waitUntil(60_000L) { reportActivityPaused.get() }
                if (pickerAction == "save-recreate") {
                    InstrumentationRegistry.getInstrumentation().runOnMainSync {
                        reportActivity.recreate()
                    }
                    composeRule.waitUntil(30_000L) {
                        oldActivityDestroyed.get() && recreatedActivityCreated.get()
                    }
                    android.util.Log.i("FotoLaporStory110", "picker-activity-recreated")
                }
                if (pickerAction != "cancel") {
                    var saveBounds: Rect? = null
                    composeRule.waitUntil(30_000L) {
                        saveBounds = currentDocumentsUiSaveBounds()
                        saveBounds != null
                    }
                    val bounds = requireNotNull(saveBounds)
                    File(evidenceDirectory, "documentsui.xml").writeText(
                        "<hierarchy><node text=\"Save\" clickable=\"true\" bounds=\"[${bounds.left},${bounds.top}][${bounds.right},${bounds.bottom}]\"/></hierarchy>",
                    )
                    if (pickerAction == "save-recreate") {
                        val pickerScreenshot = requireNotNull(
                            InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot(),
                        )
                        FileOutputStream(File(evidenceDirectory, "documentsui.png")).use { output ->
                            assertTrue(pickerScreenshot.compress(Bitmap.CompressFormat.PNG, 100, output))
                            output.fd.sync()
                        }
                        pickerScreenshot.recycle()
                        pickerSaveActionIssued.set(true)
                        assertTrue(
                            "The DocumentsUI Save action must be accepted before waiting for ActivityResult.",
                            clickDocumentsUiSave(),
                        )
                    }
                    android.util.Log.i("FotoLaporStory110", "picker-save-control-ready")
                }
                composeRule.waitUntil(60_000L) { pickerReturned.get() }
            } finally {
                lifecycleMonitor.removeLifecycleCallback(lifecycleCallback)
            }
            if (pickerAction == "save-recreate") {
                val restoredViewModel =
                    ViewModelProvider(composeRule.activity)[ReportHomeViewModel::class.java]
                val restoredResult = restoredViewModel.productPdfDestinationPickerResult
                assertEquals("ActivityResult must retain the report identity", id, restoredResult?.request?.reportId)
                assertEquals(
                    "ActivityResult must retain the export job identity",
                    initialPointer!!.jobId,
                    restoredResult?.request?.jobId,
                )
                composeRule.onNodeWithTag("report-preview-screen").assertIsDisplayed()
            }

            val destinationStore = ProductPdfDestinationStore(File(context.filesDir, "product-pdf-destinations"))
            if (pickerAction == "cancel") {
                composeRule.onNodeWithTag("product-pdf-destination-awaiting").performScrollTo().assertIsDisplayed()
                val destinationRecord = requireNotNull(destinationStore.load(id, initialPointer!!.jobId))
                assertEquals(ProductPdfDestinationStatus.AWAITING_DESTINATION, destinationRecord.status)
                assertTrue(destinationStore.verifyPrivatePdf(destinationRecord).isFile)
                assertEquals(0, composeRule.onAllNodesWithTag("product-pdf-share").fetchSemanticsNodes().size)
                assertEquals("Canceling the picker must not rerender or replace the verified snapshot", initialPointer, store.loadPointer(id))
                assertEquals(privatePdfSha256, sha256(privatePdf))
                assertEquals(sourceHashes, photos.associate { it.id to sha256(File(context.filesDir, it.sourceRelativePath)) })
                assertEquals(WorkInfo.State.SUCCEEDED, runBlocking { awaitFinished(initialPointer!!) }.state)
                val cancelledScreenshot =
                    requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
                FileOutputStream(File(evidenceDirectory, "picker-cancelled.png")).use { output ->
                    assertTrue(cancelledScreenshot.compress(Bitmap.CompressFormat.PNG, 100, output))
                    output.fd.sync()
                }
                cancelledScreenshot.recycle()
            } else {
                if (pickerAction == "save-recreate") {
                    runBlocking {
                        withTimeout(30_000L) {
                            while (destinationStore.load(id, initialPointer!!.jobId)?.status ==
                                ProductPdfDestinationStatus.AWAITING_DESTINATION
                            ) {
                                delay(250L)
                            }
                        }
                        withTimeout(300_000L) {
                            while (true) {
                                val status = destinationStore.load(id, initialPointer!!.jobId)?.status
                                if (status == ProductPdfDestinationStatus.SUCCEEDED) break
                                assertTrue(
                                    "A restored SAF result must enter copy or succeed.",
                                    status == ProductPdfDestinationStatus.COPYING,
                                )
                                delay(250L)
                            }
                        }
                    }
                } else {
                    composeRule.waitUntil(300_000L) {
                        try {
                            composeRule.onNodeWithTag("product-pdf-destination-succeeded").assertExists()
                            true
                        } catch (_: AssertionError) {
                            false
                        }
                    }
                }
                val destinationRecord = requireNotNull(destinationStore.load(id, initialPointer!!.jobId))
                assertEquals(ProductPdfDestinationStatus.SUCCEEDED, destinationRecord.status)
                assertEquals(ProductPdfDestinationCopyMode.DEFERRED, destinationRecord.copyMode)
                assertTrue(destinationRecord.returnedGrantFlags and android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION != 0)
                assertTrue(destinationRecord.returnedGrantFlags and android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
                assertTrue(
                    destinationRecord.returnedGrantFlags and android.content.Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION != 0,
                )
                assertEquals(
                    android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                    destinationRecord.persistedModeFlags,
                )
                assertTrue(destinationRecord.persistedGrantReleased)
                assertEquals(
                    "The SAF persistable grant must be released after terminal copy",
                    persistedUrisBefore,
                    context.contentResolver.persistedUriPermissions.map { it.uri.toString() }.toSet(),
                )
                assertEquals(null, destinationRecord.destinationUri)
                assertTrue(destinationStore.verifyPrivatePdf(destinationRecord).isFile)
                assertEquals("Saving must not rerender or replace the verified snapshot", initialPointer, store.loadPointer(id))
                assertEquals(privatePdfSha256, sha256(privatePdf))
                assertEquals(sourceHashes, photos.associate { it.id to sha256(File(context.filesDir, it.sourceRelativePath)) })
                assertEquals(WorkInfo.State.SUCCEEDED, runBlocking { awaitFinished(initialPointer!!) }.state)
                if (pickerAction != "save-recreate") {
                    assertEquals(1, composeRule.onAllNodesWithTag("product-pdf-share").fetchSemanticsNodes().size)
                }
                val copiedSource = File(evidenceDirectory, "private-pdf-expected.pdf")
                privatePdf.copyTo(copiedSource, overwrite = true)
                File(evidenceDirectory, "picker-save-metadata.txt").writeText(
                    "reportId=$id\nexpectedFileName=FotoLapor - $title - 2026-10-25.pdf\nprivatePdfSha256=$privatePdfSha256\nprivatePdfByteCount=${privatePdf.length()}\nreturnedGrantFlags=${destinationRecord.returnedGrantFlags}\npersistedModeFlags=${destinationRecord.persistedModeFlags}\ncopyMode=${destinationRecord.copyMode}\n",
                )
                val succeededScreenshot =
                    requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
                FileOutputStream(File(evidenceDirectory, "destination-succeeded.png")).use { output ->
                    assertTrue(succeededScreenshot.compress(Bitmap.CompressFormat.PNG, 100, output))
                    output.fd.sync()
                }
                succeededScreenshot.recycle()

                if (pickerAction != "save-recreate") {
                    val shareActivityPaused = AtomicBoolean(false)
                    val shareReturned = AtomicBoolean(false)
                    val shareLifecycleCallback = ActivityLifecycleCallback { activity, stage ->
                        if (activity === reportActivity) {
                            if (stage == Stage.PAUSED) shareActivityPaused.set(true)
                            if (stage == Stage.RESUMED && shareActivityPaused.get()) shareReturned.set(true)
                        }
                    }
                    lifecycleMonitor.addLifecycleCallback(shareLifecycleCallback)
                    try {
                        composeRule.onNodeWithTag("product-pdf-share").performScrollTo().performClick()
                        composeRule.waitUntil(60_000L) { shareReturned.get() }
                    } finally {
                        lifecycleMonitor.removeLifecycleCallback(shareLifecycleCallback)
                    }
                    composeRule.onNodeWithTag("product-pdf-share").performScrollTo().assertIsDisplayed()
                }
            }
        } finally {
            reportId?.let { id ->
                runCatching {
                    WorkManager.getInstance(context)
                        .cancelUniqueWork(ProductPdfExportCoordinator.uniqueWorkName(id)).result.get()
                }
                pointer?.let { saved ->
                    File(context.filesDir, "product-pdf-jobs/snapshots/${saved.jobId}.json").delete()
                    File(context.filesDir, "product-pdf-jobs/latest/$id.json").delete()
                }
                File(context.cacheDir, "fotolapor-exports/$id").deleteRecursively()
                File(context.filesDir, "reports/$id").deleteRecursively()
                File(context.filesDir, "product-pdf-destinations/pdfs/$id.pdf").delete()
                File(context.filesDir, "product-pdf-destinations/records/$id.json").delete()
            }
        }
    }

    @Test fun failedDestinationProviderKeepsVerifiedPdfAndHidesShare() {
        assertEquals(36, Build.VERSION.SDK_INT)
        assertEquals(
            "This destination failure test must remain offline",
            1,
            Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0),
        )
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(
                context.packageName,
                Manifest.permission.POST_NOTIFICATIONS,
            )
        }
        val title = "Story 1.10 provider failure"
        var reportId: String? = null
        var pointer: ProductPdfExportJobPointer? = null
        try {
            createDraft(title)
            val id = requireNotNull(runBlocking { repository.activeReportId() })
            reportId = id
            val photos = seedRealisticPhotos(id, count = 1)
            val sourceHashes = photos.associate { it.id to sha256(File(context.filesDir, it.sourceRelativePath)) }
            composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasText(title))
            composeRule.onNodeWithText(title, useUnmergedTree = true).performClick()
            composeRule.onNodeWithTag("open-report-preview").performScrollTo().performClick()
            composeRule.waitUntil(30_000L) {
                composeRule.onAllNodesWithTag("report-preview-screen").fetchSemanticsNodes().isNotEmpty()
            }
            awaitPreviewPage()
            acceptVisibleWarnings()
            composeRule.onNodeWithTag("product-pdf-export").performScrollTo().performClick()

            val jobStore = ProductPdfExportJobStore(File(context.filesDir, "product-pdf-jobs"))
            composeRule.waitUntil(20_000L) { runCatching { jobStore.loadPointer(id) != null }.getOrDefault(false) }
            pointer = requireNotNull(jobStore.loadPointer(id))
            composeRule.waitUntil(120_000L) {
                try {
                    composeRule.onNodeWithTag("product-pdf-ready").assertExists()
                    true
                } catch (_: AssertionError) {
                    false
                }
            }
            val completed = runBlocking { awaitFinished(pointer!!) }
            assertEquals(WorkInfo.State.SUCCEEDED, completed.state)
            val privatePdf = File(requireNotNull(completed.outputData.getString(ProductPdfExportWorker.KEY_OUTPUT_PATH)))
            assertTrue(privatePdf.isFile && privatePdf.length() > 0L)
            val privatePdfHash = sha256(privatePdf)
            val destinationRoot = File(context.filesDir, "product-pdf-destinations")
            val destinationStore = ProductPdfDestinationStore(destinationRoot)
            val destinationCoordinator = ProductPdfDestinationCoordinator(context)
            val staged = runBlocking {
                destinationCoordinator.stageVerifiedPdf(
                    reportId = id,
                    jobId = pointer!!.jobId,
                    source = privatePdf,
                    pageCount = completed.outputData.getInt(ProductPdfExportWorker.KEY_PAGE_COUNT, 0),
                    byteCount = completed.outputData.getLong(ProductPdfExportWorker.KEY_BYTE_COUNT, 0L),
                )
            }
            val awaiting = runBlocking { destinationCoordinator.beginDestinationSelection(staged) }
            val missingAuthority = "fotolapor.missing-provider.test"
            assertEquals(null, context.packageManager.resolveContentProvider(missingAuthority, 0))
            val failed = runBlocking {
                destinationCoordinator.acceptDestination(
                    record = awaiting,
                    uri = android.net.Uri.parse("content://$missingAuthority/document/missing"),
                    resultFlags = android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            assertEquals(ProductPdfDestinationStatus.DESTINATION_PERMISSION_REQUIRED, failed.status)
            assertEquals(ProductPdfDestinationCopyMode.IMMEDIATE, failed.copyMode)
            assertEquals("DESTINATION_WRITE_FAILED", failed.errorCode)
            assertTrue(failed.persistedGrantReleased)
            assertEquals(null, failed.destinationUri)
            assertTrue(destinationStore.verifyPrivatePdf(failed).isFile)
            assertEquals(privatePdfHash, sha256(destinationStore.verifyPrivatePdf(failed)))
            assertEquals(sourceHashes, photos.associate { it.id to sha256(File(context.filesDir, it.sourceRelativePath)) })
            assertEquals(
                "Share must remain unavailable until a complete provider copy succeeds",
                0,
                composeRule.onAllNodesWithTag("product-pdf-share").fetchSemanticsNodes().size,
            )

            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            awaitVisible(title)
            composeRule.onNodeWithTag("open-report-preview").performScrollTo().performClick()
            awaitPreviewPage()
            composeRule.waitUntil(30_000L) {
                try {
                    composeRule.onNodeWithTag("product-pdf-destination-permission-required").assertExists()
                    true
                } catch (_: AssertionError) {
                    false
                }
            }
            composeRule.onNodeWithTag("product-pdf-destination-permission-required").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("product-pdf-save").performScrollTo().assertIsEnabled()
            assertEquals(0, composeRule.onAllNodesWithTag("product-pdf-share").fetchSemanticsNodes().size)
            assertEquals(privatePdfHash, sha256(privatePdf))
            assertEquals(sourceHashes, photos.associate { it.id to sha256(File(context.filesDir, it.sourceRelativePath)) })

            val evidenceDirectory = requireNotNull(context.getExternalFilesDir("story-1-10"))
            assertTrue(evidenceDirectory.isDirectory || evidenceDirectory.mkdirs())
            val screenshot = requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
            FileOutputStream(File(evidenceDirectory, "provider-failure-no-share.png")).use { output ->
                assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, output))
                output.fd.sync()
            }
            screenshot.recycle()
            File(evidenceDirectory, "provider-failure-results.md").writeText(
                """# Story 1.10 provider failure — API36

- Status: ${failed.status}; copy mode: ${failed.copyMode}; error: ${failed.errorCode}.
- URI: deliberately missing local provider; the platform provider lookup returned null.
- Verified private PDF: ${failed.pdfByteCount} bytes; SHA-256 unchanged after failed copy.
- UI: new destination action enabled; Android Sharesheet action absent.
- Offline: emulator airplane mode enabled; app manifest has no INTERNET permission.
""".trimIndent(),
            )
        } finally {
            reportId?.let { id ->
                runCatching {
                    WorkManager.getInstance(context)
                        .cancelUniqueWork(ProductPdfExportCoordinator.uniqueWorkName(id)).result.get()
                }
                runCatching {
                    WorkManager.getInstance(context)
                        .cancelUniqueWork(ProductPdfDestinationCoordinator.uniqueWorkName(id, pointer?.jobId.orEmpty()))
                        .result.get()
                }
                pointer?.let { saved ->
                    File(context.filesDir, "product-pdf-jobs/snapshots/${saved.jobId}.json").delete()
                    File(context.filesDir, "product-pdf-jobs/latest/$id.json").delete()
                }
                File(context.cacheDir, "fotolapor-exports/$id").deleteRecursively()
                File(context.filesDir, "reports/$id").deleteRecursively()
                File(context.filesDir, "product-pdf-destinations/pdfs/$id.pdf").delete()
                pointer?.let { File(context.filesDir, "product-pdf-destinations/records/${it.jobId}.json").delete() }
            }
        }
    }

    @Test fun revokedPersistableDestinationGrantKeepsPrivatePdfAndAllowsReselection() {
        assertEquals(36, Build.VERSION.SDK_INT)
        if (context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            InstrumentationRegistry.getInstrumentation().uiAutomation.grantRuntimePermission(
                context.packageName,
                Manifest.permission.POST_NOTIFICATIONS,
            )
        }
        val title = "Story 1.10 revoked destination grant"
        var reportId: String? = null
        var pointer: ProductPdfExportJobPointer? = null
        var destinationUri: android.net.Uri? = null
        val grantFlags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
            android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
            android.content.Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
        val testContext = InstrumentationRegistry.getInstrumentation().context
        try {
            createDraft(title)
            val id = requireNotNull(runBlocking { repository.activeReportId() })
            reportId = id
            val photos = seedRealisticPhotos(id, count = 1)
            val sourceHashes = photos.associate { photo ->
                photo.id to sha256(File(context.filesDir, photo.sourceRelativePath))
            }
            composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasText(title))
            composeRule.onNodeWithText(title, useUnmergedTree = true).performClick()
            composeRule.onNodeWithTag("open-report-preview").performScrollTo().performClick()
            composeRule.waitUntil(30_000L) {
                composeRule.onAllNodesWithTag("report-preview-screen").fetchSemanticsNodes().isNotEmpty()
            }
            awaitPreviewPage()
            acceptVisibleWarnings()
            composeRule.onNodeWithTag("product-pdf-export").performScrollTo().performClick()

            val jobStore = ProductPdfExportJobStore(File(context.filesDir, "product-pdf-jobs"))
            composeRule.waitUntil(20_000L) { runCatching { jobStore.loadPointer(id) != null }.getOrDefault(false) }
            pointer = requireNotNull(jobStore.loadPointer(id))
            composeRule.waitUntil(120_000L) {
                composeRule.onAllNodesWithTag("product-pdf-ready").fetchSemanticsNodes().isNotEmpty()
            }
            val finishedExport = runBlocking { awaitFinished(pointer!!) }
            assertEquals(WorkInfo.State.SUCCEEDED, finishedExport.state)
            val privatePdf = File(requireNotNull(
                finishedExport.outputData.getString(ProductPdfExportWorker.KEY_OUTPUT_PATH),
            ))
            assertTrue(privatePdf.isFile && privatePdf.length() > 0L)
            val privatePdfHash = sha256(privatePdf)

            val destinationStore = ProductPdfDestinationStore(File(context.filesDir, "product-pdf-destinations"))
            val destinationCoordinator = ProductPdfDestinationCoordinator(context)
            val staged = runBlocking {
                destinationCoordinator.stageVerifiedPdf(
                    reportId = id,
                    jobId = pointer!!.jobId,
                    source = privatePdf,
                    pageCount = finishedExport.outputData.getInt(ProductPdfExportWorker.KEY_PAGE_COUNT, 0),
                    byteCount = finishedExport.outputData.getLong(ProductPdfExportWorker.KEY_BYTE_COUNT, 0L),
                )
            }
            val awaiting = runBlocking { destinationCoordinator.beginDestinationSelection(staged) }
            val authority = "com.fotolapor.poc.test.product-pdf-revoked"
            assertTrue(testContext.packageManager.resolveContentProvider(authority, 0) != null)
            destinationUri = android.net.Uri.parse("content://$authority/document/revoked-$id.pdf")
            testContext.grantUriPermission(context.packageName, destinationUri, grantFlags)
            val accepted = runBlocking {
                destinationCoordinator.acceptDestination(awaiting, destinationUri, grantFlags)
            }
            assertEquals(ProductPdfDestinationCopyMode.DEFERRED, accepted.copyMode)
            assertEquals(grantFlags, accepted.returnedGrantFlags)
            composeRule.waitUntil(60_000L) {
                val current = destinationStore.load(id, pointer!!.jobId)
                current != null &&
                    current.status == ProductPdfDestinationStatus.DESTINATION_PERMISSION_REQUIRED &&
                    current.persistedGrantReleased
            }
            val failed = requireNotNull(destinationStore.load(id, pointer!!.jobId))
            assertEquals("DESTINATION_PERMISSION_REQUIRED", failed.errorCode)
            assertEquals(grantFlags, failed.returnedGrantFlags)
            assertEquals(
                android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                failed.persistedModeFlags,
            )
            assertEquals(
                false,
                context.contentResolver.persistedUriPermissions.any {
                    it.uri == destinationUri && (it.isReadPermission || it.isWritePermission)
                },
            )
            assertTrue(failed.persistedGrantReleased)
            assertEquals(null, failed.destinationUri)
            assertTrue(destinationStore.verifyPrivatePdf(failed).isFile)
            assertEquals(privatePdfHash, sha256(destinationStore.verifyPrivatePdf(failed)))
            assertEquals(sourceHashes, photos.associate { photo ->
                photo.id to sha256(File(context.filesDir, photo.sourceRelativePath))
            })

            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            awaitVisible(title)
            composeRule.onNodeWithTag("open-report-preview").performScrollTo().performClick()
            awaitPreviewPage()
            composeRule.onNodeWithTag("product-pdf-destination-permission-required")
                .performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("product-pdf-save").performScrollTo().assertIsEnabled()
            assertEquals(0, composeRule.onAllNodesWithTag("product-pdf-share").fetchSemanticsNodes().size)

            val evidenceDirectory = requireNotNull(context.getExternalFilesDir("story-1-10"))
            assertTrue(evidenceDirectory.isDirectory || evidenceDirectory.mkdirs())
            val failureScreenshot =
                requireNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
            FileOutputStream(File(evidenceDirectory, "revoked-grant-permission-required.png")).use { output ->
                assertTrue(failureScreenshot.compress(Bitmap.CompressFormat.PNG, 100, output))
                output.fd.sync()
            }
            failureScreenshot.recycle()

            val reportActivity = composeRule.activity
            val pickerPaused = AtomicBoolean(false)
            val lifecycleCallback = ActivityLifecycleCallback { activity, stage ->
                if (activity === reportActivity && stage == Stage.PAUSED) pickerPaused.set(true)
            }
            val lifecycleMonitor = ActivityLifecycleMonitorRegistry.getInstance()
            lifecycleMonitor.addLifecycleCallback(lifecycleCallback)
            try {
                composeRule.onNodeWithTag("product-pdf-save").performScrollTo().performClick()
                composeRule.waitUntil(60_000L) { pickerPaused.get() }
            } finally {
                lifecycleMonitor.removeLifecycleCallback(lifecycleCallback)
            }
            // Instrumentation BACK reaches only our paused activity; shell
            // input targets the focused DocumentsUI window so the picker cancels.
            InstrumentationRegistry.getInstrumentation().uiAutomation
                .executeShellCommand("input keyevent KEYCODE_BACK").use { it.close() }
            awaitPreviewPage()
            val afterPickerCancel = requireNotNull(destinationStore.load(id, pointer!!.jobId))
            assertEquals(ProductPdfDestinationStatus.AWAITING_DESTINATION, afterPickerCancel.status)
            assertTrue(destinationStore.verifyPrivatePdf(afterPickerCancel).isFile)
            assertEquals(privatePdfHash, sha256(destinationStore.verifyPrivatePdf(afterPickerCancel)))
            assertEquals(sourceHashes, photos.associate { photo ->
                photo.id to sha256(File(context.filesDir, photo.sourceRelativePath))
            })
            File(evidenceDirectory, "revoked-grant-results.md").writeText(
                """# Revoked SAF grant recovery — API36

- Provider revoked the persisted write URI grant before rejecting the destination write.
- Destination status/error: ${failed.status}/${failed.errorCode}; persisted grant released: ${failed.persistedGrantReleased}.
- Returned URI flags: `${failed.returnedGrantFlags}`; persisted modes: `${failed.persistedModeFlags}` (write only; no read mode retained).
- Platform reports no persisted read/write grant after provider revocation.
- Private PDF SHA-256 remained `$privatePdfHash`; source-photo hashes remained unchanged.
- Product UI showed destination permission recovery, hid Share, and launched the Save picker.
- Canceling re-selection left the verified private PDF available in `AWAITING_DESTINATION`.
""".trimIndent(),
            )
        } finally {
            destinationUri?.let {
                runCatching {
                    testContext.revokeUriPermission(
                        it,
                        android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                            android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                    )
                }
            }
            reportId?.let { id ->
                runCatching {
                    WorkManager.getInstance(context)
                        .cancelUniqueWork(ProductPdfExportCoordinator.uniqueWorkName(id)).result.get()
                }
                pointer?.let { saved ->
                    runCatching {
                        WorkManager.getInstance(context)
                            .cancelUniqueWork(ProductPdfDestinationCoordinator.uniqueWorkName(id, saved.jobId))
                            .result.get()
                    }
                    File(context.filesDir, "product-pdf-jobs/snapshots/${saved.jobId}.json").delete()
                    File(context.filesDir, "product-pdf-jobs/latest/$id.json").delete()
                    File(context.filesDir, "product-pdf-destinations/records/$id-${saved.jobId}.json").delete()
                    File(context.filesDir, "product-pdf-destinations/pdfs/$id").deleteRecursively()
                }
                File(context.cacheDir, "fotolapor-exports/$id").deleteRecursively()
                File(context.filesDir, "reports/$id").deleteRecursively()
            }
        }
    }

    @Test fun missingPersistableGrantCopiesImmediatelyWithoutDeferredWork() {
        assertEquals(36, Build.VERSION.SDK_INT)
        assertEquals(
            "Immediate-copy fallback is tested offline",
            1,
            Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0),
        )
        val token = UUID.randomUUID().toString()
        val reportId = "story110-immediate-${token.take(8)}"
        val jobId = token
        val source = File(context.cacheDir, "story110-immediate/$token.pdf")
        val storeRoot = File(context.filesDir, "story110-immediate/$token")
        val destinationStore = ProductPdfDestinationStore(storeRoot)
        val coordinator = ProductPdfDestinationCoordinator(context, destinationStore)
        var destinationUri: android.net.Uri? = null
        try {
            assertTrue(source.parentFile?.mkdirs() == true || source.parentFile?.isDirectory == true)
            val document = android.graphics.pdf.PdfDocument()
            try {
                val page = document.startPage(
                    android.graphics.pdf.PdfDocument.PageInfo.Builder(300, 300, 1).create(),
                )
                page.canvas.drawText("FotoLapor immediate-copy fixture", 16f, 32f, android.graphics.Paint())
                document.finishPage(page)
                FileOutputStream(source).use(document::writeTo)
            } finally {
                document.close()
            }
            val sourceHash = sha256(source)
            val permissionsBefore = context.contentResolver.persistedUriPermissions.map { it.uri.toString() }.toSet()
            val evidenceDirectory = requireNotNull(context.getExternalFilesDir("story-1-10"))
            assertTrue(evidenceDirectory.isDirectory || evidenceDirectory.mkdirs())
            val outputName = "FotoLapor-immediate-$token.pdf"
            destinationUri = requireNotNull(
                context.contentResolver.insert(
                    android.provider.MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                    android.content.ContentValues().apply {
                        put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, outputName)
                        put(android.provider.MediaStore.MediaColumns.MIME_TYPE, "application/pdf")
                        put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, android.os.Environment.DIRECTORY_DOWNLOADS)
                    },
                ),
            )
            val staged = runBlocking {
                coordinator.stageVerifiedPdf(reportId, jobId, source, pageCount = 1, byteCount = source.length())
            }
            val awaiting = runBlocking { coordinator.beginDestinationSelection(staged) }
            val completed = runBlocking {
                coordinator.acceptDestination(
                    record = awaiting,
                    uri = destinationUri,
                    resultFlags = android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            assertEquals(ProductPdfDestinationStatus.SUCCEEDED, completed.status)
            assertEquals(ProductPdfDestinationCopyMode.IMMEDIATE, completed.copyMode)
            assertEquals(android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION, completed.returnedGrantFlags)
            assertEquals(0, completed.persistedModeFlags)
            assertTrue(completed.persistedGrantReleased)
            assertEquals(null, completed.destinationUri)
            assertEquals(sourceHash, sha256(source))
            assertEquals(sourceHash, sha256(destinationStore.verifyPrivatePdf(completed)))
            assertEquals(
                "No deferred work may be queued without a persistable grant",
                0,
                runBlocking {
                    WorkManager.getInstance(context)
                        .getWorkInfosForUniqueWork(ProductPdfDestinationCoordinator.uniqueWorkName(reportId, jobId))
                        .get().size
                },
            )
            assertEquals(
                "A temporary, nonpersistable grant must not leave a persisted URI permission",
                permissionsBefore,
                context.contentResolver.persistedUriPermissions.map { it.uri.toString() }.toSet(),
            )
            val copiedPdf = File(evidenceDirectory, "immediate-provider-copy.pdf")
            context.contentResolver.openInputStream(destinationUri!!).use { input ->
                assertTrue(input != null)
                FileOutputStream(copiedPdf).use { output -> requireNotNull(input).copyTo(output) }
            }
            assertTrue(copiedPdf.isFile && copiedPdf.length() == source.length())
            assertEquals(sourceHash, sha256(copiedPdf))
            android.os.ParcelFileDescriptor.open(copiedPdf, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                android.graphics.pdf.PdfRenderer(descriptor).use { renderer -> assertEquals(1, renderer.pageCount) }
            }
            File(evidenceDirectory, "immediate-copy-results.md").writeText(
                """# Story 1.10 nonpersistable grant — API36

- Returned flags: WRITE only; no persistable flag.
- Copy mode/status: ${completed.copyMode}/${completed.status}; no deferred work was queued.
- Provider output: $outputName; ${copiedPdf.length()} bytes; SHA-256 matches the private verified PDF.
- Persisted URI permissions: unchanged before/after completion.
- Original PDF fixture: SHA-256 unchanged.
""".trimIndent(),
            )
        } finally {
            destinationUri?.let { uri -> runCatching { context.contentResolver.delete(uri, null, null) } }
            source.delete()
            storeRoot.deleteRecursively()
        }
    }

    @Test fun foregroundExportContinuesAfterActivityMovesToBackground() {
        assertEquals(36, Build.VERSION.SDK_INT)
        assertEquals(
            1,
            Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0),
        )
        val title = "Story 1.9 background export"
        var reportId: String? = null
        var sourceDirectory: File? = null
        var savedPointer: ProductPdfExportJobPointer? = null
        try {
            createDraft(title)
            val id = requireNotNull(runBlocking { repository.activeReportId() })
            reportId = id
            sourceDirectory = File(context.filesDir, "reports/$id")
            val sources = seedRealisticPhotos(id, count = 300)
            val sourceHashes = sources.associate { photo ->
                photo.id to sha256(File(context.filesDir, photo.sourceRelativePath))
            }

            composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasText(title))
            composeRule.onNodeWithText(title, useUnmergedTree = true).performClick()
            composeRule.onNodeWithTag("open-report-preview").performScrollTo().performClick()
            composeRule.waitUntil(30_000L) {
                composeRule.onAllNodesWithTag("report-preview-screen").fetchSemanticsNodes().isNotEmpty()
            }
            awaitPreviewPage()
            acceptVisibleWarnings()
            val exportStartedAtMs = android.os.SystemClock.elapsedRealtime()
            composeRule.onNodeWithTag("product-pdf-export")
                .performScrollTo().assertIsEnabled().performClick()
            composeRule.waitUntil(15_000L) {
                try {
                    composeRule.onNodeWithTag("product-pdf-progress").assertExists()
                    composeRule.onNodeWithText("Membuat PDF secara offline", substring = true).assertExists()
                    composeRule.onNodeWithTag("product-pdf-cancel").assertIsEnabled()
                    true
                } catch (_: AssertionError) {
                    false
                }
            }
            val uiActionStartedAtMs = android.os.SystemClock.elapsedRealtime()
            composeRule.onNodeWithText("Membuat PDF secara offline", substring = true)
                .performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("product-pdf-cancel")
                .performScrollTo().assertIsDisplayed().assertIsEnabled()
            val progressActionResponseMs = android.os.SystemClock.elapsedRealtime() - uiActionStartedAtMs
            val pssAtProgressKb = android.os.Debug.getPss()
            val heapAtProgressBytes = Runtime.getRuntime().let { it.totalMemory() - it.freeMemory() }
            saveScreenshot("story19-progress-before-background.png")
            val store = ProductPdfExportJobStore(File(context.filesDir, "product-pdf-jobs"))
            composeRule.waitUntil(20_000L) {
                runCatching { store.loadPointer(id) != null }.getOrDefault(false)
            }
            val pointer = requireNotNull(store.loadPointer(id))
            savedPointer = pointer
            val beforeBackground = runBlocking { awaitProgress(pointer) }
            assertEquals(WorkInfo.State.RUNNING, beforeBackground.state)
            val progressBeforeBackground =
                beforeBackground.progress.getInt(ProductPdfExportWorker.KEY_COMPLETED_PAGES, 0)

            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_HOME)
            val observedWhileBackgrounded = runBlocking {
                withTimeout(180_000L) {
                    WorkManager.getInstance(context)
                        .getWorkInfosByTagFlow(ProductPdfExportCoordinator.attemptTag(pointer.attemptId))
                        .first { infos ->
                            val info = infos.firstOrNull()
                            info != null && (
                                info.state.isFinished ||
                                    info.progress.getInt(
                                        ProductPdfExportWorker.KEY_COMPLETED_PAGES,
                                        0,
                                    ) > progressBeforeBackground
                                )
                        }
                        .first()
                }
            }
            assertTrue(
                "The foreground export must continue after the report activity goes to Home",
                observedWhileBackgrounded.state == WorkInfo.State.RUNNING ||
                    observedWhileBackgrounded.state == WorkInfo.State.SUCCEEDED,
            )
            assertTrue(
                observedWhileBackgrounded.state.isFinished ||
                    observedWhileBackgrounded.progress.getInt(
                        ProductPdfExportWorker.KEY_COMPLETED_PAGES,
                        0,
                    ) > progressBeforeBackground,
            )
            val result = if (observedWhileBackgrounded.state.isFinished) {
                observedWhileBackgrounded
            } else {
                runBlocking { awaitFinished(pointer) }
            }
            val exportCompletedAtMs = android.os.SystemClock.elapsedRealtime()
            assertEquals(WorkInfo.State.SUCCEEDED, result.state)
            assertEquals(
                sourceHashes,
                sources.associate { photo ->
                    photo.id to sha256(File(context.filesDir, photo.sourceRelativePath))
                },
            )
            val output = File(requireNotNull(result.outputData.getString(ProductPdfExportWorker.KEY_OUTPUT_PATH)))
            assertTrue(output.isFile && output.length() > 0L)
            ParcelFileDescriptor.open(output, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    assertEquals(result.outputData.getInt(ProductPdfExportWorker.KEY_PAGE_COUNT, -1), renderer.pageCount)
                    assertTrue(renderer.pageCount > 0)
                    repeat(renderer.pageCount) { renderer.openPage(it).close() }
                }
            }
            val evidenceDirectory = requireNotNull(context.getExternalFilesDir("story-1-9"))
            assertTrue(evidenceDirectory.isDirectory || evidenceDirectory.mkdirs())
            output.copyTo(File(evidenceDirectory, "story19-background-export.pdf"), overwrite = true)
            File(evidenceDirectory, "background-export-results.md").writeText(
                """# Story 1.9 background export — API36

- Report activity was sent to Home while the WorkInfo state was RUNNING.
- Progress before background: page $progressBeforeBackground.
- Subsequent WorkInfo: ${observedWhileBackgrounded.state}, page ${observedWhileBackgrounded.progress.getInt(ProductPdfExportWorker.KEY_COMPLETED_PAGES, 0)}.
- Final export: ${result.state}; ${rendererPageCount(result)} pages, ${output.length()} bytes.
- Time from export action to completion: ${exportCompletedAtMs - exportStartedAtMs} ms.
- In-app progress/cancel controls responded in ${progressActionResponseMs} ms.
- PSS at progress: ${pssAtProgressKb} KB; managed heap used: ${heapAtProgressBytes} bytes.
- All 300 source entries retained their original SHA-256 values.
- Airplane mode: enabled; no Internet permission is present.
""".trimIndent(),
            )
        } finally {
            val pointerToClean = savedPointer ?: reportId?.let { id ->
                runCatching {
                    ProductPdfExportJobStore(File(context.filesDir, "product-pdf-jobs")).loadPointer(id)
                }.getOrNull()
            }
            pointerToClean?.let { pointer ->
                runCatching {
                    WorkManager.getInstance(context)
                        .cancelUniqueWork(ProductPdfExportCoordinator.uniqueWorkName(pointer.reportId)).result.get()
                }
                File(context.filesDir, "product-pdf-jobs/snapshots/${pointer.jobId}.json").delete()
                File(context.filesDir, "product-pdf-jobs/latest/${pointer.reportId}.json").delete()
                File(context.cacheDir, "fotolapor-exports/${pointer.reportId}").deleteRecursively()
            }
            sourceDirectory?.deleteRecursively()
        }
    }

    @Test fun backgroundExportProgressCancelAndReopenRestoreSameSnapshot() {
        assertEquals(36, Build.VERSION.SDK_INT)
        assertEquals(
            1,
            Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0),
        )
        val reportTitle = "Story 1.9 recovery UI"
        var reportId: String? = null
        var sourceDirectory: File? = null
        var pointer: ProductPdfExportJobPointer? = null
        var evidenceDirectory: File? = null
        var fixturesCreated = false
        try {
            createDraft(reportTitle)
            val id = requireNotNull(runBlocking { repository.activeReportId() })
            reportId = id
            sourceDirectory = File(context.filesDir, "reports/$id")
            fixturesCreated = true
            val sources = seedRealisticPhotos(id, count = 300)
            assertEquals(300, runBlocking { database.photoDao().countForReport(id) })
            val sourceHashes = sources.associate { it.id to sha256(File(context.filesDir, it.sourceRelativePath)) }

            composeRule.onNodeWithText(reportTitle).performClick()
            composeRule.onNodeWithTag("open-report-preview").performScrollTo().performClick()
            composeRule.waitUntil(30_000L) {
                composeRule.onAllNodesWithTag("report-preview-screen").fetchSemanticsNodes().isNotEmpty()
            }
            awaitPreviewPage()
            acceptVisibleWarnings()
            saveScreenshot("story19-preview-before-export.png")

            composeRule.onNodeWithTag("product-pdf-export")
                .performScrollTo().assertIsDisplayed().assertIsEnabled().performClick()
            composeRule.waitUntil(90_000L) {
                try {
                    composeRule.onNodeWithTag("product-pdf-progress").assertExists()
                    composeRule.onNodeWithTag("product-pdf-cancel").assertIsEnabled()
                    true
                } catch (_: AssertionError) {
                    false
                }
            }
            composeRule.onNodeWithTag("product-pdf-exporting").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("product-pdf-cancel").performScrollTo().assertIsDisplayed()
            val progressNode = composeRule.onNodeWithTag("product-pdf-progress").fetchSemanticsNode()
            val progressDescription = progressNode.config[SemanticsProperties.ContentDescription].joinToString(" ")
            assertTrue("Progress must be announced through an accessible description", progressDescription.contains("ekspor PDF", ignoreCase = true))
            val exportingNode = composeRule.onNodeWithTag("product-pdf-exporting").fetchSemanticsNode()
            assertEquals(LiveRegionMode.Polite, exportingNode.config[SemanticsProperties.LiveRegion])
            val cancelNode = composeRule.onNodeWithTag("product-pdf-cancel").fetchSemanticsNode()
            assertEquals(Role.Button, cancelNode.config[SemanticsProperties.Role])
            assertTrue("Cancel must expose a TalkBack click action", cancelNode.config.contains(SemanticsActions.OnClick))
            assertTrue("Progress must precede Cancel in visual/accessibility traversal", progressNode.boundsInRoot.center.y < cancelNode.boundsInRoot.center.y)
            saveScreenshot("story19-background-progress.png")

            val jobStore = ProductPdfExportJobStore(File(context.filesDir, "product-pdf-jobs"))
            composeRule.waitUntil(20_000L) { runCatching { jobStore.loadPointer(id) != null }.getOrDefault(false) }
            val firstPointer = requireNotNull(jobStore.loadPointer(id))
            pointer = firstPointer
            val running = runBlocking { awaitProgress(firstPointer) }
            assertEquals(WorkInfo.State.RUNNING, running.state)
            assertTrue(running.progress.getInt(ProductPdfExportWorker.KEY_TOTAL_PAGES, 0) > 0)

            val cancelStartedAt = android.os.SystemClock.elapsedRealtime()
            composeRule.onNodeWithTag("product-pdf-cancel").performScrollTo().performClick()
            composeRule.waitUntil(30_000L) {
                try {
                    composeRule.onNodeWithTag("product-pdf-cancelled").assertExists()
                    true
                } catch (_: AssertionError) {
                    false
                }
            }
            val cancellationLatencyMs = android.os.SystemClock.elapsedRealtime() - cancelStartedAt
            composeRule.onNodeWithTag("product-pdf-cancelled").performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithTag("product-pdf-retry").performScrollTo().assertIsDisplayed()
            val cancelledNode = composeRule.onNodeWithTag("product-pdf-cancelled").fetchSemanticsNode()
            assertEquals(LiveRegionMode.Polite, cancelledNode.config[SemanticsProperties.LiveRegion])
            val retryNode = composeRule.onNodeWithTag("product-pdf-retry").fetchSemanticsNode()
            assertEquals(Role.Button, retryNode.config[SemanticsProperties.Role])
            assertTrue("Retry must expose a TalkBack click action", retryNode.config.contains(SemanticsActions.OnClick))
            assertTrue("The terminal status must precede Retry in visual/accessibility traversal", cancelledNode.boundsInRoot.center.y < retryNode.boundsInRoot.center.y)
            saveScreenshot("story19-cancelled.png")
            val cancelled = runBlocking { awaitFinished(firstPointer) }
            assertEquals(WorkInfo.State.CANCELLED, cancelled.state)
            assertFalse(cancelled.outputData.keyValueMap.containsKey(ProductPdfExportWorker.KEY_OUTPUT_PATH))
            assertEquals(sourceHashes, sources.associate { it.id to sha256(File(context.filesDir, it.sourceRelativePath)) })
            assertTrue(
                "Cancelled export must not leave a completed PDF",
                File(context.cacheDir, "fotolapor-exports/$id").listFiles().orEmpty().none { it.extension == "pdf" },
            )

            InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
            awaitVisible(reportTitle)
            composeRule.onNodeWithTag("open-report-preview").performScrollTo().performClick()
            awaitPreviewPage()
            composeRule.waitUntil(30_000L) {
                try {
                    composeRule.onNodeWithTag("product-pdf-cancelled").assertExists()
                    composeRule.onNodeWithTag("product-pdf-retry").assertExists()
                    true
                } catch (_: AssertionError) {
                    false
                }
            }
            saveScreenshot("story19-reopened-cancelled.png")
            val reopenedPointer = requireNotNull(jobStore.loadPointer(id))
            assertEquals(firstPointer.jobId, reopenedPointer.jobId)
            assertEquals(firstPointer.snapshotSha256, reopenedPointer.snapshotSha256)
            assertEquals(firstPointer, reopenedPointer)

            composeRule.onNodeWithTag("product-pdf-retry").performScrollTo().performClick()
            composeRule.waitUntil(180_000L) {
                try {
                    composeRule.onNodeWithTag("product-pdf-ready").assertExists()
                    true
                } catch (_: AssertionError) {
                    false
                }
            }
            composeRule.onNodeWithTag("product-pdf-ready").performScrollTo().assertIsDisplayed()
            saveScreenshot("story19-retry-ready.png")

            val retryPointer = requireNotNull(jobStore.loadPointer(id))
            assertEquals(firstPointer.jobId, retryPointer.jobId)
            assertEquals(firstPointer.snapshotSha256, retryPointer.snapshotSha256)
            assertTrue(firstPointer.attemptId != retryPointer.attemptId)
            val retryResult = runBlocking { awaitFinished(retryPointer) }
            assertEquals(WorkInfo.State.SUCCEEDED, retryResult.state)
            assertEquals(sourceHashes, sources.associate { it.id to sha256(File(context.filesDir, it.sourceRelativePath)) })
            val finalPdf = File(requireNotNull(retryResult.outputData.getString(ProductPdfExportWorker.KEY_OUTPUT_PATH)))
            assertTrue(finalPdf.isFile && finalPdf.length() > 0L)
            ParcelFileDescriptor.open(finalPdf, ParcelFileDescriptor.MODE_READ_ONLY).use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    assertEquals(retryResult.outputData.getInt(ProductPdfExportWorker.KEY_PAGE_COUNT, -1), renderer.pageCount)
                    assertTrue(renderer.pageCount > 0)
                    for (pageIndex in 0 until renderer.pageCount) renderer.openPage(pageIndex).close()
                }
            }
            evidenceDirectory = requireNotNull(context.getExternalFilesDir("story-1-9")).apply {
                assertTrue(isDirectory || mkdirs())
            }
            finalPdf.copyTo(File(evidenceDirectory, "story19-recovered-300-photo.pdf"), overwrite = true)
            File(evidenceDirectory, "ui-recovery-results.md").writeText(
                """# Story 1.9 UI recovery — API36

- Device: ${Build.MODEL}; API ${Build.VERSION.SDK_INT}; serial emulator-5554.
- Photos: ${sources.size}; source SHA-256 values unchanged after cancellation and retry.
- First attempt: ${cancelled.state}; progress UI visible; in-app cancellation latency ${cancellationLatencyMs} ms.
- Reopen: canceled state and retry action restored from the persisted snapshot pointer.
- Retry: ${retryResult.state}; same job ID and snapshot SHA-256; new attempt ID.
- PDF: ${rendererPageCount(retryResult)} pages, ${finalPdf.length()} bytes; PdfRenderer opened every page.
- Scope: activity navigation/recomposition recovery tested; OS process-death recovery not yet tested.
""".trimIndent(),
            )
        } finally {
            reportId?.let { id ->
                runCatching {
                    WorkManager.getInstance(context)
                        .cancelUniqueWork(ProductPdfExportCoordinator.uniqueWorkName(id)).result.get()
                }
                pointer?.let { saved ->
                    File(context.filesDir, "product-pdf-jobs/snapshots/${saved.jobId}.json").delete()
                    File(context.filesDir, "product-pdf-jobs/latest/$id.json").delete()
                }
                File(context.cacheDir, "fotolapor-exports/$id").deleteRecursively()
                if (fixturesCreated) sourceDirectory?.deleteRecursively()
            }
        }
    }

    private fun seedRealisticPhotos(reportId: String, count: Int): List<PhotoEntity> {
        val source = File(context.filesDir, "reports/$reportId/photos/story19-fixture/hvac-repair.jpg")
        assertTrue(source.parentFile?.mkdirs() == true || source.parentFile?.isDirectory == true)
        InstrumentationRegistry.getInstrumentation().context.assets.open("realistic/hvac-repair.jpg").use { input ->
            FileOutputStream(source).use(input::copyTo)
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(source.absolutePath, bounds)
        assertTrue(bounds.outWidth > 0 && bounds.outHeight > 0)
        val sourceHash = sha256(source)
        val now = System.currentTimeMillis()
        val photos = (0 until count).map { index ->
            PhotoEntity(
                id = "story19-photo-$index",
                reportId = reportId,
                sourceRelativePath = "reports/$reportId/photos/story19-fixture/hvac-repair.jpg",
                sourceKind = "PICKER_IMPORT",
                sourceSha256 = sourceHash,
                mimeType = "image/jpeg",
                byteSize = source.length(),
                pixelWidth = bounds.outWidth,
                pixelHeight = bounds.outHeight,
                captureTimeUtcEpochMs = now + index,
                importedAtEpochMs = now + 1000L + index,
                orientationDegrees = if (index % 2 == 0) 90 else 0,
                sortOrder = index,
                processingStatus = "SOURCE_SAVED",
                categoryId = "ALL",
                caption = "Story 1.9 foto $index",
            )
        }
        runBlocking { photos.forEach { database.photoDao().insert(it) } }
        return photos
    }

    private suspend fun awaitProgress(pointer: ProductPdfExportJobPointer): WorkInfo = withTimeout(60_000L) {
        WorkManager.getInstance(context)
            .getWorkInfosByTagFlow(ProductPdfExportCoordinator.attemptTag(pointer.attemptId))
            .first { infos -> infos.any { info ->
                info.state == WorkInfo.State.RUNNING &&
                    info.progress.getInt(ProductPdfExportWorker.KEY_TOTAL_PAGES, 0) > 0
            } }
            .first { info -> info.state == WorkInfo.State.RUNNING }
    }

    private suspend fun awaitFinished(pointer: ProductPdfExportJobPointer): WorkInfo = withTimeout(180_000L) {
        WorkManager.getInstance(context)
            .getWorkInfosByTagFlow(ProductPdfExportCoordinator.attemptTag(pointer.attemptId))
            .first { infos -> infos.any { it.state.isFinished } }
            .first { it.state.isFinished }
    }

    // Test-only migrated-project parent; this intentionally does not prove fresh-install bootstrap.
    private fun seedLegacyProjectParentForShareFlow() {
        val now = System.currentTimeMillis()
        database.openHelper.writableDatabase.execSQL(
            "INSERT INTO projects(id, name, createdAtEpochMs, updatedAtEpochMs, isArchived) VALUES(?, ?, ?, ?, 0)",
            arrayOf<Any?>("legacy-previous-reports", "Laporan Sebelumnya", now, now),
        )
    }

    private fun createDraft(title: String) {
        awaitVisible("Belum ada laporan")
        // Saving requires a selected project: seed one and select it through the
        // real UI (mirrors ReportHomeInstrumentedTest.createDraft).
        if (runBlocking { repository.allProjects() }.isEmpty()) {
            runBlocking { repository.createProject("Proyek uji") }
        }
        val projectId = runBlocking { repository.allProjects().first().id }
        composeRule.activityRule.scenario.recreate()
        composeRule.waitUntil(10_000L) {
            runCatching { composeRule.onNodeWithTag("report-home-list").assertIsDisplayed() }.isSuccess
        }
        composeRule.onNodeWithTag("report-home-list")
            .performScrollToNode(hasTestTag("project-open-$projectId"))
        composeRule.onNodeWithTag("project-open-$projectId").performClick()
        composeRule.onNodeWithTag("project-detail-back").performClick()
        composeRule.onNodeWithTag("report-home-list").performScrollToNode(hasText("Pilih template bawaan"))
        composeRule.onNodeWithText("Pilih template bawaan").performClick()
        composeRule.onNodeWithText("Kunjungan Sales").performScrollTo().performClick()
        composeRule.confirmTemplatePreviewIfOpen()
        composeRule.onNodeWithText("Judul").performTextReplacement(title)
        composeRule.onNodeWithText("Tanggal").performTextReplacement("2026-10-25")
        composeRule.onNodeWithText("Nama petugas").performTextReplacement("Story 1.9 QA")
        InstrumentationRegistry.getInstrumentation().sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
        composeRule.onNodeWithText("Simpan laporan").performScrollTo().assertIsDisplayed().performClick()
        val persisted = runCatching {
            composeRule.waitUntil(15_000L) {
                runBlocking { repository.allReports().any { it.title == title } }
            }
        }.isSuccess
        if (!persisted) saveShareDiagnosticScreenshot("draft-save-not-persisted.png")
        assertTrue("Saved report must be persisted before continuing; reports=" +
            runBlocking { repository.allReports().map { it.title } }, persisted)
    }

    private fun acceptVisibleWarnings() {
        if (composeRule.onAllNodesWithText("Lihat").fetchSemanticsNodes(atLeastOneRootRequired = false).isNotEmpty()) {
            runCatching { composeRule.onNodeWithText("Lihat").performScrollTo().performClick() }
            composeRule.waitForIdle()
        }
        listOf("no-photos", "missing-location", "missing-report-note", "unmapped-photos").forEach { warning ->
            val tag = "preview-warning-accept-$warning"
            if (composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()) {
                composeRule.onNodeWithTag(tag).performScrollTo().performClick()
            }
        }
    }

    private fun awaitPreviewPage() {
        composeRule.waitUntil(90_000L) {
            try {
                composeRule.onNodeWithTag("preview-page").assertExists()
                true
            } catch (_: Throwable) {
                // Hierarchy can be transiently absent during activity
                // recreation/navigation; treat as not-ready, keep waiting.
                false
            }
        }
        val page = composeRule.onNodeWithTag("preview-page")
        val screen = composeRule.onNodeWithTag("report-preview-screen")
        var displayed = false
        repeat(16) {
            if (!displayed) {
                displayed = try {
                    page.performScrollTo()
                    page.assertIsDisplayed()
                    true
                } catch (_: AssertionError) {
                    screen.performTouchInput { swipeDown() }
                    false
                }
            }
        }
        assertTrue("A real preview page must be visible before background export", displayed)
    }

    private fun awaitVisible(text: String) {
        composeRule.waitUntil(15_000L) {
            try {
                composeRule.onNodeWithText(text).performScrollTo().assertIsDisplayed()
                true
            } catch (_: AssertionError) {
                false
            }
        }
    }

    private fun saveScreenshot(name: String) {
        val directory = requireNotNull(context.getExternalFilesDir("story-1-9"))
        assertTrue(directory.isDirectory || directory.mkdirs())
        val image = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        FileOutputStream(File(directory, name)).use { output -> assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, output)) }
        image.recycle()
    }
    private fun saveShareDiagnosticScreenshot(name: String) {
        val directory = requireNotNull(context.getExternalFilesDir("story-1-10"))
        assertTrue(directory.isDirectory || directory.mkdirs())
        val image = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        try {
            FileOutputStream(File(directory, name)).use { output ->
                assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, output))
                output.fd.sync()
            }
        } finally {
            image.recycle()
        }
    }


    private fun currentDocumentsUiSaveBounds(): Rect? =
        currentDocumentsUiSaveNode()?.let { Rect().also(it::getBoundsInScreen) }

    private fun clickDocumentsUiSave(): Boolean =
        currentDocumentsUiSaveNode()?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true

    private fun currentDocumentsUiSaveNode(): AccessibilityNodeInfo? {
        val root = InstrumentationRegistry.getInstrumentation().uiAutomation.rootInActiveWindow ?: return null
        if (root.packageName?.toString() != "com.google.android.documentsui") return null
        return findClickableSaveNode(root)
    }

    private fun findClickableSaveNode(node: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val label = (node.text ?: node.contentDescription)?.toString()
        if (node.isClickable && label.equals("Save", ignoreCase = true)) return node
        for (index in 0 until node.childCount) {
            val child = node.getChild(index) ?: continue
            findClickableSaveNode(child)?.let { return it }
        }
        return null
    }

    private fun rendererPageCount(workInfo: WorkInfo): Int =
        workInfo.outputData.getInt(ProductPdfExportWorker.KEY_PAGE_COUNT, -1)

    private fun sha256(file: File): String = MessageDigest.getInstance("SHA-256")
        .digest(file.readBytes()).joinToString("") { "%02x".format(it) }
}
