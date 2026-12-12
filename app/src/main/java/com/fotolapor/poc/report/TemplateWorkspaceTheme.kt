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

/** Buku Lapangan: quiet paper surfaces, cobalt actions, teal confirmations. */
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

/** Derive from the mode selected in app settings, including an override of system dark mode. */
internal fun fieldBookColors(base: ColorScheme): ColorScheme =
    if (base.background.luminance() < 0.5f) {
        base.copy(
            primary = Color(0xFFA9C4FF),
            onPrimary = Color(0xFF082A63),
            primaryContainer = Color(0xFF203F78),
            onPrimaryContainer = Color(0xFFDFEAFF),
            secondary = Color(0xFFBACAE5),
            onSecondary = Color(0xFF1F3049),
            secondaryContainer = Color(0xFF2C3C56),
            onSecondaryContainer = Color(0xFFE1EBFF),
            tertiary = Color(0xFF76DCC8),
            onTertiary = Color(0xFF00382E),
            tertiaryContainer = Color(0xFF0F5046),
            onTertiaryContainer = Color(0xFFAAF6E5),
            background = Color(0xFF0E1523),
            onBackground = Color(0xFFEDF2FC),
            surface = Color(0xFF172338),
            onSurface = Color(0xFFEDF2FC),
            surfaceDim = Color(0xFF0E1523),
            surfaceBright = Color(0xFF35435C),
            surfaceContainerLowest = Color(0xFF0A111D),
            surfaceContainerLow = Color(0xFF141F32),
            surfaceContainer = Color(0xFF19263C),
            surfaceContainerHigh = Color(0xFF22314A),
            surfaceContainerHighest = Color(0xFF2B3C58),
            surfaceTint = Color(0xFFA9C4FF),
            surfaceVariant = Color(0xFF25354E),
            onSurfaceVariant = Color(0xFFC0CDE3),
            outline = Color(0xFF90A2BF),
            outlineVariant = Color(0xFF3A4B67),
            inverseSurface = Color(0xFFE5EDFC),
            inverseOnSurface = Color(0xFF17233A),
            inversePrimary = Color(0xFF2456D3),
        )
    } else {
        base.copy(
            primary = Color(0xFF2456D3),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFE4ECFF),
            onPrimaryContainer = Color(0xFF123E9F),
            secondary = Color(0xFF465D80),
            onSecondary = Color.White,
            secondaryContainer = Color(0xFFE7EDF7),
            onSecondaryContainer = Color(0xFF243C5E),
            tertiary = Color(0xFF006C5F),
            onTertiary = Color.White,
            tertiaryContainer = Color(0xFFD5F6EE),
            onTertiaryContainer = Color(0xFF004F45),
            background = Color(0xFFF5F7FB),
            onBackground = Color(0xFF17233A),
            surface = Color.White,
            onSurface = Color(0xFF17233A),
            surfaceDim = Color(0xFFE0E7F2),
            surfaceBright = Color.White,
            surfaceContainerLowest = Color.White,
            surfaceContainerLow = Color.White,
            surfaceContainer = Color(0xFFF0F4FA),
            surfaceContainerHigh = Color(0xFFEAF0F9),
            surfaceContainerHighest = Color(0xFFE2E9F5),
            surfaceTint = Color(0xFF2456D3),
            surfaceVariant = Color(0xFFEBF0F8),
            onSurfaceVariant = Color(0xFF485A76),
            outline = Color(0xFF71819A),
            outlineVariant = Color(0xFFD7E0EE),
            inverseSurface = Color(0xFF17233A),
            inverseOnSurface = Color(0xFFF5F7FB),
            inversePrimary = Color(0xFFA9C4FF),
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
