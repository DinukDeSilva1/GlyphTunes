/**
 * Metrolist Project (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.metrolist.desktop.ui.theme

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import com.metrolist.desktop.state.app.UiState
import com.metrolist.desktop.utils.DesktopFontManager
import com.metrolist.desktop.utils.MatugenColors
import com.metrolist.shared.settings.FontOption
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.haptics.MetrolistHapticsProvider
import com.metrolist.shared.ui.theme.GlyphDarkColorScheme
import com.metrolist.shared.ui.theme.GlyphLightColorScheme
import com.metrolist.shared.ui.theme.LocalGlyphDisplayFont
import com.metrolist.shared.ui.theme.LocalPlayerDarkThemeColorScheme
import com.metrolist.shared.ui.theme.MetrolistShapes
import com.metrolist.shared.ui.theme.MetrolistTypography
import com.metrolist.shared.ui.theme.animateColorScheme
import com.metrolist.shared.ui.theme.currentAppLocaleList
import com.metrolist.shared.ui.theme.pureBlack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private object DesktopGlyphFonts {
    private fun readFont(name: String): ByteArray =
        checkNotNull(DesktopGlyphFonts::class.java.getResourceAsStream("/fonts/$name")) {
            "Missing bundled GlyphTunes font: $name"
        }.use { it.readBytes() }

    private val bodyBytes by lazy { readFont("instrument_sans.ttf") }

    val body: FontFamily by lazy {
        FontFamily(
            *listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold)
                .map { weight -> Font("GlyphBody-${weight.weight}", bodyBytes, weight) }
                .toTypedArray(),
        )
    }

    val display: FontFamily by lazy {
        FontFamily(Font("GlyphDisplay", readFont("doto.ttf"), FontWeight.Black))
    }
}

@Composable
private fun appFontFamily(
    systemFamily: FontFamily,
    languageTag: String,
): FontFamily {
    val option = Settings.shared.appFont
    val revision = DesktopFontManager.revision
    val family by produceState(systemFamily, option, revision, systemFamily to languageTag) {
        value = systemFamily
        if (option != FontOption.SYSTEM) {
            value =
                withContext(Dispatchers.IO) {
                    // Compose does not pass TextStyle locales to Skia; keep the locale-matched system font as the fallback.
                    DesktopFontManager
                        .loadFontFamily(option)
                        ?.takeIf { DesktopFontManager.supportsLanguage(option, languageTag) }
                        ?: systemFamily
                }
        }
    }
    return family
}

@Composable
fun AppTypography(): Typography {
    val localeList = currentAppLocaleList()
    val sharedTypography = MetrolistTypography(localeList)
    val systemFamily = sharedTypography.bodyLarge.fontFamily ?: FontFamily.Default
    val option = Settings.shared.appFont
    val selectedFamily = appFontFamily(systemFamily, localeList[0].toLanguageTag())
    val bodyFamily = if (option == FontOption.SYSTEM) DesktopGlyphFonts.body else selectedFamily
    val displayFamily = if (option == FontOption.SYSTEM) DesktopGlyphFonts.display else selectedFamily

    return remember(sharedTypography, bodyFamily, displayFamily) {
        Typography(
            fontFamily = bodyFamily,
            displayLarge = sharedTypography.displayLarge.copy(fontFamily = displayFamily),
            displayMedium = sharedTypography.displayMedium.copy(fontFamily = displayFamily),
            displaySmall = sharedTypography.displaySmall.copy(fontFamily = displayFamily),
            headlineLarge = sharedTypography.headlineLarge.copy(fontFamily = displayFamily),
            headlineMedium = sharedTypography.headlineMedium.copy(fontFamily = displayFamily),
            headlineSmall = sharedTypography.headlineSmall.copy(fontFamily = displayFamily),
            titleLarge = sharedTypography.titleLarge.copy(fontFamily = displayFamily),
            titleMedium = sharedTypography.titleMedium.copy(fontFamily = bodyFamily),
            titleSmall = sharedTypography.titleSmall.copy(fontFamily = bodyFamily),
            bodyLarge = sharedTypography.bodyLarge.copy(fontFamily = bodyFamily),
            bodyMedium = sharedTypography.bodyMedium.copy(fontFamily = bodyFamily),
            bodySmall = sharedTypography.bodySmall.copy(fontFamily = bodyFamily),
            labelLarge = sharedTypography.labelLarge.copy(fontFamily = bodyFamily),
            labelMedium = sharedTypography.labelMedium.copy(fontFamily = bodyFamily),
            labelSmall = sharedTypography.labelSmall.copy(fontFamily = bodyFamily),
        )
    }
}

@Suppress("UNUSED_PARAMETER")
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun MetrolistTheme(
    seedColor: Color = UiState.seedColor,
    pureBlack: Boolean = Settings.shared.isPureBlackTheme(),
    content: @Composable () -> Unit,
) {
    val isDark = Settings.shared.getCurrentThemeIsDark()
    val matugen = MatugenColors.palette
    val baseColorScheme = matugen?.let { if (isDark) it.dark else it.light }
        ?: if (isDark) GlyphDarkColorScheme else GlyphLightColorScheme
    val playerDarkColorScheme = matugen?.dark ?: GlyphDarkColorScheme
    val colorScheme =
        remember(baseColorScheme, pureBlack, isDark) {
            if (isDark && pureBlack) baseColorScheme.pureBlack() else baseColorScheme
        }
    val motionScheme = remember { MotionScheme.standard() }

    CompositionLocalProvider(
        LocalPlayerDarkThemeColorScheme provides playerDarkColorScheme,
        LocalGlyphDisplayFont provides DesktopGlyphFonts.display,
    ) {
        MaterialExpressiveTheme(
            colorScheme = animateColorScheme(colorScheme, motionScheme),
            shapes = MetrolistShapes,
            typography = AppTypography(),
            motionScheme = motionScheme,
        ) {
            MetrolistHapticsProvider(content)
        }
    }
}
