package com.fotolapor.poc.report

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.template.CustomTemplateBlock

private class BlockDrag(val index: Int, val blockId: String, val pointerStartY: Float, val centerStartY: Float) {
    var pointerY: Float = pointerStartY
}

@Composable
internal fun TemplateBlockOutline(
    blocks: List<CustomTemplateBlock>,
    selectedBlockId: String?,
    scrollState: ScrollState,
    viewport: State<LayoutCoordinates?>,
    enabled: Boolean,
    labelFor: (CustomTemplateBlock) -> String,
    onSelect: (String) -> Unit,
    onMove: (String, String) -> Unit,
) {
    val coordinates = remember { mutableMapOf<String, LayoutCoordinates>() }
    var drag by remember(blocks) { mutableStateOf<BlockDrag?>(null) }
    var targetIndex by remember(blocks) { mutableStateOf(-1) }
    val moveBlock by rememberUpdatedState(onMove)
    val density = LocalDensity.current
    val edge = with(density) { 44.dp.toPx() }
    val maxScrollStep = with(density) { 11.dp.toPx() }
    val accent = MaterialTheme.colorScheme.primary
    val gripColor = MaterialTheme.colorScheme.onSurfaceVariant

    fun centerY(blockId: String): Float? = coordinates[blockId]?.takeIf { it.isAttached }?.let {
        it.positionInRoot().y + it.size.height / 2f
    }

    fun updateTarget(active: BlockDrag) {
        val center = active.centerStartY + (active.pointerY - active.pointerStartY)
        val source = centerY(active.blockId) ?: return
        val direction = if (center >= source) 1 else -1
        var target = -1
        var index = active.index + direction
        while (index in blocks.indices) {
            val targetBlock = blocks[index]
            if (!targetBlock.kind.isPageFurniture()) {
                val midpoint = centerY(targetBlock.id) ?: break
                if ((center - midpoint) * direction < 0f) break
                target = index
            }
            index += direction
        }
        targetIndex = target
    }

    LaunchedEffect(drag, scrollState) {
        val active = drag ?: return@LaunchedEffect
        while (drag === active) {
            withFrameNanos { updateTarget(active) }
            val bounds = viewport.value?.takeIf { it.isAttached }?.boundsInRoot() ?: continue
            val stepFraction = when {
                active.pointerY < bounds.top + edge -> (active.pointerY - bounds.top - edge) / edge
                active.pointerY > bounds.bottom - edge -> (active.pointerY - bounds.bottom + edge) / edge
                else -> 0f
            }.coerceIn(-1f, 1f)
            if (stepFraction != 0f) scrollState.scrollBy(maxScrollStep * stepFraction)
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        var previousMovableId: String? = null
        blocks.forEachIndexed { index, block ->
            key(block.id) {
                val label = labelFor(block)
                val movable = enabled && !block.kind.isPageFurniture()
                val previous = previousMovableId
                val next = if (movable) {
                    blocks.subList(index + 1, blocks.size).firstOrNull { !it.kind.isPageFurniture() }?.id
                } else null
                val showGrip = movable && (previous != null || next != null)
                if (movable) previousMovableId = block.id
                DisposableEffect(block.id) {
                    onDispose { coordinates.remove(block.id) }
                }
                Row(
                    modifier = Modifier.fillMaxWidth()
                        .onGloballyPositioned { coordinates[block.id] = it }
                        .drawBehind {
                            val active = drag ?: return@drawBehind
                            if (index == targetIndex) {
                                val y = if (index > active.index) size.height else 0f
                                drawLine(accent, Offset(0f, y), Offset(size.width, y), 3.dp.toPx())
                            }
                        },
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilterChip(
                        selected = selectedBlockId == block.id || drag?.blockId == block.id,
                        enabled = enabled,
                        onClick = { onSelect(block.id) },
                        label = { Text("${index + 1}. $label", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("template-outline-${block.id}"),
                    )
                    if (showGrip) {
                        var gripCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
                        Box(
                            modifier = Modifier.size(48.dp)
                                .onGloballyPositioned { gripCoordinates = it }
                                .semantics {
                                    contentDescription = "Seret $label untuk mengurutkan"
                                    customActions = buildList {
                                        previous?.let { id -> add(CustomAccessibilityAction("Pindahkan ke atas") {
                                            moveBlock(block.id, id)
                                            true
                                        }) }
                                        next?.let { id -> add(CustomAccessibilityAction("Pindahkan ke bawah") {
                                            moveBlock(block.id, id)
                                            true
                                        }) }
                                    }
                                }
                                .testTag("template-outline-drag-${block.id}")
                                .pointerInput(blocks, block.id) {
                                    awaitEachGesture {
                                        val down = awaitFirstDown(pass = PointerEventPass.Initial)
                                        val grip = gripCoordinates?.takeIf { it.isAttached } ?: return@awaitEachGesture
                                        val sourceCenter = centerY(block.id) ?: return@awaitEachGesture
                                        if (drag != null) return@awaitEachGesture
                                        down.consume()
                                        val active = BlockDrag(index, block.id, grip.localToRoot(down.position).y, sourceCenter)
                                        drag = active
                                        targetIndex = -1
                                        try {
                                            while (true) {
                                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                                if (!grip.isAttached || change.isConsumed) break
                                                active.pointerY = grip.localToRoot(change.position).y
                                                updateTarget(active)
                                                change.consume()
                                                if (!change.pressed) {
                                                    if (targetIndex != -1) moveBlock(block.id, blocks[targetIndex].id)
                                                    break
                                                }
                                            }
                                        } finally {
                                            drag = null
                                            targetIndex = -1
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Canvas(Modifier.size(20.dp)) {
                                for (row in 1..3) for (column in 1..2) {
                                    drawCircle(
                                        gripColor,
                                        radius = 1.5.dp.toPx(),
                                        center = Offset(size.width * column / 3f, size.height * row / 4f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
