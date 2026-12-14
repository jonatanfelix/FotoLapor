package com.fotolapor.poc.report

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.TemplatePagePreviewRenderer
import com.fotolapor.poc.layout.LayoutPage
import kotlin.math.roundToInt

/** Render the plan itself, not a scaled screenshot. This is also the non-interactive thumbnail. */
@Composable
internal fun RenderedDocumentPage(
    page: LayoutPage,
    images: Map<String, Bitmap>,
    photos: Map<String, Bitmap>,
    index: Int,
    count: Int,
    description: String,
    modifier: Modifier,
    viewport: DocumentViewport = DocumentViewport(),
) {
    Canvas(
        modifier.clipToBounds().semantics {
            role = Role.Image
            contentDescription = description
        },
    ) {
        val scale = minOf(size.width / page.widthPoints, size.height / page.heightPoints) * viewport.zoom
        drawIntoCanvas { target ->
            val canvas = target.nativeCanvas
            val save = canvas.save()
            try {
                canvas.translate(
                    (size.width - page.widthPoints * scale) / 2 + viewport.x,
                    (size.height - page.heightPoints * scale) / 2 + viewport.y,
                )
                TemplatePagePreviewRenderer.draw(canvas, page, scale, scale, images, photos, index, count)
            } finally {
                canvas.restoreToCount(save)
            }
        }
    }
}

/** Shared full-page controls. Only the parent chooses between example and actual report assets. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DocumentPageViewport(
    page: LayoutPage,
    images: Map<String, Bitmap>,
    photos: Map<String, Bitmap>,
    index: Int,
    count: Int,
    onPage: (Int) -> Unit,
    description: String,
    tag: String,
    modifier: Modifier = Modifier,
) {
    var bounds by remember { mutableStateOf(IntSize.Zero) }
    var view by remember(page, index) { mutableStateOf(DocumentViewport()) }
    fun adjust(factor: Float, focus: Offset? = null, pan: Offset = Offset.Zero) {
        view = view.change(
            bounds.width.toFloat(), bounds.height.toFloat(), page.widthPoints / page.heightPoints, factor,
            focus?.let { it.x - bounds.width / 2f } ?: 0f, focus?.let { it.y - bounds.height / 2f } ?: 0f,
            pan.x, pan.y,
        )
    }
    Column(modifier) {
        RenderedDocumentPage(
            page, images, photos, index, count, description,
            Modifier.fillMaxWidth().weight(1f).background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .onSizeChanged {
                    // Large fonts can wrap the toolbar when the percentage changes.
                    // Re-centre only the newly exposed axes; never undo the user's zoom.
                    bounds = it
                    view = view.change(it.width.toFloat(), it.height.toFloat(), page.widthPoints / page.heightPoints, 1f)
                }.testTag("$tag-page")
                .pointerInput(page, index, bounds) {
                    detectTapGestures(onDoubleTap = { point ->
                        if (view.zoom > 1f) view = DocumentViewport() else adjust(2f, point)
                    })
                }
                .pointerInput(page, index, bounds) {
                    detectTransformGestures { focus, pan, factor, _ -> adjust(factor, focus, pan) }
                },
            view,
        )
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { onPage(index - 1) }, enabled = index > 0,
                    modifier = Modifier.size(48.dp).testTag("$tag-previous"),
                ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Halaman sebelumnya") }
                Text(
                    "${index + 1}/$count", style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.testTag("$tag-page-indicator").semantics {
                        liveRegion = LiveRegionMode.Polite
                        contentDescription = "Halaman ${index + 1} dari $count"
                    },
                )
                IconButton(
                    onClick = { onPage(index + 1) }, enabled = index + 1 < count,
                    modifier = Modifier.size(48.dp).testTag("$tag-next"),
                ) { Icon(Icons.AutoMirrored.Filled.ArrowForward, "Halaman berikutnya") }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { adjust(1f / 1.5f) }, enabled = view.zoom > 1f,
                    modifier = Modifier.size(48.dp).testTag("$tag-zoom-out")
                        .semantics { contentDescription = "Perkecil halaman" },
                ) { Text("−", style = MaterialTheme.typography.titleLarge) }
                val percent = (view.zoom * 100).roundToInt()
                TextButton(
                    onClick = { view = DocumentViewport() }, contentPadding = PaddingValues(horizontal = 4.dp),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("$tag-fit").semantics {
                        contentDescription = "Paskan halaman, $percent persen"
                    },
                ) {
                    Text("Pas · $percent%", style = MaterialTheme.typography.labelMedium)
                }
                IconButton(
                    onClick = { adjust(1.5f) }, enabled = view.zoom < 4f,
                    modifier = Modifier.size(48.dp).testTag("$tag-zoom-in")
                        .semantics { contentDescription = "Perbesar halaman" },
                ) { Text("+", style = MaterialTheme.typography.titleLarge) }
            }
        }
    }
}
