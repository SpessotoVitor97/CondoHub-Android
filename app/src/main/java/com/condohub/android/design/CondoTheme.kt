package com.condohub.android.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
data class CondoColors(
    val brandPrimary: Color,
    val background: Color,
    val secondaryBackground: Color,
    val tertiaryBackground: Color,
    val text: Color,
    val secondaryText: Color,
    val tertiaryText: Color,
    val cardBackground: Color,
    val divider: Color,
) {
    val border get() = divider.copy(alpha = 0.65f)
    val brandFill = Color(0xFF1F4F45)
    val brandBlue get() = brandPrimary
    val brandGreen = Color(0xFF4F7A5C)
    val brandOrange = Color(0xFFBA7538)
    val brandRed = Color(0xFFBA4F3D)
    val brandPurple = Color(0xFF73636E)
    val success get() = brandGreen
    val warning get() = brandOrange
    val error get() = brandRed
    val info get() = brandPrimary
    val primaryGradient get() = Brush.linearGradient(listOf(brandFill, Color(0xFF386E5C)))
    val successGradient get() = Brush.linearGradient(listOf(brandGreen, Color(0xFF385E47)))
    val warningGradient get() = Brush.linearGradient(listOf(brandOrange, Color(0xFF965729)))
    val errorGradient get() = Brush.linearGradient(listOf(brandRed, Color(0xFF8C382E)))
}

private val light = CondoColors(
    Color(0xFF1F4F45), Color(0xFFF5F2EB), Color(0xFFEBEBDE), Color(0xFFE0E3D4),
    Color(0xFF1A2B24), Color(0xFF5C6E63), Color(0xFF859187), Color(0xFFFCFBF2), Color(0xFFD6DBCF),
)
private val dark = CondoColors(
    Color(0xFF8FCCB0), Color(0xFF121F1A), Color(0xFF1C2E26), Color(0xFF293B33),
    Color(0xFFEDEDDC), Color(0xFFB0BFB3), Color(0xFF82968A), Color(0xFF1F3029), Color(0xFF3D4F45),
)
private val LocalCondoColors = staticCompositionLocalOf { light }

object Spacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 16.dp
    val lg = 24.dp
    val xl = 32.dp
    val xxl = 48.dp
    val page = 22.dp
    val section = 30.dp
}

object CornerRadius {
    val sm = 10.dp
    val md = 16.dp
    val lg = 22.dp
    val xl = 30.dp
    val full = RoundedCornerShape(percent = 50)
}

object CondoTypography {
    private fun heading(size: Int, weight: FontWeight = FontWeight.Bold) =
        TextStyle(fontFamily = FontFamily.Serif, fontWeight = weight, fontSize = size.sp, lineHeight = (size + 6).sp)

    val largeTitle = heading(34)
    val title1 = heading(28)
    val title2 = heading(22)
    val title3 = heading(20, FontWeight.SemiBold)
    val sectionTitle = title3
    val headline = TextStyle(fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold)
    val body = TextStyle(fontSize = 17.sp, lineHeight = 23.sp)
    val callout = TextStyle(fontSize = 16.sp, lineHeight = 22.sp)
    val subheadline = TextStyle(fontSize = 15.sp, lineHeight = 20.sp)
    val footnote = TextStyle(fontSize = 13.sp, lineHeight = 18.sp)
    val caption1 = TextStyle(fontSize = 12.sp, lineHeight = 16.sp)
    val caption2 = TextStyle(fontSize = 11.sp, lineHeight = 15.sp)
    val data = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp)
}

object CondoTheme {
    val colors: CondoColors @Composable get() = LocalCondoColors.current
}

@Composable
fun CondoTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val colors = if (darkTheme) dark else light
    val onPrimary = if (darkTheme) dark.background else Color.White
    val scheme = if (darkTheme) darkColorScheme(
        primary = colors.brandPrimary, onPrimary = onPrimary,
        background = colors.background, onBackground = colors.text,
        surface = colors.cardBackground, onSurface = colors.text,
        surfaceVariant = colors.secondaryBackground, onSurfaceVariant = colors.secondaryText,
        outline = colors.divider, error = colors.error,
    ) else lightColorScheme(
        primary = colors.brandPrimary, onPrimary = onPrimary,
        background = colors.background, onBackground = colors.text,
        surface = colors.cardBackground, onSurface = colors.text,
        surfaceVariant = colors.secondaryBackground, onSurfaceVariant = colors.secondaryText,
        outline = colors.divider, error = colors.error,
    )
    CompositionLocalProvider(LocalCondoColors provides colors) {
        MaterialTheme(
            colorScheme = scheme,
            typography = Typography(
                headlineLarge = CondoTypography.largeTitle, headlineMedium = CondoTypography.title1,
                headlineSmall = CondoTypography.title2, titleLarge = CondoTypography.title3,
                titleMedium = CondoTypography.headline, bodyLarge = CondoTypography.body,
                bodyMedium = CondoTypography.callout, bodySmall = CondoTypography.subheadline,
                labelLarge = CondoTypography.footnote, labelMedium = CondoTypography.caption1,
                labelSmall = CondoTypography.caption2,
            ),
            shapes = Shapes(
                small = RoundedCornerShape(CornerRadius.sm), medium = RoundedCornerShape(CornerRadius.md),
                large = RoundedCornerShape(CornerRadius.lg), extraLarge = RoundedCornerShape(CornerRadius.xl),
            ),
            content = content,
        )
    }
}
