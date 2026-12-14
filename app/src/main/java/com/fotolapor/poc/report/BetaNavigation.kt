package com.fotolapor.poc.report

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.List
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.report.data.ReportDraft

internal enum class ReportTool { PROJECTS, TEMPLATES, SETTINGS }

// The snapshot survives a cold session load and malformed or missing session rows.
// Never fall back to editing an automatic job with the legacy project controls.
internal fun ReportDraft.isSessionSnapshot(): Boolean =
    autoLaporJson.isNotEmpty() || templateId.startsWith("builtin.auto.")

internal enum class BetaTab(val label: String) {
    CAMERA("Kamera"), PHOTOS("Foto"), REPORTS("Laporan"),
}

/** Only mount the visible destination: CameraX must unbind when switching to Foto. */
@Composable
internal fun BetaShell(
    tab: BetaTab,
    onSelect: (BetaTab) -> Unit,
    navigationEnabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val state = rememberSaveableStateHolder()
    val keyboardOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            state.SaveableStateProvider(tab.name) { content() }
        }
        if (!keyboardOpen) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Surface(color = MaterialTheme.colorScheme.surface) {
                Row(
                    Modifier.fillMaxWidth().selectableGroup().padding(horizontal = 4.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BetaTab.entries.forEach { destination ->
                        val selected = destination == tab
                        val colors = MaterialTheme.colorScheme
                        Surface(
                            modifier = Modifier.weight(1f).padding(horizontal = 2.dp),
                            shape = MaterialTheme.shapes.medium,
                            color = if (selected) colors.primaryContainer else colors.surface,
                            contentColor = if (selected) colors.onPrimaryContainer else colors.onSurfaceVariant,
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)
                                    .testTag("beta-tab-${destination.name.lowercase()}")
                                    .selectable(
                                        selected = selected,
                                        enabled = navigationEnabled,
                                        role = Role.Tab,
                                        onClick = { if (!selected) onSelect(destination) },
                                    ).padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                when (destination) {
                                    BetaTab.CAMERA -> FieldCameraIcon()
                                    BetaTab.PHOTOS -> PhotoFrameIcon()
                                    BetaTab.REPORTS -> Icon(Icons.Filled.List, contentDescription = null)
                                }
                                Text(destination.label, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PhotoFrameIcon() {
    val ink = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val u = size.minDimension / 24f
        drawRoundRect(
            ink, Offset(2.5f * u, 3.5f * u), Size(19 * u, 17 * u), CornerRadius(3 * u),
            style = Stroke(width = 2 * u),
        )
        drawCircle(ink, 1.7f * u, Offset(8 * u, 9 * u))
        drawLine(ink, Offset(7 * u, 20 * u), Offset(15 * u, 12 * u), 2 * u, StrokeCap.Round)
        drawLine(ink, Offset(15 * u, 12 * u), Offset(21 * u, 18 * u), 2 * u, StrokeCap.Round)
    }
}

/** A recoverable read failure must never look like an empty library. */
@Composable
internal fun BetaNotice(message: String, onRetry: (() -> Unit)? = null) {
    Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.secondaryContainer) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(message, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            if (onRetry != null) {
                TextButton(onClick = onRetry, modifier = Modifier.heightIn(min = 48.dp).testTag("beta-retry")) {
                    Text("Muat ulang")
                }
            }
        }
    }
}

@Composable
internal fun BetaReports(
    reports: List<ReportDraft>,
    onOpenReport: (String) -> Unit,
    onChoosePhotos: () -> Unit,
    onOpenProjects: () -> Unit,
    onNewReport: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenProfile: () -> Unit = {},
    activeReportId: String? = null,
    pausedReportIds: Set<String> = emptySet(),
    completedReportIds: Set<String> = emptySet(),
    onLoadingSessions: Boolean = false,
    loading: Boolean = false,
    message: String? = null,
    onRetry: () -> Unit = {},
    busy: Boolean = false,
) {
    val enabled = !busy && !loading && !onLoadingSessions && message == null
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    LazyColumn(
        modifier = Modifier.fillMaxSize().testTag("beta-reports"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Text("Laporan", style = type.headlineLarge, modifier = Modifier.semantics { heading() })
        }
        item {
            Button(
                onClick = onNewReport,
                enabled = enabled,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("beta-new-report"),
            ) { Text("Buat laporan baru", style = type.titleMedium) }
        }
        item {
            OutlinedButton(
                onClick = onChoosePhotos,
                enabled = !busy,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("beta-choose-photos"),
            ) { Text("Pilih foto dari galeri") }
        }
        item {
            // Do not force long Indonesian labels into narrow, equal-width columns.
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                val stack = maxWidth < 344.dp || LocalDensity.current.fontScale > 1.25f
                val tools: @Composable (Modifier) -> Unit = { slot ->
                    OutlinedButton(onClick = onOpenProfile, enabled = !busy,
                        modifier = slot.heightIn(min = 48.dp).testTag("autolapor-open-profile")) {
                        Text("Profil & preset")
                    }
                    OutlinedButton(onClick = onOpenSettings, enabled = !busy,
                        modifier = slot.heightIn(min = 48.dp).testTag("reports-settings")) {
                        Text("Pengaturan")
                    }
                }
                if (stack) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    tools(Modifier.fillMaxWidth())
                } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    tools(Modifier.weight(1f))
                }
            }
        }
        item {
            TextButton(onClick = onOpenProjects, enabled = !busy,
                modifier = Modifier.heightIn(min = 48.dp).testTag("reports-projects")) {
                Text("Proyek")
            }
        }
        if (loading || onLoadingSessions) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
        if (message != null) item { BetaNotice(message, if (!busy && !loading) onRetry else null) }
        if (reports.isNotEmpty()) {
            item {
                Text(
                    "Tersimpan", style = type.titleMedium,
                    modifier = Modifier.padding(top = 8.dp).semantics { heading() },
                )
            }
        } else if (enabled && message == null) {
            item {
                Text(
                    "Belum ada laporan. Mulai dengan kamera atau pilih foto dari galeri.",
                    style = type.bodyMedium, color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp),
                )
            }
        }
        items(reports, key = { it.id }) { report ->
            Surface(color = colors.surface, shape = MaterialTheme.shapes.medium) {
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("beta-report-${report.id}")
                        .clickable(enabled = enabled, role = Role.Button) { onOpenReport(report.id) }
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(report.title, style = type.titleMedium)
                        val status = when (report.id) {
                            activeReportId -> "Aktif"
                            in pausedReportIds -> "Dijeda"
                            in completedReportIds -> "Dokumentasi selesai"
                            else -> null
                        }
                        Text(listOfNotNull(report.jobDate.takeIf { it.isNotBlank() }, status).joinToString(" · "),
                            style = type.bodySmall, color = colors.onSurfaceVariant)
                    }
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = colors.primary)
                }
            }
        }
    }
}
