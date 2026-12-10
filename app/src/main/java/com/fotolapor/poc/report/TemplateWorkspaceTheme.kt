package com.fotolapor.poc.report

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * FigCraft HOME_C Visual System V2 tokens (figcraft-mcp-test/home-c-revision/review/design-tokens-v2.json):
 * emerald #0F7B5A on canvas #F5F8F6, navy text #101828, muted #475467, border #E4E7EC,
 * card radius 20, button radius 12, screen title 22 bold, report title 18 bold.
 */
private val FigCraftShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private val FigCraftTypography = Typography(
    headlineLarge = TextStyle(fontSize = 24.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold),
    headlineMedium = TextStyle(fontSize = 22.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold),
    headlineSmall = TextStyle(fontSize = 19.sp, lineHeight = 24.sp, fontWeight = FontWeight.Bold),
    titleLarge = TextStyle(fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Bold),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold),
)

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
            primary = Color(0xFF0F7B5A),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFE8F5F0),
            onPrimaryContainer = Color(0xFF0B3D2E),
            secondary = Color(0xFF475467),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFF0F4F2),
            onSecondaryContainer = Color(0xFF101828),
            background = Color(0xFFF5F8F6),
            onBackground = Color(0xFF101828),
            surface = Color.White,
            onSurface = Color(0xFF101828),
            surfaceDim = Color(0xFFE9EFEA),
            surfaceBright = Color.White,
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = Color.White,
            surfaceContainer = Color.White,
            surfaceContainerHigh = Color(0xFFF0F4F2),
            surfaceContainerHighest = Color(0xFFECF2EE),
            surfaceTint = Color(0xFF0F7B5A),
            surfaceVariant = Color(0xFFF0F4F2),
            onSurfaceVariant = Color(0xFF475467),
            outline = Color(0xFFD0D5DD),
            outlineVariant = Color(0xFFE4E7EC),
        )
    }
    MaterialTheme(colorScheme = colors, typography = FigCraftTypography, shapes = FigCraftShapes, content = content)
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
