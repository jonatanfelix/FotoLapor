@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.fotolapor.poc.report

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import com.fotolapor.poc.report.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.selection.selectable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Compose scope prevents issuing two competing writes from the same sheet. Database
 * transactions still validate stale IDs, versions and the unique active slot. */
internal class AutoActions(private val scope: CoroutineScope) {
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)

    fun run(fallback: String = "Belum tersimpan. Coba lagi.", block: suspend () -> Unit) {
        if (busy) return
        busy = true
        message = null
        scope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                val hint = if (error is IllegalStateException || error is IllegalArgumentException) {
                    error.message?.takeIf { it.length <= 140 && it.endsWith(".") &&
                        !it.contains("Exception") && !it.contains("SQLite") }
                } else null
                message = hint ?: fallback
            } finally {
                busy = false
            }
        }
    }
}

@Composable
internal fun rememberAutoActions(): AutoActions {
    val scope = rememberCoroutineScope()
    return remember(scope) { AutoActions(scope) }
}

@Composable
internal fun AutoField(
    value: String, name: String, tag: String, limit: Int,
    multiline: Boolean = false, hint: String? = null, onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { if (it.length <= limit) onChange(it) },
        label = { Text(name) },
        placeholder = if (hint != null) ({ Text(hint) }) else null,
        modifier = Modifier.fillMaxWidth().testTag(tag),
        singleLine = !multiline, minLines = if (multiline) 2 else 1, maxLines = if (multiline) 5 else 1,
        shape = MaterialTheme.shapes.medium,
    )
}

@Composable
internal fun AutoSheet(
    title: String, action: String, tag: String, actions: AutoActions,
    onClose: () -> Unit, onSave: () -> Unit, saveEnabled: Boolean = true,
    body: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = { if (!actions.busy) onClose() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing).imePadding()
                .padding(horizontal = 10.dp, vertical = 8.dp).widthIn(max = 510.dp).fillMaxWidth(),
        ) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
                Column(
                    Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())
                        .padding(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    content = body,
                )
                actions.message?.let { BetaNotice(it) }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = onClose, enabled = !actions.busy,
                        modifier = Modifier.heightIn(min = 48.dp).weight(1f, false),
                    ) { Text("Batal") }
                    Button(
                        onClick = onSave, enabled = saveEnabled && !actions.busy,
                        modifier = Modifier.heightIn(min = 48.dp).testTag(tag).weight(2f, false),
                    ) { Text(if (actions.busy) "Menyimpan…" else action) }
                }
            }
        }
    }
}

@Composable
internal fun AutoLaporBar(
    repository: AutoLaporRepository,
    state: AutoLaporState,
    busy: Boolean,
    onReview: (String) -> Unit,
    onStageChanging: (Boolean) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val actions = rememberAutoActions()
    val active = state.active ?: return
    val visibleStage = rememberUpdatedState(active.stageId)
    val enabled = !busy && !actions.busy && state.failure == null
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                active.options.displayStages.forEach { (id, label) ->
                    val count = active.counts.getValue(id)
                    CameraPill("$label $count", "auto-stage-${id.lowercase()}", enabled, id == active.stageId,
                        "$label, $count foto" + if (count == 0) ", kosong" else "",
                    ) {
                        if (!actions.busy && id != active.stageId) {
                            // Block a same-frame shutter tap as well as taps between the
                            // transaction commit and the new stage appearing on screen.
                            onStageChanging(true)
                            actions.run {
                                try {
                                    repository.stage(active.report.id, id)
                                    val seen = withTimeoutOrNull(5_000) {
                                        snapshotFlow { visibleStage.value }.first { it == id }
                                    }
                                    if (seen == null) {
                                        repository.retry()
                                        error("Tahap berubah. Periksa tahap sebelum memotret.")
                                    }
                                } finally {
                                    onStageChanging(false)
                                }
                            }
                        }
                    }
                }
            }
            CameraPill(
                "Cek · ${active.photos.size}", "auto-review", enabled, true,
                "Selesai dokumentasi, periksa draf ${active.photos.size} foto",
            ) { onReview(active.report.id) }
        }
        actions.message?.let { BetaNotice(it) }
    }
}

@Composable
private fun CameraPill(
    label: String, tag: String, enabled: Boolean, chosen: Boolean,
    accessibility: String = label, action: () -> Unit,
) {
    Surface(
        color = if (chosen) Color(0xFFCBEBC2) else Color(0xFF2B403D),
        contentColor = if (chosen) Color(0xFF0F3022) else Color.White,
        shape = CircleShape,
        modifier = Modifier.heightIn(min = 48.dp).testTag(tag)
            .selectable(selected = chosen, enabled = enabled, role = Role.Button, onClick = action)
            .semantics { contentDescription = accessibility },
    ) {
        Box(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@Composable
internal fun AutoStartSheet(
    repository: AutoLaporRepository, state: AutoLaporState, actions: AutoActions,
    close: () -> Unit, onCreated: (String) -> Unit,
) {
    ReportCreationGateway(repository, state, actions, onCancel = { close() }) {
        onCreated(repository.createReport(it))
    }
}
