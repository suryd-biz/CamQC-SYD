package com.syd.camqc.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Apple Design Analysis Token System:
 * - Photography-first, flat near-invisible UI chrome, ZERO decorative gradients, ZERO card shadows
 * - Single interactive accent: Action Blue (#0066CC) on Light, Sky Link Blue (#2997FF) on Dark
 * - Weight ladder: 300 / 400 / 600 / 700 (500 deliberately avoided)
 * - Tight negative letter-spacing on display & body copy
 */
object AppleColors {
    // Brand & Accent
    val ActionBlue = Color(0xFF0066CC)
    val FocusBlue = Color(0xFF0071E3)
    val SkyLinkBlue = Color(0xFF2997FF)

    // Light Surfaces
    val PureWhite = Color(0xFFFFFFFF)
    val Parchment = Color(0xFFF5F5F7)
    val Pearl = Color(0xFFFAFAFC)

    // Dark Surfaces
    val PureBlack = Color(0xFF000000)
    val DarkTile1 = Color(0xFF1C1C1E)
    val DarkTile2 = Color(0xFF272729)
    val DarkTile3 = Color(0xFF2C2C2E)

    // Text
    val Ink = Color(0xFF1D1D1F)
    val InkMuted80 = Color(0xFF333333)
    val InkMuted48 = Color(0xFF6E6E73)
    val BodyOnDark = Color(0xFFFFFFFF)
    val BodyMutedDark = Color(0xFFCCCCCC)

    // Borders / Hairlines
    val HairlineLight = Color(0xFFE0E0E0)
    val HairlineDark = Color(0xFF3A3A3C)

    // Semantic Destructive
    val DestructiveLight = Color(0xFFD70015)
    val DestructiveDark = Color(0xFFFF453A)
}

object AppleShapes {
    val None = RoundedCornerShape(0.dp)
    val Small = RoundedCornerShape(8.dp)
    val Medium = RoundedCornerShape(11.dp)
    val Card = RoundedCornerShape(18.dp)
    val Pill = RoundedCornerShape(999.dp)
}

val AppleTypography = Typography(
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 32.sp,
        lineHeight = 36.sp,
        letterSpacing = (-0.37).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 29.sp,
        letterSpacing = (-0.32).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 21.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.28).sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 17.sp,
        lineHeight = 22.sp,
        letterSpacing = (-0.37).sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 17.sp,
        lineHeight = 25.sp,
        letterSpacing = (-0.37).sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = (-0.22).sp
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp,
        letterSpacing = (-0.22).sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = (-0.12).sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.sp
    )
)

private val AppleLightColorScheme = lightColorScheme(
    primary = AppleColors.ActionBlue,
    onPrimary = AppleColors.PureWhite,
    primaryContainer = Color(0xFFE5F1FF),
    onPrimaryContainer = AppleColors.Ink,
    secondary = AppleColors.ActionBlue,
    onSecondary = AppleColors.PureWhite,
    secondaryContainer = AppleColors.Pearl,
    onSecondaryContainer = AppleColors.Ink,
    background = AppleColors.Parchment,
    onBackground = AppleColors.Ink,
    surface = AppleColors.PureWhite,
    onSurface = AppleColors.Ink,
    surfaceVariant = AppleColors.Parchment,
    onSurfaceVariant = AppleColors.InkMuted48,
    outline = AppleColors.HairlineLight,
    outlineVariant = Color(0xFFECECEE),
    error = AppleColors.DestructiveLight,
    onError = AppleColors.PureWhite
)

private val AppleDarkColorScheme = darkColorScheme(
    primary = AppleColors.SkyLinkBlue,
    onPrimary = AppleColors.PureWhite,
    primaryContainer = Color(0xFF0A2A4A),
    onPrimaryContainer = AppleColors.BodyOnDark,
    secondary = AppleColors.SkyLinkBlue,
    onSecondary = AppleColors.PureWhite,
    secondaryContainer = AppleColors.DarkTile3,
    onSecondaryContainer = AppleColors.BodyOnDark,
    background = AppleColors.PureBlack,
    onBackground = AppleColors.BodyOnDark,
    surface = AppleColors.DarkTile2,
    onSurface = AppleColors.BodyOnDark,
    surfaceVariant = AppleColors.DarkTile1,
    onSurfaceVariant = AppleColors.BodyMutedDark,
    outline = AppleColors.HairlineDark,
    outlineVariant = Color(0xFF2C2C2E),
    error = AppleColors.DestructiveDark,
    onError = AppleColors.PureWhite
)

@Composable
fun AppleHairlineBorder(): BorderStroke =
    BorderStroke(1.dp, MaterialTheme.colorScheme.outline)

@Composable
fun appleOutlinedFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
    focusedBorderColor = MaterialTheme.colorScheme.primary,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    focusedLabelColor = MaterialTheme.colorScheme.primary,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    cursorColor = MaterialTheme.colorScheme.primary,
    focusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
    unfocusedPlaceholderColor = MaterialTheme.colorScheme.onSurfaceVariant,
    focusedContainerColor = MaterialTheme.colorScheme.surface,
    unfocusedContainerColor = MaterialTheme.colorScheme.surface
)

@Composable
fun appleFilterChipColors() = FilterChipDefaults.filterChipColors(
    containerColor = MaterialTheme.colorScheme.surface,
    labelColor = MaterialTheme.colorScheme.onSurface,
    selectedContainerColor = MaterialTheme.colorScheme.primary,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary
)

@Composable
fun CamQcAppleTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) AppleDarkColorScheme else AppleLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppleTypography,
        content = content
    )
}
