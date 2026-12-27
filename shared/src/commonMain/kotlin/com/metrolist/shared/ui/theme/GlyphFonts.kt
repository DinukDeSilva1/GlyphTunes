package com.metrolist.shared.ui.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.font.FontFamily

/** Dot-matrix face for headings. Null on platforms that do not ship it. */
val LocalGlyphDisplayFont = staticCompositionLocalOf<FontFamily?> { null }
