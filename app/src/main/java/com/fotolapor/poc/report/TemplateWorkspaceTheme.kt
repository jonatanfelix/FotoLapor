package com.fotolapor.poc.report

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Buku Lapangan: warm paper surfaces, forest actions, olive confirmations. */
private val FieldBookShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

private val FieldBookTypography = Typography(
    headlineLarge = TextStyle(fontSize = 26.sp, lineHeight = 32.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.45f).sp),
    headlineMedium = TextStyle(fontSize = 23.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.35f).sp),
    headlineSmall = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2f).sp),
    titleLarge = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 17.sp, fontWeight = FontWeight.SemiBold),
    labelSmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold),
)

/** Warm paper, forest-green actions, and clay secondary accents. Preserve semantic errors from the base theme. */
internal fun fieldBookColors(base: ColorScheme): ColorScheme =
    if (base.background.luminance() < 0.5f) {
        base.copy(
            primary = Color(0xFFB5D5B8),
            onPrimary = Color(0xFF173927),
            primaryContainer = Color(0xFF31483A),
            onPrimaryContainer = Color(0xFFDCE9D8),
            secondary = Color(0xFFE1B59A),
            onSecondary = Color(0xFF4B2D21),
            secondaryContainer = Color(0xFF523B2D),
            onSecondaryContainer = Color(0xFFF5DCCB),
            tertiary = Color(0xFFBAD39F),
            onTertiary = Color(0xFF243C1A),
            tertiaryContainer = Color(0xFF33492B),
            onTertiaryContainer = Color(0xFFDEECCD),
            background = Color(0xFF151A16),
            onBackground = Color(0xFFF2EDE1),
            surface = Color(0xFF202720),
            onSurface = Color(0xFFF2EDE1),
            surfaceDim = Color(0xFF141914),
            surfaceBright = Color(0xFF39433A),
            surfaceContainerLowest = Color(0xFF101511),
            surfaceContainerLow = Color(0xFF1B211B),
            surfaceContainer = Color(0xFF242C24),
            surfaceContainerHigh = Color(0xFF2B352C),
            surfaceContainerHighest = Color(0xFF344036),
            surfaceTint = Color(0xFFB5D5B8),
            surfaceVariant = Color(0xFF394437),
            onSurfaceVariant = Color(0xFFC4CBB9),
            outline = Color(0xFF9FA995),
            outlineVariant = Color(0xFF495646),
            inverseSurface = Color(0xFFE8ECE0),
            inverseOnSurface = Color(0xFF263328),
            inversePrimary = Color(0xFF28513C),
        )
    } else {
        base.copy(
            primary = Color(0xFF244838),
            onPrimary = Color(0xFFFFFFFF),
            primaryContainer = Color(0xFFDCE9D8),
            onPrimaryContainer = Color(0xFF213D2E),
            secondary = Color(0xFF724A38),
            onSecondary = Color(0xFFFFFFFF),
            secondaryContainer = Color(0xFFF0DFD0),
            onSecondaryContainer = Color(0xFF533529),
            tertiary = Color(0xFF3E592D),
            onTertiary = Color(0xFFFFFFFF),
            tertiaryContainer = Color(0xFFDDE9CF),
            onTertiaryContainer = Color(0xFF344C25),
            background = Color(0xFFF5F0E7),
            onBackground = Color(0xFF242820),
            surface = Color(0xFFFFFBF3),
            onSurface = Color(0xFF242820),
            surfaceDim = Color(0xFFE6DFD0),
            surfaceBright = Color(0xFFFFFBF3),
            surfaceContainerLowest = Color(0xFFFFFDF8),
            surfaceContainerLow = Color(0xFFFAF5EB),
            surfaceContainer = Color(0xFFF2EBDE),
            surfaceContainerHigh = Color(0xFFEBE3D3),
            surfaceContainerHighest = Color(0xFFE5DBCA),
            surfaceTint = Color(0xFF244838),
            surfaceVariant = Color(0xFFEDE5D6),
            onSurfaceVariant = Color(0xFF4E5548),
            outline = Color(0xFF6C7363),
            outlineVariant = Color(0xFFD7CDBB),
            inverseSurface = Color(0xFF27332A),
            inverseOnSurface = Color(0xFFF6F1E6),
            inversePrimary = Color(0xFFB5D5B8),
        )
    }
@Composable
internal fun TemplateWorkspaceTheme(content: @Composable () -> Unit) {
    val base = MaterialTheme.colorScheme
    val colors = remember(base) { fieldBookColors(base) }
    MaterialTheme(colorScheme = colors, typography = FieldBookTypography, shapes = FieldBookShapes, content = content)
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
        Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.primaryContainer) {
            Box(
                Modifier.sizeIn(minWidth = 32.dp, minHeight = 32.dp).padding(horizontal = 5.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = number,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Column(
            modifier = Modifier.weight(1f).padding(top = 1.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            description?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
