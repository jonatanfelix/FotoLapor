package com.fotolapor.poc.report

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/** Shared white/emerald field-work palette; nested template routes reuse the same tokens. */
@Composable
internal fun TemplateWorkspaceTheme(content: @Composable () -> Unit) {
    val base = MaterialTheme.colorScheme
    val dark = base.background.luminance() < 0.5f
    val colors = if (dark) {
        base.copy(
            primary = Color(0xFF79D7B1),
            onPrimary = Color(0xFF003829),
            primaryContainer = Color(0xFF15513E),
            onPrimaryContainer = Color(0xFFC7F2DD),
            secondary = Color(0xFFFFB897),
            onSecondary = Color(0xFF54220A),
            secondaryContainer = Color(0xFF71391F),
            onSecondaryContainer = Color(0xFFFFDBCA),
            background = Color(0xFF101B17),
            onBackground = Color(0xFFE4EEE8),
            surface = Color(0xFF17231E),
            onSurface = Color(0xFFE4EEE8),
            surfaceDim = Color(0xFF101B17),
            surfaceBright = Color(0xFF29382F),
            surfaceContainerLowest = Color(0xFF0B1511),
            surfaceContainerLow = Color(0xFF17231E),
            surfaceContainer = Color(0xFF1C2A23),
            surfaceContainerHigh = Color(0xFF25342D),
            surfaceContainerHighest = Color(0xFF2E3D35),
            surfaceTint = Color(0xFF79D7B1),
            surfaceVariant = Color(0xFF24352D),
            onSurfaceVariant = Color(0xFFB9CCC1),
            outline = Color(0xFF63796E),
            outlineVariant = Color(0xFF3D5147),
        )
    } else {
        base.copy(
            primary = Color(0xFF087A59),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFD9F2E7),
            onPrimaryContainer = Color(0xFF073D2D),
            secondary = Color(0xFF2477A7),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFE4F2FA),
            onSecondaryContainer = Color(0xFF123B55),
            background = Color(0xFFF6F8F6),
            onBackground = Color(0xFF18251F),
            surface = Color.White,
            onSurface = Color(0xFF18251F),
            surfaceDim = Color(0xFFE1EAE5),
            surfaceBright = Color.White,
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = Color.White,
            surfaceContainer = Color.White,
            surfaceContainerHigh = Color(0xFFF1F6F3),
            surfaceContainerHighest = Color(0xFFE8F0EB),
            surfaceTint = Color(0xFF087A59),
            surfaceVariant = Color(0xFFEEF4F1),
            onSurfaceVariant = Color(0xFF596B62),
            outline = Color(0xFFB9C9C0),
            outlineVariant = Color(0xFFD8E2DC),
        )
    }
    MaterialTheme(colorScheme = colors, content = content)
}

@Composable
internal fun TemplateSectionHeading(
    number: String,
    title: String,
    description: String? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
            Box(Modifier.size(32.dp), contentAlignment = Alignment.Center) {
                Text(
                    text = number,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Column(
            modifier = Modifier.padding(top = 1.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            description?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
