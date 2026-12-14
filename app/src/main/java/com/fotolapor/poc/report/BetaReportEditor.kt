package com.fotolapor.poc.report

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.report.data.ComparisonReview
import com.fotolapor.poc.report.data.PhotoEntity
import com.fotolapor.poc.report.data.PhotoRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

@Composable
private fun GalleryChoice(
    title: String,
    enabled: Boolean,
    tag: String,
    choices: Map<String, String>,
    onChoose: (String) -> Unit,
) {
    var visible by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { visible = true },
            enabled = enabled,
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag(tag),
        ) {
            Text(title, modifier = Modifier.weight(1f))
            Icon(Icons.Filled.KeyboardArrowDown, "Pilih alternatif")
        }
        DropdownMenu(expanded = visible, onDismissRequest = { visible = false }) {
            choices.forEach { (id, label) ->
                DropdownMenuItem(
                    text = { Text(label) },
                    modifier = Modifier.testTag("$tag-$id"),
                    onClick = { visible = false; onChoose(id) },
                )
            }
        }
    }
}

/** Keep the original photo-ID keys for moves, stage changes and caption edits. */
internal fun LazyListScope.galleryPhotoRows(
    draft: BetaPhotoDraft,
    lookup: Map<String, PhotoEntity>,
    photoRepository: PhotoRepository,
    enabled: Boolean,
    onChange: (BetaPhotoDraft) -> Unit,
    scroll: LazyListState,
    focus: FocusManager,
    scope: CoroutineScope,
    origins: CaptureSides,
    pairing: ComparisonReview?,
    stages: Map<String, String>,
) {
    itemsIndexed(draft.photos, key = { _, choice -> choice.photoId }) { index, choice ->
        val colors = MaterialTheme.colorScheme
        val type = MaterialTheme.typography
        val id = choice.photoId
        val photo = lookup[id]
        val caption = choice.caption.orEmpty()
        val captionError = caption.length > BetaPhotoDraft.CAPTION_LIMIT
        val number = index + 1
        fun move(delta: Int) {
            focus.clearFocus()
            onChange(draft.move(id, delta))
            val to = number + delta // index 0 is the common setup form
            val layout = scroll.layoutInfo
            val target = layout.visibleItemsInfo.firstOrNull { it.index == to }
            if (target == null || target.offset < 0 || target.offset + target.size > layout.viewportEndOffset) {
                scope.launch { scroll.scrollToItem(to) }
            }
        }
        Surface(shape = MaterialTheme.shapes.medium, color = colors.surface) {
            Column(Modifier.fillMaxWidth().padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (photo != null) {
                        BetaThumbnail(
                            photo, photoRepository,
                            Modifier.size(54.dp).clip(MaterialTheme.shapes.small),
                        )
                    }
                    Text(
                        "$number", style = type.titleMedium,
                        modifier = Modifier.weight(1f).padding(start = 8.dp).testTag("beta-order-$id"),
                    )
                    IconButton(
                        enabled = enabled && index > 0,
                        onClick = { move(-1) },
                        modifier = Modifier.size(48.dp).testTag("beta-move-up-$id"),
                    ) { Icon(Icons.Filled.KeyboardArrowUp, "Naikkan foto $number") }
                    IconButton(
                        enabled = enabled && index < draft.photos.lastIndex,
                        onClick = { move(1) },
                        modifier = Modifier.size(48.dp).testTag("beta-move-down-$id"),
                    ) { Icon(Icons.Filled.KeyboardArrowDown, "Turunkan foto $number") }
                    IconButton(
                        enabled = enabled,
                        onClick = { onChange(draft.toggle(id)) },
                        modifier = Modifier.size(48.dp).testTag("beta-remove-$id"),
                    ) { Icon(Icons.Filled.Close, "Keluarkan foto $number dari pilihan") }
                }
                if (photo == null && enabled) {
                    Text("Foto tidak tersedia. Muat ulang atau keluarkan dari pilihan.", color = colors.error)
                }
                if (pairing == null && stages.size > 1) {
                    GalleryChoice(
                        title = choice.categoryId?.let(stages::get)?.let { "Tahap · $it" } ?: "Pilih tahap",
                        enabled = enabled,
                        tag = "gallery-stage-$id",
                        choices = stages,
                        onChoose = { onChange(draft.stage(id, it, stages.keys)) },
                    )
                }
                if (pairing != null && origins != CaptureSides.LOADING) {
                    GalleryPairControls(
                        draft, choice, pairing, lookup, photoRepository, enabled, onChange, stages,
                    )
                }
                OutlinedTextField(
                    value = caption,
                    onValueChange = { onChange(draft.caption(id, it)) },
                    enabled = enabled,
                    modifier = Modifier.fillMaxWidth().testTag("beta-caption-$id"),
                    label = { Text("Keterangan $number (opsional)") },
                    trailingIcon = if (caption.isEmpty()) null else ({
                        IconButton(
                            onClick = { onChange(draft.caption(id, "")) },
                            enabled = enabled,
                            modifier = Modifier.size(48.dp).testTag("beta-clear-caption-$id"),
                        ) { Icon(Icons.Filled.Close, "Hapus keterangan foto $number") }
                    }),
                    maxLines = 3,
                    isError = captionError,
                    shape = MaterialTheme.shapes.small,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                )
                if (captionError) {
                    Text(
                        "Maksimal ${BetaPhotoDraft.CAPTION_LIMIT} karakter.",
                        color = colors.error, style = type.bodySmall,
                    )
                }
            }
        }
    }
}
