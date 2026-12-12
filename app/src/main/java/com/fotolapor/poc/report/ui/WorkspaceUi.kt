package com.fotolapor.poc.report.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.report.data.PhotoEntity

/** Spacing and shape tokens shared by every redesigned surface. */
object UiSpace {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
}

object UiShape {
    val row = RoundedCornerShape(14.dp)
    val tile = RoundedCornerShape(12.dp)
    val sheet = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
}

/** Muted "eyebrow" label used above a group, never as decoration around every row. */
@Composable
fun Eyebrow(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        modifier = modifier,
        color = MaterialTheme.colorScheme.primary,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = androidx.compose.ui.unit.TextUnit.Unspecified,
    )
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier, trailing: (@Composable () -> Unit)? = null) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text,
            modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.width(UiSpace.md))
        Box(Modifier.weight(1f).height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))
        trailing?.invoke()
    }
}

/** Compact status capsule: draft / ready / needs attention. */
@Composable
fun StatusPill(text: String, tone: StatusTone, modifier: Modifier = Modifier) {
    val (bg, fg) = when (tone) {
        StatusTone.Draft -> MaterialTheme.colorScheme.surfaceContainerHighest to
            MaterialTheme.colorScheme.onSurfaceVariant
        StatusTone.Ready -> MaterialTheme.colorScheme.secondaryContainer to
            MaterialTheme.colorScheme.onSecondaryContainer
        StatusTone.Attention -> MaterialTheme.colorScheme.tertiaryContainer to
            MaterialTheme.colorScheme.onTertiaryContainer
    }
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 4.dp),
    ) {
        Text(text, style = MaterialTheme.typography.labelSmall, color = fg, fontWeight = FontWeight.Medium)
    }
}

enum class StatusTone { Draft, Ready, Attention }

/**
 * Report workspace header: one title, one context line, one status, one menu.
 * Back and overflow are 48dp targets; nothing else competes with the title.
 */
