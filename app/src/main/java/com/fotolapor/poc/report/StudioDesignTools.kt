package com.fotolapor.poc.report

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.layout.DocumentDesignTokens
import com.fotolapor.poc.layout.DocumentPalette

private enum class StudioTool(val label: String, val tag: String) {
    ADD("Tambah", "open-controls"),
    PHOTO("Foto", "photo-action"),
    PALETTE("Warna", "palette-action"),
    LAYERS("Lapisan", "layers-action"),
    TRY("Coba isi", "try-fill"),
}

/** Keep actions out of the document and scroll the strip, not the labels, with large fonts. */
@Composable
internal fun StudioToolShelf(
    enabled: Boolean,
    onAdd: () -> Unit,
    onPhoto: () -> Unit,
    onPalette: () -> Unit,
    onLayers: () -> Unit,
    onTryFill: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 1.dp) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val cell = maxWidth / StudioTool.entries.size
            val minCell = 62.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                StudioTool.entries.forEach { tool ->
                    val onClick = when (tool) {
                        StudioTool.ADD -> onAdd
                        StudioTool.PHOTO -> onPhoto
                        StudioTool.PALETTE -> onPalette
                        StudioTool.LAYERS -> onLayers
                        StudioTool.TRY -> onTryFill
                    }
                    val accent = if (enabled) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    Column(
                        modifier = Modifier.widthIn(min = maxOf(cell, minCell)).heightIn(min = 68.dp)
                            .testTag("template-editor-${tool.tag}")
                            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                    ) {
                        StudioGlyph(tool, accent)
                        Text(tool.label, style = MaterialTheme.typography.labelMedium, color = accent, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioGlyph(tool: StudioTool, accent: Color) {
    val onAccent = MaterialTheme.colorScheme.onPrimary
    Canvas(Modifier.size(26.dp)) {
        val u = size.width / 26f
        fun line(x: Float, y: Float, endX: Float, endY: Float, ink: Color = accent) =
            drawLine(ink, Offset(x * u, y * u), Offset(endX * u, endY * u), 1.8f * u, StrokeCap.Round)
        when (tool) {
            StudioTool.ADD -> {
                drawCircle(accent)
                line(7f, 13f, 19f, 13f, onAccent)
                line(13f, 7f, 13f, 19f, onAccent)
            }
            StudioTool.PHOTO -> {
                drawRect(accent, Offset(3 * u, 5 * u), Size(20 * u, 16 * u), style = Stroke(1.8f * u))
                drawCircle(accent, 1.8f * u, Offset(9 * u, 10 * u))
                line(4f, 19f, 9f, 14f)
                line(9f, 14f, 12f, 17f)
                line(12f, 17f, 17f, 11f)
                line(17f, 11f, 23f, 18f)
            }
            StudioTool.PALETTE -> {
                drawCircle(accent, 6.5f * u, Offset(9 * u, 10 * u))
                drawCircle(accent.copy(alpha = 0.55f), 6.5f * u, Offset(17 * u, 10 * u))
                drawCircle(accent, 6.5f * u, Offset(13 * u, 17 * u), style = Stroke(1.8f * u))
            }
            StudioTool.LAYERS -> {
                line(3f, 9f, 13f, 4f)
                line(13f, 4f, 23f, 9f)
                for (y in listOf(9f, 13f, 17f)) {
                    line(3f, y, 13f, y + 5)
                    line(13f, y + 5, 23f, y)
                }
            }
            StudioTool.TRY -> {
                drawRect(accent, Offset(5 * u, 3 * u), Size(16 * u, 20 * u), style = Stroke(1.8f * u))
                line(9f, 8f, 17f, 8f)
                line(9f, 15f, 12f, 18f)
                line(12f, 18f, 17f, 12f)
            }
        }
    }
}

@Composable
internal fun StudioHistoryButton(undo: Boolean, enabled: Boolean, tag: String, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.testTag(tag).semantics { contentDescription = if (undo) "Urungkan" else "Ulangi" },
    ) {
        val ink = androidx.compose.material3.LocalContentColor.current
        Canvas(Modifier.size(22.dp)) {
            val u = size.width / 22f
            fun point(x: Float, y: Float) = Offset((if (undo) x else 22 - x) * u, y * u)
            drawLine(ink, point(8f, 3f), point(3f, 8f), 2 * u, StrokeCap.Round)
            drawLine(ink, point(3f, 8f), point(8f, 13f), 2 * u, StrokeCap.Round)
            drawLine(ink, point(3f, 8f), point(12f, 8f), 2 * u, StrokeCap.Round)
            drawArc(
                ink, 270f, if (undo) 110f else -110f, useCenter = false,
                topLeft = Offset((if (undo) 5f else 3f) * u, 8 * u),
                size = Size(14 * u, 14 * u), style = Stroke(width = 2 * u, cap = StrokeCap.Round),
            )
        }
    }
}

@Composable
internal fun StudioPaletteSwatch(palette: DocumentPalette) {
    val tokens = DocumentDesignTokens.forSchema(DocumentDesignTokens.DESIGN_TOKENS_SCHEMA_VERSION, palette)
    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        listOf(tokens.sectionColor, tokens.tableHeaderFill).forEach {
            Box(Modifier.size(16.dp).background(Color(it), CircleShape))
        }
    }
}
