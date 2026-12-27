/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.android.ui.theme

import android.app.UiModeManager
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.colorResource
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.WindowCompat
import com.metrolist.android.extensions.findActivity
import com.metrolist.android.utils.isAndroidTv
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.LocalIsTv
import com.metrolist.shared.ui.components.FocusOutlineProvider
import com.metrolist.shared.ui.haptics.MetrolistHapticsProvider
import com.metrolist.shared.ui.theme.DefaultThemeColor
import com.metrolist.shared.ui.theme.LocalPlayerDarkThemeColorScheme
import com.metrolist.shared.ui.theme.MetrolistShapes
import com.metrolist.shared.ui.theme.ThemeColorExtractor
import com.metrolist.shared.ui.theme.animateColorScheme
import com.metrolist.shared.ui.theme.orIfIllegible
import com.metrolist.shared.ui.theme.pureBlack
import com.metrolist.shared.ui.theme.rememberDynamicColorScheme
import com.metrolist.shared.ui.theme.shouldUseSystemDynamicColors
import com.metrolist.shared.ui.theme.themeColorScheme
import timber.log.Timber
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import com.metrolist.shared.ui.theme.LocalGlyphDisplayFont

private val GlyphLight = lightColorScheme(
    primary = Color(0xFF1B1C1D),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFD9DBD8),
    onPrimaryContainer = Color(0xFF1B1C1D),
    inversePrimary = Color(0xFFCBCECD),
    secondary = Color(0xFF55595C),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFD9DBD8),
    onSecondaryContainer = Color(0xFF1B1C1D),
    tertiary = Color(0xFFB01E29),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFD9DBD8),
    onTertiaryContainer = Color(0xFF1B1C1D),
    background = Color(0xFFE4E5E3),
    onBackground = Color(0xFF1B1C1D),
    surface = Color(0xFFE4E5E3),
    onSurface = Color(0xFF1B1C1D),
    surfaceVariant = Color(0xFFCBCECD),
    onSurfaceVariant = Color(0xFF55595C),
    surfaceTint = Color(0xFF1B1C1D),
    inverseSurface = Color(0xFF1B1C1D),
    inverseOnSurface = Color(0xFFE4E5E3),
    error = Color(0xFFB01E29),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFD9DBD8),
    onErrorContainer = Color(0xFFB01E29),
    outline = Color(0xFF8A8F92),
    outlineVariant = Color(0xFFD4D6D3),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFE4E5E3),
    surfaceContainerLowest = Color(0xFFE4E5E3),
    surfaceContainerLow = Color(0xFFF6F6F4),
    surfaceContainer = Color(0xFFF6F6F4),
    surfaceContainerHigh = Color(0xFFFFFFFF),
    surfaceContainerHighest = Color(0xFFEBECEA),
    primaryFixed = Color(0xFFD9DBD8),
    primaryFixedDim = Color(0xFFCBCECD),
    onPrimaryFixed = Color(0xFF1B1C1D),
    onPrimaryFixedVariant = Color(0xFF1B1C1D),
    secondaryFixed = Color(0xFFD9DBD8),
    secondaryFixedDim = Color(0xFFCBCECD),
    onSecondaryFixed = Color(0xFF1B1C1D),
    onSecondaryFixedVariant = Color(0xFF1B1C1D),
    tertiaryFixed = Color(0xFFD9DBD8),
    tertiaryFixedDim = Color(0xFFCBCECD),
    onTertiaryFixed = Color(0xFF1B1C1D),
    onTertiaryFixedVariant = Color(0xFF1B1C1D),
)

