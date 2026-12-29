package com.metrolist.android.overlay

import com.metrolist.shared.friends.FriendsClient
import com.metrolist.shared.friends.Friend
import kotlinx.coroutines.CancellationException
import coil3.imageLoader
import com.metrolist.shared.settings.ThemeMode
import com.metrolist.shared.ui.glyph.GlyphScreen
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.provider.Settings as AndroidSettings
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.animation.PathInterpolator
import android.animation.ValueAnimator
import android.graphics.Typeface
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
import com.metrolist.shared.model.LyricsEntry
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.settings.CameraShape
import com.metrolist.shared.settings.Settings
import com.metrolist.shared.ui.glyph.GlyphLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

/** Lyrics of one song as the small player needs them. */
class CameraGlyphLyrics(
    val lines: List<LyricsEntry>,
    val offsetMs: Int,
)

/**
 * Camera Glyph (beta): a lit ring around the camera cutout with a dot under it. Tapping the dot drops a small player
 * from the camera (swipe sideways for lyrics); swiping it up, tapping outside or tapping the dot again puts it away.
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
    private val loadLyrics: suspend (SongItem, Long?) -> CameraGlyphLyrics?,
    private val preview: Boolean = false,
) {
    private val windows = context.getSystemService(WindowManager::class.java)
    private val density = context.resources.displayMetrics.density
    private val font by lazy { ResourcesCompat.getFont(context, R.font.doto) }
    private val easeOut = PathInterpolator(0.2f, 0.9f, 0.2f, 1f)
    private var job: Job? = null
    private var ring: RingView? = null
    private var dot: View? = null
    private var panel: Panel? = null
    private var shownAt: RectF? = null
    private var shownShape: CameraShape? = null
    private var closedAt = 0L
    private var openOnTap = true
    private var lastPage = 0
    private var shownSignal = 0

    // Colors of the small player, following the app's theme.
    private var panelTheme = 0
    private var ink = Color.WHITE
    private var surface = Color.BLACK
    private var plate = Color.DKGRAY
    private var line = Color.GRAY
    private var muted = Color.LTGRAY

    fun start() {
        job?.cancel()
        job =
            scope.launch(Dispatchers.Main.immediate) {
                launch {
                    // Move the ring as soon as a slider changes.
                    snapshotFlow {
                        listOf(Settings.shared.cameraShape, Settings.shared.cameraGlyphSize, Settings.shared.cameraGlyphOffsetX, Settings.shared.cameraGlyphOffsetY)
                    }.collect { sync() }
                }
                launch {
                    // Color, theme and player changes show at once.
                    snapshotFlow {
                        listOf(Settings.shared.signalColor, Settings.shared.themeMode, GlyphScreen.playerOpen, GlyphScreen.appVisible)
                    }.collect { sync() }
                }
                if (!preview) launch { watchMessages() }
                while (isActive) {
                    sync()
                    delay(500L)
                }
            }
    }

    fun stop() {
        job?.cancel()
        job = null
        hideAll()
    }

    /** Drops a short notice from the camera for each new message from a friend. */
    private suspend fun watchMessages() {
        val seen = mutableMapOf<String, String>()
        while (true) {
            if (Settings.shared.cameraGlyph && Settings.shared.friendsName.isNotBlank() && AndroidSettings.canDrawOverlays(context)) {
                runCatching {
                    FriendsClient.friends().forEach { friend ->
                        val last = FriendsClient.messages(friend.uid, 1).lastOrNull()
                        val id = last?.id.orEmpty()
                        val before = seen.put(friend.uid, id)
                        if (before != null && before != id && last != null && last.from != Settings.shared.friendsUid) {
                            val text = last.song?.let { "Sent a song: ${it.title}" } ?: last.album?.let { "Sent an album: ${it.title}" } ?: last.text
                            notice(friend, text)
                        }
                    }
                }.onFailure { if (it is CancellationException) throw it }
            }
            delay(10_000L)
        }
    }

    private suspend fun notice(friend: Friend, message: String) {
        val camera = cameraBounds() ?: return
        applyTheme()
        val photo =
            friend.photo?.takeIf { it.isNotBlank() }?.let {
                context.imageLoader.execute(ImageRequest.Builder(context).data(it).size(dp(40)).allowHardware(false).build()).image?.toBitmap()
            }
        val card =
            LinearLayout(context).apply {
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(10), dp(16), dp(10))
                background =
                    GradientDrawable().apply {
                        setColor(surface)
                        cornerRadius = dp(28).toFloat()
                        setStroke(dp(1), line)
                    }
                if (photo != null) {
                    addView(
                        ImageView(context).apply {
                            setImageBitmap(photo)
                            scaleType = ImageView.ScaleType.CENTER_CROP
                            clipToOutline = true
                            background = circle(plate)
                        },
                        LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(12) },
                    )
                }
                addView(
                    TextView(context).apply {
                        text = "@${friend.name}\n$message"
                        setTextColor(ink)
                        textSize = 14f
                        maxLines = 2
                        ellipsize = TextUtils.TruncateAt.END
                    },
                )
            }
        val width = minOf(context.resources.displayMetrics.widthPixels - dp(24), dp(340))
        val left = (context.resources.displayMetrics.widthPixels - width) / 2
        val top = maxOf(camera.bottom.toInt() + dp(8), statusBarHeight())
        windows.addView(card, params(width, WindowManager.LayoutParams.WRAP_CONTENT, left, top, touchable = false))
        try {
            card.pivotX = camera.centerX() - left
            card.pivotY = 0f
            card.scaleX = 0.1f
            card.scaleY = 0.1f
            card.alpha = 0f
            card.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(350).setInterpolator(easeOut).start()
            delay(3_500L)
            card.animate().scaleX(0.1f).scaleY(0.1f).alpha(0f).setDuration(250).start()
            delay(260L)
        } finally {
            remove(card)
        }
    }

    private fun sync() {
        val wanted =
            Settings.shared.cameraGlyph &&
                AndroidSettings.canDrawOverlays(context) &&
                context.resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT &&
                (preview || song() != null) &&
                // No task left means the app was swiped away; reopening it brings the glyph back.
                context.getSystemService(android.app.ActivityManager::class.java).appTasks.isNotEmpty()
        val camera = if (wanted) cameraBounds() else null
        if (camera == null) {
            hideAll()
            return
        }
        if (camera != shownAt || Settings.shared.cameraShape != shownShape || SIGNAL != shownSignal) {
            hideAll()
            show(camera)
        }
        // Inside the app only the ring shows; the dot fades in once the app is left.
        dot?.let { view ->
            val visibility = if (GlyphScreen.appVisible && panel == null) View.GONE else View.VISIBLE
            if (view.visibility != visibility) {
                view.visibility = visibility
                if (visibility == View.VISIBLE) fadeIn(view)
            }
        }
        if (panel != null && panelTheme != themeKey()) {
            panel?.let { remove(it.root) }
            panel = null
            openPanel()
        }
        ring?.invalidate()
        panel?.update()
    }

    private fun songFraction(): Float {
        val engine = player() ?: return 0f
        val duration = engine.duration
        return if (duration > 0) (engine.currentPosition.toFloat() / duration).coerceIn(0f, 1f) else 0f
    }

    private fun isMoving(): Boolean = player()?.isPlaying == true

    /** The automatic camera position, with the manual corrections applied. */
    private fun cameraBounds(): RectF? {
        if (Settings.shared.cameraShape == CameraShape.NOTCH) return notchBounds()
        val found = detectCamera() ?: return null
        val screen = context.resources.displayMetrics.widthPixels
        var height = found.height()
        var width = found.width()
        var x = found.centerX()
        var y = found.centerY()
        // Some phones report an area much bigger than the lens, which then sits level with the status icons.
        val largest = dp(24).toFloat()
        if (height > largest) {
            width = if (width > height * 1.5f) width else largest
            height = largest
            y = statusBarHeight() / 2f
        }
        // A camera this close to the middle is a centered one reported slightly off.
        if (abs(x - screen / 2f) < screen * 0.08f) x = screen / 2f
        val grow = Settings.shared.cameraGlyphSize * density
        width = maxOf(width + grow, dp(8).toFloat())
        height = maxOf(height + grow, dp(8).toFloat())
        x += Settings.shared.cameraGlyphOffsetX * density
        y += Settings.shared.cameraGlyphOffsetY * density
        return RectF(x - width / 2f, y - height / 2f, x + width / 2f, y + height / 2f)
    }

    /** A notch hangs from the top edge, so only its width and depth matter. */
    private fun notchBounds(): RectF {
        val screen = context.resources.displayMetrics.widthPixels
        val found = detectCamera()
        val bar = statusBarHeight().toFloat()
        // Phones that report nothing, or far too much, get a typical teardrop notch.
        var width = found?.width()?.takeIf { it in dp(16).toFloat()..dp(64).toFloat() } ?: dp(34).toFloat()
        var depth = found?.bottom?.takeIf { it in dp(12).toFloat()..bar * 1.2f } ?: bar * 0.85f
        var x = found?.centerX() ?: (screen / 2f)
        if (abs(x - screen / 2f) < screen * 0.08f) x = screen / 2f
        val grow = Settings.shared.cameraGlyphSize * density
        width = maxOf(width + grow, dp(16).toFloat())
        depth = maxOf(depth + grow / 2f + Settings.shared.cameraGlyphOffsetY * density, dp(12).toFloat())
        x += Settings.shared.cameraGlyphOffsetX * density
        return RectF(x - width / 2f, 0f, x + width / 2f, depth)
    }

    private fun detectCamera(): RectF? {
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
        val shape = Settings.shared.cameraShape
        val notch = shape == CameraShape.NOTCH
        val pad = dp(9)
        // The notch light also needs room for the curves that run out along the top edge.
        val side = if (notch) pad + dp(10) else pad
        val ringWidth = (camera.width() + side * 2).toInt()
        val ringHeight = (camera.height() + if (notch) pad else pad * 2).toInt()
        val ringTop = if (notch) 0 else (camera.centerY() - ringHeight / 2f).roundToInt()
        val ringView = RingView(context, camera.width(), camera.height(), notch)
        shownShape = shape
        shownSignal = SIGNAL
        windows.addView(
            ringView,
            params(ringWidth, ringHeight, (camera.centerX() - ringWidth / 2f).roundToInt(), ringTop, touchable = false),
        )
        ringView.alpha = 0f
        ringView.animate().alpha(1f).setDuration(600).setInterpolator(easeOut).start()
        ring = ringView

        val touch = dp(32)
        val dotView =
            FrameLayout(context).apply {
                contentDescription = context.getString(R.string.play)
                addView(
                    View(context).apply { background = circle(SIGNAL) },
                    FrameLayout.LayoutParams(dp(8), dp(8), Gravity.CENTER),
                )
                // Touching the dot also counts as a touch outside the card, which may close it before the click.
                setOnTouchListener { _, event ->
                    if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                        openOnTap = panel == null && SystemClock.uptimeMillis() - closedAt > 200
                    }
                    false
                }
                setOnClickListener {
                    if (panel != null) closePanel() else if (openOnTap) openPanel()
                    openOnTap = true
                }
            }
        val dotTop = maxOf(camera.bottom.toInt() + dp(4), statusBarHeight() - dp(10))
        windows.addView(dotView, params(touch, touch, camera.centerX().toInt() - touch / 2, dotTop, touchable = true))
        dot = dotView
        fadeIn(dotView)
        shownAt = RectF(camera)
    }

    private fun fadeIn(view: View) {
        view.alpha = 0f
        view.animate().alpha(1f).setDuration(600).setInterpolator(easeOut).start()
    }

    private fun openPanel() {
        val camera = shownAt ?: return
        val dotTop = (dot?.layoutParams as? WindowManager.LayoutParams)?.y ?: camera.bottom.toInt()
        val screen = context.resources.displayMetrics.widthPixels
        val width = minOf(screen - dp(24), dp(360))
        applyTheme()
        val next = Panel()
        val x = (camera.centerX().toInt() - width / 2).coerceIn(dp(12), maxOf(dp(12), screen - width - dp(12)))
        val layout =
            params(width, WindowManager.LayoutParams.WRAP_CONTENT, x, dotTop + dp(34), touchable = true).apply {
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

    /** 0 is light, 1 dark, 2 pure black. */
    private fun themeKey(): Int {
        val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val dark =
            when (Settings.shared.themeMode) {
                ThemeMode.LIGHT -> false
                ThemeMode.DARK, ThemeMode.PURE_BLACK -> true
                ThemeMode.AUTO -> night
            }
        return when {
            !dark -> 0
            Settings.shared.isPureBlackTheme(dark) -> 2
            else -> 1
        }
    }

    private fun applyTheme() {
        panelTheme = themeKey()
        val light = panelTheme == 0
        ink = if (light) 0xFF1B1C1E.toInt() else Color.WHITE
        surface = when (panelTheme) { 0 -> 0xFFF6F6F4.toInt(); 1 -> 0xFF111315.toInt(); else -> Color.BLACK }
        plate = (if (light) 0xFFE2E3E1 else 0xFF25282B).toInt()
        line = (if (light) 0xFFD2D4D2 else 0xFF3A3E42).toInt()
        muted = (if (light) 0xFF5F6368 else 0xFFB9BDC1).toInt()
    }

    private fun closePanel() {
        val current = panel ?: return
        panel = null
        closedAt = SystemClock.uptimeMillis()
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

    /** The Glyph light: lit segments with a soft glow that fill with the signal color behind a bright head. */
    private inner class RingView(
        context: Context,
        private val holeWidth: Float,
        private val holeHeight: Float,
        private val notch: Boolean,
    ) : View(context) {
        private val paint =
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
            }
        private val oval = RectF()
        private val outline = Path()
        private val measure = PathMeasure()
        private val part = Path()
        private val point = FloatArray(2)
        private var beat = 0f
        private var lastFrame = 0L

        override fun onDraw(canvas: Canvas) {
            val now = SystemClock.uptimeMillis()
            val dt = ((now - lastFrame) / 1000f).coerceIn(0f, 0.05f)
            lastFrame = now
            val moving = isMoving()
            // Swells quickly with the music and fades back slowly.
            val level = if (moving) GlyphLevel.value.coerceIn(0f, 1f) else 0f
            beat += (level - beat) * (1f - exp(-dt / if (level > beat) 0.05f else 0.28f))

            if (notch) {
                drawNotch(canvas)
                if (moving || beat > 0.01f) postInvalidateOnAnimation()
                return
            }

            val gap = 3f * density
            oval.set((width - holeWidth) / 2f - gap, (height - holeHeight) / 2f - gap, (width + holeWidth) / 2f + gap, (height + holeHeight) / 2f + gap)
            val fraction = songFraction()
            var played = fraction * SEGMENTS.sumOf { it.second.toDouble() }.toFloat()
            var head = SEGMENTS.first().first
            SEGMENTS.forEach { (start, sweep) ->
                val red = played.coerceIn(0f, sweep)
                if (red > 0f) head = start + red
                played -= red
                arc(canvas, start + red, sweep - red, Color.WHITE)
                arc(canvas, start, red, SIGNAL)
            }

            if (fraction > 0f) {
                val angle = Math.toRadians(head.toDouble())
                val x = oval.centerX() + oval.width() / 2f * cos(angle).toFloat()
                val y = oval.centerY() + oval.height() / 2f * sin(angle).toFloat()
                head(canvas, x, y)
            }
            if (moving || beat > 0.01f) postInvalidateOnAnimation()
        }

        private fun arc(
            canvas: Canvas,
            start: Float,
            sweep: Float,
            color: Int,
        ) {
            if (sweep <= 0f) return
            lit(color) { canvas.drawArc(oval, start, sweep, false, paint) }
        }

        /** Two soft glow passes under a solid core. */
        private inline fun lit(
            color: Int,
            stroke: () -> Unit,
        ) {
            paint.color = color
            paint.strokeWidth = (6.5f + 2f * beat) * density
            paint.alpha = 22 + (28 * beat).toInt()
            stroke()
            paint.strokeWidth = (4f + beat) * density
            paint.alpha = 55 + (40 * beat).toInt()
            stroke()
            paint.strokeWidth = 2.2f * density
            paint.alpha = 255
            stroke()
        }

        private fun head(
            canvas: Canvas,
            x: Float,
            y: Float,
        ) {
            paint.style = Paint.Style.FILL
            paint.color = SIGNAL
            paint.alpha = 45 + (50 * beat).toInt()
            canvas.drawCircle(x, y, (3.6f + 1.4f * beat) * density, paint)
            paint.alpha = 255
            canvas.drawCircle(x, y, 1.7f * density, paint)
            paint.style = Paint.Style.STROKE
        }

        /** A U around the notch that fills from left to right with the song. */
        private fun drawNotch(canvas: Canvas) {
            val gap = 3f * density
            val center = width / 2f
            val half = holeWidth / 2f + gap
            val bottom = holeHeight + gap
            val top = 1.5f * density
            val flare = 7f * density
            val radius = minOf(half, bottom - flare).coerceAtLeast(1f)

            outline.rewind()
            outline.moveTo(center - half - flare, top)
            outline.quadTo(center - half, top, center - half, top + flare)
            outline.arcTo(center - half, bottom - radius * 2, center - half + radius * 2, bottom, 180f, -90f, false)
            outline.arcTo(center + half - radius * 2, bottom - radius * 2, center + half, bottom, 90f, -90f, false)
            outline.lineTo(center + half, top + flare)
            outline.quadTo(center + half, top, center + half + flare, top)
            measure.setPath(outline, false)

            val length = measure.length
            val fraction = songFraction()
            var played = fraction * NOTCH_SEGMENTS.sumOf { (it.second - it.first).toDouble() }.toFloat()
            var headAt = 0f
            NOTCH_SEGMENTS.forEach { (from, to) ->
                val red = played.coerceIn(0f, to - from)
                if (red > 0f) headAt = from + red
                played -= red
                segment(canvas, (from + red) * length, to * length, Color.WHITE)
                segment(canvas, from * length, (from + red) * length, SIGNAL)
            }
            if (fraction > 0f && measure.getPosTan(headAt * length, point, null)) head(canvas, point[0], point[1])
        }

        private fun segment(
            canvas: Canvas,
            start: Float,
            end: Float,
            color: Int,
        ) {
            if (end - start <= 0.5f) return
            part.rewind()
            measure.getSegment(start, end, part, true)
            lit(color) { canvas.drawPath(part, paint) }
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
                background = circle(plate)
            }
        private val title = text(17f, ink)
        private val artist = text(13f, muted)
        private val like = button(R.drawable.ic_widget_heart_outline_nav, R.string.action_like) { onToggleLike() }
        private val play =
            button(R.drawable.ic_widget_play, R.string.play) {
                player()?.let { if (it.playWhenReady) it.pause() else it.play() }
            }.apply {
                background = circle(ink)
                setColorFilter(surface)
            }
        private val progress =
            ProgressDots(context) { fraction ->
                player()?.let { if (it.duration > 0) it.seekTo((fraction * it.duration).toLong()) }
            }
        private var artworkUrl: String? = null
        private var lyricsSong: String? = null
        private var lyricsJob: Job? = null
        private val lyrics = LyricsView(context)
        private var shownSong: String? = null
        private var downX = 0f
        private var downY = 0f
        private var gesture = NONE
        private var page = lastPage.toFloat()
        private var startPage = 0f
        private var pageAnimation: ValueAnimator? = null
        private val pages = mutableListOf<View>()
        private val indicators = mutableListOf<View>()
        private val pager = FrameLayout(context)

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
            // Three equal columns spread the buttons evenly across the card.
            val controls =
                LinearLayout(context).apply {
                    addView(
                        FrameLayout(context).apply {
                            addView(button(R.drawable.ic_widget_skip_previous, R.string.previous) { player()?.seekToPrevious() }, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.CENTER))
                        },
                        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f),
                    )
                    addView(
                        FrameLayout(context).apply {
                            addView(play, FrameLayout.LayoutParams(dp(56), dp(56), Gravity.CENTER))
                        },
                        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f),
                    )
                    addView(
                        FrameLayout(context).apply {
                            addView(button(R.drawable.ic_widget_skip_next, R.string.next) { player()?.seekToNext() }, FrameLayout.LayoutParams(dp(48), dp(48), Gravity.CENTER))
                        },
                        LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f),
                    )
                }
            val playerPage =
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    addView(progress, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(32)).apply { topMargin = dp(8) })
                    addView(controls, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(64)).apply { topMargin = dp(8) })
                }
            lyrics.contentDescription = context.getString(R.string.lyrics)
            pages += playerPage
            pages += lyrics
            pages.forEach {
                pager.addView(it, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
            }
            pager.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> placePages() }
            val dots =
                LinearLayout(context).apply {
                    gravity = Gravity.CENTER
                    pages.indices.forEach { index ->
                        val indicator =
                            View(context).apply {
                                background = circle(ink)
                                setOnClickListener { settle(index) }
                            }
                        indicators += indicator
                        addView(indicator, LinearLayout.LayoutParams(dp(6), dp(6)).apply { setMargins(dp(4), 0, dp(4), 0) })
                    }
                }
            card =
                LinearLayout(context).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(20), dp(20), dp(20), dp(12))
                    background =
                        GradientDrawable().apply {
                            setColor(surface)
                            cornerRadius = dp(32).toFloat()
                            setStroke(dp(1), line)
                        }
                    addView(top)
                    addView(pager, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(120)).apply { topMargin = dp(4) })
                    addView(dots, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(16)))
                }
            root =
                object : FrameLayout(context) {
                    // Swipes work anywhere on the card, even when they start on a button.
                    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
                        if (event.actionMasked == MotionEvent.ACTION_DOWN) begin(event)
                        if (event.actionMasked == MotionEvent.ACTION_MOVE) decide(event)
                        return event.actionMasked == MotionEvent.ACTION_MOVE && gesture != NONE
                    }

                    @SuppressLint("ClickableViewAccessibility")
                    override fun onTouchEvent(event: MotionEvent): Boolean {
                        when (event.actionMasked) {
                            MotionEvent.ACTION_OUTSIDE -> closePanel()
                            MotionEvent.ACTION_DOWN -> begin(event)
                            MotionEvent.ACTION_MOVE -> {
                                decide(event)
                                drag(event)
                            }
                            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> release(event)
                        }
                        return true
                    }
                }.apply { addView(card) }
            settle(lastPage)
        }

        private fun begin(event: MotionEvent) {
            downX = event.rawX
            downY = event.rawY
            gesture = NONE
        }

        private fun decide(event: MotionEvent) {
            if (gesture != NONE) return
            val dx = event.rawX - downX
            val dy = event.rawY - downY
            if (abs(dx) > ViewConfiguration.get(context).scaledTouchSlop && abs(dx) > abs(dy)) {
                pageAnimation?.cancel()
                startPage = page
                gesture = PAGE
            } else if (-dy > dp(16) && -dy > abs(dx)) {
                gesture = CLOSE
            }
        }

        private fun drag(event: MotionEvent) {
            if (gesture == CLOSE) card.translationY = minOf(0f, event.rawY - downY)
            if (gesture == PAGE && pager.width > 0) {
                page = (startPage - (event.rawX - downX) / pager.width).coerceIn(0f, 1f)
                placePages()
                update()
            }
        }

        private fun release(event: MotionEvent) {
            val dx = event.rawX - downX
            if (gesture == CLOSE) {
                if (downY - event.rawY > dp(40)) {
                    closePanel()
                } else {
                    card.animate().translationY(0f).setDuration(220).setInterpolator(easeOut).start()
                }
            } else if (gesture == PAGE) {
                settle(
                    when {
                        dx < -dp(40) -> 1
                        dx > dp(40) -> 0
                        else -> page.roundToInt()
                    },
                )
            }
            gesture = NONE
        }

        private fun settle(target: Int) {
            lastPage = target
            pageAnimation?.cancel()
            pageAnimation =
                ValueAnimator.ofFloat(page, target.toFloat()).apply {
                    duration = 320
                    interpolator = easeOut
                    addUpdateListener {
                        page = it.animatedValue as Float
                        placePages()
                    }
                    start()
                }
            update()
        }

        private fun placePages() {
            pages.forEachIndexed { index, view ->
                val away = index - page
                view.translationX = away * pager.width
                view.alpha = (1f - abs(away)).coerceIn(0f, 1f)
                view.visibility = if (view.alpha == 0f) View.INVISIBLE else View.VISIBLE
            }
            indicators.forEachIndexed { index, view ->
                val near = (1f - abs(index - page)).coerceIn(0f, 1f)
                view.background = circle(if (near > 0.5f) SIGNAL else line)
                view.scaleX = 1f + 0.4f * near
                view.scaleY = 1f + 0.4f * near
            }
        }

        /** Looks the lyrics up only once the lyrics page is wanted. */
        private fun requestLyrics(current: SongItem) {
            if (lyricsSong == current.id) return
            lyricsSong = current.id
            lyricsJob?.cancel()
            lyrics.show(null, context.getString(R.string.loading))
            val duration = player()?.duration?.takeIf { it > 0 } ?: current.duration
            lyricsJob =
                scope.launch(Dispatchers.Main.immediate) {
                    val found = runCatching { loadLyrics(current, duration) }.getOrNull()
                    if (lyricsSong == current.id) {
                        lyrics.show(found?.takeIf { it.lines.isNotEmpty() }, context.getString(R.string.lyrics_not_found))
                    }
                }
        }

        fun update() {
            val current = song() ?: return
            val engine = player()
            if (current.id != shownSong) {
                if (shownSong != null) {
                    listOf<View>(art, title, artist).forEach {
                        it.alpha = 0f
                        it.animate().alpha(1f).setDuration(450).setInterpolator(easeOut).start()
                    }
                }
                shownSong = current.id
            }
            if (lastPage == 1 || page > 0f) requestLyrics(current)
            lyrics.invalidate()
            progress.invalidate()
            title.text = current.title
            artist.text = current.artists.joinToString { it.name }
            val playing = engine?.playWhenReady == true
            play.setImageResource(if (playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)
            play.contentDescription = context.getString(if (playing) R.string.pause else R.string.play)
            like.setImageResource(if (isLiked(current.id)) R.drawable.ic_widget_heart_nav else R.drawable.ic_widget_heart_outline_nav)
            val url = current.thumbnail
            if (url != artworkUrl) {
                artworkUrl = url
                // Under GlyphMix the old cover stays up until the new one is ready.
                if (!com.metrolist.shared.settings.Settings.shared.glyphMix) art.setImageDrawable(null)
                scope.launch(Dispatchers.Main.immediate) {
                    val bitmap: Bitmap? =
                        runCatching {
                            SingletonImageLoader
                                .get(context)
                                .execute(ImageRequest.Builder(context).data(url).size(dp(112)).allowHardware(false).build())
                                .image
                                ?.toBitmap()
                        }.getOrNull()
                    if (url == artworkUrl) {
                        val old = art.drawable
                        if (bitmap != null && old != null && com.metrolist.shared.settings.Settings.shared.glyphMix) {
                            val next = android.graphics.drawable.BitmapDrawable(context.resources, bitmap)
                            // Flatten an earlier blend so drawables never stack up.
                            val from = (old as? android.graphics.drawable.TransitionDrawable)?.getDrawable(1) ?: old
                            val blend = android.graphics.drawable.TransitionDrawable(arrayOf(from, next))
                            blend.isCrossFadeEnabled = true
                            art.setImageDrawable(blend)
                            blend.startTransition(1600)
                        } else {
                            art.setImageBitmap(bitmap)
                        }
                    }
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
            setColorFilter(ink)
            scaleType = ImageView.ScaleType.CENTER_INSIDE
            setPadding(dp(11), dp(11), dp(11), dp(11))
            contentDescription = context.getString(label)
            setOnClickListener {
                action()
                update()
            }
        }
    }

    /** The full player's segmented glowing seek bar, redrawn every frame while the song plays. */
    private inner class ProgressDots(
        context: Context,
        private val onSeek: (Float) -> Unit,
    ) : View(context) {
        private var dragging = false
        private var dragged = 0f
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

        @SuppressLint("ClickableViewAccessibility")
        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                    // Keeps the card's swipes from taking over a drag.
                    parent.requestDisallowInterceptTouchEvent(true)
                    dragging = true
                    dragged = (event.x / width).coerceIn(0f, 1f)
                }
                MotionEvent.ACTION_UP -> {
                    onSeek((event.x / width).coerceIn(0f, 1f))
                    dragging = false
                }
                MotionEvent.ACTION_CANCEL -> dragging = false
            }
            invalidate()
            return true
        }

        override fun onDraw(canvas: Canvas) {
            val count = 32
            val gap = 3f * density
            val segment = (width - gap * (count - 1)) / count
            val tall = 10f * density
            val top = (height - tall) / 2f
            val radius = 2f * density
            val filled = (if (dragging) dragged else songFraction()) * count
            for (index in 0 until count) {
                val left = index * (segment + gap)
                val amount = (filled - index).coerceIn(0f, 1f)
                val head = index == filled.toInt().coerceAtMost(count - 1)
                val lit = if (head) SIGNAL else ink
                paint.color = ink
                paint.alpha = 46
                canvas.drawRoundRect(left, top, left + segment, top + tall, radius, radius, paint)
                if (amount <= 0f) continue
                paint.color = lit
                for (layer in 1..3) {
                    val spread = layer * 1.5f * density
                    paint.alpha = (18 * amount).toInt()
                    canvas.drawRoundRect(left - spread, top - spread, left + segment + spread, top + tall + spread, radius + spread, radius + spread, paint)
                }
                paint.alpha = 255
                canvas.drawRoundRect(left, top, left + segment * amount, top + tall, radius, radius, paint)
            }
            if (isMoving() && !dragging) postInvalidateOnAnimation()
        }
    }

    /** Lyrics that glide with the song: the current line lit, its neighbours fading away. */
    private inner class LyricsView(
        context: Context,
    ) : View(context) {
        private val paint =
            TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 17f * context.resources.displayMetrics.scaledDensity
                typeface = Typeface.DEFAULT_BOLD
            }
        private var content: CameraGlyphLyrics? = null
        private var message = ""
        private var blocks = emptyList<StaticLayout>()
        private var centers = FloatArray(0)
        private var builtWidth = 0
        private var focus = -1f
        private var lastFrame = 0L
        private var shownTime = 0L

        fun show(
            lyrics: CameraGlyphLyrics?,
            fallback: String,
        ) {
            content = lyrics
            message = fallback
            builtWidth = 0
            focus = -1f
            shownTime = SystemClock.uptimeMillis()
            invalidate()
        }

        private fun block(text: String): StaticLayout =
            StaticLayout.Builder
                .obtain(text, 0, text.length, paint, width)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setMaxLines(2)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build()

        private fun build(lines: List<LyricsEntry>) {
            if (builtWidth == width) return
            builtWidth = width
            blocks = lines.map { block(it.text) }
            var y = 0f
            centers =
                FloatArray(blocks.size) { index ->
                    val tall = blocks[index].height.toFloat()
                    val center = y + tall / 2f
                    y += tall + 12f * density
                    center
                }
        }

        private fun drawBlock(
            canvas: Canvas,
            block: StaticLayout,
            center: Float,
            opacity: Float,
        ) {
            paint.color = ink
            val appear = ((SystemClock.uptimeMillis() - shownTime) / 350f).coerceIn(0f, 1f)
            if (appear < 1f) postInvalidateOnAnimation()
            paint.alpha = (255 * opacity.coerceIn(0f, 1f) * appear).toInt()
            canvas.save()
            canvas.translate(0f, center - block.height / 2f)
            block.draw(canvas)
            canvas.restore()
        }

        override fun onDraw(canvas: Canvas) {
            if (width <= 0) return
            val lines = content?.lines
            if (lines.isNullOrEmpty()) {
                drawBlock(canvas, block(message), height / 2f, 0.6f)
                return
            }
            build(lines)
            // Lyrics without timing drift along with the song instead.
            val synced = lines.first().time != lines.last().time
            val position = (player()?.currentPosition ?: 0L) + (content?.offsetMs ?: 0)
            val target =
                if (synced) {
                    lines.indexOfLast { it.time <= position + 250 }.coerceAtLeast(0).toFloat()
                } else {
                    songFraction() * (lines.size - 1)
                }
            val now = SystemClock.uptimeMillis()
            val dt = ((now - lastFrame) / 1000f).coerceIn(0f, 0.05f)
            lastFrame = now
            if (focus < 0f || abs(target - focus) > 4f) focus = target
            focus += (target - focus) * (1f - exp(-dt / 0.14f))
            if (abs(target - focus) < 0.002f) focus = target

            val low = focus.toInt().coerceIn(0, lines.lastIndex)
            val high = (low + 1).coerceAtMost(lines.lastIndex)
            val scroll = centers[low] + (centers[high] - centers[low]) * (focus - low)
            for (index in blocks.indices) {
                val center = height / 2f + centers[index] - scroll
                if (center < -blocks[index].height || center > height + blocks[index].height) continue
                val near = if (synced) (1f - abs(index - focus)).coerceIn(0f, 1f) else 0.5f
                // Fades out towards the top and bottom edges.
                val edge = (1.25f - abs(center - height / 2f) / (height / 2f)).coerceIn(0f, 1f)
                drawBlock(canvas, blocks[index], center, (0.35f + 0.65f * near) * edge)
            }
            if (isMoving() || focus != target) postInvalidateOnAnimation()
        }
    }

    private companion object {
        const val NONE = 0
        const val PAGE = 1
        const val CLOSE = 2

        // Parts of the notch outline, as fractions of its length, with small gaps between.
        private val NOTCH_SEGMENTS = listOf(0f to 0.31f, 0.35f to 0.65f, 0.69f to 1f)

        // Clockwise from the top, so the song fills them in order.
        val SEGMENTS = listOf(-80f to 70f, 10f to 70f, 100f to 70f, 190f to 70f)
        val SIGNAL: Int get() = Settings.shared.signalColor.argb.toInt()
    }
}
