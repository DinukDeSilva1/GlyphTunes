package com.metrolist.android

import android.os.Build
import android.view.RoundedCorner
import android.view.View
import android.view.WindowInsets
import com.metrolist.shared.ui.glyph.GlyphCorners
import com.metrolist.shared.ui.glyph.GlyphScreen

/** Keeps the glyph border matched to the corners of this phone's screen. Android 12 and newer. */
internal fun trackGlyphScreenCorners(decorView: View) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
    decorView.addOnLayoutChangeListener { view, _, _, _, _, _, _, _, _ ->
        val insets: WindowInsets = view.rootWindowInsets ?: return@addOnLayoutChangeListener

        fun radius(position: Int) = insets.getRoundedCorner(position)?.radius?.toFloat() ?: 0f

        GlyphScreen.corners =
            GlyphCorners(
                topLeft = radius(RoundedCorner.POSITION_TOP_LEFT),
                topRight = radius(RoundedCorner.POSITION_TOP_RIGHT),
                bottomRight = radius(RoundedCorner.POSITION_BOTTOM_RIGHT),
                bottomLeft = radius(RoundedCorner.POSITION_BOTTOM_LEFT),
            )
    }
}
