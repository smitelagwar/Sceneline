package com.example.core.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R

// Brand & Semantic Palette (09_TASARIM_MARKA_LOGO_MOTION.md §5)
private val StageCharcoal = Color(0xFF0E1116)
private val StageSurface = Color(0xFF151A22)
private val StageSurfaceHigh = Color(0xFF1E2530)
private val StageSurfaceHighest = Color(0xFF27303E)
private val StageOutline = Color(0xFF313C4B)
private val StageOutlineSubtle = Color(0xFF232C38)
private val StageInkPrimary = Color(0xFFF4EFE6)
private val StageInkSecondary = Color(0xFFB3BDC9)
private val StageInkMuted = Color(0xFF8390A0)

private val PaperBackground = Color(0xFFF7F5F0)
private val PaperSurface = Color(0xFFFFFFFF)
private val PaperSurfaceVariant = Color(0xFFEEEAE1)
private val PaperSurfaceHigh = Color(0xFFE6E1D6)
private val PaperOutline = Color(0xFFC8C2B6)
private val PaperOutlineSubtle = Color(0xFFDFDAD0)
private val PaperInkPrimary = Color(0xFF141920)
private val PaperInkSecondary = Color(0xFF475261)
private val PaperInkMuted = Color(0xFF667282)

private val SignalTealDark = Color(0xFF38C6B8)
private val OnSignalTealDark = Color(0xFF052926)
private val SignalTealContainerDark = Color(0xFF113B38)
private val OnSignalTealContainerDark = Color(0xFFA9F3EA)

private val SignalTealLight = Color(0xFF0E7C74)
private val OnSignalTealLight = Color(0xFFFFFFFF)
private val SignalTealContainerLight = Color(0xFFD5F2EE)
private val OnSignalTealContainerLight = Color(0xFF073733)

private val CinemaAmberDark = Color(0xFFF0B44C)
private val OnCinemaAmberDark = Color(0xFF2B1C03)
private val CinemaAmberContainerDark = Color(0xFF3D2E12)
private val OnCinemaAmberContainerDark = Color(0xFFFFE1A8)

private val CinemaAmberLight = Color(0xFFB36D0D)
private val OnCinemaAmberLight = Color(0xFFFFFFFF)
private val CinemaAmberContainerLight = Color(0xFFFBE9CA)
private val OnCinemaAmberContainerLight = Color(0xFF3A2200)

private val SemanticSuccessDark = Color(0xFF34C77B)
private val SemanticSuccessLight = Color(0xFF147D4B)
private val SemanticErrorDark = Color(0xFFF06464)
private val SemanticErrorLight = Color(0xFFC43434)

/**
 * Centralized dark-stage launch palette matching Theme.SceneLine.Splash (#0E1116)
 * so cold start hands off with zero color flash in both light and dark themes.
 */
object SceneLaunchPalette {
    val stageBackdrop: Color = StageCharcoal
    val wordmarkInk: Color = StageInkPrimary
    val upperCueTeal: Color = SignalTealDark
    val lowerCueIvory: Color = StageInkPrimary
    val sparkAmber: Color = CinemaAmberDark
    val sheenHighlight: Color = Color.White
}

@Immutable
data class SceneSemanticColors(
    val activeCueAccent: Color,
    val activeCueSurface: Color,
    val onActiveCueSurface: Color,
    val success: Color,
    val error: Color,
    val unmeasured: Color,
    val subtitlePrimary: Color,
    val subtitleTranslation: Color,
    val subtleDivider: Color,
    val videoStageBackdrop: Color,
)

@Immutable
data class SceneSpacing(
    val xs: Dp = 4.dp,
    val sm: Dp = 8.dp,
    val md: Dp = 12.dp,
    val lg: Dp = 16.dp,
    val xl: Dp = 24.dp,
    val xxl: Dp = 32.dp,
    val screenHorizontal: Dp = 16.dp,
    val minTouchTarget: Dp = 48.dp,
)

private val DarkSceneColors = SceneSemanticColors(
    activeCueAccent = CinemaAmberDark,
    activeCueSurface = Color(0xFF24211A),
    onActiveCueSurface = StageInkPrimary,
    success = SemanticSuccessDark,
    error = SemanticErrorDark,
    unmeasured = StageInkMuted,
    subtitlePrimary = StageInkPrimary,
    subtitleTranslation = StageInkSecondary,
    subtleDivider = StageOutlineSubtle,
    videoStageBackdrop = Color(0xFF080A0D),
)

private val LightSceneColors = SceneSemanticColors(
    activeCueAccent = CinemaAmberLight,
    activeCueSurface = Color(0xFFFAF2E3),
    onActiveCueSurface = PaperInkPrimary,
    success = SemanticSuccessLight,
    error = SemanticErrorLight,
    unmeasured = PaperInkMuted,
    subtitlePrimary = PaperInkPrimary,
    subtitleTranslation = PaperInkSecondary,
    subtleDivider = PaperOutlineSubtle,
    videoStageBackdrop = Color(0xFF0B0E13),
)

