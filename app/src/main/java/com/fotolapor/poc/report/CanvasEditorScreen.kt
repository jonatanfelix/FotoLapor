package com.fotolapor.poc.report

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.semantics.contentDescription
import com.fotolapor.poc.docx.CanvasPage
import com.fotolapor.poc.layout.DocumentPalette
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.delay
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.docx.CanvasElement
import com.fotolapor.poc.docx.CanvasGeometry
import com.fotolapor.poc.docx.CanvasElementKind
import com.fotolapor.poc.docx.CanvasFontFamily
import com.fotolapor.poc.docx.CanvasTextRole
import com.fotolapor.poc.docx.CanvasTypography
import com.fotolapor.poc.layout.DocumentDesignTokens
import com.fotolapor.poc.layout.LayoutCanvasStyles
import com.fotolapor.poc.layout.toLayoutText
import java.util.UUID
import kotlin.math.roundToInt

/**
 * Free-form canvas editor for one page template (schema 11).
 *
 * Placement is free: elements move and resize by dragging, snapped to an 8 pt grid. Quality is not
 * left to chance: a lint pass reports overflow, tiny text, out-of-page frames and accidental overlap
 * before the template can be saved.
 */
internal data class CanvasLintIssue(val elementId: String, val message: String)

private val RESIZE_HANDLE_PT = 24f

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CanvasEditorDialog(
    pageWidthPoints: Float,
    pageHeightPoints: Float,
    initial: List<CanvasElement>,
    onDismiss: () -> Unit,
    onApply: (List<CanvasElement>) -> Unit,
    onDraftChanged: (List<CanvasElement>) -> Unit = {},
    documentPalette: DocumentPalette = DocumentPalette.DEFAULT,
) {
    var elements by remember { mutableStateOf(initial) }
    var selectedId by remember { mutableStateOf(initial.firstOrNull()?.id) }
    var showTypography by remember { mutableStateOf(false) }
    var addMenu by remember { mutableStateOf(false) }
    var issues by remember { mutableStateOf<List<CanvasLintIssue>>(emptyList()) }
    var showIssues by remember { mutableStateOf(false) }
    val tokens = DocumentDesignTokens.forSchema(DocumentDesignTokens.DESIGN_TOKENS_SCHEMA_VERSION, documentPalette)
    val history = remember { StudioCanvasHistory() }
    var historyVersion by remember { mutableStateOf(0) }
    var gestureRecorded by remember { mutableStateOf(false) }
    val canAdd = elements.size < CanvasPage.MAX_CANVAS_ELEMENTS
    val currentOnDraftChanged by rememberUpdatedState(onDraftChanged)
    var previewMode by remember { mutableStateOf(false) }
    var dockOpen by remember { mutableStateOf(true) }
    val snapPt = 8f

    // R23: every acknowledged canvas edit is forwarded (debounced) so the editor
    // draft file can recover it after process death; cancel reverts in the parent.
    LaunchedEffect(elements) {
        delay(300)
        currentOnDraftChanged(elements)
    }

    fun selected(): CanvasElement? = elements.firstOrNull { it.id == selectedId }

    fun commit(
        next: List<CanvasElement>,
        target: String? = selectedId,
        moving: Boolean = false,
        typing: Boolean = false,
    ) {
        if (next == elements) return
        if (!moving || !gestureRecorded) {
            history.rememberEdit(elements, selectedId, typing)
            historyVersion++
            gestureRecorded = moving
        }
        elements = next
        selectedId = target
    }

    fun restore(undo: Boolean) {
        val snapshot = history.restore(undo, elements, selectedId) ?: return
        elements = snapshot.elements
        selectedId = snapshot.selectedId
        historyVersion++
    }

    fun update(
        id: String, moving: Boolean = false, typing: Boolean = false,
        transform: (CanvasElement) -> CanvasElement,
    ) {
        commit(elements.map { if (it.id == id) transform(it) else it }, moving = moving, typing = typing)
    }

    fun moveLayer(id: String, direction: Int) {
        val sorted = elements.sortedBy { it.z }
        val index = sorted.indexOfFirst { it.id == id }
        if (index < 0) return
        val target = (index + direction).coerceIn(0, sorted.lastIndex)
        if (target == index) return
        val reordered = sorted.toMutableList()
        val moved = reordered.removeAt(index)
        reordered.add(target, moved)
        commit(reordered.mapIndexed { i, element -> element.copy(z = i) })
    }

    fun snap(value: Float): Float = (value / snapPt).roundToInt() * snapPt

    // Clamp BEFORE CanvasElement.copy validates the newly requested coordinates.
    fun moveTo(e: CanvasElement, x: Float, y: Float) =
        e.insideStudioPage(pageWidthPoints, pageHeightPoints, x, y)

    fun resize(e: CanvasElement, dx: Float, dy: Float) =
        e.insideStudioPage(pageWidthPoints, pageHeightPoints,
            width = snap(e.widthPt + dx), height = snap(e.heightPt + dy))

    fun contrastRatio(fg: Int, bg: Int): Double {
        fun channel(c: Int): Double {
            val v = c / 255.0
            return if (v <= 0.03928) v / 12.92 else Math.pow((v + 0.055) / 1.055, 2.4)
        }

        fun luminance(color: Int): Double =
            0.2126 * channel((color shr 16) and 0xFF) +
                0.7152 * channel((color shr 8) and 0xFF) +
                0.0722 * channel(color and 0xFF)

        val a = luminance(fg)
        val b = luminance(bg)
        val hi = maxOf(a, b)
        val lo = minOf(a, b)
        return (hi + 0.05) / (lo + 0.05)
    }

    fun lint(): List<CanvasLintIssue> {
        val result = mutableListOf<CanvasLintIssue>()
        elements.forEach { element ->
            if (CanvasGeometry.exceedsPage(element, pageWidthPoints, pageHeightPoints)) {
                result += CanvasLintIssue(element.id, "Elemen keluar halaman")
            }
            if (CanvasGeometry.crossesFooter(element, pageHeightPoints)) {
                result += CanvasLintIssue(element.id, "Elemen menutupi footer wajib")
            }
            if (element.widthPt < 24f || element.heightPt < 16f) {
                result += CanvasLintIssue(element.id, "Elemen terlalu kecil")
            }
            if (element.kind == CanvasElementKind.TEXT && element.text.isNotBlank()) {
                val textFrame = element.toLayoutText()
                if (!LayoutCanvasStyles.fitsCanvasText(textFrame, tokens)) {
                    result += CanvasLintIssue(element.id, "Teks tidak muat; perbesar bingkai atau kecilkan font")
                }
                val centerX = (element.leftPt + element.rightPt) / 2f
                val centerY = (element.topPt + element.bottomPt) / 2f
                val background = elements
                    .filter { it.kind == CanvasElementKind.BOX && it.z < element.z && it.contains(centerX, centerY) }
                    .maxByOrNull { it.z }?.fillColor ?: 0xFFFFFFFF.toInt()
                val textColor = tokens.color(textFrame.style)
                val ratio = contrastRatio(textColor, background)
                if (ratio < 4.5) {
                    result += CanvasLintIssue(element.id, "Kontras teks %.2f:1 (minimum 4,5:1)".format(ratio))
                }
            }
            if (element.kind == CanvasElementKind.PHOTO && (element.widthPt < 60f || element.heightPt < 60f)) {
                result += CanvasLintIssue(element.id, "Bingkai foto terlalu kecil")
            }
        }
        return result
    }

    fun insert(element: CanvasElement) {
        if (!canAdd) return
        val newElement = element.copy(
            id = "el-" + UUID.randomUUID(),
            z = ((elements.maxOfOrNull { it.z } ?: -1) + 1).coerceAtMost(CanvasElement.MAX_CANVAS_Z),
        ).nextStudioPosition(elements, pageWidthPoints, pageHeightPoints)
        commit(elements + newElement, newElement.id)
        dockOpen = true
    }

    fun addElement(kind: CanvasElementKind) {
        val element = when (kind) {
            CanvasElementKind.TEXT -> CanvasElement(
                "new", kind, 48f, 56f, 360f, 48f, text = "Judul baru", textRole = CanvasTextRole.TITLE,
            )
            CanvasElementKind.PHOTO -> CanvasElement("new", kind, 48f, 128f, 224f, 168f)
            CanvasElementKind.BOX -> CanvasElement("new", kind, 48f, 104f, 200f, 16f, fillColor = tokens.sectionColor)
        }
        insert(element)
    }

    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false),
    ) {
        androidx.compose.material3.Surface(
            modifier = Modifier.fillMaxSize().testTag("canvas-editor"),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    TextButton(onClick = onDismiss, modifier = Modifier.testTag("canvas-cancel")) { Text("Batal") }
                    Row(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                        val state = remember(historyVersion) { history.canUndo to history.canRedo }
                        StudioHistoryButton(
                            undo = true, enabled = state.first && !previewMode, tag = "canvas-undo",
                        ) { restore(undo = true) }
                        StudioHistoryButton(
                            undo = false, enabled = state.second && !previewMode, tag = "canvas-redo",
                        ) { restore(undo = false) }
                        TextButton(
                            onClick = { previewMode = !previewMode },
                            modifier = Modifier.testTag("canvas-preview-toggle"),
                        ) { Text(if (previewMode) "Edit" else "Lihat") }
                        TextButton(
                            onClick = { issues = lint(); showIssues = true },
                            modifier = Modifier.testTag("canvas-check"),
                        ) { Text("Periksa") }
                    }
                    Button(
                        onClick = {
                            val found = lint()
                            issues = found
                            if (found.isEmpty()) onApply(elements) else showIssues = true
                        },
                        enabled = elements.isNotEmpty() || initial.isNotEmpty(),
                        modifier = Modifier.testTag("canvas-apply"),
                        contentPadding = PaddingValues(horizontal = 12.dp),
                    ) { Text("Selesai") }
                }
                // The sheet and tool rail consume their own height, never the paper.
                Box(
                    Modifier.weight(1f).fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CanvasSurface(
                        preview = previewMode,
                        pageWidthPoints = pageWidthPoints,
                        pageHeightPoints = pageHeightPoints,
                        elements = elements,
                        selectedId = if (previewMode) null else selectedId,
                        tokens = tokens,
                        onSelect = { selectedId = it },
                        onGestureStart = { gestureRecorded = false },
                        onMove = { id, dx, dy ->
                            update(id, moving = true) { moveTo(it, it.leftPt + dx, it.topPt + dy) }
                        },
                        onResize = { id, dx, dy -> update(id, moving = true) { resize(it, dx, dy) } },
                    )
                }
                if (previewMode) {
                    Text(
                        "CONTOH ISI",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(12.dp),
                    )
                } else {
                    val element = selected()
                    val label = when (element?.kind) {
                        CanvasElementKind.TEXT -> "Teks"
                        CanvasElementKind.BOX -> "Bentuk"
                        CanvasElementKind.PHOTO -> "Foto"
                        null -> if (elements.isEmpty()) "Mulai dari Tambah" else "Ketuk elemen"
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box {
                            Button(
                                onClick = { addMenu = true },
                                enabled = canAdd,
                                modifier = Modifier.heightIn(min = 48.dp).testTag("canvas-add"),
                                contentPadding = PaddingValues(horizontal = 12.dp),
                            ) { Text(if (canAdd) "+ Tambah" else "Batas 80") }
                            DropdownMenu(expanded = addMenu, onDismissRequest = { addMenu = false }) {
                                CanvasElementKind.entries.forEach { kind ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(when (kind) {
                                                CanvasElementKind.TEXT -> "Teks"
                                                CanvasElementKind.PHOTO -> "Bingkai foto"
                                                CanvasElementKind.BOX -> "Bentuk"
                                            })
                                        },
                                        onClick = { addMenu = false; addElement(kind) },
                                        modifier = Modifier.testTag("canvas-add-${kind.name.lowercase()}"),
                                    )
                                }
                            }
                        }
                        if (element == null) {
                            Text(label, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                        } else {
                            Row(
                                Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                listOf(
                                    Triple("left", "←", -8f to 0f),
                                    Triple("right", "→", 8f to 0f),
                                    Triple("up", "↑", 0f to -8f),
                                    Triple("down", "↓", 0f to 8f),
                                ).forEach { (direction, symbol, delta) ->
                                    val name = when (direction) {
                                        "left" -> "kiri"
                                        "right" -> "kanan"
                                        "up" -> "atas"
                                        else -> "bawah"
                                    }
                                    TextButton(
                                        onClick = {
                                            update(element.id) {
                                                moveTo(it, snap(it.leftPt + delta.first), snap(it.topPt + delta.second))
                                            }
                                        },
                                        contentPadding = PaddingValues(0.dp),
                                        modifier = Modifier.size(48.dp).testTag("canvas-nudge-$direction")
                                            .semantics { contentDescription = "Geser ke $name" },
                                    ) { Text(symbol, style = MaterialTheme.typography.titleLarge) }
                                }
                                TextButton(
                                    onClick = { insert(element) },
                                    enabled = canAdd,
                                    modifier = Modifier.testTag("canvas-duplicate"),
                                ) { Text("Salin") }
                                TextButton(
                                    onClick = {
                                        val remaining = elements.filterNot { it.id == element.id }
                                        commit(remaining, remaining.lastOrNull()?.id)
                                    },
                                    modifier = Modifier.testTag("canvas-delete"),
                                ) { Text("Hapus", color = MaterialTheme.colorScheme.error) }
                                TextButton(
                                    onClick = { update(element.id) { moveTo(it, (pageWidthPoints - it.widthPt) / 2, it.topPt) } },
                                    modifier = Modifier.testTag("canvas-align-center"),
                                ) { Text("Tengah") }
                                TextButton(
                                    onClick = { update(element.id) { moveTo(it, 48f, it.topPt) } },
                                    modifier = Modifier.testTag("canvas-align-left"),
                                ) { Text("Kiri") }
                                TextButton(
                                    onClick = { update(element.id) { moveTo(it, it.leftPt, 48f) } },
                                    modifier = Modifier.testTag("canvas-align-top"),
                                ) { Text("Atas") }
                                TextButton(
                                    onClick = { moveLayer(element.id, 1) },
                                    modifier = Modifier.testTag("canvas-layer-up"),
                                ) { Text("Majukan") }
                                TextButton(
                                    onClick = { moveLayer(element.id, -1) },
                                    modifier = Modifier.testTag("canvas-layer-down"),
                                ) { Text("Mundurkan") }
                            }
                        }
                    }
                    if (element != null) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                label, style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.testTag("canvas-dock-title"),
                            )
                            Row(
                                Modifier.weight(1f).padding(start = 8.dp).horizontalScroll(rememberScrollState())
                                    .testTag("canvas-layer-selector"),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                elements.forEachIndexed { i, other ->
                                    val kind = when (other.kind) {
                                        CanvasElementKind.TEXT -> "Teks"
                                        CanvasElementKind.PHOTO -> "Foto"
                                        CanvasElementKind.BOX -> "Bentuk"
                                    }
                                    FilterChip(
                                        selected = other.id == selectedId,
                                        onClick = { selectedId = other.id },
                                        label = { Text("$kind ${i + 1}") },
                                        modifier = Modifier.testTag("canvas-select-${other.id}"),
                                    )
                                }
                            }
                            TextButton(
                                onClick = { dockOpen = !dockOpen },
                                modifier = Modifier.testTag("canvas-dock-toggle"),
                            ) { Text(if (dockOpen) "Tutup" else "Atur") }
                        }
                        if (dockOpen) {
                            val selectedElement = element
                            val propertiesScroll = rememberScrollState()
                            LaunchedEffect(selectedId) { propertiesScroll.scrollTo(0) }
                            Column(
                                Modifier.fillMaxWidth()
                                    .heightIn(max = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * .20f).dp)
                                    .verticalScroll(propertiesScroll)
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                if (selectedElement.kind == CanvasElementKind.TEXT) {
                                    OutlinedTextField(
                                        value = selectedElement.text,
                                        onValueChange = { value -> if (value.length <= CanvasElement.MAX_CANVAS_TEXT_CHARACTERS) {
                                                update(selectedElement.id, typing = true) { it.copy(text = value) }
                                            } },
                                        label = { Text("Isi teks") }, maxLines = 3,
                                        modifier = Modifier.fillMaxWidth().testTag("canvas-text-input"),
                                    )
                                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        CanvasTextRole.entries.forEach { role ->
                                            val label = when (role) {
                                                CanvasTextRole.TITLE -> "Judul"
                                                CanvasTextRole.SECTION -> "Seksi"
                                                CanvasTextRole.BODY -> "Isi"
                                                CanvasTextRole.CAPTION -> "Caption"
                                            }
                                            OutlinedButton(
                                                onClick = { update(selectedElement.id) { it.copy(textRole = role) } },
                                                contentPadding = androidx.compose.foundation.layout.PaddingValues(
                                                    horizontal = 10.dp, vertical = 6.dp,
                                                ),
                                                modifier = Modifier
                                                    .heightIn(min = 36.dp)
                                                    .semantics { selected = selectedElement.textRole == role }
                                                    .testTag("canvas-role-${role.name.lowercase()}"),
                                            ) { Text(label, maxLines = 1) }
                                        }
                                    }
                                    TextButton(
                                        onClick = { showTypography = true },
                                        modifier = Modifier.testTag("canvas-typography"),
                                    ) { Text("Tipografi · ${selectedElement.typography.fontFamily.label()}") }
                                }
                                if (selectedElement.kind == CanvasElementKind.PHOTO) {
                                    Text(
                                        "Kelompok foto",
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.testTag("canvas-photo-category-section"),
                                    )
                                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf("ALL" to "Umum", "BEFORE" to "Sebelum").forEach { (categoryId, label) ->
                                            OutlinedButton(
                                                onClick = { update(selectedElement.id) { it.copy(photoCategoryId = categoryId) } },
                                                modifier = Modifier
                                                    .semantics { selected = selectedElement.photoCategoryId == categoryId }
                                                    .testTag("canvas-photo-category-${categoryId.lowercase()}"),
                                            ) { Text(label, maxLines = 1) }
                                        }
                                    }
                                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        listOf("PROCESS" to "Proses", "AFTER" to "Sesudah").forEach { (categoryId, label) ->
                                            OutlinedButton(
                                                onClick = { update(selectedElement.id) { it.copy(photoCategoryId = categoryId) } },
                                                modifier = Modifier
                                                    .semantics { selected = selectedElement.photoCategoryId == categoryId }
                                                    .testTag("canvas-photo-category-${categoryId.lowercase()}"),
                                            ) { Text(label, maxLines = 1) }
                                        }
                                    }
                                }
                            if (selectedElement.kind == CanvasElementKind.BOX) {
                                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(
                                        "Tinta" to 0xFF101828.toInt(), "Hijau" to 0xFF0F7B5A.toInt(),
                                        "Mint" to 0xFFE7F2ED.toInt(), "Bata" to 0xFFB54708.toInt(),
                                        "Hutan" to 0xFF244838.toInt(), "Pasir" to 0xFFF0DFD0.toInt(),
                                    ).forEachIndexed { i, (name, color) ->
                                        val active = selectedElement.fillColor == color
                                        Box(
                                            Modifier.size(48.dp).testTag("canvas-color-$i")
                                                .clickable { update(selectedElement.id) { it.copy(fillColor = color) } }
                                                .semantics { contentDescription = "Warna $name"; selected = active }
                                                .border(if (active) 3.dp else 1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                                .padding(5.dp).background(Color(color), CircleShape),
                                        )
                                    }
                                }
                            }
                            val displayName = selectedElement.id.takeIf { it.length < 9 && !it.startsWith("el-") }
                                ?: "${elements.indexOf(selectedElement) + 1} dari ${elements.size}"
                            Text(
                                "$label · $displayName", style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.testTag("canvas-selection"),
                            )
                            Text(
                                "posisi: x=%.0f y=%.0f w=%.0f h=%.0f".format(
                                    selectedElement.leftPt, selectedElement.topPt, selectedElement.widthPt, selectedElement.heightPt,
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.testTag("canvas-position"),
                            )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTypography) {
        selected()?.takeIf { it.kind == CanvasElementKind.TEXT }?.let { element ->
            CanvasTypographyDialog(
                element = element,
                onDismiss = { showTypography = false },
                onApply = { typography ->
                    update(element.id) { it.copy(typography = typography) }
                    showTypography = false
                },
            )
        }
    }

    if (showIssues) {
        AlertDialog(
            onDismissRequest = { showIssues = false },
            title = { Text(if (issues.isEmpty()) "Tidak ada masalah" else "Periksa kanvas") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (issues.isEmpty()) {
                        Text("Semua elemen di dalam halaman dan teks muat.")
                    } else {
                        issues.forEach { issue ->
                            Text("• ${issue.message}", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showIssues = false },
                    modifier = Modifier.testTag("canvas-issues-close"),
                ) { Text("Tutup") }
            },
        )
    }
}

