package com.metrolist.android

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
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

/** Tells the camera glyph whether the app is on screen, and lets the settings switch ask for its permission. */
internal fun trackGlyphApp(activity: ComponentActivity) {
    activity.lifecycle.addObserver(
        object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                GlyphScreen.appVisible = true
                GlyphScreen.requestOverlayPermission = {
                    if (!Settings.canDrawOverlays(activity)) {
                        runCatching {
                            activity.startActivity(
                                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${activity.packageName}")),
                            )
                        }
                    }
                }
            }

            override fun onStop(owner: LifecycleOwner) {
                GlyphScreen.appVisible = false
            }

            override fun onDestroy(owner: LifecycleOwner) {
                GlyphScreen.requestOverlayPermission = null
            }
        },
    )
}
