package com.deynbook.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Red and green say what money is doing, so they are kept out of the Material scheme
 * where a button or a chip could pick them up by accident.
 */
@Immutable
data class MoneyColors(
    val owed: Color,
    val credit: Color,
    val rule: Color,
)

val LocalMoneyColors = staticCompositionLocalOf {
    MoneyColors(owed = OwedLight, credit = CreditLight, rule = RuleLight)
}

private val LightColors = lightColorScheme(
    primary = BrandLight,
    onPrimary = PaperLight,
    primaryContainer = PaperRaisedLight,
    onPrimaryContainer = BrandLight,
    secondary = BrandLight,
    onSecondary = PaperLight,
    background = PaperLight,
    onBackground = InkLight,
    surface = PaperLight,
    onSurface = InkLight,
    surfaceVariant = PaperRaisedLight,
    onSurfaceVariant = MutedInkLight,
    surfaceContainer = PaperRaisedLight,
    surfaceContainerHigh = PaperRaisedLight,
    surfaceContainerHighest = PaperRaisedLight,
    outline = RuleLight,
    outlineVariant = RuleLight,
    error = OwedLight,
    onError = PaperLight,
)

private val DarkColors = darkColorScheme(
    primary = BrandDark,
    onPrimary = PaperDark,
    primaryContainer = PaperRaisedDark,
    onPrimaryContainer = BrandDark,
    secondary = BrandDark,
    onSecondary = PaperDark,
    background = PaperDark,
    onBackground = InkDark,
    surface = PaperDark,
    onSurface = InkDark,
    surfaceVariant = PaperRaisedDark,
    onSurfaceVariant = MutedInkDark,
    surfaceContainer = PaperRaisedDark,
    surfaceContainerHigh = PaperRaisedDark,
    surfaceContainerHighest = PaperRaisedDark,
    outline = RuleDark,
    outlineVariant = RuleDark,
    error = OwedDark,
    onError = PaperDark,
)

/**
 * Tight, quiet type. Headings are small and spaced out like the column titles in a
 * paper book, so the amounts are the loudest thing on the screen.
 */
private val DeynBookTypography = Typography().let { base ->
    base.copy(
        titleLarge = base.titleLarge.copy(
            fontWeight = FontWeight.SemiBold,
            letterSpacing = (-0.2).sp,
        ),
        titleMedium = base.titleMedium.copy(fontWeight = FontWeight.Medium),
        labelSmall = TextStyle(
            fontSize = 11.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.sp,
        ),
    )
}

@Composable
fun DeynBookTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val money = if (darkTheme) {
        MoneyColors(owed = OwedDark, credit = CreditDark, rule = RuleDark)
    } else {
        MoneyColors(owed = OwedLight, credit = CreditLight, rule = RuleLight)
    }
    CompositionLocalProvider(LocalMoneyColors provides money) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = DeynBookTypography,
            content = content,
        )
    }
}