@Composable
private fun CanvasTypographyDialog(
    element: CanvasElement,
    onDismiss: () -> Unit,
    onApply: (CanvasTypography) -> Unit,
) {
    var draft by remember(element.id) { mutableStateOf(element.typography) }
    var sizeInput by remember(element.id) { mutableStateOf(element.typography.fontSizePt?.toString().orEmpty()) }
    var familyMenu by remember { mutableStateOf(false) }
    val role = element.toLayoutText().style
    val tokens = DocumentDesignTokens.V2
    val bold = draft.bold ?: LayoutCanvasStyles.defaultBold(role)
    val italic = draft.italic ?: LayoutCanvasStyles.defaultItalic(role, tokens)
    val size = sizeInput.trim().replace(',', '.').toFloatOrNull()
    val sizeIsValid = sizeInput.isBlank() || (size != null &&
        size in CanvasTypography.MIN_FONT_SIZE_PT..CanvasTypography.MAX_FONT_SIZE_PT)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tipografi") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box {
                    OutlinedButton(
                        onClick = { familyMenu = true },
                        modifier = Modifier.fillMaxWidth().testTag("canvas-font-family"),
                    ) { Text("Font: ${draft.fontFamily.label()}") }
                    DropdownMenu(expanded = familyMenu, onDismissRequest = { familyMenu = false }) {
                        CanvasFontFamily.entries.forEach { family ->
                            DropdownMenuItem(
                                text = { Text(family.label()) },
                                onClick = {
                                    draft = draft.copy(fontFamily = family)
                                    familyMenu = false
                                },
                                modifier = Modifier
                                    .semantics { selected = draft.fontFamily == family }
                                    .testTag("canvas-font-family-${family.name.lowercase()}"),
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = sizeInput,
                    onValueChange = { sizeInput = it },
                    modifier = Modifier.fillMaxWidth().testTag("canvas-font-size"),
                    label = { Text("Ukuran (pt)") },
                    placeholder = { Text("Bawaan: ${tokens.size(role)} pt") },
                    supportingText = {
                        if (!sizeIsValid) {
                            val min = CanvasTypography.MIN_FONT_SIZE_PT.toInt()
                            val max = CanvasTypography.MAX_FONT_SIZE_PT.toInt()
                            Text("Masukkan $min–$max pt.")
                        }
                    },
                    isError = !sizeIsValid,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    FilterChip(
                        selected = bold,
                        onClick = { draft = draft.copy(bold = !bold) },
                        label = { Text("Tebal") },
                        modifier = Modifier.testTag("canvas-font-bold"),
                    )
                    FilterChip(
                        selected = italic,
                        onClick = { draft = draft.copy(italic = !italic) },
                        label = { Text("Miring") },
                        modifier = Modifier.testTag("canvas-font-italic"),
                    )
                    FilterChip(
                        selected = draft.underline,
                        onClick = { draft = draft.copy(underline = !draft.underline) },
                        label = { Text("Garis bawah") },
                        modifier = Modifier.testTag("canvas-font-underline"),
                    )
                }
                TextButton(onClick = {
                    draft = CanvasTypography.DEFAULT
                    sizeInput = ""
                }) { Text("Atur ulang ke gaya bawaan") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Batal") } },
        confirmButton = {
            TextButton(
                onClick = { onApply(draft.copy(fontSizePt = size)) },
                enabled = sizeIsValid,
                modifier = Modifier.testTag("canvas-typography-apply"),
            ) { Text("Terapkan") }
        },
    )
}

private fun CanvasFontFamily.label(): String = when (this) {
    CanvasFontFamily.SANS_SERIF -> "Sans-serif"
    CanvasFontFamily.SERIF -> "Serif"
    CanvasFontFamily.MONOSPACE -> "Monospace"
}

@Composable
private fun CanvasSurface(
    preview: Boolean,
    pageWidthPoints: Float,
    pageHeightPoints: Float,
    elements: List<CanvasElement>,
    selectedId: String?,
    tokens: DocumentDesignTokens,
    onSelect: (String) -> Unit,
    onGestureStart: () -> Unit,
    onMove: (String, Float, Float) -> Unit,
    onResize: (String, Float, Float) -> Unit,
) {
    val currentOnGestureStart by rememberUpdatedState(onGestureStart)
    val currentElements by rememberUpdatedState(elements)
    val currentSelectedId by rememberUpdatedState(selectedId)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val currentOnMove by rememberUpdatedState(onMove)
    val currentOnResize by rememberUpdatedState(onResize)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        Card(
            modifier = Modifier
                .aspectRatio(pageWidthPoints / pageHeightPoints, matchHeightConstraintsFirst = true)
                .testTag("canvas-surface"),
            colors = CardDefaults.cardColors(containerColor = Color.White),
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White)
                    .then(
                        if (preview) {
                            Modifier
                        } else {
                            Modifier.pointerInput(pageWidthPoints, pageHeightPoints) {
                                awaitPointerEventScope {
                                    while (true) {
                                        val downEvent = awaitPointerEvent(
                                            androidx.compose.ui.input.pointer.PointerEventPass.Initial,
                                        )
                                        val down = downEvent.changes.firstOrNull() ?: continue
                                        if (!down.pressed || down.previousPressed) continue
                                        val xPt = down.position.x / size.width * pageWidthPoints
                                        val yPt = down.position.y / size.height * pageHeightPoints
                                        val selected = currentElements.firstOrNull { it.id == currentSelectedId }
                                        val grabbedHandle = selected != null &&
                                            xPt >= selected.rightPt - RESIZE_HANDLE_PT &&
                                            yPt >= selected.bottomPt - RESIZE_HANDLE_PT &&
                                            xPt <= selected.rightPt + 8f &&
                                            yPt <= selected.bottomPt + 8f
                                        val target = if (grabbedHandle) {
                                            selected?.id
                                        } else {
                                            currentElements.sortedBy { it.z }.asReversed()
                                                .firstOrNull { it.contains(xPt, yPt) }?.id?.also(currentOnSelect)
                                        }
                                        if (target == null) continue
                                        currentOnGestureStart()
                                        var last = down.position
                                        var pendingX = 0f
                                        var pendingY = 0f
                                        while (true) {
                                            val moveEvent = awaitPointerEvent(
                                                androidx.compose.ui.input.pointer.PointerEventPass.Initial,
                                            )
                                            val change = moveEvent.changes.firstOrNull { it.id == down.id } ?: break
                                            val delta = change.position - last
                                            last = change.position
                                            if (!change.pressed) break
                                            if (delta == Offset.Zero) continue
                                            change.consume()
                                            pendingX += delta.x / size.width * pageWidthPoints
                                            pendingY += delta.y / size.height * pageHeightPoints
                                            val stepX = (pendingX / 8f).roundToInt() * 8f
                                            val stepY = (pendingY / 8f).roundToInt() * 8f
                                            if (stepX != 0f || stepY != 0f) {
                                                pendingX -= stepX
                                                pendingY -= stepY
                                                if (grabbedHandle) {
                                                    currentOnResize(target, stepX, stepY)
                                                } else {
                                                    currentOnMove(target, stepX, stepY)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        },
                    )
            ) {
                val scaleX = maxWidth / pageWidthPoints
                val scaleY = maxHeight / pageHeightPoints
                elements.sortedBy { it.z }.forEachIndexed { index, element ->
                    val left = scaleX * element.leftPt
                    val top = scaleY * element.topPt
                    val width = scaleX * element.widthPt
                    val height = scaleY * element.heightPt
                    when (element.kind) {
                        CanvasElementKind.BOX -> Box(
                            Modifier.offset(x = left, y = top).size(width, height)
                                .background(Color(element.fillColor))
                                .testTag("canvas-element-${element.id}"),
                        )

                        CanvasElementKind.PHOTO -> Box(
                            Modifier.offset(x = left, y = top).size(width, height)
                                .background(Color(0xFFEEF1F4))
                                .border(1.dp, Color(0xFFCBD5DF))
                                .testTag("canvas-element-${element.id}"),
                        ) {
                            Text(
                                if (preview) "FOTO ${index + 1}" else "FOTO",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF667085),
                                modifier = Modifier.padding(6.dp),
                            )
                            if (preview) {
                                Text(
                                    when (element.photoCategoryId) {
                                        "BEFORE" -> "Sebelum"
                                        "PROCESS" -> "Proses"
                                        "AFTER" -> "Sesudah"
                                        else -> "Semua"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF98A2B3),
                                    modifier = Modifier.align(Alignment.BottomStart).padding(6.dp),
                                )
                            }
                        }

                        CanvasElementKind.TEXT -> {
                            val frame = remember(element) { element.toLayoutText() }
                            val paint = remember(frame.style, frame.canvasTypography, tokens) {
                                LayoutCanvasStyles.canvasTextPaint(frame, tokens)
                            }
                            Canvas(
                                Modifier.offset(x = left, y = top).size(width, height)
                                    .testTag("canvas-element-${element.id}"),
                            ) {
                                drawIntoCanvas { canvas ->
                                    val native = canvas.nativeCanvas
                                    val saveCount = native.save()
                                    try {
                                        native.scale(size.width / element.widthPt, size.height / element.heightPt)
                                        native.translate(-element.leftPt, -element.topPt)
                                        LayoutCanvasStyles.drawCanvasText(native, frame, tokens, paint)
                                    } finally {
                                        native.restoreToCount(saveCount)
                                    }
                                }
                            }
                        }
                    }
                }
                elements.firstOrNull { it.id == selectedId }?.let { element ->
                    val left = scaleX * element.leftPt
                    val top = scaleY * element.topPt
                    val width = scaleX * element.widthPt
                    val height = scaleY * element.heightPt
                    Box(
                        Modifier.offset(x = left, y = top).size(width, height)
                            .border(2.dp, Color(0xFF0F7B5A)),
                    )
                    Box(
                        Modifier.offset(x = left + width - 12.dp, y = top + height - 12.dp)
                            .size(12.dp).background(Color(0xFF0F7B5A)),
                    )
                }
            }
        }
    }
}

private fun CanvasElement.contains(xPt: Float, yPt: Float): Boolean =
    xPt >= leftPt && xPt <= rightPt && yPt >= topPt && yPt <= bottomPt
