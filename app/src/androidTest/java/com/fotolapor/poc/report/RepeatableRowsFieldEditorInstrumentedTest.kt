package com.fotolapor.poc.report

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fotolapor.poc.docx.ReportFieldType
import com.fotolapor.poc.docx.TemplateFieldDefinition
import com.fotolapor.poc.docx.TemplateFieldOption
import com.fotolapor.poc.report.data.ReportFieldValueCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class RepeatableRowsFieldEditorInstrumentedTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<DocxTemplatePreviewTestActivity>()
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val field = TemplateFieldDefinition(
        fieldId = "work-items",
        type = ReportFieldType.REPEATABLE_ROW,
        label = "Detail pekerjaan",
        required = true,
        options = listOf(
            TemplateFieldOption("item", "Pekerjaan"),
            TemplateFieldOption("status", "Status"),
        ),
    )

    @Test
    fun lockedTableAllowsEditingOneInitialBlankRowWithoutOfferingAddRow() {
        val locked = field.copy(table = com.fotolapor.poc.docx.RepeatableTableSettings(
            allowReportAddRows = false,
            sampleRows = listOf(mapOf("item" to "Only a sample")),
        ))
        val value = mutableStateOf("")
        composeRule.setContent {
            TemplateWorkspaceTheme {
                RepeatableRowsFieldEditor(locked, value.value, true, "locked") { value.value = it }
            }
        }

        composeRule.onNodeWithTag("locked-add-row").assertDoesNotExist()
        composeRule.onNodeWithTag("locked-cell-0-0").performTextInput("Entered")
        assertEquals(listOf(listOf("Entered", "")), ReportFieldValueCodec.parseRepeatableRows(locked, value.value))
    }

    @Test
    fun rowsCanBeAddedEditedAndRemovedWithoutLosingRemainingValues() {
        assertTrue(
            "UI evidence export is restricted to the API36 Android emulator",
            Build.VERSION.SDK_INT == 36 && Build.MODEL.startsWith("sdk_gphone64"),
        )
        val value = mutableStateOf("[]")
        composeRule.setContent {
            TemplateWorkspaceTheme {
                RepeatableRowsFieldEditor(
                    field = field,
                    value = value.value,
                    enabled = true,
                    tagPrefix = "rows-ui",
                    onValueChange = { value.value = it },
                )
            }
        }

        composeRule.onNodeWithTag("rows-ui-add-row").assertIsDisplayed().performClick()
        composeRule.onNodeWithTag("rows-ui-cell-0-0").performTextInput("Ganti filter")
        composeRule.onNodeWithTag("rows-ui-cell-0-1").performTextInput("Selesai")
        composeRule.onNodeWithTag("rows-ui-add-row").performClick()
        composeRule.onNodeWithTag("rows-ui-cell-1-0").performTextInput("Ukur tekanan")
        composeRule.onNodeWithTag("rows-ui-cell-1-1").performTextInput("Normal")

        assertEquals(
            listOf(listOf("Ganti filter", "Selesai"), listOf("Ukur tekanan", "Normal")),
            ReportFieldValueCodec.parseRepeatableRows(field, value.value),
        )
        composeRule.onNodeWithTag("rows-ui-remove-row-0").performClick()
        assertEquals(
            listOf(listOf("Ukur tekanan", "Normal")),
            ReportFieldValueCodec.parseRepeatableRows(field, value.value),
        )
        composeRule.onNodeWithTag("rows-ui-row-0").assertIsDisplayed()
        saveEditorScreenshot()
    }

    private fun saveEditorScreenshot() {
        val bitmap = composeRule.onRoot().captureToImage().asAndroidBitmap()
        try {
            val output = File(context.cacheDir, "repeatable-rows-editor.png")
            output.outputStream().use { stream ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream))
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "repeatable-rows-editor.png")
                put(MediaStore.MediaColumns.MIME_TYPE, "image/png")
                put(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    "${Environment.DIRECTORY_DOWNLOADS}/FotoLapor-V3",
                )
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = requireNotNull(
                context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values),
            ) { "Unable to create editor screenshot evidence" }
            try {
                context.contentResolver.openOutputStream(uri, "w").use { destination ->
                    requireNotNull(destination) { "Unable to open editor screenshot evidence" }
                    output.inputStream().use { input -> input.copyTo(destination) }
                }
                assertEquals(
                    1,
                    context.contentResolver.update(
                        uri,
                        ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                        null,
                        null,
                    ),
                )
            } catch (failure: Throwable) {
                context.contentResolver.delete(uri, null, null)
                throw failure
            }
        } finally {
            bitmap.recycle()
        }
    }
}
