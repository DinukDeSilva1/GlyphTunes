package com.metrolist.android.playback

import androidx.media3.common.C
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import com.metrolist.shared.ui.glyph.GlyphLevel
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

internal class GlyphLevelSink : TeeAudioProcessor.AudioBufferSink {
    private var pcm16 = false

    override fun flush(sampleRateHz: Int, channelCount: Int, encoding: Int) {
        pcm16 = encoding == C.ENCODING_PCM_16BIT
    }

    override fun handleBuffer(buffer: ByteBuffer) {
        if (!pcm16) return
        val samples = buffer.duplicate().order(ByteOrder.nativeOrder()).asShortBuffer()
        var sum = 0.0
        var count = 0
        for (i in 0 until samples.limit() step 8) {
            val v = samples.get(i) / 32768.0
            sum += v * v
            count++
        }
        if (count > 0) GlyphLevel.value = (sqrt(sum / count) * 3).toFloat().coerceIn(0f, 1f)
    }
}
