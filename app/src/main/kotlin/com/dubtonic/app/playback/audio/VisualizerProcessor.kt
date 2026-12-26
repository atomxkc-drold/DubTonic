package com.dubtonic.app.playback.audio

import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pass-through processor that measures the PCM already going to the speaker and reports a
 * real frequency spectrum to [AudioLevelTap]. It never changes a sample, so it is safe to
 * leave in the chain at all times.
 *
 * The tap only copies samples; the FFT runs on a low-priority background thread so a slow
 * frame can never make the audio thread late. Bands are log-spaced from ~40 Hz to ~16 kHz, so
 * bass punches through the middle and highs stay visible instead of every bar reading the same
 * time slice.
 */
@UnstableApi
class VisualizerProcessor(
    private val tap: AudioLevelTap,
) : BaseAudioProcessor() {
    /**
     * Flipped by [com.dubtonic.app.playback.PlaybackEngine] from the user's setting. While
     * off the processor stays in the chain as a pure pass-through, so toggling it never
     * rebuilds the player.
     */
    @Volatile
    var enabled: Boolean = true

    private var encoding = C.ENCODING_PCM_16BIT
    private var channelCount = 2
    private var lastPublishMs = 0L
    private var tapClearPending = false

    private var ringSize = 0
    private var ring = FloatArray(0)
    private var ringIndex = 0
    private var ringCount = 0
    private var snapshot = FloatArray(0)
    private val output = FloatArray(AudioLevelTap.BAR_COUNT)
    private val analysisBusy = AtomicBoolean(false)
    @Volatile private var analyser = SpectrumAnalyser()

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        if (!isSupported(inputAudioFormat.encoding)) {
            AudioDiagnostics.record(
                "tap bypass: rate=${inputAudioFormat.sampleRate} " +
                    "ch=${inputAudioFormat.channelCount} enc=${inputAudioFormat.encoding}",
            )
            return AudioFormat.NOT_SET
        }
        encoding = inputAudioFormat.encoding
        channelCount = inputAudioFormat.channelCount.coerceAtLeast(1)
        // A fresh analyser owns its own tables, so a format change cannot race an FFT that is
        // still running for the previous track.
        val fresh = SpectrumAnalyser().apply {
            configure(inputAudioFormat.sampleRate, AudioLevelTap.BAR_COUNT)
        }
        analyser = fresh
        ringSize = fresh.windowSize
        ring = FloatArray(ringSize)
        snapshot = FloatArray(ringSize)
        ringIndex = 0
        ringCount = 0
        AudioDiagnostics.record(
            "tap ready: rate=${inputAudioFormat.sampleRate} " +
                "ch=${inputAudioFormat.channelCount} enc=${inputAudioFormat.encoding}",
        )
        return inputAudioFormat
    }

    override fun onFlush() {
        lastPublishMs = 0L
        ringIndex = 0
        ringCount = 0
        tapClearPending = false
        tap.clear()
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size <= 0) return
        if (enabled) {
            // measure() duplicates the buffer once inside readSamples; passing a duplicate
            // here too allocated twice per audio buffer.
            tapClearPending = true
            measure(inputBuffer)
        } else if (tapClearPending) {
            // One clear when the visualiser is switched off, not a scan on every buffer.
            ringIndex = 0
            ringCount = 0
            tap.clear()
            tapClearPending = false
        }
        val output = replaceOutputBuffer(size)
        output.put(inputBuffer)
        output.flip()
    }

    private fun measure(buffer: ByteBuffer) {
        // Keep the rolling window fed on every buffer; only the FFT is rate limited.
        readSamples(buffer)

        val now = SystemClock.elapsedRealtime()
        if (now - lastPublishMs < PUBLISH_INTERVAL_MS) return
        lastPublishMs = now
        publishSpectrum()
    }

    /**
     * Copies the newest window and hands it to the analyser thread. The copy is the only work
     * done here; it is a straight arraycopy, so the audio thread never waits on an FFT.
     */
    private fun publishSpectrum() {
        if (ringCount < ringSize / 3) return
        if (!analysisBusy.compareAndSet(false, true)) return

        val windowCopy = snapshot
        if (ringCount < ringSize) {
            java.util.Arrays.fill(windowCopy, 0f)
            System.arraycopy(ring, 0, windowCopy, ringSize - ringCount, ringCount)
        } else {
            val first = ringSize - ringIndex
            System.arraycopy(ring, ringIndex, windowCopy, 0, first)
            System.arraycopy(ring, 0, windowCopy, first, ringIndex)
        }
        val engine = analyser

        analysisExecutor.execute {
            try {
                if (enabled) {
                    engine.spectrum(windowCopy, output)
                    tap.publish(output.copyOf())
                }
            } finally {
                analysisBusy.set(false)
            }
        }
    }

    /**
     * Media3 can hand the sink 8/16/24/32-bit integer or float PCM, in either byte order.
     * The old tap only accepted 16-bit and float, so a high-res source negotiated as
     * 24/32-bit silently removed itself from the chain and the bars never moved.
     */
    private fun readSamples(buffer: ByteBuffer) {
        val bigEndian = isBigEndian(encoding)
        val samples = buffer.duplicate().order(
            if (bigEndian) ByteOrder.BIG_ENDIAN else ByteOrder.LITTLE_ENDIAN
        )
        val channels = channelCount

        when (encoding) {
            C.ENCODING_PCM_8BIT -> {
                while (samples.remaining() >= channels) {
                    var sum = 0f
                    for (channel in 0 until channels) {
                        sum += ((samples.get().toInt() and 0xFF) - 128) / 128f
                    }
                    push(sum / channels)
                }
            }

            C.ENCODING_PCM_16BIT, C.ENCODING_PCM_16BIT_BIG_ENDIAN -> {
                val shorts = samples.asShortBuffer()
                while (shorts.remaining() >= channels) {
                    var sum = 0f
                    for (channel in 0 until channels) {
                        sum += shorts.get() / 32_768f
                    }
                    push(sum / channels)
                }
            }

            C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN -> {
                val base = samples.position()
                val frameBytes = 3 * channels
                val frames = samples.remaining() / frameBytes
                for (frame in 0 until frames) {
                    var sum = 0f
                    for (channel in 0 until channels) {
                        val offset = base + frame * frameBytes + channel * 3
                        val raw = if (bigEndian) {
                            ((samples.get(offset).toInt() and 0xFF) shl 16) or
                                ((samples.get(offset + 1).toInt() and 0xFF) shl 8) or
                                (samples.get(offset + 2).toInt() and 0xFF)
                        } else {
                            ((samples.get(offset + 2).toInt() and 0xFF) shl 16) or
                                ((samples.get(offset + 1).toInt() and 0xFF) shl 8) or
                                (samples.get(offset).toInt() and 0xFF)
                        }
                        val signed = if (raw and 0x800000 != 0) raw - 0x1000000 else raw
                        sum += signed / 8_388_608f
                    }
                    push(sum / channels)
                }
            }

            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN -> {
                val ints = samples.asIntBuffer()
                while (ints.remaining() >= channels) {
                    var sum = 0f
                    for (channel in 0 until channels) {
                        sum += ints.get() / 2_147_483_648f
                    }
                    push(sum / channels)
                }
            }

            C.ENCODING_PCM_FLOAT, C.ENCODING_PCM_FLOAT_BIG_ENDIAN -> {
                val floats = samples.asFloatBuffer()
                while (floats.remaining() >= channels) {
                    var sum = 0f
                    for (channel in 0 until channels) {
                        sum += floats.get()
                    }
                    push(sum / channels)
                }
            }

            else -> {
                val doubles = samples.asDoubleBuffer()
                while (doubles.remaining() >= channels) {
                    var sum = 0f
                    for (channel in 0 until channels) {
                        sum += doubles.get().toFloat()
                    }
                    push(sum / channels)
                }
            }
        }
    }

    private fun push(sample: Float) {
        if (ringSize == 0) return
        ring[ringIndex] = if (sample.isFinite()) sample.coerceIn(-1f, 1f) else 0f
        ringIndex++
        if (ringIndex == ringSize) ringIndex = 0
        if (ringCount < ringSize) ringCount++
    }

    private fun isSupported(value: Int): Boolean = when (value) {
        C.ENCODING_PCM_8BIT,
        C.ENCODING_PCM_16BIT, C.ENCODING_PCM_16BIT_BIG_ENDIAN,
        C.ENCODING_PCM_24BIT, C.ENCODING_PCM_24BIT_BIG_ENDIAN,
        C.ENCODING_PCM_32BIT, C.ENCODING_PCM_32BIT_BIG_ENDIAN,
        C.ENCODING_PCM_FLOAT, C.ENCODING_PCM_FLOAT_BIG_ENDIAN,
        C.ENCODING_PCM_DOUBLE, C.ENCODING_PCM_DOUBLE_BIG_ENDIAN -> true

        else -> false
    }

    private fun isBigEndian(value: Int): Boolean = when (value) {
        C.ENCODING_PCM_16BIT_BIG_ENDIAN, C.ENCODING_PCM_24BIT_BIG_ENDIAN,
        C.ENCODING_PCM_32BIT_BIG_ENDIAN, C.ENCODING_PCM_FLOAT_BIG_ENDIAN,
        C.ENCODING_PCM_DOUBLE_BIG_ENDIAN -> true

        else -> false
    }

    private companion object {
        const val PUBLISH_INTERVAL_MS = 55L

        /** One low-priority thread for every rebuilt player, so nothing leaks on a rebuild. */
        val analysisExecutor = Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "dubtonic-visualizer").apply {
                isDaemon = true
                priority = Thread.MIN_PRIORITY
            }
        }
    }
}

