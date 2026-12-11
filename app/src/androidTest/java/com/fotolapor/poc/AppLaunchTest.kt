package com.fotolapor.poc

import android.graphics.Bitmap
import android.graphics.Color
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fotolapor.poc.docx.DocxImporter
import com.fotolapor.poc.docx.ImportException
import com.fotolapor.poc.docx.ImportErrorCode
import com.fotolapor.poc.docx.UnsupportedWordFeature
import com.fotolapor.poc.template.TemplateDocumentStore
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Before
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class AppLaunchTest {

    @Before fun cleanTemplateStore() {
        val store = TemplateDocumentStore(
            File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "templates"),
        )
        runBlocking { store.list().forEach { store.delete(it.id) } }
    }
    @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

    @Test fun importsReviewsConfirmsSaveAndReopensTheStoredTemplate() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val store = TemplateDocumentStore(File(context.filesDir, "templates"))
        val suffix = SystemClock.elapsedRealtime()
        val actualName = "FotoLapor Contoh QA $suffix"
        val actualRowTag = "saved-template-name-$actualName"
        val actualDeleteTag = "delete-template-name-$actualName"
        val evidenceDirectory = File(
            checkNotNull(context.getExternalFilesDir(null)),
            "gate2-template-review-${SystemClock.elapsedRealtime()}"
        ).apply { check(mkdirs()) }

        try {
            composeRule.onNodeWithText("FotoLapor").assertIsDisplayed()
            composeRule.onNodeWithText("Pilih file DOCX").assertIsDisplayed()
            composeRule.onNodeWithText("Gunakan contoh DOCX BMAD").performClick()
            waitForDisplayedText("Template tervalidasi")

            composeRule.onNodeWithTag("template-name").performScrollTo()
            composeRule.onNodeWithTag("template-name").performTextReplacement(actualName)
            composeRule.onNodeWithText("Simpan template").performScrollTo()
                .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.OnClick)
            composeRule.onNodeWithText("Simpan template?").assertIsDisplayed()
            captureScreenshot(instrumentation, evidenceDirectory, "after-save-request.png")
            assertTrue("No persistent record before explicit confirmation", store.list().none { it.name == actualName })

            composeRule.onNodeWithTag("confirm-save").performClick()
            composeRule.waitUntil(30_000) { store.list().any { it.name == actualName } }
            waitForDisplayedTag(actualRowTag)
            waitForDisplayedText("Template tersimpan secara lokal")
            waitForDisplayedText("Preview tata letak")
            composeRule.onNodeWithTag("layout-page-preview-0").performScrollTo().assertIsDisplayed()
            captureScreenshot(instrumentation, evidenceDirectory, "review-preview.png", requireRenderedContent = true)

            composeRule.activityRule.scenario.recreate()
            waitForDisplayedTag(actualRowTag)
            captureScreenshot(instrumentation, evidenceDirectory, "saved-after-reopen.png")

            waitForDisplayedTag(actualDeleteTag)
            composeRule.onNodeWithTag(actualDeleteTag).performClick()
            composeRule.onNodeWithText("Hapus template?").assertIsDisplayed()
            composeRule.onNodeWithText("Batal").performClick()
            waitForDisplayedTag(actualRowTag)
            composeRule.onNodeWithTag(actualDeleteTag).performScrollTo().performClick()
            composeRule.onNodeWithTag("confirm-delete").performClick()
            composeRule.waitUntil(30_000) { store.list().none { it.name == actualName } }
            waitForDisplayedText("Template “$actualName” dihapus dari FotoLapor")
            composeRule.waitForIdle()
            SystemClock.sleep(500)
            captureScreenshot(instrumentation, evidenceDirectory, "final-state.png")
        } finally {
            store.list().filter { it.name.startsWith("FotoLapor Contoh QA ") }
                .forEach { store.delete(it.id) }
            val logcat = instrumentation.uiAutomation.executeShellCommand(
                "logcat -d -t 2500 -s FotoLapor:* AndroidRuntime:E"
            )
            ParcelFileDescriptor.AutoCloseInputStream(logcat).use { input ->
                File(evidenceDirectory, "app-logcat.txt").outputStream().use(input::copyTo)
            }
        }
    }

    @Test fun saveAtThreeCustomTemplatesShowsManagementChoiceWithoutDeletingAny() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = TemplateDocumentStore(File(context.filesDir, "templates"))
        val existingIds = store.list().map { it.id }.toSet()
        val suffix = SystemClock.elapsedRealtime()
        val prefix = "FotoLapor Limit QA $suffix"
        val candidateName = "Template keempat $suffix"
        val addedIds = mutableListOf<String>()

        try {
            assertTrue("Template store cannot already exceed the free limit", existingIds.size <= 3)
            val sample = context.assets.open("FotoLapor-Contoh-Template.docx").use {
                DocxImporter().import(it)
            }
            while (store.list().size < 3) {
                addedIds += store.save("$prefix ${addedIds.size}", sample).id
            }
            val managedEntryTag = "saved-template-name-${store.list().last().name}"

            val expectedIds = existingIds + addedIds

            composeRule.activityRule.scenario.recreate()
            composeRule.onNodeWithText("Gunakan contoh DOCX BMAD").performClick()
            waitForDisplayedText("Template tervalidasi")
            composeRule.onNodeWithTag("template-name").performScrollTo()
            composeRule.onNodeWithTag("template-name").performTextReplacement(candidateName)
            composeRule.onNodeWithText("Simpan template").performScrollTo().performClick()

            composeRule.onNodeWithText("Batas template tercapai").assertIsDisplayed()
            composeRule.onNodeWithText("Kelola template").assertIsDisplayed()
            composeRule.onNodeWithText("tidak ada template yang dihapus otomatis.", substring = true)
                .assertIsDisplayed()
            assertTrue("The fourth template must not be persisted", store.list().none { it.name == candidateName })
            assertTrue("Existing and seeded templates must remain unchanged", store.list().map { it.id }.toSet() == expectedIds)

            val evidenceDirectory = File(
                checkNotNull(context.getExternalFilesDir(null)),
                "gate2-template-limit-$suffix"
            ).apply { check(mkdirs()) }
            captureScreenshot(
                InstrumentationRegistry.getInstrumentation(),
                evidenceDirectory,
                "template-limit-dialog.png"
            )

            composeRule.onNodeWithText("Batal").performClick()
            waitForDisplayedText("Preview tata letak")
            assertTrue("Closing the limit dialog must not alter saved templates", store.list().map { it.id }.toSet() == expectedIds)
            composeRule.onNodeWithText("Simpan template").performScrollTo().performClick()
            composeRule.onNodeWithText("Batas template tercapai").assertIsDisplayed()
            composeRule.onNodeWithText("Kelola template").performClick()
            composeRule.onAllNodesWithTag(managedEntryTag).onFirst().assertIsDisplayed()
            captureScreenshot(
                InstrumentationRegistry.getInstrumentation(),
                evidenceDirectory,
                "template-list-after-manage.png"
            )
            assertTrue("Managing templates must not change the saved set", store.list().map { it.id }.toSet() == expectedIds)
        } finally {
            addedIds.forEach(store::delete)
        }
    }

    @Test fun explainsUnsupportedWordFeaturesInTheImportScreen() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val evidenceDirectory = File(
            checkNotNull(context.getExternalFilesDir(null)),
            "gate2-docx-n05-${SystemClock.elapsedRealtime()}"
        ).apply { check(mkdirs()) }
        val source = instrumentation.context.assets.open("FotoLapor-Contoh-Template.docx").use { it.readBytes() }
        val cases = listOf(
            UnsupportedWordFeature.TEXT_BOX to """<w:p><w:r><w:drawing><wp:inline><w:txbxContent><w:p><w:r><w:t>Isi kotak</w:t></w:r></w:p></w:txbxContent></wp:inline></w:drawing></w:r></w:p>""",
            UnsupportedWordFeature.FLOATING_IMAGE to """<w:p><w:r><w:drawing><wp:anchor><wp:extent cx="100" cy="100"/></wp:anchor></w:drawing></w:r></w:p>""",
            UnsupportedWordFeature.NESTED_TABLE to """<w:tbl><w:tr><w:tc><w:p><w:r><w:t>Utama</w:t></w:r></w:p><w:tbl><w:tr><w:tc><w:p><w:r><w:t>Dalam</w:t></w:r></w:p></w:tc></w:tr></w:tbl></w:tc></w:tr></w:tbl>""",
            UnsupportedWordFeature.MULTIPLE_SECTIONS to """<w:p><w:pPr><w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="720" w:right="720" w:bottom="840" w:left="720"/></w:sectPr></w:pPr></w:p><w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="720" w:right="720" w:bottom="840" w:left="720"/></w:sectPr>"""
        )
        val handler = MainActivity::class.java
            .getDeclaredMethod("finishImportFailure", Exception::class.java)
            .apply { isAccessible = true }
        try {
            cases.forEachIndexed { index, (feature, body) ->
                val document = """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main" xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"><w:body>$body<w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="720" w:right="720" w:bottom="840" w:left="720"/></w:sectPr></w:body></w:document>"""
                val candidate = replaceDocxPart(source, "word/document.xml", document.toByteArray(Charsets.UTF_8))
                val error = runCatching { DocxImporter().import(candidate) }.exceptionOrNull()
                assertTrue("$feature must be rejected by the real importer: $error", error is ImportException)
                val importError = error as ImportException
                assertTrue("$feature must retain UNSUPPORTED_ELEMENT classification", importError.code == ImportErrorCode.UNSUPPORTED_ELEMENT)
                assertTrue("$feature must be identified precisely", importError.unsupportedFeature == feature)
                handler.invoke(composeRule.activity, error)

                val expected = when (feature) {
                    UnsupportedWordFeature.TEXT_BOX -> "Fitur kotak teks belum didukung. Hapus elemen ini di Word atau ganti dengan teks biasa, lalu impor ulang."
                    UnsupportedWordFeature.FLOATING_IMAGE -> "Fitur gambar mengambang belum didukung. Ubah menjadi gambar sebaris di Word, lalu impor ulang."
                    UnsupportedWordFeature.NESTED_TABLE -> "Fitur tabel bertingkat belum didukung. Pindahkan isi ke tabel biasa di Word, lalu impor ulang."
                    UnsupportedWordFeature.MULTIPLE_SECTIONS -> "Dokumen dengan beberapa bagian belum didukung. Gunakan satu bagian halaman di Word, lalu impor ulang."
                }
                composeRule.waitForIdle()
                if (index == 0) captureScreenshot(instrumentation, evidenceDirectory, "unsupported-feature.png")
                composeRule.onNodeWithText(expected, substring = true).assertIsDisplayed()
            }
        } finally {
            val logcat = instrumentation.uiAutomation.executeShellCommand(
                "logcat -d -t 2500 -s FotoLapor:* AndroidRuntime:E"
            )
            ParcelFileDescriptor.AutoCloseInputStream(logcat).use { input ->
                File(evidenceDirectory, "app-logcat.txt").outputStream().use(input::copyTo)
            }
        }
    }

    private fun replaceDocxPart(packageBytes: ByteArray, name: String, replacement: ByteArray): ByteArray {
        val output = java.io.ByteArrayOutputStream()
        var found = false
        java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(packageBytes)).use { input ->
            java.util.zip.ZipOutputStream(output).use { zip ->
                while (true) {
                    val entry = input.nextEntry ?: break
                    val bytes = input.readBytes()
                    zip.putNextEntry(java.util.zip.ZipEntry(entry.name))
                    if (entry.name == name) {
                        check(!found) { "DOCX fixture contains duplicate part: $name" }
                        found = true
                        zip.write(replacement)
                    } else {
                        zip.write(bytes)
                    }
                    zip.closeEntry()
                }
            }
        }
        check(found) { "DOCX fixture is missing part: $name" }
        return output.toByteArray()
    }

    private fun waitForDisplayedText(text: String) {
        composeRule.waitUntil(30_000) {
            try {
                composeRule.onNodeWithText(text, substring = true).performScrollTo().assertIsDisplayed()
                true
            } catch (_: AssertionError) {
                false
            }
        }
    }

    private fun waitForDisplayedTag(tag: String) {
        composeRule.waitUntil(30_000) {
            try {
                composeRule.onNodeWithTag(tag).performScrollTo().assertIsDisplayed()
                true
            } catch (_: AssertionError) {
                false
            }
        }
    }


    /**
     * API36 AVDs intermittently return null from UiAutomation.takeScreenshot; PixelCopy on the
     * activity window is the reliable fallback and produces the same pixels for evidence.
     */
    private fun captureWindowBitmap(): Bitmap {
        val activity = composeRule.activity
        val latch = java.util.concurrent.CountDownLatch(1)
        var bitmap: Bitmap? = null
        activity.runOnUiThread {
            val window = activity.window
            val decor = window.decorView
            if (decor.width > 0 && decor.height > 0) {
                val target = Bitmap.createBitmap(decor.width, decor.height, Bitmap.Config.ARGB_8888)
                android.view.PixelCopy.request(
                    window,
                    target,
                    { result ->
                        if (result == android.view.PixelCopy.SUCCESS) bitmap = target else target.recycle()
                        latch.countDown()
                    },
                    android.os.Handler(android.os.Looper.getMainLooper()),
                )
            } else {
                latch.countDown()
            }
        }
        latch.await(10, java.util.concurrent.TimeUnit.SECONDS)
        return checkNotNull(bitmap) { "Evidence screenshot capture failed through UiAutomation and PixelCopy" }
    }

    private fun captureScreenshot(
        instrumentation: android.app.Instrumentation,
        directory: File,
        name: String,
        requireRenderedContent: Boolean = false
    ) {
        val screenshot = instrumentation.uiAutomation.takeScreenshot() ?: captureWindowBitmap()
        try {
            File(directory, name).outputStream().use { output ->
                assertTrue(screenshot.compress(Bitmap.CompressFormat.PNG, 100, output))
            }
            if (requireRenderedContent) {
                val pixels = IntArray(screenshot.width)
                var darkPixels = 0
                for (y in 100 until screenshot.height - 150) {
                    screenshot.getPixels(pixels, 0, screenshot.width, 0, y, screenshot.width, 1)
                    for (pixel in pixels) {
                        if (Color.red(pixel) < 100 && Color.green(pixel) < 100 && Color.blue(pixel) < 100) {
                            darkPixels++
                        }
                    }
                }
                assertTrue("Layout preview must render visible text and photo slots; darkPixels=$darkPixels", darkPixels > 100)
            }
        } finally {
            screenshot.recycle()
        }
    }
}
