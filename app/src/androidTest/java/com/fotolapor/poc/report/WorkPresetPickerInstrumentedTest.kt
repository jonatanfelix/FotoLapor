package com.fotolapor.poc.report

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.report.data.*
import java.io.File
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Synthetic jobs only. Optional previews: pass -e workPresetEvidence 1 on a clean test AVD. */
@RunWith(AndroidJUnit4::class)
class WorkPresetPickerInstrumentedTest {
    @get:Rule val ui = createAndroidComposeRule<DocxTemplatePreviewTestActivity>()
    private val app = InstrumentationRegistry.getInstrumentation().targetContext
    private val token = UUID.randomUUID().toString()
    private val dbName = "work_picker_$token.db"
    private val db = ReportDatabase.open(app, dbName)
    private val repo = AutoLaporRepository(db)
    private val open = mutableStateOf(true)
    private val evidence = File(app.filesDir, "work-preset-evidence/$token")

    @After fun close() {
        ui.runOnUiThread { open.value = false }
        ui.waitForIdle()
        db.close()
        app.deleteDatabase(dbName)
    }

    private fun await(tag: String) = ui.waitUntil(30_000L) {
        runCatching { ui.onNodeWithTag(tag).assertIsDisplayed().assertIsEnabled() }.isSuccess
    }

    private fun tap(tag: String) {
        await(tag)
        ui.onNodeWithTag(tag).performClick()
    }

    private fun scroll(tag: String) {
        ui.onNodeWithTag(tag).performScrollTo().assertIsDisplayed()
    }

    private fun image(tag: String, name: String) {
        if (Build.VERSION.SDK_INT < 28 ||
            InstrumentationRegistry.getArguments().getString("workPresetEvidence") != "1") return
        check(evidence.isDirectory || evidence.mkdirs())
        val bitmap = ui.onNodeWithTag(tag).captureToImage().asAndroidBitmap()
        File(evidence, "$name.png").outputStream().use {
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    @Test fun everyBuiltInOpensItsRealStampAndDocumentBeforeSelection() {
        val selected = AtomicReference<String>()
        val sources = WorkWatermarks(runBlocking { repo.quickWorkStamp() }, WatermarkPresetStore(app).list())
        ui.setContent {
            MaterialTheme(colorScheme = lightColorScheme()) {
                TemplateWorkspaceTheme {
                    if (open.value) WorkPresetPicker(
                        AutoLaporState(), "general", {}, { selected.set(it.id) }, repository = repo,
                    )
                }
            }
        }
        WORK_PRESETS.forEachIndexed { index, preset ->
            await("work-catalog")
            ui.onNodeWithTag("work-catalog").performScrollToIndex(index)
            tap("auto-preset-" + preset.id)
            await("work-use-" + preset.id)
            ui.onNodeWithTag("work-title").assertTextEquals(preset.name)
            ui.onNodeWithTag("work-stages").assertTextEquals(preset.options.stages.values.joinToString(" → "))
            ui.onNodeWithTag("work-layout").assertTextContains(ReportDesignCatalog.grid(preset.options).label,
                substring = true)
            val stamp = requireNotNull(sources.preview(preset, AutoLaporProfileRow()))
            val overlay = "stamp-scene-ready-" + stamp.config.style.design.name.lowercase(Locale.ROOT)
            val page = "professional-example-" + preset.options.designId
            for ((kind, target) in listOf("watermark" to overlay, "page" to page)) {
                val node = ui.onNode(hasTestTag(target) and hasAnyAncestor(hasTestTag("work-detail")),
                    useUnmergedTree = true)
                ui.waitUntil(30_000L) { runCatching { node.assertExists() }.isSuccess }
                node.performScrollTo().assertIsDisplayed()
                image("work-detail", preset.id + "-" + kind)
            }
            scroll("work-fields")
            ui.onNodeWithTag("work-fields").assertTextEquals(preset.reportFields(AutoLaporProfileRow()))
            scroll("auto-copy-" + preset.id)
            if (index == 0) {
                scroll("work-full")
                tap("work-full")
                await("design-preview-page")
                tap("design-back")
            }
            tap("work-use-" + preset.id)
            assertEquals(preset.id, selected.get())
            tap("work-back")
        }
        runBlocking {
            assertNull(db.autoLaporDao().profile())
            assertTrue(db.autoLaporDao().presets().isEmpty())
            assertTrue(db.autoLaporDao().sessions().isEmpty())
            assertNull(db.reportDao().byId(QUICK_PHOTO_ID))
        }
    }

    @Test fun profileCopyAndPin() {
        val latest = AtomicReference(AutoLaporState())
        ui.setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                TemplateWorkspaceTheme {
                    if (open.value) {
                        val state by repo.state.collectAsState(initial = AutoLaporState())
                        SideEffect { latest.set(state) }
                        AutoLaporProfile(repo, state, onBack = { open.value = false })
                    }
                }
            }
        }
        await("auto-profile-list")
        ui.onNodeWithTag("auto-profile-save").assertIsNotEnabled()
        image("auto-profile-list", "profile-dark")
        ui.onNodeWithTag("auto-profile-list").performScrollToNode(hasTestTag("auto-company"))
        ui.onNodeWithTag("auto-company").performTextReplacement("Lokakarya")
        tap("auto-profile-save")
        ui.waitUntil(25_000L) { latest.get().profile.company == "Lokakarya" }
        ui.onNodeWithTag("auto-profile-list").performScrollToNode(hasTestTag("work-open-picker"))
        tap("work-open-picker")
        await("work-catalog")
        ui.onNodeWithTag("work-catalog").performScrollToIndex(WORK_PRESETS.indexOfFirst { it.id == "printer" })
        tap("auto-preset-printer")
        await("work-use-printer")
        scroll("auto-copy-printer")
        tap("auto-copy-printer")
        await("auto-preset-name")
        ui.onNodeWithTag("auto-preset-name").performTextReplacement("Bengkel sendiri")
        tap("auto-preset-save")
        ui.waitUntil(30_000L) { latest.get().presets.any { it.name == "Bengkel sendiri" } }
        val saved = latest.get().presets.single { it.name == "Bengkel sendiri" }
        val original = WORK_PRESETS.single { it.id == "printer" }
        assertNotEquals(original.id, saved.id)
        assertEquals(original.options, saved.options)
        assertEquals(original.watermarkId, saved.watermarkId)
        assertEquals(original.suggestions, saved.suggestions)
        await("work-saved")
        tap("work-use-" + saved.id)
        ui.waitUntil(25_000L) { latest.get().profile.defaultPresetId == saved.id }
        assertEquals(saved, latest.get().selected)
        ui.onNodeWithTag("auto-profile-list").performScrollToNode(hasTestTag("work-current"))
        ui.onNodeWithTag("work-current").assertTextEquals("Bengkel sendiri")
        image("auto-profile-list", "own-preset-dark")
        ui.onNodeWithTag("auto-profile-list").performScrollToNode(hasTestTag("work-follow-last"))
        tap("work-follow-last")
        ui.waitUntil(25_000L) { latest.get().profile.defaultPresetId.isEmpty() }
        assertEquals("general", latest.get().selected.id)
    }
}
