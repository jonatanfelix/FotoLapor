package com.fotolapor.poc.report

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performScrollToIndex
import org.junit.rules.TestRule

/** Brings a built-in template into the lazy viewport through its category filter. */
internal fun <R : TestRule, A : ComponentActivity> AndroidComposeTestRule<R, A>.showBuiltInTemplate(
    templateTag: String,
) {
    val templateId = templateTag.removePrefix("select-builtin-template-")
    val categoryId = builtInTemplateTestCategory[templateId]
        ?: error("No category mapping for built-in template $templateId")
    onNodeWithTag("template-library-list").performScrollToIndex(0)
    onNodeWithTag("template-category-all").performClick()
    onNodeWithTag("template-category-$categoryId").performClick()
    waitUntil(10_000L) {
        runCatching {
            onNodeWithTag("template-library-list").performScrollToNode(hasTestTag(templateTag))
            onNodeWithTag(templateTag).assertIsDisplayed()
        }.isSuccess
    }
}

/** Opens the built-in or custom template's actual preview. */
internal fun <R : TestRule, A : ComponentActivity> AndroidComposeTestRule<R, A>.openTemplatePreview(
    templateTag: String,
) {
    if (templateTag.startsWith("select-builtin-template-")) {
        showBuiltInTemplate(templateTag)
    } else {
        onNodeWithTag("template-library-list").performScrollToNode(hasTestTag(templateTag))
        onNodeWithTag(templateTag).performScrollTo()
    }
    onNodeWithTag(templateTag).performClick()
}

/** Only the five reference categories expose chips; everything else lives under "Semua". */
private val builtInTemplateTestCategory = mapOf(
    "builtin.sales" to "sales",
    "builtin.ac" to "technician",
    "builtin.progress" to "project",
    "builtin.inspection" to "inspection",
    "builtin.cleaning" to "all",
    "builtin.maintenance" to "all",
    "builtin.installation" to "all",
    "builtin.general" to "all",
)

/** Follows the user-visible template path: preview first, then explicitly use it. */
internal fun <R : TestRule, A : ComponentActivity> AndroidComposeTestRule<R, A>.previewAndUseTemplate(
    templateTag: String,
) {
    openTemplatePreview(templateTag)
    waitUntil(10_000L) {
        runCatching {
            onNodeWithTag("saved-template-preview-use").assertIsDisplayed()
        }.isSuccess
    }
    onNodeWithTag("saved-template-preview-use").performClick()
}

internal fun <R : TestRule, A : ComponentActivity> AndroidComposeTestRule<R, A>.confirmTemplatePreviewIfOpen() {
    if (runCatching {
            onNodeWithTag("saved-template-preview-use").assertIsDisplayed()
        }.isSuccess
    ) {
        onNodeWithTag("saved-template-preview-use").performClick()
    }
}