/**
 * Radix-2 FFT shaped into [bands] log-spaced bars. Configured once per audio format and only
 * ever called from the analyser thread, so the steady state is allocation-free.
 */
private class SpectrumAnalyser {
    var windowSize: Int = 0
        private set

    private var sampleRate = 44_100
    private var bands = AudioLevelTap.BAR_COUNT
    private var window = FloatArray(0)
    private var cosTable = FloatArray(0)
    private var sinTable = FloatArray(0)
    private var re = FloatArray(0)
    private var im = FloatArray(0)
    private var bandStart = IntArray(0)
    private var bandEnd = IntArray(0)
    private var bandTilt = FloatArray(0)

    fun configure(rate: Int, bandCount: Int) {
        if (rate == sampleRate && bandCount == bands && windowSize > 0) return
        sampleRate = rate.coerceAtLeast(8_000)
        bands = bandCount.coerceAtLeast(1)
        // 2048 gives the bass real bins instead of five bars sharing bin 1. High-res
        // sources get 4096, which is still trivial for one FFT every 55 ms.
        windowSize = if (sampleRate >= 96_000) 4096 else 2048
        window = FloatArray(windowSize) { index ->
            (0.5 - 0.5 * cos(2.0 * Math.PI * index / (windowSize - 1))).toFloat()
        }
        cosTable = FloatArray(windowSize / 2) { index ->
            cos(2.0 * Math.PI * index / windowSize).toFloat()
        }
        sinTable = FloatArray(windowSize / 2) { index ->
            sin(2.0 * Math.PI * index / windowSize).toFloat()
        }
        re = FloatArray(windowSize)
        im = FloatArray(windowSize)
        bandStart = IntArray(bands)
        bandEnd = IntArray(bands)
        bandTilt = FloatArray(bands)

        val nyquist = sampleRate / 2f
        val lowHz = 40f
        val highHz = minOf(16_000f, nyquist * 0.95f).coerceAtLeast(lowHz * 2f)
        val ratio = highHz / lowHz
        for (band in 0 until bands) {
            val f0 = lowHz * ratio.pow(band.toFloat() / bands)
            val f1 = lowHz * ratio.pow((band + 1).toFloat() / bands)
            val start = (f0 * windowSize / sampleRate).toInt()
                .coerceIn(1, windowSize / 2 - 1)
            val end = (f1 * windowSize / sampleRate).toInt()
                .coerceIn(start + 1, windowSize / 2)
            bandStart[band] = start
            bandEnd[band] = end
            // Pink-ish music loses ~3 dB per octave; a gentle 6 dB tilt keeps highs visible.
            val mid = sqrt(f0 * f1).coerceAtLeast(lowHz)
            bandTilt[band] = 6f * (log2(mid / lowHz) / log2(highHz / lowHz)).coerceIn(0f, 1f)
        }
    }

