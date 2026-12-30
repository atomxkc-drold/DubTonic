package com.dubtonic.app.playback.audio

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import com.dubtonic.app.domain.settings.BandType
import com.dubtonic.app.domain.settings.EqualizerBand
import com.dubtonic.app.domain.settings.EqualizerSettings
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(UnstableApi::class)
class ParametricEqProcessorTest {

    private val format = AudioProcessor.AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT)
    private val frames = 8_192

    /** Stereo 1 kHz sine at quarter scale, as native-order 16-bit PCM. */
    private fun tone(freq: Double = 1_000.0): ByteBuffer {
        val buf = ByteBuffer.allocateDirect(frames * 4).order(ByteOrder.nativeOrder())
        for (i in 0 until frames) {
            val s = (0.25 * sin(2.0 * PI * freq * i / 44_100.0) * 32767.0).toInt().toShort()
            buf.putShort(s)
            buf.putShort(s)
        }
        buf.flip()
        return buf
    }

    private fun rms(input: ByteBuffer): Double {
        val b = input.duplicate().order(ByteOrder.nativeOrder())
        val s = b.asShortBuffer()
        var sum = 0.0
        var n = 0
        // Skip the first 2,000 frames so filter start-up doesn't skew the measurement.
        for (i in 4_000 until s.limit()) {
            val v = s.get(i) / 32768.0
            sum += v * v
            n++
        }
        return sqrt(sum / n)
    }

    private fun run(settings: EqualizerSettings, input: ByteBuffer): ByteBuffer {
        val eq = ParametricEqProcessor()
        eq.update(settings)
        eq.configure(format)
        eq.flush()
        eq.queueInput(input)
        return eq.getOutput()
    }

    @Test
    fun disabledPassesAudioThroughUnchanged() {
        val input = tone()
        val expected = rms(input.duplicate())
        val output = run(EqualizerSettings(enabled = false), input)
        val actual = rms(output)
        assertTrue("expected $expected got $actual", kotlin.math.abs(actual - expected) < 1e-3)
    }

    @Test
    fun peakingBoostLiftsItsFrequency() {
        val band = EqualizerBand(
            frequencyHz = 1_000f,
            gainDb = 6f,
            q = 1.41f,
            type = BandType.PEAKING,
        )
        val input = tone(1_000.0)
        val flat = rms(run(EqualizerSettings(enabled = true, bands = listOf(band.copy(gainDb = 0f))), input.duplicate()))
        val boosted = rms(run(EqualizerSettings(enabled = true, bands = listOf(band)), input))
        // +6 dB is roughly double amplitude; allow generous margin for the biquad Q.
        assertTrue("expected boost: flat=$flat boosted=$boosted", boosted > flat * 1.5)
    }

    @Test
    fun preampCutsLevel() {
        val input = tone(1_000.0)
        val full = rms(run(EqualizerSettings(enabled = true, preampDb = 0f), input.duplicate()))
        val cut = rms(run(EqualizerSettings(enabled = true, preampDb = -6f), input))
        assertTrue("expected cut: full=$full cut=$cut", cut < full * 0.6)
    }
}
