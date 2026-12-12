package com.fotolapor.poc.report

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

/** A single prominent next step, determined by the same scoped destination as the camera. */
@Composable
internal fun DashboardActions(
    activeTitle: String?,
    cameraEnabled: Boolean,
    onCapture: () -> Unit,
    onCreate: () -> Unit,
) {
    val capture = Modifier.testTag("dashboard-capture")
    val create = Modifier.testTag("dashboard-create-report")
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        val resume = activeTitle != null
        Button(
            onClick = if (resume) onCapture else onCreate,
            enabled = !resume || cameraEnabled,
            modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp).then(
                if (resume) capture.semantics { contentDescription = "Ambil foto untuk $activeTitle" }
                else create,
            ),
            shape = MaterialTheme.shapes.small,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (resume) FieldCameraIcon() else Icon(Icons.Filled.Add, contentDescription = null)
                Text(if (resume) "Ambil foto" else "Buat laporan", style = MaterialTheme.typography.titleMedium)
            }
        }
        TextButton(
            onClick = if (resume) onCreate else onCapture,
            enabled = resume || cameraEnabled,
            modifier = Modifier.heightIn(min = 48.dp).then(if (resume) create else capture),
        ) {
            Text(if (resume) "Buat laporan" else "Ambil foto · pilih laporan dulu")
        }
    }
}

/** Vector strokes instead of platform-specific emoji. The containing action supplies its name. */
@Composable
internal fun FieldCameraIcon() {
    val ink = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val u = size.minDimension / 24f
        val pen = Stroke(width = 2 * u)
        drawRoundRect(ink, Offset(2 * u, 6 * u), Size(20 * u, 14 * u), CornerRadius(3 * u), style = pen)
        drawCircle(ink, radius = 4 * u, center = Offset(12 * u, 13 * u), style = pen)
        drawRoundRect(ink, Offset(8 * u, 3 * u), Size(8 * u, 3 * u), CornerRadius(u))
    }
}

@Composable
internal fun FieldTemplateIcon() {
    val ink = LocalContentColor.current
    Canvas(Modifier.size(24.dp)) {
        val u = size.minDimension / 24f
        drawRoundRect(ink, Offset(3 * u, 3 * u), Size(18 * u, 18 * u), CornerRadius(2 * u),
            style = Stroke(width = 2 * u))
        drawLine(ink, Offset(3 * u, 9 * u), Offset(21 * u, 9 * u), 2 * u)
        drawLine(ink, Offset(11 * u, 9 * u), Offset(11 * u, 21 * u), 2 * u)
    }
}