    fun spectrum(windowSamples: FloatArray, out: FloatArray) {
        if (re.isEmpty()) {
            out.fill(0f)
            return
        }
        for (index in 0 until windowSize) {
            re[index] = windowSamples[index] * window[index]
            im[index] = 0f
        }
        fft()

        val scale = 2f / windowSize
        for (band in 0 until bands) {
            var peak = 0f
            for (bin in bandStart[band] until bandEnd[band]) {
                val magnitude = sqrt(re[bin] * re[bin] + im[bin] * im[bin])
                if (magnitude > peak) peak = magnitude
            }
            val decibels = 20f * log10(peak * scale + 1e-6f) + bandTilt[band]
            val value = ((decibels + 58f) / 64f).coerceIn(0f, 1f)
            out[band] = if (value.isFinite()) value else 0f
        }
    }

    private fun fft() {
        var j = 0
        for (i in 1 until windowSize) {
            var bit = windowSize shr 1
            while (j and bit != 0) {
                j = j xor bit
                bit = bit shr 1
            }
            j = j xor bit
            if (i < j) {
                val tr = re[i]; re[i] = re[j]; re[j] = tr
                val ti = im[i]; im[i] = im[j]; im[j] = ti
            }
        }

        var length = 2
        while (length <= windowSize) {
            val half = length shr 1
            val step = windowSize / length
            for (start in 0 until windowSize step length) {
                var twiddle = 0
                for (offset in 0 until half) {
                    val cosValue = cosTable[twiddle]
                    val sinValue = sinTable[twiddle]
                    val even = start + offset
                    val odd = even + half
                    val oddRe = re[odd] * cosValue + im[odd] * sinValue
                    val oddIm = im[odd] * cosValue - re[odd] * sinValue
                    re[odd] = re[even] - oddRe
                    im[odd] = im[even] - oddIm
                    re[even] += oddRe
                    im[even] += oddIm
                    twiddle += step
                }
            }
            length = length shl 1
        }
    }
}