private val GlyphDark = darkColorScheme(
    primary = Color(0xFFECEEEF),
    onPrimary = Color(0xFF111315),
    primaryContainer = Color(0xFF30353A),
    onPrimaryContainer = Color(0xFFECEEEF),
    inversePrimary = Color(0xFF3A4045),
    secondary = Color(0xFF9AA1A6),
    onSecondary = Color(0xFF111315),
    secondaryContainer = Color(0xFF30353A),
    onSecondaryContainer = Color(0xFFECEEEF),
    tertiary = Color(0xFFFF5D68),
    onTertiary = Color(0xFF111315),
    tertiaryContainer = Color(0xFF30353A),
    onTertiaryContainer = Color(0xFFECEEEF),
    background = Color(0xFF111315),
    onBackground = Color(0xFFECEEEF),
    surface = Color(0xFF111315),
    onSurface = Color(0xFFECEEEF),
    surfaceVariant = Color(0xFF3A4045),
    onSurfaceVariant = Color(0xFF9AA1A6),
    surfaceTint = Color(0xFFECEEEF),
    inverseSurface = Color(0xFFECEEEF),
    inverseOnSurface = Color(0xFF111315),
    error = Color(0xFFFF5D68),
    onError = Color(0xFF111315),
    errorContainer = Color(0xFF30353A),
    onErrorContainer = Color(0xFFFF5D68),
    outline = Color(0xFF6B737A),
    outlineVariant = Color(0xFF363B40),
    surfaceBright = Color(0xFF262A2E),
    surfaceDim = Color(0xFF111315),
    surfaceContainerLowest = Color(0xFF111315),
    surfaceContainerLow = Color(0xFF1B1E21),
    surfaceContainer = Color(0xFF1B1E21),
    surfaceContainerHigh = Color(0xFF262A2E),
    surfaceContainerHighest = Color(0xFF30353A),
    primaryFixed = Color(0xFF30353A),
    primaryFixedDim = Color(0xFF3A4045),
    onPrimaryFixed = Color(0xFFECEEEF),
    onPrimaryFixedVariant = Color(0xFFECEEEF),
    secondaryFixed = Color(0xFF30353A),
    secondaryFixedDim = Color(0xFF3A4045),
    onSecondaryFixed = Color(0xFFECEEEF),
    onSecondaryFixedVariant = Color(0xFFECEEEF),
    tertiaryFixed = Color(0xFF30353A),
    tertiaryFixedDim = Color(0xFF3A4045),
    onTertiaryFixed = Color(0xFFECEEEF),
    onTertiaryFixedVariant = Color(0xFFECEEEF),
)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MetrolistTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    pureBlack: Boolean = false,
    themeColor: Color = DefaultThemeColor,
    themeColorFromArtwork: Boolean = false,
    dynamicColor: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    SystemBarIconContrast(darkTheme)
    val isTv = remember(context) { context.isAndroidTv() }

    // GlyphTunes uses one fixed palette; wallpaper and artwork seeds no longer recolour the app.
    val baseColorScheme = if (darkTheme) GlyphDark else GlyphLight
    val playerDarkColorScheme = GlyphDark

    val colorScheme =
        remember(baseColorScheme, pureBlack, darkTheme) {
            if (darkTheme && pureBlack) {
                baseColorScheme.pureBlack()
            } else {
                baseColorScheme
            }
        }

    val motionScheme = remember { MotionScheme.expressive() }
    val animatedColorScheme = animateColorScheme(colorScheme, motionScheme)
    val background = colorScheme.surface.toArgb()
    DisposableEffect(context, background) {
        context.findActivity()?.window?.setBackgroundDrawable(background.toDrawable())
        onDispose { }
    }

    CompositionLocalProvider(LocalPlayerDarkThemeColorScheme provides playerDarkColorScheme) {
        MaterialExpressiveTheme(
            colorScheme = animatedColorScheme,
            typography = getAppTypography().withGlyphHeadings(GlyphDisplayFont),
            shapes = MetrolistShapes,
            motionScheme = motionScheme,
        ) {
            CompositionLocalProvider(LocalIsTv provides isTv, LocalGlyphDisplayFont provides GlyphDisplayFont) {
                MetrolistHapticsProvider {
                    FocusOutlineProvider(enabled = isTv, content = content)
                }
            }
        }
    }
}

/** Kept out of [MetrolistTheme], because opening the player or an artist changes these values and would recompose the whole app. */
@Composable
private fun SystemBarIconContrast(darkTheme: Boolean) {
    val context = LocalContext.current
    val view = LocalView.current
    val lightStatusBars = SystemBarAppearance.playerLightStatusBars ?: (!darkTheme && SystemBarAppearance.imageOwners == 0)
    SideEffect {
        context.findActivity()?.window?.let { window ->
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = lightStatusBars
                isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }
}

fun Bitmap.extractThemeColor(): Color = ThemeColorExtractor().extractSeedColor(this)

internal object SystemBarAppearance {
    var imageOwners by mutableIntStateOf(0)
    var playerLightStatusBars by mutableStateOf<Boolean?>(null)
}

/** Dot-matrix face on every screen and sheet heading. Body text stays in the reading font. */
private fun androidx.compose.material3.Typography.withGlyphHeadings(
    font: androidx.compose.ui.text.font.FontFamily,
) = copy(
    displayLarge = displayLarge.copy(fontFamily = font),
    displayMedium = displayMedium.copy(fontFamily = font),
    displaySmall = displaySmall.copy(fontFamily = font),
    headlineLarge = headlineLarge.copy(fontFamily = font),
    headlineMedium = headlineMedium.copy(fontFamily = font),
    headlineSmall = headlineSmall.copy(fontFamily = font),
    titleLarge = titleLarge.copy(fontFamily = font),
    titleMedium = titleMedium.copy(fontFamily = font),
)
