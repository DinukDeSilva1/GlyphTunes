package com.metrolist.desktop.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.IntOffset
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.navigation.LocalNavSharedTransitionScope
import com.metrolist.shared.ui.navigation.LocalNavVisibilityScope
import com.metrolist.shared.ui.navigation.acceptsInput
import com.metrolist.shared.ui.navigation.blockInput
import com.metrolist.shared.ui.navigation.rememberNavigationMotion

internal object DesktopPlayerMotion {
    private val enterEasing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    private val exitEasing = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    val artworkBounds = tween<Rect>(450, easing = FastOutSlowInEasing)
    val fadeInSpec = tween<Float>(300, easing = LinearOutSlowInEasing)
    val fadeOutSpec = tween<Float>(260, easing = FastOutLinearInEasing)
    val slideInSpec = tween<IntOffset>(450, easing = enterEasing)
    val slideOutSpec = tween<IntOffset>(300, easing = exitEasing)
}

@Composable
internal fun DesktopPlayerVisibility(
    visible: Boolean,
    visibleState: MutableTransitionState<Boolean> = remember { MutableTransitionState(visible) },
    slide: Boolean = false,
    content: @Composable () -> Unit,
) {
    val enabled = rememberNavigationMotion().enabled
    visibleState.targetState = visible
    AnimatedVisibility(
        visibleState = visibleState,
        enter =
            when {
                !enabled -> EnterTransition.None
                slide -> fadeIn(DesktopPlayerMotion.fadeInSpec) + slideInVertically(DesktopPlayerMotion.slideInSpec) { it / 6 }
                else -> fadeIn(DesktopPlayerMotion.fadeInSpec)
            },
        exit =
            when {
                !enabled -> ExitTransition.None
                slide -> fadeOut(DesktopPlayerMotion.fadeOutSpec) + slideOutVertically(DesktopPlayerMotion.slideOutSpec) { it / 6 }
                else -> fadeOut(DesktopPlayerMotion.fadeOutSpec)
            },
    ) {
        CompositionLocalProvider(LocalNavVisibilityScope provides this) {
            Box(Modifier.blockInput(!transition.acceptsInput(EnterExitState.Visible))) { content() }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun Modifier.desktopPlayerArtwork(songId: String?): Modifier {
    val scope = LocalNavSharedTransitionScope.current
    val visibility = LocalNavVisibilityScope.current
    if (songId == null || scope == null || visibility == null || !rememberNavigationMotion().enabled) return this
    return with(scope) {
        sharedElement(
            rememberSharedContentState("desktop-player-artwork:$songId"),
            animatedVisibilityScope = visibility,
            boundsTransform = BoundsTransform { _, _ -> DesktopPlayerMotion.artworkBounds },
            // Covers can arrive mid-transition. Keep their layers in the owning tree even while loading.
            renderInOverlayDuringTransition = !Settings.shared.enableAnimatedCovers,
        )
    }
}
