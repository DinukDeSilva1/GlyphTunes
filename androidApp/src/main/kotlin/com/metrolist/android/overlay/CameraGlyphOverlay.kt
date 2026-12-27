package com.metrolist.android.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import android.text.TextUtils
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.res.ResourcesCompat
import androidx.media3.common.Player
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import com.metrolist.android.R
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.settings.Settings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Camera Glyph (beta): a lit ring around the camera cutout with a dot under it. Tapping the dot drops a small player
 * from the camera; swiping it up, tapping outside or tapping the dot again puts it away.
 *
 * The status bar is always drawn above app overlays, so the ring shows through it and the dot sits below it to stay
 * tappable.
 */
class CameraGlyphOverlay(
    private val context: Context,
    private val scope: CoroutineScope,
    private val player: () -> Player?,
    private val song: () -> SongItem?,
    private val isLiked: (String) -> Boolean,
    private val onToggleLike: () -> Unit,
) {
    private val windows = context.getSystemService(WindowManager::class.java)
    private val density = context.resources.displayMetrics.density
    private val font by lazy { ResourcesCompat.getFont(context, R.font.doto) }
    private val easeOut = PathInterpolator(0.2f, 0.9f, 0.2f, 1f)
    private var job: Job? = null
    private var ring: View? = null
    private var dot: View? = null
    private var panel: Panel? = null
    private var shownAt: RectF? = null

    fun start() {
        job?.cancel()
        job =
            scope.launch(Dispatchers.Main.immediate) {
                var wasEnabled: Boolean? = null
                launch {
                    // Ask for the permission only when the switch is turned on, never on a background start.
                    snapshotFlow { Settings.shared.cameraGlyph }.collect { enabled ->
                        if (enabled && wasEnabled == false && !AndroidSettings.canDrawOverlays(context)) requestPermission()
                        wasEnabled = enabled
                    }
                }
                while (isActive) {
                    sync()
                    delay(if (panel != null) 500L else 1_000L)
                }
            }
    }

    fun stop() {
        job?.cancel()
        job = null
        hideAll()
    }

    private fun requestPermission() {
        runCatching {
            context.startActivity(
                Intent(AndroidSettings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    private fun sync() {
        val wanted =
            Settings.shared.cameraGlyph &&
                AndroidSettings.canDrawOverlays(context) &&
                context.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT &&
                song() != null
        val camera = if (wanted) cameraBounds() else null
        if (camera == null) {
            hideAll()
            return
        }
        if (camera != shownAt) {
            hideAll()
            show(camera)
        }
        panel?.update()
    }

    private fun cameraBounds(): RectF? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val display = context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        val cutout = display?.cutout ?: return null
        val rect = cutout.boundingRects.firstOrNull { it.top == 0 } ?: return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            cutout.cutoutPath?.let { path ->
                val exact = RectF()
                @Suppress("DEPRECATION")
                path.computeBounds(exact, true)
                if (!exact.isEmpty && RectF(rect).contains(exact)) return exact
            }
        }
        // Older releases report a box reaching from the screen edge, so take the round part at its bottom.
        val size = minOf(rect.width(), rect.height()).toFloat()
        val width = if (rect.width() > rect.height() * 1.5f) rect.width().toFloat() else size
        return RectF(rect.exactCenterX() - width / 2f, rect.bottom - size, rect.exactCenterX() + width / 2f, rect.bottom.toFloat())
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun show(camera: RectF) {
        val pad = dp(7)
        val ringWidth = (camera.width() + pad * 2).toInt()
        val ringHeight = (camera.height() + pad * 2).toInt()
        val ringView = RingView(context, camera.width(), camera.height())
        windows.addView(
            ringView,
            params(ringWidth, ringHeight, (camera.left - pad).toInt(), (camera.top - pad).toInt(), touchable = false),
        )
        ring = ringView

        val touch = dp(32)
        val dotView =
            FrameLayout(context).apply {
                contentDescription = context.getString(R.string.play)
                addView(
                    View(context).apply { background = circle(SIGNAL) },
                    FrameLayout.LayoutParams(dp(8), dp(8), Gravity.CENTER),
                )
                setOnClickListener { if (panel == null) openPanel() else closePanel() }
            }
        val dotTop = maxOf(camera.bottom.toInt() + dp(4), statusBarHeight() - dp(10))
        windows.addView(dotView, params(touch, touch, camera.centerX().toInt() - touch / 2, dotTop, touchable = true))
        dot = dotView
        shownAt = RectF(camera)
    }

    private fun openPanel() {
        val camera = shownAt ?: return
        val dotTop = (dot?.layoutParams as? WindowManager.LayoutParams)?.y ?: camera.bottom.toInt()
        val screen = context.resources.displayMetrics.widthPixels
        val width = minOf(screen - dp(24), dp(360))
        val next = Panel()
        val x = (camera.centerX().toInt() - width / 2).coerceIn(dp(12), maxOf(dp(12), screen - width - dp(12)))
        val layout =
            params(width, WindowManager.LayoutParams.WRAP_CONTENT, x, dotTop + dp(30), touchable = true).apply {
                flags = flags or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
            }
        windows.addView(next.root, layout)
        panel = next
        next.update()
        next.card.apply {
            alpha = 0f
            scaleX = 0.35f
            scaleY = 0.2f
            translationY = -dp(28).toFloat()
            post {
                pivotX = this.width / 2f
                pivotY = 0f
                animate().alpha(1f).scaleX(1f).scaleY(1f).translationY(0f).setDuration(360).setInterpolator(easeOut).start()
            }
        }
    }

    private fun closePanel() {
        val current = panel ?: return
        panel = null
        current.card
            .animate()
            .alpha(0f)
            .scaleX(0.35f)
            .scaleY(0.2f)
            .translationY(-dp(28).toFloat())
            .setDuration(240)
            .setInterpolator(easeOut)
            .withEndAction { remove(current.root) }
            .start()
    }

    private fun hideAll() {
        panel?.let { remove(it.root) }
        dot?.let(::remove)
        ring?.let(::remove)
        panel = null
        dot = null
        ring = null
        shownAt = null
    }

    private fun remove(view: View) {
        if (view.isAttachedToWindow) runCatching { windows.removeViewImmediate(view) }
    }

    private fun params(
        width: Int,
        height: Int,
        left: Int,
        top: Int,
        touchable: Boolean,
    ) = WindowManager
        .LayoutParams(
            width,
            height,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                if (touchable) 0 else WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.LEFT
            x = left
            y = top
            // Android 12 blocks touches behind a more opaque pass-through window.
            if (!touchable) alpha = 0.8f
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                fitInsetsTypes = 0
            }
        }

    private fun statusBarHeight(): Int {
        @SuppressLint("InternalInsetResource", "DiscouragedApi")
        val id = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        return if (id != 0) context.resources.getDimensionPixelSize(id) else dp(28)
    }

    private fun dp(value: Int) = (value * density).toInt()

    private fun circle(color: Int) =
        GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
        }

    /** The Glyph light: short lit segments with a soft glow, and one in the signal color. */
    private inner class RingView(
        context: Context,
        private val holeWidth: Float,
        private val holeHeight: Float,
    ) : View(context) {
        private val paint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
            }

        override fun onDraw(canvas: Canvas) {
            val gap = 3f * density
            val oval =
                RectF((width - holeWidth) / 2f - gap, (height - holeHeight) / 2f - gap, (width + holeWidth) / 2f + gap, (height + holeHeight) / 2f + gap)
            SEGMENTS.forEachIndexed { index, (start, sweep) ->
                paint.color = if (index == 1) SIGNAL else Color.WHITE
                paint.strokeWidth = 5f * density
                paint.alpha = 60
                canvas.drawArc(oval, start, sweep, false, paint)
                paint.strokeWidth = 2f * density
                paint.alpha = 255
                canvas.drawArc(oval, start, sweep, false, paint)
            }
        }
    }

    private inner class Panel {
        private val art =
            ImageView(context).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                clipToOutline = true
                outlineProvider =
                    object : ViewOutlineProvider() {
                        override fun getOutline(
                            view: View,
                            outline: Outline,
                        ) = outline.setOval(0, 0, view.width, view.height)
                    }
                background = circle(PLATE)
            }
        private val title = text(17f, Color.WHITE)
        private val artist = text(13f, MUTED)
        private val like = button(R.drawable.ic_widget_heart_outline_nav, R.string.action_like) { onToggleLike() }
        private val play =
            button(R.drawable.ic_widget_play, R.string.play) {
                player()?.let { if (it.playWhenReady) it.pause() else it.play() }
            }.apply {
                background = circle(Color.WHITE)
                setColorFilter(SURFACE)
            }
        private val progress = ProgressDots(context)
        private var artworkUrl: String? = null
        private var downY = 0f

        val card: LinearLayout
        val root: FrameLayout

        init {
            val top =
                LinearLayout(context).apply {
                    gravity = Gravity.CENTER_VERTICAL
                    addView(art, LinearLayout.LayoutParams(dp(56), dp(56)))
                    addView(
                        LinearLayout(context).apply {
                            orientation = LinearLayout.VERTICAL
                            setPadding(dp(12), 0, dp(8), 0)
                            addView(title)
                            addView(artist)
                        },
                        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f),
                    )
                    addView(like, LinearLayout.LayoutParams(dp(44), dp(44)))
                }
            val controls =
                LinearLayout(context).apply {
                    gravity = Gravity.CENTER
                    addView(
                        button(R.drawable.ic_widget_skip_previous, R.string.previous) { player()?.seekToPrevious() },
                        LinearLayout.LayoutParams(dp(48), dp(48)),
                    )
                    addView(play, LinearLayout.LayoutParams(dp(52), dp(52)).apply { setMargins(dp(24), 0, dp(24), 0) })
                    addView(
                        button(R.drawable.ic_widget_skip_next, R.string.next) { player()?.seekToNext() },
                        LinearLayout.LayoutParams(dp(48), dp(48)),
                    )
                }
            card =
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(16), dp(16), dp(16), dp(12))
                    background =
                        GradientDrawable().apply {
                            setColor(SURFACE)
                            cornerRadius = dp(32).toFloat()
                            setStroke(dp(1), LINE)
                        }
                    addView(top)
                    addView(progress, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(8)).apply { topMargin = dp(12) })
                    addView(controls, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(64)))
                }
            root =
                object : FrameLayout(context) {
                    // An upward swipe anywhere on the card pushes it back, even when it starts on a button.
                    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
                        if (event.actionMasked == MotionEvent.ACTION_DOWN) downY = event.rawY
                        return event.actionMasked == MotionEvent.ACTION_MOVE && downY - event.rawY > dp(16)
                    }

                    @SuppressLint("ClickableViewAccessibility")
                    override fun onTouchEvent(event: MotionEvent): Boolean {
                        val drag = minOf(0f, event.rawY - downY)
                        when (event.actionMasked) {
                            MotionEvent.ACTION_OUTSIDE -> closePanel()
                            MotionEvent.ACTION_DOWN -> downY = event.rawY
                            MotionEvent.ACTION_MOVE -> card.translationY = drag
                            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                                if (-drag > dp(40)) {
                                    closePanel()
                                } else {
                                    card.animate().translationY(0f).setDuration(220).setInterpolator(easeOut).start()
                                }
                        }
                        return true
                    }
                }.apply { addView(card) }
        }

        fun update() {
            val current = song() ?: return
            val engine = player()
            title.text = current.title
            artist.text = current.artists.joinToString { it.name }
            val playing = engine?.playWhenReady == true
            play.setImageResource(if (playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)
            play.contentDescription = context.getString(if (playing) R.string.pause else R.string.play)
            like.setImageResource(if (isLiked(current.id)) R.drawable.ic_widget_heart_nav else R.drawable.ic_widget_heart_outline_nav)
            val duration = engine?.duration ?: 0L
            progress.fraction = if (duration > 0) (engine?.currentPosition ?: 0L).toFloat() / duration else 0f
            val url = current.thumbnail
            if (url != artworkUrl) {
                artworkUrl = url
                art.setImageDrawable(null)
                scope.launch(Dispatchers.Main.immediate) {
                    val bitmap: Bitmap? =
                        runCatching {
                            SingletonImageLoader
                                .get(context)
                                .execute(ImageRequest.Builder(context).data(url).size(dp(112)).allowHardware(false).build())
                                .image
                                ?.toBitmap()
                        }.getOrNull()
                    if (url == artworkUrl) art.setImageBitmap(bitmap)
                }
            }
        }

        private fun text(
            size: Float,
            color: Int,
        ): TextView = TextView(context).apply {
            textSize = size
            setTextColor(color)
            typeface = font
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }

        private fun button(
            icon: Int,
            label: Int,
            action: () -> Unit,
        ): ImageView = ImageView(context).apply {
            setImageResource(icon)
            setColorFilter(Color.WHITE)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(11), dp(11), dp(11), dp(11))
            contentDescription = context.getString(label)
            setOnClickListener {
                action()
                update()
            }
        }
    }

    /** The segmented seek bar of the full player, read only. */
    private inner class ProgressDots(
        context: Context,
    ) : View(context) {
        var fraction = 0f
            set(value) {
                field = value.coerceIn(0f, 1f)
                invalidate()
            }
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onDraw(canvas: Canvas) {
            val count = 28
            val step = width / count.toFloat()
            val head = (fraction * (count - 1)).toInt()
            for (index in 0 until count) {
                paint.color =
                    when {
                        index == head -> SIGNAL
                        index < head -> Color.WHITE
                        else -> LINE
                    }
                canvas.drawRoundRect(index * step, 0f, index * step + step * 0.72f, height.toFloat(), 2f * density, 2f * density, paint)
            }
        }
    }

    private companion object {
        val SEGMENTS = listOf(150f to 95f, 265f to 40f, 325f to 70f, 55f to 75f)
        val SIGNAL: Int get() = Settings.shared.signalColor.argb.toInt()
        val SURFACE = 0xFF111315.toInt()
        val PLATE = 0xFF25282B.toInt()
        val LINE = 0xFF3A3E42.toInt()
        val MUTED = 0xFFB9BDC1.toInt()
    }
}