@Composable
fun WorkspaceHeader(
    title: String,
    context: String,
    statusText: String,
    statusTone: StatusTone,
    onBack: () -> Unit,
    onOpenProject: (() -> Unit)? = null,
    menu: @Composable (dismiss: () -> Unit) -> Unit,
) {
    var menuOpen by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Kembali ke proyek",
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
            Text(
                title,
                modifier = Modifier.weight(1f).semantics { heading() },
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Box {
                IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(48.dp)) {
                    Icon(
                        Icons.Filled.MoreVert,
                        contentDescription = "Tindakan lain",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    menu { menuOpen = false }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UiSpace.sm),
        ) {
            Box(
                modifier = Modifier.weight(1f).then(
                    if (onOpenProject == null) Modifier else Modifier
                        .clickable(onClickLabel = "Buka proyek", role = Role.Button, onClick = onOpenProject)
                        .heightIn(min = 48.dp)
                        .testTag("report-project-breadcrumb"),
                ),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(
                    context,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (onOpenProject != null) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            StatusPill(statusText, statusTone)
        }
    }
}

/** Keep both actions legible at a large system font, even on narrow devices. */
@Composable
internal fun WorkspaceActions(
    captureEnabled: Boolean,
    onCapture: () -> Unit,
    onPreview: () -> Unit,
) {
    val capture: @Composable (Modifier) -> Unit = { modifier ->
        Button(
            onClick = onCapture,
            enabled = captureEnabled,
            modifier = modifier.heightIn(min = 52.dp).testTag("open-camera"),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
            shape = UiShape.tile,
        ) {
            WorkspaceIcon(camera = true)
            Spacer(Modifier.width(UiSpace.sm))
            Text("Ambil foto", fontWeight = FontWeight.SemiBold)
        }
    }
    val preview: @Composable (Modifier) -> Unit = { modifier ->
        OutlinedButton(
            onClick = onPreview,
            modifier = modifier.heightIn(min = 52.dp).testTag("open-report-preview"),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
            shape = UiShape.tile,
        ) {
            WorkspaceIcon(camera = false)
            Spacer(Modifier.width(UiSpace.sm))
            Text("Lihat laporan", fontWeight = FontWeight.SemiBold)
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth.value < 280f * LocalDensity.current.fontScale) {
            Column(verticalArrangement = Arrangement.spacedBy(UiSpace.sm)) {
                capture(Modifier.fillMaxWidth())
                preview(Modifier.fillMaxWidth())
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(UiSpace.sm)) {
                capture(Modifier.weight(1f))
                preview(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun WorkspaceIcon(camera: Boolean) {
    val ink = LocalContentColor.current
    Canvas(Modifier.size(20.dp)) {
        val unit = size.width / 20f
        val line = 1.6f * unit
        val corner = CornerRadius(2 * unit)
        if (camera) {
            drawRoundRect(ink, Offset(unit, 5 * unit), Size(18 * unit, 12 * unit), corner, style = Stroke(line))
            drawCircle(ink, 3.5f * unit, Offset(10 * unit, 11 * unit), style = Stroke(line))
            drawLine(ink, Offset(6 * unit, 2.5f * unit), Offset(14 * unit, 2.5f * unit), line)
        } else {
            drawRoundRect(ink, Offset(3 * unit, unit), Size(14 * unit, 18 * unit), corner, style = Stroke(line))
            for (y in listOf(6, 10, 14)) {
                val right = if (y == 14) 11 else 14
                drawLine(ink, Offset(6 * unit, y * unit), Offset(right * unit, y * unit), line)
            }
        }
    }
}

/** Photo, sequence and caption are a single accessible action. Never cover the evidence stamp. */
@Composable
internal fun WorkspacePhotoRow(
    photos: List<PhotoEntity>,
    startIndex: Int,
    total: Int,
    onOpen: (PhotoEntity) -> Unit,
    thumbnail: @Composable (PhotoEntity, Int) -> Unit,
) {
    val stack = total == 1 || LocalDensity.current.fontScale >= 1.4f
    fun aspect(photo: PhotoEntity): Float {
        val rotated = photo.orientationDegrees == 90 || photo.orientationDegrees == 270
        val width = if (rotated) photo.pixelHeight else photo.pixelWidth
        val height = if (rotated) photo.pixelWidth else photo.pixelHeight
        return (width.toFloat() / height.coerceAtLeast(1)).coerceIn(0.72f, 1.8f)
    }
    // A mixed pair gets a shared frame height. Fit, never crop, the sealed image inside it.
    val rowAspect = photos.map(::aspect).average().toFloat()
    val tile: @Composable (Int, PhotoEntity, Modifier) -> Unit = { offset, photo, modifier ->
        val index = startIndex + offset
        val category = when (photo.categoryId) {
            "BEFORE" -> "Sebelum"
            "PROCESS" -> "Proses"
            "AFTER" -> "Sesudah"
            else -> null
        }
        Column(
            modifier = modifier
                .clip(UiShape.tile)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, UiShape.tile)
                .clickable(role = Role.Button, onClickLabel = "Buka foto") { onOpen(photo) }
                .testTag("photo-strip-${photo.id}"),
        ) {
            Box(Modifier.fillMaxWidth().aspectRatio(if (stack) aspect(photo) else rowAspect)) {
                thumbnail(photo, index)
            }
            Column(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        if (category == null) "Foto ${index + 1}" else "${index + 1}.",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (category != null) {
                        Text(
                            category,
                            color = MaterialTheme.colorScheme.primary,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                photo.caption?.takeIf { it.isNotBlank() }?.let { caption ->
                    Text(
                        caption,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
    if (stack) {
        Column(verticalArrangement = Arrangement.spacedBy(UiSpace.md)) {
            photos.forEachIndexed { i, photo -> tile(i, photo, Modifier.fillMaxWidth()) }
        }
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(UiSpace.md)) {
            photos.forEachIndexed { i, photo -> tile(i, photo, Modifier.weight(1f)) }
            if (photos.size == 1) Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
fun MenuAction(
    text: String,
    destructive: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = {
            Text(
                text,
                color = when {
                    !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                    destructive -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurface
                },
            )
        },
        enabled = enabled,
        onClick = onClick,
    )
}

/** Bottom action bar: one filled primary, one text secondary, always reachable. */
@Composable
fun ActionBar(
    primaryLabel: String,
    onPrimary: () -> Unit,
    primaryTag: String,
    primaryEnabled: Boolean = true,
    secondaryLabel: String?,
    secondaryTag: String?,
    onSecondary: (() -> Unit)?,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        shadowElevation = 8.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = UiSpace.lg, vertical = UiSpace.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(UiSpace.md),
        ) {
            androidx.compose.material3.Button(
                onClick = onPrimary,
                enabled = primaryEnabled,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).semantics { contentDescription = primaryLabel }
                    .then(Modifier),
                shape = RoundedCornerShape(14.dp),
            ) { Text(primaryLabel, fontWeight = FontWeight.SemiBold) }
            if (secondaryLabel != null && onSecondary != null) {
                androidx.compose.material3.TextButton(
                    onClick = onSecondary,
                    modifier = Modifier.heightIn(min = 48.dp),
                ) { Text(secondaryLabel, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

/** Single entry point to all report information, with a one-line completeness summary. */
@Composable
fun DetailEntryRow(
    title: String,
    summary: String,
    needsAttention: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(UiShape.row)
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, UiShape.row)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = UiSpace.lg, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(UiSpace.md),
    ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(
                summary,
                style = MaterialTheme.typography.bodySmall,
                color = if (needsAttention) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            if (needsAttention) "Isi" else "Ubah",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/** Empty photo state: one sentence, one move. */
@Composable
fun EmptyPhotosState(onImport: (() -> Unit)?) {
    Column(
        modifier = Modifier.fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerLow, UiShape.row)
            .padding(horizontal = UiSpace.lg, vertical = UiSpace.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(UiSpace.sm),
    ) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                WorkspaceIcon(camera = true)
            }
        }
        Text("Belum ada foto", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(
            "Ambil foto pertama untuk mulai menyusun laporan.",
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(UiSpace.sm))
        if (onImport != null) {
            OutlinedButton(onClick = onImport, shape = UiShape.tile, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Impor dari galeri")
            }
        }
    }
}

/** Compact sheet used for warnings and secondary actions. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppSheet(onDismiss: () -> Unit, content: @Composable () -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, shape = UiShape.sheet) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(
                start = UiSpace.lg, end = UiSpace.lg, bottom = UiSpace.xl,
            ),
            verticalArrangement = Arrangement.spacedBy(UiSpace.md),
        ) { content() }
    }
}
