package com.metrolist.android.playback

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import com.metrolist.shared.ui.glyph.GlyphLevel
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.sqrt

/** Turns the audio into beat levels, shown when that audio is heard rather than when it is buffered. */
internal class GlyphLevelSink : TeeAudioProcessor.AudioBufferSink {
    private val main = Handler(Looper.getMainLooper())
    private var pcm16 = false
    private var channels = 2
    private var windowFrames = 1024
    private var windowMs = 23.0
    private var bass = 0f
    private var sum = 0.0
    private var frames = 0
    private var peak = 0.05f
    private var floor = 0f
    private var envelope = 0f
    private var heardAt = 0.0
    private val silence = Runnable { GlyphLevel.value = 0f }

    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        pcm16 = encoding == C.ENCODING_PCM_16BIT
        channels = max(channelCount, 1)
        val rate = max(sampleRateHz, 8000)
        windowFrames = rate / 45
        windowMs = windowFrames * 1000.0 / rate
        sum = 0.0
        frames = 0
        heardAt = 0.0
        main.removeCallbacksAndMessages(null)
        main.post { GlyphLevel.value = 0f }
    }

    override fun handleBuffer(buffer: ByteBuffer) {
        if (!pcm16) return
        val samples = buffer.duplicate().order(ByteOrder.nativeOrder()).asShortBuffer()
        var i = 0
        while (i < samples.limit()) {
            // Low-pass so the kick and bass drive the pulse, with a little of the full mix.
            val v = samples.get(i) / 32768f
            bass += 0.03f * (v - bass)
            val mixed = bass + v * 0.15f
            sum += (mixed * mixed).toDouble()
            if (++frames >= windowFrames) emit()
            i += channels
        }
    }

    private fun emit() {
        val rms = sqrt(sum / frames).toFloat()
        sum = 0.0
        frames = 0
        // Scale to the recent quiet and loud points, so every song moves the full range.
        peak = maxOf(rms, peak * 0.995f, 0.02f)
        floor += (rms - floor) * 0.04f
        val base = floor * 0.8f
        val hit = ((rms - base) / max(peak - base, 0.01f)).coerceIn(0f, 1f)
        envelope = max(hit * hit, envelope * 0.8f)
        val level = envelope
        val now = SystemClock.uptimeMillis().toDouble()
        heardAt = max(heardAt + windowMs, now)
        if (heardAt - now > 2_000) heardAt = now + 500
        main.postDelayed({ GlyphLevel.value = level }, (heardAt - now).toLong())
        main.removeCallbacks(silence)
        main.postDelayed(silence, (heardAt - now).toLong() + 200)
    }
}
