package com.fotolapor.poc.report.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState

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
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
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
        // Controls row first: back and overflow keep a predictable 48dp target.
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
            Spacer(Modifier.weight(1f))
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
        // Title block: one title, one context line, one status pill.
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = UiSpace.lg),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(UiSpace.sm),
            ) {
                Box(
                    modifier = Modifier.weight(1f, fill = false).then(
                        if (onOpenProject == null) Modifier else Modifier
                            .clickable(onClickLabel = "Buka proyek", onClick = onOpenProject)
                            .heightIn(min = 48.dp)
                            .testTag("report-project-breadcrumb"),
                    ),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(
                        context,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (onOpenProject != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                StatusPill(statusText, statusTone)
            }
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
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onClick)
            .padding(horizontal = UiSpace.lg, vertical = 14.dp),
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
            "Isi",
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
        modifier = Modifier.fillMaxWidth().padding(vertical = UiSpace.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(UiSpace.sm),
    ) {
        Text("Belum ada foto", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        Text(
            "Ambil foto pertama untuk mulai menyusun laporan.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(UiSpace.sm))
        if (onImport != null) {
            androidx.compose.material3.TextButton(onClick = onImport) { Text("Impor dari galeri") }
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