private val SceneDarkColorScheme = darkColorScheme(
    primary = SignalTealDark,
    onPrimary = OnSignalTealDark,
    primaryContainer = SignalTealContainerDark,
    onPrimaryContainer = OnSignalTealContainerDark,
    secondary = CinemaAmberDark,
    onSecondary = OnCinemaAmberDark,
    secondaryContainer = CinemaAmberContainerDark,
    onSecondaryContainer = OnCinemaAmberContainerDark,
    background = StageCharcoal,
    onBackground = StageInkPrimary,
    surface = StageSurface,
    onSurface = StageInkPrimary,
    surfaceVariant = StageSurfaceHigh,
    onSurfaceVariant = StageInkSecondary,
    surfaceContainerLowest = StageCharcoal,
    surfaceContainerLow = StageSurface,
    surfaceContainer = StageSurfaceHigh,
    surfaceContainerHigh = StageSurfaceHighest,
    outline = StageOutline,
    outlineVariant = StageOutlineSubtle,
    error = SemanticErrorDark,
    onError = Color(0xFF3B0808),
)

private val SceneLightColorScheme = lightColorScheme(
    primary = SignalTealLight,
    onPrimary = OnSignalTealLight,
    primaryContainer = SignalTealContainerLight,
    onPrimaryContainer = OnSignalTealContainerLight,
    secondary = CinemaAmberLight,
    onSecondary = OnCinemaAmberLight,
    secondaryContainer = CinemaAmberContainerLight,
    onSecondaryContainer = OnCinemaAmberContainerLight,
    background = PaperBackground,
    onBackground = PaperInkPrimary,
    surface = PaperSurface,
    onSurface = PaperInkPrimary,
    surfaceVariant = PaperSurfaceVariant,
    onSurfaceVariant = PaperInkSecondary,
    surfaceContainerLowest = PaperSurface,
    surfaceContainerLow = PaperBackground,
    surfaceContainer = PaperSurfaceVariant,
    surfaceContainerHigh = PaperSurfaceHigh,
    outline = PaperOutline,
    outlineVariant = PaperOutlineSubtle,
    error = SemanticErrorLight,
    onError = Color.White,
)

val DisplayFontFamily = FontFamily(
    Font(R.font.plus_jakarta_sans, FontWeight.Normal),
    Font(R.font.plus_jakarta_sans, FontWeight.Medium),
    Font(R.font.plus_jakarta_sans, FontWeight.SemiBold),
    Font(R.font.plus_jakarta_sans, FontWeight.Bold),
)

val BodyFontFamily = FontFamily(
    Font(R.font.inter, FontWeight.Normal),
    Font(R.font.inter, FontWeight.Medium),
    Font(R.font.inter, FontWeight.SemiBold),
    Font(R.font.inter, FontWeight.Bold),
)

val MonoFontFamily = FontFamily(
    Font(R.font.jetbrains_mono, FontWeight.Normal),
    Font(R.font.jetbrains_mono, FontWeight.Medium),
)

val SceneTypography = Typography(
    displaySmall = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.4).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 24.sp,
        lineHeight = 31.sp,
        letterSpacing = (-0.25).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 27.sp,
        letterSpacing = (-0.15).sp,
    ),
    titleLarge = TextStyle(
        fontFamily = DisplayFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 17.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 20.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = BodyFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = MonoFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        fontFeatureSettings = "tnum",
    ),
)

val TimecodeTextStyle = TextStyle(
    fontFamily = MonoFontFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 12.sp,
    lineHeight = 16.sp,
    fontFeatureSettings = "tnum",
)

val ActiveSubtitleEnStyle = TextStyle(
    fontFamily = DisplayFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 22.sp,
    lineHeight = 30.sp,
    letterSpacing = (-0.2).sp,
)

val ActiveSubtitleTrStyle = TextStyle(
    fontFamily = BodyFontFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 16.sp,
    lineHeight = 23.sp,
)

val SceneShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(20.dp),
)

val LocalSceneColors = staticCompositionLocalOf { DarkSceneColors }
val LocalSceneSpacing = staticCompositionLocalOf { SceneSpacing() }

object SceneTheme {
    val colors: SceneSemanticColors
        @Composable get() = LocalSceneColors.current

    val spacing: SceneSpacing
        @Composable get() = LocalSceneSpacing.current

    val motion: SceneMotionTokens
        @Composable get() = LocalSceneMotion.current
}

enum class ThemePreference { SYSTEM, DARK, LIGHT }

@Composable
fun SceneLineTheme(
    themePreference: ThemePreference = ThemePreference.SYSTEM,
    reducedMotion: Boolean = false,
    content: @Composable () -> Unit,
) {
    val useDarkTheme = when (themePreference) {
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
        ThemePreference.DARK -> true
        ThemePreference.LIGHT -> false
    }

    val colorScheme = if (useDarkTheme) SceneDarkColorScheme else SceneLightColorScheme
    val semanticColors = if (useDarkTheme) DarkSceneColors else LightSceneColors
    val motionTokens = SceneMotionTokens(reducedMotion = reducedMotion)

    CompositionLocalProvider(
        LocalSceneColors provides semanticColors,
        LocalSceneSpacing provides SceneSpacing(),
        LocalSceneMotion provides motionTokens,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SceneTypography,
            shapes = SceneShapes,
            content = content,
        )
    }
}
